package com.ridertracker

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.datastore.preferences.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class RiderViewModel(application: Application): AndroidViewModel(application) {
    private val app = application as RiderApp
    val records = app.repository.records.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),Records())
    val message = MutableStateFlow<String?>(null)
    val busy = MutableStateFlow(false)
    val pendingRestore = MutableStateFlow<Records?>(null)
    val interval = app.preferences.data.map { it[longPreferencesKey("interval")] ?: 3000L }.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),3000L)
    fun task(block: suspend ()->Unit) { viewModelScope.launch {
        try { app.ready.await(); block() } catch(e: Exception) { if(e is CancellationException) throw e; message.value = when(e) { is IllegalArgumentException, is IllegalStateException -> e.message ?: "Check your input."; else -> "Could not complete the operation. Check the file, storage and entered values." } }
    } }
    fun track(action: String, value: String) = task {
        if(action == "STOP" && !TrackingService.running.value) app.repository.stop(value)
        else try { TrackingService.command(app,action,value) } catch(e: Exception) { message.value = "Open the app and grant precise location before starting tracking." }
    }
    fun expense(e: Expense, done: ()->Unit) = task { app.repository.expense(e); done(); message.value = "Petrol expense saved" }
    fun earning(e: Earning, done: ()->Unit) = task { app.repository.earnings(e); done(); message.value = "Earnings saved" }
    fun fuel(f: FuelMeasurement, done: ()->Unit) = task { app.repository.fuel(f); done(); message.value = "Fuel measurement saved" }
    fun delete(type: String, id: String) = task { app.repository.delete(type,id); message.value = "Record deleted" }
    fun interval(ms: Long) = task { app.preferences.edit { it[longPreferencesKey("interval")] = ms }; message.value = "Update interval saved; applies next time GPS starts." }
    fun export(uri: Uri, csv: Boolean) = task {
        busy.value = true
        try {
            withContext(Dispatchers.IO) {
                val snapshot = app.repository.snapshot()
                val text = if(csv) Backup.csv(snapshot) else Backup.encode(snapshot)
                app.contentResolver.openOutputStream(uri,"wt")?.bufferedWriter(Charsets.UTF_8)?.use { it.write(text) } ?: error("Cannot write to selected file.")
            }
            message.value = "${if(csv) "CSV" else "Backup"} exported"
        } finally { busy.value = false }
    }
    fun readBackup(uri: Uri) = task {
        busy.value = true
        try {
            pendingRestore.value = withContext(Dispatchers.IO) {
                val bytes = app.contentResolver.openInputStream(uri)?.use { input ->
                    val output = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while(true) {
                        val count = input.read(buffer)
                        if(count < 0) break
                        require(output.size()+count <= 20_000_000) { "Backup exceeds 20 MB." }
                        output.write(buffer,0,count)
                    }
                    output.toByteArray()
                } ?: error("Cannot open selected backup.")
                require(bytes.size <= 20_000_000) { "Backup exceeds 20 MB." }
                try { Backup.decode(bytes.toString(Charsets.UTF_8)) } catch(e: Exception) { throw IllegalArgumentException("Invalid backup: ${e.message?.take(180)}") }
            }
        } finally { busy.value = false }
    }
    fun restore() = task {
        val r = pendingRestore.value ?: return@task
        app.repository.restore(r); pendingRestore.value = null; message.value = "Backup restored. Interrupted sessions can be resumed."
    }
}

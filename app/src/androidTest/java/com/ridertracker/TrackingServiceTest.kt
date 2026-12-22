package com.ridertracker

import android.Manifest
import android.content.Context
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TrackingServiceTest {
    private suspend fun until(condition: suspend ()->Boolean) { withTimeout(12000) { while(!condition()) delay(100) } }
    @Test fun foregroundServiceTracksConcurrentSessionsAndStopsSafely() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<RiderApp>()
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        listOf(Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.POST_NOTIFICATIONS).forEach { permission ->
            automation.executeShellCommand("pm grant ${app.packageName} $permission").close()
        }
        automation.executeShellCommand("cmd location set-location-enabled true").close()
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            app.ready.await()
            app.repository.dao.openSessions().forEach { app.repository.stop(it.id) }
            scenario.onActivity { TrackingService.command(it,"START",Kind.RAPIDO) }
            until { TrackingService.running.value && app.repository.dao.openSessions().any { it.kind == Kind.RAPIDO } }
            scenario.onActivity { TrackingService.command(it,"START",Kind.RIDE) }
            until { app.repository.dao.openSessions().any { it.kind == Kind.RIDE } }
            scenario.onActivity { TrackingService.command(it,"START",Kind.PERSONAL) }
            until { app.repository.dao.openSessions().size == 3 }
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            until { app.repository.dao.openSessions().all { it.durationMs >= 2000 } }
            val active = app.repository.dao.openSessions()
            assertTrue(TrackingService.running.value)
            until { app.getSystemService(android.app.NotificationManager::class.java).activeNotifications.any { it.id == 1 } }
            val shift = active.single { it.kind == Kind.RAPIDO }
            // Stop via a running foreground service while UI is minimized.
            app.startService(android.content.Intent(app,TrackingService::class.java).setAction("STOP").putExtra("value",shift.id))
            until { app.repository.dao.openSessions().size == 1 }
            val personal = app.repository.dao.openSessions().single()
            app.startService(android.content.Intent(app,TrackingService::class.java).setAction("STOP").putExtra("value",personal.id))
            until { !TrackingService.running.value && app.repository.dao.openSessions().isEmpty() }
            val saved = app.repository.snapshot()
            assertTrue(saved.sessions.filter { it.id in active.map { s -> s.id } }.all { it.status == "DONE" })
            Backup.validate(saved)
        } finally {
            val open = app.repository.dao.openSessions()
            open.forEach { app.repository.stop(it.id) }
            app.stopService(android.content.Intent(app,TrackingService::class.java))
            scenario.close()
        }
    }
}

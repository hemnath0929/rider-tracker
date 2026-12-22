package com.ridertracker

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.*
import android.os.*
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.location.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

class TrackingService: Service() {
    companion object {
        val gps = MutableStateFlow("GPS idle")
        val running = MutableStateFlow(false)
        val errors = MutableStateFlow<String?>(null)
        fun command(c: Context, action: String, value: String = "") {
            val i = Intent(c, TrackingService::class.java).setAction(action).putExtra("value",value)
            ContextCompat.startForegroundService(c,i)
        }
    }
    private val scope = CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private val commands = Channel<suspend ()->Unit>(Channel.UNLIMITED)
    private val app get() = application as RiderApp
    private val repo get() = app.repository
    private val filter = GpsFilter()
    private var fused: FusedLocationProviderClient? = null
    private var fallback: LocationManager? = null
    private var listening = false
    private var lastTick = SystemClock.elapsedRealtime()
    private var lastFix = 0L
    private val callback = object: LocationCallback() {
        override fun onLocationResult(result: LocationResult) { result.locations.forEach { l -> commands.trySend { location(l) } } }
        override fun onLocationAvailability(a: LocationAvailability) { if(!a.isLocationAvailable) { gps.value = "GPS unavailable — waiting for signal"; filter.reset() } }
    }
    private val fallbackListener = object: android.location.LocationListener {
        override fun onLocationChanged(location: Location) { commands.trySend { location(location) } }
        override fun onProviderDisabled(provider: String) { gps.value = "GPS disabled — enable Location"; filter.reset() }
        override fun onProviderEnabled(provider: String) { gps.value = "Waiting for GPS" }
    }
    override fun onBind(intent: Intent?) = null
    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("tracking","Active tracking",NotificationManager.IMPORTANCE_LOW))
        scope.launch {
            app.ready.await()
            for (work in commands) {
                try { work() } catch(e: Exception) {
                    if(e is CancellationException) throw e
                    errors.value = e.message ?: "Tracking could not continue. Reopen the app."
                    gps.value = errors.value!!
                }
            }
        }
        scope.launch {
            while(isActive) {
                delay(1000)
                commands.send {
                    if(listening) {
                        if (!precise()) { pause("Location permission revoked — sessions interrupted") }
                        else {
                            checkpoint()
                            val lm = getSystemService(LocationManager::class.java)
                            if(!lm.isLocationEnabled) { gps.value = "GPS disabled — enable Location"; filter.reset() }
                            else if(SystemClock.elapsedRealtime()-lastFix > 20_000) { gps.value = "Waiting for GPS — no distance added"; filter.reset() }
                            updateNotification()
                        }
                    }
                }
            }
        }
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try { ServiceCompat.startForeground(this,1,notification("Preparing tracking"),ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION) }
        catch(e: Exception) {
            errors.value = "Location service could not start. Grant precise location and try again."
            stopSelf(); return START_NOT_STICKY
        }
        commands.trySend {
            try {
                if(intent == null) { pause("Tracking interrupted — resume from the app"); return@trySend }
                if(listening) checkpoint()
                when(intent.action) {
                    "START" -> {
                        check(precise()) { "Allow precise location to start tracking." }
                        check(getSystemService(LocationManager::class.java).isLocationEnabled) { "Enable Location in Android settings first." }
                        repo.start(intent.getStringExtra("value") ?: "")
                    }
                    "STOP" -> repo.stop(intent.getStringExtra("value") ?: "")
                    "RESUME" -> { check(precise()) { "Allow precise location before resuming." }; filter.reset(); repo.resume() }
                }
            } finally { syncListener() }
        }
        // Android may recreate the service; persisted sessions then require explicit recovery.
        return START_STICKY
    }
    private fun precise() = ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    private suspend fun checkpoint() {
        val now = SystemClock.elapsedRealtime()
        repo.tick((now-lastTick).coerceAtLeast(0)); lastTick = now
    }
    private suspend fun syncListener() {
        val active = repo.dao.openSessions().any { it.status == "ACTIVE" }
        if(active && !listening) beginLocations()
        if(!active) { endLocations(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
        running.value = active && listening
    }
    @Suppress("MissingPermission")
    private suspend fun beginLocations() {
        if(!precise()) { pause("Precise location required"); return }
        lastTick = SystemClock.elapsedRealtime(); lastFix = lastTick; filter.reset()
        listening = true; running.value = true; gps.value = "Waiting for GPS — no distance added"
        val prefs = preferences.data.first()
        val interval = (prefs[androidx.datastore.preferences.core.longPreferencesKey("interval")] ?: 3000L).coerceIn(2000,10000)
        if(GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(this) == ConnectionResult.SUCCESS) {
            fused = LocationServices.getFusedLocationProviderClient(this)
            fused!!.requestLocationUpdates(com.google.android.gms.location.LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY,interval).setMinUpdateIntervalMillis(interval/2).setMaxUpdateDelayMillis(interval*2).build(),callback,Looper.getMainLooper())
                .addOnFailureListener { commands.trySend { nativeLocations(interval) } }
        } else nativeLocations(interval)
    }
    @Suppress("MissingPermission")
    private suspend fun nativeLocations(interval: Long) {
        fused?.removeLocationUpdates(callback); fused = null
        try {
            fallback = getSystemService(LocationManager::class.java)
            fallback!!.requestLocationUpdates(LocationManager.GPS_PROVIDER,interval,0f,fallbackListener,Looper.getMainLooper())
        } catch(e: Exception) { pause("GPS provider unavailable — resume after enabling GPS") }
    }
    private suspend fun location(l: Location) {
        if(!listening || !precise()) return
        val now = SystemClock.elapsedRealtime()
        val result = filter.accept(Fix(l.latitude,l.longitude,if(l.hasAccuracy()) l.accuracy else Float.MAX_VALUE,l.elapsedRealtimeNanos/1_000_000,l.time,if(l.hasSpeed()) l.speed else -1f),now)
        gps.value = result.message
        if(now-l.elapsedRealtimeNanos/1_000_000 in 0..15000) lastFix = now
        if(result.metres > 0 && result.from != null && result.to != null) {
            // Map monotonic fix times to today's wall clock, ignoring mutable provider wall timestamps.
            val wall = System.currentTimeMillis()
            repo.distance(wall-(now-result.from.elapsedMs),wall-(now-result.to.elapsedMs),result.metres)
        }
    }
    private suspend fun pause(message: String) {
        repo.interrupt(); endLocations(); gps.value = message; errors.value = message
        stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
    }
    private fun endLocations() {
        fused?.removeLocationUpdates(callback); fused = null
        fallback?.removeUpdates(fallbackListener); fallback = null
        listening = false; running.value = false; filter.reset()
    }
    private fun notification(text: String): Notification {
        val open = PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this,"tracking").setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("RIDER TRACKER • tracking").setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true).setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE).setCategory(NotificationCompat.CATEGORY_SERVICE).build()
    }
    private suspend fun updateNotification() {
        val text = repo.dao.openSessions().filter { it.parentId == null }.joinToString(" • ") { "${it.kind}: ${km(it.metres)} ${duration(it.durationMs)}" }
        getSystemService(NotificationManager::class.java).notify(1,notification("$text\n${gps.value}"))
    }
    override fun onDestroy() {
        val interrupted = listening
        endLocations(); scope.cancel()
        if(interrupted) app.scope.launch { repo.interrupt() }
        super.onDestroy()
    }
}

package com.ridertracker

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import androidx.room.withTransaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.*

val Context.preferences by preferencesDataStore("rider_preferences")
class RiderApp: Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val database by lazy { Room.databaseBuilder(this, RiderDatabase::class.java, "rider-tracker.db").addMigrations(MIGRATION_1_2).build() }
    val repository by lazy { RiderRepository(database) }
    val ready by lazy { scope.async { repository.interrupt() } }
    override fun onCreate() { super.onCreate(); ready }
}

val MIGRATION_1_2 = object: Migration(1,2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE expenses ADD COLUMN trackingStartMs INTEGER")
        db.execSQL("ALTER TABLE expenses ADD COLUMN trackingEndMs INTEGER")
    }
}

data class Records(val sessions: List<Session> = emptyList(), val slices: List<DailySlice> = emptyList(), val expenses: List<Expense> = emptyList(), val earnings: List<Earning> = emptyList(), val fuel: List<FuelMeasurement> = emptyList())

class RiderRepository(val db: RiderDatabase) {
    val dao = db.dao()
    private val lock = Mutex()
    val records = combine(dao.sessions(), dao.slices(), dao.expenses(), dao.earnings(), dao.fuel()) { s, d, p, e, f -> Records(s,d,p,e,f) }
    suspend fun interrupt() = lock.withLock {
        db.withTransaction { dao.openSessions().forEach { dao.save(it.copy(status = "PAUSED", interrupted = true)) } }
    }
    suspend fun start(kind: String, now: Long = System.currentTimeMillis()) = lock.withLock {
        require(kind in Kind.all) { "Unknown tracking type." }
        db.withTransaction {
            val open = dao.openSessions()
            require(open.none { it.kind == kind }) { "This tracker is already started. Resume an interrupted session first." }
            if (Kind.isWork(kind)) require(open.none { Kind.isWork(it.kind) }) { "Finish the other work shift first." }
            val parentKind = when(kind) { Kind.RIDE -> Kind.RAPIDO; Kind.ORDER -> Kind.SWIGGY; else -> null }
            val parent = parentKind?.let { k -> open.firstOrNull { it.kind == k && it.status == "ACTIVE" } ?: error("Start or resume the parent shift first.") }
            val number = if (parent == null) 0 else dao.allSessions().count { it.parentId == parent.id } + 1
            dao.save(Session(kind = kind, parentId = parent?.id, number = number, startMs = now, zone = ZoneId.systemDefault().id))
        }
    }
    suspend fun resume() = lock.withLock {
        val now = System.currentTimeMillis()
        db.withTransaction { dao.openSessions().forEach { dao.save(it.copy(status = "ACTIVE", checkpointMs = now)) } }
    }
    suspend fun stop(id: String, now: Long = System.currentTimeMillis()) = lock.withLock {
        db.withTransaction {
            val s = dao.session(id) ?: return@withTransaction
            if (s.status == "DONE") return@withTransaction
            (dao.openSessions().filter { it.parentId == id } + s).forEach {
                val end = if (it.status == "PAUSED") it.checkpointMs else now
                dao.save(it.copy(status = "DONE", endMs = end.coerceAtLeast(it.startMs), endDay = Instant.ofEpochMilli(end).atZone(ZoneId.of(it.zone)).toLocalDate().toString()))
            }
        }
    }
    /** Elapsed duration comes from the service's monotonic clock, never wall-clock subtraction. */
    suspend fun tick(elapsedDelta: Long, now: Long = System.currentTimeMillis()) = lock.withLock {
        if (elapsedDelta <= 0) return@withLock
        db.withTransaction {
            dao.openSessions().filter { it.status == "ACTIVE" }.forEach { s ->
                // A session started between ticks only receives time since its own creation/checkpoint.
                val ms = minOf(elapsedDelta, (now-s.checkpointMs).coerceAtLeast(0))
                addParts(s, now-ms, now, 0.0, ms)
                dao.save(s.copy(durationMs = s.durationMs + ms, checkpointMs = now))
            }
        }
    }
    suspend fun distance(from: Long, to: Long, metres: Double) = lock.withLock {
        if (!metres.isFinite() || metres <= 0 || to <= from) return@withLock
        db.withTransaction {
            dao.openSessions().filter { it.status == "ACTIVE" }.forEach { s ->
                // Clip a shared GPS segment at each session boundary.
                val begin = maxOf(from, s.startMs)
                if (to > begin) {
                    val ownMetres = metres * (to-begin).toDouble()/(to-from)
                    addParts(s, begin, to, ownMetres, 0)
                    dao.save(s.copy(metres = s.metres + ownMetres))
                }
            }
        }
    }
    private suspend fun addParts(s: Session, from: Long, to: Long, metres: Double, ms: Long) {
        val parts = splitDays(from, to, ZoneId.of(s.zone))
        var remaining = ms
        parts.forEachIndexed { i, p ->
            val amount = if (i == parts.lastIndex) remaining else (ms*p.fraction).toLong().coerceAtMost(remaining)
            remaining -= amount
            dao.ensureSlice(DailySlice(s.id, p.day, 0.0, 0))
            dao.addSlice(s.id, p.day, metres*p.fraction, amount)
        }
    }
    suspend fun expense(e: Expense) {
        LocalDate.parse(e.day); if(e.time.isNotBlank()) LocalTime.parse(e.time)
        require(e.paise in 1..99_999_999_999L) { "Enter a petrol expense greater than zero." }
        require(e.litres == null || e.litres.isFinite() && e.litres > 0) { "Litres must be greater than zero." }
        require(e.pricePaise == null || e.pricePaise > 0) { "Price must be greater than zero." }
        require(e.odometerKm == null || e.odometerKm.isFinite() && e.odometerKm >= 0) { "Invalid odometer reading." }
        dao.save(e)
    }
    suspend fun earnings(e: Earning) {
        LocalDate.parse(e.day)
        require(e.rapidoPaise in 0..99_999_999_999L && e.swiggyPaise in 0..99_999_999_999L) { "Invalid earnings amount." }
        dao.save(e)
    }
    suspend fun fuel(f: FuelMeasurement) {
        LocalDate.parse(f.day)
        require(mileage(f.distanceMetres, f.consumedLitres) != null) { "Enter measured distance and consumed litres greater than zero." }
        require(f.method in setOf("MEASURED", "FULL_TANK")) { "Invalid fuel measurement method." }
        dao.save(f)
    }
    suspend fun delete(type: String, id: String) = lock.withLock {
        db.withTransaction {
            when(type) {
                "session" -> { require(dao.session(id)?.status == "DONE") { "Complete the active session before deleting it." }; dao.deleteSession(id) }
                "expense" -> dao.deleteExpense(id)
                "earning" -> dao.deleteEarning(id)
                "fuel" -> dao.deleteFuel(id)
            }
        }
    }
    suspend fun snapshot(): Records = lock.withLock { db.withTransaction { Records(dao.allSessions(),dao.allSlices(),dao.allExpenses(),dao.allEarnings(),dao.allFuel()) } }
    suspend fun restore(data: Records) = lock.withLock {
        Backup.validate(data)
        db.withTransaction {
            require(dao.openSessions().isEmpty()) { "Complete all active or interrupted sessions before restoring." }
            dao.clearSlices(); dao.clearChildren(); dao.clearSessions(); dao.clearExpenses(); dao.clearEarnings(); dao.clearFuel()
            data.sessions.filter { it.parentId == null }.forEach { dao.save(it.copy(status = if(it.status == "DONE") "DONE" else "PAUSED", interrupted = it.interrupted || it.status != "DONE")) }
            data.sessions.filter { it.parentId != null }.forEach { dao.save(it.copy(status = if(it.status == "DONE") "DONE" else "PAUSED", interrupted = it.interrupted || it.status != "DONE")) }
            data.slices.forEach { dao.insertSlice(it) }; data.expenses.forEach { dao.save(it) }; data.earnings.forEach { dao.save(it) }; data.fuel.forEach { dao.save(it) }
        }
    }
}

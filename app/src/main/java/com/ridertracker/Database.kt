package com.ridertracker

import androidx.room.*
import kotlinx.coroutines.flow.Flow
import java.util.UUID

// A discriminated session table gives all five types identical persistence/recovery semantics.
// Repository validation enforces parent type; the FK enforces existence and cascade deletion.
@Entity(tableName = "sessions", foreignKeys = [ForeignKey(entity = Session::class, parentColumns = ["id"], childColumns = ["parentId"], onDelete = ForeignKey.CASCADE)], indices = [Index("parentId"), Index("kind", "status")])
data class Session(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val kind: String, val parentId: String? = null, val number: Int = 0,
    val startMs: Long, val endMs: Long? = null, val endDay: String? = null,
    val status: String = "ACTIVE", val metres: Double = 0.0, val durationMs: Long = 0,
    val checkpointMs: Long = startMs, val zone: String,
    val interrupted: Boolean = false
)
@Entity(tableName = "slices", primaryKeys = ["sessionId", "day"], foreignKeys = [ForeignKey(entity = Session::class, parentColumns = ["id"], childColumns = ["sessionId"], onDelete = ForeignKey.CASCADE)])
data class DailySlice(val sessionId: String, val day: String, val metres: Double, val durationMs: Long)

@Entity(tableName = "expenses", indices = [Index("day")])
data class Expense(@PrimaryKey val id: String = UUID.randomUUID().toString(), val day: String, val time: String,
    val paise: Long, val litres: Double? = null, val pricePaise: Long? = null, val odometerKm: Double? = null, val notes: String = "",
    val trackingStartMs: Long? = null, val trackingEndMs: Long? = null)
@Entity(tableName = "earnings")
data class Earning(@PrimaryKey val day: String, val rapidoPaise: Long, val swiggyPaise: Long)
@Entity(tableName = "fuel")
data class FuelMeasurement(@PrimaryKey val id: String = UUID.randomUUID().toString(), val day: String,
    val distanceMetres: Double, val consumedLitres: Double, val method: String, val notes: String = "")

@Dao
interface RiderDao {
    @Query("SELECT * FROM sessions ORDER BY startMs DESC") fun sessions(): Flow<List<Session>>
    @Query("SELECT * FROM slices") fun slices(): Flow<List<DailySlice>>
    @Query("SELECT * FROM expenses ORDER BY day DESC, time DESC") fun expenses(): Flow<List<Expense>>
    @Query("SELECT * FROM earnings ORDER BY day DESC") fun earnings(): Flow<List<Earning>>
    @Query("SELECT * FROM fuel ORDER BY day DESC") fun fuel(): Flow<List<FuelMeasurement>>
    @Query("SELECT * FROM sessions") suspend fun allSessions(): List<Session>
    @Query("SELECT * FROM slices") suspend fun allSlices(): List<DailySlice>
    @Query("SELECT * FROM expenses") suspend fun allExpenses(): List<Expense>
    @Query("SELECT * FROM earnings") suspend fun allEarnings(): List<Earning>
    @Query("SELECT * FROM fuel") suspend fun allFuel(): List<FuelMeasurement>
    @Query("SELECT * FROM sessions WHERE status != 'DONE'") suspend fun openSessions(): List<Session>
    @Query("SELECT * FROM sessions WHERE id = :id") suspend fun session(id: String): Session?
    @Upsert suspend fun save(s: Session)
    @Upsert suspend fun save(e: Expense)
    @Upsert suspend fun save(e: Earning)
    @Upsert suspend fun save(f: FuelMeasurement)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun ensureSlice(s: DailySlice)
    @Query("UPDATE slices SET metres = metres + :metres, durationMs = durationMs + :ms WHERE sessionId = :id AND day = :day") suspend fun addSlice(id: String, day: String, metres: Double, ms: Long)
    @Insert suspend fun insertSlice(s: DailySlice)
    @Query("DELETE FROM sessions WHERE id = :id") suspend fun deleteSession(id: String)
    @Query("DELETE FROM expenses WHERE id = :id") suspend fun deleteExpense(id: String)
    @Query("DELETE FROM earnings WHERE day = :day") suspend fun deleteEarning(day: String)
    @Query("DELETE FROM fuel WHERE id = :id") suspend fun deleteFuel(id: String)
    @Query("DELETE FROM slices") suspend fun clearSlices()
    @Query("DELETE FROM sessions WHERE parentId IS NOT NULL") suspend fun clearChildren()
    @Query("DELETE FROM sessions") suspend fun clearSessions()
    @Query("DELETE FROM expenses") suspend fun clearExpenses()
    @Query("DELETE FROM earnings") suspend fun clearEarnings()
    @Query("DELETE FROM fuel") suspend fun clearFuel()
}

@Database(entities = [Session::class, DailySlice::class, Expense::class, Earning::class, FuelMeasurement::class], version = 2, exportSchema = true)
abstract class RiderDatabase: RoomDatabase() { abstract fun dao(): RiderDao }

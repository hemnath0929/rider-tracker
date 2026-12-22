package com.ridertracker

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.time.*

@RunWith(AndroidJUnit4::class)
class RepositoryTest {
    private lateinit var db: RiderDatabase
    private lateinit var repo: RiderRepository
    @Before fun setup() { db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(),RiderDatabase::class.java).build(); repo = RiderRepository(db) }
    @After fun close() { db.close() }
    @Test fun sharedPipelineAndRecovery() = runBlocking {
        val now = System.currentTimeMillis()-60000
        repo.start(Kind.RAPIDO,now); repo.start(Kind.PERSONAL,now)
        repo.distance(now,now+10000,27000.0)
        repo.start(Kind.RIDE,now+10000)
        repo.distance(now+10000,now+20000,5000.0)
        repo.tick(20000,now+20000)
        val s = repo.dao.openSessions()
        assertEquals(32000.0,s.single { it.kind == Kind.RAPIDO }.metres,0.001)
        assertEquals(5000.0,s.single { it.kind == Kind.RIDE }.metres,0.001)
        assertEquals(32000.0,s.single { it.kind == Kind.PERSONAL }.metres,0.001)
        assertTrue(runCatching { repo.start(Kind.SWIGGY) }.isFailure)
        assertTrue(runCatching { repo.start(Kind.RIDE) }.isFailure)
        repo.interrupt()
        assertTrue(repo.dao.openSessions().all { it.status == "PAUSED" })
        val saved = repo.snapshot()
        repo.resume()
        assertEquals(saved.sessions.sumOf { it.metres },repo.snapshot().sessions.sumOf { it.metres },0.0)
        repo.stop(s.single { it.kind == Kind.RAPIDO }.id,now+30000)
        assertTrue(repo.dao.allSessions().filter { it.kind != Kind.PERSONAL }.all { it.status == "DONE" })
        repo.stop(s.single { it.kind == Kind.PERSONAL }.id,now+30000)
        val end = repo.snapshot()
        Backup.validate(end)
        repo.restore(Backup.decode(Backup.encode(end))); repo.restore(Backup.decode(Backup.encode(end)))
        assertEquals(3,repo.dao.allSessions().size)
        repo.delete("session",s.single { it.kind == Kind.RAPIDO }.id)
        assertEquals(1,repo.dao.allSessions().size)
    }
    @Test fun manualRecordsAndMidnightSlices() = runBlocking {
        val zone = ZoneId.systemDefault()
        val day = LocalDate.now()
        val begin = day.atTime(23,59).atZone(zone).toInstant().toEpochMilli()
        repo.start(Kind.SWIGGY,begin); repo.start(Kind.ORDER,begin)
        repo.distance(begin,begin+120000,2000.0); repo.tick(120000,begin+120000)
        repo.stop(repo.dao.openSessions().single { it.kind == Kind.SWIGGY }.id,begin+120000)
        val r = repo.snapshot()
        assertEquals(4,r.slices.size)
        assertEquals(4000.0,r.slices.sumOf { it.metres },0.01)
        assertEquals(240000,r.slices.sumOf { it.durationMs })
        repo.earnings(Earning(day.toString(),100,200)); repo.earnings(Earning(day.toString(),400,500))
        assertEquals(1,repo.dao.allEarnings().size); assertEquals(400,repo.dao.allEarnings().single().rapidoPaise)
        val expense = Expense(day = day.toString(),time = "10:00",paise = 10000)
        repo.expense(expense); repo.expense(expense.copy(paise = 20000)); assertEquals(20000,repo.dao.allExpenses().single().paise)
        assertTrue(runCatching { repo.start(Kind.RIDE) }.isFailure)
        repo.start(Kind.PERSONAL)
        assertTrue(runCatching { repo.delete("session",repo.dao.openSessions().single().id) }.isFailure)
    }
    @Test fun roomPersistsAcrossReopen() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "persistence-${System.nanoTime()}.db"
        val one = Room.databaseBuilder(ctx,RiderDatabase::class.java,name).build()
        one.dao().save(Earning("2026-12-22",12345,67890)); one.close()
        val two = Room.databaseBuilder(ctx,RiderDatabase::class.java,name).build()
        assertEquals(12345,two.dao().allEarnings().single().rapidoPaise); two.close(); ctx.deleteDatabase(name); Unit
    }
}

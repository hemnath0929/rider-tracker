package com.ridertracker

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class DomainTest {
    private fun session(id: String, kind: String, parent: String? = null, metres: Double = 0.0) = Session(id,kind,parent,if(parent == null) 0 else 1,1_700_000_000_000,endMs = 1_700_000_100_000,endDay = "2026-12-22",status = "DONE",metres = metres,zone = "Asia/Kolkata")
    @Test fun geodesicDistance() {
        assertEquals(0.0,geodesic(13.0,80.0,13.0,80.0),0.001)
        assertEquals(111195.0,geodesic(0.0,0.0,1.0,0.0),2.0)
        assertEquals(22239.0,geodesic(0.0,179.9,0.0,-179.9),2.0)
    }
    @Test fun filtersBadAndDuplicateFixes() {
        val f = GpsFilter(); val a = Fix(13.0,80.0,5f,10000,100000)
        assertEquals(0.0,f.accept(a,10000).metres,0.0)
        assertEquals(0.0,f.accept(a,10001).metres,0.0)
        assertEquals(0.0,f.accept(a.copy(elapsedMs = 11000,lat = 14.0),11000).metres,0.0)
        assertEquals(0.0,f.accept(a.copy(elapsedMs = 12000,accuracy = 80f),12000).metres,0.0)
        assertEquals(0.0,f.accept(a.copy(elapsedMs = 13000),40000).metres,0.0)
    }
    @Test fun filtersStationaryAndAcceptsMotion() {
        val f = GpsFilter(); val a = Fix(13.0,80.0,5f,10000,100000)
        f.accept(a,10000)
        assertEquals(0.0,f.accept(a.copy(lat = 13.00001,elapsedMs = 13000,speed = 0f),13000).metres,0.0)
        assertTrue(f.accept(a.copy(lat = 13.001,elapsedMs = 20000,speed = 11f),20000).metres > 100)
    }
    @Test fun doesNotBridgeGpsOutage() {
        val f = GpsFilter(); f.accept(Fix(13.0,80.0,5f,10000,0),10000)
        assertEquals(0.0,f.accept(Fix(13.01,80.0,5f,60000,0),60000).metres,0.0)
        f.reset(); assertEquals(0.0,f.accept(Fix(13.02,80.0,5f,63000,0),63000).metres,0.0)
    }
    @Test fun noDoubleCountingAndPlatformIsolation() {
        val s = listOf(session("r",Kind.RAPIDO,metres = 32000.0),session("ride",Kind.RIDE,"r",5000.0),session("s",Kind.SWIGGY,metres = 12000.0),session("order",Kind.ORDER,"s",3000.0),session("p",Kind.PERSONAL,metres = 32000.0))
        val slices = s.map { DailySlice(it.id,"2026-12-22",it.metres,3600000) }
        val t = aggregate(s,slices,emptyList(),emptyList(),LocalDate.parse("2026-12-22"),LocalDate.parse("2026-12-22"))
        assertEquals(32000.0,t.rapidoM,0.0); assertEquals(12000.0,t.swiggyM,0.0); assertEquals(44000.0,t.workM,0.0)
        assertEquals(32000.0,t.personalM,0.0); assertEquals(1,t.rides); assertEquals(1,t.orders); assertEquals(7200000,t.workMs)
    }
    @Test fun midnightAndDstSplitWithoutDuplication() {
        val z = ZoneId.of("Asia/Kolkata")
        val from = LocalDateTime.parse("2026-12-21T23:50:00").atZone(z).toInstant().toEpochMilli()
        val p = splitDays(from,from+1200000,z)
        assertEquals(listOf("2026-12-21","2026-12-22"),p.map { it.day }); assertEquals(1.0,p.sumOf { it.fraction },1e-9); assertEquals(0.5,p[0].fraction,1e-9)
        val dst = ZoneId.of("America/New_York")
        val d = LocalDate.parse("2026-03-08").atStartOfDay(dst).toInstant().toEpochMilli()
        assertEquals(1.0,splitDays(d,d+23*3600000,dst).single().fraction,0.0)
    }
    @Test fun weeklyCurrencyAndPetrol() {
        val e = listOf(Earning("2026-12-21",moneyInput("100.10"),moneyInput("200.20")),Earning("2026-12-27",10000,5000),Earning("2026-12-28",99999,0))
        val p = listOf(Expense(day = "2026-12-21",time = "10:00",paise = moneyInput("99.99")),Expense(day = "2026-12-21",time = "12:00",paise = 1000))
        val t = aggregate(emptyList(),emptyList(),p,e,LocalDate.parse("2026-12-21"),LocalDate.parse("2026-12-27"))
        assertEquals(45030,t.earnings); assertEquals(10999,t.petrolPaise); assertEquals(34031,t.balance)
        assertEquals("₹0.30",rupees(moneyInput("0.10")+moneyInput("0.20")))
    }
    @Test fun invalidAmountsAndMileage() {
        listOf("-1","1.001","NaN","1e2","").forEach { assertTrue(runCatching { moneyInput(it) }.isFailure) }
        assertNull(mileage(10000.0,null)); assertNull(mileage(10000.0,0.0)); assertEquals(40.0,mileage(200000.0,5.0)!!,0.0)
    }
    @Test fun backupRoundTripAndCsv() {
        val s = session("r",Kind.RAPIDO,metres = 32000.0)
        val r = Records(listOf(s),listOf(DailySlice(s.id,"2026-12-22",32000.0,0)),listOf(Expense(day = "2026-12-22",time = "10:00",paise = 10000,notes = "pump, \"one\"")),listOf(Earning("2026-12-22",100,200)))
        assertEquals(r,Backup.decode(Backup.encode(r)))
        assertTrue(Backup.csv(r).contains("pump, \"\"one\"\""))
        assertTrue(runCatching { Backup.decode(Backup.encode(r).replace("\"schemaVersion\": 2","\"schemaVersion\": 99")) }.isFailure)
        assertTrue(runCatching { Backup.decode("{broken") }.isFailure)
    }
    @Test fun backupRejectsOrphansAndDuplicateDates() {
        val orphan = session("x",Kind.RIDE,"missing",5000.0)
        assertTrue(runCatching { Backup.validate(Records(sessions = listOf(orphan))) }.isFailure)
        val e = Earning("2026-12-22",1,2)
        assertTrue(runCatching { Backup.validate(Records(earnings = listOf(e,e))) }.isFailure)
    }
    @Test fun amountOnlyExpenseUsesLatestCompletedPersonalSession() {
        val early = session("p1",Kind.PERSONAL).copy(endMs = 1_700_000_100_000)
        val latest = session("p2",Kind.PERSONAL).copy(startMs = 1_700_000_200_000,endMs = 1_700_000_300_000)
        val wrongPlatform = session("r",Kind.RAPIDO).copy(endMs = 1_700_000_400_000)
        val unfinished = session("p3",Kind.PERSONAL).copy(status = "ACTIVE",endMs = null,endDay = null)
        val wrongDate = latest.copy(id = "other",endDay = "2026-12-21",endMs = 1_700_000_500_000)
        val e = amountOnlyExpense("150.25","2026-12-22",listOf(early,latest,wrongPlatform,unfinished,wrongDate))
        assertEquals(15025,e.paise); assertEquals("",e.time)
        assertEquals(latest.startMs,e.trackingStartMs); assertEquals(latest.endMs,e.trackingEndMs)
    }
    @Test fun amountOnlyExpenseEmptyStateAndLegacyEdit() {
        val e = amountOnlyExpense("100","2026-12-22",emptyList())
        assertNull(e.trackingStartMs); assertNull(e.trackingEndMs)
        val old = e.copy(time = "09:15",litres = 2.0,notes = "legacy",odometerKm = 12345.0)
        val updated = amountOnlyExpense("200","2026-12-22",emptyList(),old)
        assertEquals(20000,updated.paise); assertEquals(old.notes,updated.notes); assertEquals(old.litres,updated.litres); assertEquals(old.time,updated.time); assertEquals(old.odometerKm,updated.odometerKm)
        listOf("0","-1","","1.001").forEach { assertTrue(runCatching { amountOnlyExpense(it,"2026-12-22",emptyList()) }.isFailure) }
    }
}

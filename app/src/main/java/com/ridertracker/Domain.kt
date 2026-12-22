package com.ridertracker

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.*
import kotlin.math.*

object Kind {
    const val RAPIDO = "RAPIDO"
    const val SWIGGY = "SWIGGY"
    const val PERSONAL = "PERSONAL"
    const val RIDE = "RIDE"
    const val ORDER = "ORDER"
    val all = setOf(RAPIDO, SWIGGY, PERSONAL, RIDE, ORDER)
    fun child(k: String) = if (k == RAPIDO) RIDE else ORDER
    fun isWork(k: String) = k == RAPIDO || k == SWIGGY
}

fun moneyInput(value: String): Long {
    require(value.matches(Regex("\\d{1,9}(\\.\\d{1,2})?"))) { "Enter a positive amount with up to two decimal places." }
    return BigDecimal(value).movePointRight(2).longValueExact()
}
fun rupees(paise: Long) = "₹${BigDecimal.valueOf(paise, 2).toPlainString()}"
fun km(metres: Double) = "%.2f km".format(metres / 1000)
fun duration(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    return "%02d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
}
fun mileage(distanceMetres: Double, litres: Double?): Double? =
    if (litres != null && litres.isFinite() && litres > 0 && distanceMetres.isFinite() && distanceMetres > 0) distanceMetres / 1000 / litres else null

fun latestPetrolSession(sessions: List<Session>, day: String): Session? = sessions
    .filter { it.kind == Kind.PERSONAL && it.status == "DONE" && it.endDay == day && it.endMs != null }
    .maxByOrNull { it.endMs!! }

fun amountOnlyExpense(amount: String, day: String, sessions: List<Session>, existing: Expense? = null): Expense {
    LocalDate.parse(day)
    val paise = moneyInput(amount)
    require(paise > 0) { "Expense must be greater than zero." }
    val latest = latestPetrolSession(sessions, day)
    return (existing ?: Expense(day = day, time = "", paise = paise)).copy(
        paise = paise,
        trackingStartMs = existing?.trackingStartMs ?: latest?.startMs,
        trackingEndMs = existing?.trackingEndMs ?: latest?.endMs
    )
}

data class Fix(val lat: Double, val lon: Double, val accuracy: Float, val elapsedMs: Long, val wallMs: Long, val speed: Float = -1f)
data class FixResult(val metres: Double, val from: Fix?, val to: Fix?, val message: String)

/** A single filter feeds every active session. Never bridge an unavailable GPS interval. */
class GpsFilter {
    private var anchor: Fix? = null
    private var latest = -1L
    fun reset() { anchor = null; latest = -1 }
    fun accept(f: Fix, nowElapsed: Long): FixResult {
        fun rejected(s: String) = FixResult(0.0, null, null, s)
        if (!f.lat.isFinite() || !f.lon.isFinite() || abs(f.lat) > 90 || abs(f.lon) > 180) return rejected("Invalid GPS fix")
        if (nowElapsed - f.elapsedMs !in 0..15_000 || f.elapsedMs <= latest) return rejected("Waiting for a fresh GPS fix")
        latest = f.elapsedMs
        if (!f.accuracy.isFinite() || f.accuracy !in 0f..35f) { anchor = null; return rejected("Low GPS accuracy — distance paused") }
        val p = anchor
        if (p == null) { anchor = f; return rejected("GPS ready • ±${f.accuracy.toInt()} m") }
        val seconds = (f.elapsedMs - p.elapsedMs) / 1000.0
        if (seconds > 30) { anchor = f; return rejected("GPS recovered • unobserved gap excluded") }
        val d = geodesic(p.lat, p.lon, f.lat, f.lon)
        if (seconds <= 0 || d / seconds > 55 || f.speed > 55) return rejected("GPS jump rejected")
        val threshold = max(5.0, (p.accuracy + f.accuracy) * 0.45)
        if (d < threshold || (f.speed in 0f..0.7f && d < max(12.0, f.accuracy.toDouble()))) return rejected("Stationary • ±${f.accuracy.toInt()} m")
        anchor = f
        return FixResult(d, p, f, "GPS active • ±${f.accuracy.toInt()} m")
    }
}

/** Great-circle geodesic in metres, using the IUGG mean Earth radius. */
fun geodesic(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val a1 = Math.toRadians(lat1); val a2 = Math.toRadians(lat2)
    val a = sin((a2-a1)/2).pow(2) + cos(a1)*cos(a2)*sin(Math.toRadians(lon2-lon1)/2).pow(2)
    return 6_371_008.8 * 2 * atan2(sqrt(a.coerceIn(0.0, 1.0)), sqrt((1-a).coerceIn(0.0, 1.0)))
}

data class DayPart(val day: String, val fraction: Double)
fun splitDays(from: Long, to: Long, zone: ZoneId): List<DayPart> {
    if (to <= from) return listOf(DayPart(Instant.ofEpochMilli(to).atZone(zone).toLocalDate().toString(), 1.0))
    val out = mutableListOf<DayPart>(); var cursor = from
    while (cursor < to) {
        val date = Instant.ofEpochMilli(cursor).atZone(zone).toLocalDate()
        val end = minOf(to, date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
        out += DayPart(date.toString(), (end-cursor).toDouble()/(to-from))
        cursor = end
    }
    return out
}

data class Totals(
    val rapidoM: Double = 0.0, val swiggyM: Double = 0.0, val personalM: Double = 0.0,
    val rapidoMs: Long = 0, val swiggyMs: Long = 0, val rides: Int = 0, val orders: Int = 0,
    val rapidoPaise: Long = 0, val swiggyPaise: Long = 0, val petrolPaise: Long = 0
) {
    val workM get() = rapidoM + swiggyM
    val workMs get() = rapidoMs + swiggyMs
    val earnings get() = rapidoPaise + swiggyPaise
    val balance get() = earnings - petrolPaise
}

/** Only top-level work sessions enter work totals. Children and personal GPS never add to work. */
fun aggregate(sessions: List<Session>, slices: List<DailySlice>, expenses: List<Expense>, earnings: List<Earning>, start: LocalDate, end: LocalDate): Totals {
    val range = start.toString()..end.toString()
    val byId = sessions.associateBy { it.id }
    val selected = slices.filter { it.day in range }
    fun distance(k: String) = selected.filter { byId[it.sessionId]?.kind == k }.sumOf { it.metres }
    fun time(k: String) = selected.filter { byId[it.sessionId]?.kind == k }.sumOf { it.durationMs }
    fun count(k: String) = sessions.count { it.kind == k && it.status == "DONE" && it.endDay != null && it.endDay in range }
    val e = earnings.filter { it.day in range }
    return Totals(distance(Kind.RAPIDO), distance(Kind.SWIGGY), distance(Kind.PERSONAL), time(Kind.RAPIDO), time(Kind.SWIGGY), count(Kind.RIDE), count(Kind.ORDER), e.sumOf { it.rapidoPaise }, e.sumOf { it.swiggyPaise }, expenses.filter { it.day in range }.sumOf { it.paise })
}

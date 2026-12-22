package com.ridertracker

import org.json.JSONArray
import org.json.JSONObject
import java.time.*
import kotlin.math.abs

object Backup {
    const val VERSION = 2
    private fun <T> array(items: List<T>, encode: (T) -> JSONObject) = JSONArray().apply { items.forEach { put(encode(it)) } }
    private fun obj(vararg fields: Pair<String, Any?>) = JSONObject().apply { fields.forEach { (k,v) -> put(k,v ?: JSONObject.NULL) } }
    fun encode(r: Records): String = obj(
        "application" to "RIDER TRACKER", "schemaVersion" to VERSION, "exportedAt" to Instant.now().toString(),
        "sessions" to array(r.sessions) { s -> obj("id" to s.id,"kind" to s.kind,"parentId" to s.parentId,"number" to s.number,"startMs" to s.startMs,"endMs" to s.endMs,"endDay" to s.endDay,"status" to s.status,"metres" to s.metres,"durationMs" to s.durationMs,"checkpointMs" to s.checkpointMs,"zone" to s.zone,"interrupted" to s.interrupted) },
        "slices" to array(r.slices) { obj("sessionId" to it.sessionId,"day" to it.day,"metres" to it.metres,"durationMs" to it.durationMs) },
        "expenses" to array(r.expenses) { obj("id" to it.id,"day" to it.day,"time" to it.time,"paise" to it.paise,"litres" to it.litres,"pricePaise" to it.pricePaise,"odometerKm" to it.odometerKm,"notes" to it.notes,"trackingStartMs" to it.trackingStartMs,"trackingEndMs" to it.trackingEndMs) },
        "earnings" to array(r.earnings) { obj("day" to it.day,"rapidoPaise" to it.rapidoPaise,"swiggyPaise" to it.swiggyPaise) },
        "fuel" to array(r.fuel) { obj("id" to it.id,"day" to it.day,"distanceMetres" to it.distanceMetres,"consumedLitres" to it.consumedLitres,"method" to it.method,"notes" to it.notes) }
    ).toString(2)
    private fun JSONObject.stringOrNull(k: String) = if(isNull(k)) null else getString(k)
    private fun JSONObject.longOrNull(k: String) = if(isNull(k)) null else getLong(k)
    private fun JSONObject.doubleOrNull(k: String) = if(isNull(k)) null else getDouble(k)
    private fun <T> JSONObject.read(k: String, decode: (JSONObject)->T): List<T> {
        val a = getJSONArray(k); require(a.length() <= 200_000) { "Backup has too many records." }
        return (0 until a.length()).map { decode(a.getJSONObject(it)) }
    }
    fun decode(text: String): Records {
        require(text.length <= 20_000_000) { "Backup is too large (20 MB maximum)." }
        val o = JSONObject(text)
        require(o.getString("application") == "RIDER TRACKER" && o.getInt("schemaVersion") in 1..VERSION) { "Unsupported backup schema." }
        return Records(
            o.read("sessions") { Session(it.getString("id"),it.getString("kind"),it.stringOrNull("parentId"),it.getInt("number"),it.getLong("startMs"),it.longOrNull("endMs"),it.stringOrNull("endDay"),it.getString("status"),it.getDouble("metres"),it.getLong("durationMs"),it.getLong("checkpointMs"),it.getString("zone"),it.getBoolean("interrupted")) },
            o.read("slices") { DailySlice(it.getString("sessionId"),it.getString("day"),it.getDouble("metres"),it.getLong("durationMs")) },
            o.read("expenses") { Expense(it.getString("id"),it.getString("day"),it.getString("time"),it.getLong("paise"),it.doubleOrNull("litres"),it.longOrNull("pricePaise"),it.doubleOrNull("odometerKm"),it.getString("notes"),it.longOrNull("trackingStartMs"),it.longOrNull("trackingEndMs")) },
            o.read("earnings") { Earning(it.getString("day"),it.getLong("rapidoPaise"),it.getLong("swiggyPaise")) },
            o.read("fuel") { FuelMeasurement(it.getString("id"),it.getString("day"),it.getDouble("distanceMetres"),it.getDouble("consumedLitres"),it.getString("method"),it.getString("notes")) }
        ).also { validate(it) }
    }
    fun validate(r: Records) {
        fun check(ok: Boolean) = require(ok) { "Backup contains invalid or inconsistent records." }
        fun validDay(s: String) { LocalDate.parse(s) }
        fun ids(items: List<String>) { check(items.all { it.isNotBlank() && it.length <= 128 }); check(items.distinct().size == items.size) }
        ids(r.sessions.map { it.id }); ids(r.expenses.map { it.id }); ids(r.fuel.map { it.id }); ids(r.earnings.map { it.day })
        val byId = r.sessions.associateBy { it.id }
        r.sessions.forEach { s ->
            check(s.kind in Kind.all && s.status in setOf("ACTIVE","PAUSED","DONE"))
            check(s.metres.isFinite() && s.metres >= 0 && s.durationMs >= 0 && s.startMs > 0 && s.checkpointMs >= s.startMs)
            ZoneId.of(s.zone)
            check((s.status == "DONE") == (s.endMs != null && s.endDay != null))
            s.endMs?.let { check(it >= s.startMs) }; s.endDay?.let { validDay(it) }
            if (s.kind == Kind.RIDE || s.kind == Kind.ORDER) {
                val p = byId[s.parentId]; check(p != null)
                check(p!!.kind == if(s.kind == Kind.RIDE) Kind.RAPIDO else Kind.SWIGGY)
                check(s.number > 0 && s.startMs >= p.startMs && (p.endMs == null || s.endMs != null && s.endMs <= p.endMs))
                check(p.status != "DONE" || s.status == "DONE")
            } else check(s.parentId == null && s.number == 0)
        }
        val open = r.sessions.filter { it.status != "DONE" }
        check(open.map { it.kind }.distinct().size == open.size && open.count { Kind.isWork(it.kind) } <= 1)
        check(r.sessions.filter { it.parentId != null }.map { "${it.parentId}/${it.number}" }.distinct().size == r.sessions.count { it.parentId != null })
        check(r.slices.map { it.sessionId to it.day }.distinct().size == r.slices.size)
        r.slices.forEach { check(it.sessionId in byId && it.metres.isFinite() && it.metres >= 0 && it.durationMs >= 0); validDay(it.day) }
        r.sessions.forEach { s ->
            val parts = r.slices.filter { it.sessionId == s.id }
            check(abs(parts.sumOf { it.metres } - s.metres) < 0.1 && parts.sumOf { it.durationMs } == s.durationMs)
            check(r.sessions.filter { it.parentId == s.id }.sumOf { it.metres } <= s.metres + 0.1)
        }
        r.expenses.forEach { validDay(it.day); if(it.time.isNotBlank()) LocalTime.parse(it.time); check(it.paise in 1..99_999_999_999L); check(it.litres == null || it.litres.isFinite() && it.litres > 0); check(it.pricePaise == null || it.pricePaise > 0); check(it.odometerKm == null || it.odometerKm.isFinite() && it.odometerKm >= 0); check((it.trackingStartMs == null) == (it.trackingEndMs == null)); if(it.trackingStartMs != null) check(it.trackingStartMs > 0 && it.trackingEndMs!! >= it.trackingStartMs) }
        r.earnings.forEach { validDay(it.day); check(it.rapidoPaise in 0..99_999_999_999L && it.swiggyPaise in 0..99_999_999_999L) }
        r.fuel.forEach { validDay(it.day); check(mileage(it.distanceMetres,it.consumedLitres) != null && it.method in setOf("MEASURED","FULL_TANK")) }
    }
    fun csv(r: Records): String {
        fun row(vararg cells: Any?) = cells.joinToString(",") { "\"${(it?.toString() ?: "").replace("\"","\"\"").let { v -> if(v.startsWith("=") || v.startsWith("+") || v.startsWith("-") || v.startsWith("@")) "'$v" else v }}\"" } + "\r\n"
        return buildString {
            append(row("record_type","id_or_date","platform","parent_id","number","start_or_date","end_or_time","metres","duration_ms","rapido_paise","swiggy_paise","petrol_paise","litres","price_paise","odometer_km","notes","status","tracking_start_ms","tracking_end_ms"))
            r.sessions.forEach { append(row("session",it.id,it.kind,it.parentId,it.number,it.startMs,it.endMs,it.metres,it.durationMs,"","","","","","","",it.status)) }
            r.expenses.forEach { append(row("expense",it.id,"","","",it.day,it.time,"","","","",it.paise,it.litres,it.pricePaise,it.odometerKm,it.notes,"",it.trackingStartMs,it.trackingEndMs)) }
            r.earnings.forEach { append(row("earning",it.day,"","","",it.day,"","","",it.rapidoPaise,it.swiggyPaise)) }
            r.fuel.forEach { append(row("fuel",it.id,it.method,"","",it.day,"",it.distanceMetres,"","","","",it.consumedLitres,"","",it.notes)) }
        }
    }
}

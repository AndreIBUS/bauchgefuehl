package de.bauchgefuehl.app.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.*
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.*
import kotlin.reflect.KClass

/** Liest Tageswerte aus Health Connect (Samsung Health, Fitbit, Google Fit u. a. schreiben dort hinein). Nur lesend. */
object Health {
    val PERMISSIONS = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(SleepSessionRecord::class),
        HealthPermission.getReadPermission(RestingHeartRateRecord::class),
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getReadPermission(HeartRateVariabilityRmssdRecord::class),
        HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
    )

    fun available(c: Context) = HealthConnectClient.getSdkStatus(c) == HealthConnectClient.SDK_AVAILABLE
    fun needsUpdate(c: Context) = HealthConnectClient.getSdkStatus(c) == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED

    suspend fun granted(c: Context): Set<String> =
        if (!available(c)) emptySet() else runCatching { HealthConnectClient.getOrCreate(c).permissionController.getGrantedPermissions() }.getOrDefault(emptySet())

    private suspend fun <T : Record> readAll(client: HealthConnectClient, type: KClass<T>, from: Instant, to: Instant): List<T> {
        val out = mutableListOf<T>(); var token: String? = null
        do {
            val r = client.readRecords(ReadRecordsRequest(type, TimeRangeFilter.between(from, to), pageToken = token))
            out += r.records; token = r.pageToken
        } while (!token.isNullOrEmpty())
        return out
    }

    data class Night(val date: LocalDate, val minutes: Int, val sources: Set<String>, val sessions: Int)

    private val AWAKE = setOf(SleepSessionRecord.STAGE_TYPE_AWAKE, SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED, SleepSessionRecord.STAGE_TYPE_OUT_OF_BED)

    /**
     * Fasst Schlafeinträge pro Nacht zusammen (Tag des Aufwachens; Nickerchen tagsüber zählen zum selben Tag).
     * Überlappende Einträge aus mehreren Apps (z. B. Uhr und Handy) werden nicht doppelt gezählt, Wachphasen abgezogen.
     */
    fun nights(sessions: List<SleepSessionRecord>, zone: ZoneId): List<Night> =
        sessions.groupBy { it.endTime.atZone(zone).toLocalDate() }.map { (d, l) ->
            val sleep = merge(l.map { it.startTime to it.endTime })
            val awake = merge(l.flatMap { s -> s.stages.filter { it.stage in AWAKE }.map { it.startTime to it.endTime } })
            val min = (total(sleep) - total(intersect(sleep, awake))).toMinutes().toInt()
            Night(d, min, l.map { it.metadata.dataOrigin.packageName }.toSet(), l.size)
        }.sortedBy { it.date }

    private fun merge(iv: List<Pair<Instant, Instant>>): List<Pair<Instant, Instant>> {
        val out = mutableListOf<Pair<Instant, Instant>>()
        for (p in iv.filter { it.second > it.first }.sortedBy { it.first }) {
            val last = out.lastOrNull()
            if (last != null && p.first <= last.second) out[out.size - 1] = last.first to maxOf(last.second, p.second) else out += p
        }
        return out
    }
    private fun intersect(a: List<Pair<Instant, Instant>>, b: List<Pair<Instant, Instant>>) =
        a.flatMap { x -> b.mapNotNull { y -> val s = maxOf(x.first, y.first); val e = minOf(x.second, y.second); if (e > s) s to e else null } }
    private fun total(iv: List<Pair<Instant, Instant>>) = iv.fold(Duration.ZERO) { acc, p -> acc + Duration.between(p.first, p.second) }

    /** Schlaf der letzten [days] Nächte mit Herkunft – zum Prüfen, ob alles ankommt. */
    suspend fun sleepCheck(c: Context, days: Int = 14): List<Night> {
        val zone = ZoneId.systemDefault(); val today = LocalDate.now()
        val from = today.minusDays(days.toLong() + 1).atStartOfDay(zone).toInstant(); val to = today.plusDays(1).atStartOfDay(zone).toInstant()
        val found = nights(readAll(HealthConnectClient.getOrCreate(c), SleepSessionRecord::class, from, to), zone).associateBy { it.date }
        return (0 until days).map { today.minusDays(it.toLong()) }.map { found[it] ?: Night(it, 0, emptySet(), 0) }
    }

    /** Rohdaten von heute (Schritte, Kalorien) je App, zur Fehlersuche bei unplausiblen Werten. */
    suspend fun rawToday(c: Context): String {
        val client = HealthConnectClient.getOrCreate(c); val zone = ZoneId.systemDefault()
        val day = LocalDate.now(); val from = day.minusDays(1).atStartOfDay(zone).toInstant(); val to = day.plusDays(2).atStartOfDay(zone).toInstant()
        val dayStart = day.atStartOfDay(zone).toInstant(); val dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant()
        val f = java.time.format.DateTimeFormatter.ofPattern("dd.MM. HH:mm").withZone(zone)
        val sb = StringBuilder("Heute ${day}, abgefragt ${f.format(Instant.now())}\n")
        fun line(kind: String, s: Instant, e: Instant, v: String, pkg: String) =
            sb.appendLine("$kind $v · ${f.format(s)}–${f.format(e)} · ${appName(c, pkg)}")
        suspend fun <T : Record> section(t: KClass<T>, title: String, span: (T) -> Pair<Instant, Instant>, one: (T) -> Unit) {
            sb.appendLine("\n$title")
            val l = runCatching { readAll(client, t, from, to) }.getOrElse { sb.appendLine("  nicht freigegeben"); return }
            val today = l.filter { r -> span(r).let { (a, b) -> b > dayStart && a < dayEnd } }
            if (today.isEmpty()) sb.appendLine("  keine Einträge")
            // Pro App summieren, dann die größten Einzeleinträge
            today.groupBy { it.metadata.dataOrigin.packageName }.forEach { (pkg, rs) -> sb.appendLine("  ${appName(c, pkg)}: ${rs.size} Einträge") }
            today.take(400).forEach(one)
        }
        section(StepsRecord::class, "SCHRITTE", { it.startTime to it.endTime }) { line("  ", it.startTime, it.endTime, "${it.count}", it.metadata.dataOrigin.packageName) }
        section(ActiveCaloriesBurnedRecord::class, "AKTIVE KALORIEN", { it.startTime to it.endTime }) { line("  ", it.startTime, it.endTime, "${it.energy.inKilocalories.toInt()} kcal", it.metadata.dataOrigin.packageName) }
        section(TotalCaloriesBurnedRecord::class, "KALORIEN GESAMT", { it.startTime to it.endTime }) { line("  ", it.startTime, it.endTime, "${it.energy.inKilocalories.toInt()} kcal", it.metadata.dataOrigin.packageName) }
        return sb.toString()
    }

    fun appName(c: Context, pkg: String): String = runCatching {
        c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    /** Holt die letzten [days] Tage und gibt pro Tag einen Datensatz zurück. */
    suspend fun sync(c: Context, days: Int = 90): List<HealthDay> {
        val client = HealthConnectClient.getOrCreate(c)
        val ok = granted(c)
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now()
        val start = today.minusDays(days.toLong())
        val from = start.atStartOfDay(zone).toInstant(); val to = today.plusDays(1).atStartOfDay(zone).toInstant()
        val map = sortedMapOf<String, HealthDay>()
        fun upd(d: LocalDate, f: (HealthDay) -> HealthDay) { val k = d.toString(); map[k] = f(map[k] ?: HealthDay(k)) }

        if (HealthPermission.getReadPermission(StepsRecord::class) in ok) runCatching {
            val res = client.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(setOf(StepsRecord.COUNT_TOTAL),
                TimeRangeFilter.between(start.atStartOfDay(), java.time.LocalDateTime.now()), Period.ofDays(1)))
            for (b in res) b.result[StepsRecord.COUNT_TOTAL]?.let { s -> upd(b.startTime.toLocalDate()) { it.copy(steps = s) } }
        }
        if (HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class) in ok) runCatching {
            val res = client.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(setOf(TotalCaloriesBurnedRecord.ENERGY_TOTAL),
                TimeRangeFilter.between(start.atStartOfDay(), java.time.LocalDateTime.now()), Period.ofDays(1)))
            for (b in res) b.result[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.let { e -> upd(b.startTime.toLocalDate()) { it.copy(kcalTotal = e.inKilocalories) } }
        }
        if (HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class) in ok) runCatching {
            val res = client.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),
                TimeRangeFilter.between(start.atStartOfDay(), java.time.LocalDateTime.now()), Period.ofDays(1)))
            for (b in res) b.result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.let { e -> upd(b.startTime.toLocalDate()) { it.copy(kcalActive = e.inKilocalories) } }
        }
        if (HealthPermission.getReadPermission(SleepSessionRecord::class) in ok) runCatching {
            for (n in nights(readAll(client, SleepSessionRecord::class, from.minusSeconds(86400), to), zone)) upd(n.date) { it.copy(sleepMin = n.minutes) }
        }
        if (HealthPermission.getReadPermission(RestingHeartRateRecord::class) in ok) runCatching {
            for ((d, l) in readAll(client, RestingHeartRateRecord::class, from, to).groupBy { it.time.atZone(zone).toLocalDate() })
                upd(d) { it.copy(restHr = l.map { r -> r.beatsPerMinute }.average().toInt()) }
        }
        if (HealthPermission.getReadPermission(WeightRecord::class) in ok) runCatching {
            for ((d, l) in readAll(client, WeightRecord::class, from, to).groupBy { it.time.atZone(zone).toLocalDate() })
                upd(d) { it.copy(weight = l.last().weight.inKilograms) }
        }
        if (HealthPermission.getReadPermission(HeartRateVariabilityRmssdRecord::class) in ok) runCatching {
            for ((d, l) in readAll(client, HeartRateVariabilityRmssdRecord::class, from, to).groupBy { it.time.atZone(zone).toLocalDate() })
                upd(d) { it.copy(hrv = l.map { r -> r.heartRateVariabilityMillis }.average()) }
        }
        return map.values.toList()
    }
}

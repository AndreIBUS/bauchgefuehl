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
        HealthPermission.getReadPermission(MenstruationPeriodRecord::class),
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(OxygenSaturationRecord::class),
        HealthPermission.getReadPermission(BodyTemperatureRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(RespiratoryRateRecord::class),
        HealthPermission.getReadPermission(BloodGlucoseRecord::class),
        HealthPermission.getReadPermission(BloodPressureRecord::class),
    )

    /** Achtsamkeit gibt es erst in neueren Health-Connect-Versionen. */
    @androidx.annotation.OptIn(androidx.health.connect.client.feature.ExperimentalMindfulnessSessionApi::class)
    @OptIn(androidx.health.connect.client.feature.ExperimentalMindfulnessSessionApi::class)
    private fun mindPermission(c: Context): String? = runCatching {
        val st = HealthConnectClient.getOrCreate(c).features.getFeatureStatus(androidx.health.connect.client.HealthConnectFeatures.FEATURE_MINDFULNESS_SESSION)
        if (st == androidx.health.connect.client.HealthConnectFeatures.FEATURE_STATUS_AVAILABLE) HealthPermission.getReadPermission(MindfulnessSessionRecord::class) else null
    }.getOrNull()

    /** Alle Freigaben, die die App auf diesem Gerät erfragt. */
    fun permissions(c: Context): Set<String> = if (!available(c)) PERMISSIONS else PERMISSIONS + listOfNotNull(mindPermission(c))

    /** Datenarten zum Prüfen, was die eigenen Apps (Uhr, Waage, Zyklus-App) wirklich nach Health Connect schreiben. */
    private val CHECK: List<Pair<String, KClass<out Record>>> = listOf(
        "Schritte" to StepsRecord::class, "Schlaf" to SleepSessionRecord::class, "Puls" to HeartRateRecord::class,
        "Ruhepuls" to RestingHeartRateRecord::class, "HRV (Stresszeichen)" to HeartRateVariabilityRmssdRecord::class,
        "Sauerstoff (SpO₂)" to OxygenSaturationRecord::class, "Atemfrequenz" to RespiratoryRateRecord::class,
        "Körpertemperatur" to BodyTemperatureRecord::class, "Training" to ExerciseSessionRecord::class,
        "Gewicht" to WeightRecord::class, "Kalorien gesamt" to TotalCaloriesBurnedRecord::class,
        "Aktive Kalorien" to ActiveCaloriesBurnedRecord::class, "Periode" to MenstruationPeriodRecord::class, "Blutung (Zyklus)" to MenstruationFlowRecord::class,
        "Blutzucker" to BloodGlucoseRecord::class, "Blutdruck" to BloodPressureRecord::class,
    )

    data class Source(val label: String, val allowed: Boolean, val count: Int, val apps: Set<String>, val error: String? = null)

    /** Welche Datenarten der letzten 7 Tage ankommen und aus welchen Apps. */
    suspend fun sources(c: Context): List<Source> {
        val client = HealthConnectClient.getOrCreate(c); val ok = granted(c); val zone = ZoneId.systemDefault()
        val from = LocalDate.now().minusDays(7).atStartOfDay(zone).toInstant(); val to = Instant.now()
        return CHECK.map { (label, type) ->
            if (HealthPermission.getReadPermission(type) !in ok) return@map Source(label, false, 0, emptySet())
            // Puls & Co. haben viele Messpunkte je Eintrag: in kleinen Seiten lesen, sonst ist die Antwort zu groß
            val r = runCatching { readAll(client, type, from, to, pageSize = if (type == HeartRateRecord::class) 50 else 1000) }
            r.exceptionOrNull()?.let { e ->
                // Zweiter Versuch nur für den letzten Tag
                val l2 = runCatching { readAll(client, type, Instant.now().minus(Duration.ofDays(1)), to, pageSize = 20) }
                return@map l2.getOrNull()?.let { l -> Source(label, true, l.size, l.map { appName(c, it.metadata.dataOrigin.packageName) }.toSet(), "nur letzter Tag lesbar") }
                    ?: Source(label, true, 0, emptySet(), "${e.javaClass.simpleName}: ${e.message?.take(120)}")
            }
            val l = r.getOrThrow()
            if (l.isEmpty()) {
                // Nichts in 7 Tagen: wann kam zuletzt etwas? (z. B. hat die Uhr-App aufgehört zu übertragen)
                val last = runCatching {
                    var hit: String? = null; var k = 1
                    while (hit == null && k <= 12) {
                        val b = from.minus(Duration.ofDays(7L * (k - 1))); val a = b.minus(Duration.ofDays(7))
                        val rs = readAll(client, type, a, b, pageSize = 20)
                        rs.maxByOrNull { recTime(it) }?.let { rec -> hit = recTime(rec).atZone(zone).toLocalDate().let { d -> "%02d.%02d.".format(d.dayOfMonth, d.monthValue) } + " von " + appName(c, rec.metadata.dataOrigin.packageName) }
                        k++
                    }
                    hit
                }.getOrNull()
                return@map Source(label, true, 0, emptySet(), last?.let { "letzter Wert am $it" })
            }
            Source(label, true, l.size, l.map { appName(c, it.metadata.dataOrigin.packageName) }.toSet())
        }
    }

    private fun recTime(r: Record): Instant = when (r) {
        is HeartRateRecord -> r.endTime
        is RestingHeartRateRecord -> r.time
        is HeartRateVariabilityRmssdRecord -> r.time
        is OxygenSaturationRecord -> r.time
        is StepsRecord -> r.endTime
        is SleepSessionRecord -> r.endTime
        else -> r.metadata.lastModifiedTime
    }

    fun available(c: Context) = HealthConnectClient.getSdkStatus(c) == HealthConnectClient.SDK_AVAILABLE
    fun needsUpdate(c: Context) = HealthConnectClient.getSdkStatus(c) == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED

    suspend fun granted(c: Context): Set<String> =
        if (!available(c)) emptySet() else runCatching { HealthConnectClient.getOrCreate(c).permissionController.getGrantedPermissions() }.getOrDefault(emptySet())

    private suspend fun <T : Record> readAll(client: HealthConnectClient, type: KClass<T>, from: Instant, to: Instant, pageSize: Int = 1000): List<T> {
        val out = mutableListOf<T>(); var token: String? = null
        do {
            val r = client.readRecords(ReadRecordsRequest(type, TimeRangeFilter.between(from, to), pageSize = pageSize, pageToken = token))
            out += r.records; token = r.pageToken
        } while (!token.isNullOrEmpty())
        return out
    }

    data class Night(val date: LocalDate, val minutes: Int, val sources: Set<String>, val sessions: Int,
                     val start: String? = null, val end: String? = null, val wakes: Int? = null)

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
            // Nachtschlaf: Einträge, die vor 14 Uhr enden (Nickerchen am Nachmittag zählen nicht)
            val night = merge(l.filter { it.endTime.atZone(zone).hour < 14 }.map { it.startTime to it.endTime })
            val hm = { i: Instant -> i.atZone(zone).toLocalTime().let { "%02d:%02d".format(it.hour, it.minute) } }
            val nightAwake = merge(l.filter { it.endTime.atZone(zone).hour < 14 }.flatMap { s -> s.stages.filter { it.stage in AWAKE }.map { it.startTime to it.endTime } })
            val wakes = if (night.isEmpty()) null else {
                val from = night.first().first; val to = night.last().second
                // Wachphasen ab 5 Minuten, nicht am Anfang oder Ende; Lücken zwischen zwei Schlafeinträgen zählen auch
                val inner = nightAwake.filter { Duration.between(it.first, it.second).toMinutes() >= 5 && it.first > from.plusSeconds(120) && it.second < to.minusSeconds(120) }
                val gaps = night.zipWithNext().count { (a, b) -> Duration.between(a.second, b.first).toMinutes() >= 5 }
                (inner.size + gaps).takeIf { l.any { s -> s.stages.isNotEmpty() } || night.size > 1 }
            }
            Night(d, min, l.map { it.metadata.dataOrigin.packageName }.toSet(), l.size, night.firstOrNull()?.first?.let(hm), night.lastOrNull()?.second?.let(hm), wakes)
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
        val sb = StringBuilder("Bauchgefühl ${runCatching { c.packageManager.getPackageInfo(c.packageName, 0).versionName }.getOrNull()} · Heute ${day}, abgefragt ${f.format(Instant.now())}\n")
        val cmp = StringBuilder()
        runCatching {
            val now = minOf(Instant.now(), dayEnd)
            val ok = granted(c)
            suspend fun <T : Record> compare(title: String, t: KClass<T>, metric: androidx.health.connect.client.aggregate.AggregateMetric<*>, maxPerMin: Double, unit: String, span: (T) -> Span) {
                if (HealthPermission.getReadPermission(t) !in ok) return
                val agg = runCatching { client.aggregate(androidx.health.connect.client.request.AggregateRequest(setOf(metric), TimeRangeFilter.between(dayStart, now)))[metric] }.getOrNull()
                val raw = readAll(client, t, from, to).map(span).filter { it.end > dayStart && it.start < now }
                val r = bestSource(raw, dayStart, now, maxPerMin)
                fun n(x: Any?) = when (x) { is Number -> x.toLong().toString(); is androidx.health.connect.client.units.Energy -> x.inKilocalories.toLong().toString(); null -> "–"; else -> x.toString() }
                cmp.appendLine("\n$title")
                cmp.appendLine("  Summe laut Health Connect: ${n(agg)} $unit")
                cmp.appendLine("  Alle Einträge addiert: ${raw.sumOf { it.value }.toLong()} $unit")
                r.bySrc.forEach { (src, v) -> cmp.appendLine("  ${appName(c, src)}: ${v.toLong()} $unit") }
                r.dropped.forEach { cmp.appendLine("  aussortiert (Messfehler): ${it.value.toLong()} $unit · ${f.format(it.start)}–${f.format(it.end)} · ${appName(c, it.src)}") }
                cmp.appendLine("  Verwendet: ${r.value.toLong()} $unit")
            }
            compare("VERGLEICH SCHRITTE HEUTE", StepsRecord::class, StepsRecord.COUNT_TOTAL, MAX_STEPS_MIN, "") { Span(it.startTime, it.endTime, it.count.toDouble(), it.metadata.dataOrigin.packageName) }
            compare("VERGLEICH AKTIVE KALORIEN HEUTE", ActiveCaloriesBurnedRecord::class, ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL, MAX_ACTIVE_KCAL_MIN, "kcal") { Span(it.startTime, it.endTime, it.energy.inKilocalories, it.metadata.dataOrigin.packageName) }
        }.onFailure { cmp.appendLine("\nVergleich fehlgeschlagen: ${it.javaClass.simpleName} ${it.message}") }
        lastError?.let { cmp.appendLine("\nLetzter Fehler beim Abgleich: $it") }
        sb.append(cmp).appendLine("\n— Einzeleinträge —")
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

    /** Bekannte Apps, deren Namen Android ohne Sichtbarkeits-Freigabe nicht verrät. */
    private val KNOWN = mapOf(
        "com.xiaomi.wearable" to "Mi Fitness", "com.mi.health" to "Mi Health", "com.huami.watch.hmwatchmanager" to "Zepp",
        "com.xiaomi.hm.health" to "Zepp Life", "com.google.android.apps.fitness" to "Google Fit", "com.google.android.apps.healthdata" to "Health Connect",
        "com.samsung.android.app.shealth" to "Samsung Health", "com.fitbit.FitbitMobile" to "Fitbit", "com.garmin.android.apps.connectmobile" to "Garmin Connect",
        "com.withings.wiscale2" to "Withings", "com.ouraring.oura" to "Oura", "com.huawei.health" to "Huawei Health", "com.google.android.wearable.app" to "Wear OS",
        "com.urbandroid.sleep" to "Sleep as Android", "com.ultrahuman.android" to "Ultrahuman", "com.amazfit" to "Amazfit",
    )

    fun appName(c: Context, pkg: String): String {
        KNOWN[pkg]?.let { return it }
        // Schritte, die das Handy selbst zählt (Android 14+), heißen „com.android.healthconnect.phone.…“
        if (pkg.startsWith("com.android.healthconnect.phone")) return "Handy (Schrittzähler)"
        return runCatching { c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
    }

    /**
     * Perioden aus Zyklus-Apps (Health Connect): Periodeneinträge und Tage mit Blutung, zu Perioden zusammengefasst.
     * Leer, wenn nicht freigegeben. Ids „hc-Datum“, damit ein erneuter Abgleich nichts doppelt anlegt.
     */
    suspend fun periods(c: Context, days: Int = 400): List<Menses> {
        if (HealthPermission.getReadPermission(MenstruationPeriodRecord::class) !in granted(c)) return emptyList()
        val client = HealthConnectClient.getOrCreate(c); val zone = ZoneId.systemDefault(); val today = LocalDate.now()
        val from = today.minusDays(days.toLong()).atStartOfDay(zone).toInstant(); val to = today.plusDays(1).atStartOfDay(zone).toInstant()
        val recs = runCatching { readAll(client, MenstruationPeriodRecord::class, from, to) }.getOrDefault(emptyList())
            .map { it.startTime.atZone(zone).toLocalDate() to it.endTime.minusMillis(1).atZone(zone).toLocalDate() }
        val flows = runCatching { readAll(client, MenstruationFlowRecord::class, from, to) }.getOrDefault(emptyList())
            .groupBy { it.time.atZone(zone).toLocalDate() }.mapValues { (_, l) -> l.maxOf { it.flow } }
        return periodSpans(recs, flows, today).map { (a, b, f) ->
            Menses("hc-$a", a.atStartOfDay(zone).toInstant().toEpochMilli(), b?.atStartOfDay(zone)?.toInstant()?.toEpochMilli(), f, src = "hc")
        }
    }

    /** Fasst Periodeneinträge und Blutungstage (Lücke ≤ 1 Tag) zusammen. Ende null, wenn die Blutung bis gestern/heute reicht. */
    fun periodSpans(recs: List<Pair<LocalDate, LocalDate>>, flows: Map<LocalDate, Int>, today: LocalDate): List<Triple<LocalDate, LocalDate?, Int?>> {
        val days = sortedSetOf<LocalDate>()
        for ((a, b) in recs) { var d = a; while (!d.isAfter(b)) { days += d; d = d.plusDays(1) } }
        days += flows.keys
        val spans = mutableListOf<Pair<LocalDate, LocalDate>>()
        for (d in days) { val l = spans.lastOrNull(); if (l != null && !d.isAfter(l.second.plusDays(2))) spans[spans.lastIndex] = l.first to d else spans += d to d }
        return spans.map { (a, b) ->
            val f = flows.filterKeys { !it.isBefore(a) && !it.isAfter(b) }.values.filter { it in 1..3 }.maxOrNull()
            val running = !b.isBefore(today.minusDays(1)) && recs.none { (_, e) -> e == b && e.isBefore(today) }
            Triple(a, if (running) null else b, f)
        }
    }


    /** Ein Messwert über einen Zeitraum (Schritte, kcal). */
    data class Span(val start: Instant, val end: Instant, val value: Double, val src: String = "")

    /** Obergrenzen pro Minute, darüber ist ein Eintrag ein Messfehler (z. B. 3352 kcal in 30 Minuten). */
    const val MAX_STEPS_MIN = 300.0
    const val MAX_ACTIVE_KCAL_MIN = 25.0
    const val MAX_TOTAL_KCAL_MIN = 30.0

    fun plausible(s: Span, maxPerMin: Double): Boolean {
        val min = Duration.between(s.start, s.end).toMillis() / 60000.0
        return s.value <= maxPerMin * maxOf(min, 1.0)
    }

    /** Ergebnis je Tag: verwendeter Wert, Werte je App, aussortierte Messfehler. */
    data class DayValue(val value: Double, val bySrc: Map<String, Double>, val dropped: List<Span>)

    /**
     * Tageswert ohne Doppelzählung: Messfehler raus, je App Überlappungen nur einmal zählen,
     * dann die App mit dem höchsten Wert nehmen (Uhr und Handy werden nicht addiert).
     */
    fun bestSource(spans: List<Span>, from: Instant, to: Instant, maxPerMin: Double): DayValue {
        val (ok, bad) = spans.partition { plausible(it, maxPerMin) }
        val by = ok.groupBy { it.src }.mapValues { (_, l) -> dedupTotal(l, from, to) }.filterValues { it > 0 }
        return DayValue(by.values.maxOrNull() ?: 0.0, by, bad.filter { it.end > from && it.start < to })
    }

    /** Letzter Fehler beim Nachrechnen (für die Rohdaten-Prüfung). */
    @Volatile var lastError: String? = null

    /**
     * Summe ohne Doppelzählung: Überlappen sich Einträge (dieselbe App schreibt Zeiträume mehrfach,
     * Handy und Uhr zählen gleichzeitig), zählt pro Zeitabschnitt nur der Eintrag mit der höchsten Rate.
     * Einträge werden auf [from, to) zugeschnitten und anteilig gerechnet.
     */
    fun dedupTotal(spans: List<Span>, from: Instant, to: Instant): Double {
        data class Ev(val t: Long, val add: Boolean, val rate: Double)
        val evs = mutableListOf<Ev>()
        val f = from.toEpochMilli(); val e = to.toEpochMilli()
        var points = 0.0
        for (s in spans) {
            val a = s.start.toEpochMilli(); val b = s.end.toEpochMilli()
            if (b <= a) { if (a in f until e) points = maxOf(points, s.value); continue }
            val ca = maxOf(a, f); val cb = minOf(b, e)
            if (cb <= ca || s.value <= 0) continue
            val rate = s.value / (b - a)
            evs += Ev(ca, true, rate); evs += Ev(cb, false, rate)
        }
        if (evs.isEmpty()) return points
        evs.sortWith(compareBy<Ev> { it.t }.thenBy { it.add })
        val active = java.util.TreeMap<Double, Int>()
        var total = 0.0; var last = evs.first().t
        for (ev in evs) {
            if (ev.t > last && active.isNotEmpty()) total += active.lastKey() * (ev.t - last)
            last = ev.t
            if (ev.add) active.merge(ev.rate, 1, Int::plus)
            else active.compute(ev.rate) { _, n -> if (n == null || n <= 1) null else n - 1 }
        }
        return total + points
    }

    /** Tageswerte der letzten [days] Tage aus Rohdaten, ohne Doppelzählung, heute nur bis jetzt. */
    private suspend fun dailyDedup(client: HealthConnectClient, days: Int, zone: ZoneId, maxPerMin: Double, read: suspend (Instant, Instant) -> List<Span>): Map<LocalDate, Double> {
        val today = LocalDate.now(zone); val now = Instant.now()
        val from = today.minusDays(days.toLong()).atStartOfDay(zone).toInstant(); val to = today.plusDays(1).atStartOfDay(zone).toInstant()
        val all = read(from.minusSeconds(86400), to)
        return (0..days).associate { i ->
            val d = today.minusDays(i.toLong())
            val a = d.atStartOfDay(zone).toInstant(); val b = minOf(d.plusDays(1).atStartOfDay(zone).toInstant(), now)
            d to bestSource(all.filter { it.end > a && it.start < b }, a, b, maxPerMin).value
        }.filterValues { it > 0 }
    }

    /** Lädt Schritte und Kalorien der letzten Tage aus den Einzeleinträgen (gegen doppelt geschriebene Daten). */
    private suspend fun stepsKcal(client: HealthConnectClient, ok: Set<String>, zone: ZoneId, days: Int = 14): Triple<Map<LocalDate, Double>, Map<LocalDate, Double>, Map<LocalDate, Double>> {
        fun <T> attempt(what: String, f: suspend () -> T): suspend () -> T? = { runCatching { f() }.onFailure { lastError = "$what: ${it.javaClass.simpleName} ${it.message}" }.getOrNull() }
        val steps = if (HealthPermission.getReadPermission(StepsRecord::class) in ok) attempt("Schritte") {
            dailyDedup(client, days, zone, MAX_STEPS_MIN) { a, b -> readAll(client, StepsRecord::class, a, b).map { Span(it.startTime, it.endTime, it.count.toDouble(), it.metadata.dataOrigin.packageName) } } }() else null
        val active = if (HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class) in ok) attempt("Aktive Kalorien") {
            dailyDedup(client, days, zone, MAX_ACTIVE_KCAL_MIN) { a, b -> readAll(client, ActiveCaloriesBurnedRecord::class, a, b).map { Span(it.startTime, it.endTime, it.energy.inKilocalories, it.metadata.dataOrigin.packageName) } } }() else null
        val total = if (HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class) in ok) attempt("Gesamtkalorien") {
            dailyDedup(client, days, zone, MAX_TOTAL_KCAL_MIN) { a, b -> readAll(client, TotalCaloriesBurnedRecord::class, a, b).map { Span(it.startTime, it.endTime, it.energy.inKilocalories, it.metadata.dataOrigin.packageName) } } }() else null
        return Triple(steps.orEmpty(), active.orEmpty(), total.orEmpty())
    }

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
                TimeRangeFilter.between(start.atStartOfDay(), java.time.LocalDateTime.now()), java.time.Period.ofDays(1)))
            for (b in res) b.result[StepsRecord.COUNT_TOTAL]?.let { s -> upd(b.startTime.toLocalDate()) { it.copy(steps = s) } }
        }
        if (HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class) in ok) runCatching {
            val res = client.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(setOf(TotalCaloriesBurnedRecord.ENERGY_TOTAL),
                TimeRangeFilter.between(start.atStartOfDay(), java.time.LocalDateTime.now()), java.time.Period.ofDays(1)))
            for (b in res) b.result[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.let { e -> upd(b.startTime.toLocalDate()) { it.copy(kcalTotal = e.inKilocalories) } }
        }
        if (HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class) in ok) runCatching {
            val res = client.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),
                TimeRangeFilter.between(start.atStartOfDay(), java.time.LocalDateTime.now()), java.time.Period.ofDays(1)))
            for (b in res) b.result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.let { e -> upd(b.startTime.toLocalDate()) { it.copy(kcalActive = e.inKilocalories) } }
        }
        // Letzte 14 Tage aus Einzeleinträgen nachrechnen: manche Apps (z. B. Mi Fitness) schreiben Zeiträume
        // mehrfach, die Summe von Health Connect zählt sie dann doppelt und dreifach.
        runCatching {
            val (st, ac, tt) = stepsKcal(client, ok, zone)
            st.forEach { (d, v) -> upd(d) { it.copy(steps = v.toLong()) } }
            ac.forEach { (d, v) -> upd(d) { it.copy(kcalActive = v) } }
            tt.forEach { (d, v) -> upd(d) { it.copy(kcalTotal = v) } }
        }
        if (HealthPermission.getReadPermission(SleepSessionRecord::class) in ok) runCatching {
            for (n in nights(readAll(client, SleepSessionRecord::class, from.minusSeconds(86400), to), zone)) upd(n.date) { it.copy(sleepMin = n.minutes, sleepStart = n.start, sleepEnd = n.end, wakes = n.wakes) }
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
        if (HealthPermission.getReadPermission(HeartRateRecord::class) in ok) runCatching {
            val res = client.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(setOf(HeartRateRecord.BPM_AVG, HeartRateRecord.BPM_MAX),
                TimeRangeFilter.between(start.atStartOfDay(), java.time.LocalDateTime.now()), java.time.Period.ofDays(1)))
            for (b in res) b.result[HeartRateRecord.BPM_AVG]?.let { avg -> upd(b.startTime.toLocalDate()) { it.copy(hrAvg = avg.toInt(), hrMax = b.result[HeartRateRecord.BPM_MAX]?.toInt()) } }
        }
        // Ruhepuls selbst schätzen, wenn die Uhr-App ihn nicht als eigene Datenart schreibt (z. B. Mi Fitness):
        // 10.-Perzentil aller Pulswerte des Tages (meist im Schlaf), ab 30 Messwerten. Nur die letzten 30 Tage.
        if (HealthPermission.getReadPermission(HeartRateRecord::class) in ok) runCatching {
            val since = maxOf(start, today.minusDays(30))
            var d = since
            while (!d.isAfter(today)) {
                val a = d.atStartOfDay(zone).toInstant(); val b = d.plusDays(1).atStartOfDay(zone).toInstant()
                val raw = runCatching { readAll(client, HeartRateRecord::class, a, b, pageSize = 50) }.getOrDefault(emptyList())
                    .flatMap { r -> r.samples.filter { it.time >= a && it.time < b && it.beatsPerMinute in 30..220 } }
                val samples = raw.map { it.beatsPerMinute }.sorted()
                // Nur bei Messungen über den Tag verteilt (mind. 8 verschiedene Stunden) – Pulswerte nur
                // aus einem Training würden den Ruhepuls viel zu hoch schätzen.
                val hours = raw.map { it.time.atZone(zone).hour }.toSet().size
                if (samples.size >= 30 && hours >= 8) {
                    val est = samples[samples.size / 10].toInt(); val avg = samples.average().toInt(); val max = samples.last().toInt()
                    upd(d) { it.copy(restHr = it.restHr ?: est, hrAvg = it.hrAvg ?: avg, hrMax = it.hrMax ?: max) }
                }
                d = d.plusDays(1)
            }
        }
        if (HealthPermission.getReadPermission(ExerciseSessionRecord::class) in ok) runCatching {
            val res = client.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(setOf(ExerciseSessionRecord.EXERCISE_DURATION_TOTAL),
                TimeRangeFilter.between(start.atStartOfDay(), java.time.LocalDateTime.now()), java.time.Period.ofDays(1)))
            for (b in res) b.result[ExerciseSessionRecord.EXERCISE_DURATION_TOTAL]?.let { d -> upd(b.startTime.toLocalDate()) { it.copy(exerciseMin = d.toMinutes().toInt()) } }
        }
        if (HealthPermission.getReadPermission(OxygenSaturationRecord::class) in ok) runCatching {
            for ((d, l) in readAll(client, OxygenSaturationRecord::class, from, to).groupBy { it.time.atZone(zone).toLocalDate() })
                upd(d) { it.copy(spo2 = l.map { r -> r.percentage.value }.average(), spo2Min = l.minOf { r -> r.percentage.value }) }
        }
        if (HealthPermission.getReadPermission(BodyTemperatureRecord::class) in ok) runCatching {
            for ((d, l) in readAll(client, BodyTemperatureRecord::class, from, to).groupBy { it.time.atZone(zone).toLocalDate() })
                upd(d) { it.copy(tempMax = l.maxOf { r -> r.temperature.inCelsius }) }
        }
        if (HealthPermission.getReadPermission(RespiratoryRateRecord::class) in ok) runCatching {
            for ((d, l) in readAll(client, RespiratoryRateRecord::class, from, to).groupBy { it.time.atZone(zone).toLocalDate() })
                upd(d) { it.copy(respRate = l.map { r -> r.rate }.average()) }
        }
        if (HealthPermission.getReadPermission(BloodGlucoseRecord::class) in ok) runCatching {
            for ((d, l) in readAll(client, BloodGlucoseRecord::class, from, to).groupBy { it.time.atZone(zone).toLocalDate() })
                upd(d) { it.copy(glucose = l.map { r -> r.level.inMilligramsPerDeciliter }.average(), glucoseMax = l.maxOf { r -> r.level.inMilligramsPerDeciliter }) }
        }
        if (HealthPermission.getReadPermission(BloodPressureRecord::class) in ok) runCatching {
            for ((d, l) in readAll(client, BloodPressureRecord::class, from, to).groupBy { it.time.atZone(zone).toLocalDate() })
                upd(d) { it.copy(bpSys = l.map { r -> r.systolic.inMillimetersOfMercury }.average().toInt(), bpDia = l.map { r -> r.diastolic.inMillimetersOfMercury }.average().toInt()) }
        }
        mindfulness(c, client, ok, from, to, zone).forEach { (d, m) -> upd(d) { it.copy(mindMin = m) } }
        return map.values.toList()
    }

    @androidx.annotation.OptIn(androidx.health.connect.client.feature.ExperimentalMindfulnessSessionApi::class)
    @OptIn(androidx.health.connect.client.feature.ExperimentalMindfulnessSessionApi::class)
    private suspend fun mindfulness(c: Context, client: HealthConnectClient, ok: Set<String>, from: Instant, to: Instant, zone: ZoneId): Map<LocalDate, Int> {
        val p = mindPermission(c) ?: return emptyMap()
        if (p !in ok) return emptyMap()
        return runCatching {
            readAll(client, MindfulnessSessionRecord::class, from, to)
                .filter { it.metadata.dataOrigin.packageName != c.packageName }
                .groupBy { it.startTime.atZone(zone).toLocalDate() }
                .mapValues { (_, l) -> l.sumOf { Duration.between(it.startTime, it.endTime).toMinutes() }.toInt() }
                .filterValues { it > 0 }
        }.getOrDefault(emptyMap())
    }
}

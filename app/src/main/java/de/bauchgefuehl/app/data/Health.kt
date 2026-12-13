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
                TimeRangeFilter.between(start.atStartOfDay(), today.plusDays(1).atStartOfDay()), Period.ofDays(1)))
            for (b in res) b.result[StepsRecord.COUNT_TOTAL]?.let { s -> upd(b.startTime.toLocalDate()) { it.copy(steps = s) } }
        }
        if (HealthPermission.getReadPermission(SleepSessionRecord::class) in ok) runCatching {
            val bySleep = readAll(client, SleepSessionRecord::class, from.minusSeconds(86400), to)
                .groupBy { it.endTime.atZone(zone).toLocalDate() }
            for ((d, l) in bySleep) upd(d) { it.copy(sleepMin = l.sumOf { s -> Duration.between(s.startTime, s.endTime).toMinutes() }.toInt()) }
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

package de.bauchgefuehl.app

import de.bauchgefuehl.app.data.Health
import de.bauchgefuehl.app.data.Health.Span
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class StepsDedupTest {
    private val t0 = Instant.parse("2026-12-15T00:00:00Z")
    private fun h(x: Double) = t0.plusSeconds((x * 3600).toLong())
    private fun sp(a: Double, b: Double, v: Double) = Span(h(a), h(b), v)
    private val day = t0 to h(24.0)
    private fun total(l: List<Span>, from: Instant = day.first, to: Instant = day.second) = Health.dedupTotal(l, from, to)

    @Test fun plainRecordsAreSummed() = assertEquals(3466.0, total(listOf(sp(8.0, 9.0, 1000.0), sp(12.0, 13.0, 2000.0), sp(14.0, 14.5, 466.0))), 0.5)

    @Test fun sameIntervalsWrittenFiveTimesCountOnce() {
        val once = listOf(sp(8.0, 9.0, 1000.0), sp(12.0, 13.0, 2000.0), sp(14.0, 14.5, 466.0))
        assertEquals(3466.0, total((1..5).flatMap { once }), 0.5)
    }

    @Test fun growingSnapshotsCountOnce() =
        assertEquals(1500.0, total(listOf(sp(0.0, 10.0, 1000.0), sp(0.0, 12.0, 1500.0))), 0.5)

    @Test fun phoneAndWatchTakeHigher() =
        assertEquals(1200.0, total(listOf(sp(8.0, 9.0, 1000.0), sp(8.0, 9.0, 1200.0))), 0.5)

    @Test fun recordReachingMidnightIsCutAtNow() =
        assertEquals(1500.0, total(listOf(sp(0.0, 24.0, 2400.0)), to = h(15.0)), 0.5)

    @Test fun empty() = assertEquals(0.0, total(emptyList()), 0.0)

    /** Echte Einträge eines Tages (Mi Fitness alle 30 Min., Handy-Schrittzähler minütlich). Mi Fitness zeigte 3942. */
    @Test fun realDayTakesWatchNotSum() {
        val l = javaClass.classLoader!!.getResourceAsStream("hc-steps-2026-12-15.txt")!!.bufferedReader().readLines().map { ln ->
            val (v, a, b, src) = ln.split(" ")
            fun t(x: String) = x.split(":").let { h(it[0].toDouble() + it[1].toDouble() / 60) }
            Span(t(a), t(b).plusSeconds(59), v.toDouble(), src)
        }
        val r = Health.bestSource(l, t0, h(16.1), Health.MAX_STEPS_MIN)
        assertEquals(3956.0, r.bySrc["com.xiaomi.wearable"]!!, 0.5)
        assertTrue(r.bySrc["phone"]!! < 3700.0) // Minuten-Rundung lässt Einträge überlappen
        assertEquals(3956.0, r.value, 0.5)
        assertEquals(0, r.dropped.size)
    }

    @Test fun impossibleCaloriesAreDropped() {
        val l = listOf(Span(h(5.0), h(5.5), 3352.0, "w"), Span(h(5.5), h(6.0), 43.0, "w"), Span(h(6.0), h(6.5), 24.0, "w"), Span(h(6.4), h(6.41), 1.0, "p"))
        val r = Health.bestSource(l, t0, h(16.0), Health.MAX_ACTIVE_KCAL_MIN)
        assertEquals(67.0, r.value, 0.5)
        assertEquals(1, r.dropped.size)
    }
}

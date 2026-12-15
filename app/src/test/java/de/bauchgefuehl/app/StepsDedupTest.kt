package de.bauchgefuehl.app

import de.bauchgefuehl.app.data.Health
import de.bauchgefuehl.app.data.Health.Span
import org.junit.Assert.assertEquals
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
}

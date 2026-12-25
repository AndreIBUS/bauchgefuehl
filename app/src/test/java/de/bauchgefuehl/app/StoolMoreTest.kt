package de.bauchgefuehl.app

import de.bauchgefuehl.app.data.*
import de.bauchgefuehl.app.logic.Analysis
import org.junit.Assert.*
import org.junit.Test

class StoolMoreTest {
    private val day = 86_400_000L
    private val t0 = java.time.LocalDate.now().minusDays(10).atTime(9, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun st(i: Int, flags: List<String> = emptyList(), odor: Int? = null, color: String? = null, amount: Int? = null) =
        Stool(ts = t0 + i * day, bristol = 5, urgency = 3, pain = 0, bloating = 2, flags = flags, odor = odor, color = color, amount = amount)

    @Test fun enzymeSignsAndText() {
        val a = Analysis(listOf(st(0, listOf("fettig"), odor = 3), st(1, listOf("unverdaut"), amount = 3, color = "gelb"), st(2, color = "braun", amount = 2), st(3, listOf("pressen"))), emptyList(), Profile())
        assertEquals(2, a.enzymeSigns)
        val t = a.moreText()!!
        assertTrue(t, t.contains("gelblich 1×") && t.contains("viel 1×") && t.contains("starkes Pressen 1×") && t.contains("Unverdautes sichtbar 1×"))
        assertTrue(a.redFlags().any { it.second.contains("schlechten Fettverdauung") })
    }

    @Test fun blackStoolIsRedFlag() {
        val a = Analysis(listOf(st(0, color = "schwarz")), emptyList(), Profile())
        assertTrue(a.redFlags().any { it.first == 2 && it.second.startsWith("Schwarz/teerartig") })
    }

    @Test fun nothingGiven() {
        val a = Analysis(listOf(st(0)), emptyList(), Profile())
        assertNull(a.moreText()); assertNull(a.enzymeSigns)
    }
}

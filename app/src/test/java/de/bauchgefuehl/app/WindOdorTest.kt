package de.bauchgefuehl.app

import de.bauchgefuehl.app.data.*
import de.bauchgefuehl.app.logic.Analysis
import org.junit.Assert.*
import org.junit.Test

class WindOdorTest {
    private val day = 86_400_000L
    private val t0 = java.time.LocalDate.now().minusDays(10).atTime(9, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test fun windBeforeBadStoolIsOmen() {
        val e = (0 until 6).map { i ->
            val bad = i < 3
            Stool(ts = t0 + i * day, bristol = if (bad) 7 else 4, urgency = 3, pain = 0, bloating = 2,
                flags = if (bad || i == 5) listOf("winde") else emptyList(), odor = if (bad) 3 else 1)
        }
        val a = Analysis(e, emptyList(), Profile())
        val (b, o) = a.windBefore!!
        assertEquals(3, b.k); assertEquals(1, o.k)
        assertNotNull(a.windOmen); assertTrue(a.mind.omens!!.contains("Vorher vermehrt Winde"))
        assertEquals(3, a.odor!!.counts[3]); assertEquals(3, a.odor!!.counts[1])
    }

    @Test fun noWindNoOmen() {
        val e = listOf(Stool(ts = t0, bristol = 4, urgency = 3, pain = 0, bloating = 2, flags = emptyList()))
        val a = Analysis(e, emptyList(), Profile())
        assertNull(a.windBefore); assertNull(a.odor); assertNull(a.mind.omens)
    }
}

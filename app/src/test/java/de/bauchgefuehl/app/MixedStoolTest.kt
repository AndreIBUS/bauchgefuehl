package de.bauchgefuehl.app

import de.bauchgefuehl.app.data.*
import de.bauchgefuehl.app.logic.Analysis
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class MixedStoolTest {
    private fun st(b: Int, end: Int? = null, h: Long = 0) = Stool(ts = 1_700_000_000_000 + h * 3_600_000, bristol = b, urgency = 3, pain = 0, bloating = 0, flags = emptyList(), bristolEnd = end)

    @Test fun roundTripAndLabel() {
        val s = st(3, 6)
        val back = Codec.parse(JSONObject(Codec.toJson(s).toString())) as Stool
        assertEquals(6, back.bristolEnd); assertTrue(back.mixed); assertEquals("3 → 6", back.bLabel); assertTrue(back.bad)
        val plain = Codec.parse(JSONObject(Codec.toJson(st(4)).toString())) as Stool
        assertNull(plain.bristolEnd); assertFalse(plain.mixed); assertEquals("4", plain.bLabel); assertFalse(plain.bad)
    }

    @Test fun stats() {
        val a = Analysis(listOf(st(3, 6, 0), st(3, 6, 30), st(1, 7, 60), st(4, null, 90)), emptyList(), Profile())
        val m = a.mixed!!
        assertEquals(3, m.n); assertEquals("3 → 6", m.top.first().first); assertEquals(3, m.firmToLoose); assertEquals(1, m.hardToLiquid)
        assertNull(Analysis(listOf(st(4)), emptyList(), Profile()).mixed)
    }
}

package de.bauchgefuehl.app

import de.bauchgefuehl.app.data.*
import de.bauchgefuehl.app.logic.Analysis
import de.bauchgefuehl.app.logic.Cycle
import de.bauchgefuehl.app.ui.feverAlarm
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class CycleTest {
    private val z = ZoneId.systemDefault()
    private fun at(d: LocalDate, h: Int = 0) = d.atTime(h, 0).atZone(z).toInstant().toEpochMilli()
    private val today = LocalDate.now()

    /** 3 Perioden im Abstand von 28 Tagen, je 5 Tage; letzte begann vor 26 Tagen. */
    private fun periods() = (0..2).map { i -> val s = today.minusDays(26L + 28 * (2 - i)); Menses(ts = at(s), end = at(s.plusDays(4)), flow = 2, cramps = 8) }

    @Test fun lengthPhaseAndPrediction() {
        val c = Cycle(periods(), today)
        assertEquals(28, c.length); assertEquals(5, c.periodDays); assertTrue(c.lengthKnown)
        assertEquals(27, c.cycleDay); assertEquals(2, c.daysToNext); assertFalse(c.ongoing)
        val s = today.minusDays(26)
        assertEquals(Cycle.Phase.PERIOD, c.phase(s)); assertEquals(Cycle.Phase.PERIOD, c.phase(s.plusDays(4)))
        assertEquals(Cycle.Phase.OTHER, c.phase(s.plusDays(5)))
        assertEquals(Cycle.Phase.BEFORE, c.phase(s.minusDays(2)))
        assertNull(c.phase(today.minusDays(200)))
        assertEquals(8.0, c.avgCramps!!, 0.01)
    }

    @Test fun periodFlagInMoodCountsWithoutEntry() {
        val e = listOf(3, 4, 5, 33, 34).map { Mood(ts = at(today.minusDays(it.toLong()), 9), stress = 3, mood = 6, sleepQ = null, flags = listOf("periode")) }
        val c = Cycle(e, today)
        assertEquals(2, c.spans.size); assertEquals(29, c.length)
    }

    @Test fun symptomsWorseAroundPeriod() {
        val e = mutableListOf<Entry>(); e += periods()
        for (i in 0 until 84) { val d = today.minusDays(i.toLong()); val ph = Cycle(periods(), today).phase(d)
            val bad = ph == Cycle.Phase.PERIOD || ph == Cycle.Phase.BEFORE
            e += Stool(ts = at(d, 8), bristol = if (bad) 6 else 4, urgency = 3, pain = if (bad) 6 else 1, bloating = 2, flags = emptyList()) }
        val a = Analysis(e, emptyList(), Profile(sex = "w"))
        val st = a.cycleStats!!
        assertEquals(1.0, st.first { it.phase == Cycle.Phase.PERIOD }.bad.r!!, 0.001)
        assertEquals(0.0, st.first { it.phase == Cycle.Phase.OTHER }.bad.r!!, 0.001)
        assertTrue(a.cycle.worseAround(st))
        assertTrue(a.redFlags().any { it.second.contains("Endometriose") && it.first == 1 })
        assertTrue(a.report().contains("Zyklus: 3 Perioden"))
    }

    @Test fun sickDaysExcludedFromTriggers() {
        val e = mutableListOf<Entry>()
        // Zwiebel-Mahlzeiten nur an Infekt-Tagen, danach Durchfall: darf nicht als Auslöser erscheinen.
        for (i in 0 until 12) { val d = today.minusDays(i * 2L)
            val sick = i < 4
            e += Meal(ts = at(d, 12), meal = "Mittag", items = emptyList(), tags = if (sick) listOf("fruktan") else emptyList())
            if (sick) e += Mood(ts = at(d, 9), stress = 3, mood = 4, sleepQ = null, temp = 38.6)
            e += Stool(ts = at(d.plusDays(1), 8), bristol = if (sick) 7 else 4, urgency = 3, pain = 1, bloating = 1, flags = emptyList()) }
        val a = Analysis(e, emptyList(), Profile())
        assertTrue(a.triggers.none { it.tag == "fruktan" })
        assertEquals(4, a.sickMealsSkipped)
        assertTrue(a.report().contains("höchste Temperatur 38,6 °C"))
    }

    @Test fun feverWithDiarrheaWarns() {
        val e = listOf(Mood(ts = at(today, 9), stress = 3, mood = 4, sleepQ = null, temp = 38.9),
            Stool(ts = at(today, 10), bristol = 7, urgency = 8, pain = 4, bloating = 2, flags = emptyList()))
        assertTrue(feverAlarm(e, today)!!.contains("38,9"))
        assertNull(feverAlarm(e.take(1), today))
        assertNull(feverAlarm(e, today.plusDays(5)))
    }

    @Test fun codecRoundtripAndHealthConnectSpans() {
        val m = Menses(ts = at(today), end = null, flow = 3, cramps = 5, note = "x", src = "hc")
        assertEquals(m, Codec.parse(Codec.toJson(m)))
        val mo = Mood(ts = at(today), stress = 1, mood = 1, sleepQ = null, temp = 37.2)
        assertEquals(37.2, (Codec.parse(Codec.toJson(mo)) as Mood).temp!!, 0.0)
        // Blutungstage mit Lücke von 1 Tag gehören zusammen; laufend, wenn bis gestern.
        val flows = mapOf(today.minusDays(40) to 2, today.minusDays(39) to 3, today.minusDays(37) to 1, today.minusDays(2) to 2, today.minusDays(1) to 2)
        val sp = de.bauchgefuehl.app.data.Health.periodSpans(emptyList(), flows, today)
        assertEquals(2, sp.size)
        assertEquals(today.minusDays(37), sp[0].second); assertEquals(3, sp[0].third)
        assertNull(sp[1].second)
    }
}

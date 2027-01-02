package de.bauchgefuehl.app

import de.bauchgefuehl.app.data.*
import de.bauchgefuehl.app.logic.Subtype
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class HistoryTest {
    private fun st(b: Int, i: Int, end: Int? = null) = Stool(ts = 1_700_000_000_000 + i * 3_600_000L, bristol = b, urgency = 3, pain = 0, bloating = 0, flags = emptyList(), bristolEnd = end)

    @Test fun subtypeRomeIV() {
        assertNull(Subtype.of((0 until 10).map { st(4, it) }))
        val d = Subtype.of((0 until 20).map { st(if (it % 3 == 0) 6 else 4, it) })!!
        assertEquals("D", d.sub); assertEquals(35, d.loose); assertEquals(0, d.hard)
        val c = Subtype.of((0 until 20).map { st(if (it % 2 == 0) 1 else 4, it) })!!
        assertEquals("C", c.sub)
        val m = Subtype.of((0 until 20).map { st(if (it % 2 == 0) 2 else 4, it, if (it % 2 == 0) 7 else null) })!!
        assertEquals("M", m.sub)
        assertEquals("U", Subtype.of((0 until 20).map { st(if (it == 0) 6 else 4, it) })!!.sub)
    }

    @Test fun profileRoundTrip() {
        val p = Profile(since = 2018, start = listOf("infekt", "stress"), tried = listOf(Tried("Flohsamen", "gut"), Tried("Buscopan", "kaum"), Tried("Eigenes Mittel")))
        val back = Codec.parseProfile(JSONObject(Codec.profileJson(p).toString()))
        assertEquals(p.start, back.start); assertEquals(p.tried, back.tried)
        assertEquals("2018 · Beginn: Magen-Darm-Infekt, Belastende Zeit", History.startText(back))
        assertEquals("Geholfen: Flohsamen · Kaum geholfen: Buscopan · Ohne Angabe: Eigenes Mittel", History.treatText(back.tried))
        assertTrue(Codec.parseProfile(JSONObject("{}")).tried.isEmpty())
        val q = Profile(since = 2019, start = listOf("reise"), startNote = "Heimreise aus der Türkei", smoke = "frueher", vape = "frueher")
        val qb = Codec.parseProfile(JSONObject(Codec.profileJson(q).toString()))
        assertEquals("2019 · Beginn: Reise · Heimreise aus der Türkei", History.startText(qb))
        assertEquals("Rauchen früher · E-Zigarette früher", History.smokeText(qb))
        val r = Profile(smoke = "frueher", smokeFrom = 2005, smokeTo = 2015, smokePerDay = 15, vape = "frueher", vapeFrom = 2016, vapeTo = 2019, vapeNic = "ja")
        val rb = Codec.parseProfile(JSONObject(Codec.profileJson(r).toString()))
        assertEquals(7.5, History.packYears(rb, 2026)!!, 0.01)
        assertEquals("Rauchen früher: 2005–2015, 15 am Tag, ≈ 7,5 Packungsjahre, aufgehört vor 11 Jahren · E-Zigarette früher: 2016–2019, mit Nikotin, aufgehört vor 7 Jahren", History.smokeText(rb, 2026))
        val cy = Codec.parseProfile(JSONObject(Codec.profileJson(Profile(sex = "w", cycle = "wechsel")).toString()))
        assertEquals("wechsel", cy.cycle); org.junit.Assert.assertFalse(cy.cycleOn); org.junit.Assert.assertTrue(Profile(sex = "w").cycleOn)
        val fp = Codec.parseProfile(JSONObject(Codec.profileJson(Profile(factors = listOf("Kaffee", "Alkohol"))).toString()))
        assertEquals(listOf("Kaffee", "Alkohol"), fp.factors)
        val st = Codec.parse(JSONObject(Codec.toJson(Stool(ts = 1L, bristol = 4, urgency = 2, pain = 5, bloating = 2, flags = emptyList(), spots = listOf("ul", "mm"))).toString())) as Stool
        assertEquals(listOf("ul", "mm"), st.spots)
        val H = 3_600_000L; val t0 = 1_700_000_000_000L
        val es = (0 until 6).flatMap { d -> val t = t0 + d * 24 * H
            listOf(Mood(ts = t, stress = 4, mood = 6, sleepQ = null, flags = if (d % 2 == 0) listOf("x:Kaffee") else emptyList()),
                Stool(ts = t + 3 * H, bristol = if (d % 2 == 0) 7 else 4, urgency = 3, pain = if (d % 2 == 0) 6 else 1, bloating = 2, flags = emptyList(), spots = listOf("ul"))) }
        val an = de.bauchgefuehl.app.logic.Analysis(es, emptyList(), Profile(factors = listOf("Kaffee")))
        val fr = an.factorRows.single(); assertEquals("Kaffee", fr.name); assertEquals(3, fr.n); assertTrue(an.factorHot(fr))
        assertEquals(listOf("ul" to 6), an.spotCounts)
        assertEquals(10.0, History.packYears(Profile(smoke = "aktuell", smokeFrom = 2016, smokePerDay = 20), 2026)!!, 0.01)
    }

    @Test fun checksAndRome() {
        val sev = Check(1L, "sev", listOf(5, 4, 6, 7, 3))
        assertEquals(250, Checks.sevScore(sev.v)); assertEquals("mittel", Checks.sevLabel(250))
        assertTrue(Checks.phqFlag(listOf(2, 1, 0, 0))); assertFalse(Checks.phqFlag(listOf(1, 1, 1, 1)))
        val p = Profile(checks = listOf(sev, Check(2L, "phq", listOf(0, 1, 2, 3))))
        assertEquals(p.checks, Codec.parseProfile(JSONObject(Codec.profileJson(p).toString())).checks)
        assertTrue(Checks.due(p.checks, "sev", now = 30L * 86_400_000L)); assertFalse(Checks.due(emptyList(), "sev"))
        // 4 Wochen, jeden zweiten Tag Schmerz beim Stuhlgang, oft breiig
        val day = 86_400_000L
        val stools = (0 until 28).map { Stool(ts = 1_700_000_000_000 + it * day, bristol = if (it % 2 == 0) 6 else 4, urgency = 3, pain = if (it % 2 == 0) 4 else 0, bloating = 0, flags = emptyList()) }
        val r = de.bauchgefuehl.app.logic.Rome.of(stools, since = 2018)!!
        assertTrue(r.lines.first().ok); assertTrue(r.fits)
        assertFalse(de.bauchgefuehl.app.logic.Rome.of(stools.map { it.copy(pain = 0, bristol = 4) }, 2018)!!.fits)
    }

    @Test fun dayKinds() {
        val p = de.bauchgefuehl.app.data.Profile(working = "ja", away = listOf(de.bauchgefuehl.app.data.Away(java.time.LocalDate.of(2026, 7, 1), java.time.LocalDate.of(2026, 7, 14), "verreist", "Italien")))
        val back = de.bauchgefuehl.app.data.Codec.parseProfile(de.bauchgefuehl.app.data.Codec.profileJson(p))
        org.junit.Assert.assertEquals(p.away, back.away); org.junit.Assert.assertEquals("ja", back.working)
        org.junit.Assert.assertEquals("verreist", de.bauchgefuehl.app.data.DayKind.of(java.time.LocalDate.of(2026, 7, 6), p))
        org.junit.Assert.assertEquals("arbeit", de.bauchgefuehl.app.data.DayKind.of(java.time.LocalDate.of(2026, 7, 20), p))
        org.junit.Assert.assertEquals("frei", de.bauchgefuehl.app.data.DayKind.of(java.time.LocalDate.of(2026, 7, 19), p))
        org.junit.Assert.assertEquals("frei", de.bauchgefuehl.app.data.DayKind.of(java.time.LocalDate.of(2026, 7, 20), p, setOf("frei")))
        val sp = p.copy(working = "schicht", away = emptyList())
        org.junit.Assert.assertEquals("nacht", de.bauchgefuehl.app.data.DayKind.of(java.time.LocalDate.of(2026, 7, 19), sp, setOf("s:nacht")))
        org.junit.Assert.assertEquals("alltag", de.bauchgefuehl.app.data.DayKind.of(java.time.LocalDate.of(2026, 7, 19), sp))
    }

    @Test fun sleepFields() {
        val m = de.bauchgefuehl.app.data.Mood(ts = 1L, stress = 3, mood = 6, sleepQ = 5, wakes = 3, sleepScore = 71, bed = "23:00", up = "06:30", bpSys = 135, bpDia = 85, glucose = 110)
        val back = Codec.parse(JSONObject(Codec.toJson(m).toString())) as de.bauchgefuehl.app.data.Mood
        assertEquals(m, back)
    }

    @Test fun bodyStress() {
        val base = java.time.LocalDate.of(2026, 1, 1)
        val days = (0 until 20).map { de.bauchgefuehl.app.data.HealthDay(base.plusDays(it.toLong()).toString(), hrv = 50.0, restHr = 60) } +
            de.bauchgefuehl.app.data.HealthDay(base.plusDays(20).toString(), hrv = 35.0, restHr = 66) +
            de.bauchgefuehl.app.data.HealthDay(base.plusDays(21).toString(), hrv = 60.0, restHr = 57)
        val m = de.bauchgefuehl.app.logic.BodyStress.of(days)
        assertEquals(2, m[base.plusDays(20)]!!.level)
        assertEquals(0, m[base.plusDays(21)]!!.level)
        assertEquals(1, m[base.plusDays(10)]!!.level)
        org.junit.Assert.assertNull(m[base])
    }

    @Test fun bodyStressManual() {
        val zone = java.time.ZoneId.systemDefault()
        val base = java.time.LocalDate.of(2026, 1, 1)
        fun mo(d: Int, hr: Int) = Mood(ts = base.plusDays(d.toLong()).atTime(8, 0).atZone(zone).toInstant().toEpochMilli(), stress = 3, mood = 6, sleepQ = null, hr = hr)
        val moods = (0 until 10).map { mo(it, 57) } + mo(10, 66)
        val m = de.bauchgefuehl.app.logic.BodyStress.of(emptyList(), moods)
        assertEquals(2, m[base.plusDays(10)]!!.level)
        // Health Connect geht vor
        val m2 = de.bauchgefuehl.app.logic.BodyStress.of(listOf(de.bauchgefuehl.app.data.HealthDay(base.plusDays(10).toString(), restHr = 57)), moods)
        assertEquals(1, m2[base.plusDays(10)]!!.level)
    }

    @Test fun healthDayMergeKeepsOld() {
        val o = HealthDay("2026-12-10", steps = 8000, sleepMin = 420, sleepStart = "23:00", spo2 = 96.0, restHr = 57)
        val n = HealthDay("2026-12-10", steps = 5000)
        val m = HealthDay.merge(o, n)
        assertEquals(5000L, m.steps); assertEquals(420, m.sleepMin); assertEquals("23:00", m.sleepStart); assertEquals(96.0, m.spo2!!, 0.01); assertEquals(57, m.restHr)
    }

    @Test fun mealWhyHasty() {
        val m = Meal(ts = 1_000_000L, meal = "Mittagessen", items = emptyList(), tags = emptyList(), why = "stress", hasty = true)
        val back = Codec.parse(Codec.toJson(m)) as Meal
        assertEquals("stress", back.why); assertTrue(back.hasty)
        val old = Codec.parse(Codec.toJson(Meal(ts = 1L, meal = "Snack", items = emptyList(), tags = emptyList()))) as Meal
        assertNull(old.why); assertFalse(old.hasty)
        // Auswertung: 3 Mahlzeiten aus Stress, danach jeweils auffälliger Stuhl
        val H = 3_600_000L
        val e = (0 until 3).flatMap { d -> val t = 1_800_000_000_000L + d * 30 * H
            listOf(Meal(ts = t, meal = "Mittagessen", items = emptyList(), tags = emptyList(), why = "stress"), Stool(ts = t + 3 * H, bristol = 6, urgency = 7, pain = 3, bloating = 2, flags = emptyList(), note = "")) }
        val a = de.bauchgefuehl.app.logic.Analysis(e, emptyList(), Profile())
        assertTrue(a.life.any { it.label == "Aus Stress/Frust gegessen" && it.n == 3 })
    }

    @Test fun supplements() {
        assertEquals("2025-12", Supplements.parseSince("12.2025")); assertEquals("2025-03", Supplements.parseSince("3/25")); assertNull(Supplements.parseSince("irgendwann"))
        assertEquals("12/2025", Supplements.sinceLabel("2025-12"))
        assertEquals(400.0 to "mg", Supplements.amountOf("400 mg")); assertEquals(2.0 to "Kapseln", Supplements.amountOf("2 Kapseln"))
        assertTrue(Supplements.looksLikeSupp("Orthomol Fertil plus")); assertFalse(Supplements.looksLikeSupp("Candesartan"))
        assertEquals(listOf("magnesium", "zink"), Supplements.detect("Zutaten: Magnesiumcitrat, Zinkgluconat, Überzugsmittel"))
        // Profil speichert Ergänzungen
        val p = Profile(supps = listOf(Supp("Magnesium 400", listOf("magnesium"), "2025-12", "1 Tablette", 123L)))
        val back = Codec.parseProfile(Codec.profileJson(p))
        assertEquals(p.supps, back.supps)
        // Auswertung: an Tagen mit Magnesium weicher Stuhl
        val z = java.time.ZoneId.systemDefault(); val d0 = java.time.LocalDate.now().minusDays(20)
        val meds = mutableListOf<Med>(); val stools = mutableListOf<Stool>()
        for (i in 0 until 20) { val d = d0.plusDays(i.toLong()); val t = d.atTime(9, 0).atZone(z).toInstant().toEpochMilli()
            val on = i % 2 == 0
            if (on) meds += Med(ts = t, name = "Magnesium 400", dose = "1 Tablette", kind = "regelmäßig")
            stools += Stool(ts = t + 3_600_000, bristol = if (on) 6 else 4, urgency = 3, pain = 1, bloating = 1, flags = emptyList(), note = "") }
        val r = Supplements.analyze(p.supps[0].copy(pauseFrom = null), meds, stools, stools.map { java.time.Instant.ofEpochMilli(it.ts).atZone(z).toLocalDate() }.toSet())
        assertNotNull(r.withWithout); assertEquals(10, r.withWithout!!.a.days)
        assertTrue(r.note!!.contains("weicher"))
        // In der Pause erinnert die Routine nicht
        val pp = Profile(meds = "Magnesium 400", supps = listOf(Supp("Magnesium 400", pauseFrom = System.currentTimeMillis())))
        assertFalse(MedRoutine.defaults(pp).containsKey("Magnesium 400"))
        // Mengen von der Packung und Einordnung
        val am = Supplements.amountsFrom("Nährwerte pro Tagesportion: Zink 25 mg, Vitamin D3 20 µg, Selen 0,07 mg, Magnesium 0,1 g")
        assertEquals(25.0, am["zink"]); assertEquals(20.0, am["vitd"]); assertEquals(70.0, am["selen"]!!, 0.01); assertEquals(100.0, am["magnesium"])
        assertEquals(0, Supplements.level("magnesium", 100.0)!!.level); assertEquals(2, Supplements.level("magnesium", 400.0)!!.level)
        val two = Profile(supps = listOf(Supp("A", listOf("magnesium"), amounts = mapOf("magnesium" to 150.0)), Supp("B", listOf("magnesium"), amounts = mapOf("magnesium" to 200.0))))
        assertEquals(350.0, Supplements.totals(two)["magnesium"])
        assertEquals(two.supps, Codec.parseProfile(Codec.profileJson(two)).supps)
    }

    @Test fun intakeLevels() {
        val I = de.bauchgefuehl.app.logic.Intake
        val t = System.currentTimeMillis()
        val beer = Meal(ts = t, meal = "Getränk", items = listOf(Item("Bier", 43.0, 1000.0)), tags = emptyList())
        val d = I.day(listOf(beer))
        assertEquals(2, I.alcoholLevel(d)!!.level)            // 1 l Bier ≈ 39 g
        val coffee = Meal(ts = t, meal = "Getränk", items = listOf(Item("Kaffee", 2.0, 200.0)), tags = emptyList())
        assertEquals(0, I.caffeineLevel(I.day(listOf(coffee)))!!.level)
        val gum = Meal(ts = t, meal = "Snack", items = listOf(Item("Kaugummi zuckerfrei", 200.0, 20.0, sweet = listOf("Sorbit"), polyol100 = 60.0),
            Item("Bonbons", 230.0, 30.0, sweet = listOf("Xylit"))), tags = emptyList())
        val g = I.day(listOf(gum))
        assertEquals(12.0, g.polyolG, 0.01); assertEquals(listOf("Bonbons"), g.polyolUnknown)
        assertEquals(2, I.polyolLevel(g)!!.level)
        assertEquals(35.0, I.polyolLimit(setOf("Erythrit")), 0.0)
        val back = Codec.parse(Codec.toJson(gum)) as Meal
        assertEquals(60.0, back.items[0].polyol100)
        assertEquals(40.0, de.bauchgefuehl.app.data.LabelReader.parse("Nährwerte je 100 g: Kohlenhydrate 70 g davon mehrwertige Alkohole 40 g").polyol100)
    }

    @Test fun triggerMeals() {
        val t0 = System.currentTimeMillis() - 10 * 86_400_000L
        val e = mutableListOf<Entry>()
        for (i in 0 until 6) { val t = t0 + i * 86_400_000L
            e += Meal(ts = t, meal = "Abendessen", items = listOf(Item("Bratwurst", 300.0, 100.0 + i * 20, fat100 = 25.0), Item("Brot", 250.0, 50.0, fat100 = 1.0)), tags = listOf("fett"))
            e += Stool(ts = t + 10 * 3_600_000L, bristol = 6, urgency = 5, pain = 3, bloating = 2, flags = emptyList(), note = "") }
        val l = de.bauchgefuehl.app.logic.Analysis(e, emptyList(), Profile()).triggerMeals("fett")
        assertEquals(5, l.size)
        assertTrue(l[0].fat!! > l[1].fat!!)              // fettreichste zuerst
        assertEquals(listOf("Bratwurst"), l[0].cause)
        assertEquals(1, l[0].bad)
        // nach Beschwerden sortiert: auffällige zuerst
        e += Meal(ts = t0 - 5 * 86_400_000L, meal = "Snack", items = listOf(Item("Chips", 530.0, 30.0, fat100 = 30.0)), tags = listOf("fett"))
        e += Stool(ts = t0 - 5 * 86_400_000L + 10 * 3_600_000L, bristol = 4, urgency = 2, pain = 0, bloating = 0, flags = emptyList(), note = "")
        val b = de.bauchgefuehl.app.logic.Analysis(e, emptyList(), Profile()).triggerMeals("fett", 7, byBad = true)
        assertEquals("Chips", b.last().meal.items[0].name)
    }

    @Test fun urine() {
        val u = Urine(ts = 1_700_000_000_000L, urgency = 8, color = 7, night = true, burn = false, amount = "wenig", note = "x")
        assertEquals(u, Codec.parse(Codec.toJson(u)))
        val t0 = java.time.LocalDate.now().minusDays(10).atTime(6, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val e = mutableListOf<Entry>()
        for (d in 0 until 6) { val t = t0 + d * 86_400_000L
            repeat(9) { k -> e += Urine(ts = t + k * 3_600_000L, color = if (d % 2 == 0) 7 else 2, night = k == 0) }
            e += Stool(ts = t + 16 * 3_600_000L, bristol = if (d % 2 == 0) 1 else 4, urgency = 2, pain = 0, bloating = 0, flags = emptyList(), note = "") }
        val s = de.bauchgefuehl.app.logic.Analysis(e, emptyList(), Profile()).urineStats!!
        assertEquals(6, s.days); assertEquals(9.0, s.perDay, 0.01); assertEquals(1.0, s.nightPerDay, 0.01)
        assertEquals(0.5, s.darkShare!!, 0.01)
        assertTrue(s.hardOnDark!! > s.hardOther!!)
        assertNotNull(de.bauchgefuehl.app.data.UrineScale.warning(u.copy(burn = true)))
    }

    @Test fun urineFindings() {
        val today = java.time.LocalDate.now()
        fun at(d: Long, h: Int) = today.minusDays(d).atTime(h, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val C = de.bauchgefuehl.app.logic.UrineCheck
        // Brennen + trüb vor 2 Tagen -> Harnwegsinfekt
        val hwi = listOf(Urine(ts = at(2, 9), burn = true, flags = listOf("trueb")), Urine(ts = at(2, 11), burn = true))
        assertTrue(C.findings(hwi, Profile(sex = "w")).any { it.key == "hwi" && it.level == 2 })
        // mit Fieber -> Warnung
        val fev = hwi + Mood(ts = at(1, 20), stress = 3, mood = 5, sleepQ = null, sleepH = null, steps = null, hr = null, weight = null, flags = emptyList(), note = "", anx = null, temp = 38.6)
        assertTrue(C.findings(fev, Profile()).any { it.key == "fieber" })
        // Prostata: 6 Tage je 2x nachts, Mann 52
        val pr = (1L..6L).flatMap { d -> listOf(Urine(ts = at(d, 2), night = true), Urine(ts = at(d, 4), night = true)) }
        assertTrue(C.findings(pr, Profile(sex = "m", born = today.year - 52)).any { it.key == "prostata" })
        // Frau: dasselbe -> keine Prostata, aber Nykturie
        val fw = C.findings(pr, Profile(sex = "w", born = 1970))
        assertTrue(fw.none { it.key == "prostata" } && fw.any { it.key == "nykturie" })
        // Belastungsinkontinenz
        val bi = listOf(Urine(ts = at(3, 10), flags = listOf("verlust_husten")), Urine(ts = at(5, 10), flags = listOf("verlust_husten")))
        assertTrue(C.findings(bi, Profile(sex = "w")).first { it.key == "belastung" }.text.contains("Geburten"))
        // Reizblase: 8 Tage je 10x
        val rb = (1L..8L).flatMap { d -> (6..15).map { h -> Urine(ts = at(d, h)) } }
        assertTrue(C.findings(rb, Profile()).any { it.key == "reizblase" })
        // Blasenschmerz um die Periode
        val per = listOf(Menses(ts = at(10, 0), end = at(6, 0)))
        val bs = (6L..9L).map { d -> Urine(ts = at(d, 12), flags = listOf("blasenschmerz")) } + per
        assertTrue(C.findings(bs, Profile(sex = "w")).first { it.key == "blasenschmerz" }.text.contains("Endometriose"))
        // Unauffällig
        assertTrue(C.findings(listOf(Urine(ts = at(1, 10), color = 2)), Profile()).isEmpty())
        // Flags bleiben erhalten
        val u = Urine(ts = 1L, flags = listOf("blut", "rest"))
        assertEquals(u, Codec.parse(Codec.toJson(u)))
    }

    @Test fun weightAndBmi() {
        val W = de.bauchgefuehl.app.logic.Weight
        val today = java.time.LocalDate.now()
        fun mood(d: Long, w: Double) = Mood(ts = today.minusDays(d).atTime(8, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(), stress = 3, mood = 6, sleepQ = null, weight = w)
        assertEquals(24.7, W.bmi(80.0, 180)!!, 0.05); assertEquals("Normalgewicht", W.bmiClass(24.7)); assertEquals("Untergewicht", W.bmiClass(18.0))
        // 4 Monate: 80 -> 75 kg (-6,25 %)
        val moods = listOf(mood(120, 80.2), mood(110, 79.8), mood(20, 76.0), mood(5, 75.0), mood(2, 75.0))
        val c = W.change(W.series(moods, emptyList()), today)!!
        assertEquals(80.0, c.from, 0.01); assertEquals(75.0, c.to, 0.01); assertTrue(c.pct < -0.05)
        val epi = Profile(height = 180, dx = listOf("epi"))
        val f = de.bauchgefuehl.app.logic.Analysis(moods, emptyList(), epi).redFlags()
        assertTrue(f.any { it.first == 2 && it.second.contains("Enzymdosis") })
        val d = de.bauchgefuehl.app.logic.Analysis(moods, emptyList(), epi.copy(dieting = true)).redFlags()
        assertTrue(d.none { it.first == 2 && it.second.contains("Gewicht") })
        // zu kurzer Verlauf -> keine Aussage
        assertNull(W.change(W.series(listOf(mood(10, 80.0), mood(1, 70.0)), emptyList()), today))
        // Profil speichern behält Ergänzungen und „bewusst abnehmen“
        val p = Profile(dieting = true, supps = listOf(de.bauchgefuehl.app.data.Supp("Orthomol", listOf("zink"))))
        val back = Codec.parseProfile(Codec.profileJson(p))
        assertTrue(back.dieting); assertEquals(1, back.supps.size)
    }

    @Test fun dishShare() {
        val S = de.bauchgefuehl.app.logic.DishShare
        val d = Dish(name = "Kesselgulasch", items = listOf(Item("Rindergulasch", 180.0, 200.0, 9.0, 0.0, 0.0, 26.0), Item("Kartoffeln", 70.0, 150.0, 0.1, 15.0, 0.8, 2.0)), tags = listOf("fett"))
        val msg = S.message(d, "https://example.org")
        assertTrue(msg.contains("Rindergulasch 200 g") && msg.contains(S.MARK))
        assertTrue(msg, msg.contains("465 kcal") && msg.contains("18 g Fett"))
        // WhatsApp setzt gern Text davor/dahinter
        val back = S.decode("[12:00] André: " + msg + "\n👍")!!
        assertEquals("Kesselgulasch", back.name); assertEquals(2, back.items.size); assertEquals(200.0, back.items[0].g, 0.01)
        assertEquals(listOf("fett"), back.tags); assertNotEquals(d.id, back.id)
        assertNull(S.decode("Hallo")); assertNull(S.decode(S.MARK + "kaputt"))
        assertEquals("Kesselgulasch (2)", S.freeName("Kesselgulasch", listOf("kesselgulasch")))
    }

    @Test fun triggerCauseFromItemTags() {
        val t0 = java.time.LocalDate.now().minusDays(5).atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val bw = Item("Bratwurst", 300.0, 150.0, 25.0, tags = listOf("zwiebel"))
        val m = Meal(ts = t0, meal = "Mittagessen", items = listOf(bw, Item("Weizenbrötchen", 250.0, 60.0, 1.0)), tags = listOf("zwiebel"))
        assertEquals(bw, Codec.item(Codec.itemJson(bw)))
        val e = listOf(m, Stool(ts = t0 + 10 * 3_600_000L, bristol = 6, urgency = 5, pain = 3, bloating = 3, flags = emptyList(), note = ""))
        val tm = de.bauchgefuehl.app.logic.Analysis(e, emptyList(), Profile()).triggerMeals("zwiebel").single()
        assertEquals(listOf("Bratwurst"), tm.cause)
        val d = Dish(name = "Gulasch", items = listOf(bw), tags = listOf("fett"))
        assertTrue(d.asItem().tags.containsAll(listOf("zwiebel", "fett")))
    }
}

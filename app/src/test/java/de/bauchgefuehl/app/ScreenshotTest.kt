package de.bauchgefuehl.app

import kotlinx.coroutines.flow.first
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import de.bauchgefuehl.app.data.*
import de.bauchgefuehl.app.ui.BauchTheme
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.verticalScroll

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val rule = createComposeRule()
    private val out = "build/screens"

    private fun seed(repo: Repo) = runBlocking {
        if (repo.dishes.first().isNotEmpty()) return@runBlocking
        val H = 3_600_000L
        val today = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        repo.saveDish(de.bauchgefuehl.app.data.Dish(name = "Fischstäbchen mit Kartoffelpüree", items = listOf(Item("Fischstäbchen", 200.0, 150.0, 10.0, 18.0, 1.0, 12.0), Item("Kartoffelpüree", 80.0, 250.0, 3.0, 12.0, 1.0, 2.0))))
        repo.saveProfile(Profile(sex = "w", born = 1982, height = 168, sub = "M", since = 2018, dx = listOf("rds"), meds = "L-Thyroxin 50",
            mealMeds = listOf(MealMed("enzym", "Pangrol 40000", "fett", 40000, 2000.0))))
        for (start in listOf(53, 25)) repo.save(Menses(ts = today - start * 24 * H, end = today - (start - 4) * 24 * H, flow = 2, cramps = 6))
        for (d in 30 downTo 0) {
            val b = today - d * 24 * H
            val around = d in 21..28
            val onion = d % 3 == 0
            val m = Meal(ts = b + 12 * H + 45 * 60000, meal = "Mittagessen", items = listOf(Item(if (onion) "Spaghetti Bolognese" else "Reis mit Hähnchen", 150.0, 400.0, if (onion) 5.0 else 3.0, 18.0, 3.0, 8.0)),
                tags = if (onion) listOf("weizen", "fruktan") else emptyList())
            repo.save(Meal(ts = b + 8 * H, meal = "Frühstück", items = listOf(Item("Haferflocken", 370.0, 50.0, 7.0, 59.0, 1.0, 13.5), Item("Hafermilch", 45.0, 200.0, 1.5, 6.5, 4.0, 1.0)), tags = listOf("kaffee")))
            repo.save(m)
            val caps = if (d % 4 == 0) 0 else 1
            repo.save(Med(ts = m.ts, name = "Pangrol 40000", dose = "$caps × 40.000", kind = "zur Mahlzeit", mealId = m.id, units = caps * 40000L, recUnits = 40000))
            repo.save(Mood(ts = b + 7 * H + 30 * 60000, stress = if (d % 3 == 2) 8 else 3 + d % 3, mood = if (d % 3 == 2) 4 else 7, sleepQ = 4 + d % 5, sleepH = 6.0 + (d % 3),
                flags = if (d % 3 == 2) listOf("arbeit") else emptyList(), anx = if (d % 3 == 2) 7 - d / 10 else 2))
            repo.save(Stool(ts = b + 9 * H, bristol = if (around || (d + 1) % 5 == 0) 6 else 4, urgency = 3, pain = if (around) 6 else if ((d + 1) % 5 == 0) 4 else 1, bloating = 3, flags = emptyList()))
            repo.saveDays(listOf(HealthDay(java.time.Instant.ofEpochMilli(b).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString(), steps = 6400L + d * 120, weight = 72.5, kcalActive = 310.0 + d * 5, kcalTotal = 2100.0)))
            if (d == 0) repo.save(Med(ts = b + 10 * H, name = "Buscopan", dose = "10 mg", kind = "bei Bedarf"))
            val day = java.time.Instant.ofEpochMilli(b).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
            de.bauchgefuehl.app.data.Water.changed(null, day, 750.0 + 250.0 * (d % 4))?.let { repo.save(it) }
            repo.save(Meal(ts = b + 15 * H, meal = "Getränk", items = listOf(Item("Kaffee", 2.0, 200.0, 0.0, 0.3, 0.0, 0.2)), tags = listOf("kaffee")))
        }
    }

    /** Einstellungen: eingeklappten Abschnitt öffnen (falls nötig) und bis [target] scrollen. */
    private fun openSection(header: String, target: String) {
        if (rule.onAllNodes(hasText(target)).fetchSemanticsNodes().isEmpty()) {
            rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText(header)); rule.onNodeWithText(header).performClick(); rule.waitForIdle()
        }
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText(target)); rule.waitForIdle()
    }

    @Test fun screens() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = Repo(ctx); val prefs = Prefs(ctx)
        seed(repo)
        prefs.changeNudges(drink = true, meal = true)
        rule.setContent { BauchTheme(prefs.theme) { App(repo, prefs, mutableStateOf(false)) } }
        rule.waitForIdle(); Thread.sleep(300); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/1-tagebuch.png")
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("FODMAP:", substring = true)); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/1b-tag-fodmap.png")
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Zyklus")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/8a-zyklus.png")
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("+ Glas Wasser")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/1b-getraenke.png")
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Verlauf")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/1c-verlauf.png")
        rule.onNodeWithText("Auswertung").performClick(); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/2-auswertung.png")
        runCatching { rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("FODMAP nach Menge")); rule.waitForIdle()
            rule.onRoot().captureRoboImage("$out/3b-fodmap-auswertung.png") }
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Pangrol 40000: Dosis-Abgleich")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/3-auswertung-enzym.png")
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Befinden im Verlauf")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/7a-befinden-verlauf.png")
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Kopf und Bauch")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/7b-kopf-bauch.png")
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Sorge im Realitätscheck")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/7c-sorge.png")
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Tageszeit und Wochentag")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/7d-tageszeit.png")
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Zyklus und Bauch")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/8b-zyklus-auswertung.png")
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Studien dazu (PubMed)")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/9-studien.png")
        rule.onNodeWithText("Einstellungen").performClick(); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/5-einstellungen.png")
        openSection("Meine Gerichte & Lebensmittel", "+ Neues Gericht")
        rule.onRoot().captureRoboImage("$out/5b-gerichte.png")
        openSection("Lebensmittelsuche", "Bevorzugte Läden")
        rule.onNodeWithText("Lidl").performClick(); rule.onNodeWithText("REWE").performClick(); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/5d-laeden.png")
        openSection("Erinnerung ans Trinken und Essen", "Bitte trinken")
        rule.onRoot().captureRoboImage("$out/5e-trinken.png")
        openSection("KI-Funktionen (optional)", "Anbieter")
        rule.onRoot().captureRoboImage("$out/5f-ki-anbieter.png")
        openSection("Meine Gerichte & Lebensmittel", "+ Neues Gericht")
        rule.onNodeWithText("Fischstäbchen mit Kartoffelpüree").performClick(); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/5c-gericht-bearbeiten.png")
        rule.onNodeWithText("Abbrechen").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Tagebuch").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Mahlzeit").performClick(); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/4a-mahlzeit-leer.png")
        rule.onAllNodes(hasSetTextAction())[0].performTextInput("Fisch"); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/4b-suche.png")
        rule.onAllNodes(hasSetTextAction())[0].performTextReplacement("Bratkartofeln mit Speck"); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/4g-suche-schlau.png")
        rule.onAllNodes(hasSetTextAction())[0].performTextReplacement("Pizza"); rule.waitForIdle()
        rule.onNodeWithText("Pizza Margherita").performClick(); rule.waitForIdle()
        rule.onAllNodes(hasSetTextAction())[0].performTextReplacement("Fisch"); rule.waitForIdle()
        rule.onNodeWithText("Fischstäbchen mit Kartoffelpüree").performClick(); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/4c-auswahl.png")
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("FODMAP-Ampel")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/4h-fodmap.png")
        rule.onAllNodes(hasSetTextAction())[0].performTextReplacement("Vollkornbrot"); rule.waitForIdle()
        rule.onAllNodesWithText("Vollkornbrot")[1].performClick(); rule.waitForIdle()
        rule.onAllNodes(hasSetTextAction())[0].performTextReplacement("Honig"); rule.waitForIdle()
        rule.onAllNodesWithText("Honig")[1].performClick(); rule.waitForIdle()
        rule.waitUntil(10_000) { rule.onAllNodesWithText("2 TL (ca. 14 g)").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("2 TL (ca. 14 g)").performScrollTo(); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/4e-mengen.png")
        rule.onAllNodes(hasSetTextAction())[0].performTextReplacement("4 Kartoffeln, Butter, 250 g Quark"); rule.waitForIdle()
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Alle 3 übernehmen")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/4f-zutaten.png")
        rule.onAllNodes(hasSetTextAction())[0].performTextReplacement(""); rule.waitForIdle()
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Pangrol 40000")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/4-mahlzeit.png")
        rule.onNodeWithText("Abbrechen").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Einstellungen").performClick(); rule.waitForIdle()
        openSection("Darstellung", "Dunkel"); rule.onNodeWithText("Dunkel").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Tagebuch").performClick(); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/6-dunkel.png")
    }

    @Test fun medPlan() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = Repo(ctx)
        val plan = listOf(de.bauchgefuehl.app.data.PlanMed("L-Thyroxin", "50 µg", "1-0-0-0"), de.bauchgefuehl.app.data.PlanMed("Pantoprazol", "20 mg", "1-0-0-0"),
            de.bauchgefuehl.app.data.PlanMed("Mebeverin", "135 mg", "1-1-1-0"), de.bauchgefuehl.app.data.PlanMed("Buscopan", "10 mg", "", kind = "bei Bedarf"))
        rule.setContent { BauchTheme("light") { de.bauchgefuehl.app.ui.MedEditor(null, emptyList(), Profile(plan = plan), repo) {} } }
        rule.waitForIdle()
        rule.onNodeWithText("Mebeverin · 1-1-1-0").performClick(); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/4g-medplan.png")
    }

    @Test fun reintro() {
        val today = LocalDate.now()
        val done = Reintro.Challenge(test = "laktose", start = today.minusDays(14).toEpochDay(), ratings = listOf(0, 0, 1))
        val sorb = Reintro.Challenge(test = "sorbit", start = today.minusDays(8).toEpochDay(), ratings = listOf(0, 2, null))
        val run = Reintro.Challenge(test = "fruktose", start = today.minusDays(1).toEpochDay(), ratings = listOf(0, null, null), meals = listOf("a", "b", null))
        val p = Profile(reintro = listOf(done, sorb, run))
        val meal = Meal("b", System.currentTimeMillis(), "Snack", listOf(Item("Honig", 304.0, 14.0, 0.0)), listOf("fruktose"))
        val screen = mutableStateOf(0)
        rule.setContent { BauchTheme("light") {
            if (screen.value == 0) androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(top = 8.dp)) {
                de.bauchgefuehl.app.ui.ReintroCard(p, listOf(meal), { _, _ -> }) {} }
            else de.bauchgefuehl.app.ui.ReintroScreen(p, emptyList(), {}) {}
        } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/11a-wiedereinfuehren-karte.png")
        screen.value = 1; rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/11b-wiedereinfuehren.png")
        rule.onNode(hasScrollAction()).performScrollToNode(hasText("Fruktane: Weizen")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/11c-wiedereinfuehren-tests.png")
    }

    @Test fun mealMeds() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = Repo(ctx)
        val pg = MealMed("enzym", "Pangrol 40000", "fett", 40000, 2000.0)
        val la = MealMed("l", "Laktase 6.000", "laktose", gPerPiece = 12.0, form = "Tablette")
        val sim = MealMed("s", "Simeticon", "keine", form = "Kapsel")
        val p = Profile(mealMeds = listOf(pg, la, sim))
        val meal = Meal(ts = System.currentTimeMillis(), meal = "Frühstück", items = listOf(Item("Milchkaffee", 40.0, 300.0, 1.6, 4.8, 4.8, 3.4),
            Item("Croissant", 406.0, 60.0, 21.0, 45.0, 10.0, 8.0)), tags = emptyList())
        val screen = mutableStateOf(0)
        rule.setContent { BauchTheme("light") {
            when (screen.value) {
                0 -> androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(top = 8.dp)) { de.bauchgefuehl.app.ui.MealMedSection(p.mealMeds) {} }
                1 -> de.bauchgefuehl.app.ui.MealMedDialog(la, {}, {}) {}
                else -> de.bauchgefuehl.app.ui.MealEditor(meal, listOf(meal), p, repo) {}
            }
        } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/12a-mahlzeit-medis.png")
        screen.value = 2; rule.waitForIdle()
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Laktase 6.000")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/12c-mahlzeit-karten.png")
    }

    @Test fun routine() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = Repo(ctx)
        val prefs = Prefs(ctx); prefs.changeMed(on = true, times = MedRoutine.DEFAULT_TIMES)
        val plan = listOf(PlanMed("Candesartancilexetil", "8mg", "1/2-0-0-0"), PlanMed("Vitamgamma D3", "2000 I.E.", "1-0-0-0"),
            PlanMed("Gingobeta", "240mg"), PlanMed("Avitale Q10 Coenzym Komplex"))
        val p = Profile(plan = plan)
        val z = ZoneId.systemDefault(); val today = LocalDate.now()
        fun at(d: LocalDate, h: Int) = d.atStartOfDay(z).toInstant().toEpochMilli() + h * 3_600_000L
        val bf = listOf(Item("Brötchen", 270.0, 60.0, 2.0), Item("Butter", 740.0, 10.0, 82.0), Item("Erdbeermarmelade", 250.0, 25.0, 0.0), Item("Kaffee", 2.0, 200.0, 0.0))
        val entries: List<Entry> = (1..9).map { Meal(ts = at(today.minusDays(it.toLong()), 8), meal = "Frühstück", items = bf, tags = listOf("kaffee")) } +
            Meal(ts = at(today.minusDays(7), 12), meal = "Mittagessen", items = listOf(Item("Hefeklöße mit Vanillesoße", 220.0, 350.0, 5.0)), tags = emptyList())
        val screen = mutableStateOf(0)
        rule.setContent { BauchTheme("light") {
            when (screen.value) {
                0 -> androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(top = 8.dp)) {
                    de.bauchgefuehl.app.ui.MedTodayCard(p, entries, listOf(0 to 1, 12 to 30, 18 to 0, 22 to 0), emptyMap(), {}) {}
                    de.bauchgefuehl.app.ui.UsualMealCard(entries, true, {}) {} }
                1 -> androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(top = 8.dp)) { de.bauchgefuehl.app.ui.MedReminderSection(prefs, p) }
                else -> de.bauchgefuehl.app.ui.MealEditor(null, entries, p, repo, preset = "Mittagessen") {}
            }
        } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/13a-routine-tagebuch.png")
        screen.value = 1; rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/13b-medikamente-erinnerung.png")
        screen.value = 2; rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/13c-mahlzeit-wie-sonst.png")
    }

    @Test fun doctorReport() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = Repo(ctx); seed(repo)
        val base = runBlocking { repo.entries.first() }; val days = runBlocking { repo.days.first() }
        // vor einigen auffälligen Stuhlgängen Schwitzen / Kreislauf (Vorboten)
        val entries = base + base.filterIsInstance<de.bauchgefuehl.app.data.Stool>().filter { it.bad }.take(5).map {
            Mood(ts = it.ts - 30 * 60_000L, stress = 5, mood = 5, sleepQ = null, flags = listOf("schwitzen", "kreislauf")) }
        val p = runBlocking { repo.profile.first() }.copy(plan = listOf(PlanMed("L-Thyroxin", "50 µg", "1-0-0-0", note = "nüchtern"), PlanMed("Pantoprazol", "20 mg", "1-0-0-0"), PlanMed("Buscopan", "10 mg", kind = "bei Bedarf")),
            done = listOf("blut", "ultra"), fam = listOf("krebs"), intol = "Laktose (leicht)", start = listOf("infekt"),
            tried = listOf(Tried("Flohsamen", "gut"), Tried("Buscopan", "kaum"), Tried("Amitriptylin", "schlecht")),
            checks = listOf(Check(System.currentTimeMillis() - 40 * 86_400_000L, "sev", listOf(6, 6, 7, 6, 5)), Check(System.currentTimeMillis() - 5 * 86_400_000L, "sev", listOf(4, 4, 5, 5, 3)), Check(System.currentTimeMillis() - 5 * 86_400_000L, "phq", listOf(1, 1, 1, 0))),
            beliefs = listOf(Belief("Zwiebeln und Knoblauch machen meinen Bauch unruhig", "tag", "fruktan"), Belief("Zu wenig Schlaf bekommt mir nicht", "sleep")),
            questions = listOf(DocQuestion("Passt meine Dosis von Pangrol 40000, oder soll sie angepasst werden?"), DocQuestion("Sollte ich auf Zöliakie getestet werden?"), DocQuestion("Ich schlafe schlecht wegen Bauchkrämpfen – was hilft?"), DocQuestion("Alte Frage", on = false)))
        val r = de.bauchgefuehl.app.report.DoctorReport(entries, days, p, 90, "Erika Mustermann", version = "test")
        val pages = de.bauchgefuehl.app.report.ReportExport.bitmaps(r)
        java.io.File(out).mkdirs()
        pages.forEachIndexed { i, b -> java.io.FileOutputStream("$out/14-bericht-${i + 1}.png").use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
        org.junit.Assert.assertTrue(pages.size >= 2)
        val prefs = Prefs(ctx); prefs.changeReport(days = 90, name = "Erika Mustermann")
        val an = de.bauchgefuehl.app.logic.Analysis(entries, days, p)
        rule.setContent { BauchTheme("light") { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(top = 8.dp).verticalScroll(androidx.compose.foundation.rememberScrollState(1500))) { de.bauchgefuehl.app.ui.DoctorReportCard(an, prefs) {} } } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/14-bericht-fragen.png")
    }

    @Test fun reportCard() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = Repo(ctx); seed(repo)
        val entries = runBlocking { repo.entries.first() }; val days = runBlocking { repo.days.first() }
        val p = runBlocking { repo.profile.first() }
        val prefs = Prefs(ctx); prefs.changeReport(days = 90, name = "Erika Mustermann")
        val an = de.bauchgefuehl.app.logic.Analysis(entries, days, p)
        rule.setContent { BauchTheme("light") { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(top = 8.dp)) { de.bauchgefuehl.app.ui.DoctorReportCard(an, prefs) {} } } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/14-bericht-karte.png")
    }

    @Test fun beliefs() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = Repo(ctx); seed(repo)
        val entries = runBlocking { repo.entries.first() }; val days = runBlocking { repo.days.first() }
        val bl = listOf(Belief("Zwiebeln und Knoblauch machen meinen Bauch unruhig", "tag", "fruktan"), Belief("Zu wenig Schlaf bekommt mir nicht", "sleep"),
            Belief("Kaffee am Morgen treibt", "food", "Kaffee"), Belief("Vor langen Fahrten esse ich lieber keine Zwiebeln"))
        val p = runBlocking { repo.profile.first() }.copy(beliefs = bl)
        // nach Zwiebel-Mahlzeiten öfter Kreislauf / kalter Schweiß
        val extra = entries.filterIsInstance<Meal>().filter { "fruktan" in it.tags }.mapIndexedNotNull { i, m -> if (i % 4 == 3) null else
            Mood(ts = m.ts + 2 * 3_600_000L, stress = 4, mood = 5, sleepQ = null, flags = listOf("kreislauf", "kaltschweiss")) }
        val an = de.bauchgefuehl.app.logic.Analysis(entries + extra, days, p)
        rule.setContent { BauchTheme("light") { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
            de.bauchgefuehl.app.ui.BeliefSection(bl, an) {} } } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/18a-erfahrungen.png")
    }

    @Test fun history() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = Repo(ctx); seed(repo)
        val entries = runBlocking { repo.entries.first() }; val days = runBlocking { repo.days.first() }
        val p = runBlocking { repo.profile.first() }.copy(start = listOf("infekt"),
            tried = listOf(Tried("Flohsamen", "gut"), Tried("Buscopan", "kaum"), Tried("Amitriptylin", "schlecht"), Tried("Low-FODMAP-Ernährung", "gut")))
        val an = de.bauchgefuehl.app.logic.Analysis(entries, days, p)
        rule.setContent { BauchTheme("light") { de.bauchgefuehl.app.ui.ProfileScreen(p, analysis = an) {} } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/19a-profil-typ.png")
    }

    @Test fun checksCard() {
        val now = System.currentTimeMillis(); val d = 86_400_000L
        val c = listOf(Check(now - 70 * d, "sev", listOf(6, 7, 6, 7, 5)), Check(now - 40 * d, "sev", listOf(5, 5, 5, 6, 4)), Check(now - 35 * d, "phq", listOf(1, 1, 0, 1)), Check(now - 5 * d, "sev", listOf(3, 4, 4, 4, 2)))
        rule.setContent { BauchTheme("light") { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) { de.bauchgefuehl.app.ui.ChecksSection(c) {} } } }
        rule.waitForIdle(); rule.onRoot().captureRoboImage("$out/19c-frageboegen.png")
    }

    @Test fun checkDialogSev() {
        rule.setContent { BauchTheme("light") { de.bauchgefuehl.app.ui.CheckDialog("sev", {}) {} } }
        rule.waitForIdle(); rule.onRoot().captureRoboImage("$out/19d-beschwerde-check.png")
    }

    @Test fun checkDialogPhq() {
        rule.setContent { BauchTheme("light") { de.bauchgefuehl.app.ui.CheckDialog("phq", {}) {} } }
        rule.waitForIdle(); rule.onRoot().captureRoboImage("$out/19e-stimmungs-check.png")
    }

    @Test fun treatments() {
        val p = Profile(tried = listOf(Tried("Flohsamen", "gut"), Tried("Buscopan", "kaum"), Tried("Amitriptylin", "schlecht"), Tried("Low-FODMAP-Ernährung", "gut")))
        rule.setContent { BauchTheme("light") { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
            de.bauchgefuehl.app.ui.TriedSection(p.tried) {} } } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/19b-behandlungen.png")
    }

    @Test fun omens() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = Repo(ctx); seed(repo)
        val raw = runBlocking { repo.entries.first() }
        val windIds = raw.filterIsInstance<de.bauchgefuehl.app.data.Stool>().filter { it.bad }.takeLast(4).map { it.id }.toSet()
        val base = raw.map { if (it is de.bauchgefuehl.app.data.Stool && it.id in windIds) it.copy(flags = it.flags + "winde") else it }
        val st = base.filterIsInstance<de.bauchgefuehl.app.data.Stool>().filter { it.bad }
        val extra = st.take(5).map { Mood(ts = it.ts - 30 * 60_000L, stress = 5, mood = 5, sleepQ = null, flags = listOf("schwitzen", "kreislauf")) } +
            st.drop(5).take(2).map { Mood(ts = it.ts - 20 * 60_000L, stress = 5, mood = 5, sleepQ = null, flags = listOf("schwindel")) } +
            listOf(Mood(ts = st.last().ts + 4 * 3_600_000L, stress = 8, mood = 4, sleepQ = null, flags = listOf("kopfschmerz")))
        val an = de.bauchgefuehl.app.logic.Analysis(base + extra, emptyList(), runBlocking { repo.profile.first() })
        rule.setContent { BauchTheme("light") { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(top = 8.dp)) { de.bauchgefuehl.app.ui.BodyCard(an) } } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/18c-vorboten.png")
    }

    @Test fun sleepDetails() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = Repo(ctx)
        val mo = Mood(ts = System.currentTimeMillis(), stress = 4, mood = 6, sleepQ = 6, wakes = 2, sleepScore = 78, bed = "23:15", up = "06:40")
        rule.setContent { BauchTheme("light") { de.bauchgefuehl.app.ui.MoodEditor(mo, Profile(sex = "m"), repo) {} } }
        rule.waitForIdle()
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Wert Ring/Uhr (0–100)")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/23a-schlaf.png")
    }

    @Test fun bpGlucose() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = Repo(ctx)
        val mo = Mood(ts = System.currentTimeMillis(), stress = 4, mood = 6, sleepQ = null, bpSys = 128, bpDia = 82, glucose = 104, weight = 81.5)
        rule.setContent { BauchTheme("light") { de.bauchgefuehl.app.ui.MoodEditor(mo, Profile(sex = "m"), repo) {} } }
        rule.waitForIdle()
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Blutzucker (mg/dl)")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/23c-blutdruck.png")
    }

    @Test fun feedbackChat() {
        val now = System.currentTimeMillis()
        val msgs = listOf(
            de.bauchgefuehl.app.data.Feedback.Msg(now - 7_200_000, false, "wunsch", "Könnte man bei Mahlzeiten noch „scharf/sehr gewürzt“ auswählen?"),
            de.bauchgefuehl.app.data.Feedback.Msg(now - 3_600_000, true, "", "Gute Idee, danke! Ist ab Version 0.42.7 drin – unter „Enthaltene Auslöser“."),
            de.bauchgefuehl.app.data.Feedback.Msg(now - 600_000, false, "fehler", "Hier hängt die Anzeige:", listOf(1, 2)))
        // Testbild statt Download
        val img = android.graphics.Bitmap.createBitmap(300, 500, android.graphics.Bitmap.Config.ARGB_8888).apply {
            android.graphics.Canvas(this).apply { drawColor(0xFFF4F5F9.toInt()); drawRect(0f, 0f, 300f, 90f, android.graphics.Paint().apply { color = 0xFF7B3F78.toInt() })
                drawRect(30f, 140f, 270f, 260f, android.graphics.Paint().apply { color = 0xFFFF8A3D.toInt() }) } }
        val bytes = java.io.ByteArrayOutputStream().also { img.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
        val theme = mutableStateOf("light")
        rule.setContent { BauchTheme(theme.value) { de.bauchgefuehl.app.ui.FeedbackScreen({ msgs }, { _, _ -> bytes }) {} } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/24a-feedback.png")
        theme.value = "dark"; rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/24b-feedback-dunkel.png")
    }

    @Test fun urineTiles() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = Repo(ctx); val prefs = Prefs(ctx)
        seed(repo); prefs.changeUrine(true)
        kotlinx.coroutines.runBlocking { repo.save(Urine(ts = System.currentTimeMillis() - 3_600_000L, urgency = 3, color = 5, amount = "normal")) }
        try {
            rule.setContent { BauchTheme(prefs.theme) { App(repo, prefs, mutableStateOf(false)) } }
            rule.waitForIdle(); Thread.sleep(300); rule.waitForIdle()
            rule.onRoot().captureRoboImage("$out/27a-fuenf-kacheln.png")
        } finally { prefs.changeUrine(false) }
    }

    @Test fun stoolWithUrine() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = Repo(ctx); val prefs = Prefs(ctx); prefs.changeUrine(true)
        try {
            rule.setContent { BauchTheme("light") { de.bauchgefuehl.app.ui.StoolEditor(null, repo) {} } }
            rule.waitForIdle()
            rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Mit Wasserlassen")); rule.onNodeWithText("Mit Wasserlassen").performClick(); rule.waitForIdle()
            rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Brennen oder Schmerz")); rule.waitForIdle()
            rule.onRoot().captureRoboImage("$out/27b-stuhl-mit-urin.png")
            rule.onNodeWithText("Speichern").performClick(); rule.waitForIdle(); Thread.sleep(300)
            val all = kotlinx.coroutines.runBlocking { repo.entriesOnce() }
            val u = all.filterIsInstance<Urine>().filter { it.id.startsWith("u-") }
            org.junit.Assert.assertTrue(u.any { x -> all.any { it is Stool && "u-" + it.id == x.id && it.ts == x.ts } })
        } finally { prefs.changeUrine(false) }
    }

    @Test fun urineFindingsCard() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = Repo(ctx); val prefs = Prefs(ctx)
        val today = java.time.LocalDate.now()
        fun at(d: Long, h: Int) = today.minusDays(d).atTime(h, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val before = kotlinx.coroutines.runBlocking { repo.profileOnce() }
        kotlinx.coroutines.runBlocking {
            repo.saveProfile(before.copy(sex = "m", born = today.year - 52))
            for (d in 1L..8L) {
                listOf(2, 4).forEach { h -> repo.save(Urine(ts = at(d, h), night = true, color = 3)) }
                (8..18 step 2).forEach { h -> repo.save(Urine(ts = at(d, h), color = if (d % 3 == 0L) 6 else 3, urgency = 4, flags = if (d % 2 == 0L && h == 8) listOf("schwach") else emptyList())) }
            }
            repo.save(Urine(ts = at(2, 20), burn = true, urgency = 8, flags = listOf("trueb")))
        }
        rule.setContent { BauchTheme("light") { App(repo, prefs, mutableStateOf(false)) } }
        rule.waitForIdle()
        rule.onNodeWithText("Auswertung").performClick(); rule.waitForIdle(); Thread.sleep(300)
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Auffälligkeiten")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/27c-urin-auffaelligkeiten.png")
        kotlinx.coroutines.runBlocking { repo.saveProfile(before); repo.entriesOnce().filterIsInstance<Urine>().forEach { repo.delete(it.id) } }
    }

    @Test fun profileBmi() {
        val today = java.time.LocalDate.now()
        fun mood(d: Long, w: Double) = Mood(ts = today.minusDays(d).atTime(8, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(), stress = 3, mood = 6, sleepQ = null, weight = w)
        val p = Profile(sex = "m", born = 1980, height = 180, dx = listOf("epi"))
        val a = de.bauchgefuehl.app.logic.Analysis(listOf(mood(120, 80.2), mood(110, 79.8), mood(5, 75.0), mood(2, 75.2)), emptyList(), p)
        rule.setContent { BauchTheme("light") { de.bauchgefuehl.app.ui.ProfileScreen(p, analysis = a) {} } }
        rule.waitForIdle()
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Ich nehme gerade bewusst ab")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/28-profil-bmi.png")
    }

    @Test fun dishImport() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val d = Dish(name = "Kesselgulasch", items = listOf(Item("Rindergulasch", 180.0, 200.0, 9.0, 0.0, 0.0, 26.0), Item("Kartoffeln", 70.0, 150.0, 0.1, 15.0, 0.8, 2.0), Item("Paprika", 30.0, 80.0, 0.3, 5.0, 4.0, 1.0)))
        rule.setContent { BauchTheme("light") { de.bauchgefuehl.app.ui.DishImportDialog(d, emptyList(), Repo(ctx)) } }
        rule.waitForIdle()
        rule.onRoot(useUnmergedTree = true).captureRoboImage("$out/29-gericht-uebernehmen.png")
    }

    @Test fun urineEditor() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val u = Urine(ts = System.currentTimeMillis(), urgency = 4, color = 3, amount = "normal")
        rule.setContent { BauchTheme("light") { de.bauchgefuehl.app.ui.UrineEditor(u, Repo(ctx)) {} } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/27-wasserlassen.png")
    }

    @Test fun appShare() {
        rule.setContent { BauchTheme("dark") { androidx.compose.material3.Surface { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(16.dp)) {
            androidx.compose.runtime.CompositionLocalProvider(de.bauchgefuehl.app.ui.LocalCollapsibleCards provides false) { de.bauchgefuehl.app.ui.AppShareCard() } } } } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/26-app-teilen.png")
    }

    @Test fun triggerMeals() {
        val t0 = System.currentTimeMillis() - 40 * 86_400_000L
        val e = mutableListOf<Entry>()
        val fat = listOf("Brathering" to 15.0, "Bratwurst" to 25.0, "Pommes frites" to 15.0, "Schweinebraten" to 18.0, "Leberkäse" to 25.0, "Käsespätzle" to 9.0)
        for (i in 0 until 12) { val t = t0 + i * 3 * 86_400_000L
            val f = i % 2 == 0
            val (n, f100) = fat[(i / 2) % fat.size]
            e += Meal(ts = t, meal = "Mittagessen", items = if (f) listOf(Item(n, 250.0, 150.0 + i * 10, fat100 = f100), Item("Kartoffeln", 70.0, 150.0, fat100 = 0.1))
                else listOf(Item("Reis gekocht", 130.0, 200.0, fat100 = 0.3)), tags = if (f) listOf("fett") else emptyList())
            e += Stool(ts = t + 8 * 3_600_000L, bristol = if (f && i != 4) 6 else 4, urgency = 4, pain = 2, bloating = 2, flags = emptyList(), note = "") }
        val a = de.bauchgefuehl.app.logic.Analysis(e, emptyList(), Profile())
        rule.setContent { BauchTheme("light") { de.bauchgefuehl.app.ui.StatsScreen(a) } }
        rule.waitForIdle()
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("▾ Die", substring = true)); rule.waitForIdle()
        rule.onAllNodes(hasText("▾ Die", substring = true))[0].performClick(); rule.waitForIdle()
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Mögliche Auslöser")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/2b-ausloeser-mahlzeiten.png")
        rule.onNodeWithText("Danach auffällig").performClick(); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/2c-ausloeser-auffaellig.png")
    }

    @Test fun intakeLines() {
        val t = System.currentTimeMillis()
        val ms = listOf(Meal(ts = t, meal = "Getränk", items = listOf(Item("Kaffee", 2.0, 400.0), Item("Bier", 43.0, 500.0)), tags = emptyList()),
            Meal(ts = t, meal = "Snack", items = listOf(Item("Kaugummi zuckerfrei", 200.0, 15.0, sweet = listOf("Sorbit"), polyol100 = 60.0)), tags = emptyList()))
        rule.setContent { BauchTheme("light") { androidx.compose.material3.Surface { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(16.dp)) {
            de.bauchgefuehl.app.ui.IntakeLines(de.bauchgefuehl.app.logic.Intake.day(ms), 80.0) } } } }
        rule.waitForIdle(); rule.onNodeWithText("Antippen: Was bedeuten die Richtwerte?").performClick(); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/25c-richtwerte.png")
    }

    @Test fun supplementEditor() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = Repo(ctx)
        val p = Profile(supps = listOf(Supp("Orthomol Fertil plus", listOf("zink", "vitc", "omega3", "q10", "carnitin", "selen", "bvit"), "2025-12", "1 Beutel (4 Tabletten)",
            amounts = mapOf("zink" to 10.0, "vitc" to 240.0, "selen" to 80.0))))
        val med = Med(ts = System.currentTimeMillis(), name = "Orthomol Fertil plus", dose = "1 Portion", kind = "regelmäßig")
        rule.setContent { BauchTheme("light") { de.bauchgefuehl.app.ui.MedEditor(med, listOf(med), p, repo) {} } }
        rule.waitForIdle()
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Für den Bauch wichtige Inhaltsstoffe (optional)")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/25a-ergaenzung.png")
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Nehme ich seit (Monat), z. B. 12.2025")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/25b-ergaenzung-mengen.png")
    }

    @Test fun medRoutine() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = Repo(ctx)
        val plan = listOf(de.bauchgefuehl.app.data.PlanMed("Candesartan", "8 mg", "1/2-0-0-0"), de.bauchgefuehl.app.data.PlanMed("Vitamin D3", "2000 I.E.", "1-0-0-0"))
        rule.setContent { BauchTheme("light") { de.bauchgefuehl.app.ui.MedEditor(null, emptyList(), Profile(plan = plan, meds = "Q10 200 mg"), repo) {} } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/23b-med-routine.png")
    }

    @Test fun bodySymptoms() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = Repo(ctx)
        val mo = Mood(ts = System.currentTimeMillis(), stress = 7, mood = 4, sleepQ = null, flags = listOf("kreislauf", "kaltschweiss", "schwindel", "winde"))
        rule.setContent { BauchTheme("light") { de.bauchgefuehl.app.ui.MoodEditor(mo, Profile(sex = "m"), repo) {} } }
        rule.waitForIdle()
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Winde riechen streng")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/18b-koerper.png")
    }

    @Test fun painMap() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val st = de.bauchgefuehl.app.data.Stool(ts = System.currentTimeMillis(), bristol = 6, urgency = 6, pain = 6, bloating = 5, flags = emptyList(), spots = listOf("ul", "mm"))
        rule.setContent { BauchTheme("light") { de.bauchgefuehl.app.ui.StoolEditor(st, Repo(ctx)) {} } }
        rule.waitForIdle()
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Blähungen")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/16d-schmerzort.png")
    }

    @Test fun setupOverview() {
        val p = Profile(sex = "w", born = 1982, height = 168, sub = "M", since = 2018, mealMeds = emptyList())
        rule.setContent { BauchTheme("light") { de.bauchgefuehl.app.ui.SetupScreen(p, null, emptyList(), {}, {}, {}) {} } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/22a-einrichtung.png")
    }

    @Test fun setupStep() {
        val p = Profile(sex = "w", born = 1982, height = 168, sub = "M", since = 2018)
        rule.setContent { BauchTheme("light") { de.bauchgefuehl.app.ui.SetupScreen(p, null, emptyList(), {}, {}, {}) {} } }
        rule.waitForIdle()
        rule.onNodeWithText("Dein Reizdarm").performClick(); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/22b-einrichtung-schritt.png")
    }

    @Test fun workAway() {
        val p = Profile(working = "ja", away = listOf(de.bauchgefuehl.app.data.Away(java.time.LocalDate.of(2026, 7, 1), java.time.LocalDate.of(2026, 7, 14), "verreist", "Italien"),
            de.bauchgefuehl.app.data.Away(java.time.LocalDate.of(2026, 10, 3), java.time.LocalDate.of(2026, 10, 3), "frei")))
        rule.setContent { BauchTheme("light") { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) { de.bauchgefuehl.app.ui.ProfileScreen(p, step = "alltag") {} } } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/22d-arbeit-urlaub.png")
    }

    @Test fun tour() {
        rule.setContent { BauchTheme("light") { de.bauchgefuehl.app.ui.TourScreen(1, { _, _ -> }) {} } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/22c-tour.png")
    }

    @Test fun toiletScreen() {
        rule.setContent { BauchTheme("light") { de.bauchgefuehl.app.ui.ToiletScreen {} } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/21a-toilette.png")
    }

    @Test fun toiletCard() {
        rule.setContent { BauchTheme("light") { de.bauchgefuehl.app.ui.ToiletScreen {} } }
        rule.waitForIdle()
        rule.onNodeWithText("Karte zeigen").performClick(); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/21b-toilette-karte.png")
    }

    @Test fun practiceList() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        rule.setContent { BauchTheme("light") { de.bauchgefuehl.app.ui.PracticeScreen(null, Repo(ctx)) {} } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/20a-uebungen.png")
    }

    @Test fun practiceRun() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        rule.setContent { BauchTheme("light") { de.bauchgefuehl.app.ui.PracticeScreen(null, Repo(ctx)) {} } }
        rule.waitForIdle()
        rule.onNodeWithText("Bauch beruhigen").performClick(); rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Los geht's").performClick(); rule.mainClock.advanceTimeBy(1500)
        rule.onRoot().captureRoboImage("$out/20b-uebung-laeuft.png")
    }

    @Test fun ownFactors() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val mo = Mood(ts = System.currentTimeMillis(), stress = 5, mood = 6, sleepQ = null, flags = listOf("x:Kaffee", "x:spät gegessen", "haut"))
        rule.setContent { BauchTheme("light") { de.bauchgefuehl.app.ui.MoodEditor(mo, Profile(factors = listOf("Kaffee", "Alkohol", "spät gegessen", "Wetterumschwung")), Repo(ctx)) {} } }
        rule.waitForIdle()
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Neuer Faktor")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/18d-eigene-faktoren.png")
    }

    @Test fun mealIcons() {
        rule.setContent { BauchTheme("light") {
            androidx.compose.foundation.layout.Row(androidx.compose.ui.Modifier.padding(16.dp)) {
                listOf("Frühstück", "Mittagessen", "Abendessen", "Snack").forEach {
                    de.bauchgefuehl.app.ui.MealIcon(it, androidx.compose.ui.Modifier.padding(4.dp).size(84.dp)) }
            }
        } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/0-mahlzeit-symbole.png")
    }

    @Test fun stoolOdor() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = Repo(ctx)
        val st = de.bauchgefuehl.app.data.Stool(ts = System.currentTimeMillis(), bristol = 6, urgency = 7, pain = 3, bloating = 6, flags = listOf("winde", "windegeruch"), odor = 3)
        rule.setContent { BauchTheme("light") { de.bauchgefuehl.app.ui.StoolEditor(st, repo) {} } }
        rule.waitForIdle()
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Notiz")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/16b-stuhl-geruch.png")
    }

    @Test fun stoolMore() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = Repo(ctx)
        val st = de.bauchgefuehl.app.data.Stool(ts = System.currentTimeMillis(), bristol = 6, urgency = 5, pain = 2, bloating = 4, flags = listOf("fettig", "unverdaut"), odor = 3, color = "gelb", amount = 3)
        rule.setContent { BauchTheme("light") { de.bauchgefuehl.app.ui.StoolEditor(st, repo) {} } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/16c-stuhl-oben.png")
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Unverdautes sichtbar")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/16c-stuhl-mehr.png")
    }

    @Test fun mixedStool() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = Repo(ctx)
        val st = de.bauchgefuehl.app.data.Stool(ts = System.currentTimeMillis(), bristol = 3, urgency = 6, pain = 3, bloating = 4, flags = emptyList(), bristolEnd = 6)
        rule.setContent { BauchTheme("light") { de.bauchgefuehl.app.ui.StoolEditor(st, repo) {} } }
        rule.waitForIdle()
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("Zum Schluss")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/16-stuhl-wechsel.png")
    }

    @Test fun favorites() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = Repo(ctx); seed(repo)
        val entries = runBlocking { repo.entries.first() }; val days = runBlocking { repo.days.first() }
        val favs = listOf(Fav(Item("Haferflocken", 370.0, 50.0, 7.0, 59.0, 1.0, 13.5)), Fav(Item("Hafermilch", 45.0, 200.0, 1.5, 6.5, 4.0, 1.0)),
            Fav(Item("Reis mit Hähnchen", 150.0, 400.0, 3.0, 18.0, 3.0, 8.0)), Fav(Item("Kaffee", 2.0, 200.0, 0.0, 0.3, 0.0, 0.2), listOf("kaffee")))
        val p = runBlocking { repo.profile.first() }.copy(favs = favs)
        runBlocking { repo.saveProfile(p) }
        val prefs = Prefs(ctx)
        val screen = mutableStateOf(0)
        rule.setContent { BauchTheme("light") {
            when (screen.value) {
                0 -> de.bauchgefuehl.app.ui.MealEditor(null, entries, p, repo, preset = "Frühstück") {}
                else -> androidx.compose.runtime.CompositionLocalProvider(de.bauchgefuehl.app.ui.LocalCollapsibleCards provides true) {
                    de.bauchgefuehl.app.ui.SettingsScreen(repo, prefs) { de.bauchgefuehl.app.logic.Analysis(entries, days, p) } }
            }
        } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/15a-favoriten-leer.png")
        rule.onNodeWithText("♥ Favoriten").performClick(); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/15c-reiter-offen.png")
        rule.onNodeWithText("♥ Favoriten").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Lebensmittel, Gericht oder Marke").performTextInput("hafer")
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/15b-favoriten-suche.png")
        rule.onAllNodes(hasSetTextAction())[0].performTextReplacement("Lychee"); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/17-obst-litschi.png")
        rule.onAllNodes(hasSetTextAction())[0].performTextReplacement("Banane"); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/17b-bananen.png")
        rule.onAllNodes(hasSetTextAction())[0].performTextReplacement("Litschi"); rule.waitForIdle()
        rule.onAllNodesWithText("Litschi")[1].performClick(); rule.waitForIdle()
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText("FODMAP-Ampel")); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/17c-litschi-menge.png")
        screen.value = 1; rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/15c-einstellungen.png")
        rule.onNodeWithText("Favoriten (4)").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("Meine Gerichte & Lebensmittel").performScrollTo(); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/15d-einstellungen-favoriten.png")
        runBlocking { repo.saveProfile(p.copy(favs = emptyList())) }
    }

    @Test fun glossary() {
        rule.setContent { BauchTheme("light") { de.bauchgefuehl.app.ui.GlossaryDialog(de.bauchgefuehl.app.ui.Glossary.of("Polyole")!!) {} } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/3c-begriff.png")
    }

    @Test fun vision() {
        val hits = FoodMap.suggestCrops(listOf(listOf("Fried fish" to 0.48f, "Tafelspitz" to 0.13f), listOf("Fried fish" to 0.22f), listOf("Potato wedges" to 0.18f, "Home fries" to 0.09f),
            listOf("Potato salad" to 0.15f), listOf("Baked potato" to 0.07f), listOf("Tafelspitz" to 0.23f, "Schnitzel" to 0.11f)))
        rule.setContent {
            BauchTheme("light") {
                androidx.compose.material3.Surface {
                    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(16.dp)) {
                        de.bauchgefuehl.app.ui.VisionCard(hits, true, {}, {}, {}, {})
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/4d-foto-offline.png")
    }

    /** Große Systemschrift (130 %, wie auf manchen Xiaomi-Handys): links wie Handy, rechts „Begrenzt“. */
    @Test fun bigFont() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = Repo(ctx); val prefs = Prefs(ctx)
        seed(repo)
        org.robolectric.RuntimeEnvironment.setFontScale(1.3f)
        val mode = androidx.compose.runtime.mutableStateOf("system")
        rule.setContent {
            val d = androidx.compose.ui.platform.LocalDensity.current
            prefs.changeTextSize(mode.value)
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, prefs.fontScale(d.fontScale))) {
                BauchTheme(prefs.theme) { App(repo, prefs, mutableStateOf(false)) }
            }
        }
        rule.waitForIdle(); Thread.sleep(300); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/10a-schrift-gross.png")
        mode.value = "limit"; rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/10b-schrift-begrenzt.png")
        prefs.changeTextSize("system"); org.robolectric.RuntimeEnvironment.setFontScale(1f)
    }
}

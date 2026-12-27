package de.bauchgefuehl.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.bauchgefuehl.app.data.*
import de.bauchgefuehl.app.logic.Analysis
import de.bauchgefuehl.app.logic.Literature
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class HealthPubMedTest {
    private val today = LocalDate.now()
    private fun at(d: LocalDate, h: Int) = d.atTime(h, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test fun migrationFrom2KeepsDays() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val f = ctx.getDatabasePath("mig.db"); f.parentFile?.mkdirs(); f.delete()
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(f, null).apply {
            execSQL("CREATE TABLE IF NOT EXISTS `entries` (`id` TEXT NOT NULL, `type` TEXT NOT NULL, `ts` INTEGER NOT NULL, `json` TEXT NOT NULL, PRIMARY KEY(`id`))")
            execSQL("CREATE TABLE IF NOT EXISTS `health_days` (`date` TEXT NOT NULL, `steps` INTEGER, `sleepMin` INTEGER, `restHr` INTEGER, `weight` REAL, `hrv` REAL, `kcalTotal` REAL, `kcalActive` REAL, PRIMARY KEY(`date`))")
            execSQL("INSERT INTO health_days (date, steps, kcalTotal) VALUES ('2026-12-01', 5000, 2100.0)")
            version = 2; close()
        }
        val db = Room.databaseBuilder(ctx, AppDb::class.java, "mig.db").addMigrations(AppDb.M1_2, AppDb.M2_3, AppDb.M3_4, AppDb.M4_5).allowMainThreadQueries().build()
        val d = db.dao().days().first().single()
        assertEquals(5000L, d.steps); assertNull(d.hrAvg); assertNull(d.spo2)
        db.dao().putDays(listOf(d.copy(hrAvg = 70, spo2 = 96.5, exerciseMin = 30)))
        assertEquals(70, db.dao().days().first().single().hrAvg)
        db.close()
    }

    @Test fun watchValuesInAnalysis() {
        val days = (0 until 14).map { i -> val d = today.minusDays(i.toLong())
            HealthDay(d.toString(), steps = 6000, hrAvg = if (i % 4 == 0) 88 else 70, spo2 = 96.0, spo2Min = if (i < 3) 88.0 else 94.0,
                exerciseMin = if (i % 2 == 0) 45 else 0, tempMax = if (i == 10) 38.4 else null) }
        val e = (0 until 14).map { i -> Stool(ts = at(today.minusDays(i.toLong()), 9), bristol = if (i % 2 == 0) 4 else 6, urgency = 3, pain = 2, bloating = 2, flags = emptyList()) }
        val a = Analysis(e, days, Profile())
        assertTrue(today.minusDays(10) in a.sickDays && today.minusDays(9) in a.sickDays)
        val train = a.life.first { it.label == "Training ab 30 Min." }; val none = a.life.first { it.label == "Ohne Training" }
        assertEquals(0.0, train.rate.r!!, 0.001); assertEquals(1.0, none.rate.r!!, 0.001)
        assertTrue(a.life.any { it.label.startsWith("Puls erhöht") })
        assertTrue(a.watchSummary()!!.contains("SpO₂"))
        assertTrue(a.redFlags().any { it.second.contains("Schlafapnoe") })
        assertTrue(a.report().contains("Uhr/Health Connect"))
    }

    @Test fun feverFromWatchTemperature() {
        val e = listOf(Stool(ts = at(today, 9), bristol = 7, urgency = 8, pain = 3, bloating = 1, flags = emptyList()))
        assertNotNull(de.bauchgefuehl.app.ui.feverAlarm(e, today, listOf(HealthDay(today.toString(), tempMax = 38.7))))
        assertNull(de.bauchgefuehl.app.ui.feverAlarm(e, today, listOf(HealthDay(today.toString(), tempMax = 37.1))))
    }

    @Test fun pubMedParsing() {
        val json = """{"result":{"uids":["34376515"],"34376515":{"title":"Efficacy of a low FODMAP diet in irritable bowel syndrome.","source":"Gut","pubdate":"2022 Jun","pubtype":["Journal Article","Systematic Review","Network Meta-Analysis"]}}}"""
        val p = PubMed.parseSummaries(json).single()
        assertEquals("Meta-Analyse", p.kind); assertEquals("2022", p.year); assertEquals("https://pubmed.ncbi.nlm.nih.gov/34376515/", p.url)
        assertFalse(p.title.endsWith("."))
        val xml = """<PubmedArticleSet><PubmedArticle><MedlineCitation><PMID Version="1">34376515</PMID><Abstract>
            <AbstractText Label="OBJECTIVE">Low <i>FODMAP</i> &amp; IBS.</AbstractText><AbstractText Label="CONCLUSION">It works.</AbstractText></Abstract></MedlineCitation></PubmedArticle></PubmedArticleSet>"""
        assertEquals("OBJECTIVE: Low FODMAP & IBS. CONCLUSION: It works.", PubMed.parseAbstracts(xml)["34376515"])
        assertEquals("pancreatic enzyme OR pancrelipase OR exocrine pancreatic insufficiency", PubMed.medQuery("Pangrol 40000"))
        assertEquals("butylscopolamine OR hyoscine OR antispasmodics", PubMed.medQuery("Buscopan"))
        assertTrue(PubMed.query(PubMed.Topic("k", "Kaffee", "coffee")).contains("irritable bowel"))
    }

    @Test fun topicsFromOwnData() {
        val p = Profile(meds = "Buscopan", mealMeds = listOf(MealMed("enzym", "Pangrol 40000", "fett", 40000, 2000.0)))
        val t = Literature.topics(Analysis(emptyList(), emptyList(), p))
        assertTrue(t.any { it.label == "Buscopan" }); assertTrue(t.any { it.query.contains("pancrea") })
        assertTrue(t.size <= 6)
    }

    /** Echte Abfrage; nur mit PUBMED_LIVE=1, damit der Build nicht vom Netz abhängt. */
    @Test fun livePubMed() = runBlocking {
        assumeTrue(System.getenv("PUBMED_LIVE") == "1")
        val l = PubMed.search(PubMed.Topic("kaffee", "Kaffee", "coffee OR caffeine"))
        assertTrue(l.isNotEmpty()); l.forEach { println("${it.id} ${it.kind} ${it.year} ${it.journal}: ${it.title}") }
        val lit = PubMed.literatureFor(listOf(PubMed.Topic("buscopan", "Buscopan", PubMed.medQuery("Buscopan")!!)))
        println(lit.take(600)); for (q in listOf("Buscopan", "Pangrol", "Flohsamen")) PubMed.search(PubMed.Topic(q, q, PubMed.medQuery(q)!!)).forEach { println("$q: ${it.kind} ${it.year} ${it.title}") }; PubMed.search(PubMed.Topic("z", "Zyklus", "menstrual cycle OR menstruation OR endometriosis")).forEach { println("Zyklus: ${it.kind} ${it.year} ${it.title}") }; assertTrue(lit.contains("PMID"))
    }
}

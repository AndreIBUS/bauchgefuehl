package de.bauchgefuehl.app

import de.bauchgefuehl.app.data.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MedPlanIngredientsTest {
    // Aufbau wie im bundeseinheitlichen Medikationsplan (Data-Matrix-Inhalt)
    private val plan = """<MP v="026" U="02BD2867FB024401A590D59D94E1FFAE" l="de-DE" a="1" z="2"><P g="Erika" f="Musterfrau" b="19620511"/><A n="Praxis Dr. Muster"/>""" +
        """<S><M p="00327155" m="1" du="1"/><M a="L-Thyroxin" f="TAB" m="1" r="Schilddrüse"><W w="Levothyroxin-Natrium" s="50 µg"/></M>""" +
        """<M p="02484404" t="bei Krämpfen"/></S><S c="411"><M a="Buscopan" f="FTA" i="max. 5 täglich"/></S></MP>"""

    @Test fun parsesPlan() {
        val p = MedPlan.parse("\u001d" + plan)!!
        assertEquals(1, p.page); assertEquals(2, p.pages)
        assertEquals(4, p.meds.size)
        val (a, b, c, d) = p.meds
        assertEquals("", a.name); assertEquals("00327155", a.pzn); assertEquals("1-0-0-0", a.schema); assertEquals("regelmäßig", a.kind)
        assertEquals("L-Thyroxin", b.name); assertEquals("50 µg", b.strength); assertEquals("50 µg · 1-0-0-0", b.dose)
        assertTrue(b.note.contains("Grund: Schilddrüse")); assertTrue(b.note.contains("Tablette")); assertTrue(b.note.contains("Levothyroxin"))
        assertEquals("bei Krämpfen", c.schema)
        assertEquals("Buscopan", d.name); assertEquals("bei Bedarf", d.kind)
        assertNull(MedPlan.parse("-12345678"))
    }

    @Test fun namesFromKnownPzn() {
        val meds = MedPlan.parse(plan)!!.meds
        val filled = MedPlan.fillNames(meds, listOf(Med(ts = 1, name = "Pantoprazol 20", dose = "", kind = "", pzn = "00327155")), emptyList())
        assertEquals("Pantoprazol 20", filled[0].name)
        assertEquals("", filled[2].name)
        assertEquals(filled, MedPlan.fromJson(MedPlan.toJson(filled)))
        val prof = Profile(meds = "x", plan = filled)
        assertEquals(filled, Codec.parseProfile(Codec.profileJson(prof)).plan)
    }

    @Test fun splitsIngredients() {
        assertTrue(Ingredients.split("Kartoffeln").isEmpty())
        val hits = Ingredients.findAll("4 Kartoffeln, Butter und 250 g Quark", emptyList())
        assertEquals(3, hits.size)
        assertEquals("Kartoffeln gekocht", hits[0].item?.name); assertEquals(320.0, hits[0].item!!.g, 0.1)
        assertEquals("Butter", hits[1].item?.name)
        assertTrue(hits[2].item!!.name.contains("quark", true)); assertEquals(250.0, hits[2].item!!.g, 0.1)
        assertNull(Ingredients.findAll("Kartoffeln, Xyzzyquatsch", emptyList())[1].item)
    }

    @Test fun findsOwnDishByIngredients() {
        val d = Dish(name = "Pellkartoffeln mit Quark", items = listOf(Item("Kartoffeln gekocht", 75.0, 320.0, 0.1), Item("Speisequark", 100.0, 200.0, 4.0)))
        assertEquals(listOf(d), Ingredients.dishesWith("kartoffeln, quark", listOf(d)))
        assertTrue(Ingredients.dishesWith("kartoffeln, lachs", listOf(d)).isEmpty())
    }
}

@RunWith(RobolectricTestRunner::class)
class InputCheckTest {
    @Test fun noFalseAlcohol() {
        val tom = Item("Cocktailtomaten", 20.0, 100.0, 0.2, 3.0, 2.6, 1.0)
        assertNull(de.bauchgefuehl.app.logic.Intake.alcohol(tom))
        assertNotNull(de.bauchgefuehl.app.logic.Intake.alcohol(Item("Cocktail", 150.0, 200.0, 0.0)))
        val salad = "Joghurt-Dressing (Wasser, Branntweinessig, Zitronensaft), Kochschinken (Schweinefleisch, Nitritpökelsalz)"
        assertFalse("alkohol" in K.tagsFromText(salad))
        assertTrue("alkohol" in K.tagsFromText("Rotwein, Weinbrand"))
        assertFalse("alkohol" in K.tagsFromText("Rumpsteak mit Weintrauben"))
        assertTrue(K.tagReasons("Pizza mit Knoblauch").containsKey("fruktan"))
    }

    @Test fun flagsWrongProduct() {
        val iss = Nutrition.check(Item("Cocktailtomaten", 131.0, 100.0, 5.7, 12.0, 8.0, 3.0))
        assertNotNull(iss); assertEquals("Tomate", iss!!.fix?.name)
        assertNull(Nutrition.check(Item("Cocktailtomaten", 20.0, 100.0, 0.2, 3.0, 2.6, 1.0)))
    }

    @Test fun logWrites() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        InputLog.init(ctx); InputLog.clear(); InputLog.setEnabled(ctx, true)
        InputLog.meal(Meal(ts = 1, meal = "Mittagessen", items = listOf(Item("Cocktailtomaten", 20.0, 100.0, 0.2, 3.0, 2.6, 1.0)), tags = listOf("fruktose")),
            de.bauchgefuehl.app.logic.Intake.day(emptyList()))
        val t = InputLog.read()
        assertTrue(t, t.contains("Mahlzeit gespeichert: Mittagessen") && t.contains("Cocktailtomaten: 100 g") && t.contains("Fruktose"))
        assertEquals(1, InputLog.size())
        InputLog.setEnabled(ctx, false); InputLog.add("x"); assertEquals(1, InputLog.size()); InputLog.setEnabled(ctx, true)
    }
}

@RunWith(RobolectricTestRunner::class)
class OffWarningTest {
    @Test fun mixedUpEntry() {
        val bad = OpenFoodFacts.Product("20216221", "Cocktailtomaten", "Real", 131.0, 100.0, 5.7, "", emptyList(), 0.0, 0.0, 20.0, "Lidl", "Bavette d'Aloyau sous vide")
        val good = OpenFoodFacts.Product("1", "Cocktailtomaten", "Lidl", 20.0, 100.0, 0.2, "", emptyList(), 3.0, 2.6, 1.0)
        assertTrue(bad.warning!!.contains("Bavette")); assertNull(good.warning)
        assertEquals(listOf(good, bad), OpenFoodFacts.rank("cocktailtomaten", listOf(bad, good)))
        assertNull(OpenFoodFacts.Product("2", "Vollmilch", "", 64.0, 200.0, 3.5, "", emptyList(), 4.8, 4.8, 3.4, "", "Whole milk").warning)
    }
}

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class CodeFromPhotoTest {
    @Test fun readsDenseDataMatrix() {
        // Großer Plan mit Umlauten, ähnlich dicht wie ein echter Medikationsplan
        val xml = "<MP v=\"026\" U=\"ABCDEF0123456789\" l=\"de-DE\"><P g=\"Max\" f=\"Müller\" b=\"19560217\"/><S>" +
            (1..8).joinToString("") { "<M a=\"Präparat $it\" m=\"1\" v=\"1\" r=\"Blutdruck\"><W w=\"Wirkstoff $it\" s=\"${it * 5} mg\"/></M>" } + "</S></MP>"
        val m = com.google.zxing.datamatrix.DataMatrixWriter().encode(xml, com.google.zxing.BarcodeFormat.DATA_MATRIX, 0, 0)
        val cell = 8; val pad = 60
        val w = m.width * cell + 2 * pad; val h = m.height * cell + 2 * pad
        val px = IntArray(w * h) { android.graphics.Color.WHITE }
        for (y in 0 until m.height) for (x in 0 until m.width) if (m[x, y])
            for (dy in 0 until cell) for (dx in 0 until cell) px[(pad + y * cell + dy) * w + pad + x * cell + dx] = android.graphics.Color.BLACK
        val b = android.graphics.Bitmap.createBitmap(px, w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val raw = CodeFromPhoto.decode(b)
        assertNotNull(raw)
        val p = MedPlan.parse(raw!!)!!
        assertEquals(8, p.meds.size); assertEquals("Präparat 3", p.meds[2].name); assertEquals("1-0-1-0", p.meds[2].schema)
    }
}

@RunWith(RobolectricTestRunner::class)
class MedPlanRobustTest {
    @Test fun dirtyXml() {
        val raw = "\u001d<MP v=\"026\" U=\"X\"><S><M a=\"Ramipril\" m=\"1\" r=\"Blutdruck & Herz\"/>\u0004<M a=\"Vit. D3\" t=\"1x wöchentlich\"/></S></MP>"
        val p = MedPlan.parse(raw)!!
        assertEquals(2, p.meds.size); assertTrue(p.meds[0].note.contains("Blutdruck & Herz")); assertEquals("1x wöchentlich", p.meds[1].schema)
    }
}

class PlanOcrTest {
    private fun b(t: String, x: Int, y: Int, w: Int = 150) = PlanOcr.Box(t, x, y, x + w, y + 20)

    @Test fun namesFromTable() {
        // Kopf: Wirkstoff | Handelsname | Stärke | Form | Mo Mi Ab zN | Einheit | Hinweise | Grund
        val boxes = listOf(
            b("Max Mustermann geb. am 17.02.1956", 0, 20, 400),
            b("Wirkstoff", 0, 100), b("Handelsname", 200, 100), b("Stärke", 400, 100, 60), b("Form", 480, 100, 60), b("Grund", 900, 100, 80),
            b("Candesartan", 0, 160), b("Candesartan AbZ", 200, 160), b("8 mg", 400, 160, 60), b("Tabl", 480, 160, 60), b("Blutdruck", 900, 160, 90),
            b("Colecalciferol", 0, 220), b("Dekristol 20000", 200, 220), b("20000 IE", 400, 220, 60), b("Kaps", 480, 220, 60), b("Vit. D3, Knochen", 900, 220, 150),
            b("Bedarfsmedikation", 0, 270, 900),
            b("Ginkgo-biloba-Extrakt", 0, 300), b("Tebonin intens", 200, 300), b("120 mg", 400, 300, 60), b("Gingko biloba", 900, 300, 120),
        )
        val meds = listOf(PlanMed("", pzn = "1", note = "Grund: Blutdruck"), PlanMed("", pzn = "2", note = "Grund: Vit. D3, Knochen"), PlanMed("", pzn = "3"))
        assertEquals(listOf("Candesartan AbZ", "Dekristol 20000", "Tebonin intens"), PlanOcr.names(boxes, meds))
        assertEquals(listOf(null, null, null), PlanOcr.names(boxes.filter { it.text != "Handelsname" }, meds))
    }
}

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

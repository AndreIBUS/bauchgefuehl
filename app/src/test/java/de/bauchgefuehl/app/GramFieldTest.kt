package de.bauchgefuehl.app

import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import de.bauchgefuehl.app.ui.BauchTheme
import de.bauchgefuehl.app.ui.GramField
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GramFieldTest {
    @get:Rule val rule = createComposeRule()

    @Test fun clearAndRetype() {
        val g = mutableDoubleStateOf(70.0)
        rule.setContent { BauchTheme("light") { GramField("g", g.doubleValue, { g.doubleValue = it }) } }
        val f = rule.onNode(hasSetTextAction())
        f.assertTextContains("70")
        f.performTextClearance(); rule.waitForIdle()
        assertEquals(0.0, g.doubleValue, 0.0)
        // Feld wirklich leer (die graue „0“ ist nur Platzhalter), kein erzwungenes „0“ vor dem Cursor
        f.assert(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.EditableText, androidx.compose.ui.text.AnnotatedString("")))
        f.performTextInput("150"); rule.waitForIdle()
        assertEquals(150.0, g.doubleValue, 0.0)
        f.assertTextContains("150")
        // Änderung von außen (z. B. Portion antippen) wird übernommen
        g.doubleValue = 45.0; rule.waitForIdle()
        f.assertTextContains("45")
    }
}

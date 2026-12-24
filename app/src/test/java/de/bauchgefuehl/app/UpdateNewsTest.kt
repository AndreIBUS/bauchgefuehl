package de.bauchgefuehl.app

import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateNewsTest {
    @Test fun keepsBulletsDropsGithubNoise() {
        assertEquals(listOf("Favoriten ♥", "Einstellungen eingeklappt"),
            Updater.news("- Favoriten ♥\n\n* **Einstellungen** eingeklappt\n"))
        assertEquals(emptyList<String>(),
            Updater.news("## What's Changed\n**Full Changelog**: https://github.com/x/y/compare/v0.26.0...v0.27.0"))
    }
}

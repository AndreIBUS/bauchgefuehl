# Bauchgefühl – Hinweise für die Arbeit am Code

Android-App (Kotlin, Jetpack Compose, Room). Sprache der App und der Doku: Deutsch.

## Hilfe immer mitpflegen (Pflicht)
Jede Änderung, die Bedienung oder Funktionen betrifft, aktualisiert im selben Commit:
1. `app/src/main/assets/hilfe/index.html`: die In-App-Hilfe (schwarze Schrift auf Weiß, Kapitel ergänzen oder anpassen; Bilder in `assets/hilfe/`, bei Bedarf aus den Roborazzi-Screenshots in `app/build/screens` neu erzeugen).
2. `docs/Bauchgefuehl-Anleitung.pdf`: neu erzeugen mit `node tools/anleitung-pdf.js docs/Bauchgefuehl-Anleitung.pdf <Version>`.

Der Release-Workflow erzeugt die PDF zusätzlich aus der HTML und hängt sie als `Bauchgefuehl-Anleitung-<Version>.pdf` an jedes Release.

## Release
- Version in `app/build.gradle.kts` erhöhen (`?: "x.y.z"`) und in `docs/neu.md` einen Abschnitt `## x.y.z` mit 1–3 kurzen Stichpunkten für Nutzer ergänzen (wird Release-Text und erscheint im Update-Hinweis der App), auf `main` pushen. `.github/workflows/release.yml` testet, baut, signiert und veröffentlicht `v<Version>` mit APK und Anleitung.
- Vorher `./gradlew testDebugUnitTest` laufen lassen.
- Fertige Änderungen ohne Rückfrage veröffentlichen (Wunsch des Nutzers), sobald Tests, Hilfe und PDF stimmen.

## Nie committen
Signaturschlüssel und Secrets (`keystore/`, `KEYSTORE_BASE64.txt`, `release/`, `*.bundle`, `local.properties`). Der KI-Schlüssel des Nutzers bleibt nur auf dem Gerät.

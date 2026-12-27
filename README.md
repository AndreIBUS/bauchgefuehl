# Bauchgefühl

[![Bauchgefühl – QR-Code zum Herunterladen](docs/teilen.png)](https://github.com/AndreIBUS/bauchgefuehl/releases/latest)

**Download:** [neueste Version (APK)](https://github.com/AndreIBUS/bauchgefuehl/releases/latest) · Bild zum Teilen: [docs/teilen.png](docs/teilen.png) · Video (56 s, Hochformat): [docs/Bauchgefuehl-Promo.mp4](docs/Bauchgefuehl-Promo.mp4)

Kostenloses Verdauungstagebuch für Android, gedacht für Menschen mit Reizdarm und ähnlichen Beschwerden.

## Funktionen
- **Mahlzeiten**: Suche in rund 100 Grundlebensmitteln, Barcode-Scan und Online-Suche über Open Food Facts. Auslöser wie FODMAP, Laktose oder Weizen werden aus der Zutatenliste erkannt. Kalorien und Fett werden mitgerechnet.
- **Foto vom Essen, offline**: Ein Bildklassifikator (Google AIY Food, rund 2000 Gerichte) erkennt das Gericht direkt auf dem Handy, kostenlos und ohne Internet, und schlägt deutsche Lebensmittel mit Richtwerten vor. Das Modell (21 MB) wird einmalig geladen (siehe `models/`).
- **Mehrere Zutaten auf einmal** („4 Kartoffeln, Butter, 250 g Quark“) und gespeicherte Gerichte für einzelne Mahlzeiten anpassen.
- **Eigene Gerichte** auch ohne Mahlzeit anlegen, bearbeiten und löschen: Einstellungen → Meine Gerichte & Lebensmittel.
- **Schlaue Suche** mit Tippfehler-Korrektur und mehreren Wörtern (auch in den Zutaten), bevorzugte Läden (Lidl, REWE, Aldi …).
- **FODMAP-Ampel mit Mengen-Schwellen** für Lebensmittel und ganze Mahlzeiten (kleine Mengen werden zusammengerechnet), Auswertung „FODMAP nach Menge“.
- **FODMAP wieder einführen:** geführter 6-Tage-Test je Gruppe (steigende Testportion, Bauch bewerten, Pause), Ergebnisse in Auswertung und Arztbericht. Ampel abschaltbar.
- **Medikamente zur Mahlzeit:** Pankreatin nach Fett, Laktase nach Laktose, Xylose-Isomerase nach Fruktose, Alpha-Galactosidase nach Hülsenfrüchten (Mengenvorschlag und Zähler), Insulin und andere nur protokolliert. Mehrere Mittel möglich, optional.
- **Erinnerung an Medikamente** zu festen Einnahmezeiten (aus dem Medikationsplan), Bestätigung mit einem Tipp; **Schnell wie sonst:** übliche Mahlzeiten, „wie letzten Donnerstag“, „wie gestern“.
- **Erinnerung ans Trinken und Essen**, Stoppuhr „Ruhe im Bauch“ in der Statusleiste.
- **KI-Anbieter wählbar**: Claude, OpenAI, Google Gemini, Mistral, OpenRouter oder eigene OpenAI-kompatible Adresse.
- **Medikationsplan scannen**: liest den Data-Matrix-Code des bundeseinheitlichen Medikationsplans und bietet die Mittel beim Eintragen an.
- **Enzymersatz** (z. B. Pangrol, Kreon) als eines der Medikamente zur Mahlzeit: Kapselzahl nach Fett × ärztlichem Faktor ÷ Einheiten pro Kapsel, Abgleich mit der tatsächlichen Einnahme.
- **Stuhlgang** nach Bristol-Skala mit Dringlichkeit, Schmerz, Blähungen, Blut und Fettstuhl.
- **Befinden**: Stress, Stimmung und Schlaf. Medikament und Befinden lassen sich auch direkt in der Mahlzeit-Eingabe erfassen.
- **Medikamente** mit Hinweisen zu bekannten Wirkungen auf die Verdauung.
- **Health Connect** (nur lesend): Schritte, Schlaf, Ruhepuls, HRV und Gewicht.
- **Erinnerungen** als Pop-up bis zu 4-mal täglich, mit Schnellantwort direkt in der Benachrichtigung.
- **Auswertung**: Auslöser mit 6–48 h Zeitversatz, Lebensstil, Medikamente, Enzym-Abgleich, Bristol-Verteilung, 14-Tage-Verlauf.
- **Ärztliche Einordnung**: Warnzeichen nach der S3-Leitlinie Reizdarmsyndrom, abhängig von Alter, Geschlecht und Vorerkrankungen.
- **Obst und Gemüse pur**: über 50 weitere Sorten mit Stückmengen und anderen Namen; Bananen nach Reifegrad.
- **Wechselnder Stuhl** (z. B. Bristol 3 → 6) erfassen und auswerten.
- **Favoriten ♥** in der Lebensmittelsuche, sortiert nach Mahlzeit; Suche zeigt Favoriten, dann Produkte bevorzugter Märkte, dann den Rest. Einstellungen einklappbar.
- **Arztbericht als PDF:** mehrseitig (A4) mit Kernaussagen, Profil, Medikation, Warnzeichen, Grafiken (Bristol, Verlauf, Auslöser, FODMAP), Medikamenten zur Mahlzeit, Ernährung, Lebensstil und Tagesprotokoll; teilen, ansehen oder drucken. Optional mit eigenen Fragen fürs Arztgespräch (Vorschläge passend zum Tagebuch).
- **Export**: CSV, JSON-Backup (auch nach Google Drive), Kurzfassung als Text. Backups der Web-Version lassen sich einlesen.
- **KI-Funktionen (optional, mit eigenem Claude-API-Schlüssel)**: Mahlzeit per Foto erkennen, Verpackung und Zutatenliste abfotografieren, Mahlzeit in Worten beschreiben, schriftliche Einschätzung der Auswertung. Jede Anfrage kostet wenige Cent auf dem eigenen Anthropic-Konto. Ohne Schlüssel bleibt alles andere kostenlos.
- **Updates aus der App**: Die App prüft bei jedem Öffnen die GitHub-Releases dieses Repositorys und installiert neue Versionen auf Knopfdruck. Die Daten bleiben erhalten.
- Helles oder dunkles Design, oder automatisch wie das Gerät.

Alle Daten bleiben auf dem Gerät (KI-Anfragen nur, wenn man sie auslöst). Die App ersetzt keine ärztliche Beratung.

## Installieren
Unter **Releases** die neueste `Bauchgefuehl-x.y.z.apk` aufs Handy laden, öffnen und „Installation aus unbekannten Quellen“ erlauben. Danach kommen Updates direkt in der App (Einstellungen → App-Version).

**Anleitung:** Jedes Release enthält die passende `Bauchgefuehl-Anleitung-x.y.z.pdf` zum Ausdrucken. Die aktuelle liegt auch unter [docs/Bauchgefuehl-Anleitung.pdf](docs/Bauchgefuehl-Anleitung.pdf); in der App: Einstellungen → Hilfe.

## Neue Version veröffentlichen
1. In `app/build.gradle.kts` die Versionsnummer erhöhen (`?: "0.3.0"`).
2. Committen und auf `main` pushen.
3. GitHub Actions testet, baut und signiert die APK und veröffentlicht sie zusammen mit der Anleitung (PDF, aus `app/src/main/assets/hilfe/index.html` erzeugt) als Release `v0.3.0`. Pushes ohne neue Versionsnummer bauen kein Release.

Einmalig einrichten (Repository → Settings → Secrets and variables → Actions):
- `KEYSTORE_BASE64`: der Signaturschlüssel, base64-kodiert (`base64 -w0 keystore/bauchgefuehl.jks`)
- `KEYSTORE_PASSWORD`: sein Passwort

Der Schlüssel muss immer derselbe bleiben, sonst lässt Android das Update nicht über die installierte App.

## Bauen
Voraussetzungen: JDK 17 und Android SDK (API 36).

    ./gradlew assembleRelease        # APK: app/build/outputs/apk/release/
    ./gradlew testDebugUnitTest      # Logik-Tests und Screenshots (app/build/screens)

Lokal wird mit `keystore/bauchgefuehl.jks` signiert (nicht im Repository). Mit `-PupdateRepo=owner/repo` bekommt ein lokaler Build eine Update-Quelle.

## Technik
Kotlin, Jetpack Compose, Room, Health Connect, ML Kit Code Scanner (Google Play-Dienste), Open Food Facts API, Anthropic Java SDK (Claude).
Lebensmitteldaten: © Open Food Facts contributors, ODbL.

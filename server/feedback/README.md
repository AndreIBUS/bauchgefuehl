# Feedback-Server für die App Bauchgefühl

PHP 8 + MySQL, z. B. bei all-inkl. Läuft unter `https://bauchgefuehl.speedy-pics.de/`.

## Einrichten (einmalig)
1. **KAS → Subdomains:** `bauchgefuehl.speedy-pics.de` anlegen, Zielverzeichnis z. B. `/bauchgefuehl/`.
2. **KAS → SSL-Schutz:** für die Subdomain Let's Encrypt aktivieren.
3. **KAS → Datenbanken:** neue MySQL-Datenbank anlegen (Name, Benutzer, Passwort notieren).
4. Alle Dateien aus diesem Ordner per FTP ins Zielverzeichnis hochladen (inkl. `.htaccess` und Ordner `admin`).
5. Auf dem Server `config.sample.php` kopieren zu `config.php` und Datenbank-Daten eintragen.
6. Im Browser `https://bauchgefuehl.speedy-pics.de/admin/hash.php` öffnen, Admin-Passwort eingeben,
   Ergebnis in `config.php` bei `admin_hash` eintragen. **Danach `admin/hash.php` löschen.**
7. Optional `notify_to` (deine Adresse) und `notify_from` (Postfach der Domain) eintragen → Mail bei neuer Nachricht.
8. Test: `https://bauchgefuehl.speedy-pics.de/api.php?a=ping` zeigt `{"ok":true}`.
   Admin-Seite: `https://bauchgefuehl.speedy-pics.de/admin/`

Die Tabellen legt der Server beim ersten Aufruf selbst an.

## Als App aufs Handy
`https://bauchgefuehl.speedy-pics.de/admin/` in Chrome öffnen, anmelden („Auf diesem Gerät angemeldet bleiben“ an lassen),
dann **⋮ → Zum Startbildschirm hinzufügen** (oder „App installieren“). Sie öffnet sich danach im Vollbild mit eigenem Symbol.
Die Liste aktualisiert sich alle 2 Minuten; neue Unterhaltungen stehen oben, die Zahl „neu“ steht im Kopf.
Abmelden beendet auch „angemeldet bleiben“; ein neues Admin-Passwort meldet alle Geräte ab.

## Schutz vor Spam und Bots
- Nur die App wird angenommen (eigene Kennung im Aufruf), Texte höchstens 4000 Zeichen.
- Grenzen: 15 Nachrichten pro Stunde je Unterhaltung, 30 pro Stunde je Internetanschluss, höchstens 5 neue Unterhaltungen pro Tag je Anschluss.
- Die IP wird dafür nur als Hash (mit `salt`) gespeichert und nach 2 Tagen gelöscht.
- Admin-Seite: „Als Spam sperren“ – weitere Nachrichten dieser Unterhaltung werden still verworfen.
- Admin-Login: 2 Sekunden Wartezeit nach falschem Passwort.

## Was gespeichert wird
Je App-Installation ein zufälliger Schlüssel, die geschriebenen Nachrichten mit Art (Fehler/Wunsch/Frage/Lob),
App-Version und – nur wenn angehakt – das Handymodell. Keine Namen, keine Konten, keine Tagebuchdaten.

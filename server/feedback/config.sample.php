<?php
// Kopiere diese Datei als config.php und trage deine Werte ein. config.php NIE auf GitHub hochladen.
return [
    // MySQL-Datenbank (all-inkl KAS → Datenbanken)
    'db_host' => 'localhost',
    'db_name' => 'DATENBANKNAME',
    'db_user' => 'BENUTZER',
    'db_pass' => 'PASSWORT',

    // Admin-Seite: Hash deines Passworts. Erzeugen: admin/hash.php im Browser öffnen,
    // Passwort eingeben, Ergebnis hier einfügen, danach hash.php löschen.
    'admin_hash' => '',

    // Benachrichtigung bei neuer Nachricht (leer lassen = keine Mail)
    'notify_to'   => '',                       // z. B. deine eigene Adresse
    'notify_from' => 'feedback@speedy-pics.de', // Absender, am besten ein Postfach dieser Domain

    // Grenzen gegen Spam
    'max_per_hour' => 15,
    'max_len'      => 4000,
];

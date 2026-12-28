<?php
// Gemeinsame Funktionen: Konfiguration, Datenbank, Tabellen anlegen.
declare(strict_types=1);

function cfg(): array {
    static $c = null;
    if ($c === null) {
        $f = __DIR__ . '/config.php';
        if (!is_file($f)) { http_response_code(500); exit('config.php fehlt'); }
        $c = require $f;
    }
    return $c;
}

function db(): PDO {
    static $pdo = null;
    if ($pdo) return $pdo;
    $c = cfg();
    $pdo = new PDO("mysql:host={$c['db_host']};dbname={$c['db_name']};charset=utf8mb4", $c['db_user'], $c['db_pass'],
        [PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION, PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC]);
    $pdo->exec("CREATE TABLE IF NOT EXISTS threads (
        id INT AUTO_INCREMENT PRIMARY KEY,
        tkey CHAR(64) NOT NULL UNIQUE,
        created INT NOT NULL,
        updated INT NOT NULL,
        unread TINYINT NOT NULL DEFAULT 0,
        closed TINYINT NOT NULL DEFAULT 0,
        version VARCHAR(20) NOT NULL DEFAULT '',
        device VARCHAR(80) NOT NULL DEFAULT ''
    ) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
    $pdo->exec("CREATE TABLE IF NOT EXISTS messages (
        id INT AUTO_INCREMENT PRIMARY KEY,
        thread_id INT NOT NULL,
        ts INT NOT NULL,
        sender ENUM('user','admin') NOT NULL,
        kind VARCHAR(10) NOT NULL DEFAULT '',
        body TEXT NOT NULL,
        INDEX (thread_id)
    ) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
    $pdo->exec("CREATE TABLE IF NOT EXISTS hits (
        ip CHAR(64) NOT NULL,
        ts INT NOT NULL,
        newthread TINYINT NOT NULL DEFAULT 0,
        INDEX (ip, ts)
    )");
    try { $pdo->exec("ALTER TABLE threads ADD COLUMN blocked TINYINT NOT NULL DEFAULT 0"); } catch (Throwable $e) {}
    return $pdo;
}

/** IP nur als Hash speichern (mit Salz aus der Konfiguration), nach 2 Tagen gelöscht. */
function ip_hash(): string { return hash('sha256', (cfg()['salt'] ?? 'bauch') . ($_SERVER['REMOTE_ADDR'] ?? '')); }

const KINDS = ['fehler' => 'Fehler', 'wunsch' => 'Wunsch', 'frage' => 'Frage', 'lob' => 'Lob'];

function h(string $s): string { return htmlspecialchars($s, ENT_QUOTES, 'UTF-8'); }

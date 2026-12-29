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
    $pdo->exec("CREATE TABLE IF NOT EXISTS attachments (
        id INT AUTO_INCREMENT PRIMARY KEY,
        message_id INT NOT NULL,
        thread_id INT NOT NULL,
        file VARCHAR(64) NOT NULL,
        mime VARCHAR(20) NOT NULL,
        INDEX (message_id), INDEX (thread_id)
    )");
    return $pdo;
}

/** IP nur als Hash speichern (mit Salz aus der Konfiguration), nach 2 Tagen gelöscht. */
function ip_hash(): string { return hash('sha256', (cfg()['salt'] ?? 'bauch') . ($_SERVER['REMOTE_ADDR'] ?? '')); }

// ---- Bilder an Nachrichten ----
const MAX_IMAGES = 3;

/** Ordner für Bilder; von außen gesperrt (.htaccess), ausgeliefert nur über api.php bzw. die Admin-Seite. */
function img_dir(): string {
    $d = __DIR__ . '/files';
    if (!is_dir($d)) @mkdir($d, 0750);
    if (!is_file("$d/.htaccess")) @file_put_contents("$d/.htaccess", "Require all denied\n");
    return $d;
}

/** Prüft, ob es wirklich ein Bild ist, verkleinert große Bilder (max. 1600 px) und speichert es. */
function img_save(PDO $pdo, int $mid, int $tid, string $bytes): bool {
    if ($bytes === '' || strlen($bytes) > 12 * 1024 * 1024) return false;
    $info = @getimagesizefromstring($bytes);
    $types = [IMAGETYPE_JPEG => ['image/jpeg', 'jpg'], IMAGETYPE_PNG => ['image/png', 'png'], IMAGETYPE_WEBP => ['image/webp', 'webp']];
    if (!$info || !isset($types[$info[2]])) return false;
    [$mime, $ext] = $types[$info[2]];
    if (function_exists('imagecreatefromstring') && (max($info[0], $info[1]) > 1600 || strlen($bytes) > 900 * 1024)) {
        $im = @imagecreatefromstring($bytes);
        if ($im) {
            $f = min(1, 1600 / max($info[0], $info[1]));
            $w = max(1, (int)round($info[0] * $f)); $hh = max(1, (int)round($info[1] * $f));
            $out = imagecreatetruecolor($w, $hh);
            imagefill($out, 0, 0, imagecolorallocate($out, 255, 255, 255));
            imagecopyresampled($out, $im, 0, 0, 0, 0, $w, $hh, $info[0], $info[1]);
            ob_start(); imagejpeg($out, null, 82); $bytes = (string)ob_get_clean();
            $mime = 'image/jpeg'; $ext = 'jpg';
        }
    }
    $name = bin2hex(random_bytes(16)) . '.' . $ext;
    if (@file_put_contents(img_dir() . '/' . $name, $bytes) === false) return false;
    $pdo->prepare('INSERT INTO attachments (message_id, thread_id, file, mime) VALUES (?,?,?,?)')->execute([$mid, $tid, $name, $mime]);
    return true;
}

/** Bild-IDs je Nachricht einer Unterhaltung: [message_id => [id, …]]. */
function img_map(PDO $pdo, int $tid): array {
    $q = $pdo->prepare('SELECT id, message_id FROM attachments WHERE thread_id = ? ORDER BY id'); $q->execute([$tid]);
    $m = []; foreach ($q as $r) $m[(int)$r['message_id']][] = (int)$r['id'];
    return $m;
}

/** Bild ausliefern; $tid begrenzt auf eine Unterhaltung (App), null = Admin. */
function img_send(PDO $pdo, int $id, ?int $tid): void {
    $q = $pdo->prepare('SELECT * FROM attachments WHERE id = ?'); $q->execute([$id]); $a = $q->fetch();
    if (!$a || ($tid !== null && (int)$a['thread_id'] !== $tid) || !is_file($f = img_dir() . '/' . $a['file'])) { http_response_code(404); exit; }
    header('Content-Type: ' . $a['mime']); header('Content-Length: ' . filesize($f));
    header('Cache-Control: private, max-age=31536000'); header('X-Content-Type-Options: nosniff');
    readfile($f); exit;
}

function img_delete_thread(PDO $pdo, int $tid): void {
    $q = $pdo->prepare('SELECT file FROM attachments WHERE thread_id = ?'); $q->execute([$tid]);
    foreach ($q as $r) @unlink(img_dir() . '/' . basename($r['file']));
    $pdo->prepare('DELETE FROM attachments WHERE thread_id = ?')->execute([$tid]);
}

const KINDS = ['fehler' => 'Fehler', 'wunsch' => 'Wunsch', 'frage' => 'Frage', 'lob' => 'Lob'];

function h(string $s): string { return htmlspecialchars($s, ENT_QUOTES, 'UTF-8'); }

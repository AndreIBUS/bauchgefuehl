<?php
// Schnittstelle für die App. Jede App-Installation hat einen zufälligen Schlüssel (64 Hex-Zeichen),
// der als Kennung und Zugang zur eigenen Unterhaltung dient. Keine Namen, keine Konten.
declare(strict_types=1);
require __DIR__ . '/lib.php';
header('Content-Type: application/json; charset=utf-8');
header('Cache-Control: no-store');

function out($d, int $code = 200): void { http_response_code($code); echo json_encode($d, JSON_UNESCAPED_UNICODE); exit; }

$a = $_GET['a'] ?? '';
// Erreichbar heißt: Konfiguration da und Datenbank verbunden – erst dann zeigt die App den Bereich.
if ($a === 'ping') {
    if (!is_file(__DIR__ . '/config.php')) out(['ok' => false], 503);
    try { db(); out(['ok' => true]); } catch (Throwable $e) { out(['ok' => false], 503); }
}

$key = $_SERVER['HTTP_X_KEY'] ?? '';
if (!preg_match('/^[0-9a-f]{64}$/', $key)) out(['error' => 'key'], 400);
$c = cfg(); $pdo = db();

$st = $pdo->prepare('SELECT * FROM threads WHERE tkey = ?'); $st->execute([$key]);
$t = $st->fetch();

if ($a === 'thread') {
    if (!$t) out(['messages' => []]);
    $m = $pdo->prepare('SELECT id, ts, sender, kind, body FROM messages WHERE thread_id = ? ORDER BY ts, id'); $m->execute([$t['id']]);
    $imgs = img_map($pdo, (int)$t['id']);
    out(['messages' => array_map(fn($r) => ['ts' => (int)$r['ts'], 'sender' => $r['sender'], 'kind' => $r['kind'], 'body' => $r['body'],
        'images' => $imgs[(int)$r['id']] ?? []], $m->fetchAll())]);
}

// Bild einer Nachricht – nur aus der eigenen Unterhaltung
if ($a === 'img') {
    if (!$t) out(['error' => 'img'], 404);
    header_remove('Content-Type');
    img_send($pdo, (int)($_GET['id'] ?? 0), (int)$t['id']);
}

if ($a === 'send' && $_SERVER['REQUEST_METHOD'] === 'POST') {
    // Spam-Schutz: App-Kennung, Grenzen je Gerät-Hash (IP) und gesperrte Unterhaltungen
    if (($_SERVER['HTTP_USER_AGENT'] ?? '') !== 'Bauchgefuehl-Android') out(['error' => 'client'], 403);
    if ($t && (int)$t['blocked']) out(['ok' => true]); // still verwerfen
    $ip = ip_hash(); $now0 = time();
    $pdo->prepare('DELETE FROM hits WHERE ts < ?')->execute([$now0 - 2 * 86400]);
    $q = $pdo->prepare('SELECT COUNT(*) AS n, COALESCE(SUM(newthread),0) AS nt FROM hits WHERE ip = ? AND ts > ?');
    $q->execute([$ip, $now0 - 3600]); $hour = $q->fetch();
    $q->execute([$ip, $now0 - 86400]); $day = $q->fetch();
    if ((int)$hour['n'] >= (int)($c['max_ip_hour'] ?? 30) || (!$t && (int)$day['nt'] >= (int)($c['max_new_day'] ?? 5))) out(['error' => 'limit'], 429);
    $pdo->prepare('INSERT INTO hits (ip, ts, newthread) VALUES (?,?,?)')->execute([$ip, $now0, $t ? 0 : 1]);
    $in = json_decode(file_get_contents('php://input') ?: '', true) ?: [];
    $body = trim((string)($in['text'] ?? ''));
    $kind = (string)($in['kind'] ?? '');
    $images = array_slice(array_filter((array)($in['images'] ?? []), 'is_string'), 0, MAX_IMAGES);
    if (($body === '' && !$images) || mb_strlen($body) > (int)$c['max_len']) out(['error' => 'text'], 400);
    if (!isset(KINDS[$kind])) $kind = '';
    $now = time();
    if (!$t) {
        $pdo->prepare('INSERT INTO threads (tkey, created, updated, version, device) VALUES (?,?,?,?,?)')
            ->execute([$key, $now, $now, mb_substr((string)($in['version'] ?? ''), 0, 20), mb_substr((string)($in['device'] ?? ''), 0, 80)]);
        $tid = (int)$pdo->lastInsertId();
    } else {
        $tid = (int)$t['id'];
        $n = $pdo->prepare("SELECT COUNT(*) FROM messages WHERE thread_id = ? AND sender = 'user' AND ts > ?");
        $n->execute([$tid, $now - 3600]);
        if ((int)$n->fetchColumn() >= (int)$c['max_per_hour']) out(['error' => 'limit'], 429);
        $pdo->prepare('UPDATE threads SET updated = ?, closed = 0, version = ? WHERE id = ?')
            ->execute([$now, mb_substr((string)($in['version'] ?? $t['version']), 0, 20), $tid]);
    }
    $pdo->prepare("INSERT INTO messages (thread_id, ts, sender, kind, body) VALUES (?,?, 'user', ?, ?)")->execute([$tid, $now, $kind, $body]);
    $mid = (int)$pdo->lastInsertId(); $nimg = 0;
    foreach ($images as $b64) if (img_save($pdo, $mid, $tid, (string)base64_decode($b64, true))) $nimg++;
    $pdo->prepare('UPDATE threads SET unread = 1 WHERE id = ?')->execute([$tid]);
    if (!empty($c['notify_to'])) {
        $subj = '=?UTF-8?B?' . base64_encode('Bauchgefühl-Feedback' . ($kind ? ' (' . KINDS[$kind] . ')' : '')) . '?=';
        $url = 'https://' . $_SERVER['HTTP_HOST'] . dirname($_SERVER['SCRIPT_NAME']) . '/admin/?t=' . $tid;
        @mail($c['notify_to'], $subj, mb_substr($body, 0, 1000) . ($nimg ? "\n\n[$nimg Bild(er) angehängt]" : '') . "\n\nAntworten: $url",
            "From: {$c['notify_from']}\r\nContent-Type: text/plain; charset=UTF-8");
    }
    out(['ok' => true]);
}

out(['error' => 'unknown'], 404);

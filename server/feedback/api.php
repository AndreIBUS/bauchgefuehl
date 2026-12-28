<?php
// Schnittstelle für die App. Jede App-Installation hat einen zufälligen Schlüssel (64 Hex-Zeichen),
// der als Kennung und Zugang zur eigenen Unterhaltung dient. Keine Namen, keine Konten.
declare(strict_types=1);
require __DIR__ . '/lib.php';
header('Content-Type: application/json; charset=utf-8');
header('Cache-Control: no-store');

function out($d, int $code = 200): void { http_response_code($code); echo json_encode($d, JSON_UNESCAPED_UNICODE); exit; }

$a = $_GET['a'] ?? '';
if ($a === 'ping') out(['ok' => true]);

$key = $_SERVER['HTTP_X_KEY'] ?? '';
if (!preg_match('/^[0-9a-f]{64}$/', $key)) out(['error' => 'key'], 400);
$c = cfg(); $pdo = db();

$st = $pdo->prepare('SELECT * FROM threads WHERE tkey = ?'); $st->execute([$key]);
$t = $st->fetch();

if ($a === 'thread') {
    if (!$t) out(['messages' => []]);
    $m = $pdo->prepare('SELECT ts, sender, kind, body FROM messages WHERE thread_id = ? ORDER BY ts, id'); $m->execute([$t['id']]);
    out(['messages' => $m->fetchAll()]);
}

if ($a === 'send' && $_SERVER['REQUEST_METHOD'] === 'POST') {
    $in = json_decode(file_get_contents('php://input') ?: '', true) ?: [];
    $body = trim((string)($in['text'] ?? ''));
    $kind = (string)($in['kind'] ?? '');
    if ($body === '' || mb_strlen($body) > (int)$c['max_len']) out(['error' => 'text'], 400);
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
    $pdo->prepare('UPDATE threads SET unread = 1 WHERE id = ?')->execute([$tid]);
    if (!empty($c['notify_to'])) {
        $subj = '=?UTF-8?B?' . base64_encode('Bauchgefühl-Feedback' . ($kind ? ' (' . KINDS[$kind] . ')' : '')) . '?=';
        $url = 'https://' . $_SERVER['HTTP_HOST'] . dirname($_SERVER['SCRIPT_NAME']) . '/admin/?t=' . $tid;
        @mail($c['notify_to'], $subj, mb_substr($body, 0, 1000) . "\n\nAntworten: $url",
            "From: {$c['notify_from']}\r\nContent-Type: text/plain; charset=UTF-8");
    }
    out(['ok' => true]);
}

out(['error' => 'unknown'], 404);

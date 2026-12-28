<?php
// Admin-Seite: alle Unterhaltungen lesen und beantworten.
declare(strict_types=1);
require dirname(__DIR__) . '/lib.php';
session_set_cookie_params(['lifetime' => 0, 'path' => dirname($_SERVER['SCRIPT_NAME']), 'secure' => true, 'httponly' => true, 'samesite' => 'Strict']);
session_start();
header('X-Frame-Options: DENY');
$c = cfg();

if (isset($_GET['logout'])) { session_destroy(); header('Location: ./'); exit; }
if (empty($_SESSION['ok'])) {
    $err = '';
    if (isset($_POST['pw'])) {
        if ($c['admin_hash'] !== '' && password_verify((string)$_POST['pw'], $c['admin_hash'])) {
            session_regenerate_id(true); $_SESSION['ok'] = 1; $_SESSION['csrf'] = bin2hex(random_bytes(16));
            header('Location: ./' . (isset($_GET['t']) ? '?t=' . (int)$_GET['t'] : '')); exit;
        }
        sleep(2); $err = 'Falsches Passwort';
    }
    page('Anmelden', '<form method="post" class="card"><h2>Bauchgefühl · Feedback</h2>'
        . ($c['admin_hash'] === '' ? '<p class="err">In config.php ist noch kein admin_hash eingetragen (siehe hash.php).</p>' : '')
        . ($err ? '<p class="err">' . h($err) . '</p>' : '')
        . '<input type="password" name="pw" placeholder="Passwort" autofocus><button>Anmelden</button></form>');
    exit;
}

$pdo = db();
function csrf_ok(): bool { return hash_equals($_SESSION['csrf'] ?? '', (string)($_POST['csrf'] ?? '')); }
$csrf = '<input type="hidden" name="csrf" value="' . h($_SESSION['csrf']) . '">';

$tid = (int)($_GET['t'] ?? 0);
if ($_SERVER['REQUEST_METHOD'] === 'POST' && csrf_ok() && $tid) {
    if (isset($_POST['reply']) && trim($_POST['reply']) !== '') {
        $pdo->prepare("INSERT INTO messages (thread_id, ts, sender, body) VALUES (?,?, 'admin', ?)")->execute([$tid, time(), trim($_POST['reply'])]);
        $pdo->prepare('UPDATE threads SET updated = ?, unread = 0 WHERE id = ?')->execute([time(), $tid]);
    }
    if (isset($_POST['block'])) $pdo->prepare('UPDATE threads SET blocked = 1 - blocked, unread = 0 WHERE id = ?')->execute([$tid]);
    if (isset($_POST['close'])) $pdo->prepare('UPDATE threads SET closed = 1 - closed, unread = 0 WHERE id = ?')->execute([$tid]);
    if (isset($_POST['delete'])) {
        $pdo->prepare('DELETE FROM messages WHERE thread_id = ?')->execute([$tid]);
        $pdo->prepare('DELETE FROM threads WHERE id = ?')->execute([$tid]);
        header('Location: ./'); exit;
    }
    header('Location: ./?t=' . $tid); exit;
}

function when(int $ts): string { return date('d.m.Y H:i', $ts); }

if ($tid) {
    $t = $pdo->prepare('SELECT * FROM threads WHERE id = ?'); $t->execute([$tid]); $t = $t->fetch();
    if (!$t) { header('Location: ./'); exit; }
    $pdo->prepare('UPDATE threads SET unread = 0 WHERE id = ?')->execute([$tid]);
    $m = $pdo->prepare('SELECT * FROM messages WHERE thread_id = ? ORDER BY ts, id'); $m->execute([$tid]);
    $html = '<p><a href="./">← Alle Unterhaltungen</a></p><div class="meta">#' . $tid . ' · App ' . h($t['version']) . ($t['device'] ? ' · ' . h($t['device']) : '') . ' · seit ' . when((int)$t['created']) . '</div>';
    foreach ($m as $r) {
        $html .= '<div class="msg ' . $r['sender'] . '">' . ($r['kind'] ? '<span class="kind">' . h(KINDS[$r['kind']] ?? $r['kind']) . '</span>' : '')
            . nl2br(h($r['body'])) . '<div class="ts">' . ($r['sender'] === 'admin' ? 'Du · ' : '') . when((int)$r['ts']) . '</div></div>';
    }
    $html .= '<form method="post" class="reply">' . $csrf . '<textarea name="reply" rows="4" placeholder="Antwort schreiben …"></textarea><button>Antworten</button></form>'
        . '<form method="post" class="row">' . $csrf . '<button name="close" class="ghost">' . ($t['closed'] ? 'Wieder öffnen' : 'Als erledigt markieren') . '</button>'
        . '<button name="block" class="ghost danger">' . ($t['blocked'] ? 'Sperre aufheben' : 'Als Spam sperren') . '</button>'
        . '<button name="delete" class="ghost danger" onclick="return confirm(\'Unterhaltung endgültig löschen?\')">Löschen</button></form>';
    page('Unterhaltung #' . $tid, $html);
    exit;
}

$rows = $pdo->query("SELECT t.*, (SELECT body FROM messages WHERE thread_id = t.id ORDER BY ts DESC, id DESC LIMIT 1) AS last,
    (SELECT kind FROM messages WHERE thread_id = t.id AND kind <> '' ORDER BY ts, id LIMIT 1) AS kind,
    (SELECT COUNT(*) FROM messages WHERE thread_id = t.id) AS n FROM threads t ORDER BY t.closed, t.updated DESC")->fetchAll();
$html = '<div class="top"><h2>Feedback</h2><a href="?logout">Abmelden</a></div>';
if (!$rows) $html .= '<p class="meta">Noch keine Nachrichten.</p>';
foreach ($rows as $r) {
    $html .= '<a class="item' . ($r['unread'] ? ' new' : '') . ($r['closed'] ? ' closed' : '') . '" href="?t=' . $r['id'] . '"><b>#' . $r['id']
        . ($r['kind'] ? ' · ' . h(KINDS[$r['kind']] ?? '') : '') . '</b> <span class="meta">' . when((int)$r['updated']) . ' · ' . $r['n'] . ' Nachr.' . ($r['closed'] ? ' · erledigt' : '') . '</span><br>'
        . h(mb_strimwidth((string)$r['last'], 0, 140, '…')) . '</a>';
}
page('Feedback', $html);

function page(string $title, string $body): void { ?><!doctype html><html lang="de"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="robots" content="noindex"><title><?= h($title) ?></title><style>
body{font-family:system-ui,sans-serif;background:#F4F5F9;color:#1F1D2B;margin:0;padding:16px;max-width:760px;margin:auto}
a{color:#7B3F78}.top{display:flex;justify-content:space-between;align-items:center}
.card{background:#fff;padding:20px;border-radius:16px;max-width:360px;margin:60px auto}
input,textarea{width:100%;box-sizing:border-box;padding:12px;border:1px solid #ccc;border-radius:10px;font:inherit;margin:8px 0}
button{background:#FF8A3D;color:#fff;border:0;border-radius:24px;padding:10px 20px;font:inherit;font-weight:700;cursor:pointer}
.ghost{background:#fff;color:#7B3F78;border:1px solid #7B3F78}.danger{color:#b00;border-color:#b00}.row{display:flex;gap:8px;margin-top:10px}
.item{display:block;background:#fff;padding:12px 14px;border-radius:12px;margin:8px 0;text-decoration:none;color:inherit;border-left:5px solid transparent}
.item.new{border-left-color:#FF8A3D}.item.closed{opacity:.55}.meta{color:#777;font-size:.9em}
.msg{background:#fff;padding:10px 14px;border-radius:14px;margin:10px 40px 10px 0;white-space:normal}.msg.admin{background:#FFE6D5;margin:10px 0 10px 40px}
.ts{color:#888;font-size:.8em;margin-top:4px}.kind{display:inline-block;background:#3A2A66;color:#fff;border-radius:10px;padding:1px 8px;font-size:.8em;margin-right:6px}
.err{color:#b00}</style><body><?= $body ?></body></html><?php }

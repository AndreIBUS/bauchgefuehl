<?php
// Admin-Seite: alle Unterhaltungen lesen und beantworten.
declare(strict_types=1);
require dirname(__DIR__) . '/lib.php';
session_set_cookie_params(['lifetime' => 0, 'path' => dirname($_SERVER['SCRIPT_NAME']), 'secure' => true, 'httponly' => true, 'samesite' => 'Strict']);
session_start();
header('X-Frame-Options: DENY');
$c = cfg();

// „Angemeldet bleiben“: signiertes Cookie für 30 Tage; wird ungültig, sobald admin_hash geändert wird
function remember_sig(int $exp, array $c): string { return hash_hmac('sha256', 'admin|' . $exp, $c['admin_hash'] . '|' . ($c['salt'] ?? '')); }
function remember_set(array $c): void {
    $exp = time() + 30 * 86400;
    setcookie('bgr', $exp . '.' . remember_sig($exp, $c), ['expires' => $exp, 'path' => dirname($_SERVER['SCRIPT_NAME']), 'secure' => true, 'httponly' => true, 'samesite' => 'Strict']);
}
if (isset($_GET['logout'])) {
    setcookie('bgr', '', ['expires' => 1, 'path' => dirname($_SERVER['SCRIPT_NAME']), 'secure' => true, 'httponly' => true, 'samesite' => 'Strict']);
    session_destroy(); header('Location: ./'); exit;
}
if (empty($_SESSION['ok']) && $c['admin_hash'] !== '' && isset($_COOKIE['bgr']) && preg_match('/^(\d+)\.([0-9a-f]{64})$/', (string)$_COOKIE['bgr'], $mm)
    && (int)$mm[1] > time() && hash_equals(remember_sig((int)$mm[1], $c), $mm[2])) {
    session_regenerate_id(true); $_SESSION['ok'] = 1; $_SESSION['csrf'] = bin2hex(random_bytes(16));
}
if (empty($_SESSION['ok'])) {
    $err = '';
    if (isset($_POST['pw'])) {
        if ($c['admin_hash'] !== '' && password_verify((string)$_POST['pw'], $c['admin_hash'])) {
            session_regenerate_id(true); $_SESSION['ok'] = 1; $_SESSION['csrf'] = bin2hex(random_bytes(16));
            if (!empty($_POST['remember'])) remember_set($c);
            header('Location: ./' . (isset($_GET['t']) ? '?t=' . (int)$_GET['t'] : '')); exit;
        }
        sleep(2); $err = 'Falsches Passwort';
    }
    page('Anmelden', '<form method="post" class="card"><h2>Bauchgefühl · Feedback</h2>'
        . ($c['admin_hash'] === '' ? '<p class="err">In config.php ist noch kein admin_hash eingetragen (siehe hash.php).</p>' : '')
        . ($err ? '<p class="err">' . h($err) . '</p>' : '')
        . '<input type="password" name="pw" placeholder="Passwort" autofocus autocomplete="current-password">'
        . '<label class="chk"><input type="checkbox" name="remember" value="1" checked> Auf diesem Gerät angemeldet bleiben (30 Tage)</label><button class="wide">Anmelden</button></form>');
    exit;
}

$pdo = db();
if (isset($_GET['img'])) img_send($pdo, (int)$_GET['img'], null);
function csrf_ok(): bool { return hash_equals($_SESSION['csrf'] ?? '', (string)($_POST['csrf'] ?? '')); }
$csrf = '<input type="hidden" name="csrf" value="' . h($_SESSION['csrf']) . '">';

$tid = (int)($_GET['t'] ?? 0);
if ($_SERVER['REQUEST_METHOD'] === 'POST' && csrf_ok() && $tid) {
    // Hochgeladene Bilder (höchstens MAX_IMAGES)
    $files = [];
    if (!empty($_FILES['imgs']['tmp_name']) && is_array($_FILES['imgs']['tmp_name']))
        foreach ($_FILES['imgs']['tmp_name'] as $i => $tmp) if ($tmp && is_uploaded_file($tmp) && ($_FILES['imgs']['error'][$i] ?? 1) === UPLOAD_ERR_OK) $files[] = $tmp;
    $files = array_slice($files, 0, MAX_IMAGES);
    if (isset($_POST['reply']) && (trim($_POST['reply']) !== '' || $files)) {
        $pdo->prepare("INSERT INTO messages (thread_id, ts, sender, body) VALUES (?,?, 'admin', ?)")->execute([$tid, time(), trim($_POST['reply'])]);
        $mid = (int)$pdo->lastInsertId();
        foreach ($files as $tmp) img_save($pdo, $mid, $tid, (string)file_get_contents($tmp));
        $pdo->prepare('UPDATE threads SET updated = ?, unread = 0 WHERE id = ?')->execute([time(), $tid]);
    }
    if (isset($_POST['block'])) $pdo->prepare('UPDATE threads SET blocked = 1 - blocked, unread = 0 WHERE id = ?')->execute([$tid]);
    if (isset($_POST['close'])) $pdo->prepare('UPDATE threads SET closed = 1 - closed, unread = 0 WHERE id = ?')->execute([$tid]);
    if (isset($_POST['delete'])) {
        img_delete_thread($pdo, $tid);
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
    $imgs = img_map($pdo, $tid);
    $html = '<div class="bar"><a href="./" class="back">‹ Alle</a><b>#' . $tid . '</b><span></span></div><div class="meta">#' . $tid . ' · App ' . h($t['version']) . ($t['device'] ? ' · ' . h($t['device']) : '') . ' · seit ' . when((int)$t['created']) . '</div>';
    foreach ($m as $r) {
        $html .= '<div class="msg ' . $r['sender'] . '">' . ($r['kind'] ? '<span class="kind">' . h(KINDS[$r['kind']] ?? $r['kind']) . '</span>' : '')
            . nl2br(h($r['body']))
            . (isset($imgs[(int)$r['id']]) ? '<div class="imgs">' . implode('', array_map(fn($i) => '<a href="?img=' . $i . '" target="_blank"><img src="?img=' . $i . '" loading="lazy" alt="Bild"></a>', $imgs[(int)$r['id']])) . '</div>' : '')
            . '<div class="ts">' . ($r['sender'] === 'admin' ? 'Du · ' : '') . when((int)$r['ts']) . '</div></div>';
    }
    $html .= '<form method="post" class="reply" enctype="multipart/form-data">' . $csrf . '<textarea name="reply" rows="4" placeholder="Antwort schreiben …"></textarea>'
        . '<label class="file">📎 Bilder anhängen (bis ' . MAX_IMAGES . ')<input type="file" name="imgs[]" accept="image/*" multiple onchange="this.parentNode.dataset.n=this.files.length?this.files.length+\' ausgewählt\':\'\'"></label>'
        . '<button class="wide">Antworten</button></form>'
        . '<form method="post" class="row wrap">' . $csrf . '<button name="close" class="ghost">' . ($t['closed'] ? 'Wieder öffnen' : 'Als erledigt markieren') . '</button>'
        . '<button name="block" class="ghost danger">' . ($t['blocked'] ? 'Sperre aufheben' : 'Als Spam sperren') . '</button>'
        . '<button name="delete" class="ghost danger" onclick="return confirm(\'Unterhaltung endgültig löschen?\')">Löschen</button></form>';
    page('Unterhaltung #' . $tid, $html);
    exit;
}

$f = $_GET['f'] ?? 'offen';
$where = ['offen' => 'WHERE t.closed = 0 AND t.blocked = 0', 'erledigt' => 'WHERE t.closed = 1 AND t.blocked = 0', 'spam' => 'WHERE t.blocked = 1', 'alle' => ''][$f] ?? 'WHERE t.closed = 0 AND t.blocked = 0';
$rows = $pdo->query("SELECT t.*, (SELECT body FROM messages WHERE thread_id = t.id ORDER BY ts DESC, id DESC LIMIT 1) AS last,
    (SELECT sender FROM messages WHERE thread_id = t.id ORDER BY ts DESC, id DESC LIMIT 1) AS lastfrom,
    (SELECT kind FROM messages WHERE thread_id = t.id AND kind <> '' ORDER BY ts, id LIMIT 1) AS kind,
    (SELECT COUNT(*) FROM messages WHERE thread_id = t.id) AS n FROM threads t $where ORDER BY t.unread DESC, t.updated DESC")->fetchAll();
$cnt = $pdo->query('SELECT SUM(unread > 0 AND blocked = 0) AS neu, SUM(closed = 0 AND blocked = 0) AS offen, SUM(closed = 1 AND blocked = 0) AS erledigt, SUM(blocked = 1) AS spam, COUNT(*) AS alle FROM threads')->fetch();
$neu = (int)$cnt['neu'];
$html = '<div class="bar"><b>Feedback' . ($neu ? ' <span class="badge">' . $neu . ' neu</span>' : '') . '</b><a href="?logout" class="small">Abmelden</a></div><nav class="tabs">';
foreach (['offen' => 'Offen', 'erledigt' => 'Erledigt', 'spam' => 'Spam', 'alle' => 'Alle'] as $k => $l)
    $html .= '<a href="?f=' . $k . '"' . ($f === $k ? ' class="on"' : '') . '>' . $l . ' <span>' . (int)$cnt[$k] . '</span></a>';
$html .= '</nav>';
if (!$rows) $html .= '<p class="meta empty">Hier ist nichts.</p>';
foreach ($rows as $r) {
    $html .= '<a class="item' . ($r['unread'] ? ' new' : '') . ($r['closed'] ? ' closed' : '') . '" href="?t=' . $r['id'] . '"><div class="ihead"><b>#' . $r['id']
        . ($r['kind'] ? ' · ' . h(KINDS[$r['kind']] ?? '') : '') . '</b><span class="meta">' . when((int)$r['updated']) . '</span></div>'
        . '<div class="last">' . ($r['lastfrom'] === 'admin' ? '<span class="meta">Du: </span>' : '') . (trim((string)$r['last']) === '' ? '📷 Bild' : h(mb_strimwidth((string)$r['last'], 0, 160, '…'))) . '</div>'
        . '<div class="meta">' . $r['n'] . ' Nachr.' . ($r['unread'] ? ' · <b class="hot">wartet auf Antwort</b>' : '') . ($r['closed'] ? ' · erledigt' : '') . '</div></a>';
}
page(($neu ? "($neu) " : '') . 'Feedback', $html, true);

function page(string $title, string $body, bool $refresh = false): void { ?><!doctype html><html lang="de"><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover"><meta name="robots" content="noindex">
<link rel="manifest" href="manifest.json"><link rel="icon" href="icon-192.png"><link rel="apple-touch-icon" href="icon-192.png">
<meta name="theme-color" content="#3A2A66"><meta name="mobile-web-app-capable" content="yes"><meta name="apple-mobile-web-app-title" content="Feedback">
<?php if ($refresh): ?><meta http-equiv="refresh" content="120"><?php endif ?>
<title><?= h($title) ?></title><style>
*{box-sizing:border-box}body{font-family:system-ui,sans-serif;background:#F4F5F9;color:#1F1D2B;margin:0 auto;padding:0 14px 30px;max-width:760px;font-size:17px;line-height:1.4}
a{color:#7B3F78}.bar{position:sticky;top:0;z-index:2;display:flex;justify-content:space-between;align-items:center;gap:10px;margin:0 -14px 10px;padding:14px;
 background:linear-gradient(90deg,#3A2A66,#7B3F78 60%,#C46858);color:#fff;font-size:1.15em}.bar a{color:#fff;text-decoration:none}.bar .small{font-size:.8em;opacity:.85}
.back{font-weight:700}.badge{background:#FF8A3D;color:#fff;border-radius:12px;padding:2px 9px;font-size:.75em;margin-left:6px;vertical-align:middle}
.tabs{display:flex;gap:6px;overflow-x:auto;margin-bottom:6px}.tabs a{flex:1;text-align:center;padding:9px 6px;border-radius:12px;background:#E7E5EE;color:#1F1D2B;text-decoration:none;font-weight:600;white-space:nowrap}
.tabs a.on{background:#3A2A66;color:#fff}.tabs span{opacity:.7;font-weight:400}
.card{background:#fff;padding:22px;border-radius:18px;max-width:380px;margin:60px auto}.chk{display:flex;gap:8px;align-items:center;margin:6px 0 14px;font-size:.92em}.chk input{width:auto;margin:0}
input,textarea{width:100%;padding:13px;border:1px solid #ccc;border-radius:12px;font:inherit;margin:8px 0}
button{background:#FF8A3D;color:#fff;border:0;border-radius:24px;padding:12px 20px;font:inherit;font-weight:700;cursor:pointer;min-height:46px}.wide{width:100%}
.ghost{background:#fff;color:#7B3F78;border:1px solid #7B3F78}.danger{color:#b00;border-color:#b00}.row{display:flex;gap:8px;margin-top:12px}.wrap{flex-wrap:wrap}.wrap button{flex:1 1 140px}
.item{display:block;background:#fff;padding:13px 15px;border-radius:14px;margin:8px 0;text-decoration:none;color:inherit;border-left:5px solid transparent}
.item.new{border-left-color:#FF8A3D;box-shadow:0 1px 6px rgba(255,138,61,.25)}.item.closed{opacity:.6}.ihead{display:flex;justify-content:space-between;gap:8px}.last{margin:3px 0}
.meta{color:#777;font-size:.88em}.hot{color:#E0661A}.empty{text-align:center;margin-top:40px}
.msg{background:#fff;padding:11px 15px;border-radius:16px;margin:10px 40px 10px 0}.msg.admin{background:#FFE6D5;margin:10px 0 10px 40px}
.ts{color:#888;font-size:.8em;margin-top:4px}.kind{display:inline-block;background:#3A2A66;color:#fff;border-radius:10px;padding:1px 8px;font-size:.8em;margin-right:6px}
.reply{position:sticky;bottom:0;background:#F4F5F9;padding-top:6px}
.imgs{display:flex;gap:6px;flex-wrap:wrap;margin-top:6px}.imgs img{width:110px;height:110px;object-fit:cover;border-radius:10px;display:block}
.file{display:block;color:#7B3F78;font-weight:600;margin:2px 0 10px;cursor:pointer}.file input{display:none}.file[data-n]:not([data-n=""])::after{content:" · " attr(data-n);color:#777;font-weight:400}.err{color:#b00}
</style><body><?= $body ?></body></html><?php }

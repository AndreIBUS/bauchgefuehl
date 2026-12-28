<?php
// Einmalig: Passwort-Hash für config.php erzeugen. Danach diese Datei LÖSCHEN.
$h = '';
if (!empty($_POST['p'])) $h = password_hash($_POST['p'], PASSWORD_DEFAULT);
?><!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width">
<body style="font-family:sans-serif;max-width:600px;margin:30px auto;padding:0 12px">
<h2>Passwort-Hash erzeugen</h2>
<form method="post"><input type="password" name="p" placeholder="Admin-Passwort" style="width:100%;padding:10px"><p><button>Erzeugen</button></p></form>
<?php if ($h): ?><p>In config.php bei <b>admin_hash</b> eintragen:</p><textarea style="width:100%" rows="3" readonly><?= htmlspecialchars($h) ?></textarea>
<p style="color:#b00"><b>Danach admin/hash.php vom Server löschen.</b></p><?php endif; ?>
</body>

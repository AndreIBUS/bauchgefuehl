package de.bauchgefuehl.app.ui

import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Textfarbe im Kopfbereich passend zur Variante. */
@Composable
fun headerInk(): Color = if (Look.header == "hell") MaterialTheme.colorScheme.onSurface else Color.White

@Composable
fun Header(title: String, sub: String? = null, kicker: String? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    val light = Look.header == "hell"
    val ink = headerInk()
    val bg = if (light) Modifier.background(MaterialTheme.colorScheme.background)
             else Modifier.clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)).background(HeaderGradient)
    Box(Modifier.fillMaxWidth().then(bg).statusBarsPadding().padding(start = Space.xl, end = Space.s, top = Space.m, bottom = if (light) Space.xs else Space.xl)) {
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(de.bauchgefuehl.app.R.drawable.ic_launcher_fg), null,
            Modifier.align(Alignment.TopEnd).size(if (light) 52.dp else 60.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 56.dp)) {
            Column(Modifier.weight(1f)) {
                if (kicker != null) FitText(kicker, androidx.compose.ui.text.TextStyle(fontFamily = Nunito, fontSize = 14.sp, fontWeight = FontWeight.SemiBold), color = ink.copy(alpha = .7f))
                FitText(title, androidx.compose.ui.text.TextStyle(fontFamily = Nunito, fontSize = if (kicker != null) 28.sp else 24.sp, fontWeight = FontWeight.ExtraBold), color = ink)
                if (sub != null) FitText(sub, androidx.compose.ui.text.TextStyle(fontFamily = Nunito, fontSize = if (kicker != null) 16.sp else 14.sp, fontWeight = FontWeight.SemiBold), color = ink.copy(alpha = .8f), modifier = Modifier.padding(top = 2.dp))
            }
            trailing()
        }
    }
}

/** In den Einstellungen sind Karten mit Überschrift eingeklappt; nur die Überschrift ist zu sehen. */
val LocalCollapsibleCards = androidx.compose.runtime.staticCompositionLocalOf { false }

@Composable
fun SectionCard(title: String? = null, modifier: Modifier = Modifier, collapsible: Boolean = LocalCollapsibleCards.current, startOpen: Boolean = false,
                content: @Composable ColumnScope.() -> Unit) {
    val fold = collapsible && title != null
    var open by androidx.compose.runtime.saveable.rememberSaveable(title) { mutableStateOf(startOpen) }
    Card(modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = if (fold) 5.dp else Space.s), shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)) {
        if (fold) {
            Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(start = 18.dp, end = 12.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                FitText(title!!, MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Icon(if (open) androidx.compose.material.icons.Icons.Default.KeyboardArrowUp else androidx.compose.material.icons.Icons.Default.KeyboardArrowDown,
                    if (open) "Zuklappen" else "Aufklappen")
            }
            if (open) Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp)) { content() }
        } else Column(Modifier.padding(Space.xl)) {
            if (title != null) FitText(title, MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = Space.m))
            content()
        }
    }
}

@Composable
fun Label(t: String) = FitText(t, MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = Space.l, bottom = Space.s))

/**
 * Kurzer Hinweis in einer Zeile; die ausführliche Erklärung öffnet sich beim Antippen.
 * So bleiben Karten übersichtlich, die Details gehen aber nicht verloren.
 */
@Composable
fun Explain(short: String, long: String, modifier: Modifier = Modifier) {
    var show by remember { mutableStateOf(false) }
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { show = true }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        FitText(short, androidx.compose.ui.text.TextStyle(fontFamily = Nunito, fontSize = 14.sp), color = LocalExtra.current.muted, modifier = Modifier.weight(1f))
        Text("ⓘ", color = Apricot, fontSize = 17.sp, modifier = Modifier.padding(start = Space.s))
    }
    if (show) AlertDialog(onDismissRequest = { show = false }, confirmButton = { TextButton(onClick = { show = false }) { Text("OK") } },
        title = { Text(short, style = MaterialTheme.typography.titleMedium) }, text = { Text(long) })
}

@Composable
fun Muted(t: String, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) =
    Text(t, color = LocalExtra.current.muted, fontSize = 14.sp, modifier = modifier, maxLines = maxLines, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ChipsMulti(options: Map<String, String>, selected: Set<String>, onToggle: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        options.forEach { (k, v) -> FilterChip(selected = k in selected, onClick = { onToggle(k) }, label = { Text(v) }, shape = RoundedCornerShape(12.dp), colors = chipColors()) }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ChipsSingle(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        options.forEach { o -> FilterChip(selected = o == selected, onClick = { onSelect(o) }, label = { Text(o) }, shape = RoundedCornerShape(12.dp), colors = chipColors()) }
    }
}

/** Gewählte Chips in Apricot-Ton statt Grau-Grün: klarer erkennbar. */
@Composable
fun chipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer, selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer)

@Composable
fun LabeledSlider(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit, left: String? = null, right: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
        FitText(label, MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Text("$value", fontWeight = FontWeight.Bold, fontSize = 18.sp)
    }
    Slider(value = value.toFloat(), onValueChange = { onChange(it.toInt()) }, valueRange = range.first.toFloat()..range.last.toFloat(), steps = range.last - range.first - 1)
    if (left != null) Row { Muted(left, Modifier.weight(1f)); Muted(right ?: "") }
}

@Composable
fun NumField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, decimal: Boolean = true) {
    OutlinedTextField(value, { v -> onChange(v.filter { it.isDigit() || (decimal && (it == ',' || it == '.')) }) }, label = { Text(label) },
        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number), modifier = modifier)
}
fun String.toDoubleDe(): Double? = replace(',', '.').toDoubleOrNull()

/** Zeitpunkt: wird beim Speichern gestempelt, außer er wurde geändert. */
class TimeState(initial: Long?) {
    var ts by mutableLongStateOf(initial ?: System.currentTimeMillis())
    var edited by mutableStateOf(initial != null)
    fun resolve() = if (edited) ts else System.currentTimeMillis()
}

@Composable
fun TimeButton(state: TimeState) {
    val ctx = LocalContext.current
    val dt = LocalDateTime.ofInstant(Instant.ofEpochMilli(state.ts), ZoneId.systemDefault())
    val today = LocalDate.now()
    val dayTxt = when (dt.toLocalDate()) { today -> "Heute"; today.minusDays(1) -> "Gestern"; else -> dt.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")) }
    fun set(n: LocalDateTime) { state.ts = n.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(); state.edited = true }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
        OutlinedButton(onClick = { DatePickerDialog(ctx, { _, y, m, d -> set(dt.withYear(y).withMonth(m + 1).withDayOfMonth(d)) }, dt.year, dt.monthValue - 1, dt.dayOfMonth).show() }) { Text(dayTxt) }
        OutlinedButton(onClick = { TimePickerDialog(ctx, { _, h, mi -> set(dt.withHour(h).withMinute(mi)) }, dt.hour, dt.minute, true).show() }) {
            Text(if (state.edited) dt.format(DateTimeFormatter.ofPattern("HH:mm")) else "Jetzt")
        }
    }
}

@Composable
fun EditorScaffold(title: String, onClose: () -> Unit, onDelete: (() -> Unit)?, onSave: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            val ink = headerInk()
            Row(Modifier.fillMaxWidth().then(if (Look.header == "hell") Modifier.background(MaterialTheme.colorScheme.background) else Modifier.background(HeaderGradient))
                .statusBarsPadding().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Schließen", tint = ink) }
                Text(title, color = ink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                if (onDelete != null) IconButton(onClick = { confirm = true }) { Icon(Icons.Default.Delete, "Löschen", tint = ink) }
            }
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 8.dp) {
                Row(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onClose, modifier = Modifier.weight(1f).height(54.dp)) { Text("Abbrechen") }
                    Button(onClick = onSave, modifier = Modifier.weight(1f).height(54.dp)) { Text("Speichern", fontWeight = FontWeight.ExtraBold) }
                }
            }
        },
        contentWindowInsets = WindowInsets(0),
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.xl, vertical = Space.l), content = content)
    }
    if (confirm && onDelete != null) AlertDialog(onDismissRequest = { confirm = false },
        confirmButton = { TextButton(onClick = { confirm = false; onDelete() }) { Text("Löschen") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Abbrechen") } },
        title = { Text("Eintrag löschen?") })
}

/** Balken mit optionaler Vergleichslinie. */
@Composable
fun BarRow(label: String, sub: String?, value: Double?, base: Double?, hot: Boolean, valueText: String, valueSub: String? = null) {
    val ex = LocalExtra.current
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        val info = Glossary.of(label)
        var show by remember { mutableStateOf(false) }
        Column(Modifier.width(140.dp).then(if (info != null) Modifier.clickable { show = true } else Modifier)) {
            FitText(if (info != null) "$label ⓘ" else label, androidx.compose.ui.text.TextStyle(fontFamily = Nunito, fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = if (info != null) Apricot else Color.Unspecified)
            if (sub != null) Muted(sub, maxLines = 2)
        }
        if (show && info != null) GlossaryDialog(info) { show = false }
        Box(Modifier.weight(1f).height(22.dp).clip(RoundedCornerShape(6.dp)).background(ex.soft)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(((value ?: 0.0).coerceIn(0.0, 1.0)).toFloat()).clip(RoundedCornerShape(6.dp)).then(if (hot) Modifier.background(WarmGradient) else Modifier.background(ex.good)))
            if (base != null) Canvas(Modifier.matchParentSize()) {
                val x = size.width * base.toFloat().coerceIn(0f, 1f)
                drawLine(Color.Black.copy(alpha = .75f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
            }
        }
        Column(Modifier.width(80.dp), horizontalAlignment = Alignment.End) {
            FitText(valueText, androidx.compose.ui.text.TextStyle(fontFamily = Nunito, fontSize = 15.sp, fontWeight = FontWeight.Bold))
            if (valueSub != null) FitText(valueSub, androidx.compose.ui.text.TextStyle(fontFamily = Nunito, fontSize = 13.sp), color = LocalExtra.current.muted) }
    }
}

/** Gezeichnete Bristol-Formen 1–7. */
@Composable
fun BristolIcon(type: Int, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height; val c = Brown; val c2 = BrownLight
        when (type) {
            1 -> listOf(.15f to .6f, .4f to .45f, .65f to .62f, .87f to .45f).forEach { drawCircle(c, h * .17f, Offset(w * it.first, h * it.second)) }
            2 -> { drawRoundRect(c, Offset(w * .08f, h * .35f), Size(w * .84f, h * .38f), CornerRadius(h * .2f)); listOf(.25f, .5f, .75f).forEach { drawCircle(c, h * .2f, Offset(w * it, h * .45f)) } }
            3 -> { drawRoundRect(c, Offset(w * .08f, h * .33f), Size(w * .84f, h * .38f), CornerRadius(h * .19f)); listOf(.25f, .42f, .6f, .77f).forEach { drawLine(c2, Offset(w * it, h * .33f), Offset(w * it, h * .48f), 2.dp.toPx()) } }
            4 -> { val p = Path().apply { moveTo(w * .1f, h * .65f); cubicTo(w * .35f, h * .1f, w * .55f, h * .9f, w * .9f, h * .4f) }; drawPath(p, c, style = Stroke(h * .28f, cap = StrokeCap.Round)) }
            5 -> listOf(.22f, .5f, .78f).forEach { drawOval(c2, Offset(w * it - w * .13f, h * .32f), Size(w * .26f, h * .36f)) }
            6 -> { val p = Path().apply { moveTo(w * .08f, h * .75f); cubicTo(w * .15f, h * .3f, w * .3f, h * .45f, w * .4f, h * .35f); cubicTo(w * .5f, h * .5f, w * .65f, h * .3f, w * .75f, h * .42f); cubicTo(w * .95f, h * .45f, w * .95f, h * .8f, w * .85f, h * .8f); close() }; drawPath(p, c2) }
            else -> { val p = Path().apply { moveTo(0f, h * .6f); cubicTo(w * .25f, h * .4f, w * .5f, h * .8f, w, h * .55f); lineTo(w, h * .85f); lineTo(0f, h * .85f); close() }; drawPath(p, c2.copy(alpha = .85f)) }
        }
    }
}

@Composable
fun BristolPicker(selected: Int, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        (1..7).forEach { b ->
            val sel = b == selected
            Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                .border(if (sel) 2.dp else 1.dp, if (sel) Apricot else LocalExtra.current.line, RoundedCornerShape(12.dp))
                .background(if (sel) LocalExtra.current.soft else Color.Transparent)
                .clickable { onSelect(b) }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                BristolIcon(b, Modifier.fillMaxWidth().height(28.dp).padding(horizontal = 3.dp))
                Text("$b", fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Kleine Symbole für die Schnellbuttons. */
@Composable
fun QuickIcon(kind: String, modifier: Modifier = Modifier.size(38.dp)) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        when (kind) {
            "meal" -> { drawOval(Color(0xFFFFF8F0), Offset(w * .05f, h * .4f), Size(w * .9f, h * .45f)); drawCircle(SageLight, w * .1f, Offset(w * .38f, h * .55f)); drawCircle(Color(0xFFD9562B), w * .09f, Offset(w * .6f, h * .52f)) }
            "stool" -> { drawRoundRect(Brown, Offset(w * .15f, h * .62f), Size(w * .7f, h * .2f), CornerRadius(h * .1f)); drawRoundRect(BrownLight, Offset(w * .25f, h * .45f), Size(w * .5f, h * .2f), CornerRadius(h * .1f)); drawCircle(BrownLight, w * .12f, Offset(w * .5f, h * .38f)) }
            "mood" -> { drawCircle(SageLight, w * .4f); drawCircle(Color(0xFF2A1D26), w * .05f, Offset(w * .37f, h * .42f)); drawCircle(Color(0xFF2A1D26), w * .05f, Offset(w * .63f, h * .42f))
                drawArc(Color(0xFF2A1D26), 20f, 140f, false, Offset(w * .32f, h * .4f), Size(w * .36f, h * .3f), style = Stroke(w * .06f, cap = StrokeCap.Round)) }
            else -> { rotate(-35f) { drawRoundRect(Color(0xFFFFF8F0), Offset(w * .12f, h * .33f), Size(w * .76f, h * .34f), CornerRadius(h * .17f)); drawRoundRect(Apricot, Offset(w * .5f, h * .33f), Size(w * .38f, h * .34f), CornerRadius(h * .17f)) } }
        }
    }
}

/** Einzeilige Beschriftung, die bei großer Systemschrift verkleinert statt abgeschnitten wird. */
@Composable
fun FitText(text: String, style: androidx.compose.ui.text.TextStyle, color: Color = Color.Unspecified, modifier: Modifier = Modifier) {
    val c = if (color != Color.Unspecified) color else style.color.let { if (it != Color.Unspecified) it else androidx.compose.material3.LocalContentColor.current }
    androidx.compose.foundation.text.BasicText(text, modifier, style = style.copy(color = c), maxLines = 1, softWrap = false,
        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp))
}

/**
 * Feld für eine Grammzahl. Leeren ist erlaubt (kein erzwungenes „0“ mit Cursor davor), beim Antippen wird der Wert
 * markiert, sodass die neue Zahl ihn ersetzt. Änderungen von außen (z. B. „2 Scheiben“) werden übernommen.
 */
@Composable
fun GramField(label: String, grams: Double, onGrams: (Double) -> Unit, modifier: Modifier = Modifier) {
    fun fmt(g: Double) = if (g <= 0.0) "" else kotlin.math.round(g).toLong().toString()
    var tf by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(fmt(grams))) }
    LaunchedEffect(grams) {
        if ((tf.text.toDoubleDe() ?: 0.0).let { kotlin.math.round(it) } != kotlin.math.round(grams)) tf = androidx.compose.ui.text.input.TextFieldValue(fmt(grams), androidx.compose.ui.text.TextRange(fmt(grams).length))
    }
    var focused by remember { mutableStateOf(false) }
    OutlinedTextField(tf, { v ->
        val t = v.text.filter { it.isDigit() }.take(5)
        tf = v.copy(text = t, selection = if (t == v.text) v.selection else androidx.compose.ui.text.TextRange(t.length))
        onGrams(t.toDoubleOrNull() ?: 0.0)
    }, label = { Text(label) }, singleLine = true, placeholder = { Text("0") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier.onFocusChanged { f ->
            if (f.isFocused && !focused) tf = tf.copy(selection = androidx.compose.ui.text.TextRange(0, tf.text.length))
            focused = f.isFocused
        })
}

/** Hintergrundfarbe des Symbolkreises je Mahlzeit: warm und sonnig, abends etwas ruhiger. */
fun mealTint(meal: String): Color = when {
    meal.startsWith("Früh") -> Color(0xFFFFF0C2); meal.startsWith("Mittag") -> Color(0xFFDDF0FF)
    meal.startsWith("Abend") -> Color(0xFFEDE6FF); meal.startsWith("Snack") -> Color(0xFFFFE2EA); else -> Color(0xFFFFE7D6) }

/** Gezeichnetes Symbol je Mahlzeit: Croissant, Fisch mit Kartoffeln, Stulle, Schüssel mit Leckereien. */
@Composable
fun MealIcon(meal: String, modifier: Modifier = Modifier.size(44.dp)) {
    Box(modifier.clip(androidx.compose.foundation.shape.CircleShape).background(mealTint(meal)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize(0.78f)) {
            val w = size.width; val h = size.height
            val br = androidx.compose.ui.graphics.Brush
            when {
                meal.startsWith("Früh") -> { // Croissant aus fünf Segmenten
                    val c = Offset(w * .5f, h * 1.05f); val r = w * .42f
                    val segs = listOf(208f to .5f, 332f to .5f, 238f to .78f, 302f to .78f, 270f to 1f)
                    segs.forEach { (a, s) ->
                        val rad = Math.toRadians(a.toDouble())
                        val p = Offset(c.x + r * kotlin.math.cos(rad).toFloat(), c.y + r * kotlin.math.sin(rad).toFloat())
                        val sw = w * .34f * s; val sh = h * .36f * s
                        rotate(a + 90f, p) {
                            drawOval(br.verticalGradient(listOf(Color(0xFFF6C766), Color(0xFFD98C2B)), startY = p.y - sh / 2, endY = p.y + sh / 2), Offset(p.x - sw / 2, p.y - sh / 2), Size(sw, sh))
                            drawOval(Color(0xFFB5671C), Offset(p.x - sw / 2, p.y - sh / 2), Size(sw, sh), style = Stroke(w * .025f))
                        }
                    }
                    drawCircle(Color.White.copy(alpha = .45f), w * .045f, Offset(w * .45f, h * .56f))
                }
                meal.startsWith("Mittag") -> { // Teller mit Fisch und Kartoffeln
                    drawOval(Color.White, Offset(0f, h * .3f), Size(w, h * .6f)); drawOval(Color(0xFFB8C7D6), Offset(0f, h * .3f), Size(w, h * .6f), style = Stroke(w * .03f))
                    val fish = Path().apply { moveTo(w * .08f, h * .52f); quadraticBezierTo(w * .32f, h * .3f, w * .56f, h * .52f); quadraticBezierTo(w * .32f, h * .72f, w * .08f, h * .52f); close() }
                    drawPath(fish, br.verticalGradient(listOf(Color(0xFF9CC3E6), Color(0xFF4F86BD)), startY = h * .38f, endY = h * .66f))
                    val tail = Path().apply { moveTo(w * .54f, h * .52f); lineTo(w * .68f, h * .40f); lineTo(w * .66f, h * .64f); close() }
                    drawPath(tail, Color(0xFF4F86BD)); drawCircle(Color(0xFF1F2A44), w * .025f, Offset(w * .17f, h * .49f))
                    listOf(Offset(w * .74f, h * .68f) to .13f, Offset(w * .55f, h * .74f) to .11f).forEach { (p, r) ->
                        drawOval(br.radialGradient(listOf(Color(0xFFF7D77B), Color(0xFFD9A441)), Offset(p.x - w * .03f, p.y - h * .03f), w * r * 1.3f), Offset(p.x - w * r, p.y - h * r * .8f), Size(2 * w * r, 1.6f * h * r)) }
                    drawCircle(Color(0xFF3FA34D), w * .04f, Offset(w * .82f, h * .52f)); drawCircle(Color(0xFF3FA34D), w * .03f, Offset(w * .88f, h * .58f))
                }
                meal.startsWith("Abend") -> { // Stulle mit Käse und Gurke
                    val crust = Path().apply { moveTo(w * .14f, h * .9f); lineTo(w * .14f, h * .4f)
                        cubicTo(w * .02f, h * .12f, w * .98f, h * .12f, w * .86f, h * .4f); lineTo(w * .86f, h * .9f); close() }
                    drawPath(crust, Color(0xFFB87534))
                    val crumb = Path().apply { moveTo(w * .2f, h * .84f); lineTo(w * .2f, h * .42f)
                        cubicTo(w * .12f, h * .2f, w * .88f, h * .2f, w * .8f, h * .42f); lineTo(w * .8f, h * .84f); close() }
                    drawPath(crumb, br.verticalGradient(listOf(Color(0xFFFBE7BE), Color(0xFFEFCD8C)), startY = h * .25f, endY = h * .84f))
                    rotate(-8f, Offset(w * .5f, h * .55f)) { drawRoundRect(Color(0xFFFFCF3D), Offset(w * .26f, h * .38f), Size(w * .48f, h * .36f), CornerRadius(w * .04f))
                        drawCircle(Color(0xFFF5B50F), w * .035f, Offset(w * .38f, h * .5f)); drawCircle(Color(0xFFF5B50F), w * .025f, Offset(w * .6f, h * .62f)) }
                    listOf(Offset(w * .36f, h * .66f), Offset(w * .6f, h * .45f)).forEach { p -> drawCircle(Color(0xFF5DAE4E), w * .1f, p); drawCircle(Color(0xFFCDE9B8), w * .065f, p) }
                }
                else -> { // Schüssel mit Beeren, Nüssen und Schokolade
                    drawCircle(Color(0xFFE5394B), w * .12f, Offset(w * .36f, h * .38f)); drawCircle(Color(0xFF3E4FA3), w * .1f, Offset(w * .58f, h * .34f))
                    drawRoundRect(Color(0xFF6B3E26), Offset(w * .6f, h * .3f), Size(w * .22f, h * .18f), CornerRadius(w * .03f))
                    drawOval(Color(0xFFC98A4B), Offset(w * .18f, h * .36f), Size(w * .2f, h * .14f)); drawCircle(Color(0xFFE5394B), w * .09f, Offset(w * .5f, h * .46f))
                    val bowl = Path().apply { moveTo(w * .04f, h * .5f); cubicTo(w * .06f, h * 1.0f, w * .94f, h * 1.0f, w * .96f, h * .5f); close() }
                    drawPath(bowl, br.horizontalGradient(listOf(Color(0xFF2BB5A0), Color(0xFF6FD9C6), Color(0xFF1E9C88))))
                    drawOval(Color(0xFF1E9C88), Offset(w * .04f, h * .44f), Size(w * .92f, h * .12f))
                    drawLine(Color.White.copy(alpha = .6f), Offset(w * .2f, h * .62f), Offset(w * .3f, h * .74f), w * .05f, cap = StrokeCap.Round)
                }
            }
        }
    }
}

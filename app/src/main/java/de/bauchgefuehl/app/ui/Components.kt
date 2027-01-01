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
import kotlinx.coroutines.launch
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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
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
    Box(Modifier.fillMaxWidth().then(bg).statusBarsPadding().padding(start = Space.xl, end = Space.s, top = Space.s, bottom = if (light) Space.xs else Space.l)) {
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(de.bauchgefuehl.app.R.drawable.ic_launcher_fg), null,
            Modifier.align(Alignment.TopEnd).size(if (light) 48.dp else 52.dp))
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

/** Kleiner Pfeil rechts oben am Rand: zurück nach oben, sichtbar sobald man nicht mehr oben ist. */
@Composable
fun UpArrow(visible: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    androidx.compose.animation.AnimatedVisibility(visible, modifier.padding(top = 8.dp, end = 6.dp),
        enter = androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.fadeOut()) {
        androidx.compose.material3.SmallFloatingActionButton(onClick = onClick,
            containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
            Icon(androidx.compose.material.icons.Icons.Default.KeyboardArrowUp, "Nach oben")
        }
    }
}

@Composable
fun EditorScaffold(title: String, onClose: () -> Unit, onDelete: (() -> Unit)?, onSave: () -> Unit,
                   scroll: androidx.compose.foundation.ScrollState = rememberScrollState(),
                   overlay: (@Composable androidx.compose.foundation.layout.BoxScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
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
        androidx.compose.foundation.layout.Box(Modifier.padding(pad).fillMaxSize()) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = Space.xl, vertical = Space.l), content = content)
            overlay?.invoke(this)
            val sc = rememberCoroutineScope()
            UpArrow(scroll.value > 300, Modifier.align(Alignment.TopEnd)) { sc.launch { scroll.animateScrollTo(0) } }
        }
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
                .background(if (sel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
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
            "urine" -> { // Tropfen
                val p = androidx.compose.ui.graphics.Path().apply { moveTo(w * .5f, h * .08f); cubicTo(w * .62f, h * .3f, w * .84f, h * .5f, w * .84f, h * .66f)
                    cubicTo(w * .84f, h * .86f, w * .68f, h * .95f, w * .5f, h * .95f); cubicTo(w * .32f, h * .95f, w * .16f, h * .86f, w * .16f, h * .66f)
                    cubicTo(w * .16f, h * .5f, w * .38f, h * .3f, w * .5f, h * .08f); close() }
                drawPath(p, Color(0xFFF2D04E)); drawCircle(Color.White.copy(alpha = .7f), w * .07f, Offset(w * .38f, h * .68f)) }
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
fun MealIcon(meal: String, modifier: Modifier = Modifier.size(46.dp)) {
    Box(modifier.clip(androidx.compose.foundation.shape.CircleShape).background(mealTint(meal)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize(0.8f)) {
            val w = size.width; val h = size.height
            fun o(x: Float, y: Float) = Offset(w * x, h * y)
            val br = androidx.compose.ui.graphics.Brush
            fun shadow(x: Float, y: Float, sw: Float, sh: Float) = drawOval(Color.Black.copy(alpha = .10f), o(x, y), Size(w * sw, h * sh))
            when {
                meal.startsWith("Früh") -> {
                    shadow(.14f, .74f, .72f, .12f)
                    // Sichel: oben bauchig, unten nach innen gewölbt, Spitzen zeigen nach unten
                    val body = Path().apply {
                        moveTo(w * .08f, h * .76f)
                        cubicTo(w * -.06f, h * -.04f, w * 1.06f, h * -.04f, w * .92f, h * .76f)
                        quadraticBezierTo(w * .90f, h * .80f, w * .84f, h * .76f)
                        cubicTo(w * .76f, h * .66f, w * .64f, h * .62f, w * .5f, h * .62f)
                        cubicTo(w * .36f, h * .62f, w * .24f, h * .66f, w * .16f, h * .76f)
                        quadraticBezierTo(w * .10f, h * .80f, w * .08f, h * .76f); close() }
                    drawPath(body, br.verticalGradient(listOf(Color(0xFFFFDC8F), Color(0xFFF2AE4E), Color(0xFFCF7F2E)), startY = h * .16f, endY = h * .74f))
                    clipPath(body) {
                        val c = o(.5f, 1.0f)
                        // Segmente: gewölbte Bänder, die zur Mitte hin breiter werden
                        listOf(218f, 245f, 295f, 322f).forEach { a ->
                            val rad = Math.toRadians(a.toDouble())
                            val far = Offset(c.x + w * kotlin.math.cos(rad).toFloat(), c.y + w * kotlin.math.sin(rad).toFloat())
                            drawLine(Color(0xFFA5561A).copy(alpha = .85f), c, far, w * .03f, cap = StrokeCap.Round)
                            val rad2 = Math.toRadians((a + 6).toDouble())
                            drawLine(Color(0xFFFFE9B8).copy(alpha = .5f), c, Offset(c.x + w * kotlin.math.cos(rad2).toFloat(), c.y + w * kotlin.math.sin(rad2).toFloat()), w * .02f, cap = StrokeCap.Round)
                        }
                        drawOval(Color.White.copy(alpha = .38f), o(.38f, .22f), Size(w * .24f, h * .07f))
                    }
                    drawPath(body, Color(0xFFA5561A), style = Stroke(w * .026f))
                }
                meal.startsWith("Mittag") -> {
                    shadow(.06f, .24f, .9f, .76f)
                    drawOval(br.verticalGradient(listOf(Color(0xFFEFF3F8), Color(0xFFCDD8E4))), o(.04f, .18f), Size(w * .92f, h * .74f))
                    drawOval(Color.White, o(.14f, .26f), Size(w * .72f, h * .58f))
                    // Fisch
                    val fish = Path().apply {
                        moveTo(w * .16f, h * .46f)
                        cubicTo(w * .26f, h * .28f, w * .52f, h * .28f, w * .64f, h * .45f)
                        cubicTo(w * .52f, h * .60f, w * .28f, h * .62f, w * .16f, h * .46f); close() }
                    val tail = Path().apply { moveTo(w * .62f, h * .45f); lineTo(w * .80f, h * .32f); quadraticBezierTo(w * .74f, h * .45f, w * .80f, h * .58f); close() }
                    drawPath(tail, br.verticalGradient(listOf(Color(0xFF7FB2E3), Color(0xFF3C73AE)), startY = h * .32f, endY = h * .58f))
                    drawPath(fish, br.verticalGradient(listOf(Color(0xFF9FCDF2), Color(0xFF5A93CC), Color(0xFF3C73AE)), startY = h * .3f, endY = h * .6f))
                    drawOval(Color.White.copy(alpha = .45f), o(.26f, .47f), Size(w * .26f, h * .06f))
                    drawArc(Color(0xFF2E5C8F), -60f, 120f, false, o(.20f, .36f), Size(w * .12f, h * .18f), style = Stroke(w * .02f, cap = StrokeCap.Round))
                    drawCircle(Color.White, w * .035f, o(.24f, .43f)); drawCircle(Color(0xFF1B2638), w * .02f, o(.245f, .43f))
                    // Kartoffeln mit Glanz
                    listOf(Triple(.40f, .70f, .085f), Triple(.56f, .72f, .095f), Triple(.70f, .66f, .08f)).forEach { (x, y, r) ->
                        val c = o(x, y)
                        drawOval(br.radialGradient(listOf(Color(0xFFFFE9A8), Color(0xFFF2C75C), Color(0xFFC9932F)), Offset(c.x - w * r * .4f, c.y - h * r * .5f), w * r * 1.6f),
                            Offset(c.x - w * r * 1.15f, c.y - h * r), Size(w * r * 2.3f, h * r * 2f))
                        drawCircle(Color(0xFFB07A26), w * .01f, Offset(c.x + w * r * .3f, c.y)) }
                    // Petersilie
                    listOf(o(.25f, .68f), o(.30f, .64f), o(.31f, .71f)).forEach { drawCircle(Color(0xFF3E9C47), w * .04f, it) }
                    drawCircle(Color(0xFF6CC46F), w * .018f, o(.29f, .66f))
                }
                meal.startsWith("Abend") -> {
                    shadow(.14f, .82f, .72f, .12f)
                    val toast = Path().apply {
                        moveTo(w * .16f, h * .88f); lineTo(w * .16f, h * .42f)
                        cubicTo(w * .02f, h * .34f, w * .06f, h * .10f, w * .30f, h * .14f)
                        cubicTo(w * .40f, h * .06f, w * .60f, h * .06f, w * .70f, h * .14f)
                        cubicTo(w * .94f, h * .10f, w * .98f, h * .34f, w * .84f, h * .42f)
                        lineTo(w * .84f, h * .88f); close() }
                    drawPath(toast, br.verticalGradient(listOf(Color(0xFFD99248), Color(0xFFA9652B))))
                    scale(.82f, .84f, o(.5f, .5f)) { drawPath(toast, br.verticalGradient(listOf(Color(0xFFFFF0CC), Color(0xFFF2D296)), startY = h * .1f, endY = h * .9f)) }
                    // Käse mit Löchern
                    rotate(-10f, o(.5f, .55f)) {
                        drawRoundRect(br.verticalGradient(listOf(Color(0xFFFFE066), Color(0xFFF7C230)), startY = h * .34f, endY = h * .74f), o(.24f, .34f), Size(w * .52f, h * .40f), CornerRadius(w * .05f))
                        listOf(Triple(.34f, .46f, .045f), Triple(.62f, .42f, .03f), Triple(.56f, .64f, .04f)).forEach { (x, y, r) -> drawCircle(Color(0xFFE5A91A), w * r, o(x, y)) }
                    }
                    // Gurke und Tomate
                    fun cucumber(c: Offset) { drawCircle(Color(0xFF3F8F3A), w * .11f, c); drawCircle(Color(0xFFD9F0C2), w * .085f, c)
                        listOf(0f, 120f, 240f).forEach { a -> val r = Math.toRadians(a.toDouble()); drawCircle(Color(0xFFA9D88A), w * .015f, Offset(c.x + w * .035f * kotlin.math.cos(r).toFloat(), c.y + w * .035f * kotlin.math.sin(r).toFloat())) } }
                    cucumber(o(.36f, .70f)); cucumber(o(.62f, .36f))
                    val t = o(.66f, .68f); drawCircle(Color(0xFFD7392F), w * .11f, t); drawCircle(Color(0xFFF2695C), w * .08f, t)
                    listOf(30f, 150f, 270f).forEach { a -> val r = Math.toRadians(a.toDouble()); drawCircle(Color(0xFFFFD0A0), w * .016f, Offset(t.x + w * .04f * kotlin.math.cos(r).toFloat(), t.y + w * .04f * kotlin.math.sin(r).toFloat())) }
                }
                else -> {
                    shadow(.12f, .84f, .76f, .12f)
                    // hinterer Schüsselrand
                    drawOval(Color(0xFF178A78), o(.05f, .42f), Size(w * .9f, h * .16f))
                    // Leckereien
                    fun strawberry(c: Offset, s: Float, a: Float) = rotate(a, c) {
                        val p = Path().apply { moveTo(c.x - w * .12f * s, c.y - h * .06f * s)
                            cubicTo(c.x - w * .14f * s, c.y + h * .10f * s, c.x - w * .02f * s, c.y + h * .16f * s, c.x, c.y + h * .17f * s)
                            cubicTo(c.x + w * .02f * s, c.y + h * .16f * s, c.x + w * .14f * s, c.y + h * .10f * s, c.x + w * .12f * s, c.y - h * .06f * s)
                            quadraticBezierTo(c.x, c.y - h * .12f * s, c.x - w * .12f * s, c.y - h * .06f * s); close() }
                        drawPath(p, br.verticalGradient(listOf(Color(0xFFFF5A5F), Color(0xFFC81E32)), startY = c.y - h * .1f * s, endY = c.y + h * .17f * s))
                        listOf(-.05f to .02f, .05f to .02f, 0f to .08f, -.03f to .12f, .03f to .12f).forEach { (dx, dy) -> drawCircle(Color(0xFFFFE08A), w * .012f * s, Offset(c.x + w * dx * s, c.y + h * dy * s)) }
                        listOf(-30f, 0f, 30f).forEach { la -> rotate(la, Offset(c.x, c.y - h * .07f * s)) { drawOval(Color(0xFF3FA046), Offset(c.x - w * .025f * s, c.y - h * .13f * s), Size(w * .05f * s, h * .09f * s)) } }
                    }
                    drawRoundRect(br.verticalGradient(listOf(Color(0xFF8A5532), Color(0xFF5C3520))), o(.54f, .22f), Size(w * .24f, h * .22f), CornerRadius(w * .03f))
                    drawLine(Color(0xFF4A2A18), o(.66f, .23f), o(.66f, .43f), w * .012f); drawLine(Color(0xFF4A2A18), o(.55f, .33f), o(.77f, .33f), w * .012f)
                    strawberry(o(.34f, .36f), 1.1f, -15f)
                    listOf(o(.52f, .44f), o(.62f, .48f), o(.44f, .50f)).forEach { c -> drawCircle(br.radialGradient(listOf(Color(0xFF6C7FD8), Color(0xFF2C3A86)), Offset(c.x - w * .02f, c.y - h * .02f), w * .07f), w * .055f, c)
                        drawCircle(Color.White.copy(alpha = .6f), w * .012f, Offset(c.x - w * .02f, c.y - h * .02f)) }
                    drawOval(br.verticalGradient(listOf(Color(0xFFE2B07A), Color(0xFFB57A42))), o(.20f, .44f), Size(w * .16f, h * .10f))
                    strawberry(o(.74f, .44f), .8f, 20f)
                    // vordere Schüssel
                    val bowl = Path().apply { moveTo(w * .05f, h * .50f); cubicTo(w * .08f, h * 1.02f, w * .92f, h * 1.02f, w * .95f, h * .50f)
                        quadraticBezierTo(w * .5f, h * .62f, w * .05f, h * .50f); close() }
                    drawPath(bowl, br.horizontalGradient(listOf(Color(0xFF1E9C88), Color(0xFF5FD6C1), Color(0xFF2BB5A0), Color(0xFF168373))))
                    drawPath(bowl, Color(0xFF12705F), style = Stroke(w * .02f))
                    drawLine(Color.White.copy(alpha = .7f), o(.18f, .62f), o(.26f, .74f), w * .045f, cap = StrokeCap.Round)
                }
            }
        }
    }
}

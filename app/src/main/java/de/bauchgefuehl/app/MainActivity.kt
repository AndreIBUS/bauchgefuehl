package de.bauchgefuehl.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.bauchgefuehl.app.data.*
import de.bauchgefuehl.app.logic.Analysis
import de.bauchgefuehl.app.ui.*
import kotlinx.coroutines.launch

class MainActivity : androidx.fragment.app.FragmentActivity() {
    private lateinit var prefs: Prefs
    private val openMood = mutableStateOf(false)
    private val openMeal = mutableStateOf(false)
    private val openToilet = mutableStateOf(false)
    private val openFeedback = mutableStateOf(false)

    /** Hochformat festhalten oder der Drehung des Geräts folgen (Einstellungen → Darstellung). */
    private fun applyOrientation() {
        requestedOrientation = if (prefs.portrait) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
        de.bauchgefuehl.app.data.InputLog.init(applicationContext)
        Reminders.createChannel(this)
        Reminders.schedule(this)
        Nudges.schedule(this)
        MedReminder.schedule(this)
        CalmNotify.restore(this)
        AutoBackup.schedule(this)
        FeedbackCheck.schedule(this)
        handle(intent)
        val repo = Repo(applicationContext)
        prefs = Prefs(applicationContext)
        AppLock.onCreate(this, prefs)
        applyOrientation()
        setContent { BauchTheme(prefs.theme) {
            androidx.compose.runtime.LaunchedEffect(prefs.portrait) { applyOrientation() }
            val d = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, prefs.fontScale(d.fontScale))) {
                Box { App(repo, prefs, openMood, openMeal, openToilet, openFeedback); if (AppLock.locked.value) LockScreen(this@MainActivity) }
            }
        } }
    }

    override fun onStart() { super.onStart(); AppLock.onStart(prefs) }
    override fun onStop() { super.onStop(); AppLock.onStop() }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }

    private fun handle(i: Intent?) {
        if (i?.action == Intent.ACTION_SEND) {
            val t = i.getStringExtra(Intent.EXTRA_TEXT)
            de.bauchgefuehl.app.logic.DishShare.decode(t)?.let { de.bauchgefuehl.app.logic.DishShare.pending.value = it }
                ?: android.widget.Toast.makeText(this, "Darin steckt kein Gericht aus Bauchgefühl.", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        when (i?.getStringExtra(Reminders.EXTRA_OPEN)) {
            "mood" -> { openMood.value = true; Reminders.dismiss(this) }
            "meal" -> openMeal.value = true
            "toilet" -> openToilet.value = true
            "feedback" -> openFeedback.value = true
        }
    }
}

@Composable
fun App(repo: Repo, prefs: Prefs, openMood: MutableState<Boolean>, openMeal: MutableState<Boolean> = mutableStateOf(false), openToilet: MutableState<Boolean> = mutableStateOf(false), openFeedback: MutableState<Boolean> = mutableStateOf(false)) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val entries by repo.entries.collectAsStateWithLifecycle(emptyList())
    val profile by repo.profile.collectAsStateWithLifecycle(Profile())
    val days by repo.days.collectAsStateWithLifecycle(emptyList())
    val dishes by repo.dishes.collectAsStateWithLifecycle(emptyList())
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var edit by remember { mutableStateOf<Edit?>(null) }
    // Aus der Tour heraus geöffnete Eingabe: danach zurück zur Tour
    var tourBack by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(openMood.value) { if (openMood.value) { edit = Edit.O(null); openMood.value = false } }
    de.bauchgefuehl.app.logic.DishShare.pending.value?.let { d -> de.bauchgefuehl.app.ui.DishImportDialog(d, dishes, repo) }
    LaunchedEffect(openFeedback.value) { if (openFeedback.value) { edit = Edit.F; openFeedback.value = false } }
    LaunchedEffect(openToilet.value) { if (openToilet.value) { edit = Edit.T; openToilet.value = false } }
    LaunchedEffect(openMeal.value) { if (openMeal.value) { tab = 0; edit = Edit.M(null); openMeal.value = false } }
    // Health Connect bei jedem Öffnen abgleichen (höchstens einmal pro Minute; 90 Tage einmal täglich, sonst die letzten 10 Tage)
    var resumes by remember { mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { resumes++; onPauseOrDispose { } }
    LaunchedEffect(resumes) {
        if (resumes == 0) return@LaunchedEffect
        AutoBackup.catchUp(ctx)
        val since = System.currentTimeMillis() - prefs.lastHealthSync
        if (since > 60_000L && Health.available(ctx) && Health.granted(ctx).isNotEmpty())
            runCatching { repo.saveDays(Health.sync(ctx, if (since > 24 * 3_600_000L) 90 else 10)); repo.mergePeriods(Health.periods(ctx)); prefs.markHealthSync(System.currentTimeMillis()) }
    }

    // Antworten auf eigenes Feedback (nur wenn man schon einmal geschrieben hat)
    var feedbackUnread by remember { mutableIntStateOf(0) }
    LaunchedEffect(resumes, edit) {
        if (resumes == 0 || edit != null || !de.bauchgefuehl.app.data.Feedback.hasKey(ctx)) return@LaunchedEffect
        feedbackUnread = de.bauchgefuehl.app.data.Feedback.unread(ctx, de.bauchgefuehl.app.data.Feedback.thread(ctx))
    }

    // Update-Prüfung bei jedem Öffnen (höchstens alle 15 Minuten, GitHub erlaubt 60 Anfragen pro Stunde)
    var update by remember { mutableStateOf<Updater.Release?>(null) }
    LaunchedEffect(resumes) {
        if (resumes == 0 || !Updater.enabled) return@LaunchedEffect
        val sp = ctx.getSharedPreferences("update", android.content.Context.MODE_PRIVATE)
        if (System.currentTimeMillis() - sp.getLong("checked", 0) < 15 * 60_000L) return@LaunchedEffect
        runCatching { Updater.check() }.onSuccess { r ->
            sp.edit().putLong("checked", System.currentTimeMillis()).apply()
            if (r != null && r.version != sp.getString("skipped", null)) update = r
        }
    }

    val e = edit
    if (e != null) {
        BackHandler { edit = null }
        val done = { edit = tourBack?.let { Edit.U(it) }; tourBack = null }
        when (e) {
            is Edit.M -> MealEditor(e.e, entries, profile, repo, dishes, e.preset, e.ts, template = e.template, onDone = done)
            is Edit.S -> StoolEditor(e.e, repo, done)
            is Edit.O -> MoodEditor(e.e, profile, repo, done)
            is Edit.D -> MedEditor(e.e, entries, profile, repo, done)
            is Edit.P -> PeriodEditor(e.e, repo, done)
            is Edit.X -> de.bauchgefuehl.app.ui.PracticeScreen(e.e, repo, done)
            is Edit.Y -> de.bauchgefuehl.app.ui.UrineEditor(e.e, repo, done)
            Edit.T -> de.bauchgefuehl.app.ui.ToiletScreen(done)
            Edit.F -> de.bauchgefuehl.app.ui.FeedbackScreen { feedbackUnread = 0; done() }
            Edit.W -> de.bauchgefuehl.app.ui.SetupScreen(profile, remember(entries, days, profile) { Analysis(entries, days, profile) }, entries.filterIsInstance<de.bauchgefuehl.app.data.Med>(),
                onSave = { p -> scope.launch { repo.saveProfile(p) } }, onSettings = { edit = null; tab = 3 }, onTour = { edit = Edit.U(0) }, onDone = done)
            is Edit.U -> de.bauchgefuehl.app.ui.TourScreen(e.page, onAction = { page, a ->
                when (a) {
                    "stats" -> { edit = null; tab = 1 }
                    else -> { tourBack = page; edit = when (a) { "meal" -> Edit.M(null); "stool" -> Edit.S(null); "mood" -> Edit.O(null); "med" -> Edit.D(null); else -> Edit.X(null) } }
                }
            }, onDone = done)
            Edit.R -> ReintroScreen(profile, entries, onSave = { l -> scope.launch { repo.saveProfile(profile.copy(reintro = l)) } }, onClose = done)
            is Edit.G -> MealEditor(null, entries, profile, repo, dishes.filter { it.id != e.d?.id }, dishMode = true, dish = e.d, onDone = done)
        }
        return
    }

    val analysis = remember(entries, days, profile) { Analysis(entries, days, profile) }
    val repairPrefs = remember { ctx.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE) }
    var repairHidden by remember { mutableStateOf(repairPrefs.getInt("repair_hidden", 0)) }
    var repairBusy by remember { mutableStateOf(false) }
    val repairCount = remember(entries) { entries.filterIsInstance<Meal>().count { Nutrition.incomplete(it) } }
    val tabs = listOf("Tagebuch" to Icons.Default.DateRange, "Auswertung" to Icons.Default.Info, "Profil" to Icons.Default.Person, "Einstellungen" to Icons.Default.Settings)
    // Zurück führt erst zur Startseite (Tagebuch), erst dort schließt es die App.
    BackHandler(enabled = tab != 0) { tab = 0 }
    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer, tonalElevation = androidx.compose.ui.unit.Dp(0f)) {
                tabs.forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Icon(icon, null) },
                        colors = androidx.compose.material3.NavigationBarItemDefaults.colors(indicatorColor = androidx.compose.material3.MaterialTheme.colorScheme.primaryContainer), label = { de.bauchgefuehl.app.ui.FitText(label, androidx.compose.material3.MaterialTheme.typography.labelMedium) })
                }
            }
        },
        contentWindowInsets = WindowInsets(0),
    ) { pad ->
        Box(Modifier.padding(pad)) {
            when (tab) {
                0 -> DiaryScreen(entries, days, update, profile = profile, feedbackUnread = feedbackUnread, onCheck = { c -> scope.launch { repo.saveProfile(profile.copy(checks = profile.checks + c)) } },
                    medOn = prefs.medOn, medTimes = prefs.medTimes, medSlots = prefs.medSlots,
                    onSaveAll = { l -> scope.launch { l.forEach { repo.save(it) }; Toast.makeText(ctx, if (l.firstOrNull() is de.bauchgefuehl.app.data.Meal) "Mahlzeit eingetragen" else "${l.size} Medikamente eingetragen", Toast.LENGTH_SHORT).show() } },
                    onReintro = { c, m -> scope.launch { m?.let { repo.save(it) }; repo.saveProfile(profile.copy(reintro = profile.reintro.map { if (it.id == c.id) c else it })) } },
                    onCalm = { st, m -> scope.launch { repo.save(st.copy(duration = m)) } },
                    waterGoal = prefs.waterGoal, glassMl = prefs.glassMl, kcalGoal = prefs.kcalGoal, onWater = { d, ml -> if (ml > 0) Nudges.drank(ctx); scope.launch { Water.add(repo, entries, d, ml) } },
                    cycleWorse = analysis.cycle.worseAround(analysis.cycleStats),
                    onPeriodStart = { scope.launch {
                        val today = java.time.LocalDate.now()
                        if (entries.none { it is Menses && it.start == today }) repo.save(Menses(ts = today.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()))
                        Toast.makeText(ctx, "Periode ab heute eingetragen", Toast.LENGTH_SHORT).show()
                    } },
                    onPeriodEnd = { m -> scope.launch {
                        repo.save(m.copy(end = java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(), src = ""))
                        Toast.makeText(ctx, "Periode beendet", Toast.LENGTH_SHORT).show()
                    } },
                    repairCount = if (repairCount > repairHidden) repairCount else 0, repairBusy = repairBusy,
                    onHideRepair = { repairHidden = repairCount; repairPrefs.edit().putInt("repair_hidden", repairCount).apply() },
                    onRepair = { scope.launch {
                        repairBusy = true
                        val r = Nutrition.repairAll(entries.filterIsInstance<Meal>(), dishes) { ean -> OpenFoodFacts.byBarcode(ean)?.item() }
                        r.meals.forEach { repo.save(it) }; r.dishes.forEach { repo.saveDish(it) }
                        repairBusy = false
                        val left = entries.filterIsInstance<Meal>().count { Nutrition.incomplete(it) } - r.meals.count { m -> m.items.none { Nutrition.incomplete(it) } }
                        if (left > 0) { repairHidden = left; repairPrefs.edit().putInt("repair_hidden", left).apply() }
                        Toast.makeText(ctx, "${r.fixed} Lebensmittel ergänzt" + if (r.open.isNotEmpty()) ". Ohne Richtwert: ${r.open.take(4).joinToString(", ")}${if (r.open.size > 4) " …" else ""} – im Eintrag antippen und selbst eintragen." else ".", Toast.LENGTH_LONG).show()
                    } }, onSkipUpdate = {
                    ctx.getSharedPreferences("update", android.content.Context.MODE_PRIVATE).edit().putString("skipped", update?.version).apply(); update = null
                }) { edit = it }
                1 -> StatsScreen(analysis, prefs, { q -> scope.launch { repo.saveProfile(profile.copy(questions = q)) } },
                    { l -> scope.launch { repo.saveProfile(profile.copy(supps = l)) } }) { edit = Edit.R }
                2 -> ProfileScreen(profile, dishes, { id -> scope.launch { repo.delete(id) } }, entries.filterIsInstance<de.bauchgefuehl.app.data.Med>(), analysis, onSetup = { edit = Edit.W }, onTour = { edit = Edit.U(0) }) { p -> scope.launch { repo.saveProfile(p); Toast.makeText(ctx, "Profil gespeichert", Toast.LENGTH_SHORT).show() } }
                else -> androidx.compose.runtime.CompositionLocalProvider(de.bauchgefuehl.app.ui.LocalCollapsibleCards provides true) { SettingsScreen(repo, prefs, dishes, onEditDish = { edit = Edit.G(it) }, onSetup = { edit = Edit.W }, onTour = { edit = Edit.U(0) }, onFeedback = { edit = Edit.F }, feedbackUnread = feedbackUnread) { analysis } }
            }
        }
    }
}

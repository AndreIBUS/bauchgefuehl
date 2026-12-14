package de.bauchgefuehl.app.ui

import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import de.bauchgefuehl.app.R
import de.bauchgefuehl.app.data.Prefs

/**
 * App-Sperre wie beim Handy: Fingerabdruck, Gesicht oder Geräte-PIN/Muster/Passwort.
 * Gesperrt wird beim Start und wenn die App länger als die eingestellte Zeit im Hintergrund war.
 */
object AppLock {
    const val AUTH = BIOMETRIC_WEAK or DEVICE_CREDENTIAL
    val locked = mutableStateOf(false)
    private var leftAt = 0L
    private var authenticating = false
    private var initialized = false

    fun canUse(a: FragmentActivity) = BiometricManager.from(a).canAuthenticate(AUTH) == BiometricManager.BIOMETRIC_SUCCESS

    fun onCreate(a: FragmentActivity, prefs: Prefs) {
        if (!initialized) { initialized = true; locked.value = prefs.lockOn }
        authenticating = false  // nach Drehen o. Ä. kommt der alte Dialog-Callback nicht mehr an
        applyRecents(a, prefs.lockOn)
    }

    fun onStop() { if (!authenticating) leftAt = SystemClock.elapsedRealtime() }

    fun onStart(prefs: Prefs) {
        if (!prefs.lockOn || authenticating || leftAt == 0L) return
        if (SystemClock.elapsedRealtime() - leftAt >= prefs.lockTimeout * 1000L) locked.value = true
    }

    /** Vorschau in „Zuletzt verwendet“ ausblenden (Android 13+), Screenshots bleiben möglich. */
    fun applyRecents(a: FragmentActivity, on: Boolean) {
        if (Build.VERSION.SDK_INT >= 33) a.setRecentsScreenshotEnabled(!on)
    }

    fun prompt(a: FragmentActivity, title: String = "Bauchgefühl entsperren", onOk: () -> Unit = { locked.value = false }, onFail: (String) -> Unit = {}) {
        if (authenticating) return
        authenticating = true
        val p = BiometricPrompt(a, ContextCompat.getMainExecutor(a), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) { authenticating = false; leftAt = 0L; onOk() }
            override fun onAuthenticationError(code: Int, msg: CharSequence) { authenticating = false; onFail(msg.toString()) }
        })
        p.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle(title)
            .setSubtitle("Fingerabdruck, Gesicht oder Displaysperre").setAllowedAuthenticators(AUTH).build())
    }
}

@Composable
fun LockScreen(a: FragmentActivity) {
    var msg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { AppLock.prompt(a, onFail = { msg = it }) }
    BackHandler { a.finish() }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
        .clickable(MutableInteractionSource(), null) {}, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
            Image(painterResource(R.drawable.ic_launcher_fg), null, Modifier.size(140.dp))
            Text("Bauchgefühl ist gesperrt", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            msg?.let { Muted(it, Modifier.padding(top = 8.dp)) }
            Button(onClick = { msg = null; AppLock.prompt(a, onFail = { msg = it }) }, modifier = Modifier.padding(top = 20.dp)) { Text("Entsperren") }
        }
    }
}

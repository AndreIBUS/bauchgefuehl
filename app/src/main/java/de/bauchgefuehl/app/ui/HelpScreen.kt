package de.bauchgefuehl.app.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Bedienungsanleitung: eine HTML-Seite in den Assets, in der App angezeigt und über Android als PDF druckbar. */
object Help {
    const val URL = "file:///android_asset/hilfe/index.html"
    private var printing: WebView? = null  // hält die WebView, bis der Druckdialog sie übernommen hat

    fun print(a: Activity, web: WebView) {
        val pm = a.getSystemService(Context.PRINT_SERVICE) as PrintManager
        pm.print("Bauchgefühl – Anleitung", web.createPrintDocumentAdapter("Bauchgefuehl-Anleitung"),
            PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
    }

    /** Druckt ohne die Anleitung vorher zu öffnen. */
    @SuppressLint("SetJavaScriptEnabled")
    fun print(a: Activity) {
        val w = WebView(a)
        w.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) { print(a, view); printing = null }
        }
        printing = w
        w.loadUrl(URL)
    }
}

@Composable
fun HelpDialog(onClose: () -> Unit) {
    val activity = LocalContext.current as Activity
    var web by remember { mutableStateOf<WebView?>(null) }
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BackHandler { if (web?.canGoBack() == true) web?.goBack() else onClose() }
        Column(Modifier.fillMaxSize().background(Color.White).windowInsetsPadding(WindowInsets.systemBars)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Schließen", tint = Color.Black) }
                Text("Hilfe", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.Black, modifier = Modifier.weight(1f))
                TextButton(onClick = { web?.let { Help.print(activity, it) } }) { Text("Drucken / PDF", color = Color.Black, fontWeight = FontWeight.SemiBold) }
            }
            HorizontalDivider(color = Color.Black)
            AndroidView(factory = { c -> WebView(c).apply {
                webViewClient = WebViewClient()
                setBackgroundColor(android.graphics.Color.WHITE)
                loadUrl(Help.URL); web = this
            } }, modifier = Modifier.fillMaxSize())
        }
    }
}

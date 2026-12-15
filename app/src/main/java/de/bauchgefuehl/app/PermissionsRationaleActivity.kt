package de.bauchgefuehl.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.bauchgefuehl.app.ui.BauchTheme
import de.bauchgefuehl.app.ui.Header

/** Wird von Health Connect angezeigt, wenn Nutzer wissen wollen, wofür die App ihre Daten nutzt. */
class PermissionsRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            BauchTheme("system") {
                Surface(Modifier.fillMaxSize()) {
                    Column {
                        Header("Datenschutz", "Bauchgefühl und Health Connect")
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Bauchgefühl liest Schritte, Schlaf, Puls, Ruhepuls, Herzfrequenzvariabilität, Sauerstoffsättigung, Atemfrequenz, Körpertemperatur, Training, Gewicht, verbrauchte Kalorien und Perioden (Menstruation) aus Health Connect.")
                            Text("Damit zeigt die App, ob Bewegung, Schlaf und Stress mit deinen Verdauungsbeschwerden zusammenhängen.")
                            Text("Die Daten bleiben auf deinem Gerät. Sie werden nicht hochgeladen, verkauft oder an Dritte weitergegeben. Die App schreibt nichts in Health Connect.")
                            Text("Du kannst die Freigaben jederzeit in Health Connect widerrufen.")
                        }
                    }
                }
            }
        }
    }
}

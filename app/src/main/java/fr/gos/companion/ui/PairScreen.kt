package fr.gos.companion.ui

import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import fr.gos.companion.Link
import fr.gos.companion.readPairCode
import kotlinx.coroutines.launch
import java.io.IOException

private val STEPS = listOf(
    "Sur le PC, ouvrez les préférences de G-OS, page Outils.",
    "Dans « Compagnon Android », choisissez « Afficher le code ».",
    "Scannez ce code avec cet appareil, sur le même Wi-Fi.",
)

@Composable
fun PairScreen(refused: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scan = rememberLauncherForActivityResult(ScanContract()) { result ->
        val text = result.contents ?: return@rememberLauncherForActivityResult
        val code = readPairCode(text)
        if (code == null) {
            error = "Ce code n’est pas celui de G-OS."
            return@rememberLauncherForActivityResult
        }
        busy = true
        scope.launch {
            error = try {
                Link.pair(code, Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME) ?: Build.MODEL)
                null
            } catch (failure: IOException) {
                failure.message
            }
            busy = false
        }
    }
    Box(modifier.fillMaxSize(), Alignment.Center) {
        Card(Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState())) {
            Title("G-OS Compagnon")
            Text(if (refused) "Ce PC n’accepte plus cet appareil. Associez-le de nouveau." else "Associez cet appareil à votre PC.", Modifier.padding(top = 6.dp, bottom = 14.dp), color = Accent)
            STEPS.forEachIndexed { index, step -> Text("${index + 1}. $step", Modifier.padding(vertical = 4.dp)) }
            error?.let { Text(it, Modifier.padding(top = 12.dp), color = Accent) }
            Button({
                error = null
                scan.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setBeepEnabled(false).setOrientationLocked(false).setPrompt("Visez le code affiché sur le PC"))
            }, Modifier.fillMaxWidth().padding(top = 16.dp), enabled = !busy) { Text(if (busy) "Association…" else "Scanner le code") }
        }
    }
}

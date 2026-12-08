package com.example.localdashboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun DomoticzSettingsDialog(
    currentConfig: DomoticzConfig,
    tiles: List<DomoticzTile>,
    onDismiss: () -> Unit,
    onSave: (DomoticzConfig) -> Unit,
    onImportTiles: (List<DomoticzTile>) -> Unit
) {
    val context = LocalContext.current
    var serverUrl by remember { mutableStateOf(currentConfig.serverUrl) }
    var username by remember { mutableStateOf(currentConfig.username) }
    var password by remember { mutableStateOf(currentConfig.password) }
    var timeoutText by remember { mutableStateOf(currentConfig.wakeTimeoutSec.toString()) }
    var pagesText by remember { mutableStateOf(currentConfig.pageNames.joinToString(", ")) }
    var importJsonText by remember { mutableStateOf("") }
    var showBackup by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ustawienia SmartHome") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = serverUrl, onValueChange = { serverUrl = it }, label = { Text("Adres Domoticz (IP:PORT)") })
                OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Login") })
                OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Hasło") })
                OutlinedTextField(value = pagesText, onValueChange = { pagesText = it }, label = { Text("Strony (po przecinku)") })
                OutlinedTextField(value = timeoutText, onValueChange = { timeoutText = it.filter { c -> c.isDigit() } }, label = { Text("Wygaszanie (sekundy)") })
                Text("Lokalne API tabletu: port ${currentConfig.localApiPort} (/wake, /page?n=1, /tts?text=...)", fontSize = 11.sp, color = Color.Gray)

                TextButton(onClick = { showBackup = !showBackup }) {
                    Text(if (showBackup) "Ukryj kopię zapasową" else "Eksport / Import JSON")
                }
                if (showBackup) {
                    Button(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("SmartHome", serializeTilesToJson(tiles)))
                            Toast.makeText(context, "Skopiowano do schowka", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Eksportuj do schowka") }

                    OutlinedTextField(value = importJsonText, onValueChange = { importJsonText = it }, label = { Text("Wklej JSON") }, maxLines = 2)
                    Button(
                        onClick = {
                            val parsed = parseTilesFromJson(importJsonText)
                            if (parsed.isNotEmpty()) onImportTiles(parsed)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Importuj") }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val pages = pagesText.split(",").map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf("Główna") }
                onSave(
                    currentConfig.copy(
                        serverUrl = serverUrl.trimEnd('/'),
                        username = username.trim(),
                        password = password,
                        wakeTimeoutSec = timeoutText.toIntOrNull()?.coerceIn(5, 3600) ?: 30,
                        pageNames = pages
                    )
                )
            }) { Text("Zapisz") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } }
    )
}

package com.example.localdashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun DevicePickerDialog(
    devices: List<DomoticzRawDevice>,
    currentPage: Int,
    connectionError: Boolean,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onSelect: (DomoticzTile) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedDevice by remember { mutableStateOf<DomoticzRawDevice?>(null) }
    var isCustomMediaMode by remember { mutableStateOf(false) }
    var chosenKind by remember { mutableStateOf(DomoticzDeviceKind.TEMP) }
    var customLabel by remember { mutableStateOf("") }
    var extraUrl by remember { mutableStateOf("http://192.168.1.") }
    var spanCols by remember { mutableIntStateOf(1) }

    val filtered = remember(devices, searchQuery) {
        if (searchQuery.isBlank()) devices
        else devices.filter { it.name.contains(searchQuery, true) || it.idx.contains(searchQuery) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (selectedDevice == null && !isCustomMediaMode) "Wybierz z Domoticza (${devices.size})"
                else "Konfiguracja kafelka"
            )
        },
        text = {
            if (!isCustomMediaMode && selectedDevice == null) {
                Column(modifier = Modifier.heightIn(max = 400.dp)) {
                    OutlinedButton(
                        onClick = {
                            isCustomMediaMode = true
                            chosenKind = DomoticzDeviceKind.CAMERA
                            customLabel = "Kamera"
                            spanCols = 2
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Videocam, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Dodaj Kamerę IP / Link HTTP")
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Szukaj...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    if (devices.isEmpty()) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (connectionError) "Brak połączenia z Domoticz." else "Brak urządzeń.")
                            Button(onClick = onRefresh) { Text("Odśwież") }
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(filtered, key = { "${it.isScene}_${it.idx}" }) { dev ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedDevice = dev
                                            chosenKind = dev.suggestedKind
                                            customLabel = dev.name
                                        },
                                    color = Color(0xFF1C1C1C),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            Icon(dev.suggestedKind.icon, null, tint = dev.suggestedKind.color)
                                            Spacer(Modifier.width(8.dp))
                                            Column {
                                                Text(dev.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
                                                Text("IDX: ${dev.idx} • ${dev.type}", color = Color.Gray, fontSize = 11.sp)
                                            }
                                        }
                                        Text(dev.dataPreview, color = Color(0xFF90CAF9), fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = customLabel,
                        onValueChange = { customLabel = it },
                        label = { Text("Nazwa na kafelku") },
                        singleLine = true
                    )
                    if (isCustomMediaMode) {
                        OutlinedTextField(
                            value = extraUrl,
                            onValueChange = { extraUrl = it },
                            label = { Text("URL zdjęcia z kamery / HTTP") }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = chosenKind == DomoticzDeviceKind.CAMERA,
                                onClick = { chosenKind = DomoticzDeviceKind.CAMERA },
                                label = { Text("Kamera IP") }
                            )
                            FilterChip(
                                selected = chosenKind == DomoticzDeviceKind.WEB_LINK,
                                onClick = { chosenKind = DomoticzDeviceKind.WEB_LINK },
                                label = { Text("Akcja HTTP") }
                            )
                        }
                    } else {
                        DomoticzDeviceKind.values()
                            .filter { it != DomoticzDeviceKind.CAMERA && it != DomoticzDeviceKind.WEB_LINK }
                            .chunked(5)
                            .forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    row.forEach { kind ->
                                        IconButton(
                                            onClick = { chosenKind = kind },
                                            modifier = Modifier
                                                .size(36.dp)
                                                .background(if (chosenKind == kind) Color(0xFF333333) else Color.Transparent, CircleShape)
                                        ) {
                                            Icon(kind.icon, null, tint = kind.color)
                                        }
                                    }
                                }
                            }
                        Text("Tryb: ${chosenKind.label}", color = chosenKind.color, fontSize = 12.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Szerokość:", fontSize = 12.sp)
                        FilterChip(selected = spanCols == 1, onClick = { spanCols = 1 }, label = { Text("1x1") })
                        FilterChip(selected = spanCols == 2, onClick = { spanCols = 2 }, label = { Text("2x1") })
                    }
                }
            }
        },
        confirmButton = {
            if (selectedDevice != null || isCustomMediaMode) {
                Button(onClick = {
                    onSelect(
                        DomoticzTile(
                            id = "${System.currentTimeMillis()}_${selectedDevice?.idx ?: "cam"}",
                            page = currentPage,
                            idx = selectedDevice?.idx ?: "",
                            customName = customLabel.trim(),
                            kind = chosenKind,
                            spanCols = spanCols,
                            extraUrl = if (isCustomMediaMode) extraUrl.trim() else ""
                        )
                    )
                }) { Text("Dodaj") }
            }
        },
        dismissButton = {
            TextButton(onClick = {
                if (selectedDevice != null || isCustomMediaMode) {
                    selectedDevice = null
                    isCustomMediaMode = false
                } else onDismiss()
            }) { Text(if (selectedDevice != null || isCustomMediaMode) "Wróć" else "Zamknij") }
        }
    )
}

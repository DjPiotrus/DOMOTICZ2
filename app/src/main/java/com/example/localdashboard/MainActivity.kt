package com.example.localdashboard

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import okhttp3.OkHttpClient
import java.util.Locale
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    private var tts: TextToSpeech? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        tts = TextToSpeech(this) { if (it == TextToSpeech.SUCCESS) tts?.language = Locale("pl", "PL") }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = Color.Black, surface = Color.Black)) {
                ImperiFullDashboard(onSpeak = { text -> tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "imperi_tts") })
            }
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ImperiFullDashboard(onSpeak: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val client = remember { OkHttpClient.Builder().connectTimeout(4, TimeUnit.SECONDS).readTimeout(4, TimeUnit.SECONDS).build() }

    var config by remember { mutableStateOf(loadConfig(context)) }
    var tiles by remember { mutableStateOf(loadTiles(context)) }
    var allDevices by remember { mutableStateOf<List<DomoticzRawDevice>>(emptyList()) }
    var showPickerDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var graphTile by remember { mutableStateOf<DomoticzTile?>(null) }
    var fullscreenCameraTile by remember { mutableStateOf<DomoticzTile?>(null) }
    var tileActionMenu by remember { mutableStateOf<DomoticzTile?>(null) }
    var connectionError by remember { mutableStateOf(false) }
    var lastMotionTimestamp by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var isScreenDimmed by remember { mutableStateOf(false) }
    val debounceJobs = remember { mutableMapOf<String, Job>() }

    val pageCount = config.pageNames.size.coerceAtLeast(1)
    val pagerState = rememberPagerState(pageCount = { pageCount })

    LocalTabletHttpServer(
        port = config.localApiPort,
        pageCount = pageCount,
        onWake = { lastMotionTimestamp = System.currentTimeMillis() },
        onSelectPage = { idx -> pagerState.scrollToPage(idx) },
        onSpeak = onSpeak
    )

    FrontCameraMotionSensor(
        enabled = config.motionWakeEnabled,
        timeoutSec = config.wakeTimeoutSec,
        lastMotionTimestamp = lastMotionTimestamp,
        onMotionDetected = { lastMotionTimestamp = System.currentTimeMillis() },
        onDimStateChanged = { isScreenDimmed = it }
    )

    val cameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            config = config.copy(motionWakeEnabled = true).also { saveConfig(context, it) }
            lastMotionTimestamp = System.currentTimeMillis()
        } else Toast.makeText(context, "Brak uprawnień do kamery", Toast.LENGTH_SHORT).show()
    }

    suspend fun syncWithDomoticz() {
        val resultMap = fetchAllDomoticzJson(client, config)
        if (resultMap != null) {
            connectionError = false
            allDevices = parseRawDevices(resultMap.values.toList())
            tiles = tiles.map { tile ->
                if (tile.kind == DomoticzDeviceKind.CAMERA || tile.kind == DomoticzDeviceKind.WEB_LINK) return@map tile
                val key = if (tile.kind == DomoticzDeviceKind.SCENE) "scene_${tile.idx}" else "dev_${tile.idx}"
                val dev = resultMap[key] ?: resultMap["dev_${tile.idx}"]
                if (dev != null) {
                    val statusStr = dev.optString("Status", "")
                    val active = statusStr.equals("On", true) || statusStr.startsWith("Set Level", true) || statusStr.equals("Open", true)
                    tile.copy(
                        liveName = dev.optString("Name", tile.customName),
                        liveValue = extractDomoticzValue(dev, tile.kind),
                        secondaryValue = if (tile.kind == DomoticzDeviceKind.COMPOSITE && dev.has("Humidity")) "${dev.optInt("Humidity")}%" else "",
                        numericLevel = dev.optInt("Level", 0),
                        setpointValue = extractSetpointDouble(dev, tile.setpointValue),
                        isOn = active
                    )
                } else tile
            }
        } else connectionError = true
    }

    LaunchedEffect(config.serverUrl, config.username, config.password, tiles.size) {
        while (true) { syncWithDomoticz(); delay(5_000L) }
    }

    Scaffold(
        containerColor = Color.Black,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Home, null, tint = if (connectionError) Color(0xFFE53935) else Color(0xFF29B6F6))
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("SmartHome", fontSize = 18.sp, color = Color.White, fontWeight = FontWeight.Medium)
                                Text(config.pageNames.getOrElse(pagerState.currentPage) { "Strona ${pagerState.currentPage + 1}" }, fontSize = 11.sp, color = Color(0xFF90CAF9))
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            if (config.motionWakeEnabled) {
                                config = config.copy(motionWakeEnabled = false).also { saveConfig(context, it) }
                            } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                config = config.copy(motionWakeEnabled = true).also { saveConfig(context, it) }
                                lastMotionTimestamp = System.currentTimeMillis()
                            } else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }) {
                            Icon(if (config.motionWakeEnabled) Icons.Default.Visibility else Icons.Default.VisibilityOff, null, tint = if (config.motionWakeEnabled) Color(0xFF4CAF50) else Color.Gray)
                        }
                        IconButton(onClick = { scope.launch { syncWithDomoticz() } }) { Icon(Icons.Default.Refresh, null, tint = Color.LightGray) }
                        IconButton(onClick = { scope.launch { syncWithDomoticz() }; showPickerDialog = true }) { Icon(Icons.Default.Add, null, tint = Color.White) }
                        IconButton(onClick = { showSettingsDialog = true }) { Icon(Icons.Default.Settings, null, tint = Color.White) }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF111111))
                )
                HorizontalDivider(color = Color(0xFF333333), thickness = 1.dp)
            }
        },
        bottomBar = {
            Row(Modifier.fillMaxWidth().background(Color.Black).padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center) {
                repeat(pageCount) { index ->
                    val sel = pagerState.currentPage == index
                    Box(Modifier.padding(horizontal = 5.dp).size(if (sel) 9.dp else 7.dp).clip(CircleShape).background(if (sel) Color.White else Color(0xFF444444)).clickable { scope.launch { pagerState.animateScrollToPage(index) } })
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { pageIndex ->
                val pageTiles = tiles.filter { it.page == pageIndex }
                if (pageTiles.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(if (connectionError) "Brak połączenia z Domoticz.\nKliknij zębatkę u góry." else "Pusta strona.\nKliknij '+' u góry.", color = Color.Gray, fontSize = 14.sp)
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(pageTiles, key = { it.id }, span = { GridItemSpan(it.spanCols.coerceIn(1, 3)) }) { tile ->
                            ImperiRichTileCard(
                                tile = tile, client = client, config = config,
                                onClick = {
                                    lastMotionTimestamp = System.currentTimeMillis()
                                    scope.launch {
                                        when (tile.kind) {
                                            DomoticzDeviceKind.SWITCH, DomoticzDeviceKind.SCENE -> if (toggleDomoticzDevice(client, config, tile)) { delay(250); syncWithDomoticz() }
                                            DomoticzDeviceKind.CAMERA -> fullscreenCameraTile = tile
                                            DomoticzDeviceKind.WEB_LINK -> if (tile.extraUrl.startsWith("http")) sendSimpleHttpGet(client, tile.extraUrl)
                                            DomoticzDeviceKind.TEMP, DomoticzDeviceKind.HUMIDITY, DomoticzDeviceKind.COMPOSITE, DomoticzDeviceKind.POWER, DomoticzDeviceKind.RAIN -> graphTile = tile
                                            else -> syncWithDomoticz()
                                        }
                                    }
                                },
                                onSetpointChange = { delta ->
                                    lastMotionTimestamp = System.currentTimeMillis()
                                    val newTemp = (((tile.setpointValue + delta) * 10).toInt() / 10.0).coerceIn(5.0, 35.0)
                                    val formatted = String.format(Locale.FRANCE, "%.1f°C", newTemp)
                                    tiles = tiles.map { if (it.id == tile.id) it.copy(setpointValue = newTemp, liveValue = formatted) else it }
                                    debounceJobs[tile.id]?.cancel()
                                    debounceJobs[tile.id] = scope.launch { delay(600L); setDomoticzSetpoint(client, config, tile.idx, newTemp) }
                                },
                                onBlindCommand = { cmd ->
                                    lastMotionTimestamp = System.currentTimeMillis()
                                    scope.launch { sendDomoticzSwitchCmd(client, config, tile.idx, cmd); delay(300); syncWithDomoticz() }
                                },
                                onLevelChange = { lvl ->
                                    lastMotionTimestamp = System.currentTimeMillis()
                                    tiles = tiles.map { if (it.id == tile.id) it.copy(numericLevel = lvl, liveValue = "$lvl%") else it }
                                    debounceJobs[tile.id]?.cancel()
                                    debounceJobs[tile.id] = scope.launch { delay(400L); sendDomoticzLevel(client, config, tile.idx, lvl) }
                                },
                                onLongClick = { tileActionMenu = tile }
                            )
                        }
                    }
                }
            }

            if (config.motionWakeEnabled && isScreenDimmed) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.93f)).clickable { lastMotionTimestamp = System.currentTimeMillis() })
            }
        }

        if (tileActionMenu != null) {
            val target = tileActionMenu!!
            AlertDialog(
                onDismissRequest = { tileActionMenu = null },
                title = { Text(target.customName.ifBlank { target.liveName }) },
                text = {
                    Column {
                        TextButton(onClick = {
                            tiles = tiles.map { if (it.id == target.id) it.copy(spanCols = if (target.spanCols == 1) 2 else 1) else it }.also { saveTiles(context, it) }
                            tileActionMenu = null
                        }) { Text("Zmień szerokość (${target.spanCols}x1)") }
                        if (target.idx.isNotBlank() && target.kind != DomoticzDeviceKind.SCENE) {
                            TextButton(onClick = { graphTile = target; tileActionMenu = null }) { Text("Wykres 24h") }
                        }
                        TextButton(onClick = {
                            tiles = tiles.filter { it.id != target.id }.also { saveTiles(context, it) }
                            tileActionMenu = null
                        }) { Text("Usuń kafelek", color = Color(0xFFE53935)) }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { tileActionMenu = null }) { Text("Zamknij") } }
            )
        }

        graphTile?.let { DomoticzHistoryGraphDialog(it, client, config) { graphTile = null } }
        fullscreenCameraTile?.let { FullscreenCameraDialog(it, client, config) { fullscreenCameraTile = null } }

        if (showPickerDialog) {
            DevicePickerDialog(allDevices, pagerState.currentPage, connectionError, { showPickerDialog = false }, { scope.launch { syncWithDomoticz() } }) { newTile ->
                tiles = (tiles + newTile).also { saveTiles(context, it) }
                showPickerDialog = false
                scope.launch { syncWithDomoticz() }
            }
        }

        if (showSettingsDialog) {
            DomoticzSettingsDialog(config, tiles, { showSettingsDialog = false }, { newCfg ->
                config = newCfg.also { saveConfig(context, it) }
                showSettingsDialog = false
                scope.launch { syncWithDomoticz() }
            }, { imported ->
                tiles = imported.also { saveTiles(context, it) }
                showSettingsDialog = false
                scope.launch { syncWithDomoticz() }
            })
        }
    }
}

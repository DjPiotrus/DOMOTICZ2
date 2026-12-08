package com.example.localdashboard

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

enum class DomoticzDeviceKind(val label: String, val icon: ImageVector, val color: Color) {
    TEMP("Temperatura", Icons.Default.Thermostat, Color(0xFFE53935)),
    HUMIDITY("Wilgotność", Icons.Default.WaterDrop, Color(0xFF29B6F6)),
    COMPOSITE("Łączony 2w1 (T+H)", Icons.Default.DeviceThermostat, Color(0xFFFF7043)),
    THERMOSTAT("Termostat (Setpoint)", Icons.Default.Tune, Color(0xFFFF9800)),
    BLIND("Roleta (Góra/Stop/Dół)", Icons.Default.Blinds, Color(0xFF26A69A)),
    DIMMER("Ściemniacz (0-100%)", Icons.Default.Brightness6, Color(0xFFFFD54F)),
    UV("Słońce / UV", Icons.Default.WbSunny, Color(0xFFFFCA28)),
    RAIN("Deszcz", Icons.Default.Cloud, Color(0xFF90CAF9)),
    POWER("Energia (W)", Icons.Default.Bolt, Color(0xFFFFEE58)),
    SWITCH("Przełącznik", Icons.Default.PowerSettingsNew, Color(0xFF4CAF50)),
    SCENE("Scena / Grupa", Icons.Default.PlayArrow, Color(0xFFAB47BC)),
    CAMERA("Kamera IP (URL)", Icons.Default.Videocam, Color(0xFFEF5350)),
    WEB_LINK("Skrót WWW / URL", Icons.Default.Language, Color(0xFF42A5F5))
}

data class DomoticzConfig(
    val serverUrl: String = "http://192.168.1.50:8080",
    val username: String = "",
    val password: String = "",
    val motionWakeEnabled: Boolean = false,
    val wakeTimeoutSec: Int = 30,
    val localApiPort: Int = 8088,
    val pageNames: List<String> = listOf("Główna", "Parter", "Ogród")
)

data class DomoticzRawDevice(
    val idx: String,
    val name: String,
    val type: String,
    val subType: String,
    val dataPreview: String,
    val isScene: Boolean,
    val suggestedKind: DomoticzDeviceKind
)

data class DomoticzTile(
    val id: String,
    val page: Int,
    val idx: String,
    val customName: String,
    val kind: DomoticzDeviceKind,
    val spanCols: Int = 1,
    val extraUrl: String = "",
    val liveName: String = "",
    val liveValue: String = "--",
    val secondaryValue: String = "",
    val numericLevel: Int = 0,
    val setpointValue: Double = 20.0,
    val isOn: Boolean = false
)

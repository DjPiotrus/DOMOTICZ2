package com.example.localdashboard

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale

fun Request.Builder.addDomoticzAuth(config: DomoticzConfig): Request.Builder {
    if (config.username.isNotBlank()) {
        val creds = "${config.username}:${config.password}"
        val encoded = Base64.encodeToString(creds.toByteArray(), Base64.NO_WRAP)
        header("Authorization", "Basic $encoded")
    }
    return this
}

suspend fun fetchAllDomoticzJson(client: OkHttpClient, config: DomoticzConfig): Map<String, JSONObject>? {
    return withContext(Dispatchers.IO) {
        try {
            val map = mutableMapOf<String, JSONObject>()
            val devUrl = "${config.serverUrl}/json.htm?type=command&param=getdevices&used=true"
            client.newCall(Request.Builder().url(devUrl).addDomoticzAuth(config).build()).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val root = JSONObject(resp.body?.string() ?: return@withContext null)
                val results = root.optJSONArray("result")
                if (results != null) {
                    for (i in 0 until results.length()) {
                        val item = results.getJSONObject(i)
                        item.put("_isScene", false)
                        val idx = item.optString("idx")
                        if (idx.isNotEmpty()) map["dev_$idx"] = item
                    }
                }
            }
            val sceneUrl = "${config.serverUrl}/json.htm?type=command&param=getscenes"
            client.newCall(Request.Builder().url(sceneUrl).addDomoticzAuth(config).build()).execute().use { resp ->
                if (resp.isSuccessful) {
                    val root = JSONObject(resp.body?.string() ?: "{}")
                    val results = root.optJSONArray("result")
                    if (results != null) {
                        for (i in 0 until results.length()) {
                            val item = results.getJSONObject(i)
                            item.put("_isScene", true)
                            val idx = item.optString("idx")
                            if (idx.isNotEmpty()) map["scene_$idx"] = item
                        }
                    }
                }
            }
            map
        } catch (_: Exception) {
            null
        }
    }
}

fun parseRawDevices(items: List<JSONObject>): List<DomoticzRawDevice> {
    return items.map { item ->
        val isScene = item.optBoolean("_isScene", false)
        val type = item.optString("Type", if (isScene) "Scena" else "Urządzenie")
        val subType = item.optString("SubType", "")
        val switchType = item.optString("SwitchType", "")
        val hasTemp = item.has("Temp")
        val hasHum = item.has("Humidity")
        val suggested = when {
            isScene -> DomoticzDeviceKind.SCENE
            type.contains("Thermostat", true) || subType.contains("SetPoint", true) || item.has("SetPoint") -> DomoticzDeviceKind.THERMOSTAT
            switchType.contains("Blind", true) -> DomoticzDeviceKind.BLIND
            switchType.contains("Dimmer", true) -> DomoticzDeviceKind.DIMMER
            hasTemp && hasHum -> DomoticzDeviceKind.COMPOSITE
            hasTemp -> DomoticzDeviceKind.TEMP
            hasHum -> DomoticzDeviceKind.HUMIDITY
            item.has("Rain") -> DomoticzDeviceKind.RAIN
            item.has("UVI") || type.contains("Lux", true) -> DomoticzDeviceKind.UV
            item.has("Usage") || type.contains("Energy", true) -> DomoticzDeviceKind.POWER
            type.contains("Light", true) || type.contains("Switch", true) -> DomoticzDeviceKind.SWITCH
            else -> DomoticzDeviceKind.TEMP
        }
        DomoticzRawDevice(
            idx = item.optString("idx"),
            name = item.optString("Name", "Bez nazwy"),
            type = type,
            subType = subType,
            dataPreview = item.optString("Data", item.optString("Status", "")),
            isScene = isScene,
            suggestedKind = suggested
        )
    }.sortedBy { it.name.lowercase() }
}

fun extractSetpointDouble(dev: JSONObject, fallback: Double): Double {
    if (dev.has("SetPoint")) {
        val sp = dev.optString("SetPoint", "").replace(',', '.').toDoubleOrNull()
        if (sp != null) return sp
    }
    return dev.optString("Data", "").replace("°C", "").trim().replace(',', '.').toDoubleOrNull() ?: fallback
}

fun extractDomoticzValue(dev: JSONObject, kind: DomoticzDeviceKind): String {
    return when (kind) {
        DomoticzDeviceKind.TEMP, DomoticzDeviceKind.COMPOSITE -> if (dev.has("Temp")) "${dev.optDouble("Temp")}°C".replace('.', ',') else dev.optString("Data", "--")
        DomoticzDeviceKind.HUMIDITY -> if (dev.has("Humidity")) "${dev.optInt("Humidity")}%" else dev.optString("Data", "--")
        DomoticzDeviceKind.THERMOSTAT -> String.format(Locale.FRANCE, "%.1f°C", extractSetpointDouble(dev, 20.0))
        DomoticzDeviceKind.RAIN -> if (dev.has("Rain")) "${dev.optDouble("Rain")} mm".replace('.', ',') else dev.optString("Data", "--")
        DomoticzDeviceKind.POWER -> dev.optString("Usage", dev.optString("Data", "--"))
        DomoticzDeviceKind.UV -> dev.optString("UVI", dev.optString("Data", "--"))
        else -> dev.optString("Status", "OFF")
    }
}

suspend fun toggleDomoticzDevice(client: OkHttpClient, config: DomoticzConfig, tile: DomoticzTile): Boolean {
    val param = if (tile.kind == DomoticzDeviceKind.SCENE) "switchscene" else "switchlight"
    return sendSimpleHttpGet(client, "${config.serverUrl}/json.htm?type=command&param=$param&idx=${tile.idx}&switchcmd=Toggle", config)
}

suspend fun sendDomoticzSwitchCmd(client: OkHttpClient, config: DomoticzConfig, idx: String, cmd: String): Boolean {
    return sendSimpleHttpGet(client, "${config.serverUrl}/json.htm?type=command&param=switchlight&idx=$idx&switchcmd=$cmd", config)
}

suspend fun sendDomoticzLevel(client: OkHttpClient, config: DomoticzConfig, idx: String, level: Int): Boolean {
    return sendSimpleHttpGet(client, "${config.serverUrl}/json.htm?type=command&param=switchlight&idx=$idx&switchcmd=Set%20Level&level=$level", config)
}

suspend fun setDomoticzSetpoint(client: OkHttpClient, config: DomoticzConfig, idx: String, setpoint: Double): Boolean {
    val sp = String.format(Locale.US, "%.1f", setpoint)
    return sendSimpleHttpGet(client, "${config.serverUrl}/json.htm?type=command&param=setsetpoint&idx=$idx&setpoint=$sp", config)
}

suspend fun sendSimpleHttpGet(client: OkHttpClient, url: String, config: DomoticzConfig? = null): Boolean {
    return withContext(Dispatchers.IO) {
        try {
            val builder = Request.Builder().url(url)
            if (config != null) builder.addDomoticzAuth(config)
            client.newCall(builder.build()).execute().use { it.isSuccessful }
        } catch (_: Exception) {
            false
        }
    }
}

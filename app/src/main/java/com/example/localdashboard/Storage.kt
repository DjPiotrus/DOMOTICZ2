package com.example.localdashboard

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

fun saveConfig(context: Context, config: DomoticzConfig) {
    context.getSharedPreferences("domoticz_prefs", Context.MODE_PRIVATE).edit()
        .putString("url", config.serverUrl)
        .putString("user", config.username)
        .putString("pass", config.password)
        .putBoolean("motionWake", config.motionWakeEnabled)
        .putInt("wakeTimeout", config.wakeTimeoutSec)
        .putString("pages", JSONArray(config.pageNames).toString())
        .apply()
}

fun loadConfig(context: Context): DomoticzConfig {
    val prefs = context.getSharedPreferences("domoticz_prefs", Context.MODE_PRIVATE)
    val pagesArr = JSONArray(prefs.getString("pages", "[\"Główna\",\"Parter\",\"Ogród\"]"))
    val pages = (0 until pagesArr.length()).map { pagesArr.getString(it) }.ifEmpty { listOf("Główna") }
    return DomoticzConfig(
        serverUrl = prefs.getString("url", "http://192.168.1.50:8080") ?: "http://192.168.1.50:8080",
        username = prefs.getString("user", "") ?: "",
        password = prefs.getString("pass", "") ?: "",
        motionWakeEnabled = prefs.getBoolean("motionWake", false),
        wakeTimeoutSec = prefs.getInt("wakeTimeout", 30),
        pageNames = pages
    )
}

fun serializeTilesToJson(tiles: List<DomoticzTile>): String {
    val arr = JSONArray()
    tiles.forEach {
        arr.put(JSONObject().apply {
            put("id", it.id)
            put("page", it.page)
            put("idx", it.idx)
            put("customName", it.customName)
            put("kind", it.kind.name)
            put("spanCols", it.spanCols)
            put("extraUrl", it.extraUrl)
        })
    }
    return arr.toString()
}

fun parseTilesFromJson(json: String): List<DomoticzTile> {
    return try {
        val arr = JSONArray(json)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            DomoticzTile(
                id = o.optString("id", "${System.currentTimeMillis()}_$i"),
                page = o.optInt("page", 0),
                idx = o.optString("idx", ""),
                customName = o.optString("customName", ""),
                kind = DomoticzDeviceKind.valueOf(o.getString("kind")),
                spanCols = o.optInt("spanCols", 1),
                extraUrl = o.optString("extraUrl", "")
            )
        }
    } catch (_: Exception) {
        emptyList()
    }
}

fun saveTiles(context: Context, tiles: List<DomoticzTile>) {
    context.getSharedPreferences("domoticz_prefs", Context.MODE_PRIVATE)
        .edit().putString("tiles", serializeTilesToJson(tiles)).apply()
}

fun loadTiles(context: Context): List<DomoticzTile> {
    val json = context.getSharedPreferences("domoticz_prefs", Context.MODE_PRIVATE).getString("tiles", null)
        ?: return emptyList()
    return parseTilesFromJson(json)
}

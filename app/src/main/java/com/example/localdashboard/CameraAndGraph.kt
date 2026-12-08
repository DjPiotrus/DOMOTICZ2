package com.example.localdashboard

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

@Composable
fun CameraSnapshotView(
    url: String,
    client: OkHttpClient,
    config: DomoticzConfig,
    refreshMs: Long,
    modifier: Modifier = Modifier
) {
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(url) {
        if (!url.startsWith("http")) return@LaunchedEffect
        while (isActive) {
            val bmp = withContext(Dispatchers.IO) {
                try {
                    val sep = if (url.contains("?")) "&" else "?"
                    val req = Request.Builder()
                        .url("$url${sep}_t=${System.currentTimeMillis()}")
                        .addDomoticzAuth(config)
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            resp.body?.byteStream()?.let { BitmapFactory.decodeStream(it) }
                        } else null
                    }
                } catch (_: Exception) {
                    null
                }
            }
            if (bmp != null) bitmap = bmp
            delay(refreshMs)
        }
    }

    Box(modifier = modifier.background(Color(0xFF161616)), contentAlignment = Alignment.Center) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(Icons.Default.VideocamOff, contentDescription = null, tint = Color.Gray)
        }
    }
}

@Composable
fun FullscreenCameraDialog(
    tile: DomoticzTile,
    client: OkHttpClient,
    config: DomoticzConfig,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tile.customName.ifBlank { "Kamera IP" }) },
        text = {
            CameraSnapshotView(
                url = tile.extraUrl,
                client = client,
                config = config,
                refreshMs = 500L,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Zamknij") } }
    )
}

@Composable
fun DomoticzHistoryGraphDialog(
    tile: DomoticzTile,
    client: OkHttpClient,
    config: DomoticzConfig,
    onDismiss: () -> Unit
) {
    var points by remember { mutableStateOf<List<Float>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(tile.idx) {
        val sensorParam = when (tile.kind) {
            DomoticzDeviceKind.POWER -> "counter"
            DomoticzDeviceKind.RAIN -> "rain"
            else -> "temp"
        }
        points = withContext(Dispatchers.IO) {
            try {
                val url = "${config.serverUrl}/json.htm?type=command&param=graph&sensor=$sensorParam&idx=${tile.idx}&range=day"
                client.newCall(Request.Builder().url(url).addDomoticzAuth(config).build()).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext emptyList()
                    val arr = JSONObject(resp.body?.string() ?: "{}").optJSONArray("result") ?: return@withContext emptyList()
                    (0 until arr.length()).mapNotNull { i ->
                        val o = arr.getJSONObject(i)
                        when {
                            tile.kind == DomoticzDeviceKind.HUMIDITY && o.has("hu") -> o.optDouble("hu").toFloat()
                            o.has("te") -> o.optDouble("te").toFloat()
                            o.has("v") -> o.optDouble("v").toFloat()
                            o.has("mm") -> o.optDouble("mm").toFloat()
                            else -> null
                        }
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
        loading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Wykres 24h: ${tile.customName.ifBlank { tile.liveName }}") },
        text = {
            if (loading) {
                Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (points.size < 2) {
                Text("Brak danych historycznych w Domoticzu.")
            } else {
                val minVal = points.min()
                val maxVal = points.max()
                Column {
                    Text("Min: $minVal  |  Max: $maxVal", fontSize = 12.sp, color = Color.LightGray)
                    Spacer(Modifier.height(8.dp))
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .background(Color(0xFF141414), RoundedCornerShape(8.dp))
                            .padding(8.dp)
                    ) {
                        val span = (maxVal - minVal).takeIf { it > 0f } ?: 1f
                        val stepX = size.width / (points.size - 1)
                        val path = Path()
                        points.forEachIndexed { idx, value ->
                            val x = idx * stepX
                            val y = size.height - ((value - minVal) / span) * size.height
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path, color = tile.kind.color, style = Stroke(width = 3.dp.toPx()))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Zamknij") } }
    )
}

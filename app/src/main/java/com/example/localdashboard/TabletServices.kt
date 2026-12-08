package com.example.localdashboard

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.util.Size
import android.view.WindowManager
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ServerSocket
import java.net.URLDecoder
import java.util.concurrent.Executors
import kotlin.math.abs

@Composable
fun LocalTabletHttpServer(
    port: Int,
    pageCount: Int,
    onWake: () -> Unit,
    onSelectPage: suspend (Int) -> Unit,
    onSpeak: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    DisposableEffect(port, pageCount) {
        val job = scope.launch(Dispatchers.IO) {
            var serverSocket: ServerSocket? = null
            try {
                serverSocket = ServerSocket(port)
                while (isActive) {
                    val socket = serverSocket.accept()
                    launch {
                        try {
                            val reqLine = BufferedReader(InputStreamReader(socket.getInputStream())).readLine() ?: ""
                            val path = reqLine.split(" ").getOrNull(1) ?: "/"
                            withContext(Dispatchers.Main) {
                                when {
                                    path.startsWith("/wake") -> onWake()
                                    path.startsWith("/page") -> {
                                        val n = path.substringAfter("n=", "1").substringBefore("&").toIntOrNull()
                                        if (n != null && n in 1..pageCount) {
                                            onWake()
                                            onSelectPage(n - 1)
                                        }
                                    }
                                    path.startsWith("/tts") -> {
                                        val decoded = URLDecoder.decode(path.substringAfter("text=", "").substringBefore("&"), "UTF-8")
                                        if (decoded.isNotBlank()) {
                                            onWake()
                                            onSpeak(decoded)
                                        }
                                    }
                                }
                            }
                            socket.getOutputStream().apply {
                                write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\n\r\n{\"status\":\"OK\"}".toByteArray())
                                flush()
                            }
                            socket.close()
                        } catch (_: Exception) {}
                    }
                }
            } catch (_: Exception) {
            } finally {
                try { serverSocket?.close() } catch (_: Exception) {}
            }
        }
        onDispose { job.cancel() }
    }
}

@Composable
fun FrontCameraMotionSensor(
    enabled: Boolean,
    timeoutSec: Int,
    lastMotionTimestamp: Long,
    onMotionDetected: () -> Unit,
    onDimStateChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    var isDimmed by remember { mutableStateOf(false) }

    DisposableEffect(enabled) {
        if (!enabled) {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.window?.attributes?.let { it.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE; activity.window.attributes = it }
            isDimmed = false
            onDimStateChanged(false)
            return@DisposableEffect onDispose {}
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            return@DisposableEffect onDispose {}
        }

        val executor = Executors.newSingleThreadExecutor()
        val providerFuture = ProcessCameraProvider.getInstance(context)
        var prevFrame: ByteArray? = null

        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                val analyzer = ImageAnalysis.Builder().setTargetResolution(Size(160, 120)).setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                analyzer.setAnalyzer(executor) { img ->
                    val buf = img.planes[0].buffer
                    val data = ByteArray(buf.remaining()).also { buf.get(it) }
                    val prev = prevFrame
                    if (prev != null && prev.size == data.size) {
                        var diffCount = 0
                        for (i in data.indices step 8) {
                            if (abs((data[i].toInt() and 0xFF) - (prev[i].toInt() and 0xFF)) > 35) diffCount++
                        }
                        if (diffCount > (data.size / 8) * 0.04) onMotionDetected()
                    }
                    prevFrame = data
                    img.close()
                }
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_FRONT_CAMERA, analyzer)
            } catch (_: Exception) {}
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            try { providerFuture.get().unbindAll() } catch (_: Exception) {}
            executor.shutdown()
        }
    }

    LaunchedEffect(enabled, timeoutSec, lastMotionTimestamp) {
        if (!enabled) return@LaunchedEffect
        while (true) {
            val elapsed = (System.currentTimeMillis() - lastMotionTimestamp) / 1000L
            activity?.window?.let { win ->
                val lp = win.attributes
                if (elapsed < timeoutSec) {
                    if (isDimmed || lp.screenBrightness != 1.0f) {
                        win.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        lp.screenBrightness = 1.0f
                        win.attributes = lp
                        isDimmed = false
                        onDimStateChanged(false)
                    }
                } else if (!isDimmed) {
                    lp.screenBrightness = 0.01f
                    win.attributes = lp
                    win.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    isDimmed = true
                    onDimStateChanged(true)
                }
            }
            delay(500L)
        }
    }
}

package com.example.localdashboard

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import okhttp3.OkHttpClient

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ImperiRichTileCard(
    tile: DomoticzTile,
    client: OkHttpClient,
    config: DomoticzConfig,
    onClick: () -> Unit,
    onSetpointChange: (Double) -> Unit,
    onBlindCommand: (String) -> Unit,
    onLevelChange: (Int) -> Unit,
    onLongClick: () -> Unit
) {
    val displayTitle = tile.customName.ifBlank { tile.liveName.ifBlank { "IDX ${tile.idx}" } }
    val isSwitch = tile.kind == DomoticzDeviceKind.SWITCH || tile.kind == DomoticzDeviceKind.SCENE
    val tileHeight = if (tile.kind == DomoticzDeviceKind.CAMERA) 160.dp else 118.dp
    val iconTint = if (isSwitch) (if (tile.isOn) Color(0xFF4CAF50) else Color(0xFF616161)) else tile.kind.color

    Surface(
        modifier = Modifier
            .height(tileHeight)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        color = Color(0xFF0A0A0A),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                isSwitch && tile.isOn -> Color(0xFF4CAF50)
                tile.kind == DomoticzDeviceKind.THERMOSTAT -> Color(0xFFFF9800)
                else -> Color(0xFF424242)
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = displayTitle,
                color = Color(0xFFD0D0D0),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            when (tile.kind) {
                DomoticzDeviceKind.CAMERA -> CameraSnapshotView(
                    url = tile.extraUrl,
                    client = client,
                    config = config,
                    refreshMs = 1500L,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 4.dp)
                        .clip(RoundedCornerShape(6.dp))
                )
                DomoticzDeviceKind.COMPOSITE -> Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Icon(tile.kind.icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(30.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(tile.liveValue, color = Color.White, fontSize = 16.sp)
                        if (tile.secondaryValue.isNotEmpty()) {
                            Text(tile.secondaryValue, color = Color(0xFF29B6F6), fontSize = 14.sp)
                        }
                    }
                }
                DomoticzDeviceKind.THERMOSTAT -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Icon(tile.kind.icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(26.dp))
                        Text(tile.liveValue, color = Color.White, fontSize = 17.sp)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MiniTileButton("-", Modifier.weight(1f)) { onSetpointChange(-0.5) }
                        MiniTileButton("+", Modifier.weight(1f)) { onSetpointChange(0.5) }
                    }
                }
                DomoticzDeviceKind.BLIND -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Icon(tile.kind.icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(26.dp))
                        Text(tile.liveValue, color = Color.White, fontSize = 14.sp, maxLines = 1)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        MiniTileButton("▲", Modifier.weight(1f)) { onBlindCommand("Off") }
                        MiniTileButton("■", Modifier.weight(1f)) { onBlindCommand("Stop") }
                        MiniTileButton("▼", Modifier.weight(1f)) { onBlindCommand("On") }
                    }
                }
                DomoticzDeviceKind.DIMMER -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Icon(tile.kind.icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(24.dp))
                        Text("${tile.numericLevel}%", color = Color.White, fontSize = 15.sp)
                    }
                    Slider(
                        value = tile.numericLevel.toFloat().coerceIn(0f, 100f),
                        onValueChange = { onLevelChange(it.toInt()) },
                        valueRange = 0f..100f,
                        modifier = Modifier.height(24.dp)
                    )
                }
                else -> Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Icon(tile.kind.icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(34.dp))
                    Text(
                        text = tile.liveValue,
                        color = Color.White,
                        fontSize = if (tile.liveValue.length > 6) 14.sp else 17.sp,
                        maxLines = 2
                    )
                }
            }
        }
    }
}

@Composable
fun MiniTileButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier
            .height(26.dp)
            .clickable { onClick() },
        color = Color(0xFF1F1F1F),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, Color(0xFF424242))
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

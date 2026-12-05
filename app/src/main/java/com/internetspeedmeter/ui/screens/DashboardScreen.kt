package com.internetspeedmeter.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.internetspeedmeter.data.DailyUsage
import com.internetspeedmeter.data.SpeedSnapshot
import com.internetspeedmeter.data.SpeedUnit
import com.internetspeedmeter.ui.theme.DownloadColor
import com.internetspeedmeter.ui.theme.MobileColor
import com.internetspeedmeter.ui.theme.UploadColor
import com.internetspeedmeter.ui.theme.WifiColor
import com.internetspeedmeter.util.Formatters

@Composable
fun DashboardScreen(
    liveSpeed: SpeedSnapshot,
    history: List<SpeedSnapshot>,
    todayUsage: DailyUsage?,
    isServiceRunning: Boolean,
    speedUnit: SpeedUnit,
    onToggleService: () -> Unit,
    onToggleUnit: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Network Status + Unit Toggle Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = liveSpeed.connectionType,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = liveSpeed.networkLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(onClick = onToggleUnit) {
                Icon(Icons.Default.SwapHoriz, contentDescription = null)
                Spacer(Modifier.padding(horizontal = 3.dp))
                Text(if (speedUnit == SpeedUnit.BYTES_PER_SEC) "KB/s" else "Mbps")
            }
        }

        // Main Total Speed Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "LIVE TOTAL SPEED",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = Formatters.formatSpeed(liveSpeed.totalBytesPerSec, speedUnit),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    SpeedStatPill(
                        label = "Download",
                        value = Formatters.formatSpeed(liveSpeed.downloadBytesPerSec, speedUnit),
                        color = DownloadColor,
                        isDownload = true
                    )
                    SpeedStatPill(
                        label = "Upload",
                        value = Formatters.formatSpeed(liveSpeed.uploadBytesPerSec, speedUnit),
                        color = UploadColor,
                        isDownload = false
                    )
                }
            }
        }

        // Live Speed Graph
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Live Traffic (Last 30s)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(12.dp))
                LiveSpeedChart(
                    history = history,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("● Download", color = DownloadColor, style = MaterialTheme.typography.labelMedium)
                    Text("● Upload", color = UploadColor, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // Status Bar Notification Toggle
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isServiceRunning) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "Status Bar Speed Meter",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (isServiceRunning) "Showing live speed in notification bar" else "Paused",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = isServiceRunning,
                    onCheckedChange = { onToggleService() }
                )
            }
        }

        // Today's Quick Usage Summary
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Today's Data Usage",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Wi-Fi", color = WifiColor, style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = Formatters.formatBytes(todayUsage?.wifiBytes ?: 0L),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column {
                        Text("Mobile", color = MobileColor, style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = Formatters.formatBytes(todayUsage?.mobileBytes ?: 0L),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Total", style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = Formatters.formatBytes(todayUsage?.totalBytes ?: 0L),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedStatPill(
    label: String,
    value: String,
    color: Color,
    isDownload: Boolean
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(
            imageVector = if (isDownload) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward,
            contentDescription = label,
            tint = color
        )
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = color)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun LiveSpeedChart(
    history: List<SpeedSnapshot>,
    modifier: Modifier = Modifier
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Subtle horizontal grid lines
        for (i in 0..3) {
            val y = h * i / 3f
            drawLine(gridColor.copy(alpha = 0.4f), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
        }

        if (history.size < 2) return@Canvas

        val maxVal = history.maxOf { maxOf(it.downloadBytesPerSec, it.uploadBytesPerSec) }
            .coerceAtLeast(10 * 1024L)
            .toFloat()

        val stepX = w / (history.size - 1).coerceAtLeast(1)

        fun buildPath(selector: (SpeedSnapshot) -> Long): Path {
            val path = Path()
            history.forEachIndexed { idx, snap ->
                val x = idx * stepX
                val y = h - (selector(snap).toFloat() / maxVal) * (h * 0.9f)
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            return path
        }

        drawPath(
            path = buildPath { it.downloadBytesPerSec },
            color = DownloadColor,
            style = Stroke(width = 5f, cap = StrokeCap.Round)
        )
        drawPath(
            path = buildPath { it.uploadBytesPerSec },
            color = UploadColor,
            style = Stroke(width = 5f, cap = StrokeCap.Round)
        )
    }
}

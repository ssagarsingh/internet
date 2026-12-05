package com.internetspeedmeter.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.internetspeedmeter.data.SpeedTestRecord
import com.internetspeedmeter.data.SpeedTestState
import com.internetspeedmeter.ui.theme.DownloadColor
import com.internetspeedmeter.ui.theme.UploadColor
import java.util.Locale

@Composable
fun SpeedTestScreen(
    state: SpeedTestState,
    history: List<SpeedTestRecord>,
    onStartTest: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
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
                    text = state.phase,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(12.dp))
                if (state.isRunning) {
                    LinearProgressIndicator(
                        progress = { state.progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(16.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    MetricBox(
                        label = "Download",
                        value = state.downloadMbps?.let { String.format(Locale.US, "%.1f Mbps", it) } ?: "--",
                        accent = DownloadColor
                    )
                    MetricBox(
                        label = "Upload",
                        value = state.uploadMbps?.let { String.format(Locale.US, "%.1f Mbps", it) } ?: "--",
                        accent = UploadColor
                    )
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    MetricBox(
                        label = "Ping",
                        value = state.pingMs?.let { String.format(Locale.US, "%.0f ms", it) } ?: "--",
                        accent = MaterialTheme.colorScheme.primary
                    )
                    MetricBox(
                        label = "Jitter",
                        value = state.jitterMs?.let { String.format(Locale.US, "%.1f ms", it) } ?: "--",
                        accent = MaterialTheme.colorScheme.secondary
                    )
                }

                state.error?.let { err ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = onStartTest,
                    enabled = !state.isRunning,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (state.isRunning) "Testing..." else "Start Speed Test")
                }
            }
        }

        Text(
            text = "Recent Tests",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )

        if (history.isEmpty()) {
            Text(
                text = "Run a test to see your history here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(history) { item ->
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(item.networkType, fontWeight = FontWeight.SemiBold)
                                Text(
                                    item.timestampLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    "↓ ${String.format(Locale.US, "%.1f", item.downloadMbps)} Mbps",
                                    color = DownloadColor,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "↑ ${String.format(Locale.US, "%.1f", item.uploadMbps)} Mbps",
                                    color = UploadColor,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "${String.format(Locale.US, "%.0f", item.pingMs)} ms",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricBox(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = accent)
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}

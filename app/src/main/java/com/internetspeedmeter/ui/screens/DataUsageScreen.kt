package com.internetspeedmeter.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.internetspeedmeter.data.DailyUsage
import com.internetspeedmeter.ui.theme.MobileColor
import com.internetspeedmeter.ui.theme.WifiColor
import com.internetspeedmeter.util.Formatters

@Composable
fun DataUsageScreen(
    dailyUsage: List<DailyUsage>,
    hasUsagePermission: Boolean,
    onRequestUsagePermission: () -> Unit
) {
    if (!hasUsagePermission) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Grant Usage Access to view 30-day Wi-Fi and Mobile data history.",
                style = MaterialTheme.typography.bodyLarge
            )
            Spacer(Modifier.height(12.dp))
            Button(onClick = onRequestUsagePermission) {
                Text("Open Usage Access Settings")
            }
        }
        return
    }

    val totalWifi = dailyUsage.sumOf { it.wifiBytes }
    val totalMobile = dailyUsage.sumOf { it.mobileBytes }

    Column(modifier = Modifier.fillMaxSize()) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("30-Day Wi-Fi", color = WifiColor, style = MaterialTheme.typography.labelMedium)
                    Text(Formatters.formatBytes(totalWifi), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Column {
                    Text("30-Day Mobile", color = MobileColor, style = MaterialTheme.typography.labelMedium)
                    Text(Formatters.formatBytes(totalMobile), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Combined", style = MaterialTheme.typography.labelMedium)
                    Text(Formatters.formatBytes(totalWifi + totalMobile), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(dailyUsage) { day ->
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(day.dateLabel, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text(
                                "Wi-Fi ${Formatters.formatBytes(day.wifiBytes)}",
                                color = WifiColor,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                "Mobile ${Formatters.formatBytes(day.mobileBytes)}",
                                color = MobileColor,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}

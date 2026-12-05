package com.internetspeedmeter.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.internetspeedmeter.data.AppSortOrder
import com.internetspeedmeter.data.AppTrafficInfo
import com.internetspeedmeter.data.NetworkFilter
import com.internetspeedmeter.data.SpeedUnit
import com.internetspeedmeter.data.TimeRange
import com.internetspeedmeter.ui.theme.DownloadColor
import com.internetspeedmeter.ui.theme.UploadColor
import com.internetspeedmeter.util.Formatters

@Composable
fun PerAppUsageScreen(
    apps: List<AppTrafficInfo>,
    hasUsagePermission: Boolean,
    networkFilter: NetworkFilter,
    timeRange: TimeRange,
    sortOrder: AppSortOrder,
    activeOnly: Boolean,
    searchQuery: String,
    speedUnit: SpeedUnit,
    onRequestUsagePermission: () -> Unit,
    onNetworkFilterChange: (NetworkFilter) -> Unit,
    onTimeRangeChange: (TimeRange) -> Unit,
    onSortOrderChange: (AppSortOrder) -> Unit,
    onActiveOnlyChange: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (!hasUsagePermission) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Usage Access Required",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Grant Usage Access in Android Settings to view every app's data transfer and upload/download activity.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = onRequestUsagePermission) {
                        Text("Open Usage Access Settings")
                    }
                }
            }
        }

        // Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            placeholder = { Text("Search apps...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp)
        )

        // Filter Chips Row 1: Active Now + Network Type
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = activeOnly,
                    onClick = { onActiveOnlyChange(!activeOnly) },
                    label = { Text("Active Now") }
                )
            }
            items(NetworkFilter.entries) { filter ->
                FilterChip(
                    selected = networkFilter == filter,
                    onClick = { onNetworkFilterChange(filter) },
                    label = { Text(filter.label) }
                )
            }
        }

        // Filter Chips Row 2: Time Range + Sort Order
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(TimeRange.entries) { range ->
                FilterChip(
                    selected = timeRange == range,
                    onClick = { onTimeRangeChange(range) },
                    label = { Text(range.label) }
                )
            }
            items(AppSortOrder.entries) { order ->
                FilterChip(
                    selected = sortOrder == order,
                    onClick = { onSortOrderChange(order) },
                    label = { Text("Sort: ${order.label}") }
                )
            }
        }

        if (apps.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (activeOnly) "No apps actively transferring right now" else "No app traffic data found",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(apps, key = { it.uid }) { app ->
                    AppTrafficRow(app = app, speedUnit = speedUnit)
                }
            }
        }
    }
}

@Composable
private fun AppTrafficRow(
    app: AppTrafficInfo,
    speedUnit: SpeedUnit
) {
    val iconBitmap = remember(app.packageName) {
        runCatching { app.icon?.toBitmap(width = 96, height = 96)?.asImageBitmap() }.getOrNull()
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap,
                    contentDescription = app.appName,
                    modifier = Modifier.size(42.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "↓ ${Formatters.formatSpeed(app.currentDownloadBytesPerSec, speedUnit)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = DownloadColor,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "↑ ${Formatters.formatSpeed(app.currentUploadBytesPerSec, speedUnit)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = UploadColor,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = Formatters.formatBytes(app.totalBytes),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "↓ ${Formatters.formatBytes(app.totalDownloadBytes)}  ↑ ${Formatters.formatBytes(app.totalUploadBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

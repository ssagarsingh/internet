package com.internetspeedmeter

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.internetspeedmeter.service.SpeedMonitorService
import com.internetspeedmeter.ui.SpeedViewModel
import com.internetspeedmeter.ui.screens.DashboardScreen
import com.internetspeedmeter.ui.screens.DataUsageScreen
import com.internetspeedmeter.ui.screens.PerAppUsageScreen
import com.internetspeedmeter.ui.screens.SpeedTestScreen
import com.internetspeedmeter.ui.theme.AppThemeMode
import com.internetspeedmeter.ui.theme.InternetSpeedMeterTheme
import com.internetspeedmeter.ui.theme.ThemePreferences

class MainActivity : ComponentActivity() {
    private val viewModel: SpeedViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            var themeMode by remember { mutableStateOf(ThemePreferences.getThemeMode(context)) }
            InternetSpeedMeterTheme(themeMode = themeMode) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    InternetSpeedMeterApp(
                        viewModel = viewModel,
                        themeMode = themeMode,
                        onThemeModeChange = { newMode ->
                            themeMode = newMode
                            ThemePreferences.setThemeMode(context, newMode)
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InternetSpeedMeterApp(
    viewModel: SpeedViewModel,
    themeMode: AppThemeMode,
    onThemeModeChange: (AppThemeMode) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var selectedTab by remember { mutableIntStateOf(0) }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            SpeedMonitorService.start(context)
            viewModel.setServiceRunning(true)
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                SpeedMonitorService.start(context)
                viewModel.setServiceRunning(true)
            } else {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            SpeedMonitorService.start(context)
            viewModel.setServiceRunning(true)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val snapshot by viewModel.currentSpeed.collectAsState()
    val speedHistory by viewModel.speedHistory.collectAsState()
    val isServiceRunning by viewModel.isServiceRunning.collectAsState()
    val hasUsagePermission by viewModel.hasUsagePermission.collectAsState()
    val appUsages by viewModel.appUsages.collectAsState()
    val isLoadingApps by viewModel.isLoadingApps.collectAsState()
    val networkFilter by viewModel.networkFilter.collectAsState()
    val timeRange by viewModel.timeRange.collectAsState()
    val sortOrder by viewModel.sortOrder.collectAsState()
    val activeOnly by viewModel.activeOnly.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val speedUnit by viewModel.speedUnit.collectAsState()
    val dailyUsage by viewModel.dailyUsage.collectAsState()
    val speedTestState by viewModel.speedTestState.collectAsState()
    val speedTestHistory by viewModel.speedTestHistory.collectAsState()

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Speed, contentDescription = null) },
                    label = { Text("Dashboard") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Apps, contentDescription = null) },
                    label = { Text("Apps") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.NetworkCheck, contentDescription = null) },
                    label = { Text("Test") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.DataUsage, contentDescription = null) },
                    label = { Text("Daily") }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AppearanceSelectorBar(
                selectedMode = themeMode,
                onModeSelected = onThemeModeChange
            )

            when (selectedTab) {
                0 -> DashboardScreen(
                    snapshot = snapshot,
                    history = speedHistory,
                    isServiceRunning = isServiceRunning,
                    onToggleService = {
                        if (isServiceRunning) {
                            SpeedMonitorService.stop(context)
                            viewModel.setServiceRunning(false)
                        } else {
                            SpeedMonitorService.start(context)
                            viewModel.setServiceRunning(true)
                        }
                    },
                    onOpenTestTab = { selectedTab = 2 }
                )
                1 -> PerAppUsageScreen(
                    apps = appUsages,
                    hasUsagePermission = hasUsagePermission,
                    networkFilter = networkFilter,
                    timeRange = timeRange,
                    sortOrder = sortOrder,
                    activeOnly = activeOnly,
                    searchQuery = searchQuery,
                    speedUnit = speedUnit,
                    onRequestUsagePermission = {
                        context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    },
                    onNetworkFilterChange = viewModel::setNetworkFilter,
                    onTimeRangeChange = viewModel::setTimeRange,
                    onSortOrderChange = viewModel::setSortOrder,
                    onActiveOnlyChange = viewModel::setActiveOnly,
                    onSearchQueryChange = viewModel::setSearchQuery
                )
                2 -> SpeedTestScreen(
                    state = speedTestState,
                    history = speedTestHistory,
                    onStartTest = viewModel::startSpeedTest
                )
                3 -> DataUsageScreen(
                    dailyUsage = dailyUsage,
                    hasUsagePermission = hasUsagePermission,
                    onRequestUsagePermission = {
                        context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    }
                )
            }
        }
    }
}

@Composable
private fun AppearanceSelectorBar(
    selectedMode: AppThemeMode,
    onModeSelected: (AppThemeMode) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AppThemeMode.entries.forEach { mode ->
                val isSelected = mode == selectedMode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                        )
                        .clickable { onModeSelected(mode) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

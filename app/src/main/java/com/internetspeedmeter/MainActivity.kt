package com.internetspeedmeter

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.internetspeedmeter.ui.SpeedViewModel
import com.internetspeedmeter.ui.screens.DashboardScreen
import com.internetspeedmeter.ui.screens.DataUsageScreen
import com.internetspeedmeter.ui.screens.PerAppUsageScreen
import com.internetspeedmeter.ui.screens.SpeedTestScreen
import com.internetspeedmeter.ui.theme.InternetSpeedMeterTheme

class MainActivity : ComponentActivity() {

    private val viewModel: SpeedViewModel by viewModels()

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
            // User can still toggle the status bar service from Dashboard.
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            InternetSpeedMeterTheme {
                InternetSpeedMeterApp(
                    viewModel = viewModel,
                    onOpenUsageSettings = {
                        startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissionState()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InternetSpeedMeterApp(
    viewModel: SpeedViewModel,
    onOpenUsageSettings: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    val liveSpeed by viewModel.liveSpeed.collectAsState()
    val speedHistory by viewModel.speedHistory.collectAsState()
    val isServiceRunning by viewModel.isServiceRunning.collectAsState()
    val speedUnit by viewModel.speedUnit.collectAsState()
    val hasUsagePermission by viewModel.hasUsagePermission.collectAsState()
    val apps by viewModel.filteredAppTraffic.collectAsState()
    val networkFilter by viewModel.networkFilter.collectAsState()
    val timeRange by viewModel.timeRange.collectAsState()
    val sortOrder by viewModel.sortOrder.collectAsState()
    val activeOnly by viewModel.activeOnly.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val dailyUsage by viewModel.dailyUsage.collectAsState()
    val speedTestState by viewModel.speedTestState.collectAsState()
    val speedTestHistory by viewModel.speedTestHistory.collectAsState()

    val titles = listOf("Live Speed", "All Apps", "Speed Test", "Data Usage")

    Scaffold(
        topBar = {
            TopAppBar(title = { Text(titles[selectedTab]) })
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Speed, contentDescription = "Live") },
                    label = { Text("Live") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Apps, contentDescription = "Apps") },
                    label = { Text("Apps") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.NetworkCheck, contentDescription = "Test") },
                    label = { Text("Test") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.DataUsage, contentDescription = "Usage") },
                    label = { Text("Usage") }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (selectedTab) {
                0 -> DashboardScreen(
                    liveSpeed = liveSpeed,
                    history = speedHistory,
                    todayUsage = dailyUsage.firstOrNull(),
                    isServiceRunning = isServiceRunning,
                    speedUnit = speedUnit,
                    onToggleService = viewModel::toggleStatusBarService,
                    onToggleUnit = viewModel::toggleSpeedUnit
                )
                1 -> PerAppUsageScreen(
                    apps = apps,
                    hasUsagePermission = hasUsagePermission,
                    networkFilter = networkFilter,
                    timeRange = timeRange,
                    sortOrder = sortOrder,
                    activeOnly = activeOnly,
                    searchQuery = searchQuery,
                    speedUnit = speedUnit,
                    onRequestUsagePermission = onOpenUsageSettings,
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
                    onRequestUsagePermission = onOpenUsageSettings
                )
            }
        }
    }
}

package com.internetspeedmeter

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
            val darkTheme = when (themeMode) {
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }
            InternetSpeedMeterTheme(darkTheme = darkTheme) {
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
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            SpeedMonitorService.start(context)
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
            } else {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            SpeedMonitorService.start(context)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshUsagePermission(hasUsageStatsPermission(context))
                viewModel.refreshAllUsage()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val liveSpeed by viewModel.liveSpeed.collectAsState()
    val speedHistory by viewModel.speedHistory.collectAsState()
    val speedUnit by viewModel.speedUnit.collectAsState()
    val isMonitoring by viewModel.isMonitoring.collectAsState()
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
            TopAppBar(
                title = { Text(titles[selectedTab]) },
                actions = {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            AppThemeMode.entries.forEach { mode ->
                                val selected = themeMode == mode
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable { onThemeModeChange(mode) }
                                ) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            )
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
                    selectedUnit = speedUnit,
                    isMonitoring = isMonitoring,
                    hasUsagePermission = hasUsagePermission,
                    onToggleUnit = { viewModel.toggleSpeedUnit() },
                    onToggleMonitoring = {
                        if (isMonitoring) {
                            SpeedMonitorService.stop(context)
                        } else {
                            SpeedMonitorService.start(context)
                        }
                    },
                    onOpenUsageAccess = {
                        context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    }
                )
                1 -> PerAppUsageScreen(
                    apps = apps,
                    hasUsagePermission = hasUsagePermission,
                    networkFilter = networkFilter,
                    timeRange = timeRange,
                    sortOrder = sortOrder,
                    activeOnly = activeOnly,
                    searchQuery = searchQuery,
                    onNetworkFilterChange = viewModel::setNetworkFilter,
                    onTimeRangeChange = viewModel::setTimeRange,
                    onSortOrderChange = viewModel::setSortOrder,
                    onActiveOnlyChange = viewModel::setActiveOnly,
                    onSearchQueryChange = viewModel::setSearchQuery,
                    onOpenUsageAccess = {
                        context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    },
                    onRefresh = { viewModel.refreshAllUsage() }
                )
                2 -> SpeedTestScreen(
                    state = speedTestState,
                    history = speedTestHistory,
                    onStartTest = { viewModel.runSpeedTest() }
                )
                3 -> DataUsageScreen(
                    dailyUsage = dailyUsage,
                    hasUsagePermission = hasUsagePermission,
                    onOpenUsageAccess = {
                        context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    }
                )
            }
        }
    }
}

private fun hasUsageStatsPermission(context: Context): Boolean {
    val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    val mode = appOps.unsafeCheckOpNoThrow(
        AppOpsManager.OPSTR_GET_USAGE_STATS,
        Process.myUid(),
        context.packageName
    )
    return mode == AppOpsManager.MODE_ALLOWED
}

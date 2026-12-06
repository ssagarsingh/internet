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
import androidx.compose.material.icons.filled.AppShortcut
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
            InternetSpeedMeterTheme(themeMode = themeMode) {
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

private enum class NavTab(val label: String) {
    DASHBOARD("Dashboard"),
    SPEED_TEST("Speed Test"),
    DATA_USAGE("Data Usage"),
    APP_USAGE("Apps")
}

@Composable
fun InternetSpeedMeterApp(
    viewModel: SpeedViewModel,
    themeMode: AppThemeMode,
    onThemeModeChange: (AppThemeMode) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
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
                viewModel.refreshPermissionState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavTab.entries.forEachIndexed { index, tab ->
                    val icon = when (tab) {
                        NavTab.DASHBOARD -> Icons.Default.Speed
                        NavTab.SPEED_TEST -> Icons.Default.NetworkCheck
                        NavTab.DATA_USAGE -> Icons.Default.DataUsage
                        NavTab.APP_USAGE -> Icons.Default.AppShortcut
                    }
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Icon(icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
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
            Box(modifier = Modifier.weight(1f)) {
                when (NavTab.entries[selectedTab]) {
                    NavTab.DASHBOARD -> DashboardScreen(
                        uiState = uiState,
                        onToggleService = {
                            if (uiState.isServiceRunning) {
                                SpeedMonitorService.stop(context)
                            } else {
                                SpeedMonitorService.start(context)
                            }
                        },
                        onResetToday = { viewModel.resetTodayUsage() }
                    )

                    NavTab.SPEED_TEST -> SpeedTestScreen(
                        speedTestState = uiState.speedTestState,
                        onStartTest = { viewModel.startSpeedTest() }
                    )

                    NavTab.DATA_USAGE -> DataUsageScreen(
                        dailyUsage = uiState.dailyUsage,
                        hasUsagePermission = uiState.hasUsagePermission,
                        onGrantPermission = {
                            context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                        }
                    )

                    NavTab.APP_USAGE -> PerAppUsageScreen(
                        appUsages = uiState.appUsages,
                        hasUsagePermission = uiState.hasUsagePermission,
                        isLoading = uiState.isLoadingAppUsage,
                        onGrantPermission = {
                            context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                        },
                        onRefresh = { viewModel.refreshAppUsage() }
                    )
                }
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
                    contentAlignment = androidx.compose.ui.Alignment.Center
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

package com.internetspeedmeter.ui

import android.app.Application
import android.net.TrafficStats
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.internetspeedmeter.data.AppSortOrder
import com.internetspeedmeter.data.AppTrafficInfo
import com.internetspeedmeter.data.DailyUsage
import com.internetspeedmeter.data.NetworkFilter
import com.internetspeedmeter.data.NetworkMonitorRepository
import com.internetspeedmeter.data.SpeedSnapshot
import com.internetspeedmeter.data.SpeedTestRecord
import com.internetspeedmeter.data.SpeedTestState
import com.internetspeedmeter.data.SpeedUnit
import com.internetspeedmeter.data.TimeRange
import com.internetspeedmeter.service.SpeedMonitorService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class SpeedViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = NetworkMonitorRepository(application.applicationContext)

    private val _liveSpeed = MutableStateFlow(SpeedSnapshot())
    val liveSpeed: StateFlow<SpeedSnapshot> = _liveSpeed.asStateFlow()

    private val _speedHistory = MutableStateFlow<List<SpeedSnapshot>>(emptyList())
    val speedHistory: StateFlow<List<SpeedSnapshot>> = _speedHistory.asStateFlow()

    val isServiceRunning: StateFlow<Boolean> = SpeedMonitorService.isRunning
    val speedUnit: StateFlow<SpeedUnit> = SpeedMonitorService.speedUnit

    private val _hasUsagePermission = MutableStateFlow(repository.hasUsageAccessPermission())
    val hasUsagePermission: StateFlow<Boolean> = _hasUsagePermission.asStateFlow()

    // Per-App Traffic Screen state
    private val _rawAppTraffic = MutableStateFlow<List<AppTrafficInfo>>(emptyList())
    private val _networkFilter = MutableStateFlow(NetworkFilter.ALL)
    val networkFilter: StateFlow<NetworkFilter> = _networkFilter.asStateFlow()

    private val _timeRange = MutableStateFlow(TimeRange.TODAY)
    val timeRange: StateFlow<TimeRange> = _timeRange.asStateFlow()

    private val _sortOrder = MutableStateFlow(AppSortOrder.LIVE_SPEED)
    val sortOrder: StateFlow<AppSortOrder> = _sortOrder.asStateFlow()

    private val _activeOnly = MutableStateFlow(false)
    val activeOnly: StateFlow<Boolean> = _activeOnly.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val filteredAppTraffic: StateFlow<List<AppTrafficInfo>> = combine(
        _rawAppTraffic,
        _sortOrder,
        _activeOnly,
        _searchQuery
    ) { list, sort, onlyActive, query ->
        list
            .filter { app ->
                (!onlyActive || app.isActiveNow) &&
                    (query.isBlank() ||
                        app.appName.contains(query, ignoreCase = true) ||
                        app.packageName.contains(query, ignoreCase = true))
            }
            .let { filtered ->
                when (sort) {
                    AppSortOrder.LIVE_SPEED -> filtered.sortedWith(
                        compareByDescending<AppTrafficInfo> { it.currentTotalBytesPerSec }
                            .thenByDescending { it.totalBytes }
                    )
                    AppSortOrder.TOTAL_DATA -> filtered.sortedByDescending { it.totalBytes }
                    AppSortOrder.NAME -> filtered.sortedBy { it.appName.lowercase() }
                }
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Daily Usage state
    private val _dailyUsage = MutableStateFlow<List<DailyUsage>>(emptyList())
    val dailyUsage: StateFlow<List<DailyUsage>> = _dailyUsage.asStateFlow()

    // Speed Test state
    private val _speedTestState = MutableStateFlow(SpeedTestState())
    val speedTestState: StateFlow<SpeedTestState> = _speedTestState.asStateFlow()

    private val _speedTestHistory = MutableStateFlow<List<SpeedTestRecord>>(emptyList())
    val speedTestHistory: StateFlow<List<SpeedTestRecord>> = _speedTestHistory.asStateFlow()

    init {
        startForegroundSpeedCollector()
        startPerAppPolling()
        refreshDailyUsage()
    }

    fun refreshPermissionState() {
        val granted = repository.hasUsageAccessPermission()
        _hasUsagePermission.value = granted
        if (granted) {
            refreshPerAppOnce()
            refreshDailyUsage()
        }
    }

    fun toggleStatusBarService() {
        val ctx = getApplication<Application>().applicationContext
        if (SpeedMonitorService.isRunning.value) {
            SpeedMonitorService.stop(ctx)
        } else {
            SpeedMonitorService.start(ctx)
        }
    }

    fun toggleSpeedUnit() {
        val next = if (speedUnit.value == SpeedUnit.BYTES_PER_SEC) {
            SpeedUnit.BITS_PER_SEC
        } else {
            SpeedUnit.BYTES_PER_SEC
        }
        SpeedMonitorService.setSpeedUnit(next)
    }

    fun setNetworkFilter(filter: NetworkFilter) {
        _networkFilter.value = filter
        refreshPerAppOnce()
    }

    fun setTimeRange(range: TimeRange) {
        _timeRange.value = range
        refreshPerAppOnce()
    }

    fun setSortOrder(order: AppSortOrder) {
        _sortOrder.value = order
    }

    fun setActiveOnly(enabled: Boolean) {
        _activeOnly.value = enabled
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun refreshDailyUsage() {
        viewModelScope.launch {
            _dailyUsage.value = repository.getDailyUsage(30)
        }
    }

    fun startSpeedTest() {
        if (_speedTestState.value.isRunning) return
        viewModelScope.launch {
            try {
                val record = repository.runSpeedTest { progressState ->
                    _speedTestState.value = progressState
                }
                _speedTestHistory.value = listOf(record) + _speedTestHistory.value
            } catch (e: Exception) {
                _speedTestState.value = SpeedTestState(
                    isRunning = false,
                    phase = "Failed",
                    error = e.localizedMessage ?: "Network error during speed test"
                )
            }
        }
    }

    private fun startForegroundSpeedCollector() {
        viewModelScope.launch {
            var lastRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
            var lastTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)

            while (isActive) {
                delay(1000L)
                val snapshot = if (SpeedMonitorService.isRunning.value) {
                    SpeedMonitorService.latestSpeed.value
                } else {
                    val curRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
                    val curTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
                    val down = (curRx - lastRx).coerceAtLeast(0L)
                    val up = (curTx - lastTx).coerceAtLeast(0L)
                    lastRx = curRx
                    lastTx = curTx
                    val (connType, label) = repository.getActiveNetworkInfo()
                    SpeedSnapshot(down, up, connType, label)
                }
                _liveSpeed.value = snapshot
                _speedHistory.value = (_speedHistory.value + snapshot).takeLast(30)
            }
        }
    }

    private fun startPerAppPolling() {
        viewModelScope.launch {
            while (isActive) {
                _rawAppTraffic.value = repository.getPerAppTraffic(
                    networkFilter = _networkFilter.value,
                    timeRange = _timeRange.value
                )
                delay(2000L)
            }
        }
    }

    private fun refreshPerAppOnce() {
        viewModelScope.launch {
            _rawAppTraffic.value = repository.getPerAppTraffic(
                networkFilter = _networkFilter.value,
                timeRange = _timeRange.value
            )
        }
    }
}

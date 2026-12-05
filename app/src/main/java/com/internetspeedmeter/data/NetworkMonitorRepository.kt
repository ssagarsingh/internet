package com.internetspeedmeter.data

import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.Build
import android.os.Process
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class NetworkMonitorRepository(private val context: Context) {

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val networkStatsManager =
        context.getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager

    private val packageManager: PackageManager = context.packageManager

    // Cache previous per-UID byte samples to compute current download/upload speed deltas.
    private data class UidByteSample(
        val rxBytes: Long,
        val txBytes: Long,
        val elapsedMs: Long
    )

    private val previousUidSamples = mutableMapOf<Int, UidByteSample>()

    fun hasUsageAccessPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun getActiveNetworkInfo(): Pair<String, String> {
        val network = connectivityManager.activeNetwork ?: return "Offline" to "No active network"
        val caps = connectivityManager.getNetworkCapabilities(network)
            ?: return "Offline" to "No active network"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi" to "Connected via Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data" to "Connected via Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet" to "Connected via Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN" to "Connected via VPN"
            else -> "Online" to "Active connection"
        }
    }

    suspend fun getPerAppTraffic(
        networkFilter: NetworkFilter,
        timeRange: TimeRange
    ): List<AppTrafficInfo> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val elapsedNow = SystemClock.elapsedRealtime()
        val startTime = getStartTimeForRange(timeRange)

        // Aggregate total RX/TX per UID across the selected time range using NetworkStatsManager.
        val uidTotals = mutableMapOf<Int, Pair<Long, Long>>()
        if (hasUsageAccessPermission()) {
            if (networkFilter == NetworkFilter.ALL || networkFilter == NetworkFilter.WIFI) {
                accumulateNetworkStats(
                    networkType = ConnectivityManager.TYPE_WIFI,
                    startTime = startTime,
                    endTime = now,
                    target = uidTotals
                )
            }
            if (networkFilter == NetworkFilter.ALL || networkFilter == NetworkFilter.MOBILE) {
                accumulateNetworkStats(
                    networkType = ConnectivityManager.TYPE_MOBILE,
                    startTime = startTime,
                    endTime = now,
                    target = uidTotals
                )
            }
        }

        // Also pull recent (last 2 minutes) stats for current-speed estimation when TrafficStats is restricted.
        val recentUidTotals = mutableMapOf<Int, Pair<Long, Long>>()
        if (hasUsageAccessPermission()) {
            val recentStart = now - 2 * 60 * 1000L
            if (networkFilter == NetworkFilter.ALL || networkFilter == NetworkFilter.WIFI) {
                accumulateNetworkStats(ConnectivityManager.TYPE_WIFI, recentStart, now, recentUidTotals)
            }
            if (networkFilter == NetworkFilter.ALL || networkFilter == NetworkFilter.MOBILE) {
                accumulateNetworkStats(ConnectivityManager.TYPE_MOBILE, recentStart, now, recentUidTotals)
            }
        }

        val installedApps = packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
            .distinctBy { it.uid }

        installedApps.mapNotNull { appInfo ->
            val uid = appInfo.uid
            val appName = runCatching {
                packageManager.getApplicationLabel(appInfo).toString()
            }.getOrDefault(appInfo.packageName)

            val icon = runCatching {
                packageManager.getApplicationIcon(appInfo)
            }.getOrNull()

            // Try TrafficStats first for instantaneous per-UID bytes (works for own UID & older Android).
            val tsRx = TrafficStats.getUidRxBytes(uid)
            val tsTx = TrafficStats.getUidTxBytes(uid)
            val (totalRx, totalTx) = uidTotals[uid] ?: (0L to 0L)

            val currentSampleRx: Long
            val currentSampleTx: Long
            if (tsRx >= 0L && tsTx >= 0L) {
                currentSampleRx = tsRx
                currentSampleTx = tsTx
            } else {
                val (recentRx, recentTx) = recentUidTotals[uid] ?: (0L to 0L)
                currentSampleRx = totalRx + recentRx
                currentSampleTx = totalTx + recentTx
            }

            val prev = previousUidSamples[uid]
            var currentDownBps = 0L
            var currentUpBps = 0L

            if (prev != null && elapsedNow > prev.elapsedMs) {
                val dtSec = (elapsedNow - prev.elapsedMs) / 1000.0
                if (dtSec > 0.2) {
                    val dRx = (currentSampleRx - prev.rxBytes).coerceAtLeast(0L)
                    val dTx = (currentSampleTx - prev.txBytes).coerceAtLeast(0L)
                    currentDownBps = (dRx / dtSec).toLong()
                    currentUpBps = (dTx / dtSec).toLong()
                }
            }
            previousUidSamples[uid] = UidByteSample(currentSampleRx, currentSampleTx, elapsedNow)

            val effectiveTotalRx = if (totalRx > 0L) totalRx else tsRx.coerceAtLeast(0L)
            val effectiveTotalTx = if (totalTx > 0L) totalTx else tsTx.coerceAtLeast(0L)

            // Keep user-facing apps or any app with observed network activity.
            val isLaunchable = packageManager.getLaunchIntentForPackage(appInfo.packageName) != null
            if (!isLaunchable && effectiveTotalRx == 0L && effectiveTotalTx == 0L && currentDownBps == 0L && currentUpBps == 0L) {
                return@mapNotNull null
            }

            AppTrafficInfo(
                uid = uid,
                packageName = appInfo.packageName,
                appName = appName,
                icon = icon,
                currentDownloadBytesPerSec = currentDownBps,
                currentUploadBytesPerSec = currentUpBps,
                totalDownloadBytes = effectiveTotalRx,
                totalUploadBytes = effectiveTotalTx
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun accumulateNetworkStats(
        networkType: Int,
        startTime: Long,
        endTime: Long,
        target: MutableMap<Int, Pair<Long, Long>>
    ) {
        try {
            val stats = networkStatsManager.querySummary(networkType, null, startTime, endTime)
            val bucket = NetworkStats.Bucket()
            while (stats.hasNextBucket()) {
                stats.getNextBucket(bucket)
                val uid = bucket.uid
                val prev = target[uid] ?: (0L to 0L)
                target[uid] = (prev.first + bucket.rxBytes) to (prev.second + bucket.txBytes)
            }
            stats.close()
        } catch (_: SecurityException) {
            // Usage access not granted yet.
        } catch (_: Exception) {
            // Ignore device-specific stats errors.
        }
    }

    @Suppress("DEPRECATION")
    suspend fun getDailyUsage(days: Int = 30): List<DailyUsage> = withContext(Dispatchers.IO) {
        if (!hasUsageAccessPermission()) return@withContext emptyList()

        val result = mutableListOf<DailyUsage>()
        val formatter = SimpleDateFormat("MMM dd", Locale.getDefault())
        val cal = Calendar.getInstance()

        for (offset in 0 until days) {
            val endCal = (cal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, -offset)
                if (offset > 0) {
                    set(Calendar.HOUR_OF_DAY, 23)
                    set(Calendar.MINUTE, 59)
                    set(Calendar.SECOND, 59)
                    set(Calendar.MILLISECOND, 999)
                }
            }
            val startCal = (endCal.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            val wifiBytes = queryDeviceTotal(
                ConnectivityManager.TYPE_WIFI,
                startCal.timeInMillis,
                endCal.timeInMillis
            )
            val mobileBytes = queryDeviceTotal(
                ConnectivityManager.TYPE_MOBILE,
                startCal.timeInMillis,
                endCal.timeInMillis
            )

            val label = when (offset) {
                0 -> "Today"
                1 -> "Yesterday"
                else -> formatter.format(Date(startCal.timeInMillis))
            }
            result.add(DailyUsage(label, wifiBytes, mobileBytes))
        }
        result
    }

    @Suppress("DEPRECATION")
    private fun queryDeviceTotal(networkType: Int, startMs: Long, endMs: Long): Long {
        return try {
            val bucket = networkStatsManager.querySummaryForDevice(networkType, null, startMs, endMs)
            bucket.rxBytes + bucket.txBytes
        } catch (_: Exception) {
            0L
        }
    }

    private fun getStartTimeForRange(range: TimeRange): Long {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (range.days > 1) {
                add(Calendar.DAY_OF_YEAR, -(range.days - 1))
            }
        }
        return cal.timeInMillis
    }

    suspend fun runSpeedTest(
        onProgress: (SpeedTestState) -> Unit
    ): SpeedTestRecord = withContext(Dispatchers.IO) {
        val (networkType, _) = getActiveNetworkInfo()

        // 1. Ping & Jitter (5 small requests)
        onProgress(SpeedTestState(isRunning = true, phase = "Measuring Ping...", progress = 0.1f))
        val latencies = mutableListOf<Double>()
        repeat(5) { idx ->
            val startNs = System.nanoTime()
            val conn = (URL("https://speed.cloudflare.com/__down?bytes=0").openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                requestMethod = "GET"
            }
            try {
                conn.inputStream.use { it.read() }
                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
                latencies.add(elapsedMs)
            } finally {
                conn.disconnect()
            }
            onProgress(
                SpeedTestState(
                    isRunning = true,
                    phase = "Measuring Ping...",
                    progress = 0.1f + (idx + 1) * 0.03f,
                    pingMs = latencies.average()
                )
            )
        }
        val avgPing = latencies.average()
        val jitter = if (latencies.size > 1) {
            latencies.zipWithNext { a, b -> abs(a - b) }.average()
        } else 0.0

        // 2. Download Speed (10 MB test payload)
        onProgress(
            SpeedTestState(
                isRunning = true,
                phase = "Testing Download...",
                progress = 0.3f,
                pingMs = avgPing,
                jitterMs = jitter
            )
        )
        val downloadTargetBytes = 10 * 1024 * 1024L
        var downloaded = 0L
        val dlStartNs = System.nanoTime()
        val dlConn = (URL("https://speed.cloudflare.com/__down?bytes=$downloadTargetBytes").openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000
            readTimeout = 15000
            requestMethod = "GET"
        }
        try {
            val buffer = ByteArray(32 * 1024)
            dlConn.inputStream.use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    downloaded += read
                    val elapsedSec = ((System.nanoTime() - dlStartNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                    val currentMbps = (downloaded * 8.0) / (elapsedSec * 1_000_000.0)
                    val frac = (downloaded.toFloat() / downloadTargetBytes.toFloat()).coerceIn(0f, 1f)
                    onProgress(
                        SpeedTestState(
                            isRunning = true,
                            phase = "Testing Download...",
                            progress = 0.3f + frac * 0.35f,
                            pingMs = avgPing,
                            jitterMs = jitter,
                            downloadMbps = currentMbps
                        )
                    )
                }
            }
        } finally {
            dlConn.disconnect()
        }
        val dlElapsedSec = ((System.nanoTime() - dlStartNs) / 1_000_000_000.0).coerceAtLeast(0.05)
        val finalDownloadMbps = (downloaded * 8.0) / (dlElapsedSec * 1_000_000.0)

        // 3. Upload Speed (3 MB payload)
        onProgress(
            SpeedTestState(
                isRunning = true,
                phase = "Testing Upload...",
                progress = 0.68f,
                pingMs = avgPing,
                jitterMs = jitter,
                downloadMbps = finalDownloadMbps
            )
        )
        val uploadTargetBytes = 3 * 1024 * 1024
        val chunk = ByteArray(32 * 1024) { 0x5A }
        var uploaded = 0L
        val ulStartNs = System.nanoTime()
        val ulConn = (URL("https://speed.cloudflare.com/__up").openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000
            readTimeout = 15000
            requestMethod = "POST"
            doOutput = true
            setFixedLengthStreamingMode(uploadTargetBytes)
            setRequestProperty("Content-Type", "application/octet-stream")
        }
        try {
            ulConn.outputStream.use { out: OutputStream ->
                while (uploaded < uploadTargetBytes) {
                    val toWrite = minOf(chunk.size.toLong(), uploadTargetBytes - uploaded).toInt()
                    out.write(chunk, 0, toWrite)
                    uploaded += toWrite
                    val elapsedSec = ((System.nanoTime() - ulStartNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                    val currentMbps = (uploaded * 8.0) / (elapsedSec * 1_000_000.0)
                    val frac = (uploaded.toFloat() / uploadTargetBytes.toFloat()).coerceIn(0f, 1f)
                    onProgress(
                        SpeedTestState(
                            isRunning = true,
                            phase = "Testing Upload...",
                            progress = 0.68f + frac * 0.30f,
                            pingMs = avgPing,
                            jitterMs = jitter,
                            downloadMbps = finalDownloadMbps,
                            uploadMbps = currentMbps
                        )
                    )
                }
                out.flush()
            }
            ulConn.responseCode
        } finally {
            ulConn.disconnect()
        }
        val ulElapsedSec = ((System.nanoTime() - ulStartNs) / 1_000_000_000.0).coerceAtLeast(0.05)
        val finalUploadMbps = (uploaded * 8.0) / (ulElapsedSec * 1_000_000.0)

        onProgress(
            SpeedTestState(
                isRunning = false,
                phase = "Completed",
                progress = 1f,
                pingMs = avgPing,
                jitterMs = jitter,
                downloadMbps = finalDownloadMbps,
                uploadMbps = finalUploadMbps
            )
        )

        val timeLabel = SimpleDateFormat("HH:mm, MMM dd", Locale.getDefault()).format(Date())
        SpeedTestRecord(
            timestampLabel = timeLabel,
            networkType = networkType,
            pingMs = avgPing,
            downloadMbps = finalDownloadMbps,
            uploadMbps = finalUploadMbps
        )
    }
}

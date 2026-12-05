package com.internetspeedmeter.data

import android.graphics.drawable.Drawable

enum class SpeedUnit(val label: String) {
    BYTES_PER_SEC("KB/s / MB/s"),
    BITS_PER_SEC("Kbps / Mbps")
}

enum class NetworkFilter(val label: String) {
    ALL("All"),
    WIFI("Wi-Fi"),
    MOBILE("Mobile")
}

enum class TimeRange(val label: String, val days: Int) {
    TODAY("Today", 1),
    WEEK("7 Days", 7),
    MONTH("30 Days", 30)
}

enum class AppSortOrder(val label: String) {
    LIVE_SPEED("Live Speed"),
    TOTAL_DATA("Total Data"),
    NAME("Name")
}

data class SpeedSnapshot(
    val downloadBytesPerSec: Long = 0L,
    val uploadBytesPerSec: Long = 0L,
    val connectionType: String = "Offline",
    val networkLabel: String = "No active network",
    val timestampMs: Long = System.currentTimeMillis()
) {
    val totalBytesPerSec: Long get() = downloadBytesPerSec + uploadBytesPerSec
}

data class AppTrafficInfo(
    val uid: Int,
    val packageName: String,
    val appName: String,
    val icon: Drawable?,
    val currentDownloadBytesPerSec: Long,
    val currentUploadBytesPerSec: Long,
    val totalDownloadBytes: Long,
    val totalUploadBytes: Long
) {
    val currentTotalBytesPerSec: Long
        get() = currentDownloadBytesPerSec + currentUploadBytesPerSec

    val totalBytes: Long
        get() = totalDownloadBytes + totalUploadBytes

    val isActiveNow: Boolean
        get() = currentTotalBytesPerSec > 0L
}

data class DailyUsage(
    val dateLabel: String,
    val wifiBytes: Long,
    val mobileBytes: Long
) {
    val totalBytes: Long get() = wifiBytes + mobileBytes
}

data class SpeedTestState(
    val isRunning: Boolean = false,
    val phase: String = "Ready",
    val progress: Float = 0f,
    val pingMs: Double? = null,
    val jitterMs: Double? = null,
    val downloadMbps: Double? = null,
    val uploadMbps: Double? = null,
    val error: String? = null
)

data class SpeedTestRecord(
    val timestampLabel: String,
    val networkType: String,
    val pingMs: Double,
    val downloadMbps: Double,
    val uploadMbps: Double
)

package com.internetspeedmeter.util

import com.internetspeedmeter.data.SpeedUnit
import java.util.Locale

object Formatters {

    fun formatSpeed(bytesPerSec: Long, unit: SpeedUnit): String {
        val safe = bytesPerSec.coerceAtLeast(0L)
        return when (unit) {
            SpeedUnit.BYTES_PER_SEC -> when {
                safe < 1024L -> "$safe B/s"
                safe < 1024L * 1024L -> String.format(Locale.US, "%.1f KB/s", safe / 1024.0)
                else -> String.format(Locale.US, "%.2f MB/s", safe / (1024.0 * 1024.0))
            }
            SpeedUnit.BITS_PER_SEC -> {
                val bits = safe * 8.0
                when {
                    bits < 1000.0 -> String.format(Locale.US, "%.0f bps", bits)
                    bits < 1_000_000.0 -> String.format(Locale.US, "%.1f Kbps", bits / 1000.0)
                    else -> String.format(Locale.US, "%.2f Mbps", bits / 1_000_000.0)
                }
            }
        }
    }

    fun formatCompactStatusSpeed(bytesPerSec: Long, unit: SpeedUnit): Pair<String, String> {
        val safe = bytesPerSec.coerceAtLeast(0L)
        return when (unit) {
            SpeedUnit.BYTES_PER_SEC -> when {
                safe < 1024L -> safe.toString() to "B/s"
                safe < 1024L * 1024L -> String.format(Locale.US, "%.0f", safe / 1024.0) to "KB/s"
                else -> String.format(Locale.US, "%.1f", safe / (1024.0 * 1024.0)) to "MB/s"
            }
            SpeedUnit.BITS_PER_SEC -> {
                val bits = safe * 8.0
                when {
                    bits < 1000.0 -> String.format(Locale.US, "%.0f", bits) to "bps"
                    bits < 1_000_000.0 -> String.format(Locale.US, "%.0f", bits / 1000.0) to "Kbps"
                    else -> String.format(Locale.US, "%.1f", bits / 1_000_000.0) to "Mbps"
                }
            }
        }
    }

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe < 1024L -> "$safe B"
            safe < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", safe / 1024.0)
            safe < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
        }
    }
}

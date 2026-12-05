package com.internetspeedmeter.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.TrafficStats
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.IconCompat
import com.internetspeedmeter.MainActivity
import com.internetspeedmeter.data.NetworkMonitorRepository
import com.internetspeedmeter.data.SpeedSnapshot
import com.internetspeedmeter.data.SpeedUnit
import com.internetspeedmeter.util.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class SpeedMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var repository: NetworkMonitorRepository
    private lateinit var notificationManager: NotificationManager
    private var monitorJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        repository = NetworkMonitorRepository(applicationContext)
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        _isRunning.value = true
        startForeground(NOTIFICATION_ID, buildNotification(_latestSpeed.value))
        startSamplingLoop()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        monitorJob?.cancel()
        _isRunning.value = false
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startSamplingLoop() {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            var lastRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
            var lastTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
            var lastTime = System.currentTimeMillis()

            while (isActive) {
                delay(1000L)
                val now = System.currentTimeMillis()
                val currentRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
                val currentTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
                val elapsedMs = (now - lastTime).coerceAtLeast(1L)

                val rxDelta = (currentRx - lastRx).coerceAtLeast(0L)
                val txDelta = (currentTx - lastTx).coerceAtLeast(0L)

                val downBytesPerSec = (rxDelta * 1000L) / elapsedMs
                val upBytesPerSec = (txDelta * 1000L) / elapsedMs

                lastRx = currentRx
                lastTx = currentTx
                lastTime = now

                val (connType, networkLabel) = repository.getActiveNetworkInfo()
                val snapshot = SpeedSnapshot(
                    downloadBytesPerSec = downBytesPerSec,
                    uploadBytesPerSec = upBytesPerSec,
                    connectionType = connType,
                    networkLabel = networkLabel
                )
                _latestSpeed.value = snapshot
                notificationManager.notify(NOTIFICATION_ID, buildNotification(snapshot))
            }
        }
    }

    private fun buildNotification(snapshot: SpeedSnapshot): Notification {
        val unit = _speedUnit.value
        val (valueStr, unitStr) = Formatters.formatCompactStatusSpeed(snapshot.totalBytesPerSec, unit)
        val downFormatted = Formatters.formatSpeed(snapshot.downloadBytesPerSec, unit)
        val upFormatted = Formatters.formatSpeed(snapshot.uploadBytesPerSec, unit)
        val totalFormatted = Formatters.formatSpeed(snapshot.totalBytesPerSec, unit)

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, SpeedMonitorService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val icon = createSpeedBitmapIcon(valueStr, unitStr)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(icon)
            .setContentTitle("${snapshot.connectionType.label}: $totalFormatted")
            .setContentText("↓ $downFormatted  •  ↑ $upFormatted")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPendingIntent)
            .addAction(0, "Stop", stopPendingIntent)
            .build()
    }

    private fun createSpeedBitmapIcon(value: String, unit: String): IconCompat {
        val size = 96
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = when {
                value.length >= 5 -> 42f
                value.length == 4 -> 48f
                else -> 58f
            }
        }
        while (valuePaint.measureText(value) > size - 4f && valuePaint.textSize > 28f) {
            valuePaint.textSize -= 2f
        }

        val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 30f
        }
        while (unitPaint.measureText(unit) > size - 4f && unitPaint.textSize > 20f) {
            unitPaint.textSize -= 2f
        }

        canvas.drawText(value, size / 2f, 52f, valuePaint)
        canvas.drawText(unit, size / 2f, 88f, unitPaint)

        return IconCompat.createWithBitmap(bitmap)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Internet Speed Monitor",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Displays real-time internet speed in the status bar"
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "internet_speed_meter_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_STOP = "com.internetspeedmeter.action.STOP"

        private val _latestSpeed = MutableStateFlow(SpeedSnapshot())
        val latestSpeed: StateFlow<SpeedSnapshot> = _latestSpeed.asStateFlow()

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _speedUnit = MutableStateFlow(SpeedUnit.BYTES_PER_SEC)
        val speedUnit: StateFlow<SpeedUnit> = _speedUnit.asStateFlow()

        fun setSpeedUnit(unit: SpeedUnit) {
            _speedUnit.value = unit
        }

        fun start(context: Context) {
            val intent = Intent(context, SpeedMonitorService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, SpeedMonitorService::class.java)
            context.stopService(intent)
        }
    }
}

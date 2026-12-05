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
        startForeground(NOTIFICATION_ID, buildNotification(SpeedSnapshot()))
        startSamplingLoop()
        return START_STICKY
    }

    private fun startSamplingLoop() {
        serviceScope.launch {
            var lastRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
            var lastTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)

            while (isActive) {
                delay(1000L)
                val currentRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
                val currentTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)

                val downBps = (currentRx - lastRx).coerceAtLeast(0L)
                val upBps = (currentTx - lastTx).coerceAtLeast(0L)
                lastRx = currentRx
                lastTx = currentTx

                val (connType, networkLabel) = repository.getActiveNetworkInfo()
                val snapshot = SpeedSnapshot(
                    downloadBytesPerSec = downBps,
                    uploadBytesPerSec = upBps,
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
        val downText = Formatters.formatSpeed(snapshot.downloadBytesPerSec, unit)
        val upText = Formatters.formatSpeed(snapshot.uploadBytesPerSec, unit)
        val totalText = Formatters.formatSpeed(snapshot.totalBytesPerSec, unit)

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, SpeedMonitorService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val (valueStr, unitStr) = Formatters.formatCompactStatusSpeed(snapshot.totalBytesPerSec, unit)
        val statusIcon = createSpeedBitmapIcon(valueStr, unitStr)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(statusIcon)
            .setContentTitle("${snapshot.connectionType}  •  $totalText")
            .setContentText("↓ $downText   ↑ $upText")
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Stop", stopIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createSpeedBitmapIcon(value: String, unit: String): IconCompat {
        val size = 96
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = if (value.length >= 4) 36f else 44f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        canvas.drawText(value, size / 2f, 48f, valuePaint)
        canvas.drawText(unit, size / 2f, 82f, unitPaint)
        return IconCompat.createWithBitmap(bitmap)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Live Internet Speed",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows live download and upload speeds in the status bar"
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        _isRunning.value = false
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "internet_speed_meter_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_STOP = "com.internetspeedmeter.ACTION_STOP"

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
            val intent = Intent(context, SpeedMonitorService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}

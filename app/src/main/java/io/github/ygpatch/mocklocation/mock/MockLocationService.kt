package io.github.ygpatch.mocklocation.mock

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import io.github.ygpatch.mocklocation.MainActivity
import io.github.ygpatch.mocklocation.R
import io.github.ygpatch.mocklocation.model.MockConfig
import io.github.ygpatch.mocklocation.model.MockState
import io.github.ygpatch.mocklocation.model.RoutePlan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** 持续推送模拟位置的前台服务 */
class MockLocationService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var engine: MockEngine

    override fun onCreate() {
        super.onCreate()
        engine = MockEngine(this)
        createChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopMocking()
            else -> startMocking()
        }
        return START_NOT_STICKY
    }

    private fun startMocking() {
        // 先确保前台通知在位：startForegroundService 之后 5 秒内不调用 startForeground 会被系统直接杀掉。
        // 这里必须在「已在运行」判断之前做——服务被二次拉起时同样受这个时限约束。
        val foregroundReady = runCatching { startForegroundCompat() }
            .onFailure { Log.w(TAG, "startForeground failed", it) }
            .isSuccess

        if (!foregroundReady) {
            // Android 14 起 location 类型的前台服务要求已授予定位权限，
            // 用户拒绝时 startForeground 会抛 SecurityException，这里降级成可读的提示而不是闪退。
            MockState.setError(
                "无法启动前台服务：请先授予定位权限（Android 14 起模拟定位需要定位权限才能常驻通知）"
            )
            MockState.setRunning(false)
            stopSelf()
            return
        }

        if (MockState.running.value) return

        val result = engine.install()
        if (result.isFailure) {
            val error = result.exceptionOrNull()
            MockState.setError(
                when (error) {
                    is SecurityException ->
                        "未获得模拟位置授权：请在开发者选项中把本应用选为「模拟位置信息应用」"
                    else -> "启动失败：${error?.message ?: "未知错误"}"
                }
            )
            MockState.setRunning(false)
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        MockState.setError(null)
        MockState.resetPushed()
        MockState.setRunning(true)

        scope.launch {
            var lastTick = System.currentTimeMillis()
            while (isActive && MockState.running.value) {
                val current = MockState.config.value
                val now = System.currentTimeMillis()
                val deltaSeconds = (now - lastTick).coerceIn(1, 5_000) / 1_000.0
                lastTick = now

                val route = MockState.route.value
                val (jx, jy) = MockState.joystick.value
                val next = when {
                    route != null -> {
                        val sample = RouteMath.sample(current, route, now)
                        MockState.setRouteProgress(sample.progress)
                        if (sample.finished) MockState.setRoute(null)
                        sample.config
                    }
                    jx != 0f || jy != 0f -> advance(current, jx, jy, deltaSeconds)
                    else -> current
                }
                if (next !== current) MockState.setConfig(next)

                val pushResult = engine.push(next)
                if (pushResult.isFailure) {
                    MockState.setError("推送失败：${pushResult.exceptionOrNull()?.message ?: "未知错误"}")
                    break
                }
                MockState.increasePushed()
                if (MockState.pushedCount.value % 10 == 0) refreshNotification()
                delay(next.intervalMs.coerceIn(100L, 60_000L))
            }
            if (MockState.running.value) stopMocking()
        }
    }

    private fun stopMocking() {
        MockState.setRunning(false)
        MockState.setJoystick(0f, 0f)
        MockState.setRoute(null)
        engine.uninstall()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        engine.uninstall()
        scope.cancel()
        super.onDestroy()
    }

    /** 摇杆位移：按速度沿方向前进 */
    private fun advance(config: MockConfig, jx: Float, jy: Float, deltaSeconds: Double): MockConfig {
        val speed = config.speedMps
        if (speed <= 0f) return config

        val magnitude = sqrt(jx * jx + jy * jy).coerceAtMost(1f)
        if (magnitude == 0f) return config

        val bearing = ((atan2(jx.toDouble(), jy.toDouble()) * 180.0 / Math.PI) + 360.0) % 360.0
        val distance = speed * magnitude * deltaSeconds

        val rad = Math.toRadians(bearing)
        val dLat = distance * cos(rad) / METERS_PER_DEGREE_LAT
        val latScale = cos(Math.toRadians(config.latitude)).let { if (it < 0.01) 0.01 else it }
        val dLon = distance * sin(rad) / (METERS_PER_DEGREE_LAT * latScale)

        return config.copy(
            latitude = (config.latitude + dLat).coerceIn(-85.0, 85.0),
            longitude = wrapLongitude(config.longitude + dLon),
            bearing = bearing.toFloat()
        )
    }

    private fun wrapLongitude(value: Double): Double = ((value + 180.0) % 360.0 + 360.0) % 360.0 - 180.0

    private fun refreshNotification() {
        runCatching {
            getSystemService(NotificationManager::class.java)
                ?.notify(NOTIFICATION_ID, buildNotification())
        }.onFailure { Log.w(TAG, "refresh notification failed", it) }
    }

    private fun startForegroundCompat() {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), type)
    }

    private fun buildNotification(): android.app.Notification {
        val config = MockState.config.value
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, MockLocationService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notify_title))
            .setContentText(
                String.format(
                    Locale.US,
                    "%.6f, %.6f · 已推送 %d 次",
                    config.latitude,
                    config.longitude,
                    MockState.pushedCount.value
                )
            )
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, getString(R.string.notify_stop), stopIntent)
            .build()
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, getString(R.string.channel_name), NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    companion object {
        private const val TAG = "MockLocationService"
        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "mock_location_channel"
        private const val METERS_PER_DEGREE_LAT = 111_320.0

        const val ACTION_START = "io.github.ygpatch.mocklocation.action.START"
        const val ACTION_STOP = "io.github.ygpatch.mocklocation.action.STOP"

        fun startIntent(context: Context): Intent =
            Intent(context, MockLocationService::class.java).apply { action = ACTION_START }

        fun stopIntent(context: Context): Intent =
            Intent(context, MockLocationService::class.java).apply { action = ACTION_STOP }
    }
}

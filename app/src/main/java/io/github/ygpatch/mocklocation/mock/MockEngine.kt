package io.github.ygpatch.mocklocation.mock

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Build
import android.os.SystemClock
import android.util.Log
import io.github.ygpatch.mocklocation.model.MockConfig

/**
 * 模拟位置核心：通过 LocationManager 的 TestProvider 向系统注入位置。
 *
 * Provider 覆盖 GPS + NETWORK + FUSED（Android 12+，多数 App 实际走 FusedLocationProviderClient）；
 * 其中 FUSED 在部分 ROM 上不被允许，失败只降级、不影响整体。
 *
 * 前置条件：系统「开发者选项 → 选择模拟位置信息应用」中已选中本应用，
 * 否则 addTestProvider 会抛 SecurityException（这里会重试 3 次再判定未授权）。
 */
class MockEngine(private val context: Context) {

    private val locationManager: LocationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    /** 实际安装成功的 provider，推送与卸载都以此为准 */
    private val activeProviders = LinkedHashSet<String>()

    /** 安装测试 Provider；未授权时返回失败 */
    fun install(): Result<Unit> = runCatching {
        activeProviders.clear()

        installRequired(LocationManager.GPS_PROVIDER)
        installRequired(LocationManager.NETWORK_PROVIDER)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { installRequired(LocationManager.FUSED_PROVIDER) }
                .onFailure { Log.w(TAG, "fused provider unavailable, skipped", it) }
        }

    }.onSuccess { Log.i(TAG, "test providers installed: $activeProviders") }
        .onFailure { Log.e(TAG, "install failed", it) }

    fun isInstalled(): Boolean = activeProviders.isNotEmpty()

    /** 卸载测试 Provider，恢复真实定位 */
    fun uninstall() {
        activeProviders.forEach { provider ->
            runCatching {
                locationManager.setTestProviderEnabled(provider, false)
                locationManager.removeTestProvider(provider)
            }.onFailure { Log.w(TAG, "uninstall($provider) ignored", it) }
        }
        activeProviders.clear()
        Log.i(TAG, "test providers removed")
    }

    /** 向所有已安装 Provider 推送一次位置 */
    fun push(config: MockConfig): Result<Unit> = runCatching {
        if (activeProviders.isEmpty()) error("TestProvider 未安装")
        val now = System.currentTimeMillis()
        val elapsed = SystemClock.elapsedRealtimeNanos()
        activeProviders.forEach { provider ->
            locationManager.setTestProviderLocation(provider, buildLocation(provider, config, now, elapsed))
        }
    }.onFailure { Log.e(TAG, "push failed", it) }

    /**
     * addTestProvider 偶发失败（系统尚未完成切换），重试若干次再判定为未授权。
     */
    @SuppressLint("WrongConstant", "InlinedApi") // ProviderProperties 常量为编译期内联值
    private fun installRequired(provider: String) {
        var lastError: Throwable? = null
        repeat(MAX_RETRY) { attempt ->
            runCatching {
                runCatching { locationManager.removeTestProvider(provider) }
                locationManager.addTestProvider(
                    provider,
                    provider != LocationManager.GPS_PROVIDER,   // requiresNetwork
                    provider == LocationManager.GPS_PROVIDER,   // requiresSatellite
                    false,                                      // requiresCell
                    false,                                      // hasMonetaryCost
                    true,                                       // supportsAltitude
                    true,                                       // supportsSpeed
                    true,                                       // supportsBearing
                    ProviderProperties.POWER_USAGE_LOW,
                    ProviderProperties.ACCURACY_FINE
                )
                locationManager.setTestProviderEnabled(provider, true)
            }.onSuccess {
                activeProviders.add(provider)
                return
            }.onFailure { error ->
                lastError = error
                Log.w(TAG, "addTestProvider($provider) attempt ${attempt + 1} failed", error)
            }
        }
        throw (lastError ?: SecurityException("Not allowed to perform MOCK_LOCATION"))
    }

    @SuppressLint("NewApi")
    private fun buildLocation(
        provider: String,
        config: MockConfig,
        timeMillis: Long,
        elapsedNanos: Long
    ): Location = Location(provider).apply {
        latitude = config.latitude
        longitude = config.longitude
        altitude = config.altitude
        accuracy = config.accuracyMeters.coerceAtLeast(0.1f)
        speed = config.speedMps
        bearing = config.bearing
        time = timeMillis
        elapsedRealtimeNanos = elapsedNanos

        // minSdk 26，verticalAccuracy/speedAccuracy/bearingAccuracy 均已可用
        verticalAccuracyMeters = config.accuracyMeters.coerceAtLeast(0.1f)
        speedAccuracyMetersPerSecond = 0.5f
        bearingAccuracyDegrees = 5f

        // Android 12+ 明确标记为模拟位置，便于被测应用识别
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setMock(true)
        }
    }

    private companion object {
        const val TAG = "MockEngine"
        const val MAX_RETRY = 3
    }
}

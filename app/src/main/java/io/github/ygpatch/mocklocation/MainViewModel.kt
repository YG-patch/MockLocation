package io.github.ygpatch.mocklocation

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.location.Location
import android.location.LocationManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.ygpatch.mocklocation.data.FavoritesStore
import io.github.ygpatch.mocklocation.data.Prefs
import io.github.ygpatch.mocklocation.mock.MockLocationService
import io.github.ygpatch.mocklocation.model.Favorite
import io.github.ygpatch.mocklocation.model.MockConfig
import io.github.ygpatch.mocklocation.model.MockState
import io.github.ygpatch.mocklocation.model.RoutePlan
import io.github.ygpatch.mocklocation.model.TileSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlin.math.abs
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

@OptIn(FlowPreview::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = Prefs(application)

    val config: StateFlow<MockConfig> = MockState.config
    val running: StateFlow<Boolean> = MockState.running
    val pushedCount: StateFlow<Int> = MockState.pushedCount
    val lastError: StateFlow<String?> = MockState.lastError

    private val _tileSource = MutableStateFlow(prefs.loadTileSource())
    val tileSource: StateFlow<String> = _tileSource.asStateFlow()

    private val _mapZoom = MutableStateFlow(prefs.loadMapZoom())
    val mapZoom: StateFlow<Double> = _mapZoom.asStateFlow()

    private val favoritesStore = FavoritesStore(application)
    private val _favorites = MutableStateFlow(favoritesStore.load())
    val favorites: StateFlow<List<Favorite>> = _favorites.asStateFlow()

    val route: StateFlow<RoutePlan?> = MockState.route
    val routeProgress: StateFlow<Float> = MockState.routeProgress

    init {
        MockState.setConfig(prefs.load())
        // 坐标落盘只在「没在模拟」时做：摇杆和路线推进每秒都在改坐标，
        // 运行中照常写盘等于每秒一次 SharedPreferences 提交，纯属磨损闪存。
        MockState.config
            .debounce(SAVE_DEBOUNCE_MS)
            .onEach { if (!MockState.running.value) prefs.save(it) }
            .launchIn(viewModelScope)

        // 停止模拟时补存一次最终位置，下次进来还停在原地
        MockState.running
            .onEach { running -> if (!running) prefs.save(MockState.config.value) }
            .launchIn(viewModelScope)
    }

    fun update(config: MockConfig) {
        MockState.setConfig(config)
    }

    fun setJoystick(x: Float, y: Float) {
        MockState.setJoystick(x, y)
    }

    fun setTileSource(value: String) {
        _tileSource.value = TileSource.sanitize(value)
        prefs.saveTileSource(_tileSource.value)
    }

    fun setMapZoom(zoom: Double) {
        if (zoom.isFinite() && abs(zoom - _mapZoom.value) > 0.01) {
            _mapZoom.value = zoom
            prefs.saveMapZoom(zoom)
        }
    }

    fun start() {
        runCatching {
            getApplication<Application>().startForegroundService(
                MockLocationService.startIntent(getApplication())
            )
        }.onFailure {
            MockState.setError("启动服务失败：${it.message ?: "未知错误"}")
        }
    }

    fun stop() {
        runCatching {
            getApplication<Application>().startService(
                MockLocationService.stopIntent(getApplication())
            )
        }.onFailure {
            MockState.setError("停止服务失败：${it.message ?: "未知错误"}")
        }
    }

    fun consumeError() {
        MockState.setError(null)
    }

    fun addFavorite(name: String) {
        favoritesStore.add(name, config.value.latitude, config.value.longitude)
        _favorites.value = favoritesStore.load()
    }

    fun removeFavorite(id: Long) {
        favoritesStore.remove(id)
        _favorites.value = favoritesStore.load()
    }

    /** 启动路线模拟：起点为当前目标点，服务按总时长插值推进 */
    fun startRoute(toLat: Double, toLng: Double, durationMs: Long) {
        val current = config.value
        MockState.setRoute(
            RoutePlan(
                fromLat = current.latitude,
                fromLng = current.longitude,
                toLat = toLat.coerceIn(-85.0, 85.0),
                toLng = toLng.coerceIn(-180.0, 180.0),
                durationMs = durationMs.coerceIn(MIN_ROUTE_MS, MAX_ROUTE_MS),
                startAtMs = System.currentTimeMillis()
            )
        )
    }

    fun stopRoute() {
        MockState.setRoute(null)
    }

    /** 用设备真实定位作为起点（模拟运行中取到的会是模拟值，故仅在停止时调用） */
    @SuppressLint("MissingPermission")
    fun useCurrentRealLocation(): Boolean {
        if (running.value) {
            MockState.setError("模拟运行中取到的是模拟坐标，请先停止模拟再取真实位置")
            return false
        }
        val context: Context = getApplication()
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return false
        val location: Location? = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        ).firstNotNullOfOrNull { provider ->
            runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
        }
        return if (location != null) {
            update(
                config.value.copy(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    altitude = if (location.hasAltitude()) location.altitude else config.value.altitude,
                    bearing = if (location.hasBearing()) location.bearing else config.value.bearing
                )
            )
            true
        } else {
            MockState.setError("未取到真实定位，请先在户外或开启定位后重试")
            false
        }
    }

    private companion object {
        const val SAVE_DEBOUNCE_MS = 400L
        const val MIN_ROUTE_MS = 5_000L
        const val MAX_ROUTE_MS = 86_400_000L
    }
}

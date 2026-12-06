package io.github.ygpatch.mocklocation.model

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 一次模拟推送所需的全部参数 */
data class MockConfig(
    val latitude: Double = 39.9042,      // 默认：北京
    val longitude: Double = 116.4074,
    val altitude: Double = 50.0,         // 海拔（米）
    val accuracyMeters: Float = 5f,      // 水平精度（米）
    val speedMps: Float = 1.4f,          // 速度（米/秒），摇杆模式下的移动速度
    val bearing: Float = 0f,             // 方位角（度）
    val intervalMs: Long = 1000L         // 推送间隔（毫秒）
)

/**
 * UI 与前台服务共享的运行期状态（同进程单例）。
 */
object MockState {

    private val _running = MutableStateFlow(false)
    val running = _running.asStateFlow()

    private val _config = MutableStateFlow(MockConfig())
    val config = _config.asStateFlow()

    /** 摇杆方向：first = X（-1 左 / +1 右），second = Y（-1 下 / +1 上） */
    private val _joystick = MutableStateFlow(0f to 0f)
    val joystick = _joystick.asStateFlow()

    private val _pushedCount = MutableStateFlow(0)
    val pushedCount = _pushedCount.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError = _lastError.asStateFlow()

    /** 进行中的路线模拟；为 null 表示无 */
    private val _route = MutableStateFlow<RoutePlan?>(null)
    val route = _route.asStateFlow()

    private val _routeProgress = MutableStateFlow(0f)
    val routeProgress = _routeProgress.asStateFlow()

    fun setRunning(value: Boolean) {
        _running.value = value
    }

    fun setConfig(value: MockConfig) {
        _config.value = value
    }

    fun setJoystick(x: Float, y: Float) {
        _joystick.value = x to y
    }

    fun increasePushed() {
        _pushedCount.value = _pushedCount.value + 1
    }

    fun resetPushed() {
        _pushedCount.value = 0
    }

    fun setError(message: String?) {
        _lastError.value = message
    }

    fun setRoute(plan: RoutePlan?) {
        _route.value = plan
        _routeProgress.value = 0f
    }

    fun setRouteProgress(progress: Float) {
        _routeProgress.value = progress.coerceIn(0f, 1f)
    }
}

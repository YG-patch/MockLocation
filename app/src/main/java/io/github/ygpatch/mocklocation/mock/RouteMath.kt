package io.github.ygpatch.mocklocation.mock

import io.github.ygpatch.mocklocation.model.MockConfig
import io.github.ygpatch.mocklocation.model.RoutePlan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** 一次路线采样的结果 */
data class RouteSample(
    val config: MockConfig,
    val progress: Float,
    val finished: Boolean
)

/** 路线插值的纯计算，便于单元测试 */
object RouteMath {

    /**
     * 按总时长线性插值推进：位置取直线插值（短距离足够），速度为全程均速，方位角指向终点。
     */
    fun sample(config: MockConfig, route: RoutePlan, nowMs: Long): RouteSample {
        val t = ((nowMs - route.startAtMs).toDouble() / route.durationMs).coerceIn(0.0, 1.0)
        val latitude = route.fromLat + (route.toLat - route.fromLat) * t
        val longitude = route.fromLng + (route.toLng - route.fromLng) * t
        val speed = distanceMeters(route.fromLat, route.fromLng, route.toLat, route.toLng) /
            (route.durationMs / 1000.0)

        return RouteSample(
            config = config.copy(
                latitude = latitude,
                longitude = longitude,
                bearing = bearingTo(route.fromLat, route.fromLng, route.toLat, route.toLng).toFloat(),
                speedMps = speed.toFloat()
            ),
            progress = t.toFloat(),
            finished = t >= 1.0
        )
    }

    fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2) * sin(dLng / 2)
        return 2 * EARTH_RADIUS_METERS * atan2(sqrt(a), sqrt(1 - a))
    }

    fun bearingTo(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val radLat1 = Math.toRadians(lat1)
        val radLat2 = Math.toRadians(lat2)
        val dLng = Math.toRadians(lng2 - lng1)
        val y = sin(dLng) * cos(radLat2)
        val x = cos(radLat1) * sin(radLat2) - sin(radLat1) * cos(radLat2) * cos(dLng)
        return ((atan2(y, x) * 180.0 / Math.PI) + 360.0) % 360.0
    }

    private const val EARTH_RADIUS_METERS = 6_371_000.0
}

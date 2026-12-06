package io.github.ygpatch.mocklocation.model

/** 收藏的常用位置 */
data class Favorite(
    val id: Long,
    val name: String,
    val latitude: Double,
    val longitude: Double
)

/** 一次路线模拟（fly-to）：起点 → 终点，按总时长线性插值推进 */
data class RoutePlan(
    val fromLat: Double,
    val fromLng: Double,
    val toLat: Double,
    val toLng: Double,
    val durationMs: Long,
    val startAtMs: Long
)

package io.github.ygpatch.mocklocation.map

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * GCJ-02（火星坐标，高德/腾讯底图）与 WGS-84（GPS 标准坐标）互转。
 * 应用内部一律使用 WGS-84，只在「把点画到 GCJ-02 底图上」时转成 GCJ-02。
 */
object GeoConvert {

    private const val PI = 3.141592653589793
    private const val AXIS = 6378245.0
    private const val EE = 0.006693421622965943

    private fun outOfChina(lat: Double, lng: Double): Boolean =
        lng < 72.004 || lng > 137.8347 || lat < 0.8293 || lat > 55.8271

    private fun transformLat(x: Double, y: Double): Double {
        var ret = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(y * PI) + 40.0 * sin(y / 3.0 * PI)) * 2.0 / 3.0
        ret += (160.0 * sin(y / 12.0 * PI) + 320.0 * sin(y * PI / 30.0)) * 2.0 / 3.0
        return ret
    }

    private fun transformLng(x: Double, y: Double): Double {
        var ret = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(x * PI) + 40.0 * sin(x / 3.0 * PI)) * 2.0 / 3.0
        ret += (150.0 * sin(x / 12.0 * PI) + 300.0 * sin(x / 30.0 * PI)) * 2.0 / 3.0
        return ret
    }

    /** WGS-84 → GCJ-02，境外原样返回 */
    fun wgsToGcj(latitude: Double, longitude: Double): Pair<Double, Double> {
        if (outOfChina(latitude, longitude)) return latitude to longitude
        var dLat = transformLat(longitude - 105.0, latitude - 35.0)
        var dLng = transformLng(longitude - 105.0, latitude - 35.0)
        val radLat = latitude / 180.0 * PI
        var magic = sin(radLat)
        magic = 1 - EE * magic * magic
        val sqrtMagic = sqrt(magic)
        dLat = dLat * 180.0 / ((AXIS * (1 - EE)) / (magic * sqrtMagic) * PI)
        dLng = dLng * 180.0 / (AXIS / sqrtMagic * cos(radLat) * PI)
        return (latitude + dLat) to (longitude + dLng)
    }

    /** GCJ-02 → WGS-84（迭代反解，误差 < 0.01 米） */
    fun gcjToWgs(latitude: Double, longitude: Double): Pair<Double, Double> {
        if (outOfChina(latitude, longitude)) return latitude to longitude
        var wgsLat = latitude
        var wgsLng = longitude
        repeat(8) {
            val (gcjLat, gcjLng) = wgsToGcj(wgsLat, wgsLng)
            val dLat = gcjLat - latitude
            val dLng = gcjLng - longitude
            if (abs(dLat) < 1e-8 && abs(dLng) < 1e-8) return wgsLat to wgsLng
            wgsLat -= dLat
            wgsLng -= dLng
        }
        return wgsLat to wgsLng
    }
}

package io.github.ygpatch.mocklocation.data

import android.content.Context
import androidx.core.content.edit
import io.github.ygpatch.mocklocation.model.MockConfig
import io.github.ygpatch.mocklocation.model.TileSource

/** 参数持久化：用 String 存经纬度，避免 Float 精度损失 */
class Prefs(context: Context) {

    private val sp = context.getSharedPreferences("mock_location_prefs", Context.MODE_PRIVATE)

    fun load(): MockConfig = MockConfig(
        latitude = sp.getString(KEY_LAT, null)?.toDoubleOrNull() ?: DEFAULT.latitude,
        longitude = sp.getString(KEY_LNG, null)?.toDoubleOrNull() ?: DEFAULT.longitude,
        altitude = sp.getString(KEY_ALT, null)?.toDoubleOrNull() ?: DEFAULT.altitude,
        accuracyMeters = sp.getFloat(KEY_ACCURACY, DEFAULT.accuracyMeters),
        speedMps = sp.getFloat(KEY_SPEED, DEFAULT.speedMps),
        intervalMs = sp.getLong(KEY_INTERVAL, DEFAULT.intervalMs)
    )

    fun save(config: MockConfig) {
        sp.edit {
            putString(KEY_LAT, config.latitude.toString())
            putString(KEY_LNG, config.longitude.toString())
            putString(KEY_ALT, config.altitude.toString())
            putFloat(KEY_ACCURACY, config.accuracyMeters)
            putFloat(KEY_SPEED, config.speedMps)
            putLong(KEY_INTERVAL, config.intervalMs)
        }
    }

    fun loadTileSource(): String = TileSource.sanitize(sp.getString(KEY_TILE, TileSource.AMAP))

    fun saveTileSource(value: String) {
        sp.edit { putString(KEY_TILE, TileSource.sanitize(value)) }
    }

    fun loadMapZoom(): Double = sp.getFloat(KEY_ZOOM, DEFAULT_ZOOM).toDouble()

    fun saveMapZoom(zoom: Double) {
        sp.edit { putFloat(KEY_ZOOM, zoom.toFloat()) }
    }

    private companion object {
        val DEFAULT = MockConfig()
        const val KEY_TILE = "tile_source"
        const val KEY_ZOOM = "map_zoom"
        const val DEFAULT_ZOOM = 15f
        const val KEY_LAT = "latitude"
        const val KEY_LNG = "longitude"
        const val KEY_ALT = "altitude"
        const val KEY_ACCURACY = "accuracy"
        const val KEY_SPEED = "speed"
        const val KEY_INTERVAL = "interval"
    }
}

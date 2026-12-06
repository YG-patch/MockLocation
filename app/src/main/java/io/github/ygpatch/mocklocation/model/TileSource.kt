package io.github.ygpatch.mocklocation.model

/** 可选底图源：amap 为国内可用的 GCJ-02 瓦片，osm 为境外 WGS-84 瓦片，none 为无底图 */
object TileSource {
    const val AMAP = "amap"
    const val OSM = "osm"
    const val NONE = "none"

    val ALL: List<String> = listOf(AMAP, OSM, NONE)

    fun label(key: String): String = when (key) {
        AMAP -> "高德"
        OSM -> "OSM"
        else -> "无底图"
    }

    fun sanitize(key: String?): String = if (key in ALL) key!! else AMAP
}

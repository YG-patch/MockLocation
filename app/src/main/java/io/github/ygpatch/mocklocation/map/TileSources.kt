package io.github.ygpatch.mocklocation.map

import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView

/**
 * 高德矢量瓦片源（GCJ-02）。
 * 国内实测可达；OSM 官方瓦片在国内不可达，仅作为境外备用。
 */
class AMapTileSource : OnlineTileSourceBase(
    "AMap",
    MIN_ZOOM,
    MAX_ZOOM,
    TILE_SIZE,
    ".png",
    HOSTS
) {

    override fun getTileURLString(pMapTileIndex: Long): String {
        val zoom = MapTileIndex.getZoom(pMapTileIndex)
        val x = MapTileIndex.getX(pMapTileIndex)
        val y = MapTileIndex.getY(pMapTileIndex)
        // 按瓦片索引轮询子域，摊薄单域名压力
        val host = HOSTS[(x + y) % HOSTS.size]
        return "$host/appmaptile?lang=zh_cn&size=1&scale=1&style=8&x=$x&y=$y&z=$zoom"
    }

    private companion object {
        const val MIN_ZOOM = 3
        const val MAX_ZOOM = 18
        const val TILE_SIZE = 256
        val HOSTS = arrayOf(
            "https://webrd01.is.autonavi.com",
            "https://webrd02.is.autonavi.com",
            "https://webrd03.is.autonavi.com",
            "https://webrd04.is.autonavi.com"
        )
    }
}

/** 应用瓦片源；none 表示离线（只读缓存，无网络请求），底图为空但仍可选点 */
fun MapView.applyTileSource(source: String) {
    when (source) {
        io.github.ygpatch.mocklocation.model.TileSource.NONE -> {
            setTileSource(TileSourceFactory.MAPNIK)
            setUseDataConnection(false)
        }
        io.github.ygpatch.mocklocation.model.TileSource.OSM -> {
            setUseDataConnection(true)
            setTileSource(TileSourceFactory.MAPNIK)
        }
        else -> {
            setUseDataConnection(true)
            setTileSource(AMapTileSource())
        }
    }
    invalidate()
}

/** 高德底图是 GCJ-02，需要把 WGS-84 坐标换算后再显示；OSM / 无底图用 WGS-84 直显 */
fun isGcjSource(source: String): Boolean = source == io.github.ygpatch.mocklocation.model.TileSource.AMAP

@file:Suppress("DEPRECATION") // setBuiltInZoomControls 已弃用，但仍是关闭内置缩放按钮的官方入口

package io.github.ygpatch.mocklocation.map

import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.ygpatch.mocklocation.R
import io.github.ygpatch.mocklocation.model.TileSource
import kotlinx.coroutines.delay
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import java.io.File
import kotlin.math.abs

/**
 * 原生地图选点控件（OSMDroid）。
 *
 * 交互模型（与主流 FakeGPS 应用一致）：**地图中心即目标点**——
 * 拖动地图改变中心即改变坐标，点击地图把该点移到中心。
 * 屏幕中央的固定图钉始终指向当前目标，不需要去拖一个 20dp 的小标记。
 */
@Composable
fun OsmMapView(
    latitude: Double,
    longitude: Double,
    tileSource: String,
    isRunning: Boolean,
    initialZoom: Double,
    onPick: (Double, Double) -> Unit,
    onZoomChange: (Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentPick by rememberUpdatedState(onPick)
    val currentZoomChange by rememberUpdatedState(onZoomChange)
    val currentRunning by rememberUpdatedState(isRunning)
    val currentSource by rememberUpdatedState(tileSource)
    val currentLat by rememberUpdatedState(latitude)
    val currentLng by rememberUpdatedState(longitude)

    // 程序移动镜头后的抑制窗口：期间 onScroll 不回传坐标，
    // 杜绝「移动镜头 → 回调坐标 → 外部又移动镜头」的回环抖动
    var suppressUntil by remember { mutableLongStateOf(0L) }

    val mapView = remember(context) {
        Configuration.getInstance().apply {
            userAgentValue = context.packageName
            osmdroidBasePath = context.filesDir
            osmdroidTileCache = File(context.filesDir, "osmdroid_tiles")
        }
        MapView(context).apply {
            setMultiTouchControls(true)
            setBuiltInZoomControls(false)
            controller.setZoom(initialZoom.coerceIn(MIN_ZOOM, MAX_ZOOM))
            applyTileSource(tileSource)
        }
    }

    DisposableEffect(mapView) {
        mapView.onResume()
        onDispose { mapView.onPause() }
    }

    fun moveCamera(targetLat: Double, targetLng: Double, source: String, animate: Boolean) {
        val (lat, lng) = toDisplay(targetLat, targetLng, source)
        suppressUntil = SystemClock.elapsedRealtime() + SUPPRESS_MS
        val point = GeoPoint(lat, lng)
        if (animate) mapView.controller.animateTo(point) else mapView.controller.setCenter(point)
    }

    LaunchedEffect(tileSource) {
        mapView.applyTileSource(tileSource)
        // 切换瓦片源后坐标系可能变化，重新居中到目标点
        moveCamera(currentLat, currentLng, tileSource, animate = false)
    }

    // 外部坐标变化（输入、摇杆、收藏、路线推进）时跟随。
    // 阈值取约 0.5 米：GCJ-02 换算的往返误差（毫米级）不会触发程序移动，
    // 避免与用户手指拖动互相拉扯。
    LaunchedEffect(latitude, longitude, tileSource) {
        val (lat, lng) = toDisplay(latitude, longitude, tileSource)
        val center = mapView.mapCenter
        val needsMove = center == null ||
            abs(center.latitude - lat) > JUMP_THRESHOLD_DEG ||
            abs(center.longitude - lng) > JUMP_THRESHOLD_DEG
        if (needsMove) moveCamera(latitude, longitude, tileSource, animate = true)
    }

    DisposableEffect(mapView, currentRunning, currentSource) {
        var lastEmitAt = 0L

        val listener = object : MapListener {
            override fun onScroll(event: ScrollEvent): Boolean {
                val now = SystemClock.elapsedRealtime()
                if (now < suppressUntil) return false
                if (now - lastEmitAt < SCROLL_THROTTLE_MS) return false
                lastEmitAt = now
                emitCenter()
                return true
            }

            override fun onZoom(event: ZoomEvent): Boolean {
                currentZoomChange(mapView.zoomLevelDouble)
                if (SystemClock.elapsedRealtime() >= suppressUntil) emitCenter()
                return true
            }

            private fun emitCenter() {
                val center = mapView.mapCenter ?: return
                val (lat, lng) = toWgs(center.latitude, center.longitude, currentSource)
                currentPick(lat, lng)
            }
        }

        val eventsOverlay = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(point: GeoPoint): Boolean {
                // 模拟运行中忽略点击，避免误触改点（拖动仍可用）
                if (currentRunning) return true
                val (lat, lng) = toWgs(point.latitude, point.longitude, currentSource)
                currentPick(lat, lng)
                suppressUntil = SystemClock.elapsedRealtime() + SUPPRESS_MS
                mapView.controller.animateTo(point)
                return true
            }

            override fun longPressHelper(point: GeoPoint): Boolean = false
        })

        mapView.overlays.add(eventsOverlay)
        mapView.addMapListener(listener)

        onDispose {
            mapView.overlays.remove(eventsOverlay)
            mapView.removeMapListener(listener)
        }
    }

    Box(modifier = modifier) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())

        // 中心图钉：尖端对准地图中心，即当前模拟目标
        Icon(
            painter = painterResource(R.drawable.ic_map_pin),
            contentDescription = "当前模拟位置",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .align(Alignment.Center)
                .size(PIN_SIZE.dp)
                .offset(y = PIN_OFFSET_Y.dp)
        )

        Surface(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(y = -8.dp),
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            androidx.compose.foundation.layout.Column {
                IconButton(onClick = { mapView.controller.zoomIn() }) {
                    Text("+", style = MaterialTheme.typography.titleMedium)
                }
                IconButton(onClick = { mapView.controller.zoomOut() }) {
                    Text("−", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

/** WGS-84 → 显示坐标（GCJ-02 底图需换算） */
private fun toDisplay(latitude: Double, longitude: Double, source: String): Pair<Double, Double> =
    if (isGcjSource(source)) GeoConvert.wgsToGcj(latitude, longitude) else latitude to longitude

/** 显示坐标 → WGS-84（回调给应用的永远是标准坐标） */
private fun toWgs(latitude: Double, longitude: Double, source: String): Pair<Double, Double> =
    if (isGcjSource(source)) GeoConvert.gcjToWgs(latitude, longitude) else latitude to longitude

private const val MIN_ZOOM = 3.0
private const val MAX_ZOOM = 19.0
private const val PIN_SIZE = 44
private const val PIN_OFFSET_Y = -20
private const val SCROLL_THROTTLE_MS = 120L

/** 程序移动镜头（含动画）期间抑制 onScroll 回传 */
private const val SUPPRESS_MS = 1200L

/** 外部同步的跳动阈值：约 0.5 米（度） */
private const val JUMP_THRESHOLD_DEG = 5e-6
private const val TAG = "OsmMapView"

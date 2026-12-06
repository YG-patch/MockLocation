package io.github.ygpatch.mocklocation.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.ygpatch.mocklocation.MainViewModel
import io.github.ygpatch.mocklocation.model.MockConfig
import io.github.ygpatch.mocklocation.model.TileSource
import io.github.ygpatch.mocklocation.map.OsmMapView
import io.github.ygpatch.mocklocation.ui.components.Joystick
import io.github.ygpatch.mocklocation.ui.sections.FavoritesSection
import io.github.ygpatch.mocklocation.ui.sections.RouteSection
import io.github.ygpatch.mocklocation.util.isMockLocationAppSelected
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: MainViewModel = viewModel()) {
    val context = LocalContext.current
    val config by viewModel.config.collectAsStateWithLifecycle()
    val tileSource by viewModel.tileSource.collectAsStateWithLifecycle()
    val mapZoom by viewModel.mapZoom.collectAsStateWithLifecycle()
    val running by viewModel.running.collectAsStateWithLifecycle()
    val pushed by viewModel.pushedCount.collectAsStateWithLifecycle()
    val error by viewModel.lastError.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val route by viewModel.route.collectAsStateWithLifecycle()
    val routeProgress by viewModel.routeProgress.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var authorized by remember { mutableStateOf(isMockLocationAppSelected(context)) }
    var joystickEnabled by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* 结果仅影响能否取真实定位，不阻塞使用 */ }

    LaunchedEffect(Unit) {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.POST_NOTIFICATIONS
            )
        )
    }

    LaunchedEffect(error) {
        val message = error ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeError()
    }

    LaunchedEffect(running) {
        if (!running) {
            joystickEnabled = false
            authorized = isMockLocationAppSelected(context)
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text("模拟位置", style = MaterialTheme.typography.titleLarge)
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            // 地图不参与列表滚动：避免手势被 LazyColumn 拦截
            MapSection(
                latitude = config.latitude,
                longitude = config.longitude,
                tileSource = tileSource,
                isRunning = running,
                initialZoom = mapZoom,
                onTileSourceChange = viewModel::setTileSource,
                onPick = { lat, lng -> viewModel.update(config.copy(latitude = lat, longitude = lng)) },
                onZoomChange = viewModel::setMapZoom,
                onUseCurrentLocation = { viewModel.useCurrentRealLocation() },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(MAP_WEIGHT)
                    .defaultMinSize(minHeight = 200.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(PANEL_WEIGHT),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
            item {
                StatusSection(
                    authorized = authorized,
                    running = running,
                    pushedCount = pushed,
                    onRecheck = { authorized = isMockLocationAppSelected(context) },
                    onOpenDeveloperOptions = { openDeveloperOptions(context) }
                )
            }
            item {
                CoordinateSection(
                    config = config,
                    onLatitudeChange = { viewModel.update(config.copy(latitude = it)) },
                    onLongitudeChange = { viewModel.update(config.copy(longitude = it)) }
                )
            }
            item {
                PresetSection { lat, lng ->
                    viewModel.update(config.copy(latitude = lat, longitude = lng))
                }
            }
            item {
                FavoritesSection(
                    favorites = favorites,
                    onAddCurrent = { viewModel.addFavorite("") },
                    onPick = { lat, lng -> viewModel.update(config.copy(latitude = lat, longitude = lng)) },
                    onRemove = viewModel::removeFavorite
                )
            }
            item {
                ParameterSection(
                    config = config,
                    onAltitudeChange = { viewModel.update(config.copy(altitude = it)) },
                    onAccuracyChange = { viewModel.update(config.copy(accuracyMeters = it)) },
                    onSpeedChange = { viewModel.update(config.copy(speedMps = it)) },
                    onIntervalChange = { viewModel.update(config.copy(intervalMs = it)) }
                )
            }
            item {
                RouteSection(
                    config = config,
                    route = route,
                    routeProgress = routeProgress,
                    onStartRoute = viewModel::startRoute,
                    onStopRoute = viewModel::stopRoute
                )
            }
            item {
                JoystickSection(
                    checked = joystickEnabled,
                    running = running,
                    onCheckedChange = { enabled ->
                        joystickEnabled = enabled
                        if (!enabled) viewModel.setJoystick(0f, 0f)
                    },
                    onJoystickChange = { x, y -> viewModel.setJoystick(x, y) }
                )
            }
            item {
                ControlSection(
                    running = running,
                    authorized = authorized,
                    onStart = { viewModel.start() },
                    onStop = { viewModel.stop() }
                )
            }
        }
        }
    }
}

@Composable
private fun StatusSection(
    authorized: Boolean,
    running: Boolean,
    pushedCount: Int,
    onRecheck: () -> Unit,
    onOpenDeveloperOptions: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusChip(label = "模拟授权", active = authorized)
                StatusChip(label = "推送中", active = running)
            }
            Text(
                text = "已推送 $pushedCount 次 · 需在「开发者选项 → 选择模拟位置信息应用」中勾选本应用",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onRecheck) { Text("重新检测") }
                Button(onClick = onOpenDeveloperOptions) { Text("打开开发者选项") }
            }
        }
    }
}

@Composable
private fun StatusChip(label: String, active: Boolean) {
    val container = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
    val content = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        shape = RoundedCornerShape(50),
        color = container,
        contentColor = content
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(color = content, shape = RoundedCornerShape(50))
            )
            Text(text = label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun MapSection(
    latitude: Double,
    longitude: Double,
    tileSource: String,
    isRunning: Boolean,
    initialZoom: Double,
    onTileSourceChange: (String) -> Unit,
    onPick: (Double, Double) -> Unit,
    onZoomChange: (Double) -> Unit,
    onUseCurrentLocation: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
            ) {
                OsmMapView(
                    latitude = latitude,
                    longitude = longitude,
                    tileSource = tileSource,
                    isRunning = isRunning,
                    initialZoom = initialZoom,
                    onPick = onPick,
                    onZoomChange = onZoomChange,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "底图",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TileSource.ALL.forEach { key ->
                    FilterChip(
                        selected = tileSource == key,
                        onClick = { onTileSourceChange(key) },
                        label = { Text(TileSource.label(key)) },
                        shape = RoundedCornerShape(50)
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = onUseCurrentLocation) { Text("真实位置") }
            }
            Text(
                text = if (isRunning) {
                    "中心图钉即目标点 · 运行中点击已锁定，可拖动地图改点"
                } else {
                    "中心图钉即目标点 · 拖动地图改点，点击地图跳转"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
            )
        }
    }
}

@Composable
private fun CoordinateSection(
    config: MockConfig,
    onLatitudeChange: (Double) -> Unit,
    onLongitudeChange: (Double) -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionTitle("目标坐标（WGS-84）")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DoubleField(
                    label = "纬度",
                    value = config.latitude,
                    range = -90.0..90.0,
                    onValueChange = onLatitudeChange,
                    modifier = Modifier.weight(1f)
                )
                DoubleField(
                    label = "经度",
                    value = config.longitude,
                    range = -180.0..180.0,
                    onValueChange = onLongitudeChange,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/**
 * 数值输入框：内部维护文本状态，避免「输入一半就被格式化回写」导致无法编辑。
 *
 * 外部数值会变（地图选点、摇杆移动、路线推进），需要同步到输入框；
 * 但用户正在输入时不能打断。之前拿 value 当 remember 的 key，等于每来一个新坐标
 * 就重建整个输入框——半截内容和光标位置全丢。现在改成聚焦期间不覆盖、失焦后补齐。
 */
@Composable
private fun DoubleField(
    label: String,
    value: Double,
    range: ClosedFloatingPointRange<Double>,
    onValueChange: (Double) -> Unit,
    modifier: Modifier = Modifier,
    decimals: Int = 6
) {
    var focused by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(formatDouble(value, decimals)) }

    LaunchedEffect(value, focused) {
        if (focused) return@LaunchedEffect
        val formatted = formatDouble(value, decimals)
        if (text != formatted) text = formatted
    }

    OutlinedTextField(
        modifier = modifier.onFocusChanged { focused = it.isFocused },
        value = text,
        onValueChange = { input ->
            text = input
            val parsed = input.toDoubleOrNull()
            if (parsed != null && parsed in range) onValueChange(parsed)
        },
        label = { Text(label) },
        singleLine = true,
        shape = RoundedCornerShape(12.dp)
    )
}

private fun formatDouble(value: Double, decimals: Int): String =
    String.format(Locale.US, "%.${decimals}f", value)

@Composable
private fun PresetSection(onPick: (Double, Double) -> Unit) {
    val presets = listOf(
        "北京" to (39.9042 to 116.4074),
        "上海" to (31.2304 to 121.4737),
        "广州" to (23.1291 to 113.2644),
        "深圳" to (22.5431 to 114.0579),
        "杭州" to (30.2741 to 120.1551),
        "成都" to (30.5728 to 104.0668),
        "西安" to (34.3416 to 108.9398),
        "中国香港" to (22.3193 to 114.1694)
    )
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SectionTitle("快捷位置")
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { (name, point) ->
                    AssistChip(
                        onClick = { onPick(point.first, point.second) },
                        label = { Text(name) },
                        shape = RoundedCornerShape(50),
                        border = AssistChipDefaults.assistChipBorder(enabled = true)
                    )
                }
            }
        }
    }
}

@Composable
private fun ParameterSection(
    config: MockConfig,
    onAltitudeChange: (Double) -> Unit,
    onAccuracyChange: (Float) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onIntervalChange: (Long) -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SectionTitle("模拟参数")

            DoubleField(
                modifier = Modifier.fillMaxWidth(),
                label = "海拔（米）",
                value = config.altitude,
                range = -1000.0..10000.0,
                decimals = 1,
                onValueChange = onAltitudeChange
            )

            SliderRow(
                title = "定位精度",
                valueText = String.format(Locale.US, "%.0f m", config.accuracyMeters),
                value = config.accuracyMeters,
                range = 1f..200f,
                onValueChange = onAccuracyChange
            )

            SliderRow(
                title = "移动速度",
                valueText = String.format(Locale.US, "%.1f m/s（%.1f km/h）", config.speedMps, config.speedMps * 3.6f),
                value = config.speedMps,
                range = 0f..30f,
                onValueChange = onSpeedChange
            )

            SectionTitle("推送间隔")
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(200L, 500L, 1000L, 2000L, 5000L).forEach { interval ->
                    FilterChip(
                        selected = config.intervalMs == interval,
                        onClick = { onIntervalChange(interval) },
                        label = { Text(if (interval < 1000L) "$interval ms" else "${interval / 1000L} s") },
                        shape = RoundedCornerShape(50)
                    )
                }
            }
        }
    }
}

@Composable
private fun SliderRow(
    title: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                valueText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range.start..range.endInclusive,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun JoystickSection(
    checked: Boolean,
    running: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onJoystickChange: (Float, Float) -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    SectionTitle("摇杆移动")
                    Text(
                        text = "开启后按住摇杆，按设定速度连续改变位置",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = checked && running, enabled = running, onCheckedChange = onCheckedChange)
            }
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Joystick(
                    enabled = checked && running,
                    onChanged = onJoystickChange,
                    modifier = Modifier.size(168.dp)
                )
            }
        }
    }
}

@Composable
private fun ControlSection(
    running: Boolean,
    authorized: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            onClick = if (running) onStop else onStart,
            shape = RoundedCornerShape(16.dp)
        ) {
            Text(
                text = if (running) "停止模拟" else "开始模拟",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
        if (!authorized) {
            Text(
                text = "提示：若点击后提示未授权，请先在开发者选项中选择本应用为模拟位置信息应用。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold
    )
}

private const val MAP_WEIGHT = 0.45f
private const val PANEL_WEIGHT = 0.55f

private fun openDeveloperOptions(context: Context) {
    val devIntent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(devIntent) }
        .onFailure {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
}

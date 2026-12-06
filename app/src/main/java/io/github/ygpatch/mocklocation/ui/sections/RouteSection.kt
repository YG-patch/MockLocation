package io.github.ygpatch.mocklocation.ui.sections

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.ygpatch.mocklocation.model.MockConfig
import io.github.ygpatch.mocklocation.model.RoutePlan
import java.util.Locale

/**
 * 路线模拟（fly-to）：设置终点与总时长，开始后位置沿直线按匀速推进，到达后停在终点。
 * 使用方式：先把地图拖到终点，点「把地图中心设为终点」，再把地图拖回起点后点开始。
 */
@Composable
fun RouteSection(
    config: MockConfig,
    route: RoutePlan?,
    routeProgress: Float,
    onStartRoute: (Double, Double, Long) -> Unit,
    onStopRoute: () -> Unit
) {
    var toLatText by remember { mutableStateOf("") }
    var toLngText by remember { mutableStateOf("") }
    var durationSec by remember { mutableLongStateOf(300L) }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "路线模拟（fly-to）",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )

            if (route != null) {
                LinearProgressIndicator(
                    progress = { routeProgress },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = String.format(
                        Locale.US,
                        "行进中 %.0f%% · 终点 %.6f, %.6f",
                        routeProgress * 100f,
                        route.toLat,
                        route.toLng
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onStopRoute,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("取消路线") }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        modifier = Modifier.weight(1f),
                        value = toLatText,
                        onValueChange = { toLatText = it },
                        label = { Text("终点纬度") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        modifier = Modifier.weight(1f),
                        value = toLngText,
                        onValueChange = { toLngText = it },
                        label = { Text("终点经度") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )
                }

                TextButton(
                    onClick = {
                        toLatText = String.format(Locale.US, "%.6f", config.latitude)
                        toLngText = String.format(Locale.US, "%.6f", config.longitude)
                    }
                ) { Text("把地图中心设为终点") }

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(30L to "30 s", 60L to "1 min", 300L to "5 min", 600L to "10 min", 1800L to "30 min")
                        .forEach { (seconds, label) ->
                            FilterChip(
                                selected = durationSec == seconds,
                                onClick = { durationSec = seconds },
                                label = { Text(label) },
                                shape = RoundedCornerShape(50)
                            )
                        }
                }

                val toLat = toLatText.toDoubleOrNull()
                val toLng = toLngText.toDoubleOrNull()
                val valid = toLat != null && toLat in -85.0..85.0 &&
                    toLng != null && toLng in -180.0..180.0

                Button(
                    onClick = {
                        if (toLat != null && toLng != null) {
                            onStartRoute(toLat, toLng, durationSec * 1000L)
                        }
                    },
                    enabled = valid,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("开始路线（起点为当前位置）") }
            }
        }
    }
}

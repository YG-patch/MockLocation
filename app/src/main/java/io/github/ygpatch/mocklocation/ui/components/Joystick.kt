package io.github.ygpatch.mocklocation.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.hypot

/**
 * 方向摇杆：按下并拖动可持续移动模拟位置。
 * 回调 (x, y)：x 右为正，y 上为正，范围 [-1, 1]；松手回调 (0, 0)。
 */
@Composable
fun Joystick(
    enabled: Boolean,
    onChanged: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    val baseColor = MaterialTheme.colorScheme.surfaceVariant
    val ringColor = MaterialTheme.colorScheme.outlineVariant
    val knobColor = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline

    Box(
        modifier = modifier.pointerInput(enabled) {
            if (!enabled) return@pointerInput
            val maxRadius = size.width.coerceAtMost(size.height) / 2f
            detectDragGestures(
                onDragEnd = {
                    knobOffset = Offset.Zero
                    onChanged(0f, 0f)
                },
                onDragCancel = {
                    knobOffset = Offset.Zero
                    onChanged(0f, 0f)
                },
                onDrag = { change, _ ->
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val delta = change.position - center
                    val length = hypot(delta.x.toDouble(), delta.y.toDouble()).toFloat()
                    val clamped = if (length > maxRadius && length > 0f) {
                        Offset(delta.x * maxRadius / length, delta.y * maxRadius / length)
                    } else {
                        delta
                    }
                    knobOffset = clamped
                    onChanged(
                        (clamped.x / maxRadius).coerceIn(-1f, 1f),
                        (-clamped.y / maxRadius).coerceIn(-1f, 1f)
                    )
                }
            )
        },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.width.coerceAtMost(size.height) / 2f
            drawCircle(color = baseColor, radius = radius, center = center)
            drawCircle(color = ringColor, radius = radius, center = center, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()))
            drawCircle(color = knobColor, radius = radius * 0.32f, center = center + knobOffset)
        }
    }
}

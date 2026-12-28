package hu.maus145.dashboard.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.maus145.dashboard.ui.theme.LocalMausColors
import hu.maus145.dashboard.ui.theme.TabularTelemetryStyle
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Modern kapszulás szegmentált választósáv.
 */
@Composable
fun SegmentedPillBar(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val mausColors = LocalMausColors.current

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, mausColors.outlineHairline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEachIndexed { idx, label ->
                val selected = idx == selectedIndex
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelect(idx) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) mausColors.petrol else Color.Transparent
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            style = TabularTelemetryStyle.copy(
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        }
    }
}

/**
 * Kör alakú, ujjal húzható EK2-0939 Rotary PWM forgótárcsa (80–220 ×10 µs).
 */
@Composable
fun RotaryPwmDial(
    pulseX10Us: Int,
    minX10: Int,
    maxX10: Int,
    isD9Protected: Boolean,
    enabled: Boolean,
    onPulseChanged: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val mausColors = LocalMausColors.current
    val trackColor = mausColors.outlineHairline
    val activeColor = if (isD9Protected) mausColors.warning else mausColors.steelCyan
    val fraction = ((pulseX10Us - minX10).toFloat() / (maxX10 - minX10).coerceAtLeast(1)).coerceIn(0f, 1f)
    var lastAngle by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .size(196.dp)
            .pointerInput(enabled, minX10, maxX10) {
                if (!enabled) return@pointerInput
                detectDragGestures(
                    onDragStart = { pos ->
                        val dx = pos.x - size.width / 2f
                        val dy = pos.y - size.height / 2f
                        lastAngle = (atan2(dy, dx) * 180f / PI.toFloat())
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val dx = change.position.x - size.width / 2f
                        val dy = change.position.y - size.height / 2f
                        val rawDeg = (atan2(dy, dx) * 180f / PI.toFloat())
                        // Map 135° (bottom-left) .. 405° (bottom-right) -> 0..1
                        var normDeg = rawDeg
                        if (normDeg < 135f) normDeg += 360f
                        val sweepFrac = ((normDeg - 135f) / 270f).coerceIn(0f, 1f)
                        val nextVal = (minX10 + sweepFrac * (maxX10 - minX10)).roundToInt()
                        onPulseChanged(nextVal)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val inset = 16.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)

            drawArc(
                color = trackColor,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = activeColor,
                startAngle = 135f,
                sweepAngle = 270f * fraction,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round)
            )

            // Knob indicator dot
            val rad = Math.toRadians((135f + 270f * fraction).toDouble())
            val r = arcSize.width / 2f
            val cx = size.width / 2f + (cos(rad) * r).toFloat()
            val cy = size.height / 2f + (sin(rad) * r).toFloat()
            drawCircle(color = Color.White, radius = 8.dp.toPx(), center = Offset(cx, cy))
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "${pulseX10Us * 10} µs",
                style = TabularTelemetryStyle.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "SKÁLA: $pulseX10Us ×10",
                style = TabularTelemetryStyle.copy(fontSize = 11.sp),
                color = activeColor
            )
        }
    }
}

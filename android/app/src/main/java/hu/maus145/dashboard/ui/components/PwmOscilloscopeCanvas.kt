package hu.maus145.dashboard.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import hu.maus145.dashboard.ui.theme.LocalMausColors
import hu.maus145.dashboard.ui.theme.TabularTelemetryStyle

@Composable
fun PwmOscilloscopeCanvas(
    activePulseUs: Int,
    isSweepMode: Boolean,
    modifier: Modifier = Modifier
) {
    val mausColors = LocalMausColors.current
    val waveColor = if (isSweepMode) mausColors.positive else mausColors.steelCyan
    val gridColor = mausColors.outlineHairline

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, mausColors.outlineHairline)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("50 Hz PWM Jelforma (20 ms)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("$activePulseUs µs", style = TabularTelemetryStyle, color = waveColor)
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
            ) {
                for (i in 1..3) {
                    val y = (size.height / 4f) * i
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                }

                val ratio = ((activePulseUs - 600f) / 2000f).coerceIn(0.08f, 0.85f)
                val periodPx = size.width * 0.44f
                val pulsePx = periodPx * ratio
                val highY = size.height * 0.22f
                val lowY = size.height * 0.80f

                val path = Path().apply {
                    var x = 16f
                    moveTo(0f, lowY)
                    repeat(2) {
                        lineTo(x, lowY)
                        lineTo(x, highY)
                        lineTo(x + pulsePx, highY)
                        lineTo(x + pulsePx, lowY)
                        x += periodPx
                    }
                    lineTo(size.width, lowY)
                }
                drawPath(path, waveColor, style = Stroke(width = 4f))
            }
        }
    }
}

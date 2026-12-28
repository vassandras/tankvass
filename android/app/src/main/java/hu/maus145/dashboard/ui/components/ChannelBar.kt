package hu.maus145.dashboard.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hu.maus145.dashboard.ui.theme.LocalMausColors
import hu.maus145.dashboard.ui.theme.TabularTelemetryStyle
import kotlin.math.abs
import kotlin.math.max

@Composable
fun ChannelBar(
    label: String,
    pulseUs: Int,
    barColor: Color,
    modifier: Modifier = Modifier
) {
    val mausColors = LocalMausColors.current
    val clamped = pulseUs.coerceIn(800, 2200)
    val fraction = (clamped - 800) / 1400f // 0.0 .. 1.0, center = 0.5

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            modifier = Modifier.width(104.dp),
            style = TabularTelemetryStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Surface(
            modifier = Modifier
                .weight(1f)
                .height(16.dp),
            shape = RoundedCornerShape(4.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, mausColors.outlineHairline)
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val trackW = maxWidth
                val startFrac = if (fraction >= 0.5f) 0.5f else fraction
                val widthFrac = max(0.015f, abs(fraction - 0.5f))

                Box(
                    modifier = Modifier
                        .offset(x = trackW * startFrac)
                        .width(trackW * widthFrac)
                        .fillMaxHeight()
                        .background(barColor, RoundedCornerShape(2.dp))
                )

                // 1500 µs középjelző
                Box(
                    modifier = Modifier
                        .offset(x = trackW * 0.5f)
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.outline)
                )
            }
        }

        Text(
            text = "$pulseUs µs",
            modifier = Modifier.width(72.dp),
            textAlign = TextAlign.End,
            style = TabularTelemetryStyle
        )
    }
}

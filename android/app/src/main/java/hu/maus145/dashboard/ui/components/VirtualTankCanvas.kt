package hu.maus145.dashboard.ui.components

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.maus145.dashboard.R
import hu.maus145.dashboard.ui.theme.LocalMausColors
import hu.maus145.dashboard.ui.theme.TabularTelemetryStyle
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Betölt egy fekete hátterű felülnézeti sprite-ot, és a #000000 körüli pixeleket átlátszóvá teszi,
 * hogy a taktikai AMOLED rács felett dobozhatás nélkül jelenjen meg.
 */
private fun loadBlackKeyedSprite(resources: Resources, resId: Int, maxDim: Int = 480): ImageBitmap {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeResource(resources, resId, opts)
    var sample = 1
    while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) {
        sample *= 2
    }
    val decodeOpts = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val src = BitmapFactory.decodeResource(resources, resId, decodeOpts)
    val w = src.width
    val h = src.height
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    for (i in pixels.indices) {
        val c = pixels[i]
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        val lum = max(r, max(g, b))
        val alpha = when {
            lum <= 18 -> 0
            lum < 40 -> ((lum - 18) * 255) / 22
            else -> 255
        }
        pixels[i] = (alpha shl 24) or (c and 0x00FFFFFF)
    }
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    out.setPixels(pixels, 0, w, 0, 0, w, h)
    return out.asImageBitmap()
}

/**
 * Nagy, radiális fénnyel kiemelt Hero E-100 „145” színpad valós felülnézeti sprite-okkal.
 */
@Composable
fun HeroTankStage(
    d6Us: Int,
    d7Us: Int,
    d9Us: Int,
    cannonShotCounter: Int,
    isMgFiring: Boolean,
    isEstopActive: Boolean,
    isLandscape: Boolean = false,
    topStartOverlay: (@Composable BoxScope.() -> Unit)? = null,
    bottomEndOverlay: (@Composable BoxScope.() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val mausColors = LocalMausColors.current
    val context = LocalContext.current

    val hullSprite = remember(context) { loadBlackKeyedSprite(context.resources, R.drawable.e100_top_hull) }
    val turretSprite = remember(context) { loadBlackKeyedSprite(context.resources, R.drawable.e100_top_turret) }

    var tankX by remember { mutableFloatStateOf(0f) }
    var tankY by remember { mutableFloatStateOf(0f) }
    var hullAngleDeg by remember { mutableFloatStateOf(-90f) }
    var turretRelDeg by remember { mutableFloatStateOf(0f) }
    var cannonFlash by remember { mutableFloatStateOf(0f) }
    var cannonRecoil by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(cannonShotCounter) {
        if (cannonShotCounter > 0) {
            cannonFlash = 1f
            cannonRecoil = 14f
        }
    }

    LaunchedEffect(d6Us, d7Us, d9Us, isEstopActive) {
        while (true) {
            delay(16L)
            val dt = 0.016f
            val vL = if (isEstopActive) 0f else (d6Us - 1500) / 500f
            val vR = if (isEstopActive) 0f else (d7Us - 1500) / 500f
            val linVel = ((vL + vR) * 0.5f) * 115f
            val angVelDeg = ((vL - vR) * 0.5f) * 125f

            hullAngleDeg = (hullAngleDeg + angVelDeg * dt) % 360f
            val rad = Math.toRadians(hullAngleDeg.toDouble())
            tankX += (cos(rad) * linVel * dt).toFloat()
            tankY += (sin(rad) * linVel * dt).toFloat()

            if (tankX > 150f) tankX = -150f else if (tankX < -150f) tankX = 150f
            if (tankY > 85f) tankY = -85f else if (tankY < -85f) tankY = 85f

            val d9Norm = if (isEstopActive) 0f else (d9Us - 1500) / 100f
            turretRelDeg = (turretRelDeg + d9Norm * 75f * dt) % 360f

            cannonFlash = (cannonFlash - dt * 4.5f).coerceAtLeast(0f)
            cannonRecoil = (cannonRecoil - dt * 34f).coerceAtLeast(0f)
        }
    }

    val gridColor = mausColors.outlineHairline
    val glowColor = mausColors.petrol.copy(alpha = 0.38f)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, mausColors.outlineHairline)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isLandscape) 240.dp else 230.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(glowColor, Color.Transparent),
                        radius = 480f
                    )
                )
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 34.dp.toPx()
                var gx = 0f
                while (gx < size.width) {
                    drawLine(gridColor.copy(alpha = 0.45f), Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1f)
                    gx += step
                }
                var gy = 0f
                while (gy < size.height) {
                    drawLine(gridColor.copy(alpha = 0.45f), Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
                    gy += step
                }

                val cx = size.width / 2f + tankX
                val cy = size.height / 2f + tankY
                drawE100HeroSprites(
                    center = Offset(cx, cy),
                    hullSprite = hullSprite,
                    turretSprite = turretSprite,
                    hullAngleDeg = hullAngleDeg,
                    turretRelDeg = turretRelDeg,
                    cannonRecoil = cannonRecoil,
                    cannonFlash = cannonFlash,
                    isMgFiring = isMgFiring
                )
            }

            // Bal alsó HUD: Irány / Torony / D6-D7
            Text(
                text = "HDG ${((hullAngleDeg % 360 + 360) % 360).roundToInt()}° • TORONY ${((turretRelDeg % 360 + 360) % 360).roundToInt()}° • L:$d6Us R:$d7Us",
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.78f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                style = TabularTelemetryStyle.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Jobb felső Középre ikon
            IconButton(
                onClick = {
                    tankX = 0f
                    tankY = 0f
                    hullAngleDeg = -90f
                    turretRelDeg = 0f
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CenterFocusStrong,
                    contentDescription = "Tank középre állítása",
                    tint = mausColors.steelCyan
                )
            }

            if (topStartOverlay != null) {
                Box(modifier = Modifier.align(Alignment.TopStart).padding(8.dp)) {
                    topStartOverlay()
                }
            }
            if (bottomEndOverlay != null) {
                Box(modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)) {
                    bottomEndOverlay()
                }
            }
        }
    }
}

@Composable
fun VirtualTwoAxisJoystick(
    enabled: Boolean,
    onSticksChanged: (ch1Us: Int, ch2Us: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val mausColors = LocalMausColors.current
    val density = LocalDensity.current
    val maxRadiusPx = with(density) { 46.dp.toPx() }
    var knobX by remember { mutableFloatStateOf(0f) }
    var knobY by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            modifier = Modifier
                .size(144.dp)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectDragGestures(
                        onDragStart = { isDragging = true },
                        onDragEnd = {
                            isDragging = false
                            knobX = 0f
                            knobY = 0f
                            onSticksChanged(1500, 1500)
                        },
                        onDragCancel = {
                            isDragging = false
                            knobX = 0f
                            knobY = 0f
                            onSticksChanged(1500, 1500)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            knobX = (knobX + dragAmount.x).coerceIn(-maxRadiusPx, maxRadiusPx)
                            knobY = (knobY + dragAmount.y).coerceIn(-maxRadiusPx, maxRadiusPx)
                            val ch1 = (1500 - (knobY / maxRadiusPx) * 500f).roundToInt()
                            val ch2 = (1500 + (knobX / maxRadiusPx) * 500f).roundToInt()
                            onSticksChanged(ch1, ch2)
                        }
                    )
                },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.5.dp, if (isDragging) mausColors.steelCyan else mausColors.outlineHairline)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawLine(
                        mausColors.outlineHairline,
                        Offset(16f, size.height / 2f),
                        Offset(size.width - 16f, size.height / 2f)
                    )
                    drawLine(
                        mausColors.outlineHairline,
                        Offset(size.width / 2f, 16f),
                        Offset(size.width / 2f, size.height - 16f)
                    )
                }

                Box(
                    modifier = Modifier
                        .offset { IntOffset(knobX.roundToInt(), knobY.roundToInt()) }
                        .size(48.dp)
                        .background(
                            if (enabled) mausColors.petrol else mausColors.surfaceHigh,
                            CircleShape
                        )
                )
            }
        }
        Text(
            text = "2D Adó Botkormány (CH1 Gáz / CH2 Kormány)",
            style = TabularTelemetryStyle.copy(fontSize = 11.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun DrawScope.drawE100HeroSprites(
    center: Offset,
    hullSprite: ImageBitmap,
    turretSprite: ImageBitmap,
    hullAngleDeg: Float,
    turretRelDeg: Float,
    cannonRecoil: Float,
    cannonFlash: Float,
    isMgFiring: Boolean
) {
    // A sprite-ok felfelé (-90°) néznek, így +90f elforgatással igazodnak a hullAngleDeg-hez.
    val hullRot = hullAngleDeg + 90f
    val hullH = (size.height * 0.62f).roundToInt().coerceAtLeast(140)
    val hullW = ((hullH * hullSprite.width) / hullSprite.height.coerceAtLeast(1))

    translate(center.x, center.y) {
        rotate(hullRot, pivot = Offset.Zero) {
            drawImage(
                image = hullSprite,
                dstOffset = IntOffset(-hullW / 2, -hullH / 2),
                dstSize = IntSize(hullW, hullH)
            )
        }

        val turretH = (hullH * 1.12f).roundToInt()
        val turretW = ((turretH * turretSprite.width) / turretSprite.height.coerceAtLeast(1))
        rotate(hullRot + turretRelDeg, pivot = Offset.Zero) {
            val recoilPx = cannonRecoil * 0.9f
            drawImage(
                image = turretSprite,
                dstOffset = IntOffset(-turretW / 2, (-turretH * 0.54f + recoilPx).roundToInt()),
                dstSize = IntSize(turretW, turretH)
            )

            if (cannonFlash > 0.05f) {
                drawCircle(
                    color = Color(0xFFFFC440).copy(alpha = cannonFlash),
                    radius = 18f * cannonFlash,
                    center = Offset(0f, -turretH * 0.50f + recoilPx)
                )
            }
            if (isMgFiring) {
                drawCircle(
                    color = Color(0xFFFFDC64),
                    radius = 6f,
                    center = Offset(turretW * 0.07f, -turretH * 0.25f)
                )
            }
        }
    }
}

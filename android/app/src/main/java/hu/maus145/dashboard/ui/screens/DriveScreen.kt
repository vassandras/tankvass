package hu.maus145.dashboard.ui.screens

import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import hu.maus145.dashboard.data.DrivingProfileId
import hu.maus145.dashboard.domain.VminAlarmLevel
import hu.maus145.dashboard.protocol.ProtocolConstants
import hu.maus145.dashboard.protocol.TuningFrame
import hu.maus145.dashboard.transport.ConnectionStatus
import hu.maus145.dashboard.transport.TransportMode
import hu.maus145.dashboard.ui.TankUiState
import hu.maus145.dashboard.ui.components.TankScene
import hu.maus145.dashboard.ui.components.TankSceneMode
import hu.maus145.dashboard.ui.components.rememberTankSceneState
import hu.maus145.dashboard.ui.components.stopMessage
import hu.maus145.dashboard.ui.theme.LocalMausColors
import hu.maus145.dashboard.ui.theme.MausIcons
import hu.maus145.dashboard.ui.theme.TabularTelemetryStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private val STICK_SIZE = 136.dp
private val KNOB_SIZE = 56.dp
private const val KNOB_TRAVEL = 38
private const val STICK_DEADZONE = 0.08f

/** 3. Vezérlés: teljes képernyős, fekvő nézet két botkormánnyal. Telefonról egyelőre csak a szimulátor vezethető. */
@Composable
fun DriveScreen(
    uiState: TankUiState,
    onExit: () -> Unit,
    onDriveStick: (steer: Float, throttle: Float) -> Unit,
    onAimStick: (turret: Float, gun: Float) -> Unit,
    onCenterTurret: () -> Unit,
    onFireCannon: () -> Unit,
    onMgHoldChanged: (Boolean) -> Unit,
    onEngineSound: () -> Unit,
    onApplyProfile: (DrivingProfileId) -> Unit,
    onUpdateTuning: (DrivingProfileId, TuningFrame) -> Unit,
    onTriggerEstop: () -> Unit,
    onReleaseEstop: () -> Unit
) {
    LandscapeFullScreen()
    BackHandler(onBack = onExit)

    val mausColors = LocalMausColors.current
    val telemetry = uiState.telemetry
    val tuning = uiState.settings.activeTuning
    val isSimulator = uiState.transportMode == TransportMode.SIMULATOR
    val canDrive = isSimulator && !uiState.isEstopActive
    val leftPct = trackPct(telemetry.d6Us, tuning.revLeft)
    val rightPct = trackPct(telemetry.d7Us, tuning.revRight)
    var showSettings by remember { mutableStateOf(false) }

    val scene = rememberTankSceneState(TankSceneMode.DRIVE)
    LaunchedEffect(scene.isReady, leftPct, rightPct, telemetry.turretDeg, telemetry.gunDeg) {
        scene.update(leftPct, rightPct, telemetry.turretDeg ?: 0f, telemetry.gunDeg ?: 0f)
    }
    LaunchedEffect(scene.isReady, uiState.isMgFiring) { scene.machineGun(uiState.isMgFiring) }
    val shotsAtOpen = remember { uiState.cannonShotCounter }
    LaunchedEffect(uiState.cannonShotCounter) { if (uiState.cannonShotCounter > shotsAtOpen) scene.fire() }

    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val hasRoomForAngles = maxWidth >= 780.dp
        TankScene(
            scene,
            Modifier.fillMaxSize().semantics { contentDescription = "A vezetett E-100 térbeli képe" }
        )
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout)) {
            Row(
                Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RoundAction(MausIcons.Back, "Vissza a főoldalra", onExit)
                StatusPill(uiState)
            }

            if (isSimulator && hasRoomForAngles) {
                HudPanel(Modifier.align(Alignment.TopCenter).padding(top = 10.dp).height(48.dp), CircleShape) {
                    HudNumber("Irány ${scene.headingDeg ?: 0}°", MaterialTheme.colorScheme.onSurfaceVariant)
                    HudNumber("Torony ${(telemetry.turretDeg ?: 0f).roundToInt()}°", mausColors.accent)
                    HudNumber("Löveg ${(telemetry.gunDeg ?: 0f).roundToInt()}°")
                }
            }

            Row(
                Modifier.align(Alignment.TopEnd).padding(end = 12.dp, top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RoundAction(MausIcons.Sliders, "Gyors beállítások", { showSettings = !showSettings })
                Button(
                    onClick = onTriggerEstop,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = mausColors.error, contentColor = mausColors.onError),
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    modifier = Modifier.height(48.dp)
                ) { Text("VÉSZSTOP", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
            }

            NoticePill(uiState, onReleaseEstop)

            HudPanel(Modifier.align(Alignment.BottomStart).padding(start = 170.dp, bottom = 14.dp), RoundedCornerShape(10.dp)) {
                Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HudNumber("Bal ${leftPct.roundToInt()}%")
                    HudNumber("Jobb ${rightPct.roundToInt()}%")
                }
            }
            Joystick(
                icon = MausIcons.Move,
                description = "Menet, bal botkormány",
                enabled = canDrive,
                onMove = onDriveStick,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 10.dp)
            )
            Joystick(
                icon = MausIcons.Aim,
                description = "Torony és löveg, jobb botkormány",
                enabled = canDrive,
                onMove = onAimStick,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 10.dp)
            )

            WeaponButtons(uiState, isSimulator, onFireCannon, onMgHoldChanged, onEngineSound, onCenterTurret)

            if (showSettings) {
                QuickSettings(
                    uiState = uiState,
                    onApplyProfile = onApplyProfile,
                    onUpdateTuning = onUpdateTuning,
                    modifier = Modifier.align(Alignment.TopEnd).padding(end = 12.dp, top = 66.dp)
                )
            }
        }
    }
}

/** A képernyő idejére fekvő tájolás és rejtett rendszersávok. */
@Composable
private fun LandscapeFullScreen() {
    val activity = LocalActivity.current ?: return
    DisposableEffect(activity) {
        val bars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            bars.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
}

@Composable
private fun StatusPill(uiState: TankUiState) {
    val mausColors = LocalMausColors.current
    val telemetry = uiState.telemetry
    val isSimulator = uiState.transportMode == TransportMode.SIMULATOR
    val isLinkUp = isSimulator || uiState.health.status == ConnectionStatus.CONNECTED
    val amps = telemetry.leftAmps?.let { left -> telemetry.rightAmps?.let { left + it } }
    HudPanel(Modifier.height(48.dp), RoundedCornerShape(10.dp)) {
        when {
            isSimulator -> HudNumber("SZIM", mausColors.warning)
            isLinkUp -> HudNumber("ÉLES", mausColors.positive)
            else -> HudNumber("NINCS KAPCSOLAT", mausColors.error)
        }
        if (isLinkUp) {
            HudNumber(
                hudReading(uiState.calibratedVbat.takeIf { it > 0f }, "%.1f V"),
                when (uiState.vminAlarm) {
                    VminAlarmLevel.CRITICAL -> mausColors.error
                    VminAlarmLevel.WARNING, VminAlarmLevel.WRONG_BATTERY -> mausColors.warning
                    VminAlarmLevel.OK, VminAlarmLevel.NO_DATA -> MaterialTheme.colorScheme.onSurface
                }
            )
            HudNumber(hudReading(amps, "%.1f A"))
            HudNumber(hudReading(telemetry.driveTempC, "%.0f °C"))
        }
    }
}

@Composable
private fun BoxScope.NoticePill(uiState: TankUiState, onReleaseEstop: () -> Unit) {
    val mausColors = LocalMausColors.current
    val place = Modifier.align(Alignment.TopCenter).padding(top = 66.dp)
    val stop = stopMessage(uiState)
    val (text, color, textColor) = when {
        stop != null -> {
            Surface(place, CircleShape, color = mausColors.stopSurface, border = BorderStroke(1.dp, mausColors.error)) {
                Row(
                    Modifier.padding(start = 18.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column {
                        Text("A tank leállt", style = MaterialTheme.typography.labelLarge, color = mausColors.onStopSurface)
                        Text(stop, style = MaterialTheme.typography.bodySmall, color = mausColors.onStopSurface)
                    }
                    Button(
                        onClick = onReleaseEstop,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = mausColors.onStopSurface, contentColor = mausColors.stopSurface),
                        modifier = Modifier.height(48.dp)
                    ) { Text("Feloldás") }
                }
            }
            return
        }
        uiState.virtualCh3KillActive -> Triple("A Futaba CH3 leállító aktív", mausColors.stopSurface, mausColors.onStopSurface)
        uiState.telemetry.driveOn == false -> Triple("A hajtás ki van kapcsolva", mausColors.warning, mausColors.onAccent)
        uiState.transportMode == TransportMode.HC05_LIVE ->
            Triple("Éles módban a Futaba vezet, a botkormányok itt tiltva vannak", mausColors.petrol, Color.White)
        uiState.isReverseHeld -> Triple("Tolatás előtt 2 másodperc szünet", mausColors.warning, mausColors.onAccent)
        else -> return
    }
    Surface(place, CircleShape, color = color) {
        Text(text, Modifier.padding(horizontal = 18.dp, vertical = 10.dp), style = MaterialTheme.typography.labelLarge, color = textColor)
    }
}

@Composable
private fun BoxScope.WeaponButtons(
    uiState: TankUiState,
    isSimulator: Boolean,
    onFireCannon: () -> Unit,
    onMgHoldChanged: (Boolean) -> Unit,
    onEngineSound: () -> Unit,
    onCenterTurret: () -> Unit
) {
    val mausColors = LocalMausColors.current
    val enabled = !uiState.isEstopActive
    Surface(
        onClick = onFireCannon,
        enabled = enabled,
        shape = CircleShape,
        color = mausColors.error,
        contentColor = mausColors.onError,
        border = BorderStroke(2.dp, mausColors.onStopSurface),
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 166.dp, bottom = 14.dp)
            .size(76.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .semantics { contentDescription = "128 mm-es ágyú" }
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(MausIcons.Fire, contentDescription = null, Modifier.size(22.dp))
            Text("128 mm", style = MaterialTheme.typography.labelMedium)
        }
    }

    HoldRoundButton(
        enabled = enabled,
        isActive = uiState.isMgFiring,
        onHoldChanged = onMgHoldChanged,
        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 250.dp, bottom = 14.dp)
    )

    Box(Modifier.align(Alignment.BottomEnd).padding(end = 236.dp, bottom = 82.dp)) {
        RoundAction(MausIcons.Power, "Motorhang indítása vagy leállítása", onEngineSound, enabled)
    }
    if (isSimulator) {
        Surface(
            onClick = onCenterTurret,
            enabled = enabled,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 180.dp, bottom = 100.dp)
                .size(48.dp)
                .semantics { contentDescription = "Torony középre" }
        ) {
            Box(contentAlignment = Alignment.Center) { HudNumber("0°") }
        }
    }
}

/** Géppuska: csak nyomva tartás alatt szól, elengedésre és megszakításra is leáll (R04). */
@Composable
private fun HoldRoundButton(enabled: Boolean, isActive: Boolean, onHoldChanged: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val mausColors = LocalMausColors.current
    val currentOnHold by rememberUpdatedState(onHoldChanged)
    Column(
        modifier = modifier
            .size(56.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .background(if (isActive) mausColors.accent else mausColors.petrol, CircleShape)
            .border(1.dp, mausColors.accent, CircleShape)
            .semantics { contentDescription = "MG-34 géppuska, tartsd nyomva" }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    currentOnHold(true)
                    try {
                        do {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                        } while (change != null && change.pressed)
                    } finally {
                        currentOnHold(false)
                    }
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        val tint = if (isActive) mausColors.onAccent else Color.White
        Icon(MausIcons.Bolt, contentDescription = null, Modifier.size(18.dp), tint = tint)
        Text("MG", style = MaterialTheme.typography.labelMedium, color = tint)
    }
}

/** Botkormány. Elengedéskor, tiltáskor és megszakításkor is középre áll, és semlegest küld (R04). */
@Composable
private fun Joystick(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    onMove: (x: Float, y: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val mausColors = LocalMausColors.current
    val currentOnMove by rememberUpdatedState(onMove)
    var knob by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier
            .size(STICK_SIZE)
            .alpha(if (enabled) 1f else 0.45f)
            .systemGestureExclusion()
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f), CircleShape)
            .border(2.dp, MaterialTheme.colorScheme.secondary, CircleShape)
            .semantics { contentDescription = description }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                fun moveTo(position: Offset) {
                    var x = (position.x / size.width - 0.5f) * 3f
                    var y = (0.5f - position.y / size.height) * 3f
                    val distance = hypot(x, y)
                    if (distance > 1f) {
                        x /= distance
                        y /= distance
                    }
                    if (abs(x) < STICK_DEADZONE) x = 0f
                    if (abs(y) < STICK_DEADZONE) y = 0f
                    knob = Offset(x, y)
                    currentOnMove(x, y)
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    try {
                        moveTo(down.position)
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            moveTo(change.position)
                            change.consume()
                        }
                    } finally {
                        knob = Offset.Zero
                        currentOnMove(0f, 0f)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .offset(x = (knob.x * KNOB_TRAVEL).dp, y = (-knob.y * KNOB_TRAVEL).dp)
                .size(KNOB_SIZE)
                .background(mausColors.petrol, CircleShape)
                .border(2.dp, mausColors.accent, CircleShape),
            contentAlignment = Alignment.Center
        ) { Icon(icon, contentDescription = null, tint = Color.White) }
    }
}

@Composable
private fun QuickSettings(
    uiState: TankUiState,
    onApplyProfile: (DrivingProfileId) -> Unit,
    onUpdateTuning: (DrivingProfileId, TuningFrame) -> Unit,
    modifier: Modifier = Modifier
) {
    val mausColors = LocalMausColors.current
    val tuning = uiState.settings.activeTuning
    var speedPct by remember(tuning.maxSpeedPct) { mutableFloatStateOf(tuning.maxSpeedPct.toFloat()) }
    Surface(
        modifier = modifier.width(280.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(DrivingProfileId.INDOOR to "Beltéri 35%", DrivingProfileId.OUTDOOR to "Kültéri 60%").forEach { (id, name) ->
                    val isSelected = uiState.settings.activeProfile == id
                    Button(
                        onClick = { onApplyProfile(id) },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSelected) mausColors.petrol else mausColors.surfaceHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        border = BorderStroke(1.dp, if (isSelected) mausColors.accent else MaterialTheme.colorScheme.outline),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text(name, maxLines = 1) }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Végsebesség", style = MaterialTheme.typography.bodyMedium)
                HudNumber("${speedPct.roundToInt()}%")
            }
            Slider(
                value = speedPct,
                onValueChange = { speedPct = it },
                onValueChangeFinished = {
                    onUpdateTuning(DrivingProfileId.CUSTOM, tuning.copy(maxSpeedPct = speedPct.roundToInt()))
                },
                valueRange = ProtocolConstants.MAX_SPD_MIN.toFloat()..ProtocolConstants.MAX_SPD_MAX.toFloat()
            )
            Text(
                "A firmware 60% fölé nem enged.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RoundAction(icon: ImageVector, description: String, onClick: () -> Unit, enabled: Boolean = true) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.size(48.dp).alpha(if (enabled) 1f else 0.45f)
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = description, Modifier.size(20.dp)) }
    }
}

@Composable
private fun HudPanel(modifier: Modifier, shape: Shape, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier,
        shape = shape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) { content() }
    }
}

@Composable
private fun HudNumber(text: String, color: Color = MaterialTheme.colorScheme.onSurface) {
    Text(text, maxLines = 1, softWrap = false, style = TabularTelemetryStyle, color = color)
}

/** A szervójel előjeles százaléka; a fordított bekötésű oldalt visszafordítja. */
private fun trackPct(us: Int, isReversed: Boolean): Float = (us - 1500) / 5f * if (isReversed) -1 else 1

private fun hudReading(value: Float?, format: String): String =
    if (value == null) "–" else String.format(Locale.forLanguageTag("hu-HU"), format, value)

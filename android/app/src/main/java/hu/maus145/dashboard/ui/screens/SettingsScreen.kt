package hu.maus145.dashboard.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import hu.maus145.dashboard.data.DrivingProfileId
import hu.maus145.dashboard.data.ProfilePresets
import hu.maus145.dashboard.data.TurretHomeMode
import hu.maus145.dashboard.domain.BatteryEstimator
import hu.maus145.dashboard.protocol.AuxCh3Mode
import hu.maus145.dashboard.protocol.AuxCh4Mode
import hu.maus145.dashboard.protocol.MixMode
import hu.maus145.dashboard.protocol.ProtocolConstants
import hu.maus145.dashboard.protocol.TuningFrame
import hu.maus145.dashboard.ui.TankUiState
import hu.maus145.dashboard.ui.components.SegmentedPillBar
import hu.maus145.dashboard.ui.theme.LocalMausColors
import hu.maus145.dashboard.ui.theme.TabularTelemetryStyle
import java.util.Locale
import kotlin.math.roundToInt

private val HU: Locale = Locale.forLanguageTag("hu-HU")

/** 2. Beállítások: profil, négy csúszka, a ritkán használt elemek a zárt Haladó részben. */
@Composable
fun SettingsScreen(
    uiState: TankUiState,
    onUpdateTuning: (TuningFrame) -> Unit,
    onApplyProfile: (DrivingProfileId) -> Unit,
    onUpdateVoltageCalibration: (Float) -> Unit,
    onUpdateTurretHomeMode: (TurretHomeMode) -> Unit,
    onZeroTurretReference: () -> Unit,
    modifier: Modifier = Modifier
) {
    val mausColors = LocalMausColors.current
    val settings = uiState.settings
    val tuning = settings.activeTuning

    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Vezetési profil", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            Text(
                text = if (uiState.isSyncingTuning) "Küldés…" else "Szinkronban",
                style = MaterialTheme.typography.labelLarge,
                color = if (uiState.isSyncingTuning) mausColors.warning else mausColors.positive
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DrivingProfileId.entries.forEach { id ->
                val maxSpeed = when (id) {
                    DrivingProfileId.INDOOR -> ProfilePresets.INDOOR.maxSpeedPct
                    DrivingProfileId.OUTDOOR -> ProfilePresets.OUTDOOR.maxSpeedPct
                    DrivingProfileId.CUSTOM -> settings.customProfile?.maxSpeedPct
                }
                ProfileCard(
                    name = id.displayName,
                    note = maxSpeed?.let { "max. $it%" } ?: "saját",
                    isSelected = settings.activeProfile == id,
                    onClick = { onApplyProfile(id) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        SettingsCard {
            SettingSlider(
                label = "Végsebesség",
                note = "A firmware ${ProtocolConstants.MAX_SPD_MAX}% fölé nem enged.",
                value = tuning.maxSpeedPct.toFloat(),
                range = ProtocolConstants.MAX_SPD_MIN.toFloat()..ProtocolConstants.MAX_SPD_MAX.toFloat(),
                format = ::percent,
                onCommit = { onUpdateTuning(tuning.copy(maxSpeedPct = it.roundToInt())) }
            )
            SettingSlider(
                label = "Gyorsulás",
                note = "Kisebb érték: lágyabb indulás.",
                value = tuning.slewRatePct.toFloat(),
                range = 1f..100f,
                format = ::percent,
                onCommit = { onUpdateTuning(tuning.copy(slewRatePct = it.roundToInt())) }
            )
            SettingSlider(
                label = "Kormányzás ereje",
                note = "Kisebb érték: nagyobb fordulókör.",
                value = tuning.mixRatioPct.toFloat(),
                range = 20f..100f,
                format = ::percent,
                onCommit = { onUpdateTuning(tuning.copy(mixRatioPct = it.roundToInt())) }
            )
            SettingSlider(
                label = "Egyenesfutás",
                note = "Ha balra húz, növeld; ha jobbra, csökkentsd.",
                value = tuning.ch2TrimUs.toFloat(),
                range = -100f..100f,
                format = ::signedMicros,
                onCommit = { onUpdateTuning(tuning.copy(ch2TrimUs = it.roundToInt())) }
            )
        }
        Text(
            "Az első három csúszka és a holtsáv az Egyéni profilba menti az értékét. Az Egyenesfutás és a többi haladó beállítás minden profilban közös.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        AdvancedSettings(uiState, onUpdateTuning, onUpdateVoltageCalibration, onUpdateTurretHomeMode, onZeroTurretReference)
    }
}

@Composable
private fun AdvancedSettings(
    uiState: TankUiState,
    onUpdateTuning: (TuningFrame) -> Unit,
    onUpdateVoltageCalibration: (Float) -> Unit,
    onUpdateTurretHomeMode: (TurretHomeMode) -> Unit,
    onZeroTurretReference: () -> Unit
) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    val tuning = uiState.settings.activeTuning

    SettingsCard {
        Row(
            Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clickable(role = Role.Button) { isOpen = !isOpen }
                .semantics { stateDescription = if (isOpen) "nyitva" else "zárva" },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Haladó", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Motorirány, távirányító, mérés, torony",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(if (isOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
        }
        if (!isOpen) return@SettingsCard

        ToggleRow("Bal motor forgásiránya fordítva", tuning.revLeft) { onUpdateTuning(tuning.copy(revLeft = it)) }
        ToggleRow("Jobb motor forgásiránya fordítva", tuning.revRight) { onUpdateTuning(tuning.copy(revRight = it)) }

        SectionTitle("Futaba távirányító")
        SettingSlider(
            label = "Holtsáv",
            note = "Ennyi elmozdulásig a kar középen állónak számít.",
            value = tuning.deadbandUs.toFloat(),
            range = 0f..50f,
            format = { "±${it.roundToInt()} µs" },
            onCommit = { onUpdateTuning(tuning.copy(deadbandUs = it.roundToInt())) }
        )
        SettingSlider(
            label = "Gázkar középállása",
            note = "Menet közben eltolja a gázt.",
            value = tuning.ch1TrimUs.toFloat(),
            range = -100f..100f,
            format = ::signedMicros,
            onCommit = { onUpdateTuning(tuning.copy(ch1TrimUs = it.roundToInt())) }
        )
        ChoiceRow("Vezetés", listOf("Egy karral", "Két karral"), tuning.mixMode.let { if (it == MixMode.SINGLE_STICK) 0 else 1 }) {
            onUpdateTuning(tuning.copy(mixMode = if (it == 0) MixMode.SINGLE_STICK else MixMode.DUAL_STICK))
        }
        ToggleRow("Gáz és kormány csatorna felcserélve", tuning.swapCh1Ch2) { onUpdateTuning(tuning.copy(swapCh1Ch2 = it)) }
        ChoiceRow("3. csatorna", listOf("Leállító", "Fail-Safe"), if (tuning.auxCh3 == AuxCh3Mode.KILL_SWITCH) 0 else 1) {
            onUpdateTuning(tuning.copy(auxCh3 = if (it == 0) AuxCh3Mode.KILL_SWITCH else AuxCh3Mode.FAILSAFE_ARM))
        }
        ChoiceRow("4. csatorna", listOf("Hang", "Torony"), if (tuning.auxCh4 == AuxCh4Mode.TBS5_SOUND_TRIGGER) 0 else 1) {
            onUpdateTuning(tuning.copy(auxCh4 = if (it == 0) AuxCh4Mode.TBS5_SOUND_TRIGGER else AuxCh4Mode.TURRET_SPINDLE_D9))
        }

        SectionTitle("Akkumérés")
        SettingSlider(
            label = "Feszültség szorzója",
            note = "Multiméterrel mért érték osztva az appban látottal.",
            value = uiState.settings.vCalFactor,
            range = BatteryEstimator.VCAL_MIN..BatteryEstimator.VCAL_MAX,
            format = { String.format(HU, "%.2f×", it) },
            onCommit = onUpdateVoltageCalibration
        )

        SectionTitle("Torony")
        ChoiceRow("Középre állás", listOf("Szervó", "Időzített"), uiState.settings.turretHomeMode.ordinal) {
            onUpdateTurretHomeMode(TurretHomeMode.entries[it])
        }
        OutlinedButton(onClick = onZeroTurretReference, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)) {
            Text("A mostani állás legyen 0°")
        }
    }
}

private fun percent(value: Float) = "${value.roundToInt()}%"

private fun signedMicros(value: Float) = value.roundToInt().let { if (it > 0) "+$it µs" else "$it µs" }

@Composable
private fun ProfileCard(name: String, note: String, isSelected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val mausColors = LocalMausColors.current
    Surface(
        onClick = onClick,
        modifier = modifier.semantics { selected = isSelected },
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, if (isSelected) mausColors.accent else mausColors.outlineHairline)
    ) {
        Column(Modifier.defaultMinSize(minHeight = 64.dp).padding(12.dp), verticalArrangement = Arrangement.Center) {
            Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            Text(note, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, LocalMausColors.current.outlineHairline)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
    }
}

@Composable
private fun SectionTitle(text: String) =
    Text(text, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall, color = LocalMausColors.current.accent)

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun ChoiceRow(label: String, options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        SegmentedPillBar(options, selectedIndex, onSelect)
    }
}

/** Húzás közben csak a kijelzés változik; az érték elengedéskor mentődik és megy a vezérlőnek. */
@Composable
private fun SettingSlider(
    label: String,
    note: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    format: (Float) -> String,
    onCommit: (Float) -> Unit
) {
    val mausColors = LocalMausColors.current
    var shown by remember(value) { mutableFloatStateOf(value) }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text(format(shown), style = TabularTelemetryStyle, color = mausColors.accent)
        }
        Slider(
            value = shown,
            onValueChange = { shown = it },
            onValueChangeFinished = { onCommit(shown) },
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = mausColors.accent,
                activeTrackColor = mausColors.petrol,
                inactiveTrackColor = MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier.semantics {
                contentDescription = label
                stateDescription = format(shown)
            }
        )
        Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

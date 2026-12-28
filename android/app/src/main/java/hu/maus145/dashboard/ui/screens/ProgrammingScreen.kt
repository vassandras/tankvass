package hu.maus145.dashboard.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.maus145.dashboard.ui.TankUiState
import hu.maus145.dashboard.ui.components.SegmentedPillBar
import hu.maus145.dashboard.ui.theme.LocalMausColors
import hu.maus145.dashboard.ui.theme.TabularTelemetryStyle
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProgrammingScreen(
    uiState: TankUiState,
    onTeachNeutral: () -> Unit,
    onTeachNextStep: (Int) -> Unit,
    onTeachSkipSound: (Int) -> Unit,
    onTeachReadjustment: () -> Unit,
    onSendProgPulseD12: () -> Unit,
    onRefreshUsbDevices: () -> Unit,
    onFlashFirmware: (deviceId: Int, hexContent: String, baudRate: Int) -> Unit,
    servicePanel: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val mausColors = LocalMausColors.current
    val context = LocalContext.current

    var param1 by remember { mutableIntStateOf(1) }
    var param2 by remember { mutableIntStateOf(1) }
    var param3 by remember { mutableIntStateOf(2) }
    var simTriggerParam by remember { mutableIntStateOf(0) }
    var simRunId by remember { mutableIntStateOf(0) }
    var ledLit by remember { mutableStateOf(false) }
    var ledLog by remember { mutableStateOf("Válassz paramétert és indítsd a LED próbát.") }

    LaunchedEffect(simRunId) {
        if (simRunId == 0 || simTriggerParam == 0) return@LaunchedEffect
        val targetVal = when (simTriggerParam) { 1 -> param1; 2 -> param2; else -> param3 }
        suspend fun blink(count: Int, label: String) {
            ledLog = label
            repeat(count) { ledLit = true; delay(180L); ledLit = false; delay(180L) }
            delay(300L)
        }
        blink(2, "Bekapcsolás + Prog: 2× belépő villanás…")
        blink(simTriggerParam, "Paraméter #$simTriggerParam ($simTriggerParam×)…")
        blink(targetVal, "Érték #$targetVal ($targetVal×)…")
        blink(2, "Mentve: Lassú duplavillanás!")
        ledLog = "Kész — Paraméter #$simTriggerParam = #$targetVal."
    }

    var wizStep by remember { mutableIntStateOf(1) }
    var wizSoundPos by remember { mutableIntStateOf(1) }
    var wizSoundsDone by remember { mutableStateOf(setOf<Int>()) }

    var expandGuide by remember { mutableStateOf(false) }
    var progTab by remember { mutableIntStateOf(if (uiState.autoExpandUsbFlash) 1 else 0) }

    var selectedBaudRate by remember { mutableIntStateOf(0) } // 0 = Auto (115200 -> 57600)
    var selectedHexName by remember { mutableStateOf<String?>(null) }
    var selectedHexContent by remember { mutableStateOf<String?>(null) }
    var selectedUsbDeviceId by remember { mutableIntStateOf(-1) }

    LaunchedEffect(uiState.autoExpandUsbFlash) {
        if (uiState.autoExpandUsbFlash) {
            progTab = 1
        }
    }

    LaunchedEffect(progTab) {
        if (progTab == 1) {
            onRefreshUsbDevices()
            if (selectedHexContent == null) {
                runCatching { context.assets.open("firmware/maus_145_bridge.hex").bufferedReader().use { it.readText() } }
                    .onSuccess { selectedHexContent = it; selectedHexName = "Beépített E-100 .hex" }
            }
        }
    }

    val hexPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.onSuccess { text ->
                if (!text.isNullOrBlank()) {
                    selectedHexContent = text
                    selectedHexName = uri.lastPathSegment ?: "kiválasztott.hex"
                }
            }
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SegmentedPillBar(
            options = listOf("Hangmodul", "Arduino USB", "Szerviz"),
            selectedIndex = progTab,
            onSelect = { progTab = it }
        )

        if (progTab == 0) {
        // 1. Modern 1–2–3–4 Stepper Betanító Varázsló (D18)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, mausColors.outlineHairline)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "TBS5 II Betanító Varázsló",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Text("CH1: ${uiState.telemetry.ch1Us} µs", style = TabularTelemetryStyle, color = mausColors.positive)
                }

                // 4-lépéses vizuális stepper csík
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("1. Semleges", "2. Gyorsítás", "3. Teljes", "4. Hangok").forEachIndexed { idx, lbl ->
                        val stepNo = idx + 1
                        val active = wizStep == stepNo
                        val done = wizStep > stepNo
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            color = when {
                                active -> mausColors.petrol
                                done -> mausColors.positive.copy(alpha = 0.22f)
                                else -> MaterialTheme.colorScheme.background
                            },
                            border = BorderStroke(1.dp, if (active) mausColors.steelCyan else mausColors.outlineHairline)
                        ) {
                            Text(
                                text = lbl,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp),
                                style = TabularTelemetryStyle.copy(
                                    fontSize = 10.sp,
                                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }

                Text(
                    text = when (wizStep) {
                        1 -> "Állítsd a Futaba gázkart semlegesbe (1500 µs), majd nyomd meg a gombot (Prog 1 sípszóig)."
                        2 -> "Mozdítsd a fizikai Futaba gázkart a gyorsítási pontra (~1560 µs), majd küldd a D8 triggert."
                        3 -> "Húzd a fizikai Futaba gázkart teljes gázra, majd küldd a D8 triggert."
                        else -> "Pos $wizSoundPos hang rögzítése (${wizSoundsDone.size}/5 kész; Pos 11–12 gyári hangerő)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            when (wizStep) {
                                1 -> { onTeachNeutral(); wizStep = 2 }
                                2 -> { onTeachNextStep(1); wizStep = 3 }
                                3 -> { onTeachNextStep(1); wizStep = 4; wizSoundPos = 1 }
                                else -> {
                                    onTeachNextStep(wizSoundPos)
                                    wizSoundsDone = wizSoundsDone + wizSoundPos
                                    if (wizSoundPos < 5) wizSoundPos += 1
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = mausColors.petrol, contentColor = Color.White),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(
                            text = when (wizStep) {
                                1 -> "Semleges →"
                                2 -> "Gyorsítási pont →"
                                3 -> "Teljes gáz →"
                                else -> "Pos $wizSoundPos rögzítése"
                            },
                            color = Color.White
                        )
                    }

                    if (wizStep == 4) {
                        OutlinedButton(
                            onClick = {
                                onTeachSkipSound(wizSoundPos)
                                if (wizSoundPos < 5) wizSoundPos += 1
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) { Text("Kihagyás") }

                        OutlinedButton(
                            onClick = { (6..10).forEach { onTeachSkipSound(it) } },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) { Text("Pos 6–10 átugrása") }
                    }

                    OutlinedButton(
                        onClick = {
                            wizStep = 1; wizSoundPos = 1; wizSoundsDone = emptySet()
                            onTeachReadjustment()
                        },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) { Text("Readjustment") }

                    OutlinedButton(
                        onClick = onSendProgPulseD12,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) { Text("Prog gomb (D12)") }
                }
                Text(
                    text = "Benedini TBS5 II programozás: a D8 láb adja az 1–12. Encoder PWM jelet (Teach), a fizikai Prog gomb helyett pedig opcionálisan a D12 láb (optocsatolóval) adja a 250 ms-os Prog impulzust.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 2. TBS5 II Paraméter-asszisztens (#1–#3)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, mausColors.outlineHairline)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Paraméter-asszisztens (#1–#3)", style = MaterialTheme.typography.titleMedium)
                    Box(
                        modifier = Modifier.size(14.dp).background(
                            if (ledLit) mausColors.positive else MaterialTheme.colorScheme.outline,
                            CircleShape
                        )
                    )
                }

                SegmentedPillBar(listOf("#1 Enc", "#1 Dig", "#1 Tog"), param1 - 1, { param1 = it + 1 })
                SegmentedPillBar(listOf("#2 Nincs", "#2 Fény"), param2 - 1, { param2 = it + 1 })
                SegmentedPillBar(listOf("#3 OIL", "#3 WATER"), param3 - 1, { param3 = it + 1 })

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { simTriggerParam = 1; simRunId += 1 }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("#1 LED") }
                    OutlinedButton(onClick = { simTriggerParam = 2; simRunId += 1 }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("#2 LED") }
                    OutlinedButton(onClick = { simTriggerParam = 3; simRunId += 1 }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("#3 LED") }
                }
                Text(ledLog, style = TabularTelemetryStyle, color = mausColors.steelCyan)
            }
        }

        // 3. Összecsukható Beállítási & MODELCRAFT ESC Segédlet
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, mausColors.outlineHairline)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { expandGuide = !expandGuide }.defaultMinSize(minHeight = 48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Beállítási & MODELCRAFT ESC Segédlet", style = MaterialTheme.typography.titleMedium)
                    Icon(if (expandGuide) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null)
                }
                if (expandGuide) {
                    GuideBlock("1. Futaba R617FS", "Kizárólag FASST 7CH Mode! CH3 Fail-Safe legyen 1000 µs.")
                    GuideBlock("2. MODELCRAFT ESC Gázút", "Teljes gáz (2000 µs) bekapcsolás → sípszó → Teljes fék (1000 µs) → sípszó → Semleges (1500 µs).")
                    GuideBlock("3. TBS5 II LED & Readjustment", "Bekapcsoláskor 1 villanás = Encoder. Elcsúszásnál: Readjustment gomb + Prog 3 villanásig.")
                    GuideBlock("4. 3000 KV & D9 Protokoll", "Emelt lánctalppal Beltéri 35% profillal indíts. D9 orsót N=1500 µs → 1400–1600 µs-ban teszteld.")
                }
            }
        }
        } else if (progTab == 1) {
        // 4. Teljes képernyős, azonnal nyitott USB-OTG Arduino Firmware Telepítő
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, mausColors.outlineHairline)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Arduino Firmware Telepítő (USB-OTG)", style = MaterialTheme.typography.titleMedium)
                    SegmentedPillBar(
                        options = listOf("Auto (Plug & Play)", "Uno 115200", "Nano 57600"),
                        selectedIndex = when (selectedBaudRate) { 0 -> 0; 115200 -> 1; else -> 2 },
                        onSelect = { selectedBaudRate = when (it) { 0 -> 0; 1 -> 115200; else -> 57600 } }
                    )

                    if (selectedHexContent != null) {
                        Text(
                            text = "✓ ${selectedHexName ?: "Beépített E-100 .hex"} betöltve (${selectedHexContent!!.length} B)",
                            style = TabularTelemetryStyle.copy(fontSize = 11.sp),
                            color = mausColors.positive
                        )
                    } else {
                        Text(
                            text = "Nincs beépített firmware: a korábbi hibás volt, az új még nem készült el.",
                            style = TabularTelemetryStyle.copy(fontSize = 11.sp),
                            color = mausColors.warning
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { hexPickerLauncher.launch(arrayOf("*/*")) }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                            Text("Másik .hex")
                        }
                        OutlinedButton(onClick = onRefreshUsbDevices, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                            Text("USB keresés")
                        }
                    }

                    if (uiState.usbDevices.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            uiState.usbDevices.forEach { dev ->
                                if (selectedUsbDeviceId == -1) selectedUsbDeviceId = dev.deviceId
                                OutlinedButton(onClick = { selectedUsbDeviceId = dev.deviceId }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                                    Text(if (selectedUsbDeviceId == dev.deviceId) "✓ ${dev.name}" else dev.name)
                                }
                            }
                        }
                    }

                    if (uiState.isFlashingFirmware) {
                        LinearProgressIndicator(progress = { uiState.firmwareFlashProgress / 100f }, modifier = Modifier.fillMaxWidth())
                    }
                    Text(uiState.firmwareFlashStatus, style = TabularTelemetryStyle, color = mausColors.steelCyan)

                    Button(
                        onClick = {
                            val hex = selectedHexContent ?: return@Button
                            val devId = if (selectedUsbDeviceId != -1) selectedUsbDeviceId else uiState.usbDevices.firstOrNull()?.deviceId ?: return@Button
                            onFlashFirmware(devId, hex, selectedBaudRate)
                        },
                        enabled = !uiState.isFlashingFirmware && selectedHexContent != null && uiState.usbDevices.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = mausColors.petrol, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                    ) { Text("1-Gombos Plug & Play Telepítés", color = Color.White) }
            }
        }
        } else {
            servicePanel()
        }
    }
}

@Composable
private fun GuideBlock(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
        Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

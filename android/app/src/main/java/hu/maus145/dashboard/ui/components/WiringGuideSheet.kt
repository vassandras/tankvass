package hu.maus145.dashboard.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import hu.maus145.dashboard.ui.theme.LocalMausColors
import hu.maus145.dashboard.ui.theme.TabularTelemetryStyle

data class WiringChecklistItem(
    val id: String,
    val title: String,
    val detail: String
)

val MAUS_WIRING_CHECKLIST = listOf(
    WiringChecklistItem("gnd", "Kétzónás csillagpontos GND közösítve", "Alsó hajtótér (2× ESC, akku) és felső hangtér (TBS5 II, Arduino, HC-05) negatív sínje multiméterrel igazolva."),
    WiringChecklistItem("ubec", "Külső 5,0 V UBEC üresjáratban ellenőrizve", "A TBS5 II és R617FS miatt szigorúan max. 5,0 V (6,0 V tilos!)."),
    WiringChecklistItem("bec_cut", "Mindkét MODELCRAFT ESC piros (+) BEC szála lekötve", "Külső 5 V UBEC esetén mindkét ESC 3 eres csatlakozójából kihúzva és leszigetelve."),
    WiringChecklistItem("hc05_div", "HC-05 RXD 1 kΩ + 2 kΩ feszültségosztó bekötve", "Arduino D11 (5 V TX) → 1 kΩ → HC-05 RXD → 2 kΩ → GND (~3,3 V)."),
    WiringChecklistItem("buffer", "2200 µF / 25 V puffer + 2 A végfok biztosíték", "Polaritás ellenőrizve, max. 17,5 V táp (6S LiPo tilos)."),
    WiringChecklistItem("d9_pretest", "D9 Torony/orsó kábel előtesztelve", "Csak N = 1500 µs → óvatos 1400–1600 µs M próba után bekötve.")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WiringGuideSheet(
    checkedIds: Set<String>,
    onToggleCheck: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val mausColors = LocalMausColors.current

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "E-100 „145” Kapcsolási Segédlet & Üzembe Helyezés",
                style = MaterialTheme.typography.titleLarge
            )

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = mausColors.warning.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, mausColors.warning)
            ) {
                Text(
                    text = "KRITIKUS: A Benedini TBS5 II és a Futaba R617FS logikai sínje szigorúan max. 5,0 V! Külső UBEC-nél mindkét ESC piros (+) szálát húzd ki!",
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, mausColors.outlineHairline)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("Arduino Uno/Nano Lábkiosztás (v6 SSOT)", style = MaterialTheme.typography.titleMedium)
                    Text("D2 = Futaba CH1 (Gáz) • D3 = CH2 (Kormány)", style = TabularTelemetryStyle)
                    Text("D4 = CH3 (Kill Switch / FS) • D5 = CH4 (Hang/Torony)", style = TabularTelemetryStyle)
                    Text("D6 = Bal ESC + TBS5 Speed 1 (ESC piros + lekötve!)", style = TabularTelemetryStyle)
                    Text("D7 = Jobb ESC + TBS5 Speed 2 (ESC piros + lekötve!)", style = TabularTelemetryStyle)
                    Text("D8 = TBS5 II Receiver Control (Encoder)", style = TabularTelemetryStyle)
                    Text("D9 = Torony / Menetes orsó (1400–1600 µs védett)", style = TabularTelemetryStyle)
                    Text("D10 = HC-05 TXD • D11 → 1kΩ/2kΩ → HC-05 RXD • A0 = 12 V osztó", style = TabularTelemetryStyle)
                    Text("D12 = Opcionális PC817 optocsatoló → TBS5 II Prog gomb", style = TabularTelemetryStyle)
                }
            }

            Text(
                text = "Üzembe helyezési ellenőrzőlista (${checkedIds.size}/${MAUS_WIRING_CHECKLIST.size})",
                style = MaterialTheme.typography.titleMedium
            )

            MAUS_WIRING_CHECKLIST.forEach { item ->
                val checked = item.id in checkedIds
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (checked) mausColors.positive.copy(alpha = 0.6f) else mausColors.outlineHairline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleCheck(item.id) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(checked = checked, onCheckedChange = { onToggleCheck(item.id) })
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                            Text(item.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

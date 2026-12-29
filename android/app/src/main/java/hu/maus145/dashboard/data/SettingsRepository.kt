package hu.maus145.dashboard.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import hu.maus145.dashboard.domain.BatteryChemistry
import hu.maus145.dashboard.protocol.AuxCh3Mode
import hu.maus145.dashboard.protocol.AuxCh4Mode
import hu.maus145.dashboard.protocol.MixMode
import hu.maus145.dashboard.protocol.ProtocolConstants
import hu.maus145.dashboard.protocol.TuningFrame
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.mausDataStore: DataStore<Preferences> by preferencesDataStore(name = "tankvass_settings")

enum class DrivingProfileId(val displayName: String) {
    INDOOR("Beltéri precíziós (35%)"),
    OUTDOOR("Kültéri dinamikus (60%)"),
    CUSTOM("Egyéni profil")
}

enum class TurretHomeMode(val displayName: String) {
    SERVO_1500("Szervó mód (1500 µs)"),
    TIMED_SPINDLE("Folyamatos / orsós mód (időalapú)")
}

data class PersistedAppSettings(
    val darkTheme: Boolean = true,
    val activeProfile: DrivingProfileId = DrivingProfileId.INDOOR,
    val activeTuning: TuningFrame = ProfilePresets.INDOOR,
    val customProfile: TuningFrame? = null,
    val batteryChemistry: BatteryChemistry = BatteryChemistry.LIPO_3S,
    val vCalFactor: Float = 1.0f,
    val turretHomeMode: TurretHomeMode = TurretHomeMode.TIMED_SPINDLE,
    val wiringChecklistDone: Set<String> = emptySet(),
    val lastHc05Address: String? = null
)

object ProfilePresets {
    val INDOOR = TuningFrame(
        mixMode = MixMode.SINGLE_STICK,
        maxSpeedPct = 35,
        slewRatePct = 25,
        mixRatioPct = 65,
        deadbandUs = 25
    )

    val OUTDOOR = TuningFrame(
        mixMode = MixMode.SINGLE_STICK,
        maxSpeedPct = ProtocolConstants.MAX_SPD_MAX,
        slewRatePct = 60,
        mixRatioPct = 85,
        deadbandUs = 15
    )
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val PROFILE_ID = stringPreferencesKey("active_profile_id")
        val CHEMISTRY = stringPreferencesKey("battery_chemistry")
        val VCAL_FACTOR = floatPreferencesKey("vcal_factor")
        val TURRET_HOME_MODE = stringPreferencesKey("turret_home_mode")
        val WIRING_DONE = stringSetPreferencesKey("wiring_checklist_done")
        val LAST_HC05_MAC = stringPreferencesKey("last_hc05_mac")

        val MIX_MODE = stringPreferencesKey("mix_mode")
        val SWAP_CH = booleanPreferencesKey("swap_ch1_ch2")
        val REV_L = booleanPreferencesKey("rev_left")
        val REV_R = booleanPreferencesKey("rev_right")
        val CH1_TRIM = intPreferencesKey("ch1_trim")
        val CH2_TRIM = intPreferencesKey("ch2_trim")
        val DEADBAND = intPreferencesKey("deadband")
        val MAX_SPD = intPreferencesKey("max_spd")
        val MIX_RATIO = intPreferencesKey("mix_ratio")
        val SLEW_RATE = intPreferencesKey("slew_rate")
        val AUX_CH3 = stringPreferencesKey("aux_ch3")
        val AUX_CH4 = stringPreferencesKey("aux_ch4")

        val CUSTOM_SAVED = booleanPreferencesKey("custom_saved")
        val C_MIX_MODE = stringPreferencesKey("c_mix_mode")
        val C_SWAP_CH = booleanPreferencesKey("c_swap_ch1_ch2")
        val C_REV_L = booleanPreferencesKey("c_rev_left")
        val C_REV_R = booleanPreferencesKey("c_rev_right")
        val C_CH1_TRIM = intPreferencesKey("c_ch1_trim")
        val C_CH2_TRIM = intPreferencesKey("c_ch2_trim")
        val C_DEADBAND = intPreferencesKey("c_deadband")
        val C_MAX_SPD = intPreferencesKey("c_max_spd")
        val C_MIX_RATIO = intPreferencesKey("c_mix_ratio")
        val C_SLEW_RATE = intPreferencesKey("c_slew_rate")
        val C_AUX_CH3 = stringPreferencesKey("c_aux_ch3")
        val C_AUX_CH4 = stringPreferencesKey("c_aux_ch4")
    }

    val settingsFlow: Flow<PersistedAppSettings> = context.mausDataStore.data.map { p ->
        val profile = p[Keys.PROFILE_ID]?.let { runCatching { DrivingProfileId.valueOf(it) }.getOrNull() }
            ?: DrivingProfileId.INDOOR

        val activeTuning = TuningFrame(
            mixMode = p[Keys.MIX_MODE]?.let { runCatching { MixMode.valueOf(it) }.getOrNull() } ?: MixMode.SINGLE_STICK,
            swapCh1Ch2 = p[Keys.SWAP_CH] ?: false,
            revLeft = p[Keys.REV_L] ?: false,
            revRight = p[Keys.REV_R] ?: false,
            ch1TrimUs = p[Keys.CH1_TRIM] ?: 0,
            ch2TrimUs = p[Keys.CH2_TRIM] ?: 0,
            deadbandUs = p[Keys.DEADBAND] ?: 25,
            maxSpeedPct = (p[Keys.MAX_SPD] ?: 35).coerceAtMost(ProtocolConstants.MAX_SPD_MAX),
            mixRatioPct = p[Keys.MIX_RATIO] ?: 65,
            slewRatePct = p[Keys.SLEW_RATE] ?: 25,
            auxCh3 = p[Keys.AUX_CH3]?.let { runCatching { AuxCh3Mode.valueOf(it) }.getOrNull() } ?: AuxCh3Mode.KILL_SWITCH,
            auxCh4 = p[Keys.AUX_CH4]?.let { runCatching { AuxCh4Mode.valueOf(it) }.getOrNull() } ?: AuxCh4Mode.TBS5_SOUND_TRIGGER
        )

        val customTuning = if (p[Keys.CUSTOM_SAVED] == true) {
            TuningFrame(
                mixMode = p[Keys.C_MIX_MODE]?.let { runCatching { MixMode.valueOf(it) }.getOrNull() } ?: MixMode.SINGLE_STICK,
                swapCh1Ch2 = p[Keys.C_SWAP_CH] ?: false,
                revLeft = p[Keys.C_REV_L] ?: false,
                revRight = p[Keys.C_REV_R] ?: false,
                ch1TrimUs = p[Keys.C_CH1_TRIM] ?: 0,
                ch2TrimUs = p[Keys.C_CH2_TRIM] ?: 0,
                deadbandUs = p[Keys.C_DEADBAND] ?: 25,
                maxSpeedPct = (p[Keys.C_MAX_SPD] ?: 35).coerceAtMost(ProtocolConstants.MAX_SPD_MAX),
                mixRatioPct = p[Keys.C_MIX_RATIO] ?: 65,
                slewRatePct = p[Keys.C_SLEW_RATE] ?: 25,
                auxCh3 = p[Keys.C_AUX_CH3]?.let { runCatching { AuxCh3Mode.valueOf(it) }.getOrNull() } ?: AuxCh3Mode.KILL_SWITCH,
                auxCh4 = p[Keys.C_AUX_CH4]?.let { runCatching { AuxCh4Mode.valueOf(it) }.getOrNull() } ?: AuxCh4Mode.TBS5_SOUND_TRIGGER
            )
        } else null

        PersistedAppSettings(
            darkTheme = p[Keys.DARK_THEME] ?: true,
            activeProfile = profile,
            activeTuning = activeTuning,
            customProfile = customTuning,
            batteryChemistry = p[Keys.CHEMISTRY]?.let { runCatching { BatteryChemistry.valueOf(it) }.getOrNull() }
                ?: BatteryChemistry.LIPO_3S,
            vCalFactor = (p[Keys.VCAL_FACTOR] ?: 1.0f).coerceIn(0.85f, 1.15f),
            turretHomeMode = p[Keys.TURRET_HOME_MODE]?.let { runCatching { TurretHomeMode.valueOf(it) }.getOrNull() }
                ?: TurretHomeMode.TIMED_SPINDLE,
            wiringChecklistDone = p[Keys.WIRING_DONE] ?: emptySet(),
            lastHc05Address = p[Keys.LAST_HC05_MAC]
        )
    }

    suspend fun saveDarkTheme(dark: Boolean) {
        context.mausDataStore.edit { it[Keys.DARK_THEME] = dark }
    }

    suspend fun saveActiveTuning(profileId: DrivingProfileId, tuning: TuningFrame) {
        context.mausDataStore.edit {
            it[Keys.PROFILE_ID] = profileId.name
            it[Keys.MIX_MODE] = tuning.mixMode.name
            it[Keys.SWAP_CH] = tuning.swapCh1Ch2
            it[Keys.REV_L] = tuning.revLeft
            it[Keys.REV_R] = tuning.revRight
            it[Keys.CH1_TRIM] = tuning.ch1TrimUs
            it[Keys.CH2_TRIM] = tuning.ch2TrimUs
            it[Keys.DEADBAND] = tuning.deadbandUs
            it[Keys.MAX_SPD] = tuning.maxSpeedPct
            it[Keys.MIX_RATIO] = tuning.mixRatioPct
            it[Keys.SLEW_RATE] = tuning.slewRatePct
            it[Keys.AUX_CH3] = tuning.auxCh3.name
            it[Keys.AUX_CH4] = tuning.auxCh4.name
        }
    }

    suspend fun saveCustomProfile(tuning: TuningFrame) {
        context.mausDataStore.edit {
            it[Keys.CUSTOM_SAVED] = true
            it[Keys.C_MIX_MODE] = tuning.mixMode.name
            it[Keys.C_SWAP_CH] = tuning.swapCh1Ch2
            it[Keys.C_REV_L] = tuning.revLeft
            it[Keys.C_REV_R] = tuning.revRight
            it[Keys.C_CH1_TRIM] = tuning.ch1TrimUs
            it[Keys.C_CH2_TRIM] = tuning.ch2TrimUs
            it[Keys.C_DEADBAND] = tuning.deadbandUs
            it[Keys.C_MAX_SPD] = tuning.maxSpeedPct
            it[Keys.C_MIX_RATIO] = tuning.mixRatioPct
            it[Keys.C_SLEW_RATE] = tuning.slewRatePct
            it[Keys.C_AUX_CH3] = tuning.auxCh3.name
            it[Keys.C_AUX_CH4] = tuning.auxCh4.name
        }
        saveActiveTuning(DrivingProfileId.CUSTOM, tuning)
    }

    suspend fun saveBatteryConfig(chemistry: BatteryChemistry, vCalFactor: Float) {
        context.mausDataStore.edit {
            it[Keys.CHEMISTRY] = chemistry.name
            it[Keys.VCAL_FACTOR] = vCalFactor.coerceIn(0.85f, 1.15f)
        }
    }

    suspend fun saveTurretHomeMode(mode: TurretHomeMode) {
        context.mausDataStore.edit { it[Keys.TURRET_HOME_MODE] = mode.name }
    }

    suspend fun toggleWiringChecklistItem(itemId: String) {
        context.mausDataStore.edit { prefs ->
            val curr = prefs[Keys.WIRING_DONE] ?: emptySet()
            prefs[Keys.WIRING_DONE] = if (itemId in curr) curr - itemId else curr + itemId
        }
    }

    suspend fun saveLastHc05Address(address: String) {
        context.mausDataStore.edit { it[Keys.LAST_HC05_MAC] = address }
    }
}

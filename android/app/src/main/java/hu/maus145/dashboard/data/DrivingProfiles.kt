package hu.maus145.dashboard.data

import hu.maus145.dashboard.protocol.ProtocolConstants
import hu.maus145.dashboard.protocol.TuningFrame

enum class DrivingProfileId(val displayName: String) {
    INDOOR("Beltéri"),
    OUTDOOR("Kültéri"),
    CUSTOM("Egyéni")
}

/** Amit egy profil tárol. A többi beállítás (egyenesfutás, motorirány, csatornák) a tankhoz tartozik, profilváltáskor megmarad. */
data class DrivingFeel(
    val maxSpeedPct: Int,
    val slewRatePct: Int,
    val mixRatioPct: Int,
    val deadbandUs: Int
)

object ProfilePresets {
    val INDOOR = DrivingFeel(maxSpeedPct = 35, slewRatePct = 25, mixRatioPct = 65, deadbandUs = 25)
    val OUTDOOR = DrivingFeel(maxSpeedPct = ProtocolConstants.MAX_SPD_MAX, slewRatePct = 60, mixRatioPct = 85, deadbandUs = 15)
}

val TuningFrame.feel: DrivingFeel get() = DrivingFeel(maxSpeedPct, slewRatePct, mixRatioPct, deadbandUs)

fun TuningFrame.with(feel: DrivingFeel): TuningFrame = copy(
    maxSpeedPct = feel.maxSpeedPct,
    slewRatePct = feel.slewRatePct,
    mixRatioPct = feel.mixRatioPct,
    deadbandUs = feel.deadbandUs
)

/** Az első Egyéni választás az éppen használt értékekből indul. */
fun PersistedAppSettings.withProfile(id: DrivingProfileId): PersistedAppSettings {
    val feel = when (id) {
        DrivingProfileId.INDOOR -> ProfilePresets.INDOOR
        DrivingProfileId.OUTDOOR -> ProfilePresets.OUTDOOR
        DrivingProfileId.CUSTOM -> customProfile ?: activeTuning.feel
    }
    return copy(
        activeProfile = id,
        activeTuning = activeTuning.with(feel),
        customProfile = if (id == DrivingProfileId.CUSTOM) feel else customProfile
    )
}

/** Ha a vezetési érzet változik, az Egyéni profilba kerül; a tankhoz tartozó beállítás nem vált profilt. */
fun PersistedAppSettings.withTuning(tuning: TuningFrame): PersistedAppSettings =
    if (tuning.feel == activeTuning.feel) copy(activeTuning = tuning)
    else copy(activeProfile = DrivingProfileId.CUSTOM, activeTuning = tuning, customProfile = tuning.feel)

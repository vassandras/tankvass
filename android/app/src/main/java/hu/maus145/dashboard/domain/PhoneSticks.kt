package hu.maus145.dashboard.domain

import hu.maus145.dashboard.protocol.DirectDriveFrame
import hu.maus145.dashboard.protocol.MixMode
import hu.maus145.dashboard.protocol.TuningFrame
import kotlin.math.roundToInt

/** A Vezérlés képernyő két botkormánya, tengelyenként -1..1. */
data class PhoneSticks(
    val steer: Float = 0f,
    val throttle: Float = 0f,
    val turret: Float = 0f,
    val gun: Float = 0f
) {
    val isNeutral: Boolean get() = steer == 0f && throttle == 0f && turret == 0f

    /**
     * A csatornacsere és a kétkaros mód csak a Futabára vonatkozik.
     * Elengedett karnál pontosan semleges a parancs, a trim sem mozdíthatja el a tankot.
     */
    fun toFrame(tuning: TuningFrame): DirectDriveFrame {
        val turretX10 = 150 + (turret.coerceIn(-1f, 1f) * 10f).roundToInt()
        if (steer == 0f && throttle == 0f) return DirectDriveFrame(150, 150, turretX10)
        val out = TankMixer.computeTargetEscOutputs(
            ch1Us = 1500 + (throttle.coerceIn(-1f, 1f) * 500f).roundToInt(),
            ch2Us = 1500 + (steer.coerceIn(-1f, 1f) * 500f).roundToInt(),
            tuning = tuning.copy(swapCh1Ch2 = false, mixMode = MixMode.SINGLE_STICK),
            estopActive = false
        )
        return DirectDriveFrame(
            d6X10Us = towardNeutral(out.targetD6Us),
            d7X10Us = towardNeutral(out.targetD7Us),
            d9X10Us = turretX10
        )
    }

    /** A keret 10 µs-os lépésű; a kerekítés nem viheti a gázt a beállított végsebesség fölé. */
    private fun towardNeutral(us: Int): Int = 150 + (us - 1500) / 10
}

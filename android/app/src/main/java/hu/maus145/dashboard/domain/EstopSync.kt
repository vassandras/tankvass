package hu.maus145.dashboard.domain

enum class EstopAction { NONE, SEND_ACTIVATE, SEND_RELEASE, LATCH_UI }

/**
 * VÉSZSTOP egyeztetés az app és a vezérlő között (R01): a parancsot a telemetria `E:` mezőjének
 * visszaigazolásáig ismétli, a vezérlő saját Fail-Safe állapotát pedig jelzi az appnak.
 * Éles kapcsolat alatt [TICK_MS] ütemben kell hívni.
 */
class EstopSync {

    companion object {
        const val TICK_MS = 100L
        const val MAX_RELEASE_ATTEMPTS = 10
        const val MAX_LEGACY_ACTIVATE_ATTEMPTS = 10
    }

    private var releaseAttemptsLeft = 0
    private var legacyActivations = 0

    fun requestRelease() {
        releaseAttemptsLeft = MAX_RELEASE_ATTEMPTS
    }

    fun reset() {
        releaseAttemptsLeft = 0
        legacyActivations = 0
    }

    /** @param controllerActive `null`, ha a firmware nem küld visszaigazolást. */
    fun tick(uiActive: Boolean, controllerActive: Boolean?): EstopAction {
        if (uiActive) {
            releaseAttemptsLeft = 0
            return when {
                controllerActive == true -> EstopAction.NONE
                controllerActive == false -> EstopAction.SEND_ACTIVATE
                legacyActivations < MAX_LEGACY_ACTIVATE_ATTEMPTS -> {
                    legacyActivations++
                    EstopAction.SEND_ACTIVATE
                }
                else -> EstopAction.NONE
            }
        }
        legacyActivations = 0
        if (controllerActive != true) {
            if (controllerActive == false) releaseAttemptsLeft = 0
            return EstopAction.NONE
        }
        if (releaseAttemptsLeft > 0) {
            releaseAttemptsLeft--
            return EstopAction.SEND_RELEASE
        }
        return EstopAction.LATCH_UI
    }
}

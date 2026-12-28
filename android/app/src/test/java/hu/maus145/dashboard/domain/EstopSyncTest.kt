package hu.maus145.dashboard.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class EstopSyncTest {

    private val sync = EstopSync()

    @Test
    fun activationIsRepeatedUntilControllerConfirms() {
        repeat(50) { assertEquals(EstopAction.SEND_ACTIVATE, sync.tick(uiActive = true, controllerActive = false)) }
        assertEquals(EstopAction.NONE, sync.tick(uiActive = true, controllerActive = true))
    }

    @Test
    fun legacyFirmwareGetsLimitedRepeats() {
        repeat(EstopSync.MAX_LEGACY_ACTIVATE_ATTEMPTS) {
            assertEquals(EstopAction.SEND_ACTIVATE, sync.tick(uiActive = true, controllerActive = null))
        }
        assertEquals(EstopAction.NONE, sync.tick(uiActive = true, controllerActive = null))
        assertEquals(EstopAction.NONE, sync.tick(uiActive = false, controllerActive = null))
    }

    @Test
    fun controllerFailSafeLatchesUiInsteadOfBeingReleased() {
        assertEquals(EstopAction.NONE, sync.tick(uiActive = false, controllerActive = false))
        assertEquals(EstopAction.LATCH_UI, sync.tick(uiActive = false, controllerActive = true))
    }

    @Test
    fun releaseIsRetriedThenLatchedAgainIfNeverConfirmed() {
        sync.requestRelease()
        repeat(EstopSync.MAX_RELEASE_ATTEMPTS) {
            assertEquals(EstopAction.SEND_RELEASE, sync.tick(uiActive = false, controllerActive = true))
        }
        assertEquals(EstopAction.LATCH_UI, sync.tick(uiActive = false, controllerActive = true))
    }

    @Test
    fun confirmedReleaseEndsRetriesSoNewFailSafeIsNotReleased() {
        sync.requestRelease()
        assertEquals(EstopAction.SEND_RELEASE, sync.tick(uiActive = false, controllerActive = true))
        assertEquals(EstopAction.NONE, sync.tick(uiActive = false, controllerActive = false))
        assertEquals(EstopAction.LATCH_UI, sync.tick(uiActive = false, controllerActive = true))
    }

    @Test
    fun newEstopCancelsPendingRelease() {
        sync.requestRelease()
        assertEquals(EstopAction.NONE, sync.tick(uiActive = true, controllerActive = true))
        assertEquals(EstopAction.LATCH_UI, sync.tick(uiActive = false, controllerActive = true))
    }
}

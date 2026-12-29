package hu.maus145.dashboard

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Végigjárja a képernyőket szimulátorban: botkormány → protokoll → szimulátor → telemetria → kijelzés. */
@RunWith(AndroidJUnit4::class)
class AppScreensTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun homeShowsLivePartsAndHidesDrivingWhileStopped() {
        rule.onNodeWithText("Szimulátor, nincs valódi tank").assertIsDisplayed()
        waitForTankModel()
        screenshot("1-fooldal")

        rule.onNodeWithText("Akku").performClick()
        rule.onNodeWithText("Eddigi legkisebb").assertIsDisplayed()
        rule.onNodeWithText("10,5 V / 9,5 V").assertIsDisplayed()
        rule.onNodeWithText("bekapcsolva").assertIsDisplayed()
        screenshot("2-fooldal-akku")

        rule.onNodeWithText("VÉSZSTOP").performClick()
        rule.onNodeWithText("A tank leállt").assertIsDisplayed()
        assertTrue(rule.onAllNodesWithText("Vezetés indítása").fetchSemanticsNodes().isEmpty())
        screenshot("3-fooldal-leallitva")
        rule.onNodeWithText("Feloldás").performClick()

        rule.onNodeWithContentDescription("Téma váltása").performClick()
        screenshot("4-fooldal-vilagos")
        rule.onNodeWithContentDescription("Téma váltása").performClick()
    }

    @Test
    fun joystickDrivesTheSimulatedTankAndStopsIt() {
        rule.onNodeWithText("Vezetés indítása").performClick()
        waitForText("Bal 0%")
        waitForTankModel()
        val stick = rule.onNodeWithContentDescription("Menet, bal botkormány")

        // Vezetés közben a kijelzés folyamatosan frissül, sosem lenne „nyugalom”: a Compose óráját a teszt lépteti
        rule.mainClock.autoAdvance = false

        // Beltéri profil: 35%-os plafon, a 10 µs-os keretlépés miatt 34%
        stick.performTouchInput { down(0, center); moveTo(0, Offset(center.x, 0f)) }
        waitForText("Bal 34%")
        waitForText("Jobb 34%")
        screenshot("5-vezerles-elore")

        stick.performTouchInput { up(0) }
        waitForText("Bal 0%")

        stick.performTouchInput { down(0, center); moveTo(0, Offset(center.x, 0f)) }
        waitForText("Bal 34%")
        rule.onNodeWithText("VÉSZSTOP").performTouchInput { down(1, center); up(1) }
        waitForText("A tank leállt")
        waitForText("Bal 0%")
        screenshot("6-vezerles-leallitva")
        stick.performTouchInput { up(0) }
        rule.mainClock.autoAdvance = true
        rule.onNodeWithText("Feloldás").performClick()

        rule.onNodeWithContentDescription("Gyors beállítások").performClick()
        rule.onNodeWithText("Végsebesség").assertIsDisplayed()
        screenshot("7-vezerles-beallitasok")
        rule.onNodeWithContentDescription("Vissza a főoldalra").performClick()
        waitForText("A tank állapota")
    }

    @Test
    fun otherScreensOpenFromTheBottomBar() {
        rule.onNodeWithText("Beállítások").performClick()
        rule.onNodeWithText("Hajtás Profil").assertIsDisplayed()
        screenshot("8-beallitasok")
        rule.onNodeWithText("Hang").performClick()
        screenshot("9-hang")
        rule.onNodeWithText("Telepítés").performClick()
        screenshot("10-telepites")
        rule.onNodeWithText("Szerviz").performClick()
        rule.onNodeWithText("Próbák").assertIsDisplayed()
        screenshot("11-szerviz")

        rule.onNodeWithText("Főkapcsoló ki").performScrollTo().performClick()
        rule.onNodeWithText("Áttekintés").performClick()
        rule.onNodeWithText("Akku").performClick()
        rule.onNodeWithText("Rendben").assertIsDisplayed()
        rule.onNodeWithText("kikapcsolva").assertIsDisplayed()
        waitForTankModel()
        screenshot("12-fooldal-fokapcsolo-ki")
    }

    private fun waitForText(text: String) = rule.waitUntil(30_000) {
        rule.mainClock.advanceTimeByFrame()
        rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    /** A modell az első kirajzolt képkocka után jelentkezik késznek; az emulátor szoftveresen rajzol, ezért hosszú a határidő. */
    private fun waitForTankModel() {
        rule.waitUntil(120_000) {
            rule.onAllNodesWithText("A térbeli modell betöltése…").fetchSemanticsNodes().isEmpty()
        }
        rule.onAllNodesWithText("A térbeli kép ezen a telefonon nem indult el", substring = true).assertCountEquals(0)
    }

    private fun screenshot(name: String) {
        rule.waitForIdle()
        Thread.sleep(1500) // A kész képkocka az emulátoron késve ér a kijelzőre
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val dir = File(instrumentation.targetContext.filesDir, "screens").apply { mkdirs() }
        val image = instrumentation.uiAutomation.takeScreenshot()
        File(dir, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

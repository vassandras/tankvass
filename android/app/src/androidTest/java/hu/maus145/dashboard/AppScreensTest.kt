package hu.maus145.dashboard

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Végigjárja a képernyőket szimulátorban. A vezetést a [DriveTest] ellenőrzi. */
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

    @Test
    fun wiringDiagramOpensFromTheTankAndNeverShowsUnmeasuredPartsAsWorking() {
        rule.onNodeWithText("Bekötési rajz").performClick()
        rule.onNodeWithText("Terv, hardveren még nincs kimérve.", substring = true).assertIsDisplayed()
        screenshot("13-bekotes")

        rule.onNode(hasText("Bal ESC") and hasClickAction()).performScrollTo().performClick()
        rule.onNodeWithText("GPIO25, 74HCT125-ön át; jel és mínusz").performScrollTo().assertIsDisplayed()
        screenshot("14-bekotes-bal-esc")

        rule.onNode(hasText("Bal motor") and hasClickAction()).performScrollTo().performClick()
        rule.onNodeWithText("Hurricane XL 7T").performScrollTo().assertIsDisplayed()
        rule.onNode(hasText("nincs adat") and !hasClickAction() and hasAnySibling(hasText("Állapot"))).assertExists()

        rule.onNodeWithText("Első bekapcsolás").performScrollTo()
        rule.onNodeWithText("A 40 A-es biztosíték a helyén van.").performScrollTo().performClick()
        rule.waitUntil(10_000) { rule.onAllNodes(hasText("A 40 A-es biztosíték a helyén van.") and isOn()).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("ESP32 lábak").performScrollTo()
        screenshot("15-elso-bekapcsolas")
        rule.onNodeWithText("A 40 A-es biztosíték a helyén van.").performScrollTo().performClick()

        rule.onNodeWithContentDescription("Vissza").performScrollTo().performClick()
        rule.onNodeWithText("Összerakás").assertIsDisplayed()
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
        saveScreenshot(name)
    }
}

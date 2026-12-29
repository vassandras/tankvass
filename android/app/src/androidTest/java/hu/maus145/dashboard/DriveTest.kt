package hu.maus145.dashboard

import android.graphics.Rect
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import android.view.MotionEvent.PointerCoords
import android.view.MotionEvent.PointerProperties
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Vezetés szimulátorban: botkormány → protokoll → szimulátor → telemetria → kijelzés.
 * Menet közben a kijelzés folyamatosan frissül, ezért nem a nyugalomra váró Compose-tesztkeretet használja,
 * hanem a kijelzőn olvasható szövegeket és valódi érintéseket.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 34) // UiAutomation.clearCache
class DriveTest {

    @get:Rule
    val activity = ActivityScenarioRule(MainActivity::class.java)

    private val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    private var touchStart = 0L

    @Test
    fun joystickDrivesTheSimulatedTankAndStopsIt() {
        tap("Vezetés indítása")
        waitFor("Bal 0%")
        waitUntil("fekvő nézet betöltött 3D modellel", 120_000) {
            isLandscape() && find("A térbeli modell betöltése…") == null && find("Bal 0%") != null
        }
        assertNull(find("A térbeli kép ezen a telefonon nem indult el", exact = false))
        val stick = waitFor("Menet, bal botkormány")
        val estop = waitFor("VÉSZSTOP")

        // Beltéri profil: 35%-os plafon, a 10 µs-os keretlépés miatt 34%
        pushForward(stick)
        waitFor("Bal 34%")
        waitFor("Jobb 34%")
        saveScreenshot("5-vezerles-elore")

        touch(MotionEvent.ACTION_UP, stick.centerX() to stick.top)
        waitFor("Bal 0%")

        // VÉSZSTOP a másik kézzel, miközben a botkormány végig ki van tolva
        pushForward(stick)
        waitFor("Bal 34%")
        val held = stick.centerX() to stick.top
        val second = estop.centerX() to estop.centerY()
        touch(MotionEvent.ACTION_POINTER_DOWN or SECOND_POINTER, held, second)
        touch(MotionEvent.ACTION_POINTER_UP or SECOND_POINTER, held, second)
        waitFor("A tank leállt")
        waitFor("Bal 0%")
        saveScreenshot("6-vezerles-leallitva")
        touch(MotionEvent.ACTION_UP, held)
        tap("Feloldás")

        tap("Gyors beállítások")
        waitFor("Végsebesség")
        saveScreenshot("7-vezerles-beallitasok")
        tap("Vissza a főoldalra")
        waitFor("A tank állapota")
    }

    private fun pushForward(stick: Rect) {
        touch(MotionEvent.ACTION_DOWN, stick.centerX() to stick.centerY())
        for (step in 1..5) {
            touch(MotionEvent.ACTION_MOVE, stick.centerX() to stick.centerY() - (stick.centerY() - stick.top) * step / 5)
        }
    }

    private fun tap(label: String) {
        val target = waitFor(label)
        val point = target.centerX() to target.centerY()
        touch(MotionEvent.ACTION_DOWN, point)
        touch(MotionEvent.ACTION_UP, point)
    }

    private fun touch(action: Int, vararg points: Pair<Int, Int>) {
        val now = SystemClock.uptimeMillis()
        if (action == MotionEvent.ACTION_DOWN) touchStart = now
        val properties = Array(points.size) { index ->
            PointerProperties().apply { id = index; toolType = MotionEvent.TOOL_TYPE_FINGER }
        }
        val coords = Array(points.size) { index ->
            PointerCoords().apply { x = points[index].first.toFloat(); y = points[index].second.toFloat(); pressure = 1f; size = 1f }
        }
        val event = MotionEvent.obtain(
            touchStart, now, action, points.size, properties, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0
        )
        assertTrue("Az érintés nem jutott el az appig", automation.injectInputEvent(event, true))
        event.recycle()
    }

    private fun waitFor(label: String): Rect {
        var bounds: Rect? = null
        waitUntil(label, 30_000) { find(label).also { bounds = it } != null }
        return bounds!!
    }

    private fun waitUntil(what: String, timeoutMs: Long, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (!condition()) {
            if (SystemClock.uptimeMillis() > deadline) {
                saveScreenshot("hiba-vezerles")
                throw AssertionError("$timeoutMs ms alatt sem látszik: $what. A képernyőn: ${visibleTexts()}")
            }
            Thread.sleep(100)
        }
    }

    /** A kijelzőn látható szöveg vagy leírás helye; a képernyőolvasó is ezt látja. */
    private fun find(label: String, exact: Boolean = true): Rect? {
        fun matches(value: CharSequence?) = if (exact) value?.toString() == label else value?.contains(label) == true
        return freshNodes().firstOrNull { matches(it.text) || matches(it.contentDescription) }?.let(::boundsOf)
    }

    private fun isLandscape() = automation.rootInActiveWindow?.let(::boundsOf)?.let { it.width() > it.height() } == true

    private fun visibleTexts() = freshNodes().mapNotNull { it.text ?: it.contentDescription }.toList()

    private fun boundsOf(node: AccessibilityNodeInfo) = Rect().also(node::getBoundsInScreen)

    /** A lekérdezés gyorsítótára régi szöveget adhat vissza, ezért minden olvasás előtt üríteni kell. */
    private fun freshNodes(): Sequence<AccessibilityNodeInfo> {
        val cached = nodes().mapNotNull { it.text }.toList()
        automation.clearCache()
        val fresh = nodes().mapNotNull { it.text }.toList()
        if (cached != fresh) Log.i("TestRunner", "DIAG elavult: ${cached - fresh.toSet()} friss: ${fresh - cached.toSet()}")
        return nodes()
    }

    private fun nodes(): Sequence<AccessibilityNodeInfo> {
        fun walk(node: AccessibilityNodeInfo): Sequence<AccessibilityNodeInfo> = sequence {
            yield(node)
            for (index in 0 until node.childCount) node.getChild(index)?.let { yieldAll(walk(it)) }
        }
        return automation.rootInActiveWindow?.let(::walk).orEmpty()
    }

    private companion object {
        const val SECOND_POINTER = 1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT
    }
}

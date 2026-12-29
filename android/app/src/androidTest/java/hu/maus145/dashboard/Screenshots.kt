package hu.maus145.dashboard

import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/** A teljes kijelző képe az app `files/screens` mappájába; onnan az `ui-test.sh` menti ki. */
internal fun saveScreenshot(name: String) {
    Thread.sleep(1500) // A kész képkocka az emulátoron késve ér a kijelzőre
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val dir = File(instrumentation.targetContext.filesDir, "screens").apply { mkdirs() }
    val image = instrumentation.uiAutomation.takeScreenshot()
    File(dir, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
}

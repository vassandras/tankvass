package hu.maus145.dashboard.ui

import androidx.compose.ui.graphics.vector.ImageVector
import hu.maus145.dashboard.ui.theme.MausIcons

/** Az 5 kanonikus menüpont (R13). A Vezérlés teljes képernyős, a többi a közös keretben nyílik. */
enum class MausDestination(val title: String, val icon: ImageVector) {
    OVERVIEW("Áttekintés", MausIcons.Gauge),
    SETTINGS("Beállítások", MausIcons.Sliders),
    DRIVE("Vezérlés", MausIcons.Move),
    SOUND_TEST("Hang", MausIcons.Sound),
    PROGRAMMING("Telepítés", MausIcons.Install)
}

package hu.maus145.dashboard.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Az 5 kanonikus menüpont (R13) — kompakt 1 soros telefonos címkékkel.
 */
enum class MausDestination(
    val title: String,
    val shortTitle: String,
    val icon: ImageVector
) {
    OVERVIEW("1. Áttekintés", "Áttek.", Icons.Filled.Dashboard),
    SETTINGS("2. Beállítások", "Beáll.", Icons.Filled.Tune),
    CONTROL_TEST("3. Irányítás teszt", "Teszt", Icons.Filled.Speed),
    SOUND_TEST("4. Hang teszt", "Hang", Icons.AutoMirrored.Filled.VolumeUp),
    PROGRAMMING("5. Programozás", "Prog", Icons.Filled.Build)
}

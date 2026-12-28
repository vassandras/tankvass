# TankVass (E-100 „145”) R8 / ProGuard szabályok
-keepclassmembers class hu.maus145.dashboard.protocol.** { *; }
-keepclassmembers class hu.maus145.dashboard.data.** { *; }
-keepclassmembers class hu.maus145.dashboard.domain.** { *; }
-dontwarn kotlin.jvm.internal.**
-keepclassmembers class hu.maus145.dashboard.ui.components.TankSceneState$Host { @android.webkit.JavascriptInterface <methods>; }

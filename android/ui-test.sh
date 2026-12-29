#!/usr/bin/env bash
# A képernyőtesztet futtatja egy csatlakoztatott eszközön, és a képeket a screens/ mappába menti.
set -euo pipefail
pkg=hu.maus145.dashboard
mkdir -p screens
find apk -name '*.apk' -print0 | xargs -0 -n1 adb install -r -t
# Más appok (pl. a kezdőképernyő) hibaablaka és a teljes képernyős tájékoztató ne takarja a képeket
adb shell settings put global hide_error_dialogs 1
adb shell settings put secure immersive_mode_confirmations confirmed
# A túlterhelt kezdőképernyő „nem válaszol” ablaka elveszi az érintéseket az apptól; a tesztnek nem kell kezdőképernyő
adb shell pm disable-user --user 0 com.google.android.apps.nexuslauncher
adb logcat -c
adb shell am instrument -w "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee screens/result.txt
adb logcat -d -v time > screens/logcat.txt
adb exec-out run-as "$pkg" tar c -C files screens | tar x || echo "Nincs képernyőkép"
if ! grep -q '^OK (' screens/result.txt; then
  echo "--- A képernyőteszt hibás, a WebView és az app naplója:"
  grep -E 'chromium|cr_|WebView|AndroidRuntime|TestRunner' screens/logcat.txt | grep -vE '[[:space:]]at ' | tail -60
  exit 1
fi

#!/usr/bin/env bash
# A képernyőtesztet futtatja egy csatlakoztatott eszközön, és a képeket a screens/ mappába menti.
set -euo pipefail
pkg=hu.maus145.dashboard
mkdir -p screens
find apk -name '*.apk' -print0 | xargs -0 -n1 adb install -r -t
adb logcat -c
adb shell am instrument -w "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee screens/result.txt
adb logcat -d -v time > screens/logcat.txt
adb exec-out run-as "$pkg" tar c -C files screens | tar x || echo "Nincs képernyőkép"
grep -q '^OK (' screens/result.txt

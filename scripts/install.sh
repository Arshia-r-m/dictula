#!/usr/bin/env bash
# Installs out/dictula.apk on the phone or emulator that adb sees.
. "$(dirname "$0")/env.sh"
need_android
[ -f "$OUT/dictula.apk" ] || die "no APK yet. Run: make apk"
"$ANDROID_HOME/platform-tools/adb" install -r "$OUT/dictula.apk"

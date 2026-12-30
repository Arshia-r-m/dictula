#!/usr/bin/env bash
# Builds out/dictula.apk without Gradle: blood, aapt2, javac, d8, zipalign, apksigner.
# `make setup` has to run once before this.
. "$(dirname "$0")/env.sh"
need_blood
need_java
need_ndk
need_tinyasr

work=$OUT/work
apk=$OUT/dictula.apk
rm -rf "$work"
mkdir -p "$work/apk/lib/$ANDROID_ABI" "$work/assets" "$work/classes" "$work/gen"

# Blood: the app and everything it draws, as one shared library.
trap 'vendor host' EXIT
vendor android
(cd "$ROOT/blood" && blood build dictula.android --emit cdylib --target "$BLOOD_ANDROID_TARGET" -o "$OUT/native/$ANDROID_ABI/libdictula.so") &
blood=$!

# Assets: fonts (not compressed, because Blood reads them in place), speech models, and the licences that have to travel with them.
cp "$SRC"/assets/* "$work/assets/"
models "$work/assets/models"
rm "$work/assets/models.from"
cp "$TINYASR/LICENSE" "$work/assets/LICENSE-TinyASR.txt"

# Java: the Android shell.
"$BUILD_TOOLS/aapt2" compile --dir "$SRC/res" -o "$work/res.zip"
"$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest "$SRC/AndroidManifest.xml" --java "$work/gen" -A "$work/assets" -0 ttf \
    --min-sdk-version "$ANDROID_MIN_SDK" --target-sdk-version "$ANDROID_TARGET_SDK" \
    --rename-manifest-package "$APP_ID" --version-code "$APP_VERSION_CODE" --version-name "$APP_VERSION_NAME" -o "$work/app.apk" "$work/res.zip"
find "$SRC/java" "$work/gen" -name '*.java' > "$work/sources.txt"
"$JAVA_HOME/bin/javac" -nowarn -Xlint:-options -source "$JAVA_RELEASE" -target "$JAVA_RELEASE" -classpath "$ANDROID_JAR" -d "$work/classes" "@$work/sources.txt"
find "$work/classes" -name '*.class' > "$work/classes.txt"
"$BUILD_TOOLS/d8" --release --min-api "$ANDROID_MIN_SDK" --lib "$ANDROID_JAR" --output "$work/apk" "@$work/classes.txt"

# Package: native libraries are stored unpacked and aligned, so that Android can map them straight from the APK.
wait $blood
cp "$OUT/native/$ANDROID_ABI"/*.so "$work/apk/lib/$ANDROID_ABI/"
(cd "$work/apk" && zip -q -0 ../app.apk "lib/$ANDROID_ABI"/* && zip -q ../app.apk classes.dex)
"$BUILD_TOOLS/zipalign" -f -P 16 4 "$work/app.apk" "$apk"

# Sign. Android installs an update only over the same signature, so keep the keystore.
case $DICTULA_KEYSTORE in /*) store=$DICTULA_KEYSTORE ;; *) store=$ROOT/$DICTULA_KEYSTORE ;; esac
export DICTULA_KEYSTORE_PASS
if [ ! -f "$store" ]; then
    mkdir -p "$(dirname "$store")"
    "$JAVA_HOME/bin/keytool" -genkeypair -keystore "$store" -storepass:env DICTULA_KEYSTORE_PASS -alias "$DICTULA_KEY_ALIAS" \
        -keyalg RSA -keysize 2048 -validity 10000 -dname CN=Dictula-debug 2>/dev/null
    echo "made a debug key at $store"
fi
"$BUILD_TOOLS/apksigner" sign --v4-signing-enabled false --ks "$store" --ks-key-alias "$DICTULA_KEY_ALIAS" --ks-pass env:DICTULA_KEYSTORE_PASS "$apk"

rm -rf "$work"
ls -l "$apk"

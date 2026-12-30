# Sourced by the other scripts: reads the configuration, then finds the tools.
# Nothing in here belongs to one machine. What does goes in config.local.env.
set -euo pipefail

ROOT=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
if [ -f "$ROOT/config.local.env" ]; then . "$ROOT/config.local.env"; fi
. "$ROOT/config.env"

OUT=${DICTULA_OUT:-$ROOT/out}
TINYASR=$ROOT/third_party/tinyasr
SRC=$ROOT/android/app/src/main
VENDOR=$ROOT/blood/core/vendor

die() { echo "error: $*" >&2; exit 1; }

need_blood() {
    if [ -n "${BLOOD_HOME:-}" ]; then PATH="$BLOOD_HOME/bin:$PATH"; fi
    command -v blood >/dev/null || die "blood is not on PATH. Install Blood, or set BLOOD_HOME in config.local.env."
    local have
    have=$(blood --version | cut -d' ' -f2)
    [ "$have" = "$BLOOD_VERSION" ] || die "this needs Blood $BLOOD_VERSION and found $have. Try: blood toolchain install v$BLOOD_VERSION"
    # Blood keeps its cache where it likes, and refuses a folder inside a git checkout. Set BLOOD_DB to move it.
    if [ -n "${BLOOD_DB:-}" ]; then mkdir -p "$BLOOD_DB"; export BLOOD_DB; fi
}

need_java() {
    if [ -z "${JAVA_HOME:-}" ] && [ -x /usr/libexec/java_home ]; then JAVA_HOME=$(/usr/libexec/java_home 2>/dev/null || true); fi
    if [ -z "${JAVA_HOME:-}" ] && command -v javac >/dev/null; then
        JAVA_HOME=$(cd "$(dirname "$(readlink -f "$(command -v javac)")")/.." && pwd)
    fi
    [ -x "${JAVA_HOME:-}/bin/javac" ] || die "no JDK found. Set JAVA_HOME to a JDK $JAVA_RELEASE or later."
    export JAVA_HOME
}

need_android() {
    ANDROID_HOME=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
    if [ -z "$ANDROID_HOME" ]; then
        for d in "$HOME/Library/Android/sdk" "$HOME/Android/Sdk"; do
            if [ -d "$d" ]; then ANDROID_HOME=$d; break; fi
        done
    fi
    [ -d "$ANDROID_HOME" ] || die "no Android SDK found. Set ANDROID_HOME."
    BUILD_TOOLS=$ANDROID_HOME/build-tools/$ANDROID_BUILD_TOOLS
    ANDROID_JAR=$ANDROID_HOME/platforms/android-$ANDROID_COMPILE_SDK/android.jar
    [ -x "$BUILD_TOOLS/aapt2" ] || die "Android build-tools $ANDROID_BUILD_TOOLS are missing. Try: sdkmanager 'build-tools;$ANDROID_BUILD_TOOLS'"
    [ -f "$ANDROID_JAR" ] || die "Android platform $ANDROID_COMPILE_SDK is missing. Try: sdkmanager 'platforms;android-$ANDROID_COMPILE_SDK'"
    export ANDROID_HOME
}

need_ndk() {
    need_android
    ANDROID_NDK_HOME=${ANDROID_NDK_HOME:-$ANDROID_HOME/ndk/$ANDROID_NDK_VERSION}
    NDK_BIN=$(echo "$ANDROID_NDK_HOME"/toolchains/llvm/prebuilt/*/bin)
    [ -x "$NDK_BIN/llvm-strip" ] || die "Android NDK $ANDROID_NDK_VERSION is missing. Try: sdkmanager 'ndk;$ANDROID_NDK_VERSION'"
    export ANDROID_NDK_HOME
}

need_tinyasr() {
    [ -f "$TINYASR/Cargo.toml" ] || die "third_party/tinyasr is empty. Run: git submodule update --init"
}

# vendor host|android
# Blood links what it finds in blood/core/vendor, and a host linker stumbles over Android's library,
# so that folder holds TinyASR for one of the two at a time.
vendor() {
    local lib
    case $1 in
        host) lib=$OUT/native/host/libtinyasr.a ;;
        android) lib=$OUT/native/$ANDROID_ABI/libtinyasr.so ;;
        *) die "vendor: host or android" ;;
    esac
    [ -f "$lib" ] || die "TinyASR is not built yet. Run: make setup"
    rm -rf "$VENDOR"
    mkdir -p "$VENDOR/lib" "$VENDOR/include"
    cp "$lib" "$VENDOR/lib/"
    cp "$TINYASR"/include/*.h "$VENDOR/include/"
}

# models DIR: unpacks the speech models there, once, under the names blood/core/native/speech.c opens them by.
models() {
    local from="$SPEECH_RECOGNISER $SPEECH_VOICE_DETECTOR $SPEECH_LANGUAGE_DETECTOR"
    if [ -d "$1" ] && [ "$(cat "$1.from" 2>/dev/null)" = "$from" ]; then return; fi
    rm -rf "$1"
    mkdir -p "$1"
    gunzip -c "$TINYASR/models/$SPEECH_RECOGNISER.gz" > "$1/recogniser.tzf"
    gunzip -c "$TINYASR/models/$SPEECH_VOICE_DETECTOR.gz" > "$1/voice.onnx"
    gunzip -c "$TINYASR/models/$SPEECH_LANGUAGE_DETECTOR.gz" > "$1/languages.bin"
    echo "$from" > "$1.from"
}

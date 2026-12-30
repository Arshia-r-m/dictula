#!/usr/bin/env bash
# Builds TinyASR twice: a shared library for Android, and a static one for this computer, which the tests link.
# Needs Rust with the Android target: rustup target add aarch64-linux-android
. "$(dirname "$0")/env.sh"
need_ndk
need_tinyasr

target=${DICTULA_CARGO_TARGET:-$OUT/cargo}
linker=$(echo "$RUST_ANDROID_TARGET" | tr 'a-z-' 'A-Z_')
export "CARGO_TARGET_${linker}_LINKER=$NDK_BIN/${RUST_ANDROID_TARGET}${ANDROID_MIN_SDK}-clang"
# Android 15 phones may use 16 KB memory pages, and only load libraries that are aligned for them.
export "CARGO_TARGET_${linker}_RUSTFLAGS=-C link-arg=-Wl,-soname,libtinyasr.so -C link-arg=-Wl,-z,max-page-size=16384"

cd "$TINYASR"
cargo rustc --release --features c-api --crate-type cdylib --target "$RUST_ANDROID_TARGET" --target-dir "$target"
cargo rustc --release --features c-api --crate-type staticlib --target-dir "$target"

mkdir -p "$OUT/native/$ANDROID_ABI" "$OUT/native/host"
cp "$target/$RUST_ANDROID_TARGET/release/libtinyasr.so" "$OUT/native/$ANDROID_ABI/"
"$NDK_BIN/llvm-strip" --strip-unneeded "$OUT/native/$ANDROID_ABI/libtinyasr.so"
cp "$target/release/libtinyasr.a" "$OUT/native/host/"
ls -l "$OUT/native/$ANDROID_ABI/libtinyasr.so" "$OUT/native/host/libtinyasr.a"

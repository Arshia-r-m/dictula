#!/usr/bin/env bash
# clean.sh [all]: removes the APK and what building it left behind; with `all`, everything that was built.
# It takes only what the scripts made, so an output folder that holds other things keeps them.
. "$(dirname "$0")/env.sh"
rm -rf "$OUT/work" "$OUT/dictula.apk" "$OUT/dictula.apk.idsig" "$OUT/try_file"
if [ "${1:-}" = all ]; then
    rm -rf "$OUT/native" "$OUT/models" "$OUT/models.from" "$OUT/test-clips" "${DICTULA_CARGO_TARGET:-$OUT/cargo}" "$VENDOR"
    rmdir "$OUT" 2>/dev/null || true
fi

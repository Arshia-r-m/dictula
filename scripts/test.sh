#!/usr/bin/env bash
# Blood's unit tests, then every clip of tests/clips.tsv through the real speech models on this computer.
# `make setup` has to run once before this.
. "$(dirname "$0")/env.sh"
need_blood
need_tinyasr

vendor host
models "$OUT/models"
(cd "$ROOT/blood" && blood test dictula dictula.ui && blood build dictula.try_file -o "$OUT/try_file")

# English clips are spoken by a macOS voice, which may not be shared, so each computer makes its own.
"$ROOT/scripts/make-test-clips.sh" || true

# clip FILE LANGUAGE WORDS: heard in that language, stopped by itself, and with these words in it (* in them stands for anything).
clip() {
    local got code=1
    if [ "$2" = fa ]; then code=2; fi
    got=$("$OUT/try_file" "$OUT/models" "$1")
    case $got in
        "phase=1 "*" lang=$code "*$3*) echo "ok   $(basename "$1")" ;;
        *) echo "FAIL $(basename "$1"): $got"; return 1 ;;
    esac
}

pids=() skipped=0
while IFS=$'\t' read -r file language words; do
    case $file in ''|'#'*) continue ;; esac
    path=$ROOT/tests/data/$file
    if [ ! -f "$path" ]; then path=$OUT/test-clips/$file; fi
    if [ ! -f "$path" ]; then echo "skip $file (made on macOS only)"; skipped=$((skipped + 1)); continue; fi
    clip "$path" "$language" "$words" &
    pids+=($!)
done < "$ROOT/tests/clips.tsv"

bad=0
for p in ${pids[@]+"${pids[@]}"}; do wait "$p" || bad=1; done
if [ $bad = 0 ]; then echo "clips: ${#pids[@]} passed, $skipped skipped"; fi
exit $bad

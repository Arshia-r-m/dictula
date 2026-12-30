#!/usr/bin/env bash
# Makes the English and the mixed test clips in out/test-clips, on macOS.
# They are spoken by a system voice. Apple allows those for personal use only, so the clips are not in the
# repository, and every computer makes its own. Elsewhere the tests skip them.
. "$(dirname "$0")/env.sh"

clips=$OUT/test-clips
all=1
for clip in en1 en2 en3 en4 mix1; do [ -f "$clips/$clip.16k.wav" ] || all=0; done
if [ $all = 1 ]; then exit 0; fi
if ! command -v say >/dev/null || ! command -v afconvert >/dev/null; then
    echo "no macOS voice here: the English and mixed clips are skipped" >&2
    exit 1
fi
mkdir -p "$clips"

speak() { # NAME TEXT
    say -v "$DICTULA_TTS_VOICE" -o "$clips/$1.aiff" "$2"
    afconvert -f WAVE -d LEI16@16000 -c 1 "$clips/$1.aiff" "$clips/$1.16k.wav"
    rm "$clips/$1.aiff"
}

le32() { printf "\\x$(printf %02x $(($1 & 255)))\\x$(printf %02x $(($1 >> 8 & 255)))\\x$(printf %02x $(($1 >> 16 & 255)))\\x$(printf %02x $(($1 >> 24 & 255)))"; }

join() { # OUT GAP_MS SKIP_MS CLIP [SKIP_MS CLIP]...: 16 kHz mono 16-bit clips end to end, with silence between them.
         # SKIP_MS drops that much from the start of the clip after it.
    local out=$1 gap=$2 raw first=1 size
    shift 2
    raw=$(mktemp)
    while [ $# -ge 2 ]; do
        if [ $first = 0 ]; then head -c $((gap * 32)) /dev/zero >> "$raw"; fi
        first=0
        tail -c +$((45 + $1 * 32)) "$2" >> "$raw"
        shift 2
    done
    size=$(wc -c < "$raw")
    {
        printf RIFF; le32 $((size + 36)); printf 'WAVEfmt '; le32 16
        printf '\x01\x00\x01\x00'; le32 16000; le32 32000; printf '\x02\x00\x10\x00'
        printf data; le32 "$size"; cat "$raw"
    } > "$out"
    rm "$raw"
}

speak en1 "Remind Sara that the release moves to Thursday."
speak en2 "Order two more monitors for the new desks. [[slnc 700]] Then ask them to send the invoice."
# A word or two, as people say to try it. The recogniser gives nothing for these until they are read again as only the speech.
speak en3 "Testing."
speak en4 "One two three."
# One recording that changes language after a pause of about a second. fa1 starts with 1.9 s of room noise,
# which has to go: with it the pause is long enough for the dictation to stop there, as it should.
join "$clips/mix1.16k.wav" 500 0 "$clips/en2.16k.wav" 1800 "$ROOT/tests/data/fa1.16k.wav"
ls -l "$clips"

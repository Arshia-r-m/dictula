# Third-party notices

What Dictula ships or builds with that others made. Dictula itself is under the Apache License 2.0: see [LICENSE](LICENSE).

## In the app

| What | Where | Licence |
|---|---|---|
| [TinyASR](https://github.com/dkaraush/tinyasr): the library, and the models `en-fa.tzf`, `tinylid.bin` and `silero_vad.onnx` from its `models/` folder | `third_party/tinyasr` (submodule), `libtinyasr.so` and `assets/models/` in the APK | Apache 2.0. The licence text goes into the APK as `assets/LICENSE-TinyASR.txt`. See TinyASR's README for the data its models were trained on. |
| [Blood](https://github.com/anomalyco/blood): runtime and standard library, compiled into `libdictula.so` | not in this repository | MIT. Blood's own `THIRD-PARTY-NOTICES.md` lists what it includes in turn. |
| Blood's Android host: the C and Java files that let its UI library draw on Android, v0.0.26, unchanged | `blood/android/host`, `android/app/src/main/java/org/bloodlang/ui` | MIT, Copyright (c) 2026 Anomaly, `blood/android/host/LICENSE` |
| [Inter](https://github.com/rsms/inter) | `android/app/src/main/assets/Inter.ttf` | SIL Open Font License 1.1, `OFL-Inter.txt` beside it |
| [Vazirmatn](https://github.com/rastikerdar/vazirmatn) | `android/app/src/main/assets/Vazirmatn.ttf` | SIL Open Font License 1.1, `OFL-Vazirmatn.txt` beside it |
| [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono) | `android/app/src/main/assets/JetBrainsMono.ttf` | SIL Open Font License 1.1, `OFL-JetBrainsMono.txt` beside it |

The icons and the logo in `android/app/src/main/res/drawable` and `blood/ui/src/glyphs.blood` were drawn for Dictula.

## In the tests only

| What | Where | Licence |
|---|---|---|
| Three Persian recordings and their transcripts from [FLEURS](https://huggingface.co/datasets/google/fleurs) by Google (`fa_ir`, test split) | `tests/data/fa*.16k.wav`, `tests/data/fa*.txt` | CC BY 4.0. Stored as 16 kHz WAV, otherwise unchanged. |

The English test clips are not in the repository. `scripts/make-test-clips.sh` makes them on your own Mac with a system
voice, because Apple's licence allows those voices for personal use only.

## Design

The look follows [Hex](https://github.com/anomalyco/hex) by Anomaly. No code or artwork is taken from it.

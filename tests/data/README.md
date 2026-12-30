# Test recordings

16 kHz, mono, 16-bit WAV. `../clips.tsv` says what each must come out as.

| File | Source | Licence |
|---|---|---|
| `fa1.16k.wav`, `fa2.16k.wav`, `fa3.16k.wav` | [FLEURS](https://huggingface.co/datasets/google/fleurs) by Google, Persian (`fa_ir`), test split. The `.txt` beside each is its transcript from the dataset. | CC BY 4.0 |

`en1` to `en4` and `mix1` are not here. `scripts/make-test-clips.sh` makes them in `out/test-clips` on macOS, because they are
spoken by a system voice that Apple licenses for personal use only. On other systems the tests skip them.

Add only recordings you are allowed to share, and say here where each came from.

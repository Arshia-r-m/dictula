# Architecture

Dictula is one Blood library inside a thin Android shell.

```
 microphone ─► Recorder.java ─► libdictula.so (Blood) ─► libtinyasr.so (Rust) ─► text
                                      │
 taps ─► MainActivity.java ◄──────────┘  screens, as lists of parts
```

## Who does what

| Layer | Files | Job |
|---|---|---|
| Blood | `blood/src/dictation.blood`, `pause.blood`, `text.blood` | Takes audio in pieces, decides when the speaker has finished, splits a recording where the language changes, and returns the text |
| Blood | `blood/src/screens.blood`, `store.blood` | Says what is on each of the app's seven screens, answers taps, keeps settings and history |
| C | `blood/native/speech.c` | Calls TinyASR's C interface for Blood |
| C | `blood/native/bridge.c` | Lets Java call Blood's exported functions (JNI) |
| Java | `Core.java`, `Recorder.java` | Loads the library, unpacks the models, records, copies to the clipboard |
| Java | `MainActivity.java`, `Ui.java` | Draws what Blood describes, with Android's own views |
| Java | `BubbleService.java`, `SheetActivity.java`, `DictateTile.java` | The floating bubble, the hold-home sheet, the Quick Settings tile |

The rule: **logic goes in Blood, Java does only what Android demands of Java.** Overlay windows, the microphone, foreground
services and the assistant role are Java-only on Android, which is why there is more Java than Blood.

## How a screen gets drawn

Blood doesn't draw. `draw` in `screens.blood` returns a screen as JSON: a list of parts such as a title, a card of rows,
a switch or a button, each with its text and the name of the action a tap sends back.

```json
{"screen":"home","parts":[
  {"k":"top","text":"Dictula","act":"settings"},
  {"k":"status","on":true,"text":"Ready","more":"· en-fa · on device"},
  {"k":"record","text":"Dictate now","act":"dictate"}
]}
```

`MainActivity.java` turns each part into a view. A tap goes back to Blood as the action's name, Blood changes its state and
answers with what Java should do next (ask for a permission, start the bubble), and the screen is drawn again.

So the content, order, wording and navigation of the app's screens live in Blood and are covered by its tests. Colours,
sizes and layout live in `Ui.java`. The bubble, its result card and the hold-home sheet are small enough that Java holds
their content too.

Blood ships a UI library (`pkg/ui`) with an Android host. Dictula doesn't use it yet: the bubble, the
microphone service and the assistant role need Android components written in Java, so the shell had to exist anyway.

## Why the binaries are small

Measured on version 0.2.1:

| File | Size | Holds |
|---|---|---|
| `libdictula.so` | 437 KB | All of the Blood code, Blood's runtime and standard library parts in use, and the C glue |
| `classes.dex` | 84 KB | All of the Java |
| `libtinyasr.so` | 1.06 MB | TinyASR |

- **Blood compiles to machine code ahead of time**, through LLVM. There is no interpreter or virtual machine to ship.
- **No garbage collector and no hidden reference counts.** Ownership is checked when compiling, so the runtime that comes
  along is small.
- **Calls are resolved when compiling.** Blood has no dynamic dispatch, generics are specialised, and what isn't reached
  isn't kept. The library exports 18 functions and needs only the C library besides TinyASR.
- **The shell ships no UI framework.** It is plain Java against the views already on the phone: no AndroidX, no Kotlin
  runtime, no Compose, which is what usually makes even a small Android app several megabytes.

The 38 MB of the APK are the speech models.

## Limits that come from the stack

- Blood has one Android target, 64-bit ARM.
- Blood's host linker can't be handed Android's TinyASR, so `blood/vendor/` holds one platform's library at a time and the
  scripts swap it (`vendor` in `scripts/env.sh`).
- TinyASR reads a recording in one language. Dictula splits at pauses and reads each stretch in its own, which is why a
  switch in mid-sentence is lost.

# Architecture

Dictula is one Blood library, which also draws the interface, inside a thin Android shell.

```
 microphone ─► Recorder.java ─► libdictula.so (Blood) ─► libtinyasr.so (Rust) ─► text

 screen ◄── Vulkan ◄── dictula.ui (Blood) ◄── what to show ── the activities and the bubble's service (Java)
                            └── what was tapped ──────────────►
```

## Who does what

| Layer | Files | Job |
|---|---|---|
| Blood, `dictula` | `blood/core/src/dictation.blood`, `pause.blood`, `text.blood` | Takes audio in pieces, decides when the speaker has finished, splits a recording where the language changes, and returns the text |
| Blood, `dictula` | `blood/core/src/screens.blood`, `talk.blood`, `store.blood` | Says what is on each of the app's seven screens, in the bubble and in the sheet, answers taps, keeps settings and history |
| Blood, `dictula.ui` | `blood/ui/src` | Draws that. `page.blood`, `bubble.blood` and `sheet.blood` are the layouts, `look.blood` the colours and type, `glyphs.blood` the icons and the voice, `words.blood` Persian lines |
| Blood, `dictula.android` | `blood/android/src` | The functions Android calls: `core.blood` for `Core.java`, `view.blood` for Blood's view |
| C | `blood/core/native/speech.c`, `blood/android/native/bridge.c` | Calls TinyASR for Blood, and lets Java and Blood call each other (JNI) |
| C and Java, Blood's own | `blood/android/host`, `org/bloodlang/ui` | A view with a Vulkan surface, touch, text shaping, the text field and accessibility |
| Java | `Core.java`, `Recorder.java` | Loads the library, unpacks the models, records, copies to the clipboard |
| Java | `Stage.java` | One Blood view: tells it what to show and hears what was tapped |
| Java | `MainActivity.java`, `BubbleService.java`, `SheetActivity.java`, `DictateTile.java` | Windows, permissions, the notification, the tile. None of them draws |

The rule: **logic and looks go in Blood, Java does only what Android demands of Java.** Overlay windows, the microphone,
foreground services and the assistant role are Java-only on Android.

## How a screen gets drawn

`page` in `screens.blood` returns a screen as data: a list of parts such as a title, a card of rows, a switch or a button, each
with its text and the name of the action a tap sends back. `page.blood` draws that list.

The app's state lives on Android's main thread and every Blood view has a thread of its own, so what to show crosses over as
JSON, through Java, which doesn't look inside. A tap comes back as the action's name. Blood changes its state and answers with
what Java should do next (ask for a permission, start the bubble), and the screen is sent again.

The bubble and the sheet work the same way with a `Talk`: how far the dictation is, what came out, and whether the menu is open.
`talk.blood` turns that into words, `bubble.blood` and `sheet.blood` draw them.

Three things are less obvious:

- **The bubble has two windows.** Its own never changes size or moves on its own, because Android slides a window that does.
  What it has to say is in a second one. Android can't size a window by what Blood draws in it, so Blood lays the content out as
  if there were room without end, asks for the size that took, and shows it once the window has it.
- **Java follows the finger that drags the bubble**, because the window moves with it and only the place on the screen counts.
- **Persian lines are broken by hand** (`words.blood`). Blood gives Android one line at a time, and Android takes a line's
  direction from its first letter, which goes wrong where a Persian line starts with an English word.

## Why the binaries are small

Measured on version 0.3.0:

| File | Size | Holds |
|---|---|---|
| `libdictula.so` | 1.52 MB | All of the Blood code, the parts in use of its runtime, standard library and UI library, the Vulkan renderer with its shaders, and the C glue |
| `classes.dex` | 170 KB, 85 KB compressed | All of the Java, more than half of it Blood's view |
| `libtinyasr.so` | 1.06 MB | TinyASR |

Version 0.2.1, which drew with Android's views, had 0.44 MB and 84 KB in the first two.

- **Blood compiles to machine code ahead of time**, through LLVM. There is no interpreter or virtual machine to ship.
- **No garbage collector and no hidden reference counts.** Ownership is checked when compiling, so the runtime that comes
  along is small.
- **Calls are resolved when compiling.** Blood has no dynamic dispatch, generics are specialised, and what isn't reached
  isn't kept. Besides TinyASR the library needs only what is on every phone.
- **No UI framework from elsewhere.** No AndroidX, no Kotlin runtime, no Compose, which is what usually makes even a small
  Android app several megabytes.

The other 36 MB of the APK are the speech models.

What Blood's drawing costs, on an emulator: 28 MB of memory instead of 21 for the app's first page, and 40 instead of 30 with
only the bubble on screen. It starts as fast as before.

## Limits that come from the stack

- Blood has one Android target, 64-bit ARM.
- Blood's Android host has to be copied into this repository, see `blood/android/host/README.md`.
- Blood's host linker can't be handed Android's TinyASR, so `blood/core/vendor/` holds one platform's library at a time and the
  scripts swap it (`vendor` in `scripts/env.sh`).
- TinyASR reads a recording in one language. Dictula splits at pauses and reads each stretch in its own, which is why a
  switch in mid-sentence is lost.

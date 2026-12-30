# Changelog

## 0.4.0

- The app's ID is `io.github.arshia_r_m.dictula`, and `APP_ID` in `config.env` sets it. It was `app.dictula`, a domain
  that isn't the project's. To a phone this is a new app: it installs beside an older Dictula, which keeps its settings
  and history until you remove it.

## 0.3.2

- The speech models are named in one place, `config.env`. The app unpacks whatever the build put into it, once for every
  build that is installed, and removes the models of the build before.
- Every Blood package has a folder of its own: `blood/core`, `ui`, `android` and `try_file`.
- `make clean` and `make distclean` follow `DICTULA_OUT`.

## 0.3.1

- Has the fixes of 0.2.2 for recordings that came back empty. 0.3.0 did not.
- With larger text, "Redo as Persian" stays on one line: a button gets the room its label needs, and two that don't fit
  beside each other lie under each other.
- With larger text, a message that is too long to lie beside the bubble goes above it, not under the bubble.

## 0.3.0

- Blood draws the whole interface: every screen, the bubble and the dictation sheet. Java is left with what Android demands
  of it, and with 900 fewer lines.
- A screen reader gets the headings, switches and notes from Blood, and "Open the menu" on the bubble.
- The APK is 2 MB larger, and the app takes 7 to 10 MB more memory.

## 0.2.2

- A word or two ("Testing", "One, two, three") no longer comes back as nothing: when the recogniser returns no text, the
  speech alone is read again with silence around it. Of 24 short test phrases 21 are now read; it was about 14.
- A recording is read even when the language detector can't tell Persian from English, or no speech was noticed.
- When a recording gives no text, Dictula says why: no sound from the microphone, no speech, no words, or the speech
  model failed to load.
- If the unpacked speech model can't be read, it is unpacked once more before giving up.

## 0.2.1

- The bubble and the name show the full dotted logo. The status bar has a version with fewer, bigger dots.
- The setup screen says recording shows as a timer, since the logo's red dot is always there.

## 0.2.0

- New dark look across every screen, after Hex.
- New icon: two fangs in dots.
- One recording can hold Persian and English, when there is a pause where the language changes.
- The sound meter is made of dots and adapts to how loud the speaker is.
- "Dictate now" moved to the top of the home screen.

## 0.1.1

- The bubble no longer jumps when a dictation ends: it has a window of its own.
- The "فارسی + English" label wraps whole on narrow screens.

## 0.1.0

- First build: floating bubble, hold home, Quick Settings tile, automatic stop on a pause, history and settings.

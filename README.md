# Dictula

Tap a floating bubble in any Android app, talk in Persian or English, and the text is on your clipboard, ready to paste.
Speech is recognised on the phone. The app has no internet permission.

<p>
  <img src="docs/screenshots/welcome.png" width="240" alt="The welcome screen">
  <img src="docs/screenshots/home.png" width="240" alt="The home screen">
  <img src="docs/screenshots/bubble.png" width="240" alt="The bubble over another app">
</p>

> [!WARNING]
> **Dictula is beta software on a pre-alpha stack. It is not ready for production.**
>
> - **Blood**, the language the app is written in, is [early pre-alpha](https://github.com/anomalyco/blood#readme). It changes
>   daily, promises no compatibility before 1.0, and its ownership checker has known gaps.
> - **TinyASR**, the speech recogniser, was days old when this was written.
> - **Dictula itself** has been tried on an emulator, one phone and a handful of recordings, and has had no security review.
>
> Use it to learn from and to play with. Don't dictate anything you can't afford to see mistyped.

## What it does

- **Three ways to start:** a floating bubble over every app, holding the home button (Dictula registers as the phone's
  assistant), and a Quick Settings tile.
- **One tap, no stop button needed:** it stops by itself when you pause, and copies the text.
- **Persian and English**, detected by itself. One recording can hold both, as long as you pause where the language changes.
- **Private:** no network permission, no account, no recordings kept. History holds text only, for seven days, and can be off.

## How it is built

| Part | Language | Lines | What it does |
|---|---|---|---|
| [`blood/core`](blood/core) | [Blood](https://github.com/anomalyco/blood) | 1,000 | The dictation, when it stops, language switching, settings, history, and what every screen, the bubble and the sheet say |
| [`blood/ui`](blood/ui) | Blood | 1,000 | Draws all of it: layout, type, icons, Persian text, the voice as dots |
| [`blood/android`](blood/android) | Blood | 300 | What Android calls: one view per window |
| [`android/app/src/main/java`](android/app/src/main/java/io/github/arshia_r_m/dictula) | Java | 1,100 | What Android demands of Java: windows, permissions, the microphone, the notification, the tile |
| [`blood/core/native`](blood/core/native), [`blood/android/native`](blood/android/native) | C | 300 | Glue between Blood, TinyASR and Java |
| [`blood/android/host`](blood/android/host) and `org/bloodlang/ui` | C, Java | not ours | Blood's own Android host, copied unchanged |
| [`third_party/tinyasr`](https://github.com/dkaraush/tinyasr) | Rust | not ours | Speech recognition, voice detection and language detection |

**Who draws the interface?** Blood does, all of it, with its own UI library on Vulkan. Android still shapes the letters, lends
its text field for editing, and draws the notification and the tile. Java opens the windows and passes on what was tapped.
[docs/architecture.md](docs/architecture.md) has the details.

**What is in the APK?** About 40 MB, nearly all of it speech models:

| Part | Size in the APK |
|---|---|
| Speech models (TinyASR `en-fa`, language detection, voice detection) | 35.9 MB |
| TinyASR's code (Rust) | 1.1 MB |
| Everything written in Blood, with its runtime, UI library and Vulkan renderer | 1.5 MB |
| Fonts (Inter, Vazirmatn, JetBrains Mono) | 1.4 MB |
| The Java, compiled | 0.08 MB |

## Build

It builds on macOS and should on Linux. It has only been built on macOS on Apple silicon.

You need:

- [Blood](https://github.com/anomalyco/blood), exactly the version in `config.env`
- a JDK
- the Android SDK with build-tools, a platform and the NDK
- Rust with the Android target: `rustup target add aarch64-linux-android`

[`config.env`](config.env) says which version of each. The scripts check, and name what is missing.
The first build needs the internet once: Blood fetches its UI library at the versions in `blood/package.lock`.

```sh
git clone --recurse-submodules https://github.com/Arshia-r-m/dictula
cd dictula
make setup     # builds TinyASR, once
make test      # unit tests, then real recordings through the speech models
make apk       # out/dictula.apk
make install   # onto the phone or emulator that adb sees
```

There is no Gradle. [`scripts/build-apk.sh`](scripts/build-apk.sh) calls `blood`, `aapt2`, `javac`, `d8`, `zipalign` and
`apksigner` one after the other.

### Configuration

Nothing about your machine is in the scripts.

- [`config.env`](config.env) has every version and setting: the app's ID and version, SDK levels, tool versions, which speech models
  ship, and the signing defaults.
- `config.local.env` is yours and is not in git. Copy [`config.local.env.example`](config.local.env.example) to it for tool
  paths, a different output folder or a release key.
- Any of them can also come from the environment: `APP_VERSION_NAME=0.4.0 make apk`.

Without any of that, the scripts look for `blood` and `javac` on `PATH`, and for the Android SDK in `ANDROID_HOME` or its
default folder.

### Signing

The first build makes a debug key in `.signing/`. Keep it while you test: Android installs an update only over the same
signature. For a build you hand to others, set `DICTULA_KEYSTORE`, `DICTULA_KEY_ALIAS` and `DICTULA_KEYSTORE_PASS` to your
own key, and keep both out of the repository.

## Project layout

```
android/app/src/main/   the Android shell, in the usual layout: AndroidManifest.xml, java/, res/, assets/
blood/                  the Blood workspace, one folder a package; tests are the *_tests.blood files
  core/                 dictula: the app without a screen, and the C glue to TinyASR
  ui/                   dictula.ui: draws it, and knows nothing about Java
  android/              dictula.android: what Android calls, the C glue to Java, and Blood's Android host
  try_file/             dictula.try_file: plays a recording through the core on this computer, for the tests
scripts/                what the Makefile runs; env.sh reads the configuration and finds the tools
tests/                  clips.tsv says what each recording must come out as; data/ has the recordings
third_party/tinyasr/    git submodule
docs/                   architecture notes and screenshots
config.env              versions and settings
out/                    everything that is built (not in git)
```

## Good to know

- Android 10 or later, 64-bit ARM only. Blood has no other Android target.
- After a reboot the bubble comes back once you open Dictula. Android gives a service the microphone only if it starts
  while the app is on screen.
- Some apps hide every floating window. Hold home and the tile work there.
- Android 13 and later show their own preview of whatever is copied. No app can turn that off.
- A language switch in the middle of a sentence, with no pause, comes out in one language.
- The interface is English only.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). Security reports: [SECURITY.md](SECURITY.md).

## Licence

Dictula is licensed under the [Apache License 2.0](LICENSE). What it ships from others keeps its own licence:
see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Credits

- [Blood](https://github.com/anomalyco/blood) by Anomaly, MIT.
- [TinyASR](https://github.com/dkaraush/tinyasr) and its models, Apache 2.0.
- The look follows [Hex](https://github.com/anomalyco/hex), Anomaly's dictation app. No code or artwork is taken from it.
- Fonts, test recordings and everything else that ships: [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

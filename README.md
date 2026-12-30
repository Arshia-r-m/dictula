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
| [`blood/src`](blood/src) | [Blood](https://github.com/anomalyco/blood) | 1,200 | The dictation, when it stops, language switching, settings, history, and what is on each screen of the app |
| [`android/app/src/main/java`](android/app/src/main/java/app/dictula) | Java | 2,000 | Everything that touches Android: drawing, the bubble, the microphone, the notification, the tile |
| [`blood/native`](blood/native) | C | 240 | Glue between Blood, TinyASR and Java |
| [`third_party/tinyasr`](https://github.com/dkaraush/tinyasr) | Rust | not ours | Speech recognition, voice detection and language detection |

**Who draws the interface?** Java does, with the views Android already has. Blood decides what each screen of the app says
and holds, hands that over as a list of parts, and Java turns the parts into views. The bubble, the result card and the
hold-home sheet are Java alone. Blood has its own UI library with an Android host, and Dictula doesn't use it yet.
[docs/architecture.md](docs/architecture.md) has the details.

**What is in the APK?** About 38 MB, nearly all of it speech models:

| Part | Size in the APK |
|---|---|
| Speech models (TinyASR `en-fa`, language detection, voice detection) | 35.9 MB |
| TinyASR's code (Rust) | 1.1 MB |
| Fonts (Inter, Vazirmatn, JetBrains Mono) | 0.7 MB |
| The app's logic with Blood's runtime | 0.4 MB |
| The app's Java, compiled | 0.04 MB |

## Build

It builds on macOS and should on Linux. It has only been built on macOS on Apple silicon.

You need:

- [Blood](https://github.com/anomalyco/blood) 0.0.26, exactly
- a JDK 17 or later
- the Android SDK with build-tools 36.0.0, platform 35 and NDK 28.2
- Rust with the Android target: `rustup target add aarch64-linux-android`

```sh
git clone --recurse-submodules <this repository>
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

- [`config.env`](config.env) has every version and setting: the app's version, SDK levels, tool versions, which speech models
  ship, and the signing defaults.
- `config.local.env` is yours and is not in git. Copy [`config.local.env.example`](config.local.env.example) to it for tool
  paths, a different output folder or a release key.
- Any of them can also come from the environment: `APP_VERSION_NAME=0.3.0 make apk`.

Without any of that, the scripts look for `blood` and `javac` on `PATH`, and for the Android SDK in `ANDROID_HOME` or its
default folder.

### Signing

The first build makes a debug key in `.signing/`. Keep it while you test: Android installs an update only over the same
signature. For a build you hand to others, set `DICTULA_KEYSTORE`, `DICTULA_KEY_ALIAS` and `DICTULA_KEYSTORE_PASS` to your
own key, and keep both out of the repository.

## Project layout

```
android/app/src/main/   the Android shell, in the usual layout: AndroidManifest.xml, java/, res/, assets/
blood/                  the Blood package: src/ (tests are the *_tests.blood files), native/ (C glue)
scripts/                build-tinyasr.sh, build-apk.sh, test.sh, install.sh; env.sh finds the tools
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

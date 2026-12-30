# Contributing

Thanks for looking. Dictula is small and experimental, so the bar is: it builds, the tests pass, and the app still has no
internet permission.

## Before you start

- Read the warning in the [README](README.md): the stack is pre-alpha and will break.
- Build it once: `make setup && make test && make apk`.
- For anything larger than a fix, open an issue first.

## Rules of the house

- **Logic goes in Blood.** Java does only what Android demands of Java. [docs/architecture.md](docs/architecture.md) says
  which is which.
- **Stay on the Blood version in `config.env`.** A Blood upgrade is its own pull request, with nothing else in it.
- **Nothing about your machine in the repository.** Paths and keys go in `config.local.env`. New versions and settings go
  in `config.env`.
- **No new permissions** without a discussion, and never `INTERNET`.
- **No new dependencies** in the Android shell. It has none, and that is why it is 84 KB.

## Tests

`make test` runs Blood's unit tests (`blood/src/*_tests.blood`) and then real recordings through the speech models
(`tests/clips.tsv`).

- Change to the dictation logic: add a unit test.
- Change to how speech is read: add a recording you may share to `tests/data`, a line to `tests/clips.tsv`, and its source
  and licence to `tests/data/README.md`.
- Change to the interface: try it on a phone or emulator, with a narrow screen and large text, and say in the pull request
  what you tried.

## Style

- Blood: `blood lint` clean. Tests sit beside the code as `*_tests.blood`.
- Java: four spaces, no wildcard imports, the same plain style as the files around it.
- Shell: `bash`, `set -euo pipefail` (from `scripts/env.sh`), and it has to run on the bash 3.2 that macOS has.
- Comments say why, in plain words.

## Pull requests

One change per pull request. Say what you changed, how you tested it, and what you did not test.

What you contribute is licensed under the [Apache License 2.0](LICENSE), like the rest of Dictula.

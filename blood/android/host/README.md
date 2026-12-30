# Blood's Android host

These files are not Dictula's. They are the part of Blood's UI library that talks to Android in C, copied unchanged from
`pkg/ui` of [Blood](https://github.com/anomalyco/blood) v0.0.26 (commit `5e39bf1`), under the MIT licence in
[LICENSE](LICENSE). They keep the folders they have there, because they include each other by path.

They are here because Blood can't use them from its own package yet: a package may name only C files that lie inside it, and
the installed toolchain comes with the library's Blood code but not with its Android host.

The Java half, `BloodView`, `BloodEditor` and `BloodAccessibility`, is in `android/app/src/main/java/org/bloodlang/ui`.

Left out because the app doesn't need them: the shader sources (`shaders_*.h` hold them compiled), the test files, and
`bootstrap_android.c`, which is for apps without any Java.

**With a new version of Blood**, replace both halves from the same tag as `BLOOD_VERSION` in `config.env`. The C, the Java and
the compiler have to match.

# Security

Dictula is beta software on a pre-alpha stack and has had no security review. Treat it that way.

## What it is meant to guarantee

- The app has no `INTERNET` permission, so audio and text can't leave the phone through it.
- Recordings are never written to storage. History keeps text only, inside the app's private folder.
- The microphone is used only between a tap and the end of that recording.

A way around any of these is a security bug.

## What it does not protect against

- Text on the clipboard can be read by the keyboard and by whatever app is in front, like anything else you copy.
- Blood's ownership checker has [known gaps](https://github.com/anomalyco/blood/blob/dev/.github/SECURITY.md), so memory
  safety is not proven.
- TinyASR parses audio and model files in native code that is as new as the rest.

## Reporting

Please report privately, through GitHub's "Report a vulnerability" on this repository's Security tab, and not in a public
issue. Say what you found, how to reproduce it, and which version.

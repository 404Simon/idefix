# Idefix

Idefix is an Android app for searching, reading and editing an Obsidian vault.
It also manages todo lists and opens lecture files. It is built for the Pixel 10
Pro Fold and runs on Android 10 or newer. Your notes stay plain Markdown files.
The app database only holds a search index, recent notes and reading positions.

## Build and install

You need JDK 21, Android SDK 37 and network access for the fonts.

```bash
export ANDROID_HOME=/path/to/Android/Sdk
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Sign release builds with your own key and compile them after the install.
Animations stutter in an uncompiled app.

```bash
adb install --no-incremental -r idefix.apk
adb shell cmd package compile -m speed -f dev.idefix.app
```

## Test

```bash
./gradlew testDebugUnitTest
./gradlew connectedDebugAndroidTest
```

The second command needs a device or an emulator. It uses a test vault.

## Use

Type one of these letters first in the empty search field:

| Key | Action |
| --- | --- |
| `f` | search filenames |
| `g` | search full text |
| `m` | list files that start with `Modul_` |
| `n` | create a note |

With a keyboard, `Ctrl+K` opens search, `Ctrl+S` saves, `Ctrl+F` finds text in a
note and `Escape` closes it.

Todo lists are files named `TODO.md` or `<name>.TODO.md`:

```markdown
- [ ] Buy milk
  due: 2026-10-30 18:00
  Oat milk, not soy.
```

Each subfolder of the lectures folder is one lecture.

## Limitations

- Search reads the index. Press sync after you change files outside the app.
- `[[wiki links]]` and heading anchors do not work. Markdown links do.
- If another app changed a note, you can reload it or overwrite it, not merge.
- Files over 16 MB are not opened or indexed.

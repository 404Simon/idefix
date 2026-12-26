# Idefix

Idefix is a native Android app for searching, reading, editing and managing tasks in an existing Obsidian vault. It is built for the Google Pixel 10 Pro Fold: a single-pane, bottom-navigation layout on the cover display and a navigation rail with list/detail panes on the inner display.

The vault is accessed through Android's Storage Access Framework. Markdown files remain the source of truth; the app database only stores an index, file metadata and recent-activity state.

## Requirements

- JDK 21
- Android SDK 37 (compile SDK), build-tools 36/37
- An Android device or emulator with API 29+
- `adb` for installation

The project uses the Gradle wrapper; a machine-wide Gradle installation is not required.

## Build

```bash
export ANDROID_HOME=/path/to/Android/Sdk
./gradlew assembleDebug
```

The APK is written to:

```text
app/build/outputs/apk/debug/app-debug.apk
```

If `ANDROID_HOME` and `ANDROID_SDK_ROOT` both point to different SDK copies, unset
one or make them identical before invoking Gradle.

## Tests

Unit tests (JVM):

```bash
./gradlew testDebugUnitTest
```

Instrumentation tests (device/emulator must be attached):

```bash
./gradlew connectedDebugAndroidTest
```

The instrumentation suite includes a debug-only SAF-shaped document provider
(`app/src/debug/.../TestDocumentsProvider.kt`) that is used to exercise scanning,
reading, writing, indexing, FTS5, task editing and external-change reconciliation
without touching a real vault.

## Install and launch

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n dev.idefix.app/.MainActivity
```

Sign release builds with your own key, then install and compile them. Without the
last command the app runs uncompiled and its animations stutter.

```bash
adb install --no-incremental -r idefix.apk
adb shell am start -n dev.idefix.app/.MainActivity
adb shell cmd package compile -m speed -f dev.idefix.app
```

The first launch asks for a vault folder through `ACTION_OPEN_DOCUMENT_TREE`.
Read/write access is persisted with `takePersistableUriPermission`. No broad
storage permission is requested.

## Features

- The app opens on Tasks. Notes and Lectures are the other two tabs. Settings
  opens from the gear in each tab's header.
- Search by filename (fuzzy), full text (FTS5, ranked), exact text or regex.
  Chips under the search field switch between them.
- First-key commands when the search field is empty: `f` filename, `g` full
  text, `m` files starting with `Modul_`, `n` new note from a slugified title.
- Markdown preview with GFM tables, task lists and code fences. YAML
  frontmatter is shown as a collapsible card.
- Source editing with explicit save, highlighted find-in-note, restored cursor
  and scroll position, and a conflict dialog when another app changed the file.
- Relative Markdown links open the linked note, including `../` paths.
- Todo lists are `TODO.md` and `<name>.TODO.md` files. Todos have a title,
  details and a due date. *Hide future* hides todos that are not due yet. The
  trash button in a list deletes its file after a confirmation.
- Todo changes show immediately and are then written to the file:

  ```markdown
  - [ ] Buy milk
    due: 2026-10-30 18:00
    Oat milk, not soy.
  ```

- "All notes" lists every indexed note with a filter, and creates notes in an
  existing folder with a path such as `Projects/Plan`.
- Lectures reads a separate folder. Every top-level subfolder is one lecture.
  Text and code open in the app, other files open in their own app.
- From 600dp the app shows a navigation rail and two panes. Below that it shows
  one pane and a bottom bar.
- Matcha dark palette on true black, and a matching light palette.
- Keyboard shortcuts: `Ctrl+K` search, `Ctrl+S` save, `Ctrl+F` find in note,
  `Escape` close, arrow keys and `Enter` in search results.

## Architecture

```text
app/src/main/java/dev/idefix/app/
├── data/
│   ├── database/     Room entities, DAOs, FTS5 table
│   ├── index/        vault scan, reconciliation, rename detection
│   ├── lectures/     lectures folder
│   ├── recents/      recent notes and reading positions
│   ├── saf/          Storage Access Framework access shared by both folders
│   ├── search/       filename, FTS5, exact and regex search
│   ├── settings/     DataStore preferences
│   ├── tasks/        todo lists
│   └── vault/        notes in the vault folder
├── domain/           models, repository interfaces, search and todo logic
├── sync/             app-wide sync indicator
├── ui/               screens, view models, theme, components
└── util/             lines, frontmatter, hashing, file names
```

`AppContainer` wires the dependencies. `Messages` carries every snackbar text.
`IndexRepository.revision` changes after each index write, and the search and
tasks view models reload when it does.

The Figtree and Sofia Sans fonts are downloaded from Google Fonts at build time.

### Data integrity

- The database never replaces the Markdown file as the authoritative content.
- Todo edits rewrite only the affected checkbox block after verifying that the
  block still contains the expected title and completion state. Task blocks are
  kept compact and consistently separated; headings, paragraphs and the file's
  newline convention are preserved.
- The full-text index doubles as the read cache for todo lists. Every todo write
  reindexes its file, and the normal index reconciliation updates the cache when
  files change outside the app.
- The sync button and pull to refresh read only the notes that changed. Rebuild
  in Settings reads all of them.
- A shared `SyncCoordinator` exposes one app-wide sync state. It covers full
  index reconciliation as well as per-file reindexing and queued todo writes,
  so Search and Tasks show the same spinner whenever background work is active.
- Saves read the file from the provider first; an external change produces a
  conflict dialog with **Reload** and explicit **Overwrite** options.
- Notes in a folder that cannot be read keep their index entries and history. A
  vault that cannot be read leaves the index untouched.
- Files are saved only through a provider mode that truncates, so a shorter note
  never keeps old bytes at its end.

## Known limitations

- Files larger than 16 MB cannot be opened/indexed; regex search examines at most
  20,000 characters per line to bound pathological expressions.
- Conflict resolution is reload-or-overwrite; there is no line-based three-way
  merge.
- Full-text and regex search query the stored index. If Obsidian/Vim changed a
  file, open the result or rebuild the index; opening a note refreshes its entry.
- There is no continuous file-system observer and no WorkManager background job.
  Indexing runs in a coroutine while the app is alive and is resumable/rebuildable.
- SAF providers vary in rename/delete/write support; unsupported operations are
  reported in the UI. Writes are not necessarily atomic across all providers.
- Internal navigation follows standard Markdown links. Obsidian `[[wiki links]]`
  and heading anchors are not resolved.
- The adaptive splitter is not draggable and there is no third pane.
- The preview renders GFM; editing is plain Markdown source by design.

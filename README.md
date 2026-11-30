# ComfySMS

ComfySMS is a private Android SMS and MMS messaging app with a Material 3 redesign, per-chat customization, gentle
motion and security hardening. It is a fork of [QUIK](https://github.com/octoshrimpy/quik), itself a continuation of
[QKSMS](https://github.com/moezbhatti/qksms), and is licensed under GPL-3.0.

## Attribution and licence

- ComfySMS is forked from QUIK 4.3.7 (upstream `master`, commit `7f8b3371`). QUIK is developed by Marcos Jones
  ([@octoshrimpy](https://github.com/octoshrimpy)). QKSMS was created and maintained by Moez Bhatti
  ([@moezbhatti](https://github.com/moezbhatti)); QUIK would not exist without it.
- The `android-smsmms` module is based on [android-smsmms](https://github.com/klinker41/android-smsmms) by Jake and
  Luke Klinker.
- The licence is GPL-3.0 (see [LICENSE](LICENSE)). Existing copyright headers are kept. New files carry a
  "ComfySMS contributors" header with the same GPL wording. The About screen credits QUIK and QKSMS.
- The application ID is `app.comfysms` (debug builds: `app.comfysms.debug`), so it installs next to QUIK. The Kotlin
  packages and the Gradle namespace stay `dev.octoshrimpy.quik`.

## Features

ComfySMS-specific customization (Settings, and each conversation's Details screen):

- **Theme source:** a custom accent (QUIK palette or HSV picker), or **Dynamic**. Dynamic uses the system accent
  palette (`system_accent1_600` in light mode, `system_accent1_200` in dark mode), so it follows the wallpaper accent.
  It needs Android 12 (API 31) or later and is offered in the global picker only. A per-conversation colour still wins.
- **Pure black night mode (AMOLED):** black surfaces when night mode is active. It also applies with Dynamic colour, so
  toolbars, the search bar and dialogs stay `#000000`.
- **Per-conversation colours:** each conversation can have its own accent colour.
- **Bubble styles:** Rounded, Modern, Square or Pill, with custom or automatic incoming and outgoing colours. The text
  colour is chosen for contrast.
- **Chat background:** none, a solid colour, a gradient that fades from the theme colour, or an image. Each one can be
  set globally or for a single conversation.
  - **Where to find it:** the global background is in **Settings → Chat style → Background**. A conversation's own
    background is in its **conversation info** screen, under **Chat background**. Both open the same editor.
  - **Per chat:** the editor's **Background type** row chooses *Use global background*, *None*, *Solid colour*,
    *Gradient* or *Image…*. Any choice other than *Use global background* applies to that conversation only.
    **Reset to global** (per chat only) asks first, then deletes the chat's own image and settings, and the chat uses the
    global background again.
  - **Editor:** drag the preview to move the image, and use the sliders for **Zoom** (100–300%), **Dim** (0–80%) and
    **Blur** (0–25). **Reset position** returns the image to the centre. The preview shows the same crop the chat uses.
  - **Auto dim for readability** (off by default; a global switch, and per chat *Same as global*, *Off* or *On*): for
    bright images it adds up to 40 percentage points of dim. The total dim is capped at 80%.
  - **Match bubble colours** (off by default; same options): in a chat with an image background, incoming and outgoing
    bubbles take their colours from the image, and text on them keeps a contrast of at least 4.5:1. The Chat style
    preview does not show this; it shows a hint row instead.
  - **Picking an image:** the system photo picker is used, so ComfySMS requests no storage permission for it. Where the
    system has no photo picker, the system document picker is used instead (see Known limitations). Images up to 20 MB
    are accepted. Larger, unreadable or unsupported images (longest edge above 16384 px), and failed saves, are refused
    with a message.
  - **Storage:** an accepted image is saved as a JPEG copy (longest edge 2048 px, re-encoded so camera metadata is not
    kept) in the app's private files folder. Blur, dim and zoom are applied when the background is drawn.
  - **Deletion:** deleting a conversation removes its image and its per-chat settings. An image whose conversation no
    longer exists in the app or in the system messages is removed after the next completed sync.
  - **Backups:** chat backgrounds are not included in the JSON backup or in Android backup. After a restore or on a new
    phone, set them again.
- **Fonts and text size:** Lato (default), system sans, serif, monospace or condensed, plus QUIK's text sizes. Settings
  shows a live sample line for the chosen font and size.
- **Timestamps:** grouped, always shown, or shown on tap.
- **Avatars:** shown or hidden in chats and in the conversation list; circle or rounded-square shape.
- **Enter key:** newline (default) or send.
- **Notification LED colour:** off, white (default), or one of seven colours, globally or per conversation. On Android 8
  (API 26) and later the colour applies to notification channels created after the change; use the system channel
  settings to change an existing one.
- **Animations:** an in-app switch. Motion is off when the switch is off or the system animator duration scale is 0.
  It covers screen transitions, list and chat appear and send animations, row and layout changes in Settings, Compose
  and the theme picker, and the list's item animations. Progress indicators and the voice-recording animation still run,
  because they show state. See the known limitations for the few layout animations that ignore the switch.
- **Scheduling without exact alarms:** if exact alarms are denied, ComfySMS opens the system alarm settings and still
  schedules the message with an inexact alarm, which can fire a few minutes late. An undo-delay send goes out at once
  instead of waiting.
- **Limits for shares from other apps:** at most 10 attachments and 20 recipients are taken; extra ones are dropped with
  a message. Shared text is capped at 10,000 characters.
- **Conversation list:** Material 3 layout with a swipe reveal. Swipe actions are QUIK's set: archive, delete, block,
  call, read/unread, speak, or none.

Inherited from QUIK and QKSMS: SMS and MMS messaging, scheduled messages, blocking and archiving, backup and restore,
quick reply from notifications, attachments, and text-to-speech.

## Privacy and security

- **No `INTERNET` permission.** The merged release manifest does not declare it, cleartext traffic is disabled
  (`network_security_config`), and ComfySMS adds no network library, analytics or crash reporting.
- **`ACCESS_NETWORK_STATE` is declared** (read-only network state).
- **Default font:** Lato is requested through the Google Play services downloadable-fonts provider, which runs outside
  the app. The request is made when the font provider starts, whichever font is selected.
- **Backups:** `allowBackup="false"`, and the cloud and device-transfer rules exclude all domains. The in-app backup
  file is **not encrypted**, and the backup screen warns about it.
- **About screen:** has no Contact row, so no support email with device details is sent. There is no in-app support
  channel.
- **Logging:** release builds plant no log tree. Debug builds can write logs to the app's private `filesDir/logs`, enabled
  by a long press on the About row. R8 strips `Log` and `Timber` `v`, `d` and `i` calls in release.
- **Exported components:** the launcher activity, the share entry `ComposeShareAlias`, and the receivers and widgets the
  system needs. `ComposeActivity` is not exported. The share entry ignores internal extras from other apps, caps shared
  text, and accepts only content URIs that pass `UriSafety`, which rejects `file:` URIs and the system telephony
  providers (`mms`, `sms`, `mms-sms`, `telephony`, `icc`).
- **Message parts:** `MmsPartProvider` is read-only and parses part URIs strictly (`MmsPartUriParser`). Its queries
  accept only a fixed set of columns (other column requests return no result), and selections and sort orders are never
  passed to the system provider.
- **Chat background images:** picked through the system photo picker, with no new permission. Only a resized private copy
  is kept, in the app's files folder. It is deleted with its conversation and is excluded from Android backup and from
  the JSON backup.
- **Attachment file names:** names from other apps are sanitised, and a file that would land outside its target folder
  is refused.
- **Broadcast receivers:** the default-SMS and boot receivers act only on the intent actions they expect.
- **Speak-threads receiver:** not exported. Upstream exposed `.action.ACTION_SPEAK_MESSAGES` to other apps; automation
  that sent it no longer works.
- **PendingIntents:** immutable, except two allowlisted mutable ones (direct reply and the widget list template).
- **Dependencies:** `presentation/gradle.lockfile` pins the release runtime classpath, and an OSV scan gates shipping.
- **Static checks:** `tools/security/` verifies these properties against the source and the merged manifest (see
  [Tests and checks](#tests-and-checks)).

## Requirements

- JDK 17. Set `JAVA_HOME` to it; the examples use `/usr/lib/jvm/java-17-openjdk`.
- Android SDK with platform `android-36.1`, build-tools `36.1.0` and platform-tools.
- The Gradle wrapper is included (`./gradlew`, Gradle 9.6.1). Android Gradle Plugin 9.5.3 and Kotlin 2.2.21 are pinned in
  the build files.
- Minimum Android 6.0 (`minSdk 23`); `targetSdk 36`.

## Build

Set the environment (the SDK path is an example; use yours):

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk
export ANDROID_HOME=$HOME/Android/Sdk
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --install "platforms;android-36.1" "build-tools;36.1.0" "platform-tools"
```

Debug APK (no keystore needed):

```bash
./gradlew --offline assembleDebug
```

Output: `presentation/build/outputs/apk/debug/ComfySMS-v4.3.7-comfy.1-debug.apk`

Release APK:

```bash
./gradlew --offline :presentation:assembleRelease
```

Without a keystore the output is unsigned:
`presentation/build/outputs/apk/release/ComfySMS-v4.3.7-comfy.1-release-unsigned.apk`.

### Release signing with your own keystore

ComfySMS ships no signing key. To sign the release build:

1. Put your keystore at `presentation/my-release-key.keystore`. The signing config uses the key alias `quik_release`.
2. Create `.gradle/.gradlerc` in the repository root:

   ```
   storePassword=<your store password>
   keyPassword=<your key password>
   ```

3. Run `./gradlew --offline :presentation:assembleRelease`. Output:
   `presentation/build/outputs/apk/release/ComfySMS-v4.3.7-comfy.1-release.apk` (signed with your key).

Keep the keystore and `.gradle/.gradlerc` out of version control; both paths are gitignored. With `CI=true` the build
reads `keystore_password`, `key_alias` and `key_password` from the environment instead of `.gradlerc`; this path is not
exercised by the walk-through below.

## Tests and checks

Unit tests (plain JVM JUnit 4, no Robolectric or Mockito):

```bash
./gradlew --offline testDebugUnitTest
```

Full offline check, as run after each merge:

```bash
./gradlew --offline --no-daemon --console=plain testDebugUnitTest :presentation:processReleaseMainManifest \
  && python3 -I -m unittest discover -s tools/security/tests -t tools/security \
  && python3 -I tools/security/run_checks.py --skip S-DEPS
```

Lint (advisory): `./gradlew --offline :presentation:lintDebug`

### Static security checks: `tools/security/run_checks.py`

Reads the merged manifest (produced by `:presentation:processReleaseMainManifest`) and the sources.

| Option | Default | Meaning |
|---|---|---|
| `--only IDS` | all checks | Comma-separated check IDs to run |
| `--skip IDS` | none | Comma-separated check IDs to skip |
| `--exclude-path GLOB` | none | Repo-relative glob to exclude (S-PI, S-LOG, S-MOTION, S-RECV); repeatable |
| `--app-id ID` | from the build | `applicationId` override for the `{appId}` placeholder |
| `--root DIR` | repository root | Repository to check |

Check IDs: S-PERM, S-EXPORT, S-PI, S-LOG, S-BACKUP, S-NET, S-MOTION, S-THEME, S-FGS, S-BACK, S-RECV, S-TOOL, S-ATTRIB,
S-DEPS. Exit 0: all selected checks pass. Exit 1: a check failed. Exit 2: an input is missing.

`python3 -I tools/security/run_checks.py --only S-DEPS` checks offline that `security/osv-release.json` matches the
lockfile.

### OSV scan: `tools/security/osv_scan.py` (host step, needs network)

```bash
python3 -I tools/security/osv_scan.py --lockfile presentation/gradle.lockfile --out security/osv-release.json
```

Needs `osv-scanner` on `PATH`. Only package names and versions are sent to OSV. Defaults: `--lockfile`
`presentation/gradle.lockfile`, `--out` `security/osv-release.json`, `--root` the repository root. Run it again after any
change to the lockfile, then run the `S-DEPS` check above.

### Emulator checks (optional, need a device or emulator)

`python3 -I tools/qa/check_insets.py --serial <serial>` fails if an interactive element sits under a system bar or the
keyboard. Its unit tests: `python3 -I -m unittest discover -s tools/qa -p 'test_*.py'`.

## Known limitations

- **MMS is not verified on a real device.** The emulator cannot send or receive MMS, so a manual send and receive check on
  a real device is required before shipping.
- **Emulator and release smoke** of the final merged build is a separate QA step; this README does not cover it.
- The old instrumented tests (`androidTest`) are not run by the commands above.
- **Shortcuts:** dynamic and pinned shortcuts to conversations must still open the thread; this is not yet checked on a device.
- **Share targets:** legacy direct-share targets (Android 10 and earlier) open the normal share sheet instead of the
  conversation.
- **No in-place upgrade from QUIK:** ComfySMS has a different application ID, so it installs beside QUIK rather than
  replacing it.
- **Chat background picker on API 23–32:** where the system has no photo picker, the document picker is used instead.
  Both were tested only on the API 36 emulator; behaviour on older devices is a known gap.
- **Chat backgrounds are not backed up.** They must be set again after a restore or on a new phone.
- **Animations switch:** a few layout animations are set in XML or at runtime and ignore the switch: the main toolbar,
  the contacts screen, the HSV colour picker, and the message-utilities screen. They still run when Animations is off.
- **Bubble preview in the per-conversation colour picker** is not built (ADR-030). The Chat style screen is the only
  bubble preview.
- **LED colour** on Android 8 and later applies only to newly created channels.
- **Dynamic colour** is global only; a single conversation cannot follow it.
- **Exact alarms:** with exact alarms denied, scheduled messages can be late by a few minutes, and no undo bar is
  offered (see Features).
- **New strings are English only;** there are no translations yet.
- **Not included:** custom notification sounds and vibration patterns (QUIK's per-conversation sound and vibration
  toggles remain).
- **Conversation info** and some secondary screens inherit the Material 3 theme but have no full restyle.
- **No encryption at rest:** the Realm database and the JSON backup are not encrypted; the app relies on sandboxing.
- **Dependencies:** Realm Java 10.19.0, Conductor 2.1.5, ExoPlayer r2.9.0 and RxJava 2 are end-of-life or deprecated.
  JitPack (`com.github.*`) artifacts are not covered by the OSV scan. Accepted risks are in
  [security/ACCEPTED_RISKS.md](security/ACCEPTED_RISKS.md).

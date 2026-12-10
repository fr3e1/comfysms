![ComfySMS](.github/comfysms_banner.png)

# ComfySMS

[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-0097A7)](LICENSE)
![Android 6.0+](https://img.shields.io/badge/Android-6.0%2B%20(minSdk%2023)-4A6367)
![targetSdk 36](https://img.shields.io/badge/targetSdk-36-525E7D)
![No INTERNET permission](https://img.shields.io/badge/INTERNET%20permission-none-0097A7)

A private Android SMS and MMS app with a Material 3 redesign, per-chat customization, gentle motion and security
hardening. A fork of [QUIK](https://github.com/octoshrimpy/quik), itself a continuation of
[QKSMS](https://github.com/moezbhatti/qksms).

## Features

- **Theme:** custom accent (QUIK palette or HSV picker) or **Dynamic** colour (Android 12+), plus pure black
  (AMOLED) night mode.
- **Per-conversation colours** and **notification LED colour**, globally or per chat.
- **Bubble styles:** Rounded, Modern, Square or Pill, with custom or automatic incoming and outgoing colours.
- **Chat backgrounds:** none, solid colour, gradient or image, globally or per chat. The editor offers drag, zoom, dim
  and blur, optional auto-dim and bubble colours matched to the image. Images come from the system photo picker.
- **Fonts and text size:** Lato, system sans, serif, monospace or condensed, with a live sample.
- **Chat options:** grouped, always-on or tap-to-show timestamps; avatar visibility and shape; Enter sends or adds a
  newline.
- **Animations switch** that also respects the system animator scale, and a Material 3 conversation list with swipe
  actions.
- **Inherited from QUIK and QKSMS:** SMS and MMS, scheduled messages, blocking and archiving, backup and restore, quick
  reply from notifications, attachments and text-to-speech.

<table>
  <tr>
    <td><img src=".github/screenshots/conversation_list.png" width="200" alt="Conversation list"></td>
    <td><img src=".github/screenshots/chat_background.png" width="200" alt="Chat with a per-chat background"></td>
    <td><img src=".github/screenshots/background_editor.png" width="200" alt="Chat background editor"></td>
    <td><img src=".github/screenshots/chat_style.png" width="200" alt="Chat style settings"></td>
  </tr>
  <tr>
    <td align="center">Conversations</td>
    <td align="center">Per-chat background</td>
    <td align="center">Background editor</td>
    <td align="center">Chat style</td>
  </tr>
</table>

## Reactions

- **React:** long-press a message and tap an emoji. Tap the same emoji again to remove it, or another emoji to change it.
  Sends wait 3, 5 or 10 seconds, and **Undo** cancels them until then.
- **Format:** a reaction is sent as an SMS text in Google Messages' own format (`👍 to “hello”`), 1–2 SMS per reaction.
  Google Messages shows these as reactions. Other apps and iPhones see the text.
- **Groups:** a reaction to a group message needs **Send as group message** turned on, or it is refused.
- **Setting:** **Message reactions** (on by default) turns reactions off. **Sync messages** re-parses all reactions, which
  also fixes older reactions you sent that show under a contact's name.
- **Google Messages:** shows SMS reactions for the USA, France, Canada and Australia, for text messages only.

## Build

Needs JDK 17 and the Android SDK (platform `android-36.1`, build-tools `36.1.0`). The Gradle wrapper is included.

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk
export ANDROID_HOME=$HOME/Android/Sdk
./gradlew --offline assembleDebug                        # presentation/build/outputs/apk/debug/
./gradlew --offline testDebugUnitTest                    # unit tests
python3 -I tools/security/run_checks.py --skip S-DEPS    # static security checks
```

Release builds are unsigned unless you supply your own key in a gitignored `keystore.properties` or `COMFYSMS_*` env
vars; release builds produce one APK per ABI. ComfySMS ships no signing key. See [RELEASING.md](RELEASING.md).

## Privacy and security

- **No `INTERNET` permission**, cleartext traffic disabled, and no network library, analytics or crash reporting.
- **No cloud backup:** `allowBackup="false"`. The in-app JSON backup is **not encrypted**, and the app warns about it.
- **Hardened entry points:** `ComposeActivity` and the speak-threads receiver are not exported, shared URIs are checked,
  `MmsPartProvider` is read-only, and PendingIntents are immutable except two allowlisted ones.
- **Static checks:** `tools/security/` verifies these properties against the source and the merged manifest; accepted
  risks are in [security/ACCEPTED_RISKS.md](security/ACCEPTED_RISKS.md).

## Credits and licence

- Forked from QUIK 4.3.7 by Marcos Jones ([@octoshrimpy](https://github.com/octoshrimpy)). QKSMS was created by Moez
  Bhatti ([@moezbhatti](https://github.com/moezbhatti)); QUIK would not exist without it.
- The `android-smsmms` module is based on [android-smsmms](https://github.com/klinker41/android-smsmms) by Jake and
  Luke Klinker.
- Licensed under GPL-3.0 (see [LICENSE](LICENSE)). Existing copyright headers are kept, and the About screen credits
  QUIK and QKSMS. The application ID is `app.comfysms`, so it installs next to QUIK.

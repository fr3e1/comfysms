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

- **React:** hold a message to select it. The first message you hold opens the reaction bar. Tap an emoji to react,
  the same emoji to remove it, or another emoji to change it. Sends wait 3, 5 or 10 seconds, and **Undo** cancels them
  until then. If exact alarms are not allowed for the app, reactions send at once and there is no Undo.
- **Holding:** a hold selects the whole message, not part of its text. On a photo, video, audio or file in a message that is already
  selected, a second hold opens the attachment menu.
- **Not offered:** messages with no text (photo or video only), reaction messages, failed or still-sending messages, MMS that
  is not yet downloaded, and your own messages set for a future time.
- **Format:** a reaction is sent as an SMS text in Google Messages' own format (`👍 to “hello”`), 1–2 SMS per reaction.
  The quoted text is cut to 100 characters. Google Messages shows these as reactions. Other apps and iPhones see the text.
- **Other person's app:** it must support SMS reactions. Google lists them for the USA, France, Canada and Australia,
  for text only. ComfySMS was checked in Google Messages on an Android emulator only, not on a real phone or carrier.
- **Groups:** a reaction to a group message needs **Send as group message** turned on, or it is refused.
- **Setting:** **Message reactions** (on by default) turns reactions off. **Sync messages** re-parses all reactions, which
  also fixes older reactions you sent that show under a contact's name.

## Media

- **Size limit:** **Settings > General > Auto-compress MMS image attachments**. **Automatic** (the default) uses the SIM's
  carrier limit, or 300 KB when the carrier reports none. The other choices are 100, 200, 300, 600, 1000 and 2000 KB.
  **No compression** allows up to 5 MB. About 5% of the limit is kept back, plus about 2 KB, 40 bytes per recipient, 256 bytes per part and the text.
- **Photos:** always sent as JPEG, longest side at most 2048 px, quality 90. If still too big, they are shrunk step by
  step, down to a 320 px side and JPEG quality 40.
- **GIFs and animated WebP:** sent as they are if they fit. Otherwise a GIF is scaled to 480, 320, 240 or 160 px. If none
  fits, the first frame is sent as a JPEG, and the app says so.
- **Videos:** sent as H.264/AAC MP4, HDR converted to SDR. A video that is already compatible and fits is sent unchanged,
  unless it has a location. Otherwise it is re-encoded: short side at most 720 px, at most 30 frames per second, with
  lower quality as needed. Up to three tries.
- **When it can't fit:** a single video that can't fit even at the lowest quality shows **Video too long**, with the
  longest length the limit allows (about 20 seconds with sound at the 300 KB default). Other attachments that don't fit
  show **Too much to send**. A video that fails to re-encode shows **Can't compress video**. In all three cases your text
  and attachments stay in the composer, so you can trim or remove them and send again.
- **Metadata:** photos are re-encoded without EXIF (including GPS), XMP or comments. GIFs lose their comments and app
  data, and keep their loop count. WebP loses EXIF and XMP. Videos lose their location whenever they are re-encoded or
  repackaged. A video sent unchanged keeps its other tags. The location check reads the location tag that Android reports.
- **Failed sends:** a message that can't start (no connection, mobile data off, MMS not set up for the SIM, carrier
  refused, too large) is marked failed at once, with the reason. A message still sending after 15 minutes with no answer
  is marked failed too. To retry, tap the resend icon on the message, or **Resend** in its notification. The app never
  resends by itself. If the first copy did get through, a resend after a timeout sends it to the recipient twice.
- **Failed downloads:** a received MMS that fails shows **Couldn't download. Tap to retry.** It retries by itself after
  1, 5, 15, 60 and 180 minutes, up to 30 tries or until it expires. Tap the bubble to retry now.
  **This media is no longer available** means the server has dropped it. An MMS whose content can't be read is retried
  at most twice, then shown as failed.
- **Scheduled media:** attachments are copied into the app's own storage when you schedule, so the originals can be
  deleted. They are fitted when the message is sent. If some recipients fail, the notification **Scheduled message
  not sent** appears, the message keeps only those recipients, and it is not sent again by itself. Open **Scheduled**,
  select the message and tap **Send now**. The same applies if the app stopped during a scheduled send.
- **Testing:** media and reactions have not been tested on a real phone or carrier. The tests ran on an emulator
  against a fake MMS server. HDR video was not tested, because the emulator cannot decode it.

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

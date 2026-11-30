# Releasing ComfySMS

## 1. Create the release key (once)

Run this yourself; keytool asks for the passwords, so they never land in a file or in shell history:

```bash
mkdir -p ~/keys && chmod 700 ~/keys
/usr/lib/jvm/java-17-openjdk/bin/keytool -genkeypair -v -keystore ~/keys/comfysms-release.jks \
  -alias comfysms -keyalg RSA -keysize 4096 -validity 10000
```

Then point the build at it, either with a gitignored `keystore.properties` in the repo root (`chmod 600`):

```properties
storeFile=/home/<you>/keys/comfysms-release.jks
storePassword=...
keyAlias=comfysms
keyPassword=...
```

or with env vars (for example filled from a password manager): `COMFYSMS_KEYSTORE_FILE`, `COMFYSMS_KEYSTORE_PASSWORD`,
`COMFYSMS_KEY_ALIAS`, `COMFYSMS_KEY_PASSWORD`. Without either, release APKs are built unsigned with a warning.

## 2. Back the key up offline

Losing the key means users can never update; leaking it lets others ship "updates". Copy the `.jks` and its
passwords to at least two offline places (an encrypted USB stick plus a password manager entry). Never commit it.

## 3. Cut a release

```bash
scripts/release.sh 4.3.7-comfy.2 [notes.txt]
```

It checks the tree is clean and on `comfy-dev`, bumps `versionCode`/`versionName`, writes
`fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (ASCII, max 500 bytes), runs the unit tests, the OSV
scan and `tools/security/run_checks.py`, builds the signed per-ABI APKs, checks them with `apksigner verify` and the
30 MB limit, then commits and tags `v<versionName>`. It never pushes; it prints the commands, for example:

```bash
git push origin comfy-dev
git push origin v4.3.7-comfy.2
gh release create v4.3.7-comfy.2 presentation/build/outputs/apk/release/*.apk --title "ComfySMS 4.3.7-comfy.2" \
  --notes-file fastlane/metadata/android/en-US/changelogs/<versionCode>.txt
```

## 4. Request inclusion in IzzyOnDroid

Read the [App Inclusion Policy](https://izzyondroid.org/docs/general/AppInclusionPolicy/) first, including its
**AI policy**: apps "fully or in part created by generative AI tools" are likely to be rejected, and the request form
asks how much AI was used. Answer it truthfully.

Open an "App Inclusion Request" at <https://codeberg.org/IzzyOnDroid/repodata/issues> titled "ComfySMS" once a signed
GitHub release exists. Fields:

- **Source code:** https://github.com/fr3e1/comfysms
- **License:** GPL-3.0-or-later
- **Categories:** Phone & SMS, Messaging
- **Summary:** Private SMS and MMS app with a Material 3 redesign and per-chat customization.
- **Description:** ComfySMS is a fork of QUIK (itself a continuation of QKSMS) with a Material 3 redesign, custom or
  dynamic themes, per-chat colours, bubble styles and chat backgrounds, font choices and an animations switch. It has
  no INTERNET permission and no analytics, ads, crash reporting or proprietary libraries. Package `app.comfysms`, so
  it installs next to QUIK. Fastlane metadata is in `fastlane/metadata/android/en-US/`.
- **Build instructions:** JDK 17 and Android SDK 36.1; `./gradlew :presentation:assembleRelease`. Release assets are
  per-ABI APKs; please use `ComfySMS-v*-arm64-v8a-release.apk` (also armeabi-v7a, x86, x86_64 available).
- **Anti-features:** none known (no network access, no trackers, no non-free dependencies).
- **AI tools usage:** fill in honestly (tools, extent, what they were used for).
- **Further notices:** I am the developer. It is a maintained fork; credits to QUIK and QKSMS are in the About screen.

## 5. Self-hosted F-Droid repo

The repo lives in `~/github/fr3e1/comfysms-fdroid` (public output only; its `config.yml` and the repo signing key
`~/.local/share/comfysms-fdroid/keystore.p12` are gitignored and must be backed up offline like the app key).
It is served by GitHub Pages from `main` at <https://fr3e1.github.io/comfysms-fdroid/repo>.

```bash
scripts/release.sh 4.3.7-comfy.2                  # signed per-ABI APKs, commit + tag (no push)
~/github/fr3e1/comfysms-fdroid/publish.sh         # copy APKs, sync fastlane metadata, fdroid update, QR (no push)
cd ~/github/fr3e1/comfysms-fdroid && git add -A && git commit -m "Publish ComfySMS 4.3.7-comfy.2"
git push origin main                              # Pages (Settings > Pages: deploy from branch main, / root)
```

`publish.sh` takes an APK directory or files as an argument, needs `fdroidserver` (`pipx install fdroidserver`) and
prints the repo fingerprint. Users add the repo with the link or QR code in that repo's README.

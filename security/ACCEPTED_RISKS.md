# Accepted risks

Part of the AC28 / S-DEPS ship gate (CONTRACT section 8, ADR-021). Scan input: the `releaseRuntimeClasspath` entries of
`presentation/gradle.lockfile`; result: `security/osv-release.json` (host step `tools/security/osv_scan.py`, sends package
names and versions only). `python3 -I tools/security/run_checks.py --only S-DEPS` fails on a stale scan or a critical/high
advisory without a Gate row.

## Gate

A row exists only when no fixed version or replacement works. `user-approved` is `pending` until the user approves it at
ship (G6 needs every row `yes`).

| osv id | package@version | severity | fix tried (upgrade/replacement) | why no fix | user-approved |
|---|---|---|---|---|---|

No rows: the first scan (2026-11-29, 154 release runtime packages) reported no advisory of any severity.

## Advisory

Listed, not gating.

- **Scan coverage.** OSV matches Maven Central coordinates. Packages resolved through jitpack (`com.github.*`: ExoPlayer
  r2.9.0, photoview, flexbox-layout, vinnie, realm-android-adapters, jdk9-deps) have no OSV Maven entry, so "no advisory"
  does not mean "audited" for them. The red-team audit env (AC39) is the second look.
- **End-of-life dependencies** (ADR-005, ADR-007, ADR-009): Realm Java 10.19.0 (blocks AGP 10), ExoPlayer r2.9.0, Conductor
  2.1.5, RxJava 2, okhttp 2.5.0 (inside android-smsmms; the app has no INTERNET permission and no cleartext traffic).
- **`messages_text` FileProvider** (`domain/src/main/res/xml/messages_text_file_provider_paths.xml`) maps the whole cache
  directory (`<cache-path path=".">`). The provider is not exported and only hands out per-URI grants for files the app
  writes there (share-as-text). Narrowing it to a sub-folder needs a change in `FileUtils` (not owned by `security`).
- **QUIK backup files are unencrypted** and written where the user chooses (SAF); the backup screen warns about it
  (`comfy_backup_unencrypted_warning`, task `settings`).
- **`android:requestLegacyExternalStorage="true"`** is still set (upstream); it has no effect at targetSdk 36 and
  `WRITE_EXTERNAL_STORAGE` is capped at `maxSdkVersion="28"`.

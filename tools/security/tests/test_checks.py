# Copyright (C) 2026 ComfySMS contributors.
#
# This file is part of ComfySMS, based on QUIK and QKSMS.
#
# ComfySMS is free software: you can redistribute it and/or modify
# it under the terms of the GNU General Public License as published by
# the Free Software Foundation, either version 3 of the License, or
# (at your option) any later version.
#
# ComfySMS is distributed in the hope that it will be useful,
# but WITHOUT ANY WARRANTY; without even the implied warranty of
# MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
# GNU General Public License for more details.
#
# You should have received a copy of the GNU General Public License
# along with ComfySMS.  If not, see <http://www.gnu.org/licenses/>.
"""Every S-* check: one passing and one failing fixture (CONTRACT sections 8 and 10)."""
import hashlib
import json
import shutil
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import checks  # noqa: E402
import run_checks  # noqa: E402

FIX = Path(__file__).resolve().parent / "fixtures"
GOOD = FIX / "root_good"
BAD = FIX / "root_bad"


def joined(failures):
    return "\n".join(failures)


class HelperTests(unittest.TestCase):
    def test_app_id_override_and_gradle(self):
        self.assertEqual("x.y", checks.app_id(GOOD, "x.y"))
        self.assertEqual("app.fixture", checks.app_id(GOOD))

    def test_load_allowlist_skips_comments_and_blanks(self):
        rows = checks.load_allowlist(FIX / "mutable-pendingintent-allowlist.txt")
        self.assertEqual([["presentation/src/main/java/app/fixture/PiGood.kt", "1", "direct reply"]], rows)

    def test_find_merged_manifest_exact_and_fallback_and_missing(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            self.assertIsNone(checks.find_merged_manifest(root))
            stale = root / "presentation/build/intermediates/merged_manifest_other/release/x/AndroidManifest.xml"
            stale.parent.mkdir(parents=True)
            stale.write_text("<manifest/>")
            self.assertEqual(stale, checks.find_merged_manifest(root))
            exact = root / "presentation/build/intermediates/merged_manifest/release/processReleaseMainManifest/AndroidManifest.xml"
            exact.parent.mkdir(parents=True)
            exact.write_text("<manifest/>")
            self.assertEqual(exact, checks.find_merged_manifest(root))

    def test_strip_comments_keeps_strings(self):
        text = 'val u = "http://x" // tail\n/* a\nb */ val v = 1\n'
        out = checks.strip_comments(text)
        self.assertIn('"http://x"', out)
        self.assertNotIn("tail", out)
        self.assertEqual(text.count("\n"), out.count("\n"))


class PermissionTests(unittest.TestCase):
    allow = FIX / "permissions-allowlist.txt"

    def test_pass(self):
        self.assertEqual([], checks.check_permissions(FIX / "manifest_good.xml", self.allow, "app.fixture"))

    def test_fail(self):
        text = joined(checks.check_permissions(FIX / "manifest_bad.xml", self.allow, "app.fixture"))
        self.assertIn("INTERNET", text)
        self.assertIn("CAMERA", text)
        self.assertIn("maxSdkVersion", text)

    def test_app_id_substitution_matters(self):
        text = joined(checks.check_permissions(FIX / "manifest_good.xml", self.allow, "other.id"))
        self.assertIn("DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION", text)


class ExportedTests(unittest.TestCase):
    allow = FIX / "exported-allowlist.txt"

    def test_pass(self):
        self.assertEqual([], checks.check_exported(FIX / "manifest_good.xml", self.allow))

    def test_fail(self):
        text = joined(checks.check_exported(FIX / "manifest_bad.xml", self.allow))
        self.assertIn("ComposeActivity is exported", text)
        self.assertIn("ImplicitActivity is exported", text)  # intent-filter without attribute
        self.assertIn("SpeakThreadsReceiver", text)
        self.assertIn("ACTION_NOTIFY_DATASET_CHANGED", text)
        self.assertNotIn("SmsReceiver", text)  # protected by BROADCAST_SMS


class PendingIntentTests(unittest.TestCase):
    allow = FIX / "mutable-pendingintent-allowlist.txt"

    def test_pass(self):
        self.assertEqual([], checks.check_pending_intents(GOOD, self.allow))

    def test_fail_missing_flag_and_unlisted_mutable(self):
        text = joined(checks.check_pending_intents(BAD, self.allow))
        self.assertIn("without FLAG_IMMUTABLE or FLAG_MUTABLE", text)
        self.assertIn("PiBad.kt: 1 FLAG_MUTABLE", text)

    def test_over_limit(self):
        with tempfile.TemporaryDirectory() as tmp:
            allow = Path(tmp) / "a.txt"
            allow.write_text("presentation/src/main/java/app/fixture/PiGood.kt | 0 | none\n")
            text = joined(checks.check_pending_intents(GOOD, allow))
            self.assertIn("allowlist permits 0", text)

    def test_exclude_path(self):
        self.assertEqual([], checks.check_pending_intents(BAD, self.allow, ["presentation/*"]))


class LogTests(unittest.TestCase):
    def test_pass(self):
        self.assertEqual([], checks.check_logs(GOOD))

    def test_fail(self):
        text = joined(checks.check_logs(BAD))
        self.assertIn("Timber.plant( outside QKApplication.kt", text)
        self.assertIn("does not call LoggingSetup.trees(", text)
        self.assertIn("interpolates $body", text)
        self.assertIn("interpolates ${address}", text)
        self.assertIn("Downloads", text)
        self.assertIn("assumenosideeffects class android.util.Log", text)
        self.assertIn("timber.log.Timber", text)

    def test_log_ok_marker_and_comments_are_ignored(self):
        text = joined(checks.check_logs(GOOD))
        self.assertNotIn("fileName", text)
        self.assertNotIn("commented", text)

    def test_exclude_path(self):
        text = joined(checks.check_logs(BAD, ["presentation/src/main/java/app/fixture/Logs.kt"]))
        self.assertNotIn("interpolates", text)


class BackupNetworkTests(unittest.TestCase):
    def test_backup_pass(self):
        self.assertEqual([], checks.check_backup(FIX / "manifest_good.xml", FIX / "data_extraction_rules_good.xml"))

    def test_backup_fail(self):
        text = joined(checks.check_backup(FIX / "manifest_bad.xml", FIX / "data_extraction_rules_bad.xml"))
        self.assertIn("allowBackup", text)
        self.assertIn("does not exclude domain database", text)
        self.assertIn("lack <device-transfer>", text)
        self.assertIn("must not contain <include>", text)

    def test_network_pass(self):
        self.assertEqual([], checks.check_network(FIX / "manifest_good.xml", FIX / "nsc_good.xml", GOOD))

    def test_network_fail(self):
        text = joined(checks.check_network(FIX / "manifest_bad.xml", FIX / "nsc_bad.xml", BAD))
        self.assertIn("networkSecurityConfig", text)
        self.assertIn("INTERNET", text)
        self.assertIn("cleartextTrafficPermitted", text)
        self.assertIn("crashlytics", text)


class MotionThemeTests(unittest.TestCase):
    def test_motion_pass(self):
        self.assertEqual([], checks.check_motion(GOOD))

    def test_motion_fail(self):
        text = joined(checks.check_motion(BAD))
        self.assertIn("literal duration 500", text)
        self.assertIn("literal duration 1_000", text)
        self.assertIn("literal duration 450", text)
        self.assertIn("android:duration=600", text)

    def test_motion_exclude(self):
        text = joined(checks.check_motion(BAD, ["presentation/src/main/java/*"]))
        self.assertNotIn("literal duration", text)
        self.assertIn("android:duration=600", text)

    def test_theme_pass(self):
        self.assertEqual([], checks.check_theme(GOOD))

    def test_theme_fail(self):
        text = joined(checks.check_theme(BAD))
        self.assertIn("AppBaseTheme parent is 'Theme.AppCompat.NoActionBar'", text)
        self.assertIn("older than 1.12.0", text)


class FgsBackReceiverToolTests(unittest.TestCase):
    def test_fgs_pass(self):
        self.assertEqual([], checks.check_fgs(FIX / "manifest_good.xml", GOOD))

    def test_fgs_fail_missing_type(self):
        text = joined(checks.check_fgs(FIX / "manifest_bad.xml", BAD))
        self.assertIn("BackupService calls startForeground( but has no android:foregroundServiceType", text)

    def test_fgs_fail_missing_permission(self):
        text = joined(checks.check_fgs(FIX / "manifest_bad_fgs_permission.xml", GOOD))
        self.assertIn("FOREGROUND_SERVICE_DATA_SYNC", text)

    def test_back_pass(self):
        self.assertEqual([], checks.check_back(GOOD))

    def test_back_fail(self):
        text = joined(checks.check_back(BAD))
        self.assertIn("onBackPressed override", text)
        self.assertIn("KEYCODE_BACK", text)
        self.assertIn("enableOnBackInvokedCallback", text)

    def test_receivers_pass(self):
        self.assertEqual([], checks.check_receivers(GOOD))

    def test_receivers_fail(self):
        self.assertIn("registerReceiver without", joined(checks.check_receivers(BAD)))

    def test_toolchain_pass(self):
        self.assertEqual([], checks.check_toolchain(GOOD))

    def test_toolchain_fail(self):
        text = joined(checks.check_toolchain(BAD))
        for needle in ("gradle-9.6.1", "9.5.3", "Kotlin", "targetSdk", "release(36)"):
            self.assertIn(needle, text)


def git(root, *args):
    subprocess.run(["git", "-C", str(root), "-c", "user.name=t", "-c", "user.email=t@example.invalid", *args],
                   check=True, capture_output=True)


class AttributionTests(unittest.TestCase):
    def make_repo(self, tmp, license_ok=True):
        root = Path(tmp)
        git(root, "init", "-q")
        license_bytes = b"license text\n"
        (root / "LICENSE").write_bytes(license_bytes)
        (root / "presentation/src/main/res/values").mkdir(parents=True)
        (root / "presentation/src/main/res/values/strings_comfy_x.xml").write_text(
            '<resources><string name="comfy_about_credits">Based on QUIK and QKSMS</string></resources>')
        (root / "Old.kt").write_text("// Copyright (C) 2017 Moez\nfun x() {}\n")
        git(root, "add", "-A")
        git(root, "commit", "-q", "-m", "base")
        base = subprocess.run(["git", "-C", str(root), "rev-parse", "HEAD"], capture_output=True, text=True).stdout.strip()
        return root, base, hashlib.sha256(license_bytes).hexdigest()

    def run_check(self, root, base, digest):
        original = checks.LICENSE_SHA256
        checks.LICENSE_SHA256 = digest
        try:
            return checks.check_attribution(root, base)
        finally:
            checks.LICENSE_SHA256 = original

    def test_pass(self):
        with tempfile.TemporaryDirectory() as tmp:
            root, base, digest = self.make_repo(tmp)
            (root / "New.kt").write_text("// ComfySMS\n// GNU General Public License\n")
            self.assertEqual([], self.run_check(root, base, digest))

    def test_fail_license_header_copyright_and_strings(self):
        with tempfile.TemporaryDirectory() as tmp:
            root, base, digest = self.make_repo(tmp)
            (root / "LICENSE").write_text("changed\n")
            (root / "Old.kt").write_text("fun x() {}\n")
            (root / "New.kt").write_text("fun y() {}\n")
            (root / "presentation/src/main/res/values/strings_comfy_x.xml").write_text("<resources/>")
            text = joined(self.run_check(root, base, digest))
            self.assertIn("LICENSE differs", text)
            self.assertIn("no comfy_about_* string mentions QUIK", text)
            self.assertIn("Old.kt: copyright line removed", text)
            self.assertIn("New.kt: new file lacks", text)

    def test_deleted_file_is_not_a_removed_header(self):
        with tempfile.TemporaryDirectory() as tmp:
            root, base, digest = self.make_repo(tmp)
            (root / "Old.kt").unlink()
            self.assertEqual([], self.run_check(root, base, digest))

    def test_unknown_base_commit(self):
        with tempfile.TemporaryDirectory() as tmp:
            root, _, digest = self.make_repo(tmp)
            self.assertIn("cannot read base commit", joined(self.run_check(root, "deadbeef", digest)))

    def test_fixtures_are_exempt(self):
        with tempfile.TemporaryDirectory() as tmp:
            root, base, digest = self.make_repo(tmp)
            fx = root / "tools/security/tests/fixtures"
            fx.mkdir(parents=True)
            (fx / "Fixture.kt").write_text("fun z() {}\n")
            self.assertEqual([], self.run_check(root, base, digest))


class DepsTests(unittest.TestCase):
    LOCK = (
        "# comment\n"
        "b.group:bravo:2.0=releaseRuntimeClasspath,debugRuntimeClasspath\n"
        "a.group:alpha:1.0=debugRuntimeClasspath,releaseRuntimeClasspath\n"
        "c.group:charlie:3.0=debugRuntimeClasspath\n"
        "empty=\n"
    )

    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.dir = Path(self.tmp.name)
        self.lock = self.dir / "gradle.lockfile"
        self.lock.write_text(self.LOCK)
        self.risks = self.dir / "ACCEPTED_RISKS.md"
        self.risks.write_text("## Gate\n\n| osv id | package | sev | fix | why | ok |\n|---|---|---|---|---|---|\n"
                              "| GHSA-aaaa | a@1 | HIGH | none | none | pending |\n\n## Advisory\n| GHSA-bbbb | x |\n")
        self.osv = self.dir / "osv.json"

    def tearDown(self):
        self.tmp.cleanup()

    def write_osv(self, vulns, digest=None, groups=None):
        digest = digest or hashlib.sha256(checks.release_runtime_input(self.lock).encode()).hexdigest()
        results = {"results": [{"packages": [{"package": {"name": "a", "version": "1"}, "vulnerabilities": vulns,
                                              "groups": groups or []}]}]}
        self.osv.write_text(json.dumps({"lockfile_sha256": digest, "results": results}))

    def check(self):
        return checks.check_deps(self.osv, self.risks, self.lock)

    def test_release_runtime_input(self):
        self.assertEqual("a.group:alpha:1.0=releaseRuntimeClasspath\nb.group:bravo:2.0=releaseRuntimeClasspath\n",
                         checks.release_runtime_input(self.lock))

    def test_missing_file_fails(self):
        self.assertIn("missing", joined(self.check()))

    def test_stale_scan_fails(self):
        self.write_osv([], digest="0" * 64)
        self.assertIn("stale", joined(self.check()))

    def test_clean_scan_passes(self):
        self.write_osv([])
        self.assertEqual([], self.check())

    def test_high_without_row_fails(self):
        self.write_osv([{"id": "GHSA-zzzz", "database_specific": {"severity": "CRITICAL"}}])
        self.assertIn("GHSA-zzzz", joined(self.check()))

    def test_high_with_gate_row_passes(self):
        self.write_osv([{"id": "GHSA-aaaa", "database_specific": {"severity": "HIGH"}}])
        self.assertEqual([], self.check())

    def test_alias_matches_gate_row(self):
        self.write_osv([{"id": "OSV-1", "aliases": ["GHSA-aaaa"], "database_specific": {"severity": "HIGH"}}])
        self.assertEqual([], self.check())

    def test_medium_and_advisory_row_do_not_gate(self):
        self.write_osv([{"id": "GHSA-bbbb", "database_specific": {"severity": "MODERATE"}},
                        {"id": "GHSA-cccc", "database_specific": {"severity": "LOW"}}])
        self.assertEqual([], self.check())

    def test_cvss_vector_fallback(self):
        vector = "CVSS:3.1/AV:N/AC:L/PR:N/UI:N/S:U/C:H/I:H/A:H"  # 9.8
        self.assertEqual(9.8, checks.cvss3_base_score(vector))
        self.write_osv([{"id": "CVE-9", "severity": [{"type": "CVSS_V3", "score": vector}]}])
        self.assertIn("CVE-9", joined(self.check()))
        low = "CVSS:3.1/AV:L/AC:H/PR:H/UI:R/S:U/C:L/I:N/A:N"
        self.write_osv([{"id": "CVE-10", "severity": [{"type": "CVSS_V3", "score": low}]}])
        self.assertEqual([], self.check())

    def test_group_max_severity_fallback(self):
        self.write_osv([{"id": "CVE-11", "severity": [{"type": "CVSS_V4", "score": "CVSS:4.0/AV:N"}]}],
                       groups=[{"ids": ["CVE-11"], "max_severity": "8.1"}])
        self.assertIn("CVE-11", joined(self.check()))

    def test_cvss_scope_changed(self):
        self.assertEqual(10.0, checks.cvss3_base_score("CVSS:3.1/AV:N/AC:L/PR:N/UI:N/S:C/C:H/I:H/A:H"))
        self.assertIsNone(checks.cvss3_base_score("CVSS:4.0/AV:N"))


class RunChecksCliTests(unittest.TestCase):
    def test_missing_manifest_exits_2(self):
        with tempfile.TemporaryDirectory() as tmp:
            self.assertEqual(2, run_checks.main(["--root", tmp, "--only", "S-PERM"]))

    def test_unknown_check_exits_2(self):
        self.assertEqual(2, run_checks.main(["--root", str(GOOD), "--only", "S-NOPE"]))

    def test_good_tree_passes_and_bad_tree_fails(self):
        self.assertEqual(0, run_checks.main(["--root", str(GOOD), "--only", "S-LOG,S-RECV,S-BACK,S-MOTION,S-THEME,S-TOOL"]))
        self.assertEqual(1, run_checks.main(["--root", str(BAD), "--only", "S-LOG"]))

    def test_skip_removes_a_failing_check(self):
        self.assertEqual(1, run_checks.main(["--root", str(BAD), "--only", "S-LOG,S-RECV", "--skip", "S-RECV"]))
        self.assertEqual(0, run_checks.main(["--root", str(GOOD), "--only", "S-LOG,S-DEPS", "--skip", "S-DEPS"]))


if __name__ == "__main__":
    unittest.main()

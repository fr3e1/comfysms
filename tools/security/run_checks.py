#!/usr/bin/env python3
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
"""CLI for the static checks (CONTRACT section 8).

Exit 0 = all selected checks pass, 1 = at least one failure, 2 = missing input (for example the merged manifest).
"""
import sys; from pathlib import Path; sys.path.insert(0, str(Path(__file__).resolve().parent))  # noqa: E702 (python3 -I drops the script dir)
import checks
import argparse

MANIFEST_CHECKS = {"S-PERM", "S-EXPORT", "S-BACKUP", "S-NET", "S-FGS"}
ALL_CHECKS = ["S-PERM", "S-EXPORT", "S-PI", "S-LOG", "S-BACKUP", "S-NET", "S-MOTION", "S-THEME", "S-FGS", "S-BACK",
              "S-RECV", "S-TOOL", "S-ATTRIB", "S-DEPS"]


class MissingInput(Exception):
    pass


def _need(path: Path, hint: str = "") -> Path:
    if not path.is_file():
        raise MissingInput(f"missing input {path}. {hint}".strip())
    return path


def run_check(check_id: str, root: Path, manifest: Path | None, app: str | None, exclude: list[str]) -> list[str]:
    sec = root / "security"
    res = root / "presentation" / "src" / "main" / "res" / "xml"
    if check_id in MANIFEST_CHECKS and manifest is None:
        raise MissingInput("merged release manifest not found. Run: ./gradlew :presentation:processReleaseMainManifest")
    if check_id == "S-PERM":
        return checks.check_permissions(manifest, _need(sec / "permissions-allowlist.txt"), checks.app_id(root, app))
    if check_id == "S-EXPORT":
        return checks.check_exported(manifest, _need(sec / "exported-allowlist.txt"))
    if check_id == "S-PI":
        return checks.check_pending_intents(root, _need(sec / "mutable-pendingintent-allowlist.txt"), exclude)
    if check_id == "S-LOG":
        return checks.check_logs(root, exclude)
    if check_id == "S-BACKUP":
        return checks.check_backup(manifest, res / "data_extraction_rules.xml")
    if check_id == "S-NET":
        return checks.check_network(manifest, res / "network_security_config.xml", root)
    if check_id == "S-MOTION":
        return checks.check_motion(root, exclude)
    if check_id == "S-THEME":
        return checks.check_theme(root)
    if check_id == "S-FGS":
        return checks.check_fgs(manifest, root)
    if check_id == "S-BACK":
        return checks.check_back(root)
    if check_id == "S-RECV":
        return checks.check_receivers(root, exclude)
    if check_id == "S-TOOL":
        return checks.check_toolchain(root)
    if check_id == "S-ATTRIB":
        return checks.check_attribution(root)
    if check_id == "S-DEPS":
        return checks.check_deps(sec / "osv-release.json", sec / "ACCEPTED_RISKS.md",
                                 _need(root / "presentation" / "gradle.lockfile"))
    raise MissingInput(f"unknown check {check_id}")


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="ComfySMS static security checks")
    parser.add_argument("--root", default=str(Path(__file__).resolve().parents[2]), help="repository root")
    parser.add_argument("--only", default="", help="comma separated check ids")
    parser.add_argument("--skip", default="", help="comma separated check ids")
    parser.add_argument("--exclude-path", action="append", default=[], help="repo-relative glob (S-PI, S-LOG, S-MOTION, S-RECV)")
    parser.add_argument("--app-id", default=None, help="applicationId override for {appId}")
    args = parser.parse_args(argv)

    root = Path(args.root).resolve()
    only = [c.strip() for c in args.only.split(",") if c.strip()]
    skip = {c.strip() for c in args.skip.split(",") if c.strip()}
    unknown = [c for c in only + sorted(skip) if c not in ALL_CHECKS]
    if unknown:
        print(f"unknown check id(s): {', '.join(unknown)}", file=sys.stderr)
        return 2
    selected = [c for c in (only or ALL_CHECKS) if c not in skip]

    manifest = checks.find_merged_manifest(root)
    failed = missing = False
    for check_id in selected:
        try:
            failures = run_check(check_id, root, manifest, args.app_id, args.exclude_path)
        except MissingInput as exc:
            print(f"MISSING {check_id}: {exc}")
            missing = True
            continue
        if failures:
            failed = True
            for message in failures:
                print(f"FAIL {check_id}: {message}")
        else:
            print(f"PASS {check_id}")
    if missing:
        return 2
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))

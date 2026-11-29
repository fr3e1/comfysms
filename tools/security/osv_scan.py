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
"""HOST STEP (needs network): OSV query of the release runtime dependencies (CONTRACT section 8, ADR-021).

Only package coordinates (group:name:version) leave the machine; osv-scanner sends nothing else.
Writes {"lockfile_sha256": <sha256 of the scan input>, "results": <osv-scanner JSON>} to --out.
Exit 0 when the scan ran (whatever it found), 2 when osv-scanner is missing or fails.
"""
import sys; from pathlib import Path; sys.path.insert(0, str(Path(__file__).resolve().parent))  # noqa: E702 (python3 -I drops the script dir)
import checks
import argparse
import hashlib
import json
import shutil
import subprocess

SCAN_INPUT = Path("build/osv-input/gradle.lockfile")


def run_scanner(binary: str, scan_input: Path) -> subprocess.CompletedProcess:
    """osv-scanner v2 syntax first, then the v1 fallback. Exit 0 = clean, 1 = vulnerabilities found."""
    v2 = subprocess.run([binary, "scan", "source", "--lockfile", str(scan_input), "--format", "json"],
                        capture_output=True, text=True)
    if v2.returncode in (0, 1) and v2.stdout.strip().startswith("{"):
        return v2
    return subprocess.run([binary, f"--lockfile={scan_input}", "--json"], capture_output=True, text=True)


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="OSV scan of the release runtime classpath")
    parser.add_argument("--lockfile", default="presentation/gradle.lockfile")
    parser.add_argument("--out", default="security/osv-release.json")
    parser.add_argument("--root", default=str(Path(__file__).resolve().parents[2]))
    args = parser.parse_args(argv)

    root = Path(args.root).resolve()
    lockfile = Path(args.lockfile) if Path(args.lockfile).is_absolute() else root / args.lockfile
    out = Path(args.out) if Path(args.out).is_absolute() else root / args.out
    if not lockfile.is_file():
        print(f"lockfile not found: {lockfile}", file=sys.stderr)
        return 2
    binary = shutil.which("osv-scanner")
    if binary is None:
        print("osv-scanner not found on PATH (audit env)", file=sys.stderr)
        return 2

    text = checks.release_runtime_input(lockfile)
    scan_input = root / SCAN_INPUT
    scan_input.parent.mkdir(parents=True, exist_ok=True)
    scan_input.write_text(text, encoding="utf-8")

    proc = run_scanner(binary, scan_input)
    try:
        results = json.loads(proc.stdout)
    except json.JSONDecodeError:
        print(f"osv-scanner failed (exit {proc.returncode}): {proc.stderr.strip()[:500]}", file=sys.stderr)
        return 2
    if proc.returncode not in (0, 1):
        print(f"osv-scanner failed (exit {proc.returncode}): {proc.stderr.strip()[:500]}", file=sys.stderr)
        return 2

    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps({"lockfile_sha256": hashlib.sha256(text.encode("utf-8")).hexdigest(),
                               "results": results}, indent=1, sort_keys=True) + "\n", encoding="utf-8")
    print(f"scanned {len(text.splitlines())} release runtime packages -> {out}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))

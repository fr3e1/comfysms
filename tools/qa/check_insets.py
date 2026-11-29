# Copyright (C) 2026 ComfySMS contributors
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
"""Fails if a clickable or text-bearing node of the foreground app overlaps a system bar or the IME.

Usage: python3 -I tools/qa/check_insets.py --serial emulator-5554 [--package app.comfysms.debug]
Exit codes: 0 = no overlap, 1 = overlap (prints resource-id and bounds), 2 = adb error.
Run it with the screen to check in the foreground.
"""
import argparse
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

RECT = r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]"
SOURCE_RE = re.compile(r"InsetsSource id=\S+ type=(statusBars|navigationBars|ime|displayCutout|captionBar) frame=" + RECT + r" visible=(true|false)")


def adb(serial, *args):
    try:
        out = subprocess.run(["adb", "-s", serial, *args], capture_output=True, text=True, timeout=60)
    except (OSError, subprocess.TimeoutExpired) as e:
        print(f"adb error: {e}", file=sys.stderr)
        sys.exit(2)
    if out.returncode != 0:
        print(f"adb error: {out.stderr.strip() or out.stdout.strip()}", file=sys.stderr)
        sys.exit(2)
    return out.stdout


def system_frames(dumpsys):
    frames = {}
    for kind, l, t, r, b, visible in SOURCE_RE.findall(dumpsys):
        rect = tuple(map(int, (l, t, r, b)))
        if visible == "true" and rect[2] > rect[0] and rect[3] > rect[1]:
            frames[(kind, rect)] = rect
    return [(k[0], rect) for k, rect in frames.items()]


def intersects(a, b):
    return min(a[2], b[2]) > max(a[0], b[0]) and min(a[3], b[3]) > max(a[1], b[1])


def find_overlaps(root, package, bars):
    """Returns a description for every clickable/text node of `package` that overlaps a bar frame.

    A text-less container node that holds text or clickable descendants is skipped: a full-height drawer panel or a side panel only
    overlaps the bars with its non-interactive background, and its children are checked on their own. A leaf that
    is clickable but has no text (an icon button) is still reported.
    """
    failures = []
    for node in root.iter("node"):
        if node.get("package") != package:
            continue
        if not (node.get("clickable") == "true" or node.get("text")):
            continue
        m = re.fullmatch(RECT, node.get("bounds", ""))
        if not m:
            continue
        rect = tuple(map(int, m.groups()))
        # a panel background is skipped only if it holds real content (text or clickable descendants) that is
        # checked on its own; a clickable node whose children are all inert (an icon-only row) is content itself
        is_background_container = not node.get("text") and any(
            d.get("text") or d.get("clickable") == "true" for d in node.iter("node") if d is not node
        )
        for kind, frame in bars:
            if intersects(rect, frame) and not is_background_container:
                failures.append(f"{node.get('resource-id') or node.get('class')} {list(rect)} overlaps {kind} {list(frame)}")
    return failures


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--serial", required=True)
    ap.add_argument("--package", default=None, help="default: package of the focused window")
    args = ap.parse_args()

    window = adb(args.serial, "shell", "dumpsys", "window")
    package = args.package
    if package is None:
        m = re.search(r"mCurrentFocus=Window\{\S+ \S+ ([\w.]+)/", window)
        if not m:
            print("could not determine the focused app package; pass --package", file=sys.stderr)
            return 2
        package = m.group(1)

    adb(args.serial, "shell", "uiautomator", "dump", "/sdcard/comfy_u.xml")
    xml = adb(args.serial, "exec-out", "cat", "/sdcard/comfy_u.xml")
    try:
        root = ET.fromstring(xml[xml.index("<"):])
    except (ValueError, ET.ParseError) as e:
        print(f"could not parse the uiautomator dump: {e}", file=sys.stderr)
        return 2

    bars = system_frames(window)
    if not bars:
        print("no system bar frames found in dumpsys window", file=sys.stderr)
        return 2

    failures = find_overlaps(root, package, bars)
    for line in failures:
        print("OVERLAP", line)
    if failures:
        return 1
    print(f"PASS {package}: no clickable/text node overlaps {', '.join(k for k, _ in bars)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())

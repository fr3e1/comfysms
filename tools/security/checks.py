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
"""Static security and toolchain checks (CONTRACT section 8). Python 3.11+, stdlib only.

Every check_* function returns a list of human-readable failure strings; an empty list means the check passes.
"""
from __future__ import annotations

import fnmatch
import hashlib
import json
import math
import re
import subprocess
import xml.etree.ElementTree as ET
from pathlib import Path

ANDROID_NS = "{http://schemas.android.com/apk/res/android}"
COMPONENT_TAGS = ("activity", "activity-alias", "service", "receiver", "provider")
PROTECTED_PERMISSIONS = {
    "android.permission." + p
    for p in (
        "BROADCAST_SMS", "BROADCAST_WAP_PUSH", "SEND_RESPOND_VIA_MESSAGE", "BIND_JOB_SERVICE",
        "BIND_REMOTEVIEWS", "BIND_CHOOSER_TARGET_SERVICE", "DUMP",
    )
}
BASE_COMMIT = "7f8b3371"
LICENSE_SHA256 = "589ed823e9a84c56feb95ac58e7cf384626b9cbf4fda2a907bc36e103de1bad2"
MERGED_MANIFEST_REL = "presentation/build/intermediates/merged_manifest/{variant}/process{Variant}MainManifest/AndroidManifest.xml"
SOURCE_SUFFIXES = (".kt", ".java")


# ----------------------------------------------------------------------------------------------------------------
# helpers
# ----------------------------------------------------------------------------------------------------------------

def find_merged_manifest(root: Path, variant: str = "release") -> Path | None:
    exact = root / MERGED_MANIFEST_REL.format(variant=variant, Variant=variant.capitalize())
    if exact.is_file():
        return exact
    base = root / "presentation" / "build" / "intermediates"
    if base.is_dir():
        for found in sorted(base.glob(f"merged_manifest*/{variant}/**/AndroidManifest.xml")):
            return found
    return None


def app_id(root: Path, override: str | None = None) -> str:
    if override:
        return override
    gradle = root / "presentation" / "build.gradle"
    match = re.search(r"applicationId ['\"]([^'\"]+)['\"]", gradle.read_text(encoding="utf-8"))
    if not match:
        raise ValueError(f"applicationId not found in {gradle}")
    return match.group(1)


def load_allowlist(path: Path) -> list[list[str]]:
    rows = []
    for line in path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        rows.append([cell.strip() for cell in line.split(" | ")])
    return rows


def _parse(path: Path) -> ET.Element:
    return ET.parse(path).getroot()


def strip_comments(text: str) -> str:
    """Blank out // and /* */ comments (string-aware, Kotlin raw strings included); newlines are kept."""
    out: list[str] = []
    i, n = 0, len(text)
    while i < n:
        c = text[i]
        two = text[i:i + 2]
        if text.startswith('"""', i):
            end = text.find('"""', i + 3)
            end = n if end < 0 else end + 3
            out.append(text[i:end])
            i = end
        elif c in "\"'":
            j = i + 1
            while j < n and text[j] != c and text[j] != "\n":
                j += 2 if text[j] == "\\" else 1
            out.append(text[i:j + 1])
            i = j + 1
        elif two == "//":
            j = text.find("\n", i)
            j = n if j < 0 else j
            out.append(" " * (j - i))
            i = j
        elif two == "/*":
            j = text.find("*/", i + 2)
            j = n if j < 0 else j + 2
            out.append("".join(ch if ch == "\n" else " " for ch in text[i:j]))
            i = j
        else:
            out.append(c)
            i += 1
    return "".join(out)


def call_end(text: str, open_idx: int) -> int:
    """Index just past the ')' matching the '(' at open_idx; string literals are skipped."""
    depth, i, n = 0, open_idx, len(text)
    while i < n:
        c = text[i]
        if text.startswith('"""', i):
            end = text.find('"""', i + 3)
            i = n if end < 0 else end + 3
            continue
        if c in "\"'":
            i += 1
            while i < n and text[i] != c and text[i] != "\n":
                i += 2 if text[i] == "\\" else 1
        elif c == "(":
            depth += 1
        elif c == ")":
            depth -= 1
            if depth == 0:
                return i + 1
        i += 1
    return n


def find_calls(text: str, pattern: str) -> list[tuple[int, str]]:
    """(line number, full call text) for every match of `pattern` (which must end just before '(' + the paren)."""
    calls = []
    for m in re.finditer(pattern + r"\(", text):
        end = call_end(text, m.end() - 1)
        calls.append((text.count("\n", 0, m.start()) + 1, text[m.start():end]))
    return calls


def _excluded(rel: str, exclude: list[str] | None) -> bool:
    return any(fnmatch.fnmatch(rel, pattern) for pattern in exclude or [])


def source_files(root: Path, exclude: list[str] | None = None, subdir: str = "src/main",
                 suffixes: tuple[str, ...] = SOURCE_SUFFIXES) -> list[tuple[str, Path]]:
    """(repo-relative posix path, path) of every */<subdir>/** source file, minus build output and exclusions."""
    found = []
    for module in sorted(p for p in root.iterdir() if p.is_dir() and not p.name.startswith(".")):
        base = module / subdir
        if not base.is_dir():
            continue
        for path in sorted(base.rglob("*")):
            if path.suffix in suffixes and path.is_file():
                rel = path.relative_to(root).as_posix()
                if not _excluded(rel, exclude):
                    found.append((rel, path))
    return found


def _read(path: Path) -> str:
    return path.read_text(encoding="utf-8", errors="replace")


def _resolve_name(name: str, package: str | None) -> str:
    if name.startswith(".") and package:
        return package + name
    return name


def _components(manifest: Path) -> list[ET.Element]:
    app = _parse(manifest).find("application")
    return [] if app is None else [e for e in app if e.tag in COMPONENT_TAGS]


def _uses_permissions(manifest: Path) -> list[ET.Element]:
    return [e for e in _parse(manifest) if e.tag.startswith("uses-permission")]


# ----------------------------------------------------------------------------------------------------------------
# S-PERM, S-EXPORT
# ----------------------------------------------------------------------------------------------------------------

def check_permissions(manifest: Path, allowlist: Path, app_id: str) -> list[str]:
    failures = []
    expected = {row[0].replace("{appId}", app_id) for row in load_allowlist(allowlist)}
    uses = _uses_permissions(manifest)
    actual = {e.get(ANDROID_NS + "name", "") for e in uses}
    if "android.permission.INTERNET" in actual:
        failures.append("android.permission.INTERNET must not be requested")
    for name in sorted(actual - expected):
        failures.append(f"permission not in allowlist: {name}")
    for name in sorted(expected - actual):
        failures.append(f"allowlisted permission missing from manifest: {name}")
    for e in uses:
        if e.get(ANDROID_NS + "name") == "android.permission.WRITE_EXTERNAL_STORAGE":
            max_sdk = e.get(ANDROID_NS + "maxSdkVersion")
            if not (max_sdk and max_sdk.isdigit() and int(max_sdk) <= 28):
                failures.append("WRITE_EXTERNAL_STORAGE needs android:maxSdkVersion=\"28\" or lower")
    return failures


def check_exported(manifest: Path, allowlist: Path) -> list[str]:
    failures = []
    root = _parse(manifest)
    package = root.get("package")
    allowed = {row[0] for row in load_allowlist(allowlist)}
    for comp in _components(manifest):
        name = _resolve_name(comp.get(ANDROID_NS + "name", "?"), package)
        has_filter = comp.find("intent-filter") is not None
        attr = comp.get(ANDROID_NS + "exported")
        exported = (attr == "true") if attr is not None else has_filter
        if exported and comp.get(ANDROID_NS + "permission") not in PROTECTED_PERMISSIONS and name not in allowed:
            failures.append(f"{comp.tag} {name} is exported and neither permission-protected nor in the allowlist")
        for action in comp.iterfind("intent-filter/action"):
            if action.get(ANDROID_NS + "name", "").endswith("ACTION_NOTIFY_DATASET_CHANGED"):
                failures.append(f"{name} has an intent-filter for ACTION_NOTIFY_DATASET_CHANGED")
        if name.endswith("SpeakThreadsReceiver") and exported:
            failures.append(f"{name} must not be exported")
    return failures


# ----------------------------------------------------------------------------------------------------------------
# S-PI
# ----------------------------------------------------------------------------------------------------------------

# TaskStackBuilder.getPendingIntent(requestCode, flags) too; zero-argument getPendingIntent() calls are other APIs
_PI_CALL = r"(?:\bPendingIntent\.get(?:Activity|Activities|Broadcast|Service|ForegroundService)|(?<=\.)getPendingIntent)"


def check_pending_intents(root: Path, allowlist: Path, exclude: list[str] | None = None) -> list[str]:
    failures = []
    limits = {}
    for row in load_allowlist(allowlist):
        if len(row) >= 2 and row[1].isdigit():
            limits[row[0]] = int(row[1])
    for rel, path in source_files(root, exclude):
        mutable = 0
        for line, call in find_calls(strip_comments(_read(path)), _PI_CALL):
            if re.fullmatch(r"[\w.]+\(\s*\)", call) or re.search(r"\bFLAG_IMMUTABLE\b", call):
                continue
            if re.search(r"\bFLAG_MUTABLE\b", call):
                mutable += 1
            else:
                failures.append(f"{rel}:{line}: PendingIntent without FLAG_IMMUTABLE or FLAG_MUTABLE")
        if mutable and rel not in limits:
            failures.append(f"{rel}: {mutable} FLAG_MUTABLE PendingIntent(s) but the file is not in the allowlist")
        elif mutable > limits.get(rel, 0):
            failures.append(f"{rel}: {mutable} FLAG_MUTABLE PendingIntent(s), allowlist permits {limits[rel]}")
    return failures


# ----------------------------------------------------------------------------------------------------------------
# S-LOG
# ----------------------------------------------------------------------------------------------------------------

_LOG_CALL = r"\b(?:Timber|Log)\.[vdiwe]"
_SENSITIVE = re.compile(r"(?i)(body|text|address|subject|snippet|recipient|phone|number|contact|name|filename)")
_INTERPOLATION = re.compile(r"\$\{[^}]*\}|\$[A-Za-z_]\w*")


def check_logs(root: Path, exclude: list[str] | None = None) -> list[str]:
    failures = []
    sources = source_files(root, exclude)
    application = [rel for rel, _ in sources if rel.endswith("common/QKApplication.kt")]
    for rel, path in sources:
        raw = _read(path)
        code = strip_comments(raw)
        if "Timber.plant(" in code and not rel.endswith("common/QKApplication.kt"):
            failures.append(f"{rel}: Timber.plant( outside QKApplication.kt")
        raw_lines = raw.splitlines()
        for line, call in find_calls(code, _LOG_CALL):
            hit = [m for m in _INTERPOLATION.findall(call) if _SENSITIVE.search(m)]
            if not hit:
                continue
            span = raw_lines[line - 1:line - 1 + call.count("\n") + 1]
            if any("// log-ok:" in text for text in span):
                continue
            failures.append(f"{rel}:{line}: log call interpolates {hit[0]} (add '// log-ok: <reason>' only if harmless)")
        if path.name == "FileLoggingTree.kt" and "Downloads" in code:
            failures.append(f"{rel}: FileLoggingTree must not write to Downloads")
    if not application:
        failures.append("QKApplication.kt not found")
    else:
        app_path = next(p for r, p in sources if r == application[0])
        if "LoggingSetup.trees(" not in strip_comments(_read(app_path)):
            failures.append("QKApplication.kt does not call LoggingSetup.trees(")
    rules = root / "presentation" / "proguard-rules.pro"
    if not rules.is_file():
        failures.append("presentation/proguard-rules.pro not found")
    else:
        text = "\n".join(line for line in _read(rules).splitlines() if not line.lstrip().startswith("#"))
        if "-assumenosideeffects class android.util.Log" not in text:
            failures.append("proguard-rules.pro lacks '-assumenosideeffects class android.util.Log'")
        if not re.search(r"-assumenosideeffects class timber\.log\.Timber", text):
            failures.append("proguard-rules.pro lacks an '-assumenosideeffects class timber.log.Timber' rule")
        if not re.search(r"-assumenosideeffects class timber\.log\.Timber\$Forest", text):
            failures.append("proguard-rules.pro lacks an '-assumenosideeffects class timber.log.Timber$Forest' rule")
    return failures


# ----------------------------------------------------------------------------------------------------------------
# S-BACKUP, S-NET
# ----------------------------------------------------------------------------------------------------------------

_BACKUP_DOMAINS = {"root", "file", "database", "sharedpref", "external"}


def check_backup(manifest: Path, rules_xml: Path) -> list[str]:
    failures = []
    app = _parse(manifest).find("application")
    if app is None:
        return ["manifest has no <application>"]
    if app.get(ANDROID_NS + "allowBackup") != "false":
        failures.append('android:allowBackup must be "false"')
    if app.get(ANDROID_NS + "fullBackupContent") != "false":
        failures.append('android:fullBackupContent must be "false"')
    if not app.get(ANDROID_NS + "dataExtractionRules"):
        failures.append("android:dataExtractionRules is not set")
    if not rules_xml.is_file():
        failures.append(f"{rules_xml.name} not found")
        return failures
    rules = _parse(rules_xml)
    for section in ("cloud-backup", "device-transfer"):
        node = rules.find(section)
        if node is None:
            failures.append(f"data extraction rules lack <{section}>")
            continue
        excluded = {e.get("domain") for e in node.iterfind("exclude")}
        for domain in sorted(_BACKUP_DOMAINS - excluded):
            failures.append(f"<{section}> does not exclude domain {domain}")
        if node.find("include") is not None:
            failures.append(f"<{section}> must not contain <include>")
    return failures


def check_network(manifest: Path, nsc_xml: Path, root: Path) -> list[str]:
    failures = []
    app = _parse(manifest).find("application")
    if app is None or not app.get(ANDROID_NS + "networkSecurityConfig"):
        failures.append("android:networkSecurityConfig is not set")
    if "android.permission.INTERNET" in {e.get(ANDROID_NS + "name") for e in _uses_permissions(manifest)}:
        failures.append("android.permission.INTERNET must not be requested")
    if not nsc_xml.is_file():
        failures.append(f"{nsc_xml.name} not found")
    else:
        config = _parse(nsc_xml)
        base = config.find("base-config")
        if base is None or base.get("cleartextTrafficPermitted") != "false":
            failures.append('<base-config cleartextTrafficPermitted="false"> is required')
        for domain in config.iter("domain-config"):
            if domain.get("cleartextTrafficPermitted") == "true":
                failures.append("a <domain-config> permits cleartext traffic")
    for gradle in sorted(root.glob("build.gradle")) + sorted(root.glob("*/build.gradle")):
        rel = gradle.relative_to(root)
        text = strip_comments(_read(gradle)).lower()
        for word in ("crashlytics", "google-services", "firebase", "analytics"):
            if word in text:
                failures.append(f"{rel.as_posix()} mentions '{word}'")
    return failures


# ----------------------------------------------------------------------------------------------------------------
# S-MOTION, S-THEME
# ----------------------------------------------------------------------------------------------------------------

_MOTION_PATTERNS = (
    re.compile(r"setDuration\(\s*([0-9_]+)[lL]?\s*\)"),
    re.compile(r"\bduration\s*=\s*([0-9_]+)[lL]?\b"),
    re.compile(r"AnimatorChangeHandler\(\s*([0-9_]+)[lL]?\s*[,)]"),
)


def check_motion(root: Path, exclude: list[str] | None = None) -> list[str]:
    failures = []
    java_root = "presentation/src/main/java/"
    for rel, path in source_files(root, exclude):
        if not rel.startswith(java_root):
            continue
        code = strip_comments(_read(path))
        for pattern in _MOTION_PATTERNS:
            for m in pattern.finditer(code):
                if int(m.group(1).replace("_", "")) > 300:
                    failures.append(f"{rel}:{code.count(chr(10), 0, m.start()) + 1}: literal duration {m.group(1)} ms exceeds 300")
    for module in sorted(p for p in root.iterdir() if p.is_dir()):
        res = module / "src" / "main" / "res"
        if not res.is_dir():
            continue
        for folder in sorted(res.iterdir()):
            if not (folder.name.startswith("anim") or folder.name.startswith("animator")):
                continue
            for xml in sorted(folder.glob("*.xml")):
                for m in re.finditer(r'android:duration="(\d+)"', _read(xml)):
                    if int(m.group(1)) > 300:
                        failures.append(f"{xml.relative_to(root).as_posix()}: android:duration={m.group(1)} exceeds 300")
    return failures


_THEME_STYLES = ("AppBaseTheme", "AppLaunchTheme", "AppThemeDialog", "AppTheme.Gallery")


def _version_tuple(text: str) -> tuple[int, ...]:
    return tuple(int(p) for p in re.findall(r"\d+", text)[:3])


def check_theme(root: Path) -> list[str]:
    failures = []
    files = sorted(root.glob("*/src/main/res/values*/themes.xml"))
    seen: set[str] = set()
    for xml in files:
        for style in _parse(xml).iter("style"):
            name = style.get("name")
            if name in _THEME_STYLES:
                seen.add(name)
                parent = style.get("parent") or ""
                if not parent.startswith("Theme.Material3"):
                    failures.append(f"{xml.relative_to(root).as_posix()}: {name} parent is '{parent}', expected Theme.Material3.*")
    for name in _THEME_STYLES:
        if name not in seen:
            failures.append(f"style {name} not found in any themes.xml")
    version = None
    build = root / "build.gradle"
    gradle = _read(root / "presentation" / "build.gradle") if (root / "presentation" / "build.gradle").is_file() else ""
    m = re.search(r"com\.google\.android\.material:material:(\d+\.\d+\.\d+)", gradle)
    if m:
        version = m.group(1)
    elif build.is_file():
        m = re.search(r"material_version\s*=\s*['\"](\d+\.\d+\.\d+)['\"]", _read(build))
        version = m.group(1) if m else None
    if version is None:
        failures.append("Material Components version not found")
    elif _version_tuple(version) < (1, 12, 0):
        failures.append(f"Material Components {version} is older than 1.12.0")
    return failures


# ----------------------------------------------------------------------------------------------------------------
# S-FGS, S-BACK, S-RECV
# ----------------------------------------------------------------------------------------------------------------

def _fgs_permission(service_type: str) -> str | None:
    if service_type == "shortService":
        return None
    snake = re.sub(r"(?<=[a-z0-9])(?=[A-Z])", "_", service_type).upper()
    return f"android.permission.FOREGROUND_SERVICE_{snake}"


def check_fgs(manifest: Path, root: Path) -> list[str]:
    failures = []
    package = _parse(manifest).get("package")
    granted = {e.get(ANDROID_NS + "name") for e in _uses_permissions(manifest)}
    sources = source_files(root)
    for comp in _components(manifest):
        if comp.tag != "service":
            continue
        name = _resolve_name(comp.get(ANDROID_NS + "name", "?"), package)
        simple = name.rsplit(".", 1)[-1].split("$")[0]
        starts = any(
            path.stem == simple and re.search(rf"\b(?:class|object)\s+{re.escape(simple)}\b", text)
            and "startForeground(" in strip_comments(text)
            for _, path in sources if path.stem == simple
            for text in [_read(path)]
        )
        if not starts:
            continue
        declared = comp.get(ANDROID_NS + "foregroundServiceType")
        if not declared:
            failures.append(f"service {name} calls startForeground( but has no android:foregroundServiceType")
            continue
        for service_type in declared.split("|"):
            permission = _fgs_permission(service_type.strip())
            if permission and permission not in granted:
                failures.append(f"service {name} type {service_type} needs <uses-permission {permission}>")
    return failures


def check_back(root: Path, exclude: list[str] | None = None) -> list[str]:
    failures = []
    for rel, path in source_files(root, exclude):
        code = strip_comments(_read(path))
        for pattern, label in ((r"override\s+fun\s+onBackPressed\b|\bvoid\s+onBackPressed\s*\(", "onBackPressed override"),
                               (r"\bKEYCODE_BACK\b", "KEYCODE_BACK")):
            for m in re.finditer(pattern, code):
                failures.append(f"{rel}:{code.count(chr(10), 0, m.start()) + 1}: {label}")
    manifest = root / "presentation" / "src" / "main" / "AndroidManifest.xml"
    if not manifest.is_file():
        failures.append("presentation/src/main/AndroidManifest.xml not found")
    else:
        app = _parse(manifest).find("application")
        if app is None or app.get(ANDROID_NS + "enableOnBackInvokedCallback") != "true":
            failures.append('<application> lacks android:enableOnBackInvokedCallback="true"')
    return failures


def check_receivers(root: Path, exclude: list[str] | None = None) -> list[str]:
    failures = []
    for rel, path in source_files(root, exclude):
        for line, call in find_calls(strip_comments(_read(path)), r"(?<![A-Za-z_])registerReceiver"):
            if "RECEIVER_NOT_EXPORTED" not in call and "RECEIVER_EXPORTED" not in call:
                failures.append(f"{rel}:{line}: registerReceiver without RECEIVER_NOT_EXPORTED/RECEIVER_EXPORTED")
    return failures


# ----------------------------------------------------------------------------------------------------------------
# S-TOOL, S-ATTRIB
# ----------------------------------------------------------------------------------------------------------------

def check_toolchain(root: Path) -> list[str]:
    failures = []

    def text_of(rel: str) -> str:
        path = root / rel
        if not path.is_file():
            failures.append(f"{rel} not found")
            return ""
        return _read(path)

    if "gradle-9.6.1" not in text_of("gradle/wrapper/gradle-wrapper.properties"):
        failures.append("gradle wrapper distributionUrl is not gradle-9.6.1")
    top = text_of("build.gradle")
    if "com.android.tools.build:gradle:9.5.3" not in top:
        failures.append("AGP is not com.android.tools.build:gradle:9.5.3")
    if not re.search(r"kotlin_version\s*=\s*['\"]2\.2\.21['\"]", top) and "2.2.21" not in top:
        failures.append("Kotlin is not 2.2.21")
    if not re.search(r"\btargetSdk(?:Version)?\s*=?\s*36\b", text_of("presentation/build.gradle")):
        failures.append("presentation targetSdk is not 36")
    for gradle in sorted(root.glob("*/build.gradle")):
        text = _read(gradle)
        if not (re.search(r"release\(36\)", text) and re.search(r"minorApiLevel\s*=\s*1\b", text)):
            failures.append(f"{gradle.relative_to(root).as_posix()}: compileSdk is not release(36) with minorApiLevel = 1")
    return failures


def _git(root: Path, *args: str) -> subprocess.CompletedProcess:
    return subprocess.run(["git", "-C", str(root), *args], capture_output=True, text=True, errors="replace")


def check_attribution(root: Path, base: str = BASE_COMMIT) -> list[str]:
    failures = []
    license_file = root / "LICENSE"
    if not license_file.is_file():
        failures.append("LICENSE not found")
    elif hashlib.sha256(license_file.read_bytes()).hexdigest() != LICENSE_SHA256:
        failures.append("LICENSE differs from the original GPL-3.0 text")

    strings = "\n".join(_read(p) for p in sorted(root.glob("*/src/main/res/values*/strings*.xml")))
    about = re.findall(r'<string[^>]*name="comfy_about_[^"]*"[^>]*>(.*?)</string>', strings, re.S)
    for word in ("QUIK", "QKSMS"):
        if not any(word in text for text in about):
            failures.append(f"no comfy_about_* string mentions {word}")

    grep = _git(root, "grep", "-I", "-n", "Copyright", base)
    if grep.returncode not in (0, 1):
        failures.append(f"cannot read base commit {base}: {grep.stderr.strip()}")
        return failures
    line_cache: dict[str, set[str] | None] = {}
    for entry in grep.stdout.splitlines():
        parts = entry.split(":", 3)
        if len(parts) < 4:
            continue
        _, rel, _, line = parts
        if rel not in line_cache:
            path = root / rel
            line_cache[rel] = {l.strip() for l in _read(path).splitlines()} if path.is_file() else None
        if line_cache[rel] is not None and line.strip() not in line_cache[rel]:
            failures.append(f"{rel}: copyright line removed or changed: {line.strip()[:80]}")

    added = _git(root, "diff", "--name-only", "--diff-filter=A", base).stdout.splitlines()
    added += _git(root, "ls-files", "--others", "--exclude-standard").stdout.splitlines()
    for rel in sorted(set(added)):
        if rel.startswith("tools/security/tests/fixtures/") or not rel.endswith((".kt", ".java", ".xml", ".py", ".gradle")):
            continue
        path = root / rel
        if not path.is_file():
            continue
        text = _read(path)
        if "ComfySMS" not in text or "GNU General Public License" not in text:
            failures.append(f"{rel}: new file lacks the ComfySMS GPL header")
    return failures


# ----------------------------------------------------------------------------------------------------------------
# S-DEPS (offline half of AC28)
# ----------------------------------------------------------------------------------------------------------------

def release_runtime_input(lockfile: Path) -> str:
    lines = []
    for raw in _read(lockfile).splitlines():
        raw = raw.strip()
        if not raw or raw.startswith("#") or "=" not in raw:
            continue
        coordinate, configs = raw.split("=", 1)
        if "releaseRuntimeClasspath" in configs.split(","):
            lines.append(f"{coordinate}=releaseRuntimeClasspath")
    return "".join(line + "\n" for line in sorted(lines))


def cvss3_base_score(vector: str) -> float | None:
    """CVSS v3.x base score from a vector string, or None if it is not a v3 vector."""
    if not vector.startswith("CVSS:3"):
        return None
    metrics = dict(p.split(":", 1) for p in vector.split("/")[1:] if ":" in p)
    try:
        scope_changed = metrics["S"] == "C"
        av = {"N": 0.85, "A": 0.62, "L": 0.55, "P": 0.2}[metrics["AV"]]
        ac = {"L": 0.77, "H": 0.44}[metrics["AC"]]
        pr = {"N": 0.85, "L": 0.68 if scope_changed else 0.62, "H": 0.5 if scope_changed else 0.27}[metrics["PR"]]
        ui = {"N": 0.85, "R": 0.62}[metrics["UI"]]
        cia = [{"H": 0.56, "L": 0.22, "N": 0.0}[metrics[k]] for k in ("C", "I", "A")]
    except KeyError:
        return None
    iss = 1 - (1 - cia[0]) * (1 - cia[1]) * (1 - cia[2])
    impact = 7.52 * (iss - 0.029) - 3.25 * (iss - 0.02) ** 15 if scope_changed else 6.42 * iss
    exploitability = 8.22 * av * ac * pr * ui
    if impact <= 0:
        return 0.0
    raw = min(1.08 * (impact + exploitability), 10) if scope_changed else min(impact + exploitability, 10)
    return math.ceil(raw * 10 - 1e-9) / 10


def _is_high(vuln: dict, group_scores: dict[str, float]) -> bool:
    label = str((vuln.get("database_specific") or {}).get("severity", "")).upper()
    if label:
        return label in ("CRITICAL", "HIGH")
    scores = []
    for entry in vuln.get("severity") or []:
        value = str(entry.get("score", ""))
        score = cvss3_base_score(value)
        if score is None:
            try:
                score = float(value)
            except ValueError:
                score = None
        if score is not None:
            scores.append(score)
    if not scores and vuln.get("id") in group_scores:
        scores.append(group_scores[vuln["id"]])
    return bool(scores) and max(scores) >= 7.0


def _walk_vulnerabilities(node, found: list[dict], groups: dict[str, float]) -> None:
    if isinstance(node, dict):
        for group in node.get("groups") or []:
            try:
                score = float(group.get("max_severity", ""))
            except (TypeError, ValueError):
                continue
            for vuln_id in group.get("ids") or []:
                groups[vuln_id] = score
        for vuln in node.get("vulnerabilities") or []:
            if isinstance(vuln, dict) and "id" in vuln:
                found.append(vuln)
        for value in node.values():
            _walk_vulnerabilities(value, found, groups)
    elif isinstance(node, list):
        for value in node:
            _walk_vulnerabilities(value, found, groups)


def gate_rows(accepted_risks: Path) -> set[str]:
    """Ids (first column) of the rows under the '## Gate' heading."""
    ids: set[str] = set()
    in_gate = False
    for line in _read(accepted_risks).splitlines():
        if line.startswith("## "):
            in_gate = line[3:].strip().lower().startswith("gate")
        elif in_gate and line.lstrip().startswith("|"):
            cells = [c.strip() for c in line.strip().strip("|").split("|")]
            if cells and cells[0] and not set(cells[0]) <= set("-: ") and cells[0].lower() not in ("osv id", "id"):
                ids.update(part.strip() for part in re.split(r"[,\s]+", cells[0]) if part.strip())
    return ids


def check_deps(osv_json: Path, accepted_risks: Path, lockfile: Path) -> list[str]:
    if not osv_json.is_file():
        return [f"{osv_json.name} is missing: run tools/security/osv_scan.py (network host step)"]
    try:
        data = json.loads(_read(osv_json))
    except json.JSONDecodeError as exc:
        return [f"{osv_json.name} is not valid JSON: {exc}"]
    digest = hashlib.sha256(release_runtime_input(lockfile).encode("utf-8")).hexdigest()
    if data.get("lockfile_sha256") != digest:
        return [f"{osv_json.name} is stale: lockfile_sha256 does not match the release runtime classpath; re-run osv_scan.py"]
    vulns: list[dict] = []
    groups: dict[str, float] = {}
    _walk_vulnerabilities(data.get("results"), vulns, groups)
    accepted = gate_rows(accepted_risks) if accepted_risks.is_file() else set()
    failures = []
    reported: set[str] = set()
    for vuln in vulns:
        vuln_id = vuln["id"]
        if vuln_id in reported or not _is_high(vuln, groups):
            continue
        reported.add(vuln_id)
        if vuln_id not in accepted and not accepted.intersection(vuln.get("aliases") or []):
            failures.append(f"{vuln_id}: critical/high advisory has no row in ACCEPTED_RISKS.md Gate table (upgrade, replace, or add a row)")
    return failures

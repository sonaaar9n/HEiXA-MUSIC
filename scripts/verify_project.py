#!/usr/bin/env python3
"""Fast repository sanity gate (runs before Gradle). It only catches packaging mistakes."""
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
APP = ROOT / "app"
SRC = APP / "src/main/java/com/helilxa/music"
MANIFEST = APP / "src/main/AndroidManifest.xml"
NS = "{http://schemas.android.com/apk/res/android}"


def fail(msg: str) -> None:
    print(f"FAIL: {msg}")
    sys.exit(1)


for rel in ("gradlew", "gradle/wrapper/gradle-wrapper.jar", "gradle/wrapper/gradle-wrapper.properties",
            "settings.gradle.kts", "build.gradle.kts", "app/build.gradle.kts"):
    if not (ROOT / rel).is_file():
        fail(f"missing {rel}")

try:
    manifest = ET.parse(MANIFEST).getroot()
except ET.ParseError as exc:
    fail(f"AndroidManifest.xml invalid: {exc}")

perms = {n.attrib.get(NS + "name", "") for n in manifest.findall("uses-permission")}
if "android.permission.INTERNET" in perms:
    fail("INTERNET permission must not be declared (offline player)")

app = manifest.find("application")
if app is None or not app.attrib.get(NS + "icon"):
    fail("launcher icon missing in manifest")

sources = sorted(SRC.rglob("*.kt"))
if len(sources) < 15:
    fail("too few Kotlin sources")
blob = "\n".join(p.read_text(encoding="utf-8") for p in sources).lower()
for banned in ("androidx.media3", "exoplayer", "org.videolan", "libmpv", "oboe"):
    if banned in blob:
        fail(f"external playback engine reference found: {banned}")
if "mediaplayer()" not in blob:
    fail("native Android MediaPlayer missing")

for xml in (APP / "src/main/res").rglob("*.xml"):
    try:
        ET.parse(xml)
    except ET.ParseError as exc:
        fail(f"invalid XML {xml.relative_to(ROOT)}: {exc}")

print(f"PASS: {len(sources)} Kotlin files, manifest + resources parse, native MediaPlayer, offline.")

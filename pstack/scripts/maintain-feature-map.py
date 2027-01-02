#!/usr/bin/env python3
"""Compare the Feature Map, HTTP source, and packaged jar.

This is the daily maintenance pass. It fails on a mapped regression.
Do not weaken the Feature Map to make the pass succeed.

The inbox HTTP source currently exposes GET /health, POST /webhooks/{source},
GET /events, and GET /events/{id}. The pass fails when the map and the source
disagree, and when scripts/ci-live-verify.py does not drive every named journey.
"""

from __future__ import annotations

import re
import subprocess
import sys
from pathlib import Path

PSTACK = Path(__file__).resolve().parents[1]
FEATURES = PSTACK / ".cursor/skills/verify-webhook-inbox/features"
LIVE_SCRIPT = PSTACK / "scripts/ci-live-verify.py"
JAVA_ROOT = PSTACK / "src/main/java"
APP_PROPS = PSTACK / "src/main/resources/application.properties"
TARGET = PSTACK / "target"

FEATURE_FILES = ("health.md", "ingest.md", "query.md", "rate-limit.md")
JOURNEY_LINE = re.compile(r"^- `([a-z0-9-]+)`")
MAP_ROUTE = re.compile(r"\b(GET|POST|PUT|PATCH|DELETE)\s+(/[^\s`?]+)")
CONTROLLER = re.compile(r'@Controller\(\s*"([^"]+)"\s*\)')
HTTP_METHOD = re.compile(r"@(Get|Post|Put|Patch|Delete)(?:\(([^)]*)\))?")
URI_ATTR = re.compile(r'(?:uri\s*=\s*)?"(/[^"]*)"')
LIVE_JOURNEYS = re.compile(r"JOURNEYS = \((.*?)\)", re.DOTALL)
HEALTH_ENABLED = re.compile(r"^endpoints\.health\.enabled\s*=\s*true\s*$", re.MULTILINE)


def fail(message: str) -> None:
    sys.stderr.write("maintain-feature-map: %s\n" % message)
    raise SystemExit(1)


def read(path: Path) -> str:
    return path.read_text(encoding="utf-8") if path.is_file() else ""


def normalize_route(method: str, path: str) -> tuple[str, str]:
    cleaned = path.split("?", 1)[0].rstrip(".,;:)")
    if cleaned != "/" and cleaned.endswith("/"):
        cleaned = cleaned[:-1]
    if not cleaned.startswith("/"):
        cleaned = "/" + cleaned
    return method.upper(), cleaned


def subfeature_lines(text: str) -> list[str]:
    lines = []
    in_section = False
    for line in text.splitlines():
        if line.startswith("## "):
            in_section = line.strip() == "## Sub-features"
            continue
        if in_section:
            lines.append(line)
    return lines


def map_journeys() -> list[str]:
    journeys = []
    for name in FEATURE_FILES:
        text = read(FEATURES / name)
        if not text:
            fail("Feature Map file is missing: %s" % name)
        found = [match.group(1) for line in subfeature_lines(text) if (match := JOURNEY_LINE.match(line))]
        if not found:
            fail("Feature Map file %s names no journeys" % name)
        journeys.extend(found)
    return journeys


def map_routes() -> set[tuple[str, str]]:
    routes = set()
    for path in [FEATURES / "README.md", *(FEATURES / name for name in FEATURE_FILES)]:
        for match in MAP_ROUTE.finditer(read(path)):
            routes.add(normalize_route(match.group(1), match.group(2)))
    if not routes:
        fail("Feature Map names no HTTP routes")
    return routes


def live_journeys() -> list[str]:
    match = LIVE_JOURNEYS.search(read(LIVE_SCRIPT))
    if not match:
        fail("scripts/ci-live-verify.py no longer lists JOURNEYS")
    return re.findall(r'"([^"]+)"', match.group(1))


def join_route(controller: str, uri: str) -> str:
    base = controller if controller.startswith("/") else "/" + controller
    if not uri:
        return base.rstrip("/") or "/"
    suffix = uri if uri.startswith("/") else "/" + uri
    joined = (base.rstrip("/") + suffix).replace("//", "/")
    return joined


def code_routes() -> set[tuple[str, str]]:
    routes = set()
    if HEALTH_ENABLED.search(read(APP_PROPS)):
        routes.add(("GET", "/health"))
    for path in JAVA_ROOT.rglob("*.java"):
        text = read(path)
        controller = CONTROLLER.search(text)
        if not controller:
            continue
        for match in HTTP_METHOD.finditer(text):
            args = match.group(2) or ""
            uri_match = URI_ATTR.search(args)
            uri = uri_match.group(1) if uri_match else ""
            routes.add(normalize_route(match.group(1), join_route(controller.group(1), uri)))
    if not routes:
        fail("HTTP source names no routes")
    return routes


def packaged_jar() -> Path:
    jars = sorted(
        path
        for path in TARGET.glob("inbox-*.jar")
        if path.is_file() and not path.name.endswith("-sources.jar")
    )
    if not jars:
        fail("packaged jar is missing, run ./mvnw -DskipTests package first")
    return jars[0]


def compare_map_and_code() -> None:
    mapped = map_journeys()
    driven = live_journeys()
    missing_drive = [journey for journey in mapped if journey not in driven]
    extra_drive = [journey for journey in driven if journey not in mapped]
    if missing_drive:
        fail("live script does not drive mapped journeys: %s" % ", ".join(missing_drive))
    if extra_drive:
        fail("live script drives journeys the Feature Map does not name: %s" % ", ".join(extra_drive))

    mapped_routes = map_routes()
    source_routes = code_routes()
    missing_code = sorted("%s %s" % route for route in mapped_routes - source_routes)
    unmapped = sorted("%s %s" % route for route in source_routes - mapped_routes)
    if missing_code:
        fail("Feature Map names routes the HTTP source does not expose: %s" % ", ".join(missing_code))
    if unmapped:
        fail("HTTP source exposes routes the Feature Map does not name: %s" % ", ".join(unmapped))

    sys.stdout.write("map journeys: %s\n" % len(mapped))
    sys.stdout.write("code routes: %s\n" % ", ".join("%s %s" % route for route in sorted(source_routes)))


def drive_jar() -> None:
    jar = packaged_jar()
    sys.stdout.write("packaged jar: %s\n" % jar.name)
    completed = subprocess.run(
        [sys.executable, str(LIVE_SCRIPT)],
        cwd=PSTACK,
        text=True,
    )
    if completed.returncode != 0:
        fail("mapped regression: live verification failed on the packaged jar")


def main() -> None:
    compare_only = "--compare-only" in sys.argv[1:]
    compare_map_and_code()
    if compare_only:
        sys.stdout.write("feature map comparison passed\n")
        return
    drive_jar()
    sys.stdout.write("feature map maintenance passed\n")


if __name__ == "__main__":
    main()

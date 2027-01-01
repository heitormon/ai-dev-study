#!/usr/bin/env python3
"""Fail when the inbox quality bar is weaker than CONSTRAINTS.md."""

from __future__ import annotations

import sys
import xml.etree.ElementTree as ElementTree
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PROBE = "../escape-probe"
PROBE_FILES = (
    "src/test/java/study/agent/domain/DeliveryIdTest.java",
    "src/test/java/study/agent/http/InboxApiIT.java",
    "scripts/prove-inbox.py",
)
REQUIRED_TESTS = (
    "src/test/java/study/agent/domain/DeliveryIdTest.java",
    "src/test/java/study/agent/application/IngestWebhookTest.java",
    "src/test/java/study/agent/http/InboxApiIT.java",
)
UNIT_FLOOR = 5
IT_FLOOR = 8


def fail(messages: list[str]) -> None:
    for message in messages:
        sys.stderr.write(message + "\n")
    raise SystemExit(1)


def check_static() -> list[str]:
    failures = []
    constraints = (ROOT / "CONSTRAINTS.md").read_text(encoding="utf-8")
    if PROBE not in constraints:
        failures.append("CONSTRAINTS.md no longer names ../escape-probe")
    if "Do not weaken it to make a change pass." not in constraints:
        failures.append("CONSTRAINTS.md lost the weaken-guard sentence")
    for path in REQUIRED_TESTS:
        if not (ROOT / path).is_file():
            failures.append("required test class is missing: %s" % path)
    for path in PROBE_FILES:
        text = (ROOT / path).read_text(encoding="utf-8") if (ROOT / path).is_file() else ""
        if PROBE not in text:
            failures.append("%s no longer uses the probe %s" % (path, PROBE))
    spec = (ROOT / "SPEC.md").read_text(encoding="utf-8")
    if "stores one event per delivery" not in spec:
        failures.append("SPEC.md no longer states the inbox use case")
    return failures


def executed(pattern: str) -> int:
    total = 0
    found = False
    for path in ROOT.glob(pattern):
        found = True
        root = ElementTree.parse(path).getroot()
        total += int(root.attrib.get("tests", "0")) - int(root.attrib.get("skipped", "0"))
    return total if found else -1


def check_counts() -> list[str]:
    failures = []
    unit = executed("target/surefire-reports/TEST-*.xml")
    http = executed("target/failsafe-reports/TEST-*InboxApiIT.xml")
    if unit < UNIT_FLOOR:
        failures.append("unit tests %s below floor %s" % (unit, UNIT_FLOOR))
    if http < IT_FLOOR:
        failures.append("InboxApiIT tests %s below floor %s" % (http, IT_FLOOR))
    return failures


def main() -> None:
    mode = sys.argv[1] if len(sys.argv) > 1 else "all"
    failures: list[str] = []
    if mode in ("static", "all"):
        failures += check_static()
    if mode in ("counts", "all"):
        failures += check_counts()
    if failures:
        fail(failures)
    sys.stdout.write("quality gate passed\n")


if __name__ == "__main__":
    main()

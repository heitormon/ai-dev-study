#!/usr/bin/env python3
"""Model-check the ingest race and retry property.

Two deliveries with the same source and X-Delivery-Id never store two events,
and a later retry returns the original event.

The command passes only when the current MongoEventStore still creates the
unique { source, deliveryId } index, TLC holds the property on that model,
and TLC still fails the same property on the variant that drops the index.
"""

from __future__ import annotations

import hashlib
import os
import re
import shutil
import subprocess
import sys
import tempfile
import urllib.request
from pathlib import Path

PSTACK = Path(__file__).resolve().parents[1]
SPEC_DIR = PSTACK / "formal" / "ingest-race"
STORE = PSTACK / "src" / "main" / "java" / "study" / "webhook" / "infrastructure" / "MongoEventStore.java"
INGEST = PSTACK / "src" / "main" / "java" / "study" / "webhook" / "application" / "IngestWebhook.java"
CACHE = PSTACK / ".cache" / "tla"
JAR = CACHE / "tla2tools-1.8.0.jar"
JAR_URL = "https://github.com/tlaplus/tlaplus/releases/download/v1.8.0/tla2tools.jar"
JAR_SHA256 = "31fe0a81bb10c68f42b1a3fbfb9b3134122e866bfe6191869291b4d41a55191c"

UNIQUE_INDEX = re.compile(
    r'events\.createIndex\(\s*'
    r'Indexes\.ascending\("source",\s*"deliveryId"\),\s*'
    r'new IndexOptions\(\)\.unique\(true\)\s*\)',
    re.MULTILINE,
)
FIND_THEN_QUOTA_THEN_SAVE = re.compile(
    r"store\.findByDelivery\(source,\s*deliveryId\).*?"
    r"rateLimiter\.check\(source\).*?"
    r"store\.saveNew\(created\)",
    re.DOTALL,
)


def fail(message: str) -> None:
    sys.stderr.write("check-ingest-race: %s\n" % message)
    raise SystemExit(1)


def read(path: Path) -> str:
    if not path.is_file():
        fail("missing %s" % path.relative_to(PSTACK))
    return path.read_text(encoding="utf-8")


def confirm_model_matches_code() -> None:
    store = read(STORE)
    ingest = read(INGEST)
    if UNIQUE_INDEX.search(store) is None:
        fail(
            "MongoEventStore.ensureIndexes no longer creates the unique "
            "{ source, deliveryId } index. Update formal/ingest-race to match "
            "the code, then rerun. Dropping that index is the broken variant "
            "this check must catch."
        )
    if FIND_THEN_QUOTA_THEN_SAVE.search(ingest) is None:
        fail(
            "IngestWebhook.execute no longer looks up the delivery, then checks "
            "quota, then calls saveNew. Update formal/ingest-race to match the code."
        )
    print("code: unique { source, deliveryId } index is present")
    print("code: IngestWebhook.execute still does findByDelivery, check, saveNew")


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def ensure_tla_tools() -> Path:
    CACHE.mkdir(parents=True, exist_ok=True)
    if JAR.is_file() and sha256(JAR) == JAR_SHA256:
        return JAR
    tmp = JAR.with_suffix(".jar.part")
    print("downloading tla2tools.jar v1.8.0")
    try:
        urllib.request.urlretrieve(JAR_URL, tmp)
    except OSError as error:
        fail("could not download %s: %s" % (JAR_URL, error))
    if sha256(tmp) != JAR_SHA256:
        tmp.unlink(missing_ok=True)
        fail("tla2tools.jar checksum mismatch")
    tmp.replace(JAR)
    return JAR


def run_tlc(config_name: str) -> subprocess.CompletedProcess[str]:
    java = shutil.which("java")
    if java is None:
        fail("java is required to run TLC")
    jar = ensure_tla_tools()
    with tempfile.TemporaryDirectory(prefix="ingest-race-tlc-") as metadir:
        command = [
            java,
            "-XX:+UseParallelGC",
            "-jar",
            str(jar),
            "-workers",
            "1",
            "-metadir",
            metadir,
            "-noGenerateSpecTE",
            "-config",
            config_name,
            "IngestRace.tla",
        ]
        return subprocess.run(
            command,
            cwd=SPEC_DIR,
            capture_output=True,
            text=True,
            env=os.environ.copy(),
        )


def require_pass(result: subprocess.CompletedProcess[str]) -> None:
    output = result.stdout + result.stderr
    if result.returncode != 0 or "Model checking completed. No error has been found." not in output:
        sys.stderr.write(output)
        fail("TLC did not hold the property on the current unique-index model")
    states = re.search(r"(\d+) distinct states found", output)
    print("tlc unique index: pass%s" % (" (%s distinct states)" % states.group(1) if states else ""))


def require_broken_variant_fails(result: subprocess.CompletedProcess[str]) -> str:
    output = result.stdout + result.stderr
    if result.returncode == 0:
        sys.stderr.write(output)
        fail("the drop-unique-index variant still passed; the check can no longer fail")
    if "Invariant AtMostOneEvent is violated" not in output and "Invariant RetryReturnsOriginal is violated" not in output:
        sys.stderr.write(output)
        fail("the drop-unique-index variant failed for a reason other than the ingest property")
    print("tlc drop unique index: fail as required")
    return output


def print_counterexample(output: str) -> None:
    lines = output.splitlines()
    start = next((i for i, line in enumerate(lines) if line.startswith("Error: Invariant")), None)
    if start is None:
        return
    print("counterexample:")
    for line in lines[start:]:
        if "states generated" in line or line.startswith("Finished in"):
            break
        print(line)


def main() -> None:
    confirm_model_matches_code()
    require_pass(run_tlc("IngestRace.cfg"))
    broken = run_tlc("DropUniqueIndex.cfg")
    output = require_broken_variant_fails(broken)
    print_counterexample(output)
    print("property: two deliveries with the same source and X-Delivery-Id never store two events, and a later retry returns the original event")
    print("check-ingest-race passed")


if __name__ == "__main__":
    main()

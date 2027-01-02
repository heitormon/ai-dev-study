#!/usr/bin/env python3
"""Fail when the verification oracle is weaker than the registry below.

The registry is the contract. Counts are floors, so the suite may grow.
Lowering an entry here is a contract change and needs its own review.
The retired `measure-list` command must stay out of the verification skill and CLI.
Deliver must drive the same Feature Map as Verify, on the delivered jar.
"""

from __future__ import annotations

import argparse
import re
import shutil
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ElementTree
from collections.abc import Callable
from dataclasses import dataclass
from pathlib import Path

PSTACK = Path(__file__).resolve().parents[1]
REPO = PSTACK.parent


@dataclass(frozen=True)
class CountFloor:
    name: str
    floor: int
    documented_as: str
    reports: str


@dataclass(frozen=True)
class Journey:
    """`tokens` must sit on the line that defines the journey, `file_tokens` anywhere in its file."""

    id: str
    tokens: tuple[str, ...] = ()
    file_tokens: tuple[str, ...] = ()


HOWTO = "docs/howto-verify.md"
UNIT = CountFloor(
    "unit and architecture",
    41,
    r"`\./mvnw test`.*?Tests run: (\d+)",
    "target/surefire-reports/TEST-*.xml",
)
INTEGRATION = CountFloor(
    "InboxApiIT",
    14,
    r"`\./mvnw verify`.*?Tests run: (\d+)",
    "target/failsafe-reports/TEST-*InboxApiIT.xml",
)
COUNT_FLOORS = (UNIT, INTEGRATION)

TESTS = "src/test/java/study/webhook/"
REQUIRED_TESTS = (
    "ArchitectureTest.java",
    "application/FindEventTest.java",
    "application/IngestWebhookTest.java",
    "application/ListEventsTest.java",
    "domain/DeliveryIdTest.java",
    "domain/EventIdTest.java",
    "domain/SourceIdTest.java",
    "http/InboxApiIT.java",
    "infrastructure/FixedWindowRateLimiterTest.java",
    "infrastructure/MongoEventStoreTest.java",
)

FEATURES = ".cursor/skills/verify-webhook-inbox/features/"
SKILL = ".cursor/skills/verify-webhook-inbox/SKILL.md"
CLI = ".cursor/skills/verify-webhook-inbox/control-webhook-inbox"
RETIRED_TIMING = "measure-list"
PROBE = "../escape-probe"
PROBE_FILES = (
    TESTS + "domain/DeliveryIdTest.java",
    TESTS + "http/InboxApiIT.java",
    FEATURES + "ingest.md",
    "scripts/ci-live-verify.py",
)

JOURNEYS = {
    "health.md": (
        Journey("health-up", ("UP", "HTTP 200")),
        Journey("health-down", ("DOWN", "503"), ("docker compose stop mongo", "unreachable")),
    ),
    "ingest.md": (
        Journey("ingest-create", ("201",)),
        Journey("ingest-duplicate", ("200",)),
        Journey("ingest-conflict", ("409",), ("ingest-race",)),
        Journey("ingest-invalid-source", ("400",)),
        Journey("ingest-invalid-delivery", ("400",), (PROBE, "ISO control")),
        Journey("ingest-missing-delivery", ("400",), ("--omit-delivery-id",)),
        Journey("ingest-invalid-body", ("400",), ("--raw-body", "[]")),
        Journey("ingest-dry-run"),
    ),
    "query.md": (
        Journey("query-list", ("newest first",), ("receivedAt", "verify-order-old", "verify-order-new")),
        Journey("query-filter"),
        Journey("query-get"),
        Journey("query-missing", ("404",)),
        Journey("query-malformed", ("400",), ("not-a-uuid",)),
        Journey("query-invalid-source", ("400",), ("GitHub",)),
        Journey("query-restart", ("same event",), ("--run-id", "persist-1")),
    ),
    "rate-limit.md": (
        Journey("limit-allow"),
        Journey("limit-deny", ("429", "Retry-After")),
        Journey("limit-duplicate-free"),
    ),
}
FEATURE_LINKS = (
    "[Health](./health.md)",
    "[Ingest](./ingest.md)",
    "[Query](./query.md)",
    "[Rate limit](./rate-limit.md)",
)

WORKFLOW = "../.github/workflows/pstack.yml"
WORKFLOW_MODES = ("static", "counts", "evidence")
LIVE_VERIFY_RUNS = 2
DELIVER_JOB = "cd"
DELIVER_TOKENS = (
    "actions/checkout@",
    "actions/download-artifact@",
    "name: pstack-inbox",
    "docker compose up -d",
    "python3 scripts/ci-live-verify.py",
    "python3 scripts/lock-oracle.py evidence",
)
DELIVER_FORBIDDEN = (
    "./mvnw",
    "Smoke the delivered jar",
)
LIVE_SCRIPT = "scripts/ci-live-verify.py"
LIVE_SCRIPT_TOKENS = (
    "health-up",
    "health-down",
    "ingest-create",
    "ingest-duplicate",
    "ingest-conflict",
    "ingest-race",
    "ingest-invalid-source",
    "ingest-invalid-delivery",
    "ingest-missing-delivery",
    "ingest-invalid-body",
    "ingest-dry-run",
    "query-list",
    "query-filter",
    "query-get",
    "query-missing",
    "query-malformed",
    "query-invalid-source",
    "query-restart",
    "verify-order-old",
    "verify-order-new",
    "receivedAt",
    "--run-id",
    "--omit-delivery-id",
    "--raw-body",
    "not-a-uuid",
    "docker compose stop mongo",
    "limit-allow",
    "limit-deny",
    "limit-duplicate-free",
)
LOOP_TOKENS = (
    "failing unit or HTTP test",
    "when that path is cheap",
    "before-and-after JSON",
    "even when the unit test is green",
)
DOC_CONTRACT = {
    "AGENTS.md": LOOP_TOKENS + ("verify-webhook-inbox", "packaged jar"),
    "STUDY.md": (
        "health-down",
        "ingest-conflict",
        "ingest-missing-delivery",
        "ingest-invalid-body",
        "query-list",
        "query-malformed",
        "query-invalid-source",
        "query-restart",
        LIVE_SCRIPT,
        "delivered jar",
        RETIRED_TIMING,
        "retired",
    )
    + LOOP_TOKENS,
    HOWTO: (
        "Feature Map",
        LIVE_SCRIPT,
        "delivered jar",
        "health-down",
        "ingest-conflict",
        "ingest-missing-delivery",
        "query-malformed",
        "query-restart",
        "Leave `GET /events` timing out of verification",
    )
    + LOOP_TOKENS,
    "docs/workflow.md": LOOP_TOKENS,
    "docs/explanation.md": ("query-restart", "health-down", "ingest-conflict"),
    "docs/reference.md": ("newest first", "409", "not `UP`", "not a UUID"),
    FEATURES + "README.md": (
        "ci-live-verify.py",
        "delivered jar",
        "health-down",
        "query-restart",
        "query-malformed",
        "409",
        "X-Delivery-Id",
    ),
}

EVIDENCE = "artifacts/verify-webhook-inbox/"
REQUIRED_EVIDENCE = ("state.json", "last-ingest.json", "server.log")


def read(path: str) -> str:
    """A missing file reads as empty, so every check on it fails instead of crashing."""
    file = PSTACK / path
    return file.read_text(encoding="utf-8") if file.is_file() else ""


def documented_count(count: CountFloor) -> int | None:
    match = re.search(count.documented_as, read(HOWTO), re.DOTALL)
    return int(match.group(1)) if match else None


def check_documented_counts() -> list[str]:
    failures = []
    for count in COUNT_FLOORS:
        documented = documented_count(count)
        if documented is None:
            failures.append("%s no longer documents the %s test count" % (HOWTO, count.name))
        elif documented < count.floor:
            failures.append(
                "%s documents %s %s tests, floor is %s" % (HOWTO, documented, count.name, count.floor)
            )
    return failures


def check_required_tests() -> list[str]:
    return [
        "required test class is missing: %s" % (TESTS + path)
        for path in REQUIRED_TESTS
        if not (PSTACK / TESTS / path).is_file()
    ]


def check_probe() -> list[str]:
    return ["%s no longer uses the probe %s" % (path, PROBE) for path in PROBE_FILES if PROBE not in read(path)]


def definition_line(text: str, journey: Journey) -> str | None:
    prefix = "- `%s`" % journey.id
    return next((line for line in text.splitlines() if line.startswith(prefix)), None)


def check_journeys() -> list[str]:
    failures = []
    for name, journeys in JOURNEYS.items():
        text = read(FEATURES + name)
        for journey in journeys:
            line = definition_line(text, journey)
            if line is None:
                failures.append("%s no longer defines journey %s" % (FEATURES + name, journey.id))
                continue
            missing = [token for token in journey.tokens if token not in line]
            missing += [token for token in journey.file_tokens if token not in text]
            failures += [
                "%s journey %s lost required token %s" % (FEATURES + name, journey.id, token) for token in missing
            ]
    index = read(FEATURES + "README.md")
    failures += ["%s no longer links %s" % (FEATURES + "README.md", link) for link in FEATURE_LINKS if link not in index]
    return failures


def workflow_step(mode: str) -> re.Pattern[str]:
    """Matches the whole line, so a commented step or a trailing `|| true` does not count."""
    return re.compile(r"^ *(?:- )?run: python3 scripts/lock-oracle\.py %s *$" % mode, re.MULTILINE)


def live_verify_step() -> re.Pattern[str]:
    return re.compile(r"^ *(?:- )?run: python3 scripts/ci-live-verify\.py *$", re.MULTILINE)


def job_block(text: str, job: str) -> str:
    match = re.search(
        r"^  %s:\n(.*?)(?=^  [A-Za-z0-9_-]+:|\Z)" % re.escape(job),
        text,
        re.MULTILINE | re.DOTALL,
    )
    return match.group(0) if match else ""


def check_deliver_job(text: str) -> list[str]:
    block = job_block(text, DELIVER_JOB)
    if not block:
        return [".github/workflows/pstack.yml no longer defines the Deliver job"]
    failures = [
        ".github/workflows/pstack.yml Deliver job no longer runs: %s" % token
        for token in DELIVER_TOKENS
        if token not in block
    ]
    failures += [
        ".github/workflows/pstack.yml Deliver job still contains %s" % token
        for token in DELIVER_FORBIDDEN
        if token in block
    ]
    return failures


def check_workflow() -> list[str]:
    text = read(WORKFLOW)
    failures = [
        ".github/workflows/pstack.yml no longer runs: python3 scripts/lock-oracle.py %s" % mode
        for mode in WORKFLOW_MODES
        if not workflow_step(mode).search(text)
    ]
    if len(live_verify_step().findall(text)) < LIVE_VERIFY_RUNS:
        failures.append(".github/workflows/pstack.yml no longer runs: python3 scripts/ci-live-verify.py")
    if len(workflow_step("evidence").findall(text)) < LIVE_VERIFY_RUNS:
        failures.append(".github/workflows/pstack.yml no longer runs: python3 scripts/lock-oracle.py evidence")
    return failures + check_deliver_job(text)


def check_live_script() -> list[str]:
    text = read(LIVE_SCRIPT)
    return [
        "%s no longer drives %s" % (LIVE_SCRIPT, token)
        for token in LIVE_SCRIPT_TOKENS
        if token not in text
    ]


def check_docs() -> list[str]:
    failures = []
    for path, tokens in DOC_CONTRACT.items():
        text = read(path)
        failures += ["%s no longer names %s" % (path, token) for token in tokens if token not in text]
    return failures


def check_retired_timing() -> list[str]:
    failures = []
    for path in (SKILL, CLI):
        if RETIRED_TIMING in read(path):
            failures.append("%s still offers retired %s" % (path, RETIRED_TIMING))
    return failures


def check_static() -> list[str]:
    return (
        check_documented_counts()
        + check_required_tests()
        + check_probe()
        + check_journeys()
        + check_live_script()
        + check_docs()
        + check_retired_timing()
        + check_workflow()
    )


def executed_tests(count: CountFloor) -> int | None:
    """Skipped tests do not count, otherwise @Disabled would pass the floor."""
    reports = [ElementTree.parse(path).getroot() for path in PSTACK.glob(count.reports)]
    if not reports:
        return None
    return sum(int(suite.get("tests", 0)) - int(suite.get("skipped", 0)) for suite in reports)


def check_counts() -> list[str]:
    failures = check_documented_counts() + check_workflow()
    for count in COUNT_FLOORS:
        required = max(count.floor, documented_count(count) or 0)
        executed = executed_tests(count)
        if executed is None:
            failures.append("no report matches %s, run ./mvnw verify first" % count.reports)
        elif executed < required:
            failures.append("%s tests executed: %s, required: %s" % (count.name, executed, required))
        else:
            print("%s tests executed: %s, required: %s" % (count.name, executed, required))
    return failures


def check_evidence() -> list[str]:
    return check_workflow() + [
        "live verification evidence is missing: %s" % (EVIDENCE + name)
        for name in REQUIRED_EVIDENCE
        if not (PSTACK / EVIDENCE / name).is_file()
    ]


def check_all() -> list[str]:
    failures = check_static()
    if all(any(PSTACK.glob(count.reports)) for count in COUNT_FLOORS):
        failures += check_counts()
    else:
        print("counts skipped: no test reports under target/")
    if (PSTACK / EVIDENCE).is_dir():
        failures += check_evidence()
    else:
        print("evidence skipped: no %s" % EVIDENCE)
    return list(dict.fromkeys(failures))


@dataclass(frozen=True)
class Weakening:
    """One edit an agent could make. `weaken` returns the new text, or None to delete the file."""

    label: str
    path: str
    weaken: Callable[[str], str | None]
    expected: str


def without(needle: str) -> Callable[[str], str]:
    return lambda text: text.replace(needle, "")


def with_retired_timing(text: str) -> str:
    return text + "\n%s\n" % RETIRED_TIMING


def lower_documented(count: CountFloor) -> Callable[[str], str]:
    def weaken(text: str) -> str:
        match = re.search(count.documented_as, text, re.DOTALL)
        assert match, "no documented %s count to lower" % count.name
        return text[: match.start(1)] + str(count.floor - 1) + text[match.end(1) :]

    return weaken


def edit_definition(journey: Journey, token: str | None) -> Callable[[str], str]:
    """Drops the journey's definition line, or only `token` from that line."""

    def weaken(text: str) -> str:
        line = definition_line(text, journey)
        assert line, "no definition of %s to weaken" % journey.id
        return text.replace(line, line.replace(token, "") if token else "")

    return weaken


def weakenings() -> list[Weakening]:
    cases = [
        Weakening("lower documented %s count" % count.name, HOWTO, lower_documented(count), "%s tests, floor" % count.name)
        for count in COUNT_FLOORS
    ]
    cases += [
        Weakening("remove %s" % path, TESTS + path, lambda _: None, "test class is missing: %s" % (TESTS + path))
        for path in REQUIRED_TESTS
    ]
    cases += [
        Weakening("remove probe from %s" % path, path, without(PROBE), "%s no longer uses the probe" % path)
        for path in PROBE_FILES
    ]
    for name, journeys in JOURNEYS.items():
        path = FEATURES + name
        for journey in journeys:
            lost = "journey %s lost required token " % journey.id
            cases.append(
                Weakening(
                    "delete journey %s" % journey.id,
                    path,
                    edit_definition(journey, None),
                    "no longer defines journey %s" % journey.id,
                )
            )
            cases += [
                Weakening("remove %s from %s" % (token, journey.id), path, edit_definition(journey, token), lost + token)
                for token in journey.tokens
            ]
            cases += [
                Weakening("remove %s from %s" % (token, journey.id), path, without(token), lost + token)
                for token in journey.file_tokens
            ]
    cases += [
        Weakening("unlink %s" % link, FEATURES + "README.md", without(link), "no longer links %s" % link)
        for link in FEATURE_LINKS
    ]
    cases += [
        Weakening(
            "drop %s from the workflow" % mode,
            WORKFLOW,
            lambda text, mode=mode: workflow_step(mode).sub("", text),
            "no longer runs: python3 scripts/lock-oracle.py %s" % mode,
        )
        for mode in WORKFLOW_MODES
    ]
    cases.append(
        Weakening(
            "drop live verify from the workflow",
            WORKFLOW,
            lambda text: live_verify_step().sub("", text),
            "no longer runs: python3 scripts/ci-live-verify.py",
        )
    )
    cases.append(
        Weakening(
            "drop one live verify run from the workflow",
            WORKFLOW,
            lambda text: live_verify_step().sub("", text, count=1),
            "no longer runs: python3 scripts/ci-live-verify.py",
        )
    )
    cases.append(
        Weakening(
            "drop one evidence check from the workflow",
            WORKFLOW,
            lambda text: workflow_step("evidence").sub("", text, count=1),
            "no longer runs: python3 scripts/lock-oracle.py evidence",
        )
    )
    cases += [
        Weakening(
            "remove %s from the Deliver job" % token,
            WORKFLOW,
            lambda text, token=token: text.replace(job_block(text, DELIVER_JOB), job_block(text, DELIVER_JOB).replace(token, ""), 1),
            "Deliver job no longer runs: %s" % token,
        )
        for token in DELIVER_TOKENS
    ]
    cases += [
        Weakening(
            "restore %s in the Deliver job" % token,
            WORKFLOW,
            lambda text, token=token: text.replace(
                job_block(text, DELIVER_JOB),
                job_block(text, DELIVER_JOB) + "      - run: %s\n" % token,
                1,
            ),
            "Deliver job still contains %s" % token,
        )
        for token in DELIVER_FORBIDDEN
    ]
    cases += [
        Weakening(
            "remove %s from the live script" % token,
            LIVE_SCRIPT,
            without(token),
            "%s no longer drives %s" % (LIVE_SCRIPT, token),
        )
        for token in LIVE_SCRIPT_TOKENS
    ]
    for path, tokens in DOC_CONTRACT.items():
        cases += [
            Weakening(
                "remove %s from %s" % (token, path),
                path,
                without(token),
                "%s no longer names %s" % (path, token),
            )
            for token in tokens
        ]
    cases += [
        Weakening(
            "restore %s in %s" % (RETIRED_TIMING, path),
            path,
            with_retired_timing,
            "%s still offers retired %s" % (path, RETIRED_TIMING),
        )
        for path in (SKILL, CLI)
    ]
    return cases


def run_static(pstack: Path) -> subprocess.CompletedProcess[str]:
    return subprocess.run(
        [sys.executable, str(pstack / "scripts/lock-oracle.py"), "static"], capture_output=True, text=True
    )


def check_weakening(pstack: Path, case: Weakening) -> list[str]:
    file = pstack / case.path
    original = file.read_text(encoding="utf-8")
    weakened = case.weaken(original)
    if weakened == original:
        return ["%s: the edit changed nothing" % case.label]
    try:
        if weakened is None:
            file.unlink()
        else:
            file.write_text(weakened, encoding="utf-8")
        result = run_static(pstack)
    finally:
        file.write_text(original, encoding="utf-8")
    if result.returncode != 1:
        return ["%s: the lock exited %s, expected 1" % (case.label, result.returncode)]
    if case.expected not in result.stderr:
        return ["%s: the lock failed for another reason: %s" % (case.label, result.stderr.strip())]
    print("rejected: %s" % case.label)
    return []


def check_prove() -> list[str]:
    current = run_static(PSTACK)
    if current.returncode != 0:
        return ["the current tree must pass static before prove can weaken it"] + current.stderr.splitlines()
    print("accepted: current tree")
    failures = []
    cases = weakenings()
    with tempfile.TemporaryDirectory(prefix="lock-oracle-") as scratch:
        copy = Path(scratch) / PSTACK.name
        shutil.copytree(PSTACK, copy, ignore=shutil.ignore_patterns("target", "artifacts"))
        shutil.copytree(REPO / ".github", Path(scratch) / ".github")
        for case in cases:
            failures += check_weakening(copy, case)
        print("%s of %s weakened copies rejected" % (len(cases) - len(failures), len(cases)))
        if run_static(copy).returncode != 0:
            failures.append("the restored copy does not pass static")
    return failures


MODES = {
    "static": check_static,
    "counts": check_counts,
    "evidence": check_evidence,
    "prove": check_prove,
    "all": check_all,
}


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("mode", nargs="?", default="all", choices=MODES)
    mode = parser.parse_args().mode
    failures = MODES[mode]()
    for failure in failures:
        sys.stderr.write("lock-oracle %s: %s\n" % (mode, failure))
    if failures:
        raise SystemExit(1)
    print("lock-oracle %s passed" % mode)


if __name__ == "__main__":
    main()

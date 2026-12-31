#!/usr/bin/env python3
"""Drive the packaged inbox through the Feature Map journeys."""

from __future__ import annotations

import json
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CLI = [
    sys.executable,
    str(ROOT / ".cursor/skills/verify-webhook-inbox/control-webhook-inbox"),
]
MISSING_ID = "00000000-0000-4000-8000-000000000000"


def fail(message: str) -> None:
    sys.stderr.write(message + "\n")
    raise SystemExit(1)


def run_cli(*args: str) -> subprocess.CompletedProcess[str]:
    completed = subprocess.run(
        [*CLI, *args],
        cwd=ROOT,
        capture_output=True,
        text=True,
    )
    if completed.stdout:
        sys.stdout.write(completed.stdout)
        if not completed.stdout.endswith("\n"):
            sys.stdout.write("\n")
    if completed.stderr:
        sys.stderr.write(completed.stderr)
    return completed


def parse_json(completed: subprocess.CompletedProcess[str], command: str) -> dict | list:
    try:
        payload = json.loads(completed.stdout)
    except json.JSONDecodeError as error:
        fail("%s did not print JSON: %s" % (command, error))
    return payload


def require_ok(completed: subprocess.CompletedProcess[str], command: str) -> dict | list:
    if completed.returncode != 0:
        fail("%s failed with exit %s" % (command, completed.returncode))
    return parse_json(completed, command)


def require_status(
    completed: subprocess.CompletedProcess[str],
    command: str,
    status: int,
    expect_success: bool,
) -> dict:
    payload = parse_json(completed, command)
    if not isinstance(payload, dict):
        fail("%s JSON must be an object" % command)
    if payload.get("status") != status:
        fail("%s expected HTTP %s, got %s" % (command, status, payload.get("status")))
    if expect_success and completed.returncode != 0:
        fail("%s failed with exit %s" % (command, completed.returncode))
    if not expect_success and completed.returncode == 0:
        fail("%s succeeded, expected a non-zero exit" % command)
    return payload


def header(headers: dict, name: str):
    for key, value in headers.items():
        if key.lower() == name.lower():
            return value
    return None


def launch() -> None:
    require_ok(run_cli("launch"), "launch")
    doctor = require_ok(run_cli("doctor"), "doctor")
    if not isinstance(doctor, dict) or doctor.get("ok") is not True:
        fail("doctor did not report ok")


def cleanup() -> None:
    run_cli("cleanup")


def verify_health() -> None:
    health = require_status(run_cli("health"), "health", 200, True)
    body = health.get("body") or {}
    if body.get("status") != "UP":
        fail("health body status is not UP")


def verify_ingest() -> str:
    created = require_status(
        run_cli(
            "ingest",
            "--source",
            "github",
            "--delivery-id",
            "verify-ingest-1",
            "--body",
            '{"action":"opened"}',
        ),
        "ingest create",
        201,
        True,
    )
    event_id = (created.get("body") or {}).get("id")
    if not event_id:
        fail("ingest create did not return an id")

    fetched = require_status(run_cli("get", "--id", event_id), "get created", 200, True)
    if (fetched.get("body") or {}).get("deliveryId") != "verify-ingest-1":
        fail("get after create did not return deliveryId verify-ingest-1")

    duplicate = require_status(
        run_cli(
            "ingest",
            "--source",
            "github",
            "--delivery-id",
            "verify-ingest-1",
            "--body",
            '{"action":"opened"}',
        ),
        "ingest duplicate",
        200,
        True,
    )
    if (duplicate.get("body") or {}).get("id") != event_id:
        fail("duplicate ingest returned a different id")

    require_status(
        run_cli(
            "ingest",
            "--source",
            "GitHub",
            "--delivery-id",
            "verify-bad",
            "--body",
            '{"action":"opened"}',
        ),
        "ingest invalid source",
        400,
        False,
    )
    require_status(
        run_cli(
            "ingest",
            "--source",
            "github",
            "--delivery-id",
            "../escape-probe",
            "--body",
            '{"action":"opened"}',
        ),
        "ingest invalid delivery",
        400,
        False,
    )

    dry_run = require_ok(
        run_cli(
            "ingest",
            "--source",
            "github",
            "--delivery-id",
            "verify-dry",
            "--body",
            '{"action":"opened"}',
            "--dry-run",
        ),
        "ingest dry-run",
    )
    if not isinstance(dry_run, dict) or dry_run.get("dryRun") is not True:
        fail("dry-run did not report dryRun")

    listed = require_status(run_cli("list"), "list after dry-run", 200, True)
    events = listed.get("body") or []
    if any(event.get("deliveryId") == "verify-dry" for event in events):
        fail("dry-run stored deliveryId verify-dry")
    return event_id


def verify_query(created_id: str) -> None:
    seeded = require_status(
        run_cli(
            "ingest",
            "--source",
            "github",
            "--delivery-id",
            "verify-query-1",
            "--body",
            '{"action":"opened"}',
        ),
        "ingest query seed",
        201,
        True,
    )
    query_id = (seeded.get("body") or {}).get("id")
    if not query_id:
        fail("query seed did not return an id")

    listed = require_status(run_cli("list"), "list", 200, True)
    events = listed.get("body") or []
    if not any(event.get("deliveryId") == "verify-query-1" for event in events):
        fail("list did not include verify-query-1")
    if events and events[0].get("id") != query_id:
        fail("list is not newest first")

    filtered = require_status(
        run_cli("list", "--source", "github"),
        "list github",
        200,
        True,
    )
    github_events = filtered.get("body") or []
    if not github_events:
        fail("github filter returned no events")
    if any(event.get("source") != "github" for event in github_events):
        fail("github filter returned another source")

    fetched = require_status(run_cli("get", "--id", query_id), "get query", 200, True)
    if (fetched.get("body") or {}).get("id") != query_id:
        fail("get by id did not return the stored event")
    if created_id == query_id:
        fail("query seed reused the ingest event id")

    require_status(run_cli("get", "--id", MISSING_ID), "get missing", 404, False)


def verify_rate_limit() -> None:
    for index in range(1, 6):
        require_status(
            run_cli(
                "ingest",
                "--source",
                "limitdemo",
                "--delivery-id",
                "lim-%s" % index,
                "--body",
                '{"i":%s}' % index,
            ),
            "ingest lim-%s" % index,
            201,
            True,
        )

    denied = require_status(
        run_cli(
            "ingest",
            "--source",
            "limitdemo",
            "--delivery-id",
            "lim-6",
            "--body",
            '{"i":6}',
        ),
        "ingest lim-6",
        429,
        False,
    )
    retry_after = header(denied.get("headers") or {}, "Retry-After")
    if not retry_after:
        fail("rate-limited ingest did not include Retry-After")

    cleanup()
    launch()
    first = require_status(
        run_cli(
            "ingest",
            "--source",
            "limitdemo",
            "--delivery-id",
            "same",
            "--body",
            '{"n":1}',
        ),
        "ingest same",
        201,
        True,
    )
    retry = require_status(
        run_cli(
            "ingest",
            "--source",
            "limitdemo",
            "--delivery-id",
            "same",
            "--body",
            '{"n":1}',
        ),
        "ingest same retry",
        200,
        True,
    )
    if (retry.get("body") or {}).get("id") != (first.get("body") or {}).get("id"):
        fail("duplicate retry returned a different id")
    require_status(
        run_cli(
            "ingest",
            "--source",
            "limitdemo",
            "--delivery-id",
            "other",
            "--body",
            '{"n":2}',
        ),
        "ingest other",
        201,
        True,
    )


def main() -> None:
    cleanup()
    try:
        launch()
        verify_health()
        created_id = verify_ingest()
        verify_query(created_id)
        verify_rate_limit()
    finally:
        cleanup()
    sys.stdout.write("live verification passed\n")


if __name__ == "__main__":
    main()

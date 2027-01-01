#!/usr/bin/env python3
"""Drive the packaged inbox through every Feature Map journey."""

from __future__ import annotations

import json
import subprocess
import sys
import time
from datetime import datetime
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CLI = [
    sys.executable,
    str(ROOT / ".cursor/skills/verify-webhook-inbox/control-webhook-inbox"),
]
STATE_PATH = ROOT / "artifacts/verify-webhook-inbox/state.json"
MISSING_ID = "00000000-0000-4000-8000-000000000000"
JOURNEYS = (
    "health-up",
    "health-down",
    "ingest-create",
    "ingest-duplicate",
    "ingest-conflict",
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
    "limit-allow",
    "limit-deny",
    "limit-duplicate-free",
)


def fail(message: str) -> None:
    sys.stderr.write(message + "\n")
    raise SystemExit(1)


def announce(journey: str) -> None:
    if journey not in JOURNEYS:
        fail("unknown journey %s" % journey)
    sys.stdout.write("journey %s\n" % journey)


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


def load_state() -> dict:
    if not STATE_PATH.is_file():
        fail("launch did not write state.json")
    return json.loads(STATE_PATH.read_text())


def parse_received_at(value: str) -> datetime:
    return datetime.fromisoformat(value.replace("Z", "+00:00"))


def compose(*args: str) -> None:
    completed = subprocess.run(
        ["docker", "compose", *args],
        cwd=ROOT,
        capture_output=True,
        text=True,
    )
    if completed.returncode != 0:
        fail("docker compose %s failed: %s" % (" ".join(args), completed.stderr.strip()))


def wait_for_mongo() -> None:
    for _ in range(40):
        completed = subprocess.run(
            [
                "docker",
                "compose",
                "exec",
                "-T",
                "mongo",
                "mongosh",
                "--quiet",
                "--eval",
                "db.runCommand({ ping: 1 }).ok",
            ],
            cwd=ROOT,
            capture_output=True,
            text=True,
        )
        if completed.returncode == 0 and "1" in completed.stdout:
            return
        time.sleep(0.5)
    fail("MongoDB did not become reachable")


def launch(run_id: str | None = None) -> dict:
    args = ["launch"]
    if run_id:
        args += ["--run-id", run_id]
    require_ok(run_cli(*args), "launch")
    doctor = require_ok(run_cli("doctor"), "doctor")
    if not isinstance(doctor, dict) or doctor.get("ok") is not True:
        fail("doctor did not report ok")
    return load_state()


def cleanup() -> None:
    run_cli("cleanup")


def verify_health_up() -> None:
    announce("health-up")
    health = require_status(run_cli("health"), "health", 200, True)
    body = health.get("body") or {}
    if body.get("status") != "UP":
        fail("health body status is not UP")


def verify_health_down() -> None:
    announce("health-down")
    # docker compose stop mongo makes GET /health report DOWN.
    compose("stop", "mongo")
    try:
        health = require_status(run_cli("health"), "health down", 503, False)
        body = health.get("body") or {}
        if body.get("status") != "DOWN":
            fail("health body status is not DOWN")
    finally:
        compose("start", "mongo")
        wait_for_mongo()


def verify_ingest() -> str:
    announce("ingest-create")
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

    announce("ingest-duplicate")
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

    announce("ingest-conflict")
    conflict_id = None
    conflict_delivery = None
    for attempt in range(20):
        source = "race%s" % attempt
        delivery_id = "race-%s" % attempt
        raced = require_ok(
            run_cli(
                "ingest-race",
                "--source",
                source,
                "--delivery-id",
                delivery_id,
                "--body",
                '{"action":"race"}',
            ),
            "ingest-race %s" % delivery_id,
        )
        if not isinstance(raced, dict):
            fail("ingest-race JSON must be an object")
        responses = raced.get("responses") or []
        statuses = [item.get("status") for item in responses]
        if 409 in statuses:
            created_race = next(
                (item for item in responses if item.get("status") in (200, 201)),
                None,
            )
            conflict_id = ((created_race or {}).get("body") or {}).get("id")
            conflict_delivery = delivery_id
            break
    if conflict_delivery is None:
        fail("ingest-conflict never returned HTTP 409")
    conflict_source = "race%s" % conflict_delivery.split("-", 1)[1]

    retry = require_status(
        run_cli(
            "ingest",
            "--source",
            conflict_source,
            "--delivery-id",
            conflict_delivery,
            "--body",
            '{"action":"race"}',
        ),
        "ingest conflict retry",
        200,
        True,
    )
    retry_id = (retry.get("body") or {}).get("id")
    if not retry_id:
        fail("conflict retry did not return an id")
    if conflict_id and retry_id != conflict_id:
        fail("conflict retry returned a different id")
    listed = require_status(
        run_cli("list", "--source", conflict_source),
        "list race source",
        200,
        True,
    )
    raced_events = [
        event
        for event in (listed.get("body") or [])
        if event.get("deliveryId") == conflict_delivery
    ]
    if len(raced_events) != 1:
        fail("conflict race stored %s events for %s" % (len(raced_events), conflict_delivery))
    if raced_events[0].get("id") != retry_id:
        fail("conflict retry id does not match the stored event")

    announce("ingest-invalid-source")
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
    announce("ingest-invalid-delivery")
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
    require_status(
        run_cli(
            "ingest",
            "--source",
            "github",
            "--delivery-id",
            "abc\x01def",
            "--body",
            '{"action":"opened"}',
        ),
        "ingest invalid delivery control",
        400,
        False,
    )

    announce("ingest-missing-delivery")
    require_status(
        run_cli(
            "ingest",
            "--source",
            "github",
            "--omit-delivery-id",
            "--body",
            '{"action":"opened"}',
        ),
        "ingest missing delivery id",
        400,
        False,
    )

    announce("ingest-invalid-body")
    require_status(
        run_cli(
            "ingest",
            "--source",
            "github",
            "--delivery-id",
            "array-body",
            "--body",
            "[]",
            "--raw-body",
        ),
        "ingest invalid body",
        400,
        False,
    )

    announce("ingest-dry-run")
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


def verify_query() -> str:
    announce("query-list")
    older = require_status(
        run_cli(
            "ingest",
            "--source",
            "orderdemo",
            "--delivery-id",
            "verify-order-old",
            "--body",
            '{"n":1}',
        ),
        "ingest order old",
        201,
        True,
    )
    older_body = older.get("body") or {}
    older_at = older_body.get("receivedAt")
    if not older_at:
        fail("older order event did not return receivedAt")

    time.sleep(0.02)
    newer = require_status(
        run_cli(
            "ingest",
            "--source",
            "orderdemo",
            "--delivery-id",
            "verify-order-new",
            "--body",
            '{"n":2}',
        ),
        "ingest order new",
        201,
        True,
    )
    newer_body = newer.get("body") or {}
    newer_at = newer_body.get("receivedAt")
    query_id = newer_body.get("id")
    if not query_id or not newer_at:
        fail("newer order event did not return id and receivedAt")
    if parse_received_at(newer_at) <= parse_received_at(older_at):
        fail("order events did not get two timestamps")

    listed = require_status(run_cli("list"), "list", 200, True)
    events = listed.get("body") or []
    delivery_ids = [event.get("deliveryId") for event in events]
    if "verify-order-new" not in delivery_ids or "verify-order-old" not in delivery_ids:
        fail("list did not include both order events")
    if delivery_ids.index("verify-order-new") > delivery_ids.index("verify-order-old"):
        fail("list is not newest first")
    received = [event.get("receivedAt") for event in events]
    if received != sorted(received, reverse=True):
        fail("list receivedAt values are not newest first")

    announce("query-filter")
    filtered = require_status(
        run_cli("list", "--source", "orderdemo"),
        "list orderdemo",
        200,
        True,
    )
    order_events = filtered.get("body") or []
    if not order_events:
        fail("orderdemo filter returned no events")
    if any(event.get("source") != "orderdemo" for event in order_events):
        fail("orderdemo filter returned another source")
    if order_events[0].get("deliveryId") != "verify-order-new":
        fail("filtered list is not newest first")

    announce("query-get")
    fetched = require_status(run_cli("get", "--id", query_id), "get query", 200, True)
    if (fetched.get("body") or {}).get("id") != query_id:
        fail("get by id did not return the stored event")

    announce("query-missing")
    require_status(run_cli("get", "--id", MISSING_ID), "get missing", 404, False)

    announce("query-malformed")
    require_status(run_cli("get", "--id", "not-a-uuid"), "get malformed", 400, False)

    announce("query-invalid-source")
    require_status(run_cli("list", "--source", "GitHub"), "list invalid source", 400, False)
    return query_id


def verify_restart() -> None:
    announce("query-restart")
    created = require_status(
        run_cli(
            "ingest",
            "--source",
            "persistdemo",
            "--delivery-id",
            "persist-1",
            "--body",
            '{"k":1}',
        ),
        "ingest persist",
        201,
        True,
    )
    event_id = (created.get("body") or {}).get("id")
    if not event_id:
        fail("persist ingest did not return an id")
    run_id = load_state().get("runId")
    if not run_id:
        fail("state.json did not record runId")
    cleanup()
    launch(run_id)
    fetched = require_status(run_cli("get", "--id", event_id), "get after restart", 200, True)
    body = fetched.get("body") or {}
    if body.get("id") != event_id or body.get("deliveryId") != "persist-1":
        fail("restart did not return the stored event")


def verify_rate_limit() -> None:
    announce("limit-allow")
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

    announce("limit-deny")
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

    announce("limit-duplicate-free")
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
        verify_health_up()
        verify_ingest()
        verify_query()
        verify_restart()
        verify_rate_limit()
        verify_health_down()
    finally:
        cleanup()
        compose("start", "mongo")
    sys.stdout.write("live verification passed\n")


if __name__ == "__main__":
    main()

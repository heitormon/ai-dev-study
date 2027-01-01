#!/usr/bin/env python3
"""Drive the packaged inbox jar through the study HTTP journeys."""

from __future__ import annotations

import json
import os
import signal
import socket
import subprocess
import sys
import time
import urllib.error
import urllib.request
import uuid
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ARTIFACTS = ROOT / "artifacts" / "prove-inbox"
JAVA = os.environ.get("JAVA_HOME", "")
JAVA_BIN = str(Path(JAVA) / "bin" / "java") if JAVA else "java"


def fail(message: str) -> None:
    sys.stderr.write(message + "\n")
    raise SystemExit(1)


def free_port() -> int:
    with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as sock:
        sock.bind(("127.0.0.1", 0))
        return sock.getsockname()[1]


def request(method: str, url: str, body=None, headers=None):
    data = None
    req_headers = {"Accept": "application/json"}
    if headers:
        req_headers.update(headers)
    if body is not None:
        data = json.dumps(body).encode("utf-8")
        req_headers["Content-Type"] = "application/json"
    req = urllib.request.Request(url, data=data, headers=req_headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=5) as response:
            raw = response.read().decode("utf-8")
            parsed = json.loads(raw) if raw else None
            return response.status, dict(response.headers), parsed
    except urllib.error.HTTPError as error:
        raw = error.read().decode("utf-8")
        try:
            parsed = json.loads(raw) if raw else None
        except json.JSONDecodeError:
            parsed = raw
        return error.code, dict(error.headers), parsed


def find_jar() -> Path:
    jars = [
        path
        for path in (ROOT / "target").glob("inbox-*.jar")
        if not path.name.endswith("-sources.jar")
    ]
    if not jars:
        fail("No packaged jar found. Run ./mvnw -DskipTests package")
    return jars[0]


def wait_health(base: str, expect_up: bool) -> dict:
    deadline = time.time() + 40
    last = None
    while time.time() < deadline:
        try:
            status, _, body = request("GET", base + "/health")
            last = {"status": status, "body": body}
            up = status == 200 and isinstance(body, dict) and body.get("status") == "UP"
            if up == expect_up:
                return last
            if not expect_up and status != 200:
                return last
        except Exception as error:  # noqa: BLE001
            last = {"error": str(error)}
        time.sleep(0.25)
    fail("health wait failed: %s" % last)


def start(database: str, port: int) -> subprocess.Popen:
    ARTIFACTS.mkdir(parents=True, exist_ok=True)
    env = os.environ.copy()
    env["MICRONAUT_SERVER_PORT"] = str(port)
    env["MONGODB_URI"] = "mongodb://127.0.0.1:27017/" + database
    log = (ARTIFACTS / "server.log").open("w")
    process = subprocess.Popen(
        [JAVA_BIN, "-jar", str(find_jar())],
        cwd=str(ROOT),
        env=env,
        stdout=log,
        stderr=subprocess.STDOUT,
        start_new_session=True,
    )
    wait_health("http://127.0.0.1:%s" % port, True)
    return process


def stop(process: subprocess.Popen) -> None:
    if process.poll() is None:
        os.kill(process.pid, signal.SIGTERM)
        try:
            process.wait(timeout=10)
        except subprocess.TimeoutExpired:
            os.kill(process.pid, signal.SIGKILL)


def ingest(base: str, source: str, delivery_id: str, payload: dict):
    return request(
        "POST",
        base + "/webhooks/" + source,
        body=payload,
        headers={"X-Delivery-Id": delivery_id},
    )


def header(headers: dict, name: str):
    for key, value in headers.items():
        if key.lower() == name.lower():
            return value
    return None


def main() -> None:
    ARTIFACTS.mkdir(parents=True, exist_ok=True)
    database = "inbox_prove_" + uuid.uuid4().hex[:10]
    port = free_port()
    base = "http://127.0.0.1:%s" % port
    process = start(database, port)
    evidence = {}
    try:
        health = wait_health(base, True)
        evidence["health"] = health

        status, _, created = ingest(base, "github", "verify-ingest-1", {"action": "opened"})
        if status != 201 or not created or not created.get("id"):
            fail("create expected 201, got %s %s" % (status, created))
        event_id = created["id"]
        status, _, fetched = request("GET", base + "/events/" + event_id)
        if status != 200 or fetched.get("deliveryId") != "verify-ingest-1":
            fail("read back failed: %s %s" % (status, fetched))

        status, _, retry = ingest(base, "github", "verify-ingest-1", {"action": "opened"})
        if status != 200 or retry.get("id") != event_id:
            fail("retry expected 200 and original id, got %s %s" % (status, retry))

        status, _, _ = ingest(base, "GitHub", "verify-bad", {"action": "opened"})
        if status != 400:
            fail("invalid source expected 400, got %s" % status)
        status, _, _ = ingest(base, "github", "../escape-probe", {"action": "opened"})
        if status != 400:
            fail("path traversal probe expected 400, got %s" % status)

        time.sleep(0.01)
        status, _, second = ingest(base, "github", "verify-query-1", {"action": "opened"})
        if status != 201:
            fail("query seed expected 201, got %s" % status)
        status, _, listed = request("GET", base + "/events?source=github")
        if status != 200 or not isinstance(listed, list) or len(listed) < 2:
            fail("list failed: %s %s" % (status, listed))
        if listed[0]["id"] != second["id"]:
            fail("list is not newest first")
        if any(item.get("source") != "github" for item in listed):
            fail("source filter leaked another source")

        status, _, _ = request("GET", base + "/events/00000000-0000-4000-8000-000000000000")
        if status != 404:
            fail("missing event expected 404, got %s" % status)

        race_source = "race" + uuid.uuid4().hex[:8]
        race_id = "same-race"

        def post_race():
            return ingest(base, race_source, race_id, {"action": "race"})

        conflict = None
        for _ in range(20):
            with ThreadPoolExecutor(max_workers=2) as pool:
                results = list(pool.map(lambda _: post_race(), range(2)))
            if any(item[0] == 409 for item in results):
                conflict = results
                break
            race_source = "race" + uuid.uuid4().hex[:8]
        if conflict is None:
            fail("concurrent inserts never returned 409")
        status, _, raced = ingest(base, race_source, race_id, {"action": "race"})
        if status != 200:
            fail("retry after 409 expected 200, got %s" % status)

        for index in range(1, 6):
            status, _, _ = ingest(base, "limitdemo", "lim-%s" % index, {"i": index})
            if status != 201:
                fail("limit allow expected 201, got %s" % status)
        status, headers, _ = ingest(base, "limitdemo", "lim-6", {"i": 6})
        if status != 429 or not header(headers, "Retry-After"):
            fail("limit deny expected 429 with Retry-After, got %s" % status)

        evidence["created"] = created
        evidence["listed"] = listed
        (ARTIFACTS / "proof.json").write_text(json.dumps(evidence, indent=2) + "\n")
    finally:
        stop(process)

    restarted = start(database, port)
    try:
        status, _, fetched = request("GET", base + "/events/" + event_id)
        if status != 200 or fetched.get("id") != event_id:
            fail("restart did not return the stored event")
    finally:
        stop(restarted)

    down_port = free_port()
    env = os.environ.copy()
    env["MICRONAUT_SERVER_PORT"] = str(down_port)
    env["MONGODB_URI"] = "mongodb://127.0.0.1:1/inbox_down"
    log = (ARTIFACTS / "health-down.log").open("w")
    down = subprocess.Popen(
        [JAVA_BIN, "-jar", str(find_jar())],
        cwd=str(ROOT),
        env=env,
        stdout=log,
        stderr=subprocess.STDOUT,
        start_new_session=True,
    )
    try:
        deadline = time.time() + 40
        saw_not_up = False
        while time.time() < deadline:
            if down.poll() is not None:
                saw_not_up = True
                break
            try:
                status, _, body = request("GET", "http://127.0.0.1:%s/health" % down_port)
                up = status == 200 and isinstance(body, dict) and body.get("status") == "UP"
                if not up:
                    saw_not_up = True
                    break
            except Exception:
                pass
            time.sleep(0.25)
        if not saw_not_up:
            fail("health stayed UP while MongoDB was unreachable")
    finally:
        stop(down)

    sys.stdout.write("live verification passed\n")


if __name__ == "__main__":
    main()

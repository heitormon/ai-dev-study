#!/usr/bin/env python3
"""Install and start JDK 25, Docker, and MongoDB for pstack verification.

The command is idempotent. It prints one JSON object on stdout.
A second run leaves JDK 25, the Docker daemon, and MongoDB in the same ready state.
"""

from __future__ import annotations

import argparse
import json
import os
import re
import shutil
import socket
import subprocess
import sys
import time
from pathlib import Path

PSTACK = Path(__file__).resolve().parents[1]
SDKMAN_JAVA = Path.home() / ".sdkman/candidates/java/25.0.5.0+8-zulu"
JVM_ROOT = Path("/usr/lib/jvm")
DOCKER_SOCK = Path("/var/run/docker.sock")
DOCKERD_LOG = Path("/tmp/pstack-dockerd.log")
MONGO_HOST = "127.0.0.1"
MONGO_PORT = 27017


def fail(message: str, hint: str) -> None:
    sys.stderr.write(message + "\n" + hint + "\n")
    raise SystemExit(1)


def run(
    command: list[str],
    *,
    check: bool = True,
    env: dict[str, str] | None = None,
    cwd: Path | None = None,
) -> subprocess.CompletedProcess[str]:
    completed = subprocess.run(
        command,
        cwd=cwd,
        env=env,
        capture_output=True,
        text=True,
    )
    if check and completed.returncode != 0:
        detail = (completed.stderr or completed.stdout).strip()
        fail("%s failed" % " ".join(command), detail or "command exited %s" % completed.returncode)
    return completed


def sudo(command: list[str], *, check: bool = True) -> subprocess.CompletedProcess[str]:
    if os.geteuid() == 0:
        return run(command, check=check)
    if shutil.which("sudo") is None:
        fail("sudo is required to install or start the verification environment.", "Install JDK 25, Docker, and MongoDB, then rerun.")
    probe = run(["sudo", "-n", "true"], check=False)
    if probe.returncode != 0:
        fail("sudo needs a password, so this command cannot install packages.", "Install JDK 25, Docker, and MongoDB, then rerun.")
    return run(["sudo", "-n", *command], check=check)


def java_version(java_bin: Path) -> str | None:
    if not java_bin.is_file():
        return None
    completed = run([str(java_bin), "-version"], check=False)
    text = (completed.stderr or completed.stdout).strip()
    match = re.search(r'version "([^"]+)"', text)
    return match.group(1) if match else None


def java_major(version: str | None) -> int | None:
    if not version:
        return None
    head = version.split(".", 1)[0]
    return int(head) if head.isdigit() else None


def jdk25_home() -> Path | None:
    candidates: list[Path] = []
    env_home = os.environ.get("JAVA_HOME")
    if env_home:
        candidates.append(Path(env_home))
    candidates.append(SDKMAN_JAVA)
    if JVM_ROOT.is_dir():
        candidates.extend(sorted(JVM_ROOT.glob("java-25-openjdk-*")))
    which_java = shutil.which("java")
    if which_java:
        resolved = Path(which_java).resolve()
        if resolved.parent.name == "bin":
            candidates.append(resolved.parent.parent)
    seen: set[Path] = set()
    for home in candidates:
        home = home.resolve() if home.exists() else home
        if home in seen:
            continue
        seen.add(home)
        version = java_version(home / "bin" / "java")
        if java_major(version) == 25:
            return home
    return None


def apt_available() -> bool:
    return shutil.which("apt-get") is not None


def install_packages(packages: tuple[str, ...]) -> None:
    if not apt_available():
        fail(
            "JDK 25 or Docker is missing, and apt-get is not available.",
            "Install JDK 25 and Docker, then rerun: python3 scripts/bring-up-verify-env.py",
        )
    env = os.environ.copy()
    env["DEBIAN_FRONTEND"] = "noninteractive"
    prefix = [] if os.geteuid() == 0 else ["sudo", "-n"]
    if prefix:
        probe = run(["sudo", "-n", "true"], check=False)
        if probe.returncode != 0:
            fail("sudo needs a password, so this command cannot install packages.", "Install JDK 25, Docker, and MongoDB, then rerun.")
    update = subprocess.run(prefix + ["apt-get", "update", "-qq"], env=env, capture_output=True, text=True)
    if update.returncode != 0:
        detail = (update.stderr or update.stdout).strip()
        fail("apt-get update failed", detail or "apt-get exited %s" % update.returncode)
    completed = subprocess.run(
        prefix + ["apt-get", "install", "-y", *packages],
        env=env,
        capture_output=True,
        text=True,
    )
    if completed.returncode != 0:
        detail = (completed.stderr or completed.stdout).strip()
        fail("apt-get install failed", detail or "apt-get exited %s" % completed.returncode)


def ensure_jdk25() -> tuple[Path, str]:
    home = jdk25_home()
    if home is None:
        install_packages(("openjdk-25-jdk-headless",))
        home = jdk25_home()
    if home is None:
        fail("JDK 25 is still missing after install.", "Set JAVA_HOME to a JDK 25 install and rerun.")
    version = java_version(home / "bin" / "java")
    if java_major(version) != 25 or version is None:
        fail("JDK 25 did not start from %s." % home, "Check the JDK install and rerun.")
    os.environ["JAVA_HOME"] = str(home)
    os.environ["PATH"] = str(home / "bin") + os.pathsep + os.environ.get("PATH", "")
    return home, version


def docker_client() -> list[str]:
    if shutil.which("docker") is None:
        return []
    if run(["docker", "info"], check=False).returncode == 0:
        return ["docker"]
    if sudo(["docker", "info"], check=False).returncode == 0:
        return ["sudo", "-n", "docker"] if os.geteuid() != 0 else ["docker"]
    return []


def systemd_running() -> bool:
    if shutil.which("systemctl") is None:
        return False
    completed = run(["systemctl", "is-system-running"], check=False)
    return completed.stdout.strip() in {"running", "degraded"}


def start_dockerd() -> None:
    if systemd_running():
        sudo(["systemctl", "start", "docker"], check=False)
        if docker_client():
            return
    if shutil.which("dockerd") is None:
        fail("dockerd is not installed.", "Install Docker and rerun: python3 scripts/bring-up-verify-env.py")
    DOCKERD_LOG.write_text("", encoding="utf-8")
    log = DOCKERD_LOG.open("a", encoding="utf-8")
    subprocess.Popen(
        ["sudo", "-n", "dockerd", "--host=unix:///var/run/docker.sock"] if os.geteuid() != 0 else ["dockerd", "--host=unix:///var/run/docker.sock"],
        stdout=log,
        stderr=subprocess.STDOUT,
        start_new_session=True,
    )
    deadline = time.time() + 30
    while time.time() < deadline:
        if DOCKER_SOCK.exists() and docker_client():
            return
        time.sleep(0.5)
    fail("Docker daemon did not start.", "Read %s and rerun." % DOCKERD_LOG)


def grant_docker_access() -> None:
    user = os.environ.get("SUDO_USER") or os.environ.get("USER") or ""
    if user and user != "root":
        sudo(["usermod", "-aG", "docker", user], check=False)
    if DOCKER_SOCK.exists():
        sudo(["chmod", "666", str(DOCKER_SOCK)], check=False)


def ensure_docker() -> None:
    missing = []
    if shutil.which("docker") is None:
        missing.append("docker.io")
    compose = run(["docker", "compose", "version"], check=False) if shutil.which("docker") else None
    if compose is None or compose.returncode != 0:
        missing.append("docker-compose-v2")
    if shutil.which("iptables") is None:
        missing.append("iptables")
    if missing:
        install_packages(tuple(dict.fromkeys([*missing, "docker.io", "docker-compose-v2", "iptables"])))
    if not docker_client():
        start_dockerd()
    grant_docker_access()
    if run(["docker", "info"], check=False).returncode != 0:
        fail(
            "Docker is installed, but this user cannot talk to the daemon.",
            "Read %s, then rerun: python3 scripts/bring-up-verify-env.py" % DOCKERD_LOG,
        )
    if run(["docker", "compose", "version"], check=False).returncode != 0:
        fail("docker compose is missing.", "Install docker-compose-v2 and rerun.")


def mongo_ping() -> bool:
    completed = run(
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
        check=False,
        cwd=PSTACK,
    )
    if completed.returncode == 0 and "1" in completed.stdout:
        return True
    try:
        with socket.create_connection((MONGO_HOST, MONGO_PORT), timeout=1.0):
            return True
    except OSError:
        return False


def ensure_mongo() -> None:
    run(["docker", "compose", "up", "-d"], cwd=PSTACK)
    deadline = time.time() + 120
    while time.time() < deadline:
        if mongo_ping():
            return
        time.sleep(0.5)
    logs = run(["docker", "compose", "logs"], check=False, cwd=PSTACK)
    fail("MongoDB did not become reachable on %s:%s." % (MONGO_HOST, MONGO_PORT), logs.stdout.strip() or "docker compose logs was empty")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--export",
        action="store_true",
        help="Print shell exports for JAVA_HOME and PATH instead of JSON.",
    )
    args = parser.parse_args()
    java_home, version = ensure_jdk25()
    ensure_docker()
    ensure_mongo()
    if args.export:
        sys.stdout.write("export JAVA_HOME=%s\n" % java_home)
        sys.stdout.write("export PATH=%s/bin:$PATH\n" % java_home)
        return
    payload = {
        "ok": True,
        "javaHome": str(java_home),
        "javaVersion": version,
        "docker": True,
        "mongo": {"host": MONGO_HOST, "port": MONGO_PORT, "ping": True},
    }
    json.dump(payload, sys.stdout, indent=2)
    sys.stdout.write("\n")


if __name__ == "__main__":
    main()

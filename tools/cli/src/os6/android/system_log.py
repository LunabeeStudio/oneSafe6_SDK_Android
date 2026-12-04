import os
import signal
import subprocess
import time
from collections.abc import Callable, Iterator
from pathlib import Path
from typing import BinaryIO

from os6.android.system_adb import adb_path

RUN_DIR = Path(__file__).resolve().parents[3] / ".run"
LOG_FILE = RUN_DIR / "android.log"
PID_FILE = RUN_DIR / "logcat.pid"
FOLLOW_POLL_SECONDS = 0.2


def start_capture(serial: str, app_pid: int) -> None:
    """Stop any previous capture, then log the app to LOG_FILE in a process that outlives us."""
    stop_capture()
    RUN_DIR.mkdir(exist_ok=True)
    LOG_FILE.unlink(missing_ok=True)
    with LOG_FILE.open("wb") as log:
        process = subprocess.Popen(
            [adb_path(), "-s", serial, "logcat", f"--pid={app_pid}"],
            stdin=subprocess.DEVNULL,
            stdout=log,
            stderr=subprocess.DEVNULL,
            start_new_session=True,
        )
    PID_FILE.write_text(str(process.pid))


def stop_capture() -> None:
    if not PID_FILE.exists():
        return
    pid = int(PID_FILE.read_text().strip() or 0)
    PID_FILE.unlink()
    if _is_logcat(pid):
        os.kill(pid, signal.SIGTERM)


def has_log() -> bool:
    return LOG_FILE.exists()


def follow_log(should_stop: Callable[[], bool]) -> Iterator[str]:
    """Follow LOG_FILE, reopening it from the top when a new capture replaces it."""
    pending = b""
    log = LOG_FILE.open("rb")
    try:
        while not should_stop():
            chunk = log.readline()
            pending += chunk
            if pending.endswith(b"\n"):
                yield pending.decode(errors="replace").rstrip("\r\n")
                pending = b""
            elif chunk:
                continue
            elif _is_replaced(log):
                log.close()
                log = LOG_FILE.open("rb")
                pending = b""
            else:
                time.sleep(FOLLOW_POLL_SECONDS)
    finally:
        log.close()


def _is_replaced(log: BinaryIO) -> bool:
    try:
        current = LOG_FILE.stat()
    except FileNotFoundError:
        return False
    opened = os.fstat(log.fileno())
    return (current.st_dev, current.st_ino) != (opened.st_dev, opened.st_ino)


def _is_logcat(pid: int) -> bool:
    if pid <= 0:
        return False
    command = subprocess.run(
        ["ps", "-p", str(pid), "-o", "command="], capture_output=True, text=True, check=False
    ).stdout
    return "logcat" in command

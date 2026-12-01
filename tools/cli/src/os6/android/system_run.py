import os
import subprocess
from collections.abc import Callable
from pathlib import Path

from os6.android import core, system_adb, system_log
from os6.android.core import Os6Error

REPO_ROOT = system_adb.REPO_ROOT
INSTALL_TASK = ":app:installDevBetaDebug"

OnLine = Callable[[str], None]


def run_app(serial: str, clear_app: bool, on_line: OnLine) -> None:
    on_line(f"os6: installing on {serial}")
    exit_code = stream(
        ["./gradlew", INSTALL_TASK],
        cwd=REPO_ROOT,
        env={**os.environ, "ANDROID_SERIAL": serial},
        on_line=on_line,
    )
    if exit_code != 0:
        raise Os6Error(f"install failed on {serial}")
    if clear_app:
        on_line(f"os6: clearing app data on {serial}")
        system_adb.clear_app_data(serial)
    on_line(f"os6: starting app on {serial}")
    for line in system_adb.launch_app(serial).splitlines():
        on_line(line)
    _capture(serial, system_adb.wait_for_app_pid(serial), on_line)


def show_logs(serial: str, on_line: OnLine) -> bool:
    pid = system_adb.app_pid(serial)
    if pid is None:
        on_line(core.app_not_running_message(serial))
        return False
    _capture(serial, pid, on_line)
    return True


def stop_app(serial: str) -> None:
    try:
        system_adb.force_stop(serial)
    finally:
        system_log.stop_capture()


def clear_app(serial: str) -> None:
    try:
        system_adb.clear_app_data(serial)
    finally:
        system_log.stop_capture()


def stream(command: list[str], cwd: Path, env: dict[str, str], on_line: OnLine) -> int:
    with subprocess.Popen(
        command,
        cwd=cwd,
        env=env,
        stdin=subprocess.DEVNULL,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        text=True,
        errors="replace",
    ) as process:
        assert process.stdout is not None
        for line in process.stdout:
            on_line(line.rstrip("\n"))
        return process.wait()


def _capture(serial: str, pid: int, on_line: OnLine) -> None:
    system_log.start_capture(serial, pid)
    on_line(f"os6: logging to {system_log.LOG_FILE}")

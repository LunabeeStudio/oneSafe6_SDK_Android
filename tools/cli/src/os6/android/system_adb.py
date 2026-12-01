import os
import shutil
import subprocess
import time
from pathlib import Path

from os6.android import core
from os6.android.core import Device, Os6Error

PID_ATTEMPTS = 20
PID_RETRY_SECONDS = 0.5
REPO_ROOT = Path(__file__).resolve().parents[5]
LOCAL_PROPERTIES = REPO_ROOT / "oneSafe6_Android/local.properties"


def sdk_roots() -> list[Path]:
    """Android SDK candidates, best first: the two env vars, local.properties, the macOS default."""
    roots = [
        Path(value)
        for name in ("ANDROID_HOME", "ANDROID_SDK_ROOT")
        if (value := os.environ.get(name))
    ]
    if LOCAL_PROPERTIES.is_file() and (
        sdk_dir := core.parse_sdk_dir(LOCAL_PROPERTIES.read_text(errors="replace"))
    ):
        roots.append(Path(sdk_dir))
    roots.append(Path.home() / "Library/Android/sdk")
    return roots


def sdk_dir() -> Path | None:
    return next((root for root in sdk_roots() if root.is_dir()), None)


def sdk_tool(relative_path: str) -> str | None:
    return next(
        (
            str(root / relative_path)
            for root in sdk_roots()
            if os.access(root / relative_path, os.X_OK)
        ),
        None,
    )


def find_adb() -> str | None:
    return sdk_tool("platform-tools/adb") or shutil.which("adb")


def adb_path() -> str:
    path = find_adb()
    if path is None:
        raise Os6Error("adb not found, set ANDROID_HOME")
    return path


def adb(
    *args: str, serial: str | None = None, stdin: str | None = None
) -> subprocess.CompletedProcess[str]:
    command = [adb_path(), *(["-s", serial] if serial else []), *args]
    return subprocess.run(command, capture_output=True, text=True, check=False, input=stdin)


def list_devices() -> list[Device]:
    return core.parse_devices(adb("devices", "-l").stdout)


def list_avds() -> list[str]:
    emulator = sdk_tool("emulator/emulator")
    if emulator is None:
        return []
    result = subprocess.run([emulator, "-list-avds"], capture_output=True, text=True, check=False)
    return result.stdout.split()


def launch_app(serial: str) -> str:
    component = f"{core.APP_ID}/{core.LAUNCH_ACTIVITY}"
    result = adb("shell", "am", "start", "-n", component, "--activity-clear-top", serial=serial)
    if result.returncode != 0:
        raise Os6Error(f"launch failed on {serial}")
    return result.stdout


def clear_app_data(serial: str) -> None:
    if adb("shell", "pm", "clear", core.APP_ID, serial=serial).returncode != 0:
        raise Os6Error(f"clearing app data failed on {serial}")


def is_installed(serial: str) -> bool:
    return adb("shell", "pm", "path", core.APP_ID, serial=serial).stdout.startswith("package:")


def app_pid(serial: str) -> int | None:
    pids = adb("shell", "pidof", core.MAIN_PROCESS, serial=serial).stdout.split()
    return int(pids[0]) if pids else None


def wait_for_app_pid(serial: str) -> int:
    for _ in range(PID_ATTEMPTS):
        pid = app_pid(serial)
        if pid is not None:
            return pid
        time.sleep(PID_RETRY_SECONDS)
    raise Os6Error(f"{core.APP_ID} did not start on {serial}")


def force_stop(serial: str) -> None:
    if adb("shell", "am", "force-stop", core.APP_ID, serial=serial).returncode != 0:
        raise Os6Error(f"stop failed on {serial}")


def device_clock(serial: str) -> str | None:
    return core.parse_device_clock(adb("shell", "date", "+%s.%N", serial=serial).stdout)


def fire_deeplink(serial: str, uri: str) -> bool:
    """Send the VIEW intent through shell stdin: adbd logs argv, a URI may carry a password."""
    script = f"am start -a android.intent.action.VIEW -d '{uri}' >/dev/null 2>&1; exit $?\n"
    return adb("shell", serial=serial, stdin=script).returncode == 0


def dev_action_log(serial: str, since: str) -> str:
    return adb("logcat", "-d", "-v", "raw", "-s", core.LOG_TAG, "-T", since, serial=serial).stdout

import os
import shutil
import subprocess

from os6.android import system_adb
from os6.doctor import core
from os6.doctor.core import Check, Output

ANDROID_CONFIG = system_adb.REPO_ROOT / "buildSrc/src/main/kotlin/AndroidConfig.kt"


def run_checks() -> list[Check]:
    return [
        core.tool_check("git", _run(["git", "--version"]), "brew install git", "git version "),
        core.jdk_check(_run(["javac", "-version"])),
        _sdk(),
        _adb(),
        _gradlew(),
        core.tool_check("uv", _run(["uv", "--version"]), "brew install uv"),
    ]


def _sdk() -> Check:
    sdk = system_adb.sdk_dir()
    platforms = [path.name for path in (sdk / "platforms").glob("*")] if sdk else []
    try:
        level = core.compile_sdk(ANDROID_CONFIG.read_text(errors="replace"))
    except OSError:
        level = None
    return core.sdk_check(str(sdk) if sdk else None, level, platforms)


def _adb() -> Check:
    path = system_adb.find_adb()
    if path is None:
        return Check("adb", False, "not found", "brew install --cask android-platform-tools")
    return Check("adb", True, path)


def _gradlew() -> Check:
    gradlew = system_adb.REPO_ROOT / "gradlew"
    if os.access(gradlew, os.X_OK):
        return Check("gradlew", True, "present")
    return Check("gradlew", False, "missing or not executable at the repo root", "chmod +x gradlew")


def _run(command: list[str]) -> Output | None:
    if shutil.which(command[0]) is None:
        return None
    result = subprocess.run(command, capture_output=True, text=True, check=False)
    return Output(result.returncode, (result.stdout + result.stderr).strip())

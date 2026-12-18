import re
from collections.abc import Sequence
from dataclasses import dataclass

REQUIRED_JDK = 21
SDK_FIX = "brew install --cask android-commandlinetools, or set ANDROID_HOME"

_COMPILE_SDK = re.compile(r"const val CompileSdk: Int = (\d+)")
_JAVAC_VERSION = re.compile(r"javac (\d+)(?:\.(\d+))?")


@dataclass(frozen=True)
class Check:
    name: str
    ok: bool
    detail: str
    fix: str = ""


@dataclass(frozen=True)
class Output:
    exit_code: int
    text: str


def javac_major(version_output: str) -> int | None:
    """Major version of `javac -version` output; the legacy `1.8` scheme reads as 8."""
    match = _JAVAC_VERSION.search(version_output)
    if match is None:
        return None
    major = int(match.group(1))
    return int(match.group(2) or 0) if major == 1 else major


def compile_sdk(android_config: str) -> int | None:
    """CompileSdk declared in buildSrc's AndroidConfig.kt, None when absent."""
    match = _COMPILE_SDK.search(android_config)
    return int(match.group(1)) if match else None


def sdk_check(sdk: str | None, compile_sdk_level: int | None, platforms: Sequence[str]) -> Check:
    """`platforms` are the entries of `<sdk>/platforms`; x.0 installs as `android-37.0`."""
    name = "android sdk"
    if sdk is None:
        return Check(name, False, "not found", SDK_FIX)
    if compile_sdk_level is None:
        return Check(name, False, "CompileSdk not found in AndroidConfig.kt")
    accepted = {f"android-{compile_sdk_level}", f"android-{compile_sdk_level}.0"}
    if accepted.isdisjoint(platforms):
        return Check(
            name,
            False,
            f"{sdk}: platform android-{compile_sdk_level} missing",
            f'sdkmanager "platforms;android-{compile_sdk_level}"',
        )
    return Check(name, True, sdk)


def tool_check(name: str, output: Output | None, fix: str, prefix: str = "") -> Check:
    """`output` is that of `<name> --version`, None when the tool is not on PATH."""
    if output is None:
        return Check(name, False, "not found", fix)
    if output.exit_code != 0:
        return Check(name, False, f"--version exited {output.exit_code}", fix)
    return Check(name, True, output.text.removeprefix(prefix))


def jdk_check(javac_output: Output | None) -> Check:
    """`javac` is what tells a JDK from a runtime-only install."""
    name = f"jdk {REQUIRED_JDK}"
    fix = f"brew install --cask temurin@{REQUIRED_JDK}"
    if javac_output is None:
        return Check(name, False, "javac not on PATH", fix)
    if javac_output.exit_code != 0:
        return Check(name, False, f"javac -version exited {javac_output.exit_code}", fix)
    major = javac_major(javac_output.text)
    if major == REQUIRED_JDK:
        return Check(name, True, javac_output.text.splitlines()[0])
    return Check(name, False, f"found JDK {major or 'unknown'}, need {REQUIRED_JDK}", fix)


def format_row(check: Check) -> str:
    if check.ok:
        return f"✓ {check.name:<12} {check.detail}"
    row = f"✗ {check.name:<12} {check.detail}"
    return f"{row} — {check.fix}" if check.fix else row


def report(checks: Sequence[Check]) -> list[str]:
    return [format_row(check) for check in checks]


def exit_code(checks: Sequence[Check]) -> int:
    return 0 if all(check.ok for check in checks) else 1

import time
from collections.abc import Callable

from os6.android import core, system_adb
from os6.android.core import ActionRequest, CatalogAction, Os6Error

POLL_SECONDS = 0.5

Emit = Callable[[str], None]


def run_action(
    serials: tuple[str, ...], request: ActionRequest, timeout: int, emit: Emit, warn: Emit
) -> list[str]:
    """Fire the action on every device first so they run in parallel, then collect the results.

    Returns the serials where it failed or timed out.
    """
    uri = core.action_uri(request)
    failed: list[str] = []
    fired: list[tuple[str, str]] = []
    for serial in serials:
        since = _fire(serial, request, uri, warn)
        if since is None:
            failed.append(serial)
        else:
            fired.append((serial, since))
    fired_at = time.monotonic()
    for serial, since in fired:
        result = _await_result(serial, since, request, uri, fired_at, timeout, warn)
        if result is None:
            failed.append(serial)
            continue
        for line in result:
            emit(core.prefixed(serial, line, len(serials) > 1))
        if not core.is_success(result):
            failed.append(serial)
    return failed


def fetch_catalog(serial: str, timeout: int, warn: Emit) -> list[CatalogAction]:
    """Run `list` on one device and parse its catalog; any failure raises Os6Error."""
    request = ActionRequest(core.LIST_ACTION, ())
    uri = core.action_uri(request)
    notices: list[str] = []
    announce = core.request_echo(serial, core.LIST_ACTION)

    def collect(line: str) -> None:
        if line != announce:
            notices.append(line)

    since = _fire(serial, request, uri, collect)
    result = (
        None
        if since is None
        else _await_result(serial, since, request, uri, time.monotonic(), timeout, collect)
    )
    if result is None or not core.is_success(result):
        forwarded = notices[:-1] if result is None else notices
        for notice in forwarded:
            warn(notice)
        raise Os6Error(notices[-1] if result is None else f"{serial}: {result[-1]}")
    for notice in notices:
        warn(notice)
    return core.parse_catalog(result)


def _fire(serial: str, request: ActionRequest, uri: str, warn: Emit) -> str | None:
    if not system_adb.is_installed(serial):
        warn(f"{serial}: {core.APP_ID} is not installed")
        return None
    since = system_adb.device_clock(serial)
    if since is None:
        warn(f"{serial}: cannot read the device clock")
        return None
    warn(core.request_echo(serial, request.action_id))
    if not system_adb.fire_deeplink(serial, uri):
        warn(f"{serial}: am start failed")
        return None
    return since


def _await_result(
    serial: str,
    since: str,
    request: ActionRequest,
    uri: str,
    fired_at: float,
    timeout: int,
    warn: Emit,
) -> list[str] | None:
    resent = False
    while True:
        output = system_adb.dev_action_log(serial, since)
        if (result := core.extract_result(output, request.action_id)) is not None:
            return result
        elapsed = time.monotonic() - fired_at
        if elapsed >= timeout:
            warn(f"{serial}: no {core.LOG_TAG} result for {request.action_id} within {timeout}s")
            return None
        # An intent racing a dying process (right after an install) is dropped: re-send once
        # when the app process is gone and never logged RECEIVED, so a slow app never runs twice.
        if (
            not resent
            and elapsed >= core.RESEND_AFTER_SECONDS
            and not core.was_received(output, request.action_id)
            and system_adb.app_pid(serial) is None
        ):
            warn(f"{serial}: deeplink not picked up after {core.RESEND_AFTER_SECONDS}s, re-sending")
            system_adb.fire_deeplink(serial, uri)
            resent = True
        time.sleep(POLL_SECONDS)

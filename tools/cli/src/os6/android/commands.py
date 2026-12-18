import sys
from collections.abc import Callable
from typing import Annotated, NoReturn

import typer

from os6.android import core, system_action, system_adb, system_log, system_run
from os6.android.core import Chosen, Os6Error, Prompt

app = typer.Typer()

DeviceOption = Annotated[
    str | None, typer.Option("--device", help="Serial of a device in adb state `device`.")
]
DevicesOption = Annotated[
    list[str] | None,
    typer.Option(
        "--device",
        help="Serial of a device in adb state `device`; repeat or comma-separate. Default: all.",
    ),
]


@app.command()
def android(
    device: DeviceOption = None,
    clear_app: Annotated[
        bool, typer.Option("--clear-app", help="Wipe the app data before launching.")
    ] = False,
) -> None:
    """Build, install and start the devBetaDebug app on one device."""
    _guarded(lambda: system_run.run_app(_resolve_serial(device), clear_app, _echo_err))


@app.command()
def devices() -> None:
    """List the serials --device accepts, one `<serial><TAB><model>` line each."""
    for found in core.ready_devices(_guarded(system_adb.list_devices)):
        typer.echo(core.format_devices_line(found))


@app.command()
def logs() -> None:
    """Follow the log of the last run until Ctrl-C."""
    if not system_log.has_log():
        _fail(core.NO_LOG_MESSAGE)
    try:
        for line in system_log.follow_log(lambda: False):
            typer.echo(line)
    except KeyboardInterrupt:
        pass


@app.command()
def stop(device: DeviceOption = None) -> None:
    """Force-stop the app on one device and stop the log capture."""
    _guarded(lambda: system_run.stop_app(_resolve_serial(device)))


@app.command()
def clear(device: DeviceOption = None) -> None:
    """Wipe the app data on one device (the app is killed) and stop the log capture."""
    serial = _guarded(lambda: _resolve_serial(device))
    _guarded(lambda: system_run.clear_app(serial))
    _echo_err(f"os6: {core.cleared_message(serial)}")


@app.command()
def action(
    words: Annotated[
        list[str] | None, typer.Argument(metavar="[ID] [KEY=VALUE]...", help="Action id, params.")
    ] = None,
    device: DevicesOption = None,
    list_catalog: Annotated[
        bool, typer.Option("--list", help="Print the action catalog (the `list` action).")
    ] = False,
    timeout: Annotated[
        int, typer.Option("--timeout", min=1, help="Seconds to wait for each device result.")
    ] = core.DEFAULT_TIMEOUT_SECONDS,
) -> None:
    """Run one dev action through the onesafedev:// deeplink and print its logcat result."""
    _guarded(lambda: _run_action(words or [], device or [], list_catalog, timeout))


def _run_action(words: list[str], wanted: list[str], list_catalog: bool, timeout: int) -> None:
    request = core.parse_action_words(words, list_catalog)
    targets = core.select_targets(system_adb.list_devices(), wanted, system_adb.list_avds)
    if isinstance(targets, core.Refused):
        raise Os6Error(targets.message)
    failed = system_action.run_action(
        targets.serials, request, timeout, typer.echo, lambda line: _echo_err(f"os6: {line}")
    )
    if failed:
        raise Os6Error(f"{request.action_id} failed on: {' '.join(failed)}")


def _resolve_serial(wanted: str | None) -> str:
    selection = core.select_device(
        system_adb.list_devices(), wanted, sys.stdin.isatty(), system_adb.list_avds
    )
    if isinstance(selection, Prompt):
        selection = _ask(selection)
    if isinstance(selection, Chosen):
        return selection.serial
    raise Os6Error(selection.message)


def _ask(prompt: Prompt) -> core.Chosen | core.Refused:
    for line in core.menu_lines(prompt.devices):
        _echo_err(line)
    answer = typer.prompt("device number", err=True, default="", show_default=False)
    return core.choose_by_number(prompt.devices, answer)


def _guarded[T](action_to_run: Callable[[], T]) -> T:
    try:
        return action_to_run()
    except Os6Error as error:
        _fail(str(error))


def _fail(message: str) -> NoReturn:
    for line in message.splitlines():
        _echo_err(line if line.startswith(" ") else f"os6: {line}")
    raise typer.Exit(code=1)


def _echo_err(line: str) -> None:
    typer.echo(line, err=True)

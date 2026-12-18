import os
import sys

import typer

from os6.android import commands as android_commands
from os6.doctor import commands as doctor_commands

NO_TUI_ENV = "OS6_NO_TUI"

app = typer.Typer(help="oneSafe 6 dev CLI. Run without arguments in a terminal for the dashboard.")
app.add_typer(android_commands.app)
app.add_typer(doctor_commands.app)


@app.callback(invoke_without_command=True)
def main(context: typer.Context) -> None:
    if context.invoked_subcommand is not None:
        return
    if _can_open_dashboard():
        _open_dashboard()
    else:
        typer.echo(context.get_help())


def _can_open_dashboard() -> bool:
    return sys.stdin.isatty() and sys.stdout.isatty() and not os.environ.get(NO_TUI_ENV)


def _open_dashboard() -> None:
    from os6 import tui

    tui.run()

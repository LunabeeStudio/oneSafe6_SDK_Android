from typer.testing import CliRunner

from os6.android import commands, system_run
from os6.android.core import Os6Error


def test_clear_command_reports_the_cleared_serial(monkeypatch):
    cleared = []
    monkeypatch.setattr(commands, "_resolve_serial", lambda wanted: wanted)
    monkeypatch.setattr(system_run, "clear_app", cleared.append)

    result = CliRunner().invoke(commands.app, ["clear", "--device", "emu"])

    assert result.exit_code == 0
    assert "os6: cleared app data on emu" in result.output
    assert cleared == ["emu"]


def test_clear_command_fails_when_the_app_is_not_installed(monkeypatch):
    def failing(serial):
        raise Os6Error(f"clearing app data failed on {serial}")

    monkeypatch.setattr(commands, "_resolve_serial", lambda wanted: wanted)
    monkeypatch.setattr(system_run, "clear_app", failing)

    result = CliRunner().invoke(commands.app, ["clear", "--device", "emu"])

    assert result.exit_code == 1
    assert "os6: clearing app data failed on emu" in result.output
    assert "cleared app data on" not in result.output

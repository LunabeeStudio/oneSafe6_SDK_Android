import pytest

from os6.android import system_adb, system_run
from os6.android.core import Os6Error


def test_clear_app_clears_then_stops_the_capture(monkeypatch):
    calls = []
    monkeypatch.setattr(
        system_adb, "clear_app_data", lambda serial: calls.append(("clear", serial))
    )
    monkeypatch.setattr(system_run.system_log, "stop_capture", lambda: calls.append(("capture",)))

    system_run.clear_app("emu")

    assert calls == [("clear", "emu"), ("capture",)]


def test_clear_app_stops_the_capture_even_when_the_clear_fails(monkeypatch):
    stopped = []

    def failing(serial):
        raise Os6Error(f"clearing app data failed on {serial}")

    monkeypatch.setattr(system_adb, "clear_app_data", failing)
    monkeypatch.setattr(system_run.system_log, "stop_capture", lambda: stopped.append(True))

    with pytest.raises(Os6Error, match="failed on emu"):
        system_run.clear_app("emu")

    assert stopped == [True]

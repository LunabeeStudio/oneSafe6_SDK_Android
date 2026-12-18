import pytest

from os6.android import system_action, system_adb
from os6.android.core import Os6Error

SERIAL = "emulator-5554"
RESEND = f"{SERIAL}: deeplink not picked up after 10s, re-sending"
TIMEOUT = f"{SERIAL}: no DevAction result for list within 1s"
LIST_OK = ["START action=list", "action=unlock doc=Open the safe", "OK action=list"]


def _device(monkeypatch, result: list[str] | None, resend_notice: bool = False) -> None:
    monkeypatch.setattr(system_adb, "is_installed", lambda serial: True)
    monkeypatch.setattr(system_adb, "device_clock", lambda serial: "now")
    monkeypatch.setattr(system_adb, "fire_deeplink", lambda serial, uri: True)

    def fake_await(serial, since, request, uri, fired_at, timeout, warn):
        if resend_notice:
            warn(RESEND)
        if result is None:
            warn(TIMEOUT)
        return result

    monkeypatch.setattr(system_action, "_await_result", fake_await)


def _fetch(notices: list[str]):
    return system_action.fetch_catalog(SERIAL, 1, notices.append)


def test_fetch_catalog_returns_the_catalog_without_echoing_the_request(monkeypatch):
    _device(monkeypatch, LIST_OK)
    notices: list[str] = []
    assert [a.id for a in _fetch(notices)] == ["unlock"]
    assert notices == []


def test_fetch_catalog_forwards_a_notice_collected_before_success(monkeypatch):
    _device(monkeypatch, LIST_OK, resend_notice=True)
    notices: list[str] = []
    _fetch(notices)
    assert notices == [RESEND]


def test_fetch_catalog_failure_keeps_every_notice(monkeypatch):
    _device(monkeypatch, ["START action=list", "FAILED action=list boom"], resend_notice=True)
    notices: list[str] = []
    with pytest.raises(Os6Error, match="FAILED action=list boom"):
        _fetch(notices)
    assert notices == [RESEND]


def test_fetch_catalog_timeout_raises_the_timeout_notice_and_forwards_the_rest(monkeypatch):
    _device(monkeypatch, None, resend_notice=True)
    notices: list[str] = []
    with pytest.raises(Os6Error, match="no DevAction result for list within 1s"):
        _fetch(notices)
    assert notices == [RESEND]

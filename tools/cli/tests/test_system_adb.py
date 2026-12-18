from pathlib import Path

from os6.android import system_adb


def test_android_sdk_root_follows_android_home_and_precedes_local_properties(tmp_path, monkeypatch):
    properties = tmp_path / "local.properties"
    properties.write_text("sdk.dir=/from/properties\n")
    monkeypatch.setattr(system_adb, "LOCAL_PROPERTIES", properties)
    monkeypatch.setenv("ANDROID_HOME", "/home")
    monkeypatch.setenv("ANDROID_SDK_ROOT", "/root")

    assert system_adb.sdk_roots()[:3] == [Path("/home"), Path("/root"), Path("/from/properties")]


def test_android_sdk_root_alone_is_a_candidate(tmp_path, monkeypatch):
    monkeypatch.setattr(system_adb, "LOCAL_PROPERTIES", tmp_path / "absent")
    monkeypatch.delenv("ANDROID_HOME", raising=False)
    monkeypatch.setenv("ANDROID_SDK_ROOT", "/root")

    assert system_adb.sdk_roots()[0] == Path("/root")

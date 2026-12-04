from os6.android import system_log


def test_follow_restarts_from_the_top_when_a_new_capture_replaces_the_log(tmp_path, monkeypatch):
    log = tmp_path / "android.log"
    log.write_text("old 1\nold 2\nold 3\n")
    monkeypatch.setattr(system_log, "LOG_FILE", log)
    monkeypatch.setattr(system_log, "FOLLOW_POLL_SECONDS", 0)
    lines = system_log.follow_log(lambda: False)
    assert [next(lines), next(lines)] == ["old 1", "old 2"]

    log.unlink()
    log.write_text("new 1\n")

    assert [next(lines), next(lines)] == ["old 3", "new 1"]


def test_follow_keeps_reading_the_same_file_as_it_grows(tmp_path, monkeypatch):
    log = tmp_path / "android.log"
    log.write_text("a\n")
    monkeypatch.setattr(system_log, "LOG_FILE", log)
    monkeypatch.setattr(system_log, "FOLLOW_POLL_SECONDS", 0)
    lines = system_log.follow_log(lambda: False)
    assert next(lines) == "a"

    with log.open("a") as grown:
        grown.write("b\n")

    assert next(lines) == "b"

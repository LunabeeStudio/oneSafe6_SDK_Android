import asyncio
import threading
from collections.abc import Awaitable, Callable

from textual.pilot import Pilot
from textual.widgets import DataTable, Input, OptionList, RichLog, Static

from os6.android.core import ActionRequest, CatalogAction, CatalogParam, Device, Os6Error
from os6.tui import app as tui_app
from os6.tui.action_picker import ActionPicker, ParamForm
from os6.tui.app import DashboardApp
from os6.tui.confirm import Confirm

EMULATOR = Device(serial="emulator-5554", state="device", model="Pixel_9")
OFFLINE = Device(serial="emulator-5556", state="offline", model="Pixel_10")


async def _refresh(app: DashboardApp, pilot: Pilot) -> None:
    await app.workers.wait_for_complete()
    app.poll_devices()
    await app.workers.wait_for_complete()
    await pilot.pause()


def _with_dashboard[T](
    monkeypatch, attached: list[Device], scenario: Callable[[DashboardApp, Pilot], Awaitable[T]]
) -> T:
    monkeypatch.setattr(tui_app.system_adb, "list_devices", lambda: list(attached))

    async def run() -> T:
        app = DashboardApp()
        async with app.run_test() as pilot:
            await _refresh(app, pilot)
            return await scenario(app, pilot)

    return asyncio.run(run())


def _rows(app: DashboardApp) -> int:
    return app.query_one("#devices", DataTable).row_count


def _output(app: DashboardApp) -> list[str]:
    return [strip.text for strip in app.query_one("#output", RichLog).lines]


def test_no_device_shows_the_message(monkeypatch):
    async def scenario(app, pilot):
        return app.query_one("#no-device", Static).display

    assert _with_dashboard(monkeypatch, [], scenario)


def test_no_device_disables_run(monkeypatch):
    async def scenario(app, pilot):
        return app.check_action("run_app", ())

    assert _with_dashboard(monkeypatch, [], scenario) is None


def test_lists_every_device(monkeypatch):
    async def scenario(app, pilot):
        return _rows(app)

    assert _with_dashboard(monkeypatch, [EMULATOR, OFFLINE], scenario) == 2


def test_run_is_enabled_on_a_ready_device(monkeypatch):
    async def scenario(app, pilot):
        return app.check_action("run_app", ())

    assert _with_dashboard(monkeypatch, [EMULATOR, OFFLINE], scenario) is True


def test_every_device_key_is_disabled_on_an_unusable_device(monkeypatch):
    async def scenario(app, pilot):
        await pilot.press("down")
        return [
            app.check_action(action, ())
            for action in ("run_app", "show_logs", "stop_app", "clear_app", "dev_action")
        ]

    assert _with_dashboard(monkeypatch, [EMULATOR, OFFLINE], scenario) == [None] * 5


def test_a_device_that_leaves_disappears_without_restart(monkeypatch):
    attached = [EMULATOR, OFFLINE]

    async def scenario(app, pilot):
        attached.pop()
        await _refresh(app, pilot)
        return _rows(app)

    assert _with_dashboard(monkeypatch, attached, scenario) == 1


def test_show_logs_says_so_when_the_app_is_not_running(monkeypatch):
    monkeypatch.setattr(tui_app.system_run.system_adb, "app_pid", lambda serial: None)

    async def scenario(app, pilot):
        await pilot.press("l")
        await app.workers.wait_for_complete()
        await pilot.pause()
        return _output(app)

    lines = _with_dashboard(monkeypatch, [EMULATOR], scenario)
    assert lines == ["app not running on emulator-5554: press r to run it"]


QUICK = CatalogAction("quick-signup", "Create a safe", ())
UNLOCK = CatalogAction("unlock", "Open the safe", (CatalogParam("password", False, "Master"),))
SWITCH = CatalogAction("switch-safe", "Switch", (CatalogParam("safeId", True, "Target"),))
CATALOG = [QUICK, UNLOCK, SWITCH]


class FakeActions:
    def __init__(self, monkeypatch, catalog=CATALOG):
        self.fetches: list[str] = []
        self.runs: list[tuple[tuple[str, ...], ActionRequest]] = []

        def fake_fetch(serial, timeout, warn):
            self.fetches.append(serial)
            if isinstance(catalog, Exception):
                raise catalog
            return list(catalog)

        def fake_run(serials, request, timeout, emit, warn):
            self.runs.append((serials, request))
            emit(f"OK action={request.action_id}")
            return []

        monkeypatch.setattr(tui_app.system_action, "fetch_catalog", fake_fetch)
        monkeypatch.setattr(tui_app.system_action, "run_action", fake_run)


async def _settle(app: DashboardApp, pilot: Pilot) -> None:
    await app.workers.wait_for_complete()
    await pilot.pause()


def _options(app: DashboardApp) -> list[str]:
    options = app.screen.query_one("#picker-list", OptionList)
    return [str(options.get_option_at_index(i).prompt) for i in range(options.option_count)]


def test_action_key_fetches_then_opens_the_picker_with_every_action(monkeypatch):
    FakeActions(monkeypatch)

    async def scenario(app, pilot):
        await pilot.press("a")
        await _settle(app, pilot)
        return _output(app), isinstance(app.screen, ActionPicker), _options(app)

    lines, picker, options = _with_dashboard(monkeypatch, [EMULATOR], scenario)
    assert lines == ["os6: fetching action catalog from emulator-5554"]
    assert picker
    assert options == [
        "quick-signup  Create a safe",
        "unlock  Open the safe",
        "switch-safe  Switch",
    ]


def test_enter_runs_the_typed_id_not_an_earlier_doc_match(monkeypatch):
    delete = CatalogAction("delete-safe", "Lock and delete the current safe", ())
    lock = CatalogAction("lock", "Lock the safe", ())
    device = FakeActions(monkeypatch, [delete, lock, QUICK, UNLOCK])

    async def scenario(app, pilot):
        await pilot.press("a")
        await _settle(app, pilot)
        await pilot.press(*"lock", "enter")
        await _settle(app, pilot)

    _with_dashboard(monkeypatch, [EMULATOR], scenario)
    assert device.runs == [(("emulator-5554",), ActionRequest("lock", ()))]


def test_fetching_the_catalog_stops_the_log_follow_so_it_never_streams_the_catalog(monkeypatch):
    FakeActions(monkeypatch)
    release = threading.Event()

    def follow_log(cancelled):
        release.wait(5)
        return iter(())

    monkeypatch.setattr(tui_app.system_log, "follow_log", follow_log)

    async def scenario(app, pilot):
        app.follow_log()
        await pilot.pause(0.3)
        await pilot.press("a")
        for _ in range(50):
            if isinstance(app.screen, ActionPicker):
                break
            await pilot.pause(0.1)
        assert isinstance(app.screen, ActionPicker)
        alive = any(w.group == "follow" and w.is_running for w in app.workers)
        release.set()
        return alive

    assert not _with_dashboard(monkeypatch, [EMULATOR], scenario)


def test_typing_filters_the_picker_and_escape_runs_nothing(monkeypatch):
    device = FakeActions(monkeypatch)

    async def scenario(app, pilot):
        await pilot.press("a")
        await _settle(app, pilot)
        await pilot.press(*"SIGN")
        await pilot.pause()
        filtered = _options(app)
        await pilot.press("escape")
        await _settle(app, pilot)
        return filtered, isinstance(app.screen, ActionPicker)

    filtered, still_open = _with_dashboard(monkeypatch, [EMULATOR], scenario)
    assert filtered == ["quick-signup  Create a safe"]
    assert not still_open
    assert device.runs == []


def test_a_filter_without_match_says_so(monkeypatch):
    FakeActions(monkeypatch)

    async def scenario(app, pilot):
        await pilot.press("a")
        await _settle(app, pilot)
        await pilot.press(*"zzz", "enter")
        await _settle(app, pilot)
        return _options(app), isinstance(app.screen, ActionPicker)

    assert _with_dashboard(monkeypatch, [EMULATOR], scenario) == (["no matching action"], True)


def test_down_moves_the_highlight_while_the_filter_keeps_focus(monkeypatch):
    device = FakeActions(monkeypatch)

    async def scenario(app, pilot):
        await pilot.press("a")
        await _settle(app, pilot)
        await pilot.press("down", "enter")
        await _settle(app, pilot)
        return isinstance(app.screen, ParamForm)

    assert _with_dashboard(monkeypatch, [EMULATOR], scenario)
    assert device.runs == []


def test_enter_on_an_action_without_params_runs_it_on_the_selected_device(monkeypatch):
    device = FakeActions(monkeypatch)

    async def scenario(app, pilot):
        await pilot.press("a")
        await _settle(app, pilot)
        await pilot.press("enter")
        await _settle(app, pilot)
        return _output(app)

    lines = _with_dashboard(monkeypatch, [EMULATOR, OFFLINE], scenario)
    assert device.runs == [(("emulator-5554",), ActionRequest("quick-signup", ()))]
    assert lines[-1] == "OK action=quick-signup"


def test_the_form_masks_a_password_and_never_echoes_it(monkeypatch):
    device = FakeActions(monkeypatch)

    async def scenario(app, pilot):
        await pilot.press("a")
        await _settle(app, pilot)
        await pilot.press(*"unlock", "enter")
        await pilot.pause()
        field = app.screen.query_one("#param-0", Input)
        masked = field.password
        await pilot.press(*"hunter2", "enter")
        await _settle(app, pilot)
        return masked, _output(app)

    masked, lines = _with_dashboard(monkeypatch, [EMULATOR], scenario)
    assert masked
    assert device.runs == [
        (("emulator-5554",), ActionRequest("unlock", (("password", "hunter2"),)))
    ]
    assert not any("hunter2" in line for line in lines)


def test_an_empty_optional_field_sends_no_param(monkeypatch):
    device = FakeActions(monkeypatch)

    async def scenario(app, pilot):
        await pilot.press("a")
        await _settle(app, pilot)
        await pilot.press(*"unlock", "enter", "enter")
        await _settle(app, pilot)

    _with_dashboard(monkeypatch, [EMULATOR], scenario)
    assert device.runs == [(("emulator-5554",), ActionRequest("unlock", ()))]


def test_an_empty_required_field_blocks_the_submit(monkeypatch):
    device = FakeActions(monkeypatch)

    async def scenario(app, pilot):
        await pilot.press("a")
        await _settle(app, pilot)
        await pilot.press(*"switch", "enter", "enter")
        await pilot.pause()
        error = str(app.screen.query_one("#form-error", Static).render())
        return error, isinstance(app.screen, ParamForm)

    assert _with_dashboard(monkeypatch, [EMULATOR], scenario) == ("safeId is required", True)
    assert device.runs == []


def test_escape_on_the_form_runs_nothing(monkeypatch):
    device = FakeActions(monkeypatch)

    async def scenario(app, pilot):
        await pilot.press("a")
        await _settle(app, pilot)
        await pilot.press(*"unlock", "enter", "escape")
        await _settle(app, pilot)
        return type(app.screen).__name__

    assert _with_dashboard(monkeypatch, [EMULATOR], scenario) == "Screen"
    assert device.runs == []


def test_dashboard_keys_do_not_fire_while_the_picker_is_open(monkeypatch):
    FakeActions(monkeypatch)

    async def scenario(app, pilot):
        await pilot.press("a")
        await _settle(app, pilot)
        return [app.check_action(action, ()) for action in ("run_app", "stop_app", "quit")]

    assert _with_dashboard(monkeypatch, [EMULATOR], scenario) == [None] * 3


def test_tab_moves_focus_between_form_fields_and_run(monkeypatch):
    FakeActions(
        monkeypatch,
        [CatalogAction("both", "Two", (CatalogParam("a", True, ""), CatalogParam("b", False, "")))],
    )

    async def scenario(app, pilot):
        await pilot.press("a")
        await _settle(app, pilot)
        await pilot.press(*"both", "enter")
        await _settle(app, pilot)
        focused = [app.focused.id]
        await pilot.press("tab")
        focused.append(app.focused.id)
        await pilot.press("tab")
        focused.append(app.focused.id)
        await pilot.press("shift+tab")
        focused.append(app.focused.id)
        return focused

    assert _with_dashboard(monkeypatch, [EMULATOR], scenario) == [
        "param-0",
        "param-1",
        "form-run",
        "param-1",
    ]


def test_a_second_action_key_reuses_the_catalog_until_the_app_is_run(monkeypatch):
    device = FakeActions(monkeypatch)
    monkeypatch.setattr(tui_app.system_run, "run_app", lambda serial, clear, on_line: None)
    monkeypatch.setattr(tui_app.system_log, "follow_log", lambda cancelled: iter(()))

    async def scenario(app, pilot):
        await pilot.press("a")
        await _settle(app, pilot)
        await pilot.press("escape", "a")
        await _settle(app, pilot)
        reused = list(device.fetches), isinstance(app.screen, ActionPicker)
        await pilot.press("escape", "r")
        await _settle(app, pilot)
        await pilot.press("a")
        await _settle(app, pilot)
        return reused, list(device.fetches)

    reused, after_run = _with_dashboard(monkeypatch, [EMULATOR], scenario)
    assert reused == (["emulator-5554"], True)
    assert after_run == ["emulator-5554", "emulator-5554"]


def test_each_device_fetches_its_own_catalog(monkeypatch):
    device = FakeActions(monkeypatch)
    other = Device(serial="emulator-5556", state="device", model="Pixel_10")

    async def scenario(app, pilot):
        await pilot.press("a")
        await _settle(app, pilot)
        await pilot.press("escape", "down", "a")
        await _settle(app, pilot)

    _with_dashboard(monkeypatch, [EMULATOR, other], scenario)
    assert device.fetches == ["emulator-5554", "emulator-5556"]


def test_a_failed_fetch_writes_the_error_opens_no_picker_and_frees_the_keys(monkeypatch):
    device = FakeActions(monkeypatch, Os6Error("emulator-5554: app is not installed"))

    async def scenario(app, pilot):
        await pilot.press("a")
        await _settle(app, pilot)
        await pilot.press("a")
        await _settle(app, pilot)
        return _output(app), isinstance(app.screen, ActionPicker), app.check_action("run_app", ())

    lines, picker, run_enabled = _with_dashboard(monkeypatch, [EMULATOR], scenario)
    assert lines.count("os6: emulator-5554: app is not installed") == 2
    assert not picker
    assert run_enabled is True
    assert len(device.fetches) == 2


def test_a_second_run_key_does_not_start_a_second_run(monkeypatch):
    release = threading.Event()
    runs = []

    def slow_run(serial, clear_app, on_line):
        runs.append(serial)
        release.wait(5)

    monkeypatch.setattr(tui_app.system_run, "run_app", slow_run)

    async def scenario(app, pilot):
        await pilot.press("r")
        enabled_while_running = app.check_action("run_app", ())
        await pilot.press("r")
        release.set()
        await app.workers.wait_for_complete()
        return enabled_while_running

    assert _with_dashboard(monkeypatch, [EMULATOR], scenario) is None
    assert runs == ["emulator-5554"]


def test_stop_disables_the_keys_until_the_device_stop_finishes(monkeypatch):
    release = threading.Event()
    monkeypatch.setattr(tui_app.system_run, "stop_app", lambda serial: release.wait(5))

    async def scenario(app, pilot):
        await pilot.press("s")
        while_stopping = [
            app.check_action(action, ()) for action in ("run_app", "show_logs", "quit")
        ]
        release.set()
        await app.workers.wait_for_complete()
        await pilot.pause()
        return while_stopping, app.check_action("run_app", ())

    while_stopping, after = _with_dashboard(monkeypatch, [EMULATOR], scenario)

    assert while_stopping == [None, None, None]
    assert after is True


def test_an_unexpected_error_in_a_worker_never_shows_its_message(monkeypatch):
    def broken_run(serial, clear_app, on_line):
        raise FileNotFoundError("./gradlew password=hunter2")

    monkeypatch.setattr(tui_app.system_run, "run_app", broken_run)

    async def scenario(app, pilot):
        await pilot.press("r")
        await app.workers.wait_for_complete()
        await pilot.pause()
        return _output(app), app.check_action("run_app", ())

    lines, run_enabled = _with_dashboard(monkeypatch, [EMULATOR], scenario)
    assert lines == ["os6: FileNotFoundError"]
    assert run_enabled is True


def test_the_same_poll_error_is_written_once(monkeypatch):
    def no_adb():
        raise Os6Error("adb not found, set ANDROID_HOME")

    monkeypatch.setattr(tui_app.system_adb, "list_devices", no_adb)

    async def run() -> list[str]:
        app = DashboardApp()
        async with app.run_test() as pilot:
            for _ in range(3):
                await _refresh(app, pilot)
            return _output(app)

    assert asyncio.run(run()) == ["os6: adb not found, set ANDROID_HOME"]


def test_c_asks_and_yes_clears_the_app(monkeypatch):
    cleared = []
    monkeypatch.setattr(tui_app.system_run, "clear_app", cleared.append)

    async def scenario(app, pilot):
        await pilot.press("c")
        await pilot.pause()
        assert isinstance(app.screen, Confirm)
        await pilot.click("#confirm-yes")
        await pilot.pause()
        await app.workers.wait_for_complete()
        await pilot.pause()
        return _output(app)

    lines = _with_dashboard(monkeypatch, [EMULATOR], scenario)

    assert cleared == ["emulator-5554"]
    assert lines == ["os6: cleared app data on emulator-5554"]


def test_c_and_no_clears_nothing(monkeypatch):
    cleared = []
    monkeypatch.setattr(tui_app.system_run, "clear_app", cleared.append)

    async def scenario(app, pilot):
        await pilot.press("c", "enter")
        await pilot.pause()
        await app.workers.wait_for_complete()
        return not isinstance(app.screen, Confirm), _output(app)

    closed, lines = _with_dashboard(monkeypatch, [EMULATOR], scenario)

    assert closed and cleared == [] and lines == []


def test_a_clear_failure_lands_in_the_output(monkeypatch):
    def failing(serial):
        raise Os6Error(f"clearing app data failed on {serial}")

    monkeypatch.setattr(tui_app.system_run, "clear_app", failing)

    async def scenario(app, pilot):
        await pilot.press("c")
        await pilot.pause()
        await pilot.click("#confirm-yes")
        await pilot.pause()
        await app.workers.wait_for_complete()
        await pilot.pause()
        return _output(app)

    assert _with_dashboard(monkeypatch, [EMULATOR], scenario) == [
        "os6: clearing app data failed on emulator-5554"
    ]


def test_c_is_off_without_a_device_and_while_a_run_is_in_progress(monkeypatch):
    release = threading.Event()
    monkeypatch.setattr(
        tui_app.system_run, "run_app", lambda serial, clear, on_line: release.wait(5)
    )

    async def no_device(app, pilot):
        return app.check_action("clear_app", ())

    async def running(app, pilot):
        await pilot.press("r")
        off = app.check_action("clear_app", ())
        release.set()
        await app.workers.wait_for_complete()
        return off

    assert _with_dashboard(monkeypatch, [], no_device) is None
    assert _with_dashboard(monkeypatch, [EMULATOR], running) is None

from collections.abc import Callable, Sequence

from rich.text import Text
from textual import on, work
from textual.app import App, ComposeResult
from textual.binding import Binding
from textual.screen import ModalScreen
from textual.widgets import DataTable, Footer, RichLog, Static
from textual.worker import get_current_worker

from os6.android import core, system_action, system_adb, system_log, system_run
from os6.android.core import NO_DEVICE_MESSAGE, CatalogAction, Device, Os6Error
from os6.tui import model
from os6.tui.action_picker import ActionPicker, ParamForm
from os6.tui.confirm import Confirm
from os6.tui.model import Action

REFRESH_SECONDS = 2
OUTPUT_MAX_LINES = 5000
FOLLOW_GROUP = "follow"
RUN_GROUP = "run"


def _describe(error: Exception) -> str:
    """Os6Error messages are written for the user; any other exception may carry a URI or secret."""
    return str(error) if isinstance(error, Os6Error) else type(error).__name__


class DashboardApp(App[None]):
    TITLE = "os6"
    CSS = """
    #devices { height: auto; max-height: 12; border: round $primary; }
    #no-device { height: 3; border: round $primary; padding: 0 1; }
    #output { border: round $primary; }
    """
    BINDINGS = [
        Binding("r", Action.RUN_APP.value, "Run app"),
        Binding("s", Action.STOP_APP.value, "Stop app"),
        Binding("c", Action.CLEAR_APP.value, "Clear app"),
        Binding("l", Action.SHOW_LOGS.value, "Show logs"),
        Binding("a", Action.DEV_ACTION.value, "Dev action"),
        Binding("q", Action.QUIT.value, "Quit"),
    ]

    def __init__(self) -> None:
        super().__init__()
        self._devices: list[Device] = []
        self._selected: Device | None = None
        self._cursor_serial: str | None = None
        self._run_in_progress = False
        self._poll_error: str | None = None
        self._catalogs: dict[str, list[CatalogAction]] = {}

    def compose(self) -> ComposeResult:
        yield DataTable(id="devices", cursor_type="row")
        yield Static(NO_DEVICE_MESSAGE, id="no-device")
        yield RichLog(id="output", max_lines=OUTPUT_MAX_LINES, wrap=True, markup=False)
        yield Footer()

    def on_mount(self) -> None:
        devices = self.query_one("#devices", DataTable)
        devices.border_title = "Devices"
        devices.add_columns("Serial", "Model", "State")
        self.query_one("#output", RichLog).border_title = "Output"
        self.poll_devices()
        self.set_interval(REFRESH_SECONDS, self.poll_devices)

    def check_action(self, action: str, parameters: tuple[object, ...]) -> bool | None:
        if isinstance(self.screen, ModalScreen) and action in model.DASHBOARD_ACTIONS:
            return None
        return model.action_enabled(action, self._selected, self._run_in_progress) or None

    def action_run_app(self) -> None:
        if self._selected is not None:
            self._catalogs.pop(self._selected.serial, None)
            self._start_exclusive_work(self.run_on_device, self._selected.serial)

    def action_stop_app(self) -> None:
        if self._selected is not None:
            self._start_exclusive_work(self.stop_on_device, self._selected.serial)

    def action_clear_app(self) -> None:
        if self._selected is None:
            return
        serial = self._selected.serial

        def answered(confirmed: bool | None) -> None:
            if confirmed:
                self._start_exclusive_work(self.clear_on_device, serial)

        self.push_screen(Confirm(f"Clear app data on {serial}?"), answered)

    def action_show_logs(self) -> None:
        if self._selected is not None:
            self._start_exclusive_work(self.show_logs_on_device, self._selected.serial)

    def _start_exclusive_work(self, work_function: Callable[..., object], *args: object) -> None:
        self.workers.cancel_group(self, FOLLOW_GROUP)
        self._set_running(True)
        work_function(*args)

    def action_dev_action(self) -> None:
        if self._selected is None:
            return
        serial = self._selected.serial
        if (catalog := self._catalogs.get(serial)) is not None:
            self._pick_action(serial, catalog)
        else:
            self._write(f"os6: fetching action catalog from {serial}")
            self._start_exclusive_work(self.fetch_action_catalog, serial)

    @on(DataTable.RowHighlighted)
    def _on_row_highlighted(self) -> None:
        self._sync_selection()

    @work(thread=True, exclusive=True, group="devices", exit_on_error=False)
    def poll_devices(self) -> None:
        try:
            devices = system_adb.list_devices()
        except Exception as error:
            message = f"os6: {_describe(error)}"
            if message != self._poll_error:
                self._poll_error = message
                self._write_threadsafe(message)
            return
        self._poll_error = None
        self.call_from_thread(self._show_devices, devices)

    @work(thread=True, exclusive=True, group=RUN_GROUP, exit_on_error=False)
    def run_on_device(self, serial: str) -> None:
        try:
            system_run.run_app(serial, False, self._write_threadsafe)
        except Exception as error:
            self._write_threadsafe(f"os6: {_describe(error)}")
        else:
            self.call_from_thread(self.follow_log)
        finally:
            self.call_from_thread(self._set_running, False)

    @work(thread=True, exclusive=True, group=RUN_GROUP, exit_on_error=False)
    def show_logs_on_device(self, serial: str) -> None:
        try:
            attached = system_run.show_logs(serial, self._write_threadsafe)
        except Exception as error:
            self._write_threadsafe(f"os6: {_describe(error)}")
        else:
            if attached:
                self.call_from_thread(self.follow_log)
        finally:
            self.call_from_thread(self._set_running, False)

    @work(thread=True, exclusive=True, group=RUN_GROUP, exit_on_error=False)
    def stop_on_device(self, serial: str) -> None:
        try:
            system_run.stop_app(serial)
        except Exception as error:
            self._write_threadsafe(f"os6: {_describe(error)}")
        else:
            self._write_threadsafe(f"os6: stopped app on {serial}")
        finally:
            self.call_from_thread(self._set_running, False)

    @work(thread=True, exclusive=True, group=RUN_GROUP, exit_on_error=False)
    def clear_on_device(self, serial: str) -> None:
        try:
            system_run.clear_app(serial)
        except Exception as error:
            self._write_threadsafe(f"os6: {_describe(error)}")
        else:
            self._write_threadsafe(f"os6: {core.cleared_message(serial)}")
        finally:
            self.call_from_thread(self._set_running, False)

    @work(thread=True, exclusive=True, group=RUN_GROUP, exit_on_error=False)
    def run_dev_action(self, serial: str, request: core.ActionRequest) -> None:
        try:
            failed = system_action.run_action(
                (serial,),
                request,
                core.DEFAULT_TIMEOUT_SECONDS,
                self._write_threadsafe,
                lambda line: self._write_threadsafe(f"os6: {line}"),
            )
            if failed:
                self._write_threadsafe(f"os6: {request.action_id} failed on: {serial}")
        except Exception as error:
            self._write_threadsafe(f"os6: {_describe(error)}")
        finally:
            self.call_from_thread(self._set_running, False)

    @work(thread=True, exclusive=True, group=RUN_GROUP, exit_on_error=False)
    def fetch_action_catalog(self, serial: str) -> None:
        try:
            catalog = system_action.fetch_catalog(
                serial,
                core.DEFAULT_TIMEOUT_SECONDS,
                lambda line: self._write_threadsafe(f"os6: {line}"),
            )
        except Exception as error:
            self._write_threadsafe(f"os6: {_describe(error)}")
            self.call_from_thread(self._set_running, False)
        else:
            self.call_from_thread(self._catalog_ready, serial, catalog)

    @work(thread=True, exclusive=True, group=FOLLOW_GROUP, exit_on_error=False)
    def follow_log(self) -> None:
        worker = get_current_worker()
        for line in system_log.follow_log(lambda: worker.is_cancelled):
            self._write_threadsafe(line)

    def _catalog_ready(self, serial: str, catalog: list[CatalogAction]) -> None:
        self._catalogs[serial] = catalog
        self._set_running(False)
        self._pick_action(serial, catalog)

    def _pick_action(self, serial: str, catalog: list[CatalogAction]) -> None:
        def picked(action: CatalogAction | None) -> None:
            if action is None:
                return
            if action.params:
                self.push_screen(ParamForm(action), lambda request: self._run(serial, request))
            else:
                self._run(serial, core.ActionRequest(action.id, ()))

        self.push_screen(ActionPicker(catalog), picked)

    def _run(self, serial: str, request: core.ActionRequest | None) -> None:
        if request is not None:
            self._start_exclusive_work(self.run_dev_action, serial, request)

    def _show_devices(self, devices: Sequence[Device]) -> None:
        self._devices = list(devices)
        table = self.query_one("#devices", DataTable)
        table.clear()
        for device in self._devices:
            cells = [Text(cell, style=model.row_style(device)) for cell in model.row_cells(device)]
            table.add_row(*cells, key=device.serial)
        table.display = bool(self._devices)
        self.query_one("#no-device", Static).display = not self._devices
        table.move_cursor(row=model.cursor_row_for(self._devices, self._cursor_serial))
        self._sync_selection()

    def _sync_selection(self) -> None:
        cursor_row = self.query_one("#devices", DataTable).cursor_row
        self._cursor_serial = model.serial_at(self._devices, cursor_row)
        self._selected = model.selected_device(self._devices, cursor_row)
        self.refresh_bindings()

    def _set_running(self, running: bool) -> None:
        self._run_in_progress = running
        self.refresh_bindings()

    def _write(self, line: str) -> None:
        self.query_one("#output", RichLog).write(Text(line))

    def _write_threadsafe(self, line: str) -> None:
        self.call_from_thread(self._write, line)

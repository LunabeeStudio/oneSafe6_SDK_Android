from collections.abc import Mapping, Sequence
from enum import Enum

from os6.android.core import ActionRequest, CatalogAction, Device, Refused


class Action(Enum):
    RUN_APP = "run_app"
    STOP_APP = "stop_app"
    CLEAR_APP = "clear_app"
    SHOW_LOGS = "show_logs"
    DEV_ACTION = "dev_action"
    QUIT = "quit"


DASHBOARD_ACTIONS = frozenset(action.value for action in Action)

NEEDS_DEVICE = frozenset(
    {
        Action.RUN_APP.value,
        Action.STOP_APP.value,
        Action.CLEAR_APP.value,
        Action.SHOW_LOGS.value,
        Action.DEV_ACTION.value,
    }
)


def row_cells(device: Device) -> tuple[str, str, str]:
    return device.serial, device.model, device.state


def row_style(device: Device) -> str:
    return "" if device.is_ready else "dim"


def device_at(devices: Sequence[Device], cursor_row: int) -> Device | None:
    return devices[cursor_row] if 0 <= cursor_row < len(devices) else None


def serial_at(devices: Sequence[Device], cursor_row: int) -> str | None:
    device = device_at(devices, cursor_row)
    return device.serial if device else None


def selected_device(devices: Sequence[Device], cursor_row: int) -> Device | None:
    device = device_at(devices, cursor_row)
    return device if device is not None and device.is_ready else None


def cursor_row_for(devices: Sequence[Device], serial: str | None) -> int:
    return next((index for index, device in enumerate(devices) if device.serial == serial), 0)


def action_enabled(action: str, selected: Device | None, running: bool) -> bool:
    if action in NEEDS_DEVICE:
        return selected is not None and not running
    if action == Action.QUIT.value:
        return not running
    return True


def filter_actions(catalog: Sequence[CatalogAction], text: str) -> list[CatalogAction]:
    needle = text.lower()
    return [a for a in catalog if needle in a.id.lower() or needle in a.doc.lower()]


def initial_highlight(shown: Sequence[CatalogAction], text: str) -> int:
    """Row to pick on Enter: the exact id, else the first id match, else the first row."""
    needle = text.lower()
    exact = next((i for i, a in enumerate(shown) if a.id.lower() == needle), None)
    if exact is not None:
        return exact
    return next((i for i, a in enumerate(shown) if needle in a.id.lower()), 0)


def build_request(action: CatalogAction, values: Mapping[str, str]) -> ActionRequest | Refused:
    """The request for the form values, or the refusal naming the first missing required param."""
    params = []
    for param in action.params:
        value = values.get(param.name, "")
        if value:
            params.append((param.name, value))
        elif param.required:
            return Refused(f"{param.name} is required")
    return ActionRequest(action.id, tuple(params))

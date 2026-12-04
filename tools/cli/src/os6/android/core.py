import re
from collections.abc import Callable, Sequence
from dataclasses import dataclass
from urllib.parse import quote

APP_ID = "studio.lunabee.onesafe.dev"
MAIN_PROCESS = f"{APP_ID}:main"
LAUNCH_ACTIVITY = "studio.lunabee.onesafe.MainActivity"
READY_STATE = "device"
UNKNOWN_MODEL = "unknown"

LOG_TAG = "DevAction"
LIST_ACTION = "list"
RESEND_AFTER_SECONDS = 10
DEFAULT_TIMEOUT_SECONDS = 30

NO_DEVICE_MESSAGE = "no device: plug one in or start an emulator"
NO_LOG_MESSAGE = "no log yet: run ./os6 android first"
EMPTY_DEVICE_MESSAGE = "empty --device value"

SECRET_PARAM_MARK = "password"

_CATALOG_ACTION = re.compile(r"action=(\S+) doc=(.*)")
_CATALOG_PARAM = re.compile(r"action=(\S+) param=(\S+) (required|optional) doc=(.*)")
_PARAM_NAME = re.compile(r"[A-Za-z0-9]+")
_ACTION_ID = re.compile(r"[a-z0-9-]+")
_CLOCK = re.compile(r"\d+\.\d{3}")
_STATUS_ACTIONS = frozenset({"RECEIVED", "LOCKED", "LOCK_FAILED"})
_FINAL_ACTIONS = frozenset({"OK", "FAILED"})
_INVALID_TARGET = "action=?"


class Os6Error(Exception):
    """A failure whose message is shown to the user as is."""


@dataclass(frozen=True)
class Device:
    serial: str
    state: str
    model: str

    @property
    def is_ready(self) -> bool:
        return self.state == READY_STATE


@dataclass(frozen=True)
class Chosen:
    serial: str


@dataclass(frozen=True)
class Prompt:
    devices: tuple[Device, ...]


@dataclass(frozen=True)
class Refused:
    message: str


Selection = Chosen | Prompt | Refused


@dataclass(frozen=True)
class Targets:
    serials: tuple[str, ...]


@dataclass(frozen=True)
class ActionRequest:
    action_id: str
    params: tuple[tuple[str, str], ...]


@dataclass(frozen=True)
class CatalogParam:
    name: str
    required: bool
    doc: str

    @property
    def secret(self) -> bool:
        return SECRET_PARAM_MARK in self.name.lower()


@dataclass(frozen=True)
class CatalogAction:
    id: str
    doc: str
    params: tuple[CatalogParam, ...]


def parse_devices(adb_output: str) -> list[Device]:
    devices = []
    for line in adb_output.splitlines():
        tokens = line.split()
        if len(tokens) < 2 or line.startswith(("List of", "*")):
            continue
        model = next(
            (token.removeprefix("model:") for token in tokens[2:] if token.startswith("model:")),
            UNKNOWN_MODEL,
        )
        devices.append(Device(serial=tokens[0], state=tokens[1], model=model))
    return devices


def ready_devices(devices: Sequence[Device]) -> list[Device]:
    return [device for device in devices if device.is_ready]


def parse_sdk_dir(local_properties: str) -> str | None:
    for line in local_properties.splitlines():
        key, separator, value = line.strip().partition("=")
        if separator and key.strip() == "sdk.dir" and value.strip():
            return value.strip()
    return None


def cleared_message(serial: str) -> str:
    return f"cleared app data on {serial}"


def app_not_running_message(serial: str) -> str:
    return f"app not running on {serial}: press r to run it"


def format_devices_line(device: Device) -> str:
    return f"{device.serial}\t{device.model}"


def select_device(
    devices: Sequence[Device],
    wanted: str | None,
    interactive: bool,
    list_avds: Callable[[], list[str]],
) -> Selection:
    ready = ready_devices(devices)
    if wanted is not None:
        return _select_wanted(devices, ready, wanted)
    match len(ready):
        case 0:
            return Refused(no_device_message(devices, list_avds()))
        case 1:
            return Chosen(ready[0].serial)
        case _ if interactive:
            return Prompt(tuple(ready))
        case _:
            return Refused("several devices, pass --device <serial>:\n" + serials_block(ready))


def select_targets(
    devices: Sequence[Device],
    wanted: Sequence[str],
    list_avds: Callable[[], list[str]],
) -> Targets | Refused:
    ready = ready_devices(devices)
    serials = [serial for entry in wanted for serial in entry.split(",")]
    if "" in serials:
        return Refused(EMPTY_DEVICE_MESSAGE)
    if not serials:
        if not ready:
            return Refused(no_device_message(devices, list_avds()))
        return Targets(tuple(device.serial for device in ready))
    for serial in serials:
        refusal = _select_wanted(devices, ready, serial)
        if isinstance(refusal, Refused):
            return refusal
    return Targets(tuple(dict.fromkeys(serials)))


def choose_by_number(devices: Sequence[Device], answer: str) -> Chosen | Refused:
    text = answer.strip()
    if text.isdecimal() and 1 <= int(text) <= len(devices):
        return Chosen(devices[int(text) - 1].serial)
    return Refused("invalid choice")


def menu_lines(devices: Sequence[Device]) -> list[str]:
    return [
        f"{number}) {device.serial}  {device.model}" for number, device in enumerate(devices, 1)
    ]


def no_device_message(devices: Sequence[Device], avds: Sequence[str]) -> str:
    lines = [NO_DEVICE_MESSAGE]
    lines += _unusable_lines(devices)
    if avds:
        lines.append("available AVDs: " + " ".join(avds))
    return "\n".join(lines)


def serials_block(devices: Sequence[Device]) -> str:
    return "\n".join(f"  {device.serial}" for device in devices)


def parse_action_words(words: Sequence[str], list_catalog: bool) -> ActionRequest:
    """Split `<id> [key=value …]`; the catalog flag stands in for the id."""
    action_id = LIST_ACTION if list_catalog else None
    params = []
    for word in words:
        name, separator, value = word.partition("=")
        if separator:
            if not _PARAM_NAME.fullmatch(name):
                raise Os6Error("invalid param name: use [A-Za-z0-9]+")
            params.append((name, value))
        elif action_id is not None:
            raise Os6Error("only one action id expected")
        else:
            action_id = word
    if action_id is None:
        raise Os6Error("action id expected, or pass --list")
    if not _ACTION_ID.fullmatch(action_id):
        raise Os6Error("invalid action id: use [a-z0-9-]+")
    return ActionRequest(action_id, tuple(params))


def parse_catalog(lines: Sequence[str]) -> list[CatalogAction]:
    """Actions of a `list` result, in order; a param line joins the action it follows."""
    actions: list[CatalogAction] = []
    for line in lines:
        if param := _CATALOG_PARAM.fullmatch(line):
            action_id, name, requirement, doc = param.groups()
            if actions and actions[-1].id == action_id:
                last = actions[-1]
                catalog_param = CatalogParam(name, requirement == "required", doc)
                actions[-1] = CatalogAction(last.id, last.doc, (*last.params, catalog_param))
        elif action := _CATALOG_ACTION.fullmatch(line):
            actions.append(CatalogAction(action.group(1), action.group(2), ()))
    return actions


def encode_component(text: str) -> str:
    return quote(text, safe="")


def action_uri(request: ActionRequest) -> str:
    uri = f"onesafedev://action/{encode_component(request.action_id)}"
    query = "&".join(f"{encode_component(k)}={encode_component(v)}" for k, v in request.params)
    return f"{uri}?{query}" if query else uri


def parse_device_clock(output: str) -> str | None:
    match = _CLOCK.match(output.strip())
    return match.group(0) if match else None


def extract_result(logcat_output: str, action_id: str) -> list[str] | None:
    """Lines of the run of `action_id` this request queued, or None until its final line is logged.

    The runner serializes runs in the order it received them: the run is the first `START` of the
    action after the request's `RECEIVED`, up to its first `OK` / `FAILED`. A final line of a
    run started before this request, or the start of a later one, never matches. `action=?` is a
    deeplink too malformed to read the id: it is this request's result only before its `RECEIVED`
    (a logged `RECEIVED` means our deeplink parsed), and is skipped after it like any status line.
    """
    own = f"action={action_id}"
    received = False
    run: list[str] | None = None
    for line in logcat_output.splitlines():
        if line.startswith("--------- "):
            continue
        words = line.split(" ", 2)
        verb, target = words[0], words[1] if len(words) > 1 else ""
        if verb == "RECEIVED" and target == own:
            received = True
        elif (verb in _STATUS_ACTIONS and target.startswith("action=")) or (
            received and verb in _FINAL_ACTIONS and target == _INVALID_TARGET
        ):
            continue
        elif run is None:
            if verb == "START" and target == own and received:
                run = []
            elif verb in _FINAL_ACTIONS and target == _INVALID_TARGET:
                return [line]
        else:
            run.append(line)
            if verb in _FINAL_ACTIONS and target == own:
                return run
    return None


def is_success(result: Sequence[str]) -> bool:
    return bool(result) and result[-1].startswith("OK")


def was_received(logcat_output: str, action_id: str) -> bool:
    return f"RECEIVED action={action_id}" in logcat_output.splitlines()


def request_echo(serial: str, action_id: str) -> str:
    return f"{serial} -> {action_id}"


def prefixed(serial: str, line: str, several: bool) -> str:
    return f"{serial}: {line}" if several else line


def _select_wanted(devices: Sequence[Device], ready: Sequence[Device], wanted: str) -> Selection:
    if any(device.serial == wanted for device in ready):
        return Chosen(wanted)
    lines = [f"no device matches --device in state {READY_STATE}"]
    lines += _unusable_lines(devices)
    if ready:
        lines += ["available serials:", serials_block(ready)]
    return Refused("\n".join(lines))


def _unusable_lines(devices: Sequence[Device]) -> list[str]:
    unusable = [f"{device.serial} ({device.state})" for device in devices if not device.is_ready]
    return ["not usable: " + " ".join(unusable)] if unusable else []

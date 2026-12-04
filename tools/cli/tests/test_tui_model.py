import pytest

from os6.android.core import ActionRequest, CatalogAction, CatalogParam, Device, Refused
from os6.tui import model

READY = Device(serial="emulator-5554", state="device", model="Pixel_9")
OFFLINE = Device(serial="emulator-5556", state="offline", model="Pixel_10")

DEVICE_ACTIONS = ["run_app", "stop_app", "clear_app", "show_logs", "dev_action"]


class TestRows:
    def test_cells_are_serial_model_state(self):
        assert model.row_cells(READY) == ("emulator-5554", "Pixel_9", "device")

    def test_unusable_device_is_dimmed(self):
        assert model.row_style(OFFLINE) == "dim"

    def test_ready_device_is_not_dimmed(self):
        assert model.row_style(READY) == ""


class TestSelection:
    def test_ready_row_is_selectable(self):
        assert model.selected_device([READY, OFFLINE], 0) == READY

    def test_unusable_row_is_not_selectable(self):
        assert model.selected_device([READY, OFFLINE], 1) is None

    def test_empty_list_selects_nothing(self):
        assert model.selected_device([], 0) is None

    def test_cursor_follows_the_serial_when_the_list_changes(self):
        assert model.cursor_row_for([OFFLINE, READY], READY.serial) == 1

    def test_cursor_falls_back_to_first_row_when_the_serial_left(self):
        assert model.cursor_row_for([READY], OFFLINE.serial) == 0


class TestActions:
    @pytest.mark.parametrize("action", DEVICE_ACTIONS)
    def test_needs_a_usable_device(self, action):
        assert not model.action_enabled(action, None, running=False)

    @pytest.mark.parametrize("action", DEVICE_ACTIONS)
    def test_is_disabled_while_running(self, action):
        assert not model.action_enabled(action, READY, running=True)

    @pytest.mark.parametrize("action", DEVICE_ACTIONS)
    def test_is_enabled_with_a_device_and_no_run(self, action):
        assert model.action_enabled(action, READY, running=False)

    def test_quit_is_enabled_when_idle(self):
        assert model.action_enabled("quit", None, running=False)

    def test_quit_is_disabled_while_running(self):
        assert not model.action_enabled("quit", READY, running=True)

    def test_an_unknown_action_is_always_enabled(self):
        assert model.action_enabled("unknown", None, running=True)


SIGN = CatalogAction("quick-signup", "Create a safe", ())
UNLOCK = CatalogAction("unlock", "Open the SAFE", (CatalogParam("password", False, ""),))
SWITCH = CatalogAction(
    "switch-safe",
    "Switch",
    (CatalogParam("safeId", True, ""), CatalogParam("label", False, "")),
)
CATALOG = [SIGN, UNLOCK, SWITCH]


class TestFilterActions:
    def test_matches_the_id(self):
        assert model.filter_actions(CATALOG, "sign") == [SIGN]

    def test_matches_the_doc_case_insensitively(self):
        assert model.filter_actions(CATALOG, "oPeN") == [UNLOCK]

    def test_ignores_the_typed_case(self):
        assert model.filter_actions(CATALOG, "UNLOCK") == [UNLOCK]

    def test_empty_text_keeps_all_in_order(self):
        assert model.filter_actions(CATALOG, "") == CATALOG

    def test_no_match_is_empty(self):
        assert model.filter_actions(CATALOG, "zzz") == []


class TestBuildRequest:
    def test_action_without_params(self):
        assert model.build_request(SIGN, {}) == ActionRequest("quick-signup", ())

    def test_empty_optional_is_dropped(self):
        assert model.build_request(UNLOCK, {"password": ""}) == ActionRequest("unlock", ())

    def test_value_is_sent_as_typed_in_catalog_order(self):
        values = {"label": "a b", "safeId": "7"}
        assert model.build_request(SWITCH, values) == ActionRequest(
            "switch-safe", (("safeId", "7"), ("label", "a b"))
        )

    def test_missing_required_is_named(self):
        assert model.build_request(SWITCH, {"label": "x"}) == Refused("safeId is required")

    def test_refusal_never_holds_a_value(self):
        refusal = model.build_request(SWITCH, {"label": "hunter2"})
        assert "hunter2" not in refusal.message


DELETE = CatalogAction("delete-safe", "Lock and delete the current safe", ())
LOCK = CatalogAction("lock", "Lock the safe", ())
UNLOCKED = CatalogAction("unlock", "Unlock the safe", ())
REAL_ORDER = [DELETE, LOCK, SIGN, UNLOCKED]


class TestInitialHighlight:
    def test_exact_id_wins_over_an_earlier_doc_match(self):
        shown = model.filter_actions(REAL_ORDER, "lock")
        assert shown[model.initial_highlight(shown, "lock")] == LOCK

    def test_id_match_wins_over_an_earlier_doc_match(self):
        shown = model.filter_actions(REAL_ORDER, "sign")
        assert shown[model.initial_highlight(shown, "sign")] == SIGN

    def test_first_id_match_when_none_is_exact(self):
        shown = model.filter_actions(REAL_ORDER, "lo")
        assert shown[model.initial_highlight(shown, "lo")] == LOCK

    def test_exact_match_ignores_the_typed_case(self):
        shown = model.filter_actions(REAL_ORDER, "UNLOCK")
        assert shown[model.initial_highlight(shown, "UNLOCK")] == UNLOCKED

    def test_first_row_when_only_docs_match(self):
        shown = model.filter_actions(REAL_ORDER, "current")
        assert model.initial_highlight(shown, "current") == 0

    def test_empty_text_highlights_the_first_row(self):
        assert model.initial_highlight(REAL_ORDER, "") == 0

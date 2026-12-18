import pytest

from os6.android import core
from os6.android.core import ActionRequest, Chosen, Device, Os6Error, Prompt, Refused, Targets

ADB_OUTPUT = """List of devices attached
* daemon started successfully
emulator-5554 device product:sdk model:sdk_gphone64_arm64 device:emu64a transport_id:1
R5CT1234               unauthorized transport_id:2
emulator-5556          offline transport_id:3
0A1B2C                 device usb:1-1 product:x transport_id:4

"""

EMULATOR = Device(serial="emulator-5554", state="device", model="Pixel_9")
PHONE = Device(serial="R5CT1234", state="device", model="FP5")
UNAUTHORIZED = Device(serial="X1", state="unauthorized", model="unknown")


def no_avds() -> list[str]:
    return []


class TestParseDevices:
    def test_reads_serial_state_and_model(self):
        assert core.parse_devices(ADB_OUTPUT)[0] == Device(
            "emulator-5554", "device", "sdk_gphone64_arm64"
        )

    def test_keeps_unauthorized_and_offline_devices(self):
        states = [device.state for device in core.parse_devices(ADB_OUTPUT)]

        assert states == ["device", "unauthorized", "offline", "device"]

    def test_missing_model_is_unknown(self):
        assert core.parse_devices(ADB_OUTPUT)[3].model == "unknown"

    def test_skips_header_and_daemon_lines(self):
        assert len(core.parse_devices(ADB_OUTPUT)) == 4

    def test_empty_list(self):
        assert core.parse_devices("List of devices attached\n\n") == []


class TestSelectDevice:
    def test_wanted_serial_in_state_device_is_chosen(self):
        selection = core.select_device([EMULATOR, PHONE], PHONE.serial, False, no_avds)

        assert selection == Chosen(PHONE.serial)

    def test_unknown_wanted_serial_lists_available_serials(self):
        selection = core.select_device([EMULATOR, PHONE], "nope", False, no_avds)

        assert isinstance(selection, Refused)
        assert "no device matches --device in state device" in selection.message
        assert "  emulator-5554\n  R5CT1234" in selection.message

    def test_wanted_serial_not_in_state_device_is_refused_and_named(self):
        selection = core.select_device([EMULATOR, UNAUTHORIZED], "X1", False, no_avds)

        assert isinstance(selection, Refused)
        assert "not usable: X1 (unauthorized)" in selection.message

    def test_single_device_is_chosen_without_flag(self):
        selection = core.select_device([EMULATOR, UNAUTHORIZED], None, False, no_avds)

        assert selection == Chosen(EMULATOR.serial)

    def test_several_devices_prompt_in_a_terminal(self):
        selection = core.select_device([EMULATOR, PHONE], None, True, no_avds)

        assert selection == Prompt((EMULATOR, PHONE))

    def test_several_devices_without_terminal_ask_for_the_flag(self):
        selection = core.select_device([EMULATOR, PHONE], None, False, no_avds)

        assert isinstance(selection, Refused)
        assert "pass --device <serial>" in selection.message
        assert "emulator-5554" in selection.message
        assert "R5CT1234" in selection.message

    def test_no_device_says_so_and_lists_avds(self):
        selection = core.select_device([], None, False, lambda: ["Pixel_9", "Pixel_10_Pro_AS"])

        assert isinstance(selection, Refused)
        assert selection.message.splitlines() == [
            "no device: plug one in or start an emulator",
            "available AVDs: Pixel_9 Pixel_10_Pro_AS",
        ]

    def test_only_unusable_devices_count_as_no_device(self):
        selection = core.select_device([UNAUTHORIZED], None, True, no_avds)

        assert isinstance(selection, Refused)
        assert selection.message.splitlines() == [
            "no device: plug one in or start an emulator",
            "not usable: X1 (unauthorized)",
        ]

    def test_avds_are_listed_only_when_a_device_is_ready(self):
        def fail_if_called() -> list[str]:
            raise AssertionError("emulator queried")

        assert core.select_device([EMULATOR], None, False, fail_if_called) == Chosen(
            EMULATOR.serial
        )


class TestSelectTargets:
    def test_no_flag_targets_every_ready_device(self):
        targets = core.select_targets([EMULATOR, UNAUTHORIZED, PHONE], [], no_avds)

        assert targets == Targets(("emulator-5554", "R5CT1234"))

    def test_flag_narrows_and_accepts_commas(self):
        targets = core.select_targets([EMULATOR, PHONE], ["R5CT1234,emulator-5554"], no_avds)

        assert targets == Targets(("R5CT1234", "emulator-5554"))

    def test_repeated_flag_is_deduplicated(self):
        targets = core.select_targets([EMULATOR, PHONE], ["R5CT1234", "R5CT1234"], no_avds)

        assert targets == Targets(("R5CT1234",))

    def test_unknown_serial_is_refused(self):
        targets = core.select_targets([EMULATOR], ["nope"], no_avds)

        assert isinstance(targets, Refused)
        assert "no device matches --device in state device" in targets.message

    @pytest.mark.parametrize("wanted", [[","], [""], ["emulator-5554,"], [",emulator-5554"]])
    def test_empty_selector_is_refused_instead_of_widening(self, wanted):
        targets = core.select_targets([EMULATOR, PHONE], wanted, no_avds)

        assert targets == Refused(core.EMPTY_DEVICE_MESSAGE)

    def test_no_ready_device_is_refused(self):
        targets = core.select_targets([UNAUTHORIZED], [], lambda: ["Pixel_9"])

        assert isinstance(targets, Refused)
        assert targets.message.splitlines()[0] == core.NO_DEVICE_MESSAGE


class TestChooseByNumber:
    def test_valid_number_picks_that_device(self):
        assert core.choose_by_number([EMULATOR, PHONE], "2") == Chosen(PHONE.serial)

    def test_out_of_range_is_refused(self):
        assert core.choose_by_number([EMULATOR, PHONE], "3") == Refused("invalid choice")

    def test_text_is_refused(self):
        assert core.choose_by_number([EMULATOR], "abc") == Refused("invalid choice")

    def test_empty_answer_is_refused(self):
        assert core.choose_by_number([EMULATOR], "") == Refused("invalid choice")


class TestFormatting:
    def test_devices_line_is_tab_separated(self):
        assert core.format_devices_line(EMULATOR) == "emulator-5554\tPixel_9"

    def test_menu_is_numbered_from_one(self):
        assert core.menu_lines([EMULATOR, PHONE]) == [
            "1) emulator-5554  Pixel_9",
            "2) R5CT1234  FP5",
        ]

    def test_app_not_running_message_names_the_device(self):
        assert core.app_not_running_message("emulator-5554") == (
            "app not running on emulator-5554: press r to run it"
        )

    def test_lines_are_prefixed_only_with_several_devices(self):
        assert core.prefixed("emulator-5554", "OK", True) == "emulator-5554: OK"
        assert core.prefixed("emulator-5554", "OK", False) == "OK"


class TestSdkDir:
    def test_reads_sdk_dir(self):
        assert core.parse_sdk_dir("# c\nsdk.dir=/opt/sdk\n") == "/opt/sdk"

    def test_ignores_other_keys_and_empty_value(self):
        assert core.parse_sdk_dir("other=1\nsdk.dir=\n") is None


class TestActionWords:
    def test_id_and_params(self):
        request = core.parse_action_words(["unlock", "password=secret"], False)

        assert request == ActionRequest("unlock", (("password", "secret"),))

    def test_value_keeps_further_equal_signs(self):
        assert core.parse_action_words(["x", "k=a=b"], False).params == (("k", "a=b"),)

    def test_list_flag_stands_in_for_the_id(self):
        assert core.parse_action_words([], True) == ActionRequest("list", ())

    def test_bad_param_name_is_refused(self):
        with pytest.raises(Os6Error, match="invalid param name: use"):
            core.parse_action_words(["unlock", "bad-name!=x"], False)

    def test_bad_param_name_never_repeats_the_value(self):
        with pytest.raises(Os6Error) as error:
            core.parse_action_words(["unlock", "pass-word=secret1"], False)

        assert "secret1" not in str(error.value)

    def test_empty_param_name_is_refused(self):
        with pytest.raises(Os6Error, match="invalid param name"):
            core.parse_action_words(["unlock", "=x"], False)

    def test_two_ids_are_refused(self):
        with pytest.raises(Os6Error, match="only one action id expected$"):
            core.parse_action_words(["a", "b"], False)

    def test_second_word_is_never_repeated(self):
        with pytest.raises(Os6Error) as error:
            core.parse_action_words(["a", "b\x1b[31mc"], False)

        assert str(error.value) == "only one action id expected"

    def test_bad_param_name_is_never_repeated(self):
        with pytest.raises(Os6Error) as error:
            core.parse_action_words(["a", "b\x1b[31m=x"], False)

        assert "\x1b" not in str(error.value)

    def test_list_flag_with_an_id_is_refused(self):
        with pytest.raises(Os6Error, match="only one action id"):
            core.parse_action_words(["unlock"], True)

    def test_missing_id_is_refused(self):
        with pytest.raises(Os6Error, match="action id expected"):
            core.parse_action_words(["k=v"], False)

    @pytest.mark.parametrize("action_id", ["unlock", "set-theme-2", "list"])
    def test_valid_id_is_accepted(self, action_id):
        assert core.parse_action_words([action_id], False).action_id == action_id

    @pytest.mark.parametrize("action_id", ["Unlock", "Bad$Id", "a\x1b[31mb", "", "a b", "a/b"])
    def test_invalid_id_is_refused_without_repeating_it(self, action_id):
        with pytest.raises(Os6Error) as error:
            core.parse_action_words([action_id], False)

        assert str(error.value) == "invalid action id: use [a-z0-9-]+"


class TestActionUri:
    def test_without_params(self):
        assert core.action_uri(ActionRequest("list", ())) == "onesafedev://action/list"

    def test_unreserved_characters_are_kept(self):
        assert core.encode_component("aZ09.~_-") == "aZ09.~_-"

    def test_reserved_characters_are_encoded(self):
        assert core.encode_component("a b&c=d'e") == "a%20b%26c%3Dd%27e"

    def test_non_ascii_is_encoded_as_utf8_bytes(self):
        assert core.encode_component("é") == "%C3%A9"

    def test_params_are_joined_in_order(self):
        request = ActionRequest("unlock", (("password", "p&w d"), ("n", "1")))

        assert core.action_uri(request) == "onesafedev://action/unlock?password=p%26w%20d&n=1"


class TestExtractResult:
    def test_returns_lines_up_to_the_final_line(self):
        output = "RECEIVED action=list\nSTART action=list\nfoo\nbar\nOK action=list\n"

        assert core.extract_result(output, "list") == ["foo", "bar", "OK action=list"]

    def test_missing_final_line_is_not_a_result_yet(self):
        assert core.extract_result("RECEIVED action=list\nSTART action=list\nfoo\n", "list") is None

    def test_status_and_separator_lines_are_skipped(self):
        output = (
            "--------- beginning of main\n"
            "RECEIVED action=unlock\n"
            "START action=unlock\n"
            "LOCKED action=unlock\n"
            "LOCK_FAILED action=unlock\n"
            "OK action=unlock safe=1\n"
        )

        assert core.extract_result(output, "unlock") == ["OK action=unlock safe=1"]

    def test_run_started_before_the_request_is_ignored(self):
        output = "START action=a\nold\nOK action=a\nRECEIVED action=a\n"

        assert core.extract_result(output, "a") is None

    def test_earlier_run_final_line_is_skipped_while_the_request_waits(self):
        output = (
            "START action=a\nold\nRECEIVED action=a\nOK action=a old\n"
            "START action=a\nnew\nOK action=a new\n"
        )

        assert core.extract_result(output, "a") == ["new", "OK action=a new"]

    def test_later_run_of_the_same_action_is_not_picked(self):
        output = (
            "RECEIVED action=a\nRECEIVED action=a\nSTART action=a\nmine\nOK action=a mine\n"
            "START action=a\nlater\nOK action=a later\n"
        )

        assert core.extract_result(output, "a") == ["mine", "OK action=a mine"]

    def test_failed_line_ends_a_run(self):
        output = "RECEIVED action=a\nSTART action=a\nFAILED action=a safe locked\n"

        assert core.extract_result(output, "a") == ["FAILED action=a safe locked"]

    def test_unreadable_id_final_line_is_the_result(self):
        assert core.extract_result("FAILED action=? bad uri\n", "a") == ["FAILED action=? bad uri"]

    def test_unreadable_id_final_line_after_the_request_is_not_ours(self):
        output = "RECEIVED action=a\nFAILED action=? bad uri\nSTART action=a\nOK action=a\n"

        assert core.extract_result(output, "a") == ["OK action=a"]

    def test_unreadable_id_final_line_inside_a_run_is_skipped(self):
        output = "RECEIVED action=a\nSTART action=a\nFAILED action=? bad uri\nOK action=a\n"

        assert core.extract_result(output, "a") == ["OK action=a"]

    def test_final_line_of_another_action_is_ignored(self):
        output = "RECEIVED action=a\nSTART action=other\nOK action=other\n"

        assert core.extract_result(output, "a") is None

    def test_final_line_without_a_start_is_not_a_result(self):
        assert core.extract_result("RECEIVED action=a\nnoise\nOK action=a\n", "a") is None

    def test_success_is_an_ok_last_line(self):
        assert core.is_success(["x", "OK action=a"])
        assert not core.is_success(["FAILED action=a boom"])
        assert not core.is_success([])

    def test_received_is_detected_as_a_whole_line(self):
        assert core.was_received("a\nRECEIVED action=a\n", "a")
        assert not core.was_received("RECEIVED action=ab\n", "a")


class TestDeviceClock:
    def test_keeps_seconds_and_milliseconds(self):
        assert core.parse_device_clock("1730000000.123456789\n") == "1730000000.123"

    def test_garbage_is_none(self):
        assert core.parse_device_clock("error: closed") is None


CATALOG_LINES = [
    "START action=list",
    "action=lock doc=Lock the safe",
    "action=unlock doc=Unlock the safe",
    "action=unlock param=password optional doc=Master password = the one you typed",
    "action=switch-safe doc=Switch safe",
    "action=switch-safe param=safeId required doc=Id of the safe",
    "action=switch-safe param=newPassword optional doc=x",
    "OK action=list count=3",
]


class TestParseCatalog:
    def test_reads_actions_in_order(self):
        assert [a.id for a in core.parse_catalog(CATALOG_LINES)] == [
            "lock",
            "unlock",
            "switch-safe",
        ]

    def test_action_without_params(self):
        assert core.parse_catalog(CATALOG_LINES)[0] == core.CatalogAction(
            "lock", "Lock the safe", ()
        )

    def test_doc_keeps_spaces_and_equals(self):
        param = core.parse_catalog(CATALOG_LINES)[1].params[0]
        assert param == core.CatalogParam("password", False, "Master password = the one you typed")

    def test_params_attach_to_their_action_in_order(self):
        params = core.parse_catalog(CATALOG_LINES)[2].params
        assert [(p.name, p.required) for p in params] == [("safeId", True), ("newPassword", False)]

    def test_ok_and_unknown_lines_are_ignored(self):
        assert core.parse_catalog(["OK action=list count=0", "noise", "action=x"]) == []

    def test_param_without_its_action_is_ignored(self):
        assert core.parse_catalog(["action=a param=p required doc=d"]) == []

    def test_empty_result(self):
        assert core.parse_catalog([]) == []


class TestSecretParam:
    @pytest.mark.parametrize("name", ["password", "newPassword", "PASSWORD"])
    def test_password_names_are_secret(self, name):
        assert core.CatalogParam(name, False, "").secret

    @pytest.mark.parametrize("name", ["safeId", "name"])
    def test_other_names_are_not_secret(self, name):
        assert not core.CatalogParam(name, False, "").secret

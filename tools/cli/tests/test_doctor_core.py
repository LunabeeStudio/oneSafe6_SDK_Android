from os6.doctor import core
from os6.doctor.core import Check, Output

TEMURIN_21 = Output(0, "javac 21.0.5")
LEGACY_8 = Output(0, "javac 1.8.0_392")


class TestJavacMajor:
    def test_modern_version(self):
        assert core.javac_major("javac 21.0.5") == 21

    def test_early_access_version_without_minor(self):
        assert core.javac_major("javac 25") == 25

    def test_legacy_scheme_reads_as_the_minor(self):
        assert core.javac_major("javac 1.8.0_392") == 8

    def test_unreadable_output(self):
        assert core.javac_major("command not found") is None


class TestJdkCheck:
    def test_required_major_passes(self):
        check = core.jdk_check(TEMURIN_21)

        assert check.ok
        assert check.detail == "javac 21.0.5"

    def test_other_major_fails_with_fix(self):
        check = core.jdk_check(LEGACY_8)

        assert not check.ok
        assert check.detail == "found JDK 8, need 21"
        assert check.fix == "brew install --cask temurin@21"

    def test_missing_javac_fails(self):
        assert core.jdk_check(None).detail == "javac not on PATH"

    def test_failing_javac_fails_even_with_a_matching_output(self):
        check = core.jdk_check(Output(1, "javac 21.0.5"))

        assert not check.ok
        assert check.detail == "javac -version exited 1"


class TestToolCheck:
    def test_strips_the_prefix(self):
        check = core.tool_check("git", Output(0, "git version 2.50"), "fix", "git version ")

        assert check == Check("git", True, "2.50")

    def test_missing_tool_fails_with_fix(self):
        assert core.tool_check("uv", None, "brew install uv") == Check(
            "uv", False, "not found", "brew install uv"
        )

    def test_nonzero_exit_fails_with_fix(self):
        check = core.tool_check("uv", Output(2, "uv 0.9"), "brew install uv")

        assert check == Check("uv", False, "--version exited 2", "brew install uv")


class TestReport:
    def test_passing_row(self):
        assert core.format_row(Check("git", True, "2.50")) == "✓ git          2.50"

    def test_failing_row_names_its_fix(self):
        row = core.format_row(Check("uv", False, "not found", "brew install uv"))

        assert row == "✗ uv           not found — brew install uv"

    def test_failing_row_without_fix(self):
        assert core.format_row(Check("x", False, "bad")) == "✗ x            bad"

    def test_one_row_per_check(self):
        assert len(core.report([Check("a", True, ""), Check("b", False, "", "f")])) == 2

    def test_exit_code_is_one_when_a_check_fails(self):
        assert core.exit_code([Check("a", True, ""), Check("b", False, "")]) == 1

    def test_exit_code_is_zero_when_all_pass(self):
        assert core.exit_code([Check("a", True, "")]) == 0


class TestCompileSdk:
    def test_parsed_from_android_config(self):
        assert (
            core.compile_sdk(
                "    const val CompileSdk: Int = 37\n    const val TargetSdk: Int = CompileSdk"
            )
            == 37
        )

    def test_absent(self):
        assert core.compile_sdk("const val TargetSdk: Int = 36") is None

    def test_malformed(self):
        assert core.compile_sdk("const val CompileSdk: Int = thirty-seven") is None


class TestSdkCheck:
    def test_installed_platform_passes(self):
        assert core.sdk_check("/sdk", 37, ["android-36", "android-37"]).ok

    def test_minor_release_naming_passes(self):
        assert core.sdk_check("/sdk", 37, ["android-37.0"]).ok

    def test_other_platform_does_not_count(self):
        assert not core.sdk_check("/sdk", 37, ["android-37.2", "android-36"]).ok

    def test_missing_platform_fails_with_sdkmanager_fix(self):
        check = core.sdk_check("/sdk", 37, [])

        assert not check.ok
        assert check.fix == 'sdkmanager "platforms;android-37"'

    def test_missing_sdk_fails_with_sdk_fix(self):
        check = core.sdk_check(None, 37, [])

        assert not check.ok
        assert check.fix == core.SDK_FIX

    def test_unknown_compile_sdk_fails_without_crash(self):
        check = core.sdk_check("/sdk", None, ["android-37"])

        assert not check.ok
        assert "CompileSdk" in check.detail

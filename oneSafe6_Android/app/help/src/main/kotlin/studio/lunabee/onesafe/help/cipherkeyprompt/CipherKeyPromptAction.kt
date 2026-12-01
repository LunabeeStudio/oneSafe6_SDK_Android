package studio.lunabee.onesafe.help.cipherkeyprompt

sealed interface CipherKeyPromptAction {
    data class KeyChanged(val key: String) : CipherKeyPromptAction

    data object Confirm : CipherKeyPromptAction

    data class OpenDatabaseFailed(val error: Throwable?) : CipherKeyPromptAction

    data object WhyKeyMissingClicked : CipherKeyPromptAction

    data object LostKeyClicked : CipherKeyPromptAction

    data object FinishSetupDatabaseEncryption : CipherKeyPromptAction

    data class FinishSetupDatabaseEncryptionFailed(val error: Throwable?) : CipherKeyPromptAction

    data object FinishSetupDatabaseEncryptionCanceled : CipherKeyPromptAction

    data object OpenDiscord : CipherKeyPromptAction

    data object DialogDismissed : CipherKeyPromptAction

    data object ExitToMain : CipherKeyPromptAction
}

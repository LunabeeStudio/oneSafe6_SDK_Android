package studio.lunabee.onesafe.help.cipherkeyprompt

import androidx.compose.runtime.Stable
import studio.lunabee.compose.core.LbcTextSpec
import studio.lunabee.compose.presenter.PresenterUiState
import studio.lunabee.onesafe.commonui.dialog.DialogState

@Stable
data class CipherKeyPromptUiState(
    val key: String,
    val openDatabaseResult: OpenDatabaseState,
    val dialogState: DialogState?,
    val keyChanged: (String) -> Unit,
    val confirm: () -> Unit,
    val whyKeyMissingClicked: () -> Unit,
    val lostKeyClicked: () -> Unit,
) : PresenterUiState {

    sealed interface OpenDatabaseState {
        data object Idle : OpenDatabaseState

        data class Error(val description: LbcTextSpec?) : OpenDatabaseState

        data object Loading : OpenDatabaseState
    }
}

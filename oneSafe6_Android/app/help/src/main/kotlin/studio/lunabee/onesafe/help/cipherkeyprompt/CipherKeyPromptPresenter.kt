package studio.lunabee.onesafe.help.cipherkeyprompt

import androidx.compose.runtime.Composable
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import studio.lunabee.compose.presenter.LBFactorySinglePresenter
import javax.inject.Inject

/**
 * CipherKeyPromptPresenter
 *
 * @see CipherKeyPromptReducer
 * @see CipherKeyPromptUiState
 * @see CipherKeyPromptAction
 * @see CipherKeyPromptNavigation
 */
@HiltViewModel
class CipherKeyPromptPresenter @Inject constructor(
    reducerFactory: CipherKeyPromptReducerFactory,
) : LBFactorySinglePresenter<CipherKeyPromptUiState, CipherKeyPromptNavigation, CipherKeyPromptAction>(
    reducerFactory = reducerFactory,
) {

    init {
        // TODO <cipher> add test which call FinishSetupDatabaseEncryption
        // Try to run FinishSetupDatabaseEncryption in case something went wrong during restart
        // Run once: finishMigrationIfNeeded holds no lock, a re-run on configuration change could migrate concurrently
        emitUserAction(CipherKeyPromptAction.FinishSetupDatabaseEncryption)
    }

    override val flows: List<Flow<CipherKeyPromptAction>> = emptyList()

    override fun getInitialState(): CipherKeyPromptUiState = CipherKeyPromptUiState(
        key = "",
        openDatabaseResult = CipherKeyPromptUiState.OpenDatabaseState.Idle,
        dialogState = null,
        keyChanged = { key -> emitUserAction(CipherKeyPromptAction.KeyChanged(key)) },
        confirm = { emitUserAction(CipherKeyPromptAction.Confirm) },
        whyKeyMissingClicked = { emitUserAction(CipherKeyPromptAction.WhyKeyMissingClicked) },
        lostKeyClicked = { emitUserAction(CipherKeyPromptAction.LostKeyClicked) },
    )

    override val content: @Composable (CipherKeyPromptUiState) -> Unit = { CipherKeyPromptScreen(it) }
}

package studio.lunabee.onesafe.help.cipherkeyprompt

import android.app.Activity
import android.content.Intent
import androidx.core.net.toUri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.last
import studio.lunabee.compose.core.LbcTextSpec
import studio.lunabee.compose.presenter.GenerateReducerFactory
import studio.lunabee.compose.presenter.LBSingleReducer
import studio.lunabee.compose.presenter.ReduceResult
import studio.lunabee.compose.presenter.asResult
import studio.lunabee.compose.presenter.withSideEffect
import studio.lunabee.core.model.LBResult
import studio.lunabee.loading.LoadingManager
import studio.lunabee.logger.LBLogger
import studio.lunabee.onesafe.commonui.CommonUiConstants
import studio.lunabee.onesafe.commonui.OSString
import studio.lunabee.onesafe.commonui.dialog.DialogAction
import studio.lunabee.onesafe.commonui.dialog.ErrorDialogState
import studio.lunabee.onesafe.commonui.dialog.OverEncryptionCanceledDialogState
import studio.lunabee.onesafe.commonui.error.description
import studio.lunabee.onesafe.domain.usecase.authentication.FinishSetupDatabaseEncryptionUseCase
import studio.lunabee.onesafe.domain.usecase.authentication.SetDatabaseKeyUseCase

private val logger = LBLogger.get<CipherKeyPromptReducer>()

@GenerateReducerFactory
class CipherKeyPromptReducer(
    override val coroutineScope: CoroutineScope,
    override val emitUserAction: (CipherKeyPromptAction) -> Unit,
    private val loadingManager: LoadingManager,
    private val setDatabaseKeyUseCase: SetDatabaseKeyUseCase,
    private val finishSetupDatabaseEncryptionUseCase: FinishSetupDatabaseEncryptionUseCase,
) : LBSingleReducer<CipherKeyPromptUiState, CipherKeyPromptNavigation, CipherKeyPromptAction>() {
    override suspend fun reduce(
        actualState: CipherKeyPromptUiState,
        action: CipherKeyPromptAction,
        performNavigation: (CipherKeyPromptNavigation.() -> Unit) -> Unit,
        useActivity: (suspend (Activity) -> Unit) -> Unit,
    ): ReduceResult<CipherKeyPromptUiState> = when (action) {
        is CipherKeyPromptAction.KeyChanged -> actualState.copy(
            key = action.key,
            openDatabaseResult = CipherKeyPromptUiState.OpenDatabaseState.Idle,
        ).asResult()

        CipherKeyPromptAction.Confirm -> actualState withSideEffect {
            setDatabaseKey(actualState.key, performNavigation)
        }

        is CipherKeyPromptAction.OpenDatabaseFailed -> actualState.copy(
            openDatabaseResult = CipherKeyPromptUiState.OpenDatabaseState.Error(action.error.description()),
        ).asResult()

        CipherKeyPromptAction.WhyKeyMissingClicked -> actualState withSideEffect {
            performNavigation { navigateToWhyKeyMissing() }
        }

        CipherKeyPromptAction.LostKeyClicked -> actualState withSideEffect {
            performNavigation { navigateToLostKey() }
        }

        CipherKeyPromptAction.FinishSetupDatabaseEncryption -> actualState withSideEffect {
            finishSetupDatabaseEncryption(performNavigation)
        }

        is CipherKeyPromptAction.FinishSetupDatabaseEncryptionFailed -> actualState.copy(
            dialogState = ErrorDialogState(
                error = action.error,
                actions = listOf(
                    DialogAction(
                        text = LbcTextSpec.StringResource(OSString.finishSetupDatabase_canceledDialog_button_discord),
                        onClick = { emitUserAction(CipherKeyPromptAction.OpenDiscord) },
                    ),
                    DialogAction(
                        text = LbcTextSpec.StringResource(OSString.common_ok),
                        onClick = { emitUserAction(CipherKeyPromptAction.DialogDismissed) },
                    ),
                ),
                dismiss = { emitUserAction(CipherKeyPromptAction.DialogDismissed) },
            ),
        ).asResult()

        CipherKeyPromptAction.FinishSetupDatabaseEncryptionCanceled -> actualState.copy(
            dialogState = OverEncryptionCanceledDialogState(
                onClose = { emitUserAction(CipherKeyPromptAction.ExitToMain) },
                onOpenDiscord = { emitUserAction(CipherKeyPromptAction.OpenDiscord) },
            ),
        ).asResult()

        CipherKeyPromptAction.OpenDiscord -> actualState withSideEffect {
            useActivity { activity ->
                activity.startActivity(Intent(Intent.ACTION_VIEW, CommonUiConstants.ExternalLink.Discord.toUri()))
            }
        }

        CipherKeyPromptAction.DialogDismissed -> actualState.copy(dialogState = null).asResult()

        CipherKeyPromptAction.ExitToMain -> actualState withSideEffect {
            performNavigation { exitToMain() }
        }
    }

    private suspend fun setDatabaseKey(
        key: String,
        performNavigation: (CipherKeyPromptNavigation.() -> Unit) -> Unit,
    ) {
        loadingManager.startLoading()
        when (val result = setDatabaseKeyUseCase(key)) {
            is LBResult.Failure -> {
                loadingManager.stopLoading()
                emitUserAction(CipherKeyPromptAction.OpenDatabaseFailed(result.throwable))
            }

            // Don't stop loading, let the app restart
            is LBResult.Success -> performNavigation { exitToMain() }
        }
    }

    private suspend fun finishSetupDatabaseEncryption(
        performNavigation: (CipherKeyPromptNavigation.() -> Unit) -> Unit,
    ) {
        loadingManager.withLoading {
            when (val result = finishSetupDatabaseEncryptionUseCase().last().asResult()) {
                is LBResult.Failure -> {
                    logger.e("Failed to finish database setup", result.throwable)
                    emitUserAction(CipherKeyPromptAction.FinishSetupDatabaseEncryptionFailed(result.throwable))
                }

                is LBResult.Success -> when (result.successData) {
                    FinishSetupDatabaseEncryptionUseCase.SuccessState.Noop -> Unit

                    FinishSetupDatabaseEncryptionUseCase.SuccessState.Success -> {
                        logger.i("Database encryption setup succeed")
                        performNavigation { exitToMain() }
                    }

                    FinishSetupDatabaseEncryptionUseCase.SuccessState.Canceled ->
                        emitUserAction(CipherKeyPromptAction.FinishSetupDatabaseEncryptionCanceled)
                }
            }
        }
    }
}

/*
 * Copyright (c) 2026 Lunabee Studio
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package studio.lunabee.onesafe.importexport.settings

import android.app.Activity
import kotlinx.coroutines.CoroutineScope
import studio.lunabee.compose.presenter.GenerateReducerFactory
import studio.lunabee.compose.presenter.LBSingleReducer
import studio.lunabee.compose.presenter.ReduceResult
import studio.lunabee.compose.presenter.asResult
import studio.lunabee.compose.presenter.withSideEffect
import studio.lunabee.core.model.LBFlowResult
import studio.lunabee.core.model.LBResult
import studio.lunabee.logger.LBLogger
import studio.lunabee.logger.e
import studio.lunabee.onesafe.commonui.OSString
import studio.lunabee.onesafe.commonui.snackbar.ErrorSnackbarState
import studio.lunabee.compose.core.LbcTextSpec
import studio.lunabee.onesafe.error.OSDriveError
import studio.lunabee.onesafe.importexport.GoogleDriveHelper
import studio.lunabee.onesafe.importexport.dialog.ConfirmDeleteLocalBackupsDialogState
import studio.lunabee.onesafe.importexport.usecase.DeleteCloudBackupsLocallyUseCase
import studio.lunabee.onesafe.importexport.usecase.OpenAndroidInternalBackupStorageUseCase
import studio.lunabee.onesafe.importexport.usecase.SetAutoBackupSettingUseCase
import studio.lunabee.onesafe.importexport.usecase.SetKeepLocalBackupUseCase
import studio.lunabee.onesafe.importexport.usecase.SetupAndSyncCloudBackupUseCase
import studio.lunabee.onesafe.importexport.usecase.UpdateAutoBackUpsMaxNumberUseCase
import studio.lunabee.onesafe.importexport.worker.AutoBackupWorkersHelper

private val logger = LBLogger.get<AutoBackupSettingsReducer>()

@GenerateReducerFactory
class AutoBackupSettingsReducer(
    override val coroutineScope: CoroutineScope,
    override val emitUserAction: (AutoBackupSettingsAction) -> Unit,
    private val setSettings: SetAutoBackupSettingUseCase,
    private val autoBackupWorkersHelper: AutoBackupWorkersHelper,
    private val setKeepLocalBackupUseCase: SetKeepLocalBackupUseCase,
    private val updateAutoBackUpsMaxNumberUseCase: UpdateAutoBackUpsMaxNumberUseCase,
    private val deleteCloudBackupsLocallyUseCase: DeleteCloudBackupsLocallyUseCase,
    private val setupCloudBackupUseCase: SetupAndSyncCloudBackupUseCase,
    private val openInternalBackupStorageUseCase: OpenAndroidInternalBackupStorageUseCase,
) : LBSingleReducer<AutoBackupSettingsUiState, AutoBackupSettingsNavScope, AutoBackupSettingsAction>() {
    override suspend fun reduce(
        actualState: AutoBackupSettingsUiState,
        action: AutoBackupSettingsAction,
        performNavigation: (AutoBackupSettingsNavScope.() -> Unit) -> Unit,
        useActivity: (suspend (Activity) -> Unit) -> Unit,
    ): ReduceResult<AutoBackupSettingsUiState> = when (action) {
        is AutoBackupSettingsAction.SettingsLoaded -> actualState.copy(settings = action.settings).asResult()

        AutoBackupSettingsAction.NavigateBack -> actualState withSideEffect {
            performNavigation { navigateBack() }
        }

        is AutoBackupSettingsAction.NavigateToRestoreBackup -> actualState withSideEffect {
            performNavigation { navigateToRestoreBackup(action.backupId) }
        }

        AutoBackupSettingsAction.ToggleAutoBackup -> actualState withSideEffect {
            when (val result = setSettings.toggleAutoBackupSettings()) {
                is LBResult.Failure -> emitUserAction(AutoBackupSettingsAction.ShowErrorThrowable(result.throwable))

                is LBResult.Success -> if (result.successData) {
                    autoBackupWorkersHelper.start(synchronizeCloudFirst = false)
                } else {
                    autoBackupWorkersHelper.cancel()
                }
            }
        }

        is AutoBackupSettingsAction.SetAutoBackupFrequency -> actualState withSideEffect {
            setSettings.setAutoBackupFrequency(action.frequency.repeat)
            autoBackupWorkersHelper.start(synchronizeCloudFirst = false)
        }

        is AutoBackupSettingsAction.SetAutoBackupMaxNumber -> actualState withSideEffect {
            // We don't care about the result
            updateAutoBackUpsMaxNumberUseCase(action.maxNumber.value).collect { }
        }

        AutoBackupSettingsAction.ToggleKeepLocalBackup -> toggleKeepLocalBackup(actualState)

        AutoBackupSettingsAction.ConfirmDeleteLocalBackups -> actualState.copy(dialogState = null) withSideEffect {
            setKeepLocalBackupUseCase(false)
        }

        is AutoBackupSettingsAction.SetupCloudBackup -> actualState withSideEffect {
            setupCloudBackup(action.accountName)
        }

        AutoBackupSettingsAction.DisableCloudBackup -> actualState withSideEffect {
            setSettings.setCloudBackupEnabled(false)
            deleteCloudBackupsLocallyUseCase()
        }

        is AutoBackupSettingsAction.CloudLoading -> actualState.copy(isCloudLoading = action.isLoading).asResult()

        is AutoBackupSettingsAction.RequestDriveAuthorization ->
            actualState.copy(authorizeDriveIntent = action.authorizeIntent).asResult()

        is AutoBackupSettingsAction.DriveAuthorizeResult -> actualState.copy(
            authorizeDriveIntent = null,
            isCloudLoading = action.isAuthorized,
        ) withSideEffect {
            if (action.isAuthorized) finalizeCloudBackupEnable()
        }

        is AutoBackupSettingsAction.ShowError ->
            actualState.copy(snackbarState = ErrorSnackbarState(action.message, ::dismissSnackbar)).asResult()

        is AutoBackupSettingsAction.ShowErrorThrowable ->
            actualState.copy(snackbarState = ErrorSnackbarState(action.error, ::dismissSnackbar)).asResult()

        AutoBackupSettingsAction.SnackbarShown -> actualState.copy(snackbarState = null).asResult()

        AutoBackupSettingsAction.DialogDismissed -> actualState.copy(dialogState = null).asResult()

        AutoBackupSettingsAction.OpenFileManager -> actualState withSideEffect {
            useActivity { activity ->
                if (!openInternalBackupStorageUseCase(activity)) {
                    emitUserAction(
                        AutoBackupSettingsAction.ShowError(
                            LbcTextSpec.StringResource(OSString.common_error_noFileManager),
                        ),
                    )
                }
            }
        }
    }

    private fun toggleKeepLocalBackup(actualState: AutoBackupSettingsUiState): ReduceResult<AutoBackupSettingsUiState> {
        val settings = actualState.settings
        return if (settings != null && settings.hasBackup && settings.isKeepLocalBackupEnabled) {
            actualState.copy(
                dialogState = ConfirmDeleteLocalBackupsDialogState(
                    confirm = { emitUserAction(AutoBackupSettingsAction.ConfirmDeleteLocalBackups) },
                    dismiss = { emitUserAction(AutoBackupSettingsAction.DialogDismissed) },
                ),
            ).asResult()
        } else {
            actualState withSideEffect {
                setKeepLocalBackupUseCase(settings?.isKeepLocalBackupEnabled != true)
                autoBackupWorkersHelper.start(synchronizeCloudFirst = false)
            }
        }
    }

    private suspend fun setupCloudBackup(accountName: String) {
        setupCloudBackupUseCase(accountName).collect { result ->
            when (result) {
                is LBFlowResult.Loading -> emitUserAction(AutoBackupSettingsAction.CloudLoading(true))

                is LBFlowResult.Failure -> {
                    val error = result.throwable as? OSDriveError
                    if (error?.code == OSDriveError.Code.DRIVE_AUTHENTICATION_REQUIRED) {
                        when (val authIntentRes = GoogleDriveHelper.getAuthorizationIntent(error)) {
                            is LBResult.Failure -> {
                                emitUserAction(AutoBackupSettingsAction.CloudLoading(false))
                                emitUserAction(AutoBackupSettingsAction.ShowErrorThrowable(result.throwable))
                            }

                            is LBResult.Success -> emitUserAction(
                                AutoBackupSettingsAction.RequestDriveAuthorization(authIntentRes.successData),
                            )
                        }
                    } else {
                        error?.let(logger::e)
                        emitUserAction(AutoBackupSettingsAction.CloudLoading(false))
                        emitUserAction(AutoBackupSettingsAction.ShowErrorThrowable(result.throwable))
                    }
                }

                is LBFlowResult.Success -> finalizeCloudBackupEnable()
            }
        }
    }

    private suspend fun finalizeCloudBackupEnable() {
        emitUserAction(AutoBackupSettingsAction.CloudLoading(false))
        setSettings.setCloudBackupEnabled(true)
        autoBackupWorkersHelper.start(synchronizeCloudFirst = true)
    }

    private fun dismissSnackbar() {
        emitUserAction(AutoBackupSettingsAction.SnackbarShown)
    }
}

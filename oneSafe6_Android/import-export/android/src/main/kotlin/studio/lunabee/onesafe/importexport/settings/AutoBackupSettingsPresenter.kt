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

import androidx.compose.runtime.Composable
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import studio.lunabee.compose.presenter.LBFactorySinglePresenter
import studio.lunabee.onesafe.domain.common.FeatureFlags
import studio.lunabee.onesafe.importexport.model.CloudInfo
import studio.lunabee.onesafe.importexport.model.LatestBackups
import studio.lunabee.onesafe.importexport.settings.backupnumber.AutoBackupMaxNumber
import studio.lunabee.onesafe.importexport.usecase.GetAutoBackupSettingUseCase
import studio.lunabee.onesafe.importexport.usecase.GetCloudInfoUseCase
import studio.lunabee.onesafe.importexport.usecase.GetLatestBackupUseCase
import studio.lunabee.onesafe.importexport.usecase.HasBackupUseCase
import javax.inject.Inject
import kotlin.time.Duration

/**
 * AutoBackupSettingsPresenter
 *
 * @see AutoBackupSettingsReducer
 * @see AutoBackupSettingsUiState
 * @see AutoBackupSettingsAction
 * @see AutoBackupSettingsNavScope
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AutoBackupSettingsPresenter @Inject constructor(
    getSettings: GetAutoBackupSettingUseCase,
    getLatestBackupUseCase: GetLatestBackupUseCase,
    getCloudInfoUseCase: GetCloudInfoUseCase,
    hasBackupUseCase: HasBackupUseCase,
    private val featureFlags: FeatureFlags,
    reducerFactory: AutoBackupSettingsReducerFactory,
) : LBFactorySinglePresenter<AutoBackupSettingsUiState, AutoBackupSettingsNavScope, AutoBackupSettingsAction>(
    reducerFactory = reducerFactory,
) {

    override val flows: List<Flow<AutoBackupSettingsAction>> = listOf(
        getSettings
            .autoBackupEnabled()
            .flatMapLatest { enabled ->
                if (enabled) {
                    combine(
                        getSettings.autoBackupFrequencyFlow(),
                        getLatestBackupUseCase.flow(),
                        getSettings.cloudBackupEnabled(),
                        getSettings.keepLocalBackupEnabled(),
                        getCloudInfoUseCase.current(),
                        hasBackupUseCase(),
                        getSettings.autoBackupMaxNumberFlow(),
                    ) { values ->
                        val cloudInfo = values[4] as CloudInfo
                        AutoBackupSettings(
                            isAutoBackupEnabled = true,
                            autoBackupFrequency = AutoBackupFrequency.valueForDuration(values[0] as Duration),
                            autoBackupMaxNumber = AutoBackupMaxNumber.valueForInt(values[6] as Int),
                            latestBackups = values[1] as LatestBackups?,
                            isCloudBackupEnabled = values[2] as Boolean,
                            isKeepLocalBackupEnabled = values[3] as Boolean,
                            hasBackup = values[5] as Boolean,
                            driveUri = cloudInfo.folderURI,
                            driveAccount = cloudInfo.driveAccount,
                        )
                    }
                } else {
                    flowOf(AutoBackupSettings.disabled())
                }
            }.map(AutoBackupSettingsAction::SettingsLoaded),
    )

    override fun getInitialState(): AutoBackupSettingsUiState = AutoBackupSettingsUiState(
        settings = null,
        isCloudLoading = false,
        featureFlagCloudBackup = featureFlags.cloudBackup(),
        dialogState = null,
        snackbarState = null,
        authorizeDriveIntent = null,
        navigateBack = { emitUserAction(AutoBackupSettingsAction.NavigateBack) },
        navigateToRestoreBackup = { backupId ->
            emitUserAction(AutoBackupSettingsAction.NavigateToRestoreBackup(backupId))
        },
        toggleAutoBackup = { emitUserAction(AutoBackupSettingsAction.ToggleAutoBackup) },
        setAutoBackupFrequency = { emitUserAction(AutoBackupSettingsAction.SetAutoBackupFrequency(it)) },
        setAutoBackupMaxNumber = { emitUserAction(AutoBackupSettingsAction.SetAutoBackupMaxNumber(it)) },
        toggleKeepLocalBackup = { emitUserAction(AutoBackupSettingsAction.ToggleKeepLocalBackup) },
        setupCloudBackup = { accountName -> emitUserAction(AutoBackupSettingsAction.SetupCloudBackup(accountName)) },
        disableCloudBackup = { emitUserAction(AutoBackupSettingsAction.DisableCloudBackup) },
        driveAuthorizeResult = { isAuthorized ->
            emitUserAction(AutoBackupSettingsAction.DriveAuthorizeResult(isAuthorized))
        },
        showError = { message -> emitUserAction(AutoBackupSettingsAction.ShowError(message)) },
        snackbarShown = { emitUserAction(AutoBackupSettingsAction.SnackbarShown) },
        openFileManager = { emitUserAction(AutoBackupSettingsAction.OpenFileManager) },
    )

    override val content: @Composable (AutoBackupSettingsUiState) -> Unit = { AutoBackupSettingsScreen(it) }
}

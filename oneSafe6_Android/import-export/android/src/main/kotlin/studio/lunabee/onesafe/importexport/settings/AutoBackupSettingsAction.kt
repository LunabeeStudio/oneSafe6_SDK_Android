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

import android.content.Intent
import studio.lunabee.compose.core.LbcTextSpec
import studio.lunabee.onesafe.importexport.settings.backupnumber.AutoBackupMaxNumber

sealed interface AutoBackupSettingsAction {
    data class SettingsLoaded(val settings: AutoBackupSettings) : AutoBackupSettingsAction

    data object NavigateBack : AutoBackupSettingsAction

    data class NavigateToRestoreBackup(val backupId: String) : AutoBackupSettingsAction

    data object ToggleAutoBackup : AutoBackupSettingsAction

    data class SetAutoBackupFrequency(val frequency: AutoBackupFrequency) : AutoBackupSettingsAction

    data class SetAutoBackupMaxNumber(val maxNumber: AutoBackupMaxNumber) : AutoBackupSettingsAction

    data object ToggleKeepLocalBackup : AutoBackupSettingsAction

    data object ConfirmDeleteLocalBackups : AutoBackupSettingsAction

    data class SetupCloudBackup(val accountName: String) : AutoBackupSettingsAction

    data object DisableCloudBackup : AutoBackupSettingsAction

    data class CloudLoading(val isLoading: Boolean) : AutoBackupSettingsAction

    data class RequestDriveAuthorization(val authorizeIntent: Intent) : AutoBackupSettingsAction

    data class DriveAuthorizeResult(val isAuthorized: Boolean) : AutoBackupSettingsAction

    data class ShowError(val message: LbcTextSpec) : AutoBackupSettingsAction

    data class ShowErrorThrowable(val error: Throwable?) : AutoBackupSettingsAction

    data object SnackbarShown : AutoBackupSettingsAction

    data object DialogDismissed : AutoBackupSettingsAction

    data object OpenFileManager : AutoBackupSettingsAction
}

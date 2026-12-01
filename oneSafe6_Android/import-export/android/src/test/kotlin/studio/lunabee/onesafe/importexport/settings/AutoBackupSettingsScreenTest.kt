/*
 * Copyright (c) 2023 Lunabee Studio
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
 *
 * Created by Lunabee Studio / Date - 11/24/2023 - for the oneSafe6 SDK.
 * Last modified 11/24/23, 2:34 PM
 */

package studio.lunabee.onesafe.importexport.settings

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.ComposeUiTest
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.threeten.extra.MutableClock
import studio.lunabee.compose.core.LbcTextSpec
import studio.lunabee.onesafe.commonui.dialog.DialogState
import studio.lunabee.onesafe.commonui.dialog.ErrorDialogState
import studio.lunabee.onesafe.commonui.snackbar.ErrorSnackbarState
import studio.lunabee.onesafe.domain.model.uri.OSUri
import studio.lunabee.onesafe.importexport.model.CloudBackup
import studio.lunabee.onesafe.importexport.model.LatestBackups
import studio.lunabee.onesafe.importexport.settings.backupnumber.AutoBackupMaxNumber
import studio.lunabee.onesafe.model.OSSwitchState
import studio.lunabee.onesafe.test.OSComposeUnitTest
import studio.lunabee.onesafe.test.page.assertShown
import studio.lunabee.onesafe.test.firstSafeId
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.toKotlinInstant

class AutoBackupSettingsScreenTest : OSComposeUnitTest() {

    private val testClock = MutableClock.epochUTC()
    private val navigationCalls: MutableList<String> = mutableListOf()
    private val navScope: AutoBackupSettingsNavScope = object : AutoBackupSettingsNavScope {
        override val navigateBack: () -> Unit = { navigationCalls += "navigateBack" }
        override val navigateToRestoreBackup: (String) -> Unit = { navigationCalls += "navigateToRestoreBackup:$it" }
    }

    @Test
    fun cloud_loading_test() {
        setScreen(
            cloudBackupEnabledState = OSSwitchState.Loading,
        ) {
            AutoBackupSettingsPage(this).assertLoadingSwitchShown()
        }
    }

    @Test
    fun error_snackbar_test() {
        setScreen(
            errorSnackbarState = ErrorSnackbarState(LbcTextSpec.Raw("error"), {}),
        ) {
            AutoBackupSettingsPage(this).assertTextShown("error")
        }
    }

    @Test
    fun feedback_snackbar_test() {
        setScreen(
            latestBackup = null,
        ) {
            val page = AutoBackupSettingsPage(this).assertShown()
            page.restoreWithoutBackup()
            page.assertNoBackupMessageShown()
        }
    }

    @Test
    fun show_access_cloud_test() {
        val driveUri: MutableStateFlow<OSUri?> = MutableStateFlow(null)
        setScreen(
            driveUri = driveUri,
        ) {
            val page = AutoBackupSettingsPage(this).assertShown()
            page.assertDriveAccessAbsent()
            driveUri.value = OSUri("uri")
            page.assertDriveAccessShown()
        }
    }

    @Test
    fun show_dialog_test() {
        val dialogState: MutableStateFlow<DialogState?> = MutableStateFlow(null)
        setScreen(
            dialogState = dialogState,
        ) {
            val page = AutoBackupSettingsPage(this).assertShown()
            page.assertNoDialog()
            dialogState.value = ErrorDialogState(null, emptyList()) {}
            page.assertDialogShown()
        }
    }

    @Test
    fun navigate_back_test() {
        reduce(AutoBackupSettingsAction.NavigateBack)
        assertEquals(listOf("navigateBack"), navigationCalls)
    }

    @Test
    fun navigate_to_restore_backup_test() {
        reduce(AutoBackupSettingsAction.NavigateToRestoreBackup("backupId"))
        assertEquals(listOf("navigateToRestoreBackup:backupId"), navigationCalls)
    }

    private fun reduce(action: AutoBackupSettingsAction) {
        runTest {
            val reducer = AutoBackupSettingsReducer(
                coroutineScope = CoroutineScope(coroutineContext),
                emitUserAction = {},
                setSettings = mockk(),
                autoBackupWorkersHelper = mockk(),
                setKeepLocalBackupUseCase = mockk(),
                updateAutoBackUpsMaxNumberUseCase = mockk(),
                deleteCloudBackupsLocallyUseCase = mockk(),
                setupCloudBackupUseCase = mockk(),
                openInternalBackupStorageUseCase = mockk(),
            )
            reducer.reduce(
                actualState = autoBackupSettingsUiState(
                    backup = null,
                    cloudBackupEnabledState = OSSwitchState.False,
                    driveUri = null,
                    dialogState = null,
                    snackbarState = null,
                ),
                action = action,
                performNavigation = { navigate -> navScope.navigate() },
                useActivity = {},
            ).sideEffect?.invoke()
        }
    }

    private fun setScreen(
        cloudBackupEnabledState: OSSwitchState = OSSwitchState.True,
        errorSnackbarState: ErrorSnackbarState? = null,
        driveUri: StateFlow<OSUri?> = MutableStateFlow(OSUri("")),
        dialogState: StateFlow<DialogState?> = MutableStateFlow(null),
        latestBackup: CloudBackup? = CloudBackup("", "", Instant.now(testClock).toKotlinInstant(), firstSafeId),
        block: ComposeUiTest.() -> Unit,
    ) {
        runComposeTest {
            setContent {
                val dialog by dialogState.collectAsState()
                val uri by driveUri.collectAsState()
                AutoBackupSettingsScreen(
                    uiState = autoBackupSettingsUiState(
                        backup = latestBackup,
                        cloudBackupEnabledState = cloudBackupEnabledState,
                        driveUri = uri,
                        dialogState = dialog,
                        snackbarState = errorSnackbarState,
                    ),
                )
            }
            block()
        }
    }

    private fun autoBackupSettingsUiState(
        backup: CloudBackup?,
        cloudBackupEnabledState: OSSwitchState,
        driveUri: OSUri?,
        dialogState: DialogState?,
        snackbarState: ErrorSnackbarState?,
    ) = AutoBackupSettingsUiState(
        settings = AutoBackupSettings(
            isAutoBackupEnabled = true,
            autoBackupFrequency = AutoBackupFrequency.DAILY,
            autoBackupMaxNumber = AutoBackupMaxNumber.FIVE,
            latestBackups = LatestBackups(local = null, cloud = backup),
            isCloudBackupEnabled = cloudBackupEnabledState == OSSwitchState.True,
            isKeepLocalBackupEnabled = true,
            hasBackup = backup != null,
            driveUri = driveUri,
            driveAccount = "",
        ),
        isCloudLoading = cloudBackupEnabledState == OSSwitchState.Loading,
        featureFlagCloudBackup = true,
        dialogState = dialogState,
        snackbarState = snackbarState,
        authorizeDriveIntent = null,
        navigateBack = {},
        navigateToRestoreBackup = {},
        toggleAutoBackup = {},
        setAutoBackupFrequency = {},
        setAutoBackupMaxNumber = {},
        toggleKeepLocalBackup = {},
        setupCloudBackup = {},
        disableCloudBackup = {},
        driveAuthorizeResult = {},
        showError = {},
        snackbarShown = {},
        openFileManager = {},
    )
}

/*
 * Copyright (c) 2026-2026 Lunabee Studio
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
 * Created by Lunabee Studio / Date - 11/11/2026 - for the oneSafe6 SDK.
 * Last modified 11/11/26, 10:00 AM
 */

package studio.lunabee.onesafe.importexport.settings

import androidx.annotation.StringRes
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDialog
import studio.lunabee.onesafe.commonui.OSString
import studio.lunabee.onesafe.test.page.OSScreenPage
import studio.lunabee.onesafe.ui.UiConstants

@OptIn(ExperimentalTestApi::class)
class AutoBackupSettingsPage(ui: ComposeUiTest) : OSScreenPage(ui, UiConstants.TestTag.Screen.AutoBackupSettingsScreen) {

    fun assertLoadingSwitchShown() {
        awaitTag(UiConstants.TestTag.Item.LoadingSwitch)
    }

    fun assertTextShown(text: String) {
        plainTextMatcher(text).await()
    }

    /**
     * The screen is a lazy list: its cards exist only once scrolled to.
     */
    fun assertDriveAccessAbsent() {
        scrollToText(OSString.settings_autoBackupScreen_saveAccess_title)
        awaitTextGone(OSString.settings_autoBackupScreen_saveAccess_GoogleDriveSaves)
    }

    fun assertDriveAccessShown() {
        scrollToText(OSString.settings_autoBackupScreen_saveAccess_GoogleDriveSaves)
        awaitText(OSString.settings_autoBackupScreen_saveAccess_GoogleDriveSaves)
    }

    fun restoreWithoutBackup() {
        scrollToText(OSString.settings_autoBackupScreen_restore_button)
        clickText(OSString.settings_autoBackupScreen_restore_button)
    }

    fun assertNoBackupMessageShown() {
        awaitText(OSString.settings_autoBackupScreen_restore_noBackupMessage).assertIsDisplayed()
    }

    fun assertNoDialog() {
        isDialog().awaitGone()
    }

    fun assertDialogShown() {
        isDialog().await()
    }

    private fun scrollToText(@StringRes id: Int) {
        scrollTagToText(UiConstants.TestTag.ScrollableContent.AutoBackupSettingsLazyColumn, id)
    }
}

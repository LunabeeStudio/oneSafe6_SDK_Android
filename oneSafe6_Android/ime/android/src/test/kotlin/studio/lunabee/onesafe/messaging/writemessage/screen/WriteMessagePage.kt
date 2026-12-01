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

package studio.lunabee.onesafe.messaging.writemessage.screen

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import studio.lunabee.onesafe.commonui.OSString
import studio.lunabee.onesafe.test.page.OSPage
import studio.lunabee.onesafe.ui.UiConstants

@OptIn(ExperimentalTestApi::class)
class WriteMessagePage(ui: ComposeUiTest) : OSPage(ui) {

    fun assertTextShown(text: String) {
        plainTextMatcher(text).await().assertIsDisplayed()
    }

    fun assertSendDisabled() {
        awaitContentDescription(OSString.accessibility_oneSafeK_sendAction).assertIsNotEnabled()
    }

    fun changeContact() {
        clickTag(UiConstants.TestTag.Item.WriteMessageTopBar)
    }
}

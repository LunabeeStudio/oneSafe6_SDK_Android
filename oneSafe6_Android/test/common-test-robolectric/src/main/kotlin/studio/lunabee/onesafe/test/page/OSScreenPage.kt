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
 * Created by Lunabee Studio / Date - 11/10/2026 - for the oneSafe6 SDK.
 * Last modified 11/10/26, 10:00 AM
 */

package studio.lunabee.onesafe.test.page

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed

/**
 * Page of a screen with nothing to drive but its presence, identified by its test tag.
 */
@OptIn(ExperimentalTestApi::class)
abstract class OSScreenPage(ui: ComposeUiTest, private val screenTag: String) : OSPage(ui) {

    fun checkShown() {
        awaitTag(screenTag).assertIsDisplayed()
    }

    fun assertGone() {
        awaitTagGone(screenTag)
    }
}

/**
 * Wait for the screen of this page, and keep chaining on the page.
 */
fun <P : OSScreenPage> P.assertShown(): P = apply { checkShown() }

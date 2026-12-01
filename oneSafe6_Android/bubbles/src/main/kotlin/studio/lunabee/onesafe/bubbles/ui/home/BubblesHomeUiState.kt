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

package studio.lunabee.onesafe.bubbles.ui.home

import androidx.compose.runtime.Stable
import studio.lunabee.compose.presenter.PresenterUiState
import studio.lunabee.onesafe.bubbles.ui.model.BubblesConversationInfo
import studio.lunabee.onesafe.bubbles.ui.model.UIBubblesContactInfo
import kotlin.uuid.Uuid

@Stable
data class BubblesHomeUiState(
    val contacts: List<UIBubblesContactInfo>?,
    val conversation: List<BubblesConversationInfo>?,
    val isOSKShown: Boolean,
    val initialTab: BubblesHomeTab?,
    val navigateBack: () -> Unit,
    val createContact: () -> Unit,
    val scanBarcode: () -> Unit,
    val decryptMessage: () -> Unit,
    val openBubblesSettings: () -> Unit,
    val openConversation: (Uuid) -> Unit,
    val openContactDetail: (Uuid) -> Unit,
) : PresenterUiState

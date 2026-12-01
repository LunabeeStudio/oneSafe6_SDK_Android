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

import studio.lunabee.onesafe.bubbles.ui.model.BubblesConversationInfo
import studio.lunabee.onesafe.bubbles.ui.model.UIBubblesContactInfo
import kotlin.uuid.Uuid

sealed interface BubblesHomeAction {
    data class ContactsLoaded(
        val contacts: List<UIBubblesContactInfo>,
        val conversation: List<BubblesConversationInfo>,
    ) : BubblesHomeAction

    data object NavigateBack : BubblesHomeAction

    data object CreateContactClicked : BubblesHomeAction

    data object ScanBarcodeClicked : BubblesHomeAction

    data object DecryptMessageClicked : BubblesHomeAction

    data object BubblesSettingsClicked : BubblesHomeAction

    data class ConversationClicked(val contactId: Uuid) : BubblesHomeAction

    data class ContactClicked(val contactId: Uuid) : BubblesHomeAction
}

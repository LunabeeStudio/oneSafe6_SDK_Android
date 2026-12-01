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

package studio.lunabee.onesafe.bubbles.ui.contact.form.fromscratch

import studio.lunabee.onesafe.bubbles.ui.contact.model.MessageSharingModeUi
import kotlin.uuid.Uuid

sealed interface CreateContactFromScratchAction {
    data object NavigateBack : CreateContactFromScratchAction

    data class NameChanged(val name: String) : CreateContactFromScratchAction

    data class SharingModeChanged(val sharingMessageMode: MessageSharingModeUi) : CreateContactFromScratchAction

    data object Invite : CreateContactFromScratchAction

    data class InvitationCreated(val contactId: Uuid) : CreateContactFromScratchAction

    data class InvitationFailed(val error: Throwable?) : CreateContactFromScratchAction
}

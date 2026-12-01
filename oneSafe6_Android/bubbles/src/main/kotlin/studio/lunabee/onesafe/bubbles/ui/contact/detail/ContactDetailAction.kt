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

package studio.lunabee.onesafe.bubbles.ui.contact.detail

import androidx.compose.ui.graphics.Color
import studio.lunabee.onesafe.bubbles.ui.contact.model.MessageSharingModeUi
import studio.lunabee.onesafe.commonui.OSNameProvider

sealed interface ContactDetailAction {
    data class Loaded(
        val nameProvider: OSNameProvider,
        val messageSharingModeUi: MessageSharingModeUi,
        val conversationState: ContactDetailUiState.UIConversationState,
        val color: Color?,
    ) : ContactDetailAction

    data class ShowError(val error: Throwable?) : ContactDetailAction

    data object DialogDismissed : ContactDetailAction

    data object NavigateBack : ContactDetailAction

    data object OpenConversation : ContactDetailAction

    data object ResendInvitation : ContactDetailAction

    data object ResendResponse : ContactDetailAction

    data object ScanResponse : ContactDetailAction

    data object EditContact : ContactDetailAction

    data object RemoveContact : ContactDetailAction

    data object ConfirmRemoveContact : ContactDetailAction

    data object ResetConversation : ContactDetailAction

    data class MessageSharingModeChanged(val messageSharingModeUi: MessageSharingModeUi) : ContactDetailAction
}

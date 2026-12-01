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

import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.Color
import studio.lunabee.compose.presenter.PresenterUiState
import studio.lunabee.messaging.domain.model.ConversationState
import studio.lunabee.onesafe.bubbles.ui.contact.model.MessageSharingModeUi
import studio.lunabee.onesafe.commonui.OSNameProvider
import studio.lunabee.onesafe.commonui.dialog.DialogState

@Stable
data class ContactDetailUiState(
    val nameProvider: OSNameProvider?,
    val messageSharingModeUi: MessageSharingModeUi,
    val conversationState: UIConversationState?,
    val color: Color?,
    val dialogState: DialogState?,
    val navigateBack: () -> Unit,
    val openConversation: () -> Unit,
    val resendInvitation: () -> Unit,
    val resendResponse: () -> Unit,
    val scanResponse: () -> Unit,
    val editContact: () -> Unit,
    val removeContact: () -> Unit,
    val resetConversation: () -> Unit,
    val changeMessageSharingMode: (MessageSharingModeUi) -> Unit,
) : PresenterUiState {

    enum class UIConversationState {
        Running,
        FullySetup,
        WaitingForReply,
        Reset,
        WaitingForFirstMessage,
        Indecipherable,
        ;

        companion object {
            fun fromConversationState(state: ConversationState): UIConversationState = when (state) {
                ConversationState.Running -> Running
                ConversationState.FullySetup -> FullySetup
                ConversationState.WaitingForReply -> WaitingForReply
                ConversationState.WaitingForFirstMessage -> WaitingForFirstMessage
                ConversationState.Reset -> Reset
            }
        }
    }
}

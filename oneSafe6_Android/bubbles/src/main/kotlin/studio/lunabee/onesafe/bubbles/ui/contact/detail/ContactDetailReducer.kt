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

import android.app.Activity
import kotlinx.coroutines.CoroutineScope
import studio.lunabee.bubbles.domain.repository.ContactRepository
import studio.lunabee.bubbles.domain.usecase.UpdateMessageSharingModeContactUseCase
import studio.lunabee.compose.presenter.FactoryArg
import studio.lunabee.compose.presenter.GenerateReducerFactory
import studio.lunabee.compose.presenter.LBSingleReducer
import studio.lunabee.compose.presenter.ReduceResult
import studio.lunabee.compose.presenter.asResult
import studio.lunabee.compose.presenter.withSideEffect
import studio.lunabee.core.model.LBResult
import studio.lunabee.messaging.domain.usecase.ResetConversationUseCase
import studio.lunabee.onesafe.commonui.dialog.DialogAction
import studio.lunabee.onesafe.commonui.dialog.ErrorDialogState
import kotlin.uuid.Uuid

@GenerateReducerFactory
class ContactDetailReducer(
    override val coroutineScope: CoroutineScope,
    override val emitUserAction: (ContactDetailAction) -> Unit,
    private val contactRepository: ContactRepository,
    private val updateMessageSharingModeContactUseCase: UpdateMessageSharingModeContactUseCase,
    private val resetConversationUseCase: ResetConversationUseCase,
    @FactoryArg private val contactId: Uuid,
) : LBSingleReducer<ContactDetailUiState, ContactDetailNavScope, ContactDetailAction>() {
    override suspend fun reduce(
        actualState: ContactDetailUiState,
        action: ContactDetailAction,
        performNavigation: (ContactDetailNavScope.() -> Unit) -> Unit,
        useActivity: (suspend (Activity) -> Unit) -> Unit,
    ): ReduceResult<ContactDetailUiState> = when (action) {
        is ContactDetailAction.Loaded -> actualState.copy(
            nameProvider = action.nameProvider,
            messageSharingModeUi = action.messageSharingModeUi,
            conversationState = action.conversationState,
            color = action.color,
        ).asResult()

        is ContactDetailAction.ShowError -> actualState.copy(
            dialogState = ErrorDialogState(
                error = action.error,
                actions = listOf(DialogAction.commonOk { emitUserAction(ContactDetailAction.DialogDismissed) }),
                dismiss = { emitUserAction(ContactDetailAction.DialogDismissed) },
            ),
        ).asResult()

        ContactDetailAction.DialogDismissed -> actualState.copy(dialogState = null).asResult()

        ContactDetailAction.NavigateBack -> actualState withSideEffect {
            performNavigation { navigateBack() }
        }

        ContactDetailAction.OpenConversation -> actualState withSideEffect {
            performNavigation { navigateToConversation(contactId) }
        }

        ContactDetailAction.ResendInvitation -> actualState withSideEffect {
            performNavigation { navigateToInvitation(contactId) }
        }

        ContactDetailAction.ResendResponse -> actualState withSideEffect {
            performNavigation { navigateToResponse(contactId) }
        }

        ContactDetailAction.ScanResponse -> actualState withSideEffect {
            performNavigation { navigateToScanBarcode() }
        }

        ContactDetailAction.EditContact -> actualState withSideEffect {
            performNavigation { navigateToContactEdition(contactId) }
        }

        ContactDetailAction.RemoveContact -> actualState.copy(
            dialogState = ConfirmDeleteContactDialogState(
                dismiss = { emitUserAction(ContactDetailAction.DialogDismissed) },
                deleteAction = { emitUserAction(ContactDetailAction.ConfirmRemoveContact) },
            ),
        ).asResult()

        ContactDetailAction.ConfirmRemoveContact -> actualState.copy(dialogState = null) withSideEffect {
            contactRepository.deleteContact(contactId)
            performNavigation { navigateBackToBubbles() }
        }

        ContactDetailAction.ResetConversation -> actualState withSideEffect {
            resetConversationUseCase(contactId)
        }

        is ContactDetailAction.MessageSharingModeChanged -> actualState.copy(
            messageSharingModeUi = action.messageSharingModeUi,
        ) withSideEffect {
            val result = updateMessageSharingModeContactUseCase(contactId, action.messageSharingModeUi.mode)
            if (result is LBResult.Failure) emitUserAction(ContactDetailAction.ShowError(result.throwable))
        }
    }
}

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

package studio.lunabee.onesafe.bubbles.ui.invitationresponse

import android.app.Activity
import kotlinx.coroutines.CoroutineScope
import studio.lunabee.bubbles.domain.model.MessageSharingMode
import studio.lunabee.bubbles.domain.usecase.ContactLocalDecryptUseCase
import studio.lunabee.bubbles.domain.usecase.GetContactUseCase
import studio.lunabee.compose.presenter.FactoryArg
import studio.lunabee.compose.presenter.GenerateReducerFactory
import studio.lunabee.compose.presenter.LBSingleReducer
import studio.lunabee.compose.presenter.ReduceResult
import studio.lunabee.compose.presenter.asResult
import studio.lunabee.compose.presenter.withSideEffect
import studio.lunabee.core.model.LBResult
import studio.lunabee.messaging.domain.usecase.GetInvitationResponseMessageUseCase
import studio.lunabee.onesafe.bubbles.ui.extension.getDeepLinkFromMessage
import studio.lunabee.onesafe.commonui.dialog.DialogAction
import studio.lunabee.onesafe.commonui.dialog.ErrorDialogState
import studio.lunabee.onesafe.commonui.extension.getTextSharingIntent
import studio.lunabee.onesafe.error.BubblesMessagingError
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.uuid.Uuid

@GenerateReducerFactory
class InvitationResponseReducer(
    override val coroutineScope: CoroutineScope,
    override val emitUserAction: (InvitationResponseAction) -> Unit,
    private val getContactUseCase: GetContactUseCase,
    private val contactLocalDecryptUseCase: ContactLocalDecryptUseCase,
    private val getInvitationResponseMessageUseCase: GetInvitationResponseMessageUseCase,
    @FactoryArg private val contactId: Uuid,
) : LBSingleReducer<InvitationResponseUiState, InvitationResponseNavScope, InvitationResponseAction>() {
    override suspend fun reduce(
        actualState: InvitationResponseUiState,
        action: InvitationResponseAction,
        performNavigation: (InvitationResponseNavScope.() -> Unit) -> Unit,
        useActivity: (suspend (Activity) -> Unit) -> Unit,
    ): ReduceResult<InvitationResponseUiState> = when (action) {
        InvitationResponseAction.NavigateBack -> actualState withSideEffect {
            performNavigation { navigateBack() }
        }

        InvitationResponseAction.Load -> actualState withSideEffect { emitUserAction(loadInvitationResponse()) }

        is InvitationResponseAction.Loaded -> actualState.copy(
            contactName = action.contactName,
            invitationLink = action.invitationString.getDeepLinkFromMessage(MessageSharingMode.Deeplink),
        ).asResult()

        is InvitationResponseAction.LoadFailed -> actualState.copy(
            dialogState = ErrorDialogState(
                error = action.error,
                actions = listOf(DialogAction.commonOk { emitUserAction(InvitationResponseAction.Exit) }),
            ),
        ).asResult()

        InvitationResponseAction.ShareInvitation -> actualState withSideEffect {
            actualState.invitationLink?.let { link ->
                useActivity { activity -> activity.startActivity(activity.getTextSharingIntent(link)) }
            }
        }

        InvitationResponseAction.Finish -> actualState withSideEffect {
            performNavigation { navigateToConversation(contactId) }
        }

        InvitationResponseAction.Exit -> actualState.copy(dialogState = null) withSideEffect {
            performNavigation { navigateBack() }
        }
    }

    @OptIn(ExperimentalEncodingApi::class)
    private suspend fun loadInvitationResponse(): InvitationResponseAction {
        val messageResult = getInvitationResponseMessageUseCase(contactId)
        return when (messageResult) {
            is LBResult.Failure -> InvitationResponseAction.LoadFailed(messageResult.throwable)

            is LBResult.Success -> {
                val contact = getContactUseCase(contactId)
                if (contact == null) {
                    InvitationResponseAction.LoadFailed(
                        BubblesMessagingError(BubblesMessagingError.Code.CONTACT_NOT_FOUND),
                    )
                } else {
                    when (val nameResult = contactLocalDecryptUseCase(contact.encName, contactId, String::class)) {
                        is LBResult.Failure -> InvitationResponseAction.LoadFailed(nameResult.throwable)

                        is LBResult.Success -> InvitationResponseAction.Loaded(
                            contactName = nameResult.successData,
                            invitationString = Base64.encode(messageResult.successData),
                        )
                    }
                }
            }
        }
    }
}

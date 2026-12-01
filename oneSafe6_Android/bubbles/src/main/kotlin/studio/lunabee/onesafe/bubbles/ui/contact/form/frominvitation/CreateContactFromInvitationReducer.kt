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

package studio.lunabee.onesafe.bubbles.ui.contact.form.frominvitation

import android.app.Activity
import kotlinx.coroutines.CoroutineScope
import studio.lunabee.compose.presenter.FactoryArg
import studio.lunabee.compose.presenter.GenerateReducerFactory
import studio.lunabee.compose.presenter.LBSingleReducer
import studio.lunabee.compose.presenter.ReduceResult
import studio.lunabee.compose.presenter.asResult
import studio.lunabee.compose.presenter.withSideEffect
import studio.lunabee.core.model.LBResult
import studio.lunabee.loading.LoadingManager
import studio.lunabee.loading.withLoading
import studio.lunabee.messaging.domain.usecase.AcceptInvitationUseCase
import studio.lunabee.onesafe.commonui.dialog.DialogAction
import studio.lunabee.onesafe.commonui.dialog.ErrorDialogState
import studio.lunabee.onesafe.error.OSDomainError
import studio.lunabee.onesafe.error.OSError
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

@GenerateReducerFactory
class CreateContactFromInvitationReducer(
    override val coroutineScope: CoroutineScope,
    override val emitUserAction: (CreateContactFromInvitationAction) -> Unit,
    private val acceptInvitationUseCase: AcceptInvitationUseCase,
    private val loadingManager: LoadingManager,
    @FactoryArg private val messageString: String,
) : LBSingleReducer<
    CreateContactFromInvitationUiState,
    CreateContactFromInvitationNavScope,
    CreateContactFromInvitationAction,
    >() {
    override suspend fun reduce(
        actualState: CreateContactFromInvitationUiState,
        action: CreateContactFromInvitationAction,
        performNavigation: (CreateContactFromInvitationNavScope.() -> Unit) -> Unit,
        useActivity: (suspend (Activity) -> Unit) -> Unit,
    ): ReduceResult<CreateContactFromInvitationUiState> = when (action) {
        CreateContactFromInvitationAction.NavigateBack -> actualState withSideEffect {
            performNavigation { navigateBack() }
        }

        is CreateContactFromInvitationAction.NameChanged -> actualState.copy(name = action.name).asResult()

        is CreateContactFromInvitationAction.SharingModeChanged ->
            actualState.copy(sharingMessageMode = action.sharingMessageMode).asResult()

        // Once the invitation is accepted, accepting again would create a second contact
        CreateContactFromInvitationAction.AcceptInvitation -> if (actualState.isInvitationAccepted) {
            actualState.asResult()
        } else {
            actualState withSideEffect { acceptInvitation(actualState) }
        }

        is CreateContactFromInvitationAction.InvitationAccepted -> actualState.copy(
            isInvitationAccepted = true,
        ) withSideEffect {
            performNavigation { navigateToInvitationResponse(action.contactId) }
        }

        is CreateContactFromInvitationAction.InvitationFailed -> actualState.copy(
            dialogState = ErrorDialogState(
                error = action.error,
                actions = listOf(
                    DialogAction.commonOk { emitUserAction(CreateContactFromInvitationAction.NavigateBack) },
                ),
                dismiss = { emitUserAction(CreateContactFromInvitationAction.NavigateBack) },
            ),
        ).asResult()
    }

    @OptIn(ExperimentalEncodingApi::class)
    private suspend fun acceptInvitation(actualState: CreateContactFromInvitationUiState) {
        loadingManager.withLoading {
            val result = OSError.runCatching {
                try {
                    val message = Base64.decode(messageString)
                    acceptInvitationUseCase(actualState.name, actualState.sharingMessageMode.mode, message)
                } catch (e: IllegalArgumentException) {
                    throw OSDomainError(OSDomainError.Code.DECRYPT_MESSAGE_NOT_BASE64)
                }
            }
            when (result) {
                is LBResult.Success ->
                    emitUserAction(CreateContactFromInvitationAction.InvitationAccepted(result.successData))

                is LBResult.Failure ->
                    emitUserAction(CreateContactFromInvitationAction.InvitationFailed(result.throwable))
            }
        }
    }
}

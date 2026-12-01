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

import android.app.Activity
import kotlinx.coroutines.CoroutineScope
import studio.lunabee.compose.presenter.GenerateReducerFactory
import studio.lunabee.compose.presenter.LBSingleReducer
import studio.lunabee.compose.presenter.ReduceResult
import studio.lunabee.compose.presenter.asResult
import studio.lunabee.compose.presenter.withSideEffect
import studio.lunabee.core.model.LBResult
import studio.lunabee.loading.LoadingManager
import studio.lunabee.loading.withLoading
import studio.lunabee.messaging.domain.usecase.CreateInvitationUseCase
import studio.lunabee.onesafe.commonui.dialog.DialogAction
import studio.lunabee.onesafe.commonui.dialog.ErrorDialogState
import studio.lunabee.onesafe.error.OSError

@GenerateReducerFactory
class CreateContactFromScratchReducer(
    override val coroutineScope: CoroutineScope,
    override val emitUserAction: (CreateContactFromScratchAction) -> Unit,
    private val createInvitationUseCase: CreateInvitationUseCase,
    private val loadingManager: LoadingManager,
) : LBSingleReducer<CreateContactFromScratchUiState, CreateContactFromScratchNavScope, CreateContactFromScratchAction>() {
    override suspend fun reduce(
        actualState: CreateContactFromScratchUiState,
        action: CreateContactFromScratchAction,
        performNavigation: (CreateContactFromScratchNavScope.() -> Unit) -> Unit,
        useActivity: (suspend (Activity) -> Unit) -> Unit,
    ): ReduceResult<CreateContactFromScratchUiState> = when (action) {
        CreateContactFromScratchAction.NavigateBack -> actualState withSideEffect {
            performNavigation { navigateBack() }
        }

        is CreateContactFromScratchAction.NameChanged -> actualState.copy(name = action.name).asResult()

        is CreateContactFromScratchAction.SharingModeChanged ->
            actualState.copy(sharingMessageMode = action.sharingMessageMode).asResult()

        // Once the invitation exists, inviting again would create a second contact
        CreateContactFromScratchAction.Invite -> if (actualState.isInvitationCreated) {
            actualState.asResult()
        } else {
            actualState withSideEffect { createInvitation(actualState) }
        }

        is CreateContactFromScratchAction.InvitationCreated -> actualState.copy(
            isInvitationCreated = true,
        ) withSideEffect {
            performNavigation { navigateToInvitationPopToHome(action.contactId) }
        }

        is CreateContactFromScratchAction.InvitationFailed -> actualState.copy(
            dialogState = ErrorDialogState(
                error = action.error,
                actions = listOf(
                    DialogAction.commonOk { emitUserAction(CreateContactFromScratchAction.NavigateBack) },
                ),
                dismiss = { emitUserAction(CreateContactFromScratchAction.NavigateBack) },
            ),
        ).asResult()
    }

    private suspend fun createInvitation(actualState: CreateContactFromScratchUiState) {
        loadingManager.withLoading {
            // TODO <bubbles> why runCatching here and not in createInvitationUseCase?
            val result = OSError.runCatching {
                createInvitationUseCase(actualState.name, actualState.sharingMessageMode.mode)
            }
            when (result) {
                is LBResult.Success -> emitUserAction(CreateContactFromScratchAction.InvitationCreated(result.successData))
                is LBResult.Failure -> emitUserAction(CreateContactFromScratchAction.InvitationFailed(result.throwable))
            }
        }
    }
}

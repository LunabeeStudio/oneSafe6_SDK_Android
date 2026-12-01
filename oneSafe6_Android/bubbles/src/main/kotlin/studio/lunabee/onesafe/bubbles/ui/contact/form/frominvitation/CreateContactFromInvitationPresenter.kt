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

import androidx.compose.runtime.Composable
import androidx.lifecycle.SavedStateHandle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import studio.lunabee.compose.presenter.LBPresenterContext
import studio.lunabee.compose.presenter.LBSinglePresenter
import studio.lunabee.onesafe.bubbles.ui.contact.model.MessageSharingModeUi
import javax.inject.Inject

/**
 * CreateContactFromInvitationPresenter
 *
 * @see CreateContactFromInvitationReducer
 * @see CreateContactFromInvitationUiState
 * @see CreateContactFromInvitationAction
 * @see CreateContactFromInvitationNavScope
 */
@HiltViewModel
class CreateContactFromInvitationPresenter @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val reducerFactory: CreateContactFromInvitationReducerFactory,
) : LBSinglePresenter<
    CreateContactFromInvitationUiState,
    CreateContactFromInvitationNavScope,
    CreateContactFromInvitationAction,
    >() {

    private val messageString: String =
        savedStateHandle.get<String>(CreateContactFromInvitationDestination.MessageString)
            ?: error("Missing message string in args")

    override fun createReducer(
        context: LBPresenterContext<CreateContactFromInvitationAction>,
    ): CreateContactFromInvitationReducer = reducerFactory.create(context = context, messageString = messageString)

    override val flows: List<Flow<CreateContactFromInvitationAction>> = emptyList()

    override fun getInitialState(): CreateContactFromInvitationUiState = CreateContactFromInvitationUiState(
        name = "",
        sharingMessageMode = MessageSharingModeUi.Deeplinks,
        isInvitationAccepted = false,
        dialogState = null,
        navigateBack = { emitUserAction(CreateContactFromInvitationAction.NavigateBack) },
        nameChanged = { name -> emitUserAction(CreateContactFromInvitationAction.NameChanged(name)) },
        sharingModeChanged = { mode -> emitUserAction(CreateContactFromInvitationAction.SharingModeChanged(mode)) },
        acceptInvitation = { emitUserAction(CreateContactFromInvitationAction.AcceptInvitation) },
    )

    override val content: @Composable (CreateContactFromInvitationUiState) -> Unit = {
        CreateContactFromInvitationScreen(it)
    }
}

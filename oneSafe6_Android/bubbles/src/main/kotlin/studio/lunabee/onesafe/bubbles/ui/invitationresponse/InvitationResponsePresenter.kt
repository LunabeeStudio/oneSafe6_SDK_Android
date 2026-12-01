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

import androidx.compose.runtime.Composable
import androidx.lifecycle.SavedStateHandle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import studio.lunabee.compose.presenter.LBPresenterContext
import studio.lunabee.compose.presenter.LBSinglePresenter
import javax.inject.Inject
import kotlin.uuid.Uuid

/**
 * InvitationResponsePresenter
 *
 * @see InvitationResponseReducer
 * @see InvitationResponseUiState
 * @see InvitationResponseAction
 * @see InvitationResponseNavScope
 */
@HiltViewModel
class InvitationResponsePresenter @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val reducerFactory: InvitationResponseReducerFactory,
) : LBSinglePresenter<InvitationResponseUiState, InvitationResponseNavScope, InvitationResponseAction>() {

    private val contactId: Uuid = savedStateHandle
        .get<String>(InvitationResponseDestination.ContactIdArgs)
        ?.let { Uuid.parse(it) }
        ?: error("Missing contact id in args")

    init {
        // Run once: each call advances the double ratchet send chain
        emitUserAction(InvitationResponseAction.Load)
    }

    override fun createReducer(context: LBPresenterContext<InvitationResponseAction>): InvitationResponseReducer =
        reducerFactory.create(context = context, contactId = contactId)

    override val flows: List<Flow<InvitationResponseAction>> = emptyList()

    override fun getInitialState(): InvitationResponseUiState = InvitationResponseUiState(
        contactName = null,
        invitationLink = null,
        dialogState = null,
        navigateBack = { emitUserAction(InvitationResponseAction.NavigateBack) },
        shareInvitation = { emitUserAction(InvitationResponseAction.ShareInvitation) },
        finish = { emitUserAction(InvitationResponseAction.Finish) },
    )

    override val content: @Composable (InvitationResponseUiState) -> Unit = { InvitationResponseScreen(it) }
}

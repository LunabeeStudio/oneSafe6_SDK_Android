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

import androidx.compose.runtime.Composable
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import studio.lunabee.compose.presenter.LBFactorySinglePresenter
import studio.lunabee.onesafe.bubbles.ui.contact.model.MessageSharingModeUi
import javax.inject.Inject

/**
 * CreateContactFromScratchPresenter
 *
 * @see CreateContactFromScratchReducer
 * @see CreateContactFromScratchUiState
 * @see CreateContactFromScratchAction
 * @see CreateContactFromScratchNavScope
 */
@HiltViewModel
class CreateContactFromScratchPresenter @Inject constructor(
    reducerFactory: CreateContactFromScratchReducerFactory,
) : LBFactorySinglePresenter<
    CreateContactFromScratchUiState,
    CreateContactFromScratchNavScope,
    CreateContactFromScratchAction,
    >(reducerFactory = reducerFactory) {

    override val flows: List<Flow<CreateContactFromScratchAction>> = emptyList()

    override fun getInitialState(): CreateContactFromScratchUiState = CreateContactFromScratchUiState(
        name = "",
        sharingMessageMode = MessageSharingModeUi.Deeplinks,
        isInvitationCreated = false,
        dialogState = null,
        navigateBack = { emitUserAction(CreateContactFromScratchAction.NavigateBack) },
        nameChanged = { name -> emitUserAction(CreateContactFromScratchAction.NameChanged(name)) },
        sharingModeChanged = { mode -> emitUserAction(CreateContactFromScratchAction.SharingModeChanged(mode)) },
        invite = { emitUserAction(CreateContactFromScratchAction.Invite) },
    )

    override val content: @Composable (CreateContactFromScratchUiState) -> Unit = { CreateContactFromScratchScreen(it) }
}

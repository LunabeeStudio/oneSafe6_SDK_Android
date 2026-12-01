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

package studio.lunabee.onesafe.bubbles.ui.contact.form.edit

import androidx.compose.runtime.Composable
import androidx.lifecycle.SavedStateHandle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import studio.lunabee.compose.presenter.LBPresenterContext
import studio.lunabee.compose.presenter.LBSinglePresenter
import studio.lunabee.onesafe.bubbles.ui.contact.model.MessageSharingModeUi
import javax.inject.Inject
import kotlin.uuid.Uuid

/**
 * EditContactPresenter
 *
 * @see EditContactReducer
 * @see EditContactUiState
 * @see EditContactAction
 * @see EditContactNavScope
 */
@HiltViewModel
class EditContactPresenter @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val reducerFactory: EditContactReducerFactory,
) : LBSinglePresenter<EditContactUiState, EditContactNavScope, EditContactAction>() {

    private val contactId: Uuid = savedStateHandle
        .get<String>(EditContactDestination.ContactIdArgs)
        ?.let { Uuid.parse(it) }
        ?: error("Missing contact id in args")

    init {
        // Run once: a reload would overwrite the name and sharing mode being edited
        emitUserAction(EditContactAction.Load)
    }

    override fun createReducer(context: LBPresenterContext<EditContactAction>): EditContactReducer =
        reducerFactory.create(context = context, contactId = contactId)

    override val flows: List<Flow<EditContactAction>> = emptyList()

    override fun getInitialState(): EditContactUiState = EditContactUiState(
        name = "",
        sharingMessageMode = MessageSharingModeUi.Deeplinks,
        isSaved = false,
        dialogState = null,
        navigateBack = { emitUserAction(EditContactAction.NavigateBack) },
        nameChanged = { name -> emitUserAction(EditContactAction.NameChanged(name)) },
        sharingModeChanged = { mode -> emitUserAction(EditContactAction.SharingModeChanged(mode)) },
        save = { emitUserAction(EditContactAction.Save) },
    )

    override val content: @Composable (EditContactUiState) -> Unit = { EditContactScreen(it) }
}

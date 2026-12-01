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

package studio.lunabee.onesafe.ime.ui.contact

import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import studio.lunabee.bubbles.domain.usecase.ContactLocalDecryptUseCase
import studio.lunabee.bubbles.domain.usecase.GetAllContactsUseCase
import studio.lunabee.compose.presenter.LBFactorySinglePresenter
import studio.lunabee.core.model.LBResult
import studio.lunabee.messaging.domain.model.ConversationState
import studio.lunabee.messaging.domain.usecase.GetConversationStateUseCase
import studio.lunabee.onesafe.bubbles.ui.extension.getNameProvider
import studio.lunabee.onesafe.bubbles.ui.model.UIBubblesContactInfo

/**
 * ImeContactPresenter
 *
 * Built by [studio.lunabee.onesafe.ime.viewmodel.SelectContactViewModelFactory], not by Hilt: the IME service owns its
 * own view model store.
 *
 * @see ImeContactReducer
 * @see ImeContactUiState
 * @see ImeContactAction
 * @see ImeContactNavScope
 */
class ImeContactPresenter(
    getEncryptedBubblesContactList: GetAllContactsUseCase,
    private val contactLocalDecryptUseCase: ContactLocalDecryptUseCase,
    private val getConversationStateUseCase: GetConversationStateUseCase,
    reducerFactory: ImeContactReducerFactory,
) : LBFactorySinglePresenter<ImeContactUiState, ImeContactNavScope, ImeContactAction>(reducerFactory = reducerFactory) {

    override val flows: List<Flow<ImeContactAction>> = listOf(
        getEncryptedBubblesContactList().map { encryptedContacts ->
            ImeContactAction.ContactsLoaded(
                encryptedContacts.map { contact ->
                    val decryptedNameResult = contactLocalDecryptUseCase(contact.encName, contact.id, String::class)
                    UIBubblesContactInfo(
                        id = contact.id,
                        nameProvider = decryptedNameResult.getNameProvider(),
                        isConversationReady = when (val state = getConversationStateUseCase(contact.id)) {
                            // default to true to not display specific info
                            is LBResult.Failure -> true

                            is LBResult.Success -> state.successData != ConversationState.WaitingForReply
                        },
                    )
                },
            )
        },
    )

    override fun getInitialState(): ImeContactUiState = ImeContactUiState(
        contacts = null,
        navigateBack = { emitUserAction(ImeContactAction.NavigateBack) },
        contactClicked = { contactId, isConversationReady ->
            emitUserAction(ImeContactAction.ContactClicked(contactId, isConversationReady))
        },
        openBubblesHomeContact = { emitUserAction(ImeContactAction.OpenBubblesHomeContact) },
    )

    override val content: @Composable (ImeContactUiState) -> Unit = { ImeContactScreen(it) }
}

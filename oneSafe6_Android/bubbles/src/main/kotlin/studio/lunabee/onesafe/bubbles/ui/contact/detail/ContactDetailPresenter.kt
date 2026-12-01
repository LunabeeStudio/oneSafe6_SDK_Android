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

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.launch
import studio.lunabee.bubbles.domain.model.MessageSharingMode
import studio.lunabee.bubbles.domain.usecase.ContactLocalDecryptUseCase
import studio.lunabee.bubbles.domain.usecase.GetContactUseCase
import studio.lunabee.compose.presenter.LBPresenterContext
import studio.lunabee.compose.presenter.LBSinglePresenter
import studio.lunabee.core.model.LBResult
import studio.lunabee.messaging.domain.usecase.GetConversationStateUseCase
import studio.lunabee.onesafe.bubbles.ui.contact.model.MessageSharingModeUi
import studio.lunabee.onesafe.bubbles.ui.extension.getNameProvider
import studio.lunabee.onesafe.commonui.extension.startEmojiOrNull
import studio.lunabee.onesafe.commonui.utils.ImageHelper
import studio.lunabee.onesafe.domain.usecase.authentication.IsSafeReadyUseCase
import studio.lunabee.onesafe.ui.extensions.getFirstColorGenerated
import javax.inject.Inject
import kotlin.uuid.Uuid

/**
 * ContactDetailPresenter
 *
 * @see ContactDetailReducer
 * @see ContactDetailUiState
 * @see ContactDetailAction
 * @see ContactDetailNavScope
 */
@HiltViewModel
class ContactDetailPresenter @Inject constructor(
    getContactUseCase: GetContactUseCase,
    isSafeReadyUseCase: IsSafeReadyUseCase,
    private val contactLocalDecryptUseCase: ContactLocalDecryptUseCase,
    private val getConversationStateUseCase: GetConversationStateUseCase,
    private val imageHelper: ImageHelper,
    savedStateHandle: SavedStateHandle,
    private val reducerFactory: ContactDetailReducerFactory,
) : LBSinglePresenter<ContactDetailUiState, ContactDetailNavScope, ContactDetailAction>() {

    private val contactId: Uuid = savedStateHandle
        .get<String>(ContactDetailDestination.ContactIdArg)
        ?.let { Uuid.parse(it) }
        ?: error("Missing contact id in args")

    init {
        // Run once: a failing conversation state shows an error dialog
        viewModelScope.launch {
            combine(
                getContactUseCase.flow(contactId),
                isSafeReadyUseCase.flow(),
            ) { encryptedContact, isCryptoDataReadyInMemory ->
                encryptedContact.takeIf { isCryptoDataReadyInMemory }
            }.filterNotNull().transform { encryptedContact ->
                val decryptedNameResult = contactLocalDecryptUseCase(
                    encryptedContact.encName,
                    encryptedContact.id,
                    String::class,
                )
                val messageSharingModeUi = contactLocalDecryptUseCase(
                    encryptedContact.encSharingMode,
                    encryptedContact.id,
                    MessageSharingMode::class,
                ).data?.let { MessageSharingModeUi.fromMode(it) } ?: MessageSharingModeUi.CypherText
                val color = decryptedNameResult.data?.let { plainName -> getColorFromName(plainName) }

                val conversationState = when (val result = getConversationStateUseCase(contactId)) {
                    is LBResult.Failure -> {
                        emit(ContactDetailAction.ShowError(result.throwable))
                        ContactDetailUiState.UIConversationState.Indecipherable
                    }

                    is LBResult.Success -> ContactDetailUiState.UIConversationState.fromConversationState(result.successData)
                }

                emit(
                    ContactDetailAction.Loaded(
                        nameProvider = decryptedNameResult.getNameProvider(),
                        messageSharingModeUi = messageSharingModeUi,
                        conversationState = conversationState,
                        color = color,
                    ),
                )
            }.collect(::emitUserAction)
        }
    }

    override fun createReducer(context: LBPresenterContext<ContactDetailAction>): ContactDetailReducer =
        reducerFactory.create(context = context, contactId = contactId)

    override val flows: List<Flow<ContactDetailAction>> = emptyList()

    override fun getInitialState(): ContactDetailUiState = ContactDetailUiState(
        nameProvider = null,
        messageSharingModeUi = MessageSharingModeUi.CypherText,
        conversationState = null,
        color = null,
        dialogState = null,
        navigateBack = { emitUserAction(ContactDetailAction.NavigateBack) },
        openConversation = { emitUserAction(ContactDetailAction.OpenConversation) },
        resendInvitation = { emitUserAction(ContactDetailAction.ResendInvitation) },
        resendResponse = { emitUserAction(ContactDetailAction.ResendResponse) },
        scanResponse = { emitUserAction(ContactDetailAction.ScanResponse) },
        editContact = { emitUserAction(ContactDetailAction.EditContact) },
        removeContact = { emitUserAction(ContactDetailAction.RemoveContact) },
        resetConversation = { emitUserAction(ContactDetailAction.ResetConversation) },
        changeMessageSharingMode = { mode -> emitUserAction(ContactDetailAction.MessageSharingModeChanged(mode)) },
    )

    override val content: @Composable (ContactDetailUiState) -> Unit = { ContactDetailScreen(it) }

    private suspend fun getColorFromName(name: String): Color? {
        val emoji = name.startEmojiOrNull()
        return emoji?.let {
            imageHelper.createBitmapWithText(emoji)?.let { bitmapWithText ->
                imageHelper.extractColorPaletteFromBitmap(bitmapWithText).getFirstColorGenerated()
            }
        }
    }
}

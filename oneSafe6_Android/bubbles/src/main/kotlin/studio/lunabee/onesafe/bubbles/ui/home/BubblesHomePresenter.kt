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

package studio.lunabee.onesafe.bubbles.ui.home

import androidx.compose.runtime.Composable
import androidx.lifecycle.SavedStateHandle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import studio.lunabee.bubbles.domain.usecase.ContactLocalDecryptUseCase
import studio.lunabee.bubbles.domain.usecase.GetAllContactsUseCase
import studio.lunabee.compose.presenter.LBFactorySinglePresenter
import studio.lunabee.extension.enumValueOfOrNull
import studio.lunabee.messaging.domain.model.ConversationState
import studio.lunabee.messaging.domain.repository.MessageRepository
import studio.lunabee.messaging.domain.usecase.GetConversationStateUseCase
import studio.lunabee.onesafe.bubbles.ui.conversation.ConversationSubtitleFromMessageDelegate
import studio.lunabee.onesafe.bubbles.ui.extension.getNameProvider
import studio.lunabee.onesafe.bubbles.ui.model.BubbleContactInfo
import studio.lunabee.onesafe.bubbles.ui.model.BubblesConversationInfo
import studio.lunabee.onesafe.bubbles.ui.model.ConversationSubtitle
import studio.lunabee.onesafe.bubbles.ui.model.UIBubblesContactInfo
import studio.lunabee.onesafe.domain.common.FeatureFlags
import javax.inject.Inject

/**
 * BubblesHomePresenter
 *
 * @see BubblesHomeReducer
 * @see BubblesHomeUiState
 * @see BubblesHomeAction
 * @see BubblesHomeNavScope
 */
@HiltViewModel
class BubblesHomePresenter @Inject constructor(
    getEncryptedBubblesContactList: GetAllContactsUseCase,
    private val contactLocalDecryptUseCase: ContactLocalDecryptUseCase,
    private val getConversationStateUseCase: GetConversationStateUseCase,
    private val messageRepository: MessageRepository,
    private val conversationSubtitleFromMessageDelegate: ConversationSubtitleFromMessageDelegate,
    private val osFeatureFlags: FeatureFlags,
    savedStateHandle: SavedStateHandle,
    reducerFactory: BubblesHomeReducerFactory,
) : LBFactorySinglePresenter<BubblesHomeUiState, BubblesHomeNavScope, BubblesHomeAction>(reducerFactory = reducerFactory) {

    private val initialTab: BubblesHomeTab? =
        enumValueOfOrNull<BubblesHomeTab>(savedStateHandle[BubblesHomeDestination.BubblesHomeTabArg])

    override val flows: List<Flow<BubblesHomeAction>> = listOf(
        getEncryptedBubblesContactList().map { encryptedContacts ->
            val contactLists = encryptedContacts.map { contact ->
                BubbleContactInfo(
                    id = contact.id,
                    conversationState = getConversationStateUseCase(contact.id),
                    isConversationReady = contact.encSharedKey != null,
                    plainName = contactLocalDecryptUseCase(contact.encName, contact.id, String::class),
                    updatedAt = contact.updatedAt,
                )
            }
            BubblesHomeAction.ContactsLoaded(
                contacts = contactLists.sortedBy { it.plainName.data }.map {
                    UIBubblesContactInfo(
                        id = it.id,
                        isConversationReady = it.conversationState.data != ConversationState.WaitingForReply,
                        nameProvider = it.plainName.getNameProvider(),
                    )
                },
                // TODO <bubbles> contact list sorting should be done in DAO as updatedAt is not encrypted
                conversation = contactLists.sortedByDescending { it.updatedAt }.map { info ->
                    val lastMessage = messageRepository.getLastMessage(info.id).firstOrNull()
                    BubblesConversationInfo(
                        nameProvider = info.plainName.getNameProvider(),
                        subtitle = if (info.isConversationReady) {
                            lastMessage?.let { conversationSubtitleFromMessageDelegate(lastMessage) }
                        } else {
                            ConversationSubtitle.NotReady
                        },
                        id = info.id,
                        hasUnreadMessage = lastMessage?.isRead == false,
                    )
                },
            )
        },
    )

    override fun getInitialState(): BubblesHomeUiState = BubblesHomeUiState(
        contacts = null,
        conversation = null,
        isOSKShown = osFeatureFlags.oneSafeK(),
        initialTab = initialTab,
        navigateBack = { emitUserAction(BubblesHomeAction.NavigateBack) },
        createContact = { emitUserAction(BubblesHomeAction.CreateContactClicked) },
        scanBarcode = { emitUserAction(BubblesHomeAction.ScanBarcodeClicked) },
        decryptMessage = { emitUserAction(BubblesHomeAction.DecryptMessageClicked) },
        openBubblesSettings = { emitUserAction(BubblesHomeAction.BubblesSettingsClicked) },
        openConversation = { contactId -> emitUserAction(BubblesHomeAction.ConversationClicked(contactId)) },
        openContactDetail = { contactId -> emitUserAction(BubblesHomeAction.ContactClicked(contactId)) },
    )

    override val content: @Composable (BubblesHomeUiState) -> Unit = { BubblesHomeScreen(it) }
}

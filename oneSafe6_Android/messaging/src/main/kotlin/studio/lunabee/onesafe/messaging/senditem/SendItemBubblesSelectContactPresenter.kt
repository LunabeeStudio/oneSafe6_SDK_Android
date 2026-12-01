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

package studio.lunabee.onesafe.messaging.senditem

import androidx.compose.runtime.Composable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import studio.lunabee.bubbles.domain.usecase.ContactLocalDecryptUseCase
import studio.lunabee.bubbles.domain.usecase.GetAllContactsUseCase
import studio.lunabee.compose.core.LbcTextSpec
import studio.lunabee.compose.presenter.LBPresenterContext
import studio.lunabee.compose.presenter.LBSinglePresenter
import studio.lunabee.messaging.domain.repository.MessageRepository
import studio.lunabee.messaging.domain.usecase.GetConversationStateUseCase
import studio.lunabee.onesafe.bubbles.ui.conversation.ConversationSubtitleFromMessageDelegate
import studio.lunabee.onesafe.bubbles.ui.extension.getNameProvider
import studio.lunabee.onesafe.bubbles.ui.model.BubbleContactInfo
import studio.lunabee.onesafe.bubbles.ui.model.BubblesConversationInfo
import studio.lunabee.onesafe.bubbles.ui.model.ConversationSubtitle
import studio.lunabee.onesafe.commonui.OSString
import studio.lunabee.onesafe.domain.model.safeitem.SafeItem
import studio.lunabee.onesafe.domain.usecase.item.CountSafeItemUseCase
import studio.lunabee.onesafe.domain.usecase.item.ItemDecryptUseCase
import studio.lunabee.onesafe.domain.usecase.item.SecureGetItemUseCase
import studio.lunabee.onesafe.messaging.senditem.model.SharedItemInfo
import javax.inject.Inject
import kotlin.uuid.Uuid

/**
 * SendItemBubblesSelectContactPresenter
 *
 * @see SendItemBubblesSelectContactReducer
 * @see SendItemBubblesSelectContactUiState
 * @see SendItemBubblesSelectContactAction
 * @see SendItemBubblesSelectContactNavScope
 */
@HiltViewModel
class SendItemBubblesSelectContactPresenter @Inject constructor(
    getEncryptedBubblesContactList: GetAllContactsUseCase,
    private val contactLocalDecryptUseCase: ContactLocalDecryptUseCase,
    private val getConversationStateUseCase: GetConversationStateUseCase,
    private val messageRepository: MessageRepository,
    private val conversationSubtitleFromMessageDelegate: ConversationSubtitleFromMessageDelegate,
    private val countSafeItemUseCase: CountSafeItemUseCase,
    private val secureGetItemUseCase: SecureGetItemUseCase,
    private val itemDecryptUseCase: ItemDecryptUseCase,
    savedStateHandle: SavedStateHandle,
    private val reducerFactory: SendItemBubblesSelectContactReducerFactory,
) : LBSinglePresenter<
    SendItemBubblesSelectContactUiState,
    SendItemBubblesSelectContactNavScope,
    SendItemBubblesSelectContactAction,
    >() {

    private val itemId: Uuid = savedStateHandle
        .get<String>(SendItemBubblesSelectContactDestination.ItemToShareIdArgument)
        ?.let(Uuid::parse) ?: error("missing argument")

    private val includeChildren: Boolean =
        savedStateHandle.get<Boolean>(SendItemBubblesSelectContactDestination.IncludeChildrenArgument)
            ?: error("missing argument")

    override fun createReducer(
        context: LBPresenterContext<SendItemBubblesSelectContactAction>,
    ): SendItemBubblesSelectContactReducer = reducerFactory.create(
        context = context,
        itemId = itemId,
        includeChildren = includeChildren,
    )

    override val flows: List<Flow<SendItemBubblesSelectContactAction>> = listOf(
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
            SendItemBubblesSelectContactAction.ConversationsLoaded(
                contactLists.sortedByDescending { it.updatedAt }.map { info ->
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
        // Loaded once: flows are collected again each time the screen comes back after a while
        flow {
            val safeItem: SafeItem? = secureGetItemUseCase(itemId).firstOrNull()
            val safeItemName = safeItem?.encName?.let { itemDecryptUseCase(it, itemId, String::class) }
            emit(
                SendItemBubblesSelectContactAction.SharedItemInfoLoaded(
                    if (includeChildren) {
                        SharedItemInfo.WithChildren(
                            numberOfChild = countSafeItemUseCase.notDeleted(itemId).data ?: 0,
                            name = LbcTextSpec.Raw(safeItemName?.data.orEmpty()),
                        )
                    } else {
                        SharedItemInfo.NoChildren(name = LbcTextSpec.Raw(safeItemName?.data.orEmpty()))
                    },
                ),
            )
        }.shareIn(scope = viewModelScope, started = SharingStarted.Lazily, replay = 1),
    )

    override fun getInitialState(): SendItemBubblesSelectContactUiState = SendItemBubblesSelectContactUiState(
        conversations = null,
        sharedItemInfo = SharedItemInfo.NoChildren(LbcTextSpec.StringResource(OSString.common_loading)),
        fileToShare = null,
        dialogState = null,
        navigateBack = { emitUserAction(SendItemBubblesSelectContactAction.NavigateBack) },
        goToBubblesHome = { emitUserAction(SendItemBubblesSelectContactAction.GoToBubblesHome) },
        conversationClicked = { contactId ->
            emitUserAction(SendItemBubblesSelectContactAction.ConversationClicked(contactId))
        },
        archiveConsumed = { emitUserAction(SendItemBubblesSelectContactAction.ArchiveConsumed) },
        stoppedWhileSharing = { emitUserAction(SendItemBubblesSelectContactAction.StoppedWhileSharing) },
    )

    override val content: @Composable (SendItemBubblesSelectContactUiState) -> Unit = {
        SendItemBubblesSelectContactScreen(it)
    }
}

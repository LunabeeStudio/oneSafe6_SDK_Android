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

import android.app.Activity
import androidx.compose.material3.SnackbarDuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import studio.lunabee.compose.presenter.FactoryArg
import studio.lunabee.compose.presenter.GenerateReducerFactory
import studio.lunabee.compose.presenter.LBSingleReducer
import studio.lunabee.compose.presenter.ReduceResult
import studio.lunabee.compose.presenter.asResult
import studio.lunabee.compose.presenter.withSideEffect
import studio.lunabee.core.model.LBFlowResult
import studio.lunabee.core.model.LBResult
import studio.lunabee.loading.LoadingManager
import studio.lunabee.loading.withLoading
import studio.lunabee.messaging.domain.MessagingConstant
import studio.lunabee.messaging.domain.model.SharedMessage
import studio.lunabee.messaging.domain.usecase.SaveMessageUseCase
import studio.lunabee.onesafe.commonui.OSString
import studio.lunabee.onesafe.commonui.dialog.DialogAction
import studio.lunabee.onesafe.commonui.dialog.ErrorDialogState
import studio.lunabee.onesafe.commonui.snackbar.ActionSnackbarVisuals
import studio.lunabee.onesafe.messaging.senditem.model.FileShareData
import studio.lunabee.onesafe.messaging.usecase.CreateMessageWithItemSharedUseCase
import studio.lunabee.onesafe.messaging.usecase.DeleteBubblesArchiveUseCase
import kotlin.time.Clock
import kotlin.uuid.Uuid

@GenerateReducerFactory
class SendItemBubblesSelectContactReducer(
    override val coroutineScope: CoroutineScope,
    override val emitUserAction: (SendItemBubblesSelectContactAction) -> Unit,
    private val createMessageWithItemSharedUseCase: CreateMessageWithItemSharedUseCase,
    private val saveMessageUseCase: SaveMessageUseCase,
    private val deleteBubblesArchiveUseCase: DeleteBubblesArchiveUseCase,
    private val loadingManager: LoadingManager,
    private val clock: Clock,
    @FactoryArg private val itemId: Uuid,
    @FactoryArg private val includeChildren: Boolean,
) : LBSingleReducer<
    SendItemBubblesSelectContactUiState,
    SendItemBubblesSelectContactNavScope,
    SendItemBubblesSelectContactAction,
    >() {
    override suspend fun reduce(
        actualState: SendItemBubblesSelectContactUiState,
        action: SendItemBubblesSelectContactAction,
        performNavigation: (SendItemBubblesSelectContactNavScope.() -> Unit) -> Unit,
        useActivity: (suspend (Activity) -> Unit) -> Unit,
    ): ReduceResult<SendItemBubblesSelectContactUiState> = when (action) {
        is SendItemBubblesSelectContactAction.ConversationsLoaded ->
            actualState.copy(conversations = action.conversations).asResult()

        is SendItemBubblesSelectContactAction.SharedItemInfoLoaded ->
            actualState.copy(sharedItemInfo = action.sharedItemInfo).asResult()

        SendItemBubblesSelectContactAction.NavigateBack -> actualState withSideEffect {
            performNavigation { navigateBack() }
        }

        SendItemBubblesSelectContactAction.GoToBubblesHome -> actualState withSideEffect {
            performNavigation { sendItemBubblesNavigateToBubblesHome() }
        }

        is SendItemBubblesSelectContactAction.ConversationClicked -> actualState withSideEffect {
            createMessage(action.contactId)
        }

        is SendItemBubblesSelectContactAction.MessageReady ->
            actualState.copy(fileToShare = action.fileShareData).asResult()

        is SendItemBubblesSelectContactAction.ShareFailed -> actualState.copy(
            dialogState = ErrorDialogState(
                error = action.error,
                dismiss = { emitUserAction(SendItemBubblesSelectContactAction.DialogDismissed) },
                actions = listOf(
                    DialogAction.commonOk { emitUserAction(SendItemBubblesSelectContactAction.DialogDismissed) },
                ),
            ),
        ).asResult()

        SendItemBubblesSelectContactAction.DialogDismissed -> actualState.copy(dialogState = null).asResult()

        SendItemBubblesSelectContactAction.ArchiveConsumed -> actualState.copy(fileToShare = null) withSideEffect {
            deleteBubblesArchiveUseCase()
        }

        SendItemBubblesSelectContactAction.StoppedWhileSharing -> actualState withSideEffect {
            actualState.fileToShare?.let { fileShareData ->
                saveMessage(fileShareData)
                useActivity { activity ->
                    val message = activity.getString(OSString.bubbles_shareItem_successMessage)
                    val actionLabel = activity.getString(OSString.common_see)
                    performNavigation {
                        showSnackbar(
                            ActionSnackbarVisuals(
                                action = { navigateToWriteMessage(fileShareData.contactId) },
                                onDismiss = {},
                                message = message,
                                actionLabel = actionLabel,
                                duration = SnackbarDuration.Indefinite,
                                withDismissAction = false,
                            ),
                        )
                    }
                }
            }
        }
    }

    private suspend fun createMessage(contactId: Uuid) {
        loadingManager.withLoading {
            val result = createMessageWithItemSharedUseCase(
                contactId = contactId,
                itemId = itemId,
                includeChildren = includeChildren,
            ).first { it !is LBFlowResult.Loading }.asResult()
            when (result) {
                is LBResult.Failure -> emitUserAction(SendItemBubblesSelectContactAction.ShareFailed(result.throwable))

                is LBResult.Success -> emitUserAction(
                    SendItemBubblesSelectContactAction.MessageReady(
                        FileShareData(file = result.successData, contactId = contactId, safeItemId = itemId),
                    ),
                )
            }
        }
    }

    private suspend fun saveMessage(fileShareData: FileShareData) {
        saveMessageUseCase(
            plainMessage = SharedMessage(
                content = MessagingConstant.SafeItemMessageData,
                recipientId = fileShareData.contactId,
                date = clock.now(),
            ),
            contactId = fileShareData.contactId,
            id = Uuid.random(),
            channel = null,
            safeItemId = fileShareData.safeItemId,
        )
    }
}

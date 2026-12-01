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

package studio.lunabee.onesafe.bubbles.ui.decryptmessage

import android.app.Activity
import kotlinx.coroutines.CoroutineScope
import studio.lunabee.compose.presenter.GenerateReducerFactory
import studio.lunabee.compose.presenter.LBSingleReducer
import studio.lunabee.compose.presenter.ReduceResult
import studio.lunabee.compose.presenter.asResult
import studio.lunabee.compose.presenter.withSideEffect
import studio.lunabee.core.model.LBResult
import studio.lunabee.messaging.domain.usecase.ManageIncomingMessageUseCase
import studio.lunabee.messaging.domain.usecase.ManagingIncomingMessageResultData
import studio.lunabee.onesafe.bubbles.ui.extension.getBase64FromMessage
import studio.lunabee.onesafe.error.BubblesMessagingError
import studio.lunabee.onesafe.error.OSDomainError
import studio.lunabee.onesafe.error.OSError
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

@GenerateReducerFactory
class DecryptMessageReducer(
    override val coroutineScope: CoroutineScope,
    override val emitUserAction: (DecryptMessageAction) -> Unit,
    private val manageIncomingMessageUseCase: ManageIncomingMessageUseCase,
) : LBSingleReducer<DecryptMessageUiState, DecryptMessageNavScope, DecryptMessageAction>() {
    override suspend fun reduce(
        actualState: DecryptMessageUiState,
        action: DecryptMessageAction,
        performNavigation: (DecryptMessageNavScope.() -> Unit) -> Unit,
        useActivity: (suspend (Activity) -> Unit) -> Unit,
    ): ReduceResult<DecryptMessageUiState> = when (action) {
        DecryptMessageAction.NavigateBack -> actualState withSideEffect {
            performNavigation { navigateBack() }
        }

        is DecryptMessageAction.Decrypt -> actualState withSideEffect {
            decrypt(action.message, performNavigation)
        }

        is DecryptMessageAction.DecryptFailed -> actualState.copy(error = action.error).asResult()
    }

    @OptIn(ExperimentalEncodingApi::class)
    private suspend fun decrypt(
        message: String,
        performNavigation: (DecryptMessageNavScope.() -> Unit) -> Unit,
    ) {
        val messageString = message.getBase64FromMessage()
        try {
            val data = Base64.decode(messageString)
            when (val result = manageIncomingMessageUseCase(data, null)) {
                is LBResult.Success -> when (val resultData = result.successData) {
                    is ManagingIncomingMessageResultData.Invitation ->
                        performNavigation { navigateToCreateContactPopToHome(messageString) }

                    is ManagingIncomingMessageResultData.Message ->
                        performNavigation { navigateDecryptMessageToConversation(resultData.decryptResult) }

                    is ManagingIncomingMessageResultData.SafeItem ->
                        emitUserAction(DecryptMessageAction.DecryptFailed(BubblesMessagingError.Code.UNKNOWN_ERROR.get()))
                }

                is LBResult.Failure -> emitUserAction(DecryptMessageAction.DecryptFailed(result.throwable as? OSError))
            }
        } catch (e: IllegalArgumentException) {
            emitUserAction(
                DecryptMessageAction.DecryptFailed(OSDomainError(OSDomainError.Code.DECRYPT_MESSAGE_NOT_BASE64)),
            )
        }
    }
}

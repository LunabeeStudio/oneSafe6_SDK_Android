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

package studio.lunabee.onesafe.bubbles.ui.barcode

import android.app.Activity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import studio.lunabee.compose.core.LbcTextSpec
import studio.lunabee.compose.presenter.GenerateReducerFactory
import studio.lunabee.compose.presenter.LBSingleReducer
import studio.lunabee.compose.presenter.ReduceResult
import studio.lunabee.compose.presenter.asResult
import studio.lunabee.compose.presenter.withSideEffect
import studio.lunabee.core.model.LBResult
import studio.lunabee.messaging.domain.usecase.ManageIncomingMessageUseCase
import studio.lunabee.messaging.domain.usecase.ManagingIncomingMessageResultData
import studio.lunabee.onesafe.bubbles.ui.extension.getBase64FromMessage
import studio.lunabee.onesafe.commonui.OSString
import studio.lunabee.onesafe.commonui.dialog.DialogAction
import studio.lunabee.onesafe.commonui.dialog.ErrorDialogState
import studio.lunabee.onesafe.commonui.snackbar.ErrorSnackbarState
import studio.lunabee.onesafe.error.BubblesMessagingError
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

@GenerateReducerFactory
class ScanBarcodeReducer(
    override val coroutineScope: CoroutineScope,
    override val emitUserAction: (ScanBarcodeAction) -> Unit,
    private val manageIncomingMessageUseCase: ManageIncomingMessageUseCase,
) : LBSingleReducer<ScanBarcodeUiState, ScanBarcodeNavScope, ScanBarcodeAction>() {
    override suspend fun reduce(
        actualState: ScanBarcodeUiState,
        action: ScanBarcodeAction,
        performNavigation: (ScanBarcodeNavScope.() -> Unit) -> Unit,
        useActivity: (suspend (Activity) -> Unit) -> Unit,
    ): ReduceResult<ScanBarcodeUiState> = when (action) {
        ScanBarcodeAction.NavigateBack -> actualState withSideEffect {
            performNavigation { navigateBack() }
        }

        is ScanBarcodeAction.BarcodeScanned -> if (actualState.isHandled) {
            actualState.asResult()
        } else {
            actualState withSideEffect { handleQrCode(action.text, performNavigation) }
        }

        ScanBarcodeAction.Handled -> actualState.copy(isHandled = true).asResult()

        is ScanBarcodeAction.ScanFailed -> actualState.copy(
            dialogState = ErrorDialogState(
                error = action.error,
                actions = listOf(DialogAction.commonOk { emitUserAction(ScanBarcodeAction.DialogDismissed) }),
            ),
        ).asResult()

        ScanBarcodeAction.DialogDismissed -> actualState.copy(dialogState = null).asResult()

        ScanBarcodeAction.CameraPermissionDenied -> actualState withSideEffect {
            val snackbarState = ErrorSnackbarState(
                message = LbcTextSpec.StringResource(OSString.bubbles_scanbarcodeScreen_permission_deniedFeedback),
                onClick = {},
            )
            useActivity { activity ->
                performNavigation {
                    showSnackbar(snackbarState.getSnackbarVisuals(activity))
                    navigateBack()
                }
            }
        }
    }

    @OptIn(ExperimentalEncodingApi::class)
    private suspend fun handleQrCode(
        text: String,
        performNavigation: (ScanBarcodeNavScope.() -> Unit) -> Unit,
    ) {
        mutex.withLock {
            val messageString = text.getBase64FromMessage()
            try {
                val data = Base64.decode(messageString)
                when (val result = manageIncomingMessageUseCase(data, null)) {
                    is LBResult.Success -> when (val resultData = result.successData) {
                        is ManagingIncomingMessageResultData.Invitation -> {
                            emitUserAction(ScanBarcodeAction.Handled)
                            performNavigation { navigateToCreateContactPopToHome(messageString) }
                        }

                        is ManagingIncomingMessageResultData.Message -> {
                            emitUserAction(ScanBarcodeAction.Handled)
                            performNavigation { navigateToConversationPopToHome(resultData.decryptResult) }
                        }

                        is ManagingIncomingMessageResultData.SafeItem ->
                            emitUserAction(ScanBarcodeAction.ScanFailed(BubblesMessagingError.Code.UNKNOWN_ERROR.get()))
                    }

                    is LBResult.Failure -> emitUserAction(ScanBarcodeAction.ScanFailed(result.throwable))
                }
            } catch (e: IllegalArgumentException) {
                // ignore base64 errors
            }
        }
    }

    companion object {
        // Shared across instances so two scanners cannot process a barcode concurrently
        private val mutex = Mutex()
    }
}

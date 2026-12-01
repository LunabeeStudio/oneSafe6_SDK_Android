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

package studio.lunabee.onesafe.bubbles.ui.invitation

import android.app.Activity
import kotlinx.coroutines.CoroutineScope
import studio.lunabee.bubbles.domain.model.MessageSharingMode
import studio.lunabee.compose.presenter.GenerateReducerFactory
import studio.lunabee.compose.presenter.LBSingleReducer
import studio.lunabee.compose.presenter.ReduceResult
import studio.lunabee.compose.presenter.asResult
import studio.lunabee.compose.presenter.withSideEffect
import studio.lunabee.onesafe.bubbles.ui.extension.getDeepLinkFromMessage
import studio.lunabee.onesafe.commonui.dialog.DialogAction
import studio.lunabee.onesafe.commonui.dialog.ErrorDialogState
import studio.lunabee.onesafe.commonui.extension.getTextSharingIntent

@GenerateReducerFactory
class InvitationReducer(
    override val coroutineScope: CoroutineScope,
    override val emitUserAction: (InvitationAction) -> Unit,
) : LBSingleReducer<InvitationUiState, InvitationNavScope, InvitationAction>() {
    override suspend fun reduce(
        actualState: InvitationUiState,
        action: InvitationAction,
        performNavigation: (InvitationNavScope.() -> Unit) -> Unit,
        useActivity: (suspend (Activity) -> Unit) -> Unit,
    ): ReduceResult<InvitationUiState> = when (action) {
        InvitationAction.NavigateBack -> actualState withSideEffect {
            performNavigation { navigateBack() }
        }

        is InvitationAction.Loaded -> actualState.copy(
            contactName = action.contactName,
            invitationLink = action.invitationString.getDeepLinkFromMessage(MessageSharingMode.Deeplink),
        ).asResult()

        is InvitationAction.LoadFailed -> actualState.copy(
            dialogState = ErrorDialogState(
                error = action.error,
                actions = listOf(DialogAction.commonOk { emitUserAction(InvitationAction.Exit) }),
            ),
        ).asResult()

        InvitationAction.ShareInvitation -> actualState withSideEffect {
            actualState.invitationLink?.let { link ->
                useActivity { activity -> activity.startActivity(activity.getTextSharingIntent(link)) }
            }
        }

        is InvitationAction.Finish -> actualState withSideEffect {
            performNavigation {
                if (action.hasClickedShare) navigateToBubblesHome() else navigateToScanBarcode()
            }
        }

        InvitationAction.Exit -> actualState.copy(dialogState = null) withSideEffect {
            performNavigation { navigateBack() }
        }
    }
}

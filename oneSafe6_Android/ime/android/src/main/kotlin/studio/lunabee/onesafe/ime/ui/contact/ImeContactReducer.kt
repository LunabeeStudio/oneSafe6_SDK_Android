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

import android.app.Activity
import kotlinx.coroutines.CoroutineScope
import studio.lunabee.compose.presenter.GenerateReducerFactory
import studio.lunabee.compose.presenter.LBSingleReducer
import studio.lunabee.compose.presenter.ReduceResult
import studio.lunabee.compose.presenter.asResult
import studio.lunabee.compose.presenter.withSideEffect

@GenerateReducerFactory
class ImeContactReducer(
    override val coroutineScope: CoroutineScope,
    override val emitUserAction: (ImeContactAction) -> Unit,
) : LBSingleReducer<ImeContactUiState, ImeContactNavScope, ImeContactAction>() {
    override suspend fun reduce(
        actualState: ImeContactUiState,
        action: ImeContactAction,
        performNavigation: (ImeContactNavScope.() -> Unit) -> Unit,
        useActivity: (suspend (Activity) -> Unit) -> Unit,
    ): ReduceResult<ImeContactUiState> = when (action) {
        is ImeContactAction.ContactsLoaded -> actualState.copy(contacts = action.contacts).asResult()

        ImeContactAction.NavigateBack -> actualState withSideEffect {
            performNavigation { navigateBack() }
        }

        is ImeContactAction.ContactClicked -> actualState withSideEffect {
            performNavigation {
                if (action.isConversationReady) {
                    navigateToWriteMessage(action.contactId)
                } else {
                    deeplinkBubblesWriteMessage(action.contactId)
                }
            }
        }

        ImeContactAction.OpenBubblesHomeContact -> actualState withSideEffect {
            performNavigation { deeplinkBubblesHomeContact() }
        }
    }
}

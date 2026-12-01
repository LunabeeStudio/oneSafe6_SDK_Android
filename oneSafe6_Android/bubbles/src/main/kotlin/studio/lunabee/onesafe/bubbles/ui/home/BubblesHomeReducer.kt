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

import android.app.Activity
import kotlinx.coroutines.CoroutineScope
import studio.lunabee.compose.presenter.GenerateReducerFactory
import studio.lunabee.compose.presenter.LBSingleReducer
import studio.lunabee.compose.presenter.ReduceResult
import studio.lunabee.compose.presenter.asResult
import studio.lunabee.compose.presenter.withSideEffect

@GenerateReducerFactory
class BubblesHomeReducer(
    override val coroutineScope: CoroutineScope,
    override val emitUserAction: (BubblesHomeAction) -> Unit,
) : LBSingleReducer<BubblesHomeUiState, BubblesHomeNavScope, BubblesHomeAction>() {
    override suspend fun reduce(
        actualState: BubblesHomeUiState,
        action: BubblesHomeAction,
        performNavigation: (BubblesHomeNavScope.() -> Unit) -> Unit,
        useActivity: (suspend (Activity) -> Unit) -> Unit,
    ): ReduceResult<BubblesHomeUiState> = when (action) {
        is BubblesHomeAction.ContactsLoaded -> actualState.copy(
            contacts = action.contacts,
            conversation = action.conversation,
        ).asResult()

        BubblesHomeAction.NavigateBack -> actualState withSideEffect {
            performNavigation { navigateBack() }
        }

        BubblesHomeAction.CreateContactClicked -> actualState withSideEffect {
            performNavigation { navigateToCreateContact() }
        }

        BubblesHomeAction.ScanBarcodeClicked -> actualState withSideEffect {
            performNavigation { navigateToScanBarcode() }
        }

        BubblesHomeAction.DecryptMessageClicked -> actualState withSideEffect {
            performNavigation { navigateToDecryptMessage() }
        }

        BubblesHomeAction.BubblesSettingsClicked -> actualState withSideEffect {
            performNavigation { navigateToBubblesSettings() }
        }

        is BubblesHomeAction.ConversationClicked -> actualState withSideEffect {
            performNavigation { navigateToConversation(action.contactId) }
        }

        is BubblesHomeAction.ContactClicked -> actualState withSideEffect {
            performNavigation { navigateToContactDetail(action.contactId) }
        }
    }
}

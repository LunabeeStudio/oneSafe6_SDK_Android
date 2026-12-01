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

import androidx.compose.runtime.Composable
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import studio.lunabee.compose.presenter.LBFactorySinglePresenter
import javax.inject.Inject

/**
 * DecryptMessagePresenter
 *
 * @see DecryptMessageReducer
 * @see DecryptMessageUiState
 * @see DecryptMessageAction
 * @see DecryptMessageNavScope
 */
@HiltViewModel
class DecryptMessagePresenter @Inject constructor(
    reducerFactory: DecryptMessageReducerFactory,
) : LBFactorySinglePresenter<DecryptMessageUiState, DecryptMessageNavScope, DecryptMessageAction>(
    reducerFactory = reducerFactory,
) {

    override val flows: List<Flow<DecryptMessageAction>> = emptyList()

    override fun getInitialState(): DecryptMessageUiState = DecryptMessageUiState(
        error = null,
        navigateBack = { emitUserAction(DecryptMessageAction.NavigateBack) },
        decrypt = { message -> emitUserAction(DecryptMessageAction.Decrypt(message)) },
    )

    override val content: @Composable (DecryptMessageUiState) -> Unit = { DecryptMessageScreen(it) }
}

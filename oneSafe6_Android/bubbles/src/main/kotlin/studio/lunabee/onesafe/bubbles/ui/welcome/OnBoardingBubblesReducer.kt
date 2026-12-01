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

package studio.lunabee.onesafe.bubbles.ui.welcome

import android.app.Activity
import kotlinx.coroutines.CoroutineScope
import studio.lunabee.compose.presenter.GenerateReducerFactory
import studio.lunabee.compose.presenter.LBSingleReducer
import studio.lunabee.compose.presenter.ReduceResult
import studio.lunabee.compose.presenter.withSideEffect
import studio.lunabee.onesafe.domain.usecase.settings.SetAppVisitUseCase

@GenerateReducerFactory
class OnBoardingBubblesReducer(
    override val coroutineScope: CoroutineScope,
    override val emitUserAction: (OnBoardingBubblesAction) -> Unit,
    private val setAppVisitUseCase: SetAppVisitUseCase,
) : LBSingleReducer<OnBoardingBubblesUiState, OnBoardingBubblesNavScope, OnBoardingBubblesAction>() {
    override suspend fun reduce(
        actualState: OnBoardingBubblesUiState,
        action: OnBoardingBubblesAction,
        performNavigation: (OnBoardingBubblesNavScope.() -> Unit) -> Unit,
        useActivity: (suspend (Activity) -> Unit) -> Unit,
    ): ReduceResult<OnBoardingBubblesUiState> = when (action) {
        OnBoardingBubblesAction.NavigateBack -> actualState withSideEffect {
            performNavigation { navigateBack() }
        }

        OnBoardingBubblesAction.Start -> actualState withSideEffect {
            setAppVisitUseCase.setHasDoneOnboardingBubbles()
            performNavigation { navigateOnBoardingToBubblesHome() }
        }
    }
}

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

import androidx.compose.runtime.Composable
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import studio.lunabee.compose.presenter.LBFactorySinglePresenter
import javax.inject.Inject

/**
 * ScanBarcodePresenter
 *
 * @see ScanBarcodeReducer
 * @see ScanBarcodeUiState
 * @see ScanBarcodeAction
 * @see ScanBarcodeNavScope
 */
@HiltViewModel
class ScanBarcodePresenter @Inject constructor(
    reducerFactory: ScanBarcodeReducerFactory,
) : LBFactorySinglePresenter<ScanBarcodeUiState, ScanBarcodeNavScope, ScanBarcodeAction>(reducerFactory = reducerFactory) {

    override val flows: List<Flow<ScanBarcodeAction>> = emptyList()

    override fun getInitialState(): ScanBarcodeUiState = ScanBarcodeUiState(
        isHandled = false,
        dialogState = null,
        navigateBack = { emitUserAction(ScanBarcodeAction.NavigateBack) },
        barcodeScanned = { text -> emitUserAction(ScanBarcodeAction.BarcodeScanned(text)) },
        cameraPermissionDenied = { emitUserAction(ScanBarcodeAction.CameraPermissionDenied) },
    )

    override val content: @Composable (ScanBarcodeUiState) -> Unit = { ScanBarcodeScreen(it) }
}

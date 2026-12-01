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

package studio.lunabee.onesafe.bubbles.ui.contact.form.frominvitation

import androidx.compose.runtime.Stable
import studio.lunabee.compose.presenter.PresenterUiState
import studio.lunabee.onesafe.bubbles.ui.contact.model.MessageSharingModeUi
import studio.lunabee.onesafe.commonui.dialog.DialogState

@Stable
data class CreateContactFromInvitationUiState(
    val name: String,
    val sharingMessageMode: MessageSharingModeUi,
    val isInvitationAccepted: Boolean,
    val dialogState: DialogState?,
    val navigateBack: () -> Unit,
    val nameChanged: (String) -> Unit,
    val sharingModeChanged: (MessageSharingModeUi) -> Unit,
    val acceptInvitation: () -> Unit,
) : PresenterUiState

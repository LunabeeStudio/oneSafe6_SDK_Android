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

package studio.lunabee.onesafe.bubbles.ui.contact.form.fromscratch

import androidx.compose.runtime.Composable
import studio.lunabee.onesafe.bubbles.ui.contact.form.common.ContactFormScreen
import studio.lunabee.onesafe.bubbles.ui.contact.form.common.ContactFormType
import studio.lunabee.onesafe.commonui.dialog.DefaultAlertDialog
import kotlin.uuid.Uuid

@Composable
fun CreateContactFromScratchScreen(
    uiState: CreateContactFromScratchUiState,
) {
    uiState.dialogState?.DefaultAlertDialog()

    ContactFormScreen(
        type = ContactFormType.FromScratch,
        onBackClick = uiState.navigateBack,
        onInviteClick = uiState.invite,
        onSharingMessageModeChange = uiState.sharingModeChanged,
        sharingMessageMode = uiState.sharingMessageMode,
        contactName = uiState.name,
        onContactNameChange = uiState.nameChanged,
    )
}

interface CreateContactFromScratchNavScope {
    val navigateBack: () -> Unit
    val navigateToInvitationPopToHome: (Uuid) -> Unit
}

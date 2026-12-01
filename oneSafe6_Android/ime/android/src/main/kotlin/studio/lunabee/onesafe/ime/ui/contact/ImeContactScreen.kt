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

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import studio.lunabee.onesafe.ime.ui.OSImeScreen
import studio.lunabee.onesafe.ui.UiConstants
import studio.lunabee.onesafe.ui.theme.LocalDesignSystem
import kotlin.uuid.Uuid

/**
 * The two IME destinations showing this screen share one presenter instance but not the same exit affordance: selecting
 * a contact closes the keyboard UI, changing one goes back to the message. The icon is therefore per composition, not
 * per presenter.
 */
val LocalImeContactExitIcon: ProvidableCompositionLocal<Int> =
    compositionLocalOf { error("ImeContact exit icon not provided") }

@Composable
fun ImeContactScreen(
    uiState: ImeContactUiState,
) {
    ImeContactScreen(uiState = uiState, exitIcon = LocalImeContactExitIcon.current)
}

@Composable
private fun ImeContactScreen(
    uiState: ImeContactUiState,
    @DrawableRes exitIcon: Int,
) {
    val contacts = uiState.contacts
    when {
        contacts == null -> OSImeScreen(
            testTag = UiConstants.TestTag.Screen.FilledContactScreen,
            background = LocalDesignSystem.current.bubblesBackGround(),
        ) {
            Box(Modifier.fillMaxSize())
        }

        contacts.isEmpty() -> ImeContactEmptyScreen(
            navigateBack = uiState.navigateBack,
            navigateToBubblesHomeContact = uiState.openBubblesHomeContact,
        )

        else -> ImeContactFilledScreen(
            contacts = contacts,
            navigateBack = uiState.navigateBack,
            onClickOnContact = uiState.contactClicked,
            exitIcon = exitIcon,
            navigateToBubblesHomeContact = uiState.openBubblesHomeContact,
        )
    }
}

interface ImeContactNavScope {
    val navigateBack: () -> Unit
    val navigateToWriteMessage: (Uuid) -> Unit
    val deeplinkBubblesHomeContact: () -> Unit
    val deeplinkBubblesWriteMessage: (Uuid) -> Unit
}

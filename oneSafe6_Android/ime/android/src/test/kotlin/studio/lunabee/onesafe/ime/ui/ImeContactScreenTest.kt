/*
 * Copyright (c) 2023-2023 Lunabee Studio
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

package studio.lunabee.onesafe.ime.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import studio.lunabee.onesafe.bubbles.ui.model.UIBubblesContactInfo
import studio.lunabee.onesafe.commonui.DefaultNameProvider
import studio.lunabee.onesafe.commonui.OSDrawable
import studio.lunabee.onesafe.ime.ui.contact.ImeContactAction
import studio.lunabee.onesafe.ime.ui.contact.ImeContactNavScope
import studio.lunabee.onesafe.ime.ui.contact.ImeContactPage
import studio.lunabee.onesafe.ime.ui.contact.ImeContactReducer
import studio.lunabee.onesafe.ime.ui.contact.ImeContactScreen
import studio.lunabee.onesafe.ime.ui.contact.ImeContactUiState
import studio.lunabee.onesafe.ime.ui.contact.LocalImeContactExitIcon
import studio.lunabee.onesafe.test.OSComposeUnitTest
import studio.lunabee.onesafe.test.page.assertShown
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.uuid.Uuid

class ImeContactScreenTest : OSComposeUnitTest() {

    private val onClickOnContact: (Uuid, Boolean) -> Unit = mockk(relaxed = true)
    private val navScope: RecordingNavScope = RecordingNavScope()

    @Test
    fun test_empty_select_contact_screen() {
        setScreen(uiState(contacts = emptyList())) {
            ImeContactPage(this).assertNoContactShown()
        }
    }

    @Test
    fun test_full_select_contact_screen() {
        val contact1Name = "toto"
        val contact2Name = "tata"
        val contact1 = UIBubblesContactInfo(
            id = Uuid.random(),
            nameProvider = DefaultNameProvider(contact1Name),
            isConversationReady = true,
        )
        val contact2 = UIBubblesContactInfo(
            id = Uuid.random(),
            nameProvider = DefaultNameProvider(contact2Name),
            isConversationReady = true,
        )

        setScreen(uiState(contacts = listOf(contact1, contact2))) {
            val page = ImeContactPage(this).assertShown()
            page.clickContact(contact1Name)
            verify(exactly = 1) { onClickOnContact.invoke(contact1.id, true) }

            page.clickContact(contact2Name)
            verify(exactly = 1) { onClickOnContact.invoke(contact2.id, true) }
        }
    }

    @Test
    fun ready_contact_opens_write_message_test() {
        val contactId = Uuid.random()

        reduce(ImeContactAction.ContactClicked(contactId = contactId, isConversationReady = true))

        assertEquals(listOf("navigateToWriteMessage:$contactId"), navScope.calls)
    }

    @Test
    fun not_ready_contact_deeplinks_to_bubbles_test() {
        val contactId = Uuid.random()

        reduce(ImeContactAction.ContactClicked(contactId = contactId, isConversationReady = false))

        assertEquals(listOf("deeplinkBubblesWriteMessage:$contactId"), navScope.calls)
    }

    private fun reduce(action: ImeContactAction) {
        runTest {
            val reducer = ImeContactReducer(
                coroutineScope = CoroutineScope(coroutineContext),
                emitUserAction = {},
            )
            reducer.reduce(
                actualState = uiState(contacts = emptyList()),
                action = action,
                performNavigation = { navigate -> navScope.navigate() },
                useActivity = {},
            ).sideEffect?.invoke()
        }
    }

    private fun uiState(contacts: List<UIBubblesContactInfo>): ImeContactUiState = ImeContactUiState(
        contacts = contacts,
        navigateBack = {},
        contactClicked = onClickOnContact,
        openBubblesHomeContact = {},
    )

    private fun setScreen(
        uiState: ImeContactUiState,
        block: ComposeUiTest.() -> Unit,
    ) {
        runComposeTest {
            setContent {
                CompositionLocalProvider(LocalImeContactExitIcon provides OSDrawable.ic_close) {
                    ImeContactScreen(uiState = uiState)
                }
            }
            block()
        }
    }

    private class RecordingNavScope : ImeContactNavScope {
        val calls: MutableList<String> = mutableListOf()
        override val navigateBack: () -> Unit = { calls += "navigateBack" }
        override val navigateToWriteMessage: (Uuid) -> Unit = { calls += "navigateToWriteMessage:$it" }
        override val deeplinkBubblesHomeContact: () -> Unit = { calls += "deeplinkBubblesHomeContact" }
        override val deeplinkBubblesWriteMessage: (Uuid) -> Unit = { calls += "deeplinkBubblesWriteMessage:$it" }
    }
}

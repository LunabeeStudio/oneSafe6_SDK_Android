/*
 * Copyright (c) 2023 Lunabee Studio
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
 *
 * Created by Lunabee Studio / Date - 5/30/2023 - for the oneSafe6 SDK.
 * Last modified 5/30/23, 5:09 PM
 */

package studio.lunabee.onesafe.ime.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.text.input.TextFieldValue
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import studio.lunabee.bubbles.domain.model.MessageSharingMode
import studio.lunabee.onesafe.atom.OSImageSpec
import studio.lunabee.onesafe.commonui.DefaultNameProvider
import studio.lunabee.onesafe.commonui.OSDrawable
import studio.lunabee.onesafe.messaging.writemessage.model.BubblesWritingMessage
import studio.lunabee.onesafe.messaging.writemessage.model.WriteConversationState
import studio.lunabee.onesafe.messaging.writemessage.screen.WriteMessageNavScope
import studio.lunabee.onesafe.messaging.writemessage.screen.WriteMessagePage
import studio.lunabee.onesafe.messaging.writemessage.screen.WriteMessageRoute
import studio.lunabee.onesafe.messaging.writemessage.screen.WriteMessageUiState
import studio.lunabee.onesafe.messaging.writemessage.viewmodel.WriteMessageViewModel
import studio.lunabee.onesafe.test.OSComposeUnitTest
import studio.lunabee.onesafe.test.OSTestConfig
import studio.lunabee.onesafe.test.testUUIDs
import kotlin.uuid.Uuid
import kotlin.test.Test

class WriteMessageScreenTest : OSComposeUnitTest() {

    private val plainMessage = "Plain Message"
    private val preview = testUUIDs[0].toString()

    private val mockkVm: WriteMessageViewModel = mockk {
        every { uiState } returns MutableStateFlow(
            WriteMessageUiState.Data(
                contactId = testUUIDs.random(OSTestConfig.random),
                nameProvider = DefaultNameProvider("Florian"),
                message = BubblesWritingMessage(TextFieldValue(plainMessage), preview),
                messageSharingMode = MessageSharingMode.CypherText,
                conversationState = WriteConversationState.Ready,
                isCorrupted = false,
            ),
        )
        every { conversation } returns emptyFlow()
        every { dialogState } returns MutableStateFlow(null)
        every { snackbarState } returns MutableStateFlow(null)
        every { onPlainMessageChange(any()) } returns Unit
    }
    private val onClickOnChangeContact: () -> Unit = mockk(relaxed = true)

    @Test
    fun change_contact_test() {
        setScreen {
            val page = WriteMessagePage(this)
            page.assertTextShown(plainMessage)
            page.assertTextShown(preview)

            // Test change contact interaction
            page.changeContact()
            verify(exactly = 1) { onClickOnChangeContact.invoke() }
        }
    }

    @Test
    fun corrupted_test() {
        every { mockkVm.uiState } returns MutableStateFlow(
            WriteMessageUiState.Data(
                contactId = testUUIDs.random(OSTestConfig.random),
                nameProvider = DefaultNameProvider("Florian"),
                message = BubblesWritingMessage(TextFieldValue(""), ""),
                messageSharingMode = MessageSharingMode.CypherText,
                conversationState = WriteConversationState.Ready,
                isCorrupted = true,
            ),
        )
        setScreen {
            val page = WriteMessagePage(this)
            page.assertSendDisabled()

            // Test change contact interaction
            page.changeContact()
            verify(exactly = 1) { onClickOnChangeContact.invoke() }
        }
    }

    private fun setScreen(
        block: ComposeUiTest.() -> Unit,
    ) {
        runComposeTest {
            setContent {
                with(object : WriteMessageNavScope {
                    override val navigationToInvitation: (Uuid) -> Unit = {}
                    override val navigateToContactDetail: (Uuid) -> Unit = {}
                    override val navigateBack: () -> Unit = {}
                    override val deeplinkBubblesWriteMessage: ((contactId: Uuid) -> Unit) = { _ -> }
                    override val navigateToItemDetail: (Uuid) -> Unit = {}
                }) {
                    WriteMessageRoute(
                        onChangeRecipient = onClickOnChangeContact,
                        sendMessage = { _, _, _ -> },
                        contactIdFlow = MutableStateFlow(null),
                        sendIcon = OSImageSpec.Drawable(OSDrawable.ic_share),
                        viewModel = mockkVm,
                        resendMessage = { _, _ -> },
                    )
                }
            }
            block()
        }
    }
}

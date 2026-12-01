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
 *
 * Created by Lunabee Studio / Date - 7/11/2023 - for the oneSafe6 SDK.
 * Last modified 11/07/2023 11:02
 */

package studio.lunabee.onesafe.bubbles.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.launch
import studio.lunabee.compose.core.LbcTextSpec
import studio.lunabee.onesafe.atom.OSImageSpec
import studio.lunabee.onesafe.atom.OSScreen
import studio.lunabee.onesafe.atom.button.OSIconButton
import studio.lunabee.onesafe.atom.button.defaults.OSIconButtonDefaults
import studio.lunabee.onesafe.bubbles.ui.contact.EmptyContactsScreen
import studio.lunabee.onesafe.bubbles.ui.contact.FilledContactsScreen
import studio.lunabee.onesafe.bubbles.ui.conversation.AppEmptyConversationScreen
import studio.lunabee.onesafe.bubbles.ui.conversation.AppFilledConversationScreen
import studio.lunabee.onesafe.bubbles.ui.home.composable.AddContactDropdownMenu
import studio.lunabee.onesafe.bubbles.ui.home.model.BubblesTabsData
import studio.lunabee.onesafe.bubbles.ui.model.UIBubblesContactInfo
import studio.lunabee.onesafe.commonui.OSDrawable
import studio.lunabee.onesafe.commonui.OSString
import studio.lunabee.onesafe.commonui.action.topAppBarOptionNavBack
import studio.lunabee.onesafe.model.OSActionState
import studio.lunabee.onesafe.model.TopAppBarOptionTrailing
import studio.lunabee.onesafe.molecule.OSTopAppBar
import studio.lunabee.onesafe.molecule.tabs.OSTabs
import studio.lunabee.onesafe.ui.UiConstants
import studio.lunabee.onesafe.ui.res.OSDimens
import studio.lunabee.onesafe.ui.theme.OSPreviewOnSurfaceTheme
import studio.lunabee.onesafe.utils.OsDefaultPreview
import kotlin.uuid.Uuid

@Composable
fun BubblesHomeScreen(
    uiState: BubblesHomeUiState,
) {
    OSScreen(testTag = UiConstants.TestTag.Screen.BubblesHomeScreen) {
        Column(
            modifier = Modifier.fillMaxSize(),
        ) {
            OSTopAppBar(
                title = LbcTextSpec.StringResource(OSString.bubbles_title),
                options = listOf(
                    topAppBarOptionNavBack(uiState.navigateBack),
                    TopAppBarOptionTrailing {
                        var isMenuExpanded by remember { mutableStateOf(false) }
                        Box {
                            OSIconButton(
                                image = OSImageSpec.Drawable(OSDrawable.ic_add),
                                onClick = { isMenuExpanded = true },
                                buttonSize = OSDimens.SystemButtonDimension.NavBarAction,
                                modifier = Modifier
                                    .testTag(tag = UiConstants.TestTag.OSAppBarMenu),
                                contentDescription = LbcTextSpec.StringResource(OSString.bubbles_inviteContact),
                                colors = OSIconButtonDefaults.secondaryIconButtonColors(state = OSActionState.Enabled),
                            )
                            AddContactDropdownMenu(
                                isMenuExpended = isMenuExpanded,
                                onDismiss = { isMenuExpanded = false },
                                onCreateContactClick = uiState.createContact,
                                onScanClick = uiState.scanBarcode,
                            )
                        }
                    },
                ),
            )
            // Wait for the contact list before composing the tabs, so the selected tab is already the right one at the first
            // composition. Selecting it afterwards would slide the tab indicator across, and would show the conversation tab for
            // a frame.
            uiState.contacts?.let { contacts ->
                BubblesHomeTabsPager(uiState = uiState, contacts = contacts)
            }
        }
    }
}

@Composable
private fun BubblesHomeTabsPager(
    uiState: BubblesHomeUiState,
    contacts: List<UIBubblesContactInfo>,
) {
    val hasNoContact = contacts.isEmpty()
    // Only the initial page depends on the contact list, so adding or removing a contact later does not move the user.
    val initialPage = uiState.initialTab ?: if (hasNoContact) BubblesHomeTab.Contacts else BubblesHomeTab.Conversations
    val pagerState = rememberPagerState(
        initialPage = initialPage.ordinal,
        initialPageOffsetFraction = 0f,
        pageCount = { BubblesHomeTab.entries.size },
    )
    val coroutineScope = rememberCoroutineScope()

    OSTabs(
        data = BubblesHomeTab.entries.map { entry ->
            BubblesTabsData(
                title = entry.title,
                contentDescription = null,
                hasNotification = if (entry == BubblesHomeTab.Conversations) {
                    uiState.conversation?.any { conv -> conv.hasUnreadMessage } == true
                } else {
                    false
                },
            )
        },
        selectedTabIndex = pagerState.currentPage,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = OSDimens.SystemSpacing.Small),
        onTabSelected = { idx -> coroutineScope.launch { pagerState.animateScrollToPage(idx) } },
    )
    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
    ) { pageNumber ->
        when (pageNumber) {
            BubblesHomeTab.Conversations.ordinal -> {
                if (hasNoContact) {
                    AppEmptyConversationScreen(
                        modifier = Modifier.testTag(UiConstants.TestTag.Screen.BubblesHomeScreenConversationTab),
                        onDecryptClick = uiState.decryptMessage,
                        onSettingClick = uiState.openBubblesSettings,
                        isOSKShown = uiState.isOSKShown,
                    )
                } else {
                    AppFilledConversationScreen(
                        modifier = Modifier.testTag(UiConstants.TestTag.Screen.BubblesHomeScreenConversationTab),
                        contacts = uiState.conversation ?: listOf(),
                        onConversationClick = uiState.openConversation,
                        onDecryptClick = uiState.decryptMessage,
                        onSettingClick = uiState.openBubblesSettings,
                        isOSKShown = uiState.isOSKShown,
                    )
                }
            }

            BubblesHomeTab.Contacts.ordinal -> {
                if (hasNoContact) {
                    EmptyContactsScreen(
                        modifier = Modifier.testTag(UiConstants.TestTag.Screen.BubblesHomeScreenContactTab),
                        onAddContactClick = uiState.createContact,
                        onScanClick = uiState.scanBarcode,
                    )
                } else {
                    FilledContactsScreen(
                        modifier = Modifier.testTag(UiConstants.TestTag.Screen.BubblesHomeScreenContactTab),
                        onAddContactClick = uiState.createContact,
                        onScanClick = uiState.scanBarcode,
                        contacts = contacts,
                        onContactClick = uiState.openContactDetail,
                    )
                }
            }
        }
    }
}

interface BubblesHomeNavScope {
    val navigateToBubblesSettings: () -> Unit
    val navigateToConversation: (contactId: Uuid) -> Unit
    val navigateBack: () -> Unit
    val navigateToContactDetail: (contactId: Uuid) -> Unit
    val navigateToCreateContact: () -> Unit
    val navigateToScanBarcode: () -> Unit
    val navigateToDecryptMessage: () -> Unit
}

@OsDefaultPreview
@Composable
private fun BubblesHomeScreenPreview() {
    OSPreviewOnSurfaceTheme {
        BubblesHomeScreen(previewUiState(contacts = emptyList(), initialTab = BubblesHomeTab.Contacts))
    }
}

@OsDefaultPreview
@Composable
private fun BubblesHomeScreenLoadingPreview() {
    OSPreviewOnSurfaceTheme {
        BubblesHomeScreen(previewUiState(contacts = null, initialTab = null))
    }
}

private fun previewUiState(
    contacts: List<UIBubblesContactInfo>?,
    initialTab: BubblesHomeTab?,
): BubblesHomeUiState = BubblesHomeUiState(
    contacts = contacts,
    conversation = null,
    isOSKShown = true,
    initialTab = initialTab,
    navigateBack = {},
    createContact = {},
    scanBarcode = {},
    decryptMessage = {},
    openBubblesSettings = {},
    openConversation = {},
    openContactDetail = {},
)

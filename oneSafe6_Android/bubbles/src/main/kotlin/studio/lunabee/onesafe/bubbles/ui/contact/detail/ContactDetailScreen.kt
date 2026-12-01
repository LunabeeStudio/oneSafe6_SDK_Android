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
 * Created by Lunabee Studio / Date - 7/12/2023 - for the oneSafe6 SDK.
 * Last modified 12/07/2023 11:09
 */

package studio.lunabee.onesafe.bubbles.ui.contact.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import studio.lunabee.compose.core.LbcTextSpec
import studio.lunabee.onesafe.animation.OSTopBarAnimatedVisibility
import studio.lunabee.onesafe.animation.rememberOSTopBarVisibilityNestedScrollConnection
import studio.lunabee.onesafe.atom.OSScreen
import studio.lunabee.onesafe.atom.lazyVerticalOSRegularSpacer
import studio.lunabee.onesafe.bubbles.ui.contact.composables.ModeMessageShared
import studio.lunabee.onesafe.bubbles.ui.contact.detail.ContactDetailUiState.UIConversationState
import studio.lunabee.onesafe.bubbles.ui.contact.model.MessageSharingModeUi
import studio.lunabee.onesafe.commonui.OSNameProvider
import studio.lunabee.onesafe.commonui.OSString
import studio.lunabee.onesafe.commonui.action.topAppBarOptionEdit
import studio.lunabee.onesafe.commonui.action.topAppBarOptionNavBack
import studio.lunabee.onesafe.commonui.dialog.DefaultAlertDialog
import studio.lunabee.onesafe.extension.loremIpsum
import studio.lunabee.onesafe.molecule.OSTopAppBar
import studio.lunabee.onesafe.ui.UiConstants
import studio.lunabee.onesafe.ui.res.OSDimens
import studio.lunabee.onesafe.ui.theme.OSPreviewBackgroundTheme
import studio.lunabee.onesafe.ui.theme.OSUserTheme
import studio.lunabee.onesafe.utils.OsDefaultPreview
import kotlin.uuid.Uuid

@Composable
fun ContactDetailScreen(
    uiState: ContactDetailUiState,
) {
    uiState.dialogState?.DefaultAlertDialog()

    val nameProvider = uiState.nameProvider
    val conversationState = uiState.conversationState
    if (nameProvider == null || conversationState == null) {
        OSScreen(testTag = "") {
            Box(modifier = Modifier.fillMaxSize())
        }
    } else {
        ContactDetailScreen(
            uiState = uiState,
            nameProvider = nameProvider,
            conversationState = conversationState,
        )
    }
}

@Composable
private fun ContactDetailScreen(
    uiState: ContactDetailUiState,
    nameProvider: OSNameProvider,
    conversationState: UIConversationState,
) {
    val lazyListState: LazyListState = rememberLazyListState()
    val nestedScrollConnection = rememberOSTopBarVisibilityNestedScrollConnection(lazyListState)
    var bottomSheetMessageSharingIsVisible by rememberSaveable { mutableStateOf(false) }

    OSUserTheme(customPrimaryColor = uiState.color) {
        OSScreen(testTag = UiConstants.TestTag.Screen.ContactDetailScreen) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize(),
                state = lazyListState,
                contentPadding = PaddingValues(
                    start = OSDimens.SystemSpacing.Regular,
                    end = OSDimens.SystemSpacing.Regular,
                    top = OSDimens.ItemTopBar.Height,
                ),
            ) {
                ContactDetailScreenFactory.title(nameProvider = nameProvider, lazyListScope = this)
                ContactDetailScreenFactory.conversationStateCard(
                    conversationState = conversationState,
                    contactName = nameProvider,
                    lazyListScope = this,
                )
                lazyVerticalOSRegularSpacer()
                ContactDetailScreenFactory.actionCard(
                    conversationState = conversationState,
                    onConversationClick = uiState.openConversation,
                    onResendInvitationClick = uiState.resendInvitation,
                    onResendResponseClick = uiState.resendResponse,
                    onScanResponseClick = uiState.scanResponse,
                    lazyListScope = this,
                    onResetConversation = uiState.resetConversation,
                )
                lazyVerticalOSRegularSpacer()
                item {
                    ModeMessageShared(
                        sharingModeUi = uiState.messageSharingModeUi,
                        onSharingMessageModeChange = uiState.changeMessageSharingMode,
                        isVisible = bottomSheetMessageSharingIsVisible,
                        onVisibleChange = { bottomSheetMessageSharingIsVisible = !bottomSheetMessageSharingIsVisible },
                    )
                }
                lazyVerticalOSRegularSpacer()
                ContactDetailScreenFactory.removeContactCard(onClick = uiState.removeContact, lazyListScope = this)
            }
            OSTopBarAnimatedVisibility(visible = nestedScrollConnection.isTopBarVisible) {
                val appBarOptions = buildList {
                    this += topAppBarOptionNavBack(uiState.navigateBack)
                    if (conversationState != UIConversationState.Indecipherable) {
                        this += topAppBarOptionEdit(
                            description = LbcTextSpec.StringResource(OSString.bubbles_contactDetail_editAction),
                            onEditItemClick = uiState.editContact,
                        )
                    }
                }
                OSTopAppBar(
                    modifier = Modifier
                        .testTag(UiConstants.TestTag.Item.ItemDetailsTopBar)
                        .statusBarsPadding()
                        .align(Alignment.TopCenter),
                    options = appBarOptions,
                )
            }
        }
    }
}

interface ContactDetailNavScope {
    val navigateBack: () -> Unit
    val navigateToConversation: (Uuid) -> Unit
    val navigateToInvitation: (Uuid) -> Unit
    val navigateToResponse: (Uuid) -> Unit
    val navigateToScanBarcode: () -> Unit
    val navigateToContactEdition: (Uuid) -> Unit
    val navigateBackToBubbles: () -> Unit
}

@Composable
@OsDefaultPreview
private fun ContactDetailScreenDataPreview() {
    OSPreviewBackgroundTheme {
        ContactDetailScreen(previewUiState(UIConversationState.Running))
    }
}

@Composable
@OsDefaultPreview
private fun ContactDetailScreenCorruptedPreview() {
    OSPreviewBackgroundTheme {
        ContactDetailScreen(previewUiState(UIConversationState.Indecipherable))
    }
}

private fun previewUiState(conversationState: UIConversationState): ContactDetailUiState = ContactDetailUiState(
    nameProvider = OSNameProvider.fromName(loremIpsum(1), false),
    messageSharingModeUi = MessageSharingModeUi.Deeplinks,
    conversationState = conversationState,
    color = null,
    dialogState = null,
    navigateBack = {},
    openConversation = {},
    resendInvitation = {},
    resendResponse = {},
    scanResponse = {},
    editContact = {},
    removeContact = {},
    resetConversation = {},
    changeMessageSharingMode = {},
)

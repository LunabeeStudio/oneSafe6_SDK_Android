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

package studio.lunabee.onesafe.bubbles.ui.invitation

import androidx.compose.runtime.Composable
import androidx.lifecycle.SavedStateHandle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import studio.lunabee.bubbles.domain.usecase.ContactLocalDecryptUseCase
import studio.lunabee.bubbles.domain.usecase.GetContactUseCase
import studio.lunabee.compose.presenter.LBFactorySinglePresenter
import studio.lunabee.core.model.LBResult
import studio.lunabee.messaging.domain.usecase.GetInvitationMessageUseCase
import javax.inject.Inject
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.uuid.Uuid

/**
 * InvitationPresenter
 *
 * @see InvitationReducer
 * @see InvitationUiState
 * @see InvitationAction
 * @see InvitationNavScope
 */
@OptIn(ExperimentalEncodingApi::class)
@HiltViewModel
class InvitationPresenter @Inject constructor(
    private val getInvitationMessageUseCase: GetInvitationMessageUseCase,
    private val getContactUseCase: GetContactUseCase,
    private val contactLocalDecryptUseCase: ContactLocalDecryptUseCase,
    savedStateHandle: SavedStateHandle,
    reducerFactory: InvitationReducerFactory,
) : LBFactorySinglePresenter<InvitationUiState, InvitationNavScope, InvitationAction>(reducerFactory = reducerFactory) {

    private val contactId: Uuid = savedStateHandle
        .get<String>(InvitationDestination.ContactIdArgs)
        ?.let { Uuid.parse(it) }
        ?: error("Missing contact id in args")

    override val flows: List<Flow<InvitationAction>> = listOf(
        flow {
            // TODO <bubbles> what if null?
            getContactUseCase(contactId)?.encName?.let { encName ->
                val decryptedNameResult = contactLocalDecryptUseCase(encName, contactId, String::class)
                when (val invitationStringRes = getInvitationMessageUseCase(contactId)) {
                    is LBResult.Failure -> emit(InvitationAction.LoadFailed(invitationStringRes.throwable))

                    is LBResult.Success -> emit(
                        InvitationAction.Loaded(
                            // TODO <bubbles> is null expected? -> handle result?
                            contactName = decryptedNameResult.data.orEmpty(),
                            invitationString = Base64.encode(invitationStringRes.successData),
                        ),
                    )
                }
            }
        },
    )

    override fun getInitialState(): InvitationUiState = InvitationUiState(
        contactName = null,
        invitationLink = null,
        dialogState = null,
        navigateBack = { emitUserAction(InvitationAction.NavigateBack) },
        shareInvitation = { emitUserAction(InvitationAction.ShareInvitation) },
        finish = { hasClickedShare -> emitUserAction(InvitationAction.Finish(hasClickedShare)) },
    )

    override val content: @Composable (InvitationUiState) -> Unit = { InvitationScreen(it) }
}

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

package studio.lunabee.onesafe.bubbles.ui.contact.form.edit

import android.app.Activity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.firstOrNull
import studio.lunabee.bubbles.domain.model.MessageSharingMode
import studio.lunabee.bubbles.domain.repository.ContactRepository
import studio.lunabee.bubbles.domain.usecase.ContactLocalDecryptUseCase
import studio.lunabee.bubbles.domain.usecase.UpdateContactUseCase
import studio.lunabee.compose.presenter.FactoryArg
import studio.lunabee.compose.presenter.GenerateReducerFactory
import studio.lunabee.compose.presenter.LBSingleReducer
import studio.lunabee.compose.presenter.ReduceResult
import studio.lunabee.compose.presenter.asResult
import studio.lunabee.compose.presenter.withSideEffect
import studio.lunabee.core.model.LBResult
import studio.lunabee.loading.LoadingManager
import studio.lunabee.loading.withLoading
import studio.lunabee.onesafe.bubbles.ui.contact.model.MessageSharingModeUi
import studio.lunabee.onesafe.commonui.dialog.DialogAction
import studio.lunabee.onesafe.commonui.dialog.ErrorDialogState
import kotlin.uuid.Uuid

@GenerateReducerFactory
class EditContactReducer(
    override val coroutineScope: CoroutineScope,
    override val emitUserAction: (EditContactAction) -> Unit,
    private val updateContactUseCase: UpdateContactUseCase,
    private val loadingManager: LoadingManager,
    private val contactRepository: ContactRepository,
    private val contactLocalDecryptUseCase: ContactLocalDecryptUseCase,
    @FactoryArg private val contactId: Uuid,
) : LBSingleReducer<EditContactUiState, EditContactNavScope, EditContactAction>() {
    override suspend fun reduce(
        actualState: EditContactUiState,
        action: EditContactAction,
        performNavigation: (EditContactNavScope.() -> Unit) -> Unit,
        useActivity: (suspend (Activity) -> Unit) -> Unit,
    ): ReduceResult<EditContactUiState> = when (action) {
        EditContactAction.NavigateBack -> actualState withSideEffect {
            performNavigation { navigateBack() }
        }

        EditContactAction.Load -> actualState withSideEffect {
            contactRepository.getContactFlow(contactId).firstOrNull()?.let { contact ->
                val name = contactLocalDecryptUseCase(contact.encName, contact.id, String::class).data
                val sharingMode = contactLocalDecryptUseCase(
                    contact.encSharingMode,
                    contact.id,
                    MessageSharingMode::class,
                ).data?.let { MessageSharingModeUi.fromMode(it) }
                emitUserAction(
                    EditContactAction.Loaded(
                        name = name.orEmpty(),
                        sharingMessageMode = sharingMode ?: MessageSharingModeUi.Deeplinks,
                    ),
                )
            }
        }

        is EditContactAction.Loaded -> actualState.copy(
            name = action.name,
            sharingMessageMode = action.sharingMessageMode,
        ).asResult()

        is EditContactAction.NameChanged -> actualState.copy(name = action.name).asResult()

        is EditContactAction.SharingModeChanged ->
            actualState.copy(sharingMessageMode = action.sharingMessageMode).asResult()

        EditContactAction.Save -> if (actualState.isSaved) {
            actualState.asResult()
        } else {
            actualState withSideEffect { save(actualState) }
        }

        EditContactAction.Saved -> actualState.copy(isSaved = true) withSideEffect {
            performNavigation { navigateBack() }
        }

        is EditContactAction.SaveFailed -> actualState.copy(
            dialogState = ErrorDialogState(
                error = action.error,
                actions = listOf(DialogAction.commonOk { emitUserAction(EditContactAction.NavigateBack) }),
                dismiss = { emitUserAction(EditContactAction.NavigateBack) },
            ),
        ).asResult()
    }

    private suspend fun save(actualState: EditContactUiState) {
        loadingManager.withLoading {
            val result = updateContactUseCase(contactId, actualState.sharingMessageMode.mode, actualState.name)
            when (result) {
                is LBResult.Success -> emitUserAction(EditContactAction.Saved)
                is LBResult.Failure -> emitUserAction(EditContactAction.SaveFailed(result.throwable))
            }
        }
    }
}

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

package studio.lunabee.onesafe.messaging.senditem

import studio.lunabee.onesafe.bubbles.ui.model.BubblesConversationInfo
import studio.lunabee.onesafe.messaging.senditem.model.FileShareData
import studio.lunabee.onesafe.messaging.senditem.model.SharedItemInfo
import kotlin.uuid.Uuid

sealed interface SendItemBubblesSelectContactAction {
    data class ConversationsLoaded(val conversations: List<BubblesConversationInfo>) : SendItemBubblesSelectContactAction

    data class SharedItemInfoLoaded(val sharedItemInfo: SharedItemInfo) : SendItemBubblesSelectContactAction

    data object NavigateBack : SendItemBubblesSelectContactAction

    data object GoToBubblesHome : SendItemBubblesSelectContactAction

    data class ConversationClicked(val contactId: Uuid) : SendItemBubblesSelectContactAction

    data class MessageReady(val fileShareData: FileShareData) : SendItemBubblesSelectContactAction

    data class ShareFailed(val error: Throwable?) : SendItemBubblesSelectContactAction

    data object DialogDismissed : SendItemBubblesSelectContactAction

    data object ArchiveConsumed : SendItemBubblesSelectContactAction

    data object StoppedWhileSharing : SendItemBubblesSelectContactAction
}

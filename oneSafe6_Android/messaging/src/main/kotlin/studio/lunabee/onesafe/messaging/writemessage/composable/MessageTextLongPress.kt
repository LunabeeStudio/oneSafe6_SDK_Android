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
 * Created by Lunabee Studio / Date - 9/7/2023 - for the oneSafe6 SDK.
 * Last modified 9/7/23, 9:20 AM
 */

package studio.lunabee.onesafe.messaging.writemessage.composable

import androidx.compose.runtime.Composable
import studio.lunabee.onesafe.messaging.writemessage.model.ConversationUiData
import kotlin.uuid.Uuid

abstract class MessageTextLongPress {
    @Composable
    open fun Content(message: ConversationUiData.Message.Text) {
    }

    abstract fun onLongClick(id: Uuid)

    fun enabled(type: ConversationUiData.MessageType): Boolean = when (type) {
        ConversationUiData.MessageType.Message -> true
        ConversationUiData.MessageType.Invitation -> false
    }
}

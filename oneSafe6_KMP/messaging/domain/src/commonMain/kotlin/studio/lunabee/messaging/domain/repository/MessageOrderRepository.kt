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
 * Created by Lunabee Studio / Date - 6/21/2023 - for the oneSafe6 SDK.
 * Last modified 6/21/23, 9:39 AM
 */

package studio.lunabee.messaging.domain.repository

import studio.lunabee.messaging.domain.model.MessageOrder
import kotlin.uuid.Uuid

interface MessageOrderRepository {
    suspend fun getMostRecent(contactId: Uuid, exceptIds: List<Uuid>): MessageOrder?

    suspend fun getLeastRecent(contactId: Uuid, exceptIds: List<Uuid>): MessageOrder?

    suspend fun count(contactId: Uuid, exceptIds: List<Uuid>): Int

    suspend fun getAt(contactId: Uuid, position: Int, exceptIds: List<Uuid>): MessageOrder?
}

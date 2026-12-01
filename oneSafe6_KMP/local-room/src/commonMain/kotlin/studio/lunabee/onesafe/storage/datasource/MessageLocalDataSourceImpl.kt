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
 * Created by Lunabee Studio / Date - 6/20/2023 - for the oneSafe6 SDK.
 * Last modified 6/20/23, 1:28 PM
 */

package studio.lunabee.onesafe.storage.datasource

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import studio.lunabee.messaging.domain.model.MessageOrder
import studio.lunabee.messaging.domain.model.SafeMessage
import studio.lunabee.messaging.repository.datasource.MessageLocalDataSource
import studio.lunabee.messaging.repository.datasource.MessagePagingLocalDataSource
import studio.lunabee.onesafe.di.Inject
import studio.lunabee.onesafe.mapPagingValues
import studio.lunabee.onesafe.storage.dao.MessageDao
import studio.lunabee.onesafe.storage.model.RoomMessage
import kotlin.uuid.Uuid

class MessageLocalDataSourceImpl @Inject constructor(
    private val messageDao: MessageDao,
) : MessageLocalDataSource, MessagePagingLocalDataSource {
    override suspend fun save(message: SafeMessage, order: Float): Unit = messageDao
        .insert(RoomMessage.fromMessage(message, order))

    override suspend fun getAllByContact(contactId: Uuid): List<SafeMessage> = messageDao
        .getAllByContact(contactId)
        .map { it.toMessage() }

    override suspend fun getLastMessage(contactId: Uuid): Flow<SafeMessage?> = messageDao
        .getLastMessage(
            contactId,
        ).map { it?.toMessage() }

    override suspend fun getLastByContact(
        contactId: Uuid,
        exceptIds: List<Uuid>,
    ): MessageOrder? = messageDao
        .getLastMessageOrderByContact(
            contactId,
            exceptIds.map { it },
        )?.toMessageOrder()

    override suspend fun getFirstByContact(
        contactId: Uuid,
        exceptIds: List<Uuid>,
    ): MessageOrder? = messageDao
        .getFirstMessageOrderByContact(contactId, exceptIds.map { it })
        ?.toMessageOrder()

    override suspend fun countByContact(
        contactId: Uuid,
        exceptIds: List<Uuid>,
    ): Int = messageDao.countByContact(contactId, exceptIds.map { it })

    override suspend fun getAtByContact(
        position: Int,
        contactId: Uuid,
        exceptIds: List<Uuid>,
    ): MessageOrder? = messageDao
        .getMessageOrderAtByContact(
            position,
            contactId,
            exceptIds.map { it },
        )?.toMessageOrder()

    override suspend fun getByContactByOrder(
        contactId: Uuid,
        order: Float,
    ): SafeMessage = messageDao.getByContactByOrder(contactId, order).toMessage()

    override fun getAllPaged(config: PagingConfig, contactId: Uuid): Flow<PagingData<SafeMessage>> = Pager(config = config) {
        messageDao.getAllAsPagingSource(contactId)
    }.flow
        .mapPagingValues(RoomMessage::toMessage)

    override suspend fun deleteAllMessages(contactId: Uuid) {
        messageDao.deleteAllMessages(contactId)
    }

    override suspend fun deleteMessage(messageId: Uuid) {
        messageDao.deleteMessage(messageId)
    }

    override suspend fun markMessagesAsRead(contactId: Uuid) {
        messageDao.markMessagesAsRead(contactId)
    }
}

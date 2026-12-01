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
 * Created by Lunabee Studio / Date - 6/22/2023 - for the oneSafe6 SDK.
 * Last modified 6/22/23, 10:52 AM
 */

package studio.lunabee.bubbles.repository

import kotlinx.coroutines.flow.Flow
import studio.lunabee.bubbles.domain.model.contact.Contact
import studio.lunabee.bubbles.domain.model.contactkey.ContactLocalKey
import studio.lunabee.bubbles.domain.model.contactkey.ContactSharedKey
import studio.lunabee.bubbles.domain.repository.ContactRepository
import studio.lunabee.bubbles.repository.datasource.ContactLocalDataSource
import studio.lunabee.onesafe.di.Inject
import kotlin.time.Instant
import kotlin.uuid.Uuid

class ContactRepositoryImpl @Inject constructor(
    private val localDataSource: ContactLocalDataSource,
) : ContactRepository {

    override suspend fun save(contact: Contact, key: ContactLocalKey): Unit = localDataSource.saveContact(contact, key)

    override fun getAllContactsFlow(safeId: Uuid): Flow<List<Contact>> = localDataSource
        .getAllContactsFlow(safeId)

    override fun getRecentContactsFlow(
        maxNumber: Int,
        safeId: Uuid,
    ): Flow<List<Contact>> = localDataSource.getRecentContactsFlow(
        maxNumber,
        safeId,
    )

    override fun getContactFlow(id: Uuid): Flow<Contact?> = localDataSource.getContactFlow(id)

    override suspend fun getContact(id: Uuid): Contact? = localDataSource.getContact(id)

    override suspend fun getContactInSafe(id: Uuid, safeId: Uuid): Contact? = localDataSource
        .getContactInSafe(
            id,
            safeId,
        )

    override suspend fun getSharedKey(id: Uuid): ContactSharedKey? = localDataSource
        .getContactSharedKey(id)

    override suspend fun addContactSharedKey(id: Uuid, sharedKey: ContactSharedKey) {
        localDataSource.addContactSharedKey(id, sharedKey)
    }

    override suspend fun deleteContact(id: Uuid) {
        localDataSource.deleteContact(id)
    }

    override suspend fun updateMessageSharingMode(id: Uuid, encSharingMode: ByteArray, updateAt: Instant) {
        localDataSource.updateMessageSharingMode(id, encSharingMode, updateAt)
    }

    override suspend fun updateUpdatedAt(id: Uuid, updateAt: Instant) {
        localDataSource.updateUpdatedAt(id, updateAt)
    }

    override suspend fun updateContact(id: Uuid, encSharingMode: ByteArray, encName: ByteArray, updateAt: Instant) {
        localDataSource.updateContact(id, encSharingMode, encName, updateAt)
    }

    override suspend fun updateContactConsultedAt(id: Uuid, consultedAt: Instant) {
        localDataSource.updateContactConsultedAt(id, consultedAt)
    }

    override suspend fun getContactCount(safeId: Uuid): Int = localDataSource.getContactCount(safeId)

    override fun getContactCountFlow(safeId: Uuid): Flow<Int> = localDataSource.getContactCountFlow(safeId)

    override suspend fun updateContactResetConversationDate(id: Uuid, encResetConversationDate: ByteArray) {
        localDataSource.updateContactResetConversationDate(id, encResetConversationDate)
    }
}

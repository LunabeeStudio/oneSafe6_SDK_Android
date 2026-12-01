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
 * Created by Lunabee Studio / Date - 6/14/2023 - for the oneSafe6 SDK.
 * Last modified 6/14/23, 12:19 PM
 */

package studio.lunabee.onesafe.storage.datasource

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import studio.lunabee.bubbles.domain.model.contact.Contact
import studio.lunabee.bubbles.domain.model.contactkey.ContactLocalKey
import studio.lunabee.bubbles.domain.model.contactkey.ContactSharedKey
import studio.lunabee.bubbles.repository.datasource.ContactLocalDataSource
import studio.lunabee.extension.mapValues
import studio.lunabee.onesafe.di.Inject
import studio.lunabee.onesafe.storage.MainDatabase
import studio.lunabee.onesafe.storage.dao.ContactDao
import studio.lunabee.onesafe.storage.dao.ContactKeyDao
import studio.lunabee.onesafe.storage.model.RoomContact
import studio.lunabee.onesafe.storage.model.RoomContactKey
import studio.lunabee.onesafe.storage.utils.TransactionProvider
import studio.lunabee.onesafe.storage.utils.runSQL
import kotlin.time.Instant
import kotlin.uuid.Uuid

class ContactLocalDataSourceImpl @Inject constructor(
    private val dao: ContactDao,
    private val keyDao: ContactKeyDao,
    private val transactionProvider: TransactionProvider<MainDatabase>,
) : ContactLocalDataSource {

    override suspend fun saveContact(contact: Contact, key: ContactLocalKey) {
        runSQL {
            transactionProvider.runAsTransaction {
                dao.insert(RoomContact.fromBubblesContact(contact))
                keyDao.insert(RoomContactKey(contact.id, key.encKey))
            }
        }
    }

    override fun getAllContactsFlow(safeId: Uuid): Flow<List<Contact>> = dao
        .getAllInFlow(safeId)
        .mapValues { it.toContact() }

    override fun getRecentContactsFlow(maxNumber: Int, safeId: Uuid): Flow<List<Contact>> =
        dao.getRecentContactsFlow(maxNumber, safeId).mapValues { it.toContact() }

    override fun getContactFlow(id: Uuid): Flow<Contact?> = dao.getByIdFlow(id).map { it?.toContact() }

    override fun getContactCountFlow(safeId: Uuid): Flow<Int> = dao.getContactCountFlow(safeId)

    override suspend fun getContact(id: Uuid): Contact? = dao.getById(id).let { it?.toContact() }

    override suspend fun getContactInSafe(id: Uuid, safeId: Uuid): Contact? = dao
        .getByIdInSafe(
            id,
            safeId,
        ).let { it?.toContact() }

    override suspend fun getContactSharedKey(id: Uuid): ContactSharedKey? = dao
        .getContactSharedKey(id)
        ?.let(::ContactSharedKey)

    override suspend fun addContactSharedKey(id: Uuid, sharedKey: ContactSharedKey) {
        dao.addContactSharedKey(id, sharedKey.encKey)
    }

    override suspend fun deleteContact(id: Uuid) {
        dao.remote(id)
    }

    override suspend fun updateMessageSharingMode(id: Uuid, encSharingMode: ByteArray, updateAt: Instant) {
        dao.updateMessageSharingMode(id, encSharingMode, updateAt)
    }

    override suspend fun updateUpdatedAt(id: Uuid, updateAt: Instant) {
        dao.updateUpdatedAt(id, updateAt)
    }

    override suspend fun updateContact(id: Uuid, encSharingMode: ByteArray, encName: ByteArray, updateAt: Instant) {
        dao.updateContact(id, encSharingMode, encName, updateAt)
    }

    override suspend fun updateContactConsultedAt(id: Uuid, consultedAt: Instant) {
        dao.updateContactConsultedAt(id, consultedAt)
    }

    override suspend fun getContactCount(safeId: Uuid): Int = dao.getContactCount(safeId)

    override suspend fun updateContactResetConversationDate(id: Uuid, encResetConversationDate: ByteArray) {
        dao.updateContactResetConversationDate(id, encResetConversationDate)
    }
}

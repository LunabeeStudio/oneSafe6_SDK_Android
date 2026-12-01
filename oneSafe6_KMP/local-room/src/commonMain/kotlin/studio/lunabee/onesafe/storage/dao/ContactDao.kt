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
 * Last modified 6/14/23, 9:00 AM
 */

package studio.lunabee.onesafe.storage.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import studio.lunabee.onesafe.storage.model.RoomContact
import kotlin.time.Instant
import kotlin.uuid.Uuid

@Dao
interface ContactDao {
    @Insert
    suspend fun insert(contact: RoomContact)

    @Insert
    suspend fun insertAll(contacts: List<RoomContact>)

    @Query("DELETE FROM Contact WHERE safe_id is :safeId")
    suspend fun deleteAll(safeId: Uuid)

    @Query("SELECT * FROM Contact WHERE safe_id is :safeId")
    fun getAllInFlow(safeId: Uuid): Flow<List<RoomContact>>

    @Query("SELECT * FROM Contact WHERE safe_id is :safeId ORDER BY updated_at DESC LIMIT :maxNumber")
    fun getRecentContactsFlow(maxNumber: Int, safeId: Uuid): Flow<List<RoomContact>>

    @Query("SELECT * FROM Contact WHERE id = :id")
    fun getByIdFlow(id: Uuid): Flow<RoomContact?>

    @Query("SELECT COUNT(*) FROM Contact WHERE safe_id = :safeId")
    fun getContactCountFlow(safeId: Uuid): Flow<Int>

    @Query("SELECT id FROM Contact")
    suspend fun getAllIds(): List<Uuid>

    @Query("SELECT * FROM Contact WHERE id = :id")
    suspend fun getById(id: Uuid): RoomContact?

    @Query("SELECT * FROM Contact WHERE id = :id AND safe_id = :safeId")
    suspend fun getByIdInSafe(id: Uuid, safeId: Uuid): RoomContact?

    @Query("SELECT enc_shared_key FROM Contact WHERE id = :id")
    suspend fun getContactSharedKey(id: Uuid): ByteArray?

    @Query("UPDATE Contact SET enc_shared_key = :sharedKey WHERE id = :id")
    suspend fun addContactSharedKey(id: Uuid, sharedKey: ByteArray)

    @Query("DELETE FROM Contact WHERE id = :id")
    suspend fun remote(id: Uuid)

    @Query("UPDATE Contact SET enc_sharing_mode = :encSharingMode, updated_at =:updateAt WHERE id = :id")
    suspend fun updateMessageSharingMode(id: Uuid, encSharingMode: ByteArray, updateAt: Instant)

    @Query("UPDATE Contact SET enc_sharing_mode = :encSharingMode, updated_at =:updateAt, enc_name = :encName WHERE id = :id")
    suspend fun updateContact(id: Uuid, encSharingMode: ByteArray, encName: ByteArray, updateAt: Instant)

    @Query("UPDATE Contact SET updated_at =:updateAt WHERE id = :id")
    suspend fun updateUpdatedAt(id: Uuid, updateAt: Instant)

    @Query("UPDATE Contact SET consulted_at =:consultedAt WHERE id = :id")
    suspend fun updateContactConsultedAt(id: Uuid, consultedAt: Instant)

    @Query("UPDATE Contact SET enc_reset_conversation_date = :encResetConversationDate WHERE id = :id")
    suspend fun updateContactResetConversationDate(id: Uuid, encResetConversationDate: ByteArray)

    @Query("SELECT COUNT(*) FROM Contact WHERE safe_id = :safeId")
    suspend fun getContactCount(safeId: Uuid): Int
}

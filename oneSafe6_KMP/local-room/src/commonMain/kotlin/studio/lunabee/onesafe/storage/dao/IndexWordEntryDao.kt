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
 * Created by Lunabee Studio / Date - 4/7/2023 - for the oneSafe6 SDK.
 * Last modified 4/7/23, 12:24 AM
 */

package studio.lunabee.onesafe.storage.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import studio.lunabee.onesafe.domain.model.safe.SafeId
import studio.lunabee.onesafe.storage.model.RoomIndexWordEntry
import kotlin.uuid.Uuid

@Dao
interface IndexWordEntryDao {

    @Query("SELECT * FROM IndexWordEntry WHERE safe_id IS :safeId")
    fun getAll(safeId: SafeId): Flow<List<RoomIndexWordEntry>>

    @Query("DELETE FROM IndexWordEntry WHERE field_match IS NULL AND item_match = :itemId")
    suspend fun deleteNameIndexFromItemId(itemId: Uuid)

    @Insert
    suspend fun insert(entries: List<RoomIndexWordEntry>)

    @Update
    suspend fun update(entries: List<RoomIndexWordEntry>)
}

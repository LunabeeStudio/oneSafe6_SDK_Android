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

package studio.lunabee.onesafe.domain.repository

import androidx.paging.PagingConfig
import androidx.paging.PagingData
import kotlinx.coroutines.flow.Flow
import studio.lunabee.onesafe.domain.model.safe.SafeId
import studio.lunabee.onesafe.domain.model.safeitem.ItemOrder
import studio.lunabee.onesafe.domain.model.safeitem.SafeItem
import studio.lunabee.onesafe.domain.model.safeitem.SafeItemWithIdentifier
import kotlin.time.Instant
import kotlin.uuid.Uuid

interface SafeItemDeletedRepository {
    suspend fun getDeletedItemsByDeletedParent(deletedParentId: Uuid?, order: ItemOrder, safeId: SafeId): List<SafeItem>

    suspend fun getSiblingOriginalChildren(parentId: Uuid, order: ItemOrder): List<SafeItem>

    suspend fun updateSiblingOriginalChildrenParentId(parentId: Uuid, newParentId: Uuid?)

    fun countSafeItemByParentIdDeletedFlow(parentId: Uuid?, safeId: SafeId): Flow<Int>

    suspend fun countSafeItemByParentIdDeleted(parentId: Uuid?, safeId: SafeId): Int

    fun getPagerItemByParentIdDeleted(config: PagingConfig, parentId: Uuid?, order: ItemOrder, safeId: SafeId): Flow<PagingData<SafeItem>>

    suspend fun getHighestDeletedPosition(parentId: Uuid?, safeId: SafeId): Double?

    suspend fun removeItem(id: Uuid)

    suspend fun removeItems(ids: List<Uuid>)

    suspend fun findDeletedByIdWithDeletedDescendants(id: Uuid): List<SafeItem>

    suspend fun findByIdWithDeletedAncestors(id: Uuid): List<SafeItem>

    suspend fun restoreItemToParentWithDescendants(id: Uuid?, safeId: SafeId)

    suspend fun updateParentToNonDeletedAncestor(id: Uuid)

    suspend fun removeOldItems(threshold: Instant)

    fun getAllDeletedItemsCount(safeId: SafeId): Flow<Int>

    fun getPagerItemByParentIdDeletedWithIdentifier(
        config: PagingConfig,
        parentId: Uuid?,
        order: ItemOrder,
        safeId: SafeId,
    ): Flow<PagingData<SafeItemWithIdentifier>>
}

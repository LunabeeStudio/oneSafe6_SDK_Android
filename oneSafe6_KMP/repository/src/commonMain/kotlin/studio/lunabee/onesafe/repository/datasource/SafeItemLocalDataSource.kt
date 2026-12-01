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

package studio.lunabee.onesafe.repository.datasource

import androidx.paging.PagingConfig
import androidx.paging.PagingData
import kotlinx.coroutines.flow.Flow
import studio.lunabee.onesafe.domain.model.safe.SafeId
import studio.lunabee.onesafe.domain.model.safeitem.ItemNameWithIndex
import studio.lunabee.onesafe.domain.model.safeitem.ItemOrder
import studio.lunabee.onesafe.domain.model.safeitem.SafeItem
import studio.lunabee.onesafe.domain.model.safeitem.SafeItemField
import studio.lunabee.onesafe.domain.model.safeitem.SafeItemIdName
import studio.lunabee.onesafe.domain.model.safeitem.SafeItemKey
import studio.lunabee.onesafe.domain.model.safeitem.SafeItemWithIdentifier
import studio.lunabee.onesafe.domain.model.search.IndexWordEntry
import kotlin.time.Instant
import kotlin.uuid.Uuid

interface SafeItemLocalDataSource {
    suspend fun save(item: SafeItem, safeItemKey: SafeItemKey, fields: List<SafeItemField>?, indexWordEntries: List<IndexWordEntry>?)

    suspend fun save(
        items: List<SafeItem>,
        safeItemKeys: List<SafeItemKey>,
        fields: List<SafeItemField>?,
        indexWordEntries: List<IndexWordEntry>?,
    )

    suspend fun updateIcon(id: Uuid, iconId: Uuid?)

    suspend fun toggleFavorite(id: Uuid)

    suspend fun getSafeItem(id: Uuid): SafeItem

    fun getSafeItemListWithIdentifier(ids: Collection<Uuid>, order: ItemOrder): Flow<List<SafeItemWithIdentifier>>

    fun getSafeItemWithIdentifier(id: Uuid): Flow<SafeItemWithIdentifier?>

    suspend fun findByParentId(parentId: Uuid, order: ItemOrder, safeId: SafeId): List<SafeItem>

    suspend fun findByDeletedParentId(deletedParentId: Uuid?, order: ItemOrder, safeId: SafeId): List<SafeItem>

    suspend fun getSiblingOriginalChildren(parentId: Uuid, order: ItemOrder): List<SafeItem>

    suspend fun updateSiblingOriginalChildrenParentId(parentId: Uuid, newParentId: Uuid?)

    fun countSafeItemByParentIdFlow(parentId: Uuid?, safeId: SafeId): Flow<Int>

    suspend fun countSafeItemByParentId(parentId: Uuid?, safeId: SafeId): Int

    fun countSafeItemByParentIdDeletedFlow(parentId: Uuid?, safeId: SafeId): Flow<Int>

    suspend fun countSafeItemByParentIdDeleted(parentId: Uuid?, safeId: SafeId): Int

    fun getPagerItemByParentId(config: PagingConfig, parentId: Uuid?, order: ItemOrder, safeId: SafeId): Flow<PagingData<SafeItem>>

    fun getPagerItemByParentIdWithIdentifier(
        config: PagingConfig,
        parentId: Uuid?,
        order: ItemOrder,
        safeId: SafeId,
    ): Flow<PagingData<SafeItemWithIdentifier>>

    fun getPagerItemByParentIdDeleted(config: PagingConfig, parentId: Uuid?, order: ItemOrder, safeId: SafeId): Flow<PagingData<SafeItem>>

    fun getPagerItemByParentIdDeletedWithIdentifier(
        config: PagingConfig,
        deletedParentId: Uuid?,
        order: ItemOrder,
        safeId: SafeId,
    ): Flow<PagingData<SafeItemWithIdentifier>>

    fun getPagerItemFavorite(config: PagingConfig, order: ItemOrder, safeId: SafeId): Flow<PagingData<SafeItem>>

    fun getPagerItemFavoriteWithIdentifier(config: PagingConfig, order: ItemOrder, safeId: SafeId): Flow<PagingData<SafeItemWithIdentifier>>

    suspend fun getHighestPosition(parentId: Uuid?, safeId: SafeId): Double?

    suspend fun getHighestDeletedPosition(deletedParentId: Uuid?, safeId: SafeId): Double?

    suspend fun getNextSiblingPosition(id: Uuid): Double?

    fun getSafeItemFlow(id: Uuid): Flow<SafeItem?>

    suspend fun removeItem(id: Uuid)

    suspend fun removeItems(ids: List<Uuid>)

    suspend fun setDeletedAndRemoveFromFavorite(id: Uuid?, deletedAt: Instant, safeId: SafeId)

    suspend fun updateParentIds(oldParentId: Uuid, newParentId: Uuid?, newDeletedParentId: Uuid?)

    suspend fun updateSafeItem(safeItem: SafeItem, indexWordEntries: List<IndexWordEntry>?)

    fun findLastFavorite(limit: Int, order: ItemOrder, safeId: SafeId): Flow<List<SafeItem>>

    fun countAllFavoriteFlow(safeId: SafeId): Flow<Int>

    suspend fun countAllFavorite(safeId: SafeId): Int

    suspend fun findByIdWithChildren(id: Uuid): List<SafeItem>

    suspend fun findDeletedByIdWithDeletedDescendants(id: Uuid): List<SafeItem>

    suspend fun findByIdWithAncestors(id: Uuid): List<SafeItem>

    suspend fun findByIdWithDeletedAncestors(id: Uuid): List<SafeItem>

    suspend fun getSafeItemName(id: Uuid): ByteArray?

    suspend fun restoreItemToParentWithDescendants(id: Uuid?, safeId: SafeId)

    suspend fun updateParentToNonDeletedAncestor(id: Uuid)

    suspend fun removeOldItems(threshold: Instant)

    suspend fun getAllSafeItemIds(safeId: SafeId): List<Uuid>

    suspend fun getAllSafeItems(safeId: SafeId): List<SafeItem>

    fun getAllSafeItemsWithIdentifier(
        config: PagingConfig,
        idsToExclude: List<Uuid>,
        order: ItemOrder,
        safeId: SafeId,
    ): Flow<PagingData<SafeItemWithIdentifier>>

    fun getSafeItemsCountFlow(safeId: SafeId): Flow<Int>

    suspend fun getSafeItemsCount(safeId: SafeId): Int

    fun getSafeItemsWithIdentifierCount(safeId: SafeId): Flow<Int>

    suspend fun updateSafeItemParentId(itemId: Uuid, parentId: Uuid?)

    suspend fun updateConsultedAt(itemId: Uuid, consultedAt: Instant)

    fun getLastConsultedNotDeletedSafeItem(limit: Int, safeId: SafeId): Flow<List<SafeItem>>

    fun getAllDeletedItemsCount(safeId: SafeId): Flow<Int>

    suspend fun setAlphaIndices(indices: List<Pair<Uuid, Double>>)

    suspend fun getItemNameWithIndexAt(index: Int, safeId: SafeId): ItemNameWithIndex?

    suspend fun getAlphaIndexRange(safeId: SafeId): Pair<Double, Double>

    suspend fun getAllSafeItemIdName(safeId: SafeId): List<SafeItemIdName>
}

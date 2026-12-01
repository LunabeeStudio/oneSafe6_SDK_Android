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

package studio.lunabee.onesafe.storage.datasource

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import studio.lunabee.extension.mapValues
import studio.lunabee.importexport.datasource.ImportExportSafeItemLocalDataSource
import studio.lunabee.onesafe.di.Inject
import studio.lunabee.onesafe.domain.model.safe.SafeId
import studio.lunabee.onesafe.domain.model.safeitem.ItemNameWithIndex
import studio.lunabee.onesafe.domain.model.safeitem.ItemOrder
import studio.lunabee.onesafe.domain.model.safeitem.SafeItem
import studio.lunabee.onesafe.domain.model.safeitem.SafeItemField
import studio.lunabee.onesafe.domain.model.safeitem.SafeItemIdName
import studio.lunabee.onesafe.domain.model.safeitem.SafeItemKey
import studio.lunabee.onesafe.domain.model.safeitem.SafeItemWithIdentifier
import studio.lunabee.onesafe.domain.model.search.IndexWordEntry
import studio.lunabee.onesafe.error.OSStorageError
import studio.lunabee.onesafe.mapPagingValues
import studio.lunabee.onesafe.repository.datasource.SafeItemLocalDataSource
import studio.lunabee.onesafe.storage.MainDatabase
import studio.lunabee.onesafe.storage.dao.IndexWordEntryDao
import studio.lunabee.onesafe.storage.dao.SafeItemDao
import studio.lunabee.onesafe.storage.dao.SafeItemFieldDao
import studio.lunabee.onesafe.storage.dao.SafeItemKeyDao
import studio.lunabee.onesafe.storage.dao.SafeItemRawDao
import studio.lunabee.onesafe.storage.model.ItemIdWithAlphaIndex
import studio.lunabee.onesafe.storage.model.RoomIndexWordEntry
import studio.lunabee.onesafe.storage.model.RoomSafeItem
import studio.lunabee.onesafe.storage.model.RoomSafeItemField
import studio.lunabee.onesafe.storage.model.RoomSafeItemKey
import studio.lunabee.onesafe.storage.model.RoomUpdateSafeItem
import studio.lunabee.onesafe.storage.utils.TransactionProvider
import studio.lunabee.onesafe.storage.utils.runSQL
import kotlin.time.Instant
import kotlin.uuid.Uuid

class SafeItemLocalDataSourceImpl @Inject constructor(
    private val safeItemDao: SafeItemDao,
    private val safeItemRawDao: SafeItemRawDao,
    private val safeItemKeyDao: SafeItemKeyDao,
    private val safeItemFieldDao: SafeItemFieldDao,
    private val indexWordEntryDao: IndexWordEntryDao,
    private val transactionProvider: TransactionProvider<MainDatabase>,
) : SafeItemLocalDataSource, ImportExportSafeItemLocalDataSource {

    override suspend fun save(
        item: SafeItem,
        safeItemKey: SafeItemKey,
        fields: List<SafeItemField>?,
        indexWordEntries: List<IndexWordEntry>?,
    ) {
        runSQL {
            transactionProvider.runAsTransaction {
                safeItemDao.insert(RoomSafeItem.fromSafeItem(item))
                safeItemKeyDao.insert(RoomSafeItemKey.fromSafeItemKey(safeItemKey))
                fields?.let { safeItemFieldDao.insert(it.map(RoomSafeItemField::fromSafeItemField)) }
                indexWordEntries?.let { indexWordEntryDao.insert(it.map(RoomIndexWordEntry::fromIndexWordEntry)) }
            }
        }
    }

    override suspend fun save(
        items: List<SafeItem>,
        safeItemKeys: List<SafeItemKey>,
        fields: List<SafeItemField>?,
        indexWordEntries: List<IndexWordEntry>?,
    ) {
        runSQL {
            transactionProvider.runAsTransaction {
                safeItemDao.insert(items.map(RoomSafeItem::fromSafeItem))
                safeItemKeyDao.insert(safeItemKeys.map { RoomSafeItemKey.fromSafeItemKey(it) })
                fields?.let { safeItemFieldDao.insert(it.map(RoomSafeItemField::fromSafeItemField)) }
                indexWordEntries?.let { indexWordEntryDao.insert(it.map(RoomIndexWordEntry::fromIndexWordEntry)) }
            }
        }
    }

    override suspend fun save(
        items: List<SafeItem>,
        safeItemKeys: List<SafeItemKey>,
        fields: List<SafeItemField>?,
        indexWordEntries: List<IndexWordEntry>?,
        updateItemsAlphaIndices: Map<Uuid, Double>,
    ) {
        runSQL {
            transactionProvider.runAsTransaction {
                safeItemDao.updateAlphaIndices(
                    updateItemsAlphaIndices.map { (id, index) -> ItemIdWithAlphaIndex(id, index) },
                )
                safeItemDao.insert(items.map(RoomSafeItem::fromSafeItem))
                safeItemKeyDao.insert(safeItemKeys.map { RoomSafeItemKey.fromSafeItemKey(it) })
                fields?.let { safeItemFieldDao.insert(it.map(RoomSafeItemField::fromSafeItemField)) }
                indexWordEntries?.let { indexWordEntryDao.insert(it.map(RoomIndexWordEntry::fromIndexWordEntry)) }
            }
        }
    }

    override suspend fun updateIcon(id: Uuid, iconId: Uuid?) {
        safeItemDao.updateIcon(id, iconId)
    }

    override suspend fun toggleFavorite(id: Uuid) {
        safeItemDao.toggleFavorite(id)
    }

    override suspend fun getSafeItem(id: Uuid): SafeItem =
        (safeItemDao.findById(id) ?: throw OSStorageError(OSStorageError.Code.ITEM_NOT_FOUND)).toSafeItem()

    override fun getSafeItemListWithIdentifier(ids: Collection<Uuid>, order: ItemOrder): Flow<List<SafeItemWithIdentifier>> =
        safeItemRawDao.getSafeItemsWithIdentifierFlow(SafeItemRawDao.findByIdWithIdentifierQuery(ids, order))

    override fun getSafeItemWithIdentifier(id: Uuid): Flow<SafeItemWithIdentifier?> = safeItemRawDao
        .getSafeItemsWithIdentifierFlow(SafeItemRawDao.findByIdWithIdentifierQuery(listOf(id), ItemOrder.Position))
        .map { it.firstOrNull() }

    override suspend fun findByParentId(parentId: Uuid, order: ItemOrder, safeId: SafeId): List<SafeItem> =
        safeItemRawDao
            .getItems(SafeItemRawDao.findByParentIdQuery(parentId, order, safeId))
            .map(RoomSafeItem::toSafeItem)

    override suspend fun findByDeletedParentId(deletedParentId: Uuid?, order: ItemOrder, safeId: SafeId): List<SafeItem> =
        safeItemRawDao
            .getItems(SafeItemRawDao.findByDeletedParentIdQuery(deletedParentId, order, safeId))
            .map(RoomSafeItem::toSafeItem)

    override suspend fun getSiblingOriginalChildren(parentId: Uuid, order: ItemOrder): List<SafeItem> =
        safeItemRawDao
            .getItems(
                SafeItemRawDao.findDeletedByParentIdNotEqualDeletedParentIdQuery(parentId, order),
            ).map(RoomSafeItem::toSafeItem)

    override suspend fun updateSiblingOriginalChildrenParentId(parentId: Uuid, newParentId: Uuid?): Unit =
        safeItemDao.updateParentIdOfDeletedByParentIdNotEqualDeletedParentId(parentId, newParentId)

    override fun countSafeItemByParentIdFlow(parentId: Uuid?, safeId: SafeId): Flow<Int> = safeItemDao
        .countSafeItemByParentIdNotDeletedFlow(parentId, safeId)
        .distinctUntilChanged()

    override suspend fun countSafeItemByParentId(parentId: Uuid?, safeId: SafeId): Int = safeItemDao
        .countSafeItemByParentIdNotDeleted(
            parentId,
            safeId,
        )

    override fun countSafeItemByParentIdDeletedFlow(parentId: Uuid?, safeId: SafeId): Flow<Int> = safeItemDao
        .countSafeItemByParentIdDeletedFlow(parentId, safeId)
        .distinctUntilChanged()

    override suspend fun countSafeItemByParentIdDeleted(parentId: Uuid?, safeId: SafeId): Int = safeItemDao
        .countSafeItemByParentIdDeleted(
            parentId,
            safeId,
        )

    override fun getPagerItemByParentId(
        config: PagingConfig,
        parentId: Uuid?,
        order: ItemOrder,
        safeId: SafeId,
    ): Flow<PagingData<SafeItem>> = Pager(config = config) {
        safeItemRawDao.getPagedItems(SafeItemRawDao.findByParentIdQuery(parentId, order, safeId))
    }.flow.mapPagingValues(RoomSafeItem::toSafeItem)

    override fun getPagerItemByParentIdWithIdentifier(
        config: PagingConfig,
        parentId: Uuid?,
        order: ItemOrder,
        safeId: SafeId,
    ): Flow<PagingData<SafeItemWithIdentifier>> = Pager(config = config) {
        safeItemRawDao.getPagedSafeItemsWithIdentifier(
            SafeItemRawDao.findByParentIdWithIdentifierQuery(parentId, order, safeId),
        )
    }.flow

    override fun getPagerItemByParentIdDeleted(
        config: PagingConfig,
        parentId: Uuid?,
        order: ItemOrder,
        safeId: SafeId,
    ): Flow<PagingData<SafeItem>> = Pager(config = config) {
        safeItemRawDao.getPagedItems(SafeItemRawDao.findByDeletedParentIdQuery(parentId, order, safeId))
    }.flow.mapPagingValues(RoomSafeItem::toSafeItem)

    override fun getPagerItemByParentIdDeletedWithIdentifier(
        config: PagingConfig,
        deletedParentId: Uuid?,
        order: ItemOrder,
        safeId: SafeId,
    ): Flow<PagingData<SafeItemWithIdentifier>> = Pager(config = config) {
        safeItemRawDao.getPagedSafeItemsWithIdentifier(
            SafeItemRawDao.findByDeletedParentIdWithIdentifierQuery(deletedParentId, order, safeId),
        )
    }.flow

    override fun getPagerItemFavorite(config: PagingConfig, order: ItemOrder, safeId: SafeId): Flow<PagingData<SafeItem>> = Pager(
        config = config,
    ) {
        safeItemRawDao.getPagedItems(SafeItemRawDao.findFavoriteQuery(order, safeId))
    }.flow
        .mapPagingValues(RoomSafeItem::toSafeItem)

    override fun getPagerItemFavoriteWithIdentifier(
        config: PagingConfig,
        order: ItemOrder,
        safeId: SafeId,
    ): Flow<PagingData<SafeItemWithIdentifier>> = Pager(config = config) {
        safeItemRawDao.getPagedSafeItemsWithIdentifier(
            SafeItemRawDao.findFavoriteWithIdentifierQuery(order, safeId),
        )
    }.flow

    override fun findLastFavorite(limit: Int, order: ItemOrder, safeId: SafeId): Flow<List<SafeItem>> = safeItemRawDao
        .getItemsFlow(
            SafeItemRawDao.findLastFavoriteQuery(
                limit = limit,
                order = order,
                safeId = safeId,
            ),
        ).distinctUntilChanged()
        .mapValues(RoomSafeItem::toSafeItem)

    override fun countAllFavoriteFlow(safeId: SafeId): Flow<Int> = safeItemDao
        .countAllFavoriteFlow(safeId)
        .distinctUntilChanged()

    override suspend fun countAllFavorite(safeId: SafeId): Int = safeItemDao.countAllFavorite(safeId)

    override fun getSafeItemFlow(id: Uuid): Flow<SafeItem?> = safeItemDao
        .findByIdAsFlow(id)
        .map { it?.toSafeItem() }
        .distinctUntilChanged()

    override suspend fun removeItem(id: Uuid) {
        safeItemDao.removeById(id)
    }

    override suspend fun removeItems(ids: List<Uuid>) {
        safeItemDao.removeByIds(ids)
    }

    override suspend fun setDeletedAndRemoveFromFavorite(id: Uuid?, deletedAt: Instant, safeId: SafeId) {
        safeItemDao.setDeletedAndRemoveFromFavorite(id, deletedAt, safeId)
    }

    override suspend fun restoreItemToParentWithDescendants(id: Uuid?, safeId: SafeId) {
        safeItemDao.unsetDeletedAtAndDeletedParentIdForItemAndDescendants(id, safeId)
    }

    override suspend fun updateParentToNonDeletedAncestor(id: Uuid) {
        safeItemDao.updateParentIdToFirstNonDeletedAncestor(id)
    }

    override suspend fun updateParentIds(oldParentId: Uuid, newParentId: Uuid?, newDeletedParentId: Uuid?) {
        safeItemDao.updateParentIdAndDeletedParentId(oldParentId, newParentId, newDeletedParentId)
    }

    override suspend fun getHighestPosition(parentId: Uuid?, safeId: SafeId): Double? = safeItemDao
        .getHighestPosition(parentId, safeId)

    override suspend fun getHighestDeletedPosition(deletedParentId: Uuid?, safeId: SafeId): Double? = safeItemDao
        .getHighestDeletedPosition(
            deletedParentId,
            safeId,
        )

    override suspend fun getNextSiblingPosition(id: Uuid): Double? = safeItemDao.getNextSiblingPosition(id)

    override suspend fun updateSafeItem(safeItem: SafeItem, indexWordEntries: List<IndexWordEntry>?) {
        runSQL {
            transactionProvider.runAsTransaction {
                safeItemDao.update(RoomUpdateSafeItem.fromSafeItem(safeItem))
                indexWordEntries?.let { indexWordEntryDao.insert(it.map(RoomIndexWordEntry::fromIndexWordEntry)) }
            }
        }
    }

    override suspend fun findByIdWithChildren(id: Uuid): List<SafeItem> = safeItemDao
        .findByIdWithDescendants(
            id,
        ).map(RoomSafeItem::toSafeItem)

    override suspend fun findDeletedByIdWithDeletedDescendants(id: Uuid): List<SafeItem> = safeItemDao
        .findDeletedByIdWithDeletedDescendants(
            id,
        ).map(RoomSafeItem::toSafeItem)

    override suspend fun findByIdWithAncestors(id: Uuid): List<SafeItem> = safeItemDao
        .findByIdWithAncestors(
            id,
        ).map(RoomSafeItem::toSafeItem)

    override suspend fun findByIdWithDeletedAncestors(id: Uuid): List<SafeItem> = safeItemDao
        .findByIdWithDeletedAncestors(
            id,
        ).map(RoomSafeItem::toSafeItem)

    override suspend fun getSafeItemName(id: Uuid): ByteArray? = safeItemDao.getSafeItemName(id)

    override suspend fun removeOldItems(threshold: Instant): Unit = safeItemDao.removeOldItems(threshold)

    override suspend fun getAllSafeItems(safeId: SafeId): List<SafeItem> = safeItemDao.getAllSafeItems(safeId).map {
        it
            .toSafeItem()
    }

    override fun getAllSafeItemsWithIdentifier(
        config: PagingConfig,
        idsToExclude: List<Uuid>,
        order: ItemOrder,
        safeId: SafeId,
    ): Flow<PagingData<SafeItemWithIdentifier>> = Pager(config = config) {
        safeItemRawDao.getPagedSafeItemsWithIdentifier(
            SafeItemRawDao.getAllSafeItemsWithIdentifierQuery(idsToExclude, order, safeId),
        )
    }.flow

    override fun getSafeItemsCountFlow(safeId: SafeId): Flow<Int> = safeItemDao
        .getSafeItemsCountFlow(safeId)
        .distinctUntilChanged()

    override suspend fun getSafeItemsCount(safeId: SafeId): Int = safeItemDao.getSafeItemsCount(safeId)

    override fun getSafeItemsWithIdentifierCount(safeId: SafeId): Flow<Int> = safeItemDao
        .getSafeItemsWithIdentifierCount(safeId)
        .distinctUntilChanged()

    override suspend fun getAllSafeItemIds(safeId: SafeId): List<Uuid> = safeItemDao.getAllSafeItemIds(safeId)

    override suspend fun updateSafeItemParentId(itemId: Uuid, parentId: Uuid?) {
        safeItemDao.updateSafeItemParentId(itemId, parentId)
    }

    override suspend fun updateConsultedAt(itemId: Uuid, consultedAt: Instant) {
        safeItemDao.updateConsultedAt(itemId, consultedAt)
    }

    override fun getLastConsultedNotDeletedSafeItem(limit: Int, safeId: SafeId): Flow<List<SafeItem>> = safeItemDao
        .getSafeItemsOrderByConsultedAtNotDeleted(
            limit,
            safeId,
        ).map {
            it.map(RoomSafeItem::toSafeItem)
        }

    override fun getAllDeletedItemsCount(safeId: SafeId): Flow<Int> = safeItemDao.getAllDeletedItemsCount(safeId)

    override suspend fun setAlphaIndices(indices: List<Pair<Uuid, Double>>) {
        safeItemDao.updateAlphaIndices(indices.map { (id, index) -> ItemIdWithAlphaIndex(id, index) })
    }

    override suspend fun getItemNameWithIndexAt(index: Int, safeId: SafeId): ItemNameWithIndex? = safeItemDao
        .getItemNameWithIndexAt(
            index,
            safeId,
        )

    override suspend fun getAlphaIndexRange(safeId: SafeId): Pair<Double, Double> = safeItemDao
        .getAlphaIndexRange(safeId)
        .asPair()

    override suspend fun getAllSafeItemIdName(safeId: SafeId): List<SafeItemIdName> = safeItemDao
        .getAllSafeItemsIdName(safeId)
}

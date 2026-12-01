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
 */

package studio.lunabee.onesafe.storage.dao

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.RawQuery
import androidx.room.RoomRawQuery
import kotlinx.coroutines.flow.Flow
import studio.lunabee.onesafe.domain.model.safe.SafeId
import studio.lunabee.onesafe.domain.model.safeitem.ItemOrder
import studio.lunabee.onesafe.domain.model.safeitem.SafeItemWithIdentifier
import studio.lunabee.onesafe.storage.DaoUtils.IsDeleted
import studio.lunabee.onesafe.storage.DaoUtils.IsFavorite
import studio.lunabee.onesafe.storage.DaoUtils.IsNotDeleted
import studio.lunabee.onesafe.storage.DaoUtils.ItemOrderByConsultedAt
import studio.lunabee.onesafe.storage.DaoUtils.ItemOrderByCreatedAt
import studio.lunabee.onesafe.storage.DaoUtils.ItemOrderByDeletedAt
import studio.lunabee.onesafe.storage.DaoUtils.ItemOrderByIndexAlpha
import studio.lunabee.onesafe.storage.DaoUtils.ItemOrderByPosition
import studio.lunabee.onesafe.storage.DaoUtils.ItemOrderByUpdatedAt
import studio.lunabee.onesafe.storage.model.RoomSafeItem
import studio.lunabee.onesafe.storage.model.RoomSafeItemField
import kotlin.uuid.Uuid

/*
 * ⚠️ Every RawQuery must be tested because these are not validated at compile time.
 */
@Dao
interface SafeItemRawDao {

    companion object {
        internal fun findByParentIdQuery(parentId: Uuid?, order: ItemOrder, safeId: SafeId): RoomRawQuery =
            RoomRawQuery(
                sql = "SELECT * FROM SafeItem WHERE parent_id IS ? AND $IsNotDeleted AND safe_id IS ? ${order.orderBy}",
                onBindStatement = { stmt ->
                    parentId?.toByteArray()?.let { stmt.bindBlob(1, it) } ?: stmt.bindNull(1)
                    stmt.bindBlob(2, safeId.toByteArray())
                },
            )

        internal fun findDeletedByParentIdNotEqualDeletedParentIdQuery(parentId: Uuid, order: ItemOrder): RoomRawQuery =
            RoomRawQuery(
                sql = """
                            SELECT * FROM SafeItem
                            WHERE parent_id = ? AND deleted_parent_id IS NOT ? AND $IsDeleted
                            ${order.orderBy}
                        """,
                onBindStatement = { stmt ->
                    stmt.bindBlob(1, parentId.toByteArray())
                    stmt.bindBlob(2, parentId.toByteArray())
                },
            )

        internal fun getAllSafeItemsWithIdentifierQuery(idsToExclude: List<Uuid>, order: ItemOrder, safeId: SafeId): RoomRawQuery {
            val placeHolder = idsToExclude.joinToString(",") { "?" }
            return RoomRawQuery(
                sql = """
                            SELECT
                                SafeItem.id as id,
                                SafeItem.enc_name as encName,
                                SafeItem.icon_id as iconId,
                                SafeItem.enc_color as encColor,
                                SafeItem.deleted_at as deletedAt,
                                identifier.enc_value as encIdentifier,
                                identifier.enc_kind as encIdentifierKind,
                                identifier.enc_secure_display_mask as encSecuredDisplayMask,
                                SafeItem.position as position,
                                SafeItem.updated_at as updatedAt
                            FROM SafeItem
                            LEFT JOIN (
                                SELECT
                                    item_id,
                                    enc_value,
                                    enc_kind,
                                    enc_secure_display_mask
                                FROM SafeItemField
                                WHERE is_item_identifier = 1
                                GROUP BY item_id
                            ) identifier ON identifier.item_id = SafeItem.id
                            WHERE SafeItem.id NOT IN ($placeHolder) AND encIdentifier IS NOT NULL AND safe_id IS ?
                            ${order.orderBy}
                        """,
                onBindStatement = { stmt ->
                    idsToExclude.forEachIndexed { idx, id ->
                        stmt.bindBlob(idx + 1, id.toByteArray())
                    }
                    stmt.bindBlob(idsToExclude.size + 1, safeId.toByteArray())
                },
            )
        }

        internal fun findByParentIdWithIdentifierQuery(parentId: Uuid?, order: ItemOrder, safeId: SafeId): RoomRawQuery =
            internalWithIdentifierQuery(
                whereClause = "SafeItem.parent_id IS ? AND $IsNotDeleted AND safe_id IS ?",
                order = order,
                bind = { stmt ->
                    parentId?.toByteArray()?.let { stmt.bindBlob(1, it) } ?: stmt.bindNull(1)
                    stmt.bindBlob(2, safeId.toByteArray())
                },
            )

        internal fun findByDeletedParentIdWithIdentifierQuery(deletedParentId: Uuid?, order: ItemOrder, safeId: SafeId): RoomRawQuery =
            internalWithIdentifierQuery(
                whereClause = "SafeItem.deleted_parent_id IS ? AND $IsDeleted AND safe_id IS ?",
                order = order,
                bind = { stmt ->
                    deletedParentId?.toByteArray()?.let { stmt.bindBlob(1, it) } ?: stmt.bindNull(1)
                    stmt.bindBlob(2, safeId.toByteArray())
                },
            )

        fun findFavoriteWithIdentifierQuery(order: ItemOrder, safeId: SafeId): RoomRawQuery =
            internalWithIdentifierQuery(
                whereClause = "$IsFavorite AND safe_id IS ?",
                order = order,
                bind = { stmt -> stmt.bindBlob(1, safeId.toByteArray()) },
            )

        private fun internalWithIdentifierQuery(
            whereClause: String,
            order: ItemOrder,
            bind: (androidx.sqlite.SQLiteStatement) -> Unit,
        ): RoomRawQuery = RoomRawQuery(
            sql = """
                            SELECT
                                SafeItem.id as id,
                                SafeItem.enc_name as encName,
                                SafeItem.icon_id as iconId,
                                SafeItem.enc_color as encColor,
                                SafeItem.deleted_at as deletedAt,
                                identifier.enc_value as encIdentifier,
                                identifier.enc_kind as encIdentifierKind,
                                identifier.enc_secure_display_mask as encSecuredDisplayMask,
                                SafeItem.position as position,
                                SafeItem.updated_at as updatedAt
                            FROM SafeItem
                            LEFT JOIN (
                                SELECT
                                    item_id,
                                    enc_value,
                                    enc_kind,
                                    enc_secure_display_mask
                                FROM SafeItemField
                                WHERE is_item_identifier = 1
                                GROUP BY item_id
                            ) identifier ON identifier.item_id = SafeItem.id
                            WHERE $whereClause
                            ${order.orderBy}
                        """,
            onBindStatement = bind,
        )

        fun findByDeletedParentIdQuery(deletedParentId: Uuid?, order: ItemOrder, safeId: SafeId): RoomRawQuery = RoomRawQuery(
            sql = "SELECT * FROM SafeItem WHERE deleted_parent_id IS ? AND $IsDeleted AND safe_id IS ? ${order.orderBy}",
            onBindStatement = { stmt ->
                deletedParentId?.toByteArray()?.let { stmt.bindBlob(1, it) } ?: stmt.bindNull(1)
                stmt.bindBlob(2, safeId.toByteArray())
            },
        )

        fun findFavoriteQuery(order: ItemOrder, safeId: SafeId): RoomRawQuery = RoomRawQuery(
            sql = "SELECT * FROM SafeItem WHERE $IsFavorite AND safe_id IS ? ${order.orderBy}",
            onBindStatement = { stmt -> stmt.bindBlob(1, safeId.toByteArray()) },
        )

        fun findLastFavoriteQuery(limit: Int, order: ItemOrder, safeId: SafeId): RoomRawQuery = RoomRawQuery(
            sql = "SELECT * FROM SafeItem WHERE $IsFavorite AND safe_id IS ? ${order.orderBy} LIMIT ?",
            onBindStatement = { stmt ->
                stmt.bindBlob(1, safeId.toByteArray())
                stmt.bindLong(2, limit.toLong())
            },
        )

        fun findByIdWithIdentifierQuery(ids: Collection<Uuid>, order: ItemOrder): RoomRawQuery {
            val placeHolder = ids.joinToString(",") { "?" }
            return RoomRawQuery(
                sql = """
                    SELECT DISTINCT
                        SafeItem.id as id,
                        SafeItem.enc_name as encName,
                        SafeItem.icon_id as iconId,
                        SafeItem.enc_color as encColor,
                        SafeItem.deleted_at as deletedAt,
                        identifier.enc_value as encIdentifier,
                        identifier.enc_secure_display_mask as encSecuredDisplayMask,
                        identifier.enc_kind as encIdentifierKind,
                        SafeItem.position as position,
                        SafeItem.updated_at as updatedAt
                    FROM SafeItem
                    LEFT JOIN (
                        SELECT
                            item_id,
                            enc_value ,
                            enc_kind,
                            enc_secure_display_mask
                        FROM SafeItemField
                        WHERE is_item_identifier = 1 AND enc_value IS NOT NULL
                        GROUP BY item_id
                    ) identifier on identifier.item_id  = SafeItem.id
                    WHERE SafeItem.id IN ($placeHolder)
                    ${order.orderBy}
                """,
                onBindStatement = { stmt ->
                    ids.forEachIndexed { idx, id ->
                        stmt.bindBlob(idx + 1, id.toByteArray())
                    }
                },
            )
        }
    }

    @RawQuery
    suspend fun getItems(query: RoomRawQuery): List<RoomSafeItem>

    @RawQuery([RoomSafeItem::class, RoomSafeItemField::class])
    fun getSafeItemsWithIdentifierFlow(query: RoomRawQuery): Flow<List<SafeItemWithIdentifier>>

    @RawQuery([RoomSafeItem::class, RoomSafeItemField::class])
    fun getPagedSafeItemsWithIdentifier(query: RoomRawQuery): PagingSource<Int, SafeItemWithIdentifier>

    @RawQuery([RoomSafeItem::class])
    fun getPagedItems(query: RoomRawQuery): PagingSource<Int, RoomSafeItem>

    @RawQuery([RoomSafeItem::class])
    fun getItemsFlow(query: RoomRawQuery): Flow<List<RoomSafeItem>>
}

private val ItemOrder.orderBy: String
    get() = when (this) {
        ItemOrder.Position -> ItemOrderByPosition
        ItemOrder.Alphabetic -> ItemOrderByIndexAlpha
        ItemOrder.UpdatedAt -> ItemOrderByUpdatedAt
        ItemOrder.DeletedAt -> ItemOrderByDeletedAt
        ItemOrder.ConsultedAt -> ItemOrderByConsultedAt
        ItemOrder.CreatedAt -> ItemOrderByCreatedAt
    }

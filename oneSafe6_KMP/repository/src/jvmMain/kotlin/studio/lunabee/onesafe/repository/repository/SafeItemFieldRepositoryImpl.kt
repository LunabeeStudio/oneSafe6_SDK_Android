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

package studio.lunabee.onesafe.repository.repository

import kotlinx.coroutines.flow.Flow
import studio.lunabee.onesafe.domain.model.safe.SafeId
import studio.lunabee.onesafe.domain.model.safeitem.SafeItemField
import studio.lunabee.onesafe.domain.model.search.IndexWordEntry
import studio.lunabee.onesafe.domain.repository.SafeItemFieldRepository
import studio.lunabee.onesafe.repository.datasource.SafeItemFieldLocalDataSource
import kotlin.uuid.Uuid
import studio.lunabee.onesafe.di.Inject

class SafeItemFieldRepositoryImpl @Inject constructor(
    private val localDataSource: SafeItemFieldLocalDataSource,
) : SafeItemFieldRepository {
    override suspend fun getSafeItemField(fieldId: Uuid): SafeItemField = localDataSource.getSafeItemField(fieldId)

    override suspend fun getSafeItemFields(itemId: Uuid): List<SafeItemField> = localDataSource.getSafeItemFields(
        itemId,
    )

    override fun getSafeItemFieldsFlow(itemId: Uuid): Flow<List<SafeItemField>> = localDataSource.getSafeItemFieldsFlow(
        itemId,
    )

    override suspend fun save(safeItemField: SafeItemField, indexWordEntries: List<IndexWordEntry>) {
        localDataSource.save(safeItemField, indexWordEntries)
    }

    override suspend fun save(safeItemFields: List<SafeItemField>, indexWordEntries: List<IndexWordEntry>): Unit =
        localDataSource.save(safeItemFields, indexWordEntries)

    override suspend fun saveThumbnailFileName(fieldId: Uuid, encThumbnailFileName: ByteArray?) {
        localDataSource.saveThumbnailFileName(fieldId, encThumbnailFileName)
    }

    override suspend fun replaceByItemId(
        itemId: Uuid,
        safeItemFields: List<SafeItemField>,
        indexWordEntries: List<IndexWordEntry>,
    ): Unit = localDataSource.replaceByItemId(itemId, safeItemFields, indexWordEntries)

    override suspend fun getAllSafeItemFieldIds(safeId: SafeId): List<Uuid> = localDataSource
        .getAllSafeItemFieldIds(safeId)

    override suspend fun getAllSafeItemFields(safeId: SafeId): List<SafeItemField> = localDataSource
        .getAllSafeItemFields(safeId)

    override suspend fun getAllSafeItemFieldsOfItems(items: List<Uuid>): List<SafeItemField> = localDataSource
        .getAllSafeItemFieldsOfItems(
            items,
        )
}

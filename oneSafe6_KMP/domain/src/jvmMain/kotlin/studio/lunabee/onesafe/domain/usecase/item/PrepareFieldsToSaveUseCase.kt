/*
 * Copyright (c) 2026 Lunabee Studio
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

package studio.lunabee.onesafe.domain.usecase.item

import studio.lunabee.onesafe.domain.model.safeitem.ItemFieldData
import studio.lunabee.onesafe.domain.model.safeitem.SafeItemField
import studio.lunabee.onesafe.domain.model.search.IndexWordEntry
import studio.lunabee.onesafe.domain.model.search.ItemFieldDataToIndex
import studio.lunabee.onesafe.domain.usecase.EncryptFieldsUseCase
import studio.lunabee.onesafe.domain.usecase.search.CreateIndexWordEntriesFromItemFieldUseCase
import javax.inject.Inject
import kotlin.uuid.Uuid

/**
 * Encrypt [ItemFieldData] and build their search index entries, without persisting anything.
 */
class PrepareFieldsToSaveUseCase @Inject constructor(
    private val encryptFieldsUseCase: EncryptFieldsUseCase,
    private val createIndexWordEntriesFromItemFieldUseCase: CreateIndexWordEntriesFromItemFieldUseCase,
) {
    data class Result(
        val safeItemFields: List<SafeItemField>,
        val indexWordEntries: List<IndexWordEntry>,
    )

    suspend operator fun invoke(itemId: Uuid, itemFieldsData: List<ItemFieldData>): Result {
        val safeItemFields = encryptFieldsUseCase(itemId, itemFieldsData)
        val dataToIndex = itemFieldsData.zip(safeItemFields).mapNotNull { (data, safeField) ->
            data.value?.let {
                ItemFieldDataToIndex(
                    value = data.value,
                    isSecured = data.isSecured,
                    itemId = safeField.itemId,
                    fieldId = safeField.id,
                )
            }
        }
        return Result(safeItemFields, createIndexWordEntriesFromItemFieldUseCase(dataToIndex))
    }
}

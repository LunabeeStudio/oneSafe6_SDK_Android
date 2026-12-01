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
 * Created by Lunabee Studio / Date - 5/17/2023 - for the oneSafe6 SDK.
 * Last modified 5/17/23, 4:58 PM
 */

package studio.lunabee.onesafe.domain.usecase.item

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import studio.lunabee.core.model.LBResult
import studio.lunabee.onesafe.domain.model.safeitem.ItemFieldData
import studio.lunabee.onesafe.domain.model.safeitem.SafeItem
import studio.lunabee.onesafe.domain.qualifier.DefaultDispatcher
import studio.lunabee.onesafe.domain.repository.SafeItemFieldRepository
import studio.lunabee.onesafe.error.OSError
import javax.inject.Inject

/**
 * Replace all the fields of an item. Fields are encrypted and indexed first; the database replace is atomic, so on failure
 * the item keeps its previous fields.
 */
class UpdateFieldsUseCase @Inject constructor(
    private val safeItemFieldRepository: SafeItemFieldRepository,
    private val prepareFieldsToSaveUseCase: PrepareFieldsToSaveUseCase,
    @param:DefaultDispatcher private val dispatcher: CoroutineDispatcher,
) {
    suspend operator fun invoke(item: SafeItem, fields: List<ItemFieldData>): LBResult<Unit> = withContext(dispatcher) {
        OSError.runCatching {
            val (safeItemFields, indexWordEntries) = prepareFieldsToSaveUseCase(item.id, fields)
            safeItemFieldRepository.replaceByItemId(item.id, safeItemFields, indexWordEntries)
        }
    }
}

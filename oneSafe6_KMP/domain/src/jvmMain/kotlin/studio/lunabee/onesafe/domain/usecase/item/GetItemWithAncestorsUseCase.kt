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
 * Created by Lunabee Studio / Date - 5/17/2023 - for the oneSafe6 SDK.
 * Last modified 5/17/23, 4:23 PM
 */

package studio.lunabee.onesafe.domain.usecase.item

import studio.lunabee.core.model.LBResult
import studio.lunabee.onesafe.domain.model.safeitem.SafeItem
import studio.lunabee.onesafe.domain.repository.SafeItemDeletedRepository
import studio.lunabee.onesafe.domain.repository.SafeItemRepository
import studio.lunabee.onesafe.error.OSError
import kotlin.uuid.Uuid
import javax.inject.Inject

/**
 * Retrieve the safe item by its id alongside its ancestors with the same deleted state, ordered from ancestors to item
 */
class GetItemWithAncestorsUseCase @Inject constructor(
    private val safeItemRepository: SafeItemRepository,
    private val safeItemDeletedRepository: SafeItemDeletedRepository,
) {
    suspend operator fun invoke(itemId: Uuid): LBResult<List<SafeItem>> = OSError.runCatching {
        val isDeleted = safeItemRepository.getSafeItem(itemId).deletedAt != null
        if (isDeleted) {
            safeItemDeletedRepository.findByIdWithDeletedAncestors(itemId)
        } else {
            safeItemRepository.findByIdWithAncestors(itemId)
        }
    }
}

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

import kotlinx.io.files.Path
import studio.lunabee.onesafe.di.Inject
import studio.lunabee.onesafe.domain.model.safe.SafeId
import studio.lunabee.onesafe.domain.repository.IconRepository
import studio.lunabee.onesafe.domain.utils.CrossSafeData
import studio.lunabee.onesafe.repository.datasource.IconLocalDataSource
import kotlin.uuid.Uuid

class IconRepositoryImpl @Inject constructor(
    private val iconLocalDataSource: IconLocalDataSource,
) : IconRepository {
    override fun getIcon(iconId: String): Path = iconLocalDataSource.getIcon(iconId)

    override suspend fun addIcon(iconId: Uuid, icon: ByteArray, safeId: SafeId): Path = iconLocalDataSource.addIcon(
        iconId.toString(),
        icon,
        safeId,
    )

    override suspend fun deleteIcon(iconId: Uuid): Boolean = iconLocalDataSource.deleteIcon(iconId.toString())

    @CrossSafeData
    override fun getAllIcons(): List<Path> = iconLocalDataSource.getAllIcons()

    override suspend fun getIcons(safeId: SafeId): Set<Path> = iconLocalDataSource.getIcons(safeId)

    override suspend fun copyAndDeleteIconFile(iconFile: Path, iconId: Uuid, safeId: SafeId) {
        iconLocalDataSource.copyAndDeleteIconFile(newIconFile = iconFile, iconId = iconId, safeId = safeId)
    }

    override fun getIcons(iconsId: List<String>): Set<Path> = iconLocalDataSource.getIcons(iconsId)

    override suspend fun deleteAll(safeId: SafeId): Unit = iconLocalDataSource.deleteAll(safeId)

    override suspend fun saveIconRef(safeId: SafeId, iconId: Uuid) {
        iconLocalDataSource.saveIconRef(iconId.toString(), safeId)
    }
}

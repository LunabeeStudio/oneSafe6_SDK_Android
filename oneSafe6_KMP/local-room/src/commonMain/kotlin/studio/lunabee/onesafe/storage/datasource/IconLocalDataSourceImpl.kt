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

import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import studio.lunabee.onesafe.di.Inject
import studio.lunabee.onesafe.domain.model.safe.SafeId
import studio.lunabee.onesafe.domain.utils.CrossSafeData
import studio.lunabee.onesafe.repository.datasource.IconLocalDataSource
import studio.lunabee.onesafe.storage.IconDir
import studio.lunabee.onesafe.storage.MainDatabase
import studio.lunabee.onesafe.storage.dao.SafeFileDao
import studio.lunabee.onesafe.storage.model.RoomSafeFile
import studio.lunabee.onesafe.storage.utils.TransactionProvider
import kotlin.uuid.Uuid

class IconLocalDataSourceImpl @Inject constructor(
    iconDir: IconDir,
    private val dao: SafeFileDao,
    private val transactionProvider: TransactionProvider<MainDatabase>,
) : IconLocalDataSource {
    private val iconDir: Path = iconDir.value

    override fun getIcon(filename: String): Path = Path(iconDir, filename)

    override suspend fun addIcon(filename: String, icon: ByteArray, safeId: SafeId): Path {
        SystemFileSystem.createDirectories(iconDir)

        return transactionProvider.runAsTransaction {
            val path = saveIconRef(filename, safeId)
            SystemFileSystem.sink(path).buffered().use { it.write(icon) }
            path
        }
    }

    override suspend fun deleteIcon(filename: String): Boolean {
        val path = Path(iconDir, filename)
        return transactionProvider.runAsTransaction {
            dao.removeFile(path)
            val existed = SystemFileSystem.exists(path)
            SystemFileSystem.delete(path, mustExist = false)
            existed
        }
    }

    @CrossSafeData
    override fun getAllIcons(): List<Path> = if (SystemFileSystem.exists(iconDir)) {
        SystemFileSystem.list(iconDir).toList()
    } else {
        emptyList()
    }

    override suspend fun getIcons(safeId: SafeId): Set<Path> =
        dao.getAllFiles(safeId, iconDir).toSet()

    override suspend fun copyAndDeleteIconFile(newIconFile: Path, iconId: Uuid, safeId: SafeId) {
        SystemFileSystem.createDirectories(iconDir)
        val target = Path(iconDir, iconId.toString())
        transactionProvider.runAsTransaction {
            dao.upsertFile(RoomSafeFile(target, safeId))
            SystemFileSystem.source(newIconFile).buffered().use { source ->
                SystemFileSystem.sink(target).buffered().use { sink ->
                    sink.transferFrom(source)
                }
            }
            SystemFileSystem.delete(newIconFile, mustExist = false)
        }
    }

    override suspend fun deleteAll(safeId: SafeId) {
        transactionProvider.runAsTransaction {
            dao.getAllFiles(safeId, iconDir).forEach { SystemFileSystem.delete(it, mustExist = false) }
            dao.deleteAll(safeId, iconDir)
        }
    }

    override suspend fun saveIconRef(filename: String, safeId: SafeId): Path {
        val path = Path(iconDir, filename)
        dao.upsertFile(RoomSafeFile(path, safeId))
        return path
    }

    override fun getIcons(iconsId: List<String>): Set<Path> {
        if (!SystemFileSystem.exists(iconDir)) return emptySet()
        return SystemFileSystem.list(iconDir)
            .filter { iconsId.contains(it.name) }
            .toSet()
    }
}

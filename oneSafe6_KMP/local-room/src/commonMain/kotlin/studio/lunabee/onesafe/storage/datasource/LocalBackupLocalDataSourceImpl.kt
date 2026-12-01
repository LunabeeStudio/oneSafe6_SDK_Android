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

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import studio.lunabee.core.model.LBResult
import studio.lunabee.importexport.datasource.LocalBackupLocalDataSource
import studio.lunabee.onesafe.di.Inject
import studio.lunabee.onesafe.domain.model.safe.SafeId
import studio.lunabee.onesafe.error.OSImportExportError
import studio.lunabee.onesafe.error.OSStorageError
import studio.lunabee.onesafe.importexport.model.LocalBackup
import studio.lunabee.onesafe.storage.LocalBackupsDir
import studio.lunabee.onesafe.storage.MainDatabase
import studio.lunabee.onesafe.storage.dao.BackupDao
import studio.lunabee.onesafe.storage.model.RoomLocalBackup
import studio.lunabee.onesafe.storage.utils.TransactionProvider

class LocalBackupLocalDataSourceImpl @Inject constructor(
    backupsDir: LocalBackupsDir,
    private val backupDao: BackupDao,
    private val transactionProvider: TransactionProvider<MainDatabase>,
) : LocalBackupLocalDataSource {

    private val backupsDirValue: Path = backupsDir.value
    private val backupsDir: Path
        get() {
            if (!SystemFileSystem.exists(backupsDirValue)) SystemFileSystem.createDirectories(backupsDirValue)
            return backupsDirValue
        }

    override suspend fun addBackup(localBackup: LocalBackup): LocalBackup = try {
        val finalBackup = localBackup.copy(file = Path(backupsDir, localBackup.file.name))
        transactionProvider.runAsTransaction {
            SystemFileSystem.source(localBackup.file).buffered().use { source ->
                SystemFileSystem.sink(finalBackup.file).buffered().use { sink ->
                    sink.transferFrom(source)
                }
            }
            backupDao.insert(RoomLocalBackup.fromBackup(finalBackup))
        }
        finalBackup
    } catch (e: IOException) {
        throw OSStorageError.Code.UNKNOWN_FILE_ERROR.get(cause = e)
    }

    override suspend fun getBackups(safeId: SafeId): List<LBResult<LocalBackup>> =
        backupDao.getAllLocal(safeId).map(::transformBackup)

    override suspend fun getBackupsToUpload(safeId: SafeId): List<LBResult<LocalBackup>> =
        backupDao.getAllLocalWithoutRemote(safeId).map(::transformBackup)

    override fun getBackupsFlow(safeId: SafeId): Flow<List<LBResult<LocalBackup>>> =
        backupDao.getAllLocalAsFlow(safeId).map { list -> list.map(::transformBackup) }

    private fun transformBackup(roomBackup: RoomLocalBackup): LBResult<LocalBackup> {
        val backup = roomBackup.toBackup()
        return if (SystemFileSystem.exists(backup.file)) {
            LBResult.Success(backup)
        } else {
            LBResult.Failure(OSStorageError.Code.MISSING_BACKUP_FILE.get(), backup)
        }
    }

    override suspend fun delete(oldBackups: List<LocalBackup>) {
        transactionProvider.runAsTransaction {
            oldBackups.forEach { localBackup ->
                val existedBefore = SystemFileSystem.exists(localBackup.file)
                SystemFileSystem.delete(localBackup.file, mustExist = false)
                val stillExists = SystemFileSystem.exists(localBackup.file)
                if (!stillExists) {
                    backupDao.deleteLocalBackup(localBackup.id)
                } else if (existedBefore) {
                    throw OSImportExportError(OSImportExportError.Code.BACKUP_FILE_DELETE_FAILED)
                }
            }
        }
    }

    override suspend fun deleteAll(safeId: SafeId) {
        transactionProvider.runAsTransaction {
            val backups = backupDao.getAllLocal(safeId)
            backups.forEach { localBackup ->
                val localFile = localBackup.localFile
                val existedBefore = SystemFileSystem.exists(localFile)
                SystemFileSystem.delete(localFile, mustExist = false)
                val stillExists = SystemFileSystem.exists(localFile)
                if (!stillExists) {
                    backupDao.deleteLocalBackup(localBackup.id)
                } else if (existedBefore) {
                    throw OSImportExportError(OSImportExportError.Code.BACKUP_FILE_DELETE_FAILED)
                }
            }
        }
    }

    override suspend fun getFile(backupId: String): Path? =
        backupDao.getFile(backupId)?.let(::Path)?.takeIf { SystemFileSystem.exists(it) }

    override fun hasBackup(safeId: SafeId): Flow<Boolean> =
        backupDao.hasLocalBackup(safeId)
}

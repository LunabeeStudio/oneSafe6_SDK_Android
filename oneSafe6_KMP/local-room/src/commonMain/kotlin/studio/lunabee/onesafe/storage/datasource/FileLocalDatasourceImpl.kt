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
 * Created by Lunabee Studio / Date - 9/28/2023 - for the oneSafe6 SDK.
 * Last modified 28/09/2023 09:55
 */

package studio.lunabee.onesafe.storage.datasource

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.io.RawSource
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import studio.lunabee.onesafe.deleteRecursively
import studio.lunabee.onesafe.di.Inject
import studio.lunabee.onesafe.domain.model.safe.SafeId
import studio.lunabee.onesafe.domain.qualifier.FileDispatcher
import studio.lunabee.onesafe.domain.utils.CrossSafeData
import studio.lunabee.onesafe.repository.datasource.FileLocalDatasource
import studio.lunabee.onesafe.storage.EncFilesDir
import studio.lunabee.onesafe.storage.EncThumbnailsCacheDir
import studio.lunabee.onesafe.storage.MainDatabase
import studio.lunabee.onesafe.storage.PlainFilesCacheDir
import studio.lunabee.onesafe.storage.dao.SafeFileDao
import studio.lunabee.onesafe.storage.model.RoomSafeFile
import studio.lunabee.onesafe.storage.utils.TransactionProvider
import kotlin.uuid.Uuid

class FileLocalDatasourceImpl @Inject constructor(
    encFilesDir: EncFilesDir,
    encThumbnailsCacheDir: EncThumbnailsCacheDir,
    plainFilesCacheDir: PlainFilesCacheDir,
    @param:FileDispatcher private val fileDispatcher: CoroutineDispatcher,
    private val dao: SafeFileDao,
    private val transactionProvider: TransactionProvider<MainDatabase>,
) : FileLocalDatasource {
    private val encFilesDir: Path = encFilesDir.value
    private val encThumbnailsCacheDir: Path = encThumbnailsCacheDir.value

    // Android impl used deleteOnExit() to clear plain files on JVM shutdown; kotlinx.io has no KMP
    // equivalent. The plain-files cache is best-effort cleared by the DI module at app startup.
    private val plainFilesCacheDir: Path = plainFilesCacheDir.value

    override fun getPlainFile(itemId: Uuid, fieldId: Uuid, filename: String): Path =
        Path(plainFilesCacheDir, itemId.toString(), fieldId.toString(), filename)

    override fun getFile(filename: String): Path = Path(encFilesDir, filename)

    override suspend fun createFile(fileId: String, safeId: SafeId): Path {
        val path = Path(encFilesDir, fileId)
        transactionProvider.runAsTransaction {
            path.parent?.let { SystemFileSystem.createDirectories(it) }
            dao.upsertFile(RoomSafeFile(path, safeId))
        }
        return path
    }

    override fun createTempFile(fileId: String): Path {
        if (!SystemFileSystem.exists(plainFilesCacheDir)) {
            SystemFileSystem.createDirectories(plainFilesCacheDir)
        }
        val path = Path(plainFilesCacheDir, "$fileId-${randomSuffix()}")
        SystemFileSystem.sink(path).close()
        return path
    }

    override suspend fun deleteFile(filename: String): Boolean = withContext(fileDispatcher) {
        val path = Path(encFilesDir, filename)
        transactionProvider.runAsTransaction {
            dao.removeFile(path)
            val existed = SystemFileSystem.exists(path)
            SystemFileSystem.delete(path, mustExist = false)
            existed
        }
    }

    override suspend fun getAllFiles(safeId: SafeId): Set<Path> =
        dao.getAllFiles(safeId, encFilesDir).toSet()

    @CrossSafeData
    override suspend fun getAllFiles(): Set<Path> {
        if (!SystemFileSystem.exists(encFilesDir)) return emptySet()
        return SystemFileSystem.list(encFilesDir)
            .filter { SystemFileSystem.metadataOrNull(it)?.isDirectory != true }
            .toSet()
    }

    override suspend fun copyAndDeleteFile(newFile: Path, fileId: Uuid, safeId: SafeId) {
        val target = Path(encFilesDir, fileId.toString())
        withContext(fileDispatcher) {
            transactionProvider.runAsTransaction {
                dao.upsertFile(RoomSafeFile(target, safeId))
                target.parent?.let { SystemFileSystem.createDirectories(it) }
                SystemFileSystem.source(newFile).buffered().use { source ->
                    SystemFileSystem.sink(target).buffered().use { sink ->
                        sink.transferFrom(source)
                    }
                }
                SystemFileSystem.delete(newFile, mustExist = false)
            }
        }
    }

    override fun getFiles(filesId: List<String>): Set<Path> {
        if (!SystemFileSystem.exists(encFilesDir)) return emptySet()
        return SystemFileSystem.list(encFilesDir)
            .filter { filesId.contains(it.name) }
            .toSet()
    }

    /**
     * Save plain file in cacheDir/files/[itemId]/[fieldId]/[filename]
     */
    override suspend fun savePlainFile(
        inputStream: RawSource,
        filename: String,
        itemId: Uuid,
        fieldId: Uuid,
    ): Path = withContext(fileDispatcher) {
        val path = Path(plainFilesCacheDir, itemId.toString(), fieldId.toString(), filename)
        path.parent?.let { SystemFileSystem.createDirectories(it) }
        inputStream.buffered().use { source ->
            SystemFileSystem.sink(path).buffered().use { sink ->
                sink.transferFrom(source)
            }
        }
        path
    }

    override suspend fun deleteAll(safeId: SafeId) {
        transactionProvider.runAsTransaction {
            dao.getAllFiles(safeId, encFilesDir).forEach { SystemFileSystem.delete(it, mustExist = false) }
            dao.deleteAll(safeId, encFilesDir)
        }
    }

    override suspend fun deleteItemDir(itemId: Uuid) {
        withContext(fileDispatcher) {
            Path(plainFilesCacheDir, itemId.toString()).deleteRecursively()
        }
    }

    override suspend fun deletePlainFilesCacheDir() {
        withContext(fileDispatcher) {
            plainFilesCacheDir.deleteRecursively()
        }
    }

    override fun getThumbnailFile(thumbnailFileName: String, isFullWidth: Boolean): Path {
        val size = if (isFullWidth) LargeSizeDir else SmallSizeDir
        val path = Path(encThumbnailsCacheDir, size, thumbnailFileName)
        path.parent?.let { SystemFileSystem.createDirectories(it) }
        return path
    }

    override suspend fun saveFilesRef(
        safeId: SafeId,
        relinkFiles: List<String>,
    ): List<Path> {
        val roomSafeFiles = relinkFiles.map { RoomSafeFile(Path(encFilesDir, it), safeId) }
        dao.upsertFiles(roomSafeFiles)
        return roomSafeFiles.map { it.file }
    }

    companion object {
        private const val LargeSizeDir = "large"
        private const val SmallSizeDir = "small"

        private fun randomSuffix(): String = buildString {
            val bytes = ByteArray(8)
            studio.lunabee.onesafe.SecureRandom().nextBytes(bytes)
            bytes.forEach { append(((it.toInt() and 0xFF)).toString(16).padStart(2, '0')) }
        }
    }
}

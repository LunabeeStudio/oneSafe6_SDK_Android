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
 * Last modified 28/09/2023 10:06
 */

package studio.lunabee.onesafe.repository.repository

import kotlinx.io.RawSource
import kotlinx.io.files.Path
import studio.lunabee.onesafe.di.Inject
import studio.lunabee.onesafe.domain.model.safe.SafeId
import studio.lunabee.onesafe.domain.repository.FileRepository
import studio.lunabee.onesafe.domain.utils.CrossSafeData
import studio.lunabee.onesafe.repository.datasource.FileLocalDatasource
import kotlin.uuid.Uuid

class FileRepositoryImpl @Inject constructor(
    private val fileLocalDatasource: FileLocalDatasource,
) : FileRepository {
    override fun getFile(fileId: String): Path = fileLocalDatasource.getFile(fileId)

    override suspend fun createFile(fileId: String, safeId: SafeId): Path = fileLocalDatasource
        .createFile(fileId, safeId)

    override fun createTempFile(fileId: String): Path = fileLocalDatasource.createTempFile(fileId)

    override fun getPlainFile(itemId: Uuid, fieldId: Uuid, filename: String): Path = fileLocalDatasource.getPlainFile(
        itemId = itemId,
        fieldId = fieldId,
        filename = filename,
    )

    override fun getFiles(filesId: List<String>): Set<Path> = fileLocalDatasource.getFiles(filesId)

    override suspend fun getFiles(safeId: SafeId): Set<Path> = fileLocalDatasource.getAllFiles(safeId)

    override suspend fun deleteFile(fileId: Uuid): Boolean = fileLocalDatasource.deleteFile(fileId.toString())

    override suspend fun copyAndDeleteFile(file: Path, fileId: Uuid, safeId: SafeId) {
        fileLocalDatasource.copyAndDeleteFile(newFile = file, fileId = fileId, safeId = safeId)
    }

    override suspend fun deleteItemDir(itemId: Uuid) {
        fileLocalDatasource.deleteItemDir(itemId)
    }

    override suspend fun savePlainFile(inputStream: RawSource, filename: String, itemId: Uuid, fieldId: Uuid): Path = fileLocalDatasource
        .savePlainFile(
            inputStream,
            filename,
            itemId,
            fieldId,
        )

    override fun getThumbnailFile(thumbnailFileName: String, isFullWidth: Boolean): Path = fileLocalDatasource
        .getThumbnailFile(
            thumbnailFileName,
            isFullWidth,
        )

    override suspend fun deleteAll(safeId: SafeId): Unit = fileLocalDatasource.deleteAll(safeId)

    override suspend fun deletePlainFilesCacheDir() {
        fileLocalDatasource.deletePlainFilesCacheDir()
    }

    override suspend fun saveFilesRef(
        safeId: SafeId,
        relinkFiles: List<String>,
    ): List<Path> {
        return fileLocalDatasource.saveFilesRef(safeId, relinkFiles)
    }

    @CrossSafeData
    override suspend fun getAllFiles(): Set<Path> = fileLocalDatasource.getAllFiles()
}

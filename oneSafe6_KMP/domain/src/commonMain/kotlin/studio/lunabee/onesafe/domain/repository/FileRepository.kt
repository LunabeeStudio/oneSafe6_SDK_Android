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
 * Last modified 28/09/2023 09:51
 */

package studio.lunabee.onesafe.domain.repository

import kotlinx.io.RawSource
import kotlinx.io.files.Path
import studio.lunabee.onesafe.domain.model.safe.SafeId
import studio.lunabee.onesafe.domain.utils.CrossSafeData
import kotlin.uuid.Uuid

interface FileRepository {
    fun getPlainFile(itemId: Uuid, fieldId: Uuid, filename: String): Path

    fun getFile(fileId: String): Path

    suspend fun createFile(fileId: String, safeId: SafeId): Path

    fun createTempFile(fileId: String = Uuid.random().toString()): Path

    fun getFiles(filesId: List<String>): Set<Path>

    suspend fun deleteFile(fileId: Uuid): Boolean

    suspend fun getFiles(safeId: SafeId): Set<Path>

    suspend fun copyAndDeleteFile(file: Path, fileId: Uuid, safeId: SafeId)

    suspend fun deleteItemDir(itemId: Uuid)

    suspend fun deletePlainFilesCacheDir()

    suspend fun savePlainFile(inputStream: RawSource, filename: String, itemId: Uuid, fieldId: Uuid): Path

    fun getThumbnailFile(thumbnailFileName: String, isFullWidth: Boolean): Path

    suspend fun deleteAll(safeId: SafeId)

    suspend fun saveFilesRef(safeId: SafeId, relinkFiles: List<String>): List<Path>

    @CrossSafeData
    suspend fun getAllFiles(): Set<Path>
}

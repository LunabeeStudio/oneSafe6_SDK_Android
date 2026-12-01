/*
 * Copyright (c) 2024 Lunabee Studio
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
 * Created by Lunabee Studio / Date - 4/12/2024 - for the oneSafe6 SDK.
 * Last modified 4/12/24, 10:19 AM
 */

package studio.lunabee.onesafe.storage.datasource

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.io.RawSource
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import studio.lunabee.importexport.datasource.LocalBackupCacheDataSource
import studio.lunabee.onesafe.SecureRandom
import studio.lunabee.onesafe.di.Inject
import studio.lunabee.onesafe.domain.qualifier.FileDispatcher
import studio.lunabee.onesafe.importexport.model.ImportExportConstant
import studio.lunabee.onesafe.importexport.model.LocalBackup
import studio.lunabee.onesafe.storage.LocalBackupCacheDir
import kotlin.time.Instant

class LocalBackupFileCacheDataSource @Inject constructor(
    cacheDir: LocalBackupCacheDir,
    @param:FileDispatcher private val dispatcher: CoroutineDispatcher,
) : LocalBackupCacheDataSource {
    private val cacheDir: Path = cacheDir.value

    override suspend fun addBackup(inputStream: RawSource, date: Instant): Path = withContext(dispatcher) {
        if (!SystemFileSystem.exists(cacheDir)) {
            SystemFileSystem.createDirectories(cacheDir)
        }
        val filename = "$Prefix${date.toEpochMilliseconds()}-${randomSuffix()}.${ImportExportConstant.ExtensionOs6Backup}"
        val path = Path(cacheDir, filename)
        inputStream.buffered().use { source ->
            SystemFileSystem.sink(path).buffered().use { sink ->
                sink.transferFrom(source)
            }
        }
        path
    }

    override suspend fun removeBackup(localBackup: LocalBackup): Boolean = withContext(dispatcher) {
        val existed = SystemFileSystem.exists(localBackup.file)
        SystemFileSystem.delete(localBackup.file, mustExist = false)
        existed
    }

    companion object {
        private const val Prefix = "backup-"

        private fun randomSuffix(): String = buildString {
            val bytes = ByteArray(8)
            SecureRandom().nextBytes(bytes)
            bytes.forEach { append(((it.toInt() and 0xFF)).toString(16).padStart(2, '0')) }
        }
    }
}

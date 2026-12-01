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

package studio.lunabee.onesafe.importexport.engine

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.io.RawSource
import kotlinx.io.asInputStream
import kotlinx.io.buffered
import kotlinx.io.files.Path
import studio.lunabee.core.model.LBFlowResult
import studio.lunabee.onesafe.domain.utils.mkdirs
import studio.lunabee.onesafe.error.OSDomainError
import studio.lunabee.onesafe.files.asFile
import studio.lunabee.onesafe.importexport.model.ImportExportConstant
import java.io.File
import java.util.zip.ZipFile

actual class ZipEngine actual constructor(
    private val fileDispatcher: CoroutineDispatcher,
) {
    actual fun unzip(input: RawSource, destination: Path): Flow<LBFlowResult<Unit>> =
        flow {
            val unzipFolderDestination: File = destination.asFile()
            val sourceFile = File(unzipFolderDestination, ImportExportConstant.ArchiveToImportCopyFileName)
            try {
                unzipFolderDestination.mkdirs(override = true)
                input.buffered().asInputStream().use { stream ->
                    sourceFile.outputStream().use { stream.copyTo(it) }
                }
                @Suppress("BlockingMethodInNonBlockingContext")
                val zipFile = ZipFile(sourceFile.path)
                val numberOfEntriesInZip = zipFile.size() // number of entries in the zip file.
                var currentUnzippedEntries = 0
                zipFile.use {
                    zipFile.entries().asSequence().forEach { entry ->
                        if (entry.name == ImportExportConstant.ArchiveToImportCopyFileName) return@forEach
                        zipFile.getInputStream(entry).use { entryStream ->
                            val file = File(unzipFolderDestination, entry.name)
                            when {
                                !file.canonicalPath.startsWith(unzipFolderDestination.canonicalPath) -> {
                                    throw OSDomainError(OSDomainError.Code.UNZIP_SECURITY_TRAVERSAL_VULNERABILITY)
                                }

                                entry.isDirectory -> file.mkdirs()

                                else -> file.outputStream().use { outputStream ->
                                    entryStream.copyTo(outputStream) // TODO copy "copyTo" method to emit a much better progress.
                                }
                            }
                        }
                        emit(
                            LBFlowResult
                                .Loading(progress = ((++currentUnzippedEntries).toFloat() / numberOfEntriesInZip.toFloat())),
                        )
                    }
                }
                emit(LBFlowResult.Success(Unit))
            } finally {
                sourceFile.delete()
            }
        }.catch { error ->
            if (error is OSDomainError) {
                emit(LBFlowResult.Failure(error))
            } else {
                emit(LBFlowResult.Failure(OSDomainError(code = OSDomainError.Code.UNZIP_FAILURE, cause = error)))
            }
        }.onStart { emit(LBFlowResult.Loading()) }.flowOn(fileDispatcher)
}

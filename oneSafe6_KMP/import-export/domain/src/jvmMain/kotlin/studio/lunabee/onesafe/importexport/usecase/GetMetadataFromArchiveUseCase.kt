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
 * Created by Lunabee Studio / Date - 9/29/2023 - for the oneSafe6 SDK.
 * Last modified 9/29/23, 6:05 PM
 */

package studio.lunabee.onesafe.importexport.usecase

import studio.lunabee.core.model.LBFlowResult
import studio.lunabee.logger.LBLogger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import studio.lunabee.onesafe.domain.model.importexport.ImportMetadata
import studio.lunabee.onesafe.error.OSError
import kotlinx.io.RawSource
import kotlinx.io.files.Path
import studio.lunabee.onesafe.di.Inject
import studio.lunabee.onesafe.deleteRecursively
import studio.lunabee.onesafe.importexport.engine.ImportEngine

private val log = LBLogger.get<GetMetadataFromArchiveUseCase>()

class GetMetadataFromArchiveUseCase @Inject constructor(
    private val importEngine: ImportEngine,
    private val archiveUnzipUseCase: ArchiveUnzipUseCase,
) {
    /**
     * Extract archive content from [inputStream] in [archiveExtractedDirectory] and read metadata file.
     * Return an [LBFlowResult] with [ImportMetadata] in case of success.
     */
    operator fun invoke(
        inputStream: RawSource,
        archiveExtractedDirectory: Path,
    ): Flow<LBFlowResult<ImportMetadata>> = archiveUnzipUseCase(
        inputStream,
        archiveExtractedDirectory,
    ).map { unzipResult ->
        when (unzipResult) {
            is LBFlowResult.Failure -> {
                archiveExtractedDirectory.deleteRecursively()
                LBFlowResult.Failure(throwable = unzipResult.throwable)
            }

            is LBFlowResult.Loading -> LBFlowResult.Loading(progress = unzipResult.progress)

            is LBFlowResult.Success -> {
                OSError
                    .runCatching(logger = log) {
                        importEngine.getMetadata(archiveExtractedDirectory)
                    }.asFlowResult()
            }
        }
    }
}

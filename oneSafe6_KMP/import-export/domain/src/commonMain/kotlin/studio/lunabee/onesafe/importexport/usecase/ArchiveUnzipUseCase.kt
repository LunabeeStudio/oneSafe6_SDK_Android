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

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.io.RawSource
import kotlinx.io.files.Path
import studio.lunabee.core.model.LBFlowResult
import studio.lunabee.onesafe.di.Inject
import studio.lunabee.onesafe.domain.qualifier.FileDispatcher
import studio.lunabee.onesafe.importexport.engine.ZipEngine

class ArchiveUnzipUseCase @Inject constructor(
    @FileDispatcher fileDispatcher: CoroutineDispatcher,
) {
    private val zipEngine = ZipEngine(fileDispatcher)

    /**
     * Unzip a file to a specific directory.
     *
     * @param inputStream stream from selected file
     * @param unzipFolderDestination target destination to unzip [inputStream]. Will be cleaned and created before starting unzip process.
     *
     * @return a flow emitting unzip progress.
     */
    operator fun invoke(inputStream: RawSource, unzipFolderDestination: Path): Flow<LBFlowResult<Unit>> =
        zipEngine.unzip(inputStream, unzipFolderDestination)
}

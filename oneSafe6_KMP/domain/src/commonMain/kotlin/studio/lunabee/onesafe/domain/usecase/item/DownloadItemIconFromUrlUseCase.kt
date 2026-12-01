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

package studio.lunabee.onesafe.domain.usecase.item

import studio.lunabee.core.model.LBFlowResult
import studio.lunabee.core.model.LBFlowResult.Companion.transformResult
import kotlinx.coroutines.flow.Flow
import kotlinx.io.files.Path
import studio.lunabee.onesafe.di.Inject
import studio.lunabee.onesafe.domain.model.common.UrlMetadata
import studio.lunabee.onesafe.domain.repository.UrlMetadataRepository
import studio.lunabee.onesafe.domain.usecase.GetUrlMetadataUseCase

/**
 * Download the image from the provided url to the provided file. Fallback to [GetUrlMetadataUseCase] flow in case of failure.
 */
class DownloadItemIconFromUrlUseCase @Inject constructor(
    private val urlMetadataRepository: UrlMetadataRepository,
    private val getUrlMetadataUseCase: GetUrlMetadataUseCase,
) {
    operator fun invoke(url: String, iconFile: Path): Flow<LBFlowResult<UrlMetadata>> = urlMetadataRepository
        .downloadImage(
            url,
            iconFile,
        ).transformResult(
            transform = {
                val urlMetadata = UrlMetadata(url = url, iconFile = it.successData, title = null, force = true)
                emit(LBFlowResult.Success(urlMetadata))
            },
            transformError = {
                val metadataResult = getUrlMetadataUseCase(
                    url = url,
                    iconFile = iconFile,
                    force = true,
                    requestedData = GetUrlMetadataUseCase.RequestedData.Image,
                )
                emit(metadataResult.asFlowResult())
            },
        )
}

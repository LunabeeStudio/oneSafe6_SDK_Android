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

package studio.lunabee.onesafe.repository.repository

import studio.lunabee.core.model.LBFlowResult
import studio.lunabee.core.model.LBResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.last
import kotlinx.io.files.Path
import studio.lunabee.onesafe.domain.repository.UrlMetadataRepository
import studio.lunabee.onesafe.repository.datasource.UrlMetadataRemoteDataSource
import studio.lunabee.onesafe.di.Inject

class UrlMetadataRepositoryImpl @Inject constructor(
    private val remoteDataSource: UrlMetadataRemoteDataSource,
) : UrlMetadataRepository {
    override suspend fun getHtmlPageCode(url: String): String = remoteDataSource.getPageHtmlCode(url = url)

    override suspend fun downloadFavIcon(baseUrl: String, targetFile: Path): LBResult<Path> = remoteDataSource
        .downloadFavIcon(
            baseUrl = baseUrl,
            targetFile = targetFile,
        ).last()
        .asResult()

    override fun downloadImage(url: String, targetFile: Path): Flow<LBFlowResult<Path>> =
        remoteDataSource.downloadImage(url, targetFile)
}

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

package studio.lunabee.onesafe.domain.repository

import studio.lunabee.core.model.LBFlowResult
import studio.lunabee.core.model.LBResult
import kotlinx.coroutines.flow.Flow
import kotlinx.io.files.Path

interface UrlMetadataRepository {
    suspend fun getHtmlPageCode(url: String): String

    suspend fun downloadFavIcon(baseUrl: String, targetFile: Path): LBResult<Path>

    fun downloadImage(url: String, targetFile: Path): Flow<LBFlowResult<Path>>
}

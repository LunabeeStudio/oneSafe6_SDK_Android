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
import kotlinx.io.RawSource
import kotlinx.io.files.Path
import studio.lunabee.core.model.LBFlowResult

/**
 * Platform-agnostic unzip engine. Reads an archive from [RawSource], extracts entries into
 * [destination], and emits progress on [fileDispatcher].
 *
 * Implementations are responsible for safety checks (zip slip / traversal vulnerabilities)
 * and cleaning up the destination.
 */
internal expect class ZipEngine(fileDispatcher: CoroutineDispatcher) {
    fun unzip(input: RawSource, destination: Path): Flow<LBFlowResult<Unit>>
}

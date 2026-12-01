/*
 * Copyright (c) 2023-2023 Lunabee Studio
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
 * Last modified 9/29/23, 2:46 PM
 */

package studio.lunabee.onesafe.importexport.usecase

import studio.lunabee.core.model.LBFlowResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import studio.lunabee.onesafe.domain.model.safe.SafeId
import studio.lunabee.onesafe.domain.qualifier.ArchiveCacheDir
import studio.lunabee.onesafe.domain.qualifier.BackupType
import studio.lunabee.onesafe.error.OSError
import studio.lunabee.onesafe.files.delete
import studio.lunabee.onesafe.importexport.engine.BackupExportEngine
import kotlinx.io.files.Path
import studio.lunabee.onesafe.di.Inject
import studio.lunabee.onesafe.importexport.repository.LocalBackupRepository

/**
 * Creates a backup and moves it to the auto backups internal storage
 */
class LocalAutoBackupUseCase @Inject constructor(
    private val exportBackupUseCase: ExportBackupUseCase,
    private val backupRepository: LocalBackupRepository,
    @param:BackupType(BackupType.Type.Auto) private val exportEngine: BackupExportEngine,
    @param:ArchiveCacheDir(type = ArchiveCacheDir.Type.AutoBackup) private val archiveDir: Path,
) {
    operator fun invoke(safeId: SafeId): Flow<LBFlowResult<Unit>> = exportBackupUseCase(
        exportEngine = exportEngine,
        archiveExtractedDirectory = archiveDir,
        safeId = safeId,
    ).map { result ->
        when (result) {
            is LBFlowResult.Failure -> LBFlowResult.Failure(throwable = result.throwable)

            is LBFlowResult.Loading -> LBFlowResult.Loading(progress = result.progress)

            is LBFlowResult.Success -> {
                val localBackup = result.successData.localBackup
                val moveResult = OSError
                    .runCatching {
                        backupRepository.addBackup(localBackup)
                    }.asFlowResult()
                localBackup.file.delete()
                moveResult
            }
        }
    }
}

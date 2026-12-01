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

package studio.lunabee.onesafe.migration

import studio.lunabee.core.model.LBResult
import studio.lunabee.logger.LBLogger
import studio.lunabee.migration.LBMigrationRunner
import studio.lunabee.migration.LBMigrationVersionStore
import studio.lunabee.migration.LBMissingMigrationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import studio.lunabee.onesafe.domain.qualifier.CryptoDispatcher
import studio.lunabee.onesafe.domain.repository.MainCryptoRepository
import studio.lunabee.onesafe.domain.repository.SafeRepository
import studio.lunabee.onesafe.domain.usecase.authentication.LoadSafeUseCase
import studio.lunabee.onesafe.domain.usecase.authentication.LoginUseCase
import studio.lunabee.onesafe.domain.usecase.item.RelinkFilesUseCase
import studio.lunabee.onesafe.domain.usecase.settings.SetSecuritySettingUseCase
import studio.lunabee.onesafe.error.OSError
import studio.lunabee.onesafe.error.OSMigrationError
import studio.lunabee.onesafe.migration.migration.MigrationFromV0ToV1
import studio.lunabee.onesafe.migration.migration.MigrationFromV10ToV11
import studio.lunabee.onesafe.migration.migration.MigrationFromV11ToV12
import studio.lunabee.onesafe.migration.migration.MigrationFromV12ToV13
import studio.lunabee.onesafe.migration.migration.MigrationFromV13ToV14
import studio.lunabee.onesafe.migration.migration.MigrationFromV14ToV15
import studio.lunabee.onesafe.migration.migration.MigrationFromV15ToV16
import studio.lunabee.onesafe.migration.migration.MigrationFromV16ToV17
import studio.lunabee.onesafe.migration.migration.MigrationFromV1ToV2
import studio.lunabee.onesafe.migration.migration.MigrationFromV2ToV3
import studio.lunabee.onesafe.migration.migration.MigrationFromV3ToV4
import studio.lunabee.onesafe.migration.migration.MigrationFromV4ToV5
import studio.lunabee.onesafe.migration.migration.MigrationFromV5ToV6
import studio.lunabee.onesafe.migration.migration.MigrationFromV6ToV7
import studio.lunabee.onesafe.migration.migration.MigrationFromV7ToV8
import studio.lunabee.onesafe.migration.migration.MigrationFromV8ToV9
import studio.lunabee.onesafe.migration.migration.MigrationFromV9ToV10
import studio.lunabee.onesafe.migration.utils.MigrationGetSafeCryptoUseCase
import studio.lunabee.onesafe.use
import javax.crypto.Cipher
import javax.inject.Inject

private val logger = LBLogger.get<LoginAndMigrateUseCase>()

/**
 * Handle migrations required at sign in, and then do the sign in
 */
class LoginAndMigrateUseCase @Inject constructor(
    private val migrationFromV0ToV1: MigrationFromV0ToV1,
    private val migrationFromV1ToV2: MigrationFromV1ToV2,
    private val migrationFromV2ToV3: MigrationFromV2ToV3,
    private val migrationFromV3ToV4: MigrationFromV3ToV4,
    private val migrationFromV4ToV5: MigrationFromV4ToV5,
    private val migrationFromV5ToV6: MigrationFromV5ToV6,
    private val migrationFromV6ToV7: MigrationFromV6ToV7,
    private val migrationFromV7ToV8: MigrationFromV7ToV8,
    private val migrationFromV8ToV9: MigrationFromV8ToV9,
    private val migrationFromV9ToV10: MigrationFromV9ToV10,
    private val migrationFromV10ToV11: MigrationFromV10ToV11,
    private val migrationFromV11ToV12: MigrationFromV11ToV12,
    private val migrationFromV12ToV13: MigrationFromV12ToV13,
    private val migrationFromV13ToV14: MigrationFromV13ToV14,
    private val migrationFromV14ToV15: MigrationFromV14ToV15,
    private val migrationFromV15ToV16: MigrationFromV15ToV16,
    private val migrationFromV16ToV17: MigrationFromV16ToV17,
    private val mainCryptoRepository: MainCryptoRepository,
    @CryptoDispatcher private val dispatcher: CoroutineDispatcher,
    private val safeRepository: SafeRepository,
    private val migrationGetSafeCryptoUseCase: MigrationGetSafeCryptoUseCase,
    private val loadSafeUseCase: LoadSafeUseCase,
    private val setSecuritySettingUseCase: SetSecuritySettingUseCase,
    private val relinkFilesUseCase: RelinkFilesUseCase,
) : LoginUseCase {

    // ⚠️ Add further migration here, don't forget to bump MigrationConstant.LastVersion
    private val runner = LBMigrationRunner(
        migrations = listOf(
            migrationFromV0ToV1,
            migrationFromV1ToV2,
            migrationFromV2ToV3,
            migrationFromV3ToV4,
            migrationFromV4ToV5,
            migrationFromV5ToV6,
            migrationFromV6ToV7,
            migrationFromV7ToV8,
            migrationFromV8ToV9,
            migrationFromV9ToV10,
            migrationFromV10ToV11,
            migrationFromV11ToV12,
            migrationFromV12ToV13,
            migrationFromV13ToV14,
            migrationFromV14ToV15,
            migrationFromV15ToV16,
            migrationFromV16ToV17,
        ),
        lastVersion = MigrationConstant.LastVersion,
    )

    override suspend operator fun invoke(password: CharArray): LBResult<Unit> = withContext(dispatcher) {
        val masterKeyResult = migrationGetSafeCryptoUseCase(password)
        when (masterKeyResult) {
            is LBResult.Failure -> LBResult.Failure(masterKeyResult.throwable)

            is LBResult.Success -> {
                setSecuritySettingUseCase.setLastPasswordVerification(currentSafeId = masterKeyResult.successData.id)

                val migrationSafeData = masterKeyResult.successData
                val masterKey = migrationSafeData.masterKey

                masterKey.use {
                    doMigrations(migrationSafeData)
                }
            }
        }
    }

    override suspend operator fun invoke(cipher: Cipher): LBResult<Unit> = withContext(dispatcher) {
        val migrationSafeData = migrationGetSafeCryptoUseCase(cipher).data
        val masterKey = migrationSafeData?.masterKey

        masterKey?.use {
            doMigrations(migrationSafeData)
        } ?: LBResult.Failure()
    }

    private suspend fun doMigrations(
        migrationSafeData0: MigrationSafeData0,
    ): LBResult<Unit> {
        val versionStore = SafeMigrationVersionStore(safeRepository, migrationSafeData0)
        return when (val result = runner.run(migrationSafeData0, versionStore)) {
            is LBResult.Failure -> when (val throwable = result.throwable) {
                is LBMissingMigrationException -> LBResult.Failure(
                    OSMigrationError.Code.MISSING_MIGRATION.get(
                        message = "Missing migration from ${throwable.fromVersion} to ${MigrationConstant.LastVersion}",
                        cause = throwable,
                    ),
                )

                else -> result
            }

            is LBResult.Success -> OSError.runCatching {
                safeRepository.currentSafeIdOrNull()?.let {
                    logger.e("Unexpected safe id loaded before login. Clearing it")
                    safeRepository.clearSafeId()
                }

                loadSafeUseCase(migrationSafeData0.id)
                mainCryptoRepository.loadMasterKey(migrationSafeData0.masterKey)

                if (migrationSafeData0.version < MigrationConstant.LastVersion) {
                    logger.i("Migration from v${migrationSafeData0.version} to v${MigrationConstant.LastVersion} succeeded")
                }

                // TODO temp always run relinkFilesUseCase until we have a better solution
                // (found initial issue or just move it to migration)
                runCatching { relinkFilesUseCase() }.onFailure { logger.e("Relink files failed", it) }
            }
        }
    }
}

private class SafeMigrationVersionStore(
    private val safeRepository: SafeRepository,
    private val input: MigrationSafeData0,
) : LBMigrationVersionStore {
    override suspend fun getVersion(): Int = input.version

    override suspend fun setVersion(version: Int) {
        safeRepository.setSafeVersion(input.id, version)
    }
}

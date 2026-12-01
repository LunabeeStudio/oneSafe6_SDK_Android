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
 * Created by Lunabee Studio / Date - 7/31/2024 - for the oneSafe6 SDK.
 * Last modified 7/31/24, 9:28 AM
 */

package studio.lunabee.onesafe.migration.migration

import studio.lunabee.migration.LBMigration
import studio.lunabee.logger.LBLogger
import studio.lunabee.onesafe.domain.model.safe.SafeCrypto
import studio.lunabee.onesafe.domain.repository.BiometricCryptoRepository
import studio.lunabee.onesafe.domain.repository.SafeRepository
import studio.lunabee.onesafe.error.OSError
import studio.lunabee.onesafe.migration.MigrationSafeData0
import javax.inject.Inject

private val logger = LBLogger.get<MigrationFromV14ToV15>()

/**
 * Generate keys to fill empty keys added in DB by [studio.lunabee.onesafe.storage.android.migration.RoomMigration12to13]
 */
class MigrationFromV14ToV15 @Inject constructor(
    private val biometricCryptoRepository: BiometricCryptoRepository,
    private val safeRepository: SafeRepository,
) : LBMigration<MigrationSafeData0> {
    override val startVersion: Int = 14
    override val endVersion: Int = 15

    override suspend fun migrate(input: MigrationSafeData0): Unit = OSError.runCatching(logger) {
        val newCrypto = biometricCryptoRepository.generateCrypto(
            key = input.masterKey,
            salt = input.salt,
            biometricCipher = null,
        )
        val mergedCrypto = SafeCrypto(
            id = input.id,
            salt = input.salt,
            encTest = input.encTest,
            encIndexKey = input.encIndexKey ?: newCrypto.encIndexKey,
            encBubblesKey = input.encBubblesKey ?: newCrypto.encBubblesKey,
            encItemEditionKey = input.encItemEditionKey ?: newCrypto.encItemEditionKey,
            biometricCryptoMaterial = input.biometricCryptoMaterial,
            autoDestructionKey = null,
        )
        safeRepository.updateSafeCrypto(mergedCrypto)
        input.encIndexKey = mergedCrypto.encIndexKey
        input.encBubblesKey = mergedCrypto.encBubblesKey
        input.encItemEditionKey = mergedCrypto.encItemEditionKey
    }.getOrThrow()
}

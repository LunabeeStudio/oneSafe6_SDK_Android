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
 * Created by Lunabee Studio / Date - 3/19/2024 - for the oneSafe6 SDK.
 * Last modified 3/19/24, 5:25 PM
 */

package studio.lunabee.onesafe.domain.usecase.authentication

import kotlinx.coroutines.flow.firstOrNull
import studio.lunabee.core.model.LBResult
import studio.lunabee.onesafe.di.Inject
import studio.lunabee.onesafe.domain.model.crypto.DatabaseKey
import studio.lunabee.onesafe.domain.repository.DatabaseEncryptionManager
import studio.lunabee.onesafe.domain.repository.DatabaseKeyRepository
import studio.lunabee.onesafe.error.OSCryptoError
import studio.lunabee.onesafe.error.OSDomainError
import studio.lunabee.onesafe.error.OSError
import studio.lunabee.onesafe.error.osCode

/**
 * Initialize the activation or deactivation (if key is null) of the database encryption. Must be finish by calling
 * [FinishSetupDatabaseEncryptionUseCase].
 * The key of the database will be consumed and stored in the encrypted datastore.
 *
 * @see DatabaseEncryptionManager
 */
class StartSetupDatabaseEncryptionUseCase @Inject constructor(
    private val databaseCryptoRepository: DatabaseKeyRepository,
    private val sqlCipherManager: DatabaseEncryptionManager,
) {
    /**
     * @see StartSetupDatabaseEncryptionUseCase
     */
    suspend operator fun invoke(key: DatabaseKey?): LBResult<Unit> = if (key != null) startEnable(key) else startDisable()

    private suspend fun startEnable(key: DatabaseKey) = OSError.runCatching(
        mapErr = { e ->
            if (e.code == OSCryptoError.Code.DATASTORE_ENTRY_KEY_ALREADY_EXIST) {
                OSDomainError(code = OSDomainError.Code.DATABASE_ENCRYPTION_ALREADY_ENABLED, cause = e)
            } else {
                e
            }
        },
    ) {
        key.use { keyValue ->
            try {
                databaseCryptoRepository.setKey(keyValue, false)
                sqlCipherManager.migrateToEncrypted(keyValue)
            } catch (t: Throwable) {
                if (t.osCode() != OSCryptoError.Code.DATASTORE_ENTRY_KEY_ALREADY_EXIST) {
                    runCatching { databaseCryptoRepository.removeKey() }
                }
                throw t
            }
        }
    }

    private suspend fun startDisable() = OSError.runCatching {
        val databaseKey = databaseCryptoRepository.getKeyFlow().firstOrNull()
            ?: throw OSDomainError(code = OSDomainError.Code.DATABASE_ENCRYPTION_NOT_ENABLED)
        databaseCryptoRepository.copyKeyToBackupKey()
        try {
            databaseKey.use { keyValue ->
                sqlCipherManager.migrateToPlain(keyValue)
            }
        } catch (e: Throwable) {
            runCatching { databaseCryptoRepository.removeBackupKey() }
            throw e
        }
        databaseCryptoRepository.removeKey()
    }
}

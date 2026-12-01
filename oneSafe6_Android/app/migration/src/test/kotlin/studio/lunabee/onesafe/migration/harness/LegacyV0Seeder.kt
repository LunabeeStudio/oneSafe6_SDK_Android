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

package studio.lunabee.onesafe.migration.harness

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import studio.lunabee.onesafe.cryptography.android.DatastoreEngine
import studio.lunabee.onesafe.cryptography.android.qualifier.DataStoreType
import studio.lunabee.onesafe.cryptography.android.qualifier.DatastoreEngineProvider
import studio.lunabee.onesafe.domain.repository.MainCryptoRepository.Companion.MasterKeyTestValue
import studio.lunabee.onesafe.domain.repository.SafeRepository
import studio.lunabee.onesafe.migration.MigrationConstant
import studio.lunabee.onesafe.migration.MigrationSafeData0
import studio.lunabee.onesafe.migration.utils.MigrationCryptoV0UseCase
import studio.lunabee.onesafe.migration.utils.MigrationCryptoV1UseCase
import studio.lunabee.onesafe.storage.dao.IndexWordEntryDao
import studio.lunabee.onesafe.storage.dao.SafeItemKeyDao
import studio.lunabee.onesafe.storage.model.RoomIndexWordEntry
import javax.inject.Inject
import kotlin.uuid.Uuid

/**
 * Turns a freshly signed up safe into one as it was stored at version 0: values encrypted with the legacy username as
 * associated data, with the username, key test and index key in the plain datastore, and the keys added by DB migration
 * 12 to 13 still set to [PlaceholderKey].
 */
class LegacyV0Seeder @Inject constructor(
    @DatastoreEngineProvider(DataStoreType.Plain) private val dataStoreEngine: DatastoreEngine,
    private val migrationCryptoV0UseCase: MigrationCryptoV0UseCase,
    private val migrationCryptoV1UseCase: MigrationCryptoV1UseCase,
    private val safeItemKeyDao: SafeItemKeyDao,
    private val indexWordEntryDao: IndexWordEntryDao,
    private val safeRepository: SafeRepository,
) {
    suspend fun seed(safeData: MigrationSafeData0, username: ByteArray = DefaultUsername): LegacyV0State {
        val masterKey = safeData.masterKey
        val indexKey = migrationCryptoV1UseCase.decrypt(
            checkNotNull(safeData.encIndexKey) { "Seed a signed up safe with its keys" },
            masterKey,
        )

        val itemKeys = safeItemKeyDao.getAllSafeItemKeys(safeData.id)
        val plainItemKeys = itemKeys.associate { it.id to migrationCryptoV1UseCase.decrypt(it.encValue, masterKey) }
        safeItemKeyDao.update(
            itemKeys.map { it.copy(encValue = migrationCryptoV0UseCase.encrypt(plainItemKeys.getValue(it.id), masterKey, username)) },
        )

        val indexWords = indexWordEntryDao.getAll(safeData.id).first()
        val plainIndexWords = indexWords.associate { it.id to migrationCryptoV1UseCase.decrypt(it.encWord, indexKey) }
        indexWordEntryDao.update(
            indexWords.map {
                RoomIndexWordEntry(
                    id = it.id,
                    encWord = migrationCryptoV0UseCase.encrypt(plainIndexWords.getValue(it.id), indexKey, username),
                    itemMatch = it.itemMatch,
                    fieldMatch = it.fieldMatch,
                    safeId = it.safeId,
                )
            },
        )

        val encKeyTest = migrationCryptoV0UseCase.encrypt(MasterKeyTestValue.encodeToByteArray(), masterKey, username)
        dataStoreEngine.insertValue(MigrationConstant.DatastoreUsernameV0, username)
        dataStoreEngine.insertValue(MigrationConstant.DatastoreMasterKeyTestV0, encKeyTest)
        dataStoreEngine.insertValue(
            MigrationConstant.DatastoreSearchIndexKeyV0,
            migrationCryptoV0UseCase.encrypt(indexKey, masterKey, username),
        )
        val crypto = checkNotNull(safeRepository.getSafeCrypto(safeData.id)) { "Safe to turn into V0 not found" }
        safeRepository.updateSafeCrypto(
            crypto.copy(
                encTest = encKeyTest,
                encIndexKey = PlaceholderKey,
                encBubblesKey = PlaceholderKey,
                encItemEditionKey = PlaceholderKey,
            ),
        )
        safeRepository.setSafeVersion(safeData.id, 0)

        return LegacyV0State(
            safeData = MigrationSafeData0(
                masterKey = masterKey,
                version = 0,
                id = safeData.id,
                salt = safeData.salt,
                encTest = encKeyTest,
                encIndexKey = null,
                encBubblesKey = null,
                encItemEditionKey = null,
                biometricCryptoMaterial = safeData.biometricCryptoMaterial,
            ),
            username = username,
            indexKey = indexKey,
            itemKeys = plainItemKeys,
            indexWords = plainIndexWords,
        )
    }

    suspend fun storedUsername(): ByteArray? = dataStoreEngine.retrieveValue(MigrationConstant.DatastoreUsernameV0).firstOrNull()

    suspend fun storedEncKeyTest(): ByteArray? = dataStoreEngine.retrieveValue(MigrationConstant.DatastoreMasterKeyTestV0).firstOrNull()

    suspend fun storedEncIndexKey(): ByteArray? = dataStoreEngine.retrieveValue(MigrationConstant.DatastoreSearchIndexKeyV0).firstOrNull()

    /** What [seed] stored, in clear, to compare against after the step ran. */
    class LegacyV0State(
        val safeData: MigrationSafeData0,
        val username: ByteArray,
        val indexKey: ByteArray,
        val itemKeys: Map<Uuid, ByteArray>,
        val indexWords: Map<Int, ByteArray>,
    )

    companion object {
        val PlaceholderKey: ByteArray = byteArrayOf(0)
        val DefaultUsername: ByteArray = "legacy-username".encodeToByteArray()
    }
}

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

package studio.lunabee.onesafe.migration.migration

import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import studio.lunabee.onesafe.domain.repository.MainCryptoRepository.Companion.MasterKeyTestValue
import studio.lunabee.onesafe.error.OSMigrationError
import studio.lunabee.onesafe.migration.MigrationSafeData0
import studio.lunabee.onesafe.migration.harness.LegacyV0Seeder
import studio.lunabee.onesafe.migration.harness.MigrationStepTest
import studio.lunabee.onesafe.migration.utils.MigrationCryptoV1UseCase
import studio.lunabee.onesafe.domain.usecase.item.CreateItemUseCase
import studio.lunabee.onesafe.storage.dao.IndexWordEntryDao
import studio.lunabee.onesafe.storage.dao.SafeItemKeyDao
import studio.lunabee.onesafe.test.firstSafeId
import studio.lunabee.onesafe.test.test
import javax.inject.Inject
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@HiltAndroidTest
class MigrationFromV0ToV1Test : MigrationStepTest() {
    @Inject lateinit var step: MigrationFromV0ToV1

    @Inject lateinit var legacyV0Seeder: LegacyV0Seeder

    @Inject lateinit var createItemUseCase: CreateItemUseCase

    @Inject lateinit var migrationCryptoV1UseCase: MigrationCryptoV1UseCase

    @Inject lateinit var safeItemKeyDao: SafeItemKeyDao

    @Inject lateinit var indexWordEntryDao: IndexWordEntryDao

    @Test
    fun reencrypts_keys_index_and_removes_username_test(): TestResult = runTest {
        val legacy = legacyV0Seeder.seed(
            seedSafe(version = 0) { listOf("first item", "second item").forEach { createItemUseCase.test(name = it) } },
        )
        val masterKey = legacy.safeData.masterKey
        assertTrue(legacy.itemKeys.isNotEmpty() && legacy.indexWords.isNotEmpty())
        assertFailsWith<OSMigrationError> { migrationCryptoV1UseCase.decrypt(assertNotNull(legacyV0Seeder.storedEncKeyTest()), masterKey) }
        assertFailsWith<OSMigrationError> { migrationCryptoV1UseCase.decrypt(storedCrypto().encTest, masterKey) }

        runStep(step, legacy.safeData)

        assertNull(legacyV0Seeder.storedUsername())
        assertEquals(
            MasterKeyTestValue,
            migrationCryptoV1UseCase.decrypt(assertNotNull(legacyV0Seeder.storedEncKeyTest()), masterKey).decodeToString(),
        )
        assertEquals(MasterKeyTestValue, migrationCryptoV1UseCase.decrypt(storedCrypto().encTest, masterKey).decodeToString())
        assertContentEquals(storedCrypto().encTest, legacy.safeData.encTest)
        assertContentEquals(legacy.indexKey, migrationCryptoV1UseCase.decrypt(assertNotNull(legacyV0Seeder.storedEncIndexKey()), masterKey))
        val itemKeys = safeItemKeyDao.getAllSafeItemKeys(firstSafeId)
        assertEquals(legacy.itemKeys.keys, itemKeys.map { it.id }.toSet())
        itemKeys.forEach { assertContentEquals(legacy.itemKeys.getValue(it.id), migrationCryptoV1UseCase.decrypt(it.encValue, masterKey)) }
        val indexWords = indexWordEntryDao.getAll(firstSafeId).first()
        assertEquals(legacy.indexWords.keys, indexWords.map { it.id }.toSet())
        indexWords.forEach {
            assertContentEquals(legacy.indexWords.getValue(it.id), migrationCryptoV1UseCase.decrypt(it.encWord, legacy.indexKey))
        }
    }

    @Test
    fun without_legacy_username_leaves_data_untouched_test(): TestResult = runTest {
        val data = seedSafe(version = 0) { createItemUseCase.test(name = "item") }
        val keysBefore = safeItemKeyDao.getAllSafeItemKeys(firstSafeId)

        runStep(step, data)

        assertEquals(keysBefore, safeItemKeyDao.getAllSafeItemKeys(firstSafeId))
        assertNull(legacyV0Seeder.storedEncKeyTest())
    }

    @Test
    fun wrong_master_key_fails_and_keeps_username_test(): TestResult = runTest {
        val legacy = legacyV0Seeder.seed(seedSafe(version = 0) { createItemUseCase.test(name = "item") })
        val wrongKeyData = with(legacy.safeData) {
            MigrationSafeData0(
                masterKey = ByteArray(masterKey.size),
                version = version,
                id = id,
                salt = salt,
                encTest = encTest,
                encIndexKey = encIndexKey,
                encBubblesKey = encBubblesKey,
                encItemEditionKey = encItemEditionKey,
                biometricCryptoMaterial = biometricCryptoMaterial,
            )
        }

        val error = assertFailsWith<OSMigrationError> { runStep(step, wrongKeyData) }

        assertEquals(OSMigrationError.Code.USERNAME_REMOVAL_FAIL, error.code)
        assertContentEquals(legacy.username, legacyV0Seeder.storedUsername())
    }
}

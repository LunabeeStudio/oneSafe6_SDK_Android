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
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import studio.lunabee.onesafe.migration.harness.LegacyV0Seeder
import studio.lunabee.onesafe.migration.harness.MigrationStepTest
import studio.lunabee.onesafe.migration.utils.MigrationCryptoV1UseCase
import studio.lunabee.onesafe.test.assertContentNotEquals
import javax.inject.Inject
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@HiltAndroidTest
class MigrationFromV14ToV15Test : MigrationStepTest() {
    @Inject lateinit var step: MigrationFromV14ToV15

    @Inject lateinit var migrationCryptoV1UseCase: MigrationCryptoV1UseCase

    @Test
    fun fills_placeholder_keys_and_keeps_existing_ones_test(): TestResult = runTest {
        seedSafe(version = step.startVersion)
        storePlaceholderKeys(encIndexKey = true, encItemEditionKey = true)
        val data = currentSafeData()
        val bubblesKeyBefore = storedCrypto().encBubblesKey
        assertNull(data.encIndexKey)
        assertNull(data.encItemEditionKey)

        runStep(step, data)

        val crypto = storedCrypto()
        assertContentEquals(bubblesKeyBefore, crypto.encBubblesKey)
        assertContentEquals(crypto.encIndexKey, assertNotNull(data.encIndexKey))
        assertContentEquals(crypto.encItemEditionKey, assertNotNull(data.encItemEditionKey))
        assertContentNotEquals(LegacyV0Seeder.PlaceholderKey, crypto.encIndexKey)
        assertContentNotEquals(LegacyV0Seeder.PlaceholderKey, crypto.encItemEditionKey)
        migrationCryptoV1UseCase.decrypt(crypto.encIndexKey, data.masterKey)
        migrationCryptoV1UseCase.decrypt(crypto.encItemEditionKey, data.masterKey)
    }

    @Test
    fun generates_missing_bubbles_key_test(): TestResult = runTest {
        seedSafe(version = step.startVersion)
        storePlaceholderKeys(encBubblesKey = true)
        val data = currentSafeData()
        val indexKeyBefore = storedCrypto().encIndexKey
        assertNull(data.encBubblesKey)

        runStep(step, data)

        val crypto = storedCrypto()
        assertContentNotEquals(LegacyV0Seeder.PlaceholderKey, crypto.encBubblesKey)
        assertContentEquals(indexKeyBefore, crypto.encIndexKey)
        assertContentEquals(crypto.encBubblesKey, assertNotNull(data.encBubblesKey))
    }

    private suspend fun storePlaceholderKeys(
        encIndexKey: Boolean = false,
        encBubblesKey: Boolean = false,
        encItemEditionKey: Boolean = false,
    ) {
        val crypto = storedCrypto()
        safeRepository.updateSafeCrypto(
            crypto.copy(
                encIndexKey = if (encIndexKey) LegacyV0Seeder.PlaceholderKey else crypto.encIndexKey,
                encBubblesKey = if (encBubblesKey) LegacyV0Seeder.PlaceholderKey else crypto.encBubblesKey,
                encItemEditionKey = if (encItemEditionKey) LegacyV0Seeder.PlaceholderKey else crypto.encItemEditionKey,
            ),
        )
    }
}

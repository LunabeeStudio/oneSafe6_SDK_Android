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

package studio.lunabee.onesafe.storage

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.io.files.Path
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Pins the contract of the Apple [SqlCipherDriverFactory] **plain-SQLite stub**.
 *
 * The cipher init is mocked: the factory returns a [BundledSQLiteDriver] and ignores the
 * passphrase. This test asserts the type so we notice if SQLCipher gets wired back in and the
 * security guarantee silently flips.
 *
 * When the real Kotlin/Native SQLCipher driver lands (issue 02b), rewrite this to:
 *  - open the database with a 32-byte key,
 *  - write a row,
 *  - close,
 *  - re-open with the same key, read the row back,
 *  - re-open with a wrong key, assert the open fails.
 */
class SqlCipherDriverFactoryAppleTest {

    @Test
    fun create_returns_bundled_driver_passphrase_ignored() {
        val factory = SqlCipherDriverFactory()
        val driverWithKey = factory.create(Path("/tmp/onesafe-room-kmp-stub.db"), ByteArray(32) { 0x42.toByte() })
        val driverWithEmptyKey = factory.create(Path("/tmp/onesafe-room-kmp-stub.db"), ByteArray(0))
        assertTrue(
            driverWithKey is BundledSQLiteDriver,
            "Apple actual must return BundledSQLiteDriver while cipher init is mocked (issue 02b). Got: ${driverWithKey::class}",
        )
        assertTrue(
            driverWithEmptyKey is BundledSQLiteDriver,
            "Passphrase is intentionally ignored on Apple until SQLCipher lands. Got: ${driverWithEmptyKey::class}",
        )
    }
}

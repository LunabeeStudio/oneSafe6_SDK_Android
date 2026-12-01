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

import androidx.sqlite.SQLiteDriver
import kotlinx.io.files.Path

/**
 * Cross-platform factory producing a SQLCipher-backed [SQLiteDriver].
 *
 * The returned driver is intended to be consumed by the Room database builder. Implementations must
 * open the database file with the SQLCipher amalgamation (or any binary-compatible variant) so the
 * on-disk file stays encrypted at rest. Opening with an incorrect [passphrase] must fail.
 *
 * Each actual is responsible for surfacing a wrong-key failure as an [androidx.sqlite.SQLiteException]
 * (or the platform's equivalent). Higher layers translate those into
 * [studio.lunabee.onesafe.error.OSStorageError].
 */
expect class SqlCipherDriverFactory() {
    /**
     * @param databasePath on-disk path of the encrypted SQLite file. The parent directory must
     *  exist; the file itself may not exist yet (the driver will create it).
     * @param passphrase raw 32-byte key as produced by `MainCryptoRepository` /
     *  `DatabaseKey.raw`. Implementations must clear/zeroize any derived buffers when possible.
     */
    fun create(databasePath: Path, passphrase: ByteArray): SQLiteDriver
}

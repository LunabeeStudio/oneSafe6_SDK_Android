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
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.io.files.Path

/**
 * Apple actual for [SqlCipherDriverFactory].
 *
 * Status: **plain-SQLite passthrough** — the cipher initialisation is mocked. The factory ignores
 * [passphrase] and returns a [BundledSQLiteDriver] that opens the database **unencrypted**.
 *
 * Rationale: vendoring SQLCipher on Kotlin/Native (xcframework, cinterop, or CocoaPods) is a
 * self-contained engineering task that is parked. To unblock the iOS / macOS data-layer runtime
 * (Koin wiring, smoke tests, end-to-end CRUD), the Apple build runs against the plain bundled
 * SQLite driver. The [passphrase] is accepted to keep the cross-platform API surface stable; it
 * is intentionally never applied.
 *
 * Security note: Apple targets are **not encrypted at rest** while this stub is live. Restore the
 * SQLCipher-backed driver before shipping a production Apple build. Tracking:
 * `.docs/room-kmp/issues/02b-apple-sqlcipher-cinterop.md`.
 */
actual class SqlCipherDriverFactory {

    @Suppress("UNUSED_PARAMETER")
    actual fun create(databasePath: Path, passphrase: ByteArray): SQLiteDriver = BundledSQLiteDriver()
}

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

import androidx.room.Room
import androidx.room.migration.Migration
import kotlinx.io.files.Path

/**
 * Apple (iOS + macOS) entry point for building the cross-platform [MainDatabase].
 *
 * Uses the KMP `Room.databaseBuilder<MainDatabase>(name)` overload + the SQLCipher-backed driver
 * produced by [SqlCipherDriverFactory]. The 4 `ContentValues`-based Android migrations are not
 * registered here — Apple targets start fresh at schema v26 (no historical database exists on
 * those platforms, see the PRD's user story #8).
 */
fun buildMainDatabase(
    databasePath: Path,
    passphrase: ByteArray,
    driverFactory: SqlCipherDriverFactory = SqlCipherDriverFactory(),
    vararg migrations: Migration,
): MainDatabase = Room
    .databaseBuilder<MainDatabase>(
        name = databasePath.toString(),
    )
    .setDriver(driverFactory.create(databasePath, passphrase))
    .addCallback(MainDatabaseCallback())
    .addMigrations(*migrations)
    .build()

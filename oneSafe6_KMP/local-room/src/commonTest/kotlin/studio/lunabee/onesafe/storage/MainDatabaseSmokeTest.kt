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
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import studio.lunabee.onesafe.domain.model.camera.CameraSystem
import studio.lunabee.onesafe.domain.model.safe.BiometricCryptoMaterial
import studio.lunabee.onesafe.domain.model.safe.SafeId
import studio.lunabee.onesafe.domain.model.safeitem.ItemLayout
import studio.lunabee.onesafe.domain.model.safeitem.ItemOrder
import studio.lunabee.onesafe.domain.model.verifypassword.VerifyPasswordInterval
import studio.lunabee.onesafe.storage.model.RoomAppVisit
import studio.lunabee.onesafe.storage.model.RoomCtaState
import studio.lunabee.onesafe.storage.model.RoomDriveSettings
import studio.lunabee.onesafe.storage.model.RoomSafe
import studio.lunabee.onesafe.storage.model.RoomSafeCrypto
import studio.lunabee.onesafe.storage.model.RoomSafeItem
import studio.lunabee.onesafe.storage.model.RoomSafeSettings
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * End-to-end smoke test for the cross-platform [MainDatabase]. Compiles for every Apple target
 * (iosArm64, iosSimulatorArm64, macosArm64) — `:local-room` does not declare an Android test
 * compilation, so this source set only contributes to the Apple test binaries.
 *
 * Covers: open + insert + query + persistence-across-reopen + delete on [RoomSafe] and a child
 * [RoomSafeItem] (foreign-key cascade target).
 *
 * Wrong-key behaviour is deliberately not asserted: the Apple [SqlCipherDriverFactory] currently
 * mocks the cipher init and returns a [BundledSQLiteDriver] that ignores the passphrase (see
 * `.docs/room-kmp/issues/02b-apple-sqlcipher-cinterop.md`). Re-introduce a wrong-key assertion
 * once the real SQLCipher driver lands.
 */
@OptIn(ExperimentalUuidApi::class)
class MainDatabaseSmokeTest {

    private lateinit var dbPath: Path

    @BeforeTest
    fun setUp() {
        dbPath = Path(SystemTemporaryDirectory, "onesafe-smoke-${Uuid.random()}.db")
    }

    @AfterTest
    fun tearDown() {
        SystemFileSystem.delete(dbPath, mustExist = false)
        SystemFileSystem.delete(Path("$dbPath-shm"), mustExist = false)
        SystemFileSystem.delete(Path("$dbPath-wal"), mustExist = false)
    }

    @Test
    fun open_inserts_queries_and_persists_across_reopen(): TestResult = runTest {
        val safe = makeRoomSafe()
        val item = makeRoomSafeItem(safeId = safe.id)

        withDatabase { db ->
            db.safeDao().insert(safe)
            db.safeItemDao().insert(item)

            val readSafes = db.safeDao().getAllOrderByLastOpenAsc()
            assertEquals(1, readSafes.size)
            assertEquals(safe.id, readSafes.single().id)

            val readItem = db.safeItemDao().findById(item.id)
            assertNotNull(readItem)
            assertEquals(item.id, readItem.id)
            assertEquals(item.safeId, readItem.safeId)
        }

        withDatabase { db ->
            assertEquals(1, db.safeDao().countAll(), "safe must survive close + reopen")
            val readItem = db.safeItemDao().findById(item.id)
            assertNotNull(readItem, "item must survive close + reopen")

            db.safeItemDao().removeById(item.id)
            assertNull(db.safeItemDao().findById(item.id))

            db.safeDao().delete(safe.id)
            assertEquals(0, db.safeDao().countAll())
        }
    }

    private suspend fun withDatabase(block: suspend (MainDatabase) -> Unit) {
        val db = Room
            .databaseBuilder<MainDatabase>(name = dbPath.toString())
            .setDriver(BundledSQLiteDriver())
            .addCallback(MainDatabaseCallback())
            .build()
        try {
            block(db)
        } finally {
            db.close()
        }
    }
}

@OptIn(ExperimentalUuidApi::class)
private fun makeRoomSafe(id: SafeId = SafeId(Uuid.random())): RoomSafe = RoomSafe(
    id = id,
    crypto = RoomSafeCrypto(
        salt = ByteArray(0),
        encTest = ByteArray(0),
        encIndexKey = ByteArray(0),
        encBubblesKey = ByteArray(0),
        encItemEditionKey = ByteArray(0),
        biometricCryptoMaterial = BiometricCryptoMaterial(
            iv = Random.nextBytes(16),
            key = Random.nextBytes(48),
        ),
        autoDestructionKey = null,
    ),
    settings = RoomSafeSettings(
        materialYou = false,
        automation = false,
        displayShareWarning = false,
        allowScreenshot = false,
        shakeToLock = false,
        bubblesPreview = false,
        cameraSystem = CameraSystem.InApp,
        autoLockOSKHiddenDelay = Duration.ZERO,
        verifyPasswordInterval = VerifyPasswordInterval.NEVER,
        lastPasswordVerification = Instant.fromEpochMilliseconds(0),
        lastExportDate = null,
        bubblesHomeCardCtaState = hiddenCta(),
        preventionWarningCtaState = hiddenCta(),
        autoLockInactivityDelay = Duration.ZERO,
        autoLockAppChangeDelay = Duration.ZERO,
        clipboardDelay = Duration.ZERO,
        bubblesResendMessageDelay = Duration.ZERO,
        autoLockOSKInactivityDelay = Duration.ZERO,
        autoBackupEnabled = false,
        autoBackupFrequency = Duration.ZERO,
        autoBackupMaxNumber = 0,
        cloudBackupEnabled = false,
        keepLocalBackupEnabled = false,
        itemOrdering = ItemOrder.Position,
        itemLayout = ItemLayout.Grid,
        driveSettings = RoomDriveSettings(
            selectedAccount = null,
            folderId = null,
            folderUrl = null,
        ),
        enableAutoBackupCtaState = hiddenCta(),
        independentSafeInfoCtaState = hiddenCta(),
    ),
    appVisit = RoomAppVisit(
        hasFinishOneSafeKOnBoarding = false,
        hasDoneOnBoardingBubbles = false,
        hasHiddenCameraTips = false,
        hasSeenItemEditionUrlToolTip = false,
        hasSeenItemEditionEmojiToolTip = false,
        hasSeenItemReadEditToolTip = false,
        hasSeenDialogMessageSaveConfirmation = false,
    ),
    version = 0,
    openOrder = 0,
    isPanicDestructionEnabled = false,
)

private fun hiddenCta(): RoomCtaState = RoomCtaState(state = RoomCtaState.State.Hidden, timestamp = null)

@OptIn(ExperimentalUuidApi::class)
private fun makeRoomSafeItem(
    safeId: SafeId,
    id: Uuid = Uuid.random(),
): RoomSafeItem = RoomSafeItem(
    id = id,
    encName = Random.nextBytes(8),
    parentId = null,
    isFavorite = false,
    createdAt = Instant.fromEpochMilliseconds(0),
    updatedAt = Instant.fromEpochMilliseconds(0),
    position = 0.0,
    iconId = Uuid.random(),
    encColor = ByteArray(0),
    deletedAt = null,
    deletedParentId = null,
    consultedAt = null,
    indexAlpha = 0.0,
    safeId = safeId,
)

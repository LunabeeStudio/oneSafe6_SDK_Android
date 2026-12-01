/*
 * Copyright (c) 2025 Lunabee Studio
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

package studio.lunabee.onesafe.importexport.model

import kotlinx.io.files.Path
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.time.Instant
import studio.lunabee.onesafe.domain.model.safe.SafeId

class BackupTest {
    private val safeId = SafeId("00000000-0000-0000-0000-000000000001")
    private val instant = Instant.fromEpochMilliseconds(0)
    private val emptyPath = Path("")

    @Test
    fun latest_backups_prefers_local_on_tie() {
        val local = LocalBackup(date = instant, file = Path("/tmp/oneSafe-1.os6lsb"), safeId = safeId)
        val cloud = CloudBackup(remoteId = "remote", name = "oneSafe-1.os6lsb", date = instant, safeId = safeId)

        val backups = LatestBackups(local = local, cloud = cloud)

        assertSame(local, backups.latest)
    }

    @Test
    fun local_backup_id_uses_file_name() {
        val backup = LocalBackup(date = instant, file = Path("/tmp/oneSafe-1.os6lsb"), safeId = safeId)

        assertEquals("oneSafe-1.os6lsb$safeId", backup.id)
    }

    @Test
    fun sorted_test() {
        val backups = listOf(
            LocalBackup(date = Instant.fromEpochSeconds(1), file = emptyPath, safeId = safeId),
            LocalBackup(date = Instant.fromEpochSeconds(3), file = emptyPath, safeId = safeId),
            LocalBackup(date = Instant.fromEpochSeconds(4), file = emptyPath, safeId = safeId),
            CloudBackup(remoteId = "", name = "", date = Instant.fromEpochSeconds(2), safeId = safeId),
            CloudBackup(remoteId = "", name = "", date = Instant.fromEpochSeconds(3), safeId = safeId),
        ).shuffled()

        val expected = listOf(
            LocalBackup(date = Instant.fromEpochSeconds(4), file = emptyPath, safeId = safeId),
            LocalBackup(date = Instant.fromEpochSeconds(3), file = emptyPath, safeId = safeId),
            CloudBackup(remoteId = "", name = "", date = Instant.fromEpochSeconds(3), safeId = safeId),
            CloudBackup(remoteId = "", name = "", date = Instant.fromEpochSeconds(2), safeId = safeId),
            LocalBackup(date = Instant.fromEpochSeconds(1), file = emptyPath, safeId = safeId),
        )

        val actual = backups.sortedDescending()
        assertContentEquals(expected, actual)
    }

    @Test
    fun maxOf_date_test() {
        val oldest = LocalBackup(date = Instant.fromEpochSeconds(0), file = emptyPath, safeId = safeId)
        val latest = LocalBackup(date = Instant.fromEpochSeconds(1), file = emptyPath, safeId = safeId)

        val max = maxOf(oldest, latest)
        assertEquals(latest, max)
    }

    @Test
    fun maxOf_type_test() {
        val local = LocalBackup(date = Instant.fromEpochSeconds(0), file = emptyPath, safeId = safeId)
        val cloud = CloudBackup(date = Instant.fromEpochSeconds(0), remoteId = "", name = "", safeId = safeId)

        val max = maxOf(local, cloud)
        val max2 = maxOf(cloud, local)
        assertEquals(local, max)
        assertEquals(local, max2)
    }

    @Test
    fun equals_test() {
        val local = LocalBackup(date = Instant.fromEpochSeconds(0), file = Path(""), safeId = safeId)
        val local2 = LocalBackup(date = Instant.fromEpochSeconds(0), file = Path("2"), safeId = safeId)

        assertEquals(local, maxOf(local, local2))
        assertEquals(local2, maxOf(local2, local))
    }
}

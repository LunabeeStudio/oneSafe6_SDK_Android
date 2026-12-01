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

import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationManagerCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import studio.lunabee.onesafe.migration.harness.MigrationStepTest
import javax.inject.Inject
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@HiltAndroidTest
class MigrationFromV3ToV4Test : MigrationStepTest() {
    @Inject lateinit var step: MigrationFromV3ToV4

    @Inject @ApplicationContext lateinit var context: Context

    private val backupChannelId = "cca60cd3-876b-4279-8ce4-b7c3936fb3bc"
    private val otherChannelId = "other-channel"

    @Test
    fun deletes_backup_notification_channel_test(): TestResult = runTest {
        val data = seedSafe(version = step.startVersion)
        val manager = NotificationManagerCompat.from(context)
        listOf(backupChannelId, otherChannelId).forEach {
            manager.createNotificationChannel(NotificationChannelCompat.Builder(it, NotificationManager.IMPORTANCE_LOW).setName(it).build())
        }
        assertNotNull(manager.getNotificationChannel(backupChannelId))

        runStep(step, data)

        assertNull(manager.getNotificationChannel(backupChannelId))
        assertNotNull(manager.getNotificationChannel(otherChannelId))
    }
}

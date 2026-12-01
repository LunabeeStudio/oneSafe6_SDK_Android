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

package studio.lunabee.onesafe.storage.android.migration

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.time.ZonedDateTime
import javax.inject.Inject

class RoomMigration25to26 @Inject constructor() : Migration(25, 26) {

    /**
     * One-shot conversion of AutoBackupError.date from TEXT (ISO-8601 string written by older app
     * versions, possibly with zone region like `[Europe/Paris]`) to INTEGER (epoch ms). After this
     * migration the column is numeric and the rest of the code never has to parse a date string
     * again.
     *
     * java.time.ZonedDateTime.parse is the only tolerant parser available here — kotlin.time.Instant
     * does not accept zone regions — so it owns this single legacy-decode step.
     */
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("PRAGMA foreign_keys = OFF")
        db.execSQL("PRAGMA legacy_alter_table = ON")

        // Snapshot existing rows
        data class Row(
            val id: ByteArray,
            val date: Long,
            val code: String,
            val message: String?,
            val source: String,
            val safeId: ByteArray,
        )
        val rows = mutableListOf<Row>()
        db.query("SELECT id, date, code, message, source, safe_id FROM AutoBackupError").use { cursor ->
            while (cursor.moveToNext()) {
                val rawDate = cursor.getString(1)
                val epochMs = ZonedDateTime.parse(rawDate).toInstant().toEpochMilli()
                rows += Row(
                    id = cursor.getBlob(0),
                    date = epochMs,
                    code = cursor.getString(2),
                    message = if (cursor.isNull(3)) null else cursor.getString(3),
                    source = cursor.getString(4),
                    safeId = cursor.getBlob(5),
                )
            }
        }

        db.execSQL("DROP TABLE AutoBackupError")
        db.execSQL(
            "CREATE TABLE `AutoBackupError` (" +
                "`id` BLOB NOT NULL, " +
                "`date` INTEGER NOT NULL, " +
                "`code` TEXT NOT NULL, " +
                "`message` TEXT, " +
                "`source` TEXT NOT NULL, " +
                "`safe_id` BLOB NOT NULL, " +
                "PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`safe_id`) REFERENCES `Safe`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE" +
                ")",
        )
        db.execSQL("CREATE INDEX `index_AutoBackupError_safe_id` ON `AutoBackupError` (`safe_id`)")

        rows.forEach { row ->
            val values = ContentValues().apply {
                put("id", row.id)
                put("date", row.date)
                put("code", row.code)
                put("message", row.message)
                put("source", row.source)
                put("safe_id", row.safeId)
            }
            db.insert("AutoBackupError", SQLiteDatabase.CONFLICT_FAIL, values)
        }

        db.execSQL("PRAGMA legacy_alter_table = OFF")
        db.execSQL("PRAGMA foreign_keys = ON")
    }
}

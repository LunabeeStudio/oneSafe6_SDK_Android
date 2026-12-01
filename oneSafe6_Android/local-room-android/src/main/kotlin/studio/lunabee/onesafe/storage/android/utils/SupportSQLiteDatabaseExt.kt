/*
 * Copyright (c) 2024 Lunabee Studio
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

package studio.lunabee.onesafe.storage.android.utils

import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Add triggers to nullify other biometric keys before inserting a new one.
 *
 * Kept as a [SupportSQLiteDatabase] extension for legacy migrations that still receive
 * the support API; the canonical implementation is the [androidx.sqlite.SQLiteConnection]
 * extension in `commonMain`.
 */
fun SupportSQLiteDatabase.addUniqueBiometricKeyTrigger() {
    execSQL(
        """
            CREATE TRIGGER IF NOT EXISTS nullify_other_biometric
            BEFORE INSERT ON Safe
            FOR EACH ROW
            WHEN NEW.crypto_biometric_crypto_material IS NOT NULL
            BEGIN
                UPDATE Safe
                SET crypto_biometric_crypto_material = NULL
                WHERE id != NEW.id;
            END;
             """,
    )
    execSQL(
        """
            CREATE TRIGGER IF NOT EXISTS nullify_other_biometric_update
            BEFORE UPDATE ON Safe
            FOR EACH ROW
            WHEN NEW.crypto_biometric_crypto_material IS NOT NULL
            BEGIN
                UPDATE Safe
                SET crypto_biometric_crypto_material = NULL
                WHERE id != NEW.id;
            END;
             """,
    )
}

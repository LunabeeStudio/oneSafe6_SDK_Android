/*
 * Copyright (c) 2023-2026 Lunabee Studio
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
 *
 * Created by Lunabee Studio / Date - 4/29/2026 - for the oneSafe6 SDK.
 * Last modified 3/26/26, 8:06 AM
 */

package studio.lunabee.onesafe

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

suspend fun <T> DataStore<Preferences>.store(value: T, preferencesKey: Preferences.Key<T>) {
    edit { preferences -> preferences[preferencesKey] = value }
}

fun <T> DataStore<Preferences>.getAsFlow(preferencesKey: Preferences.Key<T>, defaultValue: T): Flow<T> = data.map { preferences ->
    preferences[preferencesKey] ?: defaultValue
}

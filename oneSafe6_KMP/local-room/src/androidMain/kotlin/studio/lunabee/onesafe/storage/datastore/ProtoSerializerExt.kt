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

package studio.lunabee.onesafe.storage.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.okio.OkioStorage
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.io.File

/**
 * Android convenience builder for the legacy `ProtoSerializer.dataStore(context, default, fileName)` call sites.
 * Mirrors the on-disk layout produced by `androidx.datastore.dataStore(...)` (Context.filesDir/datastore/<fileName>).
 */
inline fun <reified T : Any> ProtoSerializer.Companion.dataStore(
    context: Context,
    default: T,
    fileName: String,
): DataStore<T> = DataStoreFactory.create(
    storage = OkioStorage(
        fileSystem = FileSystem.SYSTEM,
        serializer = create(default),
        producePath = { File(context.filesDir, "datastore/$fileName").toOkioPath() },
    ),
)

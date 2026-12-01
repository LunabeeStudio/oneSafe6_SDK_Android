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

package studio.lunabee.onesafe.importexport

import kotlinx.io.buffered
import kotlinx.io.files.FileSystem
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.write

internal fun Path.recreateDirectory(fs: FileSystem = SystemFileSystem) {
    if (fs.exists(this)) deleteRecursively(fs)
    fs.createDirectories(this)
}

internal fun Path.deleteRecursively(fs: FileSystem = SystemFileSystem) {
    if (!fs.exists(this)) return
    if (fs.metadataOrNull(this)?.isDirectory == true) {
        fs.list(this).forEach { it.deleteRecursively(fs) }
    }
    fs.delete(this)
}

internal fun Path.writeBytes(bytes: ByteArray, fs: FileSystem = SystemFileSystem) {
    fs.sink(this).buffered().use { it.write(bytes) }
}

internal fun Path.copyTo(target: Path, fs: FileSystem = SystemFileSystem) {
    fs.source(this).buffered().use { source ->
        fs.sink(target).buffered().use { sink ->
            source.transferTo(sink)
        }
    }
}

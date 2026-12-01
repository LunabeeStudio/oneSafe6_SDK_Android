/*
 * Copyright (c) 2026-2026 Lunabee Studio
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
 * Created by Lunabee Studio / Date - 5/11/2026 - for the oneSafe6 SDK.
 * Last modified 5/11/26, 1:59 PM
 */

package studio.lunabee.onesafe

import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem

/**
 * File name without its trailing extension (`foo.txt` → `foo`, `foo` → `foo`,
 * `.hidden` → `` empty string per [substringBeforeLast] semantics).
 */
val Path.nameWithoutExtension: String
    get() = name.substringBeforeLast('.')

/**
 * Recursively delete a [Path]. No-op if the path does not exist.
 * Returns true if everything was deleted, false otherwise.
 */
fun Path.deleteRecursively(): Boolean {
    val fs = SystemFileSystem
    if (!fs.exists(this)) return true
    val metadata = fs.metadataOrNull(this)
    if (metadata?.isDirectory == true) {
        fs.list(this).forEach { it.deleteRecursively() }
    }
    return runCatching {
        fs.delete(this, mustExist = false)
        true
    }.getOrDefault(false)
}

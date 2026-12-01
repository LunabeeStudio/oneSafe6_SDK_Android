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

package studio.lunabee.onesafe.files

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlinx.io.files.Path

fun Path.asFile(): File = File(toString())

fun File.asPath(): Path = Path(absolutePath)

val Path.path: String
    get() = asFile().path

fun Path.exists(): Boolean = asFile().exists()

fun Path.delete(): Boolean = asFile().delete()

fun Path.copyTo(target: Path, overwrite: Boolean = false): Path = asFile().copyTo(target.asFile(), overwrite).asPath()

fun Path.length(): Long = asFile().length()

fun Path.mkdirs(): Boolean = asFile().mkdirs()

fun Path.mkdir(): Boolean = asFile().mkdir()

val Path.parentFile: Path?
    get() = asFile().parentFile?.asPath()

val Path.isDirectory: Boolean
    get() = asFile().isDirectory

fun Path.listFiles(filter: (Path) -> Boolean = { true }): List<Path>? =
    asFile().listFiles()?.map { it.asPath() }?.filter(filter)

fun Path.deleteOnExit(): Unit = asFile().deleteOnExit()

fun Path.inputStream(): InputStream = asFile().inputStream()

fun Path.outputStream(): OutputStream = asFile().outputStream()

fun createTempPath(prefix: String, parent: Path): Path =
    File.createTempFile(prefix, null, parent.asFile()).asPath()

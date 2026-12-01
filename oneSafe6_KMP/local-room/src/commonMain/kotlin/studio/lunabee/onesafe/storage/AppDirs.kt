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

import kotlinx.io.files.Path

/**
 * On-disk directories used by the file-system-backed datasources in `:local-room/commonMain`.
 * The Hilt module on Android and the Koin module on Apple each resolve these from their
 * respective filesystem APIs (`Context.filesDir` / `Context.cacheDir` on Android,
 * `NSFileManager` on Apple). Mirrors the [MainDatabasePath] pattern.
 */
class IconDir(val value: Path)

class EncFilesDir(val value: Path)

class EncThumbnailsCacheDir(val value: Path)

class PlainFilesCacheDir(val value: Path)

class LocalBackupsDir(val value: Path)

class LocalBackupCacheDir(val value: Path)

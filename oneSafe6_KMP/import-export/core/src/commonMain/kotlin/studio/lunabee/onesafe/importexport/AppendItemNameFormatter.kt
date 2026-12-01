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

import kotlin.time.Instant

/**
 * Format the [instant] for the parent folder created on append-import. Uses the
 * platform locale's short-date pattern, then a fixed `HH:mm` time. JVM uses
 * java.time.format.DateTimeFormatter; iOS uses NSDateFormatter.
 */
internal expect fun formatAppendItemDateTime(instant: Instant): String

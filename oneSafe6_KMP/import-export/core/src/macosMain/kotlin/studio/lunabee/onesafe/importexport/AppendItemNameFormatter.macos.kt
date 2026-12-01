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

import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

// TODO macOS: use NSDateFormatter (NSDateFormatterShortStyle for the date,
//  "HH:mm" for the time) so the parent-folder name on append-import follows
//  the user's locale. Current stub emits a fixed ISO-like "yyyy-MM-dd HH:mm".
internal actual fun formatAppendItemDateTime(instant: Instant): String {
    val ldt = instant.toLocalDateTime(TimeZone.currentSystemDefault())
    val mm = ldt.monthNumber.toString().padStart(2, '0')
    val dd = ldt.dayOfMonth.toString().padStart(2, '0')
    val hh = ldt.hour.toString().padStart(2, '0')
    val mn = ldt.minute.toString().padStart(2, '0')
    return "${ldt.year}-$mm-$dd $hh:$mn"
}

/*
 * Copyright (c) 2023 Lunabee Studio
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
 * Created by Lunabee Studio / Date - 4/7/2023 - for the oneSafe6 SDK.
 * Last modified 4/7/23, 12:24 AM
 */

package studio.lunabee.onesafe.migration

object MigrationConstant {
    const val LastVersion: Int = 17

    // Copy of AndroidMainCryptoRepository to fix values as of v0
    const val DatastoreUsernameV0: String = "792bb428-b9bd-45bd-9a10-5d68de628b61"
    const val DatastoreMasterKeyTestV0: String = "f9e3fa44-2f54-4246-8ba6-2784a18b63ea"
    const val DatastoreSearchIndexKeyV0: String = "f0ab7671-5314-41dc-9f57-3c689180ab33"
}

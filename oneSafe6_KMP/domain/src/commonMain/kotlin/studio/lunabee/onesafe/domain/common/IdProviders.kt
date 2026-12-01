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
 * Created by Lunabee Studio / Date - 4/28/2026 - for the oneSafe6 SDK.
 * Last modified 4/28/26, 2:52 PM
 */

package studio.lunabee.onesafe.domain.common

import studio.lunabee.onesafe.di.Inject
import studio.lunabee.onesafe.domain.model.safe.SafeId
import kotlin.uuid.Uuid

class ItemIdProvider @Inject constructor(
    private val provider: UuidProvider,
) {
    operator fun invoke(): Uuid = provider()
}

class FieldIdProvider @Inject constructor(
    private val provider: UuidProvider,
) {
    operator fun invoke(): Uuid = provider()
}

class IconIdProvider @Inject constructor(
    private val provider: UuidProvider,
) {
    operator fun invoke(): Uuid = provider()
}

class FileIdProvider @Inject constructor(
    private val provider: UuidProvider,
) {
    operator fun invoke(): Uuid = provider()
}

class MessageIdProvider @Inject constructor(
    private val provider: UuidProvider,
) {
    operator fun invoke(): Uuid = provider()
}

class SafeIdProvider @Inject constructor(
    private val provider: UuidProvider,
) {
    operator fun invoke(): SafeId = SafeId(provider())
}

fun interface UuidProvider {
    operator fun invoke(): Uuid
}

class RandomUuidProvider @Inject constructor() : UuidProvider {
    override operator fun invoke(): Uuid = Uuid.random()
}

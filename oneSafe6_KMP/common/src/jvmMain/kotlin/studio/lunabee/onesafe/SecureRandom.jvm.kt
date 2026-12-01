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
 *
 * Created by Lunabee Studio / Date - 4/29/2026 - for the oneSafe6 SDK.
 * Last modified 4/29/26, 9:41 AM
 */

package studio.lunabee.onesafe

actual class SecureRandom {
    private val delegate = java.security.SecureRandom()

    actual fun nextBytes(data: ByteArray) {
        delegate.nextBytes(data)
    }

    actual fun nextInt(min: Int, max: Int): Int {
        require(max > min) { "max ($max) must be greater than min ($min)" }
        return delegate.nextInt(max - min) + min
    }
}

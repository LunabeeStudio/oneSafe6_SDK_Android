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

package studio.lunabee.onesafe.domain.repository

import studio.lunabee.onesafe.domain.model.crypto.NewSafeCrypto
import studio.lunabee.onesafe.domain.model.safe.BiometricCryptoMaterial
import javax.crypto.Cipher

/**
 * Cipher-bound crypto operations. Split out of [MainCryptoRepository] so the latter
 * stays free of `javax.crypto` types and can live in `commonMain`.
 */
interface BiometricCryptoRepository {
    /**
     * Generate cryptographic keys from a master key. Does not load them.
     */
    suspend fun generateCrypto(key: ByteArray, salt: ByteArray, biometricCipher: Cipher?): NewSafeCrypto

    /**
     * Re-generate cryptographic keys from a master key. Override the loaded master key (loaded master key mandatory).
     */
    suspend fun regenerateAndOverrideLoadedCrypto(key: ByteArray, salt: ByteArray, biometricCipher: Cipher?): NewSafeCrypto

    suspend fun enableBiometric(biometricCipher: Cipher, key: ByteArray? = null): BiometricCryptoMaterial
}

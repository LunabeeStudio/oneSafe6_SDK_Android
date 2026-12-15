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
 * Created by Lunabee Studio / Date - 11/10/2026 - for the oneSafe6 SDK.
 * Last modified 11/10/26, 10:00 AM
 */

package studio.lunabee.onesafe.test

import android.security.keystore.KeyGenParameterSpec
import java.io.InputStream
import java.io.OutputStream
import java.security.Key
import java.security.KeyStoreSpi
import java.security.Provider
import java.security.SecureRandom
import java.security.Security
import java.security.cert.Certificate
import java.security.spec.AlgorithmParameterSpec
import java.util.Collections
import java.util.Date
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.KeyGeneratorSpi
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

/**
 * Robolectric has no `AndroidKeyStore`. This provider keeps AES keys generated through [KeyGenParameterSpec] in memory
 * so code using the Android keystore runs on the JVM. It is not a security component: keys live in a plain map.
 */
internal object FakeAndroidKeyStoreProvider {
    private const val Name: String = "AndroidKeyStore"
    private const val AesKeySize: Int = 32
    private val keys: MutableMap<String, SecretKey> = ConcurrentHashMap()

    /**
     * Give the test an empty keystore. The provider is never removed: work a test started (the password encryption launched
     * by the login screen) may still run once the test is over, and fails on a missing keystore with an uncaught exception that
     * the next test's `runTest` reports. A provider left by another Robolectric sandbox is replaced, its classes are not ours.
     */
    fun reset() {
        if (Security.getProvider(Name) !is Fake) {
            Security.removeProvider(Name)
            Security.addProvider(Fake())
        }
        keys.clear()
    }

    private class Fake : Provider(Name, 1.0, "In-memory AndroidKeyStore for Robolectric") {
        init {
            put("KeyStore.$Name", FakeKeyStoreSpi::class.java.name)
            put("KeyGenerator.AES", FakeKeyGeneratorSpi::class.java.name)
        }
    }

    class FakeKeyStoreSpi : KeyStoreSpi() {
        override fun engineGetKey(alias: String, password: CharArray?): Key? = keys[alias]
        override fun engineDeleteEntry(alias: String) {
            keys.remove(alias)
        }
        override fun engineContainsAlias(alias: String): Boolean = keys.containsKey(alias)
        override fun engineAliases(): java.util.Enumeration<String> = Collections.enumeration(keys.keys)
        override fun engineSize(): Int = keys.size
        override fun engineIsKeyEntry(alias: String): Boolean = keys.containsKey(alias)
        override fun engineLoad(stream: InputStream?, password: CharArray?) = Unit
        override fun engineStore(stream: OutputStream?, password: CharArray?) = Unit
        override fun engineGetCertificateChain(alias: String?): Array<Certificate>? = null
        override fun engineGetCertificate(alias: String?): Certificate? = null
        override fun engineGetCreationDate(alias: String?): Date? = null
        override fun engineSetKeyEntry(alias: String?, key: Key?, password: CharArray?, chain: Array<out Certificate>?) = Unit
        override fun engineSetKeyEntry(alias: String?, key: ByteArray?, chain: Array<out Certificate>?) = Unit
        override fun engineSetCertificateEntry(alias: String?, cert: Certificate?) = Unit
        override fun engineIsCertificateEntry(alias: String?): Boolean = false
        override fun engineGetCertificateAlias(cert: Certificate?): String? = null
    }

    class FakeKeyGeneratorSpi : KeyGeneratorSpi() {
        private var alias: String? = null

        override fun engineInit(random: SecureRandom?) = error("KeyGenParameterSpec required")

        override fun engineInit(params: AlgorithmParameterSpec?, random: SecureRandom?) {
            alias = (params as KeyGenParameterSpec).keystoreAlias
        }

        override fun engineInit(keysize: Int, random: SecureRandom?) = error("KeyGenParameterSpec required")

        override fun engineGenerateKey(): SecretKey {
            val key = DestroyableAesKey(ByteArray(AesKeySize).also { SecureRandom().nextBytes(it) })
            keys[checkNotNull(alias)] = key
            return key
        }
    }

    private class DestroyableAesKey(raw: ByteArray) : SecretKey by SecretKeySpec(raw, "AES") {
        override fun destroy() = Unit
        override fun isDestroyed(): Boolean = false
    }
}

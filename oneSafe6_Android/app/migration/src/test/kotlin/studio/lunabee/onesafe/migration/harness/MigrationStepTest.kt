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

package studio.lunabee.onesafe.migration.harness

import dagger.hilt.android.testing.HiltAndroidRule
import org.junit.Rule
import studio.lunabee.core.model.LBResult
import studio.lunabee.migration.LBMigration
import studio.lunabee.onesafe.cryptography.android.PasswordHashEngine
import studio.lunabee.onesafe.domain.model.safe.SafeCrypto
import studio.lunabee.onesafe.migration.MigrationConstant
import studio.lunabee.onesafe.migration.MigrationSafeData0
import studio.lunabee.onesafe.test.InitialTestState
import studio.lunabee.onesafe.test.OSHiltUnitTest
import studio.lunabee.onesafe.test.assertSuccess
import studio.lunabee.onesafe.test.firstSafeId
import javax.inject.Inject
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * Base of the migration step tests (Robolectric + Hilt). To test a new step:
 *  1. extend this class, annotate it with `@HiltAndroidTest` and `@Inject` the step;
 *  2. `val data = seedSafe(version = step.startVersion) { /* create what the step transforms */ }`;
 *  3. `runStep(step, data)`, then assert the step's own effect;
 *  4. register the step in the runner and bump [MigrationConstant.LastVersion]: `MigrationChainTest` covers the whole chain.
 * Version 0 data lives in [LegacyV0Seeder].
 */
abstract class MigrationStepTest : OSHiltUnitTest() {
    @get:Rule(order = 0)
    override val hiltRule: HiltAndroidRule = HiltAndroidRule(this)

    override val initialTestState: InitialTestState = InitialTestState.SignedOut

    @Inject lateinit var passwordHashEngine: PasswordHashEngine

    /**
     * Sign up a safe, let [populate] fill it while signed in, then lock it and set its stored [version].
     *
     * @return the migration input exactly as [studio.lunabee.onesafe.migration.utils.MigrationGetSafeCryptoUseCase] would build it
     */
    protected suspend fun seedSafe(
        version: Int,
        populate: suspend () -> Unit = {},
    ): MigrationSafeData0 {
        signup(testPassword.toCharArray())
        login().also { assertSuccess(it) }
        populate()
        logout()
        safeRepository.setSafeVersion(firstSafeId, version)
        return currentSafeData()
    }

    /** Migration input rebuilt from the safe as it is stored now. */
    protected suspend fun currentSafeData(): MigrationSafeData0 {
        val crypto = storedCrypto()
        return MigrationSafeData0(
            masterKey = passwordHashEngine.deriveKey(testPassword.toCharArray(), crypto.salt),
            version = assertNotNull(safeRepository.getSafeVersion(firstSafeId)),
            id = crypto.id,
            salt = crypto.salt,
            encTest = crypto.encTest,
            encIndexKey = crypto.encIndexKey.takeUnless { it.contentEquals(LegacyV0Seeder.PlaceholderKey) },
            encBubblesKey = crypto.encBubblesKey.takeUnless { it.contentEquals(LegacyV0Seeder.PlaceholderKey) },
            encItemEditionKey = crypto.encItemEditionKey.takeUnless { it.contentEquals(LegacyV0Seeder.PlaceholderKey) },
            biometricCryptoMaterial = crypto.biometricCryptoMaterial,
        )
    }

    protected suspend fun storedCrypto(): SafeCrypto = assertNotNull(safeRepository.getSafeCrypto(firstSafeId))

    protected suspend fun runStep(step: LBMigration<MigrationSafeData0>, data: MigrationSafeData0) {
        assertEquals(step.startVersion, data.version, "Safe is not seeded at the version the step starts from")
        step.migrate(data)
    }

    /** For steps with no effect of their own (deprecated ones): they must complete and leave the safe as it was. */
    protected suspend fun assertStepLeavesSafeUntouched(step: LBMigration<MigrationSafeData0>, data: MigrationSafeData0) {
        val cryptoBefore = storedCrypto()
        runStep(step, data)
        assertEquals(cryptoBefore, storedCrypto())
        assertEquals(data.version, safeRepository.getSafeVersion(firstSafeId))
    }

    /** Log in through the real runner and prove it ends on [MigrationConstant.LastVersion], then that a second login works. */
    protected suspend fun assertLoginMigratesToLastVersion(context: String = "") {
        loginAndAssertSuccess("$context first login")
        assertEquals(MigrationConstant.LastVersion, safeRepository.getSafeVersion(firstSafeId), "$context final version")
        logout()
        loginAndAssertSuccess("$context second login")
    }

    private suspend fun loginAndAssertSuccess(attempt: String) {
        val result = login()
        assertSuccess(result, "$attempt failed with ${(result as? LBResult.Failure)?.throwable}")
    }
}

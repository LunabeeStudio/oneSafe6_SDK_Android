# Safe migrations

Per-safe app data migrations run at login on Android (`oneSafe6_Android/app/migration/`). Engine = Lunabee library `studio.lunabee.migration:migration-core` (lunabee-library BOM, catalog `lbmigration`) since #585. Android only, iOS has no equivalent.

## Shape

- Version stored **per safe** (`SafeRepository.getSafeVersion` / `setSafeVersion`). Target = `MigrationConstant.LastVersion`. New safes created at `LastVersion` (`HardCodedDefaultSafeSettingsProvider`). Null version on signed-up install = 0 (pre-migration install).
- `LoginAndMigrateUseCase` (bound as `LoginUseCase`): resolve safe + master key (`MigrationGetSafeCryptoUseCase`, password or biometric cipher), `setLastPasswordVerification`, then `LBMigrationRunner.run(input, SafeMigrationVersionStore)` inside `masterKey.use {}`. Success → clear stray safe id, load safe, load master key, relink files. Failure → login fails, nothing loaded.
- Runner: one step per start version, version saved after each step, stops at first failure (next login resumes there). Stored version ≥ `LastVersion` → nothing runs, nothing written (test safes sit at `Int.MAX_VALUE`). No step for stored version → `LBMissingMigrationException`, mapped back to `OSMigrationError.Code.MISSING_MIGRATION`.
- Steps `migration/MigrationFromVxToVy`, Hilt `@Inject`, injected eagerly. Input = `MigrationSafeData0` (keys nullable, placeholder `[0]` read as null). v15+ steps extend `AppMigration15` adapter: typed `migrate(MigrationSafeData15)`, built with `input.as15()`. Steps throw on failure (`OSError.runCatching { }.getOrThrow()`).
- Input object shared by every step of one run. `MigrationFromV14ToV15` writes generated keys back into it (`encIndexKey`, `encBubblesKey`, `encItemEditionKey` are `var`), else `as15()` hits null at V15→16. `MigrationFromV0ToV1` writes the re-encrypted `encTest` back into it and into the safe row (var `encTest`), else V14→15 / V15→16 restore the V0 value.
- `globalmigration/` (`GlobalMigrationUseCase`) = app-wide, not per safe, separate from this engine.

## Add a step

1. `MigrationFromV<n>ToV<n+1>` in `migration/`, implement `LBMigration<MigrationSafeData0>` (or extend `AppMigration15`), throw on failure.
2. Inject it in `LoginAndMigrateUseCase`, append to runner list (comment ⚠️ there).
3. Bump `MigrationConstant.LastVersion`.
4. Step test in `src/test/.../migration/migration/`, unit test on `MigrationStepTest` (recipe in its KDoc); `MigrationChainTest` covers the whole chain, login-level cases in `LoginAndMigrateUseCaseTest` (Robolectric). Legacy Room/schema steps stay in `src/androidTest`.

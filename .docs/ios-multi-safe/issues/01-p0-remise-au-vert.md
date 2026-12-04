# P0 : Remise au vert et garde-fous (M)

Status: done

Source : [PRD.md](../PRD.md) (révision 2), §8 « Plan par phases ». Nommage, tâches et phases à jour : [PRD-rev3.md](../PRD-rev3.md), §4 « P0 », qui prévaut.

Dépendances : aucune.

**Objectif** : Android, KMP, l'app et AutoFill compilent, avec un comportement identique à `develop`.

**Gaps** : data-kmp-revert, data-branch-wip-compile, auth-branch-wip-fixes, ios-branch-swift-compile-break, ui-branch-legacy-callsites, feat-legacy-callsites, kmp-koin-bootstrap-settings (provisoire), ios-unit-test-infrastructure, data-test-harness (infra), auth-tests (infra), kmp-build-gates, kmp-reuse-boundary-adr, ui-analytics-logging (règle), rev-branch-misc-changes, rev-test-target-entitlements, rev-rollback-policy, rev-realm-sdk-lifecycle, a-doc-drift.

**Tâches**
1. **Revert KMP** : `git checkout develop -- oneSafe6_KMP/domain/src/commonMain/kotlin/studio/lunabee/onesafe/domain/model/safe/{SafeSettings,AppVisit}.kt`.
2. **Annuler le renommage `_LEGACY`** :
   - restaurer `Protocols/Repositories/SettingsRepository.swift`, `Repositories/Settings/SettingsRepositoryImpl.swift` et le contenu de `UseCases/UseCase+Settings.swift` depuis `develop` ;
   - supprimer `UseCases/LEGACY/UseCase+Settings_LEGACY.swift` ;
   - corriger `Repositories.swift` et `AppDelegate.swift:30/81`.

   **Aucun shim.** Les 61 appels et `SignInFeature` compilent de nouveau.
3. **Nettoyage** :
   - supprimer le brouillon `UseCase+Safe.migrateToMultiSafeStructureIfNeeded` et `observeCurrentSafe` ;
   - supprimer `oneSafe/Environments/SettingsEnvironment.swift` (il n'est pas recréé : P7.3 est retiré en révision 3) ;
   - dans `project.pbxproj`, **restaurer depuis `develop` le groupe `AC48959C29C4D021009B1AA4 /* Settings */` avec son enfant `AC48959A29C4D01C009B1AA4 /* SettingsRepositoryImpl.swift */`** (develop l.6555-6562), et supprimer uniquement les groupes et fichiers `LEGACY` ;
   - corriger l'en-tête de `RSafe.swift` ;
   - revenir sur `.swiftlint.yml` et sur l'en-tête de `oneSafeArchive.pb.swift` ;
   - garder `RSafe` dans `createDataConfiguration` avec `dataRealmVersion = 5` (branche uniquement, jamais publié), puisque le schéma final est la v6 de P2 ;
   - supprimer `keysRealmVersion`, `cryptoKeyLength` et `maximumKeysBytesSize`.
4. **Deux cibles de test** ajoutées aux Testables de `oneSafeDev.xcscheme`, toutes deux dépendantes de `CompileKMP` (`FRAMEWORK_SEARCH_PATHS = $(ONESAFE6_KMP_PATH)`) :
   - `oneSafeTests`, sans hôte, avec des fakes de protocole pour le keychain et le conteneur. **Tous les tests Realm y tournent**, sur un dossier temporaire ou un `inMemoryIdentifier` ;
   - `oneSafeHostedTests`, hébergée par `oneSafeDev`, **réservée au keychain réel** : aucun test n'y ouvre un Realm ni n'écrit sous `<app-group>/db`.

   Points d'injection :
   - une racine injectable pour `RealmManager` et `FileDirectoryManager`, **par un initialiseur `internal`, utilisé via `@testable import`** : le singleton public reste fixé sur l'app group ;
   - un protocole au-dessus de `KeychainManager`.

   Vérifier `scripts/opensource_cleanup.yml`.
5. **Gates** dans `oneSafe6_iOS/pull_request_template.md` :
   - `./gradlew :oneSafe6_KMP:domain:compileKotlinJvm :oneSafe6_KMP:shared:linkDebugFrameworkIosSimulatorArm64 detekt allTests` ;
   - `xcodebuild` sur `oneSafeDev`, `AutoFillCredentialProvider` et une configuration Release/Plus ;
   - SwiftLint ;
   - `xcodebuild test` ;
   - checklist « aucun effacement global / `…AllSafes` / aucune nouvelle base ».
6. **ADR `.docs/adr/0001-ios-multi-safe-storage-option-a.md`**. Il contient :
   - D1-D46 ;
   - le tableau §5 et la table des versions de schéma ;
   - la table de correspondance entre use cases Android et façade iOS ;
   - le modèle de menace (Realm data en clair, Spotlight, sauvegardes visibles) ;
   - les règles de logs ;
   - la politique de rollback (D34 : force-upgrade seul, pas de levier distant) ;
   - la compatibilité des archives ;
   - la règle « les Realms de test sont des instances des quatre configurations existantes » ;
   - l'exception de D43 (reset DEV seul à supprimer des fichiers).

   Corriger `tmp/KMP_MIGRATION_NOTES.md:31` et la KDoc de `RoomLocalDataSourceModule.ios.kt:125-128,199`. Mettre à jour `oneSafe6_iOS/CLAUDE.md`. Créer le PRD et les issues dans `.docs/ios-multi-safe/`.
7. ~~**Notion** : découper le ticket iOS « Multi coffre » en sous-tickets par phase.~~ **Abandonné** (voir Comments).
8. **Règle de logs** : aucun `safeId`, aucun nombre de coffres ni aucun ordre, que ce soit dans les logs KMP (Crashlytics) ou Swift. Remplacer le `print(error)` de `SignInView.swift:89`.

**Sortie** : gates verts, un premier test vert par cible, smoke test identique à `develop`. **Dépendances** : aucune.

## Comments

### 2026-09-29 — P0 implémenté, sortie bloquée par la toolchain

Non commité, sur `feature/ios/prepare-multi-safe`.

**Fait**
- **P0.1** : `SafeSettings.kt` et `AppVisit.kt` sont revenus à la version de `develop`, et `git diff develop -- oneSafe6_KMP` est vide.
- **P0.2** : le renommage `_LEGACY` est annulé, sans shim. `SettingsRepository`, `SettingsRepositoryImpl`, `UseCase+Settings` et `UseCase+Indexing` sont identiques à `develop`.
- **P0.3** :
  - `UseCase+Safe.swift` et `SettingsEnvironment.swift` sont supprimés, et l'en-tête de `oneSafeArchive.pb.swift` est restauré ;
  - l'en-tête de `RSafe.swift` est corrigé, et `keysRealmVersion`, `cryptoKeyLength` et `maximumKeysBytesSize` sont retirés ;
  - `RSafe` reste dans la configuration du Realm data (v5) ;
  - `project.pbxproj` ne diffère de `develop` que par les fichiers conservés et les cibles de test.
- **P0.4** :
  - deux cibles de test, `oneSafeTests` (sans hôte) et `oneSafeHostedTests` (hébergée par `oneSafeDev`, en `DebugDev` seulement) ;
  - les points d'injection `internal init(rootDirectoryUrl:)` sur `RealmManager` et `FileDirectoryManager` ;
  - `opensource_cleanup.yml` retire `oneSafeHostedTests`.
- **P0.5** : un groupe « 🚦 Gates » est ajouté au template de PR iOS.
- **P0.6** :
  - l'ADR `.docs/adr/0001-ios-multi-safe-storage-option-a.md` ;
  - la section *Tests* de `oneSafe6_iOS/CLAUDE.md` ;
  - la correction de `tmp/KMP_MIGRATION_NOTES.md:31` ;
  - le PRD et les issues.
- **P0.8** : le `print(error)` de `SignInView` est remplacé.

**Écarts assumés**
- La désactivation de `optional_data_string_conversion` dans `.swiftlint.yml` est **conservée** : du code déjà présent sur `develop` la déclenche 3 fois.
- Le gate `detekt allTests` ne s'applique que si `oneSafe6_KMP` est modifié.
- Le protocole au-dessus de `KeychainManager` est reporté à P1, son premier consommateur.
- La KDoc de `RoomLocalDataSourceModule.ios.kt` n'est pas touchée, pour que le diff KMP reste vide. Elle ira dans une PR KMP dédiée.
- La table de correspondance entre les use cases Android et la façade iOS est déplacée en P2.9.

**Bloquant (existe aussi sur `develop`)** : Xcode 27.0, seul installé, ne compile pas l'app. Trois points sont en cause :
- realm-core 20.1.4 : `s2polyline.cc` ne compile pas contre la nouvelle libc++ ;
- Nuke 10.11.2 : `ImagePipeline.swift:286` ;
- `oneSafe/Views/Path/Utils/BottomBarModifier.swift:46` : isolation `@MainActor`.

Résultats :
- Gradle (`compileKotlinJvm` + `linkDebugFrameworkIosSimulatorArm64`) est vert.
- SwiftLint : aucune erreur.
- L'intégrité du pbxproj est OK.
- Le patch Crashlytics se comporte comme sur `develop`.
- Dans un clone de vérification patché sur ces 3 points uniquement, le build est vert pour oneSafeDev, AutoFill et oneSafePlus DebugPlus, et les 3 tests passent (`TEST SUCCEEDED`).

**Décisions de Nicolas (2026-09-29)**
- Toolchain : on monte les dépendances (realm-swift, Nuke, et le correctif `@MainActor` de `BottomBarModifier`) sur une branche séparée partant de `develop`. Une fois ce correctif récupéré sur la branche, on relance les gates dans le vrai repo et on fait le smoke test contre `develop`.
- P0.7 est abandonné : rien n'est fait dans Notion.

### 2026-09-29 — P0 terminé

- **Toolchain** : la branche `fix/ios/xcode-27-build`, partie de `develop`, fait passer realm-swift de 20.0.4 à 20.0.5 (realm-core 20.1.5), remplace NukeUI 0.8.3 par Nuke 12.9.0 (produit NukeUI inclus) et ajoute `@MainActor` sur l'extension `NavigationStack` de `BottomBarModifier`. Les acknowledgements sont régénérés. Ces commits sont arrivés sur `feature/ios/prepare-multi-safe` par la PR #536 (branche `fix/ios/xcode-27-and-crash-fixes`, avec les correctifs CoreCrypto et AutoFill), fusionnée le 2026-10-01. Ils ne partent pas sur `develop` par une branche à part.
- **Gates dans le vrai repo sous Xcode 27** : Gradle est vert. Les builds oneSafeDev, AutoFillCredentialProvider et oneSafePlus DebugPlus passent. `xcodebuild test -scheme oneSafeDev` passe (3 tests sur 3). Le build ne laisse aucun fichier modifié, et les tests n'écrivent rien dans l'app group.
- **Reste hors P0** : le smoke test manuel contre `develop`.
- **Warnings connus** :
  - `SafeItemWithKey` n'est pas `Sendable` (nouveau warning Swift 6 lié à Nuke 12) ;
  - Xcode réécrira `originHash` dans `Package.resolved` à la prochaine ouverture du projet.

# P6 : Cycle de vie crypto, bascule et jalon E2E DEV (L)

Status: in-progress

Source : [PRD.md](../PRD.md) (révision 2), §8 « Plan par phases ». Nommage, tâches et phases à jour : [PRD-rev3.md](../PRD-rev3.md), §4 « P6 », qui prévaut.

Dépendances : P5.

**Gaps** : data-safe-creation-persistence, ui-onboarding-first-safe, ui-appstate-routing, auth-app-state-zero-safe-recovery, data-recovery-and-global-wipes, rev-recovery-gate (routage), auth-inapp-reauth-current-safe, ui-in-app-reauth-current-safe, auth-change-password-gating-biometry, data-change-password-atomicity, auth-change-password-per-safe, feat-change-password-cross-safe, a-legacy-stale, auth-archive-crypto-per-safe, auth-safe-crypto-record (retrait), auth-new-safe-creation (backend), auth-data-realm-preauth, a-realm-lifecycle-split (activation), feat-debug-tools (outil DEV).

**Tâches**
1. **`UseCase+SafeLifecycle.createSafe(password:activateBiometry:)`** :
   - refus si `bootstrapVersion < 1` ;
   - unicité contre tous les coffres ;
   - sels, token et `bmk` enveloppée ;
   - **une écriture dans le Realm data déjà ouvert** : décalage de l'ordre, insertion en 0, réglages par défaut avec la date de vérification à maintenant et `userDefaultsImported = true`, `AppVisit()`, déplacement du propriétaire biométrique si demandé ;
   - **pas d'ouverture** de session, ni de Realms de session.

   `OnboardingCongratulationViewModel` (l.32) l'utilise. `setupAuthentication` disparaît (`UseCase+Authentication.swift:81-108`). En cas d'échec, une alerte s'affiche et `onOnBoardingSuccess` n'est pas appelé.

   **Modèle de reprise** (CA1, audit Q8, adoptée par défaut (2026-10-05), objection possible) (ajoutée le 2026-10-05, révision 3.1) : la signature devient `createSafe(safeId:password:activateBiometry:)` ; l'id est tiré une fois par le view model, jamais affiché ni journalisé ; état explicite (repos, en cours, persisté, échec), un seul appel, bouton désactivé avec loader, jamais relancé une fois persisté ; sur échec, alerte puis « Réessayer » qui rappelle `createSafe` ; tout-ou-rien : `mk`/`smk` écrits avant l'écriture Realm et supprimés si elle échoue, un `RSafe` déjà présent avec cet id = succès. Touche l'onboarding dès R-A. Tests `SafeCreationTests` (TE2) : deux appels → un seul `RSafe`, aucune erreur ; échec Realm injecté → aucun `RSafe`, keychain inchangé, reprise réussie ; `createSafe` puis `authenticate` ouvre ce coffre, sel et token non nuls.
2. **Routage et récupération** (ex-P3.6).
   - `AppState.calculateState`, dans cet ordre :
     1. `.upgrade` ;
     2. `.bootstrapping` ;
     3. `.recovery` selon D17 (B1 a conclu garde #1133) ;
     4. `.locked`, **si au moins un `RSafe` existe, avant de tester `isFirstInstallDone`** (B1 peut avoir tourné dans AutoFill) ;
     5. `.onboarding` si `!isFirstInstallDone` ;
     6. zéro coffre avec `isFirstInstallDone` : `.onboarding` tant que `multiSafeUI` est fermé (R-A), `.locked` avec « + » ensuite (D18).
   - `hasCryptoStateOnDisk` → « au moins un `RSafe` complet, ou B1 en attente ».
   - `recoverByResettingAndSetup` → ouverture des Realms de session, `realm.deleteAll()` en place dans les 4 Realms, suppression de `mk`/`smk` et du propriétaire, puis `createSafe` (D17), puis `bootstrapVersion = 1`. Plus de `deleteDatabase`, ni de `KeychainManager.deleteAll`.
   - `RecoveryCoordinator` passe par `createSafe`.
   - **Realm data refusé de façon permanente** (MI5, audit Q15) : routage en `.recovery`. Rien n'est supprimé ni créé avant le choix de l'utilisateur ; la récupération confirmée supprime les noms illisibles et tout fichier de `db/` qu'aucun nom ne désigne, puis crée les noms manquants (ajoutée le 2026-10-05, révision 3.1 ; amendée le 2026-10-09, décision de Nicolas, DATA-REALM-REFUSED-DETAILS fermée).
   - **Ordre du reset de récupération** (FI1) : `closeSession()`, `realm.deleteAll()` Realm par Realm, puis blobs, icônes, vignettes, cache Nuke, Spotlight, `mk`/`smk`, puis `resetAppState()` (ajoutée le 2026-10-05, révision 3.1).
3. **Ré-authentification** :
   - `verifyCurrentSafePassword` : dérivation avec le `masterSalt` courant, comparaison en temps constant, sans effet de bord ;
   - `verifyCurrentSafeBiometry()` ;
   - ~~suppression de `SettingsViewModel.authenticateWithBiometry` (`SettingsViewModel.swift:46-48`)~~ : fait en P5, remplacé par `areBiometryCredentialsValid(prompt:)` ([ADR 0006](../../adr/0006-ios-file-de-session.md), point 5) ;
   - migration de `PasswordAuthenticationViewModel`, `ExportAuthenticationViewModel`, `PasswordVerificationViewModel` et `PasswordCreationViewModel`.
4. **Changement de mot de passe** (`UseCase+Crypto.swift:90-149`), appelé par `PasswordConfirmationViewModel.migrateData()` sous `UIApplication.shared.withBackgroundTask(name:onExpiration:_:)`, avec `UseCase.wipeMasterKeysNow()` à l'expiration (P1.1) :
   1. unicité contre les autres coffres, puis dérivations ;
   2. ré-encryption **des clés du coffre courant uniquement**, hors écriture ;
   3. **une écriture du Realm data**, qui vérifie que le `cryptoToken` et l'ensemble des ids de clés n'ont pas changé, puis écrit sels, token, `bmk` ré-enveloppée, date de vérification, `searchIndexNeedsRebuild = true`, les clés et, pour le #1, **`legacyStale = true`** ;
   4. suppression de `mslt`, `sislt` et `ct` après le commit (D46) ;
   5. chargement immédiat des nouvelles clés, par `replaceKeys(main:searchIndex:)` et sans passer par `wipeKeysNow()` ([ADR 0006](../../adr/0006-ios-file-de-session.md), point 4) ;
   6. une écriture search qui ré-encrypte les entrées et les recherches du coffre ;
   7. drapeau remis à false ;
   8. si le coffre est propriétaire, ré-enregistrement de `mk`/`smk` (suppression puis ajout). **Gardé** (audit Q17, adoptée par défaut (2026-10-05), objection possible) et écrit comme divergence sous D8 : Android désactive la biométrie du coffre après un changement de mot de passe (`ChangePasswordUseCase`, `biometricCryptoMaterial = null`) (amendée le 2026-10-05, révision 3.1).

   **Search refusé** (RC2) : la disponibilité de search est vérifiée **avant** l'écriture data, et le changement est refusé sans effet sinon ; l'étape `.appOnly` de reconstruction est sautée tant que search est refusé. Test (ajoutée le 2026-10-05, révision 3.1).

   Cette écriture unique supprime la cause de l'état de monorepo #413 (sels écrits sans la `bmk`), qu'iOS refuse désormais au login (parité Android #1183, décision de Nicolas du 2026-10-05) (ajoutée le 2026-10-05, révision 3.1).

   **Message d'unicité** (CA2, audit Q3 et Notion Q1) : **en attente** (PO / Loco, plan §5.2) ; seul point fixé : la description `Strings.MultiSafeOnBoarding.PasswordCreationScreen.message` n'est pas l'erreur, et R-A garde `samePasswordAsPrevious` ; recommandation (UNIQ-MSG, §5.2, en attente PO/Loco) : erreur `Strings.ChangePassword.Error.samePasswordAsOtherSafe` (amendée le 2026-10-05, révision 3.1, UNIQ-MSG) ; reste à décider le message pour le mot de passe du coffre courant (ajoutée le 2026-10-05, révision 3.1).

   Au login, si le drapeau est encore posé, on purge les lignes search du coffre **avant** d'exposer la recherche, puis `indexItems` en arrière-plan.
5. **Archives** (`UseCase+Archive.swift:252, 330-378, 473`) : sel, token et `bmk` du `RSafe` courant. Refus s'il n'y a pas de session. Format inchangé (D32).
6. **Retrait des accesseurs globaux** (`CryptoRepository.swift`, `CryptoRepositoryImpl`) : `getMasterSalt`, `getSearchIndexSalt`, `cryptoToken`, `getEncBubblesMasterKey`. Critère : un grep ne trouve plus aucun lecteur de `mslt`/`sislt`/`ct`/`bmk` en dehors de `UseCase+Migration`.
7. **Jalon E2E DEV** (après la bascule) : section DEV « multi-coffre » avec « créer un coffre caché (mot de passe) », qui appelle `createSafe`.
   - Scénario : A (onboarding) avec un item, un contact et une recherche ; B créé par le menu DEV ; login dans B, Home vide, création d'un item ; retour dans A, qui ne voit que ses données ; changement du mot de passe de B, puis A et B s'ouvrent toujours.
   - Fuites tolérées en DEV jusqu'à P8 : Spotlight, sauvegardes, brouillons, caches.
8. **PR de bascule #48** (dernière PR de P6, mergée seulement quand P6.1 à P6.6 et `.bootstrapping` sont prêts). Elle active :
   - la séquence de lancement de P3.1 (Realm data ouvert au lancement, B1, B2 inactif) ;
   - la lecture de la crypto dans `RSafe` ;
   - le remplacement de `isLoaded` par `databasesState` + `isSafeReady`, avec les gardes de publisher sur le `safeId` capturé ;
   - la réécriture des 4 appels de cycle de vie ;
   - le retrait du pont P2.7 ;
   - **BU2** : `UseCase.isBubblesAvailable()` = Realm bubbles chargé, non refusé **et** `isAppAuthenticated()`, puisque les Realms restent ouverts hors session ; les view models Bubbles revérifient après chaque `await` avant un appel KMP et ne déchiffrent rien hors session ; le test P3.0 « faux quand déchargé » devient « faux sans session, Realm ouvert » ; règle du pont KMP mise à jour dans `oneSafe6_iOS/CLAUDE.md`. Recette : « Créer une invitation » puis arrière-plan avec autolock immédiat → pas de crash (ajoutée le 2026-10-05, révision 3.1).

   Aucun build de la branche d'intégration ne contient de lecteur de crypto sur `RSafe` sans les écrivains correspondants.

**Sortie** :
- kill à chaque point du changement de mot de passe : le coffre s'ouvre ensuite avec l'ancien **ou** le nouveau mot de passe, et la recherche est reconstruite si besoin ;
- rejeu de B1 refusé ensuite ;
- une install neuve crée son `RSafe` ;
- zéro coffre avec `isFirstInstallDone` → onboarding ;
- un utilisateur migré, après purge simulée, n'est jamais routé vers `.recovery` ;
- l'E2E passe ;
- aucun accesseur global ne subsiste.

**Dépendances** : P5.

## Comments

### 2026-10-05 — Révision 3.1

- Ajouts (détail : [PRD-rev3.md](../PRD-rev3.md), révision 3.1, P6) : modèle de reprise de `createSafe` (CA1, audit Q8, adopté par défaut) et `SafeCreationTests` (TE2) ; routage MI5 (audit Q15) ; ordre du reset de récupération (FI1) ; RC2 ; BU2 dans #48 ; ré-enregistrement de `mk`/`smk` gardé comme divergence sous D8 (audit Q17) ; message d'unicité en attente (CA2).
- La décision `bmk` de Nicolas (parité Android, plus de régénération) rend P6.4 nécessaire pour que l'état de monorepo #413 ne se reproduise plus.

### 2026-10-06 — Repris de P3 : lancement, `.bootstrapping`, AutoFill et obligations de #48

- **Repris de P3** :
  - la séquence de lancement de `UseCase+Migration` (tâche 1) ;
  - l'état `.bootstrapping` avec « Réessayer », MI5 et UX4 (tâche 2) ;
  - l'écran AutoFill « Ouvrez oneSafe pour terminer la mise à jour » (tâche 7).

  B1 et B2 existent déjà et rendent leur résultat (`LegacySafeMigrationResult`, `Bool`) ; l'attribution des sauvegardes existe aussi, sans résultat (ADR §15.5).
- **Obligations pour #48**, consignées dans l'ADR (§15.5) :
  - brancher B1 au lancement dans #48, pas avant : tant que l'onboarding et le sign-in écrivent la crypto legacy, B1 ne doit pas tourner au lancement (point 4) ;
  - dans le reset, réécrire `RMigrationState` en `bootstrapVersion = 1` et `legacyStale = true` juste après `deleteAll()`, avec l'ordre FI1 (point 7) ;
  - savoir qu'un Realm refusé n'est pas vidé par le reset en place (point 7).

### 2026-10-07 — Repris de P5 : obligations de #48

Liste issue de la revue de fin de P5 ([issue 06](06-p5-session-authentification.md), lot 9). #48 :
- bascule les points d'entrée vers leur version `RSafe` : `authenticate(password:)` → `authenticateOnSafes(password:)`, `authenticateWithBiometry(prompt:)` → `authenticateWithBiometryOnSafes(prompt:)`, `autoLogin()` → `autoLoginOnLastSafe()`, `activateBiometry(password:)` et `deactivateBiometry()` → `activateBiometryOnSafe(password:)` et `deactivateBiometryOnSafe()`. Les nouveaux points d'entrée lisent le compteur de déconnexions avant de dériver leurs clés, comme ceux de P5 ;
- fait suivre au propriétaire du coffre de la session `isBiometryActivated()`, `isBiometrySignInAvailable()` et `observeIsBiometryActivated()`, qui gardent leurs corps legacy jusque-là ;
- retire `openLegacySession` et `unloadDatabases()` de `logout()` (ADR 0001 §15.4, point 4). L'attente des opérations en file avant les lectures `RSafe` des chemins de login peut alors partir ;
- efface le propriétaire biométrique au lancement **après** `openDataDatabaseIfNeeded()` : `clearKeychainLeftoversIfNeeded()` tourne avant l'ouverture du Realm data, et son `updateBiometryOwner(id: nil)` échoue alors sans bruit. Test : biométrie indisponible au lancement → aucun propriétaire.

### 2026-10-08 — Repris de la sortie de P1

Constats de la recette ciblée de P1 ([issue 02](02-p1-durcissement-mono-coffre.md), entrée du 2026-10-08) :
- après l'onboarding, `OnboardingCoordinator` passe en `.locked(comeFromOnboarding: true)` alors que `setupAuthentication` a ouvert la session : clés chargées derrière le sign-in « log in for the first time ». Un passage en arrière-plan y fait persist + `logout`, et le retour un autologin, toujours derrière le sign-in. À trancher quand `createSafe` réécrit l'onboarding : fermer la session avant ce sign-in, ou passer directement en `.unlocked` ;
- les surcharges internes `authenticate(password:isAutoFill:)` et `authenticateWithBiometry(prompt:isAutoFill:)`, couture de test de `LegacyAuthenticationTests`, suivent les points d'entrée `RSafe` à la bascule #48 (avec leurs tests AutoFill : `bmk` indéchiffrable, rien de régénéré ni de touché).

*(Point 1 réglé le 2026-10-08 : la session est fermée à la fin de l'onboarding, voir l'issue 02. À revoir quand `createSafe` remplacera `setupAuthentication`.)*

### 2026-10-08 — Découpage en lots (validé par Nicolas)

Même méthode qu'en P5 : chaque lot a ses tests ciblés et son commit ; la suite complète et les builds AutoFill et `oneSafePlus` tournent en fin de phase. Tant que #48 n'est pas mergée, le login lit la crypto legacy : les lots 1 à 4 ajoutent les versions `RSafe` **à côté** du legacy, sans appelant dans l'app, et le lot 6 les branche.

1. **`createSafe(safeId:password:activateBiometry:)`** et **`isPasswordAlreadyUsed(_:)`** (`UseCase+Safe.swift`) : refus avant B1, unicité, tout-ou-rien et rejouable, biométrie et propriétaire, aucune session ; `save(newSafe:)` insère en 0 (parité Android). Tests `SafeCreationTests` (CA1, TE2).
2. **Ré-authentification** sur le coffre courant (`areCredentialsValid`), et migration de `PasswordAuthenticationViewModel`, `ExportAuthenticationViewModel`, `PasswordVerificationViewModel` et `PasswordCreationViewModel`.
3. **Changement de mot de passe** : unicité contre les autres coffres, une seule écriture data, refus si search est refusé (RC2), `replaceKeys`, reconstruction de l'index (`searchIndexNeedsRebuild`), `isSearchIndexReady()` côté AutoFill, biométrie réenregistrée.
4. **Archives** : sel, token et `bmk` du `RSafe` courant, refus sans session.
5. **Routage et récupération** : ordre de `calculateState`, `hasCryptoStateOnDisk()` sur `RSafe`, reset FI1 avec `RMigrationState` réécrit, Realm data refusé → `.recovery` (MI5), `.bootstrapping` avec « Réessayer », écran AutoFill « Ouvrez oneSafe », garde du wipe de réinstallation (test laissé par P1).
6. **Bascule #48** : séquence de lancement (B1), entrées sur `RSafe` (mot de passe, biométrie, autologin, biométrie dans les réglages), onboarding et récupération via `createSafe` avec l'état « Réessayer » sur Félicitations (CA1) et la fin de session de l'onboarding (constat de P1), `isBubblesAvailable()` lié à la session (BU2), retrait d'`openLegacySession`, du pont P2.7 et des surcharges `isAutoFill:` de la couture de P1.
7. **Retrait des accesseurs globaux** de `CryptoRepository` (critère : aucun lecteur de `mslt`/`sislt`/`ct`/`bmk` hors `MigrationRepositoryImpl`).
8. **Jalon E2E DEV** : « créer un coffre caché » dans le menu Debug, puis le scénario A/B de la sortie.

### 2026-10-08 — Lot 1 : `createSafe` et `isPasswordAlreadyUsed`

- **`UseCase+Safe.swift`** (nouveau) :
  - `createSafe(safeId:password:activateBiometry:)` ouvre le Realm data si besoin et refuse avant B1 (`bootstrapVersion < 1` → `AppError.storageLegacySafeNotBootstrapped`). Un `RSafe` qui existe déjà avec cet id (casse ignorée) vaut succès, sans revérifier l'unicité. L'unicité est vérifiée contre les autres coffres (`AppError.cryptoPasswordAlreadyUsed`). Puis sels, token UUID, `bmk` tirée et enveloppée par la clé maître, réglages `SafeSettings.defaultValue(now:)` (date de vérification à maintenant, `userDefaultsImported = true`), `version = lastSafeVersion`, et **une écriture** `save(newSafe:)`. Avec biométrie, `mk`/`smk` sont supprimés puis écrits avant l'écriture Realm, et le propriétaire est déplacé dans cette écriture ; si une étape échoue, `clearBiometry()` (même règle que P5.4). Sans biométrie, le keychain n'est pas touché. Aucune session : ni `loadSafe`, ni clés chargées. Les clés dérivées sont effacées en sortie.
  - `isPasswordAlreadyUsed(_:)` : une dérivation par `RSafe`, dans l'ordre d'`openingOrder`, sans effet de bord. Il ignore les coffres en `pendingDeletion` ou à la crypto incomplète, comme le login.
  - La boucle du login par mot de passe (`findSafe`) et l'unicité partagent maintenant `matchingSafe(password:)`, qui rend `nil` au lieu de lever.
- **`save(newSafe:)` insère en 0** et décale les autres coffres dans la même écriture (parité Android `SafeDao.insert`, PRD-rev3 P6.1). L'ADR 0001 §15.4, point 7 (« ajouté à la fin », choix par défaut de P2) est amendé. Les tests qui supposaient l'ajout en fin ont été adaptés : `SafeRepositoryTests`, et dans `SessionTests` l'ordre du login, le coffre ouvert qui passe en tête et la boucle D17 avec des coffres corrompus, de nouveau placés devant le coffre valide.
- **Erreurs** : `storageLegacySafeNotBootstrapped` et `cryptoPasswordAlreadyUsed` affichent le message par défaut. Le message d'unicité attend UNIQ-MSG (§5.2).
- **Tests** : `SafeCreationTests` (11 tests) couvre TE2 et CA1 : création puis login, sels, token et `bmk` non vides, réglages, aucune session ; deux créations avec le même id (et en majuscules) → un seul `RSafe` ; refus avant B1 ; refus avec le mot de passe d'un autre coffre ; nouveau coffre en tête ; biométrie demandée → propriétaire déplacé et login biométrique sur le nouveau coffre ; sans biométrie → propriétaire et keychain inchangés ; échec de l'écriture Realm avec biométrie → aucun `RSafe` ni `mk`/`smk`, reprise réussie ; échec de l'écriture Realm sans biométrie → propriétaire et keychain inchangés, reprise réussie (couture `SaveFailingSafeRepository`) ; échec de l'écriture de `smk` → aucun `RSafe`, ancien propriétaire effacé. Côté banc : `MigrationRepositoryImpl` y est enregistré, plus `markLegacySafeBootstrapped()` et le crochet `onSearchIndexMasterKeySave` du faux keychain.
- **Revue adversariale** (4 angles, un vérificateur par angle) :
  - Confirmés et corrigés : trois tests qui ne prouvaient plus rien avec l'insertion en 0 (boucle D17, coffre ouvert mis en tête, cas TE2 sans biométrie absent).
  - Réfutés, mais à garder en tête :
    - deux `createSafe` concurrents avec le même id peuvent se gêner (le perdant lève et retire la biométrie du gagnant). Le spec met l'appel unique dans le view model : **lot 6**, état « en cours » et bouton désactivé (CA1) ;
    - la récupération doit écrire `bootstrapVersion = 1` juste après le `deleteAll()` et **avant** `createSafe`, sinon la garde de B1 la bloque : **lot 5**, déjà dans les obligations de #48 (entrée du 2026-10-06) ;
    - « Replay B1 » (menu DEV) réécrit le coffre migré en `openingOrder` 0 sans décaler les autres : à revoir au **lot 8**, quand le menu DEV créera des coffres.

### 2026-10-08 — Lot 2 : ré-authentification sur le coffre courant

- **`UseCase.areCredentialsValidOnSafe(_:)`** (`UseCase+Crypto.swift`, interne jusqu'à #48, où il remplace `areCredentialsValid(_:)`) : dérivation avec le `masterSalt` du `RSafe` de la session, comparée à la clé maître chargée. Sans session, `storageSafeNotLoaded`. Aucune écriture : ni date de vérification, ni ordre d'ouverture. Comme le legacy, il suspend l'autolock pendant la vérification et garde la pause de 0,1 s de `CoreCrypto`.
- **Comparaison en temps constant** : `CoreCrypto.isLoadedMasterKey(_:)` et `areCredentialsValid(_:salt:)` passent par `KeysState.isMainKey(_:)`, qui compare des `SymmetricKey` CryptoKit (`safeCompare`) et non plus des `Data` avec `==`. Les chemins existants qui s'en servent suivent : contrôle « session déjà ouverte » d'`openSession`, `activateBiometryOnSafe` et `areBiometryCredentialsValid`.
- `requireCurrentSafe()` passe de `UseCase+Biometry.swift` (privé) à `UseCase+Session.swift` (interne), à côté de `requireCurrentSafeId()`.
- **Repoussé au lot 6** : la bascule des appelants (`PasswordAuthenticationViewModel`, `ExportAuthenticationViewModel`, `PasswordVerificationViewModel`, `PasswordCreationViewModel`) et l'écriture explicite de la date de vérification par `PasswordVerificationViewModel`. Avant #48, la session s'ouvre encore par le chemin legacy, et le coffre migré n'a sa crypto dans `RSafe` qu'une fois B1 branché au lancement.
- **Tests** : `CurrentSafeCredentialsTests` (bon mot de passe, aucune écriture ni autolock bloqué ; mot de passe d'un autre coffre refusé ; mauvais mot de passe ; refus sans session) ; `CoreCryptoKeysTests` (seule la clé chargée est reconnue, y compris tronquée ou sans clé chargée ; vérification par sel).

### 2026-10-08 — Lot 3 : changement de mot de passe sur `RSafe`

- **`UseCase.changePasswordOnSafe(newPassword:)`** (`UseCase+Crypto.swift`, interne jusqu'à #48, où il remplace `changePassword(newPassword:)`). Dans l'ordre :
  1. session requise ; unicité contre les **autres** coffres (`cryptoPasswordAlreadyUsed`). Le refus du mot de passe actuel reste au view model (`samePasswordAsPrevious`) ;
  2. **RC2** : Realm search non chargé ou refusé → refus avant toute écriture (`storageNoDatabaseConfigurationLoaded`) ;
  3. nouveaux sels et clés ; ré-encryption hors écriture des clés d'items et de la `bmk` (nouvelle clé maître), et des lignes search (nouvelle clé d'index), sauf si l'index est déjà marqué à reconstruire : ses lignes ne sont alors pas touchées et le drapeau reste posé ;
  4. **une écriture data** (`SafeRepository.updateCrypto(id:ifCryptoTokenIs:…:passwordVerificationDate:) -> Bool`). Elle vérifie que le token et l'ensemble des ids de clés n'ont pas bougé, sinon `storageConcurrentCryptoChange` sans rien écrire. Elle écrit sels, token, `bmk`, clés, date de vérification et `searchIndexNeedsRebuild = true`, et pour #1 `legacyStale = true` (D46, `RMigrationState` créé s'il manque) ;
  5. pour #1, suppression de `mslt`, `sislt` et `ct` après le commit (D46). Les trois fonctions de suppression de `CryptoRepository` et `FileDirectoryManager.deleteCryptoToken()` sortent du `#if DEV`, faute de quoi les builds de production et Plus ne compilaient plus (constat de la revue) ;
  6. `replaceKeys(main:searchIndex:)` (ADR 0006, point 4) ;
  7. écriture des lignes search ré-encryptées, puis remise à faux du drapeau **à condition que le sel d'index soit encore le nouveau**. Un échec est journalisé sans être levé : le mot de passe est changé, l'index sera reconstruit au prochain login ;
  8. si le coffre est propriétaire biométrique, `mk`/`smk` sont réenregistrés (divergence voulue face à Android, BIOMETRY-PASSWORD-CHANGE). En cas d'échec, `clearBiometry()` : le nouveau mot de passe reste valable et la biométrie retombe sur le mot de passe.
- **Recherche** :
  - `isSearchIndexReady()` est faux tant que `RSafe(courant).searchIndexNeedsRebuild` ; `search(_:)` rend `[]` sans rien déchiffrer dans ce cas. AutoFill testait déjà `isSearchIndexReady()` (P1.10) : il retombe sur la liste sans suggestions (D44) sans autre changement. Dans l'app, `SearchEnvironment` affiche la carte « indisponible » pendant la reconstruction, qui ne suit qu'un changement de mot de passe interrompu ; à revoir en P7 si le PO le souhaite.
  - **Reconstruction** (`rebuildSearchIndexIfNeeded(safeId:)`, `UseCase+Indexing.swift`), lancée par les étapes d'après session dans l'app seulement (`runSafeMigrationStepsAfterSession`, étape d'ordre des messages extraite dans `runOrderMessagesStep` sans changement de comportement). Elle purge les lignes d'index et les recherches récentes du coffre, puis réindexe tous ses items. Un item illisible est sauté (log sans id). Elle s'arrête si la session change ou si la tâche est annulée. Le drapeau n'est remis à faux que si le sel d'index n'a pas changé (`updateSearchIndexNeedsRebuild(_:id:ifSearchIndexSaltIs:) -> Bool`) : une reconstruction qui chevauche un changement de mot de passe laisse le drapeau posé, et le login suivant recommence avec une seule clé (constat de la revue). AutoFill ne lit, n'écrit, ne purge ni ne reconstruit rien (D42) ; un Realm search refusé ne déclenche aucune reconstruction (RC2).
- **Tests** : `SafePasswordChangeTests` (19 tests) : nouveau mot de passe, ancien refusé, clés d'items et `bmk` toujours lisibles, date ; lignes search ré-encryptées ; mot de passe d'un autre coffre refusé ; RC2 au changement et au login ; session requise ; #1 marqué `legacyStale` et ses fichiers supprimés, sources legacy gardées pour un autre coffre ; propriétaire biométrique réenregistré puis login biométrique, non-propriétaire inchangé, échec de réenregistrement → biométrie effacée et nouveau mot de passe valable ; index marqué non ré-encrypté ; recherche indisponible tant que le drapeau est posé ; reconstruction depuis des items réels (`search` retrouve l'item), item illisible sauté, reconstruction avec la nouvelle clé après un changement, AutoFill (étapes et login) sans effet sur l'index. `SafeRepositoryTests` : écriture unique, refus d'un token ou d'un ensemble de clés changé, clé d'un autre coffre, `legacyStale` (créé ou mis à jour sans toucher au reste), drapeau conditionné au sel.
- **Revue adversariale** (4 angles, un vérificateur par angle) :
  - confirmés et corrigés : build de production et Plus cassé par les fonctions DEV (haute) ; drapeau remis à faux par une reconstruction qui chevauche un changement (trouvé par trois angles) ; reconstruction abandonnée sur un item illisible ; tests de reconstruction sans item, cas RC2 au login et login AutoFill absents ;
  - réfutés : `bmk` nulle encore dans le keychain legacy (inatteignable : `openBubblesMasterKey` la range dans `RSafe` à l'ouverture) ; biométrie non réenregistrée si `replaceKeys` échoue après le commit (ordre conforme au spec ; seulement si la session a été fermée entre-temps, et le login suivant se fait avec le nouveau mot de passe) ; pas de test UseCase du conflit de token (le refus est couvert au niveau du dépôt, et la garde précède toute suppression ou chargement de clé) ; date de vérification non prouvée par le test UseCase (prouvée au niveau du dépôt).
- **Pour le lot 6** : le view model appellera `changePasswordOnSafe` sous `withBackgroundTask`, avec `wipeMasterKeysNow()` à l'expiration. Le changement ne passe pas par la file de session : une déconnexion pendant le changement le fait échouer à `replaceKeys` après le commit, et le login suivant se fait avec le nouveau mot de passe.

### 2026-10-08 — Lot 4 : archives sur le `RSafe` courant

- **`UseCase.getArchivableDataOnSafe()`** et **`UseCase.backupOnSafe(exportData:kind:password:progressProvider:)`** (`UseCase+Archive.swift`, internes jusqu'à #48, où ils remplacent `getArchivableData()` et `backup(…)`) :
  - la `bmk` exportée vient du `RSafe` de la session (`cryptoNoBubblesMasterKey` si elle manque, comme le keychain legacy), y compris quand le Realm bubbles est refusé ;
  - le sel et le token de l'archive viennent aussi du `RSafe` : tels quels pour un export avec le mot de passe du coffre, token déchiffré par la clé chargée et ré-encrypté pour un partage avec un mot de passe. Format inchangé.
- **Refus** :
  - sans session : `storageSafeNotLoaded` ;
  - si la session a changé de coffre entre la lecture des données et l'archive : `storageSafeNotLoaded`. `ExportData` porte maintenant le `safeId` du coffre lu (renseigné par `getSharableData` et `getArchivableData`), et `backupOnSafe` exige que la session soit sur ce coffre. Sinon, une archive faite après un verrouillage et un login dans B mélangerait les clés de A et le sel de B, illisible sans erreur visible (leçon de monorepo #66) ;
  - si la crypto du coffre a changé entre les deux appels (changement de mot de passe) : `storageConcurrentCryptoChange`. La `bmk` lue avec les données est comparée à celle du `RSafe` relu : `updateCrypto` la ré-encrypte toujours avec un nonce neuf, et rien d'autre ne réécrit une `bmk` non nulle. Le partage n'en a pas besoin : avec un mot de passe, le déchiffrement des clés et du token par la clé chargée échoue déjà (constat de la revue).
- Les fonctions privées prennent la crypto en paramètre : `getArchivableData(safeId:encBubblesMasterKey:)`, `getBubblesDataForExport(safeId:encBubblesMasterKey:)`, `archive(…safe:…)` (`nil` = lectures legacy). Les fonctions publiques passent toujours la crypto legacy, sans changement de comportement avant #48. Seul changement : la `bmk` legacy est lue avant les données, et non plus après.
- **Tests** : `SafeArchiveExportTests` (6 tests), avec des leurres legacy (sel et token d'un autre coffre, `bmk` du keychain) pour qu'une lecture legacy prioritaire échoue :
  - aller-retour réel export → `extractArchiveData` → `analyzeArchiveDataToImport` : l'archive du coffre courant s'ouvre avec son mot de passe et pas avec celui d'un autre coffre, et porte le token et la `bmk` du `RSafe` ;
  - partage : le token du coffre voyage sous le mot de passe de partage ;
  - refus sans session, après un login dans un autre coffre, et après un changement de mot de passe ;
  - `bmk` du `RSafe` gardée quand le Realm bubbles est refusé.

  `ArchiveImportTests` : l'export legacy lit toujours la `bmk` du keychain et renseigne le `safeId`.
- **Mutations** : 9 mutations, chacune détectée par au moins un test : garde de session, garde de `bmk`, sel, token et `bmk` lus dans le legacy, et lectures legacy prioritaires sur le `RSafe`.
- **Revue adversariale** (4 angles, un vérificateur par angle) :
  - confirmés et corrigés : changement de mot de passe entre les deux appels (garde sur la `bmk`, défense en profondeur : inatteignable par l'export manuel, qui est modal, mais atteignable par la sauvegarde auto entre #48 et P7.6) ; tests passant avec des sources legacy vides (leurres ajoutés) ;
  - réfutés pour ce lot, mais à garder en tête :
    - `archive()` écrit dans un dossier temporaire fixe (`NSTemporaryDirectory()/archive`), sans exclusion mutuelle : deux archives simultanées (sauvegarde auto de A qui continue après le verrouillage, export de B) peuvent se mélanger, et le `clearArchiveExportFiles()` d'un chemin d'erreur peut effacer une archive en cours. Existe déjà en mono-coffre (sauvegarde auto au login et export manuel). **Pour P7.6** : archive en vol unique, ou un dossier par export ;
    - une déconnexion suivie d'un re-login sur le même coffre pendant `getArchivableDataOnSafe` fait perdre les conversations Bubbles (le `try?` de la conversion de clé, code existant) sans faire échouer l'export. **Pour P7.6** : capter le compteur de déconnexions dans `ExportData` et le revérifier dans `backupOnSafe` ;
    - `backup()` public n'a pas de test (aucun avant ce lot ; le passage de `safe: nil` garde les expressions legacy à l'identique).
- **Pour le lot 6** : #48 remplace les corps de `getArchivableData()` et `backup(…)` publics par les versions `RSafe`. Cela inclut la sauvegarde auto d'`OneSafeAppViewModel.startAutoBackup()` jusqu'à P7.6. Le lot 7 retire ensuite le `nil` d'`archive(…safe:…)`.

### 2026-10-09 — Lot 5, première partie : garde du wipe de réinstallation

- **Test laissé par P1** (P1.3) : `ReinstallWipeTests` (7 tests) sur `clearKeychainDataOnFirstInstallIfNeeded()`. Le keychain est vidé à une réinstallation sans données, y compris avec un dossier `db/` vide. Il est gardé quand la première installation est faite, quand `mslt` seul, `ct` seul ou un Realm est présent, et quand `db/` est illisible : l'erreur est levée, et `AppDelegate` la journalise.
- Pour le tester : `AppRepositoryImpl` reçoit `FileDirectoryManager`, `RealmManager` et `KeychainManaging` par son init ; l'init de production passe toujours les singletons. `KeychainManaging` gagne `deleteAll()`, déjà public sur `KeychainManager`. Le banc UseCases passe ses instances : `clearKeychain()` n'y touche plus le vrai keychain du simulateur.
- **Constat en écrivant le test** : `UserDefaultsManager.init(userDefaults:)` ne rebranchait sur la suite injectée que `safeMessagesOrderMigrated` et `isMultiSafeUIDebugEnabled`. Les autres propriétés restent sur la suite partagée « Storage ». Un test qui appelait `updateIsFirstInstallDone(true)` l'écrivait donc dans la suite du processus de test du simulateur, et les tests suivants le voyaient. `isFirstInstallDone` et `firstInstallDoneDate` sont rebranchées comme les deux autres. En production, la suite injectée est la suite partagée, donc rien ne change. Les clés écrites par le premier essai ont été supprimées du simulateur jetable « oneSafe P1 Recette A » (processus `xctest` seulement). Les autres propriétés restent sur la suite partagée : à rebrancher quand un test en aura besoin.
- **Mutations** : 4 mutations, chacune détectée (garde de première installation retirée, garde des données retirée, wipe sur dossier illisible, fichiers de crypto ignorés). Suite complète : 414 tests unitaires et 13 hébergés. Builds `oneSafe`, `oneSafePlus` et AutoFill réussis.

### 2026-10-09 — Lot 5, deuxième partie : récupération sur `RSafe`

- **`UseCase.recoverByResettingAndSetupOnSafe(password:)`** (`UseCase+Authentication.swift`, interne jusqu'à #48, où elle remplace `recoverByResettingAndSetup(password:)`). Ordre FI1 :
  1. `closeSession()` ;
  2. ouverture du Realm data. S'il est refusé (orphelin, `dbn` illisible), l'erreur est levée avant tout effacement, et l'orphelin n'est jamais touché (MI5). Créer un Realm data à côté de lui attend DATA-REALM-REFUSED-DETAILS (remplacé le 2026-10-09 : la récupération supprime les fichiers refusés, voir plus bas) ;
  3. **refus si un `RSafe` existe**, même à la crypto corrompue (`storageRecoveryWithExistingSafe`, D17 : un coffre corrompu n'est jamais supprimé automatiquement). `hasSafe()` compte toutes les lignes `RSafe` : le futur helper de routage « au moins un `RSafe` complet » ne doit pas servir de garde ici ;
  4. ouverture des Realms de session, `deleteAll()` en place dans les Realms chargés. Un Realm de session refusé n'est pas vidé (ADR §15.5, point 7) ;
  5. `RMigrationState` réécrit juste après : `bootstrapVersion = 1`, `legacyStale = true`. Sans ça, `createSafe` serait refusé, et B1 reconstruirait #1 depuis les sources legacy ;
  6. blobs (`filesStorage/`), icônes, Spotlight (un échec est journalisé, sans lever), `mk`/`smk`. Le propriétaire biométrique disparaît avec les `RSafe`. Plus de `KeychainManager.deleteAll` ni de `deleteDatabase` ;
  7. `createSafe` avec un id tiré dans UseCases, sans biométrie, puis `isFirstInstallDone = true`.

  Les vignettes, le cache Nuke et `resetAppState()` restent côté app : le view model les enchaîne au lot 6.
- **Reprise** : un échec de `createSafe` laisse zéro `RSafe` et `bootstrapVersion = 1`. Un nouvel appel refait le wipe, puis crée le coffre.
- **Tests** : `SafeRecoveryTests` (5 tests) :
  - restes dans les quatre Realms (item, entrée d'index, contact, item d'import), blobs, icône, `mk`/`smk`, Realms déchargés → un seul `RSafe` sans propriétaire biométrique, tout le reste vide, `RMigrationState` à `1` / `legacyStale`, `isFirstInstallDone`, aucune session, puis login réussi ;
  - refus avec un coffre valide, puis avec un coffre au token vide : rien n'est touché (Realms, blobs, icônes, keychain, `RMigrationState`, `isFirstInstallDone`) ;
  - Realm data orphelin : `storageOrphanRealmFile`, blobs, icônes et keychain gardés. La comparaison octet pour octet des fichiers de `db/` ne comparait rien (corrigée le 2026-10-09, voir plus bas) ;
  - échec injecté de `createSafe`, puis reprise réussie.
- **Revue adversariale** (3 angles, un vérificateur par angle) :
  - confirmés et corrigés : garde non testée sur un coffre corrompu ; Realms bubbles et import non semés (une ouverture limitée à search passait) ; icônes et `RMigrationState` non vérifiés dans les refus ; log de l'erreur entière au lieu du domaine et du code ;
  - réfutés pour ce lot, mais à trancher avec la suite du lot 5 :
    - un Realm de session orphelin (`srch` ou `bbls` manquant, fichier présent) n'est pas vidé, et reste refusé pour le nouveau coffre : la recherche ou Bubbles sont indisponibles sans issue, puisqu'une nouvelle récupération est refusée. À trancher avec DATA-REALM-REFUSED-DETAILS ;
    - un échec entre la réécriture de `RMigrationState` et `createSafe`, suivi d'un relancement, ne route plus vers `.recovery` (`bootstrapVersion = 1`). L'onboarding crée alors un coffre sans finir l'effacement : icônes, et `mk`/`smk` si leur suppression a échoué. L'ordre suit l'ADR §15.5, point 7. Au lot 6, on peut router « `bootstrapVersion ≥ 1`, aucun `RSafe`, restes présents » vers la récupération ;
    - `deleteAllFileDataFromStorage()` avale ses erreurs (`try?` existant de `FileDirectoryManager.deleteAllFilesFromStorage()`).
- **Mutations** : 9 mutations, chacune détectée : garde retirée, garde limitée aux coffres complets, Realms d'AutoFill seulement, `RMigrationState` non réécrit, `legacyStale` non posé, icônes, blobs ou `mk`/`smk` non effacés, icônes effacées avant la garde. Suite complète : 419 tests unitaires et 13 hébergés. Builds `oneSafe`, `oneSafePlus` et AutoFill réussis.
- **Reste du lot 5**, à faire avec Nicolas parce qu'il demande des décisions ou dépend de #48 :
  - ordre de `calculateState` et `hasCryptoStateOnDisk()` sur `RSafe` (« au moins un `RSafe` complet, ou B1 en attente ») : ils n'ont de sens qu'avec la séquence de lancement de #48 ;
  - routage MI5 vers `.recovery` et DATA-REALM-REFUSED-DETAILS : création d'un Realm data à côté de l'orphelin, cas du `dbn` illisible, texte de l'écran, et sort d'un Realm de session orphelin (constat de la revue ci-dessus) ;
  - `.bootstrapping` avec « Réessayer » et écran AutoFill « Ouvrez oneSafe » : écrans et textes (Loco R-A en P7.9).

### 2026-10-09 — Décisions de Nicolas sur la récupération

- **Récupération interrompue puis relancement : accepté, documenté.** Si la récupération échoue entre la réécriture de `RMigrationState` et `createSafe`, puis que l'app est relancée, elle part en onboarding sans finir l'effacement. Cela n'arrive que sur une erreur d'entrée-sortie (suppression des icônes ou des clés biométriques). Les restes sont des icônes chiffrées par des clés déjà effacées, et peut-être `mk`/`smk`, sans effet après #48 puisque aucun coffre n'est propriétaire biométrique. Le routage du lot 6 ne prévoit donc pas de cas « restes présents ».
- **Realm refusé à la récupération : suppression.** Question de Nicolas : « nouveau nom à côté » empilerait-il des fichiers impossibles à nettoyer ? L'analyse (code et doc, vérification adversariale) a établi :
  - l'orphelin ne serait plus jamais relu. On garderait un jeu de fichiers par Realm refusé et par incident (une restauration partielle), soit au plus 4, à la taille de l'ancien Realm (pas de compactage sous 500 Mo), pour toujours. L'utilisateur ne le voit pas, aucun code ne le supprime, seule la suppression de l'app l'efface, et il part dans les sauvegardes ;
  - dans le cas principal (H1, données d'avant #48), `mslt` est perdu avec `dbn` et l'orphelin est indéchiffrable. Des données d'après #48 seraient lisibles avec le mot de passe, mais rien ne les relirait, et la récupération efface déjà les pièces jointes, les icônes et Bubbles ;
  - l'orphelin garde des données chiffrées avec l'ancien mot de passe, et ses métadonnées en clair révèlent le nombre de coffres, alors que l'écran annonce que les données ne sont pas récupérables ;
  - `develop` supprime tout `db/` quand la crypto est perdue, et crée un nom à côté en silence quand seul `dbn` manque.

  **Décision** : rien n'est supprimé ni créé avant le choix de l'utilisateur. La récupération confirmée supprime les noms illisibles et tout fichier de `db/` qu'aucun nom ne désigne, puis crée les noms manquants. L'écran ne change pas. DATA-REALM-REFUSED-DETAILS est fermée. DATA-REALM-REFUSED, MI5 et R37 (PRD) ainsi que D17 et §15.5, point 7 (ADR) sont amendées, et « Realm refusé » suit dans `CONTEXT.md`.

### 2026-10-09 — Lot 5, troisième partie : la récupération supprime les Realms refusés

- **`RealmManager.deleteUnreferencedDatabaseFiles()`** (sous `openingLock`, exposé par `DatabaseRepository`) : supprime les fichiers de nom illisibles, puis tout fichier de `db/` dont le nom de base (avant le premier point) n'est désigné par aucun nom, et oublie les refus mémorisés.
- **`recoverByResettingAndSetupOnSafe`** :
  1. `closeSession()`, puis nouvel essai de la migration keychain → fichiers (`migrateFromKeychainToFilesIfNeeded()`). Si elle lève, rien n'est supprimé. Sinon, un nom encore rangé dans le keychain d'une vieille install est restauré avant la suite, au lieu de revenir au lancement suivant écraser les noms neufs (constat de la revue) ;
  2. ouverture du Realm data. S'il est lisible, la récupération est refusée quand il contient un `RSafe`, et rien n'a encore été supprimé. S'il est refusé (`storageOrphanRealmFile`, `storageUnreadableDatabaseName`), elle continue ;
  3. suppression des fichiers refusés ;
  4. réouverture des quatre Realms, qui crée les noms manquants ;
  5. `deleteAllObjects(resettingMigrationStateTo:)` : les Realms de session sont vidés d'abord, puis le Realm data est vidé et reçoit `RMigrationState` (`bootstrapVersion = 1`, `legacyStale = true`, le reste aux défauts) **dans la même transaction**. Après #48, le B1 d'AutoFill ne peut donc plus s'intercaler entre les deux (constat de la revue). Les champs « gardés » par l'ancienne écriture étaient de toute façon les défauts, puisqu'elle suivait le `deleteAll()` ;
  6. la suite est inchangée. L'effacement de Spotlight passe par une surcharge interne `recoverByResettingAndSetupOnSafe(password:clearSpotlight:)`, comme `removeOldSentMessages(using:)`. Le banc y passe une closure qui compte les appels, au lieu du vrai `CSSearchableIndex` : son premier `deleteAllSearchableItems()` prenait 20 à 47 secondes dans le processus de test, et la suite complète était passée de 76 à 144 secondes. Les tests vérifient maintenant que Spotlight est vidé une fois, et jamais quand la récupération est refusée.

  Un orphelin search, bubbles ou import est ainsi remplacé (constat de la revue de la deuxième partie). Il reste un cas non couvert : un nom de session perdu alors qu'un `RSafe` existe. La récupération y est refusée et la fonctionnalité reste indisponible.
- **Test corrigé** : la comparaison octet pour octet de l'ancien test de l'orphelin ne comparait rien. Elle filtrait les noms en `.realm`, alors que les fichiers Realm sont des UUID nus. Elle porte maintenant sur les fichiers ordinaires de `db/`, hors `.lock` : Realm réécrit ses fichiers de verrou de lui-même quand il libère ses instances (le diagnostic l'a montré, même sans appel à la récupération). Le tube `.note` n'est jamais lu.
- **Tests** : `SafeRecoveryTests` (13 tests) :
  - un Realm data refusé n'est pas touché avant la récupération : aucun nom créé, fichiers de données identiques ;
  - un orphelin data contenant un ancien `RSafe` est remplacé : il ne reste dans `db/` que des fichiers désignés par un nom, un seul nouveau `RSafe` existe, et le login réussit ;
  - même chose avec un `dbn` illisible ;
  - un orphelin search dont le refus est mémorisé est remplacé, et search se charge ;
  - un nom bubbles illisible est remplacé, et bubbles se charge ;
  - avec un coffre existant, la récupération est refusée, et l'orphelin search comme le nom bubbles illisible sont gardés ;
  - les Realms référencés gardent leur nom et leur fichier (même numéro d'inode) : le `deleteAll()` en place ne les recrée pas. Cette vérification attrape une suppression de tout `db/`, que le contrôle « login après relancement » ne voyait pas, puisque Realm recrée les fichiers au même chemin (mutation qui survivait) ;
  - après la récupération, les Realms sont déchargés puis le login est refait (relancement simulé) ;
  - un nom data resté dans le keychain est restauré avant toute suppression : sans coffre, l'ancien Realm data est vidé en place (même inode) et les clés obsolètes sont retirées du keychain ; avec un coffre, la récupération est refusée et le nom restauré désigne l'ancien Realm, avec ses blobs ;
  - les cas précédents (wipe, refus avec un coffre valide ou corrompu, reprise) restent couverts.
- **Mutations** : 8 mutations, chacune détectée : suppression oubliée ; suppression avant la garde ; noms illisibles gardés ; refus mémorisés gardés ; seul l'orphelin rattrapé, pas le nom illisible ; tout `db/` supprimé (détecté par le contrôle des inodes seulement) ; migration keychain → fichiers non relancée ; Spotlight non vidé. Suite complète : 427 tests unitaires et 13 hébergés, en 82 secondes. Builds `oneSafe`, `oneSafePlus` et AutoFill réussis.
- **Revue adversariale** (3 angles, un vérificateur par angle) :
  - confirmés et corrigés : fichiers des Realms référencés non vérifiés (contrôle des inodes) ; nom encore dans le keychain d'une vieille install (nouvel essai de la migration) ; fenêtre entre le vidage du Realm data et `RMigrationState` (une seule transaction) ; nom de session illisible non testé ; deux issues (07, tâche 2, et 04, MI5) qui disaient encore « sans jamais supprimer l'orphelin » ;
  - réfutés : un Realm de session lisible mais qui ne s'ouvre pas (échec du warm-up) reste refusé après la récupération. La décision ne vise que les noms illisibles et les fichiers non désignés, et ce cas relève de « Réessayer » ou d'une décision à part ; l'étape de recette P12 « fichier gardé » s'arrête à l'arrivée en `.recovery`, ce qui reste vrai ;
  - pour tester le nouvel essai de la migration keychain → fichiers, `AppRepositoryImpl.migrateFromKeychainToFilesIfNeeded()` passe par le keychain et le `FileDirectoryManager` injectés, au lieu des singletons. `KeychainManaging` gagne `getString(key:)`, `getData(key:)` et `delete(key:)`, déjà publics sur `KeychainManager`. Le banc ne touche donc plus au vrai keychain : la première version faisait lire `KeychainManager.shared` au processus de test, d'où des erreurs `-34018` dans le log.

### 2026-10-09 — Lot 5, quatrième partie : écrans `.bootstrapping` et AutoFill « Ouvre oneSafe »

- **Ce que fait Android** (recherche dans le code et l'historique, vérification adversariale) :
  - au lancement, aucun écran de migration : le splash système (l'icône seule) reste affiché jusqu'au premier écran, avec un plafond de 10 s (#1137, `f4184b038`, `MainActivity.setupSplashScreen()`). Passé ce délai, il disparaît sans « Réessayer ». Les migrations tournent de façon bloquante derrière le splash, et un échec de la migration multi-coffre de Room fait planter l'app ;
  - pour un travail bloquant, Android a l'overlay `OSLoadingView` (loader Lottie, libellé « Loading in progress… » / « Chargement en cours ») et le motif « erreur + Réessayer » de l'import d'archive et de la migration oneSafe 5 → 6. Ce motif affiche le titre et le message de l'erreur, avec en repli `error_defaultTitle` et `error_defaultMessage`, puis `common_retry` ;
  - dans AutoFill, aucun écran « ouvrez l'app » : l'extension fait tourner les migrations elle-même, puis affiche le login normal.
- **Décisions de Nicolas** :
  - `.bootstrapping` « comme Android » : en cours, le logo et le loader, sans texte ; en échec, `MessageCardView` (illustration `.oups`) avec `error.defaultTitle`, le message de l'erreur et `common.retry`. Aucune clé nouvelle ;
  - BOOT-RETRY refusée : pas de « Réessayer » sans erreur ;
  - AutoFill : message dédié, puisque l'utilisateur ne saurait pas quoi faire sinon. Il s'affiche avec `error.defaultTitle` et la nouvelle clé `autofill.finishUpdate.message` : EN « Open oneSafe to finish the update, then come back here. », FR « Ouvre oneSafe pour terminer la mise à jour, puis reviens ici. » (tutoiement, comme le français d'Android). Il n'y a pas de bouton : une extension Credential Provider ne peut pas ouvrir l'app.
- **Code** : `BootstrappingView(errorMessage:onRetry:)` (`oneSafe/Views/Bootstrapping/`, cibles `oneSafe`, `oneSafeDev` et `oneSafePlus`) et `FinishUpdateView` (`AutoFillCredentialProvider/Views/`). Nicolas a créé la clé et ses 14 traductions dans Loco. Le scheme `DownloadStrings` l'a ramenée, puis la phase SwiftGen du build a produit `Strings.Autofill.FinishUpdate.message`. Le téléchargement apporte aussi 34 clés ajoutées dans Loco depuis le précédent (passkeys, conflits de synchronisation, un pluriel dans les `.stringsdict`), sans modifier ni supprimer de clé ; elles sont commitées telles quelles pour rester alignées sur Loco.
- **Branchement au lot 6** : les deux vues n'ont pas encore d'appelant. `.bootstrapping` dépend de la séquence de lancement de #48, et l'écran AutoFill de B1 dans l'extension, qui ne doit pas tourner avant #48. L'ordre de `calculateState`, `hasCryptoStateOnDisk()` sur `RSafe` et le routage MI5 vers `.recovery` passent aussi au lot 6, pour la même raison. La vérification visuelle des deux écrans se fera avec la recette du lot 6.
- **PRD amendé** : P3.2 (contenu de l'écran et « Attente sans fin »), P3.7 (écran AutoFill), P7.9 et LOCO-IOS (clés), BOOT-RETRY barrée en §5.2, changements visibles de R-A. Dans l'issue 04, UX4 est marqué refusé.

### 2026-10-09 — Plan du lot 6 : bascule #48

**Contrainte d'ordre.** B1 ne peut tourner au lancement que si plus rien n'écrit la crypto legacy : l'onboarding, le changement de mot de passe et la biométrie. Et un lecteur `RSafe` n'a de sens qu'une fois B1 passé, sinon `RSafe #1` n'existe pas pour une install existante. Le cœur de la bascule (étape 3) est donc **un seul ensemble** : on ne distribue aucun build intermédiaire. Les étapes 1, 2 et 4 se font avant ou après, sans changer le comportement à elles seules.

**Étape 1 — Séquence de lancement et routage dans UseCases, sans appelant.**
- `UseCase.runLaunchSequence()` (app) : `openDataDatabaseIfNeeded()`, puis B1, puis `clearKeychainLeftoversIfNeeded()` après l'ouverture du Realm data (obligation de P5 : le propriétaire biométrique est effacé quand la biométrie est indisponible), puis l'attribution des sauvegardes en arrière-plan. B2 reste inactif (P7). Le résultat est typé : prêt ; échec transitoire (→ `.bootstrapping` avec « Réessayer ») ; Realm data refusé (→ `.recovery`, MI5) ; récupération requise (B1 `.recoveryRequired`, D17).
- `UseCase.hasCryptoStateOnDisk()` sur `RSafe` (« au moins un `RSafe`, ou B1 en attente »), et une fonction pure de routage pour l'ordre de P6.2 : `.upgrade` ; `.bootstrapping` ; `.unlocked` si une session est ouverte ; `.recovery` (D17, MI5) ; `.locked` si un `RSafe` existe ; `.onboarding` si `!isFirstInstallDone` ; zéro coffre avec `isFirstInstallDone` → `.onboarding` tant que `isMultiSafeUIEnabled()` est faux (D18).
- « Coffre prêt » exposé à partir de `databasesState` (Realm data publié, session ouverte) pour remplacer `isLoaded` dans les gardes de publisher.
- Tests (banc) : matrice de routage ; chaque résultat de B1 → destination ; data refusé → `.recovery` sans rien supprimer ; échec transitoire → « Réessayer » qui rejoue ; propriétaire effacé au lancement quand la biométrie est indisponible.

**Étape 2 — BU2, neutre avant #48.** `isBubblesAvailable()` = Realm bubbles chargé, non refusé **et** `isAppAuthenticated()`. Les view models Bubbles revérifient après chaque `await` avant un appel KMP. Le test P3.0 « faux quand déchargé » devient « faux sans session, Realm ouvert ». La règle du pont KMP est mise à jour dans `oneSafe6_iOS/CLAUDE.md`. Avant #48, les Realms sont déchargés au logout : rien ne change pour l'utilisateur.

**Étape 3 — Bascule (un seul ensemble, plusieurs commits qui compilent et gardent les tests verts) :**
- 3a, lancement :
  - `AppDelegate` et `AppState` lancent `runLaunchSequence()` hors du main thread, puis `resetState()` ;
  - nouveau cas `State.bootstrapping`, avec `BootstrappingView` et « Réessayer » ;
  - `calculateState` suit l'étape 1 ;
  - simulation DEV d'un échec de lancement, pour la recette de « Réessayer » ;
  - AutoFill : `openDataDatabaseIfNeeded()` sans création de nom, puis B1, dans `viewDidLoad`. `FinishUpdateView` s'affiche si `dbn` manque, si B1 refuse ou s'il échoue.
- 3b, points d'entrée :
  - les versions `RSafe` prennent les noms publics, et les corps legacy disparaissent :
    - mot de passe, biométrie et autologin (`autoLoginOnLastSafe`) ;
    - `activateBiometry` et `deactivateBiometry` ;
    - `isBiometryActivated()`, `isBiometrySignInAvailable()` et `observeIsBiometryActivated()`, qui suivent le propriétaire du coffre ;
  - les surcharges `isAutoFill:` de la couture de P1 suivent les entrées `RSafe`, avec leurs tests AutoFill (`bmk` indéchiffrable : rien de régénéré) ;
  - plus d'attente des opérations en file dans les entrées `RSafe`.
- 3c, cycle de vie :
  - `logout()` ne décharge plus les Realms ;
  - `performOpenLegacySession` et le pont P2.7 sont retirés ;
  - les gardes de publisher passent par « coffre prêt » et le `safeId` capturé.
- 3d, onboarding et récupération :
  - Félicitations appelle `createSafe` avec un id tiré une fois par le view model, et un état explicite : repos, en cours (bouton désactivé, loader), persisté, échec (alerte puis « Réessayer » avec le même id) (CA1). Le view model garantit un appel unique (constat du lot 1) ;
  - la session ne reste pas ouverte derrière le sign-in « première fois » (constat de P1) ;
  - la récupération appelle `recoverByResettingAndSetupOnSafe`, puis les vignettes, le cache Nuke et `resetAppState()`.
- 3e, view models repoussés des lots 2 à 4 :
  - `areCredentialsValid` sur le coffre courant dans `PasswordAuthenticationViewModel`, `ExportAuthenticationViewModel`, `PasswordVerificationViewModel` (qui écrit lui-même la date de vérification) et `PasswordCreationViewModel` ;
  - `PasswordConfirmationViewModel.migrateData()` appelle `changePasswordOnSafe` sous `withBackgroundTask`, avec `wipeMasterKeysNow()` à l'expiration ;
  - l'export, le partage (deux view models) et la sauvegarde auto passent sur `RSafe`.
- Tests : `LegacyAuthenticationTests` et `SessionTests` passent sur les entrées `RSafe` ; la suite complète tourne à chaque commit.

**Étape 4 — Nettoyage dans le lot 6.** Suppression des fonctions legacy devenues sans appelant : `setupAuthentication`, l'ancienne récupération, les anciens corps, `openLegacySession`. Les accesseurs globaux de `CryptoRepository` restent jusqu'au lot 7, puisque B1 et la purge les lisent.

**Recette** (simulateurs jetables, jamais « oneSafe QA ») :
- mise à jour réelle : le build d'avant la bascule, depuis un worktree jetable, installé avec des données (items, fichier, contact Bubbles, Face ID, réglages non par défaut, sauvegarde auto), puis le build de la bascule installé par-dessus. Vérifier :
  - premier lancement et routage, login par mot de passe puis par Face ID ;
  - autolock puis autologin ;
  - AutoFill avant le premier lancement de l'app (écran « Ouvre oneSafe »), puis après ;
  - Bubbles A↔B, changement de mot de passe, export puis import ;
  - B1 non rejoué au relancement ;
- install neuve : onboarding, puis « Réessayer » sur Félicitations après un échec injecté en DEV ;
- échec de lancement simulé en DEV : « Réessayer » ;
- Realm data orphelin : `.recovery`, puis la récupération ;
- « Créer une invitation » Bubbles, puis arrière-plan avec autolock immédiat : pas de crash (BU2) ;
- vérification sur l'iPhone de Nicolas : mise à jour de son install, Face ID, AutoFill, protection en arrière-plan.

**Risques** :
- un B1 qui échoue en boucle bloquerait sur `.bootstrapping` : un échec transitoire est rejouable, et seul `mslt`, `sislt` ou `ct` peut faire refuser B1 (MI1) ;
- course entre AutoFill et l'app au premier lancement : B1 revérifie dans sa transaction, et l'app peut refuser une écriture déjà faite (`.alreadyBootstrapped`) ;
- retour à un build plus ancien après B1 : non supporté côté App Store, et la crypto legacy reste lisible jusqu'à la purge (P12) ;
- taille du changement : une seule revue ciblée (un agent) sur 3a à 3c, plus les mutations sur la séquence de lancement et le routage.

### 2026-10-09 — Lot 6, étape 1 : séquence de lancement et routage, sans appelant

- **`UseCase.runLaunchSequence()`** (`UseCase+Launch.swift`, interne jusqu'à l'étape 3) :
  1. ouverture du Realm data : un Realm data refusé (orphelin, nom illisible) rend `.recoveryRequired` sans rien toucher (MI5) ;
  2. B1 ;
  3. `clearKeychainLeftoversIfNeeded()`, maintenant que le Realm data est ouvert : le propriétaire biométrique est effacé quand la biométrie est indisponible (obligation de P5).

  B1 `.recoveryRequired` rend `.recoveryRequired`. Les autres résultats rendent `.ready`. Une erreur (B1 qui lève, ouverture en échec) est levée : c'est l'échec transitoire de `.bootstrapping`, avec « Réessayer ». L'attribution des sauvegardes reste à l'appelant, en arrière-plan après `resetState()`, comme le prévoit P3.1. B2 reste inactif (P7).
- **`UseCase.launchDestination(isUpgradeNeeded:launchOutcome:)`** : une fonction pure qui suit l'ordre de P6.2 et rend un `LaunchDestination` (Model). Une issue `nil` signifie que la séquence n'est pas finie ou a échoué, donc `.bootstrapping`. La surcharge courte lit l'état réel : session, `hasCryptoStateOnDiskOnSafes()`, `isFirstInstallDone`, `isMultiSafeUIEnabled`. Nouveauté voulue par P6.2 : un `RSafe` existant mène au sign-in même si `isFirstInstallDone` est faux. À l'étape 3, l'app devra repasser l'issue à `.ready` après une récupération ou un onboarding réussi.
- **`hasCryptoStateOnDiskOnSafes()`** : au moins un `RSafe`, ou B1 en attente (`bootstrapVersion < 1` avec la crypto legacy complète). Il prend le nom public à l'étape 3.
- Le banc UseCases enregistre `FeatureFlagRepositoryImpl` sur sa suite UserDefaults de test.
- **Tests** : `LaunchSequenceTests` (12 tests) :
  - install neuve → `.ready`, `bootstrapVersion = 1`, onboarding ;
  - coffre legacy migré une seule fois → sign-in ;
  - crypto partielle avec des données → récupération ;
  - Realm data orphelin → récupération, aucun nom créé ;
  - `mslt` illisible → erreur, rien d'écrit, `.bootstrapping` ;
  - propriétaire effacé quand la biométrie est indisponible, gardé sinon ;
  - ordre de routage ;
  - les quatre cas de `hasCryptoStateOnDiskOnSafes()`.

### 2026-10-09 — Lot 6, étape 2 : BU2 dans la façade

- `UseCase.isBubblesAvailable()` = Realm bubbles chargé, non refusé **et** `isAppAuthenticated()`. Avant #48, les Realms sont déchargés au logout, donc rien ne change pour l'utilisateur. Dans UseCases, seule la purge des messages envoyés l'appelle, et elle vérifiait déjà la session.
- Test P3.0 adapté : le cas « disponible une fois chargé » devient « disponible une fois la session ouverte ». Nouveau test : Realm bubbles chargé sans session → indisponible. Une mutation qui retire la condition de session est détectée.
- La règle du pont KMP de `oneSafe6_iOS/CLAUDE.md` mentionne la session.
- **Reste pour l'étape 3** : les view models Bubbles revérifient la garde après chaque `await`, avant un appel KMP, et ne déchiffrent rien ni n'affichent d'erreur hors session. Ce n'est utile qu'une fois que les Realms restent ouverts. Recette : « Créer une invitation », puis arrière-plan avec autolock immédiat → pas de crash.

### 2026-10-09 — Lot 6, étape 3 avancée : BU2 dans les view models Bubbles

Fait avant la bascule parce que c'est neutre : avant #48, les Realms sont déchargés au logout, et rien ne change tant que la session est ouverte. Le crash visé existe déjà sur la branche depuis P5.6 : un verrouillage pendant `CreateInvitationUseCase`, `AcceptInvitationUseCase` ou `ResetConversationUseCase` fait lever `__currentSafeId()` hors de tout `runCatching` (`SIGABRT`).
- **`UseCase.performBubblesOperation { … }`** (`UseCase+Session.swift`) : l'opération passe par la file de session et revérifie `isBubblesAvailable()` dans la file. Un logout attend donc l'opération en cours (« `closeSession` attend les appels Bubbles en cours », que le PRD laissait à envisager). Une opération demandée après un logout lève `CancellationError` sans rien appeler. `SessionQueue.enqueue` devient générique pour rendre le résultat.
- **Sept view models** : chaque appel KMP ponctuel passe par ce point d'entrée (création et acceptation d'invitation, mise à jour du contact, messages d'invitation et de réponse, scan et déchiffrement d'un message, partage et sauvegarde d'un message envoyé, renvoi, réinitialisation, mode de partage, état de la conversation, partage d'un item). Le message de partage de la conversation fait ses deux appels dans une seule opération. Les vues ignorent `CancellationError` au lieu d'afficher la snackbar. `DecryptMessageViewModel` ne la garde pas comme erreur affichée, et le détail du contact ne passe pas en échec de chargement.
- **Non couvert** : les observations de flux (`getContactUseCase.flow`, `getAllContactsUseCase`, déchiffrement de la liste des messages) restent hors de la file : elles ignorent leurs erreurs, mais `observeContact` (conversation et détail du contact) n'est pas arrêtée au verrouillage. À revoir dans l'étape 3, quand les Realms resteront ouverts.
- **Tests** (`SessionTests`, 4) : l'opération voit la session ouverte ; elle est refusée sans session ; un logout attend l'opération en cours, qui voit encore la session à sa fin ; une opération demandée juste après un logout est refusée. Mutations : sans la garde, les deux tests de refus échouent ; hors de la file, le test d'attente et le test après logout échouent.
- **Recette** (simulateur jetable, build oneSafeDev) : onboarding, puis invitation créée et QR code affiché ; arrière-plan, puis autologin au retour sur l'écran d'invitation ; après un démarrage à froid, la conversation « en attente de réponse » s'affiche et « Renvoyer l'invitation » redonne le même QR code. Aucun blocage de la file. Le scan d'un QR code qui n'est pas du base64 fait crasher l'app (`SIGABRT` dans `NSData.toByteArray()` sur une donnée vide). Le bug existe déjà sur `develop` et ne vient pas de ce changement ; il est corrigé sur la branche (entrée suivante). Reste pour l'étape 3 : « Créer une invitation », puis arrière-plan avec autolock immédiat → pas de crash, pas de snackbar.

### 2026-10-09 — Crash du scan Bubbles sur un QR code étranger (hors P6)

- **Cause** : le scan décodait le contenu avec `Data(base64Encoded:) ?? Data()`. Sur une donnée vide, la conversion KMP `NSData.toByteArray()` appelle `addressOf(0)` sur un tableau vide et lève une exception non déclarée (`SIGABRT`). Tout QR code qui n'est pas un message Bubbles faisait donc crasher l'app. Le bug existe sur `develop`, qui ne compile d'ailleurs pas avec Xcode 27 sans `f0ae556dd` et `ab8a6cd95`.
- **Correctif**, côté Swift seulement : `UseCase.getMessageDataFromLink(link:)` décode le lien et rend `nil` pour une donnée invalide ou vide. Il remplace le décodage à la main du scan, du message collé, de l'acceptation d'invitation et du deeplink Bubbles. Une archive de message vide ouverte depuis Fichiers est refusée de la même façon. Le scan d'un QR code invalide est ignoré, comme les autres erreurs du scan : une snackbar ajoutée dans la feuille de scan n'apparaissait pas sur simulateur et a été retirée.
- **Tests** (`BubblesFacadeTests`, 2) : lien et base64 valides → données ; contenu invalide, vide ou lien vide → `nil`. Une mutation qui retire le contrôle de donnée vide est détectée.
- **Recette** sur `develop` avec le correctif (simulateur jetable) : le scan de données simulées qui ne sont pas du base64 ne fait plus crasher l'app.

### 2026-10-10 — Lot 6, étape 3 avancée : état explicite de Félicitations (CA1)

Fait avant la bascule parce que c'est neutre : l'écran appelle encore `setupAuthentication`. Avant, `onOnBoardingSuccess()` était appelé même en cas d'échec : l'erreur était stockée sans être affichée (`TODO`), et l'utilisateur arrivait sur le sign-in sans coffre.
- **`OnboardingCongratulationViewModel`** : état repos, en cours, persisté, échec. Un seul appel à la fois, jamais relancé une fois persisté. Bouton désactivé avec loader pendant la création. Sur échec : alerte (titre et message d'erreur par défaut, comme `PasswordConfirmationView`), puis le bouton devient « Réessayer » (`Strings.Common.retry`). `onOnBoardingSuccess()` n'est appelé qu'une fois l'état persisté.
- **Injection DEV** : lancé avec l'argument `-simulateSafeCreationFailure`, un build DEV fait échouer la première création, pour la recette de « Réessayer ». Le code est sous `#if DEV` et absent des builds oneSafe et oneSafePlus.
- **Limite jusqu'à 3d** : `setupAuthentication` n'est pas rejouable dans tous les cas. Si l'échec arrive après l'écriture de la clé Bubbles chiffrée, la reprise tire de nouveaux sels et échoue sur `cryptoUndecryptableBubblesMasterKey`. À 3d, l'appel passe à `createSafe(safeId:password:activateBiometry:)` avec un id tiré une fois par le view model, qui est tout-ou-rien et rejouable.
- **Recette** (simulateur jetable, build oneSafeDev lancé avec l'injection) : « Let's go! » → alerte « Ooops », on reste sur Félicitations ; le bouton devient « Retry » ; la reprise mène au sign-in « première fois », et la connexion ouvre le coffre. Le texte de la carte (« Setup is complete! ») reste affiché pendant l'échec.
- Pas de test unitaire : le view model est dans la cible de l'app, que `oneSafeTests` ne lie pas.

### 2026-10-12 — Lot 6, étape 3a : lancement, `.bootstrapping` et AutoFill

- **App** :
  - `AppState.State` gagne `.bootstrapping(errorMessage:)`, l'état initial (sauf force-upgrade). Il ne gère pas l'autolock.
  - `AppState.startLaunchSequence()` est appelé à l'apparition de la vue racine, donc après `didFinishLaunching` (wipe keychain, Koin). Il lance `UseCase.runLaunchSequence()` hors du main thread, garde l'issue, puis fait `resetState()`. L'attribution des sauvegardes part ensuite en arrière-plan (P3.1).
  - En cas d'erreur, `BootstrappingView` affiche le message et « Réessayer » rejoue la séquence. Un seul lancement tourne à la fois, et aucun après une issue obtenue.
  - `calculateState` délègue à `UseCase.launchDestination(isUpgradeNeeded:launchOutcome:)`, rendue publique avec `runLaunchSequence()`. Si `.upgrade` est affiché, la fin de séquence ne le remplace pas ; « Ouvrir l'app » repasse par le routage, qui mène à `.bootstrapping` si la séquence n'est pas finie.
  - `clearKeychainLeftoversIfNeeded()` sort de `didFinishLaunching` : la séquence l'appelle une fois le Realm data ouvert, ce qui permet d'effacer le propriétaire biométrique (obligation de P5).
  - Simulation DEV : l'argument de lancement `-simulateLaunchFailure` fait échouer la première séquence (code sous `#if DEV`).
- **AutoFill** :
  - `UseCase.runAutoFillLaunchSequence()` ouvre le Realm data sans créer de nom, puis lance B1. Elle rend « prêt », sauf si le nom `dbn` manque, si B1 rend `.recoveryRequired` ou `.refusedInAutoFill`, ou si B1 lève une erreur (journalisée avec son domaine et son code). `.refusedLegacyStale` est « prêt », comme dans l'app.
  - L'`AppState` de l'extension gagne `.bootstrapping` (le loader, état initial) et `.finishUpdate`. L'appel part du `.task` du `RootCoordinator` plutôt que de `viewDidLoad` : c'est le même moment, et l'état reste là où les vues basculent (validé par Nicolas).
  - `FinishUpdateView` reçoit le bouton de fermeture de la barre, comme le sign-in de l'extension : sans lui, l'utilisateur n'avait aucun moyen d'annuler la requête.
- **Tests** (`LaunchSequenceTests`, 4 de plus) : B1 en AutoFill migre le coffre legacy → prêt ; crypto partielle avec des données → pas prêt ; clés obsolètes encore dans le trousseau (`.refusedInAutoFill`) → pas prêt ; `mslt` illisible → pas prêt, rien d'écrit. Le cas « `dbn` manquant » n'est pas testé : le banc crée les noms (`canCreateDatabaseNames`), et le refus est porté par `RealmManager` (`RealmDatabaseNameTests`). Mutations : sans le contrôle de `.refusedInAutoFill`, sans celui de `.recoveryRequired`, ou avec une erreur qui rend « prêt », un test échoue à chaque fois.
- **Contrôle rapide** (simulateur jetable, build oneSafeDev lancé avec `-simulateLaunchFailure`, coffre existant) : l'écran « Ooops / Something went wrong / Retry » s'affiche sous le logo ; « Retry » rejoue la séquence et mène au sign-in. Les écrans AutoFill et la mise à jour réelle restent pour la recette de fin d'étape 3.
- **Trous assumés jusqu'à 3d** (aucun build distribué entre-temps) : une install neuve passe encore par `setupAuthentication`, sans `RSafe`, donc le relancement la renvoie vers l'onboarding ; après une récupération, l'issue reste `.recoveryRequired` jusqu'à ce que 3d la repasse à `.ready` (aujourd'hui la récupération bascule directement en `.unlocked`, donc ça ne se voit qu'après un `resetState()`).

### 2026-10-14 — Lot 6, étape 3b : entrées sur `RSafe`

- **Garde « coffre prêt », avancée de 3c** : les publishers de `RealmManager` s'arrêtaient sur `isLoaded`, que seul `loadDatabases()` positionnait. Une session ouverte par une entrée `RSafe` ouvre les Realms un par un : ses publishers n'émettaient jamais (liste des items, contacts, messages). Le test de démarrage des observateurs Bubbles, porté sur `RSafe`, l'a montré. Un publisher émet maintenant tant que son propre Realm est chargé et, pour la portée courante, tant que la session est sur le `safeId` capturé (`isReadyToPublish(_:sessionGate:)`). `isLoaded` est retiré. Nouveau test : un publisher se tait une fois son Realm déchargé. Mutations : sans le contrôle du Realm, ce test échoue ; sans la session, les deux tests « publishers silencieux après un changement de coffre » échouent.
- **3b-1, mot de passe et autologin** : `authenticate(password:)` et `autoLogin()` prennent les corps `RSafe`, avec leurs surcharges internes `isAutoFill:` et `takePersistedMasterKeys:`. `authenticateOnSafes` et `autoLoginOnLastSafe` disparaissent, avec les corps legacy. Les tests legacy couverts par `SessionTests` sont retirés. Les cas sans équivalent passent dans `SessionTests` : `bmk` indéchiffrable en AutoFill, récent ou legacy, sans rien réécrire ; login avec le Realm bubbles refusé ; observateurs Bubbles démarrés par une session de l'app et pas par une session AutoFill. Mutation : `isAutoFill` ignoré → le test AutoFill des observateurs échoue.
- **3b-2, biométrie** :
  - `authenticateWithBiometry(prompt:)` (et `isAutoFill:`), `activateBiometry(password:)` et `deactivateBiometry()` prennent les corps `RSafe` ;
  - `isBiometryActivated()` = biométrie disponible et coffre courant propriétaire ; `isBiometrySignInAvailable()` = biométrie disponible et un coffre propriétaire ;
  - `observeIsBiometryActivated()` suit la session et le propriétaire : il lit le `RSafe` courant par `SafeRepository.safePublisher(id:)`, une source Realm. Le publisher du trousseau émettait avant l'écriture du propriétaire, il aurait donné une valeur périmée ;
  - surcharges internes `isBiometryAvailable:` pour les tests (le simulateur n'a pas de biométrie) ;
  - tests (`BiometryOwnerTests`, 4 de plus) : activée seulement sur le coffre propriétaire ; sign-in disponible dès qu'un coffre est propriétaire ; l'observation suit activation, désactivation et fermeture de session ; `bmk` indéchiffrable en AutoFill par biométrie, sans rien réécrire ni effacer le propriétaire. Les tests biométriques legacy sont retirés (couverts par `BiometryOwnerTests`).
- **Écarts au plan** :
  - `waitForPendingSessionOperations()` reste dans les entrées jusqu'à 3c : tant que le logout décharge les Realms, un login pourrait lire le Realm data pendant qu'un logout en cours le décharge. Il part dans le commit de 3c où le logout ne décharge plus ;
  - le retrait de `performOpenLegacySession` et du pont P2.7 passe à la fin de 3d : `setupAuthentication`, encore appelé par Félicitations, ouvre sa session par ce pont.
- **Trou jusqu'à 3c** : après un verrouillage, le Realm data est déchargé, donc `isBiometrySignInAvailable()` rend faux et le bouton Face ID manque sur le sign-in. Le mot de passe marche, et le démarrage à froid aussi.
- **Non couvert** : `isAutoFill` dans l'entrée biométrique n'a pas de test d'observateurs propre ; la branche est celle d'`openSession`, couverte par l'entrée mot de passe.

### 2026-10-14 — Lot 6, étape 3c : cycle de vie

- **`logout()` ne décharge plus les Realms** : il ferme la session (clés effacées, coffre déchargé) et laisse les Realms ouverts. Les publishers de la portée courante se taisent par la garde « coffre prêt » (étape 3b) ; `isBubblesAvailable()` demande une session (BU2). Le sign-in après un verrouillage lit donc le propriétaire biométrique : le trou de 3b (bouton Face ID absent après un lock) est fermé.
- **Plus d'attente des opérations en file** dans `authenticate`, `authenticateWithBiometry` et `autoLogin` : elle évitait qu'un login lise le Realm data pendant qu'un logout le déchargeait. L'ouverture de session reste en file derrière le logout. `waitForPendingSessionOperations()` ne sert plus qu'aux tests.
- **Observation du contact** : la conversation garde la tâche d'observation du contact et l'annule au verrouillage ; elle en relançait une de plus à chaque déverrouillage, sans jamais l'arrêter. Le détail du contact garde son `.task` de vue : ses émissions passent par un publisher de la portée courante, qui se tait au verrouillage.
- **Tests** (`SessionTests`) :
  - « le login attend le logout en cours » devient « un login demandé pendant un logout ouvre sa session après lui », avec ses propres clés : l'ancienne version vérifiait qu'aucune date de vérification n'était écrite pendant le logout, c'est-à-dire l'attente retirée ;
  - nouveau : le logout garde les Realms ouverts, Bubbles indisponible, sign-in biométrique disponible. Mutation : un logout qui décharge à nouveau les Realms le fait échouer.
- **Reste du plan de 3c** : `performOpenLegacySession` et le pont P2.7 partent à la fin de 3d (voir 3b).

### 2026-10-14 — Lot 6, étape 3d : onboarding et récupération

- **Félicitations** : `OnboardingCongratulationViewModel` appelle `createSafe(safeId:password:activateBiometry:)` avec un id tiré une fois à sa création, et garde son état explicite (CA1). Un « Réessayer » reprend le même id : `createSafe` est tout-ou-rien et rend sans rien faire si le coffre existe déjà. Aucune session n'est ouverte, donc plus de logout derrière (constat de P1). La limite notée en CA1 (clé Bubbles réécrite par une reprise de `setupAuthentication`) disparaît.
- **Récupération** :
  - `recoverByResettingAndSetup(password:)` prend le corps `RSafe` (la surcharge `clearSpotlight:` reste pour les tests) ;
  - le view model vide ensuite les vignettes (`Thumbnails.deleteAll()`) et le `DataCache` Nuke ;
  - la récupération n'ouvre plus de session : au lieu de basculer en `.unlocked`, on passe au sign-in « première fois », avec la proposition d'import, comme l'onboarding. Le plan disait `resetAppState()`, qui aurait perdu la proposition d'import qu'affichait la récupération ;
  - la surcharge courte de `launchDestination` considère l'issue `recoveryRequired` comme prête dès qu'un `RSafe` existe (`hasCryptoStateOnDiskOnSafes()`). Un `resetState()` après la récupération ne renvoie donc plus vers `.recovery`, sans que l'app ait à suivre l'issue. Au lancement, aucun `RSafe` n'est lisible quand l'issue vaut `recoveryRequired` (Realm data refusé, ou B1 avant tout bootstrap). Test : récupération après un lancement `recoveryRequired` → `.locked`. Mutation : sans la règle, le test échoue.
- **Retrait du pont legacy** : `setupAuthentication`, `openLegacySession`, `performOpenLegacySession` (le pont P2.7) et la régénération de la clé Bubbles legacy disparaissent. `LegacyAuthenticationTests` est supprimé : ses derniers tests portaient sur `setupAuthentication` et le pont, et leurs équivalents `RSafe` sont dans `SessionTests` et `BiometryOwnerTests`. Les 9 tests de `SessionTests` qui ouvraient le pont ouvrent un coffre semé par `openSession` ; celui de l'échec de chargement des clés avec une clé de 16 octets est retiré (couvert par l'échec après chargement du coffre).
- **Écart trouvé** : une session AutoFill `RSafe` démarrait une tâche d'étapes d'après session, vide, là où le pont n'en démarrait aucune. `performOpenSession` n'en démarre plus en AutoFill. Mutation : sans la garde, le test AutoFill échoue.

### 2026-10-14 — Lot 6, étape 3e : view models repoussés des lots 2 à 4

- `areCredentialsValid(_:)`, `changePassword(newPassword:)`, `getArchivableData()` et `backup(…)` prennent les corps `RSafe`, et les versions `…OnSafe` disparaissent. Les appelants ne changent pas : `PasswordAuthenticationViewModel`, `ExportAuthenticationViewModel`, `PasswordCreationViewModel`, l'export, les deux partages et la sauvegarde auto passent ainsi sur `RSafe`.
- `PasswordVerificationViewModel` écrit lui-même la date de vérification (`UseCase.updateLastPasswordEnterWithSuccessDate()`, nouveau, sur le coffre de la session), puisque `areCredentialsValid` n'écrit plus rien. Test : refus sans session, date écrite avec une session. Mutation : écrire sur #1 sans session → le test échoue.
- `PasswordConfirmationViewModel.migrateData()` appelle `changePassword` sous `withBackgroundTask`, avec `wipeMasterKeysNow()` à l'expiration ; la vue l'appelle dans une `Task`.
- `ArchiveImportTests` : l'export avec le Realm bubbles refusé porte la `bmk` du `RSafe`, et non plus celle du keychain. Mutation : sans la garde de session de `backup`, les tests de refus de `SafeArchiveExportTests` échouent.
- **Reste** : la recette de fin d'étape 3 et la revue ciblée de 3a à 3c.

### 2026-10-14 — Lot 6, étape 4 : nettoyage

- Les fonctions legacy sans appelant sont parties avec 3b à 3e : `setupAuthentication`, l'ancienne récupération, les anciens corps des entrées, `openLegacySession` et le pont P2.7.
- `CryptoRepository` perd ses écrivains legacy (`saveMasterSalt`, `saveSearchIndexSalt`, `save(cryptoToken:)`, `save(encBubblesMasterKey:)`) et l'état biométrique du trousseau (`isBiometryActivated()`, `observeIsBiometryActivated()` et son sujet) : plus rien ne peut écrire la crypto legacy, ce que le compilateur garantit maintenant.
- Restent jusqu'au lot 7 : les lecteurs (`getMasterSalt()`, `getSearchIndexSalt()`, `cryptoToken()`, `getEncBubblesMasterKey()`, suppressions), lus par `hasCryptoStateOnDisk()`, la migration de la clé Bubbles vers `RSafe` et le chemin `nil` d'`archive(…safe:…)`.

### 2026-10-14 — Lot 6 : revue ciblée et recette de fin d'étape 3

- **Revue** (un agent, sur 3a à 4, validée par Nicolas) : aucun défaut grave, trois constats faibles.
  - **Corrigé** : la règle « récupération finie dès qu'un coffre existe » s'appuyait sur `hasCryptoStateOnDiskOnSafes()`, aussi vraie pour des fichiers legacy vides avant le bootstrap : B1 demandait la récupération et le routage menait à un sign-in sans issue. Elle ne regarde plus que l'existence d'un `RSafe`. Test et mutation.
  - **Ouvert** : le menu Debug du sign-in (DEV, venu de `develop`) supprime `mslt`/`ct`/`sislt` pour simuler la récupération ; depuis la bascule, plus rien ne mène à `.recovery` par ce chemin. À décider : le retirer, ou le remplacer par « Realm data orphelin » (suppression de `dbn` puis redémarrage). En attendant, la recette passe par `simctl`.
  - **Conforme** : `areCredentialsValid` n'écrit plus la date de vérification ; seul `PasswordVerificationViewModel` l'écrit (décision du lot 2).
- **Recette** (simulateur jetable, builds oneSafeDev) :
  - install neuve : séquence de lancement, onboarding, échec injecté sur Félicitations puis « Retry », sign-in « première fois », login, items créés et affichés (publishers d'une session `RSafe`) ; Face ID activé dans les réglages (ré-authentification `RSafe`) ; démarrage à froid avec Face ID ; verrouillage manuel → bouton Face ID présent (Realms ouverts, 3c) → login Face ID ;
  - mise à jour réelle : build d'avant la bascule (`54c4ca07c`) avec items et Face ID, puis le build de la bascule par-dessus : séquence (B1), login, items legacy ; changement de mot de passe → `mslt`, `sislt` et `ct` supprimés (D46), login avec le nouveau mot de passe, bouton Face ID (propriétaire réenregistré) ;
  - Realm data orphelin (`dbn` supprimé) → `.recovery` (MI5). **Défaut trouvé et corrigé** : la récupération attendait sans fin `deleteAllSearchableItems()` de Spotlight, qui ne répondait pas sur le simulateur (Realms vidés, aucun coffre créé, écran bloqué). Le vidage de Spotlight abandonne maintenant après 5 s, journalisé comme une erreur Spotlight (test et mutation). Après correctif : récupération en quelques secondes, sign-in « première fois », proposition d'import ;
  - retour d'arrière-plan au-delà du délai avec Face ID activé : l'app revient sans demander le mot de passe ; même comportement sur le build d'avant la bascule (l'invite Face ID automatique est validée par le simulateur), donc pas une régression.
- **Reste de la recette** : AutoFill avant et après le premier lancement (Nicolas doit activer le fournisseur sur le simulateur), Bubbles A↔B, export puis import, « Créer une invitation » puis autolock immédiat, et l'iPhone de Nicolas.

### 2026-10-14 — État de reprise après le lot 6

- **Fait** : lot 6 complet (étapes 1 à 4), revue ciblée, recette sur simulateur hors AutoFill, Bubbles A↔B, export/import et iPhone (voir l'entrée précédente). Branche `feature/ios/prepare-multi-safe`, rien de poussé.
- **Suivant, lot 7** (retrait des lecteurs globaux de `CryptoRepository`, critère : aucun lecteur de `mslt`/`sislt`/`ct`/`bmk` hors `MigrationRepositoryImpl`). Lecteurs restants :
  - `hasCryptoStateOnDisk()` (`UseCase+Authentication.swift`), lu par `hasCryptoStateOnDiskOnSafes()` pour « B1 en attente » ;
  - `legacyEncBubblesMasterKey()` (`UseCase+Migration.swift`), étape V0→V1 de la clé Bubbles ;
  - le chemin `nil` d'`archive(…safe:…)` (`UseCase+Archive.swift`), plus aucun appelant ne passe `nil` ;
  - les suppressions de `deleteLegacyCryptoFiles()` (changement de mot de passe de #1) peuvent rester ou passer par `MigrationRepository`.
- **Puis lot 8** : jalon E2E DEV (« créer un coffre caché » dans le menu Debug, puis le scénario A/B de la sortie).
- **Questions ouvertes pour Nicolas** : réglées le même jour (entrée suivante).

### 2026-10-14 — Menu Debug de récupération et recette AutoFill

- **Menu Debug du sign-in** (DEV, secousse), décision de Nicolas : il propose maintenant « Orphan the data Realm », qui supprime le nom `dbn` puis quitte l'app ; le lancement suivant trouve un Realm data orphelin et mène à `.recovery` (MI5). Les trois actions sur `mslt`, `ct` et `sislt` sont retirées : depuis la bascule, elles ne menaient plus à la récupération. Chemin : `RealmManager.debugDeleteDataDatabaseName()` → `DatabaseRepository` → `UseCase.debugOrphanDataDatabase()`, sous `#if DEV`, sur le modèle de `resetApplication()`.
- **Recette AutoFill** (fournisseur activé par Nicolas sur « oneSafe P1 Recette A », page de login locale) :
  - après le premier lancement de l'app : la séquence AutoFill passe, le sign-in de l'extension ouvre le coffre `RSafe` par mot de passe, la liste s'affiche (coffre vide après la récupération : « No matching items ») ;
  - Realm data sans nom (`dbn` supprimé) : `FinishUpdateView` (« Open oneSafe to finish the update, then come back here. »), et son bouton de fermeture rend la main à Safari ; l'extension ne crée aucun nom.
- **Reste de la recette** : B1 lancé par AutoFill avant le premier lancement de l'app sur une install legacy (couvert par `LaunchSequenceTests`), Bubbles A↔B, export puis import, « Créer une invitation » puis autolock immédiat, et l'iPhone de Nicolas.

### 2026-10-14 — Lot 7 : retrait des lecteurs globaux de `CryptoRepository`

- **7a, archives** : `archive(…safe:…)` prend un `Safe` non optionnel. Sel et token viennent du `RSafe` courant seulement ; le seul appelant, `backup`, passait déjà le coffre de la session.
- **7b, clé Bubbles V0→V1** : `MigrationRepository.legacyEncBubblesMasterKey()` lit `bmk` dans le trousseau (`nil` s'il manque) et `openBubblesMasterKey` l'appelle. `UseCase.legacyEncBubblesMasterKey()` et `CryptoRepository.getEncBubblesMasterKey()` disparaissent. Mutation : une lecture qui rend toujours `nil` fait échouer 3 tests (`SafeMigrationRunnerTests`, `BiometryOwnerTests`).
- **7c, routage** : `MigrationRepository.hasLegacyCrypto()` reprend la lecture de B1 (`readLegacyCrypto()`, trois fichiers non vides). L'ancien `UseCase.hasCryptoStateOnDisk()` disparaît et `hasCryptoStateOnDiskOnSafes()` reprend son nom, celui du PRD. Écart voulu : une crypto legacy avec un fichier vide ne compte plus comme « B1 en attente », comme pour B1. `getMasterSalt()`, `getSearchIndexSalt()` et `cryptoToken()` quittent `CryptoRepository`, avec les lecteurs typés de `FileDirectoryManager` et `AppError.cryptoNoMasterSalt`/`cryptoNoSearchIndexSalt`. Nouveau test : `sislt` vide avant le bootstrap → pas d'état crypto sur disque. Mutation : une présence réduite à `mslt` le fait échouer.
- **7d, suppressions** : le changement de mot de passe de #1 supprime `mslt`, `sislt` et `ct` par `MigrationRepository.deleteLegacyCrypto()` (suppression brute, `FileDirectoryManager.deleteRawConfigurationData(named:)`). `CryptoRepository` ne garde que le slot biométrique (`mk`/`smk`) et `CryptoRepositoryImpl` ne prend plus que le trousseau. Mutation : une suppression vide fait échouer le test des sources legacy de `SafePasswordChangeTests`.
- **Critère** : `git grep` ne trouve plus de lecteur du contenu de `mslt`/`sislt`/`ct`/`bmk` hors `MigrationRepositoryImpl`. Restent, hors critère : les écrivains `FileDirectoryManager.save(masterSalt:)`, `save(searchIndexSalt:)` et `save(cryptoToken:)`, qui ne servent qu'aux tests pour semer une install legacy ; `hasCryptoConfigurationFiles()`, la garde du wipe de réinstallation, qui ne regarde que l'existence de `mslt`/`ct` ; la migration trousseau → fichiers (`migrateFromKeychainToFilesIfNeeded()`), qui recopie des octets sans les interpréter. Le nom `CryptoRepository` est gardé.
- **Vérifications** : suite complète (446 tests unitaires, 13 hébergés) ; builds oneSafe (Debug), oneSafePlus (DebugPlus) et AutoFillCredentialProvider (Debug), sans nouvel avertissement dans les fichiers touchés.
- **Suivant** : lot 8, jalon E2E DEV.

### 2026-10-14 — Lot 8 : jalon E2E DEV et sortie de P6

- **8a, menu Debug** : Réglages > Dev > Debug menu, section « Multi-safe » → « Create a hidden safe ». Le mot de passe se saisit dans une alerte à champ sécurisé (`DebugMenu.showSecureTextInput(title:completion:)`, nouveau, DEV) ; l'action appelle `createSafe(safeId: UUID().uuidString, password:, activateBiometry: false)` puis affiche l'état de migration (nombre de coffres) ou l'erreur. `runMigrationDebugAction` devient `runDebugAction`, partagé par les deux sections. Test (`SafeCreationTests`) : un coffre créé pendant une session laisse la session sur son coffre. Mutation : un `closeSession()` en tête de `createSafe` le fait échouer.
- **8b, recette E2E** (« oneSafe P1 Recette A », app réinstallée, build oneSafeDev, logins par mot de passe) :
  - A par l'onboarding, sans biométrie : 10 items par « Discover », un contact « Alice A » par « Create an invitation », une recherche « Bank » (1 résultat) ouverte ;
  - B par le menu Debug : refusé avec le mot de passe de A (`cryptoPasswordAlreadyUsed`), puis créé avec le sien (`safes: 2`) ; la session reste sur A ;
  - verrouillage, login sur B : Home vide, « Bank » sans résultat, aucun contact ; création d'« Item B » ;
  - verrouillage, login sur A : ses 10 items et sa conversation avec Alice A, pas d'« Item B », introuvable aussi par la recherche ;
  - login sur B, changement de mot de passe : le mot de passe de A est refusé à la ré-authentification ; proposé comme nouveau mot de passe, il est refusé au moment du changement, et l'ancien mot de passe de B reste valable ; changement réussi avec un mot de passe neuf ;
  - verrouillage : l'ancien mot de passe de B est refusé, le nouveau ouvre B (« Item B », et la recherche « Item B » donne 1 résultat : index ré-chiffré) ; A s'ouvre avec toutes ses données.
- **Constats de la recette** (non corrigés) :
  - un nouveau mot de passe déjà pris par un autre coffre est refusé avec l'erreur générique (« Something went wrong »), qui ferme le parcours : `cryptoPasswordAlreadyUsed` est rangé avec les erreurs génériques dans `Error+Extension.swift`. Décision de Nicolas (2026-10-14) : reporté à l'UI multi-coffre, où CA2 et UNIQ-MSG le portent déjà (issue 10) ;
  - l'intro Bubbles n'est pas reproposée dans B : son drapeau reste global jusqu'à B2 (P7), fuite tolérée en DEV.
- **Test ajouté pour la sortie** (`LaunchSequenceTests`) : un coffre migré, avec un item legacy, dont les sources legacy disparaissent ensuite (purge simulée) relance la séquence en `.ready` et va au sign-in. Pas de mutation utile : B1 a trois gardes redondantes (bootstrap, relu dans l'écriture, `RSafe #1` existant).
- **Sortie de P6** :
  - kill pendant le changement de mot de passe : une seule écriture data (lot 3), donc l'ancien mot de passe avant le commit et le nouveau après ; l'index est marqué à reconstruire puis reconstruit, et AutoFill liste les items sans recherche entre les deux (`SafePasswordChangeTests`). Couvert par construction et par les tests, pas par un kill réel ;
  - rejeu de B1 refusé après le changement de #1 : `testLegacyStaleRefusesTheReplay`, `testChangeOfTheMigratedSafeMarksTheLegacySourcesStaleAndDeletesThem` ;
  - une install neuve crée son `RSafe` : recettes du lot 6 et de 8b ;
  - zéro coffre avec `isFirstInstallDone` → onboarding : `testDestinationOrder` ;
  - utilisateur migré jamais routé vers `.recovery` après une purge simulée : nouveau test ci-dessus ;
  - E2E : 8b ;
  - aucun accesseur global : lot 7.
- **Vérifications** : suite complète (448 tests unitaires, 13 hébergés) ; builds oneSafe (Debug), oneSafePlus (DebugPlus) et AutoFillCredentialProvider (Debug), sans nouvel avertissement dans les fichiers touchés.
- **Avant de clore P6** : la recette hors code (B1 lancé par AutoFill avant le premier lancement sur une install legacy, Bubbles A↔B, export puis import, « Créer une invitation » puis autolock immédiat, iPhone de Nicolas). Le fournisseur AutoFill est à réactiver sur « oneSafe P1 Recette A » : l'app y a été réinstallée pour l'E2E.

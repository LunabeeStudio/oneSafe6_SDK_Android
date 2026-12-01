# P5 : Session et authentification sur `RSafe` (L)

Status: done

Source : [PRD.md](../PRD.md) (révision 2), §8 « Plan par phases ». Nommage, tâches et phases à jour : [PRD-rev3.md](../PRD-rev3.md), §4 « P5 », qui prévaut.

Dépendances : P3, P4. P1.1, la correction `CoreCrypto` qui devait précéder le passage du login en async, est satisfaite (#536).

**Objectif** : préparer `RSafe` comme source de vérité pour le login, la biométrie, l'autologin et l'id vu par KMP. **La bascule elle-même (#48) est mergée en fin de P6**, avec les écrivains de crypto. D'ici là, les nouveaux chemins ne sont atteints que par les tests et le menu DEV.

**Gaps** : auth-session-current-safe, auth-password-login-loop, ui-signin-multi-safe-behaviour, rev-biometry-autoprompt, auth-biometry-single-owner, auth-biometric-login-matching, auth-background-autologin-safe, a-autologin-missing-keys, auth-bubbles-key-per-safe, feat-bubbles-master-key-per-safe, data-current-safe-id-bridge, kmp-bubbles-safe-repository, feat-bubbles-safe-provider, ui-current-safe-id-single-source, data-keychain-layout, autofill-kmp-process-constraint, a-in-memory-caches-reset, auth-tests.

**Tâches**
1. **`Modules/UseCases/UseCase+Session.swift`**, sérialisé sur un seul acteur.
   - `openSession(safe, masterKey, searchIndexKey)` :
     1. vérifier que le Realm data est ouvert ;
     2. si une session est ouverte, la fermer et le journaliser ;
     3. `openSessionDatabasesIfNeeded` (app : search, bubbles, import ; AutoFill : search), avec le warm-up hors du main thread à la première session du processus ;
     4. étapes de l'exécuteur avant session, dont V0→V1, qui renvoie la clé bubbles ;
     5. `holder.load(id)` ;
     6. `CoreCrypto.load` ×3, **en dernier** ;
     7. `setLastOpened`, en une écriture ;
     8. `startObserving(safeId)`, dans l'app seulement ;
     9. étapes après session, en arrière-plan.
   - `closeSession()` :
     1. arrêter les observateurs et vider les caches ;
     2. `await beforeUnload` ;
     3. `wipeKeysNow()` ;
     4. `holder.clear()` ;
     5. `searchRepository.reset()` ;
     6. ~~purger la zone de transit d'import~~ : elle survit au verrouillage (décision D39-STAGING du 2026-10-02) ; `openSession` la purge si le coffre ouvert diffère de `lastSafeId` ;
     7. effacer la crypto en attente ;
     8. **garder les Realms ouverts**.
   - `observeIsSafeReady` remplace `isAppAuthenticated`/`observeIsAppAuthenticated` (`UseCase+Authentication.swift:15-17, 48-50`) pour la vingtaine d'environnements. Ceux-ci redémarrent à chaque changement d'id, pas seulement lors d'un passage de false à true.
   - Le pont provisoire de P2.7 est retiré dans #48.
2. **Login par mot de passe** (`authenticate(password:) async`, hors du main actor) :
   - on parcourt `RSafe` par `openingOrder`, sans `pendingDeletion` ni crypto corrompue (D17) ;
   - pour chaque coffre, **une seule** dérivation avec son `masterSalt`, puis le déchiffrement de son `cryptoToken`, et l'effacement des clés qui ne correspondent pas ;
   - aucun coffre ne correspond : erreur de domaine unique ;
   - un coffre correspond : `lastPasswordVerificationDate`, clé de recherche (son `searchIndexSalt`), puis `openSession`, qui déballe **sa** `bmk` ou fait V0→V1 ; une `bmk` présente mais indéchiffrable fait échouer ce login (`cryptoUndecryptableBubblesMasterKey`, parité Android #1183, décision de Nicolas du 2026-10-05) (amendée le 2026-10-05, révision 3.1) ;
   - la date de vérification est écrite pour **le coffre trouvé**, par `updateLastPasswordEnterWithSuccessDate(safeId:)`, dans `authenticate(password:)` seulement, jamais par `authenticateWithBiometry` ni `autoLogin` (SE2, livré avec SE3 de P7.1 dans la même PR) (ajoutée le 2026-10-05, révision 3.1).

   On supprime la double dérivation actuelle (`authenticate` + `areCredentialsValid`, l.52-65).
3. **`SignInViewModel`** (`Features/SignInFeature`, partagé avec AutoFill) :
   - traitement `async` avec loader ;
   - **règle d'erreur du sign-in livrée en P1, gardée** (audit Q4, SE7, adoptée par défaut (2026-10-05), objection possible) : `Strings.SignInScreen.Form.Password.error` pour `CryptoKitError.authenticationFailure` et `cryptoWrongPassword` seulement ; toute autre erreur → `Strings.Error.defaultMessage`, `log` du seul nom de cas ; `storageSafeAlreadyLoaded`, `storageSafeNotLoaded`, les refus Realm, `cryptoUndecryptableBubblesMasterKey` et les erreurs keychain ne s'affichent jamais comme un mauvais mot de passe (leçon de monorepo #12). La règle « toute erreur → mauvais mot de passe » est retirée (amendée le 2026-10-05, révision 3.1) ;
   - champ vidé ;
   - bouton biométrique lié à `hasBiometricSafe()` ;
   - prompt automatique selon D8.
4. **Biométrie à propriétaire unique** (`UseCase+Biometry`, `CryptoRepositoryImpl`) :
   - activation : suppression puis ajout, puis `setBiometryOwner` ; si l'écriture échoue, on supprime l'item ;
   - désactivation réservée au propriétaire ;
   - **login biométrique** : lecture de `mk`/`smk`, **vérification contre le `cryptoToken` du propriétaire** puis, à défaut, de tous les coffres (réparation du propriétaire). Si aucun ne correspond, on supprime `mk`/`smk` et le propriétaire et on retombe sur le mot de passe. Pas de `lpvt` ;
   - `clearKeychainLeftoversIfNeeded` (`UseCase+Crypto.swift:16-20`), `appRepository.clearKeychain` et le reset de récupération **effacent aussi le propriétaire** et rafraîchissent le publisher ;
   - appelants à brancher : `SecurityOptionViewModel`, `HomeViewModel:226`, `HomeView:873`, `WarningsEnvironment:85`, `SettingsViewModel:25`, `UseCase+PasswordVerification:16`, `UseCase+Crypto:130`.
5. **Autologin** (`UseCase+Crypto.swift:65-80`) :
   1. `holder.lastSafeId` ;
   2. son `RSafe` ;
   3. les clés persistées, et **un item absent ou `nil` est un échec dur** (P1.4) ;
   4. vérification du token contre `RSafe(lastSafeId)` ;
   5. `openSession`.

   En cas d'échec : effacement, LockedWindow maintenue, login affiché. On supprime `loadDatabases`/`unloadDatabases` de ce chemin. Dans `didBecomeActive`, `AppState` lit `bcaao` sur le `RSafe(lastSafeId)`.
6. **KMP** (`BubblesSafeRepositoryImpl.swift`) :
   - `__currentSafeId()` lève `OSRepositoryError(SAFE_ID_NOT_LOADED)` ;
   - **un seul** `FlowNullableWrapper` et **un seul** `FlowWrapper` pour `isSafeReady`, créés dans `init` et alimentés par le holder et `CoreCrypto.isLoaded`, et non plus par `database.isLoaded` (l.32) ;
   - `UseCase.safeId()` et `UseCase+Archive.swift:473` passent par la session ;
   - la constante est `Safe.migratedSafeId` (P1.5) : `StorageConstant` n'existe pas.
7. **`CryptoRepositoryImpl`** : les sels, le token et la `bmk` sont lus dans le `RSafe` courant. Les accesseurs vers les fichiers ne restent qu'en lecture dans `UseCase+Migration`.
8. *(La bascule est déplacée en P6.8.)*
9. **AutoFill** : session 100 % Swift, sans passer par Koin.

**Ajouts de la révision 3.1** (ajoutée le 2026-10-05, révision 3.1 ; détail et tests : [PRD-rev3.md](../PRD-rev3.md), révision 3.1, P5) :
- **SE1** (P5.1) : la purge de la zone de transit compare au coffre rendu par `loadSafe(id:)` (coffre d'avant), jamais à `lastSafeId` relu après ; un `nil` compte comme « coffre différent ».
- **SE4, « session ouverte »** (P5.1) : `openSession` teste `currentSafeId != nil` **ou** clés chargées, ferme (log sans id) puis charge ; toute erreur après `loadSafe(id:)` appelle `unloadSafe()` et `wipeKeysNow()` avant de relancer. Tests `SessionTests` : id chargé sans clés → `authenticate` réussit ; `CoreCrypto.load` qui lève → `currentSafeId == nil`.
- **SE5, `closeSession` robuste** (P5.1) : insensible à l'annulation, chaque étape au mieux, `unloadSafe()` toujours exécuté ; sans session, seuls l'arrêt des observateurs, les caches et `tmp/fileReadEditTemp/` ; le bloc `beforeUnload` est lu dans l'acteur au moment de l'exécuter. Tests : appelant annulé juste après `logout()`, `logout()` sans session deux fois, `deleteBeforeUnloadBlock()` avant l'étape 2.
- **BU1** (P5.1, étape 1) : la purge des messages envoyés devient `UseCase.removeOldSentMessages()`, tâche suivie, une seule à la fois, **annulée et attendue** en étape 1 de `closeSession`, démarrée seulement si la session est sur l'id capturé ; l'annulation par SKIE est vérifiée ici. Test : `closeSession` pendant la purge → aucun message supprimé. *(Amendée le 2026-10-07, lot 9 : la purge est arrêtée sans attente à l'étape 1, puis attendue après le bloc avant déchargement et avant l'effacement des clés ; [ADR 0006](../../adr/0006-ios-file-de-session.md), amendement.)*
- **SE6, autologin par `openSession`** (P5.5) : `loadPersistedMasterKeys()` rend les trois clés sans toucher à l'état ; seul `openSession` charge par `CoreCrypto.load(main:searchIndex:bubbles:)`. Test : `logout()` puis `autoLogin()` immédiat ; gate de PR : aucun `CoreCrypto.load…` hors d'`openSession`.
- **SE7 / audit Q4** : P5.3 amendé ci-dessus.
- **SE8, lectures pendant un verrouillage** (nouvelle tâche P5.10) : une lecture `UseCase` qui échoue en `storageSafeNotLoaded` pendant un verrouillage est ignorée sans alerte ni log avec id ; si la valeur conditionne une action destructrice (`ImportSafeItemModeConfigurationViewModel.safeIsEmpty`), l'action est refusée. Un test par exemple (corbeille, destination de déplacement).
- **BI1, effacement de la biométrie** (P5.4) : `mk`/`smk` et `isBiometryOwner` effacés seulement sur `errSecItemNotFound` ou un `cryptoToken` qu'aucun coffre ne déchiffre ; annulations, autres erreurs keychain et erreurs après la vérification remontent sans rien effacer. Test `BiometryOwnerTests`.
- **BU3** (P5.6) : `currentSafeIdFlow()` émet la valeur courante, `nil` compris, de façon synchrone dans `init`, puis à chaque changement ; même règle pour `isSafeReady`. Test : `.first()` rend immédiatement, avec et sans session.
- **BU4** (P5.6) : `SAFE_ID_NOT_LOADED` et les codes de perte de session → `Strings.Error.defaultMessage`, `log` du seul code (Swift seulement ; la partie `noMatchingContact` est en P8B).
- **TE3, `SessionTests`** : aucun `RSafe` éligible → `cryptoWrongPassword` ; deux coffres, chaque mot de passe ouvre le sien, clés de l'autre effacées ; `RSafe` corrompu sans interrompre la boucle ; cas SE2 en P5 : démarrage à froid, `lastSafeId == nil` → date du coffre ouvert (les cas à deux coffres passent en P7, issue 08, puisque jusqu'à P7.1 l'Impl écrit encore `lpvt` global) (amendée le 2026-10-05, révision 3.1), SE4, SE5 ; un réglage illisible n'empêche aucun coffre de s'ouvrir (ST1).
- **TE4, effets par coffre** (P5.8) : A, fermeture, B → `getInactivityAutolockOption()` rend la valeur de B ; sans session → `lastSafeId` puis défaut.

**Sortie** — tests :
- ordre de la boucle, aucune correspondance, clés non retenues effacées ;
- propriétaire et auto-réparation, clé biométrique périmée ;
- prompt automatique ;
- « verrouiller puis login » rapide qui garde les nouvelles clés ;
- autologin sur un coffre supprimé, ou sans items persistés ;
- V0→V1 par le chemin biométrique et par AutoFill ;
- le flow Bubbles émet `nil` puis le nouvel id ;
- aucun sink qui s'accumule sur 20 cycles.

**Dépendances** : P3, P4 (P1.1 satisfaite par #536).

## Comments

### 2026-10-05 — Révision 3.1

- **P5.3** : la règle « toutes les erreurs → mauvais mot de passe » est retirée ; la règle d'erreur du sign-in livrée en P1 est gardée (audit Q4, adoptée par défaut, objection possible).
- **`bmk`** : décision de Nicolas, parité Android #1183 : une `bmk` présente mais indéchiffrable fait échouer le login du coffre, dans l'app et dans AutoFill (P1.4, déjà codé).
- Écarts SE1, SE2 (avec SE3 de P7.1), SE4 à SE8 (P5.10 nouvelle), BI1, BU1, BU3, BU4, TE3 et TE4 ajoutés avant la sortie. Aucune modification KMP.

### 2026-09-29 — Reporté depuis P1 (tâche `CoreCrypto`)

- **Refus d'écrasement.** `CoreCrypto.load(scope:)` ne refuse pas encore d'écraser des clés déjà chargées. `openSession` doit s'en charger, ou charger les trois clés en une seule opération sous le verrou.
- **Compteur de génération unique.** Il couvre les trois clés à la fois : recharger une seule clé après un `unload()` annule l'effacement des trois. Aucun chemin actuel n'y mène, mais `openSession`/`closeSession` doivent garder cette propriété, sinon passer à un compteur par clé.

### 2026-10-02 — Révision 3 : dépendances et décisions

- **Dépendances** : P1.1 est satisfaite (#536). P5 attend P3 et P4.
- **CORECRYPTO-LOAD** : `openSession` vérifie qu'aucune clé n'est chargée, et un nouveau `CoreCrypto.load(main:searchIndex:bubbles:)` charge les trois clés sous le verrou et lève si des clés sont présentes. `changePassword` passe par `wipeKeysNow()` avant de recharger.
- **D39-STAGING** : `closeSession` ne purge plus la zone de transit d'import. Elle est purgée au lancement, à l'ouverture d'un coffre différent de `lastSafeId`, et à la fin, à l'échec ou à la fermeture de l'import.
- Détail des tâches à jour : [PRD-rev3.md](../PRD-rev3.md), §4 « P5 » et §5.1.

### 2026-10-06 — Repris de P3 : exécuteur par coffre

- L'exécuteur par coffre de P3 (tâche 5) arrive ici, branché sur `openSession` :
  - V0→V1 et V1→V2, avec le contrat MI4 et la règle CR1 sur la `bmk` ;
  - les tests prévus dans `SafeMigrationRunnerTests`.
- **Banc UseCases** : P3 l'a remplacé par des tests au niveau des repositories, avec un faux keychain (`KeychainManaging`). Il arrive donc ici : la tâche 0 de P3 (`UseCases` et `DependencyInjection` reliés à `oneSafeTests`, `DependenciesProvider` de test). `SessionTests`, `SafeMigrationRunnerTests` et les tests que P1 lui avait laissés en dépendent.
- Détails : [PRD-rev3.md](../PRD-rev3.md), §4 « P3 », tâche 5, et ADR §15.5.

### 2026-10-06 — Repris de P4

- Cas de TE6 qui passent par les use cases, à couvrir avec le banc UseCases : position racine, recherche dichotomique et sous-arbre de corbeille avec deux coffres cachés ; 13ᵉ recherche récente qui n'évince que le coffre courant. Au niveau des repositories, P4 couvre déjà le remplacement des 12 recherches d'un seul coffre.
- Caches vidés à `closeSession` (sortie de P4) : cache de l'index de recherche, caches de contacts et de messages Bubbles. P4 les lie déjà à la session (ADR 0003), mais ne les vide qu'au `logout()` d'aujourd'hui.
- `TestSafeSeeder` : faire varier l'`openingOrder` du coffre testé, avec les tests d'authentification.
- Méthodes `__…` appelées par KMP : elles résolvent `.current` au moment de l'appel (ADR 0002). Vérifier qu'aucun appel KMP ne survit à un changement de coffre une fois `openSession` et `closeSession` en place.

### 2026-10-07 — Triage et pont jusqu'à #48

- **Pont jusqu'à #48** (adopté par défaut le 2026-10-07, objection possible) :
  - les points d'entrée de l'app (`authenticate(password:)`, `authenticateWithBiometry(prompt:)`, `autoLogin()`, `setupAuthentication`) lisent encore la crypto legacy jusqu'à #48. Aucun build ne lit la crypto dans `RSafe` sans ses écrivains (P6.8) ;
  - ils passent dès P5 par l'acteur de session et par le cœur qu'ils partagent avec `openSession` : fermeture d'une session ouverte, `loadSafe(id:)`, chargement des trois clés en une opération, nettoyage sur erreur. Le coffre est le #1 du pont P2.7 ;
  - la partie propre à `RSafe` d'`openSession` (Realms de session, exécuteur par coffre, `updateLastOpened`, purge de la zone de transit) et la boucle de login sur `RSafe` ne sont atteintes que par les tests jusqu'à #48, qui bascule les points d'entrée ;
  - `logout()` garde `unloadDatabases()` jusqu'à #48 (ADR §15.4, point 4), hors de `closeSession()`, qui garde les Realms ouverts.
- **Lots**, dans cet ordre, chacun avec ses tests ciblés :
  1. P5.0, banc UseCases ;
  2. cœur de session : P5.1 sans la partie `RSafe`, SE4, SE5, SE6, BU1, CORECRYPTO-LOAD, correction de `clearReadEditTemporaryDirectory()`, garde d'écriture des fichiers en clair ;
  3. `openSession` complet et exécuteur par coffre (V0→V1, V1→V2, MI4, CR1), SE1 ;
  4. login par mot de passe et sign-in : P5.2, P5.3, TE3, SE2 (cas à un coffre) ;
  5. biométrie à propriétaire unique : P5.4, BI1 ;
  6. autologin : P5.5 ;
  7. `BubblesSafeRepositoryImpl` : P5.6, BU3, BU4 ;
  8. `CryptoRepositoryImpl`, `AppState`, AutoFill et lectures pendant un verrouillage : P5.7 à P5.10, TE4.
- **Banc UseCases** (lot 1) : `oneSafeTests` est relié à `UseCases` et `DependencyInjection`. Les paquets `ZxcvbnSwift` et `TLDExtractSwift`, reliés d'abord, en sont retirés à la recette (voir plus bas). `UseCaseTestBench` enregistre les Impl sur une racine temporaire, dans `setUp` et non dans `init`, car XCTest crée toutes les instances de test avant de lancer le premier. Un nouvel enregistrement remplace l'instance déjà construite (`LazyDictionary.set`). Les Impl encore liés à un singleton (`CryptoRepositoryImpl`, `FileRepositoryImpl`, `AppRepositoryImpl`, `SettingsRepositoryImpl`, `PasswordVerificationRepositoryImpl`, et `MigrationRepositoryImpl` avec son faux keychain) reçoivent leurs paramètres d'injection dans le lot qui les teste.

### 2026-10-07 — Lots 1 et 2 livrés

- **Lot 1, banc UseCases** : `UseCaseTestBench` et `BubblesFacadeTests`, avec les tests de la façade Bubbles que P1 avait laissés : `isBubblesAvailable()` faux quand bubbles est refusé ou déchargé, vrai une fois chargé, et saut de `startBubblesObservers()`. Les sauts de `migrateMessagesOrderIfNeeded()` passent avec l'exécuteur par coffre (lot 3).
- **Lot 2, cœur de session** : décisions dans l'[ADR 0006](../../adr/0006-ios-file-de-session.md) :
  - une file sous verrou ordonne ouvertures et fermetures dans l'ordre des appels, et non un acteur ;
  - `CoreCrypto` ne garde que les clés : `load(main:searchIndex:bubbles:)` avec refus d'écrasement, `replaceKeys(main:searchIndex:)`, `getPersistedMasterKeys()`. `unload()` disparaît ;
  - le bloc avant déchargement passe dans l'état de session, rattaché au coffre qui l'enregistre ;
  - le changement de mot de passe remplace les clés sans passer par « non authentifié » (CORECRYPTO-LOAD amendé) ;
  - `areBiometryCredentialsValid(prompt:)` est avancé de P6.3.
- Livré aussi :
  - `isAppAuthenticated()` exige les clés et l'id ; `observeCurrentSafeId()` existe ;
  - `authenticate(password:)` est `async`, sans double dérivation ;
  - l'autologin passe par la file (SE6) ;
  - `clearReadEditTemporaryDirectory()` ne vide plus que `tmp/fileReadEditTemp/`, ce qui corrige le dossier d'import extrait qui disparaissait au verrouillage (issue 09) ;
  - garde d'écriture des fichiers en clair ;
  - `ItemContentEnvironment` annule sa tâche de rechargement ;
  - `removeOldSentMessages()` (BU1), appelée par `OneSafeAppViewModel`, dont le déclencheur ne change qu'en P7.11.
- Tests : `SessionTests` (20), `CoreCryptoKeysTests` (6, ex-`CoreCryptoUnloadTests`), tests hébergés de l'autologin adaptés. 238 tests unitaires et 13 tests hébergés passent. Aucun nouvel avertissement SwiftLint, diff KMP vide, `CoreCrypto.load` appelé seulement dans `UseCase+Session.swift`.
- **Instable** (non lié) : `BubblesIsolationTests.testHasContactFollowsTheSession` a échoué une fois sur la suite complète, machine saturée (charge à 46), puis a passé trois fois seul. Son attente de 2 s est courte quand la machine est chargée.
- **Reste à vérifier en recette** (fin de P5) : l'annulation de la purge des messages envoyés traverse bien SKIE jusqu'à la boucle KMP, et le verrouillage pendant un import garde le dossier extrait.

### 2026-10-07 — Lot 3 livré : `openSession` et exécuteur par coffre

- `openSession(_:masterKey:searchIndexMasterKey:)` passe par la même file que la fermeture, dans cet ordre :
  1. Realm data ouvert ;
  2. fermeture d'une session ouverte, journalisée sans id ;
  3. Realms de session (app : search, bubbles, import ; AutoFill : search) ;
  4. étapes d'avant session, qui rendent la clé Bubbles ;
  5. `loadSafe(id:)` ;
  6. `updateLastOpened(id:)` ;
  7. dans l'app : observateurs Bubbles, puis purge de la zone de transit si le coffre diffère de celui rendu par `loadSafe(id:)` (SE1) ;
  8. clés chargées en dernier ;
  9. étapes d'après session en arrière-plan.

  Une erreur à partir de l'étape 5 efface clés et id avant d'être relancée. Jusqu'à #48, seuls les tests l'atteignent.
- Exécuteur (`UseCase+Migration.swift`) :
  - V0→V1 : `bmk` de `RSafe`, sinon `bmk` legacy du keychain, sinon générée, écrite en *compare-and-set* ; une `bmk` indéchiffrable ou une erreur keychain fait échouer l'ouverture sans écriture (CR1) ;
  - V1→V2 : app seulement, après la session ;
  - `updateVersion` n'abaisse jamais la version (MI4).
- **Adoptés par défaut (2026-10-07, objection possible)** :
  - **V1→V2 garde la portée `.current`.** Le déchiffrement KMP des dates d'envoi dépend des clés de la session. L'étape ne démarre que si la session est sur son coffre ; si la session change en cours de route, les écritures croisées sont refusées (P4) et l'étape sera rejouée. La règle MI4 « jamais `currentSafeId` » ne s'applique donc qu'à V0→V1.
  - **Purge de la zone de transit au mieux.** Un échec est journalisé sans faire échouer l'ouverture : un Realm import refusé bloquerait sinon tout login dans un autre coffre.
  - **`updateLastOpened` avant les clés.** Son échec fait échouer l'ouverture, comme toute erreur après `loadSafe(id:)`.
- Banc : `CryptoRepositoryImpl.init(fileDirectoryManager:keychain:)`, `KeychainManaging` étendu aux items `mk`, `smk` et `bmk` (faux en mémoire), `IconDirectoryManager.init(rootDirectoryUrl:)`, et les repositories d'import injectables. `seedSafe(...)` est partagé par le banc.
- Tests : `SafeMigrationRunnerTests` (11) et 7 tests d'ouverture dans `SessionTests` (SE1, fermeture de la session ouverte, échecs après `loadSafe(id:)`).

### 2026-10-07 — Lot 4 : boucle de login par mot de passe

- `authenticateOnSafes(password:)` (`internal`) :
  - parcourt les `RSafe` par `openingOrder`, sans ceux en `pendingDeletion` ni ceux dont le sel, le sel d'index ou le jeton est vide ;
  - une dérivation par coffre jusqu'au premier dont le jeton se déchiffre, erreurs par coffre rattrapées ;
  - les clés des coffres non retenus sont effacées en mémoire ; aucun coffre → `cryptoWrongPassword` ;
  - puis la date de vérification du coffre trouvé (SE2), la clé de recherche de son `searchIndexSalt`, et `openSession`.

  #48 la fait appeler par `authenticate(password:)`, qui garde jusque-là le chemin legacy (déjà `async`, sans double dérivation depuis le lot 2).
- `SignInViewModel` efface le mot de passe après un login réussi (« champ vidé », lu comme : rien ne reste en mémoire après le login ; adopté par défaut, objection possible).
- **Reporté** :
  - le loader visible : `IconButton` n'a pas d'état de chargement, et son rendu est une décision de design. Le login est déjà hors du main thread et le bouton reste désactivé pendant le login. Jusqu'à #48, une seule dérivation, aussi rapide qu'avant ;
  - le bouton biométrique et le prompt automatique passent au lot 5 avec `isBiometrySignInAvailable()`.
- Tests (`SessionTests`) : chaque mot de passe ouvre son coffre, ordre de la boucle, mauvais mot de passe, aucun coffre, coffre en suppression, crypto vide ou indéchiffrable sans arrêt de la boucle, date de vérification au démarrage à froid (SE2). `PasswordVerificationRepositoryImpl` devient injectable.

### 2026-10-07 — Lot 5 : biométrie à propriétaire unique

- Chemins `RSafe` internes (`UseCase+Biometry.swift`) :
  - `activateBiometryOnSafe(password:)` : une dérivation, comparée à la clé chargée ; suppression puis ajout de `mk`/`smk`, puis `updateBiometryOwner(id:)`. Si cette écriture échoue, les items sont supprimés ;
  - `deactivateBiometryOnSafe()` : réservée au propriétaire ;
  - `isCurrentSafeBiometryOwner()` et `hasBiometryOwner()` ;
  - `authenticateWithBiometryOnSafes(prompt:)` : lit `mk`/`smk`, cherche le coffre dont le `cryptoToken` se déchiffre (le propriétaire d'abord, puis les autres, avec réparation au mieux du propriétaire), puis `openSession`.
- Règle BI1 : `mk`/`smk` et le propriétaire ne sont effacés que si un item manque (`cryptoNoBiometryMasterKey`) ou si aucun coffre ne correspond. L'erreur rendue est alors `cryptoNoBiometryMasterKey`, et le sign-in retombe sur le mot de passe. Une annulation, une autre erreur keychain ou une erreur après la vérification (`openSession`) remontent sans rien effacer.
- Public, corps legacy jusqu'à #48 : `isBiometrySignInAvailable()`, qui pilote le bouton et le prompt automatique du sign-in (D8). `observeIsBiometryActivated()` rend un `AnyPublisher` (ADR §15.3). `clearKeychainLeftoversIfNeeded()` efface aussi le propriétaire, au mieux : au lancement, le Realm data n'est pas encore ouvert avant #48.
- Tests : `BiometryOwnerTests` (10). Le faux keychain simule une lecture annulée.

### 2026-10-07 — Lot 6 : autologin sur `RSafe`

- `autoLoginOnLastSafe()` (`internal`) :
  - Realm data ouvert ;
  - `lastSafeId`, puis son `RSafe`. Un coffre absent ou en suppression est un échec dur (`storageSafeNotLoaded`) ;
  - clés persistées lues puis effacées. Une clé absente est un échec dur (P1.4) ;
  - vérification du jeton du coffre, puis `openSession`.

  La clé Bubbles persistée n'est plus utilisée sur ce chemin : `openSession` déballe la `bmk` du coffre. Jusqu'à #48, l'autologin de l'app reste sur le pont legacy, qui passe déjà par la file (SE6).
- La lecture et l'effacement des clés persistées sont injectés en une closure (`autoLoginOnLastSafe(takePersistedMasterKeys:)`) : les tests ne touchent jamais au vrai keychain.
- La boucle par mot de passe, le login biométrique et l'autologin sur `RSafe` ouvrent d'abord le Realm data : avant #48, `logout()` décharge encore les Realms.
- Les étapes d'après session (V1→V2, et l'ordre des messages du pont legacy) deviennent une tâche suivie, que `closeSession` annule et attend à l'étape 1, comme la purge des messages envoyés. Une étape ne survit donc plus à sa session. La suite complète l'a montré : une étape encore en cours lisait le Realm pendant que le `tearDown` du banc supprimait sa racine.
- Tests (`SessionTests`) : réouverture du dernier coffre, autologin juste après `logout()` (SE6), sans dernier coffre, coffre supprimé, sans clés persistées, clés d'un autre coffre. `BiometryOwnerTests` : V0→V1 par le login biométrique. V0→V1 par AutoFill est couvert par `SafeMigrationRunnerTests`.

### 2026-10-07 — Lot 7 : pont KMP `BubblesSafeRepositoryImpl`

- `__currentSafeId()` rend l'id de la session et lève `OSRepositoryError` `SAFE_ID_NOT_LOADED` sans session (P5.6). Jusqu'à #48, `logout()` décharge encore les Realms, donc `isBubblesAvailable()` est faux pendant un verrouillage et garde les entrées Bubbles ; la garde de session de BU2 arrive avec #48.
- Un seul `FlowNullableWrapper` (`currentSafeIdFlow()`) et un seul `FlowWrapper` (`isSafeReady()`), créés dans `init`. Ils reçoivent la valeur courante, `nil` compris, de façon synchrone, puis chaque changement de la session et des clés (BU3). `isSafeReady` vaut « clés chargées et id en session », et ne lit plus `database.isLoaded`. Aucun changement de `FlowWrapper.kt`.
- `prepareArchiveDataImport` lit l'id de la session par `requireCurrentSafeId()` au lieu du pont KMP (P5.6).
- BU4 : `OSError+Extension.swift` rend `Strings.Error.defaultMessage` pour les codes de perte de session, et ne journalise que le code : `SAFE_ID_NOT_LOADED`, `SAFE_ID_NOT_READY_TIMEOUT`, les clés non chargées d'`OSCryptoError` et `BUBBLES_MASTER_KEY_NOT_LOADED`. La partie `NO_MATCHING_CONTACT` reste en P8B.
- Tests : `BubblesSafeRepositoryTests` (7) : premier élément immédiat avec et sans session, `nil` puis le nouvel id, même flow après 20 sessions, `isSafeReady`, `__currentSafeId()`. Le bundle de test ne contient toujours aucune copie de KMP (`nm`).

### 2026-10-07 — Lot 8 : crypto, `AppState`, AutoFill, lectures pendant un verrouillage

- **P5.7** : les chemins `RSafe` (boucle par mot de passe, biométrie, autologin, exécuteur) lisent sels, jeton et `bmk` dans le `Safe`, jamais par les accesseurs globaux de `CryptoRepository`. `CryptoRepositoryImpl` lit encore les fichiers legacy jusqu'à #48 : aucun build ne lit la crypto dans `RSafe` sans ses écrivains. Le retrait des accesseurs reste en P6.6.
- **P5.8** :
  - `AppState` relit `getInactivityAutolockOption()` à chaque changement de `observeCurrentSafeId()` ;
  - l'app réapplique la surveillance de proximité à chaque changement du coffre ou de l'option, désactivée sans session (D41) *(précisé le 2026-10-08 : voir la revue du lot 9)* ;
  - `UseCase.updateProximityLockOption(_:)` ne touche plus `UIDevice`, et `UseCase+Settings.swift` n'importe plus UIKit. `openSession` et `closeSession` n'appellent aucun code UIKit.
- **P5.9** : la session AutoFill n'appelle aucun code KMP. Pas d'observateurs Bubbles, de purge des messages ni d'étapes d'après session. Sur le chemin `RSafe`, seul le Realm search est ouvert ; le chemin legacy, livré jusqu'à #48, charge encore tous les Realms. Couvert par `SafeMigrationRunnerTests` (chemin `RSafe`) et par `SessionTests` sur le chemin legacy (paramètre `isAutoFill`) : purge non rouverte et aucune étape d'après session (`hasAfterSessionSteps()`, revue du lot 9). L'absence d'observateurs Bubbles dans AutoFill n'est vérifiée qu'en recette. *(Couverte le 2026-10-08 par `LegacyAuthenticationTests.testAutoFillSessionStartsNoBubblesObserver`, avec la contre-épreuve dans l'app ; [issue 02](02-p1-durcissement-mono-coffre.md).)*
- **P5.10 (SE8)** : `ImportSafeItemModeConfigurationViewModel.safeIsEmpty` vaut « non vide » si la lecture échoue, donc *Remplacer* demande confirmation (IE3). La corbeille et la destination de déplacement ignoraient déjà l'erreur (`try?`), sans alerte ni log. Vérification en recette : la cible app n'a pas de banc.
- **TE4** passe en P7 avec P7.1 : jusqu'aux réglages par coffre, `getInactivityAutolockOption()` lit encore l'option globale.

### 2026-10-07 — Recette de fin de P5

- Build `oneSafeDev` de P5 sur un simulateur jetable, par-dessus les données d'une install existante. Vérifiés :
  - onboarding, login par mot de passe, changement de mot de passe (l'app reste déverrouillée et les items se déchiffrent) ;
  - activation de Face ID, vérification biométrique des réglages, login Face ID au démarrage à froid ;
  - verrouillage en arrière-plan puis autologin, verrouillage d'inactivité ;
  - brouillon d'édition gardé par le bloc avant déchargement et rendu après le verrouillage ;
  - import interrompu par un verrouillage : l'archive extraite dans `tmp/` survit, le mot de passe est accepté et l'import se termine (correction de `clearReadEditTemporaryDirectory()`, lot 2) ;
  - lien d'import ouvert pendant le verrouillage : proposé après le login.
- **Deux régressions trouvées et corrigées** :
  - **plantage au lancement** (lot 1) : relier `ZxcvbnSwift` et `TLDExtractSwift` à `oneSafeTests` en plus d'`UseCases` fait d'eux des `_PackageProduct.framework` dynamiques, que l'app n'embarque pas (« Library missing »). Ils sont retirés de la cible de test, et `@testable import UseCases` compile sans eux. Build propre et suite complète verts (287 tests unitaires, 13 hébergés) ;
  - **import dans un dossier vide** (p4.7) : les items arrivaient à la racine. L'import passe l'id du dossier comme `defaultRootId` ([amendement de l'ADR 0005](../../adr/0005-ios-parent-inconnu-a-la-regeneration-des-ids.md)). Tests `ArchiveImportTests` (3). `SafeItemIconRepositoryImpl` et `SettingsRepositoryImpl` deviennent injectables pour le banc. Vérifié dans l'app.
- Hors P5 : le mot de passe d'une des archives de la QA d'interop est inconnu (aucun identifiant de test ne déchiffre son jeton), d'où un « mot de passe incorrect » attendu.
- À comparer avec `develop` : un lien d'import ouvert juste après un login au démarrage à froid a été ignoré une fois ; renvoyé, il a fonctionné.
- Non couvert : la proximité (non simulable). AutoFill : recette faite au lot 9.

### 2026-10-07 — Lot 9 : corrections de la revue de fin de P5

- **Revue** : 7 relecteurs (session, crypto, migration, intégration, tests, conventions, plan), chaque constat vérifié par un relecteur contradictoire, puis un critique de complétude. 62 constats : 51 confirmés, aucun haut ; 6 antérieurs à P5 ; 5 réfutés.
- **Défauts corrigés** (décisions dans l'[amendement de l'ADR 0006](../../adr/0006-ios-file-de-session.md)) :
  - double login : le bouton Face ID et la touche Entrée restaient actifs pendant la dérivation, et le second login fermait la session que le premier venait d'ouvrir. L'ouverture du coffre déjà ouvert avec la même clé ne fait plus rien, et le sign-in bloque ces deux déclencheurs ;
  - AutoFill : un « X » pendant la dérivation laissait une session ouverte après la fin de la requête. Un login demandé avant une déconnexion ne s'ouvre plus après elle (compteur de déconnexions) ;
  - `AppState` : la déconnexion d'un verrouillage en arrière-plan relançait le minuteur d'inactivité, qui remplaçait l'autologin par le mot de passe (par exemple après le Centre de contrôle). Le minuteur n'est plus relancé quand l'option ou le coffre change pendant un verrouillage *(étendu par la revue du lot 9 : plus jamais armé pendant un verrouillage)* ;
  - `AppState` : l'autologin, devenu async, n'était pas suivi. La tâche est gardée, un second retour au premier plan ne relance rien, et un nouveau passage en arrière-plan l'interrompt et enchaîne une déconnexion couverte par une tâche d'arrière-plan *(précisé par la revue du lot 9 : le retour suivant demande le mot de passe)* ;
  - proximité : couper la surveillance à la fermeture rallumait l'écran juste après un verrouillage par proximité. Le lot 9 l'avait gardée après la fermeture ; la règle retenue ensuite est dans la revue du lot 9 ci-dessous (**D41 précisée le 2026-10-08**) ;
  - photos et vidéos de la caméra, et copies du sélecteur en échec, restaient en clair dans `tmp` depuis que la purge se limite à `tmp/fileReadEditTemp`. Elles sont supprimées après usage, en succès comme en échec *(la photo de la caméra prise pour l'icône de l'item restait encore : corrigé par la revue du lot 9)* ;
  - fermeture : le bloc avant déchargement attendait la fin de la purge et des étapes d'après session. Il passe avant ces attentes, et une purge demandée pendant la fermeture ne démarre plus ;
  - V1→V2 n'écrit la version 2 que si l'ordre des messages a été migré (rien quand bubbles est refusé), et l'étape vérifie l'annulation ;
  - BI1 : la biométrie `RSafe` ouvre le Realm data avant de lire le keychain, sans quoi l'effacement du propriétaire échouait sans bruit ;
  - activation biométrique : un échec après la suppression des anciens `mk`/`smk` remet tout à zéro (éléments et propriétaire) ;
  - chemins `RSafe` : lectures après les opérations de session déjà en file, et ligne `RSafe` relue dans la file avec refus d'un coffre en suppression.
- **Tests** (34 de plus, 324 au total, avant la revue du lot 9 ci-dessous) :
  - `LegacyAuthenticationTests` (7) : onboarding, login par mot de passe, mauvais mot de passe, login biométrique, `mk`/`smk` supprimés sans biométrie, `bmk` indéchiffrable, changement de mot de passe sans passer par « non authentifié » ;
  - `SessionTests` : ouverture idempotente (legacy et `RSafe`), login demandé avant une déconnexion, `RSafe` aux réglages illisibles (ST1, TE3), `bmk` indéchiffrable d'un coffre puis un autre qui s'ouvre (CR1), fermeture annulée par son appelant, bloc supprimé pendant qu'une déconnexion attend, ordre bloc puis purge, purge refusée pendant une fermeture, étapes d'après session annulées et attendues, AutoFill (purge non rouverte, fin de requête puis nouvelle requête, « X » pendant la dérivation) ;
  - `BiometryOwnerTests` : `areBiometryCredentialsValid` (bon coffre, autre coffre, annulation), activation en échec, erreur keychain inconnue et `smk` annulé sans effacement, nettoyage du propriétaire quand la biométrie est indisponible, clé absente avec Realm data déchargé ;
  - `SafeMigrationRunnerTests` : étapes observées par la tâche que planifie `openSession` (app et AutoFill), version 1 gardée quand bubbles est refusé, version jamais abaissée, étape manquante (TE5) ;
  - `BubblesSafeRepositoryTests` : un seul abonnement à l'état des clés pour 20 cycles ;
  - `ArchiveImportTests` : export et import avec bubbles refusé ;
  - tests affermis : « verrouiller puis login » (barrière tenue pendant le login), appelant annulé (sans seconde fermeture), délais de 1 s portés à 5 s.

  Vérification par mutation : voir la liste des paires test / correctif dans la revue du lot 9 ci-dessous.
- **Recette AutoFill** (fournisseur activé à la main, page de connexion locale) : Face ID active → déverrouillage et remplissage ; Face ID désactivée → mot de passe, mauvais mot de passe refusé, recherche, remplissage ; un nouveau mot de passe est demandé à chaque requête ; aucun plantage ni erreur Kotlin ; l'app se rouvre ensuite normalement.
- **Reports, avec destination** :
  - cas TE6 par les use cases (position racine, recherche dichotomique, corbeille avec coffres cachés, 13ᵉ recherche récente) → P8, où le PRD place TE6 ;
  - caches vidés à `closeSession` (index de recherche, contacts et messages Bubbles) et aucun appel KMP qui survit à un changement de coffre → P8 (8B, 8D) ;
  - restes de P1 : `deleteItems` et les appelants d'`updateConsultedDate` → P8 (8D) ; garde de `clearKeychainDataOnFirstInstallIfNeeded` (keychain réel et app group, donc tests hébergés) → P6, avec la séquence de lancement de #48 ; suppression des clés persistées par l'autologin réel → P6 (#48 remplace `autoLogin()`) ;
  - BU1, annulation de la vraie purge KMP à travers SKIE : vérification manuelle seulement, qui demande des messages envoyés expirés d'une vraie conversation → recette de P8 (8B) ;
  - SE8 (confirmation de *Remplacer* après une lecture en échec pendant un verrouillage) et BU4 (message des erreurs de perte de session) : app seulement, manuels → recette de P8 ;
  - dossiers temporaires du processus partagés par les tests (`tmp/unarchive`, `tmp/fileReadEditTemp`) → P8 (8E) ;
  - loader du sign-in et test unitaire de TE4 → P7 ([issue 08](08-p7-reglages-par-coffre-release-a.md)) ;
  - obligations de #48 → [issue 07](07-p6-cycle-de-vie-crypto-bascule.md).
- **Antérieurs à P5**, notés pour P8 ([issue 09](09-p8-isolation-n-coffres.md)) : annulation sans effet de `reloadInMemoryInfoTask`, `mk`/`smk` effacés sur un blocage Face ID au lancement (le propriétaire ne l'est pas encore : voir [issue 07](07-p6-cycle-de-vie-crypto-bascule.md), obligations de #48), clés réelles non effacées quand l'ouverture échoue, chemin du fichier Realm possible dans un log de chargement.

### 2026-10-08 — Revue du lot 9

- **Revues** : trois revues contradictoires en lecture seule, chaque constat vérifié par un relecteur chargé de le réfuter, puis un critique de complétude :
  - lot 9 : 35 constats, 29 confirmés, 5 antérieurs à P5, 1 réfuté ;
  - premières corrections : 19 constats, 12 confirmés, 2 antérieurs, 2 réfutés, 3 du critique ;
  - secondes corrections : 20 constats, 8 confirmés, 8 antérieurs, 4 réfutés ; le critique n'a rien ajouté. Confirmés et antérieurs sont tous traités ci-dessous.
- **Défauts corrigés** (décisions dans l'[amendement de l'ADR 0006](../../adr/0006-ios-file-de-session.md)) :
  - **brouillon écrasé** : une fermeture tombée entre le rechargement des clés par l'autologin et le rendu du brouillon (par exemple un retour en arrière-plan juste après l'autologin) enregistrait l'éditeur vidé par-dessus le brouillon. Le bloc avant déchargement ne fait plus rien tant que les champs sont vidés, et le brouillon n'est plus effacé à sa lecture ;
  - **éditeur vide enregistrable** (antérieur à P5) : un retour sans brouillon lisible laissait l'éditeur vidé, et *Enregistrer* effaçait les valeurs et l'icône de l'item. L'éditeur est reconstruit depuis l'item, et *Enregistrer* ne fait rien tant que les champs sont vidés ;
  - **masques perdus** (antérieur à P5) : le brouillon ne gardait pas les masques des champs (carte, IBAN, numéro de sécurité sociale, nombre, mois/année). Après un verrouillage, *Enregistrer* stockait la valeur affichée et effaçait les masques, et le champ mois/année affichait une erreur. Le brouillon garde les masques, avec des clés optionnelles pour relire les anciens brouillons ;
  - **brouillon effacé avant d'être réécrit** (antérieur à P5) : le bloc supprimait le brouillon avant d'écrire le nouveau. L'écriture, atomique, le remplace ;
  - **rendu non annulable** (antérieur à P5) : le rendu du brouillon et la reprise de l'observation des changements, une seconde après, survivaient à un verrouillage suivant. Ils forment une tâche annulée par le verrouillage ;
  - **brouillon laissé sur disque** : fermer l'éditeur par glissement ou par la navigation (`dismissSheets`) laissait le brouillon et `filesAutolock`. Le bloc est enregistré avec un identifiant, et le view model qui disparaît supprime son bloc, son brouillon et `filesAutolock`, seulement si ce bloc est encore le sien. Le brouillon est aussi effacé au démarrage d'une édition et au lancement ou à la fermeture de l'app ;
  - **autologin annulé avant de lire le compteur** : il ouvrait quand même la session. Il vérifie l'annulation juste après la lecture, avant de prendre les clés persistées ;
  - **autologin interrompu** : les clés persistées sont effacées et le verrouillage devient un verrouillage d'inactivité. Le sign-in est affiché au retour au premier plan, pas pendant le passage en arrière-plan, pour que la biométrie automatique se déclenche ;
  - **minuteur d'inactivité** : il n'est plus armé pendant un verrouillage, y compris par un toucher sur la fenêtre de verrouillage, qui faisait échouer un login par mot de passe en cours. Il est arrêté à tout verrouillage, y compris celui des réglages, qui laissait un minuteur orphelin (antérieur à P5) ;
  - **verrouillage d'inactivité ou par proximité pendant un autologin** : il l'interrompt ;
  - **verrouillage par proximité différé** (antérieur à P5) : il s'appliquait même si l'app n'était plus active ou si une déconnexion était déjà en cours. Il vérifie maintenant les deux ;
  - **caméra** (antérieur à P5, aussi sur `develop`) : annuler la caméra de l'éditeur laissait `shouldPreventAutoLock` à vrai, et l'app ne se verrouillait plus en arrière-plan. Le drapeau est remis à faux à toute fermeture de la caméra. La photo prise pour l'icône de l'item est aussi supprimée de `tmp` ;
  - **Face ID `RSafe`** : une déconnexion pendant l'invite pouvait finir en erreur de Realm déchargé. Le compteur est relu juste après les lectures keychain ;
  - **plantage au retour d'un autologin** (trouvé en recette) : `ContactRepositoryImpl` rangeait les abonnements des flux KMP dans un `Set<AnyCancellable>` partagé, modifié depuis plusieurs threads de coroutines (`EXC_BAD_ACCESS` dans `getAllContactsFlow(safeId:)`). Le défaut existait, mais P5 l'expose : chaque ouverture de session ré-émet l'id du coffre (BU3) et relance ces flux. Le Set est protégé par un `OSAllocatedUnfairLock`, comme dans `EnqueuedMessageRepositoryImpl`, et le cache des contacts devient un `CurrentValueSubject` (le `@Published` était lu et écrit sans verrou depuis ces mêmes threads) ;
  - **éditeur jamais libéré** (antérieur à P5, trouvé en recette) : deux closures gardées dans l'état de la vue retenaient l'éditeur fermé par glissement ou par la navigation, et son bloc avant déchargement continuait à enregistrer des brouillons. Elles sont libérées à la disparition de l'écran ;
  - **Face ID automatique perdue** (antérieur à P5, trouvé en recette) : le sign-in qui apparaît pendant que l'app n'est pas encore active (démarrage à froid lent, retour d'arrière-plan) abandonnait sa biométrie automatique au bout de 200 ms sans jamais réessayer. Il la relance quand la scène devient active ;
  - **proximité, D41 précisée le 2026-10-08** (décision de Nicolas, [ADR 0001](../../adr/0001-ios-multi-safe-storage-option-a.md)) : la détection ne sert qu'à verrouiller. Elle n'est active que tant qu'un coffre est déverrouillé ; hors session, elle est coupée. À la fermeture, la coupure attend que le capteur soit découvert, pour ne pas rallumer l'écran après un verrouillage par proximité ; en arrière-plan, elle se fait tout de suite. Un autologin qui réussit capteur couvert réactive la surveillance, et le capteur couvert doit alors verrouiller (vérification sur appareil, issue 08).
- **Point vérifié** : un verrouillage manuel (réglages) ne lance pas Face ID automatiquement (`.locked(shouldShowBiometry: false)`, comme sur `develop`). Le bouton Face ID reste disponible.
- **Tests** : 17 de plus pendant la revue, 341 tests unitaires et 13 hébergés au total (51 de plus qu'avant le lot 9) :
  - `SessionTests` (8) : coffre passé en suppression avant son ouverture, login par mot de passe qui attend la déconnexion en file, déconnexion pendant un autologin `RSafe`, autologin `RSafe` annulé, étapes d'après session lancées par l'app, bloc avant déchargement sans attendre les étapes annulées, aucune étape d'après session dans AutoFill, bloc supprimé seulement par son propriétaire ;
  - `LegacyAuthenticationTests` (6, 13 au total) : déconnexion pendant un login par mot de passe, pendant l'onboarding, pendant un login Face ID et pendant un autologin, autologin annulé, autologin qui ouvre le coffre migré ;
  - `BiometryOwnerTests` (1) : déconnexion pendant un login Face ID `RSafe`, avec Realm déchargé de façon déterministe ;
  - `SafeMigrationRunnerTests` (1) : étape V1→V2 annulée ;
  - `BubblesIsolationTests` (1) : flux et lectures de contacts en parallèle pendant l'observation (500 tâches) ;
  - tests affermis : appelant annulé sans annuler le bloc ; purge refusée sans session (le test était vide) ; nettoyage du propriétaire sans dépendre de la biométrie du simulateur ; l'export garde les items quand bubbles est refusé.
- **Vérification par mutation** : chaque test ci-dessous échoue quand on retire le correctif indiqué, et seulement lui.
  - ouverture idempotente : `testOpeningTheOpenSessionAgainKeepsIt`, `testOpeningTheOpenSafeAgainKeepsItsSession` ;
  - compteur vérifié dans la file : `testLoginRequestedBeforeALogoutIsDropped`, `testAutoFillCancelDuringTheSignInLeavesNoSession` ;
  - bloc avant déchargement avant les attentes : `testBeforeUnloadRunsWithoutWaitingForTheCancelledPurge`, `testBeforeUnloadRunsWithoutWaitingForTheCancelledAfterSessionSteps` ;
  - purge rouverte hors AutoFill seulement : `testAutoFillSessionDoesNotResumeTheSentMessagesPurge` ; purge fermée pendant la fermeture : `testSentMessagesPurgeDoesNotStartDuringAClose` ;
  - étapes d'après session : `testAutoFillSessionStartsNoAfterSessionSteps`, `testMessagesOrderStepKeepsTheVersionWhenBubblesIsRefused`, `testCancelledMessagesOrderStepKeepsTheVersion` ;
  - biométrie : `testMissingBiometryKeyErasesTheOwner` (Realm data ouvert avant le keychain), `testFailedActivationLeavesNoBiometry`, `testKeychainLeftoversCleanupClearsTheOwner`, `BiometryOwnerTests.testLogoutDuringABiometryLoginDropsItsOpening` (compteur relu après le keychain) ;
  - chemins `RSafe` : `testSafeMarkedForDeletionBeforeItsOpeningIsNotOpened`, `testPasswordLoginWaitsForThePendingLogout`, `SessionTests.testLogoutDuringAnAutoLoginDropsItsOpening`, `SessionTests.testCancelledAutoLoginKeepsThePersistedKeys` ;
  - points d'entrée livrés : `LegacyAuthenticationTests.testLogoutDuringAPasswordLoginDropsItsOpening`, `testLogoutDuringTheSetupDropsItsOpening`, `testLogoutDuringABiometryLoginDropsItsOpening`, `testLogoutDuringAnAutoLoginDropsItsOpening`, `testCancelledAutoLoginKeepsThePersistedKeys` ;
  - bloc possédé : `testBeforeUnloadBlockIsOnlyDeletedByItsOwner` ;
  - verrou des flux de contacts : `testContactFlowsCanBeRequestedConcurrently` (le processus de test plante sans le verrou).
- **Sans test unitaire** (cible app sans banc) : `AppState`, sign-in et éditeur sont vérifiés en recette sur simulateur. La proximité et la caméra, sans capteur ni caméra sur simulateur, sont vérifiées sur appareil réel.
- **Recette sur simulateur** (2026-10-07 et 2026-10-08, simulateur jetable, Face ID activé en cours de recette) :
  - création et édition, puis verrouillage en arrière-plan ou d'inactivité : brouillon rendu au retour ; deux verrouillages d'affilée ; autologin interrompu → mot de passe, puis brouillon rendu ;
  - Enregistrer, Annuler et fermeture par glissement après un verrouillage : brouillon effacé du disque ;
  - champ masqué (numéro de carte) gardé après trois verrouillages, puis enregistré avec son masque d'affichage ;
  - trois retours d'autologin d'affilée avec l'éditeur ouvert : aucun plantage (le plantage des contacts se reproduisait avant le correctif) ;
  - démarrage à froid : Face ID se lance tout seul ; verrouillage depuis les réglages : sign-in sans Face ID automatique, bouton disponible.
- **Recette sur appareil réel** (2026-10-08, faite par Nicolas sur un iPhone 14 Pro Max sous iOS 27.0.1) :
  - le build de `d68bd9f27` est installé par-dessus la oneSafe 6 Dev 6.25.0 (618) de l'appareil, et ses données sont migrées au premier lancement ;
  - caméra, avec le verrouillage *En changeant d'app* sur *Immédiatement* : caméra annulée depuis *Ajouter une info* > *Photo* puis depuis l'icône de l'item, fermée par glissement, et photo prise. Dans chaque cas, le passage en arrière-plan verrouille l'app, et le brouillon est rendu après le déverrouillage ;
  - proximité, avec *Verrouiller immédiatement* puis *Verrouiller avec un léger délai* : capteur couvert avec un coffre déverrouillé → écran éteint et app verrouillée, message de confirmation une fois le capteur découvert, sans Face ID automatique ;
  - sur le sign-in, le capteur n'éteint pas l'écran ; un verrouillage capteur couvert suivi d'un passage en arrière-plan coupe la surveillance ; *Aucun verrouillage au survol* n'a aucun effet ;
  - reste à vérifier : l'autologin qui réussit capteur couvert ([issue 08](08-p7-reglages-par-coffre-release-a.md)).

### 2026-10-08 — P5 terminée

- Livré en douze commits de code :
  - lots 1 et 2 (`56b22da6c`) : banc UseCases et file de session ;
  - lot 3 (`41a1ae8cd`) : `openSession` depuis la ligne `RSafe` et exécuteur par coffre ;
  - lot 4 (`57fb30d04`) : boucle de login par mot de passe sur `RSafe` ;
  - lot 5 (`e7172f656`) : biométrie à propriétaire unique ;
  - lot 6 (`7e080712e`) : autologin sur le dernier coffre ;
  - lot 7 (`28c1557d6`) : pont de l'id du coffre de session vers KMP ;
  - lot 8 (`03cfe1ee4`) : options de verrouillage et proximité qui suivent le coffre de session, et lecture en échec pendant un verrouillage (P5.7 et P5.9 étaient déjà couverts par les lots précédents) ;
  - recette (`b503aada9`, `532c531b7`) : paquets retirés de la cible de test, dossier d'import gardé ;
  - lot 9 (`e139b488a`, `b941e3581`, `e370730d5`) : corrections des revues de fin de P5.
- Décisions dans l'[ADR 0006](../../adr/0006-ios-file-de-session.md), amendée le 2026-10-07 et le 2026-10-08, et D41 précisée dans l'[ADR 0001](../../adr/0001-ios-multi-safe-storage-option-a.md).
- Sortie :
  - 341 tests unitaires et 13 hébergés passent à la fin du lot 9, puis 353 et 13 après l'ajout d'`ArchiveInteropTests` ([issue 09](09-p8-isolation-n-coffres.md)) ;
  - builds Plus et AutoFill verts, aucune nouvelle alerte SwiftLint, diff KMP vide face à `develop` ;
  - recettes sur simulateur (2026-10-07 et 2026-10-08) et sur appareil réel (2026-10-08).
- Pont jusqu'à #48 : les points d'entrée de l'app lisent encore la crypto legacy. La partie propre à `RSafe` n'est atteinte que par les tests et le menu DEV jusqu'à la bascule de fin de P6.
- Reporté :
  - en P6 ([issue 07](07-p6-cycle-de-vie-crypto-bascule.md)) : obligations de #48, garde de `clearKeychainDataOnFirstInstallIfNeeded` et suppression des clés persistées par l'autologin réel ;
  - en P7 ([issue 08](08-p7-reglages-par-coffre-release-a.md)) : loader du sign-in, test unitaire de TE4, proximité avec un autologin capteur couvert et option de proximité par coffre ;
  - en P8 ([issue 09](09-p8-isolation-n-coffres.md)) : TE6, caches vidés à `closeSession`, restes de P1 (`deleteItems`, appelants d'`updateConsultedDate`), BU1, SE8, BU4, dossiers temporaires partagés par les tests, et les défauts antérieurs à P5.

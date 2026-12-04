# P3 : Migration des installs existantes (L, cœur du risque)

Status: done

Source : [PRD.md](../PRD.md) (révision 2), §8 « Plan par phases ». Nommage, tâches et phases à jour : [PRD-rev3.md](../PRD-rev3.md), §4 « P3 », qui prévaut.

Dépendances : P1, P2.

**Objectif** : chaque install obtient **exactement un** `RSafe` complet. La migration est sans clé, idempotente, résiste aux crashs et ne supprime aucune source legacy. Un échec laisse un état explicite.

**Gaps** : data-legacy-migration, auth-legacy-crypto-migration, data-per-safe-migration-version, feat-bubbles-message-order-migration, feat-bubbles-master-key-per-safe (V0→V1), data-backup-ownership (attribution), data-app-visit-per-safe (flags legacy), data-config-files-per-safe (lecture), auth-app-state-zero-safe-recovery, rev-migration-pending-state, rev-recovery-gate, rev-icloud-main-thread, rev-migration-process-gate, feat-autofill-signin-and-migration, a-deletedatabase-open-files, a-plus-reset-in-place, feat-debug-tools (reset Plus), data-test-harness (fixtures).

**Tâches**
1. **`Modules/UseCases/UseCase+Migration.swift`**. Ordre dans `didFinishLaunching` (actif à partir de la bascule #48) :
   1. wipe de réinstallation (P1.3) ;
   2. `clearKeychainLeftoversIfNeeded` ;
   3. `migrateFromKeychainToFilesIfNeeded` ;
   4. **`doInitKoin`, synchrone, à sa place actuelle**, avant toute attente. Il n'ouvre plus aucun Realm (P1.5), et `OneSafeAppViewModel` peut résoudre ses use cases KMP au premier rendu (`oneSafeAppViewModel.swift:25-26`, `oneSafeApp.swift:26`) ;
   5. puis, dans une `Task`, hors du main thread : `openDataDatabaseIfNeeded` (warm-up du Realm data), B1, puis B2 ;
   6. fin de la `Task` : `appState.resetState()` sur le main actor (il n'y a pas de `recalculateState()`) ;
   7. après le lancement, en arrière-plan : l'attribution des sauvegardes.

   `AppState` **démarre en `.bootstrapping` sans lecture Realm dans son `init`** : `getInactivityAutolockOption()` passe dans le calcul d'état, `calculateState()`, que `resetState()` appelle (`AppState.swift:59-62`). L'écran `.bootstrapping` affiche « Réessayer » en cas d'échec, sans sign-in ni « + ».
2. **B1** (tout processus, sans clé, **Realm data seulement**). Il lit en brut `mslt`, `sislt`, `ct`, les options `iao`/`bcaao`/`cpo`/`pvi`/`plo` et **`lpvt` brut** (pas via `FileDirectoryManager.swift:69-77`), plus `isBiometryActivated()` sans UI.

   Définitions :
   - **crypto legacy** = complète (`mslt` + `sislt` + `ct`), partielle (au moins un, pas tous) ou absente ;
   - **données** = `RSafeItem` > 0 dans le Realm data, **ou** fichier Realm bubbles présent (nom `bbls` résolu et fichier existant). Le Realm bubbles n'est pas ouvert avant la session (D39).

   | Crypto legacy | Données | `isFirstInstallDone` | Résultat de B1 | Routage |
   |---|---|---|---|---|
   | complète | oui / non | vrai / faux | écriture de `RSafe #1` + `bootstrapVersion = 1` | `.locked` |
   | partielle | oui | vrai / faux | **garde #1133** : aucune écriture | `.recovery` |
   | absente | oui | vrai / faux | **garde #1133** : aucune écriture | `.recovery` |
   | partielle | non | vrai / faux | `bootstrapVersion = 1`, sans `RSafe` ; les fichiers partiels sont gardés jusqu'à la purge D16 | `.onboarding` (`createSafe`) |
   | absente | non | faux | install neuve : `bootstrapVersion = 1`, sans `RSafe` | `.onboarding` |
   | absente | non | vrai | ex-« migration d'iPhone » sans rien à récupérer : `bootstrapVersion = 1`, sans `RSafe` | **`.onboarding`** (D18 R-A) ; en R-B, sign-in avec « + » |

   L'écriture de `RSafe #1` se fait en **une seule écriture**, qui revérifie `RMigrationState.bootstrapVersion < 1`, l'absence de la clé primaire `migratedSafeId` et `!legacyStale`. Elle contient :
   - l'insertion de `RSafe(id: migratedSafeId, openingOrder: 0, version: 0, encBubblesMasterKey: nil, isBiometryOwner, settings copiés + défauts, userDefaultsImported: false)` ;
   - la réparation des éventuels `safeId == ""` du Realm data (autorisée tant que seul le #1 existe) ;
   - `bootstrapVersion = 1`.

   **Dans AutoFill** : refus si `isObsoleteKeyStillExisting()` ou si `dbn` manque.
3. **B2** (app seulement, **limité à `RSafe(migratedSafeId)`**, guidé par son `settings.userDefaultsImported`, une écriture). Il recopie les clés UserDefaults par coffre et les flags de visite (correspondances du §5.2 et des notes de recherche) et fixe `createdAt = firstInstallDoneDate`.
   - `createSafe` pose toujours `userDefaultsImported = true` : un nouveau coffre n'hérite jamais des réglages legacy, dont l'autorisation Spotlight.
   - Un coffre créé par la récupération suit la même règle (D17).
   - B2 est activé quand les lectures basculent (P7). En attendant, il est prêt et testé.
4. **Exécuteur par coffre** (branché à `openSession` en P5) : une seule passe ordonnée, la version est incrémentée dans l'écriture de l'étape, l'exécuteur **s'arrête au premier échec**, et chaque étape déclare `.anyProcess`/`.appOnly`, sa phase (avant ou après ouverture de session) et `blockLogin`/`deferToNextLogin`. Dans AutoFill, il s'arrête sans erreur à la première étape `.appOnly`.
   - **V0→V1** (`.anyProcess`, **avant session, avant le chargement des clés dans `CoreCrypto`**, bloquante). Elle reçoit la master key du coffre et renvoie la clé bubbles. Elle est exécutée par **tous** les chemins de login : mot de passe, biométrie (`UseCase+Authentication.swift:67-79`) et AutoFill. L'autologin suit toujours une session qui l'a déjà passée. Lecture brute de `bmk` :
     - trouvée et déchiffrable : copie dans `RSafe` ;
     - `errSecItemNotFound` : génération et enveloppe, écrite en *compare-and-set* (`encBubblesMasterKey == nil` revérifié dans l'écriture), dans tout processus (D42) ;
     - trouvée mais **indéchiffrable** : échec du login de ce coffre par `AppError.cryptoUndecryptableBubblesMasterKey`, **dans l'app comme dans AutoFill**, sans régénération ; la version reste à 0 (parité Android #1183, Validée (Nicolas, 2026-10-05), code de P1.4 déjà changé) (amendée le 2026-10-05, révision 3.1) ;
     - autre erreur keychain : échec du login, la version reste à 0, on réessaie au prochain login.
   - **V1→V2** (`.appOnly`, après session, reportable) : `migrateMessagesOrderIfNeeded` (`UseCase+Bubbles.swift:189-218`), limitée aux contacts du coffre. Elle ne fait rien si `safeMessagesOrderMigrated` est vrai.
   - Les nouveaux coffres naissent à la dernière version.
5. **Attribution des sauvegardes** (app, arrière-plan, idempotente, clé `location:fileName`) :
   - `RBackupRecord(#1, .local)` pour `Documents/autoBackup` (`ArchiveRepositoryImpl.swift:355-357`), puis `RBackupRecord(#1, .iCloud)` via `getAllICloudAutoBackupUrls` (l.359-361, dossier l.449-460), jamais sur le main thread ;
   - les placeholders `.icloud` sont attribués par leur nom ;
   - en fin de tâche, `backupsAttributed = true` ;
   - la même tâche est rejouée juste avant le premier `createSafe` supplémentaire (P9) tant qu'un seul `RSafe` a existé.
6. *(déplacé en P6.2 : la récupération dépend de `createSafe`.)*
7. **AutoFill** (`CredentialProviderViewController.viewDidLoad`) : `openDataDatabaseIfNeeded` sans création de nom, puis B1. Écran « Ouvrez oneSafe pour terminer la mise à jour » si `dbn` manque, ou si B1 refuse ou échoue (nouvelle clé Loco). Search n'est ouvert qu'au login (D44).
8. **Resets et actions DEV** :
   - relancer B1 (`bootstrapVersion = 0` + suppression de `RSafe #1`), **refusé si `legacyStale`** (D46) ;
   - simuler une purge legacy ;
   - **reset Plus** (`SettingsView.swift:313`) : `realm.deleteAll()` dans chacun des quatre Realms, en gardant les fichiers de noms, puis effacement du keychain et `fatalError`. Seul le build DEV garde `deleteDatabase` (D43).
9. **Fixtures binaires**. Dossiers `db/` + `configuration/` extraits d'un simulateur avec `xcrun simctl get_app_container <udid> <bundleId> groups`, **sans aucune fonction d'export dans l'app**, depuis :
   - un build `develop` (data v4, search v3, bubbles v3) ;
   - un build de branche (v5 + `RSafe` brouillon) ;
   - des builds anciens.

   Cas couverts :
   - install complète ;
   - **install antérieure à `8dea6faf7` (sans `bbls`)** et **install antérieure à `90b4f302d` (sans `srch`)** : les noms sont créés et `.bootstrapping` aboutit ;
   - **onboarding neuf** ; **récupération** ; **kill entre l'écriture de `ct` et `loadDatabases`** ;
   - `bmk` absente (générée) ; `bmk` indéchiffrable (login refusé dans l'app puis dans AutoFill, rien d'écrit, amendée le 2026-10-05, révision 3.1) ;
   - sel absent avec données ; sel absent sans données ; crypto partielle avec et sans `isFirstInstallDone` ; `isFirstInstallDone` sans aucune donnée (→ onboarding) ;
   - `lpvt` absent et non inventé ;
   - `dbn` absent alors que `db/` contient un Realm orphelin (→ refus) ;
   - erreur keychain en V0→V1 ;
   - kill à chaque étape ;
   - app et AutoFill en concurrence, avec une seule ligne à l'arrivée ;
   - AutoFill avec des clés obsolètes ;
   - exécuteur en contexte AutoFill ;
   - placeholder `.icloud` ;
   - utilisateur migré après une purge simulée : **jamais** routé vers `.recovery` ;
   - B2 recopie les bonnes valeurs et ne touche pas un 2ᵉ coffre ;
   - rejeu de B1 refusé après un changement de mot de passe ;
   - reset Plus avec AutoFill ouvert ;
   - gros index search (durée, mémoire).

**Ajouts de la révision 3.1** (ajoutée le 2026-10-05, révision 3.1 ; détail et tests : [PRD-rev3.md](../PRD-rev3.md), révision 3.1, P3) :
- **MI5 / audit Q15, Realm data refusé au lancement** (tâche 1, `.bootstrapping`) : « Réessayer » ne sert qu'aux échecs transitoires ; un refus **permanent** du Realm data (`storageOrphanRealmFile`, `storageUnreadableDatabaseName`, refus ST3) mène à **`.recovery`** ; rien n'est supprimé avant le choix de l'utilisateur, et la récupération confirmée supprime les fichiers refusés (adoptée par défaut (2026-10-05) ; amendée le 2026-10-09 par Nicolas, voir l'[issue 07](07-p6-cycle-de-vie-crypto-bascule.md)). Cas : restauration partielle (`configuration/dbn` absent, Realm data présent) après « sauvegarde iCloud autorisée » désactivée puis migration d'iPhone (hypothèse H1 de monorepo #413). Détails tranchés le 2026-10-09 (DATA-REALM-REFUSED-DETAILS fermée). Test : orphelin data au lancement → `.recovery`, fichier intact jusqu'à la récupération ; échec transitoire → « Réessayer ».
- **MI1, valeur legacy absente ou illisible** (tâches 2 et 3) : absente → défaut de `SafeSettings.defaultValue(now:)` ; illisible ou du mauvais type → même défaut, `log` sans id ; B1 n'écrit une option que si `X(rawValue:)` réussit (suite de ST1) ; seuls `mslt`, `sislt` et `ct` peuvent faire refuser B1 ; un fichier legacy de 0 octet compte comme absent (Android #1162). Tests : `iao` illisible, UserDefaults du mauvais type, clé absente, `mslt` de 0 octet → crypto « partielle ».
- **MI2, clés legacy figées** (P3.0) : `MigrationRepositoryImpl` lit par une `private enum LegacyKey: String` à valeurs explicites, jamais par les cas vivants de `FileKey`/`UserDefaultsKey` ; un test fige les chaînes et le format stocké des dates et des enums.
- **MI3, fixtures à valeurs distinctes** : chaque clé legacy à une valeur distincte et non par défaut (dont `dontRemindShareAlert`, la clé mal orthographiée, `.distantPast`), une assertion par propriété de `RSafeSettings` dans `LegacySafeMigrationTests` et `LegacySettingsMigrationTests`.
- **MI4 et TE5, contrat de l'exécuteur** (tâche 4) : chaque étape reçoit l'id du coffre et ne lit jamais `currentSafeId` ; `RSafe.version` écrit par `updateVersion(_:id:)` après chaque étape, jamais abaissé ; une étape en échec appelée une seule fois ; version de `0..<lastSafeVersion` sans étape → `AppError.storageMissingSafeMigrationStep`, login refusé (Swift seulement, pas de code KMP). `SafeMigrationRunnerTests` : `bmk` générée persistée dans `RSafe` avant d'être chargée, et un second login déchiffre la même ; `bmk` indéchiffrable → échec dans l'app et dans AutoFill, `RSafe` inchangé.
- **CR1** (audit Q2 tranchée par Nicolas, parité) : plus de régénération à écrire ni de *compare-and-set* sur l'ancienne valeur ; seul reste le *compare-and-set* de la génération d'une `bmk` absente (`encBubblesMasterKey == nil` revérifié dans l'écriture).
- **FI1, ordre des resets** (tâche 8, reset Plus) : `closeSession()`, `realm.deleteAll()` Realm par Realm, puis blobs, icônes, vignettes, cache Nuke, Spotlight, `mk`/`smk`, puis `resetAppState()`. Test : après un reset Plus, `filesStorage/` et `icons/` sont vides.
- **UX4 / audit Q9, « Réessayer » après 10 s sans erreur** : **refusé** le 2026-10-09 par Nicolas, comme Android (voir l'[issue 07](07-p6-cycle-de-vie-crypto-bascule.md)) ; texte d'origine : si accepté, sans annuler l'écriture en cours, et ajouté à la simulation DEV.
- **Attribution au #1** (tâche 5, Notion Q6) : la règle du plan est gardée (adoptée par défaut (2026-10-05), objection possible) : les fichiers iCloud présents lors de l'attribution, y compris ceux d'un autre appareil, sont attribués au #1 (parité Android `migrateBackup`).
- **DO6 / audit Q16, branche `origin/feat/macos-target`** (décision de Nicolas) : jamais mergée dans la branche d'intégration ; si elle arrive sur `develop` avant P3, P3.1 et P3.2 sont rebasées sur son `AppBootstrap.swift`.

**Sortie** : fixtures vertes, puis mise à jour depuis l'App Store (items, fichiers, icônes, contacts, Face ID, sauvegardes locales et iCloud, autolock non par défaut) : `RSafe` inspecté, pas de blocage du main thread. **Dépendances** : P1, P2.

## Comments

### 2026-10-05 — Révision 3.1

- V0→V1 suit la décision de Nicolas sur la `bmk` (parité Android #1183) : une `bmk` présente mais indéchiffrable fait échouer le login dans l'app comme dans AutoFill, sans régénération ; une `bmk` absente est toujours générée. La règle de régénération de cette issue est retirée.
- MI5 (audit Q15, `.recovery` sans suppression de l'orphelin, adoptée par défaut ; amendée le 2026-10-09 : la récupération confirmée le supprime) et les écarts MI1 à MI4, TE5, FI1, UX4 (en attente) et DO6 ajoutés avant la sortie, ainsi que la règle d'attribution au #1 (Notion Q6, gardée).

### 2026-10-06 — P3 livrée, périmètre réduit

- **Livré**, de `71827debe` à `10eb943e5` (poussé) :
  - les lecteurs bruts des sources legacy, `KeychainManaging` et les clés legacy figées (tâche 0, sans banc UseCases) ;
  - B1 (tâche 3) et B2 (tâche 4) ;
  - l'attribution des sauvegardes (tâche 6) ;
  - les actions du menu Debug et le reset Plus en place (tâche 8).
- **Reporté** :
  - l'exécuteur par coffre (tâche 5) passe en P5 ;
  - la séquence de lancement (tâche 1), `.bootstrapping` (tâche 2), l'écran AutoFill « Ouvrez oneSafe » (tâche 7) et MI5 passent en P6, avec la bascule #48 ;
  - les fixtures binaires (tâche 9) sont remplacées par des fixtures écrites par programme et par la recette d'une vraie install.
- **Tests** : 47 nouveaux, dans `LegacySourcesTests`, `LegacySafeMigrationTests`, `LegacySettingsMigrationTests`, `BackupAttributionTests` et `RealmManagerTests`. Ils couvrent chaque ligne de la table B1, la garde #1133, les re-vérifications dans l'écriture et MI1 à MI3. Au total, 184 tests `oneSafeTests` et 12 tests hébergés passent ; les builds AutoFill et Plus aussi.
- **Recette** sur le clone « Test B », une install existante avec Face ID et un contact Bubbles :
  - B1 rend `migrated`, puis `alreadyBootstrapped` ;
  - B2 importe les réglages, et une sauvegarde locale est attribuée ;
  - après une purge simulée, le rejeu de B1 est refusé ;
  - le fichier Realm data contient `RSafe #1` avec les options legacy copiées.
- **Revue** : quatre points corrigés dans `10eb943e5`. Le principal : un conteneur iCloud indisponible laissait l'attribution ouverte, et des sauvegardes arrivées plus tard pouvaient être attribuées au #1, contre D20. Le cinquième point n'est pas retenu, et l'obligation qui en découle pour #48 est consignée dans l'ADR (§15.5, point 7).
- **Signatures et choix** (objection possible) : ADR §15.5. B1 ne doit pas être branché au lancement avant #48 (point 4).

### 2026-10-16 — Recette de mise à jour sur une vraie install (simulateur)

- **Ancienne build** : merge-base avec `develop` (`39860245b`), plus les correctifs Xcode 27 appliqués sans commit, compilée dans un worktree jetable (supprimé ensuite). App désinstallée sur « oneSafe P1 Recette A », puis onboarding avec Face ID.
- **Données legacy** : dossiers et items de découverte, affichage en liste, tri par date d'ajout ; vérification du mot de passe mensuelle, verrouillage à 5 min d'inactivité et 10 s au changement d'app, presse-papiers effacé à 2 min ; logo et titre désactivés, création depuis le presse-papiers activée ; sauvegarde auto tous les 7 jours (une sauvegarde locale) ; Spotlight avec l'identifiant ; Bubbles avec aperçu chiffré et un contact « Carol » en attente.
- **Nouvelle build installée par-dessus** (HEAD `16ff62308`, sans désinstaller) : au premier lancement, Face ID ouvre directement la Home. Items, affichage, tri et conversation Carol sont là. Tous les réglages ci-dessus sont gardés ; « Date of last backup » montre la sauvegarde legacy, attribuée au coffre.
- **Menu Debug, « Migration state »** : `bootstrapVersion 1`, `backupsAttributed true`, `legacyPurgeVersion 1`, `legacyStale true`, 1 coffre, 1 enregistrement de sauvegarde, coffre migré en version 2, propriétaire de la biométrie, `userDefaultsImported true`. Dans le groupe d'apps, les fichiers legacy `mslt`, `sislt`, `ct`, `iao`, `cpo`, `lpvt`, `pvi` et `st` ont disparu après le déverrouillage. Les noms de Realm (`dbn`, `idbn`, `bbls`) et l'icône restent, et un Realm de plus est créé.
- **Flag `multiSafeUI` activé ensuite** : onglets *This safe* / *App wide*. Le mot de passe du coffre migré est refusé pour un nouveau coffre D. D est créé avec « No, thanks » sur la biométrie : il est vide, sans rien du coffre migré. Après un verrouillage, Face ID rouvre bien le coffre migré.
- **Non fait** : AutoFill avant la première ouverture de l'app après la mise à jour (la désinstallation coupe le fournisseur AutoFill, que Nicolas doit réactiver), appareil réel.

# Plan de bataille multi-coffre iOS, option A (stockage aligné sur Android), révision 2

> **Remplacée le 2026-10-02 par la [révision 3](PRD-rev3.md)** pour le nommage, les tâches et les phases. Ce document reste la référence du contexte long (rappel Android, écarts, décisions D1 à D46). En cas de conflit, la révision 3 et l'[ADR 0001](../adr/0001-ios-multi-safe-storage-option-a.md) amendé font foi.

> **Décisions tranchées le 2026-09-29** (voir [ADR 0001](../adr/0001-ios-multi-safe-storage-option-a.md), section Statut) : (a) `RMigrationState` et `RBackupRecord` acceptés ; (b) D35, pas de `RSafeFile` en v1, acceptée ; (c) D34, clé distante `multiSafeCreationDisabled` **rejetée** : Android n'a pas de flag distant et `app-maintenance` ne sert pas au feature flagging, donc le force-upgrade reste le seul levier ; (d) D18, D20 et D41 acceptées. Les passages de ce PRD sur la clé distante sont caducs.


Branche `feature/ios/prepare-multi-safe` (nommée `feature/ios/multi-safe` jusqu'au 2026-10-01). HEAD était `3878c67fe` (un merge de `develop`) et le commit de travail est `1b8ed5625`. Plan établi le 2026-09-29, en lecture seule sur le code de la branche à ce moment-là.

**Cette révision remplace le plan de l'option B et intègre la revue du plan A** (trois lentilles : contraintes, fidélité au code, complétude). J'ai vérifié chaque remarque dans le code avant de l'appliquer. Les remarques réfutées ou rendues sans objet sont listées à la fin, avec leurs preuves. Les notes de recherche et `gaps.json` ont servi de données. J'ai revérifié dans le code tous les faits sur lesquels le plan s'appuie :

- **`RealmManager.swift`** :
  - le singleton est `nonisolated(unsafe)` (l.17) ;
  - les versions sont data = 5, import = 2, search = 3, bubbles = 3 (l.31-35) ;
  - `loadDatabases` et `unloadDatabases` sont aux l.41-55, `deleteDatabase` aux l.77-86 ;
  - `save` fait un upsert `add(update: .modified)` (l.141-153) ;
  - les gardes `isLoaded` des publishers sont aux l.210, 227 et 249 ;
  - `RSafe` est dans `createDataConfiguration` (l.261) ;
  - tous les `migrationBlock` sont vides (l.266, 281, 292, 309) ;
  - le dossier est codé en dur sur `applicationGroupContainer()/db` (l.316-322) ;
  - `getRealm` lève `storageNoDatabaseConfigurationLoaded` (l.327-331) ;
  - le nom de fichier retombe sur `?? createNew…DatabaseName()`, et sur `"db"` en cas d'erreur (l.336-366). Les noms n'ont pas d'extension : un Realm est `<uuid>`, accompagné de `<uuid>.lock`, `<uuid>.note` et `<uuid>.management/`.
- **Création des noms** : paresseuse, au premier `loadDatabases`, qui n'a lieu qu'après authentification (`UseCase+Authentication.swift:104` dans `setupAuthentication`, l.113 dans `finishAuthentication`).
  - `setupAuthentication` écrit `mslt` et `sislt` (l.87-88), puis `ct` (l.94-95), **avant** `loadDatabases` (l.104).
  - La clé `bbls` date de `8dea6faf7` (2024-07-08) et `srch` de `90b4f302d` (2023-01-10). Une install dont le dernier login est antérieur a donc un `db/` rempli sans nom `bbls` (ou sans `srch`).
- **`RSafe.swift:13-18`** : `id`, `cryptoToken`, `panicCryptoToken?`, `encBubblesMasterKey` (non optionnel), `openingOrder`.
- **`RContact.swift`** : l.21 porte un `safeId` commenté « ignored until multi safe », et l.62 fait `safeId: id`.
- **`BubblesSafeRepositoryImpl.swift`** : la constante `d6cdd485-7171-46f3-8739-4401ad9d984b` est l.16. `isSafeReady` (l.30-38) crée un sink par appel, lié à `database.isLoaded` (l.32).
- **`SafeRepositoryImpl.swift:15`** : `@Published currentSafeId`, que personne ne renseigne.
- **`UseCase+Authentication.swift`** :
  - `hasCryptoStateOnDisk` (l.19-27) ne lit que les fichiers ;
  - la récupération appelle `deleteDatabase` puis `clearKeychain` (l.36-46) ;
  - `finishAuthentication` charge les Realms, démarre les observateurs Bubbles, puis charge les clés (l.110-126). **Dans AutoFill aussi** : seul `migrateMessagesOrderIfNeeded` est exclu (l.121) ;
  - `retrieveBubblesMasterKey` régénère la clé **sur n'importe quelle erreur** (l.128-154).
- **`UseCase+Crypto.swift`** :
  - `autoLogin` (l.60-75) ne lève pas d'erreur si les clés persistées sont absentes, car `CoreCrypto.getFromKeychain` renvoie `nil` sur `errSecItemNotFound` (`CoreCrypto.swift:339-340`) et `loadPersistedMasterKeys` affecte ces `nil` (l.298-302). `AppState.performAutoLogin` masque alors la LockedWindow (`AppState.swift:207-211`) ;
  - le changement de mot de passe (l.85-144) ré-encrypte **toutes** les clés et toutes les lignes de recherche, puis écrit les fichiers, le keychain, puis Realm (l.118-138).
- **`UseCase+Archive.swift`** :
  - le mode *Replace* fait `deleteAllItems` + `deleteAllSearchIndex` (l.124-126) avec `needRegenerateIds: false` (l.132) ;
  - `storeAutoBackup` copie et déplace le même fichier vers iCloud et le local, sans aucun enregistrement (l.185-203). `getLastBackupURL` est l.213, et `AutoBackupViewModel.swift:67-68` l'utilise ;
  - l.473 contient le TODO `safeId` ;
  - l.717 appelle `deleteAllBubblesData()`, qui est global.
- **`ArchiveRepositoryImpl.swift`** : listes des sauvegardes l.355-362, copie iCloud et déplacement local sous le même `lastPathComponent` l.363-374, dossiers l.441-460, nom de fichier l.488-492.
- **`EnqueuedMessageRepositoryImpl.swift`** :
  - `init` s'abonne immédiatement à un publisher Realm (l.20-31) et émet `max(id)`, c'est-à-dire le plus récent ;
  - `__save` fait `?? -1 + 1`, qui s'évalue en `?? 0` (l.52) ;
  - l'instance est construite paresseusement par la résolution `@Inject` de `AppDelegate` au moment de `doInitKoin` (`AppDelegate.swift:22, 73-90` ; `LazyDictionary.swift:21-30` ; `Repositories.swift:39`) ;
  - **aucun code Swift n'appelle `ProcessMessageQueueUseCase`**, le seul consommateur KMP de `getOldestAsFlow` (`ProcessMessageQueueUseCase.kt:77`).
- **`SafeItemRepositoryImpl.swift`** : `getFields(for:)` charge **tous** les champs (l.194). Le publisher par clé primaire d'un `SafeItemField` est l.228-230.
- **`SearchRepositoryImpl.swift`** :
  - `generateSearchIndexCache` déchiffre chaque entrée avec `try` (l.157-166), donc la recherche entière échoue sur la première ligne d'un autre coffre ;
  - `updateLastSearchQueries` fait un `deleteAll` global (l.70-73).
- **`UseCase+Search.swift:128-135`** : `updateConsultedDate` fait un get puis un upsert.
- **`UseCase+Indexing.swift`** :
  - `uniqueIdentifier: item.id, domainIdentifier: Bundle.mainBundleIdentifier` (l.250-252) ;
  - suppressions par identifiants aux l.257-259 et 275-277 ;
  - `deleteAllSearchableItems` aux l.17-18 et 271-273.
- **`UseCase+SafeItem.swift`** :
  - `deleteAllItems` est global (l.472-477) ;
  - `regenerateItemsIds` construit ses ensembles de collisions avec `getAllItems()` et `getAllFields()` (l.654-655) ;
  - l.775 contient la faute `newFieldId` à la place de `newFileId`.
- **`UseCase+Bubbles.swift`** : `deleteContact` laisse des orphelins (l.29-32), et `deleteAllBubblesData` est global (l.91-98).
- **`UseCase+Discovery.swift:51`** : `private static func createSafe(index:…)`.
- **`KeychainManager.swift:31-33`** : `getData` avale l'erreur avec `try?`.
- **`CoreCrypto.swift`** :
  - `unload()` passe par une `Task` non structurée (l.68-78) ;
  - `persistMasterKeys` fait un `SecItemAdd` sans supprimer d'abord (l.314-322).
- **`UserDefaultsManager.swift:19`** : la suite `UserDefaults(suiteName: "Storage")` n'est pas l'app group. `isSpotlightAuthorized` et `showSpotlightItemIdentifier` sont aux l.24-28.
- **`FileDirectoryManager.swift`** : `lastPasswordVerificationTimestamp()` écrit « maintenant » quand le fichier manque (l.61-69), `st` est stocké en clair (l.169-184), et les noms de Realm sont gérés aux l.229-298.
- **`AppState.swift`** :
  - `init` appelle `getInactivityAutolockOption()` et `calculateState()` (l.59-62) ;
  - l'autologin ne se fait qu'au sein du même processus (`autoLockState` en mémoire) ;
  - un démarrage à froid efface les clés persistées dans `didBecomeActive` (l.69-83) ;
  - `setupAutoLockForBackground` appelle `persistMasterKeysBeforeAutoLock` sous `try?` (l.127), puis `logout` (l.122-129) ;
  - le routage est aux l.138-153.
- **Reset qui supprime les fichiers** : `SettingsView.swift:313` le compile sous `#if DEV || PLUS`, et l'appel est l.342 (`UseCase+App.swift:98-106`). **Il est donc présent dans la variante Plus livrée.**
- **Appels distants** : force-upgrade, configuration IAP en JSON sur `https://app-maintenance.lunabee.studio/oneSafe/{dev,prod}/ios-in-app-products.json` (`IAPConstant.swift:12-17`, `IAPRemoteConfigEnvironment.swift:20-45`), et récupération de favicons, de HTML et de la liste des TLD de l'IANA (`WebContentServer.swift:12-27`).
- **`project.pbxproj`** : sur `develop`, le groupe `AC48959C29C4D021009B1AA4 /* Settings */` contient `SettingsRepositoryImpl.swift` (develop l.6555-6562). À HEAD il est vide, seulement à cause du renommage `_LEGACY`.
- **Android** : les migrations par coffre vont de V0 à V17 (`LoginAndMigrateUseCase.kt:127-143`), et `bubblesHomeCardCtaState` est un champ de **`RoomSafeSettings`** (l.56-57), pas de `RoomAppVisit`.
- **`tmp/KMP_MIGRATION_NOTES.md:31`** affirme à tort que « Realm uses Keychain-backed encryption ».

> **Outillage.** Le connecteur « Lunabee rules » (`get_effective_rules`) n'est pas disponible dans cette session. Il faudra l'appeler pour iOS et KMP avant d'écrire du code, comme le demande le CLAUDE.md. D'ici là, les skills `lunabee-ios:ios-development` et `lunabee-ios:ios-pr-review` font foi, avec les réserves de D33. Les serveurs `plugin:engineering:*` (dont Notion) doivent être autorisés via `/mcp` ou dans les réglages des connecteurs claude.ai.

---

## 0. Ce qui change par rapport au plan précédent (option B vers option A)

**Rappel des décisions imposées**
1. **Stockage aligné sur Android** : une seule copie de chaque Realm existant. Un `RSafe` par coffre porte sa crypto, ses réglages, ses flags de visite, son ordre d'ouverture et sa version de migration. Toute donnée d'un coffre porte un `safeId`, directement ou via son parent.
2. **Aucune nouvelle base ni aucun nouveau fichier Realm.** Instancier pour la première fois le fichier d'un Realm **existant** qui ne l'a jamais été (par exemple `bbls` sur une install antérieure à 2024-07) n'est pas une nouvelle base : c'est le comportement actuel.
3. **On garde les divergences iOS voulues.**
4. **Le sur-chiffrement SQLCipher est hors périmètre.**
5. Le plan B est abandonné. **Aucun écart de §6 ne garde un texte de l'option B** : tous ceux qui en contenaient sont réécrits (R).

**Remarque.** iOS compte **quatre** Realms, pas trois : data, search, bubbles, plus le Realm d'**import** qui sert de zone de transit (`RealmManager.swift:273-287`, commit `f41efaee5`). On garde les quatre, un exemplaire de chacun, et on n'en ajoute aucun. La spec Notion « Multi coffre » va dans le même sens : elle **écartait explicitement** une base par coffre.

### 0.1 Abandonné

| Élément du plan B | Pourquoi il disparaît |
|---|---|
| Realm registre `db/registry.realm`, `RRegistryMeta.layoutVersion`, clé globale de version de disposition | La table `RSafe` vit dans le Realm data (c'est déjà le cas sur la branche). L'état de migration va dans un singleton `RMigrationState`, **nouveau type d'objet du Realm data et non nouveau fichier**. |
| Jeu de Realms par coffre, `SafeStorageLayout`, `loadDatabases(for:)`, fichiers de configuration par coffre, noms de stockage par coffre | Contraire aux décisions 1 et 2. `getRealm(for:)` continue de résoudre un Realm par type. Les noms `dbn`/`idbn`/`srch`/`bbls` restent globaux. |
| Dossiers par coffre (`safes/<token>/…`), `directoryToken` | Les dossiers restent plats, comme sur Android. On sait à quel coffre appartient une icône grâce à `RSafeItem.iconId` (en clair), et à quel coffre appartient un fichier en déchiffrant les champs au moment de la suppression. |
| `spotlightDomainToken`, domaine Spotlight par coffre | **Le `domainIdentifier` reste le bundle id** (divergence iOS conservée). La suppression se fait par les ids d'items du coffre, qui sont en clair et déjà utilisés comme `uniqueIdentifier` (D19). |
| Changement de mot de passe en « copie puis bascule » (`writeCopy`, `pendingSwap`, journal `toDelete`) | Les sels, le token, la `bmk` enveloppée et les `RSafeItemKey` du coffre tiennent dans **une seule écriture du Realm data**, qui est atomique. |
| Baux AutoFill (`RSessionLease`, expiration, renouvellement) | Ils ne protégeaient que des fichiers Realm copiés, basculés ou supprimés. En A, aucun fichier Realm n'est supprimé en fonctionnement normal, **dans aucune variante livrée** : le reset qui supprime les fichiers est limité à DEV, et Plus passe au reset en place (D43). La sérialisation des écritures Realm entre processus suffit, complétée par des écritures AutoFill en mise à jour seule. |
| Item keychain `alsid` | L'autologin ne franchit jamais la frontière d'un processus : `autoLockState` est en mémoire, et un démarrage à froid efface les clés persistées (`AppState.swift:69-83`). Un `lastSafeId` en mémoire, vérifié contre le `cryptoToken`, suffit. |
| Shims `@available(*, deprecated)` et le nettoyage prévu en R-B+1 | On **annule le renommage `_LEGACY`** (P0). La façade `UseCase` garde ses noms, et seule son implémentation bascule vers `RSafe` (P7). |
| Release R-A+1 (purge) et R-B+1 (retrait des shims) | La purge des sources legacy est déclenchée par l'**état de l'appareil**, pas par un numéro de release. Elle part avec R-B. Il n'y a plus de shims à retirer. |
| État `.migrationPending` distinct | Il est fusionné dans un état unique `.bootstrapping` : ouverture et migration du Realm data, puis B1, avec « Réessayer » en cas d'échec. |
| Ouverture des quatre Realms au lancement (première version du plan A, ancienne D39) | Seul le **Realm data** est ouvert au lancement. search, bubbles et import sont configurés à la première ouverture de session du processus, puis jamais fermés (D39). |

### 0.2 Simplifié

- **Migration** : des métadonnées plus des tampons de colonnes. Le coffre #1 reçoit l'id constant, les `migrationBlock` remplissent `safeId`, et B1 crée `RSafe #1` en une écriture. Aucun fichier n'est déplacé ni copié.
- **Suppression d'un coffre** : des suppressions filtrées dans chaque Realm, avec `RSafe` en dernier, `pendingDeletion` comme journal et une pierre tombale dans `RMigrationState`. Aucun `Realm.deleteFiles`.
- **AutoFill** exécute la migration du Realm data et B1 au lancement, puis celle du Realm search au login. Il n'ouvre jamais bubbles ni import. Il ne refuse que dans des cas limites (D15).
- **Récupération** : elle n'est proposée que si **aucun `RSafe` n'existe**.
- **Spotlight** : aucune migration, seul l'effacement global devient par coffre.

### 0.3 Nouveau, imposé par A

- **Le Realm data est ouvert avant le login** et reste ouvert pendant le verrouillage. « Bases ouvertes » et « coffre prêt » deviennent deux cycles de vie distincts. Une configuration n'est publiée dans `getRealm` **qu'après** son warm-up, hors du main thread.
- **On remet en place l'échec fermé au point de passage unique `getRealm`** : un type propre à un coffre lève `storageSafeNotLoaded` quand aucun coffre n'est chargé.
- **Un mécanisme de filtrage centralisé** (`SafeScope` + protocoles marqueurs) couvre les **157 appels `RealmManager`**. 121 appels propres à un coffre doivent changer, avec un `scope` **obligatoire**, **plus 4 appels de cycle de vie** : `DatabaseRepositoryImpl.swift:16-26` ×3 et `BubblesSafeRepositoryImpl.swift:32`. La contrainte de type rend le compilateur garant de la migration.
- **Un espace de clés primaires partagé par tous les coffres.** On ajoute une garde d'appartenance dans `save` : une écriture sur la ligne d'un autre coffre lève une erreur. La régénération des ids à l'import devient **obligatoire**.
- **De vrais `migrationBlock`**, qui écrivent la constante dans les données existantes : data 5→6, search 3→4, bubbles 3→4.
- **Des noms de fichiers Realm résolus Realm par Realm** : plus de repli silencieux vers `"db"`, plus de création quand un fichier Realm orphelin existe, mais création exclusive d'un nom manquant sinon.
- **`RBackupRecord` et `RMigrationState`**, deux nouveaux types dans le Realm data.
- **Des écritures AutoFill en mise à jour seule**, pour qu'un upsert ne ressuscite pas une ligne supprimée.
- **Un nettoyage des orphelins, sans clé**, dans l'app seulement, limité aux coffres inscrits comme supprimés.

---

## 1. Résumé exécutif

- **Android** : une seule base Room. Chaque ligne métier porte un `safe_id` avec cascade, et chaque ligne `Safe` porte la crypto, les réglages (CTA Bubbles compris), les flags de visite, la version et `open_order`. Il n'y a **aucun sélecteur** : c'est le mot de passe qui choisit le coffre, et l'existence des autres reste cachée.
- **iOS aujourd'hui** : la branche ne compile nulle part.
  - Côté KMP, `SafeSettings.kt` et `AppVisit.kt` sont commentés.
  - Côté Swift, il reste des placeholders Xcode et environ 61 appels vers des fonctions renommées `_LEGACY`.
  - Tout le reste suppose un coffre unique et global.
  - Le seul choix de la branche qui compte vraiment, **`RSafe` dans le Realm data, est exactement celui qu'exige l'option A.**
- **Cible** : les quatre Realms existants, chacun en un seul exemplaire.
  - La table `RSafe` vit dans le Realm data, qui est lisible avant le login. C'est possible parce que les fichiers Realm n'ont plus de chiffrement au niveau fichier depuis `035df0a51` (2023-04-06) : seuls les champs sont chiffrés.
  - Un `safeId` indexé est ajouté sur cinq types : `RSafeItem`, `RIndexWordEntry`, `RSearchQuery`, `RContact` (la colonne existe déjà, elle est à réparer) et `RSentMessage` (la colonne existe déjà).
  - Six types héritent du coffre via leur parent, qui est toujours dans le même Realm.
  - Trois types restent globaux, comme sur Android : `RSafe`, `REnqueuedMessage` et `REncDoubleRatchetKey`.
  - Le Realm d'import reste une zone de transit.
- **Toutes les divergences iOS voulues sont conservées** : Realm, quatre fichiers, chiffrement au niveau des champs uniquement, zone de transit d'import, clé d'index dérivée avec `sislt`, slots keychain biométrie et autologin, UserDefaults pour les préférences globales, dossiers plats, sauvegardes visibles, Spotlight sous le bundle id. Le §4 détaille les rares adaptations imposées.
- **Releases** :
  - **R-A**, fin de P7 : migration silencieuse, un seul coffre, aucun point d'entrée multi-coffre.
  - **R-B**, fin de P12 : ouverture de `multiSafeUI` et purge des sources legacy, déclenchée par l'état de l'appareil.
  - Pas de downgrade possible, on corrige en avant. Leviers distants existants : le force-upgrade, et en option le canal JSON `app-maintenance` déjà consommé pour les produits IAP (D34).
- **Chemin critique** : P0, P1 (#6, #10, #15), P2, (P3 ∥ P4), P5, P6 (avec la bascule #48), P7 (R-A), P8, P9, P10, P11, P12 (R-B). Le risque n°1 est la migration des installs existantes. Le n°2 est l'espace de clés primaires partagé.

---

## 2. Rappel : comment Android implémente le multi-coffre (ce qu'iOS doit refléter)

**Données**
- **`MainDatabase` unique** (Room v26). Table `Safe` (`RoomSafe.kt:33-53`) :
  - `@Embedded crypto` : `salt`, `encTest`, `encIndexKey`, `encItemEditionKey`, `encBubblesKey`, `biometricCryptoMaterial?`, `autoDestructionKey?` ;
  - `@Embedded settings` : 28 champs, avec des `RoomCtaState`, **dont `bubblesHomeCardCtaState`** (`RoomSafeSettings.kt:56-57`) ;
  - `@Embedded appVisit` ;
  - `version`, `open_order` (index unique), `is_panic_destruction_enabled`.
- **`safe_id` avec FK `ON DELETE CASCADE`** sur `SafeItem`, `IndexWordEntry`, `RecentSearch` (clé primaire `hash_search, safe_id`), `Contact`, `SentMessage`, `Backup`, `AutoBackupError` et `SafeFile`.
  - Les tables enfants héritent du coffre via leur parent : `SafeItemField` et `SafeItemKey` via `SafeItem` ; `Message`, `ContactKey`, `DoubleRatchetConversation` et `HandShakeData` via `Contact`.
  - `EnqueuedMessage` et `DoubleRatchetKey` restent globales.
- **Tous les DAO filtrent** (`DaoUtils.SafeIdIsParam`). Les lectures volontairement transverses sont marquées `@CrossSafeData` (`CrossSafeData.kt:25-28`).
- **Fichiers et icônes** : dossiers plats, propriété enregistrée dans `SafeFile`, indexée par chemin. Comme la table dérive, `RelinkFilesUseCase` tourne à chaque login (`LoginAndMigrateUseCase.kt:189-190`, commit `47e85c67d`).

**Crypto et session**
- **Login par mot de passe** : on parcourt les coffres par `open_order` et on dérive la clé pour chacun. Le premier coffre dont `encTest` se déchiffre gagne. Sinon, l'UI affiche une erreur générique.
- **Unicité des mots de passe** à la création et au changement : c'est ce qui rend le login déterministe.
- **`LoginAndMigrateUseCase`** enchaîne la date de vérification, les migrations par coffre (**V0 à V17**, l.127-143), puis `LoadSafe` et `loadMasterKey`. Si une étape échoue, la boucle recommence indéfiniment (l.146-172).
- **Session** (`SafeIdMemoryDataSource`) :
  - un `compareAndSet` qui lève `SAFE_ID_ALREADY_LOADED` en cas de double chargement ;
  - `lastSafeId` survit au verrouillage ;
  - `IsSafeReady` = clés chargées **et** id chargé.
- **Verrouillage** : on efface les clés, puis `clearSafeId`, puis le presse-papier avec le délai du coffre qu'on verrouille. La base n'est **jamais fermée**.
- **Biométrie** : un seul coffre à la fois, garanti par des triggers SQL et un alias Keystore unique. Le prompt se lance automatiquement si un coffre biométrique existe. Un changement de mot de passe désactive la biométrie.
- **Création** : unicité et crypto en attente, puis `FinishSafeCreation` (insertion en `open_order` 0). **Le nouveau coffre n'est pas ouvert.**
- **Suppression** : icônes, fichiers et sauvegardes locales d'abord, puis la ligne (la cascade fait le reste), puis la clé biométrique si besoin.
- **Processus** : `:main`, `:autofill` et `:ime` ont chacun leur session. AutoFill et IME démarrent verrouillés.

**UI** : aucune liste, aucun nombre ni aucun nom de coffre.
- Le graphe de création enchaîne Présentation (Lottie), Mot de passe, Confirmation, Biométrie et Félicitations, puis revient au Login.
- On y entre par le « + » du Login ou par *App wide* > « Créer un coffre ».
- Home > Autres > « Verrouiller » sert à changer de coffre.
- Les réglages sont répartis en deux onglets : « Ce coffre » et *App wide*.

**Fonctions transverses**
- **Sauvegardes** : un worker par coffre, rétention par coffre, suffixe aléatoire dans le nom des fichiers.
- **Import** : vers le coffre courant, avec des ids régénérés. En mode *Replace*, les items passent à la corbeille. Bubbles est toujours ajouté, jamais écrasé.

**À ne pas reproduire**
- Le placeholder `byteArrayOf(0)` de la migration 12→13 (sans clé).
- La boucle infinie de `doMigrations`.
- La suppression des sources legacy **avant** le commit, dans `onMigrationDone` (`RoomMigration12to13.kt:163`).
- `autoDestructionKey` recopié tel quel alors que le sel change.
- `ProcessMessageQueueUseCase`, qui supprime les messages destinés à un autre coffre.
- `BackupsProvider` non filtré par coffre.
- `AutoBackupChainWorker.cancel()` appelé sans `safeId`.
- `runSanityCheck` et `refreshCloudBackups`, qui mélangent les coffres.

La garde #1133 (pas de coffre vide quand le sel manque et que des données existent) est en revanche **à reproduire**.

---

## 3. État actuel iOS (commit `1b8ed5625` et socle mono-coffre), relu pour l'option A

### 3.1 Ce qu'apporte la branche

| Élément | Fichier(s) | État | Lecture pour l'option A |
|---|---|---|---|
| `Safe` / `RSafe` | `Modules/Model/Safe.swift`, `Modules/Storage/Model/RSafe.swift` | Contient `id`, `cryptoToken`, `panicCryptoToken?`, `encBubblesMasterKey` (non optionnel) et `openingOrder`. Égalité sur l'id seul. **Déclaré dans le Realm data** (`RealmManager.swift:261`), v5, avec un bloc de migration vide. | **Bon emplacement pour A.** À compléter : sels, version, propriétaire biométrique, `createdAt`, `pendingDeletion`, réglages et visites en `EmbeddedObject`. `encBubblesMasterKey` devient optionnel et `panicCryptoToken` est retiré. |
| `SafeSettings` | `Modules/Model/SafeSettings.swift` | 35 champs, global et par coffre mélangés, dates non optionnelles, aucune persistance. | Modèle à réduire. La persistance passe par `RSafeSettings` (embarqué). |
| `SafeRepository` | `Protocols/Repositories/SafeRepository.swift`, `Repositories/Safe/SafeRepositoryImpl.swift` | `@Published currentSafeId` non protégé et jamais renseigné. | Il est remplacé par `CurrentSafeHolder` (module Storage) et par une API CRUD sur `RSafe`. |
| Renommage `_LEGACY` | `Protocols`, `Repositories`, `UseCases/LEGACY`, `project.pbxproj` | Casse environ 61 appels. `UseCase+Settings.swift` est vidé, et le groupe Xcode `Settings` de Repositories est vidé. | **À annuler** (P0), y compris le groupe Xcode. |
| Brouillon de migration | `Modules/UseCases/UseCase+Safe.swift` | Placeholders (l.52-66), `UUID().uuidString` en majuscules (l.23), erreur levée si `bmk` manque (l.27), jamais appelé. | Supprimé. Il est remplacé par B1, B2 et l'exécuteur par coffre (P3). |
| `SettingsEnvironment` | `oneSafe/Environments/SettingsEnvironment.swift` | Stub jamais instancié. | Supprimé en P0 et recréé en P7. |
| KMP | `domain/.../safe/{SafeSettings,AppVisit}.kt` | Champs commentés, ce qui casse Android, KMP et l'édition de liens du framework iOS. | Revert (P0). |
| Modifications annexes | `.swiftlint.yml` (`optional_data_string_conversion`), en-tête de `oneSafeArchive.pb.swift` | Diffèrent de `develop`. | Revert (P0). |

### 3.2 Socle mono-coffre à transformer (vu sous l'angle de A)

- **Realm** :
  - 4 configurations dans `<app-group>/db/`, sans `encryptionKey` ;
  - noms de fichiers dans `configuration/dbn|idbn|srch|bbls`, créés paresseusement au premier `loadDatabases` après un login, avec un repli créateur silencieux ;
  - `loadDatabases` ne fait que construire les configurations, uniquement après authentification, et `unloadDatabases` les remet à nil au verrouillage ;
  - l'échec `storageNoDatabaseConfigurationLoaded` sert aujourd'hui de filet « verrouillé » ;
  - `isLoaded` sert aussi de « coffre prêt » à Bubbles.
- **Relations** : de simples ids en `String`, sans lien, sans cascade ni jointure.
  - `RSafeItemKey.id` = id de l'item ;
  - `REncConversation.id` = id du contact ;
  - `REncHandShakeData.conversationLocalId` = id du contact ;
  - `RSafeMessage.fromContactId` est optionnel.
- **Accès** : seul `Modules/Repositories` appelle `RealmManager`, soit 15 fichiers et **157 appels**. UseCases, l'app, AutoFill et Share n'y touchent jamais directement. C'est un point de passage idéal.
- **Crypto par coffre** :
  - `configuration/mslt|sislt|ct` (depuis `4af4234a2`) ;
  - `bmk` dans le keychain ;
  - options `iao`, `bcaao`, `cpo`, `pvi`, `lpvt`, `plo` dans des fichiers de l'app group ;
  - clés par coffre dans les UserDefaults `"Storage"`, invisibles pour AutoFill.
- **Keychain** :
  - `mk`/`smk` en `.userPresence`, `SecItemAdd` sans suppression préalable ;
  - `almk`/`alsmk`/`albmk` en `ThisDeviceOnly`, pour l'autologin. Des items absents ne font pas échouer l'autologin.
- **`CoreCrypto`** : un seul jeu de clés, non synchronisé, et `unload()` qui passe par une `Task` différée (course).
- **Bubbles** : la file `REnqueuedMessage` n'est pas traitée sur iOS, car aucun appel Swift à `ProcessMessageQueueUseCase` n'existe. Son flow « le plus ancien » est mort : l'abonnement à l'`init` échoue silencieusement tant que les configurations n'existent pas, et il émet de toute façon le plus récent.
- **Pile Room KMP dormante sur iOS** : elle est compilée mais jamais composée (`LogicModule.kt:81-86`). L'`actual` Apple de SQLCipher est un `BundledSQLiteDriver` en clair (`SqlCipherDriverFactory.apple.kt:39-43`), et ses chemins pointent vers `Documents`, hors de l'app group. **L'option A reste sur Realm.**
- **Tests** : aucune cible XCTest.
- **Flags et appels distants** :
  - `FeatureFlagRepository` est vide.
  - Les appels distants sont le force-upgrade, la configuration IAP en JSON sur `app-maintenance.lunabee.studio`, et la récupération de favicons et de la liste des TLD.
  - Aucun de ces canaux ne sert aujourd'hui de flag de fonctionnalité.

---

## 4. Divergences iOS/Android conservées, et les rares adaptations imposées

| Divergence | Voulue ? (preuve) | Conservée / adaptée | Pourquoi |
|---|---|---|---|
| Realm au lieu de Room | Oui : `RealmManager` existe depuis 2021, et la PR #427 (`637e8c0e4`) a câblé Room puis l'a retiré (`LogicModule.kt:81-86`, `KMP_MIGRATION_NOTES.md:30-38,77`) | **Conservée** | Le moteur impose seulement une cascade manuelle, un filtrage en deux temps pour les enfants et une unicité d'`openingOrder` gérée par le code. |
| 4 Realms (data, import, search, bubbles) | Oui : `f41efaee5`, `90b4f302d`, `8dea6faf7`, et `98a14ed6e` a refusionné le Realm « keys » | **Conservée**, un exemplaire de chacun | Seul le filtrage par type change. Un `safeId` direct est nécessaire là où le parent est dans un autre Realm (search). |
| Chiffrement au niveau des champs seulement | Oui : `035df0a51` / PR #272 | **Conservée** | C'est ce qui rend l'option A possible. L'exposition acceptée (nombre de coffres et réglages lisibles) équivaut à Android sans SQLCipher (décision 4). |
| Zone de transit d'import (Realm + `filesImport`/`iconsImport`) | Oui : `f41efaee5` | **Conservée**. **Transfert adapté** | Clés primaires partagées : on régénère toujours les ids, on écrit le `safeId` cible, et les wipes *Replace* et Bubbles sont limités au coffre courant. |
| Clé d'index = PBKDF2(mot de passe, `sislt`) | Oui : conception constante depuis 2023 | **Conservée**. `searchIndexSalt` va dans `RSafe` | Aucun surcoût au login : la boucle n'a besoin que de `masterSalt` et `cryptoToken`, et la clé de recherche n'est dérivée qu'une fois, pour le coffre trouvé. |
| Slot keychain `mk`/`smk` (`.userPresence`) | Oui : `33dc852b5` | **Conservée**, slot unique + propriétaire dans `RSafe` | Même règle qu'Android (un seul coffre biométrique). Suppression avant ajout. |
| Autologin `almk`/`alsmk`/`albmk` | Oui : `0b78ee333`, propre à iOS | **Conservée**, sans `alsid` | Lié au processus. Le `lastSafeId` en mémoire est vérifié contre le `cryptoToken`. |
| Fichiers de configuration de l'app group | Oui : `4af4234a2` | **Adaptée** (imposé) : sels, token et options passent dans `RSafe` | Un fichier par clé ne peut pas contenir N coffres. Les noms `dbn`/`idbn`/`srch`/`bbls` **restent** globaux. |
| `bmk` dans le keychain | Non (placement fortuit) | **Adaptée** (imposé) : passe dans `RSafe.encBubblesMasterKey` | Un slot unique pour N coffres est impossible, et la valeur est déjà enveloppée par la master key. |
| UserDefaults `"Storage"` hors app group | Oui pour les préférences globales, non pour la suite hors app group (antérieure à `ba063f008`) | **Conservée** pour le global. Les clés par coffre passent dans `RSafe` (imposé) | La migration de ces clés ne peut tourner que dans l'app. |
| Realms ouverts après authentification seulement | Non : un reste de l'époque où la clé de fichier dérivait du mot de passe | **Adaptée a minima** (imposé) : le **Realm data** est ouvert au lancement. search, bubbles et import restent ouverts à la première session du processus, et ne sont plus déchargés au verrouillage | `RSafe` doit être lu avant le login, dans l'app comme dans AutoFill. Les trois autres n'en ont pas besoin, ce qui garde leur échec fermé actuel avant le premier login. |
| État transitoire d'autolock (`st`, `csid`, `bimd`, `filesAutolock`) | Oui : `97cebed09`, `2d9aa7561` | **Adaptée a minima** : slot unique, effacé si le coffre ouvert diffère. `st` n'est plus persisté | `st` est en clair depuis `4af4234a2` et fuiterait d'un coffre à l'autre. |
| Dossiers plats `filesStorage`, `icons` | Oui : même approche qu'Android | **Conservée** | Seule la suppression devient par coffre. |
| Cache de vignettes par processus + `DataCache` Nuke | Oui (cache) | **Conservée** | Purge par `fileId` et `removeAll` du cache Nuke à la suppression d'un coffre. |
| Sauvegardes visibles dans `Documents` et sur iCloud Drive | Oui : `UIFileSharingEnabled`, `NSUbiquitousContainerIsDocumentScopePublic` | **Emplacements conservés**. **Attribution adaptée** (imposé) : `RBackupRecord` dans le Realm data | Avec un élagage global, un coffre évincerait les sauvegardes d'un autre. |
| Spotlight (propre à iOS), domaine = bundle id | Oui : `e3accc631`, `613ac2c14` | **Conservée**, domaine inchangé. Seul l'effacement global (`deleteAllSearchableItems`, l.17-18 et 271-273) devient une suppression par les ids d'items du coffre (imposé) | Les ids d'items sont déjà les `uniqueIdentifier` (l.250-252) et sont en clair dans `RSafeItem`. Aucune migration Spotlight n'est nécessaire. |
| App et AutoFill sur les mêmes fichiers Realm | Oui (plateforme) | **Conservée** | Les blocs de migration restent déterministes, sans état local au processus. |
| Reset « Reset application » dans DEV **et Plus** (`SettingsView.swift:313`) | Oui pour DEV. À vérifier pour Plus | **Adaptée** : la suppression des fichiers est réservée à DEV, et Plus passe au reset en place (D43) | Sinon, un reset Plus supprimerait `db/` pendant qu'AutoFill tient les Realms ouverts. |
| Pile Room KMP dormante | Oui : dormance voulue | **Conservée dormante** | Hors périmètre, fermé (D1). |

**Liste exhaustive des changements de stockage imposés par le multi-coffre** :
1. Sels, token, `bmk`, options et clés UserDefaults par coffre passent dans `RSafe`.
2. Le Realm data est ouvert avant le login, dans l'app et dans AutoFill. search, bubbles et import sont ouverts à la première session du processus et ne sont plus déchargés au verrouillage. « Bases ouvertes » est séparé de « coffre prêt ».
3. Des colonnes `safeId` et de vrais `migrationBlock` : data 6, search 4, bubbles 4.
4. Les wipes globaux deviennent par coffre : `deleteAllItems`, `deleteAllSearchIndex`, `deleteAllBubblesData`, `Thumbnails.deleteAll`, `deleteAllSearchableItems` (par ids d'items), l'élagage des sauvegardes, et `deleteDatabase` limité au reset DEV.
5. L'import régénère toujours les ids.
6. `RBackupRecord` sert d'attribution des sauvegardes, écrit dès R-A.
7. `RMigrationState` porte l'état de migration et les pierres tombales de suppression.
8. Les fichiers transitoires d'autolock sont rattachés à leur session.
9. La résolution des noms de fichiers Realm devient stricte, Realm par Realm. C'est un durcissement rendu nécessaire par l'ouverture au lancement dans deux processus. Un nom manquant reste créé tant qu'aucun fichier Realm orphelin n'existe.
10. Le reset Plus passe en place.

---

## 5. Modèle de stockage cible

### 5.1 Classement par Realm et par type

| Realm | Type | Classement | Champs nouveaux / changés | Équivalent Android |
|---|---|---|---|---|
| data (v6) | `RSafe` | **global** (la table des coffres) | voir §5.2 | `RoomSafe` |
| data | `RMigrationState` (nouveau, singleton `id = 0`) | **global** | `bootstrapVersion`, `legacyPurgeVersion`, `backupsAttributed`, `legacyStale`, `deletedSafeIds: List<String>` (pierres tombales) | (DataStore + `Safe.version`) |
| data | `RBackupRecord` (nouveau) | **par coffre, direct** | `id` = `"<location>:<fileName>"` (clé primaire composite), `fileName`, `safeId` (indexé), `location` (local \| iCloud), `createdAt` | `RoomBackup` |
| data | `RSafeItem` | **par coffre, direct** | `@Persisted(indexed: true) safeId: String` | `RoomSafeItem.safe_id` |
| data | `RSafeItemField` | **hérité** via `itemId` | aucun | `SafeItemField` (jointure) |
| data | `RSafeItemKey` | **hérité** via `id` (= id de l'item) | aucun | `SafeItemKey` (jointure) |
| search (v4) | `RIndexWordEntry` | **par coffre, direct** (le parent est dans le Realm data) | `safeId` indexé | `IndexWordEntry.safe_id` |
| search | `RSearchQuery` | **par coffre, direct** | `safeId` indexé | `RecentSearch` (clé primaire `hash, safe_id`) |
| bubbles (v4) | `RContact` | **par coffre, direct** | `safeId` indexé, correction du mapping `RContact.swift:62` | `RoomContact.safe_id` |
| bubbles | `RSentMessage` | **par coffre, direct** | `safeId` indexé | `RoomSentMessage.safe_id` |
| bubbles | `RContactLocalKey` | hérité via `contactId` | aucun | `ContactKey` |
| bubbles | `REncConversation` | hérité via `id` (= contact) | aucun | `DoubleRatchetConversation` |
| bubbles | `REncHandShakeData` | hérité via `conversationLocalId` | aucun | `HandShakeData` |
| bubbles | `RSafeMessage` | hérité via `fromContactId` (optionnel, prédicat `%K IN %@`) | aucun | `Message` |
| bubbles | `REnqueuedMessage` | **global** | aucun. Corriger `?? -1 + 1`, émettre le plus ancien (`min(id)`), et s'abonner paresseusement | `EnqueuedMessage` |
| bubbles | `REncDoubleRatchetKey` | **global** (orphelin accepté à la suppression d'un coffre, comme sur Android) | aucun | `DoubleRatchetKey` |
| import (v2) | 7 classes `*Import` | **transit**, sans `safeId` | aucun. Le coffre cible est capturé au début de l'import, puis écrit au commit | `ImportCacheDataSource` (en mémoire) |

**Aucune table de propriété des fichiers en v1** (décision D35) :
- les icônes se rattachent au coffre via `RSafeItem.iconId` ;
- les fichiers du coffre ouvert se retrouvent en déchiffrant ses champs, puis leur liste est figée dans le journal de suppression (`RSafe.pendingDeletionFileIds`).

On n'ajoutera `RSafeFile(fileId, safeId)` que si l'auto-destruction, le mode panique ou la sauvegarde d'un coffre fermé entrent dans le périmètre.

### 5.2 Schéma `RSafe` (Realm data, version 6)

```swift
public final class RSafe: Object {
    @Persisted(primaryKey: true) var id: String            // uuid minuscule ; #1 = d6cdd485-7171-46f3-8739-4401ad9d984b
    @Persisted var masterSalt: Data
    @Persisted var searchIndexSalt: Data
    @Persisted var cryptoToken: Data                        // aussi marqueur de génération crypto (vérifié par AutoFill)
    @Persisted var encBubblesMasterKey: Data?               // nil jusqu'à l'étape V0→V1 pour #1
    @Persisted var openingOrder: Int                        // dense, 0 = dernier ouvert, maintenu dans une écriture
    @Persisted var version: Int                             // migrations de données par coffre
    @Persisted var isBiometryOwner: Bool                    // unicité garantie par le code
    @Persisted var createdAt: Date
    @Persisted var pendingDeletion: Bool
    @Persisted var pendingDeletionFileIds: List<String>     // journal figé au début de deleteSafe
    @Persisted var searchIndexNeedsRebuild: Bool            // reprise après crash d'un changement de mot de passe
    @Persisted var settings: RSafeSettings?                 // EmbeddedObject (équivalent de @Embedded), supprimé avec le parent
    @Persisted var appVisit: RAppVisit?                     // EmbeddedObject
}
```

`panicCryptoToken` est retiré (D27).

**`RSafeSettings`** (enums stockés en chaînes brutes, dates optionnelles) :
- **autolock et presse-papier** : `inactivityAutolockOption`, `byChangingAppAutolockOption`, `clearPasteboardOption` ;
- **vérification du mot de passe** : `passwordVerificationOption`, `lastPasswordVerificationDate` ;
- **proximité** : `proximityLockOption` ;
- **sauvegardes** : `autoBackupIsEnabled`, `autoBackupICloudIsEnabled`, `autoBackupLocalIsEnabled`, `autoBackupFrequency`, `lastAutoBackupDate`, `lastManualBackupDate` ;
- **CTA** (`CtaState` : cachée, visible depuis, masquée le) : `autoBackupAdviceCta`, `preventionWarningCta` (dates de masquage « pas de sauvegarde » et « pas de vérification »), `independentSafesInfoCta`, **`bubblesHomeCardCta`** (parité avec `RoomSafeSettings`) ;
- **affichage** : `itemsSortingOption`, `itemsDisplayOption` ;
- **Bubbles** : `bubblesResendMessageDelay`, `bubblesPreviewEnabled` ;
- **propres à iOS** : `fetchIconLabelIsEnabled`, `createItemFromPasteboardEnabled`, `isSpotlightAuthorized`, `showSpotlightItemIdentifier`, `displayShareWarning` ;
- **suivi de migration** : `userDefaultsImported`.

**`RAppVisit`** : `hasDoneOnBoardingBubbles`, `hasSeenDialogMessageSaveConfirmation`.

**Restent globaux**, dans les UserDefaults `"Storage"` ou leurs fichiers :
- `isFirstInstallDone`, `firstInstallDoneDate` ;
- `passwordGeneration*`, `forceUpgradeData` ;
- les compteurs de traduction, de soutien et de note ;
- `bubblesMessageQueue` ;
- `isHapticEnabled`, lu au lancement ;
- **`isFileSystemIcloudBackupAuthorized`**, qui agit sur les dossiers plats partagés ;
- `proximityLockSnackBarDisplayCount`, lu sur le sign-in ;
- la clé de debug.

### 5.3 Cycle de vie du stockage

**Ouverture des Realms**
- **`RealmManager.openDataDatabaseIfNeeded()`** :
  - idempotent, protégé par un verrou ;
  - résout le nom `dbn` (P1.10) et construit la configuration data ;
  - fait le **warm-up hors du main thread** (`Realm.performMigration`, puis la première ouverture, qui exécute la migration et le compactage) ;
  - **ne publie la configuration dans `getRealm` qu'après le warm-up**, de sorte qu'aucune ouverture concurrente ne puisse précéder la migration ;
  - appelé dans `AppDelegate.didFinishLaunching` (dans une `Task`, `AppState` étant en `.bootstrapping`) et dans `CredentialProviderViewController.viewDidLoad`, jamais depuis un initialiseur statique.
- **`RealmManager.openSessionDatabasesIfNeeded(_ kinds:)`** :
  - appelé par `openSession`, avec le même schéma (résolution du nom, warm-up hors du main thread, puis publication) ;
  - l'app ouvre `search`, `bubbles` et `import` ;
  - AutoFill n'ouvre que `search` : il ne démarre plus d'observateurs Bubbles, puisqu'il n'a pas d'UI Bubbles ;
  - une fois publiée, une configuration n'est plus jamais remise à nil dans le processus.
- **Avant la première session** : un accès à search, bubbles ou import lève `storageNoDatabaseConfigurationLoaded`, comme aujourd'hui. On garde ainsi l'échec fermé actuel sans coût.
- **Les configurations ne sont jamais remises à nil au verrouillage.** Les Realms ne sont fermés qu'au reset DEV complet.

**Session**
- **`CurrentSafeHolder`**, dans le module Storage :
  - `currentSafeId` et `lastSafeId` en mémoire, sous `OSAllocatedUnfairLock` ;
  - `load` en *compare-and-set* ;
  - `clear()` conserve `lastSafeId` ;
  - `currentSafeId()` lève une erreur, `currentSafeIdOrNil` non ;
  - ids en minuscules.
- **Échec fermé au point de passage unique.** `getRealm(for:)` lève `storageSafeNotLoaded` pour un type `SafeOwnedObject` ou `SafeOwnedChildObject` lorsque le périmètre vaut `.current` et qu'aucune session n'est ouverte. Les types globaux et `.safe(id)` restent accessibles.
- **Publishers** : ils capturent le `safeId` à l'abonnement et n'émettent que tant que `holder.currentSafeIdOrNil == sid`. Cela remplace les gardes `isLoaded.value` des l.210, 227 et 249.
- **`isLoaded`** garde son sens actuel (« authentifié ») tant que la PR de bascule #48 n'est pas mergée. Dans cette PR, qui est aussi la première à ouvrir le Realm data au lancement, `isLoaded` est supprimé et remplacé par `databasesState` (pour le stockage) et `isSafeReady` (pour la session). Les gardes de publisher passent au `safeId` capturé dans la même PR.
- **`isSafeReady`** = `CoreCrypto.isLoaded && currentSafeId != nil`, en un seul publisher partagé.

**Suppression des fichiers**
- **`deleteDatabase()`** est réservé au reset DEV complet (`#if DEV`).
- Le reset Plus et la récupération font des suppressions en place, par `realm.deleteAll()` dans une écriture, Realm par Realm, en gardant les fichiers de noms (D43).

### 5.4 Mécanisme de filtrage centralisé (équivalent de `SafeIdIsParam` / `@CrossSafeData`)

```swift
public enum SafeScope: Sendable, Equatable { case current, safe(String) }
public protocol UnscopedRealmObject: Object {}                   // RSafe, RMigrationState, REnqueuedMessage, REncDoubleRatchetKey, 7 *Import
public protocol SafeOwnedObject: Object { var safeId: String { get set } }  // RSafeItem, RIndexWordEntry, RSearchQuery, RContact, RSentMessage, RBackupRecord
public protocol SafeOwnedChildObject: Object {
    associatedtype Parent: SafeOwnedObject
    static var parentIdProperty: String { get }  // "itemId" | "id" | "contactId" | "conversationLocalId" | "fromContactId"
}
```

1. **Un seul point de passage privé**, `scopedResults(type, scope, realm)` :
   - un type direct renvoie `filter("safeId == %@")` ;
   - un type enfant lit d'abord les ids de ses parents dans le même Realm, puis renvoie `filter("%K IN %@", parentIdProperty, ids)` ;
   - quand l'appelant fixe un seul parent (`itemId == X`), on vérifie seulement que ce parent appartient au coffre.

   Le `.where(filter)` et le tri existants s'enchaînent ensuite sans changement. `getAll`, `getFirst`, `publisher`, `countPublisher`, `update`, `deleteAll` et `doesContain` gagnent un paramètre **`scope: SafeScope` obligatoire, sans valeur par défaut**, sur leurs surcharges `SafeOwnedObject` et `SafeOwnedChildObject`.
2. **Contrôle à la compilation.** Les surcharges sans `scope` sont contraintes par `where AppModel.RModel: UnscopedRealmObject`. Les 121 appels propres à un coffre ne compilent donc plus tant que chacun n'a pas choisi son périmètre explicitement. Exemples où le bon périmètre n'est **pas** `.current` : `__getOldestSentMessage(safeId:)` (`SentMessageRepositoryImpl.swift:22-26`, `.safe(param)`), les flows de `ContactRepositoryImpl` paramétrés par `safeId`, et les tâches d'arrière-plan (attribution, reprise de `deleteSafe`).
3. **Accès par clé primaire** (`object(forPrimaryKey:)` n'accepte pas de prédicat) :
   - on vérifie après lecture que la ligne appartient au coffre, ou que son parent lui appartient ;
   - une ligne d'un autre coffre est traitée comme absente (lecture) ou ignorée (suppression), avec une `assertionFailure` en DEBUG et un log sans id ;
   - **publisher par clé primaire d'un type direct** : un prédicat `pk == %@ AND safeId == %@`, dont le nom de clé est lu dans le schéma ;
   - **publisher par clé primaire d'un type enfant** (`SafeItemField`, `SafeItemRepositoryImpl.swift:228-230`) : à l'abonnement, on vérifie que le parent appartient au coffre (sinon le publisher émet `nil`), puis on garde la garde sur le `safeId` capturé.
4. **`save`** (dans `realm.write`) :
   - on renseigne ou on vérifie `safeId` ;
   - **on lève `storageCrossSafeWrite`** si une ligne de même clé primaire appartient à un autre coffre, ou si le parent d'un enfant appartient à un autre coffre ;
   - un parent absent est toléré : les clés et les champs sont enregistrés avant l'item (`UseCase+Archive.swift:672-676`, `UseCase+SafeItem.swift:336-338`) ;
   - `update(forKey:)` refuse `safeId` et la clé du parent.
5. **Opérations transverses explicites** : variantes nommées `…AllSafes`, utilisées seulement dans ces cas :
   - les ensembles d'ids pour la régénération : `getAllItemIdsAllSafes()` et `getAllFieldIdsAllSafes()` pour `UseCase+SafeItem.swift:654-655` ;
   - la reprise de suppression ;
   - le nettoyage des orphelins ;
   - le reset DEV.

   `@_spi(CrossSafe)` reste optionnel (D37). Le template de PR comporte une checklist sur ce point.

---

## 6. Écarts iOS vs Android

Tailles S, M, L ou XL. **Statut** :
- **=** : l'écart reste valable tel quel. Son texte dans `gaps.json` ne contient aucun mécanisme de l'option B ;
- **R** : il est réécrit pour A. **Le texte de cette table remplace alors le `whatToDo` de `gaps.json`** ;
- **X** : il est abandonné ou absorbé ;
- **N** : il est nouveau sous A.

La colonne « Phase » renvoie au §8. Trois ids de l'époque B sont renommés : l'ancien id est indiqué entre parenthèses pour garder la traçabilité avec `gaps.json`.

### 6.1 Données

| id | Écart (option A) | Taille | Risque | Phase | Statut |
|---|---|---|---|---|---|
| data-kmp-revert | `SafeSettings.kt` et `AppVisit.kt` commentés : `:domain` ne compile plus | S | Build | P0 | = |
| data-branch-wip-compile | Placeholders, `settingsRepository.` obsolètes, type inconnu dans `AppDelegate`, stubs morts, groupe Xcode `Settings` vidé | S | Build | P0 | R |
| data-safe-table-preauth (ex-data-safe-registry-realm) | Table `RSafe` dans le Realm data, lisible avant le login dans l'app et dans AutoFill, jamais touchée par un wipe | M | Perte / sécurité | P2, P3 | R |
| data-safe-entity | Schéma `RSafe` v6 complet (§5.2), `SafeId` en minuscules, égalité sur toutes les valeurs | M | Sécurité / perte | P2 | R |
| data-safe-repository-api | CRUD de `RSafe`, chaque opération en une écriture : insertion en 0, compactage, `setLastOpened`, propriétaire unique, version, `pendingDeletion` | M | Perte / sécurité | P2 | R |
| data-safe-creation-persistence | `createSafe` insère **une seule ligne `RSafe`** dans le Realm data déjà ouvert, avec sels, token, `bmk` enveloppée, `openingOrder` 0, version = dernière, réglages par défaut (`userDefaultsImported = true`), `AppVisit()` et le déplacement éventuel du propriétaire biométrique. Aucun nom de stockage, aucun fichier global, aucune session ouverte | M | Perte | P6, P9 | R |
| data-per-safe-settings-store | `RSafeSettings` embarqué à la place des fichiers d'options et des clés UserDefaults par coffre | L | Sécurité / UX | P2, P7 | R |
| data-safe-settings-model | Séparation global / par coffre (haptique, autorisation iCloud file-system, compteurs : global ; CTA Bubbles : par coffre), `CtaState`, dates optionnelles | M | UX | P2 | R |
| data-app-visit-per-safe | `RAppVisit` embarqué (sans le CTA Bubbles, qui va dans les réglages) | S | UX | P2, P3, P7 | R |
| data-global-settings-store | Liste globale du §5.2 dans UserDefaults `"Storage"`. Routage fondé sur la table `RSafe` et `RMigrationState` (pas de clé de version de disposition). Wipe de réinstallation déplacé dans `didFinishLaunching` et gardé par « app group sans données » | S | Perte | P1, P2 | R |
| data-item-scoping | `safeId` indexé sur `RSafeItem` ; champs et clés hérités | L | Sécurité / perte | P2, P4 | R |
| data-search-scoping | `safeId` indexé sur `RIndexWordEntry` et `RSearchQuery` ; remplacement des recherches récentes par coffre | M | Sécurité / casse | P2, P4 | R |
| data-bubbles-scoping | `safeId` direct sur `RContact`/`RSentMessage` ; 4 types hérités ; caches réinitialisés | L | Sécurité / perte | P1, P4 | R |
| data-current-safe-id-bridge | `BubblesSafeRepositoryImpl` alimenté par le holder ; un seul flow, `isSafeReady` corrigé | M | Sécurité | P5 | = |
| data-migrated-safe-id | Constante minuscule `d6cdd485-…`, **obligatoire**. Règle de conception : un `migrationBlock` ne lit aucun autre Realm ni fichier, et `RSafe #1` n'existe pas encore au moment où les blocs s'exécutent. Les blocs ne peuvent donc écrire que la constante | S | Perte | P1, P2 | R |
| data-import-staging-integrity | Espace de clés primaires partagé : toujours régénérer les ids, écrire le coffre cible, finalisation refusée si le coffre a changé | M | Perte (un autre coffre écrasé) | P4, P8 | R |
| data-file-icon-ownership | Icônes via `iconId` ; fichiers retrouvés par déchiffrement, puis journal `pendingDeletionFileIds` ; pas de dossiers par coffre | M | Perte / fuite | P8, P11 | R |
| data-thumbnails-cache | Purge par `fileId`, `removeAll` du cache Nuke ; pas de partition | S | Faible | P8, P11 | R |
| data-config-files-per-safe | `mslt`/`sislt`/`ct`/options/`lpvt` passent dans `RSafe` ; `st` n'est plus persisté ; brouillons liés à la session | M | Sécurité / perte | P2, P3, P5, P8 | R |
| data-keychain-layout | Slot `mk`/`smk` unique + propriétaire ; `bmk` devient une source de migration ; **pas d'`alsid`** | M | Sécurité | P1, P5 | R |
| data-backup-ownership | `RBackupRecord` **dans le Realm data**, avec une clé composite `location:fileName`. Écrit par `storeAutoBackup` dès R-A. Attribution unique des sauvegardes existantes au #1, relancée avant le premier coffre supplémentaire. `lastAuto/ManualBackupDate` dans `RSafeSettings`. `deleteSafe` supprime les fichiers attribués | M | Perte / déni | P3, P7, P8 | R |
| data-per-safe-migration-version | `RSafe.version`, exécuteur qui s'arrête au premier échec. État global dans `RMigrationState` (pas de clé de disposition) | M | Perte | P3 | R |
| data-realm-schema-migrations | Blocs réels (data 6, search 4, bubbles 4), constante seule, jamais de descente de version | M | Perte / crash | P1, P2 | R |
| data-legacy-migration | B1 (sans clé, tout processus, Realm data seulement) + B2 (UserDefaults, app seulement, #1 seulement) + exécuteur par coffre ; aucun déplacement de fichier | L | Perte (risque n°1) | P3 | R |
| data-delete-safe-cascade | Suppressions filtrées dans chaque Realm, `RSafe` en dernier, `pendingDeletion` comme journal, pierre tombale dans `RMigrationState` | L | Perte / sécurité | P11 | R |
| data-cross-safe-operations-audit | Audit des 157 appels (121 à modifier + 4 de cycle de vie) | M | Perte | P4, P8 | R |
| data-recovery-and-global-wipes | Récupération possible seulement si aucun `RSafe` n'existe ; suppression en place ; reset Plus en place | M | Perte (tous les coffres) | P6 | R |
| data-test-harness | Aucune cible XCTest ni fixture Realm | M | Perte | P0, P3, P12 | = |
| data-spotlight-scoping | `domainIdentifier` inchangé (bundle id). `deleteAllSearchableItems` remplacé par une suppression par les ids d'items du coffre courant : au changement de réglage, à la réindexation et à la suppression du coffre. Réindexation seulement pour le coffre chargé. Un tap Spotlight n'est résolu que dans le coffre chargé | M | Déni | P8 | R |
| data-change-password-atomicity | Une seule écriture du Realm data (crypto + clés) ; search rattrapé par drapeau ; `legacyStale` posé | M | Perte | P6 | R |

### 6.2 Authentification et session

| id | Écart | Taille | Risque | Phase | Statut |
|---|---|---|---|---|---|
| auth-branch-wip-fixes | Compilation, contrat `SafeRepository` | S | Build | P0 | = |
| auth-safe-crypto-record | Crypto par coffre dans `RSafe` ; accesseurs globaux retirés | M | Sécurité / perte | P2, P5, P6 | = |
| auth-data-realm-preauth (ex-auth-safe-registry-preauth) | Realm data ouvert au lancement ; `isLoaded` supprimé dans #48 et remplacé par `databasesState` + `isSafeReady` | M | Sécurité | P2, P6 | R |
| auth-legacy-crypto-migration | B1 lit les fichiers bruts ; `bmk` passe au login (V0→V1) dans tous les chemins de login, avec une lecture qui distingue « absent » d'« erreur » | M | Perte | P3, P5 | R |
| auth-password-login-loop | Boucle `async` sur `RSafe` par `openingOrder`, erreur unique | M | Sécurité / UX | P5 | = |
| auth-session-current-safe | `openSession`/`closeSession` et `CurrentSafeHolder`. `openSession` ouvre au besoin les Realms de session (une fois par processus), puis étapes avant session, holder, clés et observateurs. `closeSession` **ne décharge jamais les Realms** | M | Sécurité | P2, P5 | R |
| auth-corecrypto-unload-race | `unload` différé qui peut effacer les clés de la session suivante | S | Sécurité | P1 | = |
| auth-bubbles-key-per-safe | Régénération silencieuse sur erreur (`UseCase+Authentication.swift:137-144`) | S | Perte | P1, P3, P5 | = |
| auth-biometry-single-owner | Propriétaire dans `RSafe`, suppression avant ajout. `clearKeychainLeftoversIfNeeded`, `clearKeychain` et le reset de récupération effacent aussi le propriétaire | M | Sécurité | P5, P6 | R |
| auth-biometric-login-matching | Clé biométrique vérifiée contre le `cryptoToken` du propriétaire, avec auto-réparation | S | Sécurité | P5 | = |
| auth-inapp-reauth-current-safe | Seul le mot de passe du coffre courant est accepté, sans effet de bord sur `lpvt` | S | Sécurité | P6 | = |
| auth-change-password-gating-biometry | Vérification biométrique sans login complet (`SettingsViewModel.swift:46-48`) | S | Sécurité | P6 | = |
| auth-new-safe-creation | Unicité, crypto en attente, persistance sans ouverture | L | Sécurité / perte | P6, P9 | = |
| auth-change-password-per-safe | Seulement les clés et les lignes de recherche du coffre courant, unicité sur tous les coffres | M | Perte | P6 | R |
| auth-password-verification-per-safe | Rappel par coffre, lié au propriétaire biométrique | S | UX | P7 | = |
| auth-autolock-settings-per-safe | Autolock et proximité suivent le coffre ouvert | M | Sécurité | P7 | = |
| auth-background-autologin-safe | `lastSafeId` en mémoire + vérification du token ; pas d'item keychain ; items persistés absents = échec | S | Sécurité | P1, P5 | R |
| auth-switch-cleanup | Réinitialisation quand le verrouillage débouche sur un autre coffre | M | Déni | P8 | = |
| auth-autofill-extension-session | Démarrage et fin toujours verrouillés, pas de préchargement | M | Sécurité | P1, P7 | = |
| auth-delete-safe-crypto | `deleteSafe` : `closeSession` si c'est le coffre courant ; suppression de `mk`/`smk` si propriétaire ; effacement des items d'autologin si `lastSafeId` le désigne (il n'y a pas d'`alsid`) ; `RSafe` supprimé en dernier et `openingOrder` compacté dans l'écriture du Realm data. Aucun fichier de configuration par coffre. Jamais `deleteDatabase` ni `KeychainManager.deleteAll` | M | Sécurité | P11 | R |
| auth-auto-destruction | Absente | L | — | P13 | = (hors v1) |
| auth-app-state-zero-safe-recovery | Routage fondé sur `RSafe` et `RMigrationState`, table B1 complète (P3.2) ; zéro coffre en R-A → onboarding ; un `RSafe` à la crypto corrompue n'est jamais supprimé automatiquement (D17) | M | UX / perte | P3, P6 | R |
| auth-subkey-model-alignment | Clé d'index dérivée vs clé aléatoire enveloppée | L | — | P13 | = (hors v1) |
| auth-shake-to-lock | Absent | M | — | P13 | = (hors v1) |
| auth-tests | Aucun test crypto ni session | M | Sécurité | P0, P5 | = |
| auth-archive-crypto-per-safe | Export et sauvegarde avec le sel, le token et la `bmk` du `RSafe` courant | S | Perte | P6 | = |

### 6.3 UI

| id | Écart | Taille | Risque | Phase | Statut |
|---|---|---|---|---|---|
| ui-branch-legacy-callsites | 61 appels cassés : **annulation du renommage**, sans shims | M | Build | P0 | R |
| ui-settings-environment | `SettingsEnvironment` à recréer (`ObservableObject`, `switchToLatest`) | M | UX | P7 | = |
| ui-multisafe-coordinator | Coordinateur de création | L | Sécurité / UX | P9 | = |
| ui-multisafe-presentation-screen | Écran + `multisafe.json` | S | Faible | P9 | = |
| ui-multisafe-password-creation | Mode `.multiSafe`, contrôle d'unicité asynchrone | M | Sécurité | P9 | = |
| ui-multisafe-password-confirmation | Mode `.multiSafe` | S | Faible | P9 | = |
| ui-multisafe-biometry-step | Libellés multi-coffre ; ne pas désactiver globalement sur annulation ; ordre de mise en avant des boutons (décision produit, D24) | M | Sécurité | P9 | = |
| ui-multisafe-congratulation | Persiste sans ouvrir ; alerte et « réessayer » | M | Perte | P9 | = |
| ui-signin-new-safe-entry | Bouton « + » sur le sign-in | M | UX | P9 | = |
| ui-settings-new-safe-entry | Entrée *App wide* + verrouillage à la fin | S | Sécurité | P10 | = |
| ui-signin-multi-safe-behaviour | Erreur générique, pas de gel du main thread, bouton biométrique lié à `hasBiometricSafe` | M | Déni / UX | P5 | = |
| ui-lockedwindow-safe-switch | Home réinitialisé **avant** le masquage de la LockedWindow | M | Déni | P8 | = |
| ui-home-lock-action | « Verrouiller » dans Home > Autres | S | UX | P7 | = |
| ui-appstate-routing | `calculateState` fondé sur `RSafe` (§8, P6) ; `AppState` démarre en `.bootstrapping` sans lecture Realm dans `init` | M | Perte / UX | P3, P6 | R |
| ui-appstate-per-safe-behaviours | Autolock, proximité, haptique (globale) | M | Sécurité | P7 | = |
| ui-settings-tabs | Onglets « Ce coffre » / *App wide*, haptique et autorisation iCloud file-system dans *App wide* | L | UX | P10 | R |
| ui-settings-independent-safes-card | Carte masquable par coffre | S | Faible | P10 | = |
| ui-settings-delete-safe | Ligne, confirmation, navigation | M | Perte | P11 | = |
| ui-settings-per-safe-copy-and-biometry-toggle | Footer toujours affiché, toggle lié au propriétaire | S | UX | P10 | = |
| ui-in-app-reauth-current-safe | Voir auth-inapp-reauth | M | Sécurité | P6 | = |
| ui-change-password-multi-safe | Message d'unicité, traitement asynchrone | M | Sécurité | P9 | = |
| ui-new-safe-first-open | Flags de première ouverture par coffre, conseil de sauvegarde à partir de `createdAt`, proposition « importer une sauvegarde » dans le nouveau coffre | S | UX | P9 | = |
| ui-onboarding-first-safe | `createSafe` à la place de `setupAuthentication` : il insère une ligne `RSafe` dans le Realm data déjà ouvert et **n'ouvre pas de session** (ni `CoreCrypto`, ni Realms de session). On garde `updateIsFirstInstallDone` et l'UX de premier lancement ; en cas d'échec, alerte et on reste sur l'écran | S | Perte | P6 | R |
| ui-autofill-extension | Déconnexion par requête, écrans « aucun coffre » et « ouvrez oneSafe » | S | Sécurité | P1, P7 | = |
| ui-deeplinks-spotlight-cross-safe | Liens et taps Spotlight appliqués au coffre ouvert | S | Déni | P8 | = |
| ui-strings-loco | Clés existantes à câbler ; clés R-A avant la fin de P7 | S | Faible | P7, P12 | = |
| ui-accessibility | A11y des nouveaux écrans | S | Faible | P12 | = |
| ui-analytics-logging | Pas de métadonnées de coffre dans les logs, KMP → Crashlytics compris | S | Déni | P0, P12 | = |
| ui-per-safe-security-extras | Auto-destruction, shake, widget panique | XL | Parité | P13 | = (hors v1) |
| ui-acceptance-tests | Couverture de navigation | M | UX | P12 | = |
| ui-current-safe-id-single-source | Une seule source d'id, pour Swift comme pour KMP | S | Perte | P2, P5 | = |
| ui-lockedwindow-outside-unlocked | Autolock hors `.unlocked` | S | Sécurité | P1 | = |
| ui-home-sort-display-per-safe | Tri et affichage par coffre | S | UX | P7 | = |

### 6.4 Fonctionnalités

| id | Écart | Taille | Risque | Phase | Statut |
|---|---|---|---|---|---|
| feat-legacy-callsites | Voir ui-branch-legacy-callsites | S | Build | P0 | R |
| feat-kmp-domain-models-commented-out | Doublon de data-kmp-revert | S | Build | P0 | X (absorbé) |
| feat-bubbles-safe-provider | Provider KMP alimenté par le holder | M | Sécurité | P5 | = |
| feat-bubbles-contact-datasource | Mapping `toAppModel` ; flows qui honorent `safeId` ; `__getContactInSafe` | M | Sécurité / perte | P1, P4 | = |
| feat-bubbles-sent-messages | Filtré par `safeId` (colonne du Realm bubbles unique) ; « le plus ancien » = `order` minimal ; `deleteAll` par coffre ; purge déclenchée après l'ouverture de session, avec le TTL du `safeId` reçu | S | Perte | P1, P4, P8 | R |
| feat-bubbles-app-queries-cascade | API de masse par coffre ; cascade à la suppression d'un contact ; id de `EnqueuedMessage` | M | Perte | P1, P4 | = |
| feat-bubbles-settings-per-safe | Délai de renvoi, aperçu, flags, CTA Home | S | UX | P7 | = |
| feat-bubbles-data-migration | Re-stamp de `RContact.safeId` et `RSentMessage.safeId` vers **la constante**, dans le `migrationBlock` bubbles v3→v4, idempotent. Pas de nouvel UUID, pas d'adoption de fichier, pas de re-stamp dans `finishAuthentication` | M | Perte | P1 | R |
| feat-bubbles-message-order-migration | Étape V1→V2, app seulement, limitée au #1 | S | UX | P3 | = |
| feat-bubbles-master-key-per-safe | `RSafe.encBubblesMasterKey` pour le login, l'export et le changement de mot de passe | M | Perte | P3, P5, P6 | = |
| feat-kmp-reset-conversation-safeitemid | `safeItemId = safeId` dans `ResetConversationUseCase.kt:79` | S | Faible | P1 (opt.) | = |
| feat-bubbles-incoming-links | Liens et archives attendent `isSafeReady` | S | Déni | P8 | = |
| feat-backup-settings-per-safe | Réglages, dates, avertissements par coffre | M | UX | P7 | = |
| feat-backup-ownership-storage | `RBackupRecord` (clé composite) : liste, élagage, « restaurer la dernière » par coffre ; visibilité des fichiers non attribués ; boutons « ouvrir dans Fichiers » (D20) | L | Perte / déni | P7, P8 | R |
| feat-backup-export-current-safe | Export limité au coffre courant | M | Sécurité | P4, P8 | = |
| feat-backup-trigger-lifecycle | Exécution liée au `safeId` capturé | S | Perte | P8 | = |
| feat-backup-locked-safes | Pas de sauvegarde des coffres fermés | XL | Rare | P13 (écart documenté) | = |
| feat-import-scope-current-safe | *Replace* limité au coffre courant, ids **toujours** régénérés, typo l.775 | L | Perte | P8 | R |
| feat-import-bubbles | Wipe limité au coffre courant, remappage des ids de contact | M | Perte | P8 | R |
| feat-autofill-session-isolation | Clés de la requête précédente encore chargées | S | Sécurité | P1, P7 | = |
| feat-autofill-signin-and-migration | Migration du Realm data et B1 au lancement d'AutoFill, migration search au login ; jamais bubbles ni import ; refus dans les cas limites | M | Perte / UX | P3, P7 | R |
| feat-autofill-data-scoping | Liste et recherche par session | M | Sécurité | P4, P8 | = |
| feat-autofill-credential-identity-store | Aucune identité QuickType enregistrée | S | Déni | P8 (décision) | = |
| feat-share-extension | Inbox traitée seulement une fois le coffre prêt | S | Faible | P8 | = |
| feat-clipboard-per-safe | Délai du coffre où la copie a été faite | S | Faible | P7 | = |
| feat-search-index-per-safe | Colonne `safeId` ; cache réinitialisé au changement de coffre | M | Casse | P2, P4 | R |
| feat-recent-searches-per-safe | Remplacement par coffre + garder N (`RecentSearchDao`) | S | Perte | P4 | = |
| feat-saved-search-text | `st` en clair : on ne le persiste plus | S | Déni | P1 | R |
| feat-spotlight-per-safe | Réglage par coffre (désactivé pour un nouveau coffre) ; désactivation = suppression des ids d'items du coffre ; aucune migration Spotlight | M | Déni | P8 | R |
| feat-items-lists-scoping | Environnements qui suivent l'id et se vident à la fermeture | M | Sécurité | P4, P8 | = |
| feat-bin-purge | Purge par coffre à chaque login (le déchiffrement d'`encKind` l'impose) | S | Perte | P1, P4 | = |
| feat-sorting-positions | Positions calculées sur le coffre courant | S | UX | P4, P7 | = |
| feat-drafts-per-safe | Slot unique, effacé si le coffre diffère, supprimé même en cas d'échec de déchiffrement | S | Déni | P8 | R |
| feat-duplicate-discovery | Création dans le coffre courant ; flags par coffre ; renommer `UseCase.createSafe(index:)` (`UseCase+Discovery.swift:51`) en `createDiscoveryFolder(index:)` | S | Faible | P4 | = |
| feat-thumbnails-files-cleanup | Plus d'effacement global | S | Perte | P8, P11 | R |
| feat-debug-tools | « Tout supprimer » limité au coffre ; reset DEV complet (4 Realms, table `RSafe` et `RMigrationState` comprises, `mk`/`smk`, Spotlight, sauvegardes, brouillons) ; reset Plus en place ; section DEV multi-coffre ; le panneau debug du sign-in n'affiche aucun nom de fichier ni id | S | Faible | P3, P6, P12 | R |
| feat-delete-safe-feature-cleanup | Hooks de nettoyage par fonction | M | Perte | P11 | = |
| feat-first-safe-migration-cross-cutting | Tampons dans les `migrationBlock`, sauvegardes attribuées | M | Perte | P2, P3 | R |
| feat-change-password-cross-safe | Seulement les lignes du coffre courant (aujourd'hui, l'erreur survient dès qu'un 2ᵉ coffre n'est pas vide) | S | Casse | P6 | R |

### 6.5 KMP et plateforme

| id | Écart | Taille | Risque | Phase | Statut |
|---|---|---|---|---|---|
| kmp-revert-branch-domain-edits | Doublon de data-kmp-revert | S | Build | P0 | X (absorbé) |
| kmp-bubbles-safe-repository | `__currentSafeId` lève `SAFE_ID_NOT_LOADED` ; un seul flow | M | Sécurité | P5 | = |
| kmp-flow-bridge-cancellation | 6 producteurs Swift qui ne libèrent jamais leurs sinks | M | Mémoire | P1 | = |
| kmp-datasource-safeid-honoring | Les datasources Swift ignorent `safeId` | M | Sécurité | P1, P4, P7 | = |
| kmp-safe-id-canonical-format | Minuscules des deux côtés | S | Perte | P2 | = |
| kmp-koin-bootstrap-settings | `AppDelegate:30` ; `MessagingSettingsRepository` par `safeId` ; `doInitKoin` reste synchrone dans `didFinishLaunching` | S | Build | P0, P7 | = |
| kmp-reuse-boundary-adr | Frontière documentée (on n'exporte pas `:domain`) | S | Faible | P0 | = |
| kmp-room-stack-alternative | Pile Room dormante, confirmée inutilisée | XL | — | fermé (D1) | X |
| kmp-reset-conversation-safeitemid | Doublon de feat-kmp-reset-… | S | Faible | P1 (opt.) | X (absorbé) |
| kmp-contract-tests | Test `iosTest` du pont de Flow | S | Faible | P1 | = |
| ios-unit-test-infrastructure | Deux cibles XCTest ; racine de test injectable par un initialiseur `internal` seulement | L | Perte | P0 | R |
| crashlytics-patch-maintenance | Régénérer `crashlytics_remove.patch` avant chaque release | S | Faible | P7, P12 | = |
| kmp-build-gates | Gates de build | S | Moyen | P0 | = |
| autofill-kmp-process-constraint | Koin n'est pas démarré dans AutoFill : session 100 % Swift | S | UX | P5 | = |
| ios-branch-swift-compile-break | Le code Swift de la branche ne compile pas | M | Build | P0 | = |
| ios-bubbles-bulk-apis-unscoped | Export, *Replace* et `hasContact` globaux | M | Sécurité | P4 | = |

### 6.6 Issues de la revue du plan B

| id | Écart | Taille | Risque | Phase | Statut |
|---|---|---|---|---|---|
| rev-recovery-gate (ex-rev-recovery-layout-gate) | La récupération n'est proposée que si aucun `RSafe` n'existe **et** `bootstrapVersion < 1` (table B1, P3.2) | S | Perte (tous) | P3, P6 | R |
| rev-migration-pending-state | État `.bootstrapping` (ouverture du Realm data + B1 + B2) avec « Réessayer » ; `createSafe` refusé tant que `bootstrapVersion < 1` | M | Perte | P3 | R |
| rev-background-key-wipe | `withBackgroundAssertion` + effacement synchrone à l'expiration | S | Sécurité | P1 | = |
| rev-icloud-main-thread | Attribution iCloud hors du main thread, placeholders `.icloud` | S | Watchdog | P3 | = |
| rev-migration-process-gate | Étapes `.anyProcess` / `.appOnly` | S | Perte | P3 | = |
| rev-registry-location | Plus de registre | — | — | — | X (remplacé par a-strict-db-names) |
| rev-cross-process-file-deletion | Plus de suppression de fichiers Realm dans aucune variante livrée ; il reste la résurrection par upsert | M | Perte | P1, P3, P4 | R (voir a-autofill-update-only-writes, a-plus-reset-in-place) |
| rev-biometry-autoprompt | Prompt automatique selon D8 | S | Déni / UX | P5 | = |
| rev-archive-cross-platform | Archives iOS ↔ Android | M | Perte | P7, P8, P12 | = |
| rev-device-restore | Restauration : keychain vs `RSafe`, exclusion iCloud (plus de nouveaux dossiers) | M | Perte | P12 | R |
| rev-rollback-policy | Pas de downgrade ; levier distant éventuel via le canal `app-maintenance` (D34) ; rejeu de B1 refusé si `legacyStale` | S | Moyen | P0 | R |
| rev-realm-sdk-lifecycle | SDK Realm maintenu par la communauté (A engage autant que B) | S | Long terme | P0 | = |
| rev-branch-misc-changes | `.swiftlint.yml`, `pb.swift` | S | Faible | P0 | = |
| rev-test-target-entitlements | Cible sans hôte vs cible hébergée, qui ne sert qu'au keychain | S | Moyen | P0 | R |

### 6.7 Nouveaux écarts propres à l'option A

| id | Écart | Taille | Risque | Phase | Statut |
|---|---|---|---|---|---|
| a-realm-lifecycle-split | Realm data ouvert au lancement, Realms de session à la première session ; configuration publiée après le warm-up hors du main thread ; gardes de publisher sur le `safeId` capturé ; échec fermé dans `getRealm` | M | Sécurité / watchdog | P2, P6 (#48) | N |
| a-strict-db-names | Repli `?? createNew…` et `"db"` (`RealmManager.swift:336-366`) : un `dbn` illisible crée une base vide et donc zéro coffre. Règle par Realm (P1.10) | S | Perte | P1 | N |
| a-safe-scope-mechanism | `SafeScope` obligatoire + protocoles + surcharges contraintes ; 121 appels + 4 de cycle de vie | L | Sécurité / casse | P2, P4 | N |
| a-pk-ownership-guard | Clés primaires partagées : `save` lève une erreur sur une écriture croisée ; gardes sur les accès par clé primaire, y compris pour les enfants | M | Perte | P4 | N |
| a-safeid-stamp-blocks | Blocs sans exception, constante seule ; aucun `""` résiduel | M | Crash en boucle | P1, P2 | N |
| a-autofill-update-only-writes | Écritures inter-processus faites comme « lecture dans l'écriture, sinon rien » (`updateConsultedDate`) ; retrait du main thread (`ContentView.swift:170`) | S | Perte | P1, P4 | N |
| a-in-memory-caches-reset | `ContactRepositoryImpl.contacts`, `SafeMessageRepositoryImpl.safeMessages`, cache de recherche, `AutoFillSearchEnvironment` | S | Déni | P4, P5 | N |
| a-contact-delete-cascade | `deleteContact` laisse messages, handshake et messages envoyés, que plus aucun filtre n'atteint | S | Fuite / espace | P4 | N |
| a-orphan-sweep | Balayage sans clé, dans l'app, limité aux `safeId` inscrits dans `RMigrationState.deletedSafeIds`, plus les enfants sans parent du Realm bubbles | S | Espace | P11 | N |
| a-rsafe-freshness | `realm.refresh()` avant les lectures de la table `RSafe` hors run loop ; mutations dans des écritures | S | Incohérence | P2 | N |
| a-deletedatabase-open-files | `deleteDatabase` sur des Realms ouverts (app + AutoFill) | S | Crash / corruption | P3 | N |
| a-in-list-perf | Performance des `IN` pour `getAllKeys`, l'export et le cache de messages sur un gros coffre | S | Perf | P2 (spike) | N |
| a-doc-drift | `KMP_MIGRATION_NOTES.md:31`, KDoc `RoomLocalDataSourceModule.ios.kt:125-128,199`, message de PR `637e8c0e4` | S | Faible | P0 | N |
| a-enqueued-lazy-subscription | `EnqueuedMessageRepositoryImpl.init` s'abonne à Realm à la résolution Koin (`AppDelegate.swift:22,73-74`) ; abonnement paresseux au premier `__getOldestAsFlow`, avec `min(id)` | S | Watchdog / perte | P1 | N |
| a-autologin-missing-keys | Items d'autologin absents : `autoLogin` réussit sans clés et la LockedWindow disparaît (`AppState.swift:207-211`) | S | Sécurité | P1, P5 | N |
| a-plus-reset-in-place | Le reset `#if DEV \|\| PLUS` supprime `db/` pendant qu'AutoFill peut tenir les Realms ouverts | S | Crash / corruption | P3 | N |
| a-legacy-stale | Le rejeu de B1 après un changement de mot de passe rendrait le coffre illisible | S | Perte | P6 | N |

---

## 7. Décisions à prendre

### 7.1 Réévaluation de D1 à D34

| # | Sujet | Verdict | Recommandation (option A) | Avant |
|---|---|---|---|---|
| D1 | Stockage | **Réécrite** | **A (imposée).** Room KMP reste dormante et fermée. L'ADR note le statut communautaire du SDK Realm et les critères qui déclencheraient une réévaluation. | P0 |
| D2 | Table des coffres et déni plausible | **Réécrite** | Pas de registre à part : la table `RSafe` va dans le Realm data. Le nombre de coffres et leurs réglages restent lisibles sur disque : exposition acceptée et documentée, équivalente à Android sans SQLCipher. | P0 |
| D3 | Propriétaire de la session | Conservée | `CurrentSafeHolder` en Swift, dans Storage. KMP le voit via `BubblesSafeRepository`. `:domain` n'est pas exporté. | P2 |
| D4 | Id du coffre migré | **Conservée, désormais obligatoire** | Constante minuscule `d6cdd485-…`, qui vit dans `StorageConstant`, écrite par les `migrationBlock`, qui ne lisent aucun autre Realm ni fichier : `RSafe #1` n'existe pas encore quand ils s'exécutent. Les nouveaux coffres reçoivent un UUID aléatoire en minuscules. | P1 |
| D5 | Format `SafeId` | Conservée | Hex avec tirets, en minuscules. Conversions `KotlinUuid` centralisées. | P2 |
| D6 | Branche | **Réécrite** | Branche d'intégration conservée. On **annule le renommage `_LEGACY`** au lieu d'écrire des shims. P1 part en PR vers `develop`. Après R-A, on travaille sur `develop` derrière `multiSafeUI`. | P0 |
| D7 | Releases | **Réécrite** | **R-A** (fin P7), mono-coffre. Changements visibles : « Verrouiller », erreur générique avec loader, écrans AutoFill, `.bootstrapping`. **R-B** (fin P12) : flag ouvert et purge legacy déclenchée par l'état de l'appareil. R-A+1 et R-B+1 disparaissent. | P3 |
| D8 | Biométrie | Conservée | Propriétaire unique, suppression avant ajout, ré-enregistrement **après** le commit du changement de mot de passe, **vérification de la clé contre le `cryptoToken`** avec auto-réparation. Prompt automatique si `hasBiometricSafe()` (parité Android). | P5 |
| D9 | Clé d'index | Conservée | Dérivée par coffre (`RSafe.searchIndexSalt`). Alignement sur Android après la v1. | P2 |
| D10 | Changement de mot de passe | **Abandonnée → remplacée** | Une écriture du Realm data (sels, token, `bmk`, clés, date de vérification, `searchIndexNeedsRebuild = true`, et `RMigrationState.legacyStale = true` pour #1), puis une écriture search, puis le drapeau remis à false. Au login, si le drapeau est encore posé, on purge et on reconstruit l'index du coffre. | P6 |
| D11 | Ordre du login | Conservée | Dernier ouvert en premier, arrêt au premier coffre qui correspond. | P5 |
| D12 | Création | Conservée | Crypto en attente et unicité à l'étape mot de passe. Persistance à l'apparition de Félicitations, sous assertion d'arrière-plan. | P9 |
| D13 | Global ou par coffre | **Conservée, amendée** | Voir §5.2. `isFileSystemIcloudBackupAuthorized` et l'haptique sont **globaux** et vont dans *App wide* (P10). `bubblesHomeCardCta` va dans `RSafeSettings` (parité Android). `proximityLockOption` reste par coffre, appliqué à l'ouverture de session (voir D41). | P2 |
| D14 | Réglages lus sans coffre chargé | **Réécrite** | `lastSafeId` en mémoire, sinon valeurs par défaut. Jamais `openingOrder == 0`. Pas d'`alsid`. | P2 |
| D15 | AutoFill avant l'app | **Réécrite** | AutoFill exécute la migration du Realm data et B1. Il **ne crée jamais de nom** de Realm. Il refuse, avec « Ouvrez oneSafe pour terminer la mise à jour », seulement si `dbn` manque, si `isObsoleteKeyStillExisting()`, si B1 échoue, dans l'état #1133, ou si la `bmk` d'un coffre est indéchiffrable. | P3 |
| D16 | Purge legacy | **Réécrite** | App seulement, après un déverrouillage réussi, si `bootstrapVersion ≥ 1`, `RSafe(#1).version ≥ 1` et B2 fait. Elle supprime `mslt`, `sislt`, `ct` (déjà supprimés si `legacyStale`), les options, `lpvt`, `bmk` et les clés UserDefaults par coffre. **Jamais** `dbn`/`idbn`/`srch`/`bbls` (ils sont vivants), ni `mk`/`smk`, `filesStorage` ou `icons`. `st` est supprimé dès P1. | P3 |
| D17 | Récupération | **Réécrite** | `.recovery` seulement si **aucun `RSafe`** existe, `bootstrapVersion < 1` et B1 a conclu « crypto incomplète + données » (table P3.2). Le wipe se fait en place, puis `createSafe`, avec un id aléatoire, des réglages par défaut et `userDefaultsImported = true`. Un `RSafe` existant mais à la crypto corrompue (token absent, sel vide) n'est **jamais** supprimé automatiquement : il est exclu de la boucle de login, avec un log sans id. Sa suppression passe par « Supprimer ce coffre » ou par un correctif. | P6 |
| D18 | Zéro coffre | **Amendée** | **En R-A** (flag fermé) : zéro coffre avec `isFirstInstallDone` → onboarding (`createSafe`), jamais un sign-in sans « + ». **En R-B** : sign-in avec « + » après la suppression du dernier coffre, à chaud comme à froid. La parité Android serait l'onboarding à froid. | P6 |
| D19 | Spotlight | **Réécrite** | `domainIdentifier` **inchangé** (bundle id, divergence iOS conservée). `deleteAllSearchableItems` est remplacé par `deleteSearchableItems(withIdentifiers:)` sur les ids d'items du coffre (en clair dans `RSafeItem`). Réglage par coffre, désactivé pour un nouveau coffre. La désactivation supprime les ids du coffre. Un tap vers un item hors du coffre chargé ne fait rien. Aucun `safeId` n'entre dans l'index système. | P8 |
| D20 | Sauvegardes | **Amendée** | `RBackupRecord` dans le Realm data, avec une clé composite `location:fileName` (le même fichier existe en local et sur iCloud), rétention de 5 par coffre et par emplacement, suffixe aléatoire (jamais le `safeId`). **Écrit par `storeAutoBackup` dès R-A (P7).** Attribution des fichiers existants au #1 en arrière-plan (P3.5), relancée juste avant le premier `createSafe` supplémentaire tant qu'un seul `RSafe` a existé. Fichiers non attribués : jamais élagués, **visibles de tous les coffres** dans la liste « restaurer » avec la mention « sauvegarde antérieure » (décision produit, à confirmer). Les boutons « ouvrir dans Fichiers » restent : ils ouvrent un dossier partagé et n'identifient aucun coffre. À la suppression d'un coffre, ses fichiers attribués sont supprimés, iCloud compris : `NSFileCoordinator` hors du main thread, placeholders `.icloud` inclus. Les échecs sont repris au lancement suivant grâce à la pierre tombale. | P7, P8 |
| D21 | Import *Replace* | **Réécrite** | Ids **toujours** régénérés. Suppression définitive limitée au coffre courant (UX iOS conservée). Wipe Bubbles du coffre courant et ids de contact remappés. L'alignement Android (corbeille + ajout) est optionnel. | P8 |
| D22 | Brouillons et `st` | **Réécrite** | Slot unique lié à la session, effacé au lancement et si le coffre ouvert diffère. `st` n'est plus persisté (P1). | P8 |
| D23 | AutoFill | Conservée | Pas de « + », pas d'`ASCredentialIdentityStore`, écran « aucun coffre ». | P7 |
| D24 | Hébergement UX | Conservée, complétée | `fullScreenCover` depuis le sign-in, sheet depuis Réglages, pas de « + » dans la LockedWindow. Étape biométrie : ordre de mise en avant des boutons à trancher par le design (proposition : « Activer » en principal, comme l'onboarding). | P9 |
| D25 | Textes | Conservée | `Strings.MultiSafe.*`, variante Face ID via Loco. | P9 |
| D26 | Suppression (UX) | Conservée | Dialogue de confirmation, loader bloquant, suppression puis navigation. | P11 |
| D27 | Périmètre v1 | Conservée, amendée | Exclus : auto-destruction, shake, widget panique, sauvegarde des coffres fermés, alignement des sous-clés, QuickType, **`RSafeFile`**. | P2 |
| D28 | Tests | **Amendée** | `oneSafeTests` (sans hôte : logique, Realm sur dossier temporaire ou `inMemoryIdentifier`) + `oneSafeHostedTests` (hébergée par `oneSafeDev`, **keychain seulement, aucun Realm**), toutes deux dépendantes de `CompileKMP`. | P0 |
| D29 | Changement de mot de passe non atomique aujourd'hui | **Réécrite** | Corrigé structurellement en P6 (une écriture), livré avec R-A. | P0 |
| D30 | Bugs Android à signaler | Conservée, complétée | La liste du §2, plus `onMigrationDone` avant le commit. | P0 |
| D31 | Migration en attente | **Réécrite** | Un seul état `.bootstrapping`, avec « Réessayer ». La garde de migration porte sur `RMigrationState` et la clé primaire du #1, jamais sur « aucun `RSafe` ». | P3 |
| D32 | Archives | Conservée | `OneSafeArchive.proto` inchangé. Une archive ne contient que le coffre courant. Tests croisés. | P2 |
| D33 | Conventions Swift | Conservée | iOS 16.4 et Swift 5 : `ObservableObject`/Combine, pas de `@Observable`. | P0 |
| D34 | Rollback | **Amendée** | Correction en avant, force-upgrade, pas de downgrade TestFlight de part et d'autre d'un changement de version de schéma. **Levier distant** : le JSON `app-maintenance.lunabee.studio` (déjà consommé pour les produits IAP) peut porter une clé optionnelle `multiSafeCreationDisabled`, qui **ne fait que masquer les points d'entrée de création**. Absente ou illisible, elle vaut `false`. Elle n'agit jamais sur les coffres existants, sur la boucle de login ni sur la suppression. Recommandation : l'ajouter (coût S, en P9). À trancher par le PO, car c'est un nouvel usage d'un canal Lunabee. | P0 |

### 7.2 Nouvelles décisions propres à A

| # | Décision | Recommandation |
|---|---|---|
| D35 | Propriété des fichiers | **Pas de `RSafeFile` en v1.** Au début de `deleteSafe`, le coffre est ouvert : on déchiffre ses `fileId` et on les fige dans `RSafe.pendingDeletionFileIds`, dans la même écriture que `pendingDeletion`. La reprise se fait ensuite sans clé. Si l'app plante avant cette écriture, rien n'est supprimé ; les fichiers orphelins restent chiffrés avec des clés d'items disparues, c'est donc de l'espace perdu et pas une fuite. L'export continue de dériver les fichiers des champs, ce qui évite le bug Android `47e85c67d`. |
| D36 | Enfants : `safeId` hérité ou dupliqué | **Hérité** (parité Android, aucune colonne en plus), avec un filtrage en deux temps. On passe à une colonne dupliquée seulement si le spike perf (5 000 items / 25 000 champs) montre des `IN` trop lents pour `getAllKeys`, l'export ou le cache de messages. |
| D37 | Opt-in transverse | Suffixe `…AllSafes` + checklist de PR. `@_spi(CrossSafe)` seulement si le spike le valide entre les frameworks du projet : ce n'est pas nécessaire, puisque seul Repositories appelle `RealmManager`. |
| D38 | Versions de schéma | data **6** : on saute 5, que des builds de la branche ont déjà écrit, et on supprime les lignes `RSafe` brouillon si `oldSchemaVersion == 5`. search **4**. bubbles **4**, sur `develop` dès P1, avec la correction de `toAppModel` **dans le même build**. import **2**. |
| D39 | Realms ouverts avant le login | **Le Realm data seul**, au lancement de l'app et d'AutoFill : c'est le seul dont le contenu est nécessaire avant le login (table `RSafe`). search, bubbles et import sont configurés à la **première ouverture de session du processus** (AutoFill : search seulement), puis jamais fermés au verrouillage. Chaque configuration n'est publiée qu'après son warm-up hors du main thread, ce qui supprime la course sur les configurations et le risque « Cannot migrate Realms that are already open ». Conséquence : B1 ne peut pas compter les `RContact`. La garde #1133 utilise « `RSafeItem` > 0 **ou** fichier Realm bubbles présent » (P3.2). La zone de transit d'import est purgée à `closeSession`. |
| D40 | Accès par clé primaire vers un autre coffre | Lecture et suppression : traitées comme absentes, avec une assertion DEBUG. Écriture : erreur `storageCrossSafeWrite`, qui annule la transaction. |
| D41 | Proximité | Par coffre (réglage de sécurité de l'onglet « Ce coffre »), activée par `openSession` et désactivée par `closeSession`. L'alternative est de la garder globale dans `plo` (lue avant le login). B1 recopie `plo`. |
| D42 | Écritures AutoFill et `bmk` | Mise à jour seule, lecture dans le bloc d'écriture, rien si la ligne ou le coffre a disparu ou est en `pendingDeletion`. **AutoFill ne remplace jamais une `bmk` existante.** Il ne peut créer que la première, si elle est absente du keychain **et** de `RSafe`, en *compare-and-set* (`encBubblesMasterKey == nil` revérifié dans l'écriture). Une `bmk` indéchiffrable dans AutoFill → refus « Ouvrez oneSafe ». |
| D43 | `deleteDatabase` et resets | `deleteDatabase` est réservé au reset **DEV** (`#if DEV`, qui finit par `fatalError`). Le reset **Plus** et la récupération utilisent `realm.deleteAll()` dans une écriture, Realm par Realm, en gardant les fichiers de noms. L'ADR le consigne : ainsi, aucune variante livrée ne supprime un fichier Realm en fonctionnement, ce qui fonde l'absence de baux. |
| D44 | Performance de la migration search dans AutoFill | À mesurer sur une grosse fixture (le warm-up search a lieu au login d'AutoFill). En repli, AutoFill n'ouvre pas un Realm search dont `schemaVersionAtURL` est inférieur à la cible, et liste les items sans recherche. |
| D45 | Pierres tombales | `deleteSafe` inscrit le `safeId` dans `RMigrationState.deletedSafeIds` dans son écriture initiale. Le nettoyage des orphelins ne balaie que ces ids, et les retire une fois le balayage fini. **Jamais « tout `safeId` sans `RSafe` »**, pour ne pas détruire les données que la garde #1133 et la reprise de B1 préservent. |
| D46 | Sources legacy périmées | Dès que la crypto de `RSafe #1` diverge des fichiers (changement de mot de passe), `legacyStale = true` est posé dans la même écriture, puis `mslt`, `sislt` et `ct` sont supprimés après le commit. Tout rejeu de B1 (action DEV ou correctif) est refusé si `legacyStale`. La même règle vaut pour la première modification de réglage après B2 : on pose `legacyStale`, sans rien supprimer d'autre avant la purge D16. |

---

## 8. Plan par phases

**Principes appliqués à toutes les phases** :
- aucun nouveau fichier Realm ni aucune nouvelle base ; les Realms de test sont des instances des quatre configurations existantes, sur un dossier temporaire ;
- aucun effacement global en dehors du reset DEV ;
- toute API volontairement transverse porte le suffixe `…AllSafes` ;
- tout code en arrière-plan ou différé reçoit un `safeId` explicite (`.safe(id)`) ;
- aucune modification de modèle KMP pour faire de la place à Swift (`git diff develop -- oneSafe6_KMP` vide, sauf pour le pont de Flow et `ResetConversation`) ;
- toute étape de migration déclare les processus où elle peut tourner ;
- tout effacement de clés au passage en arrière-plan tourne sous `withBackgroundAssertion` ;
- à partir de P4, chaque test tourne avec 0 à 2 coffres cachés en plus, insérés directement dans le Realm par un `TestSafeSeeder`.

### P0 : Remise au vert et garde-fous (M)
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
   - supprimer `oneSafe/Environments/SettingsEnvironment.swift` (recréé en P7) ;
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
   - la politique de rollback et le levier `app-maintenance` (D34) ;
   - la compatibilité des archives ;
   - la règle « les Realms de test sont des instances des quatre configurations existantes » ;
   - l'exception de D43 (reset DEV seul à supprimer des fichiers).

   Corriger `tmp/KMP_MIGRATION_NOTES.md:31` et la KDoc de `RoomLocalDataSourceModule.ios.kt:125-128,199`. Mettre à jour `oneSafe6_iOS/CLAUDE.md`. Créer le PRD et les issues dans `.docs/ios-multi-safe/`.
7. ~~**Notion** : découper le ticket iOS « Multi coffre » en sous-tickets par phase.~~ **Abandonné** (Nicolas, 2026-09-29) : rien n'est fait dans Notion.
8. **Règle de logs** : aucun `safeId`, aucun nombre de coffres ni aucun ordre, que ce soit dans les logs KMP (Crashlytics) ou Swift. Remplacer le `print(error)` de `SignInView.swift:89`.

**Sortie** : gates verts, un premier test vert par cible, smoke test identique à `develop`. **Dépendances** : aucune.

### P1 : Durcissement mono-coffre, en PR indépendantes vers `develop` (M)
**Objectif** : corriger les bugs actuels que l'option A transformerait en pertes, et livrer tôt le re-stamp Bubbles.

**Gaps** : auth-corecrypto-unload-race, rev-background-key-wipe, ui-lockedwindow-outside-unlocked, data-global-settings-store (wipe), auth-bubbles-key-per-safe (lecture keychain), auth-background-autologin-safe (persistance), a-autologin-missing-keys, feat-bubbles-contact-datasource (mapping), feat-bubbles-sent-messages, feat-bubbles-app-queries-cascade (id `EnqueuedMessage`), a-enqueued-lazy-subscription, feat-bubbles-data-migration, data-migrated-safe-id, data-realm-schema-migrations (bubbles), a-safeid-stamp-blocks (bubbles), kmp-flow-bridge-cancellation, kmp-contract-tests, kmp-datasource-safeid-honoring (« oldest »), feat-bin-purge (`deleteItems`), feat-autofill-session-isolation, auth-autofill-extension-session, ui-autofill-extension, feat-saved-search-text, a-strict-db-names, a-autofill-update-only-writes, feat-kmp-reset-conversation-safeitemid (opt.).

**Tâches**
1. **`CoreCrypto.swift`** :
   - état protégé par un verrou ;
   - `wipeKeysNow()` synchrone, et `unload() async`, qui attend `beforeUnload` puis efface ;
   - `load` lève une erreur si des clés sont déjà présentes ;
   - `UseCase.logout` devient `async`.

   Nouveau `UseCase.withBackgroundAssertion(name:_:)` (`beginBackgroundTask`), dont **le handler d'expiration appelle `wipeKeysNow()`**. Il est utilisé par `setupAutoLockForBackground` et `SceneDelegate.willResignActive`/`didEnterBackground` (`AppState.swift:88-129`).
2. **Autolock** d'arrière-plan uniquement si `state.stateHaveToHandleAutolock`.
3. **Wipe de réinstallation** : déplacer `clearKeychainDataOnFirstInstallIfNeeded` et `clearKeychainLeftoversIfNeeded` (`oneSafeAppViewModel.swift:41-42`) dans `AppDelegate.didFinishLaunching`, **avant** `migrateFromKeychainToFilesIfNeeded` (`AppDelegate.swift:43-48`).
   - Nouvelle garde : `!isFirstInstallDone` **et** app group sans données (ni `configuration/mslt`/`ct`, ni fichier dans `db/`).
   - Si des clés obsolètes coexistent avec des données, on ne wipe jamais.
4. **Keychain et autologin** :
   - une lecture qui lève une erreur et distingue `errSecItemNotFound` (`KeychainManager.swift:31-33, 65-68`) ;
   - `retrieveBubblesMasterKey` ne régénère plus que si la clé est **absente** ;
   - `persistMasterKeys` et `activateBiometry` suppriment avant d'ajouter ;
   - retirer le `try?` de `AppState.swift:127` ;
   - **`loadPersistedMasterKeys` lève une erreur si l'un des trois items est absent**, et `autoLogin` échoue alors : effacement des items, LockedWindow maintenue, login affiché.
5. **Bubbles** :
   - `RContact.toAppModel` → `safeId: safeId` ;
   - **bubbles v3→4** : `indexed: true` sur `RContact.safeId` et `RSentMessage.safeId`, et un `migrationBlock` qui y écrit `StorageConstant.migratedSafeId` (minuscules) via `enumerateObjects` ;
   - `__getOldestSentMessage` renvoie l'`order` minimal ;
   - `EnqueuedMessageRepositoryImpl` :
     - `__save` fait `(getLastID ?? -1) + 1` ;
     - « le plus ancien » = `min(id)` ;
     - **l'abonnement Realm quitte `init`** et se fait paresseusement, au premier `__getOldestAsFlow`. Ainsi, la résolution Koin de `doInitKoin` n'ouvre plus aucun Realm sur le main thread.

     Pas de changement de comportement observable sur iOS, où aucun appel à `ProcessMessageQueueUseCase` n'existe ;
   - `stopObserving` vide les caches.
6. **Pont de Flow annulable** (`oneSafe6_KMP/shared/src/iosMain/.../di/`, à côté de `FlowWrapper.kt`), avec un test `iosTest`. Migrer les 6 producteurs.
7. **`deleteItems`** (`UseCase+SafeItem.swift:608-642`) : tout déchiffrer, supprimer les fichiers, puis Realm.
8. **AutoFill** : `await logout()` au début de chaque requête et avant `completeRequest`/`cancelRequest`. Réinitialiser `AutoFillSearchEnvironment`.
9. **`updateConsultedDate`** (`UseCase+Search.swift:128-135`) : une méthode de repository qui mute en place dans l'écriture, et qui ne fait rien si l'item manque. L'appel quitte le main thread (`ContentView.swift:170`).
10. **Noms de fichiers stricts, Realm par Realm** (`FileDirectoryManager.swift:229-298`, `RealmManager.swift:336-366`) :
    - « absent » et « illisible » sont distingués : un fichier de nom illisible lève une erreur, sans création ;
    - on retire les replis `"db"`, `"idb"`, `"srch"` et `"bbls"` ;
    - **nom absent** : on liste `db/` et on calcule les noms de base, sans `.lock`, `.note` ni `.management`. Si un nom de base n'est couvert par **aucun** des noms connus (`dbn`/`idbn`/`srch`/`bbls`), c'est un fichier Realm orphelin : on refuse de créer et on lève `storageOrphanRealmFile`. Sinon, on crée le nom **exclusivement** (`.withoutOverwriting`, puis relecture en cas de conflit) ;
    - la création **ne dépend jamais** de `mslt` ni de `ct`, pour qu'onboarding et récupération restent possibles, puisque `setupAuthentication` écrit `mslt` avant `loadDatabases` ;
    - un nom existant n'est jamais écrasé ;
    - **AutoFill ne crée jamais de nom.** Un Realm dont il n'a pas besoin est ignoré. Si `dbn` manque, il affiche « Ouvrez oneSafe ».

    Ce durcissement couvre les installs antérieures au Realm bubbles (`8dea6faf7`) ou au Realm search (`90b4f302d`) : leur nom manquant est créé comme aujourd'hui.
11. **`st`** : ne plus le persister (`SearchRepositoryImpl.swift:105-119`), et supprimer le fichier existant.
12. **Flag `isMultiSafeUIEnabled`** (`FeatureFlagRepository.swift`, qui existe mais est vide), local, avec un override DEV dans l'app group.
13. (Optionnel, avec l'équipe Android) `ResetConversationUseCase.kt:79` : `safeItemId = null`.

**Sortie** — tests :
- un `unload(A)` tardif n'efface pas B ;
- l'expiration de l'assertion efface les clés ;
- bloc bubbles sur une fixture (contacts déjà corrompus à leur propre id) ;
- « oldest » ;
- **deux `__save` consécutifs donnent deux lignes** ;
- aucune ouverture de Realm pendant `doInitKoin` ;
- correspondance des erreurs keychain ;
- **autologin sans items persistés : l'app reste verrouillée** ;
- wipe de réinstallation inactif si l'app group contient des données ;
- nom illisible → erreur, sans création ;
- `bbls` absent et aucun orphelin → création ;
- fichier orphelin → refus ;
- onboarding neuf, récupération, et kill entre l'écriture de `ct` et `loadDatabases` (`UseCase+Authentication.swift:95-104`) : tous passent ;
- `updateConsultedDate` sur un item supprimé → aucune ligne recréée.

Tests manuels : 50 allers-retours arrière-plan/premier plan, et suspension forcée. **Dépendances** : P0.

### P2 : Fondations de stockage de l'option A (L)
**Objectif** : schéma final, cycle de vie du stockage, holder, mécanisme de filtrage et repositories en place. L'app garde le même comportement avec un coffre.

**Gaps** : data-safe-table-preauth, auth-data-realm-preauth, data-safe-entity, auth-safe-crypto-record (modèle), kmp-safe-id-canonical-format, data-safe-repository-api, data-safe-settings-model, data-per-safe-settings-store (store), data-app-visit-per-safe (modèle), data-item-scoping (schéma), data-search-scoping (schéma), feat-search-index-per-safe (schéma), data-realm-schema-migrations, a-safeid-stamp-blocks, a-realm-lifecycle-split, a-safe-scope-mechanism (API), a-rsafe-freshness, a-in-list-perf, auth-session-current-safe (holder), ui-current-safe-id-single-source, data-config-files-per-safe (conception), feat-first-safe-migration-cross-cutting (tampons), rev-archive-cross-platform (D32).

**Tâches**
1. **Modèle** (`Modules/Model`, sans nouvelle dépendance, pour que `crashlytics_remove.patch` reste applicable) :
   - `SafeId` ;
   - `Safe` complet (§5.2), `SafeSettings` réduit, `GlobalSettings`, `AppVisit`, `CtaState` ;
   - `SafeSettings.defaults(safeId:now:)`, alignée sur `HardCodedDefaultSafeSettingsProvider`.
2. **Schéma** (`Modules/Storage/Model`) :
   - `RSafe` v6, `RSafeSettings` et `RAppVisit` en `EmbeddedObject`, `RMigrationState`, `RBackupRecord` (clé composite) ;
   - `RSafeItem.safeId` (indexé), `RIndexWordEntry.safeId` et `RSearchQuery.safeId` (indexés) ;
   - `dataRealmVersion = 6`, bloc `if old < 6 { enumerate RSafeItem → safeId = migratedSafeId }; if old == 5 { deleteData(forType: "RSafe") }` ;
   - `searchRealmVersion = 4`, avec un bloc de tampon pour les deux types ;
   - **règle de conception** : un bloc n'accède ni aux fichiers, ni au keychain, ni aux UserDefaults, ni à un autre Realm. Il n'écrit que la constante (`RSafe #1` n'existe pas encore).
3. **Cycle de vie** (`RealmManager.swift`) :
   - `openDataDatabaseIfNeeded() async` et `openSessionDatabasesIfNeeded(_:) async`, sous verrou, idempotents, configurations construites une seule fois ;
   - warm-up hors du main thread (`performMigration` sur chaque fichier comme tout premier accès du processus, `RLMRealm.mm:966-969`), puis publication de la configuration dans la table que lit `getRealm` ;
   - publisher `databasesState` (fermé, en ouverture, ouvert, échec) ;
   - classement de chaque type (`UnscopedRealmObject` / `SafeOwnedObject` / `SafeOwnedChildObject`) ;
   - `getRealm` lève `storageSafeNotLoaded` pour un type propre à un coffre en `.current` sans session ;
   - `refresh()` avant les lectures de la table `RSafe` hors run loop.

   **Dans cette phase, les nouvelles fonctions d'ouverture ne sont appelées que depuis `loadDatabases`** (c'est-à-dire après authentification, comme aujourd'hui). `isLoaded` et les gardes `isLoaded.value` gardent leur sens actuel jusqu'à la bascule #48 (P6), qui ouvre le Realm data au lancement et remplace `isLoaded` dans la même PR.
4. **`CurrentSafeHolder`** (Storage) : décrit au §5.3. `SafeRepositoryImpl` l'expose à la place de son `@Published`.
5. **API de filtrage** : `SafeScope`, `scopedResults`, les variantes filtrées de toutes les méthodes avec `scope` **obligatoire**, `save` qui renseigne `safeId` sur les types directs à partir du holder. Les surcharges non filtrées **ne sont pas encore contraintes** : c'est P4.
6. **Repositories** (`Modules/Protocols` + `Modules/Repositories`) :
   - `SafeRepository`, chaque opération en une écriture : `getAllSafesByOpeningOrder`, `getSafe`, `hasSafe`, `observeSafes`, `insertSafe` (décalage puis insertion en 0), `deleteSafeRow` (suppression puis compactage), `setLastOpened`, `updateCrypto`, `setVersion`, `setBiometryOwner(id?)`, `setPendingDeletion` ;
   - `SafeSettingsRepository` (n'importe quel `safeId`, publishers), `AppVisitRepository`, `GlobalSettingsRepository`, `BackupRecordRepository`, `MigrationStateRepository`.
7. **Pont provisoire** (retiré en P5), pour qu'un coffre unique fonctionne en `.current` dès P2 :
   - `finishAuthentication`, **`autoLogin`** et **`setupAuthentication`** chargent le holder avec `migratedSafeId` avant les clés ;
   - **`logout`** vide le holder (`holder.clear()`), puisque `load` refuse un double chargement.
8. **Spikes** (résultats consignés dans l'ADR) :
   - `\R.safeId` via une exigence de protocole dans une `Query` Realm ;
   - performance des `IN` sur 5 000 items / 25 000 champs ;
   - durée et mémoire de `performMigration` search sur 50 000 `RIndexWordEntry`, dans AutoFill (D44) ;
   - `@_spi` entre frameworks du projet (optionnel).
9. **Façade figée** (dans l'ADR) : signatures de `UseCase+Session`, `+SafeLifecycle`, `+Settings`, `+GlobalSettings` et `+Migration`, pour la piste UI.

**Sortie** — tests (`oneSafeTests`, Realm en dossier temporaire) :
- migrations 4→6 et 5→6, avec toutes les lignes estampillées, le même nombre de lignes et les brouillons `RSafe` supprimés ;
- search 3→4 ;
- rouvrir un fichier migré ne change rien ; un build plus ancien refuse un fichier v6 ;
- une configuration n'est visible par `getRealm` qu'après le warm-up ;
- invariants d'`openingOrder` ; propriétaire unique ; double `load` refusé ; `lastSafeId` conservé ;
- verrouillage puis autologin, onboarding et deuxième login avec le pont ;
- `getRealm` lève une erreur sans session pour un type propre à un coffre et répond pour `RSafe` ;
- aller-retour `SafeId` ↔ `KotlinUuid` en minuscules ;
- valeurs par défaut conformes à l'ADR.

L'app ne change pas de comportement. **Dépendances** : P0, et P1.5 (bubbles v4).

### P3 : Migration des installs existantes (L, cœur du risque)
**Objectif** : chaque install obtient **exactement un** `RSafe` complet. La migration est sans clé, idempotente, résiste aux crashs et ne supprime aucune source legacy. Un échec laisse un état explicite.

**Gaps** : data-legacy-migration, auth-legacy-crypto-migration, data-per-safe-migration-version, feat-bubbles-message-order-migration, feat-bubbles-master-key-per-safe (V0→V1), data-backup-ownership (attribution), data-app-visit-per-safe (flags legacy), data-config-files-per-safe (lecture), auth-app-state-zero-safe-recovery, rev-migration-pending-state, rev-recovery-gate, rev-icloud-main-thread, rev-migration-process-gate, feat-autofill-signin-and-migration, a-deletedatabase-open-files, a-plus-reset-in-place, feat-debug-tools (reset Plus), data-test-harness (fixtures).

**Tâches**
1. **`Modules/UseCases/UseCase+Migration.swift`**. Ordre dans `didFinishLaunching` (actif à partir de la bascule #48) :
   1. wipe de réinstallation (P1.3) ;
   2. `clearKeychainLeftoversIfNeeded` ;
   3. `migrateFromKeychainToFilesIfNeeded` ;
   4. **`doInitKoin`, synchrone, à sa place actuelle**, avant toute attente. Il n'ouvre plus aucun Realm (P1.5), et `OneSafeAppViewModel` peut résoudre ses use cases KMP au premier rendu (`oneSafeAppViewModel.swift:25-26`, `oneSafeApp.swift:26`) ;
   5. puis, dans une `Task`, hors du main thread : `openDataDatabaseIfNeeded` (warm-up du Realm data), B1, puis B2 ;
   6. fin de la `Task` : `AppState.recalculateState()` sur le main actor ;
   7. après le lancement, en arrière-plan : l'attribution des sauvegardes.

   `AppState` **démarre en `.bootstrapping` sans lecture Realm dans son `init`** : `getInactivityAutolockOption()` passe dans `recalculateState()` (`AppState.swift:59-62`). L'écran `.bootstrapping` affiche « Réessayer » en cas d'échec, sans sign-in ni « + ».
2. **B1** (tout processus, sans clé, **Realm data seulement**). Il lit en brut `mslt`, `sislt`, `ct`, les options `iao`/`bcaao`/`cpo`/`pvi`/`plo` et **`lpvt` brut** (pas via `FileDirectoryManager.swift:61-69`), plus `isBiometryActivated()` sans UI.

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
     - trouvée mais **indéchiffrable** : dans l'app, régénération (comportement actuel, `UseCase+Authentication.swift:137-144`), avec un log sans id ; dans AutoFill, échec du login avec « Ouvrez oneSafe » ;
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
   - `bmk` absente ; `bmk` indéchiffrable (app puis AutoFill) ;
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

**Sortie** : fixtures vertes, puis mise à jour depuis l'App Store (items, fichiers, icônes, contacts, Face ID, sauvegardes locales et iCloud, autolock non par défaut) : `RSafe` inspecté, pas de blocage du main thread. **Dépendances** : P1, P2.

### P4 : Cloisonnement des accès Realm (L), en parallèle de P3
**Objectif** : chacun des 157 appels a un périmètre explicite, et plus rien ne lit, n'écrit ni ne supprime la ligne d'un autre coffre.

**Gaps** : a-safe-scope-mechanism (application), a-pk-ownership-guard, data-item-scoping, data-search-scoping, feat-search-index-per-safe, feat-recent-searches-per-safe, data-bubbles-scoping, feat-bubbles-contact-datasource, feat-bubbles-sent-messages, feat-bubbles-app-queries-cascade, ios-bubbles-bulk-apis-unscoped, kmp-datasource-safeid-honoring, data-import-staging-integrity (garde), feat-backup-export-current-safe (requêtes), feat-items-lists-scoping (requêtes), feat-bin-purge, feat-sorting-positions (positions), feat-duplicate-discovery, feat-autofill-data-scoping (requêtes), data-cross-safe-operations-audit, a-in-memory-caches-reset, a-contact-delete-cascade, a-autofill-update-only-writes.

**Tâches** (une PR par repository ; le décompte vient de l'inventaire vérifié)
1. **`SafeItemRepositoryImpl.swift`** (53 appels : 25 filtrés, 12 via le parent, 12 par clé primaire, 3 wipes, 1 transverse) :
   - filtrer toutes les lectures, tous les publishers et tous les compteurs ;
   - réécrire `getFields(for itemsIds:)` (l.194), qui charge aujourd'hui **tous** les champs, en `itemId IN` sur le coffre ;
   - publisher par clé primaire d'un champ (l.228-230) : vérification du parent (§5.4.3) ;
   - `deleteAllItems` devient `deleteAllItems(scope:)` ;
   - `getAllFields` (l.186) devient `getAllFieldIdsAllSafes()`, **et `getAllItems` gagne `getAllItemIdsAllSafes()`**, tous deux pour `regenerateItemsIds` (`UseCase+SafeItem.swift:654-655`).
2. **`SearchRepositoryImpl.swift`** (13 appels) :
   - `updateLastSearchQueries` remplace les recherches récentes du coffre seulement et garde les N plus récentes (`RecentSearchDao.kt:30-52`) ;
   - `deleteAll` devient par coffre ;
   - le cache d'index (l.21-26) est réinitialisé au changement de coffre.
3. **`ContactRepositoryImpl.swift`** (25 appels) :
   - les 5 flows KMP honorent leur `safeId` (`.safe(param)`) ;
   - `__getContactInSafe` vérifie le coffre ;
   - `startObserving` est filtré ;
   - `stopObserving` vide `contacts` et annule les sinks.
4. **`SafeMessageRepositoryImpl.swift`** (14 appels) : type enfant, cache en `switchToLatest` sur les ids de contact du coffre.

   **`ConversationRepositoryImpl`**, **`HandShakeDataRepositoryImpl`**, **`ContactKeyRepositoryImpl`** et **`SentMessageRepositoryImpl`** : gardes par clé primaire, wipes par coffre, et `__getOldestSentMessage` en `.safe(param)` avec tri croissant.
5. **Cascade à la suppression d'un contact** (`UseCase+Bubbles.swift:29-32`) : messages, handshake, messages envoyés, clé locale, conversation. `deleteAllBubblesData(scope:)` (l.91-98).
6. **Garde d'appartenance dans `save`** et **gardes par clé primaire** (§5.4 points 3 et 4, D40). Nouvelles erreurs `AppError.storageCrossSafeWrite` et `storageSafeNotLoaded`.
7. **Contrainte `UnscopedRealmObject`** sur les surcharges sans `scope`. Restent sur l'API non filtrée :
   - les 10 appels globaux (`EnqueuedMessage` ×6, `DoubleRatchetKey` ×3, `SafeRepository` ×1) ;
   - les 22 appels de la zone de transit ;
   - les 4 appels de cycle de vie (`DatabaseRepositoryImpl` ×3, `BubblesSafeRepositoryImpl` ×1), qui sont réécrits dans #48.

   `getLastID` est réservé aux types globaux.
8. **Écritures inter-processus** : tous les chemins lecture-modification-écriture accessibles depuis AutoFill ou les messages Bubbles entrants passent par « lecture dans l'écriture ».
9. **Positions de tri, corbeille et Discover** :
   - positions (`UseCase+Indexing.swift:102-193`, `UseCase+SafeItem.swift:451-468,587`) calculées sur le coffre courant ;
   - la purge de la corbeille reste par coffre, à chaque login. C'est une divergence voulue : il faut déchiffrer `encKind` pour supprimer les fichiers ;
   - `UseCase.createSafe(index:)` (`UseCase+Discovery.swift:51`) est renommé `createDiscoveryFolder(index:)`.

**Sortie** : le build compile, avec la contrainte active. Suite XCTest d'isolation avec 2 coffres cachés insérés, par repository :
- aucune lecture étrangère ;
- une écriture croisée lève une erreur ;
- une suppression ne touche pas l'autre coffre ;
- la recherche ne lève plus d'erreur avec 2 coffres ;
- les publishers n'émettent plus après un changement de coffre, y compris par clé primaire d'enfant ;
- les caches sont vides après `closeSession`.

Performance mesurée sur la fixture du spike. **Dépendances** : P2.

### P5 : Session et authentification sur `RSafe` (L)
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
     6. purger la zone de transit d'import ;
     7. effacer la crypto en attente ;
     8. **garder les Realms ouverts**.
   - `observeIsSafeReady` remplace `isAppAuthenticated`/`observeIsAppAuthenticated` (`UseCase+Authentication.swift:15-17, 48-50`) pour la vingtaine d'environnements. Ceux-ci redémarrent à chaque changement d'id, pas seulement lors d'un passage de false à true.
   - Le pont provisoire de P2.7 est retiré dans #48.
2. **Login par mot de passe** (`authenticate(password:) async`, hors du main actor) :
   - on parcourt `RSafe` par `openingOrder`, sans `pendingDeletion` ni crypto corrompue (D17) ;
   - pour chaque coffre, **une seule** dérivation avec son `masterSalt`, puis le déchiffrement de son `cryptoToken`, et l'effacement des clés qui ne correspondent pas ;
   - aucun coffre ne correspond : erreur de domaine unique ;
   - un coffre correspond : `lastPasswordVerificationDate`, clé de recherche (son `searchIndexSalt`), puis `openSession`, qui déballe **sa** `bmk` ou fait V0→V1.

   On supprime la double dérivation actuelle (`authenticate` + `areCredentialsValid`, l.52-65).
3. **`SignInViewModel`** (`Features/SignInFeature`, partagé avec AutoFill) :
   - traitement `async` avec loader ;
   - **toutes** les erreurs donnent `Strings.SignInScreen.Form.Password.error` ;
   - champ vidé ;
   - bouton biométrique lié à `hasBiometricSafe()` ;
   - prompt automatique selon D8.
4. **Biométrie à propriétaire unique** (`UseCase+Biometry`, `CryptoRepositoryImpl`) :
   - activation : suppression puis ajout, puis `setBiometryOwner` ; si l'écriture échoue, on supprime l'item ;
   - désactivation réservée au propriétaire ;
   - **login biométrique** : lecture de `mk`/`smk`, **vérification contre le `cryptoToken` du propriétaire** puis, à défaut, de tous les coffres (réparation du propriétaire). Si aucun ne correspond, on supprime `mk`/`smk` et le propriétaire et on retombe sur le mot de passe. Pas de `lpvt` ;
   - `clearKeychainLeftoversIfNeeded` (`UseCase+Crypto.swift:16-20`), `appRepository.clearKeychain` et le reset de récupération **effacent aussi le propriétaire** et rafraîchissent le publisher ;
   - appelants à brancher : `SecurityOptionViewModel`, `HomeViewModel:226`, `HomeView:873`, `WarningsEnvironment:85`, `SettingsViewModel:25`, `UseCase+PasswordVerification:16`, `UseCase+Crypto:125`.
5. **Autologin** (`UseCase+Crypto.swift:60-75`) :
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
   - la constante part dans `StorageConstant`.
7. **`CryptoRepositoryImpl`** : les sels, le token et la `bmk` sont lus dans le `RSafe` courant. Les accesseurs vers les fichiers ne restent qu'en lecture dans `UseCase+Migration`.
8. *(La bascule est déplacée en P6.8.)*
9. **AutoFill** : session 100 % Swift, sans passer par Koin.

**Sortie** — tests :
- ordre de la boucle, aucune correspondance, clés non retenues effacées ;
- propriétaire et auto-réparation, clé biométrique périmée ;
- prompt automatique ;
- « verrouiller puis login » rapide qui garde les nouvelles clés ;
- autologin sur un coffre supprimé, ou sans items persistés ;
- V0→V1 par le chemin biométrique et par AutoFill ;
- le flow Bubbles émet `nil` puis le nouvel id ;
- aucun sink qui s'accumule sur 20 cycles.

**Dépendances** : P1 (la correction `CoreCrypto` doit précéder le passage du login en async), P3, P4.

### P6 : Cycle de vie crypto, bascule et jalon E2E DEV (L)
**Gaps** : data-safe-creation-persistence, ui-onboarding-first-safe, ui-appstate-routing, auth-app-state-zero-safe-recovery, data-recovery-and-global-wipes, rev-recovery-gate (routage), auth-inapp-reauth-current-safe, ui-in-app-reauth-current-safe, auth-change-password-gating-biometry, data-change-password-atomicity, auth-change-password-per-safe, feat-change-password-cross-safe, a-legacy-stale, auth-archive-crypto-per-safe, auth-safe-crypto-record (retrait), auth-new-safe-creation (backend), auth-data-realm-preauth, a-realm-lifecycle-split (activation), feat-debug-tools (outil DEV).

**Tâches**
1. **`UseCase+SafeLifecycle.createSafe(password:activateBiometry:)`** :
   - refus si `bootstrapVersion < 1` ;
   - unicité contre tous les coffres ;
   - sels, token et `bmk` enveloppée ;
   - **une écriture dans le Realm data déjà ouvert** : décalage de l'ordre, insertion en 0, réglages par défaut avec la date de vérification à maintenant et `userDefaultsImported = true`, `AppVisit()`, déplacement du propriétaire biométrique si demandé ;
   - **pas d'ouverture** de session, ni de Realms de session.

   `OnboardingCongratulationViewModel` (l.32) l'utilise. `setupAuthentication` disparaît (`UseCase+Authentication.swift:81-108`). En cas d'échec, une alerte s'affiche et `onOnBoardingSuccess` n'est pas appelé.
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
3. **Ré-authentification** :
   - `verifyCurrentSafePassword` : dérivation avec le `masterSalt` courant, comparaison en temps constant, sans effet de bord ;
   - `verifyCurrentSafeBiometry()` ;
   - suppression de `SettingsViewModel.authenticateWithBiometry` (`SettingsViewModel.swift:46-48`) ;
   - migration de `PasswordAuthenticationViewModel`, `ExportAuthenticationViewModel`, `PasswordVerificationViewModel` et `PasswordCreationViewModel`.
4. **Changement de mot de passe** (`UseCase+Crypto.swift:85-144`), sous `withBackgroundAssertion` :
   1. unicité contre les autres coffres, puis dérivations ;
   2. ré-encryption **des clés du coffre courant uniquement**, hors écriture ;
   3. **une écriture du Realm data**, qui vérifie que le `cryptoToken` et l'ensemble des ids de clés n'ont pas changé, puis écrit sels, token, `bmk` ré-enveloppée, date de vérification, `searchIndexNeedsRebuild = true`, les clés et, pour le #1, **`legacyStale = true`** ;
   4. suppression de `mslt`, `sislt` et `ct` après le commit (D46) ;
   5. chargement immédiat des nouvelles clés ;
   6. une écriture search qui ré-encrypte les entrées et les recherches du coffre ;
   7. drapeau remis à false ;
   8. si le coffre est propriétaire, ré-enregistrement de `mk`/`smk` (suppression puis ajout).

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
   - le retrait du pont P2.7.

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

### P7 : Réglages par coffre, AppState et AutoFill, puis **Release A** (L)
**Gaps** : ui-settings-environment, data-per-safe-settings-store (bascule), data-app-visit-per-safe (bascule), kmp-koin-bootstrap-settings, kmp-datasource-safeid-honoring (délai de renvoi), auth-autolock-settings-per-safe, ui-appstate-per-safe-behaviours, auth-password-verification-per-safe, feat-clipboard-per-safe, ui-home-sort-display-per-safe, feat-sorting-positions (options), feat-backup-settings-per-safe, feat-backup-ownership-storage (écriture des enregistrements), data-backup-ownership (écriture), feat-bubbles-settings-per-safe, auth-autofill-extension-session, feat-autofill-session-isolation, feat-autofill-signin-and-migration, ui-autofill-extension, ui-home-lock-action, ui-strings-loco (R-A), crashlytics-patch-maintenance (R-A), rev-archive-cross-platform (smoke).

**Tâches**
1. **Activer B2.** Les fonctions `UseCase` de réglages gardent leurs noms et lisent le `RSafe` courant ou `GlobalSettingsRepository` (D13). La première écriture de réglage sur #1 pose `legacyStale` (D46). La migration se fait écran par écran : AppState/oneSafeApp, sécurité, personnalisation, sauvegardes/avertissements, Bubbles/Home, UseCases.
2. **`MessagingSettingsRepository`** : implémentation Swift qui lit le `safeId` reçu. `AppDelegate` l'injecte, et `KoinHelper` ne change pas.
3. **`SettingsEnvironment`** (`ObservableObject`, `@Published private(set)`, `switchToLatest` sur l'id), injecté à la racine de `oneSafeApp`.
4. **`AppState`** :
   - minuteur d'inactivité relancé à chaque ouverture de session ;
   - proximité activée et désactivée par la session (D41) ;
   - haptique et compteur du snackbar globaux.
5. **Réglages de session** :
   - **rappel de vérification** : `pvi` et date du coffre, conditionné par le propriétaire biométrique, remis à zéro par `closeSession` ;
   - **presse-papier** : l'option est lue au moment de la copie, et `MessageView.swift:122` passe par `UseCase.copy` ;
   - **tri et affichage** par coffre, avec un nouveau tri dans `RootItemsEnvironment` à chaque changement de coffre.
6. **Sauvegardes** :
   - réglages et dates par coffre ;
   - `hasContent` = items **ou** contacts du coffre ;
   - flags Bubbles par coffre ;
   - **`storeAutoBackup` écrit un `RBackupRecord` par emplacement réellement écrit** (`UseCase+Archive.swift:185-203`) avec le `safeId` capturé au début de la sauvegarde. L'élagage reste celui d'aujourd'hui en R-A, puis passe aux enregistrements en 8E.
7. **AutoFill** (`CredentialProviderViewController`, `AutoFillSearchEnvironment`) :
   - `closeSession` au début et à la fin de chaque requête ;
   - boucle de login de P5 ;
   - recherche liée à `observeIsSafeReady` ;
   - mise à jour d'`openingOrder` et de la date de vérification ;
   - écran « aucun coffre » ;
   - relecture de son `RSafe` par clé primaire avant `completeRequest` (existe, n'est pas en `pendingDeletion`, même `cryptoToken`), sinon verrouillage.
8. **Home > Autres > « Verrouiller »** (`HomeView.othersSection`, l.794-898).
9. **Loco R-A** : textes de `.bootstrapping` et « Réessayer », AutoFill « Ouvrez oneSafe », AutoFill « aucun coffre ». Traduction dans les 14 `.lproj`, puis `CopyUsedStringsKeys` et SwiftGen.
10. **Patch Crashlytics** : régénérer (`scripts/createCrashlyticsRevertPatch.sh`), puis `git apply --check`, puis un build `REMOVE_CRASHLYTICS=true`.

**Sortie Release A** :
- régression complète avec un coffre ;
- mise à jour depuis l'App Store, y compris des sauvegardes iCloud non téléchargées et une install antérieure au Realm bubbles ;
- AutoFill avant et après la première ouverture de l'app ;
- `.bootstrapping` provoqué en DEV, puis « Réessayer » ;
- réglages relus après verrouillage et redémarrage ;
- nouvelle sauvegarde R-A enregistrée dans `RBackupRecord` (local et iCloud) ;
- suspension sans clé en mémoire ;
- archives iOS R-A ↔ Android ;
- 14 langues ;
- patch Crashlytics vérifié ;
- checklist §9.1 relue ;
- TestFlight long.

Livraison avec `multiSafeUI` désactivé et le menu DEV masqué. **Dépendances** : P6.

### P8 : Isolation fonctionnelle pour N coffres (XL, derrière `multiSafeUI`)
**Objectif** : cloisonner tout ce qui n'est pas une requête Realm. C'est obligatoire avant qu'un 2ᵉ coffre existe en production. Les sous-flux sont indépendants.

**Gaps** : auth-switch-cleanup, ui-lockedwindow-safe-switch, feat-bubbles-incoming-links, feat-bubbles-sent-messages (purge), feat-saved-search-text (restauration en mémoire), feat-drafts-per-safe, data-spotlight-scoping, feat-spotlight-per-safe, ui-deeplinks-spotlight-cross-safe, data-backup-ownership, feat-backup-ownership-storage, feat-backup-export-current-safe, feat-backup-trigger-lifecycle, feat-backup-locked-safes (documenté), data-import-staging-integrity, feat-import-scope-current-safe, feat-import-bubbles, rev-archive-cross-platform, data-file-icon-ownership (chemins), data-thumbnails-cache, feat-thumbnails-files-cleanup, feat-share-extension, feat-autofill-data-scoping, feat-autofill-credential-identity-store, feat-items-lists-scoping (environnements), data-cross-safe-operations-audit (final).

- **8A, changement de coffre.** Nouveau hook `LockedWindowDelegate.prepareReveal()`, appelé **avant** `hide()`, car `LockedWindow.hide()` met `isHidden` à true puis appelle `windowDidHide` (l.42-46), trop tard. Il est appelé dans `LockCoordinator.onUnlock` et `performAutoLogin`.
  - Si l'id mémorisé diffère de `currentSafeId` : `sessionId` incrémenté (`.id(sessionId)` sur `HomeCoordinator`), réinitialisation de `BubblesNavigationModel`, fermeture des sheets, `ItemsHeadersCache` vidé.
  - Même coffre : comportement actuel.
- **8B, Bubbles.**
  - Liens et archives (`oneSafeAppViewModel.handleBubblesLink:123-147`, `HomePathBar:58-61`, `HomePathToolbar:61-63`) conditionnés par `observeIsSafeReady`, avec une erreur générique.
  - `getBubblesDataForExport` limité au coffre courant.
  - Purge des messages envoyés après l'ouverture de session, avec le TTL du coffre.
- **8C, brouillons et état transitoire.**
  - `csid`, `bimd` et `filesAutolock` sont effacés au lancement, et à l'ouverture d'un coffre différent de `lastSafeId`.
  - Le brouillon est supprimé même si le déchiffrement échoue (`UseCase+Draft.swift:25-31`).
  - Le texte de recherche est restauré en mémoire seulement, et seulement pour le même coffre.
  - Le dossier temporaire de lecture en clair est vidé à la fermeture de session.
- **8D, Spotlight** (`UseCase+Indexing.swift:17-18, 212-277`) :
  - `domainIdentifier` inchangé (l.251) ;
  - `clearSpotlightIndex` (l.17-18) et `deleteAllSpotlightIndex` (l.271-273) deviennent `deleteSpotlightIndex(scope:)`, qui lit les ids d'items du coffre (`getAllItemIds(scope:)`) et appelle `deleteSearchableItems(withIdentifiers:)` ;
  - réindexation du seul coffre chargé ;
  - réglage par coffre ; sa désactivation supprime les ids du coffre ;
  - tap vers un item absent du coffre chargé sans effet ;
  - **aucune étape d'exécuteur Spotlight**.
- **8E, sauvegardes et import.**
  - `RBackupRecord` pour la liste (`ArchiveRepositoryImpl.swift:355-362`), l'élagage et « restaurer la dernière » (`UseCase+Archive.swift:213, 784-806`), dossiers l.441-460 et nom de fichier l.488-492, avec un suffixe aléatoire et sans jamais élaguer un fichier non attribué.
  - Fichiers non attribués visibles selon D20.
  - Exécution liée au `safeId` capturé, abandonnée si la session change.
  - Import :
    - coffre cible capturé à l'analyse, finalisation refusée s'il a changé ;
    - **ids toujours régénérés** (on retire `needRegenerateIds: false`, l.132) ;
    - *Replace* limité au coffre courant (l.124-126) ;
    - Bubbles : wipe limité au coffre courant, remappage contact → conversation / handshake / clé locale / message avec contrôle de collision sur tous les coffres, `RContactImport.safeId` ignoré.
  - Corriger `newFieldId` → `newFileId` (`UseCase+SafeItem.swift:775`).
  - Tests croisés D32.
- **8F, fichiers et caches.** Plus aucun appel à `deleteAllIcons`/`deleteAllFileDataFromStorage`/`Thumbnails.deleteAll` en dehors du reset. Purge des vignettes par `fileId`. `removeAll` du `DataCache` Nuke (`ItemIcon.swift:96-101`) à la suppression d'un coffre.
- **8G, extensions.** AutoFill : aucune identité QuickType. Share : l'inbox est traitée sur `observeIsSafeReady`, après la réinitialisation de Home.
- **8H, audit.** Grep final des opérations globales. La checklist `…AllSafes` devient obligatoire.

**Sortie** : suite d'isolation avec 2 coffres cachés, fonctionnalité par fonctionnalité :
- l'export ne contient que le coffre courant ;
- l'import dans B, en ajout et en *Replace*, laisse A intact, y compris avec la même archive importée dans A puis dans B ;
- le Spotlight de A reste en place quand on travaille dans B, et désactiver Spotlight dans B ne touche pas A ;
- la sauvegarde de B n'élague aucune sauvegarde de A ;
- changement de coffre via la LockedWindow sans aucune image de A visible ;
- archives croisées ;
- recette AutoFill avec 2 coffres.

**Dépendances** : R-A (P7).

### P9 : Créer un coffre supplémentaire (L, derrière `multiSafeUI`)
**Gaps** : auth-new-safe-creation, ui-multisafe-coordinator, ui-multisafe-presentation-screen, ui-multisafe-password-creation, ui-multisafe-password-confirmation, ui-multisafe-biometry-step, ui-multisafe-congratulation, ui-signin-new-safe-entry, ui-new-safe-first-open, ui-change-password-multi-safe.

**Tâches**
- **Backend** :
  - `prepareNewSafe(password:) async` : unicité contre tous les coffres ; `PendingSafeCrypto` effacé à l'annulation et à `closeSession` ;
  - `finishNewSafeCreation(biometry:)` : attribution des sauvegardes au #1 relancée si besoin (D20), puis `createSafe` sous assertion d'arrière-plan ;
  - si le flux a démarré déverrouillé, `closeSession` à la fin ;
  - kill-switch optionnel `multiSafeCreationDisabled` (D34), s'il est retenu.
- **`oneSafe/Coordinators/MultiSafe/MultiSafeOnboardingCoordinator.swift`** :
  - `ObservableObject` et `NavigationStack(path:)` ;
  - étape biométrie seulement si le matériel existe ;
  - après persistance, chemin `[.congratulation]`, retour masqué, `interactiveDismissDisabled` ;
  - fermeture si `observeIsSafeReady` passe à false ;
  - mot de passe effacé.
- **Présentation** : copier `oneSafe6_Android/app/common-ui/src/main/res/raw/multisafe.json` dans les 3 targets. Lottie `.autoReverse`, image fixe sous Reduce Motion.
- **Écrans** :
  - **mot de passe** : modes `.multiSafe` pour `PasswordCreationView` (unicité asynchrone, message unique) et `PasswordConfirmationView` ;
  - **biométrie** : `Strings.MultiSafe.FastIdScreen.*` et ordre des boutons selon D24. Une annulation ne désactive jamais la biométrie existante (écart assumé avec Android) ;
  - **Félicitations** : persiste à l'apparition, « réessayer » en cas d'échec. Depuis Réglages, `closeSession` puis `.locked(shouldShowBiometry: false)`.
- **Point d'entrée** : `SignInView(onCreateNewSafe:)` avec un `IconButton(.add)`, passé `nil` pour AutoFill et `LockCoordinator`.
- **Première ouverture** : flags du coffre, conseil de sauvegarde à partir de `createdAt`, et **carte « Importer une sauvegarde »** dans le Home vide du nouveau coffre.
- **Changement de mot de passe** : message d'unicité unique, traitement asynchrone avec progression.

**Sortie** : équivalent de `CreateSafeLoginNavigationTest` :
- mot de passe en double refusé à la création et au changement ;
- biométrie déplacée de A vers B ;
- nouveau coffre sans réglages legacy (Spotlight désactivé) ;
- kill pendant la finalisation, sans demi-coffre.

**Dépendances** : P6 (backend), P8 avant l'ouverture du flag. Les écrans avancent dès P2, sur des fakes.

### P10 : Réglages scindés et entrée « Créer un coffre » (M)
**Gaps** : ui-settings-tabs, ui-settings-new-safe-entry, ui-settings-independent-safes-card, ui-settings-per-safe-copy-and-biometry-toggle.
- **Onglets** « Ce coffre » / *App wide* (`TabBar` du DesignSystem, avec le trait `.isSelected` ajouté dans le composant).
- **Répartition** :
  - **« Ce coffre »** : sécurité (autolock, presse-papier, vérification, proximité, biométrie), sauvegardes, Bubbles, affichage, Spotlight, carte « Coffres indépendants » et « Supprimer ce coffre » ;
  - ***App wide*** : « Créer un coffre », icône, AutoFill, **haptique** (sortie de `CustomizationView.swift:68-70`), **autorisation de sauvegarde iCloud du file system** (sortie de `SecurityOptionsView.swift:120`), À propos, Verrouiller et DEV.
- **Footer biométrique** toujours affiché. Toggle lié au propriétaire.

**Sortie** : un réglage de l'onglet « Ce coffre » modifié dans A n'apparaît pas dans B, et un réglage *App wide* s'applique aux deux. **Dépendances** : P7, P9.

### P11 : Supprimer un coffre (L)
**Gaps** : data-delete-safe-cascade, auth-delete-safe-crypto, feat-delete-safe-feature-cleanup, ui-settings-delete-safe, data-file-icon-ownership (suppression), feat-thumbnails-files-cleanup, data-thumbnails-cache, a-orphan-sweep.

**Tâches**
1. **`UseCase.deleteSafe(safeId:)`** sous `withBackgroundAssertion`. Chaque étape est idempotente :
   0. une écriture : `pendingDeletion = true`, `pendingDeletionFileIds` (déchiffrés, le coffre étant ouvert : D35), `isBiometryOwner = false`, et ajout du `safeId` à `RMigrationState.deletedSafeIds` (D45) ;
   1. `closeSession` s'il s'agit du coffre courant, et nettoyage des brouillons et de la zone d'import ;
   2. suppression de `mk`/`smk` si le coffre était propriétaire ; effacement des items d'autologin si `lastSafeId` le désigne ;
   3. Spotlight : suppression par les ids d'items du coffre. Ils existent encore jusqu'à l'étape 9, qui est atomique, donc aucun journal supplémentaire n'est nécessaire ;
   4. sauvegardes attribuées (D20) : fichier local puis enregistrement ; fichier iCloud via `NSFileCoordinator`, hors du main thread, placeholder `.icloud` compris, puis enregistrement. Un échec iCloud n'arrête pas la suppression : l'enregistrement reste et la reprise s'en charge ;
   5. fichiers du journal et leurs vignettes ;
   6. icônes via `RSafeItem.iconId`, puis `removeAll` du cache Nuke ;
   7. Realm search : une écriture qui supprime les lignes du coffre ;
   8. Realm bubbles : une écriture qui supprime les enfants des contacts du coffre, les messages envoyés, puis `RContact`. `REnqueuedMessage` et `REncDoubleRatchetKey` restent : ils sont globaux, comme sur Android ;
   9. Realm data : une écriture qui supprime champs, clés, items et les `RBackupRecord` sans fichier restant, puis `RSafe` (ses objets embarqués partent avec lui), puis compacte `openingOrder`.

   La reprise des `pendingDeletion` se fait au lancement de l'app, après `.bootstrapping`, en ouvrant au besoin les Realms de session hors du main thread. Jamais dans AutoFill.
2. **Nettoyage des orphelins sans clé**, dans l'app, hors du main thread, après la reprise et avant toute ouverture de session du lancement. Il n'agit que si `bootstrapVersion ≥ 1` :
   - lignes dont le `safeId` figure dans `RMigrationState.deletedSafeIds` et n'a plus de `RSafe` ; l'id est retiré de la liste quand plus rien ne le référence (enregistrements de sauvegarde compris) ;
   - **jamais** « tout `safeId` sans `RSafe` », et jamais `migratedSafeId` tant que `legacyPurgeVersion < 1` ;
   - enfants Bubbles sans contact (reste du bug `deleteContact` antérieur à P4) ;
   - icônes que plus aucun item ne référence, après un délai de grâce ;
   - `mk` présent sans propriétaire.

   Les fichiers de `filesStorage` sans référence sont journalisés, jamais supprimés.
3. **UI** : ligne destructive, `accountDeletion.alert.*`, loader bloquant, puis `.locked`. Après le dernier coffre, arrivée sur le sign-in avec « + » (D18).

**Sortie** : équivalent de `DeleteSafeUseCaseTest` et `DeleteSafeNavigationTest` :
- supprimer B laisse A intact ;
- kill à chaque étape, puis reprise ;
- le nettoyage ne touche pas une fixture #1133 (données sans `RSafe`) ;
- AutoFill ouvert sur B pendant la suppression : il verrouille, sans rien ressusciter ;
- sauvegarde iCloud de B supprimée, y compris en placeholder ;
- dernier coffre supprimé.

**Dépendances** : P8, P10.

### P12 : Finitions, purge legacy et **Release B** (M)
**Gaps** : ui-strings-loco (R-B), ui-accessibility, ui-analytics-logging (audit), ui-acceptance-tests, feat-debug-tools, crashlytics-patch-maintenance (R-B), data-test-harness (couverture), kmp-build-gates (final), rev-archive-cross-platform (recette), rev-device-restore.
- **Purge legacy** selon D16 : étape globale, app seulement, après un déverrouillage, avec `legacyPurgeVersion = 1` écrit en dernier. Le code de B1 reste tant qu'une mise à jour depuis un build pré-multi-coffre est possible.
- **Loco R-B**, puis accessibilité, puis **audit des logs**. Le panneau debug du sign-in (`SignInView.swift:106-114`) passe en DEV seulement et n'affiche plus aucun nom de fichier.
- **Outils DEV** : « Tout supprimer » limité au coffre courant, et reset DEV complet (4 Realms, `mk`/`smk`, index Spotlight, sauvegardes, brouillons). Reset Plus en place (P3.8).
- **Recette** :
  - script QA ou XCUITest calqués sur les tests Android ;
  - login avec 5 coffres sur le plus ancien appareil supporté ;
  - archives croisées ;
  - **restauration d'appareil** : sauvegarde du file system autorisée ou non, keychain présent ou absent face à `isBiometryOwner` (auto-réparation), items d'autologin `ThisDeviceOnly` absents ;
  - prompt automatique avec 2 coffres dont un seul biométrique.
- **Patch Crashlytics**, puis **ouverture de `multiSafeUI`**.

**Dépendances** : P9, P10, P11.

### P13 : Après la v1 (hors périmètre)
- **Auto-destruction** et widget panique : on ajoutera alors `RSafeFile`, avec un relink par coffre à son login (D35).
- **Shake-to-lock.**
- **Alignement des sous-clés** (clé d'index aléatoire enveloppée, reconstruction de l'index).
- **Sauvegarde des coffres fermés** (`BGProcessingTask`).
- **Pile Room KMP**, à réévaluer si Apple dispose d'un vrai SQLCipher ou si le statut du SDK Realm bloque.

---

## 9. Risques et mitigations

| # | Risque | Impact | Mitigation |
|---|---|---|---|
| R1 | La migration rend le seul coffre inouvrable : exception dans un bloc, `lpvt` inventé, `bmk` lue via `try?`, nom de fichier recréé ou refusé à tort | Perte pour tous les utilisateurs | Blocs réduits à écrire une constante. B1 en une écriture gardée par `RMigrationState` et la clé primaire, table de décision complète. Lectures brutes. `bmk` au login avec distinction absent / erreur. Garde #1133. Noms résolus Realm par Realm (P1.10), fixtures pré-bubbles et pré-search. Sources legacy conservées jusqu'à la purge, rejeu refusé si `legacyStale`. Fixtures de crash. R-A mono-coffre et TestFlight long. |
| R2 | Espace de clés primaires partagé : un upsert écrase ou « déplace » la ligne d'un autre coffre (import *Replace*, `RSafeItemKey`, conversations) | Perte silencieuse dans un autre coffre | Garde d'appartenance dans `save` (erreur, transaction annulée), ids toujours régénérés, remappage Bubbles, tests « même archive dans deux coffres ». |
| R3 | Perte de l'échec fermé : `getRealm` ne lève plus d'erreur quand l'app est verrouillée | Lectures ou écritures sans session, ou sous le mauvais `safeId` | `getRealm` lève `storageSafeNotLoaded` pour un type propre à un coffre en `.current`. search, bubbles et import restent non configurés avant la première session. Publishers liés au `safeId` capturé. `isLoaded` remplacé dans la PR qui ouvre le Realm data au lancement. Effacement synchrone des clés. |
| R4 | Clés et `safeId` désynchronisés (course d'unload, id périmé, propriétaire faux, autologin sans clés) | Données affichées ou chiffrées sous le mauvais coffre | `CoreCrypto` corrigé en P1, avant le login async. `openSession`/`closeSession` uniques et sérialisés. `load` refuse l'écrasement. Item d'autologin absent = échec dur. Autologin et biométrie vérifiés contre le `cryptoToken`. |
| R5 | Crash pendant un changement de mot de passe | Coffre verrouillé, recherche cassée | Une écriture du Realm data. Drapeau `searchIndexNeedsRebuild` avec purge avant exposition. Ré-enregistrement biométrique après le commit, avec auto-réparation. `legacyStale` contre le rejeu. Tests de kill. |
| R6 | Deux coffres avec le même mot de passe | Un coffre devient invisible | Unicité à la création et au changement, message unique qui ne dit pas quel coffre est en conflit. |
| R7 | Effacements globaux résiduels | Destruction des autres coffres | Contrainte `UnscopedRealmObject` et `scope` obligatoire, variantes filtrées, `deleteDatabase` réservé au reset DEV, grep et checklist de PR. |
| R8 | Migration exécutée dans AutoFill (mémoire, durée) ou sur le main thread (watchdog) | Crash en boucle au lancement | Configurations publiées après un warm-up hors du main thread. `doInitKoin` n'ouvre plus aucun Realm. AutoFill ne migre que data et search. Spike sur un gros index. Repli D44. Blocs sans exception. |
| R9 | `""` silencieux dans une colonne `safeId` oubliée | Lignes invisibles | Blocs couvrant chaque type. Réparation dans B1 tant qu'un seul coffre existe. Fixtures qui vérifient qu'il ne reste aucune ligne `""`. |
| R10 | Concurrence app / AutoFill : upsert qui ressuscite une ligne, lecture périmée de `RSafe` | Lignes fantômes, ordre faux | Écritures en mise à jour seule, `refresh()` avant de lire `RSafe`, mutations de `RSafe` dans des écritures, AutoFill qui relit son `RSafe` avant de remplir un identifiant. |
| R11 | Pas de cascade Realm : orphelins que plus aucun filtre n'atteint | Espace, fuite de métadonnées | Cascade à la suppression d'un contact (P4), ordre de `deleteSafe` avec journal et pierre tombale, nettoyage limité aux pierres tombales. |
| R12 | `deleteDatabase` sur des Realms ouverts, y compris via le reset Plus | Crash, corruption | D43 : fichiers supprimés seulement dans le reset DEV, reset Plus et récupération en place. |
| R13 | Performance des `IN` et de N × PBKDF2 | UX qui se dégrade | Spike P2, colonne dupliquée en repli (D36). Login asynchrone avec loader, mesure sur un vieil appareil. |
| R14 | Fuites entre coffres : Spotlight, Home après la LockedWindow, brouillons, caches, export Bubbles | Déni plausible cassé | P8 obligatoire avant l'ouverture du flag. `prepareReveal`. Tests avec coffres cachés. |
| R15 | Exposition du Realm data en clair (nombre de coffres, réglages), sauvegardes visibles, ids d'items dans Spotlight | Déni plausible limité | Accepté et documenté (Android sans SQLCipher, décision 4). Aucun `safeId` dans les noms de fichiers, dans l'index Spotlight ni dans les logs. |
| R16 | App suspendue avec des clés en mémoire | Exposition mémoire | `withBackgroundAssertion` + effacement synchrone à l'expiration. |
| R17 | Build multiplateforme cassé par une modification KMP | Android et CI bloqués | Règle `git diff develop -- oneSafe6_KMP`, gates Gradle, CODEOWNERS. |
| R18 | Branche longue avec conflits (`RealmManager`, `AppState`, `UseCase+Authentication`, `CoreCrypto`, `SignInFeature`) | Régressions | P1 livré tôt sur `develop`, merges réguliers, un propriétaire par fichier et par phase, travail sur `develop` après R-A. |
| R19 | Archives iOS ↔ Android incompatibles | Restauration impossible | Proto inchangé, tests croisés en P7, P8 et P12. |
| R20 | Restauration d'appareil incohérente (keychain vs `RSafe`) | Biométrie cassée | Vérification de la clé contre le token et auto-réparation, matrice de restauration en P12. |
| R21 | Pas de downgrade, levier distant limité | Impossible de couper une fonction en production | §9.1. Clé optionnelle `multiSafeCreationDisabled` sur le canal `app-maintenance` existant (D34), qui masque seulement la création. |
| R22 | SDK Realm maintenu par la communauté | Blocage futur | ADR (D1), critères de réévaluation. |
| R23 | Dérive de périmètre, bugs Android recopiés | Retard de la v1 | D27, D30. |
| R24 | Tests qui écrivent dans l'app group d'une install de dev | Fixtures et heuristiques (orphelins, noms) faussées | Racine injectable `internal` seulement, Realm jamais testé dans la cible hébergée, extraction des fixtures par `simctl`. |

### 9.1 Rollback
- **Correction uniquement en avant.** Le force-upgrade (`UseCase+ForceUpgrade.swift:36`) est le levier principal. En option, le canal `app-maintenance` peut masquer la création de coffres (D34).
- **`multiSafeUI` est local.** Le désactiver dans un build correctif ne fait que masquer les points d'entrée. La boucle de login, la reprise des suppressions et l'isolation continuent de fonctionner pour les coffres déjà créés.
- **Downgrade impossible** au-delà de data 6, search 4 ou bubbles 4 : pas de downgrade TestFlight de part et d'autre de ces versions. Les testeurs doivent être prévenus.
- **Ce que permettent les sources legacy tant qu'elles existent** : rejouer B1 (action DEV, ou correctif qui remet `bootstrapVersion` à 0 si `RSafe #1` est incohérent), **seulement si `legacyStale` est faux**, c'est-à-dire si aucun changement de mot de passe ni aucune modification de réglage n'a eu lieu depuis B1. Sinon, la réparation passe par un correctif qui lit `RSafe #1`. Les sources legacy ne permettent pas de revenir à un build pré-R-A.

### 9.2 Sur-ingénierie : ce que l'on a gardé, et pourquoi

| Mécanisme | Verdict | Justification sous A |
|---|---|---|
| Baux AutoFill | **Retiré** | Plus aucun fichier Realm n'est copié, basculé ni supprimé dans une variante livrée (D43). La sérialisation des écritures suffit. |
| Copie puis bascule | **Retiré** | Une écriture du Realm data suffit. |
| `pendingSwap` | **Retiré** | Il n'y a plus de bascule. |
| `pendingDeletion` + pierres tombales | **Gardés** | Journal de reprise, exclusion du login et d'AutoFill, et seule base sûre pour le nettoyage des orphelins. Le coût est d'un booléen et de deux listes. |
| R-A / R-B | **Gardé, allégé** | Le risque de migration reste le n°1. R-A+1 et R-B+1 disparaissent. |
| Shims dépréciés | **Retirés** | L'annulation du renommage est plus simple et garde la parité avec `develop`. |
| `alsid` | **Retiré** | L'autologin reste dans le processus. |
| Garde de récupération | **Gardée, simplifiée** | Aucun `RSafe` et `bootstrapVersion < 1`. Sans elle, un utilisateur migré tomberait dans un reset après la purge. |
| `.migrationPending` | **Fusionné** dans `.bootstrapping` | Un seul état couvre l'ouverture du Realm data et B1. |
| `RSafeFile` | **Reporté** (D35) | Un journal figé à la suppression suffit en v1. |
| Domaine Spotlight par coffre | **Retiré** | La suppression par ids d'items suffit et évite une migration Spotlight. |
| `@_spi(CrossSafe)` | **Optionnel** | Seul Repositories appelle Realm. Convention de nommage et revue. |
| Contrainte de type sur `RealmManager` | **Gardée, renforcée** (`scope` obligatoire) | Elle coûte peu, et c'est le seul moyen fiable de ne manquer aucun des 121 appels. |
| Exécuteur par coffre | **Gardé**, 2 étapes | Nécessaire pour la `bmk` (lecture keychain au login) et l'ordre des messages (app seulement). |
| Deux cibles XCTest | **Gardées** | La cible hébergée pour le keychain réel, la cible sans hôte pour la logique et tous les tests Realm, sur un dossier temporaire. |

---

## 10. Parallélisation et découpage en PR

### 10.1 Pistes

| Piste | Profil | Contenu | Démarrage |
|---|---|---|---|
| **A, Stockage / Migration** | Senior | P1 #15 (noms), P2 (schéma, cycle de vie, holder, API de filtrage, spikes), P3, partie données de P6 (commit unique, bascule #48), 8E/8F, P11 | Après P0 |
| **B, Crypto / Session** | Senior | P1 (`CoreCrypto`, assertion, keychain et autologin, wipe), P5, partie crypto de P6, backend de P9 | Après P0 |
| **C, Cloisonnement / KMP / Bubbles** | Mid, puis senior en revue | Correctifs Bubbles et bubbles v4 en P1 (dont l'abonnement paresseux de `EnqueuedMessage`), pont de Flow, **P4** (121 appels, une PR par repository), provider KMP (P5), 8B | P1 dès P0, P4 après P2 |
| **D, UI** | Mid | Sur la façade figée de P2, avec des fakes et derrière le flag : écrans P9, squelette P10, écran `.bootstrapping`. Câblage réel après P6, P7 et P8. | Après P2 |
| **E, QA / Tests** | Transverse | Cibles (P0), fixtures binaires extraites par `simctl` (P3), `TestSafeSeeder` (P4), suite d'isolation (P4, P8), archives croisées, matrice de restauration, recette (P12) | Dès P0 |
| **F, Produit / Design** | PO | D8, D13, D18-D22, D24, D34 (levier `app-maintenance`), D41, Loco (R-A avant la fin de P7, R-B en P12), notes de version R-A, sous-tickets Notion, signalements Android (D30) | Maintenant |

### 10.2 Découpage indicatif en PR
- **P0** (vers la branche d'intégration) :
  - #1 revert KMP ;
  - #2 annulation du renommage `_LEGACY` + `AppDelegate` + groupe Xcode `Settings` restauré ;
  - #3 nettoyage des stubs, `.swiftlint.yml`, `pb.swift` ;
  - #4 cibles de test (initialiseur de test `internal`) ;
  - #5 ADR, PRD, gates, corrections de documentation.
- **P1** (vers `develop`, indépendantes) :
  - #6 `CoreCrypto` + `withBackgroundAssertion` ;
  - #7 autolock hors `.unlocked` ;
  - #8 wipe de réinstallation ;
  - #9 keychain, `persistMasterKeys` et autologin sans items ;
  - #10 bubbles v4 + `toAppModel` + « oldest » + id et abonnement paresseux de `EnqueuedMessage` ;
  - #11 pont de Flow ;
  - #12 `deleteItems` ;
  - #13 AutoFill logout ;
  - #14 `updateConsultedDate` en mise à jour seule ;
  - #15 noms de fichiers résolus Realm par Realm ;
  - #16 `st` non persisté ;
  - #17 flag ;
  - #18 `ResetConversation` (optionnelle).
- **P2** :
  - #19 modèle et `SafeId` ;
  - #20 schéma v6/v4 et blocs ;
  - #21 cycle de vie `RealmManager` + échec fermé (sans ouverture au lancement) ;
  - #22 `CurrentSafeHolder` + pont complet ;
  - #23 API `SafeScope` ;
  - #24 repositories (`Safe`, `Settings`, `AppVisit`, `Global`, `BackupRecord`, `MigrationState`) ;
  - #25 spikes ;
  - #26 façade figée.
- **P3** :
  - #27 B1 + table de décision + fixtures ;
  - #28 `.bootstrapping` + `AppState` sans lecture Realm à l'init ;
  - #29 B2 (inactif, limité au #1) ;
  - #30 exécuteur (V0→V1 sur tous les chemins) ;
  - #31 attribution des sauvegardes ;
  - #32 reset Plus en place ;
  - #33 écran AutoFill.
- **P4** :
  - #34 à #41 : une PR par repository (`SafeItem`, `Search`, `Contact`, `SafeMessage`, `Conversation`/`HandShake`/`ContactKey`, `SentMessage`, cascade contact, gardes d'appartenance) ;
  - #42 contrainte `UnscopedRealmObject` et `scope` obligatoire.
- **P5** :
  - #43 session ;
  - #44 boucle de login + `SignInViewModel` ;
  - #45 biométrie propriétaire ;
  - #46 autologin ;
  - #47 provider KMP.
- **P6** :
  - #49 `createSafe` + onboarding ;
  - #50 routage + récupération ;
  - #51 ré-authentification ;
  - #52 changement de mot de passe + `legacyStale` ;
  - #53 archives ;
  - #54 retrait des accesseurs ;
  - **#48 bascule** (Realm data au lancement, B1, crypto lue dans `RSafe`, remplacement de `isLoaded`, retrait du pont), mergée après #49 à #54 ;
  - #55 E2E DEV.
- **P7** :
  - #56 à #62 : réglages par lots d'écrans, `SettingsEnvironment`, `AppState`, AutoFill, « Verrouiller », écriture de `RBackupRecord` ;
  - #63 Loco R-A ;
  - #64 patch Crashlytics.

  **Release A.**
- **P8** : une PR par sous-flux (8A à 8H).
- **P9 à P12** : une PR par écran ou comportement, puis la purge legacy. **Release B.**

### 10.3 Contraintes de séquencement
- **Strictement séquentiel** : P0, P1 (#6, #10, #15), P2, P5, P6, P7 (R-A), P8, P9, P10, P11, P12 (R-B). **P3 et P4 avancent en parallèle** après P2, et se rejoignent avant P5. Les autres PR de P1 peuvent suivre en parallèle.
- Bubbles v4 et la correction `toAppModel` (P1 #10) partent **dans le même build**, avant P2.
- La correction `CoreCrypto` (P1 #6) précède le passage du login en async (P5).
- Les cibles de test (P0) précèdent tout merge de P3.
- **La bascule #48 est mergée après `createSafe` (#49), le routage et la récupération (#50) et le changement de mot de passe sur `RSafe` (#52)**, avec `.bootstrapping` (#28). Aucun lecteur de crypto sur `RSafe` n'existe sans ses écrivains.
- La contrainte `UnscopedRealmObject` (#42) précède le jalon E2E (#55).
- L'écriture de `RBackupRecord` par `storeAutoBackup` est dans R-A.
- Loco R-A et le patch Crashlytics sont prêts avant la fin de P7.
- Les points d'entrée P9 et P10 restent derrière `multiSafeUI` tant que P8 et P11 ne sont pas terminés.
- **À ne pas paralléliser** : deux pistes qui modifient en même temps `RealmManager.swift`, `AppState.swift`, `UseCase+Authentication.swift`, `CoreCrypto.swift` ou `Features/SignInFeature/*`. `SignInFeature` est partagé avec AutoFill : chaque PR est relue du point de vue de l'extension.

---

## Remarques de revue écartées

Toutes les remarques bloquantes et majeures ont été vérifiées puis appliquées, de même que les mineures. Les points ci-dessous ont été réfutés, en totalité ou en partie, ou sont devenus sans objet après une autre correction.

1. **« AutoFill n'exécute jamais aujourd'hui la migration bubbles, car il n'accède jamais à ces types »** (contraintes, remarque sur D39) : **en partie faux.** `finishAuthentication` appelle `messageRepository.startObserving()` et `contactRepository.startObserving()` dans AutoFill aussi (`UseCase+Authentication.swift:113-115`). Seul `migrateMessagesOrderIfNeeded` est exclu d'AutoFill (l.121). Ces appels ouvrent un publisher sur `SafeMessage` et `Contact` (`SafeMessageRepositoryImpl.swift:24-31`, `ContactRepositoryImpl.swift:25-32`), donc le Realm bubbles et sa migration. L'affirmation n'est vraie que pour le Realm d'import. La correction proposée (option a) est quand même retenue, et AutoFill cesse de démarrer les observateurs Bubbles (§5.3).
2. **« L'oldest-message flow va commencer à émettre après ce changement (changement de comportement) »** (fidélité au code, sur `EnqueuedMessageRepositoryImpl`) : **sans effet observable sur iOS.** Le seul consommateur de `getOldestAsFlow` est `ProcessMessageQueueUseCase.observe()` (`ProcessMessageQueueUseCase.kt:72-81`), et aucun fichier Swift ne l'appelle : un grep de `processMessageQueue|ProcessMessageQueue` dans `oneSafe6_iOS` ne renvoie rien. L'abonnement paresseux et `min(id)` sont tout de même appliqués (P1.5).
3. **« Koin init ouvre le Realm bubbles sur le main thread au lancement sous A »** (fidélité au code) : **vrai pour la première version du plan, sans objet après révision.** Avec D39 révisée, le Realm bubbles n'est configuré qu'à la première session, et l'abonnement de `EnqueuedMessageRepositoryImpl` quitte `init` (P1.5). Le constat de départ reste exact (`AppDelegate.swift:22, 73-74` ; `LazyDictionary.swift:21-30` ; `EnqueuedMessageRepositoryImpl.swift:20-31`), et la correction a été appliquée.
4. **« Stocker les ids d'items dans le journal `pendingDeletion` pour la reprise Spotlight »** (contraintes, remarque Spotlight) : **inutile.** À l'étape 9 de `deleteSafe`, la suppression des items et celle de `RSafe` se font dans une seule écriture Realm, qui est atomique. Tant que le `RSafe` en `pendingDeletion` existe, ses `RSafeItem` (ids en clair) existent donc aussi, et la reprise peut recalculer la liste. Le reste de la remarque est appliqué : on garde le domaine = bundle id et on supprime par ids.
5. **« `UseCase.createSafe(index:)` entre en conflit de nom avec le nouveau `UseCase.createSafe` »** (complétude, sous-exigence de feat-duplicate-discovery) : **il n'y a pas de conflit de compilation.** La fonction est `private static func createSafe(index:parentId:discoveryItem:labels:)` dans une `private extension UseCase` (`UseCase+Discovery.swift:50-54`), avec des étiquettes différentes de `createSafe(password:activateBiometry:)`. Le renommage en `createDiscoveryFolder(index:)` est quand même fait (P4.9), pour la lisibilité et parce qu'il ne coûte rien.
6. **« Spotlight : les entrées du domaine legacy survivent à la suppression d'un coffre, et V2→V3 vise le mauvais coffre »** (complétude) : **sans objet.** Le domaine reste le bundle id et la suppression se fait par les ids d'items du coffre (D19, 8D). Il n'y a donc plus de domaine legacy à part, ni d'étape V2→V3.

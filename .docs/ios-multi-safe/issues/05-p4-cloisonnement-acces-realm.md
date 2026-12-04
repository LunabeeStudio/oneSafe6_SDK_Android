# P4 : Cloisonnement des accès Realm (L), en parallèle de P3

Status: done

Source : [PRD.md](../PRD.md) (révision 2), §8 « Plan par phases ». Nommage, tâches et phases à jour : [PRD-rev3.md](../PRD-rev3.md), §4 « P4 », qui prévaut.

Dépendances : P2.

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
   - positions (`UseCase+Indexing.swift:120-215`, `UseCase+SafeItem.swift:451-468,587`) calculées sur le coffre courant ;
   - la purge de la corbeille reste par coffre, à chaque login. C'est une divergence voulue : il faut déchiffrer `encKind` pour supprimer les fichiers ;
   - `UseCase.createSafe(index:)` (`UseCase+Discovery.swift:51`) est renommé `createDiscoveryFolder(index:)`.

**Ajouts de la révision 3.1** (ajoutée le 2026-10-05, révision 3.1 ; détail et tests : [PRD-rev3.md](../PRD-rev3.md), révision 3.1, P4) :
- **BU1, gardes de la purge des messages envoyés** (tâche 4, `SentMessageRepositoryImpl`, Swift seulement) : `__getOldestSentMessage(safeId:)` rend `nil` si l'id n'est pas celui de la session ; `__deleteSentMessage` **lève** sans session ou sans clés chargées (`currentSafeId == nil` ou `CoreCrypto.isLoaded` faux : clés effacées, ou pas encore chargées à l'autologin ; Repositories ne dépend pas de UseCases) (amendée le 2026-10-05, révision 3.1), ou pour une ligne d'un autre coffre (exception documentée à D40) : la boucle de `RemoveOldSentMessagesUseCase` s'arrête alors sans rien supprimer (KMP #34 et #36, crash de production de novembre 2024). Tests `SafeIsolationTests` : purge(A) avec une session sur B se termine, lignes de A intactes ; `wipeKeysNow()` seul pendant la purge → aucun message supprimé.
- **BU5, message envoyé dans le coffre de son contact** (tâche 6) : `__saveSentMessage` relit `RContact(contactId)` dans la même écriture et lève `storageCrossSafeWrite` s'il manque ou appartient à un autre coffre. Cas dans `SafeIsolationTests`.
- **RC1, cache d'index d'une autre session** (tâche 2) : `SearchRepositoryImpl.getIndex` capture l'id (ou une génération de session) au début de la construction et jette le résultat si la session a changé ; AutoFill attend `resetSearchCache()` au début de la requête au lieu de lancer une `Task` (reprise de P1.8). Test : construction dans A, passage à B avant la fin → aucun résultat de A dans le cache de B.
- **DE5, Spotlight avant les items** (tâche 1, avec P8D) : `UseCase.deleteAllItems()` relève d'abord les ids d'items, `getFileIds(of:skipsUndecryptableFields: true)` et les `iconId` du coffre, supprime Spotlight par ces ids, puis blobs, icônes et vignettes, puis les lignes (`SettingsViewModel.deleteAll()` et la branche *Replace*). Test : après `deleteAll` dans A, aucun identifiant Spotlight d'un ancien item de A, ceux de B intacts.
- **TE1, `TestSafeSeeder` réaliste** (nouvelle tâche P4.10) : nombre de coffres cachés tiré d'un générateur à graine journalisée ; chaque `RSafe` caché a une crypto valide (mot de passe distinct, `encBubblesMasterKey`), `version = lastSafeVersion`, des items et des lignes Bubbles ; l'`openingOrder` du coffre testé varie ; aucun #1 implicite.
- **TE6, `SafeIsolationTests`** (sortie) : position racine, recherche dichotomique et sous-arbre de corbeille avec 2 coffres cachés ; 13ᵉ recherche récente qui n'évince que le coffre courant ; champ de A demandé dans B absent, publisher compris ; plus BU1 et BU5.

**Sortie** : le build compile, avec la contrainte active. Suite XCTest d'isolation avec 2 coffres cachés insérés, par repository :
- aucune lecture étrangère ;
- une écriture croisée lève une erreur ;
- une suppression ne touche pas l'autre coffre ;
- la recherche ne lève plus d'erreur avec 2 coffres ;
- les publishers n'émettent plus après un changement de coffre, y compris par clé primaire d'enfant ;
- les caches sont vides après `closeSession`.

Performance mesurée sur la fixture du spike. **Dépendances** : P2.

## Comments

### 2026-10-05 — Révision 3.1

- Écarts de l'audit ajoutés avant la sortie : BU1 (gardes de `SentMessageRepositoryImpl`), BU5, RC1, DE5, TE1 (P4.10) et TE6. Tous en Swift, aucune modification KMP.

### 2026-10-06 — Repris de P2 : spike des `IN`

- Le spike de performance des `IN` de P2 (tâche 8, D36 : 5 000 items et 25 000 champs) n'a pas été fait. Il est à faire avant le cloisonnement des accès de P4 (ADR §15.4, point 11), sur la fixture du spike.

### 2026-10-06 — Spike des `IN` fait

- Résultats dans l'ADR (§15.4, point 11). D36 est confirmée : pas de colonne `safeId` dupliquée. Le coût d'un `IN` suit le nombre d'ids du coffre ; il est noyé dans le décodage pour les champs (export) et les messages.
- Seul un `IN` sur une clé primaire est lent : 391 ms au lieu de 27 à 42 ms pour 5 000 clés d'items, en Debug. Pour les enfants dont la clé primaire est l'id du parent (`RSafeItemKey`, `REncConversation`), les lectures en tableau passent par des lectures par clé primaire (98 ms). Les `Results` gardent le `IN`.

### 2026-10-06 — P4 terminée

- Livré en sept commits, de p4.1 à p4.7 :
  - p4.1 : API cloisonnée de `RealmManager` et de `Transaction`, et garde de session des publishers ;
  - p4.2 : items, champs et clés ;
  - p4.3 : index et recherches récentes ;
  - p4.4 : Bubbles ;
  - p4.5 : appelants restants (B1, `updateCrypto`, `MigrationState`) ;
  - p4.6 : API sans portée réservée aux types non cloisonnés ;
  - p4.7 : correctif de la revue.
- Amendements de l'ADR 0001 au §15.6. Décisions nouvelles dans les ADR [0002](../../adr/0002-ios-capture-du-coffre-a-l-entree.md), [0003](../../adr/0003-ios-cache-d-index-lie-a-sa-session.md), [0004](../../adr/0004-ios-cascade-contact-et-gardes-bubbles.md) et [0005](../../adr/0005-ios-parent-inconnu-a-la-regeneration-des-ids.md).
- Sortie :
  - le build compile avec la contrainte active, et la production n'a plus aucun appel sans portée sur un objet cloisonné ;
  - 218 tests passent ;
  - nouvelles suites : `SafeScopedWriteTests`, `SafeItemIsolationTests`, `SearchIsolationTests`, `BubblesIsolationTests`, avec des coffres cachés semés par `TestSafeSeeder`, et `SentMessageRepositoryTests` pour BU1 et BU5 ;
  - builds AutoFill et Plus verts, aucune nouvelle alerte SwiftLint, diff KMP vide.
- Bugs corrigés en passant :
  - la clé du parent lue avec l'id de l'enfant ;
  - la vérification de réindexation par date de création, qui lisait les positions de consultation ;
  - la collision d'id de fichier, testée sur l'id du champ ;
  - `deletedParentId` non remappé à l'import ;
  - `__getAtByContact`, qui lisait un message après la fin de la liste.
- Revue de fin de phase : aucun défaut haut ou moyen. Trois points bas :
  - un `parentId` inconnu à la régénération des ids, corrigé en p4.7 ([ADR 0005](../../adr/0005-ios-parent-inconnu-a-la-regeneration-des-ids.md)). Cette correction vidait le dossier d'import ; la recette de P5 l'a vu et corrigé (amendement de l'ADR du 2026-10-07) ;
  - l'import Bubbles dans un deuxième coffre, et Spotlight effacé pour tous les coffres par `deleteAllSearchIndex(safeId:)` et `reindexSpotlight`, déjà prévus en P8E et P8D, reportés dans [l'issue 09](09-p8-isolation-n-coffres.md).
- Reporté en P5 (voir [l'issue 06](06-p5-session-authentification.md)) :
  - les cas de TE6 qui passent par les use cases (position racine, recherche dichotomique, sous-arbre de corbeille, 13ᵉ recherche récente), faute de banc UseCases ;
  - les caches vidés à `closeSession` ;
  - l'`openingOrder` variable du coffre testé dans `TestSafeSeeder`.
- Le lien Lunabee rules (`get_effective_rules`) n'était pas disponible pendant la revue : le diff n'a été vérifié qu'avec SwiftLint.


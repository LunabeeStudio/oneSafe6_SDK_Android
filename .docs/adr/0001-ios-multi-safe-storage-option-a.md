# ADR 0001 : stockage multi-coffre iOS, option A (stockage aligné sur Android)

- **Date** : 2026-09-29
- **Amendée** : 2026-10-02, par la [révision 3](../ios-multi-safe/PRD-rev3.md) du plan (§2.4, §2.14, §5.1 et §6.4) ; 2026-10-05, par la révision 3.1 (audit des PR multi-coffre Android, KMP et iOS, comparaison avec les specs Notion « Multi coffre » et « Multi-Safe »)
- **Périmètre** : `oneSafe6_iOS/` (Storage, Repositories, UseCases, app, AutoFill), avec une contrainte de non-modification sur `oneSafe6_KMP/`
- **Source** : [PRD iOS multi-coffre, révision 2](../ios-multi-safe/PRD.md), §4, §5, §7 et §9, et sa [révision 3](../ios-multi-safe/PRD-rev3.md) pour le nommage, les tâches et les phases ; issues dans [`.docs/ios-multi-safe/issues/`](../ios-multi-safe/issues/README.md)
- **Remplace** : le plan de l'option B (un jeu de Realms par coffre), abandonné avant d'être consigné

---

## Statut

**Acceptée** le 2026-09-29 pour l'option A et ses contraintes : une seule copie de chaque Realm existant, aucune nouvelle base ni aucun nouveau fichier Realm, divergences iOS voulues conservées, pas de sur-chiffrement.

Les quatre points qui restaient à valider ont été tranchés par Nicolas le 2026-09-29 :

| Point | Contenu | Décision |
|---|---|---|
| **(a)** | Deux nouveaux types d'objet dans le Realm data : `RMigrationState` (singleton d'état de migration et pierres tombales) et `RBackupRecord` (attribution des sauvegardes) | **Acceptée** |
| **(b)** | **D35** : pas de `RSafeFile` en v1. La liste des fichiers d'un coffre est figée dans `RSafe.pendingDeletionFileIds` au début de sa suppression | **Acceptée** |
| **(c)** | **D34**, levier distant : clé optionnelle `multiSafeCreationDisabled` dans le JSON `app-maintenance.lunabee.studio` | **Rejetée.** Android n'a pas de flag distant (`FeatureFlagsModule` ne contient que des flags locaux) et n'utilise `app-maintenance` que pour le force-upgrade. Ce canal n'est pas un canal de feature flagging. Le force-upgrade reste le seul levier distant, et `multiSafeUI` reste un flag local |
| **(d)** | Décisions produit **D18** (zéro coffre), **D20** (sauvegardes non attribuées visibles de tous les coffres) et **D41** (verrouillage de proximité par coffre) | **Acceptées** telles que proposées |

Tout le reste de cet ADR est **Acceptée**. Les décisions que le PRD (§10.1, piste F) confie au PO (D8, D13, D19, D21, D22 et D24) sont acceptées côté technique et restent en attente d'une confirmation produit, sans bloquer P0 à P2. Les décisions qui stockent leur état dans `RMigrationState` ou `RBackupRecord` (D10, D16, D17, D31, D45, D46) sont marquées (*) : le point (a) étant accepté, cet emplacement est définitif.

**Amendements du 2026-10-02**, validés par Nicolas ([révision 3](../ios-multi-safe/PRD-rev3.md), §5.1) : noms iOS du schéma, de la session et de la façade (NAMING-IOS), cible des PR P1 (BR-P1), zone de transit d'import (D39-STAGING) et exposition par la durée du login (EXPO-TIMING). Ils ne changent aucune décision de stockage. Chaque passage amendé porte la mention « (amendée le 2026-10-02, révision 3) ».

**Amendements du 2026-10-05** (ajoutée le 2026-10-05, révision 3.1), après l'audit des PR multi-coffre et la comparaison avec les specs Notion. Chaque passage amendé porte la mention « (amendée le 2026-10-05, révision 3.1) » ou « (ajoutée le 2026-10-05, révision 3.1) » :

| Point | Contenu | Décision |
|---|---|---|
| **BACKUP-RECORD-GLOBAL** | `RBackupRecord` est **global** : un `UnscopedRealmObject`, sans filtrage automatique par la session. Toute lecture passe un `safeId` explicite, ou lit toute la table pour D20. Il garde sa colonne `safeId` indexée, mais n'est pas un `SafeOwnedObject` (§3, §6, D20) | **Validée (Nicolas, 2026-10-05)** |
| **BMK-PARITY** (audit CR1, Q2) | Parité Android (#1183) : une `bmk` présente mais indéchiffrable fait **échouer** le login de ce coffre avec `AppError.cryptoUndecryptableBubblesMasterKey`, dans l'app **et** dans AutoFill. Elle n'est plus régénérée. Une `bmk` absente est toujours générée, comme aujourd'hui. Remplace le défaut précédent « garder la régénération » (D15, D42, §2) | **Validée (Nicolas, 2026-10-05)** |
| **D8, biométrie après un changement de mot de passe** (audit Q17) | iOS réenregistre `mk`/`smk` pour le coffre propriétaire, Android désactive la biométrie : divergence écrite sous D8 | Adoptée par défaut (2026-10-05), objection possible |
| **D17, Realm data refusé au lancement** (audit MI5, Q15) | Un refus permanent du Realm data mène à `.recovery`. Rien n'est supprimé avant le choix de l'utilisateur ; la récupération confirmée supprime les fichiers refusés | Adoptée par défaut (2026-10-05), amendée par Nicolas (2026-10-09) |
| **D17, `sislt` absent** (audit Q10) | Question close : `.recovery` est la parité avec `develop` depuis le monorepo #413 | Adoptée par défaut (2026-10-05), objection possible |
| **D20, attribution iCloud au #1** (Notion Q6) | La règle d'attribution du plan est gardée : P3.6 et sa reprise en P9 attribuent au #1 tous les fichiers iCloud présents à ce moment, y compris ceux d'un autre appareil du même identifiant Apple (parité Android `migrateBackup`) | Adoptée par défaut (2026-10-05), objection possible |
| **§11, provenance d'une sauvegarde importée** (Notion Q3) | Non : on ne détecte pas de quel coffre vient une sauvegarde importée | Adoptée par défaut (2026-10-05), objection possible |
| **D12, reprise de Félicitations** (audit CA1, Q8) | `createSafe` tout-ou-rien, id du coffre généré une fois par le view model, bouton « Réessayer » | Adoptée par défaut (2026-10-05), objection possible |

Coordination, décisions de Nicolas : la liste des bugs Android à signaler (audit Q14) complète D30, et nous n'écrivons jamais nous-mêmes à l'équipe Android ; la branche `origin/feat/macos-target` n'est jamais mergée dans la branche d'intégration (audit Q16, D6). Écarts de l'audit intégrés sans décision nouvelle : ST1 et ST2 (section 4), ST3 et SE1 (section 5), ST4 (section 8), DO4 (section 9), SE3 (D14), DO5 (D8, D20) et DO1 (« Obligations »). Restent en attente (PO, Design ou Loco), sans effet sur le stockage : l'ordre des boutons de l'étape biométrie (D24, audit Q1), le message d'unicité (audit Q3, Notion Q1) et les autres points listés au §5.2 du plan.

---

## Contexte

**Android** n'a qu'une base Room (`MainDatabase`, v26). Chaque ligne métier porte un `safe_id` avec cascade, et chaque ligne `Safe` porte la crypto, les réglages (CTA Bubbles compris), les flags de visite, la version de migration et `open_order`. Tous les DAO filtrent (`SafeIdIsParam`), et les lectures transverses sont marquées `@CrossSafeData`. Il n'y a aucun sélecteur de coffre : c'est le mot de passe qui choisit le coffre, et l'existence des autres reste cachée.

**iOS aujourd'hui** (`develop`) suppose un coffre unique et global :
- quatre Realms dans `<app-group>/db/` : data (v4), import (v2, zone de transit), search (v3) et bubbles (v3). Leurs noms de fichiers sont stockés dans `configuration/dbn|idbn|srch|bbls` ;
- **les fichiers Realm n'ont plus de chiffrement au niveau fichier depuis `035df0a51` (2023-04-06)** : seuls les champs sont chiffrés ;
- la crypto est dans `configuration/mslt|sislt|ct`, la `bmk` dans le keychain, les options dans des fichiers de l'app group et les clés par coffre dans les UserDefaults `"Storage"` ;
- seul `Modules/Repositories` appelle `RealmManager` (14 fichiers sur `develop`, 15 sur la branche avec `SafeRepositoryImpl` ; 157 appels sur la branche), ce qui en fait un point de passage unique.

**La branche `feature/ios/prepare-multi-safe`** (nommée `feature/ios/multi-safe` jusqu'au 2026-10-01) a déjà placé `RSafe` dans le Realm data (v5, jamais publié). C'est exactement l'emplacement qu'exige l'option A.

**L'option B** (Realm registre, un jeu de Realms et des dossiers par coffre, domaine Spotlight par coffre, changement de mot de passe en « copie puis bascule », baux AutoFill) est abandonnée. La spec Notion « Multi coffre » écartait déjà explicitement une base par coffre.

**KMP** : la pile Room KMP est compilée dans le framework iOS mais dormante (`LogicModule.kt:81-86`). Son `actual` Apple de SQLCipher est un `BundledSQLiteDriver` en clair. iOS ne consomme KMP que pour Bubbles et Messaging.

**Le SDK Realm est maintenu par la communauté** (R22, rev-realm-sdk-lifecycle). L'option A engage autant sur ce SDK que l'option B.

---

## Décision

### 1. Option A et ses contraintes

On aligne le modèle de stockage iOS sur Android, **dans les Realms existants**. Contraintes :

1. **Une seule copie de chaque Realm existant** (data, import, search, bubbles). Un `RSafe` par coffre porte sa crypto, ses réglages, ses flags de visite, son ordre d'ouverture et sa version de migration. Toute donnée d'un coffre porte un `safeId`, directement ou via son parent.
2. **Aucune nouvelle base ni aucun nouveau fichier Realm.** Instancier pour la première fois le fichier d'un Realm **existant** qui ne l'a jamais été (par exemple `bbls` sur une install antérieure à 2024-07) n'est pas une nouvelle base : c'est le comportement actuel.
3. **On garde les divergences iOS voulues** (section 2).
4. **Le sur-chiffrement (SQLCipher ou `encryptionKey` Realm) est hors périmètre.**
5. **Aucune modification KMP** : `git diff develop -- oneSafe6_KMP` reste vide, sans exception. Le pont de Flow (P1.6) et le correctif de `ResetConversationUseCase` (P1.13) sont abandonnés (décision NO-KMP de Nicolas, [révision 3](../ios-multi-safe/PRD-rev3.md) §5.1), et toute amélioration ultérieure se fait en Swift seulement (amendée le 2026-10-02, révision 3). `:domain` n'est pas exporté vers iOS (kmp-reuse-boundary-adr). KMP voit la session via `BubblesSafeRepository` (D3).

### 2. Divergences iOS conservées et adaptations imposées

| Divergence iOS | Sort | Note |
|---|---|---|
| Realm au lieu de Room | Conservée | Le moteur impose une cascade manuelle, un filtrage en deux temps pour les enfants et une unicité d'`openingOrder` gérée par le code. |
| 4 Realms (data, import, search, bubbles) | Conservée, un exemplaire de chacun | Seul le filtrage par type change. Le Realm search porte un `safeId` direct, car son parent est dans un autre Realm. |
| Chiffrement au niveau des champs seulement (`035df0a51`, PR #272) | Conservée | C'est ce qui rend l'option A possible (voir le modèle de menace). |
| Zone de transit d'import (Realm + `filesImport`/`iconsImport`) | Conservée, transfert adapté | Ids toujours régénérés, `safeId` cible écrit au commit, wipes *Replace* et Bubbles limités au coffre courant. |
| Clé d'index = PBKDF2(mot de passe, `sislt`) | Conservée | `searchIndexSalt` va dans `RSafe`. La boucle de login n'a besoin que de `masterSalt` et `cryptoToken`. |
| Slot keychain `mk`/`smk` (`.userPresence`) | Conservée | Slot unique, propriétaire enregistré dans `RSafe`, suppression avant ajout. |
| Autologin `almk`/`alsmk`/`albmk` | Conservée, sans `alsid` | Lié au processus. Le `lastSafeId` en mémoire est vérifié contre le `cryptoToken`. |
| Fichiers de configuration de l'app group | Adaptée (imposé) | Sels, token et options passent dans `RSafe`. Les noms `dbn`/`idbn`/`srch`/`bbls` restent globaux. |
| `bmk` dans le keychain | Adaptée (imposé) | Passe dans `RSafe.encBubblesMasterKey` : un slot unique ne peut pas servir N coffres. |
| Régénération d'une `bmk` présente mais indéchiffrable (monorepo #413, resserrée par P1.4) | **Abandonnée**, parité Android (#1183) | Le login de ce coffre échoue avec `AppError.cryptoUndecryptableBubblesMasterKey`, dans l'app et dans AutoFill (D42, BMK-PARITY) (ajoutée le 2026-10-05, révision 3.1). |
| Réenregistrement de `mk`/`smk` après un changement de mot de passe | Conservée (divergence) | Android désactive la biométrie du coffre (D8, audit Q17) (ajoutée le 2026-10-05, révision 3.1). |
| UserDefaults `"Storage"` hors app group | Conservée pour le global | Les clés par coffre passent dans `RSafe`. |
| Realms ouverts après authentification seulement | Adaptée a minima (imposé) | Le Realm data est ouvert au lancement. search, bubbles et import sont ouverts à la première session du processus et ne sont plus déchargés au verrouillage. |
| État transitoire d'autolock (`st`, `csid`, `bimd`, `filesAutolock`) | Adaptée a minima | Slot unique, effacé si le coffre ouvert diffère. `st` n'est plus persisté. |
| Dossiers plats `filesStorage`, `icons` | Conservée | Seule la suppression devient par coffre. |
| Purge de la corbeille par coffre | Conservée (divergence) | Divergence imposée (clé du coffre requise), parité sur le délai et le résultat visible : Android purge tous les coffres au lancement (`removeOldItems`) ; iOS purge à l'ouverture de chaque coffre (`clearDeletedSafeItems(delay:)`), car il faut sa clé pour déchiffrer `encKind` et supprimer ses fichiers. Les éléments expirés d'un coffre fermé restent jusqu'à sa prochaine ouverture, sans être montrés. Audit Q11, BIN-PURGE, adoptée par défaut (2026-10-05), objection possible (ajoutée le 2026-10-05, révision 3.1). |
| Cache de vignettes par processus + `DataCache` Nuke | Conservée | Purge par `fileId` et `removeAll` du cache Nuke à la suppression d'un coffre. |
| Sauvegardes visibles dans `Documents` et sur iCloud Drive | Emplacements conservés, attribution adaptée | Attribution par `RBackupRecord` (point a). |
| Spotlight, domaine = bundle id | Conservée | Seul l'effacement global devient une suppression par les ids d'items du coffre. |
| App et AutoFill sur les mêmes fichiers Realm | Conservée | Les blocs de migration restent déterministes, sans état local au processus. |
| « Reset application » en DEV **et** Plus | Adaptée | La suppression des fichiers est réservée à DEV, le reset Plus passe en place (D43). |
| Pile Room KMP dormante | Conservée dormante | Hors périmètre, fermé (D1). |

**Liste exhaustive des changements de stockage imposés** :
1. Sels, token, `bmk`, options et clés UserDefaults par coffre passent dans `RSafe`.
2. Le Realm data est ouvert avant le login, dans l'app et dans AutoFill. « Bases ouvertes » est séparé de « coffre prêt ».
3. Des colonnes `safeId` et de vrais `migrationBlock` : data 6, search 4, bubbles 4.
4. Les wipes globaux deviennent par coffre : `deleteAllItems`, `deleteAllSearchIndex`, `deleteAllBubblesData`, `Thumbnails.deleteAll`, `deleteAllSearchableItems` (par ids d'items), l'élagage des sauvegardes. `deleteDatabase` est limité au reset DEV.
5. L'import régénère toujours les ids.
6. `RBackupRecord` sert d'attribution des sauvegardes, écrit dès R-A (point a). C'est un type global, lu avec un `safeId` explicite ou en entier (BACKUP-RECORD-GLOBAL) (amendée le 2026-10-05, révision 3.1).
7. `RMigrationState` porte l'état de migration et les pierres tombales de suppression (point a).
8. Les fichiers transitoires d'autolock sont rattachés à leur session.
9. La résolution des noms de fichiers Realm devient stricte, Realm par Realm : plus de repli silencieux vers `"db"`, plus de création quand un fichier Realm orphelin existe, création d'un nom manquant sinon.
10. Le reset Plus passe en place.

### 3. Modèle de stockage cible

| Realm | Type | Classement | Champs nouveaux / changés | Équivalent Android |
|---|---|---|---|---|
| data (v6) | `RSafe` | **global** (la table des coffres) | voir section 4 | `RoomSafe` |
| data | `RMigrationState` (nouveau, singleton `id = 0`) — *acceptée, point a* | **global** | `bootstrapVersion`, `legacyPurgeVersion`, `backupsAttributed`, `legacyStale`, `deletedSafeIds: List<String>` (pierres tombales) | DataStore + `Safe.version` |
| data | `RBackupRecord` (nouveau) — *acceptée, point a* | **global** (`UnscopedRealmObject`, sans filtrage automatique : toute lecture passe un `safeId` explicite, ou lit toute la table pour D20) (amendée le 2026-10-05, révision 3.1) | `id` = `"<location>:<fileName>"` (clé primaire composite), `fileName`, `safeId` (indexé), `location` (local \| iCloud), `createdAt` | `RoomBackup` |
| data | `RSafeItem` | **par coffre, direct** | `@Persisted(indexed: true) safeId: String` | `RoomSafeItem.safe_id` |
| data | `RSafeItemField` | hérité via `itemId` | aucun | `SafeItemField` (jointure) |
| data | `RSafeItemKey` | hérité via `id` (= id de l'item) | aucun | `SafeItemKey` (jointure) |
| search (v4) | `RIndexWordEntry` | **par coffre, direct** (le parent est dans le Realm data) | `safeId` indexé | `IndexWordEntry.safe_id` |
| search | `RSearchQuery` | **par coffre, direct** | `safeId` indexé | `RecentSearch` (clé `hash, safe_id`) |
| bubbles (v4) | `RContact` | **par coffre, direct** | `safeId` indexé, correction du mapping `RContact.swift:62` | `RoomContact.safe_id` |
| bubbles | `RSentMessage` | **par coffre, direct** | `safeId` indexé | `RoomSentMessage.safe_id` |
| bubbles | `RContactLocalKey` | hérité via `contactId` | aucun | `ContactKey` |
| bubbles | `REncConversation` | hérité via `id` (= contact) | aucun | `DoubleRatchetConversation` |
| bubbles | `REncHandShakeData` | hérité via `conversationLocalId` | aucun | `HandShakeData` |
| bubbles | `RSafeMessage` | hérité via `fromContactId` (optionnel, prédicat `%K IN %@`) | aucun | `Message` |
| bubbles | `REnqueuedMessage` | **global** | aucun. Corriger `?? -1 + 1`, émettre le plus ancien (`min(id)`), s'abonner paresseusement | `EnqueuedMessage` |
| bubbles | `REncDoubleRatchetKey` | **global** (orphelin accepté à la suppression d'un coffre, comme sur Android) | aucun | `DoubleRatchetKey` |
| import (v2) | 7 classes `*Import` | **transit**, sans `safeId` | aucun. Le coffre cible est capturé au début de l'import, puis écrit au commit | `ImportCacheDataSource` (en mémoire) |

**Propriété des fichiers** (D35, *acceptée, point b*) : aucune table de propriété en v1. Les icônes se rattachent au coffre via `RSafeItem.iconId`. Les fichiers du coffre ouvert se retrouvent en déchiffrant ses champs, puis leur liste est figée dans `RSafe.pendingDeletionFileIds` au début de la suppression. `RSafeFile(fileId, safeId)` ne sera ajouté que si l'auto-destruction, le mode panique ou la sauvegarde d'un coffre fermé entrent dans le périmètre.

### 4. Schéma `RSafe` (Realm data, v6), résumé (amendée le 2026-10-02, révision 3)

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
    @Persisted var pendingDeletionFileIds: List<String>     // journal figé au début de deleteSafe (D35, point b)
    @Persisted var searchIndexNeedsRebuild: Bool            // reprise après crash d'un changement de mot de passe
    @Persisted var settings: RSafeSettings?                 // seul EmbeddedObject de Storage, supprimé avec le parent
}
```

`panicCryptoToken` est retiré (D27). `encBubblesMasterKey` devient optionnel. `appVisit: RAppVisit?` est retiré : ses deux flags rejoignent `RSafeSettings`.

**`RSafeSettings`** (seul `EmbeddedObject` de Storage, enums stockés en chaînes brutes, dates optionnelles). Chaque propriété porte le nom de la clé iOS existante, pour que B2 soit une copie 1:1 et que les getters actuels gardent leur sémantique (sources legacy et getters : [révision 3](../ios-multi-safe/PRD-rev3.md), §2.4) :
- autolock et presse-papier : `inactivityAutolockOption`, `byChangingAppAutolockOption`, `clearPasteboardOption` ;
- vérification du mot de passe : `passwordVerificationOption`, `lastPasswordVerificationDate` ;
- proximité : `proximityLockOption` (par coffre selon D41, *acceptée, point d*) ;
- sauvegardes : `autoBackupIsEnabled`, `autoBackupICloudIsEnabled`, `autoBackupLocalIsEnabled`, `autoBackupFrequencyOption`, `lastAutoBackupDate`, `lastManualBackupDate` ;
- affichage : `itemsSortingOption`, `itemsDisplayOption` ;
- Bubbles : `bubblesResendMessageDelay` (millisecondes), `messageEncryptionPreviewEnabled`, `userHasStartedUsingBubbles`, `unknownMessageSharingStatusAlertHasBeenPresented` (ces deux derniers remplacent `RAppVisit`) ;
- propres à iOS : `fetchIconLabelIsEnabled`, `createItemFromPasteboardOptionEnabled`, `isSpotlightAuthorized`, `showSpotlightItemIdentifier`, `dontRemindShareAlert` (sens inverse du `displayShareWarning` d'Android : B2 copie la valeur iOS telle quelle) ;
- cartes : `hideAutoBackupAdvice`, `hideDiscoverBubbles`, `hideIndependentSafesInfo`, `lastNoBackupWarningDismissDate`, `lastNoPasswordVerificationWarningDismissDate` ;
- suivi de migration : `userDefaultsImported`.

**Pas de `RAppVisit` ni de `CtaState`.** « Visite » est un concept Android qu'iOS n'a pas : les deux flags correspondants (Android : `hasDoneOnBoardingBubbles`, `hasSeenDialogMessageSaveConfirmation`) sont sur iOS de simples flags d'`AppRepository`, et rejoignent le groupe Bubbles de `RSafeSettings` sous leurs noms iOS. Les cartes gardent la forme iOS, des booléens `hide…` et des dates de masquage : le `preventionWarningCta` unique d'Android fusionnerait deux dates iOS. Les getters des dates `lastNo…DismissDate` et `lastManualBackupDate` renvoient `.distantPast` pour `nil`, la sentinelle utilisée aujourd'hui.

**Restent globaux** (UserDefaults `"Storage"` ou leurs fichiers) : `isFirstInstallDone`, `firstInstallDoneDate`, `passwordGeneration*`, `forceUpgradeData`, `currentAppLanguage`, les compteurs de traduction, de soutien et de note, `bubblesMessageQueue`, `isHapticEnabled`, `isFileSystemIcloudBackupAuthorized`, `proximityLockSnackBarDisplayCount`, `safeMessagesOrderMigrated` (garde de l'étape V1→V2), `isPasswordVerificationDelayInMinutes` (DEV et Plus) et l'override DEV de `multiSafeUI`.

**Lecture et écriture de `RSafe`** (ajoutée le 2026-10-05, révision 3.1) :
- `RSafeSettings.toAppModel()` ne lève jamais sur une valeur d'enum inconnue : il rend la valeur par défaut du réglage et logge le cas sans id. Un réglage illisible ne bloque ni la boucle de login, ni les lectures d'avant login (D14). Leçon Android #1147, où un `valueOf` en échec rendait tous les coffres inaccessibles (audit ST1, bloquant P2).
- `RSafe` et `RSafeSettings` ne changent que propriété par propriété, dans `write(for:_:)` ou `updateIfExists`, avec relecture dans l'écriture. L'upsert d'un `RSafe` entier est réservé à `save(newSafe:)`, et l'objet embarqué n'est jamais remplacé en bloc. La ligne a plusieurs écrivains (première `encBubblesMasterKey` en *compare-and-set*, `updateLastOpened` et date de vérification dans AutoFill, réglages dans l'app, `searchIndexNeedsRebuild`) : un upsert depuis un modèle en cache les écraserait. Leçons Android #1156 et monorepo #440 (audit ST2, bloquant P2).

### 5. Cycle de vie du stockage

- **Realm data** : ouvert au lancement de l'app et d'AutoFill par `openDataDatabaseIfNeeded()` (idempotent, sous verrou), jamais depuis un initialiseur statique.
- **search, bubbles, import** : configurés à la première ouverture de session du processus par `openSessionDatabasesIfNeeded(_:)`. AutoFill n'ouvre que search. Avant la première session, un accès lève `storageNoDatabaseConfigurationLoaded`, comme aujourd'hui.
- **Publication après warm-up** : une configuration n'est visible par `getRealm` qu'après la migration et la première ouverture, faites hors du main thread. Une configuration publiée n'est plus jamais remise à nil dans le processus. Les Realms ne sont fermés qu'au reset DEV complet.
- **Session** : `SafeSessionManager` (module Storage, `Modules/Storage/Storage/Session/SafeSessionManager.swift`, `public static let shared` et `internal init()` pour les tests) garde `currentSafeId` et `lastSafeId` en mémoire, sous `OSAllocatedUnfairLock`. `load(safeId:)` fonctionne en *compare-and-set* et lève `storageSafeAlreadyLoaded`, `clear()` conserve `lastSafeId`, et les ids sont en minuscules. UseCases n'importe pas Storage : la session lui est exposée par `SafeRepository` (`currentSafeId`, `currentSafeIdPublisher`, `lastSafeId`, `loadSafe(id:)`, `unloadSafe()`). C'est le `CurrentSafeHolder` de la première version de cet ADR, renommé selon la convention `XxxManager.shared` de Storage (amendée le 2026-10-02, révision 3). `load(safeId:)` rend le `lastSafeId` d'avant le chargement : toute comparaison « coffre différent du précédent » (zone de transit, brouillons, `prepareReveal`) se fait sur cette valeur capturée, jamais sur `lastSafeId` relu après le chargement. Elle vaut `nil` au premier login de chaque processus, ce qui compte comme « coffre différent » et ne purge que ce que le lancement a déjà purgé (audit SE1, bloquant P2) (ajoutée le 2026-10-05, révision 3.1).
- **Refus d'un Realm** (ajoutée le 2026-10-05, révision 3.1) : le refus Realm par Realm de P1.10 (`storageOrphanRealmFile`, `storageUnreadableDatabaseName`) est enregistré sous le même verrou que la publication de la configuration, exposé Realm par Realm dans `databasesState` (par exemple `.refused(cause)`), et jamais effacé par `closeSession` ni par une ouverture de session suivante (audit ST3, bloquant P2). Un refus permanent du Realm data au lancement mène à `.recovery` (D17).
- **Échec fermé au point de passage unique** : `getRealm(for:)` lève `storageSafeNotLoaded` pour un type propre à un coffre en `.current` quand aucune session n'est ouverte.
- **Publishers** : ils capturent le `safeId` à l'abonnement et n'émettent que tant que la session est sur ce coffre.

### 6. Filtrage centralisé : `SafeScope` et convention `…AllSafes` (amendée le 2026-10-02, révision 3)

```swift
public enum SafeScope: Sendable, Equatable { case current, safe(String) }
public protocol UnscopedRealmObject: Object {}                   // RSafe, RMigrationState, RBackupRecord, REnqueuedMessage, REncDoubleRatchetKey, 7 *Import
public protocol SafeOwnedObject: Object { var safeId: String { get set } }  // RSafeItem, RIndexWordEntry, RSearchQuery, RContact, RSentMessage
public protocol SafeOwnedChildObject: Object {
    associatedtype Parent: SafeOwnedObject
    static var parentIdProperty: String { get }  // "itemId" | "id" | "contactId" | "conversationLocalId" | "fromContactId"
}
```

`RBackupRecord` porte une colonne `safeId` mais n'est **pas** un `SafeOwnedObject` : aucune de ses lectures n'est filtrée par la session. Chaque appel passe un `safeId` explicite (élagage, suppression d'un coffre, nettoyage des orphelins) ou lit toute la table (D20 : un fichier sans enregistrement est « sauvegarde antérieure » ; réconciliation sur les fichiers réels). Validée (Nicolas, 2026-10-05), BACKUP-RECORD-GLOBAL (amendée le 2026-10-05, révision 3.1).

Règles :
1. **Un seul point de passage privé**, `scopedResults(type, scope, realm)`. Un type direct renvoie `filter("safeId == %@")`. Un type enfant lit d'abord les ids de ses parents dans le même Realm, puis renvoie `filter("%K IN %@", parentIdProperty, ids)`. Le `.where(filter)` et le tri existants s'enchaînent ensuite sans changement.
2. **`scope: SafeScope` est obligatoire, sans valeur par défaut**, sur les surcharges `SafeOwnedObject` et `SafeOwnedChildObject` de `getAll`, `getFirst`, `publisher`, `countPublisher`, `update`, `deleteAll` et `doesContain`. Les surcharges sans `scope` sont contraintes par `where AppModel.RModel: UnscopedRealmObject` : le compilateur garantit que chacun des 121 appels propres à un coffre (plus 4 appels de cycle de vie) choisit son périmètre. L'étiquette `scope:` est confirmée. `SafeScope` ne sort pas de Repositories, seul module qui appelle `RealmManager` : aucune signature `UseCase` ne l'expose, ce qui évite la confusion avec `CoreCrypto.Scope`, le paramètre `scope:` de `CoreCrypto.decrypt` que les UseCases utilisent déjà (amendée le 2026-10-02, révision 3).
3. **Tout code en arrière-plan ou différé reçoit un `safeId` explicite** (`.safe(id)`), jamais `.current`.
4. **Accès par clé primaire** : on vérifie après lecture que la ligne (ou son parent) appartient au coffre. Une ligne d'un autre coffre est traitée comme absente en lecture et ignorée en suppression, avec une `assertionFailure` en DEBUG et un log sans id (D40).
5. **`save`** renseigne ou vérifie `safeId`, et lève `storageCrossSafeWrite` si une ligne de même clé primaire, ou le parent d'un enfant, appartient à un autre coffre. La transaction est annulée. `update(forKey:)` refuse `safeId` et la clé du parent.
6. **Convention `…AllSafes`** : toute opération volontairement transverse porte ce suffixe. Il s'applique aux vrais équivalents iOS des API Android `@CrossSafeData` : `FileRepository.getAllEncryptedFileUrlInStorage()` devient `getAllEncryptedFileUrlsAllSafes()`, `SafeItemIconRepository.getAllIconsUrls()` devient `getAllIconsUrlsAllSafes()`, et `regenerateItemsIds` utilise `getAllItemIdsAllSafes()` et `getAllFieldIdsAllSafes()`. L'import Bubbles ajoute `ContactRepository.getAllContactIdsAllSafes()` et `SafeMessageRepository.getAllMessageIdsAllSafes()` (méthodes Swift seulement, hors de l'interface KMP), pour tirer des ids sans collision sur tous les coffres. Pour éviter toute confusion avec ce suffixe, la lecture de la table des coffres s'appelle `getAllSafesByOpeningOrder()`. Ces opérations ne servent qu'à la régénération des ids, à la reprise de suppression, au nettoyage des orphelins et au reset DEV. `@_spi(CrossSafe)` reste optionnel (D37). Le template de PR iOS vérifie cette convention (amendée le 2026-10-02, révision 3).
7. **Transactions** : le point d'entrée transactionnel `RealmManager.write(for:_:)` passe au bloc un `RealmManager.Transaction`, lié au Realm du type passé en `for:`, jamais le `Realm` brut. Pour un type `UnscopedRealmObject`, la transaction expose `get`, `getAll`, `save`, `update` et `delete` sans `scope:`. Pour un type `SafeOwnedObject` ou `SafeOwnedChildObject`, elle expose `getAll`, `update`, `save` et `deleteAll` avec `scope:` obligatoire, qui passent par `scopedResults` et appliquent les règles 4 et 5. Un accès à un type d'un autre Realm lève. Le point de passage unique de la règle 1 reste donc vrai dans une transaction. Cas d'usage : `save(newSafe:)`, `updateLastOpened(id:)`, `deleteSafe(id:)`, `updateCrypto(…)`, la cascade de suppression d'un contact (amendée le 2026-10-02, révision 3).

### 7. Versions de schéma Realm

| Realm | `develop` | Branche `feature/ios/prepare-multi-safe` | Cible | Contenu du `migrationBlock` | Phase |
|---|---|---|---|---|---|
| data | 4 | **5, branche uniquement, jamais publié** (`RSafe` brouillon) | **6** (on saute 5) | `if old < 6` : `RSafeItem.safeId = migratedSafeId` ; `if old == 5` : `deleteData(forType: "RSafe")` | P2 |
| search | 3 | 3 | **4** | tampon du `safeId` sur `RIndexWordEntry` et `RSearchQuery` | P2 |
| bubbles | 3 | 3 | **4** | tampon du `safeId` sur `RContact` et `RSentMessage`, avec la correction de `toAppModel` **dans le même build** | P1 #10, sur la branche d'intégration (amendée le 2026-10-02, révision 3) |
| import | 2 | 2 | **2** (inchangé) | aucun (zone de transit) | — |

Règles :
- **Jamais de downgrade.** Un build plus ancien refuse un fichier dont la version de schéma est supérieure à la sienne. Aucun downgrade TestFlight n'est fait de part et d'autre de data 6, search 4 ou bubbles 4, et les testeurs en sont prévenus. **Data 5 est déjà concerné** : un appareil qui a lancé un build de la branche ne peut plus ouvrir son Realm data avec `develop` ou le build App Store (v4). Les builds de la branche ne doivent donc jamais atteindre un testeur susceptible de revenir au build App Store.
- **Un `migrationBlock` n'écrit que la constante** `migratedSafeId`. Il n'accède ni aux fichiers, ni au keychain, ni aux UserDefaults, ni à un autre Realm (`RSafe #1` n'existe pas encore quand il s'exécute), et il ne lève aucune exception.
- Toute étape de migration déclare les processus où elle peut tourner (`.anyProcess` ou `.appOnly`).

### 8. Modèle de menace

**Ce qu'on protège** : le contenu de chaque coffre, et le déni plausible de l'existence des autres coffres (parité Android : aucune liste, aucun nombre ni aucun nom de coffre dans l'UI).

**Expositions acceptées et documentées** (décision 4, D2, R15), équivalentes à Android sans SQLCipher :
1. **Realm data lisible en clair au niveau fichier.** Sans mot de passe, un attaquant qui accède aux fichiers de l'app group peut lire le nombre de lignes `RSafe` (donc de coffres), leurs réglages et flags de visite, `openingOrder`, `createdAt`, `version`, le propriétaire biométrique, les colonnes `safeId`, les ids d'items et `iconId`, les `RBackupRecord` (quel fichier de sauvegarde appartient à quel coffre) et, pendant une suppression, `RSafe.pendingDeletionFileIds` : ce journal écrit en clair le lien `fileId` ↔ coffre, qu'Android s'interdit de stocker (#1088). Il est transitoire, supprimé avec la ligne `RSafe` à la fin de la suppression, et aucun log, nom de fichier ni entrée Spotlight n'en dérive (audit ST4) (amendée le 2026-10-05, révision 3.1). Seuls les champs chiffrés (contenu des items, matériel crypto enveloppé) sont protégés. Les Realms search et bubbles exposent de même leurs colonnes `safeId`.
2. **Spotlight.** Le `domainIdentifier` reste le bundle id, et les ids d'items (en clair) sont les `uniqueIdentifier`. Aucun `safeId` n'entre dans l'index système. L'indexation est un réglage par coffre, désactivé pour un nouveau coffre. Sa désactivation supprime les ids du coffre, et un tap vers un item hors du coffre chargé ne fait rien (D19).
3. **Sauvegardes visibles** dans `Documents` (`UIFileSharingEnabled`) et sur iCloud Drive (`NSUbiquitousContainerIsDocumentScopePublic`). Leur nombre et leurs dates sont visibles. Les noms de fichiers portent un suffixe aléatoire, jamais le `safeId`. L'attribution n'existe que dans le Realm data (D20). Un fichier envoyé sur iCloud Drive par un autre appareil du même identifiant Apple n'a pas d'enregistrement sur cet appareil : il y est « sauvegarde antérieure », visible de tous les coffres et jamais élagué, selon D20 (amendée le 2026-10-02, révision 3). Exception : les fichiers iCloud présents lors de l'attribution des sauvegardes existantes (P3.6 et sa reprise en P9) sont tous attribués au #1, y compris ceux d'un autre appareil, qu'on ne distingue pas par le nom. Ils deviennent élagables et supprimables avec #1, comme sur Android (`RoomMigration12to13.migrateBackup`). Notion Q6, adoptée par défaut (2026-10-05), objection possible (amendée le 2026-10-05, révision 3.1).
4. **Durée du login et de la vérification d'unicité** (EXPO-TIMING). Le login par mot de passe et `isPasswordAlreadyUsed(_:)` font une dérivation PBKDF2 par coffre, dans l'ordre d'`openingOrder`, jusqu'au premier qui correspond (D11). La durée croît donc avec le nombre de coffres et avec la position du coffre ouvert dans `openingOrder`, et qui observe l'écran peut les en déduire. C'est la parité Android (`MigrationGetSafeCryptoUseCase`), et D11 n'est pas rouverte. Les durées sont mesurées en P12 (5 coffres sur le plus ancien appareil iOS 16.4 : mot de passe faux, coffre en première position, coffre en dernière position) et reportées ici. L'atténuation (dériver pour tous les coffres, ou compléter jusqu'à la durée de N dérivations) est prévue après la v1 (P13), avec Android (amendée le 2026-10-02, révision 3).

**Mitigations** : aucun `safeId` dans les noms de fichiers, dans l'index Spotlight ni dans les logs. `st` n'est plus persisté (il est en clair depuis `4af4234a2`). L'isolation fonctionnelle (P8) est obligatoire avant l'ouverture du flag `multiSafeUI`, avec des tests à coffres cachés.

**Hors périmètre** : le sur-chiffrement des fichiers (décision 4).

### 9. Règles de logs

- **Aucun `safeId`, aucun nombre de coffres et aucun ordre d'ouverture** dans les logs, côté Swift (`log(type:level:message:)`) comme côté KMP (Crashlytics compris).
- Pas de `print` (règle SwiftLint `disable_print`).
- Les cas anormaux (accès par clé primaire vers un autre coffre, `RSafe` à la crypto corrompue exclu de la boucle de login, `bmk` indéchiffrable) sont loggés **sans id**.
- Tout diagnostic, actuel ou futur, se limite au coffre courant : jamais de listing de `filesStorage/`, `icons/`, `db/` ou `Documents/backups`, ni de compte propre à un autre coffre (audit DO4, leçons monorepo #313 et #325) (ajoutée le 2026-10-05, révision 3.1).
- Le panneau debug du sign-in passe en DEV seulement et n'affiche plus aucun nom de fichier (P12). Un audit des logs est fait en P12.

### 10. Politique de rollback

- **Correction uniquement en avant.** Le force-upgrade (`UseCase+ForceUpgrade.swift:36`) est le levier principal.
- **`multiSafeUI` est un flag local.** Le désactiver dans un build correctif ne fait que masquer les points d'entrée. La boucle de login, la reprise des suppressions et l'isolation continuent de fonctionner pour les coffres déjà créés.
- **Downgrade impossible** au-delà de data 5 (builds de branche), data 6, search 4 ou bubbles 4 (section 7).
- **Sources legacy** : tant qu'elles existent, elles permettent de rejouer B1 (action DEV, ou correctif qui remet `bootstrapVersion` à 0 si `RSafe #1` est incohérent), **seulement si `legacyStale` est faux**. Sinon, la réparation passe par un correctif qui lit `RSafe #1`. Elles ne permettent pas de revenir à un build antérieur à R-A.
- **Pas de levier distant de feature flagging** (point c rejeté) : `app-maintenance.lunabee.studio` sert au force-upgrade (et, côté iOS, au JSON des produits IAP), pas à couper une fonctionnalité. Parité Android : aucun flag distant.

### 11. Compatibilité des archives

- **`OneSafeArchive.proto` (`oneSafe6_common/archive/proto/OneSafeArchive.proto`) est inchangé** (D32).
- Une archive ne contient que le coffre courant. L'export et la sauvegarde utilisent le sel, le token et la `bmk` du `RSafe` courant, et sont refusés sans session.
- L'import se fait vers le coffre courant : le coffre cible est capturé au début, les ids sont **toujours** régénérés, et le `safeId` cible est écrit au commit. Le mode *Replace* et le wipe Bubbles sont limités au coffre courant, et les ids de contact sont remappés (D21).
- **Pas de détection de la provenance d'une sauvegarde importée** : on ne cherche pas de quel coffre vient une archive. Elle ne porte aucun `safeId` (D32) ; seul un fichier encore présent dans `Documents/backups` ou dans le conteneur iCloud pourrait être reconnu par `RBackupRecord`, et Android ne le fait pas. Déni plausible et parité (spec A23, Notion Q3, adoptée par défaut (2026-10-05), objection possible) (ajoutée le 2026-10-05, révision 3.1).
- Des tests croisés iOS ↔ Android sont faits en P7, P8 et P12 (R19).

### 12. Realms de test

- **Les Realms de test sont des instances des quatre configurations existantes** (data, import, search, bubbles), sur un dossier temporaire ou un `inMemoryIdentifier`. Aucun test ne crée un nouveau schéma, une nouvelle configuration ni un nouveau fichier de base.
- `oneSafeTests` (sans hôte) exécute la logique et **tous** les tests Realm. `oneSafeHostedTests` (hébergée par `oneSafeDev`) est **réservée au keychain réel** : aucun test n'y ouvre un Realm ni n'écrit sous `<app-group>/db` (D28, R24).
- La racine injectable de `RealmManager` et `FileDirectoryManager` passe par un initialiseur `internal`, utilisé via `@testable import`. Le singleton public reste fixé sur l'app group.
- À partir de P4, chaque test tourne avec 0 à 2 coffres cachés en plus, insérés directement dans le Realm par un `TestSafeSeeder`.

### 13. Exception D43 : seul le reset DEV supprime des fichiers Realm

- `deleteDatabase()` est réservé au reset **DEV** complet (`#if DEV`, qui finit par `fatalError`). C'est la **seule** exception à la règle « aucun effacement global ».
- Le reset **Plus** et la récupération font des suppressions en place : `realm.deleteAll()` dans une écriture, Realm par Realm, en gardant les fichiers de noms.
- Aucune variante livrée ne supprime donc un fichier Realm en fonctionnement, même quand AutoFill tient les Realms ouverts. C'est ce qui fonde l'absence de baux AutoFill.

### 14. Table des décisions D1 à D46

« Verdict » reprend la réévaluation du PRD (§7.1) ; « Nouvelle (A) » désigne les décisions propres à l'option A (§7.2).

| # | Sujet | Verdict | Décision retenue (résumé) | Statut |
|---|---|---|---|---|
| D1 | Stockage | Réécrite | Option A, imposée. Room KMP reste dormante et fermée. Le statut communautaire du SDK Realm est noté (Contexte). | Acceptée |
| D2 | Table des coffres et déni plausible | Réécrite | Pas de registre : la table `RSafe` est dans le Realm data. Nombre de coffres et réglages lisibles sur disque : exposition acceptée, équivalente à Android sans SQLCipher. | Acceptée |
| D3 | Propriétaire de la session | Conservée | `SafeSessionManager` en Swift, dans Storage (le `CurrentSafeHolder` de la première version, renommé), exposé à UseCases par `SafeRepository`. KMP le voit via `BubblesSafeRepository`. `:domain` n'est pas exporté (amendée le 2026-10-02, révision 3). | Acceptée |
| D4 | Id du coffre migré | Conservée, obligatoire | Constante minuscule `d6cdd485-7171-46f3-8739-4401ad9d984b`, `Safe.migratedSafeId` (`public extension Safe`, `Modules/Model/Safe.swift`, visible de Storage, Repositories et UseCases), écrite par les `migrationBlock`. `StorageConstant` n'existe pas, et `BubblesSafeRepositoryImpl.mainSafeId` disparaît. Les nouveaux coffres reçoivent un UUID aléatoire en minuscules (amendée le 2026-10-02, révision 3). | Acceptée |
| D5 | Format de l'id de coffre | Conservée | `String` hex avec tirets, en minuscules (`UUID().uuidStringV4`), comme tous les ids iOS : pas de type `SafeId`. Conversion `KotlinUuid` seulement à la frontière KMP, par `.companion.parse(uuidString:)` et `.toHexDashString()` (amendée le 2026-10-02, révision 3). | Acceptée |
| D6 | Branche | Réécrite | Branche d'intégration conservée. Annulation du renommage `_LEGACY`, sans shim. P1 part en PR vers la branche d'intégration `feature/ios/prepare-multi-safe`, une PR par tâche, comme #536 : `develop` ne compile pas sous Xcode 27 sans #536, et `Safe.migratedSafeId` vit dans `Modules/Model/Safe.swift`, absent de `develop`. Décision BR-P1 (amendée le 2026-10-02, révision 3). Après R-A, travail sur `develop` derrière `multiSafeUI`. La branche `origin/feat/macos-target` n'est jamais mergée dans la branche d'intégration : la gate NO-KMP ne tient que si ses changements KMP arrivent par `develop`. Si elle arrive sur `develop` avant P3, P3.1 et P3.2 sont rebasées sur son `AppBootstrap` (audit Q16, coordination, décision de Nicolas) (amendée le 2026-10-05, révision 3.1). | Acceptée |
| D7 | Releases | Réécrite | R-A (fin P7) : mono-coffre. R-B (fin P12) : flag ouvert et purge legacy déclenchée par l'état de l'appareil. R-A+1 et R-B+1 disparaissent. | Acceptée |
| D8 | Biométrie | Conservée | Propriétaire unique, suppression avant ajout, ré-enregistrement après le commit du changement de mot de passe, clé vérifiée contre le `cryptoToken` avec auto-réparation, prompt automatique si `isBiometrySignInAvailable()` (un coffre est propriétaire et la biométrie est disponible) ; `isBiometryActivated()` veut dire « le coffre courant est propriétaire » (amendée le 2026-10-02, révision 3). **Divergence** : après un changement de mot de passe, iOS réenregistre `mk`/`smk` pour le coffre propriétaire (`UseCase+Crypto.swift:133-137`, repris par P6.4), alors qu'Android désactive la biométrie du coffre (`ChangePasswordUseCase` écrit `biometricCryptoMaterial = null`, action DEV alignée par le monorepo #547). Audit Q17, adoptée par défaut (2026-10-05), objection possible (amendée le 2026-10-05, révision 3.1). | Acceptée (tech) — confirmation PO attendue |
| D9 | Clé d'index | Conservée | Dérivée par coffre (`RSafe.searchIndexSalt`). Alignement sur Android après la v1. | Acceptée |
| D10 | Changement de mot de passe | Abandonnée → remplacée | Une écriture du Realm data (sels, token, `bmk`, clés, date de vérification, `searchIndexNeedsRebuild = true`, `legacyStale = true` pour #1), puis une écriture search, puis le drapeau remis à false. Au login, un drapeau encore posé déclenche la reconstruction de l'index du coffre. | Acceptée (*) |
| D11 | Ordre du login | Conservée | Dernier ouvert en premier, arrêt au premier coffre qui correspond. | Acceptée |
| D12 | Création | Conservée | Crypto en attente et unicité à l'étape mot de passe. Persistance à l'apparition de Félicitations, sous assertion d'arrière-plan. Reprise : id du coffre généré une fois par le view model, `createSafe` tout-ou-rien (`mk`/`smk` écrits avant l'écriture Realm et supprimés si elle échoue ; un `RSafe` déjà présent avec cet id compte comme un succès), un seul appel, bouton « Réessayer » sur échec, dès R-A pour l'onboarding. Audit CA1 et Q8, adoptée par défaut (2026-10-05), objection possible (amendée le 2026-10-05, révision 3.1). | Acceptée |
| D13 | Global ou par coffre | Conservée, amendée | Répartition de la section 4. `isFileSystemIcloudBackupAuthorized` et l'haptique sont globaux (*App wide*). La carte Bubbles (`hideDiscoverBubbles`, l'équivalent du `bubblesHomeCardCta` d'Android) va dans `RSafeSettings` (amendée le 2026-10-02, révision 3). | Acceptée (tech), sauf `proximityLockOption`, qui suit D41 — confirmation PO attendue |
| D14 | Réglages lus sans coffre chargé | Réécrite | `lastSafeId` en mémoire, sinon valeurs par défaut. Jamais `openingOrder == 0`. Pas d'`alsid`. Le repli vaut **en lecture seulement** : un getter par coffre ne lève jamais quand la ligne manque ou est invalidée (défaut, log du cas, leçon Android #1259), et un setter par coffre sans session lève `AppError.storageSafeNotLoaded` sans jamais écrire `RSafe(lastSafeId)`. Une écriture vers un autre coffre prend un `safeId` explicite. Ce point (audit SE3) est livré avec l'écriture de la date de vérification pour le coffre ouvert (audit SE2), sinon chaque login par mot de passe échoue. `lastSafeId` vaut `nil` au premier login de chaque processus, et ce `nil` n'est jamais « corrigé » par une relecture (audit SE1, section 5) (amendée le 2026-10-05, révision 3.1). | Acceptée |
| D15 | AutoFill avant l'app | Réécrite | AutoFill exécute la migration du Realm data et B1, et ne crée jamais de nom de Realm. Il refuse (« Ouvrez oneSafe pour terminer la mise à jour ») seulement si `dbn` manque, si `isObsoleteKeyStillExisting()`, si B1 échoue ou dans l'état #1133. Une `bmk` indéchiffrable n'est plus un refus « Ouvrez oneSafe », puisque l'app ne la répare plus : le login de ce coffre échoue avec `AppError.cryptoUndecryptableBubblesMasterKey`, comme dans l'app (D42) (amendée le 2026-10-05, révision 3.1). | Acceptée |
| D16 | Purge legacy | Réécrite | App seulement, après un déverrouillage réussi, si `bootstrapVersion ≥ 1`, `RSafe(#1).version ≥ 1` et B2 fait. Jamais `dbn`/`idbn`/`srch`/`bbls`, `mk`/`smk`, `filesStorage` ni `icons`. `st` est supprimé dès P1. | Acceptée (*) |
| D17 | Récupération | Réécrite | `.recovery` seulement si aucun `RSafe` n'existe, `bootstrapVersion < 1` et B1 conclut « crypto incomplète + données ». Wipe en place, puis `createSafe`. Un `RSafe` à la crypto corrompue n'est jamais supprimé automatiquement : il est exclu de la boucle de login. Un refus **permanent** du Realm data au lancement (`storageOrphanRealmFile`, `storageUnreadableDatabaseName`, par exemple après une restauration partielle où `dbn` manque et le fichier data existe) mène aussi à `.recovery` ; un échec transitoire garde « Réessayer » (D31). Rien n'est supprimé ni créé avant que l'utilisateur choisisse la récupération ; la récupération confirmée supprime les noms illisibles et tout fichier de `db/` qu'aucun nom ne désigne, puis crée les noms manquants (audit MI5 et Q15, adoptée par défaut (2026-10-05) ; amendée le 2026-10-09 par Nicolas, DATA-REALM-REFUSED-DETAILS : l'orphelin gardé était indéchiffrable dans le cas principal et ne pouvait jamais être nettoyé). « Crypto partielle + données → `.recovery` » est la parité avec `develop` depuis le monorepo #413 (`hasCryptoStateOnDisk()` exige `mslt`, `sislt` et `ct`) : question close (audit Q10) (amendée le 2026-10-05, révision 3.1). | Acceptée (*) |
| D18 | Zéro coffre | Amendée | R-A (flag fermé) : zéro coffre avec `isFirstInstallDone` → onboarding, jamais un sign-in sans « + ». R-B : sign-in avec « + » après la suppression du dernier coffre, à chaud comme à froid. La parité Android serait l'onboarding à froid. | Acceptée (d, 2026-09-29) |
| D19 | Spotlight | Réécrite | `domainIdentifier` inchangé (bundle id). Suppression par les ids d'items du coffre. Réglage par coffre, désactivé pour un nouveau coffre. Aucun `safeId` dans l'index système. | Acceptée (tech) — confirmation PO attendue |
| D20 | Sauvegardes | Amendée | `RBackupRecord` (clé composite `location:fileName`), rétention de 5 par coffre et par emplacement, suffixe aléatoire, écrit par `storeAutoBackup` dès R-A. Attribution des fichiers existants au #1. Fichiers non attribués jamais élagués et **visibles de tous les coffres** avec la mention « sauvegarde antérieure ». Fichiers attribués supprimés avec leur coffre, iCloud compris. Un fichier iCloud envoyé par un autre appareil du même identifiant Apple est « sauvegarde antérieure » dans tous les coffres (amendée le 2026-10-02, révision 3). `RBackupRecord` est global : lu avec un `safeId` explicite, ou en entier pour reconnaître les fichiers non attribués (BACKUP-RECORD-GLOBAL, validée par Nicolas le 2026-10-05). Les fichiers iCloud présents lors de l'attribution (P3.6 et sa reprise en P9) sont attribués au #1, ceux d'un autre appareil compris (section 8, Notion Q6, adoptée par défaut (2026-10-05), objection possible). **Divergence** : un fichier non attribué ne fait jamais taire l'avertissement de sauvegarde d'un coffre (dates par coffre), alors qu'Android le compte comme sauvegarde récente pour tous les coffres (`safe_id IS NULL`, #1210, #1258) (audit DO5) (amendée le 2026-10-05, révision 3.1). | Acceptée (a, d, 2026-09-29) |
| D21 | Import *Replace* | Réécrite | Ids toujours régénérés. Suppression définitive limitée au coffre courant. Wipe Bubbles du coffre courant et ids de contact remappés. L'alignement Android (corbeille + ajout) est optionnel. | Acceptée (tech) — confirmation PO attendue |
| D22 | Brouillons et `st` | Réécrite | Slot unique lié à la session, effacé au lancement et si le coffre ouvert diffère. `st` n'est plus persisté (P1). | Acceptée (tech) — confirmation PO attendue |
| D23 | AutoFill | Conservée | Pas de « + », pas d'`ASCredentialIdentityStore`, écran « aucun coffre ». | Acceptée |
| D24 | Hébergement UX | Conservée, complétée | `fullScreenCover` depuis le sign-in, sheet depuis Réglages, pas de « + » dans la LockedWindow. L'ordre des boutons de l'étape biométrie est à trancher par le design. | Acceptée, sauf l'ordre des boutons (design) |
| D25 | Textes | Conservée | `Strings.MultiSafe.*`, variante Face ID via Loco. | Acceptée |
| D26 | Suppression (UX) | Conservée | Dialogue de confirmation, loader bloquant, suppression puis navigation. | Acceptée |
| D27 | Périmètre v1 | Conservée, amendée | Exclus : auto-destruction, shake, widget panique, sauvegarde des coffres fermés, alignement des sous-clés, QuickType, `RSafeFile`. `panicCryptoToken` est retiré. | Acceptée (l'exclusion de `RSafeFile` suit D35) |
| D28 | Tests | Amendée | `oneSafeTests` (sans hôte, Realm sur dossier temporaire ou `inMemoryIdentifier`) + `oneSafeHostedTests` (hébergée, keychain seulement, aucun Realm), toutes deux dépendantes de `CompileKMP`. | Acceptée |
| D29 | Changement de mot de passe non atomique | Réécrite | Corrigé structurellement en P6 (une écriture), livré avec R-A. | Acceptée |
| D30 | Bugs Android à signaler | Conservée, complétée | Liste du §2 du PRD, plus `onMigrationDone` appelé avant le commit. Complétée par la liste de l'audit (Q14), tenue dans la [révision 3](../ios-multi-safe/PRD-rev3.md) : clé d'auto-destruction périmée après un changement de mot de passe (#1156), annulation biométrique qui efface la biométrie de tous les coffres (#1106), `IncomingShare` supprimés dans tous les coffres (monorepo #440), boucle `while` de `LoginAndMigrateUseCase` (#1183), `SentMessage` aux colonnes inversées jamais réparés (#1147), `AutoLockBackgroundUseCase.app()` qui lit le délai d'un coffre effacé (#1259). Nicolas la transmet : nous n'écrivons jamais nous-mêmes à l'équipe Android (amendée le 2026-10-05, révision 3.1). | Acceptée |
| D31 | Migration en attente | Réécrite | Un seul état `.bootstrapping`, avec « Réessayer ». La garde de migration porte sur `RMigrationState` et la clé primaire du #1, jamais sur « aucun `RSafe` ». | Acceptée (*) |
| D32 | Archives | Conservée | `OneSafeArchive.proto` inchangé. Une archive ne contient que le coffre courant. Tests croisés. | Acceptée |
| D33 | Conventions Swift | Conservée | iOS 16.4 et Swift 5 : `ObservableObject`/Combine, pas de `@Observable`. | Acceptée |
| D34 | Rollback | Amendée | Correction en avant, force-upgrade, pas de downgrade TestFlight de part et d'autre d'un changement de version de schéma. Pas de levier distant de feature flagging (point c rejeté, section 10). | Acceptée (politique) ; clé distante **rejetée** |
| D35 | Propriété des fichiers | Nouvelle (A) | Pas de `RSafeFile` en v1. Au début de `deleteSafe`, les `fileId` du coffre ouvert sont déchiffrés et figés dans `RSafe.pendingDeletionFileIds`, dans la même écriture que `pendingDeletion`. Un crash avant cette écriture laisse des fichiers orphelins chiffrés : de l'espace perdu, pas une fuite. | Acceptée (b, 2026-09-29) |
| D36 | Enfants : `safeId` hérité ou dupliqué | Nouvelle (A) | Hérité (parité Android), avec un filtrage en deux temps. Colonne dupliquée seulement si le spike (5 000 items / 25 000 champs) montre des `IN` trop lents. | Acceptée |
| D37 | Opt-in transverse | Nouvelle (A) | Suffixe `…AllSafes` + checklist de PR. `@_spi(CrossSafe)` seulement si le spike le valide. | Acceptée |
| D38 | Versions de schéma | Nouvelle (A) | data 6 (on saute 5 et on supprime les `RSafe` brouillons si `oldSchemaVersion == 5`), search 4, bubbles 4 (dès P1, sur la branche d'intégration selon BR-P1, avec `toAppModel` dans le même build), import 2 (amendée le 2026-10-02, révision 3). | Acceptée |
| D39 | Realms ouverts avant le login | Nouvelle (A) | Le Realm data seul, au lancement de l'app et d'AutoFill. search, bubbles et import à la première session du processus (AutoFill : search seulement), jamais fermés au verrouillage. Publication après warm-up hors du main thread. Garde #1133 : `RSafeItem` > 0 ou fichier Realm bubbles présent. La zone de transit d'import survit à un verrouillage (`closeSession` ne la purge pas, comme `ImportCacheDataSource` sur Android). Elle est purgée au lancement, à l'ouverture d'un coffre différent de `lastSafeId`, et à la fin, à l'échec ou à la fermeture de l'import. La finalisation vérifie son empreinte (coffre cible, nombre d'items et de contacts, gardés dans `ArchiveInfo`) avant toute suppression d'un *Replace*. Précision D39-STAGING (amendée le 2026-10-02, révision 3). | Acceptée |
| D40 | Accès par clé primaire vers un autre coffre | Nouvelle (A) | Lecture et suppression : ligne traitée comme absente, avec une assertion DEBUG. Écriture : erreur `storageCrossSafeWrite`, qui annule la transaction. | Acceptée |
| D41 | Proximité | Nouvelle (A) | Par coffre (réglage de sécurité de l'onglet « Ce coffre »), activée par `openSession` et désactivée par `closeSession`. L'alternative est de la garder globale dans `plo` (lue avant le login). B1 recopie `plo`. **Précisée le 2026-10-08** (décision de Nicolas, après la revue de fin de P5, [issue 06](../ios-multi-safe/issues/06-p5-session-authentification.md), lot 9) : la surveillance n'est active que tant qu'un coffre est déverrouillé (session ouverte, clés chargées) et que l'option n'est pas « jamais » ; hors session elle est coupée. À la fermeture, la coupure attend que le capteur soit découvert, car la couper capteur couvert rallumait l'écran juste après un verrouillage par proximité ; en arrière-plan, elle se fait tout de suite. Le lot 9 l'avait gardée après la fermeture ([issue 06](../ios-multi-safe/issues/06-p5-session-authentification.md), lot 9) ; ce choix est abandonné. | Acceptée (d, 2026-09-29) ; précisée le 2026-10-08 (Nicolas) |
| D42 | Écritures AutoFill et `bmk` | Nouvelle (A) | Mise à jour seule, lecture dans le bloc d'écriture, rien si la ligne ou le coffre a disparu ou est en `pendingDeletion`. **Ni AutoFill ni l'app ne remplacent une `bmk` existante** (parité Android #1183). Une `bmk` présente mais indéchiffrable fait échouer le login de ce coffre avec `AppError.cryptoUndecryptableBubblesMasterKey`, dans l'app comme dans AutoFill, à l'étape V0→V1 comme aux logins suivants ; elle n'est jamais régénérée. Seule une `bmk` absente est générée, comme aujourd'hui (install antérieure à Bubbles), et la première n'est écrite qu'en *compare-and-set*. Conséquence : un coffre dans l'état du monorepo #413 (changement de mot de passe interrompu entre le sel et la `bmk`) ne s'ouvre plus ; P6.4 (sels, token, `bmk` et clés en une seule écriture du Realm data) supprime cette cause. Remplace la régénération dans l'app introduite par #413 (BMK-PARITY, audit CR1 et Q2) (amendée le 2026-10-05, révision 3.1). | Acceptée ; parité `bmk` **validée (Nicolas, 2026-10-05)** |
| D43 | `deleteDatabase` et resets | Nouvelle (A) | `deleteDatabase` réservé au reset DEV. Reset Plus et récupération en place (section 13). | Acceptée |
| D44 | Performance de la migration search dans AutoFill | Nouvelle (A) | À mesurer sur une grosse fixture. En repli, AutoFill n'ouvre pas un Realm search en retard de schéma et liste les items sans recherche. | Acceptée |
| D45 | Pierres tombales | Nouvelle (A) | `deleteSafe` inscrit le `safeId` dans `RMigrationState.deletedSafeIds` dans son écriture initiale. Le nettoyage des orphelins ne balaie que ces ids, puis les retire. Jamais « tout `safeId` sans `RSafe` ». | Acceptée (*) |
| D46 | Sources legacy périmées | Nouvelle (A) | Dès que la crypto de `RSafe #1` diverge des fichiers, `legacyStale = true` est posé dans la même écriture, puis `mslt`, `sislt` et `ct` sont supprimés après le commit. Tout rejeu de B1 est refusé si `legacyStale`. Même règle pour la première modification de réglage après B2. | Acceptée (*) |

(*) Principe accepté. L'état correspondant vit dans `RMigrationState` : si le point (a) est refusé, seul son emplacement change, et la décision est relue en même temps.

### 15. Façade figée (P2.9, ajoutée le 2026-10-06)

Les noms ci-dessous sont figés à la fin de P2. Les phases suivantes les implémentent sans les renommer ; tout changement passe par un amendement de cette section. La table de correspondance entre Android et iOS est la table §3 de la [révision 3.1](../ios-multi-safe/PRD-rev3.md), adoptée ici par référence plutôt que recopiée : une seule table, mise à jour dans le plan.

#### 15.1 Storage (livré en P2)

```swift
// RealmManager
public func openDataDatabaseIfNeeded() async throws
@discardableResult public func openSessionDatabasesIfNeeded(_ databases: [RealmManager.SessionDatabase]) async throws -> [RealmManager.LoadingIssue]
public var databasesState: AnyPublisher<[RealmManager.Database: RealmManager.DatabaseState], Never>
public func databaseState(_ database: RealmManager.Database) -> RealmManager.DatabaseState
public enum Database { case data, search, bubbles, import }
public enum SessionDatabase { case import, search, bubbles }
public enum DatabaseState { case closed, open, refused(Error) }
public func write<AppModel: RealmStorable, Output>(for objectType: AppModel.Type, _ block: (RealmManager.Transaction) throws -> Output) throws -> Output

// RealmManager.Transaction (jamais le Realm)
object(ofType:id:)            objects(ofType:where:)          // UnscopedRealmObject et usage interne
object(ofType:id:scope:)      objects(ofType:scope:where:)    // SafeScopedRealmObject
add(_:)                       delete(objectOfType:id:)        delete(objectsOfType:where:)

// Variantes à scope obligatoire (where AppModel.RModel: SafeScopedRealmObject)
getAll(objectOfType:scope:withFilter:sortingKeyPath:ascending:)   getFirst(_:scope:where:)   get(_:id:scope:)
doesContain(objectOfType:scope:)   deleteAll(objectsOfType:scope:withFilter:)
// types directs seulement (where AppModel.RModel: SafeOwnedObject) :
publisher(objectsOfType:scope:withFilter:sortingKeyPath:ascending:)   countPublisher(objectsOfType:scope:withFilter:)

public enum SafeScope: Sendable, Hashable { case current, safe(String) }
public protocol SafeScopedRealmObject: Object {}                  // parent commun de SafeOwnedObject et SafeOwnedChildObject
public protocol SafeOwnedChildObject: SafeScopedRealmObject { associatedtype Parent: SafeOwnedObject; static var parentIdProperty: String { get } }

// SafeSessionManager
@discardableResult public func load(safeId: String) throws -> String?   // rend le lastSafeId d'avant (SE1)
public func clear()
public var currentSafeId: String? { get }   public var lastSafeId: String? { get }
public var currentSafeIdPublisher: AnyPublisher<String?, Never> { get }
public func requireCurrentSafeId() throws -> String                      // storageSafeNotLoaded
```

`SafeScopedRealmObject` s'ajoute au §6 : c'est la contrainte des variantes à `scope:`, qui acceptent ainsi les types directs et les types enfants. Les publishers à `scope:` restent limités aux types directs : pour un type enfant, la liste des ids des parents serait figée à l'abonnement, et un enfant d'un nouveau parent n'apparaîtrait jamais ; un publisher d'enfants devra se reconstruire sur le publisher des parents. Une transaction capture l'id de session avant l'écriture et ne prend plus aucun verrou de session pendant l'écriture. `AppError` gagne `storageSafeNotLoaded`, `storageSafeAlreadyLoaded` et `storageObjectTypeOutsideTransaction`.

#### 15.2 Protocols et Repositories (livré en P2)

```swift
public protocol SafeRepository {
    var currentSafeId: String? { get }
    var currentSafeIdPublisher: AnyPublisher<String?, Never> { get }
    var lastSafeId: String? { get }
    @discardableResult func loadSafe(id: String) throws -> String?
    func unloadSafe()

    func getAllSafesByOpeningOrder() throws -> [Safe]
    func getSafe(id: String) throws -> Safe?
    func hasSafe() throws -> Bool
    func save(newSafe: Safe) throws
    func updateLastOpened(id: String) throws
    func updateCrypto(id: String, masterSalt: Data, searchIndexSalt: Data, cryptoToken: Data, encBubblesMasterKey: Data?, itemKeys: [SafeItemKey]) throws
    func updateEncBubblesMasterKey(_ encBubblesMasterKey: Data, ifCurrentIs expectedEncBubblesMasterKey: Data?, id: String) throws -> Bool
    func updateVersion(_ version: Int, id: String) throws
    func updateBiometryOwner(id: String?) throws
    func updatePendingDeletion(id: String, fileIds: [String]) throws
    func deleteSafe(id: String) throws

    func settings(safeId: String) -> SafeSettings                              // ne lève jamais (SE2)
    func updateSettings(safeId: String, _ updates: [SafeSettingsUpdate]) throws  // champ par champ (ST2), storageSafeNotLoaded sans écrire
}

public enum SafeSettingsUpdate { /* un cas par champ de SafeSettings */ }

public protocol MigrationRepository {
    func getMigrationState() throws -> MigrationState
    func update(migrationState: MigrationState) throws
}

// ArchiveRepository, enregistrements de sauvegarde (globaux, sans session)
func getBackupRecords(safeId: String, location: BackupLocation) throws -> [BackupRecord]
func getAllBackupRecords() throws -> [BackupRecord]
func save(backupRecord: BackupRecord) throws -> Bool
func deleteBackupRecord(id: String) throws

// PasswordVerificationRepository (SE2)
func updateLastPasswordEnterWithSuccessDate(safeId: String) throws
```

Les setters de réglages de la façade (P7.1) se traduisent chacun en un `SafeSettingsUpdate` ; aucun ne réécrit `settings` en bloc.

#### 15.3 Façade `UseCase` (implémentée de P3 à P11)

| Fichier | Signatures |
|---|---|
| `UseCase+Session.swift` | `internal static func openSession(_ safe: Safe, masterKey: Data, searchIndexMasterKey: Data) async throws` ; `internal static func closeSession() async` ; `static func observeCurrentSafeId() -> AnyPublisher<String?, Never>` |
| `UseCase+Safe.swift` | `static func createSafe(safeId: String, password: String, activateBiometry: Bool) async throws` ; `static func isPasswordAlreadyUsed(_ password: String) async throws -> Bool` ; `static func deleteCurrentSafe() async throws` ; `internal static func deleteSafe(safeId: String) async throws` ; `static func resumePendingSafeDeletions() async` |
| `UseCase+Migration.swift` | `static func migrateLegacySafeIfNeeded() async throws` (B1) ; `static func migrateLegacySettingsIfNeeded() async throws` (B2) ; `static func attributeLegacyBackupsIfNeeded() async throws` ; `static func purgeLegacySourcesIfNeeded() async throws` (P12) ; l'exécuteur par coffre reste `internal` |
| `UseCase+Settings.swift` | noms publics existants inchangés ; chaque membre par coffre suit la règle SE3 ci-dessous |
| `UseCase+App.swift` | `static func shouldPresentIndependentSafesInfo() -> Bool` ; `static func observeShouldPresentIndependentSafesInfo() -> AnyPublisher<Bool, Never>` ; `static func hideIndependentSafesInfo() throws` ; `copy(_:)` et `resetApplication()` inchangés |
| `UseCase+Biometry.swift` | `static func isBiometrySignInAvailable() -> Bool` ; `static func isBiometryActivated() -> Bool` ; `static func observeIsBiometryActivated() -> AnyPublisher<Bool, Never>` ; `static func activateBiometry(password: String) throws` ; `static func deactivateBiometry() throws` ; `static func areBiometryCredentialsValid(prompt: String) async throws -> Bool` |
| `UseCase+FeatureFlag.swift` | `static func isMultiSafeUIEnabled() -> Bool` |
| Fichiers existants | `+Authentication` : `authenticate(password:) async throws` ; `+Archive` : `createAutoBackup() async throws`, `internal static func cancelAutoBackup(safeId: String)` (DE1) ; `+Search` : `isSearchIndexReady() -> Bool` ; `+Bubbles` : `removeOldSentMessages()` (BU1) |

**Règle SE3 des membres par coffre** : un getter sans session lit `RSafe(lastSafeId)`, puis les défauts, et ne lève jamais ; un setter sans session lève `AppError.storageSafeNotLoaded` et n'écrit jamais dans `RSafe(lastSafeId)` ; une écriture vers un autre coffre que celui de la session prend un paramètre `safeId: String`. Aucune API de fond ou différée n'a d'id optionnel qui retombe sur la session.

#### 15.4 Choix faits en P2 (défauts adoptés, objection possible)

1. **Warm-up** : la première ouverture se fait par `Realm(configuration:)` dans un `autoreleasepool`, et non par `Realm.performMigration(for:)`, qui lève si le fichier est déjà ouvert dans le processus (logout puis login alors qu'un publisher tient encore le Realm). L'effet est le même : migration faite avant la publication.
2. **Échec du warm-up d'un Realm de session** (fichier corrompu, schéma plus récent après un retour à une version antérieure) : le Realm est refusé comme pour P1.10, avec `LoadingIssue.databaseWarmUpRefused`, et ce refus persiste comme les autres. Le login réussit, la fonctionnalité est désactivée (Bubbles ne démarre pas). Un échec du Realm data fait échouer le login.
3. **Refus d'un Realm** : il survit au déchargement et à un nouveau chargement (ST3), et seuls un relancement ou `deleteDatabase()` le lèvent : la suppression des fichiers supprime aussi la cause. `unloadDatabases()` et `deleteDatabase()` attendent une ouverture en cours (même verrou d'ouverture), et `databasesState` est publié hors du verrou d'état, dans l'ordre des ouvertures.
4. **Déchargement** : jusqu'à la bascule #48 (P6), `unloadDatabases()` dépublie encore les configurations, et `isLoaded` garde son sens.
5. **Échec fermé** : il se fait à la résolution de `.current` (`safeId(for:)`) dans chaque accès à `scope:`, et non dans `getRealm`, que les surcharges sans `scope:` utilisent encore jusqu'à P4.
6. **Estampille** : un `SafeOwnedObject` écrit avec un `safeId` vide reçoit celui de la session, et lève `storageSafeNotLoaded` sans session ; un `safeId` explicite est gardé. La vérification « autre coffre » (`storageCrossSafeWrite`, règle 5 du §6) et l'`assertionFailure` de la règle 4 arrivent en P4.
7. **`openingOrder`** : 0 est le coffre ouvert en dernier ; ~~un nouveau coffre est ajouté à la fin~~ un nouveau coffre est inséré en 0 et les autres sont décalés, dans la même écriture (parité Android, `SafeDao.insert`, et PRD-rev3 P6.1 ; *amendé le 2026-10-08, P6 lot 1*) ; `updateLastOpened` et `deleteSafe` gardent la suite contiguë. `save(newSafe:)` refuse un id existant.
8. **Verrou de session** : `OSAllocatedUnfairLock` (§5) ; `currentSafeIdPublisher` émet après la libération du verrou, si bien qu'un abonné peut relire la session pendant l'émission sans interblocage.
9. **Logs ST1** : Storage n'a pas de logger ; `SafeRepositoryImpl` journalise le seul nom des réglages illisibles, lu par `RealmManager.unreadableSettingsPropertyNames(safeId:)`. Même règle pour un `RBackupRecord` d'emplacement inconnu : il est ignoré, et seul leur nombre est journalisé (`RealmManager.getAllReadable`).
10. **Pont provisoire** : il est livré avec le filtrage (P2.5), dans le même commit, sans quoi un item ne s'enregistrerait plus entre les deux commits. Il ne recharge pas un coffre déjà en session sous le même id, ce qui anticipe SE4 (`wipeMasterKeysNow()` laisse l'id en session). Ses tests passent par la recette simulateur, faute de banc de test pour les UseCases.
11. **Spikes de P2.8** : `\R.safeId` dans une `Query` n'a pas été nécessaire (le filtrage passe par `filter("safeId == %@")`). La migration search dans AutoFill (D44) est mesurée, voir le point 12.
    **Performance des `IN` (D36, mesurée le 2026-10-06, avant P4)** : la mesure porte sur un coffre A de 5 000 items, 25 000 champs, 5 000 clés, 200 contacts et 10 000 messages, à côté d'un ou deux coffres de même taille. Build Debug sur simulateur (realm-swift compilé en Debug), médiane de 5 passes, lecture complète par `getAll(…, scope: .safe(A))`, décodage compris :

    | Lecture de A | 1 coffre, sans filtre | 2 coffres, filtrée | Coût de la requête seule |
    |---|---|---|---|
    | champs (`itemId IN`, colonne non indexée) | 447 à 633 ms | 566 à 581 ms | 97 ms, autant avec 3 coffres |
    | messages (`fromContactId IN`, 200 ids) | 130 ms | 147 à 151 ms | négligeable |
    | clés d'items (`id IN`, clé primaire) | 27 à 42 ms | 325 à 391 ms | 298 ms |

    Conclusion : D36 est confirmée, sans colonne `safeId` dupliquée. Le coût d'un `IN` suit le nombre d'ids du coffre, pas le nombre de lignes, et il est noyé dans le décodage pour l'export et le cache de messages. Seul un `IN` sur une clé primaire est lent, parce que Realm le résout par l'index, id par id. Les lectures en tableau des enfants dont la clé primaire est l'id du parent (`RSafeItemKey`, `REncConversation`) passent donc par des lectures par clé primaire depuis les ids du coffre : 98 ms au lieu de 391 ms pour les clés d'items. Les `Results` (publishers, filtres chaînés) gardent le `IN`. La mesure est un test temporaire, non commité.
12. **Mémoire et durée de la migration search (D44, mesurée le 2026-10-06)** : la mémoire est le `phys_footprint`, que suit la limite des extensions. Sur simulateur iPhone 18 Pro (iOS 27), en build Debug, une base search v3 et une base data v5 ont été migrées par `loadDatabases()` :

    | Index search | Items | Surcoût au pic | Mémoire gardée | Durée |
    |---|---|---|---|---|
    | 10 000 entrées | 1 000 | 0 Mo | 0 Mo | 1,6 s |
    | 50 000 entrées | 5 000 | 1 Mo | 0 Mo | 1,2 s |
    | 200 000 entrées | 20 000 | 15 Mo | 0 Mo | 5,1 s |

    L'extension AutoFill culmine à 38 Mo pour un lancement à froid, Face ID, liste et remplissage, et à 41 Mo avec une recherche. Elle reste donc vers 56 Mo au pire avec la migration, sous la limite des extensions, qu'Apple ne documente pas (environ 120 Mo d'après les retours de développeurs, non vérifié). Realm migre déjà chaque objet dans un `@autoreleasepool` (`RLMMigration.mm`) : aucune optimisation n'est à ajouter. Seul le cas extrême fait attendre environ 5 s au premier AutoFill qui suit la mise à jour, et l'interruption par iOS ne perd rien, puisque la migration est atomique. Limites de la mesure : simulateur, où la limite n'est pas appliquée, et migration mesurée dans l'app de test, pas dans l'extension, son surcoût ne dépendant pas du processus.

#### 15.5 Amendements de P3 (ajoutés le 2026-10-06)

**Façade `UseCase+Migration.swift`** : B1 et B2 rendent leur résultat, ignorable, pour le menu Debug et pour le routage de #48 ; l'attribution des sauvegardes garde sa signature.

```swift
@discardableResult static func migrateLegacySafeIfNeeded() async throws -> LegacySafeMigrationResult   // B1
@discardableResult static func migrateLegacySettingsIfNeeded() async throws -> Bool                    // B2, vrai si importé
static func attributeLegacyBackupsIfNeeded() async throws

public enum LegacySafeMigrationResult { case migrated, alreadyBootstrapped, nothingToMigrate, recoveryRequired, refusedInAutoFill, refusedLegacyStale }
```

Les use cases du menu Debug (`getMigrationDebugState()`, `replayLegacySafeMigration()`, `simulateLegacyPurge()`) sont compilés en DEV seulement et ne font pas partie de la façade.

**Storage, Protocols et Repositories** :

```swift
// Storage
public func rawConfigurationData(named name: String) throws -> Data?      // FileDirectoryManager : nil si absent, ne crée rien, n'écrit rien
public func hasDataDatabaseName() throws -> Bool                           // RealmManager
public func hasBubblesDatabaseFile() -> Bool                               // RealmManager : un nom illisible compte comme un fichier
public func deleteAllObjects() throws                                      // RealmManager : realm.deleteAll() par Realm chargé, noms gardés (D43)
public protocol KeychainManaging: AnyObject { func isBiometryActivated() -> Bool; func isObsoleteKeyStillExisting() -> Bool }
public static let userDefaults: UserDefaults                               // UserDefaultsManager : la suite Storage

// MigrationRepository
func migrateLegacySafe(isAutoFill: Bool) async throws -> LegacySafeMigrationResult
func migrateLegacySettings(isAutoFill: Bool) async throws -> Bool
func attributeLegacyBackups(localBackupUrls: [URL], iCloudBackupUrls: [URL], isListingComplete: Bool) async throws

// DatabaseRepository
func openDataDatabaseIfNeeded() async throws
func deleteAllObjects() throws
```

`MigrationRepositoryImpl` reçoit le Realm, les fichiers, la suite UserDefaults et le keychain (`init(database:fileDirectoryManager:userDefaults:keychain:)`). Il lit ses sources par `LegacyFileKey` et `LegacyUserDefaultsKey`, à chaînes explicites figées par un test (MI2).

**Choix faits en P3 (défauts adoptés, objection possible)** :

1. **B1 ouvre lui-même le Realm data**, sans attendre la séquence de lancement. Dans AutoFill, l'absence de `dbn` est vérifiée avant l'ouverture, pour ne jamais créer de nom. Les clés obsolètes du keychain sont vérifiées après la lecture de l'état, si bien qu'une install déjà migrée n'est jamais refusée.
2. **Lecture des fichiers de crypto** : un `mslt`, `sislt` ou `ct` existant mais illisible (erreur d'entrée-sortie) fait lever B1 sans rien écrire, et B1 sera rejoué. Une option illisible ne fait jamais échouer B1.
3. **Résultats** : `.recoveryRequired` n'écrit rien. `.nothingToMigrate` n'écrit que `bootstrapVersion = 1`. Un `RSafe #1` présent alors que `bootstrapVersion` vaut 0 rend `.alreadyBootstrapped`, sans rien écrire ni remplacer.
4. **Branchement de B1 au lancement, seulement avec #48** : tant que l'onboarding et le sign-in écrivent la crypto legacy, B1 ne doit pas tourner au lancement. Sinon, un `.nothingToMigrate` suivi d'un onboarding legacy laisserait le nouveau coffre sans `RSafe`. En P3, seul le menu Debug l'appelle.
5. **B2** : une clé absente garde la valeur courante, qui est le défaut écrit par B1, au lieu de réécrire le défaut. Une option vide compte comme absente. Sans date de première installation, `createdAt` garde la date de B1.
6. **Sauvegardes** :
   - un enregistrement prend la date de création du fichier, comme l'élagage actuel, et `.distantPast` si elle est inconnue ;
   - `backupsAttributed` n'est posé que si les deux dossiers ont été listés, sinon les sauvegardes locales sont enregistrées et l'attribution est rejouée ;
   - un conteneur iCloud indisponible (compte déconnecté, iCloud Drive coupé pour l'app) compte comme un listing complet et vide : un fichier qui arrive ensuite reste non attribué (BACKUP-ATTRIBUTION, D20). Seule une erreur d'entrée-sortie laisse l'attribution ouverte ;
   - l'attribution se ferme sans enregistrement dès qu'un autre coffre existe ou qu'un coffre a été supprimé ;
   - sans `RSafe #1` ou s'il est en suppression, l'attribution est marquée faite sans enregistrement ; avant le bootstrap, rien n'est écrit ;
   - un dossier de sauvegardes absent est listé comme vide.
7. **Reset Plus en place** : `deleteAllObjects()` remplace `deleteDatabase()` hors DEV. L'ordre FI1, avec `closeSession()`, et le retour à l'onboarding sans relancement arrivent avec P5 et P6. D'ici là, le reset finit encore par `fatalError`.
   - Le reset efface aussi `RMigrationState`. Avant #48, c'est voulu : l'onboarding qui suit réécrit la crypto legacy, que B1 migrera à la mise à jour, alors qu'un état « déjà migré » laisserait le nouveau coffre sans `RSafe`.
   - **Obligation pour #48** : le reset réécrit l'état en `bootstrapVersion = 1` et `legacyStale = true` juste après `deleteAll()`. Sinon, B1 reconstruirait `RSafe #1` depuis l'ancienne crypto legacy, que le reset garde.
   - Un Realm refusé (fichier orphelin ou nom illisible) n'est pas vidé, faute de configuration, et son refus demeure jusqu'au relancement. La récupération sur `RSafe`, elle, supprime d'abord les fichiers refusés et oublie les refus (amendée le 2026-10-09, D17).
8. **Rejeu DEV de B1** : il est refusé après une purge (`legacyPurgeVersion > 0`) ou avec des sources périmées, et rend `.recoveryRequired` quand la crypto legacy est incomplète. Ces vérifications ont lieu avant de supprimer `RSafe #1`.
9. **Tests** : au niveau des repositories, sans banc UseCases, avec un faux keychain (`KeychainManaging`) et une suite UserDefaults de test. Les fixtures sont écrites par programme, par les écrivains actuels du format legacy. Les fixtures binaires sont remplacées par la recette simulateur d'une mise à jour réelle.

**Reports** : l'exécuteur par coffre (V0→V1, V1→V2) passe en P5, avec `openSession`. La séquence de lancement, `.bootstrapping`, l'écran AutoFill « Ouvrez oneSafe » et la sortie MI5 passent en P6, avec #48.

#### 15.6 Amendements de P4 (ajoutés le 2026-10-06)

**API cloisonnée de `RealmManager`** (P4.1), en plus du §15.1 :

```swift
// RealmManager, where AppModel.RModel: SafeScopedRealmObject
func save(_ object: AppModel?, scope: SafeScope) throws           func save(_ objects: [AppModel], scope: SafeScope) throws
@discardableResult func updateIfExists(objectOfType:id:scope:_:) throws -> Bool
func update(objectsOfType:scope:value:forKey:filter:) throws      // refuse safeId et la clé du parent
func delete(objectOfType:id:scope:) throws                        func delete(objectsOfType:ids:scope:) throws
func count(objectsOfType:scope:withFilter:) throws -> Int
func publisher(objectOfType:withPrimaryKey:scope:) throws -> AnyPublisher<AppModel?, Never>
func getAllIdsAllSafes(objectOfType:) throws -> [AppModel.RModel.ID]
// enfants d'un seul parent, where AppModel.RModel: SafeOwnedChildObject
getAll(objectOfType:ofParent:scope:…)   getFirst(_:ofParent:scope:where:)   publisher(objectsOfType:ofParent:scope:…)
// RealmManager.Transaction
add(_:scope:)   delete(objectOfType:id:scope:)   delete(objectsOfType:scope:where:)   objectsAllSafes(ofType:where:)  // SafeOwnedObject
// SafeOwnedObject
static var sameSafeReferenceProperties: [String] { get }  // RSafeItem : parentId, deletedParentId
```

`AppError` gagne `storageCrossSafeWrite`.

**Repositories et façade** (P4.2 à P4.6) :

```swift
// SafeItemRepository, SearchRepository : un safeId explicite sur chaque lecture et écriture, publishers en .current
// Bubbles, pour l'export par coffre
ContactRepository.getAllContacts(safeId:) -> [Model.Contact]       ContactKeyRepository.getContactLocalKey(contactId:safeId:)
SafeMessageRepository.getAllMessages(safeId:)                      ConversationRepository.getAllConversations(safeId:)   // deleteConversationForId supprimé
// Règle 6 : renommés
SafeItemRepository.getAllItemIdsAllSafes(), getAllFieldIdsAllSafes()
FileRepository.getAllEncryptedFileUrlsAllSafes()                   SafeItemIconRepository.getAllIconsUrlsAllSafes()
// MigrationRepository : update(migrationState:) remplacé par
@discardableResult func updateMigrationState(_ transform: (MigrationState) -> MigrationState) throws -> MigrationState
// RealmManager
public let sessionManager: SafeSessionManager
// UseCase
static func deleteAllItems() async throws
```

**Choix faits en P4 (défauts adoptés, objection possible)** :

1. **Règle 4 sans `assertionFailure`** (amende D40) : une ligne d'un autre coffre lue, mise à jour ou supprimée par clé primaire est traitée comme absente, en silence. Un id étranger peut être légitime : identifiant Spotlight d'un autre coffre, lien profond, appel KMP. De plus, les tests d'isolation lisent volontairement des lignes étrangères, et une assertion les ferait planter en Debug. Storage n'a pas de logger. La lecture d'un enfant par clé primaire lit l'enfant puis son parent, au lieu de construire la liste des parents du coffre.
2. **Règle 5, parent ou référence absents** : seule une ligne existante d'un autre coffre fait refuser l'écriture. C'est le cas de la ligne de même clé, du parent d'un enfant et des `parentId`/`deletedParentId` d'un item. Un parent ou une référence absents sont acceptés, parce qu'un lot peut écrire l'enfant avant son parent. Un enfant orphelin reste invisible des lectures cloisonnées. Les vérifications ont lieu dans l'écriture, et un refus annule toute l'écriture, lot compris.
3. **Garde de session des publishers** : un publisher créé avec `.current` n'émet plus dès que la session n'est plus celle de sa création. La garde `isLoaded` reste en place jusqu'à #48. Un publisher créé avec `.safe(id)` ne garde que `isLoaded`. Le publisher par clé primaire garde le comportement actuel : il n'émet rien quand la ligne manque ou appartient à un autre coffre.
4. **D36 confirmé par la mesure des `IN`** (§15.4, point 11) : pas de colonne `safeId` dupliquée sur les enfants. Les clés d'items, dont la clé primaire est l'id de l'item, sont lues par clé primaire.
5. **B1 est un usage autorisé de `AllSafes`** (amende la règle 6 du §6) : la garde #1133 cherche un item n'importe où, tamponné ou non, et le tamponnage des items sans `safeId` traverse les coffres par construction. Les deux passent par `Transaction.objectsAllSafes`, sans session, puisque AutoFill et le lancement n'en ont pas.
6. **`updateCrypto` écrit les clés d'items dans le coffre modifié** : une clé dont l'item appartient à un autre coffre annule toute l'écriture, sels compris.
7. **`MigrationState` relu dans l'écriture** : `updateMigrationState(_:)` relit l'état stocké dans la transaction. Une copie périmée n'écrase plus une écriture concurrente d'AutoFill sur la même ligne.
8. **API sans scope réservée aux types globaux** (P4.6) : les 18 surcharges sans scope de `RealmManager` et les 5 accès sans scope de `Transaction` exigent `UnscopedRealmObject`, si bien qu'un oubli de scope est une erreur de compilation. Restent sans contrainte : `isDatabaseLoaded`, `isDatabaseRefused`, `databaseRefusalError`, `write(for:)`, `collectionPublisher`, `countPublisher(_:)`, le cycle de vie et les effacements. `deleteAllObjects` reste transverse sans suffixe (§15.5). Le tamponnage implicite à l'enregistrement disparaît : seules les écritures cloisonnées tamponnent l'id de leur portée.

**Décisions nouvelles de P4**, consignées à part : [ADR 0002](0002-ios-capture-du-coffre-a-l-entree.md) (coffre capturé à l'entrée des use cases, méthodes appelées par KMP), [ADR 0003](0003-ios-cache-d-index-lie-a-sa-session.md) (cache de l'index lié à sa session, RC1), [ADR 0004](0004-ios-cascade-contact-et-gardes-bubbles.md) (cascade d'un contact, BU1, BU5, export et import Bubbles) et [ADR 0005](0005-ios-parent-inconnu-a-la-regeneration-des-ids.md) (parent inconnu à la régénération des ids).

---

## Conséquences

### Positives
- Aucun fichier n'est déplacé ni copié. La migration se résume à des métadonnées et à des tampons de colonnes. Le coffre #1 reçoit l'id constant, et B1 crée `RSafe #1` en une écriture.
- Le changement de mot de passe tient dans une seule écriture du Realm data, qui est atomique : plus de « copie puis bascule », plus de `pendingSwap`.
- Aucune variante livrée ne supprime un fichier Realm en fonctionnement (D43) : pas de baux AutoFill.
- La contrainte de type sur `RealmManager` rend le compilateur garant du cloisonnement des 121 appels propres à un coffre.
- Le modèle reste proche d'Android (une table des coffres, `safeId` direct ou hérité, mêmes types globaux), ce qui facilite la parité et les archives croisées.

### Négatives et coûts acceptés
- **Pas de cascade Realm** : cascade manuelle, filtrage en deux temps pour les enfants (`IN` sur les ids des parents) et unicité d'`openingOrder` gérée par le code.
- **Espace de clés primaires partagé par tous les coffres** : garde d'appartenance dans `save`, et régénération des ids obligatoire à l'import (R2).
- **Le Realm data est ouvert avant le login** : l'échec fermé actuel doit être rétabli dans `getRealm`, et « bases ouvertes » se sépare de « coffre prêt » (R3).
- **Exposition sur disque** du nombre de coffres et de leurs réglages (section 8).
- **Pas de downgrade** au-delà de data 5 (builds de branche), data 6, search 4 et bubbles 4.
- **Dépendance au SDK Realm**, maintenu par la communauté (R22).

### Réévaluation du SDK Realm (D1)
Realm Swift est désormais maintenu par la communauté. Depuis la PR #536, realm-swift 20.0.5 (paquet `realm-cocoa`) et realm-core 20.1.5 sont épinglés (amendée le 2026-10-02, révision 3). L'option A reste sur Realm tant qu'aucun de ces critères n'est rempli :
- une version d'Xcode ou du SDK iOS exigée par l'App Store ne compile pas Realm, et aucune version amont ne corrige le problème dans un délai compatible avec une release. **Cas du 2026-09-29, résolu** : Xcode 27.0 ne compilait pas realm-core 20.1.4 (`s2polyline.cc` contre la nouvelle libc++). realm-swift 20.0.5 (realm-core 20.1.5) le corrige ; il est arrivé sur la branche d'intégration par la PR #536. `develop` reste touché tant que ces commits n'y sont pas (amendée le 2026-10-02, révision 3) ;
- une faille de sécurité dans Realm n'est pas corrigée en amont ;
- le SDK bloque une exigence produit (par exemple un chiffrement qui redeviendrait nécessaire).

Si un critère est rempli, on réévalue d'abord un correctif local (fork ou patch de la dépendance), puis la pile Room KMP dormante (P13). La décision est consignée dans un nouvel ADR.

### Obligations pour chaque PR de la série
Le template de PR iOS (`oneSafe6_iOS/pull_request_template.md`, groupe « Gates ») les rend vérifiables :
- gates Gradle et `xcodebuild` verts, SwiftLint sans nouveau warning, `xcodebuild test` vert ;
- aucun effacement global en dehors du reset DEV ;
- toute API volontairement transverse porte le suffixe `…AllSafes` ;
- aucune nouvelle base ni aucun nouveau fichier Realm ;
- `git diff develop -- oneSafe6_KMP` vide, sans exception : la série ne contient aucune PR KMP (décision NO-KMP, amendée le 2026-10-02, révision 3). La gate est élargie à `git diff develop -- oneSafe6_KMP oneSafe6_Android oneSafe6_common`, vide sans exception : le brouillon `1b8ed5625` avait touché `oneSafe6_Android/domain-jvm`, et le template de PR iOS ne garde plus l'exception « *unless this PR is explicitly a KMP PR* » (audit DO1) (amendée le 2026-10-05, révision 3.1).

### À compléter dans cet ADR
- ~~La table de correspondance et les signatures de la façade figée~~ : faites en P2.9, voir §15 (amendée le 2026-10-06).
- Le spike `@_spi` entre frameworks, dernier de P2.8. Les autres sont faits : la performance des `IN` est mesurée (§15.4, point 11), `\R.safeId` dans une `Query` n'est plus nécessaire, et la migration search dans AutoFill est mesurée (§15.4, point 12).

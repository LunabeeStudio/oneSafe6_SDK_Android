# P11 : Supprimer un coffre (L)

Status: in-progress

Source : [PRD.md](../PRD.md) (révision 2), §8 « Plan par phases ». Nommage, tâches et phases à jour : [PRD-rev3.md](../PRD-rev3.md), §4 « P11 », qui prévaut.

Dépendances : P8, P10.

**Gaps** : data-delete-safe-cascade, auth-delete-safe-crypto, feat-delete-safe-feature-cleanup, ui-settings-delete-safe, data-file-icon-ownership (suppression), feat-thumbnails-files-cleanup, data-thumbnails-cache, a-orphan-sweep.

**Tâches**
1. **`UseCase.deleteSafe(safeId:)`**, que l'app encadre par `UIApplication.shared.withBackgroundTask(name:onExpiration:_:)` sans action d'expiration (P1.1). Chaque étape est idempotente :
   0. une écriture : `pendingDeletion = true`, `pendingDeletionFileIds` (déchiffrés, le coffre étant ouvert : D35), `isBiometryOwner = false`, et ajout du `safeId` à `RMigrationState.deletedSafeIds` (D45) ;
   1. `closeSession` s'il s'agit du coffre courant, et nettoyage des brouillons et de la zone d'import **seulement s'ils appartiennent au coffre supprimé** (`csid`, `ArchiveInfo.targetSafeId`) ; `cancelAutoBackup(safeId:)` n'annule que la sauvegarde de ce coffre (DE1, amendée le 2026-10-05, révision 3.1) ;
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

**Ajouts de la révision 3.1** (ajoutée le 2026-10-05, révision 3.1 ; détail et tests : [PRD-rev3.md](../PRD-rev3.md), révision 3.1, P11) :
- **DE1** : supprimer B par la reprise au lancement pendant que A est ouvert n'annule ni la sauvegarde, ni le brouillon, ni l'import de A ; aucune API de fond n'a d'id optionnel qui retombe sur la session.
- **DE2, `deleteCurrentSafe()`** : sans session, lève `storageSafeNotLoaded` avant tout effet ; échec avant l'étape 0 → alerte, session intacte ; échec après l'étape 0 → `resetAppState()` quand même, la reprise au lancement finit le travail ; la suppression tourne dans une `Task` non structurée sous `withBackgroundTask`, indépendante de la vue et du view model.
- **DE3, Realm refusé** : une étape dont le Realm (search ou bubbles) est refusé est sautée, `log` du cas, et le `safeId` reste dans `deletedSafeIds` pour que le nettoyage des orphelins purge ces lignes quand le Realm s'ouvre.
- **DE4, icône orpheline** (tâche 2) : orpheline si aucun `RSafeItem.iconId` d'**aucun** coffre (`pendingDeletion` compris), ni la zone de transit (`RSafeItemImport`, `iconsImport`), ni le slot de brouillons ne la référence ; jamais dans une étape de migration par coffre. Test avec 2 coffres.
- **Presse-papier** (audit Q12, parité Android, adoptée par défaut (2026-10-05), objection possible) : rien n'est effacé à la suppression ; avec `ClearPasteboardOption.never`, un secret copié depuis le coffre supprimé reste dans le presse-papier.
- **TE7, `DeleteSafeTests`** : supprimer B par la reprise pendant que A est ouvert → A authentifié, `currentSafeId == A` ; sauvegardes auto des deux coffres dans la même seconde ; `deleteCurrentSafe()` sans session ; lectures avant login = défauts après suppression du coffre courant ; Realm refusé (DE3) ; chaque boucle « pour chaque coffre » sans effet ni erreur avec zéro `RSafe`.

**Sortie** : équivalent de `DeleteSafeUseCaseTest` et `DeleteSafeNavigationTest` :
- supprimer B laisse A intact ;
- kill à chaque étape, puis reprise ;
- le nettoyage ne touche pas une fixture #1133 (données sans `RSafe`) ;
- AutoFill ouvert sur B pendant la suppression : il verrouille, sans rien ressusciter ;
- sauvegarde iCloud de B supprimée, y compris en placeholder ;
- dernier coffre supprimé.

**Dépendances** : P8, P10.

## Comments

### 2026-10-05 — Révision 3.1

- Étape 1 amendée (DE1) ; ajouts DE2, DE3, DE4, TE7 et parité du presse-papier à la suppression (audit Q12, adoptée par défaut).

### 2026-10-15 — État de reprise (P11 pas commencée)

- P7 à P10 sont faits côté code, non commités (issues 08 à 11 ; état de reprise global dans l'issue 10). Même mode : tout le code jusqu'à P12, commits à la fin.
- **Découpage prévu** :
  1. `UseCase.deleteSafe(safeId:)`, étapes 0 à 9 idempotentes, et `deleteCurrentSafe()` (DE2), avec tests. Points d'appui existants : `SafeRepository.updatePendingDeletion(id:fileIds:)`, `deleteSafe(id:)`, `RMigrationState.deletedSafeIds`, `getFileIds(of:skipsUndecryptableFields:safeId:)`, `cancelAutoBackup(safeId:)` (P7), `deleteSpotlightIndex(safeId:)` (P8), `BubblesImportRepository.replaceBubblesData` comme modèle d'écriture bubbles par coffre.
  2. Reprise des `pendingDeletion` au lancement (app seulement, après `.bootstrapping`) et nettoyage des orphelins (DE3, DE4).
  3. Interface : « Supprimer ce coffre » dans l'onglet « Ce coffre » (P10), alerte `accountDeletion.alert.*`, loader bloquant, puis `.locked` ; après le dernier coffre, le sign-in avec « + » (D18).

### 2026-10-15 — Lot 1 : suppression d'un coffre

- **`UseCase.deleteCurrentSafe()`** (DE2) : sans session → `storageSafeNotLoaded` avant tout effet. Sinon : ids des fichiers relevés avec les clés du coffre (mode tolérant), puis étape 0, puis `deleteSafe(safeId:)`.
- **Étape 0** (`SafeRepository.updatePendingDeletion`, une écriture) : `pendingDeletion`, `pendingDeletionFileIds`, `isBiometryOwner = false`, et l'id ajouté à `RMigrationState.deletedSafeIds` (D45).
- **`deleteSafe(safeId:)`**, toutes étapes rejouables, chaque échec journalisé sans id (`Safe deletion step not done: <étape> <domaine> <code>`) sans arrêter la suite :
  1. si c'est le coffre de la session : `closeSession`, brouillons, autolock et zone d'import effacés ; dans tous les cas `cancelAutoBackup(safeId:)` ;
  2. `mk`/`smk` effacés dès qu'aucun coffre n'est plus propriétaire (l'étape 0 a retiré la propriété ; la règle couvre aussi la reprise) ; items d'autologin effacés si `lastSafeId` désigne le coffre ;
  3. Spotlight par les ids d'items du coffre ;
  4. sauvegardes attribuées, fichier ou placeholder supprimé sous `NSFileCoordinator`, puis enregistrement ; un échec garde l'enregistrement ;
  5. fichiers du journal et leurs vignettes ; 6. icônes des items et leurs vignettes ; 7. Realm search du coffre ;
  8. Realm bubbles du coffre en une écriture (`BubblesImportRepository.deleteBubblesData(safeId:)`), sauté et journalisé si le Realm est refusé (DE3) ;
  9. Realm data en une écriture (`SafeRepository.deleteSafeData(id:keepingBackupRecordIds:)`) : champs, clés, items, enregistrements sans fichier restant, puis `RSafe`, et `openingOrder` compacté.
- **`resumePendingSafeDeletions()`** : rejoue `deleteSafe` pour chaque coffre en `pendingDeletion`, jamais dans AutoFill. Branchement au lancement : lot 2.
- Le `removeAll` du cache Nuke de l'app est pour l'interface (lot 3).
- **Tests** (`SafeDeletionTests`, 5) : suppression limitée au coffre (items, contacts ; B intact, ordre compacté, id en pierre tombale) ; clés biométriques effacées si le coffre était propriétaire, gardées sinon ; reprise sans toucher la session ni les brouillons de B (DE1) ; refus sans session (DE2).
- **Fichiers** : `Modules/UseCases/UseCase+Safe.swift`, `Modules/Protocols/Repositories/{SafeRepository,Import/BubblesImportRepository}.swift`, `Modules/Repositories/Safe/SafeRepositoryImpl.swift`, `Modules/Repositories/Import/BubblesImportRepositoryImpl.swift`, `oneSafeTests/{SafeDeletionTests (nouveau),SaveFailingSafeRepository}.swift`, `oneSafe.xcodeproj/project.pbxproj` (ids `…009B`, `…009C`).
- **Commit proposé** : `feat(ios): delete a safe and everything it owns`.

### 2026-10-15 — Lot 2 : reprise au lancement et nettoyage des restes

- Après la séquence de lancement de l'app, dans la tâche utilitaire de l'attribution des sauvegardes : `resumePendingSafeDeletions()`, puis `sweepDeletedSafesLeftovers()`. Les Realms de session sont ouverts au besoin, hors du main thread. AutoFill n'y passe jamais.
- **Nettoyage** (seulement si `bootstrapVersion ≥ 1`) : pour chaque id de `deletedSafeIds` sans `RSafe` (jamais `migratedSafeId` tant que `legacyPurgeVersion < 1`), lignes search, bubbles (sauf Realm refusé, DE3), sauvegardes et données du coffre effacées. L'id quitte la pierre tombale quand plus rien ne le référence. Puis `mk`/`smk` effacés s'il n'y a plus de propriétaire. Jamais « tout `safeId` sans `RSafe` ».
- **Non fait, noté** : enfants Bubbles sans contact (reste du bug `deleteContact` d'avant P4) et icônes orphelines après délai de grâce (DE4). Les fichiers de `filesStorage` sans référence restent journalisés seulement (rien n'est supprimé, conforme au plan).
- **Tests** (`SafeDeletionTests`) : restes d'un coffre supprimé balayés et id retiré de la pierre tombale, l'autre coffre intact ; un id en pierre tombale dont le `RSafe` existe encore n'est jamais touché.
- **Fichiers** : `Modules/UseCases/UseCase+Safe.swift`, `oneSafe/AppState/AppState.swift`, `oneSafeTests/SafeDeletionTests.swift`.
- **Commit proposé** : `feat(ios): resume safe deletions and sweep their leftovers at launch`.

### 2026-10-15 — Lot 3 : interface, et fin de P11 côté code

- Onglet « Ce coffre » des Réglages (sous `multiSafeUI`) : ligne « Supprimer ce coffre » (`Strings.Settings.MultiSafe.deleteSafe`). Alerte de confirmation, puis loader plein écran bloquant, puis `deleteCurrentSafe()` sous `withBackgroundTask` sans action d'expiration, dans une `Task` qui ne dépend pas de la vue (DE2). Ensuite, cache d'images de l'app vidé (`ItemIcon.clearDataCache()`, `DataCache` Nuke) et `resetAppState()` : le sign-in avec « + » s'il reste un coffre ou si c'était le dernier (D18). Un échec avant l'étape 0 affiche l'alerte d'erreur, la session reste intacte ; après l'étape 0, rien ne lève, la reprise au lancement finit le travail.
- **Textes** : pas de clé `accountDeletion.alert.*` côté iOS. Ajoutées sous le nom Android (`accountDeletion.alert.title`, `.message`), en anglais et en français seulement, plus `Strings.swift` à la main : à créer dans Loco et à traduire (s'ajoute à la liste du lot 8 de P7).
- Build réussie. Recette : supprimer B depuis B (A intact, Spotlight de A gardé, sauvegardes de B supprimées) ; supprimer le dernier coffre → sign-in avec « + » ; kill pendant la suppression → reprise au lancement.
- **Fichiers** : `oneSafe/Views/Settings/Settings/SettingsView.swift`, `oneSafe/Views/Item/ItemIcon.swift`, `Modules/Assets/Strings/{en,fr}.lproj/Localizable.strings`, `Modules/Assets/Strings/Strings.swift`.
- **Commit proposé** : `feat(ios): delete the current safe from its settings`.

### 2026-10-15 — DE4 et enfants Bubbles orphelins

- `sweepDeletedSafesLeftovers()` ouvre désormais les Realms de session à chaque lancement de l'app (et pas seulement quand un coffre reste en pierre tombale), puis, après les coffres supprimés :
  - **enfants Bubbles sans contact** (`BubblesImportRepository.deleteOrphanBubblesData()`, sauf Realm bubbles refusé) : clés, conversations, handshakes et messages dont le contact n'existe dans **aucun** coffre, messages à `fromContactId == nil` compris (MSG-NIL-CONTACT). Le contrôle se fait dans la transaction, et rien n'est supprimé si une session est ouverte : un flux Bubbles ne peut écrire un enfant avant son contact que pendant une session. Storage : `Transaction.deleteOrphansAllSafes(objectsOfType:)` (types `SafeOwnedChildObject`) et `Transaction.isSessionOpen` ;
  - **icônes orphelines** (DE4) : fichier d'icône qu'aucun `RSafeItem.iconId` d'aucun coffre (`pendingDeletion` compris) ni la zone d'import (`RSafeItemImport.iconId`) ne référence, **créé depuis plus de 24 h** (`Constant.orphanIconGracePeriod`, choix provisoire pour le délai de grâce du plan) ; supprimé avec ses vignettes. Une lecture qui échoue annule l'étape (rien n'est supprimé). Le slot de brouillons n'est pas lu : il est chiffré, et le lancement l'efface avant le nettoyage ; une icône d'un brouillon en cours est protégée par le délai de grâce.
  - Seul le nombre de lignes ou d'icônes supprimées est journalisé.
- Nouveaux accès multi-coffres ajoutés à la checklist de `oneSafe6_iOS/CLAUDE.md` : `SafeItemRepository.getAllIconIdsAllSafes()`, `RealmManager.getAllValuesAllSafes(_:ofObjectType:)`, `Transaction.deleteOrphansAllSafes(objectsOfType:)`.
- **Tests** (`SafeDeletionTests`, 3 de plus) : enfants sans contact supprimés, ceux du contact existant gardés ; rien de supprimé avec une session ouverte ; seules les icônes anciennes et référencées par aucun coffre ni par l'import sont supprimées. **Mutations** : garde de session retirée, délai de grâce retiré, zone d'import ignorée. Toutes détectées.
- **Fichiers** : `Modules/Storage/Storage/Realm/RealmManager+{Transaction,SafeScope}.swift`, `Modules/Protocols/Repositories/{SafeItemRepository,Import/BubblesImportRepository}.swift`, `Modules/Repositories/SafeItem/SafeItemRepositoryImpl.swift`, `Modules/Repositories/Import/BubblesImportRepositoryImpl.swift`, `Modules/UseCases/UseCase+Safe.swift`, `oneSafeTests/SafeDeletionTests.swift`, `oneSafe6_iOS/CLAUDE.md`.
- **Commit proposé** : `feat(ios): sweep the orphan Bubbles rows and icons at launch`.

### 2026-10-15 — Recette simulateur

- **Supprimer B depuis B** (A propriétaire de la biométrie) : alerte, loader, retour au sign-in ; Face ID s'y lance tout seul et rouvre A (le simulateur valide la demande). A intact : items, affichage en liste, sauvegarde auto. L'icône de B est supprimée (2 fichiers d'icône → 1), la sauvegarde de A gardée.
- **Supprimer le dernier coffre** (D18) : sign-in avec « + », sans bouton biométrique ; plus aucune icône ni sauvegarde. Relance à froid avec zéro coffre : sign-in, aucun journal d'échec de suppression ni de nettoyage.
- **Non fait sur simulateur** : kill pendant la suppression puis reprise au lancement (couvert par `SafeDeletionTests`), AutoFill ouvert sur B pendant la suppression (étape manuelle de Nicolas : activer le fournisseur AutoFill).

### 2026-10-15 — DE4 revu « comme Android »

- Le nettoyage des **icônes** orphelines est retiré (code, API `getAllIconIdsAllSafes()` et `getAllValuesAllSafes`, test) : Android n'en fait pas, il supprime les icônes au remplacement, à la suppression de l'item et à celle du coffre (`DeleteSafeUseCase`). Le nettoyage des **enfants Bubbles** sans contact reste : c'est l'équivalent iOS des cascades Room d'Android, qui rendent ces lignes impossibles (et la décision MSG-NIL-CONTACT).

### 2026-10-16 — Recette du kill pendant la suppression (simulateur)

- B a un contact Bubbles « Alice » et une conversation avec A. Je supprime B depuis ses réglages, puis je tue l'app (`simctl terminate`) juste après la confirmation.
- Au relancement, la reprise au lancement finit la suppression : le mot de passe de B est refusé (« It looks like your password is not correct »). A est intact : items et conversation « Bob — Hello from A ».
- Reste non fait : AutoFill ouvert sur B pendant la suppression (fournisseur AutoFill à réactiver par Nicolas). *(Fait le 2026-10-16, voir l'entrée suivante.)*

### 2026-10-16 — Recette AutoFill ouvert pendant la suppression (simulateur)

- Le coffre migré (A) et un coffre D avec les items de découverte. Face ID est coupé sur A, sinon la demande automatique rouvre A au retour dans l'app.
- Dans Safari, AutoFill est ouvert sur D (« My Instagram » de D affiché). Je passe dans l'app, j'ouvre D et je le supprime depuis ses réglages : alerte « Warning! », puis retour au sign-in. L'icône de D est supprimée (2 fichiers → 1).
- **Retour dans Safari** : la feuille AutoFill a été fermée par iOS quand j'ai quitté Safari. Le cas d'un processus d'extension encore vivant sur D pendant la suppression n'est donc couvert que par les tests (`SessionTests.testSafePendingDeletionIsNeverOpened`, et le filtre `!pendingDeletion` de `matchingSafe`).
- **AutoFill rouvert** : le mot de passe de D est refusé (« It looks like your password is not correct »), donc D n'est pas ressuscité. Le mot de passe de A ouvre A et remplit le formulaire. Aucun fichier Realm ni icône ne réapparaît.

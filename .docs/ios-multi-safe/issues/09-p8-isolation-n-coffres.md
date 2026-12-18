# P8 : Isolation fonctionnelle pour N coffres (XL, derrière `multiSafeUI`)

Status: in-progress

Source : [PRD.md](../PRD.md) (révision 2), §8 « Plan par phases ». Nommage, tâches et phases à jour : [PRD-rev3.md](../PRD-rev3.md), §4 « P8 », qui prévaut.

Dépendances : R-A (P7).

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
  - `csid`, `bimd` et `filesAutolock` sont effacés au lancement, et à l'ouverture d'un coffre différent de `lastSafeId` (D22). Au lancement, c'est déjà fait pour `csid` et `filesAutolock` depuis P5 (revue du lot 9, issue 06).
  - Un brouillon indéchiffrable n'est jamais appliqué. Depuis P5, le brouillon n'est plus effacé à sa lecture (issue 06, revue du lot 9) : celui d'un autre coffre disparaît par la purge d'ouverture ci-dessus.
  - Le texte de recherche est restauré en mémoire seulement, et seulement pour le même coffre.
  - Le dossier temporaire de lecture en clair est vidé à la fermeture de session.
- **8D, Spotlight** (`UseCase+Indexing.swift:39-41, 219-299`) :
  - `domainIdentifier` inchangé (l.273) ;
  - `clearSpotlightIndex` (l.39-41) et `deleteAllSpotlightIndex` (l.293-295) deviennent `deleteSpotlightIndex(scope:)`, qui lit les ids d'items du coffre (`getAllItemIds(scope:)`) et appelle `deleteSearchableItems(withIdentifiers:)` ;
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
  - Corriger `newFieldId` → `newFileId` (`UseCase+SafeItem.swift:757`, et non l.775 : DO2, amendée le 2026-10-05, révision 3.1).
  - Tests croisés D32.
- **8F, fichiers et caches.** Plus aucun appel à `deleteAllIcons`/`deleteAllFileDataFromStorage`/`Thumbnails.deleteAll` en dehors du reset. Purge des vignettes par `fileId`. `removeAll` du `DataCache` Nuke (`ItemIcon.swift:96-101`) à la suppression d'un coffre.
- **8G, extensions.** AutoFill : aucune identité QuickType. Share : l'inbox est traitée sur `observeIsSafeReady`, après la réinitialisation de Home.
- **8H, audit.** Grep final des opérations globales. La checklist `…AllSafes` devient obligatoire.

**Ajouts de la révision 3.1** (ajoutée le 2026-10-05, révision 3.1 ; détail et tests : [PRD-rev3.md](../PRD-rev3.md), révision 3.1, P8) :
- **SE1** (8A, 8C) : `prepareReveal()` et la purge des brouillons comparent au coffre rendu par `loadSafe(id:)` (coffre d'avant), jamais à `lastSafeId` relu après ; un `nil` compte comme « coffre différent ».
- **UX1, pas de Home vide pendant un changement de session** (8A) : état vide seulement si `isAppAuthenticated()` et si items, corbeille et contacts ont chacun émis pour le `sessionId` courant ; un publisher par coffre n'émet jamais de liste vide parce que la session s'est fermée. Recette : verrouiller depuis Home, autolock puis même coffre, A → B, B vide → A : aucune image de Home vide.
- **UX2 / audit Q6, verrouillage manuel** : **en attente** (PO, plan §5.2) : retour à la racine de Home même pour le même coffre (Android restaure la pile), et place de « Verrouiller ». À écrire comme divergence ou à aligner.
- **BU4 / audit Q7** (8B) : `BubblesDomainError` `NO_MATCHING_CONTACT` et `WRONG_CONTACT` → `Strings.Bubbles.Error.noMatchingContact` si la clé existe (elle existe, inutilisée aujourd'hui), sinon l'erreur générique, dans `BubblesDecryptMessageView` et `OneSafeAppViewModel.handleBubblesLink` (adoptée par défaut (2026-10-05), objection possible ; parité Android, ne révèle aucun autre coffre).
- **DE5** (8D) : Spotlight supprimé par les ids relevés **avant** la suppression des items (`deleteAll` DEV et Plus, *Replace*), voir P4.
- **IE2, date de l'export manuel** (8E) : id capturé au début de l'export ; `lastManualBackupDate` écrit sur ce coffre seulement (`ArchiveRepository` avec `safeId:`), ou rien si la session a changé. Test.
- **IE3, import Bubbles validé puis écrit en une fois** (8E) : valider sans rien supprimer (`bmk` présente s'il y a des contacts, une clé par contact, un contact pour chaque message et conversation) et refuser la partie Bubbles avant tout effet sinon ; suppression limitée au coffre et toutes les insertions en une écriture du Realm bubbles par `RealmManager.write(for:_:)` ; conversations orphelines écartées. Tests : échec au milieu → Bubbles existants intacts ; archive sans `bmk` → rien ne change.
- **IE4, noms de sauvegarde** (8E, PR du suffixe) : `Locale(identifier: "en_US_POSIX")` et calendrier grégorien dans `ArchiveRepositoryImpl.backupFileName`. Test : deux noms dans la même seconde diffèrent, ordre chronologique gardé.
- **Provenance d'une sauvegarde importée** (8E, Notion Q3, adoptée par défaut (2026-10-05), objection possible) : non détectée ; l'archive ne porte aucun `safeId` (D32) ; écrit en ADR §11.
- **TE6** : export = exactement les items, champs, icônes, fichiers, contacts et messages du coffre courant, dont un dossier avec icône et sans champ ; contact de A et message chiffré pour lui, déchiffré dans B → `NO_MATCHING_CONTACT`, rien écrit.
- **TE8, tests d'import** : après import dans B (et dans A avec la même archive), chaque nom de contact et chaque message se déchiffre avec les clés du coffre ; chaque contact a sa `EncConversation` et sa `ContactLocalKey` ; import Bubbles seul → `encSafeItemId` à `nil` ; aucun `RBackupRecord`, un fichier local et un placeholder iCloud → `getLastBackupURL()` rend le plus récent, proposé dans tous les coffres ; plus IE3.
- **B19, recette** : une sauvegarde auto lancée dans A, puis un passage à B : aucun snackbar de résultat dans B (règle en P7).

**Sortie** : suite d'isolation avec 2 coffres cachés, fonctionnalité par fonctionnalité :
- l'export ne contient que le coffre courant ;
- l'import dans B, en ajout et en *Replace*, laisse A intact, y compris avec la même archive importée dans A puis dans B ;
- le Spotlight de A reste en place quand on travaille dans B, et désactiver Spotlight dans B ne touche pas A ;
- la sauvegarde de B n'élague aucune sauvegarde de A ;
- changement de coffre via la LockedWindow sans aucune image de A visible ;
- archives croisées ;
- recette AutoFill avec 2 coffres.

**Dépendances** : R-A (P7).

## Comments

### 2026-10-05 — Révision 3.1

- Écarts ajoutés avant la sortie : SE1, UX1, UX2 (en attente, audit Q6), BU4 (audit Q7, adopté par défaut), DE5, IE2, IE3, IE4, TE6, TE8, recette B19, provenance d'une sauvegarde non détectée (Notion Q3). Ligne de la faute `newFieldId` corrigée (l.757, DO2).

### 2026-10-06 — Confirmé par la revue de P4

- **P8E, ids Bubbles** : tant qu'ils ne sont pas régénérés, importer dans B l'archive d'un coffre A échoue sur le premier contact de A (`storageCrossSafeWrite`), après l'effacement des données Bubbles de B (ADR 0004). La régénération prévue supprime le cas. Sinon, vérifier les collisions avant `deleteAllBubblesData()`.
- **P8E, ids d'items** : en remplacement, les ids ne sont pas encore régénérés. Le même import en remplacement dans deux coffres échoue donc sur les items. La règle de l'ADR 0005 (un parent inconnu devient la racine, ou le dossier d'import en ajout avec dossier) s'applique dès que la régénération est systématique.
- **P8D, Spotlight** : `deleteAllSearchIndex(safeId:)` (remplacement, « tout supprimer » DEV) et `reindexSpotlight(items: nil, safeId:)` appellent encore `deleteAllSpotlightIndex()`, qui efface les entrées de tous les coffres. À passer en suppression par les ids d'items du coffre, comme prévu.

### 2026-10-06 — Compatibilité des archives avec Android (vérifiée dans le code)

- **Format** : iOS et Android écrivent la même archive.
  - Même proto, `archive_version = 2` des deux côtés : `Constant.Archive.version` sur iOS (`RepositoriesConstant.swift:41`), `ArchiveSpecVersion` dans KMP. Le commentaire « Currently 1 » du proto est périmé.
  - Même zip, même PBKDF2-HMAC-SHA512 (120 000 tours), même ChaCha20-Poly1305.
  - Le plan ne change pas le format (D32), seulement le comportement : une archive contient un coffre, et sel, token et clé Bubbles viennent de son `RSafe`.
- **Pas de montée de `archive_version`.**
  - La version ne sert qu'à afficher un avertissement « format plus récent » au-delà de 2, des deux côtés. Aucun import ne se règle sur elle.
  - Les champs Bubbles et `cryptoToken` ont été ajoutés sans montée ; la montée 2 → 3 pour Bubbles (#1134) a été annulée en revue.
  - Passer iOS seul à 3 ferait afficher cet avertissement sur tous les Android actuels.
  - La constante iOS est hors de la gate `git diff develop -- oneSafe6_common oneSafe6_KMP oneSafe6_Android` : elle doit rester à 2.
- **Défauts d'interopérabilité existants, hors du plan.** Ils ne dépendent pas du multi-coffre et se corrigent côté iOS seulement :
  1. **Ordre des messages, iOS → Android** : iOS exporte l'`order` stocké, propre à chaque contact (0 pour le premier message de chaque contact). Android indexe les messages importés par `order` (`ImportEngineImpl.kt:770-779`, `Map<Float, SafeMessage>`) : avec deux contacts ou plus, des messages sont écrasés sans erreur. Correctif : exporter `order = index`, trié par contact puis par ordre, comme `AbstractExportEngine.kt:412`.
  2. **`consulted_at` vide, iOS → Android** : iOS écrit `""` pour une date nulle (`ArchiveRepositoryImpl.swift:669`), et `Instant.parse("")` fait échouer l'import Bubbles sur Android (`ImportEngineImpl.kt:744`).
  3. **Sauvegarde Android « Bubbles seulement », Android → iOS** : l'archive n'a ni clé d'item ni `cryptoToken`. iOS la refuse par `archiveNoKeyInArchive`, même avec le bon mot de passe. Correctif : vérifier par `enc_bubbles_master_key`, comme Android.
  4. **Dates à fractions de seconde, Android → iOS** : non couvert par un test. Une date illisible devient `.now` ou `nil` sans erreur.
  5. Une conversation dont la conversion SEC1 → PKCS8 échoue est retirée de l'export iOS sans erreur.
- Aucun test automatisé ne lit une archive de l'autre plateforme. Les tests croisés de D32 restent manuels (P7, P8, P12).

### 2026-10-06 — Correctifs d'interopérabilité des archives ([PR #573](https://github.com/LunabeeStudio/oneSafe6/pull/573), `fix/ios/archive-interop` vers `develop`, fusionnée le 2026-10-08)

- Corrigés côté iOS, sans toucher KMP, Android ni le proto, et avec `archive_version` toujours à 2 :
  1. ordre des messages ;
  2. `consulted_at` ;
  3. mot de passe des sauvegardes Android « Bubbles seulement ».
     La vérification passe avant le filtrage. Comme sur Android, la clé Bubbles doit se déchiffrer et au moins une clé d'item aussi ; un item dont la clé ne se déchiffre pas est écarté.
  4. dates à fractions de seconde et décalages horaires.
  5. Trouvé en chemin : les champs date Android sans secondes (`2024-08-26T00:00`) étaient illisibles sur iOS ; l'éditeur montrait la date du jour, et l'enregistrement écrasait la vraie date. Chaque forme est maintenant lue sur la chaîne entière (`wholeMatch(of:)` avec les styles de date Foundation comme composants de regex). Les formes propres à Android (à la minute, ou à fractions sans fuseau) sont lues en heure locale, comme Android les affiche ; les valeurs écrites par iOS restent en GMT.
- Défaut trouvé par la revue adverse et corrigé : sur `develop`, supprimer un contact laisse ses messages en base, et l'export les écrivait. Android ne retrouve pas leur contact (`!!`) et refuse tout l'import, items compris. L'export n'écrit plus que les messages, conversations et clés des contacts exportés. Les nouvelles suppressions sont déjà en cascade en P4 (ADR 0004).
- Limites :
  - les sauvegardes iOS faites avant ce correctif gardent leurs ordres par contact et leurs `consulted_at` vides ;
  - le décalage de fuseau entre les deux plateformes reste pour les dates écrites par iOS : iOS stocke un instant UTC, Android une heure murale. C'est une décision produit à prendre.
- Vérification :
  - `develop` n'a ni cible de tests ni correctifs Xcode 27 (#536). Les tests ont tourné sur la branche multi-coffre avec le même diff : 230 tests passent, dont 12 nouveaux (`ArchiveInteropTests`, dont 3 ajoutés avec `5d9954396`).
  - Le build `develop` passe, avec les correctifs #536 appliqués temporairement.
  - QA manuelle iOS ↔ Android : `oneSafeDev` (build `develop` avec le correctif) sur simulateur, `devBetaDebug` sur émulateur Android API 33, tous deux en Europe/Paris.
    - Sauvegarde Android → iOS, champs date `2024-08-26T00:00`, date-heure `2026-10-15T11:00` et heure `2026-10-06T21:15:04.956` : iOS affiche 26 août 2024, 15 octobre 2026 à 11:00 et 21:15, comme Android, éditeur compris.
    - Sauvegarde Android « Bubbles seulement » → iOS : refusée avec un mauvais mot de passe, importée avec le bon.
    - Archive au format des exports iOS d'avant le correctif → Android : échec « Unexpected error occurred null ». Après le correctif, l'export iOS s'importe sur Android avec les messages dans l'ordre, et les items aussi. Les valeurs date venues d'Android repassent telles quelles.
    - Dates écrites par iOS → Android : 23:16 saisi sur iOS s'affiche 9:16 PM. C'est le décalage de fuseau noté dans les limites.
    - Partage Android → iOS (`.os6lss`, sans `cryptoToken`, `enc_bubbles_master_key` vide) : mauvais mot de passe refusé, bon mot de passe accepté ensuite, 2 items importés.
    - Partage iOS → Android : mauvais mot de passe refusé, bon mot de passe accepté, l'item arrive. Sa date-heure saisie à 00:17 le 7 octobre sur iOS s'affiche « 10/6/26 10:17 PM » sur Android : le décalage de fuseau peut aussi changer le jour.
    - Avant / après sur le même simulateur et les mêmes données (build `develop` sans le correctif, puis avec) :
      - sauvegarde Android avec dates : sans le correctif, date et date-heure vides et heure 23:15 au lieu de 21:15 ; avec, les trois valeurs justes ;
      - sauvegarde Android « Bubbles seulement » : sans le correctif, refusée avec le bon mot de passe ; avec, acceptée.
    - Contact supprimé puis export, vrais builds iOS des deux côtés (sauvegarde Android importée avec Alice ×3 et Bob ×2, suppression de Bob, export, import sur Android) :
      - sans le correctif, l'export garde les 2 messages de Bob, sans contact. Sur Android, l'import (avec un item) reste sur « Import in progress » plus de 6 minutes, jusqu'à l'arrêt forcé de l'app. Témoin : l'export du même build avant la suppression s'importe en quelques secondes, Alice et Bob compris ;
      - avec le correctif, l'export n'a plus que les 3 messages d'Alice ; Android importe la sauvegarde et affiche Alice 1, 2 et 3 dans l'ordre.
    - Ordre des messages : non reproductible avec un vrai build. Les messages venus d'un import gardent leurs ordres uniques ; la collision ne touche que les messages créés sur iOS, ce qui demande une vraie conversation Bubbles entre deux appareils. Elle reste couverte par `ArchiveInteropTests` et par l'archive synthétique du 2026-10-06.
    - Hors correctif, défaut existant sur `develop` : un import affiche « mot de passe incorrect » avec le bon mot de passe quand l'app se verrouille entre l'ouverture du fichier et la saisie du mot de passe. Reproduit sous LLDB le 2026-10-07 :
      1. l'extraction se fait une fois, au déverrouillage (une seule entrée dans `processWaitingURL` avec l'URL, un seul `clearImportArchiveFiles`) ;
      2. le verrou d'inactivité (30 s par défaut) tombe pendant que l'alerte « Hey! » est affichée ;
      3. `CoreCrypto.isLoaded` passe à `false`, et un `ItemContentEnvironment` encore en vie (item ouvert plus tôt, puis retour à l'accueil) appelle `clearInMemoryInfo` → `UseCase.clearReadEditTemporaryDirectory` → `FileDirectoryManager.clearReadEditTemporaryDirectory`, qui efface tout `tmp`, `archiveInbox` et `unarchive` compris, malgré son nom ;
      4. après le déverrouillage, l'alerte garde l'`ArchiveInfo` ; au submit, `Data(contentsOf:)` échoue dans `getImportArchiveContent` et `ImportAuthenticationViewModel` affiche toute erreur comme un mauvais mot de passe.
      Écartés par la trace : une double extraction concurrente, le nettoyage de l'écran d'export (il ne touche que `tmp/archive`) et le handler de signaux d'`AppDelegate`. Correctif à décider : limiter `clearReadEditTemporaryDirectory` à `tmp/fileReadEditTemp`, et afficher une vraie erreur quand l'archive extraite manque. Le 2026-10-07, la première moitié est faite sur la branche multi-coffre par le lot 2 de P5 ([issue 06](06-p5-session-authentification.md)). `develop` garde le bug, et le message d'erreur de l'import reste à corriger.
  - Compatibilité avec les anciennes sauvegardes, vérifiée le 2026-10-07 :
    - audit de l'historique des formats et de tous les producteurs de dates, iOS et Android ;
    - import de 15 archives par le code corrigé : fichiers de test du dépôt, actuels et anciens, archive_version 1 à 3, plus les archives de la QA. Les 3 156 dates et les 319 valeurs de champs date sont lues, et toutes les clés se déchiffrent avec le bon mot de passe ;
    - iOS 16.7.10 sur un vrai iPhone X : les 23 formes de date sont lues. La version temporaire d'auto-contrôle a été installée par Apple Configurator, car Xcode 27 ne pilote plus les appareils iOS 16.
  - Régression trouvée par cet audit et corrigée (`5d9954396`) : certaines sauvegardes auto Android 6.4.6.1 et 6.4.6.2 en multi-coffre portent la clé Bubbles d'un autre coffre. Le premier correctif refusait toute l'archive. Désormais, le mot de passe se vérifie par les clés d'item quand il y en a ; les Bubbles dont la clé ne se déchiffre pas ne sont pas proposés. `UseCase.checkArchivePassword` est testé par `ArchiveInteropTests`.
  - Défauts antérieurs, inchangés :
    - les archives sans `archive_kind` (builds de dev Android 0.9 à 1.3.0, iOS avant fin mars 2023) restent refusées, alors qu'Android les accepte ;
    - une sauvegarde Android d'un coffre vide sans clé Bubbles est refusée ;
    - une valeur Android « HH:mm:ss » sans fraction (environ une fois sur mille) est lue en UTC.
  - **Tests sur la branche multi-coffre, le 2026-10-08** :
    - `develop`, avec la PR, est fusionné dans la branche multi-coffre sans conflit, et `ArchiveInteropTests` est ajouté à `oneSafeTests`, déjà relié à `UseCases` ;
    - aucun package n'est relié à la cible de test : Xcode ferait de `ZxcvbnSwift` et `TLDExtractSwift` des frameworks dynamiques que l'app n'embarque pas, et l'app planterait au lancement (recette de P5) ;
    - avec Kotlin 2.4.20 et SKIE 0.10.15 venus de `develop`, 353 tests unitaires et 13 tests hébergés passent, les builds Plus et AutoFill réussissent, et l'app se lance.

### 2026-10-07 — Repris de P5 (revue de fin de P5, lot 9)

- **Recette 8C, verrouillage pendant une création ou une édition dans A, puis login dans B** (question de Nicolas ; chemins `RSafe`, atteignables après #48) : le bloc avant déchargement de l'éditeur, rattaché à A, enregistre le brouillon dans `configuration/csid`, chiffré avec la clé de l'item. Il ne s'exécute qu'à la fermeture de A, jamais à celle de B. Après le login dans B, l'éditeur de A, toujours en vie derrière la fenêtre de verrouillage, ne déchiffre pas ce brouillon et garde ses champs vides. Le brouillon reste sur disque avec `filesAutolock`, et il est rendu si A est rouvert tant que l'éditeur vit. Rien de A n'apparaît dans B, mais l'éditeur de A reste affiché, vide, dans la session de B. Un *Enregistrer* y fait selon le cas :
  - création : `saveData()` ne trouve pas la clé du nouvel item dans B et l'écrit dans B (`saveSafeItemKey` suit le coffre courant). La sauvegarde échoue ensuite au chiffrement, car la clé maître de B ne déchiffre pas cette clé d'item. Une ligne `RSafeItemKey` de A reste dans B ;
  - édition : l'écriture d'un item de A depuis B est refusée par la règle d'écriture croisée.

  La purge de 8C (`csid`/`bimd`/`filesAutolock` effacés à l'ouverture d'un autre coffre, D22) et la remise à zéro de la navigation (`ui-lockedwindow-safe-switch`, UX2) traitent le cas. Recette : l'éditeur se ferme ; aucun champ de A n'est relu ; après un *Enregistrer* dans l'éditeur périmé, aucune `RSafeItemKey` ni `RSafeItem` portant l'id de l'item de A sous le `safeId` de B ; aucun fichier de A ne reste.
- **Tests des brouillons par coffre** (avec 8C, quand les brouillons deviennent par coffre) : enregistrer un dépôt de brouillons sur le banc UseCases, puis brouillon de A, déconnexion, A rouvert → brouillon rendu ; brouillon de A, B ouvert → brouillon jamais appliqué dans B et effacé à l'ouverture de B (D22) ; A rouvert ensuite → éditeur reconstruit depuis l'item. La bascule de coffre avec un éditeur ouvert reste dans la recette de P8.
- **Reports de P5** : cas TE6 par les use cases ; caches vidés à `closeSession` et aucun appel KMP qui survit à un changement de coffre (8B, 8D) ; `deleteItems` et les appelants d'`updateConsultedDate` (8D) ; dossiers temporaires du processus partagés par les tests (8E) ; recette de l'annulation de la vraie purge KMP (BU1, 8B), de SE8 et de BU4.
- **Défauts antérieurs relevés par la revue** (pas introduits par P5) :
  - annuler `reloadInMemoryInfoTask` (`ItemContentEnvironment`) ne fait rien : un rechargement en cours réécrit champs et vignettes après que le verrouillage les a vidés ;
  - un blocage Face ID au lancement efface `mk`/`smk` (`clearKeychainLeftoversIfNeeded`). Le propriétaire biométrique ne l'est pas encore, car le Realm data n'est pas ouvert à ce moment ; il le sera après #48 ([issue 07](07-p6-cycle-de-vie-crypto-bascule.md), obligations de #48). #48 et P8 tranchent ensemble le cas du blocage ;
  - quand l'ouverture échoue, seules les clés dérivées jetables sont effacées, pas les clés réelles reçues ;
  - le log des problèmes de chargement Realm (`DatabaseRepositoryImpl`) peut contenir le chemin du fichier.

### 2026-10-15 — Découpage en lots

Même méthode qu'en P6 et P7 : un lot = code, tests ciblés et mutations sur les gardes clés ; suite complète et builds en fin de phase. Nicolas a demandé (2026-10-15) de finir tout le code du multi-coffre d'une traite, commits à la fin : chaque lot note ses fichiers et son message de commit proposé.

1. **8A, changement de coffre** : `prepareReveal()` avant `hide()` (`LockCoordinator.onUnlock`, `performAutoLogin`), comparé au coffre rendu par `loadSafe(id:)` (SE1) ; si le coffre change : `sessionId` (`.id(sessionId)` sur `HomeCoordinator`), `BubblesNavigationModel` réinitialisé, sheets fermées, caches vidés. UX1 (pas de Home vide pendant un changement de session).
2. **8C, brouillons et état transitoire** : purge de `csid`, `bimd` et `filesAutolock` à l'ouverture d'un autre coffre (D22, SE1) ; texte de recherche restauré en mémoire pour le même coffre seulement ; tests des brouillons par coffre.
3. **8D, Spotlight** : suppression par les ids d'items du coffre (`deleteSpotlightIndex(scope:)`), réindexation du seul coffre chargé, réglage par coffre, tap vers un item absent sans effet, DE5.
4. **8E-1, sauvegardes** : liste, élagage et « restaurer la dernière » par `RBackupRecord` ; noms avec suffixe aléatoire, `en_US_POSIX` et calendrier grégorien (IE4) ; fichiers non attribués selon D20 ; IE2 (date de l'export manuel sur le coffre capturé).
5. **8E-2, import** : coffre cible capturé à l'analyse ; ids toujours régénérés ; *Replace* limité au coffre ; Bubbles validé puis écrit en une fois (IE3) ; `newFieldId` → `newFileId` ; TE6, TE8.
6. **8B, Bubbles** : liens et archives conditionnés au coffre prêt, erreur générique ; BU4.
7. **8F, fichiers et caches** : plus d'effacement global hors reset ; vignettes purgées par `fileId`.
8. **8G, extensions** : aucune identité QuickType ; inbox du Share traitée après la réinitialisation de Home.
9. **8H, audit** : grep final des opérations globales, checklist `…AllSafes`.

**Décisions en attente** : UX2 (verrouillage manuel : retour à la racine de Home, PO). BU4 et la provenance d'une sauvegarde importée sont adoptés par défaut.

### 2026-10-15 — Lot 1 : 8A, changement de coffre

- `LockedWindowDelegate.prepareReveal() -> Bool`, appelé avant `hide()` par `LockedWindow.reveal()`, utilisé par le sign-in de la fenêtre de verrouillage et par `AppState.performAutoLogin`.
  - `AppState` retient `revealedSafeId`, le coffre affiché derrière la fenêtre, posé à chaque passage en `.unlocked`.
  - Si le coffre ouvert diffère, ou s'il n'y en a pas (`nil` = coffre différent, SE1), `sessionId` est incrémenté. `HomeCoordinator` porte `.id(appState.sessionId)` : environnements, caches d'en-têtes, pile de navigation, sheets et texte de recherche en mémoire repartent de zéro. `BubblesNavigationModel.reset()` ferme Bubbles. La fenêtre se cache 0,1 s plus tard, pour laisser SwiftUI reconstruire la Home avant de la montrer (même délai que le sign-in existant).
  - Même coffre : comportement inchangé.
  - Le retour au premier plan sans verrouillage (`didBecomeActive`) garde `hide()` : le coffre n'a pas changé.
- **UX1** : une Home reconstruite démarre sur son loader, jusqu'à la première liste d'items, plus 1 s ; les publishers `.current` se taisent hors de leur session au lieu d'émettre une liste vide. Aucune image de Home vide pendant un changement de coffre, à confirmer en recette.
- **Tests** : la logique vit dans la cible app, hors de portée du banc. Recette : A → B par la fenêtre de verrouillage (aucune image de A, Bubbles fermé, sheet fermée, recherche vide) ; autolock puis A → A (pile et recherche gardées).
- `UseCase.currentSafeId()` (public) pour cette comparaison.
- **UX2** (retour à la racine même pour le même coffre) : en attente (PO), comportement actuel gardé.
- **Fichiers** : `oneSafe/Coordinators/Locked/LockedWindow.swift`, `oneSafe/AppState/AppState.swift`, `oneSafe/oneSafeApp.swift`, `oneSafe/Views/Bubbles/Navigation/BubblesNavigationModel.swift`, `Modules/UseCases/UseCase+Session.swift`.
- **Commit proposé** : `feat(ios): rebuild the Home when another safe is revealed`.

### 2026-10-15 — Lot 2 : 8C, brouillons et état transitoire

- **D22** : à l'ouverture d'un coffre différent du coffre d'avant (valeur rendue par `loadSafe(id:)`, `nil` compris, SE1), dans l'app seulement, `clearDraftsOfPreviousSafe()` efface `csid`, `bimd` et `filesAutolock`. AutoFill n'y touche jamais : son premier login a toujours un coffre d'avant `nil`, et il effacerait les brouillons de l'app. Le lancement efface déjà `csid` et `filesAutolock` ; `bimd` l'est désormais au premier login de chaque processus.
- **Déjà en place** : brouillon indéchiffrable jamais appliqué (P5) ; dossier de lecture en clair vidé à la fermeture de session (P5). Le texte de recherche n'existe plus qu'en mémoire (`SearchEnvironment.searchTextBeforeLock`), et le lot 1 le remet à zéro au changement de coffre.
- `DraftRepositoryImpl` prend `init(fileDirectoryManager:)`, branché sur le banc.
- **Tests** (`SessionTests`) : autre coffre → brouillons effacés ; même coffre rouvert → gardés ; premier coffre du processus → effacés ; session AutoFill → gardés.
- **Fichiers** : `Modules/UseCases/UseCase+Session.swift`, `Modules/Repositories/Draft/DraftRepositoryImpl.swift`, `oneSafeTests/{SessionTests,UseCaseTestBench}.swift`.
- **Commit proposé** : `feat(ios): clear the drafts when another safe opens`.
- **Mutations du lot 2** : purge retirée → les tests « autre coffre » et « premier coffre du processus » échouent.

### 2026-10-15 — Lot 3 : 8D, Spotlight

- Plus d'effacement global de Spotlight hors remise à zéro : `deleteAllSearchIndex(safeId:)` (*Replace*, « tout supprimer » DEV) et `reindexSpotlight(items: nil, safeId:)` suppriment par les ids d'items du coffre (`deleteSpotlightIndex(safeId:)`). `deleteAllSpotlightIndex()` disparaît. `clearSpotlightIndex()` (global) ne sert plus qu'à la récupération et au reset DEV, qui l'appelle désormais à la place de `deleteAllSearchIndex()`.
- L'indexation lit l'autorisation Spotlight et l'affichage de l'identifiant du coffre indexé (`settings(safeId:)`), plus celles de la session. Désactiver Spotlight dans B réindexe B sans rien (ses ids sont supprimés) et ne touche pas A.
- **Déjà en place** : DE5 (`deleteAllItems` supprime de Spotlight les ids relevés avant la suppression, P4) ; tap Spotlight vers un item d'un autre coffre sans effet (`getSafeItem(for:)` lit le coffre courant) ; `domainIdentifier` inchangé.
- **Tests** : `CSSearchableIndex` n'est pas pilotable sans hôte. Recette de sortie : le Spotlight de A reste quand on travaille dans B ; désactiver Spotlight dans B ne touche pas A.
- **Fichiers** : `Modules/UseCases/UseCase+{Indexing,App}.swift`.
- **Commit proposé** : `fix(ios): scope Spotlight deletions to the safe's items`.

### 2026-10-15 — Lot 4 : 8E-1, sauvegardes

- **Élagage par coffre et par emplacement** (D20) : `removeOldestAutoBackupsIfNeeded(safeId:location:)` garde les 4 plus récentes de ce coffre à cet emplacement avant d'écrire la cinquième, d'après ses `RBackupRecord`. Il supprime le fichier, ou son placeholder `.nom.icloud`, puis l'enregistrement. Un fichier sans enregistrement n'est jamais élagué ; ceux d'un autre coffre non plus.
- **« Restaurer la dernière »** : `getLastBackupURL()` ne propose que les fichiers attribués au coffre courant et les fichiers non attribués, visibles de tous les coffres (D20), triés par nom de fichier normalisé : un placeholder iCloud compte à sa vraie date. La mention « sauvegarde antérieure » de D20 n'a pas d'écran où vivre (il n'y a pas de liste, seulement « restaurer la dernière ») : non faite.
- **IE4** : noms `oneSafe-aaaammjj-HHhMMmSS-xxxxxxxx.ext`, avec un suffixe aléatoire de 8 caractères, `en_US_POSIX` et le calendrier grégorien. Deux sauvegardes de la même seconde ne s'écrasent plus.
- **IE2** : `setLastManualBackupDate(exportData:)` écrit la date sur le coffre des données exportées, et seulement s'il est encore ouvert. `ArchiveRepository.updateLastManualBackupDate(_:safeId:)`.
- La normalisation des noms de placeholder passe dans `BackupRecord.fileName(fromListedFileName:)`, partagée avec l'attribution des sauvegardes legacy.
- **Tests** (`AutoBackupTests`) : élagage limité au coffre (5 de A, 5 de B, un non attribué → seule la plus ancienne de A part) ; dernière sauvegarde du coffre, ou non attribuée plus récente ; date de l'export manuel jamais écrite si un autre coffre s'est ouvert ; deux noms de la même seconde différents et au bon format.
- **Mutations** : élagage sur tous les coffres, visibilité sans filtre, date sans garde → les tests visés échouent.
- **Fichiers** : `Modules/UseCases/UseCase+Archive.swift`, `Modules/Repositories/Archive/ArchiveRepositoryImpl.swift`, `Modules/Protocols/Repositories/ArchiveRepository.swift`, `Modules/Repositories/Migration/MigrationRepositoryImpl.swift`, `Modules/Model/Archive/BackupRecord.swift`, `oneSafe/Views/Settings/Export/ExportViewModel.swift`, `oneSafeTests/AutoBackupTests.swift`.
- **Commit proposé** : `feat(ios): keep five backups per safe and show only its own`.

### 2026-10-15 — Lot 5 : 8E-2, import

- **Coffre cible** : l'analyse retient le coffre de la session (`ArchiveInfo.targetSafeId`). La finalisation lève `archiveImportStagingMismatch` (nouveau cas d'`AppError`, message par défaut) si un autre coffre est ouvert, avant tout effet.
- **Ids toujours régénérés** : `needRegenerateIds: false` disparaît, *Replace* compris. Un parent inconnu devient la racine (ADR 0005). La même archive s'importe donc dans deux coffres.
- **Bubbles, validé puis écrit en une fois (IE3)** :
  - `prepareBubblesDataImport(…)` lit la zone d'import, exige la clé Bubbles de l'archive dès qu'il y a des contacts, déchiffre et rechiffre une clé par contact, et lève sinon. Tout cela se fait avant la suppression des items du *Replace* : une archive sans clé Bubbles ne change rien.
  - Remappage : nouvel id pour chaque contact ; clés, messages (nouvel id aussi) et conversations suivent ; `safeId` du contact = coffre cible (`RContactImport.safeId` ignoré).
  - Les messages et conversations sans contact sont écartés. C'est un choix : refuser l'archive entière aurait rejeté des sauvegardes iOS faites avant le correctif #573, qui contenaient des messages de contacts supprimés.
  - `encSafeItemId` des messages importés passe à `nil` : les ids d'items sont régénérés et le lien pointerait dans le vide (TE8 le demande pour un import Bubbles seul ; appliqué à tous).
  - `BubblesImportRepository.replaceBubblesData(…, safeId:)` : une écriture du Realm bubbles qui vérifie qu'aucun id de contact n'existe dans un autre coffre (`storageCrossSafeWrite`), efface les Bubbles du coffre (contacts, clés, messages, messages envoyés, conversations, handshakes) puis insère tout. Un échec ne laisse rien à moitié. `deleteAllBubblesData()` et les insertions une par une via les repositories KMP ne servent plus à l'import.
  - La progression de la lecture Bubbles n'est plus rapportée à l'écran (elle passe avant la barre de progression de l'import).
- **`newFieldId` → `newFileId`** : déjà corrigé dans le code actuel.
- **Tests** (`SafeArchiveExportTests`) :
  - même archive de A importée en *Replace* dans B puis dans A : chaque coffre a ses items et contacts avec de nouveaux ids, la clé du contact se déchiffre avec la clé Bubbles du coffre, le message suit son contact et perd son `encSafeItemId`, et l'autre coffre reste intact (TE8) ;
  - import analysé dans A et finalisé dans B → refusé, rien d'écrit ;
  - archive avec contacts mais sans clé Bubbles → refusée, items, contact et message de B intacts (IE3).
- **Mutations** : garde du coffre cible retirée ; clé Bubbles manquante ignorée en silence ; ids de contacts gardés (collision avec A) ; et, reporté du lot 2, purge des brouillons inconditionnelle. Toutes détectées.
- **Fichiers** : `Modules/UseCases/UseCase+Archive.swift`, `Modules/Model/Archive/ArchiveInfo.swift`, `Modules/Errors/AppError.swift`, `Modules/Protocols/Repositories/Import/BubblesImportRepository.swift`, `Modules/Repositories/Import/BubblesImportRepositoryImpl.swift`, `oneSafeTests/SafeArchiveExportTests.swift`.
- **Commit proposé** : `feat(ios): import an archive into its target safe with fresh ids`.

### 2026-10-15 — Lot 6 : 8B, Bubbles

- **BU4** : `OSError.errorDescription` rend `Strings.Bubbles.Error.noMatchingContact` pour `BubblesDomainError` `NO_MATCHING_CONTACT` et `WRONG_CONTACT`. `BubblesDecryptMessageView`, le lien Bubbles de `oneSafeApp` et l'inbox de la Home affichent tous `localizedDescription`. Le message ne révèle aucun autre coffre.
- **Déjà en place** : liens et archives traités une fois le coffre authentifié (`handleBubblesLink` attend `observeIsAppAuthenticated()`, l'inbox attend `isAppAuthenticated` dans `HomePathBar`) ; données Bubbles de l'export lues par l'id du coffre (P4, P7) ; purge des messages envoyés après l'ouverture de session avec le délai du coffre (P5.1, P7).
- **Tests** : affichage dans la cible app, hors du banc. Recette : message chiffré pour un contact de A, déchiffré dans B → « aucun contact ne correspond ».
- **Fichiers** : `oneSafe/Utils/KMP/OSError+Extension.swift`.
- **Commit proposé** : `feat(ios): show no matching contact for a message of another safe`.

### 2026-10-15 — Lots 7 et 8 : 8F fichiers et caches, 8G extensions

- **8F, vérifié, rien à changer** : `deleteAllIcons`, `deleteAllFileDataFromStorage` et `Thumbnails.deleteAll()` ne sont plus appelés que par la récupération et le reset. Les vignettes sont purgées par `fileId` (`removeFileFromStorage(fileId:)`, `deleteAllItems`). Le vidage du `DataCache` Nuke à la suppression d'un coffre relève de P11.
- **8G, vérifié** : rien n'enregistre d'identité QuickType (`ASCredentialIdentityStore` absent). L'inbox du Share est traitée par `HomePathBar` une fois le coffre authentifié ; la Home étant reconstruite à chaque changement de coffre (lot 1), elle l'est après la réinitialisation.

### 2026-10-15 — Lot 9 : 8H, audit

- Grep des accès transverses (`…AllSafes`, `objectsAllSafes`) et des effacements globaux : chacun a une raison (collision d'ids avant insertion, contrôle d'appartenance avant suppression, filtre par les ids du coffre, migration B1 ; zone de transit d'import, file des messages entrants, récupération et reset). La liste et la règle « tout nouvel accès transverse y entre avec sa raison » sont dans `oneSafe6_iOS/CLAUDE.md` (*Cross-safe access checklist*).
- **Test cassé par le lot 5 et corrigé** : `ArchiveImportTests` construit son `ArchiveInfo` sans passer par l'analyse ; son aide retient maintenant le coffre cible, comme l'analyse.
- **Fichiers** : `oneSafe6_iOS/CLAUDE.md`, `oneSafeTests/ArchiveImportTests.swift`.

### 2026-10-15 — Fin de P8 côté code

- Lots 1 à 9 faits, non commités. Suite complète verte : 496 tests unitaires et 13 hébergés. Builds oneSafe (Debug), oneSafePlus (DebugPlus) et AutoFillCredentialProvider (Debug) réussies.
- **Reste, hors code** :
  - la recette de sortie avec deux coffres cachés (menu DEV) : export, import en ajout et en *Replace* dans les deux coffres, Spotlight, élagage, changement de coffre par la fenêtre de verrouillage sans image de A, AutoFill avec deux coffres, archives croisées iOS ↔ Android ;
  - les recettes notées par lot : 8A (Home reconstruite), 8B (BU4), 8C (éditeur de A ouvert puis login dans B), B19 (snackbar de sauvegarde) ;
  - UX2 (verrouillage manuel : retour à la racine de Home, PO).

### 2026-10-15 — Recette AutoFill avec 2 coffres (simulateur)

- Fournisseur « oneSafe 6 Dev » activé par Nicolas. A avec les items de découverte, B vide, app verrouillée. Page de connexion locale (`127.0.0.1:8765`) dans Safari, « Passwords » → oneSafe 6 Dev.
- Sign-in AutoFill sans « + ». Mot de passe de B : aucun item, « bank » → aucun résultat. Fermeture, réouverture, mot de passe de A : « My Instagram » (identifiant de A) proposé ; le choisir remplit l'identifiant et le mot de passe dans Safari.
- Non fait : AutoFill ouvert sur B pendant la suppression de B (P11), AutoFill avant la première ouverture de l'app après une mise à jour (P7).

### 2026-10-16 — Recettes Bubbles entre coffres et import/export (simulateur)

- **Bubbles, A ↔ B sur le même appareil**, par lien (Copy, puis `simctl openurl`) :
  - A invite un contact « Bob » ; B ouvre l'invitation et la nomme « Alice » ;
  - la réponse de B ouverte dans C, sans contact, est refusée avec « No contact matching the encrypted message » (BU4), et rien n'est écrit dans C ;
  - la même réponse ouverte dans A affiche « Invitation accepted » ;
  - le message de A s'ouvre dans B, après l'onboarding Bubbles de B, jamais commencé.
- **Export de A** : « 11 items et 1 conversation » ; archive de 530 Ko enregistrée dans Fichiers.
- **Import dans C vide** : la sauvegarde est protégée par le mot de passe de A (indice daté). Choix items + Bubbles, avertissement « Bubbles works only on one device », puis « Import to Home » : C a les 11 items et la conversation Bob.
- **Import dans C non vide**, items seuls : « Import to a folder » ou « Override existing content ». Le remplacement, confirmé, laisse 11 items dans C (pas 22) et la conversation Bob, puisque Bubbles n'est pas réimporté.
- **A intact** après les deux imports : 11 items et la conversation Bob.

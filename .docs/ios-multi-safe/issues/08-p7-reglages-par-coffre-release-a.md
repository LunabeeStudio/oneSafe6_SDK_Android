# P7 : Réglages par coffre, AppState et AutoFill, puis **Release A** (L)

Status: in-progress

Source : [PRD.md](../PRD.md) (révision 2), §8 « Plan par phases ». Nommage, tâches et phases à jour : [PRD-rev3.md](../PRD-rev3.md), §4 « P7 », qui prévaut.

Dépendances : P6.

**Gaps** : ui-settings-environment, data-per-safe-settings-store (bascule), data-app-visit-per-safe (bascule), kmp-koin-bootstrap-settings, kmp-datasource-safeid-honoring (délai de renvoi), auth-autolock-settings-per-safe, ui-appstate-per-safe-behaviours, auth-password-verification-per-safe, feat-clipboard-per-safe, ui-home-sort-display-per-safe, feat-sorting-positions (options), feat-backup-settings-per-safe, feat-backup-ownership-storage (écriture des enregistrements), data-backup-ownership (écriture), feat-bubbles-settings-per-safe, auth-autofill-extension-session, feat-autofill-session-isolation, feat-autofill-signin-and-migration, ui-autofill-extension, ui-home-lock-action, ui-strings-loco (R-A), crashlytics-patch-maintenance (R-A), rev-archive-cross-platform (smoke).

**Tâches**
1. **Activer B2.** Les fonctions `UseCase` de réglages gardent leurs noms et lisent le `RSafe` courant ou `GlobalSettingsRepository` (D13). La première écriture de réglage sur #1 pose `legacyStale` (D46). La migration se fait écran par écran : AppState/oneSafeApp, sécurité, personnalisation, sauvegardes/avertissements, Bubbles/Home, UseCases.
2. **`MessagingSettingsRepository`** : implémentation Swift qui lit le `safeId` reçu. `AppDelegate` l'injecte, et `KoinHelper` ne change pas.
3. *(Retiré en révision 3 : pas de `SettingsEnvironment`. Les view models gardent la façade `UseCase.get…`/`observe…`, qui suit le coffre courant.)*
4. **`AppState`** :
   - minuteur d'inactivité relancé à chaque ouverture de session ;
   - proximité active seulement tant qu'un coffre est déverrouillé, avec l'option du coffre ; à la fermeture, coupée une fois le capteur découvert, ou au passage en arrière-plan (D41 précisée le 2026-10-08 : la couper capteur couvert rallumait l'écran juste après un verrouillage par proximité) ;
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

**Ajouts de la révision 3.1** (ajoutée le 2026-10-05, révision 3.1 ; détail et tests : [PRD-rev3.md](../PRD-rev3.md), révision 3.1, P7) :
- **SE3 avec SE2, même PR** (tâche 1) : un getter par coffre ne lève jamais quand `RSafe(lastSafeId)` ou `RSafe(courant)` manque ou est invalidé (défaut et `log` du cas, leçon d'Android #1259) ; un setter par coffre sans session lève `AppError.storageSafeNotLoaded` et n'écrit jamais `RSafe(lastSafeId)` ; une écriture vers un autre coffre prend `safeId: String` ; les effets de bord actuels des setters restent dans la même écriture `RSafe`. Livré avec la date de vérification de P5.2 écrite pour le coffre trouvé (SE2), sinon chaque login par mot de passe échoue. Tests : `closeSession`, puis `update…(_:)` lève, `RSafe(lastSafeId).settings` inchangé ; `lastSafeId` sur un coffre supprimé → défauts sans erreur ; SE2 à deux coffres, dans `SessionTests` : A par Face ID, verrouillage, B par mot de passe → date de B ≈ maintenant, date de A inchangée (ajoutée le 2026-10-05, révision 3.1, venu de l'issue 06).
- **ST2** (tâche 1) : chaque setter de réglage change sa seule propriété de `RSafeSettings`, avec relecture dans l'écriture.
- **BU6** (tâche 2) : `__bubblesResendMessageDelayInMillis(safeId:)` rend `MessageResendDelay.defaultValue` si `RSafe(safeId)` manque ou est en `pendingDeletion`, `log` sans id. Test avec un `KotlinUuid` inconnu.
- **RE4, publishers par coffre et déclencheurs** (tâches 4 et 6) : chaque publisher par coffre est `map(\.settings.x).removeDuplicates()`, lecture unique (`first()`) là où l'UI attend une valeur ; `OneSafeAppViewModel` ne lance `startAutoBackup()`, `cleanBinIfNeeded()` et la purge des messages envoyés que sur une transition (non authentifié → authentifié, ou changement de `observeCurrentSafeId()`). Test : 5 `updateLastOpened` sur le coffre courant → aucune émission de `observeIsAutoBackupEnabled()`, une seule sauvegarde.
- **RE3** : `WarningsEnvironment.stopObservers()` annule aussi `observeHasContentCancellable` (ou entrées construites par `observeCurrentSafeId().map { … }.switchToLatest()`). Recette : verrouiller, rouvrir le même coffre, ajouter le premier item → les avertissements réagissent.
- **RE2 / audit Q5, délai du premier avertissement** : **en attente** (PO, plan §5.2) ; la valeur décidée sera écrite par `SafeSettings.defaultValue(now:)` et par B2, et l'écriture de `WarningsEnvironment.initializeLastDismissDatesIfNeeded()` sera retirée.
- **TE9, décision des avertissements** : extraite de `WarningsEnvironment` dans une fonction pure d'UseCases, matrice d'Android (#1205, #1210, #1214) plus deux coffres.
- **IE1, `createAutoBackup` sur l'id capturé** (tâche 6) : `getArchivableData`, `getBubblesDataForExport` (`RSafe(id).encBubblesMasterKey`), lecture des options, élagage et `lastAutoBackupDate` prennent l'id capturé ; `lastAutoBackupDate` écrit dans la même écriture que `save(backupRecord:)` ; session revérifiée au début et avant le stockage ; `createAutoBackup()` ignore un appel tant qu'une sauvegarde du même coffre tourne. Test : ouvrir un autre coffre pendant la sauvegarde → ni archive ni `RBackupRecord`.
- **DE1** (tâche 6) : `cancelAutoBackup(safeId: String) async` n'annule que si l'id capturé par la tâche suivie correspond ; aucune API de fond n'a d'id optionnel qui retombe sur la session.
- **B19, snackbar de la sauvegarde auto** (tâche 6, spec Notion B) : `OneSafeAppViewModel.autoBackupState` ne s'affiche que dans le coffre qui a lancé la sauvegarde, et est effacé au changement de coffre ; jamais montré dans un autre coffre.
- **BU1, déclencheur et recette** : la purge des messages envoyés passe par `UseCase.removeOldSentMessages()` (P5.1), déclenchée sur transition (RE4). Recette : scénario de KMP #34 (contacts et messages anciens, 50 allers-retours rapides arrière-plan / premier plan), compte de `RSentMessage` avant et après.
- **TE4, recette `AppState`** : démarrage à froid, #1 migré avec proximité et autolock non par défaut, puis login → effets de #1 ; A (proximité, 30 s) puis B (jamais, 5 min) → effets de B ; `closeSession` coupe la proximité une fois le capteur découvert, ou au passage en arrière-plan (D41 précisée le 2026-10-08).
- **Presse-papier** (tâche 5, Notion Q5, adoptée par défaut (2026-10-05), objection possible) : parité, l'expiration est fixée à la copie ; rien n'efface le presse-papier au verrouillage.

**Sortie Release A** :
- régression complète avec un coffre ;
- mise à jour depuis l'App Store, y compris des sauvegardes iCloud non téléchargées et une install antérieure au Realm bubbles ;
- AutoFill avant et après la première ouverture de l'app ;
- `.bootstrapping` provoqué en DEV, puis « Réessayer » ;
- réglages relus après verrouillage et redémarrage ;
- nouvelle sauvegarde R-A enregistrée dans `RBackupRecord` (local et iCloud) ;
- suspension sans clé en mémoire ;
- archives iOS R-A ↔ Android ;
- sortie de P1 refaite sur le code de R-A (cas repris de P1 le 2026-10-08, dans les commentaires) ;
- 14 langues ;
- patch Crashlytics vérifié ;
- checklist §9.1 relue ;
- TestFlight long.

Livraison avec `multiSafeUI` désactivé et le menu DEV masqué. **Dépendances** : P6.

## Comments

### 2026-10-05 — Révision 3.1

- Écarts ajoutés avant la sortie : SE3 avec SE2 (même PR), ST2, BU6, RE2 (en attente, audit Q5), RE3, RE4, TE9, IE1, DE1, B19 (snackbar de la sauvegarde auto seulement dans le coffre qui l'a lancée), BU1 (déclencheur et recette de KMP #34), TE4, et la parité du presse-papier au verrouillage (Notion Q5).

### 2026-10-07 — Repris de P5

- **Loader du sign-in** (P5.3) : l'`IconButton` du sign-in n'a pas d'état de chargement, et son rendu est une décision de design. À livrer avant R-A, puisque PRD-rev3 §6.2 le liste parmi les changements visibles de la release (« erreur générique avec loader au sign-in »). Jusque-là, le bouton reste désactivé pendant le login.
- **TE4, test unitaire** : à écrire avec P7.1 sur le banc UseCases, quand `getInactivityAutolockOption()` lira le coffre courant : A (30 s) puis B (5 min) → l'option de B après l'ouverture de B.
- **Proximité**, sur un appareil réel (non simulable) :
  - vérifié le 2026-10-08 ([issue 06](06-p5-session-authentification.md), recette sur appareil réel) : l'écran reste éteint après un verrouillage par proximité, puis la surveillance se coupe une fois le capteur découvert ; verrouillage capteur couvert puis passage en arrière-plan → surveillance coupée ; le capteur n'éteint jamais l'écran sur le sign-in ;
  - reste à vérifier : un autologin qui réussit capteur couvert est suivi d'un verrouillage ; avec P7.1, la surveillance suit l'option du coffre ouvert.

### 2026-10-08 — Repris de P1 : sortie de P1 à refaire sur le code de R-A

La vérification de la sortie de P1 ([issue 02](02-p1-durcissement-mono-coffre.md), entrée du 2026-10-08) a trouvé ces cas vérifiés seulement dans un scénario voisin, ou pas du tout pour la montée de version. Ils entrent dans la recette de la Release A, sur des clones, jamais sur l'original :

- **Protocole** : noter l'udid de l'original et vérifier qu'aucun build de la branche ne l'a ouvert, sinon prendre un simulateur neuf peuplé par le build de référence ; l'éteindre puis le cloner ; sur des données migrées, ne jamais réinstaller un build plus ancien, mais supprimer le clone et recloner l'original ; consigner les udid et les reprises.
- **Montée de version** (build `develop` ou App Store → R-A) :
  - SMOKE-P0 d'abord sur le build de référence : onboarding ou login, items, recherche, Bubbles, AutoFill, export ;
  - préparation : contacts Bubbles et un message envoyé, texte de recherche puis verrouillage avec `configuration/st` présent dans l'app group (sinon recommencer), puis app déverrouillée et mise en arrière-plan, qui écrit `almk`, `alsmk` et `albmk` ;
  - installation de R-A par-dessus sans rouvrir l'app ; au premier lancement, sign-in demandé sans autologin, et les trois items d'autologin effacés ;
  - login accepté par mot de passe, puis par Face ID si elle était activée ;
  - contacts, conversations et messages envoyés présents ; un nouveau message part et arrive sur l'autre appareil ;
  - sur une copie du fichier bubbles (son nom est dans `configuration/bbls`), `RContact.safeId` et `RSentMessage.safeId` valent `Safe.migratedSafeId` sur toutes les lignes ;
  - plus de `configuration/st`, champ de recherche vide ;
  - autologin normal après un aller-retour en arrière-plan dans le délai.
- **Install d'avant Bubbles, ou bubbles refusé** (pas de `configuration/bbls`, `db/db` hérité ou fichier inconnu dans `db/`) :
  - login d'AutoFill accepté par mot de passe et par Face ID, items listés, remplissage fait, toujours aucun `configuration/bbls` ensuite ;
  - écran Bubbles et « Envoyer avec Bubbles » : carte d'erreur par défaut, sans onglets, « + », scan ni onboarding ;
  - entrées bloquées sans plantage : « + » et nouveau contact, « Créer une invitation », scan, déchiffrement d'un message, conversation, lien Bubbles depuis Safari (snackbar), barre de chemin de l'accueil ;
  - avertissements de l'accueil (sauvegarde, vérification du mot de passe) toujours affichés quand leurs conditions sont réunies ;
  - export manuel et sauvegarde auto réussis, archives sans données Bubbles, log « Bubbles data not exported » à chaque fois, archives réimportables ;
  - import d'une archive avec Bubbles coché : échec avant toute écriture ; même archive avec Bubbles décoché : items importés, sans contact ni message ;
  - `bmk` absente : générée au login (mot de passe puis Face ID), invitation Bubbles possible, la même `bmk` se déchiffre après relancement.
- **Recherche refusée** (pas de `configuration/srch`, fichier inconnu dans `db/`) : carte d'erreur par défaut dans l'app et dans AutoFill ; AutoFill liste ses items sans suggestions.
- **Cycle de vie et verrouillage** :
  - 50 allers-retours rapides en `.unlocked` : ni plantage, ni blocage sur la protection, session et données intactes ;
  - Réglages > Verrouiller puis arrière-plan aussitôt, sans puis avec un brouillon d'édition : protection, puis sign-in seul au retour, ni autologin, ni clés rechargées, ni items d'autologin écrits ;
  - un des trois items d'autologin retiré du keychain : l'app reste verrouillée ;
  - texte de recherche restauré dès le premier verrouillage puis au second, sans `configuration/st` ;
  - bouton latéral en `.unlocked` avec un brouillon d'item, puis avec un brouillon de message Bubbles (appareil réel) : brouillon rendu, autologin dans le délai, sign-in avec clés effacées au-delà ;
  - Face ID dans la LockedWindow : pas de second verrouillage ;
  - retours d'arrière-plan depuis le sign-in, l'onboarding et la récupération, avant et après le délai : protection masquée, rien de bloqué ;
  - bouton latéral juste après la validation du mot de passe : autologin dans le délai, login au-delà, jamais de coffre ouvert sans l'un des deux ;
  - retour après le délai « changement d'app » : login demandé ;
  - échec forcé de `persistMasterKeysBeforeAutoLock()` : login au retour, sans autologin ; noter si Face ID se propose seul.
- **Messages du sign-in** : `configuration/dbn` déplacé dans l'app ; déplacé puis illisible dans AutoFill → « Something went wrong », sans nom de cas ni fichier recréé ; mauvais mot de passe dans l'app et dans AutoFill → message inchangé.
- **`bmk` indéchiffrable** : login refusé dans l'app et dans AutoFill (mot de passe et Face ID) avec le message par défaut, `bmk` relue identique, rien de régénéré.
- **Installation** : réinstallation avec keychain résiduel → onboarding propre, sans Face ID ni autologin, puis Face ID réactivable ; `isFirstInstallDone` faux sur une install avec données → keychain gardé, login par mot de passe et Face ID ; onboarding biométrique tué après l'écriture de `mk` puis refait sans biométrie → aucun Face ID au sign-in, `bmk` intacte.
- **Récents** : item ouvert dans l'app, puis item rempli depuis AutoFill → en tête des récents, autres champs inchangés.
- **Menu Debug** (`oneSafeDev`) : l'interrupteur « Multi-safe UI » garde son état après fermeture du menu et après relancement de l'app.

### 2026-10-08 — Repris du lot 4 de P6 : archives

Constats de la revue du lot 4 ([issue 07](07-p6-cycle-de-vie-crypto-bascule.md)), à traiter avec `createAutoBackup()` (P7.6) :
- `archive()` écrit dans un dossier temporaire fixe (`NSTemporaryDirectory()/archive`), sans exclusion mutuelle. Deux archives simultanées peuvent se mélanger : par exemple la sauvegarde auto de A, qui continue après le verrouillage, et un export de B. Le `clearArchiveExportFiles()` d'un chemin d'erreur peut aussi effacer une archive en cours. Une archive en vol unique, ou un dossier par export ;
- une déconnexion suivie d'un re-login sur le même coffre pendant la lecture des données fait perdre les conversations Bubbles sans faire échouer l'export (le `try?` de la conversion de clé). Capter le compteur de déconnexions avec les données et le revérifier avant l'archive ;
- un changement de mot de passe pendant la sauvegarde auto est refusé par `backupOnSafe` (`storageConcurrentCryptoChange`) : la sauvegarde échoue au lieu de produire une archive illisible. Le changement de mot de passe pourrait aussi annuler et attendre la sauvegarde auto du coffre, comme `deleteSafe`.

### 2026-10-14 — Découpage en lots

Même méthode qu'en P6 : un lot = code, tests ciblés et mutations sur les gardes clés ; la revue ciblée, la suite complète, les builds (oneSafe, oneSafePlus, AutoFill) et la recette simulateur tournent en fin de phase. Les numéros P7.x renvoient aux tâches de PRD-rev3 §4 « P7 ». Nicolas a demandé (2026-10-14) d'enchaîner les lots et de faire les commits plus tard : chaque lot note ses fichiers et son message de commit proposé dans son entrée.

1. **B2, socle des réglages par coffre** (P7.1, SE2, SE3, ST2, D14, D46) : les membres par coffre de `SettingsRepositoryImpl`, `AppRepositoryImpl`, `PasswordVerificationRepositoryImpl` et `ArchiveRepositoryImpl` lisent et écrivent `RSafe(courant).settings` (sections `MARK` par coffre / global, `GlobalSettingsRepository` pour le global, D13) ; repli D14 en lecture seulement (`lastSafeId` puis défaut, jamais d'erreur) ; setter sans session → `storageSafeNotLoaded` ; un setter change sa seule propriété, avec relecture dans l'écriture ; la première écriture sur #1 pose `legacyStale`. Domaine par domaine : `AppState`/`oneSafeApp`, sécurité, personnalisation, sauvegardes et avertissements, Bubbles et Home. Noms `UseCase` inchangés. Tests SE2 + SE3 de PRD-rev3.
2. **Publishers et déclencheurs** (P7.4, RE4, RE3, P7.11/BU1) : publishers par coffre en `map(\.settings.x).removeDuplicates()` ; `OneSafeAppViewModel` ne lance sauvegarde, corbeille et purge des messages envoyés (`UseCase.removeOldSentMessages()`) que sur une transition ; `WarningsEnvironment` réagit après un re-login sur le même coffre ; nouveau tri de `RootItemsEnvironment` au changement de coffre. Test RE4.
3. **Délai de renvoi Bubbles** (P7.2, BU6) : `__bubblesResendMessageDelayInMillis(safeId:)` lit `RSafe(safeId)`, défaut sans erreur si absent ou en `pendingDeletion`. Test BU6.
4. **Session et `AppState`** (P7.5 et tâche 4 de l'issue) : rappel de vérification par coffre lié au propriétaire biométrique ; presse-papier lu à la copie (`MessageView` → `UseCase.copy`) ; conseil de sauvegarde depuis `RSafe.createdAt` ; haptique et compteur du snackbar globaux ; minuteur d'inactivité relancé à chaque ouverture de session ; proximité selon l'option du coffre ouvert. Tests TE4 (unitaire) et TE9 (décision pure des avertissements). RE2 attend sa valeur (PO) : défaut actuel gardé, à reprendre.
5. **Sauvegardes** (P7.6, IE1, DE1, B19) : `createAutoBackup()` sur l'id capturé avec son acteur, `cancelAutoBackup(safeId:)`, un `RBackupRecord` par emplacement écrit, `save(backupRecord:)` relit `RSafe` dans l'écriture, snackbar seulement dans le coffre qui a lancé la sauvegarde ; plus les trois constats du lot 4 de P6 (dossier temporaire d'archive sans exclusion, compteur de déconnexions, changement de mot de passe pendant la sauvegarde). Tests IE1, DE1.
6. **AutoFill** (P7.7) : `logout()` au début et à la fin de chaque requête, boucle de login de P5, recherche liée à la session, `updateLastOpened` et date de vérification, écran « aucun coffre », relecture du `RSafe` avant `completeRequest`.
7. **Home > « Verrouiller »** (P7.8), et le loader du sign-in repris de P5 si son rendu est décidé.
8. **Loco R-A et patch Crashlytics** (P7.9, P7.10) : demandent Nicolas (Loco est un service externe ; le patch demande de retirer `FirebaseCrashlytics` du target `Model` dans Xcode). Préparation seulement : liste des clés et textes proposés, commandes.

**Puis** : revue ciblée (stockage des réglages, sauvegardes, AutoFill), suite complète, builds, recette simulateur (TE4 hors proximité, RE3, BU1 avec 50 allers-retours), et la sortie Release A, en grande partie manuelle (mise à jour App Store, TestFlight, archives Android, 14 langues, appareil réel).

**Décisions en attente** : RE2 (délai du premier avertissement, PO), rendu du loader du sign-in (design), textes Loco R-A (« aucun coffre » d'AutoFill).

### 2026-10-14 — Lot 1 : B2, réglages par coffre (lot 3 compris)

- **Socle** : `SafeSettingsStore` (Repositories, interne) lit et écrit `RSafe.settings` ; `SafeRepositoryImpl.settings(safeId:)` et `updateSettings(safeId:_:)` lui délèguent.
  - Lecture du coffre courant : celui de la session, sinon `lastSafeId`, sinon les défauts. Un coffre absent ou en `pendingDeletion` donne les défauts, avec un `log` du seul nom de cas (SE3, D14).
  - Écriture du coffre courant : par `requireCurrentSafeId()`, donc `storageSafeNotLoaded` sans session, jamais vers `lastSafeId`. Chaque écriture relit la ligne dans `write(for:)` et ne change que ses champs (ST2). Toute écriture sur #1 pose `legacyStale` dans la même écriture (D46), y compris la date de vérification du login par mot de passe.
  - Publishers : `currentSafeIdPublisher`, puis le publisher Realm de la ligne, puis `map(\.settings.x).removeDuplicates()` (forme RE4). Sans session, la valeur de repli.
- **Repositories** : les membres par coffre de `SettingsRepositoryImpl`, `AppRepositoryImpl`, `PasswordVerificationRepositoryImpl` et `ArchiveRepositoryImpl` passent par le store, en sections `// MARK: - Per safe -` et `// MARK: - Global -`.
  - Pas de `GlobalSettingsRepository` : PRD-rev3 §2.14 l'écarte, et prévaut sur le découpage. Le global reste dans UserDefaults : haptique, compteur du snackbar de proximité, autorisation iCloud du file system, installation, traduction, « Soutenez-nous », ordre des messages, délai en minutes (`DEV`/`PLUS`).
  - Les setters par coffre lèvent. `observeProximityLockOption()`, `observeLastAutoBackupDate()` et `observeLastManualBackupDate()` (ex-`lastManualBackupDate()`) rendent un `AnyPublisher` (§2.5). `getResendMessageDelay()` n'est plus optionnel. `setLastManualBackupDate(_:)` devient `updateLastManualBackupDate(_:)`.
  - Effets de bord dans la même écriture : `updatePasswordVerificationOption` remet la date de vérification ; `updateAutoBackupICloudIsEnabled(false)` coupe aussi le local. La façade n'écrit plus la date sur `Safe.migratedSafeId` (reste de P5).
  - SE2 : `updateLastPasswordEnterWithSuccessDate(safeId:)` écrit `RSafe(safeId)`. Plus rien n'écrit `lpvt`.
- **Façade** : noms `UseCase` inchangés.
  - Les setters qui levaient lèvent toujours. Les autres gardent leur signature et journalisent l'échec (`updateSafeSetting`, domaine et code, sans id) : une écriture sans session n'arrive qu'en course avec un verrouillage, et un `try?` dans les `didSet` des 17 appelants ne dirait rien.
  - `shouldShowPasswordVerification()` initialise la date du coffre ouvert quand elle manque, comme le faisait la lecture de `lpvt` (B1 la laisse vide si `lpvt` manquait).
- **B2 branché** : `runLaunchSequence()` lance `migrateLegacySettingsIfNeeded()` juste après B1 ; il n'était appelé que par le menu DEV. Une erreur laisse `.bootstrapping` et « Réessayer » : aucun écran ne peut écrire un réglage avant l'import, qui l'écraserait.
- **Nettoyage** :
  - `UserDefaultsManager` et `UserDefaultsKey` perdent les 21 propriétés par coffre ;
  - `FileDirectoryManager` perd les lecteurs, écrivains et sujets des options de `configuration/` (`iao`, `bcaao`, `cpo`, `pvi`, `lpvt`, `plo`), que seul `MigrationRepository` lit encore, en brut ;
  - `setFirstInstallDoneDate()` ne remet plus `hideAutoBackupAdvice` : chaque coffre naît avec le défaut.
- **UI** : les cinq environnements qui suivent le tri reçoivent sur le main (`.receive(on: RunLoop.main)`), car le publisher Realm émet sur sa file.
- **Lot 3 (BU6), fait ici** : `__bubblesResendMessageDelayInMillis(safeId:)` lit `RSafe(safeId)`. Un coffre inconnu ou en suppression donne `MessageResendDelay.defaultValue`, avec un `log` sans id.
- **Tests** :
  - nouveau `SettingsRepositoryTests` (14 tests) : lecture du coffre de la session ; repli sur `lastSafeId` ; défauts sans coffre et sur un `lastSafeId` supprimé ; setter sans session qui lève sans toucher `lastSafeId`, setters non levants compris ; ST2 ; date remise avec l'option ; iCloud coupé coupe le local ; `legacyStale` posé sur #1 et pas sur un autre coffre ; publisher A (30 s) puis B (5 min), le TE4 unitaire ; trois cas BU6 ;
  - `SessionTests` : SE2 à deux coffres. A est ouvert sans mot de passe, comme par Face ID ; B l'est par mot de passe. La date de B vaut à peu près maintenant, celle de A est inchangée, et `shouldShowPasswordVerification()` est faux avec B propriétaire biométrique. La date du login à froid est lue dans `RSafe` ;
  - `LaunchSequenceTests` : import B2 au lancement ;
  - les tests qui sèment une install legacy écrivent par `save(string:key:)`.
- **Mutations**, appliquées ensemble, chacune visée par un test distinct : setter qui retombe sur `lastSafeId`, `legacyStale` jamais posé, garde `pendingDeletion` retirée de la lecture, date de vérification écrite par la session. Les 5 tests visés échouent.
- **Vérifications** : 170 tests ciblés verts (8 classes). Suite complète et builds en fin de phase.
- **En attente, gardé tel quel** : `WarningsEnvironment.initializeLastDismissDatesIfNeeded()` écrit toujours sa date au premier affichage de Home (RE2, PO ; le retrait suit la décision). Le conseil de sauvegarde lit encore `firstInstallDoneDate` (lot 4).
- **Fichiers** : `Modules/Repositories/Safe/SafeSettingsStore.swift` (nouveau), `SafeRepositoryImpl.swift`, `SettingsRepositoryImpl.swift`, `AppRepositoryImpl.swift`, `PasswordVerificationRepositoryImpl.swift`, `ArchiveRepositoryImpl.swift` ; `Modules/Protocols/Repositories/{Settings,App,Archive}Repository.swift` ; `Modules/Storage/Storage/UserDefaults/UserDefaults{Manager,Key}.swift`, `Files/FileDirectoryManager.swift` ; `Modules/UseCases/UseCase+{Settings,App,Archive,Indexing,Launch,PasswordVerification}.swift` ; `oneSafe/Environments/{AllItems,Bin,FavoriteItems,ItemContent,RootItems}Environment.swift` ; `oneSafe.xcodeproj/project.pbxproj` ; tests `SettingsRepositoryTests.swift` (nouveau), `UseCaseTestBench`, `SessionTests`, `CurrentSafeCredentialsTests`, `LaunchSequenceTests`, `LegacySafeMigrationTests`, `LegacySettingsMigrationTests`, `AppGroupDataTests`, `ArchiveInteropTests`, `BackupAttributionTests`, `BackupRecordAndMigrationStateTests` ; docs `oneSafe6_iOS/CONTEXT.md`, `oneSafe6_iOS/CLAUDE.md`.
- **Commit proposé** : `feat(ios): store the per-safe settings in the current RSafe`.

### 2026-10-14 — Lot 2 : publishers et déclencheurs

- **RE4** : les publishers par coffre sont ceux du lot 1 (`map(\.settings.x).removeDuplicates()`). Une écriture de la ligne qui ne change pas la valeur (`updateLastOpened`, autre réglage, date de sauvegarde) n'émet rien.
- **Déclencheurs de `OneSafeAppViewModel`** : la session authentifiée est réduite à son coffre (`observeIsAppAuthenticated()` combiné à `observeCurrentSafeId()`, `nil` hors session, `removeDuplicates()`).
  - La corbeille et la purge des messages envoyés (`UseCase.removeOldSentMessages()`, BU1 déjà branché en P5.1) partent à chaque nouveau coffre authentifié : login, re-login après un verrouillage, changement de coffre.
  - La sauvegarde auto part sur ce même signal combiné à `observeIsAutoBackupEnabled()`, filtré sur « coffre authentifié et sauvegarde activée » : l'activer dans les réglages lance toujours une sauvegarde, mais une écriture de la ligne n'en relance plus. `shouldAutoBackup()` relit les réglages du coffre au moment du départ.
- **RE3** : `WarningsEnvironment.stopObservers()` annule aussi l'observation du contenu ; chaque authentification la recrée pour le coffre ouvert.
  - Constat en écrivant le test : la garde des publishers `.current` compare l'id du coffre de la session (`isSessionActive`). Un publisher créé dans A se tait dans B, mais se réveille quand A est rouvert, puisque les Realms restent ouverts depuis P6. Le figement décrit par RE3 apparaît donc au changement de coffre, pas au re-login sur le même coffre ; la recette RE3 (même coffre) reste utile comme non-régression.
- **Même défaut, ailleurs** : le conseil de sauvegarde de la Home (`observeShouldPresentAutoBackupAdvice()`) gardait le publisher d'items du coffre de son abonnement. Il repart à chaque authentification (`switchToLatest()`), ne lève plus et dédoublonne.
- **Tri et affichage** : `RootItemsEnvironment` et les autres environnements de liste relisent déjà le tri du coffre à chaque authentification ; rien à changer. `HomeViewModel`, qui survit à un verrouillage automatique, suit maintenant le tri et l'affichage du coffre ouvert. Ses `didSet` n'écrivent que si la valeur diffère de celle du coffre, pour ne pas réécrire ce qui vient d'être lu.
- **Tests** (`SettingsRepositoryTests`) : 5 `updateLastOpened` puis un autre réglage n'émettent rien de `observeIsAutoBackupEnabled()`, qui n'émet qu'à l'activation (RE4) ; un abonnement au conseil de sauvegarde pris dans A réagit au premier item ajouté dans B, ouvert ensuite. Un premier test sur le même coffre laissait survivre la mutation ci-dessous, d'où le constat de RE3. Le compte « une seule sauvegarde » de RE4 vit dans `OneSafeAppViewModel`, hors de portée du banc : recette simulateur.
- **Mutations** : publisher sans `removeDuplicates()`, conseil de sauvegarde sans `switchToLatest()` → les tests visés échouent (voir l'entrée du lot 4).
- **Fichiers** : `oneSafe/oneSafeAppViewModel.swift`, `oneSafe/Environments/WarningsEnvironment.swift`, `oneSafe/Views/Home/HomeViewModel.swift`, `Modules/UseCases/UseCase+App.swift`, `oneSafeTests/SettingsRepositoryTests.swift`.
- **Commit proposé** : `fix(ios): trigger the post-login tasks on session transitions only`.

### 2026-10-14 — Lot 4 : session et `AppState`

- **Rappel de vérification** : la remise à plus tard est gardée par coffre, `(safeId, date)` en mémoire. Remis à plus tard dans A, le rappel reste demandé dans B ; dans le même coffre, il ne revient pas avant le lendemain ni après chaque verrouillage.
  - Écart choisi avec la tâche 5 (« remis à zéro par `closeSession` ») : une remise à zéro au verrouillage referait apparaître le rappel à chaque déverrouillage, 30 s d'autolock par défaut, pour l'utilisateur à un coffre de R-A.
  - Le propriétaire biométrique et l'option viennent déjà du coffre ouvert (lot 1).
  - Nouvelle surcharge interne `shouldShowPasswordVerification(isBiometryAvailable:)` : sans elle, les tests dépendaient de l'enrôlement Face ID du simulateur.
- **Presse-papier** : `MessageView` copie par `UseCase.copy`, qui lit l'option du coffre au moment de la copie. Rien n'efface le presse-papier au verrouillage (CLIPBOARD-LOCK, parité).
- **Conseil de sauvegarde** : 24 h après `RSafe.createdAt` du coffre ouvert, au lieu de `firstInstallDoneDate`. `AppRepository.canPresentAutoBackupAdvice()` disparaît ; la règle est dans la façade. `firstInstallDoneDate` reste écrit, et B2 le reprend comme `createdAt` de #1.
- **TE9** : la décision des deux avertissements de la Home sort de `WarningsEnvironment` dans `UseCase.shouldDisplayNoPasswordVerificationWarning(…)` et `shouldDisplayNoRecentBackupWarning(…)`, des fonctions pures avec `now` injectable, sur les constantes de 30 jours d'UseCases. `WarningsEnvironment` ne fait plus que les brancher.
- **Déjà en place, vérifié** : haptique et compteur du snackbar de proximité globaux (lot 1) ; minuteur d'inactivité relancé à chaque coffre ouvert (`AppState`, `observeCurrentSafeId()`) ; proximité lue sur l'option du coffre ouvert à chaque authentification (`updateProximityMonitoring()`).
- **Tests** :
  - nouveau `WarningsTests` (7) : matrice d'Android (biométrie et « jamais », délai de 30 jours après un rejet, sauvegarde récente auto ou manuelle, aucune sauvegarde, coffre vide) ; deux coffres : un rejet dans A ne vaut pas pour B ; un rappel remis à plus tard dans A reste demandé dans B ;
  - `SettingsRepositoryTests` : conseil de sauvegarde absent le jour de la création du coffre, présent deux jours après ;
  - le test SE2 passe par la nouvelle surcharge.
- **Mutations** (lots 2 et 4 ensemble) : sans `removeDuplicates()` ; conseil sans `switchToLatest()` ; conseil sans délai depuis la création ; `<` au lieu de `<=` dans le délai après un rejet ; remise à plus tard non liée au coffre.
- **RE2** : en attente (PO). `initializeLastDismissDatesIfNeeded()` garde son écriture au premier affichage de Home.
- **Fichiers** : `Modules/UseCases/UseCase+{App,PasswordVerification}.swift`, `Modules/Protocols/Repositories/AppRepository.swift`, `Modules/Repositories/App/AppRepositoryImpl.swift`, `oneSafe/Environments/WarningsEnvironment.swift`, `oneSafe/Views/Bubbles/Conversation/MessageView.swift`, `oneSafe.xcodeproj/project.pbxproj`, `oneSafeTests/{WarningsTests (nouveau),SettingsRepositoryTests,SessionTests}.swift`, `oneSafe6_iOS/CLAUDE.md`.
- **Commit proposé** : `feat(ios): scope the session reminders and warnings to the open safe`.

### 2026-10-15 — État de reprise

- Branche `feature/ios/prepare-multi-safe`, HEAD `74bbadd7c`, 58 commits d'avance sur l'origine, rien de poussé. **Rien de commité depuis** : lots 1 à 4 dans l'arbre de travail, à la demande de Nicolas.
- **Faits** : lots 1 (B2), 2 (publishers et déclencheurs), 3 (BU6, fait dans le lot 1) et 4 (session et `AppState`). Suite complète verte le 2026-10-15 : 474 tests unitaires et 13 hébergés.
- **Commits à faire** : les lots se recoupent dans plusieurs fichiers (`UseCase+App.swift`, `SettingsRepositoryTests.swift`, `SessionTests.swift`, `WarningsEnvironment.swift`, `project.pbxproj`, `oneSafe6_iOS/CLAUDE.md`). Pour un commit par lot (messages proposés dans chaque entrée), il faut un staging par hunk, préparé en patchs puis appliqué avec `git apply --cached`, faute de `git add -p` interactif. Plus simple : un commit pour les lots 1 et 3, un pour les lots 2 et 4, ou un seul commit pour l'ensemble.
- **Suivant** : lot 5, les sauvegardes (`createAutoBackup()` sur l'id capturé, `cancelAutoBackup(safeId:)`, `RBackupRecord`, B19, et les trois constats du lot 4 de P6), puis le lot 6 (AutoFill), le lot 7 (« Verrouiller ») et le lot 8 (préparation Loco et Crashlytics). Ensuite : revue ciblée, builds oneSafe, oneSafePlus et AutoFill, et recette simulateur.
- **Recette à prévoir pour ces lots** : réglages relus après verrouillage et redémarrage ; un réglage changé dans un coffre caché (menu DEV) ne bouge pas dans #1 ; tri et affichage de la Home après un changement de coffre ; une seule sauvegarde au login, rien de relancé par des allers-retours en arrière-plan (RE4) ; avertissements après un re-login (RE3) ; conseil de sauvegarde 24 h après la création du coffre.
- **Outil** : `scratchpad/runtests.sh` accepte `ACTION=build-for-testing`, puis `ACTION=test-without-building`. Un `xcodebuild test` d'un seul tenant se figeait au lancement des tests après une build fraîche ; en deux temps, ça passe.

### 2026-10-15 — Lot 5 : sauvegardes

- **`UseCase.createAutoBackup() async throws -> Bool`** : prend le coffre de la session au départ, puis enchaîne données, archive et stockage avec cet id (IE1).
  - Lit les options, la date et le contenu du coffre capturé (`safeRepository.settings(safeId:)`) ; `shouldAutoBackup(safeId:)` remplace la lecture par la session.
  - La session est revérifiée au début (`backup`) et avant le stockage : si un autre coffre s'est ouvert, la sauvegarde lève `storageSafeNotLoaded` et n'écrit rien.
  - Rend `false` si la sauvegarde n'est pas due, ou si une sauvegarde du même coffre tourne déjà (acteur privé `AutoBackups`, une tâche par coffre).
  - `cancelAutoBackup(safeId:) async` (interne) n'annule que la tâche de ce coffre et attend sa fin (DE1).
- **Stockage** : un `RBackupRecord` par emplacement réellement écrit (local, iCloud), écrits avec `lastAutoBackupDate` dans **une** écriture (`ArchiveRepository.save(autoBackupRecords:lastAutoBackupDate:safeId:)`), qui relit `RSafe` et ne fait rien s'il manque ou est en suppression. Dans ce cas, ou sur toute erreur du stockage, les fichiers écrits sont supprimés et l'erreur remonte. `copyAutoBackupToICloudDrive` et `moveAutoBackupToLocalDirectory` rendent l'URL écrite ; `updateLastAutoBackupDate` disparaît. L'élagage reste celui d'aujourd'hui (R-A).
- **B19** : `OneSafeAppViewModel` n'a plus qu'un abonnement (coffre authentifié et sauvegarde activée). Chaque changement de coffre authentifié, verrouillage compris, efface le snackbar et ouvre une nouvelle « session de sauvegarde » ; le résultat d'une sauvegarde n'est affiché que dans la session qui l'a lancée. La corbeille et la purge des messages partent sur ces mêmes transitions (lot 2).
- **Constats du lot 4 de P6** :
  - dossier temporaire partagé : chaque archive a son dossier (`tmp/archive/<uuid>/`, `makeExportArchiveDirectory()`), supprimé en cas d'échec ; les parcours d'export ne suppriment plus que leur archive (`clearArchiveExportFiles(archiveUrl:)`), et `clearArchiveExportFiles()` ne sert plus qu'au lancement de l'app, pour les restes d'un crash ;
  - déconnexion pendant la lecture des données : `getArchivableData` compare le compteur de déconnexions avant et après, et lève au lieu de perdre les conversations en silence ;
  - changement de mot de passe pendant la sauvegarde : `changePassword` devient `async` et annule puis attend la sauvegarde auto de son coffre.
- **Limite connue** : `closeSession` vide encore tout `tmp/` (P8C le limitera à `tmp/fileReadEditTemp/`). Une sauvegarde ou un export en cours au verrouillage échoue donc proprement, sans rien enregistrer.
- **Tests** : nouveau `AutoBackupTests` (8) : stockage avec enregistrement et date ; second appel ignoré pendant la sauvegarde ; autre coffre ouvert pendant la sauvegarde → rien d'écrit, réglages des deux coffres inchangés (IE1) ; coffre passé en suppression avant le stockage → ni fichier ni enregistrement ; annulation pour un autre coffre sans effet, annulation pour son coffre qui l'arrête (DE1) ; changement de mot de passe qui l'annule ; un dossier d'export par archive. `ArchiveInteropTests` écrit dans son dossier d'export ; `SafePasswordChangeTests` et `SafeArchiveExportTests` passent à `changePassword` asynchrone.
- **Mutations** : annulation de n'importe quelle tâche (le test DE1 se bloque : la tâche s'annule et s'attend elle-même) ; doublon accepté ; session non revérifiée ; garde `pendingDeletion` retirée de l'écriture ; `changePassword` sans annulation ; dossier d'export unique. Toutes détectées. La suppression des fichiers sur erreur sera mutée avec le lot 6.
- **Fichiers** : `Modules/UseCases/UseCase+{Archive,Crypto}.swift`, `Modules/Protocols/Repositories/ArchiveRepository.swift`, `Modules/Repositories/Archive/ArchiveRepositoryImpl.swift`, `Modules/Repositories/Safe/SafeSettingsStore.swift`, `oneSafe/oneSafeAppViewModel.swift`, `oneSafe/Views/Settings/Export/ExportViewModel.swift`, `oneSafe/Views/Share/ShareViewModel.swift`, `oneSafe/Views/Bubbles/ShareItem/BubblesShareItemViewModel.swift`, `oneSafe/Views/Onboarding/PasswordConfirmation/PasswordConfirmationViewModel.swift`, `oneSafe.xcodeproj/project.pbxproj`, tests `AutoBackupTests` (nouveau), `ArchiveInteropTests`, `SafePasswordChangeTests`, `SafeArchiveExportTests`.
- **Commit proposé** : `feat(ios): back up the captured safe and record each stored backup`.

### 2026-10-15 — Lot 6 : AutoFill

- **Déjà en place, vérifié** :
  - `logout()` au début de chaque requête (`prepareCredentialList`, `provideCredentialWithoutUserInteraction`) et à la fin (remplissage, annulation) ;
  - boucle de login de P5 (`SignInView` → `authenticate(password:)`) ;
  - recherche liée à `observeIsAppAuthenticated()`, sans recherche quand l'index n'est pas prêt (`isSearchIndexReady()`, P6.4) ;
  - `updateLastOpened` à chaque ouverture de session, dans tous les processus ; date de vérification écrite pour le coffre trouvé (SE2, lot 1).
- **Relecture avant de remplir** : `UseCase.isSessionSafeValid()` relit `RSafe` par sa clé : il doit exister, ne pas être en suppression, et son `cryptoToken` doit se déchiffrer avec la clé de la session. C'est l'équivalent de « même `cryptoToken` » sans garder le jeton : un changement de mot de passe fait dans l'app le rend invalide. `RootCoordinator` l'appelle avant `completeRequest` ; sinon `logout()` et retour au sign-in.
- **Écran « aucun coffre »** : après la séquence de lancement d'AutoFill, sans état crypto sur disque (`hasCryptoStateOnDisk()`, rendu public), nouvel état `.noSafe` avec le message « Open oneSafe to create your safe, then come back here. ». `FinishUpdateView` devient `OpenAppMessageView(message:onCancelTouch:)` pour les deux messages. Avant, le sign-in s'affichait et tout mot de passe était faux.
- **Texte** : clé `autofill.noSafe.message` ajoutée dans les 14 `.lproj` (traductions proposées, à pousser dans Loco au lot 8) et dans `Strings.swift` à la main, SwiftGen ne l'ayant pas régénéré pendant la build.
- **À vérifier en recette** : AutoFill lit désormais les vrais réglages du coffre (tri, Spotlight, icônes…), à tester avec des valeurs non par défaut (§2.11).
- **Tests** (`CurrentSafeCredentialsTests`) : coffre de session valide ; invalide après un changement de crypto fait ailleurs ; invalide une fois en suppression ; faux sans session.
- **Mutations** : sans déchiffrement du jeton ; sans garde `pendingDeletion` ; et, reporté du lot 5, stockage de sauvegarde qui ne supprime pas ses fichiers sur erreur. Toutes détectées.
- **Fichiers** : `AutoFillCredentialProvider/AppState/AppState.swift`, `Coordinators/RootCoordinator.swift`, `Views/OpenAppMessageView.swift` (ex-`FinishUpdateView.swift`), `Modules/UseCases/UseCase+{Session,Launch}.swift`, `Modules/Assets/Strings/*.lproj/Localizable.strings`, `Modules/Assets/Strings/Strings.swift`, `oneSafe.xcodeproj/project.pbxproj`, `oneSafeTests/CurrentSafeCredentialsTests.swift`.
- **Commit proposé** : `feat(ios): check the session safe before AutoFill fills and handle no safe`.

### 2026-10-15 — Lot 7 : « Verrouiller » dans la Home

- `HomeView.othersSection` gagne « Verrouiller » (`Strings.Settings.Section.Onesafe.lock`, icône `.lock`) après « Réglages », par une closure `onLockTouch`. `HomeCoordinator` la gère comme les Réglages : `UseCase.logout()`, puis `switchAppState(.locked(shouldShowBiometry: false))`. « Réglages » passe en position `.middle`.
- **Loader du sign-in** : pas fait, son rendu reste une décision de design. Le bouton reste désactivé pendant le login.
- **Fichiers** : `oneSafe/Views/Home/HomeView.swift`, `oneSafe/Coordinators/Home/HomeCoordinator.swift`.
- **Commit proposé** : `feat(ios): lock the safe from the Home`.

### 2026-10-15 — Lot 8 : Loco R-A et patch Crashlytics

- **Patch Crashlytics régénéré** sans Xcode : les mêmes cinq suppressions que l'ancien patch (produit `FirebaseCrashlytics` de `Model`, référence au paquet `firebase-ios-sdk`), appliquées à une copie du `project.pbxproj` actuel. L'ancien ne s'appliquait plus, ni sur la branche ni sur `develop`. Le nouveau passe `git apply --check` et `patch -p1 --dry-run`, la commande de la lane `apply_patch_if_needed`. Le contexte de ses hunks peut bouger d'ici P12 : le revérifier, voire le régénérer, juste avant la release.
- **Reste à Nicolas** : le build `REMOVE_CRASHLYTICS=true` avec `KOTLIN_FRAMEWORK_ACTIVATE_CRASHLYTICS` désactivé. `oneSafe/AppDelegate.swift` importe `FirebaseCrashlytics` sans garde : vérifier comment le build open source s'en sort (nettoyage `scripts/opensource_cleanup.yml` ?).
- **Loco** : une clé locale à créer dans Loco, avec les traductions déjà présentes dans les 14 `.lproj` :
  - ~~`autofill.finishUpdate.message` (P3)~~ : déjà dans Loco, créée par Nicolas et rapportée par le téléchargement `27279afcc` du 2026-10-09 (corrigé le 2026-10-16) ;
  - `autofill.noSafe.message` (lot 6) : « Open oneSafe to create your safe, then come back here. », traductions proposées à faire relire.
  `.bootstrapping` et « Réessayer » réutilisent `error.defaultTitle` et `common.retry`. Les autres clés ajoutées sur la branche (passkeys, conflits) viennent d'un téléchargement Loco. Une fois les clés dans Loco : schéma `DownloadStrings`, puis `CopyUsedStringsKeys` ; SwiftGen tourne dans la build de l'app (`Strings.swift` a été complété à la main ici, identique à sa sortie).
- **Fichiers** : `oneSafe6_iOS/patches/crashlytics_remove.patch`.
- **Commit proposé** : `chore(ios): regenerate the Crashlytics removal patch`.

### 2026-10-15 — Fin de P7 côté code

- Lots 1 à 8 faits, non commités. Suite complète verte : 485 tests unitaires et 13 hébergés. Builds oneSafe (Debug), oneSafePlus (DebugPlus) et AutoFillCredentialProvider (Debug) réussies, sans nouvel avertissement dans les lignes touchées.
- **Revue ciblée** : pas d'agent de revue. Chaque garde sensible (stockage des réglages, sauvegardes, AutoFill) a été mutée, 25 mutations en tout, toutes détectées.
- **Reste pour la sortie Release A, hors code** :
  - la recette simulateur des lots 1 à 6 (voir l'état de reprise du 2026-10-15), avec RE3, BU1 (50 allers-retours) et TE4 hors proximité ;
  - l'AutoFill avec des réglages non par défaut, et avant et après la première ouverture de l'app ;
  - la sortie listée en tête de l'issue : mise à jour App Store, TestFlight, archives Android, 14 langues, patch Crashlytics, appareil réel ;
  - les décisions en attente : RE2 (PO), loader du sign-in (design), textes Loco.

### 2026-10-16 — Recette AutoFill avant la première ouverture après une mise à jour (simulateur)

- **Préparation** : « Reset application » (DEV) vide le groupe d'apps sans désinstaller l'app, donc le fournisseur AutoFill reste actif. J'installe l'ancienne build (`39860245b` avec les correctifs Xcode 27), puis je crée un coffre sans Face ID avec les items de découverte. J'installe ensuite la nouvelle build par-dessus, **sans la lancer**.
- **AutoFill** : depuis la page de connexion locale dans Safari, « Passwords » → oneSafe 6 Dev. L'extension montre le sign-in, et non `OpenAppMessageView`. Le mot de passe legacy ouvre le coffre et propose « My Instagram ». Le choisir remplit l'identifiant et le mot de passe dans Safari.
- **Groupe d'apps après AutoFill** : la liste des fichiers ne change pas. L'extension ne crée aucun nom de Realm et ne purge aucun fichier legacy. Le Realm data a maintenant les tables `RSafe` et `RMigrationState` : B1 a tourné dans l'extension.
- **Première ouverture de l'app ensuite** : sign-in, mot de passe legacy, Home avec les items. La purge suit le déverrouillage : `ct`, `lpvt`, `mslt` et `sislt` disparaissent, et un Realm de plus est créé.
- Reste : l'AutoFill avec des réglages non par défaut (les réglages de la recette de mise à jour de l'[issue 04](04-p3-migration-installs-existantes.md) sont gardés côté app).

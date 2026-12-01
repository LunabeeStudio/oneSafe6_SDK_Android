# P12 : Finitions, purge legacy et **Release B** (M)

Status: in-progress

Source : [PRD.md](../PRD.md) (révision 2), §8 « Plan par phases ». Nommage, tâches et phases à jour : [PRD-rev3.md](../PRD-rev3.md), §4 « P12 », qui prévaut.

Dépendances : P9, P10, P11.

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

**Ajouts de la révision 3.1** (ajoutée le 2026-10-05, révision 3.1 ; détail : [PRD-rev3.md](../PRD-rev3.md), révision 3.1, P12) :
- **Loco « ton coffre » → « ce coffre »** (spec A37, Notion Q2) : item de la checklist Loco R-B et de LOCO-IOS : passe « ton coffre » → « ce coffre » sur les 23 valeurs `fr` concernées (environ 12 utilisées par iOS, onboarding compris), vérifiée par un `grep` sur les 14 `.lproj`. **En attente** : le confirmer alors qu'Android ne l'a pas fait, et décider qui change Loco (clés partagées).
- **Loco, autres** : pas de `multiSafe.fastIdScreen.sectionSwitch` (BI5) ; variante « de ce coffre » de l'avertissement d'import Bubbles (UX3, audit Q13, **en attente** PO/Loco).
- **FI1** : le reset DEV suit l'ordre `closeSession()`, `realm.deleteAll()` Realm par Realm, blobs, icônes, vignettes, cache Nuke, Spotlight, `mk`/`smk`, puis `resetAppState()`.
- **DE5** : « Tout supprimer » (`SettingsViewModel.deleteAll()`, compilé en `DEV || PLUS`, donc aussi en Plus) supprime Spotlight par les ids relevés avant les items.
- **FI2** : section DEV (`#if DEV`) de comptage du coffre courant (items, icônes via `iconId`) et total des blobs de `filesStorage/` et `icons/`, à l'écran seulement, sans `safeId`, nom de fichier ni log.
- **IE5, export avec un blob absent** : échec explicite (cas `AppError`, log sans id) ou archive complétée avec avertissement, jamais une archive privée de fichiers en silence ; pas de code d'erreur KMP.
- **DO4, diagnostics** : limités au coffre courant, jamais de listing de `filesStorage/`, `icons/`, `db/` ou `Documents/backups` (ADR §9).
- **DO5** : `AppError.cryptoNoBubblesSalt` supprimé ; `bslt` jamais ajouté aux clés keychain obsolètes.
- **Recette, restauration d'appareil** (MI5) : « sauvegarde iCloud autorisée » désactivée puis réactivée ; `configuration/dbn` absent avec le Realm data présent → `.recovery`, fichier gardé.
- **Recette, scénarios Android** (TE10) et **BI3** (création de B biométrique depuis le sign-in, bouton Face ID visible au retour).


**Dépendances** : P9, P10, P11.

## Comments

### 2026-10-05 — Révision 3.1

- Ajouts : Loco « ton coffre » → « ce coffre » (Notion Q2, item ajouté à P12 et à LOCO-IOS, **en attente**), UX3 (audit Q13, en attente), FI1, DE5, FI2, IE5, DO4, DO5, recettes MI5, TE10 et BI3.

### 2026-10-08 — Repris de la sortie de P1

- « Move to bin » sur un item sans clé (`RSafeItemKey` absent) affiche « The item has been permanently removed » (`safeItemDetail.delete.success.message`) alors que l'item part en corbeille : `SafeItemDeleteAlertView` choisit le texte selon `itemHeader.isItemInBin`. Cosmétique, constaté à la recette ciblée de P1 ([issue 02](02-p1-durcissement-mono-coffre.md)).

*(Réglé le 2026-10-08 : le texte est choisi selon l'état lu avant la suppression, voir l'issue 02.)*

### 2026-10-15 — Plan de P12 et état de reprise

- P7 à P11 faits côté code, non commités (issues 08 à 12 ; état de reprise global dans l'issue 10). Même mode : tout le code, commits à la fin.
- **Lots prévus (code)** :
  1. **Purge legacy (D16)** : `UseCase.purgeLegacySourcesIfNeeded()` après un déverrouillage, dans l'app seulement, si `bootstrapVersion ≥ 1`, `legacyPurgeVersion < 1` et les réglages UserDefaults de #1 importés ; supprime les fichiers `configuration/` legacy (`LegacyFileKey`), les clés UserDefaults legacy (`LegacyUserDefaultsKey`) et `bmk` du trousseau ; jamais les noms de Realm, `mk`/`smk` ni les fichiers des items ; `legacyPurgeVersion = 1` écrit en dernier (`MigrationRepository`). Le code de B1 reste.
  2. **DO4, DO5** : panneau debug du sign-in (`SignInView`) en `DEV` seulement, sans nom de fichier ; suppression d'`AppError.cryptoNoBubblesSalt`.
  3. **FI1** : reset DEV complet dans l'ordre du plan (closeSession, Realms, blobs, icônes, vignettes, cache Nuke, Spotlight, `mk`/`smk`, `resetAppState()`). DE5 déjà en place (P8).
  4. **IE5** : vérifier qu'un blob absent fait échouer l'export explicitement (`copyFilesToFilesExport` lève à la copie).
  5. Fin : suite complète, 3 builds, patch Crashlytics revérifié (`git apply --check`), puis récapitulatif pour Nicolas.
- **Hors code, pour Nicolas** : Loco R-B (dont « ton coffre » → « ce coffre », UX3), accessibilité, audit des logs, recettes (5 coffres sur le plus ancien appareil, restauration d'appareil, scénarios Android, BI3), ouverture de `multiSafeUI`.

### 2026-10-15 — Lots de code faits

- **Purge legacy (D16)** : `UseCase.purgeLegacySourcesIfNeeded()`, appelée par `OneSafeAppViewModel` à chaque coffre déverrouillé, avec la corbeille et la purge des messages. Elle n'agit que dans l'app, avec une session ouverte, si `bootstrapVersion ≥ 1` et `legacyPurgeVersion < 1`, et si #1 (quand il existe) a importé ses réglages UserDefaults. `MigrationRepository.purgeLegacySources()` supprime les fichiers `LegacyFileKey`, les clés `LegacyUserDefaultsKey` et `bmk`, puis écrit en dernier `legacyPurgeVersion = 1` (avec `legacyStale`). Elle ne touche jamais aux noms de Realm, à `mk`/`smk` ni aux fichiers des items. Le code de B1 reste. Test (`LaunchSequenceTests`) : rien sans session ; après le déverrouillage, fichiers legacy, option legacy et `bmk` supprimés, version 1.
- **DO4** : panneau debug du sign-in en `DEV` seulement, qui n'affiche plus que des nombres (clés, fichiers), plus aucun nom.
- **DO5** : `AppError.cryptoNoBubblesSalt` supprimé.
- **IE5, vérifié** : un blob absent fait échouer l'export à la copie (`copyFilesToFilesExport` lève), sans archive incomplète silencieuse.
- **FI1, non fait** : le reset DEV garde son ordre actuel (il quitte l'app par `fatalError` à la fin) ; à reprendre si Nicolas le veut dans l'ordre du plan.
- **Fichiers** : `Modules/UseCases/UseCase+Migration.swift`, `Modules/Protocols/Repositories/MigrationRepository.swift`, `Modules/Repositories/Migration/MigrationRepositoryImpl.swift`, `oneSafe/oneSafeAppViewModel.swift`, `Features/SignInFeature/SignInView.swift`, `Modules/Errors/AppError.swift`, `oneSafeTests/LaunchSequenceTests.swift`.
- **Commits proposés** : `feat(ios): purge the legacy sources once the safes are migrated` ; `chore(ios): keep the sign-in debug panel to DEV builds`.

### 2026-10-15 — Code du multi-coffre terminé (P7 à P12), non commité

- Suite complète verte : 504 tests unitaires et 13 hébergés (517 cas passés, 0 échec). Builds oneSafe (Debug), oneSafePlus (DebugPlus) et AutoFillCredentialProvider (Debug) réussies. Patch Crashlytics : `git apply --check` passe sur le projet final.
- **Reste à Nicolas** :
  - **commits**, signés (voir les messages proposés par lot dans les issues 08 à 13 ; plusieurs lots se recoupent dans des fichiers) ;
  - **recettes** : sorties de P7 (Release A), P8 (isolation à deux coffres), P9 à P11 (création, réglages, suppression), simulateur et appareil réel ;
  - **décisions** : RE2, UX2, UNIQ-MSG/CA2, BI4/D24, RE1/A11, A12, UX3, loader du sign-in ;
  - **Loco** : `autofill.finishUpdate.message`, `autofill.noSafe.message`, `accountDeletion.alert.*`, variante iOS de `multiSafe.fastIdScreen.sectionMessage`, « ton coffre » → « ce coffre » ;
  - build `REMOVE_CRASHLYTICS=true`, puis ouverture de `multiSafeUI`.
- **Non fait, noté dans les issues** : FI1 (ordre du reset DEV), DE4 et enfants Bubbles orphelins dans le nettoyage, libellé « sauvegardes automatiques de ce coffre ». *(Faits le 2026-10-15, voir les entrées « FI1 » ci-dessous et « DE4 » dans l'issue 12.)*

### 2026-10-15 — Commits

Un commit signé par phase, chacun compilé avec ses tests et la suite unitaire verte sur son état (489, 496, 497, 497, 504 puis 505 tests) :

- P7 `c25937596` `feat(ios): scope the settings, backups and AutoFill to the open safe`. Le lot 4 de P8 (8E-1 : élagage par coffre et par emplacement, sauvegardes visibles, IE2, IE4) y est inclus : il réécrit le même code de sauvegarde que le lot 5 de P7.
- P8 `05c876a14` `feat(ios): isolate each safe when another one is opened`.
- P9 `b92150ed9` `feat(ios): create another safe from the sign-in`.
- P10 `491ebcf18` `feat(ios): split the settings into this safe and app wide`.
- P11 `0814a968b` `feat(ios): delete a safe and everything it owns`.
- P12 `64112278e` `feat(ios): purge the legacy sources once the safes are migrated`.
- La doc (issues 08 à 13, index, `oneSafe6_iOS/CONTEXT.md`, `oneSafe6_iOS/CLAUDE.md`) dans un commit `docs(ios)` à part. Rien n'est poussé.

### 2026-10-15 — FI1, ordre du reset DEV

- `UseCase.resetApplication(clearAppCaches:)` (réglages DEV et PLUS) suit l'ordre du plan : `closeSession()`, Realms (supprimés en DEV, vidés en PLUS, comme avant), blobs (`deleteAllFileDataFromStorage`), icônes, vignettes, cache Nuke de l'app (closure passée par `SettingsViewModel`), Spotlight, trousseau (`mk`/`smk` compris), `isFirstInstallDone = false`. Les fichiers et icônes de **tous** les coffres sont effacés, plus seulement les items du coffre courant.
- **Écart gardé** : la fin reste l'arrêt de l'app (`fatalError`), pas `resetAppState()` : en DEV, les fichiers Realm sont supprimés pendant que l'app tourne.
- **Fichiers** : `Modules/UseCases/UseCase+App.swift`, `oneSafe/Views/Settings/Settings/SettingsViewModel.swift`.
- **Commit proposé** : `fix(ios): reset every safe's files in the plan order`.

### 2026-10-15 — Lectures Realm périmées hors du thread principal (ADR 0007)

- **Constat** : la suite complète a fait échouer par intermittence deux tests d'import de P8 (`testBubblesImportWithoutItsMasterKeyChangesNothing`, `testSameArchiveImportedInTwoSafesKeepsEachSafeSeparate`). Sur un thread du pool coopératif, l'instance Realm en cache n'avance pas toute seule : la finalisation de l'import lisait la zone de transit sans ses contacts (import Bubbles ignoré sans erreur), et une lecture juste après `replaceBubblesData` rendait l'état d'avant.
- **Correctif** : `RealmManager.getRealm(for:)` rafraîchit l'instance hors du thread principal (et toujours pour `RSafe`, comme avant). Voir [ADR 0007](../../adr/0007-ios-lecture-realm-a-jour-hors-du-thread-principal.md).
- **Vérification** : `SafeArchiveExportTests` et `ArchiveImportTests` 15 fois de suite, 0 échec (2 échecs sur 10 avec un rafraîchissement limité au Realm import) ; suite complète verte (508 tests unitaires et 13 hébergés).
- **Fichier** : `Modules/Storage/Storage/Realm/RealmManager.swift`.
- **Commit proposé** : `fix(ios): read the Realms at their latest version off the main thread`.

### 2026-10-15 — Build open source (`REMOVE_CRASHLYTICS`)

- `patch -p1 < oneSafe6_iOS/patches/crashlytics_remove.patch` depuis la racine (comme la lane `apply_patch_if_needed`), puis build du schéma `oneSafe` (Debug, simulateur, `KOTLIN_FRAMEWORK_ACTIVATE_CRASHLYTICS` non défini) : **réussi**, sans Firebase Crashlytics relié. `project.pbxproj` remis en état ensuite (`git checkout`) ; `patch` laisse un `project.pbxproj.orig`, supprimé (sur la CI, il reste sans effet).
- Reste pour la Release B : la build Release signée par la lane `release_appstore`, sur une machine Lunabee.

### 2026-10-15 — Décisions en attente tranchées « comme Android »

Règle de Nicolas (2026-10-15) : s'aligner sur Android quand Android a la réponse, lui poser la question sinon. Recherche en lecture seule dans `oneSafe6_Android/` et `oneSafe6_KMP/` ; tout est tranché par Android, aucune question restante.
- **D24 / BI4** : « Non merci » principal en mode `.multiSafe`, « Accepter » en bouton texte (Android `invertPrimaryButton = true`, #1106).
- **UNIQ-MSG / CA2** : un seul message `samePasswordAsOtherSafe`, mot de passe courant compris, avec `multiSafeUI` (Android `PasswordCreationReducer`, un message pour tous les cas).
- **WARN-DELAY / RE2** : premier avertissement 10 jours après la création d'un coffre (`DismissedAt(now − 20 jours)` sur une période de 30, Android #1205) : `SafeSettings.defaultValue(now:)` écrit les deux dates de fermeture à `now − 20 jours`, `WarningsEnvironment.initializeLastDismissDatesIfNeeded()` est retirée. #1 garde ses valeurs migrées (B2), un sentinelle `distantPast` laisse les défauts de B1.
- **MANUAL-LOCK / UX2**, avec `multiSafeUI` : « Verrouiller » seulement dans Home (retiré des Réglages, comme Android) ; il passe par la fenêtre de verrouillage (`EnvironmentValues.lockApp` → `AppState.setupAutoLockForInactivity()`) : navigation restaurée pour le même coffre, Home reconstruite pour un autre (`prepareReveal`, Android #1085), Face ID proposé tout seul. Le sign-in de la fenêtre de verrouillage a aussi le « + » (Android : « + » sur l'écran Login).
- **SETTINGS-PLACEMENT / RE1-A11**, avec `multiSafeUI` : *Ce coffre* = avertissements, carte « coffres indépendants », sécurité et personnalisation (l'écran Extensions n'y montre que Spotlight), sauvegardes, Bubbles sous `Settings.Section.Vault.extensions`, « Réindexer » (DEV et PLUS ; Android n'a pas de réindexation), suppression. *App wide* = créer un coffre, icône de l'app, haptique et sauvegarde iCloud de l'app, AutoFill sous `Settings.Section.Onesafe.extensions`, oneSafe (À propos), Dev.
- **Alerte de suppression** : clés Loco partagées d'Android, titre `Strings.Common.warning`, message `Settings.Section.SafeAction.AccountDeletion.Alert.message`, bouton `…Alert.confirm` ; les clés `accountDeletion.alert.*` ajoutées à la main sont retirées (elles auraient disparu au prochain téléchargement Loco).
- **Fermées sans changement** : UX3 (pas de variante « de ce coffre » de l'avertissement d'import Bubbles), A37 (pas de réécriture « ton coffre » → « ce coffre »), A12 (pas de section « nettoyage de l'app »).
- **Loader du sign-in** : pas de loader (Nicolas, 2026-10-15). Android en a un à cause de la lenteur de sa dérivation ; iOS fait un PBKDF2-SHA512 à 120 000 tours via CommonCrypto par coffre essayé, quelques centaines de millisecondes au plus avec plusieurs coffres, bouton désactivé pendant ce temps.
- **Choix à valider** : lectures Realm hors du thread principal (ADR 0007) gardées, Android lit toujours la dernière version validée (Room) ; nettoyage des enfants Bubbles orphelins gardé, équivalent des cascades Room d'Android (et décision MSG-NIL-CONTACT) ; **nettoyage des icônes orphelines retiré**, Android n'en a pas (icônes supprimées au remplacement, à la suppression de l'item et du coffre).
- **Fichiers** : `oneSafe/Views/Onboarding/BiometricAuthentication/OnboardingBiometricAuthenticationView.swift`, `oneSafe/Views/Onboarding/PasswordCreation/PasswordCreation{View,ViewModel}.swift`, `Modules/Model/SafeSettings.swift`, `oneSafe/Environments/WarningsEnvironment.swift`, `oneSafe/AppState/LockAppKey.swift` (nouveau), `oneSafe/oneSafeApp.swift`, `oneSafe/Coordinators/{Home/HomeCoordinator,Locked/LockedCoordinator,Settings/SettingsCoordinator,Extensions/ExtensionsCoordinator}.swift`, `oneSafe/Views/Settings/{Settings/SettingsView,Extensions/ExtensionsView}.swift`, `Modules/Assets/Strings/{Strings.swift,en.lproj,fr.lproj}`, `Modules/UseCases/UseCase+Safe.swift`, `Modules/Repositories/SafeItem/SafeItemRepositoryImpl.swift`, `Modules/Protocols/Repositories/SafeItemRepository.swift`, `Modules/Storage/Storage/Realm/RealmManager+SafeScope.swift`, `oneSafe.xcodeproj/project.pbxproj` (ids `…009D` à `…00A0`), tests `ModelDefaultsTests`, `LegacySettingsMigrationTests`, `LegacySafeMigrationTests`, `WarningsTests`, `SafeDeletionTests`, `oneSafe6_iOS/CLAUDE.md`.
- **Recette simulateur** (oneSafeDev, `multiSafeUI`) : écran biométrique d'un nouveau coffre avec « No, thanks » principal ; *This safe* sans icône d'app, Extensions réduit à Spotlight, Bubbles, « Reindex all items », « Delete this safe » ; *App wide* avec Create a new safe, App icon, Haptic, iCloud, Extensions → Passwords autofill (écran AutoFill seul), About, sans « Lock the safe » ; « Lock the safe » de la Home → fenêtre de verrouillage avec « + » ; même coffre rouvert → Home au même défilement ; autre coffre → Home reconstruite ; alerte de suppression « Warning! » / message Loco partagé / « Yes, delete ». Suite complète verte (507 tests unitaires et 13 hébergés), builds oneSafe, oneSafePlus, AutoFill et oneSafeDev réussies, patch Crashlytics applicable.

### 2026-10-16 — Recettes simulateur restantes

- **Toutes passées** :
  - mise à jour depuis l'ancienne build avec données et réglages ([issue 04](04-p3-migration-installs-existantes.md)) ;
  - Bubbles entre coffres d'un même appareil, avec le refus BU4, puis import/export entre coffres, en ajout et en remplacement ([issue 09](09-p8-isolation-n-coffres.md)) ;
  - kill pendant la suppression d'un coffre ([issue 12](12-p11-supprimer-un-coffre.md)) ;
  - AutoFill avant la première ouverture après une mise à jour ([issue 08](08-p7-reglages-par-coffre-release-a.md)) et AutoFill ouvert sur un coffre qu'on supprime ([issue 12](12-p11-supprimer-un-coffre.md)), après la réactivation du fournisseur par Nicolas.
- **Reste à Nicolas** :
  - appareil réel ;
  - build Release signée ;
  - Loco (`autofill.noSafe.message`, variantes `.ios` des messages biométriques, voir l'entrée suivante) ;
  - push et PR.

### 2026-10-16 — Textes : variantes iOS dédiées

- **Décision de Nicolas** (2026-10-16) : le code iOS n'utilise jamais une clé `.android`. Quand seule la variante Android existe, on crée la clé `.ios` dans Loco. Règle ajoutée à `oneSafe6_iOS/CLAUDE.md` (« Platform variants »).
- **Avant** : `OnboardingBiometricAuthenticationView` utilisait `onBoarding.fastIdScreen.sectionMessage.android` depuis 2023 pour l'onboarding, et `multiSafe.fastIdScreen.sectionMessage.android` depuis P9 pour un nouveau coffre. Ce sont les deux seuls usages de clés `.android` dans le code iOS.
- **Fait** : `onBoarding.fastIdScreen.sectionMessage.ios` et `multiSafe.fastIdScreen.sectionMessage.ios`, ajoutées dans les 14 `.lproj` avec le texte de la variante Android de chaque langue, et dans `Strings.swift` à la main (identique à la sortie de SwiftGen). La vue utilise les deux clés `.ios`. Le texte iOS pourra ensuite changer dans Loco, par exemple pour nommer Face ID ou Touch ID, comme le prévoyait LOCO-IOS ; avec un `%@`, il faudra passer `Biometry` au message.
- **Loco, reste à Nicolas** : créer `autofill.noSafe.message` et les deux clés `.ios` avec les valeurs des 14 `.lproj`, puis lancer le schéma `DownloadStrings` et compiler l'app (SwiftGen). Sans ces trois clés dans Loco, le téléchargement les supprime et la build ne compile plus. Pour `autofill.noSafe.message`, le français proposé « coffre-fort » peut devenir « Ouvre oneSafe pour créer ton coffre, puis reviens ici. », comme les autres textes multi-coffre.
- **Corrigé** : `autofill.finishUpdate.message` est déjà dans Loco (téléchargement `27279afcc` du 2026-10-09) ; la note du lot 8 de P7 qui la disait « à créer » est corrigée ([issue 08](08-p7-reglages-par-coffre-release-a.md)).
- **`CopyUsedStringsKeys`** ne cherche que dans `oneSafe/` : les clés d'AutoFill n'apparaissent pas dans sa liste, il ne faut pas les supprimer de Loco.
- **Fichiers** : `Modules/Assets/Strings/*.lproj/Localizable.strings` (14), `Modules/Assets/Strings/Strings.swift`, `oneSafe/Views/Onboarding/BiometricAuthentication/OnboardingBiometricAuthenticationView.swift`, `oneSafe6_iOS/CLAUDE.md`.
- **Commit proposé** : `feat(ios): use dedicated iOS strings for the biometry messages`.

### 2026-10-16 — Clés créées dans Loco

- La clé du dépôt (`Loco/apiToken`) est en lecture seule : l'API refuse la création (« Read-only key disallows POST »). Nicolas a mis une clé full access dans ce fichier, puis les trois clés ont été créées par l'API Loco (`POST /api/assets`, puis `POST /api/translations/{id}/{locale}`) avec les valeurs exactes des 14 `.lproj` : `autofill.noSafe.message`, `onBoarding.fastIdScreen.sectionMessage.ios` et `multiSafe.fastIdScreen.sectionMessage.ios`. Type texte, sans tag, comme les clés `.ios` existantes.
- **Vérification** : relecture par l'API, 14 traductions à l'état « Translated » par clé, aucune différence avec le dépôt. Le schéma `DownloadStrings` ne change aucune valeur dans les 14 langues ; seules les trois clés changent de place (Loco ajoute les nouvelles clés en fin de fichier). La build de l'app laisse `Strings.swift` identique.
- **`Loco/apiToken` est suivi par git** (dépôt public) et garde normalement la clé en lecture seule. La clé full access ne doit être ni commitée ni poussée ; `oneSafe6_iOS/CLAUDE.md` est corrigé (il le disait ignoré par git).
- **Restent ouverts** : le français de `autofill.noSafe.message` (« coffre-fort », ou « coffre » comme les autres textes multi-coffre) et le chinois traditionnel des deux clés `.ios`, en chinois simplifié comme leurs variantes `.android`. À changer dans Loco, puis à rapatrier par `DownloadStrings`.
- **Commit proposé** : `chore(ios): download the strings from Loco`.

### 2026-10-16 — « coffre » pour `noSafe`, `apiToken` ignoré par git

- **Décision de Nicolas** : « coffre » en français pour `autofill.noSafe.message`. Loco a maintenant « Ouvre oneSafe pour créer ton coffre, puis reviens ici. » (`POST /api/translations/autofill.noSafe.message/fr`, état « Translated »), et `DownloadStrings` ne change que cette ligne de `fr.lproj`.
- **Décision de Nicolas** : `oneSafe6_iOS/Loco/apiToken` est ignoré par git (`oneSafe6_iOS/.gitignore`) et retiré de l'index (`git rm --cached`). Le fichier local de Nicolas, avec sa clé full access, reste en place. Seul `Commons_iOS/scripts/downloadStrings.sh` le lit (aucune CI ni lane fastlane), et le nettoyage open source supprime déjà `Loco/`. **Effet pour l'équipe** : au premier `pull` de ce commit, git supprime le fichier chez chacun ; il faut le recréer avec sa propre clé Loco (une clé en lecture seule suffit pour télécharger). `oneSafe6_iOS/CLAUDE.md` le dit.
- **Reste ouvert** : le chinois traditionnel des deux clés `.ios`, en chinois simplifié comme leurs variantes `.android`. *(Fait le 2026-10-16, voir l'entrée suivante.)*

### 2026-10-16 — Chinois traditionnel des deux clés `.ios`

- **Demande de Nicolas** : `zh-Hant` des deux clés `.ios` en vrai chinois traditionnel. Les valeurs suivent les termes de Taïwan déjà employés par les textes récents (`autofill.finishUpdate.message`, `autofill.noSafe.message` : 請開啟, 建立, 保險箱) ; « biométrie » devient 生物辨識 et « se connecter » 登入 :
  - `onBoarding.fastIdScreen.sectionMessage.ios` : « 啟用生物辨識，即可快速登入 oneSafe，同時確保安全。 » ;
  - `multiSafe.fastIdScreen.sectionMessage.ios` : « ⚠️ **請注意**：生物辨識只能開啟您的其中一個保險箱。如果您決定在這個新保險箱使用生物辨識，就無法再用它開啟您的另一個保險箱。 ».
- Écrites dans Loco (`POST /api/translations/{id}/zh-Hant`, état « Translated »), puis rapatriées par `DownloadStrings` : seules ces deux lignes de `zh-Hant.lproj` changent. Traductions à faire relire par un locuteur.
- **Constat, hors périmètre** : 1 273 des 1 388 valeurs `zh-Hant` du projet sont identiques à leur valeur `zh-Hans`, donc en chinois simplifié (par exemple `onBoarding.vaultCreationScreen.title` = « 创建保险箱 »). Ces clés sont partagées avec Android : une reprise de `zh-Hant` relève de Loco et de l'équipe, pas de ce chantier.

### 2026-10-19 — Multi-coffre ouvert partout, flag retiré

- **Décision de Nicolas** : pas de Release A envoyée, donc une seule sortie avec tout le multi-coffre ; l'interrupteur « Multi-safe UI » du menu Debug disparaît. Voir l'[ADR 0008](../../adr/0008-ios-multi-coffre-ouvert-sans-flag.md). L'« ouverture de `multiSafeUI` » prévue ci-dessus est faite par le retrait du flag.
- **Code** : les fichiers `FeatureFlag` reviennent à leur état d'avant le chantier, la clé `isMultiSafeUIDebugEnabled` et `FeatureFlagRepositoryTests` sont supprimés. Les branches mono-coffre sont retirées de `UseCase+Launch`, `LockedCoordinator`, `SignInCoordinator`, `HomeCoordinator`, `SettingsView` (et son `onLockTouch`, `SettingsViewModel.lock()`), `CustomizationView`, `AutoBackupView`, `SecurityOptionsView` et `PasswordCreationView`, avec ce qu'elles seules utilisaient (`switchAppState` de Home et des Réglages, haptique de la personnalisation, sauvegarde iCloud des options de sécurité, `ExtensionsView.Content.all`).
- **Menu Debug** : les cellules d'action (`DebugStandardCell`) avaient 8 pt de marge et une seule ligne, donc environ 37 pt, plus basses que les autres. Elles ont maintenant une hauteur minimale de 44 pt (marge haute « au moins 8 », contenu centré) ; les cellules à sous-titre ne changent pas.
- **Recette** : sur le simulateur, « + » au sign-in, Réglages à onglets, menu Debug sans « Feature flags » et cellules à la même hauteur que celles de « Network data consumption ». Build oneSafeDev installée sur l'iPhone de Nicolas.

### 2026-10-20 — Crash des publishers Realm au démarrage

- **Remonté** : trois crashs de la build TestFlight oneSafeDev 6.25.0 (180), iPhone19,2 sous iOS 27.2 bêta, 2 à 64 s après le lancement (points Xcode `6lDSBFEbOAfekMpEr7Pow` et `BWpTsoTwRZctAh6MPGC__B`). `EXC_BREAKPOINT` dans Combine, sur une notification de collection Realm (`RealmCollectionImpl._observe`, file `publishersQueue`), pendant que le thread principal abonne `WarningsEnvironment` ou `HomeViewModel.observeShouldPresentAutoBackupAdvice()`.
- **Cause** : les publishers Combine de Realm ne gèrent pas la demande (`request(_:)` ne fait rien) et enregistrent leur observation avant de transmettre la subscription. La première notification peut donc arriver pendant l'abonnement, avant la demande, et `Publishers.ReplaceError.Inner.receive` s'arrête sur cette valeur non demandée. C'est la signature des crashs de septembre 2025 (6.18.0), corrigés alors pour les seuls publishers de comptage par un `buffer` (#223). Le multi-coffre multiplie ces publishers au démarrage : les réglages par coffre sont observés dans `RSafe.settings` (`SafeSettingsStore`) et non plus dans les UserDefaults ou les fichiers de `configuration/`, par exemple l'option de vérification du mot de passe et la sauvegarde auto, que combinent `WarningsEnvironment` et `observeShouldPresentAutoBackupAdvice()`.
- **Correctif** : tous les publishers de `RealmManager` (collections, objet, enfants, comptages, scopés ou non) partent de `resultsPublisher(_:)`, qui gèle les résultats et les garde dans un `buffer` jusqu'à la demande, comme le faisait déjà le comptage. `threadSafeReference()` disparaît : aucun `receive(on:)` ne suit, et les résultats gelés passent d'un thread à l'autre.
- **Test** : `RealmManagerTests.testPublishersWaitForTheSubscriberDemand` abonne les huit publishers sans demande, attend 0,5 s puis demande. Avant le correctif, le process de test s'arrête avec la même pile (`ReplaceError.Inner.receive` ← `CompactMap.Inner.receive` ← `RealmCollectionImpl._observe`) ; après, chaque publisher livre sa valeur.

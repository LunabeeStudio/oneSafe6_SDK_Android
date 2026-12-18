# P9 : Créer un coffre supplémentaire (L, derrière `multiSafeUI`)

Status: in-progress

Source : [PRD.md](../PRD.md) (révision 2), §8 « Plan par phases ». Nommage, tâches et phases à jour : [PRD-rev3.md](../PRD-rev3.md), §4 « P9 », qui prévaut.

Dépendances : P6 (backend), P8 avant l'ouverture du flag. Les écrans avancent dès P2, sur des fakes.

**Gaps** : auth-new-safe-creation, ui-multisafe-coordinator, ui-multisafe-presentation-screen, ui-multisafe-password-creation, ui-multisafe-password-confirmation, ui-multisafe-biometry-step, ui-multisafe-congratulation, ui-signin-new-safe-entry, ui-new-safe-first-open, ui-change-password-multi-safe.

**Tâches**
- **Backend** (amendée le 2026-10-05, révision 3.1 : `prepareNewSafe`, `finishNewSafeCreation` et `PendingSafeCrypto` disparaissent depuis la révision 3) :
  - `UseCase.isPasswordAlreadyUsed(_:) async throws -> Bool` à l'étape mot de passe : unicité contre tous les coffres ; le mot de passe est tenu par `MultiSafeOnboardingCoordinatorViewModel` ;
  - à Félicitations : attribution des sauvegardes au #1 relancée si besoin (D20, règle gardée, Notion Q6), puis `createSafe(safeId:password:activateBiometry:)` sous `UIApplication.shared.withBackgroundTask(name:onExpiration:_:)`, appelé depuis l'app, sans action d'expiration (P1.1) ;
  - si le flux a démarré déverrouillé, `closeSession` à la fin ;
- **`oneSafe/Coordinators/MultiSafe/MultiSafeOnboardingCoordinator.swift`** :
  - `ObservableObject` et `NavigationStack(path:)` ;
  - étape biométrie seulement si le matériel existe ;
  - après persistance, chemin `[.congratulation]`, retour masqué, `interactiveDismissDisabled` ;
  - fermeture si `observeIsSafeReady` passe à false ;
  - mot de passe effacé.
- **Présentation** : copier `oneSafe6_Android/app/common-ui/src/main/res/raw/multisafe.json` dans les 3 targets. Lottie `.autoReverse`, image fixe sous Reduce Motion.
- **Écrans** :
  - **mot de passe** : modes `.multiSafe` pour `PasswordCreationView` (unicité asynchrone) et `PasswordConfirmationView` ; message d'unicité **en attente** (voir les ajouts) (amendée le 2026-10-05, révision 3.1) ;
  - **biométrie** : `Strings.MultiSafe.FastIdScreen.*` et ordre des boutons selon D24 (**en attente**, audit Q1). Une annulation ne désactive jamais la biométrie existante (écart assumé avec Android) ;
  - **Félicitations** : modèle de reprise de P6.1 (voir les ajouts) (amendée le 2026-10-05, révision 3.1). Depuis Réglages, `closeSession` puis `.locked(shouldShowBiometry: false)`.
- **Point d'entrée** : `SignInView(onCreateNewSafe:)` avec un `IconButton(.add)`, passé `nil` pour AutoFill et `LockCoordinator`.
- **Première ouverture** : flags du coffre, conseil de sauvegarde à partir de `createdAt`, et **carte « Importer une sauvegarde »** dans le Home vide du nouveau coffre.
- **Changement de mot de passe** : message d'unicité selon UNIQ-MSG, recommandation (UNIQ-MSG, plan §5.2, en attente PO/Loco) (amendée le 2026-10-05, révision 3.1, UNIQ-MSG) ; traitement asynchrone avec progression.

**Ajouts de la révision 3.1** (ajoutée le 2026-10-05, révision 3.1 ; détail et tests : [PRD-rev3.md](../PRD-rev3.md), révision 3.1, P9) :
- **CA1, modèle de reprise de la création** (audit Q8, adoptée par défaut (2026-10-05), objection possible) : l'id du nouveau coffre est tiré une fois par `MultiSafeOnboardingCoordinatorViewModel` (`UUID().uuidStringV4`), ni affiché ni journalisé ; état explicite (repos, en cours, persisté, échec) ; un seul appel, bouton désactivé avec loader, jamais relancé une fois persisté (`.task`/`.onAppear` rejoué) ; sur échec, alerte puis « Réessayer » qui rappelle `createSafe(safeId:password:activateBiometry:)` ; un `RSafe` déjà présent avec cet id = succès.
- **CA2, message d'unicité** (audit Q3, Notion Q1) : **en attente** (PO / Loco, plan §5.2). Seul point fixé : `Strings.MultiSafeOnBoarding.PasswordCreationScreen.message` est la description de l'écran `.multiSafe`, pas une erreur, et R-A garde `samePasswordAsPrevious`. Recommandation (UNIQ-MSG, §5.2, en attente PO/Loco) : erreur `Strings.ChangePassword.Error.samePasswordAsOtherSafe` (`Strings.swift:945`, inutilisée aujourd'hui), à la création comme au changement, plutôt que `changePasswordErrorSamePasswordAsOtherOrPreviousSafe` (amendée le 2026-10-05, révision 3.1, UNIQ-MSG). Reste à décider : `samePasswordAsPrevious` ou le message Android unique pour le mot de passe du coffre courant.
- **CA3, fin du flux et autolock** : après succès, noter `UseCase.isAppAuthenticated()` ; à « Terminer », fermer la sheet, puis `logout()` et `switchAppState(.locked(shouldShowBiometry: false))` si une session est encore ouverte ; quand le view model efface le mot de passe, fermer le flux ou revenir à la présentation. Recette : créer B depuis A, Terminer, rouvrir A (pas de Félicitations) ; autolock à la confirmation, rouvrir A.
- **CA4, double validation** : en mode `.multiSafe`, second appui ignoré pendant la vérification, erreur effacée à la saisie ; erreur de confirmation en champ, autres erreurs en alerte.
- **CA5, « + » du sign-in** : `IconButton(.add, style: .secondary(), …)` aux mêmes métriques que les éléments de fin de `HomeView.toolbarContent`, en haut à droite.
- **BI2** : `activateBiometry = await viewModel.checkUserBiometry()` ; choix remis à faux au retour arrière depuis l'étape biométrie (aussi dans l'onboarding actuel). Test du view model.
- **BI3** : `SignInViewModel.biometryIsActive` devient une propriété `@Published` réévaluée dans l'`onDismiss` du `fullScreenCover` et au retour au premier plan, lue sur `UseCase.isBiometrySignInAvailable()`.
- **BI4 / audit Q1, ordre des boutons (D24)** : **en attente** (Design, plan §5.2) ; Android met « Non merci » en principal (#1106).
- **BI5** : pas d'interrupteur dans `OnboardingBiometricAuthenticationView` en mode `.multiSafe` ; `sectionSwitch` retiré de LOCO-IOS ; titre `Strings.MultiSafe.FastIdScreen.sectionTitle` ; seule la variante iOS de `sectionMessage` est à créer.
- **B16, création juste après la mise à jour** (spec Notion B) : test : mise à jour, #1 jamais ouvert, `bmk` encore dans le keychain, création de B avant le premier login sur #1 → B à `lastSafeVersion` et en tête, puis le premier login de #1 exécute V0→V1 et retrouve sa `bmk` (une `bmk` indéchiffrable ferait échouer ce login, parité Android, décision du 2026-10-05).
- **TE2, `SafeCreationTests`** : deux `createSafe` → un `RSafe` ; création de B depuis A avec biométrie → `mk` déchiffre le token de B, A n'est plus propriétaire dans la même écriture ; annulation ou échec Face ID pendant la création de B → A reste propriétaire, `mk`/`smk` intacts.

**Sortie** : équivalent de `CreateSafeLoginNavigationTest` :
- mot de passe en double refusé à la création et au changement ;
- biométrie déplacée de A vers B ;
- nouveau coffre sans réglages legacy (Spotlight désactivé) ;
- kill pendant la finalisation, sans demi-coffre.

**Dépendances** : P6 (backend), P8 avant l'ouverture du flag. Les écrans avancent dès P2, sur des fakes.

## Comments

### 2026-10-05 — Révision 3.1

- Backend aligné sur la révision 3 (`isPasswordAlreadyUsed(_:)` et `createSafe(safeId:password:activateBiometry:)`), avec le modèle de reprise de la création (CA1, audit Q8, adopté par défaut).
- Ajouts : test de création juste après la mise à jour (B16), CA3 à CA5, BI2, BI3, BI5, TE2. **En attente** : message d'unicité (CA2, audit Q3 et Notion Q1) et ordre des boutons biométriques (BI4, audit Q1).

### 2026-10-14 — Constat de la recette E2E de P6 (lot 8)

- **Aujourd'hui sur iOS** : au changement de mot de passe, un nouveau mot de passe déjà pris par un autre coffre passe l'écran « nouveau mot de passe » et la confirmation ; `changePassword` lève `cryptoPasswordAlreadyUsed` à la fin, sans rien écrire, et l'app affiche l'erreur générique (« Something went wrong ») puis ferme le parcours. `PasswordCreationView.onConfirm` ne refuse que le mot de passe du coffre courant (`samePasswordAsPrevious`).
- **Android** (`PasswordCreationReducer`, partagé par l'onboarding, la création d'un coffre et le changement de mot de passe) : la vérification se fait à la validation de l'écran « nouveau mot de passe », avec un loader. Le mot de passe du coffre courant (`isPasswordCorrectUseCase`) et celui d'un autre coffre (`GenerateCryptoForNewSafeUseCase` → `checkPasswordUniqueness`, `AlreadyExist`) donnent la même erreur en ligne, sous le champ, sans quitter l'écran : `changePassword_error_samePasswordAsOtherSafe`. Android assume donc ce message vis-à-vis du déni plausible.
- **Décision de Nicolas** : traité avec l'UI multi-coffre (CA2, UNIQ-MSG). Piste de parité : `UseCase.isPasswordAlreadyUsed(_:)` dans `onConfirm` en mode `.changePassword`, état de chargement, `Strings.ChangePassword.Error.samePasswordAsOtherSafe` sous le champ, garde de `changePassword` conservée, et `cryptoPasswordAlreadyUsed` relié à ce message dans `Error+Extension.swift`.

### 2026-10-15 — État de reprise (avant P9)

- **Demande de Nicolas (2026-10-15)** : finir tout le code du multi-coffre, P7 à P12, d'une traite, sans s'arrêter à 50 % de contexte. S'arrêter seulement sur un vrai blocage (décision PO, maquette absente, étape manuelle), en prenant si possible un choix provisoire noté dans l'issue. Un point court à la fin de chaque phase, avec le quota consommé. **Commits à la fin**, rien de poussé.
- **Fait, non commité** : P7, lots 1 à 8 (issue 08) ; P8, lots 1 à 9 (issue 09). Suite complète verte le 2026-10-15 : 496 tests unitaires et 13 hébergés ; builds oneSafe, oneSafePlus et AutoFill réussies. Chaque lot note ses fichiers et son message de commit proposé ; plusieurs lots se recoupent dans des fichiers (staging par hunk à préparer en patchs au moment des commits).
- **Quota** : 50 % de l'hebdo le 2026-10-15 (reset le 2026-10-20 vers 11 h, heure de Paris), environ 1 point par phase de code en mode lean.
- **Méthode** : un lot = code, tests ciblés, mutations sur les gardes clés (plusieurs par build quand chacune vise un test distinct) ; suite complète et 3 builds en fin de phase. Runner : `/private/tmp/claude-501/-Users-nicolas-Development-GIT-LunabeeStudio-Own-oneSafe6/714b27ce-1b4b-498d-8e77-4242c9a37ad1/scratchpad/runtests.sh <log> [-only-testing:…]`, toujours en deux temps (`ACTION=build-for-testing`, puis `ACTION=test-without-building`), puis tuer xcodebuild après les lignes `Executed N tests`. Nouveaux fichiers ajoutés au `project.pbxproj` à la main (ids `A21C0DE1…`, dernier utilisé `…0086`).
- **Règles fixes** : rien sous `oneSafe6_KMP/` ; pas de commentaire écrit par l'IA dans le code (en-têtes et `// MARK:` seulement) ; pas de Co-Authored-By ; pas d'écriture Notion ; simulateur « oneSafe P1 Recette A » seulement, avec `device` à chaque appel.
- **Suivant** : P9 (créer un coffre, derrière `multiSafeUI`), P10 (réglages scindés), P11 (supprimer un coffre), P12 (finitions, purge legacy, Release B). Décisions en attente à contourner provisoirement : CA2/UNIQ-MSG, BI4/D24, UX2, RE2, loader du sign-in, textes Loco.

### 2026-10-15 — P9 faite côté code (non commitée)

- **Flux** : `MultiSafeOnboardingCoordinator` et son view model (`oneSafe/Coordinators/MultiSafe/`), présenté en plein écran par le « + » du sign-in.
  - Pile : présentation → mot de passe → confirmation → biométrie (si le matériel existe) → Félicitations. `interactiveDismissDisabled`.
  - Le view model tient le mot de passe et le choix biométrique. Si le flux a démarré déverrouillé et que la session se ferme (autolock), le mot de passe est effacé et le flux se ferme (CA3).
  - Fin (CA3) : fermeture, puis `logout()` et `.locked(shouldShowBiometry: false)` si une session était ouverte ; depuis le sign-in, retour au sign-in.
- **Écrans** : les vues d'onboarding prennent un mode `.multiSafe`.
  - Mot de passe : titre et description multi-coffre. Unicité vérifiée par `isPasswordAlreadyUsed` avant de continuer, appui ignoré pendant la vérification (CA4), erreur effacée à la saisie. Message provisoire `Strings.ChangePassword.Error.samePasswordAsOtherSafe` (recommandation UNIQ-MSG, en attente PO). Le changement de mot de passe fait la même vérification après celle du mot de passe actuel.
  - Confirmation : titre multi-coffre.
  - Biométrie : titre et message multi-coffre, sans interrupteur (BI5). Le message utilise la variante `.android` de la clé, neutre et déjà employée par l'onboarding iOS ; la variante iOS reste à créer dans Loco. *(Amendé le 2026-10-16 : les deux écrans passent sur des clés `.ios` dédiées, voir l'issue 13.)* Ordre des boutons inchangé (BI4/D24 en attente). BI2 : le choix vaut le résultat de Face ID, et revient à faux au retour arrière, onboarding compris.
  - Félicitations : textes multi-coffre ; modèle de reprise CA1 du view model existant (id tiré une fois, état, « Réessayer ») ; en mode multi-coffre, attribution des sauvegardes relancée si besoin (D20), puis `createSafe` sous `withBackgroundTask` sans action d'expiration (P1.1).
  - Présentation : `MultiSafePresentationView`, avec l'animation `multisafe.json` copiée d'Android dans les 3 cibles app (`Appearance.Lottie.multiSafe`, `.autoReverse`, image fixe sous Reduce Motion), titre, message et bouton « Create a new safe ».
- **Sign-in** :
  - `SignInView(…, newSafeFlow:)` reçoit un constructeur de vue. Le « + » (`IconButton(.add, style: .secondary(), size: .small)`, en haut à droite, CA5) n'apparaît que s'il est fourni : par `SignInCoordinator` de l'app quand `isMultiSafeUIEnabled()`, jamais par AutoFill ni par la fenêtre de verrouillage. C'est un constructeur plutôt qu'un `onNewSafeTouch` pour que la vue présente le flux et relise la biométrie à sa fermeture.
  - BI3 : `SignInViewModel.biometryIsActive` devient `@Published`, relu dans l'`onDismiss` du flux et au retour au premier plan.
- **Première ouverture** : réglages par défaut du coffre, conseil de sauvegarde depuis `createdAt` (P7), et Home vide avec l'onglet d'import existant.
- **Tests** : TE2 était couvert par P6 (`SafeCreationTests`). B16 ajouté : coffre créé après la mise à jour, avant le premier login de #1 → en tête, à la dernière version ; le login de #1 fait V0→V1 et retrouve sa `bmk`. Les écrans et BI2 vivent dans la cible app : recette.
- **Recette** (simulateur, `multiSafeUI` activé en DEV) : créer B depuis le sign-in, avec et sans biométrie ; mot de passe d'un autre coffre refusé (création et changement) ; Terminer depuis une session ouverte → sign-in ; autolock pendant la confirmation → flux fermé ; kill pendant Félicitations puis relance → aucun demi-coffre.
- **Fichiers** : `oneSafe/Coordinators/MultiSafe/MultiSafeOnboardingCoordinator{,ViewModel}.swift`, `oneSafe/Views/MultiSafe/MultiSafePresentationView.swift` (nouveaux), `oneSafe/Views/Onboarding/{PasswordCreation,PasswordConfirmation,BiometricAuthentication,Congratulations}/…`, `oneSafe/Coordinators/Onboarding/OnboardingCoordinator.swift`, `oneSafe/Coordinators/SignIn/SignInCoordinator.swift`, `Features/SignInFeature/SignIn{View,ViewModel}.swift`, `Modules/DesignSystem/Atom/Public/Illustration/Lottie.swift`, `oneSafe/Resources/Assets/Lottie/multisafe.json`, `oneSafe.xcodeproj/project.pbxproj` (ids `A21C0DE1…0087` à `…009A`), `oneSafeTests/SafeCreationTests.swift`.
- **Commit proposé** : `feat(ios): create another safe from the sign-in`.

### 2026-10-15 — Recette simulateur (oneSafeDev, `multiSafeUI` activé)

Sur « oneSafe P1 Recette A », app désinstallée puis réinstallée, Face ID enrôlé :
- **Création depuis le sign-in** : le « + » apparaît dès que le flag est actif ; présentation (Lottie), mot de passe, confirmation, écran biométrique, félicitations, retour au sign-in. Le mot de passe d'un coffre existant est refusé (« The password must be different from your other safes »).
- **Corrigé pendant la recette** : l'écran biométrique du nouveau coffre affichait le Markdown en clair (« \*\*Please note\*\* ») ; `OnboardingBiometricAuthenticationView` passe `authorizeMarkdown: true` (le texte de l'onboarding n'a aucun caractère Markdown, dans aucune langue). Revérifié : « Please note » en gras.
- **Remarques pour le design** : sur un iPhone de 874 pt, le bouton « Create a new safe » de la présentation est sous la ligne de flottaison (la liste défile, il reste atteignable) ; avec zéro coffre (après suppression du dernier), le texte biométrique parle encore de « your other safe ».
- **Commit proposé** : `fix(ios): render the Markdown of the new safe biometry message`.

### 2026-10-15 — Retours de Nicolas sur l'interface

- **« + » du sign-in** : il n'était ni glass ni bien circulaire (`IconButton` dans la barre d'outils). Sur iOS 26, c'est maintenant un bouton système de la barre d'outils (`Button("", systemImage: "plus")`), comme le « + » de `BubblesHomeView` ; `IconButton` reste avant iOS 26.
- **Présentation « The multi safe »** : l'animation prenait toute la hauteur offerte (`LottieView` est un `UIViewRepresentable` sans taille intrinsèque, `scaledToFit()` n'avait pas d'effet) et poussait « Create a new safe » sous la ligne de flottaison. Elle suit maintenant le rapport de l'animation (2149 × 960), pleine largeur, comme Android (`fillMaxWidth`). Le bouton est visible sans défiler.
- **Fichiers** : `Features/SignInFeature/SignInView.swift`, `oneSafe/Views/MultiSafe/MultiSafePresentationView.swift`.
- **Commit proposé** : `fix(ios): match the new safe entry and presentation to the design`.

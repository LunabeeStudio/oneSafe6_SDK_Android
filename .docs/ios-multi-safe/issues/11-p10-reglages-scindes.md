# P10 : Réglages scindés et entrée « Créer un coffre » (M)

Status: in-progress

Source : [PRD.md](../PRD.md) (révision 2), §8 « Plan par phases ». Nommage, tâches et phases à jour : [PRD-rev3.md](../PRD-rev3.md), §4 « P10 », qui prévaut.

Dépendances : P7, P9.

**Gaps** : ui-settings-tabs, ui-settings-new-safe-entry, ui-settings-independent-safes-card, ui-settings-per-safe-copy-and-biometry-toggle.
- **Onglets** « Ce coffre » / *App wide* (`TabBar` du DesignSystem, avec le trait `.isSelected` ajouté dans le composant).
- **Répartition** :
  - **« Ce coffre »** : sécurité (autolock, presse-papier, vérification, proximité, biométrie), sauvegardes, Bubbles, affichage, Spotlight, carte « Coffres indépendants » et « Supprimer ce coffre » ;
  - ***App wide*** : « Créer un coffre », icône, AutoFill, **haptique** (sortie de `CustomizationView.swift:68-70`), **autorisation de sauvegarde iCloud du file system** (sortie de `SecurityOptionsView.swift:120`), À propos, Verrouiller et DEV.
- **Footer biométrique** toujours affiché. Toggle lié au propriétaire. Footer `Strings.Settings.Security.Section.FastId.UseBiometric.info`, sans condition sur le nombre de coffres, comme Android : on ne doit pas pouvoir déduire l'existence d'autres coffres (spec A14) (amendée le 2026-10-05, révision 3.1).

**Ajouts de la révision 3.1** (ajoutée le 2026-10-05, révision 3.1 ; détail : [PRD-rev3.md](../PRD-rev3.md), révision 3.1, P10) :
- **RE1 et A11, rangement d'Extensions et de « Réindexer »** : **en attente PO** (plan §5.2). Proposition : carte AutoFill sous l'onglet *App wide* (« oneSafe » dans la spec, « Commun » dans Loco), en-tête `Strings.Settings.Section.Onesafe.extensions` ; Spotlight et « Réindexer tous les éléments » dans « Ce coffre » (`ExtensionsView` scindé) ; en-tête de la section Bubbles → `Strings.Settings.Section.Vault.extensions` (Android #1111).
- **A18, titre de la personnalisation** : le titre de `CustomizationView` s'aligne sur `Strings.Settings.Personalization.title`.
- **UX2 / audit Q6** : **en attente PO** : « Verrouiller » gardé dans *App wide* en plus de Home (Android l'a retiré des Réglages), divergence à écrire si accepté.
- **A12 / Notion Q4, section « nettoyage de l'app »** de l'onglet commun : **en attente PO** (contenu à définir, ou écartée en v1).
- **TE9** : la décision pure des avertissements (P7) sert aussi les cartes de « Ce coffre ».
- **Chaînes** : ajouter à la checklist `Strings.Settings.Section.Onesafe.extensions`, `Strings.Settings.Section.Vault.extensions` et `Strings.Settings.MultiSafe.AutoBackupScreen.AllowAutoBackup.title` (variante « de ce coffre », conditionnée à `isMultiSafeUIEnabled()`).

**Sortie** : un réglage de l'onglet « Ce coffre » modifié dans A n'apparaît pas dans B, et un réglage *App wide* s'applique aux deux. **Dépendances** : P7, P9.

## Comments

### 2026-10-05 — Révision 3.1

- Ajouts RE1/A11 (rangement d'Extensions et de « Réindexer », **en attente PO**, proposition notée), A14, A18, UX2 (audit Q6, en attente), A12 (Notion Q4, en attente), TE9 et chaînes de la checklist.

### 2026-10-15 — Plan de P10 et état de reprise

Reprise du même mode qu'en P7 à P9 (voir l'état de reprise de l'issue 10). P9 est faite côté code ; P10 commence.

- **Chaînes déjà présentes** (Loco) : `Strings.Settings.Tab.safe` (« This safe »), `.app` (« App wide »), `Strings.Settings.MultiSafe.Card.title`/`.message` (« Independent safes »), `.newSafe`, `.deleteSafe`, `.AutoBackupScreen.AllowAutoBackup.title`, `Strings.Settings.Security.Section.FastId.UseBiometric.info`, `Strings.Settings.Section.Vault.extensions`, `.Onesafe.extensions`.
- **Lots prévus** :
  1. `enum SettingsTab: Hashable, CaseIterable { case safe, app }` (`label`), `TabBar` en tête de `SettingsView.contentView` quand `UseCase.isMultiSafeUIEnabled()`, sinon la liste actuelle. « Ce coffre » : avertissements, carte « Coffres indépendants » (masquable, `RSafeSettings.hideIndependentSafesInfo`, façade à ajouter dans `UseCase+App`), sécurité, sauvegardes, extensions du coffre (Spotlight). *App wide* : « Créer un coffre » (présente `MultiSafeOnboardingCoordinator` ; fin = logout puis sign-in), extensions AutoFill, À propos, Verrouiller, DEV.
  2. Haptique (`CustomizationView`) et autorisation iCloud du file system (`SecurityOptionsView`) déplacées dans *App wide* quand le flag est actif. Pied biométrique `UseBiometric.info` toujours affiché sous le toggle de biométrie (A14). Titre de la personnalisation : `Strings.Settings.Personalization.title` (A18). `AllowAutoBackup` « de ce coffre » sous le flag.
  3. Test : un réglage de « Ce coffre » changé dans A n'apparaît pas dans B (déjà couvert par `SettingsRepositoryTests`) ; recette pour l'interface.
- **En attente PO, comportement proposé gardé** : RE1/A11 (rangement d'Extensions et de « Réindexer »), UX2 (Verrouiller aussi dans *App wide*), A12 (section « nettoyage de l'app », écartée en v1).

### 2026-10-15 — Lot 1 : onglets, carte « Coffres indépendants », « Créer un coffre »

- `SettingsView.SettingsTab` (`safe`, `app`) et `TabBar` en tête des Réglages quand `isMultiSafeUIEnabled()`. Sans le flag, la liste d'avant est inchangée.
  - « Ce coffre » : avertissements, carte « Coffres indépendants », sécurité, sauvegardes, extensions.
  - *App wide* : « Créer un coffre », section oneSafe (À propos, Verrouiller), avancé et DEV.
- Carte « Coffres indépendants » : masquée par « OK », par coffre (`hideIndependentSafesInfo` de `RSafeSettings`, façade `shouldPresentIndependentSafesInfo()` / `hideIndependentSafesInfo()`, `AppRepository.shouldHideIndependentSafesInfo()` / `hideIndependentSafesInfo()`).
- « Créer un coffre » présente `MultiSafeOnboardingCoordinator` en plein écran depuis les Réglages ; sa fin ferme la session et revient au sign-in (CA3).
- Build réussie. **Reste (lot 2)** : haptique et autorisation iCloud dans *App wide*, pied biométrique toujours affiché (A14), titre de la personnalisation (A18), libellé `AllowAutoBackup` « de ce coffre ». Extensions encore entières sous « Ce coffre », en attendant RE1/A11 (PO).
- **Fichiers** : `oneSafe/Views/Settings/Settings/SettingsView.swift`, `Modules/UseCases/UseCase+App.swift`, `Modules/Protocols/Repositories/AppRepository.swift`, `Modules/Repositories/App/AppRepositoryImpl.swift`.
- **Commit proposé** : `feat(ios): split the settings into this safe and app wide`.

### 2026-10-15 — Lot 2 : réglages globaux dans *App wide*, A14, A18

- Sous `isMultiSafeUIEnabled()` : l'haptique quitte la personnalisation, et l'autorisation de sauvegarde iCloud du file system quitte la sécurité. Les deux vivent dans *App wide* (`SettingsView.appWideSection`, liées par `SettingsViewModel`). Sans le flag, rien ne bouge.
- **A14** : sous le flag, le pied `Strings.Settings.Security.Section.FastId.UseBiometric.info` est toujours affiché sous le toggle biométrique, sans condition sur le nombre de coffres.
- **A18** : titre de la personnalisation → `Strings.Settings.Personalization.title`.
- Libellé « Autoriser les sauvegardes automatiques de ce coffre » : non fait, l'écran des sauvegardes auto n'a pas été touché (à reprendre avec la recette).
- Build réussie. Tests : la séparation des réglages entre coffres est couverte par `SettingsRepositoryTests` ; l'interface passe en recette (un réglage de « Ce coffre » changé dans A absent dans B ; haptique et iCloud communs aux deux).
- **Fichiers** : `oneSafe/Views/Settings/Settings/Settings{View,ViewModel}.swift`, `oneSafe/Views/Settings/Customization/CustomizationView.swift`, `oneSafe/Views/Settings/Security Options/SecurityOptionsView.swift`.
- **Commit proposé** : `feat(ios): move the app wide settings out of the safe settings`.
- **Suivant** : P11 (supprimer un coffre), puis P12.

### 2026-10-15 — Libellé « de ce coffre »

- `AutoBackupView` affiche `Strings.Settings.MultiSafe.AutoBackupScreen.AllowAutoBackup.title` (« Autoriser les sauvegardes automatiques de ce coffre ») quand `isMultiSafeUIEnabled()`, le libellé d'origine sinon. La chaîne existait déjà dans Loco.
- **Fichier** : `oneSafe/Views/Settings/AutoBackup/AutoBackupView.swift`.

### 2026-10-15 — Recette simulateur

- Onglets *This safe* / *App wide*, carte « Independent safes », « Create a new safe », haptique et sauvegarde iCloud de l'app dans *App wide*, « Lock the safe ».
- Réglage par coffre : affichage en liste dans A, B créé ensuite reste en grille ; A retrouve sa liste après la suppression de B.
- Réglage global : haptique coupé dans A, coupé aussi dans B.
- Libellé « Allow automatic backups of this safe » affiché avec le flag ; activer la sauvegarde auto de A crée tout de suite `Documents/backups/oneSafe-AAAAMMJJ-HHhMMmSS-xxxxxxxx.os6lsb` (suffixe IE4).

### 2026-10-19 — Onglets des Réglages en contrôle segmenté natif

- **Retour de Nicolas** : le `TabBar` (onglets soulignés, composant Legacy du design system) faisait trop Android et répondait avec un léger retard. Il plaçait ses onglets dans un `ScrollView` horizontal avec un `onTapGesture`, que SwiftUI retarde pour distinguer un défilement, et animait le soulignement (`matchedGeometryEffect`) pendant que tout le contenu changeait.
- **Fait** : `SettingsView` utilise un `Picker` en style `.segmented` (apparence Liquid Glass sur iOS 26), dans un `ListContainer` en tête de liste. Le passage d'un onglet à l'autre est immédiat. Bubbles garde le `TabBar`.
- **Constat Loco, hors périmètre** : plusieurs traductions de `settings.tab.safe` et `settings.tab.app` sont fausses (de « Diese Truhe », it « Questa scatola », uk « Генерал », ar « جنرال لواء »). *(Corrigé le 2026-10-19, voir l'entrée suivante.)*
- **Fichier** : `oneSafe/Views/Settings/Settings/SettingsView.swift`.
- *(Annulé le 2026-10-19 à la demande de Nicolas, voir la dernière entrée.)*

### 2026-10-19 — Traductions des onglets corrigées dans Loco

- **Demande de Nicolas.** `settings.tab.safe` prend dans chaque langue le mot déjà le plus employé pour « coffre » : de « Dieser Safe », es « Esta caja fuerte », it « Questa cassaforte », pt « Este cofre », pl « Ten sejf », ru « Этот сейф », uk « Цей сейф », ar « هذه الخزنة », ja « この金庫 », ko « 이 금고 », zh-Hans « 此保险箱 », zh-Hant « 此保險箱 » (avant : « boîte », « coffre » au sens de malle, etc.).
- `settings.tab.app` : seules les traductions fausses changent, ru « Общие » (avant « informations générales »), uk « Загальні » et ar « عام » (avant le grade militaire), zh-Hans et zh-Hant « 通用 » (avant « situation générale »). Les autres disaient déjà « général ».
- Écrites par l'API Loco (17 traductions, état « Translated », relues), puis rapatriées par `DownloadStrings` : seules ces 17 lignes changent, dans 12 langues. Ces clés sont partagées avec Android, qui profite aussi de la correction.
- **Autres défauts vus dans Loco, non corrigés** : l'allemand mélange trois mots pour « coffre » (Truhe, Safe, Tresor) ; en russe, `settings.section.onesafe.extensions` vaut « Удлинители » (« rallonges électriques »).

### 2026-10-19 — Retour au `TabBar` dans les Réglages

- **Décision de Nicolas** : les Réglages reprennent le `TabBar` d'avant (onglets soulignés, comme Bubbles), à la place du contrôle segmenté natif. Le changement de `04beb29d4` est annulé ; l'espacement de la section iCloud (`ee0ab6ebd`) reste.
- Le léger retard au changement d'onglet décrit plus haut revient avec ce composant (`onTapGesture` dans un `ScrollView` horizontal, partagé avec Bubbles).

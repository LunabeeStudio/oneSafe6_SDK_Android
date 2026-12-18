# ADR 0005 : un parent inconnu devient la racine par défaut

- **Date** : 2026-10-06 (revue de P4)
- **Statut** : acceptée, défaut adopté, objection possible
- **Périmètre** : `oneSafe6_iOS/Modules/UseCases/UseCase+SafeItem.swift` (`regenerateItemsIds`), utilisé par l'import en ajout et par la duplication
- **Lié à** : [ADR 0001](0001-ios-multi-safe-storage-option-a.md), règle 5 du §6 (écriture croisée)

## Contexte

D'anciennes versions d'Android exportaient un item avec l'id de son parent, même quand le parent ne faisait pas partie de l'export. `regenerateItemsIds` gardait cet id : l'item importé n'apparaissait que dans la recherche. Depuis P4, l'enregistrement refuse un `parentId` qui désigne un item d'un autre coffre, si bien qu'un tel id ferait échouer tout l'import s'il existait dans un autre coffre.

## Décision

- Un `parentId` absent de la table des nouveaux ids prend la valeur `defaultRootId`. Le paramètre existait mais n'était jamais lu.
- La duplication passe le parent de l'item dupliqué : la copie reste à côté de l'original.
- ~~L'import ne passe rien : l'item arrive à la racine, comme sur Android (`ImportEngineImpl.mapSafeItemsFromArchive`).~~ Remplacé par l'amendement du 2026-10-07 : l'import en ajout passe le dossier d'import, ou rien sans dossier. Un `deletedParentId` inconnu devient déjà `nil`.

## Conséquences

- Un item dont le parent manque est visible, au lieu de n'apparaître que dans la recherche.
- ~~**Divergence** : en mode ajout, Android range ensuite ces items dans le dossier d'import ; iOS les laisse à la racine du coffre.~~ Levée par l'amendement du 2026-10-07.
- ~~L'import en remplacement ne régénère pas encore les ids.~~ Depuis P8E, l'import en remplacement régénère aussi les ids, sans dossier : la règle s'y applique.

## Amendement du 2026-10-07 (recette de P5)

- **Régression** : en ajout avec dossier, `createParentItemImport` rattache d'abord les items racine de l'archive au dossier d'import, qui n'est pas dans la table des nouveaux ids. La règle les renvoyait donc tous à la racine, et le dossier d'import restait vide.
- **Décision** : l'import passe l'id du dossier d'import comme `defaultRootId`. Les items racine et ceux dont le parent manque vont dans le dossier, comme sur Android (`ImportEngineImpl`). Sans dossier, ils restent à la racine.
- Tests : `ArchiveImportTests` (3), rouges sans la correction pour les deux cas avec dossier.

# ADR 0009 : AutoFill peut créer un item, en une seule écriture revérifiée

- **Date** : 2026-10-20
- **Statut** : acceptée, défaut adopté, objection possible
- **Périmètre** : `oneSafe6_iOS/Modules/Repositories/SafeItem/SafeItemRepositoryImpl.swift` (`saveNewItem`, `updateFieldValue`), `oneSafe6_iOS/Modules/UseCases/UseCase+SafeItem.swift` (`saveNewSafeItem`), `oneSafe6_iOS/AutoFillCredentialProvider/Views/SavePassword/`
- **Lié à** : [ADR 0001](0001-ios-multi-safe-storage-option-a.md) (D42), [ADR 0002](0002-ios-capture-du-coffre-a-l-entree.md)

## Contexte

D42 limite les écritures d'AutoFill à des mises à jour : la ligne est relue dans le bloc d'écriture, et rien n'est écrit si elle ou le coffre a disparu ou est en `pendingDeletion`. Depuis iOS 26.2, l'extension enregistre les mots de passe proposés par iOS : elle crée un item site web dans le coffre ouvert, ou remplace le mot de passe d'un item existant. La création est une insertion, que D42 ne prévoit pas. Le chemin de l'app (`duplicate`, `SafeItemEditionViewModel.saveData`) écrit la clé, les champs puis l'item en trois transactions : un échec au milieu laisse des lignes orphelines, et aucune ne revérifie le coffre.

## Décision

AutoFill peut créer un item, à ces conditions :

- La clé, les champs et l'item sont écrits dans une seule transaction du Realm data (`SafeItemRepository.saveNewItem(_:key:fields:safeId:)`). Elle relit le `RSafe` et n'écrit rien s'il a disparu ou est en `pendingDeletion`, ni si le parent choisi a disparu ou est dans la corbeille. `UseCase.saveNewSafeItem` lève alors `AppError.storageNoObjectMatchingPrimaryKey` et supprime l'icône déjà écrite.
- Le coffre est capturé une seule fois à l'entrée du use case (ADR 0002).
- L'indexation (index de recherche et Spotlight) suit l'insertion, comme dans l'app.
- La mise à jour du mot de passe (`updateFieldValue`) relit aussi le `RSafe` dans la transaction, en plus de l'item et du champ (D42).

## Conséquences

- Une création interrompue ne laisse ni clé ni champ orphelin. Seule l'indexation, qui suit, peut manquer : l'item existe alors sans entrée d'index, comme après un échec d'indexation dans l'app.
- Les autres créations de l'app gardent leurs trois transactions.
- `SaveNewSafeItemTests` couvre le refus sous un parent dans la corbeille et dans un coffre en `pendingDeletion`, et `WebsiteCredentialTests` couvre le refus de la mise à jour dans ce coffre et l'isolation entre deux coffres.

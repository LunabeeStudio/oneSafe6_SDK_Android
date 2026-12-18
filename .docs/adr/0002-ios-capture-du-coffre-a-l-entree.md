# ADR 0002 : le coffre est capturé à l'entrée des use cases

- **Date** : 2026-10-06 (P4)
- **Statut** : acceptée, défaut adopté, objection possible
- **Périmètre** : `oneSafe6_iOS/Modules/UseCases`, `Modules/Repositories`
- **Lié à** : [ADR 0001](0001-ios-multi-safe-storage-option-a.md), règle 3 du §6 (id explicite dans le code d'arrière-plan)

## Contexte

Un use case peut attendre (déchiffrement, Spotlight, fichiers) pendant que la session change de coffre : verrouillage, AutoFill, puis bientôt changement de coffre. S'il relit la session après une attente, il écrit dans un autre coffre que celui où il a commencé. Les méthodes `__…` des repositories, appelées par KMP, ont des signatures KMP qu'on ne modifie pas (aucun changement sous `oneSafe6_KMP`).

## Décision

- Un use case public lit l'id de session une seule fois, à l'entrée, par `UseCase.requireCurrentSafeId()`, qui lève `storageSafeNotLoaded` sans session. Il passe cet id à ses helpers et aux repositories (`safeId:` explicite).
- `SafeItemRepository`, `SearchRepository` et les lectures d'export Bubbles prennent ce `safeId` sur chaque lecture et écriture. Leurs publishers restent en `.current`, sous garde de session.
- La façade publique ne change pas, sauf `UseCase.deleteAllItems()`, qui devient `async` pour suivre l'ordre DE5 : ids, Spotlight, fichiers, icônes et vignettes par id, puis les lignes en une écriture, enfants d'abord.
- Les méthodes `__…` appelées par KMP résolvent `.current`. Deux exceptions : la cascade de suppression d'un contact travaille dans le coffre du contact ([ADR 0004](0004-ios-cascade-contact-et-gardes-bubbles.md)), et `__getOldestSentMessage(safeId:)` ne rend rien hors du coffre de la session.

## Conséquences

- Un use case commencé dans A finit dans A, ou échoue. Il n'écrit jamais dans B.
- Les méthodes KMP suivent la session au moment de l'appel. C'est sûr tant que la session ne change pas pendant une suspension KMP. Si un appel KMP survit à un changement de coffre, il peut viser le nouveau coffre. Ce cas est à revoir quand le changement de coffre arrivera (P5 et P6).

# ADR 0003 : le cache de l'index de recherche est lié à sa session

- **Date** : 2026-10-06 (P4, RC1)
- **Statut** : acceptée, défaut adopté, objection possible
- **Périmètre** : `oneSafe6_iOS/Modules/Repositories/Search/SearchRepositoryImpl.swift`, `Modules/UseCases/UseCase+Search.swift`
- **Lié à** : [ADR 0001](0001-ios-multi-safe-storage-option-a.md), [ADR 0002](0002-ios-capture-du-coffre-a-l-entree.md)

## Contexte

`SearchRepositoryImpl` garde en mémoire l'index de recherche déchiffré. Sa construction est longue, puisqu'elle déchiffre chaque mot. Si la session change pendant la construction, l'index de A peut être installé alors que la session est sur B, et une recherche dans B rend des items de A (RC1).

## Décision

- Le cache est protégé par un verrou (`OSAllocatedUnfairLock`). Il porte l'index, le `safeId` pour lequel il a été construit, un indicateur de fraîcheur et une génération.
- Toute écriture de l'index et toute réinitialisation incrémentent la génération.
- `getIndex(safeId:decrypt:)` capture la génération avant de lire Realm. Il n'installe l'index construit que si la session est encore sur ce `safeId` et que la génération n'a pas changé. Un cache n'est réutilisé que pour le même coffre.
- `UseCase.search` ne rend rien si la session a changé avant la lecture des items trouvés.
- `RealmManager.sessionManager` devient public pour que les repositories comparent la session au coffre capturé.
- AutoFill ne change pas : au début de chaque requête, les clés sont effacées tout de suite (`wipeMasterKeysNow()`), puis le cache est vidé de façon asynchrone, par la fermeture de session que `UseCase.logout()` met en file et par `UseCase.resetSearchCache()`. La session suivante ne s'ouvre qu'après cette fermeture (file unique), et un cache n'est réutilisé que pour le même coffre.

## Conséquences

- Un index d'un autre coffre n'est jamais installé. Une recherche lancée pendant un changement de coffre rend une liste vide.
- La course de données sur `cacheTimer` (un `Timer` créé hors du fil principal) existait avant P4 et n'est pas traitée ici.

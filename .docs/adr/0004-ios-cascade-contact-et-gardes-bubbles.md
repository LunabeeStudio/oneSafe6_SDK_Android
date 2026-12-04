# ADR 0004 : suppression d'un contact en cascade et gardes Bubbles

- **Date** : 2026-10-06 (P4, BU1, BU5)
- **Statut** : acceptée, défaut adopté, objection possible
- **Périmètre** : `oneSafe6_iOS/Modules/Repositories/Bubbles`, `Modules/UseCases/UseCase+Bubbles.swift`, la partie Bubbles de `UseCase+Archive.swift`
- **Lié à** : [ADR 0001](0001-ios-multi-safe-storage-option-a.md) (§6, objets enfants), [ADR 0002](0002-ios-capture-du-coffre-a-l-entree.md)

## Contexte

Les clés locales, messages, conversations et handshakes n'ont pas de `safeId` : ils appartiennent au coffre de leur contact. Un enfant dont le contact a disparu ne se lit plus par les accès cloisonnés, et il se rattacherait à un contact de même id créé plus tard dans un autre coffre. Côté KMP, `RemoveOldSentMessagesUseCase` boucle sur les messages envoyés les plus anciens (crash de production de novembre 2024), et un message envoyé peut être enregistré pour un contact d'un autre coffre.

## Décision

- **Cascade** : supprimer un contact supprime, dans une seule écriture du Realm bubbles et dans le coffre du contact, ses messages, son handshake, ses messages envoyés, sa clé locale, sa conversation, puis le contact. `UseCase.deleteContact` ne supprime plus la conversation lui-même.
- `deleteAllBubblesData` supprime les enfants avant les contacts.
- Enregistrer un contact écrit le contact et sa clé locale dans la même écriture.
- **BU1** : supprimer un message envoyé exige une session et des clés chargées. La ligne d'un autre coffre est refusée par `storageCrossSafeWrite`, et un id inconnu est sans effet. L'erreur arrête la boucle KMP sans crash, puisque le use case KMP est enveloppé dans `OSError.runCatching`.
- **BU5** : enregistrer un message envoyé relit son contact dans la même écriture. Un contact absent ou d'un autre coffre fait lever `storageCrossSafeWrite`.
- **Export et import** : l'export lit Realm pour le coffre exporté, et non plus le cache observé. L'import n'enregistre que les messages et conversations des contacts qu'il a importés.

## Conséquences

- Aucun enfant Bubbles n'est laissé sans contact par l'app.
- Les ids Bubbles d'une archive sont encore gardés tels quels. Importer dans B l'archive d'un coffre A peut donc échouer à mi-chemin, après l'effacement des données Bubbles de B. Ce cas n'existe pas tant qu'il n'y a qu'un coffre. P8E le supprime en régénérant tous les ids Bubbles à l'import.

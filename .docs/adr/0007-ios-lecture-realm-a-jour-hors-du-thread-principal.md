# ADR 0007 : une lecture Realm hors du thread principal part de la dernière version

- **Date** : 2026-10-15 (après P12)
- **Statut** : acceptée, défaut adopté, objection possible
- **Périmètre** : `oneSafe6_iOS/Modules/Storage/Storage/Realm/RealmManager.swift` (`getRealm(for:)`)
- **Lié à** : [ADR 0001](0001-ios-multi-safe-storage-option-a.md), [issue 09](../ios-multi-safe/issues/09-p8-isolation-n-coffres.md) (8E-2, import dans le coffre cible), [issue 13](../ios-multi-safe/issues/13-p12-finitions-release-b.md)

## Contexte

`RealmManager.getRealm(for:)` rend l'instance Realm du thread courant (`Realm(configuration:)`). Depuis bb14af163, seules les lectures de `RSafe` rafraîchissent l'instance d'abord. Sur un thread sans runloop, comme ceux du pool coopératif de Swift Concurrency, une instance gardée en cache par Realm n'avance pas toute seule : une lecture peut voir une version antérieure à une écriture faite dans une autre tâche.

La suite complète l'a montré par intermittence, sur les tests d'import de P8 (`SafeArchiveExportTests`, environ 1 exécution sur 5) :
- la finalisation de l'import lisait la zone de transit (Realm import), écrite pendant l'analyse dans une autre tâche, sans ses contacts. L'import Bubbles était alors ignoré sans erreur (« No error thrown » attendu sur une archive sans `bmk`) ;
- une lecture des contacts juste après `replaceBubblesData` rendait l'état d'avant l'écriture.

Le même risque existe en production pour toute lecture de fond qui suit une écriture d'une autre tâche : export, sauvegarde auto, import, indexation.

## Décision

`getRealm(for:)` rafraîchit l'instance quand l'appel n'est pas sur le thread principal (et, comme avant, pour `RSafe` sur tout thread).

- Le thread principal garde son rafraîchissement par la runloop : pas de `refresh()` qui y livrerait des notifications de façon synchrone au milieu d'une mise à jour de vue.
- `refresh()` ne fait rien dans une transaction d'écriture ni pendant l'envoi de notifications (realm-core, `Realm::do_refresh`). Il ne coûte presque rien quand l'instance est déjà à jour.

## Conséquences

- Les tests d'import passent 15 fois sur 15 (`-test-iterations 15`, `SafeArchiveExportTests` et `ArchiveImportTests`). La suite complète est verte.
- Aucune API ne change. Une lecture de fond voit toujours les écritures validées avant elle.

# P13 : Après la v1 (hors périmètre)

Status: needs-triage

Source : [PRD.md](../PRD.md) (révision 2), §8 « Plan par phases ». Nommage, tâches et phases à jour : [PRD-rev3.md](../PRD-rev3.md), §4 « P13 », qui prévaut.

- **Auto-destruction** et widget panique : on ajoutera alors `RSafeFile`, avec un relink par coffre à son login (D35).
- **Shake-to-lock.**
- **Alignement des sous-clés** (clé d'index aléatoire enveloppée, reconstruction de l'index).
- **Sauvegarde des coffres fermés** (`BGProcessingTask`).
- **Pile Room KMP**, à réévaluer si Apple dispose d'un vrai SQLCipher ou si le statut du SDK Realm bloque. Si elle était retenue, elle passerait par un nouvel ADR, qui devrait aussi revoir la décision NO-KMP.

## Comments

# ADR 0008 : le multi-coffre sort en une seule release, sans flag

- **Date** : 2026-10-19 (après P12)
- **Statut** : acceptée (Nicolas)
- **Périmètre** : `oneSafe6_iOS` (flag `multiSafeUI`, menu Debug, écrans qui le lisaient)
- **Remplace** : la Release A mono-coffre du [PRD-rev3](../ios-multi-safe/PRD-rev3.md) §6.2 et le flag local de P1.10
- **Lié à** : [ADR 0001](0001-ios-multi-safe-storage-option-a.md), [issue 13](../ios-multi-safe/issues/13-p12-finitions-release-b.md)

## Contexte

Le plan prévoyait deux sorties : la Release A, mono-coffre avec `multiSafeUI` faux, pour faire passer la migration des installs existantes ; puis la Release B, qui ouvrait le flag. Le flag ne valait vrai qu'en build Dev, par un interrupteur du menu Debug. La Release A n'a jamais été envoyée, et P8 à P12 sont faits et recettés. Android n'a pas de flag.

## Décision

Une seule sortie, avec tout le multi-coffre. Le flag est retiré :

- `FeatureFlagRepository`, `FeatureFlagRepositoryImpl` et `UseCase+FeatureFlag` reviennent à leur état d'avant le chantier (vides). La clé UserDefaults `isMultiSafeUIDebugEnabled` et `FeatureFlagRepositoryTests` sont supprimés.
- L'interrupteur « Multi-safe UI » (section « Feature flags ») quitte le menu Debug. Les autres outils multi-coffre du menu restent.
- Les branches mono-coffre sont supprimées : « + » du sign-in et de la fenêtre de verrouillage, Réglages à onglets, « Verrouiller » seulement dans Home (par la fenêtre de verrouillage), haptique et sauvegarde iCloud de l'app dans *App wide*, icône d'app hors de *This safe*, libellé des sauvegardes auto « de ce coffre », message `samePasswordAsOtherSafe`, info « un seul coffre biométrique » dans les options de sécurité, et `.locked` au lancement avec zéro coffre une fois l'onboarding fait (D18). `ExtensionsView.Content.all` disparaît.

## Conséquences

- La migration des installs existantes et le multi-coffre arrivent dans la même mise à jour : la recette de mise à jour du 2026-10-16 (issue 04) et celle d'AutoFill avant la première ouverture (issue 08) couvrent ce passage.
- Plus de levier pour masquer le multi-coffre dans un build correctif ; le force-upgrade reste le seul levier distant (comme avant, D34 rejetée).
- Une install DEV garde une valeur `isMultiSafeUIDebugEnabled` orpheline dans UserDefaults, que plus rien ne lit.

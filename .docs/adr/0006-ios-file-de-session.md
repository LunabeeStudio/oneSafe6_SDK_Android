# ADR 0006 : une file ordonne l'ouverture et la fermeture de session

- **Date** : 2026-10-07 (P5, lot 2)
- **Statut** : acceptée, défaut adopté, objection possible
- **Périmètre** : `oneSafe6_iOS/Modules/UseCases/UseCase+Session.swift`, `Modules/CoreCrypto/CoreCrypto.swift`, `Modules/UseCases/UseCase+Crypto.swift`, `Modules/UseCases/UseCase+Biometry.swift` ; depuis l'amendement du 2026-10-07, aussi `Modules/UseCases/UseCase+Authentication.swift`, `UseCase+Bubbles.swift`, `UseCase+Migration.swift`, `oneSafe/AppState/AppState.swift`, `oneSafe/Views/SafeItemEdition/SafeItemEditionViewModel.swift`, `Modules/Model/Draft/SafeItemEditionDraft.swift`, `oneSafe/AppDelegate.swift`, `oneSafe/oneSafeApp.swift`, `Modules/Repositories/Bubbles/ContactRepositoryImpl.swift` et `Features/SignInFeature/SignInView.swift`
- **Lié à** : [ADR 0001](0001-ios-multi-safe-storage-option-a.md) (§15.3), [PRD-rev3](../ios-multi-safe/PRD-rev3.md) P5.1 (SE4, SE5, SE6, BU1, CORECRYPTO-LOAD)

## Contexte

P5.1 demande des `openSession` et `closeSession` « sérialisés (acteur privé du fichier) ». Un acteur Swift exclut les accès simultanés, mais il ne garantit pas l'ordre d'arrivée de deux appels faits depuis deux tâches. Un login lancé juste après un `logout()` pourrait donc passer avant la fermeture, qui fermerait alors la nouvelle session.

Avant P5 :
- `CoreCrypto.unload()` corrigeait cette course par un compteur de génération (#536) ;
- `CoreCrypto` gardait le bloc avant déchargement ;
- le changement de mot de passe rechargeait les clés par `load(scope:)` ;
- la vérification Face ID des réglages passait par un login complet.

## Décision

1. **File synchrone.** Les ouvertures et fermetures passent par une file sous verrou. Chaque opération est une `Task` non structurée qui attend la précédente, et elle est inscrite au moment de l'appel. L'ordre est donc celui des appels. Une fermeture va au bout même si son appelant est annulé (SE5).
2. **`CoreCrypto` ne garde que les clés** :
   - `load(main:searchIndex:bubbles:)` refuse si une clé est présente (`cryptoMasterKeysAlreadyLoaded`) et vérifie que chaque clé fait 32 octets ;
   - `replaceKeys(main:searchIndex:)` exige les trois clés chargées, et `isLoaded` ne repasse pas à faux ;
   - `wipeKeysNow()` efface tout ;
   - `getPersistedMasterKeys()` rend les clés de l'autologin sans les charger (SE6).

   `unload()`, `isUnloadPending` et le compteur de génération disparaissent : la file remplace la course qu'ils corrigeaient.
3. **Bloc avant déchargement.** Il passe dans l'état de session des UseCases, rattaché au coffre de la session qui l'enregistre. Il est lu au moment de l'étape 2 de la fermeture. Il ne s'exécute que si ce coffre est celui qu'on ferme et que les clés sont chargées. Il reste enregistré, comme avant, jusqu'à `deleteBeforeUnloadBlock()`. Un écran d'édition qui survit à un autolock suivi d'un autologin sauve donc son brouillon à chaque verrouillage.
4. **Changement de mot de passe.** Il remplace les clés par `replaceKeys`, et non par `wipeKeysNow()` puis un rechargement (amendement de CORECRYPTO-LOAD). Un passage par « non authentifié » redémarrerait tous les environnements et relancerait les tâches post-connexion (sauvegarde auto, corbeille, purge Bubbles). P6.4 reprend ce chemin.
5. **`areBiometryCredentialsValid(prompt:)` est avancé de P6.3.** La vérification Face ID des réglages compare `mk` à la clé chargée, au lieu d'un login complet qui fermerait puis rouvrirait la session.
6. **Gate de PR.** Aucun appel de `CoreCrypto.load…` hors de `UseCase+Session.swift`. `replaceKeys` n'est appelé que par le changement de mot de passe.

## Conséquences

- `logout()` rend une tâche. L'arrêt des observateurs et l'effacement des clés ne sont plus faits pendant l'appel. `wipeMasterKeysNow()` reste synchrone pour AutoFill et pour l'expiration de la tâche d'arrière-plan d'`AppState`.
- `isLogoutPending()` est vrai de l'appel de `logout()` jusqu'à la fin de sa fermeture.
- `AppState.performAutoLogin()` attend le login, et la fenêtre de verrouillage reste affichée jusqu'à sa fin.
- `CoreCryptoUnloadTests` devient `CoreCryptoKeysTests`. Ses scénarios de session (« verrouiller puis login », bloc avant déchargement, déconnexion en attente) passent dans `SessionTests`.

## Amendement des 2026-10-07 et 2026-10-08 (revue de fin de P5, lot 9 et sa revue)

La revue de fin de P5 a trouvé des défauts de la file, introduits par le passage du login en async. Cinq décisions :

1. **Ordre de fermeture.** L'étape 1 arrête les observateurs, arrête la purge des messages envoyés et annule les étapes d'après session, sans les attendre. L'étape 2 exécute le bloc avant déchargement. La fermeture attend ensuite la purge et les étapes, puis efface les clés et décharge le coffre. Avant, le bloc attendait la fin des deux tâches : une tâche lente à s'arrêter retardait la sauvegarde du brouillon, qui était perdu si l'expiration de la tâche d'arrière-plan effaçait les clés entre-temps. La règle de BU1 tient toujours : purge annulée à l'étape 1 et finie avant l'effacement des clés.
2. **Purge fermée pendant la fermeture.** Une purge demandée après l'étape 1 ne démarre pas. La purge est rouverte à l'ouverture suivante d'une session de l'app, jamais dans AutoFill.
3. **Compteur de déconnexions.** `logout()` incrémente un compteur au moment de l'appel. Chaque point d'entrée de login le lit avant de dériver ses clés, et l'ouverture mise en file lève `CancellationError` si une déconnexion a été demandée depuis. Un login commencé après la déconnexion s'ouvre toujours (SE6). Cas couverts : un « X » dans AutoFill pendant la dérivation, et le retour en arrière-plan pendant un autologin. L'autologin vérifie aussi l'annulation juste après avoir lu le compteur. Une annulation arrivée avant cette lecture l'arrête avant qu'il ne prenne les clés persistées ; une annulation arrivée après est couverte par le compteur, puisque `AppState` annule puis déconnecte dans le même bloc synchrone. La biométrie `RSafe` relit aussi le compteur juste après ses lectures keychain : une déconnexion pendant l'invite Face ID lève alors `CancellationError` avant toute lecture Realm, au lieu d'une erreur de Realm déchargé.
4. **Ouverture idempotente.** Ouvrir le coffre déjà ouvert avec la même clé principale chargée ne fait rien : pas de fermeture, pas de passage par « non authentifié ». Un second login (bouton Face ID ou touche Entrée pendant la dérivation) ne ferme plus la session que le premier vient d'ouvrir. Le sign-in bloque aussi ces deux déclencheurs pendant un login.
5. **Chemins `RSafe` et file.** La boucle par mot de passe, la biométrie et l'autologin sur `RSafe` attendent les opérations de session déjà en file avant de lire `RSafe`, car `logout()` décharge encore les Realms jusqu'à #48. `performOpenSession` relit la ligne `RSafe` dans la file et refuse un coffre en suppression.

Conséquences :
- `openSession` et `openLegacySession` prennent `logoutsCount` (lu à l'appel par défaut, transmis par les points d'entrée) ; `openLegacySession` prend aussi `isAutoFill`, testable comme `openSession`.
- `AppState` garde la tâche d'autologin : un second retour au premier plan ne relance rien. Un nouveau passage en arrière-plan l'interrompt : la tâche est annulée, les clés persistées sont effacées, le verrouillage devient un verrouillage d'inactivité et une déconnexion est mise en file sous une tâche d'arrière-plan. Le sign-in est affiché au retour au premier plan, et non pendant le passage en arrière-plan, pour que sa biométrie automatique se déclenche. Ce retour demande donc le mot de passe (ou Face ID), même dans le délai « en changeant d'app ». Choix délibéré : l'autologin a pu consommer les clés persistées, et un comportement fixe vaut mieux qu'un autologin qui réussit ou non selon l'instant de l'interruption. Un verrouillage par proximité pendant un autologin l'annule aussi et efface les clés persistées, puis déconnecte comme tout verrouillage d'inactivité, sign-in affiché tout de suite avec le snackbar de proximité (Face ID par le bouton, capteur couvert). Le verrouillage par proximité différé ne s'applique que si l'app est active, un coffre déverrouillé et aucune déconnexion en attente.
- Le minuteur d'inactivité est arrêté à tout verrouillage (y compris le verrouillage depuis les réglages, par `switch(to:)`) et n'est jamais armé tant que l'app est verrouillée (option, changement de coffre, toucher sur la fenêtre de verrouillage). Sans cela, la déconnexion d'un verrouillage en arrière-plan changeait l'autologin en mot de passe, et un minuteur resté armé faisait échouer un login par mot de passe en cours sur le sign-in de la fenêtre (compteur de déconnexions).
- Le bloc avant déchargement de l'éditeur d'item ne fait rien entre le vidage de ses champs et leur rendu au retour suivant. Ce rendu applique le brouillon s'il y en a un ; s'il n'y a aucun brouillon, l'éditeur est reconstruit depuis l'item (valeurs et couleurs d'origine, modifications non sauvées perdues). Un brouillon illisible laisse l'éditeur vidé. Le rendu ne se fait que si la session est encore ouverte, dans l'ordre des transitions (file série), et c'est une tâche annulée par le verrouillage suivant, vignettes et durées comprises. Enregistrer est désactivé tant que les champs sont vidés, et `saveData()` ne fait rien dans cet état. Le brouillon garde les masques des champs. Il n'est plus effacé à sa lecture : il est remplacé par une écriture atomique à la sauvegarde suivante, et effacé à la fin de l'édition, quelle qu'elle soit (enregistrement, annulation, ou fermeture de l'écran par glissement ou par la navigation, à la libération du view model, qui n'est plus retenu par les closures gardées dans l'état de la vue), au démarrage d'une nouvelle édition et au lancement ou à la fermeture de l'app. Le bloc est enregistré avec un identifiant : un éditeur ne supprime que le sien. Sans cela, une fermeture tombée entre le rechargement des clés et le rendu du brouillon (par exemple un retour en arrière-plan juste après l'autologin) enregistrait des champs vides par-dessus le vrai brouillon.
- Les étapes d'après session vérifient l'annulation, et V1→V2 n'écrit la version 2 que si l'ordre des messages a vraiment été migré.

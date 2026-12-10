---
title: Historique d’annulation
description: "Revenez à n’importe quel point de modification récent de la session, et récupérez les modifications non enregistrées après un plantage."
source: 23a070508669
---

Editora tient, pendant la session, une **chronologie de points de contrôle** à mesure que vous modifiez, un par
salve de frappe. Elle est plus fine que l’[Historique local](/docs/local-history), qui se base
sur les enregistrements, et limitée à la session
(elle n’est pas conservée, et elle est désactivée en mode gros fichier et pour les documents de plus d’un
million de caractères).

![Un fichier Python avec la fenêtre d’outils Historique d’annulation à droite, qui liste des points de contrôle horodatés, chacun avec la ligne qu’il a touchée](/screenshots/features/undo-history.png "La fenêtre d’outils Historique d’annulation : un point de contrôle par salve de frappe.")

Jusqu’à **50** points de contrôle sont conservés, dans la limite d’un budget mémoire, selon la limite
atteinte en premier : un fichier ordinaire en garde 50, un gros fichier en garde moins. Le budget
est partagé par **tous les fichiers ouverts ensemble** (64 millions de caractères), et les points de contrôle
les plus anciens partent en premier. Fermer un onglet libère aussitôt ses points de contrôle.

L’annulation ordinaire (**Édition : Annuler**, `C-/` dans les raccourcis Emacs, `Ctrl+Z` dans les
autres, `Cmd+Z` sous macOS) défait un mot ou une ligne à la fois, et non une salve
de frappe entière. Une étape d’annulation se termine après une frappe qui finit par une espace ou un saut
de ligne, après une suppression qui franchit une espace, et après une pause de 400 millisecondes. Un
collage, un extrait ou un formatage constituent chacun une étape à part entière.

L’annulation ordinaire est bornée de la même façon que les points de contrôle : un document garde
jusqu’à 300 étapes d’annulation, et les étapes d’annulation de tous les documents ouverts ensemble ne contiennent pas
plus de 64 millions de caractères de texte. Au-delà, le document modifié le moins récemment abandonne ses
étapes les plus anciennes en premier, et chaque document garde au moins sa dernière étape. Fermer
un onglet libère aussitôt ses étapes d’annulation.

## La fenêtre surgissante (recommandée)

`undoHistory.jump` (`M-g v` dans les raccourcis Emacs) ouvre les points de contrôle du tampon actif dans une
fenêtre surgissante filtrable, chacun avec un aperçu de la ligne du curseur et son heure de capture. Tapez pour
filtrer, puis choisissez-en un pour revenir à cet état. Le saut est une seule restauration
annulable : vous pouvez donc l’annuler (`edit.undo`).

![La fenêtre surgissante Historique d’annulation au-dessus de shelf.py : un champ de filtre et cinq points de contrôle, du plus récent au plus ancien, chacun avec la ligne qu’il a touchée et l’heure à laquelle il a été pris](/screenshots/docs/undo-history-popup.png "La fenêtre surgissante Historique d’annulation : choisissez un point de contrôle pour y revenir.")

## La fenêtre d’outils

La fenêtre d’outils **Historique d’annulation** (`M-g u`) affiche la même chronologie ; double-cliquez
ou appuyez sur Enter sur un point de contrôle pour y revenir. Le menu contextuel d’un point de contrôle (ou la
touche Menu, ou Shift+F10) propose **Restaurer cet état**, qui est aussi la commande
**Historique d’annulation : Restaurer cet état** (`undoHistory.restoreSelected`). Son bouton dans la barre latérale est désactivé par défaut
(la fenêtre surgissante est le point d’entrée principal) ; activez-le dans **Paramètres → Fenêtres d’outils**
ou avec `tool.undoHistory`.

## Fichiers sans annulation

Un fichier de 200 000 lignes ou plus (ou de 16 Mo ou plus), ou qui contient une ligne d’un million de caractères ou plus, s’ouvre en
[Mode Affichage](/docs/editing#read-only-and-view-mode) puis, une fois l’édition activée, en
[mode gros fichier](/docs/troubleshooting#performance), qui ne garde aucune étape d’annulation.
La saisie n’y est pas annulable. Une **modification en masse** est traitée autrement,
car elle change du texte que vous ne regardez pas : Remplacer dans les fichiers, une
transformation de lignes, la sortie d’un outil externe, une réécriture par l’IA, une modification par l’agent IA,
le serveur MCP ou une extension, une modification d’un serveur de langage, et l’application d’une modification depuis
un diff.

Avant une telle modification, Editora enregistre le texte actuel du fichier, modifications non enregistrées
comprises, dans l’[Historique local](/docs/local-history) sous la forme d’une
révision intitulée « Avant ‹opération› (sans annulation) », et la barre d’état indique où se trouve
la copie. La modification attend un instant que la copie atteigne le disque. Si la
copie ne peut pas être faite (l’Historique local est désactivé, le fichier est sans titre, distant ou
chiffré, ou l’écriture échoue ou ne se termine pas à temps), la modification n’est **pas
appliquée** et la barre d’état dit pourquoi.

## Récupération après plantage

Les étapes d’annulation et les points de contrôle vivent en mémoire. Pour protéger le texte non enregistré d’un
plantage, Editora garde aussi sur le disque une **copie de récupération** de chaque onglet qui a des
modifications non enregistrées, tampons sans titre compris, dans chaque fenêtre. Les copies se trouvent dans
le dossier `recovery/` du [dossier de configuration](/docs/configuration).

Une copie est écrite une à deux secondes après une pause dans la frappe, et au moins
toutes les dix secondes tant que vous continuez à taper ; les très gros documents sont copiés moins
souvent. Elle est supprimée quand vous enregistrez le fichier, le rétablissez, le ramenez par vos modifications à son
texte enregistré, ou fermez l’onglet. Une fermeture normale n’en laisse aucune.
Les [fichiers chiffrés](/docs/encrypted-files) n’ont pas de copie de récupération : leur texte
n’atteint donc jamais le disque en clair.

### Après une fermeture anormale

Si Editora ne s’est pas fermé normalement (un plantage, un arrêt forcé, une déconnexion, une coupure de courant), le
lancement suivant ouvre **Récupérer les modifications non enregistrées**. Cette fenêtre liste chaque tampon conservé avec son
nom, son emplacement et l’heure à laquelle la copie a été faite, et signale ceux qui demandent de
l’attention :

- le fichier **a changé sur le disque** depuis que les modifications ont été faites,
- le fichier **n’existe plus**, ou
- le fichier est **distant**.

| Bouton | Effet |
| --- | --- |
| **Tout restaurer** (Enter), **Restaurer la sélection** | Ouvre le texte conservé dans des onglets non enregistrés |
| **Abandonner la sélection…**, **Tout abandonner…** | Supprime les copies, après confirmation |
| **Décider plus tard** (Escape) | Ne change rien ; la liste est proposée de nouveau au prochain lancement |

**La restauration n’écrit jamais dans vos fichiers.** Le texte s’ouvre dans un onglet marqué
non enregistré, avec l’encodage et les fins de ligne du fichier, et rien n’atteint le
disque tant que vous n’enregistrez pas. Un fichier restauré qui a changé sur le disque entre-temps est
traité comme tout autre fichier modifié sous des modifications non enregistrées : Editora vous prévient
et demande confirmation avant qu’un enregistrement ne l’écrase. Si le fichier est déjà ouvert avec ses propres
modifications non enregistrées, ou s’il s’agit d’un fichier distant dont la connexion n’est pas ouverte, le
texte récupéré s’ouvre plutôt dans un tampon sans titre distinct.

`file.recoverUnsavedEdits` (**Fichier : Récupérer les modifications non enregistrées…**) rouvre la liste
à tout moment.

### Limites et paramètre

- Un tampon de plus de **16 millions de caractères** n’a pas de copie de récupération. La barre d’état
  le signale une fois ; enregistrez le fichier pour garder vos modifications.
- Les onglets qui ne sont pas des éditeurs de texte (vues d’image, hexadécimales, PDF, de diff et de fusion), un
  journal suivi, et un fichier qui n’a été que partiellement chargé ne sont pas couverts.
- Une copie de récupération est du texte brut dans votre dossier de configuration, lisible uniquement par votre
  compte utilisateur là où la plateforme le permet.

Le paramètre est **Conserver une copie de récupération des modifications non enregistrées** dans **Paramètres →
Espace de travail**, activé par défaut ; `view.toggleCrashRecovery` (**Affichage : Basculer la récupération
après plantage**) le bascule aussi. Le désactiver supprime les copies actuelles. Les copies
laissées par une exécution précédente sont toujours proposées.

Les autres choses qu’Editora propose de remettre en place après une interruption (un enregistrement qui ne s’est
pas terminé, une refactorisation interrompue) sont listées dans
[Dépannage](/docs/troubleshooting#after-a-crash-or-an-interrupted-save).

## Annuler la dernière suppression

Editora demande de la même façon partout avant que quelque chose ne soit perdu. La question
nomme ce qui disparaît, son bouton de confirmation porte le nom de l’action elle-même (Supprimer, Abandonner,
Remplacer, Écraser, Réinitialiser) en rouge, et **Annuler** est le bouton par défaut : Enter
garde ce que vous avez, et seul un clic sur le bouton rouge le supprime. Là où la
question propose une action sûre à côté de l’action rouge, comme Enregistrer à côté d’Abandonner,
c’est l’action sûre qui est le bouton par défaut. Chaque boîte de dialogue place Annuler à gauche de
ses actions, sous Windows, macOS et Linux de la même façon.

Certaines choses se suppriment d’une seule touche, sans question, car une question à chaque
fois serait pénible : un espion ; un point d’arrêt avec une condition, un message de journal ou
un nombre de passages ; un groupe ou un filtre de points d’arrêt ; un point d’arrêt de méthode ou un point
d’observation de champ avec une condition ; un point d’arrêt d’exception ; une valeur épinglée à une ligne ;
un signet avec un mnémonique ; un raccourci que vous avez supprimé ou réinitialisé ; un mot de votre
dictionnaire personnel ; un paramètre remis à sa valeur par défaut ; et la valeur d’un projet
retirée d’un paramètre. La barre d’état signale quand l’un d’eux disparaît, et
**Édition : Annuler la dernière suppression** (`edit.undoRemoval`, dans le menu **Édition**) remet le
dernier en place tel qu’il était : à sa place dans sa liste, avec sa condition, son
état de pause ou son mnémonique. Cette commande n’a pas de touche tant que vous ne lui en donnez pas une.

- Elle garde les vingt suppressions les plus récentes d’une fenêtre, jusqu’à la fermeture de la fenêtre.
- Quand quelque chose ne peut plus revenir là où il était (son fichier a été fermé, la
  ligne contient autre chose, la touche lance maintenant une autre commande, un nouveau point d’arrêt
  est sur la ligne), elle le dit et ne change rien.
- Un simple point d’arrêt ou signet n’est pas enregistré : la touche qui l’a retiré le
  remet en place.
- Une suppression faite dans les Paramètres est signalée dans la barre d’état de la fenêtre de l’éditeur et
  annulée depuis la fenêtre de l’éditeur.

## Voir aussi

Ceci complète l’**annulation par mot ou par ligne**, où une annulation retire un mot ou une ligne
plutôt qu’une salve de frappe contiguë entière. Pour une récupération à plus long terme d’une session à l’autre,
voir l’[Historique local](/docs/local-history), qui enregistre
les sauvegardes ; la [récupération après plantage](#crash-recovery) est la seule des trois qui
couvre le texte que vous n’avez pas enregistré.

---
title: Diff et fusion
description: "Revues de fichiers, de dossiers, de patchs et Git ; résultats modifiables ; actions par bloc ; et résolution de fusion à trois voies."
source: 734d5d8b4c11
---

Editora intègre un comparateur de diff et un outil de résolution des conflits de fusion. Les
comparaisons appuyées sur Git exigent que [Git](/docs/git) soit activé ; comparer deux fichiers quelconques
ne l’exige pas.

## Comparateur de diff

Comparez des fichiers dans un onglet dédié, **côte à côte** ou **unifié**, avec un fond par
ligne, la mise en évidence des mots modifiés dans la ligne, des rubans de modification entre les blocs liés,
et une vue d’ensemble de tout le document sur le bord droit.

![Un diff côte à côte de Themes.java, HEAD à gauche et l’arbre de travail à droite, avec une ligne modifiée en surbrillance, la mise en évidence des mots modifiés à l’intérieur, et les lignes inchangées repliées](/screenshots/features/diff-merge.png "Le comparateur de diff, côte à côte, avec les lignes inchangées repliées.")

| Comparer | Commande | Touche Emacs |
| --- | --- | --- |
| Avec HEAD | `diff.vsHead` | `C-x v =` |
| Avec un commit | `diff.vsCommit` | (palette) |
| Avec une branche | `diff.vsBranch` | (palette) |
| Avec une étiquette | `diff.vsTag` | (palette) |
| Avec un autre fichier | `diff.compareWith` | (palette) |
| Le presse-papiers ou un texte vide avec le fichier actif | `diff.compareClipboard` / `diff.compareBlank` | (palette) |
| Deux dossiers récursivement | `diff.compareDirectories` | (palette) |
| Tous les changements indexés | `diff.reviewStaged` | (palette / fenêtre Commit) |
| Tous les changements non indexés et non suivis | `diff.reviewUnstaged` | (palette / fenêtre Commit) |
| Ouvrir un `.patch`/`.diff` dans le comparateur | `diff.openPatchFile` | (palette) |

Les autres raccourcis clavier n’en associent aucune par défaut ; la
[référence des raccourcis](/keybindings) liste tous les raccourcis clavier.

Quand un fichier est ouvert, son texte en direct (éventuellement non enregistré) sert de côté
de travail. Un fichier unifié `.patch`/`.diff` s’ouvre comme une seule revue multi-fichiers navigable,
avec l’état et les statistiques de chaque fichier, et chaque bloc porte les numéros de ligne qu’indique
son en-tête : un bloc à la ligne 500 est numéroté à partir de 500, et l’écart entre
deux blocs est visible. Les revues Git offrent la même navigation sur chaque
fichier indexé ou de l’arbre de travail. Les diffs ouverts **s’actualisent en direct** quand les
fichiers sous-jacents changent sur le disque ou après une modification Git comme un commit, une indexation
ou un checkout, en conservant la modification sélectionnée, les positions de défilement, le côté
qui a le focus et le séparateur de la liste des fichiers.

Les paramètres de comparaison peuvent ignorer les espaces ou la casse, utiliser l’alignement intelligent des lignes,
replier le contexte inchangé, renvoyer les lignes longues à la ligne, changer de disposition, inverser les côtés et
exporter un patch. Les entrées binaires et très volumineuses se replient sur des métadonnées sûres ou des comparaisons
de lignes bornées au lieu d’être décodées ou affichées comme du texte ordinaire, et
ces comparaisons dégradées restent en lecture seule. Dans un bloc de lignes réécrites, les
lignes supprimées sont listées d’abord et leurs remplaçantes ensuite, avec ou
sans alignement intelligent.

Les paramètres sont aussi des commandes, qui agissent sur le diff où se trouve le clavier :

| Action | Commande |
| --- | --- |
| Comparer les espaces exactement, sans ceux des bords, ou pas du tout | `diff.cycleWhitespace` |
| Replier ou afficher les lignes inchangées | `diff.toggleCollapseContext` |
| Renvoyer les lignes longues à la ligne | `diff.toggleWrapLines` |
| Marquer les mots modifiés dans les lignes modifiées | `diff.toggleWordHighlight` |
| Fichier suivant / précédent d’une revue de patch ou de dossier | `diff.nextFile` / `diff.previousFile` |
| Ouvrir le fichier à la ligne modifiée sous le curseur | `diff.openLineInEditor` |
| Exporter la comparaison en patch | `diff.exportPatch` |

**Exporter le correctif…** enregistre la comparaison actuelle dans un fichier unifié `.patch`. Le
patch garde les fins de ligne propres à chaque côté : celui qui est fait à partir d’un fichier aux fins de ligne Windows
(CRLF) s’applique à ce fichier, et il conserve l’absence de saut de ligne final sur
l’un ou l’autre côté modifié. Un fichier dans un encodage à un octet comme Latin-1 ou
Windows-1252 reçoit son patch dans cet encodage ; sinon le patch est en UTF-8. Le
patch est calculé en arrière-plan, et deux textes qui n’ont presque rien en
commun sont écrits en un seul bloc. L’export est indisponible quand un côté est binaire ou
trop volumineux pour être chargé.

Un `.patch`/`.diff` ouvert pour revue peut être appliqué depuis le comparateur :
**Diff : Appliquer le correctif examiné à l’arbre de travail** (`diff.applyPatchToWorkingTree`)
ou **Diff : Appliquer le correctif examiné à l’index** (`diff.applyPatchToIndex`).

Pour créer un patch à partir des changements indexés, des changements non indexés ou d’un commit, ou pour en appliquer
un à l’arbre de travail ou à l’index, voir [Patchs Git](/docs/git#patches).

### Intelligence du code dans un diff

Quand un côté d’un diff est votre fichier (une modification de l’arbre de travail, ou un fichier
comparé avec HEAD, une branche ou une révision), ces commandes fonctionnent depuis ce
côté, en vue côte à côte :

- **Afficher la documentation (survol)** répond sur le diff, au curseur.
- **Aller à la définition** et **Rechercher les références** ouvrent le fichier à la ligne et
  à la colonne du curseur et s’exécutent à partir de là.
- **Afficher sur la carte** (`projectMap.revealActiveFile`) montre ce fichier sur la
  Carte du projet.

Elles utilisent vos raccourcis habituels, et fonctionnent partout où le curseur se trouve sur une ligne de
votre fichier : de son côté, sur les lignes inchangées de l’autre côté (ce sont les mêmes
lignes), et dans la vue unifiée sur les lignes inchangées et ajoutées.

Sur une ligne que votre fichier n’a pas, comme une ligne modifiée de la révision ou une
ligne supprimée dans la vue unifiée, **Afficher la documentation (survol)** et **Aller à la définition** interrogent
la révision elle-même. Editora donne le texte de la révision au serveur de langage de votre fichier
comme document temporaire, à côté du fichier mais jamais écrit sur le
disque, pose la question, puis le referme. Une définition située dans la
révision déplace le curseur du diff à cet endroit ; une définition ailleurs s’ouvre comme d’habitude.
Le serveur de langage du fichier doit être en cours d’exécution (ouvrez le fichier une fois s’il ne
l’est pas), et une révision trop grande pour lui n’est pas envoyée. La plupart des serveurs répondent pour
un tel document. Le serveur Java ne répond que dans un dossier approuvé, où il
charge votre build ; ailleurs, il voit chaque fichier isolément. gopls le lit comme faisant partie du paquet du fichier, si bien que pendant un instant
il signale les déclarations de la révision comme déclarées deux fois. rust-analyzer ne donne
aucune réponse, car le document ne fait pas partie du crate. **Rechercher les références** et **Afficher sur la carte** indiquent que la ligne
n’est pas dans votre fichier. Dans un diff entre deux révisions, il n’y a pas de fichier, et les
commandes fonctionnent comme partout ailleurs.

## Comparaisons de dossiers

Faites un clic droit sur un dossier dans l’arborescence du projet pour le comparer récursivement avec HEAD, une
branche, une étiquette ou une révision choisie. `git.compareBranch` passe en revue chaque fichier qui
diffère entre une branche et la branche courante, et le Journal Git passe en revue un commit
ou la différence entre deux commits sélectionnés (voir
[Journal Git](/docs/git#git-log)). Vous pouvez aussi comparer deux répertoires quelconques avec
`editora --diff-ui DIR DIR`. L’analyse s’exécute en arrière-plan, respecte les règles d’exclusion
de Git des deux côtés, exclut `.git`, et ne liste que les fichiers modifiés, présents seulement à gauche
ou seulement à droite, dans une revue chargée à la demande.

`editora --diff-ui LEFT RIGHT` démarre un espace de comparaison isolé sans
restaurer une session Editora normale. Utilisez le bouton à la marque Editora de sa barre d’outils
(ou **Diff : Quitter la fenêtre de diff seul**, `diff.exitDiffMode`) pour restaurer toute
l’interface sans fermer ni recharger la comparaison. Quand Editora est déjà
en cours d’exécution, la comparaison s’ouvre dans sa propre fenêtre de cet éditeur
(voir [Un seul éditeur, pas deux](/docs/cli#one-editor-not-two)).

## Appliquer des modifications

Du côté modifiable, des flèches dans la gouttière vous permettent d’**appliquer les modifications bloc par bloc** : un
chevron simple sur chaque ligne modifiée, et un chevron double au début d’un bloc
entier. Le bouton **Appliquer tous les changements au fichier local** de la barre d’outils remplace le fichier modifiable par l’autre côté
en bloc (après une confirmation). Les comparaisons Git proposent aussi les actions Indexer, Retirer de l’index
et Annuler pour le bloc ou la ligne sélectionnés, ainsi que Copier le bloc et Ouvrir la ligne
modifiée.

Les applications passent par un tampon annulable : **Annuler** et **Enregistrer** de la barre d’outils
agissent sur elles, et rien n’est écrit sur le disque avant que vous enregistriez. Le côté
modifiable dépend de la comparaison (le fichier de travail pour la comparaison avec HEAD et avec un commit,
votre fichier local pour Comparer avec…). Les fins de ligne et l’état du saut de ligne final sont
conservés, et un contenu local périmé est rejeté plutôt qu’écrasé.

Pour une comparaison locale, **Modifier le résultat local** ouvre sous le diff un brouillon de résultat
avec coloration syntaxique. Modifier le brouillon refait le diff après une courte pause ; l’appliquer
change le véritable éditeur en une seule opération protégée et annulable. Il n’est jamais enregistré
implicitement. Les brouillons de résultat participent à la protection à la fermeture des onglets et des fenêtres : un
résultat modifié ne peut pas disparaître sans le même choix Enregistrer / Abandonner / Annuler
que pour un tampon ordinaire. Les blocs Git/index périmés sont rejetés plutôt qu’appliqués
à un arbre de travail plus récent.

Les mêmes actions fonctionnent au clavier :

| Action | Commande |
| --- | --- |
| Appliquer au fichier local la modification sous le curseur, ou seulement sa ligne | `diff.applyChange` / `diff.applyLine` |
| Copier le saut de ligne final de l’autre côté, ou son absence | `diff.applyFinalNewline` |
| Reprendre la dernière modification appliquée | `diff.undoApplied` |
| Enregistrer le fichier auquel les modifications ont été appliquées | `diff.saveResult` |
| Indexer, retirer de l’index ou annuler seulement la ligne sous le curseur | `diff.stageLine` / `diff.unstageLine` / `diff.revertLine` |
| Appliquer ou réinitialiser le résultat modifié | `diff.applyResult` / `diff.resetResult` |

## Conflits de fusion

Quand Git a des étapes d’index non fusionnées, `merge.resolve` ouvre un outil de résolution
à trois voies qui utilise l’ancêtre commun, le nôtre et le leur. Les modifications indépendantes et identiques
se combinent automatiquement ; les régions divergentes proposent les choix Base, Nôtre et Leur
au-dessus d’un Résultat modifiable. L’application est annulable et protégée contre un
tampon qui a changé pendant que l’outil de résolution était ouvert. Une fois que vous avez modifié le Résultat
à la main, choisir une autre résolution ne peut pas effacer ces modifications en silence.

L’outil de résolution regroupe les modifications comme Git : les modifications sur des lignes voisines forment
un seul conflit, si bien que chaque région que Git a signalée comme conflit est affichée et qu’aucune n’est
combinée sans être vue. Chaque conflit peut recevoir **Accepter le nôtre**, **Accepter le leur**,
**Accepter les deux** ou **Accepter la base**, et l’en-tête compte combien sont
résolus. Un conflit que vous laissez non résolu est réécrit exactement tel qu’il était.

Si le fichier diffère de la fusion par Git des trois versions, par exemple
parce que vous avez déjà résolu certains conflits à la main, l’outil de résolution part
des marqueurs de conflit que le fichier contient encore, et ce que vous avez résolu reste résolu.
Quand il ne peut pas savoir ce que vous voulez, le plus souvent parce que le fichier n’a plus de marqueurs
et semble déjà résolu, il demande : **Repartir des versions de Git** affiche
de nouveau chaque conflit, et appliquer ce résultat remplace ce que contient le fichier ;
**Utiliser les marqueurs du fichier** est proposé quand le fichier a encore des marqueurs ; Annuler
laisse le fichier tel quel.

Quand le fichier fait partie des fichiers en conflit du dépôt et que le résultat n’a plus
de conflit, l’appliquer enregistre aussi le fichier et l’indexe, ce qui le retire
du groupe Conflits de la fenêtre Commit. Une résolution partielle est seulement écrite
dans le tampon. La fenêtre Commit est l’endroit où sont listés les fichiers en conflit, avec
des actions pour garder un côté et Marquer comme résolu, et les commandes Continuer / Ignorer / Abandonner
de l’opération ; voir
[Opérations en cours et conflits](/docs/git#operations-in-progress-and-conflicts).

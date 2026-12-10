---
title: Coloration des TODO
description: "Mettez en surbrillance TODO, FIXME et vos propres motifs regex dans l’éditeur, et regroupez-les dans une fenêtre d’outils."
source: 1b34f6e98c1a
---

Editora met en surbrillance les **motifs de type TODO / FIXME** partout où ils apparaissent,
à la manière d’IntelliJ, et les regroupe dans une fenêtre d’outils **TODO**. C’est activé par défaut.

![Un fichier Java avec des commentaires TODO mis en surbrillance dans l’éditeur, et la fenêtre d’outils TODO en dessous, groupée par fichier](/screenshots/features/todo-highlighting.png "Les commentaires TODO mis en surbrillance dans l’éditeur et regroupés dans la fenêtre d’outils TODO.")

## Dans l’éditeur et la fenêtre d’outils

- Les correspondances sont mises en surbrillance dans le texte et listées dans la fenêtre d’outils **TODO**
  (`tool.todo`, `M-g o`), groupées par fichier. Double-cliquez sur un résultat pour y aller.
- Dans une fenêtre de projet, la fenêtre d’outils analyse l’arborescence du projet, plus les fichiers
  ouverts qui sont en dehors. Elle ignore ce que `.gitignore` exclut, et chaque
  dossier `node_modules`, tant que **Exclure de la recherche les fichiers et dossiers du .gitignore**
  est activé (Paramètres → Recherche).
- Dans la fenêtre **Aucun projet**, la fenêtre d’outils ne liste que l’onglet actuel et
  se met à jour à mesure que vous le modifiez. Elle est masquée, bouton de bande compris, tant que l’onglet
  n’a aucun TODO ; un nouveau fichier non enregistré compte comme n’en ayant aucun. Si elle était ouverte quand
  elle a été masquée, elle revient au prochain onglet ou à la prochaine modification qui a des TODO.
- Les correspondances apparaissent aussi sous forme de **bandes d’aperçu** sur la barre de défilement et sur le
  bord de la minicarte, chacune dans la couleur de son motif. Cliquez sur une bande pour y aller, survolez-la pour voir
  la ligne.

## Motifs

Configurez les motifs dans **Paramètres → TODO → Coloration TODO**. Chaque ligne a
une case d’activation, un nom, une regex, un sélecteur de couleur, **Aa** (respecter la casse) et un
bouton de suppression. Six sont fournis par défaut, chacun dans sa propre couleur : **TODO**,
**FIXME**, **HACK**, **NOTE**, **XXX** et **DONE**. Ajoutez-en un rapidement depuis la
palette avec **TODO : Ajouter un motif…** (`todo.addPattern`).

- **Ajouter un motif** ajoute une ligne vide avec le curseur dans son nom. Tapez un nom
  comme `BUG` et la regex se remplit en `\bBUG\b`, le nom comme mot entier.
  Tant que la regex est encore celle du nom, renommer le motif la change aussi ;
  une regex que vous avez écrite vous-même reste intacte.
- Une ligne a besoin d’un nom et d’une regex. Un nom vide, une regex vide ou une regex qui
  n’est pas valide colore le champ en rouge, avec la raison dans son infobulle, et n’est pas
  enregistré tant que vous ne l’avez pas corrigé.
- Le bouton de suppression demande confirmation avant de supprimer un motif ; **Annuler** est le
  choix par défaut.

## TODO structurés

Une correspondance peut porter une étiquette et une priorité après son mot-clé :

```
// TODO [auth] (high) fix token refresh
```

La forme est `KEYWORD [tag] (priority) description`. Seul le mot-clé est
obligatoire ; l’étiquette et la priorité sont facultatives et viennent dans cet ordre. Un deux-points
juste après le mot-clé est accepté (`TODO: fix it`). La priorité est l’une de
`critical`, `high`, `medium` ou `low`, quelle que soit la casse. Chaque partie a sa
propre couleur, réglée dans **Paramètres → TODO → Couleurs des parties TODO** ou avec
`todo.setPartColor`.

Le sélecteur **Grouper par** de la fenêtre d’outils groupe les correspondances par **Fichier**,
**Priorité**, **Étiquette** ou **Mot-clé**. Faites un clic droit sur une correspondance pour la modifier dans votre
source : **Marquer comme terminé** réécrit son mot-clé en `DONE` (**Rouvrir** l’annule),
**Priorité** définit ou efface la priorité, et **Modifier la description…** change le
texte. Les mêmes actions agissent sur la correspondance sélectionnée depuis la palette :
`todo.markSelectedDone`, `todo.reopenSelected`, `todo.setSelectedPriority` et
`todo.editSelectedDescription`.

## Commandes

| Action | Commande | Touche Emacs |
| --- | --- | --- |
| Afficher ou masquer la fenêtre d’outils TODO | `tool.todo` | `M-g o` |
| Actualiser l’analyse | `todo.refresh` | (palette) |
| Ajouter un motif | `todo.addPattern` | (palette) |
| TODO suivant / précédent | `todo.next` / `todo.previous` | `M-g ]` / `M-g [` |
| Définir la couleur d’une partie | `todo.setPartColor` | (palette) |

La coloration s’exécute hors du thread de l’interface et avec un délai d’attente, et l’analyse du projet est
paresseuse (seulement quand la fenêtre d’outils est ouverte ou actualisée), si bien qu’elle reste peu coûteuse.
Sans projet, `tool.todo` et `todo.refresh` sur un onglet sans TODO le signalent
dans la barre d’état au lieu d’ouvrir une fenêtre vide. Utilisez
*Affichage : Activer/désactiver la coloration TODO* pour la désactiver.

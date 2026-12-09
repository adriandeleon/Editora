---
title: Macros clavier
description: "Enregistrez une suite de modifications et rejouez-la, nommez et enregistrez des macros, et associez-les à des touches."
source: 93c381730e3f
---

Editora enregistre et rejoue des **macros clavier**, à la manière d’Emacs. L’enregistrement capture
fidèlement le flux entremêlé des commandes invoquées et du texte tapé tel quel, et
la lecture reproduit exactement la même suite : la saisie rejouée passe donc par les mêmes
aides de fermeture et d’indentation automatiques que la saisie en direct.

## Enregistrer et rejouer

| Action | Commande | Touche Emacs |
| --- | --- | --- |
| Démarrer l’enregistrement | `macro.startRecording` | `F3` |
| Arrêter l’enregistrement | `macro.stopRecording` | `F4` |
| Démarrer ou arrêter l’enregistrement | `macro.toggleRecording` | (palette) |
| Annuler l’enregistrement | `macro.cancelRecording` | (palette) |
| Rejouer la dernière macro | `macro.replayLast` | `C-x e` |
| Rejouer N fois | `macro.replayLastN` | (palette) |

Les autres jeux de raccourcis associent par défaut un ensemble plus réduit : **Ctrl+Shift+R** démarre ou
arrête un enregistrement dans les raccourcis CUA, et **Ctrl+Shift+Q** rejoue la dernière macro
dans les raccourcis Sublime Text. **Démarrer l'enregistrement**, **Arrêter l'enregistrement** et
**Rejouer la dernière** se trouvent directement dans le menu **Outils** ; **Annuler l'enregistrement**, **Rejouer
la dernière N fois** et les commandes des macros enregistrées sont dans son sous-menu **Macros**. Chaque
commande de macro figure dans la palette de commandes et peut recevoir une touche dans
[Paramètres → Raccourcis clavier](/docs/keymaps).

Pendant l’enregistrement, la barre d’état affiche **● REC** ; cliquez dessus pour arrêter. **Esc** (ou
`C-g` dans les raccourcis Emacs), avec le focus dans le document, annule l’enregistrement
et conserve la macro précédente. Un enregistrement vide laisse lui aussi la
macro précédente en place.

### Ce qui est enregistré

- Les commandes que vous invoquez, par touche, par menu ou par la palette.
- Le texte que vous tapez, y compris la saisie à plusieurs curseurs et le texte venant d’une méthode
  de saisie.
- Les touches qui agissent au lieu de taper : Enter, Tab, Shift+Tab, Backspace, les flèches,
  Escape. Elles sont rejouées par le même chemin que la touche : un Tab rejoué
  développe donc un extrait ou indente exactement comme en direct.
- **Les invites.** Le texte et les touches tapés dans la barre de recherche, une invite superposée ou un
  sélecteur sont enregistrés et rejoués dans cette invite. Enregistrer `C-s`, `foo`,
  Enter, Esc se rejoue comme une recherche de *foo*. Esc dans une invite ferme
  l’invite et est enregistré ; il n’annule pas l’enregistrement.
- Un préfixe numérique : `C-u 5` suivi d’une touche est enregistré tel que tapé.

Les clics de souris ne sont pas enregistrés : déplacez donc le curseur au clavier. Une commande
qui ouvre une boîte de dialogue bloquante ne peut pas être automatisée : ce que vous faites dans la boîte de dialogue n’est
pas enregistré, et une lecture attend à cette étape que vous agissiez. Dans les deux cas, un message apparaît dans
la barre d’état pendant l’enregistrement.

![Shelf.java pendant l’enregistrement d’une macro : un commentaire tout juste tapé en fin de ligne, Enregistrement de la macro… à gauche de la barre d’état et une pastille rouge REC à sa droite](/screenshots/docs/macro-recording.png "Pendant l’enregistrement, la barre d’état affiche REC ; cliquez dessus pour arrêter.")

### Rejouer

Une lecture est **une seule étape d’annulation**, de même qu’une lecture avec un nombre de répétitions : une seule annulation
défait tout ce qu’elle a fait. Donnez un nombre avec **Macro : Rejouer la dernière N fois**
ou avec un argument préfixe (`C-u 50 C-x e`) ; le nombre est plafonné à 10 000.

Une longue lecture s’exécute par tranches pour que la fenêtre reste réactive. La barre d’état
affiche la progression (*Lecture de la macro… 120 sur 500*), et **Esc** l’arrête. Quand
des étapes n’ont pas pu s’exécuter, la barre d’état dit pourquoi : la saisie est ignorée dans un
tampon en lecture seule, et une étape dont la commande n’existe pas est ignorée et nommée.

## Enregistrer et réutiliser

| Action | Commande |
| --- | --- |
| Nommer et enregistrer la dernière macro | `macro.nameAndSave` |
| Exécuter une macro enregistrée | `macro.runSaved` |
| Supprimer une macro enregistrée | `macro.deleteSaved` |

![L’invite Macro : Nommer et enregistrer la dernière au-dessus de l’éditeur, avec le nom mark-reviewed tapé, les boutons Annuler et Enregistrer, et Macro enregistrée (2 étapes) dans la barre d’état](/screenshots/docs/macro-save.png "Nommer et enregistrer la dernière garde l’enregistrement sous un nom que vous pourrez exécuter plus tard.")

Les macros enregistrées sont conservées d’une session à l’autre (dans `macros.json`, dans votre
[dossier de configuration](/docs/configuration)). Chaque macro enregistrée devient sa propre
commande de palette, listée sous la forme **Macro : ‹nom›**, pour que vous puissiez **l’associer à un raccourci** dans
[Paramètres → Raccourcis clavier](/docs/keymaps) comme toute autre commande. Enregistrer sous un nom
déjà pris demande confirmation avant de remplacer la macro, et supprimer une macro enregistrée demande
d’abord confirmation et retire son raccourci.

**Paramètres → Macros** liste vos macros enregistrées : vous pouvez y renommer une macro, modifier
ses étapes, la supprimer ou lui attribuer un raccourci. Les étapes se modifient selon leur sorte : une
étape de commande avec un sélecteur de commandes, une étape de texte sous forme de texte sur plusieurs lignes, et une étape
de touche en appuyant sur la touche. N’importe quelle touche peut être une étape de touche, Tab, Enter et Esc
compris : dans ce champ, Esc est enregistré et ne ferme pas les Paramètres. Une étape peut
être marquée comme tapée dans une invite plutôt que dans le document. **Monter**
et **Descendre** réordonnent l’étape sélectionnée, et **Supprimer l'étape** la supprime.

Vos modifications s’appliquent quand vous cliquez sur **Enregistrer**, passez à une autre macro ou fermez
les Paramètres ; **Rétablir** les abandonne. Deux macros ne peuvent pas partager un nom : la page le
signale pendant la saisie, et la macro garde son ancien nom. **Supprimer la macro** demande d’abord confirmation,
avec Annuler comme réponse par défaut. Dans la ligne **Raccourci**, **Enregistrer** définit le
raccourci de la macro et **Supprimer** le retire.

Une macro peut exécuter une autre macro enregistrée comme l’une de ses étapes. Une macro qui
s’exécuterait elle-même, directement ou par l’intermédiaire d’une autre, s’arrête avec un message.

`macros.json` est un fichier versionné (version 2). Chaque macro y est stockée avec un identifiant
auquel son raccourci fait référence : renommer une macro conserve donc son raccourci. Un fichier
écrit par une version antérieure d’Editora est migré à sa première lecture, et les
raccourcis existants sont conservés.

## Remarques

Les points d’accroche de l’enregistrement sont inertes quand vous n’enregistrez pas : il n’y a donc aucun coût
au repos. Les macros ne font pas partie de la [synchronisation des paramètres](/docs/settings-sync). Leurs
raccourcis sont synchronisés avec vos autres raccourcis, mais sur un ordinateur qui n’a pas
la macro, le raccourci ne fait rien.

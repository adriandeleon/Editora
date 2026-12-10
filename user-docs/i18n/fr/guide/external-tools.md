---
title: Outils externes
description: "Définissez vos propres commandes CLI et exécutez-les sur le fichier ou le tampon actuel, avec des macros, l’envoi sur l’entrée standard et une sortie flexible."
source: 9aa8961caeef
---

Définissez vos propres outils en ligne de commande dans
**Paramètres → Outils externes** et exécutez-les sur le fichier ou le tampon
actuel, à la manière d’IntelliJ. La fonctionnalité est disponible par défaut (la
liste est vide tant que vous n’ajoutez pas d’outil) et désactivée en mode
interface simple.

La page liste vos outils à gauche et les champs de l’outil sélectionné à
droite : **Nom**, **Commande** (avec **Parcourir…**), **Arguments**,
**Répertoire de travail** (avec **Parcourir…** ; vide signifie le répertoire du
fichier), **Entrée standard**, **Sortie**, et un interrupteur **Activé**. Les
changements s’appliquent au fur et à mesure : un champ quand vous appuyez sur
Enter, le quittez ou fermez les Paramètres, et les listes et l’interrupteur
immédiatement. Il n’y a pas de bouton Enregistrer. **Supprimer** demande d’abord
confirmation (Supprimer « nom » ?), avec Annuler par défaut, et retire le raccourci
clavier de l’outil. Renommer un outil garde son raccourci clavier. Un nom qui
donnerait la même commande que celui d’un autre outil est refusé.

![Les Paramètres sur la page Outils externes avec un outil, Prettier : Commande npx, Arguments prettier --write $FilePath$, un répertoire de travail vide, Entrée standard Aucune, Sortie Afficher dans la console et Activé, avec la liste des macros en dessous](/screenshots/docs/settings-external-tools.png "Un outil qui exécute Prettier sur le fichier actuel.")

## Macros

La commande et les arguments d’un outil développent les macros `$Name$` à
partir du fichier actif :

| Macro | Valeur |
| --- | --- |
| `$FilePath$` | Chemin complet du fichier |
| `$FileDir$` | Le répertoire du fichier |
| `$FileName$` | Le nom du fichier |
| `$FileNameWithoutExtension$` | Le nom du fichier sans son extension |
| `$SelectedText$` | La sélection actuelle |
| `$LineNumber$` / `$ColumnNumber$` | Position du curseur |
| `$ProjectFileDir$` | La racine du projet |

## Entrée et sortie

Un outil peut envoyer la **sélection** ou **tout le tampon** sur l’entrée
standard de la commande. Il choisit ensuite quoi faire de la sortie :

- l’afficher dans une fenêtre d’outils **console** en lecture seule,
- **remplacer la sélection**,
- **remplacer tout le tampon** (annulable), ou
- **insérer au curseur**.

Cela couvre à la fois « exécuter une commande et lire la sortie » et les
transformations de texte avec des filtres comme `jq`, `sort` ou `sed`.

**Remplacer la sélection** remplace le texte qui était sélectionné au démarrage
de l’outil, où que le curseur ou la sélection se soient déplacés entre-temps.
Dans un [gros fichier sans annulation](/docs/undo-history#files-without-undo),
le texte du fichier est enregistré dans l’historique local avant que la sortie
d’un outil n’en remplace la moindre partie.

## Exécution

Chaque outil que vous définissez devient sa propre commande de la palette (que
l’on peut affecter à une touche dans
[Paramètres → Raccourcis clavier](/docs/keymaps)). Il existe aussi
**Outils externes : Exécuter…** (`externalTool.run`, un sélecteur) et
**Réexécuter le dernier** (`externalTool.rerunLast`). Les outils s’exécutent
hors du thread de l’interface, un outil qui tourne encore après 2 minutes est
arrêté, et la sortie console apparaît dans la fenêtre d’outils Outils externes
(`tool.externalTools`). Un outil qui écrit dans la console l’ouvre au
lancement, avec un indicateur qui tourne jusqu’à ce que l’outil se termine ; un
outil qui écrit dans l’éditeur fait plutôt tourner l’indicateur de l’en-tête
Outils externes.
Sur un fichier d’un [dossier distant](/docs/remote), un outil s’exécute sur
l’hôte de ce fichier, via la même connexion SSH : `$FilePath$`, `$FileDir$` et
`$ProjectFileDir$` sont les chemins de l’hôte, et un **Répertoire de travail**
que vous définissez est un dossier sur l’hôte. Il faut pour cela que *Exécuter
des commandes sur l’hôte distant* soit activé ; s’il est désactivé, la ligne
d’état le signale et rien ne s’exécute.
Il en va de même pour un projet local dont les outils s’exécutent
[dans un conteneur](/docs/remote#tools-in-a-container) ou
[dans WSL](/docs/remote#tools-in-wsl-windows) : un outil s’y exécute, avec les
chemins de ce conteneur ou de cette distribution, si bien qu’un outil qui ouvre
un programme sur cette machine (`open`, `code`, `explorer.exe`) n’y est pas
trouvé. Tant que vous n’avez pas autorisé ce conteneur ou cette distribution, ou
si l’interrupteur est désactivé, les outils s’exécutent ici.

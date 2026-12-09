---
title: Signets et notes
description: "Signets et notes personnelles attachés au code ou aux dossiers d’un projet, avec une navigation entre fichiers."
source: 02f6fa88ab9d
---

Deux façons d’annoter le code. Les deux sont propres à chaque projet et enregistrées en dehors de vos
fichiers.

## Signets

Placez ou retirez un signet sur une ligne avec `C-c m`, ou depuis le menu contextuel de l’éditeur
(**Ajouter un signet** / **Supprimer le signet**, qui agit sur la ligne où vous avez cliqué). Il affiche un
marqueur dans la gouttière et peut porter une courte note. Le marqueur lui-même sert uniquement à l’affichage. Cliquer
dans la gouttière ne place pas de signet, car la bande des points d’arrêt et le ▶ d’exécution
sont des cibles étroites dans cette même gouttière, et un clic un peu décalé ajouterait un
signet parasite au lieu d’atteindre ce que vous visiez.

![La fenêtre d’outils Signets à côté de Shelf.java : les signets groupés sous le projet actuel puis par fichier, chacun avec le texte et le numéro de sa ligne ; la gouttière de l’éditeur marque la ligne avec un signet](/screenshots/docs/bookmarks.png "La fenêtre d’outils Signets groupe les signets par projet et par fichier.")

Les menus de l’arborescence du projet et de la Carte du projet peuvent ajouter un signet à la première ligne d’un fichier sans
l’ouvrir d’abord, ou attacher un signet directement à un dossier. Les deux affichent
un indicateur de signet compact après le nom du fichier ou du dossier.

| Action | Commande | Touche Emacs |
| --- | --- | --- |
| Placer ou retirer un signet | `bookmarks.toggle` | `C-c m` |
| Suivant / précédent dans le fichier | `bookmarks.next` / `previous` | `C-c ]` / `C-c [` |
| Aller à (entre fichiers) | `bookmarks.jump` | `M-g b` |
| Définir un mnémonique | `bookmarks.setMnemonic` | (palette) |

### Mnémoniques

Un signet peut porter un **caractère unique**, et ce caractère devient un
raccourci qui y mène depuis n’importe où dans le projet. Définissez-en un avec
`bookmarks.setMnemonic` sur la ligne du signet ; une réponse vide l’efface. Dans un
tampon [rétréci](/docs/editing#the-emacs-editing-model), la commande vous demande
d’abord de l’élargir.

Un mnémonique est **unique dans un projet**, donc `3` désigne un seul endroit du
projet et non un endroit par fichier. Ainsi sa combinaison mène toujours à un seul
emplacement. En attribuer un déjà pris le déplace, sans message d’erreur.

Chacun des dix chiffres a sa propre commande, de `bookmarks.gotoMnemonic0` à
`bookmarks.gotoMnemonic9`, si bien que vous pouvez associer chacune à une seule combinaison dans
**Paramètres → Raccourcis clavier** et y aller d’une seule touche, sans invite.
Les lettres fonctionnent aussi comme mnémoniques et sont accessibles depuis le sélecteur de signets ; seuls
les chiffres ont une commande à eux qu’on peut associer à une touche.

Le panneau affiche le mnémonique **en premier sur la ligne**, car c’est la seule partie
d’un signet qui serait sinon invisible.

### La fenêtre Signets

La fenêtre d’outils **Signets** (`M-2`) les liste à travers les fichiers dans un ordre que vous
choisissez : réordonnez un signet ou tout un groupe de fichier avec Alt+Up/Down, la commande Déplacer
du clic droit, ou le glisser-déposer. Elle groupe par projet, en affichant toujours le groupe **Général**
(sans projet) plus le **projet actuel**, avec une bascule **Afficher tous les projets**
(`bookmarks.toggleAllProjects`) pour faire apparaître les signets de tous les autres
projets et y aller. Les actions de ligne sont aussi des commandes, qui agissent sur la ligne
sélectionnée : `bookmarks.moveSelectedUp` / `bookmarks.moveSelectedDown`,
`bookmarks.editSelectedNote`, `bookmarks.deleteSelected` et
`bookmarks.deleteAllInSelectedFile`. Les signets suivent
leur contenu au fil des modifications, et ils sont réancrés sur le texte enregistré de la ligne quand
un fichier change en dehors de l’éditeur, si bien qu’ils survivent aux modifications externes. Ils sont enregistrés dans
`bookmarks.json`.

## Notes personnelles

Les notes personnelles attachent une annotation à un **mot, une ligne, une plage ou un dossier
de projet**, enregistrée *en dehors* du fichier. Elles sont faites pour le code en lecture seule, généré ou
partagé, et pour le contexte de projet qui n’a pas sa place dans un fichier source.
Les notes sont **activées par défaut** ; activez-les ou désactivez-les dans **Paramètres → Espace de travail → Fonctionnalités**
(*Activer les notes personnelles*).

![La fenêtre d’outils Notes personnelles à côté de Shelf.java, listant une note sur la ligne 48, Check the discount rounding before the release ; la ligne annotée est teintée dans l’éditeur et marquée dans la gouttière](/screenshots/docs/notes.png "Une note personnelle sur une ligne : teintée dans l’éditeur, listée dans la fenêtre d’outils Notes personnelles.")

| Action | Commande | Touche Emacs |
| --- | --- | --- |
| Ajouter une note | `notes.add` | `C-c n` |
| Modifier la note au curseur | `notes.editNote` | `C-c e` |
| Résoudre / rouvrir la note | `notes.toggleResolved` | (palette) |
| Suivante / précédente | `notes.next` / `previous` | (palette) |
| Aller à (entre fichiers) | `notes.jump` | `M-g n` |
| Recherche en texte intégral | `notes.search` | (palette) |
| Supprimer la note de la ligne | `notes.delete` | (palette) |
| Exporter les notes en JSON | `notes.export` | (palette) |

Ajoutez-en une depuis le menu contextuel de l’éditeur (*Ajouter une note personnelle* / *Ajouter une note à la
sélection*) ou avec `C-c n`. Un passage annoté reçoit une surbrillance discrète et un marqueur de début
ambré sur lequel vous pouvez **cliquer pour modifier**, et le survoler affiche le corps de la note rendu en
Markdown. Le corps des notes se modifie dans une boîte de dialogue multiligne (Ctrl/Cmd+Enter enregistre)
qui respecte les touches de déplacement du curseur de vos raccourcis clavier.

Vous pouvez aussi ajouter une note sur la première ligne d’un fichier, ou une note directement à un dossier,
depuis le menu de l’arborescence du projet ou de la Carte du projet. Un indicateur après le nom rend les chemins annotés
visibles pendant la navigation. Les notes de dossier apparaissent en infobulles dans l’arborescence du projet ;
activer une entrée de dossier dans la fenêtre Notes personnelles ouvre l’explorateur de projet avec
ce dossier sélectionné.

Les notes suivent leur ancre au fil des modifications et se repositionnent grâce au texte environnant
quand un fichier change en dehors de l’éditeur ; elles ne se marquent comme orphelines que si
l’ancre disparaît. La fenêtre d’outils **Notes personnelles** (`M-5`) les groupe par fichier
avec un filtre et, comme Signets, groupe par projet, Général plus le projet
actuel, avec une bascule **Afficher tous les projets** (`notes.toggleAllProjects`). Ses actions de
ligne agissent aussi sur la note sélectionnée depuis la palette : `notes.editSelected`,
`notes.toggleSelectedResolved`, `notes.deleteSelected` et
`notes.deleteAllInSelectedFile`. Les lignes de fichier et de dossier utilisent des icônes
assorties pour que leurs cibles restent claires. Elles sont enregistrées dans `notes.json`. Une seconde
bascule, **Surligner le texte qui a une note personnelle** (**Paramètres → Éditeur → Affichage**, ou
`view.toggleNoteIndicators`), masque seulement la surbrillance et son marqueur de début
tout en gardant les notes actives. La surbrillance ne couvre que le texte propre à la note sur chaque
rangée d’une ligne coupée par le retour à la ligne, et une note sur une ligne repliée apparaît une fois le repli
ouvert.

Les références au source dans la fenêtre Notes personnelles utilisent le même style de numéro de ligne compact et discret
que Structure et Signets, pour que le texte de la note reste au premier plan.

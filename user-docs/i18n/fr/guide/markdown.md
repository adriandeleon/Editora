---
title: Markdown, Mermaid et aperçu
description: "L’aperçu Markdown en direct, les commandes de mise en forme, les liens wiki, l’analyse lint, les mathématiques LaTeX, Mermaid, et l’export en PDF, HTML, Word ou OpenDocument."
source: f4bb37411445
---

Editora rend le Markdown nativement (sans navigateur intégré) et donne en plus aux fichiers Markdown
un ensemble complet d’aides à l’édition. Les fichiers qui se terminent par `.md`, `.markdown`, `.mdown`,
`.mkd`, `.mkdn`, `.mdwn`, `.mdx`, `.Rmd` et `.qmd` s’ouvrent tous comme Markdown.

Cette page couvre l’[aperçu](#live-preview), l’[édition](#editing),
les [tableaux](#tables), la [mise en forme](#formatting),
l’[autocomplétion et la navigation](#completion-and-navigation),
les [liens, liens wiki et rétroliens](#links-wiki-links-and-backlinks),
l’[analyse lint](#linting-math-and-editing-aids), [Mermaid](#mermaid-diagrams),
l’[export](#export-and-print) et les [paramètres](#settings).

## Aperçu en direct

Les fichiers Markdown ont une vue à 3 modes à la manière d’IntelliJ, depuis une commande flottante en
haut à droite de l’éditeur :

- **Éditeur** : seulement la source.
- **Partagé** (*Éditeur et aperçu*) : la source à gauche, l’aperçu à droite.
- **Aperçu** : seulement la page rendue.

![Un fichier Markdown en mode Partagé : la source à gauche et l’aperçu rendu à droite avec un titre, une liste de tâches, un tableau et un bloc de code, et la commande Éditeur / Partagé / Aperçu en haut à droite](/screenshots/docs/markdown-preview.png "Le mode Partagé : la source à gauche, l’aperçu en direct à droite.")

Un fichier s’ouvre dans la vue où il a été affiché la dernière fois. Un fichier sans vue mémorisée,
et un nouveau tampon Markdown sans titre, s’ouvrent dans la vue par défaut réglée dans
**Paramètres → Markdown** (*Ouvrir les fichiers Markdown dans*, Éditeur par défaut).

En mode Partagé, les deux volets restent sur le même bloc quand vous faites défiler l’un ou l’autre (désactivez
cela avec *Affichage : Basculer la synchronisation du défilement de l’aperçu Markdown*), et le bloc qui
contient le curseur est marqué dans l’aperçu. Passer en Aperçu ouvre la page à
l’endroit où vous étiez en train de modifier. Le zoom et la position du séparateur du mode Partagé sont
mémorisés par fichier.

L’aperçu est construit à partir de CommonMark + GFM et vise à correspondre à GitHub : de vraies
cases à cocher pour les listes de tâches, du code en ligne en pastilles, des titres soulignés, des tableaux et des images
(locales et distantes, y compris les badges SVG ; voir [Images distantes](#remote-images)).
Il se met à jour en direct pendant que vous tapez, suit
le thème actif ou sa propre bascule clair/sombre, et mémorise son mode par fichier.
Une modification ne reconstruit que le bloc qu’elle touche, et un long document est construit
une tranche à la fois.

Au-delà de GFM, il affiche aussi :

- Le **front matter YAML**, sous forme de tableau en haut. *Masquer le front matter dans
  l’aperçu* le laisse de côté, à l’impression aussi.
- Les **alertes GitHub** : `> [!NOTE]`, `[!TIP]`, `[!IMPORTANT]`, `[!WARNING]` et
  `[!CAUTION]` sous forme d’encadrés colorés et titrés.
- Les **notes de bas de page**, numérotées et liées dans les deux sens, y compris les notes en ligne
  (`^[…]`).
- Les **codes courts d’emoji** (`:rocket:`), et le texte `==highlight==`, `^superscript^`,
  `~subscript~` et `++inserted++`. Une seule paire de tildes collée au mot
  qui la précède est un indice (`H~2~O`) ; isolé, `~struck~` est
  barré, tout comme `~~struck~~`.
- Les **listes de définitions** et les **ancres de titre**.
- Les **mathématiques LaTeX** (voir [Mathématiques LaTeX](#latex-math)) et les diagrammes **Mermaid** (voir
  [Diagrammes Mermaid](#mermaid-diagrams)).
- **Un sous-ensemble sûr de HTML** : `<br>`, `<kbd>`, `<sub>` / `<sup>`, `<b>`, `<i>`,
  `<em>`, `<strong>`, `<code>`, `<a>`, `<img>`, `<details>` / `<summary>` et
  `align="center"`.

Les blocs de code affichent leur langage et défilent horizontalement au lieu de revenir à la ligne, tout comme
les tableaux larges. Pointez sur un bloc de code délimité ou indenté et un bouton de copie apparaît
dans son coin supérieur droit, à côté du langage : un clic copie le code
du bloc, et une coche indique que cela a fonctionné. Un bloc ` ```console ` ou ` ```shell-session ` est affiché comme une session
de terminal : l’invite (`$ `, `# `, `user@host:~$ `, `(venv) $ `) est atténuée, la
commande qui la suit est colorée comme du shell, et les lignes qu’elle a affichées restent en texte brut. Une image manquante affiche son texte alternatif, et une image locale qui change
sur le disque est rechargée. Un document vide affiche *Rien à afficher pour l'instant*. La
fenêtre d’outils Structure affiche le plan des titres `#`…`######` du document pour une
navigation rapide.

Un fichier Markdown de plus de 2 millions de caractères qui s’est aussi ouvert en
[mode gros fichier](/docs/troubleshooting#performance) est trop lourd pour que l’aperçu suive chaque
modification : une bande le signale, et son bouton **Actualiser** (`preview.refresh`) le rend
à nouveau. Jusqu’à 2 millions de caractères, l’aperçu reste en direct, même en mode
gros fichier (une image `data:` collée peut rendre une ligne assez longue pour cela).

L’aperçu plafonne les cellules de tableau et l’imbrication des blocs et des éléments en ligne. Le texte imbriqué au-delà de la
limite s’affiche en texte brut. Un tableau qui dépasse le **plafond des tableaux** (un tableau de 2,3 Mo
l’atteint) est signalé dans l’aperçu au lieu de le laisser vide.

### Travailler dans l’aperçu

Zoomez avec la commande `−` / `+` ou Ctrl+molette. En mode Aperçu, **Space** /
**PageDown** et **Backspace** / **PageUp** font défiler la page. Le bouton
clair/sombre de l’aperçu passe de « suit le thème de l’application » à l’autre thème, puis au
thème propre de l’application épinglé, puis revient à « suit le thème ».

Un **lien dans l’aperçu est cliquable** et affiche un curseur en forme de main. Les liens `http`, `https`
et `mailto` s’ouvrent dans le navigateur ou le client de messagerie de votre système ; un lien relatif ou
`file:` s’ouvre dans Editora quand il pointe vers un fichier du projet ou du
dossier du document ; les liens `#heading`, `other.md#heading`, de référence et wiki mènent
à leur cible (voir [Suivre les liens](#following-links)). Tout autre lien est
refusé avec un message d’état. Un clic droit sur un lien ne l’ouvre jamais.

- Les **cases de tâche** peuvent être cliquées pour cocher ou décocher l’élément dans la source.
- **Une image ou un diagramme** s’ouvre agrandi d’un clic, avec **Agrandir** dans le
  menu contextuel, ou avec Enter ou Space quand il a le focus clavier. Esc
  le ferme.
- **Tab** parcourt les liens et les images de la page.
- **Rechercher** cherche dans le texte rendu quand seul l’aperçu est affiché, avec les
  mêmes options de casse, de mot entier et de regex que l’éditeur.
- **Aller à la source** : double-cliquez à côté du texte d’un bloc (ou
  Ctrl/Cmd+double-clic n’importe où dessus), ou choisissez **Aller à la ligne source** dans le
  menu contextuel, et le curseur de l’éditeur arrive sur la ligne d’où vient le bloc.

Tant que seul l’aperçu est affiché, les commandes d’édition sont refusées avec un message d’état
au lieu de modifier la source masquée ; passez en Éditeur ou en Partagé pour modifier.

### Sélectionner et copier

Le texte de l’aperçu se sélectionne comme le texte d’un document : glisser, double-cliquer sur un mot,
triple-cliquer sur un bloc, Shift-clic, Shift+flèches et Tout sélectionner fonctionnent à travers
les paragraphes, titres, listes, tableaux, blocs de code et alertes. Copier place à la fois le texte brut
et le HTML mis en forme dans le presse-papiers, si bien qu’un collage dans un traitement de texte ou un
e-mail garde la mise en forme.

Le menu contextuel propose **Copier** (quand il y a une sélection), **Tout copier**,
**Tout sélectionner**, **Aller à la ligne source**, **Agrandir** (sur une image), **Copier
l'adresse du lien** (sur un lien), **Copier le bloc de code** (sur un bloc de code) et **Copier en
HTML**, puis les exports et **Imprimer…**.

| Action | Commande |
| --- | --- |
| Copier la sélection, ou toute la page rendue en texte enrichi | `preview.copy` |
| Copier la page rendue sous forme de balisage HTML | `preview.copyHtml` |
| Copier tout le texte rendu | `preview.copyAll` |
| Copier le bloc de code ou le lien où commence la sélection | `preview.copyCode` / `preview.copyLink` |
| Afficher en taille réelle l’image ou le diagramme où se trouve la sélection | `preview.enlarge` |
| Placer le curseur de l’éditeur sur la source de la sélection | `preview.goToSource` |

### L’aperçu sur le côté ou dans un onglet

L’aperçu peut aussi vivre dans un onglet à lui :

| Action | Commande |
| --- | --- |
| Ouvrir un onglet d’aperçu dans le groupe d’éditeurs suivant | `view.markdownPreviewToSide` |
| Ouvrir un onglet d’aperçu dans ce groupe d’éditeurs | `view.markdownPreviewTab` |
| Verrouiller l’onglet d’aperçu sur son fichier, ou le laisser suivre à nouveau | `view.toggleMarkdownPreviewLock` |

Un onglet d’aperçu suit le fichier Markdown actif (son en-tête indique *Suit*)
jusqu’à ce que vous le verrouilliez sur le fichier qu’il affiche (*Verrouillé*). *Markdown : Ouvrir l'aperçu sur le
côté* se trouve aussi dans le menu **Affichage**.

### Images distantes

**Charger les images distantes dans l’aperçu** dans Paramètres → Markdown choisit ce qui
arrive aux images venant du web :

- **Toujours** les charge.
- **Demander pour chaque document** (le choix par défaut) ne télécharge rien quand un document
  s’ouvre ; une barre en haut de l’aperçu indique que le document a des images distantes
  et propose **Charger**. Un README d’un dépôt que vous venez de cloner ne peut pas télécharger
  une image de suivi au moment où vous l’affichez en aperçu.
- **Jamais** affiche leur texte alternatif et ne télécharge rien.

*Markdown : Définir le chargement des images distantes…* choisit l’une des trois, et *Affichage : Basculer les
images distantes dans l’aperçu Markdown* bascule entre Toujours et Jamais.

## La barre de format

Sélectionnez du texte dans un fichier Markdown et une petite barre de format apparaît au-dessus de la
sélection avec gras, italique, barré, code en ligne, lien, listes à puces,
numérotées et de tâches, bloc de citation, insertion de tableau, et un sélecteur de niveau de titre.
La barre affiche le niveau de titre actuel et les styles actifs, et ses
infobulles nomment le raccourci de chaque commande quand les raccourcis clavier en ont un. Les mêmes
actions sont des commandes avec les combinaisons de `markdown-mode` d’Emacs :

![Un fichier Markdown avec trois mots sélectionnés et la barre de format au-dessus : gras, italique, barré, code, lien, listes à puces, numérotées et de tâches, bloc de citation, tableau, et un sélecteur de niveau de titre sur Normal](/screenshots/docs/markdown-format-bar.png "Sélectionnez du texte et la barre de format apparaît au-dessus.")

| Action | Commande | Touche Emacs |
| --- | --- | --- |
| Gras / italique / barré / code | `markdown.bold` … | `C-c C-s b` / `i` / `s` / `c` |
| Liste à puces | `markdown.bulletList` | `C-c C-s u` |
| Insérer un lien | `markdown.link` | `C-c C-a l` |
| Promouvoir / rétrograder un titre | `markdown.headingPromote` / `Demote` | `C-c C-h p` / `d` |
| Ouvrir le lien sous le curseur | `markdown.openLink` | `C-c C-o` |
| Reformater le tableau | `markdown.reflowTable` | `C-c C-s t` |

Sans sélection, gras et italique s’appliquent au mot sous le curseur ou le retirent. La continuation des listes et
des citations se fait automatiquement avec Enter. Ctrl/Cmd-clic ouvre un lien.
La barre de format peut être désactivée dans **Paramètres → Markdown → Édition** (ou avec
`markdown.toggleFormatBar`).

Vous pouvez aussi insérer une **table des matières** (`markdown.toc`) et une **liste de tâches**
(`markdown.taskList`, `C-c C-s k`).

## Édition

### Commandes d’édition

Elles se trouvent dans la palette et dans le sous-menu **Markdown** du
menu contextuel de l’éditeur. Les commandes Markdown laissent le curseur où il était au lieu de
sélectionner ce qu’elles ont changé, et avec plusieurs curseurs elles les réduisent à un seul et
le signalent.

| Action | Commande | Touche Emacs |
| --- | --- | --- |
| Basculer une liste numérotée | `markdown.orderedList` | (palette) |
| Basculer un bloc de citation | `markdown.blockquote` | (palette) |
| Envelopper les lignes dans un bloc de code délimité, ou en sortir | `markdown.codeFence` | (palette) |
| Cocher ou décocher les éléments de tâche | `markdown.toggleTaskDone` | (palette) |
| Renuméroter une liste ordonnée dans l’ordre | `markdown.renumberList` | (palette) |
| Insérer un appel de note de bas de page et sa définition | `markdown.insertFootnote` | (palette) |
| Insérer la date du jour (AAAA-MM-JJ) | `markdown.insertDate` | (palette) |
| Insérer une ligne horizontale | `markdown.insertHorizontalRule` | (palette) |
| Choisir une image, la copier dans le dossier des ressources et créer un lien vers elle | `markdown.insertImage` | (palette) |
| Coller du HTML ou des cellules de tableur en Markdown | `markdown.pasteAsMarkdown` | (palette) |

Une commande de titre sur une ligne de liste ou de citation place le titre après le marqueur,
et promouvoir un H1 le laisse en H1.

### Listes, citations et saisie

- **Tab** / **Shift-Tab** indentent et désindentent un élément de liste avec ses
  enfants.
- **Enter** continue une liste ou une citation ; sur un élément imbriqué vide, il remonte d’un
  niveau, et sur la dernière ligne vide d’un tableau, il quitte le tableau.
- Une liste ordonnée est renumérotée après Enter, une ligne déplacée, ou la suppression ou
  le couper-coller d’éléments entiers.
- `*` et `_` se tapent par paires comme les accents graves, et taper `*`, `_` ou `~` sur une
  sélection l’entoure.
- Avec la **Typographie intelligente** activée (Paramètres → Markdown, désactivée par défaut), les guillemets
  droits, les doubles tirets et les trois points deviennent des guillemets typographiques, des tirets et des
  points de suspension pendant que vous tapez du texte.
- Les listes et les blocs de citation se replient comme les autres blocs.

La source elle-même est stylée : les titres setext, les cases de tâche cochées et ouvertes, le
barré, les citations, les marqueurs de liste, les barres verticales des tableaux, les URL nues, le front matter et
le HTML en ligne ont chacun leur propre couleur, et le code délimité est coloré selon son
langage. Les blocs shell peuvent être marqués `sh`, `bash`, `zsh`, `shell` ou
`shellscript`.

### Images et collage

Collez une image depuis le presse-papiers, ou déposez des fichiers image sur un tampon Markdown
enregistré, et le fichier est écrit dans le dossier des ressources du document avec le
lien `![](…)` inséré. Le dossier (`assets` par défaut, relatif au
document) et le nom de fichier (`pasted-image`) se règlent dans **Paramètres → Markdown →
Édition**, qui peut aussi demander le texte alternatif à chaque collage. Sinon, le
texte alternatif est le nom du fichier. Une image déposée depuis le dossier propre au document
reçoit un lien vers son emplacement au lieu d’être copiée.

Quand un document est enregistré, une image collée ou déposée pendant cette session que le
document ne mentionne plus est mise à la corbeille (*Mettre à la corbeille à l’enregistrement les images
collées inutilisées*, activé par défaut).

Un collage ordinaire transforme en Markdown le HTML copié qui contient un tableau, un lien, une liste ou un titre ;
*Markdown : Coller en Markdown* fait de même pour tout HTML et pour les
cellules de tableur, y compris les cellules fusionnées, les tableaux imbriqués et les listes de définitions.
Quand le presse-papiers contient à la fois une image et du texte, le collage insère le texte.
Faire glisser un lien web sur un document insère un lien.

### Nombre de mots et mode machine à écrire

Pour les fichiers Markdown et texte brut, la barre d’état affiche le **nombre de mots** et un
**temps de lecture** estimé (à 200 mots par minute), ou ceux de la sélection quand
il y en a une. Désactivez-le avec *Afficher le nombre de mots dans la barre d’état* dans
**Paramètres → Éditeur → Affichage** (ou `view.toggleStatusBarWordCount`).

Le **mode machine à écrire** (`view.toggleTypewriterMode`, même page de paramètres, désactivé par
défaut) garde la ligne en cours de saisie au milieu de la fenêtre.

## Tableaux

Les actions d’édition Markdown se trouvent dans un seul sous-menu **Markdown** du
menu contextuel de l’éditeur, avec le sous-menu Tableau imbriqué dedans.

Au-delà du reformatage de la barre de format, le sous-menu **Tableau** du clic droit (et la
palette) modifie le tableau sous le curseur : **insérer** un tableau
(`markdown.insertTable`), **ajouter / supprimer** des lignes et des colonnes
(`markdown.tableAddRow` / `tableAddColumn` / `tableDeleteRow` /
`tableDeleteColumn`), et Tab passe d’une cellule à l’autre, Enter ajoutant une ligne. Le
sélecteur de taille de *Tableau : Insérer…* s’ouvre au curseur et fonctionne au clavier.
Les éléments qui ont besoin d’un tableau sont désactivés quand le curseur n’est pas dans un tableau, et une commande de
tableau qui ne peut pas s’appliquer explique pourquoi.

![L’invite Insérer un tableau au-dessus d’un fichier Markdown, qui demande une taille en lignes x colonnes, avec 3x3 saisi, et les boutons Annuler et OK](/screenshots/docs/markdown-insert-table.png "Tableau : Insérer… demande la taille et construit le tableau au curseur.")

| Action | Commande | Touche Emacs |
| --- | --- | --- |
| Insérer une ligne au-dessus | `markdown.tableAddRowAbove` | (palette) |
| Insérer une colonne à gauche | `markdown.tableAddColumnLeft` | (palette) |
| Déplacer la ligne vers le haut / le bas | `markdown.tableMoveRowUp` / `tableMoveRowDown` | (palette) |
| Déplacer la colonne à gauche / à droite | `markdown.tableMoveColumnLeft` / `tableMoveColumnRight` | (palette) |
| Trier les lignes selon la colonne du curseur | `markdown.tableSortAscending` / `tableSortDescending` | (palette) |
| Aligner la colonne | `markdown.tableAlignLeft` / `tableAlignCenter` / `tableAlignRight` | (palette) |
| Supprimer tout le tableau | `markdown.tableDelete` | (palette) |

Le tri compare les nombres par valeur. Les touches de tableau laissent les blocs de code intacts, fonctionnent dans
les tableaux à l’intérieur d’un bloc de citation, et alignent les colonnes de texte CJK.

Les tableaux fonctionnent avec le CSV et les tableurs :

- Convertir **vers et depuis le CSV** (`markdown.tableToCsv` / `markdown.tableFromCsv`,
  séparateur détecté automatiquement, guillemets selon la RFC 4180).
- Exporter le tableau vers un fichier **CSV**, **Excel (`.xlsx`)** ou **ODF (`.ods`)**
  (`markdown.tableExportCsv` / `tableExportExcel` / `tableExportOds`).

Voir [CSV & TSV](/docs/csv) pour modifier directement les fichiers de données.

## Mise en forme

*Markdown : Mettre en forme le document* (`markdown.formatDocument`) donne au document une forme
cohérente sans changer ce qu’il dit : marqueurs et numérotation des listes,
style de l’emphase et du gras, titres ATX, style des lignes horizontales, lignes vides autour des blocs,
tableaux alignés, et aucun espace en fin de ligne. Le code, le front matter et le HTML restent
exactement tels qu’écrits, et mettre en forme un document déjà mis en forme ne change rien.
*Markdown : Mettre en forme la sélection* (`markdown.formatSelection`) fait de même pour les
lignes sélectionnées, ou la ligne du curseur.

*Markdown : Ajouter/mettre à jour les numéros de titre* (`markdown.numberHeadings`) écrit
des numéros de section (1., 1.1., …) dans les titres ou les renumérote ; un titre de premier niveau
unique est le titre du document et reste sans numéro. *Markdown : Supprimer les numéros de titre*
(`markdown.removeHeadingNumbers`) les retire.

*Markdown : Insérer/mettre à jour la table des matières* (`markdown.toc`) insère une table des
matières au curseur, ou régénère le bloc `<!-- toc -->` existant. Ses
liens peuvent être suivis comme les autres. Paramètres → Markdown → Édition choisit les
niveaux de titre qu’elle liste, si elle omet le titre du document, si elle est
numérotée, et si elle est mise à jour à chaque enregistrement.

## Autocomplétion et navigation

L’autocomplétion dans le Markdown propose, en plus des mots du dictionnaire :

- Des **chemins relatifs** après `](`.
- Des **ancres de titre** après `#`, pour ce document ou pour un autre fichier
  (`guide.md#`).
- Des **libellés de référence** après `[text][`.
- Des **notes wiki** après `[[`, et leurs titres après `[[note#`.
- Des **emoji** après `:`.
- Des **langages** après une ouverture de bloc de code, et des **mots-clés Mermaid** dans un
  bloc Mermaid.

Les liens de la fenêtre de documentation de l’autocomplétion peuvent être suivis.

Le fil d’Ariane du fichier affiche le chemin des titres au curseur, et *Projet : Aller à un
titre Markdown…* (`project.gotoMarkdownHeading`) cherche dans les titres de tous les
fichiers Markdown du projet et va à celui que vous choisissez.

## Liens, liens wiki et rétroliens

### Suivre les liens

*Markdown : Ouvrir le lien* (`markdown.openLink`, `C-c C-o`), Ctrl/Cmd-clic dans la
source, et un clic dans l’aperçu suivent :

- Les liens web et de messagerie, dans le navigateur ou le client de messagerie.
- Les liens de fichier relatifs, dans Editora.
- Les liens `#heading` dans le document, les liens `other.md#heading` vers un autre
  fichier, et les liens de référence (`[text][label]`).
- Les liens wiki (ci-dessous).

Le saut est enregistré, si bien que *Aller : Précédent* revient au lien. Les destinations de lien avec des
parenthèses ou écrites sous la forme `<…>` sont lues correctement.

| Action | Commande | Touche Emacs |
| --- | --- | --- |
| Modifier le texte et l’adresse du lien, ou faire de la sélection un lien | `markdown.editLink` | (palette) |
| Remplacer le lien par son texte | `markdown.removeLink` | (palette) |
| Transformer un lien en ligne en lien de référence | `markdown.linkToReference` | (palette) |
| Transformer un lien de référence en lien en ligne | `markdown.linkToInline` | (palette) |
| Transformer un lien wiki en lien Markdown, et inversement | `markdown.convertWikiLink` | (palette) |

### Liens wiki

`[[note]]`, `[[note|label]]`, `[[note#heading]]` et `![[image.png]]` sont des liens,
dans l’aperçu et dans chaque export. Un nom trouve :

1. S’il contient un dossier (`[[guides/setup]]`), ce chemin, relatif au
   dossier du document ou sinon à la racine du projet.
2. Sinon, le fichier de ce nom à côté du document, ou sinon le seul fichier de
   ce nom dans le projet. Deux candidats rendent le lien ambigu, et il
   ne mène nulle part.

Les noms ignorent la casse, et l’extension d’un fichier Markdown est facultative. Les liens wiki peuvent
être suivis depuis la source et l’aperçu, se complètent après `[[`, sont réécrits
quand une note est renommée, et sont vérifiés par le lint (`LINK003`). Désactivez-les avec
**Liens wiki** dans Paramètres → Markdown (ou *Affichage : Basculer les liens wiki Markdown*).

### Rétroliens

La fenêtre d’outils **Rétroliens** (`markdown.showBacklinks`, ou *Fenêtre d’outils :
Rétroliens*) liste chaque lien des fichiers Markdown du projet qui pointe vers le
fichier actif, groupé par fichier.

![ideas.md ouvert avec la fenêtre d’outils Rétroliens en dessous : 6 liens vers ce fichier, groupés sous archive/old-plan.md et index.md, chacun avec son numéro de ligne et le texte du lien](/screenshots/docs/markdown-backlinks.png "La fenêtre Rétroliens liste chaque note qui pointe vers celle qui est ouverte.")

### Quand un fichier est renommé ou déplacé

Renommer ou déplacer un fichier du projet propose de mettre à jour les liens Markdown qui
pointent vers lui, ainsi que les liens relatifs propres à un document déplacé. Les liens en ligne et de référence,
les chemins HTML `src` / `href` et les liens wiki sont tous réécrits. *Mettre à jour les liens
quand un fichier est renommé ou déplacé* dans Paramètres → Markdown choisit **Demander à chaque fois**
(le choix par défaut), **Toujours** ou **Jamais**.

Editora tient un index des liens du projet tant qu’il est ouvert, si bien que la mise à jour
ne relit pas chaque fichier. Un fichier qui n’est pas ouvert reçoit une entrée d’historique local
(*Avant une mise à jour des liens*) avant d’être modifié, et un fichier ouvert dans une autre fenêtre est modifié via cette
fenêtre, en une seule étape d’annulation.

## Analyse lint, mathématiques et aides à l’édition

- **Analyse (lint)** : une large partie des règles de markdownlint plus trois règles propres
  à Editora s’affichent sous forme de soulignements ondulés dans le texte avec des messages au survol, de **bandes sur la barre de défilement et
  la minicarte**, d’un nombre de problèmes dans la barre d’état, et d’une fenêtre d’outils **Markdown Lint**.
  La **correction automatique** (`markdownLint.fix`) corrige les problèmes
  sûrs et mécaniques en une seule modification annulable et indique combien elle en a corrigé et combien demandent une
  modification à la main. Désactivez des règles une par une dans *Paramètres → Markdown →
  Analyse (lint)* ou avec
  `markdownLint.toggleRule`, utilisez des commentaires en ligne `<!-- markdownlint-disable -->`,
  ou une configuration markdownlint du projet. Activé par défaut ; basculez avec *Affichage : Activer/désactiver
  Markdown Lint*.
- **Mathématiques LaTeX** : voir [Mathématiques LaTeX](#latex-math) ci-dessous.
- **Collage et glisser-déposer d’images** : voir [Images et collage](#images-and-pasting).
- **Collage de lien intelligent** : collez une URL sur une sélection pour l’envelopper en
  `[selection](url)`.
- **Édition des tableaux** : **Tab** / **Shift-Tab** passent d’une cellule à l’autre d’un tableau à barres verticales, et
  **Enter** sur la dernière ligne ajoute une ligne, en reformatant au fur et à mesure.

![lint.md avec des soulignements ondulés sous ses problèmes volontaires et la fenêtre d’outils Markdown Lint en dessous : lint.md 18 problèmes, puis des lignes comme Ln 1:1 MD041 First line in a file should be a top-level heading et Ln 6:1 MD001 Heading levels should increment by one level at a time ; la barre d’état compte 18 problèmes de lint](/screenshots/docs/markdown-lint.png "Les problèmes de lint en soulignements ondulés, un compteur dans la barre d’état, et la fenêtre Markdown Lint avec la règle derrière chacun.")

### Règles de lint

| Règle | Vérifie | Règle | Vérifie |
| --- | --- | --- | --- |
| MD001 | Les niveaux de titre augmentent d’un à la fois | MD031 | Code délimité entouré de lignes vides |
| MD003 | Style des titres | MD032 | Listes entourées de lignes vides ✎ |
| MD004 | Style des marqueurs de liste non ordonnée ✎ | MD033 | Pas de HTML en ligne (désactivée) |
| MD005 | Indentation cohérente des éléments de liste | MD034 | Pas d’URL ni d’adresse e-mail nues |
| MD007 | Indentation des listes non ordonnées imbriquées | MD035 | Style des lignes horizontales ✎ |
| MD009 | Espaces en fin de ligne ✎ | MD036 | Pas d’emphase utilisée comme titre |
| MD010 | Tabulations dures ✎ | MD037 | Pas d’espaces à l’intérieur des marqueurs d’emphase ✎ |
| MD011 | Pas de syntaxe de lien inversée ✎ | MD038 | Pas d’espaces à l’intérieur du code en ligne ✎ |
| MD012 | Plusieurs lignes vides consécutives ✎ | MD039 | Pas d’espaces à l’intérieur du texte de lien ✎ |
| MD013 | Longueur de ligne (désactivée) | MD040 | Le code délimité doit indiquer un langage |
| MD018 | Pas d’espace après le marqueur de titre ✎ | MD041 | La première ligne doit être un titre de premier niveau |
| MD019 | Plusieurs espaces après le marqueur de titre ✎ | MD042 | Pas de liens vides |
| MD022 | Titres entourés de lignes vides | MD045 | Les images ont un texte alternatif |
| MD023 | Les titres commencent en début de ligne ✎ | MD046 | Style des blocs de code |
| MD024 | Pas de titres en double (entre titres frères) | MD047 | Le fichier doit se terminer par un seul saut de ligne ✎ |
| MD025 | Un seul titre de premier niveau | MD048 | Style des délimiteurs de code |
| MD026 | Pas de ponctuation finale dans un titre ✎ | MD049 | Style de l’emphase ✎ |
| MD029 | Numérotation des listes ordonnées | MD050 | Style du gras ✎ |
| MD030 | Espaces après les marqueurs de liste | MD051 | Les fragments de lien correspondent à un titre |
| LINK001 | Le fichier d’un lien ou d’une image relatifs existe | MD052 | Les liens de référence ont une définition |
| LINK002 | Le titre visé par un lien existe dans l’autre fichier | MD053 | Les définitions de référence sont utilisées ✎ |
| LINK003 | Un lien wiki mène à une note | MD055 | Style des barres verticales de tableau |
| | | MD056 | Nombre de colonnes du tableau |
| | | MD058 | Tableaux entourés de lignes vides ✎ |

✎ marque les règles que la correction automatique peut corriger. MD013 et MD033 sont désactivées tant que vous ne les
activez pas. Les règles `LINK` sont propres à Editora. Un `title:` de front matter compte comme le
titre de premier niveau du document, comme dans markdownlint. Le lint, et chaque correction, laissent
le code (délimité, indenté, ou imbriqué dans des listes et des citations), les blocs et commentaires HTML,
et le front matter YAML ou TOML exactement tels qu’écrits.

Chaque règle a une **gravité** (Avertissement par défaut, ou Erreur ou Indication), réglée à côté
d’elle dans Paramètres → Markdown → Analyse (lint) ou avec **Markdown Lint : Définir la gravité d'une
règle…** (`markdownLint.setRuleSeverity`). **Corriger les problèmes de lint à l’enregistrement** applique les corrections
sûres chaque fois qu’un fichier Markdown est enregistré.

### Agir sur un problème

| Action | Commande | Touche Emacs |
| --- | --- | --- |
| Aller au problème suivant / précédent | `markdownLint.next` / `markdownLint.previous` | (palette) |
| Corriger le problème au curseur | `markdownLint.fixAtCaret` | (palette) |
| Corriger les problèmes des lignes sélectionnées | `markdownLint.fixSelection` | (palette) |
| Désactiver la règle pour cette ligne (un commentaire `disable-next-line`) | `markdownLint.disableLine` | (palette) |
| Désactiver la règle pour ce fichier (un commentaire `disable-file`) | `markdownLint.disableFile` | (palette) |
| Désactiver la règle dans la configuration markdownlint du projet | `markdownLint.disableProject` | (palette) |
| Désactiver la règle dans les Paramètres | `markdownLint.disableRule` | (palette) |
| Ouvrir la documentation markdownlint de la règle | `markdownLint.ruleHelp` | (palette) |
| Analyser tous les fichiers Markdown du projet | `markdownLint.lintProject` | (palette) |
| Analyser à nouveau le fichier actif | `markdownLint.refresh` | (palette) |

Les mêmes actions se trouvent dans le menu contextuel de l’éditeur sur un problème et dans la
fenêtre d’outils **Markdown Lint** (`tool.markdownLint`), qui suit l’onglet actif,
affiche le nom du fichier, a un bouton **Corriger les problèmes**, et propose **Copier** dans le
menu de chaque ligne. **Les plus graves d'abord** (`markdownLint.toggleBySeverity`) liste les erreurs
avant les avertissements et les indications. Les commandes `Markdown Lint: … Selected Issue`
(Corriger, Copier, Désactiver pour sa ligne, son fichier ou le projet, Ouvrir la documentation de la règle) agissent
sur la ligne sélectionnée là. *Analyser le projet* liste ses résultats groupés par fichier. *Désactiver pour ce
projet* propose de créer une configuration quand le projet n’en a pas, et modifie aussi bien les configurations JSON,
YAML que `.markdownlint-cli2`. Quand la minicarte est affichée, la
bande de la barre de défilement s’efface, puisque la minicarte porte les mêmes marques.

### Configuration du projet

Le `.markdownlint.jsonc`, `.markdownlint.json`, `.markdownlint.yaml`,
`.markdownlint.yml`, `.markdownlint-cli2.jsonc` ou `.markdownlint-cli2.yaml` le plus proche,
cherché jusqu’à la racine du projet ou de Git, est lu comme markdownlint le lit :
commentaires, YAML, alias et étiquettes de règles, `extends`, et les options des règles
qu’Editora implémente. Une règle que le projet active l’emporte sur le « désactivé » global,
et la carte Analyse (lint) des Paramètres indique quand une configuration de projet change la liste
des règles. Les fichiers ouverts sont analysés à nouveau quand un fichier de configuration change ; hors d’un projet, le
changement est remarqué quand la fenêtre reprend le focus.

Les commentaires en ligne `markdownlint-disable`, `enable`, `disable-line`,
`disable-next-line`, `disable-file`, `enable-file`, `capture`, `restore` et
`configure-file` sont respectés, et nomment une règle par son code ou son alias.

### Mathématiques LaTeX

Les mathématiques en ligne `$…$` et en bloc `$$…$$` sont rendues dans l’aperçu (et dans chaque export)
via JLaTeXMath, avec les règles de délimiteurs de GitHub, si bien que les montants en dollars dans le texte et
les variables shell comme `$HOME/bin:$PATH` restent intacts. Les blocs ```` ```math ````
et les délimiteurs `\(…\)` / `\[…\]` fonctionnent aussi, un bloc d’affichage peut s’étendre sur
plusieurs lignes, et les mathématiques à l’intérieur du code ne sont jamais prises pour une formule. Les formules sont
dessinées pour le thème clair ou sombre propre à l’aperçu. **Activé par défaut** ; basculez-le dans
**Paramètres → Markdown → Aperçu et PDF** (*Rendre les mathématiques LaTeX ($…$, $$…$$)*) ou avec *Affichage :
Activer/désactiver le rendu mathématique* (`view.toggleMath`).

## Diagrammes Mermaid

Mermaid s’affiche dans le texte. Un bloc délimité ` ```mermaid ` dans le Markdown devient un
diagramme dans l’aperçu, et les fichiers `.mmd` autonomes ont le même aperçu à 3 modes.
Dans un bloc Mermaid, l’autocomplétion propose les mots-clés Mermaid, et les diagrammes sont
dessinés pour le thème clair ou sombre propre à l’aperçu.

![Un fichier d’organigramme Mermaid en mode Partagé : la source à gauche et l’organigramme rendu à droite, avec un nœud de décision qui se divise en yes et no](/screenshots/features/mermaid.png "Un organigramme Mermaid rendu dans l’aperçu.")

Mermaid est **activé par défaut** et s’active de lui-même à la détection : il reste inerte tant que
la commande `mmdc` (mermaid-cli) n’est pas trouvée. Installez-la avec
`npm i -g @mermaid-js/mermaid-cli` (il faut Node.js) ou avec le bouton
**Installer…** dans **Paramètres → Mermaid** (`install.mermaidSupport`). La
même page contient la bascule et les deux chemins d’outils : un chemin `mmdc` vide résout
`mmdc` sur votre `PATH`, et un chemin `maid` vide (l’outil de lint facultatif) l’exécute
en tant que `npx -y @probelabs/maid`. Installez maid avec `npm i -g @probelabs/maid`.
Avec cette valeur par défaut, Editora trouve maid par ses fichiers et n’exécute jamais `npx` pour le demander,
car `npx` téléchargerait un paquet manquant. Il cherche une installation globale
(à côté du Node.js réglé dans les Paramètres, du `node` de votre `PATH`, ou de votre préfixe
npm), un `maid` sur votre `PATH` qui est bien ce paquet, et le cache propre à `npx`.
Un chemin `maid` que vous indiquez vous-même est exécuté pour le vérifier. Sous chaque chemin, une ligne **Détecté**
indique si l’outil est présent, par exemple
*mmdc : trouvé (/usr/local/bin/mmdc)* ou
*maid : trouvé (0.0.29 · /usr/local/lib/node_modules/@probelabs/maid)*. Sans
maid, les fichiers Mermaid ne sont pas analysés ; les diagrammes s’affichent quand même. Editora garde cette
réponse jusqu’à ce qu’un chemin change ; après avoir installé un outil dans un terminal, appuyez donc sur
**Vérifier à nouveau**.

`mmdc` pilote un Chrome sans interface. Si le rendu échoue avec *"Could not find
Chrome"*, installez-le une fois avec
`npx puppeteer browsers install chrome-headless-shell` ; l’installateur intégré
le fait pour vous.

Le rendu utilise `mmdc` et est mis en cache par diagramme ; les fichiers `.mmd` ont une analyse lint en direct
qui souligne les erreurs avec des messages précis de ligne et de colonne. Exportez un diagramme
en SVG, PNG ou PDF avec `mermaid.export`.

## Aperçu en direct HTML

L’aperçu en direct des fichiers HTML, qui ouvre une page dans votre navigateur et la recharge
pendant que vous modifiez, est décrit à la page [Aperçu en direct HTML](/docs/html-live-preview).

## Export et impression

Exportez du code en PDF avec coloration syntaxique, ou l’aperçu Markdown / Mermaid en
PDF richement mis en forme avec les titres, les listes, les tableaux, les blocs de code et les images en
texte vectoriel natif. Dans la palette, ce sont *Fichier : Exporter en PDF…* pour le
texte source et *Fichier : Exporter l’aperçu en PDF…* pour le document mis en forme, avec
*Fichier : Imprimer…* et *Fichier : Imprimer l’aperçu…* à côté. Vous pouvez aussi
exporter l’aperçu d’un fichier Markdown vers un **fichier `.html` autonome** avec *Fichier :
Exporter l’aperçu en HTML…*, qui ouvre le résultat dans un nouvel onglet, ou vers **MS Word
(`.docx`)** et **OpenDocument Texte (`.odt`)** avec *Fichier : Exporter l’aperçu en
Word (.docx)…* et *Fichier : Exporter l’aperçu en OpenDocument (.odt)…*. Toutes ces commandes
sont dans le menu **Fichier ▸ Exporter**. Les titres, les styles, les listes, les tableaux, le code, les mathématiques,
les diagrammes Mermaid et les images sont tous conservés. Ou imprimez l’un ou l’autre, avec d’abord un
aperçu page par page (ce que vous voyez en aperçu est ce qui s’imprime). Les PDF et les impressions
ont toujours un thème clair, et toute la sortie est générée hors du thread de l’interface.

Le titre du document, dans la page HTML et les fichiers Word et OpenDocument, est
le `title:` du front matter, sinon le premier titre, sinon le nom du fichier. Les alertes
sont colorées et titrées et les listes de définitions indentées en PDF, Word et
OpenDocument de la même façon, et un lien wiki est écrit comme un lien.

**La page HTML exportée** est autonome : elle contient sa feuille de style, intègre
les images locales du document (*Intégrer les images locales dans le HTML exporté* ; les images
du web restent des liens), colore les blocs de code (*Colorer le code dans le HTML exporté*),
dessine les mathématiques en images et les diagrammes Mermaid quand la CLI Mermaid est disponible, et
donne une ancre à chaque titre. Elle suit la préférence claire ou sombre du lecteur,
coloration du code comprise, et interdit les scripts. Les deux paramètres sont dans
**Paramètres → Markdown → Export HTML** et sont activés par défaut.

Les **documents Word** ont de vrais styles de titre, des listes numérotées et à puces, l’alignement
des tableaux, des images dans le texte, des liens `#heading` qui fonctionnent et un titre de document.
Les fichiers **OpenDocument** ont aussi l’alignement des tableaux. Dans les deux, un saut de ligne simple est
écrit comme un espace, si bien que les paragraphes se recomposent.

Un PDF ou une impression Markdown contient :

- Des **tableaux** avec le gras, le code et les liens conservés dans les cellules, l’alignement de leurs
  colonnes, des colonnes dimensionnées selon leur contenu, et la ligne d’en-tête répétée sur
  chaque page.
- Des **listes de tâches** avec leurs cases à cocher, et le `~~strikethrough~~` barré.
- Le **surlignage**, l’**exposant** et l’**indice**, et les **emoji**, dessinés avec une
  police d’emoji monochrome fournie (Noto Emoji).
- Le **code délimité** dans une police à chasse fixe, coloré selon son langage, avec
  chaque ligne imprimée quelle que soit la longueur du bloc.
- Les **images**, y compris les badges au sein d’une ligne de texte, plus les mathématiques et les diagrammes
  Mermaid à la taille du texte environnant plutôt qu’agrandis à la taille d’une page.
  Une image qui ne peut pas être chargée imprime son texte alternatif.
- Dans le PDF, des **liens cliquables** (web, messagerie, et liens `#heading` dans le
  document), des **signets** construits à partir des titres, ainsi qu’un titre, un créateur et une
  date. Sur papier, un lien affiche son adresse.

Commandes : `editor.exportPdf`, `preview.exportPdf`, `preview.exportHtml`,
`preview.exportDocx`, `preview.exportOdt`, `editor.print`, `preview.print`. Les numéros
de ligne, la coloration syntaxique, le pied de page, ainsi que le format, l’orientation et les marges des pages PDF
se trouvent dans **Paramètres → Éditeur → Exportation et impression**. L’aperçu
avant impression, la boîte de dialogue d’enregistrement et ce à quoi s’applique chaque paramètre sont décrits dans
[Impression et export PDF](/docs/print-pdf).

### Documents longs

Le Markdown imprimé remplit chaque page. Une longue liste, citation, un long bloc de code, tableau ou
paragraphe commence sur la page en cours et continue sur la suivante au lieu de
sauter à une nouvelle page, et un titre reste avec le texte qui le suit.
Le long code en ligne revient à la ligne au lieu de dépasser de la page. Un tableau se coupe entre
les lignes et répète son en-tête.

Le texte reste vectoriel au lieu d’être découpé en image, il est donc net sur
papier. Les longs passages sont coupés aux espaces et aucun mot n’est coupé.

Un document qui est surtout une très longue liste s’imprime donc sur autant de pages
que son texte en demande, en taille réelle. Rien n’est réduit pour tenir, sauf un bloc unique,
comme une image surdimensionnée, qui ne peut pas être coupé.

## Paramètres

**Paramètres → Markdown** a quatre cartes. Chaque paramètre est aussi une commande de la palette.

| Paramètre | Par défaut | Commande |
| --- | --- | --- |
| **Édition** | | |
| Afficher la barre de format sur la sélection | Activé | `markdown.toggleFormatBar` |
| Dossier des images collées | assets | `markdown.setAssetsFolder` |
| Nom de fichier des images collées | pasted-image | `markdown.setImageName` |
| Demander le texte alternatif quand une image est collée | Désactivé | `view.toggleMarkdownImageAltPrompt` |
| Mettre à la corbeille à l’enregistrement les images collées inutilisées | Activé | `view.toggleMarkdownTrashUnusedImages` |
| Niveaux de la table des matières | 1–6 | *Markdown : Définir le niveau supérieur de la table des matières…* / *Définir le niveau le plus profond de la table des matières…* |
| Omettre le titre du document dans la table des matières | Désactivé | `view.toggleMarkdownTocSkipTitle` |
| Numéroter la table des matières | Désactivé | `view.toggleMarkdownTocOrdered` |
| Mettre à jour la table des matières à l’enregistrement | Désactivé | `view.toggleMarkdownTocOnSave` |
| Typographie intelligente | Désactivé | `view.toggleMarkdownSmartTypography` |
| Liens wiki | Activé | `view.toggleMarkdownWikiLinks` |
| Mettre à jour les liens quand un fichier est renommé ou déplacé | Demander à chaque fois | `markdown.setUpdateLinksOnRename` |
| **Aperçu et PDF** | | |
| Ouvrir les fichiers Markdown dans | Éditeur | `markdown.setDefaultViewMode` |
| Taille de police de l’aperçu (pixels ; 0 est la taille intégrée) | 0 | `markdown.setPreviewFontSize` |
| Largeur du texte de l’aperçu (pixels ; 0 est la largeur intégrée) | 0 | `markdown.setPreviewWidth` |
| Faire défiler l’éditeur et l’aperçu ensemble | Activé | `view.toggleMarkdownScrollSync` |
| Masquer le front matter dans l’aperçu | Désactivé | `view.toggleMarkdownFrontMatter` |
| Thème de l’aperçu (Suit le thème de l'application / Clair / Sombre) | Suit le thème de l'application | `view.toggleMarkdownPreviewTheme` |
| Charger les images distantes dans l’aperçu | Demander pour chaque document | `markdown.setRemoteImagePolicy` |
| Rendre les mathématiques LaTeX ($…$, $$…$$) | Activé | `view.toggleMath` |
| **Export HTML** | | |
| Intégrer les images locales dans le HTML exporté | Activé | `view.toggleHtmlExportEmbedImages` |
| Colorer le code dans le HTML exporté | Activé | `view.toggleHtmlExportHighlightCode` |
| **Analyse (lint)** | | |
| Analyser les fichiers Markdown | Activé | `view.toggleMarkdownLint` |
| Corriger les problèmes de lint à l’enregistrement | Désactivé | `view.toggleMarkdownLintFixOnSave` |
| Chaque règle : activée ou désactivée, et sa gravité | Voir [Règles de lint](#lint-rules) | `markdownLint.toggleRule` |

Le nom de fichier des images collées se donne sans extension et peut utiliser `{name}`
(le nom du document), `{date}` et `{time}` ; un numéro est ajouté quand le nom est
déjà pris. **Paramètres → Éditeur → Affichage** contient *Afficher le nombre de mots dans la barre
d’état* (activé) et *Mode machine à écrire* (désactivé), qui s’appliquent aussi au Markdown.

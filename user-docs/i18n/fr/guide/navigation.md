---
title: Navigation et recherche
description: "Les sélecteurs de saut, le chercheur de fichiers, le sélecteur d’onglets, la recherche dans le fichier, la recherche dans tout le projet et AceJump."
source: 5e3acdff0514
---

Cette page décrit les sélecteurs à correspondance approximative et les commandes de recherche qui vous mènent partout
sans la souris.

Pour vous déplacer dans le *code* en particulier (symboles, définitions, portée où vous
vous trouvez), voir [Navigation dans le code](/docs/code-navigation).

## Palette de commandes

La **palette de commandes** (`palette.show`) liste toutes les commandes par leur nom. Tapez quelques
lettres (la correspondance est approximative, voir [Fonctionnement de la correspondance](/docs/navigation#how-matching-works)),
appuyez sur Enter, et la commande s’exécute.

| Raccourcis clavier | Combinaison |
| --- | --- |
| Emacs | `M-x` |
| CUA, Sublime, VS Code | `Ctrl`/`Cmd`+`Shift`+`P` (VS Code aussi `F1`) |
| IntelliJ | `Ctrl`/`Cmd`+`Shift`+`A` |

Chaque ligne affiche le raccourci actuel de la commande, et la
description de la ligne en surbrillance apparaît sous la liste. La **touche docs** ouvre la
documentation de cette commande dans votre navigateur : `C-h` dans les raccourcis Emacs, et `F1` ou
`Shift+F1` dans les styles de raccourcis qui utilisent déjà `Ctrl+H` ou `F1` pour autre chose.
La ligne d’aide en bas nomme la touche qui s’applique.

Une commande se trouve aussi par le premier mot de son identifiant quand son titre ne le
contient pas : ainsi « markdown table » trouve les commandes *Tableau : …* de Markdown. Ces
correspondances se classent sous toutes les correspondances sur un titre.

Une commande qui ne peut pas s’exécuter pour l’instant reste listée et grisée, avec une explication
de ce qui la rendrait disponible, plutôt que de disparaître.

Un lecteur d’écran annonce la ligne sélectionnée à mesure que les flèches la déplacent, avec
le titre et les touches de la commande, et la raison quand la commande ne peut pas s’exécuter. Les autres
sélecteurs annoncent leur ligne sélectionnée de la même façon.

La palette donne aussi accès à chaque paramètre. La plupart des pages de Paramètres ont une commande qui
liste les paramètres de la page avec leurs valeurs et modifie celui que vous choisissez, comme
**Terminal : Modifier un paramètre…** ou **Débogage : Modifier un paramètre…** ; voir
[La fenêtre Paramètres](/docs/configuration#the-settings-window).

![La palette de commandes sur un fichier Java après avoir tapé fold : Affichage : Replier, Tout replier, Basculer le repli et Replier le niveau 1 à 5, chacune avec sa combinaison, la description de la ligne en surbrillance en dessous et une ligne d’aide qui nomme les touches](/screenshots/docs/command-palette.png "La palette après avoir tapé fold : chaque commande correspondante, sa touche, et ce que fait celle en surbrillance.")

## Rechercher partout

**Rechercher partout** (`search.everywhere`) est un seul sélecteur pour les **commandes, les
fichiers du projet et les symboles**, si bien que vous pouvez taper le *nom* de la chose au lieu de
décider d’abord dans lequel des cinq sélecteurs d’Editora, chacun derrière sa propre combinaison, elle
se trouve.

![Rechercher partout ouvert sur un fichier Java avec la requête theme, listant les fichiers du projet correspondants puis les symboles correspondants, chacun avec son chemin](/screenshots/features/search-everywhere.png "Rechercher partout : fichiers et symboles depuis une seule requête.")

Avec un serveur de langage Java en cours d’exécution, les symboles incluent les classes du JDK et de vos
dépendances (`List`, `Assertions`), listées après celles du projet et
ouvertes comme source de bibliothèque en lecture seule.

Un préfixe en tête limite la recherche à une seule source quand vous savez déjà ce que vous cherchez :

| Préfixe | Cherche |
| --- | --- |
| (aucun) | commandes, fichiers et symboles ensemble |
| `>` | commandes seulement |
| `#` | fichiers seulement |
| `@` | symboles seulement |

Ce sont les préfixes de VS Code, choisis parce que la mémoire musculaire pour eux existe
déjà.

**Aller au fichier** (`nav.gotoFile` : Ctrl+P dans les raccourcis VS Code et Sublime,
Ctrl+Shift+N dans ceux d’IntelliJ, ⌘P et ⌘⇧O sous macOS) l’ouvre avec `#` déjà
tapé, si bien que le nom que vous tapez ensuite trouve un fichier du projet où qu’il se trouve. Dans une
fenêtre sans projet, il ouvre Rechercher un fichier (`file.find`) à la place. Les sources passent
en premier : la sortie de build (les fichiers `.class`, et les fichiers sous des dossiers comme `target/`
et `build/`) est listée après chaque fichier source correspondant.

Tant que le premier index d’un projet est en cours de construction, le sélecteur affiche
**Indexation du projet…** plutôt que **Aucun résultat**, et un Enter pressé
à ce moment ouvre le premier fichier dès que l’index est prêt.

Les résultats restent **groupés par source** plutôt qu’entremêlés selon le score brut. Les
sources diffèrent en taille de plusieurs ordres de grandeur (des dizaines de milliers de symboles,
des milliers de fichiers, quelques centaines de commandes), si bien qu’une fusion à plat remplirait la
liste avec la plus grosse source et repousserait les deux autres. Chaque
source a une part garantie (8 lignes, 24 au total), les groupes rivalisent sur leur
*meilleur* résultat plutôt que sur leur masse, et la limite globale raccourcit la fin d’un groupe
au lieu d’écarter complètement une source.

**Une requête sur une seule source n’est pas limitée.** Quand un préfixe limite le sélecteur à
une source, ou quand la requête est vide (ce qui liste les commandes), il n’y a pas de
source plus petite qu’une grande pourrait évincer, donc vous obtenez la liste entière : une recherche `>`
liste autant de commandes que la palette de commandes.

Une **requête vide liste toutes les commandes** et ne touche à aucun autre corpus, si bien que l’ouvrir
donne une liste à parcourir plutôt qu’une boîte vide. Un préfixe seul est une *portée* plutôt
qu’une requête vide : il nomme ce qu’il va chercher et ne parcourt rien.

Une sélection d’une seule ligne pré-remplit la requête, comme le font la barre de recherche et Rechercher dans les
fichiers.

Les **résultats de fichiers** viennent de la même liste des fichiers du projet que la recherche de la
[Carte du projet](/docs/project-map#searching-the-map) et le
[filtre de l’arborescence du projet](/docs/workspace#projects), tenue à jour pendant que vous travaillez,
et ils se classent de la même façon : le nom tel que vous l’avez tapé d’abord, puis la source propre du
projet, puis le code embarqué (vendored), puis les tests. Ainsi, les trois trouvent le même fichier
en premier. Les projets sont parcourus jusqu’à 200 000 fichiers et 64 niveaux de profondeur, et un chemin comme
`core/v1/types.go` restreint un nom courant.

**Afficher sur la carte** sélectionne le fichier en surbrillance, ou le fichier d’un symbole, sur la
[Carte du projet](/docs/project-map), en ouvrant la fenêtre de la carte si nécessaire.
Sa touche est `Alt-Enter` là où les raccourcis la laissent libre, sinon `Shift-Enter` ou
`Alt-M` ; la ligne d’aide la nomme.

La moitié consacrée aux symboles s’appuie sur
l’[index des symboles du projet](/docs/code-navigation#go-to-symbol-in-project) propre à Editora, si bien qu’elle
fonctionne sans aucun serveur de langage installé.

Dans un [projet distant](/docs/remote) dont l’hôte
[peut exécuter des commandes](/docs/remote#allowing-a-host-to-run-commands), l’hôte liste
les fichiers du projet en une seule commande, si bien que les fichiers sont proposés sans parcourir le
dossier à travers le réseau. Il n’y a pas de symboles pour un projet distant : les trouver
obligerait à lire chaque fichier source à travers la connexion.

### Commandes que vous ne pouvez pas encore exécuter

Une commande dont la fonction est désactivée est **listée, grisée, avec une explication
qui nomme le paramètre qui la rendrait disponible**, de la même façon que la
[palette de commandes](/docs/navigation#command-palette) la traite, pour que vous appreniez que la
commande existe. Les lignes grisées se classent après tout ce que vous pouvez exécuter, et le curseur comme la souris les sautent.

La **description** de la ligne en surbrillance apparaît sous la liste, et la touche docs
(**`C-h`** dans les raccourcis Emacs) ouvre la documentation de cette commande dans votre
navigateur. Les deux sont identiques à la palette. La ligne d’aide en bas les nomme, à côté de `C-n`/`C-p`.

### L’ouvrir

| Raccourcis clavier | Combinaison |
| --- | --- |
| Emacs | `M-S-x` |
| CUA, Sublime, VS Code, IntelliJ | `Ctrl`/`Cmd`+`Shift`+`E` |

`M-S-x` a été choisi parce qu’il se trouve à côté de `M-x`.

Il peut aussi **prendre le raccourci de la palette de commandes** : activez *Le raccourci de la palette
ouvre Rechercher partout* sous **Paramètres → Interface → Sélecteurs**, ou
lancez `view.togglePaletteSearchEverywhere`. C’est désactivé par défaut, car le sélecteur qu’ouvre une
combinaison relève de la mémoire musculaire et une nouvelle version ne doit pas le changer à votre place. Rien n’est perdu en basculant : une requête vide
liste toutes les commandes exactement comme la palette, et la saisie atteint aussi les fichiers
et les symboles du projet. Rechercher partout garde sa propre combinaison dans les deux cas.

## Fonctionnement de la correspondance

Chaque sélecteur note ce que vous avez tapé au lieu de seulement tester si cela
correspond, et met en gras les caractères responsables de la correspondance.

- **Contiguïté, frontières et casse.** Un caractère gagne un bonus s’il tombe sur
  une frontière de mot (le début, après un séparateur, une bosse camelCase, une
  transition lettre→chiffre) ou s’il prolonge une suite. Les correspondances éparpillées sont
  pénalisées. Ainsi, un préfixe exact bat un acronyme, qui bat une sous-séquence dispersée.
- **Le meilleur alignement, pas le premier.** La correspondance est calculée par programmation
  dynamique plutôt que de façon gloutonne de gauche à droite, si bien que `mc` correspond aux deux
  bosses de `MainController` plutôt qu’au premier `c` venu.
- **Plusieurs termes, dans n’importe quel ordre.** Les espaces découpent la requête en termes qui doivent
  tous correspondre, dans n’importe quel ordre : ainsi `toggle git` trouve *Git: Toggle Blame* dans l’interface en anglais.
- **Les chemins connaissent leur nom de base.** Le filtre de l’arborescence du projet, les fichiers de Rechercher
  partout et la recherche de la Carte du projet comparent le nom d’un fichier, et une
  requête contenant un `/` compare le chemin relatif, si bien que `core/v1/types.go` ou
  `cmd/kube-scheduler` peut désigner un répertoire aussi bien qu’un fichier.

Les listes groupées et structurelles (actions de build, branches, l’arbre Structure)
utilisent le même algorithme de correspondance mais gardent leur propre ordre, car un arbre qui se réorganise
sous un filtre est plus difficile à lire.

## Sélecteurs de saut

Chacun d’eux ouvre un sélecteur dans la fenêtre avec une légende de ses touches en bas. Tapez pour
filtrer ; Enter ouvre.

| Aller à | Commande | Touche Emacs | Autres raccourcis |
| --- | --- | --- | --- |
| Fichiers récents | `recent.jump` | `C-x C-r` | VS Code : Ctrl+R ; IntelliJ : Ctrl+E |
| Symboles / structure du fichier | `structure.jump` | `M-g i` | Sublime Text : Ctrl+R ; VS Code : Ctrl+Shift+O ; IntelliJ : Ctrl+F12 |
| Onglets ouverts | `buffer.jump` | `C-x b` | — |
| Fenêtres d’outils | `tool.jump` | `M-g t` | — |
| Signets (tous fichiers) | `bookmarks.jump` | `M-g b` | — |
| Notes (tous fichiers) | `notes.jump` | `M-g n` | — |
| Titres Markdown, dans tout le projet ([plus](/docs/markdown#completion-and-navigation)) | `project.gotoMarkdownHeading` | (palette) | — |

La colonne **Touche Emacs** correspond aux raccourcis Emacs par défaut ; **Autres raccourcis** donne
les combinaisons qu’associent les raccourcis CUA, Sublime Text, VS Code et IntelliJ IDEA (— là où
aucun n’en associe). Sous macOS, ils utilisent le plus souvent ⌘ pour Ctrl ; la
[référence des raccourcis](/keybindings) liste tous les styles de raccourcis.

Les sélecteurs partagent leur style et leurs marqueurs de fichier modifié, si bien qu’un tampon non enregistré affiche le
même point que vous voyez sur son onglet. Un sélecteur qui n’a rien à lister le dit (« Aucun
signet dans ce projet »), et affiche « Aucune correspondance » quand ce que vous avez tapé
ne correspond à rien.

## Le chercheur de fichiers

`C-x C-f` ouvre un chercheur de chemins à la manière du `find-file` d’Emacs, avec complétion
par préfixe. Tapez et appuyez sur Tab pour compléter, Enter pour descendre dans un dossier ou
ouvrir (ou créer) un fichier. Il existe un chercheur de dossiers équivalent pour choisir un
répertoire.

**`C-d` ouvre un dossier comme projet**, comme
[*Projet : Ouvrir un dossier…*](/docs/workspace) (`project.open`), et ferme le chercheur.
Le dossier qu’il ouvre est :

- le dossier en surbrillance, quand vous l’avez choisi : tapé son nom, ou déplacé la
  surbrillance dessus ;
- le dossier listé, quand le champ se termine par un séparateur de chemin et que vous
  n’avez pas déplacé la surbrillance (la première ligne est simplement la première entrée du dossier,
  pas un choix) ;
- sur une ligne de fichier, le dossier où se trouve ce fichier.

La légende des touches l’affiche sous la forme « C-d ouvrir comme projet ». Il n’est proposé que lorsque
les projets sont activés (Paramètres → Espace de travail), pas dans le sélecteur *Projet : Ouvrir un dossier…*
(dont Enter choisit déjà un dossier), ni dans les raccourcis IntelliJ pour macOS,
où `C-d` lance le débogage.

**Enregistrer sous au clavier** (`file.saveAs` : `C-x C-w` dans les raccourcis Emacs,
`Ctrl+Shift+S`, ou `Cmd+Shift+S` sous macOS, dans les autres)
utilise la même carte. Il part du chemin actuel du fichier avec le nom
sélectionné, si bien que taper un nouveau nom le remplace. Le dossier dans lequel vous tapez est
listé, et Tab complète les noms de dossiers et de fichiers. Enter sur un dossier y entre
et garde le nom du fichier, si bien qu’un second Enter enregistre là. Sinon, Enter enregistre
sous exactement ce que vous avez tapé : la première ligne est seulement en surbrillance, donc taper
`notes` à côté de `notes.txt` enregistre `notes`. Déplacez la surbrillance sur une ligne avec
les flèches pour choisir ce fichier ou ce dossier. Un nom relatif est enregistré à côté
du fichier actuel, et `~` est votre dossier personnel.

## Le sélecteur d’onglets

`C-x C-b` (`switcher.show`) ouvre un sélecteur à la manière d’IntelliJ sur les fichiers
ouverts, listés dans l’ordre des onglets avec l’onglet actuel présélectionné. `C-n` / `C-p` ou
les flèches parcourent la liste, relâcher Ctrl ou appuyer sur Enter bascule,
et `C-g` ou Esc annule. La combinaison est celle des raccourcis Emacs ; les autres styles de raccourcis
laissent la commande sans touche, alors lancez-la depuis la palette ou associez-lui une touche dans
Paramètres → Raccourcis clavier.

**Tampon : Suivant** (`buffer.next`) et **Tampon : Précédent** (`buffer.previous`)
passent à l’onglet après ou avant celui sélectionné, en revenant au début aux extrémités.
Les deux sont dans le menu **Fenêtre** et n’ont pas de touche tant que vous ne leur en donnez pas.

## Rechercher dans le fichier actuel

`C-s` / `C-r` ouvrent la barre Rechercher/Remplacer en haut de l’éditeur. Elle cherche à mesure
que vous tapez (recherche incrémentale), met en surbrillance chaque correspondance et affiche un compteur
« {n} sur {total} ». Un `C-s` / `C-r` répété passe à la correspondance suivante ou précédente, tout comme
Enter et Shift+Enter dans le champ de recherche ; `C-g` ferme la barre. Les bascules de casse, d’expression régulière et de mot entier sont sur la barre, avec
**`AB`** (conserver la casse) et **`Sel`** (rechercher dans la sélection) ; un bouton d’effacement (`✕`)
vide un champ en un clic.

**Conserver la casse** adapte la casse de chaque remplacement au texte qu’il remplace, si bien que
remplacer `foo` par `bar` réécrit `FOO` en `BAR` et `Foo` en `Bar` au lieu de
tout aplatir en minuscules. `snake_case` et `kebab-case` sont traités segment par
segment. **Rechercher dans la sélection** s’active automatiquement quand vous ouvrez la barre
avec une sélection *sur plusieurs lignes*, ce qui limite à la fois la recherche et Tout remplacer à celle-ci, en
suivant la région pendant que vous modifiez ; une sélection d’une seule ligne pré-remplit plutôt la
requête.

Remplacer comprend les **groupes de capture des expressions régulières** : cherchez `(\w+)_(\w+)` et remplacez
par `$2-$1`. En mode expression régulière, `\n` et `\t` dans le remplacement insèrent un saut de ligne et
une tabulation, et `\\` et `\$` une barre oblique inverse et un signe dollar. Un remplacement qui nomme un
groupe que le motif n’a pas signale l’erreur et laisse le tampon
intact. En mode littéral (sans expression régulière), `$` et `\` sont insérés tels quels.
**Alt+Enter** place un curseur sur chaque correspondance à la fois (voir
[Curseurs multiples](/docs/editing#multiple-cursors)).

Ouvrez la barre en mode remplacement avec `Ctrl+H` dans les raccourcis CUA, Sublime et VS Code
ou `Ctrl+R` dans IntelliJ (`Option+Cmd+F` et `Cmd+R` sous macOS). Les
**raccourcis Emacs** n’ont pas de combinaison pour cela : `M-%` y lance
[query-replace](/docs/editing#the-emacs-editing-model) à la place, la
boucle de remplacement avec confirmation, et le remplacement propre à la barre de recherche reste disponible sur la
barre et dans la palette.

Les interrupteurs de la barre de recherche sont aussi des commandes, si bien qu’une touche de votre choix peut les basculer :
**Rechercher : Activer ou désactiver Respecter la casse**, **Rechercher : Activer ou désactiver Expression régulière**, **Rechercher : Activer ou désactiver
Mot entier**, **Rechercher : Activer ou désactiver Conserver la casse** et **Rechercher : Activer ou désactiver Dans la sélection**.
**Édition : Vider le champ de recherche** (`edit.clearSearchField`) vide le champ de recherche ou de
filtre où se trouve le clavier, comme le fait son `✕`.

## Rechercher dans une console

Les consoles Sortie, Exécuter, Outils externes et Débogage, la sortie des tests dans Résultats
des tests et le Journal de l’application ont chacun une barre de recherche. Appuyez sur la touche Rechercher
de vos raccourcis pendant que la console a le clavier (le Journal de l’application a aussi un bouton **Rechercher**),
ou lancez la commande propre à la console depuis la palette :

| Console | Commande |
| --- | --- |
| Sortie (builds) | `buildOutput.find` |
| Exécuter | `run.findInOutput` |
| Outils externes | `externalTool.findInOutput` |
| Débogage | `debug.findInConsole` |
| Résultats des tests | `test.findInOutput` |
| Journal de l’application | `debugLog.find` |

Aucune n’a de touche par défaut ; donnez-leur-en une sous Paramètres → Raccourcis clavier. Chacune
affiche sa fenêtre d’outils et ouvre la barre. La barre cherche à mesure que vous tapez, à partir de
l’endroit où se trouvait le curseur à son ouverture, met en surbrillance chaque correspondance et affiche un compteur.
Enter va à la correspondance suivante et Shift+Enter à la précédente, en revenant au début
au besoin, et appuyer de nouveau sur Rechercher, ou relancer la commande, va aussi à la
correspondance suivante. Escape ferme la barre et rend le clavier au texte. Dans le
terminal aussi, appuyer sur Rechercher pendant que sa barre est ouverte va à la correspondance suivante ; voir
[Rechercher dans le terminal](/docs/terminal#find-in-the-terminal).

## Occur

**Édition : Occurrences…** (`edit.occur` ; `M-s o` dans les raccourcis Emacs) correspond à **Rechercher ▸ Lister
les lignes correspondantes…** dans la barre de menus. Elle liste chaque ligne du tampon actuel qui correspond à une
expression régulière dans un sélecteur au clavier, et en choisir une y saute. C’est le
pendant limité au tampon de Rechercher dans les fichiers, et le filtre propre au sélecteur restreint
encore la liste à mesure que vous tapez.

## Rechercher dans les fichiers

`C-S-f` ouvre la fenêtre d’outils **Rechercher dans les fichiers** et place le curseur dans son
champ de requête ; quand la fenêtre est déjà ouverte, il y déplace le curseur, et
l’utiliser de nouveau depuis l’intérieur de la fenêtre la ferme. Elle cherche dans le
projet actif (en sautant les dossiers commençant par un point, les fichiers binaires et les fichiers de plus de 2 Mo) ainsi que dans le
texte en mémoire des tampons ouverts, si bien que les modifications non enregistrées sont incluses. Les résultats sont
groupés par fichier ; Enter ou un double-clic saute à une correspondance. La casse, les expressions régulières et le
mot entier s’appliquent ici aussi. Le menu contextuel d’une correspondance (ou la touche Menu, ou
Shift+F10) propose **Ouvrir** et **Copier**, et la touche Copier de vos raccourcis copie la
ligne de la correspondance sélectionnée, ou le chemin d’un en-tête de fichier. En tant que commandes, ce sont
**Rechercher dans les fichiers : Ouvrir le résultat** (`searchResults.openSelected`) et
**Rechercher dans les fichiers : Copier la ligne** (`searchResults.copySelected`).

![La fenêtre d’outils Rechercher dans les fichiers à côté d’un fichier Java : la requête discountFor, les bascules de casse, d’expression régulière et de mot entier, les champs de remplacement, d’inclusion et d’exclusion, puis 4 correspondances dans 4 fichiers groupées sous Pricing.java, Shelf.java, ShelfTest.java et README.md](/screenshots/docs/find-in-files.png "Rechercher dans les fichiers : les correspondances groupées par fichier, avec un badge ripgrep quand c’est lui qui a fait la recherche.")

Tant que **Exclure de la recherche les fichiers et dossiers du .gitignore** est activé (Paramètres →
Recherche, activé par défaut), Rechercher dans les fichiers saute ce qu’exclut le `.gitignore` du projet.
Elle saute aussi chaque dossier `node_modules`, même dans un projet qui n’a pas encore de
`.gitignore`, car un `node_modules` contient souvent des dizaines de milliers de
fichiers. L’index des symboles, Aller au fichier, Rechercher partout, la fenêtre TODO et le
filtre de l’arborescence du projet le sautent de la même façon. Pour chercher dedans, ajoutez
`!node_modules/` au `.gitignore`, ou nommez-le dans un motif d’inclusion comme
`node_modules/react/**`. Avec le paramètre désactivé, l’index des symboles et Aller au fichier
prennent d’abord les fichiers propres au projet et `node_modules` ensuite, si bien que leur limite de
fichiers n’est pas épuisée avant d’atteindre votre propre code.

Rechercher dans les fichiers s’arrête à 5 000 correspondances, et le dit quand elle s’arrête là. La
recherche intégrée et ripgrep sautent tous deux les fichiers de plus de 2 Mo, comme un
`dist/bundle.min.js` compilé, sans les compter, si bien que les résultats n’affichent *(tronqué)*
que lorsque la recherche s’est arrêtée avant la fin : à la limite de correspondances ou de fichiers, ou sur un dossier
qu’elle n’a pas pu lire.

**Remplacer dans les fichiers** réécrit les correspondances dans tout le projet après une confirmation :
les tampons ouverts sont modifiés en mémoire (annulable) et les fichiers fermés sont réécrits sur
le disque, en conservant leurs fins de ligne. La recherche est relancée ensuite pour actualiser le
fenêtre d’outils.

Il existe aussi une **fenêtre surgissante Rechercher dans les fichiers** légère (`search.inFilesPopup`) si vous
préférez une recherche rapide, pensée pour le clavier, sans ouvrir la fenêtre d’outils.

Quand ripgrep est installé, Rechercher dans les fichiers l’utilise pour chercher plus vite (**Utiliser ripgrep
si disponible** sous Paramètres → Recherche, activé par défaut). Dans un
[dossier distant](/docs/remote), le ripgrep de l’hôte fait la recherche en une seule
commande quand l’hôte [peut exécuter des commandes](/docs/remote#allowing-a-host-to-run-commands)
et a `rg` ; sinon, chaque fichier est lu à travers la connexion. Que cette
machine ait ripgrep ou non n’a alors aucune importance.

## Pliage

La gouttière porte un chevron de pliage à côté de chaque région repliable. Au-delà d’un clic
dessus :

| Action | Commande | Touche Emacs | Autres raccourcis |
| --- | --- | --- | --- |
| Replier au curseur | `view.fold` | `C-c C-f` | Sublime Text : Ctrl+Shift+[ |
| Déplier au curseur | `view.unfold` | `C-c C-u` | Sublime Text : Ctrl+Shift+] |
| Basculer le repli au curseur | `view.toggleFold` | `C-c C-t` | — |
| Tout replier | `view.foldAll` | `C-c f` | IntelliJ : Ctrl+Shift+- |
| Tout déplier | `view.unfoldAll` | `C-c u` | Sublime Text : Ctrl+K Ctrl+0 ; IntelliJ : Ctrl+Shift+= |
| Replier par niveau d’imbrication (1 à 7) | `view.foldLevel1` … `7` | (palette) | — |
| Replier / déplier récursivement | `view.foldRecursively` / `view.unfoldRecursively` | (palette) | — |
| Aller au repli parent / suivant / précédent | `view.gotoParentFold` … | (palette) | — |
| Replier la sélection | `view.createFoldFromSelection` | (palette) | — |
| Supprimer vos replis manuels | `view.removeManualFolds` | (palette) | — |
| Replier tous les commentaires de bloc | `view.foldAllBlockComments` | (palette) | — |
| Replier / déplier tous les marqueurs `#region` | `view.foldAllMarkerRegions` | (palette) | — |
| Tout replier / déplier sauf au curseur | `view.foldAllExcept` / `view.unfoldAllExcept` | (palette) | — |

![Shelf.java après Tout replier : chaque méthode et les commentaires javadoc repliés sur une ligne chacun, avec un chevron de pliage dans la gouttière à côté de chaque région](/screenshots/docs/fold-all.png "Tout replier réduit chaque région ; les chevrons de la gouttière les ouvrent une à une.")

**Replier le niveau *n*** réduit tout ce qui se trouve à cette profondeur d’imbrication, comme le
`Ctrl+K Ctrl+1..7` de VS Code. **Replier récursivement** réduit la région au curseur *et*
tout ce qui y est imbriqué, et déplier récursivement révèle tout le sous-arbre.
Les trois commandes **Aller au repli …** déplacent le curseur sur un en-tête de repli, en le révélant
d’abord s’il est masqué. Aucune n’a de touche par défaut ; associez-leur une touche dans
Paramètres → Raccourcis clavier.

### Vos propres replis

**Créer un pli depuis la sélection** crée une plage de repli à partir des lignes que vous avez choisies, sans
base syntaxique. Contrairement à une région détectée, qui est recalculée à partir du texte à mesure que
vous tapez, une plage manuelle est suivie à travers vos modifications, et elle **persiste d’un
redémarrage à l’autre** avec le reste de votre session. **Supprimer les plages de pliage manuelles** les efface
pour le fichier, après confirmation ; le texte lui-même ne change pas.

**Replier tous les commentaires de bloc** et **Replier tous les marqueurs `#region`** replient exactement
ceux-ci. Les familles de marqueurs reconnues sont `//#region`, `//region`, `#region`,
`# region`, `#pragma region`, `<!-- #region -->` et `--region` ; Markdown et
Markwhen sont exclus, car `# region` y est un titre valide.
**Tout replier sauf le curseur** réduit tout sauf le bloc où vous vous trouvez. Tout
replier, Tout déplier et les autres laissent le curseur là où il était, ou le placent sur le
repli qui le masque désormais.

Toutes ces commandes se **combinent** avec les replis qu’Editora détecte, et avec ceux qu’un serveur
de langage signale, plutôt que de les remplacer.

Là où un [serveur de langage](/docs/lsp-editing#folding-and-selection) est en cours d’exécution, les régions
de repli viennent du serveur plutôt que de l’analyse des accolades et de l’indentation, si bien que
les blocs d’imports et la javadoc se replient chacun en une seule région. Les régions réduites sont enregistrées par
fichier et restaurées avec votre session.

## Précédent et suivant

Sautez d’un endroit à l’autre et parcourez votre historique de navigation avec **Aller : Précédent**
(`nav.back`) et **Aller : Suivant** (`nav.forward`), comme les boutons précédent/suivant d’un navigateur,
mais pour le curseur.

| Raccourcis clavier | Précédent | Suivant |
| --- | --- | --- |
| Emacs | `M-,` | `C-M-,` |
| CUA | `Ctrl+Alt+Left` (`Cmd+[` sous macOS) | `Ctrl+Alt+Right` (`Cmd+]` sous macOS) |
| Sublime | `Alt+-` (`Ctrl+-` sous macOS) | `Alt+Shift+-` (`Ctrl+Shift+-` sous macOS) |
| VS Code | `Ctrl+Alt+-` (`Ctrl+-` sous macOS) | `Ctrl+Shift+-` |
| IntelliJ | `Ctrl+Alt+Left` (`Option+Cmd+Left` ou `Cmd+[` sous macOS) | `Ctrl+Alt+Right` (`Option+Cmd+Right` ou `Cmd+]` sous macOS) |

### Emplacements récents

**Aller : Emplacements récents…** (`nav.recentLocations`) liste le parcours de la session,
du plus récent au plus ancien, chaque ligne montrant **la ligne où vous étiez**. Un emplacement comme
`Foo.java:214` ne dit rien de la raison de votre passage, alors que le texte de la ligne
le dit généralement.

Il lit le même parcours que suit Précédent au lieu de tenir un second journal, si bien que le
sélecteur et Précédent ne peuvent jamais être en désaccord sur les endroits où vous êtes passé.

Le sélecteur offre aussi un **aperçu** : la ligne en surbrillance est affichée dans l’éditeur à mesure que la
sélection se déplace, et fermer le sélecteur remet tout comme avant.
Sans cette restauration, parcourir une liste avec les flèches puis appuyer sur Escape vous laisserait
là où le curseur s’est arrêté. L’aperçu navigue sans prendre le focus et sans enregistrer
d’historique, si bien que parcourir un sélecteur ne peut pas devenir lui-même un chemin à remonter
avec Précédent, et un emplacement dont le fichier n’est pas ouvert s’affiche dans
l’[onglet d’aperçu](/docs/code-navigation#preview-tabs), si bien qu’une liste de vingt emplacements
coûte un onglet plutôt que vingt.

## AceJump

`M-g j` étiquette chaque occurrence visible du prochain caractère que vous tapez. Tapez une
étiquette pour y faire sauter le curseur. **Esc** ou `C-g` annule. C’est le moyen le plus rapide de
déplacer le curseur vers quelque chose que vous voyez. Le **mode ligne** (`nav.aceJumpLine`,
`M-g S-l`) étiquette chaque ligne visible pour que vous puissiez sauter directement à l’une d’elles.

## Entre l’éditeur et les fenêtres d’outils

**Fenêtre : Autre** (`window.other`) déplace le clavier de l’éditeur vers la
fenêtre d’outils ouverte suivante, puis de nouveau vers l’éditeur. **Fenêtre : Autre,
inverse** (`window.otherReverse`) va dans l’autre sens. Tous les styles de raccourcis associent une touche aux deux,
et les deux sont dans le menu **Fenêtre** :

| Raccourcis clavier | Autre | Autre, inverse |
| --- | --- | --- |
| Emacs | `C-x o` | `C-x S-o` |
| CUA, Sublime, VS Code, IntelliJ | `Alt+Page Down` (`Option+Page Down` sous macOS) | `Alt+Page Up` (`Option+Page Up` sous macOS) |

## Fermer les fenêtres d’outils

`M-g` ferme une fenêtre d’outils qui a le focus (n’importe laquelle) et rend le focus à
l’éditeur. *Affichage : Fermer la fenêtre d’outils active* (`view.closeFocusedToolWindow`,
`C-x 0`) fait la même chose en tant que commande ordinaire.

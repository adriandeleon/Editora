---
title: Navigation dans le code
description: "L’index des symboles du projet, le défilement épinglé, l’aperçu de la définition, les onglets d’aperçu, les fichiers associés, et sauter sans perdre sa place."
source: edbc2620efc9
---

Cette page couvre deux aspects des déplacements dans le code. La **portée**
consiste à savoir si l’élément peut être trouvé tout court, ce dont se charge
l’index des symboles qui fonctionne sans serveur. La **fluidité** consiste à
savoir si vous pouvez sauter sans perdre votre place, ce dont se chargent les
commandes d’aperçu, d’onglet d’aperçu et de fichier associé.

Pour les sélecteurs, la recherche et la recherche dans tout le projet, voir
[Navigation et recherche](/docs/navigation).

## Aller au symbole du projet

**Aller au symbole du projet** (`index.gotoSymbol`) trouve une classe, une
méthode ou une fonction n’importe où dans le projet **sans aucun serveur de
langage installé**. Editora embarque son propre analyseur de déclarations, donc
la commande fonctionne dès le premier lancement et dans chaque langage qui a une
grammaire mais pas de serveur. Un projet dans un
[dossier distant](/docs/remote) n’a pas de symboles.

![Le sélecteur Aller au symbole du projet listant les classes et méthodes dont le nom correspond à Keymap, chacune avec son fichier et sa ligne](/screenshots/features/code-navigation.png "Aller au symbole du projet, sans aucun serveur de langage en cours d’exécution.")

Il couvre Java, Kotlin, Groovy, Scala, Clojure, C#, Python, JavaScript, JSX,
TypeScript, TSX, Go, Dart, Rust, C, C++, Ruby, Elixir, PHP, le shell et Lua. Il
enregistre les types de symboles qu’un motif peut identifier de façon fiable :
type, interface, enum, méthode, fonction, champ, variable et module. LSP compte
vingt-six types, et la plupart demandent une vraie résolution des types pour
être distingués.

En Clojure, il enregistre l’espace de noms et les définitions écrites en
première colonne (`def`, `defonce`, `defn`, `defn-`, `defmacro`, `defmulti`,
`deftest`, `defprotocol`, `definterface`, `defrecord`, `deftype`), donc une
forme à l’intérieur d’un bloc `(comment …)` est laissée de côté. En Groovy,
`task foo(…)` et les autres appels d’un build Gradle ne sont pas pris pour des
méthodes.

Dans les scripts shell, il enregistre les fonctions sous toutes leurs formes
courantes (`name()`, `function name`, `name ()` avec l’accolade sur la ligne
suivante), y compris des noms comme `mylib::helper`, `lib.fn` et `my-fn`. Il
enregistre aussi les variables de niveau script déclarées en début de ligne avec
`readonly`, `declare`, `typeset` ou `export NAME=`. Les variables `local` d’une
fonction et les simples affectations `x=1` sont laissées de côté. Le texte à
l’intérieur d’un here-document ou d’une chaîne entre guillemets qui s’étend sur
plusieurs lignes est ignoré, donc un script généré ou un message d’aide n’ajoute
rien. Un script sans extension, comme `bin/release`, est indexé d’après sa ligne
`#!`.

En Python, il enregistre les classes, les fonctions et les méthodes (`async def`
aussi), les constantes écrites en majuscules en début de ligne
(`MAX_SIZE = 10`), et les alias de type (`type Vector = list[float]`,
`Json: TypeAlias = dict[str, object]`). Une méthode montre la classe sous
laquelle elle est indentée, classes imbriquées comprises, donc `Point.norm` et
le `norm` d’une autre classe sont distingués. Un `def` ou une `class` à
l’intérieur d’une chaîne ou d’une docstring est ignoré.

Le même index alimente les volets fichiers et symboles de
[Rechercher partout](/docs/navigation#search-everywhere),
[Aller au fichier associé](#go-to-related-file), et
[Aller à la définition sans serveur de langage](#go-to-definition-without-a-language-server).

### Il est construit à la demande

L’index n’est **pas** construit à l’ouverture d’un projet, car parcourir tous
les fichiers est un travail perdu si vous ne demandez jamais de symbole. La
première requête fait le parcours. Il prend moins d’une seconde sur un projet de
650 fichiers et est annoncé dans la barre d’état pour ne pas ressembler à un
blocage. Ensuite, l’index est incrémental : enregistrer un fichier ne réanalyse
que ce fichier, à partir du texte déjà en mémoire.

Il n’y a pas de seconde surveillance du système de fichiers ; l’[arborescence
du projet](/docs/workspace) en fait déjà tourner une, et un fichier qu’elle
signale comme modifié hors de l’éditeur est réanalysé de lui-même. Quand
l’arborescence ne peut pas expliquer un changement (beaucoup de fichiers à la
fois, par exemple), l’index est marqué comme périmé et la requête suivante
parcourt de nouveau le projet. **Reconstruire l’index des symboles**
(`index.rebuild`) force ce parcours.

Il respecte votre `.gitignore` de la même façon que la recherche dans les
fichiers et l’arborescence du projet, ignore `node_modules` même sans
`.gitignore` (voir
[Rechercher dans les fichiers](/docs/navigation#find-in-files)),
ignore les fichiers de plus de 2 Mo, et est limité à 20 000 fichiers et
400 000 symboles pour ne pas pouvoir grossir sans limite en arrière-plan. Avec
**Exclure de la recherche les fichiers et dossiers du .gitignore** désactivé,
`node_modules` est aussi parcouru, mais seulement après les fichiers du projet,
pour qu’un gros `node_modules` ne puisse pas remplir l’index et laisser votre
propre code de côté.

### Il en dit moins, exprès

Quand l’analyseur n’est pas sûr, il n’enregistre rien. Une déclaration manquante
vous coûte un repli sur la recherche, alors qu’une déclaration inventée vous
envoie vers quelque chose qui n’existe pas.

L’index est une **solution de repli** pour quand aucun serveur de langage ne
tourne. Là où un [serveur de langage](/docs/lsp) tourne, il fait mieux à tous
points de vue, donc utilisez-y **LSP : Aller au symbole dans l’espace de
travail** (`lsp.gotoSymbol`).

Désactivez-le dans **Paramètres → Éditeur → Édition** (« Index des symboles du
projet (sans serveur de langage) »), ou avec `view.toggleSymbolIndex`. Le
désactiver libère les symboles du projet.

## Aller à la définition sans serveur de langage

**LSP : Aller à la définition** (`lsp.gotoDefinition`) interroge d’abord le
[serveur de langage](/docs/lsp). Quand LSP est désactivé, quand aucun serveur ne
gère le fichier, ou quand le serveur ne trouve rien, Editora cherche lui-même le
nom sous le curseur : d’abord dans les déclarations du fichier, puis dans
l’index des symboles du projet. Une seule correspondance y saute ; plusieurs
ouvrent le sélecteur de symboles. La barre d’état indique quand l’index a
répondu, ou qu’aucune déclaration n’a été trouvée.

Cela fonctionne pour les langages que lit l’index (voir la liste ci-dessus). En
JavaScript et TypeScript, la recherche dans le fichier suit la portée : un
paramètre, une variable locale ou une liaison `catch` mène à sa déclaration dans
la fonction ou le bloc englobant, et un nom importé à sa ligne `import`, plutôt
qu’à un nom de premier niveau qui se trouverait correspondre (voir
[Langages](/docs/languages#javascript-and-typescript)). Dans les autres
langages, la commande a toujours besoin d’un serveur. Ctrl+clic sur un nom a
aussi besoin d’un serveur en cours d’exécution.

Dans une page HTML, Aller à la définition et Ctrl/Cmd-clic sur un `href` ou un
`src` ouvrent le fichier que nomme le lien, à l’élément que nomme son
`#fragment`, avec ou sans serveur ; voir
[Suivre les liens](/docs/html#following-links).

Maintenez Ctrl (Cmd sur macOS) au-dessus du code pour voir où mènerait un
Ctrl/Cmd-clic : le symbole sous la souris est souligné et le pointeur devient
une main quand Aller à la définition peut vous emmener quelque part depuis cet
endroit, c’est-à-dire un symbole que le serveur de langage résout, ou le `href`
ou le `src` d’une page HTML. Cliquez pour y aller ; relâchez la touche et le
soulignement disparaît. Rien n’est souligné là où un clic ne trouverait rien, ni
dans un fichier Markdown (ses liens sont déjà stylés comme des liens) ou un
fichier ouvert en mode gros fichier.

## Défilement épinglé

Le **défilement épinglé** fixe les en-têtes des portées englobantes au-dessus de
la zone visible, pour que, au fond d’une longue méthode, vous voyiez encore la
classe, la méthode et le bloc auxquels vous appartenez. Un clic sur une ligne
épinglée saute à cet en-tête. Les en-têtes sont les blocs qui se replient, donc
en Python ils viennent de l’indentation et n’ont besoin d’aucun serveur de
langage.

Deux règles le rendent discret :

- **Un en-tête déjà à l’écran n’est pas épinglé.** L’épingler couvrirait la
  vraie ligne avec une copie d’elle-même.
- **Quand la chaîne dépasse le plafond (5 lignes), ce sont les entrées les plus
  *extérieures* qui sont gardées.** La portée la plus intérieure est celle que
  vous pouvez déduire du code devant vous ; le type de niveau fichier est hors
  de l’écran depuis le plus longtemps.

Les lignes sont reconstruites à partir de la coloration que l’éditeur a déjà
appliquée, donc elles correspondent à ce qui est à l’écran et ne coûtent aucune
analyse lexicale supplémentaire. Un en-tête épinglé commence à la même colonne
que le code, après la gouttière, et s’aligne donc sur les lignes en dessous. Il
est activé par défaut, et désactivé en
[mode gros fichier](/docs/troubleshooting#performance) avec les autres
traitements par zone visible. Basculez-le dans **Paramètres → Éditeur →
Affichage** ou avec `view.toggleStickyScroll`.

## Aperçu de la définition

**LSP : Aperçu de la définition** (`lsp.peekDefinition`) montre une définition
*par-dessus* l’éditeur et laisse votre place, la position de défilement et le
nombre d’onglets tels qu’ils étaient.

Souvent, tout ce qu’il vous faut d’une définition, c’est sa signature et
quelques lignes de corps, et cela ne vaut pas la peine de quitter votre place.
L’aperçu montre quelques lignes de contexte et une douzaine de lignes de la
définition, avec coloration syntaxique. **Enter** fait le vrai saut et **Esc**
ferme l’aperçu.

Une cible de bibliothèque sans fichier à lire se rabat sur l’aller à la
définition complet plutôt que de signaler un échec.

Nécessite un [serveur de langage](/docs/lsp) pour le fichier.

![Une fenêtre d’aperçu au-dessus de Main.java montrant la méthode checkout de Shelf.java à la ligne 39, sa ligne de définition surlignée parmi les lignes qui l’entourent, avec « Entrée pour ouvrir · Échap pour fermer » en bas](/screenshots/docs/peek-definition.png "Aperçu de la définition sur un appel à checkout : le corps de la méthode, lu sans quitter Main.java.")

## Aller à la définition dans un panneau

**LSP : Aller à la définition dans un panneau** (`lsp.gotoDefinitionInSplit`)
place la définition dans un nouveau
[groupe d’éditeurs](/docs/workspace-layout#editor-groups-two-files-at-once) et
laisse l’origine où elle était, pour que l’appel et l’élément appelé soient à
l’écran ensemble.

Une définition dans le *même fichier* saute sans diviser : il n’y a qu’un
onglet, donc la division le déplacerait et laisserait vide le groupe d’où il
vient.

## Onglets d’aperçu

La navigation utilise un seul onglet, quel que soit le nombre de fichiers que
vous survolez. Parcourir un sélecteur avec les flèches, ou suivre une définition
pour voir ce qu’est quelque chose, réutilise un emplacement unique dont le titre
est en **italique** pour montrer qu’il n’est pas encore permanent, sur le même
principe que le marqueur de modifications non enregistrées.

Il devient un onglet permanent quand vous vous y engagez :

- **modifier le fichier** le promeut, et
- **l’ouvrir explicitement** (depuis le sélecteur de fichiers, l’arborescence du
  projet, n’importe où ailleurs qu’un simple coup d’œil) le promeut.

Un fichier déjà ouvert n’est **jamais rétrogradé** dans l’emplacement. Vous
l’avez ouvert exprès, et dans l’emplacement il serait remplacé dès que vous
jetteriez un œil à autre chose. Un fichier avec des modifications non
enregistrées n’est jamais réutilisé non plus.

## Aller au fichier associé

**Aller : Fichier associé** (`nav.relatedFile`) associe un fichier à son
pendant : un test et la classe qu’il teste, un en-tête et son implémentation, un
composant et sa feuille de style. Cela fonctionne dans les deux sens, et depuis
un test, la classe testée est proposée en premier. La commande est dans le menu
**Naviguer**, sur `C-c S-t` dans le jeu de raccourcis Emacs et Ctrl+Shift+T dans celui
d’IntelliJ.

| Depuis | Propose |
| --- | --- |
| `Foo.java` | `FooTest.java`, `FooTests.java`, `FooSpec.java`, `FooIT.java` |
| `FooTest.java` | `Foo.java` |
| `test_foo.py` | `foo.py` |
| `foo.c` | `foo.h` |
| `foo.cpp` | `foo.hpp`, `foo.hxx`, `foo.h` |
| `util.ts` | `util.d.ts`, `util.js` |
| `util.d.ts` | `util.ts`, `util.js` |
| `util.mts`, `util.cts` | `util.d.mts` et `util.mjs`, `util.d.cts` et `util.cjs` |
| `Button.tsx` | `Button.jsx`, `Button.css`, `Button.scss` |
| `Button.jsx` | `Button.tsx`, `Button.css`, `Button.scss` |
| `app.js` | `app.ts`, `app.d.ts`, `app.css`, `app.scss`, `app.html` |
| `index.html` | les feuilles de style et scripts qu’elle charge (`<link href>`, `<script src>`) |
| `site.css`, `main.js`, `main.mjs` | les pages du projet qui le chargent, en premier |
| `x_test.go`, `x.test.ts`, `x.spec.ts` | `x.go`, `x.ts` |

Les deux lignes sur les pages web viennent des liens des pages plutôt que des
noms. Depuis une feuille de style ou un script, Editora lit jusqu’à 500 des
pages indexées du projet pour trouver celles qui le chargent, donc ce sens-là a
besoin de l’[index des symboles](#go-to-symbol-in-project).

Ce sont des conventions, donc Editora propose des noms candidats par ordre de
préférence et n’offre que ceux qui **existent**. Une convention qui ne s’applique
pas à votre projet ne coûte rien, c’est pourquoi la liste peut être généreuse.
Un pendant se trouve rarement à côté de son partenaire (un test vit sous
`src/test`, un en-tête sous `include`), donc le répertoire voisin n’est que le
premier endroit examiné ; l’[index des symboles](#go-to-symbol-in-project)
connaît tous les fichiers du projet et trouve le reste.

Une seule correspondance s’ouvre. Plusieurs proposent un sélecteur, puisque
`Foo.css` et `Foo.scss` peuvent exister tous les deux et que vous seul savez
lequel vous vouliez.

Une classe Java sous `src/main/java` sans test s’en voit proposer un : Editora
propose de créer un test JUnit 5 dans le même paquet sous `src/test/java`, le
dossier où regardent Maven et Gradle, et l’ouvre.

## Garder sa place

Un saut (Aller à la définition, un clic dans Structure, un résultat de
recherche) défile horizontalement jusqu’à la colonne de la cible en plus de sa
ligne, donc la ligne n’est jamais affichée avec son début coupé et une cible
loin sur une longue ligne est à l’écran.

Trois choses fonctionnent ensemble ici, et chacune est documentée là où elle se
trouve :

- [**Précédent et Suivant**](/docs/navigation#back-and-forward) parcourt la
  liste des sauts.
- [**Emplacements récents**](/docs/navigation#recent-locations) liste le
  parcours de la session avec la ligne où vous étiez, et affiche un aperçu
  pendant que vous la parcourez avec les flèches.
- Les [**Signets**](/docs/bookmarks-notes) marquent les endroits où vous voulez
  revenir délibérément, et un **mnémonique** transforme l’un d’eux en un seul
  raccourci.

Chaque jeu de raccourcis associe Précédent et Suivant ; les signets n’ont de raccourcis
par défaut que dans le jeu de raccourcis Emacs. Aperçu de la définition est associé dans
le [jeu de raccourcis IntelliJ](/docs/keymaps#java-chords) (`Ctrl+Shift+I`) et le jeu de raccourcis
VS Code (`Alt+F12`), et Fichier associé dans IntelliJ (`Ctrl+Shift+T`) et Emacs
(`C-c S-t`). Aller au symbole du projet, Emplacements récents et Aller à la
définition dans un panneau n’ont pas de raccourci par défaut. Associez ceux que
vous utilisez depuis **Paramètres → Raccourcis clavier**.

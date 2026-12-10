---
title: Naviguer et lire le code
description: "Aller à la définition, références, symboles, hiérarchie des appels et des types, survol, aide à la signature, indications en ligne, lentilles de code et diagnostics fournis par un serveur de langage."
source: f992b4dadda2
---

Ce qu’un [serveur de langage](/docs/lsp) apporte pour vous repérer dans le code et le lire.

## Navigation

| Fonction | Commande | Touche Emacs | Autres jeux de raccourcis |
| --- | --- | --- | --- |
| Aller à la définition | `lsp.gotoDefinition` | `M-.` | CUA, Sublime Text, VS Code : F12 ; IntelliJ : Ctrl+B |
| Aperçu de la définition | `lsp.peekDefinition` | (palette) | VS Code : Alt+F12 ; IntelliJ : Ctrl+Shift+I |
| Aller à la définition dans un panneau | `lsp.gotoDefinitionInSplit` | (palette) | — |
| Aller à l’implémentation | `lsp.gotoImplementation` | `C-c l i` | VS Code : Ctrl+F12 ; IntelliJ : Ctrl+Alt+B |
| Aller à la définition du type | `lsp.gotoTypeDefinition` | `C-c l d` | IntelliJ : Ctrl+Shift+B |
| Aller à la déclaration | `lsp.gotoDeclaration` | (palette) | — |
| Rechercher les références | `lsp.findReferences` | `M-S-/` | CUA, VS Code : Shift+F12 ; IntelliJ : Alt+F7 |
| Aller au symbole dans l’espace de travail | `lsp.gotoSymbol` | `M-g s` | Sublime Text : Ctrl+Shift+R ; VS Code : Ctrl+T ; IntelliJ : Ctrl+N |
| Hiérarchie des appels | `lsp.callHierarchy` | `C-c l c` | IntelliJ : Ctrl+Alt+H |
| Hiérarchie des types | `lsp.typeHierarchy` | `C-c l h` | IntelliJ : Ctrl+H |
| Problème suivant / précédent | `lsp.nextProblem`, `lsp.previousProblem` | `M-g M-n`, `M-g M-p` | CUA, Sublime Text, VS Code : F8 ; IntelliJ : F2 |
| Afficher le problème au curseur | `lsp.problemAtCaret` | `C-c l e` | IntelliJ : Ctrl+F1 |

La colonne **Touche Emacs** donne le jeu de raccourcis Emacs par défaut ;
**Autres jeux de raccourcis** donne les combinaisons qu’associent les jeux de
raccourcis CUA, Sublime Text, VS Code et IntelliJ IDEA (— quand aucun n’en
associe). Sous macOS, ils utilisent le plus souvent ⌘ à la place de Ctrl ; la
[référence des raccourcis](/keybindings) liste tous les jeux de raccourcis.

![Shelf.java avec le curseur sur discountFor et la fenêtre d’outils Références en dessous : 2 références à discountFor dans 2 fichiers, une dans Shelf.java en 48:41 avec sa ligne, et une dans ShelfTest.java](/screenshots/docs/lsp-references.png "Rechercher les références dans un projet Java, regroupées par fichier.")

Dans les fenêtres d’outils Références et Hiérarchie, le menu contextuel d’une
ligne (ou la touche Menu, Shift+F10) propose Ouvrir et Copier, et la touche
Copier copie la ligne sélectionnée ;
les commandes sont Références : Ouvrir la référence / Copier la ligne
(`references.openSelected`, `references.copySelected`) et Hiérarchie : Ouvrir la
déclaration / Copier le nom (`hierarchy.openSelected`, `hierarchy.copySelected`).

Les commandes d’accès, de références et de survol sont aussi dans le menu
contextuel de l’éditeur tant qu’un serveur est actif, sous un unique sous-menu
**LSP**, et vous pouvez
faire **Ctrl/Cmd-clic** sur un symbole pour sauter à sa définition. **Aller à
l’implémentation**
et **Aller à la définition du type** n’apparaissent dans ce menu que si le
serveur les prend en charge, pour qu’il ne propose jamais une entrée inutile.
**Aller à la super-méthode** (menu
Naviguer, et ce sous-menu pour Java) saute depuis n’importe où dans une méthode,
son `@Override`
et sa Javadoc compris, vers la méthode qu’elle redéfinit ou implémente. Cela
inclut la méthode d’une classe anonyme, où que la classe soit écrite : dans une
méthode, un champ, un
initialiseur ou une constante d’enum. La hiérarchie des types complète ce que le
serveur manque, donc la méthode par défaut d’une interface et une méthode que
deux interfaces déclarent ont toutes deux
une destination ; de deux méthodes dont l’une redéfinit l’autre, c’est la plus
proche qui est proposée. Une méthode statique ou privée, ou une autre surcharge,
n’a pas de super-méthode. Dans
une lambda, la commande va à la méthode de l’interface fonctionnelle, dans un
constructeur au super-constructeur qu’il appelle (via `this(...)` aussi), et
depuis une classe à ses
supertypes, la superclasse d’abord et chacun nommé par son type (jamais
`java.lang.Object`, comme dans IntelliJ). Sur une classe anonyme elle-même (son
en-tête,
du nom du type jusqu’à son `{`, ou un champ qu’elle contient), elle ouvre le
type que la classe instancie, y compris pour un type imbriqué écrit avec `<>`,
comme
`new Outer.Mid.Sink<>() {…}` ou un `Map.Entry` importé. Un commentaire juste
au-dessus d’une
méthode, Javadoc ou `//`, compte comme celui de la méthode. Plusieurs cibles
ouvrent un sélecteur,
et la commande fonctionne de la même façon dans un onglet de source de bibliothèque.

Le sous-menu ne change pas les actions qu’un serveur fournit. Un
serveur complet en propose jusqu’à huit. Les regrouper garde couper, copier,
coller
et les suggestions d’orthographe près du haut du menu, et indique que des
entrées comme « Aller à la définition » viennent du serveur de langage.

Quand une implémentation se trouve dans le JDK ou une dépendance, Aller à
l’implémentation
liste toutes les implémentations dans un sélecteur, chacune avec son package et
une classe imbriquée sous son propre nom (`AbstractList.SubList`), et ouvre celle
que vous choisissez comme
source en lecture seule.

**Rechercher les références** et Aller à l’implémentation listent plusieurs
résultats dans une fenêtre d’outils **Références** consultable (`tool.references`),
regroupés par fichier avec une ligne et un
aperçu ; un résultat unique y saute directement. Quand le fichier a un onglet
ouvert, l’aperçu est la ligne de la référence avec la coloration syntaxique de
l’éditeur, dans
le thème de couleurs actif de l’éditeur ; pour un fichier sans onglet, la ligne
est lue sur le disque en arrière-plan et affichée un instant plus tard.
L’en-tête de chaque fichier nomme son
dossier, pour distinguer deux `Main.java` dans des packages différents, le résumé
nomme ce qui a été cherché (« 5 références à area dans 4 fichiers »), et une
référence
qui écrit le symbole (une affectation, `+=`, `++`) est marquée **(écriture)**. La
déclaration elle-même n’est pas listée, donc Rechercher les références sur un
symbole inutilisé indique
qu’il n’y en a aucune. Une requête qui échoue ou expire le dit au lieu
d’afficher « Aucune
référence ».

**Aller au symbole dans l’espace de travail** ouvre une recherche en direct sur
tous les symboles du
projet, méthodes comprises, avec les types du JDK et des bibliothèques après
ceux du projet,
étiquetés avec leur module ou leur jar. Quand le serveur envoie ses résultats au
fur et à mesure qu’il les trouve
(c’est le cas de Pyright), la liste se remplit pendant que la recherche tourne
encore, et la
ligne sur laquelle vous vous êtes placé reste sélectionnée. Avec un serveur Java
en cours d’exécution,
[Rechercher partout](/docs/navigation#search-everywhere) liste aussi ces classes
de bibliothèque, dans le même ordre. Quand aucun serveur ne tourne, le propre
[index des symboles du projet](/docs/code-navigation#go-to-symbol-in-project)
d’Editora répond à la
même question.

**Aperçu de la définition** montre la définition par-dessus l’éditeur au lieu de
vous y emmener, en laissant votre position, le défilement et le nombre d’onglets
tels qu’ils étaient ; Enter
confirme le vrai saut. **Aller à la définition dans un panneau** place la
définition dans
un nouveau groupe d’éditeurs à côté du code qui y faisait référence. Les deux
sont décrits dans
[Navigation dans le code](/docs/code-navigation).

**Les définitions dans les bibliothèques fonctionnent aussi.** Une définition
Java qui se trouve dans le
JDK ou une dépendance est récupérée auprès du serveur et ouverte dans un onglet
en lecture seule et coloré, sur la déclaration, pas au début de sa Javadoc.
Dans cet
onglet, le serveur de langage continue de fonctionner : Aller à la définition,
le survol, Rechercher les références
(qui trouve les appels de votre projet), Aller à l’implémentation, à la
définition du type et à la
déclaration, Aperçu de la définition et les deux hiérarchies, plus loin dans une
autre classe de bibliothèque
ou de retour dans votre propre code. Aperçu de la définition sur un membre de
bibliothèque montre sa
source dans la fenêtre d’aperçu au lieu d’ouvrir un onglet.

**La hiérarchie des appels et la hiérarchie des types** s’ouvrent dans une
fenêtre d’outils **Hiérarchie**. La hiérarchie des appels
montre qui appelle la méthode sous le curseur, ou ce qu’elle appelle (basculez
avec le sélecteur
Appelants / Appelés) ; un membre appelé plus d’une fois est une seule ligne avec
son nombre, comme dans `append(String) ×2`. La hiérarchie des types montre les
supertypes et
sous-types d’un type, et sur une interface elle s’ouvre sur les sous-types, ses
implémentations.
Chaque niveau est récupéré auprès du serveur quand vous le dépliez, et Enter ou
un
double-clic saute à n’importe quelle entrée, y compris une entrée du JDK ou d’une
bibliothèque.

**Problème suivant** et **Problème précédent** placent le curseur sur l’erreur
suivante ou précédente du fichier, en reprenant au début à la fin (ses
avertissements quand il n’a pas d’erreur), et disent
de quoi il s’agit ; **Afficher le problème au curseur** indique le problème sous
le curseur, ou le
plus grave de sa ligne. Dans un fichier journal, ils parcourent plutôt ses
avertissements et ses erreurs
(voir [la visionneuse de journaux](/docs/log-viewer)). Les jeux de raccourcis CUA
et Sublime
les associent à F8 et Shift+F8, comme VS Code.

## Lire le code

| Fonction | Commande | Touche Emacs | Autres jeux de raccourcis |
| --- | --- | --- | --- |
| Documentation au survol | `lsp.hover` | `C-c h` | VS Code : Ctrl+K Ctrl+I ; IntelliJ : Ctrl+Q |
| Aide à la signature | `lsp.signatureHelp` | `C-c l s` (aussi automatique) | VS Code : Ctrl+Shift+Space ; IntelliJ : Ctrl+P |
| Basculer les indications en ligne | `view.toggleInlayHints` | (palette) | — |
| Basculer les lentilles de code | `view.toggleCodeLens` | (palette) | — |

La **documentation au survol** s’ouvre dans une fenêtre contextuelle au curseur.
Une longue documentation, comme la
page de manuel que bash-language-server affiche pour une commande comme `ls`,
défile à l’intérieur d’une
fenêtre contextuelle qui ne dépasse pas une partie de la fenêtre. **Page Down**
et **Page Up** la font défiler
au clavier (et `C-v` / `M-v` dans le jeu de raccourcis Emacs) ; Escape la ferme.
Une page de manuel dispose de ses 80 colonnes entières.

![Une fenêtre de survol au-dessus de discountFor dans Shelf.java montrant la signature Discount com.example.shelf.Pricing.discountFor(Item item), sa Javadoc et son paramètre](/screenshots/docs/lsp-hover.png "Documentation au survol : la signature et la Javadoc au curseur.")

L’**aide à la signature** affiche la liste des surcharges du serveur quand vous
tapez `(` ou `,` dans un
appel : la signature active avec le paramètre courant mis en évidence, un
compteur de surcharges *n/m*,
et la documentation de la signature (pour Java, la Javadoc de la méthode,
précédée du texte `@param` du paramètre courant). Elle suit votre saisie au fur
et à mesure que
les arguments sont entrés, reste ouverte sur les appels multilignes, et vous
permet de passer
d’une surcharge à l’autre avec `lsp.nextSignature` et `lsp.previousSignature`. Elle
se ferme quand le curseur quitte l’appel, sur Escape, ou au défilement. Les
appels sans argument déjà terminés et les références de méthode n’ouvrent pas de
fenêtre de signature
inutile.

Les **indications en ligne** sont les annotations du serveur pour les noms de
paramètres et les types inférés,
dessinées en italique gris dans le texte, à la position qu’elles décrivent. Elles
sont **désactivées par
défaut** ; activez-les dans la carte **Fonctions du serveur de langage** de
Paramètres →
Complétion ou avec `Toggle Inlay Hints`. Une indication garde l’espace que le
serveur
demande, donc le type d’une lambda se lit `String s ->`. Survoler une indication
montre ce que le
serveur en dit (rust-analyzer et le serveur TypeScript y expliquent un type),
et un Ctrl-clic (Cmd-clic sous macOS) sur une indication dont le serveur
localise le type mène à la définition de ce type. Une indication que le serveur
peut écrire dans le
code (le `: i32` de rust-analyzer après un `let`, les annotations de type de
basedpyright) le signale au survol : double-cliquez dessus et elle devient du
texte, en une seule étape d’annulation. Par
défaut, une indication de nom de paramètre
n’apparaît que là où l’argument est un littéral ; **LSP : Définir le filtre des
indications en ligne**
(`lsp.setInlayHintMode`) bascule entre ce mode et des indications sur tous les
arguments. Les indications de type ne sont jamais filtrées ; en Java,
elles montrent le type inféré d’un `var` et des paramètres d’une lambda. Les
arguments
nommés seulement par un numéro (`List.of(e1: 1, e2: 2)`) n’ont pas d’indication.
Elles ne coûtent rien
quand elles sont désactivées. Tous les serveurs ne les fournissent pas ; Pyright,
par exemple, non. Activer les indications
en ligne dans un tel fichier le signale dans la barre d’état (*Les indications
en ligne sont activées, mais
Pyright n’en donne aucune pour ce fichier.*), et **Définir le filtre des
indications en ligne** indique qu’il n’y a
rien à filtrer au lieu d’ouvrir sa liste. Activer **Affichage :
Activer/désactiver la coloration
sémantique** (`view.toggleSemanticHighlight`) donne le même avertissement
quand le serveur du fichier n’envoie pas de jetons sémantiques, et le fichier
garde les couleurs
de sa grammaire.

Les **lentilles de code** sont les nombres de références et d’implémentations du
serveur, dessinés
après une déclaration (`3 references`, `2 implementations`). Une lentille
s’allume
sous le pointeur, et un clic ouvre ce qu’elle compte. Une lentille de références
ouvre toujours
la fenêtre d’outils **Références** avec sa première ligne sélectionnée, y compris
pour une
seule référence et pour `0 references`, qui montre la liste vide. Une
lentille d’implémentations lance Aller à l’implémentation. Quand une déclaration
a plus
d’une lentille, une courte liste demande laquelle. Elles sont **désactivées par
défaut**,
car chaque nombre est une recherche sur le serveur ; activez-les dans Paramètres →
Complétion (« Lentilles de code ») ou avec `view.toggleCodeLens` (**Affichage :
Basculer les lentilles de code**). Les activer dans un fichier dont le serveur
n’en donne aucune, comme un fichier
Python sous Pyright, le signale dans la barre d’état.

La **mise en évidence des occurrences** ne demande aucune commande : laissez le
curseur sur un symbole et
chaque occurrence dans le fichier reçoit un léger fond coloré, les écritures
(affectations) étant teintées
plus chaud que les lectures. Elle est sémantique plutôt que textuelle, donc un
`x` local ne
fait pas s’allumer un champ `x` sans rapport, et elle disparaît dès que le
curseur bouge.

Les **diagnostics** apparaissent sous forme de soulignements ondulés dans le
texte, dans la fenêtre d’outils **Problèmes**
(`M-8`), et comme marques sur la minicarte et la barre de défilement. Une
indication (le niveau
« style » de ShellCheck, par exemple) est dessinée en fine ligne pointillée
plutôt qu’en soulignement ondulé complet, le code que le serveur marque comme
inutilisé, comme une variable que rien ne lit,
est dessiné estompé, et un appel que le serveur marque comme obsolète est barré.
Ces marques d’inutilisé et d’obsolète ne sont pas listées dans la fenêtre
Problèmes ni
comptées par le compteur de problèmes.

![Shelf.java avec un soulignement ondulé rouge sous une erreur de type à la ligne 44, un marqueur rouge dans la gouttière, le compteur de problèmes en haut à droite de l’éditeur indiquant 1, et la fenêtre d’outils Problèmes en dessous : 1 problème dans 1 fichier, regroupé sous Java et Shelf.java](/screenshots/docs/lsp-problems.png "Diagnostics : un soulignement ondulé dans l’éditeur, un compteur en haut à droite, et la fenêtre Problèmes avec la liste.")

Le **compteur de problèmes** en haut à droite de l’éditeur affiche les erreurs
et les avertissements du fichier, et un nombre atténué de notes (informations et
indications, comme
les conseils de ShellCheck sur les guillemets). La coche verte signifie que le
serveur n’a trouvé aucun
problème. Tant que le serveur n’a pas
vérifié le fichier, il affiche **Analyse…** (pour Java, jusqu’à ce que le projet
soit chargé,
et de nouveau après un redémarrage), et **Non vérifié** quand le projet du
fichier n’a pas été
importé. Ses flèches mènent au problème précédent et au suivant dans ce
fichier, notes comprises, et un clic sur les nombres affiche ou masque Problèmes.
Tant que
la fenêtre Problèmes est ouverte, ses flèches et **Problème suivant** / **Problème
précédent** y sélectionnent aussi le problème qu’ils atteignent, et le focus
reste dans l’éditeur. Il se masque quand le volet de
code est plus étroit que 520 pixels. Quand le curseur s’arrête sur une ligne où
le
serveur peut **corriger une erreur**, une **ampoule** rouge avec un `!` apparaît
dans la
gouttière ; une ampoule ambre signale d’autres actions rapides, y compris les
correctifs d’un avertissement.
Cliquez dessus pour la liste qu’affiche **Actions de code** (`C-c l a` dans
Emacs, `Ctrl+.` dans les
autres jeux de raccourcis, aussi `Alt+Enter` dans IntelliJ), pour sa propre ligne.
Les refactorisations, les actions de source et Add Javadoc, qu’un serveur propose
presque
partout, n’allument aucune ampoule, et l’ampoule disparaît dès que vous modifiez
sa ligne. Dans un
panneau divisé, elle ne s’affiche que dans la vue où vous tapez ; un onglet où
vous revenez la
garde ; et ses couleurs viennent du thème de l’éditeur (dans Summer Dark, Navy
Dark, Fall
Dark et Blacky, dont l’accent est le jaune des signets, l’ampoule des actions
rapides prend
la couleur du texte). Les deux
peuvent être désactivées dans Paramètres → Complétion → Fonctions du serveur de
langage.
La **complétion** est fusionnée dans
la fenêtre d’[autocomplétion](/docs/languages#autocomplete), qui garde chaque
ligne que le
serveur envoie (`os.` en Python liste tous les membres du module). Quand le
serveur n’a pas répondu après 300 ms, ce qui peut arriver avec Pyright sur un
très gros fichier,
la fenêtre montre les lignes qu’Editora a sans lui, avec **En attente de
Pyright…**
(ou le nom du serveur du fichier) en dessous, et la réponse du serveur les
remplace
quand elle arrive. La fenêtre d’outils **Structure**
construit son plan à partir des symboles de document du serveur, avec les vrais
types, des icônes par type et les signatures des méthodes. Un serveur qui liste
ses symboles
à plat, comme bash-language-server, les voit imbriqués sous la fonction qui
les contient, et une variable affectée plusieurs fois dans une même portée est
listée
une seule fois. Dans un `pom.xml`, le plan nomme ce que le serveur XML ne liste
que par
élément : un `dependency`, `plugin`, `exclusion` ou `extension` par son
`groupId:artifactId`, et un `profile`, `execution`, `repository` ou
`pluginRepository` par son `id`, donc cinq lignes « dependency » deviennent une
liste dans laquelle vous pouvez
choisir.

Chaque ligne de la fenêtre Problèmes se termine par le code de la règle quand le
serveur en donne
un, par exemple `[SC2086]` (mais pas les identifiants numériques de problèmes de
jdtls, qui ne mènent
nulle part). Faites un clic droit sur une ligne pour **Ouvrir la documentation
de la règle**,
qui ouvre la page de la règle (ShellCheck relie chaque code à son wiki), et
**Copier le code**, qui place le code dans le presse-papiers.

La complétion Java réagit immédiatement après un accès à un membre et commence
la complétion
des identifiants après une courte pause. Sa fenêtre de documentation montre la
Javadoc de l’élément ;
les **types exclus** dans la carte Fonctions du serveur de langage (la liste de
vscode-java,
`sun.*`, `com.sun.*`, `jdk.*` et autres, plus `java.awt.*` par défaut) ne sont
pas
proposés, importés ni listés par Aller au symbole et Rechercher partout ; les
méthodes statiques de JUnit et de Mockito
comme `assertEquals` et `mock` sont proposées sans import, qui
est alors ajouté ; et dans un argument ou une affectation, elle propose aussi une
chaîne d’appels qui
donne le type attendu, comme `Collectors.toList()` à l’intérieur de `collect(`. La
liste compare ce que vous tapez au nom, pas à la liste des paramètres. Enter et
Tab acceptent l’élément sélectionné sans
insérer en plus un saut de ligne ou une indentation ; les listes de résultats
complètes se filtrent localement,
et les requêtes obsolètes sont annulées pendant que vous continuez à taper. Les
surcharges restent
distinctes, les caractères de validation et les plages du serveur sont respectés,
et la complétion de
méthode réutilise les parenthèses déjà présentes dans le fichier avant de
demander l’aide à la signature. Les imports automatiques peuvent suivre sans
risque une saisie continue et restent groupés avec
la complétion pour l’annulation et le rétablissement ; une réponse qui ne peut
plus être recalée est
abandonnée au lieu de toucher un texte plus récent.

La **complétion selon le type** (Édition → Complétion selon le type ;
Ctrl+Shift+Space dans les
jeux de raccourcis IntelliJ) ouvre la liste avec seulement ce qui correspond au
type que le code attend
au curseur, et la barre d’état nomme ce type. Editora lit le type depuis :

- une déclaration (`String s = `) ;
- une affectation, avec le type sous lequel le nom a été déclaré ;
- `return`, avec le type de retour de la méthode ;
- une condition (`if (`, `while (`, après `&&`, `||` ou `!`), qui attend
  `boolean` ;
- l’argument d’un appel, avec le paramètre que montre l’aide à la signature, dans
  chaque surcharge que l’appel pourrait viser : `System.out.println(` propose un
  `int` aussi bien qu’un
  `char[]`, et la barre d’état nomme les autres types.

La variable de type d’une méthode générique prend le type que la ligne déclare,
comparé
au type de retour de la méthode : `List<String> l = List.of(` attend un `String`,
et `String[] a = names.toArray(` un `String[]`. À l’intérieur de l’argument d’un
autre appel
(`names.contains(requireNonNull(`), elle reste ouverte.

La liste garde les champs, les variables et les méthodes d’un type qui
convient, `null` pour
un objet, et `true` et `false` pour un booléen. Après `new`, elle garde les
classes qui implémentent le type (`ArrayList` pour un `List`). Une classe à vous
qui implémente ou étend le type attendu reste aussi, parce que jdtls la classe
comme une correspondance. Là où le code n’attend aucun type particulier, la
liste complète s’ouvre et
la barre d’état le signale.

Les **suggestions en ligne** (texte fantôme) viennent d’un serveur qui en
propose, comme
le serveur de langage Copilot (LSP 3.18 `textDocument/inlineCompletion`). Après
une
courte pause dans la saisie, la suggestion du serveur apparaît en texte atténué
au
curseur ; une suggestion sur plusieurs lignes affiche ses autres lignes sous la
ligne du curseur,
par-dessus les lignes qui s’y trouvent, jusqu’à ce qu’elle soit acceptée ou
écartée. Rien n’en est dans le
fichier tant que vous ne l’acceptez pas : l’enregistrement, l’annulation et les
problèmes ne sont pas touchés.

| Action | Commande | Touche |
| --- | --- | --- |
| Accepter la suggestion | — | Tab |
| L’écarter | — | Escape |
| Accepter son mot suivant | `edit.inlineCompletion.acceptWord` | Ctrl+Right (macOS : Option+Right) |
| Suggestion suivante / précédente | `edit.inlineCompletion.next` / `.previous` | Alt+] / Alt+[ |
| Demander tout de suite | `edit.inlineCompletion` | Jeux de raccourcis VS Code : Alt+\ |
| Les activer ou les désactiver | `view.toggleInlineCompletion` | (palette) |

Tab n’accepte que pendant qu’une suggestion est affichée ; sinon, il indente,
développe un
extrait ou prend la ligne de la liste de complétion comme avant. Avec la liste de
complétion
ouverte, sa ligne est envoyée avec la requête et la liste garde Tab et Enter. Le
texte que vous tapez qui
correspond à la suggestion laisse le reste affiché ; tout autre texte l’écarte,
et chaque
frappe annule la requête en cours. Une suggestion acceptée remplace le texte
que le serveur dit réécrire (un `)` fermé automatiquement, recouvert tant que le
texte fantôme
est affiché), se développe comme un extrait quand c’en est un, puis lance la
commande de suivi du serveur. En mode Vim, elle ne s’affiche qu’en mode
insertion. Désactivez-la avec
**Suggestions en ligne (texte fantôme) du serveur de langage** dans Paramètres →
Complétion ; tant qu’un serveur du fichier en propose, elles remplacent là
l’[autocomplétion en ligne par IA](/docs/ai).

La fenêtre Problèmes a un sélecteur **Fichiers ouverts / Projet entier**
(`lsp.toggleProjectProblems`), plus une commande **Compiler le projet**
(`lsp.buildWorkspace`) qui recompile le projet Java et la remplit ; elle indique
quand la compilation a trouvé des erreurs. Avec **Fichiers ouverts**
sélectionné, les problèmes ne viennent que
des fichiers que vous avez ouverts, donc une erreur de compilation dans un
fichier auquel vous n’avez pas touché n’est
pas listée. Fichiers ouverts est le paramètre par défaut, donc la fenêtre n’en
liste davantage que si vous le demandez.
Avec **Projet entier** sélectionné, enregistrer un fichier Java lance une
compilation
incrémentale silencieuse, donc une erreur dans un fichier fermé disparaît une
fois sa cause corrigée.
Avec Fichiers ouverts, la même compilation se lance quand un autre fichier du
projet est ouvert, dans
cette fenêtre ou une autre sur le même projet, donc
un fichier qui appelle une méthode que vous venez de renommer ailleurs montre
l’erreur aussitôt.

Pour Python, **Projet entier** fait vérifier par Pyright chaque fichier Python du
projet, ouvert ou non, ce qui peut prendre un moment sur un gros projet ;
**Fichiers ouverts**
ne lui fait vérifier que les fichiers ouverts. **Compiler le projet** sur un
fichier Python bascule
Problèmes sur Projet entier et le signale dans la barre d’état.

Un serveur de langage qui rapporte tout son projet à la demande (les diagnostics
d’espace de travail
de LSP, proposés par des serveurs comme basedpyright, vtsls et Roslyn) remplit
**Projet entier** de la même façon : les fichiers sont listés au fur et à mesure
que le serveur les vérifie,
un enregistrement redemande ce qu’il a modifié, et **Compiler le projet** sur
l’un de ses fichiers
lui redemande tout. Un fichier ouvert garde les problèmes que le serveur donne
pour son texte
actuel. Au plus 5 000 fichiers avec des problèmes sont listés par serveur.

Les problèmes du projet plutôt que d’un fichier, comme une version du JDK que le
build
attend et que la machine n’a pas, sont signalés après l’import d’un projet Maven
ou Gradle : indiqués dans la ligne d’état, et listés dans Problèmes quelle que
soit la
portée.

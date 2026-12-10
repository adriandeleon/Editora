---
title: Édition
description: "Curseurs multiples, indentation automatique, correspondance des parenthèses, commentaires et les petites opérations sur le texte."
source: 50d95a4fcc89
---

L’éditeur a des numéros de ligne, une marge de repli, une minicarte et la mise en surbrillance de la ligne
courante. L’essentiel de l’aide à l’édition est automatique ;
le reste est à une commande de distance. Voir la liste complète sur la page [Commandes](/commands).

## Plusieurs curseurs

Modifiez plusieurs endroits à la fois, à la manière de VS Code.

![Shelf.java avec toutes les occurrences de Item sélectionnées à la fois : chaque occurrence surlignée avec son propre curseur, tout au long de la liste d’exemple et dans les méthodes en dessous](/screenshots/docs/multiple-cursors.png "Sélectionner toutes les occurrences transforme chaque Item du fichier en curseur.")

- **Ajouter un curseur à l’occurrence suivante** de la sélection
  (`edit.addCaretNextOccurrence` : `Ctrl+D` dans les raccourcis VS Code et Sublime,
  `⌘D` sous macOS ; `Alt+J` dans IntelliJ, `Ctrl+G` sous macOS), ou **au-dessus** /
  **en dessous** de la ligne courante (`edit.addCaretAbove` / `Below` : `Ctrl+Alt+Up` /
  `Down` dans les raccourcis VS Code et Sublime, `⌥⌘↑` / `⌥⌘↓` sous macOS). Les
  raccourcis Emacs et CUA les laissent à la palette.
- **Sélectionner toutes les occurrences** (`edit.selectAllOccurrences` : `Ctrl+Shift+L` dans les
  raccourcis VS Code, `Alt+F3` dans Sublime, `Ctrl+Cmd+G` dans Sublime sous macOS) transforme chaque
  occurrence de la sélection, ou du mot sous le curseur, en curseur, d’un
  coup. La correspondance est littérale et sensible à la casse.
- **Ignorer une occurrence** (`edit.skipOccurrence` : `Ctrl+K Ctrl+D` dans les raccourcis VS Code
  et Sublime) déplace la sélection la plus récente vers l’occurrence suivante
  au lieu d’en ajouter une, pour que vous puissiez passer une correspondance dont vous ne voulez pas. Elle reprend
  au début une fois la fin atteinte et saute les occurrences que d’autres curseurs tiennent déjà.
- **Retirer le dernier curseur ajouté** (`edit.undoLastCaret` : `Ctrl+U` dans les raccourcis VS Code
  et Sublime, `Alt+Shift+J` dans IntelliJ) retire le curseur que vous avez ajouté
  le plus récemment, puis celui d’avant. Le curseur principal n’est jamais retiré.
- **Diviser la sélection en lignes** (`edit.splitSelectionIntoLines` :
  `Ctrl+Shift+L` dans les raccourcis Sublime, et dans le menu Édition) transforme une sélection
  en une sélection par ligne couverte, chacune contenant la partie sélectionnée de cette ligne.
  Une sélection qui se termine tout au début d’une ligne laisse cette ligne de côté.
- **Ajouter des curseurs en fin de ligne** (`edit.addCaretsToLineEnds` : `Shift+Alt+I` dans les
  raccourcis VS Code et CUA, `Alt+Shift+G` dans IntelliJ) place un curseur nu à la
  fin de chaque ligne sélectionnée, prêt à ajouter du texte à toutes.
- Depuis la barre de recherche, **Alt+Enter** (`find.selectAllMatches`) fait de même pour
  chaque correspondance de la requête courante et ferme la barre : ce sont donc les bascules de casse,
  d’expression régulière et de mot entier de la requête qui décident de ce qui reçoit un curseur.
- **Alt-glisser** pour faire une sélection en colonne ou en bloc.
- Tapez, et la modification se répercute à chaque curseur. Annuler défait une suite de frappes à
  tous les curseurs en une seule étape, comme avec un seul curseur. **Esc** revient
  à un seul curseur.
  Les sélections qui se rejoignent quand vous les étendez fusionnent en une seule.
- Avec plus d’un curseur, les aides prévues pour un seul curseur s’effacent : Enter insère un
  simple saut de ligne sans indenter, les parenthèses et guillemets ne se ferment pas automatiquement, et une
  parenthèse fermante tapée n’est pas ramenée à l’indentation de son bloc. Revenez à un seul
  curseur (**Esc**) pour les retrouver.

Sous macOS, les raccourcis VS Code et Sublime utilisent `Cmd` là où ces listes indiquent `Ctrl`
(`Cmd+D`, `Cmd+K Cmd+D`, `Cmd+U`, `Cmd+Shift+L`). Les raccourcis Emacs laissent toutes
ces commandes à la palette.

Les combinaisons de déplacement se répercutent aussi : `C-f`, `C-b`, `C-n`, `C-p`, `C-a`, `C-e`, `M-f` et
`M-b` déplacent chaque curseur, comme les flèches. Les déplacements par document, paragraphe, phrase et
page restent sur le curseur principal. Les curseurs multiples peuvent être désactivés avec
**Activer les curseurs multiples et la sélection en colonne** (Paramètres → Éditeur → Édition),
et ils sont désactivés en mode interface simple.

## Indentation automatique

**Enter** fait ce qu’il faut selon le langage : il garde l’indentation de la ligne courante,
ajoute un niveau après une ouverture de bloc (accolades, un `:` final en Python ou en YAML,
`do` / `then` en shell, une balise ouvrante en XML ou en HTML), et sépare une paire correspondante
en un bloc indenté avec la fermeture descendue en dessous. Taper une fermeture comme
`)`, `]`, `}`, ou un mot-clé comme `end` / `fi` / `done` réaligne la ligne sur son
ouverture. Dans le `<script>` ou le `<style>` d’une page HTML, Enter suit les règles
d’accolades du code qui s’y trouve : il indente après `{`, et une `}` tapée s’aligne sur son
ouverture. Enter entre `<style>` et `</style>` place la balise de fin sur sa propre ligne,
et Tab dans `<pre>` ou `<textarea>` garde la ligne telle qu’elle est écrite (voir
[HTML](/docs/html#comments-and-indentation)).

Dans les langages à accolades (JavaScript, TypeScript, Java, C, Go et les autres), Enter
suit aussi ces formes :

- **Corps de `case`.** Après une étiquette `case …:` ou `default:`, le corps est
  indenté. Une nouvelle étiquette tapée au niveau du corps revient au niveau de
  l’étiquette du dessus.
- **En-têtes sans accolades.** L’unique instruction sous un `if (…)`,
  `for (…)`, `while (…)` ou `else` sans accolades est indentée, et la ligne suivante revient
  au niveau de l’en-tête.
- **Listes d’arguments ouvertes.** Après `foo(a,`, l’argument suivant est indenté, et
  après la ligne qui ferme l’appel (`b);`), la ligne suivante revient au niveau de
  l’instruction.
- **Chaînes d’appels.** Une ligne qui commence par `.` continue l’instruction du dessus,
  comme `.then(…)` sous `return fetch(url)`, et la ligne qui suit la fin de la chaîne
  revient à la première ligne de la chaîne.
- **Commentaires de documentation.** Enter dans un commentaire `/** … */` (JSDoc, Javadoc) commence
  la nouvelle ligne par ` * `. Enter juste après un nouveau `/**` ajoute aussi le
  ` */` fermant en dessous.
- **Balises JSX.** Dans les fichiers JavaScript, JSX et TSX, Enter après une balise ouvrante
  comme `<div className="x">` indente la ligne suivante d’un niveau. Enter entre
  `<div>` et `</div>` place le curseur sur une ligne indentée, avec la balise fermante
  en dessous à l’indentation de la balise ouvrante. Les fragments (`<>` et `</>`) fonctionnent de la même
  façon.

Le **retour arrière intelligent** efface l’indentation d’une ligne en une seule pression. Sur une ligne vide
indentée automatiquement, un seul Backspace revient à la fin de la ligne
précédente. En Python et en YAML, où l’indentation fait partie de la syntaxe, Backspace dans
l’indentation retire plutôt un niveau d’indentation et ne joint jamais la ligne du dessus.
L’unité d’indentation (tabulations ou espaces) est déduite du fichier, largeur comprise :
un fichier à 2 espaces obtient Tab, Enter et Shift-Tab à 2 espaces, quoi que dise le paramètre
de taille de tabulation. Un fichier qui n’a encore rien d’indenté, comme un nouveau fichier, prend
l’unité propre à son langage : 2 espaces en JavaScript, TypeScript, JSON et YAML, la
taille de tabulation ailleurs. Une règle d’indentation de `.editorconfig`, ou un **Style d’indentation** réglé sur
espaces ou tabulations, passe toujours en premier. Un caractère de tabulation est dessiné à la taille
de tabulation configurée (le paramètre ou `.editorconfig`), 4 colonnes par défaut.

### Scripts shell

Dans un script shell (les fichiers qui comptent comme tels sont décrits dans
[Langages](/docs/languages#shell-scripts)), l’indentation vient de la structure
du script, et non de la forme d’une seule ligne. Editora lit les guillemets et les `$( … )` qui s’étendent sur plusieurs lignes, les commentaires,
les here-documents et les blocs à mots-clés (`if … fi`, `for` / `while` / `until` /
`select … done`, `case … esac`, `{ … }` et `( … )`). Un mot-clé ne compte que là où
le shell le traite comme tel, au début d’une commande : `echo what to do`
n’ouvre donc rien.

- Un corps est indenté d’un niveau de plus que la ligne où commence son instruction : après
  `then`, `do`, `else`, `case … in`, un `{` ou un `(`, et un motif de case comme
  `start|run)`.
- Dans un élément de `case`, `;;` (ou `;&`, `;;&`) reste au niveau du corps de l’élément,
  la disposition qu’utilisent shfmt et le guide de style shell de Google. La ligne suivante revient
  au niveau du motif.
- `fi`, `else`, `elif`, `done` et `esac` s’alignent sur la ligne qui a ouvert
  leur bloc. L’ouverture est trouvée par correspondance : une condition coupée sur plusieurs lignes ou un
  `$( … )` entre les deux ne la fait donc pas dévier. `done=false` est une affectation, et non
  une fermeture.
- Dans un here-document, rien n’est réindenté, car le corps est une donnée. Quand
  **Enter** termine la ligne du délimiteur (`EOF`), son indentation est retirée, car
  bash ne termine `<<EOF` que sur un délimiteur non indenté (`<<-EOF` garde les tabulations). La
  ligne suivante revient au niveau de la ligne `cat <<EOF`.
- **Tab** dans les espaces en début de ligne suit les mêmes règles.
- **Tab** ou **Indenter les lignes** sur une sélection décale ses lignes mais laisse le
  shebang, le texte d’un here-document et son délimiteur là où ils sont (un
  here-document `<<-` ne se déplace que par tabulations), car les déplacer changerait ce que
  fait le script.

Quand le serveur de langage est désactivé, l’autocomplétion dans un script shell propose les noms de fonctions et de
variables propres au script après les extraits, et seulement les variables après
`$` ou `${`. Quand le [serveur Bash](/docs/shell#language-server) est activé, l’autocomplétion
vient du serveur, et les extraits shell d’Editora restent dans la liste.

Les blocs shell se [replient](/docs/navigation#folding) aussi : les fonctions (à partir de la ligne
qui porte leur nom), les groupes `{ }`, `if … fi`, les boucles, `case … esac` et chaque élément de
case, les `( )` et `$( )` sur plusieurs lignes, et les here-documents. Le défilement collant épingle les
mêmes blocs. Un double-clic prend en entier un mot shell à trait d’union, comme
`--long-flag`, `my-func` ou `a-b` dans `a-b.sh`.

Un script aux fins de ligne Windows (CRLF) ou avec une marque d’ordre des octets reçoit une notification
au-dessus de l’éditeur, qui le convertit. Voir
[EditorConfig](/docs/editorconfig#shell-scripts).

### Python

Dans un fichier Python, Enter suit la structure propre à Python : un bloc tapé ligne
par ligne sort donc imbriqué comme Python le lit :

- Après une ligne qui se termine par `:`, la ligne suivante prend un niveau de plus, mesuré depuis
  la ligne où commence l’instruction. Le corps d’un
  `if (this_is_one_thing and` / `that_is_another_thing):` coupé sur deux lignes va un niveau au-delà
  du `if`, et non au-delà de la ligne de continuation.
- Après `return`, `pass`, `raise`, `break` ou `continue` en fin de ligne,
  Enter recule d’un niveau, car plus rien ne s’exécute dans ce bloc.
- Taper le `:` de `else`, `elif …`, `except …`, `finally` ou `case …` déplace
  la ligne vers l’instruction à laquelle elle appartient : le `if`, `for`, `while` ou `try` d’un
  `else`, le `try` d’un `except` ou d’un `finally`, le `case` précédent. Un
  `finally` placé après un `if`/`else` dans le corps du `try` va quand même vers le `try`.
- Une clause sans rien au-dessus avec quoi s’aligner reste là où vous l’avez tapée. Le
  premier `case` sous un `match` reste un niveau à l’intérieur du `match`, et Enter à
  la fin d’une ligne `case` déjà bien placée la laisse là.
- Dans une parenthèse ouverte qui termine sa ligne, la ligne suivante est décalée d’un niveau.
  Quand un argument suit la parenthèse (`result = some_function(arg_one,`), la
  ligne suivante s’aligne sur cet argument, comme le montre la PEP 8. Après la parenthèse
  fermante, la ligne suivante revient à l’indentation de l’instruction.
- Un `\` final continue l’instruction un niveau plus loin.
- Dans une docstring ou une autre chaîne à triples guillemets, Enter garde l’indentation propre
  à la ligne. Enter entre un `"""` ouvrant et son `"""` fermant place le
  curseur sur une ligne indentée à part, avec les guillemets fermants en dessous.
- Les guillemets dans les `{ }` d’une f-string sont lus comme du code : une f-string qui
  réutilise son propre guillemet (`f"{d["key"]}"`) ne fait donc pas dévier l’indentation.
- **Tab** dans les espaces en début de ligne indente la ligne là où Enter l’aurait
  placée.
- Backspace dans l’indentation retire un niveau.

La taille d’indentation est devinée à partir des lignes qui commencent une instruction : les
indentations suspendues des appels et des signatures coupés sur plusieurs lignes ne font donc pas passer un fichier à 4 espaces pour un
fichier à 8 espaces.

Un fichier qui mélange tabulations et espaces d’une façon que Python rejette avec une `TabError`
le signale dans la barre d’état : le segment d’indentation affiche `Tab 4 · mixed indent` dans
la couleur d’avertissement, et son infobulle nomme la ligne à corriger.

**Restreindre à la fonction** (`C-x n d`) dans un fichier Python restreint au `def`
ou à la `class` le plus intérieur autour du curseur, avec ses décorateurs, comme le fait le python-mode d’Emacs.
**Aller : Début de la définition** et **Aller : Fin de la définition** (`C-M-a`, `C-M-e`) utilisent la
même règle.

Les blocs Python se [replient](/docs/navigation#folding) selon l’indentation, avec ou sans
serveur de langage. Une instruction qui se termine par `:` se replie sur son corps, et une
instruction qui s’étend sur plusieurs lignes (un appel coupé, une liste ou un dict sur plusieurs lignes, une
docstring) se replie sur ses propres lignes. Un commentaire au niveau du bloc lui-même ne
le termine pas. Le défilement collant épingle les mêmes blocs.

## Parenthèses et guillemets

Taper `(`, `[`, `{`, `"`, `'` ou `` ` `` insère la fermeture correspondante et garde
le curseur entre les deux. Tapez la fermeture quand elle est déjà à côté du curseur et
Editora la tape par-dessus. Tapez une ouverture avec une sélection et elle entoure la
sélection. Backspace dans une paire vide supprime les deux moitiés. Une parenthèse ne se complète
que là où sa fermeture peut se placer : avant une espace, une parenthèse fermante, un
séparateur (`;`, `:`, `.`, `,`, `=`, `>`), un guillemet, ou en fin de ligne.
Taper `(` juste avant `foo` donne `(foo`, pour que vous puissiez taper la fermeture là où elle
doit aller. C’est vrai dans tous les langages. Les guillemets ne sont pas complétés à côté d’un caractère
de mot : l’apostrophe de `don't` est donc laissée telle quelle. Chaque fois que le curseur est
à côté d’une parenthèse, celle-ci et sa correspondante sont mises en surbrillance.

En Python, un guillemet après un préfixe de chaîne se complète aussi (`f`, `r`, `b`, `u`, `t`, et
les paires comme `rb` ou `fr`) : `f'` donne donc `f''`. Le troisième guillemet de `"""` ou
`'''` ajoute les triples guillemets fermants, avec le curseur entre les deux. Un accent grave
ne fait pas partie de la syntaxe Python : il n’y est donc pas complété.

Dans une balise ouvrante HTML, taper `=` après un nom d’attribut insère les guillemets
choisis dans **Guillemets après un = tapé ou complété** (Paramètres → Éditeur →
Édition) ; voir [guillemets des attributs](/docs/html#editing-tags).

**Aller : Crochet correspondant** (`nav.matchingBracket`, `Ctrl+Shift+\` dans les raccourcis
VS Code) amène le curseur sur la parenthèse associée à celle qui est à côté de lui ; appuyez
de nouveau pour revenir. **Édition : Sélectionner jusqu’au crochet** sélectionne tout ce qui se trouve entre une
paire, les deux parenthèses comprises. La correspondance se fait sur le texte, comme la mise en surbrillance : une
parenthèse dans une chaîne ou un commentaire peut donc s’associer à la mauvaise.

### Coloration des paires de parenthèses

Indépendamment de cette mise en surbrillance, chaque `()`, `[]` et `{}` est **teinté selon sa
profondeur d’imbrication** : vous voyez ainsi à quelle profondeur vous êtes sans compter. La
mise en surbrillance montre où *cette* parenthèse se ferme et la couleur montre sa profondeur,
et les deux se combinent sur le même caractère.

Les parenthèses dans les chaînes et les commentaires sont ignorées, car une `{` égarée dans une
chaîne décalerait sinon la couleur de toutes les parenthèses qui suivent. Six couleurs
de profondeur se succèdent en boucle, et une fermeture sans correspondance est rouge.

Activée par défaut. Désactivez-la avec **Coloration des paires de parenthèses** (Paramètres → Éditeur
→ Affichage) ou avec `view.toggleBracketColors`.

## Étendre et réduire la sélection

**Édition : Étendre la sélection** agrandit la sélection vers l’extérieur, niveau syntaxique par niveau syntaxique :
le mot, puis les parenthèses ou la chaîne qui l’entourent, la ligne, la définition englobante,
le paragraphe, le document entier. **Édition : Réduire la sélection** refait le
même chemin en sens inverse. `Shift+Alt+Right` / `Left` dans les raccourcis VS Code, CUA et
Sublime (`Ctrl+Cmd+Shift+Right` / `Left` sous macOS) ; `Ctrl+W` / `Ctrl+Shift+W` dans
les raccourcis IntelliJ (`Option+Up` / `Down` sous macOS) ; accessibles depuis la palette
partout, et sans touche dans les raccourcis Emacs.

Là où un [serveur de langage](/docs/lsp-editing#folding-and-selection) est en cours d’exécution, l’échelle
vient de la propre analyse du serveur : elle respecte donc les chaînes et les commentaires. Sans
serveur, elle se rabat sur la correspondance textuelle des parenthèses et des chaînes, qui est la
base toujours disponible.

## Commentaires

`M-;` (comment-dwim d’Emacs) commente ou décommente avec la syntaxe propre au
langage. Une seule ligne bascule un commentaire de ligne ; une sélection sur plusieurs lignes bascule un
commentaire de bloc ou de région. Il couvre `//` et `/* */`, `#`, `<!-- -->`, `--` et
les autres, en préservant l’indentation, et décommente quand le texte est déjà
commenté. Quand plusieurs lignes sont commentées, tous les marqueurs sont placés dans une même colonne,
à l’indentation de la ligne la moins indentée, pour que les marqueurs s’alignent.

**Édition : Basculer le commentaire** (`edit.toggleComment`, aussi dans le menu Édition et sous le nom
**Commenter / Décommenter** dans le menu contextuel de l’éditeur) est la même action.
Deux sortes de lignes d’un script sont laissées telles quelles, et la barre d’état dit pourquoi :

- Une ligne shebang `#!` en tête de fichier n’est pas un commentaire : elle n’est donc jamais
  basculée, dans aucun langage. Retirer son `#` casse un script shell ou Python,
  et `// #!/usr/bin/env node` casse un script Node.js. Une sélection qui
  l’inclut ne bascule que les lignes qui la suivent. (Le `#![…]` de Rust est du code, et
  se bascule comme d’habitude.)
- Le corps et le délimiteur d’un here-document sont des données. Une sélection qui entre
  dans l’un d’eux sans sa ligne `cat <<EOF` ne bascule rien, car un `#` à cet endroit
  finirait dans la sortie du script. Sélectionner toute l’instruction la commente
  comme un seul bloc, et la décommenter la restaure.

Dans un fichier INI comme `setup.cfg`, `tox.ini` ou `.flake8`, le caractère de
commentaire est celui que le fichier utilise déjà : `#` quand la plupart de ses commentaires commencent
par `#`, sinon `;`.

Un fichier `requirements.txt` de pip se commente avec `#`. Un type de fichier sans syntaxe de
commentaire, comme le texte brut, est laissé tel quel.

Dans les pages HTML, les gabarits et les fichiers PHP, la syntaxe suit l’endroit où se trouve la sélection
(balisage, `<style>`, `<script>`, code de gabarit ou bloc PHP) ; voir
[commentaires HTML](/docs/html#comments-and-indentation).

Dans les fichiers JavaScript, JSX et TSX, une ligne de balisage JSX (entre une balise ouvrante et
une balise fermante, où `//` serait du texte de la page) reçoit `{/* … */}`, et basculer
de nouveau le retire. Une sélection de balisage sur plusieurs lignes est entourée d’un seul
`{/* … */}`. Les lignes de code du même fichier gardent `//`.

## Petites opérations

| Opération | Commande | Touche Emacs | Autres raccourcis |
| --- | --- | --- | --- |
| Transposer les caractères | `edit.transposeChars` | `C-t` | — |
| Transposer les mots | `edit.transposeWords` | `M-t` | — |
| Transposer les lignes | `edit.transposeLines` | `C-x C-t` | — |
| Dupliquer la ligne | `edit.duplicateLine` | (palette) | CUA, Sublime Text : Ctrl+Shift+D ; VS Code : Alt+Shift+Down ; IntelliJ : Ctrl+D |
| Déplacer la ligne vers le haut / le bas | `edit.moveLineUp` / `Down` | (palette) | CUA, Sublime Text, VS Code : Alt+Up / Alt+Down ; IntelliJ : Alt+Shift+Up / Alt+Shift+Down |
| Insérer une ligne en dessous / au-dessus | `edit.insertLineBelow` / `Above` | (palette) | CUA, Sublime Text, VS Code : Ctrl+Enter / Ctrl+Shift+Enter ; IntelliJ : Shift+Enter / Ctrl+Alt+Enter |
| Compléter l’instruction | `edit.completeStatement` | (palette) | IntelliJ : Ctrl+Shift+Enter |
| Supprimer la ligne | `edit.deleteLine` | (palette) | CUA, Sublime Text, VS Code : Ctrl+Shift+K ; IntelliJ : Ctrl+Y |
| Sélectionner la ligne | `edit.selectLine` | (palette) | Sublime Text, VS Code : Ctrl+L |
| Indenter / désindenter les lignes | `edit.indentLines` / `edit.outdentLines` | (palette) | Sublime Text, VS Code : Ctrl+] / Ctrl+[ |
| Réindenter les lignes | `edit.reindentLines` | (palette) | Mode Vim : `=` |
| Tout sélectionner | `edit.selectAll` | `C-x h` | CUA, Sublime Text, VS Code, IntelliJ : Ctrl+A |
| Remplir le paragraphe | `edit.fillParagraph` | `M-q` | — |
| Définir la colonne de remplissage | `edit.setFillColumn` | (palette) | — |
| Sous-mot suivant / précédent | `nav.subwordForward` / `Backward` | (palette) | — |
| Supprimer le sous-mot suivant / précédent | `edit.deleteSubword…` | (palette) | — |
| Convertir l’indentation en espaces / tabulations | `edit.indentationTo…` | (palette) | — |
| Convertir une région en tabulations / en espaces | `edit.tabify` / `edit.untabify` | (palette) | — |
| Aligner sur regex | `edit.alignRegexp` | (palette) | — |
| Copier avec la coloration syntaxique | `edit.copyWithHighlighting` | (palette) | — |

La colonne **Touche Emacs** correspond au jeu de raccourcis Emacs par défaut ; **Autres raccourcis** donne
les combinaisons qu’associent les raccourcis CUA, Sublime Text, VS Code et IntelliJ IDEA (— quand
aucun ne le fait). Sous macOS, ils utilisent surtout ⌘ au lieu de Ctrl ; la
[référence des raccourcis](/keybindings) liste chaque jeu de raccourcis.

Remplir redistribue un paragraphe jusqu’à la colonne de remplissage (70 par défaut), en répétant tout
préfixe de commentaire ou de citation sur chaque ligne coupée. Le **mode de remplissage automatique**
(`view.toggleAutoFill`, désactivé par défaut) le fait pendant la frappe, en coupant la ligne
quand elle dépasse la colonne de remplissage. Il ne concerne que la prose : il ne coupe donc jamais le code, et
chaque ligne coupée garde l’indentation du paragraphe. Dans les langages de code, Remplir le
paragraphe et Remplir la région ne remplissent **que les commentaires** (commentaires de ligne, et commentaires de bloc
qui commencent une ligne) ; ils ne joignent jamais des instructions de code.

Déplacer la ligne vers le haut/bas et Dupliquer la ligne agissent sur **chaque ligne d’une sélection**, et pas
seulement sur la ligne du curseur.

Les **commandes de ligne** fonctionnent quelle que soit la position du curseur sur la ligne, et s’exécutent à chaque
curseur en une seule étape d’annulation. Elles déplient un repli fermé avant de le modifier, renumérotent
une liste Markdown numérotée qu’elles modifient, et fonctionnent aussi quand les curseurs multiples sont
désactivés.

- **Insérer une ligne en dessous** ouvre une nouvelle ligne sous la ligne courante, indentée comme
  le ferait Enter en fin de ligne (un niveau de plus après `{`). Elle ne
  prolonge pas une liste Markdown ou Typst. **Insérer une ligne au-dessus** en ouvre une au-dessus, avec
  l’indentation de la ligne courante.
- **Compléter l’instruction** (Code → Compléter l’instruction) correspond au Complete
  Current Statement d’IntelliJ. Elle termine l’instruction de la ligne du curseur, où que soit le
  curseur : elle ferme une chaîne ouverte et les parenthèses que l’instruction a laissées ouvertes,
  y compris celles ouvertes sur les lignes du dessus, et ajoute ce dont l’instruction a besoin.
  - Un appel ou une affectation reçoit son `;` : `println("done` devient
    `println("done");`.
  - Un en-tête de contrôle, un type ou une méthode reçoit un bloc `{ }` avec le curseur sur
    sa ligne vide : `if (ready` devient `if (ready) {`, une ligne de corps et `}`.
    Il en va de même pour `else`, `try`, `catch (…)`, `class Foo` et `void run(`.
  - Une méthode `abstract`, ou une méthode d’interface, reçoit plutôt `;`.
  - Une ligne qui se termine par `{` ou `{}` ouvre son corps.
  - Une instruction déjà terminée, une annotation ou une étiquette `case`
    reçoit une nouvelle ligne en dessous.

  Elle fonctionne en Java, C, C++, C#, JavaScript, TypeScript, PHP et Kotlin (où elle
  n’ajoute pas de `;`). Les autres langages obtiennent Insérer une ligne en dessous.
- **Supprimer la ligne** supprime la ligne, ou chaque ligne que touche une sélection, et le
  curseur garde sa colonne sur la ligne qui remonte. Elle ne touche ni le
  presse-papiers ni le kill ring ; le *Kill Whole Line* d’Emacs (`C-S-backspace`) continue
  de couper vers le kill ring. Supprimer la ligne se trouve aussi dans le menu Édition.
- **Sélectionner la ligne** sélectionne la ligne entière avec son saut de ligne ; relancez-la pour
  ajouter la ligne suivante.
- **Indenter les lignes** / **Désindenter les lignes** décalent la ligne, ou chaque ligne d’une
  sélection, de l’unité d’indentation propre au fichier, et le curseur reste avec son texte.
- **Réindenter les lignes** indente la ligne, ou chaque ligne d’une sélection, comme
  l’aurait fait la frappe : comme Enter indente après la ligne du dessus, avec une
  `}`, un `end`, un `fi` ou une `</tag>` fermants alignés sur leur ouverture. Les lignes vides sont vidées.
  C’est une seule étape d’annulation, et c’est ce que lance le `=` du mode Vim. Elle ne fonctionne pas en
  Python ni en texte brut, où les lignes du dessus ne peuvent pas dire ce que devrait être
  l’indentation.

| Commande de ligne | VS Code, Sublime | CUA | IntelliJ |
| --- | --- | --- | --- |
| Insérer une ligne en dessous | `Ctrl+Enter` | `Ctrl+Enter` | `Shift+Enter` |
| Insérer une ligne au-dessus | `Ctrl+Shift+Enter` | `Ctrl+Shift+Enter` | `Ctrl+Alt+Enter` |
| Compléter l’instruction | (palette) | (palette) | `Ctrl+Shift+Enter` |
| Supprimer la ligne | `Ctrl+Shift+K` | `Ctrl+Shift+K` | `Ctrl+Y` |
| Sélectionner la ligne | `Ctrl+L` | (palette) | (palette) |
| Indenter / Désindenter les lignes | `Ctrl+]` / `Ctrl+[` | (palette) | (palette) |

Sous macOS, `Cmd` prend la place de `Ctrl` dans les raccourcis VS Code, Sublime et CUA,
sauf pour Supprimer la ligne de Sublime, qui reste `Ctrl+Shift+K`. Les raccourcis
IntelliJ sous macOS utilisent `Shift+Enter`, `Option+Cmd+Enter`, `Cmd+Shift+Enter` et
`Cmd+Backspace`. CUA
laisse Sélectionner la ligne sans touche, car `Cmd+L` est Aller à la ligne sous macOS. Les raccourcis
Emacs laissent les commandes de ligne à la palette.

Un **clic droit hors de la sélection** déplace le curseur à l’endroit du clic et retire les
curseurs supplémentaires : Coller, Exécuter/Déboguer, les éléments du serveur de langage, les suggestions
orthographiques et Ajouter un signet agissent donc à l’endroit où vous avez cliqué. Un clic droit dans
une sélection la laisse telle quelle.

La **navigation par sous-mots** se déplace et supprime par parties camelCase et snake_case :
parcourir `getUserName` s’arrête sur `get`, `User`, `Name`, et les acronymes sont découpés
correctement (`HTMLParser` donne `HTML` et `Parser`). Ces commandes n’ont pas de touche par défaut :
associez-les depuis Paramètres → Raccourcis clavier si vous voulez le `Ctrl+Alt+←/→` de VS Code.

**Convertir l’indentation** réécrit les espaces *en début de ligne* de tout le fichier, des
tabulations vers les espaces ou l’inverse. L’alignement à l’intérieur d’une ligne et le contenu des chaînes sont laissés tels quels, et
chaque sens inverse l’autre. **Convertir en tabulations / en espaces** fonctionnent dans l’autre
sens, en convertissant les suites d’espaces n’importe où dans la sélection (ou le tampon) selon
la largeur de tabulation. **Aligner sur regex** complète les lignes d’une sélection avec des espaces pour qu’une
expression régulière s’aligne en colonne, ce qui permet d’aligner un bloc d’affectations `=` ;
elle n’ajoute que des espaces : la relancer ne change donc rien.

**Copier avec la coloration syntaxique** place une version HTML colorée dans le presse-papiers
à côté du texte brut : le code collé dans Slack, un e-mail ou un document garde
sa coloration. C’est activé par défaut pour les copies ordinaires (Paramètres → Éditeur →
Presse-papiers, ou `view.toggleCopyWithHighlighting`) et utilise une palette claire de style GitHub, car
le code collé atterrit généralement sur un fond clair. La commande explicite ignore
à la fois le paramètre et la limite de taille. Le texte brut est toujours aussi dans le presse-papiers :
coller dans un champ de texte brut ne change donc pas.

## Abréviations

Un dictionnaire de remplacement de texte : définissez une abréviation courte qui se développe en un texte
plus long. Développez à la demande le mot avant le curseur avec `C-x a e`, ou activez le
**mode abréviations** (`view.toggleAbbrevMode`) pour développer automatiquement quand vous tapez une
espace ou une ponctuation. Définissez-en une nouvelle avec `C-x a g`, et gérez tout le
dictionnaire dans **Paramètres → Abréviations** (`abbrev.manage`).

Sur cette page, un développement peut s’étendre sur plusieurs lignes. Les modifications s’appliquent à mesure que vous les
faites, sans bouton Enregistrer : le développement dès que vous faites une pause dans la frappe,
l’abréviation elle-même quand vous appuyez sur Enter ou quittez son champ. **Supprimer** demande
confirmation avant de supprimer une abréviation. Une abréviation qui en répète une autre,
sans tenir compte de la casse, est refusée avec un message et l’ancienne est remise en place, car
l’une masquerait l’autre.

Une abréviation peut contenir de la ponctuation en plus de lettres et de chiffres : `;sig`,
`e.g`, `adl-fn`. Quand plus d’une abréviation se termine au curseur, la plus longue
l’emporte : `adl-fn` se développe donc en elle-même même quand `fn` est aussi définie.

La casse que vous tapez est reportée sur le développement : `btw` donne *by the way*, `Btw`
donne *By the way*, et `BTW` donne *BY THE WAY* ; une abréviation en minuscules garde
les majuscules présentes dans son développement.

Avec le mode abréviations activé, une abréviation tapée en entier en fin de ligne
montre ce qu’elle va devenir, en texte atténué après le curseur (`btw → by the way`),
comme le fait le déclencheur d’un extrait. **Tab** la développe aussitôt, **Esc** masque
l’indication, et taper une espace ou une ponctuation la développe comme d’habitude. L’indication fait partie de
l’autocomplétion : elle n’apparaît donc pas quand l’autocomplétion est désactivée, et un
déclencheur d’extrait tapé au même endroit garde Tab pour lui.

## Le modèle d’édition d’Emacs

Au-delà des raccourcis, Editora met en œuvre les concepts qu’un utilisateur d’Emacs recherche.
Voir [L’héritage d’Emacs](/features/emacs-heritage) pour la visite complète.

| Fonction | Touches |
| --- | --- |
| Kill ring, yank, yank-pop | `C-k` / `M-d` / `M-DEL` …, `C-y`, `M-y` |
| Anneau des marques, pop mark | `C-SPC`, `C-x C-SPC` |
| Restriction / élargissement | `C-x n n` / `d` / `f`, `C-x n w` |
| Rectangles | `C-x r k` / `M-w` / `y` / `d` / `c` / `o` / `t` / `N` |
| Registres | `C-x r s` / `i` / `SPC` / `j` |
| Remplacement interactif, par regexp | `M-%`, `C-M-%` |
| Occur | `M-s o` |
| Argument universel | `C-u` |

Le **kill ring** garde les 120 dernières coupes, et les coupes consécutives s’accumulent en
une seule entrée : `C-k C-k C-k` puis `C-y` restaure donc les trois lignes. Les coupes sont toujours
écrites dans le presse-papiers du système, et un texte copié dans une autre application l’emporte sur
une entrée périmée de l’anneau. *Édition : Coller depuis le kill ring…*
choisit directement une entrée plus ancienne. L’anneau est propre à chaque fenêtre et dure le temps de la session.

L’**anneau des marques** est propre à chaque tampon. `C-SPC` enregistre l’emplacement, `C-x C-SPC` remonte
les marques plus anciennes jusqu’à revenir à votre point de départ, et les marques suivent leur texte
quand vous modifiez au-dessus d’elles.

La **restriction** (narrowing) restreint le tampon lui-même et va au-delà d’un simple filtre d’affichage :
la recherche, le remplacement, les macros et Tout sélectionner ne voient que la région. L’éditeur le signale
là où vous regardez : un bandeau ambre au-dessus du texte nomme les lignes
accessibles (*Restreint aux lignes 32–36 sur 81*) et a un bouton **Élargir**, et la
marge garde les numéros de ligne du fichier pendant la restriction : la première ligne de la région
affiche donc toujours 32, et non 1. Le **Ln** de la barre d’état et les numéros de ligne de la fenêtre Structure
comptent de la même façon. Le badge ambre **Restreint · Élargir** de la barre
d’état montre aussi l’état et élargit au clic. L’enregistrement écrit toujours le fichier entier.
La prise en charge du serveur de langage est suspendue pendant la restriction, les signets, notes et
points d’arrêt cessent d’être conservés jusqu’à ce que vous élargissiez, et l’historique d’annulation est abandonné à la
frontière de la restriction (les modifications faites pendant la restriction s’annulent normalement).

La fenêtre d’outils **Structure** (`tool.structure`) restreint par symbole avec une seule
bascule au bout de sa ligne de tri : **Restreindre au bloc**. Un clic restreint
l’éditeur au bloc propre du symbole choisi — sur une méthode indentée, la méthode
elle-même — et active le mode ; quand aucune ligne n’est choisie, c’est le bloc autour de la
ligne du curseur qui est utilisé. Un second clic affiche de nouveau tout le fichier et met fin au
mode. Tant qu’il est actif, un clic sur un autre symbole, ou Enter sur celui-ci, restreint à
ce symbole au lieu de simplement y faire défiler la vue : vous pouvez ainsi parcourir un fichier une fonction
à la fois. Seule une activation restreint : les flèches, le champ de filtre et un
clic droit sélectionnent une ligne et déplacent le curseur dans la région, rien de plus.
Le plan reste celui du fichier entier pendant la restriction, avec les numéros de ligne
du fichier ; les lignes hors de la région sont atténuées, et quand le mode est désactivé, Enter sur l’une d’elles
élargit et s’y rend. En Markdown, la bascule restreint un titre à sa
section. Elle est désactivée pour un fichier qui ne peut pas être restreint et masquée en mode
interface simple. Au clavier, `f` l’inverse quand le plan a le focus, et la
commande `structure.narrowFold` peut être associée à une touche dans n’importe quel jeu de raccourcis. La bascule reflète
le tampon : allumée en ambre quand c’est la fenêtre qui l’a restreint, éteinte avec une bordure ambre
quand c’est une combinaison comme `C-x n n` qui l’a fait (un clic restreint alors au bloc
à la place). Élargir par n’importe quel moyen — le badge, le bandeau, `C-x n w` — met fin au
mode. `C-x n d` et `C-x n f` cherchent leur définition et leur bloc dans tout le
document, comme le fait Emacs : un tampon restreint peut donc être restreint à la
définition qui l’entoure.

Les **rectangles** agissent sur les colonnes situées entre le point et la marque, et chaque commande est une seule
étape d’annulation. Ce sont des colonnes de caractères : une tabulation compte pour une, et le rectangle
est mémorisé séparément du kill ring, comme dans Emacs.

Les **registres** gardent un morceau de texte ou un endroit où revenir, chacun sous un
nom d’une seule touche :

| Commande de registre | Commande | Touche Emacs |
| --- | --- | --- |
| Copier la sélection dans un registre (`C-u` la coupe) | `edit.copyToRegister` | `C-x r s` |
| Insérer le texte d’un registre, curseur avant le texte | `edit.insertRegister` | `C-x r i` |
| Enregistrer le fichier et la position du curseur | `edit.pointToRegister` | `C-x r space` |
| Aller à une position enregistrée | `edit.jumpToRegister` | `C-x r j` |
| Lister les registres | `edit.viewRegisters` | (palette) |

Chaque commande lit le nom du registre à partir de la touche suivante que vous tapez, avec une invite
dans la ligne d’état ; Escape, déplacer le curseur ou quitter l’éditeur annule.
Aller à une position ouvre le fichier de cette position s’il est fermé, et une position enregistrée suit
les modifications de son fichier tant que ce fichier est ouvert. Un tampon non enregistré n’a pas de position à
enregistrer. *Édition : Lister les registres* les affiche tous dans un sélecteur, et en choisir un insère
son texte ou va à sa position. Les registres durent le temps de la session, un ensemble par
fenêtre. Seuls les raccourcis Emacs les associent à des touches, mais chaque commande de registre est dans la
palette.

Le **remplacement interactif** s’arrête sur chaque correspondance et attend : `y` ou Space remplace, `n` ou
Backspace passe, `!` remplace toutes les suivantes, `.` remplace celle-ci et s’arrête, et
`q`, Enter ou Escape quitte. Le mode regexp développe les références de groupe `$1`. Dans les
raccourcis Emacs, `M-%` lance le remplacement interactif au lieu d’ouvrir le mode remplacement de la
barre de recherche ; les autres jeux de raccourcis sont inchangés.

L’**argument préfixe `C-u`** donne un nombre de répétitions à la commande suivante : `C-u 5 C-n` descend
de cinq lignes, `C-u 3 C-k` en coupe trois, `C-u 40 -` insère quarante tirets. Un
`C-u` seul vaut 4 et le répéter multiplie par quatre, les chiffres qui le suivent donnent ce nombre,
et `C-g` annule un argument à moitié tapé. `C-u C-SPC` est traité à part comme
pop-mark. Seuls les raccourcis Emacs associent `C-u`.

Une partie d’Emacs n’a pas été reprise :

- Un nombre `C-u` répète la commande suivante. Ce n’est pas un véritable argument numérique :
  un nombre négatif n’inverse donc pas un déplacement.
- Les registres ne gardent que du texte et des positions : il n’y a pas de registres de nombres, de rectangles ni
  de configurations de fenêtres.
- L’anneau des marques est propre à chaque tampon ; il n’y a pas d’anneau de marques global entre les tampons.
- Il n’y a pas de dabbrev. `M-/` ouvre plutôt l’autocomplétion, comme `C-M-i`.

## Manipulation de chaînes

Convertissez le **style de nommage** de la sélection ou de l’identifiant sous le curseur
(camelCase, PascalCase, snake_case, SCREAMING_SNAKE_CASE, kebab-case, dot.case),
avec un *Alterner le style de nommage* qui fait passer un jeton d’un style à l’autre à chaque
pression (`edit.case.cycle`) et un *Inverser la casse* (`edit.case.swap`). Les transformations de lignes
entières agissent sur la sélection ou sur tout le fichier : tri croissant/décroissant
(qui tient compte des nombres, insensible à la casse), tri par longueur, inversion, mélange, suppression des
lignes en double ou vides, et suppression des espaces en fin de ligne. Chacune est une commande de la palette,
ou atteignez-les toutes depuis un seul sélecteur filtrable, *Édition : Manipulation
de chaînes…* (`C-c x`).

Deux autres tris se trouvent à côté de ceux-là : *Trier les lignes (sensible à la casse)*
(`edit.sortLinesCaseSensitive`) utilise l’ordre brut des caractères : les majuscules passent donc
avant les minuscules et les chiffres se comparent un par un ; et *Trier les lignes, sans doublons*
(`edit.sortLinesUnique`) trie dans l’ordre naturel et garde un exemplaire de chaque ligne.

*Garder les lignes correspondantes…* (`edit.keepLines`) et *Supprimer les lignes correspondantes…*
(`edit.removeLines`) demandent une expression régulière et gardent, ou suppriment, les lignes
qui y correspondent, dans les lignes de la sélection ou dans tout le fichier, comme le
keep-lines et le flush-lines d’Emacs.

*Incrémenter le nombre* (`edit.incrementNumber`, `C-c =`) et *Décrémenter le nombre*
(`edit.decrementNumber`, `C-c -`) modifient le nombre à chaque curseur, ou le suivant
sur sa ligne ; avec une sélection, le premier nombre qu’elle contient. Ils comprennent les
nombres négatifs (`x = -1`, alors que `a-1` est une soustraction), gardent les zéros de remplissage (`007`
devient `008`), gardent la casse et la largeur d’un nombre hexadécimal (`0x0f` devient
`0x10`), et gèrent les nombres de toute taille. `C-u 10 C-c =` avance de dix. Les raccourcis
graphiques les laissent à la palette.

Les commandes d’**encodage et de décodage** réécrivent le texte sélectionné, dans toutes les sélections
à la fois, en une seule étape d’annulation. Elles ont besoin d’une sélection. Si un décodage ne peut pas lire l’une
des sélections, rien ne change nulle part et la ligne d’état le signale.

| Encoder / décoder | Commandes | Ce que ça fait |
| --- | --- | --- |
| Base64 | `edit.encode.base64` / `edit.decode.base64` | Les octets UTF-8 du texte en Base64 ; le décodage accepte l’alphabet standard et l’alphabet sûr pour les URL, et ignore les espaces |
| URL | `edit.encode.url` / `edit.decode.url` | Encodage par pourcentage, avec les espaces en `%20` ; le décodage lit aussi `+` comme une espace |
| Chaîne JSON | `edit.escape.json` / `edit.unescape.json` | Échappe pour une utilisation dans une chaîne JSON, sans ajouter les guillemets |
| HTML | `edit.escape.html` / `edit.unescape.html` | Échappe `&`, `<`, `>`, `"` et `'` ; le déséchappement connaît les entités nommées courantes et toutes les entités numériques, et laisse les inconnues telles quelles |
| Unicode | `edit.escape.unicode` / `edit.unescape.unicode` | Chaque caractère non ASCII sous forme d’échappement `\uXXXX`, et l’inverse |

## Visionneuse hexadécimale

Ouvrir un fichier **binaire** (un exécutable, une archive, un `.class`, etc.) affiche un
vidage en lecture seule `offset | hex | ASCII` au lieu de texte illisible. Les PDF et les images
font exception : ils s’ouvrent dans leurs propres visionneuses de pages et d’images. Les binaires
sont détectés d’après leur contenu, et les gros fichiers montrent leur première tranche avec une
note de troncature. *Affichage : Ouvrir en hexadécimal* (`view.openAsHex`) force l’ouverture des octets de n’importe quel fichier
en hexadécimal, et *Affichage : Ouvrir comme texte* revient au texte.

Le menu contextuel du vidage propose **Copier** et **Tout sélectionner**, et Édition → Copier et
Tout sélectionner, avec leurs touches, agissent sur lui tant qu’il a le clavier. Son onglet est un
onglet comme les autres : il a le menu d’onglet complet, peut être épinglé, et **Rouvrir l’onglet
fermé** le ramène en hexadécimal.

![sample.bin ouvert en lecture seule dans la visionneuse hexadécimale : une colonne de décalages, seize octets par ligne en hexadécimal, et les caractères imprimables à droite](/screenshots/docs/hex-viewer.png "Un fichier binaire s’ouvre sous forme de vidage décalage, hexadécimal et ASCII.")

## Lecture seule et Mode Affichage

Passez un tampon en lecture seule avec `C-x C-q` pour qu’il ne puisse pas être modifié par accident.
La saisie et les commandes d’édition sont bloquées, tandis que la coloration, le repli, la recherche et la
copie continuent de fonctionner. Un fichier qui n’est pas accessible en écriture sur le disque s’ouvre automatiquement en lecture seule,
et n’est jamais remplacé en silence : Enregistrer demande d’abord confirmation (une fois par fichier),
et l’enregistrement automatique signale qu’il ne peut pas écrire. Un **bandeau Mode Affichage** à la manière de Word se place au-dessus de l’éditeur avec un
bouton *Activer l’édition* quand le fichier est accessible en écriture, et en lecture seule,
**Space** descend d’une page et **Backspace** remonte d’une page, comme dans un pager.

Certains fichiers sont lents ou risqués à modifier : la première fois qu’un onglet en charge un, il
s’ouvre donc en Mode Affichage, et le bandeau dit pourquoi :

- **Un fichier de 200 000 lignes ou plus**, ou de 16 Mo ou plus. Il s’ouvre en
  [mode gros fichier](/docs/troubleshooting#performance), qui ne garde pas d’annulation.
- **Un fichier qui contient une ligne d’un million de caractères ou plus** (1 048 576). Une telle
  ligne est trop large pour être mise en page rapidement : le fichier s’ouvre donc lui aussi sans annulation.
- **Du code minifié ou généré** : un fichier d’au moins 100 000 caractères dont les
  lignes font en moyenne 500 caractères ou plus, comme `dist/bundle.min.js`. Il garde
  l’annulation. Markdown, Typst, le texte brut, les journaux, CSV et TSV, Markwhen et les diffs ne
  comptent jamais comme minifiés, car leurs longues lignes sont des paragraphes ou des enregistrements.

**Activer l’édition** rend le fichier modifiable, et le recharger ne le remet pas
en Mode Affichage. Tant qu’un fichier modifiable n’a pas d’annulation, la barre d’état affiche
**Modifiable, sans annulation** ; son infobulle dit pourquoi, et un clic dessus remet le fichier
en lecture seule. Voir [Fichiers sans annulation](/docs/undo-history#files-without-undo)
pour savoir comment les modifications en masse y sont protégées.

![Un fichier texte en lecture seule sur le disque, ouvert avec le bandeau Mode Affichage au-dessus : Ce fichier est ouvert en lecture, Espace descend d’une page, Retour arrière monte d’une page, et Lecture seule sur le disque (pas de droit d’écriture) à droite ; la barre d’état affiche Lecture seule](/screenshots/docs/view-mode.png "Un fichier sans droit d’écriture s’ouvre en Mode Affichage, et le bandeau dit pourquoi.")

Pour les fichiers locaux existants, Enregistrer écrit un fichier de remplacement préparé à part et ne le met
en place qu’une fois le nouveau contenu complet prêt. Si Editora ne peut pas créer de
fichier de préparation sûr, l’enregistrement échoue sans toucher aux octets existants. Un
fichier à liens physiques, ou un fichier qui appartient à un autre utilisateur, est plutôt écrit sur place, pour que
chaque nom du fichier reçoive le nouveau contenu et que son propriétaire soit conservé.

Un fichier dont Editora ne peut pas détecter l’encodage, comme un fichier Shift_JIS ou GBK,
s’ouvre sans perdre un octet, avec son encodage dans la couleur d’avertissement ; voir
[Encodages de fichiers](/docs/workspace#file-encodings).

## Espaces et règle de colonne

La carte **Affichage** de Paramètres → Éditeur active ou désactive les marqueurs d’espaces, les
règles, les guides d’indentation, la minicarte et les numéros de ligne. Ils sont rendus sous forme de
calques légers dessinés uniquement pour les lignes visibles : ils restent donc peu coûteux sur les
gros fichiers. Les autres cartes de la page sont **Édition** (curseurs multiples, renommage et fermeture
automatiques des balises, [vérifications du balisage HTML](/docs/html#markup-checks),
remplissage automatique, l’index des symboles du projet),
**Presse-papiers**, **Indentation**, **Enregistrement** (enregistrement automatique, enregistrement en tant qu’administrateur),
**Performances**, **Journaux**, **CSV**, **Aperçus de fichiers** et **Exportation et impression**.
Quand le mode interface simple est actif, la carte Affichage indique que les numéros de ligne, la
minicarte et les guides d’indentation restent masqués quoi que disent leurs interrupteurs.

Les **règles** sont des lignes verticales à des colonnes choisies, 80 par défaut. Dans Paramètres →
Éditeur, **Règles** prend une liste (`80, 120` ; vide pour aucune) et **Règles par
langage** prend des listes qui la remplacent pour un type de fichier
(`java: 100; python: 79, 88` ; un type de fichier sans rien après son deux-points n’a pas de règle). Les noms sont les
types de fichiers de la liste **Types de fichiers** de la page Orthographe (`java`, `python`,
`shell`…), dans n’importe quelle casse ; ils sont enregistrés en minuscules. Un texte qui ne peut pas
être lu, comme une colonne au-delà de 1000 ou un nom qu’aucun type de fichier ne porte, colore le champ en
rouge avec la raison dans son infobulle, et rien n’est enregistré tant que vous ne l’avez pas corrigé. Les deux
lignes sont grisées tant que **Afficher les règles** est désactivé. Depuis la palette,
*Éditeur : Définir les règles…* (`editor.setRulers`) définit la liste globale et *Éditeur : Définir
les règles pour ce langage…* (`editor.setLanguageRulers`) définit celle du langage du fichier courant,
où une réponse vide revient aux règles globales. Un
`.editorconfig` peut déplacer la première règle ou les masquer toutes ; voir
[Les règles et max_line_length](/docs/editorconfig#rulers-and-max_line_length).
*Affichage : Basculer les règles* (`view.toggleColumnRuler`) les affiche ou les masque.

Les **guides d’indentation** sont de discrètes lignes verticales à chaque niveau d’indentation, prolongées
à travers les lignes vides et interrompues sur les lignes repliées, dans une couleur qui suit le
thème. Chaque guide se place sur la colonne où commence le texte de son niveau, mesurée
d’après le texte tel qu’il est mis en page : il suit le texte quand les numéros de ligne s’élargissent
ou sont désactivés et quand la police change, et il tombe sur les taquets de tabulation
d’un fichier indenté par tabulations et sur les espaces d’une police proportionnelle. Quand vous faites défiler
horizontalement, un guide dont la colonne est passée sous les numéros de ligne est masqué. Ils
sont activés par défaut ; désactivez-les dans Paramètres → Éditeur ou avec *Affichage : Basculer
les guides d’indentation* (`view.toggleIndentGuides`). Ils sont masqués en mode Zen, en mode interface
simple et en mode gros fichier.

### Retour à la ligne

Le retour à la ligne se règle par sorte de fichier. Markdown et le texte brut renvoient les longues lignes à
la largeur de l’éditeur par défaut, car leurs lignes sont des paragraphes ; le code non,
et il défile horizontalement à la place. Chacun a sa propre ligne dans **Paramètres → Éditeur →
Affichage** :

| Ligne des paramètres | S’applique à | Par défaut |
| --- | --- | --- |
| Renvoyer les longues lignes dans le code | Tous les langages sauf Markdown et le texte brut | Désactivé |
| Renvoyer les longues lignes en Markdown et en texte brut | Markdown et texte brut | Activé |

*Affichage : Basculer le retour à la ligne* (`view.toggleWordWrap`, sans touche par défaut) inverse la ligne
qui régit le fichier au premier plan, et la barre d’état indique laquelle il a changée.

Un tampon qui reçoit une ligne de 10 000 caractères ou plus, ou une suite de 2 000
caractères sans espace (un fichier minifié, une URI `data:` collée), reste
sans retour à la ligne, car renvoyer un tel texte à la ligne est très lent. *Affichage : Basculer le retour à la ligne*
renvoie quand même ce tampon à la ligne.

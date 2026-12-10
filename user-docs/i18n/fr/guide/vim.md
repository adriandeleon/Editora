---
title: Mode Vim
description: "L’édition modale de Vim par-dessus n’importe quel jeu de raccourcis, avec ses mouvements, ses opérateurs, ses registres, ses macros et sa ligne de commande."
source: 5ad622c9f7f1
---

Le mode Vim apporte à Editora l’édition modale de Vim : modes normal, insertion
et visuel, opérateurs avec mouvements et objets texte, compteurs, registres,
`.`, macros et la ligne de commande `:`. Il fonctionne par-dessus le jeu de
raccourcis que vous utilisez : tout ce que Vim ne prend pas, comme la palette de
commandes, Rechercher dans les fichiers et les fenêtres d’outils, garde les
combinaisons du jeu de raccourcis.

**Le mode Vim est en alpha.** Il est nouveau : il est vérifié par rapport à
Neovim, mais il a des aspérités et des lacunes (listées à la fin de cette page).
Signalez ce qui ne marche pas ou se comporte autrement que dans Vim.

## L’activer

- Sur la carte du premier lancement de la page Bienvenue, choisissez **Vim**.
  Cela active le mode Vim par-dessus le jeu de raccourcis VS Code.
- Ou activez **Paramètres → Raccourcis clavier → Vim → Mode Vim**, par-dessus le
  jeu de raccourcis sélectionné au-dessus.
- Ou lancez **Raccourcis : Activer/désactiver le mode Vim (Alpha)** (`vim.toggleVimMode`) depuis la palette.

Quand il est actif, l’extrémité gauche de la barre d’état affiche le mode
(`NORMAL`, `INSERT`, `VISUAL`, …), la commande que vous êtes en train de taper,
et `recording @a` pendant que `q` enregistre. En mode normal, le curseur est un
bloc sur le caractère où il se trouve. Cliquez sur le mode pour ouvrir les
paramètres de Vim.

Le mode Vim fonctionne dans le texte de l’éditeur actif, dans les deux moitiés
d’une division, dans les champs de texte d’Editora (voir
[Champs de texte](#text-fields)) et dans les listes et arbres des fenêtres
d’outils (voir [Fenêtres d’outils](#tool-windows)). Le terminal et les cartes de
la Carte du projet gardent leurs propres touches. Dans un document en lecture
seule, on peut se déplacer mais pas modifier.

## Ce qu’il fait

Le moteur est vérifié par rapport à Neovim : chaque cas de sa suite de tests a
été exécuté avec Neovim 0.10, et Editora doit aboutir au même texte, au même
curseur et au même mode.

- **Modes :** normal, insertion, remplacement (`R`), visuel par caractère
  (`v`), par ligne (`V`) et par bloc (`Ctrl+V`), et la ligne de commande.
  `Ctrl+O` en mode insertion exécute une commande du mode normal.
- **Compteurs et registres :** `3dw`, `d3w`, `2"ayy`, le registre sans nom,
  `a`–`z` (`A`–`Z` ajoutent), `0`–`9`, `-`, `_` (rejet), et `+` / `*` pour le
  presse-papiers du système. `:set clipboard=unnamedplus` fait du
  presse-papiers le registre par défaut.
- **Opérateurs :** `d`, `c`, `y`, `>`, `<`, `g~`, `gu`, `gU`, `gc` (commentaire,
  via Basculer le commentaire d’Editora), `gq` (remplissage, via Remplir la
  région), `=` (réindentation, via Réindenter les lignes), et les formes
  doublées (`dd`, `yy`, `cc`, `>>`, `gcc`, `gUU`, `==`).
- **Mouvements :** `h j k l`, `w b e ge` et leurs formes WORD, `0 ^ $ g_ |`,
  `f F t T ; ,`, `gg G`, `{ }`, `( )`, `%` (et `50%`), `H M L`, `+ - _`,
  les marques avec `` ` `` et `'`, et les recherches avec `/`, `?`, `n`, `N`,
  `*`, `#`.
- **Objets texte :** `iw aw iW aW`, phrases `is as`, paragraphes `ip ap`,
  crochets et parenthèses `i( a( i[ a[ i{ a{ i< a<` (et `ib`, `iB`), guillemets
  `` i" a" i' a' i` a` ``, et balises `it at`.
- **Modifications :** `x X s S C D Y`, `p P gp gP`, `J gJ`, `r`, `~`, `o O`,
  `i a I A gi gI`, `Ctrl+A` / `Ctrl+X` sur les nombres, `u` et `Ctrl+R`, et `.`.
- **Mode visuel :** tous les opérateurs, `o` pour changer d’extrémité, `gv` pour
  resélectionner, `p` pour remplacer la sélection, `r`, `J`, `u` / `U` / `~`,
  `Ctrl+A` et `g Ctrl+A`, et, sur un bloc, `I`, `A` (avec `$`) et `c` qui
  tapent sur chaque ligne.
- **Macros :** `qa` … `q`, `@a`, `@@`, un compteur, `@:` pour la dernière ligne
  de commande.
- **Défilement et replis :** `Ctrl+D Ctrl+U Ctrl+F Ctrl+B Ctrl+E Ctrl+Y`,
  `zz zt zb`, et `zo zc za zR zM` sur les replis d’Editora.
- **Vers Editora :** `gd` va à la définition, `gr` liste les références, `K`
  affiche le survol, `gR` renomme, `[d` et `]d` passent d’un problème à l’autre,
  `gf` ouvre le fichier nommé sous le curseur, `gt` / `gT` changent d’onglet, et
  `Ctrl+O` / `Ctrl+I` reviennent en arrière et vont en avant parmi les endroits
  d’où vous avez sauté.

L’annulation est celle de l’éditeur : une session d’insertion, ou une
modification en mode normal, est une étape d’annulation, et le document
redevient propre quand vous annulez jusqu’à l’endroit où vous avez enregistré.
En mode insertion, l’éditeur tape comme d’habitude, avec l’indentation
automatique, la fermeture des crochets, les extraits et l’autocomplétion.
Échap ferme d’abord une liste d’autocomplétion ouverte, et quitte le mode
insertion la seconde fois.

## La ligne de commande

`:` l’ouvre dans la barre d’état. `Up` et `Down` (ou `Ctrl+P` et `Ctrl+N`)
parcourent son historique, `Tab` complète le nom d’une commande, et `Ctrl+R`
suivi d’un registre insère ce registre. `Left`, `Right`, `Home` et `End` (ou
`Ctrl+B` et `Ctrl+E`) déplacent le curseur, qui s’affiche comme une barre fine
dès qu’il n’est plus à la fin ; la saisie, `Backspace`, `Delete`, `Ctrl+W` et `Ctrl+U` agissent à son emplacement. Une plage vient en premier, comme dans Vim : `%`, `.`, `$`, des numéros de ligne, `'a`,
`'<,'>` pour la sélection visuelle, `/pattern/`, et des décalages comme `.,+3`.

| Commande | Effet |
| --- | --- |
| `:w`, `:wa`, `:q`, `:wq`, `:x`, `:qa`, `ZZ`, `ZQ` | Enregistrer, tout enregistrer, fermer l’onglet, quitter (pour les fichiers non enregistrés, Editora pose la question comme d’habitude) |
| `:e file`, `:e!`, `:enew`, `:sp`, `:vs` | Ouvrir un fichier, revenir à la version enregistrée, un nouveau fichier, diviser l’éditeur |
| `:s/pat/rep/flags`, `:&`, `:&&`, `&` | Substituer, avec les options `g`, `c`, `i`, `I`, `n`, `e` et `&` |
| `:g/pat/cmd`, `:v/pat/cmd` | Exécuter une commande sur chaque ligne qui correspond (ou non) |
| `:d`, `:y`, `:m`, `:t` / `:co`, `:j`, `:>`, `:<`, `:pu` | Commandes de ligne |
| `:sort`, `:sort n`, `:sort u`, `:sort!` | Trier les lignes |
| `:norm keys` | Exécuter des touches du mode normal sur chaque ligne de la plage |
| `:noh`, `:set` | Effacer la mise en évidence de la recherche ; définir une option |
| `:cmd edit.toggleComment` | Exécuter n’importe quelle commande d’Editora par son identifiant |

Les motifs utilisent la syntaxe de Vim, traduite pour Java : groupes `\(…\)`,
`\|`, `\+`, `\=`, `\{n,m}`, `\<` et `\>`, `\v` pour « very magic », `\c` et
`\C`. Dans un remplacement, `&` est la correspondance, `\1` un groupe et `\r` un
saut de ligne. Une recherche peut porter un décalage (`/foo/e`, `/foo/+1`).

Avec l’option `c`, `:s` vous interroge sur chaque correspondance tour à tour. La
correspondance est sélectionnée, et la barre d’état demande
`replace with … (y/n/a/q/l/^E/^Y)?` : `y` la remplace, `n` la laisse, `a` la
remplace ainsi que toutes les suivantes, `l` la remplace et s’arrête, et `q` ou
`Esc` arrête. `Ctrl+E` et `Ctrl+Y` font défiler. Chaque remplacement est sa
propre étape d’annulation, comme dans Vim. Elle ne peut pas s’exécuter à
l’intérieur de `:g`.

`:set` connaît `ignorecase`, `smartcase`, `hlsearch`, `incsearch`, `wrapscan`,
`clipboard`, `timeoutlen`, `surround`, `number` et `wrap` (les deux derniers
sont les numéros de ligne et le retour à la ligne automatique d’Editora).

`:registers` liste les registres qui contiennent quelque chose ; choisissez-en
un pour le coller après le curseur. `:marks` liste les marques ; choisissez-en
une pour y sauter. Les marques gardent leur ligne et leur colonne comme dans
Vim : des lignes ajoutées ou supprimées au-dessus d’une marque la déplacent, et
une marque part avec sa ligne quand la ligne est supprimée.

![Shelf.java en mode Vim avec trois lignes sélectionnées en mode Visual Line et la ligne de commande dans la barre d’état indiquant :'<,'>s/total/sum/g](/screenshots/docs/vim-mode.png "Une substitution sur une sélection Visual Line, tapée dans la ligne de commande.")

## Votre vimrc

Le mode Vim lit `vimrc` dans le dossier de configuration d’Editora
(`~/.editora/vimrc`). **Raccourcis : Modifier le vimrc du mode Vim**
(`vim.editVimrc`) l’ouvre, et en écrit un premier avec des exemples la première
fois. Il est lu au démarrage du mode Vim et de nouveau quand vous changez
d’onglet après l’avoir enregistré ; **Raccourcis : Relire le vimrc du mode Vim**
le lit immédiatement, tout comme `:source $MYVIMRC`.

```vim
let mapleader = "\<Space>"
nnoremap <leader>w :w<CR>
nnoremap <leader>p <Action>(palette.show)
nnoremap <leader>f <Cmd>nav.gotoFile<CR>
inoremap jk <Esc>
cnoremap <C-a> <Home>
set ignorecase smartcase
source ~/.vimrc
```

- **Mappings :** `map`, `noremap`, et leurs formes `n`, `v`, `x`, `o`, `i` et
  `c` (ligne de commande), `map!` et `noremap!` (mode insertion et ligne de
  commande), `unmap` et `mapclear` sous les mêmes formes, `<leader>`, `<Nop>`,
  et `<silent>`, `<buffer>` et `<nowait>`, qui sont acceptés et ne font rien de
  plus. Une touche qui commence un mapping plus long attend la suite, jusqu’à
  `timeoutlen` (une seconde), et l’indication en bas de la fenêtre liste ce qui
  peut suivre : appuyez sur `<Space>` et attendez pour voir vos mappings
  leader.
- **Les commandes d’Editora :** `<Action>(id)`, comme dans IdeaVim, ou
  `<Cmd>id<CR>`. La page [Commandes](/commands) liste chaque commande avec son
  identifiant.
- **Mappings `<expr>` et `let` :** le côté droit d’un mapping `<expr>` est une
  expression, et sa valeur donne les touches. Par exemple,
  `nnoremap <expr> j v:count ? 'j' : 'gj'` et `nnoremap <expr> n 'Nn'[v:searchforward]`.
  Les expressions ont des nombres et des chaînes (avec `"\<Esc>"` pour une
  touche), `?:`, `&&`, `||`, les comparaisons dont `=~`, l’arithmétique, `.` et
  `..`, l’indexation et le découpage, `v:count`, `v:count1`, `v:searchforward`,
  `v:register`, les options (`&ignorecase`) et les variables définies avec
  `let g:name = …`. Les fonctions sont `mode()`, `col()`, `line()`,
  `getline()`, `getcmdtype()`, `getcmdline()`, `getcmdpos()`, `expand('%')`
  (et `%:p`, `%:t`, `%:h`, `<cword>`), `has()`, `exists()`, `len()`,
  `empty()`, `toupper()`, `tolower()`, `repeat()` et quelques autres. Vos
  propres fonctions Vimscript (`function!`) ne sont pas lues.
- **Un seul fichier pour tous les éditeurs :** les lignes que le mode Vim ne
  peut pas utiliser sont ignorées et comptées une fois, dans le journal des
  messages ; les lignes d’extensions et d’affichage (`Plug`, `syntax`,
  `colorscheme`, `autocmd`, …) sont passées sans bruit. Les lignes à
  l’intérieur de `if has('editora')` (ou de `has('ide')` d’IdeaVim) sont lues
  et les autres blocs `if` ne le sont pas : les sections `if has('nvim')`
  restent donc à Neovim.

## Surround et fenêtres

Les commandes de vim-surround sont intégrées (`:set nosurround` les désactive) :

| Touches | Effet |
| --- | --- |
| `ysiw)` | Entourer un mot de `(` `)` ; `ys` accepte n’importe quel mouvement ou objet texte |
| `yss]` | Entourer le texte de la ligne |
| `cs"'` | Remplacer les `"` qui entourent par `'` |
| `cst<em>` | Remplacer la balise qui entoure par `<em>` |
| `ds(` | Supprimer les parenthèses qui entourent, et les espaces à l’intérieur |
| `S"` en mode visuel | Entourer la sélection (sur des lignes à part en `V`) |

`(`, `[` et `{` entourent avec une espace à l’intérieur, `)`, `]`, `}` (ou `b`,
`r`, `B`) sans ; `<` ou `t` demande une balise.

`Ctrl+W` suivi de `s` ou `v` divise l’éditeur, `w`, `p` ou `h j k l` passe à
l’autre moitié, `q` ou `c` ferme la division, et `o` ne garde que la moitié
actuelle. `Ctrl+W` appartient à Editora en mode normal tant que vous ne le
donnez pas à Vim dans **Paramètres → Raccourcis clavier → Vim**.

## Plusieurs curseurs

Avec plusieurs curseurs (ajoutés avec `Alt`+clic, **Ajouter un curseur
au-dessus/en dessous** ou **Sélectionner toutes les occurrences**), une commande
du mode normal s’exécute à chaque curseur :

- `x`, `dw`, `ciw`, `yss)`, un compteur, un registre ou `.` agissent à chaque
  curseur, et `u` les annule tous d’un coup.
- Une commande qui passe en mode insertion (`A`, `o`, `cw`) tape à chaque
  curseur, et `Esc` recule chaque curseur d’un caractère, comme dans Vim. Un
  second `Esc` ne laisse qu’un curseur.
- Le mode visuel, la ligne de commande `:`, la recherche avec `/` et `?`,
  l’annulation et l’enregistrement d’une macro concernent la fenêtre, pas un
  curseur. Ils s’exécutent une fois, au curseur principal, et les autres
  curseurs disparaissent.
- Une copie (yank) à plusieurs curseurs garde dans le registre le texte du
  dernier.

## Champs de texte

Une zone de texte pour écrire, comme le message de commit, le corps d’une pull
request ou d’une note, ou l’invite de l’agent, a elle aussi les modes de Vim.
Elle démarre en mode insertion, pour que vous puissiez taper tout de suite.
`Esc` passe en mode normal, où le texte prend une légère teinte, et la barre
d’état affiche le mode tant que la zone a le clavier. Si rien n’est à moitié
tapé, un second `Esc` fait ce qu’il fait sans Vim (fermer la boîte de dialogue),
et `Tab` passe toujours au contrôle suivant. `u` est l’annulation propre à la
zone. Les registres, les options et les mappings de votre vimrc sont ceux de
l’éditeur. Les commandes qui agissent sur des fichiers, comme `:w`, n’y font
rien.

Un champ d’une seule ligne, comme Rechercher, la palette de commandes ou une
invite, n’a pas de modes. Il reçoit les touches d’édition de la ligne de
commande de Vim : `Ctrl+W` supprime le mot avant le curseur, `Ctrl+U` tout ce
qui le précède, `Ctrl+H` un caractère, et `Ctrl+R` suivi d’un nom de registre
insère ce registre. Chacune ne fonctionne que tant que le tableau du mode
insertion ci-dessous donne cette touche à Vim. Toutes les autres touches
tapent, comme d’habitude.

## Fenêtres d’outils

Dans la liste, l’arbre ou le tableau d’une fenêtre d’outils, comme
l’arborescence Projet, Structure, Signets, Problèmes ou le journal Git, les
mouvements de Vim déplacent la sélection :

| Touches | Effet |
|------|------|
| `j` / `k` | Une ligne vers le bas / le haut, avec un compteur (`5j`) |
| `h` / `l` | Dans un arbre : replier ou aller au parent / déplier ou entrer |
| `gg` / `G` | La première / la dernière ligne ; `5G` la ligne 5 |
| `Ctrl+D` / `Ctrl+U` | Une page vers le bas / le haut |
| `o` | Ouvrir la ligne, comme le fait `Enter` |
| `/` | Aller au champ de filtre de la fenêtre d’outils, quand elle en a un |

Chaque touche fait ce que fait la flèche correspondante ou `Enter` dans cette
fenêtre d’outils : son propre comportement s’applique donc toujours. Toutes les
autres touches appartiennent à la fenêtre d’outils, comme sans Vim, et `Esc`
abandonne un compteur à moitié tapé.

## Sneak et easymotion

vim-sneak et vim-easymotion sont intégrés, et désactivés tant que vous ne les
activez pas, comme dans IdeaVim. Utilisez `:set sneak` et `:set easymotion`, ou
gardez les lignes `Plug 'justinmk/vim-sneak'` et
`Plug 'easymotion/vim-easymotion'` de votre vimrc, qui les activent.

- **Sneak :** `s` et deux caractères sautent à leur prochaine occurrence, et `S`
  à la précédente. Il fonctionne d’une ligne à l’autre, un compteur choisit une
  correspondance plus loin, et la correspondance respecte la casse, comme par
  défaut dans vim-sneak. `;` et `,` répètent le dernier sneak (jusqu’à un `f` ou
  un `t`), et `s` puis `Enter` le refait. Après un opérateur, c’est `z` / `Z`
  (`dzab` supprime jusqu’à `ab`), et en mode visuel `s` / `Z`. Tant qu’il est
  actif, `s` et `S` ne sont plus les commandes de substitution de Vim ;
  utilisez `cl` et `cc`.
- **easymotion :** `<leader><leader>` suivi de `w`, `b`, `e`, `ge`, `W`, `B`,
  `E` ou `gE` étiquette chaque mot visible (**Aller : AceJump mot**). `j` ou `k`
  étiquette chaque ligne visible, et `f`, `F`, `t`, `T` ou `s` demande d’abord
  un caractère. Tapez une étiquette pour sauter. Les étiquettes couvrent tout le
  texte visible, pas une seule direction, et elles ne suivent pas un opérateur.

## Les touches Control

Certaines touches Control signifient une chose pour Vim et une autre pour votre
jeu de raccourcis : `Ctrl+D` fait défiler dans Vim et ajoute la correspondance
suivante dans VS Code, `Ctrl+P` monte dans Vim et ouvre des fichiers dans la
plupart des éditeurs. **Paramètres → Raccourcis clavier → Vim** liste chaque
touche Control que connaît le mode Vim, pour le mode normal et pour le mode
insertion, et vous laisse donner chacune à Vim ou à Editora ;
**Raccourcis : Attribuer une touche Contrôle de Vim…** (`vim.setControlKey`)
fait de même depuis la palette. Une touche donnée à Editora fait ce à quoi le
jeu de raccourcis ci-dessus l’affecte.

Par défaut, Vim reçoit les touches que ses utilisateurs atteignent sans y
penser : le défilement, rétablir, la liste des sauts, l’incrément et le
décrément, la sélection en bloc et, en mode insertion, la suppression du mot ou
de la ligne avant le curseur. Editora garde la copie (`Ctrl+C`), la palette de
commandes et les fichiers (`Ctrl+P`), `Ctrl+G`, `Ctrl+N`, `Ctrl+H`, et `Ctrl+W`
du mode normal. Les combinaisons avec Alt et ⌘ restent toujours à Editora.

## Ce qui manque encore

- Le mode étiquettes de Sneak, easymotion après un opérateur, et vos propres
  fonctions Vimscript (`function!`), listes et dictionnaires.
- `=` en Python et en texte brut.
- Dans les champs de texte : les sélections en bloc (un champ a une seule
  sélection), la mise en évidence de la recherche, et les commandes `:` qui
  agissent sur des fichiers.
- Les extensions Lua de Neovim, qui sont hors du périmètre.

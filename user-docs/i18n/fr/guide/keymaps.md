---
title: Clavier et raccourcis
description: "Passez d’un des cinq jeux de raccourcis intégrés à l’autre et réaffectez n’importe quelle commande."
source: 9460edf453f0
---

Editora privilégie le clavier, et chaque action est une commande : la couche
clavier vous appartient donc entièrement.

## Les cinq jeux de raccourcis

Editora propose cinq jeux de raccourcis complets, à choisir dans
**Paramètres → Raccourcis clavier** ou avec `keymap.select` :

- **Emacs** (par défaut)
- **CUA**
- **Sublime Text**
- **VS Code**
- **IntelliJ IDEA**

Aucun n’est modal : ce sont des correspondances différentes entre combinaisons
et commandes, sur les mêmes identifiants de commande, si bien que changer de jeu
change les accélérateurs sans laisser de fonctionnalité de côté. Pour l’édition
modale de Vim, activez le [Mode Vim](/docs/vim) par-dessus n’importe lequel
d’entre eux. Le changement est **immédiat, sans redémarrage**, et toutes les
indications de raccourcis suivent : la barre de menus, les menus contextuels et
les listes déroulantes, les infobulles de la barre d’outils et des boutons, la
palette de commandes, les infobulles des fenêtres d’outils et les raccourcis de
la page Bienvenue. Les indications sont écrites dans la notation du jeu de
raccourcis et de la plateforme actifs : `Ctrl+Shift+P`, `⇧⌘P`, ou la notation
Emacs dans le jeu Emacs.

Annuler et basculer le commentaire ont aussi des combinaisons qu’on peut taper
sur les claviers où `/` demande Shift : `C-x u`, `C-_` et Ctrl+Shift+7 annulent
dans le jeu Emacs, et Ctrl+Shift+7 ou la barre oblique du pavé numérique
basculent un commentaire dans les autres jeux.

Sous macOS, les jeux autres qu’Emacs utilisent le plus souvent ⌘ là où la
[référence des raccourcis](/keybindings) indique Ctrl. Quelques combinaisons
diffèrent au-delà du modificateur, quand macOS réserve la combinaison évidente :
Remplacer est ⌥⌘F au lieu de Ctrl+H dans les jeux CUA, Sublime Text et VS Code,
par exemple. La palette de commandes affiche toujours la combinaison valable sur
votre machine. Emacs utilise Control sur toutes les plateformes.

La notation Emacs lit `C-` comme Ctrl, `M-` comme Alt (Option sous macOS) et
`S-` comme Shift, et une espace sépare les étapes d’une séquence : `C-x C-s` est
Ctrl+X, puis Ctrl+S.

## Les touches qui peuvent suivre un préfixe

Appuyez sur la première touche d’une séquence, comme `C-x` dans le jeu Emacs ou
`Ctrl+K` dans le jeu VS Code, et attendez un instant : une carte en bas de la
fenêtre liste toutes les touches qui peuvent suivre, avec la commande que
chacune lance. Une touche qui mène plus loin, comme `C-x v`, indique combien de
commandes se trouvent derrière elle, et appuyer dessus liste à son tour ces
touches. La liste suit le jeu de raccourcis en vigueur et vos propres
raccourcis, se répartit en colonnes quand elle est longue, et disparaît dès que
la séquence s’exécute ou est annulée.

La carte ne prend jamais le clavier : la touche suivante fait ce qu’elle aurait
fait sans elle. Une séquence tapée rapidement, comme `C-x C-s`, se termine avant
que la carte apparaisse, qui ne s’affiche donc jamais.

![Shelf.java après C-x dans le jeu Emacs : une carte en bas de la fenêtre liste, sur quatre colonnes, chaque touche qui peut suivre avec sa commande, comme C-s Save, C-f Find File…, o Other (Editor / Tool Window), et v +11 commands pour une touche qui mène plus loin](/screenshots/docs/keymap-prefix-card.png "La carte après C-x : chaque touche suivante et la commande qu’elle lance.")

## Menus et boutons au clavier

**Affichage : Activer la barre de menus** (`view.focusMenuBar`) ouvre le premier
menu, et les flèches parcourent ensuite la barre de menus. La commande est sur
F10 dans les jeux Emacs et IntelliJ IDEA, et sur Ctrl+Shift+F10 dans les jeux
CUA, VS Code et Sublime Text, où F10 fait avancer le débogueur. Sous macOS, la
barre de menus est celle du système : la commande indique alors d’utiliser le
raccourci propre au système.

La **touche Menu** ou **Shift+F10** (aussi sous macOS) ouvre le menu contextuel
de la ligne sélectionnée dans chaque liste, arbre et tableau, à hauteur de cette
ligne. Une ligne d’un menu contextuel ou d’une liste déroulante affiche la
touche de la commande qu’elle lance, comme le fait la barre de menus, et une
ligne qui supprime, abandonne, rétablit ou réinitialise quelque chose est
dessinée en rouge.

Chaque ligne d’un menu contextuel et chaque bouton d’un panneau est aussi une
commande : la palette l’atteint et vous pouvez lui donner une touche sous
[Réaffecter des commandes](#rebinding-commands). Une telle commande agit sur ce
qui a le clavier : la ligne sélectionnée, la carte ou l’onglet actif. S’il n’y a
rien, ou sur une ligne dont le menu ne la proposerait pas, la barre d’état le
signale et rien ne se passe. L’infobulle d’un bouton affiche la touche de sa
commande. Pour les listes des pages des Paramètres et des autres fenêtres, les
commandes **Liste** font ce que fait le menu d’une ligne : *Liste : Ouvrir*,
*Liste : Copier*, *Liste : Renommer…*, *Liste : Activer ou désactiver*,
*Liste : Supprimer*, *Liste : Monter* et *Liste : Descendre*.

Tab parcourt le contenu d’une fenêtre et saute la barre d’outils, les bandes
des fenêtres d’outils, les boutons d’en-tête d’une fenêtre d’outils et les
boutons de panneau qu’une commande lance aussi ; atteignez-les par leurs
commandes, la palette ou les menus.

## Les touches dans les champs de texte

Les touches d’édition de votre jeu de raccourcis fonctionnent aussi dans les
champs de texte d’Editora : la recherche de fichiers et chaque sélecteur et
invite, les barres de recherche de l’éditeur, les consoles, le terminal et les
cartes de la Carte du projet, et les champs des boîtes de dialogue. Dans le jeu
Emacs, ce sont `C-a` et `C-e`, `C-k` et `C-y`, et `M-DEL`, qui supprime le mot
avant le curseur (un dossier à la fois dans un chemin) ; dans les autres jeux,
Ctrl+V, Ctrl+X, Ctrl+C et Ctrl+Z (⌘ sous macOS). Un champ garde ses propres
touches Enter, Tab et Esc.

## Les touches du débogueur

Chaque jeu de raccourcis affecte les commandes du débogueur. Celles du jeu Emacs
sont listées dans [Débogage](/docs/debugging) ; en plus de celles-ci, `C-c C-d`
suivi de `r` redémarre, `v` affiche la valeur au curseur, `x` évalue, `w` ajoute
une surveillance, `l` liste les points d’arrêt, `m` les rend muets, `t` active
ou désactive le point d’arrêt de la ligne du curseur, `1` bascule un point
d’arrêt temporaire, `s` entre de façon ciblée, `f` redémarre le cadre et `h`
applique les modifications du code. Avec Shift, `C-c C-d S-u` exécute jusqu’au
curseur en passant tous les points d’arrêt, `C-c C-d S-a` se rattache à la
dernière adresse, et en Java `C-c C-d S-m` bascule un point d’arrêt de méthode,
`C-c C-d S-w` un point de surveillance de champ et `C-c C-d S-l` un
[point d’arrêt dans la lambda](/docs/debugging-breakpoints#lambda-breakpoints).
Les autres jeux n’ont pas de touches pour les points d’arrêt de méthode et les
points de surveillance de champ.

Les jeux CUA et Sublime Text utilisent les touches de fonction de VS Code :

| Touche | Action |
| --- | --- |
| F5 | Démarrer ou continuer |
| Shift+F5 | Arrêter |
| Ctrl+Shift+F5 | Redémarrer |
| F6 | Pause (CUA uniquement : dans Sublime Text, F6 est la vérification orthographique) |
| F9 | Activer/désactiver le point d’arrêt |
| Shift+F9 | Activer/désactiver un point d’arrêt dans la lambda (Java) |
| F10 | Pas par-dessus |
| F11 | Pas dans tant que le programme est en pause, sinon plein écran |
| Shift+F11 | Pas hors |
| Ctrl+Shift+Y | Ouvrir la fenêtre Débogage (⌘⇧Y sous macOS) |

Comme F11 ne fait Pas dans que lorsqu’un programme est en pause, le plein écran
a aussi Ctrl+Alt+F dans ces deux jeux (Ctrl+⌘F sous macOS). Le jeu VS Code a les
mêmes touches de débogage, avec F11 toujours sur Pas dans et Ctrl+Shift+D (⌘⇧D)
pour la fenêtre Débogage. Il n’a pas de touche pour le plein écran ; utilisez
**Fenêtre ▸ Basculer le plein écran** ou la palette.

Le jeu IntelliJ IDEA ajoute à ses touches de débogage habituelles Ctrl+F5
Redémarrer, Alt+F8 Évaluer, Ctrl+Alt+F8 Afficher la valeur au curseur,
Ctrl+Shift+F8 Points d’arrêt, Ctrl+Alt+Shift+F8 Activer/désactiver un point
d’arrêt temporaire (⌥⇧⌘F8 sous macOS), Ctrl+Alt+F9 Forcer l’exécution jusqu’au
curseur (⌥⌘F9 sous macOS), Shift+F7 Entrer de façon ciblée et Ctrl+F9 Appliquer
les modifications du code.

Certaines touches de débogage sont les mêmes dans tous les jeux. Tant que le
programme est en pause, Ctrl+Space complète une expression dans le champ
d’évaluation, la fenêtre Évaluer, une invite de surveillance et la condition et
le message de journal d’un point d’arrêt, et taper `.` ouvre la même liste. Dans
les champs d’évaluation, Shift+Enter commence un fragment de plusieurs lignes,
que Ctrl+Enter évalue ; les touches d’édition de votre jeu de raccourcis y
fonctionnent aussi. Alt+clic sur une expression dans l’éditeur l’évalue
([Évaluation rapide](/docs/debugging-values#quick-evaluate)).
Dans la fenêtre contextuelle de valeur d’Afficher la valeur au curseur, les
flèches déplacent et déplient, Enter déplie une ligne ou charge la page
suivante, Shift+Enter ajoute la ligne aux Espions, Ctrl+C (⌘C sous macOS) copie
sa valeur et Esc ferme la fenêtre. Voir
[Inspecter les valeurs](/docs/debugging-values#inspecting-values).

## Les combinaisons Java

Le jeu **IntelliJ IDEA** utilise les combinaisons d’IntelliJ pour les outils
Java :

| Combinaison | Commande |
| --- | --- |
| Alt+Enter | Corrections rapides |
| Shift+F6 | Renommer |
| F2 / Shift+F2 | Problème suivant / précédent |
| Ctrl+F1 | Afficher le problème au curseur |
| Alt+Insert | Générer (Nouveau dans l’arborescence Projet) |
| Ctrl+O / Ctrl+I | Redéfinir/implémenter des méthodes |
| Ctrl+Alt+L / Ctrl+Alt+O | Formater / organiser les imports |
| Ctrl+N, Ctrl+Alt+Shift+N | Aller au symbole dans l'espace de travail |
| Ctrl+Alt+B / Ctrl+Shift+B | Aller à l’implémentation / à la définition du type |
| Ctrl+H / Ctrl+Alt+H | Hiérarchie des types / des appels |
| Ctrl+P | Infos sur les paramètres |
| Ctrl+Shift+I | Aperçu de la définition |
| Ctrl+Shift+T | Fichier associé (test ⇄ classe) |
| Ctrl+Alt+V / C / F / M / P / N | Extraire une variable / une constante / un champ / une méthode, introduire un paramètre, incorporer |
| F6 / Ctrl+F6 | Déplacer / changer la signature |
| Ctrl+Alt+Shift+T | Refactoriser ceci |
| Ctrl+Alt+T | Entourer de |
| Ctrl+J | Insérer un extrait |
| Ctrl+Shift+Enter | Compléter l’instruction |
| Ctrl+Shift+Space | Complétion selon le type |
| Ctrl+Alt+Left / Right | Précédent / suivant |
| Ctrl+Shift+F10 | Exécuter le contexte du curseur : le test au curseur (la classe au-dessus de sa déclaration), sinon le `main` de la classe, sinon le fichier |
| Ctrl+U | Aller à la super-méthode |
| Ctrl+Alt+Shift+C | Copier le nom complet (Copy Reference d’IntelliJ) |
| Ctrl+Alt+F7 | Rechercher les utilisations |
| Ctrl+Shift+= / Ctrl+Shift+- (aussi sur le pavé numérique) | Tout déplier / tout replier |

Dans ce jeu, F2 n’est donc pas Renommer (c’est Shift+F6), et Alt+Insert n’est
Nouveau que dans l’arborescence Projet ; ailleurs, Nouveau fichier est
Ctrl+Alt+Insert. Sous macOS, le jeu suit celui d’IntelliJ : ⌘N est Générer dans
l’éditeur et Nouveau dans l’arborescence Projet, Nouveau fichier est ⌃⌘N, ⌃I
est Redéfinir/implémenter des méthodes, ⌘J est Insérer un extrait, ⌃⇧R exécute
le contexte du curseur, ⌘U va à la super-méthode, ⌘⇧= / ⌘⇧- déplient et replient tout, et ⌘[ / ⌘] reviennent
en arrière et vont en avant. Le zoom du texte garde Ctrl+= / Ctrl+- (⌘= / ⌘-). La
palette de commandes trouve aussi les commandes par les noms qu’IntelliJ et VS
Code leur donnent : **Optimize Imports**, **Show Context Actions**,
**Reformat Code**, **Find Usages**, **Go to Test**, **Copy Reference**,
**Show Call Hierarchy**, **Find Action**, **Super Method** et d’autres ; tapé
en entier, un tel nom arrive en tête. Dans ce jeu, les menus affichent Alt+Enter pour Actions de code. Le
jeu **VS Code** affecte Ctrl+F12 à Aller à l’implémentation, Alt+F12 à Aperçu de
la définition, Ctrl+T à Aller au symbole dans l'espace de travail, Shift+Alt+F à
Formater le document, Shift+Alt+O à Organiser les imports et Ctrl+Shift+Space à
Aide à la signature (⌘F12, ⌥F12, ⌘T, ⇧⌥F, ⇧⌥O et ⇧⌘Space sous macOS). Le jeu
**CUA** a les mêmes touches de serveur de langage que VS Code : F2 Renommer, F12
Aller à la définition, Shift+F12 Rechercher les références, Ctrl+.
Actions de code (⌘. sous macOS) et Shift+Alt+F Formater le document. Ctrl+Space
ouvre la liste d’autocomplétion dans tous les jeux sauf Emacs, où il pose la
marque et où `C-M-i` ou `M-/` complète. **Sublime Text**
ajoute Ctrl+Shift+R Aller au symbole dans l'espace de travail (⌘⇧R) et
Shift+Alt+F Formater le document. Le jeu **Emacs** par défaut regroupe les
commandes du serveur de langage sous un préfixe `C-c l` (`C-c l a` actions de
code, `C-c l g` générer, `C-c l t` refactoriser ceci, `C-c l r` renommer,
`C-c l f` formater, `C-c l o` organiser les imports, `C-c l e` problème au
curseur, `C-c l u` annuler la dernière refactorisation, et d’autres), `M-g s`
pour Aller au symbole dans l'espace de travail, avec `M-g M-n` / `M-g M-p` pour le problème suivant et précédent et `M-,` /
`C-M-,` pour revenir en arrière et aller en avant. Tous les jeux affectent
Précédent et Suivant. La page [Raccourcis clavier](/keybindings) les liste tous.

## Réaffecter des commandes

La page **Paramètres → Raccourcis clavier** liste chaque commande avec sa
combinaison actuelle. **Aide → Raccourcis clavier** (`help.keyboardShortcuts`,
*Raccourcis clavier* dans la palette) l’ouvre depuis n’importe où. Cliquez sur
une ligne, ou atteignez-la avec les flèches et appuyez sur Enter, pour afficher
ses boutons :

- **Enregistrer** capture une nouvelle combinaison. Les séquences de plusieurs
  touches comme `C-x C-s` fonctionnent. Le champ affiche la combinaison dans la
  notation du jeu actif (`Ctrl+Shift+K`, `⇧⌘K`, ou `C-S-k` dans le jeu Emacs),
  tout comme la question sur une combinaison en conflit et le message de la
  barre d’état. Enter l’enregistre et Esc annule.
- **Réinitialiser** rétablit la combinaison par défaut de cette commande. Si une
  autre commande a pris cette combinaison, Editora demande d’abord, car l’autre
  commande la perd.
- **Supprimer** retire le raccourci de la commande. Delete ou Backspace sur une
  ligne fait de même. Un raccourci que vous avez supprimé ou réinitialisé
  revient avec
  [Édition : Annuler la dernière suppression](/docs/undo-history#undo-last-removal).
- **Réinitialiser tous les raccourcis** efface toutes les personnalisations du
  jeu utilisé. Les personnalisations faites dans un autre jeu restent avec ce
  jeu.

Une combinaison ne peut pas commencer par une touche qui saisit un caractère,
comme une lettre, un chiffre, une ponctuation ou Space sans autre modificateur
que Shift. Affectée, cette touche lancerait la commande partout où vous tapez :
Editora la refuse donc et vous demande d’ajouter Ctrl, Alt ou un autre
modificateur. Quand une nouvelle combinaison entre en conflit avec des
raccourcis existants, Editora les liste et demande avant de l’affecter.

![Les Paramètres sur la page Raccourcis clavier : le menu du jeu de raccourcis réglé sur Emacs, et en dessous une liste filtrable de toutes les commandes avec leur combinaison ou Non défini](/screenshots/docs/settings-keymaps.png "Paramètres → Raccourcis clavier : choisissez un jeu, puis réaffectez n’importe quelle commande de la liste en dessous.")

Le champ **Filtrer les commandes…** cherche chaque mot que vous tapez, dans
n’importe quel ordre : `save file` trouve donc **Fichier : Enregistrer**. Vous
pouvez aussi taper une combinaison dans n’importe quelle notation : `Ctrl+S`,
`C-s`, `⇧⌘S` ou une séquence comme `Ctrl+K Ctrl+W` liste les commandes
affectées à cette combinaison, écrite comme l’écrit le jeu actif.

Les changements s’appliquent immédiatement dans toutes les fenêtres. Vos
personnalisations sont enregistrées dans `settings.json` (le nom `keymap` plus
des entrées par commande) et se superposent au jeu actif : vous ne stockez que
ce que vous changez. Les personnalisations sont conservées **par jeu de
raccourcis** : changer de jeu ne retire pas de touches sans rapport, et revenir
au jeu précédent rétablit les réaffectations que vous y aviez faites. Les
raccourcis des commandes qu’aucun jeu n’affecte par défaut (macros
enregistrées, outils externes et configurations d’exécution) vous suivent
plutôt dans le nouveau jeu. Quand le nouveau jeu utilise déjà cette
combinaison, ou qu’elle entrerait en conflit avec une de ses combinaisons, le
raccourci reste avec le jeu dans lequel il a été créé et revient quand vous y
revenez.

Vos personnalisations forment **un seul ensemble pour tous les systèmes
d’exploitation**. Dans un jeu qui a une forme macOS (CUA, VS Code, IntelliJ IDEA
et Sublime Text), une combinaison enregistrée avec Ctrl s’utilise avec ⌘ sur un
Mac, et une combinaison enregistrée avec ⌘ sur un Mac s’utilise avec Ctrl sous
Windows et Linux. Les combinaisons du jeu Emacs sont les mêmes partout. Une
combinaison que seul un Mac peut taper (la touche Control dans un jeu qui met ⌘
là où les autres ont Ctrl, ou ⌘ dans le jeu Emacs) reste propre au Mac, et
Windows et Linux gardent la combinaison qu’ils avaient pour cette commande.
La [Synchronisation des paramètres](/docs/settings-sync#shortcuts) peut emporter
vos personnalisations, pour tous les jeux, sur vos autres ordinateurs ; le jeu
qu’utilise chacun reste le sien.

## Les pages de référence

- La page [Commandes](/commands) liste toutes les commandes regroupées par
  domaine, avec leur description et leur combinaison par défaut dans chaque jeu.
- La page [Raccourcis clavier](/keybindings) montre les raccourcis de chaque jeu
  regroupés par domaine, avec un onglet par jeu.

## Mode Vim

Le [Mode Vim](/docs/vim) (alpha) n’est pas un sixième jeu de raccourcis mais une
couche par-dessus celui que vous choisissez : Vim prend les touches dont il a
besoin, et les combinaisons du jeu font tout le reste.
**Paramètres → Raccourcis clavier → Vim** l’active et indique quelles touches
Control vont à Vim et lesquelles au jeu de raccourcis.

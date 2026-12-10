---
title: Terminal
description: "Des shells sur cette machine, un hôte distant, un conteneur ou WSL, avec l’intégration du shell, la recherche dans l’historique, des liens cliquables, et des programmes exécutés ou débogués dans un onglet."
source: 05085f5a6a11
---

La fenêtre d’outils **Terminal** exécute des shells dans Editora, un par onglet, en bas de
la fenêtre : sur votre ordinateur, ou là où s’exécutent les commandes d’un projet,
sur un [hôte distant](#terminals-on-a-host-in-a-container-or-in-wsl), dans un conteneur
de développement ou dans une distribution WSL. Un terminal qui a le focus garde le clavier, donc
Ctrl+C, Escape et les raccourcis de votre shell fonctionnent comme dans n’importe quel terminal.
Ses couleurs suivent le thème de l’éditeur, sauf si vous
[choisissez un thème de terminal](#colors-and-font), sa police est celle de l’éditeur, et un
Ctrl+clic (⌘-clic sous macOS) sur un nom de fichier dans la sortie ouvre ce fichier dans
l’éditeur.

## Ouvrir un terminal

**Fenêtre d’outils : Terminal** (`tool.terminal`) affiche la fenêtre d’outils et démarre un
shell s’il n’y en a aucun. Quand le Terminal est ouvert mais que le clavier est
ailleurs, elle déplace le clavier dans le terminal ; lancez-la depuis le
terminal pour masquer la fenêtre. Les shells d’un Terminal masqué continuent de tourner, et la
bascule suivante les fait réapparaître. Le menu Fenêtre contient **Terminal** et **Nouveau
terminal**, et le menu Fichier contient **Ouvrir un terminal ici**.

![La fenêtre d’outils Terminal sous l’éditeur, qui exécute git status --short et git log --oneline dans le dossier du projet](/screenshots/docs/terminal.png "La fenêtre d’outils Terminal, démarrée dans le dossier du projet.")

| Action | Commande | Emacs | IntelliJ IDEA | VS Code, CUA, Sublime Text |
| --- | --- | --- | --- | --- |
| Afficher, activer ou masquer le Terminal | `tool.terminal` | `M-0` | Alt+F12 (⌥F12 sous macOS) | Ctrl+\` |
| Ouvrir un autre terminal | `terminal.new` | (palette) | (palette) | Ctrl+Shift+\` |
| Revenir à l’éditeur en laissant le Terminal ouvert | `terminal.focusEditor` | Shift+Escape | Shift+Escape | Shift+Escape |
| Fermer le terminal sélectionné | `terminal.close` | (palette) | (palette) | (palette) |
| Rechercher dans le terminal sélectionné | `terminal.find` | (palette) | (palette) | (palette) |
| Onglet de terminal suivant ou précédent | `terminal.next`, `terminal.previous` | (palette) | (palette) | (palette) |
| Renommer l’onglet sélectionné | `terminal.rename` | (palette) | (palette) | (palette) |
| Déplacer l’onglet sélectionné à gauche ou à droite | `terminal.moveTabLeft`, `terminal.moveTabRight` | (palette) | (palette) | (palette) |

Dans Ctrl+\`, Ctrl reste la touche Control sous macOS, comme dans VS Code. Lancez les commandes
marquées (palette) depuis la palette de commandes, qui fonctionne aussi depuis un
terminal (voir [Touches](#keys)). Dans un terminal, la recherche, le changement d’onglet et
le déplacement d’onglet ont aussi leurs propres touches, les mêmes dans tous les jeux de raccourcis : voir
[Les touches propres au terminal](#the-terminals-own-keys). Le **+** à l’extrémité droite
de la barre d’onglets ouvre aussi un autre terminal.

Un Terminal laissé ouvert quand Editora se ferme est rouvert au démarrage suivant, avec
un nouveau shell ; il démarre sans prendre le clavier à l’éditeur.

## Onglets de terminal

Chaque onglet porte une pastille indiquant où s’exécute son shell (**Local**, ou le nom de l’hôte,
du conteneur ou de la distribution). Son titre est celui que définit le shell ou son
programme ; sinon, pendant que le shell exécute quelque chose, le nom de ce programme
(`vim`, `npm`, `ssh`) ; sinon le nom de son dossier actuel. Pointer l’onglet
affiche le dossier complet. Les onglets de même titre sont numérotés : `project`,
`project (2)`. Le nom du programme est lu sur cet ordinateur, donc un onglet sur un hôte,
dans un conteneur ou dans WSL affiche son dossier à la place.

Le menu contextuel d’un onglet contient **Renommer l’onglet…**, **Nouveau terminal**, **Fermer**,
**Fermer les autres onglets**, **Fermer les onglets à droite**, **Déplacer l’onglet à gauche**,
**Déplacer l’onglet à droite** et [**Déplacer dans l’éditeur**](#a-terminal-in-an-editor-tab).
**Terminal : Fermer les autres terminaux** (`terminal.closeOthers`) et **Terminal :
Fermer les terminaux à droite** (`terminal.closeRight`) font la même chose depuis la
palette. Un onglet renommé garde son nom quoi que définisse son shell ;
le renommer avec un nom vide lui rend le titre du shell. Faites glisser un onglet par
son en-tête pour le déplacer.

Quand un programme fait sonner la cloche dans un onglet que vous ne voyez pas, l’onglet est marqué jusqu’à ce
que vous le regardiez. Une [notification](#notifications-and-the-clipboard) d’un
programme le marque aussi, dans la couleur d’accent.

Un onglet se ferme quand vous cliquez sur son **✕**, lancez **Terminal : Fermer le terminal**, ou que le
shell se termine (`exit`, ou Ctrl+D à une invite vide). Quand le dernier shell se termine
ou que son onglet se ferme, la fenêtre d’outils Terminal se masque et l’éditeur reprend le
clavier. Fermer la fenêtre arrête ses shells. Fermer un onglet, une fenêtre ou
Editora pendant qu’un shell exécute un programme
[demande d’abord](#closing-a-busy-terminal).

## Un terminal dans un onglet de l’éditeur

**Déplacer dans l’éditeur**, dans le menu contextuel d’un onglet de terminal, dans le menu Fenêtre
ou sous la forme **Terminal : Déplacer dans l’éditeur** (`terminal.moveToEditor`), affiche le
terminal sélectionné comme un onglet de l’éditeur à côté de vos fichiers, comme le fait le terminal
d’IntelliJ. Son shell continue de tourner et garde ce qu’il a affiché. Sans terminal ouvert,
Déplacer dans l’éditeur en ouvre un nouveau dans l’éditeur.

Le menu contextuel de l’onglet de l’éditeur le renomme, le ferme, ou le remet en place avec
**Déplacer dans la fenêtre Terminal** (`terminal.moveToToolWindow`), qui ouvre le
Terminal avec ce terminal sélectionné. Le fermer demande d’abord quand son shell exécute
quelque chose, comme dans la fenêtre d’outils, et fermer la fenêtre le liste avec les
autres.

## Ouvrir un terminal ici

**Ouvrir un terminal ici** ouvre un nouvel onglet de terminal dans un dossier précis. Il se trouve dans
le menu contextuel d’un onglet, le menu contextuel de l’arborescence Projet, le menu du
fil d’Ariane et le menu Fichier, et c’est la commande **Fichier : Ouvrir un terminal
ici** (`file.openTerminal`), qui utilise le dossier du fichier actif. Sur un
dossier de l’arborescence Projet, il utilise ce dossier ; sur un fichier, le dossier du fichier.
Si la fenêtre d’outils Terminal n’avait pas encore de shell, elle s’ouvre avec ce seul onglet, et non
avec un second shell dans le dossier du projet à côté.

Pour utiliser plutôt l’application de terminal de votre système, activez **Paramètres → Terminal →
« Ouvrir un terminal ici » utilise le terminal du système**. Ouvrir un terminal ici lance alors
l’application de terminal de votre système, et la fenêtre d’outils Terminal n’est pas touchée.

Sur un fichier ou un dossier d’un [projet distant](/docs/remote), Ouvrir un terminal ici
ouvre un terminal sur cet hôte, dans ce dossier, quel que soit le paramètre du
terminal du système. En [mode interface simple](/docs/workspace-layout#focus-modes), les menus
contextuels allégés ne le proposent pas ; la commande fonctionne toujours.

Pour un [déploiement](/docs/deployments), **Exécuter → Déploiement → Ouvrir un terminal dans
le déploiement** (`deploy.terminal`) ouvre un onglet sur l’hôte, dans le dossier du
déploiement.

## Où démarre un shell

Un nouveau shell démarré depuis la fenêtre d’outils Terminal, plutôt que par Ouvrir un
terminal ici, démarre dans le premier de ces dossiers qui s’applique :

1. Le dossier du projet : sur cet ordinateur, ou sur son hôte pour un
   [projet distant](/docs/remote).
2. Le dossier du fichier actif, quand c’est un fichier sur cet ordinateur.
3. Votre dossier personnel.

Sur cet ordinateur, le shell est celui que nomme **Paramètres → Terminal → Shell**,
ou sinon le vôtre :

- **macOS et Linux :** votre shell de connexion (`$SHELL`), démarré comme shell de connexion
  pour qu’il lise votre profil. Sans `$SHELL`, c’est zsh sous macOS et bash sous
  Linux, sinon `sh`.
- **Windows :** PowerShell 7 (`pwsh`) quand il est installé, sinon Windows
  PowerShell, sinon l’invite de commandes (`%COMSPEC%`, `cmd.exe`).

Le paramètre prend un chemin ou un programme de votre `PATH`, suivi d’éventuels
arguments, comme `/bin/bash --norc` ou `pwsh -NoLogo`. Un shell nommé sans
arguments démarre comme shell de connexion (sous Windows, seuls bash et zsh le font). Quand
le shell qu’il nomme est introuvable ou ne peut pas être lancé, le terminal démarre votre propre shell
à la place et la barre d’état indique pourquoi.

Le shell s’exécute avec les mêmes ajouts au `PATH` que les programmes qu’exécute Editora, et
avec `TERM=xterm-256color`, `COLORTERM=truecolor`, `TERM_PROGRAM=Editora` et
`TERM_PROGRAM_VERSION` définis.

## Terminaux sur un hôte, dans un conteneur ou dans WSL

Un dossier dont les commandes s’exécutent ailleurs y obtient aussi son terminal : le
terminal d’un projet distant est un shell sur son hôte SSH, et un dossier dont les outils
s’exécutent dans un [conteneur de développement](/docs/remote#tools-in-a-container) ou une
[distribution WSL](/docs/remote#tools-in-wsl-windows) obtient un shell à l’intérieur.
La pastille de l’onglet nomme l’hôte, le conteneur ou la distribution, pour que vous sachiez d’un
coup d’œil où une commande va s’exécuter. Ils font partie de [Distant](/docs/remote),
qui est en bêta.

- **C’est un vrai terminal.** vim, htop, less et le redimensionnement fonctionnent, comme dans `ssh`.
- **C’est le shell de connexion du compte sur place** : `$SHELL`, sinon bash, sinon sh.
  Paramètres → Terminal → Shell nomme un programme sur cet ordinateur, il n’est donc jamais
  envoyé à un hôte.
- **Seulement aux endroits autorisés.** Un terminal y exécute des commandes, il ne s’ouvre donc que
  là où Editora peut exécuter des commandes : un hôte que vous avez
  [autorisé](/docs/remote#allowing-a-host-to-run-commands), ou un
  [conteneur](/docs/remote#allowing-a-container) ou une
  [distribution](/docs/remote#allowing-a-distribution) autorisés. C’est la même autorisation
  qu’utilisent Exécuter, Git et les serveurs de langage.
- **Il s’ouvre sans figer la fenêtre.** L’onglet indique *Connexion à …*
  jusqu’à ce que le shell soit là.
- **Chaque terminal sur un hôte SSH utilise l’un des canaux de la connexion réservés aux
  programmes de longue durée**, comme une exécution ou un serveur de langage. Quand tous sont
  utilisés, en ouvrir un autre le signale ; fermez d’abord un terminal ou arrêtez un programme.

**Quand la connexion tombe**, l’hôte arrête le shell et les programmes à son
premier plan, comme quand une session `ssh` tombe. Les programmes démarrés avec
`nohup` ou dans tmux ou screen survivent. L’onglet garde ce qu’il a affiché sous un
bandeau **Connexion perdue** avec **Se reconnecter**, qui démarre un nouveau shell dans le
même dossier une fois la connexion revenue.

Dans un conteneur ou WSL, il n’y a pas de connexion à perdre : quand le conteneur s’arrête,
le shell se termine et son onglet se ferme. Fermer un terminal arrête aussi le shell dans le
conteneur.

## Intégration du shell

Avec bash ou zsh, le terminal sait où se trouve le shell et où chaque commande
commence et finit. Editora démarre le shell avec un petit script à lui qui
exécute d’abord vos fichiers de démarrage habituels (`~/.bash_profile`, `~/.zshrc` et les
autres), donc votre invite, vos alias et votre `PATH` sont comme toujours, et aucun de vos
fichiers n’est modifié. Cela fonctionne de la même façon sur un hôte, dans un conteneur et dans WSL,
où le script est gardé dans `~/.cache/editora`.

Ce que cela vous apporte :

- **L’onglet suit le dossier du shell**, sur n’importe quelle machine, et les chemins relatifs
  de la sortie ouvrent le bon fichier (voir
  [Ouvrir des fichiers et des liens](#open-files-and-links-from-the-output)).
- **Nouveau terminal ici**, dans le menu contextuel du terminal, ouvre un autre onglet dans
  le dossier actuel du shell.
- **Sautez d’une invite à l’autre** avec **Ctrl+Shift+Up** et **Ctrl+Shift+Down**
  (**⌘↑** et **⌘↓** sous macOS), pour remonter là où chaque commande a commencé.
- **Copier la sortie de la dernière commande**, dans le menu contextuel, copie ce que la dernière
  commande a affiché. L’élément n’est présent que quand le shell a marqué ses
  invites.

Elle est activée par défaut ; désactivez-la avec **Paramètres → Terminal → Intégration
du shell**, ce qui s’applique à partir du prochain terminal que vous ouvrez. Un terminal
démarre sans elle :

- avec d’autres shells, comme fish ou PowerShell ;
- avec un bash ou un zsh qui s’exécute sous Windows même, comme Git Bash (un terminal
  WSL l’a) ;
- quand **Paramètres → Terminal → Shell** donne au shell ses propres arguments,
  comme `/bin/bash --norc`. Seul un shell nommé seul, ou avec juste `-l`,
  l’obtient.

## Rechercher dans le terminal

**Ctrl+Shift+F** (**⌘F** sous macOS), **Terminal : Rechercher** (`terminal.find`), ou
**Rechercher…** dans le menu contextuel du terminal ouvre une barre de recherche au-dessus du
terminal. Chaque correspondance dans l’historique et à l’écran est mise en évidence, et
la correspondance courante part de la plus récente :

- **Enter** va à la correspondance suivante vers le haut, vers la sortie plus ancienne, et **Shift+Enter**
  vers le bas. Les deux reviennent au début une fois au bout.
- **Aa** respecte la casse.
- **Escape** ferme la barre et rend le clavier au shell.

La barre compte les correspondances, jusqu’à 1 000 ; au-delà, elle indique *1000+* et garde
les plus récentes. Les correspondances restent sur leur texte quand d’autres sorties défilent. Le texte
sélectionné sur une ligne, s’il y en a, est ce par quoi la barre commence.

![La fenêtre d’outils Terminal après git log --oneline, avec la barre de recherche ouverte par-dessus : map saisi, chaque correspondance mise en évidence dans les sujets des commits, 4 sur 4, une bascule Aa, des flèches haut et bas et un bouton de fermeture](/screenshots/docs/terminal-find.png "La recherche dans le terminal met en évidence chaque correspondance de l’historique et les compte.")

## Touches

Tant qu’un terminal a le focus, les touches vont au shell, pas à Editora :

- **Ctrl+C** interrompt le programme en cours, **Ctrl+W** supprime un mot, et
  **Ctrl+R** recherche dans l’historique du shell.
- **Escape** atteint vim, less et les autres programmes plein écran. **Shift+Escape**
  (`terminal.focusEditor`) est le moyen de revenir à l’éditeur sans fermer
  le Terminal.
- Les séquences de touches appartiennent au shell : dans le jeu de raccourcis Emacs, `C-x` et les
  séquences `M-g …` dans le terminal sont celles d’Emacs ou de readline, pas
  celles d’Editora.

Seules quelques commandes atteignent encore Editora depuis un terminal. Par défaut, ce sont :

- les bascules de fenêtres d’outils (`tool.*`), pour ouvrir l’arborescence Projet ou masquer
  le Terminal sans le quitter ;
- la palette de commandes (`palette.show`) ;
- Rechercher partout (`search.everywhere`) ;
- les commandes du terminal (`terminal.*`).

Même celles-ci n’atteignent Editora que par une touche dont un shell n’a pas l’usage, comme un
raccourci Ctrl+Shift ou Alt+Shift, Ctrl+\`, ou Alt+F12. Une touche qu’utilise un shell va au
shell quoi que le jeu de raccourcis lui associe : un simple Ctrl+lettre, Ctrl+chiffre,
Alt+lettre ou Alt+chiffre, et toute touche sans Ctrl ni Alt, touches F comprises. Ainsi,
le Ctrl+K d’IntelliJ, le Ctrl+B et F1 de VS Code, les fenêtres d’outils `M-1` … `M-9` du jeu Emacs
et Alt+1 … Alt+9 d’IntelliJ vont au shell. Une commande ne passe
que si son raccourci est une seule combinaison.

Parmi les commandes de la liste, deux sortes passent sur n’importe quelle touche :

- les propres commandes du Terminal (`tool.terminal` et `terminal.*`), pour qu’il y ait
  toujours une issue : `M-0` dans le jeu Emacs et Shift+Escape dans tous les
  jeux fonctionnent depuis un terminal ;
- le `M-x` du jeu Emacs, qui ouvre la palette de commandes depuis un terminal.

Sous macOS, chaque raccourci ⌘ atteint aussi Editora, listé ou non, puisqu’un shell
n’a pas l’usage de ⌘. Les touches ⌘ propres au terminal, ci-dessous, restent au terminal.

Modifiez la liste dans **Paramètres → Terminal → Commandes qui atteignent Editora** :
des entrées séparées par des virgules, où une entrée est un identifiant de commande, ou finit par `.*`
pour couvrir toutes les commandes qui commencent ainsi. Une entrée peut aussi être une touche,
écrite comme l’écrivent les jeux de raccourcis d’Editora, par exemple `M-1` : cette touche atteint alors
Editora quelle que soit la commande qui lui est associée. Toutes les autres touches restent au shell.
Les modifications s’appliquent aux terminaux ouverts.

### Les touches propres au terminal

Celles-ci appartiennent au terminal lui-même, dans tous les jeux de raccourcis, et n’atteignent ni le
shell ni le jeu de raccourcis d’Editora :

| Action | Linux et Windows | macOS |
| --- | --- | --- |
| Copier la sélection | Ctrl+Shift+C, Ctrl+Insert | ⌘C |
| Coller | Ctrl+Shift+V, Shift+Insert | ⌘V |
| [Rechercher](#find-in-the-terminal) | Ctrl+Shift+F | ⌘F |
| [Sauter à l’invite précédente ou suivante](#shell-integration) | Ctrl+Shift+Up, Ctrl+Shift+Down | ⌘↑, ⌘↓ |
| Onglet de terminal suivant ou précédent | Ctrl+PageDown, Ctrl+PageUp | Ctrl+PageDown, Ctrl+PageUp |
| Déplacer l’onglet sélectionné à droite ou à gauche | Ctrl+Shift+PageDown, Ctrl+Shift+PageUp | Ctrl+Shift+PageDown, Ctrl+Shift+PageUp |
| Faire défiler l’historique d’une page vers le haut ou le bas | Shift+PageUp, Shift+PageDown | Shift+PageUp, Shift+PageDown |
| Aller en haut de l’historique, ou revenir à l’invite | Shift+Home, Shift+End | Shift+Home, Shift+End |

Les touches d’historique font défiler l’historique du terminal. Dans un programme plein écran
comme vim ou less, qui n’a pas d’historique de défilement, elles vont au programme.

### Programmes qui demandent plus de touches

Un terminal ne sait normalement pas distinguer certaines touches : Ctrl+I est Tab, Ctrl+M est Enter,
et Escape est le début de chaque touche Alt. Les programmes qui connaissent le **protocole clavier
kitty**, comme Neovim, Helix, fish et nushell, demandent au terminal
des touches sans ambiguïté, et le terminal d’Editora les leur donne : Escape seul,
Ctrl+I distinct de Tab, Shift+Enter comme touche à part entière, et, quand le programme
le demande, les répétitions et relâchements de touches. Rien n’est à activer. Un programme qui
ne le demande pas, et votre shell à son invite, reçoivent les touches de terminal habituelles, et la
demande d’un programme plein écran prend fin avec lui.

### Alt et Option

Sous Linux et Windows, Alt est la touche Méta du shell : Alt+B et Alt+F se déplacent par
mots dans readline, comme `M-b` et `M-f`. Sous macOS, Option tape les caractères
que votre disposition de clavier y place, comme @ [ ] { } sur bien des dispositions. Activez
**Paramètres → Terminal → Touche Option comme Méta (macOS)** pour faire d’Option la
touche Méta du shell à la place.

### Copier et coller

Les commandes Copier et Coller propres au terminal sont **Ctrl+Shift+C** et **Ctrl+Shift+V**
(**⌘C** et **⌘V** sous macOS), ainsi que **Ctrl+Insert** et **Shift+Insert** comme dans
d’autres terminaux. Les simples Ctrl+C et Ctrl+V appartiennent au shell. Dans un programme qui
lit la souris, comme htop, vim ou tmux, maintenez **Shift** pour sélectionner du texte
au lieu de cliquer dans le programme.

Sélectionner du texte :

- **Faites glisser** pour sélectionner. La sélection s’arrête à la limite entre caractères
  la plus proche du pointeur, et ce qui est mis en évidence est exactement ce qui est copié.
- Un **double-clic** sélectionne un mot et un **triple-clic** une ligne.
- **Faites glisser au-delà du haut ou du bas** du terminal pour faire défiler l’historique pendant
  la sélection ; plus le pointeur est loin, plus le défilement est rapide.
- **Alt+glisser** (**Option+glisser** sous macOS) sélectionne un bloc de colonnes, comme
  une colonne de `ls -l` ; il est copié une rangée par ligne. Là où votre bureau
  déplace les fenêtres avec Alt+glisser, comme GNOME et KDE, utilisez **Ctrl+Alt+glisser**.
- Taper n’efface pas la sélection, vous pouvez donc taper une commande sous une
  sélection de la sortie au-dessus. La sélection disparaît quand le texte sous elle
  est redessiné, et reste sur son texte quand vous redimensionnez le terminal.
- **Paramètres → Terminal → Copier à la sélection** copie une sélection dans le presse-papiers
  dès que vous la faites.

Sous Linux, une sélection est aussi la *sélection primaire* que les autres applications Linux collent
avec le bouton du milieu de la souris, et un **clic du milieu** dans le terminal colle la
sélection primaire. Cela utilise `wl-copy` et `wl-paste` sous Wayland, ou `xclip` ou
`xsel` sous X11 ; sans eux, et sous macOS et Windows, un clic du milieu colle
le presse-papiers.

Le menu contextuel du terminal contient Copier, Coller, Tout sélectionner, Copier la sortie de la dernière
commande, Effacer l’historique, Nouveau terminal ici et Rechercher…, et, sur un lien, Ouvrir le
lien et Copier l’adresse du lien (voir
[Ouvrir des fichiers et des liens](#open-files-and-links-from-the-output)). Effacer
l’historique supprime l’historique et garde ce qui est à l’écran.

Un collage est du texte, jamais des frappes : les caractères de contrôle du presse-papiers sont
retirés, donc un collage ne peut pas lancer une commande tout seul ni terminer trop tôt le collage
encadré (bracketed paste) de bash. Coller plusieurs lignes dans un programme qui exécuterait chaque ligne
dès son arrivée, comme `sh`, un REPL ou un ancien shell distant, demande d’abord, avec
**Annuler** par défaut. bash et zsh marquent un collage et ne demandent jamais. **Ne plus
demander** dans la question désactive **Paramètres → Terminal → Confirmer le collage de
plusieurs lignes**.

## Ouvrir des fichiers et des liens depuis la sortie

Maintenez **Ctrl** (**⌘** sous macOS) et pointez un nom de fichier, un chemin ou une URL dans la
sortie du terminal : il est souligné quand il peut être ouvert. Cliquez pour l’ouvrir :

- **Un fichier** s’ouvre dans l’éditeur. Une position après lui, telle que l’affichent les compilateurs, les lanceurs
  de tests et les traces de pile (`src/Main.java:42` ou
  `src/Main.java:42:7`), place le curseur sur cette ligne et cette colonne.
- **Un dossier** est révélé dans l’arborescence Projet.
- **Une URL** (`http`, `https`, `ftp`, `ftps` ou `mailto`) s’ouvre dans votre navigateur
  ou votre application de messagerie. Une URL `file://` est traitée comme le chemin qu’elle nomme, y compris une
  qui nomme cet ordinateur, telle que les écrit `ls --hyperlink`.

Un chemin relatif est lu par rapport au dossier actuel du shell, donc un nom seul venu de
`ls` ou un chemin venu de `grep -n` fonctionne tel qu’affiché. Sur un hôte, c’est un chemin sur
l’hôte, et le fichier s’ouvre depuis là. Seul un chemin qui existe est
souligné, donc les mots ordinaires ne deviennent jamais des liens. Sur un lien, le menu contextuel
du terminal contient **Ouvrir le lien**, qui fait la même chose que le clic, et
**Copier l’adresse du lien**.

**Les hyperliens qu’affichent les programmes** fonctionnent de la même façon. Des outils comme
`ls --hyperlink`, gcc et git peuvent marquer du texte comme lien vers une adresse de leur
choix (hyperliens OSC 8) ; Ctrl+clic ouvre cette adresse. Quand le texte
n’est pas l’adresse elle-même, le pointer en maintenant Ctrl affiche d’abord l’adresse
réelle. Seuls les liens `http`, `https`, `ftp`, `mailto` et `file` s’ouvrent.

Un simple clic n’ouvre jamais un lien : il commence une sélection, ou va à un programme
comme vim ou tmux qui lit la souris.

## Notifications et presse-papiers

**Notifications.** Un programme peut demander une notification du bureau, comme le fait une longue
compilation ou une série de tests quand elle se termine ; Editora comprend les deux formes
courantes, OSC 9 et OSC 777. Par exemple :

```sh
make; printf '\e]777;notify;make;finished\a'
```

L’onglet de la notification est marqué si vous ne le voyez pas, et la notification
arrive sur votre bureau sauf si vous regardez ce terminal dans la fenêtre qui a
le focus. Elle est affichée avec `notify-send` sous Linux (ou directement par le
service de notifications du bureau quand cet outil n’est pas installé), avec
le Centre de notifications sous macOS, et sous forme de toast sous Windows. Un terminal envoie
au plus une notification toutes les deux secondes ; les autres ne font que marquer son onglet. Désactivez la
partie bureau avec **Paramètres → Terminal → Notifications du bureau**.

**Le presse-papiers.** Un programme peut placer du texte dans votre presse-papiers (OSC 52), c’est
ainsi que tmux et les éditeurs en terminal copient via SSH. Un programme ne peut jamais lire le
presse-papiers : une telle demande reste sans réponse. Désactivez les écritures avec **Paramètres →
Terminal → Autoriser les programmes à copier dans le presse-papiers**.

## Taper sur une connexion lente

Sur une liaison lente vers un hôte, ce que vous tapez apparaît aussitôt, atténué, avant que le
shell ne le renvoie, et est remplacé par le vrai écho quand il arrive. C’est la
**saisie anticipée**. Elle ne démarre qu’une fois que les échos prennent plus de 100 ms, donc un shell sur
cet ordinateur n’est jamais concerné, et elle reste hors des programmes plein écran comme
vim. Désactivez-la avec **Paramètres → Terminal → Saisie anticipée**.

## Exécuter et déboguer des programmes dans un terminal

Les programmes qui dessinent à l’écran, lisent des touches isolées ou demandent un mot de passe ont besoin
d’un vrai terminal, ce que ne sont pas les consoles Exécuter et Débogage. Pour ceux-là :

- L’option **Console :
  Exécuter dans un onglet Terminal** d’une [configuration d’exécution](/docs/run-debug#run-configurations) exécute son programme dans la fenêtre d’outils Terminal. Une
  étape avant lancement s’exécute toujours dans la console Exécuter.
- **Exécuter plutôt le programme dans un onglet Terminal**, sur la fiche **Programmes débogués**
  de **Paramètres → Débogage**, fait de même pour un programme Java, Python ou
  JavaScript que vous déboguez. Il faut aussi que **Exécuter le programme débogué dans la
  console de débogage (entrée du programme)**, juste à côté, soit activé (voir
  [Entrée du programme](/docs/debugging#program-input-in-the-debug-console)). La
  première ligne de la console de débogage nomme l’onglet dans lequel le programme s’exécute.

Le programme s’exécute là où s’exécute sa configuration ou son fichier : sur cet ordinateur, sur
l’hôte du projet, ou dans son conteneur ou sa distribution WSL. Son onglet porte le nom
de la configuration ou du fichier, et le bouton Arrêter et la
bande de la fenêtre d’outils Exécuter le suivent. Les variables d’environnement de la configuration l’emportent sur celles que
définit le profil de connexion, et un dossier de travail qui n’existe pas fait échouer l’exécution, comme
dans la console.

Quand le programme se termine, l’onglet reste, avec ce qu’il a affiché et son code de sortie dans
le coin. L’exécution suivante de la même configuration prend la place de cet onglet
au lieu d’en ouvrir un autre ; une exécution encore en cours garde son onglet. Fermer l’onglet
pendant que le programme tourne encore demande d’abord.

## Couleurs et police

Le terminal prend ses couleurs dans le
[thème de l’éditeur](/docs/themes-fonts) actif : la couleur des mots-clés du thème devient le
rouge du terminal, sa couleur des nombres le bleu, et ainsi de suite, avec les couleurs de
fond et de texte de l’éditeur derrière et devant. Changer de thème recolore
aussitôt les terminaux ouverts.

Pour donner au terminal ses propres couleurs, choisissez un jeu de couleurs dans **Paramètres →
Terminal → Thème**. **Thème de l’éditeur**, la valeur par défaut, est le comportement ci-dessus. Les
autres choix sont des jeux de couleurs de terminal fixes, listés sous les titres **Clairs** et
**Sombres** :

- **Editora Dark** et **Editora Light** : les couleurs de terminal des thèmes phares de l’éditeur,
  conservées quoi que montre l’éditeur
- **Solarized Dark** et **Solarized Light**
- **Dracula**
- **Nord**
- **Gruvbox Dark** et **Gruvbox Light**
- **One Half Dark** et **One Half Light**
- **Tango Dark** et **Tango Light**
- **Campbell**, le jeu par défaut de Windows Terminal

Un jeu de couleurs utilise les seize couleurs que publient ses auteurs, donc un shell a le même aspect
que dans les autres terminaux avec ce jeu. Il reste le même quand vous changez de
thème d’éditeur, donc un éditeur clair peut côtoyer un terminal sombre. Choisir un
jeu recolore aussitôt les terminaux ouverts. Un texte trop pâle sur le fond d’un jeu
est assombri ou éclairci juste assez pour rester lisible.

La police est toujours celle de l’éditeur. **Paramètres → Terminal → Taille du texte** définit la
taille du terminal indépendamment ; 0 garde la taille de l’éditeur. Dans les deux cas, le
terminal suit le zoom du texte de l’éditeur.

Les icônes qu’affichent des outils comme `eza`, `lsd` et les invites powerline sont dessinées dans une
[Nerd Font](https://www.nerdfonts.com) : la version Nerd Font de la police de l’éditeur
quand vous l’avez installée, sinon Symbols Nerd Font, fournie avec
Editora, pour que les icônes s’affichent sans rien installer. Ses icônes sont dessinées un
peu plus larges qu’un caractère, comme les dessinent les versions Nerd Font des polices de texte ;
les séparateurs powerline restent à la taille du texte.

## Fermer un terminal occupé

Fermer un terminal dont le shell exécute un programme, comme une compilation ou un
serveur, demande d’abord et nomme le programme. **Annuler** est le choix par défaut ; **Fermer**
arrête le programme avec le shell. Sur un hôte, un conteneur ou WSL, Editora demande à
cette machine quels programmes le shell exécute ; quand la machine ne
répond pas en quelques secondes, l’onglet se ferme sans demander. Un onglet qui exécute un
programme lancé depuis Exécuter ou Déboguer demande de la même façon tant que le programme tourne.

Fermer une fenêtre, ou quitter Editora, demande une seule fois pour tous les terminaux qui
exécutent des programmes, en listant chaque onglet et ce qu’il exécute. Désactivez les deux questions
avec **Paramètres → Terminal → Demander avant de fermer un terminal qui exécute
un programme**.

## Paramètres

**Paramètres → Terminal** (sous Langages et outils), ou **Terminal : Modifier un
paramètre…** (`terminal.changeSetting`) pour en choisir un depuis la palette :

| Paramètre | Par défaut | Ce qu’il fait |
| --- | --- | --- |
| Shell | (vide) | Le shell à démarrer sur cet ordinateur, avec d’éventuels arguments. Vide utilise votre propre shell ; voir [Où démarre un shell](#where-a-shell-starts). |
| Intégration du shell | Activé | Démarre bash et zsh avec l’[intégration du shell](#shell-integration) d’Editora. |
| Saisie anticipée | Activé | Affiche la frappe avant qu’un shell lent ne la renvoie ; voir [Taper sur une connexion lente](#typing-over-a-slow-connection). |
| « Ouvrir un terminal ici » utilise le terminal du système | Désactivé | Désactivé : [Ouvrir un terminal ici](#open-terminal-here) ouvre un onglet dans la fenêtre d’outils Terminal. Activé : lance l’application de terminal de votre système. |
| Thème | Thème de l’éditeur | Les couleurs du terminal. Thème de l’éditeur suit le thème de l’éditeur ; tout autre choix est un jeu de couleurs fixe. Voir [Couleurs et police](#colors-and-font). |
| Taille du texte | 0 | La taille du texte du terminal, de 6 à 72. 0 utilise la taille de l’éditeur. |
| Curseur | Bloc | Bloc, Souligné ou Barre. |
| Clignoter au caractère de cloche | Activé | Fait clignoter le terminal quand un programme fait sonner la cloche, et marque son onglet quand il n’est pas visible. |
| Lignes d’historique | 5 000 | Lignes d’historique gardées au-dessus de l’écran, jusqu’à 50 000. Chaque terminal peut utiliser environ 1 Mo par 1 000 lignes. |
| Commandes qui atteignent Editora | `tool.*, palette.show, search.everywhere, terminal.*` | Voir [Touches](#keys). |
| Touche Option comme Méta (macOS) | Désactivé | Activé : Option+touche est la touche Méta du shell. Désactivé : Option tape les caractères de votre disposition. Voir [Alt et Option](#alt-and-option). |
| Confirmer le collage de plusieurs lignes | Activé | Demande avant de coller plusieurs lignes dans un programme qui exécuterait chacune aussitôt ; voir [Copier et coller](#copy-and-paste). |
| Copier à la sélection | Désactivé | Copie une sélection dans le presse-papiers dès qu’elle est faite ; voir [Copier et coller](#copy-and-paste). |
| Autoriser les programmes à copier dans le presse-papiers | Activé | Les programmes peuvent placer du texte dans le presse-papiers (OSC 52) ; voir [Notifications et presse-papiers](#notifications-and-the-clipboard). |
| Notifications du bureau | Activé | La notification d’un programme arrive sur le bureau en plus de marquer son onglet ; voir [Notifications et presse-papiers](#notifications-and-the-clipboard). |
| Demander avant de fermer un terminal qui exécute un programme | Activé | Voir [Fermer un terminal occupé](#closing-a-busy-terminal). |

Le thème, la taille du texte, le curseur, la cloche, la saisie anticipée, la liste des commandes, la touche Option, la
question de collage, la copie à la sélection, les interrupteurs du presse-papiers et des notifications et la
question de fermeture s’appliquent aux terminaux ouverts. Le shell, l’intégration
du shell et l’historique s’appliquent à partir du prochain terminal que vous ouvrez.

## Limites connues

- **Les invites conçues pour des terminaux sombres sont difficiles à lire avec des thèmes clairs.** Certains
  thèmes d’invite, comme *agnoster* d’Oh My Bash, dessinent du texte dans la couleur par défaut
  sur un segment noir, ce qui donne du sombre sur sombre avec un thème d’éditeur clair.
  Aucune palette de terminal n’y remédie ; utilisez un thème d’invite adapté aux fonds
  clairs, un thème d’éditeur sombre, ou un
  [thème de terminal](#colors-and-font) sombre.
- Sans [intégration du shell](#shell-integration) (un autre shell, un bash ou un
  zsh sous Windows comme Git Bash, un paramètre Shell avec ses propres arguments,
  ou le paramètre désactivé), Editora ne lit le dossier actuel d’un shell que sous Linux et macOS.
  Sous Windows, les titres d’onglets ne suivent alors pas le dossier, et seuls les chemins absolus
  et les URL de la sortie deviennent des liens, pas les chemins relatifs. Un terminal sur un hôte
  a besoin de l’intégration du shell pour connaître le dossier.
- Le `/bin/bash` de macOS est en version 3.2, qui ne sait pas marquer où commence la sortie
  d’une commande : Copier la sortie de la dernière commande nécessite zsh ou bash 4.4 ou plus récent.
- La recherche trouve les correspondances dans une seule ligne de l’écran. Un texte renvoyé sur la ligne
  suivante compte pour deux lignes.
- Les shells ne survivent pas à Editora : un Terminal rouvert au démarrage suivant a de nouveaux
  shells, sans la sortie des anciens.

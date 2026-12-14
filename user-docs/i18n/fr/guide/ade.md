---
title: ADE (sessions d’agent)
description: "Une seconde fenêtre d’Editora construite autour des sessions d’agent : une liste de discussions de tous vos projets, chacune dans son propre worktree Git, avec son plan, son diff, son terminal, ses fichiers, ses tests et ses problèmes à côté de la transcription."
source: d716d48ffda0
---

L’**ADE** (environnement de développement agentique, *agentic development environment*) est un second type
de fenêtre d’Editora, conçu pour exécuter des agents de code. Là où la fenêtre IDE est construite autour de
vos fichiers, l’ADE est construit autour des **sessions** : une seule liste de discussions d’agent pour tous
vos projets, la transcription de la discussion ouverte au milieu, et un panneau latéral qui montre ce que fait
cette discussion — son plan, ses modifications, un terminal dans son dossier, ses tests et ses problèmes.

Il exécute les mêmes agents que le panneau [Agent IA](/docs/ai#ai-agent), dans le même
Editora, sur les mêmes discussions. Il est en **alpha** : l’en-tête l’indique, et les éléments
listés dans [Pas encore là](#not-there-yet) restent à venir.

## Quand l’utiliser

| Utilisez le panneau Agent IA dans une fenêtre IDE quand… | Utilisez l’ADE quand… |
| --- | --- |
| vous travaillez vous-même sur le code et demandez de l’aide à l’agent en parallèle | l’agent fait le travail et vous regardez, répondez et relisez |
| une discussion à la fois suffit | plusieurs discussions tournent en même temps, dans un projet ou dans plusieurs |
| vous voulez les modifications de l’agent tout de suite dans vos buffers ouverts | chaque discussion doit travailler sur sa propre branche, loin de vos fichiers |
| il vous faut le débogueur, les outils Spring ou les propositions de modification dans la discussion | vous lisez surtout des transcriptions, répondez aux approbations et gardez ou annulez des blocs |

Vous pouvez utiliser les deux. Une discussion démarrée dans l’un apparaît dans l’autre, et ouvrir un fichier
depuis l’ADE vous emmène dans une fenêtre IDE.

## Avant de commencer

L’ADE exécute l’agent que vous avez configuré pour le panneau Agent IA :

1. Activez l’IA et l’Agent IA. Les deux sont désactivés dans un Editora neuf. Tant qu’ils le
   sont, la fenêtre vide de l’ADE et la boîte de dialogue **Nouvelle session** affichent **L’IA est désactivée
   dans Editora** avec un bouton **Activer l’IA**, qui active les deux, comme le font
   **Activer l’IA** et **Activer l’agent IA** dans **Paramètres → IA** (voir
   [L’activer](/docs/ai#turning-it-on)). L’agent est un programme de votre
   ordinateur : il envoie vos prompts, et les fichiers qu’il lit, à son fournisseur
   (Anthropic, pour Claude Code). **Commencer** reste désactivé tant que l’IA ne l’est pas.
2. Installez un agent ACP et vérifiez sa commande dans **Paramètres → Agent IA**.
   La fenêtre vide de l’ADE liste les agents qu’il a trouvés sur cet ordinateur.

Si l’IA est désactivée plus tard, ouvrir une discussion ou lui envoyer un prompt affiche *L’IA est désactivée :
aucun agent ne peut s’exécuter*, avec **Activer l’IA** à côté.

Quand l’ADE est la toute première fenêtre qu’Editora ouvre, sa fenêtre vide demande aussi
quelles touches vos doigts connaissent, comme le fait la page d’accueil de l’IDE : choisissez des raccourcis clavier, ou
gardez ceux qui sont en place.

## Ouvrir l’ADE

Il y a une seule fenêtre ADE par Editora. Ouvrez-la de l’une de ces façons :

- Depuis une fenêtre IDE : **Fenêtre → Ouvrir l’ADE** (`window.openAde`),
  `Ctrl+Alt+A` (`⌥⌘A` sur Mac, `C-x 5 a` avec les raccourcis Emacs). Il s’ouvre sur
  le projet de cette fenêtre, ou passe au premier plan s’il est déjà ouvert.
- Depuis la ligne de commande : `editora --ade` ouvre l’ADE seul, et
  `editora --ade --project DIR` l’ouvre sur un projet. Les fichiers que vous nommez sur la
  même ligne de commande s’ouvrent dans une fenêtre IDE à côté. Un second `editora --ade`
  pendant qu’Editora tourne fait passer l’ADE ouvert au premier plan.
- À chaque démarrage : **Paramètres → Espace de travail → Démarrage → Démarrer avec** choisit ce qu’ouvre
  un lancement de `editora` sans option : **IDE** (par défaut), **ADE (alpha)** ou
  **Les deux**. **Fenêtre : Démarrer avec…** (`window.setStartWith`) le règle depuis la
  palette de commandes. `editora --ade` ouvre l’ADE quoi qu’indique ce paramètre.

### Revenir à l’IDE

L’en-tête de l’ADE a un bouton **Afficher la fenêtre IDE**, et **Fenêtre → Afficher la fenêtre de
l’IDE** fait de même. Le raccourci qui a ouvert l’ADE aussi : `Ctrl+Alt+A`
bascule entre les deux fenêtres. Il affiche la fenêtre IDE sur le dossier de la
discussion ouverte (son worktree, si elle en a un) ; sans discussion ouverte, sur le
projet de l’ADE quand les [Projets](/docs/workspace) sont activés, sinon sur la dernière fenêtre IDE
utilisée, sinon sur une nouvelle. **Fenêtre → Afficher la fenêtre de l’IDE sur le projet** ouvre
le projet de la discussion au lieu de son worktree.

Un worktree s’ouvre dans l’IDE comme projet temporaire : il n’est pas ajouté à votre
liste de projets, et il est oublié quand sa fenêtre IDE se ferme. Si vous aviez
déjà un projet pour ce dossier, c’est lui qui est utilisé, et il reste.

### Le lien entre les deux fenêtres

- **Une seule liste de discussions.** La barre latérale de l’ADE et la liste
  [Discussions](/docs/ai#chats) du panneau de l’IDE sont la même liste. Une discussion ajoutée, renommée,
  archivée ou supprimée dans l’une apparaît aussitôt dans l’autre.
- **Un agent par discussion.** Une discussion qu’exécute une fenêtre IDE s’affiche en direct dans l’ADE :
  les deux montrent la même transcription, et un prompt saisi dans l’une ou l’autre va au même
  agent. Rouvrir dans l’IDE une discussion qu’exécute l’ADE fait passer l’ADE au premier plan
  sur cette discussion au lieu de démarrer un second agent.
- **Les fichiers s’ouvrent dans l’IDE.** Un lien de fichier dans la transcription, et **Ouvrir dans l’IDE**
  dans les panneaux latéraux, ouvrent le fichier dans la fenêtre IDE de son dossier, en
  en ouvrant une au besoin.
- **Les modifications rejoignent vos buffers.** Quand l’agent modifie un fichier que vous avez ouvert dans
  une fenêtre IDE, la modification va dans le buffer de cette fenêtre, annulable. Un fichier
  qui n’est pas ouvert est écrit sur le disque, après une copie prise dans l’[Historique local](/docs/local-history).
- **Quitter.** Editora quitte quand la dernière fenêtre de l’un ou l’autre type se ferme :
  fermer la dernière fenêtre IDE laisse l’ADE tourner, et fermer l’ADE sans
  fenêtre IDE ouverte quitte. **Fichier → Quitter** demande « Quitter Editora ? » et indique combien
  d’agents travaillent et quels terminaux exécutent un programme, puisqu’ils s’arrêtent
  avec lui, puis pose comme d’habitude la question des fichiers non enregistrés des fenêtres IDE ; quand seul
  l’ADE est ouvert, il ne demande que si quelque chose tourne. Fermer l’ADE pendant que des discussions
  travaillent demande d’abord (**Fermer et arrêter**), tout comme archiver une
  session qui travaille (**Archiver et arrêter**) ; les discussions restent dans la liste.

L’ADE retient sa taille, sa position, la largeur de ses colonnes et le panneau latéral que vous avez laissé
ouvert.

## La fenêtre

![La fenêtre de l’ADE : la barre latérale Sessions liste cinq discussions sous Editora et web, une en cours, une qui vous attend et trois terminées ; la transcription montre un tour en cours, avec des lignes d’outils, la réponse de l’agent et la liste de tâches épinglée au-dessus de la zone de saisie ; le panneau Plan à droite montre les mêmes quatre tâches, dont deux terminées](/screenshots/docs/ade-window.png "Cinq discussions dans deux projets. Celle qui est ouverte travaille dans son propre worktree, avec son plan à côté.")

- **La barre latérale des sessions** à gauche liste vos projets IDE, chacun avec ses
  discussions.
  **Fenêtre → Afficher ou masquer la liste des discussions** (`Ctrl+Shift+.`) la masque ou l’affiche.
- **La transcription** au milieu montre la discussion ouverte, avec
  l’[en-tête de session](#the-session-header) au-dessus et la zone de saisie en dessous.
  Quand la [vue partagée](#two-sessions-side-by-side) est ouverte, elle montre deux discussions
  côte à côte, chacune avec son propre en-tête.
- **Le panneau latéral** à droite montre un panneau à la fois, choisi dans la
  barre de boutons du bord droit de la fenêtre.
- **L’en-tête** porte les menus (Fichier, Session, Affichage, Fenêtre), le titre,
  la pastille **Alpha** et **Afficher la fenêtre IDE**. Sur Mac, les menus sont dans la
  barre de menus du système. Le titre nomme la discussion ouverte et son projet
  (*hello — calc*, ou *hello — Sans projet*).
- **La barre d’état** affiche les messages à sa gauche, en ambre quand une discussion vous
  attend et en rouge pour une erreur. **Affichage → Journal des messages** les garde tous.

**Affichage → Palette de commandes** (`Ctrl+Shift+P`, `⇧⌘P` sur Mac, `M-x` dans Emacs)
liste les commandes de l’ADE. `Alt+PgDn` et `Alt+PgUp` (`C-x o` et `C-x O` dans
Emacs) déplacent le focus entre la barre latérale, la transcription et le panneau latéral.

## Sessions

Une session est une discussion avec un agent : sa transcription, son agent et le dossier dans lequel il
travaille.

### En démarrer une

Appuyez sur **Nouvelle session** dans la barre latérale, ou sur `Ctrl+Shift+N` (**Agent : Nouvelle
session** ; `Ctrl+Alt+J` avec les raccourcis IntelliJ IDEA, `⇧⌘U` sur Mac).
`Ctrl+Shift+U` fonctionne aussi, sauf dans un champ de texte sous Linux, où la méthode
de saisie le prend pour la saisie d’un caractère Unicode. La boîte de dialogue demande :

- **Dossier du projet** : vos projets IDE par nom, dans l’ordre de la barre latérale, puis
  les autres dossiers qu’utilisent vos discussions, puis **Aucun** pour un dossier privé et vide
  que seule cette discussion utilise. **Autre dossier…** en choisit un autre. La boîte de dialogue s’ouvre
  sur le projet de la ligne où vous êtes dans la barre latérale, ou de la discussion ouverte.
- **Worktree à part** : si la discussion a son propre worktree Git (voir
  [Worktrees](#worktrees)). Ce choix n’apparaît que pour un dossier dans un dépôt Git.
- **Agent** : l’un des agents configurés dans **Paramètres → Agent IA**.
- **Modèle** et **Mode** : ceux avec lesquels l’agent démarre. **Par défaut de l’agent** laisse
  le choix à l’agent ; les autres choix sont ceux que cet agent a proposés la dernière fois qu’il
  a tourné dans l’ADE (Ask, Edit, Plan et Auto pour le Claude Code CLI, même
  avant cela). Chacun est réglé comme lors de votre dernière nouvelle session avec cet agent. L’agent
  y est placé avant que le premier prompt lui parvienne, si bien qu’une session
  démarrée en Auto ne s’arrête pas pour demander à son premier tour. Si l’agent ne
  propose plus ce choix, la session démarre avec le réglage par défaut de l’agent et la
  barre d’état le signale. Avant qu’un agent ait tourné dans l’ADE, une ligne sous les deux
  rangées indique que ses modèles et modes s’y afficheront dès qu’il aura démarré une session.
- **Premier message** (facultatif) : envoyé au démarrage de la session.

![La boîte de dialogue Nouvelle session : Dossier du projet /home/ada/workspace/Editora, Worktree à part activé avec le nom de branche readme-badges tiré de master, Agent Claude Code, un premier message, et les boutons Annuler et Commencer](/screenshots/docs/ade-new-session.png "Une nouvelle discussion dans son propre worktree, sur agent/readme-badges.")

Appuyez sur **Commencer**. Dans un dossier que vous n’avez pas [approuvé](/docs/trusted-folders),
Editora vous demande d’abord de l’approuver, comme le fait l’IDE ; rien ne démarre si vous
refusez. Une discussion sans titre prend son titre dans son premier prompt.

### La barre latérale

La barre latérale montre vos projets IDE, la même liste que le sélecteur de projets
de l’IDE, chacun avec ses discussions. De haut en bas :

- **Vous attend** : chaque discussion qui attend votre réponse, qui porte sur un dossier que vous n’avez pas encore
  approuvé, ou qui a échoué sans que vous l’ayez encore regardée, de n’importe quel projet, chacune nommant
  son projet. Cette section est toujours ouverte, si bien qu’un projet replié ne cache jamais une discussion
  qui a besoin de vous. Une fois que vous avez ouvert une discussion échouée, elle retourne sous son
  projet avec son ⊗. Les projets sur un hôte distant ne sont pas listés : l’ADE exécute
  ses discussions sur cet ordinateur.
- **Vos projets en cours d’utilisation** : ceux qui ont des discussions, ou une fenêtre IDE ouverte ; le
  dernier utilisé vient en premier. L’intitulé d’un projet montre son nom, combien de discussions
  il a, et un **+** qui démarre une nouvelle session dans ce projet.
- **Tous les projets (N)** : vos autres projets IDE, repliés jusqu’à ce que vous ouvriez la section.
- **Autres dossiers** : les discussions dans un dossier qui n’est pas un projet IDE. **Ajouter comme
  projet** sur l’intitulé d’un dossier l’ajoute aux projets de l’IDE ; Editora ne le fait jamais
  de lui-même. Un projet que vous retirez dans l’IDE garde ses discussions ; elles
  passent ici.
- **Sans projet** : les discussions dans un dossier privé.

Repliez un intitulé avec sa flèche, un double-clic, ou `Left` et `Right` ; Editora
retient ce que vous repliez. Faites un clic droit sur un intitulé pour **Nouvelle session ici**,
**Ouvrir dans l’IDE**, **Ajouter comme projet** et **Replier**. Commencez à taper dans la liste
pour la filtrer : le filtre porte sur les titres des discussions, les dossiers, les branches et les noms
de projets, et ouvre tous les intitulés pendant la saisie.

**Fenêtre → Ouvrir l’ADE** dans une fenêtre IDE ouvre l’ADE sur le projet de cette fenêtre,
avec sa discussion la plus récente sélectionnée. La liste des discussions de l’IDE indique combien de
discussions du projet l’ADE possède (**2 dans l’ADE**) ; cliquez dessus pour faire de même.

Dans un groupe, les discussions épinglées viennent en premier, puis les plus récentes. Chaque ligne montre le titre de la discussion,
une seconde ligne avec **Épinglée**, la branche, il y a combien de temps elle a servi et l’agent,
et, à son extrémité droite, la pull request de la discussion et son état. Un titre en gras signifie
qu’il s’est passé quelque chose que vous n’avez pas vu.

L’icône avant le bord droit est la pull request de la discussion, dont la forme et la couleur
dépendent de son état. Survolez-la pour lire *PR #12 · ouverte · vérifications réussies* ; cliquez dessus pour afficher
le panneau PR de cette discussion. Une discussion sans pull request n’en affiche aucune.

| Icône | Pull request |
| --- | --- |
| Flèche qui revient dans la base (vert) | Ouverte |
| Points là où sera la ligne (gris) | Brouillon |
| Ligne qui s’incurve vers la base (violet) | Fusionnée |
| Croix (rouge) | Fermée |
| Contour en pointillés (gris) | Pas encore lue dans cette fenêtre : affichez la discussion une fois pour la lire |
| Badge de coche sur l’icône | Prête à fusionner : terminée, et la branche de son worktree a des commits que sa branche de base n’a pas (une icône de branche porte le badge quand il n’y a pas encore de pull request) |

L’ADE ne lit que la pull request de la discussion affichée, si bien que l’icône d’une discussion reflète ce que la
forge disait la dernière fois que vous l’avez regardée dans cette fenêtre. Une discussion a une seule pull
request, donc aucun nombre ne suit l’icône.

Le point à l’extrémité droite indique ce que fait la discussion :

| Point | État |
| --- | --- |
| Point bleu plein | Non lue : un tour s’est terminé sans que vous l’ayez regardé |
| Anneau gris | En cours : un tour s’exécute |
| ! dans un point ambre | Vous attend : l’agent a demandé une autorisation |
| × dans un point rouge | Échec : le dernier tour s’est terminé par une erreur |
| (aucun) | Inactive, arrêtée, ou terminée et vue |

Chaque état a sa propre forme, si bien que vous n’avez jamais besoin de la couleur pour les distinguer,
et son info-bulle ainsi que le texte lu de la ligne le nomment. Quand le pointeur survole une
ligne, **…** prend la place du point : cliquez dessus pour le menu de la ligne (la touche Menu ou
Shift+F10 ouvrent le même menu au clavier). Quand une discussion se met à vous
attendre, la barre d’état affiche *« titre » vous attend*.

**Session : Aller à la suivante qui vous attend** (`Ctrl+Alt+W`) affiche la discussion suivante
qui attend votre réponse, après celle qui est sélectionnée. Quand vous répondez à la demande
d’une discussion et qu’elle ne demande rien de plus, la discussion suivante qui vous attend passe au premier plan
d’elle-même ; désactivez cela dans **Paramètres → Agent IA → Sessions de l’ADE**. `Ctrl+1` à
`Ctrl+9` affichent de la première à la neuvième discussion de la liste, telle qu’elle est affichée.

### Notifications

L’ADE publie une notification de bureau quand une discussion qu’il exécute vous attend,
termine son tour ou échoue. Dans **Paramètres → Agent IA → Sessions de l’ADE**, chacun des
trois cas a son propre choix : **Jamais**, **Quand je ne la regarde pas** (par
défaut : la fenêtre de l’ADE n’est pas au premier plan, ou affiche une autre discussion ; une discussion de
l’un ou l’autre côté de la vue partagée compte comme affichée) ou **Toujours**.
Une discussion qu’exécute une fenêtre IDE notifie depuis cette fenêtre, comme le panneau Agent IA
l’a toujours fait.

**Filtrer les sessions** en haut porte sur les titres, les dossiers et les branches. Taper une
lettre dans la liste l’envoie au filtre. **Afficher les archivées** fait passer la liste à
vos discussions archivées.

### Ouvrir et reprendre

Sélectionner une discussion affiche sa transcription mais ne démarre jamais son agent. Une discussion dont
l’agent ne tourne pas ici est affichée en lecture seule depuis le journal de sa transcription, sous une
ligne avec son titre et un bouton **Ouvrir**. **Ouvrir** (ou Enter) la reprend,
ce qui redémarre le processus de l’agent ; lui envoyer un prompt depuis la
zone de saisie en dessous fait de même, et le prompt est envoyé dès que l’agent est revenu. La discussion
reprise démarre avec ce que montrait son journal. Un agent qui renvoie l’ancienne conversation
à la reprise affiche celle-ci à la place.

Chaque discussion démarrée dans l’ADE écrit ce que montre sa transcription dans un journal de votre
dossier Editora, `sessions/<id>.jsonl`, lisible par vous seul. Les clés d’API,
les variables d’environnement aux noms de secrets et les formats de jetons connus sont masqués
avant toute écriture. Supprimer la discussion supprime son journal. Une discussion d’avant
l’époque où Editora tenait des journaux n’affiche que son titre et **Ouvrir**.

### Rechercher dans les discussions

**Rechercher dans la transcription** (`Ctrl+F` dans la transcription, la touche de recherche de vos raccourcis clavier, ou
**Session → Plan et tour → Rechercher dans la transcription…**)
ouvre la barre de recherche sur la transcription affichée, même celle d’une discussion fermée : Enter et
Shift+Enter parcourent les correspondances, et l’entrée qui en contient une défile
jusqu’à être visible et est marquée.

**Rechercher dans les sessions** (**Session → Rechercher dans les sessions…**) demande des mots et les trouve dans
le journal de chaque discussion, archivées comprises, sans démarrer d’agent. Les
endroits trouvés sont listés avec leur discussion et les mots qui les entourent ; en choisir
un affiche cette discussion avec la barre de recherche ouverte sur ces mots.

**Agent : Discussion suivante** et **Agent : Discussion précédente** (`Ctrl+Shift+]` et
`Ctrl+Shift+[`) parcourent la liste.

Tant qu’une discussion travaille, Editora empêche l’ordinateur de se mettre en veille, si bien qu’un
long tour n’est pas interrompu.

### Sessions inactives

L’agent d’une discussion est un programme qui tourne sur votre ordinateur, et plusieurs d’entre eux utilisent
beaucoup de mémoire. Alors, quand personne n’a utilisé une discussion depuis dix minutes — aucun tour
en cours, aucune carte d’autorisation, aucun plan ni sous-agent en attente, et elle n’est pas à l’écran —, Editora arrête
son agent. La discussion garde sa transcription et sa place dans la barre latérale, et son
état ne change pas : une discussion inactive n’est pas une discussion échouée. La transcription indique
que l’agent a été arrêté.

Ouvrir la discussion (**Ouvrir**, ou Enter dans la liste) ou lui envoyer un prompt
la reprend. Pendant la reprise, le nom de l’agent sous la zone de saisie indique
*reprise…*, tout comme la barre d’état ; un prompt que vous avez envoyé part dès que
l’agent est revenu.

Editora garde aussi au plus six agents en cours d’exécution à la fois dans une fenêtre ADE. Quand
un autre démarre, la discussion utilisée il y a le plus longtemps qui est inactive et n’est pas à l’écran
cède son agent en premier. Une discussion qui travaille ou qui vous attend n’est jamais
arrêtée, si bien que plus de six peuvent tourner tant qu’elles sont occupées. L’Agent Editora tourne
dans Editora et ne compte pas.

### Deux sessions côte à côte

**Session : Basculer la vue partagée** ouvre un second côté dans la colonne du milieu,
à côté de la discussion ouverte. Chaque côté a sa propre transcription, son propre encadré
de fin et sa propre zone de saisie, si bien que vous pouvez regarder un agent travailler pendant que vous répondez à
l’autre.

- Un côté a le focus : une bande au-dessus de lui montre un point plein, indique
  *(actif)* et a un bord supérieur plus épais. La bande de l’autre côté montre un point
  creux.
- Cliquer dans un côté, ou y amener le clavier, lui donne le focus.
- Sélectionner une discussion dans la barre latérale l’affiche du côté qui a le focus, et le panneau
  latéral suit la discussion de ce côté.
- Une discussion ne s’affiche que d’un seul côté : choisir la discussion qu’affiche l’autre côté y déplace
  plutôt le focus.
- `Alt+PgDn` et `Alt+PgUp` (`C-x o` et `C-x O` dans Emacs) visitent les deux côtés.
- **Session : Basculer la vue partagée** de nouveau ferme le côté qui n’a pas le focus.

Chaque côté garde de la place pour sa transcription et toute sa zone de saisie, y compris Envoyer et les
pastilles de modèle et de mode : ouvrir la vue partagée rétrécit le panneau latéral et,
quand cela ne suffit pas (comme à la taille par défaut de la fenêtre), le masque et le
signale. Son bouton de la barre le réaffiche. Fermer la vue partagée rend sa
largeur au panneau.

L’ADE retient la vue partagée, les discussions de chaque côté et la position du séparateur,
et les rouvre la fois suivante. Vue partagée fermée, il s’ouvre sur la
discussion que vous aviez ouverte.

### Renommer, épingler, archiver, supprimer

Faites un clic droit sur une discussion, ou utilisez le menu **Session**, qui agit sur la discussion sélectionnée
dans la liste :

| Action | Commande | Dans la liste |
| --- | --- | --- |
| Renommer | **Session : Renommer…** | F2 |
| Épingler ou détacher | **Session : Épingler ou détacher** | |
| Marquer comme lue, ou non lue pour y revenir | **Session : Marquer comme lue ou non lue** | |
| Archiver : l’agent s’arrête et la discussion quitte la liste | **Session : Archiver** | Delete ou Backspace |
| Ramener une discussion archivée | **Session : Archiver**, ou **Ramener** dans son menu | |
| Supprimer de la liste, après confirmation | **Session : Supprimer…** | Delete ou Backspace sur une discussion archivée |

Archiver propose **Annuler** dans la barre d’état. Supprimer est irréversible ; les
fichiers de session propres à l’agent restent là où l’agent les garde. Si la discussion a un
worktree, l’archiver ou la supprimer pose aussi une question sur le worktree (voir
[Supprimer un worktree](#removing-a-worktree)).

## Worktrees

Sur un projet dans un dépôt Git, une nouvelle session travaille par défaut dans **son propre
worktree Git** : une extraction séparée du dépôt, sur une nouvelle branche,
si bien que les modifications de l’agent restent à l’écart de votre copie de travail et des autres discussions.

Dans la boîte de dialogue Nouvelle session :

- **Worktree à part** est l’interrupteur. La première session d’un projet l’a activé ; ensuite,
  il démarre tel que l’a laissé la dernière session du projet.
- **Nom de la branche** suit un préfixe fixe `agent/`. Laissez-le vide et la
  branche est nommée d’après le premier prompt (`agent/fix-login`, puis
  `agent/fix-login-2` si celui-ci est pris). Un nom que vous saisissez et qu’une branche porte déjà
  est refusé.
- **Branche de base** (après **depuis**) est le point de départ de la branche. Vide, c’est la
  branche que votre projet a extraite ; vous pouvez saisir une autre branche ou un commit.

Le dossier du worktree est créé **à côté du dépôt**, nommé
`<repository>-agent-<name>`, au même endroit que les
[discussions dans un worktree](/docs/ai#chats-in-worktrees-of-their-own) de l’IDE. La discussion est
listée sous son projet, et sa ligne montre la branche. Le worktree est
approuvé quand le projet l’est.

Le worktree part du dernier commit. Si votre projet a des modifications non validées,
la première ligne de la discussion indique combien il lui en manque et où elles
restent.

Si le worktree ne peut pas être créé (la base n’est ni une branche ni un commit, le
dépôt n’a encore aucun commit, le nom est pris, ou Git échoue), la barre d’état
dit pourquoi, en rouge, et rien ne démarre tant que vous ne choisissez pas **Démarrer sans
worktree**, qui démarre la même discussion dans le dossier du projet.

Désactivez **Worktree à part** pour que l’agent travaille directement dans le dossier du projet.

### Supprimer un worktree

Quand vous archivez ou supprimez une discussion qui a un worktree, Editora vérifie ce que contient le
worktree et pose la question. **Annuler** est toujours le choix par défaut.

- **Rien à perdre** (aucune modification non validée, aucun commit présent uniquement sur sa branche) :
  **Supprimer le worktree** supprime le dossier et sa branche.
- **Il contient du travail** : la question nomme le dossier et la branche et dit ce qui
  disparaîtrait — des modifications non validées, des commits qu’aucun dépôt distant n’a, ou les deux. **Effacer
  le worktree** supprime le dossier et, avec lui, les modifications non validées. Une
  branche qui a ses propres commits est toujours conservée.

Dans les deux cas, la question nomme aussi les fichiers ignorés du worktree (comme
`.env`), puisqu’ils partent avec le dossier.

Répondez non et le worktree reste. Annuler un archivage ramène la discussion, et
garde le worktree si vous annulez avant de répondre ; un worktree déjà supprimé à ce moment-là
le reste. Avant qu’il ne parte, Editora garde l’état du worktree, et rouvrir
la discussion recrée le worktree à partir de cet état. Si sa branche a avancé
entre-temps, le worktree revient là où il était, sur une HEAD détachée, et la
barre d’état propose d’extraire la branche.

Quand le dossier du projet n’est pas encore approuvé, la première discussion dans un worktree demande
une fois s’il faut approuver le projet et ses worktrees d’agent ; les worktrees créés
ensuite ne demandent rien.

### L’en-tête de session

Une ligne au-dessus de la transcription indique où travaille la discussion :

- **Dans un worktree** : le projet, la branche de base → la branche du worktree, et
  **+N −M**, les lignes ajoutées et retirées par rapport à la base, modifications non validées
  comprises. Les nombres suivent les modifications de l’agent, un instant après qu’elles se sont stabilisées.
- **Dans le dossier du projet** : le projet et sa branche.

Cliquez sur la branche pour ouvrir ce dossier dans une fenêtre IDE. **Revoir** affiche les
modifications de la discussion dans le [panneau Diff](#diff). Le menu **Branche** contient les moyens de
ramener le travail et le transfert, décrits ci-dessous. Quand la discussion a une pull request, sa
[bannière](#pr) se trouve juste sous cette ligne.

Après un squash ou un cherry-pick, les nombres ne comptent que ce qui a changé depuis : le
travail combiné est déjà dans la base. Une commande qui ne peut pas agir pour l’instant est
grisée dans les menus et la palette, et son info-bulle dit pourquoi. Quand la ligne
est étroite, comme dans la vue partagée, la branche et le menu **Branche** restent ; le
reste fait de la place, et **Revoir** passe dans le menu.

### Récupérer le travail

Sur une discussion dans un worktree, le menu **Branche** (et les commandes **Session** du
même nom) ramène le travail dans la branche de base :

- **Fusionner dans la base…** ajoute un commit de fusion, ou un seul commit **combiné**. La
  question propose les deux et choisit celui que vous avez choisi la dernière fois pour le projet.
- **Cherry-pick sur la base…** copie les commits de la branche sur la base un par
  un, en gardant leurs auteurs.
- **Pousser la branche…** pousse la branche vers son dépôt distant, en définissant sa branche amont la
  première fois, comme le fait le push de l’IDE.

Chacune demande d’abord, et la question liste les commits, les fichiers qui
changent, et l’endroit où la branche de base est extraite : nulle part, dans un dossier propre,
ou dans un dossier avec des modifications non validées d’autres fichiers, qui restent telles qu’elles
sont. Les modifications non validées du worktree sont d’abord validées sur sa branche ;
la question le dit, et **Pousser la branche…** les nomme. Aucune de ces commandes ne s’exécute
pendant le tour de l’agent, et si le worktree change pendant que la question est
affichée, rien n’est appliqué : regardez à nouveau et relancez-la.

Rien n’est jamais laissé à moitié fusionné. Si la fusion ou un commit entrait en conflit, ou
si le dossier où la base est extraite a des modifications non validées dans les mêmes
fichiers, Editora dit pourquoi et ne change rien : fusionnez d’abord la base dans la branche
(ou demandez-le à l’agent), ou validez ces modifications là-bas.

Après une fusion, l’en-tête indique **Fusionnée dans** la base, et la barre d’état
propose **Archiver et supprimer le worktree…**.

### Transférer

Une discussion peut passer du dossier du projet à un worktree, dans les deux sens, et y
continuer la même conversation :

- **Transférer vers un worktree…**, sur une discussion dans le dossier du projet, crée un
  worktree et emporte avec lui les modifications non validées du projet. Le dossier du projet
  est laissé propre.
- **Transférer vers le dossier du projet…**, sur une discussion dans un worktree, ramène les
  commits et les modifications du worktree dans le dossier du projet sous forme de modifications non validées,
  pour que vous les relisiez et les validiez. Le dossier du projet doit être propre, et
  les modifications ne doivent pas entrer en conflit avec lui ; sinon rien ne bouge et la
  barre d’état dit pourquoi. Le worktree reste jusqu’à ce que vous le supprimiez.

Une discussion ne se déplace qu’entre deux tours, et seulement si aucune fenêtre IDE n’a de fichiers non enregistrés
dans le dossier qu’elle quitte. Une discussion avec un autre agent que l’Agent Editora ne peut
se déplacer qu’avant son premier prompt : ces agents gardent leur session dans le dossier
où ils ont démarré.

## La zone de saisie

La zone de prompt sous la transcription :

| Touche | Effet |
| --- | --- |
| Enter | Envoyer le prompt (**Envoyer**) ; pendant un tour, le mettre en file |
| Shift+Enter | Une nouvelle ligne |
| Esc | Arrêter le tour en cours (**Arrêter**) |
| `@` | Mentionner un fichier, un symbole ou les modifications Git |
| `/` | Les commandes propres à l’agent |
| ↑ / ↓ | Vos prompts précédents dans cette discussion (dans un champ vide) |

`Ctrl+Shift+J` (**Agent : Aller à la discussion**) place le focus dans la zone de saisie depuis
n’importe où dans la fenêtre. Quand la discussion tourne dans une fenêtre IDE, la zone de saisie l’indique,
et ce que vous envoyez va à l’agent de cette fenêtre.

Quand la rangée sous la zone de prompt est courte, par exemple avec un panneau latéral ouvert
ou dans un côté de la vue partagée, **📎 Joindre des fichiers** ne montre que son trombone. Quand il y
a encore moins de place, le nom de l’agent est masqué ; la ligne de la discussion dans la barre latérale
nomme toujours son agent. Les sélecteurs de modèle et de mode et **Envoyer** restent entiers.

### Mentions, pièces jointes et commandes

Comme dans le panneau d’agent de l’IDE :

- Tapez `@` pour mentionner l’un des fichiers ou symboles du dossier de la discussion, ou ses
  modifications Git ; l’agent reçoit ce que vous mentionnez avec le prompt. Le premier `@` dans un
  dossier le lit, si bien qu’un grand dossier prend un moment.
- Cliquez sur 📎, collez des fichiers ou une image, ou déposez des fichiers sur le champ pour les joindre.
  Chacun s’affiche comme une pastille au-dessus du champ ; × ou Backspace dans un champ vide le
  retire. Le prompt dans la transcription indique ce qui l’accompagnait.
- Tapez `/` pour les commandes propres à l’agent (le `/compact` de Claude Code, par exemple).
- ↑ dans un champ vide rappelle vos prompts précédents dans cette discussion.

### La file d’attente

Envoyez pendant que l’agent travaille et le prompt attend dans une file au-dessus du champ ; il
part à la fin du tour, un à la fois, dans l’ordre. Chaque prompt en file a
**Envoyer maintenant** (arrêter le tour et envoyer celui-ci d’abord), **Modifier** (le remettre dans le
champ) et **Retirer**. Si l’agent s’est arrêté, la file vous attend : **Envoyer
maintenant** remet le prompt dans le champ et redémarre l’agent, et Enter
l’envoie.

### Contexte et consommation

À côté d’**Envoyer**, une jauge montre quelle part de la fenêtre de contexte de l’agent la discussion
utilise, en ambre à partir de 80 % et en rouge à partir de 95 % ; son info-bulle indique les jetons et ce
qu’a coûté la session, quand l’agent le communique.

### Mode et modèle

À côté d’**Envoyer**, deux pastilles montrent le **modèle** et le **mode** de la session. Le mode
dit jusqu’où l’agent peut aller sans demander : pour Claude Code, **Ask** demande
avant chaque modification et chaque commande, **Edit** modifie les fichiers sans demander,
**Plan** ne fait que regarder et planifier, et **Auto** décide lui-même de chaque autorisation.
D’autres agents listent leurs propres modes et modèles. Cliquez sur une pastille, ou atteignez-la avec Tab et
appuyez sur Space, pour en choisir un autre ; la pastille suit quand l’agent change de
lui-même (après que vous avez approuvé un plan, par exemple).

- **Choisir le mode** (`Ctrl+Alt+.`, `⌥⌘.` sur Mac) et **Choisir le modèle** ouvrent les
  mêmes choix dans un sélecteur ; **Mode suivant** (`Ctrl+Alt+Shift+M`, `⌥⇧⌘M`) passe au
  mode suivant, comme Shift+Tab dans Claude Code. Ils sont dans **Session → Mode
  et modèle**. Shift+Tab lui-même ramène toujours le focus en arrière.
- Un mode qui saute les demandes d’autorisation (Auto, bypass) s’affiche en ambre avec ⚠ :
  l’agent agit sans vous demander.
- Quand l’agent propose un niveau de réflexion, une troisième pastille, **effort**, le choisit.
- Un mode ou un modèle que l’agent utilise sans le lister est affiché comme celui de l’agent.
- Chaque session garde son propre mode et son propre modèle, des deux côtés de la vue partagée,
  et après que vous avez quitté et relancé Editora.
- Une session dont l’agent est au repos ([inactive](#idle-sessions)) propose toujours ce que
  son agent proposait en dernier ; votre choix s’applique quand l’agent revient, avant que
  votre prochain prompt lui parvienne.
- Quand il n’y a rien à choisir (l’agent ne propose aucun mode, ou il n’a pas encore tourné
  et Editora n’en sait rien), la pastille est grisée et son info-bulle dit
  pourquoi.

Dans la transcription, Page Up et Page Down font défiler, et `Ctrl+Home` et
`Ctrl+End` (`⌘` sur Mac) vont au début et à la fin. Remonter empêche la
transcription de suivre le nouveau texte ; revenir à la fin, ou envoyer un prompt,
la fait suivre de nouveau.

Le code dans la transcription prend les couleurs syntaxiques de votre thème d’éditeur : les lignes qu’affiche une
carte Write ou Edit (dans le langage du fichier, lignes retirées comprises, chacune toujours
marquée `+` ou `-`), un bloc de code dans une réponse (selon son étiquette de langage ; un bloc sans
étiquette seulement quand c’est clairement du JSON, du XML ou du HTML), et la sortie d’un outil quand c’est
du JSON, du XML ou du HTML. Tout le reste reste en texte simple, tout comme un très long bloc
tant qu’il n’est pas complet.

Pendant un tour, la liste de tâches actuelle de l’agent est épinglée au-dessus de la transcription
(*Tâches · 2 sur 4*), et elle se replie sur une ligne à la fin du tour.

Quand l’agent a un plan à vous faire approuver, la transcription le montre sur une seule
**carte de plan** : le plan lui-même (les 20 premières lignes, avec **Afficher tout le
plan** pour un plan plus long), puis **Mettre en œuvre**, **Approuver seulement**, **Refuser**
et **Ouvrir le plan**. Un agent qui demande avec ses propres mots, comme le fait Claude Code,
a ces réponses sous **Plus**. Un plan écrit en mode plan est la réponse
juste au-dessus de la carte. Une fois que vous avez répondu, les boutons disparaissent et la carte dit ce
qu’il est advenu du plan (*l’agent le met en œuvre*, *votre prochain prompt lance le
travail*, *Plan refusé*) ; le plan reste là pour être relu. Le plan attend que vous
y répondiez, même pendant que vous regardez une autre discussion, et l’agent n’est pas arrêté
entre-temps. Choisir un autre mode dans la zone de saisie compte aussi comme une réponse. Chaque tour qui a modifié des fichiers se termine par un résumé : **Tout
garder** marque chaque fichier comme relu, **Examiner** ouvre le panneau [Diff](#diff) sur
ce tour, **Annuler** remet les fichiers du tour (après confirmation, en nommant les tours
suivants qui ont modifié les mêmes fichiers : un fichier ouvert reçoit une seule modification annulable, un
fichier fermé est écrit sur le disque après une copie gardée dans l’historique local), et
**Tout enregistrer** enregistre les fichiers qu’une fenêtre IDE
a ouverts avec des modifications non enregistrées.

### Rembobiner jusqu’à un prompt

Pointez l’un de vos prompts dans la transcription et appuyez sur son bouton **↶**, ou
faites un clic droit dessus et choisissez **Rembobiner jusqu’ici…**, pour annuler ce que l’agent a fait à partir de
ce prompt. Au clavier, appuyez sur la touche Menu ou sur Shift+F10 dans la
transcription : cela ouvre ce menu pour le prompt le plus récent à l’écran, ou pour la carte
atteinte avec `Alt+↑` et `Alt+↓`. **Session ▸ Rembobiner jusqu’ici…** fait de même pour n’importe quel
prompt : il liste les prompts que vous pouvez encore rembobiner, du plus récent au plus ancien, pour que vous en
choisissiez un.

- Les fichiers que le tour de ce prompt et chaque tour suivant ont modifiés reviennent à
  leur état d’avant ce tour. Les fichiers que l’agent n’a pas modifiés ne sont pas touchés.
- Une question liste d’abord chaque fichier, nommé depuis le dossier de la discussion, et ce qu’il
  en advient. Rien ne change tant que vous ne choisissez pas **Rembobiner et modifier**.
- Un fichier que vous avez modifié après que l’agent l’a laissé revient à sa copie de l’historique local
  d’avant ce tour, et la question indique que vos modifications depuis sont
  remplacées. Un fichier que l’agent a créé vous est laissé à supprimer.
- Un fichier ouvert est remis en une seule modification que vous pouvez annuler. Un fichier fermé reçoit d’abord une
  copie dans l’historique local.
- Les prompts rembobinés sont marqués **↶ Rembobiné**, et le premier revient
  dans la zone de saisie, pour que vous puissiez le modifier et le renvoyer.
- Si certains fichiers n’ont pas pu être remis (un fichier dans lequel vous avez tapé entre-temps), la
  transcription dit lesquels, et les prompts ne sont pas marqués : relancez **Rembobiner
  jusqu’ici…** pour le reste.

L’agent n’oublie pas ces tours : les agents n’ont aucun moyen de les reprendre.
Votre prochain prompt lui dit quels fichiers ont été remis, et cette note s’affiche sous
le prompt. Pendant un tour, le rembobinage attend : arrêtez d’abord le tour, ou laissez-le
se terminer.

### Les boutons du bilan

Quand un tour se termine, une carte de bilan clôt la transcription : si le tour
s’est terminé, ses tâches, et les fichiers qu’il a modifiés. Quand le tour a modifié des fichiers, elle
a aussi **Examiner** et **Annuler**. Le prompt suivant retire la carte.

Chaque bouton de la carte de plan et de la carte de bilan est aussi une commande de la
palette de commandes et du menu **Session** : **Mettre le plan en œuvre**, **Approuver le
plan seulement**, **Refuser le plan…**, **Ouvrir le plan**, **Examiner le dernier
tour**, **Annuler le dernier tour…** et **Réessayer le tour échoué**. La palette a aussi
**Appuyer sur le premier bouton du bilan** et **Appuyer sur le second bouton du bilan**. Elles n’ont pas de touches
à elles ; vous pouvez leur en attribuer dans vos [raccourcis clavier](/docs/keymaps). Tant qu’une
carte n’est pas affichée, ses commandes sont grisées et disent pourquoi.

Un agent peut aussi proposer à la place une question et jusqu’à deux boutons à lui. Il
le fait en terminant sa réponse par un commentaire que la transcription n’affiche pas :

```text
<!-- editora:ask {"question": "Run the tests now?", "buttons": [
  {"label": "Yes, run them", "reply": "Yes, run the tests."},
  {"label": "Open Diff", "command": "tool.adeDiff"}]} -->
```

Un bouton **reply** envoie son texte comme votre prochain prompt. Un bouton **command**
ne fait qu’afficher l’un des panneaux latéraux : Diff (`tool.adeDiff`), PR (`tool.adePr`),
Exécuter (`tool.adeRunTest`), Plan, Tâches, Terminal, Fichiers ou Problèmes. La
carte affiche toute autre commande comme du texte simple et ne l’exécute jamais. Pour obtenir ces
boutons, demandez-les à votre agent dans le `AGENTS.md` ou le `CLAUDE.md` du projet.

## Approbations

Quand l’agent veut exécuter une commande, modifier un fichier ou utiliser un outil qui demande
une autorisation, la discussion affiche **!** et la transcription montre la même carte d’autorisation
que le panneau de l’IDE. Quand l’un des sous-agents de l’agent demande (l’outil
`Agent` de Claude Code, par exemple), la carte commence par son nom : *Sous-agent « Check
the tests » : Run mvn test*. Choisissez combien de temps la réponse vaut :

- **Autoriser une fois** : cette demande seulement.
- **Autoriser pour cette session** : jusqu’à la fin de la session d’agent de cette discussion (son agent
  se termine, vous archivez la discussion, ou vous fermez la fenêtre). Les autres discussions demandent toujours.
- **Toujours autoriser dans ce projet** : pour chaque discussion de ce projet, dans l’ADE
  comme dans les fenêtres IDE.

Pour une commande, une réponse retenue couvre le programme et sa sous-commande
(autoriser `git status` n’autorise pas `git push`) ; la carte dit ce qu’elle
couvre. Refuser, ou Esc sur la carte, refuse cette fois-ci. **Refuser avec une
raison…** ouvre un champ : ce que vous écrivez va à l’agent comme votre prochain
prompt, après le refus de la demande. Une carte répondue se replie sur une ligne qui
dit ce qui a été demandé et comment vous avez répondu. Les règles de la carte sont les
mêmes que dans l’IDE : voir la page [Agent IA](/docs/ai#ai-agent).

**Agent : Autoriser** (`Ctrl+Alt+Y`), **Agent : Autoriser pour cette session**
(`Ctrl+Alt+Shift+Y`) et **Agent : Refuser** (`Ctrl+Alt+X`) répondent à la plus ancienne demande
en attente de la discussion ouverte, dans l’ADE comme dans une fenêtre IDE. Une demande
répondue dans une fenêtre s’affiche comme répondue dans l’autre.

Pour reprendre une réponse « Toujours », ouvrez **Paramètres → Agent IA → Demandes toujours
autorisées** (depuis une fenêtre IDE) et choisissez **Retirer** ; l’agent demande de nouveau.

## Panneaux latéraux

La barre du bord droit de la fenêtre a un bouton par panneau. Appuyez sur l’un d’eux pour afficher
ce panneau et y aller ; appuyez de nouveau pour masquer la colonne et revenir à
la transcription. **Fenêtre → Panneaux latéraux** et la palette de commandes (**Panneau latéral :
Diff**, **Panneau latéral : Plan**, …) font de même. Les panneaux suivent la discussion ouverte dans
la transcription ; les panneaux de dossier suivent le dossier où elle travaille (son worktree,
sinon son projet).

Un panneau masqué ne travaille pas, si bien qu’avoir beaucoup de discussions ne coûte rien de plus
dans les panneaux que vous ne regardez pas. Shift+F10 ou la touche Menu ouvre le
menu d’une ligne dans chaque panneau.

### Plan

Le plan actuel de la discussion ouverte : *2 sur 5 terminées* avec une barre de progression, puis une ligne
par tâche avec ☐ à faire, ◐ en cours ou ☑ terminée, et la priorité de l’agent
(Haute, Moyenne, Basse) quand il en a envoyé une. Un nouveau prompt le vide jusqu’à ce que l’agent
envoie le plan de ce tour. **Plan : Copier la tâche** (aussi votre raccourci Copier) et **Plan :
Copier le plan** copient sous forme de liste de cases à cocher Markdown.

Au-dessus des tâches, il montre le plan qui attend votre réponse et, une fois que vous
l’avez approuvé, le plan approuvé (*Plan approuvé, tour 3*) pendant que l’agent
le met en œuvre. Une tâche que vous avez sélectionnée reste sélectionnée quand l’agent met à jour le
plan, et un commentaire que vous avez commencé à écrire vous attend quand vous revenez à
cette discussion.

### Tâches

Chaque liste de tâches que l’agent a envoyée dans cette session, la plus récente en premier : quand elle
est arrivée, jusqu’où elle est allée (◐ **En cours**, ☑ **Terminée**, ◌ **Arrêtée** avec des tâches
restantes), *N sur M terminées*, et ses premières tâches. **Tâches : Copier la liste de tâches** copie celle
qui est sélectionnée.

### Diff

Ce que la discussion ouverte a modifié, fichier par fichier et bloc par bloc. La liste en haut
choisit quoi comparer :

- **la branche** (en premier, pour une discussion dans un worktree) : le worktree par rapport au
  point où sa branche a quitté sa base, validé et non validé, nouveaux fichiers
  compris ;
- **Modifications de l’agent pas encore gardées** : ce que l’agent a écrit et que vous n’avez pas gardé ;
- **un tour** : ce que ce tour a écrit. Le bouton **Examiner** d’un résumé de tour ouvre ceci.

Chaque fichier montre ses comptes `+N −M` et quels tours l’ont écrit ; chaque bloc montre
ses lignes, dans les couleurs syntaxiques du fichier.

![Le panneau Diff à côté d’une discussion terminée : agent/shelf-trim face à master, 2 fichiers, 3 blocs, 1 gardé ; le bloc gardé à la ligne 23 de Shelf.java est replié sur son intitulé, et les blocs à la ligne 64 de Shelf.java et à la ligne 43 de ShelfTest.java montrent leurs lignes retirées et ajoutées](/screenshots/docs/ade-diff-pane.png "La branche d’une discussion en worktree face à sa base, avec un bloc gardé.")

#### Garder et Annuler

- **Garder** (`K`) sur un bloc de l’agent le marque comme relu : il quitte la liste, et
  les autres blocs du fichier restent. Garder ne modifie aucun fichier.
- **Garder** sur un bloc de branche le replie comme gardé, tant que la fenêtre est ouverte — une
  aide à la lecture, pas une modification Git. `K` à nouveau le déplie.
- **Annuler** (`U`) remet les anciennes lignes du bloc dans le fichier : une seule modification annulable
  dans un buffer ouvert, ou une écriture après une copie dans l’historique local pour un fichier
  fermé. La barre d’état propose **Annuler** pour ramener le bloc. Si le fichier a
  changé depuis que le panneau l’a lu, rien ne change et la barre d’état le signale.

Après Garder ou Annuler, le bloc suivant est sélectionné, si bien que `K K K` parcourt la liste.

**Marquer comme relu** (`R`) sur un fichier replie ses blocs dans toutes les portées jusqu’à ce que
son texte change de nouveau ; la discussion s’en souvient. **Envoyer les commentaires** (`S`) envoie
chaque commentaire de revue ouvert sur les fichiers de la discussion à son agent en un seul prompt,
regroupés par fichier et par ligne.

| Touche | Effet |
| --- | --- |
| K | Garder le bloc (un bloc de branche gardé : ne plus le garder) |
| U | Annuler le bloc |
| Alt+↓ / Alt+↑ | Bloc suivant / précédent, en reprenant au début aux extrémités |
| Enter | Ouvrir la première ligne modifiée du bloc dans l’IDE (sur une ligne de fichier : le fichier) |

Les mêmes actions sont **Diff : Garder le bloc**, **Diff : Annuler le bloc**, **Diff : Bloc
suivant**, **Diff : Bloc précédent**, **Diff : Ouvrir dans l’IDE** et **Diff : Actualiser**.

### Terminal

Un terminal dans le dossier de la discussion : le propre terminal de l’IDE, avec ses onglets, **+**
pour un autre shell, la recherche, les liens et les paramètres. Chaque dossier garde son terminal
tant qu’une discussion y travaille, si bien que passer à une autre discussion puis revenir retrouve votre shell tel que vous
l’avez laissé ; les shells se terminent quand plus aucune discussion ne travaille dans ce dossier, ou quand
la fenêtre se ferme. Quand un programme tourne encore dans l’un d’eux, Editora demande d’abord,
avant de fermer la fenêtre, de quitter, ou d’archiver ou de supprimer la dernière discussion de
ce dossier, comme il le fait pour les terminaux de l’IDE (Paramètres → Terminal → **Demander
avant de fermer un terminal qui exécute un programme**). Un dossier sur une autre machine (SSH, WSL, un conteneur) y reçoit son
shell. `Alt+PgDn` ou `Shift+Esc` quitte le terminal. Les touches propres à l’ADE
fonctionnent toujours pendant que le terminal a le clavier : les panneaux latéraux, les
commandes de session, les réponses du plan et de la carte d’autorisation, et **Basculer la
vue partagée**. Pour garder l’une d’elles pour le shell, ajoutez-la précédée d’un `-`
à Paramètres → Terminal → **Commandes qui atteignent Editora** (`-ade.toggleSplit`,
ou tout un groupe : `-ade.*`). **Ouvrir dans l’IDE** affiche le propre
Terminal de la fenêtre IDE sur ce dossier.

### Fichiers

Une arborescence en lecture seule du dossier au-dessus d’une visionneuse en lecture seule du fichier sélectionné.
Les fichiers que l’agent a modifiés dans cette discussion sont marqués ✎, et les dossiers qui en contiennent un •.
Après **Rembobiner jusqu’ici**, un fichier que seuls les tours rembobinés avaient modifié perd sa marque.
Enter ou un double-clic ouvre un fichier dans l’IDE (à la ligne du curseur de la visionneuse
quand celle-ci montre ce fichier).
**Fichiers : Relire** relit l’arborescence et la visionneuse. `.git` est exclu.

### Exécuter

**En cours d’exécution**, en haut, liste les applications qui tournent depuis le dossier de la discussion : un
serveur que l’agent a lancé depuis son propre shell (`./mvnw spring-boot:run &`), un
programme qu’une fenêtre IDE y exécute, et tout autre programme qui écoute sur un port avec
son dossier de travail dans le dossier de la discussion. Chaque ligne a un nom court (*Spring
Boot · DemoApplication*, *node server.js*), ses ports, et sa provenance :
*lancée par l’agent*, *depuis l’IDE* ou *en dehors de l’ADE*. La liste se met à jour
toutes les quelques secondes pendant que le panneau est affiché, et s’arrête quand vous le masquez.

- **Ouvrir** ouvre `http://localhost:<port>` dans votre navigateur.
- **Journal** montre la sortie de l’application : la fenêtre Exécuter d’une exécution de l’IDE, ou le fichier
  vers lequel la commande de l’agent l’a envoyée (`> app.log`, `| tee app.log`). Sans l’un ni l’autre,
  il n’y a pas de bouton Journal.
- **Arrêter** termine l’application. Une exécution de l’IDE s’arrête comme le ferait son propre bouton Arrêter. Tout
  autre processus n’est arrêté qu’après votre accord ; il a quelques secondes pour
  s’arrêter proprement, puis il est terminé. Editora n’arrête jamais le processus d’un autre
  utilisateur.

Tab parcourt les boutons d’une ligne, Enter sur une ligne l’ouvre, et Shift+F10 ou
la touche Menu ouvre son menu. Les commandes sont **Exécuter : Ouvrir l’application dans le navigateur**,
**Exécuter : Afficher le journal de l’application** et **Exécuter : Arrêter l’application**.

Sous Windows, Editora ne peut pas lire le dossier de travail d’un autre programme ; il ne liste donc
un programme que si sa ligne de commande nomme le dossier
(`java -jar C:\work\app\target\app.jar`) ; un programme lancé avec un chemin relatif est manqué.

Sous la liste, la dernière exécution de tests dans le dossier, en direct : ◐ En cours, ✔ Réussis ou ✖ Échoués avec
les comptes, puis une ligne par test, échecs d’abord, et l’échec du test
sélectionné sous la liste. Ce sont les exécutions que l’agent lance sans fenêtre IDE
sur le dossier. Quand une fenêtre IDE a le dossier ouvert, les exécutions de l’agent vont dans
les Résultats des tests de cette fenêtre, et le panneau le signale. Enter ouvre la
source d’un test dans l’IDE.

### Problèmes

Ce que les serveurs de langage signalent sur les fichiers que cette discussion a modifiés, erreurs
d’abord : *Erreurs 0, avertissements 1, autres 0, dans les fichiers modifiés par ce chat (1)*.
Enter ou un double-clic ouvre la ligne dans l’IDE. Quand une fenêtre IDE a le
dossier ouvert, sa propre fenêtre Problèmes contient le rapport, et le panneau le signale.

### PR

La pull request de la discussion, lue via `gh` (GitHub) ou `glab` (GitLab), de la même
façon que les fenêtres d’outils GitHub et GitLab de l’IDE.

- **Pas encore de pull request :** la branche de la discussion par rapport à sa base (*agent/fix →
  main : en avance 3, en retard 1*), si elle est poussée, et **Ouvrir la PR…**.
- **Une pull request :** son titre, son état et ses checks, la liste des checks (✓ réussi,
  ✗ échoué, ○ en attente) et les commentaires de revue, non résolus d’abord. Enter ou un
  double-clic sur un commentaire ouvre son fichier à sa ligne dans l’IDE. Faites un clic droit sur un
  commentaire ou un check pour l’ouvrir ou le copier. **Ouvrir dans l’IDE** ouvre la pull request
  dans la vue de revue de l’IDE.

**Ouvrir la PR…** (aussi **Session : Ouvrir la PR…** dans la palette de commandes) rédige
le titre et la description à partir du titre de la discussion et de son dernier bilan. Vous pouvez modifier
les deux. Rien n’est poussé avant votre confirmation. Ensuite, il pousse la branche, ouvre la
pull request vers la base, et la discussion la retient. Quand quelque chose
manque (pas de dépôt distant, `gh` non installé, pas connecté, rien à proposer), il
dit quoi.

Quand une discussion a une pull request, une fine bannière au-dessus de la transcription montre son
état et ses checks. **Corriger les checks** apparaît quand un check a échoué. Il place un message
dans la zone de saisie qui nomme les checks en échec, avec la fin de leur log, pour que vous le
lisiez, le modifiiez et l’envoyiez. Il ne l’envoie jamais. La pull request n’est relue que
pendant que la fenêtre de l’ADE a le focus et que la discussion est affichée, de moins en moins souvent
à mesure que rien ne change.

Quand la pull request est fusionnée, la discussion est archivée, avec Annuler dans la ligne
de message. Son worktree reste jusqu’à ce que vous le supprimiez.

### Git

Le dépôt dans lequel travaille la session (son worktree, sinon son projet), en
lecture seule. En haut : la branche (*Sur la branche feature/login* ou *HEAD
détachée sur 1a2b3c4*), son écart avec la branche qu’elle suit (*2 commits à pousser
vers origin/feature/login*, *À jour avec origin/main*, *Ne suit aucune branche
distante : pas encore poussée*), un merge, rebase, cherry-pick, revert ou bisect en
cours, et ce qui n’est pas commité (*Indexés : 2 · Modifiés : 3 · Non suivis : 1*,
les conflits d’abord). Quand le dossier de la session est plus profond dans un
dépôt, le panneau nomme aussi le dossier racine du dépôt.

En dessous, une section par partie du dépôt, chacune pliée ou dépliée comme vous la
laissez :

- **Non commité** : chaque fichier avec son état en une lettre (M, A, D, R, ? pour
  non suivi, U pour un conflit, les conflits d’abord) et en mots.
- **Commits récents** : les 20 derniers, chacun avec son hash court, son auteur et
  sa date.
- **Branches** : les branches locales, la branche courante d’abord et marquée ●,
  chacune avec son écart avec sa branche distante (↑ à pousser, ↓ à tirer), ou
  *n’existe plus*.
- **Dépôts distants**, **Remises**, **Arbres de travail** (quand le dépôt en a plus
  d’un ; celui de la session est marqué ●) et les **Étiquettes** les plus récentes.

Une section vide n’est pas affichée. Entrée ou un double-clic ouvre un fichier dans
l’IDE, et la page d’un dépôt distant (GitHub, GitLab, …) dans votre navigateur ; sur
un commit ou une branche, il affiche le Git Log de l’IDE. **Afficher dans l’IDE**
fait de même. Copier (le menu de la ligne, ou votre raccourci de copie) copie le
chemin d’un fichier, le hash complet d’un commit, le nom d’une branche ou l’URL d’un
dépôt distant.

Le panneau relit le dépôt quand le tour de l’agent se termine, quand une commande ou
une modification de l’agent se termine, quand vous revenez à la fenêtre après avoir
utilisé Git ailleurs, et avec son bouton ↻ (**Panneau Git : Relire**). Pour
commiter, pousser ou ouvrir une pull request, utilisez l’en-tête de la session ou le
panneau PR.

## Référence clavier

L’ADE utilise vos [raccourcis clavier](/docs/keymaps). Les raccourcis ci-dessous sont ceux du jeu CUA
(Ctrl devient ⌘ sur Mac) et du jeu Emacs ; les jeux IntelliJ IDEA, VS Code et
Sublime Text correspondent à CUA sauf indication contraire.

| Action | Commande | CUA | Mac | Emacs |
| --- | --- | --- | --- | --- |
| Ouvrir l’ADE / Afficher la fenêtre IDE | `window.openAde` | `Ctrl+Alt+A` | `⌥⌘A` | `C-x 5 a` |
| Nouvelle session | `agent.newSession` | `Ctrl+Shift+N` ou `Ctrl+Shift+U` (IntelliJ IDEA : `Ctrl+Alt+J`) | `⇧⌘U` | `C-S-n` ou `C-S-u` |
| Mettre le focus sur la zone de saisie | `agent.focusChat` | `Ctrl+Shift+J` | `⇧⌘J` | `C-S-j` |
| Afficher ou masquer la barre latérale | `agent.toggleChats` | `Ctrl+Shift+.` | `⇧⌘.` | `C-S-.` |
| Discussion précédente / suivante | `agent.previousChat`, `agent.nextChat` | `Ctrl+Shift+[` / `]` | `⇧⌘[` / `]` | `C-S-[` / `]` |
| Région suivante / précédente | `window.other`, `window.otherReverse` | `Alt+PgDn` / `Alt+PgUp` | `⌥PgDn` / `⌥PgUp` | `C-x o` / `C-x O` |
| Palette de commandes | `palette.show` | `Ctrl+Shift+P` | `⇧⌘P` | `M-x` |
| Toutes les touches, dans une liste | `help.keyboardShortcuts` | `Ctrl+/` | `⌘/` | `M-;` |
| Discussion suivante qui vous attend | `ade.nextWaiting` | `Ctrl+Alt+W` | `⌥⌘W` | `C-M-w` |
| Première à neuvième discussion de la liste | `ade.goToSession1` … `9` | `Ctrl+1` … `9` | `⌘1` … `9` | `C-1` … `9` |
| Panneau Diff, Plan, Terminal, Fichiers, Exécuter, Problèmes, PR, Aperçu, Historique, Git | `tool.adeDiff` … `tool.adeGit` | `Ctrl+Alt+1` … `9`, `0` | `⌥⌘1` … `9`, `0` | `C-M-1` … `9`, `0` |
| Autoriser une fois | `agent.permission.allow` | `Ctrl+Alt+Y` | `⌥⌘Y` | `C-M-y` |
| Autoriser pour cette session | `agent.permission.allowAlways` | `Ctrl+Alt+Shift+Y` | `⌥⇧⌘Y` | `C-M-S-y` |
| Refuser | `agent.permission.reject` | `Ctrl+Alt+X` | `⌥⌘X` | `C-M-x` |
| Marquer comme lue ou non lue | `ade.toggleUnread` | `Ctrl+Alt+U` | `⌥⌘U` | `C-M-u` |
| Épingler ou détacher | `ade.togglePin` | `Ctrl+Alt+Shift+P` | `⌥⇧⌘P` | `C-M-S-p` |
| Archiver | `ade.archiveSession` | `Ctrl+Alt+Shift+A` | `⌥⇧⌘A` | `C-M-S-a` |
| Ouvrir ou fermer la vue partagée | `ade.toggleSplit` | `Ctrl+Alt+\` | `⌥⌘\` | `C-M-\` |
| Choisir le mode | `agent.selectMode` | `Ctrl+Alt+.` | `⌥⌘.` | `C-M-.` |
| Mode suivant | `ade.cycleMode` | `Ctrl+Alt+Shift+M` | `⌥⇧⌘M` | `C-M-S-m` |

Avec les raccourcis Sublime Text sous Linux et Windows, discussion précédente et suivante sont
`Ctrl+Alt+Shift+[` et `]`. La palette des raccourcis IntelliJ IDEA est
`Ctrl+Shift+A`, et celle de VS Code s’ouvre aussi avec F1. Avec les raccourcis IntelliJ IDEA sur
Mac, `⌘1` … `⌘9` restent ses fenêtres d’outils, donc les discussions sont `⌃1` … `⌃9`.

Dans l’ADE, la touche qui bascule un commentaire dans l’éditeur (`Ctrl+/`, ou `M-;`
dans Emacs) liste à la place toutes les touches de la fenêtre : la palette de commandes, ne montrant
que les commandes qui ont une touche. Ces touches ne font rien dans une fenêtre IDE,
où la commande n’existe pas : la touche passe à ce qui a le focus.
**Agent : Arrêter** n’a pas de raccourci propre ; Esc dans la zone de saisie arrête le tour.

Touches dans une liste ou un champ qui a le focus :

| Où | Touches |
| --- | --- |
| Liste des sessions | Enter ouvre, F2 renomme, Delete ou Backspace archive (supprime une discussion archivée), ↑ ↓ sautent les intitulés, la saisie va au filtre, Shift+F10 ou la touche Menu ouvre le menu de la ligne |
| Zone de saisie | Enter envoie (met en file pendant un tour), Shift+Enter ajoute une ligne, Esc arrête, `@` mentionne, `/` commandes, ↑ ↓ prompts précédents |
| Panneau Diff | K garde, U annule, Alt+↓ / Alt+↑ bloc suivant / précédent, Enter ouvre dans l’IDE |
| Transcription | Page Up / Page Down, Ctrl+Home / Ctrl+End ; Enter ou Space ouvre un appel d’outil ; Alt+↑ / Alt+↓ passent à la carte précédente / suivante, la touche Menu ouvre son menu, Esc la relâche ; Ctrl+F (la recherche de vos raccourcis clavier) y recherche |
| Carte d’autorisation | ↑ ↓ choisissent, Enter répond, Esc refuse |
| Boîte de dialogue Nouvelle session | Space ou Enter bascule l’interrupteur **Worktree à part** |

## Ce qui demande une fenêtre IDE

L’ADE sert à exécuter et à relire des agents. Pour ce qui suit, utilisez une fenêtre IDE
(**Afficher la fenêtre IDE**) :

- **Modifier vous-même des fichiers.** Les panneaux Fichiers et Diff ne font que lire, et
  garder ou annuler ; chaque **Ouvrir dans l’IDE** mène à une fenêtre IDE.
- **Les paramètres**, y compris les raccourcis clavier et les demandes toujours autorisées.
- **Les outils de l’agent réservés aux fenêtres.** Une discussion sans fenêtre IDE sur son dossier
  peut lire, rechercher, modifier, utiliser Git, les serveurs de langage, l’historique local, les commentaires de
  revue et exécuter des tests, mais ne se voit pas proposer le débogage, les outils Spring Boot,
  les propositions de modification ni l’affichage d’un fichier. Ouvrez le dossier dans une fenêtre IDE pour donner
  ces outils à l’agent.
- **Les exécutions de programmes et les résultats de tests pour un dossier qu’une fenêtre IDE a ouvert.** Les
  résultats de tests du panneau Exécuter et le panneau Problèmes ne montrent que ce qui s’exécute sans
  fenêtre ; la section En cours d’exécution du panneau Exécuter liste aussi les exécutions propres à la fenêtre.

Les outils propres à Editora n’ont besoin d’aucune fenêtre IDE : tant que le [serveur MCP](/docs/mcp) est
activé, l’agent d’une discussion les reçoit (diagnostics, définitions et références, résultats
de tests, historique local), et une recherche ou une question qui ne nomme aucun fichier porte sur
le dossier de la discussion.

## Pas encore là

L’ADE est en alpha. Voici ce qui arrive :

- des blocs de branche gardés d’une session à l’autre ;
- le choix entre le dossier du projet et un nouveau worktree dans la zone de saisie
  elle-même, et une liste de branches pour la base ;
- un paramètre pour que l’ADE cesse de garder l’ordinateur éveillé pendant qu’une discussion travaille ;
- l’écran de premier lancement prévu par la maquette, avec vos projets récents à choisir.

## Dépannage

**Rien ne se passe quand j’ouvre une discussion ou que je lui envoie un prompt.** La barre d’état affiche *L’IA est
désactivée : aucun agent ne peut s’exécuter* : appuyez sur **Activer l’IA** à côté, ou activez
**Activer l’IA** et l’**Agent IA** dans [Paramètres → IA](/docs/ai#turning-it-on)
depuis une fenêtre IDE.

**L’agent n’a pas démarré : le dossier n’est pas approuvé.** Vous avez refusé la question
d’approbation. Rouvrez la discussion et approuvez le dossier, ou approuvez-le dans
[Dossiers approuvés](/docs/trusted-folders).

**L’IDE dit que la discussion est « Déjà en cours ailleurs ».** L’ADE (ou une autre
fenêtre IDE) exécute cette discussion, et Editora l’a fait passer au premier plan au lieu de démarrer
un second agent. Utilisez-la là-bas, ou arrêtez-la d’abord là-bas.

**Une discussion reprise n’affiche aucun tour précédent.** La discussion a été démarrée avant
qu’Editora tienne des journaux de transcription, et son agent ne renvoie pas l’ancienne conversation
quand une discussion reprend. Les nouveaux prompts fonctionnent toujours, et l’agent a toujours son
contexte.

**Le worktree n’a pas pu être créé.** Lisez le message rouge dans la barre d’état ou
**Affichage → Journal des messages** : une base qui ne nomme aucune branche, un dépôt sans encore aucun
commit, ou un nom de branche déjà utilisé. Corrigez le champ et recommencez, ou
choisissez **Démarrer sans worktree**.

**Annuler dans le panneau Diff n’a rien fait.** Le fichier a changé depuis que le panneau l’a lu.
La barre d’état le signale ; regardez de nouveau le bloc, ou utilisez **Diff : Actualiser**.

**Les touches affichées sont celles d’Emacs.** Editora démarre avec les raccourcis Emacs jusqu’à ce que
vous en choisissiez d’autres sur la page d’accueil de l’IDE ou dans **Paramètres → Raccourcis clavier**. Si
l’ADE est la seule fenêtre, ouvrez une fenêtre IDE (`C-x 5 a`) pour en choisir.

**La fenêtre reste vide jusqu’à ce que je clique (Windows).** Vu une fois quand une autre fenêtre
recouvrait l’ADE à son démarrage. Cliquez dans la fenêtre ; si cela se reproduit, merci de
[le signaler](/docs/troubleshooting).

**Les menus affichent « Afficher ou masquer la liste des discussions ».** C’est la commande de la barre latérale, nommée
d’après la liste Discussions du panneau de l’IDE ; elle affiche et masque la barre latérale des sessions.

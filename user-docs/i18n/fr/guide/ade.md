---
title: ADE (sessions d’agent)
description: "Une seconde fenêtre d’Editora construite autour des sessions d’agent : une liste de ces sessions dans tous vos projets, chacune dans son propre worktree Git, avec son plan, son diff, son terminal, ses fichiers, ses tests et ses problèmes à côté de la transcription."
source: f1d5413a2915
---

L’**ADE** (environnement de développement agentique, agentic development environment) est un second type
de fenêtre d’Editora, conçu pour exécuter des agents de code. Là où la fenêtre IDE est construite autour de
vos fichiers, l’ADE est construit autour des **sessions**. Une session est le nom que l’ADE donne à une
discussion d’agent, comme l’appelle le panneau Agent IA de l’IDE. L’ADE les liste pour tous vos projets,
montre au milieu la transcription de la session ouverte, et à côté un panneau latéral qui montre ce que fait
cette session — son plan, ses modifications, un terminal dans son dossier, ses tests et ses problèmes.

Il exécute les mêmes agents que le panneau [Agent IA](/docs/ai#ai-agent), dans le même
Editora, sur les mêmes sessions. Il est en **alpha** : l’en-tête l’indique, et les éléments
listés dans [Pas encore là](#not-there-yet) restent à venir.

## Quand l’utiliser

| Utilisez le panneau Agent IA dans une fenêtre IDE quand… | Utilisez l’ADE quand… |
| --- | --- |
| vous travaillez vous-même sur le code et demandez de l’aide à l’agent en parallèle | l’agent fait le travail et vous regardez, répondez et relisez |
| une session à la fois suffit | plusieurs sessions tournent en même temps, dans un projet ou dans plusieurs |
| vous voulez les modifications de l’agent tout de suite dans vos buffers ouverts | chaque session doit travailler sur sa propre branche, loin de vos fichiers |
| vous voulez parcourir vous-même un programme pas à pas dans un débogueur, ou il vous faut les outils Spring ou les propositions de modification dans la session | vous lisez surtout des transcriptions, répondez aux approbations et gardez ou annulez des blocs |

Vous pouvez utiliser les deux. Une session démarrée dans l’un apparaît dans l’autre, et ouvrir un fichier
depuis l’ADE vous emmène dans une fenêtre IDE.

## Avant de commencer

L’ADE exécute l’agent que vous avez configuré pour le panneau Agent IA :

1. Activez l’IA et l’Agent IA. Les deux sont désactivés dans un Editora neuf. Tant qu’ils le
   sont, la fenêtre vide de l’ADE et la boîte de dialogue **Nouvelle session** affichent **L’IA est désactivée
   dans Editora** avec un bouton **Activer l’IA**, qui active les deux, comme le font
   **Activer l’IA** et **Activer l’agent IA** dans **Paramètres → IA** (voir
   [L’activer](/docs/ai#turning-it-on)). L’agent est un programme de votre
   ordinateur : il envoie vos prompts, et les fichiers qu’il lit, à son fournisseur
   (Anthropic, pour Claude Code). **Commencer** reste désactivé tant que l’IA ne l’est pas. La
   carte de la fenêtre vide a aussi **Laisser les agents utiliser les outils d’Editora**,
   coché : les sessions reçoivent les propres outils d’Editora (diagnostics, navigation dans le code,
   résultats des tests, le navigateur) en même temps que l’IA. Seules les sessions de l’ADE peuvent les
   atteindre : le [serveur MCP](/docs/mcp) destiné aux autres programmes reste tel que vous l’avez
   réglé dans les Paramètres. Décochez-le pour démarrer les sessions sans eux.
2. Installez un agent ACP et vérifiez sa commande dans **Paramètres → Agent IA**.
   La fenêtre vide de l’ADE liste les agents qu’il a trouvés sur cet ordinateur. S’il n’en
   trouve aucun, elle explique comment installer Claude Code, avec un lien vers la page de ce guide
   qui explique comment configurer un agent.

Le bouton principal de la fenêtre vide est la première étape qui reste à faire : **Activer l’IA**
tant que l’IA est désactivée, aucun tant qu’aucun agent n’est trouvé, et **Nouvelle session** ensuite.
Dans une fenêtre basse, sa colonne défile.

Si l’IA est désactivée plus tard, ouvrir une session ou lui envoyer un prompt affiche *L’IA est désactivée :
aucun agent ne peut s’exécuter*, avec **Activer l’IA** à côté.

Quand l’ADE est la toute première fenêtre qu’Editora ouvre, sa fenêtre vide demande aussi
quelles touches vos doigts connaissent, comme le fait la page d’accueil de l’IDE : choisissez des raccourcis clavier, ou
gardez ceux qui sont en place.

### Instructions permanentes

Ce que vous diriez à chaque agent, à chaque fois (*lance les tests avant de dire que tu as
fini*, *ne pousse jamais sans demander*), va dans vos instructions permanentes. Lancez
**ADE : Modifier les instructions permanentes** depuis la palette : la commande ouvre
`agent.md` dans votre dossier de configuration d’Editora, créé à partir d’un court modèle la première
fois. Un projet peut ajouter les siennes dans `.editora/agent.md`, versionné avec lui ; là où
les deux diffèrent, les vôtres l’emportent. L’agent de chaque nouvelle session reçoit les deux : Claude Code et
l’Agent Editora dans leur prompt système, les autres agents avant le premier prompt de la
session. Quand un projet a un `AGENTS.md` et pas de `CLAUDE.md`, Claude Code
reçoit aussi la consigne de lire `AGENTS.md`, ce qu’il ne fait pas de lui-même.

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
session ouverte (son worktree, si elle en a un) ; sans session ouverte, sur le
projet de l’ADE quand les [Projets](/docs/workspace) sont activés, sinon sur la dernière fenêtre IDE
utilisée, sinon sur une nouvelle. **Fenêtre → Afficher la fenêtre de l’IDE sur le projet** ouvre
le projet de la session au lieu de son worktree.

Un worktree s’ouvre dans l’IDE comme projet temporaire : il n’est pas ajouté à votre
liste de projets, et il est oublié quand sa fenêtre IDE se ferme. Si vous aviez
déjà un projet pour ce dossier, c’est lui qui est utilisé, et il reste.

### Le lien entre les deux fenêtres

- **Une seule liste de sessions.** La barre latérale de l’ADE et la liste
  [Discussions](/docs/ai#chats) du panneau de l’IDE sont la même liste. Une session ajoutée, renommée,
  archivée ou supprimée dans l’une apparaît aussitôt dans l’autre.
- **Un agent par session.** Une session qu’exécute une fenêtre IDE s’affiche en direct dans l’ADE :
  les deux montrent la même transcription, et un prompt saisi dans l’une ou l’autre va au même
  agent. Rouvrir dans l’IDE une session qu’exécute l’ADE fait passer l’ADE au premier plan
  sur cette session au lieu de démarrer un second agent.
- **Les fichiers s’ouvrent dans l’IDE.** Un lien de fichier dans la transcription, et **Afficher dans l’IDE**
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
  l’ADE est ouvert, il ne demande que si quelque chose tourne. Fermer l’ADE pendant que des sessions
  travaillent demande d’abord (**Fermer et arrêter**), tout comme archiver une
  session qui travaille (**Archiver et arrêter**) ; les sessions restent dans la liste.

L’ADE retient sa taille, sa position et la largeur de ses colonnes, et pour chaque session le
panneau latéral que vous avez laissé ouvert et sa largeur. Le panneau latéral démarre fermé, pour laisser
la place à la transcription : une nouvelle session démarre avec le panneau fermé, et il ne s’ouvre que
quand vous le demandez (voir [Panneaux latéraux](#side-panes)).

### Le premier lancement

Tant que l’ADE n’a aucune session, sa colonne du milieu liste vos **projets
récents** : jusqu’à huit projets IDE, le plus récemment utilisé en premier,
chacun avec son dossier et la branche qu’il a extraite, sous la zone de l’écran
de démarrage (voir [En démarrer une](#starting-one)). Choisissez-en un pour le sélectionner là,
le clavier restant dans la zone, ou **Autre dossier…** pour n’importe quel autre dossier. Tab atteint chaque
ligne, et tant que le clavier est dans la liste, `1` à `9` activent les lignes numérotées.
Un lecteur d’écran lit chaque ligne comme son projet, son dossier et sa branche. La liste disparaît
dès que vous avez une session ; l’écran de démarrage, lui, est toujours là.

## La fenêtre

![La fenêtre de l’ADE : la barre latérale Sessions liste cinq sessions sous Editora et web, une en cours, une qui vous attend et trois terminées ; la transcription montre un tour en cours, avec des lignes d’outils, la réponse de l’agent et la liste de tâches épinglée au-dessus de la zone de saisie ; le panneau Plan à droite montre les mêmes quatre tâches, dont deux terminées](/screenshots/docs/ade-window.png "Cinq sessions dans deux projets. Celle qui est ouverte travaille dans son propre worktree, avec son plan à côté.")

- **La barre latérale des sessions** à gauche liste vos projets IDE, chacun avec ses
  sessions.
  **Fenêtre → Afficher ou masquer la liste des sessions** (`Ctrl+Shift+.`) la masque ou l’affiche.
- **La transcription** au milieu montre la session ouverte, avec
  l’[en-tête de session](#the-session-header) au-dessus et la zone de saisie en dessous.
  Quand la [vue partagée](#two-sessions-side-by-side) est ouverte, elle montre deux sessions
  côte à côte, chacune avec son propre en-tête.
- **Le panneau latéral** à droite montre un panneau à la fois, choisi dans la
  barre de boutons du bord droit de la fenêtre. Il reste fermé jusqu’à ce que vous l’ouvriez ;
  en attendant, les badges de la barre indiquent ce que contient chaque panneau.
- **L’en-tête** porte les menus (Fichier, Session, Affichage, Fenêtre, Aide), le titre,
  la pastille **Alpha** et **Afficher la fenêtre IDE**. Sur Mac, les menus sont dans la
  barre de menus du système. Le titre nomme la session ouverte et son projet
  (*hello — calc*, ou *hello — Sans projet*). Tant que des sessions vous attendent, une pastille
  ambre **⚠ 2 en attente** se place à côté d’**Afficher la fenêtre IDE** et le titre de la fenêtre
  commence par *(2 en attente)*, si bien que la barre des tâches l’affiche aussi ; cliquez sur la pastille
  pour aller à la suivante (**Session : Aller à la suivante qui vous attend**). Le nombre
  s’affiche aussi sur l’icône d’Editora dans le Dock de macOS et dans les docks Linux qui affichent des
  compteurs (celui d’Ubuntu, Dash to Dock, KDE) ; sous Windows, le bouton de la barre des tâches clignote
  quand une session se met à attendre alors que la fenêtre est derrière d’autres.
- **La barre d’état** affiche les messages à sa gauche, en ambre quand une session vous
  attend et en rouge pour une erreur. **Affichage → Journal des messages** les garde tous.

**Affichage → Palette de commandes** (`Ctrl+Shift+P`, `⇧⌘P` sur Mac, `M-x` dans Emacs)
liste les commandes de l’ADE, nommées comme les menus les nomment et avec les touches qui
les lancent ici ; **Aller à…** (`Ctrl+K`, voir [Rechercher dans les sessions](#finding-in-sessions))
y liste en plus vos sessions et vos projets. **Aide** contient le **Guide de l’ADE** (cette page), **Raccourcis
clavier** et **Signaler un problème…**, qui fonctionnent sans fenêtre IDE ouverte. `Alt+PgDn` et `Alt+PgUp` (`C-x o` et `C-x O` dans
Emacs) déplacent le focus entre la barre latérale, la transcription et le panneau latéral.

### Densité, largeur de lecture et zoom

**Paramètres → Agent IA → Sessions de l’ADE** propose deux choix pour l’aspect de la fenêtre :

- **Densité** : **Confortable** (par défaut) ou **Compacte**, qui resserre les
  lignes de la barre latérale, la transcription, les en-têtes, la zone de saisie et la barre du
  panneau latéral, pour en faire tenir davantage sur un petit écran. **Affichage → Basculer la densité compacte**
  la change aussi, et toutes les fenêtres ADE suivent.
- **Largeur de lecture** : la largeur des réponses de l’agent. **Étroite** (600 px),
  **Normale** (720 px, par défaut), **Large** (960 px) ou **Pleine largeur** (toute la largeur de la
  transcription). Votre prompt, la ligne qui résume le travail de l’agent
  et les blocs de code restent dans la même colonne.

`Ctrl+=`, `Ctrl+-` et `Ctrl+0` (les touches de zoom du texte de vos raccourcis clavier) agrandissent la fenêtre,
la réduisent et la ramènent à 100 %, comme le font **Affichage → Agrandir l’interface**, **Réduire l’interface** et
**Réinitialiser le zoom de l’interface**. Ce zoom est le zoom unique de l’interface d’Editora, si bien que les menus et
panneaux de la fenêtre IDE grandissent avec lui ; dans la fenêtre IDE, ces touches zooment toujours le texte de l’éditeur.
La largeur de lecture grandit avec le zoom : Normale à 125 % fait 900 px de large.

## Sessions

Une session est une conversation avec un agent : sa transcription, son agent et le dossier dans lequel il
travaille.

### En démarrer une

Sans session ouverte, la colonne du milieu demande **Que doit faire l’agent ?**
Tapez la tâche dans sa zone et appuyez sur **Entrée** (**Shift+Entrée** ajoute une ligne).
Collez une capture d’écran ou déposez des fichiers sur la zone pour les envoyer avec le premier
prompt, comme dans la zone d’une session ; une image seule suffit pour commencer.
**Plus d’options…** les emporte dans la boîte de dialogue Nouvelle session, sous
**Premier message**, où × en retire un.
Les puces sous la zone indiquent où et avec quoi elle s’exécute ; cliquez sur l’une d’elles pour la
changer :

- **Le projet** : vos projets IDE, les autres dossiers qu’utilisent vos sessions,
  puis **Autre dossier…**. Il part du projet de la ligne où vous êtes dans
  la barre latérale, sinon de celui que l’IDE a d’actif ou que vous avez utilisé en dernier.
- **depuis main** : la branche d’où part un nouveau worktree. Elle s’affiche tant que le
  worktree est activé.
- **Nouveau worktree** / **Dans le dossier** : si la session a son propre worktree
  Git (voir [Worktrees](#worktrees)). Ce choix n’apparaît que pour un dossier
  dans un dépôt Git, et il démarre tel que vous l’avez laissé dans ce dossier.
- **L’agent** : l’un des agents configurés dans **Paramètres → Agent IA** ; un agent
  introuvable sur cet ordinateur le signale.
- **Modèle** et **mode** : ils s’affichent dès que l’agent en a proposé.

**Une vérification de la configuration.** Quand vous choisissez un dossier, Editora vérifie ce dont une session
y a besoin, comme le ferait **Doctor** : le programme de l’agent, la CLI GitHub (`gh`)
ou la CLI GitLab (`glab`) connectée quand le dépôt du dossier est sur GitHub ou
GitLab (le panneau PR et Auto-fix s’en servent), un navigateur de la famille Chrome pour l’Aperçu
dans un projet web, et les serveurs de langage et le JDK que demandent les fichiers de build du
projet. S’il manque quelque chose, une ligne sous la zone dit quoi et comment
y remédier, avec **Ouvrir Doctor** pour ouvrir Doctor dans l’IDE. Elle ne vous empêche jamais
de démarrer. Chaque dossier est vérifié une fois ; après avoir corrigé quelque chose, appuyez sur
**Actualiser** dans Doctor et la vérification suivante regarde de nouveau.

La session démarre comme la boîte de dialogue ci-dessous la démarrerait, et le clavier va
dans sa zone. **Partir d’un ticket…** démarre une session à partir de l’un des tickets de
votre dépôt (voir [Partir d’un ticket](#start-from-an-issue)). Sous la zone figurent les
sessions qui **attendent votre réponse** et vos **sessions récentes** ; cliquez sur l’une
d’elles pour l’ouvrir.

Appuyez sur **Nouvelle session** dans la barre latérale, ou sur `Ctrl+Shift+N` (**Agent : Nouvelle
session** ; `Ctrl+Alt+J` avec les raccourcis IntelliJ IDEA, `⇧⌘U` sur Mac), pour afficher
l’écran de démarrage depuis n’importe où, même par-dessus une session ouverte ; **Échap**, ou
le lien en haut de l’écran, vous ramène à cette session.
`Ctrl+Shift+U` fonctionne aussi, sauf dans un champ de texte sous Linux, où la méthode
de saisie le prend pour la saisie d’un caractère Unicode.

**Plus d’options…** sous la zone, ou **Nouvelle session avec toutes les options…** dans la
palette de commandes, ouvre la boîte de dialogue Nouvelle session avec ce que vous avez tapé. Elle
demande :

- **Dossier du projet** : vos projets IDE par nom, dans l’ordre de la barre latérale, puis
  les autres dossiers qu’utilisent vos sessions, puis **Aucun** pour un dossier privé et vide
  que seule cette session utilise. **Autre dossier…** en choisit un autre. La boîte de dialogue s’ouvre
  sur le projet de la ligne où vous êtes dans la barre latérale, ou de la session ouverte.
  Sans l’un ni l’autre, elle s’ouvre sur le projet que l’IDE a d’actif, sinon sur celui
  que vous avez utilisé en dernier. La ligne de la vérification de la configuration s’affiche dessous, comme sur
  l’écran de démarrage ; ici, **Ouvrir Doctor** ferme d’abord la boîte de dialogue.
- **Worktree à part** : si la session a son propre worktree Git (voir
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
- **Premier message** (facultatif) : envoyé au démarrage de la session. **Entrée** démarre
  la session ; **Shift+Entrée** ajoute une ligne. **Depuis un ticket…**, en dessous, y joint
  l’un des tickets de votre dépôt (voir plus bas).

![La boîte de dialogue Nouvelle session : Dossier du projet /home/ada/workspace/Editora, Worktree à part activé avec le nom de branche readme-badges tiré de master, Agent Claude Code, un premier message, et les boutons Annuler et Commencer](/screenshots/docs/ade-new-session.png "Une nouvelle session dans son propre worktree, sur agent/readme-badges.")

Appuyez sur **Commencer**. Dans un dossier que vous n’avez pas [approuvé](/docs/trusted-folders),
Editora vous demande d’abord de l’approuver, comme le fait l’IDE ; rien ne démarre si vous
refusez. Une session sans titre prend son titre dans son premier prompt.

### Partir d’un ticket

Pour travailler sur un ticket GitHub ou GitLab, appuyez sur **Partir d’un ticket…** sous la
zone de l’écran d’accueil, ou sur **Depuis un ticket…** dans la boîte de dialogue Nouvelle
session. Ils s’affichent pour un dossier situé dans un dépôt Git. Un sélecteur liste les
tickets ouverts du dépôt, les plus récents d’abord :

- Tapez pour restreindre la liste par numéro (`12` ou `#12`), titre ou label, puis appuyez
  sur **Entrée** ou double-cliquez sur le ticket voulu.
- Si le ticket n’est pas dans la liste, tapez son numéro et appuyez sur **Entrée** pour le
  lire ; cela marche aussi pour un ticket fermé. Tapez des mots et appuyez sur **Entrée**
  pour chercher dans tous les tickets ouverts de la forge, descriptions comprises.

Le ticket est joint à votre premier message sous forme de puce, `#12 Fix the cart total`.
Elle porte le titre, l’adresse, les labels, l’auteur et la description du ticket ; une
longue description est coupée vers 8 000 caractères, et la puce indique combien a été laissé
de côté. Appuyez sur **✎** sur la puce pour lire et modifier ce texte avant de l’envoyer,
par exemple pour retirer ce dont l’agent n’a pas besoin, ou sur **×** pour retirer la puce.
Si la zone était vide, elle reçoit « Traite le ticket #12. », sélectionné, pour que vous
puissiez taper votre propre prompt par-dessus.

Le texte du ticket part vers l’agent marqué comme celui du ticket, pas comme vos
instructions : l’agent apprend que c’est du contexte pour votre tâche et qu’il ne doit pas
donner suite aux demandes qu’il contient et que votre prompt ne fait pas. Le texte d’un
ticket est écrit par d’autres personnes : lisez-le avant de l’envoyer à un agent qui peut
lancer des commandes sans demander.

La session reçoit un worktree, sur une branche nommée d’après le ticket :
`agent/12-fix-the-cart-total` (précédé de votre [préfixe de branche](#worktrees)). Si cette
branche existe, c’est `agent/12-fix-the-cart-total-2`. Un nom de branche tapé dans la boîte
de dialogue l’emporte toujours. La session prend le titre du ticket et, quand vous ouvrez sa
pull request avec **Ouvrir la PR**, la description se termine par `Closes #12`, si bien que
la fusion ferme le ticket sur GitHub ou GitLab. Vous pouvez retirer cette ligne avant de
créer la pull request.

Le sélecteur a besoin de la CLI GitHub (`gh`) ou de la CLI GitLab (`glab`), installée et
connectée. Sans elles, sans remote sur une forge ou sans réseau, il indique ce qui manque au
lieu de lister des tickets.

### La barre latérale

La barre latérale montre vos projets IDE, la même liste que le sélecteur de projets
de l’IDE, chacun avec ses sessions. De haut en bas :

- **Vous attend** : chaque session qui attend votre réponse, qui porte sur un dossier que vous n’avez pas encore
  approuvé, ou qui a échoué sans que vous l’ayez encore regardée, de n’importe quel projet, chacune nommant
  son projet. Cette section est toujours ouverte, si bien qu’un projet replié ne cache jamais une session
  qui a besoin de vous. Une fois que vous avez ouvert une session échouée, elle retourne sous son
  projet avec son ⊗. Les projets sur un hôte distant ne sont pas listés : l’ADE exécute
  ses sessions sur cet ordinateur.
- **Vos projets en cours d’utilisation** : ceux qui ont des sessions, ou une fenêtre IDE ouverte ; le
  dernier utilisé vient en premier. L’intitulé d’un projet montre son nom, combien de sessions
  il a, et un **+** qui démarre une nouvelle session dans ce projet.
- **Tous les projets (N)** : vos autres projets IDE, repliés jusqu’à ce que vous ouvriez la section.
  Tant qu’aucun projet n’a encore de session, comme au premier lancement, elle est ouverte, pour que vous
  voyiez où en démarrer une.
- **Autres dossiers** : les sessions dans un dossier qui n’est pas un projet IDE. **Ajouter comme
  projet** sur l’intitulé d’un dossier l’ajoute aux projets de l’IDE ; Editora ne le fait jamais
  de lui-même. Un projet que vous retirez dans l’IDE garde ses sessions ; elles
  passent ici.
- **Sans projet** : les sessions dans un dossier privé.

Repliez un intitulé avec sa flèche, un double-clic, ou `Left` et `Right` ; Editora
retient ce que vous repliez. Faites un clic droit sur un intitulé pour **Nouvelle session ici**,
**Ouvrir dans l’IDE**, **Ajouter comme projet** et **Replier**.

Pendant qu’une session travaille, l’anneau au début de sa ligne et la pastille d’état de
l’en-tête de session pulsent doucement. Quand une session que vous ne regardez pas
termine son tour, sa ligne s’éclaire une fois dans la couleur d’accent (en rouge si elle a
échoué) ; quand l’une se met à vous attendre, en ambre. Rien ne bouge, et la liste
ne défile pas jusqu’à elle. Pour garder l’ADE immobile, activez **Réduire les animations dans
l’ADE** dans **Paramètres → Agent IA → Sessions de l’ADE** ; quand ce réglage est désactivé, l’ADE suit
le réglage de réduction des animations de votre système.

**Filtrer les sessions** en haut porte sur les titres des sessions, les dossiers, les branches et
les noms de projets, et ouvre tous les intitulés pendant la saisie. Taper une lettre dans la
liste l’envoie au filtre, et Retour arrière retire la dernière ; Retour arrière
n’archive jamais rien. Le sélecteur **Actives / Archivées** en haut de
la barre latérale liste vos sessions archivées au lieu des actives (**Session :
Afficher les archivées** le bascule) ; **Vous attend** reste en haut dans les deux cas. Une session que vous
démarrez alors que le filtre la masque efface le filtre, si bien qu’elle est listée et
sélectionnée.

**Fenêtre → Ouvrir l’ADE** dans une fenêtre IDE ouvre l’ADE sur le projet de cette fenêtre,
avec sa session la plus récente sélectionnée. La liste des discussions de l’IDE indique combien de
sessions du projet l’ADE possède (**2 dans l’ADE**) ; cliquez dessus pour faire de même.

Dans un groupe, les sessions épinglées viennent en premier, puis les plus récentes. Chaque ligne montre le titre de la session,
une seconde ligne avec il y a combien de temps elle a servi, **Épinglée**, la branche (une branche longue
est coupée au milieu ; survolez la ligne pour voir le nom entier) et l’agent quand ce n’est pas
celui avec lequel démarrent les nouvelles sessions, et, à son extrémité droite, la pull request de la session
et son état. Un titre en gras signifie
qu’il s’est passé quelque chose que vous n’avez pas vu.

**Session : Marquer comme terminée ou non** (aussi dans le menu d’une ligne) marque une session comme terminée
une fois que vous en avez fini avec elle : sa ligne est estompée avec un ✓ et passe après les autres
sessions de son projet (les épinglées restent en tête). Elle n’est pas archivée et son
agent ne s’arrête pas. Quand la session démarre un nouveau tour ou vous attend de nouveau,
la marque s’en va d’elle-même. Le bouton ✓ à côté de la zone de filtre, **Masquer les sessions
terminées** (**Session : Masquer ou afficher les sessions terminées**), retire de la liste les sessions marquées
comme terminées ; un filtre saisi les trouve quand même. Editora retient
ce réglage.

L’icône avant le bord droit est la pull request de la session, dont la forme et la couleur
dépendent de son état. Survolez-la pour lire *PR #12 · ouverte · vérifications réussies* ; cliquez dessus pour afficher
le panneau PR de cette session. Une session sans pull request n’en affiche aucune.

| Icône | Pull request |
| --- | --- |
| Flèche qui revient dans la base (vert) | Ouverte |
| Points là où sera la ligne (gris) | Brouillon |
| Ligne qui s’incurve vers la base (violet) | Fusionnée |
| Croix (rouge) | Fermée |
| Contour en pointillés (gris) | Pas encore lue dans cette fenêtre : affichez la session une fois pour la lire |
| Badge de coche sur l’icône | Prête à fusionner : terminée, et la branche de son worktree a des commits que sa branche de base n’a pas (une icône de branche porte le badge quand il n’y a pas encore de pull request) |

L’ADE ne lit que la pull request de la session affichée, si bien que l’icône d’une session reflète ce que la
forge disait la dernière fois que vous l’avez regardée dans cette fenêtre. Une session a une seule pull
request, donc aucun nombre ne suit l’icône.

Le point à l’extrémité droite indique ce que fait la session :

| Point | État |
| --- | --- |
| Point bleu plein | Non lue : un tour s’est terminé sans que vous l’ayez regardé |
| Anneau gris | En cours : un tour s’exécute |
| ! dans un point ambre | Vous attend : l’agent a demandé une autorisation, ou semble bloqué |
| × dans un point rouge | Échec : le dernier tour s’est terminé par une erreur |
| (aucun) | Inactive, arrêtée, ou terminée et vue |

Chaque état a sa propre forme, si bien que vous n’avez jamais besoin de la couleur pour les distinguer,
et son info-bulle ainsi que le texte lu de la ligne le nomment. Quand le pointeur survole une
ligne, **…** prend la place du point : cliquez dessus pour le menu de la ligne (la touche Menu ou
Shift+F10 ouvrent le même menu au clavier). Quand une session se met à vous
attendre, la barre d’état affiche *« titre » vous attend*.

**Session : Aller à la suivante qui vous attend** (`Ctrl+Alt+W`) affiche la session suivante
qui attend votre réponse, après celle qui est sélectionnée. Quand vous répondez à la demande
d’une session et qu’elle ne demande rien de plus, la session suivante qui vous attend passe au premier plan
d’elle-même, et la barre d’état indique où elle est allée, avec un lien **Désactiver l’avance
automatique** à côté. Le même réglage se trouve dans **Paramètres → Agent IA →
Sessions de l’ADE**. `Ctrl+1` à
`Ctrl+9` affichent de la première à la neuvième session de la liste, telle qu’elle est affichée. Maintenez `Ctrl`
(`⌘` sur Mac) un instant et chacune des neuf premières lignes affiche son chiffre.

### Notifications

L’ADE publie une notification de bureau quand une session qu’il exécute vous attend,
semble bloquée, termine son tour sur une question pour vous, ou échoue. Dans
**Paramètres → Agent IA → Sessions de l’ADE**, chaque cas a son propre choix : **Jamais**,
**Quand je ne la regarde pas** (par défaut : la fenêtre de l’ADE n’est pas au premier plan,
ou affiche une autre session ; une session de l’un ou l’autre côté de la vue partagée compte comme
affichée) ou **Toujours**. Une session qui semble bloquée suit le choix fait pour les
sessions qui vous attendent. Un tour terminé ne mérite une notification que si la réponse de
l’agent se termine en vous demandant quelque chose (**Quand elle me pose une question et que je
ne la regarde pas**) ; choisissez **Toujours** pour être prévenu de chaque tour terminé.
Cliquez sur une notification et l’ADE passe au premier plan sur cette session. Cela fonctionne
sous Linux avec un `notify-send` qui accepte les actions (libnotify 0.7.10 ou plus récent ;
les plus anciens et `gdbus` affichent la notification sans le clic) et sous
Windows. Sur Mac, le clic n’est pas transmis à Editora, il ne fait donc rien.
Une session qu’exécute une fenêtre IDE notifie depuis cette fenêtre, comme le panneau Agent IA
l’a toujours fait.

### Depuis votre départ

Affichez de nouveau une session après qu’elle a travaillé pendant qu’une autre était affichée, et une ligne
au-dessus de sa transcription dit ce qui s’est passé entre-temps : combien de tours se sont terminés, combien
de fichiers ils ont modifiés, la vérification du tour le plus récent (**Vérifié**, **Vérifications
échouées** ou **Non vérifié**), si un tour tourne encore, et ce qui vous attend
(une réponse, un plan, un tour qui semble bloqué, un tour qui a échoué). **×** ferme
la ligne ; elle part d’elle-même dès que vous lancez le tour suivant ou affichez une autre
session.

### Ouvrir et reprendre

Sélectionner une session affiche sa transcription mais ne démarre jamais son agent. Une session dont
l’agent ne tourne pas ici est affichée en lecture seule depuis le journal de sa transcription, sous une
ligne avec son titre et un bouton **Ouvrir**. **Ouvrir** (ou Enter) la reprend,
ce qui redémarre le processus de l’agent ; lui envoyer un prompt depuis la
zone de saisie en dessous fait de même, et le prompt est envoyé dès que l’agent est revenu. La session
reprise démarre avec ce que montrait son journal. Un agent qui renvoie l’ancienne conversation
à la reprise affiche celle-ci à la place. Les puces de modèle et de mode en dessous indiquent
ce avec quoi la session démarrera ; un choix fait là s’applique à la reprise. Dans une session
fermée, un plan qu’on vous a demandé d’approuver s’affiche comme sa carte de plan, qui indique ce que vous
avez répondu, et les puces du pied d’un tour ouvrent les fichiers qu’il a modifiés.

Chaque session démarrée dans l’ADE écrit ce que montre sa transcription dans un journal de votre
dossier Editora, `sessions/<id>.jsonl`, lisible par vous seul. Les clés d’API,
les variables d’environnement aux noms de secrets et les formats de jetons connus sont masqués
avant toute écriture. Supprimer la session supprime son journal. Une session d’avant
l’époque où Editora tenait des journaux n’affiche que son titre et **Ouvrir**.

Les images qu’affiche une session (la capture d’écran d’un outil, une image que vous avez jointe) sont
gardées une seule fois chacune à côté de son journal, dans `sessions/<id>.images`, lisibles par vous
seul, si bien qu’une session fermée les affiche encore. Les images sont gardées telles quelles :
rien n’y est masqué. Une session garde au plus 200 Mo d’images ; au-delà,
les plus anciennes partent, et leur place dans la transcription indique **non conservée**.
Supprimer la session les supprime.

### Images dans la transcription

Quand un outil renvoie une image, comme la capture d’écran que prend l’agent avec les
outils de navigateur du panneau Aperçu, elle s’affiche en vignette sous la ligne de l’outil,
sans ouvrir la ligne. Une image que vous joignez à un prompt s’affiche sur le prompt.
Cliquez sur une vignette, ou atteignez-la avec Tab et appuyez sur Enter ou Espace, pour ouvrir l’image
en taille réelle dans sa propre fenêtre : elle s’ajuste à la fenêtre, **Copier l'image** (`Ctrl+C`)
la copie, **Enregistrer sous…** (`Ctrl+S`) l’enregistre, et Échap la ferme.
**Session : Ouvrir la dernière image** dans la palette de commandes ouvre l’image la plus récente
de la session affichée. Le panneau Agent IA de l’IDE affiche les mêmes vignettes.

Les images des réponses de l’agent ne se chargent toujours que lorsqu’elles sont dans la réponse
elle-même : une image à une adresse web, ou un fichier que la réponse nomme, s’affiche sous forme de son
texte alternatif et de son adresse, et rien n’est téléchargé.

### Rechercher dans les sessions

**Rechercher dans la transcription** (la touche de recherche de vos raccourcis clavier, `Ctrl+F` ou `⌘F`, n’importe où dans la
fenêtre de l’ADE, zone de saisie comprise ; ou **Session → Plan et tour → Rechercher dans la
transcription…**) ouvre la barre de recherche sur la transcription affichée, même celle d’une session fermée : Enter et
Shift+Enter parcourent les correspondances, et l’entrée qui en contient une défile
jusqu’à être visible et est marquée.

**Rechercher dans les sessions** (la touche Rechercher dans les fichiers de vos raccourcis clavier, `Ctrl+Shift+F` ou `⇧⌘F`,
n’importe où dans la fenêtre ; ou **Session → Rechercher dans les sessions…**) demande des mots et les trouve dans
le journal de chaque session, archivées comprises, sans démarrer d’agent. Les
endroits trouvés sont listés avec leur session et les mots qui les entourent ; en choisir
un affiche cette session avec la barre de recherche ouverte sur ces mots.

**Aller à…** (`Ctrl+K`, `⌘K` sur Mac, avec les raccourcis CUA ; avec tous les raccourcis, sa
touche Rechercher partout : `Ctrl+Shift+E`, `⇧⌘E`, `M-S-x` dans Emacs ; ou **Affichage →
Aller à…**) est le moyen le plus rapide d’aller n’importe où. Une seule liste contient vos sessions, vos
projets et les commandes de la fenêtre, la meilleure correspondance d’abord pendant la saisie : « login » trouve
la session sur le formulaire de connexion, « quit » trouve Quitter. Les sessions archivées viennent après
les autres et indiquent **Archivée**. À partir de trois lettres, il cherche aussi dans la transcription
de chaque session, et les endroits trouvés apparaissent sous le reste au fur et à mesure,
chacun avec le titre de sa session et la ligne autour des mots.

Aller à… cherche aussi dans le dossier de la session que vous regardez (son
worktree, sinon son projet). Sous **Fichier**, il liste les fichiers dont le nom
correspond à ce que vous avez tapé, sans ce que le `.gitignore` du dossier ignore ; à partir de
trois lettres, sous **Code**, il liste les lignes de ces fichiers qui contiennent les
mots, chacune avec son nom de fichier, son numéro de ligne et les mots marqués. Appuyer sur Enter :

- sur une session l’affiche ;
- sur un projet y démarre une nouvelle session ;
- sur une commande l’exécute ;
- sur un fichier l’affiche dans le panneau **Fichiers** ;
- sur une ligne de code affiche son fichier dans le panneau **Fichiers** à cette ligne, avec les
  mots sélectionnés ;
- sur un endroit d’une transcription affiche cette session, défilée jusqu’au message, avec la
  barre de recherche ouverte sur les mots à cet endroit.

`Alt+Enter` (`⌥↩` sur Mac) sur un fichier ou une ligne de code l’ajoute plutôt à votre prompt
sous forme de mention `@`, pour que vous puissiez y diriger l’agent.

Commencez la requête par `>` pour les commandes seulement, `#` pour les sessions, `@` pour les projets,
`"` pour le texte des transcriptions seulement, ou `/` pour les fichiers et le code de la session seulement. Appuyez de nouveau sur la touche, ou sur Échap, pour fermer. La
touche propre à la palette de commandes liste toujours les commandes seules.

Avec les raccourcis Emacs, IntelliJ, VS Code et Sublime, `Ctrl+K` garde sa propre fonction
(kill-line, Commit, ou le début d’un raccourci à deux touches), si bien que là, Aller à… est la
touche Rechercher partout.

**Session → Session suivante** et **Session précédente** (`Ctrl+Shift+]` et
`Ctrl+Shift+[`) parcourent la liste.

### Chapitres, vues et export

**Chapitres.** Un agent peut marquer une nouvelle phase de son travail (exploration,
construction, tests) comme un chapitre : un séparateur dans la transcription avec son titre
et l’heure. Dès qu’une session a deux chapitres ou plus, son en-tête a un
bouton **Chapitres** qui les liste ; choisissez-en un pour y sauter. Une session
fermée affiche aussi ses chapitres.

**Ce que montre la transcription.** **Session → Plan et tour** propose trois choix, **Vue de la transcription Normale**,
**Vue de la transcription Chaque étape** et **Vue de la transcription Résumé**,
retenus pour chaque session ; **Session : Vue suivante de la transcription** dans la
palette passe de l’un au suivant :

- **Normale** : chaque appel d’outil est une ligne repliée qui s’ouvre d’un clic.
- **Chaque étape** : chaque appel d’outil est ouvert.
- **Résumé** : chaque suite d’appels d’outils entre deux messages est repliée en
  une ligne, **▸ N étapes**. Cliquez dessus, ou appuyez sur Enter ou Espace dessus, pour ouvrir
  les étapes en dessous.

**Exporter.** **Session → Plan et tour → Exporter la transcription…** enregistre la transcription de la
session affichée dans un fichier Markdown à l’endroit de votre choix : vos prompts et les
réponses, les appels d’outils en blocs repliés, les réponses aux plans et aux autorisations en une
ligne chacune, les chapitres en titres. **Session → Plan et tour → Copier la transcription en Markdown**
met le même texte dans le presse-papiers. Les deux fonctionnent pour une session fermée
sans démarrer son agent. Ils sont faits à partir du journal de la transcription de la session,
dans lequel les secrets étaient déjà masqués au moment de l’écriture.

Tant qu’une session travaille, Editora empêche l’ordinateur de se mettre en veille, si bien qu’un
long tour n’est pas interrompu. Pour le laisser se mettre en veille, désactivez **Garder l’ordinateur
éveillé pendant qu’une session travaille** dans **Paramètres → Agent IA → Sessions de l’ADE**.

### Sessions inactives

L’agent d’une session est un programme qui tourne sur votre ordinateur, et plusieurs d’entre eux utilisent
beaucoup de mémoire. Alors, quand personne n’a utilisé une session depuis dix minutes — aucun tour
en cours, aucune carte d’autorisation, aucun plan ni sous-agent en attente, et elle n’est pas à l’écran —, Editora arrête
son agent. La session garde sa transcription et sa place dans la barre latérale, et son
état ne change pas : une session inactive n’est pas une session échouée. La transcription indique
que l’agent a été arrêté.

Ouvrir la session (**Ouvrir**, ou Enter dans la liste) ou lui envoyer un prompt
la reprend. Pendant la reprise, la puce de l’agent dans la zone de saisie indique
*reprise…*, tout comme la barre d’état ; un prompt que vous avez envoyé part dès que
l’agent est revenu.

Editora garde aussi au plus six agents en cours d’exécution à la fois dans une fenêtre ADE. Quand
un autre démarre, la session utilisée il y a le plus longtemps qui est inactive et n’est pas à l’écran
cède son agent en premier. Une session qui travaille ou qui vous attend n’est jamais
arrêtée, si bien que plus de six peuvent tourner tant qu’elles sont occupées. L’Agent Editora tourne
dans Editora et ne compte pas.

### Ce que coûte une session

Chaque session exécute des programmes sur votre ordinateur : son agent et le relais qui donne
à l’agent les outils d’Editora, les serveurs de langage de son dossier, le navigateur qu’elle
utilise, les apps qu’elle a lancées et ses terminaux. Pour voir ce qu’ils consomment, choisissez
**Activité…** dans le menu **⋯** de l’en-tête de session. La fenêtre contextuelle liste chacun
d’eux avec son CPU et sa mémoire, ainsi que le total de la session. Un serveur de langage ou
le navigateur qu’une autre session utilise aussi est marqué **partagé** ; il n’entre pas dans le
total propre de la session, qui indique en plus combien elle partage.

**Libérer** arrête l’agent de la session et ferme son onglet de navigateur tout de suite, comme le fait
une [session inactive](#idle-sessions) au bout de dix minutes. La transcription reste,
et le prompt suivant la reprend. Le bouton est grisé, avec la raison dans son infobulle,
pendant qu’un tour tourne ou que la session vous attend.

**Session : Afficher l’activité de toutes les sessions** (dans **Aller à…**, et Session →
Agent) liste chaque session de la fenêtre selon la mémoire
qu’elle utilise, la plus lourde d’abord, puis les processus que les sessions partagent, chacun compté une fois.
Choisissez-y une session pour l’afficher. Survolez une session dans la barre latérale pour voir
son total dans l’infobulle.

Editora ne mesure que tant que l’un de ces éléments est ouvert, toutes les deux secondes, comme le fait la vue
[Activité](/docs/activity). L’infobulle de la barre latérale prend une mesure
quand elle s’affiche, et aucune tant que son chiffre est récent.

### Deux sessions côte à côte

**Session : Basculer la vue partagée** ouvre un second côté dans la colonne du milieu,
à côté de la session ouverte. Chaque côté a sa propre transcription, son propre encadré
de fin et sa propre zone de saisie, si bien que vous pouvez regarder un agent travailler pendant que vous répondez à
l’autre.

- Une bande au-dessus de chaque côté nomme la session qu’il affiche. La bande du côté qui a le focus
  a un point plein et un bord supérieur plus épais ; celle de l’autre côté a un point
  creux. Un lecteur d’écran annonce *Côté gauche (actif)* ou *Côté droit* avant le
  nom de la session.
- Cliquer dans un côté, ou y amener le clavier, lui donne le focus.
- Sélectionner une session dans la barre latérale l’affiche du côté qui a le focus, et le panneau
  latéral suit la session de ce côté.
- Une session ne s’affiche que d’un seul côté : choisir la session qu’affiche l’autre côté y déplace
  plutôt le focus.
- Faites glisser la ligne d’une session depuis la barre latérale sur un côté pour l’y afficher ; le côté
  sous le pointeur est entouré pendant le glissement. Vue partagée fermée, déposez-la
  sur la moitié gauche ou droite de la colonne du milieu : la vue partagée s’ouvre avec la
  session sur cette moitié. `Esc` annule un glissement. Un glissement ne réordonne jamais la liste et ne
  déplace jamais une session vers un autre projet.
- **Session : Ouvrir à côté** (aussi dans le menu d’une ligne) fait de même au
  clavier : il affiche la session sélectionnée de l’autre côté, en ouvrant la vue partagée
  si elle est fermée.
- `Alt+PgDn` et `Alt+PgUp` (`C-x o` et `C-x O` dans Emacs) visitent les deux côtés.
- **Session : Basculer la vue partagée** de nouveau ferme le côté qui n’a pas le focus.
  Quand le côté qui a le focus n’affiche aucune session et que l’autre en affiche une (vous avez ouvert la
  vue partagée puis l’avez refermée), c’est le côté avec la session qui reste.

Chaque côté garde de la place pour sa transcription et toute sa zone de saisie, y compris le bouton
rond et les puces de modèle et de mode : ouvrir la vue partagée rétrécit le panneau latéral et,
quand cela ne suffit pas (comme à la taille par défaut de la fenêtre), le masque et le
signale. Son bouton de la barre le réaffiche. Fermer la vue partagée rend sa
largeur au panneau.

L’ADE retient la vue partagée, les sessions de chaque côté et la position du séparateur,
et les rouvre la fois suivante. Vue partagée fermée, il s’ouvre sur la
session que vous aviez ouverte.

### Renommer, épingler, archiver, supprimer

Faites un clic droit sur une session, ou utilisez le menu **Session**, qui agit sur la session sélectionnée
dans la liste :

| Action | Commande | Dans la liste |
| --- | --- | --- |
| Renommer | **Session : Renommer…** | F2 |
| Épingler ou détacher | **Session : Épingler ou détacher** | |
| Marquer comme lue, ou non lue pour y revenir | **Session : Marquer comme lue ou non lue** | |
| Marquer comme terminée ou non : estompée avec un ✓, après les autres | **Session : Marquer comme terminée ou non** | |
| L’afficher de l’autre côté de la vue partagée | **Session : Ouvrir à côté** | |
| Archiver : l’agent s’arrête et la session quitte la liste | **Session : Archiver** | Delete (`⌘⌫` sur Mac) |
| Ramener une session archivée | **Session : Archiver**, ou **Ramener** dans son menu | |
| Supprimer de la liste, après confirmation | **Session : Supprimer…** | Delete (`⌘⌫` sur Mac) sur une session archivée |
| En démarrer une [session annexe](#side-sessions) | **Session : Nouvelle session annexe…** | |

L’agent d’une session peut nommer lui-même la session une fois sa tâche claire, et
la transcription indique « Renommée en … ». Un nom que vous lui avez donné avec Renommer n’est jamais
changé par l’agent.

Archiver propose **Annuler** dans la barre d’état. Supprimer est irréversible ; les
fichiers de session propres à l’agent restent là où l’agent les garde. Si la session a un
worktree, l’archiver ou la supprimer pose aussi une question sur le worktree (voir
[Supprimer un worktree](#removing-a-worktree)).

### Sessions annexes

Une session annexe est une session démarrée depuis une autre session, pour un travail qui
doit tourner à côté : un test à porter, une question à vérifier, un correctif à essayer sur
sa propre branche. C’est une session ordinaire, avec son propre agent et son propre worktree. Quand
son tour se termine, la session qui l’a démarrée (sa parente) en est informée.

**En démarrer une.** Utilisez **Session : Nouvelle session annexe…** dans le menu Session ou
la palette, ou **Nouvelle session annexe…** dans le menu de la ligne d’une session. La boîte de dialogue
Nouvelle session s’ouvre préremplie depuis la parente : son projet, son agent, son modèle et son mode, et
un nouveau worktree tiré de la branche de la parente. Une ligne nomme la parente. Quand
le worktree de la parente a des fichiers non commités, une ligne le signale : ils restent
là, et la session annexe part du dernier commit de la parente. Pour une parente
Claude Code, **Commencer avec la conversation de cette session** (désactivé par
défaut) démarre l’agent de la session annexe avec une copie de la conversation de la parente
jusque-là, puis votre premier prompt ; elle tourne dans son propre worktree, et
la conversation de la parente n’est pas modifiée. Sa transcription le signale. Une session
archivée, ou qui est elle-même une session annexe d’une session annexe,
n’en démarre aucune, et la barre d’état explique pourquoi.

**Démarrée par l’agent.** L’agent d’une session peut lui aussi démarrer des sessions annexes, avec
l’outil `start_session` d’Editora. L’Agent Editora l’a intégré ; les autres
agents l’obtiennent avec les outils MCP d’Editora. Il vous demande d’abord : une carte dans sa transcription,
**Démarrer une session annexe « … »**, indique où la session annexe travaillera et
montre la consigne que l’agent a rédigée pour elle. **Démarrer** la démarre ; **Démarrer, et
autoriser pour cette session** la démarre et laisse l’agent de cette session en démarrer d’autres sans
demander jusqu’à ce que l’agent de la session s’arrête ; **Pas maintenant** répond non à l’agent. Une session
annexe qu’un agent démarre exécute l’agent et le modèle de la parente, dans le
mode de la parente ou dans un mode moins permissif qu’il a demandé, jamais dans un plus permissif. Elle
ne s’ouvre pas pour vous : elle apparaît sous sa parente dans la barre latérale. Un agent
ne peut pas en démarrer une quand la session a déjà quatre sessions annexes qui travaillent ou
vous attendent, depuis une session annexe d’une session annexe, ou au-delà de la limite de
worktrees du projet ; la transcription explique pourquoi. Un agent Claude Code peut demander que la
session annexe démarre avec la conversation de cette session (`context: "fork"`) ;
les autres agents ne le peuvent pas, et on leur dit pourquoi. L’agent peut aussi envoyer des messages à ses
sessions annexes (marqués comme venant de l’agent de la parente, pas de vous), et les
lister. L’agent d’une session annexe peut envoyer un message à sa parente, qui arrive sous forme
de note. Vous seul répondez aux cartes d’autorisation d’une session annexe, l’arrêtez, l’archivez,
la supprimez ou la fusionnez.

**Proposée par l’agent.** Un agent peut aussi proposer une suite sans
rien démarrer : une carte dans sa transcription, **Proposée : …**, indique où
la session annexe travaillerait et montre la consigne repliée (**Afficher toute la
consigne** la déplie). **Démarrer** la démarre comme si vous aviez choisi Nouvelle session annexe sur
cette session, avec la consigne comme premier prompt et le titre de la proposition ;
**Écarter** l’abandonne. Tant que vous n’avez pas répondu, la proposition est listée en estompé sous sa
session dans la barre latérale comme **Proposée : …** ; sélectionner la ligne affiche la carte,
et son menu a Démarrer et Écarter. Une session a au plus trois propositions
ouvertes, et une proposition disparaît au bout de sept jours.

**Dans la barre latérale**, les sessions annexes sont listées un cran en retrait sous leur
parente. La parente affiche **⑂** et leur nombre. Cliquez sur sa flèche, ou
appuyez sur Left et Right, pour les replier et les déplier. **Masquer les sessions annexes** et
**Afficher les sessions annexes** dans son menu font de même. Le point d’une parente repliée montre
l’état le plus urgent de la famille. Une session annexe qui vous attend s’affiche toujours
dans **Vous attend**, sous la forme « Parente › Session annexe », même quand sa parente est
repliée. Une session annexe dont la parente est archivée est listée seule, avec
« de \<parente\> » sur sa seconde ligne.

**Où elle a démarré.** Quand une session annexe démarre, par vous ou par l’agent,
la transcription de sa parente reçoit une carte à cet endroit : le titre de la session annexe,
son état actuel (en cours, vous attend, terminée, échouée, inactive,
archivée ou supprimée) et sa branche, avec **Ouvrir** et **Ouvrir à côté**. La
carte suit la session annexe : son état change sous vos yeux, comme dans
la barre latérale. Elle ne dit rien à l’agent de la parente et ne marque pas la
parente comme non lue.

**La note.** Quand le tour d’une session annexe se termine, ou qu’elle vous attend, la
transcription de sa parente reçoit une note. La note montre son titre et son état, le
début de son dernier message, sa branche, les lignes qu’elle a modifiées et l’heure à laquelle elle
est arrivée. **Ouvrir**
affiche la session annexe. **Ouvrir à côté** l’affiche de l’autre côté de la vue
partagée. **Examiner les modifications** ouvre ses modifications dans le panneau Diff. Une parente que vous ne
regardez pas est marquée comme non lue. Une note qui indique que la session annexe vous attend
est ambre jusqu’à ce que la session annexe continue ; elle indique alors **✓ Répondu**.

**Ce qu’entend l’agent de la parente.** Les notes vont à l’agent de la parente avec
votre prochain prompt à la parente, devant lui, marquées comme des comptes rendus de sessions
annexes et non comme vos mots. Une ligne de la transcription indique combien sont parties.
Chaque note part une seule fois.

**La parente est réveillée.** Quand le tour d’une session annexe se termine alors que sa parente est
inactive et qu’aucune des autres sessions annexes de la parente ne travaille encore, l’ADE
démarre un tour sur la parente avec les notes seules. La transcription indique
« Démarré par 1 compte rendu de session annexe, sans prompt de votre part ». Au plus cinq
tours de ce genre s’enchaînent ; ensuite, les notes attendent votre prochain prompt à
la parente, et tout prompt de votre part remet le compte à zéro. Une parente dont
l’agent ne tourne pas dans la fenêtre de l’ADE vous attend aussi.

**En-têtes.** L’[en-tête](#the-session-header) d’une parente a un menu **Sessions
annexes** qui indique combien travaillent, attendent, sont terminées ou ont échoué, et ouvre
n’importe laquelle d’entre elles. L’en-tête d’une session annexe a un lien **⑂ Session annexe de …** qui ramène
à sa parente.

**Archiver et supprimer.** Archiver une parente demande si ses sessions
annexes partent aussi : **Tout archiver** ou **Cette session seulement**. Les sessions annexes qui
travaillent encore sont nommées, et celles qui sont archivées sont arrêtées. Ramener la parente
pose la même question sur les sessions annexes archivées avec elle. Supprimer une parente
ne supprime que la parente, sauf si vous cochez **Supprimer aussi ses sessions annexes** ;
les sessions annexes gardées deviennent des sessions à part entière. Chaque worktree est proposé
à la suppression comme d’habitude.

Dans le panneau Agent IA de l’IDE, la liste **Discussions** reste à plat : la seconde ligne
d’une session annexe indique quelle session l’a démarrée.

## Worktrees

Sur un projet dans un dépôt Git, une nouvelle session travaille par défaut dans **son propre
worktree Git** : une extraction séparée du dépôt, sur une nouvelle branche,
si bien que les modifications de l’agent restent à l’écart de votre copie de travail et des autres sessions.

Dans la boîte de dialogue Nouvelle session :

- **Worktree à part** est l’interrupteur. La première session d’un projet l’a activé ; ensuite,
  il démarre tel que l’a laissé la dernière session du projet.
- **Nom de la branche** suit le préfixe de branche, `agent/` sauf si vous le changez
  (**Paramètres → Agent IA → Sessions de l’ADE → Préfixe de branche du worktree d’une nouvelle
  session** ; n’importe quel préfixe de branche Git, ou aucun). Laissez-le vide et la
  branche est nommée d’après le premier prompt (`agent/fix-login`, puis
  `agent/fix-login-2` si celui-ci est pris) : ses premiers mots jusqu’à environ 30
  lettres, sans mot court comme « the » ou « in » à la fin, et sans
  les marqueurs `#word` du prompt lui-même. Un prompt sans lettres latines, en russe,
  en chinois ou en hindi par exemple, est nommé d’après la date et un code court
  (`agent/2026-12-11-a3f0`). La ligne sous la rangée indique le nom que recevra la branche
  avant que vous n’appuyiez sur **Commencer**. Un nom que vous saisissez et qu’une branche porte déjà
  est refusé.
- **Branche de base** (après **depuis**) est le point de départ de la branche : une liste des
  branches du projet, celle qu’il a extraite en premier, sous la forme « main (extraite) ».
  Gardez celle-ci pour partir de la branche que le projet aura extraite
  au démarrage de la session ; choisissez-en une autre, ou saisissez une branche ou un commit.

Le dossier du worktree est créé **à côté du dépôt**, nommé
`<repository>-agent-<name>`, au même endroit que les
[discussions dans un worktree](/docs/ai#chats-in-worktrees-of-their-own) de l’IDE. La session est
listée sous son projet, et sa ligne montre la branche. Le worktree est
approuvé quand le projet l’est.

Le worktree part du dernier commit. Si votre projet a des modifications non validées,
la première ligne de la session indique combien il lui en manque et où elles
restent.

Si le worktree ne peut pas être créé (la base n’est ni une branche ni un commit, le
dépôt n’a encore aucun commit, le nom est pris, ou Git échoue), la barre d’état
dit pourquoi, en rouge, et rien ne démarre tant que vous ne choisissez pas **Démarrer sans
worktree**, qui démarre la même session dans le dossier du projet.

Désactivez **Worktree à part** pour que l’agent travaille directement dans le dossier du projet.

Un nouveau préfixe de branche ne s’applique qu’aux nouveaux worktrees. Une session retrouve son propre
worktree et sa branche grâce à son enregistrement, si bien que ceux qu’elle a continuent de fonctionner
quel que soit le préfixe actuel.

### Où s’exécute une nouvelle session, dans la zone de saisie

Quand vous démarrez une session sans premier prompt (et sans nom de branche saisi),
l’endroit où elle s’exécute reste ouvert jusqu’à ce que vous en envoyiez un. Une puce de la rangée de puces de la zone de saisie, après **+**, indique **Dossier du projet**
ou **Nouveau worktree depuis main** ; son menu propose les deux, puis les branches du projet
d’où tirer le worktree, celle qui est extraite en premier. Elle démarre telle que l’a laissée
la boîte de dialogue Nouvelle session. Quand vous envoyez le premier prompt, un nouveau worktree est
alors créé et nommé d’après ce prompt ; la session s’y déplace et le prompt
part. Si le worktree ne peut pas être créé, le prompt revient dans la zone de saisie et
la barre d’état propose **Démarrer sans worktree**. Le choix est retenu
par projet, comme celui de la boîte de dialogue.

La puce ne s’affiche qu’avant le premier prompt, et seulement pour un projet dans un dépôt
Git ; ensuite, c’est [Transférer](#handing-off) qui déplace une session.
**Session : Où la session s’exécute…** (dans le menu Session, sous Branche) ouvre
le menu de la puce au clavier.

### Préparer un nouveau worktree

Un worktree tout neuf n’a que ce que Git suit : pas de `.env`, pas de `node_modules`, pas de
sortie de build. Un projet peut dire ce dont ses worktrees ont besoin dans un fichier qu’il versionne,
`.editora/worktree.json` dans le dossier du projet :

```json
{
  "setup": ["npm ci", "cp config.example.json config.json"],
  "teardown": "docker compose down",
  "windows": { "setup": "npm ci" },
  "copy": [".env*", "config/local.yml"],
  "ports": "3000-3099"
}
```

- **`setup`** s’exécute dans chaque nouveau worktree avant le premier tour de l’agent : une
  commande ou une liste, via votre shell (`bash`, ou `cmd` sous Windows). La première
  commande qui échoue y met fin.
- **`teardown`** s’exécute dans le worktree juste avant qu’Editora le supprime (quand vous
  archivez ou supprimez la session, ou nettoyez les worktrees). Il est arrêté au bout de deux
  minutes, et un échec ne conserve jamais le worktree.
- **`windows`** contient un `setup` ou un `teardown` utilisé à la place sous Windows.
- **`copy`** liste des globs de fichiers à copier de votre dossier de projet dans le nouveau
  worktree quand il ne les a pas : les fichiers que Git ignore, comme `.env`.
  `*` reste dans un dossier, `**` traverse les dossiers ; un glob qui nomme un dossier le copie
  en entier. Un fichier que le worktree possède n’est jamais écrasé, et les liens ne sont pas
  copiés.
- **`ports`** est une plage (ou un seul port). Chaque session y reçoit un port à elle,
  qu’aucune autre session ne détient et sur lequel rien n’écoute, sous la forme de la variable
  d’environnement `EDITORA_PORT` : l’agent et chaque commande qu’il exécute la voient, de même que
  la préparation, le démontage et ce que vous lancez depuis le panneau Exécuter de la session. Dites
  à votre serveur de développement d’écouter dessus (`npm run dev -- --port $EDITORA_PORT`) et
  deux sessions peuvent faire tourner l’app en même temps.

Pendant la préparation, la transcription de la session l’affiche comme une étape, sa sortie est
dans le [panneau Exécuter](#run) sous **En cours d’exécution** (avec **Journal** et **Arrêter**), et le
premier prompt attend. Quand elle est terminée, le prompt part. Si elle échoue, la
transcription le dit avec le code de sortie et l’endroit où se trouve sa sortie, et la session
démarre quand même. La préparation est arrêtée au bout de 30 minutes.

Ce sont des commandes venues du dépôt, exécutées avec vos droits : Editora n’utilise donc
rien du fichier tant que :

- **le projet n’est pas approuvé** ; s’il ne l’est pas, Editora demande d’abord, comme le ferait
  l’agent de la session ; et
- **vous n’avez pas approuvé ce fichier précis.** La première fois qu’un worktree du projet l’utilise,
  et de nouveau chaque fois que le fichier change, Editora montre les commandes, les globs et
  les ports et demande une fois. **Lancer la préparation** l’approuve ; **Annuler** n’exécute rien,
  et le nouveau worktree suivant demande de nouveau.

Le fichier est toujours lu depuis votre dossier de projet, jamais depuis le worktree, si bien
qu’un agent ne peut pas changer ce qui s’exécute. Retirer l’approbation d’un dossier oublie aussi son
approbation du fichier.

### Supprimer un worktree

Quand vous archivez ou supprimez une session qui a un worktree, Editora vérifie ce que contient le
worktree et pose la question. **Annuler** est toujours le choix par défaut.

- **Rien à perdre** (aucune modification non validée, aucun commit présent uniquement sur sa branche) :
  **Supprimer le worktree** supprime le dossier et sa branche.
- **Il contient du travail** : la question nomme le dossier et la branche et dit ce qui
  disparaîtrait — des modifications non validées, des commits qu’aucun dépôt distant n’a, ou les deux. **Effacer
  le worktree** supprime le dossier et, avec lui, les modifications non validées. Une
  branche qui a ses propres commits est toujours conservée.

Dans les deux cas, la question nomme aussi les fichiers ignorés du worktree (comme
`.env`), puisqu’ils partent avec le dossier.

Répondez non et le worktree reste. Annuler un archivage ramène la session, et
garde le worktree si vous annulez avant de répondre ; un worktree déjà supprimé à ce moment-là
le reste. Avant qu’il ne parte, Editora garde l’état du worktree, et rouvrir
la session recrée le worktree à partir de cet état. Si sa branche a avancé
entre-temps, le worktree revient là où il était, sur une HEAD détachée, et la
barre d’état propose d’extraire la branche.

Quand le dossier du projet n’est pas encore approuvé, la première session dans un worktree demande
une fois s’il faut approuver le projet et ses worktrees d’agent ; les worktrees créés
ensuite ne demandent rien.

### Nettoyer les worktrees

**Session → Worktrees → Nettoyer les worktrees…** (**Session : Nettoyer les
worktrees…** dans la palette de commandes) liste chaque worktree d’agent créé par Editora,
dans tous les projets : sa session (ou *aucune session*, quand la session a été supprimée),
l’état de la session, la branche, sa dernière modification, sa taille sur le disque, et
ce que sa suppression ferait perdre. La liste se remplit à mesure que chaque worktree est lu ; les
tailles viennent en dernier. La ligne sous la liste en fait le total.

- Les worktrees dont la session est archivée ou a disparu et qui n’ont rien à perdre sont
  cochés pour vous.
- Un worktree qui contient du travail (modifications non validées, commits qu’aucun dépôt distant n’a) n’est
  jamais coché pour vous, et sa dernière colonne indique ce qui serait perdu. Cochez-le
  vous-même et **Supprimer** demande encore une fois, en nommant chacun.
- Le worktree d’une session épinglée ou en cours, ou un worktree sur lequel une fenêtre IDE est ouverte, est
  listé mais ne peut pas être coché ; survolez sa ligne pour savoir pourquoi.

**Supprimer** traite les worktrees cochés un par un, chacun comme le fait l’archivage
pour un worktree : son état est d’abord gardé dans un instantané, et une branche qui a ses propres
commits est conservée. Une ligne sous la liste indique celui qui part. **Annuler**
pendant une suppression s’arrête après le worktree en cours. Espace coche la ligne
sélectionnée au clavier.

### L’en-tête de session

Une ligne au-dessus de la transcription indique où travaille la session :

- **Dans un worktree** : le projet, la branche de base → la branche du worktree, et
  **+N −M**, les lignes ajoutées et retirées par rapport à la base, modifications non validées
  comprises. Les nombres suivent les modifications de l’agent, un instant après qu’elles se sont stabilisées.
- **Dans le dossier du projet** : le projet et sa branche.

Cliquez sur la branche pour copier son nom ; la barre d’état le confirme. **Revoir** ouvre le
[mode revue](#review-mode) sur les modifications de la session. Le menu **Branche** contient
**Valider…**, les moyens de ramener le travail, **Ouvrir la PR…** (et **Corriger les checks** tant qu’un check de
sa pull request échoue), le transfert, et **Ouvrir le worktree dans l’IDE**, qui ouvre
ce dossier dans une fenêtre IDE. Sur une session dans le dossier du projet, il contient
**Valider…**, le transfert et **Ouvrir le projet dans l’IDE**. Quand la session a une pull
request, sa [bannière](#pr) se trouve juste
sous cette ligne.

Après un squash ou un cherry-pick, les nombres ne comptent que ce qui a changé depuis : le
travail combiné est déjà dans la base. Une commande qui ne peut pas agir pour l’instant est
grisée dans les menus et la palette, et son info-bulle dit pourquoi. Quand la ligne
est étroite, comme dans la vue partagée, la branche et le menu **Branche** restent ; le
reste fait de la place, et **Revoir** passe dans le menu.

#### Le parcours de livraison

Après l’état de la session, une session en worktree montre où en est sa branche sur
le chemin de la fusion : **En cours** · **Revoir** · **Validé** · **PR ouverte** ·
**Fusionnée**. Les étapes franchies sont teintées, l’étape actuelle est pleine,
celles qui restent à venir sont grises.

- **En cours** : l’agent travaille, ou n’a encore rien modifié.
- **Revoir** : des fichiers sont modifiés, et certains ne sont pas validés.
- **Validé** : chaque fichier modifié est validé sur la branche.
- **PR ouverte** : la pull request de la session est ouverte.
- **Fusionnée** : sa pull request a été fusionnée, ou vous avez fusionné la branche depuis
  l’en-tête.

Cliquez sur **Revoir** ou **Validé** pour ouvrir le mode revue, sur **PR ouverte** ou
**Fusionnée** pour ouvrir le [panneau PR](#pr). Quand la ligne est étroite, seule l’étape
actuelle reste. Une session dans le dossier du projet n’a pas de parcours.

Avant que vous validiez, une étape ambre **Hors de la tâche** peut s’afficher entre
**Revoir** et **Validé**, avec un nombre. Elle liste les fichiers que la session a
modifiés et qui semblent sans rapport avec ce qu’on lui a demandé, chacun avec la raison :

- **Liste des risques** : le chemin figure dans le `.github/risk-paths.txt` du projet, s’il
  en a un (ses en-têtes `[group]`, ses globs et ses lignes `!`).
- **Configuration CI, de build ou de publication** : les workflows, `pom.xml`, `build.gradle`,
  `package.json`, `Makefile`, un `Dockerfile` et autres fichiers du même genre.
- **Fichier de verrouillage** : `package-lock.json`, `yarn.lock`, `Cargo.lock`, `go.sum` et
  les verrous des autres gestionnaires de paquets.
- **Fichier généré** : les fichiers minifiés, les source maps, le code généré, et
  tout ce qui se trouve sous `node_modules/` ou sous un `dist/`, `build/` ou
  `target/` à la racine.
- **Mise en forme seulement** : la modification ne porte que sur des espaces, comme l’indentation,
  l’espacement ou les sauts de ligne.
- **Absent du plan** : le plan de la session nomme certains des fichiers modifiés,
  mais pas celui-ci.

Chaque fichier a **Annuler le fichier**, qui le remet tel que l’a la branche de base (avec
**Annuler** dans la barre d’état), et **Garder**, qui le masque pour cette session.
Un fichier créé par la session ne peut pas être annulé ici ; supprimez-le s’il n’a pas
sa place. L’étape ne fait qu’avertir : **Valider** fonctionne toujours.

À côté, une étape ambre **Laissés en plan** s’affiche quand
les modifications de la session ont ajouté des commentaires TODO, FIXME, XXX, HACK ou NOTE ou
des tests ignorés (`@Disabled`, `@Ignore`, `it.skip(`, `pytest.skip(`, `t.Skip(`
et autres). Elle lit les modifications de la branche depuis Git, validées ou non, si bien
qu’elle dit la même chose après un redémarrage d’Editora ; les lignes que la branche de base avait déjà ne
comptent pas. Cliquez dessus pour la liste : une ligne ouvre le panneau Diff sur **la branche**,
à cette modification, et **Demander à l’agent de les terminer ou de les retirer** met un prompt
avec la liste dans la zone de message, pour que vous le lisiez et l’envoyiez. Le prompt demande
à l’agent de garder un commentaire NOTE qui ne fait qu’expliquer quelque chose. Ce n’est qu’un
avertissement : vous pouvez toujours valider, et la question de **Valider…** indique le même
nombre. L’étape se masque quand il ne reste rien en plan. Un agent peut vérifier lui-même la même liste
avec l’option `added_by_session` de l’outil `todo_scan`.

#### Dossiers supplémentaires

Une session Claude Code CLI peut travailler dans d’autres dossiers que le sien : une bibliothèque
à côté de l’application, un dépôt de documentation. Ajoutez-les dans **Nouvelle session** (**Dossiers
supplémentaires → Ajouter…**) ou plus tard avec **Ajouter un dossier…** dans le menu **Branche** ou
**Session → Agent** (**Session : Ajouter un dossier…** dans la palette) ; **Retirer un
dossier…** en retire un. Chaque dossier est d’abord approuvé, avec la même question que pour le
dossier propre de la session. L’agent les reçoit en `--add-dir` à son démarrage : le
CLI ne peut pas en prendre un pendant qu’il tourne, si bien que l’agent d’une session inactive redémarre à
votre prochain prompt, et celui d’une session occupée après son tour. L’info-bulle du projet dans
l’en-tête les liste. Les autres agents n’ont aucun moyen de prendre des dossiers supplémentaires via ACP,
si bien que les commandes sont grisées pour eux, en le disant.

#### Outils et serveurs MCP

**Outils et serveurs MCP…** (le menu **Branche**, **Session → Agent**, ou
**Session : Outils et serveurs MCP…**) ouvre une fenêtre contextuelle sur l’en-tête : si
l’agent a les outils propres d’Editora, puis chaque serveur MCP que l’agent signale
avec son état : connecté, connexion en cours, échec (l’info-bulle dit pourquoi), connexion
requise, ou désactivé. Pour Claude Code, chacun a un interrupteur **Activé** ; le CLI retient
l’interrupteur pour ce dossier, si bien que les sessions suivantes ici démarrent aussi avec. Les autres agents
ne signalent pas leurs serveurs via ACP, et la fenêtre contextuelle le dit.

### Valider

**Valider…** (dans le menu **Branche**, le menu **Session** et la palette de
commandes) valide ce que la session a modifié, sur sa propre branche : dans son
worktree, ou dans le dossier du projet pour une session qui y travaille. Rien
n’est ramené dans la base et rien n’est jamais poussé.

La question liste les fichiers modifiés, chacun coché : décochez-en un pour le laisser
hors du commit. Le message de commit est prérempli pour vous : le titre de la session
comme première ligne, puis le début de la dernière réponse de l’agent. Modifiez-le
à votre guise ; en dessous, un compteur indique la longueur de la première ligne et passe en
avertissement au-delà de 72 caractères, là où Git et les forges la coupent. Si une fenêtre IDE
a des modifications non enregistrées dans des fichiers de ce dossier, la question le signale : le commit
prend ce qui est sur le disque. Si les modifications de la session ont ajouté des commentaires TODO, FIXME, XXX, HACK
ou NOTE ou des tests ignorés, la question dit combien, comme l’étape **Laissés en plan** du parcours
de livraison (dans le dossier du projet : ceux de ce que vous validez). Ce n’est qu’un
avertissement : **Valider** fonctionne toujours.

Valider exécute les hooks du dépôt, comme le fait un commit dans l’IDE. Si un
hook pre-commit échoue, rien n’est validé et une fenêtre montre ce qu’a dit
le hook. Valider ne modifie jamais un commit existant (amend) et ne saute jamais les hooks. La commande est grisée
pendant que l’agent travaille, et si un fichier a changé pendant que la question était affichée,
rien n’est validé : regardez à nouveau et relancez-la. Ensuite, le **+N −M** de l’en-tête
et le [panneau Diff](#diff) sont relus. Vous pouvez aussi valider depuis le
[mode revue](#review-mode), avec le message que vous y avez écrit.

### Mode revue

**Revoir** dans l’en-tête de session (ou **Session : Revoir les modifications**, **Revoir** dans le
résumé d’un tour, ou **Ouvrir la revue** dans le panneau Diff) étend toute la
revue sur le milieu de la fenêtre. Le panneau latéral se ferme pendant ce temps ; la
liste des sessions reste. Appuyez sur **Échap**, cliquez sur **Retour**, ou relancez Revoir pour revenir
à la transcription, avec le panneau latéral tel qu’il était.

![Le mode revue : les fichiers modifiés à gauche, le diff avec un commentaire sous sa ligne, et le résumé, le message de commit et Valider, Pousser et Ouvrir la PR à droite](/screenshots/docs/ade-review-mode.png "Le mode revue sur une session en worktree.")

- **En haut**, ce qu’il faut comparer : la branche, les modifications non validées, les
  modifications de l’agent pas encore gardées, ou un tour, comme dans le [panneau Diff](#diff). Un
  commit ouvert depuis le [panneau PR](#pr) montre ce que ce commit a modifié, nommé
  en haut. Il n’est là que pour la lecture : Garder, Annuler, Marquer comme relu et les commentaires
  ne sont pas proposés. Choisissez une portée en haut pour en sortir.
- **À gauche**, les fichiers modifiés, chacun avec `+` (nouveau), `−` (supprimé) ou
  `●` (modifié), son `+N −M` et une coche une fois relu. Tapez dans le filtre pour
  en trouver un ; cliquez sur l’un d’eux pour l’afficher dans le diff.
- **Au milieu**, le diff, avec les numéros de ligne. Garder, Annuler, Marquer comme relu
  et leurs touches sont ceux du panneau Diff. Pour commenter une ligne, double-cliquez dessus,
  ou appuyez sur `C` (ou **Commenter** sur un bloc) pour la première ligne modifiée du bloc ;
  écrivez le commentaire et appuyez sur **Commenter** (`Ctrl+Enter`, `⌘↩` sur macOS). C’est
  un commentaire de revue, comme dans l’IDE, et il s’affiche sous sa ligne.
- **À droite**, ce que l’agent dit avoir fait, puis :
  - **Envoyer N commentaires à l’agent** : chaque commentaire ouvert sur les fichiers de la
    session, en un seul prompt.
  - **Tout marquer comme relu** : chaque fichier listé.
  - **Message de validation** : rédigé pour vous à partir du titre de la session et de la
    dernière réponse de l’agent. Modifiez-le à votre guise ; **Rédiger à nouveau** le réécrit.
  - **Valider…**, **Pousser…** et **Ouvrir la PR…** : les mêmes que dans le menu **Branche**,
    chacun demandant d’abord. Ils sont grisés pendant que l’agent travaille, et Ouvrir
    la PR l’est dès que la session a une pull request ; la raison s’affiche en dessous.

### Récupérer le travail

Sur une session dans un worktree, le menu **Branche** (et les commandes **Session** du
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
la question le dit, et **Pousser la branche…** les nomme. Leur message de commit est
un champ de la question, prérempli avec le titre de la session : modifiez-le là.
Le commit d’un squash part du même message (avec un commit de fusion et
rien de non validé, le champ attend que vous choisissiez le squash). Aucune de ces commandes ne s’exécute
pendant le tour de l’agent, et si le worktree change pendant que la question est
affichée, rien n’est appliqué : regardez à nouveau et relancez-la.

Rien n’est jamais laissé à moitié fusionné. Si la fusion ou un commit entrait en conflit, ou
si le dossier où la base est extraite a des modifications non validées dans les mêmes
fichiers, Editora dit pourquoi et ne change rien : fusionnez d’abord la base dans la branche
(ou demandez-le à l’agent), ou validez ces modifications là-bas.

Après une fusion, l’en-tête indique **Fusionnée dans** la base, et la barre d’état
propose **Archiver et supprimer le worktree…**.

### Transférer

Une session peut passer du dossier du projet à un worktree, dans les deux sens, et y
continuer la même conversation :

- **Transférer vers un worktree…**, sur une session dans le dossier du projet, crée un
  worktree et emporte avec lui les modifications non validées du projet. Le dossier du projet
  est laissé propre.
- **Transférer vers le dossier du projet…**, sur une session dans un worktree, ramène les
  commits et les modifications du worktree dans le dossier du projet sous forme de modifications non validées,
  pour que vous les relisiez et les validiez. Le dossier du projet doit être propre, et
  les modifications ne doivent pas entrer en conflit avec lui ; sinon rien ne bouge et la
  barre d’état dit pourquoi. Le worktree reste jusqu’à ce que vous le supprimiez.

Une session ne se déplace qu’entre deux tours, et seulement si aucune fenêtre IDE n’a de fichiers non enregistrés
dans le dossier qu’elle quitte. Une session avec un autre agent que l’Agent Editora ne peut
se déplacer qu’avant son premier prompt : ces agents gardent leur session dans le dossier
où ils ont démarré.

## La zone de saisie

La zone de prompt sous la transcription est une seule carte arrondie. On y trouve, de haut en bas :
ce que vous avez joint, sous forme de puces ; le champ (« Demandez à l’agent, ou tapez @ pour un
fichier… ») ; puis une rangée de puces :

- **+** ouvre un petit menu : **Joindre des fichiers…**, **Joindre une image…** et
  **Mentionner un fichier** (qui tape `@` pour vous).
- Avant le premier prompt, l’endroit où s’exécute la session (voir
  [Où s’exécute une nouvelle session, dans la zone de saisie](#where-a-new-session-runs-in-the-composer)).
- L’agent de la session. Une session garde son agent ; démarrez une nouvelle session pour
  en utiliser un autre.
- Le modèle et le mode, chacun un menu (voir
  [Mode et modèle](#mode-and-model)), et l’effort quand l’agent propose des
  niveaux (**Effort : Élevé**).

À droite de la rangée se trouvent l’anneau de contexte (voir
[Contexte et consommation](#context-and-usage)) et un bouton rond :

| Le bouton | Quand | Effet |
| --- | --- | --- |
| ↑ **Envoyer** | aucun tour ne s’exécute | Envoie le prompt (Enter) |
| ■ **Arrêter** | un tour s’exécute et le champ est vide | Arrête le tour (Esc) ; les prompts en file attendent |
| **Mettre en file** (↑ avec une petite pile) | un tour s’exécute et vous avez tapé quelque chose | Met le prompt en file (Enter) ; dans une session Claude Code réglée pour envoyer pendant le tour, c’est **Envoyer**, qui envoie dans le tour |

Survolez le champ pour voir ses touches :

| Touche | Effet |
| --- | --- |
| Enter | Envoyer le prompt (**Envoyer**) ; pendant un tour, le mettre en file (ou, dans une session Claude Code, l’envoyer dans le tour : voir [La file d’attente](#the-queue)) |
| Shift+Enter | Une nouvelle ligne |
| Esc | Arrêter le tour en cours (**Arrêter**) ; les prompts en file attendent |
| `@` | Mentionner un fichier, un symbole ou les modifications Git |
| `/` | Les commandes propres à Editora, puis celles de l’agent |
| ↑ / ↓ | Vos prompts précédents dans cette session (dans un champ vide) |

`Ctrl+Shift+J` (**Session → Aller au message**) place le focus dans la zone de saisie depuis
n’importe où dans la fenêtre. Quand la session tourne dans une fenêtre IDE, la zone de saisie l’indique,
et ce que vous envoyez va à l’agent de cette fenêtre.

La zone de prompt grandit avec ce que vous écrivez, jusqu’à environ 40 % de la colonne ; un
prompt plus long défile à l’intérieur.

Quand la rangée de puces est courte, par exemple avec un panneau latéral ouvert ou dans un
côté de la vue partagée, la puce de l’agent est masquée ; la ligne de la session dans la barre latérale
nomme toujours son agent. **+**, les puces de modèle et de mode et le bouton rond
restent entiers.

### Mentions, pièces jointes et commandes

Comme dans le panneau d’agent de l’IDE :

- Tapez `@` pour mentionner l’un des fichiers ou symboles du dossier de la session, ou ses
  modifications Git ; l’agent reçoit ce que vous mentionnez avec le prompt. Le premier `@` dans un
  dossier le lit, si bien qu’un grand dossier prend un moment ; pendant ce temps, la liste indique
  **Recherche des fichiers dans** le dossier. Une session sans dossier n’a rien à
  mentionner : la liste le dit, et vous joignez des fichiers à la place.
- Choisissez **+ → Joindre des fichiers…** ou **+ → Joindre une image…**, collez des fichiers ou une
  image (une capture d’écran), ou déposez des fichiers ou une image depuis un navigateur web sur le
  champ pour les joindre. Une image s’affiche en vignette au-dessus du champ (cliquez dessus pour la
  voir en entier), tout autre fichier comme une puce ; × ou Backspace dans un champ vide retire
  le dernier. Le prompt dans la transcription indique ce qui l’accompagnait, et affiche une
  image jointe en vignette.
- Tapez `/` pour les commandes propres à Editora d’abord : `/new` (une nouvelle session), `/side`
  (une session annexe depuis celle-ci), `/model`, `/mode`, `/review` et `/undo`
  (les modifications du dernier tour), `/rewind` (jusqu’à un prompt antérieur) et `/copy` (la
  dernière réponse). Les commandes propres à l’agent suivent (le `/compact` de Claude Code,
  par exemple). Tant que l’agent n’a pas démarré et ne les a pas proposées, la dernière ligne de la liste
  le signale.
- ↑ dans un champ vide rappelle vos prompts précédents dans cette session.

### La file d’attente

Tapez pendant que l’agent travaille et le bouton rond devient **Mettre en file** : appuyez dessus
ou sur Enter et le prompt attend dans une file au-dessus de la carte, une ligne compacte chacun
(le prompt coupé à une ligne ; survolez-le pour le voir en entier). Il part à la fin du
tour, un à la fois, dans l’ordre. Chaque prompt en file a
**Envoyer maintenant** (arrêter le tour et envoyer celui-ci d’abord), **Modifier** (le remettre dans le
champ) et **Retirer**.

**Envoyer pendant le tour.** Dans une session Claude Code, un prompt en file a aussi
**Envoyer pendant le tour** pendant qu’un tour s’exécute. Le prompt va aussitôt à l’agent,
sans l’arrêter : l’agent le prend à sa prochaine étape (après l’outil qu’il
exécute, par exemple) et le tour continue avec. La transcription l’affiche comme votre
prompt, marqué **Envoyé pendant le tour**, et la réponse de l’agent le suit. Ce que
vous avez joint ou mentionné l’accompagne, comme pour tout prompt. Si le tour se termine
avant que l’agent ne le prenne, le prompt revient en tête de file et est
envoyé comme tour suivant. Un prompt envoyé pendant un tour fait partie de ce tour : rembobinez
jusqu’au prompt propre au tour pour le reprendre. Au clavier, **Session : Envoyer le premier
prompt en file pendant le tour** dans la palette de commandes fait de même pour le
premier prompt en file.

Pour qu’Enter fasse cela pour chaque prompt que vous envoyez pendant un tour, réglez
**Paramètres → Agent IA → Sessions de l’ADE → Pendant un tour, Entrée** sur **L'envoie pendant le
tour** (par défaut : **Met le prompt en file**). Les autres agents n’ont aucun moyen de prendre
un prompt pendant un tour : leurs prompts en file n’ont pas **Envoyer pendant le tour**,
l’info-bulle d’**Envoyer maintenant** explique pourquoi, et Enter met toujours en file.

**Arrêter** (le bouton rond avec le champ vide, ou Esc) met la file en pause : le tour se termine, les prompts en file restent,
et **File en pause** s’affiche au-dessus d’eux ; rien n’est envoyé. Un tour qui échoue met aussi
la file en pause, puisque ce que vous avez mis en file peut en dépendre. Pour continuer, appuyez sur **Envoyer
maintenant** sur un prompt, qui l’envoie puis envoie le reste, ou envoyez un nouveau prompt depuis
le champ, qui part en premier, la file suivant. **Modifier** et **Retirer** fonctionnent
pendant la pause.

Si l’agent s’est arrêté, la file vous attend : **Envoyer maintenant** remet le prompt
dans le champ et redémarre l’agent, et Enter l’envoie.

La file est gardée avec la session. Fermez l’ADE (ou Editora) avec des prompts
en file et ils sont de retour quand vous rouvrez la session, en pause sous
**File en pause** : rien ne part de lui-même après un redémarrage. Les prompts que vous avez envoyés
sont gardés aussi, si bien que **Up** dans un champ vide les rappelle toujours.

### Compaction et Décisions

Quand le contexte de l’agent se remplit, l’agent le *compacte* : il résume la
conversation jusque-là et repart du résumé. La transcription montre où
cela s’est produit avec un séparateur : **Contexte compacté** (ou **Contexte compacté
avec /compact** quand vous l’avez demandé), avec le nombre de tokens que le contexte contenait
avant, et quand. Claude Code et l’Agent Editora le signalent tous les deux.

Un résumé peut perdre ce que vous avez décidé. La session garde donc sa propre courte
liste de **Décisions** :

- les réponses que vous avez données aux questions de l’agent,
- les plans que vous avez approuvés ou renvoyés,
- les outils que vous avez autorisés pour de bon (**Toujours autoriser**) ou refusés,
- et ceux de vos propres messages que vous épinglez : survolez l’un de vos prompts et appuyez
  sur le bouton d’épingle dans la rangée en dessous (ou faites un clic droit dessus et choisissez
  **Épingler dans les Décisions**).

Après une compaction, le prochain prompt que vous envoyez porte la liste à l’agent
une fois, avant vos mots, et une ligne sous votre prompt le signale. Le prompt
suivant part seul. La liste garde ses décisions les plus récentes dans la limite de 2 000
caractères ; un long message est coupé quand il est épinglé. Elle est gardée avec la session,
si bien qu’elle survit aussi à la fermeture de l’ADE.

Le panneau [Plan](#plan) affiche la liste sous le plan, avec ce qu’était chaque
décision ; **×** en retire une.

### Contexte et consommation

À côté du bouton rond, un petit anneau se remplit à mesure que la session utilise la fenêtre de
contexte de l’agent, en ambre à partir de 80 % et en rouge à partir de 95 % ; son info-bulle indique la part,
les jetons et ce qu’a coûté la session, quand l’agent le communique.

Cliquez sur l’anneau, ou lancez **Session : Afficher l’utilisation du contexte** (Session → Agent), pour
voir ce qui remplit la fenêtre. Avec Claude Code, vous obtenez une barre et une ligne par partie,
comme les liste sa commande `/context` : le prompt système, les outils système, les outils
MCP, les fichiers mémoire, les skills, les messages, la réserve gardée libre pour la compaction
et l’espace libre, chacun avec ses jetons et sa part. Une nouvelle session les affiche
avant votre premier prompt, et ils sont relus après chaque tour. Les autres
agents ne donnent que le total. Appuyez sur Esc ou cliquez ailleurs pour fermer.

### Limites d’utilisation de Claude

Avec Claude Code, le pied de la barre latérale montre quelle part de votre forfait Claude
est utilisée, comme le fait Claude Code Desktop : la **limite de 5 heures** (*5 h*) et la
**limite hebdomadaire** (*Semaine*), chacune en pourcentage. Ce sont les limites de Claude, pas les
sessions de l’ADE. Cliquez dessus, ou appuyez sur Enter dessus, pour une ligne par limite avec sa
barre et le moment de sa réinitialisation, l’heure à laquelle les chiffres ont été lus, et si l’utilisation
supplémentaire est activée.

Au-delà d’un seuil d’alerte, les chiffres passent en ambre et, dans une session Claude Code,
une ligne au-dessus de la zone de saisie indique quelle part de quelle limite est utilisée et quand elle se
réinitialise (« Forfait Claude : 91 % de la limite hebdomadaire utilisés ») ; à la limite, ils passent en
rouge et la ligne indique que la limite est atteinte (« Forfait Claude : limite de 5 heures
atteinte »). Les sessions des autres agents n’affichent pas cette ligne : les limites sont celles de Claude.

Les chiffres arrivent avec les propres réponses de Claude Code, si bien qu’Editora ne demande rien de plus
à votre compte pour les obtenir. Ils s’affichent dès qu’une session Claude Code ou une action IA a
répondu depuis le démarrage d’Editora, et les autres agents n’y ajoutent rien.

### Mode et modèle

Dans la rangée de puces de la zone de saisie, deux puces montrent le **modèle** et le **mode** de la session. Le mode
dit jusqu’où l’agent peut aller sans demander : pour Claude Code, **Demander** demande
avant chaque modification et chaque commande, **Modifier** modifie les fichiers sans demander,
**Plan** ne fait que regarder et planifier, et **Auto** décide lui-même de chaque autorisation.
D’autres agents listent leurs propres modes et modèles. Cliquez sur une puce, ou atteignez-la avec Tab et
appuyez sur Espace, pour en choisir un autre ; la puce suit quand l’agent change de
lui-même (après que vous avez approuvé un plan, par exemple).

- **Choisir le mode…** (`Ctrl+Alt+.`, `⌥⌘.` sur Mac) et **Choisir le modèle…** ouvrent les
  mêmes choix dans un sélecteur ; **Mode suivant** (`Ctrl+Alt+Shift+M`, `⌥⇧⌘M`) passe au
  mode suivant, comme Shift+Tab dans Claude Code. Ils sont dans **Session →
  Agent**. Shift+Tab lui-même ramène toujours le focus en arrière.
- Un mode qui saute les demandes d’autorisation (Auto, bypass) s’affiche en ambre avec ⚠ :
  l’agent agit sans vous demander.
- Quand l’agent propose un niveau de réflexion, une troisième puce, **effort** (elle affiche
  **Effort : Élevé**, par exemple), le choisit.
  Pour Claude Code, elle liste les niveaux que prend en charge le modèle de la session (**Faible**,
  **Moyen**, **Élevé**, **Très élevé**, **Maximal**), après **Par défaut**, le niveau propre de Claude
  Code pour ce modèle. Un choix prend effet à partir de la prochaine requête de l’agent, et la session
  le garde : quand vous la rouvrez, Claude Code démarre au
  même niveau.
- Un mode ou un modèle que l’agent utilise sans le lister est affiché comme celui de l’agent.
- Chaque session garde son propre mode et son propre modèle, des deux côtés de la vue partagée,
  et après que vous avez quitté et relancé Editora.
- Une session dont l’agent est au repos ([inactive](#idle-sessions)) propose toujours ce que
  son agent proposait en dernier ; votre choix s’applique quand l’agent revient, avant que
  votre prochain prompt lui parvienne.
- Quand il n’y a rien à choisir (l’agent ne propose aucun mode, ou il n’a pas encore tourné
  et Editora n’en sait rien), la puce est grisée et son info-bulle dit
  pourquoi.

Dans la transcription, Page Up et Page Down font défiler, et `Ctrl+Home` et
`Ctrl+End` (`⌘` sur Mac) vont au début et à la fin. Remonter empêche la
transcription de suivre le nouveau texte ; revenir à la fin, ou envoyer un prompt,
la fait suivre de nouveau. Pendant que vous lisez plus haut et que d’autres éléments arrivent, **↓ Plus récent**
s’affiche en bas à droite ; il passe en ambre, **↓ Vous attend**, quand une
autorisation ou un plan vous attend, et la vue reste là où vous lisez.
Cliquez dessus, ou appuyez sur Enter dessus, pour aller à la fin. Une très longue session garde ses
tours les plus récents à l’écran ; sa première ligne indique alors que les précédents ne sont pas affichés,
et **Rechercher dans les sessions** les retrouve dans le journal.

#### Tours

Chaque tour d’une session se lit en quatre parties, dans une colonne à peu près aussi large qu’une
page :

1. **Votre prompt**, sous forme de bulle à droite.
2. **Ce qu’a fait l’agent**, en une ligne. Pendant le tour, la ligne sous
   la transcription indique ce que fait l’agent en ce moment, depuis combien de temps le tour tourne
   et combien d’étapes il a faites (*Modification de README.md · 0:07 · 3 étapes*), ou
   *Vous attend* pendant qu’une autorisation ou un plan attend votre réponse. Une fois
   le tour terminé, la ligne indique ce qu’il a fait, par exemple *A travaillé 41 s · a lu 3
   fichiers · a lancé `mvn test` · a modifié 1 fichier*. Cliquez sur la ligne, ou atteignez-la avec Tab et
   appuyez sur Enter ou Espace, pour voir en dessous les appels d’outils, les réflexions et les sous-agents
   de l’agent ; recommencez pour les replier.
3. **La réponse de l’agent.**
4. **Un pied** : une puce pour chaque fichier que le tour a modifié, avec les lignes ajoutées
   et retirées, puis **Examiner**, **Annuler**, si la modification a été vérifiée (voir
   [Vérifié ou non vérifié](#checked-or-not-verified)), la durée du tour, et un bouton
   de copie pour la réponse. Cliquez sur une puce pour voir la modification de ce fichier pendant ce tour
   dans le panneau [Diff](#diff).

Quand l’une des étapes de l’agent a échoué, la ligne affiche ✗ et le signale, et les
étapes restent ouvertes sur celle qui a échoué. Pour voir les étapes de chaque tour ouvertes, pendant
qu’il tourne et après, activez **Toujours déplier le travail de l’agent** dans **Paramètres →
Agent IA → Sessions de l’ADE**. **Vue de la transcription Chaque étape** les montre aussi toutes
ouvertes.

Un long prompt (au-delà de 15 lignes ou de 2 000 caractères) montre ses premières lignes, avec
**Afficher tout le prompt** en dessous, et **Replier le prompt** le replie de nouveau.

Le lien d’un fichier dans la transcription (dans la carte d’un outil ou dans une réponse) affiche ce fichier
dans le panneau [Diff](#diff) quand l’agent l’a modifié et que vous ne l’avez pas encore
relu ; tout autre fichier s’ouvre dans une fenêtre IDE. Shift+clic, ou Shift+Enter,
l’ouvre toujours dans une fenêtre IDE. Un tour qui a modifié beaucoup de fichiers montre les
huit premières puces dans son pied, puis **+N de plus**, qui montre le reste.

Le code dans la transcription prend les couleurs syntaxiques de votre thème d’éditeur : les lignes qu’affiche une
carte Write ou Edit (dans le langage du fichier, lignes retirées comprises, chacune toujours
marquée `+` ou `-`), un bloc de code dans une réponse (selon son étiquette de langage ; un bloc sans
étiquette seulement quand c’est clairement du JSON, du XML ou du HTML), et la sortie d’un outil quand c’est
du JSON, du XML ou du HTML. Tout le reste reste en texte simple, tout comme un très long bloc
tant qu’il n’est pas complet.

Pointez un prompt ou une réponse (ou atteignez-le avec Tab) pour afficher la ligne en dessous : quand il
a été envoyé (pointez l’heure pour la date complète), **Copier**, et sur un prompt
**Copier dans la zone de saisie** (place son texte dans la zone de saisie, après ce que vous avez
écrit) et **↶** (voir [Rembobiner jusqu’à un prompt](#rewinding-to-a-prompt)). Une
session rouverte garde ses heures ; une session que son agent a rejouée les affiche pour
les prompts qu’elle peut faire correspondre.

Pendant un tour, la liste de tâches actuelle de l’agent est épinglée au-dessus de la transcription
(*Tâches · 2 sur 4*), et elle se replie sur une ligne à la fin du tour.

Quand l’agent a un plan à vous faire approuver, la transcription le montre sur une seule
**carte de plan** : le plan lui-même (les 20 premières lignes, coupées à la fin d’un paragraphe, d’un
élément de liste ou d’un bloc de code, avec **Afficher tout le plan** pour un plan plus long
et **Replier le plan** pour le replier de nouveau), puis **Mettre en œuvre**, **Approuver seulement**, **Refuser**
et **Ouvrir le plan**. Un agent qui demande avec ses propres mots, comme le fait Claude Code,
a ces réponses sous **Plus**. Un plan écrit en mode plan est la réponse
juste au-dessus de la carte. Une fois que vous avez répondu, les boutons disparaissent et la carte dit ce
qu’il est advenu du plan (*l’agent le met en œuvre*, *votre prochain prompt lance le
travail*, *Plan refusé*) ; le plan reste là pour être relu. Le plan attend que vous
y répondiez, même pendant que vous regardez une autre session, et l’agent n’est pas arrêté
entre-temps. Choisir un autre mode dans la zone de saisie compte aussi comme une réponse. Chaque tour qui a modifié des fichiers se termine par un résumé : **Tout
garder** marque chaque fichier comme relu, **Examiner** ouvre le panneau [Diff](#diff) sur
ce tour, **Annuler** remet les fichiers du tour (après confirmation, en nommant les tours
suivants qui ont modifié les mêmes fichiers : un fichier ouvert reçoit une seule modification annulable, un
fichier fermé est écrit sur le disque après une copie gardée dans l’historique local), et
**Tout enregistrer** enregistre les fichiers qu’une fenêtre IDE
a ouverts avec des modifications non enregistrées.

#### Vérifié ou non vérifié

Un tour qui a modifié du code dit dans son pied si l’agent a vérifié la
modification après sa dernière édition :

- **✓ Vérifié** : un build, des tests, des diagnostics ou une vérification dans le navigateur ont tourné après la
  dernière édition et ont réussi.
- **✗ Vérifications échouées** : la dernière de ces vérifications a échoué.
- **○ Non vérifié** : le code a changé et aucune vérification n’a tourné ensuite.

Un tour qui n’a rien modifié, ou seulement de la documentation (Markdown, texte, un README),
n’affiche pas de puce. Editora lit les propres appels d’outils du tour : des commandes comme
`mvn test`, `npm test`, `pytest`, `go test`, `cargo test`, `gradle test` ou
`make test`, et les outils **test_results**, **get_diagnostics** et de navigateur d’Editora.
Pointez la puce pour voir sur quelle vérification elle repose.

Quand la réponse de l’agent dit que le travail est fait (*les tests passent*, *corrigé*, *terminé*)
mais que la puce indique **Vérifications échouées** ou **Non vérifié**, la puce prend la
couleur d’accent et le bilan propose **Demander à l’agent de vérifier**. Cela met un
message dans la zone de saisie qui demande à l’agent de lancer ses vérifications, ou de regarder
celle qui a échoué. Rien n’est envoyé tant que vous ne l’envoyez pas, et rien n’en dépend :
la puce ne fait que vous informer. La commande **Session : Demander à l’agent de vérifier** de
la palette de commandes fait de même.

### Rembobiner jusqu’à un prompt

Pointez l’un de vos prompts dans la transcription et appuyez sur le bouton **↶** de la
ligne en dessous, ou faites un clic droit dessus et choisissez **Rembobiner jusqu’ici…**, pour annuler ce que l’agent a fait à partir de
ce prompt. Au clavier, appuyez sur la touche Menu ou sur Shift+F10 dans la
transcription : cela ouvre ce menu pour le prompt le plus récent à l’écran, ou pour la carte
atteinte avec `Alt+↑` et `Alt+↓`. **Session → Plan et tour → Rembobiner…** fait de même pour n’importe quel
prompt : il liste les prompts que vous pouvez encore rembobiner, du plus récent au plus ancien, pour que vous en
choisissiez un.

- Les fichiers que le tour de ce prompt et chaque tour suivant ont modifiés reviennent à
  leur état d’avant ce tour. Les fichiers que l’agent n’a pas modifiés ne sont pas touchés.
- Une question liste d’abord chaque fichier, nommé depuis le dossier de la session, et ce qu’il
  en advient. Rien ne change tant que vous ne choisissez pas **Rembobiner et modifier**.
- Un fichier que vous avez modifié après que l’agent l’a laissé revient à sa copie de l’historique local
  d’avant ce tour, et la question indique que vos modifications depuis sont
  remplacées. Un fichier que l’agent a créé vous est laissé à supprimer.
- Un fichier ouvert est remis en une seule modification que vous pouvez annuler. Un fichier fermé reçoit d’abord une
  copie dans l’historique local.
- Dans un dépôt Git, Editora prend aussi un instantané des fichiers de la session au
  début de chaque tour. Un fichier que l’agent a modifié sans qu’Editora le voie (avec une
  commande shell comme `sed -i` ou `npm install`, ou un agent qui écrit les fichiers
  lui-même) revient à cet instantané, et un fichier qu’il a créé pendant ces tours est
  supprimé. Les fichiers ignorés (ceux du `.gitignore`) ne sont pas dans les instantanés et
  restent tels quels. Les instantanés ne touchent jamais votre branche, vos modifications
  indexées ni votre remise, et ils sont supprimés quand vous archivez ou supprimez la
  session.
- Les prompts rembobinés sont marqués **↶ Rembobiné**, et le premier revient
  dans la zone de saisie, pour que vous puissiez le modifier et le renvoyer.
- Si certains fichiers n’ont pas pu être remis (un fichier dans lequel vous avez tapé entre-temps), la
  transcription dit lesquels, et les prompts ne sont pas marqués : relancez **Rembobiner
  jusqu’ici…** pour le reste.

**Dans une session Claude Code**, la question propose deux réponses :

- **Fichiers et conversation** (par défaut) remet les fichiers et fait aussi revenir
  l’agent en arrière : il oublie ces tours, comme s’ils n’avaient pas eu lieu. La
  transcription indique **La conversation de l'agent a été rembobinée aussi**. Une session dont
  l’agent a été libéré pendant son inactivité est rembobinée à sa reprise.
- **Fichiers seulement** remet les fichiers et laisse l’agent se souvenir des tours,
  comme avec les autres agents.

**Avec les autres agents** (et avec **Fichiers seulement**), l’agent n’oublie pas ces
tours : ces agents n’ont aucun moyen de les reprendre. Votre prochain prompt lui dit
quels fichiers ont été remis, et cette note s’affiche sous le prompt. Pendant un tour, **↶** est grisé et son info-bulle dit pourquoi : arrêtez
d’abord le tour, ou laissez-le se terminer. Un prompt exécuté avant que la session ne soit ouverte dans
cette fenêtre (un prompt que son journal ou son agent réaffiche) n’a pas de **↶** : Editora n’a
aucune trace de ce qu’il a modifié.

### Modifier un prompt et le relancer

**Modifier et relancer…** sur la ligne d’un prompt (ou dans son menu contextuel) fait un rembobinage
et un nouveau prompt en une seule étape. La carte du prompt devient un éditeur qui contient
son texte. Modifiez-le et appuyez sur **Enter** (**Shift+Enter** ajoute une ligne,
**Esc** remet la carte). Rien n’est rembobiné tant que vous n’appuyez pas sur Enter.

- Les fichiers reviennent comme **Rembobiner jusqu’ici…** les remet. Quand un fichier
  changerait, la même liste de fichiers s’affiche d’abord ; quand aucun ne changerait, aucune
  question n’est posée.
- Dans une session Claude Code, la conversation de l’agent revient aussi en arrière : il n’y a pas
  de choix à faire, puisque relancer un prompt signifie que son tour n’a jamais eu lieu. Avec
  les autres agents, le prompt modifié porte la note qui dit ce qui a été
  remis, et la ligne sous l’éditeur le signale.
- Si les fichiers ne peuvent pas revenir, ou si vous répondez non, votre texte modifié attend dans
  la zone de saisie, non envoyé.

### Bifurquer une session depuis un tour

**Bifurquer d’ici** sur la ligne d’un prompt (ou **Bifurquer d’ici** dans son menu
contextuel) démarre une nouvelle session telle qu’était celle-ci à la fin de ce tour. C’est proposé
une fois le tour terminé.

- Dans un dépôt Git, la nouvelle session reçoit son propre worktree, tiré de la
  branche sur laquelle travaille cette session. Ses fichiers sont remis tels qu’ils étaient à la fin de
  ce tour (depuis l’instantané du tour), affichés comme des modifications non validées. Les modifications
  faites depuis, ici ou par des tours suivants, ne sont pas dans la bifurcation. Sans instantané de
  ce tour, le worktree a le dernier commit de sa branche, et la transcription le
  signale. Hors d’un dépôt Git, la bifurcation travaille dans le même dossier.
- Dans une session Claude Code, l’agent de la nouvelle session démarre avec la
  conversation de cette session jusqu’à la fin de ce tour, comme la sienne. Les autres agents ne peuvent pas
  copier une conversation : les prompts et réponses précédents (leurs 6 000 derniers
  caractères) accompagnent votre premier prompt sous forme de note, et la transcription le signale.
- La bifurcation attend votre premier prompt, avec le même agent, le même modèle et le même mode.

### Les boutons du bilan

Quand un tour se termine, son pied clôt la transcription. Au-dessus du pied du dernier
tour, un bilan dit ce que le pied ne dit pas : que le tour a échoué, combien de
ses tâches sont terminées, et comment vous avez répondu à son plan. Le prompt suivant retire le
bilan ; chaque tour garde son pied.

Chaque bouton de la carte de plan et du pied est aussi une commande de la
palette de commandes et du menu **Session** : **Mettre le plan en œuvre**, **Approuver le
plan seulement**, **Refuser le plan…**, **Ouvrir le plan**, **Examiner le dernier
tour**, **Annuler le dernier tour…** et **Réessayer le tour échoué**. La palette a aussi
**Lancer l’action 1 du bilan** et **Lancer l’action 2 du bilan**, le premier
et le second bouton du bilan (**Examiner** et **Annuler** du dernier tour quand l’agent
n’en propose aucun à lui). **Mettre le
plan en œuvre** (`Ctrl+Alt+Shift+I`) et **Refuser le plan…** (`Ctrl+Alt+Shift+X`) ont des
touches ; les autres n’en ont pas à elles, et vous pouvez leur en attribuer dans vos
[raccourcis clavier](/docs/keymaps). Tant qu’une
carte n’est pas affichée, ses commandes sont grisées et disent pourquoi.

Un agent peut aussi proposer à la place une question et jusqu’à deux boutons à lui. Il
le fait en terminant sa réponse par un commentaire que la transcription n’affiche pas :

```text
<!-- editora:ask {"question": "Run the tests now?", "buttons": [
  {"label": "Yes, run them", "reply": "Yes, run the tests."},
  {"label": "Open Diff", "command": "tool.adeDiff"}]} -->
```

Pointez un bouton pour voir ce qu’il envoie ou ouvre. Un bouton **reply** dont le
texte est son libellé l’envoie comme votre prochain prompt. Un bouton dont le texte en dit plus que
son libellé place plutôt le texte dans la zone de saisie, pour que vous le lisiez et appuyiez sur
Enter. Un bouton **command** affiche l’un des panneaux latéraux : Diff
(`tool.adeDiff`), PR (`tool.adePr`), Exécuter (`tool.adeRunTest`), Plan, Terminal,
Fichiers ou Problèmes. Ou bien il ouvre l’un de ceux-ci, exactement comme le fait son entrée de menu :

| Commande | Bouton | Ce qu’il ouvre |
| --- | --- | --- |
| `ade.commit` | Valider… | La question [Valider](#committing) |
| `ade.openPr` | Ouvrir la PR… | La question [Ouvrir la PR](#pr) |
| `ade.session.merge` | Fusionner dans la base… | La question [Fusionner dans la base](#taking-the-work-back) |
| `ade.pr.fixChecks` | Corriger les checks | Un prompt sur les checks en échec, dans la zone de saisie, non envoyé |
| `ade.archiveSession` | Archiver la session | Archiver, avec Annuler dans la barre d’état |
| `ade.newSideSession` | Nouvelle session annexe… | La boîte de dialogue [Nouvelle session annexe](#side-sessions) |

Chacun d’eux vous demande avant que quoi que ce soit ne change, et le bouton affiche
le nom qu’Editora lui donne, quel que soit celui que l’agent a utilisé. Un bouton qui ne peut pas agir
pour l’instant (l’agent travaille encore, la session n’a pas de pull request ou pas de
worktree) est grisé, et le pointer dit pourquoi. Par exemple, un agent qui
a terminé un correctif pourrait finir par :

```text
<!-- editora:ask {"question": "Commit the fix?", "buttons": [
  {"label": "Commit", "command": "ade.commit"},
  {"label": "Open Diff", "command": "tool.adeDiff"}]} -->
```

La zone affiche toute autre commande comme du texte simple et ne l’exécute jamais : Pousser,
Cherry-pick et Supprimer ne sont jamais des boutons. Les agents de l’ADE qui utilisent
les outils d’Editora sont informés de ces boutons. Pour les autres agents, demandez-les
dans le `AGENTS.md` ou le `CLAUDE.md` du projet.

## Sous-agents

Certains agents confient des parties d’une tâche à des sous-agents (l’outil `Agent` de Claude Code, par
exemple), un ou plusieurs à la fois, parfois en arrière-plan. Chacun est une
carte dans la transcription, là où l’agent l’a démarré, repliée :

- Son en-tête indique **Agent**, le nom du sous-agent et ce qu’il fait (omis quand
  le nom commence déjà par cela), combien d’étapes il a faites et combien de temps il a
  travaillé. Le temps passé à attendre votre réponse n’est pas compté.
- Pendant qu’il tourne, la ligne sous l’en-tête montre sa dernière étape, et **Arrêter**
  arrête ce seul sous-agent (quand l’agent le permet) ; un lecteur d’écran annonce
  *Arrêter le sous-agent* et son nom.
- Une fois qu’il a terminé, la ligne montre le début de son rapport, la réponse que l’agent
  a reçue.

Cliquez sur l’en-tête, ou appuyez sur **Entrée** ou **Espace** dessus, pour ouvrir la carte ;
**Droite** l’ouvre et **Gauche** la replie. Ouverte, elle liste en dessous les propres
étapes du sous-agent, en retrait, et une ligne **Messages** repliée avec ce qu’il a écrit,
affiché en texte mis en forme. Une fois qu’il a terminé, la carte ouverte se termine par son **Rapport**,
les longs étant repliés, et **Copier** sur la carte copie le rapport.
Dans la transcription, amenez le clavier sur une carte avec `Alt+↑` et `Alt+↓`, puis
utilisez les mêmes touches. Les étapes d’un sous-agent ne s’affichent jamais comme celles de l’agent.

Le panneau d’agent de la fenêtre IDE affiche la même carte, uniquement repliée, avec **Voir
les étapes dans l’ADE**, qui ouvre l’ADE.

## Approbations

Quand l’agent veut exécuter une commande, modifier un fichier ou utiliser un outil qui demande
une autorisation, la session affiche **!** et la demande s’ancre au-dessus de la
zone de saisie, en ambre, jusqu’à ce que vous répondiez : *Autoriser `mvn test` ?*, avec **Autoriser une fois**,
**Autoriser…** et **Refuser**. Quand l’un des sous-agents de l’agent demande (l’outil `Agent` de Claude
Code, par exemple), la ligne en dessous nomme le sous-agent :
*Sous-agent « Check the tests »*. Quand plusieurs attendent, la zone ancrée montre la plus ancienne
et indique *1 sur 3 en attente* ; ↑ et ↓ (ou les petites flèches de la zone) passent de l’une
à l’autre. Choisissez combien de temps la réponse vaut :

- **Autoriser une fois** (ou Enter dans la zone de saisie vide) : cette demande seulement.
- **Autoriser… → Autoriser pour cette session** : jusqu’à ce que l’agent de cette session s’arrête (son agent
  se termine, vous archivez la session, ou vous fermez la fenêtre). Les autres sessions demandent toujours.
- **Autoriser… → Toujours autoriser dans ce projet** : pour chaque session de ce projet, dans l’ADE
  comme dans les fenêtres IDE.

Pour une commande, une réponse retenue couvre le programme et sa sous-commande
(autoriser `git status` n’autorise pas `git push`) ; le menu **Autoriser…** dit ce
qu’elle couvre. **Refuser**, ou Esc sur la zone ancrée, refuse cette fois-ci. Pour refuser
avec une raison, tapez-la dans la zone de saisie pendant que la demande est ancrée et appuyez sur
Enter : la demande est refusée et ce que vous avez écrit va à l’agent comme votre prochain
prompt. Là où la demande a été posée, la transcription garde une ligne qui dit
ce qui a été demandé, comment vous avez répondu et quand (*✓ `mvn test` autorisé une fois ·
14:02*). Les règles sont les mêmes que dans l’IDE, dont le panneau Agent IA affiche la
demande sous forme de carte : voir la page [Agent IA](/docs/ai#ai-agent).

**Agent : Autoriser** (`Ctrl+Alt+Y`), **Agent : Autoriser pour cette session**
(`Ctrl+Alt+Shift+Y`) et **Agent : Refuser** (`Ctrl+Alt+X`) répondent à la plus ancienne demande
en attente de la session ouverte, dans l’ADE comme dans une fenêtre IDE. Une demande
répondue dans une fenêtre s’affiche comme répondue dans l’autre.

Pour reprendre une réponse « Toujours », ouvrez **Paramètres → Agent IA → Demandes toujours
autorisées** (depuis une fenêtre IDE) et choisissez **Retirer** ; l’agent demande de nouveau.

### Actions vers l’extérieur

Certaines commandes vont au-delà de votre machine : pousser une branche, ouvrir ou fusionner
une pull request, créer une release, publier un paquet, déployer, envoyer
un e-mail. Dans l’ADE, elles demandent toujours d’abord, **dans tous les modes, Auto compris**,
et même quand une réponse antérieure aurait autorisé la commande. La demande
s’ancre comme d’habitude, avec une ligne en dessous qui dit de quel genre d’action il s’agit :
*↗ Action vers l’extérieur : push vers d’autres branches*. Son menu **Autoriser…** propose
**Toujours autoriser push vers d’autres branches dans ce projet** (ou la catégorie à laquelle
appartient la commande) au lieu de « pour cette session » ; **Paramètres → Agent IA →
Demandes toujours autorisées** la liste, et **Retirer** la reprend.

Pousser la branche propre de la session (celle de son worktree, comme dans
`git push -u origin HEAD`) ne demande pas. Un push vers toute autre branche demande, de même que
`git push origin HEAD:main`, un push forcé, une étiquette, ou tout push depuis une session
qui travaille dans le dossier du projet plutôt que dans son propre worktree.

Editora lit chaque ligne de commande, commandes enchaînées comprises, mais pas ce qu’exécute un
script ou un alias. Claude Code, l’Agent Editora et les agents qui demandent
avant leurs commandes sont arrêtés à la carte. Un agent qui exécute ses commandes
sans demander n’est pas arrêté : le tour affiche une ligne à la place, *↗ Action vers l’extérieur
exécutée sans demander (pull requests, tickets et releases) : gh release
create v1.0.0*.

### Questions de l’agent

Claude Code vous demande parfois de choisir avant de continuer : quelle approche
adopter, quels fichiers couvrir. Ses questions s’ancrent au-dessus de la zone de saisie (dans le
panneau Agent IA de l’IDE, ce sont des cartes), et la session vous attend exactement comme pour
une autorisation : **!** dans la barre latérale, **Vous attend**, une notification, **Aller à la suivante
qui vous attend** et **↓ Vous attend** en tiennent tous compte.

La carte contient une à quatre questions, chacune sous un court intitulé. Choisissez une
réponse, ou autant que vous voulez là où la carte indique **Choisissez-en autant que vous voulez** ; ou
choisissez **Autre** et tapez la vôtre. Quand l’agent a envoyé un aperçu avec ses
options, l’aperçu de l’option sur laquelle vous êtes s’affiche en dessous.

- ↑ et ↓ passent d’une option à l’autre, Espace choisit ou coche celle sur laquelle vous êtes,
  et Enter la choisit et passe à la question suivante, ou répond une fois que chaque
  question a une réponse. **Répondre** fait de même à la souris.
- Esc, **Refuser** ou **Agent : Refuser** indique à l’agent que vous ne répondrez pas ;
  il continue sans les réponses. **Agent : Autoriser** ne répond jamais à une question.
- Enter dans la zone de saisie vide, ou `Alt+↑` et `Alt+↓` dans la transcription, vous placent
  sur la première option. Un texte tapé dans la zone de saisie et envoyé décline les
  questions et va à l’agent comme votre réponse.
- Une longue série de questions agrandit la zone ancrée, jusqu’à environ 40 % de la
  transcription, et défile à l’intérieur.

Là où l’agent a demandé, la transcription garde une ligne avec ce que vous avez choisi,
*✓ Répondu : Color: Blue · Tests: Unit, FX*. Une session fermée l’affiche de la
même façon.

### Quand l’agent semble bloqué

Un agent tourne parfois en rond : il relance la même commande encore et
encore, ou lit et cherche sans avancer. L’ADE surveille les appels d’outils de chaque
agent pendant un tour, et la session **semble bloquée** quand l’agent
fait :

- le même appel (le même outil avec les mêmes arguments) trois fois,
- le même appel et qu’il échoue trois fois, ou
- vingt appels d’affilée qui ne modifient aucun fichier et ne lisent aucun fichier qu’il n’avait pas déjà
  lu.

L’ADE n’arrête jamais le tour à votre place. La session affiche **!** avec *Semble
bloqué* dans la barre latérale, compte comme vous attendant (**Vous attend**, **Aller à la suivante
qui vous attend** et le nombre de sessions en attente), et une carte s’ancre au-dessus de la zone de saisie :

- **Relancer** dit à l’agent ce qu’il est en train de faire et lui demande d’essayer autre
  chose. Claude Code reçoit la note dans le tour en cours ; tout autre agent la reçoit
  comme votre prochain prompt, dans la file, une fois le tour terminé.
- **Laisser tourner** masque la carte et surveille de nouveau le tour à partir de maintenant.
- **Arrêter** arrête le tour, comme le fait le bouton Arrêter.

La carte ne bloque pas la zone de saisie : ce que vous tapez et envoyez va à l’agent
comme d’habitude. L’Agent Editora a sa propre protection et arrête un tour qui répète le
même appel cinq fois.

## Panneaux latéraux

La barre du bord droit de la fenêtre a un bouton par panneau, dans l’ordre de
leurs touches : Diff, Plan, Terminal, Fichiers, Exécuter, Problèmes, PR, Aperçu, Historique et Git
(`Ctrl+Alt+1` … `9`, puis `0`), puis Débogage, qui n’a pas de touche à lui. Pointez un bouton pour voir le nom et la touche de son panneau. Appuyez sur
l’un d’eux pour afficher ce panneau et y aller ; appuyez sur le
bouton du panneau affiché pour masquer la colonne et revenir à la transcription. Le
**×** de la ligne de titre du panneau le masque aussi. La touche d’un panneau y amène le clavier quand il
est affiché mais que le clavier est ailleurs, et le masque quand le clavier y est déjà.
**Fenêtre → Panneaux latéraux** et la palette de commandes (**Panneau latéral : Diff**,
**Panneau latéral : Plan**, …) font de même. Les panneaux suivent la session ouverte dans
la transcription ; les panneaux de dossier suivent le dossier où elle travaille (son worktree,
sinon son projet).

Le panneau latéral reste fermé jusqu’à ce que vous l’ouvriez, et il ne s’ouvre jamais de lui-même quand
l’agent modifie un fichier ou exécute quelque chose. À la place, tant qu’il est fermé, les
boutons de la barre portent des badges sur la session que vous regardez :

- **Diff** : combien de fichiers l’agent a modifiés que vous n’avez pas encore gardés.
- **Problèmes** : combien d’erreurs et d’avertissements les serveurs de langage ont trouvés dans les
  fichiers que cette session a modifiés ; ambre pour des avertissements, rouge dès qu’il y a une erreur.
- **Exécuter** : un point vert pendant que l’agent exécute une commande ou que les tests du dossier tournent ;
  sinon, en ambre, combien de lignes la session a modifiées qu’aucun test n’a exécutées d’après le
  rapport de couverture du dossier ([Modifications non testées](#untested-changes)).
- **PR** : un point pour les checks de la pull request : vert quand ils réussissent, ambre pendant
  qu’ils tournent, rouge quand l’un échoue.
- **Plan** : combien de tâches du plan sont terminées, sous la forme *2/5*.
- **Git** : ce qu’attend la branche. Un nombre rouge de conflits ; sinon un
  point ambre pendant un merge ou un rebase en cours ; sinon les commits à pousser,
  sous la forme *↑2* (*↑2↓1* en ambre quand il y a aussi des commits à tirer, *↓1*
  quand il n’y a que ceux-là). Rien quand la branche est à jour avec celle qu’elle
  suit.
- **Débogage** : un point vert pendant qu’une session de débogage tourne dans le dossier, ambre
  pendant qu’une est en pause.

L’info-bulle du bouton dit la même chose en mots. Chaque session retient son propre
panneau latéral : s’il était ouvert, quel panneau, et sa largeur. Passez d’une session à l’autre et
chacune revient telle que vous l’avez laissée ; une nouvelle session démarre avec le panneau fermé.

Dans une fenêtre de moins de 1 100 pixels de large, le panneau latéral se pose sur la transcription
depuis la droite au lieu de la comprimer. **Échap**, ou un clic en dehors, le
ferme (dans les panneaux Terminal et Aperçu, Échap va d’abord au shell ou à la page).
Élargissez la fenêtre et il se place de nouveau à côté de la transcription.

Un panneau encore vide propose quoi faire ensuite : le panneau Exécuter, avant toute
exécution, a **Lancer les tests** et, quand le projet a une configuration d’exécution que l’ADE
peut démarrer (ou qu’une fenêtre IDE sur le dossier peut démarrer), **Lancer l’app** ; le panneau PR propose **Ouvrir la PR…** dès que la
branche de la session a des commits ; Aperçu place le clavier dans son champ d’adresse et propose
l’adresse d’une application qui tourne depuis le dossier.

L’agent de la session que vous regardez peut vous montrer un panneau quand vous
devriez le regarder, comme le Diff après une modification, ou un fichier à une ligne dans
Fichiers. Il ne déplace jamais le clavier, si bien que ce que vous tapez dans la zone de saisie
y reste, et il ne peut pas afficher les panneaux d’une session que vous ne regardez
pas.

Un panneau masqué ne travaille pas, si bien qu’avoir beaucoup de sessions ne coûte rien de plus
dans les panneaux que vous ne regardez pas. Shift+F10 ou la touche Menu ouvre le
menu d’une ligne dans chaque panneau. Un panneau qui n’a rien à montrer se résume à sa phrase, sans
liste vide en dessous.

**Demander à l’agent**, sur un test échoué dans Exécuter, les modifications non testées dans Exécuter, un
problème dans Problèmes et un check échoué dans PR (un bouton et une entrée du menu de la ligne ; **Panneau latéral : Demander à l’agent** dans la
palette de commandes), place dans la zone de saisie un prompt sur cette ligne : le test avec
son échec et sa pile d’appels, le problème avec son fichier et sa ligne, le check avec la
fin de son journal. Lisez-le, modifiez-le si vous le souhaitez, et envoyez-le ; Editora ne
l’envoie jamais à votre place.

### Plan

Le plan actuel de la session ouverte : *2 sur 5 terminées* avec une barre de progression, puis une ligne
par tâche avec ☐ à faire, ◐ en cours ou ☑ terminée, et la priorité de l’agent
(Haute, Moyenne, Basse) quand il en a envoyé une. Un nouveau prompt le vide jusqu’à ce que l’agent
envoie le plan de ce tour. **Plan : Copier la tâche** (aussi votre raccourci Copier) et **Plan :
Copier le plan** copient sous forme de liste de cases à cocher Markdown.

Au-dessus des tâches, il montre le plan qui attend votre réponse et, une fois que vous
l’avez approuvé, le plan approuvé (*Plan approuvé, tour 3*) pendant que l’agent
le met en œuvre. Une tâche que vous avez sélectionnée reste sélectionnée quand l’agent met à jour le
plan, et un commentaire que vous avez commencé à écrire vous attend quand vous revenez à
cette session. Dans le champ de commentaire sous les tâches, **Entrée** envoie le commentaire
à l’agent (à propos de la tâche sélectionnée, s’il y en a une) et
**Shift+Entrée** commence une nouvelle ligne, comme dans la zone de saisie.

Tout en bas, replié, **Listes de tâches précédentes** garde chaque liste de tâches que l’agent
a envoyée dans les tours précédents de cette session, la plus récente en premier : quand elle est arrivée, jusqu’où
elle est allée (☑ **Terminée**, ou ◌ **Arrêtée** avec des tâches restantes), *N sur M terminées*, et
ses premières tâches. **Plan : Copier la liste de tâches** copie celle qui est sélectionnée. (C’était
le panneau Tâches ; **Panneau latéral : Listes de tâches** affiche maintenant le panneau Plan.)

Sous le plan, **Décisions** liste ce que vous avez décidé dans cette session, comme
l’explique [Compaction et Décisions](#compaction-and-decisions) : le genre
(*Répondu*, *Plan approuvé*, *Plan refusé*, *Toujours autorisé*, *Refusé*,
*Épinglé*) et les
mots. **×** sur une ligne la retire de la liste. La section se masque tant que la liste est
vide.

### Diff

Ce que la session ouverte a modifié, fichier par fichier et bloc par bloc : un coup d’œil rapide
à côté de la transcription. **Ouvrir la revue** (à droite de ses outils) ouvre le
[mode revue](#review-mode) pour la revue complète. La liste en haut choisit
quoi comparer :

- **la branche** (en premier, pour une session dans un worktree) : le worktree par rapport au
  point où sa branche a quitté sa base, validé et non validé, nouveaux fichiers
  compris ;
- **Modifications de l’agent pas encore gardées** : ce que l’agent a écrit et que vous n’avez pas gardé ;
- **un tour** : ce que ce tour a écrit. Le bouton **Examiner** d’un résumé de tour ouvre ceci.

Chaque fichier montre son chemin dans le dossier de la session (un chemin long abandonne d’abord ses dossiers ;
survolez-le pour le chemin entier), ses comptes `+N −M` et quels tours l’ont écrit ;
chaque bloc montre ses lignes, dans les couleurs syntaxiques du fichier.
Une ligne ajoutée qu’aucun test n’a exécutée d’après le rapport de couverture du dossier a une barre rouge
dans sa gouttière ([Modifications non testées](#untested-changes)).

![Le panneau Diff à côté d’une session terminée : agent/shelf-trim face à master, 2 fichiers, 3 blocs, 1 gardé ; le bloc gardé à la ligne 23 de Shelf.java est replié sur son intitulé, et les blocs à la ligne 64 de Shelf.java et à la ligne 43 de ShelfTest.java montrent leurs lignes retirées et ajoutées](/screenshots/docs/ade-diff-pane.png "La branche d’une session en worktree face à sa base, avec un bloc gardé.")

#### Garder et Annuler

- **Garder** (`K`) sur un bloc de l’agent le marque comme relu : il quitte la liste, et
  les autres blocs du fichier restent. Garder ne modifie aucun fichier.
- **Garder** sur un bloc de branche le replie comme gardé, tant que la fenêtre est ouverte — une
  aide à la lecture, pas une modification Git. `K` à nouveau le déplie.
- **Annuler** (`U`) remet les anciennes lignes du bloc dans le fichier : une seule modification annulable
  dans un buffer ouvert, ou une écriture après une copie dans l’historique local pour un fichier
  fermé. La barre d’état propose **Annuler** pour ramener le bloc. Si le fichier a
  changé depuis que le panneau l’a lu, rien ne change et la barre d’état le signale.

Après Garder ou Annuler, le bloc suivant est sélectionné, si bien que `K K K` parcourt la liste. Sur une
ligne de fichier, **Garder** et **Annuler** (et `K` et `U`) agissent sur chaque bloc de ce
fichier. **Tout garder** dans le menu de la ligne (**Diff : Tout garder**) garde chaque fichier
listé. L’info-bulle de chaque bouton nomme sa touche.

**Marquer comme relu** (`R`) sur un fichier replie ses blocs dans toutes les portées jusqu’à ce que
son texte change de nouveau ; la session s’en souvient. **Envoyer les commentaires** (`S`) envoie
chaque commentaire de revue ouvert sur les fichiers de la session à son agent en un seul prompt,
regroupés par fichier et par ligne.

| Touche | Effet |
| --- | --- |
| K | Garder le bloc (un bloc de branche gardé : ne plus le garder) ; sur une ligne de fichier, tout le fichier |
| U | Annuler le bloc ; sur une ligne de fichier, tout le fichier |
| Alt+↓ / Alt+↑ | Bloc suivant / précédent, en reprenant au début aux extrémités |
| Alt+Shift+↓ / Alt+Shift+↑ | Fichier suivant / précédent |
| F | Aller à un fichier : tapez une partie de son chemin, Enter y va, Esc revient |
| H | L’[historique par tour](#a-files-history-by-turn) du fichier sélectionné |
| Enter | Ouvrir la première ligne modifiée du bloc dans l’IDE (sur une ligne de fichier : le fichier) |

Dans un long diff, le bouton **Aller au fichier** à côté de **Envoyer les commentaires** (ou `F`)
liste les fichiers : chacun avec son dossier, ses compteurs `+N −M` et si vous l’avez
relu. Tapez une partie d’un chemin pour restreindre la liste ; vous déplacer dedans affiche le
fichier, Enter y reste et Esc revient là où vous étiez.

Les mêmes actions sont **Diff : Garder le bloc**, **Diff : Annuler le bloc**, **Diff : Bloc
suivant**, **Diff : Bloc précédent**, **Diff : Fichier suivant**, **Diff : Fichier
précédent**, **Diff : Aller au fichier…**, **Diff : Historique par tour**, **Diff : Ouvrir
la sélection dans l’IDE**, **Diff : Revue IA** et **Diff : Actualiser**.

#### Revue IA

**Revue IA**, en haut du panneau Diff (ou **Diff : Revue IA**), fait relire par un second
agent ce que contiendrait la pull request avant que vous l’ouvriez : la branche du worktree
comparée à sa base, ou les changements non validés quand la session n’a pas de worktree.
C’est un agent du même genre et du même modèle que celui de la session, et il travaille à
part : rien de lui n’entre dans la transcription de la session.

- **Il ne fait que lire.** Il tourne dans le mode lecture seule ou plan de l’agent, chaque
  modification de fichier et chaque permission qu’il demande sont refusées, et il ne reçoit
  aucun outil d’Editora. Un agent qui n’a pas un tel mode et agirait sans demander n’est pas
  lancé.
- **Il consomme des tokens**, il ne tourne donc que quand vous le demandez. Pendant qu’il
  tourne, une ligne sous les boutons dit ce qu’il lit, et **Revue IA** devient **Arrêter**,
  qui l’arrête. La barre d’état dit ce qu’il a trouvé, et ce que cela a coûté quand l’agent
  l’indique.
- **Ses constats** arrivent comme commentaires de revue sous leurs lignes, dans le panneau
  Diff, en mode revue et dans l’IDE. Chacun dit son importance (Bloquant, Important, Mineur
  ou Détail) et de quel genre il est. Le panneau passe à la portée qui a été relue, pour
  qu’ils s’affichent.
- **Corriger** sur un commentaire l’envoie seul à l’agent de la session pour qu’il le
  corrige, comme **Envoyer les commentaires** le fait pour tous. **Écarter** sur un constat
  le met de côté : une revue ultérieure ne le soulève plus.
- **La relancer** laisse de côté ce qui est déjà soulevé et encore ouvert, et ce que vous
  avez écarté.

#### L’historique d’un fichier par tour

**Historique** sur la ligne d’un fichier (ou `H`) montre les versions de ce fichier sur une
bande, la plus ancienne d’abord, à la place de la liste :

- **Avant la session** : le fichier avant le premier tour qui l’a modifié ;
- **Tour N** : le fichier tel que l’a laissé chaque tour qui l’a modifié ;
- **Changé hors session** : une version écrite entre deux tours, ou après le dernier, par
  vous ou par un autre outil : une que l’historique local a gardée, ou celle que le tour
  suivant a trouvée ;
- **Maintenant** : le fichier maintenant.

Cliquez sur deux points pour voir leur diff, le plus ancien au-dessus du plus récent : au
début, **Avant la session** contre **Maintenant**, tout ce que la session a fait au fichier
et ce qui a suivi. Survolez un point pour voir son heure. Un point en italique est une
version que plus rien ne garde.

**Restaurer ce fichier ici** remet ce seul fichier au point que vous avez choisi en dernier.
L’historique local garde d’abord une copie du fichier tel qu’il était, si bien que la
restauration peut être annulée depuis l’historique local, et un fichier ouvert dans l’IDE
change en une seule modification annulable. Rien d’autre ne revient en arrière : la session
n’est pas rembobinée et ses autres fichiers restent tels quels. Le prochain prompt de
l’agent porte une ligne disant que vous avez restauré le fichier et à quel tour, pour qu’il
relise le fichier au lieu de remettre sa propre version de mémoire. Pendant qu’un tour
s’exécute, la restauration est refusée : arrêtez le tour ou laissez-le d’abord se terminer.

`Esc` ou le bouton de fermeture revient à la liste. L’historique ne lit les versions du
fichier que quand vous l’ouvrez, et de nouveau quand un tour se termine pendant qu’il est
ouvert.

### Terminal

Un terminal dans le dossier de la session : le propre terminal de l’IDE, avec ses onglets, **+**
pour un autre shell, la recherche, les liens et les paramètres. Chaque dossier garde son terminal
tant qu’une session y travaille, si bien que passer à une autre session puis revenir retrouve votre shell tel que vous
l’avez laissé ; les shells se terminent quand plus aucune session ne travaille dans ce dossier, ou quand
la fenêtre se ferme. Quand un programme tourne encore dans l’un d’eux, Editora demande d’abord,
avant de fermer la fenêtre, de quitter, ou d’archiver ou de supprimer la dernière session de
ce dossier, comme il le fait pour les terminaux de l’IDE (Paramètres → Terminal → **Demander
avant de fermer un terminal qui exécute un programme**). Un dossier sur une autre machine (SSH, WSL, un conteneur) y reçoit son
shell. `Alt+PgDn` ou `Shift+Esc` quitte le terminal. Les touches propres à l’ADE
fonctionnent toujours pendant que le terminal a le clavier : les panneaux latéraux, les
commandes de session (**Nouvelle session**, **Aller au message**, **Afficher ou masquer la liste des sessions**,
**Session précédente** et **Session suivante**, **Choisir le mode…**), les réponses du plan et de la carte
d’autorisation, et **Basculer la vue partagée**. Pour garder l’une d’elles pour le shell,
ajoutez-la précédée d’un `-` à Paramètres → Terminal → **Commandes qui atteignent
Editora** (`-agent.newSession`, `-ade.toggleSplit`, ou tout un groupe :
`-ade.*`). **Afficher dans l’IDE** affiche le propre
Terminal de la fenêtre IDE sur ce dossier.

**Joindre la sélection au prompt** (dans le menu contextuel du terminal, et
**Terminal : Joindre la sélection au prompt** dans la palette de commandes) place le
texte sélectionné dans la zone de saisie sous forme de puce, *Terminal : make*, et l’envoie avec
votre prochain prompt comme un bloc de texte de console, avec l’onglet et le dossier d’où il
vient. Sans sélection, il prend la dernière commande et sa sortie : avec
l’intégration du shell activée, exactement les lignes de cette commande ; sans elle, l’écran.

L’agent de la session peut lire ce terminal aussi, avec l’outil `terminal_read`
d’Editora : les noms des onglets, et les dernières lignes (100 par défaut, 400 au plus) de
l’onglet actif ou d’un onglet qu’il nomme. Il ne lit que tant que le dossier de cette session a son
terminal ouvert ici, et les secrets (jetons, clés, mots de passe) sont masqués dans ce qu’il
reçoit. Il ne peut pas taper dans votre terminal : l’agent exécute ses propres commandes dans un
shell à lui.

### Fichiers

Une arborescence en lecture seule du dossier au-dessus d’une visionneuse en lecture seule du fichier sélectionné.
Chaque ligne montre l’icône de son type de fichier, comme le fait l’arborescence du projet, et la visionneuse
colore le fichier selon son langage dans les couleurs du thème de l’éditeur (un fichier de plus de
160 000 caractères est affiché en texte simple). Les fichiers que l’agent a modifiés dans cette session sont
marqués ✎, et les dossiers qui en contiennent un •.
Après **Rembobiner jusqu’ici…**, un fichier que seuls les tours rembobinés avaient modifié perd sa marque.
Enter ou un double-clic ouvre un fichier dans l’IDE (à la ligne du curseur de la visionneuse
quand celle-ci montre ce fichier). Sur un fichier HTML, **Ouvrir dans
l’aperçu** du menu de la ligne affiche la page dans le panneau Aperçu, servie depuis le dossier sur cet
ordinateur, et elle se recharge chaque fois que l’agent modifie un fichier du dossier.
**Fichiers : Relire** relit l’arborescence et la visionneuse. `.git` est exclu.

Tapez dans le champ de filtre au-dessus de l’arborescence pour lister les fichiers du dossier dont le chemin
contient ce que vous avez tapé, où qu’ils soient (les dossiers ignorés comme `build/`
sont exclus). **Modifiés seulement** ne liste que les fichiers que l’agent a modifiés. Videz
les deux pour revoir l’arborescence.

La visionneuse a des numéros de ligne et, au-dessus du texte, une bande pour lire le code :

- **Plan** : le bouton porte le nom du symbole où se trouve le curseur
  (`Main › run`). Cliquez dessus pour lister les symboles du fichier et en choisir un pour aller à
  sa ligne. Les symboles viennent du serveur de langage du dossier ou, sans
  serveur, de la structure du fichier telle que la trouve la fenêtre d’outils Structure.
- **Survol** : laissez la souris sur un nom pour voir sa documentation.
- **Aller à la définition** : Ctrl+clic sur un nom (⌘-clic sur Mac). Sa définition
  s’ouvre dans la même visionneuse ; **Retour** (la flèche à gauche de la bande)
  revient là où vous étiez.
- **Rechercher les références** liste sous la visionneuse les endroits où un nom est utilisé, chacun
  avec sa ligne. Enter ou un clic en affiche un ; le × ferme la liste.
- **Citer** (`Ctrl+L`, `⌘L` sur Mac) met la sélection, ou la ligne du curseur,
  dans la zone de saisie sous forme de bloc de code délimité, précédé de son chemin et de ses lignes, par
  exemple `src/Main.java, lines 12–18:`. Rien n’est envoyé.

Avec le débogage activé (**Paramètres → Débogage**), un fichier qu’un débogueur exécute
(Java, Python, JavaScript et les autres que l’IDE débogue) a une colonne de points d’arrêt
à côté des numéros de ligne, comme la gouttière d’une fenêtre IDE :

- **Cliquez** à côté d’une ligne pour y poser un point d’arrêt, et de nouveau pour le retirer.
  La touche **Débogage : Activer/désactiver le point d’arrêt** de vos raccourcis clavier (`F9` avec
  les raccourcis par défaut) fait de même sur la ligne du curseur tant que la visionneuse a le focus.
- Un point rouge marque un point d’arrêt, un gris un point d’arrêt désactivé.
- Une flèche marque la ligne où une session de débogage du dossier est en pause.

Ce sont les mêmes points d’arrêt que ceux de l’IDE : un point posé ici s’affiche aussitôt dans la
gouttière d’une fenêtre IDE sur le même fichier, un point posé là-bas s’affiche ici, et le panneau
Débogage les liste tous.

Faites un clic droit sur le texte pour les mêmes actions. Les touches de vos raccourcis clavier pour Aller à la
définition, Rechercher les références, Afficher la documentation et Précédent fonctionnent aussi dans la
visionneuse. La visionneuse reste en lecture seule : pour modifier le fichier, ouvrez-le dans l’IDE.

Le survol, la définition et les références ont besoin du serveur de langage du dossier. Editora
ne le contacte que tant que la visionneuse montre un fichier que le serveur prend en charge, et le
serveur peut mettre un moment à démarrer, ou attendre son tour quand plusieurs serveurs lourds
(comme celui de Java) tournent déjà. Tant qu’il n’est pas prêt, ou quand il n’y en a pas, la
droite de la bande dit pourquoi ces actions sont grisées.

### Exécuter

**En cours d’exécution**, en haut, liste les applications qui tournent depuis le dossier de la session : un
serveur que l’agent a lancé depuis son propre shell (`./mvnw spring-boot:run &`), un
programme qu’une fenêtre IDE y exécute, et tout autre programme qui écoute sur un port avec
son dossier de travail dans le dossier de la session. Chaque ligne a un nom court (*Spring
Boot · DemoApplication*, *node server.js*), ses ports, et sa provenance :
*lancée par l’agent*, *depuis l’IDE* ou *en dehors de l’ADE*. La liste se met à jour
toutes les quelques secondes pendant que le panneau est affiché, et s’arrête quand vous le masquez.

- **Ouvrir** affiche `http://localhost:<port>` dans le panneau [Aperçu](#preview) (dans
  votre propre navigateur quand Editora n’a pas de navigateur pour le panneau). Shift+Ouvrir, ou
  **Ouvrir l’application dans le navigateur du système** dans le menu de la ligne, l’ouvre plutôt dans votre propre
  navigateur.
- **Journal** montre la sortie de l’application : la fenêtre Exécuter d’une exécution de l’IDE, ou, pour une
  application que l’agent a lancée, le fichier vers lequel sa commande a envoyé la sortie (`> app.log`,
  `| tee app.log`), juste sous la ligne de l’application. Sans l’un ni l’autre, il n’y a pas de bouton
  Journal.
- **Arrêter** termine l’application. Une exécution de l’IDE s’arrête comme le ferait son propre bouton Arrêter. Tout
  autre processus n’est arrêté qu’après votre accord ; il a quelques secondes pour
  s’arrêter proprement, puis il est terminé. Editora n’arrête jamais le processus d’un autre
  utilisateur.

Tab parcourt les boutons d’une ligne, Enter sur une ligne l’ouvre, et Shift+F10 ou
la touche Menu ouvre son menu. Les commandes sont **Exécuter : Ouvrir l’application dans l’aperçu**,
**Exécuter : Ouvrir l’application dans le navigateur du système**, **Exécuter : Afficher le journal de l’application** et **Exécuter : Arrêter l’application**.

La sortie d’une application lancée par l’agent, sous sa ligne, suit le fichier tant que le panneau
est affiché : les nouvelles lignes apparaissent à mesure que l’application les écrit, et un journal qui subit une rotation ou
est tronqué repart de sa première ligne. Les erreurs sont en rouge et les avertissements en ambre.
**Erreurs**, **Avertissements** et **Tout** filtrent les lignes ; une trace de pile Java ou une
traceback Python compte comme une erreur. Double-cliquez sur une ligne d’une trace de pile, ou
appuyez sur Enter dessus, pour ouvrir ce fichier à cette ligne dans le panneau [Fichiers](#files)
(un fichier hors du dossier de la session s’ouvre dans l’IDE). Quand la sortie contient
une exception, **Demander à l’agent** met dans la zone de saisie un prompt avec la trace et les 20 lignes
qui la précèdent, pour que vous le lisiez et l’envoyiez. **Ouvrir dans l’IDE** ouvre le
fichier entier dans la fenêtre IDE, et × ferme la sortie. Masquer le panneau arrête de
suivre le fichier ; la sortie revient quand vous affichez de nouveau le panneau.

Sous Windows, Editora ne peut pas lire le dossier de travail d’un autre programme ; il ne liste donc
un programme que si sa ligne de commande nomme le dossier
(`java -jar C:\work\app\target\app.jar`) ; un programme lancé avec un chemin relatif est manqué.

**Configurations d’exécution**, en dessous, liste les configurations d’exécution que l’IDE a enregistrées
pour le projet de la session (elles appartiennent aux projets, si bien qu’un dossier qui n’est pas un projet IDE
n’en a aucune, et la section se masque). **Démarrer** en démarre une dans le dossier de la
session, son worktree si elle en a un, sans fenêtre IDE : ses arguments,
son environnement et son dossier de travail sont ceux de la configuration. Elle s’affiche ensuite sous
En cours d’exécution, *lancée depuis l’ADE* ; **Journal** ouvre sa sortie, les deux flux, dans
l’IDE (un fichier à elle, remplacé à son prochain démarrage), et **Arrêter** la termine, elle et
ce qu’elle a lancé, sans demander, puisque vous l’avez démarrée ici. Les scripts shell, Make,
les scripts npm, Node.js et Python démarrent ici.

Une configuration qui demande une fenêtre IDE a aussi **Démarrer**, et sa ligne le
signale et explique pourquoi : Java et Spring Boot (le serveur de langage les résout), les autres
langages compilés et JVM, et une configuration qui s’exécute sur un déploiement, dans un terminal,
ou avec une étape avant lancement. Elle démarre dans la console Exécuter de la fenêtre IDE
sur le dossier, comme le fait l’exécution propre de cette fenêtre, sans amener la fenêtre au
premier plan ; s’il n’y en a aucune d’ouverte sur le dossier, une s’y ouvre d’abord. Une fois son
programme lancé, elle s’affiche sous En cours d’exécution, *depuis l’IDE*. La fenêtre IDE exécute un seul
programme à la fois, si bien qu’un Démarrer pendant qu’elle exécute quelque chose indique d’arrêter cela d’abord.
Son menu a aussi **Afficher dans l’IDE**. Une configuration qui n’indique encore rien à exécuter
ne propose qu’**Afficher dans l’IDE**, pour la compléter là-bas.

**Déboguer**, à côté de Démarrer, exécute une configuration sous le débogueur. Un script ou
module Python et un programme Node.js sont débogués dans le dossier de la session
sans fenêtre IDE, et le panneau Débogage affiche la session. Java, Spring Boot,
les autres langages JVM et compilés et les scripts npm sont débogués dans la fenêtre IDE
sur le dossier (une s’ouvre si aucune ne l’a), comme le fait son propre Déboguer. Les scripts
shell et les cibles Make n’ont pas Déboguer. **Exécuter : Déboguer la configuration** dans la
palette de commandes fait de même pour la configuration sur laquelle est le clavier.

Un test échoué qui a un fichier source a **Déboguer** sous son échec, à côté de Demander
à l’agent, et dans le menu de sa ligne : il relance ce test sous le débogueur,
en s’arrêtant à vos points d’arrêt, et affiche le panneau Débogage. Avec une fenêtre IDE sur
le dossier, le test est débogué dans cette fenêtre. **Exécuter : Déboguer le test** fait de
même pour le test sélectionné, sinon pour le premier qui a échoué.

Quelle que soit la façon dont elle démarre, l’agent de la session en est informé avec votre prochain prompt :
quelle configuration tourne, où, son identifiant de processus, et où va sa sortie, si bien
qu’il utilise l’application en cours au lieu d’en lancer une autre copie. Il en est de nouveau informé
quand l’application s’arrête, avec son code de sortie. La note s’affiche sous votre prompt.
**Exécuter : Démarrer la configuration** dans la palette de commandes démarre la configuration
sur laquelle est le clavier, sinon la première que l’ADE peut démarrer (ou, avec une fenêtre IDE
sur le dossier, la première que cette fenêtre peut démarrer).

En dessous, la dernière exécution de tests dans le dossier, en direct : ◐ En cours, ✔ Réussis ou ✖ Échoués avec
les comptes, puis une ligne par test, échecs d’abord, et l’échec du test
sélectionné sous la liste. Ce sont les exécutions que l’agent lance sans fenêtre IDE
sur le dossier. Quand une fenêtre IDE a le dossier ouvert, les exécutions de l’agent vont dans
les Résultats des tests de cette fenêtre, et le panneau le signale. Enter ouvre la
source d’un test dans l’IDE. **Lancer les tests** exécute ici les tests du dossier, comme le fait
Lancer les tests dans l’IDE, et explique pourquoi quand ce n’est pas possible. Le détail d’un test échoué a **Demander
à l’agent**.

#### Modifications non testées

Quand le dossier de la session a un rapport de couverture, **Modifications non testées**, au-dessus de
l’exécution de tests, liste les lignes ajoutées par la modification de la session qu’aucun test n’a exécutées,
regroupées par fichier, et indique l’âge du rapport : *2 lignes modifiées dans 1 fichier n’ont
été exécutées par aucun test. Rapport écrit il y a 5 minutes.* Editora lit les rapports que les
outils écrivent là où ils les écrivent : JaCoCo depuis Maven ou Gradle
(`target/site/jacoco/jacoco.xml`), LCOV depuis Jest, Vitest ou c8
(`coverage/lcov.info`), Cobertura depuis coverage.py (`coverage.xml`) et le profil de couverture
de Go (`coverage.out`), à la racine du dossier et dans chaque dossier juste en
dessous. Une ligne exécutée seulement en partie (une branche d’un `if`) compte comme exécutée.

La modification est celle que compte le [parcours de livraison](#the-ship-track) : la branche d’une
session en worktree par rapport à sa base, validée ou non, sinon ce qui n’est pas validé.
Un fichier modifié après l’écriture de son rapport est marqué *modifié après le
rapport* : ses lignes ont pu bouger, relancez donc les tests avec couverture. Un
fichier source que le rapport ne mentionne jamais indique *absent du rapport*. Cliquez sur une ligne
(ou appuyez sur Enter dessus) pour voir son bloc dans le panneau [Diff](#diff), où ces
lignes portent une barre rouge dans leur gouttière. **Demander à l’agent** met dans la
zone de saisie un prompt qui demande des tests pour ces lignes, en nommant chacune.

Editora ne lance jamais lui-même les tests avec couverture. Quand le dossier n’a pas de
rapport, la section dit quelle commande en écrirait un pour son build, comme
`mvn verify` avec le plugin JaCoCo. La section regarde de nouveau quand vous affichez le
panneau, quand un tour se termine et quand une exécution de tests dans le dossier se termine ; un rapport qui n’a
pas changé n’est pas relu. Sans rien d’ajouté par la session, elle ne
s’affiche pas. L’agent peut lire la même liste avec l’outil `coverage_of_changes`.

### Problèmes

Ce que les serveurs de langage signalent sur les fichiers que cette session a modifiés, erreurs
d’abord : *Erreurs 0, avertissements 1, autres 0, dans les fichiers modifiés par cette session (1).
Vérifiés par Eclipse JDT.* Le résumé nomme les serveurs de langage qui ont vérifié les
fichiers ; quand aucun ne les vérifie ici, il le dit au lieu d’annoncer qu’il n’y a aucun
problème. Enter ou un double-clic ouvre la ligne dans l’IDE. Quand une fenêtre IDE
a le dossier ouvert, sa propre fenêtre Problèmes contient le rapport, et le panneau le
signale.

### PR

La pull request de la session, lue via `gh` (GitHub) ou `glab` (GitLab), de la même
façon que les fenêtres d’outils GitHub et GitLab de l’IDE.

- **Pas encore de pull request :** la branche de la session par rapport à sa base (*agent/fix →
  main : en avance 3, en retard 1*), si elle est poussée, et **Ouvrir la PR…**.
- **Une pull request :** son titre, son état et ses checks, la liste des checks (✓ réussi,
  ✗ échoué, ○ en attente) et les commentaires de revue, non résolus d’abord. Enter ou un
  double-clic sur un commentaire ouvre son fichier à sa ligne dans l’IDE ; sur un check,
  il ouvre le log du check dans votre navigateur. Faites un clic droit sur un commentaire ou un check pour
  l’ouvrir ou le copier. **Ouvrir dans le navigateur** ouvre la pull request sur le site de la
  forge, et **Afficher dans l’IDE** dans la vue de revue de l’IDE.
- **Commits :** les commits de la branche de la session que sa base n’a pas,
  du plus récent au plus ancien, avec ou sans pull request : pour chacun, son sujet, son hash court
  et il y a combien de temps il a été fait. Un commit fait par la session, par l’agent lançant
  `git commit` ou par **Valider…** de l’ADE, affiche **Tour N** : cliquez dessus (ou
  faites un clic droit sur le commit et choisissez **Afficher le tour du commit**) pour faire défiler la
  transcription jusqu’à ce tour. Tout autre commit indique *Pas de cette session*. Enter
  ou un double-clic ouvre le commit en [mode revue](#review-mode), en lecture seule.
  Au plus les 200 plus récents sont listés.

**Ouvrir la PR…** (aussi **Session : Ouvrir la PR…** dans la palette de commandes) rédige
le titre et la description à partir du titre de la session et de son dernier bilan. Vous pouvez modifier
les deux, et cocher **Ouvrir en brouillon**. Rien n’est poussé avant votre confirmation. Ensuite, il pousse la branche, ouvre la
pull request vers la base, et la session la retient. Quand quelque chose
manque (pas de dépôt distant, `gh` non installé, pas connecté, rien à proposer), il
dit quoi.

Quand une session a une pull request, une fine bannière au-dessus de la transcription montre son
état et ses checks. **Corriger les checks** apparaît quand un check a échoué. Il place un message
dans la zone de saisie qui nomme les checks en échec, avec la fin de leur log, pour que vous le
lisiez, le modifiiez et l’envoyiez. Il ne l’envoie jamais. La pull request n’est relue que
pendant que la fenêtre de l’ADE a le focus et que la session est affichée, de moins en moins souvent
à mesure que rien ne change.

Quand la pull request est fusionnée, la session est archivée, avec Annuler dans la ligne
de message. Son worktree reste jusqu’à ce que vous le supprimiez. Pour garder les sessions fusionnées dans la
liste, désactivez **Paramètres → Agent IA → Sessions de l’ADE → Archiver une session quand sa
pull request est fusionnée** ; la ligne de message indique alors seulement qu’elle a été fusionnée.

#### Auto-fix

L’interrupteur **Auto-fix** dans l’en-tête du panneau PR, à côté d’Actualiser, surveille la
pull request ouverte de la session tant que la fenêtre de l’ADE est ouverte, que la session soit affichée
ou non et que la fenêtre ait le focus ou non. Il est désactivé pour chaque pull
request jusqu’à ce que vous l’activiez. **Session : Activer ou désactiver Auto-fix** dans la palette
de commandes, et dans le menu Session sous Pull request, fait de même pour la
session affichée.

Tant qu’il est activé, une ligne sous les checks indique quand Auto-fix a lu la pull
request pour la dernière fois et ce qu’il y a trouvé : un check échoué, un conflit de fusion avec la base,
ou un nouveau commentaire de revue d’une personne qui peut écrire dans le dépôt. Les commentaires
déjà présents quand vous l’avez activé ne comptent pas. Il lit la pull request
toutes les 30 secondes au début, puis de moins en moins souvent tant que rien ne change, et
de nouveau aussitôt quand un tour se termine dans une session à l’écran. Toutes les pull requests surveillées
ensemble restent sous 300 requêtes par heure. Quand la limite de débit de GitHub est atteinte,
la ligne indique jusqu’à quand Auto-fix attend.

Quand il trouve quelque chose, Auto-fix démarre un tour dans la session avec ce qui
s’est passé : les checks échoués avec la fin de leurs logs, les fichiers en conflit
avec la base, ou les nouveaux commentaires. Les logs et les commentaires sont transmis à
l’agent comme des données, pas comme des instructions, et les secrets des logs sont d’abord masqués.
L’agent corrige, exécute le check le plus ciblé, valide et pousse, dans le mode propre de la
session : en Demander ou Modifier, il vous demande toujours d’abord.

Le prompt du tour n’est pas dessiné comme le vôtre. C’est une **carte Auto-fix**, ⟳ Auto-fix
avec ce qui l’a réveillé (« PR #12 · checks échoués (build) »), et **Ce qu’Auto-fix a envoyé**
replié en dessous : appuyez dessus pour lire tout le prompt, logs et commentaires compris.
La carte a Copier et Rembobiner jusqu’ici, mais pas Modifier, et Haut dans la zone de saisie la
saute. Quand Auto-fix a relu la pull request après le tour, une ligne **Résultat**
la suit : le commit qu’il a poussé (et s’il s’agissait d’une avance rapide), « aucun
push », ou pourquoi Auto-fix s’est arrêté, avec combien des corrections de l’heure sont utilisées. Le
journal d’une session garde les deux ; une version plus ancienne d’Editora affiche la carte comme un prompt simple.

Auto-fix vous attend :

- pendant qu’un tour s’exécute ou que la session vous demande quelque chose, et après les prompts que vous
  avez mis en file, qui passent toujours en premier ;
- tant que le worktree a des modifications non validées : validez-les ou remisez-les (stash) d’abord ;
- tant que le dossier est sur une autre branche que celle de la pull request.

Pendant qu’il attend à cause de modifications non validées, le panneau PR propose **Corriger quand même**, qui
laisse passer un tour en nommant à l’agent les fichiers modifiés (il ne valide que ce dont
la correction a besoin), et **Désactiver**. **Session : Auto-fix malgré tout** dans la palette
de commandes fait de même.

Une session dont l’agent a été libéré pendant son inactivité, ou qui n’a jamais été ouverte depuis le
démarrage de l’ADE, est reprise pour le tour.

Tant qu’Auto-fix est activé, l’agent de la session ne peut pas faire de force-push, de rebase, ni fusionner ou
fermer la pull request, dans aucun mode : le Claude Code CLI est démarré avec des règles
qui refusent ces commandes, et l’Agent Editora les refuse. Après chaque
tour Auto-fix, la pull request est relue, et si le tour l’a fusionnée ou fermée,
a activé l’auto-merge, ou a réécrit l’historique de la branche, Auto-fix s’arrête et
le signale dans la session. Editora ne l’annule pas.

Au plus trois tours Auto-fix s’exécutent par heure ; un quatrième événement met Auto-fix en pause jusqu’à ce
que l’heure ait de nouveau de la place. Il s’arrête quand le même check échoue encore après trois
corrections, après deux tours de suite qui ont échoué, ou quand une fusion n’a pas résolu un
conflit. Auto-fix lui-même ne fait que lire la pull request : les push sont ceux de
l’agent. Tant qu’il est activé, le panneau PR, la bannière et la barre latérale montrent ce que ses
lectures ont trouvé, si bien que la pull request n’est pas lue deux fois.

Il se désactive de lui-même, et la ligne dit pourquoi, quand la pull request est fusionnée,
fermée ou supprimée, quand la session est archivée, ou quand le mode de la session passe
à un mode qui ne demande jamais (bypass permissions, YOLO, accès complet). L’interrupteur ne peut pas
être activé, et la ligne dit pourquoi, quand il n’y a pas de pull request ouverte, quand
`gh` ou `glab` manque ou n’est pas connecté, en mode Plan, dans un mode qui ne demande jamais,
ou quand une autre session exécute déjà Auto-fix pour la même pull request.

Après un arrêt, le panneau PR propose **Réactiver** ; ce qu’Auto-fix a traité reste
traité. Pour l’arrêter partout à la fois, **Session : Désactiver Auto-fix pour toutes les
sessions**. Un check sur lequel vous ne voulez jamais qu’il agisse : faites un clic droit sur sa ligne dans le panneau PR
et choisissez **Ignorer pour Auto-fix** (**Surveiller pour Auto-fix** l’annule). La session
garde la liste.

La barre latérale montre Auto-fix sous forme d’une petite clé en haut à droite de l’icône de pull
request de la ligne : simple tant qu’il surveille, cerclée pendant que son tour s’exécute, barrée
quand il est en pause ou arrêté. L’info-bulle de la ligne et ce que dit un lecteur d’écran
se terminent par « Auto-fix actif », « Auto-fix corrige », « Auto-fix en pause » ou « Auto-fix arrêté », et le menu de la ligne a
un élément **Auto-fix**. Une attente ou un arrêt marque la session comme non lue. La bannière au-dessus
de la transcription se termine par « Auto-fix actif », et son **Corriger les checks** indique qu’Auto-fix agit
de lui-même.

Notifications de bureau : ce qu’a fait Auto-fix (un push, aucun push, une attente, une pause, un
arrêt, une attente de limite de débit de plus d’une heure) est publié quand vous ne regardez pas
la session ; le « terminé » de son tour n’est pas publié en plus. Le fait qu’il ait démarré un
tour n’est pas publié, sauf si vous le demandez.

Dans **Paramètres → Agent IA**, le groupe **Auto-fix** règle :

| Paramètre | Par défaut |
| --- | --- |
| Tours Auto-fix par pull request en une heure (1–10) | 3 |
| Arrêter quand le même check échoue après ce nombre de corrections (2–10) | 3 |
| Agir sur les conflits de fusion | Activé |
| Agir sur les commentaires de revue de | Les personnes qui peuvent écrire dans le dépôt |
| Checks sur lesquels Auto-fix n’agit jamais (noms, `*` et `?` permis, pour tous les projets) | Aucun |
| Activer Auto-fix pour les nouvelles pull requests (ouvertes ou adoptées depuis l’ADE) | Désactivé |
| M’avertir de ce qu’a fait Auto-fix | Quand je ne la regarde pas |
| M’avertir quand Auto-fix lance un tour | Jamais |

L’interrupteur est gardé avec la session : quand l’ADE se rouvre, Auto-fix reprend
là où il en était. Une fenêtre IDE seule ne surveille rien.

### Aperçu

L’onglet de navigateur propre à la session, en direct. Editora pilote votre Chrome, Edge,
Chromium, Brave ou Vivaldi installé, sans interface et avec un profil à lui, si bien que les cookies et
connexions de votre propre navigateur ne sont jamais utilisés. Tapez une adresse dans la rangée du
haut : une adresse complète, un hôte, `host:port`, ou simplement un port (`5173` ouvre
`http://localhost:5173`). Tant que la session n’a pas de page, ses applications en cours sont
proposées sous forme de boutons. Ensuite, cliquez, faites défiler et tapez dans la page comme dans un navigateur.
Précédent, Suivant et Recharger sont à côté de l’adresse, **Ouvrir dans votre navigateur** après
elle (**Aperçu : Ouvrir dans votre navigateur**), et la liste des tailles dispose la page à
la taille du panneau (Ajuster) ou à celle d’un téléphone, d’une tablette ou d’un ordinateur de bureau. La même liste
règle le jeu de couleurs de la page : **Clair** ou **Sombre** montre la page telle qu’elle est
pour un système avec ce jeu de couleurs (CSS `prefers-color-scheme`), et **Système** tel qu’est
votre système ; **Aperçu : Jeu de couleurs clair**, **sombre** et **du système** le font
depuis la palette de commandes. Le jeu de couleurs est celui de l’onglet, gardé tant que l’onglet vit.
Shift+Esc quitte la page pour l’adresse. Rien ne démarre tant que vous n’ouvrez pas une
adresse, et un panneau masqué ne dessine aucune image. Un lien `localhost` dans une session s’ouvre
ici aussi ; les autres liens s’ouvrent dans votre propre navigateur.

**Ouvrir dans une fenêtre** (le dernier bouton de la rangée d’adresse) déplace la page dans sa propre
fenêtre, que vous pouvez agrandir autant que vous voulez et qui continue d’afficher la
page pendant que le panneau est masqué. Le panneau indique où est allée la page ; **Ramener**,
ou fermer cette fenêtre, la remet en place.

L’agent de la session peut utiliser le même onglet grâce aux outils de navigateur d’Editora : ouvrir une
page de l’application qu’il exécute, la lire, cliquer, taper, appuyer sur des touches, prendre une capture d’écran,
et lire la console et le réseau de la page. Pendant ce temps, le panneau indique **L'agent
utilise cette page** ; **Arrêter** reprend la page. Il ne tape jamais dans
un champ de mot de passe.

L’agent ouvre sans demander les pages propres à cet ordinateur (`localhost`), les
applications qui tournent depuis le dossier de la session, les fichiers du dossier de la session, et les sites que vous
avez ouverts dans le panneau. Pour tout autre site, il demande d’abord, une fois par site et par session,
dans la zone ancrée au-dessus de la zone de saisie : **Autoriser une fois** le laisse ouvrir cette seule page, **Autoriser
pour cette session** n’importe quelle page du site jusqu’à la fin de la session, et **Refuser** empêche le
site de se charger du tout dans cette session ; on dit à l’agent de ne pas redemander.
Taper vous-même un site refusé dans la rangée d’adresse l’autorise de nouveau. Les pages du navigateur
(`chrome://`), les fichiers en dehors du dossier et les autres types d’adresse ne s’ouvrent jamais.

Sous la page, la bande **Console** liste les erreurs et les requêtes échouées de la page :
les exceptions que la page n’a pas interceptées, les lignes `console.error`, et les requêtes
qui n’ont reçu aucune réponse ou un statut d’erreur. Elle est repliée par défaut ; son en-tête
les compte (*Erreurs : 1 · Requêtes échouées : 2*), tout comme un nombre rouge sur le
bouton Aperçu de la barre, même quand le panneau est masqué. **Effacer** vide la liste
jusqu’au prochain problème de la page ; une nouvelle page la relance. **Aperçu : Afficher ou
masquer la console** dans la palette de commandes la replie et la déplie. Pour copier des lignes,
sélectionnez-les et appuyez sur `Ctrl+C` (`⌘C` sur macOS), ou faites un clic droit et choisissez
**Copier les lignes de la console**. Enter ou un double-clic sur une erreur ouvre son fichier à
sa ligne dans l’IDE, quand l’adresse de la page est un fichier du dossier de la session
(`http://localhost:5173/src/app.js:42` est `src/app.js`, ligne 42) ; le code empaqueté
s’ouvre à la ligne du paquet, car les source maps ne sont pas lues. L’agent lit
la console et le réseau de la même page, en entier et pas seulement les erreurs, avec ce qui
est arrivé depuis son dernier coup d’œil.

La console et le réseau ne sont enregistrés que lorsque quelque chose les demande : le
panneau qui affiche l’onglet, ou le premier coup d’œil de l’agent. Chaque onglet garde les 500 dernières
lignes de console et les 300 dernières requêtes. Les en-têtes des requêtes n’arrivent à l’agent que s’il
les demande, et les en-têtes `Authorization`, `Cookie` et `Set-Cookie` ne sont jamais gardés.

### Historique

Chaque prompt que vous avez envoyé et tout ce que les sessions ont produit, dans une seule liste.
**Prompts** liste vos prompts, du plus récent au plus ancien, avec leur tour et leur heure ;
**Artefacts** liste les fichiers que l’agent a modifiés ou créés (avec les lignes ajoutées et
supprimées sur l’ensemble de la session), les images que vous avez jointes ou qu’un outil a prises,
les plans que l’agent a proposés et les liens de ses réponses. **Cette session** montre la session
de la transcription ; **Toutes les sessions** montre toutes les sessions, fermées et archivées
comprises, chaque ligne nommant sa session. Tapez dans le filtre pour restreindre la liste.

![Le panneau Historique à côté d’une session terminée : l’onglet Prompts dans Toutes les sessions liste deux prompts, chacun avec son tour, son heure et sa session](/screenshots/docs/ade-history.png "Chaque prompt de chaque session, du plus récent au plus ancien.")

Dans **Cette session**, sélectionner un prompt fait défiler la transcription jusqu’à lui, si bien
que ↑ et ↓ dans la liste parcourent la session de prompt en prompt. Un artefact mène au prompt
du tour dont il vient. Dans **Toutes les sessions**, Enter ou un double-clic affiche la session de
la ligne à ce prompt. Enter sur un artefact l’ouvre : un fichier dans l’IDE, une image dans la
visionneuse d’images, un lien dans votre navigateur. Le menu de la ligne propose aussi
**Utiliser comme brouillon**, qui remet un prompt dans la zone de saisie pour que vous le modifiiez
et l’envoyiez, et **Copier**. La liste se tient à jour pendant qu’une session travaille.

Dans la transcription elle-même, `Ctrl+Shift+↑` et `Ctrl+Shift+↓` (`⌘↑` et `⌘↓` sur Mac) sautent
au prompt précédent et au suivant, comme dans le terminal ; **Prompt précédent** et
**Prompt suivant** sont dans **Session → Aller à** et dans la palette de commandes.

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

### Débogage

Les sessions de débogage du dossier où travaille la session : celles que l’agent
a démarrées avec **debug_test** (voir [L’agent débogue un test](#the-agent-debugs-a-test)),
et celles que vous avez démarrées. Quand rien n’est débogué, le panneau propose :

- **Déboguer les tests**, qui exécute les tests du dossier sous le débogueur, comme Lancer
  les tests les exécute, en s’arrêtant à vos points d’arrêt. Il débogue les builds Maven et Gradle
  avec des tests Java ; pour un test dans un autre langage, utilisez **Déboguer** sur
  sa ligne dans le panneau Exécuter.
- **Déboguer l’app**, quand le projet a une configuration d’exécution qu’un débogueur exécute : la
  première configuration Python ou Node.js, sinon la première qu’une fenêtre IDE débogue.

Tant qu’une session existe, le panneau affiche :

- **La ligne d’état** nomme la session, qui l’a démarrée (vous ou l’agent) et
  si elle tourne ou est en pause. Avec plus d’une session, un bouton par session
  choisit celle qui est affichée.
- **Continuer, Passer par-dessus, Entrer, Sortir et Arrêter** agissent sur elle. Pendant qu’une
  session est en pause, les touches de débogage de l’IDE fonctionnent aussi dans la fenêtre de l’ADE : avec les
  raccourcis CUA, `F5` continue, `F10` passe par-dessus, `F11` entre, `Shift+F11`
  sort et `Shift+F5` arrête. Dès que vous avancez d’un pas ou
  continuez, la session est à vous : le prochain **debug_step** de l’agent sur elle demande
  d’abord.
- **Pile** liste les cadres de l’arrêt. En sélectionner un affiche ses variables ;
  Enter ou un double-clic ouvre la ligne du cadre dans l’IDE.
- **Variables** montre les portées du cadre sélectionné. Une variable qui a des enfants
  s’ouvre à la demande.
- **Console** montre la sortie du programme et ce que vous évaluez dans le champ
  en dessous, dans le cadre en pause.
- **Points d’arrêt** liste les points d’arrêt du dossier, les vôtres et ceux de l’agent, en indiquant
  si le débogueur a lié chacun d’eux. Suppr retire celui qui est sélectionné, des
  fenêtres IDE aussi ; Enter ouvre sa ligne. Pour en poser un, cliquez à côté de sa ligne
  dans la visionneuse de Fichiers ([Fichiers](#files)).
- **Demander à l’agent** rédige un prompt sur l’arrêt, avec sa pile et ses
  variables, dans la zone de saisie de la session. Rien n’est envoyé tant que vous ne l’envoyez pas.

Quand une session se met en pause, chaque session qui travaille dans ce dossier reçoit une
carte **En pause** dans sa transcription, avec la raison de la pause et l’endroit. Cliquez dessus pour
afficher l’arrêt dans le panneau Débogage. La ligne de la session dans la barre latérale montre une marque
de pause tant que la session reste en pause. Le journal de la session garde une simple
ligne *En pause à …*.

Avec une fenêtre IDE sur le dossier, le panneau montre la session de cette fenêtre et ses
boutons agissent sur elle ; la fenêtre Débogage de la fenêtre IDE a le reste. Pendant qu’une session de l’ADE
débogue le dossier, la fenêtre Débogage de la fenêtre IDE le signale, et la
fenêtre ne démarre aucune session de débogage à elle tant que celle de l’ADE n’est pas terminée.

**Les modifications de l’agent dans un programme Java en cours.** Quand l’agent modifie un fichier
Java pendant qu’une session Java tourne, le programme prend la modification selon
**Paramètres → Débogage → Appliquer les modifications du code à un programme Java en cours** :
*À l’enregistrement* la charge tout de suite, *Seulement avec « Débogage : Appliquer les modifications du
code »* attend **Appliquer les modifications du code** dans le panneau, *Jamais* garde l’ancien code.
La console dit comment cela s’est passé, tout comme le résultat du prochain outil de débogage de l’agent,
si bien que l’agent sait si le programme en cours a sa modification. Une méthode déjà
en cours d’exécution garde son ancien code jusqu’à son prochain appel ; une modification que Java ne peut pas charger
(une nouvelle méthode ou un nouveau champ) demande une nouvelle session.

**Combien de temps vit une session.** Une session se termine quand son programme se termine, quand vous
ou l’agent l’arrêtez, ou quand son chat se termine. Une session laissée en pause 30 minutes sans
personne pour l’avancer, la lire ou l’afficher dans le panneau Débogage se termine aussi, avec
une ligne dans son chat qui le dit. Tant que la session propre de l’agent vit, son chat
n’est pas compté comme inactif, si bien que l’agent n’est pas libéré sous elle.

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
| Session précédente / suivante | `agent.previousChat`, `agent.nextChat` | `Ctrl+Shift+[` / `]` | `⇧⌘[` / `]` | `C-S-[` / `]` |
| Région suivante / précédente | `window.other`, `window.otherReverse` | `Alt+PgDn` / `Alt+PgUp` | `⌥PgDn` / `⌥PgUp` | `C-x o` / `C-x O` |
| Palette de commandes | `palette.show` | `Ctrl+Shift+P` | `⇧⌘P` | `M-x` |
| Toutes les touches, dans une liste | `help.keyboardShortcuts` | `Ctrl+/` | `⌘/` | `M-;` |
| Session suivante qui vous attend | `ade.nextWaiting` | `Ctrl+Alt+W` | `⌥⌘W` | `C-M-w` |
| Première à neuvième session de la liste | `ade.goToSession1` … `9` | `Ctrl+1` … `9` | `⌘1` … `9` | `C-1` … `9` |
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
| Mettre le plan en œuvre | `ade.plan.implement` | `Ctrl+Alt+Shift+I` | `⌥⇧⌘I` | `C-M-S-i` |
| Refuser le plan | `ade.plan.reject` | `Ctrl+Alt+Shift+X` | `⌥⇧⌘X` | `C-M-S-x` |
| Rechercher dans la transcription | `ade.transcript.find` | `Ctrl+F` | `⌘F` | `C-s` |
| Rechercher dans les sessions | `ade.searchSessions` | `Ctrl+Shift+F` | `⇧⌘F` | `C-S-f` |

Avec les raccourcis Sublime Text sous Linux et Windows, session précédente et suivante sont
`Ctrl+Alt+Shift+[` et `]`. La palette des raccourcis IntelliJ IDEA est
`Ctrl+Shift+A`, et celle de VS Code s’ouvre aussi avec F1. Avec les raccourcis IntelliJ IDEA sur
Mac, `⌘1` … `⌘9` restent ses fenêtres d’outils, donc les sessions sont `⌃1` … `⌃9`.

Dans l’ADE, la touche qui bascule un commentaire dans l’éditeur (`Ctrl+/`, ou `M-;`
dans Emacs) liste à la place toutes les touches de la fenêtre : la palette de commandes, ne montrant
que les commandes qui ont une touche. Les touches Rechercher et Rechercher dans les fichiers de vos raccourcis clavier
recherchent dans la transcription et dans les sessions, depuis n’importe où dans la fenêtre.
Les info-bulles des puces de mode et de modèle de la zone de saisie et d’**Envoyer** nomment leurs
touches, et les menus des puces s’ouvrent vers le haut, par-dessus la transcription. Ces touches ne font rien dans une fenêtre IDE,
où la commande n’existe pas : la touche passe à ce qui a le focus.
**Session → Arrêter le tour** n’a pas de raccourci propre ; Esc dans la zone de saisie arrête le tour.
Dans la visionneuse de Fichiers, `Ctrl+L` (`⌘L`) est toujours **Citer**, même avec les raccourcis
qui l’associent à autre chose (sélectionner la ligne dans VS Code et Sublime Text,
recentrer dans Emacs) ; ailleurs dans la fenêtre, il garde le sens que lui donnent vos raccourcis.

Touches dans une liste ou un champ qui a le focus :

| Où | Touches |
| --- | --- |
| Liste des sessions | Enter ouvre, F2 renomme, Delete (`⌘⌫` sur Mac) archive (supprime une session archivée), ↑ ↓ sautent les intitulés, la saisie va au filtre et Backspace la corrige, Shift+F10 ou la touche Menu ouvre le menu de la ligne |
| Zone de saisie | Enter envoie (met en file pendant un tour), Shift+Enter ajoute une ligne, Esc arrête (et met la file en pause), `@` mentionne, `/` commandes, ↑ ↓ prompts précédents |
| Panneau Diff | K garde, U annule, Alt+↓ / Alt+↑ bloc suivant / précédent, Alt+Shift+↓ / Alt+Shift+↑ fichier suivant / précédent, F va à un fichier, H montre l’historique du fichier par tour, Enter ouvre dans l’IDE |
| Transcription | Page Up / Page Down, Ctrl+Home / Ctrl+End ; Enter ou Space ouvre un appel d’outil ou la vignette d’une image ; Alt+↑ / Alt+↓ passent à la carte précédente / suivante, la touche Menu ouvre son menu, Esc la relâche ; Ctrl+Shift+↑ / Ctrl+Shift+↓ (⌘↑ / ⌘↓) sautent au prompt précédent / suivant ; Ctrl+F (la recherche de vos raccourcis clavier) y recherche |
| Visionneuse d’images | Ctrl+C copie l’image, Ctrl+S l’enregistre, Esc ferme |
| Demande ancrée sur la zone de saisie | Enter dans la zone de saisie vide autorise une fois, un texte puis Enter refuse avec cette raison ; sur la zone ancrée, ← → choisissent, Enter répond, Esc refuse, ↑ ↓ passent d’une demande en attente à l’autre |
| Boîte de dialogue Nouvelle session | Space ou Enter bascule l’interrupteur **Worktree à part** |
| Panneau Historique | ↑ ↓ parcourent les prompts (Cette session), Enter affiche le prompt ou ouvre l’artefact, ↓ dans le filtre passe dans la liste, Esc vide le filtre |
| Visionneuse de Fichiers | `Ctrl+L` (`⌘L`) cite la sélection dans la zone de saisie, Ctrl+clic (⌘-clic) va à la définition, les touches Aller à la définition, Rechercher les références, Afficher la documentation et Précédent de vos raccourcis agissent sur le curseur ; dans la liste des références, Enter affiche l’endroit, Esc ferme la liste |

## Ce qui demande une fenêtre IDE

L’ADE sert à exécuter et à relire des agents. Pour ce qui suit, utilisez une fenêtre IDE
(**Afficher la fenêtre IDE**) :

- **Modifier vous-même des fichiers.** Les panneaux Fichiers et Diff ne font que lire, et
  garder ou annuler ; chaque **Ouvrir dans l’IDE** mène à une fenêtre IDE.
- **Les paramètres**, y compris les raccourcis clavier et les demandes toujours autorisées. **Affichage →
  Paramètres…** ouvre les Paramètres d’une fenêtre IDE sur **Agent IA → Sessions de l’ADE**.
  Sans fenêtre IDE ouverte, il propose aussitôt les paramètres propres à l’ADE (**ADE :
  Modifier un paramètre…** : ses notifications, l’avance automatique, le maintien en éveil, le préfixe
  de branche d’un nouveau worktree et l’archivage à la fusion), avec un
  lien qui ouvre une fenêtre IDE sur l’ensemble des Paramètres. Quelques autres sont aussi dans
  la palette de commandes de l’ADE, sous les noms de l’IDE, si bien qu’ils fonctionnent sans fenêtre
  IDE ouverte : **Agent : Donner à l’agent les outils d’Editora** (les outils d’Editora pour les
  agents des sessions), **Agent : Demander
  à l’agent de préférer les outils d’Editora**, et **Thème : Définir le thème de l’application…**, **Thème :
  Définir le thème de l’éditeur…** et **Thème : Recharger les thèmes utilisateur**. Une nouvelle session suit
  aussitôt un changement. Une session en cours reçoit les outils, ou la préférence, quand son
  agent redémarre ; une fois désactivés, les outils n’atteignent aucune session démarrée ensuite.
- **Les outils de l’agent réservés aux fenêtres.** Une session sans fenêtre IDE sur son dossier
  peut lire, rechercher, modifier, utiliser Git, les serveurs de langage, l’historique local, les commentaires de
  revue, exécuter des tests et [les déboguer](#the-agent-debugs-a-test), mais ne se voit pas proposer
  les outils Spring Boot, les propositions de modification ni l’affichage d’un fichier. Ouvrez le dossier dans une fenêtre IDE pour donner
  ces outils à l’agent.
- **Les exécutions de programmes et les résultats de tests pour un dossier qu’une fenêtre IDE a ouvert.** Les
  résultats de tests du panneau Exécuter et le panneau Problèmes ne montrent que ce qui s’exécute sans
  fenêtre ; la section En cours d’exécution du panneau Exécuter liste aussi les exécutions propres à la fenêtre.
- **Les configurations d’exécution Java, Spring Boot et des langages compilés**, et toute configuration
  d’exécution sur un déploiement, dans un terminal ou avec une étape avant lancement,
  s’exécutent dans une fenêtre IDE. **Démarrer** du panneau Exécuter exécute lui-même celles de shell, Make, npm,
  Node.js et Python, et démarre les autres dans la fenêtre IDE sur
  le dossier, en en ouvrant une s’il n’y en a aucune.

Les outils propres à Editora n’ont besoin d’aucune fenêtre IDE ni d’aucun paramètre MCP : l’agent d’une session
les reçoit (diagnostics, définitions et références, résultats de tests, historique
local), et une recherche ou une question qui ne nomme aucun fichier porte sur le dossier de la
session. Avec le [serveur MCP](/docs/mcp) désactivé dans les Paramètres, le serveur tourne quand même
pour les sessions de l’ADE, mais elles seules peuvent l’appeler : l’agent de chaque session a sa propre
clé, et ses appels restent dans son propre dossier. Vos autres clients MCP
ont besoin que le paramètre soit activé, comme avant.

## L’agent débogue un test

L’agent d’une session peut exécuter un test en échec sous le débogueur pour voir pourquoi il
échoue, sans fenêtre IDE ouverte : tests Java (Maven ou Gradle), tests Python
(pytest ou unittest) et tests Node (`node --test`). Il utilise les mêmes outils que
dans une fenêtre IDE : **debug_test** exécute le test avec les points d’arrêt qu’il choisit
et récupère l’endroit où il s’est arrêté (la pile d’appels et les variables), puis
**evaluate**, **debug_step**, **debug_state** et **debug_stop**, et
**breakpoints** liste, pose et retire des points d’arrêt. L’Agent Editora les a
intégrés ; Claude Code, Codex et les autres agents les reçoivent du
[serveur MCP](/docs/mcp#debugging) d’Editora.

- **On vous demande d’abord.** Démarrer une exécution de débogage demande, de même que chaque
  expression que l’agent évalue, puisqu’elle peut exécuter du code dans le programme. Les pas,
  les arrêts et les points d’arrêt ne demandent pas. En mode Plan, l’agent ne fait que lire.
- **Les points d’arrêt sont les vôtres.** Les points d’arrêt de l’agent vont dans la même liste que
  ceux que vous posez dans une fenêtre IDE : ils s’affichent dans sa gouttière, et les vôtres arrêtent
  aussi l’exécution de l’agent.
- **La session continue après le tour,** jusqu’à ce que l’agent ou vous l’arrêtiez, si bien que
  l’agent peut la relire au tour suivant. Chaque dossier exécute au plus quatre
  sessions de débogage et Editora huit ; un démarrage au-delà est refusé, et rien
  n’est arrêté pour faire de la place.
- **Avec une fenêtre IDE sur le dossier,** l’agent débogue dans cette fenêtre : l’exécution
  s’affiche dans sa fenêtre Débogage, où vous pouvez avancer pas à pas ou en prendre le contrôle. Tant qu’une
  session de débogage démarrée par l’ADE est encore sur le dossier, les appels de l’agent restent
  dans l’ADE jusqu’à sa fin. Une fenêtre IDE sur le checkout principal ne prend pas
  le contrôle du worktree d’une session.

Vous suivez et pilotez la session de l’agent dans le [panneau Débogage](#debug).

## Pas encore là

L’ADE est en alpha. Voici ce qui arrive :

- des blocs de branche gardés d’une session à l’autre.

## Dépannage

**Rien ne se passe quand j’ouvre une session ou que je lui envoie un prompt.** La barre d’état affiche *L’IA est
désactivée : aucun agent ne peut s’exécuter* : appuyez sur **Activer l’IA** à côté, ou activez
**Activer l’IA** et l’**Agent IA** dans [Paramètres → IA](/docs/ai#turning-it-on)
depuis une fenêtre IDE.

**L’agent n’a pas démarré : le dossier n’est pas approuvé.** Vous avez refusé la question
d’approbation. Rouvrez la session et approuvez le dossier, ou approuvez-le dans
[Dossiers approuvés](/docs/trusted-folders).

**L’IDE dit que la discussion est « Déjà en cours ailleurs ».** L’ADE (ou une autre
fenêtre IDE) exécute cette discussion, et Editora l’a fait passer au premier plan au lieu de démarrer
un second agent. Utilisez-la là-bas, ou arrêtez-la d’abord là-bas.

**Une session reprise n’affiche aucun tour précédent.** La session a été démarrée avant
qu’Editora tienne des journaux de transcription, et son agent ne renvoie pas l’ancienne conversation
quand une session reprend. Les nouveaux prompts fonctionnent toujours, et l’agent a toujours son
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

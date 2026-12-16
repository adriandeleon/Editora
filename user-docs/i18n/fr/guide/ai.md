---
title: Assistance IA
description: "Des actions IA ponctuelles et un agent de code intégré, avec l’API Anthropic, un modèle local compatible OpenAI, le fournisseur de l’Agent Editora, Codex ou le Claude Code CLI. Désactivé par défaut."
source: 084558b7a2a6
---

Editora propose une IA facultative, **désactivée par défaut** et que vous configurez à votre guise. Elle
se compose de deux parties : des actions ponctuelles rapides, et un agent intégré complet.
Pour faire tourner plusieurs discussions d’agent côte à côte, chacune dans son propre worktree, il y
a aussi l’[ADE](/docs/ade), une fenêtre construite autour des sessions d’agent (alpha).

## L’activer

1. Activez **Activer l’IA** dans **Paramètres → IA** (ou `view.toggleAiEnabled`). Cet
   interrupteur général commande tout ce qui se trouve sur cette page : tant qu’il est désactivé, toutes les fonctions
   d’IA sont désactivées, quel que soit leur propre paramètre.
2. Activez la partie que vous voulez : les **Actions IA** (`view.toggleAi`), l’**Agent
   IA** (`view.toggleAgent`), ou les deux.
3. Pour les actions IA, choisissez un [fournisseur](#providers), donnez-lui une clé ou un
   point de terminaison, et appuyez sur **Tester la connexion** sur la page Actions IA (ou exécutez
   **IA : Tester la connexion**, `ai.testConnection`). Pour l’agent, installez un agent ACP
   et vérifiez sa commande dans Paramètres → Agent IA.
4. La complétion en ligne a son propre interrupteur dans Actions IA
   (`view.toggleAiCompletion`) et reste désactivée tant que vous ne l’activez pas.

### Le menu IA

Tant que l’interrupteur général est activé, la barre de menus comporte un menu **IA**, entre Outils
et Fenêtre ; désactivez l’IA et le menu disparaît. Il rassemble ce qui est sinon
réparti entre la palette et les menus contextuels. Les entrées dont vous vous servez tous les jours
sont au premier niveau ; le reste est un niveau plus bas :

- l’**Agent IA** : l’ouvrir, démarrer une session, aller à la discussion, ajouter la
  sélection au prompt, lui demander de corriger le problème au curseur, l’arrêter ;
  **Discussions** contient la reprise d’une session, la liste des discussions, la discussion suivante et
  précédente, les discussions dans un worktree, la copie de la dernière réponse, l’affichage de chaque étape et
  la disposition agent ;
- les **Actions IA** sur le code au curseur (Expliquer, Relire, Corriger, Expliquer
  l’erreur, Suggérer un nom), avec **Modifier avec l’IA** pour celles qui le changent
  (Réécrire, Simplifier, Convertir, Ajouter des types, Ajouter la documentation, Générer des tests) et
  **Générer avec l’IA** pour celles qui écrivent quelque chose ailleurs : un message de
  commit, une description de pull request, une regex, une commande shell ;
- **Revoir avec l’agent** (Revoir les modifications, Depuis la dernière relecture, Non validées,
  Branche, et Envoyer les commentaires de revue à l’agent), **Modifications de l’agent dans le fichier**, et
  **Annuler le tour**, pour ce qu’un agent a modifié ;
- l’interrupteur général de l’IA, et trois sous-menus de paramètres, chacun avec l’interrupteur de sa partie
  en haut : ceux de l’agent, ceux du fournisseur des actions IA (avec la complétion
  en ligne), et le **serveur MCP** et la connexion Claude Code qu’utilisent les agents
  externes.

Une entrée dont la partie est désactivée est grisée, et son info-bulle nomme l’interrupteur qui
l’active.

![Paramètres sur la page IA : l’interrupteur général Activer l’IA activé, avec sa description, et les pages Agent IA et Actions IA listées sous IA dans la barre latérale](/screenshots/docs/settings-ai.png "Paramètres → IA : l’interrupteur général de toutes les fonctions d’IA.")

## Actions IA

Elles appellent directement le modèle (en streaming) et s’activent dans **Paramètres → Actions
IA** :

| Action | Commande |
| --- | --- |
| Générer un message de commit à partir du diff indexé | `ai.generateCommitMessage` |
| Expliquer la sélection (dans un nouveau tampon Markdown) | `ai.explainSelection` |
| Réécrire la sélection selon une instruction (annulable) | `ai.rewriteSelection` |
| Corriger la sélection, ou le problème sous le curseur, à partir des diagnostics du serveur de langage (annulable) | `ai.fixSelection` |
| Simplifier la sélection sans changer ce qu’elle fait (annulable) | `ai.simplifySelection` |
| Ajouter des annotations de type, des indications de type ou des annotations de nullité (annulable) | `ai.addTypes` |
| Convertir la sélection : style fonctionnel, boucles simples, async/await, JSON, YAML, ou une cible que vous tapez (annulable) | `ai.convertSelection` |
| Écrire le commentaire de documentation de la sélection et l’insérer (annulable) | `ai.addDocs` |
| Écrire des tests unitaires pour la sélection dans un nouvel onglet | `ai.generateTests` |
| Relire la sélection à la recherche de bogues (dans un nouveau tampon Markdown) | `ai.reviewSelection` |
| Expliquer le problème sous le curseur, ou une erreur ou une trace de pile sélectionnée | `ai.explainError` |
| Suggérer des noms pour le symbole sous le curseur, puis le renommer | `ai.suggestName` |
| Écrire une expression régulière à partir d’une description, dans la barre de recherche | `ai.regexFromDescription` |
| Écrire une commande shell à partir d’une description, à l’invite du terminal | `ai.shellCommandFromDescription` |
| Rédiger la description d’une pull request à partir du diff de la branche | `ai.generatePrDescription` |
| Arrêter la génération en cours | `ai.cancel` |
| Tester la connexion au fournisseur | `ai.testConnection` |

**Réécrire la sélection** et **Générer le message de commit** placent le texte du modèle dans
votre travail : ils n’appliquent donc une réponse que lorsqu’elle est **complète**. Une réponse
coupée à la limite de sortie du modèle, terminée parce que la connexion s’est fermée, revenue
vide ou refusée est écartée, et la barre d’état indique laquelle. Une
réécriture est aussi écartée si le texte sélectionné a changé pendant que la réponse était
générée. Expliquer
écrit dans un tampon à lui : une explication partielle est donc conservée et marquée comme
incomplète.

Réécrire refuse une sélection de plus de 120 000 caractères au lieu d’en envoyer
une partie, parce que la réponse remplace toute la sélection. Corriger, Simplifier, Ajouter
des types et Convertir sont Réécrire avec une instruction intégrée : les mêmes règles
s’appliquent donc à eux.

La barre flottante au-dessus d’une sélection propose **Expliquer** et **Réécrire**, et un
menu **Plus** avec le reste. Le sous-menu contextuel **Actions IA** de l’éditeur
les liste toutes. Les actions qui modifient le texte sont absentes d’un tampon en
lecture seule.

- **Corriger** sans sélection prend les lignes du problème sous le curseur. Elle
  transmet au modèle les messages du serveur de langage pour ces lignes ; sans
  serveur, elle demande au modèle de trouver lui-même les bogues. C’est aussi la dernière entrée des
  correctifs rapides (**Alt+Enter**, ou l’ampoule) sur une ligne qui a un problème,
  et l’ampoule s’affiche sur une telle ligne même quand le serveur n’a pas de correctif
  à lui. Survoler un problème affiche les liens **Corriger avec l’IA** et **Expliquer** sous son
  message ; l’info-bulle reste pendant que le pointeur s’y déplace.
- **Ajouter la documentation** écrit le commentaire de documentation qu’utilise le langage (Javadoc, JSDoc, KDoc,
  `///`, etc.) et l’insère au-dessus de la première ligne de la sélection, à son
  indentation. En Python, la docstring va à l’intérieur de la définition, sous sa
  première ligne.
- **Générer des tests** ouvre un nouvel onglet non enregistré, nommé comme le fichier de test
  (`FooTest.java`, `test_foo.py`, `foo.test.ts`, `foo_test.go`). Enregistrez-le là où
  se trouvent vos tests.
- **Suggérer un nom** propose cinq noms dans un sélecteur. Celui que vous choisissez va dans
  l’invite **Renommer** du serveur de langage, si bien que chaque utilisation change. Là où aucun serveur
  ne sait renommer, le nom est copié dans le presse-papiers à la place.
- **Regex à partir d’une description** (aussi le bouton IA au bout des options de la
  barre de recherche) place le motif dans la barre de recherche avec les expressions régulières activées. Un motif qui ne compile pas est copié dans le presse-papiers
  à la place, et la barre d’état le signale.
- **Commande shell à partir d’une description** (aussi le bouton IA à côté du
  **+** du terminal, et le menu contextuel du terminal) tape la commande à
  l’invite du terminal mais ne l’exécute pas ; vérifiez-la et appuyez sur **Enter**. Si aucun terminal n’est
  prêt, elle en ouvre un et place la commande dans le presse-papiers.
- **Rédiger la description de la pull request** ouvre **Créer une pull request** avec la
  description en cours de rédaction. Dans ce formulaire, **Rédiger avec l’IA** sous
  *Description* fait la même chose à tout moment. Elle remplace ce que contient la zone de
  description.

Le haut de la page **Actions IA** comporte une pastille d’état qui indique si le
fournisseur répond : un *Connecté* vert, ou un *Ne fonctionne pas* rouge avec la raison.
Ouvrir les Paramètres n’envoie aucune requête. Editora ne vérifie que pendant que la page Actions IA
est affichée, avec une toute petite requête, et réaffiche un résultat des trois dernières
minutes au lieu de demander deux fois. **Tester la connexion** à côté de la pastille
vérifie toujours à nouveau. Tant que **Activer l’IA** ou **Actions IA** est désactivé, la pastille est
grise et nomme l’interrupteur désactivé, les lignes de la page sont grisées, et une note
indique quel interrupteur activer.

Il y a aussi la **complétion en ligne** : après une pause dans la frappe, une suggestion fantôme
discrète d’une ligne apparaît au curseur, et **Tab** l’accepte. Elle utilise son propre modèle
rapide (par défaut `claude-haiku-4-5`), distinct du modèle des actions (par défaut
`claude-opus-4-8`).

## Agent IA

L’**Agent IA** est une discussion avec un agent de code intégré via
l’[Agent Client Protocol](https://agentclientprotocol.com) (ACP). Par défaut, c’est
l’adaptateur `claude-agent-acp` de Claude Code, mais tout agent ACP fonctionne
(Paramètres → Agent IA). L’agent est un **outil externe installé par l’utilisateur, jamais
fourni avec Editora**. Chaque client a une carte avec sa commande et une ligne qui indique s’il
est présent, par exemple *claude-agent-acp: found (/usr/local/bin/claude-agent-acp)*
ou *gemini: not found* ; la carte du client utilisé est marquée **Utilisé**.

Choisissez un client dans la liste **Client agent actif**. Huit sont des outils externes
avec leur propre carte, où le champ de commande remplace la commande par défaut ;
le neuvième, l’[Agent Editora](#editora-agent), est intégré.

| Client | Commande par défaut |
| --- | --- |
| Claude Code | `claude-agent-acp` (l’adaptateur ACP : `npm install -g @agentclientprotocol/claude-agent-acp`) |
| Claude Code CLI (votre abonnement Claude) | `claude`, le programme officiel lui-même : voir [Claude Code CLI](#claude-code-cli) |
| Gemini CLI | `gemini --acp` |
| GitHub Copilot CLI | `copilot --acp` |
| Codex CLI | `codex-acp` (l’adaptateur ACP : `npm install -g @agentclientprotocol/codex-acp @openai/codex`, puis `codex login`) |
| Qwen Code | `qwen --acp` |
| OpenCode | `opencode acp` |
| LM Studio / Bionic (OpenCode) | `opencode acp`, dirigé vers le modèle et le point de terminaison d’API local définis pour LM Studio / Bionic sur la page Actions IA |
| Agent Editora | aucune : il s’exécute dans Editora |

L’adaptateur de Claude Code a été renommé, et Editora ne lance plus que la nouvelle commande, `claude-agent-acp`. L’ancienne, `claude-code-acp`, ne reçoit plus de mises à jour et n’est plus lancée à sa place : si un chat indique qu’il n’a pas pu démarrer l’adaptateur de Claude Code, installez le paquet indiqué plus haut.

- Tant que le [serveur MCP](/docs/mcp) est activé, chaque nouvelle session reçoit aussi
  **les propres outils d’Editora** : vos fichiers ouverts, des modifications que vous pouvez annuler ou approuver,
  les diagnostics, la recherche, les définitions et références, les commentaires de revue, les résultats
  de tests et l’état du débogage. L’agent démarre pour cela `editora mcp` d’Editora,
  et vous demande avant chaque action comme pour ses autres outils. **Paramètres → Agent
  IA → Donner à l’agent les outils d’Editora** désactive cela ; le changement s’applique à la
  session suivante. Les discussions de l’[ADE](/docs/ade) les reçoivent aussi, sans fenêtre d’IDE ouverte.
- Ses lectures de fichiers voient le texte **non enregistré** de vos tampons ouverts.
- Ses modifications des fichiers ouverts s’appliquent comme des **modifications de tampon annulables** que vous relisez et
  enregistrez.
- Une écriture dans un fichier qui **n’est pas ouvert** va sur le disque. Le texte précédent du fichier
  est d’abord enregistré dans l’[historique local](/docs/local-history)
  (une ligne nommée *Avant une modification par l’agent IA*), et l’écriture est refusée si cette copie
  ne peut pas être faite. Avec l’Historique local désactivé, l’écriture a lieu sans copie.
  Le fichier conserve son encodage, sa marque d’ordre des octets et ses fins de ligne.
- Il **ne peut pas remplacer un texte qu’il n’a pas vu**. Une écriture est refusée quand le fichier
  ou le tampon a changé depuis la dernière lecture de l’agent, y compris le texte que vous avez tapé
  entre-temps ; l’agent est invité à relire le fichier.
- Une action qui demande une autorisation fait l’objet d’une question dans la transcription, sous forme de carte
  orange : ce que l’agent veut faire et, pour une modification de fichier, ses premières lignes
  (**Afficher toute la modification** montre le reste). Choisissez la durée de la réponse :
  **Autoriser une fois**, **Autoriser pour cette session** (jusqu’à la fin de la session de l’agent ;
  les autres discussions demandent toujours) ou **Toujours autoriser dans ce projet**. Une ligne sur la
  carte indique ce que couvre une réponse retenue : pour une commande, le programme et sa
  sous-commande (*commandes commençant par « git status »*, jamais `git push`) ; pour une
  modification, les modifications des fichiers de ce projet. Une commande qui exécute un shell ou un
  interpréteur, ou qui enchaîne, utilise un tube, redirige ou substitue, est retenue
  pour ce texte exact et seulement pour la session. Une modification hors du projet ou
  dans les propres paramètres d’Editora fait l’objet d’une question à chaque fois. Refuser, ou **Esc**,
  refuse cette fois ; un refus n’est jamais retenu, sauf si vous choisissez la propre réponse
  « jamais » de l’agent.
- Tab atteint les réponses de la carte ; **↑** et **↓** passent de l’une à l’autre, **Enter**
  répond et **Esc** refuse. De n’importe où, **Agent : Autoriser**
  (`agent.permission.allow`), **Agent : Autoriser pour cette session**
  (`agent.permission.allowAlways`) et **Agent : Refuser**
  (`agent.permission.reject`) y répondent ; « Toujours » ne se choisit que sur la
  carte. La carte ne prend jamais le focus clavier : ce que vous tapez dans
  l’éditeur y reste, et pendant un instant après son apparition, les clics, les touches et
  les commandes n’y répondent pas. Une demande encore ouverte à la fin du tour se ferme
  sans réponse. La barre d’état indique quand une demande attend.
- **Paramètres → Agent IA → Demandes toujours autorisées** liste chaque réponse « Toujours autoriser
  dans ce projet » avec son projet ; **Retirer** (ou le menu contextuel de la ligne) en annule une,
  et l’agent demande à nouveau.
- Dans un dossier de projet que vous n’avez pas approuvé, le premier prompt vous demande
  d’approuver d’abord le dossier, comme le font les serveurs de langage et les builds : un agent peut charger
  les propres paramètres du dossier à son démarrage (Claude Code exécute les hooks de son
  `.claude/settings.json`). Rien ne démarre si vous refusez.
- Il travaille dans le projet ouvert dans sa propre fenêtre : ce dossier est celui où il
  s’exécute, et ses lectures et écritures de fichiers y sont confinées. Sans projet,
  le dossier est celui du fichier actif. Sans l’un ni l’autre, l’agent reçoit un nouveau
  dossier vide à lui, que vous seul pouvez ouvrir et qui est supprimé à la fin de
  la session ; il ne démarre jamais dans votre dossier personnel. Il ne peut jamais
  toucher à la configuration d’Editora, ni aux métadonnées de gestion de versions comme
  `.git/`, et il peut lire mais pas écrire le propre dossier `.editora/` du projet
  (ses commandes de serveurs de langage, ses configurations d’exécution partagées et ses revues).
- Quand le projet de la fenêtre change (par exemple, si les projets sont désactivés),
  la session se termine et le panneau le signale. Le prompt suivant démarre une nouvelle session
  dans le nouveau dossier, en demandant d’abord si ce dossier n’est pas approuvé.
- Dans un [gros fichier sans annulation](/docs/undo-history#files-without-undo), une
  modification de l’agent est précédée d’une copie dans l’Historique local, ou refusée quand aucune ne peut être
  faite.
- Les réponses s’affichent au fil du streaming. Les images distantes d’une réponse ne sont pas chargées ; le
  texte alternatif et l’URL s’affichent à la place.
- Chaque prompt démarre un tour, marqué **Vous**, avec en dessous le fichier et la ligne que l’éditeur
  a envoyés avec lui.
- Chaque appel d’outil de l’agent est une carte d’une ligne : une icône pour son type
  (lecture, recherche, modification, exécution, récupération), son titre et son état, qui change
  pendant l’exécution et se termine par ✓ ou ✗ et la durée. Cliquez sur la carte, ou
  appuyez sur Enter ou Space dessus, pour l’ouvrir : elle liste les fichiers que l’appel a touchés,
  chacun avec un lien vers le fichier à sa ligne, et ce que l’appel a renvoyé. Un appel qui
  a échoué s’ouvre tout seul. Un appel encore en cours à la fin du tour est marqué
  arrêté.
- Ce que l’agent pense avant de répondre (les modèles qui envoient leur raisonnement,
  comme le reasoner de DeepSeek) est une ligne fermée, *Réflexion…* pendant qu’il arrive
  et *A réfléchi pendant 4 s* ensuite. Ouvrez-la pour le lire.
- La transcription suit le texte le plus récent à mesure qu’il arrive. Seul un défilement vers le haut
  de votre part (la molette, la barre de défilement ou Page Up) l’interrompt : elle reste alors
  là où vous lisez, et **↓ Aller à la fin**, un défilement jusqu’en bas ou
  l’envoi d’un prompt la fait de nouveau suivre la fin.
- Un appel qui modifie des fichiers montre la modification : l’en-tête de sa carte indique combien de
  lignes il a ajoutées et supprimées et, pour l’Agent Editora, les erreurs et
  avertissements que signale ensuite le serveur de langage dans ces fichiers (*Aucun problème*,
  *2 erreurs*). Ouvrez la carte pour voir les premières lignes modifiées de chaque fichier.
- Un tour qui a modifié des fichiers se termine par une barre : combien de fichiers, les lignes ajoutées
  et supprimées, un lien vers chaque fichier, **Examiner** (les fichiers d’avant le tour
  face à maintenant, dans un seul onglet de diff) et **Annuler** (les remet en place, après confirmation).
- Au-dessus du prompt, des puces montrent ce qui l’accompagne. La première nomme le fichier et la
  ligne (ou les lignes sélectionnées) que l’éditeur envoie comme contexte ; son × retire le
  contexte du prochain prompt seulement. **@ Ajouter du contexte**, ou taper `@`, ouvre
  une liste pour en joindre davantage : la sélection, les problèmes du fichier actif ou de
  tous les fichiers ouverts, les modifications Git par rapport à `HEAD`, et des fichiers et
  symboles du projet tirés de l’[index du projet](/docs/code-navigation#go-to-symbol-in-project). Up et Down se déplacent dans la liste,
  Enter ou Tab joint l’élément, Esc la ferme. Un fichier ou un symbole est envoyé sous forme de lien
  que l’agent lit ; la sélection, les problèmes et les modifications Git sont envoyés sous forme de texte.
- **📎 Joindre des fichiers** ajoute au prompt des fichiers de n’importe où sur le disque ; vous pouvez
  aussi déposer des fichiers sur le panneau, ou les coller (ou une capture d’écran) dans le
  prompt. Une image s’affiche sous forme de vignette au-dessus du prompt (cliquez dessus pour la voir en entier, × la retire) ; tout autre fichier, sous forme de puce. Un fichier texte accompagne le prompt sous forme de texte
  (jusqu’à 256 Ko) ; une image (PNG, JPEG, GIF, WebP, jusqu’à 5 Mo) part comme image
  vers un agent qui lit les images, comme Claude Code. Un fichier trop
  gros, qui n’est pas du texte, ou une image pour un agent qui ne lit pas les images (les
  modèles DeepSeek de l’Agent Editora ne le font pas) n’est pas envoyé, et la transcription
  le signale. Une capture d’écran collée est enregistrée dans un fichier temporaire privé, supprimé
  à la fermeture d’Editora.
- Taper `/` au début du prompt liste des commandes : `/new`, `/model`,
  `/mode`, `/agent`, `/history`, `/review`, `/undo`, `/copy`, et les commandes
  que propose l’agent (la commande propre à un agent est tapée pour que vous l’envoyiez).
- Up au début du prompt rappelle les prompts que vous avez envoyés dans cette discussion
  (ceux d’une discussion rouverte aussi) ; Down à la fin revient en avant, jusqu’à ce que vous
  étiez en train d’écrire.
- Arrêtez un tour (Esc, **Arrêter** ou **Agent : Arrêter**) et son prompt revient dans la
  zone de saisie, avec ce qui était joint, pour que vous puissiez le modifier et le renvoyer.
  Il ne remplace pas ce que vous avez commencé à écrire. Un prompt qui n’a pas pu
  être envoyé (le dossier n’est pas approuvé, ou l’agent est désactivé) revient de la
  même façon.
- Le prompt suit les touches d’édition de votre jeu de raccourcis, comme les autres invites : avec le
  jeu de raccourcis Emacs, C-a, C-e, C-f, C-b, M-f, M-b, C-d, C-k, M-d, C-y et les autres.
  C-n et C-p se déplacent dans la liste @ et / et parcourent les prompts que vous avez envoyés, comme Down
  et Up ; C-g ferme la liste ; C-y colle des fichiers ou une image comme le fait Ctrl+V.
- Un prompt envoyé pendant qu’un tour s’exécute attend sous forme de puce **Ensuite :** et est envoyé à
  la fin du tour ; son × le retire. Envoyez-en d’autres et chacun attend avec sa propre
  puce : ils partent un tour à la fois, dans l’ordre où vous les avez envoyés.
- Backspace dans un prompt vide retire la dernière puce jointe. Tab atteint
  chaque bouton de la zone de saisie (le × des puces, **@ Ajouter du contexte**, **📎 Joindre des
  fichiers**) et, dans la transcription, le bouton **Copier** d’une réponse et les boutons **Insérer** et **Nouvel onglet**
  d’un bloc de code, qui s’affichent pendant que le clavier est dessus.
- Dans un panneau ancré étroit, le modèle et ce que la session a consommé passent sur une ligne à
  part sous les boutons.
- L’en-tête affiche le titre de la session (son premier prompt). Sous le prompt
  se trouvent le mode, le modèle, ce que la session a consommé et coûté, et une barre indiquant
  le remplissage de la fenêtre de contexte du modèle (orange au-delà de 70 %, rouge au-delà de 90 %).
- Un bloc de code d’une réponse a **Insérer** (place le code au curseur de
  l’éditeur actif, en remplaçant la sélection, en une seule modification annulable) et **Nouvel
  onglet** (l’ouvre dans un nouvel onglet non enregistré, coloré selon son langage) à côté de
  son bouton Copier.
- Pendant qu’un tour s’exécute, la barre d’état indique ce que fait l’agent (*Agent :
  Read Foo.java*) ; elle devient orange pendant que l’agent attend votre réponse.
  Cliquez dessus pour afficher le panneau.
- On peut solliciter l’agent depuis l’endroit où se trouve le problème : **Corriger avec l’Agent IA** sur une
  ligne de la fenêtre Problèmes, **Agent : Corriger le problème au curseur**
  (`agent.fixProblemAtCaret`) dans l’éditeur, et **Demander à l’Agent IA la cause de cet
  échec** sur un test en échec dans Résultats des tests (cela envoie l’échec et la
  trace de pile). Le panneau s’ouvre, et le prompt est envoyé, ou attend le
  tour en cours. **Corriger avec l’agent** d’un commentaire de revue attend de la même façon.
- Tant qu’il est vide, le panneau propose des façons de commencer pour le fichier actif
  et le projet (expliquer le fichier, corriger ses problèmes, relire vos modifications
  non validées). Quand l’Agent Editora n’a pas de clé d’API, il propose plutôt **Configurer**,
  qui ouvre sa page des paramètres.
- Un tour qui échoue se termine par l’erreur et **Réessayer**, qui renvoie le même
  prompt et les mêmes pièces jointes.
- Pointez un prompt ou une réponse (ou atteignez-le avec Tab) pour afficher la ligne en dessous : quand il
  a été envoyé (pointez l’heure pour la date complète), **Copier**, et **Modifier dans la
  zone de saisie** sur un prompt (place son texte dans le prompt, après ce que vous avez
  écrit, pour le modifier et le renvoyer) ou **Ouvrir dans un nouvel onglet** sur une réponse (son
  Markdown dans un nouvel onglet non enregistré). Un message envoyé aujourd’hui n’affiche que l’heure ; un
  plus ancien affiche aussi la date, et une discussion que son agent a rejouée n’affiche aucune
  heure. Vous pouvez aussi faire un clic droit sur une réponse ou un prompt et choisir **Copier**. Une
  réponse est copiée en Markdown. **Agent : Copier la dernière réponse**
  (`agent.copyLastAnswer`) copie la dernière réponse depuis le clavier.
- La transcription est bornée : une entrée contient jusqu’à 200 000 caractères (un résultat
  d’outil plus long garde son début et indique combien a été coupé), et la transcription entière
  jusqu’à 1 000 000 de caractères ou 2 000 entrées, les plus anciennes partant
  en premier.

### Claude Code CLI

**Claude Code CLI (votre abonnement Claude)** pilote directement le programme officiel `claude`,
sans adaptateur à installer. Les discussions utilisent l’abonnement Claude avec lequel `claude` est
connecté (Pro, Max ou une place Team ou Enterprise), comme le fait Claude Code
dans un terminal.

- Installez Claude Code depuis [claude.com/claude-code](https://claude.com/claude-code)
  et connectez-vous une fois dans un terminal avec `claude auth login`. Editora ne lit jamais
  les identifiants de Claude Code ; il démarre `claude` et le laisse se connecter tout seul.
- Pour qu’une discussion soit facturée à votre abonnement, Editora démarre `claude` sans aucune
  variable d’environnement `ANTHROPIC_` (une clé d’API, un jeton ou un autre point de terminaison
  que vous auriez définis pour d’autres outils).
- Une commande vide trouve `claude` dans le `PATH` et là où ses installateurs le placent
  (`~/.local/bin`, `~/.claude/local`, Homebrew, le dossier global de npm, et sous
  Windows `claude.exe` ou le `claude.cmd` de npm), si bien qu’un Editora démarré depuis le
  Dock ou le menu Démarrer le trouve aussi. Donnez comme commande de la carte un chemin pour en utiliser
  un autre ; les mots qui suivent le programme lui sont passés.
- Si `claude` est absent ou non connecté, la discussion le signale et indique quoi faire.
  La ligne de l’agent dans [Doctor](/docs/doctor) trouve `claude` de la même façon et indique
  s’il est connecté.
- Les images que vous joignez à un message (PNG, JPEG, GIF ou WebP) sont envoyées à Claude
  Code comme images ; un autre type d’image est désigné par son chemin.
- Claude Code exécute ses propres outils (lire et modifier des fichiers, exécuter des commandes,
  chercher) et les outils d’Editora en tant que serveur MCP, comme ci-dessus. Tant qu’il a
  les outils d’Editora, quelques lignes ajoutées à son prompt système lui demandent de les préférer
  là où ils font mieux que les siens : les diagnostics après une modification, les
  définitions et références plutôt qu’une recherche dans le texte, la dernière exécution de
  tests, l’historique local. Il peut encore utiliser les siens. **Paramètres → Agent IA → Demander
  à l’agent de préférer les outils d’Editora** désactive cela ; les autres agents ne reçoivent pas
  cette demande. La liste **Mode**
  est celle de Claude Code : **Demander** demande avant chaque modification et commande, **Modifier**
  modifie les fichiers sans demander mais demande avant les commandes, **Plan** ne fait que regarder ;
  approuver un plan passe en Demander. **Auto** est le mode Auto de Claude Code
  Desktop : Claude Code prend lui-même les décisions d’autorisation, en évaluant le risque de chaque
  action. Là où votre abonnement ou le modèle choisi n’a pas d’Auto, Claude
  Code reste dans un autre mode ou y revient, et la liste Mode affiche celui
  dans lequel il s’exécute. La liste **Modèle** est celle que Claude Code propose à votre abonnement.
- Chaque autorisation que demande Claude Code est la carte d’autorisation habituelle, avec le
  diff d’une modification et son menu de portée ; rien n’est écrit dans vos paramètres de Claude
  Code. Là où la carte n’a pas de menu de portée, **Autoriser pour ce chat** garde la
  propre règle de Claude Code pour cette discussion seulement, et le bouton nomme les règles
  qu’il garde (par exemple **Autoriser pour ce chat : Bash(git log:\*)**) ; seules les règles
  qui autorisent un outil sont gardées, jamais un dossier ajouté ni un changement de mode.
- Claude Code écrit les fichiers lui-même plutôt que par les tampons d’Editora. Avant
  qu’il modifie un fichier, quel que soit le mode, Editora en garde une copie dans
  l’[historique local](/docs/local-history) et ajoute le fichier aux
  modifications du tour, pour que [Examiner](#reviewing-what-an-agent-changed) et Annuler le tour le voient. La
  modification est refusée si cette copie ne peut pas être faite, si le tampon du fichier a des
  modifications non enregistrées (enregistrez-les ou annulez-les d’abord), ou si le fichier fait partie de la
  configuration d’Editora, des métadonnées de gestion de versions ou du dossier `.editora` d’un projet.
  Une commande qu’exécute Claude Code peut toujours modifier des fichiers sans copie. Quand
  Claude Code a modifié un fichier ouvert sans modifications non enregistrées, son onglet
  affiche aussitôt le nouveau texte.
- **Arrêter** interrompt Claude Code ; s’il ne s’arrête pas en quelques secondes, il est
  terminé, et le message suivant reprend la discussion. Rouvrir une discussion depuis
  **Discussions** reprend la propre session de Claude Code et affiche la discussion telle qu’elle était.
  Editora garde ce qu’affichait chaque discussion (vos prompts, avec les pièces jointes nommées
  mais non copiées, les réponses et les cartes d’outils) dans votre dossier de
  configuration, lisible par vous seul ; les 40 discussions les plus récentes sont gardées, et **Supprimer…**
  efface la copie d’une discussion.

### Agent Editora

L’**Agent Editora** est l’agent propre à Editora. Il s’exécute dans l’éditeur, sans
rien à installer, et dialogue avec un fournisseur de modèles que vous choisissez sur sa carte dans
**Paramètres → Agent IA**, avec sa propre clé et son propre modèle, à part des actions IA.
Chaque fournisseur garde sa propre clé : changer de fournisseur n’envoie donc jamais la clé d’un
fournisseur à un autre :

| Fournisseur | Point de terminaison | Clé |
| --- | --- | --- |
| DeepSeek (par défaut) | `https://api.deepseek.com/chat/completions` | nécessaire |
| OpenRouter | `https://openrouter.ai/api/v1/chat/completions` | nécessaire |
| LM Studio / Bionic | `http://127.0.0.1:1234/v1/chat/completions` | facultative |
| Personnalisé | toute URL chat-completions compatible OpenAI ; une URL de serveur ou une base `/v1` est complétée | facultative |

- Chaque prompt porte une courte description de ce que vous regardez : le
  fichier actif, la ligne du curseur et la méthode ou la classe qui l’entoure, la
  sélection, les fichiers ouverts, et l’endroit où s’est arrêté un débogueur en pause. Ainsi « que fait
  ceci ? » fonctionne sans coller de code. **Inclure le contexte de l’éditeur dans les invites**
  désactive cela aussi.
- **Il explore le projet comme vous le feriez dans l’éditeur :** le **plan** d’un
  fichier, la source d’un symbole (**read_symbol**), la **définition**,
  les **références** et le **survol** fournis par le serveur de langage, les **symboles de
  l’espace de travail**, et pour le reste **read_file**, **search**, **list_files**,
  **diagnostics** et **git status**. Chaque appel est une ligne dans le panneau.
- **Il modifie le code** avec **edit_file** (texte exact, remplacé une fois sauf s’il
  demande toutes les occurrences), **write_file** (un nouveau fichier, ou un fichier court
  en entier) et **rename_symbol** (le renommage du serveur de langage, à travers les fichiers ;
  **LSP : Annuler la dernière refactorisation** l’annule). Ses modifications suivent les règles ci-dessus valables pour
  tout agent : un fichier ouvert reçoit une modification annulable et non enregistrée, un fichier qui n’est pas
  ouvert est écrit après une copie dans l’Historique local, et rien qu’il n’a pas lu n’est
  écrasé. Après chaque modification, il reçoit les **erreurs et avertissements du serveur de
  langage** pour le fichier, si bien qu’il corrige ce qu’il a cassé sans build.
- **Il agit sur l’éditeur :** **show_file** amène un fichier au premier plan à une ligne,
  pour vous montrer ce dont il parle ; **list_commands** et **run_command**
  trouvent et exécutent les propres commandes d’Editora (build, exécution, test, formatage, une fenêtre
  d’outils), comme vous le feriez depuis la palette ; **open_project** ouvre un dossier comme
  projet dans une fenêtre à lui, en laissant cette discussion là où elle est. Exécuter une
  commande ou ouvrir un projet demande toujours d’abord, dans tous les modes, avec **Autoriser
  pour ce chat** pour cette commande ; le mode Plan ne les propose pas. Il n’exécute jamais
  de commandes qui mettraient fin à la discussion (quitter, redémarrer, fermer ou changer de
  projet), qui piloteraient l’Agent IA ou les interrupteurs de l’IA, ou qui changeraient un paramètre d’extension, d’approbation
  ou de sécurité.
- **Il exécute et teste :** **run_tests** exécute le test d’une ligne, une classe de test
  entière, ou tous les tests du projet avec le propre lanceur de tests d’Editora, si bien que
  l’exécution apparaît dans la fenêtre **Résultats des tests**, et récupère chaque échec avec son
  message, sa trace de pile et son emplacement ; **test_results** lit la dernière exécution, la vôtre
  ou la sienne. **run_shell** exécute une ligne de commande (un build, un script, `git`) dans
  le dossier du projet et récupère son code de sortie et sa sortie ; une longue sortie garde son
  début et sa fin. Les deux demandent d’abord, dans tous les modes, et le mode Plan ne les propose
  pas. **Autoriser pour cette session** ou **Toujours autoriser dans ce projet** sur une
  commande ne couvre que le même programme et la même sous-commande (autoriser `git status`
  n’autorise pas `git push`). Une commande dont le deuxième mot n’est pas une simple
  sous-commande (une option, comme dans `git --no-pager log`, ou un chemin), une commande qui exécute un
  shell, un interpréteur, une autre commande ou une autre machine (`bash`, `sh`,
  `python`, `node`, `env`, `xargs`, `sudo`, `ssh` et autres), une commande dont la
  sous-commande exécute ce qui la suit (`npm exec`, `uv run`, `docker run`) ou prépare
  ce qui s’exécutera plus tard (`git config`), et une commande qui enchaîne, redirige ou utilise
  un tube ne sont autorisées que pour ce texte exact, et seulement pour la session.
  Avant l’exécution de l’un ou l’autre, les fichiers que l’agent a modifiés sont enregistrés, pour que l’exécution voie ses
  modifications. **Arrêter** termine une commande en cours (et ce qu’elle a lancé) ou une exécution de tests.
  Dans un projet SSH, WSL ou conteneur, run_shell s’exécute sur cet hôte,
  cette distribution ou ce conteneur (quand l’exécution de commandes y est activée et
  autorisée pour lui), et Arrêter y termine aussi la commande.
- **Il débogue le test en échec :** **debug_test** exécute un test (ou sa classe)
  sous le débogueur d’Editora avec les points d’arrêt qu’il choisit, et récupère
  l’endroit où le test s’est arrêté : la pile d’appels et les variables du cadre en pause.
  De là, **evaluate** une expression dans ce cadre, **debug_step**
  (continuer, par-dessus, dans, hors), **debug_state** et **debug_stop**. La
  session est celle de la fenêtre Débogage elle-même : vous pouvez donc la suivre ou en prendre le contrôle, et
  les points d’arrêt qu’il a posés restent dans la gouttière. Démarrer une session de débogage et
  évaluer (ce qui peut exécuter du code) demandent d’abord ; **Autoriser pour ce chat** sur une
  évaluation ne couvre que cette même expression. Le mode Plan ne fait que lire l’état.
  **breakpoints** liste, pose et retire vos points d’arrêt : il peut donc vous en laisser un
  ou effacer les siens. Dans une session de l’[ADE](/docs/ade#the-agent-debugs-a-test)
  sans fenêtre IDE sur son dossier, c’est le débogueur propre au dossier qui exécute
  le test.
- **Il connaît les projets Spring Boot :** **spring_mappings** trouve le gestionnaire d’une
  URL, **spring_beans** montre comment les beans sont reliés (et une injection à laquelle aucun
  bean ne répond), et **spring_live** lit les correspondances, les beans ou
  l’environnement de l’application en cours d’exécution. Les trois ne font que lire ; voir
  [Spring Boot](/docs/spring-boot#for-agents-spring_beans-spring_mappings-spring_live).
- **Il répond dans l’éditeur, pas seulement dans la discussion :** **add_review_comment**
  laisse un commentaire sur des lignes, dans la gouttière et la fenêtre Commentaires de revue, auquel vous
  répondez et que vous résolvez comme tout commentaire de revue (il peut aussi lister des fils, y répondre et
  les résoudre) ; **propose_edit** montre une modification sous forme de diff que vous acceptez
  ou refusez, et rien ne change si vous n’acceptez pas ; **show_on_map** vous fait parcourir
  les endroits dont parle sa réponse sur la carte du projet, une carte par étape
  avec sa note à côté, en avançant avec la barre de parcours (un parcours non enregistré et en lecture seule :
  rien n’est écrit dans le projet). Aucun de ces outils ne modifie un fichier
  par lui-même : le mode Plan les conserve donc.
- **Modes**, dans la liste des modes du panneau : **Modifier** (par défaut) modifie les fichiers
  sans demander ; **Demander** demande avant chaque modification, avec **Autoriser pour ce
  chat** pour ne plus demander ; **Plan** ne fait que regarder et décrire les modifications.
- Les recherches auprès du serveur de langage ouvrent le fichier dans un **onglet en arrière-plan**, jamais dans votre
  onglet actif, et ces onglets se ferment à la fin du tour (un onglet que vous avez modifié ou
  dans lequel vous êtes passé entre-temps reste). Chaque chemin reste dans le dossier du projet,
  et les lectures de fichiers voient votre texte non enregistré.
- Un tour s’arrête après 40 requêtes au modèle, quand le même appel d’outil échoue trois
  fois, ou quand il fait exactement le même appel cinq fois (dès le troisième, on lui
  dit qu’il a déjà cette réponse), et le signale ; votre message suivant le laisse
  continuer.
- **Les secrets restent sur votre machine.** Avant que quoi que ce soit parte vers le modèle, chaque
  résultat d’outil (un fichier lu, la sortie d’une commande, des résultats de recherche), le contexte de l’éditeur
  et les fichiers joints sont analysés, et les secrets qu’ils contiennent sont remplacés par
  `[REDACTED:<kind>]` : les clés et jetons bien connus (cloud, GitHub, GitLab, fournisseurs
  d’IA, Slack, Stripe, Google, JWT), les clés privées (blocs entiers, et la
  partie qu’en montre une plage de lignes, la sortie coupée d’une longue commande ou un résultat de recherche),
  les mots de passe dans
  des URL, les valeurs affectées à des noms comme `password`, `token` ou `api_key` dans
  les fichiers de configuration et `.env` (pas les espaces réservés comme `${API_KEY}` ou
  `changeme`), les propres clés d’API d’Editora, et les valeurs de vos variables
  d’environnement dont le nom indique un secret. L’agent est informé que des valeurs ont été masquées, et une
  écriture qui remettrait un espace réservé dans un fichier est refusée, si bien qu’un vrai
  secret n’est jamais écrasé par celui-ci. Ce que vous tapez vous-même est envoyé tel que vous
  l’avez tapé. Les lignes d’outils du panneau montrent ce que le modèle a vu.
- **Il surmonte un mauvais moment chez le fournisseur.** Une limite de débit, un serveur surchargé
  ou défaillant ou une connexion coupée est retenté jusqu’à trois fois de plus,
  en attendant 1, 2 puis 4 secondes (ou ce que demande le fournisseur, 30 au plus),
  affiché comme une réflexion ; jamais une fois qu’une partie de la réponse a été affichée. Quand
  la discussion ne tient plus dans la fenêtre de contexte du modèle, elle est compactée (voir
  plus bas) et l’étape est renvoyée ; quand un long tour la remplit à lui seul, les
  résultats d’outils les plus anciens de ce tour sont aussi retirés (les derniers gardés en entier). Un tour
  qui échoue après l’exécution de ses outils est gardé dans la discussion, avec une note sur l’erreur,
  pour que le prompt suivant sache ce qu’il a modifié. Une réponse coupée à la limite de longueur du modèle
  reprend là où elle s’est arrêtée (deux fois au plus), et une réponse qui n’a fait que réfléchir sans rien
  dire se voit demander une fois sa réponse.
- Les fichiers `AGENTS.md` et `CLAUDE.md` du projet sont donnés au modèle comme
  instructions du projet.
- L’en-tête du panneau affiche ce que la discussion a consommé et coûté jusqu’ici, par exemple
  *$0.0031 · 12k / 128k tokens*. Le coût utilise le propre chiffre du fournisseur quand
  il en donne un (OpenRouter), sinon son prix catalogue ; un modèle sans prix connu
  n’affiche que les tokens.
- **Plafond de coût par conversation** (par défaut 0,50 $ ; 0 pour aucun) : une fois qu’une discussion l’a dépensé,
  l’agent s’arrête et le signale au lieu d’envoyer le prompt suivant. Démarrez une nouvelle
  discussion, ou relevez le plafond.
- La liste des modèles dans l’en-tête du panneau change le modèle pour le reste de la
  discussion. Un paramètre modifié dans les Paramètres s’applique à partir de la discussion suivante.
- **Les discussions sont gardées d’une exécution à l’autre.** Rouvrez-en une depuis la liste de l’historique (**Agent :
  Reprendre la session**, ou `/history`) et ses prompts, réponses et lignes d’outils
  reviennent, et le modèle a de nouveau toute la discussion. Rien n’est réexécuté : un appel
  d’outil qui a été coupé (Editora a quitté ou planté pendant son exécution) apparaît en échec,
  et l’agent est informé qu’il a pu ou non prendre effet. Les 40 discussions les plus
  récentes sont gardées, dans le dossier `agent-chats` du
  [dossier de configuration](/docs/configuration#config-directory), lisibles par vous seul (sous macOS et Linux, le
  dossier et chaque fichier sont à vous seul dès leur création). Une discussion
  que vous supprimez reste supprimée, même si son tour était encore en cours.
- **Les longues discussions sont compactées.** Quand une requête a utilisé les trois quarts de la
  fenêtre de contexte du modèle, le corps des anciens résultats d’outils est retiré (l’agent
  relit ce dont il a besoin) et, si cela ne suffit pas, l’agent résume
  les tours les plus anciens et continue à partir du résumé. Les deux derniers tours sont toujours
  gardés en entier. **/compact** le fait tout de suite.
- La clé est conservée comme les clés des actions IA, voir
  [Où sont conservées les clés d’API](#where-api-keys-are-kept), et est refusée en
  `http` simple vers toute autre machine que celle-ci.

### Discussions

La colonne **Discussions** à gauche du panneau Agent IA liste les
discussions de ce projet, de la plus récente à la plus ancienne, avec leur dernière utilisation et l’agent qui les a menées ; celle
qui est ouverte est marquée. Cliquez sur l’une d’elles (ou sélectionnez-la et appuyez sur Enter) pour la rouvrir, avec
sa transcription quand l’agent la rejoue (l’Agent Editora le fait). Tapez dans
**Rechercher des discussions** pour filtrer par mots des titres. Faites un clic droit sur une discussion (ou appuyez sur
F2 ou Delete) pour la **Renommer** ou la **Supprimer** ; supprimer une discussion de l’Agent Editora
supprime aussi sa copie enregistrée, si bien qu’elle ne peut plus être rouverte. **Toutes les discussions…**, sous une
liste vide, ouvre le sélecteur sur les discussions de tous les projets (**Agent : Reprendre
la session**).

La colonne s’affiche d’elle-même quand le panneau est large, comme dans la
[disposition agent](#agent-layout) ; le bouton horloge dans l’en-tête du panneau (ou
**Agent : Afficher ou masquer la liste des discussions**) l’affiche ou la masque, et ce choix est ensuite retenu.
Les 40 discussions les plus récentes sont gardées. La barre latérale des sessions de la fenêtre
[ADE](/docs/ade) est la même liste : une discussion ajoutée, renommée ou supprimée dans l’une
apparaît dans les deux.

**Agent : Discussion suivante** et **Agent : Discussion précédente** (`Ctrl+Shift+]` et
`Ctrl+Shift+[`, `Cmd` sur Mac ; `Ctrl+Alt+Shift+]` et `[` dans le jeu de raccourcis Sublime
sous Linux et Windows, où les touches plus courtes replient le code) ouvrent la discussion en dessous ou au-dessus
dans la liste, que la colonne soit affichée ou non. Une discussion de worktree amène sa fenêtre
au premier plan, et l’étape suivante continue à partir d’elle.

### Discussions dans leur propre worktree

**Agent : Nouvelle discussion dans un worktree…** (aussi **Nouvelle discussion dans un worktree…** dans la colonne
Discussions) démarre une discussion qui travaille à l’écart de vos fichiers : elle demande ce que l’agent
doit faire, crée pour lui un worktree Git à côté du dépôt
(`<repo>-agent-<task>`, sur une nouvelle branche `agent/<task>` issue de la branche sur laquelle vous
êtes ; quand une branche de ce nom reste d’une discussion précédente, le nom libre suivant
est pris, `agent/<task>-2` et ainsi de suite), l’ouvre dans une fenêtre à lui dans la [disposition agent](#agent-layout), et
y envoie la tâche comme premier prompt. Démarrez-en autant que vous voulez ; chacune avance
de son côté pendant que vous continuez à travailler, et aucune ne touche aux fichiers des autres ni
aux vôtres. Un projet que vous approuvez fait approuver ses worktrees avec lui.

**Agent : Transférer vers un worktree…** fait de même pour une discussion déjà en cours,
quand elle s’avère plus grosse que prévu. Il crée le worktree à partir de la
branche sur laquelle vous êtes, nommé d’après le titre de la discussion, y déplace vos modifications non validées
(les nouveaux fichiers aussi ; ils quittent ce dossier), et la même discussion continue dans la
fenêtre du worktree, avec tout son historique. Cette fenêtre démarre une nouvelle discussion. Cela
fonctionne pour les discussions de l’Agent Editora, entre deux tours, avec tous les fichiers ouverts enregistrés.

La colonne Discussions de la fenêtre principale liste aussi ces discussions, chacune avec sa branche et
l’indication que son agent est **au travail** ou **vous attend** (une question qu’il a posée).
Cliquer sur l’une d’elles amène sa fenêtre au premier plan (ou l’ouvre, en rouvrant la discussion). Le
menu d’une discussion de worktree ajoute :

- **Fusionner dans \<branch\>** : valide tout ce que la discussion a modifié dans son worktree
  (avec le titre de la discussion comme message, vos hooks de commit étant exécutés) et fusionne
  sa branche dans la branche sur laquelle vous êtes, comme le fait **Git : Fusionner dans la branche courante…**, après
  vous avoir demandé. Pas tant que son agent travaille encore, ni tant que des fichiers de la fenêtre
  de son worktree ne sont pas enregistrés (le commit prend ce qui est sur le disque) : enregistrez-les
  d’abord.
- **Supprimer le worktree…** : ferme sa fenêtre (en demandant pour le travail non enregistré) et
  supprime le worktree, en demandant d’abord, comme le fait **Git : Gérer les arbres de travail…**. La branche
  reste.

Quand l’agent d’une fenêtre que vous n’utilisez pas vous pose une question ou termine
son tour, Editora publie une notification de bureau qui nomme le dossier de la fenêtre : vous
pouvez ainsi laisser des discussions tourner et revenir quand l’une d’elles a besoin de vous. Désactivez cela avec
**Paramètres → IA → M’avertir quand une discussion d’une autre fenêtre a besoin de moi**.

### Disposition agent

**Affichage : Disposition agent** (sous IA → Discussions, `Ctrl+Shift+H`, `Cmd+Shift+H` sur Mac)
donne toute la fenêtre à la discussion de l’Agent IA, pour quand vous déléguez une tâche plutôt
que de la coder vous-même. Rien ne redémarre : la même fenêtre, les mêmes tampons, serveurs de
langage et discussion. La barre d’outils et les bandes des fenêtres d’outils se masquent ; la barre de menus,
les onglets et la barre d’état restent, et la barre d’état commence par la propre
ligne de la discussion : son mode, le remplissage de son contexte et ce qu’elle a consommé.

La discussion est une colonne centrée : son titre en haut, la conversation, et le
prompt avec le mode et le modèle en dessous. Les étapes qui ne font que regarder (lire un
fichier, une recherche) se replient en une ligne discrète que vous pouvez ouvrir. Une modification que fait l’agent
s’affiche ouverte, avec ses premières lignes modifiées et **Ouvrir le diff à côté de la discussion** ; elle
se referme quand votre prompt suivant commence. **Agent : Afficher chaque étape** ouvre
chaque ligne discrète, sortie d’outil et réflexion de la discussion, pour quand vous voulez voir
exactement ce qu’a fait l’agent ; exécutez-la de nouveau pour remettre chacune comme elle était.

À côté de la liste Discussions, les liens **Espace de travail** ouvrent les fenêtres Projet, Commit, Terminal,
Résultats des tests, Problèmes et Débogage à côté de la discussion, chacune avec ce qu’elle
contient maintenant (les fichiers modifiés, la dernière exécution de tests, les problèmes). Quand l’agent
vous montre un fichier, ou que vous en ouvrez un depuis une ligne d’outil ou **Examiner**, l’éditeur
vient à côté de la discussion ; la disposition reste active. **Agent : Aller à la discussion**
(`Ctrl+Shift+J`), le bouton en haut de la discussion, ou un clic sur la ligne de discussion de la barre
d’état ferme ce qui est à côté de la discussion et lui redonne la fenêtre.
Exécutez de nouveau **Affichage : Disposition agent** pour quitter la disposition. Chaque fenêtre la retient
avec son projet ; les modes Zen et Expert y mettent fin, et elle met fin à ceux-ci.

`Ctrl+Shift+N` ou `Ctrl+Shift+U` (`Ctrl+Alt+J` dans le jeu de raccourcis IntelliJ IDEA)
démarre une nouvelle discussion et `Ctrl+Shift+.` affiche ou masque la liste
Discussions (`⇧⌘U` et `⇧⌘.` sur Mac). Depuis un terminal, `editora --agent .` ouvre un projet
de cette façon, et `--prompt "…"` et `--resume` envoient un premier prompt ou rouvrent la
dernière discussion du projet (voir [Ligne de commande](/docs/cli#flags)).

### Ajouter du code au prompt

Trois commandes placent du code dans le prompt que vous êtes en train d’écrire, sans l’envoyer, pour que
vous puissiez ajouter votre question en dessous :

- **Agent : Ajouter la sélection au prompt** : les lignes sélectionnées, ou la ligne du curseur,
  avec le chemin du fichier et les numéros de ligne.
- **Ajouter le fil de revue au prompt de l’agent** : le [fil de revue](/docs/code-review)
  au curseur, ses commentaires et ses lignes telles qu’elles sont maintenant.
- **Diff : Ajouter la modification au prompt de l’agent** : la modification au curseur d’un diff (déplacez-le
  avec les commandes modification suivante et précédente du diff), sous forme de bloc unifié.

Chacune ouvre le panneau Agent IA et ajoute un bloc après ce que vous avez déjà
écrit. Pour que l’agent corrige plutôt un fil tout de suite, utilisez **Corriger le fil de revue
avec l’agent**.

### Examiner ce qu’un agent a modifié

Chaque tour de l’Agent IA (un prompt et sa réponse) garde les fichiers qu’il a écrits tels qu’ils
étaient avant sa première écriture. Les modifications d’un client [MCP](/docs/mcp) sont gardées de la
même façon ; elles n’ont pas de tours, et comptent donc comme un seul tour jusqu’à ce que deux minutes passent
sans modification. Claude Code dans un terminal est suivi aussi quand son extension
Editora est installée : avant qu’il écrive un fichier, le hook de l’extension prévient Editora,
qui garde le fichier tel qu’il était, et chaque tour de Claude Code devient un tour ici. Quand un tour a modifié des fichiers, la barre d’état indique combien, et
un tour de l’Agent IA se termine par une barre dont les boutons **Examiner** et **Annuler** font ce que font les deux
commandes ci-dessous pour ce tour. Une fois qu’Editora ne garde plus ce tour (il
garde les 20 derniers, moins pour les très gros fichiers), les boutons de sa barre le signalent.

- **Dans l’éditeur**, chaque ligne qu’un agent a modifiée et que vous n’avez pas examinée
  porte une marque orange dans la gouttière, à côté de la barre Git (un coin là où il a
  supprimé des lignes), et dans la minicarte. Les marques comparent le fichier au texte
  que vous avez examiné en dernier : elles restent donc justes pendant que vous tapez. Cliquez sur une marque, ou utilisez
  **Agent : Voir la modification** (`agent.peekChange`), pour une carte qui montre ce que la
  modification a remplacé, avec **Garder** (la marque disparaît, le texte reste) et **Annuler**
  (les anciennes lignes reviennent en une seule modification, que Édition → Annuler reprend).
  **Agent : Modification suivante** et **Agent : Modification précédente** passent de l’une à l’autre ;
  **Agent : Garder la modification**, **Agent : Annuler la modification**, **Agent : Garder toutes les modifications
  du fichier** et **Agent : Annuler toutes les modifications du fichier** agissent au curseur ou sur
  tout le fichier. Vos propres modifications à l’intérieur d’une modification de l’agent en font partie jusqu’à ce que
  vous la gardiez. Utilisés juste après que vous avez tapé, avant que les marques se soient mises à jour, Garder
  et Annuler ne font rien et vous demandent de réessayer dans un instant ; dans un fichier
  restreint, Annuler une modification qui déborde de la région vous demande d’abord de l’élargir.
  Pour un fichier que l’agent a créé, Annuler toutes les modifications affiche le fichier dans
  l’arborescence Projet pour que vous l’y supprimiez. Les marques durent jusqu’à ce que vous gardiez les
  modifications ou fermiez Editora, et remontent jusqu’aux 20 derniers tours.
- Hors de l’éditeur, un fichier avec des modifications de l’agent à examiner porte un point orange sur
  son onglet et un marqueur orange dans l’arborescence Projet, ouvert ou non, et la barre
  d’état compte les fichiers (*2 fichiers avec des modifications de l’agent à examiner*). Cliquez sur le
  compteur, ou utilisez **Agent : Examiner la modification suivante** (`agent.reviewNext`), pour aller à
  la modification suivante : dans le fichier actif, ou la première du fichier suivant. La
  barre de résumé d’un tour a **Tout garder**, qui garde toutes les modifications du tour,
  et **Tout enregistrer**, qui enregistre les fichiers ouverts que le tour a laissés non enregistrés (un fichier
  qu’un agent a écrit pendant qu’il était fermé est déjà sur le disque). Vous pouvez aussi demander à
  l’Agent Editora d’enregistrer : son outil **save_file** enregistre les fichiers que vous nommez, comme
  une modification (le mode Demander demande d’abord, le mode Plan n’enregistre pas).
- **Agent : Revoir les modifications** ouvre le dernier tour qui a modifié des fichiers dans un seul
  onglet de revue : chaque fichier d’avant le tour, face au fichier actuel. Le côté droit
  est votre fichier : vous pouvez donc reprendre une seule modification depuis la gauche, comme dans tout
  diff de votre fichier.
- **Annuler le tour**, au-dessus de cette revue (ou **Agent : Annuler le tour**), remet chaque
  fichier modifié par le tour tel qu’il était avant le tour, après confirmation. Chaque fichier
  reçoit une modification annulable, et rien n’est enregistré. Un fichier que le tour a créé est
  laissé à votre charge pour la suppression. La barre d’état compte les fichiers remis en place, pas ceux
  qui sont en lecture seule, déjà dans leur état d’origine, ou supprimés. Annuler un tour plus ancien
  reprend aussi ce que les tours suivants ont modifié dans les mêmes fichiers ; la question
  nomme ces tours.
- **Agent : Relire les modifications depuis la dernière relecture** ne montre que ce que les agents ont modifié
  depuis que vous avez ouvert pour la dernière fois l’une de ces revues. Chaque fichier est affiché tel que vous l’avez vu
  alors, face au fichier actuel. Un fichier que vous n’avez jamais examiné est affiché depuis avant
  la première écriture de l’agent, et un fichier sans rien de nouveau depuis est laissé de côté. Chaque
  revue de modifications d’agent que vous ouvrez compte comme ayant vu ses fichiers.
- **Le sélecteur de portée** se trouve en haut de ces revues : **Dernier tour**, **Depuis la
  relecture**, **Non validé** et **Branche**. Choisissez-en un et sa revue s’ouvre à la
  place de celle où vous êtes, si bien que la revue à côté de la discussion suit ce que vous
  voulez voir. **Non validé** correspond à toutes les modifications depuis le dernier commit, nouveaux fichiers
  compris. **Branche** correspond à ce que cette branche modifie depuis qu’elle a quitté la branche par défaut
  (celle d’origin, sinon main, master, trunk ou develop), modifications non validées
  comprises, comme le montrerait sa pull request. **Agent : Relire les modifications non
  validées** et **Agent : Relire les modifications de la branche** ouvrent ces deux revues depuis la
  palette de commandes.

Les 20 derniers tours sont gardés tant que la fenêtre est ouverte, pour un total d’environ
64 Mo de texte de fichiers au plus ; au-delà, les tours les plus anciens partent en premier, et un tour
disparu ne peut plus être examiné ni annulé. Une écriture refusée à l’agent,
ou qui a échoué, ne fait pas partie de son tour. Quand plus d’un tour est gardé, les deux
commandes demandent d’abord quel tour, le plus récent en haut.

Avant qu’un tour modifie pour la première fois un fichier ouvert, l’[Historique local](/docs/local-history)
garde le fichier tel qu’il était, étiqueté avec le tour (par exemple *Avant Tour 3 ·
Claude Code*), si bien que le tour a un point de restauration même après la fermeture de la fenêtre. Un
fichier écrit pendant qu’il n’était pas ouvert reçoit déjà une ligne *Avant une modification par l’agent IA*.

Commandes : `tool.agent` (la fenêtre d’outils), `agent.addSelection`, `agent.copyLastAnswer`, `agent.reviewNext`, `agent.peekChange`, `agent.keepChange`, `agent.undoChange`, `agent.nextChange`, `agent.previousChange`, `agent.keepFile`, `agent.undoFile`, `agent.fixProblemAtCaret`, `agent.permission.allow`, `agent.permission.allowAlways`, `agent.permission.reject`, `agent.reviewChanges`, `agent.reviewSinceLastReview`, `agent.reviewUncommitted`, `agent.reviewBranch`, `agent.revertTurn`, `agent.newSession`,
`agent.resumeSession`, `agent.selectClient`, `agent.selectMode`,
`agent.selectModel`, `agent.stop`. L’IA est soumise à un interrupteur général **Activer l’IA**
(désactivé par défaut) dans **Paramètres → IA**.

![L’onglet Agent MCP : modifications (2 fichiers) : un bouton Annuler le tour, les deux fichiers modifiés avec chacun une case à cocher et 0 sur 2 vus, et un diff côte à côte du premier fichier, avant l’agent à gauche et l’arbre de travail à droite](/screenshots/docs/agent-review-changes.png "Tout ce qu’un agent a modifié en un tour, fichier par fichier.")

## Fournisseurs

Choisissez un fournisseur dans les Paramètres :

- **API Anthropic** : la clé d’API vient de la variable d’environnement `ANTHROPIC_API_KEY`
  ou d’une valeur définie dans les Paramètres ; les modèles sont configurables.
- **Local (compatible OpenAI)** : dirigez toutes les fonctions d’IA vers **LM Studio**,
  **Ollama**, ou tout serveur compatible OpenAI. Il a son propre point de terminaison, son propre modèle
  d’actions et son propre modèle en ligne, et une clé facultative pour un serveur qui en demande une.
- **LM Studio / Bionic** : un fournisseur local distinct avec son propre point de terminaison, son
  modèle d’actions, son modèle en ligne et un jeton facultatif. Il peut aussi fournir le modèle
  du préréglage d’agent ACP **OpenCode** sans écrire de fichiers de configuration OpenCode.
  Pour le préréglage, installez le CLI OpenCode, sélectionnez **LM Studio / Bionic** sur la
  page Actions IA et renseignez son modèle (le préréglage en a besoin ; les actions IA
  elles-mêmes n’ont pas besoin d’être activées). Un modèle, un point de terminaison ou un jeton modifié s’applique
  à partir de la session d’agent suivante.
- **Agent Editora** : les actions IA utilisent le fournisseur, le point de terminaison, le modèle et la clé
  de l’[Agent Editora](#editora-agent), si bien qu’une seule clé DeepSeek ou OpenRouter sert
  aux deux. Les champs de la page Actions IA affichent ces valeurs mais ne peuvent pas les
  modifier ; modifiez-les sur la carte de l’Agent Editora. La complétion en ligne utilise le même
  modèle.
- **Codex** : utilisez l’adaptateur `codex-acp` installé par l’utilisateur et une connexion Codex
  existante pour toutes les actions IA. Installez les deux avec
  `npm install -g @agentclientprotocol/codex-acp @openai/codex`, puis connectez-vous
  avec `codex login`. Le simple `codex` démarre un programme de terminal et ne peut pas être utilisé
  ici. Ces actions utilisent
  des sessions distinctes en texte seul et laissent intacte votre discussion avec l’agent. Codex a son
  propre champ **Modèle** (vide, il utilise le modèle par défaut de Codex). La complétion en ligne est
  indisponible avec ce fournisseur, qui ne prend ni clé d’API ni point de terminaison.
- **Claude Code CLI** : chaque action IA passe par le programme officiel `claude`,
  connecté avec `claude auth login`, si bien qu’elle utilise votre abonnement Claude Pro, Max,
  Team ou Enterprise au lieu d’une clé d’API. C’est le même programme qu’utilise le client
  **Claude Code CLI** de l’Agent IA : définissez son chemin une fois, dans
  **Paramètres → Agent IA → Claude Code CLI** (vide, il trouve `claude` dans votre
  `PATH` ou dans `~/.local/bin`). Chaque action démarre `claude` une fois, dans un dossier
  temporaire vide, avec tous ses outils et serveurs MCP désactivés : il
  ne fait que répondre, et Editora applique le texte. Il s’exécute dans le mode sûr de Claude Code,
  si bien que votre propre configuration en reste à l’écart : aucun fichier `CLAUDE.md` ni mémoire automatique
  n’accompagne le prompt, et vos hooks, extensions installées et leurs skills,
  commandes personnalisées, agents et styles de sortie ne sont pas chargés. Votre connexion et
  le modèle fonctionnent comme d’habitude ; les paramètres que gère votre organisation (paramètres de stratégie)
  s’appliquent toujours. Un `claude` trop ancien pour avoir le mode sûr (`claude --help` liste
  `--safe-mode`) charge votre configuration comme il le ferait dans un terminal. Annuler ou un
  délai dépassé termine `claude` et tous les programmes qu’il a lancés. **Modèle** est facultatif (`haiku`,
  `sonnet`, `opus` ou un identifiant de modèle complet ; vide, il utilise le modèle par défaut du CLI). **Tester
  la connexion** vérifie que `claude` est trouvé et connecté sans rien
  dépenser, et que le modèle est vide, l’un des alias du CLI ou un nom de modèle
  complet : un alias mal orthographié comme `sonet` s’affiche en rouge au lieu d’une
  pastille verte dont toutes les actions échoueraient. Avec Codex ou le Claude Code CLI
  sélectionné, la page Actions IA affiche la note propre à ce fournisseur sous
  **Fournisseur** et masque les lignes du point de terminaison, de la clé d’API et du modèle en ligne, et les entrées
  **IA : Définir le point de terminaison**, **IA : Définir la clé d’API…** et **IA : Définir le modèle de complétion** du menu IA sont
  grisées. La complétion en ligne est indisponible avec ce fournisseur, qui ne prend
  ni clé d’API ni point de terminaison.

Quand les actions IA sont activées et connectées, le menu contextuel de l’éditeur comporte un
sous-menu **Actions IA** avec toutes les actions qui agissent sur la sélection ou le
curseur (Expliquer, Relire, Corriger, Expliquer l’erreur, Suggérer un nom, Réécrire et les autres
modifications). Les tampons générés `explanation.md`, `review.md` et `error.md` affichent le
fournisseur et le modèle de réponse quand le serveur l’indique. Une requête qui échoue,
ou se termine avant l’arrivée du moindre texte, ferme l’onglet de résultat vide qu’elle a ouvert (Expliquer,
Relire, Expliquer l’erreur, la visite guidée de la revue et Générer des tests) ; la barre
d’état indique pourquoi.

Chaque fournisseur a sa **propre** clé, son propre point de terminaison et ses propres modèles enregistrés : les champs des Paramètres
n’affichent que ceux du fournisseur sélectionné, si bien que changer de fournisseur n’envoie jamais
la clé d’un fournisseur au serveur d’un autre. Le repli sur `ANTHROPIC_API_KEY` ne s’applique qu’au fournisseur
Anthropic. Et Editora n’attache pas de clé à un point de terminaison en `http://` simple sur une autre
machine : il refuse avant de se connecter et vous demande d’utiliser `https` ou une adresse
de boucle locale, si bien que votre clé ne traverse jamais le réseau en clair. Le http simple sur
`127.0.0.1` (le chemin habituel de l’inférence locale) n’est pas concerné.

### Où sont conservées les clés d’API

Une clé saisie dans les Paramètres, pour n’importe quel fournisseur, est conservée dans le **trousseau
du système** : le trousseau macOS (Keychain), le Gestionnaire d’identification de Windows, ou le Secret
Service sous Linux (GNOME Keyring ou KWallet, via libsecret). Une clé trouvée dans
`settings.json` alors qu’un trousseau est disponible passe dans le trousseau au démarrage ;
elle ne quitte le fichier qu’après que le trousseau l’a stockée et a renvoyé le
même texte. La note sous **Clé d’API** sur la page Actions IA
indique où se trouvent les clés.

Là où aucun trousseau ne répond (libsecret n’est pas installé, ou aucun Secret Service
ne tourne, comme sur une machine sans écran ou dans une session SSH), les clés sont enregistrées dans un
fichier chiffré à part, `keys/secrets.enc` dans votre
[dossier de configuration](/docs/configuration) (`~/.editora/keys/secrets.enc`), jamais dans
`settings.json`. Il est chiffré en AES-256-GCM avec une clé aléatoire qu’Editora
génère à côté, `keys/secrets.key` ; là où le système de fichiers gère les permissions,
le dossier et les deux fichiers ne sont lisibles que par vous. La note l’indique. La même chose
se produit quand le trousseau qui contient vos clés ne répond pas à un démarrage (une
clé saisie pendant cette session va dans le fichier, et passe dans le trousseau dès qu’il
répond de nouveau) et quand le trousseau refuse une clé.

Une clé qu’une ancienne version d’Editora a laissée dans `settings.json`, ou dans une sauvegarde de
celui-ci, est déplacée dans le trousseau ou le fichier chiffré au démarrage suivant et
effacée du fichier. Si `secrets.enc` ne peut pas être déchiffré, la note le signale et
Editora le considère comme ne contenant aucune clé ; enregistrer une clé met alors l’ancien fichier de côté
au lieu de l’écraser. Le fichier protège les clés de quiconque copie vos
paramètres, pas de quelqu’un qui peut lire tout votre dossier de configuration en votre nom. Sur une
machine partagée sans trousseau, vous pouvez laisser vide le champ Anthropic et
définir plutôt `ANTHROPIC_API_KEY` dans votre environnement.

Les clés d’API d’IA ne sont jamais exportées, et la [Synchronisation des paramètres](/docs/settings-sync) ne les
transporte jamais, où qu’elles soient conservées. **Réinitialiser aux valeurs par défaut** garde vos clés ; voir
[Export et réinitialisation](/docs/configuration#export-and-reset).

## Ce qui quitte votre machine

Les actions IA envoient ce qui suit au fournisseur que vous avez sélectionné : l’API d’Anthropic,
le point de terminaison que vous avez configuré pour un fournisseur local ou LM Studio, l’adaptateur
`codex-acp` qui tourne sur votre machine pour Codex, ou le programme `claude`
de votre machine (et, à partir de lui, Anthropic) pour le Claude Code CLI. Les clients
externes de l’Agent IA, dont le Claude Code CLI, envoient ce que vous et leurs propres outils leur donnez
à leur propre service.

- **Générer le message de commit** envoie le diff indexé (`git diff --cached`).
- **Expliquer** envoie le texte sélectionné et le nom du langage du fichier.
- **Réécrire** envoie le texte sélectionné, le nom du langage et votre instruction.
- **Corriger**, **Simplifier**, **Ajouter des types**, **Convertir**, **Ajouter la documentation**, **Générer
  des tests** et **Relire** envoient le texte sélectionné et le nom du langage. Corriger envoie aussi
  les messages du serveur de langage pour ces lignes, et Générer des tests le
  nom du fichier.
- **Expliquer l’erreur** envoie le message du problème et jusqu’à 12 lignes de part et d’autre
  de celui-ci, ou le texte sélectionné quand il n’y a pas de problème sous le curseur.
- **Suggérer un nom** envoie le nom sous le curseur et jusqu’à 25 lignes de part et d’autre
  de celui-ci.
- **Regex à partir d’une description** et **Commande shell à partir d’une description** envoient ce que
  vous avez tapé (et, pour la commande, le shell habituel de votre plateforme).
- **Rédiger la description de la pull request** envoie les sujets des commits de la branche et
  son diff validé par rapport à la branche de base (`git diff base...HEAD`).
- **Expliquer avec l’IA** sur une carte de la [Carte du projet](/docs/project-map-code#explain-with-ai)
  envoie le code qu’affiche la carte ; **Expliquer le dossier avec l’IA** envoie la
  liste du dossier (jusqu’à 200 noms, sans les noms cachés) et les 16 premiers Ko
  de son README texte (`README`, `README.md`, `.txt`, `.rst`, `.adoc`… ; un
  fichier binaire nommé comme l’un d’eux n’est pas envoyé).
- **Visite guidée de la revue avec les actions IA** envoie le diff de chaque fichier examiné, jusqu’à
  80 000 caractères au total.
- Un diff indexé, ou une sélection envoyée à Expliquer, de plus de 120 000 caractères
  est coupé à cette longueur. Réécrire n’envoie pas du tout une sélection qui dépasse cette
  longueur.
- **Les secrets sont masqués** pour les actions qui ne font que lire : le message de commit,
  la description de pull request, Expliquer, Relire, Expliquer l’erreur, la visite guidée de la
  revue et Expliquer de la carte. Avant leur envoi, les clés, les jetons,
  les mots de passe dans les URL, les valeurs affectées à des noms comme `password` ou `api_key`,
  la clé d’API du fournisseur sélectionné et les valeurs de vos variables d’environnement
  au nom secret deviennent `[REDACTED:<kind>]`, comme pour
  l’[Agent Editora](#editora-agent). Les actions qui remplacent votre texte (Réécrire,
  Corriger, Simplifier et les autres) et Générer des tests envoient la sélection telle quelle,
  puisque leur réponse est réécrite à sa place.
- **La complétion en ligne** envoie le nom du langage et le texte autour du curseur,
  jusqu’à 4 000 caractères avant et 1 000 après, une fois par pause de frappe. Elle
  ne demande que lorsque le curseur est en fin de ligne.

L’**Agent IA** reçoit votre prompt. Avec **Inclure le contexte de l’éditeur dans les invites**
activé (par défaut ; `view.toggleAgentContext`), chaque prompt est aussi précédé
du chemin du fichier actif, de la ligne du curseur et des 200 premiers caractères de toute
sélection. Tout ce que l’agent lit d’autre, il le demande lui-même, dans les limites
indiquées sous [Agent IA](#ai-agent).

L’**Agent Editora** envoie sa conversation au fournisseur indiqué sur sa carte : vos
prompts, ses réponses, les fichiers `AGENTS.md` et `CLAUDE.md` du projet, avec chaque
prompt la description de l’éditeur ci-dessus (chemins, ligne et symbole du curseur, jusqu’à
4 000 caractères de sélection, et le cadre du débogueur en pause), et le résultat
de chaque outil qu’il appelle : les parties des fichiers du projet, les plans, les résultats de recherche,
les diagnostics et l’état Git qu’il a demandés, jusqu’à 20 000 caractères chacun.

Le texte d’un [fichier chiffré](/docs/encrypted-files#what-editora-keeps-out-of-an-encrypted-file) ouvert
n’est jamais envoyé : les actions IA le refusent, et le contexte d’éditeur de l’agent laisse sa
sélection de côté.

## Voir aussi

Pour une fenêtre construite autour des sessions d’agent plutôt que des fichiers, avec un worktree,
un diff et un terminal par discussion, voir l’[ADE](/docs/ade).

Pour laisser un agent externe piloter Editora (plutôt qu’Editora n’appelle un
modèle), voir le [serveur MCP](/docs/mcp).

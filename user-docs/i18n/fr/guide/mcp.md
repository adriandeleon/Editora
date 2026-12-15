---
title: Serveur MCP
description: "Laissez un agent LLM observer l’état de l’éditeur et exécuter des commandes via un serveur Model Context Protocol intégré."
source: e6aa0442acfb
---

Editora peut exécuter un petit serveur [Model Context Protocol](https://modelcontextprotocol.io)
à l’intérieur de l’éditeur, pour qu’un agent LLM (Claude Code, par exemple) voie sur quoi
vous travaillez et agisse au moyen des propres commandes d’Editora. Il est **désactivé par défaut**
et protégé par une boîte de dialogue d’avertissement de sécurité ; activez-le dans **Paramètres → Serveur MCP**.

Les sessions de l’[ADE](/docs/ade) reçoivent les outils d’Editora sans ce paramètre. Quand il est
désactivé, le serveur tourne quand même pour elles, mais elles seules peuvent l’appeler : l’agent de
chaque session détient sa propre clé, et ses appels restent dans son propre dossier. Les clients MCP
que vous connectez vous-même sont refusés tant que vous n’activez pas le paramètre. **Paramètres → Agent
IA → Donner à l’agent les outils d’Editora** désactive les outils des sessions.

## Ce qu’il expose

Un serveur HTTP/JSON-RPC **limité à la boucle locale** avec **authentification par jeton bearer** expose
ces outils, en quatre groupes :

| Groupe | Outils |
| --- | --- |
| **Lectures** | `list_open_files`, `list_tabs`, `read_buffer`, `get_selection`, `get_diagnostics`, `document_symbols`, `lsp_definition`, `lsp_references`, `lsp_hover`, `workspace_symbols`, `local_history`, `test_results`, `debug_state`, `spring_beans`, `spring_mappings`, `spring_live`, `git_status`, `todo_scan`, `find_in_files`, `list_commands` |
| **Écritures** | `edit_buffer` (modifications par remplacement de chaîne, annulables), `propose_edit` (la même modification, qui vous est d’abord montrée pour que vous l’acceptiez ou la refusiez), `save_buffer` |
| **Actions** | `open_file`, `execute_command`, [`debug_test`, `debug_step`, `evaluate`, `debug_stop`, `breakpoints`](#debugging) |
| **Revue** | `list_review_comments`, `add_review_comment`, `reply_to_review_comment`, `resolve_review_comment` |

Une discussion que l’ADE exécute reçoit aussi `start_session`, `send_to_session` et
`list_sessions`, pour démarrer et joindre ses [sessions annexes](/docs/ade#side-sessions),
et `terminal_read`, qui lit le [panneau Terminal](/docs/ade#terminal) de
son dossier : les noms des onglets et les dernières lignes (400 au plus) de l’onglet actif
ou d’un onglet nommé, avec les secrets masqués. Il ne fait que lire ; aucun outil ne tape dans votre
terminal. Ils sont liés à cette discussion par un jeton dans l’environnement de son relais MCP,
si bien que les clients MCP que vous connectez vous-même ne les voient jamais.

Un agent peut ainsi observer l’état en direct, faire des **modifications annulables** et piloter l’éditeur
par le même registre de commandes que la palette. Il s’exécute sur le serveur HTTP intégré
au JDK : aucune nouvelle dépendance.

Chaque outil indique s’il ne fait que lire (`readOnlyHint`), et ceux qui changent
quelque chose indiquent si le changement peut être perdu (`destructiveHint`) : `save_buffer`
écrit un fichier et `execute_command` peut exécuter n’importe quoi, tandis que `edit_buffer` est
annulable et reste dans le tampon. Un agent peut s’en servir pour décider quoi vous demander
avant d’appeler un outil.

### Ressources

En plus des outils, le serveur propose des **ressources**, qu’un agent peut lister, lire
et surveiller :

| Ressource | Ce qu’elle lit |
| --- | --- |
| `file:///…` | Le texte en direct de chaque fichier ouvert dans la fenêtre, modifications non enregistrées comprises |
| `editora://diagnostics` | Les diagnostics du serveur de langage de chaque fichier ouvert, par chemin (JSON) |
| `editora://reviews` | Les [fils de revue](/docs/code-review) ouverts du dépôt de la fenêtre (JSON) |
| `editora://git/status` | L’état Git de la fenêtre : branche, branche amont, en avance/en retard, fichiers modifiés (JSON) |

Seuls les fichiers ouverts sont des ressources : un fichier qui n’est pas ouvert dans Editora ne peut pas être lu
de cette façon. Un agent qui surveille des ressources est prévenu quand vous ouvrez ou fermez un fichier
et quand un fichier surveillé, les diagnostics ou l’état Git changent. Editora regarde
une fois par seconde, et seulement pendant qu’un agent écoute.

### Versions du protocole

Le serveur parle la révision MCP actuelle, **2026-07-28**, et les précédentes
de **2024-11-05** à **2025-11-25**. Un agent sur une révision plus ancienne commence
par `initialize` et obtient la révision qu’il a demandée ; un agent sur la révision
actuelle demande avec `server/discover`. Claude Code trouve tout seul la bonne.

### Modifier et enregistrer

`edit_buffer` remplace `old_text` par `new_text` dans un tampon ouvert, en passant par
l’historique d’annulation de l’éditeur. Rien n’est écrit sur le disque avant `save_buffer`.

- `old_text` doit être le texte exact à remplacer et doit apparaître une seule fois dans le
  tampon, sauf si `replace_all` vaut `true`.
- Pour remplacer tout le texte du tampon, l’agent passe
  `replace_whole_buffer: true` et aucun `old_text`. Une modification dont le
  `old_text` manque ou est vide est refusée, jamais élargie à tout le tampon. Un remplacement
  du tampon entier est aussi refusé quand le tampon a changé depuis la dernière lecture de l’agent
  avec `read_buffer` ; l’agent relit le tampon et réessaie.

### Modifications proposées

`propose_edit` prend les arguments de `edit_buffer` et une `reason` facultative, et
vous montre la modification avant qu’elle soit appliquée : un onglet **Proposition** avec un diff du
tampon actuel et après, la raison de l’agent, **Refuser** et **Accepter**. L’agent
attend votre réponse, jusqu’à 4 minutes.

- **Accepter** applique la modification en une seule étape annulable. Rien n’est enregistré.
- **Modifier** affiche le texte proposé dans un éditeur à la place du diff, pour que vous puissiez
  le changer d’abord (**Afficher le diff** revient en arrière ; le diff continue de montrer la
  proposition de l’agent, et une note indique que c’est votre texte qu’applique Accepter). L’agent reçoit
  `accepted_with_changes`, avec le texte tel que vous l’avez accepté.
- **Refuser** envoie à l’agent ce que vous avez tapé dans le champ à côté, le cas échéant,
  pour qu’il puisse essayer autre chose. Fermer l’onglet refuse aussi.
- Sans réponse au bout de 4 minutes, l’onglet se ferme et rien ne change ; l’agent apprend
  que le délai est dépassé. Une proposition venant de la connexion IDE de Claude Code attend jusqu’à
  30 minutes, puisque Claude Code attend de son côté tant que sa question est
  affichée ; Modifier y fonctionne aussi, et Claude Code écrit le texte que vous avez accepté.
- Un agent dont le client MCP prend en charge les **tâches** (MCP 2025-11-25, ou l’extension
  des tâches de 2026-07-28) obtient une réponse immédiate, une tâche, et demande votre
  décision plus tard ; une telle proposition attend jusqu’à 30 minutes, puisqu’aucune
  requête ne reste ouverte entre-temps. Si l’agent annule la tâche, l’onglet
  se ferme et rien ne change. Un client sans tâches attend comme ci-dessus, et
  annuler son appel (`notifications/cancelled`) ferme l’onglet de la même façon.
- Une fois que vous avez cliqué sur Accepter, la modification est appliquée et l’agent en est informé :
  une annulation qui arrive après est refusée.
- Fermer la fenêtre refuse ses propositions ouvertes, et l’agent apprend que la
  fenêtre a été fermée.
- Si vous tapez dans le fichier pendant que la proposition est ouverte, Accepter n’applique rien
  et l’agent est invité à relire le fichier : votre frappe n’est jamais
  écrasée.

Chaque modification d’agent est proposée de cette façon, sauf si vous désactivez **Paramètres → Serveur
MCP → Demander avant d’appliquer les modifications d’un agent** (ou exécutez **MCP : Demander avant d’appliquer
les modifications des agents** depuis la palette) : `edit_buffer` attend aussi votre réponse, et un refus revient à
l’agent sous forme d’erreur avec votre raison. L’option
est activée par défaut, et la mise à jour qui l’a rendue ainsi l’a aussi activée pour une installation
existante ; désactivée, `edit_buffer` s’applique immédiatement.

![Un onglet Proposition : Shelf.java : Claude Code propose cette modification de Shelf.java parce que chaque sous-total doit être arrondi au centime, un champ Pourquoi pas pour une raison renvoyée avec Refuser, les boutons Modifier, Refuser et Accepter, et un diff côte à côte de la seule ligne modifiée](/screenshots/docs/mcp-proposed-edit.png "La modification proposée par un agent, en attente d’Accepter ou Refuser.")

### Les commandes qu’exécute un agent

Avant que `execute_command` exécute une commande, Editora demande : *Exécuter « Git : Push » pour
Claude Code ?*, avec l’identifiant de la commande. Une commande peut lancer des programmes, modifier des fichiers
et pousser : **Ne pas exécuter** est donc le bouton par défaut.

- **Exécuter** l’exécute cette fois ; la commande suivante de l’agent fait de nouveau l’objet d’une question.
- **Toujours autoriser** l’exécute et retient cette commande : un agent l’exécute
  sans demander à partir de là. **MCP : Oublier les commandes d’agent toujours autorisées**
  les soumet toutes de nouveau à la question.
- **Ne pas exécuter**, fermer la question, ou l’absence de réponse au bout de 4 minutes n’exécute rien,
  et l’agent reçoit une erreur qui le dit.

Pour exécuter les commandes des agents sans demander, désactivez **Paramètres → Serveur MCP → Demander
avant d’exécuter les commandes d’un agent** (ou exécutez **MCP : Demander avant d’exécuter les commandes
des agents**).

`save_buffer` attend l’écriture. Son résultat est `saved` seulement quand le fichier est
sur le disque, et une erreur quand l’enregistrement a été refusé, a échoué ou est encore en attente.
`execute_command` indique seulement qu’une commande s’est exécutée : un agent qui a besoin de
savoir qu’un enregistrement a atteint le disque utilise `save_buffer` plutôt que d’exécuter `file.save`.

`save_buffer` ne fait jamais l’objet d’une question, même avec **Demander avant d’appliquer les modifications
d’un agent** activé. Ce paramètre protège les changements du texte d’un tampon ; un enregistrement ne change aucun
texte, il écrit ce que le tampon contient déjà : votre frappe et les modifications
déjà appliquées. Un agent peut donc enregistrer n’importe quel tampon ouvert qui a un fichier,
y compris du texte que vous avez tapé sans l’enregistrer encore. Il ne peut pas enregistrer un tampon
sans titre (il faut pour cela Enregistrer sous… dans l’éditeur) ni un fichier qu’il n’a pas le droit d’écrire (voir
[Quels fichiers un agent peut atteindre](#which-files-an-agent-can-reach)). C’est l’enregistrement
habituel de l’éditeur, et l’[Historique local](/docs/local-history),
s’il est activé, l’enregistre comme il enregistre les vôtres.

### Intelligence du code et historique local

Ces outils de lecture répondent comme le ferait l’éditeur, pour un fichier ouvert dans la fenêtre :

- `lsp_definition`, `lsp_references` et `lsp_hover` prennent une `line` et une
  `column` comptées à partir de 1 dans un fichier ouvert (le fichier actif quand `path` est omis) et interrogent
  son serveur de langage. Un emplacement dans une bibliothèque a pour chemin un URI comme `jdt://`.
- `workspace_symbols` trouve les symboles du projet par une partie de leur nom,
  via le serveur de langage du fichier actif.
- `spring_beans`, `spring_mappings` et `spring_live` répondent à partir du serveur de langage
  [Spring Boot](/docs/spring-boot#for-agents-spring_beans-spring_mappings-spring_live) :
  les beans du projet et la façon dont ils sont reliés, ses correspondances
  de requêtes, et les données en direct de l’application en cours d’exécution.
- `local_history` liste les révisions de l’Historique local d’un fichier ouvert, de la plus récente à la plus ancienne
  (heure, raison, libellé, taille), ou renvoie le texte d’une révision avec
  `revision` (0 est la plus récente).

Un fichier qu’aucun serveur de langage ne sert, un fichier qui n’est pas ouvert et un fichier
chiffré sont refusés avec la raison.

Deux autres lisent ce qu’affiche une fenêtre, sans rien exécuter :

- `test_results` donne la dernière exécution de tests de la fenêtre Résultats des tests : si
  elle est encore en cours, son code de sortie et ses compteurs, et chaque test qui n’a pas réussi,
  avec son message, sa trace de pile (jusqu’à 4 000 caractères), son fichier et sa ligne.
  `include_passed` liste aussi les tests réussis.
- `debug_state` donne la session de débogage active : son état (`SUSPENDED` pendant
  la pause), la pile d’appels, le cadre sélectionné, et les variables dans la mesure où vous
  les avez dépliées dans la fenêtre Débogage. Pour qu’un agent voie l’intérieur d’une
  variable, dépliez-la là.

### Débogage

Un agent peut aussi exécuter lui-même un test sous le débogueur, avec les mêmes outils
et les mêmes réponses que l’[Agent Editora](/docs/ai) :

- `debug_test` exécute le test à la ligne `line` du fichier situé à `path` (ou toute sa
  classe, avec `whole_class`) avec les points d’arrêt qu’il nomme dans `breakpoints` (des paires
  `path:line` absolues, séparées par des virgules), et répond avec l’endroit où il s’est arrêté : la
  pile d’appels et les variables du cadre en pause. Il attend jusqu’à `timeout`
  secondes (180 par défaut) un arrêt ou la fin.
- `debug_step` fait avancer le programme en pause (`continue`, `over`, `into`, `out`)
  et répond avec l’endroit où il s’arrête ensuite ; `evaluate` évalue une expression dans le
  cadre en pause ; `debug_stop` termine la session.
- `breakpoints` liste (`action: list`), pose ou retire (`set`, `remove`,
  avec `at` comme `path:line` absolu) des points d’arrêt de ligne. Ce sont vos propres
  points d’arrêt : l’éditeur les affiche.

Dans un dossier qu’une fenêtre IDE a ouvert, l’exécution est celle de cette fenêtre : elle apparaît dans sa
fenêtre Débogage. Dans un dossier où seule une session de l’[ADE](/docs/ade#the-agent-debugs-a-test)
travaille, c’est le débogueur propre au dossier qui l’exécute, pour les tests Java (Maven, Gradle),
Python et Node. `debug_test`, `debug_step`, `evaluate` et `debug_stop`
sont marqués comme des outils qui exécutent du code : votre agent vous demande donc avant de les utiliser, comme
il le fait avant tout outil de ce genre.

### Commentaires de revue

Un agent peut participer à la [revue de code](/docs/code-review) sur n’importe quel fichier d’un
dépôt Git, sans que vous ayez rien à ouvrir d’abord (voir
[Quels fichiers un agent peut atteindre](#which-files-an-agent-can-reach)) :

- `list_review_comments` liste les fils (d’un fichier, avec `path` ; du
  dépôt situé à `root`, voir plus bas), chacun
  avec ses lignes là où elles se trouvent maintenant, son état et ses commentaires.
- `add_review_comment` ouvre un fil sur des lignes d’un fichier, avec une
  `suggestion` facultative et, pour une remarque, une `severity` (`blocker`, `important`,
  `minor`, `nit`) et une `category`. Il apparaît après ces lignes dans l’éditeur,
  comme tout commentaire de revue, marqué comme venant de l’agent.
- `reply_to_review_comment` répond à un fil.
- `resolve_review_comment` résout un fil ouvert, avec une note indiquant ce qui
  a été fait ; la note est conservée et nomme l’agent.

Une remarque que vous avez écartée sur certaines lignes n’y est pas ajoutée de nouveau :
`add_review_comment` la refuse et donne votre raison à l’agent.

Ces outils ne modifient aucun fichier : ils n’écrivent que les fils de revue. Un commentaire ne se place
que sur un fichier que l’agent a le droit d’ouvrir (voir plus bas), et le fichier est ouvert dans une fenêtre
avant que le commentaire soit écrit, pour que vous le voyiez. Aucun n’atteint GitHub.

### Prompts

Le serveur propose aussi des **prompts**, que Claude Code affiche comme commandes slash
(`/mcp__editora__<name>`). Chacun est rédigé à partir de ce que contient la fenêtre à ce
moment-là :

| Prompt | Ce qu’il demande à l’agent |
| --- | --- |
| `review_changes` | Relire les modifications non validées du dépôt (les fichiers modifiés sont listés ; l’agent lit le diff avec `git`) et consigner chaque remarque avec `add_review_comment`. `focus` facultatif, p. ex. `security`, et `root` : le dépôt à relire. |
| `fix_open_comments` | Faire ce que demande chaque commentaire de revue ouvert et le résoudre avec une note, ou répondre en cas de désaccord. `path` facultatif : les commentaires d’un fichier ; `root` : ceux du dépôt. |
| `explain_selection` | Expliquer le code sélectionné dans l’éditeur, ou la ligne du curseur. |

### Quels fichiers un agent peut atteindre

Un outil qui nomme un fichier agit dans la fenêtre concernée : la fenêtre qui affiche
le fichier, sinon la fenêtre dont le dossier de projet le contient. Un agent atteint donc
les fichiers de toutes les fenêtres, quelle que soit la fenêtre qui a démarré le serveur ou qui a le focus, et
`list_open_files` liste les fichiers ouverts de toutes les fenêtres. Un outil qui ne nomme aucun
fichier agit sur la fenêtre à laquelle appartient le serveur MCP (la première qui l’a
activé) : `find_in_files` et `todo_scan` cherchent dans le projet de cette fenêtre, ainsi que
dans le texte non enregistré de ses tampons ouverts, et `todo_scan` donne le
fichier, la ligne et la colonne de chaque marqueur. L’agent d’une session de l’ADE peut passer `added_by_session` à
`todo_scan` pour n’avoir que les commentaires TODO, FIXME, XXX, HACK et NOTE et les tests ignorés
que ses propres modifications ont ajoutés, tels que les liste l’étape **Laissés en plan** de la session.
Il peut aussi appeler `coverage_of_changes` pour les lignes ajoutées par sa modification qu’aucun test
n’a exécutées d’après le rapport de couverture du dossier, telles que les liste la section
[Modifications non testées](/docs/ade#untested-changes) du panneau Exécuter, avec l’âge du rapport,
chaque fichier modifié depuis étant marqué comme périmé ; sans rapport, il indique quelle commande
en écrirait un. `get_selection` fait exception : il lit la fenêtre où vous
étiez en dernier, là où vous avez sélectionné le texte.

Un agent qui travaille dans un autre checkout ou un autre worktree le nomme avec **`root`**, le
chemin absolu du dépôt (ou d’un dossier qu’il contient) : `git_status`,
`find_in_files`, `todo_scan`, `list_review_comments` et les prompts `review_changes` et
`fix_open_comments` répondent alors pour ce dépôt, depuis la fenêtre
dont le projet le contient, quelle que soit la fenêtre qui a démarré le serveur. Quand aucune fenêtre ne
l’a, son dépôt s’ouvre comme projet dans une fenêtre à lui, comme pour
`open_file` plus bas. Un `root` inaccessible (hors de tout dépôt Git, par exemple) est
refusé, jamais remplacé par l’état d’un autre dépôt. Sans `root`, ces outils
répondent pour la fenêtre du serveur, comme avant ; les ressources `git-status` et `reviews`
le font toujours.

Editora ne devine pas le dépôt d’après ce que l’agent a ouvert en dernier : un seul
serveur sert tous les clients connectés, si bien qu’une session CLI qui relit un worktree
et une session de bureau dans une autre orienteraient mutuellement leurs réponses. Rien d’un [fichier chiffré](/docs/encrypted-files)
n’atteint un agent : `read_buffer` le refuse, `find_in_files` et `todo_scan`
le laissent de côté, et `get_selection` n’y donne aucun texte sélectionné.

`open_file` sélectionne un fichier là où il est déjà ouvert, ou l’ouvre dans la fenêtre
dont le **dossier de projet** le contient. Quand aucune fenêtre ne l’a, un fichier d’un **dépôt
Git** s’ouvre tout de même, sans aucune action de votre part : le dépôt devient un
projet dans une fenêtre à lui, comme le ferait **Ouvrir un dossier**, et la fenêtre
passe au premier plan pour que vous voyiez ce que l’agent a ouvert. `add_review_comment` fait de même
pour un fichier qu’aucune fenêtre n’a, avant d’écrire le commentaire. Relire une branche
extraite dans un autre worktree fonctionne tout simplement. Avec les projets désactivés, le fichier
s’ouvre plutôt dans la fenêtre du serveur.

Ouvrir un dépôt de cette façon n’approuve rien : ses serveurs de langage, ses configurations de build
et d’exécution attendent votre approbation comme pour tout dossier que vous ouvrez. `open_file`
refuse un fichier situé dans **aucun dépôt Git ni aucun projet ouvert** (comme un fichier
de votre dossier personnel), un fichier d’un dépôt qui contient votre dossier personnel (un
dépôt de dotfiles), les métadonnées de gestion de versions comme `.git/`, et le
[dossier de configuration](/docs/configuration) d’Editora. Un lien compte là où il mène. Une requête
refusée indique à l’agent que vous devez ouvrir le fichier vous-même.

Les fichiers que vous ouvrez vous-même, où qu’ils soient, peuvent être lus et modifiés par
l’agent comme tout autre tampon ouvert, à une exception près : `edit_buffer` et
`save_buffer` refusent un tampon dont le fichier se trouve dans le
[dossier de configuration](/docs/configuration) d’Editora, dans des métadonnées de gestion de versions comme
`.git/`, ou dans le propre dossier `.editora/` d’un projet. Paramètres, raccourcis, extensions
et hooks Git peuvent faire exécuter des commandes à l’éditeur ou à Git, et le `.editora/`
d’un projet contient ses commandes de serveurs de langage, ses configurations d’exécution partagées et ses
revues, qu’Editora exécute au prochain redémarrage ou à la prochaine exécution ; aucun d’eux n’est donc
écrit pour le compte d’un agent, liens vers eux compris. Un agent peut toujours les lire,
et `propose_edit` les refuse aussi.
L’[Agent IA](/docs/ai#ai-agent) a la même limite.

### Extensions et approbation

Activer les extensions et les installer sont vos décisions, jamais celles d’un agent,
et il en va de même pour approuver un dossier. `execute_command` refuse toute commande dont l’identifiant
mentionne l’approbation (comme `workspace.trustFolder` et
`lsp.trustProjectSettings`) et les exclut de `list_commands`.
`execute_command` refuse **Affichage : Activer/désactiver les extensions** (`view.togglePlugins`) et
toute commande **Extensions :** : parcourir et installer (`plugins.browse`,
`plugins.installFromDisk`), l’exigence de registre signé
(`plugins.toggleRequireSignature`) et l’adresse du registre
(`plugins.setRegistryUrl`). Elles sont exclues de `list_commands`, et une requête refusée
indique à l’agent de vous demander de l’exécuter. Supprimer une extension ne se fait que depuis
Paramètres → Extensions, et `edit_buffer` et `save_buffer` refusent les fichiers du
dossier des extensions et `plugins.json`, qui se trouvent dans le dossier de configuration.

`execute_command` refuse aussi les commandes qui décident de ce qu’un agent peut faire
sans demander : les interrupteurs d’approbation MCP (`mcp.toggleEditApproval`,
`mcp.toggleCommandApproval`), l’activation ou la désactivation de MCP ou de la connexion Claude Code,
le fait de donner à l’Agent IA les outils d’Editora, et les filets de sécurité dont dépend une modification :
le mode lecture seule, l’Historique local, la récupération après plantage, l’enregistrement en administrateur, l’exécution
distante et les images distantes. Elles sont aussi exclues de `list_commands`.

Un agent peut toujours exécuter les commandes qu’ajoute une extension activée.

### Vérification des arguments

Chaque outil valide ses arguments avant de faire quoi que ce soit :

- Un argument que l’outil ne définit pas est refusé, avec les noms acceptés dans
  l’erreur, si bien qu’un argument mal orthographié ne peut pas être ignoré en silence.
- Un `path` doit être absolu. Un chemin vide ou relatif est refusé. Les outils qui
  prennent un `path` facultatif utilisent le tampon actif quand il est omis.

## Activation et connexion

1. Activez-le dans **Paramètres → Serveur MCP** (ou exécutez **Affichage : Activer/désactiver le serveur MCP**,
   `view.toggleMcp`), et acceptez l’avertissement de sécurité.
2. Cliquez sur **Copier la commande de connexion** sur la page des paramètres, cliquez sur l’indicateur **MCP**
   de la barre d’état, ou exécutez **MCP : Copier la commande de connexion** (`mcp.copyEndpoint`).
   Cela copie une ligne comme celle-ci, avec le lanceur de votre installation :

   ```bash
   claude mcp add --scope user editora -- editora mcp
   ```

   Collez-la une fois dans un terminal. Claude Code démarre ensuite
   [`editora mcp`](/docs/cli#connecting-an-agent-over-mcp), qui relaie vers
   l’éditeur en cours d’exécution et le retrouve après un redémarrage ou un nouveau jeton : il n’y a
   donc rien à reconfigurer. Avec `--scope user`, cela fonctionne dans tous les dossiers où vous
   lancez Claude Code.
3. La ligne **Serveur** de la page affiche **En marche sur** l’URL du point d’accès, ou **Arrêté**.
   Le point d’accès est aussi écrit dans `mcp-endpoint.json` de votre
   [dossier de configuration](/docs/configuration) pour être découvert.

Si Claude Code démarre avant Editora, ou si le serveur est arrêté, il voit tout de même les
outils, et chaque appel répond qu’Editora doit être démarré avec son serveur MCP
activé.

### L’extension Claude Code

Au lieu de `claude mcp add`, vous pouvez installer l’extension Claude Code d’Editora. Elle configure
`editora mcp` pour vous et ajoute deux skills : l’une pour relire une modification et laisser
les remarques sous forme de [commentaires de revue](/docs/code-review), l’autre pour modifier les fichiers que vous
avez ouverts sans perdre les modifications non enregistrées. Depuis la racine d’un checkout d’Editora :

```bash
claude plugin marketplace add ./integrations/claude-code
claude plugin install editora@editora
```

Si `editora` n’est pas dans votre `PATH`, ajoutez `--config editora_bin=` suivi du lanceur
qu’affiche **Copier la commande de connexion**. Les skills ne pré-approuvent que les outils en lecture seule
d’Editora : Claude Code demande toujours avant d’utiliser un outil qui change quelque chose.

L’extension atteint l’Editora qui utilise le dossier de configuration habituel. Pour atteindre un Editora
démarré avec `--dev`, démarrez Claude Code avec `EDITORA_DEV=1` défini ; pour un Editora démarré
avec un autre dossier de configuration, définissez `EDITORA_CONFIG_DIR` sur ce dossier (comme vous le faites peut-être
déjà pour Editora). Le serveur et les hooks de l’extension les transmettent tous deux.

Les hooks de l’extension signalent à Editora quand Claude Code s’apprête à modifier un fichier et
quand son tour se termine : **Agent : Revoir les modifications** affiche ainsi chaque tour. Un tour que vous
interrompez se termine quand vous envoyez le prompt suivant ; la fin d’un sous-agent ne termine pas
le tour.

### Connexion par HTTP

Pour un agent qui se connecte à une URL au lieu de démarrer un programme, **Copier la commande
HTTP** (**MCP : Copier la commande HTTP**, `mcp.copyHttpEndpoint`) copie une
commande `claude mcp add --transport http` avec l’URL du point d’accès et le jeton. Cette
commande n’est valable que jusqu’à ce que le serveur s’arrête ou reçoive un nouveau jeton : copiez-la de nouveau
après un redémarrage.

![Paramètres sur la page Serveur MCP : l’interrupteur Activer le serveur MCP activé, et la ligne Serveur indiquant En marche sur un point d’accès http://127.0.0.1 avec les boutons Copier la commande de connexion et Nouveau jeton](/screenshots/docs/settings-mcp.png "Paramètres → Serveur MCP pendant que le serveur tourne, avec le bouton qui copie la commande de connexion.")

## Claude Desktop

Claude Desktop peut utiliser les mêmes outils grâce à l’extension **Editora** située dans
[`integrations/claude-desktop`](https://github.com/adriandeleon/Editora/tree/master/integrations/claude-desktop).
Ouvrez son `editora.mcpb` avec Claude Desktop et, quand il demande l’**Editora
command**, gardez `editora` ou donnez le chemin complet qu’affiche **Copier la commande
de connexion**. Editora doit être en cours d’exécution, avec le serveur MCP activé. Pour
un Editora démarré avec `--dev`, activez le paramètre **Development
instance** de l’extension ; pour un Editora démarré avec un autre dossier de configuration, indiquez ce
dossier comme **Config folder**.

## La connexion IDE de Claude Code (expérimental)

Claude Code peut aussi se connecter à un éditeur comme le font ses extensions VS Code et JetBrains.
**Paramètres → Serveur MCP → Laisser Claude Code se connecter comme à un IDE (expérimental)**
(ou **Claude Code : Activer ou désactiver la connexion IDE (expérimental)**) l’active pour chaque fenêtre,
avec l’interrupteur du serveur MCP :

- La fenêtre écrit un fichier de verrou dans `~/.claude/ide` (`$CLAUDE_CONFIG_DIR/ide`
  quand il est défini). Le fichier nomme le dossier de projet de la fenêtre et contient un
  jeton aléatoire, et vous seul pouvez le lire. Fermer la fenêtre ou désactiver le
  paramètre supprime le fichier.
- Dans Claude Code, exécutez `/ide` et choisissez Editora. Un `claude` démarré dans l’un des
  terminaux d’Editora se connecte tout seul à la fenêtre de ce terminal.
- Quand Claude Code vous demande l’autorisation pour une modification, le changement s’ouvre dans
  Editora sous forme d’onglet de diff **Proposition**. **Accepter** laisse Claude Code écrire le
  changement, et votre fichier ouvert l’affiche ; **Refuser** le rejette. Un fichier que Claude
  Code est en train de créer apparaît comme nouveau. Si vous répondez plutôt dans Claude Code, l’onglet
  se ferme. En mode auto, Claude Code ne demande pas, donc aucun diff ne s’ouvre.
- Ce que vous sélectionnez est envoyé à Claude Code au fur et à mesure, pour qu’il sache ce que
  « ceci » désigne. **Claude Code : Envoyer la sélection** envoie les lignes sélectionnées sous forme de
  @-mention. Claude Code peut aussi demander les fichiers ouverts, les diagnostics (avec
  leurs plages) et l’état non enregistré, et il peut ouvrir et enregistrer des fichiers.

Anthropic ne documente pas cette connexion. Editora suit le comportement des extensions
tel que d’autres l’ont décrit : une mise à jour de Claude Code peut donc la casser.
Le serveur MCP et `editora mcp` restent la voie prise en charge.

## Sécurité

Le serveur n’écoute que sur la boucle locale (jamais sur le réseau), exige le jeton
bearer, reste désactivé jusqu’à ce que vous l’activiez, et affiche d’abord un avertissement de sécurité.
`open_file` n’ouvre que des fichiers de projets ouverts et de dépôts Git, jamais l’un
des fichiers propres à votre dossier personnel, et les outils d’écriture refusent le dossier de configuration
et les métadonnées de gestion de versions (voir
[Quels fichiers un agent peut atteindre](#which-files-an-agent-can-reach)). Malgré cela,
`execute_command` peut exécuter presque n’importe quelle commande (pas celles des extensions ni de l’approbation ;
voir [Extensions et approbation](#plugins-and-trust)), si bien que chacune fait d’abord l’objet d’une question
sauf si vous désactivez cela (voir [Les commandes qu’exécute un agent](#commands-an-agent-runs)),
et les modifications des agents vous sont d’abord montrées. Ne connectez que des agents de confiance.
Aucun outil MCP ne peut lire le texte d’un
[fichier chiffré](/docs/encrypted-files#what-editora-keeps-out-of-an-encrypted-file) ouvert. Le mode
interface simple le désactive.

`mcp-endpoint.json` contient l’URL du point d’accès **et le jeton bearer**. Là où le
système de fichiers prend en charge les permissions POSIX (donc pas sous Windows), Editora réserve le
fichier à votre compte utilisateur. Il supprime le fichier quand le serveur s’arrête et
l’exclut d’Exporter la configuration. Le jeton est la seule chose qui empêche un autre
programme de votre ordinateur de piloter l’éditeur : tout programme capable de lire
ce fichier peut donc se connecter. Le port et le jeton changent à chaque démarrage du serveur.
`editora mcp` les lit dans le fichier pour chaque message, si bien qu’un agent configuré
avec la commande de connexion continue de fonctionner ; un agent configuré avec la commande HTTP en a
de nouveau besoin. La commande de connexion elle-même ne contient aucun jeton.

**Nouveau jeton** dans Paramètres → Serveur MCP remplace le jeton pendant que le serveur continue
de tourner sur le même port, et réécrit `mcp-endpoint.json`. Tout agent configuré
avec la commande HTTP est refusé à partir de là, et ses flux de notifications ouverts
sont fermés ; donnez-lui la nouvelle commande. Les agents connectés via `editora mcp` récupèrent
le nouveau jeton tout seuls : l’ancien jeton continue de fonctionner jusqu’à ce que le fichier contienne
le nouveau.

`editora mcp` n’envoie le jeton qu’à une adresse `http://` simple sur l’interface de boucle locale de cet
ordinateur ; il ignore un fichier de point d’accès qui en nomme une autre.

Une requête envoyée par une page web (dont l’`Origin` n’est pas cet ordinateur) est
refusée, même avec le jeton : un site ouvert dans votre navigateur ne peut donc pas atteindre
l’éditeur.

Commandes : `view.toggleMcp`, `mcp.copyEndpoint`, `mcp.copyHttpEndpoint`.

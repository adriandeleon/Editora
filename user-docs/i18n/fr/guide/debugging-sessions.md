---
title: Sessions de débogage et attachement
description: "Plusieurs sessions à la fois, configurations launch.json, ensembles, attachement à un programme en cours d’exécution ou distant, et ouverture d’un core dump."
source: 7a7b54d225fe
---

Fait partie de [Débogage](/docs/debugging), qui démarre une session, décrit la fenêtre Débogage et liste toutes les commandes du débogueur.

Outre Démarrer / Continuer et **Déboguer le fichier** sur le fichier courant, une session peut
démarrer depuis une configuration launch.json, un ensemble, un programme déjà
en cours d’exécution, un serveur de débogage distant ou un core dump.

## Plusieurs sessions

Editora peut déboguer plusieurs programmes à la fois, chacun dans sa propre session : un
serveur et son client, ou un programme et l’un de ses tests. Commencez à déboguer
un autre fichier pendant qu’une session tourne, avec F5, **Déboguer le fichier** ou **Déboguer le test
au curseur**, et Editora demande quoi faire :

- **Déboguer les deux** débogue le nouveau fichier dans sa propre session, à côté de celle
  qui tourne.
- **Arrêter et déboguer** arrête la session et débogue plutôt le nouveau fichier.
- **Annuler** laisse les choses en l’état.

![La question Déboguer un autre fichier ? : main.go est en cours de débogage. Déboguer aussi shelf_test.go, dans sa propre session, ou arrêter main.go et déboguer plutôt shelf_test.go ? avec les boutons Arrêter et déboguer, Annuler et Déboguer les deux](/screenshots/docs/debug-both-question.png "Déboguer un autre fichier pendant qu’une session tourne demande d’abord.")

Pendant qu’une session est en pause, F5 la continue au lieu de demander : démarrez alors un autre
fichier avec **Déboguer le fichier** ou **Déboguer le test au curseur**. **Déboguer les deux** est
proposé à côté d’une session qui a démarré : pendant qu’une session est encore en préparation
(son build, par exemple), la question ne propose que **Arrêter et déboguer** et **Annuler**.
Demander à déboguer un fichier qu’une session débogue déjà ne démarre rien : cette
session est affichée, et la barre d’état le signale.

Avec deux sessions ou plus, une rangée d’onglets en haut de la fenêtre Débogage a un
onglet par session, avec son fichier (ou son test) et son état, comme *main.go ·
suspendu*. Cliquez sur un onglet pour afficher cette session. Chaque session a sa propre console,
sa pile d’appels, ses variables et son [historique de débogage](/docs/debugging-threads#debug-history). La barre d’outils, les
touches du débogueur, la ligne d’exécution, les valeurs en ligne et les survols suivent la session
affichée. Une session qui s’arrête s’affiche d’elle-même, pour que vous voyiez où elle s’est arrêtée ;
un arrêt sur un [point d’arrêt d’enregistrement](/docs/debugging-breakpoints#recording-breakpoints) ne change pas de session.
Les points d’arrêt, la mise en sourdine, les points d’arrêt sur exceptions et les valeurs hexadécimales s’appliquent à toutes
les sessions.

![La fenêtre Débogage avec deux sessions Go : les onglets main.go · suspendu et TestCheckoutTotals · suspendu au-dessus de la barre d’outils, Tout arrêter à droite, et la session du test affichée, en pause à la ligne 8 de shelf_test.go avec lines et total dans Variables](/screenshots/docs/debug-sessions.png "Un programme et l’un de ses tests, chacun dans sa propre session.")

**Arrêter** arrête la session affichée. **Tout arrêter**, à droite des onglets quand
deux sessions ou plus tournent, les termine toutes ; c’est aussi dans le menu **Exécuter** et dans
la palette sous le nom **Débogage : Arrêter toutes les sessions** (`debug.stopAll`). Une session qui
se termine garde son onglet et sa sortie, marquée *terminée*, jusqu’à ce que vous fermiez l’onglet avec
son ×, ou avec **Débogage : Fermer la session terminée** (`debug.closeEndedSession`) pendant
qu’elle est affichée. **Débogage : Changer de session de débogage…** (`debug.switchSession`) choisit au
clavier la session à afficher. Une fenêtre conserve jusqu’à huit sessions : au-delà,
une nouvelle prend la place de la plus ancienne session terminée.

Une [configuration launch.json](#launchjson-configurations) démarrée pendant qu’une
session tourne est déboguée à côté d’elle, comme dans VS Code, sans demander. Un
[ensemble](#compounds) démarre plusieurs programmes à la fois, et les
[sous-processus](/docs/python#debugging) d’un programme Python ont leurs propres sessions.

## Configurations launch.json

**Débogage : Démarrer une configuration…** (`debug.startConfiguration`, dans **Exécuter ▸ Lancer
et attacher**) liste les configurations du `.vscode/launch.json` du projet, ou
du plus proche au-dessus du fichier actif, et ses [ensembles](#compounds), et
démarre celle que vous choisissez comme le ferait VS Code. Une configuration démarrée pendant qu’une
session tourne est déboguée à côté d’elle, dans sa propre session
([Plusieurs sessions](#several-sessions)). Tapez pour filtrer la liste ; la dernière configuration démarrée est
listée en premier. Sans `launch.json`, la barre d’état le signale.

| `type` | Débogueur |
| --- | --- |
| `lldb`, `codelldb` | CodeLLDB, pour Rust, C ou C++. Son champ `cargo` exécute d’abord Cargo et débogue le programme que Cargo a compilé |
| `gdb` | le mode adaptateur de débogage propre à GDB (GDB 14 ou ultérieur) ; s’attache par `pid` |
| `cppdbg` | GDB, ou CodeLLDB quand `MIMode` vaut `lldb` ; s’attache par `processId` |
| `go` | Delve, avec `exec` pour un programme que vous avez compilé vous-même ; `"mode": "remote"` avec un `port` s’attache à un Delve sans interface ([S’attacher à un programme Go distant](#attach-to-a-remote-go-program)) |
| `debugpy`, `python` | debugpy ; un attachement se connecte à son adresse `connect` |
| `node`, `pwa-node` | vscode-js-debug ; un attachement se connecte à ses `address` et `port` |
| `java` | le débogueur Java : `mainClass`, `projectName`, `args`, `vmArgs`, `cwd` et `env` ; il ne peut pas s’attacher (utilisez [Débogage : Attacher](/docs/debugging#commands-and-menus)) |
| `coreclr` | netcoredbg, `program` étant l’assembly compilé ; s’attache par `processId` |
| `rdbg` | rdbg, avec `useBundler` pour `bundle exec` ; un attachement se connecte à un `debugPort` local |
| `php` | PHP Debug ; sans `program`, il écoute Xdebug |
| `bashdb` | Bash Debug, qui lance un script sous bashdb ; il ne peut pas s’attacher |
| `lua-local` | [Local Lua Debugger](/docs/lua#debugging), qui lance son `program` (`lua` et `file`) avec ses `args` ; il ne peut pas s’attacher |
| `PowerShell` | [PowerShell Editor Services](/docs/powershell#debugging), qui lance un `script` (un fichier ou une commande) avec ses `args` ; il ne peut pas s’attacher |
| `chrome`, `msedge`, `pwa-chrome`, `pwa-msedge` | vscode-js-debug pilotant un [navigateur](/docs/javascript-typescript#debugging-in-a-browser) : un lancement nécessite une `url` ou un `file` ; un attachement se connecte à son `port` |
| `firefox` | vscode-firefox-debug pilotant [Firefox](/docs/javascript-typescript#debugging-in-a-browser), lancé ou auquel il s’attache |
| `mix_task` | [ElixirLS](/docs/elixir#debugging), qui exécute une `task` Mix avec ses `taskArgs` ; il ne peut pas s’attacher |

Un [adaptateur de débogage à vous](/docs/debugging-adapters#debug-adapters-of-your-own) est lui aussi utilisé par son
`type`. Tout autre type, comme le `dotnet` de C# Dev Kit ou le `dart` de l’extension
Dart, est refusé avec un message ; Dart et Flutter démarrent plutôt depuis
[Démarrer / Continuer](/docs/dart#debugging).

Le fichier est lu comme VS Code le lit : les commentaires et les virgules finales sont autorisés,
et les parties `linux`, `osx` et `windows` d’une configuration s’appliquent sur ce système,
fusionnées avec le reste (un `env` présent dans les deux reçoit les variables des deux). Un
`envFile` (syntaxe `.env`) est lu au démarrage de la session, après la
`preLaunchTask`, et ses variables sont ajoutées à `env`, qui l’emporte quand les deux
en nomment une, quel que soit le débogueur qui exécute la configuration. Une configuration `attach`
pour Python ou Node.js est envoyée telle quelle : ses
`pathMappings`, `localRoot`/`remoteRoot`, `justMyCode` ou `skipFiles` s’appliquent donc.

- **Variables :** `${workspaceFolder}`, `${file}` et le reste de la famille `${file…}`,
  `${relativeFile}`, `${lineNumber}`, `${selectedText}`, `${env:NAME}`,
  `${userHome}` et `${pathSeparator}` sont remplies. `${input:id}` demande
  sa valeur une fois par démarrage, sous forme de liste où choisir (`pickString`) ou de champ de saisie
  (`promptString`), avant que quoi que ce soit ne s’exécute. `${command:…}` et `${config:…}` nomment
  les commandes et les paramètres propres à VS Code : ils sont donc refusés avec un message.
- **`preLaunchTask` :** une tâche de `.vscode/tasks.json` qui est une commande `shell` ou
  `process` s’exécute d’abord, dans la console de débogage, après qu’Editora a enregistré les
  fichiers modifiés du dossier. La commande est le propre code du dossier : dans un dossier
  que vous n’avez pas approuvé, elle vous demande donc d’abord
  d’[approuver le dossier](/docs/trusted-folders), en nommant la commande ;
  refuser n’exécute rien. **Redémarrer** exécute de nouveau la tâche. Elle s’exécute dans le
  dossier que nomme son `options.cwd`, avec son `options.env`, et un `${input:…}`
  qu’elle utilise est lui aussi demandé. Tout autre type de tâche, ou une tâche avec `dependsOn`,
  n’est pas exécuté : la barre d’état vous dit de l’exécuter d’abord vous-même. Pas plus qu’une
  tâche d’arrière-plan (`isBackground`, un observateur ou un serveur), qui ne se termine jamais :
  démarrez-la vous-même, puis démarrez la session.
- **`postDebugTask` :** une tâche de `tasks.json`, des mêmes types, qui s’exécute
  à la fin de la session, dans la console de débogage après la sortie du programme.
  **Redémarrer** l’exécute avant la `preLaunchTask` et le nouveau lancement, comme le fait VS Code,
  et relance même quand la tâche échoue.
- **`serverReadyAction` :** Editora surveille la sortie du programme pour y trouver
  l’adresse du serveur, et la première fois qu’il la voit, ouvre l’adresse ou
  la débogue :

  ```json
  {
    "name": "Server", "type": "node", "request": "launch",
    "program": "${workspaceFolder}/server.js",
    "serverReadyAction": { "action": "debugWithChrome", "killOnServerStop": true }
  }
  ```

  - `pattern` : une expression régulière cherchée dans chaque ligne de sortie, sans
    tenir compte de la casse, codes de couleur retirés. C’est `listening on.* (https?://\S+|[0-9]+)`
    quand vous l’omettez, ce qui correspond à « listening on port 3000 » et à
    « Now listening on: https://localhost:5001 ».
  - `uriFormat` : l’adresse construite à partir de ce qu’a capturé le premier groupe du motif,
    `%s` le représentant. Un numéro de port donne `http://localhost:%s` et
    une adresse se donne elle-même. Un motif sans groupe utilise `uriFormat` tel quel.
  - `action` : `openExternally` (par défaut) ouvre l’adresse dans votre
    navigateur. `debugWithChrome` et `debugWithEdge` l’ouvrent dans Chrome ou Edge
    sous le débogueur, dans une session à côté de celle du serveur, avec `webRoot`
    (le dossier de l’espace de travail, sauf si vous le définissez) pour les scripts de la page.
    `startDebugging` démarre une autre configuration : celle appelée `name`, ou
    celle donnée par `config`.
  - `killOnServerStop` : quand la session du serveur se termine, la session que
    l’adresse a démarrée s’arrête aussi.

  La console de débogage indique ce qui a été fait de l’adresse. La sortie du programme
  n’est surveillée que dans la console de débogage : un programme que vous exécutez dans un onglet Terminal
  ([entrée du programme](/docs/debugging#program-input-in-the-debug-console)) n’est pas surveillé.

## Ensembles

Un ensemble démarre plusieurs configurations à la fois, chacune dans sa propre
session ([Plusieurs sessions](#several-sessions)), dans l’ordre où il les liste : un
serveur et son client, par exemple. Il vient du `.vscode/launch.json` du projet,
ou des configurations d’exécution enregistrées du projet lui-même.

Un **ensemble launch.json** est une entrée `compounds`, lue comme VS Code la lit.
**Débogage : Démarrer une configuration…** le liste à côté des configurations, sous la forme
*ensemble · 2 configurations* :

```json
{
  "version": "0.2.0",
  "configurations": [
    { "name": "Server", "type": "debugpy", "request": "launch", "program": "${workspaceFolder}/server.py" },
    { "name": "Client", "type": "debugpy", "request": "launch", "program": "${workspaceFolder}/client.py" }
  ],
  "compounds": [
    { "name": "Server and client", "configurations": ["Server", "Client"], "stopAll": true }
  ]
}
```

- `configurations` : les configurations qu’il démarre, par nom.
- `preLaunchTask` : une tâche qui s’exécute une seule fois, avant toutes. La
  `preLaunchTask` propre à chaque configuration s’exécute toujours avant cette configuration.
- `stopAll` : arrêter une session de l’ensemble les arrête toutes.

Un `${input:…}` qu’utilisent plusieurs de ses configurations n’est demandé qu’une fois. Quand un
ensemble nomme une configuration absente du fichier, rien ne démarre, et la
barre d’état nomme celle qui manque.

Un **ensemble de configurations d’exécution** débogue ensemble les
[configurations d’exécution](/docs/run-debug#run-configurations) enregistrées du projet. **Débogage : Modifier
les ensembles…** (`debug.editCompounds`, dans **Exécuter ▸ Lancer et attacher**) ouvre la
fenêtre **Ensembles** : les ensembles du projet à gauche et, pour celui
sélectionné, son **Nom**, les **Configurations d’exécution à déboguer ensemble** à cocher,
et **En arrêter une les arrête toutes**. **Ajouter** (`debug.addCompound`) crée un ensemble, **Supprimer**
le supprime, et **Déboguer** le démarre. Chaque modification est enregistrée au fur et à mesure, avec
le projet. Les configurations cochées démarrent dans l’ordre où les configurations
d’exécution sont listées, chacune déboguée comme **Déboguer une configuration d’exécution
enregistrée** la débogue : chacune doit donc être d’un type qui peut être débogué (voir
[Ce qu’une configuration peut lancer](/docs/run-debug#what-a-configuration-can-launch)).

![La fenêtre Ensembles : un ensemble nommé Server and worker à gauche ; à droite son Nom, la liste Configurations d’exécution à déboguer ensemble avec API server et Restock worker cochées et Web client et Price check non cochées, En arrêter une les arrête toutes coché, et les boutons Ajouter, Supprimer, Déboguer et Fermer](/screenshots/docs/debug-compounds.png "Un ensemble de deux configurations d’exécution enregistrées, créé dans Débogage : Modifier les ensembles….")

**Débogage : Démarrer un ensemble…** (`debug.startCompound`, dans **Exécuter ▸ Lancer et attacher**) liste
les deux sortes, celles du projet d’abord. Tapez pour filtrer ; **Nouvel ensemble…**, en dernier dans
la liste, ouvre la fenêtre Ensembles sur un nouvel ensemble.

Les sessions d’un ensemble font leur build en même temps. Quand l’ensemble les arrête
toutes, **Arrêter** dans n’importe laquelle de ses sessions arrête toutes celles qui tournent encore.
**Tout arrêter** arrête toutes les sessions, d’un ensemble ou non, et un programme qui se termine de
lui-même ne termine que sa propre session.

## Attacher à un processus

**Débogage : Attacher à un processus…** (`debug.attachToProcess`, dans **Exécuter ▸ Lancer et
attacher**) liste les programmes Java, Node.js, Python, Go, Rust, C et C++
en cours d’exécution sur cette machine sous votre utilisateur, pour que vous puissiez vous attacher à l’un d’eux sans taper son adresse.
C’est aussi la dernière ligne, *Un programme de cette machine…*, de la
[liste Attacher](/docs/java#starting-a-java-session) qu’affiche un fichier Java une fois que le projet s’est
déjà attaché. Tapez pour filtrer la liste. Les programmes à l’écoute d’un
débogueur viennent en premier :

- une **JVM** démarrée avec l’agent JDWP en serveur sur un port fixe, comme
  `-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=5005` (ou
  `-Xrunjdwp:…`). Une JVM démarrée avec `server=n` ou `address=0` ne permet pas
  de s’attacher ;
- un **Node.js** démarré avec `--inspect`, `--inspect-brk` ou `--inspect-wait`
  (port 9229, sauf s’il en nomme un autre) ;
- un programme **Python** démarré sous debugpy avec
  `python -m debugpy --listen 5678 app.py` ;
- n’importe quel programme **Go**, sous Linux et macOS. Delve s’y attache par son identifiant
  de processus : il ne nécessite donc aucune option ; Editora reconnaît un programme Go en lisant son
  exécutable ;
- un programme **Rust**, **C** ou **C++** compilé avec les informations de débogage, sous
  Linux. CodeLLDB s’y attache par son identifiant de processus. Editora distingue un programme Rust
  d’un programme C ou C++, listé comme *Natif (C, C++)*, en lisant son
  exécutable. Un programme compilé sans informations de débogage n’est pas listé.

Chaque ligne nomme la classe principale, le jar, le script ou le programme et l’identifiant de processus, et
en dessous le type de programme et l’endroit où il écoute, comme *Java · à l’écoute
sur localhost:5005*, *Go · Delve s’attache par l’identifiant du processus* ou *Natif (C, C++) ·
CodeLLDB s’attache par l’identifiant du processus*. Un programme de ces types démarré sans débogage est
listé aussi, avec ce avec quoi le démarrer à la place : *non démarré pour le débogage
(démarrez-le avec --inspect)*. Choisir une telle ligne affiche la même chose dans la barre d’état
et n’attache rien. Quand aucun de ces programmes ne tourne, la liste le signale.

![La liste Attacher à un processus par-dessus Main.java : com.example.inventory.InventoryServer (pid 11), Java · à l’écoute sur localhost:5005 ; server.js (pid 13), Node.js · à l’écoute sur localhost:9229 ; worker.py (pid 15), Python · à l’écoute sur localhost:5678 ; puis com.example.inventory.ReportJob (pid 12) et watch.js (pid 14), non démarrés pour le débogage, chacun avec ce avec quoi le démarrer](/screenshots/docs/debug-attach-to-process.png "Attacher à un processus : les programmes à l’écoute d’un débogueur viennent en premier, puis ceux démarrés sans débogage.")

Choisir un programme à l’écoute y attache le bon débogueur et ouvre la
fenêtre Débogage. **Arrêter** détache : le programme continue de tourner, et vous pouvez vous attacher
de nouveau.

- **Java** s’attache comme le fait [Attacher à un programme en cours](/docs/java#starting-a-java-session),
  par un fichier Java du projet du programme : l’onglet actif s’il en est
  un, sinon le premier onglet Java ouvert. Sans fichier Java ouvert, la barre d’état
  vous demande d’en ouvrir un, car le débogueur trouve les classes du programme par
  lui. L’adresse est ajoutée à la liste Attacher du projet : ainsi,
  **Débogage : Rattacher** y revient.
- **Node.js** s’attache par vscode-js-debug, comme le fait
  [S’attacher à un programme en cours d’exécution](/docs/javascript-typescript#debugging).
- **Python** se connecte au debugpy présent dans le programme : Editora n’a donc pas besoin
  de son propre debugpy. Un programme qui écoute seulement sur une autre adresse réseau de
  cette machine, et non sur `localhost`, ne permet pas encore de s’attacher.
- **Go** attache [Delve](/docs/go#debugging) au processus, avec les points d’arrêt
  des fichiers Go du projet. Sous Linux, un débogueur ne peut s’attacher à un programme qu’il
  n’a pas démarré que si `kernel.yama.ptrace_scope` vaut 0, ce que beaucoup de
  distributions ne font pas par défaut ; `sudo sysctl kernel.yama.ptrace_scope=0`
  le règle jusqu’au prochain redémarrage. Pas sous Windows.
- **Rust, C et C++** attachent [CodeLLDB](/docs/rust#debugging) au processus par
  son identifiant de processus. Le même paramètre `ptrace_scope` s’applique. Un programme macOS garde ses informations de débogage
  hors de l’exécutable : il n’y est donc pas listé.

## S’attacher à un programme distant

**Débogage : S’attacher à un programme distant…** (`debug.attachRemote`, aussi dans **Exécuter ▸
Lancer et attacher**) débogue un programme C, C++ ou Rust qui s’exécute sur une autre
machine, dans un conteneur ou sur une carte sous un serveur de débogage : démarrez-le là-bas
avec `gdbserver :2345 ./app` (ou `lldb-server gdbserver :2345 ./app`). Editora
demande l’adresse du serveur, comme `board:2345` (un port seul désigne cette
machine), puis le programme ici : le même build, avec ses symboles de débogage,
pour que le débogueur connaisse ses fonctions et ses lignes de source. Enfin, quand le programme
a été compilé dans un autre dossier là-bas, comme `/build/app` dans un conteneur,
indiquez ce dossier, et laissez le champ vide quand les chemins sont les mêmes : le débogueur
le fait alors correspondre à votre projet (ou au dossier du programme) pour que vos points d’arrêt
se lient et que chaque arrêt ouvre le fichier ici. Les réponses sont proposées de nouveau la
fois suivante.

C et C++ s’attachent avec le débogueur choisi pour eux dans **Paramètres →
Débogage** (CodeLLDB ou GDB) ; Rust avec CodeLLDB. Le serveur retient le
programme avant sa première instruction : Editora le laisse continuer jusqu’à vos
points d’arrêt au lieu d’afficher cet arrêt. **Arrêter** termine le programme, et le
serveur avec lui.

Une configuration `cppdbg` [launch.json](#launchjson-configurations) avec
`miDebuggerServerAddress`, ou un attachement `gdb` avec une `target`, s’attache de la
même façon, comme dans VS Code. Son `sourceFileMap` fait correspondre les dossiers, avec GDB comme avec
CodeLLDB (une configuration `lldb` a le `sourceMap` propre à CodeLLDB) :

```json
"sourceFileMap": { "/build/app": "${workspaceFolder}" }
```

## S’attacher à un programme Go distant

**Débogage : S’attacher à un Delve distant…** (`debug.attachRemoteGo`, aussi dans **Exécuter ▸
Lancer et attacher**) débogue un programme Go qui s’exécute sous le serveur sans interface
de Delve sur une autre machine, dans un conteneur ou sur celle-ci. Démarrez-le là-bas avec :

```sh
dlv debug --headless --listen=:2345 --accept-multiclient ./cmd/app
```

`dlv exec --headless … ./app` exécute un binaire que vous avez compilé (avec
`-gcflags="all=-N -l"` pour le meilleur pas à pas), et
`dlv attach --headless … <pid>` prend un programme déjà en cours d’exécution. Editora demande l’adresse
du serveur, comme `box:2345` (un port seul désigne cette machine). Quand le
programme a été compilé depuis un autre dossier là-bas, comme `/app` dans un
conteneur, indiquez ensuite ce dossier, et laissez le champ vide quand les chemins sont les
mêmes : Delve fait alors correspondre les fichiers de votre projet à ce dossier et inversement, pour que vos
points d’arrêt se lient et que chaque arrêt ouvre le fichier ici. Les deux réponses sont proposées
de nouveau la fois suivante. Editora n’a pas besoin de son propre Delve pour cela : il parle au
serveur.

Delve fait attendre le programme jusqu’à ce que vous vous attachiez ; il continue ensuite jusqu’à vos
points d’arrêt. **Arrêter** retire vos points d’arrêt, laisse le programme continuer et
se détache. Avec `--accept-multiclient`, le serveur reste : vous pouvez donc vous attacher
de nouveau plus tard ; sans cette option, le serveur se termine quand vous arrêtez, et termine avec lui un programme qu’il a
démarré (`dlv debug`, `dlv exec`).

Une configuration `go` [launch.json](#launchjson-configurations) avec
`"mode": "remote"`, un `port` et, s’il ne s’agit pas de cette machine, un `host`,
s’attache de la même façon, comme dans VS Code ; son `substitutePath` fait correspondre les dossiers :

```json
{
  "name": "Container",
  "type": "go",
  "request": "attach",
  "mode": "remote",
  "host": "127.0.0.1",
  "port": 2345,
  "substitutePath": [{ "from": "${workspaceFolder}", "to": "/app" }]
}
```

## Ouvrir un core dump

**Débogage : Ouvrir un core dump…** (`debug.openCoreDump`, aussi dans **Exécuter ▸ Lancer et
attacher**) ouvre le fichier core qu’un programme **Go**, **C**, **C++** ou **Rust**
a laissé en plantant, ou un core produit avec `gcore`, comme le font GoLand et CLion. Choisissez
le fichier core ; sous Linux, le programme dont il est la mémoire est nommé dans le
core : Editora le trouve donc. Sinon, ou quand le programme a été déplacé depuis,
Editora demande aussi le programme. Un core Go s’ouvre dans [Delve](/docs/go#debugging),
les autres dans [CodeLLDB](/docs/rust#debugging).

La session s’ouvre arrêtée là où le programme a planté, avec le signal sur la
ligne d’état de la fenêtre Débogage, comme *Core dump : SIGSEGV…*. L’arrêt affiche le
premier cadre dans le code propre du programme, pas le cadre du runtime ou de la bibliothèque C
qui a levé le signal : la ligne dessinée comme le plantage est donc la vôtre. Chaque
thread est là avec sa pile d’appels et ses variables, et
[l’évaluation](/docs/debugging-values#evaluating-expressions), [les espions](/docs/debugging-values#watches), la
[vue des threads](/docs/debugging-threads#threads-view) et le [vidage des threads](/docs/debugging-threads#thread-dump) fonctionnent comme à n’importe quel
arrêt.

Un core est la mémoire d’un programme terminé : il ne peut donc pas s’exécuter. Continuer,
les pas, Exécuter jusqu’au curseur, Aller à la ligne, Redémarrer le cadre et Reprendre le thread sont
désactivés, et leurs infobulles et la palette de commandes disent pourquoi. Une
[configuration launch.json](#launchjson-configurations) qui ouvre un core, comme
le `"mode": "core"` de Delve, est traitée de la même façon.

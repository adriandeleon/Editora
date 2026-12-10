---
title: Adaptateurs de débogage et débogage distant
description: "Installer l’adaptateur de débogage de chaque langage, ajouter votre propre débogueur, et déboguer sur un hôte distant, dans un conteneur ou dans WSL."
source: d94fc307fdb8
---

Fait partie de [Débogage](/docs/debugging), qui démarre une session, décrit la fenêtre Débogage et liste toutes les commandes du débogueur.

D’où vient chaque débogueur, comment ajouter le vôtre, et comment déboguer un
programme sur une autre machine, dans un conteneur ou dans WSL.

## Installer les adaptateurs

Les adaptateurs ne sont pas fournis avec Editora. Les cartes de la plupart des langages dans **Paramètres → Débogage**
ont un bouton **Installer…** qui télécharge ce qui manque dans votre dossier de configuration :
pour Java et Python, l’adaptateur avec son serveur de langage. Les mêmes
installations sont trois commandes de la palette :

| Commande | Installe | Nécessite |
| --- | --- | --- |
| **Installer : Prise en charge de Java** (`install.javaSupport`) | jdtls et le plugin java-debug de Microsoft | `tar`, et un JDK pour exécuter `jdtls` |
| **Installer : Prise en charge de Python (Pyright, debugpy)** (`install.pythonSupport`) | Pyright et debugpy | Python avec `pip` pour debugpy ; Node.js avec `npm` pour Pyright |
| **Installer : Prise en charge de TypeScript / JavaScript (Node.js)** (`install.jsSupport`) | `typescript-language-server` 5.3.0 avec TypeScript 5.9.3, et vscode-js-debug v1.117.0 | Node.js avec `npm`, et `tar` |

Les cartes Java et Python de la page **Paramètres → Débogage** ont le même
bouton **Installer…** ; le bouton **Installer…** de la carte JavaScript n’installe que
vscode-js-debug. Le bouton **Installer…** de la carte **Go (Delve)** exécute `go install` pour
Delve, celui de la carte **Rust, C et C++ (CodeLLDB)** télécharge CodeLLDB, celui de la carte **C#
(netcoredbg)** télécharge netcoredbg, celui de la carte **Ruby (rdbg)** exécute
`gem install` pour la gem debug, celui de la carte **PHP (Xdebug)** télécharge PHP
Debug, celui de la carte **Bash (bashdb)** télécharge Bash Debug avec son propre bashdb, celui de la carte
**Lua (local-lua-debugger)** télécharge Local Lua Debugger, celui de la carte
**Firefox (vscode-firefox-debug)** télécharge vscode-firefox-debug, et
celui de la carte **Elixir (ElixirLS)** télécharge ElixirLS. Le débogueur de Dart est fourni avec
le SDK Dart, et celui de PowerShell (PowerShell Editor Services), vous l’installez
vous-même : ces deux cartes n’ont donc pas de bouton Installer…. Voir
[Déboguer en Go](/docs/go#debugging), [Déboguer en Rust](/docs/rust#debugging),
[Déboguer en C#](/docs/csharp#debugging), [Déboguer en Ruby](/docs/ruby#debugging),
[Déboguer en PHP](/docs/php#debugging), [Déboguer en Bash](/docs/shell#debugging),
[Déboguer en Lua](/docs/lua#debugging), [Déboguer en Dart](/docs/dart#debugging),
[Déboguer dans Firefox](/docs/javascript-typescript#debugging-in-a-browser),
[Déboguer en Elixir](/docs/elixir#debugging) et
[Déboguer en PowerShell](/docs/powershell#debugging). Une installation ne récupère que ce qui manque. Quand l’environnement d’exécution
d’un outil manque, les autres s’installent quand même et la barre d’état nomme celui
qui attend (debugpy s’installe sans Node.js, par exemple). Quand Python n’a pas
`pip`, le message d’erreur le dit. Quand un débogueur s’installe alors que le débogage est désactivé, la
barre d’état indique où l’activer.

Editora n’installe pas ces environnements d’exécution pour vous. Un serveur ou un adaptateur téléchargé
est vérifié par rapport à un SHA-256 figé ou à celui que publie son éditeur (Open VSX
pour le plugin java-debug), et celui qui ne correspond pas n’est pas installé. Il
est décompressé à côté de la version installée et ne la remplace qu’une fois
complet : une installation échouée laisse donc en place celle qui fonctionne.

Pour installer plutôt un adaptateur à la main, le dépôt d’Editora contient un script
d’aide pour chacun :

- **Java** : le plugin java-debug de Microsoft (ajouté par-dessus `jdtls`),
  `scripts/install-java-debug.sh`. Si votre distribution de `jdtls` intègre déjà
  et charge elle-même java-debug (c’est le cas de celle de Homebrew), Editora le détecte et n’a
  pas besoin d’une seconde copie.
- **Python** : `debugpy`, `scripts/install-debugpy.sh`.
- **JavaScript** : vscode-js-debug, `scripts/install-js-debug.sh`.

**Paramètres → Débogage** affiche la carte d’un seul langage à la fois : choisissez-le dans
**Langage**, sous **Activer le débogage (DAP)**. Les cartes communes à tous les langages
suivent. Une recherche dans les Paramètres ignore ce choix et affiche les
paramètres correspondants de tous les langages.

La carte de chaque langage a une ligne **Détecté**, par exemple
*debugpy : trouvé (/usr/bin/python3)* (l’interpréteur qui a debugpy) ou
*js-debug : introuvable*, même quand le débogage de ce langage est désactivé.
Chaque carte sauf celle de Python a aussi le champ du chemin de l’adaptateur avec **Parcourir…** (C
et C++ utilisent le chemin de CodeLLDB de Rust, ou le **Chemin de GDB**), et chaque carte sauf celle de
Java un interrupteur qui active ou désactive le débogage
de ce langage. Tant que **Activer le débogage (DAP)** est désactivé, les cartes sont grisées et
une note invite à l’activer. Python n’a pas de champ de chemin à cet endroit : debugpy s’exécute sous
un interpréteur Python, et l’**Interpréteur Python (par défaut pour Exécuter, Déboguer et l’intelligence du code)**
se trouve sur la carte Python de **Paramètres → LSP**, qui reste
modifiable quand le débogage est désactivé. C’est le Python utilisé quand un projet n’a pas
d’interpréteur à lui, et celui qui exécute debugpy quand l’interpréteur du projet
ne peut pas l’importer. Un lien en haut de la page Débogage mène
là.

![Le sélecteur Langage de Paramètres → Débogage réglé sur Go (Delve), et en dessous la carte Go (Delve) : Activer le débogage Go (Delve) activé, un champ Chemin de Delve (dlv) vide avec Parcourir…, et Détecté dlv : trouvé (/home/ada/go/bin/dlv) avec le bouton Installer affichant Installé](/screenshots/docs/debug-settings-go.png "La carte Go : Delve trouvé là où go install le place.")

![Le sélecteur Langage de Paramètres → Débogage ouvert, listant Java, Python, JavaScript (Node.js), Go (Delve), Rust, C et C++ (CodeLLDB), C# (netcoredbg), Ruby (rdbg), PHP (Xdebug), Bash (bashdb), Dart et Flutter, Lua (local-lua-debugger), Firefox, Elixir (ElixirLS) et PowerShell (PowerShell Editor Services), avec C# choisi ; derrière, la carte C# (netcoredbg) avec son interrupteur d’activation, le champ Chemin de netcoredbg et un bouton Installer…](/screenshots/docs/debug-settings-languages.png "Un langage à la fois : le sélecteur Langage liste tous les langages qui ont un débogueur.")

## Vos propres adaptateurs de débogage

Tout programme qui parle le Debug Adapter Protocol peut déboguer dans Editora, comme
`lldb-dap` ou le débogueur propre à un langage. **Débogage : Modifier les adaptateurs de débogage**
(`debug.editCustomAdapters`, dans **Exécuter ▸ Débogueur**) ouvre
`debug-adapters.json` dans votre [dossier de configuration](/docs/configuration#config-directory),
écrit avec un exemple commenté la première fois. Chaque adaptateur indique :

- `type` : le nom qu’une configuration launch.json utilise pour lui. Ce ne peut pas être l’un
  des types qu’Editora gère lui-même, comme `lldb`, `node`, `chrome` ou
  `bashdb` ; pour un adaptateur qui en nomme un, la barre d’état le signale.
- `command` : le programme et ses arguments, sous forme de liste.
- `transport` : comment Editora communique avec lui : `stdio` (par défaut), `port` (Editora
  choisit un port libre et le place là où la commande indique `{port}`), ou `announce`
  (l’adaptateur affiche le port sur lequel il écoute ; `announce` est un motif dont le
  premier groupe est le port).
- `languages` : les types de fichiers que F5 débogue avec lui, comme `["zig"]`.
- `name` et `adapterID`, facultatifs.
- `launch` : ce que F5 lui envoie, avec les variables de VS Code remplies. Un adaptateur
  qui n’en a pas ne démarre que depuis une configuration launch.json.

```json
{
  "adapters": [
    {
      "type": "lldb-dap",
      "name": "LLDB (lldb-dap)",
      "command": ["lldb-dap"],
      "transport": "stdio",
      "languages": ["zig"],
      "launch": { "program": "${fileDirname}/${fileBasenameNoExtension}", "cwd": "${fileDirname}" }
    }
  ]
}
```

Un projet [approuvé](/docs/trusted-folders) peut apporter les siens dans
`.editora/debug-adapters.json` ; ils remplacent les vôtres du même type. Une entrée
illisible est nommée dans la barre d’état, et les autres fonctionnent toujours.

## Déboguer sur un hôte distant

Un fichier d’un [dossier distant](/docs/remote) est débogué sur son hôte, quand cet
hôte [peut exécuter des commandes](/docs/remote#allowing-a-host-to-run-commands), avec
points d’arrêt, pas à pas, variables et pile d’appels comme pour un fichier local.
Les points d’arrêt d’un fichier distant sont conservés d’une reconnexion à l’autre. Le distant est en bêta.

- **Python** exécute debugpy sur l’hôte, qui a besoin du sien
  (`pip install debugpy`). Le programme lui-même s’exécute là-bas comme l’exécute Exécuter : sous
  l’environnement virtuel du projet sur l’hôte, sinon sous le **Python pour Exécuter et les tests**
  de l’hôte, avec la racine du projet et `src/` dans `PYTHONPATH`. debugpy
  s’exécute sous le **Python pour le débogage** de l’hôte. La sortie du programme arrive dans
  la console de débogage, mais il ne peut pas y lire d’entrée tapée.
- **JavaScript** exécute vscode-js-debug et `node` sur l’hôte, depuis le
  dossier du paquet du script là-bas, comme le fait Exécuter. La sortie du programme arrive dans la
  console de débogage, mais il ne peut pas y lire d’entrée tapée.
- **Java** dans un projet Maven ou Gradle passe par le `jdtls` de l’hôte : Déboguer,
  Déboguer la classe principale, Attacher (où `localhost` est l’hôte), Déboguer le test, et une
  configuration enregistrée. Editora copie son plugin java-debug dans
  `~/.cache/editora` sur l’hôte. Un fichier Java hors d’un projet est compilé sur
  l’hôte pour le débogueur.

L’emplacement des adaptateurs peut être réglé par hôte dans Paramètres → Distant (**Python pour le débogage**,
**Débogueur JavaScript (vscode-js-debug)**, **Node.js**,
**JAR du plugin java-debug**). Les autres
langages ne peuvent pas encore être débogués sur un hôte.

Une configuration Java qui s’exécute sur un [déploiement](/docs/deployments#debugging-on-a-deployment)
est elle aussi déboguée sur son hôte : le programme y démarre et le débogueur s’attache
par un tunnel, avec les points d’arrêt dans les fichiers locaux.

## Déboguer dans un conteneur ou dans WSL

Un projet dont les outils [s’exécutent dans un conteneur](/docs/remote#tools-in-a-container)
ou [dans une distribution WSL](/docs/remote#tools-in-wsl-windows) y est débogué,
comme sur un hôte distant : Python avec le debugpy installé là-bas (le programme sous
l’environnement virtuel du projet là-bas, comme l’utilise Exécuter), JavaScript avec
vscode-js-debug et `node` là-bas, et Java par le jdtls qui y tourne, avec
le plugin java-debug d’Editora copié dans `~/.cache/editora`. Un fichier Java hors
d’un projet y est compilé pour le débogueur. Le port du débogueur à l’intérieur est
joignable d’ici quel que soit le réseau du conteneur, par un relais qui a besoin de
`nc`, `bash` ou `python3` à l’intérieur (voir
[Ports et débogueurs](/docs/remote#ports-and-debuggers)). Les conteneurs et WSL
font partie de [Distant](/docs/remote), qui est en bêta.

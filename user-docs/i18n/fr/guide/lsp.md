---
title: Serveurs de langage (LSP)
description: "29 serveurs de langage : comment Editora les trouve et les installe, les racines d’espace de travail, les serveurs sur un hôte distant ou dans un conteneur, et que faire pendant qu’un serveur travaille."
source: 0c6455c3e758
---

Editora parle le **Language Server Protocol**, donc avec un serveur installé
vous bénéficiez d’une vraie intelligence du langage. LSP est **activé par
défaut** : chaque serveur démarre dès qu’il est installé, et un fichier dont le
serveur manque propose de l’installer. Dans un dossier que vous n’avez pas
approuvé, les serveurs qui exécuteraient le build du projet attendent (voir
[Serveurs qui chargent le build d’un projet](#servers-that-load-a-projects-build)).
L’interrupteur général est **Activer LSP (serveurs de langage)** dans
**Paramètres → LSP**.

Cette page traite de la recherche, de l’installation et de l’exécution des
serveurs. Ce que propose chaque serveur se trouve dans
[Naviguer et lire le code](/docs/lsp-navigation) et
[Modifier le code avec un serveur](/docs/lsp-editing). Ce qui est propre à un
langage (les paramètres de son serveur, des refactorisations supplémentaires, la
configuration du projet, l’exécution et le débogage) se trouve sur la page de ce
langage : [Java](/docs/java),
[Python](/docs/python), [JavaScript & TypeScript](/docs/javascript-typescript),
[HTML](/docs/html), [CSS & JSON](/docs/html-css-json), [XML & pom.xml](/docs/xml),
[Shell & Bash](/docs/shell), [Kotlin](/docs/kotlin), [Groovy](/docs/groovy),
[Spring Boot](/docs/spring-boot), [Scala](/docs/scala), [Clojure](/docs/clojure), [Go](/docs/go),
[Rust](/docs/rust), [C & C++](/docs/c-cpp), [C#](/docs/csharp),
[Ruby](/docs/ruby), [PHP](/docs/php), [Elixir](/docs/elixir),
[PowerShell](/docs/powershell), [Dart](/docs/dart), [Lua](/docs/lua) et
[Typst](/docs/typst#language-server). Les langages dont le serveur ne demande
rien de particulier (YAML, TOML, Dockerfile, SQL, Terraform et Astro) sont
décrits sous [Serveurs sans page dédiée](#servers-without-a-page-of-their-own).

## Pendant que le serveur travaille

Les serveurs qui signalent un travail de longue durée par le canal de
progression de LSP (jdtls qui importe et indexe un projet, gopls qui charge les
packages, la première vérification de rust-analyzer) pilotent la barre de
chargement de la barre d’état et montrent ce qu’ils font, avec un titre et un
pourcentage, dans la zone d’écho. Chaque message commence par le nom du serveur
dont il vient, par exemple `bash-language-server: …`.

Le démarrage se termine par une ligne qui indique qu’il est fini, comme
`jdtls: Loaded and ready`. Elle apparaît une fois que le serveur est prêt et n’a plus eu de travail en attente pendant
un moment ; pour jdtls, c’est après l’import du projet, et non à son propre
« Ready » antérieur. Ensuite, le travail en arrière-plan (les diagnostics après
une modification, une recherche) n’est affiché que s’il tourne encore après ce
moment, et un travail qui a été affiché se termine par une autre ligne « prêt »,
pour que la dernière ligne ne se lise jamais comme une tâche laissée inachevée.
Un travail qu’un serveur prêt a commencé sans jamais le signaler comme terminé
est considéré comme fini une fois que le serveur est resté silencieux pendant
30 secondes, donc la ligne « prêt », et la fin de la barre de chargement,
arrivent toujours. Une ligne qui répète celle qui vient d’être affichée est
ignorée.

L’élément **LSP** de la barre d’état nomme le serveur du fichier au premier plan
et ce qu’il fait : **LSP : jdtls · démarrage**, **· au travail** pendant qu’il
importe ou indexe, **· ne répond pas** quand ses requêtes expirent, et rien
après le nom une fois qu’il est prêt. Quand le serveur a été abandonné (il
plantait sans cesse, échouait à ses requêtes ou refusait de démarrer), l’élément
reste, marqué, avec **· arrêté**. Cliquez dessus pour un menu : redémarrer ce
serveur, afficher son journal, ouvrir Problèmes, Doctor, ou ses paramètres. La
barre de chargement suit le même serveur : le serveur d’un autre fichier qui
termine son travail ne l’arrête pas.

*LSP : Afficher le journal du serveur…* (`lsp.showServerLog`) ouvre ce qu’un
serveur a dit, celui du fichier actif sauf si vous en choisissez un autre : ce
qu’il a écrit sur stderr, chaque message de journal qu’il a envoyé (y compris
ceux de niveau Info, que le Journal de l’application laisse de côté) et ses
avis. Un serveur qui a planté ou a été arrêté garde son dernier journal jusqu’à
ce qu’un autre serveur du même type se termine.

Les modifications de fichiers externes sont transmises aux serveurs en cours
d’exécution, donc le modèle de projet d’un serveur reste à jour après un
`git checkout`, un changement de branche, un build en ligne de commande
ou une modification dans un éditeur externe. Dans une fenêtre sans projet, et
pour un serveur dont le dossier est hors du projet, Editora surveille lui-même
le dossier du serveur (hormis les dossiers cachés, `node_modules`, `__pycache__` et les environnements virtuels),
donc un module créé par `git` ou un terminal est résolu sans redémarrage.
Un serveur qui meurt en cours de session (un plantage, une
élimination pour manque de mémoire, une poignée de main ratée) est annoncé dans
la barre d’état, ses diagnostics périmés sont effacés, et il est redémarré pour
les fichiers concernés, avec une limite pour qu’un serveur qui plante sans
cesse ne soit pas relancé indéfiniment.

Un serveur qui *répond* à une requête par une erreur interne n’est pas confondu
avec un serveur qui n’a rien à dire. L’erreur est journalisée avec le détail
donné par le serveur, et le premier échec de chaque type de requête est annoncé
dans la barre d’état, comme
`lemminx-maven: internal error on hover — see the log`. Le survol indique alors
*Échec de l’info-bulle : …* avec la raison au lieu de « Aucune documentation au
curseur ». Trois erreurs internes d’affilée sans bonne réponse entre elles
arrêtent le serveur pour ce projet seulement : le même serveur sur un autre
projet continue de tourner. La barre d’état le signale, Doctor affiche le serveur
en avertissement avec la raison, et *LSP : Redémarrer le serveur…* (`lsp.restartServer`) le relance. Une réponse qui dit seulement que la position de la requête est périmée (ce
qu’une modification rapide peut provoquer) ou que le serveur n’a pas la fonction
est annoncée, mais n’arrête jamais le serveur.

Un serveur qui envoie un message d’erreur à lui, comme le
*Failed to load workspace* de rust-analyzer, l’affiche comme une erreur et le
garde dans le Journal des messages, au lieu d’en faire une ligne d’état que la
suivante remplace.

Une session de débogage Java tourne à l’intérieur du serveur de langage Java.
*Redémarrer les serveurs de langage* demande avant d’en terminer une, et un
redémarrage qu’Editora ferait de lui-même (après l’installation de Lombok, quand
le bundle du débogueur change, quand vous approuvez le dossier ou changez la
commande du serveur) attend la fin de la session de débogage.
Retirer l’approbation d’un dossier arrête le serveur aussitôt.

## Les serveurs sont détectés automatiquement, jamais embarqués

Editora ne fournit pas de serveurs de langage. Il cherche chacun d’eux dans
votre `PATH` (un champ des Paramètres peut remplacer la commande serveur par
serveur) et l’utilise s’il est présent.
Vingt-neuf serveurs sont pris en charge :

- **Java** (`jdtls`), **TypeScript / JavaScript** (`typescript-language-server`),
  **Python** (`pyright-langserver`), **Go** (`gopls`), **Rust**
  (`rust-analyzer`), **C / C++** (`clangd`), **C#** (`csharp-ls`)
- **Ruby** (`ruby-lsp`), **PHP** (`phpactor`), **Kotlin**
  (le Kotlin LSP de JetBrains, `kotlin-lsp`), **Groovy** (`gls`, de gvy), **Clojure** (`clojure-lsp`),
  **Scala** (Metals), **Lua** (`lua-language-server`), **Elixir** (ElixirLS, `elixir-ls`),
  **PowerShell** ([PowerShell Editor Services](/docs/powershell#language-server), sur `pwsh`),
  **Dart** ([le serveur d’analyse de Dart](/docs/dart#language-server), `dart language-server`)
- **Astro** (`astro-ls`), **HTML** (`vscode-html-language-server`), **CSS**
  (`vscode-css-language-server`), **JSON** (`vscode-json-language-server`),
  **YAML** (`yaml-language-server`), **XML** (`lemminx`), **Bash**
  (`bash-language-server`), **Dockerfile** (`docker-langserver`), **SQL**
  (`sqls`), **Terraform** (`terraform-ls`), **TOML** (`taplo`), **Typst**
  (`tinymist`)

Les serveurs HTML, CSS et JSON viennent d’un même package npm,
**vscode-langservers-extracted** (les serveurs extraits de VS Code), donc une
seule installation fournit les trois ; voir
[CSS & JSON](/docs/html-css-json#language-servers)
et [L’installer](/docs/html-language-server#installing-it) sur la page HTML.

Il existe aussi un **serveur `pom.xml` qui connaît Maven** (lemminx sur la JVM
plus l’extension lemminx-maven), affiché comme **lemminx-maven** dans les
Paramètres, Doctor et la barre d’état, là où le serveur XML est **lemminx**. Un
`pom.xml` dans un dossier approuvé reçoit de lui la complétion des dépendances,
des plugins et des GAV, tandis que tous les autres fichiers XML gardent le
lemminx natif rapide ; voir
[pom.xml et le serveur Maven](/docs/xml#pomxml-and-the-maven-server).

### Serveurs sans page dédiée

Ces serveurs n’ont besoin de rien au-delà de ce que décrit cette page. Chacun a
une carte dans **Paramètres → LSP** avec sa commande, et un bouton
**Installer…** :

| Langage | Serveur | Fichiers | Installé avec |
| --- | --- | --- | --- |
| YAML | `yaml-language-server` | `.yaml`, `.yml` | npm |
| TOML | `taplo` | `.toml`, comme `Cargo.toml` et `pyproject.toml` | npm |
| Dockerfile | `docker-langserver` | `Dockerfile` et `Containerfile`, aussi avec un suffixe comme `Dockerfile.dev` | npm |
| SQL | `sqls` | `.sql` | `go install` (nécessite Go) |
| Terraform | `terraform-ls` | `.tf`, `.tfvars`, `.hcl` | une version téléchargée |
| Astro | `astro-ls` | `.astro` | npm, avec un SDK TypeScript (voir [Installation en un clic](#one-click-install)) |

Ils fournissent ce que le serveur propose : diagnostics, complétion, survol, le
plan et, quand le serveur formate, Formater le document. Les grammaires qui
colorent ces fichiers sont listées sous
[Langages pris en charge](/docs/languages#supported-languages).

**Paramètres → LSP** montre les serveurs d’un seul langage à la fois :
choisissez-le dans **Langage**. Une recherche dans les Paramètres ignore ce
choix et montre chaque langage qui correspond. Chaque serveur y a une carte :
son interrupteur, son champ de commande avec **Parcourir…**, et une ligne
**Détecté** comme *jdtls : trouvé (/usr/bin/jdtls)* ou
*rust-analyzer : introuvable*, avec un bouton **Installer…** tant qu’il manque.
Une commande laissée vide utilise le programme de votre `PATH`. Tant que
**Activer LSP (serveurs de langage)** est désactivé, les cartes sont grisées et
une note invite à l’activer. Les interrupteurs des indications en ligne, des
lentilles de code et des autres fonctions du serveur se trouvent dans la carte
**Fonctions du serveur de langage** de Paramètres → Complétion ; la page LSP y
renvoie.
[Doctor](/docs/doctor) rapporte la même détection pour chaque serveur activé, en
un seul endroit.

### Vos propres serveurs de langage

Un langage pour lequel Editora n’a pas de serveur peut en avoir un des vôtres :
n’importe quel programme qui parle le Language Server Protocol sur l’entrée et
la sortie standard. Lancez
**LSP : Modifier les serveurs de langage** (`lsp.editCustomServers`) ; la
commande ouvre `language-servers.json` dans le [dossier de configuration](/docs/configuration#config-directory),
écrit avec un exemple commenté la première fois :

```jsonc
{
  "servers": [
    {
      "id": "zls",
      "name": "ZLS",
      "command": ["zls"],
      "languages": ["zig"],
      "rootMarkers": ["build.zig", ".git"],
      "initializationOptions": {},
      "settings": { "zls": { "enable_snippets": true } }
    }
  ]
}
```

- `command` est le programme et ses arguments, une chaîne chacun. Un nom seul est
  cherché dans votre `PATH`.
- `languages` sont des identifiants de langage de l’éditeur : un de ceux
  d’Editora (le nom dans la barre d’état) ou un des [vôtres](/docs/languages#languages-of-your-own). Un langage servi par l’un des serveurs
  d’Editora reste avec lui ; pour lancer un autre programme pour ce langage,
  changez la commande de ce serveur dans Paramètres → LSP.
- `rootMarkers` sont les fichiers qui marquent la racine d’un projet : le dossier
  le plus proche au-dessus d’un fichier qui en contient un est l’espace de
  travail du serveur. Sans eux, c’est le dépôt (`.git`).
- `initializationOptions` est envoyé au démarrage du serveur. `settings` répond
  aux requêtes `workspace/configuration` du serveur par section (`zls`, ou
  `zls.enable_snippets`), et est envoyé en `workspace/didChangeConfiguration`.
- `"enabled": false` garde un serveur dans le fichier sans le démarrer.

Enregistrer le fichier dans Editora démarre les serveurs qu’il ajoute et arrête
ceux qu’il retire. Paramètres → LSP liste vos serveurs en haut de la page, avec
**Modifier…** pour ouvrir le fichier, et [Doctor](/docs/doctor) vérifie chacun
comme il vérifie ceux d’Editora : si son programme est trouvé, et s’il continue
d’échouer. Son bouton **Paramètres…** ouvre `language-servers.json`. Un serveur à vous reçoit ce qu’Editora donne à chaque serveur : diagnostics
dans Problèmes, complétion, survol, Aller à la définition, références,
renommage, actions de code, formatage et le reste, dans la mesure où le serveur
les propose. Il tourne aussi sur un
[hôte distant](#language-servers-on-a-remote-host) ou dans un conteneur, avec
la même commande là-bas. Le fichier appartient au dossier de configuration ; un
projet ne peut pas ajouter de serveurs.

Une [extension](/docs/plugins#languages-and-language-servers) peut apporter un
serveur sous la même forme, et il tourne comme les vôtres : seulement tant que
LSP est activé, avec les mêmes vérifications de Doctor, listé dans Paramètres →
LSP et Doctor avec le nom de l’extension. Un serveur à vous l’emporte sur celui
d’une extension : un serveur avec le même `id` le remplace (ainsi
`{"id": "<its id>", "command": ["x"], "languages": ["x"], "enabled": false}`
le désactive sans désactiver l’extension), et un langage que votre serveur sert
reste avec le vôtre. Le serveur d’une extension ne prend jamais un langage que
sert l’un des serveurs d’Editora.

### Paramètres par projet

Un projet peut versionner un `.editora/settings.json` qui indique **quel serveur
lancer pour un langage et s’il faut le lancer**, ce qui remplace votre
préférence globale pour quiconque ouvre ce projet. Il peut aussi définir les
[options du serveur Bash](/docs/shell#bash-server-options) et celles du
[serveur HTML](/docs/html-language-server#settings--lsp--html). Cela couvre le cas d’un dépôt qui a besoin d’un
serveur sous JDK 17 et d’un autre sous JDK 25, sans que personne n’ait à penser
à changer un paramètre en passant de l’un à l’autre. Le même fichier peut aussi
définir l’indentation, les règles verticales, les commandes de build et les
programmes du débogueur ; voir
[projets](/docs/workspace#settings-a-project-can-commit) et la liste complète
dans [Configuration](/docs/configuration#inside-a-project).

Comme ces commandes sont des programmes qui s’exécutent sur votre machine, elles
ne s’appliquent qu’à un **dossier approuvé**. Dans un dossier non approuvé, les
commandes de serveur du projet (et toute tentative de réactiver un serveur que
vous avez désactivé) sont ignorées jusqu’à ce que vous lanciez
*Projet : Approuver les paramètres de ce projet* (`lsp.trustProjectSettings`).

Paramètres → LSP montre vos propres commandes. Quand le projet de la fenêtre
remplace un serveur, la carte de ce serveur le signale : quelle commande le
projet lance, laquelle il demande de lancer tant que vous ne l’avez pas
approuvé, ou qu’il active ou désactive le serveur.

Le `.editora/settings.json` d’un projet distant n’est pas lu ; définissez plutôt
la commande d’un serveur pour un hôte dans Paramètres → Distant (voir
[Serveurs de langage sur un hôte distant](#language-servers-on-a-remote-host)).

### Serveurs qui chargent le build d’un projet

Certains serveurs exécutent le code du projet rien que pour le charger : les
scripts d’un build Gradle, les extensions de build Maven, les scripts de build
et les macros procédurales Rust, un
`Gemfile` et les add-ons de Ruby LSP, les projets MSBuild, Leiningen, les
packages npm propres au projet, les providers Terraform, un autoloader Composer.
Dans un dossier que vous n’avez pas [approuvé](/docs/trusted-folders), Editora
les retient :

| Serveur | Dans un dossier non approuvé |
| --- | --- |
| Java (jdtls) | Démarre sans le build Maven ou Gradle. Les vérifications de syntaxe, les types du JDK et la navigation dans le fichier fonctionnent toujours. |
| Kotlin | Attend quand le dossier contient un `pom.xml`, un `build.gradle(.kts)` ou un `settings.gradle(.kts)`. |
| Groovy | Attend quand le dossier, ou un dossier un niveau plus bas, contient un build Gradle ou Maven (ou son wrapper) ou un dossier `.bsp`, ou quand un dossier parent contient un `settings.gradle(.kts)` : le serveur résout les dépendances du build à son démarrage. |
| Spring Boot | Non utilisé : un `application.properties` ou `.yml` Spring Boot reste sur le serveur de son langage ordinaire. Le serveur construit le modèle Maven du projet, ou son modèle Gradle, ce qui exécute les scripts de build. |
| Scala (Metals) | Attend quand le dossier contient un `build.sbt`, `build.sc`, `build.mill`, `build.mill.yaml` ou `project.scala`, ou un dossier `.bsp` ou `.bloop`. |
| Rust (rust-analyzer) | Attend quand le dossier ou n’importe quel dossier un niveau plus bas (dossiers commençant par un point et `build/` compris) contient un `Cargo.toml` ou un `rust-project.json`, ou quand un dossier parent en contient un. |
| Ruby (Ruby LSP) | Attend toujours : le serveur charge chaque add-on de Ruby LSP (`ruby_lsp/**/addon.rb`) n’importe où dans le dossier, et lance Bundler sur un `Gemfile` ici ou dans un dossier parent. |
| C# (csharp-ls) | Attend quand le dossier, ou un dossier jusqu’à deux niveaux plus bas, contient une solution, un fichier de projet ou `Directory.Build.props`/`.targets`, ou quand un dossier parent contient `Directory.Build.props`/`.targets`. |
| Clojure (clojure-lsp) | Attend quand le dossier contient un `project.clj`, `build.boot`, `shadow-cljs.edn` ou `.lsp/config.edn` (qui peut nommer la commande de classpath). Un `deps.edn` ou `bb.edn` est lu comme des données et ne le retient pas. |
| Dart (serveur d’analyse) | Attend quand le dossier ou un dossier parent contient un `analysis_options.yaml`, qui peut nommer des plugins d’analyse que le serveur exécute. |
| Elixir (ElixirLS) | Attend quand le dossier contient un `mix.exs` : le serveur compile le projet Mix, et `mix.exs` est du code Elixir. |
| Astro (astro-ls) | Attend quand le dossier ou un dossier parent contient un `node_modules` : le serveur y charge les packages de framework du projet et Prettier. |
| Terraform (terraform-ls) | Attend quand un module jusqu’à trois niveaux plus bas contient un dossier `.terraform` : le serveur démarre les providers qui y sont installés pour leurs schémas. |
| PHP (Phpactor) | Attend quand le dossier contient un `vendor/autoload.php`, `.phpactor.json` ou `.phpactor.yml` : le serveur charge l’autoloader Composer, et sa configuration peut activer des outils de `vendor/bin`. |

Un dossier trop grand pour être entièrement parcouru (plus de 400 dossiers) est
considéré comme ayant un build, donc le serveur attend plutôt que de démarrer
sur un dossier qui n’a pas été entièrement examiné.

Un fichier de l’un de ces langages le signale, avec **Approuver le dossier** et
**Plus tard**. Le bouton approuve le dossier aussitôt ; **Que permet la
confiance ?** à côté du message liste tout ce que l’approbation permet au
dossier d’exécuter, et pose la question à cet endroit.
**Espace de travail : Approuver ce dossier** pose la même question. D’ici là, la
barre d’état indique que le serveur tourne sans le build du projet
(vérifications de syntaxe uniquement).
L’approbation redémarre le serveur avec le build ; retirer l’approbation dans
Paramètres → Avancé → Dossiers approuvés l’arrête de nouveau. Un fichier isolé
sans build à côté démarre son serveur comme d’habitude. Les autres serveurs,
dont Pyright, ne sont pas retenus.

## Installation en un clic

Si un serveur n’est pas installé, Editora peut le récupérer pour vous. Tous les
serveurs sauf deux sont couverts par l’un des canaux ci-dessous, choisi serveur
par serveur. Les deux exceptions viennent avec quelque chose que vous installez
vous-même : le serveur d’analyse de **Dart** fait partie du SDK Dart (et donc de
celui de Flutter), et le serveur de **PowerShell**, PowerShell Editor Services,
vient de l’extension PowerShell de VS Code ou de son archive zip de version
(voir [Installer PSES](/docs/powershell#installing-pses)). Les canaux :

- Des packages **npm** (Astro, Bash, YAML, Dockerfile, TOML, Python/Pyright),
  qui nécessitent Node.
- Des **packages npm épinglés** pour TypeScript / JavaScript, typescript-language-server
  5.3.0 et TypeScript 5.9.3, installés avec npm dans le dossier propre à Editora
  plutôt que globalement (voir [TypeScript et JavaScript](/docs/javascript-typescript#language-server)).
  Ils nécessitent Node.
- Un **package npm épinglé** pour HTML, CSS et JSON, vscode-langservers-extracted
  4.10.0, installé avec npm dans le dossier propre à Editora plutôt que
  globalement (voir [L’installer](/docs/html-language-server#installing-it)).
  Il nécessite Node.
- Des installations par la **chaîne d’outils** qui utilisent le gestionnaire de
  packages du langage (Go, Ruby,
  C#, Rust, PHP, et SQL, dont `sqls` s’installe avec `go install`), qui ne
  s’exécutent que si cette chaîne d’outils est déjà dans votre `PATH`.
- Des versions **binaires** téléchargées par OS et architecture (clangd,
  terraform-ls, Lua, et tinymist pour Typst), chacune vérifiée par rapport au
  SHA-256 que son éditeur publie (l’empreinte de version de GitHub, ou le
  `SHA256SUMS` de HashiCorp) et extraite dans votre dossier de configuration. Un
  téléchargement qui ne correspond pas n’est pas installé.
- **ElixirLS**, le serveur et le débogueur Elixir en un, depuis son archive zip
  de version 0.31.1 épinglée vérifiée par rapport à son SHA-256 (**Installer…**
  sur la carte Elixir de **Paramètres → Débogage**). Son premier démarrage le
  compile avec votre Elixir, ce qui prend une minute ou deux. Il compile aussi
  votre projet Mix, donc il attend que vous approuviez le dossier.
- Un **binaire natif épinglé** pour lemminx, le serveur XML, issu d’une version
  de vscode-xml, avec le zip et le programme tous deux vérifiés par rapport au
  SHA-256 de la version (voir [Installer lemminx](/docs/xml#installing-lemminx)).
- Une **version épinglée** pour le serveur Java, Eclipse JDT LS (la version est
  indiquée sous [Le serveur Java et votre projet](/docs/java#language-server)),
  vérifiée par rapport à son SHA-256 épinglé et décompressée dans votre dossier de configuration. Un serveur installé auparavant garde sa version jusqu’à
  ce que vous le réinstalliez.
- Une **distribution épinglée** pour le serveur Kotlin, vérifiée par rapport à sa
  somme de contrôle publiée. Elle pèse environ 370 Mo à télécharger et environ
  1,2 Go une fois installée, parce qu’elle apporte son propre environnement
  d’exécution Java, donc Editora demande avant de commencer.
- Un **zip JVM avec ses dépendances** pour le serveur `pom.xml` qui connaît
  Maven, qui nécessite un JDK, plus trois jars de Maven Central que le zip laisse
  de côté, chacun vérifié par rapport à sa somme de contrôle publiée. Le serveur
  est démarré et reçoit une requête avant que l’installation soit conservée.
- Un **jar unique** pour le serveur Groovy (`gls`, de gvy), épinglé sur une version et vérifié
  par rapport à sa somme de contrôle publiée. Il tourne sur le JDK choisi pour
  les builds et les exécutions (Java 17 ou ultérieur).
- Un **binaire natif épinglé** pour clojure-lsp, un par OS et architecture,
  chacun vérifié par rapport à son SHA-256 avant d’être décompressé. Il n’a pas
  besoin de JVM.
- **Coursier** pour Metals, le serveur Scala, qui n’est publié que sous forme
  d’artefacts Maven : Editora télécharge le lanceur de coursier (épinglé, et
  vérifié par rapport à sa somme de contrôle publiée), qui récupère les jars de
  Metals dans votre dossier de configuration.
  Il tourne sur le JDK choisi pour les builds et les exécutions (Java 17 ou
  ultérieur).

Il y a trois points d’entrée : un bouton **Installer…** par serveur dans **Paramètres → LSP**, un
**bandeau** dans l’éditeur quand vous ouvrez un fichier dont le serveur manque
(désactivez cette invitation avec `view.toggleInstallPrompts` ; son **Plus tard** vaut pour tous les fichiers de
ce type dans la fenêtre), et le sélecteur **Installer : Serveur de langage…**
(`install.languageServer`). Après l’installation, le serveur est détecté
automatiquement et s’active sans redémarrage. Editora n’installe jamais les
environnements d’exécution sous-jacents (Node, Python, Go, …) ; s’il en manque
un, il vous indique lequel installer d’abord.

Un serveur qu’Editora ne peut pas installer (celui de Dart, celui de PowerShell,
ou l’un des vôtres dans
`language-servers.json`) reçoit aussi un bandeau quand il est activé mais
introuvable : il nomme le programme qu’Editora a cherché, et son bouton ouvre
l’endroit où cette commande est définie (la carte du serveur dans Paramètres →
LSP, ou `language-servers.json` pour l’un des vôtres). **Plus tard** fonctionne
comme pour l’installation.

**LSP : Activer/désactiver un serveur…** et **LSP : Définir la commande du
serveur…** listent chaque serveur par son nom, les vôtres en dernier ; choisir
l’un des vôtres ouvre `language-servers.json`, où se trouvent son interrupteur
et sa commande. Une commande que vous y définissez et qui n’est ni dans votre
`PATH` ni un fichier exécutable est quand même enregistrée (elle peut être
destinée à un hôte distant), et la barre d’état avertit que le serveur risque
de ne pas démarrer.

Le serveur Bash vérifie le code avec ShellCheck et formate avec shfmt, qu’il
n’installe pas lui-même. Editora installe ces deux outils séparément ; voir
[ShellCheck et shfmt](/docs/shell#shellcheck-and-shfmt).

Installer par-dessus une version existante peut être relancé sans risque. Un
serveur téléchargé est décompressé à côté de celui qui est installé et ne le
remplace qu’une fois complet et confirmé comme l’outil attendu, donc une
installation ratée ou interrompue laisse la version qui fonctionne en place.

Pour Astro, le démarrage localise aussi le SDK TypeScript requis par `astro-ls`,
qu’il soit remonté dans l’espace de travail ou qu’il s’agisse du TypeScript 5.9.3
propre à Editora, la même copie que celle qu’utilise le
[serveur TypeScript / JavaScript](/docs/javascript-typescript#language-server).
Un SDK TypeScript à l’intérieur du projet n’est chargé que depuis un dossier
approuvé ; sinon, Editora utilise le sien ou celui qui se trouve à côté du
serveur, ou ne démarre pas le serveur tant que vous n’avez pas approuvé le dossier. L’invite d’approbation liste le SDK quand le dossier contient un
`astro.config.*` ou qu’un fichier `.astro` est ouvert.

## Racines d’espace de travail et durée de vie

Un serveur tourne une fois par racine d’espace de travail. La racine est le
projet actif, sinon le marqueur de build le plus proche (`pom.xml`, `package.json`, `go.mod`, `Cargo.toml`, etc.),
sinon le répertoire du fichier. Les fichiers d’un même langage dans un projet
partagent un seul serveur. Python cherche d’abord ses propres marqueurs, et un
sous-projet Python à l’intérieur d’un projet obtient son propre serveur ; voir
[Sous-projets Python](/docs/python#python-sub-projects).
Une page HTML sans projet, et sans `package.json` ni `.git` au-dessus d’elle (un
fichier dans votre dossier personnel ou plus haut ne compte pas), a pour racine
la racine de son site, selon la règle unique qu’utilise aussi l’Aperçu en direct
HTML : le dossier le plus proche qui contient un
`index.html`, puis en remontant tant que le dossier du dessus en contient un
aussi, jamais jusque dans votre dossier personnel, Téléchargements, Bureau,
Documents ou un dossier temporaire. Ainsi, tout le site statique partage un seul
serveur, ses liens `/css/…` sont résolus, et le Ctrl-clic et le navigateur sont
d’accord. Une page avec un `package.json` ou un `.git` au-dessus d’elle a sa
racine là, tandis que l’aperçu sert toujours la racine de son site, donc les deux
ne sont d’accord que si ce dossier est la racine du site (voir
[Ce qui est servi](/docs/html-live-preview#what-is-served)). Aller à la définition sur un lien `/…`
et les vérifications du balisage utilisent la racine du serveur pour une page
hors du projet, même quand aucun serveur ne tourne.

Un fichier placé directement dans votre dossier personnel, le dossier des
fichiers temporaires ou à la racine d’un disque (`~/.bashrc`, `/tmp/x.sh`) a
tout ce dossier pour racine. Editora indique au serveur Bash de ne pas parcourir
un tel dossier à la recherche d’autres scripts, donc ouvrir un fichier isolé ne
parcourt pas tout votre dossier personnel. Le fichier lui-même reçoit toujours
diagnostics, complétion et navigation.

**Un seul processus serveur peut servir plusieurs racines.** Un serveur qui
accepte les dossiers d’espace de travail au fil de leurs arrivées et départs
(Pyright, gopls, rust-analyzer, yaml-language-server et d’autres qui l’annoncent
au démarrage) reçoit une seconde racine de la même fenêtre comme un dossier
d’espace de travail de plus au lieu d’un second processus : un sous-projet
Python, ou un fichier Go d’un autre dépôt. Chaque racine garde ses propres
paramètres, comme le `.venv` propre à un sous-projet Python, et ses diagnostics
et Aller à la définition fonctionnent comme avant. Une racine quitte l’espace de
travail du serveur trois minutes après la fermeture de son dernier fichier, et
revient quand vous en rouvrez un. Les serveurs Java, XML, Maven,
HTML, Bash, TypeScript et Astro, qui démarrent avec des paramètres tirés de leur
racine, tournent toujours une fois par racine, de même qu’un serveur qui
n’accepte pas les dossiers d’espace de travail (typescript-language-server), et
chaque serveur d’un projet sur un hôte distant, dans un conteneur ou dans WSL.
Un serveur qui charge le build d’un projet (rust-analyzer, par exemple) n’ajoute
une racine que si les deux sont des dossiers approuvés, et retirer
l’approbation d’une racine rattachée le redémarre. Démarrez Editora avec
`-Deditora.lsp.multiRoot=false` pour revenir à un serveur par racine.

Les serveurs démarrent **par onglet, quand vous le visitez**, plutôt que tous à
la fois pendant la restauration d’une session, et ils **s’arrêtent quand leur
dernier fichier se ferme**, après un délai de grâce de trois minutes pour que la
réouverture d’un fichier garde le serveur prêt. Une question qu’un agent pose au
serveur d’un projet sans fichier ouvert (ses problèmes, des références, des
symboles, une définition ou un survol) compte comme une utilisation : le serveur
s’arrête trois minutes après la fermeture de son dernier fichier et la dernière
question posée, selon ce qui arrive en dernier.

**Les gros serveurs se relaient.** jdtls (Java), le serveur Kotlin et Metals
(Scala) prennent chacun un ou deux gigaoctets, et l’indexation d’un gros projet
occupe plusieurs cœurs pendant une minute. pyright (Python) les rejoint sur un
gros projet (2 000 fichiers Python ou plus) : une recherche dans tout le projet
(*LSP : Aller au symbole dans l’espace de travail*, *LSP : Rechercher les
références*, la recherche de symboles d’un agent) lui fait lire chaque fichier,
et il occupe alors 1,5 à 4 Go. Quel que soit le nombre de fenêtres et de
worktrees d’agent que vous avez ouverts, Editora en exécute au plus un à six à
la fois, selon la mémoire de votre ordinateur (un à 8 Go, deux à 16 Go, cinq à
32 Go, six à 64 Go ou plus), et en laisse au plus un à trois indexer un projet
de zéro en même temps (davantage avec 32 Go et 8 cœurs). Un serveur au-delà de
la limite attend, et la barre d’état l’indique (« jdtls: Java attend un
emplacement libre ») ; il démarre quand un autre s’arrête. Un serveur dont tous
les fichiers sont fermés, et auquel aucun agent n’a rien demandé dans les trois
dernières minutes, est arrêté aussitôt pour faire de la place, au lieu de
l’être après son délai de grâce. Un projet Java déjà ouvert auparavant redémarre
à partir de son index enregistré en quelques secondes et n’attend pas
l’indexation d’un autre projet. Un serveur TypeScript doté de plus de mémoire
que la valeur par défaut de Node (voir
[JavaScript & TypeScript](/docs/javascript-typescript#language-server)) compte
aussi sur un gros projet (2 000 fichiers TypeScript et JavaScript ou plus),
pondéré par sa mémoire. Les autres serveurs (TypeScript avec sa mémoire par
défaut ou sur un projet plus petit, XML, …), et pyright sur un projet plus
petit, n’attendent jamais. pyright et TypeScript n’attendent jamais
l’indexation d’un autre projet, seulement un emplacement.

**Deux fenêtres sur un même projet partagent ses serveurs de langage.** La
seconde fenêtre rejoint les serveurs que la première exécute, donc un projet
Java n’est pas importé deux fois et la seconde fenêtre ne coûte pas de mémoire
supplémentaire (un jdtls prend environ 1,5 Go). Il en va de même pour chaque
serveur qui tourne sur cet ordinateur (pyright, gopls, rust-analyzer, …) ; les
serveurs d’un projet distant appartiennent à sa fenêtre. Les deux fenêtres affichent ses
diagnostics ; une fenêtre qui s’ouvre pendant que jdtls importe encore le projet
attend la fin avant d’indiquer que le projet est prêt. Une question
que pose le serveur, comme la classe à importer,
va à la fenêtre dans laquelle vous travaillez. Fermer une fenêtre laisse le
serveur à l’autre, et il s’arrête quand la dernière fenêtre se ferme. Le
redémarrer dans l’une ou l’autre fenêtre le redémarre pour les deux, et l’autre
fenêtre rouvre ses fichiers sur le nouveau serveur. Le serveur Spring Boot est
partagé entre fenêtres de la même façon.

*LSP : Redémarrer le serveur…* (`lsp.restartServer`) redémarre un serveur, celui
du fichier actif sauf si vous en choisissez un autre, et laisse tous les autres
serveurs tourner. *LSP : Redémarrer les serveurs de langage* (`lsp.restartServers`) redémarre tous les serveurs de la
fenêtre, sur tous les projets. L’une comme l’autre demande d’abord quand une
session de débogage Java tourne dans le serveur Java, puisque le redémarrer met fin à cette session. Les projets sur un hôte distant, dans un conteneur ou dans
WSL ont toujours un serveur par fenêtre.

jdtls garde un index pour chaque dossier Java que vous avez ouvert, sous
`jdtls-workspaces` dans votre dossier de configuration : environ 40 Mo chacun,
et souvent bien plus.
**LSP : Vider les caches d’index Java** (`lsp.clearJavaIndexCaches`) supprime
chaque index qu’aucun serveur en cours d’exécution n’utilise et indique l’espace
libéré ; ceux qui sont utilisés sont gardés et comptés. jdtls reconstruit l’index
d’un projet la prochaine fois que le projet s’ouvre. La commande fonctionne aussi
avec LSP désactivé.

Les index du JDK et de vos bibliothèques sont gardés une seule fois pour tous les
projets, dans `jdtls-shared-index` à côté de `jdtls-workspaces`, si bien que
chaque projet ou worktree supplémentaire n’ajoute que ses propres sources. La
commande vide aussi ce dossier, mais seulement quand aucun serveur Java ne
tourne, dans cette fenêtre ou dans un autre Editora ; sinon elle le garde et le
compte avec ceux qui sont utilisés.

Un fichier Java sans nom en `.java` (un script shebang `java --source 25` sans
extension, ou un fichier passé en Java dans la barre d’état) est présenté à
jdtls comme une copie `.java` temporaire, puisque jdtls ne travaille que sur des
fichiers nommés `.java`. Il reçoit la complétion, le survol, le plan et les
erreurs de syntaxe, et un import qu’ajoute une complétion va sous la ligne `#!`.
La copie se trouve hors de tout projet, donc les erreurs de type ne sont pas
signalées. Un script dans un dossier distant ne reçoit pas de copie.

## Serveurs de langage sur un hôte distant

Un fichier dans un [dossier distant](/docs/remote) est servi par un serveur de
langage qui tourne sur son hôte, une fois que cet hôte
[a le droit d’exécuter des commandes](/docs/remote#allowing-a-host-to-run-commands) :
complétion, survol, diagnostics, aller à la définition, renommage et le reste
fonctionnent comme pour un fichier local. Le serveur est celui que trouve le
`PATH` de l’hôte. Pour en utiliser un autre, ajoutez une ligne
`server = command` pour cet hôte sous **Serveurs de langage** dans Paramètres →
Distant, par exemple `python = basedpyright-langserver --stdio`. Une commande définie dans
Paramètres → LSP n’est utilisée sur l’hôte que si c’est un simple nom de
programme plutôt qu’un chemin sur cette machine.

- Tous les fichiers sur l’hôte du projet partagent le serveur du projet, y
  compris un fichier hors du dossier du projet, comme une source de bibliothèque
  atteinte par Aller à la définition.
- Les renommages et les autres modifications sur plusieurs fichiers créent,
  déplacent et suppriment des fichiers sur l’hôte.
- **`pom.xml`** utilise le serveur XML ordinaire de l’hôte, sauf si une ligne
  `maven-pom = command` pour l’hôte, ou un simple nom de programme défini dans
  Paramètres → LSP, y désigne un serveur Maven. La copie propre à Editora, qui
  tourne depuis un dossier de cette machine, n’est jamais envoyée à l’hôte. Il en
  va de même dans un conteneur ou WSL.
- **Python** : on indique à Pyright sur l’hôte l’environnement virtuel du projet
  tel que l’hôte le nomme, trouvé là-bas comme [Exécuter](/docs/run-debug) le
  trouve, sinon l’outil `python` propre à l’hôte. L’élément de la barre d’état le
  nomme, par exemple
  `python (.venv)`, sans l’exécuter sur cette machine. Si la connexion tombe, le
  `python3` propre à l’hôte est utilisé.
- **Java** fonctionne aussi : jdtls tourne sur l’hôte avec les JDK de l’hôte et
  garde son index dans `~/.cache/editora` là-bas.
  *LSP : Vider les caches d’index Java* ne vide que les index de cette machine.
- Les fichiers modifiés sur l’hôte, par un `git pull` dans un terminal par
  exemple, parviennent au serveur quand la fenêtre d’Editora revient au premier
  plan, puis chaque minute tant qu’elle y reste. Chaque vérification liste
  jusqu’à 300 dossiers et 5 000 fichiers, et ignore les environnements virtuels.
- Perdre la connexion arrête les serveurs de l’hôte sans signaler de plantage,
  et la reconnexion les redémarre.
- Le serveur Astro ne tourne pas encore sur un hôte.

## Serveurs de langage dans un conteneur ou WSL

Un projet dont les outils [s’exécutent dans un conteneur](/docs/remote#tools-in-a-container)
ou, sous Windows, [dans une distribution WSL](/docs/remote#tools-in-wsl-windows)
y fait tourner ses serveurs de langage, chacun étant celui que trouve le `PATH`
du conteneur ou de la distribution, et informé des fichiers sous les noms qu’ils
portent à l’intérieur. Une commande définie dans Paramètres → LSP n’y est
utilisée que si c’est un simple nom de programme.

- Quand les outils du projet passent dans un conteneur ou en sortent, un serveur
  démarré de l’autre côté est arrêté et ses fichiers se rouvrent sur le bon.
- **Java** : jdtls tourne à l’intérieur avec les JDK qui s’y trouvent, et garde
  son index dans `~/.cache/editora` à l’intérieur, donc il est conservé d’un
  redémarrage d’Editora à l’autre tant que le conteneur existe. *LSP : Vider les caches d’index Java* ne vide que les index
  de cette machine.
- **Python** : on indique à Pyright à l’intérieur l’environnement virtuel du
  projet sous le nom qu’il porte à l’intérieur, comme sur un hôte distant.
- Les fichiers modifiés à l’intérieur parviennent au serveur de la même façon que
  sur un hôte distant : quand la fenêtre revient au premier plan, puis chaque
  minute tant qu’elle y reste.
- Le serveur Astro ne tourne pas encore dans un conteneur ou une distribution.

## Trouver le binaire du serveur

Une application lancée depuis l’interface graphique hérite d’un `PATH` réduit
qui omet souvent les répertoires de Homebrew, de npm et des gestionnaires de
versions. Editora reconstruit le `PATH` à partir de votre shell de connexion
plus les emplacements d’installation habituels avant de lancer un serveur, ce
qui récupère par exemple le dossier bin de `node` propre à chaque version de nvm.
Si un serveur reste introuvable, indiquez son chemin absolu dans les Paramètres.
Voir [Dépannage](/docs/troubleshooting#external-tools-arent-found)
pour plus de détails.

## Notes et limites

Un fichier parvient à son serveur une fois chargé, avec tout son texte dans
l’unique message d’ouverture. Le serveur ne le voit jamais vide d’abord, donc un
fichier XML n’affiche pas d’erreur passagère « Premature end of file » pendant
son ouverture. L’indentation indiquée au serveur, que suivent les correctifs
rapides et les fichiers générés, est lue dans le fichier et tenue à jour pendant
que vous modifiez. La synchronisation des documents est **incrémentale** pour les
serveurs qui l’acceptent (la plupart), avec une resynchronisation complète
périodique comme filet de sécurité contre les divergences, et la coloration
sémantique ne transfère que ce qui a changé sur les serveurs qui prennent en
charge les deltas de jetons. Les diagnostics des
fichiers qui ne sont pas ouverts sont écartés par défaut, pour garder la fenêtre
Problèmes centrée sur ce que vous modifiez, et le sélecteur de projet entier
ci-dessus lève cette limite quand vous le voulez. Java peut [organiser les
imports et formater à l’enregistrement](/docs/java#java-only-assists), JavaScript
et TypeScript ont leurs propres
[actions à l’enregistrement](/docs/javascript-typescript#actions-on-save), et
Python peut [formater à l’enregistrement](/docs/python#formatting-python) avec
Ruff ou Black ; tout autre langage dont le serveur formate peut
[formater à l’enregistrement avec le serveur de langage](/docs/lsp-editing#format-on-save).

La bibliothèque du protocole est **LSP 3.18 / DAP 1.70**. Deux champs qu’elle a
élargis concernent Editora. Le message d’un diagnostic peut être du balisage
plutôt que du texte brut ; le texte du balisage est utilisé, donc un
soulignement ondulé porte toujours son explication. Une modification de document
peut être une modification de type **extrait** portant des espaces réservés
`${1:name}`.
Editora la **refuse** plutôt que de l’appliquer, puisque l’insérer comme texte
brut écrirait le balisage de l’espace réservé dans votre fichier. C’est la même
règle du tout ou rien qui couvre déjà les créations et suppressions de fichiers,
et en pratique aucun serveur n’en envoie, parce qu’Editora n’annonce pas cette
capacité.

## Ce que font les serveurs

- [Naviguer et lire le code](/docs/lsp-navigation) : aller à la définition, références, symboles, hiérarchie des appels et des types, survol, aide à la signature, indications en ligne, lentilles de code et diagnostics fournis par un serveur de langage.
- [Modifier le code avec un serveur](/docs/lsp-editing) : actions de code, correctifs rapides, renommage avec aperçu, refactorisations Java, formatage, et les plages de repli et de sélection du serveur.

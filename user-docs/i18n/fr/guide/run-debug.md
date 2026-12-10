---
title: Exécuter des programmes
description: "Exécuter des fichiers depuis la gouttière, exécuter la classe principale d’un projet et enregistrer des configurations d’exécution, en local, sur un hôte distant ou dans un conteneur."
source: 831d3358d5ac
---

Cette page traite de l’exécution des programmes et de l’enregistrement des configurations d’exécution. Les points d’arrêt,
le pas à pas et la fenêtre Débogage se trouvent sur [Débogage](/docs/debugging), et ce qui est
propre à un langage se trouve sur sa page, sous **Langages** dans la barre latérale.

## Exécuter des fichiers

Vous pouvez exécuter des programmes Java à fichier unique, des scripts Python, Node.js, Deno et shell,
des fichiers Groovy, Kotlin, Clojure, Scala, PHP, Ruby, Elixir, PowerShell et Dart,
et des programmes C, C++, Go et Rust, même avec les
[services de langage](/docs/lsp) désactivés. Un ▶ vert apparaît dans la gouttière d’un
fichier exécutable :

- un **fichier source compact Java** (JEP 512, un `.java` avec un `void main` de premier niveau)
  ou un fichier Java sans extension avec un shebang `java --source 25+`,
- un **programme Java à fichier unique** : un `.java` hors d’un projet Maven ou Gradle
  dont la première classe a un `static void main(String[] args)`. Le ▶ se place sur ce
  `main`, et Exécuter le fichier exécute le fichier avec le lanceur de source
  (`java Hello.java`), qui le compile d’abord en mémoire. Un main `public` s’exécute
  sur le JDK 11 ou plus récent ; un main qui n’est pas `public` nécessite le JDK 25. Le lanceur exécute
  la première classe du fichier : un `main` dans une classe suivante n’a donc pas de ▶. Dans un
  projet Maven ou Gradle, le `main` d’une classe s’exécute plutôt par le build, depuis
  son propre ▶ (voir [Exécuter la classe principale d’un projet](#running-a-projects-main-class)),
- un script **Python** (le ▶ se place sur la garde `if __name__ == "__main__"`,
  écrite dans un sens ou dans l’autre, avec l’un ou l’autre type de guillemets ou entre parenthèses ; voir
  [Scripts Python](/docs/python#running)),
- un fichier **JavaScript ou TypeScript** (`.js`, `.mjs`, `.cjs`, `.ts`, `.mts`,
  `.cts`) ou un script dont le shebang nomme `node` (voir
  [Scripts Node.js](/docs/javascript-typescript#running)). Dans un
  projet **Deno** (le dossier le plus proche au-dessus du fichier qui a un `deno.json` ou un
  `deno.jsonc`), le fichier s’exécute avec `deno run --allow-all` depuis ce dossier,
  et un fichier de test avec `deno test`,
- un script **shell** : `.sh`, `.bash`, `.zsh`, `.ksh` et les autres types de
  shell, ou un fichier dont le shebang nomme un shell (voir
  [Scripts shell](/docs/shell#running)). Les fichiers de démarrage qu’un shell lit plutôt
  qu’il ne les exécute, comme `.bashrc`, `.profile`, `.zshrc`, `.bash_logout`,
  `.xinitrc` et `.envrc`, n’ont pas de ▶.
- un script ou une classe **Groovy** (`.groovy`) : le ▶ se place sur son
  `static void main` quand il en a un, sinon sur la première ligne. Voir
  [Scripts Groovy](/docs/groovy#running).
- un script **Kotlin** (`.kts`, `.main.kts`), avec le ▶ sur sa première ligne, ou un
  fichier `.kt` avec un `fun main` de premier niveau, avec le ▶ sur cette ligne. Voir
  [Fichiers Kotlin](/docs/kotlin#running).
- un fichier **Clojure** (`.clj`, `.cljc`, `.bb`, ou un script avec un shebang `clojure` ou
  `bb`) : le ▶ se place sur son `(defn -main` quand il en a un, sinon sur la
  première ligne. Les fichiers EDN (`deps.edn` et autres), `project.clj` et
  ClojureScript (`.cljs`) n’ont pas de ▶. Voir [Fichiers Clojure](/docs/clojure#running).
- un programme **Scala** : le ▶ se place sur un `@main def`, un `object … extends App`
  ou le `def main(args: Array[String])` d’un objet, et sur la première ligne d’un
  script `.sc`. Une définition de build (`build.sbt`, `build.mill`, `build.sc`) n’en a
  pas. Voir [Fichiers Scala](/docs/scala#running).
- un script **PHP** qui a du code à lui, l’`index.php` d’une application web, l’`artisan`
  de Laravel (le ▶ sur la première ligne), ou un fichier de test PHPUnit (le ▶ sur sa
  classe). Un fichier qui ne contient que des classes n’en a pas. Voir [Fichiers PHP](/docs/php#running).
- un script **Ruby**, un fichier RSpec ou Minitest, ou le point d’entrée d’une application Rails ou Rack,
  comme `config.ru`. Un fichier qui ne contient que des classes, des modules et des méthodes n’en a pas.
  Voir [Fichiers Ruby](/docs/ruby#running).
- un fichier de test **Elixir** (`…_test.exs`, le ▶ sur son `defmodule`) ou un script
  (`.exs`, le ▶ sur sa première ligne) : `mix test` ou `mix run` dans un projet Mix,
  `elixir file` en dehors. Un module (`.ex`) n’a pas de ▶. Voir
  [Elixir](/docs/elixir#running).
- un script **PowerShell** (`.ps1`), le ▶ sur sa première ligne, exécuté avec `pwsh`.
  Un module (`.psm1`) ou un fichier de données (`.psd1`) n’en a pas. Voir
  [PowerShell](/docs/powershell#running).
- un programme **C, C++, Go ou Rust** : un fichier C ou C++ isolé, ou un fichier d’un projet CMake ou
  Make, avec un `main` ; un fichier Go de `package main` (ou un fichier de test Go) ;
  un fichier Rust d’un paquet Cargo avec un `main`. Exécuter le fichier le compile comme le fait
  [Déboguer le fichier](/docs/debugging#start-debugging) (`cc -g -O0` pour un fichier C isolé, le
  build propre au projet sinon) et exécute le programme dans la console Exécuter, avec
  sa sortie et son code de sortie.
- un fichier **Dart** avec un `main` de premier niveau, exécuté avec `dart run`, ou avec
  `flutter run` dans une application Flutter. Voir [Dart](/docs/dart#running).

Cliquez sur le ▶, utilisez *Exécuter le fichier* du menu contextuel, ou appuyez sur la touche d’**Exécuter le fichier**
(`file.run` : `C-c r` dans Emacs, Ctrl+Shift+B dans VS Code). La sortie
s’affiche dans la fenêtre d’outils **Exécuter** (`M-9`), qui accepte **l’entrée standard (stdin)**, si bien que
les programmes de type console fonctionnent. Double-cliquez sur une **ligne de trace de pile** pour aller au
fichier et à la ligne : les cadres JVM du code Java, Kotlin, Groovy, Scala et Clojure
(et le format propre à Clojure, `at my-app.core/f (core.clj:4)`), les cadres Python et Node, et
les erreurs shell comme `deploy.sh: line 12: …`. Un cadre Node ou une erreur `tsc` s’ouvre
aussi à sa colonne, y compris pour un chemin `file://` de module ES et un chemin qui contient des espaces.
Pour Python, cela couvre les cadres de traceback de n’importe quel fichier (y compris un script sans extension
`.py`), les emplacements `app.py:12:` dans les avertissements et dans la sortie de pytest, mypy ou Ruff,
et les lignes `> app.py(12)` de pdb ; les cadres `<stdin>` et `<frozen …>` n’ont
pas de fichier à ouvrir.

La première ligne de la console, en grisé, est la commande qui a démarré un script ou
une exécution de tests : quel interpréteur s’est exécuté, avec quelles options, sur quel fichier.

![hello.py avec une flèche d’exécution verte dans la gouttière sur sa garde __main__, et la fenêtre d’outils Exécuter en dessous, qui affiche la puce d’environnement Python 3.13, Processus terminé avec le code de sortie 0, la ligne de commande en grisé et la sortie du script](/screenshots/docs/run-file.png "Un script Python après une exécution : le ▶ dans la gouttière, la puce d’environnement d’exécution, et la ligne de commande au-dessus de la sortie.")

La console lit les codes de terminal qu’impriment les programmes : les couleurs sont dessinées dans les
couleurs du thème, un retour chariot (`\r`) réécrit la ligne en cours pour qu’une
barre de progression reste sur une seule ligne, et `clear` vide la console. Les autres codes
de curseur sont ignorés. Arrêter met fin au programme et à tout ce qu’il a démarré, et la
console indique alors **Arrêté**. Sous macOS et Linux, un programme Python ou Node.js
(et npm, pnpm, yarn ou bun) démarré sur cet ordinateur reçoit d’abord Ctrl-C
(SIGINT), pour pouvoir faire le ménage (les blocs `finally` et les gestionnaires `atexit`
d’un programme Python s’exécutent), et n’est arrêté de force que s’il tourne encore un instant plus tard.

La console garde la sortie la plus récente. Quand un programme imprime plus vite que la
console ne peut l’afficher, certaines lignes sont sautées (le programme n’est jamais ralenti),
mais le dernier écran est toujours complet, et la console indique qu’une partie de la sortie
a été sautée. Quand la console atteint sa taille limite, elle supprime la sortie la plus ancienne
et l’indique en haut. **Terminer l’entrée** dans l’en-tête de la console, ou
`Ctrl+D` dans le champ de saisie vide, ferme l’entrée du programme, pour qu’une boucle qui
lit des lignes jusqu’à la fin de l’entrée puisse se terminer (*Exécuter : Terminer l’entrée du programme*,
`run.endInput`).

Pendant qu’un programme tourne, un petit **indicateur d’activité** tourne à côté de l’état de la fenêtre Exécuter,
depuis le lancement (y compris la commande avant le lancement d’une configuration) jusqu’à ce que le
programme se termine, soit arrêté ou échoue à démarrer, si bien qu’un script qui imprime peu
n’a pas l’air bloqué. Le bouton Exécuter de la barre latérale des fenêtres d’outils affiche le même
indicateur sur son icône, ce qui montre qu’une exécution est en vie quand la fenêtre Exécuter est fermée ou
qu’une autre fenêtre est ouverte à sa place.

### Sous quel environnement d’exécution un programme tourne

À côté de l’état, la fenêtre Exécuter nomme l’environnement d’exécution sous lequel le programme tourne :
**Java 25.0.4 (Temurin)**, **Python 3.13.5**, **Node.js 24.18.1**,
**Groovy 5.1.3 (Java 25.0.4)**, **Kotlin 2.4.21 (Java 25.0.4)**, **Clojure CLI 1.12.6.1673**,
**Leiningen 2.13.0**, **Babashka 1.13.226**, **Scala CLI 1.18.0 (Scala 3.9.0)**, **Bash 5.2.37** ou **GNU Make 4.4.1**. Un environnement Java affiche aussi sa
distribution (Temurin, Corretto, Zulu, GraalVM CE et d’autres) quand le JDK
en nomme une. Survolez le nom pour voir le texte de version propre à l’environnement et, pour Java,
le dossier du JDK.

Le nom vient du programme même que démarre l’exécution, interrogé dans le dossier de l’exécution
et avec son environnement. Le JDK d’une configuration d’exécution, le `python` d’un environnement
virtuel, une version choisie par pyenv et l’environnement propre d’un hôte distant ou d’un conteneur
sont donc ce qu’il affiche, plutôt que ce qui vient en premier dans votre
PATH. Il apparaît un instant après le lancement (le programme ne l’attend pas),
reste après la fin du programme, et est remplacé par l’exécution suivante. Un simple script
`sh` et un programme compilé n’affichent pas d’environnement d’exécution, pas plus que la
commande avant le lancement d’une configuration.

Un cadre **Java** cliqué dans la console Exécuter, de test ou de build est résolu par le
serveur de langage, si bien qu’un cadre à l’intérieur d’une dépendance ou du JDK ouvre sa source
au lieu de signaler « introuvable ». Les cadres de votre propre code s’ouvrent comme d’habitude, et
la correspondance par nom de fichier gère tout ce que le serveur ne sait pas situer, ainsi que toutes les
traces qui ne sont pas du Java.

Passez des **arguments du programme** propres à chaque fichier avec `file.runWithArgs` (mémorisés d’une
exécution à l’autre et réutilisés par le débogueur), et répétez la dernière exécution avec `run.rerun`.
Relancer enregistre d’abord le fichier qu’il exécute, même quand un autre onglet est au premier plan. *Exécuter : Rechercher dans
la sortie* (`run.findInOutput`) ouvre une barre de recherche sur la console Exécuter, avec chaque
occurrence surlignée.

La sortie de journal est colorée élément par élément, comme un terminal l’afficherait : l’horodatage,
le niveau, l’identifiant de processus, le thread, le logger, les exceptions que nomme un
message, et les cadres d’une trace de pile avec leurs emplacements `File.java:12`.
Les formats de Spring Boot, Logback, Log4j, java.util.logging et du `logging` de Python
sont lus tels quels ; une ligne que le programme a colorée lui-même garde ses propres couleurs.
Le bouton **Filtrer** (l’entonnoir), ou *Exécuter : Filtrer la sortie*
(`run.filterOutput`), ouvre la barre de filtre de la [visionneuse de journaux](/docs/log-viewer) sur
la console : un niveau minimal, un motif de lignes à afficher et un autre de lignes à masquer. Une
ligne ERROR garde sa trace de pile, et la sortie qui arrive pendant qu’un filtre est actif
est filtrée à son arrivée. Fermez la barre pour tout revoir.
Les arguments sont découpés comme un shell les découpe : mettez entre guillemets un argument qui
contient des espaces (`"two words"` ou `'two words'`), et mettez une barre oblique inverse devant une
espace, un guillemet ou une barre oblique inverse pour les garder (`O\'Brien`). Entre guillemets doubles, `\"`
et `\\` sont des séquences d’échappement ; une barre oblique inverse devant tout autre caractère est conservée, si bien qu’un
chemin Windows comme `C:\tools\x.exe` est gardé tel que tapé. Un guillemet non fermé
arrête l’exécution avec un message au lieu de réunir le reste de la ligne en un seul
argument. `$NAME` dans un argument est transmis tel qu’écrit.
Un fichier source compact Java nécessite le JDK 25 ou plus récent ; un programme à fichier unique nécessite
le JDK indiqué plus haut. Editora vérifie le lanceur exact qu’il a choisi avant
l’exécution, et un shebang sans extension peut demander une release de source plus récente.

Le JDK qui exécute Java est celui du projet quand il en nomme un, sinon
**Paramètres → Outils de build → JDK par défaut**, sinon le `java` de votre `PATH`. Un
projet le nomme dans `.sdkmanrc` ; dans `jkit.toml`, `.tool-versions` ou
`.java-version` quand [jkit](/docs/build-tools#jkit) est installé ; ou dans
`.editora/settings.json` dans un dossier approuvé (voir
[Le JDK du projet](/docs/build-tools#the-projects-jdk-maven-gradle-sbt-and-graalvm)).
Ce JDK est utilisé par Exécuter, Déboguer, la résolution du classpath Maven, les tâches Maven et
les étapes avant le lancement, dans un projet Maven comme pour un fichier ou un dossier Java sans
Maven ni Gradle, et le serveur de langage Java compile pour lui. Les JDK
installés sont découverts aux emplacements habituels de la plateforme et via les gestionnaires de versions
courants. Le champ **JDK** d’une configuration d’exécution peut hériter de ce choix ou
le remplacer pour une configuration. Un
JDK par défaut modifié atteint aussitôt un serveur de langage en cours d’exécution, sans redémarrage.

### Exécuter avec trace

**Exécuter : Exécuter avec trace** (`run.trace`, aussi dans le menu Exécuter et dans le menu
contextuel de l’éditeur sur un script shell) exécute le script shell actif avec `-x`,
en gardant l’interpréteur du shebang. Sous bash, chaque commande est imprimée avant
de s’exécuter, avec son fichier et sa ligne :

```
+/home/me/deploy.sh:12: tar czf site.tgz public
```

Double-cliquez sur une ligne de trace pour ouvrir cette ligne. Les lignes de trace sont dessinées en grisé, pas
comme des erreurs. Un script exécuté par `sh` ou `dash` est tracé aussi, mais ses lignes de trace
ne portent ni fichier ni ligne, car ces shells ne savent pas les imprimer. Les scripts zsh et
les scripts dans d’autres langages ne peuvent pas être tracés.

Pour tracer une [configuration d’exécution](#run-configurations), mettez `-x` dans ses
**Options de l’interpréteur** ; les lignes de trace renvoient à leur source de la même façon.

### Exécuter sur un hôte distant

Un fichier d’un [dossier distant](/docs/remote) s’exécute sur son hôte, quand cet hôte
[peut exécuter des commandes](/docs/remote#allowing-a-host-to-run-commands) ; sinon,
Exécuter le signale au lancement. Le mode distant est en bêta. Cela couvre Exécuter sur un fichier, la classe
principale d’un projet Java (le ▶ de la gouttière, *Exécuter la classe principale*, ou une configuration enregistrée, avec le classpath
que donne le `jdtls` ou le Maven de l’hôte), et les configurations de script, make et npm
d’un projet distant. Un script shell s’exécute sous l’interpréteur
que nomme son shebang, trouvé sur l’hôte, et Exécuter avec trace y fonctionne aussi ; les
invites `read -p` décrites plus haut ne s’affichent que pour une exécution locale. La sortie, l’entrée et
Arrêter fonctionnent comme pour une exécution locale, par la même connexion SSH, et un makefile à la racine d’un projet distant
affiche la barre d’outils des configurations d’exécution comme en local. Le
répertoire de travail d’une configuration est un dossier sur l’hôte.

C’est le `java` propre à l’hôte qui est utilisé, ou le **Dossier du JDK** défini pour cet hôte dans
Paramètres → Distant. Votre JDK par défaut local et le JDK remplacé d’une configuration
sont des chemins sur cette machine : ils ne sont donc pas envoyés à l’hôte.

Un script ou une configuration Python s’exécute sous l’**Interpréteur** de la
configuration, l’interpréteur choisi pour le projet, ou le venv du projet
sur l’hôte (un dossier `.venv`, `venv`, `env` ou `.env` là-bas). Sans aucun d’eux, il
utilise le **Python pour Exécuter et les tests** de l’hôte, dans Paramètres → Distant → Cet hôte
(voir [Distant](/docs/remote#what-runs-on-the-host)), puis l’**Interpréteur
Python** de **Paramètres → LSP → Python** quand c’est un simple nom de commande
plutôt qu’un chemin sur cette machine, puis le `python3` de l’hôte. `PYTHONPATH` reçoit
la racine du projet et son dossier `src/` ; le `PYTHONPATH` propre à l’hôte n’est pas
conservé, car Editora ne le connaît pas. Arrêter met fin à un programme distant immédiatement,
sans le Ctrl-C que reçoit d’abord un programme Python local.

Un script Node.js s’y exécute depuis son dossier de paquet, le dossier le plus proche au-dessus
de lui sur l’hôte qui a un `package.json`, comme en local. C’est aussi le cas dans un
conteneur et dans WSL. Un `.nvmrc` ou un `.node-version` sur l’hôte choisit son
Node.js dans le nvm de l’hôte (voir [Scripts Node.js](/docs/javascript-typescript#running)).

Un projet sur cette machine peut aussi s’exécuter sur un hôte : réglez l’option **Exécuter
sur** d’une configuration sur un [déploiement](/docs/deployments), et Editora copie ce qui a changé dans le
projet vers un dossier de l’hôte avant chaque exécution, puis y exécute le programme.

### Exécuter dans un conteneur ou WSL

Un projet dont les outils [s’exécutent dans un conteneur](/docs/remote#tools-in-a-container)
ou, sous Windows, [dans une distribution WSL](/docs/remote#tools-in-wsl-windows) y exécute
ses programmes : Exécuter sur un fichier, une classe principale, et tous les types de configuration
d’exécution, avec le `java`, les interpréteurs et l’environnement du conteneur ou de la
distribution. La sortie, l’entrée et Arrêter fonctionnent comme pour une exécution locale, et Arrêter met fin à
ce que le programme a démarré à l’intérieur. Les fichiers sont transmis sous les noms qu’ils
ont à l’intérieur, et le répertoire de travail absolu d’une configuration est lu comme un
dossier là-bas. Les conteneurs et WSL font partie de [Distant](/docs/remote), qui est en
bêta.

Un script Python choisit son interpréteur comme sur un hôte distant : l’**Interpréteur** de la
configuration, le choix du projet, ou le venv du projet (un venv créé à l’intérieur
du conteneur ou de la distribution, nommé par son chemin là-bas), sinon le `python3`
trouvé à l’intérieur. Arrêter y met fin immédiatement, comme sur un hôte distant.

## Exécuter la classe principale d’un projet

Au-delà des fichiers isolés, **Exécuter : Exécuter la classe principale…** (`run.mainClass`) et
**Débogage : Déboguer la classe principale…** (`debug.mainClass`) choisissent n’importe quelle classe principale du
**projet Maven ou Gradle** du fichier actif et l’exécutent dans la console Exécuter ou la déboguent
avec des points d’arrêt. Un ▶ vert apparaît aussi dans la gouttière à côté de chaque
`public static void main`, et le menu contextuel de l’éditeur propose
*Exécuter '….main()'* et *Déboguer '….main()'* (**Débogage : Déboguer la classe principale
au curseur**, `debug.mainClassAtCaret`).

**Exécuter : Exécuter le contexte du curseur** (`run.context` ; Ctrl+Shift+F10, ou ⌃⇧R sous
macOS, dans les jeux de raccourcis IntelliJ) exécute ce dans quoi se trouve le curseur : le test au
curseur (toute la classe de test quand le curseur est au-dessus de sa déclaration), sinon le
`main` de la classe comme le fait son ▶, sinon le fichier. Une classe Java qui n’a ni l’un ni l’autre le signale.

Deux chemins sont possibles, choisis automatiquement :

- Avec le **serveur de langage Java** configuré, Editora lui demande les classes principales
  du projet et le classpath résolu. C’est le chemin rapide, à l’échelle du projet, et
  c’est le seul qui permet de déboguer. Dans un dossier que vous n’avez pas approuvé, le
  serveur tourne sans le build : il ne connaît donc que les classes du JDK et les
  sources du projet (voir
  [Serveurs qui chargent le build d’un projet](/docs/lsp#servers-that-load-a-projects-build)).
- Sans lui, un simple **Exécuter** se rabat sur l’**outil de build** : Maven résout le
  classpath (`compile dependency:build-classpath`) et exécute le
  `main` du fichier, et Gradle délègue à sa tâche `run`, ou à `bootRun` dans un projet
  Spring Boot. Dans un build Maven multi-module, le repli trouve le
  réacteur du module par les `<modules>` des poms (un agrégateur un niveau plus bas, ou un
  dossier `modules/` sans pom à lui, compte ; la recherche ne quitte jamais
  le projet ouvert) et, quand la racine liste le module, exécute depuis la racine
  avec `-pl <module> -am`, si bien qu’un sous-module qui dépend d’un module voisin non installé
  s’exécute quand même. Un module que le réacteur ne contient pas est construit seul, et un build qui
  échoue avec « Could not find the selected project in the reactor » est retenté
  pour le module seul ; la console Exécuter indique quel mode a été utilisé. Les profils
  et les options cochés dans la fenêtre Maven sont ajoutés (sa bascule *Réacteur* ne l’est
  pas : le repli en décide lui-même). Le Maven qu’il exécute est celui qu’exécute la
  fenêtre Maven (`./mvnw` une fois approuvé, la commande personnalisée, sinon `mvn` dans
  votre `PATH`), dans la console Exécuter : sa sortie s’y affiche, Arrêter y met fin, et
  une seconde exécution est refusée pendant qu’il tourne. Quand il échoue, l’état cite la
  première ligne `[ERROR]` de Maven. Le classpath du programme ne porte que les portées compile et
  runtime ; une classe sous `src/test` reçoit le classpath de test. Le
  programme s’exécute sur le `java` du JDK par défaut ; si aucun n’est sélectionné, sur
  `$JAVA_HOME/bin/java`, celui avec lequel Maven a compilé, et seulement sans
  `JAVA_HOME` sur le `java` de votre `PATH`.

Le repli compile pendant la résolution du classpath, et dans un projet Maven ou
Gradle sur cet ordinateur, le chemin du serveur de langage **compile d’abord** lui aussi :
le `compile` de Maven (`test-compile` pour une classe sous `src/test`) ou le
`compileJava` de Gradle (`compileTestJava`) s’exécute dans la console Exécuter ou Débogage avant le
lancement, par le wrapper du projet une fois approuvé, la commande personnalisée, ou
l’outil de votre `PATH`. La compilation Maven construit depuis la racine du réacteur avec
`-pl <module> -am` quand la racine liste le module, sinon le module seul, et
emporte les profils et les options cochés dans la fenêtre Maven, comme le fait le repli.
Un build en échec annule le lancement : un clone tout frais ne
s’arrête donc pas sur une `ClassNotFoundException`, et un fichier modifié n’exécute jamais le
binaire précédent. Pour sauter ce build, désactivez **Compiler avant Exécuter et Déboguer**
dans **Paramètres → Outils de build** (c’est activé par défaut) ; une configuration d’exécution qui a sa propre
[étape avant le lancement](#a-step-before-the-launch) garde cette étape et n’est pas
compilée deux fois. Un lancement qui s’est fait sans le build imprime un conseil de compiler quand
la JVM ne trouve pas la classe principale.

## Lancer des tests

Un fichier de test a un ▶ à côté de chaque test qu’il contient, dans les langages dont
Editora exécute les tests. **Lancer le test au curseur** (`test.runAtCaret`) lance le test où se trouve
le curseur, **Déboguer le test au curseur** (`test.debugAtCaret`) le débogue, et
**Lancer les tests** (`test.run`) lance la tâche de test de l’outil de build. Les résultats remplissent
la fenêtre [Résultats des tests](/docs/test-runner), avec une ligne par test
pour le relancer, le déboguer ou l’ouvrir. La page de chaque langage sous **Langages** indique quels
frameworks de test il exécute.

## Configurations d’exécution

Une configuration d’exécution enregistre la façon dont quelque chose est lancé : un nom, ce qu’il faut
lancer, des **arguments du programme**, des **arguments de la JVM**, des **variables d’environnement**, un
**JDK remplacé** facultatif, et un répertoire de travail.

Les configurations d’exécution appartiennent à un [projet](/docs/workspace#projects) : chaque
fenêtre de projet garde sa propre liste. La fenêtre Aucun projet n’en a pas ; là, un
script ou un fichier Java compact s’exécute depuis le ▶ de sa gouttière ou avec **Fichier : Exécuter**
(`file.run`), comme décrit dans [Exécuter des fichiers](#running-files).

**Environnement** accepte des paires `KEY=value`, entre guillemets et échappées comme les
[arguments du programme](#running-files). `$NAME` et `${NAME}` dans une valeur sont remplacés
par cette variable : une variable définie plus tôt dans le même champ, sinon l’environnement
que le programme recevrait de toute façon, si bien que `PATH=/opt/tools/bin:$PATH` ajoute un dossier au
vrai `PATH`. Les guillemets simples gardent `$` tel quel. Dans un projet distant, une
variable qui n’est pas définie plus tôt dans le champ est transmise à l’hôte telle qu’écrite.

Une entrée `@path`, sans `=`, charge un **fichier `.env`**, comme le fait le `envFile` de VS Code :
`@.env`, ou `"@config/dev env/.env"` entre guillemets quand le chemin contient des espaces.
Un chemin relatif est relatif au répertoire de travail de la configuration. Le fichier
contient une paire `NAME=value` par ligne, lue comme la lisent les outils dotenv :

- les lignes vides et celles qui commencent par `#` sont ignorées, et un `export` devant
  le nom est retiré ;
- une valeur entre guillemets simples est prise telle qu’écrite ;
- une valeur entre guillemets doubles remplace `$NAME` et `${NAME}`, et lit `\n`, `\t`,
  `\"` et `\\` comme des séquences d’échappement ;
- une valeur sans guillemets s’arrête à un commentaire ` #`, est rognée, et remplace `$NAME` et
  `${NAME}`.

Un nom est remplacé par une variable définie plus tôt dans le fichier ou le champ, sinon par
l’environnement que le programme recevrait de toute façon. Les variables du fichier sont définies là où
se trouve l’entrée, si bien qu’une paire `NAME=value` ultérieure remplace l’une d’elles et peut l’utiliser
sous la forme `$NAME` : `@.env DEBUG=1` garde les valeurs du fichier mais active `DEBUG`. Quand
le fichier ne peut pas être lu, Exécuter et Déboguer s’arrêtent avant le lancement, et la barre
d’état nomme la configuration et le fichier, comme *Configuration "API" :
impossible de lire le fichier d’environnement /home/me/api/.env*.

Un **Répertoire de travail** relatif est relatif à la racine du projet, et un répertoire vide
désigne la racine du projet, sauf pour un script Python : celui-ci s’exécute dans le
dossier du script lui-même, comme le fait le ▶ de sa gouttière. Un chemin de script relatif est relatif
à la racine du projet lui aussi, quel que soit le répertoire de travail.
Exécuter nomme un répertoire de travail ou un script qui n’existe pas, et ouvre la
configuration sur le champ à corriger.

**Exécuter sur** choisit où s’exécute la configuration : **Cette machine**, ou l’un des
[déploiements](/docs/deployments) du projet, un dossier sur un hôte SSH vers lequel le
projet est copié avant l’exécution. **Déploiements…** à côté ouvre la liste.

### Ce qu’une configuration peut lancer

Choisissez un **Type** dans la fenêtre **Configurations d’exécution** du projet :

| Type | Lance |
| --- | --- |
| Classe main Java | un `main` du projet, via le serveur de langage ou l’outil de build |
| Application Spring Boot | le `main` d’une application Spring Boot, comme s’exécute une classe main Java, avec ses profils actifs et les données en direct activées (voir [Spring Boot](/docs/spring-boot#running-a-spring-boot-app)) |
| Script Python | un fichier `.py` avec le Python du projet (voir [Scripts Python](/docs/python#running)) |
| Module Python | un module par son nom, comme le fait `python -m app.main`, depuis la racine du projet |
| Script shell | un script avec l’interpréteur que nomme son shebang (ou `bash`), sauf si **Interpréteur** est défini |
| Script Node.js | un fichier `.js` ou `.ts` sous Node.js |
| Script Groovy | un fichier `.groovy` avec `groovy`, sur le JDK de la configuration ; ses arguments de la JVM vont dans `JAVA_OPTS` |
| Fichier Kotlin | un script `.kts` avec `kotlinc -script`, ou un programme `.kt` compilé et exécuté avec `java -jar`, sur le JDK de la configuration |
| Script Clojure | un fichier Clojure avec l’outil [que choisit Exécuter le fichier](/docs/clojure#running), sur le JDK de la configuration ; ses arguments de la JVM vont à la JVM du programme (arguments `-J` pour le Clojure CLI, `JVM_OPTS` pour Leiningen) |
| Scala (Scala CLI) | un fichier `.scala` ou `.sc` avec Scala CLI, sur le JDK de la configuration ; ses arguments de la JVM sont passés sous forme de `--java-opt` |
| Programme C / Programme C++ | un fichier C ou C++, compilé comme le compile Déboguer : son projet CMake ou Make, ou le fichier seul avec `cc` ou `c++` |
| Programme Go | le paquet d’un fichier Go (ou le fichier seul hors d’un module) ; un fichier de test exécute tous ses tests |
| Programme Rust (Cargo) | le paquet Cargo d’un fichier Rust ; un fichier de test exécute tous ses tests |
| Programme Dart (dart ou flutter) | un fichier Dart avec `dart run`, ou avec `flutter run` dans une application Flutter, comme l’exécute [Exécuter le fichier](/docs/dart#running) |
| Cible make | une cible d’un makefile |
| Script npm | un script nommé de `package.json`, exécuté avec le gestionnaire de paquets du projet |

Une configuration C, C++, Go, Rust ou Dart nomme un fichier source et le compile comme
le fait Déboguer, puis Exécuter démarre le programme dans la console Exécuter (ou dans un onglet
Terminal) et Déboguer le démarre sous CodeLLDB (GDB quand c’est le débogueur C et C++),
Delve ou le débogueur du SDK Dart. Les deux utilisent les arguments, les variables d’environnement, le répertoire
de travail et l’étape avant le lancement de la configuration ; un répertoire de travail vide est le dossier que Déboguer
utilise pour le fichier. Ces configurations ne se compilent et ne s’exécutent que sur cet ordinateur,
pas sur un hôte distant, dans un conteneur ni sur un déploiement, et Exécuter sur un fichier Go
d’un paquet autre que `main` indique que le fichier n’a aucun programme à lancer.

Le formulaire **n’affiche que les champs qu’utilise le type sélectionné**. Une classe main Java
n’a pas de champ Script / cible ; une configuration Python, Node.js, shell, make ou npm
n’a ni Classe principale, ni Module, ni Arguments de la JVM, ni JDK, et une configuration Groovy,
Clojure ou Scala ne garde que Arguments de la JVM et JDK parmi ceux-ci. Un champ masqué
garde sa valeur : changer de type puis revenir ne fait rien perdre. Un fichier Python,
Node.js, shell, Groovy, Clojure ou Scala peut être choisi avec **Parcourir…**
à côté de Script / cible ;
un script à l’intérieur du projet est enregistré relativement à la racine du projet. Une configuration
Clojure sans répertoire de travail s’exécute dans le dossier de son projet. Pour une
configuration npm, **Parcourir…** liste plutôt les scripts du `package.json`.

Une configuration de classe main Java a **Parcourir…** à côté de **Classe principale** : choisissez un
fichier `.java` et son nom de classe pleinement qualifié est rempli, si bien que
`src/main/java/test/App.java` donne test.App. Le nom vient d’une méthode `main`
que déclare le fichier, sinon du paquet et du nom du fichier. Une
configuration encore nommée « Nouvelle configuration », ou nommée d’après la classe qu’elle
lançait auparavant, est renommée d’après la nouvelle classe ; un nom que vous avez tapé est conservé.

Une configuration **Script Node.js** a **Script**, **Options de Node.js** (comme
`--max-old-space-size=4096`), **Node.js**, les arguments du programme et
l’environnement. Laissé vide, **Node.js** est choisi comme le choisit Exécuter (voir
[Scripts Node.js](/docs/javascript-typescript#running)), et un répertoire de travail vide est le
dossier du paquet, le plus proche qui a un `package.json`. Un chemin **Node.js** qui
n’existe pas arrête l’exécution avec un message qui le nomme, et la
configuration s’ouvre pour que vous puissiez le corriger. **Avant le lancement** peut exécuter une commande
d’abord, comme `npm run build`.

Une configuration **Script npm** exécute `<manager> run <name>`, avec ses arguments
après `--`. Le gestionnaire est celui qu’utilise le projet (npm, pnpm, yarn ou bun), comme
dans la fenêtre [Scripts du paquet](/docs/build-tools#npm-and-other-package-managers),
si bien qu’un membre d’un espace de travail pnpm exécute pnpm lui aussi. La commande npm définie dans
Paramètres → Outils de build ne s’applique que lorsqu’elle nomme ce même gestionnaire, ou qu’elle est un
script wrapper. Un script de paquet exécute aussi ses scripts `pre` et `post` : Exécuter
et Déboguer sur une configuration npm vous demandent donc d’abord
d’[approuver le dossier](/docs/trusted-folders), comme le fait la fenêtre Scripts du
paquet ; refuser n’exécute rien.

Une configuration shell a aussi **Interpréteur** et **Options de l’interpréteur**.
Laissés vides, c’est le shebang du script qui décide (voir [Scripts shell](/docs/shell#running)) ;
définis, ils le remplacent, par exemple `/opt/homebrew/bin/bash` avec `-eu`. Des options
seules gardent l’interpréteur du shebang et remplacent ses options.

Une configuration de script ou de module Python les a aussi. **Interpréteur** nomme le
Python de cette configuration (un chemin relatif à la racine du projet, comme
`.venv-311/bin/python`, fonctionne) ; laissé vide, c’est le Python du projet qui l’exécute, choisi
comme décrit dans [Scripts Python](/docs/python#running). Les **Options de l’interpréteur** se placent
entre l’interpréteur et le script, par exemple `-X dev -W error`. Une configuration de module
Python prend le nom du module dans Script / cible, la partie qui suit
`python -m` (par exemple app.main).

Les configurations de script et make n’ont besoin d’**aucun serveur de langage**.
Tous les types sauf Script shell et Cible make peuvent être débogués : Java, Script
et Module Python, Script Node.js, Script npm, Groovy, Kotlin, Clojure, Scala,
C, C++, Go, Rust et Dart. Une configuration Node.js
ou npm est déboguée comme Exécuter la démarre, avec le même Node.js, le même
gestionnaire de paquets, le même dossier et le même environnement (voir
[Déboguer JavaScript et TypeScript](/docs/javascript-typescript#debugging)).
Le débogage d’une configuration Node.js ou npm d’un projet distant n’est pas encore pris en charge.
Déboguer sur tout autre type le signale. Pour une configuration shell, il indique
d’ouvrir son script Bash et de [le déboguer là](/docs/shell#debugging), ou d’utiliser
[Exécuter avec trace](#run-with-trace).

### Le sélecteur de la barre d’outils

La barre d’outils porte une liste déroulante de configurations avec **Exécuter**, **Déboguer** et **Arrêter**
à côté ; votre choix est mémorisé d’un redémarrage à l’autre. La liste se termine par
**Modifier les configurations…**, qui ouvre la fenêtre séparée Configurations d’exécution
avec la configuration que vous aviez sélectionnée déjà choisie. La même fenêtre est
disponible avec **Exécuter : Modifier les configurations d’exécution…** (`run.editConfigs`).

Quand aucune configuration n’est sélectionnée, la liste nomme plutôt la dernière exécution, comme
*HelloApp (dernière exécution)* après un ▶ dans la gouttière, et son bouton **Exécuter** la relance,
comme le fait **Exécuter : Relancer la dernière** (`run.rerun`). Enregistrez-la avec **Exécuter : Enregistrer
la configuration…** pour la garder.

Démarrer un fichier ou une configuration ouvre et active toujours la fenêtre d’outils
**Exécuter**. Si ce processus est déjà actif, Exécuter fait revenir sa console existante
au lieu de cacher la sortie utile derrière un message d’occupation.

Le groupe n’apparaît que dans une fenêtre de projet où vous pourriez lancer quelque chose : un
fichier de build Maven, Gradle, npm, Cargo ou Go *à l’intérieur* du projet, ou un makefile
à sa racine. Tout ce que vous avez déjà enregistré garde le groupe visible
de toute façon, car une configuration n’a besoin que d’une méthode `main`, et un simple dossier
Java peut en contenir une. Les commandes de la palette fonctionnent dans tous les projets dans tous les cas. La
fenêtre Aucun projet n’affiche jamais le groupe, et ses commandes de configuration d’exécution indiquent
d’ouvrir un projet.

Chaque configuration **devient aussi une vraie commande** : elle apparaît dans la palette
sous son nom et peut recevoir son propre raccourci clavier dans Paramètres → Raccourcis clavier, de la
même façon que les [macros](/docs/macros) enregistrées et les
[outils externes](/docs/external-tools).

### Une étape avant le lancement

Une configuration peut nommer une commande à exécuter d’abord, comme un build ou une étape
de génération de code. Un
**code de sortie non nul annule le lancement** : un binaire périmé n’est donc jamais exécuté par accident.
L’étape s’exécute dans le répertoire de travail de la configuration ; pour un script Python
dont le répertoire est vide, elle s’exécute à la racine du projet. L’étape d’une configuration Java
s’exécute toujours à la racine de son projet, quel que soit le répertoire de travail, car c’est
généralement un build.

L’étape peut nommer un outil de build au lieu d’un programme : `maven:compile` ou
`gradle:compileJava` exécute cet objectif ou cette tâche par le Maven ou le
Gradle propre au projet (son wrapper une fois approuvé, la commande personnalisée, sinon l’outil de votre
`PATH`), résolu au moment de l’exécution, si bien que la configuration enregistrée ne fige pas une
commande qui se périme quand votre Maven change de place. Un projet généré par
[Nouveau projet Maven](/docs/maven#new-maven-project) enregistre `maven:compile`
et laisse le répertoire de travail vide, ce qui désigne la racine du projet. Une configuration
Java enregistrée compile et s’exécute dans le module auquel appartient le nom de projet (l’`artifactId`
du pom) ou le fichier source de sa classe principale, quel que soit le fichier
actif au moment où vous l’exécutez.
Une configuration Java qui a sa propre étape exécute cette étape à la place de la
compilation automatique avant un lancement.

### Exécuter dans un onglet Terminal

L’option **Console** d’une configuration, **Exécuter dans un onglet Terminal**, exécute son
programme dans la fenêtre d’outils [Terminal](/docs/terminal#run-and-debug-programs-in-a-terminal)
au lieu de la console Exécuter. Utilisez-la pour les programmes qui dessinent à
l’écran, lisent des touches isolées ou demandent un mot de passe, et qui ont besoin d’un vrai terminal.
Elle fonctionne pour tous les types, sur cet ordinateur, sur l’hôte du projet, et dans son
conteneur ou sa distribution WSL.

- **L’étape avant le lancement** s’exécute toujours d’abord dans la console Exécuter.
- **L’onglet** est nommé d’après la configuration. Quand le programme se termine, il
  reste, avec le code de sortie du programme dans le coin, et la barre d’état donne
  aussi le code de sortie. Fermer l’onglet pendant que le programme tourne demande d’abord confirmation.
- **Les outils propres à la console Exécuter ne s’appliquent pas.** Les liens de trace de pile, la puce
  d’environnement d’exécution, Terminer l’entrée et Arrêter appartiennent à la console. Relancer répète la dernière exécution
  qui a utilisé la console : après une exécution dans le terminal, il est donc indisponible jusqu’à la
  prochaine exécution dans la console.

### Les partager avec votre équipe

| Action | Commande |
| --- | --- |
| Les écrire dans le projet | `run.exportConfigs` |
| Y réintégrer celles du projet | `run.importConfigs` |

**Exporter les configurations vers le projet** les écrit dans
`.editora/run-configurations.json` à l’intérieur du projet, où elles peuvent être
commitées avec les [paramètres commités](/docs/workspace) du projet.
**Importer** les réintègre **par nom** : importer deux fois ne crée donc pas de doublon, et
la modification d’un collègue met à jour une configuration au lieu de la dédoubler.

#### Ce que contient le fichier

Exporter écrit toutes les configurations de la fenêtre, ainsi que les
[déploiements](/docs/deployments#sharing-them) du projet, en remplaçant le fichier. C’est du
JSON simple, un objet par configuration :

```json
{
  "configurations": [
    {
      "name": "App",
      "type": "java",
      "mainClass": "com.example.App",
      "args": "--port 8080",
      "vmArgs": "-Xmx512m",
      "env": "LOG_LEVEL=debug",
      "beforeLaunch": "maven:compile"
    },
    {
      "name": "serve.py",
      "type": "python",
      "target": "scripts/serve.py",
      "workingDir": ""
    }
  ]
}
```

`type` vaut `java`, `python`, `python-module`, `shell`, `make`, `npm`, `node`,
`groovy`, `kotlin`, `scala`, `clojure`, `c`, `cpp`, `go`, `rust` ou `dart`. Un champ omis est vide, et un
champ vide désigne la valeur par défaut décrite plus haut. Les chemins relatifs dans `target` et
`workingDir` sont relatifs à la racine du projet.

Avant de le commiter :

- **Les chemins de la machine voyagent aussi.** Un JDK (`jdkHome`), un chemin d’interpréteur ou de Node.js
  (`interpreter`), ou le fichier de clé d’un déploiement est écrit tel que vous l’avez défini :
  un chemin qui n’existe que sur votre ordinateur échoue donc sur celui d’un collègue. Laissez
  ces champs vides pour utiliser la valeur par défaut de chaque machine. Un interpréteur Python peut aussi être
  un chemin relatif à la racine du projet, comme `.venv/bin/python`.
- **Les valeurs d’environnement sont écrites telles que tapées.** Ne mettez pas de secrets dans une
  configuration que vous partagez.
- **Un fichier illisible compte comme vide.** Une modification à la main qui casse le
  JSON fait dire à Importer qu’il n’y a aucune configuration partagée, au lieu de
  nommer l’erreur. Les clés inconnues sont ignorées.

### Les créer et les modifier

La fenêtre **Configurations d’exécution** (`run.editConfigs`, ou **Modifier les
configurations…** dans la liste déroulante de la barre d’outils) est un éditeur maître-détail de la
liste, et
**Exécuter : Enregistrer la configuration…** en crée une depuis la palette ;
**Exécuter : Configuration d’exécution…** en exécute une et **Exécuter : Supprimer la configuration…**
en supprime une.

![La fenêtre Configurations d’exécution avec une entrée hello.py dans la liste et son formulaire : Nom, Type (Script Python), Script, Interpréteur, Options de l’interpréteur, Arguments du programme, Répertoire de travail, Environnement, Avant le lancement, Console et Exécuter sur](/screenshots/docs/run-configurations.png "Ajouter part du fichier ouvert : ici une configuration de script Python, préremplie à partir de hello.py.")

**Ajouter** (`run.addConfig`) part du fichier que vous regardez plutôt que d’une
entrée vide. Pour un script Python, Node.js ou shell actif, il ajoute une configuration
de ce type pour le script, nommée d’après le fichier ; un fichier C, C++, Go ou Rust reçoit
lui aussi une configuration de son type. Avec un makefile au premier plan, Ajouter crée une configuration **Cible
make**, et avec un `package.json` une configuration **Script npm**, chacune réglée
pour s’exécuter dans le dossier de ce fichier. Un fichier Python, shell, Node.js, Groovy, Kotlin, Scala ou
Clojure qui n’est pas encore enregistré reçoit lui aussi une configuration de son type, et un
fichier qu’aucun type ne lance (une note, un fichier C#) en reçoit une Java. La liste **Type** affiche
chaque type avec l’icône que portent ses fichiers dans les onglets et l’arborescence Projet. Pour un fichier Java, elle
préremplit la classe principale à partir du fichier Java actif (ou de celle que votre build Gradle
déclare comme `mainClass`, `mainClass.set(…)`, ou l’ancien `mainClassName`), nomme
la configuration d’après cette classe, et place le curseur dans le champ qui
a encore besoin de vous. Ajouter deux fois à partir du même fichier donne « App » et « App (2) » plutôt
que deux entrées qui partagent un nom.

**Exécuter : Enregistrer la configuration…** enregistre la classe principale du fichier Java actif, ou le
script Python, Node.js ou shell actif, avec les arguments du programme du fichier. Pour
un script, Ajouter et Enregistrer écrivent dans **Répertoire de
travail** le dossier où le ▶ de sa gouttière l’exécute, pour que la configuration s’exécute exactement comme le fait ▶. Il reste vide quand
ce dossier est la racine du projet, et pour un script Node.js, qui s’exécute depuis son
dossier de paquet.

Exécuter une configuration **incomplète** ouvre son formulaire sur le champ qu’il vous faut
remplir, plutôt que de nommer le problème et de vous laisser le trouver. Les arguments de la JVM
et les variables d’environnement s’appliquent à la fois à Exécuter et à Déboguer. Avant l’exécution d’une configuration
de script, Editora enregistre ce script s’il a des modifications non enregistrées dans un
onglet.

Une configuration enregistrée ne dépend pas de l’onglet au premier plan : n’importe quel fichier Java ouvert
du projet fait l’affaire, et elle ne signale une erreur que lorsqu’il n’y en a aucun.

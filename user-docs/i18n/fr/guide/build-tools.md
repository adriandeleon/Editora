---
title: Outils de build
description: "Maven, npm, Cargo, Go, Gradle, sbt, Mill, Scala CLI, le Clojure CLI, Leiningen et Babashka ont chacun une fenêtre de tâches à la manière d’IntelliJ, qui diffuse sa sortie dans une console Sortie partagée."
source: 3e07b8f857c6
---

Chaque outil de build détecté a sa propre **fenêtre d’outils de tâches** (son bouton de barre latérale apparaît
quand le fichier marqueur de l’outil est présent, ancré à droite par défaut) : une
arborescence navigable des objectifs, scripts ou cibles de l’outil, avec une mini barre d’outils
(Exécuter / Recharger / Arrêter / Exécuter personnalisé…).
Un double-clic ou Enter lance une tâche, et la sortie s’affiche au fil de l’eau dans la fenêtre partagée **Sortie**,
qui a **un onglet par outil** (créé à la première exécution et
sélectionné pendant qu’elle tourne), si bien que deux builds lancés en même temps restent dans des onglets séparés
au lieu de s’entremêler. Un menu d’actions avec recherche est aussi disponible depuis la
palette (`<tool>.showActions`, par exemple *Maven : Afficher les actions*). `tool.<tool>` ouvre
la fenêtre de tâches ; `tool.buildOutput` ouvre la console Sortie. C’est **activé par
défaut**, et chaque outil reste inactif tant que son fichier marqueur n’est pas trouvé.

La console contient plus que la sortie des builds. À côté d’un onglet par outil de build, elle
porte un onglet **CI** pour un [journal GitHub Actions en échec](/docs/github), et un onglet
**Git** et un onglet **GitHub** qui contiennent la transcription des commandes `git` / `gh`
qu’Editora a lancées pour vous, chacune avec sa sortie, son code de sortie et sa durée.

Pendant qu’un build tourne, un indicateur d’activité tourne à côté de son état et dans le titre de son onglet,
si bien qu’un build dans un onglet que vous ne regardez pas montre quand même qu’il tourne ; un onglet **Git**
tourne pendant qu’un clonage s’affiche. Dans **Résultats des tests**, l’indicateur couvre aussi
l’étape de compilation avant que le premier test ne rende son résultat.

| Outil | Marqueur | Actions |
| --- | --- | --- |
| Maven | `pom.xml` | Phases du cycle de vie, profils (trois états : désactivé, `-P`, `-P!id`, avec la condition qui active chacun), les objectifs liés de chaque plugin et la liste complète de ses objectifs, une bascule *Réacteur* dans un module, une section *Projets* quand les fichiers de build se trouvent sous la racine, et *Exécuter personnalisé…* |
| npm (la fenêtre **Scripts du paquet**) | `package.json` | Une entrée par nom de `scripts`, plus `install` / `ci` |
| Cargo | `Cargo.toml` | Sous-commandes standard, cibles `[[bin]]` / `[[example]]`, et une bascule `--release` |
| Go | `go.mod` / `go.work` | Sous-commandes standard sur l’ensemble du module |
| Gradle | `build.gradle[.kts]` | Tâches courantes, plus *Charger toutes les tâches…* |
| sbt | `build.sbt` | Tâches courantes (`compile`, `test`, `run`, `clean`, `package`, …), plus *Charger toutes les tâches…* : les `compile`, `test` et `run` de chaque sous-projet |
| Mill | `build.mill` (ou un `build.sc` de Mill 0.x) | `__.compile`, `__.test`, `clean` et `resolve _`, plus *Charger toutes les tâches…* : les `compile` et `run` de chaque module, et chaque module de test |
| Scala CLI | `project.scala` | `compile`, `run`, `test`, `package`, `fmt` et `clean` sur le dossier du projet |
| Clojure CLI | `deps.edn` | Les alias qui exécutent quelque chose (`-M:test`, `-X:build`, `-T:build`), plus la préparation (`-P`), `deps tree`, `deps list` et le classpath |
| Leiningen | `project.clj` | `run`, `test`, `check`, `compile`, `jar`, `uberjar`, `install`, `deps`, `clean` |
| Babashka | `bb.edn` | Chaque tâche de `:tasks` (`bb run <task>`), plus `bb tasks` |

Maven, Gradle et Mill préfèrent le lanceur propre au projet, `./mvnw` / `./gradlew` /
`./mill`, et se rabattent sur `mvn` / `gradle` / `mill` de votre `PATH`. sbt
exécute `sbt` et Scala CLI `scala-cli` depuis votre `PATH` ; sbt exécute chaque tâche comme une seule
commande par lot (`sbt compile`), ce qui avec sbt 2 démarre le serveur de sbt en
arrière-plan et le garde pour la tâche suivante. *Charger toutes les tâches…* lance l’outil une fois
pour lister le build (`sbt projects`, `mill resolve __.compile`), ce qui prend un
moment la première fois. Un projet `package.json` utilise son propre gestionnaire de paquets
(npm, pnpm, yarn ou bun) ; voir
[npm et les autres gestionnaires de paquets](#npm-and-other-package-managers).

Un build exécute du code fourni par le dépôt, avec vos privilèges, au-delà de la
tâche que vous choisissez : un `./mvnw`, `./gradlew` ou `./mill` livré avec le dépôt, les plugins du pom
et les fichiers sous `.mvn/`, chaque script de build Gradle, le `build.sbt` et le
`project/` de sbt et le `build.mill` de Mill (du Scala que le build compile et exécute),
le `project.clj` de Leiningen et ses plugins, le `:init` et le
`:depends` d’une tâche Babashka, les options JVM qu’ajoute un alias de `deps.edn` (comme un `-javaagent`),
les scripts `build.rs` et les macros procédurales de Cargo, les macros et les plugins de compilateur
qu’exécute une compilation Scala CLI, et les scripts `pre` et `post` de npm, les hooks
d’installation et un yarn que le dépôt livre via le `yarnPath` de `.yarnrc.yml`. Ainsi,
le **premier build, de quelque type que ce soit**, dans un dossier que vous n’avez pas approuvé demande une fois,
qu’il doive exécuter le lanceur du dépôt ou votre propre `mvn`, `sbt`,
`mill`, `lein`, `cargo` ou `npm`. La boîte de dialogue **Confiance de l’espace de travail** liste ce qu’elle
a trouvé : le script de lancement, les coordonnées des plugins du pom (les huit premiers, puis
« et *n* autres »), les fichiers `.mvn/`, les scripts de build Gradle, les fichiers de build sbt et Mill
avec un méta-build `mill-build/`, les fichiers d’options du lanceur
(`.jvmopts`, `.sbtopts`, `.mill-jvm-opts`, `.lein-classpath`), les paramètres de Cargo et du
gestionnaire de paquets (`.cargo/config.toml`, `rust-toolchain.toml`,
`.npmrc`, `.yarnrc.yml`, `.pnpmfile.cjs`), et un
`.editora/settings.json` de projet qui remplace la commande de build, avec la commande qu’il
définit. La confiance est mémorisée
pour le dossier qui livre le wrapper, sinon pour le projet ouvert, et pour les
dossiers qu’il contient ; un module ne couvre jamais en silence un script situé un niveau au-dessus. L’en-tête
de la fenêtre de tâches affiche **Approuvé** ou **Pas encore approuvé** avec un
bouton **Révoquer**. La même question précède *Charger toutes les tâches…*, Résultats des tests,
le build avant Exécuter et Déboguer, Exécuter et Déboguer sur un fichier d’un projet Leiningen,
`deps.edn`, `bb.edn` ou Scala CLI ou d’un build sbt ou Mill, une
[configuration d’exécution](/docs/run-debug#what-a-configuration-can-launch) npm, et
le repli de Maven pour le classpath. Refuser annule l’exécution ; rien de plus discret ne s’exécute
à la place. Consultez ou révoquez la confiance sous
[Dossiers approuvés](/docs/trusted-folders). Seuls les builds Go ne font pas
l’objet de cette question : `go build` n’exécute jamais le code d’un module, et `go run` et `go test`
l’exécutent parce que c’est la tâche que vous avez choisie.

Choisissez le JDK utilisé pour Maven sous **Paramètres → Outils de build → JDK par défaut**.
Le sélecteur trouve les JDK installés aux emplacements standard de la plateforme et via SDKMAN, asdf, mise, Jabba et les installations gérées par JetBrains ;
**Valeur système (JAVA_HOME / PATH)** continue d’utiliser `JAVA_HOME` / `PATH`. Ce choix fournit à la fois
`JAVA_HOME` et l’exécutable `java` correspondant aux tâches Maven, à la résolution du classpath
Maven, à l’exécution et au débogage Java, et aux commandes avant le lancement, et le même JDK
exécute sbt, Mill, Scala CLI et l’exécution et le débogage de Scala, le Maven de
l’assistant [Nouveau projet Maven](/docs/maven#new-maven-project), et le
[serveur Maven `pom.xml`](/docs/xml#pomxml-and-the-maven-server).
Un fichier Java sans outil de build (un fichier isolé, ou un dossier de projet sans
`pom.xml` ni build Gradle) s’exécute et se débogue aussi avec lui, et c’est le JDK par défaut
du [serveur de langage Java](/docs/java#language-server) : le
JDK pour lequel il compile ces fichiers, dont il affiche les sources, et avec lequel il exécute les imports
Gradle. Avec **Valeur système (JAVA_HOME / PATH)**, ils utilisent le `java` de votre `PATH`. Un
JDK par défaut modifié atteint aussitôt un serveur de langage en cours d’exécution, sans redémarrage.
Une configuration d’exécution enregistrée peut le remplacer pour un projet ou un lancement. Avec
**Valeur système (JAVA_HOME / PATH)** et sans `JAVA_HOME`, le programme que lance une exécution Maven utilise le
`java` de votre `PATH`, qui n’est pas forcément la version avec laquelle Maven a compilé.
La commande avant le lancement d’une configuration d’exécution Java s’exécute à la racine du projet,
quel que soit le répertoire de travail de la configuration, si bien qu’une étape `mvn compile` ou
`gradle classes` trouve le fichier de build.

## Le JDK, Maven, Gradle, sbt et GraalVM du projet

Un projet peut nommer ses propres JDK, Maven, Gradle, sbt et GraalVM, pour que tous ceux qui
l’ouvrent construisent avec les mêmes versions. Editora les lit, dans cet ordre pour
chaque outil :

1. **Les paramètres de projet d’Editora** (`toolchain` dans `.editora/settings.json`),
   appliqués uniquement dans un [dossier approuvé](/docs/trusted-folders).
2. **Les fichiers du projet**, comme [jkit](https://jkit-project.dev/) les
   lit : `jkit.toml` (ou `.jkit.toml`), ou sinon `.sdkmanrc`, `.tool-versions`
   (asdf, mise) et `.java-version` ensemble. Quand jkit est installé, Editora
   interroge jkit lui-même (`jkit status`), pour que l’éditeur, vos shells et la CI soient d’accord ;
   sans jkit, Editora lit le `.sdkmanrc`.
3. Votre propre choix dans les Paramètres (le **JDK par défaut** ci-dessus), sinon `PATH`.

Le JDK trouvé ainsi exécute l’exécution et le débogage Java, les builds Maven et Gradle et le
serveur de langage Java ; le Maven, le Gradle ou le sbt exécute les builds de ce projet quand il
n’a pas de wrapper. Les versions sont cherchées parmi ce que jkit et SDKMAN ont installé
et tous les autres JDK de la machine. Quand le projet en nomme un qui n’est pas
installé, la ligne d’état le signale une fois ; **Chaîne Java : Installer les outils
du projet** (`toolchain.installProjectTools`) l’installe avec `jkit sync`.

**Chaîne Java : Choisir le JDK du projet…** (et Maven, Gradle, sbt, GraalVM) choisit une
installation et demande où garder ce choix : `jkit.toml` (écrit par `jkit pin`,
lu par jkit partout), `.sdkmanrc`, ou les paramètres de projet d’Editora. Un nouveau
`jkit.toml` prend le relais, pour jkit, du `.sdkmanrc`, du `.tool-versions` et du
`.java-version` du dossier : les versions qu’ils fixaient y sont donc d’abord copiées.
Choisir **Le mien (Paramètres), pas celui du projet** retire le choix du projet des trois.

### jkit

[jkit](https://jkit-project.dev/) installe et change les JDK, Maven, Gradle et
sbt. Editora le pilote par sa sortie `--json` : chaque commande jkit se trouve dans la
palette de commandes sous **Chaîne Java**, et dans **Outils ▸ Chaîne Java**.
Elles sont actives dans la fenêtre Aucun projet et dans un projet où Maven, Gradle,
sbt, Mill, Scala CLI ou un build Clojure a été trouvé ; dans tout autre projet, elles
sont grisées.

| Commande | jkit |
| --- | --- |
| Installer un JDK / GraalVM / Maven / Gradle / sbt avec jkit… | `jkit search`, `jkit install` |
| Synchroniser le projet avec jkit | `jkit sync` (d’abord un essai à blanc ; les builds que jkit ne peut pas vérifier seulement si vous le dites) |
| Afficher l’état de jkit | `jkit status` : la version fixée de chaque outil, ce qu’il choisit, et les conseils de jkit |
| Mettre à jour les installations de jkit | `jkit upgrade` (la build la plus récente de chaque version installée) |
| Afficher les installations de jkit… / Choisir la version par défaut de jkit… / Supprimer une installation jkit… | `jkit list`, `jkit use --global`, `jkit remove` |
| Supprimer les anciennes builds de jkit… | `jkit prune` |
| Paramètres de jkit… / Choisir le fournisseur de JDK ou de GraalVM par défaut de jkit… / Activer ou désactiver le changement de jkit au cd | `jkit config` |
| Vérifier l’installation de jkit (et le réseau) | `jkit doctor` |
| Ajouter jkit à mon shell… | `jkit hook --install` |
| Mettre à jour jkit | `jkit self-update` |

**Paramètres → Outils de build → jkit** définit le programme jkit (vide, il cherche `jkit` dans le
`PATH`), indique s’il a été trouvé, et propose des liens vers **Paramètres de jkit…** et
**Vérifier l’installation**. Les propres paramètres de jkit (les fournisseurs par défaut, le changement au `cd`)
se trouvent dans le `~/.jkit/config.toml` de jkit ; une valeur définie par une variable d’environnement
y l’emporte et est affichée sans pouvoir être modifiée. La section Outils de build de
[Doctor](/docs/doctor) a une ligne jkit avec le premier problème que trouve `jkit doctor`.
Editora a besoin de jkit 0.4.0 ou plus récent pour ses paramètres et **Mettre à jour jkit** ; un jkit plus ancien
le signale.

Dans un [projet distant](/docs/remote#allowing-a-host-to-run-commands), les builds et les exécutions de tests Maven,
Gradle, npm, Cargo et Go démarrent sur l’hôte, par la même
connexion SSH, avec la sortie et Arrêter comme pour un build local (la console Sortie
n’accepte aucune saisie : un build n’est pas interactif). Les wrappers sont cherchés sur
l’hôte, et Java est celui de l’hôte (ou le **Dossier du JDK** défini pour cet hôte dans
Paramètres → Distant), jamais le JDK par défaut local. Une commande **Maven** peut aussi y être définie
par hôte, à côté du dossier du JDK, pour un hôte dont le `PATH` trouve le
mauvais `mvn`, ou aucun.

Un projet dont les outils [s’exécutent dans un conteneur](/docs/remote#tools-in-a-container)
ou, sous Windows, [dans une distribution WSL](/docs/remote#tools-in-wsl-windows) y exécute
ses builds et ses exécutions de tests de la même façon, avec les wrappers, Java et
l’environnement trouvés à l’intérieur. Le wrapper exécuté là est le `./mvnw` ou
`./gradlew` POSIX, même quand Editora lui-même tourne sous Windows.

La découverte analyse directement le fichier marqueur, sans appel au shell ni nouvelle
dépendance : elle est donc instantanée et fonctionne hors ligne. Activez ou désactivez chaque outil sous **Paramètres → Outils
de build**.

La carte de chaque outil y a un champ **Commande personnalisée** avec **Parcourir…** et une
ligne **Détecté** pour le programme qu’utilise une exécution quand le projet n’a pas de wrapper :
la commande personnalisée, sinon la commande propre de l’outil. Par exemple *mvn : trouvé
(/usr/bin/mvn)* ou *gradle : introuvable*. Une commande personnalisée mal orthographiée est quand même enregistrée ;
la ligne montre qu’elle est introuvable. En dessous, **Projet** indique si le
projet du fichier actif utilise l’outil et, pour Maven et Gradle, quel programme un
build de ce projet exécute réellement : *./mvnw (approuvé)*, *./mvnw (pas encore approuvé)*, *mvn
sur le PATH*, ou la commande personnalisée. La section Outils de build de [Doctor](/docs/doctor)
dit la même chose. La ligne de commande est grisée tant que cet outil est désactivé.

La même page a **Compiler avant Exécuter et Déboguer** (activé) : dans un projet Maven ou Gradle,
Exécuter, **Débogage : Déboguer la classe principale…** et Déboguer sur une configuration d’exécution
compilent d’abord avec l’outil de build (`compile` ou `compileJava`, ou la variante de test pour
une classe sous `src/test`), comme décrit sous
[Exécuter la classe principale d’un projet](/docs/run-debug#running-a-projects-main-class).
Une configuration d’exécution qui a sa propre étape avant le lancement exécute cette étape à la place.
Désactivez-le et Exécuter lance ce que contient `target/classes`, tandis que Déboguer compile
avec le serveur de langage Java.

Déboguer un fichier (**Débogage : Démarrer / Continuer** dans un fichier Java, ou le
Déboguer ▶ de la gouttière) compile toujours avec le serveur de langage Java, et s’arrête sur les erreurs
de compilation. Dans un
projet Gradle, le serveur de langage écrit ses classes dans `bin/` dans le dossier du
projet : ajoutez donc `bin/` à votre `.gitignore`. Les démons Gradle qu’il démarre pour
ses imports s’arrêtent après 10 minutes d’inactivité.

## Clojure

Un `deps.edn` reçoit une fenêtre de tâches **Clojure CLI**. Un alias avec `:main-opts` est
listé sous la forme `-M:<alias>`, un alias avec `:exec-fn` sous la forme `-X:<alias>`, et un alias avec seulement
`:ns-default` comme l’outil `-T:<alias>` ; un alias qui ne fait qu’ajouter des dépendances ou
des chemins n’exécute rien par lui-même et n’est pas listé. Viennent ensuite les commandes propres du CLI :
télécharger les dépendances (`clojure -P`), afficher l’arbre et la liste des dépendances,
et afficher le classpath.

Un `project.clj` reçoit une fenêtre **Leiningen** avec les tâches `lein` courantes. Un
`project.clj` est du code Clojure : ses alias et les tâches de ses plugins ne sont donc pas
lus ; exécutez-les avec *Exécuter personnalisé…*.

Un `bb.edn` reçoit une fenêtre **Babashka** avec une entrée par tâche de son `:tasks`,
dans l’ordre du fichier, exécutée sous la forme `bb run <task>`. Les tâches privées (un nom qui commence par `-`)
sont laissées de côté, comme `bb tasks` les laisse de côté.

Les trois outils exécutent `clojure`, `lein` et `bb` depuis votre `PATH`, ou la commande
personnalisée de leur carte dans les Paramètres. Leurs tâches de test s’affichent dans la console Sortie ;
la fenêtre Résultats des tests ne lit pas la sortie des lanceurs de tests Clojure. L’exécution et
le débogage d’un seul fichier Clojure sont décrits dans
[Fichiers Clojure](/docs/clojure#running).

## npm et les autres gestionnaires de paquets

Les scripts de `package.json` se trouvent dans la fenêtre d’outils **Scripts du paquet**
(`tool.npm`). Chaque ligne affiche le nom d’un script ; survolez-la pour voir la commande qu’il
exécute. Lancez-en un par double-clic ou avec Enter. Les scripts s’exécutent sous la forme
`<manager> run <name>`, où le gestionnaire est celui qu’utilise le projet :

1. le champ `packageManager` de `package.json` (par exemple `"pnpm@9.12.0"`) ;
2. sinon le fichier de verrouillage : `pnpm-lock.yaml` → pnpm, `yarn.lock` → yarn, un fichier de verrouillage
   `bun` → bun ;
3. sinon npm.

Dans un **espace de travail** (un monorepo), un paquet membre n’a pas de fichier de verrouillage à lui :
Editora remonte donc jusqu’à la racine de l’espace de travail qui a le champ `packageManager`,
le fichier de verrouillage ou un `pnpm-workspace.yaml`, et s’arrête à la racine du projet. Un membre
d’un espace de travail pnpm exécute donc pnpm, pas npm, et ne se voit jamais proposer
`npm install`. `install` depuis un membre s’exécute dans le dossier du membre ; pnpm, yarn
et npm 7 ou plus récent trouvent eux-mêmes la racine de l’espace de travail. Les configurations d’exécution
de type npm utilisent le même gestionnaire.

Ses commandes sont **Scripts du paquet : Afficher les actions** (`npm.showActions`),
**Scripts du paquet : Exécuter une tâche personnalisée…** (`npm.runCustom`), **Scripts du paquet :
Arrêter** (`npm.stop`), **Scripts du paquet : Répéter la dernière exécution** (`npm.rerunLast`) et
**Scripts du paquet : Actualiser le package.json** (`npm.refresh`). **Affichage : Activer/désactiver
Scripts du paquet** (`view.toggleNpmSupport`) active ou désactive la fenêtre, son menu d’actions
et son onglet Sortie.

La carte **Node.js** de **Paramètres → Outils de build**, juste
au-dessus de la carte npm, a le champ **Node.js** : le Node.js pour Exécuter, les scripts npm,
Déboguer, les serveurs de langage et les scripts HTTP. Laissé vide, Editora utilise le `node`
de votre `PATH`. Le `.nvmrc` ou le `.node-version` d’un projet l’emporte sur le champ
quand nvm a cette version (voir
[Quel Node.js s’exécute](/docs/javascript-typescript#running)). La carte peut être modifiée
même quand le débogage JavaScript est désactivé.

La carte npm de la même page nomme le gestionnaire
qu’utilise le projet actif et pourquoi, par exemple *pnpm (pnpm-lock.yaml)*. Sa
**Commande personnalisée** ne s’applique que lorsqu’elle nomme ce même gestionnaire, ou qu’elle est un
script wrapper à vous ; une commande personnalisée `npm` ne fait pas exécuter npm à un projet pnpm ou yarn.

La fenêtre affiche toujours le `package.json` propre au projet : ouvrir un fichier dans
`node_modules` ne la fait pas passer aux scripts de cette dépendance.

![package.json ouvert à côté de la fenêtre d’outils Scripts du paquet : la racine du build npm, un champ de filtre, la section Scripts avec start, build, test et lint, et une section Courant avec install et ci](/screenshots/docs/package-scripts.png "Scripts du paquet liste les scripts du package.json du projet, plus install et ci ; un double-clic en lance un.")

**Quand quelque chose manque,** la console Sortie indique comment y remédier au lieu
d’afficher une erreur venue de Java :

- un npm manquant : elle indique d’installer Node.js (npm est fourni avec) ;
- un pnpm ou un yarn manquant : elle indique quel fichier l’a demandé, et de lancer
  `corepack enable` (corepack est fourni avec Node.js) ou de l’installer ;
- un bun manquant : elle indique de l’installer depuis bun.sh ;
- un script qui échoue alors que le paquet n’a pas de `node_modules` : elle propose de lancer
  d’abord `<manager> install` ;
- un `package.json` illisible : elle indique où se trouve l’erreur.

Les exécutions s’affichent dans l’onglet **Scripts du paquet** de la fenêtre Sortie, qui montre
les couleurs qu’imprime le script et le Node.js sous lequel il tourne, comme
**Node.js 24.18.1**. L’onglet, et la console Exécuter d’une configuration de script npm,
commencent par la ligne de commande exécutée, et la barre d’état nomme
le gestionnaire qui a tourné, par exemple *pnpm s’est terminé avec succès*.

Les scripts utilisent le même Node.js qu’[Exécuter](/docs/javascript-typescript#running) : le
dossier de ce Node.js passe en premier dans le `PATH` du script, et c’est le npm à côté qui s’exécute.
Le `node` qu’appellent les propres commandes d’un script est donc lui aussi ce même Node.js. Arrêter
envoie d’abord Ctrl+C (SIGINT), pour que le script et ses processus enfants puissent faire
le ménage.

## Pour aller plus loin avec les builds

- [Maven](/docs/maven) : la fenêtre d’outils Maven : ce que lit l’arborescence, les profils, les modules, tous les objectifs des plugins, le menu Build et la console Sortie, les nouveaux projets Maven et la mise à jour des versions.
- [Lanceur de tests](/docs/test-runner) : lancer et déboguer des tests depuis la gouttière ou la fenêtre Résultats des tests, avec des résultats en direct, la relance des échecs, et Java, Python, JavaScript, Go, Rust et d’autres frameworks.

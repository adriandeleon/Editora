---
title: Clojure
description: "clojure-lsp, l’exécution des fichiers Clojure avec la CLI Clojure, Leiningen ou Babashka, et le débogage de Clojure."
source: bbd802d6db58
---

Clojure tire son intelligence du code de `clojure-lsp`, exécute les fichiers avec la CLI Clojure, Leiningen ou Babashka, et se débogue sur le débogueur Java.

![src/shelf/core.clj dans l’éditeur avec un marqueur d’exécution sur la forme ns, et la fenêtre d’outils Structure listant l’espace de noms shelf.core, items, checkout et parse-quantity avec leurs vecteurs d’arguments](/screenshots/docs/lang-clojure.png "Un espace de noms Clojure et son plan dans la fenêtre d’outils Structure.")

## Serveur de langage

Le serveur Clojure est clojure-lsp. Editora utilise le `clojure-lsp` de votre `PATH`,
ou installe sa propre copie depuis la carte Paramètres → LSP du serveur, le bandeau d’un
fichier Clojure, ou **Installer : Serveur de langage…**. L’installation est le build natif
pour votre plateforme (Linux et macOS sur x64 et arm64, Windows sur x64), figé sur
une version et vérifié par rapport à son SHA-256.

Il sert les fichiers `.clj`, `.cljs`, `.cljc` et `.edn` avec les diagnostics de clj-kondo,
l’autocomplétion, le survol, l’accès à la définition, les références, le renommage, les actions de code, le
plan et le formatage. Pour résoudre les dépendances du projet, il demande le classpath à
l’outil propre au projet (`clojure -Spath`, `lein classpath`,
`bb print-deps` ou `npx shadow-cljs classpath`), qu’il trouve dans le même
`PATH` qu’Editora donne à chaque serveur de langage. Sans cet outil, il fonctionne quand même sur
les fichiers propres au projet. Dans un dossier que vous n’avez pas approuvé, un `project.clj`,
`build.boot`, `shadow-cljs.edn` ou `.lsp/config.edn` fait attendre le serveur jusqu’à ce que vous l’approuviez
(voir [Serveurs qui chargent le build d’un projet](/docs/lsp#servers-that-load-a-projects-build)).

Un serveur tourne par racine de projet : le dossier qui contient un `deps.edn`, `project.clj`,
`bb.edn`, `shadow-cljs.edn` ou `build.boot`, sinon le dépôt. N’importe lequel de ces
fichiers à la racine d’un projet fait aussi que [Doctor](/docs/doctor)
attend le serveur Clojure.

## Exécution

<a id="running-clojure-files"></a>Un fichier Clojure s’exécute avec l’un de trois outils, choisi d’après le fichier et son
projet, le dossier le plus proche au-dessus de lui qui contient un `deps.edn`, `project.clj` ou
`bb.edn` :

| Le fichier | S’exécute comme |
| --- | --- |
| un espace de noms avec `-main` dans un projet `deps.edn` | `clojure -M -m my-app.core`, dans le dossier du projet |
| un espace de noms avec `-main` dans un projet `project.clj` | `lein run -m my-app.core`, dans le dossier du projet |
| un espace de noms avec `-main` hors de tout projet | `clojure -M -m hello`, avec le dossier du fichier dans le classpath |
| tout autre fichier `.clj` ou `.cljc` | un script : `clojure -M <file>` (ou `lein run -m clojure.main <file>`) |
| un fichier `.bb`, un script `#!/usr/bin/env bb`, ou tout fichier d’un projet qui n’a qu’un `bb.edn` | `bb <file>` |

Un espace de noms ne s’exécute via `-m` que si son nom correspond à son chemin, comme
`my-app.core` dans `src/my_app/core.clj`, pour que l’outil puisse le trouver dans le
classpath. Un espace de noms hors de `src` y est ajouté pour l’exécution. Un projet qui a
à la fois un `deps.edn` et un `project.clj` s’exécute avec la CLI Clojure.

Une exécution dans un dossier de projet charge le fichier propre au projet, qui peut exécuter du code
à lui : Leiningen évalue `project.clj` et ses plugins, un alias de `deps.edn`
peut ajouter des options JVM comme un `-javaagent`, et Babashka lit `bb.edn`. Donc
Exécuter et Déboguer sur un fichier d’un tel projet vous demandent d’abord
d’[approuver le dossier](/docs/trusted-folders), comme le fait la
[fenêtre des tâches](/docs/build-tools#clojure) de l’outil ; refuser n’exécute rien, et
Réexécuter redemande si vous avez révoqué l’approbation entre-temps. Un fichier hors de tout projet s’exécute
sans rien demander.

La CLI Clojure et Leiningen tournent sur le JDK choisi dans les Paramètres pour les builds et
les exécutions. Depuis Clojure 1.10.1, la CLI écrit la trace de pile d’une exception non interceptée
dans un fichier temporaire et n’affiche qu’un résumé ; Exécuter définit
`clojure.main.report=stderr`, donc tout le rapport est dans la console Exécuter et ses
cadres sont des liens.

Editora trouve `clojure`, `lein` et `bb` dans votre `PATH`. Quand celui dont un fichier
a besoin manque, Exécuter le dit au lieu de démarrer quoi que ce soit. Sous Windows, la
CLI Clojure s’utilise de préférence sous WSL ; voir
[Exécuter dans un conteneur ou WSL](/docs/run-debug#running-in-a-container-or-wsl).

La commande `clojure` du paquet `clojure` de Debian et d’Ubuntu (et de
Fedora) n’est pas la CLI Clojure : elle ne fait que démarrer `clojure.main`, sans `-M`,
sans bibliothèques `deps.edn` et sans alias. Là où c’est le `clojure` de votre
`PATH`, Exécuter et Déboguer démarrent plutôt le fichier sur `java` avec le jar Clojure de ce paquet
et `clojure.main` (`java -cp <jar>:src clojure.main -m my-app.core`),
et la barre d’état le dit. Un projet `deps.edn` qui liste des bibliothèques ne peut pas
s’exécuter ainsi, et Exécuter indique quoi installer. Doctor signale un tel `clojure` sous
Outils de build. Pour obtenir la vraie CLI, suivez
[Install Clojure](https://clojure.org/guides/install_clojure).

## Tests

Les tests Clojure s’exécutent depuis la [fenêtre CLI Clojure, Leiningen ou
Babashka](/docs/build-tools#clojure), comme l’alias `-M:test` ou `lein test`.
Leur sortie reste dans la console Sortie, puisque la fenêtre
[Résultats des tests](/docs/test-runner) ne lit pas la sortie des lanceurs de tests
Clojure, et un fichier de test Clojure n’a pas de ▶ par test.

## Débogage

Clojure est débogué par le même débogueur intégré que Groovy, sans rien à
installer. Déboguer sur un fichier Clojure l’exécute comme [le fait Exécuter](#running), sous
la CLI Clojure ou Leiningen, et Déboguer sur une configuration d’exécution de script Clojure
utilise le fichier, les arguments, le dossier, l’environnement, le JDK et les arguments
de la JVM de cette configuration.

- Les **points d’arrêt** fonctionnent dans les fonctions d’un espace de noms et dans les formes de
  premier niveau d’un script. Clojure compile `src/my_app/core.clj` en classes qui nomment
  `core.clj` comme leur source, et c’est ainsi qu’un point d’arrêt les trouve.
- Le **pas à pas** va de ligne en ligne dans votre code et passe par-dessus le runtime de
  Clojure et `clojure.core`.
- Les **cadres** sont nommés comme Clojure nomme la fonction, comme
  `my-app.core/greet` (pas la classe `my_app.core$greet`).
- Les **variables** montrent les variables locales d’un cadre, gardées en vie pendant toute la fonction durant
  une session (`clojure.compiler.disable-locals-clearing`), donc une variable locale se lit encore
  après sa dernière utilisation. Une valeur s’affiche sous forme de sa classe, comme `PersistentVector` ;
  dépliez-la pour voir ses champs. Rien n’est appelé dans le programme pour l’afficher.
- **Exceptions** : une exception qui quitte votre code sans être interceptée s’arrête là où elle a été
  levée, activé par défaut comme pour Groovy.

Les scripts Babashka ne peuvent pas être débogués : `bb` est un programme natif, sans JVM à
laquelle le débogueur puisse s’attacher. Déboguer le dit et n’exécute rien ; exécutez le script, ou
déboguez le même code sous la CLI Clojure.

Le débogueur voit les classes en lesquelles vos fichiers ont été compilés quand le programme
les a chargés. Une fonction que vous redéfinissez depuis un REPL est recompilée en une nouvelle
classe, donc un point d’arrêt posé avant la redéfinition ne s’y arrête pas, et
le code évalué dans un REPL n’a pas de fichier où s’arrêter. Les conditions de points d’arrêt et les messages
de journal, l’évaluation d’expressions et le débogage sur un hôte distant ne sont pas
encore pris en charge, comme pour Groovy.

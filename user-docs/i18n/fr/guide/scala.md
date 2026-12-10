---
title: Scala
description: "Metals, l’exécution des programmes et des scripts Scala, et le débogage de Scala."
source: 07d72af1515b
---

Scala tire son intelligence du code de Metals, exécute les programmes et les scripts `.sc` depuis la gouttière, et se débogue via Metals.

![Shelf.test.scala dans l’éditeur, une suite munit dont les tests vérifient le passage en caisse de l’étagère, et le panneau Structure listant la ShelfSuite et les appels Shelf, Pricing et Restock dans ses tests](/screenshots/docs/lang-scala.png "Une suite munit en Scala et son plan dans le panneau Structure.")

## Serveur de langage

Le serveur Scala est [Metals](https://scalameta.org/metals/) 1.6.9. Installez-le
depuis sa carte Paramètres → LSP, le bandeau d’un fichier `.scala`, ou **Installer :
Serveur de langage…**. Il n’a pas de commande tant qu’il n’est pas installé : l’installateur
la définit sur `java` avec les options JVM de Metals et les jars récupérés, et Editora
la lance avec le JDK choisi pour Maven, Gradle et l’exécution, pas le premier `java`
de votre `PATH`.

Metals travaille sur le build qu’il trouve à la racine de l’espace de travail : un build sbt
(`build.sbt`), un build Mill (`build.mill`, ou un `build.sc` de Mill 0.x), un projet Scala
CLI (`project.scala`), un build déjà exporté via BSP (`.bsp/`), ou un
build Gradle ou Maven. La première fois qu’il en voit un, il demande s’il faut **importer
le build** ; la question apparaît dans une boîte de dialogue, et l’éditeur reste utilisable pendant
qu’elle est ouverte. Toute question d’un serveur avec des boutons reçoit la même boîte de dialogue. Un import exécute l’outil de build et compile le projet, ce qui prend
une minute ou plus la première fois. Metals montre sa progression dans la barre d’état.
Dans un dossier que vous n’avez pas approuvé, Metals attend que vous l’approuviez (voir
[Serveurs qui chargent le build d’un projet](/docs/lsp#servers-that-load-a-projects-build)).

Il signale les erreurs du compilateur, et offre l’autocomplétion, le survol, l’accès à la définition,
les références, le renommage, le plan et le formatage (avec un `.scalafmt.conf`). Quand
Metals demande une valeur ou un choix qui lui est propre, un champ de texte ou un sélecteur s’ouvre.

Un `build.sbt`, `build.mill`, `build.sc` ou `project.scala` à la racine d’un projet
fait que [Doctor](/docs/doctor) attend Metals.

## Exécution

<a id="running-scala-files"></a>La façon dont un fichier Scala s’exécute dépend du build auquel il appartient :

- Un fichier d’un build **sbt** (un `build.sbt` au-dessus de lui) exécute sa classe principale
  via sbt, dans la console sbt de la [fenêtre Sortie](/docs/build-tools) :
  `sbt "runMain demo.hello"` avec vos arguments, depuis la racine du build (le
  dossier le plus haut qui contient un `build.sbt`).
- Un fichier d’un build **Mill** s’exécute via Mill de la même façon :
  `./mill app.runMain demo.hello`, où `app` est le module dont le dossier `src`
  contient le fichier. Le lanceur `./mill` propre au projet est utilisé quand il en a un.
- Un fichier d’un build **Gradle** ou **Maven** s’exécute depuis la fenêtre
  d’outils de ce build ; Exécuter le dit au lieu d’exécuter le fichier seul.
- Tout autre fichier, et un script `.sc`, s’exécute avec **Scala CLI** :
  `scala-cli run Main.scala -- args`. Dans un projet Scala CLI (un dossier avec
  `project.scala`), tout le dossier s’exécute, avec la classe principale du fichier. Scala
  CLI lit les directives `//> using` pour les dépendances et la version de Scala.

sbt et Mill compilent et exécutent le code Scala propre au build (`build.sbt` et
`project/`, `build.mill` ou `build.sc`), et Scala CLI, quand il reçoit un dossier de projet,
exécute les macros et les plugins de compilateur de chaque source qui s’y trouve. Donc la première exécution dans
un dossier que vous n’avez pas approuvé vous demande
d’[approuver le dossier](/docs/trusted-folders), comme le font les
[outils de build](/docs/build-tools), et Déboguer aussi ; refuser n’exécute rien.
Un fichier que Scala CLI exécute seul s’exécute sans rien demander.

Scala CLI tourne sur le JDK choisi dans les Paramètres pour les builds et les exécutions, qu’Editora
passe comme `JAVA_HOME`. Editora le trouve sous le nom `scala-cli` dans votre `PATH`, puis
`scala` (la commande `scala` est Scala CLI depuis Scala 3.5), puis les
`scalacli` et `scala` de SDKMAN. Quand il n’y en a aucun, Exécuter indique que Scala CLI n’est pas installé
au lieu de démarrer quoi que ce soit. La première exécution d’une version de Scala télécharge son
compilateur, donc elle prend plus de temps.

## Tests

Les tests Scala s’exécutent avec la tâche de test propre au build depuis sa
[fenêtre des tâches](/docs/build-tools) : `test` dans sbt, `__.test` dans Mill, `test` dans
Scala CLI. Leur sortie reste dans la console Sortie, puisque la fenêtre
[Résultats des tests](/docs/test-runner) ne la lit pas encore, et un
fichier de test Scala n’a pas de ▶ par test.

## Débogage

Un fichier d’un build sbt, Mill, Gradle ou Maven est débogué par
[Metals](#language-server), qui a importé le build : Déboguer demande à Metals de
compiler la cible de build du fichier et de démarrer son adaptateur de débogage, qui exécute le
programme avec le classpath du build. Metals doit être installé, tourner pour le
fichier, et avoir fini d’importer le build ; sinon, Déboguer le dit. La première session
attend la compilation.

Un script `.sc`, un fichier hors de tout build, et un projet Scala CLI sont débogués
par un débogueur intégré à Editora, donc il n’y a rien à installer : le programme
s’exécute avec Scala CLI comme Exécuter le lance, avec l’agent du débogueur passé sous forme de
`--java-opt`. Les points d’arrêt se lient par nom de fichier, puisque le paquetage d’un fichier Scala
n’a pas à correspondre à son dossier. Le pas à pas ignore la bibliothèque standard
(`scala.runtime`, les collections, `Predef`). Le cadre d’une lambda s’affiche
`Main { lambda }`, celui d’une définition de premier niveau `Main.greet`, et les méthodes
d’un objet `Util.twice`. Les variables locales, `this` et les champs sont affichés sans exécuter le moindre
code dans le programme. Les points d’arrêt conditionnels et les logpoints n’y sont pas encore
pris en charge.

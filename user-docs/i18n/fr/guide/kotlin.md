---
title: Kotlin
description: "Le serveur de langage Kotlin de JetBrains, l’exécution des fichiers et des scripts Kotlin, les tests Kotlin et le débogage de Kotlin."
source: 7e017d9531c0
---

Kotlin tire son intelligence du code du Kotlin LSP de JetBrains, exécute les fichiers `.kt` et les scripts `.kts` depuis la gouttière, et se débogue sur le débogueur Java.

![ShelfTest.kt dans l’éditeur avec des marqueurs d’exécution dans la gouttière à côté de la classe de test et de chaque méthode de test, et la fenêtre d’outils Structure listant les tests par leurs noms entre accents graves](/screenshots/docs/lang-kotlin.png "Une classe de test JUnit 5 en Kotlin : chaque test a son propre marqueur d’exécution.")

## Serveur de langage

Le serveur Kotlin est le Kotlin LSP de JetBrains. Installez-le depuis sa carte Paramètres → LSP,
le bandeau d’un fichier `.kt`, ou **Installer : Serveur de langage…** ; Editora indique
la taille du téléchargement et attend votre réponse. L’installateur définit la
commande du serveur sur le lanceur téléchargé. Laissée vide, la commande est
`kotlin-lsp --stdio`, le nom que lui donne le `kotlin-lsp` de Homebrew. Une commande que vous
définissez vous-même est conservée, donc le `kotlin-language-server` de fwcd fonctionne toujours à cet endroit.

Le serveur importe le build Gradle ou Maven du projet, donc sa racine est le
dossier qui contient `settings.gradle.kts` (ou `settings.gradle`), sinon le
`build.gradle.kts`, `build.gradle` ou `pom.xml` le plus proche : chaque module d’un build
multi-module partage un seul serveur. Dans un dossier que vous n’avez pas approuvé, le serveur attend
que vous l’approuviez, puisque l’import exécute le build (voir
[Serveurs qui chargent le build d’un projet](/docs/lsp#servers-that-load-a-projects-build)).
Une fois l’import terminé (quelques secondes pour un petit
projet, plus longtemps la première fois que Gradle récupère ses plugins), il signale
les erreurs et avertissements du compilateur et offre l’autocomplétion, le survol, l’accès à la définition,
les références, le renommage, le plan, le formatage et les actions de code.

Le serveur est en alpha. Il vérifie les fichiers `.kt` des dossiers sources
du build ; un script `.kts`, `build.gradle.kts`, et un fichier `.kt` hors d’un build
n’en reçoivent ni diagnostics ni survol. Un dossier sans fichier de build n’est pas
importé du tout.

## Exécution

<a id="running-kotlin-files"></a>Kotlin s’exécute avec le compilateur Kotlin, `kotlinc`, sur le JDK choisi dans les Paramètres
pour les builds et les exécutions (celui qu’utilisent Maven, Gradle et Java). Editora trouve
`kotlinc` via `KOTLIN_HOME`, puis votre `PATH`, puis SDKMAN (`sdk install kotlin`). Quand aucun d’eux ne l’a, Exécuter indique que Kotlin n’est pas installé au lieu de
démarrer quoi que ce soit. Seul `kotlinc` est utilisé : la commande de la nouvelle toolchain Kotlin
de JetBrains s’appelle aussi `kotlin` et n’est pas le compilateur.

- Un **script** (`.kts`, `.main.kts`) s’exécute avec `kotlinc -script`, depuis le début.
- Un **programme** (un fichier `.kt` avec une `fun main` de premier niveau) est d’abord compilé,
  avec la bibliothèque standard Kotlin, dans un jar qu’Editora garde
  dans son dossier de configuration, puis s’exécute avec `java -jar`. La compilation s’affiche dans la
  fenêtre Exécuter, et Arrêter y met fin. Exécuter à nouveau le fichier sans le modifier
  saute la compilation ; après une modification, le fichier est recompilé et l’ancien jar
  est supprimé. Le fichier est compilé seul, donc un fichier `.kt` qui utilise d’autres
  fichiers d’un projet Gradle s’exécute plutôt via l’outil de build.

Un script de build Gradle (`build.gradle.kts`, `settings.gradle.kts`) ne reçoit pas de ▶. Un
programme Kotlin dans un [dossier distant](/docs/remote) n’est pas compilé d’ici ;
un script Kotlin à cet endroit s’exécute sur son hôte.

## Tests

Dans un projet Maven ou Gradle, un fichier de test Kotlin reçoit un ▶ dans la gouttière sur chaque
test et sur sa classe, et **Lancer le test au curseur** (`test.runAtCaret`) exécute le
test où se trouve le curseur, ou toute la classe quand le curseur est entre deux tests :

- Tests **JUnit** : une fonction marquée `@Test` (ou `@ParameterizedTest`,
  `@RepeatedTest`, `@TestFactory`, `@TestTemplate`), y compris avec un nom entre accents graves
  comme ``fun `adds a book`()``.
- Specs **Kotest** : une classe qui étend `StringSpec`, `FunSpec`,
  `DescribeSpec`, `ShouldSpec`, `BehaviorSpec`, `WordSpec`, `FreeSpec`,
  `FeatureSpec`, `ExpectSpec` ou `AnnotationSpec`. Une spec Kotest s’exécute en
  entier : ses tests sont des chaînes, pas des fonctions, donc un test isolé ne s’exécute pas
  seul (les fonctions `@Test` d’une `AnnotationSpec`, si).

Lancer le test au curseur et Déboguer le test au curseur ont besoin d’un projet Maven ou Gradle, comme
les icônes ▶ de la gouttière. Le test s’exécute via la tâche de test du build (le
`-Dtest=` de Maven, le `--tests` de Gradle), et ses résultats remplissent
[Résultats des tests](/docs/test-runner). **Déboguer le test au curseur**
(`test.debugAtCaret`) démarre la JVM de test suspendue et y attache le débogueur,
comme pour un [test Java](/docs/test-runner).

## Débogage

Kotlin est débogué par un débogueur intégré à Editora, donc il n’y a rien à
installer en dehors du compilateur Kotlin. Déboguer sur un fichier Kotlin l’exécute comme
[le fait Exécuter](#running), en compilant d’abord un programme, et Déboguer sur une configuration
d’exécution Kotlin utilise le fichier, les arguments, le dossier, l’environnement,
le JDK et les arguments de la JVM de cette configuration.

- Les **points d’arrêt** fonctionnent dans les programmes, les scripts et les lambdas, que le
  fichier se trouve ou non dans un dossier nommé d’après son paquetage.
- Les **cadres** sont nommés comme Kotlin les nomme : `Hello.main` pour une fonction de
  premier niveau dans `Hello.kt`, et `Hello.main { lambda }` pour une lambda à l’intérieur.
- Le **pas à pas** va de ligne en ligne dans votre code et passe par-dessus la bibliothèque
  standard Kotlin et la mécanique des coroutines.
- Les **variables** montrent les variables locales du cadre, `this`, et les champs de tout objet ou
  les éléments d’un tableau. **Le survol et les espions** lisent une variable ou un chemin de
  champs ; ils n’appellent jamais de méthode.
- **Exceptions** : une exception qui quitte votre code sans être interceptée s’arrête là où elle est
  levée, activé par défaut ; **Arrêter sur les exceptions interceptées** s’arrête aussi sur les
  exceptions que votre code intercepte.

Pour un projet Gradle, ouvrez un fichier Kotlin et utilisez
[Déboguer via l’outil de build](/docs/java#debug-via-the-build-tool) : Gradle démarre l’application dans
une JVM suspendue et le débogueur Kotlin d’Editora s’y attache, donc les points d’arrêt des
fichiers `.kt` sont liés. **Débogage : Attacher à un programme en cours…** (`debug.attach`) depuis un fichier Kotlin s’attache de la même
façon à toute JVM qui attend un débogueur.

Pas encore pris en charge : les conditions, les nombres de passages et les messages de journal sur un point d’arrêt (un tel
point d’arrêt s’affiche creux et le dit), l’évaluation d’expressions ou d’appels de méthode,
le remplacement de code à chaud, et le débogage sur un hôte distant ou dans un conteneur.

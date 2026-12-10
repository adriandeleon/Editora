---
title: Groovy
description: "Le serveur de langage Groovy, l’exécution des scripts Groovy, les tests Groovy et Spock, et le débogage de Groovy."
source: 82061bb00516
---

Groovy tire son intelligence du code de `gls`, exécute les scripts et les classes depuis la gouttière, et se débogue sur le débogueur Java.

![shelf.groovy dans l’éditeur avec un marqueur d’exécution à la ligne 1, la liste des articles, et la fenêtre d’outils Structure listant les méthodes checkout et parseQuantity avec leurs types de retour](/screenshots/docs/lang-groovy.png "Un script Groovy et son plan dans la fenêtre d’outils Structure.")

## Serveur de langage

Le serveur Groovy est `gls`, du projet gvy. Installez-le depuis sa carte Paramètres → LSP, le bandeau
d’un fichier `.groovy`, ou **Installer : Serveur de langage…**. Il n’a pas de commande tant
qu’il n’est pas installé. L’installateur définit sa commande sur `java -jar` avec le
jar téléchargé, et Editora la lance avec le JDK choisi pour Maven, Gradle et
l’exécution, pas le premier `java` de votre `PATH`.

Il signale les erreurs du compilateur Groovy, et offre l’autocomplétion, le survol, l’accès à la
définition, les références, le renommage, le plan et le formatage. Les règles de style
de CodeNarc sont désactivées : elles signalent presque chaque ligne de Groovy ordinaire.

À son démarrage, le serveur résout les dépendances d’un build Gradle ou Maven,
ce qui exécute le build. Dans un dossier que vous n’avez pas approuvé, un build à cet endroit le fait
attendre que vous approuviez le dossier (voir
[Serveurs qui chargent le build d’un projet](/docs/lsp#servers-that-load-a-projects-build)) ;
un script isolé ou un `Jenkinsfile` sans build à côté démarre comme d’habitude.

Un `Jenkinsfile` à la racine d’un projet fait que [Doctor](/docs/doctor)
attend le serveur Groovy, comme le fait un fichier `.groovy` ouvert. Un `build.gradle` seul
ne le fait pas, car la plupart des projets Gradle avec un script de build Groovy sont des projets
Java.

## Exécution

<a id="running-groovy-scripts"></a>Un fichier Groovy s’exécute avec `groovy` sur le JDK choisi dans les Paramètres pour les builds et
les exécutions (celui qu’utilisent Maven, Gradle et Java), qu’Editora passe comme
`JAVA_HOME`. Editora trouve `groovy` via `GROOVY_HOME`, puis votre `PATH`,
puis SDKMAN. Quand aucun d’eux ne l’a, Exécuter indique que Groovy n’est pas installé au lieu
de démarrer quoi que ce soit. Un script de build Gradle (`build.gradle`) et un
`Jenkinsfile` sont aussi du Groovy, mais ils ne reçoivent pas de ▶ : personne ne les exécute comme
programme.

## Tests

Dans un projet Maven ou Gradle, un fichier de test Groovy reçoit un ▶ dans la gouttière sur chaque
test et sur sa classe, et **Lancer le test au curseur** (`test.runAtCaret`) exécute le
test où se trouve le curseur, ou toute la classe quand le curseur est entre deux tests :

- Tests **JUnit** : une méthode `void` ou `def` marquée `@Test` (ou
  `@ParameterizedTest`, `@RepeatedTest`, `@TestFactory`, `@TestTemplate`).
- Spécifications **Spock** : une classe qui étend `Specification`. Chaque méthode
  de fonctionnalité, comme `def "adds a book"()`, est un test, sans annotation.

Lancer le test au curseur et Déboguer le test au curseur ont besoin d’un projet Maven ou Gradle, comme
les icônes ▶ de la gouttière. Le test s’exécute via la tâche de test du build (le
`-Dtest=` de Maven, le `--tests` de Gradle), et ses résultats remplissent
[Résultats des tests](/docs/test-runner). **Déboguer le test au curseur**
(`test.debugAtCaret`) démarre la JVM de test suspendue et y attache le débogueur,
comme pour un [test Java](/docs/test-runner).

## Débogage

Groovy est débogué par un débogueur intégré à Editora, donc il n’y a rien à
installer. Déboguer sur un fichier Groovy l’exécute comme [le fait Exécuter](#running), et
Déboguer sur une configuration d’exécution de script Groovy utilise le script, les
arguments, le dossier, l’environnement, le JDK et les arguments de la JVM de cette configuration.

- Les **points d’arrêt** fonctionnent dans les scripts, les classes et les closures.
- Le **pas à pas** va de ligne en ligne dans votre code et passe par-dessus le runtime
  propre à Groovy, qui s’intercale entre presque chaque paire d’appels que fait un script.
- Les **variables** montrent les variables locales du cadre, `this`, et les champs de tout objet ou
  les éléments d’un tableau. Le cadre d’une closure est nommé d’après la méthode où elle se
  trouve, comme `Report.run { closure }`.
- **Le survol et les espions** lisent une variable ou un chemin de champs comme `order.total`.
  Ils n’appellent jamais de méthode, donc regarder ne peut pas changer le programme.
- **Exceptions** : une exception qui quitte votre code sans être interceptée s’arrête là où elle a été
  levée. C’est activé par défaut pour Groovy ; **Arrêter sur les exceptions interceptées** s’arrête aussi
  sur les exceptions que votre propre code intercepte. Les exceptions que Groovy lève et intercepte à l’intérieur de
  son runtime ne provoquent jamais d’arrêt.

Pas encore pris en charge : les conditions, les nombres de passages et les messages de journal sur un point d’arrêt (un tel
point d’arrêt s’affiche creux et le dit), l’évaluation d’expressions ou d’appels de méthode,
le remplacement de code à chaud, et le débogage sur un hôte distant ou dans un conteneur.

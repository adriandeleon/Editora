---
title: Java
description: "Le serveur de langage Java et ses refactorisations, les projets Java et le débogage Java : remplacement de code à chaud, threads et débogage via Maven ou Gradle."
source: 189317ad4854
---

Java tire son intelligence du code d’Eclipse JDT LS (`jdtls`), exécute un fichier source compact, un programme à fichier unique ou n’importe quelle classe principale depuis la gouttière, et se débogue avec l’adaptateur de débogage Java. Ce que tous les langages partagent se trouve dans les pages [serveurs de langage](/docs/lsp), [exécution](/docs/run-debug) et [débogage](/docs/debugging) ; cette page couvre ce qui est propre à Java.

## Serveur de langage

<a id="the-java-server-and-your-project"></a>

- **Dossiers non approuvés.** Dans un dossier que vous n’avez pas approuvé, jdtls
  démarre sans le build Maven ou Gradle du projet, et le fichier l’indique avec
  **Approuver le dossier** ; voir
  [Serveurs qui chargent le build d’un projet](/docs/lsp#servers-that-load-a-projects-build).
- **Quel jdtls.** L’installation récupère jdtls **1.63.0**. [Doctor](/docs/doctor)
  indique la version installée et avertit quand elle est plus ancienne, avec un
  bouton [Mettre à jour…](/docs/doctor#update-for-servers-older-than-editoras)
  qui installe 1.63.0 et redémarre le serveur dessus.
- **Quel JDK.** jdtls lui-même a besoin d’un Java récent (25 pour jdtls 1.63, lu
  dans le jdtls installé), et reçoit celui qu’Editora trouve même quand `JAVA_HOME` est
  plus ancien ; s’il n’y en a aucun, il le dit, et la ligne jdtls de Doctor indique le Java
  sur lequel il tourne et sa version. De deux JDK d’une même version, un projet reçoit celui
  qui a ses sources, pour que les noms de paramètres et la documentation du JDK s’affichent ; quand aucun JDK de
  cette version ne les a, Doctor indique quel paquet les ajoute, en lisant le JDK avec lequel le build
  compile (le `<release>` du plugin de compilation, un pom parent, une toolchain
  Gradle ou un catalogue de versions). Le
  JDK par défaut de vos projets, sur lequel Gradle tourne aussi, est Paramètres → Outils
  de build → JDK par défaut, sinon le JDK du `java` de votre `PATH`, sinon
  `JAVA_HOME`, sinon le JDK installé le plus récent. C’est le JDK sur lequel tourne un fichier Java sans
  outil de build, donc jdtls compile un fichier isolé ou un simple dossier pour le
  Java qui l’exécute, et une classe du JDK ouverte pendant le débogage affiche la
  source de ce JDK. Un JDK par défaut modifié atteint aussitôt un jdtls en cours ; seul le Java
  sur lequel tourne jdtls lui-même attend **LSP : Redémarrer le serveur…** (ou un redémarrage de tous les
  serveurs). Les démons Gradle
  que jdtls démarre pour ses imports s’arrêtent après 10 minutes d’inactivité.
- **Sources des bibliothèques.** Une classe de bibliothèque Maven que vous ouvrez (avec Aller à la définition,
  par exemple) reçoit ses sources quand un dépôt les a : l’onglet montre le vrai code,
  avec ses noms de paramètres et sa Javadoc. Une classe qui n’en a pas est affichée
  décompilée, et son onglet le dit avec deux boutons : **Télécharger les sources** cherche dans
  votre dépôt local et sur Maven Central (dont la recherche peut être interrogée par la
  somme de contrôle du jar), et **Choisir les sources…** attache un `-sources.jar` ou un
  zip depuis le disque, pour un jar de `lib/` ou un artefact installé seulement en local. La
  palette propose les deux sous **LSP : Télécharger les sources de la bibliothèque**
  (`lsp.downloadLibrarySources`) et **LSP : Choisir les sources de la bibliothèque…**
  (`lsp.attachLibrarySources`). Les sources d’une bibliothèque Gradle viennent de son build,
  et une classe du JDK sans sources correspond à un JDK sans `src.zip` (voir Quel JDK
  ci-dessus). Dès qu’une bibliothèque a ses sources, chaque onglet ouvert sur elle les montre
  aussitôt. Pour récupérer d’avance les sources de chaque dépendance, activez Paramètres → LSP →
  **Télécharger les sources des bibliothèques à l’import d’un projet Java** (désactivé par défaut ;
  Maven uniquement), ou lancez **Affichage : Activer/désactiver le téléchargement des sources des bibliothèques à l’import**
  (`view.toggleJavaDownloadSources`). Le paramètre s’applique au prochain import ; **LSP : Nettoyer l’espace de travail Java
  et redémarrer** l’applique tout de suite. La première fois qu’un projet Maven s’importe
  avec le paramètre désactivé, son fichier Java le propose une fois (l’autocomplétion montre `arg0` pour les
  paramètres d’une méthode de bibliothèque tant que les sources ne sont pas là) : **Télécharger les sources**
  l’active et importe le projet à nouveau ; **Pas maintenant** le laisse désactivé.
- **Un import qui échoue dit pourquoi.** Quand jdtls ne peut pas importer le projet, la barre
  d’état en donne la raison, chacun de ses fichiers ouverts affiche **Non vérifié**, et Problèmes
  liste les erreurs propres au fichier de build. Cela couvre un build Gradle qui ne s’exécute pas
  (un fichier settings qui fait un `include` d’un dossier qui n’existe pas, par exemple), un pom qui
  ne s’analyse pas, et un pom dont Maven ne peut pas construire le modèle : une dépendance sans
  `<version>`, un parent qu’il ne peut pas résoudre. Un échec propre à un module ou à un
  dossier est nommé avec lui, comme **jdtls (app) : le projet ne s’est pas importé**, et
  le reste du projet reste vérifié. Un module avec
  `<packaging>pom</packaging>` qui contient des sources Java indique que Maven n’en compile aucune.
  Corrigez le fichier de build et enregistrez-le, ou lancez **Recharger la configuration du projet** :
  le projet s’importe à nouveau, avec un espace de travail nettoyé après une erreur de modèle d’un pom,
  et une correction qui arrive par `git pull` ou par un autre éditeur fait de même. Un projet
  qui s’importe avec des problèmes de build (une dépendance Maven ou Gradle introuvable)
  est chargé et vérifié, et Problèmes les liste. Un fichier que le build
  laisse de côté exprès (un projet d’exemple imbriqué, `buildSrc`, une source exclue)
  ne fait pas passer un projet sain pour cassé.
- **Votre dossier de projet reste propre.** jdtls garde les `.project`,
  `.classpath` et `.settings/` d’Eclipse dans son propre espace de travail, pas dans votre projet.
- **Les fichiers de build se synchronisent à l’enregistrement.** Une modification de `pom.xml` ou de `build.gradle` atteint
  le classpath quand vous l’enregistrez, y compris celle d’un module dans un dossier que vous n’avez jamais déplié,
  et il en va de même pour une modification faite hors d’Editora (un `git pull`, un changement de branche).
- **Un serveur par build.** Les fichiers des modules d’un même réacteur Maven ou d’un même build
  Gradle partagent un serveur, même sans projet ouvert. Un simple dossier de fichiers `.java`
  avec des paquetages, et sans fichier de build, reçoit le bon dossier source dès qu’un
  fichier s’ouvre. Les fichiers Java gardent leur serveur jusqu’à 50 000 lignes.
- **Le style de code du projet.** Les paramètres d’import d’IntelliJ dans le
  `.editorconfig` du projet (`ij_java_imports_layout`,
  `ij_java_class_count_to_use_import_on_demand`,
  `ij_java_names_count_to_use_import_on_demand`) fixent l’ordre des imports et le moment où
  les imports deviennent `*`. Le profil de formatage Eclipse avec lequel votre build formate
  (le `<eclipse><file>` de Spotless ou `eclipse().configFile(…)`, sinon
  `eclipse-formatter.xml` à la racine du projet) est celui qu’utilise Formater le document.
  Modifier le profil, ou le supprimer, s’applique sans redémarrer le serveur,
  y compris pour un profil gardé dans le `.settings` d’Eclipse ou dans un dossier `config`, et un
  profil supprimé pendant qu’Editora était fermé ne formate plus à l’ancienne. Un
  projet qui a déjà un dossier `.settings` d’Eclipse y reçoit les paramètres du compilateur
  de jdtls (un `org.eclipse.jdt.core.prefs` commité change) ;
  un projet qui n’en a pas n’en reçoit aucun.
- **Lombok.** Pour un projet dont le build déclare Lombok, jdtls tourne avec lui comme
  agent, en utilisant le jar Lombok le plus récent déjà présent dans votre cache Maven ou Gradle
  local, si bien que les membres générés par Lombok sont vus. Quand aucun n’a encore été
  téléchargé, Editora propose de télécharger Lombok depuis Maven Central et redémarre le
  serveur avec lui.
- **Analyse de nullité.** Dans un projet avec les annotations de nullité de JSpecify, `javax.annotation`, Spring ou
  Eclipse, jdtls vérifie l’usage de `@Nullable` et `@NonNull` :
  déréférencer un `@Nullable`, ou renvoyer null là où `@NonNull` est
  déclaré. Il reste silencieux sur le code que le projet n’annote pas lui-même : une
  valeur venant du JDK ou d’une bibliothèque n’est pas une « unchecked conversion », et
  redéfinir une méthode de bibliothèque non annotée (`Application.start(Stage)`) dans un
  paquetage `@NullMarked` n’est pas une « illegal redefinition », comme avec NullAway.
- **Repartir de zéro.** **LSP : Nettoyer l’espace de travail Java et redémarrer**
  (`lsp.cleanJavaWorkspace`) supprime l’index jdtls du projet et le
  classpath qu’il avait calculé, puis importe le projet à nouveau : le remède à un index périmé
  ou corrompu.

![Shelf.java avec le curseur sur une ligne dont le type est faux et la liste des actions de code ouverte au curseur : deux lignes Fix, Change type of label to double et Change type of total to String, puis une ligne Assist, Add final modifier for label, chacune décrite en toutes lettres](/screenshots/docs/lsp-code-actions.png "Les actions de code s’ouvrent au curseur : les corrections d’abord, puis les assistances et les refactorisations.")

### Refactorisations Java qui posent une question

Trois refactorisations du menu des actions de code ont besoin de plus que la position du curseur,
donc chacune pose une question avant de s’exécuter. Elles ont besoin du serveur de langage Java.

**Déplacer** dépend de ce sur quoi se trouve le curseur :

| Sur | Le déplace vers |
| --- | --- |
| Une classe | un autre paquetage, choisi dans une liste |
| Une classe imbriquée | son propre nouveau fichier, ou une autre classe |
| Un membre statique | une autre classe |
| Une méthode d’instance | l’un de ses paramètres ou champs |

Déplacer une classe liste les paquetages de ses propres dossiers sources (pour une classe du code
principal : seulement les paquetages principaux), et se termine par **Nouveau paquetage…** : tapez un paquetage qui n’existe pas encore et son dossier
est créé sous le dossier source actuel. Un déplacement de méthode d’instance (Move Instance Method) dans lequel jdtls
trouve des problèmes les montre d’abord et ne déplace que si vous continuez.

**Extraire l’interface** (Extract Interface) montre les méthodes de la classe sous forme de liste à cocher, puis demande
le nom de l’interface et son paquetage.

**Changer la signature** présente la signature de la méthode comme une ligne de texte à
modifier :

```java
public String greet(Helper helper, int n)
```

Dans cette ligne, vous pouvez renommer la méthode, changer sa visibilité ou son type de retour,
et réordonner, renommer, retyper ou supprimer des paramètres. Pour **ajouter** un paramètre, écrivez-le
sous la forme `type name = value` ; la valeur est ce que les appelants existants lui passent :

```java
public String greet(Helper helper, int n, boolean loud = false)
```

Une ligne qui ne peut pas être lue comme une signature de méthode est rejetée et rien ne
change. Quand Changer la signature ou Déplacer modifie d’autres fichiers, ils sont listés
d’abord, cochés, comme pour un [renommage](/docs/lsp-editing#rename-preview), et un fichier que vous décochez est
laissé tel quel.

### Assistances propres à Java

**Le code collé s’importe tout seul.** Collez un extrait dans un fichier Java et le serveur
est interrogé sur les imports dont le texte collé a besoin ; ils sont ajoutés pour vous, et seulement
pour les noms que le texte collé utilise. Seul le
serveur de langage peut le faire, car il faut le résolveur de types. Une réponse qui
a perdu la course contre votre frappe est abandonnée plutôt qu’appliquée à un texte pour lequel elle n’a pas été
calculée. Dans le keymap Emacs, un yank (`C-y`) et chaque `M-y` reçoivent les imports
dont leur texte a besoin, chaque entrée du kill ring avec le fichier d’où elle a été coupée, et `M-y`
continue de fonctionner une fois ces imports arrivés.

**Coller dans une chaîne échappe le texte.** Collé entre les guillemets d’une chaîne
Java, `C:\temp "x"` devient `C:\\temp \"x\"`, et les lignes collées deviennent
des chaînes concaténées, chacune se terminant par `\n`. Un texte copié depuis l’intérieur d’un littéral
de chaîne se colle tel quel, déjà échappé. Dans un bloc de texte, seules les barres obliques inverses (et un
`"""`) sont échappées, et dans un littéral de caractère sa barre oblique inverse et son apostrophe. Une seule annulation
reprend le collage.

**Placement intelligent du point-virgule.** Taper `;` au milieu d’une expression le place
à la fin de l’instruction : `compute(1, 2|)` devient `compute(1, 2);|`. Le
point-virgule n’est jamais retenu en attendant le serveur, car cela ferait attendre une
frappe un aller-retour. Il arrive là où vous l’avez tapé et se déplace ensuite
si le serveur n’est pas d’accord, en une seule étape d’annulation. Si vous continuez à taper (le très
courant `;` puis Enter), le document a dépassé la réponse, donc la
correction est ignorée plutôt qu’appliquée en retard.

Les deux ont besoin que le serveur de langage Java tourne. Les imports du code collé sont **activés par
défaut** ; le placement intelligent du point-virgule est **désactivé par défaut**. Changez l’un ou l’autre dans
Paramètres → Complétion, ou avec `view.togglePasteImports` et
`view.toggleSmartSemicolon`.

**Réindenter à la frappe** fait de même sur `;`, `}` et Enter. Cela ne touche qu’à
l’indentation, jamais à un reformatage de la ligne sous vos doigts, et l’indentation automatique locale
agit toujours en premier, donc rien ne semble plus lent et le serveur ne corrige que les cas où
l’heuristique se trompe. Désactivé par défaut : activez-le dans Paramètres → Complétion ou
avec `view.toggleOnTypeFormatting`.

**Une Javadoc pour la déclaration en dessous.** Taper `/**` au-dessus d’une méthode ou d’une classe
ferme le commentaire et propose le modèle **Javadoc comment** du serveur, avec
`@param`, `@return` et `@throws` pour cette déclaration. Appuyer plutôt sur Enter
coupe le commentaire comme d’habitude.

**Organiser les imports et formater à l’enregistrement.** **Organiser les imports à l’enregistrement (Java)** et
**Formater à l’enregistrement (Java)** dans Paramètres → Complétion → Fonctions du serveur
de langage mettent de l’ordre dans un fichier Java après son enregistrement, et l’enregistrent à nouveau si cela l’a
modifié, comme les Actions on Save d’IntelliJ. Les deux sont désactivés par défaut. L’enregistrement automatique ne
les lance jamais, car organiser les imports pendant que vous tapez supprimerait un import que vous venez
d’ajouter, et un import ambigu est laissé de côté plutôt que de vous être demandé. Pendant
qu’Organiser les imports vous demande quelle classe importer, un enregistrement n’en lance aucun,
donc votre réponse s’applique toujours.

**Nettoyages.** **Code → Nettoyer le fichier** applique les nettoyages jdtls que vous cochez
sous **Nettoyages Java → Choisir les nettoyages…** sur la même page de Paramètres : ajouter `@Override`
et `@Deprecated`, retirer les modificateurs redondants et les appels `super()`, qualifier les
membres, ajouter `final`, utiliser le `instanceof` avec filtrage par motif, les expressions switch,
les lambdas, try-with-resources et les blocs de texte, et d’autres encore (19 en tout). Les quatre
premiers sont activés par défaut ; les autres réécrivent le code, c’est donc à vous de les choisir.
**Nettoyer à l’enregistrement (Java)** les lance après un enregistrement explicite, avant Organiser
les imports et Formater.

## Exécution

**Exécuter le fichier** (`file.run` : `C-c r` dans le keymap Emacs, Ctrl+Shift+B (⌘⇧B sous macOS) dans VS Code) exécute un fichier source
compact, un programme à fichier unique (`java File.java`) ou un script shebang
`java --source`. Dans un projet Maven ou Gradle, chaque `main` reçoit un ▶ dans la gouttière et
s’exécute avec le classpath du projet. Une application JavaFX s’exécute aussi : ses jars
JavaFX vont sur le module path avec `--add-modules`, comme `javafx:run` les y met,
sauf si les options de VM de la configuration définissent déjà `--module-path` ou
`--add-modules`. Exécuter et Déboguer font tous deux cela. Avec JavaFX 24 ou plus récent, Editora
accorde aussi `--enable-native-access` aux modules JavaFX qui chargent du code natif, si bien que
JDK 24 et plus récents n’affichent pas d’avertissement « restricted method » à chaque exécution. Voir
[Exécuter des fichiers](/docs/run-debug#running-files) et
[Exécuter la classe principale d’un projet](/docs/run-debug#running-a-projects-main-class).

## Tests

Les tests JUnit d’un projet Maven ou Gradle reçoivent un ▶ dans la gouttière sur chaque test
et chaque classe de test. **Lancer le test au curseur** (`test.runAtCaret`) exécute le test où se trouve
le curseur via l’outil de build, et les résultats remplissent Résultats des tests ; voir le
[lanceur de tests](/docs/test-runner). Les tests qui démarrent des conteneurs avec Testcontainers
s’exécutent de la même façon, avec Docker ou Podman ; voir
[Testcontainers](/docs/test-runner#testcontainers).

![La fenêtre d’outils Résultats des tests après une exécution Maven : 9 tests sur 9 réussis avec une barre entièrement verte et 2.0 s, un champ de filtre, l’arbre des méthodes de ShelfTest chacune cochée avec sa durée, et le résumé de l’exécution à droite : 9 réussis, 0 échoué, 0 ignoré](/screenshots/docs/test-results.png "Résultats des tests après une exécution de tests Maven : les nombres dans l’en-tête, chaque test dans l’arbre.")

## Débogage

Les sources `.java` compactes et les fichiers shebang Java `--source 25+` sans extension peuvent
être débogués avec des points d’arrêt, le pas à pas et les variables locales. Editora fait correspondre
les points d’arrêt et les cadres de pile au fichier d’origine et supprime ses fichiers compilés
temporaires après la session. Le débogage Java a besoin du serveur de langage Java
et de l’adaptateur de débogage décrits ci-dessous. Dans un dossier que vous n’avez pas
[approuvé](/docs/trusted-folders), le serveur de langage Java tourne
sans le build Maven ou Gradle du projet ; approuvez donc le dossier avant de
déboguer le code d’un projet.

Les tests JUnit se déboguent depuis leur icône de gouttière, avec *Déboguer le test au curseur*, ou
avec Déboguer dans le fichier de test (voir [Démarrer une session Java](#starting-a-java-session)),
y compris les tests à l’intérieur de classes `@Nested` ; voir le
[lanceur de tests](/docs/test-runner).

### Démarrer une session Java

**Déboguer** sur un fichier Java débogue le `main` propre à ce fichier. Quand le fichier n’a pas de
`main` et que son dossier a une seule classe principale, Déboguer exécute cette classe, et la
console de débogage indique quel programme s’exécute. Le ▶ Déboguer de la gouttière et Déboguer sur un fichier
utilisent la [configuration d’exécution](/docs/run-debug#run-configurations) enregistrée qui nomme la même
classe, donc ses arguments, ses options de VM, son environnement, son répertoire de travail et son JDK
s’appliquent, comme pour Exécuter ▶. Avant un lancement Java, Editora enregistre chaque fichier Java
non enregistré du projet.

Dans un fichier de test JUnit d’un projet Maven ou Gradle, Déboguer débogue le test au
curseur, ou toute la classe quand le curseur est hors d’un test, comme le fait Déboguer le test.
Le curseur sur les annotations d’un test, comme `@Test`, compte comme étant dans ce
test. Un fichier qui a son propre `main` est plutôt lancé comme programme.

Dans un projet Maven ou Gradle, Déboguer compile d’abord, pour que le programme exécute le code
que vous voyez. Déboguer sur un fichier compile le projet avec le serveur de langage Java : si
cette compilation trouve des erreurs, rien n’est lancé, la console de débogage liste
les erreurs sous forme de liens vers leurs lignes (avec des chemins relatifs au projet), la
barre d’état donne leur nombre, et la fenêtre Débogage affiche « Non démarré : la
compilation a échoué ». Si le projet n’a pas pu être importé, la console le dit
à la place ; quand ses erreurs nomment une version de Java, choisissez un autre JDK par défaut dans
**Paramètres → Outils de build**. Si la compilation ne peut pas s’exécuter, le programme démarre quand même,
et la console vous avertit quand un fichier de classe manque ou est plus ancien que sa
source.

*Déboguer la classe principale* et Déboguer sur une configuration enregistrée compilent avec l’outil de build
quand **Compiler avant Exécuter et Déboguer** est activé (par défaut) : Maven `compile`,
ou `test-compile` pour une classe sous `src/test` ; Gradle `compileJava` ou
`compileTestJava`. La compilation s’exécute dans la console de débogage, via le même Maven
ou Gradle que celui de l’arbre des tâches, et une compilation qui échoue annule le lancement. Avec le
paramètre désactivé, ils compilent avec le serveur de langage Java, comme Déboguer sur un fichier.
Dans un projet Gradle, le serveur de langage Java compile aussi après Gradle, puisque
le programme s’exécute à partir des fichiers de classe qu’il écrit, si bien que le programme exécute le code
que vous avez modifié. Le démon Gradle que cette compilation démarre s’arrête après 10 minutes
sans travail. Arrêter pendant l’une ou l’autre compilation annule le lancement. Une configuration d’exécution
avec une [étape avant le lancement](/docs/run-debug#a-step-before-the-launch) utilise plutôt cette étape comme
compilation. L’étape d’une configuration Java s’exécute à la racine du projet, quel que soit le
répertoire de travail de la configuration.

Une classe avec une ligne `package` dans un dossier qui n’a ni `pom.xml` ni build Gradle
peut aussi être déboguée, et une telle classe a **Déboguer le fichier** dans le
menu contextuel de l’éditeur. Dans une fenêtre de projet pour un tel dossier, *Déboguer la classe principale* et
Déboguer sur une configuration Java enregistrée fonctionnent, et le programme s’exécute à la racine
du projet.

Un fichier `.java` isolé, ou un dossier de projet sans Maven ni Gradle, est compilé par
le serveur de langage Java avant chaque Déboguer, donc le programme exécute toujours le
code que vous avez enregistré. Quand cette compilation signale des erreurs ou ne peut pas s’exécuter (un dossier avec
plusieurs paquetages peut dépasser ce que le serveur de langage sait déduire sans
outil de build), Editora compile le fichier avec `javac` depuis la racine source que nomme sa
ligne `package`. `javac` ne compile que le code que le programme utilise, donc seules les
erreurs qui s’y trouvent empêchent le lancement, listées dans la console de débogage comme dans un projet
Maven ; un fichier cassé que le programme n’utilise jamais, ou un test JUnit sans JUnit,
ne l’empêche pas. Du code qui ne compile pas ne s’exécute jamais. L’étape avant le lancement
d’une configuration s’exécute d’abord, et la compilation ensuite. Le programme tourne sur le
JDK par défaut, sinon sur le `java` de votre `PATH` (voir
[Sous quel runtime tourne un programme](/docs/run-debug#which-runtime-a-program-runs-under)).
Quand le dossier du JDK par défaut n’existe plus, la console de débogage le dit et
le `java` de votre `PATH` exécute le programme. Un fichier source compact est toujours
compilé par `javac`.

Pendant que le serveur de langage compile avant un lancement, la fenêtre Débogage affiche
*Compilation…* dès que vous appuyez sur Déboguer, et Arrêter annule le lancement.

**Démarrer / Continuer** (et le ▶ vert de la fenêtre Débogage), **Déboguer le fichier** dans le
menu contextuel de l’éditeur et Déboguer le test font une vérification avant de lancer.
Démarrer / Continuer sur une session en pause la poursuit. Pour un autre fichier, une session
en pause, en cours ou encore en train de démarrer (compilation, attente du démarrage d’un
test, ou attente que vous choisissiez une classe principale) n’est remplacée
qu’après votre accord, par exemple à *Main.java est en pause dans le débogueur. L’arrêter
et déboguer App.java à la place ?* Pour le même fichier, la barre d’état indique qu’il est
déjà en cours de débogage et s’il est en cours d’exécution, en pause ou encore en train de démarrer. Esc
dans le sélecteur de classe principale annule le lancement.

**Débogage : Attacher à un programme en cours…** (`debug.attach`) sur un fichier Java s’attache
à une JVM qui attend un débogueur. La première fois dans un projet, il demande le
`host:port`, en proposant `localhost:5005`. Ensuite, il liste les adresses auxquelles ce
projet s’est attaché, huit au plus et la plus récente en premier, puis **Autre
adresse…**, qui en demande une en proposant la plus récente, et en dernier
**Un programme de cette machine…**, qui ouvre
[Attacher à un processus](/docs/debugging-sessions#attach-to-process). La liste est gardée
avec le projet, donc elle est toujours là après un redémarrage. Quand rien n’écoute à
l’adresse, la console de débogage montre l’option `-agentlib:jdwp` qui démarre une JVM
à l’écoute sur cette adresse.

**Débogage : Rattacher** (`debug.reattach`, `C-c C-d S-a`) s’attache à nouveau à la dernière
adresse à laquelle ce projet s’est attaché, sans rien demander. Avant le premier attachement,
la barre d’état indique d’utiliser Attacher à un programme en cours. Rattacher se trouve dans
**Exécuter ▸ Lancer et attacher**.

Quand le débogage Java ne peut pas démarrer, la barre d’état nomme l’élément
manquant : LSP est désactivé, le serveur de langage Java est désactivé, ou jdtls ou
java-debug est introuvable. La carte Java de **Paramètres → Débogage** a un
bouton **Installer…** pour ce qui manque.

### Pas à pas dans du code Java

« Entrer » ignore les classes du JDK (`java.*`, `javax.*`, `jdk.*`, `sun.*`, `com.sun.*`
et quelques autres) et les méthodes synthétiques, et les variables d’un cadre incluent les champs
statiques de sa classe. Vous pouvez désactiver l’un ou l’autre sur la carte Java de
**Paramètres → Débogage** : **« Entrer » ignore les classes du JDK et les méthodes synthétiques**
et **Afficher les champs statiques dans Variables**. Pour que « Entrer » passe aussi par-dessus vos propres classes ou
celles d’une bibliothèque, ajoutez-les à [Ne pas entrer](/docs/debugging-values#dont-step-into).

Quand vous entrez malgré tout dans du code du JDK ou d’une bibliothèque, ou cliquez sur un tel cadre dans la
pile d’appels, sa source s’ouvre dans un onglet en lecture seule. Un arrêt sur un point d’arrêt, une
Pause ou une exception sélectionne toujours le cadre le plus proche de votre propre code.

**Débogage : Entrer de façon ciblée…** (`C-c C-d s`, aussi dans Exécuter ▸ Pas à pas) liste les
appels de la ligne courante dans l’ordre où ils s’exécutent, par exemple `twice(1)`,
`twice(2)` et `add(twice(1), twice(2))`. Choisissez-en un pour y entrer. Sur une ligne
avec un seul appel, il y entre directement. La liste se ferme quand le programme
continue.

**Débogage : Redémarrer le cadre** (`C-c C-d f`, le menu contextuel de la pile d’appels, ou
Exécuter ▸ Pas à pas) exécute à nouveau la méthode du cadre sélectionné depuis sa première ligne
et s’y met en pause. Il est grisé sur le cadre du bas.

Si la connexion au débogueur est perdue, Editora termine aussitôt le programme et
le dit dans la console de débogage et dans la barre d’état.

![Shelf.java en pause à la ligne 52 dans checkout, avec total, subtotal et item.name() épinglés à la ligne 54, l’accolade fermante de la boucle, qui affiche ◆ total = 4.560000 · subtotal = 8.250000 · item.name() = "Notebook", et la fenêtre Débogage en dessous avec la pile d’appels et Variables](/screenshots/docs/debug-pinned-values.png "Trois valeurs épinglées à une ligne, évaluées à l’arrêt.")

### Les threads d’un programme Java

**Pause** arrête tout le programme Java : chaque thread est suspendu, pas seulement
celui à l’écran. **Continuer** après une Pause reprend chaque thread. Un pas entre
les deux n’exécute que le thread que vous faites avancer, et le Continuer suivant les reprend toujours
tous.

Par défaut, un point d’arrêt, une exception ou un pas n’arrête que le thread qui
l’a atteint, et les autres threads du programme continuent de tourner. Pour tous les arrêter, activez
**Suspendre tous les threads quand l’un s’arrête** sur la carte Java de **Paramètres →
Débogage** (désactivé par défaut). Continuer reprend alors chaque thread. Le paramètre
prend effet à la session de débogage suivante.

Pour mettre en pause ou reprendre un seul thread et laisser les autres tels quels, utilisez la
[vue Threads](/docs/debugging-threads#threads-view).

### Modifier pendant une session

Le programme en cours garde le code avec lequel il a été démarré. Quand vous modifiez un fichier
pendant une session, Editora fait correspondre les points d’arrêt et la ligne d’arrêt au code
que le programme exécute, pour qu’ils restent sur les bonnes lignes. À un arrêt dans un fichier modifié,
la barre d’état indique que le programme exécute toujours le code avec lequel il a démarré. Un
point d’arrêt sur une ligne que vous modifiez sur place, réindentez ou enveloppez dans un bloc (comme
un `if`) continue de fonctionner et de s’y arrêter ; quand vous coupez une ligne en deux, le
point d’arrêt reste sur sa première moitié. Un point d’arrêt sur une ligne ajoutée pendant
la session est conservé, et son survol indique qu’il prend effet à la
session suivante. Pour exécuter le nouveau code, redémarrez la session, ou laissez le
[remplacement de code à chaud](#hot-code-replace) charger une modification du corps d’une méthode.

### Remplacement de code à chaud

Pendant une session Java, enregistrer un fichier `.java` charge la modification dans le programme
en cours sans le redémarrer. Editora compile le projet avec le serveur de langage
Java et envoie les classes modifiées au programme. La console de débogage
et la barre d’état indiquent quelles classes ont été remplacées, ou pourquoi aucune
ne l’a été :

- le projet a des erreurs de compilation : corrigez-les et enregistrez à nouveau ;
- le programme a refusé la modification, avec sa raison. Une modification du corps d’une méthode
  peut être chargée ; une modification comme l’ajout ou la suppression d’une méthode ou d’un champ demande
  un redémarrage, et la console vous le dit ;
- pour un fichier sans Maven ni Gradle, le programme exécute un Java plus ancien que celui pour lequel le
  code a été compilé (« le programme exécute Java N, mais le code a été compilé pour
  Java M ») : choisissez le JDK du programme comme JDK par défaut dans **Paramètres → Outils
  de build**, ou redémarrez la session ;
- le serveur de langage Java n’a pas pu compiler le projet ;
- la session exécute des classes compilées avec `javac`, parce que le serveur de langage
  Java ne peut pas compiler le dossier : redémarrez la session pour exécuter vos modifications ;
- le programme exécute déjà ce code.

Une modification d’une méthode en cours d’exécution au moment où vous enregistrez est appliquée aussi. Cette méthode
continue avec son ancien code jusqu’à son retour, et son cadre dans la pile d’appels
affiche « ancien code (remplacé pendant son exécution) ». Pour l’exécuter à nouveau avec le nouveau code,
sélectionnez son cadre et utilisez **Débogage : Redémarrer le cadre**. La première méthode d’un
thread, comme `main`, n’a pas d’appelant pour la relancer, donc elle garde son ancien code
jusqu’au redémarrage du programme, et la console le dit.

Choisissez quand cela se produit avec **Appliquer les modifications du code à un programme Java en cours**
sur la carte Java de **Paramètres → Débogage** :

| Choix | Ce que fait un enregistrement |
| --- | --- |
| **À l’enregistrement** (par défaut) | charge la modification quand vous enregistrez vous-même un fichier ; l’enregistrement automatique, non |
| **Seulement avec « Débogage : Appliquer les modifications du code »** | affiche une indication dans la barre d’état ; lancez **Débogage : Appliquer les modifications du code** (`C-c C-d h`, Exécuter ▸ Débogueur) pour charger les modifications enregistrées |
| **Jamais** | rien ; Débogage : Appliquer les modifications du code indique que c’est désactivé |

Débogage : Appliquer les modifications du code ne charge que ce qui est enregistré. Quand l’onglet Java actif
a des modifications non enregistrées, la console le dit.

Le remplacement de code à chaud fonctionne aussi dans une session attachée et dans les sessions Déboguer le test et Déboguer
via l’outil de build. Là, le programme exécute les classes que votre outil de build a
compilées, donc une modification peut être refusée alors qu’une session démarrée par Editora
l’accepterait ; la console vous dit alors de redémarrer.

## Déboguer via l’outil de build

Certaines applications sont faites pour être démarrées par l’outil de build plutôt que par une simple
commande `java`. **Débogage : Déboguer via l’outil de build** (`debug.viaBuild`) lance
l’application dans une JVM suspendue via Gradle (`run` ou `bootRun`) ou, pour un projet Maven
Spring Boot, `spring-boot:run` avec un agent JDWP. Editora
surveille la sortie du build pour y trouver la bannière JDWP et attache le débogueur quand
l’application écoute. Cela complète *Déboguer la classe principale*, qui utilise le serveur
de langage ; un `main` Maven ordinaire n’a pas de mécanisme uniforme de débogage par l’outil de build, donc utilisez
*Déboguer la classe principale* dans ce cas. Deux cas sont signalés dans la barre d’état : un
`spring-boot-maven-plugin` dont la configuration définit ses propres `<jvmArguments>`
remplace l’agent de débogage qu’Editora passe, donc le lancement avertit d’emblée, et un
build toujours en cours après 45 secondes sans bannière indique que l’application a peut-être
démarré sans l’agent et renvoie vers *Déboguer la classe principale* ou vers la configuration du
plugin.

Pour [Déboguer le test](/docs/test-runner) et Déboguer via l’outil de build, avec
Maven comme avec Gradle, chaque JVM que le build démarre écoute sur un port libre, donc un
port 5005 occupé ne gêne pas. Gradle et `spring-boot:run` affichent la
bannière JDWP, qu’Editora lit pour connaître le port. Une JVM de test Maven est différente :
Surefire 3 n’affiche cette bannière qu’après l’exécution du test, donc Editora choisit
lui-même le port, le passe dans `-Dmaven.surefire.debug` et s’attache dès que
le fork écoute ; l’unique ligne « Debugger failed to attach: handshake failed »
qu’affiche la JVM est la vérification de port d’Editora, pas une erreur. Pour Gradle, Editora
passe un script d’initialisation qui ajoute l’agent de débogage à
la tâche `test`, `run` ou `bootRun`. Un build Gradle qui s’exécute sur une autre
machine utilise `--debug-jvm` et son port fixe 5005 à la place. Quand une exécution démarre
plusieurs JVM, par exemple des JVM de test forkées, Editora s’attache à chacune à son tour,
à mesure que la session précédente se termine. **Arrêter** sur
une telle session termine aussi l’exécution de tests ou de build qui a démarré la JVM, avec toutes les
JVM encore en attente.

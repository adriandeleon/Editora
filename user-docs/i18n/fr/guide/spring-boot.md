---
title: Spring Boot
description: "Autocomplétion, survol et vérifications pour les application.properties et application.yml d’un projet Spring Boot, et pour ses beans et mappings de requêtes dans les fichiers Java, grâce au serveur de langage de Spring lui-même."
source: f6dbe4fcd349
---

Dans un projet Spring Boot, `application.properties` et `application.yml` connaissent
les clés de configuration de Spring Boot, et les fichiers Java connaissent les beans
et les mappings de requêtes du projet. Vous avez l’autocomplétion pendant que vous tapez une clé, le
type, la valeur par défaut et la description de la clé au survol, et un signalement des clés et des valeurs
erronées. L’aide vient du serveur de langage Spring Boot de Spring
Tools, le même serveur que celui qu’utilisent VS Code et Eclipse. Il lit les métadonnées de configuration
de chaque bibliothèque du classpath du projet, donc il connaît aussi les clés de cette
bibliothèque.

Le reste d’un projet Spring Boot, c’est Java, Maven et Gradle : voir [Java](/docs/java)
pour son serveur de langage, l’exécution et le débogage (*Déboguer via l’outil de build* lance
`spring-boot:run` ou `bootRun`), et [Maven](/docs/maven) et
[Outils de build](/docs/build-tools) pour le build.

## Créer un projet Spring Boot

**Fichier → Nouveau projet → Nouveau projet Spring Boot…** (ou **Spring Boot : Nouveau
projet…** dans la palette de commandes, ou **Nouveau → Projet Spring Boot…** sur un dossier
de l’arborescence du projet) crée un nouveau projet avec
[Spring Initializr](https://start.spring.io), le service derrière le générateur de projets
de Spring lui-même. Le formulaire demande :

- le nom du projet, le dossier où il va, son groupe et son paquetage
  (rempli à partir du groupe et du nom tant que vous ne le changez pas). Le dossier
  part à côté du projet de la fenêtre, pas à l’intérieur ; un dossier à l’intérieur d’un projet
  est permis, et le formulaire le dit ;
- le build (Maven, ou Gradle avec le DSL Groovy ou Kotlin), le langage,
  la version de Spring Boot, la version de Java, le packaging (jar ou war) et le
  format de configuration (`.properties` ou YAML), chacun commençant sur ce que
  start.spring.io suggère ;
- les starters, regroupés par catégorie, chacun avec sa description : tapez pour
  les chercher par nom, identifiant, groupe ou description. <kbd>Enter</kbd> dans la
  recherche choisit la première correspondance (elle est mise en évidence), et <kbd>Down</kbd> descend
  dans la liste, où <kbd>Space</kbd> ou <kbd>Enter</kbd> choisit la ligne.
  Ce que vous avez choisi s’affiche sous forme de puces au-dessus de la liste : cliquez sur le × d’une puce, ou appuyez sur
  <kbd>Enter</kbd> dessus, pour la retirer. Un starter qui ne fonctionne pas avec la
  version de Spring Boot choisie n’est pas listé, et un starter que vous avez choisi est retiré quand
  vous passez à une version qu’il ne prend pas en charge : le formulaire nomme ce qu’il a
  retiré.

**Créer** (ou <kbd>Ctrl</kbd>+<kbd>Enter</kbd>, <kbd>Cmd</kbd>+<kbd>Enter</kbd>
sous macOS) télécharge le projet depuis start.spring.io, le décompresse dans le
dossier et l’ouvre dans sa propre fenêtre. Le formulaire reste ouvert pendant le téléchargement ;
en cas d’échec, la raison s’affiche dans le formulaire et tout ce que vous avez choisi est toujours
là pour réessayer. Un projet Java s’ouvre sur sa classe
d’application, avec une configuration d’exécution **Spring Boot** qui compile d’abord le projet avec
son propre wrapper Maven ou Gradle. Un projet Kotlin ou Groovy s’ouvre sur son
fichier de build, sans configuration d’exécution, et la barre d’état indique comment l’exécuter :
avec **Déboguer via l’outil de build** (`spring-boot:run` ou `bootRun`). **Créer** reste désactivé tant que le dossier
contient quelque chose, et ne remplace jamais un fichier ou un dossier qui y apparaît
entre-temps.

Ce que vous choisissez est envoyé à start.spring.io, qui crée le projet ; le formulaire
le dit. Sans connexion à start.spring.io, la commande indique qu’elle ne peut pas
le joindre et n’ouvre rien. Pour un projet issu d’un archétype Maven, utilisez plutôt
**Fichier → Nouveau projet → Nouveau projet Maven…** (voir [Maven](/docs/maven)).

### Ajouter des starters à un projet

**Spring Boot : Ajouter des starters…** dans la palette de commandes (ou **Ajouter des starters…** dans
la fenêtre d’outils Spring Boot) ajoute des starters au projet dans lequel vous êtes, comme
le *Edit Starters* d’IntelliJ IDEA :

1. Il trouve le `pom.xml`, le `build.gradle` ou le `build.gradle.kts` du projet (le
   plus proche au-dessus du fichier actif, dans un projet qui utilise Spring Boot) et
   l’ouvre.
2. Il demande à Spring Initializr les starters de la version de Spring Boot du projet,
   lue dans le build : la version de `spring-boot-starter-parent` ou de
   `spring-boot-dependencies` dans un pom, ou la version du plugin
   `org.springframework.boot` dans un build Gradle. Quand le
   fichier de build ne la nomme pas, la version vient de ce dont le build
   hérite : les poms parents d’un module (et leurs propriétés), ou, pour un sous-projet
   Gradle, le build racine, le `pluginManagement` de `settings.gradle`, le
   catalogue de versions (`gradle/libs.versions.toml`) ou `gradle.properties`. Le
   formulaire nomme le fichier où elle a été lue. Quand rien ne la nomme (un pom parent
   d’entreprise venant d’un dépôt), Editora vous demande la version plutôt
   que d’utiliser la plus récente d’Initializr, dont les starters n’existent peut-être pas dans le Spring Boot
   de votre build.
3. Le sélecteur est celui de Nouveau projet Spring Boot : les starters regroupés par catégorie avec
   leurs descriptions, une recherche où **Enter** choisit la correspondance mise en évidence et où
   **Down** descend dans la liste, et vos choix affichés sous forme de puces. Les starters que le
   build a déjà, y compris ceux qu’un build Gradle nomme via son catalogue
   de versions (`libs.spring.boot.starter.web`), sont cochés et marqués *dans le
   build*. Choisissez ceux à ajouter et choisissez **Examiner les changements**.
4. La modification s’ouvre sous forme de diff : chaque starter écrit comme Initializr l’écrit
   (portée, `optional` pour un processeur d’annotations comme Lombok, la
   version quand Spring Boot ne la gère pas), avec la BOM dont il a besoin (un
   import `dependencyManagement` dans un pom, un `mavenBom` dans Gradle, ou une
   dépendance `platform` quand le build n’applique pas le plugin
   dependency-management de Spring) et tout dépôt où il est publié. Un
   processeur d’annotations va aussi dans les `annotationProcessorPaths` d’un pom,
   puisque JDK 23 n’exécute aucun processeur qui se trouve seulement sur le class path : ajouté aux
   chemins que le pom a déjà, ou, dans un pom qui n’en a aucun, à `maven-compiler-plugin`
   comme Initializr l’écrit, avec les processeurs connus d’Initializr que le
   build a déjà (une fois des chemins définis, Maven n’exécute que les processeurs listés
   là ; le diff le dit). Le reste du build est laissé tel que vous l’avez écrit.
5. Acceptez-la et la modification va dans l’onglet du fichier de build, en une seule modification que vous
   pouvez annuler ; enregistrez le fichier pour la garder. Si le fichier a changé pendant que vous regardiez,
   rien n’est ajouté.

Initializr ne connaît que les versions de Spring Boot qu’il propose pour les nouveaux projets (4.0
et ultérieures sur start.spring.io, au moment où ces lignes sont écrites). Pour un projet plus ancien,
comme un projet Spring Boot 3, une carte indique quelles versions cet Initializr
sert et ce que vous pouvez faire : ajouter les starters à la main, passer le build à une
version qu’il sert, ou utiliser un Initializr qui sert encore la vôtre (**Spring
Boot : Définir l’URL d’Initializr…**).

### L’Initializr de votre entreprise

Si votre entreprise fait tourner son propre Spring Initializr, avec ses propres starters et
valeurs par défaut, indiquez son adresse dans **Paramètres → Outils de build → Maven → URL de Spring
Initializr** (ou lancez **Spring Boot : Définir l’URL d’Initializr…** dans la palette
de commandes), par exemple `https://start.example.com`. Le Nouveau projet Spring Boot
suivant lit alors cet Initializr, crée le projet avec lui, et le nomme
dans le formulaire et dans la barre d’état. Videz le champ pour revenir à
start.spring.io.

L’adresse doit utiliser `https`, ou `http` vers cet ordinateur (`http://localhost:8080`,
pour un Initializr que vous faites tourner vous-même), puisque le projet qu’il envoie est ouvert et
son wrapper de build exécuté. Une autre adresse n’est pas utilisée : le champ des Paramètres devient rouge
et dit pourquoi, et la commande le dit dans la barre d’état. Ce qu’un Initializr
propose est relu au bout d’une heure, donc une version qu’il abandonne cesse d’être proposée
sans redémarrage. Pour la même raison, un import de paramètres laisse
l’adresse que vous avez, et un agent IA connecté via MCP ne peut pas la changer.

## Quels fichiers

Un fichier va au serveur Spring Boot quand ces deux conditions sont réunies :

- Son nom est un nom de Spring Boot : `application.properties`, `application.yml` ou
  `application.yaml`, le `application-<profile>.properties` ou
  `.yml` d’un profil, ou un fichier `bootstrap` des mêmes formes.
- Il appartient à un projet Spring Boot : un `pom.xml`, `build.gradle` ou
  `build.gradle.kts` dans son dossier ou dans un dossier au-dessus (jusqu’à la
  racine du dépôt) utilise Spring Boot comme parent, comme BOM, via un starter ou via son
  plugin Gradle. Un module dont le parent Spring Boot est déclaré par le build
  au-dessus compte, et un build Gradle qui prend Spring Boot dans un
  catalogue de versions aussi (`alias(libs.plugins.spring.boot)` ou
  `libs.spring.boot.starter.web`, depuis `gradle/libs.versions.toml`).

Un fichier du même nom dans un projet Quarkus, Micronaut ou Java ordinaire reste
là où il était : `.properties` avec la coloration seulement, `.yml` sur le serveur YAML.
De même pour un fichier Spring Boot tant que le serveur Spring Boot n’est pas installé ou est
désactivé.

Le fichier garde sa propre coloration, ses replis et sa Structure. Seul son serveur de
langage change : un `.yml` Spring Boot est servi par le serveur Spring Boot
au lieu du serveur YAML, comme dans VS Code.

## Installer le serveur

Le serveur est un unique programme Java, d’environ 98 Mo, téléchargé depuis
`cdn.spring.io` de Spring et vérifié par rapport au hachage qu’attend Editora. Installez-le depuis
le bandeau du premier fichier de configuration Spring Boot que vous ouvrez, depuis sa
carte Paramètres → LSP (**Spring Boot**), ou avec **Installer : Serveur de langage…**.
Il n’a pas de commande tant qu’il n’est pas installé. L’installateur définit sa commande comme
`java … -jar` avec le jar téléchargé. Editora le lance avec le JDK choisi pour
Maven, Gradle et l’exécution, qui doit être Java 21 ou plus récent.

Le serveur démarre quand vous ouvrez le premier fichier de configuration Spring Boot ou le premier fichier
Java d’un projet, pas avant. Il met quelques secondes, et environ un demi-gigaoctet de
mémoire pendant qu’il tourne. Un projet qui n’est pas un projet Spring Boot ne le démarre jamais.
[Doctor](/docs/doctor) attend le serveur tant qu’un fichier de configuration Spring Boot
est ouvert.

## Ce qu’il fait

- **Autocomplétion** des clés (tapez `server.` pour chaque clé en dessous), et en YAML
  du niveau suivant d’une clé.
- **Survol** d’une clé : son type, sa valeur par défaut et sa description.
- **Vérifications**, signalées pendant que vous tapez :
  - une clé qu’aucune bibliothèque du classpath ne définit, avec la vraie clé la plus proche
    quand il y en a une (*Did you mean `server.port`?*) ;
  - une valeur du mauvais type (`server.port=eighty`) ;
  - la même clé définie deux fois dans un fichier ;
  - du YAML qui n’a pas la forme que devrait avoir la valeur d’une clé.

Les dépendances du projet doivent être téléchargées pour que le serveur connaisse leurs
clés : compilez le projet une fois, ou laissez le serveur les résoudre à son démarrage.
Une clé qui vient de votre propre classe `@ConfigurationProperties` est connue une fois
le projet compilé avec le processeur de configuration de Spring Boot.

## Dans les fichiers Java

Les fichiers `.java` d’un projet Spring Boot gardent jdtls comme serveur de langage (voir
[Java](/docs/java)), et le serveur Spring Boot les sert aussi, à côté de lui :

- **Autocomplétion des clés de configuration** dans `@Value("${…}")` : tapez
  `@Value("${server.` pour chaque clé sous `server.`.
- **Beans et mappings de requêtes dans Aller au symbole dans l’espace de travail** : cherchez `@/`
  pour lister chaque mapping de requête (`@/orders -- GET`), et `@+` pour lister chaque
  bean, chacun avec son stéréotype (`@RestController`, `@Service`, …). En choisir
  un ouvre sa déclaration.
- **Les vérifications propres à Spring Boot** sur le code Java, quand il en signale, s’affichent à côté de
  celles de jdtls dans l’éditeur et dans Problèmes.
- **Survol** : ce que le serveur Spring Boot dit d’un symbole suit ce que jdtls
  en dit, sous une ligne.
- **Marques dans la gouttière** : une feuille verte à côté de la déclaration de chaque bean (une
  classe `@Service`, `@Component`, `@Configuration`…, ou une méthode `@Bean`), et
  un globe bleu à côté de chaque mapping de requête. Survolez-en une pour savoir ce que c’est. Cliquez sur une
  feuille pour choisir où le bean est injecté ou ce qu’il injecte, et y aller ;
  cliquez sur un globe pour ajouter une requête pour le mapping au
  [Client HTTP](/docs/http-client). Les marques viennent de l’index du serveur
  Spring Boot, donc elles s’affichent une fois qu’il tourne pour le projet, et le suivent
  à chaque enregistrement. La marque d’une extension sur la même ligne s’affiche à la place.
- **Pas de « 0 references » sur les points d’entrée de Spring** : Spring appelle lui-même le
  `main` de l’application, les méthodes de mapping de requête, `@Bean`, `@EventListener` et
  `@Scheduled`, et ses classes stéréotypées, donc le
  « 0 references » de jdtls au-dessus d’elles est masqué. Un nombre supérieur à zéro s’affiche toujours.

Tout le reste (aller à la définition, références, renommage, corrections rapides, formatage,
le plan de Structure) reste du seul ressort de jdtls. La réponse du serveur Spring Boot à une
autocomplétion est attendue un instant au plus : une réponse lente ne retient jamais les
éléments de jdtls.

## Passer au dernier correctif

Dans le `pom.xml` d’un projet Maven, quand une version corrective plus récente de la version de
Spring Boot du projet est sortie (3.5.3 → 3.5.16, par exemple), le serveur Spring Boot le
dit sur la ligne du `<version>` du parent : **Mettre Spring Boot à jour vers 3.5.16…**.

Cliquez dessus, et le serveur calcule la modification : chaque version
`org.springframework.boot` du pom, celle du parent et toutes celles que vous avez écrites
vous-même, passée à cette version (il utilise OpenRewrite, comme Spring Tools dans
VS Code et Eclipse). La modification s’ouvre dans un onglet sous forme de diff du pom, avec un
lien vers les notes de version :

- **Accepter** l’applique au `pom.xml` ouvert, en une seule étape que vous pouvez annuler. Enregistrez
  le pom pour que le build l’utilise.
- **Modifier** vous permet de changer d’abord le texte proposé ; **Accepter** applique alors
  le vôtre.
- **Refuser**, ou fermer l’onglet, ne change rien.

La proposition vient du serveur Spring Boot. Avec un serveur de langage XML
(lemminx) installé, il tourne à côté de lui sur le pom ; sans lui, le serveur Spring Boot
sert le pom seul, donc la proposition s’affiche quand même.

Rien n’est appliqué sans cette revue. La proposition suit le texte du pom : une fois
qu’il nomme le dernier correctif, la ligne ne dit plus rien. Seules les versions correctives sont
proposées (une nouvelle version mineure ou majeure demande plus qu’un changement de version), et
seulement pour les projets Maven ; pour les autres versions, **Maven : Mettre à jour les versions des dépendances et
des plugins…** liste ce qui est plus récent.

## Exécuter une application Spring Boot

Une configuration d’exécution **Application Spring Boot** exécute le `main` d’une application Spring Boot
comme le fait une configuration de classe principale Java : Exécuter, Déboguer, le
sélecteur de la barre d’outils, les étapes avant le lancement et les déploiements fonctionnent tous de la même façon. Les
données en direct (ci-dessous) viennent avec Exécuter et Réexécuter ; une application démarrée avec Déboguer tourne avec les mêmes
options mais n’est pas connectée. Elle ajoute, sous **Classe principale** :

- **Profils** : les profils à activer, comme `dev, local`. Ils sont passés
  sous la forme `--spring.profiles.active=dev,local`, avant les arguments du programme. Un
  `--spring.profiles.active=…` à vous dans les arguments du programme ajoute ses
  profils à ceux-ci : Spring Boot réunit les deux. Vide, le profil par défaut
  s’exécute. **Parcourir…** liste les profils pour lesquels le projet a des fichiers
  (`application-<profile>.properties`, `.yml` ou `.yaml`) : choisissez-en un pour l’ajouter,
  ou choisissez-le à nouveau pour le retirer.
- **Données en direct** (activé sauf si vous le décochez) : l’application démarre avec JMX activé et
  ses endpoints actuator lisibles via JMX (pas via HTTP), nommés d’après son
  projet. C’est ce qui permet au serveur Spring Boot de lire les beans,
  les mappings et l’environnement d’une application en cours. Chacune de ces options que vous définissez vous-même dans **Arguments
  de la JVM** est gardée telle que vous l’avez définie. Décoché, l’application tourne sans aucune d’elles
  et n’est pas connectée.

Quand un projet Spring Boot s’ouvre sans aucune configuration d’exécution, Editora
en crée une pour sa classe `@SpringBootApplication` (dans le projet, ou dans un
module un ou deux dossiers plus bas) et le dit dans la barre d’état. Il ne le fait
qu’une fois par projet : supprimez-la, et elle n’est pas recréée. Un projet qui partage
ses configurations dans `.editora/run-configurations.json` n’en reçoit aucune.

**Exécuter : Enregistrer la configuration…** (`run.saveConfig`) sur une classe annotée
`@SpringBootApplication` crée une configuration Application Spring Boot. Dans la
fenêtre Configurations d’exécution d’un projet Spring Boot, **Ajouter** en crée une aussi.

Les données en direct ont besoin de l’actuator (`spring-boot-starter-actuator`) dans le
build du projet. Sans lui, l’application tourne comme d’habitude, et l’onglet Application en cours le dit
aussitôt, avec **Ajouter l’actuator** : il ajoute le starter au `pom.xml` du projet
(ou au bloc `dependencies` de premier niveau de son build Gradle) dans l’éditeur,
comme une modification que vous pouvez annuler. Enregistrez le fichier et relancez l’application. Un build Gradle
sans un tel bloc reçoit à la place la ligne à ajouter.

### Les données en direct de l’application en cours

Pendant que l’application d’une configuration d’exécution Application Spring Boot tourne, l’onglet
**Application en cours** de la fenêtre d’outils Spring Boot montre ce que l’application dit d’elle-même :

- **Mappings de requêtes** : chaque mapping avec ses méthodes sous forme de badges, comme dans
  l’onglet Structure, et la méthode qui le traite, ceux de l’application d’abord, puis ceux de Spring (comme `/error`), puis ceux de
  l’actuator. **Enter** ou un double-clic ouvre la source du gestionnaire (via
  la ligne de l’onglet Structure pour le même mapping). Le menu de ligne d’un mapping a
  **Ouvrir** et **Nouvelle requête HTTP**, comme dans l’onglet Structure.
- **Beans** : chaque bean que l’application a créé, les siens d’abord.
- **Environnement** : chaque propriété et sa provenance. Spring Boot masque
  les valeurs (`******`) sauf si l’application les montre. Pour les voir pendant que vous travaillez,
  définissez `management.endpoint.env.show-values=always` dans un profil que vous exécutez, jamais
  en production.

Pendant qu’elle tourne, les fichiers Java de l’application montrent des **notes en direct** après leurs lignes, comme
le font les lentilles de code, même avec les lentilles de code désactivées :

- Sur un bean, ce à quoi il est relié : `→ OrderController` (ce bean y est
  injecté) ou `← OrderService` (celui-ci est injecté ici). Cliquez dessus pour voir le
  survol de l’application en cours pour lui, avec les détails.
- Sur un mapping de requête, son URL dans l’application en cours, comme
  `http://127.0.0.1:8080/orders`. Cliquez dessus pour l’ouvrir dans le navigateur.

Les notes disparaissent quand l’application s’arrête.

Tant qu’aucune application démarrée par Editora ne tourne, l’onglet propose **Exécuter l’app Spring Boot** : il
exécute la configuration Application Spring Boot du projet, ou en crée d’abord une quand le
projet n’en a pas.

L’onglet se connecte quand l’application démarre, et la lâche quand elle se termine. Cela prend
quelques secondes après le lancement, pendant que l’application démarre : l’onglet le dit. Pour trouver
l’application, le serveur Spring Boot regarde les processus Java de votre propre utilisateur
(via l’API d’attachement du JDK) et ne se connecte qu’à celui qu’Editora a démarré. Il
lit les données en direct d’une application démarrée depuis la console Exécuter. Une application lancée dans un
onglet du Terminal ou sur un déploiement n’est pas connectée.

## La fenêtre d’outils Spring Boot

**Fenêtre d’outils : Spring Boot** (`tool.springBoot`, aussi dans le menu **Fenêtre**)
montre le projet tel que le serveur Spring
Boot le voit. Son bouton est sur la barre latérale droite quand le projet de la fenêtre
est un projet Spring Boot (son propre `pom.xml` ou build Gradle utilise Spring
Boot, ou, pour un build multi-module, celui de l’un de ses modules), et nulle part
ailleurs.

- Le **projet**, ses **paquetages**, et dans chacun les groupes que le serveur trouve :
  **Request Mappings**, **Configuration classes**, **Controllers**,
  **Services**, **Repositories** et les autres stéréotypes Spring, chacun listant
  ses classes et ses méthodes, avec une icône pour chaque sorte. Request Mappings s’ouvre
  déplié, chaque mapping avec un badge pour sa méthode HTTP.
- **Filtrer les lignes** (au-dessus de l’arbre) réduit les lignes à celles dont le texte contient
  ce que vous tapez, avec les lignes qui les contiennent. Videz-le pour retrouver l’arbre
  replié comme vous l’aviez.
- **Double-cliquez** sur une ligne, ou appuyez sur **Enter** dessus, pour ouvrir sa source à cette
  ligne.
- Sur un mapping de requête (une ligne comme `@/orders -- GET`), **Nouvelle requête HTTP**
  (le bouton de requête de la barre d’outils, ou le menu contextuel de la ligne) ajoute une requête pour lui au
  [Client HTTP](/docs/http-client) : au fichier `.http` que vous avez ouvert, sinon à
  un nouvel onglet `requests.http`. Elle va vers `http://localhost:<port>`. Pendant que
  l’application que vous avez démarrée depuis une configuration d’exécution Spring Boot tourne, le port est
  celui que son serveur web dit avoir pris dans la console Exécuter (*Tomcat started on port
  8081*), donc le fichier d’un profil, un argument `--server.port` et un port aléatoire
  (`server.port=0`) sont tous justes. Sinon, c’est le port que l’application obtiendrait
  de la configuration d’exécution Spring Boot de la fenêtre (celle sélectionnée, sinon la
  première) : un argument `--server.port`, une option `-Dserver.port` ou une variable
  `SERVER_PORT` (la sienne, ou une que l’environnement d’Editora transmet), sinon le `server.port` du projet pour les
  profils qu’elle active (son champ Profils, un argument `--spring.profiles.active`,
  une option `-D` ou `SPRING_PROFILES_ACTIVE` ; sans aucun, le
  `spring.profiles.active` de `application.properties` ou `.yml` ; sans rien du
  tout, `default`). Les profils inclus (`spring.profiles.include`, ou les mêmes
  argument, option ou variable) passent avant les profils actifs, et chaque profil
  amène les membres de son groupe (`spring.profiles.group.<name>`) juste après lui.
  Comme dans Spring Boot, le fichier `application-<profile>` d’un profil l’emporte sur `application`, le dernier
  profil l’emporte sur le premier, un fichier dans `config/` l’emporte sur celui d’à côté,
  `.properties` l’emporte sur YAML, et un document d’un fichier multi-documents ne compte que
  pour les profils que nomme son `spring.config.activate.on-profile`. Un
  espace réservé comme `${PORT:8081}` est résolu comme le ferait Spring Boot : à partir
  des arguments, des options `-D` et des variables de la configuration (ou de
  l’environnement dont l’application hérite là où elle tourne), puis à partir des propriétés propres aux fichiers
  de configuration, puis de sa valeur par défaut. L’endroit où elle tourne décide de cet
  environnement : cet ordinateur pour un projet local ; l’hôte d’un projet
  distant ; et, pour une configuration qui tourne sur un déploiement, l’hôte de ce
  déploiement, lu seulement pendant qu’une connexion vers lui est ouverte (Editora ne
  se connecte jamais rien que pour cela, et n’utilise pas à la place les variables de cet ordinateur). 8080 quand rien
  ne fixe de port. Un `POST`, `PUT` ou `PATCH`
  reçoit un corps JSON à remplir, et une variable de chemin comme `{id}` est laissée à
  remplacer par vous.
- **Actualiser** (la flèche de la barre d’outils), ou **Spring Boot : Actualiser la structure**
  (`springBoot.refresh`), interroge à nouveau le serveur pour l’onglet où vous êtes. Vous en avez rarement besoin : quand vous enregistrez un fichier Java, la
  fenêtre interroge à nouveau d’elle-même, en gardant l’arbre comme vous l’avez laissé (replis,
  sélection, défilement) jusqu’à l’arrivée de la nouvelle structure.

La fenêtre montre le projet du fichier que vous avez ouvert (un module, dans un
build multi-module), sinon le projet de la fenêtre. Elle démarre le serveur Spring Boot
pour le projet quand il ne tourne pas encore. Dans un build multi-module, un seul
serveur, sur la racine du build, sert chaque module : la fenêtre d’outils, les fichiers
de configuration des modules et leurs fichiers Java lui parlent tous. Une deuxième fenêtre sur le
même projet rejoint ce serveur, comme elle rejoint jdtls, plutôt que d’en démarrer un autre ;
les notes en direct de l’application en cours s’affichent dans chaque fenêtre où le fichier est ouvert. Quand elle ne peut pas, elle dit
pourquoi : le projet n’est pas un projet Spring Boot, le serveur est désactivé ou n’est pas
installé (avec **Installer**), ou le dossier n’est pas approuvé.

## Sur la Carte du projet

Dans un projet Spring Boot, la [Carte du projet](/docs/project-map-code#spring-beans-on-the-map)
marque d’un petit point vert les fichiers qui déclarent des beans Spring, et sa
puce **Spring** les met en évidence. Avec **Afficher les dépendances de la sélection** activé,
sélectionner un fichier teinte aussi les fichiers auxquels ses beans sont reliés, et les fichiers
dont les beans l’injectent. Spring relie les beans par type, donc un contrôleur qui injecte
une interface `OrderService` est montré utilisant son `OrderServiceImpl`, sans
import entre les deux.

La Carte lit cela dans l’index des sources du serveur Spring Boot, donc
l’application n’a pas besoin de tourner. Elle n’interroge qu’un serveur qui tourne déjà pour le
projet, comme c’est le cas dès qu’un fichier Java du projet est ouvert, et interroge à nouveau chaque
fois que l’index du projet du serveur change, comme après l’enregistrement d’un
fichier Java. Une fenêtre d’outils Spring Boot ouverte montre alors aussi la nouvelle structure.
Tant que le serveur tourne mais n’a pas encore indexé le projet, la puce **Spring**
s’affiche estompée et indique qu’elle attend l’index.

## Pour les agents : spring_beans, spring_mappings, spring_live

Trois outils en lecture seule permettent à un agent de répondre aux questions sur Spring sans lire
chaque fichier. Ce sont à la fois des [outils MCP](/docs/mcp) et des outils de
l’[agent Editora](/docs/ai) :

- **spring_beans** liste les beans du projet d’après l’index du serveur : pour chaque
  bean, son stéréotype, son type et son fichier, ce qu’il injecte et à quel bean chaque
  injection est reliée, les beans qui l’injectent, et ses mappings de requêtes.
  Une injection reliée à aucun bean du projet est un `@Value`, un bean que Spring
  Boot configure lui-même, ou un bean manquant, ce qui répond à « pourquoi ce bean
  n’est-il pas injecté ? ».
- **spring_mappings** liste les mappings de requêtes : méthode, chemin, gestionnaire et
  emplacement. Il répond à « quel endpoint traite `/orders` ? ».
- **spring_live** lit les mappings de requêtes, les noms des beans ou
  l’environnement de l’application en cours, comme le fait l’[onglet Application en cours](#the-running-apps-live-data). Ses
  valeurs de propriétés sont masquées comme l’actuator les masque.

Les deux premiers travaillent sur le projet du fichier actif, sinon sur le projet de la
fenêtre, et démarrent le serveur Spring Boot s’il ne tourne pas. La première
réponse peut prendre une minute pendant que le serveur indexe le projet.

## Convertir entre .properties et YAML

Avec un `application.properties` ouvert, **Outils → Spring Boot → Convertir
.properties en YAML**, ou **Spring Boot : Convertir .properties en
YAML** (`springBoot.propertiesToYaml`) le transforme en `application.yml`, avec les
mêmes paramètres : le texte du fichier devient le YAML et le fichier est renommé. **Spring
Boot : Convertir YAML en .properties** (`springBoot.yamlToProperties`) fait
l’inverse. Chacune n’est proposée que lorsqu’un fichier du type à partir duquel elle convertit est
actif. La conversion est celle du serveur Spring Boot, comme dans VS Code et Eclipse,
et c’est une seule modification : **Annuler** la reprend.

- Les commentaires ne survivent pas à la conversion. Le nouveau fichier commence par un commentaire qui
  le dit, et liste tout ce que la conversion a dû changer d’autre. Un exemple : une
  clé définie deux fois devient une liste des deux valeurs.
- Le fichier d’un profil garde son nom : `application-dev.properties` devient
  `application-dev.yml`.
- La conversion s’arrête, et le dit, quand un fichier du nouveau nom existe déjà.

## Confiance

Pour connaître le classpath, le serveur construit le modèle Maven du projet, ou son
modèle Gradle, ce qui exécute les scripts de build Gradle. Dans un dossier que vous n’avez pas
[approuvé](/docs/trusted-folders), un fichier de configuration Spring Boot reste sur le
serveur de son langage ordinaire, et un fichier Java sur jdtls seul, jusqu’à ce que vous approuviez le
dossier (voir
[Serveurs qui chargent le build d’un projet](/docs/lsp#servers-that-load-a-projects-build)).

## Paramètres

**Paramètres → LSP → Spring Boot** active ou désactive le serveur, et contient sa
commande. Le désactiver renvoie les fichiers de configuration Spring Boot vers le serveur de leur
langage ordinaire, et laisse les fichiers Java au seul jdtls.

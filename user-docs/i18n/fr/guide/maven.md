---
title: Maven
description: "La fenêtre d’outils Maven : ce que lit l’arborescence, les profils, les modules, tous les objectifs des plugins, le menu Build et la console Sortie, les nouveaux projets Maven et la mise à jour des versions."
source: 44eb6b318416
---

Fait partie de [Outils de build](/docs/build-tools).

![La fenêtre d’outils Maven à côté d’un pom.xml ouvert : une barre d’outils, la racine du build marquée Approuvé, un champ de recherche, les phases du cycle de vie de clean à deploy, et les profils du projet](/screenshots/docs/maven.png "La fenêtre d’outils Maven liste les phases du cycle de vie et les profils que déclare le pom.")

## Ce que lit l’arborescence

L’arborescence est construite à partir du `pom.xml` le plus proche **fusionné avec la chaîne de `<parent>`
trouvée à côté sur le disque**, suivie à travers `<relativePath>` (par défaut, pour Maven,
`../pom.xml`) tant que le fichier se trouve dans le projet ouvert et que ses
coordonnées sont celles que nomme l’enfant. Dans la disposition multi-module habituelle, les
profils, les plugins et `<pluginManagement>` sont déclarés une seule fois dans le parent, si bien
que l’arborescence d’un module porte les profils et les plugins de son parent, qu’une entrée
`pluginManagement` reçoit un groupe d’objectifs intitulé *(géré)*, et qu’une version de plugin
écrite sous la forme `${property}` est résolue par les propriétés fusionnées : la
liste des objectifs est donc lue à partir de la version que le build exécute. Ce n’est pas un
pom effectif : rien n’est lu depuis un dépôt, et un parent qui n’est pas sur le
disque dans le projet n’apporte rien.

Une exécution liée qui a son propre identifiant s’exécute sous la forme `prefix:goal@id`, si bien qu’un plugin
lié deux fois exécute l’exécution que vous avez choisie, pas les deux. Un pom qui ne s’analyse pas
garde la section **Cycle de vie**, pour que `clean` ou `compile` s’exécutent toujours, et affiche
l’erreur d’analyse sous l’arborescence avec un lien **Ouvrir pom.xml**. **Exécuter** dans la
mini barre d’outils est grisé tant qu’aucune ligne de tâche n’est sélectionnée et pendant qu’un build tourne.
En [mode interface simple](/docs/workspace-layout#focus-modes), les outils de build sont désactivés, et
une commande de build le signale.

## Profils

Chaque `<profile>` est une bascule **à trois états**. Le premier clic l’active
(`-Pid`) ; le deuxième le désactive même si Maven l’activerait de lui-même
(`-P!id`) ; le troisième le laisse tel que le dit le pom. La ligne d’un profil indique pourquoi Maven
l’activerait sans `-P` : *actif sauf si un autre profil l’est*
(`activeByDefault`), ou sa condition `<activation>` (`jdk [17,)`, `os linux`,
`property env.CI`, `file exists src/main/native`). Un profil que votre
`~/.m2/settings.xml` liste sous `<activeProfiles>` est affiché coché et
verrouillé : il est actif quoi que dise la ligne de commande. L’arborescence et le
menu *Afficher les actions* partagent un même ensemble de profils cochés par racine de build, et
chaque tâche de cette racine les emporte.

## Projets sous la racine

Un projet dont les fichiers de build se trouvent un ou deux dossiers sous la racine (un sous-dossier
`java/`, un dépôt qui contient plusieurs petits builds) les liste dans une
section **Projets** en haut de l’arborescence. En choisir un en fait la racine du build
jusqu’à ce que vous passiez à un fichier d’un autre ; le projet actuel est marqué
*(actuel)*. La détection ne remonte jamais au-dessus du dossier que vous avez ouvert, si bien qu’un projet
ouvert à l’intérieur d’un module ne construit jamais le pom situé au-dessus.

## Tous les objectifs d’un plugin

Une lecture littérale de `pom.xml` ne peut montrer qu’un objectif écrit dans une
`<execution>` explicite. Un plugin déclaré pour une **invocation directe**, comme
javafx-maven-plugin, spring-boot-maven-plugin ou exec-maven-plugin, ne porte que
`<configuration>` et aucune exécution : cette lecture ne lui donne donc aucune ligne, et
`javafx:run` ne serait accessible qu’en le tapant dans *Exécuter personnalisé…*.

Chaque plugin reçoit donc une **section repliée qui liste tous les objectifs qu’il propose**,
lus dans le propre descripteur du plugin, avec la description de chaque objectif (sans son
balisage Javadoc) en info-bulle. Comme les objectifs viennent du
descripteur et non d’une table intégrée d’objectifs bien connus, la section
couvre tous les plugins de votre pom. L’info-bulle du groupe nomme la version
qu’il a lue ; quand le pom ne fixe aucune version qu’Editora sache lire, elle indique que les objectifs sont
ceux de la version installée la plus récente et que le build peut en exécuter une autre.

La section *Extensions* à plat et ces groupes par plugin se recoupent à dessein et
répondent à des questions différentes : la section à plat dit *ce que ce build exécute* (avec la
phase et l’identifiant d’exécution dans son info-bulle), un groupe dit *ce que ce plugin peut exécuter*.

Elle lit **uniquement votre dépôt local, jamais le réseau** : ouvrir un projet
ne télécharge donc jamais rien, et un plugin que vous n’avez pas téléchargé n’apporte
rien. Les résultats sont mis en cache, car la détection se relance à chaque enregistrement et à chaque changement
d’onglet. Un objectif d’un plugin déclaré uniquement dans un profil n’est pas
listé, même quand ce profil est coché.

## Construire un module depuis la racine de son réacteur

Dans un projet multi-module, la fenêtre d’outils Maven d’un module commence par une
section **Réacteur** qui contient une seule bascule, *Construire depuis \<racine\> (-pl \<module\> -am)*.
Quand elle est activée, chaque tâche s’exécute depuis la racine du réacteur sous la forme
`mvn -f <root>/pom.xml -pl <module> -am <task>`, si bien que `compile` ou `test` dans un
module qui dépend d’un module voisin construit aussi ce voisin, au lieu d’échouer avec
« Could not find artifact » tant que le voisin n’est pas installé. La bascule n’est proposée que si le pom racine
liste le module et que la racine se trouve dans le projet ouvert ; un projet de premier niveau
n’a pas de section Réacteur.

## Exécuter personnalisé… et Répéter la dernière exécution

**Exécuter personnalisé…** (`maven.runCustom`) accepte une chaîne d’objectifs libre. L’invite
commence par la dernière chaîne que vous avez exécutée, les guillemets regroupent un argument (`"a b"` n’en fait
qu’un), et elle indique quelles bascules cochées (profils, le choix du réacteur) elle
n’ajoutera *pas*, pour que vous les tapiez quand vous les voulez. Chaque projet garde un
**historique** des chaînes qu’il a exécutées, affiché sous forme de lignes **Récents** en haut du
menu *Afficher les actions*. **Répéter la dernière exécution** (`maven.rerunLast`) répète la dernière
invocation avec la même racine, la même tâche et les mêmes bascules, et la ligne d’état nomme
le dossier où elle s’exécute quand ce n’est pas celui du fichier actif.

## Le menu Build et les touches

Le sous-menu **Exécuter ▸ Build** contient *Afficher les actions*, *Exécuter un objectif personnalisé…*,
*Répéter la dernière exécution*, *Arrêter* et *Actualiser le pom.xml*, puis les fenêtres d’outils Maven et
Sortie, pour qu’on puisse les atteindre depuis le menu aussi bien que depuis la barre latérale et la
palette.
**Répéter la dernière exécution** n’a de touche par défaut dans aucun jeu de raccourcis. Le jeu IntelliJ lie la
fenêtre Sortie à `Alt+Shift+B` (`⌥⇧B`), comme le fait IntelliJ IDEA ; les autres
jeux ne lient rien par défaut, et toute commande `maven.*` peut être liée
dans [Clavier et raccourcis](/docs/keymaps).

## La console Sortie

L’onglet Maven de la console Sortie colore les lignes `[ERROR]`, `[WARNING]`,
`BUILD SUCCESS` et `BUILD FAILURE` sous tous les thèmes de l’éditeur (et, dans n’importe quel onglet, l’horodatage,
le niveau, le thread, le logger, les exceptions et les cadres de pile d’une ligne de journal), et un emplacement
du compilateur comme `App.java:[5,18]` est un lien qui ouvre le fichier à cette ligne et
cette colonne, comme le faisaient déjà les lignes de trace de pile. Son en-tête a quatre commandes
à côté d’Arrêter et d’Effacer :

- **Rechercher** (la loupe, ou la touche de recherche de l’éditeur quand la console a
  le focus) ouvre une barre de recherche sur la sortie. Chaque occurrence est surlignée tant que la
  barre est ouverte, l’actuelle plus fortement, et la sortie qui arrive entre-temps
  est surlignée et comptée elle aussi.
- **Filtrer** (l’entonnoir, ou *Sortie : Filtrer*, `buildOutput.filter`) n’affiche que
  les lignes d’un niveau donné et au-dessus, ou celles qui correspondent à un motif, comme la
  [visionneuse de journaux](/docs/log-viewer) filtre un journal. Une trace de pile reste avec sa
  ligne ERROR, et la nouvelle sortie est filtrée à son arrivée.
- **Exécution précédente** garde l’exécution d’avant celle-ci derrière une bascule, pour qu’un échec
  puisse être comparé avec le build d’avant sans relancer ; Effacer la supprime.
  Les boutons de l’en-tête sont aussi des commandes : *Sortie : Vider la sortie*
  (`buildOutput.clear`), *Sortie : Afficher l’exécution précédente* (`buildOutput.previousRun`)
  et *Sortie : Arrêter la tâche de la sortie* (`buildOutput.stop`).
- **Enregistrer la sortie…** écrit la console dans un fichier (`maven-output.txt` est
  proposé).
- **Arrêter** met fin au build, et l’en-tête de la console, la barre d’état et Résultats des tests
  indiquent alors **Arrêté**, et non un code de sortie ou « Échec de l’exécution ».

Lancer une tâche pendant qu’une autre tourne demande **Arrêter et lancer** : la nouvelle tâche démarre
une fois que le build arrêté s’est terminé. La console garde les 200 000 caractères les plus récents
et indique en haut quand elle a supprimé une sortie plus ancienne.

## Le sous-menu Maven

Un sous-menu **Maven** apparaît partout où il y a un pom sous la main : sur un `pom.xml` dans le
menu contextuel de l’éditeur, et sur un dossier ou une ligne `pom.xml` de l’arborescence
Projet. Il contient **Mettre à jour les versions des dépendances et des plugins…**, **Afficher les actions** et **Exécuter un objectif personnalisé…**, et
chacun agit sur le pom sur lequel il a été ouvert : faites un clic droit sur `moduleB/pom.xml` (ou sur son
dossier) et ils lisent, listent et exécutent ce module, pas celui où se trouve l’onglet
d’éditeur actif. Quand ce dossier n’est pas celui de l’onglet actif, la ligne d’état le nomme.
*Répéter la dernière exécution* et *Arrêter* valent pour toute la fenêtre : ils ne figurent donc pas dans le sous-menu ; la
palette et la fenêtre d’outils les gardent. Dans le sous-menu, les entrées perdent
leur préfixe « Maven : », puisque le sous-menu le dit déjà.

Un même constructeur sert les trois surfaces, qui proposent donc toujours les mêmes actions.
Il ne propose rien quand Maven est désactivé, quand il n’y a pas de pom au-dessus du dossier, ou sur
un fichier qui n’est pas lui-même un `pom.xml`.

## Nouveau projet Maven

**Maven : Nouveau projet Maven…** (`maven.newProject`) crée un projet à partir d’un
archétype et l’ouvre dans sa propre fenêtre. Il se trouve dans le menu Fichier (**Nouveau projet ▸
Nouveau projet Maven…**), dans le sous-menu **Nouveau ▸** de l’arborescence Projet sur un dossier, et dans la palette, où
**Maven : Nouveau projet Maven dans le dossier…** (`maven.newProjectHere`) demande d’abord le dossier
parent. Il exécute votre propre Maven (la commande personnalisée, sinon `mvn` dans votre
`PATH`), jamais un wrapper trouvé dans le dossier cible, et le signale avant l’ouverture de
l’assistant quand il n’y en a aucun. Ce Maven s’exécute sur le **JDK par défaut** choisi
sous Outils de build, et pendant la génération la fenêtre Sortie s’ouvre sur un onglet **Nouveau
projet** et une tâche d’arrière-plan s’affiche dans la barre d’état.

Le sélecteur d’archétypes commence par une **liste sélectionnée de huit** archétypes qui se génèrent et
se construisent sur un JDK actuel : `maven-archetype-quickstart`, `-webapp`,
`-simple`, `-site` et `-plugin` (1.5) d’Apache, `javafx-archetype-simple` et
`javafx-archetype-fxml` d’OpenJFX, et `camel-archetype-java` d’Apache Camel. En dessous,
**Archétype personnalisé…** accepte un `groupId:artifactId:version`, et **Charger le catalogue
complet…** télécharge le catalogue de Maven Central. Ce fichier fait environ 18 Mo et liste
toutes les versions publiées de tous les archétypes ; Editora le lit en flux pour en tirer une ligne par
archétype à sa version la plus récente (environ 3 800 lignes) et met le résultat en cache dans
`~/.editora/cache/archetype-catalog.json` pendant un jour, après quoi le chargement suivant
demande à Central si le fichier a changé avant de le télécharger à nouveau. Un téléchargement qui
échoue se rabat sur les lignes en cache, ou sur la liste sélectionnée, en affichant
l’erreur. Chaque ligne se lit `groupId:artifactId:version — description`, la saisie
filtre sur les deux, et là où le catalogue liste un archétype de la liste sélectionnée, la version
fixée par la liste l’emporte. Un archétype de la liste s’exécute tout de suite ; un archétype que vous avez tapé ou chargé est
du code tiers, et l’assistant demande donc avant que Maven le télécharge et l’exécute. La
question nomme le dépôt de l’archétype ; **Générer** l’autorise une fois,
**Faire confiance et générer** évite aussi la question pour cet archétype jusqu’à la fermeture
d’Editora, et **Annuler** revient au formulaire en gardant vos champs.
**Maven : Définir l’URL du catalogue d’archétypes…** (`maven.setArchetypeCatalogUrl`) fait pointer
*Charger le catalogue complet…* ailleurs (`https` uniquement).

Le formulaire demande ensuite le nom, l’emplacement et les coordonnées. Le paquet est
dérivé des identifiants de groupe et d’artefact en minuscules, comme le fait IntelliJ
(`my-app` devient `my_app`). La ligne d’état sous le formulaire indique quel champ
bloque encore **Créer**, et une fois le formulaire complet elle indique *Créera
\<folder\>*, avec un emplacement relatif ou en `~` résolu vers le dossier qu’il désigne.
Le dossier peut exister s’il est vide ; un dossier qui contient des fichiers est refusé. Une
section **Avancé** repliée accepte l’`<url>` du projet, la release Java
(pour l’archétype quickstart, elle est passée comme le paramètre
`javaCompilerVersion` propre à l’archétype) et l’option **Mettre à jour les dépendances et les plugins vers les dernières
versions** décrite plus bas. Une fois l’archétype dans votre dépôt
local, une section **Propriétés de l’archétype** liste les propriétés que
l’archétype déclare (une version de JavaFX ou de JUnit, par exemple) avec leurs valeurs par défaut ; une
valeur que vous laissez vide garde ce qu’écrit l’archétype.

Le `pom.xml` généré s’ouvre dans la fenêtre du nouveau projet, et le projet
reçoit une configuration d’exécution pour sa classe principale dont
l’[étape avant le lancement](/docs/run-debug#a-step-before-the-launch) est
`maven:compile` et dont le répertoire de travail est vide (la racine du projet), si bien que
la première exécution construit avant de lancer. Un archétype JavaFX ne reçoit pas de configuration
d’exécution, car sa classe principale ne peut pas être lancée comme un simple programme sur le classpath ;
la ligne d’état indique de l’exécuter avec `javafx:run`. Un projet généré
à l’intérieur d’un agrégateur ouvert est ajouté aux `<modules>` de cet agrégateur et reste un
module de celui-ci, au lieu de s’ouvrir comme un second projet.

## Mettre à jour les versions d’un projet existant

**`maven.updateVersions`** compare les dépendances et les plugins du `pom.xml` le plus proche
avec Maven Central et **montre ce qui changerait avant d’écrire
quoi que ce soit**. Les recherches s’exécutent en parallèle dans une tâche d’arrière-plan ; elles s’arrêtent au
premier échec de connexion (*Maven Central est injoignable.*), et
relancer la commande pendant qu’une vérification est en cours annule la première. La
boîte de dialogue liste une **case à cocher par ligne**, version actuelle → plus récente, groupées sous
**Dépendances**, **Imports BOM**, **Plugins**, **Parent** et **Propriétés** ;
un saut du premier nombre (JUnit 5 → 6) porte une étiquette **majeure**, et un import
BOM a son propre groupe, car sa mise à jour change la version de tout ce qu’il gère.
Décochez les lignes dont vous ne voulez pas, ou refusez toute la boîte de dialogue. Rien n’est
écrit tant que vous n’avez pas accepté.

La mise à jour est appliquée **par le tampon ouvert, en une seule modification**, si bien qu’un seul
`C-z` annule le tout et que le tampon reste modifié, à vous de l’enregistrer.
Seul un pom qui n’est pas ouvert est écrit sur le disque.

Elle a trois limites :

- Le marqueur `<release>` de Maven Central **n’est pas considéré comme fiable**. Il signifie « la plus récente
  publication hors snapshot », ce qui pour `maven-surefire-plugin` a été une version milestone pendant
  des années ; la liste complète des versions est filtrée pour sa stabilité à la place.
- Une version **ne recule jamais**, ce que ferait une mise à la dernière version sans garde-fou
  à un pom fixé exprès. Les versions sont ordonnées selon les propres
  règles de Maven (un portage de son `ComparableVersion`), pas en semver, si bien qu’un nombre l’emporte sur un
  qualificatif et que `guava 33.0.0-jre` n’est jamais « mis à jour » vers `r09` ; un candidat dont le
  premier nombre est inférieur à celui de la version actuelle n’est jamais proposé non plus.
- Une **version pilotée par une propriété** (`${junit.version}`) n’est jamais réécrite sur
  place, pas plus qu’une plage (`[2.0,3.0)`) ou que `LATEST` / `RELEASE`. Quand la
  propriété est déclarée dans ce pom et référencée **uniquement depuis des éléments `<version>`**,
  la boîte de dialogue propose la propriété elle-même sous **Propriétés**, si bien que
  la façon moderne de fixer les versions est couverte. Une propriété utilisée ailleurs aussi (une
  configuration de plugin, un filtre de ressources) est laissée telle quelle, de même qu’un nom que
  les propres `<properties>` du pom ne déclarent pas, comme `${project.version}`.

Le pied de la boîte de dialogue compte ce qui n’a pas été vérifié et pourquoi : *3 versions n’ont pas été
vérifiées : 2 par propriété, 1 héritée*. Une dépendance ou un plugin sans
`<version>` propre est *hérité* : sa version vient d’un parent ou d’un
BOM, et en écrire une changerait la façon dont il est résolu. Dans un module, la boîte de dialogue
propose la **version du parent** comme une ligne et un bouton **Vérifier le pom.xml parent**
qui exécute la même vérification sur le parent trouvé à travers `<relativePath>`.
Un pom qui ne fixe rien lui-même le dit avec les deux mêmes comptes. Chaque
artefact est résolu indépendamment, si bien qu’une coordonnée absente de Central
laisse cette version telle quelle au lieu de faire échouer le reste.

La même option est proposée d’emblée lors de la
[génération d’un nouveau projet](#new-maven-project) : l’option **Mettre à jour
les dépendances et les plugins vers les dernières versions** de l’assistant les résout tous deux par ce
même chemin Maven Central et ce même filtre de stabilité, si bien qu’un tout nouveau projet ne
démarre jamais sur une version milestone ou bêta, et l’état indique les deux comptes (*Versions
mises à jour : 3 dépendances, 2 plugins*).

---
title: Dossiers approuvés
description: "Ce qu’Editora demande avant d’exécuter le code propre à un dossier : les builds, les serveurs de langage qui chargent le build d’un projet, et les schémas qu’il télécharge."
source: e7f7f8f6cd7e
---

Fait partie de [Projets, fenêtres et fichiers](/docs/workspace).

Ouvrir un dossier n’exécute pas le code qui l’accompagne. Plusieurs fonctions le feraient, donc
chacune attend que vous approuviez le dossier. L’approbation est une seule liste, partagée par toutes :

| Approuver un dossier permet… | Jusque-là |
| --- | --- |
| D’exécuter un [build Maven ou Gradle](#builds) (avec ou sans wrapper), y compris le build qui précède Exécuter et Déboguer | Le premier build demande ; refuser n’exécute aucun build |
| D’appliquer les [paramètres versionnés](/docs/workspace#settings-a-project-can-commit) du projet (`.editora/settings.json`), y compris les commandes de serveur de langage, les commandes de build et les chemins du débogueur | Vos propres paramètres s’appliquent |
| Aux serveurs de langage de [charger le build du projet](/docs/lsp#servers-that-load-a-projects-build) ou ses propres paquets (Java, Kotlin, Groovy, Scala, Rust, Ruby, C#, Clojure, Dart, Elixir, Astro, Terraform, PHP) | Java démarre sans son build Maven ou Gradle ; les autres attendent |
| Au [serveur Maven `pom.xml`](/docs/xml#pomxml-and-the-maven-server) de résoudre les parents, les plugins et les dépôts | Le pom est modifié avec le serveur XML simple |
| Au serveur XML de télécharger les schémas que nomme un fichier (avec *Télécharger les schémas* sur *Seulement dans les dossiers de confiance*) | Aucun schéma n’est téléchargé |
| À [ESLint](/docs/javascript-typescript#eslint) de charger la configuration et les plugins du projet, et à Prettier ou Biome de formater | ESLint signale une fois qu’il ne s’exécute pas ; le formateur *Auto* utilise le serveur TypeScript, et un choix explicite de Prettier ou Biome indique qu’il a besoin de l’approbation |
| Aux [gestionnaires de réponses](/docs/http-client-scripts#response-handlers) d’un fichier `.http` de s’exécuter et de lire les [secrets](/docs/http-client#secrets-and-trusted-folders) depuis l’environnement ou `.env` | Editora demande avant la première exécution |
| À la [récupération automatique en arrière-plan](/docs/git) de Git de s’exécuter (aussi après que vous y avez vous-même fait un fetch, un pull ou un push) | Aucune récupération en arrière-plan |
| À Python d’utiliser l’[environnement virtuel](/docs/python#the-python-interpreter) propre au dossier (`.venv`, `venv`, …) pour Pyright, la barre d’état, Doctor et le formatage : son `python` est celui que le dossier fournit, quel qu’il soit | Votre paramètre ou le Python du `PATH` ; l’infobulle de l’élément d’état indique que l’environnement du dossier attend l’approbation. Un interpréteur que vous choisissez vous-même est utilisé dans tous les cas |

Une chose reste volontairement en dehors : les builds [Go](/docs/go) et `gopls` s’exécutent
sans approbation, car les outils de Go n’exécutent jamais le code d’un module pour un
build. Les [pilotes de filtre](/docs/git#what-runs-automatically) de Git que définit le
`.git/config` propre à un dépôt (`git clone` n’en copie jamais, mais une
archive décompressée peut en apporter) sont vidés dans les lectures Git d’arrière-plan d’Editora
jusqu’à ce que vous approuviez le dossier ; les vôtres, comme Git LFS, s’exécutent normalement.

Un client MCP ne peut pas approuver un dossier à votre place : chaque commande d’approbation est
[refusée aux agents](/docs/mcp#plugins-and-trust).

## Builds

Un build Maven ou Gradle exécute du code qui se trouve dans le dépôt plutôt que sur
votre machine : un wrapper fourni (`./mvnw`, `./gradlew`), les plugins et
extensions du pom, les fichiers sous `.mvn/`, chaque script de build Gradle. Un dépôt
que vous avez simplement cloné et ouvert pourrait exécuter son propre code au premier build,
avec vos privilèges, qu’il fournisse un wrapper ou non.

Editora demande d’abord. Le **premier build, quel qu’il soit**, dans un dossier qu’on ne lui a pas
dit d’approuver montre ce qui s’exécuterait et attend : le wrapper, les coordonnées des plugins
du pom, les fichiers `.mvn/`, les scripts Gradle, et une substitution de commande de build dans
`.editora/project.json`. L’approbation est mémorisée pour le
dossier qui fournit le wrapper, sinon pour le projet que vous avez ouvert, et **héritée par les
sous-dossiers**, si bien qu’un dépôt multi-module ne demande qu’une fois et qu’un module ne couvre jamais
en silence un script situé un niveau au-dessus. Par défaut, un dossier n’est jamais approuvé,
y compris quand le fichier d’approbation ne peut pas être lu. La même question précède
*Charger toutes les tâches…* de Gradle, le build qui précède Exécuter et Déboguer, et le
repli de classpath de Maven.

![La boîte de dialogue Lancer un build dans le dossier java ? : un build dans ce dossier exécute du code que le dossier fournit lui-même, les plugins du pom.xml qu’il exécuterait listés par coordonnées, un avertissement indiquant qu’un build peut lire, modifier ou supprimer vos fichiers, le chemin du dossier, et les boutons Annuler et Faire confiance au dossier et exécuter](/screenshots/docs/trust-folder.png "Avant le premier build dans un dossier, Editora liste ce qui s’exécuterait et demande.")

Refuser signifie qu’**aucun build** ne s’exécute. Editora ne se rabat pas sur le
`mvn` ou le `gradle` de votre `PATH`, car ce ne serait pas plus sûr : un `pom.xml` ou un
`build.gradle` hostile exécute aussi du code par leur biais, puisque les plugins de build et les scripts
Gradle s’exécutent dans le même processus.

Seuls les builds Maven et Gradle demandent. Tous les autres outils de build (npm, Cargo, Go) lancent
votre propre chaîne d’outils, et Exécuter et Déboguer invoquent toujours un interpréteur du `PATH`, donc
aucun d’eux ne demande. Les autres fonctions soumises à approbation dans le tableau ci-dessus ne demandent pas
non plus : chacune propose **Approuver le dossier** là où c’est pertinent.

## Serveurs de langage et schémas

La même approbation couvre les serveurs de langage qui exécutent le build d’un projet pour le charger :
dans un dossier non approuvé, jdtls pour Java démarre sans son build Maven ou Gradle,
et les serveurs Kotlin, Scala, Rust, Ruby, C# et Clojure attendent. Voir
[Serveurs qui chargent le build d’un projet](/docs/lsp#servers-that-load-a-projects-build).

Elle couvre aussi deux fonctions XML. Le
[serveur Maven `pom.xml`](/docs/xml#pomxml-and-the-maven-server) résout les
parents, les plugins et les dépôts que nomme un pom et peut exécuter leur code, donc un
`pom.xml` dans un dossier non approuvé est modifié avec le serveur XML simple jusqu’à ce que vous
l’approuviez. Avec [Télécharger les schémas](/docs/xml#xml-settings) laissé sur *Seulement dans les
dossiers de confiance*, le serveur XML ne télécharge les schémas que nomme un fichier que dans un
dossier approuvé. Dans chacun de ces cas, le fichier propose **Approuver le dossier**, et
**Espace de travail : Approuver ce dossier** dans la palette approuve le dossier du fichier actif :
le projet ouvert quand le fichier s’y trouve, sinon le projet Maven propre au pom. Il
demande d’abord, avec Annuler par défaut, et couvre aussi les builds. Révoquer le
dossier les désactive à nouveau.

Vérifiez ou révoquez l’approbation dans **Paramètres → Avancé → Dossiers approuvés**, avec le
bouton **Révoquer** dans l’en-tête de la fenêtre Maven ou Gradle (qui affiche
*Approuvé* ou *Pas encore approuvé*), ou depuis la palette avec
`workspace.manageTrust` et `workspace.revokeTrust`. Révoquer un dossier qui est
encore couvert par un parent approuvé vous le signale, plutôt que d’annoncer une révocation
que le parent annulerait. Le bouton **Tout retirer** de la liste demande d’abord et indique combien de
dossiers perdent leur approbation.

Un dossier sur un [hôte distant](/docs/remote) est approuvé séparément : approuver
`/srv/app` sur un serveur n’approuve pas un `/srv/app` local, ni l’inverse.

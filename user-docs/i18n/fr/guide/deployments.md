---
title: Déploiements
description: "Gardez un projet sur cette machine et exécutez-le, compilez-le et déboguez-le sur un hôte SSH, en y copiant ce qui a changé avant chaque exécution."
source: 9f595f4f2f43
---

Un **déploiement** vous permet de travailler sur un projet sur cette machine et d’exécuter ses
programmes sur une autre : un serveur avec la base de données, une machine avec GPU, ou une machine
avec le bon système d’exploitation ou la bonne architecture. Les sources restent ici, avec
vos serveurs de langage, Git et l’historique local. Avant une exécution, Editora copie
ce qui a changé dans le projet vers un dossier d’un **hôte SSH**, puis exécute la
configuration **là-bas, dans cette copie**.

C’est l’inverse d’un [dossier distant](/docs/remote), où le projet lui-même
se trouve sur l’hôte et où vous le modifiez via SFTP. Utilisez un dossier distant quand les fichiers
ont leur place sur l’hôte. Utilisez un déploiement quand ils ont leur place ici et que seul le programme
doit s’exécuter là-bas.

Un déploiement utilise la même connexion SSH, les mêmes identifiants, les mêmes clés d’hôte et la même
[autorisation d’exécuter des commandes](/docs/remote#allowing-a-host-to-run-commands) qu’un
dossier distant. Rien n’est installé sur l’hôte, et cette machine n’a besoin ni de
`ssh` ni de `rsync`.

## En configurer un

Les déploiements d’un projet sont listés dans la fenêtre **Déploiements** : **Exécuter →
Déploiement → Modifier les déploiements…** (`deploy.edit`), ou **Déploiements…** à côté de
**Exécuter sur** dans la fenêtre Configurations d’exécution. **Ajouter** en crée un et **Supprimer**
en supprime un. Chaque champ est enregistré quand vous le quittez ; il n’y a pas de bouton Enregistrer.

| Champ | Ce qu’il contient |
| --- | --- |
| **Nom** | Comment les configurations d’exécution et les commandes le désignent. Le renommer le renomme dans chaque configuration qui l’utilise. |
| **Hôte**, **Port** | Le serveur SSH. **Depuis un site enregistré** remplit l’hôte, le port, l’utilisateur, l’authentification et le fichier de clé à partir de l’un de vos [sites enregistrés](/docs/remote#saved-sites), et le dossier à partir du dernier chemin du site quand le dossier est encore vide. |
| **Utilisateur** | Le compte sur l’hôte. |
| **Authentification**, **Fichier de clé** | Vos clés `~/.ssh` par défaut, un fichier de clé précis ou un mot de passe, comme pour un [dossier distant](/docs/remote#authentication). Un mot de passe ou une phrase secrète est demandé à l’ouverture de la connexion et n’est jamais stocké. |
| **Dossier sur l’hôte** | Un dossier absolu qui contient la copie, comme `/home/you/apps/project`. Il est créé au premier déploiement s’il manque. Un dossier inutilisable est signalé pendant la saisie ([voir plus bas](#what-a-deploy-never-does)). |
| **Exclure** | Des motifs de fichiers à ne pas envoyer, un par ligne ([voir plus bas](#what-is-sent)). |
| **Options** | **N’envoyer que ce que Git suit ou suivrait (.gitignore)**, **Supprimer les fichiers effacés du projet** et **Envoyer à l’enregistrement**. Les deux premières sont activées pour un nouveau déploiement. |

![La fenêtre Déploiements avec un déploiement, staging : hôte staging.example.com, port 22, utilisateur ada, authentification automatique, dossier sur l’hôte /srv/apps/shelf, une liste Exclure vide et les cases à cocher Options, avec les boutons Déployer maintenant et Fermer](/screenshots/docs/deployments.png "Un déploiement vers un hôte de préproduction, rempli.")

Les déploiements appartiennent à un projet sur cette machine. Dans un projet distant, ou dans la
fenêtre sans projet, les commandes de déploiement demandent d’ouvrir la fenêtre d’un projet
local.

## Exécuter sur un déploiement

Dans la fenêtre **Configurations d’exécution** (`run.editConfigs`), **Exécuter sur** choisit
où une configuration s’exécute : **Cette machine** (par défaut), ou l’un des
déploiements du projet. Les sélecteurs qui listent les configurations, comme **Exécuter : Configuration
d’exécution…**, l’affichent après ce que la configuration lance :
*com.example.App · sur app-server*.

Quand vous **exécutez** une configuration qui s’exécute sur un déploiement, Editora :

1. Enregistre chaque fichier modifié du projet.
2. Déploie : il copie ce qui a changé vers le dossier du déploiement. La console Exécuter
   affiche la progression, et sa première ligne est le résumé du déploiement, comme
   *Déployé vers app-server : 3 envoyés, 1 supprimés, 412 à jour*. Arrêter annule le
   déploiement après le fichier en cours d’envoi.
3. Exécute l’[étape avant le lancement](/docs/run-debug#a-step-before-the-launch) de la configuration,
   puis le programme, sur l’hôte, dans la copie.

Une autre exécution demandée pendant que l’une de ces étapes est en cours est refusée, et laisse le
déploiement et le lancement tels quels : Arrêter les annule toujours.

Le programme s’exécute comme il le ferait dans un [projet distant](/docs/run-debug#running-on-a-remote-host) :
avec les interpréteurs, le JDK, les outils et l’environnement de connexion de l’hôte, et avec la sortie,
l’entrée et Arrêter sur la même connexion. Un script, un répertoire de travail ou
un autre chemin qui désigne un fichier dans le projet est converti vers le même endroit
dans la copie, et un chemin relatif est relatif au dossier du déploiement. Le champ
**JDK** de la configuration désigne un dossier sur cette machine, il n’est donc pas
utilisé là-bas ; réglez plutôt **Dossier du JDK** pour l’hôte dans
[Paramètres → Distant → Cet hôte](/docs/remote#what-runs-on-the-host).

Les liens de fichiers dans la console Exécuter, comme ceux d’une trace de pile, ouvrent les fichiers locaux,
puisqu’ils sont identiques à la copie. **Relancer** déploie de nouveau avant d’exécuter.

### Java sur un déploiement

Une configuration Java est **compilée sur l’hôte**, à partir des sources copiées, avec
l’outil de build propre à l’hôte :

- **Maven** : le `mvn` de l’hôte compile le projet et donne le class path
  (comme dans un projet distant, celui du `PATH` plutôt qu’un wrapper `./mvnw`).
- **Gradle** : le `./gradlew` du projet quand il a un wrapper, sinon le
  `gradle` de l’hôte.

Un projet Java sans l’un ni l’autre ne peut pas s’exécuter sur un déploiement, et Exécuter le signale. Pour exécuter
un jar construit autrement, utilisez une configuration de script shell qui le lance.

### Déboguer sur un déploiement

**Déboguer** sur une configuration Java déploie, compile sur l’hôte et démarre le
programme là-bas sous le débogueur, à l’écoute uniquement sur la boucle locale de l’hôte.
Editora fait passer ce port par un tunnel dans la connexion SSH et s’y attache, donc
les points d’arrêt, le pas à pas, les variables et la pile d’appels fonctionnent sur les fichiers locaux, comme
dans toute [session de débogage Java](/docs/java#debugging). Le tunnel se ferme
quand le programme se termine.

Déboguer a besoin d’un fichier Java du projet ouvert dans un onglet, par lequel le débogueur
travaille. Le débogage sur un déploiement est réservé à Java.

## Ce qui est envoyé

Un déploiement n’envoie que les fichiers dont le **contenu** a changé depuis le dernier déploiement
vers ce dossier. Editora retient, sur cette machine, ce que chaque déploiement y a placé,
et demande à l’hôte les tailles et les dates des fichiers du dossier en une seule commande. Ainsi, un
déploiement où rien n’a changé coûte un aller-retour, et un changement de branche qui n’a
touché que les dates des fichiers n’envoie rien. Les fichiers partent en un seul flux compressé vers
le `tar` de l’hôte (fichier par fichier via SFTP quand l’hôte n’a pas de `tar`), et gardent
leur date de modification locale.

Quels fichiers comptent comme ceux du projet :

- Avec **N’envoyer que ce que Git suit ou suivrait (.gitignore)** activé, et le
  projet dans un dépôt Git, les fichiers que Git suit plus les nouveaux qu’il
  n’ignore pas. Sinon, chaque fichier du dossier du projet.
- Certains dossiers et fichiers sont toujours exclus : `.git/`, `.hg/`, `.svn/`,
  `.idea/`, `.DS_Store`, `Thumbs.db`, `target/`, `build/`, `out/`, `.gradle/`,
  `node_modules/`, `.venv/`, `venv/`, `__pycache__/`, `*.pyc`, `*.class`,
  `*.hprof`, `*~` et `*.swp`. L’hôte construit ses propres `target/` ou
  `node_modules/` ; les vôtres en local ne sont pas envoyés.
- **Exclure** ajoute vos propres motifs, écrits comme des lignes de `.gitignore` :
  `*.log`, `data/`, `/docs/*.pdf`. Une ligne `!pattern` envoie quand même l’un des éléments toujours exclus :
  `!build/` envoie le dossier `build/`.

Les secrets sont des fichiers comme les autres : un `.env`, un `http-client.private.env.json`
ou un fichier de clé dans le projet est envoyé sauf si **Exclure** le nomme, ou si Git
l’ignore pendant que **N’envoyer que ce que Git suit ou suivrait** est activé.

Avec **Supprimer les fichiers effacés du projet** activé, un fichier qu’un déploiement a placé sur
l’hôte et que le projet n’a plus est supprimé de l’hôte, ainsi que tout
dossier que cela laisse vide.

**Envoyer à l’enregistrement** déploie chaque fois que vous enregistrez un fichier du projet, peu
après l’enregistrement, sans rien exécuter. Un déploiement dont l’envoi échoue n’est pas
retenté à chaque enregistrement ; le prochain déploiement réussi le réactive.

## Ce qu’un déploiement ne fait jamais

Un déploiement fait attention aux fichiers qu’il n’a pas placés là :

- **Il ne supprime que les fichiers d’Editora.** Un fichier n’est supprimé que si un déploiement
  l’a envoyé, que le projet ne l’a plus, et que la copie de l’hôte est toujours celle
  envoyée. La sortie de build, les journaux, les fichiers téléversés et tout ce que l’hôte a produit ne sont jamais
  supprimés.
- **Il demande avant de remplacer un fichier modifié sur l’hôte.** Quand un fichier qu’un déploiement
  a envoyé a été modifié sur l’hôte depuis, **Modifiés sur l’hôte** le liste et propose
  **Remplacer** par le fichier du projet, **Garder ceux de l’hôte**, ou Annuler.
  Un fichier que vous gardez est retenu comme celui de l’hôte : les déploiements suivants n’y touchent pas, et
  ne le suppriment jamais, tandis que le fichier du projet reste tel qu’il était. Modifiez-le dans le
  projet et le déploiement suivant demande de nouveau. Si l’hôte perd le fichier, il est
  renvoyé.
- **Un premier déploiement dans un dossier qui contient déjà des fichiers demande d’abord.** Quand le
  dossier contient des fichiers que le projet remplacerait, **Dossier non vide** les liste
  et **Remplacer** poursuit. Les fichiers déjà identiques sont gardés tels
  quels, sans être renvoyés.
- **Il refuse un dossier trop large.** Le dossier doit être absolu, et
  ne peut pas être `/`, un dossier système comme `/usr`, `/etc`, `/var` ou `/tmp`, le
  dossier personnel du compte, ni un dossier au-dessus. Choisissez un dossier à lui en dessous,
  comme `~/apps/project`.

## Commandes

Elles sont toutes dans **Exécuter → Déploiement**. Chacune agit sur le déploiement de la
configuration sélectionnée dans la barre d’outils, ou sur le seul déploiement du projet, et
sinon demande lequel.

| Action | Commande |
| --- | --- |
| Déployer maintenant : mettre la copie à jour sans rien exécuter | `deploy.now` |
| Comparer avec la version déployée : le fichier actif à côté de sa copie sur l’hôte, dans la [visionneuse de différences](/docs/diff-merge) | `deploy.compare` |
| Ouvrir un terminal dans le déploiement : un onglet [Terminal](/docs/terminal) sur l’hôte, dans le dossier du déploiement | `deploy.terminal` |
| Modifier les déploiements… | `deploy.edit` |

La fenêtre Déploiements a son propre bouton **Déployer maintenant** pour le déploiement
qui y est sélectionné.

## Les partager

Les déploiements sont conservés avec les configurations d’exécution du projet, sur cette machine.
**Exporter les configurations vers le projet** (`run.exportConfigs`) les écrit dans
`.editora/run-configurations.json` avec les configurations, et
**Importer** (`run.importConfigs`) les ramène, comme le décrit
[Les partager avec votre équipe](/docs/run-debug#sharing-them-with-your-team). Un
déploiement ne contient ni mot de passe ni phrase secrète, seulement l’hôte, l’utilisateur, la méthode
d’authentification, le chemin du fichier de clé et le dossier. Le chemin du fichier de clé est celui de cet ordinateur, donc
vérifiez [ce que contient le fichier](/docs/run-debug#what-the-file-holds) avant de
le commiter.

## Ce dont l’hôte a besoin

- Un serveur **OpenSSH** ou **dropbear**, sous Linux ou macOS, avec un shell de connexion
  POSIX, comme pour les [commandes distantes](/docs/remote#hosts-it-works-with). Les hôtes
  Windows ne sont pas pris en charge.
- **`sh`**, **`find`** et **`tar`**, plus `gzip` pour compresser le flux.
  Les versions GNU, BSD et BusyBox fonctionnent toutes. Sans `tar`, les fichiers sont envoyés un par
  un via SFTP.
- L’autorisation d’exécuter des commandes. Le premier déploiement vers un hôte que vous n’avez pas autorisé
  demande **Exécuter des commandes sur** l’hôte, une fois, comme le fait un dossier distant. **Exécuter
  des commandes sur l’hôte distant** dans Paramètres → Distant doit être activé ; tant qu’il est
  désactivé, rien ne peut être déployé.
- Pour Java, un JDK et Maven ou Gradle (un wrapper Gradle dans le projet
  suffit).

---
title: GitHub
description: "Examinez, récupérez et créez des pull requests, envoyez des revues, suivez les vérifications CI et lisez les journaux CI en échec, le tout via votre propre CLI gh."
source: 334ebb1c0733
---

Editora communique avec GitHub via la [CLI `gh`](https://cli.github.com) que vous
avez déjà installée et connectée. **Editora ne manipule jamais de jeton.** Il
appelle `gh`, de la même façon que l’[intégration Git](/docs/git) appelle
`git`, si bien que tout ce que `gh` peut atteindre, Editora peut l’atteindre, y compris GitHub
Enterprise, sans aucune configuration d’hôte qui lui soit propre.

Elle est **activée par défaut** mais s’active d’elle-même, et reste donc invisible tant que toutes
ces conditions ne sont pas remplies :

1. L’intégration GitHub est activée dans **Paramètres → Contrôle de version → GitHub**,
   et la [prise en charge de Git](/docs/git) est active.
2. `gh` est dans votre `PATH` (ou son emplacement est indiqué dans **Commande / chemin de gh** sur
   cette page des Paramètres, ou avec **GitHub : Définir la commande gh…**, `github.setCommand` ;
   un chemin qui contient des espaces fonctionne). Quand rien ne s’exécute au chemin que vous avez indiqué, la
   ligne **Détecté** de la page indique **Aucun gh à** ce chemin.
3. `gh` est connecté (`gh auth status`).
4. L’un des dépôts distants du dépôt pointe vers un hôte GitHub.
5. Le dépôt a une pull request, une issue ou une exécution de workflow ouverte.

Si l’une de ces conditions n’est pas remplie, la fenêtre d’outils et l’indicateur de la barre d’état n’apparaissent pas, et
chaque commande en indique la raison.

### Prérequis et hôtes

- **`gh` 2.50 ou plus récent** est nécessaire pour l’[indicateur des vérifications dans la barre d’état](#ci-checks-in-the-status-bar)
  et **GitHub : Afficher les vérifications de la pull
  request**. Avec un `gh` plus ancien, tout le reste fonctionne ; les Paramètres, Doctor et la
  commande des vérifications indiquent quelle version est nécessaire.
- **`gh` 2.81 ou plus récent** est nécessaire pour le nom du compte dans la
  [ligne d’informations](#the-info-row) de la fenêtre d’outils.
- **Tout dépôt distant compte**, pas seulement `origin`, et les deux formes d’URL sont reconnues,
  y compris la forme scp sans utilisateur (`github.example.com:org/repo`).
- **Alias d’hôte SSH et port 443** : un dépôt distant comme `git@github-work:org/repo.git`,
  dont l’hôte est un alias `Host` dans `~/.ssh/config` (deux comptes sur un même site), est
  reconnu d’après l’hôte que l’alias représente, tel que `ssh -G` le rapporte (sur la
  machine où se trouve le dépôt, pour un dossier distant). L’adresse
  SSH sur 443 de GitHub, `ssh.github.com`, compte comme github.com. Après une modification de
  `~/.ssh/config`, ou d’un fichier qu’il inclut avec `Include`, les nouveaux alias sont
  pris en compte d’eux-mêmes ; **GitHub :
  Actualiser** interroge `ssh` à nouveau.
- **GitHub Enterprise** : un hôte est traité comme GitHub quand `gh` a un compte
  dessus, si bien qu’un hôte Enterprise pour lequel vous avez exécuté `gh auth login --hostname` fonctionne comme
  github.com.
- **Dossiers distants** : un dépôt dans un [dossier distant](/docs/remote) utilise le
  propre `gh` de l’hôte, connecté sur celui-ci (une commande **GitHub CLI** propre à chaque hôte peut être définie
  dans Paramètres → Distant). Les liens s’ouvrent toujours dans votre navigateur local.
- **Conteneurs et WSL** : un projet dont les outils [s’exécutent dans un conteneur](/docs/remote#tools-in-a-container)
  ou dans une distribution WSL utilise le `gh` qui s’y trouve, connecté à cet endroit.

### Quand la prise en charge de Git est désactivée ou que GitHub est injoignable

GitHub repose sur l’intégration Git. Quand la prise en charge de Git est désactivée, chaque commande GitHub
indique que les fonctions GitHub nécessitent la prise en charge de Git et nomme la commande qui
l’active (**Affichage : Activer/désactiver la prise en charge de Git**, `view.toggleGit`).

Être hors ligne ne désactive pas l’intégration. Si `gh` a un compte mais que GitHub
est injoignable pour vérifier la connexion, les commandes et la fenêtre d’outils restent
disponibles, les Paramètres indiquent que la connexion n’a pas pu être vérifiée, et une commande
qui ne parvient toujours pas à joindre GitHub affiche l’erreur réseau de `gh` lui-même. Une connexion que
GitHub rejette est signalée comme telle, avec le conseil d’exécuter `gh auth refresh`.
Avec des comptes sur plusieurs hôtes, un dépôt sur l’hôte dont la connexion a été
rejetée le signale, avec la commande pour cet hôte (`gh auth refresh -h <host>`),
au lieu que la fenêtre d’outils reste simplement masquée. Un fork avec un dépôt distant sur cet hôte
et un autre sur un hôte connecté continue de fonctionner, sauf si le dépôt distant que `gh`
utiliserait (`upstream` d’abord, puis `github`, puis `origin`) est celui qui est rejeté. Une organisation qui exige
l’authentification unique (SAML) pour le jeton de `gh` est signalée une seule fois, avec le conseil
d’autoriser `gh` ; Editora ne redemande pas tant que vous n’avez pas exécuté **GitHub : Actualiser**.

## Connexion

L’authentification se fait en dehors de l’éditeur. Exécutez :

```bash
gh auth login
```

Editora lit le résultat mais ne stocke, ne demande ni ne transmet jamais
d’identifiants qui lui soient propres. Un `gh` absent ou déconnecté est vérifié à nouveau la prochaine
fois qu’une commande GitHub en a besoin, si bien qu’installer `gh` ou se connecter prend effet
sans redémarrage. **GitHub : Actualiser** (`github.refresh`) le détecte à nouveau à
la demande.

## Examiner une pull request

**GitHub : Examiner le diff de la pull request…** (`github.viewPrDiff`) liste les pull
requests ouvertes et ouvre celle que vous choisissez dans un onglet **fichiers modifiés**, calqué sur
la vue de revue de GitHub :

- Chaque fichier modifié est listé avec sa lettre d’état et ses compteurs `+` / `−`
  par fichier.
- La description de la pull request est rendue en **Markdown** dans une carte au-dessus de la liste.
  Les longues descriptions se replient derrière une bascule *Afficher plus*.
- Cliquer sur un fichier ouvre le **diff en lecture seule** de ce fichier (base par rapport à head).
- **Ouvrir les fichiers** ouvre tous les fichiers à la fois. Au-delà d’une douzaine de fichiers, une confirmation est d’abord demandée.

L’onglet porte aussi les liens *Ouvrir sur GitHub*, *Envoyer une revue…* et *Actualiser*
(`github.openReviewedPr`, `github.submitReview`, `github.refreshReviewedPr`),
et **Ouvrir les fichiers** correspond à **GitHub : Ouvrir tous les fichiers examinés**
(`github.openReviewedFiles`) dans la palette. Une
pull request d’un seul fichier ouvre le même onglet, si bien que sa description et ces liens
restent accessibles. Relancer la commande sur une pull request que vous avez déjà ouverte
resélectionne et actualise cet onglet au lieu d’en ouvrir un second.

![Un onglet fichiers modifiés pour une pull request : la description rendue en Markdown dans une carte, les liens Ouvrir sur GitHub, Envoyer une revue… et Actualiser, et les fichiers modifiés listés avec leurs lettres d’état et leurs compteurs plus et moins](/screenshots/docs/github-pr-review.png "Examiner le diff de la pull request : la description, la liste des fichiers, et un diff en lecture seule à un clic.")

Dans tout diff en lecture seule, `n` et `p` passent à la modification suivante et précédente, si bien que
vous pouvez lire un fichier de bout en bout sans prendre la souris. Chaque bloc est affiché
à ses vrais numéros de ligne, et un saut de ligne final manquant est signalé.

### Fichiers vus et modifications depuis votre dernière revue

Chaque ligne de fichier a une case **Vu**, et l’en-tête compte combien de fichiers vous
avez vus. Les marques sont celles de GitHub, les mêmes que sur le site web : elles
vous suivent sur d’autres ordinateurs, et GitHub efface la marque d’un fichier qui
change après que vous l’avez vu.

Quand la pull request a de nouveaux commits depuis votre dernière revue envoyée,
**Modifications depuis votre dernière revue** ouvre un onglet de revue avec seulement ce qui a changé
entre le commit que vous avez examiné et la tête. Si la branche a été rebasée ou
fusionnée depuis, GitHub compare les deux commits tels qu’ils sont, si bien que des modifications de la
branche de base peuvent aussi apparaître ; la barre d’état le signale. Si un push forcé a supprimé le
commit que vous avez examiné, GitHub ne peut pas le comparer et Editora le signale.

### Grandes pull requests

GitHub refuse de produire un diff unique pour une pull request de plus de 300
fichiers ou 20 000 lignes. Editora construit alors la revue à partir de la liste des fichiers de GitHub
à la place, et un avis dans l’onglet de revue le signale. Les fichiers dont les modifications sont trop
volumineuses pour cette liste sont comptés dans l’avis et peuvent être ouverts sur GitHub. Si la
liste elle-même est tronquée, l’onglet indique combien de fichiers il affiche.

Les sélecteurs derrière **Examiner le diff de la pull request…** et **Récupérer la pull request…**
listent les 200 premières pull requests ouvertes et le signalent quand il y en a davantage ; la fenêtre
d’outils peut charger le reste.

### Envoyer une revue

**GitHub : Envoyer une revue de pull request…** (`github.submitReview`), ou le lien *Envoyer une
revue…* de l’onglet de revue, ouvre un petit formulaire : choisissez **Approuver**, **Demander des
modifications** ou **Commenter**, et ajoutez un texte. Le formulaire démarre sur **Commenter**, si bien que
l’envoyer sans rien avoir tapé ne fait rien ; une approbation doit être choisie, et
c’est seulement alors que le texte peut être vide. Le formulaire reste ouvert pendant que `gh` s’exécute et garde
ce que vous avez tapé si l’envoi échoue.

Une revue envoyée depuis l’onglet de revue s’applique au commit que l’onglet affichait : si
de nouveaux commits ont été poussés pendant votre lecture, votre approbation porte sur le commit que vous avez
examiné, pas sur eux. Actualisez l’onglet pour examiner le commit le plus récent. Si
l’actualisation ne parvient pas à relire les détails de la pull request, l’onglet garde les fichiers qu’il
affichait et le signale, plutôt que d’afficher de nouvelles modifications sous l’ancien commit ; actualisez
à nouveau avant d’envoyer. Si des commits sont poussés pendant le chargement de l’onglet, les
fichiers peuvent appartenir à un autre commit que les détails : l’onglet le signale, et tant que
vous ne l’avez pas actualisé, une revue envoyée depuis celui-ci n’est liée à aucun commit. Une revue d’une pull
request sur une adresse GitHub Enterprise avec un numéro de port n’est pas non plus liée à un
commit.

### Commentaires de ligne et fils de discussion

Le diff d’un fichier ouvert depuis l’onglet de revue affiche les fils de discussion de revue de la pull request
provenant de GitHub : une marque dans la gouttière du côté et de la ligne où se trouve chacun d’eux.
Cliquez dessus pour lire le fil, y répondre, le **Résoudre** ou le **Rouvrir**, ou l’ouvrir sur
GitHub. La ligne de résumé de l’onglet de revue compte les fils ouverts et résolus.

Pour commenter des lignes, placez le curseur dessus (ou sélectionnez une plage) d’un côté ou de l’autre
et exécutez **Ajouter un commentaire de revue** (`review.addComment`), ou cliquez sur **Commenter ici**
dans la carte d’une ligne. Le commentaire est un **brouillon** : il est gardé dans l’onglet de revue, pas
envoyé. Un bloc `suggestion` à l’intérieur devient une suggestion de modification GitHub. Les brouillons sont
marqués comme les fils, et leur carte permet de les modifier ou de les supprimer. **Envoyer une
revue…** les envoie tous avec la revue, comme ses commentaires de ligne, pour le commit
que l’onglet affichait. Fermer l’onglet de revue alors qu’il contient des brouillons demande d’abord : **Garder les brouillons**
le garde ouvert.

Les brouillons sont aussi enregistrés, si bien qu’un plantage ne les fait pas perdre : la prochaine fois que vous ouvrez la
pull request, ils reviennent. Si elle a entre-temps un commit de tête plus récent, leurs lignes
ont pu bouger ; ils sont donc affichés dans l’onglet de revue pour être lus ou supprimés, et ne sont
jamais envoyés. Tant que des brouillons attendent, **Actualiser** ne fait pas passer l’onglet à un commit de tête
plus récent ; envoyez-les ou supprimez-les d’abord. Un commentaire sur une plage reste dans un seul bloc
du diff.

Un fil dont les lignes ne sont plus dans le diff (GitHub le dit obsolète) n’a pas de
ligne à marquer. L’onglet de revue liste ces conversations sous son résumé, où
vous pouvez les lire, y répondre et les résoudre.

Les réponses et les résolutions partent vers GitHub quand vous cliquez dessus ; les brouillons ne partent qu’avec la
revue que vous envoyez. Une réponse qui échoue reste dans sa carte, et la barre d’état indique
ce que `gh` a signalé. Si une réponse ou une revue prend tellement de temps qu’elle est interrompue, elle
a peut-être quand même atteint GitHub : les fils sont relus, alors vérifiez avant de
l’envoyer à nouveau.

## Travailler avec les pull requests

- **GitHub : Récupérer la pull request…** (`github.checkoutPr`) choisit une pull
  request ouverte et extrait sa branche. Les fichiers ouverts non modifiés sont rechargés depuis le
  disque, et les éléments Git s’actualisent, comme lorsque vous changez de branche.
  Depuis une HEAD détachée, Editora demande d’abord s’il faut laisser les commits faits
  là qu’aucune branche ni étiquette ne retient, comme le fait toute autre extraction.
- **GitHub : Créer une pull request…** (`github.createPr`) en crée une depuis la
  branche actuelle. Voir [Créer une pull request](#creating-a-pull-request).
- **GitHub : Ouvrir le fichier sur GitHub** (`github.openOnGitHub`) ouvre le fichier actif
  dans votre navigateur à la ligne du curseur, sur la branche actuelle. Cela passe par
  `gh browse`, si bien que le lien reste juste sur GitHub Enterprise et sur les dépôts dont la
  branche par défaut a été renommée.

### Créer une pull request

**GitHub : Créer une pull request…** (aussi le bouton *Créer une pull request…* de la
barre d’outils de la fenêtre d’outils) vérifie d’abord la branche, puis ouvre un formulaire déjà
rempli.

Avant l’ouverture du formulaire :

- La **branche par défaut** du dépôt est refusée, avec un message qui vous demande de
  passer à la branche que vous voulez faire examiner. Une HEAD détachée l’est aussi.
- Si la branche **a déjà une pull request ouverte**, Editora affiche son numéro
  et son titre et propose **Ouvrir la pull request** au lieu d’un formulaire que `gh` rejetterait.

Le formulaire part de ce que contient la branche :

- Le **titre et la description** proviennent des commits de la branche. Un seul commit donne son
  sujet et son corps. Plusieurs commits donnent un titre construit à partir du nom de la branche et une
  liste à puces des sujets des commits, du plus ancien au plus récent.
- Si le dépôt a un **modèle de pull request**, c’est le modèle qui sert de
  description à la place.
- **Depuis la branche** affiche la branche d’où vient la pull request.
- **Branche de base** est un sélecteur qui liste les branches du dépôt distant, avec la
  branche par défaut du dépôt sélectionnée. Vous pouvez aussi taper un nom de branche ; le laisser
  vide utilise la branche par défaut.
- **Relecteurs**, **Assignés** et **Étiquettes** acceptent des valeurs séparées par des virgules, et
  **Créer en brouillon** ouvre la pull request comme brouillon.
- Quand la branche n’a pas de branche amont, ou qu’elle est en avance sur celle-ci, une case **Pousser la branche … vers
  origin au préalable** est proposée, déjà cochée, pour que la pull request
  inclue vos commits les plus récents.

Le formulaire reste ouvert pendant que `gh` s’exécute. Si la création échoue, il garde ce que vous avez tapé.

## La fenêtre d’outils

La fenêtre d’outils **GitHub** (`M-g p`, ou `tool.github`) a quatre segments :

- **Pull requests** et **Issues**, où un double-clic ou `Enter` examine le
  diff de la pull request ou ouvre l’issue dans votre navigateur. Le menu contextuel (clic droit) de chaque ligne
  propose de récupérer, examiner le diff, ouvrir sur GitHub et copier l’URL.
- **Exécutions**, qui liste les exécutions récentes de workflows GitHub Actions avec un symbole d’état. Le
  menu de la ligne propose voir le journal des échecs, relancer, relancer les jobs en échec, annuler, ouvrir et
  copier l’URL, chacune activée seulement là où elle a du sens pour l’état de cette exécution. Une exécution
  en attente d’approbation sur GitHub (⏸, par exemple la pull request d’un contributeur qui
  contribue pour la première fois) n’est pas un échec : elle n’a pas de journal et rien à relancer ici ; ouvrez-la
  sur GitHub pour l’approuver.
- **Notifications**, vos notifications GitHub pour ce dépôt ; voir
  [Notifications](#notifications).

**GitHub : Afficher les pull requests** (`github.showPrs`), **GitHub : Afficher les issues**
(`github.showIssues`), **GitHub : Afficher les exécutions de workflow** (`github.showRuns`) et
**GitHub : Afficher les notifications** (`github.showNotifications`) ouvrent la fenêtre sur un
segment donné. Les menus des lignes s’ouvrent aussi avec la touche Menu,
et les boutons des segments sont accessibles avec Tab. Une roue d’attente dans la barre d’outils s’affiche
pendant que `gh` travaille.

![La fenêtre d’outils GitHub sur son segment Exécutions : les boutons Pull requests, Issues et Exécutions, une ligne d’informations avec l’URL du dépôt, la branche master et le compte adriandeleon, un champ de filtre, et les exécutions de workflow récentes, chacune avec un symbole d’état, le nom du workflow et le sujet du commit](/screenshots/docs/github-tool-window.png "La fenêtre d’outils GitHub : pull requests, issues et exécutions de workflow, directement depuis gh.")

La fenêtre est **liée au dépôt, pas au fichier**, si bien qu’elle reste en place quand vous changez
d’onglet, y compris vers l’onglet Bienvenue.

### La ligne d’informations

Une ligne sous la barre d’outils indique ce que regarde la fenêtre :

- L’**URL du dépôt**, telle que `gh` l’a résolue pour ce dossier. Cliquez dessus pour ouvrir
  le dépôt sur GitHub ; faites un clic droit pour copier l’URL. **GitHub : Ouvrir le
  dépôt sur GitHub** (`github.openRepository`) et **GitHub : Copier l’URL du
  dépôt** (`github.copyRepositoryUrl`) font la même chose depuis la palette.
  Les listes et toutes les actions sur les exécutions s’adressent à ce dépôt.
- La **branche** extraite.
- Le **compte GitHub** avec lequel `gh` est connecté sur cet hôte (nécessite `gh` 2.81 ou
  plus récent).

### État, « Les miens » et chargement de la suite

Les listes de pull requests et d’issues sont récupérées pour un état à la fois. Le sélecteur
d’état de la barre d’outils propose **Ouverts** (par défaut), **Fermés**, **Fusionnés**
(pull requests uniquement) et **Tous**. **Les miens** (`github.toggleMine`) restreint la
liste à celles que vous avez ouvertes ; il s’applique aux pull requests et aux issues à la fois.
Les exécutions n’ont aucun de ces contrôles, et les notifications n’ont que le sélecteur d’état, avec
**Non lues** (par défaut) et **Tous**. **GitHub : Actualiser la liste** (`github.refreshList`)
récupère à nouveau la liste affichée.

Une liste affiche les 50 premières pull requests, issues ou notifications, ou les 30 premières exécutions. Quand
il y en a davantage, la dernière ligne indique *Les N premiers sont affichés — en charger plus* ; l’activer
récupère le lot suivant.

### Filtrage et touches

Tous les segments partagent **une seule zone de filtre**. Elle porte sur tout ce qu’une ligne
affiche ou montre en infobulle (numéro, titre, auteur, branche, état, étiquettes, et le type
et la raison d’une notification), et un `#` initial
est facultatif, si bien que `42` et `#42` trouvent tous deux la PR 42. Le filtre s’efface quand vous changez
de segment (une requête tapée pour les pull requests ne signifie rien pour les exécutions) et survit
à une actualisation.

Le filtre cherche dans les lignes déjà chargées. Quand il n’en trouve aucune et que
GitHub en a davantage, une ligne propose de **rechercher sur GitHub** le texte (pull requests
et issues), ce qui liste ce que GitHub trouve, descriptions comprises. Sur les pull
requests, un numéro comme `#1234` propose plutôt d’ouvrir cette pull request.
Modifier le filtre revient à la liste simple.

La fenêtre s’ouvre avec le focus dans le filtre et la première ligne sélectionnée. `C-n` /
`C-p` déplacent la sélection **sans quitter la zone**, Down entre dans la liste (où
`n` / `p` seuls déplacent aussi la sélection, puisque la liste ne contient aucun champ de saisie), et Enter ouvre.

### Agir sur la ligne sélectionnée depuis la palette

Ces commandes agissent sur la ligne sélectionnée dans la fenêtre d’outils, si bien qu’elles peuvent être exécutées
depuis la palette ou associées à des touches :

- **GitHub : Ouvrir sur GitHub la ligne sélectionnée** (`github.openSelected`) ouvre la
  pull request, l’issue ou l’exécution sélectionnée dans le navigateur.
- **GitHub : Examiner la pull request sélectionnée** (`github.reviewSelectedPr`) et
  **GitHub : Récupérer la pull request sélectionnée** (`github.checkoutSelectedPr`)
  examinent ou récupèrent la pull request sélectionnée.
- **GitHub : Voir le journal des échecs de l’exécution sélectionnée** (`github.viewSelectedRunLog`)
  affiche le journal des jobs en échec de l’exécution sélectionnée.
- **GitHub : Afficher les jobs de l’exécution sélectionnée** (`github.showRunJobs`) et **GitHub :
  Télécharger les artefacts de l’exécution sélectionnée** (`github.downloadRunArtifacts`) entrent dans le détail
  de l’exécution sélectionnée ; voir [Jobs et artefacts d’une exécution](#a-runs-jobs-and-artifacts).

- **GitHub : Relancer l’exécution sélectionnée** (`github.rerunRun`) relance
  l’exécution sélectionnée. Une exécution encore en cours doit d’abord se terminer ou être annulée.
- **GitHub : Relancer les jobs en échec de l’exécution sélectionnée** (`github.rerunFailedJobs`)
  ne relance que les jobs en échec d’une exécution en échec.
- **GitHub : Annuler l’exécution sélectionnée** (`github.cancelRun`) annule une exécution en file d’attente
  ou en cours, après avoir demandé : une exécution annulée ne peut pas être reprise, seulement relancée
  depuis le début.
- **GitHub : Copier l’URL de la ligne sélectionnée** (`github.copyUrl`) copie l’URL GitHub
  de la pull request, de l’issue, de l’exécution ou de la notification sélectionnée.
- **GitHub : Marquer la notification sélectionnée comme lue** (`github.markNotificationRead`)
  marque la notification sélectionnée comme lue sur GitHub.

Sans ligne sélectionnée, chacune le signale et vous demande d’abord de sélectionner une ligne.

## Notifications

Le segment **Notifications** liste vos notifications GitHub pour ce dépôt
uniquement (celles des autres dépôts restent sur GitHub), les plus récentes en premier. Chaque ligne
affiche un point quand elle est non lue, ce sur quoi porte la notification (pull request,
issue, exécution de workflow ou suite de checks, version, discussion, commit), son titre, pourquoi
vous l’avez reçue (revue demandée, mention, assignée, auteur, commentaire, activité CI,
changement d’état, abonné, mention d’équipe, …) et depuis combien de temps elle a changé. Le
sélecteur d’état bascule entre **Non lues** et **Tous**.

Un double-clic ou `Enter` ouvre la notification : une pull request ouvre son onglet de revue,
comme le fait sa ligne dans Pull requests, et tout le reste s’ouvre sur GitHub dans votre
navigateur (une exécution de workflow ou une suite de checks ouvre la page Actions du dépôt).
Ouvrir une notification la marque comme lue sur GitHub. Le menu de la ligne propose **Marquer comme
lue**, ouvrir sur GitHub et copier l’URL.

- **GitHub : Marquer la notification sélectionnée comme lue** (`github.markNotificationRead`)
  marque la ligne sélectionnée comme lue sans l’ouvrir.
- **GitHub : Marquer toutes les notifications comme lues** (`github.markAllNotificationsRead`)
  marque comme lues toutes les notifications de ce dépôt, puis les liste à nouveau.

Les notifications nécessitent un jeton `gh` avec la portée `notifications` (ou `repo`). Quand
le jeton ne l’a pas, le segment le signale ; exécutez `gh auth refresh -s notifications`
et actualisez la liste. Editora n’interroge pas périodiquement les notifications et n’affiche pas de badge pour
elles : la liste est récupérée quand vous ouvrez le segment ou l’actualisez.

La fenêtre de GitLab a un segment **Liste des tâches** à la place ; voir
[GitLab](/docs/gitlab#the-to-do-list).

## Lire une exécution CI en échec

Un double-clic sur une exécution en échec, ou
l’exécution de **GitHub : Voir le journal des échecs CI…** (`github.viewRunLog`), charge le
journal des échecs de cette exécution dans un onglet **CI** de la console partagée
[Sortie](/docs/build-tools), avec les erreurs et les avertissements en couleur.

**Les cadres de pile sont cliquables.** Un journal CI affiche les chemins tels qu’ils
existaient sur le runner, comme
`/home/runner/work/your-repo/your-repo/src/main/java/…`, qui n’existe pas sur
votre machine. Editora les ramène vers votre copie locale en faisant correspondre
des suffixes relatifs au dépôt de plus en plus courts, si bien que cliquer sur un cadre dans un build
rouge ouvre le fichier à cette ligne.

Les journaux sont récupérés une seule fois, car le journal d’une exécution terminée ne grandit plus. Un journal
très volumineux est réduit à ses 3 000 dernières lignes, là où se trouve l’échec, avec une
note qui indique que la sortie antérieure a été omise. Le bouton **Arrêter** de la console arrête `gh`
pendant qu’un journal est encore en cours de téléchargement, tout comme le fait de demander un autre journal.

## Jobs et artefacts d’une exécution

Le menu de la ligne d’une exécution contient aussi **Afficher les jobs…** et **Télécharger les artefacts…**, pour toute
exécution, quel que soit son état.

**Afficher les jobs…** (`github.showRunJobs`) liste les jobs de l’exécution avec leur état et
la durée de chacun (ou *en cours*, *pas commencé*). Choisissez-en un pour voir son **journal
complet** dans l’onglet CI, avec les mêmes cadres de pile cliquables et la même fin de 3 000 lignes
qu’un journal des échecs. C’est le moyen d’accéder à un job qui a réussi. GitHub ne fournit le journal d’un
job qu’une fois l’exécution entière terminée (`gh run view --log` refuse
avant), si bien que pour un job encore en cours, ou un job d’une exécution qui continue, la
barre d’état le signale à la place ; sur GitLab, le journal d’un job en cours est affiché tel qu’il est
jusque-là.

**Télécharger les artefacts…** (`github.downloadRunArtifacts`) liste ce que l’exécution
a envoyé, avec la taille de chaque artefact. Choisissez-en un et un dossier : Editora
le télécharge et le décompresse à cet endroit (`gh run download`) dans un dossier au nom de
l’artefact, et la barre d’état indique où. Un artefact qui a dépassé sa durée de
conservation est listé comme *expiré* et n’est pas téléchargé, puisque GitHub n’a plus ses
fichiers. Dans un projet distant (SSH, WSL ou un conteneur), Télécharger les artefacts n’est pas
encore disponible : `gh` s’exécute sur l’hôte distant et y enregistrerait les fichiers.

Les pipelines de GitLab ont aussi les deux ; voir [GitLab](/docs/gitlab#a-pipelines-jobs-and-artifacts).

## Vérifications CI dans la barre d’état

Quand la branche actuelle a une pull request, la barre d’état affiche un indicateur compact des
vérifications (une coche, une croix ou un cercle, plus un nombre d’échecs) qui nomme la
pull request par son numéro. Il apparaît de lui-même : Editora récupère les vérifications une fois
par dépôt et par branche, sans attendre de commande. Son infobulle donne les nombres de vérifications
réussies, en échec, en attente et ignorées.

Tant qu’une vérification est en attente, l’indicateur se met à jour tout seul. Editora redemande
après 15 secondes, puis 30 secondes, 1 minute et 2 minutes, puis toutes les 5
minutes, et s’arrête au bout d’environ deux heures. Une interrogation qui arrive à échéance pendant que la fenêtre
n’a pas le focus attend qu’elle le retrouve. Une fois que plus rien n’est en attente, il n’y a
**aucune interrogation en arrière-plan** ; **GitHub : Actualiser** récupère à nouveau les vérifications.

L’indicateur nécessite `gh` 2.50 ou plus récent.

### La liste des vérifications

Cliquez sur l’indicateur, ou exécutez **GitHub : Afficher les vérifications de la pull request**
(`github.showChecks`), pour ouvrir une liste des vérifications de la pull request. Les vérifications en échec
viennent en premier, puis celles en attente. Chaque ligne affiche l’état de la vérification, son nom et
son workflow, avec :

- **Ouvrir**, qui ouvre cette vérification sur GitHub.
- **Voir le journal d’échec**, sur un job GitHub Actions en échec, qui charge le journal dans
  l’onglet **CI** comme décrit dans [Lire une exécution CI en échec](#reading-a-failed-ci-run).
  Une vérification signalée par un service externe n’a pas de
  journal que `gh` puisse récupérer, et ne propose donc que le lien.

La liste a son propre bouton **Actualiser** et s’utilise au clavier (Tab,
Enter, Escape).

Quand `gh` ne peut pas consulter les vérifications (hors ligne, une limite de débit, une connexion rejetée),
cela n’est pas interprété comme l’absence de pull request sur la branche : l’indicateur garde ce
qu’il affichait, la liste indique pourquoi la consultation a échoué, et Editora réessaie au bout de
quelques minutes (trois fois au maximum, puis sur **GitHub : Actualiser**). Une nouvelle tentative qui
arrive à échéance pendant que la fenêtre n’a pas le focus attend qu’elle le retrouve.

### Ce qu’Editora demande à GitHub de lui-même

En dehors des vérifications, Editora appelle `gh` sans qu’on le lui demande dans un seul cas. Pour décider s’il
faut afficher la fenêtre d’outils, il vérifie que `gh` est connecté et, une fois par
dépôt, demande à GitHub s’il existe une pull request ouverte, une issue ouverte ou
une exécution de workflow. Ces appels en arrière-plan ne font pas tourner la roue d’attente de la fenêtre d’outils et
ne sont pas écrits dans la transcription **GitHub** de la console Sortie.

## Le menu Git

**Git ▸ GitHub** est un sous-menu qui contient les commandes GitHub : la fenêtre d’outils et
ses segments, créer, examiner, récupérer et envoyer une revue, la liste des vérifications
et le journal des échecs CI, les actions sur les exécutions, **Ouvrir le fichier sur GitHub**, **copier l’URL de la
ligne sélectionnée** et **Actualiser**.

## Commandes

| Commande | Id |
| --- | --- |
| GitHub : Examiner le diff de la pull request… | `github.viewPrDiff` |
| GitHub : Envoyer une revue de pull request… | `github.submitReview` |
| GitHub : Récupérer la pull request… | `github.checkoutPr` |
| GitHub : Créer une pull request… | `github.createPr` |
| GitHub : Ouvrir le fichier sur GitHub | `github.openOnGitHub` |
| GitHub : Afficher les pull requests | `github.showPrs` |
| GitHub : Afficher les issues | `github.showIssues` |
| GitHub : Afficher les exécutions de workflow | `github.showRuns` |
| GitHub : Afficher les notifications | `github.showNotifications` |
| GitHub : Marquer la notification sélectionnée comme lue | `github.markNotificationRead` |
| GitHub : Marquer toutes les notifications comme lues | `github.markAllNotificationsRead` |
| GitHub : Afficher les vérifications de la pull request | `github.showChecks` |
| GitHub : Voir le journal des échecs CI… | `github.viewRunLog` |
| GitHub : Relancer l’exécution sélectionnée | `github.rerunRun` |
| GitHub : Relancer les jobs en échec de l’exécution sélectionnée | `github.rerunFailedJobs` |
| GitHub : Annuler l’exécution sélectionnée | `github.cancelRun` |
| GitHub : Afficher les jobs de l’exécution sélectionnée | `github.showRunJobs` |
| GitHub : Télécharger les artefacts de l’exécution sélectionnée | `github.downloadRunArtifacts` |
| GitHub : Copier l’URL de la ligne sélectionnée | `github.copyUrl` |
| GitHub : Actualiser | `github.refresh` |
| Fenêtre d’outils : GitHub | `tool.github` (`M-g p`) |
| GitHub : Activer/désactiver | `view.toggleGithub` |

## Limites

L’intégration ne peut faire que ce que `gh` peut faire, y compris ses appels `gh api`. Les commentaires sur des fichiers qui ne sont pas dans le
diff de la pull request ne sont pas pris en charge. Les diffs de pull request sont récupérés en entier plutôt que fichier
par fichier (voir [Grandes pull requests](#large-pull-requests) pour l’exception), et un fichier
sans modification de texte, comme un renommage, un changement de mode ou un fichier binaire, n’a pas de
diff à afficher.

L’intégration est aussi désactivée en [mode interface simple](/docs/workspace), avec
les autres fonctionnalités plus lourdes.

---
title: GitLab (alpha)
description: "Merge requests, issues et pipelines via votre propre CLI glab : examiner, récupérer, créer, approuver, commenter et lire les jobs en échec."
source: 228a9646f752
---

> **Alpha.** L’intégration GitLab est récente et a encore des aspérités. Elle est **désactivée par
> défaut** : activez-la dans **Paramètres → Contrôle de version → GitLab** (marquée
> *Alpha*) ou avec **GitLab : Activer/désactiver** (`view.toggleGitlab`).

Editora communique avec GitLab via la [CLI `glab`](https://gitlab.com/gitlab-org/cli)
que vous avez déjà installée et connectée. **Editora ne manipule jamais de jeton.** Il
appelle `glab`, comme l’[intégration GitHub](/docs/github) le fait avec `gh`, si bien que
gitlab.com et les instances GitLab autogérées fonctionnent toutes deux, sans aucune configuration
d’hôte qui lui soit propre.

Elle fonctionne comme l’intégration GitHub, avec le vocabulaire de GitLab : une **merge request**
là où GitHub a une pull request, un **pipeline** là où GitHub a une exécution de workflow,
et les **jobs** du pipeline de tête là où GitHub a des vérifications. Tout ce qui suit et
n’est pas décrit ici fonctionne comme l’indique la [page GitHub](/docs/github).

Une fois activée, elle reste invisible tant que toutes ces conditions ne sont pas remplies :

1. La [prise en charge de Git](/docs/git) est active.
2. `glab` est dans votre `PATH` (ou son emplacement est indiqué dans **Commande / chemin de glab** sur
   la page des Paramètres, ou avec **GitLab : Définir la commande glab…**, `gitlab.setCommand`).
3. `glab` est connecté (`glab auth status`).
4. L’un des dépôts distants du dépôt pointe vers un hôte GitLab : un hôte dont le nom contient `gitlab`,
   ou tout hôte sur lequel `glab` a un compte.
5. Le dépôt a une merge request ouverte, une issue ouverte ou un pipeline.

Si l’une de ces conditions n’est pas remplie, la fenêtre d’outils GitLab et l’indicateur de la barre d’état n’apparaissent
pas, et chaque commande en indique la raison.

## Connexion

L’authentification se fait en dehors de l’éditeur. Exécutez :

```bash
glab auth login
```

Pour une instance autogérée, ajoutez `--hostname gitlab.example.com`. Exécutez ensuite
**GitLab : Actualiser** (`gitlab.refresh`), ou utilisez simplement n’importe quelle commande GitLab : une
commande qui trouve `glab` absent ou déconnecté vérifie à nouveau.

## La fenêtre d’outils GitLab

**Fenêtre d'outils : GitLab** (`tool.gitlab`) ouvre une fenêtre semblable à celle de GitHub, avec
quatre segments :

- **Merge requests** : un double-clic (ou **Examiner le diff**) ouvre la merge request dans
  un onglet de revue ; **Récupérer** exécute `glab mr checkout`.
- **Issues** : s’ouvrent dans le navigateur.
- **Exécutions** (les pipelines) : **Voir le journal des échecs** affiche le journal des jobs en échec du pipeline
  (pas ceux qui sont autorisés à échouer) dans l’onglet CI de la console Sortie ; **Relancer les jobs en
  échec** relance ses jobs en échec et annulés ; **Relancer** démarre un nouveau
  pipeline sur la même branche ou étiquette ; **Annuler l’exécution** demande d’abord. Un pipeline
  qui attend un job manuel est affiché comme en attente ; il se démarre sur GitLab.
- **Liste des tâches** : vos tâches GitLab (to-do) pour ce projet ; voir
  [La liste des tâches](#the-to-do-list).

Le filtre d’état, **Les miens** (les merge requests et issues que vous avez ouvertes), la
zone de filtre, sa recherche sur GitLab et **en charger plus** fonctionnent comme sur GitHub.

## La liste des tâches

Le segment **Liste des tâches** (**GitLab : Afficher la liste des tâches**,
`gitlab.showNotifications`, aussi dans Git ▸ GitLab) est l’équivalent GitLab des
notifications de GitHub. Il liste vos tâches pour ce projet uniquement
(`glab api todos?project_id=:id`), les plus récentes en premier ; celles des autres projets restent
sur GitLab. Chaque ligne affiche un point tant que la tâche est en attente, ce sur quoi elle porte
(merge request, issue, commit, epic, design, alerte, …), son titre, pourquoi elle a été
créée (revue demandée, assignée, mention, qui vous est adressée, pipeline en échec,
approbation requise, fusion impossible, ajoutée par vous, …) et depuis combien de temps elle a
changé. Le sélecteur d’état bascule entre **En attente** et **Tous**, qui
liste aussi celles déjà faites.

Un double-clic ou `Enter` ouvre la tâche : une merge request ouvre son onglet de revue, comme
le fait sa ligne dans Merge requests, et tout le reste s’ouvre sur GitLab dans votre
navigateur. Ouvrir une tâche en attente la marque comme faite sur GitLab. Le menu de la ligne propose
**Marquer comme faite**, ouvrir sur GitLab et copier l’URL.

- **GitLab : Marquer la tâche sélectionnée comme faite** (`gitlab.markNotificationRead`)
  marque la tâche sélectionnée comme faite sans l’ouvrir.
- **GitLab : Marquer toutes les tâches de ce projet comme faites**
  (`gitlab.markAllNotificationsRead`) marque comme faites les tâches en attente de ce projet,
  une par une, puis les liste à nouveau. Le « mark all as done » propre à GitLab
  marquerait aussi comme faites les tâches de tous les autres projets, il n’est donc pas utilisé. Une tâche qui
  arrive pendant cette opération reste en attente.

La liste des tâches nécessite un jeton `glab` avec la portée `api`. Quand GitLab refuse
le jeton à cause de sa portée, le segment le signale ; reconnectez-vous avec `glab auth login`
en utilisant un tel jeton. Tout autre refus (un projet que vous ne pouvez pas voir, un compte
bloqué) est affiché tel que GitLab le donne. Editora n’interroge pas périodiquement les tâches et n’affiche pas de badge pour elles.

## Jobs et artefacts d’un pipeline

Le menu de la ligne d’un pipeline contient aussi **Afficher les jobs…** et **Télécharger les artefacts…**, pour
tout pipeline, quel que soit son état. Ils se trouvent dans la palette sous **GitLab : afficher les jobs
du pipeline sélectionné** (`gitlab.showRunJobs`) et **GitLab : télécharger les artefacts du
pipeline sélectionné** (`gitlab.downloadRunArtifacts`).

**Afficher les jobs…** liste les jobs du pipeline, chacun avec son stage, son état et la durée
de son exécution (ou *en cours*, *pas commencé*). Choisissez-en un pour voir son **journal complet** dans
l’onglet CI, tel qu’il est à ce moment-là, avec les mêmes cadres de pile cliquables et la même
fin de 3 000 lignes qu’un journal des échecs. C’est le moyen d’accéder à un job qui a réussi, ou à un job d’un
pipeline qui continue. Un job relancé n’est affiché qu’une fois, sous sa dernière tentative.

**Télécharger les artefacts…** liste les jobs du pipeline qui ont conservé une archive d’artefacts,
chacun nommé d’après son job et affiché avec la taille de l’archive. Choisissez-en un et un
dossier : Editora télécharge l’archive de ce job
(`glab api projects/:fullpath/jobs/<id>/artifacts`) et la décompresse à cet endroit, dans un dossier au nom
du job, et la barre d’état indique où. L’archive est récupérée par l’identifiant du
job, si bien que c’est toujours le job de ce pipeline, pas le dernier de ce nom sur
la branche. Une archive dont une entrée atterrirait en dehors de ce dossier (un chemin
`../`, un chemin absolu ou un chemin qui passe par un lien symbolique) est refusée
en entier, et rien n’est décompressé. Une archive qui a dépassé sa date d’expiration est listée comme
*expiré* et n’est pas téléchargée, puisque GitLab n’a plus ses fichiers.

## Examiner une merge request

L’onglet de revue affiche la description et les fichiers modifiés de la merge request, lus
depuis l’API GitLab. **Envoyer une revue…** propose **Commenter** et **Approuver** (GitLab
n’a pas de revue « request changes » qu’un client de l’API puisse envoyer). Une revue envoyée depuis l’onglet
est attachée au commit de tête qu’il a chargé : les commentaires de ligne que vous avez rédigés dans ses
diffs de fichiers sont envoyés comme discussions de diff sur ces lignes, puis le commentaire, puis
l’approbation, que GitLab refuse si de nouveaux commits ont été poussés entre-temps. Quand la
tête a bougé avant votre envoi, rien n’est envoyé et la ligne d’état indique
d’actualiser.

Les discussions de diff déjà présentes sur la merge request sont marquées sur leurs lignes, avec
**Répondre** et **Résoudre** / **Rouvrir**. Une discussion placée sur une tête antérieure est
listée comme obsolète, avec sa ligne d’origine.

GitLab ne conserve pas de marque « vu » par utilisateur que `glab` puisse lire, si bien que l’onglet de revue
n’a pas de cases **Vu** ni de lien **Modifications depuis votre dernière revue**.

## État du pipeline dans la barre d’état

Sur une branche avec une merge request ouverte, la barre d’état affiche les jobs du pipeline
de tête, résumés comme sur GitHub (✓, ✗ ou ○ avec les nombres), et interroge GitLab
tant que l’un d’eux est en attente. Les merge requests sont écrites comme GitLab les écrit
(`!12`), ici et partout ailleurs dans Editora. Cliquez dessus (ou exécutez **GitLab : afficher les vérifications de la merge request**,
`gitlab.showChecks`) pour la liste des jobs, avec un lien vers chacun et le journal de ceux
en échec.

## Créer une merge request

**GitLab : Créer une merge request…** (`gitlab.createPr`) ouvre le même formulaire que sur
GitHub, rempli à partir des commits de la branche et du modèle par défaut du projet
(`.gitlab/merge_request_templates/Default.md`). La branche cible, le brouillon,
les relecteurs, les personnes assignées et les étiquettes sont transmis à `glab mr create` ; la description passe par
son entrée standard.

## Ouvrir sur GitLab

**GitLab : Ouvrir le fichier sur GitLab** (`gitlab.openOnGitLab`) ouvre le fichier actif à
la ligne du curseur sur la branche actuelle.

## Limites connues de l’alpha

- Les textes dans les langues autres que l’anglais ont été adaptés de ceux de GitHub et doivent être relus par un
  locuteur natif.
- Une merge request dans un projet dont l’instance est accessible sur un port non standard
  est examinée via le dépôt distant que choisit `glab`, et non via l’adresse propre de la
  merge request.
- Une instance GitLab installée sous un sous-chemin (`example.com/gitlab/…`) n’est pas encore
  prise en charge pour les revues.

---
title: Revue de code
description: "Commentez des lignes des fichiers de votre dépôt, suggérez des modifications, et répondez aux fils de revue, résolvez-les ou écartez-les, dans l’éditeur et dans les diffs."
source: 53ce029cbda3
---

Editora vous permet de relire le code là où vous le lisez. Un **fil de revue** est un
commentaire sur une ou plusieurs lignes d’un fichier d’un dépôt Git, avec les réponses
qu’il a reçues. Les fils suivent leurs lignes à mesure que le fichier change, et signalent quand le code
dont ils parlaient a disparu. Ils vous appartiennent et restent sur cet ordinateur, sauf si vous
choisissez de [les garder dans le projet](#keeping-threads-in-the-project).

## Commenter des lignes

Sélectionnez les lignes (ou placez le curseur sur l’une d’elles) et exécutez **Ajouter un commentaire de revue**
(`review.addComment`), depuis la palette de commandes ou le menu contextuel de l’éditeur.
Écrivez le commentaire dans la zone qui s’ouvre ; il est en Markdown. **Commenter**
l’enregistre.

**Suggérer une modification** (`review.suggestChange`) commence le commentaire avec les
lignes sélectionnées dans un bloc de suggestion, comme sur GitHub :

````markdown
Use a clearer name.

```suggestion
    int retryCount = 3;
```
````

Modifiez les lignes du bloc pour leur donner la forme qu’elles devraient avoir. Tout commentaire peut
porter une suggestion de cette façon, une réponse aussi.

## Lire un fil et y répondre

Un fil s’affiche comme un marqueur après sa dernière ligne, à la manière du code lens d’un serveur de langage :
`💬 2 · Use a clearer name.` donne le nombre de commentaires et le début
du premier. Cliquez dessus, ou exécutez **Afficher le fil de revue** (`review.showThread`) avec
le curseur sur ses lignes, pour ouvrir sa carte sous les lignes. La carte affiche chaque
commentaire avec son auteur et son heure, et ce que propose une suggestion. Depuis la carte, vous
pouvez :

| Bouton | Ce qu’il fait |
| --- | --- |
| **Répondre** | Ajoute ce que vous avez écrit dans la zone. Répondre à un fil résolu ou écarté le rouvre. |
| **Résoudre** / **Rouvrir** | Marque le fil comme terminé, ou comme n’étant plus terminé. |
| **Écarter…** | Ferme le fil sans y donner suite, avec la raison que vous indiquez. La raison est conservée. |
| **Appliquer la suggestion** | Remplace les lignes du fil par la dernière suggestion, en une seule modification qu’Annuler reprend, et résout le fil. Rien n’est enregistré avant que vous enregistriez. |
| **Modifier** | Change votre dernier commentaire dans le fil. |
| **Supprimer** | Supprime le fil et tous ses commentaires, après confirmation. |

**Commentaire de revue suivant** (`review.next`) et **Commentaire de revue précédent**
(`review.previous`) déplacent le curseur d’un fil à l’autre dans le fichier, et
reprennent au début ou à la fin aux extrémités.

![Un fil de revue ouvert sur la ligne 50 de Shelf.java : le chemin et la ligne, le commentaire Round the subtotal to cents before it goes into total avec son auteur et son heure, un champ de réponse, et les boutons Répondre, Résoudre, Écarter, Appliquer la suggestion, Corriger avec l’agent, Modifier et Supprimer](/screenshots/docs/review-comment.png "Le fil d’un commentaire, ouvert à sa ligne.")

## Quand le code change

Un fil est ancré au texte de ses lignes et à un peu de ce qui les
entoure, comme l’est une [note personnelle](/docs/bookmarks-notes). Les modifications déplacent son marqueur
avec les lignes ; quand vous enregistrez, le fil est conservé là où se trouvent maintenant ses lignes.
Quand ses lignes sont modifiées ou supprimées, le fil est **obsolète** : sa carte
le dit, et **Appliquer la suggestion** est refusé, puisque les lignes qu’elle remplacerait
ne sont plus là. Si les lignes reviennent, par une annulation ou un revert, le fil
revient aussi.

Un fichier que vous renommez ou déplacez dans la fenêtre d’outils Projet emporte ses fils avec lui,
et un dossier aussi. **Enregistrer sous** crée une copie sans fils à elle : l’original
les garde.

## Dans un diff

Dans un diff côte à côte dont un côté est votre fichier tel qu’il est sur le disque (un fichier
comparé avec HEAD, une branche ou une révision, ou une modification de l’arbre de travail), la
gouttière de ce côté marque les lignes qui ont un fil. Un clic sur la marque ouvre le
fichier au fil avec sa carte. **Ajouter un commentaire de revue** et **Suggérer une
modification** fonctionnent là aussi, avec le curseur ou la sélection du côté de votre fichier.

## Relire plusieurs fichiers

Une revue de plusieurs fichiers (**Examiner les changements de travail**, **Examiner les changements
indexés**, un stash, deux révisions ou un fichier de patch) les liste par type : le code source
d’abord, puis les tests, la configuration, la documentation, et les fichiers générés comme les fichiers de verrouillage
et les sorties minifiées ou compilées. Dans le code source et dans les tests, un fichier
qu’un autre fichier de la revue utilise passe avant ce fichier, pour que vous lisiez ce qui est
utilisé avant ce qui l’utilise : un fichier compte comme utilisé quand un autre le nomme (son nom
de fichier sans l’extension, comme mot entier). Les fichiers de texte brut et les fichiers dont les
noms font moins de trois caractères sont exclus de ce tri, et les fichiers qui
s’utilisent mutuellement, ou n’utilisent rien, gardent leur ordre.

Les fichiers générés sont d’abord masqués : **Afficher N fichiers générés** sous la liste
les fait revenir, atténués, et **Masquer les fichiers générés** les masque de nouveau. Une revue
qui ne contient que des fichiers générés les affiche tous. Quand la revue contient plus d’un
type, un petit intitulé marque où commence chaque type.

**Diff : Demander à l’agent une visite guidée de la revue** envoie les diffs de la revue, dans cet
ordre, à l’[Agent IA](/docs/ai) et lui demande ce que fait la modification, où elle a le
plus de chances d’être fausse, et dans quel ordre la lire. Il est demandé à l’agent de ne
modifier aucun fichier. Quand l’Agent IA est désactivé mais que les actions IA sont activées, la même
visite guidée est écrite par les actions IA à la place ; quand les deux sont désactivés, la barre d’état
indique ce qu’il faut activer. Jusqu’à 80 000 caractères de diff sont envoyés ; l’invite indique
combien de fichiers ont été laissés de côté.

**Diff : Visite guidée de la revue avec les actions IA** utilise toujours les actions IA (le
fournisseur et le modèle de Paramètres → Actions IA) : la visite guidée s’affiche au fil de l’eau dans un nouvel
onglet `walkthrough.md` présenté comme un aperçu Markdown, comme **IA : Expliquer
la sélection**, et se termine par le fournisseur et le modèle qui l’ont écrite.

## Fichiers vus

Une revue de plusieurs fichiers (**Examiner les changements de travail**, **Examiner les changements
indexés**, un stash ou deux révisions) a une case à côté de chaque fichier pour le marquer comme vu,
et compte les fichiers vus jusqu’ici. Marquer le fichier que vous lisez passe
au suivant que vous n’avez pas vu. **Diff : Marquer le fichier de la revue comme vu**
fait la même chose au clavier.

Les marques sont conservées par dépôt dans le dossier de configuration d’Editora, jamais dans le
projet, si bien qu’une revue que vous rouvrez s’en souvient. Un fichier dont le diff a changé
depuis que vous l’avez marqué s’affiche de nouveau comme non vu. Pour les pull requests, voir
[GitHub](/docs/github) : leurs marques sont celles de GitHub.

## La fenêtre Commentaires de revue

**Fenêtre d’outil : Commentaires de revue** (`tool.reviews`) liste les fils du
dépôt du fichier actif, par fichier. Tapez pour filtrer par chemin, texte ou auteur.
**Résolus et écartés** affiche aussi ceux-là. **Enter** ou un double clic ouvre
un fil à ses lignes avec sa carte, **Delete** le supprime, et le menu de chaque ligne
propose **Ouvrir**, **Résoudre** ou **Rouvrir**, et **Supprimer**.

![Shelf.java avec un marqueur de commentaire et ses premiers mots à la fin de la ligne 50, et la fenêtre Commentaires de revue à droite listant ce fil ouvert sous son fichier, avec un champ de filtre et une bascule Résolus](/screenshots/docs/review-comments-window.png "La fenêtre Commentaires de revue liste les fils du projet par fichier.")

## Agents

Un agent connecté via [MCP](/docs/mcp#review-comments), comme Claude Code,
peut lire les fils, ajouter les siens sur les lignes qu’il a relues, répondre, et résoudre un
fil une fois qu’il a fait ce que le fil demande, avec une note qui le dit. Ses
commentaires portent son nom ; un constat qu’il marque d’une gravité affiche celle-ci en premier,
`◆ IMPORTANT · Off by one`, et sa carte indique la catégorie. Vous y répondez, les résolvez
ou les écartez comme n’importe quel autre fil.

Dans Claude Code, `/mcp__editora__review_changes` lui demande de relire vos
modifications non validées et d’y laisser ses constats, et
`/mcp__editora__fix_open_comments` lui demande de traiter les fils ouverts
(voir [Prompts MCP](/docs/mcp#prompts)).

## Constats

Un constat est un fil qu’un agent a marqué d’une gravité : bloquant, important,
mineur ou détail. **Constats** dans la fenêtre Commentaires de revue
(`review.toggleFindings`) ne liste que ceux-là, de tous les fichiers ensemble, les plus
graves en premier. Le menu de chaque ligne, comme la carte, propose :

| Ligne | Ce qu’elle fait |
| --- | --- |
| **Corriger avec l’agent** | Envoie au panneau [Agent IA](/docs/ai#ai-agent) ce qu’il faut corriger : le fichier et ses lignes tels qu’ils sont maintenant, chaque commentaire, et la suggestion s’il y en a une. Résolvez le fil une fois que c’est fait. |
| **Copier l’invite de correction** | Copie le même texte, à coller dans un agent dans un terminal, comme Claude Code. Il contient l’identifiant du fil, pour qu’un agent qui dispose des outils MCP d’Editora puisse résoudre le fil lui-même. |
| **Écarter…** | Ferme le constat avec votre raison. |

**Corriger le fil de revue avec l’agent** (`review.fixWithAgent`) et **Copier l’invite de
correction** (`review.copyFixPrompt`) font la même chose pour le fil sous le curseur.
Elles fonctionnent sur n’importe quel fil, un de vos commentaires aussi.

Un constat écarté reste écarté : un agent qui tente d’ajouter de nouveau un constat sur
les mêmes lignes est refusé et reçoit votre raison.

### Envoyer tous vos commentaires d’un coup

**Envoyer les commentaires de revue à l’agent** (`review.sendWaitingToAgent`, sous IA →
Revoir avec l’agent, et **Envoyer à l’agent** en haut de la fenêtre Commentaires de revue) envoie à l’Agent
IA chaque fil ouvert du dépôt que vous relisez dont le dernier mot est
le vôtre, en un seul message, fichier par fichier et ligne par ligne. Commentez les lignes d’un
diff à mesure que vous le lisez, puis envoyez-les toutes : les corrections de l’agent reviennent comme son
tour suivant, que vous relisez comme n’importe quel autre. Le bouton compte les fils
en attente. Chaque fil est envoyé une seule fois ; répondez-y (après la réponse de l’agent, par exemple)
et il attend de nouveau. Un constat de l’agent lui-même ne lui est pas renvoyé tant que vous n’y avez pas
répondu. Résolvez chaque fil une fois qu’il est traité.

## Garder les fils dans le projet

Les fils sont conservés dans `reviews.json` dans le
[dossier de configuration](/docs/configuration) d’Editora, par dépôt : privés, pour vous et cet
ordinateur. Activez **Paramètres → Git → Garder les commentaires de revue dans le projet** pour
conserver plutôt les fils de chaque dépôt dans son propre `.editora/reviews.json`,
que vous pouvez committer et partager. Les fils déjà écrits restent là où ils ont été
écrits.

Toutes les fenêtres partagent une seule copie des fils d’un dépôt. Quand le fichier change
sur le disque (un pull, un changement de branche, le commit d’un coéquipier), vos modifications y sont fusionnées
fil par fil et commentaire par commentaire, si bien que celles d’aucun côté ne sont perdues. Si
le fichier ne peut pas être lu, par exemple parce qu’une fusion y a laissé des marqueurs de conflit,
ou qu’une version plus récente d’Editora l’a écrit, Editora n’écrit jamais par-dessus : la barre d’état
indique pourquoi, vos nouveaux commentaires sont gardés en mémoire, et ils sont ajoutés au fichier
dès qu’il peut de nouveau être lu (la prochaine fois que vous ouvrez un des fichiers du
dépôt).

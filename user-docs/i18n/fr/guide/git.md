---
title: Git
description: "L’intégration Git native : branches, barres de modification, commits, conflits, pull et push, journal, blame, remisages, étiquettes et patchs."
source: 5ba83cc7ed4c
---

La prise en charge de Git dans Editora appelle le `git` installé sur votre machine, sans
bibliothèque embarquée. Elle est **activée par défaut** ; désactivez-la dans **Paramètres → Contrôle de version →
Git** ou avec `view.toggleGit`. Si `git` n’est pas installé, l’intégration reste
inactive.

## Intégration Git

- La **barre d’état** affiche la branche actuelle avec les compteurs d’avance et de retard. Cliquez dessus
  pour une liste déroulante qui permet de changer de branche ou d’en créer, de faire un pull, un fetch et un push. En dehors d’un
  dépôt, elle indique « Pas de Git » et propose d’en cloner un ou d’en initialiser un nouveau. Pendant qu’une fusion,
  un rebase, un cherry-pick ou un revert est en cours, elle le nomme (`main · MERGING`).
  Un dépôt dans lequel Git refuse de travailler (par exemple « dubious ownership ») est
  signalé avec la raison donnée par Git dans la barre d’état et dans la fenêtre Commit.
- Les **barres de modification de la gouttière** marquent les lignes ajoutées et modifiées par rapport à HEAD ; les lignes
  supprimées apparaissent comme un fanion d’angle en haut de la ligne qui les suit. Survolez une
  barre pour voir le diff de ce bloc, ou cliquez dessus pour une carte avec des actions (voir
  [Modifications dans l’éditeur](#changes-in-the-editor)). Les onglets de l’éditeur sont teintés selon
  l’état Git de leur fichier, et la minicarte marque les lignes modifiées.
- L’**arborescence du projet marque les fichiers selon leur état Git**, à la manière d’IntelliJ : un préfixe d’une
  lettre (M / A / D / R / U) et une couleur, ajouté (vert), modifié (bleu), supprimé
  (gris), renommé (violet), non suivi (olive), avec les dossiers modifiés teintés. Les
  lignes de la fenêtre Commit utilisent les mêmes lettres et couleurs, si bien que les deux se lisent
  de la même façon. Elle se met à jour quand vous modifiez, indexez, validez ou changez de branche.
- La fenêtre d’outils **Commit** (`M-4` dans Emacs, Alt+0 ou Ctrl+K dans IntelliJ
  IDEA) regroupe les fichiers indexés, modifiés et non suivis
  avec indexer, désindexer, abandonner et une zone de commit (Ctrl/Cmd+Enter pour valider).
  Voir [La fenêtre Commit](#the-commit-window).
- Une fenêtre d’outils **Journal Git** (`C-x v S-l`), l’historique Git du fichier actif
  (**Afficher l’historique Git du fichier**, `git.fileHistory`, `C-x v l`), des **annotations blame** dans
  une colonne de la gouttière (à activer ou désactiver avec `git.toggleBlame`), et les **remisages**
  (`git.stashes`).

Dans l’historique Git d’un fichier, double-cliquez sur un commit ou appuyez sur Enter pour ouvrir ce que ce
commit a changé dans le fichier. **Comparer avec la copie de travail** dans le menu de la ligne
ouvre plutôt la comparaison modifiable : la visionneuse de diff complète, avec les contrôles de ligne,
de bloc, de fichier entier, Résultat, Annuler et Enregistrer. Voir
[Historique Git d’un fichier](#git-history-of-one-file). Les révisions qu’Editora enregistre
lui-même à chaque enregistrement sont une fonctionnalité distincte,
l’[Historique local](/docs/local-history).

| Action | Commande | Touche Emacs | Autres jeux de raccourcis |
| --- | --- | --- | --- |
| Valider (ouvrir la fenêtre Commit) | `git.commit` | `C-x v v` | VS Code : Ctrl+Shift+G |
| Changer de branche (liste déroulante) | `git.switchBranch` | `C-x v b s` | IntelliJ : Ctrl+Shift+\` |
| Nouvelle branche | `git.newBranch` | `C-x v b c` | — |
| Pull | `git.pull` | `C-x v S-=` | IntelliJ : Ctrl+T |
| Push | `git.push` | `C-x v S-p` | IntelliJ : Ctrl+Shift+K |
| Fetch | `git.fetch` | (palette) | — |
| Modification suivante / précédente dans le fichier | `git.nextChange` / `git.previousChange` | `C-x v ]` / `C-x v [` | VS Code : Alt+F5 / Alt+Shift+F5 ; IntelliJ : Ctrl+Alt+Shift+Down / Ctrl+Alt+Shift+Up |
| Journal Git | `tool.gitLog` | `C-x v S-l` | IntelliJ : Alt+9 |
| Afficher l’historique Git (les commits du fichier actif) | `git.fileHistory` | `C-x v l` | CUA, Sublime Text, VS Code, IntelliJ : Ctrl+Alt+Shift+H |
| Activer ou désactiver les annotations blame | `git.toggleBlame` | `C-x v g` | — |
| Cloner un dépôt | `git.clone` | (palette) | — |
| Créer un dépôt dans un dossier | `git.init` | (palette) | — |
| Actualiser | `git.refresh` | (palette) | — |

La colonne **Touche Emacs** donne le jeu de raccourcis Emacs par défaut ; **Autres jeux de raccourcis** donne
les combinaisons que lient les jeux de raccourcis CUA, Sublime Text, VS Code et IntelliJ IDEA (— quand
aucun n’en lie). Sur macOS, ceux-ci utilisent surtout ⌘ à la place de Ctrl ; la
[référence des raccourcis](/keybindings) liste tous les jeux de raccourcis.

Le menu **Git** garde les actions quotidiennes au premier niveau (Commit, Valider et
pousser, Push, Pull, Fetch, Changer de branche, Journal Git, et Continuer / Ignorer / Abandonner)
et regroupe le reste dans des sous-menus : Modifications, Branches, Dépôts distants et arbres de travail, Étiquettes,
Remisage, Patchs, Historique et blame, Historique local, Comparer et GitHub.

Le clonage demande une URL et une destination, puis ouvre un fichier du clone (son
README s’il existe) pour que Git s’active sans créer de projet. Le formulaire de clonage
accepte aussi une branche (vide signifie la branche par défaut du dépôt distant), une profondeur de clone superficiel (vide signifie
tout l’historique), et une option pour cloner les sous-modules. La destination peut commencer par
`~` ou être relative ; les dossiers parents manquants sont créés, et un dossier vide existant
est accepté.

**Git : Initialiser un dépôt…** (`git.init`) crée un dépôt dans un dossier que vous
choisissez. Un dossier qui se trouve déjà dans un dépôt Git est refusé, et la
barre d’état nomme le dépôt auquel il appartient, si bien qu’un dépôt n’est jamais créé
par accident à l’intérieur d’un autre.

Le changement de branche, le pull et le push rechargent les tampons ouverts non modifiés dont les fichiers ont changé
sur le disque. Les changements de branche, l’abandon de modifications et le remisage ne remplacent jamais en silence une copie ouverte
modifiée ; les tampons supprimés et modifiés restent disponibles pour être récupérés. Annuler ou
abandonner les modifications d’un fichier conserve d’abord son texte actuel dans
l’[Historique local](/docs/local-history), et est refusé si cette
copie ne peut pas être faite. Les chemins Git sont
transmis littéralement, y compris les noms qui ressemblent à des options ou contiennent des caractères
inhabituels, et les entrées en conflit restent visibles tant qu’une fusion n’est pas résolue.
Les modifications de l’historique et les actualisations revalident aussi le fichier actif et l’état de l’arbre de travail
avant d’appliquer leur résultat.

Editora utilise le `git` de votre `PATH` ; **Git : Définir la commande git**
(`git.setCommand`) ou le champ **Commande git** de Paramètres → Contrôle de version →
Git le fait pointer ailleurs, et une valeur vide revient à celui du `PATH`. La
ligne **Détecté** de cette page affiche la version trouvée ou, quand rien ne s’exécute au
chemin que vous avez indiqué, **Aucun git à** ce chemin. **Activer Git** reste utilisable dans
les deux cas. Tant que Git est désactivé, les lignes blame, **Mode de pull** et **Fetch
automatique** de la page sont grisées ; le chemin de la commande reste modifiable.

### Identifiants

Editora ne demande jamais lui-même de mot de passe, de phrase secrète de clé ni de
confirmation de clé d’hôte, et les commandes Git ne lancent jamais d’éditeur externe et n’attendent jamais un
terminal : une commande qui aurait besoin d’une réponse tapée là échoue avec la raison donnée par Git
à la place. Configurez d’abord l’authentification en dehors d’Editora : un assistant d’identification (credential helper) pour les dépôts distants
HTTPS, un agent SSH qui détient votre clé, et une connexion depuis un terminal pour que la
clé d’hôte soit connue. Un programme askpass graphique (`SSH_ASKPASS`) pose toujours la question dans sa
propre fenêtre quand vous faites un clone, un fetch, un pull ou un push. Quand un dépôt distant refuse de vous
connecter, l’erreur indique ce qu’il faut configurer.

Les commits et étiquettes signés (`commit.gpgSign`, `tag.gpgSign`) nécessitent un pinentry
graphique, comme pinentry-gnome3, pinentry-qt ou pinentry-mac. Un pinentry
uniquement en terminal (pinentry-curses ou pinentry-tty) peut poser la question dans le terminal depuis lequel gpg-agent a été
lancé, où personne ne regarde, et le commit attend alors jusqu’à expiration
du délai.

## La fenêtre Commit

La fenêtre Commit (`tool.commit` ; `M-4` dans Emacs, Alt+0 ou Ctrl+K dans IntelliJ
IDEA, ⌘K sur macOS) liste les fichiers **Indexés**, **Modifications** et
**Non suivis**, chaque ligne avec son nombre de lignes ajoutées et supprimées. Son en-tête
indique combien de commits attendent d’être poussés ou tirés, ou que la branche
n’a pas encore été publiée. Quand il n’y a rien à valider mais que la branche a
des commits qui manquent à sa branche amont, la liste le dit sous *Rien à valider — l’arbre de travail
est propre* (*2 commits à pousser vers origin/main*) avec un bouton **Push** ; une
branche sans branche amont garde seulement le `↑ publish` de l’en-tête.

![La fenêtre d’outils Commit à côté de l’éditeur : Shelf.java sous Modifications avec les compteurs de lignes +3 −2, deux entrées non suivies, les cases Amend et Sign-off et un message de commit en cours de saisie ; la gouttière de l’éditeur marque les lignes modifiées](/screenshots/docs/git-commit.png "La fenêtre Commit liste les modifications et les fichiers non suivis avec leurs compteurs de lignes ; la gouttière de l’éditeur montre les mêmes modifications.")

- **Espace** indexe ou désindexe les lignes sélectionnées ; sur un en-tête de groupe, elle agit sur
  tout le groupe. Les menus de groupe proposent **Indexer tout le groupe**, **Tout désindexer**
  (`git.unstageAll`) et **Abandonner toutes les modifications…** (`git.discardAll`), qui
  ramène les fichiers suivis au dernier commit et supprime les fichiers non suivis après une
  confirmation. Les deux conservent d’abord une copie de chaque fichier dans l’[Historique local](/docs/local-history),
  et rien n’est abandonné si une copie ne peut pas être faite.
- **Amend** (`git.commitAmend`) fait remplacer le dernier commit par le prochain.
  Rien n’a besoin d’être indexé pour ne changer que son message. Si le commit est
  déjà sur le dépôt distant, la fenêtre indique que le modifier nécessitera un push
  forcé.
- **Valider et pousser** (`git.commitAndPush`) crée le commit puis pousse la branche.
  Un commit qui échoue ne pousse rien.
- **Sign-off** (`git.toggleSignOff`) ajoute une ligne `Signed-off-by`
  (`git commit -s`). Le choix est mémorisé pour le dépôt jusqu’à la fermeture
  d’Editora.
- **Valider maintenant** (`git.commitNow`) valide les modifications indexées avec le message
  de la zone, comme le fait le bouton Commit, où que se trouve le clavier.
- Un **guide de longueur** sous le message affiche la longueur du sujet et compte les lignes
  du corps trop longues, selon la convention 50/72. Ce n’est qu’un conseil, et il ne bloque jamais
  un commit.
- **Messages de commit récents…** (`git.commitMessageHistory`) remet dans la zone un message que vous
  avez validé plus tôt dans cette session. Quand le dépôt a un
  `commit.template`, la zone part de ce modèle et ses lignes de commentaire sont laissées en dehors
  du commit.
- **Annuler le dernier commit…** (`git.undoLastCommit`) retire le dernier commit de la
  branche, garde ses modifications indexées et remet son message dans la zone de commit
  (`git reset --soft HEAD~1`). Il demande d’abord, et avertit quand le commit est
  déjà sur le dépôt distant. Un commit de fusion ou le premier commit d’une branche ne
  s’annule pas de cette façon.

Ctrl/Cmd+Enter ne fait rien quand rien n’est indexé ou pendant qu’un commit est
en cours. La liste conserve sa sélection, ses groupes repliés et sa position de défilement à mesure
que l’état se met à jour.

## Opérations en cours et conflits

Une fusion, un rebase, un cherry-pick ou un revert qui s’arrête en cours de route est affiché dans la
barre d’état et sous forme de bandeau en haut de la fenêtre Commit, avec **Continuer**,
**Ignorer** et **Abandonner**.

| Action | Commande | Touche Emacs |
| --- | --- | --- |
| Continuer une fois les conflits résolus | `git.continueOperation` | (palette) |
| Ignorer le commit sur lequel un rebase, un cherry-pick ou un revert s’est arrêté | `git.skipOperation` | (palette) |
| Abandonner et revenir à l’état d’avant | `git.abortOperation` | (palette) |
| Ouvrir l’outil de résolution pour le fichier actif | `merge.resolve` | (palette) |

Toute commande Git qui s’arrête sur des conflits (pull, fusion, rebase, revert,
cherry-pick, stash pop ou patch à 3 voies) ouvre la fenêtre Commit avec les
fichiers en conflit dans leur propre groupe **Conflits**. Chacun dispose de :

- **Résoudre les conflits…**, qui ouvre l’[outil de résolution à trois
  voies](/docs/diff-merge#merge-conflicts). Appliquer une
  résolution complète enregistre le fichier et l’indexe, ce qui le retire du groupe.
- Des actions qui gardent un côté en entier. Elles sont nommées selon ce que les côtés signifient dans
  l’opération en cours : **Accepter la nôtre** / **Accepter la leur** dans une fusion,
  **Garder la version de l’amont (ours)** / **Garder la version de mon commit (theirs)** dans un rebase, et
  **Accepter la version du commit (theirs)** dans un cherry-pick ou un revert.
- **Marquer comme résolu**, pour un fichier que vous avez corrigé à la main.

Avec plusieurs fichiers en conflit sélectionnés, **Accepter notre version pour les conflits sélectionnés…**
(`git.acceptOursSelected`) et **Accepter leur version pour les conflits sélectionnés…**
(`git.acceptTheirsSelected`) les résolvent tous avec un même côté, après avoir demandé.

La validation est bloquée tant que des conflits ne sont pas résolus. Quand une fusion est prête à
se conclure, la zone de commit est préremplie avec le message préparé par Git.

## Pull et push

Le **Mode de pull** (Paramètres → Contrôle de version → Git, ou `git.setPullMode`) décide
comment `git.pull` intègre les commits distants :

- **Fast-forward uniquement** (par défaut) ne réécrit ni ne fusionne jamais rien. Quand
  la branche et sa branche amont ont divergé, le pull propose **Rebase** ou
  **Fusionner** pour ce seul pull.
- **Rebase** rejoue vos commits locaux par-dessus les commits distants.
- **Fusion** réunit les deux historiques par un commit de fusion.

`git.pullRebase` et `git.pullMerge` font le pull d’une seule façon, quel que soit le paramètre.
Les pulls en rebase et en fusion transportent les modifications non validées avec `--autostash` et
indiquent ce qu’il en est advenu ; si leur réapplication provoque des conflits, elles restent dans le
remisage et les conflits apparaissent dans la fenêtre Commit.

| Action | Commande | Touche Emacs | Autres jeux de raccourcis |
| --- | --- | --- | --- |
| Pousser la branche actuelle | `git.push` | `C-x v S-p` | IntelliJ : Ctrl+Shift+K |
| Pousser vers un autre dépôt distant ou sous un autre nom de branche | `git.pushTo` | (palette) | — |
| Pousser toutes les étiquettes locales qui manquent au dépôt distant | `git.pushTags` | (palette) | — |

Le premier push d’une branche la publie vers le dépôt distant de push configuré dans Git
(le `pushRemote` de la branche, puis le `pushDefault` du dépôt) ou vers le
seul dépôt distant du dépôt. Une branche dont la branche amont porte un autre nom (`feat`
qui suit `origin/main`) est poussée vers une branche de son propre nom sur ce dépôt distant,
qui devient alors sa branche amont ; elle n’est jamais poussée sur l’autre branche. Un push
refusé parce que le dépôt distant a des commits que vous n’avez pas propose **Pull, puis push**,
**Forcer (avec lease)** ou Annuler ; il n’y a pas de commande séparée de push forcé. Le
push forcé utilise toujours `--force-with-lease` (et `--force-if-includes` avec Git
2.30 ou plus récent) et nomme la seule branche qu’il remplace : il est refusé si la branche
distante a bougé depuis votre dernier fetch, ou si un fetch en arrière-plan a apporté des commits
que vous n’avez jamais eus en local.

Le clone, le fetch, le pull et le push n’attendent jamais de réponse dans un terminal, et sous
Linux, Git s’exécute sans terminal de contrôle. Quand un programme askpass graphique
est configuré (`SSH_ASKPASS`, avec un affichage sous Linux), ssh demande une phrase secrète de clé ou
une nouvelle clé d’hôte dans sa fenêtre. Sinon, ssh s’exécute en mode batch, sauf si vous définissez une
commande ssh à vous (`core.sshCommand` ou `GIT_SSH_COMMAND`) : une clé d’hôte qui
n’est pas encore connue, ou une clé dont la phrase secrète n’est pas dans votre agent ssh, échoue
immédiatement avec le message de ssh (« Host key verification failed. ») — connectez-vous une fois depuis un
terminal, ou ajoutez la clé à votre agent, puis réessayez. Sous Windows, le mode batch
utilise le ssh fourni avec Git for Windows. Un dépôt distant dont les refspecs de push
(`remote.<name>.push`) poussent toutes `HEAD`, comme le `HEAD:refs/for/main` de Gerrit,
les conserve, push forcés compris. Les autres refspecs de push (notes, une branche fixe,
`refs/heads/*`) ne décident pas de la destination de la branche actuelle : Editora nomme la
branche, si bien qu’un push n’envoie jamais seulement des notes et ne force jamais le push de toutes les branches.

### Fetch automatique

**Fetch automatique** (Paramètres → Contrôle de version → Git, ou
`git.toggleAutoFetch`) fait un fetch du dépôt actif en arrière-plan pour que
les commits entrants apparaissent sans que vous le demandiez. Il est désactivé par défaut ; l’intervalle est de 10
minutes, sauf si vous le changez (`git.setAutoFetchInterval`). Le fetch en arrière-plan
ne pose jamais de question, et ne s’exécute que dans un dossier approuvé ou dans un dépôt où vous avez
fait un fetch, un pull ou un push pendant la session. Un dépôt sur un
[hôte distant](#repositories-on-a-remote-host) reçoit son fetch sur cet hôte, par son
`git`, selon la même règle.

## Branches

La liste déroulante des branches a un champ de recherche au-dessus de trois sections : **Actions** (Nouvelle
branche, Pull, Fetch, Push, etc.), puis les branches **Locales** avec la
branche actuelle en premier, puis les branches **Distantes**, regroupées par dépôt distant quand il y en a
plusieurs. Elle s’ouvre avec la branche actuelle sélectionnée (avec une HEAD détachée, ou
**Locales** replié, rien de ce qu’Enter exécuterait n’est sélectionné). Cliquer sur une ligne
extrait la branche. Choisir une branche distante bascule sur une branche locale
qui la suit, quel que soit son nom (celle du même nom
d’abord). Une branche extraite dans un autre [arbre de travail](#remotes-and-worktrees) est
ignorée, puisque Git n’extrait pas deux fois la même branche. Quand aucune branche locale
libre ne la suit, une nouvelle branche de suivi est créée sous le nom de la branche
distante ; si une branche locale de ce nom existe déjà (elle suit autre
chose, ne suit rien, ou est extraite dans un autre arbre de travail), un
nom est demandé pour la nouvelle branche de suivi. Le bouton `⋯` d’une ligne, un
clic droit ou la touche Menu ouvre ses actions ; les mêmes actions se trouvent dans la
palette et sous **Git ▸ Branches**.

Chaque section se replie sur son en-tête : cliquez sur l’en-tête, ou sélectionnez-le et appuyez sur
Enter, ← ou →. Un en-tête replié indique combien de lignes il masque, et le choix est
mémorisé avec l’espace de travail. Taper dans le champ de recherche parcourt toutes les
sections, repliées ou non.

![La fenêtre des branches au-dessus d’un fichier Java : un champ de recherche, une section Actions avec Nouvelle branche, Update Project (Pull), Fetch, Push, Stash Changes, Unstash et Commit avec leurs combinaisons, puis Locales avec master coché et sa branche amont origin/master, et Distantes avec origin/master](/screenshots/docs/git-branches.png "La fenêtre des branches : les actions d’abord, puis les branches locales et distantes, chaque section repliable.")

| Action | Commande |
| --- | --- |
| Nouvelle branche à partir de n’importe quelle branche ou étiquette, en basculant dessus ou non | `git.newBranchFrom` |
| Extraire une étiquette, une branche ou un commit par son nom | `git.checkoutRevision` |
| Renommer une branche locale | `git.renameBranch` |
| Fusionner une branche dans la branche courante | `git.mergeBranch` |
| Rebaser la branche courante sur une autre | `git.rebaseOnto` |
| Réécrire les commits récents de la branche ([rebase interactif](#interactive-rebase)) | `git.interactiveRebase` |
| Passer en revue les fichiers qui diffèrent de la branche courante | `git.compareBranch` |
| Définir ou retirer la branche amont | `git.setUpstream` / `git.unsetUpstream` |
| Supprimer une branche locale | `git.deleteBranch` |
| Supprimer une branche sur son dépôt distant | `git.deleteRemoteBranch` |

La suppression d’une branche locale demande toujours d’abord ; quand elle a des commits qui ne sont pas
fusionnés dans la branche courante, la question indique combien. Une branche extraite
dans un autre arbre de travail n’est pas proposée à la suppression, et sa ligne Supprimer indique
où elle est extraite. La suppression sur le dépôt distant demande toujours. Une branche locale
dont la branche amont a été supprimée est marquée « (disparue) ».

Une nouvelle branche créée à partir d’une autre (**Nouvelle branche à partir de**) ne suit jamais son point de
départ, même depuis une branche distante comme `origin/main` ; définissez sa branche amont quand
vous la poussez. La fusion et le rebase transportent les modifications non validées avec
`--autostash`, comme les pulls ; si leur réapplication provoque des conflits, elles restent dans le
remisage et les conflits apparaissent dans la fenêtre Commit. Extraire une étiquette ou un
commit signale la HEAD détachée. Quitter une HEAD détachée qui a des commits qu’aucune
branche ni étiquette ne retient — en changeant de branche, en extrayant une révision, une étiquette ou une
branche distante, en créant une nouvelle branche et en basculant dessus, ou en transformant un remisage en
branche — demande d’abord, puisque
ensuite seul le reflog y mène.

### Rebase interactif

**Git : Rebase interactif…** (`git.interactiveRebase`) demande le commit le plus ancien
à réécrire, parmi les cent derniers de la branche en remontant jusqu’à sa fusion la plus récente
(une fusion, et les commits derrière elle, ne peuvent pas être réécrits ici) ; dans le Journal Git,
**Rebase interactif à partir d’ici** dans le menu d’un commit
(`git.log.interactiveRebase`) part de ce commit. Le formulaire le liste avec
chaque commit qui le suit, du plus ancien au plus récent. Chaque ligne est l’une des actions suivantes :

| Action | Touche | Ce qu’elle fait |
| --- | --- | --- |
| Garder | `p` | Garde le commit tel quel |
| Reformuler | `r` | Le garde avec le message que vous écrivez dans la zone en dessous |
| Fusionner | `s` | L’intègre au commit du dessus, en gardant les deux messages |
| Intégrer | `f` | L’intègre au commit du dessus, en abandonnant son message |
| Abandonner | `d`, `Delete` | Le laisse de côté |

`Alt+Up` et `Alt+Down`, ou les boutons fléchés, déplacent le commit sélectionné.
**Lancer le rebase** (`Ctrl+Enter`) exécute le plan ; il reste grisé tant que le
plan ne peut pas s’exécuter, par exemple une fusion (squash) sans commit gardé au-dessus, et dit pourquoi.
Quand certains des commits sont déjà sur la branche amont, le formulaire indique
combien au-dessus de la liste : les réécrire change un historique que d’autres ont peut-être déjà,
et la branche nécessitera un push forcé. Un plan trop long pour une seule ligne de
commande (beaucoup de commits avec de longs messages ; Windows en permet bien moins que Linux ou
macOS) est refusé avant le démarrage de git.
Les modifications non validées sont transportées, comme un pull les transporte ; si leur réapplication
provoque des conflits, elles restent dans le remisage, la fenêtre Commit s’ouvre sur les
conflits, et la barre d’état le signale.

Aucun éditeur ne s’ouvre en chemin : les messages que vous avez écrits sont ceux que les commits
reçoivent, quel que soit ce que nomment `GIT_EDITOR` ou `GIT_SEQUENCE_EDITOR`. Un conflit arrête le
rebase comme tout rebase s’arrête, et la fenêtre Commit vous guide
([opérations en cours](#operations-in-progress-and-conflicts)). Si vous ignorez
un commit reformulé ou fusionné qui s’est arrêté sur un conflit, son nouveau message part
avec lui : aucun autre commit n’est modifié. Une plage
qui contient un commit de fusion est refusée : le rebase interactif ici ne réécrit pas les
fusions.

## Dépôts distants et arbres de travail

**Gérer les dépôts distants…** (`git.remotes`) liste les dépôts distants du dépôt avec leurs
URL de fetch et de push, et permet d’en ajouter, d’en renommer, de les rediriger (Définir l’URL), d’en faire un fetch, de les élaguer et
de les retirer ; chaque action est aussi une commande (`git.addRemote`,
`git.renameRemote`, `git.setRemoteUrl`, `git.pruneRemote`, `git.removeRemote`)
qui agit sur le dépôt distant sélectionné dans le gestionnaire tant qu’il est ouvert, ou sur celui que vous
choisissez. **Git ▸ Dépôts distants et arbres de travail** contient les variantes de pull, Push vers, Pousser les étiquettes,
Fetch d’un dépôt distant, le fetch automatique et les deux gestionnaires. **Fetch d’un dépôt distant…**
(`git.fetchRemote`) fait un fetch d’un dépôt distant et élague ses branches supprimées ; un fetch
ou un élagage lancé depuis le gestionnaire est signalé dans la barre d’état et laisse le
gestionnaire fermé.

**Gérer les arbres de travail…** (`git.worktrees`) liste les arbres de travail du dépôt et permet
d’en ajouter un (pour une branche existante ou une nouvelle ; un dossier relatif est créé
à côté du dépôt), d’en ouvrir un dans une nouvelle fenêtre, d’en retirer un, et d’élaguer les entrées
dont le dossier manque (`git.addWorktree`, `git.openWorktree`,
`git.removeWorktree`, `git.pruneWorktrees`). En ajouter un nécessite une branche : le nom
de la nouvelle branche, ou la branche existante ou le commit à extraire. Retirer un arbre de travail
supprime son dossier et garde sa branche et ses commits ; s’il contient des fichiers modifiés ou
non suivis, une nouvelle confirmation est demandée avant de les supprimer. Un arbre de travail ouvert dans une nouvelle
fenêtre devient un projet ; quand Editora retire ou élague cet arbre de travail dans la
même session, le projet qu’il a créé disparaît aussi (un projet que vous aviez déjà est conservé).
Dans un dépôt sur un [hôte distant](#repositories-on-a-remote-host), les arbres de travail
sont ajoutés et retirés sur cet hôte, et Ouvrir dans une nouvelle fenêtre indique qu’il n’ouvre que les arbres de travail
locaux.

## Étiquettes

| Action | Commande |
| --- | --- |
| Nouvelle étiquette sur le commit sélectionné dans le Journal Git, ou sur HEAD | `git.tag.create` |
| Basculer sur une étiquette | `git.tag.checkout` |
| Pousser une étiquette | `git.tag.push` |
| Supprimer une étiquette | `git.tag.delete` |

Les mêmes actions se trouvent dans le menu contextuel d’une ligne de commit du Journal Git. Une nouvelle étiquette
avec un message est annotée ; laisser le message vide crée une étiquette légère.
Supprimer une étiquette ne la retire qu’en local.

## Modifications dans l’éditeur

Les marques de la gouttière sont aussi le moyen de travailler sur une modification à la fois, par rapport
à HEAD.

| Action | Commande | Touche Emacs | Autres jeux de raccourcis |
| --- | --- | --- | --- |
| Aller à la modification suivante / précédente | `git.nextChange` / `git.previousChange` | `C-x v ]` / `C-x v [` | VS Code : Alt+F5 / Alt+Shift+F5 ; IntelliJ : Ctrl+Alt+Shift+Down / Ctrl+Alt+Shift+Up |
| Aperçu de la modification au curseur | `git.peekChange` | (palette) | — |
| Rétablir la modification au curseur | `git.revertHunk` | (palette) | — |
| Indexer la modification au curseur | `git.stageHunk` | (palette) | — |
| Indexer / désindexer tout le fichier | `git.stageFile` / `git.unstageFile` | (palette) | — |
| Abandonner les modifications du fichier | `git.discardFile` | (palette) | — |

Suivante et précédente reviennent au début ou à la fin du fichier et indiquent la position
(« Modification 2 sur 5 »). Cliquer sur une barre de modification, ou **Aperçu de la modification au curseur**, ouvre une
carte qui montre les anciennes et les nouvelles lignes avec **Rétablir le bloc**, **Indexer le bloc**, **Copier
l’ancien texte**, **Ouvrir le diff**, et Précédente / Suivante. Tant que la carte est ouverte, **Voir
la modification suivante** et **Voir la modification précédente** (`git.peekNextChange`,
`git.peekPreviousChange`) la déplacent, et `git.copyPeekedOldLines` copie ses anciennes
lignes.

![Shelf.java avec deux lignes modifiées marquées dans la gouttière et la carte d’aperçu de celle au curseur : Ajouté, modification 2 sur 2, la ligne de l’arbre de travail en vert, et les boutons Précédente, Suivante, Rétablir le bloc, Indexer le bloc, Copier l’ancien texte et Ouvrir le diff](/screenshots/docs/git-peek-change.png "Aperçu de la modification au curseur montre un bloc par rapport à HEAD avec les boutons pour le rétablir ou l’indexer.")

**Rétablir le bloc** remet les lignes de HEAD dans le tampon comme une modification ordinaire
annulable ; rien n’est écrit sur le disque. **Indexer le bloc** enregistre d’abord le fichier
puis n’indexe que cette modification. Les barres de modification et les annotations blame suivent
les insertions et suppressions non enregistrées à mesure que vous tapez.

## Journal Git

Le Journal Git (`tool.gitLog`, `C-x v S-l`) liste les commits de la branche actuelle et
en charge davantage à mesure que vous faites défiler, une page à la fois, si bien qu’il atteint tout l’historique
(`git.log.loadMore` fait la même chose depuis le clavier).

![Le Journal Git agrandi : un graphe des commits à côté du hash de chaque ligne, les libellés de branche et d’étiquette, le sujet, l’auteur et la date, et en dessous les détails et les fichiers modifiés du commit de fusion sélectionné](/screenshots/docs/git-log.png "Le Journal Git avec son graphe des commits ; les détails et les fichiers du commit sélectionné sont en dessous.")

- **Toutes les branches** (`git.log.toggleAllBranches`) liste les commits de chaque
  branche, dépôt distant et étiquette.
- Un **graphe des commits** est dessiné à côté des lignes quand la liste est un simple parcours de
  l’historique. Il est masqué pour un historique de fichier, un résultat de recherche et une liste
  filtrée.
- La **zone de détails** affiche le message complet du commit sélectionné, son auteur, sa date, son
  hash, ses parents et ses références, au-dessus des fichiers qu’il a modifiés.
- **Enter** sur un commit (`git.log.reviewCommit`) ouvre tout ce qu’il a changé comme
  une seule revue multifichier. Avec deux commits sélectionnés, **Comparer les commits sélectionnés**
  (`git.log.compareSelected`) passe en revue la différence entre eux.
- Le menu contextuel d’un commit contient Copier le hash, Basculer (checkout), Nouvelle branche à partir d’ici…, Nouvelle
  étiquette…, Annuler le commit, Cherry-pick, Réinitialiser la branche actuelle ici et Créer
  un patch…. Annuler (revert) ou faire un cherry-pick d’un commit de fusion demande d’abord quel parent est
  la ligne principale. Les commandes de palette `Git Log: …` correspondantes agissent sur le commit sélectionné
  dans le journal visible ; quand le journal est masqué, elles l’ouvrent et demandent un commit.
- L’**historique d’un fichier** suit le fichier à travers les renommages.

### Historique Git d’un fichier

**Afficher l’historique Git du fichier** (`git.fileHistory` ; `C-x v l`, ou Ctrl+Alt+Shift+H dans les
autres jeux de raccourcis, ⌃⇧⌘H sur macOS) liste les commits qui ont modifié le fichier actif, dans la fenêtre d’outils
Journal Git sous une puce **Historique Git : nom**. Il se trouve aussi dans le menu d’un onglet, dans
l’arborescence du projet et dans **Git ▸ Historique et blame**.

- **Enter** ou un double-clic sur un commit ouvre ce qu’il a changé dans ce fichier.
  Le menu de la ligne commence par **Afficher les différences** et **Comparer avec la copie de travail**,
  et contient toujours **Passer le commit en revue** pour le commit entier.
- Le **✕** de la puce, ou Escape dans la liste des commits, revient au journal de la branche.
- **Charger plus** poursuit à travers tout l’historique du fichier, par pages de 200
  commits.
- Une recherche trouve aussi les commits antérieurs à un renommage. Elle couvre les 5 000 commits
  les plus récents de l’historique du fichier, et la liste le signale quand les plus anciens n’ont pas été
  parcourus. Un terme `path:` est ignoré dans un historique de fichier, et la barre d’état le
  signale.
- Un fichier non suivi ou pas encore validé indique qu’il n’a aucun commit, et un
  clone superficiel indique sous sa dernière ligne que l’historique plus ancien n’est pas disponible
  en local.
- Dans la liste des fichiers sous le commit, Enter compare cette révision avec le
  fichier de travail. Quand le fichier n’existe plus dans l’arbre de travail, c’est la
  modification du commit qui est affichée à la place.

Taper dans la zone de filtre restreint les commits déjà chargés. Appuyer sur **Enter**
à cet endroit (ou **Git : Rechercher dans tout l’historique**, `git.log.searchHistory`) recherche dans tout
l’historique ce qu’indique la zone ; `git.log.search` demande d’abord les termes :

| Terme | Signification |
| --- | --- |
| tout autre mot | texte du message ; chaque mot doit correspondre |
| `author:name` | le nom ou l’adresse e-mail de l’auteur contient `name` |
| `content:text` | les commits qui ajoutent ou retirent `text` |
| `since:date`, `until:date` | tout ce que Git lit comme une date |
| `path:glob` | les commits qui touchent un chemin correspondant, depuis la racine du dépôt |

Les termes sont séparés par des blancs, les guillemets doubles gardent les blancs à l’intérieur d’un terme, et
la correspondance ignore la casse. Une recherche en cours est annulée quand vous la remplacez ou
l’effacez.

**Réinitialiser** (Soft, Mixed ou Hard) indique combien de commits quittent la branche et
combien d’entre eux ne sont pas sur la branche amont, et demande avant d’en abandonner.
Annuler (revert) un commit de fusion demande quel parent est la ligne principale.

## Blame

`git.toggleBlame` (`C-x v g`) affiche le dernier commit, l’auteur et la date de chaque ligne,
dans une colonne de la gouttière ; **Annoter le fichier actuel** (`git.annotate`) l’active. `git.blameShowCommit` ouvre le diff du commit qui a modifié en dernier
la ligne du curseur.

![Un fichier Java avec la gouttière blame activée : chaque ligne affiche son auteur et sa date, et les trois lignes modifiées affichent You · Uncommitted changes](/screenshots/docs/git-blame.png "Les annotations blame dans la gouttière ; les lignes que vous n’avez pas encore validées le signalent.")

- **Annoter la révision précédente** (`git.blamePreviousRevision`) ouvre le fichier tel
  qu’il était avant le commit auquel la ligne du curseur est attribuée, annoté à son tour, pour que
  vous puissiez remonter l’histoire d’une ligne.
- **Ignorer les changements d’espaces** (`git.blame.ignoreWhitespace`) passe outre les
  commits qui n’ont changé que des espaces (`git blame -w`).
- **Détecter les lignes déplacées et copiées** (`git.blame.detectMoves`) suit les lignes
  déplacées ou copiées à l’intérieur des fichiers et entre eux (`git blame -M -C`).
- Un fichier `.git-blame-ignore-revs` à la racine du dépôt est utilisé automatiquement
  quand le paramètre `blame.ignoreRevsFile` de Git ne nomme aucun fichier. Un `blame.ignoreRevsFile`
  dans votre configuration Git globale qui nomme un fichier absent de ce dépôt est
  ignoré, si bien qu’il n’empêche pas le blame ici. Il en va de même sur un
  [hôte distant](#repositories-on-a-remote-host), où c’est la configuration Git de l’hôte
  qui est lue.

Les deux bascules s’appliquent à la fenêtre dans laquelle elles sont réglées.

## Permaliens

**Copier le permalien** (`git.copyPermalink`, dans **Git ▸ Historique et blame**) copie
l’adresse web du fichier actuel au commit HEAD, avec les lignes sélectionnées
(ou la ligne du curseur) marquées, prête à coller dans une discussion ou une issue. Sur la
[Carte du projet](/docs/project-map), il se trouve dans le menu d’une carte de code et dans le
menu d’un fichier ou d’un dossier (`projectMap.copyPermalink`).

- Il fonctionne avec les dépôts distants GitHub, GitLab, Bitbucket (Cloud, et Server / Data Center),
  Gitea, Forgejo, Codeberg, sourcehut et Azure DevOps, sur le dépôt distant que
  suit la branche (sinon `origin`, sinon le premier). Un dépôt distant SSH dont l’hôte est un
  alias de `~/.ssh/config` (`git@github-work:org/repo.git`) mène à l’hôte que
  l’alias représente, et `ssh.github.com` à github.com.
- Sur GitHub, un lien avec des lignes vers un fichier que GitHub affiche rendu (Markdown, un
  notebook, SVG, CSV) ouvre sa vue source, où les lignes sont marquées.
- Les lignes restent justes quand le fichier a des modifications non enregistrées ou non validées au-dessus
  d’elles. Quand aucune des lignes sélectionnées n’est validée, le lien mène au fichier
  entier.
- La barre d’état affiche le lien copié, indique quand HEAD n’est pas encore poussé
  (le lien fonctionne une fois qu’il l’est), et dit pourquoi il n’y en a pas : pas de dépôt, pas de
  commit, pas de dépôt distant sur un hébergeur web, ou un fichier pas encore validé.

## Remisages

**Remiser les modifications…** (`git.stash`) accepte un message facultatif et trois options :
inclure les fichiers non suivis, ne remiser que les modifications indexées (Git 2.35 ou plus récent), et
garder les modifications indexées dans l’index.

**Remisages…** (`git.stashes`) liste chaque remisage avec les fichiers qu’il contient. Enter
affiche les modifications d’un remisage sous forme de revue, et chaque remisage peut être appliqué, désempilé,
supprimé, transformé en branche, ou voir son nom copié. `git.stashPop` applique
et retire le dernier remisage, `git.unstash` applique celui que vous choisissez, et
`git.stashDrop` en supprime un. Les autres actions choisissent chacune d’abord un remisage : **Désempiler
et supprimer un remisage…** (`git.stashPopChosen`), **Afficher les modifications d’un remisage…** (`git.stashShow`),
**Créer une branche depuis un remisage…** (`git.stashBranch`) et **Copier le nom d’un remisage…**
(`git.stashCopyName`).

Un remisage qui s’applique avec des conflits est conservé, et les fichiers en conflit apparaissent dans
la fenêtre Commit. Un remisage qui écraserait des modifications locales n’est pas appliqué.

## Patchs

**Créer un patch…** (`git.createPatch`) écrit les modifications indexées, les modifications
non indexées ou un commit que vous choisissez sous forme de patch, dans un fichier ou dans un nouveau tampon sans titre.
**Créer un patch…** sur une ligne du Journal Git (`git.log.createPatch`) fait la même chose pour
ce commit.

**Appliquer un patch…** (`git.applyPatch`) applique un fichier `.patch`/`.diff`, ou le
tampon actif s’il s’agit d’un patch, à l’arbre de travail ou à l’index. Le patch
est d’abord vérifié : un patch qui ne s’applique pas ne change rien, affiche le message de Git,
et propose **Essayer une fusion à 3 voies**, qui applique ce qui s’applique et laisse des marqueurs de conflit
là où ça ne s’applique pas. Ces conflits apparaissent dans la fenêtre Commit comme tous
les autres.

Pour lire un patch avant de l’appliquer, voir
[Diff et fusion](/docs/diff-merge#diff-viewer).

## Dépôts sur un hôte distant

Un dépôt dans un [dossier distant](/docs/remote) fonctionne comme un dépôt local, une fois
que son hôte [peut exécuter des commandes](/docs/remote#allowing-a-host-to-run-commands) :
branche et compteurs d’avance et de retard, fichiers modifiés, barres de modification, journal et blame,
indexation de fichiers entiers ou de blocs isolés, validation, branches, remisages, et fetch,
pull et push. Chaque commande est le propre `git` de l’hôte, exécuté sur la même connexion
SSH avec les identifiants de l’hôte (ses clés SSH et ses assistants d’identification) ;
rien ne pose de question, si bien qu’un dépôt distant HTTPS qui exige un mot de passe échoue au lieu de
le demander. Pour utiliser un autre `git` que celui du `PATH` de l’hôte, réglez
**Git** pour cet hôte dans Paramètres → Distant ; *Git : Définir la commande git* ne vaut que pour cette
machine.

Un projet distant peut contenir d’autres dépôts : un dépôt imbriqué, un sous-module
ou un autre arbre de travail. Les actions Git de l’arborescence du projet et du menu d’onglet sur leurs
fichiers agissent sur le dépôt auquel le fichier appartient, comme en local. Editora demande
à l’hôte où se trouvent les dépôts du projet à l’ouverture du projet, après un
clonage ou une initialisation, et quand l’arborescence du projet est actualisée. Tant que l’hôte n’a pas
répondu, un fichier situé dans le dossier du dépôt actuel est considéré comme en faisant partie.

Dans la fenêtre d’un projet distant, **Cloner** clone sur cet hôte dans un dossier que vous
tapez tel que l’hôte le nomme (`~` y désigne le dossier personnel du compte) ; le formulaire propose
le dossier parent du projet, et le bouton Parcourir, qui choisit un dossier local,
est masqué. **Initialiser un dépôt** (`git.init`) le crée
aussi sur l’hôte. La fenêtre d’outils et les commandes [GitHub](/docs/github) utilisent le
propre `gh` de l’hôte, connecté sur celui-ci.

Un dépôt dans un projet dont les outils [s’exécutent dans un conteneur](/docs/remote#tools-in-a-container)
ou [dans une distribution WSL](/docs/remote#tools-in-wsl-windows) fonctionne de la même façon,
avec le `git` qui s’y trouve ainsi que sa configuration et ses identifiants. Les paramètres
ignore-revs du blame y fonctionnent comme sur un hôte.

## Ce qui s’exécute automatiquement

Certaines commandes Git s’exécutent sans que vous le demandiez : l’état, le diff de la gouttière, le journal, le blame
et la lecture du contenu des fichiers ont lieu quand vous ouvrez des fichiers et changez d’onglet. Editora exécute
ces lectures en arrière-plan de sorte que la configuration propre d’un dépôt ne puisse pas lancer de
programme par leur biais. `core.fsmonitor` et les hooks sont neutralisés, les pilotes de diff externes
et textconv sont désactivés, et Git n’attend jamais une invite de terminal.
Un clone partiel reçoit aussi l’instruction de ne pas récupérer à la demande les objets manquants ; cela nécessite
Git 2.45 ou plus récent (ou une version de maintenance 2.39.4–2.44.1), et les versions plus anciennes
l’ignorent.

Les pilotes de filtre, choisis par `.gitattributes`, s’exécutent quand Git doit recalculer le hash
d’un fichier modifié. Dans un dossier que vous n’avez pas [approuvé](/docs/trusted-folders),
les lectures en arrière-plan vident ceux que définit le propre `.git/config` du dépôt,
si bien qu’un dépôt extrait d’une archive ne peut pas nommer un programme à exécuter de cette façon ;
ceux de votre propre configuration Git (Git LFS, par exemple) s’exécutent normalement. Dans un
dossier approuvé, tous les filtres s’exécutent.

Les commandes que vous lancez vous-même (commit, checkout, pull, push et les autres) ne sont
pas restreintes, si bien que vos hooks s’exécutent comme dans un terminal. Un nom de révision
qui commence par `-` est refusé au lieu d’être transmis à Git, où il serait
lu comme une option.

Aucune des lectures automatiques ne contacte un dépôt distant. La seule commande réseau qu’Editora
lance de lui-même est le [fetch automatique](#automatic-fetch) facultatif, qui est
désactivé par défaut.

## Voir ce qui a été exécuté

La console **Sortie** (`tool.buildOutput`) a un onglet **Git** qui contient une
transcription de ce qu’Editora a exécuté pour vous : la ligne de commande, sa sortie, et
son code de sortie et sa durée.

Elle consigne les commandes que vous avez *demandées* : commit, push, pull, fetch, checkout,
stash et clone. Elle laisse de côté les lectures `status` et `diff` relancées à chaque
changement d’onglet, changement de focus et enregistrement, qui les noieraient.

Le clone, le fetch, le pull et le push ouvrent l’onglet Git dès qu’ils démarrent et affichent la
commande en cours : la ligne de commande `git`, puis la progression propre à Git (counting,
receiving, resolving, writing) mise à jour sur place, puis la ligne de sortie. Pendant qu’une commande
s’exécute, le bouton **Arrêter** de l’onglet ou `git.cancel` l’annule. Une commande qui échoue
fait aussi passer l’onglet au premier plan. Une commande locale qui réussit ne le fait pas, si bien qu’une action du
Journal Git laisse le journal visible et que la transcription est là quand vous ouvrez la
fenêtre.

Un push, un pull, un commit ou une autre commande Git encore en cours quand vous fermez sa
fenêtre se termine tout seul. S’il échoue ensuite, aucune boîte de dialogue ne s’ouvre, puisque personne ne pourrait la voir. Une autre fenêtre
Editora ouverte le signale à la place, dans sa barre d’état et son journal des messages, comme une erreur
non lue qui nomme le projet, avec la sortie de Git sur une ligne : *Push : échec (dans la
fenêtre de site, désormais fermée) : remote: rejected by policy · …*. Si aucune autre
fenêtre n’est ouverte, l’échec va dans le
[journal de l’application](/docs/troubleshooting#seeing-errors-in-a-packaged-build).

Après un pull, la transcription liste les fichiers qu’il a modifiés. Cliquer sur le graphe
des modifications d’un fichier (`4 ++--`) ouvre un diff de ce fichier entre le commit sur lequel vous étiez
et celui que le pull a apporté ; cliquer sur le nom du fichier ouvre le fichier.

Pour comparer des fichiers et résoudre des conflits de fusion, voir
[Diff et fusion](/docs/diff-merge). Pour les pull requests, les revues et les exécutions CI, voir
[GitHub](/docs/github).

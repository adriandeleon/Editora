---
title: Fichiers distants (SFTP)
description: "Modifiez des fichiers sur un hôte SSH, et exécutez-y Git, les builds, les serveurs de langage et les débogueurs, dans un conteneur ou dans WSL."
source: 7f8a20a4bcd7
---

Editora peut modifier des fichiers sur un hôte distant via **SSH/SFTP**. Un dossier distant
s’ouvre comme un projet dans sa propre fenêtre, et à partir de là l’édition, la coloration
syntaxique, la recherche, les signets, les notes et l’aperçu fonctionnent tous à travers le réseau. Enregistrer
écrit directement sur le serveur, sans boîte de dialogue quand la copie du serveur n’a pas changé. Si elle
a changé depuis que vous avez ouvert ou enregistré le fichier pour la dernière fois, Editora demande avant de
l’écraser.

Sur un hôte que vous autorisez à exécuter des commandes, les outils que pilote Editora s’exécutent **sur cet
hôte**, via la même connexion SSH : Git et `gh`, ripgrep, les builds, les tests et
Exécuter, les [outils externes](/docs/external-tools), les serveurs de langage, les débogueurs, et
la surveillance des modifications extérieures. Voir
[Ce qui fonctionne à distance, et ce qui ne fonctionne pas](#what-works-remotely-and-what-doesnt).

Un projet sur cette machine peut aussi faire exécuter ses outils ailleurs, pendant que vous modifiez
ses fichiers ici : dans un conteneur Docker ou Podman où le dossier est monté (voir
[Les outils dans un conteneur](#tools-in-a-container)), ou, sous Windows, dans la
distribution WSL qui contient le dossier (voir
[Les outils dans WSL (Windows)](#tools-in-wsl-windows)).

Ou bien le projet reste sur cette machine et seuls ses programmes s’exécutent sur un hôte : un
[déploiement](/docs/deployments) copie ce qui a changé dans un dossier sur cet hôte avant
chaque exécution, puis exécute, compile et débogue le programme dans cette copie.

## Se connecter

| Action | Commande |
| --- | --- |
| Se connecter à un hôte | `remote.connect` |
| Gérer les connexions enregistrées | `remote.manageConnections` |
| Ouvrir un fichier distant par son URI | `remote.openFile` |
| Se déconnecter | `remote.disconnect` |

![La boîte de dialogue Se connecter en SFTP au-dessus de l’éditeur, avec les champs Hôte, Port, Utilisateur, Authentification, Fichier de clé, Secret et Chemin](/screenshots/docs/remote-connect.png "Connexion à un hôte en SFTP.")

`remote.connect` (*Distant : Se connecter en SFTP…*) ouvre un formulaire pour l’hôte, le port,
l’utilisateur, la méthode d’authentification et le dossier à ouvrir (vide : le dossier personnel). Le
formulaire n’a pas de champ de mot de passe : un mot de passe, la phrase secrète d’une clé ou un code 2FA est
demandé pendant la connexion, quand le serveur ou la clé en a besoin (voir
[Authentification](#authentication)). En cas de succès, le dossier distant s’ouvre comme un
[projet dans sa propre fenêtre](#remote-folders-as-projects), avec la fenêtre d’outils Projet
qui affiche son arborescence. La fenêtre depuis laquelle vous vous êtes connecté reste telle quelle. Avec
les projets désactivés (Paramètres → Espace de travail), le dossier est monté comme
arborescence Projet de la fenêtre actuelle à la place. Les connexions sont mémorisées dans
`connections.json`.

### Les hôtes de votre configuration SSH

Quand `~/.ssh/config` nomme des hôtes, le formulaire a un bouton **Depuis ssh config**
qui les liste : chaque nom d’hôte unique d’une ligne `Host`, dans l’ordre du fichier (les motifs
comme `*.example.com` sont omis). Choisissez-en un, ou tapez un nom que la configuration
connaît, et le formulaire affiche sous les champs ce que la configuration en dit, sous la forme
`From ~/.ssh/config: HostName … · ProxyJump … · IdentityFile …`, et remplit
ses champs **Utilisateur** et **Port** jusqu’à ce que vous tapiez vous-même dans ces champs.

La connexion suit ensuite la configuration comme le fait `ssh` :

- **HostName**, **Port** et **User** décident où elle va et sous quelle identité.
- **ProxyJump** se connecte d’abord via l’hôte de rebond. La clé de l’hôte de rebond est
  vérifiée par rapport à `known_hosts` elle aussi, et fait l’objet de la même question si elle est
  nouvelle.
- Les clés **IdentityFile** sont proposées par une connexion Automatique, avant les clés
  par défaut ; **IdentitiesOnly yes** laisse les clés par défaut de côté.
- **IdentityAgent** choisit l’[agent SSH](#ssh-agent).
- Les lignes **Include** sont suivies, motifs glob compris (`Include conf.d/*`, sous Windows
  aussi). Un nom relatif se trouve sous `~/.ssh`, et les fichiers d’un glob sont lus dans
  l’ordre de leurs noms.

Les sections `Match` sont ignorées, car Editora ne peut pas évaluer leurs conditions,
et le reste du fichier est lu ; les options définies seulement dans une section `Match` ne
s’appliquent pas. `ProxyCommand` n’est pas pris en charge. Une configuration qui ne peut pas être lue du tout est
ignorée, et la connexion continue comme s’il n’y en avait aucune. Le fichier, et chaque
fichier qu’il inclut, est relu quand il change.

![Le formulaire Se connecter en SFTP au-dessus de shelf.py : l’hôte staging choisi dans le menu Depuis ssh config, le port 2222 et l’utilisateur ada remplis depuis la configuration, la connexion Automatique (comme ssh), le chemin /srv/shelf, et sous les champs la ligne From ~/.ssh/config: HostName staging.example.com · IdentityFile /home/ada/.ssh/id_ed25519](/screenshots/docs/remote-ssh-config.png "Un hôte de ~/.ssh/config : le formulaire affiche ce que la configuration en dit.")

### Quand une connexion échoue

Une connexion qui échoue dit pourquoi, dans une boîte de dialogue avec des conseils et le message
sous-jacent :

- **Impossible de joindre** l’hôte : nom inexistant, rien n’écoute sur le port,
  ou aucune route depuis ce réseau.
- L’hôte **n’a pas répondu à temps**.
- **La clé d’hôte de** l’hôte **a changé** : voir
  [Vérification de la clé d’hôte](#host-key-verification).
- L’hôte **n’a pas accepté la connexion** : aucune des méthodes essayées n’a été acceptée.

Tout autre cas affiche **Impossible de se connecter à** l’hôte, avec le message du
serveur. Annuler une question de connexion, ou refuser la clé d’un nouvel hôte, affiche seulement
**Connexion à** l’hôte **annulée** dans la barre d’état.

**Se déconnecter** ferme toutes les connexions de la fenêtre, pas seulement celle qui est montée,
et ferme la connexion SSH elle-même plutôt que seulement son canal de fichiers. Quand des
onglets distants ont des modifications non enregistrées, la commande les nomme et demande d’abord ; leurs onglets restent
ouverts mais ne peuvent pas être enregistrés avant que vous vous reconnectiez.

## Les dossiers distants comme projets

Un dossier distant est un projet comme un dossier local : il est listé avec vos autres
projets dans le sélecteur de projet (`project.switch`), et il a sa propre fenêtre,
ses propres onglets et sa propre disposition enregistrés, et son propre statut [approuvé](/docs/trusted-folders).
Un dossier sur un serveur et un dossier local de même chemin sont approuvés
séparément.

Se connecter à un dossier distant depuis une autre fenêtre ne s’authentifie qu’une fois. La
fenêtre du projet reprend
la connexion que vous venez d’ouvrir, si bien qu’un mot de passe ou une phrase secrète n’est demandé
qu’une fois, et qu’un serveur qui exige un code 2FA à usage unique n’en demande qu’un. Fermer
la fenêtre depuis laquelle vous vous êtes connecté laisse la fenêtre du projet connectée. C’est seulement quand
la fenêtre depuis laquelle vous vous êtes connecté a encore des onglets ouverts sur cet hôte qu’elle garde sa
connexion, et la fenêtre du projet se connecte alors elle-même.

Rouvrir un projet distant, depuis le sélecteur de projet ou quand Editora restaure
ses fenêtres au démarrage, ouvre sa fenêtre et affiche le formulaire de connexion prérempli
pour son hôte, puisque votre mot de passe ou votre phrase secrète n’est jamais enregistré. Tant que la
connexion n’est pas établie, la fenêtre Projet affiche **Non connecté à** l’hôte, avec un
bouton **Reconnecter**. Les onglets que vous aviez ouverts reviennent avec la connexion,
avec leurs curseurs.

Le même panneau apparaît quand la connexion est perdue et après **Se déconnecter**.
Editora demande au serveur s’il est toujours là toutes les 30 secondes et abandonne
après trois demandes sans réponse : un réseau qui coupe la connexion en silence est
remarqué en une minute et demie environ, plutôt qu’au moment où se déclenche le délai TCP du système.

![Une fenêtre de projet pour le dossier distant shelf : l’arborescence Projet liste ses fichiers Python, test_shelf.py est ouvert dans l’éditeur avec un nuage sur son onglet, et la barre d’état affiche SFTP et No Git](/screenshots/docs/remote-project.png "Un dossier distant ouvert comme projet dans sa propre fenêtre.")

## Sites enregistrés

Les sites enregistrés ont trois points d’accès en plus du sélecteur de la palette :

- Une fenêtre d’outils **Sites distants** (`tool.remote` ; `M-g r` dans les raccourcis Emacs) qui liste chaque site
  enregistré, avec Nouveau, Se connecter et Supprimer.
- Une page **Paramètres → Distant** (`remote.settings`) pour ajouter, modifier et supprimer
  des sites : libellé, hôte, port, utilisateur, méthode d’authentification et chemin de la clé, et, sous **Cet
  hôte**, si l’hôte peut [exécuter des commandes](#allowing-a-host-to-run-commands)
  et quelles commandes d’outils y utiliser.
- Une liste de connexion rapide **Sites distants** sur la [page d’accueil](/docs/workspace).

Choisir un site ouvre le formulaire de connexion prérempli. Un mot de passe ou la phrase secrète
d’une clé est demandé à chaque connexion qui en a besoin, et n’est jamais enregistré.

Sur la page des Paramètres, chaque champ est enregistré quand vous le quittez ou appuyez sur Enter ;
il n’y a pas de bouton Enregistrer. Une valeur qui ne peut pas fonctionner colore son champ en rouge, avec la
raison dans son infobulle, et le site garde ses dernières valeurs valides jusqu’à ce que vous corrigiez :
**Port** accepte un nombre de 1 à 65535 (vide signifie 22), **Hôte** n’accepte que
le nom ou l’adresse du serveur (sans espaces, sans `user@`, sans port et sans `sftp://`),
et **Utilisateur** n’accepte ni espaces, ni `@`, ni `:`. Un **Fichier de clé** écrit sous la forme
`~/.ssh/...` est enregistré avec votre dossier personnel développé, et **Parcourir…** s’ouvre
dans `~/.ssh`. Un fichier de clé illisible est marqué d’un avertissement mais conservé,
car la clé peut se trouver sur un disque qui n’est pas encore monté. **Se connecter…** enregistre
ce qui est saisi et ouvre le formulaire de connexion pour le site sélectionné. **Supprimer** demande
d’abord **Supprimer « *site* » ?** ; Annuler est le bouton par défaut.

## Authentification

Le choix **Authentification** du formulaire décide de ce que la connexion peut utiliser :

- **Automatique (comme ssh)**, la valeur par défaut, se connecte comme le fait `ssh` : d’abord les
  clés que détient votre [agent SSH](#ssh-agent), puis les clés `IdentityFile`
  que `~/.ssh/config` nomme pour l’hôte, puis les clés par défaut de `~/.ssh` qui
  existent (`id_ed25519`, `id_ecdsa`, `id_rsa`, sauf si la configuration indique
  `IdentitiesOnly yes`), et enfin un mot de passe ou les propres questions du serveur, si
  le serveur les propose.
- **Fichier de clé privée** ne propose que cette clé : ni agent ni autre fichier de clé. Un
  serveur qui demande un code 2FA après la clé pose quand même ses questions.
- **Mot de passe** se connecte avec un mot de passe et les propres questions du serveur, et
  ne propose aucune clé.

Les secrets ne sont jamais enregistrés, seulement les détails de connexion (hôte, utilisateur, dernier chemin,
et méthode à utiliser). Un mot de passe ou une phrase secrète que vous tapez n’est jamais écrit
sur le disque, et ces secrets comme les clés sont retirés de la session SSH dès que la
connexion est établie.

Les clés de tous les types que produit `ssh-keygen` fonctionnent, ed25519 (son type par défaut) compris, et
un serveur qui ne propose qu’une clé d’hôte ed25519 fonctionne aussi.

### Questions pendant une connexion

Ce dont une connexion a besoin est demandé dans une boîte de dialogue **Connexion**, au moment où le
serveur ou la clé en a besoin, comme `ssh` le demande dans le terminal :

- **Mot de passe pour** *user@host*, quand le serveur veut un mot de passe.
- **Phrase secrète de la clé** *fichier*, seulement quand une clé s’avère chiffrée
  et est sur le point d’être utilisée.
- Les propres questions du serveur, comme un code 2FA ou à usage unique ou une réponse Duo,
  dans ses propres termes, chacune dans son propre champ. Une réponse est masquée pendant la saisie,
  sauf si le serveur indique qu’elle peut être affichée.

Une réponse qui n’est pas acceptée est demandée de nouveau, et la boîte de dialogue affiche **Refusé.
Réessayez.** Seule la même question posée de nouveau compte comme
une nouvelle tentative : un serveur qui pose ses questions par étapes (un mot de passe, puis un code) affiche la question
du code comme une nouvelle. Un mot de passe et la phrase secrète de chaque clé ont droit à trois
essais. Annuler une phrase secrète passe cette clé, et la connexion continue avec la méthode
suivante. Annuler un mot de passe ou une question du serveur met fin à la connexion, et seule la
barre d’état le signale. Une question restée sans réponse pendant deux minutes compte comme
annulée, et sa boîte de dialogue se ferme ; la question sur la clé d’hôte fait de même. Un serveur qui demande un nouveau mot de passe parce que l’ancien a expiré
n’est pas pris en charge : la connexion échoue.

Le temps que vous passez à répondre, question sur la clé d’hôte et contact d’une clé de sécurité
compris, ne compte pas dans le délai de connexion : un code lu sur un
téléphone ne fait pas expirer la connexion.

### Agent SSH

Une connexion Automatique utilise les clés que détient votre agent SSH, avant tout fichier de clé :
`ssh-agent`, 1Password, Secretive, gpg-agent, ou l’agent OpenSSH de Windows. Ainsi, une
clé sur une clé de sécurité (FIDO) ou une carte à puce, ou conservée dans un gestionnaire de
mots de passe, permet de se connecter, et une clé que l’agent a déverrouillée ne demande pas de phrase secrète.
Attendre le contact d’une clé de sécurité ou l’approbation d’un gestionnaire de mots de passe ne fait pas
expirer la connexion.

L’agent est trouvé comme `ssh` le trouve :

1. L’`IdentityAgent` de l’hôte dans `~/.ssh/config`, quand il en nomme un : un chemin
   de socket (il peut commencer par `~` et utiliser `%d` pour votre dossier personnel et `%u` pour
   votre nom d’utilisateur), `SSH_AUTH_SOCK`, ou une variable comme `$MY_AGENT_SOCK`.
   `IdentityAgent none` désactive l’agent pour cet hôte.
2. Sinon `$SSH_AUTH_SOCK`.
3. Sinon, sous Windows, le tube de l’agent OpenSSH
   (`\\.\pipe\openssh-ssh-agent`), que 1Password peut aussi servir.

Un agent qui ne tourne pas est ignoré sans bruit, et la connexion continue avec
les fichiers de clé. Quand une connexion Automatique passe par un hôte de rebond `ProxyJump`,
l’authentification sur l’hôte de rebond utilise aussi l’agent. Les connexions par Fichier de clé privée et par Mot de passe
ne sollicitent jamais l’agent, et l’agent n’est jamais transféré au serveur.

## Vérification de la clé d’hôte

Editora vérifie la clé d’hôte du serveur par rapport à `~/.ssh/known_hosts`, le
fichier par défaut qu’utilise `ssh` : un hôte que vous avez déjà accepté dans le terminal
se connecte sans question. Les noms d’hôte sont comparés comme `ssh` les compare, sans tenir compte de
la casse, entrées hachées comprises. C’est le seul fichier lu : un `UserKnownHostsFile`
de votre configuration SSH et le `ssh_known_hosts` du système ne le sont pas, donc un hôte
connu seulement là pose la question une fois. Un hôte auquel vous ne vous êtes jamais connecté affiche son empreinte et vous demande
d’abord (**Clé d’hôte inconnue**) ; **Se connecter** enregistre la clé dans `known_hosts`, pour que la question
ne soit plus posée, et refuser met fin à la connexion avec seulement une note dans la
barre d’état. À travers un `ProxyJump`, la clé de l’hôte de rebond est vérifiée de la même façon.

Un hôte dont la clé a **changé** est refusé d’emblée, sans aucun bouton pour
passer outre, car une clé changée est précisément l’aspect d’une tentative d’usurpation.
L’erreur le dit, et donne la commande qui supprime l’ancienne entrée
(`ssh-keygen -R host`, ou `ssh-keygen -R [host]:port` pour un port autre que
22) pour le cas où le serveur a été réinstallé ou sa clé remplacée volontairement.

![La question Clé d’hôte inconnue : l’authenticité de l’hôte staging.example.com ne peut pas être établie, l’empreinte de sa clé ssh-ed25519, le conseil de la comparer à celle du serveur avant de se connecter, et les boutons Annuler et Se connecter](/screenshots/docs/remote-host-key.png "La première connexion à un hôte pose une question sur sa clé.")

## Ce qui fonctionne à distance, et ce qui ne fonctionne pas

Les fonctions de fichier fonctionnent toujours sur un dossier distant : l’édition, la coloration, rechercher
et remplacer, Rechercher dans les fichiers, les signets, les notes, l’aperçu, et le PDF ou l’impression. Les fichiers
récents gardent les fichiers distants et les rouvrent une fois la connexion ouverte.

Tout ce qui exécute un programme nécessite que l’hôte autorise l’exécution de commandes.
Une fois qu’un hôte l’autorise, ces outils s’exécutent **sur l’hôte**, sous le compte avec lequel vous vous êtes
connecté, chacun sur son propre canal de la même connexion SSH. Rien n’y est
installé.

### Autoriser un hôte à exécuter des commandes

La première fois que vous ouvrez un dossier sur un hôte, Editora demande une fois : **Exécuter des commandes
sur** l’hôte ? La question nomme l’hôte et le compte, et indique que le
serveur de langage Java y conserve son index dans `~/.cache/editora`.

- **Autoriser** est mémorisé pour cet hôte (utilisateur, hôte et port), avec les
  sites enregistrés.
- **Pas maintenant** est respecté jusqu’à ce que vous redémarriez Editora ; les fonctions de fichier continuent de
  fonctionner.

Pour retirer l’autorisation d’un hôte, ouvrez **Paramètres → Distant**
(`remote.settings`), choisissez le site, et décochez **Autoriser l’exécution de commandes sur cet
hôte** sous **Cet hôte**. C’est aussi là que vous pouvez autoriser un hôte auquel vous avez répondu
Pas maintenant. Les modifications atteignent immédiatement toutes les fenêtres ouvertes : Git, les serveurs de langage et
la surveillance des modifications extérieures démarrent ou s’arrêtent en conséquence.

Supprimer un site dans Paramètres → Distant propose aussi d’oublier l’autorisation de l’hôte
(**Oublier aussi qu’Editora peut exécuter des commandes sur** l’hôte, cochée), quand
l’hôte était autorisé et qu’aucun autre site enregistré ne l’utilise ; une nouvelle connexion demande alors
d’abord. Supprimer un site depuis la fenêtre d’outils Sites distants, ou laisser cette case
décochée, garde sa réponse et ses commandes d’outils : le rajouter ne repose pas la question
et ne les perd pas.

L’interrupteur qui vaut pour tous les hôtes est **Exécuter des commandes sur l’hôte distant** dans
Paramètres → Distant, sous les sites enregistrés, aussi disponible comme **Distant : Basculer l’exécution
de commandes sur l’hôte**
(`remote.toggleExecution`). Il est activé par défaut ; désactivé, aucun hôte n’exécute
rien, quelle que soit l’autorisation reçue, et la section **Cet hôte** de chaque site
est grisée. Le réactiver avec un dossier distant ouvert
pose la question pour cet hôte s’il n’a pas encore été autorisé. Le même interrupteur couvre
les [conteneurs](#tools-in-a-container) et les [distributions WSL](#tools-in-wsl-windows) :
tant qu’il est désactivé, les outils d’un projet s’exécutent sur cette machine.

L’autorisation couvre les outils que pilote déjà Editora, listés ci-dessous,
et le [Terminal](/docs/terminal#terminals-on-a-host-in-a-container-or-in-wsl),
qui ouvre un shell sur l’hôte quand vous en demandez un. Editora ne démarre pas d’agent
IA sur l’hôte. Il n’écrit sur l’hôte que
là où ces outils écrivent, plus `~/.cache/editora` (l’index du serveur de langage Java,
le plugin java-debug, et les classes compilées pour le débogage).

### Ce qui s’exécute sur l’hôte

| Fonction | Sur un hôte autorisé à exécuter des commandes |
| --- | --- |
| [Git](/docs/git) | État, barres de modification, journal, blame, indexation (y compris de blocs isolés), commit, branches, stashes, fetch / pull / push, clone et init, le tout par le `git` de l’hôte avec les identifiants de l’hôte. Le fetch automatique fonctionne comme pour un dépôt local. Blame utilise le `.git-blame-ignore-revs` du dépôt, et les actions Git de l’arborescence Projet sur un dépôt imbriqué, un sous-module ou un worktree agissent sur ce dépôt. |
| [GitHub](/docs/github) | Le propre `gh` de l’hôte, authentifié là-bas. Les liens s’ouvrent dans votre navigateur local. |
| [Rechercher dans les fichiers](/docs/navigation#find-in-files) | Le ripgrep de l’hôte parcourt le dossier en une seule commande, quand *Utiliser ripgrep si disponible* est activé et que l’hôte a `rg`. Sinon, chaque fichier est lu via SFTP. |
| Fichiers de [Rechercher partout](/docs/navigation#search-everywhere) | L’hôte liste les fichiers du projet, en ignorant les fichiers exclus comme pour un projet local. Il n’y a pas de symboles pour un projet distant. |
| [Exécution, builds et tests](/docs/run-debug#running-on-a-remote-host) | Exécuter sur un fichier (un script shell avec l’interpréteur que nomme son shebang sur l’hôte, un script Python avec le venv du projet sur l’hôte), une classe principale, des configurations script / make / npm, avec la sortie, l’entrée et Arrêter comme en local ; et les builds et exécutions de tests Maven, Gradle, npm, Cargo et Go, avec la sortie et Arrêter (la console Sortie n’accepte pas d’entrée). Le build Maven d’une classe principale s’exécute sur l’hôte et s’affiche en continu dans la console Exécuter. |
| [Serveurs de langage](/docs/lsp) | Chaque serveur s’exécute sur l’hôte : autocomplétion, survol, diagnostics, aller à la définition, renommage et le reste. Dans un dossier que vous n’avez pas approuvé, les serveurs qui chargent le build du projet attendent, comme en local ([détails](/docs/lsp#servers-that-load-a-projects-build)). |
| [Débogage](/docs/debugging) | Python (debugpy), JavaScript (vscode-js-debug) et Java (java-debug dans le `jdtls` de l’hôte). |
| [Terminal](/docs/terminal#terminals-on-a-host-in-a-container-or-in-wsl) | Un vrai terminal sur l’hôte, dans le dossier du projet, avec l’[intégration du shell](/docs/terminal#shell-integration). Ouvrir un terminal ici sur un dossier distant l’ouvre là-bas. Une connexion perdue garde le texte de l’onglet et propose Reconnecter. |
| Modifications extérieures | Le dossier du projet est surveillé sur l’hôte : un `git pull` ou un build lancé là-bas met à jour l’arborescence Projet, Git, les serveurs de langage et un fichier ouvert qui a changé. Un hôte qui a `inotifywait` signale les changements immédiatement ; les autres sont vérifiés toutes les quelques secondes. |

Les outils sont ceux que trouve le `PATH` de l’hôte. Quand il trouve le mauvais,
ou aucun, définissez la commande pour cet hôte dans **Paramètres → Distant → Cet hôte** :
**Git**, **GitHub CLI**, **ripgrep**, **Dossier du JDK**, **Maven**, **Node.js**,
**Python pour Exécuter et les tests**, **Python pour le débogage**, **Débogueur JavaScript
(vscode-js-debug)**, **JAR du plugin java-debug**, et **Serveurs de langage**, une ligne
`server = command` chacun (par exemple
`python = basedpyright-langserver --stdio`). Les commandes et les chemins sont tels que l’hôte
les connaît ; une modification s’applique à la prochaine commande ou au prochain serveur démarré là-bas.
**Maven** est le `mvn` qu’exécute un build Maven sur cet hôte quand le projet n’a pas de
wrapper ; la résolution du classpath d’Exécuter et le build avant un lancement l’utilisent aussi,
et écrivent le classpath qu’ils résolvent dans un fichier du `/tmp` de l’hôte.
**Python pour Exécuter et les tests** est utilisé quand le projet n’a pas de venv sur l’hôte
et qu’aucun interpréteur n’a été choisi pour lui ; s’il est laissé vide, c’est généralement le `python3` de l’hôte qui
exécute les fichiers Python (l’ordre complet se trouve dans
[Exécuter sur un hôte distant](/docs/run-debug#running-on-a-remote-host)).
Les paramètres qui nomment des programmes de cette machine, comme votre commande Git locale ou le
JDK par défaut, ne sont jamais envoyés à un hôte.

Les commandes s’exécutent avec l’environnement de connexion du compte : le `PATH` et la locale de son
shell de connexion, et chaque variable qu’exporte son profil de connexion (`~/.bash_profile`,
`~/.zprofile` ou `~/.profile`), comme `JAVA_HOME`, `MAVEN_OPTS`,
`GOPATH` ou celles d’un gestionnaire de versions. Les variables propres à la session de connexion
elle-même (l’invite, l’historique, `SSH_*`, l’affichage) sont omises.

### Toujours en local uniquement

Ces fonctions ne marchent que sur les fichiers de cette machine, quoi qu’un hôte autorise :

- l’[Historique local](/docs/local-history)
- le [Client HTTP](/docs/http-client) et
  l’[Aperçu en direct HTML](/docs/html-live-preview) : un fichier HTML distant n’a pas de globe,
  et les commandes Aperçu HTML indiquent qu’il se trouve sur un hôte distant
- *Afficher dans le gestionnaire de fichiers* et *Enregistrer en tant qu’administrateur*
- le suivi d’un [fichier journal](/docs/log-viewer) qui grossit, ouvert depuis l’hôte ; pour
  en suivre un sur un hôte, utilisez **Journal : Ouvrir un flux de journal…** avec
  [Fichier par SSH](/docs/log-viewer#live-logs-from-other-places)
- le `.editora/settings.json` commité d’un projet
- Aller au symbole du projet, qui devrait lire chaque fichier source à travers le
  réseau
- le serveur de langage Astro, et le débogage des langages autres que Python,
  JavaScript et Java

### Hôtes compatibles

Les commandes distantes fonctionnent avec les serveurs **OpenSSH**, sous Linux et sous macOS (où
Session à distance (Remote Login) en est un), et avec **dropbear**. Le shell de connexion du compte doit être
un shell POSIX (`sh`, `bash`, `dash`, `zsh`) ; les hôtes Windows et les shells de connexion fish ou csh
ne sont pas pris en charge. Arrêter met fin à un programme ainsi qu’à tout ce qu’il a
lancé (sur dropbear, quand l’hôte a `setsid`), et une connexion perdue y met fin
sur l’hôte aussi.

## Enregistrement

- **Enregistrer** écrit sur le serveur, en demandant d’abord quand la copie du serveur a changé
  depuis que vous l’avez ouverte ou enregistrée pour la dernière fois.
- Un fichier **sans droit d’écriture** sur le serveur s’ouvre en
  [Mode Affichage](/docs/editing#read-only-and-view-mode). Il n’est jamais remplacé
  en silence : Enregistrer demande d’abord, et l’enregistrement automatique ne l’écrit pas.
- **Enregistrer sous** sur un onglet distant écrit une **copie locale**, et l’onglet devient ce
  fichier local. Cela fonctionne aussi après la perte de la connexion : le travail distant non enregistré
  peut toujours être conservé.
- Un fichier distant suit le [`.editorconfig`](/docs/editorconfig) situé au-dessus de lui sur
  l’hôte, son charset compris, comme un fichier local. Sans lui, un fichier dans
  un encodage autre que UTF-8 doit avoir son
  [encodage choisi](/docs/workspace#file-encodings) avec *Tampon : Rouvrir avec
  l’encodage…* ou *Tampon : Enregistrer avec l’encodage…*. Le choix est mémorisé pour ce fichier,
  comme pour un fichier local.
- Un fichier Markdown distant est vérifié par la
  [configuration markdownlint](/docs/markdown#project-configuration) située au-dessus de lui sur
  l’hôte, comme un fichier local. Le contenu des dossiers d’un hôte est gardé en cache une minute ; une
  configuration enregistrée dans Editora s’applique immédiatement.

Les notes personnelles sur un fichier distant sont stockées sous le chemin par lequel vous l’avez ouvert, et non
sous la cible d’un lien symbolique : un fichier ouvert via un lien symbolique et par son vrai
chemin garde un ensemble de notes distinct pour chacun.

## En coulisses

Un chemin distant est un vrai `java.nio.file.Path` sur un système de fichiers SFTP, si bien que le même
code d’ouverture, d’enregistrement, de listage et de recherche fonctionne sans changement. Le transport est Apache
MINA SSHD. Les enregistrements utilisent un renommage atomique côté serveur quand l’hôte le prend en charge. Si un
remplacement sûr ne peut pas être mené à bien, Editora conserve la copie distante précédente
plutôt que de risquer un fichier partiel.

Toutes les fenêtres se connectent via un seul client SSH partagé, ce qui permet à une
connexion authentifiée de passer à la fenêtre du projet ; chaque fenêtre vérifie néanmoins elle-même
les clés d’hôte et pose elle-même ses questions de connexion. Editora joint l’agent SSH
par son socket Unix ou, sous Windows, son tube nommé, sans bibliothèque native,
et ne propose pas au serveur de transfert d’agent.

## Les outils dans un conteneur

Un dossier de projet sur cette machine monté (bind mount) dans un conteneur **Docker**
ou **Podman** en cours d’exécution peut faire exécuter ses outils **dans le conteneur** : Git
et `gh`, Exécuter, les builds et les tests, les serveurs de langage et les débogueurs, chacun avec le
`PATH`, l’environnement et l’utilisateur propres au conteneur. Les fichiers restent où ils sont et
vous les modifiez ici comme dans tout projet local ; seules les commandes se déplacent.

### Quel conteneur

- **Le dev container du projet.** Quand le dossier du projet a une configuration de dev container
  (`.devcontainer/devcontainer.json`, `.devcontainer.json`, ou un
  dossier `.devcontainer`) et que la CLI Dev Containers ou VS Code a démarré un
  conteneur pour lui, Editora trouve ce conteneur par le dossier pour lequel il a été démarré.
  Un projet sans une telle configuration n’est jamais recherché, si bien que l’ouvrir
  n’exécute aucune commande du moteur.
- **Un conteneur que vous choisissez.** **Conteneurs : Exécuter les outils de ce projet dans un
  conteneur…** (`container.attach`) liste les conteneurs en cours d’exécution, et celui
  que vous choisissez est mémorisé pour le dossier du projet.

Dans les deux cas, l’un des montages bind du conteneur doit couvrir le dossier du projet ;
un volume nommé ne compte pas. Choisissez-en un qui ne le couvre pas, et Editora indique que le
conteneur ne tourne pas ou ne monte pas le dossier. La commande fonctionne dans la fenêtre d’un
projet sur cette machine ; ailleurs, elle vous demande d’abord d’en ouvrir un.

Editora cherche le conteneur à l’ouverture du projet, puis de nouveau quand sa
fenêtre revient au premier plan (au plus toutes les 30 secondes), si bien qu’un dev container
démarré ou arrêté entre-temps est remarqué. La barre d’état indique quand les outils du projet
commencent à s’exécuter dans un conteneur, et quand ils s’exécutent de nouveau sur cette machine.
Les commandes s’exécutent sous le `remoteUser` (ou `containerUser`) du dev container, sinon sous
l’utilisateur propre à l’image.

### Autoriser un conteneur

La première fois que les outils d’un projet pourraient s’exécuter dans un conteneur, Editora demande une fois
(**Exécuter les outils dans un conteneur**) s’il faut les y exécuter. La question nomme le
conteneur, le dossier et la commande du moteur, et indique qu’Editora y conserve des fichiers
de travail dans `~/.cache/editora`.

- **Autoriser** est mémorisé pour ce conteneur, par son nom, avec les réponses des hôtes
  dans `connections.json`.
- **Pas maintenant** garde les outils du projet sur cette machine, et la question n’est pas reposée
  avant que vous redémarriez Editora.

Choisir un conteneur avec *Exécuter les outils de ce projet dans un conteneur…* vaut
accord en soi : aucune question n’est posée.

**Conteneurs : Exécuter les outils de ce projet ici** (`container.detach`) revient en arrière : il
oublie le conteneur choisi pour le projet, retire l’accord, et les
outils s’exécutent de nouveau sur cette machine. Un dev container que vous quittez de cette façon ne fait plus l’objet
d’une question avant que vous redémarriez Editora.

Tant qu’un conteneur n’est pas autorisé, et tant que
[Exécuter des commandes sur l’hôte distant](#allowing-a-host-to-run-commands) est désactivé, les
outils du projet s’exécutent sur cette machine, comme pour tout dossier local.

### Ce qui s’exécute dans le conteneur

| Fonction | Dans un conteneur |
| --- | --- |
| [Git](/docs/git) | Tout ce que fait Git, par le `git` du conteneur avec la configuration et les identifiants du conteneur. Les paramètres ignore-revs de blame fonctionnent comme sur un hôte SSH. |
| [GitHub](/docs/github) | Le propre `gh` du conteneur, authentifié là-bas. |
| [Exécution, builds et tests](/docs/run-debug#running-in-a-container-or-wsl) | Exécuter sur un fichier, une classe principale, des configurations d’exécution, avec la sortie, l’entrée et Arrêter comme en local ; et les builds et exécutions de tests Maven, Gradle, npm, Cargo et Go, avec la sortie et Arrêter (la console Sortie n’accepte pas d’entrée). Java est celui du conteneur. |
| [Serveurs de langage](/docs/lsp#language-servers-in-a-container-or-wsl) | Chaque serveur s’exécute dans le conteneur, celui que trouve son `PATH`. Le jdtls de Java conserve son index dans le conteneur. Dans un dossier que vous n’avez pas approuvé, les serveurs qui chargent le build du projet attendent, comme en local ([détails](/docs/lsp#servers-that-load-a-projects-build)). |
| [Débogage](/docs/debugging-adapters#debugging-in-a-container-or-wsl) | Python (debugpy), JavaScript (vscode-js-debug) et Java (java-debug dans le jdtls du conteneur), comme sur un hôte SSH. |
| [Outils externes](/docs/external-tools#running) | Chaque outil, avec les chemins du conteneur dans ses macros. |

Les outils sont ceux que trouve le `PATH` du conteneur ; les commandes d’outils par hôte
sous **Paramètres → Distant → Cet hôte** appartiennent aux sites SSH enregistrés. Les paramètres qui
nomment des programmes de cette machine, comme votre commande Git locale ou le JDK par défaut,
ne sont pas utilisés pour un projet dont les outils s’exécutent dans un conteneur.

Tout ce qui lit les fichiers les traite ici, comme dans tout projet local :
l’édition, la recherche (Rechercher dans les fichiers utilise le ripgrep de cette machine), l’historique local, et
la surveillance des modifications extérieures, puisqu’un dossier monté en bind appartient à cette
machine.

### Ports et débogueurs

Un débogueur qui écoute sur un port dans le conteneur, comme vscode-js-debug
ou le port de débogage Java qu’ouvre jdtls, est joignable d’ici quel que soit le réseau du
conteneur, Podman sans root et Docker Desktop compris. Pour chaque
connexion, Editora exécute un petit relais dans le conteneur, qui a besoin de l’un de
`nc`, `bash` ou `python3`. La plupart des images ont au moins `bash` ; dans une image qui n’a aucun des
trois, le port ne peut pas être joint et la session de débogage indique pourquoi.

### Les fichiers d’Editora dans le conteneur

Editora conserve ses fichiers de travail dans `~/.cache/editora` dans le dossier personnel du conteneur :
l’index du serveur de langage Java, le plugin java-debug qu’il fournit, les classes qu’il
compile pour déboguer un fichier Java hors d’un projet, et la configuration ignore-revs
de blame. Ainsi, l’index survit à un redémarrage d’Editora, et Déboguer fonctionne sur un
fichier Java isolé et avec le propre plugin java-debug d’Editora, comme sur un hôte SSH. Le
dossier dure aussi longtemps que le conteneur : un conteneur recréé de zéro démarre
sans lui, et jdtls reconstruit son index.

### Quand Editora s’arrête

Lors d’une fermeture normale, Editora arrête les programmes qu’il a démarrés dans le conteneur. Mettre fin
au côté Editora de la connexion ne les arrête pas : si Editora est tué ou
plante, le lancement suivant arrête tout serveur de langage, débogueur, build ou exécution qu’il a
laissé dans le conteneur, après avoir vérifié que le processus est toujours celui qu’Editora a
démarré.

### Docker ou Podman

Le moteur est la commande **Moteur de conteneurs** dans **Paramètres → Distant**, sous
*Exécuter des commandes sur l’hôte distant* : `docker` (aussi quand le champ est vide) ou `podman`,
qui accepte les mêmes arguments. Ce peut être une ligne de commande, comme
`flatpak-spawn --host docker`. Editora l’exécute sur cette machine avec le `PATH`
qu’il reconstruit à partir de votre shell de connexion, si bien qu’un moteur que trouve votre terminal est trouvé
aussi quand Editora est lancé depuis le bureau.

## Les outils dans WSL (Windows)

Sous Windows, un projet situé dans une distribution WSL, ouvert par son chemin Windows
`\\wsl.localhost\Ubuntu\home\ana\app` (ou l’ancien `\\wsl$\Ubuntu\…`), peut faire exécuter
ses outils **dans cette distribution** : Git et `gh`, Exécuter, les builds et les tests,
les serveurs de langage et les débogueurs, avec les propres outils Linux de la distribution et
l’environnement de connexion de son compte, au lieu de programmes Windows qui lisent les fichiers
à travers le partage. Ce qui s’y exécute est la même chose que pour un
[conteneur](#what-runs-in-the-container).

### Autoriser une distribution

La première fois qu’un tel projet s’ouvre, Editora demande une fois (**Exécuter les outils dans WSL**)
s’il faut exécuter ses outils dans la distribution. La question nomme la
distribution et le dossier, et indique qu’Editora y conserve des fichiers de travail dans
`~/.cache/editora`.

- **Autoriser** est mémorisé pour cette distribution, avec les réponses des hôtes.
- **Pas maintenant** garde les outils du projet sous Windows jusqu’à ce que vous redémarriez Editora.

**Conteneurs : Exécuter les outils de ce projet ici** (`container.detach`) retire la
réponse, et les outils s’exécutent de nouveau sous Windows. Comme pour les conteneurs, l’interrupteur
[Exécuter des commandes sur l’hôte distant](#allowing-a-host-to-run-commands) doit être activé.

### Dans la distribution

Un fichier de la distribution est transmis à ses outils par son chemin Linux
(`/home/ana/app/…`), et un fichier d’un lecteur Windows par son chemin `/mnt/c/…`
(le montage par défaut des lecteurs par WSL). La
première commande peut attendre pendant que WSL démarre la distribution. Les fichiers de travail
d’Editora, comme l’index du serveur de langage Java et le plugin java-debug, se trouvent
dans `~/.cache/editora` dans le dossier personnel de la distribution. Le port d’un débogueur dans la
distribution est joint comme dans un conteneur, via un relais qui a besoin de `nc`,
`bash` ou `python3` dans la distribution. Si Editora est tué, le lancement suivant arrête ce qu’il a
laissé tourner dans la distribution, avec la même vérification que pour un conteneur.

### Modifications extérieures dans WSL

Windows ne peut pas surveiller un dossier du partage `\\wsl.localhost`, donc Editora surveille
le dossier du projet depuis l’intérieur de la distribution : un `git pull` ou un build lancé
là-bas atteint l’arborescence Projet, Git et les serveurs de langage. Avec
`inotifywait` dans la distribution (le paquet `inotify-tools`), les modifications sont
signalées immédiatement ; sans lui, le dossier est vérifié toutes les quelques secondes. Tant que les outils du projet s’exécutent sous Windows, les modifications faites hors d’Editora
dans un tel dossier ne sont pas vues.

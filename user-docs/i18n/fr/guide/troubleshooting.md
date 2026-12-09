---
title: Dépannage
description: "Un premier lancement bloqué, trouver les outils externes, Doctor, les extensions qui échouent, le journal de l’application, la récupération après un plantage, les performances et la réinitialisation de la configuration."
source: d44e5e5c7c4e
---

## Un lanceur est bloqué au premier lancement

L’installateur Windows n’est pas signé, donc Windows le bloque jusqu’à ce que
vous l’autorisiez. Vous ne le faites qu’une fois.

- **Windows** : quand vous lancez le `.msi` téléchargé, SmartScreen affiche
  *Windows a protégé votre ordinateur*. Cliquez sur **Informations
  complémentaires**, puis sur **Exécuter quand même**. L’installateur installe
  Editora pour tous les utilisateurs de l’ordinateur, donc Windows demande
  ensuite des droits d’administrateur, et sa demande indique l’éditeur comme
  *Inconnu*. Une fois installé, Editora démarre sans ces demandes.
- **macOS** : l’app est signée et notarisée par Apple. La première fois que
  vous l’ouvrez, macOS demande une fois s’il faut ouvrir une app téléchargée sur
  Internet ; cliquez sur **Ouvrir**.

Pour vérifier qu’un téléchargement est bien celui qu’a construit le workflow de
publication, voir
[Vérifier un téléchargement](/docs/getting-started#checking-a-download).

## Les outils externes sont introuvables

Les serveurs de langage, les adaptateurs de débogage, `git`, `mmdc` et le
lanceur de fichiers sont des programmes externes qu’Editora lance. Une app
lancée depuis l’interface graphique hérite d’un `PATH` réduit qui omet souvent
les répertoires de Homebrew, de npm et des gestionnaires de versions, donc un
outil qui fonctionne dans votre terminal peut sembler « introuvable » dans
l’app.

Editora reconstruit le `PATH` à partir de votre shell de connexion et des
emplacements d’installation habituels avant de lancer quoi que ce soit, ce qui
récupère la plupart des configurations (y compris les répertoires par version
de nvm/fnm/asdf). Un environnement Python que vous avez activé avant de démarrer
Editora (`$VIRTUAL_ENV`, `$CONDA_PREFIX`) reste en tête de ce `PATH`.
[Doctor](#doctor) montre la commande que chaque fonction a trouvée, ou qu’elle
n’en a trouvé aucune. Si un outil reste introuvable :

- Indiquez son chemin absolu dans la page de Paramètres concernée (LSP,
  Débogage, Mermaid).
- Vérifiez qu’il se lance depuis un simple shell de connexion, puisque c’est le
  `PATH` que lit Editora.
- Sous Windows, il n’y a pas de convention de shell de connexion, donc préférez
  indiquer des chemins absolus.

## Doctor

**Affichage : Doctor** (`view.doctor`, dans le menu Outils) ouvre, dans un
onglet entier, un rapport de santé de chaque commande externe dont dépendent les
fonctions d’Editora : si chaque outil est installé, en quelle version, et si
Editora regarde la bonne copie, avec une correction **Installer…**,
**Activer** ou **Paramètres…** sur les lignes qui en ont besoin. Commencez par
là quand quelque chose qui devrait fonctionner ne fonctionne pas, et utilisez
**Copier le rapport** pour coller tout le rapport dans un rapport de bogue.
Chaque ligne et chaque bouton sont décrits dans [Doctor](/docs/doctor).

### Mettre à jour… pour les serveurs plus anciens que ceux d’Editora

Un serveur ou un outil qu’Editora installe dans la version avec laquelle il est
testé reçoit un bouton **Mettre à jour…** dans Doctor quand votre copie est plus
ancienne. Voir
[Mettre à jour… pour les serveurs plus anciens que ceux d’Editora](/docs/doctor#update-for-servers-older-than-editoras).

## Un serveur de langage démarre mais ne fait rien

La barre d’état affiche un segment **LSP : \<serveur\>**, avec ce que fait le
serveur (**· démarrage**, **· au travail**, **· indexation**, **· ne répond
pas**, **· arrêté**), et une barre de chargement pendant son initialisation.
**· indexation** est normal après « Nettoyer l’espace de travail Java » ou à
une première ouverture : un gros projet Java peut prendre plusieurs minutes à
indexer, et les recherches et les références l’attendent. *LSP : Afficher le
journal du serveur…* (`lsp.showServerLog`) montre ce qu’il a dit, ce qui nomme
en général le problème. S’il ne se stabilise jamais, redémarrez-le avec
*LSP : Redémarrer le serveur…* (`lsp.restartServer`), ou tous les serveurs avec
*LSP : Redémarrer les serveurs de langage* (`lsp.restartServers`). Pour Java en
particulier, un processus `jdtls` resté d’une exécution précédente peut garder
le verrou de son espace de travail ; la disparition de la barre de chargement
est le signe que la négociation est terminée. Un serveur qui démarre mais dont
les requêtes échouent ensuite est signalé dans la barre d’état
(`lemminx-maven: internal error on hover — see the
log`), arrêté après trois échecs consécutifs, et affiché comme avertissement
dans Doctor, avec **Installer…** pour un serveur qu’installe Editora ; le
serveur `pom.xml` de Maven dont le dossier manque de jars est signalé comme
*incomplet* dans Paramètres → LSP et Doctor, et son **Installer…** le répare.

Un serveur dont les requêtes expirent deux fois de suite est signalé une fois,
avec son nom : *Ne répond pas : ses requêtes expirent. Lancez « Redémarrer le
serveur… » pour le relancer.* Quand il répond de nouveau, la barre d’état
indique *Répond de nouveau*. Les expirations ne comptent pas tant que le serveur
est occupé : pendant que jdtls importe encore un projet, ou pendant qu’un
serveur signale un travail en cours. Les requêtes envoyées avant la fin du
démarrage du serveur ne comptent pas non plus.

**Formater le document** dit pourquoi il n’a rien changé. *Déjà formaté*
signifie que le serveur a répondu sans modifications, ou avec des modifications
qui, ensemble, ne changent rien (une page HTML qui se termine déjà comme le
demande son `insert_final_newline` EditorConfig, par exemple) ; aucune étape
d’annulation n’est laissée. Sinon il indique *Échec de la mise en forme : le
serveur de langage n’a pas répondu à temps*, *Échec de la mise en forme : le
serveur de langage s’est arrêté avant de répondre*, ou *Échec de la mise en
forme :* suivi de l’erreur propre au serveur.

## Java affiche des erreurs sur chaque import, ou un serveur ne démarre jamais

Dans un dossier que vous n’avez pas [approuvé](/docs/trusted-folders), les
serveurs de langage qui exécuteraient le build du projet pour le charger sont
retenus. Le jdtls de Java démarre sans le build Maven ou Gradle, donc les
dépendances du projet et ses autres modules ne se résolvent pas ; les serveurs
Kotlin, Scala, Rust, Ruby, C# et Clojure ne démarrent pas du tout. Le fichier
l’indique, avec **Approuver le dossier**. Approuver le dossier redémarre le
serveur avec le build. Voir
[Les serveurs qui chargent le build d’un projet](/docs/lsp#servers-that-load-a-projects-build).

## Le JavaScript d’une page HTML ne complète rien

Si la complétion après `document.` dans un `<script>` ne propose rien et qu’il
n’y a pas d’aide sur les paramètres, le serveur HTML ne trouve pas les
bibliothèques de TypeScript (son journal indique *Unable to load library*). Cela
arrive avec une copie de vscode-langservers-extracted installée seule avec npm,
par exemple avec `npm install -g`. La première page HTML qu’ouvre une fenêtre
le signale dans un bandeau, tout comme la ligne HTML de Doctor : cliquez sur
**Mettre à jour** dans l’un ou l’autre, ou sur **Installer…** sur la carte HTML
de Paramètres → LSP, pour installer la copie propre à Editora, et laissez la
commande HTML vide pour qu’elle soit utilisée. Voir
[L’installer](/docs/html-language-server#installing-it).

## Les serveurs de langage utilisent le mauvais Node.js

Le Node.js choisi sur la carte **Node.js** sous **Paramètres → Outils de build**
exécute chaque serveur de langage installé avec npm, pas seulement celui de
TypeScript : les serveurs HTML, CSS, JSON, YAML et Bash, Pyright et les autres.
Laissé vide, ils tournent sur le `node` du `PATH`. Le `.nvmrc` ou le
`.node-version` d’un projet ne les change pas, donc un vieux Node.js épinglé
pour le projet ne peut pas les casser ; seul le serveur TypeScript suit le
fichier de version du projet (via nvm), comme le fait
[l’exécution](/docs/javascript-typescript#running). Une ligne de serveur qui
avertirait d’un Node.js manquant ne le fait pas quand ce réglage en nomme un qui
existe.

L’installation utilise le npm situé à côté de ce Node.js quand il y en a un,
donc les serveurs installés avec npm s’installent même sans rien dans le
`PATH`. Un serveur installé avec `npm install -g` dans ce Node.js (Bash, YAML,
Pyright et les autres serveurs npm) est trouvé dans son dossier même quand ce
dossier n’est pas dans le `PATH` : les Paramètres, Doctor et la vérification
d’installation du bandeau y regardent après le `PATH`. Si npm est configuré pour
placer les paquets globaux ailleurs, l’installation échoue et dit où ils sont
allés : *npm l’a installé, mais Editora ne trouve pas yaml-language-server : npm
l’a placé dans …/bin. Ajoutez ce dossier au PATH, ou choisissez le Node.js de
cet endroit dans Paramètres → Outils de build → Node.js, puis réessayez*.

La ligne **Prérequis d'installation** de Doctor compte aussi ce Node.js et le
npm situé à côté, donc une machine sans `node` ni `npm` dans le `PATH` n’est pas
signalée comme en manquant ; ils sont listés comme *npm, node (depuis
Paramètres → Outils de build → Node.js)*.

## Les fonctions TypeScript sont désactivées ou affichent de fausses erreurs

JavaScript et TypeScript ont besoin d’un TypeScript avec un `tsserver`, et
Editora installe le sien : **Installer…** sur la carte TypeScript / JavaScript
de **Paramètres → LSP** place typescript-language-server 5.3.0 et
TypeScript 5.9.3 dans le dossier de configuration d’Editora, pas dans votre
dossier npm global. N’installez pas un TypeScript plus récent globalement pour
réparer le serveur :

- **TypeScript 6** ignore `@types/node` et les autres paquets `@types` installés
  sauf si un tsconfig les liste. Le code Node.js affiche alors de fausses
  erreurs comme *Cannot find name 'process'*, et JavaScript présente au survol
  les API de Node comme `any`. La ligne TypeScript / JavaScript de Doctor et la
  ligne **TypeScript** de la carte avertissent : *TypeScript 6.0.3 : ignore les
  paquets @types*.
- **TypeScript 7** n’a pas de `tsserver`, donc le serveur ne peut pas démarrer.
  La barre d’état indique *Les fonctions JavaScript et TypeScript sont
  désactivées : TypeScript 7.0.2 n’a pas de tsserver*, et la ligne de Doctor avertit aussi.

Dans les deux cas, cliquez sur **Mettre à jour…** sur la ligne de Doctor, ou sur
**Installer…** sur la carte. Le TypeScript propre à Editora est alors utilisé
même par un serveur que vous avez installé vous-même, sauf dans un dossier
approuvé qui a le sien. Quel TypeScript tourne, et dans quel ordre, est expliqué
sous [TypeScript et JavaScript](/docs/javascript-typescript#language-server).

Quand la barre d’état indique *le seul TypeScript ici est celui de ce dossier,
et le dossier n’est pas approuvé*, approuvez le dossier avec *Projet : Approuver
les paramètres de ce projet* (`lsp.trustProjectSettings`) ou installez le
TypeScript propre à Editora.

## Trop de fichiers ouverts dans un gros projet JavaScript

Dans un gros projet JavaScript ou TypeScript, le serveur TypeScript peut manquer
de surveillances de fichiers : il surveille chaque dossier `node_modules` qu’il
lit. Sous Linux, cela apparaît comme *too many open files*, ou comme une limite
de surveillance de fichiers atteinte, et les changements sur le disque peuvent
cesser d’atteindre le serveur. Editora ne peut pas passer d’options de
surveillance à `tsserver`, donc définissez-les dans le projet. Ajoutez ceci à
`tsconfig.json` (ou `jsconfig.json`) :

```json
"watchOptions": {
  "excludeDirectories": ["**/node_modules"]
}
```

Ou augmentez la limite du système, par exemple avec
`sudo sysctl fs.inotify.max_user_watches=524288`, et placez
`fs.inotify.max_user_watches=524288` dans un fichier sous `/etc/sysctl.d/` pour
la conserver. Puis lancez **LSP : Redémarrer les serveurs de langage**.

## Les imports Python apparaissent comme des erreurs

`Import "requests" could not be resolved` sur un paquet que vous avez installé
signifie que Pyright regarde un autre Python que celui où se trouve le paquet.

- Regardez l’élément de l’interpréteur dans la barre d’état, par exemple
  `Python 3.13.5 (PATH)`. `(PATH)` signifie qu’aucun environnement de projet n’a
  été trouvé.
- Cliquez dessus, ou lancez **Python : choisir l'interpréteur**
  (`python.selectInterpreter`), et choisissez l’environnement du projet, ou
  **Parcourir…** jusqu’au `python` de l’environnement. Le serveur prend le
  changement en compte immédiatement. La barre d’état montre l’interpréteur
  avec lequel Pyright analyse.
- Un `.venv` créé après l’ouverture du projet, et les paquets ajoutés avec
  `pip install`, atteignent Pyright en quelques secondes. Inutile de redémarrer
  le serveur.
- Un dossier avec son propre `pyproject.toml`, `setup.py`, `setup.cfg` ou
  `pyrightconfig.json` reçoit son propre Pyright, qui utilise le `.venv` de ce
  dossier. Un membre d’un workspace uv utilise le `.venv` de son workspace,
  avec ou sans projet ouvert.
- Un environnement nommé autrement que `.venv`, `venv`, `env` ou `.env`, ou
  situé hors du projet, n’est pas trouvé tout seul : choisissez-le une fois, et
  le projet le garde.
- Un `pyrightconfig.json` ou une section `[tool.pyright]` qui définit `venv`
  l’emporte sur le choix à l’intérieur de Pyright.
- La ligne **Interpréteur Python** de Doctor montre le même interpréteur, sa
  version et la raison de ce choix. Son bouton **Paramètres…** ouvre la carte
  Python de **Paramètres → LSP**, où l’interpréteur de repli est défini.

Voir [l’interpréteur Python](/docs/python#the-python-interpreter).

## Formater le document ne change rien en Python

Formater le document sur un fichier Python exécute Ruff ou Black, d’abord depuis
l’environnement du projet, puis depuis votre `PATH`. Quand il laisse le texte
inchangé, la barre d’état dit pourquoi :

- **Aucun formateur Python trouvé** : installez `ruff` ou `black` dans
  l’environnement du projet ou dans votre `PATH`.
- **n’a rien renvoyé : le texte reste tel quel** : le formateur a ignoré le
  fichier, en général parce qu’il correspond au réglage `force-exclude` de Black
  ou de Ruff.
- **le résultat dépasse 10 Mo** : la sortie a été tronquée, donc elle n’est pas
  appliquée.
- **Élargissez le tampon pour le mettre en forme** : le tampon est rétréci.
- **Ruff et Black ne peuvent pas encore mettre en forme un fichier situé sur une
  autre machine** : le fichier est sur un hôte distant, dans WSL ou dans un
  conteneur. Un serveur de langage Python qui formate le formate quand même.

Un fichier en lecture seule n’est pas formaté non plus, et la barre d’état le
dit.

## Les outils d’un projet ne tournent pas dans son conteneur

Les outils d’un projet [tournent dans un conteneur](/docs/remote#tools-in-a-container)
seulement quand toutes ces conditions sont réunies :

- **Exécuter des commandes sur l’hôte distant** est activé dans Paramètres →
  Distant.
- Le conteneur tourne, et l’un de ses montages bind couvre le dossier du
  projet. Un dev container n’est trouvé que lorsque le dossier du projet
  lui-même contient un dossier `.devcontainer` ou un fichier
  `.devcontainer.json`.
- Vous avez autorisé ce conteneur. **Pas maintenant** tient jusqu’au
  redémarrage d’Editora, tout comme un retour en arrière avec *Conteneurs :
  Exécuter les outils de ce projet ici*. Choisir le conteneur avec
  *Conteneurs : Exécuter les outils de ce projet dans un conteneur…*
  l’autorise immédiatement.

Editora cherche un dev container à l’ouverture du projet et quand sa fenêtre
revient au premier plan, au plus toutes les 30 secondes, donc un conteneur
démarré entre-temps est pris en compte dès que vous revenez à la fenêtre. Si le
sélecteur dit qu’aucun conteneur ne tourne, vérifiez que le **Moteur de
conteneurs** de Paramètres → Distant nomme le moteur que vous utilisez
(`docker` ou `podman`) et qu’il liste votre conteneur dans un terminal.

Une session de débogage qui ne peut pas atteindre son port dans le conteneur ou
la distribution WSL a besoin de `nc`, `bash` ou `python3` à l’intérieur ; voir
[Ports et débogueurs](/docs/remote#ports-and-debuggers).

## Un projet WSL ne voit pas les changements extérieurs

Windows ne peut pas surveiller un dossier du partage `\\wsl.localhost`. Editora
surveille un projet WSL depuis l’intérieur de la distribution, mais seulement
tant que les [outils du projet y tournent](/docs/remote#tools-in-wsl-windows).
Autorisez la distribution quand on vous le demande, et installez-y
`inotify-tools` pour que les changements apparaissent immédiatement plutôt
qu’en quelques secondes. Voir
[Changements extérieurs dans WSL](/docs/remote#outside-changes-in-wsl).

## Les scripts shell n’affichent aucun problème ou ne se formatent pas

Le serveur de langage Bash a besoin de deux programmes auxiliaires :
**ShellCheck** pour les diagnostics et **shfmt** pour Formater le document. Sans
eux, un script semble propre et Formater le document ne change rien. Un bandeau
au-dessus du script l’indique, avec **Installer**, et la carte **Bash / Shell**
de **Paramètres → LSP** et Doctor montrent si chacun est trouvé. Installez-les
avec les boutons Installer… à ces endroits, ou avec **Installer : ShellCheck et
shfmt** (`install.shellTools`) dans la palette. Si vous avez désactivé
**Analyser avec ShellCheck** ou **Formater avec shfmt** sur la carte
Bash / Shell, réactivez-le. Voir
[ShellCheck et shfmt](/docs/shell#shellcheck-and-shfmt).

Si ShellCheck tourne mais ignore un `.shellcheckrc`, le fichier est
probablement dans un sous-dossier du projet ; ShellCheck ne le lit que depuis le
dossier du projet ou au-dessus. Voir
[Où ShellCheck trouve .shellcheckrc](/docs/shell#where-shellcheck-finds-shellcheckrc).

Un script dont les problèmes ShellCheck semblent manquer, alors que d’autres
affichent les leurs, est peut-être un script zsh : ShellCheck ne sait pas
vérifier zsh, et le compteur de problèmes indique **Non vérifié**. Un
`PKGBUILD` n’affiche ni SC2034 ni SC2154, par conception.

Les avertissements propres au serveur, comme un programme auxiliaire qu’il n’a
pas trouvé, sont dans le Journal de l’application (voir plus bas).

## Le débogage Java ne démarre pas ou n’applique pas les modifications

Quand la ligne d’état de la fenêtre Débogage indique *Non démarré : l’import a
échoué*, le serveur de langage Java n’a pas pu importer le projet Maven ou
Gradle, donc rien n’a été compilé ni lancé. La console de débogage liste les
erreurs de l’import. Corrigez le fichier de build et relancez le débogage. Quand
les erreurs nomment une version de Java, choisissez un autre **JDK par défaut**
dans **Paramètres → Outils de build**.

*Non démarré : la compilation a échoué* signifie que le projet a des erreurs de
compilation ; la console de débogage les liste, avec un lien vers chaque ligne.

Quand un enregistrement pendant une session indique *Modifications du code non
appliquées : le programme tourne sur Java N, mais le code a été compilé pour
Java M*, le programme tourne sur un autre JDK que celui pour lequel compile le
serveur de langage. Choisissez le JDK du programme comme **JDK par défaut**, ou
redémarrez la session de débogage. Voir [Outils de build](/docs/build-tools)
pour savoir sur quel JDK tourne un programme.

## Une extension ne fait rien ou empêche Editora de démarrer

La ligne d’une extension dans **Paramètres → Extensions** dit pourquoi elle ne
s’est pas chargée ou n’a pas démarré, et
[`--disable-plugins`](/docs/cli#flags) démarre Editora sans aucune extension.
Voir [Extensions : dépannage](/docs/plugins#troubleshooting).

## Voir les erreurs dans un build empaqueté

Une app empaquetée n’a pas de console visible. Editora capture sa journalisation
et ses exceptions non interceptées dans un **Journal de l’application**. C’est
le journal propre à Editora, pas la sortie d’un programme que vous déboguez,
qui est dans la console de débogage.

- Ouvrez-le avec **Paramètres → Avancé → Afficher le journal de
  l’application…** ou **Affichage : Journal de l’application** (`view.debugLog`).
- Il est aussi recopié dans `editora-session.log` dans votre dossier de
  configuration, donc il survit à un plantage pour un rapport de bogue. La
  session précédente garde son fichier sous `editora-session.prev.log`, donc
  rouvrir Editora après un plantage n’efface pas le journal qui l’a consigné.
  Aucun de ces fichiers n’entre dans un export de configuration.

Le **journal des messages** (cliquez sur le message de la barre d’état, ou
`view.messageLog`) garde l’historique de la session des messages passagers de la
barre d’état. Le menu contextuel d’un message propose **Copier**
(*Journal des messages : Copier*, `messageLog.copySelected`) ; Ctrl+C (⌘C), ou
le raccourci de copie de votre jeu de raccourcis (`M-w` dans Emacs), copie
aussi. Esc, ou le raccourci d’annulation de votre jeu de raccourcis (`C-g` dans
Emacs), le ferme. *Journal des messages : Vider* le vide.

## Signaler un problème

**Aide → Signaler un problème…** (`help.reportProblem`, aussi un bouton dans la
fenêtre du Journal de l’application) prépare un rapport de bogue à partir du
Journal de l’application de cette session et de la précédente. Il liste aussi la
version d’Editora, le Java sur lequel il tourne, votre système d’exploitation et
vos extensions, et termine ce bloc par une ligne *Settings:* qui décrit la
configuration d’Editora : le thème, la langue, le jeu de raccourcis, le zoom de
l’interface, la taille de police, les barres affichées, et les fonctions
activées (serveurs de langage, débogage, Git, extensions, IA, etc.). Cette ligne
ne contient aucun chemin, adresse ni clé. Avant que vous ne le voyiez, Editora
remplace ce qui semble privé : les chemins dans votre dossier personnel, votre
nom d’utilisateur, les adresses e-mail, les identifiants dans les URL, les
en-têtes d’authentification et les valeurs qui ressemblent à des jetons. La
fenêtre indique combien il en a remplacé.

Le rapport est affiché, et vous pouvez le modifier, avant que quoi que ce soit
ne quitte votre ordinateur. Editora n’envoie rien de lui-même :

- **Ouvrir un ticket GitHub** copie le rapport et ouvre un nouveau ticket dans
  votre navigateur, prérempli avec lui. Un rapport trop long pour le lien reste
  dans votre presse-papiers, pour que vous le colliez dans le champ *Problem
  report* du ticket. Décrivez ce qui s’est passé, puis soumettez le ticket
  vous-même.
- **Copier** et **Enregistrer…** sont là pour tout autre moyen de l’envoyer.

Le ticket est public, donc relisez d’abord le rapport et supprimez tout ce que
vous préférez ne pas partager.

Quand Editora ne démarre pas, lancez plutôt `editora --report` (voir
[les options de ligne de commande](/docs/cli#flags)). Il écrit le même rapport
dans le dossier courant, affiche son chemin et le lien d’un nouveau ticket, et
ouvre les deux. Sa ligne *Settings:* vient du fichier de paramètres, et le dit
quand ce fichier ne peut pas être lu.

## Après un plantage ou un enregistrement interrompu

- **Modifications non enregistrées.** Si Editora ne s’est pas fermé normalement
  (un plantage, un arrêt forcé, une déconnexion, une coupure de courant), le
  lancement suivant ouvre **Récupérer les modifications non enregistrées** avec
  le texte de chaque onglet qui avait des modifications non enregistrées. Voir
  [la récupération après plantage](/docs/undo-history#crash-recovery). Rouvrez
  la liste à tout moment avec `file.recoverUnsavedEdits`.
- **Un enregistrement qui n’a pas abouti.** Certains fichiers sont écrasés sur
  place plutôt que remplacés. Pendant ce temps, leur contenu précédent est gardé
  dans `save-backups/` dans le dossier de configuration. Si Editora s’arrête au
  milieu, le lancement suivant affiche une boîte de dialogue **Enregistrement
  inachevé** qui nomme la copie de sauvegarde et propose **Restaurer le contenu
  précédent**, **Garder le fichier actuel** ou **Décider plus tard**. Garder le
  fichier actuel supprime la copie de sauvegarde. Quand le fichier lui-même a
  disparu, la copie de sauvegarde est la seule qui reste et ce bouton devient
  **Supprimer la copie**.
- **Enregistrer en administrateur.** Le fichier est sauvegardé à côté de
  lui-même (`<name>.editora-backup`) avant d’être écrasé, et remis en place si
  l’écriture échoue. S’il ne peut pas non plus être remis en place, la barre
  d’état nomme la copie de sauvegarde, et le prochain enregistrement en
  administrateur de ce fichier est refusé jusqu’à ce que vous la restauriez ou
  la supprimiez.
- **Une refactorisation qui déplace ou supprime des fichiers.** Si Editora est
  interrompu au milieu de l’une d’elles, rouvrir le projet affiche une boîte de
  dialogue **Refactorisation interrompue** qui liste les fichiers mis de côté et
  propose de les remettre en place.
- **Un fichier de configuration endommagé.** Un fichier de configuration vide ou
  illisible au démarrage est copié dans `<name>.corrupt.bak` et signalé dans la
  barre d’état plutôt que réinitialisé en silence. Voir
  [Configuration](/docs/configuration#safety-copies).

## Deux éditeurs affichent des paramètres différents

Deux processus Editora sur le même dossier de configuration (le second démarré
avec `--new-instance`) n’écrasent pas les données l’un de l’autre, mais chacun
ne lit les changements de l’autre qu’à son démarrage. Redémarrez celui qui
semble en retard. Voir
[Configuration](/docs/configuration#two-editors-on-one-config-folder).

## La synchronisation des paramètres affiche « Sync ⚠ »

Ce segment de la barre d’état signifie que la dernière synchronisation
automatique a échoué ; cliquez dessus pour ouvrir **Paramètres →
Synchronisation**, où la ligne État donne la raison. Les synchronisations
automatiques ne demandent jamais d’identifiants, donc un dépôt qui exige un mot
de passe ou une phrase secrète SSH échoue tant qu’un assistant d’identification
ou un agent SSH ne peut pas la fournir. Lancez **Synchronisation des
paramètres : Synchroniser maintenant** (`sync.now`) pour essayer avec votre
assistant d’identification. Voir
[Synchronisation des paramètres](/docs/settings-sync#credentials-and-failures).

## Un fichier affiche de mauvais caractères

Editora lit un fichier en UTF-8 sauf si une marque d’ordre des octets ou une
règle `charset` d’un `.editorconfig` dit le contraire. Un fichier dans un autre
encodage s’ouvre quand même sans perdre aucun octet, mais son texte accentué ou
non latin peut sembler illisible, et l’encodage dans la barre d’état est dessiné
dans la couleur d’avertissement. Cliquez dessus et choisissez **Rouvrir avec
l'encodage…** avec le véritable encodage du fichier (Shift_JIS, windows-1251,
GBK, etc.). Editora retient ce choix pour ce fichier. Voir
[Encodages des fichiers](/docs/workspace#file-encodings).

## Performances

Editora vise à rester réactif sur les gros fichiers. Il renonce aux fonctions
coûteuses sur un fichier au-delà de ces tailles, et le dit :

| Un fichier avec | S’ouvre |
| --- | --- |
| 50 000 lignes ou plus | Avec tout sauf son serveur de langage, à moins que le langage le garde plus longtemps (voir [Serveurs de langage (LSP)](/docs/lsp)) ; **Paramètres → Éditeur → Performances** définit ce nombre de lignes |
| 200 000 lignes ou plus, ou 16 Mo ou plus | En mode gros fichier et en [Mode Affichage](/docs/editing#read-only-and-view-mode), sans coloration, repli, Structure, vérification orthographique, minicarte, annulation ni serveur de langage ; la ligne d’état liste ce qui est désactivé, et la fenêtre Structure dit pourquoi elle est vide |
| Une ligne d’un million de caractères ou plus, ou du code minifié | En [Mode Affichage](/docs/editing#read-only-and-view-mode), avec la raison |
| Environ 50 Mo ou plus | En lecture seule, avec un chargement plafonné |
| Plus que la mémoire restante (en général un deuxième ou troisième très gros fichier) | En lecture seule, sous forme d’un extrait de son début ; fermez d’autres gros onglets et rouvrez-le pour le modifier |

Un fichier en Mode Affichage pour l’une de ces raisons se modifie avec
**Activer l'édition** ; la barre d’état indique alors **Modifiable, sans
annulation** tant que l’annulation est désactivée.

Dans un fichier :

| Quoi | Effet |
| --- | --- |
| Une ligne de plus de 20 000 caractères | Pas de coloration syntaxique ; le reste du fichier en a |
| Une ligne de 2 000 caractères ou plus avec plus de 400 jetons, ou une ligne qui prend trop de temps à colorer | Affichée en texte brut |
| Une ligne de 10 000 caractères, ou une longue suite sans espaces (code minifié, image intégrée) | Le fichier s’ouvre sans retour à la ligne même là où le [retour à la ligne automatique](/docs/editing#word-wrap) est activé ; *Affichage : Basculer le retour à la ligne* l’active quand même |
| Rechercher dans un très gros fichier | Cherche en arrière-plan et garde au plus 100 000 correspondances autour de l’actuelle, donc le compteur peut afficher « N sur 100 000+ » ; Suivant, Précédent, Remplacer et Tout remplacer atteignent quand même chaque correspondance |

Si l’édition ou le défilement semblent lourds :

- Vérifiez si un serveur de langage est occupé (la barre de chargement LSP).
- Essayez le **Mode interface simple** (`view.toggleSimpleMode`), qui retire la
  gouttière, la minicarte et les fonctions les plus lourdes.
- Les builds natifs définissent des options de heap et de GC prudentes et
  intègrent un cache de classes AOT pour un démarrage plus rapide ; un cache
  manquant se rabat simplement sur un démarrage normal.

### Toute la fenêtre rame (menus, défilement, saisie)

[Activité](/docs/activity) montre où passe le temps : le **Retard du thread de
l’interface**, le CPU propre à Editora, et si c’est un serveur de langage, un
build ou une extension qui est occupé.

Si tout semble lent, et pas un seul fichier, Editora dessine peut-être sur le
CPU. Il demande d’abord le GPU à JavaFX ; quand celui-ci ne peut pas démarrer,
JavaFX se rabat sur le rendu logiciel. Editora le signale alors une fois dans
la barre d’état, la ligne **Rendu graphique** de [Doctor](#doctor) affiche
**logiciel (CPU)**, et les menus s’ouvrent sans leur ombre, coûteuse à
redessiner sur le CPU.

Sous Linux, la cause habituelle est un pilote graphique mis à jour sans
redémarrage : les bibliothèques du pilote ne correspondent plus au module noyau
encore chargé, et OpenGL ne peut pas démarrer. `nvidia-smi` signale alors
`Driver/library version mismatch`. Redémarrez l’ordinateur. Un affichage X
distant (`ssh -X`), une machine virtuelle sans accélération 3D ou un pilote
manquant en sont aussi la cause. Pour voir la raison donnée par JavaFX, lancez
Editora depuis un terminal avec `-Dprism.verbose=true` dans ses options Java.

## Réinitialiser ou isoler votre configuration

- **Réinitialiser aux valeurs par défaut** dans **Paramètres → Avancé**
  réinitialise chaque préférence, y compris le choix du jeu de raccourcis, qui
  revient à Emacs. Le zoom du texte est conservé, et vos raccourcis réassignés
  restent enregistrés avec le jeu de raccourcis dans lequel vous les avez faits,
  donc ils s’appliquent de nouveau quand vous y revenez.
  Les préférences précédentes sont d’abord enregistrées sous
  `settings.json.before-reset-<date>.bak` dans le dossier de configuration, et
  la barre d’état nomme le fichier ; recopiez-le par-dessus `settings.json`
  pendant qu’Editora est fermé pour annuler la réinitialisation.
- **Exporter la configuration…** compresse en zip le dossier de configuration
  actif pour une sauvegarde ou un rapport de bogue.
- Lancez avec `--dev` ou `--config-dir <path>` pour utiliser une configuration
  séparée sans toucher à celle de tous les jours. Voir
  [Configuration](/docs/configuration) et la
  [référence de la ligne de commande](/docs/cli).

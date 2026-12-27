---
title: Ligne de commande
description: "Les options de ligne de commande pour ouvrir des fichiers, des projets, des dossiers de configuration et les modes de concentration, et exécuter des fichiers .http depuis la ligne de commande."
source: 073a67f7f622
---

Editora accepte quelques arguments en ligne de commande. Avec les installateurs
natifs, c’est le binaire du lanceur qui les accepte ; depuis les sources,
construisez le jar et passez-les-lui :
`java -jar target/Editora-*.jar <flags>`.

## Où est le lanceur ?

Les exemples de cette page écrivent le lanceur `editora`. L’existence de cette
commande dépend de la façon dont vous avez installé :

| Paquet | Lanceur |
| --- | --- |
| **Linux `.deb`** | `editora` dans votre `PATH` (un lien `/usr/bin/editora` vers `/opt/editora/bin/editora`) |
| **Linux `.tar.gz`** | `editora` dans votre `PATH` après `./install.sh` (`~/.local/bin/editora`, ou `/usr/local/bin/editora` avec `sudo`) ; ou lancez `./Editora/bin/Editora` sur place |
| **Linux `.rpm`** | `/opt/editora/bin/editora` ; aucune commande `editora` n’est ajoutée, donc ajoutez votre propre lien symbolique si vous en voulez une |
| **Linux `.AppImage`** | Le fichier `.AppImage` lui-même ; rien n’est ajouté à votre `PATH` |
| **macOS `.dmg`** | Le lanceur propre à l’application installée ; aucune commande `editora` n’est ajoutée à votre `PATH` |
| **Cask Homebrew macOS** | Comme le `.dmg` : l’app va dans Applications, et aucune commande `editora` n’est ajoutée à votre `PATH` |
| **Windows `.msi`** | `editora` dans votre `PATH` : l’installateur y ajoute le dossier d’Editora (et le retire à la désinstallation). Pour ce qui s’affiche dans le terminal, utilisez `editora-cli` (voir plus bas) |
| **Fat jar** | `java -jar Editora-<version>-<platform>.jar` (nécessite le JDK 25) |

Sous Linux, `bin/editora` est un petit script qui lance l’app (`bin/Editora`)
avec `MALLOC_ARENA_MAX=2`, ce qui empêche la bibliothèque C de réserver de la
mémoire par thread et réduit la consommation mémoire d’Editora ; une valeur que
vous définissez vous-même est conservée. Les entrées de menu du `.deb` et de
l’archive tar, la commande `editora` et l’AppImage démarrent tous par lui ;
l’entrée de menu du `.rpm` lance directement `bin/Editora`.

Là où il n’y a pas de commande `editora`, remplacez-la par le lanceur dans les
exemples.

Sous Windows, `Editora.exe` est un programme fenêtré : il ouvre des fichiers
depuis n’importe quel terminal, mais tout ce qu’il affiche est perdu et le
terminal ne l’attend pas. À côté se trouve un lanceur console,
**`editora-cli.exe`**, pour les commandes qui affichent quelque chose :
`editora-cli --version`, `editora-cli --help` et `editora-cli http api.http`
écrivent dans le terminal et renvoient leur code de sortie.

## Options

| Option | Effet |
| --- | --- |
| `--version`, `-V`, `-v` | Affiche la version et quitte (sans interface graphique) |
| `--help`, `-h` | Affiche l’aide et quitte (sans interface graphique) |
| `--config-dir <path>`, `--config-dir=<path>` | Utilise ce dossier de configuration (ou définissez `EDITORA_CONFIG_DIR`) |
| `--dev` | Utilise une configuration isolée `~/.editora-dev/` |
| `--project <dir>`, `--project=<dir>` | Ouvre ce dossier comme projet (si les projets sont activés). Un dossier passé seul, comme dans `editora .`, fait de même |
| `--new-file[=name]` | Ouvre un nouveau tampon sans titre (éventuellement nommé) |
| `--zen` | Démarre en Mode Zen (pour la session seulement) |
| `--expert` | Démarre en Mode Expert, un mode de concentration plus léger (pour la session seulement) |
| `--simple` | Démarre en Mode interface simple (pour la session seulement) |
| `--agent` | Ouvre l’Agent IA dans la [disposition agent](/docs/ai#agent-layout) : la conversation occupe la fenêtre, et les fichiers qu’elle montre s’ouvrent à côté. Avec un dossier, comme dans `editora --agent .`, c’est la fenêtre de ce projet |
| `--prompt <text>`, `--prompt=<text>` | Envoie `<text>` à l’Agent IA une fois la fenêtre ouverte, comme dans `editora --agent . --prompt "Fix the failing tests"` (implique `--agent`) |
| `--resume` | Rouvre la dernière conversation de l’Agent IA du projet (implique `--agent`) ; avec `--prompt`, l’invite va à cette conversation |
| `--ade` | Ouvre l’ADE, la fenêtre des sessions d’agent (alpha), au lieu de l’IDE ; avec `--project <dir>`, sur ce dossier. Les fichiers nommés avec elle s’ouvrent quand même dans l’IDE. Paramètres → Espace de travail → **Démarrer avec** choisit la fenêtre qu’ouvre un lancement simple |
| `--minimized` | Démarre l’ADE derrière son [icône de la zone de notification](/docs/ade#the-tray-icon), ou réduite quand l’icône est désactivée ou qu’aucune n’apparaît (implique `--ade`). C’est ce qu’exécute le [démarrage à l’ouverture de session](/docs/ade#starting-at-login) |
| `--disable-plugins` | Démarre sans charger aucune extension (pour la session seulement) |
| `--single-window[=project]` | N’ouvre qu’une fenêtre, pas tout l’ensemble enregistré (pour la session seulement) |
| `--no-session` | N’ouvre que les fichiers donnés ici ; ne restaure pas la session enregistrée |
| `--new-instance` | Démarre un processus d’éditeur séparé au lieu de confier le lancement à celui qui tourne déjà sur le même dossier de configuration |
| `--diff-ui LEFT RIGHT` | Ouvre des fichiers ou dossiers dans un espace de comparaison isolé |
| `--wait`, `-w` | Ne rend la main que lorsque les fichiers donnés sont fermés (voir [Editora comme éditeur de Git](#editora-as-gits-editor)) |
| `-` | Lit l’entrée standard dans un nouvel onglet (voir [Envoyer la sortie d’une commande à Editora](#piping-into-editora)) |
| `--report` | Écrit un rapport de problème caviardé (détails du système et les deux derniers journaux de session) dans le dossier courant et ouvre un ticket GitHub pour lui, sans démarrer l’éditeur (voir [Signaler un problème](/docs/troubleshooting#reporting-a-problem)) |
| `--` | Chaque argument qui suit est un fichier (voir [Ouvrir des fichiers](#opening-files)) |

Une option qu’Editora ne définit pas arrête le lancement :
`editora --config-dri /tmp/x` affiche `Editora: unknown option: --config-dri`
et comment obtenir de l’aide, et quitte avec le code 2 avant qu’aucune fenêtre
ne s’ouvre, plutôt que de démarrer sur vos vrais paramètres. C’est vrai aussi
pour une option à un seul tiret. Les options JVM qu’un lanceur peut laisser
parmi les arguments (`--add-exports`, `--add-opens`, `-p`) sont ignorées, avec
leurs valeurs.

`--single-window` ouvre exactement une fenêtre au lieu de restaurer toutes
celles qui étaient ouvertes à la dernière fermeture : seul, il ouvre la fenêtre
sans projet ; avec un nom (`--single-window=MyProject`), la fenêtre de ce projet
(en se rabattant sur la fenêtre sans projet si aucun projet ne correspond). Il
ne vaut que pour la session, donc votre disposition multifenêtre enregistrée
n’est pas touchée et le prochain lancement normal restaure tout.

`--no-session` ignore entièrement les fichiers de la session enregistrée et
n’ouvre que ce que vous avez nommé en ligne de commande. Il sert pour un
lancement depuis un gestionnaire de fichiers ou un script, où restaurer la
dernière session ne fait que coûter du temps : chaque fichier restauré est un
tampon à charger et, une fois affiché, un fichier à colorer et un serveur de
langage à lancer, pour des fichiers que vous n’avez pas demandé à voir. Il ne
vaut lui aussi que pour la session, donc vos onglets enregistrés restent tels
quels et ne sont pas remplacés par les fichiers que vous avez ouverts.

`--disable-plugins` ne charge aucune extension pour la session, quoi que disent
Paramètres → Extensions, et n’enregistre rien : c’est la porte de sortie face à
une extension qui bloque ou casse Editora au démarrage. Paramètres → Extensions
et Doctor indiquent quand il est actif. Désactivez l’extension ou supprimez-la
là ; **Redémarrer maintenant** relance Editora sans l’option. Voir
[Extensions](/docs/plugins#if-a-plugin-breaks-startup).

## Editora comme éditeur de Git

Avec `--wait` (ou `-w`), la commande ne rend la main que lorsque les fichiers qu’elle a
ouverts sont fermés, ce que Git et d’autres outils attendent d’un éditeur :

```bash
git config --global core.editor "editora --wait"
export EDITOR="editora --wait"
```

`git commit` ouvre alors le message dans Editora : écrivez-le, enregistrez, puis fermez
l’onglet pour continuer. Les fichiers s’ouvrent là où s’ouvrent ceux de tout lancement,
dans l’éditeur en cours d’exécution. S’il n’y en a pas, un éditeur est démarré, et il
reste ouvert ensuite. Avec plusieurs fichiers, la commande les attend tous. Quitter
Editora met aussi fin à l’attente.

Avec `--diff-ui`, elle attend que la fenêtre de diff soit fermée, pour `git difftool` :

```bash
git config --global diff.tool editora
git config --global difftool.editora.cmd 'editora --wait --diff-ui "$LOCAL" "$REMOTE"'
```

Le code de sortie est 0 une fois que tout est fermé, 1 quand l’éditeur n’a pas pu démarrer
ou s’est arrêté sans fermer les fichiers (un plantage, par exemple), et 2 pour une erreur
d’utilisation, comme `--wait` sans rien à attendre. Ctrl+C met fin à l’attente et laisse
l’onglet ouvert. `--wait` ne peut pas être combiné avec `--new-instance` ni avec
`--disable-plugins`. Sous Windows, utilisez `editora-cli` à la place de `editora`.

## Envoyer la sortie d’une commande à Editora

`-` lit l’entrée standard :

```bash
git diff | editora -
kubectl logs -f deploy/api | editora -
```

- Quand la commande se termine en moins d’une seconde, sa sortie s’ouvre dans un nouvel
  onglet nommé *stdin*, à modifier et à enregistrer comme tout texte non enregistré.
- Quand elle tourne encore, ou écrit plus de 16 Mo, l’onglet est en lecture seule et la
  suit comme un [journal](/docs/log-viewer) : les niveaux sont colorés, et le filtre et
  « Suivre » fonctionnent. Comme pour tout flux de journal, seule la fin d’un flux très
  long est conservée. Fermer l’onglet met fin à la commande.

L’entrée est lue en UTF-8. Ajoutez `--wait` pour que la commande ne rende la main que
lorsque l’onglet est fermé. Un fichier réellement nommé `-` s’ouvre avec `editora ./-`.

## Exécuter des fichiers .http

`editora http` exécute les requêtes d’un ou plusieurs fichiers `.http` sans
ouvrir de fenêtre, pour la CI et les scripts, à la manière de `ijhttp` de
JetBrains :

```bash
editora http api.http
```

Chaque fichier s’exécute comme le fait **Tout exécuter** dans l’éditeur : ses
requêtes dans l’ordre, un seul bocal à cookies, les requêtes suivantes lisant
les réponses précédentes, et les vérifications `# @assert` et les gestionnaires
JavaScript de chaque requête après sa réponse (voir le
[client HTTP](/docs/http-client-scripts)). Il affiche chaque réponse et chaque
résultat de test. Les fichiers d’environnement sont trouvés comme l’éditeur les
trouve.

| Option | Effet |
| --- | --- |
| `-e`, `--env <name>` | Utilise l’environnement `<name>` des fichiers d’environnement |
| `--env-file <file>` | Le fichier d’environnement public (par défaut : `http-client.env.json`, trouvé comme l’éditeur le trouve) |
| `--private-env-file <file>` | Le fichier d’environnement privé (par défaut : `http-client.private.env.json`) |
| `-V`, `--env-variables <name=value>` | Définit une variable par-dessus les fichiers d’environnement ; répétez-la pour en définir d’autres |
| `-P`, `--private-env-variables <name=value>` | Pareil, avec la valeur masquée dans ce qui est affiché |
| `-L`, `--log-level <level>` | `BASIC` (par défaut), `HEADERS` ou `VERBOSE` (corps compris) |
| `-r`, `--report[=<dir>]` | Écrit un rapport JUnit XML dans `<dir>/report.xml` (`reports` par défaut) |
| `--no-scripts` | N’exécute pas les gestionnaires JavaScript ni les scripts de pré-requête, qui demandent Node.js |
| `--node <path>` | Le Node.js qui les exécute (par défaut : `node`) |
| `-h`, `--help` | Affiche les options et quitte |

Les secrets (`$processEnv`, `$env`, `$dotenv`) sont lus et les scripts exécutés
sans demander : lancer la commande vaut le consentement que l’éditeur
demanderait. Le code de sortie est 0 quand chaque requête a reçu une réponse et
que chaque test est passé, 1 quand une requête a échoué ou n’a pas été envoyée,
qu’un test a échoué ou qu’un gestionnaire s’est arrêté sur une erreur, et 2 pour
une erreur d’utilisation, comme une option inconnue, un fichier illisible ou un
environnement qu’aucun fichier d’environnement ne définit. Un statut comme 404
n’est pas à lui seul un échec ; un `# @assert` dit ce qui est attendu. Sous
Windows, lancez-le avec `editora-cli http …`.

## Connecter un agent via MCP

`editora mcp` sert les [outils MCP](/docs/mcp) d’Editora sur l’entrée et la
sortie standard, pour un agent qui lance ses serveurs MCP comme des programmes.
Il trouve tout seul l’éditeur en cours d’exécution, donc il se configure une
seule fois :

```bash
claude mcp add --scope user editora -- editora mcp
```

**Copier la commande de connexion** dans Paramètres → Serveur MCP copie cette
ligne avec le lanceur de votre installation à la place de `editora`. La
commande n’ouvre aucune fenêtre ; Editora doit tourner avec son serveur MCP
activé pour que les outils fonctionnent. Passez `--config-dir <path>` ou `--dev`
pour atteindre un Editora démarré avec eux ; sans eux, `EDITORA_DEV=1` fait ce
que fait `--dev` et `EDITORA_CONFIG_DIR` nomme le dossier de configuration,
comme pour Editora. `--root <folder>` (un chemin absolu) fait porter les
appels d’outils qui ne nomment aucun fichier, comme une recherche ou le statut
Git, sur ce dossier plutôt que sur celui de la fenêtre active ; les propres
agents d’Editora le passent. Sous Windows, utilisez `editora-cli mcp`.

## Ouvrir des fichiers

Passez une ou plusieurs cibles de fichier, chacune éventuellement avec une ligne
et une colonne :

```
editora path/to/file.txt
editora src/Main.java:42
editora notes.md:10:5
```

Chaque cible s’ouvre dans son propre onglet, qui prend le focus, et saute à la
position donnée. Les cibles de fichier, `--project` et `--new-file` se
combinent, donc vous pouvez ouvrir un projet et sauter dans un fichier en une
seule commande.

Chaque argument après `--` est un fichier, donc `editora -- -notes.txt` ouvre un
fichier dont le nom commence par un tiret. Là, un `-` seul est aussi un nom de
fichier.

## Un seul éditeur, pas deux

Si Editora tourne déjà sur le même dossier de configuration, un second lancement
**passe la main à l’éditeur en cours et se termine**. Le processus en cours est
réutilisé, avec ses serveurs de langage et sa mémoire, et aucun second éditeur
n’est démarré. Ce que fait l’éditeur en cours dépend de ce que le lancement a
demandé :

| Lancement | Résultat |
| --- | --- |
| Des fichiers (`editora notes.md`) | Les fichiers s’ouvrent dans une nouvelle fenêtre, ou dans la fenêtre d’un projet ouvert auquel ils appartiennent |
| `--project <dir>` | La fenêtre de ce projet s’ouvre, ou passe au premier plan si elle est déjà ouverte ; les fichiers nommés avec elle s’ouvrent comme onglets dans cette fenêtre |
| `--new-file` | Le nouveau tampon s’ouvre dans une nouvelle fenêtre |
| `--diff-ui LEFT RIGHT` | La comparaison s’ouvre dans sa propre fenêtre |
| `--ade` | La fenêtre ADE s’ouvre, ou passe au premier plan si elle est déjà ouverte (même derrière son icône de la zone de notification) |
| `--minimized` | La fenêtre ADE s’ouvre derrière son icône de la zone de notification ; une fenêtre déjà ouverte reste où elle est |
| Rien à ouvrir (`editora`, ou l’icône de l’application) | La fenêtre actuelle de l’éditeur passe au premier plan |

Les fichiers s’ouvrent dans une **nouvelle fenêtre**, mise au premier plan, avec
le mode de concentration que vous avez demandé (`--expert`, par exemple)
appliqué, donc une entrée de bureau comme « Editora Expert Mode » ouvre bien en
Mode Expert. La fenêtre dans laquelle vous travailliez n’est pas touchée : les
fichiers n’y arrivent pas comme onglets, et son habillage n’est pas modifié.

L’exception est un fichier **déjà ouvert**. La fenêtre qui le contient passe au
premier plan au lieu de l’ouvrir deux fois, car deux tampons indépendants sur un
même fichier perdent des modifications : enregistrer l’un laisse l’autre
périmé.

Les fichiers situés dans le dossier d’un projet **ouvert dans une fenêtre** vont
dans cette fenêtre, comme avec `code FILE` ou `idea FILE` : lancer
`editora src/App.java` depuis un terminal dans votre projet l’ouvre à côté des
autres fichiers du projet, avec son build, ses configurations d’exécution et son
approbation, au lieu d’une fenêtre sans projet.

Ces fenêtres sont exclues de votre disposition enregistrée, donc un fichier
ouvert depuis le gestionnaire de fichiers ne revient pas sous forme de fenêtre
vide au lancement suivant.

Ce passage de main existe parce que, sous Linux et Windows, un gestionnaire de
fichiers passe le chemin comme argument de ligne de commande, ce qui démarre un
nouveau processus. Sans ce passage, cliquer sur un fichier coûterait un
démarrage à froid complet et laisserait un second éditeur résident. macOS n’a
pas ce problème, car le Finder envoie un événement à l’app en cours
d’exécution, et le passage de main emprunte ce même chemin de code.

Deux types de lancement démarrent toujours leur propre processus :

- tout ce qui passe **`--new-instance`**
- `--disable-plugins`, puisque l’éditeur en cours a ses extensions chargées

Une instance est liée à son **dossier de configuration**. `--dev` et
`--config-dir` ne désactivent pas le passage de main ; ils choisissent à quel
dossier, et donc à quel éditeur en cours, un lancement appartient. Un lancement
`--dev` va à l’éditeur qui tourne déjà sur `~/.editora-dev/`, jamais à celui de
tous les jours, et deux sessions `--config-dir` restent indépendantes. Si le
passage de main échoue pour une raison quelconque, le lancement démarre son
propre éditeur.

`--new-instance` donne deux processus sur un même dossier de configuration.
Aucun n’écrase les paramètres ou les données de l’autre, mais chacun ne voit les
changements de l’autre qu’après un redémarrage ; voir
[Configuration](/docs/configuration#two-editors-on-one-config-folder).

## Ouvrir des fichiers depuis le gestionnaire de fichiers

Editora s’enregistre comme éditeur de texte auprès du bureau, donc il apparaît
là où votre gestionnaire de fichiers propose de choisir une application. Ce que
l’installateur peut revendiquer varie selon la plateforme :

| Paquet | Enregistrement |
| --- | --- |
| **Windows `.msi`** | Editora apparaît dans *Ouvrir avec* de l’Explorateur pour les types texte et source qu’il édite |
| **Linux `.deb`** | Une entrée *Ouvrir avec* et une commande `editora` dans votre `PATH` ; il définit aussi *Editora Expert Mode* comme éditeur de texte par défaut du système, ce que votre propre choix par utilisateur remplace toujours |
| **macOS `.dmg`** | *Ouvrir avec* du Finder, via les types de documents déclarés par le bundle de l’app |
| **Linux `.rpm`** | Aucune association : lancez `/opt/editora/bin/Editora`, ou ouvrez les fichiers depuis Editora |
| **Linux `.tar.gz`** | `install.sh` ajoute une entrée au menu des applications et la commande `editora` |
| **Linux `.AppImage`** | Rien n’est enregistré : le fichier s’exécute sur place |

Windows transmet le fichier choisi dans un gestionnaire de fichiers à une
application sous forme d’argument de ligne de commande, et rien n’associe une
extension à Editora sauf si l’installateur le déclare. Le MSI enregistre Editora
pour ces types, ce qui permet à un gestionnaire de fichiers de lui transmettre
un fichier.

**Il ne prend pas le contrôle de vos associations existantes.** Sous Windows 8
et suivants, le choix par utilisateur du shell l’emporte sur tout ce qu’écrit un
installateur, donc un type que vous ouvrez déjà avec autre chose continue de
s’ouvrir avec et Editora est proposé à côté. Une extension que rien d’autre ne
revendique s’ouvre bien avec Editora, ce qui est le résultat voulu pour des
types comme `.tfvars`.

La liste comprend chaque extension qu’Editora associe à un langage, moins
`.html`, `.htm`, `.xhtml` et `.svg`, laissées au navigateur et à la visionneuse
d’images. Le paquet Linux fait le même choix, donc les deux installateurs
revendiquent les mêmes types.

## Exemples

```bash
# A throwaway instance that won't touch your real config
editora --dev

# Open a folder as a project and jump to a line
editora --project ~/code/app src/main/java/App.java:88

# Start a quick scratch buffer in Zen mode
editora --new-file=scratch.md --zen

# Open a file in a second editor rather than the running one
editora --new-instance notes.md

# Bring the running editor to the front
editora

# What a desktop "Open With" entry passes: just these files, no saved session
editora --expert --single-window --no-session README.md
```

`--zen`, `--expert` et `--simple` n’affectent que la session en cours ; ils ne
modifient pas vos préférences enregistrées. Les options de dossier de
configuration sont documentées dans [Configuration](/docs/configuration).

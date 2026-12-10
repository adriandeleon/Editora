---
title: "Shell & Bash"
description: "Le serveur de langage Bash, ShellCheck et shfmt, l’exécution des scripts shell, et le débogage de Bash."
source: b5d240838eca
---

Les scripts shell tirent leur intelligence du code de `bash-language-server` avec ShellCheck et shfmt, s’exécutent depuis la gouttière, et les scripts Bash se déboguent avec bashdb. Ce que tous les langages partagent se trouve dans les pages [serveurs de langage](/docs/lsp), [exécution](/docs/run-debug) et [débogage](/docs/debugging).

## Serveur de langage

Les scripts shell utilisent **bash-language-server** (`bash-language-server start`).
Il sert les fichiers `.sh`, `.bash`, `.zsh`, `.ksh`, `.mksh`, `.command` et `.bats`,
les fichiers de configuration du shell comme `.bashrc` et `.profile`, les fichiers dont le shebang
nomme un shell, et tout fichier avec une ligne `# shellcheck shell=bash` (ou `sh`, `dash`,
`ksh`) près du début, comme un fichier `.inc` inclus par source. Un `PKGBUILD` est aussi un
script shell ; ses variables `pkgname`, `pkgver` et autres variables makepkg ne sont pas
signalées comme inutilisées (SC2034) ou non définies (SC2154).

Si les serveurs de langage sont désactivés (Paramètres → LSP), le premier script shell qu’une fenêtre
ouvre demande **Activer l’intelligence de code pour les scripts shell ?** avec **Activer** et
**Plus tard**, une fois par fenêtre, comme la [proposition pour Python](/docs/python#language-server).

Les fichiers de démarrage de zsh (`.zshrc`, `.zshenv`, `.zprofile`, `.zlogin`, `.zlogout`)
ne sont pas ouverts sur le serveur Bash. ShellCheck n’a pas de mode zsh et signalerait
des erreurs dans du zsh valide : ces fichiers ont donc la coloration et le repli mais pas de
serveur de langage. Un script zsh (un fichier `.zsh`, un shebang zsh, ou une ligne
`# shellcheck shell=zsh`) reste sur le serveur pour la complétion, le survol et les
symboles, mais rien ne l’analyse : l’erreur « only supports sh/bash » de ShellCheck est
masquée, et le compteur de problèmes indique **Non vérifié : ShellCheck n’a pas de mode
zsh**.

Les scripts hors de tout dépôt Git (dans `~/bin`, `/etc` ou un dossier isolé)
partagent un seul serveur Bash par fenêtre, qui ne lit aucun autre script en
arrière-plan.

### Installer le serveur Bash

**Installer** sur la bannière, dans Paramètres → LSP ou dans Doctor installe
bash-language-server **5.8.1** avec npm, la version avec laquelle Editora est testé,
ainsi que ShellCheck et shfmt quand ils manquent. Il faut **Node.js
20 ou plus récent** ; avec un Node.js plus ancien, l’installation s’arrête et indique quelle version
elle a trouvée. La ligne **Bash / Shell** de Doctor indique la version installée et avertit,
avec **Mettre à jour**, quand elle est antérieure à 5.7. Une commande Bash définie dans les Paramètres
qui est introuvable donne une bannière qui ouvre les Paramètres au lieu d’une installation.

bash-language-server est un programme Node.js. Quand Editora démarre là où `node` n’est
pas dans le `PATH` (depuis un lanceur de bureau, sans la configuration de nvm), le serveur
ne peut pas démarrer : Doctor indique que le serveur a besoin de Node.js, et son bouton **Redémarrer les
serveurs de langage** réessaie une fois le problème corrigé.

### ShellCheck et shfmt

Le serveur Bash trouve les problèmes avec **ShellCheck** et met en forme avec **shfmt**.
Sans ShellCheck, un script n’a aucun diagnostic ; sans shfmt, **Formater le
document** ne change rien. Editora indique si chacun est présent :

- La carte **Bash / Shell** de **Paramètres → LSP** a un champ de commande et une
  ligne Détecté pour chacun, par exemple *ShellCheck : trouvé (/usr/bin/shellcheck)*
  ou *shfmt : introuvable*.
- [Doctor](/docs/doctor) a une ligne **ShellCheck** et une ligne **shfmt**
  sous le serveur Bash / Shell.
- Ouvrir un script quand le serveur est installé mais pas ShellCheck ou shfmt
  affiche une bannière qui dit ce qui manque (*ShellCheck et shfmt ne sont pas
  installés — les scripts shell n’ont ni problèmes signalés ni formatage.*) avec **Installer**
  et **Plus tard**. Plus tard vaut pour la fenêtre. Formater le document sans shfmt
  indique que shfmt est introuvable.

Pour les installer, utilisez le bouton **Installer…** à côté de l’une ou l’autre ligne dans les Paramètres,
le bouton Installer… de Doctor, ou **Installer : ShellCheck et shfmt**
(`install.shellTools`) dans la palette, qui installe celui qui manque.
Editora télécharge la version officielle pour votre système (ShellCheck 0.11.0 et
shfmt 3.14.1, pour Linux x64 et arm64, macOS Intel et Apple silicon, et
Windows x64). Il vérifie chaque téléchargement par rapport à une empreinte SHA-256 intégrée à
Editora et refuse celui qui ne correspond pas : rien n’est donc installé à partir d’un
fichier modifié ou endommagé. Les programmes vont dans `plugins/tools` de votre dossier
de configuration.

Les champs **Commande ShellCheck** et **Commande shfmt** de la carte Bash choisissent
quelle copie le serveur exécute. Vides, ils utilisent la copie installée par Editora,
sinon le programme de ce nom dans votre `PATH`. Un chemin que vous saisissez l’emporte toujours.
Sur un [hôte distant](/docs/lsp#language-servers-on-a-remote-host), dans un conteneur et dans
WSL, ShellCheck et shfmt sont ceux que trouve le `PATH` de ce côté.

![shelf.sh avec des constats ShellCheck soulignés et la fenêtre Problèmes en listant trois avec leurs codes : item appears unused (SC2034), missing_variable is referenced but not assigned (SC2154), et Double quote to prevent globbing and word splitting (SC2086)](/screenshots/docs/shell-shellcheck.png "Des constats ShellCheck du serveur Bash, soulignés dans le script et listés dans Problèmes.")

### Options du serveur Bash

La carte Bash / Shell contient aussi les réglages propres au serveur :

| Paramètre | Ce qu’il fait |
| --- | --- |
| Analyser avec ShellCheck | Activé par défaut. Désactivé : les scripts n’ont aucun problème ShellCheck et Editora cesse de signaler que ShellCheck manque ; la complétion, le survol et la navigation continuent de fonctionner |
| Formater avec shfmt | Activé par défaut. Désactivé : Formater le document laisse les scripts tels quels et Editora cesse de signaler que shfmt manque |
| Arguments de ShellCheck | Ajoutés à chaque exécution de ShellCheck, par exemple `--severity=warning` pour masquer les notes et les indications de style, ou `--exclude=SC2034`. Mettez entre guillemets un argument qui contient des espaces. Les fichiers inclus par source sont déjà suivis : `-x` n’est donc pas nécessaire |
| Expliquer les lignes source que le serveur ne peut pas suivre | Activé par défaut. Une ligne `source` dont le chemin est calculé, comme `source "$(dirname "$0")/lib.sh"` ou `source "${BASH_SOURCE%/*}/lib.sh"`, reçoit une indication. Ajoutez `# shellcheck source=lib.sh` au-dessus, et Aller à la définition, le survol et la complétion atteignent ce fichier |
| Dialecte de shfmt | La syntaxe shell que lit Formater le document : Automatique (d’après le shebang), Bash, POSIX sh, mksh ou Bats |
| Indenter les branches de case, Placer && et \|\| en début de ligne, Accolade ouvrante d’une fonction sur sa propre ligne, Espace après les redirections, Simplifier le code au formatage, Conserver l’alignement en colonnes | Les options de style de shfmt, toutes désactivées par défaut |
| Ignorer les options shfmt de .editorconfig | Si un `.editorconfig` définit **une quelconque** propriété shfmt (comme `switch_case_indent`), toutes les options ci-dessus, dialecte compris, sont ignorées pour ce fichier, sauf si ceci est activé |
| Scripts lus en arrière-plan | Combien de scripts de l’espace de travail le serveur lit pour Aller au symbole et la complétion entre fichiers (500 par défaut ; 0 le désactive) |
| Symboles de tous les scripts de l’espace de travail | Compléter, trouver et renommer les fonctions et variables de tous les scripts, et pas seulement de ceux inclus par source |
| Serveur explainshell | L’adresse d’un serveur [explainshell](https://github.com/idank/explainshell), pour une aide au survol sur les options d’une commande. Le survol lui envoie **toute la ligne de commande** sous le curseur, y compris tout mot de passe ou jeton qu’elle contient. Utilisez `https://` ; le simple `http://` n’est accepté que pour cette machine (`localhost`). Un survol qui attend plus de 5 secondes abandonne avec *explainshell n’a pas répondu*. Vide (par défaut), il est désactivé |

Un projet peut définir les mêmes options pour tous ceux qui l’ouvrent, avec un objet `bashIde`
dans son `.editora/settings.json` (voir
[Réglages par projet](/docs/lsp#per-project-overrides)). Il utilise les noms de clés propres au
serveur, les mêmes que ceux de l’extension Bash IDE de VS Code :

```json
{
  "bashIde": {
    "shellcheckArguments": ["--severity=warning"],
    "backgroundAnalysisMaxFiles": 2000,
    "globPattern": "**/*@(.sh|.bash|.inc)",
    "shfmt": { "caseIndent": true, "languageDialect": "bash" }
  }
}
```

Les clés sont `shellcheckPath`, `shellcheckArguments` (une chaîne ou une liste),
`explainshellEndpoint`, `backgroundAnalysisMaxFiles`,
`includeAllWorkspaceSymbols`, `enableSourceErrorDiagnostics`, `globPattern`,
`logLevel`, `shellcheckExternalSources`, `backgroundAnalysisIgnore`, et un
objet `shfmt` avec `path`, `languageDialect`, `simplifyCode`,
`binaryNextLine`, `caseIndent`, `funcNextLine`, `spaceRedirects`,
`keepPadding`, `ignoreEditorconfig` et `additionalArguments`.
`shellcheckExternalSources` et `backgroundAnalysisIgnore` demandent
bash-language-server 5.7 ou plus récent. Une clé que le projet omet garde votre propre
réglage, et une valeur du mauvais type est ignorée. `"shellcheckPath": ""` ou
`"shfmt": {"path": ""}` désactive cet outil pour le projet.

Le `bashIde` d’un projet ne s’applique qu’aux scripts de ce projet. Un script
d’un autre dossier ouvert dans la même fenêtre garde vos propres réglages. Le
chemin de ShellCheck, le chemin de shfmt, le serveur explainshell et toute clé qu’Editora
ne connaît pas nomment un programme à exécuter ou un endroit où envoyer votre code : ils ne
s’appliquent donc que dans un dossier approuvé, comme les commandes de serveur d’un projet ; les autres
clés s’appliquent toujours. Quand un projet remplace des options, la carte Bash / Shell
indique lesquelles.

### Mettre en forme, renommer et rechercher les références dans les scripts

- **Formater le document** dit pourquoi shfmt n’a pas pu mettre en forme un script, avec la ligne :
  *Formatage impossible : ligne 5 : `for` statement must end with `done`*. Un
  script `#!/bin/sh` qui utilise des tableaux ou `[[ ]]` est lu comme du sh POSIX, et le
  message suggère de passer le shebang à bash ou de régler le dialecte de shfmt.
  Le serveur ne peut pas mettre en forme une sélection : Mettre en forme la sélection met donc en forme tout le
  fichier et le dit.
- **Renommer** fonctionne sur vos fonctions et variables, à travers les fichiers qui
  s’incluent les uns les autres par source. Sur une commande comme `echo`, `cd` ou `ls`, c’est refusé :
  *echo est une commande, pas une fonction ni une variable définie dans vos scripts*. Le
  nouveau nom doit être un nom shell valide ; un nom de fonction peut aussi contenir `-`,
  `.` et `:`.
- **Rechercher les références** sur un appel liste chaque appel, celui où vous êtes compris,
  et omet la définition.
- **Les corrections rapides** disent ce qu’elles font : *Corriger SC2006 : Use $(...) notation instead of
  legacy backticks*. *Désactiver SC2086 pour cette commande* ajoute une ligne
  `# shellcheck disable=SC2086` au-dessus de la commande (bash-language-server 5.8
  la propose aussi pour tout le fichier) ; ces suppressions sont listées sous
  **Supprimer l’avertissement**, après les corrections.
- **La complétion** liste d’abord les mots-clés et les extraits, puis les fonctions et variables
  de votre script, puis les commandes intégrées et les commandes, chacun avec son étiquette. Après `$`
  ou `${`, elle ne propose que des variables.
- Une bibliothèque que vous incluez avec `source` et qui change sur le disque (un `git pull`, un autre éditeur) est
  relue, si bien qu’Aller à la définition et la complétion la suivent sans redémarrage.

Les positions sur une ligne contenant des emoji ou d’autres caractères hors du plan
multilingue de base sont correctes : Editora convertit les colonnes de ShellCheck.

bash-language-server ne peut pas suivre `source` dans un dossier dont le chemin contient
une espace ou un autre caractère qui doit être échappé dans une URL (`My Scripts`,
`Proyectos 2026`). Aller à la définition, le survol et la complétion entre fichiers ne
fonctionnent pas pour les scripts qui s’y trouvent ; les diagnostics et tout ce qui reste dans un seul fichier fonctionnent.

### Où ShellCheck trouve .shellcheckrc

ShellCheck cherche un fichier `.shellcheckrc` dans la racine de l’espace de travail du serveur (le
dossier du projet ou du dépôt) et les dossiers au-dessus. Les scripts hors de tout
dépôt partagent un serveur dont la racine est dans le dossier de configuration d’Editora : un
`.shellcheckrc` à côté d’un tel script n’est donc pas lu ; utilisez des directives `# shellcheck`
dans le script, ou un `~/.shellcheckrc`. Un `.shellcheckrc` dans un sous-dossier du projet n’est pas
lu, car le serveur donne à ShellCheck le texte du script plutôt que son
chemin. Mettez les réglages communs dans le
`.shellcheckrc` racine, et utilisez `# shellcheck disable=SC2086` (ou d’autres
directives `# shellcheck`) dans le script lui-même pour tout ce qui s’applique à
un seul dossier ou fichier.

## Exécution

<a id="running-scripts"></a>Un script shell s’exécute sous l’interpréteur que nomme son **shebang**, comme le ferait `./script`
dans un terminal, avec les options du shebang :

| Première ligne | Exécute |
| --- | --- |
| `#!/bin/bash -eu` | `/bin/bash -eu script` |
| `#!/usr/bin/env -S bash -e` | `bash -e script` |
| `#!/bin/sh` | `/bin/sh script` |
| `#!/usr/bin/env zsh` | `zsh script` |
| `#!/usr/bin/env python3` | `python3 script` |
| aucune | `bash script`, ou `zsh` pour un fichier `.zsh` |

Les formes `env` sont lues comme `env` les lit : `env -u NAME` exécute le script
sans `NAME` défini, et `env -C DIR` l’exécute dans ce dossier (Exécuter signale un
dossier qui n’existe pas). `#!/bin/busybox sh` exécute le shell de busybox. Quand un
chemin d’interpréteur du shebang n’existe pas sur cette machine, Exécuter utilise à la place la
commande de ce nom dans votre `PATH`. Une
[configuration d’exécution](/docs/run-debug#run-configurations) peut définir son propre interpréteur.

Une exécution shell reçoit `TERM=xterm-256color`, si bien que les scripts qui demandent des couleurs à `tput`
les obtiennent. Quand un script bash pose une question avec `read -p "Name: "`, l’invite
s’affiche dans la console, bien que bash n’affiche de telles invites que dans un
terminal ; tapez la réponse dans le champ de saisie.

Si le script a des fins de ligne Windows (CRLF) ou commence par une marque d’ordre des octets,
Exécuter avertit d’abord, car bash échoue alors avec des erreurs qui ne mentionnent jamais la
cause. **Convertir et exécuter** enregistre le fichier avec des fins de ligne LF (et en UTF-8
sans marque d’ordre des octets) et l’exécute ; **Exécuter quand même** l’exécute tel quel. Quand
`.editorconfig` impose CRLF pour le fichier, seul Exécuter quand même est proposé.

Sous **Windows**, `bash` et `sh` viennent de **Git Bash** : celui à côté du
`git.exe` de votre `PATH`, puis une installation standard de Git for Windows, puis tout autre
`bash` de votre `PATH` (MSYS2, Cygwin). Le lanceur WSL de `System32` n’est jamais
utilisé, car il ne peut pas ouvrir un chemin Windows. Les lignes tapées dans la console
atteignent le script avec des fins de ligne Unix.

Un script Bash peut aussi être débogué : voir [Déboguer Bash](#debugging). Un
script d’un autre shell, comme zsh ou fish, ne le peut pas ; utilisez
[Exécuter avec trace](/docs/run-debug#run-with-trace) pour voir chaque ligne pendant son exécution.

## Débogage

Un script Bash se débogue avec bashdb, via Bash Debug (vscode-bash-debug),
l’adaptateur de l’extension Bash Debug de VS Code. **Débogage : Démarrer / Continuer**
(`debug.start` : `C-c C-d d` dans le clavier Emacs, F5 dans les claviers VS Code, CUA et
Sublime Text, Shift+F9 (⌃D sur macOS) dans le clavier IntelliJ IDEA) ou **Déboguer le fichier** exécute le script sous le bashdb que
fournit Bash Debug, dans le dossier du script, avec les arguments définis par **Fichier : Exécuter
avec des arguments…**, et s’exécute jusqu’à votre premier point d’arrêt. Pas par-dessus, Pas dans et
Pas hors avancent ligne par ligne, et la sortie du script arrive dans la console de débogage.

Un script est débogué quand son shebang nomme `bash` ou `sh`, ou quand il n’a pas de
shebang. Un script d’un autre shell, comme un fichier `.zsh` ou `.fish` ou un
script `#!/usr/bin/env zsh`, ne peut pas l’être : Déboguer le dit et renvoie à
[Exécuter avec trace](/docs/run-debug#run-with-trace). Une
[configuration d’exécution](/docs/run-debug#run-configurations) shell ne peut pas non plus être déboguée ; ouvrez son
script et déboguez-le.

Variables ne liste que ce que donne bashdb, comme `$PWD` et `$?`. Lisez une
variable dans un [espion](/docs/debugging-values#watches), dans la console de débogage ou en la survolant : `total`,
`$total` et `${total}` donnent tous sa valeur. Bash n’a pas d’exceptions : il n’y a
donc pas de points d’arrêt sur exception. Une configuration [launch.json](/docs/debugging-sessions#launchjson-configurations)
`bashdb` lance un script comme le fait VS Code ; Bash Debug ne peut pas
s’attacher à un script déjà en cours d’exécution.

Bash Debug tourne sur Node.js et utilise les `bash`, `cat`, `mkfifo` et `pkill`
de votre `PATH`. Editora trouve Bash Debug
tel que défini sur la carte **Bash (bashdb)** de **Paramètres → Débogage** (son
`bashDebug.js`), sinon dans sa propre installation, sinon dans l’extension Bash Debug de VS Code
(`rogalmic.bash-debug`). Le bouton **Installer…** de la carte télécharge Bash Debug
0.3.9 depuis Open VSX, avec son propre bashdb ; Bash lui-même n’est pas installé par
Editora.

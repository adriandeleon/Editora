---
title: "Python"
description: "Pyright et l’interpréteur Python, les sous-projets et la mise en forme, l’exécution de scripts, et le débogage de Python avec debugpy."
source: 17408a7a12e0
---

Python tire son intelligence du code de Pyright, exécute un script depuis sa garde `__main__`, et se débogue avec debugpy. Ce que tous les langages partagent se trouve dans les pages [serveurs de langage](/docs/lsp), [exécution](/docs/run-debug) et [débogage](/docs/debugging) ; cette page couvre ce qui est propre à Python.

## Serveur de langage

Les fichiers Python utilisent **Pyright** (`pyright-langserver --stdio`). Si les serveurs
de langage sont désactivés (Paramètres → LSP), le premier fichier Python qu’une fenêtre ouvre demande
**Activer l'intelligence de code Python ?** avec **Activer** et **Plus tard**. La proposition vient
une fois par fenêtre et suit le même interrupteur que les bannières d’installation
(`view.toggleInstallPrompts`). Elle n’est pas affichée tant que **Activer Python (Pyright)**
est désactivé dans Paramètres → LSP.

### L’interpréteur Python

Pyright analyse votre code avec un interpréteur Python, et il ne peut résoudre que
les paquets installés dans cet interpréteur. Editora choisit un interpréteur par
fichier et l’utilise pour Exécuter, Déboguer, les tests, Pyright et Formater le document.
La première correspondance l’emporte :

1. le champ **Interpréteur** d’une [configuration d’exécution](/docs/run-debug), pour cette
   configuration ;
2. l’interpréteur choisi pour ce projet (voir ci-dessous) ;
3. l’environnement depuis lequel Editora a été démarré (`$VIRTUAL_ENV`, puis
   `$CONDA_PREFIX`) : activer un environnement virtuel avant de démarrer
   Editora fonctionne donc ;
4. un environnement virtuel dans le projet : un dossier `.venv`, `venv`, `env` ou `.env`
   avec un `pyvenv.cfg`, cherché depuis le dossier du fichier jusqu’à la
   racine du projet. Pyright et l’élément de la barre d’état cherchent depuis le dossier où Pyright
   est enraciné, si bien qu’un [sous-projet Python](#python-sub-projects) trouve le sien.
   Seulement dans un [dossier approuvé](/docs/trusted-folders) : le
   `python` de l’environnement est ce que le dossier fournit, et Pyright exécute l’interpréteur qu’on lui
   indique. D’ici là, les étapes suivantes répondent, et l’infobulle de l’élément d’état indique
   que l’environnement du dossier attend l’approbation ;
5. **Paramètres → LSP → Python → Interpréteur Python (par défaut pour Exécuter, Déboguer et
   l'intelligence du code)**, qui peut être un chemin ou un simple nom comme python3.12
   cherché dans le `PATH` ;
6. le Python du système dans le `PATH` (`python3`, puis `python` ; sous Windows `py -3`,
   puis `python`, jamais le raccourci du Microsoft Store).

Un élément de la barre d’état sur les fichiers Python montre le résultat et sa raison, par exemple
`Python 3.13.5 (.venv)`, `Python 3.12.4 (PATH)` ou `Python 3.13.5 (picked)`.
C’est l’interpréteur avec lequel Pyright analyse. Survolez-le pour voir la commande complète.
Cliquez dessus, appuyez sur Enter après l’avoir atteint avec Tab, ou lancez **Python : choisir
l'interpréteur** (`python.selectInterpreter`), pour en choisir un autre : **Détecter
automatiquement** (l’ordre ci-dessus), celui en cours d’utilisation, les environnements du projet,
chaque Python du `PATH`, ou **Parcourir…** pour n’importe quel fichier. La ligne d’un environnement nomme
son dossier, par exemple `Python 3.13.5 — .venv` ou
`Python 3.13.5 — services/api/venv`, avec un long chemin raccourci au milieu, et la saisie
filtre les lignes par chemin comme par nom. Un interpréteur trouvé deux fois dans le
`PATH` est listé une fois. **Parcourir…** vérifie que le fichier répond à `--version` comme
le fait Python et ne change rien sinon. Le choix garde toute la
commande, arguments compris. Il est gardé par projet ; dans le dossier du projet,
il est enregistré comme chemin relatif. Dans une fenêtre sans projet, il s’applique à
tous les fichiers Python isolés de cette fenêtre.

La carte **Python** de Paramètres → LSP contient l’interpréteur par défaut, une
ligne **Python : choisir l'interpréteur** dont le bouton **Choisir…** ouvre le même
sélecteur pour le projet de cette fenêtre, et **Formater à l'enregistrement (Ruff/Black)**. La carte
peut être modifiée avec les serveurs de langage et le débogage désactivés.

Pyright reçoit l’interpréteur, si bien que les paquets du `.venv` d’un projet se résolvent
sans `pyrightconfig.json`. Un choix modifié atteint aussitôt le serveur en cours.
Il en va de même d’un environnement virtuel créé pendant que le projet est ouvert, dès que son
`pyvenv.cfg` est écrit, et d’un paquet qui y est installé avec `pip install` :
ses imports se résolvent en quelques secondes, sans redémarrage.
Un `pyrightconfig.json` ou une section `[tool.pyright]` avec `venvPath` et `venv`
l’emporte toujours dans Pyright, et des réglages comme `pythonVersion` ou
`typeCheckingMode` y ont aussi leur place.
[Doctor](/docs/doctor) affiche le même interpréteur dans sa
ligne **Interpréteur Python**, dont le bouton **Paramètres…** ouvre la carte Python.

### Sous-projets Python

La racine du serveur Python est le dossier le plus proche contenant un `pyproject.toml`,
`setup.py`, `setup.cfg` ou `pyrightconfig.json`, sinon le dépôt (`.git`),
sinon le `requirements.txt` ou `Pipfile` le plus proche. Un `docs/requirements.txt`
ne sépare donc pas la documentation du paquet qu’elle documente.

Dans une fenêtre de projet, la racine du projet est la racine, sauf pour un
sous-projet Python : un dossier dans le projet avec son propre `pyproject.toml`,
`setup.py`, `setup.cfg` ou `pyrightconfig.json`, comme un `backend/` à côté d’un
`frontend/`. C’est un dossier d’espace de travail à part entière, avec son propre `.venv`, son propre
`src/` et ses propres réglages `[tool.pyright]`, et l’élément de la barre d’état sur ses
fichiers nomme ce `.venv`. Le projet et ses sous-projets partagent un seul processus
Pyright : chaque sous-projet y est ajouté comme dossier d’espace de travail (voir
[Racines d’espace de travail et durée de vie](/docs/lsp#workspace-roots-and-lifetime)). Un membre d’un espace de travail uv (sous un `pyproject.toml` avec
`[tool.uv.workspace]`) partage le serveur de l’espace de travail et son unique `.venv`.
Sans projet, un membre d’un espace de travail uv trouve quand même le `.venv` de l’espace de travail.
Les projets distants gardent un seul serveur à la racine du projet.

### Ce qu’ajoute Pyright

- **Les noms inutilisés sont estompés** (un import ou une variable que rien ne lit) et
  **les appels à une fonction dépréciée sont barrés**. Ces marques sont dessinées
  dans l’éditeur mais ne sont pas listées dans la fenêtre Problèmes ni comptées par le compteur
  de problèmes, où elles noieraient les vraies erreurs.
- **Organiser les imports** (`lsp.organizeImports`) trie et regroupe les imports
  avec la propre commande de Pyright. Il laisse les imports inutilisés en place ; ce sont ceux
  qui sont estompés.
- **Rechercher les références** depuis un appel liste cet appel avec les autres, et sur le seul
  appel d’une fonction il reste là au lieu de sauter à la définition.
- **Aller à la définition** dans la bibliothèque standard, les site-packages (le `.venv`
  propre au projet compris) ou les stubs fournis avec Pyright ouvre ce fichier en mode
  Affichage, sur le serveur du projet, et sans les erreurs de type propres à la bibliothèque.
  La barre d’état indique **Lecture seule**, et **Activer l'édition** dans la barre du mode
  Affichage le rend modifiable.
- Un tampon **sans titre** réglé sur Python est aussi analysé. Dans une fenêtre de projet, il
  voit les modules du projet. Une fois enregistré, son fichier prend le relais.
- Un fichier Python garde son serveur jusqu’à **50 000 lignes**, même quand la
  limite **Désactiver le serveur de langage au-delà de** (50 000 lignes par défaut) est réglée
  plus bas. Pyright peut mettre plusieurs secondes à répondre sur un
  fichier aussi gros ; la complétion indique **Waiting for Pyright…** pendant ce temps.

Pyright ne donne ni indications intégrées, ni coloration sémantique, ni lentilles de code. Activer l’une
d’elles dans un fichier Python le signale dans la barre d’état. basedpyright, défini comme
serveur Python ci-dessous, donne des indications intégrées et une coloration sémantique.

Pour utiliser un autre serveur, définissez la commande Python dans **Paramètres → LSP**, par exemple
`basedpyright-langserver --stdio`. Si cette commande est introuvable, la bannière
la nomme et propose **Réglages…**, au lieu d’installer Pyright.

![shelf.py avec le curseur sur un appel à checkout et la carte de survol de Pyright : def checkout(shelf: tuple[Item, ...], limit: int) -> tuple[list[str], float] et sa docstring ; la barre d’état affiche LSP: pyright-langserver et Python 3.13.5 (PATH)](/screenshots/docs/python-hover.png "Le survol de Pyright : la signature déduite et la docstring.")

### Corrections rapides Python

Pyright répond à une demande d’actions de code par une liste vide ; Editora ajoute donc les
siennes aux **Actions de code** et à l’ampoule sur un problème Python :

- **Importer Path depuis pathlib** (ou **Importer os**) sur un nom qui n’est pas
  défini. Les propres suggestions d’import de Pyright viennent en premier ; quand il n’en a pas, une
  liste intégrée de noms et de modules courants de la bibliothèque standard fournit
  l’import. La nouvelle ligne va après les imports du fichier, ou dans son
  `from pathlib import …` existant sur une ligne. Un module de votre projet que rien dans
  le fichier n’atteint encore n’est pas proposé.
- **Supprimer l’import inutilisé sys** sur un import estompé, un nom à la fois.
- **Ignorer reportAssignmentType sur cette ligne**, listé sous **Supprimer l’avertissement**, sur
  une erreur, un avertissement ou une information qui nomme sa règle Pyright. Il ajoute
  `# pyright: ignore[reportAssignmentType]` à la fin de la ligne, ou ajoute la
  règle au commentaire ignore existant de la ligne. Il n’est pas proposé sur une ligne qui
  se termine dans une chaîne ou par une barre oblique inverse.

### Mettre en forme Python

Pyright ne met pas en forme. **LSP : Formater le document** (`lsp.formatDocument`) sur un
fichier Python exécute **Ruff** (`ruff format`) ou, à défaut, **Black**, en leur
donnant le texte de l’éditeur avec le nom du fichier pour qu’ils lisent le
`pyproject.toml` du projet. Chacun est cherché d’abord dans l’environnement de l’interpréteur
(le `.venv` du projet), puis dans le `PATH`, dans cet ordre : le Ruff de l’environnement,
le Black de l’environnement, Ruff dans le `PATH`, Black dans le `PATH`. Le résultat est une seule
modification annulable, et la barre d’état nomme l’outil, par exemple
`Formatted with ruff`. Cela fonctionne aussi avec les serveurs de langage désactivés.

Si aucun n’est installé, la barre d’état le dit ; installez-en un dans l’environnement
du projet (`pip install ruff`). Un serveur Python qui met en forme lui-même, comme
`ruff server`, garde la tâche. La ligne **Formateur Python** de Doctor indique quel
outil Formater le document utilisera. Un formateur absent y est facultatif, et ne donne un
avertissement que tant que Formater à l'enregistrement est activé.

Le texte reste tel qu’il était, et la barre d’état dit pourquoi, quand :

- le formateur n’affiche rien pour un fichier qui n’est pas vide, ce qui signifie généralement
  que le fichier correspond à son réglage `force-exclude` ;
- le résultat dépasse 10 Mo ;
- le tampon est restreint (*Élargissez le tampon pour le mettre en forme*) ou en lecture seule ;
- le fichier est sur une autre machine (*Ruff et Black ne peuvent pas encore mettre en forme un fichier
  situé sur une autre machine*). Un serveur Python qui met en forme lui-même met quand même en forme
  les fichiers distants.

Un formateur qui écrit des fins de ligne CRLF n’ajoute pas de lignes vides, et le fichier est
enregistré avec ses propres fins de ligne. Une mise en forme qui se termine après un changement d’onglet
arrive quand même dans son propre fichier.

**Formater à l'enregistrement (Ruff/Black)** sur la carte Python de Paramètres → LSP met en forme un
fichier Python avec Ruff ou Black après son enregistrement, puis l’enregistre de nouveau. C’est
désactivé par défaut, ne s’exécute qu’après un enregistrement explicite (jamais après l’enregistrement automatique), et
utilise Ruff ou Black même quand un serveur Python qui met en forme est en cours d’exécution. Sans
formateur trouvé, un enregistrement le signale dans la barre d’état.

## Exécution

<a id="running-scripts"></a>Exécuter, les [configurations d’exécution](/docs/run-debug#run-configurations) Python, le
[lanceur de tests](/docs/test-runner) et le débogueur utilisent tous le même
Python. L’élément de la barre d’état sur un fichier Python indique lequel et pourquoi, par
exemple `Python 3.13.5 (.venv)` ; cliquez dessus, ou utilisez **Python : choisir
l'interpréteur** (`python.selectInterpreter`), pour en choisir un autre pour le projet
(voir [L’interpréteur Python](#the-python-interpreter)). Le premier
de ceux-ci l’emporte :

1. l’**Interpréteur** d’une configuration d’exécution ;
2. l’interpréteur choisi pour le projet ;
3. un environnement actif au démarrage d’Editora (`$VIRTUAL_ENV`, puis
   `$CONDA_PREFIX`) ;
4. un dossier `.venv`, `venv`, `env` ou `.env` contenant un `pyvenv.cfg`, cherché
   depuis le dossier du script jusqu’à la racine du projet ;
5. l’**Interpréteur Python** sur la carte Python de **Paramètres → LSP** ;
6. `python3`, puis `python`, dans votre `PATH`. Sous Windows : le lanceur `py`
   (`py -3`), puis `python`, jamais le raccourci du Microsoft Store.

Un **shebang** qui demande un Python particulier est suivi, comme `./script`
le suivrait. Un shebang qui nomme simplement `python` ou `python3` ne demande pas de Python
particulier : c’est donc celui du projet qui exécute le script, avec les options du shebang :

| Première ligne | Exécute |
| --- | --- |
| `#!/usr/bin/env python3` | le Python du projet |
| `#!/usr/bin/python3 -O` | le Python du projet avec `-O` |
| `#!/usr/bin/env python3.12` | `python3.12` |
| `#!/usr/bin/env -S uv run --script` | `uv run --script script` |

Les shebangs `pypy`, `pipx`, `poetry` et `pdm` sont suivis de la même façon. Quand
l’interpréteur demandé par un shebang n’est pas installé, le Python du projet exécute le
script, et la console et la ligne d’état le signalent. L’**Interpréteur** d’une configuration
l’emporte sur tout shebang.

Le script s’exécute dans **son propre dossier**. Dans un projet, la racine du projet, et son
dossier `src/` s’il y en a un, passent devant `PYTHONPATH` (ce que vous y définissez
reste après eux), si bien que `from mypackage import x` fonctionne dans un fichier situé au fond
du paquet. Sans projet ouvert, `PYTHONPATH` reste tel quel.
La sortie apparaît au fur et à mesure que le programme l’affiche, et non en un seul bloc à la fin
(`PYTHONUNBUFFERED=1`), et en UTF-8 sur toutes les plateformes (`PYTHONIOENCODING`), si bien que
`print("✓")` fonctionne aussi sous Windows. L’**Environnement** d’une configuration peut définir
l’une ou l’autre variable différemment.

Un stub `.pyi` n’a pas de ▶, pas plus que `__init__.py` et `conftest.py`, sauf s’ils
ont une garde `__main__`. Une garde dans une chaîne ou une docstring ne
compte pas. Un fichier de test (`test_*.py`, `*_test.py`) a à la place un ▶ pour chaque test,
et Exécuter sur ce fichier lance ses tests : voir [Lanceur de tests](/docs/test-runner).

## Applications web

Exécuter le fichier et Déboguer le fichier sur le fichier qui démarre une application Django, Flask ou FastAPI
servent l’application, sous le Python qu’utilise [Exécuter](#running) :

| Fichier | Exécute |
| --- | --- |
| un `manage.py` qui mentionne Django | `manage.py runserver` |
| un module qui crée `app = Flask(…)` | `python -m flask --app module:app run --reload` |
| un module qui crée `app = FastAPI(…)` | `python -m uvicorn module:app --reload` |

La variable de l’application peut porter n’importe quel nom, et un module à l’intérieur de paquets (des dossiers
avec un `__init__.py`) est nommé avec son paquet, comme `shop.web:app`, et
servi depuis le dossier au-dessus du paquet de plus haut niveau, pour que ses imports fonctionnent. Une application créée
seulement dans une fonction fabrique, comme `create_app()`, n’est pas reconnue, pas plus
qu’un fichier avec une garde `if __name__ == "__main__":`, qui démarre son
propre serveur : ceux-là s’exécutent comme des scripts. Les arguments définis par **Fichier : Exécuter
avec des arguments…** suivent la commande ; sur `manage.py`, ils remplacent `runserver`, si bien que
`migrate` exécute une migration. Le port par défaut du framework est utilisé, et aucun
navigateur ne s’ouvre. Arrêter termine le serveur et son rechargeur.

Le débogueur suit le rechargeur : le processus rechargé du serveur est débogué
dans une session à part (voir les sous-processus ci-dessous), si bien que les points d’arrêt continuent
de s’arrêter après chaque rechargement dû à une modification du code. Sur un hôte distant, dans WSL ou dans un
conteneur, le serveur est plutôt débogué sans son rechargeur (`--noreload`,
`--no-reload`). Les points d’arrêt dans les templates Django et Jinja sont décrits sous
[Débogage](#debugging).

**Exécuter : Ajouter une configuration d’exécution** (`run.addConfig`) sur un tel fichier propose une configuration nommée d’après
le framework, comme `app.py (Flask)`.

## Tests

Les tests Python s’exécutent avec pytest, ou avec `unittest` quand pytest n’est pas installé,
avec un ▶ sur chaque test, Lancer le test au curseur, et leurs résultats dans Résultats des tests ;
voir [Tests Python](/docs/test-runner#python-tests). Le débogage d’un test est
décrit à la fin de [Débogage](#debugging).

## Débogage

Déboguez un fichier Python avec **Débogage : Démarrer / Continuer** (`debug.start` :
`C-c C-d d` dans le clavier Emacs, F5 dans les claviers VS Code, CUA et Sublime Text,
Shift+F9 (⌃D sur macOS) dans le clavier IntelliJ IDEA), ou avec
**Déboguer le fichier** dans le menu contextuel de l’éditeur, à côté de **Exécuter le fichier**. Le
programme s’exécute comme [Exécuter](#running) l’exécute : sous le même
interpréteur (l’environnement virtuel du projet, celui choisi pour le projet,
ou celui du shebang), dans le dossier propre au script, avec la racine du projet et son
dossier `src/` en tête de `PYTHONPATH`, et avec les arguments définis par
**Fichier : Exécuter avec des arguments…** (`file.runWithArgs`). La première ligne de la console
de débogage affiche la commande exécutée. Quand le programme se termine, la console affiche son
code de sortie.

Un script dont le shebang le confie à un lanceur (`uv run --script`, `pipx run`,
`poetry run python`, `pdm run python`) est débogué sous le Python du projet :
le débogueur a besoin d’un interpréteur, pas d’un lanceur.

Le débogueur lui-même (debugpy) tourne sous le même interpréteur quand cet
interpréteur peut importer debugpy, sinon sous l’**Interpréteur Python** défini sur
la carte Python de Paramètres → LSP.

Un processus que le programme démarre, avec `multiprocessing` ou comme sous-processus
Python, est aussi débogué, dans une session à part à côté de celle du programme (voir
[Plusieurs sessions](/docs/debugging-sessions#several-sessions)). Son onglet porte le nom que lui donne debugpy,
comme *Subprocess 1234*. Ses points d’arrêt s’arrêtent, et la fenêtre Débogage l’affiche
quand il s’arrête. Arrêter le programme arrête ses sous-processus, et l’onglet d’un sous-processus
disparaît une fois celui-ci terminé, sauf si c’est celui qui est affiché. Redémarrer n’est pas disponible dans
la session d’un sous-processus : redémarrez le programme qui l’a lancé. Pour exécuter
les sous-processus sans le débogueur, désactivez **Déboguer les sous-processus Python** sur
la carte Python de **Paramètres → Débogage**. Un programme débogué sur un
[hôte distant](/docs/debugging-adapters#debugging-on-a-remote-host) exécute ses sous-processus sans le
débogueur.

Un point d’arrêt sur une ligne d’un **template Django ou Jinja** s’arrête sur cette ligne.
Le cadre en haut de la pile d’appels est le template, et Variables affiche le contexte
du template, comme l’élément d’une boucle et `forloop`. Editora l’active pour un
projet qui utilise Django (un `manage.py`, ou Django dans ses dépendances) ou
Jinja (Jinja2, Flask ou Quart dans ses dépendances). **Points d’arrêt dans les templates**
sur la carte Python de **Paramètres → Débogage** le règle pour chaque projet :
**Automatique** (par défaut), **Django et Jinja**, ou **Désactivé**. Un projet dans un
dossier distant n’est pas détecté : choisissez-y Django et Jinja.

Un DataFrame ou une Series pandas, ou un tableau numpy, s’ouvre comme un tableau de ses lignes
avec [Afficher en DataFrame ou Afficher en tableau numpy](/docs/debugging-values#dataframes-and-numpy-arrays).

Un test pytest se débogue depuis son fichier de test :

- **Déboguer le test au curseur** (`test.debugAtCaret`) débogue le test au curseur
  (tout le fichier en dehors de tout test).
- Le menu contextuel de l’éditeur sur un test propose **Déboguer ce test** (ou **Déboguer
  cette classe**).
- Dans [Résultats des tests](/docs/test-runner), le menu contextuel d’un test Python
  propose **Déboguer ce test** (une ligne de classe : **Déboguer cette classe**).

Le test s’exécute comme `python -m pytest` avec son identifiant de nœud, depuis la racine du projet (le
dossier du fichier quand il n’y a pas de projet), sous le débogueur. Quand
l’interpréteur n’a pas pytest, un test `unittest.TestCase` s’exécute plutôt sous
`python -m unittest` ; pour tout autre test, la barre d’état nomme
l’interpréteur auquel manque pytest. Une
[configuration d’exécution](/docs/run-debug#run-configurations) Python s’exécute mais ne peut pas être déboguée ; déboguez plutôt son
fichier.

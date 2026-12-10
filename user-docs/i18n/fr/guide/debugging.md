---
title: Débogage
description: "Démarrer le débogage par le Debug Adapter Protocol : la fenêtre Débogage, ses touches et sa console, et toutes les commandes et tous les menus du débogueur."
source: 74f8dddb1091
---

Editora débogue [**Java**](/docs/java#debugging), [**Python**](/docs/python#debugging),
[**JavaScript et TypeScript**](/docs/javascript-typescript#debugging) (Node.js et navigateurs),
[**Groovy**](/docs/groovy#debugging), [**Kotlin**](/docs/kotlin#debugging),
[**Clojure**](/docs/clojure#debugging), [**Scala**](/docs/scala#debugging), [**Go**](/docs/go#debugging),
[**Rust**](/docs/rust#debugging), [**C et C++**](/docs/c-cpp#debugging),
[**C#**](/docs/csharp#debugging), [**Ruby**](/docs/ruby#debugging),
[**PHP**](/docs/php#debugging), [**Bash**](/docs/shell#debugging),
[**Elixir**](/docs/elixir#debugging), [**PowerShell**](/docs/powershell#debugging),
[**Dart et Flutter**](/docs/dart#debugging) et [**Lua**](/docs/lua#debugging) par le Debug Adapter Protocol, avec une fenêtre d’outils Débogage à la IntelliJ (`M-g d` dans Emacs,
Ctrl+Shift+Y dans CUA et Sublime Text, Ctrl+Shift+D dans VS Code, Alt+5 dans
IntelliJ IDEA ; ⌘ pour Ctrl, et ⌘5 dans IntelliJ IDEA, sous macOS). Le débogage
est **activé par défaut**, et le débogueur de chaque langage démarre dès que son adaptateur
est trouvé ([Installer les adaptateurs](/docs/debugging-adapters#installing-adapters)) ; l’interrupteur est **Activer
le débogage (DAP)** dans **Paramètres → Débogage**. Les configurations
`.vscode/launch.json` d’un projet démarrent comme VS Code les démarre
([Configurations launch.json](/docs/debugging-sessions#launchjson-configurations)), et tout autre
débogueur qui parle le protocole peut être ajouté
([Vos propres adaptateurs de débogage](/docs/debugging-adapters#debug-adapters-of-your-own)). Plusieurs programmes
peuvent être débogués à la fois, chacun dans sa propre session
([Plusieurs sessions](/docs/debugging-sessions#several-sessions)), et un [ensemble](/docs/debugging-sessions#compounds) en démarre
plusieurs à la fois. Les scripts des shells autres que Bash, comme zsh ou fish,
ne peuvent pas être débogués ; [Exécuter avec trace](/docs/run-debug#run-with-trace) affiche chaque ligne d’un
script pendant son exécution.

Cette page démarre une session et décrit la fenêtre Débogage et toutes les commandes du
débogueur ; les sessions, les points d’arrêt, les valeurs, les threads et les adaptateurs ont chacun leur
propre page ([Aller plus loin avec le débogage](#more-on-debugging)). La configuration propre à chaque langage,
le débogage des tests et les particularités se trouvent sur sa page, sous **Langages** dans la barre latérale.

## Démarrer le débogage

1. **Posez un point d’arrêt** sur la ligne où le programme doit s’arrêter : cliquez sur la
   bande à gauche des numéros de ligne, ou utilisez **Débogage : Activer/désactiver le point d’arrêt**
   (`debug.toggleBreakpoint`) sur la ligne du curseur. Sa touche est F9 dans les jeux de raccourcis VS
   Code, CUA et Sublime Text, Ctrl+F8 (⌘F8 sous macOS) dans le jeu IntelliJ
   IDEA, et `C-c C-b` dans Emacs. Un point marque la ligne.
2. **Lancez le programme** sous le débogueur avec **Débogage : Démarrer / Continuer**
   (`debug.start`) : F5 dans les jeux VS Code, CUA et Sublime Text, Shift+F9
   (⌃D sous macOS) dans le jeu IntelliJ IDEA, et `C-c C-d d` dans Emacs. Il
   débogue le fichier courant, comme le fait **Déboguer le fichier** dans le menu contextuel de
   l’éditeur. Dans un projet Maven ou Gradle, **Débogage : Déboguer la classe principale…**
   (`debug.mainClass`) choisit plutôt une classe principale.
3. Quand le programme atteint le point d’arrêt, il s’y arrête : la ligne est marquée,
   et la [fenêtre Débogage](#the-debug-window) s’ouvre avec la pile d’appels, les
   variables et la console. Avancez dans le code avec « Passer par-dessus », « Entrer »
   et « Sortir », continuez jusqu’au point d’arrêt suivant avec Démarrer / Continuer, et terminez
   la session avec Arrêter. Les touches se trouvent dans
   [Commandes et menus](#commands-and-menus).

Ce que Démarrer / Continuer exécute pour un fichier, comme un test, le serveur d’une application web ou un
script, est décrit sur la page de chaque langage sous **Langages**. Pour démarrer une session
autrement, depuis une configuration launch.json, une configuration d’exécution enregistrée ou un
programme déjà en cours d’exécution, voir [Démarrer une session](/docs/debugging-sessions).

Quand un fichier ne peut pas être débogué, la barre d’état dit pourquoi et quoi faire : le débogage
Python ou JavaScript est désactivé, debugpy est introuvable pour l’interpréteur
Python, ou vscode-js-debug ou Node.js est introuvable.

## La fenêtre Débogage

![Un programme Java en pause sur un point d’arrêt dans Shelf.java, avec la fenêtre d’outils Débogage en dessous : la pile d’appels, un arbre des variables avec la liste items dépliée, et la console](/screenshots/features/debugging.png "En pause sur un point d’arrêt : pile d’appels, variables et console dans la fenêtre Débogage.")

La fenêtre Débogage a une vue des threads et de la pile d’appels, un arbre des variables chargé à la demande avec
**modification de valeur**, des **espions**, un [champ d’évaluation](/docs/debugging-values#evaluating-expressions) et une
console. Pendant une suspension, des **valeurs
en ligne** apparaissent après chaque ligne et le survol d’une variable affiche sa valeur.
Le survol d’un attribut affiche l’expression entière : le `x` de `p.x` affiche
`p.x`, pas une variable nommée `x`. Le survol s’arrête à un appel ou à un index : il
n’exécute donc jamais de code.

Dans Variables et les espions, le nom, la valeur et le type de chaque ligne sont colorés comme
du code dans le thème actuel de l’éditeur : les chaînes, les nombres, les constantes comme `true`,
`null` et `None`, et les noms de types, y compris chaque élément d’une valeur liste ou
dictionnaire. Un espion qui ne peut pas être évalué affiche à la place le message du débogueur en
italique rouge.

Quand la fenêtre d’outils est assez large, la pile d’appels, les variables et la console sont côte
à côte ; elles s’empilent quand elle est étroite. Une pile d’appels profonde liste d’abord ses 50
premiers cadres, puis davantage à la demande ([La pile d’appels](/docs/debugging-values#the-call-stack)). La
console renvoie les longues lignes à la ligne.
Elle est vidée à chaque lancement et conservée après la fin de la session, et son
menu contextuel propose **Effacer la console**. La touche Rechercher de votre jeu de raccourcis dans la console,
ou **Débogage : Rechercher dans la console** (`debug.findInConsole`) depuis n’importe où, ouvre
par-dessus une barre de recherche qui cherche au fil de la frappe : Enter va à l’occurrence suivante,
Shift+Enter à la précédente, et relancer la commande va aussi à l’occurrence
suivante. Elle conserve les 200 000 derniers caractères ;
quand une sortie plus ancienne a été supprimée, la ligne d’état de la fenêtre Débogage le signale.

Un indicateur d’activité à côté de l’état de la fenêtre Débogage tourne pendant le build d’avant lancement,
le démarrage de la session ou l’exécution du programme, et s’arrête quand le programme est
en pause (à un point d’arrêt, après un pas ou une Pause). Pause ne fonctionne que sur un programme
en cours d’exécution : elle est donc grisée quand le programme est en pause, en démarrage ou en
cours de build. En Java, Pause arrête tous les threads du programme, et Continuer les
reprend tous (voir [Les threads d’un programme Java](/docs/java#threads-in-a-java-program)).
**Redémarrer** est désactivé pour un débogueur attaché à une exécution de test ou de build (son
infobulle dit pourquoi) ; une session démarrée avec *Débogage → Attacher* peut toujours être
redémarrée.

### Sous quel environnement d’exécution une session tourne

À côté de cet état, la fenêtre Débogage nomme l’environnement d’exécution sous lequel le programme débogué
tourne, comme le fait la [fenêtre Exécuter](/docs/run-debug#which-runtime-a-program-runs-under) : le
JDK d’un lancement Java, le Python avec lequel debugpy exécute le script, ou le
Node.js d’un lancement JavaScript. Le nom disparaît à la fin de la session. Une
session démarrée avec *Débogage → Attacher* n’en affiche aucun, car le programme était
déjà en cours d’exécution.

### Touches dans la fenêtre Débogage

Démarrer une session ou s’arrêter à un point d’arrêt ne déplace jamais le focus clavier
dans la fenêtre Débogage : le focus reste dans l’éditeur, avec le curseur sur la
ligne d’arrêt. Un arrêt rouvre la fenêtre Débogage si vous l’aviez fermée.

Quand vous cliquez dans la fenêtre Débogage, de simples touches pilotent la session, comme dans
gdb :

| Touche | Action |
| --- | --- |
| `c` | Démarrer ou continuer |
| `p` | Pause |
| `n` | Passer par-dessus |
| `s` | Entrer |
| `f` | Sortir (finir) |
| `u` | Exécuter jusqu’au curseur |
| `b` | [Pas en arrière](/docs/debugging-values#stepping-backward) |
| Shift+C | [Continuer en arrière](/docs/debugging-values#stepping-backward) |
| Shift+K | Arrêter |
| Shift+R | Redémarrer |

Arrêter et Redémarrer demandent Shift : un `k` ou un `r` tapé par erreur dans une liste n’a donc aucun effet
sur le programme. Les touches ne s’appliquent pas pendant que vous tapez dans le champ d’évaluation ou
le champ de saisie de la console.
Un pas garde le focus dans la fenêtre Débogage : vous pouvez donc avancer encore et encore.
L’infobulle d’un bouton de la barre d’outils affiche à la fois sa touche dans votre jeu de raccourcis et sa touche dans la
fenêtre Débogage, par exemple « Passer par-dessus (F10 · dans cette fenêtre : N) ».

### Entrée du programme dans la console de débogage

Un programme **Java**, **Python**, **JavaScript** ou **Rust** débogué peut lire son
entrée standard depuis la console de débogage : un programme Python qui appelle `input()` attend donc
une ligne tapée là.
Le champ fait l’une de deux choses, et son invite dit laquelle :

- Pendant que le programme **s’exécute**, Enter envoie la ligne au programme (une ligne vide
  compte).
- Pendant qu’il est **en pause**, Enter évalue une expression.

Le champ accepte les touches d’édition de votre jeu de raccourcis, comme les
[champs d’évaluation](/docs/debugging-values#typing-an-expression).

Terminez l’entrée avec `Ctrl+D` dans le champ, le menu contextuel de la console, ou
*Débogage : Terminer l’entrée du programme (EOF)* (`debug.endProgramInput`).

Dans ce mode, Editora démarre lui-même le programme au lieu de laisser ce soin au
débogueur, et l’arrête sur Arrêter, Redémarrer, un nouveau lancement, un lancement échoué ou
la fermeture de la fenêtre. La session se termine quand le programme se termine, après sa dernière
sortie, et la console indique le code de sortie. La sortie d’un programme Python n’est pas
mise en mémoire tampon : une invite s’affiche donc avant que le programme attende. Des lignes écrites sur stdout
et stderr presque au même moment peuvent apparaître dans un ordre ou dans l’autre.

Ce mode est **activé par défaut**. L’interrupteur, **Exécuter le programme débogué dans la console de débogage (entrée du programme)**,
se trouve sur la carte **Programmes débogués** de
**Paramètres → Débogage** (ou utilisez
*Débogage : Activer/désactiver l’entrée du programme dans la console de débogage*,
`debug.toggleProgramConsole`) et prend effet au lancement suivant. Il s’applique
à un programme Java ou Rust lancé, et à un programme Python ou JavaScript
démarré sur cet ordinateur ; un fichier Python ou JavaScript sur un hôte distant, dans WSL ou dans un
conteneur n’est pas concerné, pas plus que les sessions attachées.

**Exécuter plutôt le programme dans un onglet Terminal**, juste en dessous, exécute ce programme
dans un onglet de la fenêtre d’outils [Terminal](/docs/terminal#run-and-debug-programs-in-a-terminal)
plutôt que dans la console de débogage. Utilisez-le pour un programme qui dessine à
l’écran, lit des touches isolées ou demande un mot de passe. Sa sortie et son entrée sont
alors dans cet onglet, intitulé *Débogage : \<file\>*, qui reste ouvert quand le programme
se termine. La première ligne de la console de débogage nomme l’onglet. La fin du programme termine
toujours la session, et Arrêter termine le programme. Il est désactivé par défaut et nécessite
l’interrupteur de la console du programme activé.

Avec l’interrupteur désactivé, le débogueur démarre lui-même un programme Java. Un programme qui
écrit beaucoup voit alors sa sortie arriver dans la console bien après l’avoir écrite ; la
session se termine, et la ligne de sortie s’affiche, une fois que la dernière partie est arrivée. D’ici
là, l’état de la fenêtre Débogage indique *Programme terminé, sa sortie arrive encore*. La
console indique toujours le code de sortie du programme sous Linux et macOS quand le
programme s’exécute sur cette machine. Sous Windows, et sur un hôte distant, dans WSL ou dans un conteneur, elle
affiche « Le programme s’est terminé. » à la place. La sortie d’un programme JavaScript, y compris
`process.stdout.write`, arrive toujours dans la console, mais le programme ne peut pas lire
d’entrée.

### Valeurs et groupes dans la console de débogage

Un objet dans la console de débogage peut être ouvert sur place, comme dans l’arbre
Variables. Une ligne qui commence par ▸ a des champs : cliquez dessus, ou placez le curseur dessus
et appuyez sur Enter, pour les afficher en retrait en dessous. Un champ qui a ses propres champs
s’ouvre de la même façon, et un second clic referme la valeur. Cela fonctionne pour :

- Une expression que vous évaluez dans la console pendant que le programme est en pause, avec
  n’importe quel débogueur. Si le débogueur n’a plus la valeur une fois que le programme
  a avancé (java-debug les oublie), l’ouvrir le signale.
- Un objet qu’un programme JavaScript journalise (`console.log("user", user)`), quand le
  débogueur JavaScript signale l’appel lui-même : dans un navigateur, et quand vous
  vous attachez à Node.js.

Quand le débogueur JavaScript signale un `console.log`, il affiche aussi :

- **Les groupes.** Les lignes de `console.group()` sont en retrait sous son libellé,
  sur lequel vous pouvez cliquer pour replier et déplier le groupe une fois qu’il est terminé.
  Un groupe `console.groupCollapsed()` se replie de lui-même quand il se termine.
- **La source.** Le fichier et la ligne qui ont affiché la ligne, après son texte
  (`app.js:12`). Cliquez dessus pour ouvrir cette ligne.

Un programme Node.js qu’Editora lance affiche sa propre sortie sous forme de texte : les
objets journalisés s’y affichent donc aussi en texte brut. Pour les ouvrir sur place, démarrez le
programme avec `--inspect` et utilisez [Attacher à un processus](/docs/debugging-sessions#attach-to-process).
Les expressions que vous évaluez pendant que le programme est en pause s’ouvrent sur place dans les deux cas.

## Commandes et menus

Chaque action du débogueur est une commande : elle est donc dans la palette et peut recevoir une
touche dans Paramètres → Raccourcis clavier.

Quand un fichier ne peut pas être débogué parce que son débogueur n’est pas installé, et
qu’Editora peut l’installer, le fichier affiche un bandeau avec un bouton **Installer**.
**Débogage : Afficher le journal de l’adaptateur de débogage** (`debug.showAdapterLog`) ouvre ce que le
débogueur de la dernière session a écrit sur sa sortie d’erreur ; quand une session se termine
parce que son débogueur s’est arrêté, le message nomme le débogueur et ajoute ses dernières
lignes.

Le menu **Exécuter** grise ce que la fenêtre ne peut pas utiliser, et dit pourquoi quand vous pointez
sur la ligne :

- Une ligne réservée à certains langages les nomme : **Déboguer la classe principale (Java)…**,
  **S’attacher à un Delve distant (Go)…**, **Écouter Xdebug (PHP)**, **Déboguer dans le
  navigateur (JavaScript)…**, **Activer/désactiver un point d’arrêt de méthode (Java)**. Elle est grisée
  quand un fichier d’un autre langage, ou une session d’un autre débogueur, est au
  premier plan. Sans fichier débogable ni session, les lignes de lancement restent actives.
- Les lignes des points d’arrêt sont grisées dans un fichier où le débogueur ne peut pas s’arrêter.
- Pendant qu’une session tourne, les lignes que son débogueur ne propose pas sont grisées : Entrer
  de façon ciblée, les pas par instruction, Redémarrer le cadre, Désassemblage, Mémoire, Sources
  chargées, Modules et les logpoints, selon le débogueur.

| Action | Commande | Touche Emacs | Autres jeux de raccourcis |
| --- | --- | --- | --- |
| Démarrer / continuer | `debug.start` | `C-c C-d d` | CUA, Sublime Text, VS Code : F5 ; IntelliJ : Shift+F9 |
| Continuer | `debug.continue` | `C-c C-d c` | IntelliJ : F9 |
| Pause | `debug.pause` | `C-c C-d p` | CUA, VS Code : F6 |
| Arrêter | `debug.stop` | `C-c C-d k` | CUA, Sublime Text, VS Code : Shift+F5 ; IntelliJ : Ctrl+F2 |
| Arrêter toutes les sessions ([Plusieurs sessions](/docs/debugging-sessions#several-sessions)) | `debug.stopAll` | (palette) | — |
| Redémarrer | `debug.restart` | `C-c C-d r` | CUA, Sublime Text, VS Code : Ctrl+Shift+F5 ; IntelliJ : Ctrl+F5 |
| Passer par-dessus | `debug.stepOver` | `C-c C-d n` | CUA, Sublime Text, VS Code : F10 ; IntelliJ : F8 |
| Entrer | `debug.stepInto` | `C-c C-d i` | VS Code : F11 ; CUA, Sublime Text : F11 en pause (plein écran sinon) ; IntelliJ : F7 |
| Sortir | `debug.stepOut` | `C-c C-d o` | CUA, Sublime Text, VS Code : Shift+F11 ; IntelliJ : Shift+F8 |
| Passer une instruction machine ou y entrer ([Désassemblage](/docs/debugging-threads#disassembly-and-memory)) | `debug.stepOverInstruction`, `debug.stepIntoInstruction` | (palette) | — |
| Exécuter jusqu’au curseur | `debug.runToCursor` | `C-c C-d u` | IntelliJ : Alt+F9 |
| Exécuter jusqu’au curseur en passant tous les points d’arrêt | `debug.forceRunToCursor` | `C-c C-d S-u` | IntelliJ : Ctrl+Alt+F9 |
| Aller à la ligne | `debug.jumpToLine` | `C-c C-d j` | — |
| Faire passer « Entrer » par-dessus le code d’un cadre ([Ne pas entrer](/docs/debugging-values#dont-step-into)) | `debug.dontStepIntoFrame` | (palette) | — |
| [Pas en arrière ou continuer en arrière](/docs/debugging-values#stepping-backward) | `debug.stepBack`, `debug.reverseContinue` | (palette) | — |
| Faire enregistrer le programme par GDB ([Enregistrer l’exécution](/docs/debugging-values#stepping-backward)) | `debug.toggleRecording` | (palette) | — |
| Activer/désactiver un point d’arrêt | `debug.toggleBreakpoint` | `C-c C-b` | CUA, Sublime Text, VS Code : F9 ; IntelliJ : Ctrl+F8 |
| Activer/désactiver un point d’arrêt temporaire | `debug.toggleTemporaryBreakpoint` | `C-c C-d 1` | IntelliJ : Ctrl+Alt+Shift+F8 |
| Activer/désactiver un [point d’arrêt d’enregistrement](/docs/debugging-breakpoints#recording-breakpoints) | `debug.toggleRecordingBreakpoint` | (palette) | — |
| Activer/désactiver un point d’arrêt de méthode (Java) | `debug.toggleMethodBreakpoint` | `C-c C-d S-m` | — |
| Activer/désactiver un point de surveillance de champ (Java) | `debug.toggleFieldWatchpoint` | `C-c C-d S-w` | — |
| Activer/désactiver un [point d’arrêt dans la lambda](/docs/debugging-breakpoints#lambda-breakpoints) (Java, JavaScript, TypeScript) | `debug.toggleLambdaBreakpoint` | `C-c C-d S-l` | CUA, Sublime Text, VS Code : Shift+F9 |
| Activer/désactiver un [point d’arrêt en ligne](/docs/debugging-breakpoints#inline-breakpoints) (JavaScript, TypeScript, Java) | `debug.toggleInlineBreakpoint` | (palette) | — |
| Modifier un point d’arrêt | `debug.editBreakpoint` | `C-c C-d e` | — |
| Ajouter un [logpoint](/docs/debugging-breakpoints#logpoints) | `debug.addLogpoint` | `C-c C-d g` | — |
| Ajouter un [point d’arrêt déclenché](/docs/debugging-breakpoints#triggered-breakpoints) qui en attend un autre | `debug.addTriggeredBreakpoint` | (palette) | — |
| Placer le point d’arrêt de la ligne du curseur dans un [groupe](/docs/debugging-breakpoints#breakpoint-groups) | `debug.moveBreakpointToGroup` | (palette) | — |
| Activer ou désactiver les points d’arrêt d’un groupe | `debug.toggleBreakpointGroup` | (palette) | — |
| [Exporter ou importer des points d’arrêt](/docs/debugging-breakpoints#exporting-and-importing-breakpoints) | `debug.exportBreakpoints`, `debug.importBreakpoints` | (palette) | — |
| Choisir les points d’arrêt sur exceptions | `debug.toggleExceptionBreakpoints` | (palette) | — |
| Donner à un filtre d’exceptions une [condition que le débogueur vérifie](/docs/debugging-breakpoints#exception-filter-conditions) | `debug.exceptionFilterCondition` | (palette) | — |
| S’arrêter sur une exception [d’un type que vous nommez](/docs/debugging-breakpoints#exception-breakpoints-by-type) | `debug.addExceptionBreakpoint` | (palette) | — |
| Afficher de nouveau la [carte d’exception](/docs/debugging-breakpoints#exception-card) | `debug.showException` | (palette) | — |
| Déboguer le fichier courant seul, comme le fait **Déboguer le fichier** | `debug.debugFile` | (palette) | — |
| Déboguer une classe principale du projet | `debug.mainClass` | (palette) | — |
| Déboguer la classe principale sur laquelle se trouve le curseur | `debug.mainClassAtCaret` | (palette) | — |
| Déboguer une configuration d’exécution enregistrée | `debug.config` | (palette) | — |
| Démarrer une [configuration launch.json](/docs/debugging-sessions#launchjson-configurations) | `debug.startConfiguration` | (palette) | — |
| Démarrer un [ensemble](/docs/debugging-sessions#compounds) | `debug.startCompound` | (palette) | — |
| Créer ou modifier les ensembles du projet | `debug.editCompounds` | (palette) | — |
| Ouvrir [`debug-adapters.json`](/docs/debugging-adapters#debug-adapters-of-your-own) | `debug.editCustomAdapters` | (palette) | — |
| Déboguer via l’outil de build | `debug.viaBuild` | (palette) | — |
| S’attacher à une JVM ou à un Node.js en cours d’exécution | `debug.attach` | `C-c C-d a` | — |
| S’attacher à un programme sur cette machine ([Attacher à un processus](/docs/debugging-sessions#attach-to-process)) | `debug.attachToProcess` | (palette) | — |
| S’attacher à un programme sous gdbserver ailleurs ([S’attacher à un programme distant](/docs/debugging-sessions#attach-to-a-remote-program)) | `debug.attachRemote` | (palette) | — |
| S’attacher à un programme Go sous un Delve sans interface ([S’attacher à un Delve distant](/docs/debugging-sessions#attach-to-a-remote-go-program)) | `debug.attachRemoteGo` | (palette) | — |
| Se rattacher à la dernière adresse | `debug.reattach` | `C-c C-d S-a` | — |
| Ouvrir un [core dump](/docs/debugging-sessions#opening-a-core-dump) | `debug.openCoreDump` | (palette) | — |
| [Écouter Xdebug](/docs/php#debugging) | `debug.listenXdebug` | (palette) | — |
| Ouvrir la [fenêtre Évaluer](/docs/debugging-values#the-evaluate-window) | `debug.evaluate` | `C-c C-d x` | IntelliJ : Alt+F8 |
| Aller au [champ d’évaluation](/docs/debugging-values#the-evaluate-field-in-variables) dans Variables | `debug.focusEvaluate` | (palette) | — |
| Épingler une valeur à la ligne du curseur ([valeurs épinglées](/docs/debugging-values#pinned-values)) | `debug.pinValue` | (palette) | — |
| Désépingler les valeurs de la ligne du curseur | `debug.unpinLine` | (palette) | — |
| Afficher les nombres en hexadécimal | `debug.toggleHex` | (palette) | — |
| Afficher un nombre dans une autre base ([Afficher la valeur en](/docs/debugging-values#show-value-as)) | `debug.showSelectedAsHex`, `debug.showSelectedAsDecimal`, `debug.showSelectedAsBinary`, `debug.showSelectedAsOctal`, `debug.showSelectedAsCharacter`, `debug.showSelectedAsDefault` | (palette) | — |
| Afficher les valeurs sans vos [rendus de types](/docs/debugging-values#type-renderers) | `debug.muteRenderers` | (palette) | — |
| Afficher tous les threads ([Vue des threads](/docs/debugging-threads#threads-view)) | `debug.threads` | (palette) | — |
| Masquer ou lister les goroutines du runtime Go, ou les filtrer ([Goroutines](/docs/go#goroutines)) | `debug.toggleRuntimeGoroutines`, `debug.filterGoroutines` | (palette) | — |
| Faire un [vidage des threads](/docs/debugging-threads#thread-dump) | `debug.threadDump` | (palette) | — |
| Dessiner la pile de chaque thread en un seul arbre ([Piles parallèles](/docs/debugging-threads#parallel-stacks)) | `debug.parallelStacks` | (palette) | — |
| Revenir en arrière ou avancer parmi les arrêts précédents ([Historique de débogage](/docs/debugging-threads#debug-history)) | `debug.historyBack`, `debug.historyForward` | (palette) | — |
| Lister les arrêts de la session | `debug.showHistory` | (palette) | — |
| Afficher la [vue Désassemblage ou Mémoire](/docs/debugging-threads#disassembly-and-memory) | `debug.showDisassembly`, `debug.showMemory` | (palette) | — |
| Lister les [sources ou modules chargés](/docs/debugging-threads#loaded-sources-and-modules) du programme | `debug.loadedSources`, `debug.modules` | (palette) | — |
| Activer ou désactiver le débogueur de n’importe quel langage, sauf ceux de Java et de Firefox | `debug.toggleAdapter` | (palette) | — |
| Définir le chemin d’un adaptateur | `debug.setAdapterPath` | (palette) | — |
| Modifier un paramètre de **Paramètres → Débogage** | `debug.changeSetting` | (palette) | — |

La colonne **Touche Emacs** donne le jeu de raccourcis Emacs par défaut ; **Autres jeux de raccourcis** donne
les combinaisons que lient les jeux CUA, Sublime Text, VS Code et IntelliJ IDEA (— quand
aucun ne le fait). Sous macOS, ils utilisent le plus souvent ⌘ pour Ctrl ; la
[référence des raccourcis](/keybindings) liste tous les jeux, et
[Les touches du débogueur](/docs/keymaps#debugger-keys) les compare.

Les commandes de pas sont aussi des
boutons de la fenêtre Débogage, et la plupart des actions du débogueur sont dans le menu **Exécuter**.
Son premier niveau contient Démarrer / Continuer, Déboguer la classe principale, Attacher, Arrêter le débogage, Tout arrêter
et Redémarrer le débogage. Le reste se trouve dans quatre sous-menus :

- **Lancer et attacher** : Exécuter et Déboguer la configuration sélectionnée (`run.selectedConfig`, `debug.selectedConfig`), Démarrer
  une configuration, Démarrer un ensemble, Modifier les ensembles, Attacher à un processus, S’attacher à un
  programme distant, S’attacher à un Delve distant, Rattacher, Ouvrir un core dump, Écouter
  Xdebug, Déboguer dans le navigateur et Attacher au navigateur.
- **Pas à pas** : Pause, les pas par ligne ou par instruction, Entrer de façon ciblée
  ([Java](/docs/java#stepping-through-java-code)), Exécuter jusqu’au curseur, Forcer l’exécution jusqu’au
  curseur, Redémarrer le cadre, Ne pas entrer ici, ainsi que Enregistrer l’exécution, Pas en arrière
  et Continuer en arrière.
- **Points d’arrêt** : Activer/désactiver le point d’arrêt et les autres sortes de points d’arrêt (avec
  les logpoints et les points d’arrêt déclenchés), Modifier le point d’arrêt, la liste des points d’arrêt,
  les groupes, l’export et l’import, Rendre les points d’arrêt muets, les points d’arrêt sur exceptions et
  Ajouter un point d’arrêt d’exception.
- **Débogueur** : Appliquer les modifications du code, l’évaluation, les espions, les valeurs épinglées,
  les valeurs hexadécimales, Désactiver les rendus de types, Afficher l’exception, Historique de débogage, la
  vue des threads, Vidage des threads, Piles parallèles, les vues Sources chargées, Modules,
  Désassemblage et Mémoire, et Modifier les adaptateurs de débogage.

## Aller plus loin avec le débogage

Le reste du débogueur a ses propres pages :

- [Sessions de débogage et attachement](/docs/debugging-sessions) : plusieurs sessions à la fois, configurations launch.json, ensembles, attachement à un programme en cours d’exécution ou distant, et ouverture d’un core dump.
- [Points d’arrêt](/docs/debugging-breakpoints) : points d’arrêt de ligne, conditionnels, logpoints, temporaires, déclenchés, dans la lambda, en ligne, de méthode, de champ et d’exception, et leur gestion, leur regroupement et leur partage.
- [Pas à pas et inspection des valeurs](/docs/debugging-values) : le pas à pas, l’exécution jusqu’au curseur et le pas en arrière ; l’arbre Variables, les espions, l’évaluation d’expressions et les façons d’afficher une valeur.
- [Threads, historique et mémoire](/docs/debugging-threads) : l’historique de débogage, la vue des threads, les vidages de threads, les piles parallèles, le désassemblage et la mémoire, les sources chargées et le code sans fichier.
- [Adaptateurs de débogage et débogage distant](/docs/debugging-adapters) : installer l’adaptateur de débogage de chaque langage, ajouter votre propre débogueur, et déboguer sur un hôte distant, dans un conteneur ou dans WSL.

## Pages liées

Pour envoyer des requêtes HTTP depuis des fichiers `.http`, voir le
[Client HTTP](/docs/http-client). Pour les tâches Maven, Gradle, npm, Cargo, Go, sbt,
Mill, Scala CLI, Clojure CLI, Leiningen et Babashka, voir
[Outils de build](/docs/build-tools). Le premier build dans un dossier, avec ou sans
wrapper, vous demande d’abord d’[approuver le dossier](/docs/trusted-folders),
car le build exécute du code fourni par le dépôt ; seuls les builds Go ne
font pas l’objet de cette demande, puisque `go build` n’exécute jamais le code d’un module.

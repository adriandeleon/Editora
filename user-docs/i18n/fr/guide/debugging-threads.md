---
title: Threads, historique et mémoire
description: "L’historique de débogage, la vue des threads, les vidages des threads, les piles parallèles, le désassemblage et la mémoire, les sources chargées et le code sans fichier."
source: 575ac7a824dc
---

Fait partie de [Débogage](/docs/debugging), qui démarre une session, décrit la fenêtre Débogage et liste toutes les commandes du débogueur.

Ces vues montrent une session sous d’autres angles : ses arrêts précédents, tous les threads
à la fois, et le code et la mémoire sous le source.

## Historique de débogage

La fenêtre Débogage conserve chaque arrêt d’une session tel qu’il a été affiché : la pile d’appels,
les valeurs que vous avez regardées dans Variables, vos espions, les valeurs en ligne et les
valeurs épinglées. Une fois que le programme a continué, vous pouvez revenir à un arrêt précédent
et les relire. Editora conserve les arrêts lui-même et ne demande rien au débogueur,
donc cela fonctionne avec le débogueur de chaque langage.

- **Précédent** et **Suivant**, les boutons ‹ et › de la barre d’outils de la fenêtre Débogage
  (ou **Débogage : Précédent (historique)** et **Débogage : Suivant (historique)**), vont à l’arrêt d’avant ou d’après
  celui affiché.
- **Débogage : Afficher l’historique…** (`debug.showHistory`) liste les arrêts, chacun avec
  son numéro, son heure, la raison de l’arrêt et son emplacement. Choisissez-en un pour y revenir.

![La liste Historique de débogage : Arrêt 7, point d’arrêt, main.checkout — shelf.go:46, puis les arrêts 6 à 1, chacun un point d’arrêt dans main.checkout à shelf.go:42, avec l’heure de chaque arrêt](/screenshots/docs/debug-history-list.png "Débogage : Afficher l’historique… liste les arrêts de la session, du plus récent au plus ancien.")

Un arrêt précédent s’affiche en lecture seule. Un bandeau au-dessus de la fenêtre Débogage indique de quel
arrêt il s’agit, quand et où il s’est produit, et que les valeurs sont celles d’alors ;
son bouton **Revenir à l’arrêt en cours** revient au programme tel qu’il est maintenant.
La pile d’appels et les valeurs de l’arrêt remplissent la fenêtre Débogage, les valeurs qui ont changé
depuis l’arrêt précédent sont [mises en évidence](/docs/debugging-values#inspecting-values) comme d’habitude, et
l’éditeur marque en gris la ligne de l’arrêt, avec ses valeurs en ligne et épinglées. Survoler
un nom n’y évalue rien. Avancer depuis le dernier arrêt, un pas, Continuer ou
un nouvel arrêt reviennent aussi à l’arrêt en cours.

![shelf.go pendant une session de débogage Go, affiché à l’arrêt 4 sur 7 : la ligne 42, total += subtotal, est marquée en gris avec ses valeurs en ligne, total: 19.919 et subtotal: 4.8 ; la fenêtre Débogage en dessous a le bandeau Arrêt 4 à 22:33:59, point d’arrêt : main.checkout (shelf.go:42). Valeurs d’alors ; le programme a continué, avec un lien Revenir à l’arrêt en cours, la pile d’appels à main.checkout, Variables avec les valeurs qui ont changé depuis l’arrêt 3 mises en évidence, et la console listant Recorded stop 1 à Recorded stop 6](/screenshots/docs/debug-history.png "Un arrêt précédent, relu depuis l’historique de débogage : un point d’arrêt d’enregistrement a conservé six arrêts pendant que le programme continuait.")

Seules les valeurs lues pendant que l’arrêt était en cours sont conservées. Une ligne que personne
n’a dépliée à cet arrêt affiche *(non ouvert à cet arrêt)*, car ses enfants
n’ont jamais été demandés et le programme est allé plus loin.

**Afficher l’historique de la valeur**, dans le menu contextuel d’une ligne de Variables ou d’Espions
(`debug.selectedValueHistory`), liste la valeur de cette ligne à chaque arrêt conservé du même cadre et marque celles
qui ont changé. Choisissez-en une pour revenir à cet arrêt. À un arrêt précédent, le menu
propose aussi Copier la valeur et Copier le nom, puisque rien n’y peut être modifié.

Les arrêts sont conservés en mémoire seulement, jamais sur disque. Une session en conserve 200 par
défaut et oublie les plus anciens au-delà ; **Arrêts conservés** sous **Paramètres →
Débogage → Historique** le règle sur Désactivé, 50, 200, 1 000 ou 5 000. Une nouvelle session
démarre avec un historique vide, mais une fois le programme terminé, vous pouvez encore lire les
arrêts de la dernière session jusqu’à ce que vous démarriez la suivante.
Les [points d’arrêt d’enregistrement](/docs/debugging-breakpoints#recording-breakpoints) ajoutent des arrêts à l’historique
sans arrêter le programme.

## Vue des threads

La pile d’appels montre un thread à la fois, celui choisi dans la liste déroulante des threads
au-dessus d’elle (**Débogage : Choisir le thread…**, `debug.chooseThread`, l’ouvre
au clavier). Le commutateur **Threads** à côté de cette liste déroulante
(`debug.toggleThreadsView`) remplace les cadres et la liste déroulante par tous les
threads du programme. **Débogage : Threads**
(`debug.threads`, aussi dans **Exécuter ▸ Débogueur**) ouvre la fenêtre Débogage sur cette vue.
Désactivez le commutateur pour revoir les cadres.

Chaque ligne nomme un thread et son état : **En cours d’exécution**, ou suspendu et pourquoi :

- **Suspendu à un point d’arrêt**
- **Suspendu après un pas**
- **Suspendu sur une exception**
- **En pause**
- **Suspendu au démarrage**
- **Suspendu à l’entrée dans une méthode**
- **Suspendu sur un accès à un champ**

Le thread affiché, dont la fenêtre Débogage montre les cadres et les variables, est en
gras et marqué ▶. Les threads de maintenance de la JVM elle-même sont omis, sauf si l’un
d’eux est suspendu.

Faites un clic droit sur un thread pour agir sur lui seul :

- **Suspendre le thread** (`debug.pauseSelectedThread`), sur un thread en cours d’exécution, suspend ce thread seul ; les autres
  continuent de s’exécuter. Son arrêt s’affiche, comme tout arrêt.
- **Reprendre le thread** (`debug.resumeSelectedThread`), sur un thread suspendu, reprend ce thread seul ; les
  autres restent suspendus. Si c’était le thread affiché, le thread suspendu suivant
  s’affiche.
- **Afficher la pile** (`debug.showSelectedThreadFrames`), sur un thread suspendu, désactive le commutateur et affiche la
  pile d’appels et les variables de ce thread. Enter ou un double-clic sur la ligne fait la
  même chose.
- **Terminer le thread** (`debug.terminateSelectedThread`) met fin à ce thread seul, après une question qui le nomme,
  car on ne peut pas l’annuler ; le programme continue sans lui. Il n’est présent qu’avec un débogueur capable de terminer un seul
  thread, comme CodeLLDB, netcoredbg ou le débogueur JavaScript pour un worker. GDB ne le peut pas.

La liste suit chaque arrêt et chaque Continuer, et les threads qui démarrent ou se terminent pendant que
le programme s’exécute la mettent à jour.

Avec Python (debugpy), Suspendre le thread et Reprendre le thread suspendent ou reprennent tout le
programme, pas un seul thread.

## Vidage des threads

**Débogage : Vidage des threads** (`debug.threadDump`, aussi dans **Exécuter ▸ Débogueur** et les
menus contextuels de la [vue des threads](#threads-view) et de la pile d’appels)
affiche chaque thread du programme avec sa pile d’appels, dans une fenêtre à part,
comme le fait Get Thread Dump d’IntelliJ IDEA. Les threads sont listés à gauche
avec leur état, le thread affiché en premier ; la pile d’appels de celui sélectionné est
à droite.

Cela fonctionne aussi sur un programme en cours d’exécution : Editora le suspend un instant, prend le
vidage et le laisse continuer, sans déplacer l’éditeur là où il en était. C’est la
façon de voir ce que fait un programme bloqué. Sur un programme en pause, le vidage porte
sur l’arrêt.

- **Regrouper les piles identiques**, activé par défaut, met les threads dont les piles sont
  identiques sur une seule ligne, comme *worker-0 et 19 autres*, pour que vingt workers d’un pool
  qui attendent au même endroit se lisent comme un seul.
- Le champ **Filtrer les threads et les frames** trouve un thread par son nom ou par le texte
  d’un cadre.
- Enter ou un double-clic sur un cadre ouvre son code à sa ligne, même après que le
  programme a continué : le vidage est un instantané.
- **Copier** (`debug.copyDump`) place le vidage dans le presse-papiers sous forme de texte, mis
  en forme comme `jstack` en affiche un ; **Ouvrir en texte** (`debug.openDumpAsText`) l’ouvre
  dans un onglet en lecture seule ; **Refaire** en prend un nouveau.

Un thread qui s’exécutait au moment du vidage n’a pas de pile d’appels, et la
fenêtre le dit et suggère Pause, puis Refaire. Cela arrive en Java quand
un point d’arrêt n’arrête que son propre thread (voir
[Les threads d’un programme Java](/docs/java#threads-in-a-java-program)). Le vidage des threads fonctionne
avec Java, Python, Go et tout autre débogueur qui liste les threads ; les
goroutines de Go sont listées comme des threads.

## Piles parallèles

**Débogage : Piles parallèles** (`debug.parallelStacks`, à côté du vidage des threads dans
**Exécuter ▸ Débogueur** et les menus de la vue des threads et de la pile d’appels) dessine la pile d’appels
de chaque thread sous forme d’un seul arbre, comme le fait la fenêtre Parallel Stacks de Visual Studio.
Les appels les plus externes sont en bas. Les threads passés par les mêmes
appels partagent une boîte, qui indique combien de threads elle contient, et l’arbre se ramifie
là où ils ont pris des chemins différents : vingt workers qui attendent au même endroit forment une
boîte de vingt threads. Un cadre dont les threads sont sur des lignes différentes de la même
fonction indique *plusieurs lignes*.

Le thread affiché est mis en évidence sur toute la hauteur, à travers chaque boîte qu’il traverse
et jusqu’à son propre cadre du sommet. Un clic sur un cadre, ou Enter dessus, ouvre sa ligne.
**Copier** (`debug.copyDump` aussi) place l’arbre dans le presse-papiers sous forme de texte
indenté, et **Refaire** le redessine. Comme pour le vidage des threads, un programme en cours d’exécution est suspendu un instant
puis continue, et les threads qui s’exécutaient lors d’un arrêt, sans pile à dessiner,
sont comptés dans une note. Vérifié avec Python, Java et Go.

## Désassemblage et mémoire

Pour C, C++, Rust et Go, la troisième zone de la fenêtre Débogage affiche le code machine
et la mémoire du programme en plus de sa console, comme VS Code, Visual
Studio et IntelliJ. Trois boutons dans l’en-tête de la zone basculent entre
**Console** (`debug.showConsoleArea`), **Désassemblage** et **Mémoire**. **Débogage : Afficher le désassemblage**
(`debug.showDisassembly`) et **Débogage : Afficher la mémoire** (`debug.showMemory`), aussi
dans **Exécuter ▸ Débogueur**, ouvrent la fenêtre Débogage sur elles. Les deux vues ont besoin d’un
débogueur qui les propose : CodeLLDB, qui débogue Rust, C et C++, GDB, qui
débogue C et C++, et Delve, qui débogue Go, le font. Avec un autre débogueur, la vue indique qu’elle ne le peut pas.

**Désassemblage** affiche les instructions machine autour du cadre sélectionné,
environ 120, avec leurs adresses. L’instruction où se trouve le cadre est
marquée et sélectionnée, et chaque suite d’instructions est étiquetée avec la ligne
du source dont elle provient. Double-cliquez sur une instruction pour ouvrir sa ligne du source. La
liste est remplie de nouveau à chaque arrêt et quand vous choisissez un autre cadre dans la pile
d’appels.

![shelf.go en pause à la ligne 39 dans un programme Go, avec la vue Désassemblage de la fenêtre Débogage ouverte à côté de Variables : des instructions machine comme CALL main.discountFor(SB) et MOVSD_XMM X0, 0x58(SP) avec leurs adresses, des suites étiquetées shelf.go:37, shelf.go:38 et shelf.go:39, et l’instruction où se trouve le cadre mise en évidence](/screenshots/docs/debug-disassembly.png "La vue Désassemblage : les instructions autour de la ligne arrêtée, chaque suite étiquetée avec sa ligne du source.")

Tant que la liste Désassemblage a le clavier, **Passer par-dessus** et **Entrer**
avancent d’une instruction à la fois au lieu d’une ligne, comme dans la vue
Disassembly de VS Code. **Débogage : Passer par-dessus l’instruction**
(`debug.stepOverInstruction`) et **Débogage : Entrer dans l’instruction**
(`debug.stepIntoInstruction`), dans **Exécuter ▸ Pas à pas**, le font depuis n’importe où ; Entrer
dans l’instruction suit un appel jusque dans la fonction appelée. Avec un débogueur qui
n’avance que par ligne, elles le signalent dans la barre d’état.

**Mémoire** affiche la mémoire du programme en lignes de 16 octets : l’adresse, les
octets en hexadécimal, et les mêmes octets sous forme de texte. Elle lit 256 octets à la fois ;
les boutons ◀ et ▶ (`debug.memoryPreviousPage`, `debug.memoryNextPage`) affichent
les 256 octets d’avant ou d’après. Saisissez une adresse
(`0x…`) ou une expression, comme le nom d’une variable, dans son champ et appuyez sur
Enter : une expression affiche la mémoire où se trouve sa valeur. **Afficher la mémoire**
(`debug.viewSelectedMemory`), dans le menu contextuel d’une variable dans Variables,
ouvre la vue sur cette variable.
Une mémoire illisible, ou une expression sans adresse, est signalée dans la
vue.

Pour modifier la mémoire pendant que le programme est en pause, double-cliquez sur une ligne de la
vue Mémoire, appuyez sur F2 ou choisissez **Modifier des octets de la mémoire** dans son menu contextuel, et
saisissez les nouveaux octets, en hexadécimal ou en "texte entre guillemets". Seuls les octets que vous
avez modifiés sont écrits, et la vue Mémoire et Variables affichent les nouvelles valeurs.
Cela fonctionne avec CodeLLDB, GDB et Delve.

Quand le débogueur signale que la mémoire a changé, par exemple après que vous avez modifié la valeur
d’une variable, la vue Mémoire relit sa page si le changement tombe
dessus.

### Points d’arrêt de données sur une adresse

**Débogage : Ajouter un point d’arrêt de données à une adresse…** (`debug.addDataBreakpointAtAddress`),
aussi dans le menu contextuel d’une ligne de la vue Mémoire, arrête le programme quand des octets à
une adresse sont écrits, comme New Data Breakpoint de Visual Studio. Il demande
l’adresse (à partir du premier octet de la ligne sélectionnée, ou saisie sous la forme `0x…`) et combien
d’octets surveiller, 4 au départ. La liste Points d’arrêt affiche chacun : Enter ouvre la
vue Mémoire dessus, et Alt+D le supprime. Une adresse appartient à une exécution du
programme et change d’une exécution à l’autre, donc ces points durent le temps de la session de débogage et ne sont
pas enregistrés. Ils ont besoin d’un débogueur qui surveille la mémoire par adresse (le
`supportsDataBreakpointBytes` de DAP), comme CodeLLDB ; l’adaptateur de débogage de GDB ne
propose pas de points d’arrêt de données, donc la commande le signale dans ce cas.

### Points d’arrêt d’instruction

Dans la vue Désassemblage, cliquez dans la marge avant l’adresse d’une instruction,
appuyez sur F9 ou utilisez le menu contextuel de la ligne pour placer un point d’arrêt sur cette seule
instruction machine. Le programme s’y arrête, et la vue Désassemblage s’ouvre
dessus. **Modifier le point d’arrêt…** sur la ligne lui donne une condition et un nombre de passages,
comme pour un point d’arrêt de ligne. La liste Points d’arrêt affiche aussi les points d’arrêt
d’instruction de la session : Enter ouvre la vue Désassemblage sur l’un d’eux, et
Alt+D le supprime. Une adresse appartient à une exécution du programme, donc les points d’arrêt
d’instruction durent le temps de la session de débogage. Ils fonctionnent avec CodeLLDB, GDB et Delve.

## Sources chargées et modules

Pendant qu’une session tourne, deux listes montrent ce que le programme a chargé. Les deux sont dans
**Exécuter ▸ Débogueur** et dans la palette, où elles sont grisées quand aucune session ne
tourne.

**Débogage : Sources chargées…** (`debug.loadedSources`), comme Loaded Scripts de
VS Code, liste les scripts et les fichiers source que le programme a chargés : les fichiers de votre
projet d’abord, puis les autres fichiers, puis le code que le débogueur n’a qu’en
mémoire, comme les modules propres à Node.js (`<node_internals>/…`) et le code exécuté
via `eval`. Tapez pour la filtrer. Enter sur un fichier l’ouvre dans son onglet, où
les points d’arrêt fonctionnent comme partout. Enter sur du code en mémoire l’ouvre en lecture seule, avec
le texte que donne le débogueur, comme le décrit [Code sans fichier](#code-without-a-file).

![La liste Débogage : Sources chargées… sur une session JavaScript en pause : shelf.js marqué dossier du projet en premier, puis \<node_internals\>/_http_agent, _http_client, async_hooks, buffer et d’autres, chacun marqué lecture seule, depuis le débogueur · ignoré par skipFiles](/screenshots/docs/debug-loaded-sources.png "Les sources chargées dans une session Node.js : le fichier du projet d’abord, puis les modules propres à Node.js.")

**Débogage : Modules…** (`debug.modules`), comme la fenêtre Modules de Visual Studio,
liste les bibliothèques, assemblies ou modules que le programme a chargés, votre code
d’abord. Chaque ligne affiche ce qu’en dit le débogueur : si ses symboles sont
chargés, sa version, s’il s’agit de votre code ou de code optimisé, sa plage d’adresses,
et son chemin. Enter ou Alt+C copie le chemin du module.

![La liste Débogage : Modules… sur une session C# en pause dans Checkout.cs : Shelf.dll en premier avec Symbols loaded. et son chemin dans le dossier bin/Debug/net10.0 du projet, puis System.Collections.dll, System.Console.dll, System.Linq.dll, System.Private.CoreLib.dll, System.Runtime.dll et System.Runtime.InteropServices.dll, chacun avec Symbols not found. et son chemin dans le runtime partagé .NET](/screenshots/docs/debug-modules.png "Les modules dans une session C# : l’assembly du programme d’abord, avec ses symboles chargés, puis les assemblies .NET qu’il utilise.")

Quelle liste remplit chaque débogueur :

| Débogueur | Sources chargées | Modules |
| --- | --- | --- |
| JavaScript et TypeScript (vscode-js-debug) | oui | non |
| Rust, C et C++ (CodeLLDB) | non | oui, avec l’état des symboles |
| C# (netcoredbg) | non | oui |
| Python (debugpy) | non | les modules dont le code s’est exécuté sous le débogueur, comme votre script en tant que `__main__` ; pas chaque import |
| Java, Go | non | non |

Quand le débogueur ne remplit pas une liste, comme ceux de Java et de Go qui n’en remplissent aucune, la
commande le signale dans la barre d’état. Les listes suivent le programme pendant
qu’il s’exécute : une source ou un module qu’il décharge disparaît.

## Code sans fichier

Quand un programme JavaScript ou TypeScript s’arrête dans du code, ou entre dans du code, que le
débogueur ne détient qu’en mémoire, comme du code exécuté via `eval`, ce code s’ouvre dans un onglet en lecture seule, nommé comme le débogueur le nomme
(par exemple `<eval>/VM46947589`), avec la ligne courante marquée, comme VS Code
l’affiche. L’onglet s’ouvre une fois par
session ; un arrêt ultérieur dans le même code le ramène au premier plan. La pile d’appels
affiche ces cadres comme les autres, et un clic sur l’un d’eux ouvre son code.

![Un onglet en lecture seule nommé \<eval\>/VM46947589 contenant les cinq lignes d’une fonction report, la ligne 3 debugger; marquée comme ligne courante, et la fenêtre Débogage avec la pile d’appels global.report:3, VM46947589 au-dessus de \<anonymous\>:26, shelf.js](/screenshots/docs/debug-eval-source.png "Du code exécuté via eval, affiché en lecture seule là où il s’est arrêté.")

On peut poser des points d’arrêt dans cet onglet. Ils ne durent que le temps de cette session de débogage :
ils ne sont pas enregistrés, et ils disparaissent à la fin de la session, car le code n’existe
que dans cette exécution du programme.

Une pause pendant que le programme attend dans le code propre à Node.js, dans un minuteur par
exemple, affiche quand même votre propre ligne, pas les internes de Node.js. Le débogueur de Python
omet par défaut de la pile d’appels le code exécuté via `exec`, donc en pratique
ceci concerne JavaScript et TypeScript. Un arrêt précédent dans un tel code, vu dans
l’[historique de débogage](#debug-history), indique toujours qu’il n’y a pas de source.

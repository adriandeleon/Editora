---
title: "C & C++"
description: "clangd, l’exécution des programmes C et C++ et des tests GoogleTest, Catch2 et doctest, et le débogage avec CodeLLDB ou GDB."
source: 0a7768471bfd
---

C et C++ tirent leur intelligence du code de `clangd`, exécutent leurs programmes et leurs tests
depuis CMake, Make ou un fichier isolé, et se déboguent avec CodeLLDB ou GDB.

## Serveur de langage

Le serveur de langage C et C++ est `clangd`. Editora le trouve dans le PATH ou
l’installe pour vous ; voir [serveurs de langage](/docs/lsp#servers-are-auto-detected-never-bundled).

## Exécution

**Exécuter le fichier** (`file.run` : `C-c r` dans le clavier Emacs, Ctrl+Shift+B (⌘⇧B sur macOS) dans VS Code) sur un fichier C ou C++ avec
un `main` construit le programme comme le fait [Déboguer le fichier](#debugging) (CMake, Make,
ou le fichier seul), avec la même question d’approbation, puis l’exécute dans la fenêtre
**Exécuter** avec les arguments définis par **Fichier : Exécuter avec des arguments…**
(`file.runWithArgs`). Un fichier de tests exécute ses tests (voir [Tests](#tests)).

## Tests

Un fichier C ou C++ qui inclut GoogleTest (`gtest/gtest.h`, `gmock/gmock.h`),
Catch2 (`catch2/catch_…`, ou le `catch.hpp` de Catch2 2) ou doctest
(`doctest/doctest.h`, `doctest.h`) est un fichier de tests. Chaque test a un ▶ dans la
gouttière, et la première ligne en a un pour tout le fichier :

- **GoogleTest :** `TEST`, `TEST_F`, `TEST_P` (chaque valeur avec laquelle il est
  instancié), `TYPED_TEST` et `TYPED_TEST_P`.
- **Catch2 :** `TEST_CASE`, `TEST_CASE_METHOD`, `SCENARIO`, `SCENARIO_METHOD`
  et les cas de test génériques (chaque type).
- **doctest :** `TEST_CASE`, `TEST_CASE_FIXTURE`, `SCENARIO` et
  `TEST_CASE_TEMPLATE`.

Un test créé par une macro propre à votre projet n’est pas vu.

Son programme est construit comme le fait [Déboguer le fichier](#debugging) (CMake, Make, ou
le fichier seul), puis exécuté avec le filtre propre au test : `--gtest_filter` pour
GoogleTest, le nom du test comme spécification de test Catch2, `--test-case` pour doctest.

- **Exécuter le fichier** et le ▶ de la première ligne exécutent tous les tests du programme.
- **Lancer le test au curseur** (`test.runAtCaret`) et le ▶ d’un test exécutent ce test ; avec
  le curseur hors de tout test, tous les tests s’exécutent.
- **Déboguer le test au curseur** (`test.debugAtCaret`), et **Déboguer le test** dans le menu
  d’un ▶, déboguent le programme sur CodeLLDB ou GDB, exécuté avec le filtre du test.

Les résultats remplissent [Résultats des tests](/docs/test-runner) : chaque test
réussi, échoué ou ignoré, une vérification échouée avec ses valeurs et sa section, et
une ligne qui ouvre la ligne où elle a échoué. **Relancer les tests**, **Relancer les tests échoués** et
**Relancer ce test** reconstruisent d’abord le programme. Les frameworks de test ne sont pas
installés par Editora ; le `find_package` de CMake (ou votre Makefile) les trouve.
CTest n’est pas exécuté : le programme de tests s’exécute directement.

## Débogage

C et C++ se déboguent avec le même [CodeLLDB](/docs/rust#debugging) que Rust, ou
avec GDB si vous le choisissez. **Débogage : Démarrer / Continuer** (`debug.start` :
`C-c C-d d` dans le clavier Emacs, F5 dans les claviers VS Code, CUA et Sublime Text,
Shift+F9 (⌃D sur macOS) dans le clavier IntelliJ IDEA) ou **Déboguer le fichier** dans le menu contextuel de l’éditeur construit d’abord
le programme, dans la console de débogage, après qu’Editora a enregistré les fichiers C et C++
modifiés du projet :

- **Dans un projet CMake** (un `CMakeLists.txt` dans le dossier du fichier ou au-dessus),
  il configure un build Debug dans `build/editora-debug` et le construit, puis
  débogue le programme dont les sources contiennent le fichier, sinon le seul
  programme du projet.
- **Dans un projet Make** (le makefile le plus proche au-dessus du fichier), il exécute `make`
  dans ce dossier, puis débogue le programme qu’il a construit : celui qui porte le nom du
  fichier, dans le dossier ou dans son `bin/` ou `build/`, sinon le seul, sinon le
  plus récent.
- **Un fichier hors d’un projet** est compilé avec `cc`, ou `c++` pour le C++, avec
  `-g -O0`, dans le dossier de cache d’Editora. Un en-tête hors d’un projet invite à
  ouvrir plutôt son fichier source.

CMake et Make exécutent le code propre au projet : le premier build vous demande donc
d’[approuver le dossier](/docs/trusted-folders), comme le font Maven et Cargo. Un
fichier isolé compilé avec `cc` ne demande rien. Un build qui échoue ne lance rien.
**Redémarrer** reconstruit, et les arguments définis par **Fichier : Exécuter avec
des arguments…** sont passés au programme.

- **Valeurs :** `std::string` se lit comme son texte, et `std::vector` et
  `std::map` se déplient en leurs éléments.
- **Une exception C++ levée** arrête le programme là où elle a été levée : le
  [point d’arrêt sur exception](/docs/debugging-breakpoints#exception-breakpoints) **C++: on throw** est activé par
  défaut.
- **Les points d’arrêt**, **le pas à pas**, **les Espions**, la
  [vue Threads](/docs/debugging-threads#threads-view) et les
  [vues Désassemblage et Mémoire](/docs/debugging-threads#disassembly-and-memory) fonctionnent.

[Attacher à un processus](/docs/debugging-sessions#attach-to-process) liste les programmes C et C++ en cours d’exécution construits
avec des informations de débogage, sous Linux, et y attache CodeLLDB pour celui que vous choisissez.
[Ouvrir un core dump](/docs/debugging-sessions#opening-a-core-dump) ouvre le core d’un programme planté dans
CodeLLDB. [S’attacher à un programme distant](/docs/debugging-sessions#attach-to-a-remote-program)
débogue un programme sous `gdbserver` sur une autre machine, dans un conteneur ou sur une
carte. Avec GDB, **Enregistrer l’exécution** vous permet de
[revenir en arrière pas à pas](/docs/debugging-values#stepping-backward) dans ce que le programme vient de faire.

## Installer le débogueur

CodeLLDB s’installe depuis la carte **Rust, C et C++ (CodeLLDB)** de
**Paramètres → Débogage**, comme décrit sur la
[page Rust](/docs/rust#installing-codelldb). La même carte a l’interrupteur
**Activer le débogage C et C++ (CodeLLDB)**, activé par défaut, et **Débogueur C et
C++**, qui choisit **CodeLLDB** ou **GDB**. GDB débogue par son propre
mode Debug Adapter Protocol (`gdb -i dap`), qui demande GDB 14 ou ultérieur. Editora
trouve `gdb` tel que défini dans **Chemin de GDB** sur la même carte, sinon dans le PATH ; sans
lui, Déboguer indique que GDB est introuvable. GDB n’est pas installé par Editora.

![Le sélecteur Langage de Paramètres → Débogage réglé sur Rust, C et C++ (CodeLLDB), et en dessous cette carte : Activer le débogage Rust (CodeLLDB) activé, Activer le débogage C et C++ (CodeLLDB) activé, Débogueur C et C++ réglé sur CodeLLDB avec l’indication que GDB débogue par son propre mode DAP (GDB 14 ou ultérieur), un Chemin de GDB vide, un Chemin de CodeLLDB (codelldb) vide avec Parcourir…, et Détecté codelldb : trouvé](/screenshots/docs/debug-settings-cpp.png "La carte Rust, C et C++ : C et C++ peuvent passer de CodeLLDB à GDB.")

---
title: "Rust"
description: "rust-analyzer, l’exécution des programmes et des tests Rust avec Cargo, et le débogage de Rust avec CodeLLDB : valeurs Rust et panics."
source: d4193b5a4da5
---

Rust tire son intelligence du code de `rust-analyzer`, s’exécute et se teste avec Cargo,
et se débogue avec CodeLLDB.

## Serveur de langage

Le serveur de langage de Rust est `rust-analyzer`. Editora le trouve dans le PATH ou
l’installe pour vous ; voir [serveurs de langage](/docs/lsp#servers-are-auto-detected-never-bundled).

Dans un projet, le serveur d’un fichier Rust démarre dans son espace de travail Cargo : le
dossier le plus externe au-dessus du fichier, dans le projet, dont le `Cargo.toml` a une
table `[workspace]`. Sans lui, il démarre dans la crate propre au fichier, le
`Cargo.toml` le plus proche au-dessus. Ainsi, une crate imbriquée profondément dans un projet, comme
`services/api`, a aussi l’intelligence du code, et tous les fichiers d’une même crate ou d’un même
espace de travail partagent un seul serveur.

## Exécution

**Exécuter le fichier** (`file.run` : `C-c r` dans le clavier Emacs, Ctrl+Shift+B (⌘⇧B sur macOS) dans VS Code) exécute un fichier Rust qui
a une `fn main`, depuis son paquet Cargo, le `Cargo.toml` le plus proche au-dessus. Un
fichier hors d’un paquet ne s’exécute pas ; la ligne d’état le signale. Editora enregistre les
fichiers Rust modifiés du paquet, exécute `cargo build` (`cargo build --example name`
pour un fichier de `examples/`) dans le dossier du paquet, puis exécute le programme construit
à partir de ce fichier : un programme `src/bin/` ou un exemple par son propre fichier, sinon
le programme principal du paquet. Le build et la sortie du programme s’affichent en continu dans
la fenêtre **Exécuter**.

Un build exécute les scripts `build.rs` et les macros procédurales du paquet et de
ses dépendances : le premier dans un dossier vous demande donc
d’[approuver le dossier](/docs/trusted-folders) ; refuser ne construit rien.
**Fichier : Exécuter avec des arguments…** (`file.runWithArgs`) demande les arguments
du programme ; ils sont gardés pour ce fichier et utilisés par chaque Exécuter le fichier ultérieur.

## Tests

**Lancer le test au curseur** (`test.runAtCaret`) dans une fonction `#[test]` (ou
`#[tokio::test]` et semblables) construit le binaire de test (`cargo test --no-run`,
avec `--test name` pour un test d’intégration dans `tests/`) et exécute ce test
seul, exactement par son chemin. Sa sortie va dans la fenêtre Exécuter.

**Lancer les tests** (`test.run`) dans un projet Cargo exécute `cargo test` et remplit la
fenêtre [Résultats des tests](/docs/test-runner), où les tests échoués peuvent être
relancés. Le débogage d’un test est décrit sous [Débogage](#debugging).

## Débogage

Rust se débogue avec [CodeLLDB](https://github.com/vadimcn/codelldb), LLDB
avec les formateurs de Rust, comme VS Code le débogue avec rust-analyzer. Un fichier Rust se
débogue depuis son paquet Cargo, le `Cargo.toml` le plus proche au-dessus ; hors d’un
paquet, Déboguer le signale. **Débogage : Démarrer / Continuer** (`debug.start` :
`C-c C-d d` dans le clavier Emacs, F5 dans les claviers VS Code, CUA et Sublime Text,
Shift+F9 (⌃D sur macOS) dans le clavier IntelliJ IDEA), ou **Déboguer le fichier** dans le menu contextuel de l’éditeur, débogue, selon
l’endroit où se trouve le curseur :

- dans une fonction `#[test]` (ou `#[tokio::test]` et semblables) : ce test seul,
  dans son binaire de test. **Déboguer le test au curseur** (`test.debugAtCaret`) fait de
  même.
- dans un fichier de test d’intégration (`tests/*.rs`), hors d’un test : tous ses tests.
- dans un fichier de `examples/` : cet exemple.
- partout ailleurs : le programme du paquet. Dans une bibliothèque sans programme, les
  tests du fichier.

Cargo construit d’abord, dans la console de débogage, après qu’Editora a enregistré les fichiers Rust
modifiés du paquet. Un build exécute les scripts `build.rs` et les macros procédurales du
paquet et de ses dépendances : le premier dans un dossier vous demande donc
d’[approuver le dossier](/docs/trusted-folders), comme le fait une tâche Cargo ;
refuser ne construit rien. Arrêter termine le build, et un build qui échoue ne lance
rien. CodeLLDB débogue ensuite le programme ou le binaire de test que Cargo a construit, avec les
arguments définis par **Fichier : Exécuter avec des arguments…**. **Redémarrer** reconstruit et exécute
à nouveau le même programme ou le même test.

- **Les valeurs** s’affichent comme des valeurs Rust : une `String` ou un `&str` se lit comme son texte, et
  un `Vec` ou une `HashMap` se déplie en ses éléments.
- **Un panic** arrête le programme là où il s’est produit : le
  [point d’arrêt sur exception](/docs/debugging-breakpoints#exception-breakpoints) **Rust: on panic** est activé par défaut.
- **Les points d’arrêt** acceptent conditions, nombres de passages et messages de journal, et
  **le pas à pas**, **les Espions** et la [vue Threads](/docs/debugging-threads#threads-view) fonctionnent.
- Avec l’[entrée du programme](/docs/debugging#program-input-in-the-debug-console) activée, Editora démarre
  le programme pour CodeLLDB, si bien que le programme lit les lignes tapées dans la console
  de débogage.
- Les [vues Désassemblage et Mémoire](/docs/debugging-threads#disassembly-and-memory) montrent le
  code machine et la mémoire du programme, et avancent instruction par instruction.

![shelf.rs en pause à la ligne 49, total += subtotal, avec des valeurs en ligne comme item: {sku:"A-2", name:"Notebook", quantity:3, …} sur les lignes au-dessus, et la fenêtre Débogage en dessous : la pile d’appels à shelf::shelf::checkout, et Variables avec lines, un Vec\<String\> de taille 2, déplié en "A-1  Pencil …" et "A-2  Notebook …", puis total, item et discount = None](/screenshots/docs/debug-rust-values.png "Un programme Rust à un point d’arrêt : un Vec se déplie en ses éléments, et chaque String se lit comme son texte.")

[Attacher à un processus](/docs/debugging-sessions#attach-to-process) attache CodeLLDB à un programme Rust
déjà en cours d’exécution, sous Linux, quand il a été construit avec des informations de débogage.
Arrêter laisse ce programme tourner.
[S’attacher à un programme distant](/docs/debugging-sessions#attach-to-a-remote-program) débogue un
programme Rust sous `gdbserver` sur une autre machine ou dans un conteneur.
[Ouvrir un core dump](/docs/debugging-sessions#opening-a-core-dump)
ouvre dans CodeLLDB le core qu’un programme Rust planté a laissé.

## Installer CodeLLDB

CodeLLDB n’est pas fourni. Editora le trouve tel que défini sur la carte **Rust, C et C++
(CodeLLDB)** de **Paramètres → Débogage** (le programme `codelldb`, ou le
dossier d’une extension CodeLLDB décompressée), sinon dans sa propre installation, sinon dans
l’extension CodeLLDB de VS Code (`vadimcn.vscode-lldb`), sinon dans le PATH. Le
bouton **Installer…** de la carte télécharge CodeLLDB 1.12.3, la version testée avec Editora,
pour Linux, macOS ou Windows, vérifie sa somme de contrôle SHA-256, et la décompresse dans
votre dossier de configuration. Cargo et Rust viennent de rustup ; Editora ne les installe
pas. L’interrupteur de la carte, **Activer le débogage Rust (CodeLLDB)**, est activé par
défaut, et [Doctor](/docs/doctor) vérifie la présence de CodeLLDB.

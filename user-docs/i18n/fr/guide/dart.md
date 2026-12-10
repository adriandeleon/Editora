---
title: "Dart"
description: "Dart et Flutter : l’intelligence du code du serveur d’analyse de Dart, Exécuter le fichier, les tests, et le débogage sur le débogueur propre au SDK."
source: 204f9d1a622f
---

Editora connaît Dart : coloration syntaxique, commentaires, indentation et repli, la
fenêtre d’outils Structure et Aller au symbole, les extraits, un modèle Nouveau fichier et son
icône de fichier. Le reste vient du SDK Dart, ou de celui inclus dans Flutter : installez
l’un ou l’autre et mettez `dart` (et `flutter`, pour les applications Flutter) dans votre `PATH`.

Un fichier appartient au **paquet** du dossier le plus proche au-dessus de lui qui contient un
`pubspec.yaml`. Un paquet dont le `pubspec.yaml` dépend du SDK de Flutter est une
**application Flutter** ; un paquet qui ne nomme que `flutter_test` parmi ses dépendances de développement
n’en est pas une.

## Serveur de langage

<a id="code-intelligence"></a>Le propre serveur d’analyse de Dart (`dart language-server`) est le
[serveur de langage](/docs/lsp) de Dart : erreurs et avertissements, complétion, navigation,
renommage et formatage. Sa carte est **Dart** dans **Paramètres → LSP** ;
une commande vide lance le `dart` de votre `PATH`.

Un `analysis_options.yaml` peut nommer des plugins d’analyse, que le serveur exécute : dans
un dossier que vous n’avez pas [approuvé](/docs/trusted-folders), le serveur
attend donc tant que le dossier en a un
(voir [Serveurs qui chargent le build d’un projet](/docs/lsp#servers-that-load-a-projects-build)).

## Exécution

Un fichier Dart avec un `main` de niveau supérieur a un ▶ sur cette ligne. **Exécuter le fichier**
(`file.run` : `C-c r` dans le clavier Emacs, Ctrl+Shift+B (⌘⇧B sur macOS) dans VS Code) l’exécute :

- un programme Dart simple avec `dart run`, dans le dossier de son paquet (ou le dossier
  propre au fichier hors d’un paquet) ;
- un fichier d’une application Flutter avec `flutter run -t`, dans le dossier de l’application, sur le bureau
  de cet ordinateur (`linux`, `macos` ou `windows`), ou sur l’appareil nommé
  dans **Appareil Flutter** sur la carte Dart de **Paramètres → Débogage** : un identifiant
  d’appareil tel que `flutter devices` le liste, comme `chrome` ou un émulateur.

Les arguments définis par **Fichier : Exécuter avec des arguments…** vont au programme. Les configurations
d’exécution Dart s’exécutent et se déboguent de la même façon.

![bin/shelf_sample.dart dans l’éditeur avec un marqueur d’exécution à côté de main, la fenêtre d’outils Structure listant main, et la fenêtre d’outils Exécuter avec les lignes total et restock du programme et Processus terminé avec le code de sortie 0](/screenshots/docs/lang-dart.png "Exécuter le fichier sur un programme Dart.")

## Tests

Un fichier de test (`_test.dart`) s’exécute sous `dart test`, ou `flutter test` dans un
paquet Flutter, et ses résultats vont dans [Résultats des tests](/docs/test-runner).
**Lancer le test au curseur** (`test.runAtCaret`) n’exécute que le `test`, `testWidgets`
ou `group` où se trouve le curseur (`--plain-name`) ; en dehors, tous les tests du
fichier.

## Débogage

**Débogage : Démarrer / Continuer** (`debug.start` : `C-c C-d d` dans le clavier Emacs,
F5 dans les claviers VS Code, CUA et Sublime Text, Shift+F9 (⌃D sur macOS) dans le clavier IntelliJ IDEA) ou **Déboguer le fichier** débogue un
fichier Dart sur le débogueur propre au SDK : `dart debug_adapter` pour un programme Dart,
`flutter debug_adapter` pour un fichier d’une application Flutter, sur le même appareil qu’Exécuter
le fichier.

- **Points d’arrêt**, avec conditions, et logpoints.
- **Pas à pas**, la **pile d’appels**, **Variables**, les espions et les survols.
- **Exceptions** : le programme s’arrête sur une exception non interceptée, comme dans VS Code ;
  dans la liste Points d’arrêt, **Toutes les exceptions** s’arrête sur chaque exception levée.
- Les arrêts restent dans votre propre code : les bibliothèques du SDK et des autres paquets sont
  sautées.

**Déboguer le test au curseur** dans un fichier `_test.dart` débogue le `test`, `testWidgets`
ou `group` où se trouve le curseur, seul, sur le lanceur de tests de Dart (ou de Flutter) ;
en dehors, tous les tests du fichier.

## Installation

Le SDK Dart, ou celui de Flutter, apporte le serveur de langage et le débogueur : mettez
`dart` (et `flutter`) dans votre `PATH`, ou définissez leurs chemins. La carte Dart de
**Paramètres → Débogage**, **Dart et Flutter (dart debug_adapter)**, a les champs
**Chemin de dart** et **Chemin de flutter** (vides : celui de votre `PATH`),
**Appareil Flutter**, et **Activer le débogage Dart et Flutter**. Ni elle ni
la carte Dart de Paramètres → LSP n’a de bouton Installer.
[Doctor](/docs/doctor) a des lignes pour `dart` et
`flutter`.

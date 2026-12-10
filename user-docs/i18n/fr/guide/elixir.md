---
title: "Elixir"
description: "ElixirLS pour l’intelligence du code et le débogage, l’exécution des projets Mix, des applications Phoenix et des tests ExUnit."
source: ebb2422c9752
---

Elixir tire son intelligence du code et son débogage d’ElixirLS, serveur et
débogueur à la fois, et s’exécute avec Mix.

![lib/shelf.ex dans l’éditeur, un defmodule avec son moduledoc, et la fenêtre d’outils Structure listant les fonctions du module Shelf : main, checkout, parse_quantity et les privées parse_or et format](/screenshots/docs/lang-elixir.png "Un module Elixir et son plan dans la fenêtre d’outils Structure.")

## Serveur de langage

Le serveur de langage d’Elixir est ElixirLS (voir
[serveurs de langage](/docs/lsp#servers-are-auto-detected-never-bundled)) ; il est
installé avec le débogueur, comme décrit sous [Installer
ElixirLS](#installing-elixirls).

Les templates de Phoenix, EEx (`.html.eex`, `.leex`) et HEEx (`.heex`), sont des
[templates HTML](/docs/html) dont l’Elixir est coloré comme de l’Elixir, tout comme
l’Elixir à l’intérieur des sigils `~H` et `~L` d’un fichier Elixir.

## Exécution

*Exécuter le fichier* (`file.run` : `C-c r` dans le clavier Emacs, Ctrl+Shift+B (⌘⇧B sur macOS) dans VS Code) dans un projet Mix (le
dossier le plus proche avec un `mix.exs`) exécute, dans le dossier du projet :

- un fichier de test (`…_test.exs`) : `mix test` dessus ;
- un autre script (`.exs`) : `mix run script.exs`, avec le projet chargé.
  Les fichiers de configuration propres à Mix, comme `mix.exs` et `config/*.exs`, n’ont pas
  de ▶ ;
- un module (`.ex`) : le projet, `mix run` (avec `--no-halt` quand son
  application démarre un arbre de supervision, qui tourne jusqu’à ce que vous l’arrêtiez) ;
- un module d’une application **Phoenix** (`:phoenix` parmi les dépendances de
  `mix.exs`) : son serveur web, `mix phx.server`, sur le port que définit la configuration
  propre à l’application (4000 sauf indication contraire).

Mix compile le projet et ses dépendances, ce qui exécute leur code : Editora
vous demande donc d’abord d’[approuver le dossier](/docs/trusted-folders).
Un fichier hors d’un projet Mix s’exécute avec `elixir file`.

## Tests

**Lancer le test au curseur** (`test.runAtCaret`) dans un fichier de test n’exécute que le test ou
le `describe` au curseur (`mix test file:line`), et ses résultats remplissent
[Résultats des tests](/docs/test-runner) test par test. Le débogage d’un test est
décrit sous [Débogage](#debugging).

## Débogage

Elixir se débogue avec ElixirLS (le débogueur de l’extension ElixirLS de VS Code),
qui exécute une tâche Mix avec les modules de votre projet sous le débogueur
d’Erlang. **Débogage : Démarrer / Continuer** (`debug.start` : `C-c C-d d` dans le clavier
Emacs, F5 dans les claviers VS Code, CUA et Sublime Text, Shift+F9 (⌃D sur macOS) dans le clavier IntelliJ IDEA) ou **Déboguer le fichier** dans un
projet Mix (un dossier avec un `mix.exs`) :

- sur un fichier de test (`…_test.exs`), exécute `mix test` dessus. **Déboguer le test au curseur**
  (`test.debugAtCaret`) n’exécute que le test ou le `describe` au curseur
  (`mix test file:line`) ;
- sur un autre script (`.exs`), l’exécute avec le projet chargé,
  `mix run script.exs` ;
- sur un module (`.ex`), exécute le projet, `mix run` (avec `--no-halt` quand son
  application démarre un arbre de supervision, qui tourne jusqu’à ce que vous l’arrêtiez) ;
- sur un module d’une application **Phoenix**, exécute son serveur web, `mix phx.server` : ouvrez
  une page dans le navigateur, et un point d’arrêt dans un contrôleur, une LiveView ou un plug
  s’arrête pendant que cette requête attend. Le serveur tourne jusqu’à ce que vous appuyiez sur **Arrêter**.

Les points d’arrêt s’arrêtent dans les modules et les tests de votre projet, avec leurs variables.
ElixirLS n’exécute que des tâches Mix : un script hors d’un projet Mix n’est donc pas débogué ;
Editora le signale, et *Exécuter le fichier* l’exécute avec `elixir`. Déboguer pose la même
question d’approbation qu’Exécuter le fichier. La première exécution en débogage d’un projet le compile d’abord, avec
ses dépendances, ce qui peut prendre une minute ou plus ; la sortie du compilateur
s’affiche pendant ce temps dans la console de débogage. Lancé pendant que le serveur de langage d’Elixir
démarre encore, Déboguer l’attend d’abord (la barre d’état le signale) : les deux démarrent
depuis la même installation d’ElixirLS, et le débogueur d’ElixirLS échoue quand il démarre
à côté. Sur une machine chargée, le débogueur d’ElixirLS s’arrête parfois pendant son
démarrage, avant que votre programme ne tourne (une situation de concurrence dans ElixirLS lui-même) : Editora le redémarre
une fois, et la console de débogage le signale.

## Installer ElixirLS

Editora trouve ElixirLS tel que défini sur la carte **Elixir (ElixirLS)** de **Paramètres →
Débogage** (son `debug_adapter.sh`, ou le dossier de la version décompressée), sinon dans
sa propre installation, sinon dans l’extension ElixirLS de VS Code. Le bouton **Installer…** de la carte
télécharge ElixirLS 0.31.1, qui est aussi le
[serveur de langage](/docs/lsp) d’Elixir. ElixirLS a besoin d’Elixir et d’Erlang dans votre `PATH` ;
son premier démarrage le compile, ce qui prend une minute ou deux. Debian et Ubuntu
découpent Erlang en paquets : le débogueur a besoin de `erlang-debugger`, et le premier
démarrage de `erlang-dev` (`sudo apt install erlang-dev erlang-debugger`).

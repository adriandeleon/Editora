---
title: "Ruby"
description: "L’exécution des fichiers Ruby, RSpec, Minitest et Rails, et le débogage de Ruby."
source: 00a556192a3c
---

Ruby tire son intelligence du code de `ruby-lsp`, exécute scripts, tests et applications web
depuis la gouttière, et se débogue avec rdbg.

## Serveur de langage

Le serveur de langage de Ruby est `ruby-lsp`. Editora le trouve dans le PATH ou l’installe
pour vous ; voir [serveurs de langage](/docs/lsp#servers-are-auto-detected-never-bundled).

Il ne démarre que dans un [dossier approuvé](/docs/trusted-folders) : il charge
chaque module complémentaire Ruby LSP (`ruby_lsp/**/addon.rb`) du dossier et exécute Bundler sur
le `Gemfile` du projet, deux sources de code venant du dossier. Un fichier Ruby dans un dossier que vous
n’avez pas approuvé l’indique, avec **Approuver le dossier**.

## Exécution

<a id="running-ruby-files"></a>*Exécuter le fichier* (`file.run` : `C-c r` dans le clavier Emacs, Ctrl+Shift+B (⌘⇧B sur macOS) dans VS Code) sur un fichier Ruby exécute ce qu’il est, dans le dossier du projet (le plus proche
avec un `Gemfile`) et sous `bundle exec` une fois le bundle installé :

- un fichier **RSpec** (`…_spec.rb`) exécute `rspec` dessus ;
- un fichier **Minitest** (`…_test.rb`, `test_….rb`) exécute `bin/rails test` dessus
  dans une application Rails, sinon `ruby -Itest` dessus ;
- le `config.ru` ou le `bin/rails` d’une application **Rails** démarre le serveur de
  développement de l’application, `bin/rails server`, sur le premier port libre à partir de 3000 ;
- une autre application **Rack** (Sinatra, Roda, une application Rack nue : un `config.ru` dans le
  dossier du projet) démarre son serveur, `rackup`, sur le premier port libre à partir de
  9292, depuis son `config.ru`, un fichier Ruby à la racine du projet (comme
  le `app.rb` de Sinatra), ou un fichier sous `app/` ou `config/` ;
- tout autre fichier contenant du code propre s’exécute comme `ruby file`. Un fichier ne contenant que des classes,
  modules et méthodes n’a pas de ▶.

Un serveur écoute sur `127.0.0.1`, et la barre d’état nomme son adresse, par
exemple *http://127.0.0.1:3000 est servi.*

**Déboguer le fichier** fait de même sous le débogueur (voir
[Déboguer Ruby](#debugging)). Lancé dans n’importe quel fichier sous le
`app/` ou `config/` d’une application Rails, comme un contrôleur, ou dans le `app.rb` d’une application Rack, Déboguer
sert l’application.

![shelf.rb de l’exemple Ruby dans l’éditeur, un marqueur d’exécution à la ligne 1, le panneau Structure listant ses méthodes checkout et parse_quantity, et le panneau Exécuter en dessous avec la sortie du script et Processus terminé avec le code de sortie 0](/screenshots/docs/lang-ruby.png "Exécuter le fichier sur un script Ruby : la sortie va dans le panneau Exécuter.")

## Tests

**Lancer le test au curseur** (`test.runAtCaret`) dans un fichier RSpec ou Minitest n’exécute
que le test au curseur : pour RSpec, l’exemple ou le groupe de cette ligne
(`rspec file:line`), dans une application Rails, le test de cette ligne
(`bin/rails test file:line`), et pour Minitest simple, le `def test_…` ou
`test "…"` où se trouve le curseur (`-n test_name`). Exécuter le fichier exécute tout le fichier. Les
résultats remplissent [Résultats des tests](/docs/test-runner).

## Débogage

Ruby se débogue avec rdbg, le débogueur de la gem `debug` de Ruby, que Ruby 3.1
et ultérieur fournissent. **Débogage : Démarrer / Continuer** (`debug.start` : `C-c C-d d` dans
le clavier Emacs, F5 dans les claviers VS Code, CUA et Sublime Text, Shift+F9 (⌃D sur macOS) dans le clavier IntelliJ IDEA) ou **Déboguer
le fichier** exécute le fichier sous rdbg comme [Exécuter le fichier](#running) l’exécute, et s’arrête à
vos points d’arrêt :

- un **script** s’exécute avec `ruby` et les arguments définis par **Fichier : Exécuter
  avec des arguments…** ;
- un fichier **RSpec** ou **Minitest** exécute ses tests. **Déboguer le test au curseur**
  n’exécute que le test au curseur : pour RSpec, l’exemple ou le groupe de cette ligne
  (`rspec file:line`), dans une application Rails, le test de cette ligne
  (`bin/rails test file:line`), et pour Minitest simple, le `def test_…` ou
  `test "…"` où se trouve le curseur (`-n test_name`) ;
- une application **Rails** : Déboguer sur un contrôleur, un modèle ou un autre fichier sous `app/` ou
  `config/` démarre `bin/rails server`, et chaque requête que vous lui envoyez s’arrête à
  vos points d’arrêt. Arrêter termine le serveur ;
- une application **Rack** comme **Sinatra** : Déboguer sur son `app.rb` (ou `config.ru`)
  démarre son serveur sous `rackup`, et une requête s’arrête dans vos routes de la même
  façon.

À partir de Ruby 4.0, un serveur exécuté sous `bundle exec` a besoin de la gem `debug`
dans son `Gemfile` (`gem "debug", group: :development` ; les applications Rails la listent
déjà) : le serveur de débogage de rdbg charge `irb`, qui n’est plus une gem par défaut.
Sans elle, la console de débogage affiche le propre message de rdbg qui la réclame. La sortie du programme
arrive dans la console de débogage. Les
[points d’arrêt sur exception](/docs/debugging-breakpoints#exception-breakpoints) de Ruby, **Ruby: any raised exception**
et **Ruby: RuntimeError**, sont désactivés par défaut, comme dans VS Code.

## Installer rdbg

Editora trouve `rdbg` tel que défini sur la carte **Ruby (rdbg)** de **Paramètres →
Débogage**, sinon dans le PATH, sinon dans vos propres dossiers de gems (comme
`~/.local/share/gem/ruby/*/bin`). Le bouton **Installer…** de la carte exécute
`gem install --user-install debug`, qui la met dans votre dossier de gems, car le
dossier de gems propre au Ruby du système appartient à root.

Une configuration [launch.json](/docs/debugging-sessions#launchjson-configurations) `rdbg` peut aussi exécuter un
script sous `bundle exec`, ou s’attacher à un programme démarré avec `rdbg --open`.

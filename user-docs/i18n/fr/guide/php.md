---
title: PHP
description: "Exécuter des scripts PHP, des applications web et des tests PHPUnit, et déboguer PHP avec Xdebug."
source: 2d13f55a6449
---

PHP tire son intelligence du code de `phpactor`, exécute scripts, applications web et tests
PHPUnit depuis la gouttière, et se débogue avec Xdebug.

## Serveur de langage

Le serveur de langage de PHP est `phpactor`. Editora le trouve dans le PATH ou l’installe
pour vous ; voir [serveurs de langage](/docs/lsp#servers-are-auto-detected-never-bundled).

## Exécution

<a id="running-php-files"></a>*Exécuter le fichier* (`file.run` : `C-c r` dans le keymap Emacs, Ctrl+Shift+B (⌘⇧B sous macOS) dans VS Code) sur un fichier PHP l’exécute selon ce
qu’il est :

- un **script** s’exécute comme `php file` dans son dossier ;
- l’**`index.php`** d’une application web est servi par le serveur web intégré de PHP sur son
  dossier : `php -S 127.0.0.1:8000 -t public`. Le premier port libre à partir de 8000 est
  utilisé, et l’adresse s’affiche dans la console Exécuter, prête à être cliquée ;
- l’`artisan` ou le `public/index.php` d’une application **Laravel** est servi comme
  `php artisan serve` le sert : le serveur intégré dans `public/`, avec le
  routeur de Laravel. Lancez d’abord `composer install` : le routeur se trouve dans `vendor/` ;
- un **fichier de test PHPUnit** (`…Test.php` avec une classe `TestCase`) exécute ses tests
  avec le PHPUnit du projet (`vendor/bin/phpunit`, sinon `phpunit` de votre
  PATH), dans le dossier de son `phpunit.xml` ou de son `composer.json`.

**Déboguer le fichier** fait de même avec Xdebug (voir
[Déboguer PHP](#debugging)). Utilisé dans un fichier de classe d’une application web, Déboguer
sert l’application dont ce fichier fait partie.

![shelf.php dans l’éditeur, la fenêtre Structure listant la classe Item et les fonctions checkout et parseQuantity avec leurs types de retour, et la fenêtre Exécuter avec la sortie du script et Process finished with exit code 0](/screenshots/docs/lang-php.png "Un script PHP lancé avec Exécuter le fichier.")

## Tests

**Lancer le test au curseur** (`test.runAtCaret`) dans un fichier de test PHPUnit n’exécute que
le test où se trouve le curseur (`--filter`) : une méthode nommée `test…`, ou marquée `#[Test]`
ou `@test`. Ailleurs dans le fichier, tous ses tests s’exécutent. Les résultats remplissent
[Résultats des tests](/docs/test-runner).

## Débogage

PHP se débogue avec [Xdebug](https://xdebug.org), via PHP Debug
(vscode-php-debug), l’adaptateur qu’utilise VS Code. **Débogage : Démarrer / Continuer**
(`debug.start` : `C-c C-d d` dans le keymap Emacs, F5 dans les keymaps VS Code, CUA et
Sublime Text, Shift+F9 (⌃D sous macOS) dans le keymap IntelliJ IDEA) ou **Déboguer le fichier** exécute le fichier comme [Exécuter le fichier](#running)
l’exécute, avec Xdebug activé pour cette exécution, et s’arrête à vos points d’arrêt :

- un **script** s’exécute avec les arguments définis par **Fichier : Exécuter avec des arguments…** ;
- une **application web** : Déboguer sur son `index.php`, l’`artisan` de Laravel ou n’importe quel fichier de classe
  de l’application démarre le serveur web intégré de PHP, comme le fait *Launch Built-in
  web server* de VS Code. Chaque requête que vous lui envoyez s’arrête à vos points d’arrêt et est
  un thread de la session. Arrêter met fin au serveur ;
- un **fichier de test PHPUnit** exécute ses tests. **Déboguer le test au curseur** n’exécute que le
  test où se trouve le curseur : une méthode nommée `test…`, ou marquée `#[Test]` ou
  `@test`. Ailleurs dans le fichier, tous ses tests s’exécutent.

La sortie du programme arrive dans la console de débogage. Les [points d’arrêt sur exception](/docs/debugging-breakpoints#exception-breakpoints)
de PHP (exceptions, erreurs, avertissements, notices, dépréciations, ou tout) sont désactivés par
défaut.

PHP n’a pas d’attachement à un processus : Xdebug se connecte à un débogueur qui l’écoute.
**Débogage : Écouter Xdebug** (`debug.listenXdebug`, aussi dans **Exécuter ▸ Lancer et
attacher**) met PHP Debug à l’écoute sur le port de Xdebug, 9003, sans
launch.json. Le PHP que vous lancez vous-même s’arrête alors à vos points d’arrêt : une requête
à votre propre serveur web, ou un script lancé avec `XDEBUG_SESSION` défini, quand Xdebug
est réglé pour se connecter (`xdebug.mode=debug`, avec `xdebug.start_with_request=yes`
ou un déclencheur). La session écoute jusqu’à ce que vous l’arrêtiez. Une
configuration `php` de [launch.json](/docs/debugging-sessions#launchjson-configurations) sans
`program`, le *Listen for Xdebug* de VS Code, fait de même avec son propre port et
ses correspondances de chemins.

## Installer Xdebug et PHP Debug

PHP a besoin de l’extension Xdebug (sous Debian et Ubuntu, le paquet
`php-xdebug`), et l’adaptateur tourne sur Node.js 20.18 ou plus récent. Editora
trouve PHP Debug comme indiqué sur la carte **PHP (Xdebug)** de **Paramètres → Débogage**
(son `phpDebug.js`, ou le dossier de l’extension décompressée), sinon dans sa propre
installation, sinon dans l’extension PHP Debug de VS Code (`xdebug.php-debug`). Le bouton
**Installer…** de la carte télécharge PHP Debug 1.40.2. Editora n’installe ni PHP ni Xdebug.

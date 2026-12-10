---
title: PHP
description: "PHP-scripts, webapps en PHPUnit-tests uitvoeren, en PHP debuggen met Xdebug."
source: 2d13f55a6449
---

PHP krijgt code-intelligentie van `phpactor`, voert scripts, webapps en PHPUnit-tests
uit vanuit de marge, en debugt met Xdebug.

## Taalserver

De taalserver van PHP is `phpactor`. Editora vindt hem op het PATH of installeert
hem voor je; zie [taalservers](/docs/lsp#servers-are-auto-detected-never-bundled).

## Uitvoeren

<a id="running-php-files"></a>*Bestand uitvoeren* (`file.run`: `C-c r` in het Emacs-sneltoetsenschema, Ctrl+Shift+B (⌘⇧B op macOS) in VS Code) op een PHP-bestand voert het uit naar wat
het is:

- een **script** draait als `php file` in zijn map;
- de **`index.php`** van een webapp wordt geserveerd door de ingebouwde webserver van PHP op
  zijn map: `php -S 127.0.0.1:8000 -t public`. De eerste vrije poort vanaf 8000 wordt
  gebruikt, en het adres verschijnt in de Uitvoeren-console, klaar om op te klikken;
- de `artisan` of `public/index.php` van een **Laravel**-app wordt geserveerd zoals
  `php artisan serve` dat doet: de ingebouwde server in `public/`, met de
  router van Laravel. Voer eerst `composer install` uit: de router staat in `vendor/`;
- een **PHPUnit-testbestand** (`…Test.php` met een `TestCase`-klasse) voert zijn tests uit
  met de PHPUnit van het project (`vendor/bin/phpunit`, anders `phpunit` op je
  PATH), in de map van zijn `phpunit.xml` of `composer.json`.

**Bestand debuggen** doet hetzelfde met Xdebug (zie
[PHP debuggen](#debugging)). Ingedrukt in een klassebestand van een webapp serveert Debuggen
de app waar dat bestand bij hoort.

![shelf.php in de editor, het paneel Structuur met de klasse Item en de functies checkout en parseQuantity met hun returntypes, en het paneel Uitvoeren met de uitvoer van het script en Process finished with exit code 0](/screenshots/docs/lang-php.png "Een PHP-script uitgevoerd met Bestand uitvoeren.")

## Tests

**Test bij cursor uitvoeren** (`test.runAtCaret`) in een PHPUnit-testbestand voert alleen de
test uit waarin de cursor staat (`--filter`): een methode met de naam `test…`, of gemarkeerd met `#[Test]`
of `@test`. Elders in het bestand draaien al zijn tests. De resultaten vullen
[Testresultaten](/docs/test-runner).

## Debuggen

PHP wordt gedebugd met [Xdebug](https://xdebug.org), via PHP Debug
(vscode-php-debug), de adapter die VS Code gebruikt. **Debuggen: Starten / Hervatten**
(`debug.start`: `C-c C-d d` in het Emacs-sneltoetsenschema, F5 in de sneltoetsenschema's van VS Code, CUA en
Sublime Text, Shift+F9 (⌃D op macOS) in het sneltoetsenschema van IntelliJ IDEA) of **Bestand debuggen** voert het bestand uit zoals [Bestand uitvoeren](#running)
het uitvoert, met Xdebug ingeschakeld voor die run, en stopt bij je breakpoints:

- een **script** draait met de argumenten die zijn ingesteld met **Bestand: Uitvoeren met argumenten…**;
- een **webapp**: Debuggen op zijn `index.php`, de `artisan` van Laravel of een willekeurig klassebestand
  van de app start de ingebouwde webserver van PHP, zoals *Launch Built-in
  web server* van VS Code doet. Elk verzoek dat je ernaar stuurt, stopt bij je breakpoints en is
  een thread van de sessie. Stoppen beëindigt de server;
- een **PHPUnit-testbestand** voert zijn tests uit. **Test bij cursor debuggen** voert alleen de
  test uit waarin de cursor staat: een methode met de naam `test…`, of gemarkeerd met `#[Test]` of
  `@test`. Elders in het bestand draaien al zijn tests.

De uitvoer van het programma komt in de Debug-console. De [uitzonderingsbreakpoints](/docs/debugging-breakpoints#exception-breakpoints) van PHP
(exceptions, errors, warnings, notices, deprecations, of alles) staan standaard
uit.

PHP heeft geen Aan proces koppelen: Xdebug maakt verbinding met een debugger die erop
luistert. **Debuggen: Luisteren naar Xdebug** (`debug.listenXdebug`, ook in **Uitvoeren ▸ Starten en
koppelen**) laat PHP Debug luisteren op de poort van Xdebug, 9003, zonder een
launch.json. PHP die je zelf start, stopt dan bij je breakpoints: een verzoek
aan je eigen webserver, of een script dat draait met `XDEBUG_SESSION` ingesteld, wanneer Xdebug
is ingesteld om verbinding te maken (`xdebug.mode=debug`, met `xdebug.start_with_request=yes`
of een trigger). De sessie luistert totdat je haar stopt. Een
`php`-configuratie in [launch.json](/docs/debugging-sessions#launchjson-configurations) zonder
`program`, *Listen for Xdebug* van VS Code, doet hetzelfde met een eigen poort en
padtoewijzingen.

## Xdebug en PHP Debug installeren

PHP heeft de Xdebug-extensie nodig (op Debian en Ubuntu het pakket
`php-xdebug`), en de adapter draait op Node.js 20.18 of nieuwer. Editora
vindt PHP Debug zoals ingesteld op de kaart **PHP (Xdebug)** van **Instellingen → Debugging**
(zijn `phpDebug.js`, of de map van de uitgepakte extensie), anders in zijn eigen
installatie, anders in de PHP Debug-extensie van VS Code (`xdebug.php-debug`). **Installeren…** op de
kaart downloadt PHP Debug 1.40.2. Editora installeert PHP en Xdebug niet.

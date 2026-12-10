---
title: "PHP"
description: "PHP-Skripte, Web-Apps und PHPUnit-Tests ausführen und PHP mit Xdebug debuggen."
source: 2d13f55a6449
---

PHP bekommt seine Code-Intelligenz von `phpactor`, führt Skripte, Web-Apps und PHPUnit-Tests
aus der Randspalte aus und debuggt mit Xdebug.

## Sprachserver

Der Sprachserver für PHP ist `phpactor`. Editora findet ihn im PATH oder installiert
ihn für Sie; siehe [Sprachserver](/docs/lsp#servers-are-auto-detected-never-bundled).

## Ausführen

<a id="running-php-files"></a>*Datei ausführen* (`file.run`: `C-c r` in der Emacs-Tastaturbelegung, Ctrl+Shift+B (⌘⇧B unter macOS) in VS Code) führt eine PHP-Datei als das aus,
was sie ist:

- ein **Skript** läuft als `php file` in seinem Ordner;
- die **`index.php`** einer Web-App wird vom eingebauten Webserver von PHP auf ihrem
  Ordner bereitgestellt: `php -S 127.0.0.1:8000 -t public`. Der erste freie Port ab 8000 wird
  verwendet, und die Adresse erscheint in der Konsole Ausführen, bereit zum Anklicken;
- `artisan` oder `public/index.php` einer **Laravel**-App wird so bereitgestellt,
  wie `php artisan serve` es tut: der eingebaute Server in `public/`, mit dem
  Router von Laravel. Führen Sie zuerst `composer install` aus: Der Router liegt in `vendor/`;
- eine **PHPUnit-Testdatei** (`…Test.php` mit einer Klasse `TestCase`) führt ihre Tests
  mit dem PHPUnit des Projekts aus (`vendor/bin/phpunit`, sonst `phpunit` in Ihrem
  PATH), im Ordner ihrer `phpunit.xml` oder `composer.json`.

**Datei debuggen** tut dasselbe mit Xdebug (siehe
[PHP debuggen](#debugging)). In einer Klassendatei einer Web-App gedrückt, stellt Debuggen
die App bereit, zu der diese Datei gehört.

![shelf.php im Editor, das Fenster Struktur mit der Klasse Item und den Funktionen checkout und parseQuantity mit ihren Rückgabetypen, und das Fenster Ausführen mit der Ausgabe des Skripts und Process finished with exit code 0](/screenshots/docs/lang-php.png "Ein PHP-Skript, ausgeführt mit Datei ausführen.")

## Tests

**Test an Cursorposition ausführen** (`test.runAtCaret`) führt in einer PHPUnit-Testdatei nur den
Test aus, in dem der Cursor steht (`--filter`): eine Methode namens `test…` oder eine, die mit `#[Test]`
oder `@test` markiert ist. An anderer Stelle in der Datei laufen alle ihre Tests. Die Ergebnisse füllen
[Testergebnisse](/docs/test-runner).

## Debuggen

PHP wird mit [Xdebug](https://xdebug.org) debuggt, über PHP Debug
(vscode-php-debug), den Adapter, den VS Code verwendet. **Debuggen: Starten / Fortsetzen**
(`debug.start`: `C-c C-d d` in der Emacs-Tastaturbelegung, F5 in den Tastaturbelegungen VS Code, CUA und
Sublime Text, Shift+F9 (⌃D unter macOS) in der Tastaturbelegung IntelliJ IDEA) oder **Datei debuggen** führt die Datei so aus, wie [Datei ausführen](#running)
sie ausführt, mit für diesen Lauf eingeschaltetem Xdebug, und hält an Ihren Haltepunkten:

- ein **Skript** läuft mit den Argumenten, die **Datei: Mit Argumenten ausführen…** festgelegt hat;
- eine **Web-App**: Debuggen auf ihrer `index.php`, dem `artisan` von Laravel oder einer beliebigen Klassendatei
  der App startet den eingebauten Webserver von PHP, wie es *Launch Built-in
  web server* in VS Code tut. Jede Anfrage, die Sie an ihn senden, hält an Ihren Haltepunkten und ist
  ein Thread der Sitzung. Stoppen beendet den Server;
- eine **PHPUnit-Testdatei** führt ihre Tests aus. **Test an Cursorposition debuggen** führt nur den
  Test aus, in dem der Cursor steht: eine Methode namens `test…` oder eine, die mit `#[Test]` oder
  `@test` markiert ist. An anderer Stelle in der Datei laufen alle ihre Tests.

Die Ausgabe des Programms erreicht die Debug-Konsole. Die [Ausnahme-Haltepunkte](/docs/debugging-breakpoints#exception-breakpoints) von PHP
(Ausnahmen, Fehler, Warnungen, Hinweise, Veraltungen oder alles) sind standardmäßig
aus.

PHP hat kein An Prozess anhängen: Xdebug verbindet sich mit einem Debugger, der darauf
wartet. **Debuggen: Auf Xdebug warten** (`debug.listenXdebug`, auch unter **Ausführen ▸ Starten und
Anhängen**) lässt PHP Debug auf dem Port von Xdebug, 9003, warten, ohne eine
launch.json. PHP, das Sie selbst starten, hält dann an Ihren Haltepunkten: eine Anfrage
an Ihren eigenen Webserver oder ein Skript, das mit gesetztem `XDEBUG_SESSION` läuft, sofern Xdebug
so eingestellt ist, dass es sich verbindet (`xdebug.mode=debug`, mit `xdebug.start_with_request=yes`
oder einem Auslöser). Die Sitzung wartet, bis Sie sie stoppen. Eine
`php`-Konfiguration in [launch.json](/docs/debugging-sessions#launchjson-configurations) ohne
`program`, *Listen for Xdebug* in VS Code, tut dasselbe mit ihrem eigenen Port und ihren
Pfadzuordnungen.

## Xdebug und PHP Debug installieren

PHP braucht die installierte Xdebug-Erweiterung (unter Debian und Ubuntu das Paket
`php-xdebug`), und der Adapter läuft auf Node.js 20.18 oder neuer. Editora
findet PHP Debug so, wie es auf der Karte **PHP (Xdebug)** unter **Einstellungen → Debuggen** festgelegt ist
(seine `phpDebug.js` oder der Ordner der entpackten Erweiterung), sonst in seiner eigenen
Installation, sonst in der PHP-Debug-Erweiterung von VS Code (`xdebug.php-debug`). **Installieren…** auf der Karte
lädt PHP Debug 1.40.2 herunter. Editora installiert weder PHP noch Xdebug.

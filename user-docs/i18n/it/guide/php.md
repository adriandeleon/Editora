---
title: PHP
description: "Eseguire script PHP, app web e test PHPUnit, e fare il debug di PHP con Xdebug."
source: 2d13f55a6449
---

PHP riceve l'intelligenza del codice da `phpactor`, esegue dal margine script, app web e test PHPUnit,
e fa il debug con Xdebug.

## Language server

Il language server di PHP è `phpactor`. Editora lo trova nel PATH o lo installa
per te; vedi [language server](/docs/lsp#servers-are-auto-detected-never-bundled).

## Esecuzione

<a id="running-php-files"></a>*Esegui file* (`file.run`: `C-c r` nella mappatura dei tasti Emacs, Ctrl+Shift+B (⌘⇧B su macOS) in VS Code) su un file PHP lo esegue in base a ciò che
è:

- uno **script** viene eseguito come `php file` nella sua cartella;
- l'**`index.php`** di un'app web viene servito dal web server integrato di PHP sulla sua
  cartella: `php -S 127.0.0.1:8000 -t public`. Viene usata la prima porta libera da 8000,
  e l'indirizzo compare nella console Esecuzione, pronto da cliccare;
- l'`artisan` o il `public/index.php` di un'app **Laravel** viene servito come
  lo serve `php artisan serve`: il server integrato in `public/`, con il
  router di Laravel. Esegui prima `composer install`: il router è in `vendor/`;
- un **file di test PHPUnit** (`…Test.php` con una classe `TestCase`) esegue i suoi test
  con il PHPUnit del progetto (`vendor/bin/phpunit`, altrimenti `phpunit` nel tuo
  PATH), nella cartella del suo `phpunit.xml` o `composer.json`.

**Debug del file** fa lo stesso con Xdebug (vedi
[Debug di PHP](#debugging)). Usato in un file di classe di un'app web, Debug
serve l'app di cui quel file fa parte.

![shelf.php nell'editor, la finestra strumenti Struttura che elenca la classe Item e le funzioni checkout e parseQuantity con i loro tipi di ritorno, e la finestra strumenti Esecuzione con l'output dello script e Process finished with exit code 0](/screenshots/docs/lang-php.png "Uno script PHP eseguito con Esegui file.")

## Test

**Esegui il test al cursore** (`test.runAtCaret`) in un file di test PHPUnit esegue solo il
test in cui si trova il cursore (`--filter`): un metodo chiamato `test…`, o marcato `#[Test]`
o `@test`. Altrove nel file vengono eseguiti tutti i suoi test. I risultati riempiono
[Risultati dei test](/docs/test-runner).

## Debug

Il debug di PHP si fa con [Xdebug](https://xdebug.org), tramite PHP Debug
(vscode-php-debug), l'adattatore che usa VS Code. **Debug: Avvia / Continua**
(`debug.start`: `C-c C-d d` nella mappatura dei tasti Emacs, F5 nelle mappature dei tasti VS Code, CUA e
Sublime Text, Shift+F9 (⌃D su macOS) nella mappatura dei tasti IntelliJ IDEA) o **Debug del file** esegue il file come lo esegue [Esegui file](#running),
con Xdebug attivato per quell'esecuzione, e si ferma ai tuoi breakpoint:

- uno **script** viene eseguito con gli argomenti impostati da **File: Esegui con argomenti…**;
- un'**app web**: Debug sul suo `index.php`, sull'`artisan` di Laravel o su qualsiasi file di classe
  dell'app avvia il web server integrato di PHP, come fa *Launch Built-in
  web server* di VS Code. Ogni richiesta che gli invii si ferma ai tuoi breakpoint ed è
  un thread della sessione. Interrompi chiude il server;
- un **file di test PHPUnit** esegue i suoi test. **Esegui il debug del test al cursore** esegue solo il
  test in cui si trova il cursore: un metodo chiamato `test…`, o marcato `#[Test]` o
  `@test`. Altrove nel file vengono eseguiti tutti i suoi test.

L'output del programma arriva nella console Debug. I [breakpoint di eccezione](/docs/debugging-breakpoints#exception-breakpoints) di PHP
(eccezioni, errori, warning, notice, deprecazioni, o tutto) sono disattivati per
impostazione predefinita.

PHP non ha Collega a un processo: Xdebug si connette a un debugger che resta in ascolto.
**Debug: Ascolta Xdebug** (`debug.listenXdebug`, anche in **Esegui ▸ Avvia e
collega**) mette PHP Debug in ascolto sulla porta di Xdebug, 9003, senza un
launch.json. Il PHP che avvii tu si ferma quindi ai tuoi breakpoint: una richiesta
al tuo web server, o uno script eseguito con `XDEBUG_SESSION` impostata, quando Xdebug
è configurato per connettersi (`xdebug.mode=debug`, con `xdebug.start_with_request=yes`
o un trigger). La sessione resta in ascolto finché non la interrompi. Una
configurazione `php` di [launch.json](/docs/debugging-sessions#launchjson-configurations) senza un
`program`, il *Listen for Xdebug* di VS Code, fa lo stesso con la propria porta e le proprie
mappature dei percorsi.

## Installare Xdebug e PHP Debug

PHP richiede l'estensione Xdebug installata (su Debian e Ubuntu, il pacchetto
`php-xdebug`), e l'adattatore gira su Node.js 20.18 o successivo. Editora
trova PHP Debug come impostato nella scheda **PHP (Xdebug)** di **Impostazioni → Debug**
(il suo `phpDebug.js`, o la cartella dell'estensione decompressa), altrimenti nella propria
installazione, altrimenti nell'estensione PHP Debug di VS Code (`xdebug.php-debug`). Il pulsante
**Installa…** della scheda scarica PHP Debug 1.40.2. Editora non installa PHP né Xdebug.

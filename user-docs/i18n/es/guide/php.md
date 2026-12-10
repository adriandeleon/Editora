---
title: "PHP"
description: "Ejecutar scripts de PHP, aplicaciones web y pruebas de PHPUnit, y depurar PHP con Xdebug."
source: 2d13f55a6449
---

PHP obtiene la inteligencia de código de `phpactor`, ejecuta scripts, aplicaciones web y pruebas de PHPUnit
desde el margen, y depura con Xdebug.

## Servidor de lenguaje

El servidor de lenguaje de PHP es `phpactor`. Editora lo encuentra en el PATH o lo instala
por ti; consulta [servidores de lenguaje](/docs/lsp#servers-are-auto-detected-never-bundled).

## Ejecutar

<a id="running-php-files"></a>*Ejecutar archivo* (`file.run`: `C-c r` en el mapa de teclado Emacs, Ctrl+Shift+B (⌘⇧B en macOS) en VS Code) en un archivo PHP ejecuta lo que
es:

- un **script** se ejecuta como `php file` en su carpeta;
- el **`index.php`** de una aplicación web lo sirve el servidor web integrado de PHP sobre su
  carpeta: `php -S 127.0.0.1:8000 -t public`. Se usa el primer puerto libre a partir de 8000,
  y la dirección aparece en la consola de Ejecutar, lista para hacer clic;
- el `artisan` o el `public/index.php` de una aplicación **Laravel** se sirve como lo
  sirve `php artisan serve`: el servidor integrado en `public/`, con el
  enrutador de Laravel. Ejecuta antes `composer install`: el enrutador está en `vendor/`;
- un **archivo de prueba de PHPUnit** (`…Test.php` con una clase `TestCase`) ejecuta sus pruebas
  con el PHPUnit del proyecto (`vendor/bin/phpunit`, o si no, `phpunit` de tu
  PATH), en la carpeta de su `phpunit.xml` o `composer.json`.

**Depurar archivo** hace lo mismo con Xdebug (consulta
[Depurar PHP](#debugging)). Pulsado en un archivo de clase de una aplicación web, Depurar
sirve la aplicación de la que forma parte ese archivo.

![shelf.php en el editor, la ventana de herramientas Estructura con la clase Item y las funciones checkout y parseQuantity con sus tipos de retorno, y la ventana de herramientas Ejecutar con la salida del script y Process finished with exit code 0](/screenshots/docs/lang-php.png "Un script de PHP ejecutado con Ejecutar archivo.")

## Pruebas

**Ejecutar prueba en el cursor** (`test.runAtCaret`) en un archivo de prueba de PHPUnit ejecuta solo la
prueba en la que está el cursor (`--filter`): un método llamado `test…`, o marcado con `#[Test]`
o `@test`. En el resto del archivo, se ejecutan todas sus pruebas. Los resultados llenan
[Resultados de pruebas](/docs/test-runner).

## Depuración

PHP se depura con [Xdebug](https://xdebug.org), a través de PHP Debug
(vscode-php-debug), el adaptador que usa VS Code. **Depurar: Iniciar / Continuar**
(`debug.start`: `C-c C-d d` en el mapa de teclado Emacs, F5 en los mapas de teclado VS Code, CUA y
Sublime Text, Shift+F9 (⌃D en macOS) en el mapa de teclado IntelliJ IDEA) o **Depurar archivo** ejecuta el archivo como lo ejecuta [Ejecutar archivo](#running),
con Xdebug activado para esa ejecución, y se detiene en tus puntos de interrupción:

- un **script** se ejecuta con los argumentos establecidos con **Archivo: Ejecutar con argumentos…**;
- una **aplicación web**: Depurar en su `index.php`, en el `artisan` de Laravel o en cualquier archivo de clase
  de la aplicación arranca el servidor web integrado de PHP, como hace *Launch Built-in
  web server* de VS Code. Cada petición que le envías se detiene en tus puntos de interrupción y es
  un hilo de la sesión. Detener termina el servidor;
- un **archivo de prueba de PHPUnit** ejecuta sus pruebas. **Depurar prueba en el cursor** ejecuta solo la
  prueba en la que está el cursor: un método llamado `test…`, o marcado con `#[Test]` o
  `@test`. En el resto del archivo, se ejecutan todas sus pruebas.

La salida del programa llega a la consola de Depurar. Los [puntos de interrupción de excepción](/docs/debugging-breakpoints#exception-breakpoints) de PHP
(excepciones, errores, advertencias, avisos, obsolescencias, o todo) están desactivados de
forma predeterminada.

PHP no tiene Adjuntar a un proceso: Xdebug se conecta a un depurador que lo está
esperando. **Depurar: Escuchar a Xdebug** (`debug.listenXdebug`, también en **Ejecutar ▸ Iniciar y
conectar**) pone a PHP Debug a escuchar en el puerto de Xdebug, 9003, sin un
launch.json. El PHP que arrancas tú mismo se detiene entonces en tus puntos de interrupción: una petición
a tu propio servidor web, o un script ejecutado con `XDEBUG_SESSION` definida, cuando Xdebug
está configurado para conectarse (`xdebug.mode=debug`, con `xdebug.start_with_request=yes`
o un disparador). La sesión escucha hasta que la detienes. Una
configuración `php` de [launch.json](/docs/debugging-sessions#launchjson-configurations) sin un
`program`, el *Listen for Xdebug* de VS Code, hace lo mismo con su propio puerto y sus
asignaciones de rutas.

## Instalar Xdebug y PHP Debug

PHP necesita instalada la extensión Xdebug (en Debian y Ubuntu, el paquete
`php-xdebug`), y el adaptador se ejecuta con Node.js 20.18 o posterior. Editora
encuentra PHP Debug como se indica en la tarjeta **PHP (Xdebug)** de **Ajustes → Depuración**
(su `phpDebug.js`, o la carpeta de la extensión desempaquetada); si no, en su propia
instalación; y si no, en la extensión PHP Debug de VS Code (`xdebug.php-debug`). El botón
**Instalar…** de la tarjeta descarga PHP Debug 1.40.2. Editora no instala PHP ni Xdebug.

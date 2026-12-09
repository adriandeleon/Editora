---
title: Ruby
description: "Ejecutar archivos de Ruby, RSpec, Minitest y Rails, y depurar Ruby."
source: 00a556192a3c
---

Ruby obtiene la inteligencia de código de `ruby-lsp`, ejecuta scripts, pruebas y aplicaciones web
desde el margen, y depura con rdbg.

## Servidor de lenguaje

El servidor de lenguaje de Ruby es `ruby-lsp`. Editora lo encuentra en el PATH o lo instala
por ti; consulta [Servidores de lenguaje (LSP)](/docs/lsp#servers-are-auto-detected-never-bundled).

Solo arranca en una [carpeta de confianza](/docs/trusted-folders): carga
todos los complementos de Ruby LSP (`ruby_lsp/**/addon.rb`) de la carpeta y ejecuta Bundler sobre
el `Gemfile` del proyecto, ambos código de la carpeta. Un archivo de Ruby en una carpeta en la que no
has confiado lo dice, con **Confiar en la carpeta**.

## Ejecución

<a id="running-ruby-files"></a>*Ejecutar archivo* (`file.run`: `C-c r` en el mapa de teclado de Emacs, Ctrl+Shift+B (⌘⇧B en macOS) en el de VS Code) en un archivo de Ruby ejecuta lo que es, en la carpeta del proyecto (la más cercana
con un `Gemfile`) y con `bundle exec` una vez instalado el bundle:

- un archivo de **RSpec** (`…_spec.rb`) ejecuta `rspec` sobre él;
- un archivo de **Minitest** (`…_test.rb`, `test_….rb`) ejecuta `bin/rails test` sobre él
  en una aplicación Rails o, si no, `ruby -Itest` sobre él;
- el `config.ru` o el `bin/rails` de una aplicación **Rails** arranca el servidor de desarrollo
  de la aplicación, `bin/rails server`, en el primer puerto libre a partir del 3000;
- otra aplicación **Rack** (Sinatra, Roda, una aplicación Rack a secas: un `config.ru` en la
  carpeta del proyecto) arranca su servidor, `rackup`, en el primer puerto libre a partir del
  9292, desde su `config.ru`, un archivo de Ruby en la raíz del proyecto (como el
  `app.rb` de Sinatra) o un archivo bajo `app/` o `config/`;
- cualquier otro archivo con código propio se ejecuta como `ruby file`. Un archivo que solo tiene clases,
  módulos y métodos no recibe ▶.

Un servidor escucha en `127.0.0.1`, y la barra de estado nombra su dirección, por
ejemplo *Sirviendo http://127.0.0.1:3000*.

**Depurar archivo** hace lo mismo bajo el depurador (consulta
[Depurar Ruby](#debugging)). Si lo pulsas en cualquier archivo bajo el `app/` o el `config/` de una
aplicación Rails, como un controlador, o en el `app.rb` de una aplicación Rack, Depurar
sirve la aplicación.

![shelf.rb del ejemplo de Ruby en el editor, un marcador de ejecución en la línea 1, la ventana de herramientas Estructura listando sus métodos checkout y parse_quantity, y debajo la ventana de herramientas Ejecutar con la salida del script y Proceso finalizado con código de salida 0](/screenshots/docs/lang-ruby.png "Ejecutar archivo en un script de Ruby: la salida va al panel Ejecutar.")

## Pruebas

**Ejecutar prueba en el cursor** (`test.runAtCaret`) en un archivo de RSpec o Minitest ejecuta
solo la prueba del cursor: en RSpec, el ejemplo o el grupo de esa línea
(`rspec file:line`); en una aplicación Rails, la prueba de esa línea
(`bin/rails test file:line`); y en Minitest a secas, el `def test_…` o el
`test "…"` en el que está el cursor (`-n test_name`). Ejecutar archivo ejecuta el archivo entero. Los
resultados llenan [Resultados de pruebas](/docs/test-runner).

## Depuración

Ruby se depura con rdbg, el depurador de la gema `debug` de Ruby, que incluyen Ruby 3.1
y posteriores. **Depurar: Iniciar / Continuar** (`debug.start`: `C-c C-d d` en
el mapa de teclado de Emacs, F5 en los de VS Code, CUA y Sublime Text, Shift+F9 (⌃D en macOS) en el de IntelliJ IDEA) o **Depurar
archivo** ejecuta el archivo con rdbg como lo ejecuta [Ejecutar archivo](#running), y se detiene en
tus puntos de interrupción:

- un **script** se ejecuta con `ruby` y los argumentos configurados con **Archivo: Ejecutar con
  argumentos…**;
- un archivo de **RSpec** o **Minitest** ejecuta sus pruebas. **Depurar prueba en el cursor**
  ejecuta solo la prueba del cursor: en RSpec, el ejemplo o el grupo de esa línea
  (`rspec file:line`); en una aplicación Rails, la prueba de esa línea
  (`bin/rails test file:line`); y en Minitest a secas, el `def test_…` o el
  `test "…"` en el que está el cursor (`-n test_name`);
- una aplicación **Rails**: Depurar en un controlador, un modelo u otro archivo bajo `app/` o
  `config/` arranca `bin/rails server`, y cada petición que le envías se detiene en
  tus puntos de interrupción. Detener termina el servidor;
- una aplicación **Rack** como **Sinatra**: Depurar en su `app.rb` (o `config.ru`)
  arranca su servidor con `rackup`, y una petición se detiene en tus rutas de la misma
  forma.

En Ruby 4.0 y posteriores, un servidor ejecutado con `bundle exec` necesita la gema `debug`
en su `Gemfile` (`gem "debug", group: :development`; las aplicaciones Rails ya
la listan): el servidor de depuración de rdbg carga `irb`, que ya no es una gema predeterminada.
Sin ella, la consola de depuración muestra el propio mensaje de rdbg que la pide. La salida
del programa llega a la consola de depuración. Los
[puntos de interrupción de excepción](/docs/debugging-breakpoints#exception-breakpoints) de Ruby, **Ruby: any raised exception**
y **Ruby: RuntimeError**, están desactivados por defecto, como en VS Code.

## Instalar rdbg

Editora encuentra `rdbg` según lo configurado en la tarjeta **Ruby (rdbg)** de **Ajustes →
Depuración**; si no, en el PATH; y si no, en tus propias carpetas de gemas (como
`~/.local/share/gem/ruby/*/bin`). **Instalar…** en la tarjeta ejecuta
`gem install --user-install debug`, que lo pone en tu carpeta de gemas, ya que la propia
carpeta de gemas de un Ruby del sistema pertenece a root.

Una configuración `rdbg` de [launch.json](/docs/debugging-sessions#launchjson-configurations) también puede ejecutar un
script con `bundle exec`, o conectarse a un programa arrancado con `rdbg --open`.

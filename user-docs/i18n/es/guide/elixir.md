---
title: Elixir
description: "ElixirLS para la inteligencia de código y la depuración, y la ejecución de proyectos Mix, aplicaciones Phoenix y pruebas de ExUnit."
source: ebb2422c9752
---

Elixir obtiene la inteligencia de código y la depuración de ElixirLS, el servidor y el
depurador en uno, y se ejecuta con Mix.

![lib/shelf.ex en el editor, un defmodule con su moduledoc, y la ventana de herramientas Estructura listando las funciones del módulo Shelf: main, checkout, parse_quantity y las privadas parse_or y format](/screenshots/docs/lang-elixir.png "Un módulo de Elixir y su esquema en la ventana de herramientas Estructura.")

## Servidor de lenguaje

El servidor de lenguaje de Elixir es ElixirLS (consulta
[Servidores de lenguaje (LSP)](/docs/lsp#servers-are-auto-detected-never-bundled)); se
instala con el depurador, como se describe en [Instalar
ElixirLS](#installing-elixirls).

Las plantillas de Phoenix, EEx (`.html.eex`, `.leex`) y HEEx (`.heex`), son
[plantillas HTML](/docs/html) cuyo Elixir se colorea como Elixir, igual que el
Elixir dentro de los sigils `~H` y `~L` de un archivo de Elixir.

## Ejecución

*Ejecutar archivo* (`file.run`: `C-c r` en el mapa de teclado de Emacs, Ctrl+Shift+B (⌘⇧B en macOS) en el de VS Code) en un proyecto Mix (la
carpeta más cercana con un `mix.exs`) ejecuta, en la carpeta del proyecto:

- un archivo de pruebas (`…_test.exs`): `mix test` sobre él;
- otro script (`.exs`): `mix run script.exs`, con el proyecto cargado.
  Los archivos de configuración propios de Mix, como `mix.exs` y `config/*.exs`, no reciben
  ▶;
- un módulo (`.ex`): el proyecto, `mix run` (con `--no-halt` cuando su
  aplicación arranca un árbol de supervisión, que se ejecuta hasta que lo detienes);
- un módulo de una aplicación **Phoenix** (`:phoenix` entre las dependencias de
  `mix.exs`): su servidor web, `mix phx.server`, en el puerto que fija la propia
  configuración de la aplicación (4000 salvo que diga otra cosa).

Mix compila el proyecto y sus dependencias, lo que ejecuta su código, así que
Editora te pide antes [confiar en la carpeta](/docs/trusted-folders).
Un archivo fuera de un proyecto Mix se ejecuta con `elixir file`.

## Pruebas

**Ejecutar prueba en el cursor** (`test.runAtCaret`) en un archivo de pruebas ejecuta solo la prueba o el
`describe` del cursor (`mix test file:line`), y sus resultados llenan
[Resultados de pruebas](/docs/test-runner) prueba a prueba. La depuración de una prueba se
describe en [Depuración](#debugging).

## Depuración

Elixir se depura con ElixirLS (el depurador de la extensión ElixirLS de
VS Code), que ejecuta una tarea de Mix con los módulos de tu proyecto bajo el
depurador de Erlang. **Depurar: Iniciar / Continuar** (`debug.start`: `C-c C-d d` en el mapa
de teclado de Emacs, F5 en los de VS Code, CUA y Sublime Text, Shift+F9 (⌃D en macOS) en el de IntelliJ IDEA) o **Depurar archivo** en un
proyecto Mix (una carpeta con un `mix.exs`):

- en un archivo de pruebas (`…_test.exs`) ejecuta `mix test` sobre él. **Depurar prueba en el cursor**
  (`test.debugAtCaret`) ejecuta solo la prueba o el `describe` del cursor
  (`mix test file:line`);
- en otro script (`.exs`) lo ejecuta con el proyecto cargado,
  `mix run script.exs`;
- en un módulo (`.ex`) ejecuta el proyecto, `mix run` (con `--no-halt` cuando su
  aplicación arranca un árbol de supervisión, que se ejecuta hasta que lo detienes);
- en un módulo de una aplicación **Phoenix** ejecuta su servidor web, `mix phx.server`: abre
  una página en el navegador, y un punto de interrupción en un controlador, un LiveView o un plug
  se detiene mientras esa petición espera. El servidor se ejecuta hasta que pulsas **Detener**.

Los puntos de interrupción se detienen en los módulos y las pruebas de tu proyecto, con sus variables.
ElixirLS solo ejecuta tareas de Mix, así que un script fuera de un proyecto Mix no se depura:
Editora lo dice, y *Ejecutar archivo* lo ejecuta con `elixir`. Depurar hace la misma
pregunta de confianza que Ejecutar archivo. La primera depuración de un proyecto compila antes el proyecto y
sus dependencias, lo que puede tardar un minuto o más; la salida del compilador
aparece mientras tanto en la consola de depuración. Si lo pulsas mientras el servidor de lenguaje de Elixir
aún está arrancando, Depurar espera antes a que arranque (la barra de estado lo dice): ambos arrancan
desde la misma instalación de ElixirLS, y el depurador de ElixirLS falla cuando arranca
a la vez. En un equipo cargado, el depurador de ElixirLS a veces se detiene mientras
arranca, antes de que se ejecute tu programa (una condición de carrera del propio ElixirLS): Editora lo arranca
de nuevo una vez, y la consola de depuración lo dice.

## Instalar ElixirLS

Editora encuentra ElixirLS según lo configurado en la tarjeta **Elixir (ElixirLS)** de **Ajustes →
Depuración** (su `debug_adapter.sh`, o la carpeta de la versión descomprimida); si no, en
su propia instalación; y si no, en la extensión ElixirLS de VS Code. **Instalar…** en la tarjeta
descarga ElixirLS 0.31.1, que también es el
[servidor de lenguaje](/docs/lsp) de Elixir. ElixirLS necesita Elixir y Erlang en tu `PATH`;
su primer arranque lo compila, lo que tarda uno o dos minutos. Debian y Ubuntu
dividen Erlang en paquetes: el depurador necesita `erlang-debugger`, y el primer
arranque necesita `erlang-dev` (`sudo apt install erlang-dev erlang-debugger`).

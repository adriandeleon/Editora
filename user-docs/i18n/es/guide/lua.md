---
title: Lua
description: "Inteligencia de código de Lua con lua-language-server, y depuración con Local Lua Debugger."
source: 887508a09ea9
---

Lua obtiene la inteligencia de código de **lua-language-server** y la depuración de
**Local Lua Debugger**, el depurador de la extensión Local Lua Debugger de VS Code.

![shelf.lua en el editor y la ventana de herramientas Estructura listando sus funciones locales item, checkout y parse_quantity, con la línea en la que empieza cada una](/screenshots/docs/lang-lua.png "Un script de Lua y su esquema en la ventana de herramientas Estructura.")

## Servidor de lenguaje

<a id="code-intelligence"></a>`lua-language-server` es el [servidor de lenguaje](/docs/lsp) de Lua: diagnósticos,
autocompletado, información emergente, ir a la definición, referencias, renombrar y símbolos del documento.
Editora lo encuentra en tu `PATH`, o en el comando configurado en la tarjeta Lua de
**Ajustes → LSP**; **Instalar…** en la tarjeta descarga su versión
para tu sistema en tu carpeta de configuración
(consulta [Instalación con un clic](/docs/lsp#one-click-install)).

## Ejecución

Un archivo de Lua no tiene ▶ ni Ejecutar archivo. Ejecuta un script con el depurador con
**Depurar: Iniciar / Continuar** (consulta [Depuración](#debugging)), o con `lua` en el
[Terminal](/docs/terminal).

## Depuración

**Depurar: Iniciar / Continuar** (`debug.start`: `C-c C-d d` en el mapa de teclado de Emacs,
F5 en los de VS Code, CUA y Sublime Text, Shift+F9 (⌃D en macOS) en el de IntelliJ IDEA) en un script
`.lua` lo depura, en su carpeta, con los argumentos configurados con **Archivo: Ejecutar con argumentos…**:

- **Puntos de interrupción**, con condiciones.
- **Paso a paso** y la **pila de llamadas**.
- **Variables**: las locales del marco, los upvalues y las globales. **Establecer valor**
  cambia una variable.
- Las **Inspecciones**, la información emergente y la consola de depuración evalúan una expresión en el
  marco detenido.
- Un error que se lanza **detiene** el programa donde se lanzó.
- **La salida del script** aparece en la consola de depuración.

El script se ejecuta con el `lua` de tu `PATH`; si no hay ninguno, Editora toma el
primero de `lua5.4`, `lua5.3`, `luajit`, `lua5.2` y `lua5.1` que encuentre.

Una configuración de **launch.json** de tipo `lua-local` con `request: launch`
también funciona, como en VS Code: su `program` nombra el intérprete `lua` y
el `file` que ejecutar, con sus `args` y su `cwd`. Local Lua Debugger solo lanza
scripts, así que no se admite un attach de `lua-local`.

## Instalar Local Lua Debugger

Editora encuentra el `debugAdapter.js` de Local Lua Debugger:

- en la ruta configurada en la tarjeta **Lua (local-lua-debugger)** de
  **Ajustes → Depuración** (el archivo o su carpeta);
- si no, en la propia instalación de Editora, que descarga **Instalar…** en la tarjeta
  (Local Lua Debugger 0.3.3, comprobado con su SHA-256);
- si no, en la extensión Local Lua Debugger de VS Code
  (`tomblind.local-lua-debugger-vscode`).

El depurador se ejecuta con **Node.js**, que debe estar en tu `PATH`. El interruptor
**Activar la depuración de Lua** de la tarjeta desactiva y activa la depuración de Lua, y
[Doctor](/docs/doctor) tiene una fila para él.

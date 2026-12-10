---
title: Adaptadores de depuración y depuración remota
description: "Instalar el adaptador de depuración de cada lenguaje, añadir un depurador propio y depurar en un host remoto, en un contenedor o en WSL."
source: d94fc307fdb8
---

Forma parte de [Depuración](/docs/debugging), que explica cómo iniciar una sesión, describe la ventana Depurar y lista todos los comandos del depurador.

De dónde sale cada depurador, cómo añadir uno propio y cómo depurar un
programa en otra máquina, en un contenedor o en WSL.

## Instalar adaptadores

Los adaptadores no vienen incluidos. Las tarjetas de la mayoría de los lenguajes en **Ajustes → Depuración**
tienen un botón **Instalar…** que descarga lo que falta en tu carpeta de configuración:
para Java y Python, el adaptador junto con su servidor de lenguaje. Las mismas
instalaciones son tres comandos de la paleta:

| Comando | Instala | Necesita |
| --- | --- | --- |
| **Instalar: Compatibilidad con Java** (`install.javaSupport`) | jdtls y el plugin java-debug de Microsoft | `tar`, y un JDK para ejecutar `jdtls` |
| **Instalar: Compatibilidad con Python (Pyright, debugpy)** (`install.pythonSupport`) | Pyright y debugpy | Python con `pip` para debugpy; Node.js con `npm` para Pyright |
| **Instalar: Soporte del lenguaje TypeScript / JavaScript (Node.js)** (`install.jsSupport`) | `typescript-language-server` 5.3.0 con TypeScript 5.9.3, y vscode-js-debug v1.117.0 | Node.js con `npm`, y `tar` |

Las tarjetas de Java y Python de la página **Ajustes → Depuración** tienen el mismo
botón **Instalar…**; el **Instalar…** de la tarjeta de JavaScript solo instala
vscode-js-debug. El **Instalar…** de la tarjeta **Go (Delve)** ejecuta `go install` para
Delve, el de la tarjeta **Rust, C y C++ (CodeLLDB)** descarga CodeLLDB, el de la tarjeta **C#
(netcoredbg)** descarga netcoredbg, el de la tarjeta **Ruby (rdbg)** ejecuta
`gem install` para la gema debug, el de la tarjeta **PHP (Xdebug)** descarga PHP
Debug, el de la tarjeta **Bash (bashdb)** descarga Bash Debug con su propio bashdb, el de la
tarjeta **Lua (local-lua-debugger)** descarga Local Lua Debugger, el de la tarjeta
**Firefox (vscode-firefox-debug)** descarga vscode-firefox-debug, y
el de la tarjeta **Elixir (ElixirLS)** descarga ElixirLS. El depurador de Dart viene con
el SDK de Dart, y el de PowerShell (PowerShell Editor Services) lo instalas
tú, así que esas dos tarjetas no tienen Instalar…. Consulta
[Depurar Go](/docs/go#debugging), [Depurar Rust](/docs/rust#debugging),
[Depurar C#](/docs/csharp#debugging), [Depurar Ruby](/docs/ruby#debugging),
[Depurar PHP](/docs/php#debugging), [Depurar Bash](/docs/shell#debugging),
[Depurar Lua](/docs/lua#debugging), [Depurar Dart](/docs/dart#debugging),
[Depurar en Firefox](/docs/javascript-typescript#debugging-in-a-browser),
[Depurar Elixir](/docs/elixir#debugging) y
[Depurar PowerShell](/docs/powershell#debugging). Una instalación solo descarga lo que falta. Cuando falta el
entorno de ejecución de una herramienta, las demás se instalan igualmente y la barra de estado nombra la
que espera (debugpy se instala sin Node.js, por ejemplo). Cuando Python no tiene
`pip`, el error lo dice. Si un depurador se instala con la depuración desactivada, la
barra de estado dice dónde activarla.

Editora no instala esos entornos de ejecución por ti. Un servidor o adaptador descargado
se comprueba con un SHA-256 fijado o con el que publica su editor (Open VSX
para el plugin java-debug), y uno que no coincide no se instala. Se
desempaqueta junto a la versión instalada y solo la sustituye cuando está
completo, así que una instalación fallida deja en su sitio la que funciona.

Para instalar un adaptador a mano, el repositorio de Editora tiene un script
auxiliar para cada uno:

- **Java**: el plugin java-debug de Microsoft (añadido sobre `jdtls`),
  `scripts/install-java-debug.sh`. Si tu distribución de `jdtls` ya incluye
  y carga java-debug por sí misma (la de Homebrew lo hace), Editora lo detecta y no necesita
  una segunda copia.
- **Python**: `debugpy`, `scripts/install-debugpy.sh`.
- **JavaScript**: vscode-js-debug, `scripts/install-js-debug.sh`.

**Ajustes → Depuración** muestra la tarjeta de un lenguaje a la vez: elígelo en
**Lenguaje**, bajo **Activar la depuración (DAP)**. Las tarjetas que comparten todos los
lenguajes van a continuación. Una búsqueda en Ajustes no tiene en cuenta la elección y muestra los
ajustes coincidentes de todos los lenguajes.

La tarjeta de cada lenguaje tiene una línea **Detectado**, por ejemplo
*debugpy: encontrado (/usr/bin/python3)* (el intérprete que tiene debugpy) o
*js-debug: no encontrado*, también mientras la depuración de ese lenguaje está desactivada.
Todas las tarjetas salvo la de Python tienen además el campo de ruta del adaptador con **Examinar…** (C
y C++ usan la ruta de CodeLLDB de Rust, o la **Ruta de GDB**), y todas salvo la de
Java un interruptor que activa o desactiva la depuración de ese
lenguaje. Mientras **Activar la depuración (DAP)** está desactivado, las tarjetas aparecen atenuadas y
una nota dice que lo actives. Python no tiene ahí campo de ruta: debugpy se ejecuta con
un intérprete de Python, y el **Intérprete de Python (por defecto para Ejecutar, Depurar e
inteligencia de código)** está en la tarjeta Python de **Ajustes → LSP**, que sigue
siendo editable con la depuración desactivada. Es el Python que se usa cuando un proyecto no tiene
intérprete propio, y el que ejecuta debugpy cuando el intérprete del proyecto
no puede importarlo. Un enlace en la parte superior de la página Depuración lleva
allí.

![El selector Lenguaje de Ajustes → Depuración con Go (Delve) elegido y, debajo, la tarjeta Go (Delve): Activar la depuración de Go (Delve) activado, un campo Ruta de Delve (dlv) vacío con Examinar…, y Detectado dlv: encontrado (/home/ada/go/bin/dlv) con el botón Instalar que indica Instalado](/screenshots/docs/debug-settings-go.png "La tarjeta de Go: Delve encontrado donde lo pone go install.")

![El selector Lenguaje de Ajustes → Depuración abierto, con Java, Python, JavaScript (Node.js), Go (Delve), Rust, C y C++ (CodeLLDB), C# (netcoredbg), Ruby (rdbg), PHP (Xdebug), Bash (bashdb), Dart y Flutter, Lua (local-lua-debugger), Firefox, Elixir (ElixirLS) y PowerShell (PowerShell Editor Services), con C# elegido; detrás, la tarjeta C# (netcoredbg) con su interruptor Activar, el campo Ruta de netcoredbg y un botón Instalar…](/screenshots/docs/debug-settings-languages.png "Un lenguaje a la vez: el selector Lenguaje lista todos los lenguajes con depurador.")

## Adaptadores de depuración propios

Cualquier programa que hable el Debug Adapter Protocol puede depurar en Editora, como
`lldb-dap` o el depurador propio de un lenguaje. **Depurar: Editar los adaptadores de depuración**
(`debug.editCustomAdapters`, en **Ejecutar ▸ Depurador**) abre
`debug-adapters.json` en tu [carpeta de configuración](/docs/configuration#config-directory),
escrito con un ejemplo comentado la primera vez. Cada adaptador indica:

- `type`: el nombre con el que lo usa una configuración de launch.json. No puede ser uno de
  los tipos que Editora gestiona por sí mismo, como `lldb`, `node`, `chrome` o
  `bashdb`; para un adaptador que nombra uno de ellos, la barra de estado lo dice.
- `command`: el programa y sus argumentos, como lista.
- `transport`: cómo habla Editora con él: `stdio` (el predeterminado), `port` (Editora
  elige un puerto libre y lo pone donde el comando dice `{port}`), o `announce`
  (el adaptador imprime el puerto en el que escucha; `announce` es un patrón cuyo
  primer grupo es el puerto).
- `languages`: los tipos de archivo que F5 depura con él, como `["zig"]`.
- `name` y `adapterID`, opcionales.
- `launch`: lo que le envía F5, con las variables de VS Code rellenadas. Un adaptador
  sin él solo se inicia desde una configuración de launch.json.

```json
{
  "adapters": [
    {
      "type": "lldb-dap",
      "name": "LLDB (lldb-dap)",
      "command": ["lldb-dap"],
      "transport": "stdio",
      "languages": ["zig"],
      "launch": { "program": "${fileDirname}/${fileBasenameNoExtension}", "cwd": "${fileDirname}" }
    }
  ]
}
```

Un proyecto [de confianza](/docs/trusted-folders) puede traer los suyos en
`.editora/debug-adapters.json`; sustituyen a los tuyos del mismo tipo. Una entrada
que no se puede leer aparece nombrada en la barra de estado, y las demás siguen funcionando.

## Depurar en un host remoto

Un archivo de una [carpeta remota](/docs/remote) se depura en su host, cuando ese
host [puede ejecutar comandos](/docs/remote#allowing-a-host-to-run-commands), con
puntos de interrupción, paso a paso, variables y pila de llamadas como en un archivo local.
Los puntos de interrupción de un archivo remoto se conservan entre reconexiones. Remoto está en beta.

- **Python** ejecuta debugpy en el host, que necesita el suyo propio
  (`pip install debugpy`). El programa en sí se ejecuta como lo ejecuta allí Ejecutar: con
  el entorno virtual del proyecto en el host, o si no con el **Python para
  Ejecutar y pruebas** del host, con la raíz del proyecto y `src/` en `PYTHONPATH`. debugpy
  se ejecuta con el **Python para depurar** del host. La salida del programa llega a
  la consola de depuración, pero no puede leer allí entrada escrita.
- **JavaScript** ejecuta vscode-js-debug y `node` en el host, desde la
  carpeta del paquete del script allí, como hace Ejecutar. La salida del programa llega a la
  consola de depuración, pero no puede leer allí entrada escrita.
- **Java** en un proyecto Maven o Gradle pasa por el `jdtls` del host: Depurar,
  Depurar clase principal, Conectar (donde `localhost` es el host), Depurar prueba y una
  configuración guardada. Editora copia su plugin java-debug a
  `~/.cache/editora` en el host. Un archivo Java fuera de un proyecto se compila en
  el host para el depurador.

Las ubicaciones de los adaptadores se pueden ajustar por host en Ajustes → Remoto (**Python para
depurar**, **Depurador de JavaScript (vscode-js-debug)**, **Node.js**,
**JAR del plugin java-debug**). Los demás
lenguajes aún no se pueden depurar en un host.

Una configuración Java que se ejecuta en un [despliegue](/docs/deployments#debugging-on-a-deployment)
también se depura en su host: el programa se inicia allí y el depurador se conecta
a través de un túnel, con los puntos de interrupción en los archivos locales.

## Depurar en un contenedor o en WSL

Un proyecto cuyas herramientas [se ejecutan en un contenedor](/docs/remote#tools-in-a-container)
o [en una distribución de WSL](/docs/remote#tools-in-wsl-windows) se depura allí,
como en un host remoto: Python con el debugpy instalado allí (el programa con
el entorno virtual del proyecto allí, como lo usa Ejecutar), JavaScript con
vscode-js-debug y `node` allí, y Java a través del jdtls que se ejecuta allí, con
el plugin java-debug de Editora copiado en `~/.cache/editora`. Un archivo Java fuera de
un proyecto se compila allí para el depurador. El puerto del depurador dentro se
alcanza desde aquí sea cual sea la red del contenedor, mediante un relé que necesita
`nc`, `bash` o `python3` dentro (consulta
[Puertos y depuradores](/docs/remote#ports-and-debuggers)). Los contenedores y WSL
forman parte de [Remoto](/docs/remote), que está en beta.

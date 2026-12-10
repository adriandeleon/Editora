---
title: Shell & Bash
description: "El servidor de lenguaje de Bash, ShellCheck y shfmt, la ejecución de scripts de shell y la depuración de Bash."
source: b5d240838eca
---

Los scripts de shell obtienen la inteligencia de código de `bash-language-server` con ShellCheck y shfmt, se ejecutan desde el margen, y los scripts de Bash se depuran con bashdb. Lo que comparten todos los lenguajes está en las páginas [Servidores de lenguaje (LSP)](/docs/lsp), [Ejecutar programas](/docs/run-debug) y [Depuración](/docs/debugging).

## Servidor de lenguaje

Los scripts de shell usan **bash-language-server** (`bash-language-server start`).
Atiende los archivos `.sh`, `.bash`, `.zsh`, `.ksh`, `.mksh`, `.command` y `.bats`,
los dotfiles de shell como `.bashrc` y `.profile`, los archivos cuyo shebang
nombra un shell, y cualquier archivo con una línea `# shellcheck shell=bash` (o `sh`, `dash`,
`ksh`) cerca del principio, como un archivo `.inc` que se carga con source. Un `PKGBUILD` también es
un script de shell; su `pkgname`, `pkgver` y las demás variables de makepkg no se
señalan como sin usar (SC2034) ni sin asignar (SC2154).

Si los servidores de lenguaje están desactivados (Ajustes → LSP), el primer script de shell que abre una ventana
pregunta **¿Activar la inteligencia de código para scripts de shell?** con **Activar** y
**Ahora no**, una vez por ventana, como la [oferta de Python](/docs/python#language-server).

Los archivos de arranque de zsh (`.zshrc`, `.zshenv`, `.zprofile`, `.zlogin`, `.zlogout`)
no se abren en el servidor de Bash. ShellCheck no tiene modo zsh y señalaría
errores en zsh válido, así que estos archivos reciben resaltado y plegado pero ningún
servidor de lenguaje. Un script de zsh (un archivo `.zsh`, un shebang de zsh o una
línea `# shellcheck shell=zsh`) se queda en el servidor para el autocompletado, la información emergente y
los símbolos, pero nada lo analiza: el error "only supports sh/bash" de ShellCheck se
oculta, y el contador de problemas dice **Sin comprobar: ShellCheck no tiene modo
zsh**.

Los scripts fuera de cualquier repositorio Git (en `~/bin`, `/etc` o una carpeta suelta)
comparten un servidor de Bash por ventana, que no lee otros scripts en
segundo plano.

### Instalar el servidor de Bash

**Instalar** en el aviso, en Ajustes → LSP o en Doctor instala
bash-language-server **5.8.1** con npm, la versión con la que se prueba Editora,
junto con ShellCheck y shfmt cuando faltan. Necesita **Node.js
20 o posterior**; con un Node.js más antiguo la instalación se detiene y dice qué versión
encontró. La fila **Bash / Shell** de Doctor muestra la versión instalada y avisa,
con **Actualizar**, cuando es anterior a la 5.7. Un comando de Bash configurado en Ajustes
que no se encuentra recibe un aviso que abre Ajustes en lugar de una instalación.

bash-language-server es un programa de Node.js. Cuando Editora arranca donde `node`
no está en el `PATH` (desde un lanzador del escritorio, sin la configuración de nvm), el servidor
no puede arrancar: Doctor dice que el servidor necesita Node.js, y su botón **Reiniciar servidores
de lenguaje** lo vuelve a intentar en cuanto eso se arregla.

### ShellCheck y shfmt

El servidor de Bash encuentra problemas con **ShellCheck** y formatea con **shfmt**.
Sin ShellCheck, un script no recibe diagnósticos; sin shfmt, **Formatear
documento** no cambia nada. Editora muestra si está cada uno:

- La tarjeta **Bash / Shell** de **Ajustes → LSP** tiene un campo de comando y una
  línea Detectado para cada uno, por ejemplo *ShellCheck: encontrado (/usr/bin/shellcheck)*
  o *shfmt: no encontrado*.
- [Doctor](/docs/doctor) tiene una fila **ShellCheck** y otra **shfmt**
  bajo el servidor Bash / Shell.
- Abrir un script cuando el servidor está instalado pero ShellCheck o shfmt no lo están
  muestra un aviso que dice lo que se pierde (*ShellCheck y shfmt no están
  instalados — los scripts de shell no muestran problemas ni se pueden formatear.*) con **Instalar**
  y **Ahora no**. Ahora no vale para la ventana. Formatear documento sin shfmt
  dice que no se encontró shfmt.

Para instalarlos, usa el botón **Instalar…** junto a cualquiera de las dos líneas en Ajustes,
el botón Instalar… de Doctor, o **Instalar: ShellCheck y shfmt**
(`install.shellTools`) en la paleta, que instala el que falte.
Editora descarga la versión oficial para tu sistema (ShellCheck 0.11.0 y
shfmt 3.14.1, para Linux x64 y arm64, macOS Intel y Apple silicon, y
Windows x64). Comprueba cada descarga con un hash SHA-256 incorporado en
Editora y rechaza la que no coincide, así que nunca se instala nada desde un
archivo modificado o dañado. Los programas van a `plugins/tools` en tu carpeta
de configuración.

Los campos **Comando de ShellCheck** y **Comando de shfmt** de la tarjeta Bash eligen
qué copia ejecuta el servidor. Vacíos, usan la copia que instaló Editora
o, si no, el programa con ese nombre de tu `PATH`. Una ruta que escribas siempre gana.
En un [host remoto](/docs/lsp#language-servers-on-a-remote-host), en un contenedor y en
WSL, ShellCheck y shfmt son los que encuentra el `PATH` de ese lado.

![shelf.sh con los hallazgos de ShellCheck subrayados y la ventana Problemas listando tres de ellos con sus códigos: item appears unused (SC2034), missing_variable is referenced but not assigned (SC2154) y Double quote to prevent globbing and word splitting (SC2086)](/screenshots/docs/shell-shellcheck.png "Hallazgos de ShellCheck del servidor de Bash, subrayados en el script y listados en Problemas.")

### Opciones del servidor de Bash

La tarjeta Bash / Shell también contiene los ajustes propios del servidor:

| Ajuste | Qué hace |
| --- | --- |
| Analizar con ShellCheck | Activado por defecto. Desactivado: los scripts no reciben problemas de ShellCheck y Editora deja de decir que falta ShellCheck; el autocompletado, la información emergente y la navegación siguen funcionando |
| Formatear con shfmt | Activado por defecto. Desactivado: Formatear documento deja los scripts como están y Editora deja de decir que falta shfmt |
| Argumentos de ShellCheck | Se añaden a cada ejecución de ShellCheck, por ejemplo `--severity=warning` para ocultar notas y sugerencias de estilo o `--exclude=SC2034`. Entrecomilla un argumento que contenga espacios. Los archivos cargados con source ya se siguen, así que `-x` no hace falta |
| Explicar las líneas source que el servidor no puede seguir | Activado por defecto. Una línea `source` cuya ruta se calcula, como `source "$(dirname "$0")/lib.sh"` o `source "${BASH_SOURCE%/*}/lib.sh"`, recibe una pista. Añade `# shellcheck source=lib.sh` encima, e Ir a la definición, la información emergente y el autocompletado llegan a ese archivo |
| Dialecto de shfmt | La sintaxis de shell que lee Formatear documento: Automático (según el shebang), Bash, POSIX sh, mksh o Bats |
| Sangrar las ramas de case, Poner && y \|\| al principio de la línea, Llave de apertura de una función en su propia línea, Espacio tras las redirecciones, Simplificar el código al formatear, Mantener la alineación en columnas | Los interruptores de estilo de shfmt, todos desactivados por defecto |
| Ignorar las opciones de shfmt de .editorconfig | Si un `.editorconfig` fija **cualquier** propiedad de shfmt (como `switch_case_indent`), todas las opciones de arriba, dialecto incluido, se ignoran para ese archivo salvo que esto esté activado |
| Scripts leídos en segundo plano | Cuántos scripts del espacio de trabajo lee el servidor para Ir al símbolo y el autocompletado entre archivos (500 por defecto; 0 lo desactiva) |
| Símbolos de todos los scripts del espacio de trabajo | Completar, buscar y renombrar funciones y variables de todos los scripts, no solo de los cargados con source |
| Servidor de explainshell | La dirección de un servidor de [explainshell](https://github.com/idank/explainshell), para la ayuda emergente sobre las opciones de un comando. La información emergente le envía la **línea de comandos entera** bajo el cursor, incluida cualquier contraseña o token que contenga. Usa `https://`; `http://` sin cifrar solo se acepta para este equipo (`localhost`). Una información emergente que espera más de 5 segundos se rinde con *explainshell no respondió*. Vacío (el valor predeterminado) lo desactiva |

Un proyecto puede fijar las mismas opciones para todos los que lo abran, con un objeto
`bashIde` en su `.editora/settings.json` (consulta
[Sustituciones por proyecto](/docs/lsp#per-project-overrides)). Usa los nombres de clave
propios del servidor, los mismos que usa la extensión Bash IDE de VS Code:

```json
{
  "bashIde": {
    "shellcheckArguments": ["--severity=warning"],
    "backgroundAnalysisMaxFiles": 2000,
    "globPattern": "**/*@(.sh|.bash|.inc)",
    "shfmt": { "caseIndent": true, "languageDialect": "bash" }
  }
}
```

Las claves son `shellcheckPath`, `shellcheckArguments` (una cadena o una lista),
`explainshellEndpoint`, `backgroundAnalysisMaxFiles`,
`includeAllWorkspaceSymbols`, `enableSourceErrorDiagnostics`, `globPattern`,
`logLevel`, `shellcheckExternalSources`, `backgroundAnalysisIgnore`, y un objeto
`shfmt` con `path`, `languageDialect`, `simplifyCode`,
`binaryNextLine`, `caseIndent`, `funcNextLine`, `spaceRedirects`,
`keepPadding`, `ignoreEditorconfig` y `additionalArguments`.
`shellcheckExternalSources` y `backgroundAnalysisIgnore` necesitan
bash-language-server 5.7 o posterior. Una clave que el proyecto omite conserva tu propio
ajuste, y un valor del tipo equivocado se ignora. `"shellcheckPath": ""` o
`"shfmt": {"path": ""}` desactiva esa herramienta para el proyecto.

El `bashIde` de un proyecto solo se aplica a los scripts de ese proyecto. Un script
de otra carpeta abierto en la misma ventana conserva tus propios ajustes. La
ruta de ShellCheck, la ruta de shfmt, el servidor de explainshell y cualquier clave que Editora
no conoce nombran un programa que ejecutar o un sitio al que enviar tu código, así que
solo se aplican en una carpeta de confianza, como los comandos de servidor de un proyecto; las demás
claves se aplican siempre. Cuando un proyecto sustituye opciones, la tarjeta Bash / Shell
dice cuáles.

### Formatear, renombrar y buscar referencias en scripts

- **Formatear documento** dice por qué shfmt no pudo formatear un script, con la línea:
  *No se pudo formatear: línea 5: `for` statement must end with `done`*. Un
  script `#!/bin/sh` que usa arrays o `[[ ]]` se lee como POSIX sh, y el
  mensaje sugiere cambiar el shebang a bash o configurar el dialecto de shfmt.
  El servidor no puede formatear una selección, así que Formatear selección formatea todo el
  archivo y lo dice.
- **Renombrar** funciona con tus funciones y variables, en todos los archivos que
  se cargan entre sí con source. En un comando como `echo`, `cd` o `ls` se rechaza:
  *echo es un comando, no una función ni una variable definida en tus scripts*. El
  nombre nuevo debe ser un nombre de shell válido; un nombre de función también puede contener `-`,
  `.` y `:`.
- **Buscar referencias** en una llamada lista todas las llamadas, incluida aquella en la que estás,
  y deja fuera la definición.
- **Las correcciones rápidas** dicen lo que hacen: *Fix SC2006: Use $(...) notation instead of
  legacy backticks*. *Disable SC2086 for this command* añade una línea
  `# shellcheck disable=SC2086` encima del comando (bash-language-server 5.8
  también la ofrece para todo el archivo); estas supresiones se listan bajo
  **Silenciar**, después de las correcciones.
- **El autocompletado** lista primero las palabras clave y los fragmentos, luego las funciones
  y variables de tu script, y luego los builtins y comandos, cada uno con su etiqueta. Tras `$`
  o `${` solo ofrece variables.
- Una biblioteca que cargas con `source` y que cambia en el disco (un `git pull`, otro editor) se
  vuelve a leer, así que Ir a la definición y el autocompletado la siguen sin reiniciar.

Las posiciones en una línea con emoji u otros caracteres fuera del Plano Multilingüe
Básico son correctas: Editora convierte las columnas de ShellCheck.

bash-language-server no puede seguir `source` a una carpeta cuya ruta contiene
un espacio u otro carácter que necesita escaparse en una URL (`My Scripts`,
`Proyectos 2026`). Ir a la definición, la información emergente y el autocompletado entre archivos no
funcionan para los scripts de ahí; los diagnósticos y todo lo que ocurre dentro de un archivo sí.

### Dónde encuentra ShellCheck .shellcheckrc

ShellCheck busca un archivo `.shellcheckrc` en la raíz del espacio de trabajo del servidor (la
carpeta del proyecto o del repositorio) y en las carpetas superiores. Los scripts fuera de cualquier
repositorio comparten un servidor cuya raíz está en la carpeta de configuración de Editora, así que
no se lee un `.shellcheckrc` junto a un script así; usa directivas `# shellcheck`
en el script, o un `~/.shellcheckrc`. No se lee un `.shellcheckrc` en una subcarpeta del
proyecto, porque el servidor entrega a ShellCheck el texto del script y no su
ruta. Pon los ajustes compartidos en el
`.shellcheckrc` de la raíz, y usa `# shellcheck disable=SC2086` (u otras directivas
`# shellcheck`) en el propio script para lo que se aplique a
una carpeta o a un archivo.

## Ejecución

<a id="running-scripts"></a>Un script de shell se ejecuta con el intérprete que nombra su **shebang**, como lo haría `./script`
en un terminal, con las opciones del shebang:

| Primera línea | Ejecuta |
| --- | --- |
| `#!/bin/bash -eu` | `/bin/bash -eu script` |
| `#!/usr/bin/env -S bash -e` | `bash -e script` |
| `#!/bin/sh` | `/bin/sh script` |
| `#!/usr/bin/env zsh` | `zsh script` |
| `#!/usr/bin/env python3` | `python3 script` |
| ninguna | `bash script`, o `zsh` para un archivo `.zsh` |

Las formas con `env` se leen como las lee `env`: `env -u NAME` ejecuta el script
sin `NAME` definida, y `env -C DIR` lo ejecuta en esa carpeta (Ejecutar avisa de una
carpeta que no existe). `#!/bin/busybox sh` ejecuta el shell de busybox. Cuando la ruta
de un intérprete del shebang no existe en este equipo, Ejecutar usa en su lugar el
comando con ese nombre de tu `PATH`. Una
[configuración de ejecución](/docs/run-debug#run-configurations) puede fijar su propio intérprete.

Una ejecución de shell recibe `TERM=xterm-256color`, así que los scripts que piden colores a `tput`
los obtienen. Cuando un script de bash hace una pregunta con `read -p "Name: "`, el
mensaje aparece en la consola, aunque bash solo imprime esos mensajes en un
terminal; escribe la respuesta en el campo de entrada.

Si el script tiene finales de línea de Windows (CRLF) o empieza con una marca de orden de bytes,
Ejecutar avisa antes, porque bash falla entonces con errores que nunca mencionan la
causa. **Convertir y ejecutar** guarda el archivo con finales de línea LF (y UTF-8
sin marca de orden de bytes) y lo ejecuta; **Ejecutar igualmente** lo ejecuta tal como está. Cuando
`.editorconfig` exige CRLF para el archivo, solo se ofrece Ejecutar igualmente.

En **Windows**, `bash` y `sh` vienen de **Git Bash**: el que está junto al
`git.exe` de tu `PATH`, luego una instalación estándar de Git for Windows, y luego cualquier otro
`bash` de tu `PATH` (MSYS2, Cygwin). Nunca se usa el lanzador de WSL de `System32`,
porque no puede abrir una ruta de Windows. Las líneas escritas en la consola
llegan al script con finales de línea de Unix.

Un script de Bash también se puede depurar: consulta [Depurar Bash](#debugging). Un
script de otro shell, como zsh o fish, no; usa
[Ejecutar con traza](/docs/run-debug#run-with-trace) para ver cada línea mientras se ejecuta.

## Depuración

Un script de Bash se depura con bashdb, a través de Bash Debug (vscode-bash-debug),
el adaptador de la extensión Bash Debug de VS Code. **Depurar: Iniciar / Continuar**
(`debug.start`: `C-c C-d d` en el mapa de teclado de Emacs, F5 en los de VS Code, CUA y
Sublime Text, Shift+F9 (⌃D en macOS) en el de IntelliJ IDEA) o **Depurar archivo** ejecuta el script con el bashdb que
incluye Bash Debug, en la carpeta del script, con los argumentos configurados con **Archivo: Ejecutar
con argumentos…**, y lo ejecuta hasta tu primer punto de interrupción. Saltar, Entrar y
Salir avanzan línea a línea, y la salida del script llega a la consola de depuración.

Un script se depura cuando su shebang nombra `bash` o `sh`, o cuando no tiene
shebang. Un script de otro shell, como un archivo `.zsh` o `.fish` o un
script `#!/usr/bin/env zsh`, no se puede depurar: Depurar lo dice y remite a
[Ejecutar con traza](/docs/run-debug#run-with-trace). Una
[configuración de ejecución](/docs/run-debug#run-configurations) de shell tampoco se puede depurar; abre su
script y depura ese.

Variables lista solo lo que da bashdb, como `$PWD` y `$?`. Lee una
variable en una [inspección](/docs/debugging-values#watches), en la consola de depuración o pasando el ratón por encima: `total`,
`$total` y `${total}` dan todos su valor. Bash no tiene excepciones, así que no
hay puntos de interrupción de excepción. Una configuración
`bashdb` de [launch.json](/docs/debugging-sessions#launchjson-configurations) lanza un script como lo hace VS Code; Bash Debug no puede
conectarse a un script que ya se está ejecutando.

Bash Debug se ejecuta con Node.js y usa los `bash`, `cat`, `mkfifo` y `pkill`
de tu `PATH`. Editora encuentra Bash Debug
según lo configurado en la tarjeta **Bash (bashdb)** de **Ajustes → Depuración** (su
`bashDebug.js`); si no, en su propia instalación; y si no, en la extensión Bash Debug de VS Code
(`rogalmic.bash-debug`). **Instalar…** en la tarjeta descarga Bash Debug
0.3.9 de Open VSX, con su propio bashdb; Editora no instala
Bash.

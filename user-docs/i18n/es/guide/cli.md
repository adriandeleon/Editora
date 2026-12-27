---
title: Línea de comandos
description: "Opciones de línea de comandos para abrir archivos, proyectos, carpetas de configuración y los modos de enfoque, y para ejecutar archivos .http desde la línea de comandos."
source: 073a67f7f622
---

Editora acepta unos pocos argumentos de línea de comandos. Con los instaladores
nativos los acepta el binario lanzador; desde el código fuente, compila el jar y
pásaselos a él: `java -jar target/Editora-*.jar <flags>`.

## ¿Dónde está el lanzador?

Los ejemplos de esta página escriben el lanzador como `editora`. Que ese comando
exista depende de cómo hayas hecho la instalación:

| Paquete | Lanzador |
| --- | --- |
| **Linux `.deb`** | `editora` en tu `PATH` (un enlace `/usr/bin/editora` a `/opt/editora/bin/editora`) |
| **Linux `.tar.gz`** | `editora` en tu `PATH` después de `./install.sh` (`~/.local/bin/editora`, o `/usr/local/bin/editora` con `sudo`); o ejecuta `./Editora/bin/Editora` en su sitio |
| **Linux `.rpm`** | `/opt/editora/bin/editora`; no se añade ningún comando `editora`, así que añade tu propio enlace simbólico si quieres uno |
| **Linux `.AppImage`** | El propio archivo `.AppImage`; no se añade nada a tu `PATH` |
| **macOS `.dmg`** | El lanzador propio de la aplicación instalada; no se añade ningún comando `editora` a tu `PATH` |
| **macOS, cask de Homebrew** | Lo mismo que el `.dmg`: la aplicación va a Aplicaciones y no se añade ningún comando `editora` a tu `PATH` |
| **Windows `.msi`** | `editora` en tu `PATH`: el instalador añade la carpeta de Editora a él (y la quita al desinstalar). Para lo que se imprime en el terminal, usa `editora-cli` (ver más abajo) |
| **Fat jar** | `java -jar Editora-<version>-<platform>.jar` (necesita JDK 25) |

En Linux, `bin/editora` es un pequeño script que inicia la aplicación
(`bin/Editora`) con `MALLOC_ARENA_MAX=2`, lo que impide que la biblioteca de C
reserve memoria por hilo y reduce el consumo de memoria de Editora; si tú mismo
fijas un valor, se respeta. Las entradas de menú del `.deb` y del tarball, el
comando `editora` y la AppImage arrancan a través de él; la entrada de menú del
`.rpm` inicia `bin/Editora` directamente.

Donde no haya comando `editora`, sustituye el lanzador en los ejemplos.

En Windows, `Editora.exe` es un programa de ventana: abre archivos desde
cualquier terminal, pero todo lo que imprime se pierde y el terminal no lo
espera. A su lado hay un lanzador de consola, **`editora-cli.exe`**, para los
comandos que imprimen: `editora-cli --version`, `editora-cli --help` y
`editora-cli http api.http` escriben en el terminal y devuelven su código de
salida.

## Opciones

| Opción | Efecto |
| --- | --- |
| `--version`, `-V`, `-v` | Imprime la versión y sale (sin interfaz gráfica) |
| `--help`, `-h` | Imprime el uso y sale (sin interfaz gráfica) |
| `--config-dir <path>`, `--config-dir=<path>` | Usa esta carpeta de configuración (o define `EDITORA_CONFIG_DIR`) |
| `--dev` | Usa una configuración aislada en `~/.editora-dev/` |
| `--project <dir>`, `--project=<dir>` | Abre esta carpeta como proyecto (si los proyectos están activados). Una carpeta indicada sola, como en `editora .`, hace lo mismo |
| `--new-file[=name]` | Abre un búfer nuevo sin título (con nombre, opcionalmente) |
| `--zen` | Arranca en modo Zen (solo para la sesión) |
| `--expert` | Arranca en modo Experto, un modo de enfoque más ligero (solo para la sesión) |
| `--simple` | Arranca en modo de interfaz simple (solo para la sesión) |
| `--agent` | Abre el Agente de IA en la [disposición de agente](/docs/ai#agent-layout): el chat ocupa la ventana, y los archivos que muestra se abren a su lado. Con una carpeta, como en `editora --agent .`, es la ventana de ese proyecto |
| `--prompt <text>`, `--prompt=<text>` | Envía `<text>` al Agente de IA cuando la ventana se abre, como en `editora --agent . --prompt "Fix the failing tests"` (implica `--agent`) |
| `--resume` | Vuelve a abrir el último chat del Agente de IA del proyecto (implica `--agent`); con `--prompt`, el mensaje va a ese chat |
| `--ade` | Abre el ADE, la ventana de sesiones de agente (alfa), en lugar del IDE; con `--project <dir>`, sobre esa carpeta. Los archivos nombrados con él se siguen abriendo en el IDE. Ajustes → Espacio de trabajo → **Iniciar con** elige la ventana que abre un inicio sin opciones |
| `--minimized` | Inicia el ADE detrás de su [icono de la bandeja](/docs/ade#the-tray-icon), o minimizado cuando el icono está desactivado o no aparece ninguno (implica `--ade`). Es lo que ejecuta el [inicio al iniciar sesión](/docs/ade#starting-at-login) |
| `--disable-plugins` | Arranca sin cargar ningún complemento (solo para la sesión) |
| `--single-window[=project]` | Abre una sola ventana, no todo el conjunto guardado (solo para la sesión) |
| `--no-session` | Abre solo los archivos indicados aquí; no restaura la sesión guardada |
| `--new-instance` | Inicia un proceso de editor aparte en lugar de pasar el arranque al que ya se está ejecutando con la misma carpeta de configuración |
| `--diff-ui LEFT RIGHT` | Abre archivos o carpetas en un espacio de comparación aislado |
| `--wait`, `-w` | Vuelve solo cuando los archivos indicados están cerrados (consulta [Editora como editor de Git](#editora-as-gits-editor)) |
| `-` | Lee la entrada estándar en una pestaña nueva (consulta [Enviar la salida de un comando a Editora](#piping-into-editora)) |
| `--report` | Escribe un informe de problema con los datos sensibles ocultos (detalles del sistema y los registros de las dos últimas sesiones) en la carpeta actual y abre una incidencia de GitHub para él, sin iniciar el editor (consulta [Informar de un problema](/docs/troubleshooting#reporting-a-problem)) |
| `--` | Todos los argumentos que vienen detrás son archivos (consulta [Abrir archivos](#opening-files)) |

Una opción que Editora no define detiene el arranque: `editora --config-dri /tmp/x`
imprime `Editora: unknown option: --config-dri` y cómo obtener ayuda, y sale con
el código 2 antes de que se abra ninguna ventana, en lugar de arrancar con tus
ajustes reales. Esto vale también para una opción con un solo guion. Las
opciones de la JVM que un lanzador puede dejar entre los argumentos
(`--add-exports`, `--add-opens`, `-p`) se pasan por alto, con sus valores.

`--single-window` abre exactamente una ventana en lugar de restaurar todas las
que estaban abiertas al salir por última vez: sola, abre la ventana sin
proyecto; con un nombre (`--single-window=MyProject`), la ventana de ese
proyecto (o la ventana sin proyecto si ningún proyecto coincide). Solo vale para
la sesión, así que tu disposición de varias ventanas guardada queda intacta y el
siguiente arranque normal lo restaura todo.

`--no-session` omite por completo los archivos de la sesión guardada y abre solo
lo que nombraste en la línea de comandos. Sirve para arrancar desde un gestor de
archivos o un script, donde restaurar la última sesión solo cuesta tiempo: cada
archivo restaurado es un búfer que cargar y, una vez mostrado, un archivo que
resaltar y un servidor de lenguaje que ejecutar, para archivos que no pediste
ver. También vale solo para la sesión, así que tus pestañas guardadas se quedan
como estaban y no se sustituyen por los archivos que abriste.

`--disable-plugins` no carga ningún complemento durante la sesión, diga lo que
diga Ajustes → Complementos, y no guarda nada: es la salida cuando un
complemento cuelga o rompe Editora al arrancar. Ajustes → Complementos y Doctor
indican cuándo está activo. Desactiva o quita allí el complemento; **Reiniciar
ahora** vuelve a iniciar Editora sin la opción. Consulta
[Complementos](/docs/plugins#if-a-plugin-breaks-startup).

## Editora como editor de Git

Con `--wait` (o `-w`) el comando vuelve solo cuando los archivos que abrió están
cerrados, que es lo que Git y otras herramientas esperan de un editor:

```bash
git config --global core.editor "editora --wait"
export EDITOR="editora --wait"
```

`git commit` abre entonces el mensaje en Editora: escríbelo, guárdalo y cierra la
pestaña para continuar. Los archivos se abren donde los de cualquier arranque, en el
editor en ejecución. Si no hay ninguno, se inicia uno, y queda abierto después. Con
varios archivos, el comando los espera a todos. Salir de Editora también termina la
espera.

Con `--diff-ui` espera hasta que se cierra la ventana de diferencias, para `git difftool`:

```bash
git config --global diff.tool editora
git config --global difftool.editora.cmd 'editora --wait --diff-ui "$LOCAL" "$REMOTE"'
```

El estado de salida es 0 cuando todo está cerrado, 1 cuando el editor no pudo iniciarse o
terminó sin cerrar los archivos (por un fallo, por ejemplo) y 2 para un error de uso, como
`--wait` sin nada que esperar. Ctrl+C termina la espera y deja la pestaña abierta.
`--wait` no se puede combinar con `--new-instance` ni con `--disable-plugins`. En Windows,
usa `editora-cli` en lugar de `editora`.

## Enviar la salida de un comando a Editora

`-` lee la entrada estándar:

```bash
git diff | editora -
kubectl logs -f deploy/api | editora -
```

- Cuando el comando termina en menos de un segundo, su salida se abre en una pestaña nueva
  llamada *stdin*, para editarla y guardarla como cualquier texto sin guardar.
- Cuando sigue en ejecución, o escribe más de 16 MB, la pestaña es de solo lectura y lo
  sigue como un [registro](/docs/log-viewer): los niveles aparecen en color, y el filtro y
  «Seguir» funcionan. Como en cualquier flujo de registro, de uno muy largo solo se
  conserva el final. Al cerrar la pestaña, termina el comando.

La entrada se lee como UTF-8. Añade `--wait` para que el comando vuelva solo cuando se
cierre la pestaña. Un archivo que de verdad se llama `-` se abre con `editora ./-`.

## Ejecutar archivos .http

`editora http` ejecuta las peticiones de uno o varios archivos `.http` sin abrir
ninguna ventana, para CI y scripts, al estilo de `ijhttp` de JetBrains:

```bash
editora http api.http
```

Cada archivo se ejecuta como lo ejecuta **Ejecutar todas** en el editor: sus
peticiones en orden, un único almacén de cookies, las peticiones posteriores
leyendo las respuestas anteriores, y las comprobaciones `# @assert` y los
manejadores de JavaScript de cada petición después de su respuesta (consulta el
[cliente HTTP](/docs/http-client-scripts)). Imprime cada respuesta y cada
resultado de prueba. Los archivos de entorno se encuentran igual que los
encuentra el editor.

| Opción | Efecto |
| --- | --- |
| `-e`, `--env <name>` | Usa el entorno `<name>` de los archivos de entorno |
| `--env-file <file>` | El archivo de entorno público (por defecto: `http-client.env.json`, encontrado como lo encuentra el editor) |
| `--private-env-file <file>` | El archivo de entorno privado (por defecto: `http-client.private.env.json`) |
| `-V`, `--env-variables <name=value>` | Define una variable por encima de los archivos de entorno; repítela para más |
| `-P`, `--private-env-variables <name=value>` | Lo mismo, con el valor enmascarado en lo que se imprime |
| `-L`, `--log-level <level>` | `BASIC` (el predeterminado), `HEADERS` o `VERBOSE` (también los cuerpos) |
| `-r`, `--report[=<dir>]` | Escribe un informe JUnit XML en `<dir>/report.xml` (`reports` por defecto) |
| `--no-scripts` | No ejecuta los manejadores de JavaScript ni los scripts previos a la petición, que necesitan Node.js |
| `--node <path>` | El Node.js que los ejecuta (por defecto: `node`) |
| `-h`, `--help` | Imprime las opciones y sale |

Los secretos (`$processEnv`, `$env`, `$dotenv`) se leen y los scripts se
ejecutan sin preguntar: ejecutar el comando es el consentimiento que pediría el
editor. El código de salida es 0 cuando todas las peticiones recibieron
respuesta y todas las pruebas pasaron; 1 cuando una petición falló o no se
envió, una prueba falló o un manejador se detuvo con un error; y 2 para un error
de uso, como una opción desconocida, un archivo que no se puede leer o un
entorno que ningún archivo de entorno define. Un estado como 404 por sí solo no
es un fallo; un `# @assert` dice lo que se espera. En Windows, ejecútalo como
`editora-cli http …`.

## Conectar un agente por MCP

`editora mcp` sirve las [herramientas MCP](/docs/mcp) de Editora por la entrada
y la salida estándar, para un agente que inicia sus servidores MCP como
programas. Encuentra por sí solo el editor en ejecución, así que se configura
una sola vez:

```bash
claude mcp add --scope user editora -- editora mcp
```

**Copiar comando de conexión**, en Ajustes → Servidor MCP, copia esa línea con
el lanzador de tu instalación en lugar de `editora`. El comando no abre ninguna
ventana; Editora tiene que estar en marcha con su servidor MCP activado para que
las herramientas funcionen. Pasa `--config-dir <path>` o `--dev` para llegar a
un Editora iniciado con ellas; sin ellas, `EDITORA_DEV=1` hace lo mismo que
`--dev` y `EDITORA_CONFIG_DIR` nombra la carpeta de configuración, igual que
para Editora. `--root <folder>` (una ruta absoluta) hace que las llamadas a
herramientas que no nombran ningún archivo, como una búsqueda o el estado de Git,
se refieran a esa carpeta en lugar de a la de la ventana con el foco; los propios
agentes de Editora lo pasan. En Windows, usa `editora-cli mcp`.

## Abrir archivos

Pasa uno o varios archivos de destino, cada uno opcionalmente con una línea y
una columna:

```
editora path/to/file.txt
editora src/Main.java:42
editora notes.md:10:5
```

Cada destino se abre en su propia pestaña con el foco y salta a la posición
indicada. Los archivos de destino, `--project` y `--new-file` se combinan, así
que puedes abrir un proyecto y saltar a un archivo con un solo comando.

Todos los argumentos que van detrás de `--` son archivos, así que
`editora -- -notes.txt` abre un archivo cuyo nombre empieza por guion. Ahí, un `-`
suelto también es un nombre de archivo.

## Un editor, no dos

Si Editora ya se está ejecutando con la misma carpeta de configuración, un
segundo arranque **pasa al editor en ejecución y sale**. Se reutiliza el proceso
en ejecución, con sus servidores de lenguaje y su memoria, y no se inicia un
segundo editor. Lo que hace el editor en ejecución depende de lo que pidió el
arranque:

| Arranque | Resultado |
| --- | --- |
| Archivos (`editora notes.md`) | Los archivos se abren en una ventana nueva, o en la ventana de un proyecto abierto al que pertenecen |
| `--project <dir>` | Se abre la ventana de ese proyecto, o pasa al frente si ya está abierta; los archivos indicados con ella se abren como pestañas en esa ventana |
| `--new-file` | El búfer nuevo se abre en una ventana nueva |
| `--diff-ui LEFT RIGHT` | La comparación se abre en su propia ventana |
| `--ade` | Se abre la ventana del ADE, o pasa al frente si ya está abierta (también desde detrás de su icono de la bandeja) |
| `--minimized` | La ventana del ADE se abre detrás de su icono de la bandeja; una ya abierta se queda donde está |
| Nada que abrir (`editora`, o el icono de la aplicación) | La ventana actual del editor pasa al frente |

Los archivos se abren en una **ventana nueva**, traída al frente, con el modo de
enfoque que hayas pedido (`--expert`, por ejemplo) aplicado a ella, así que una
entrada de escritorio como "Editora Expert Mode" sigue abriéndose en modo
Experto. La ventana en la que estabas trabajando no se toca: los archivos no
llegan a ella como pestañas y su interfaz no cambia de estilo.

La excepción es un archivo que **ya está abierto**. En lugar de abrirlo dos
veces, se trae al frente la ventana que lo tiene, porque dos búferes
independientes sobre un mismo archivo pierden cambios: guardar uno deja el otro
desfasado.

Los archivos que están dentro de la carpeta de un proyecto **abierto en una
ventana** van a esa ventana, igual que con `code FILE` o `idea FILE`: ejecutar
`editora src/App.java` desde un terminal en tu proyecto lo abre junto a los
demás archivos del proyecto, con su build, sus configuraciones de ejecución y su
confianza, en lugar de en una ventana sin proyecto.

Estas ventanas quedan fuera de tu disposición guardada, así que un archivo
abierto desde el gestor de archivos no vuelve como una ventana vacía en el
siguiente arranque.

Este traspaso existe porque en Linux y Windows un gestor de archivos pasa la
ruta como argumento de línea de comandos, lo que inicia un proceso nuevo. Sin el
traspaso, hacer clic en un archivo pagaría un arranque en frío completo y
dejaría un segundo editor residente. macOS no tiene este problema, porque Finder
envía un evento a la aplicación en ejecución, y el traspaso va por ese mismo
camino de código.

Dos tipos de arranque siempre inician su propio proceso:

- cualquiera que pase **`--new-instance`**
- `--disable-plugins`, porque el editor en ejecución tiene sus complementos
  cargados

Una instancia está ligada a su **directorio de configuración**. `--dev` y
`--config-dir` no excluyen del traspaso; eligen a qué carpeta, y por tanto a qué
editor en ejecución, pertenece un arranque. Un arranque con `--dev` va al editor
que ya se está ejecutando con `~/.editora-dev/`, nunca al de tu día a día, y dos
sesiones con `--config-dir` se mantienen independientes. Si el traspaso falla
por cualquier motivo, el arranque inicia su propio editor.

`--new-instance` da dos procesos sobre una misma carpeta de configuración.
Ninguno sobrescribe los ajustes ni los datos del otro, pero cada uno solo ve los
cambios del otro tras reiniciar; consulta
[Configuración](/docs/configuration#two-editors-on-one-config-folder).

## Abrir archivos desde el gestor de archivos

Editora se registra como editor de texto en el escritorio, así que aparece
donde tu gestor de archivos ofrece elegir aplicación. Lo que puede reclamar el
instalador depende de la plataforma:

| Paquete | Registro |
| --- | --- |
| **Windows `.msi`** | Editora aparece en *Abrir con* del Explorador para los tipos de texto y código fuente que edita |
| **Linux `.deb`** | Una entrada en *Abrir con* y un comando `editora` en tu `PATH`; también define *Editora Expert Mode* como editor de texto predeterminado del sistema, aunque tu propia elección por usuario sigue teniendo prioridad |
| **macOS `.dmg`** | *Abrir con* de Finder, mediante los tipos de documento que declara el paquete de la aplicación |
| **Linux `.rpm`** | Sin asociación: ejecuta `/opt/editora/bin/Editora`, o abre los archivos desde dentro de Editora |
| **Linux `.tar.gz`** | `install.sh` añade una entrada al menú de aplicaciones y el comando `editora` |
| **Linux `.AppImage`** | No se registra nada: el archivo se ejecuta en su sitio |

Windows pasa el archivo elegido en un gestor de archivos a una aplicación como
argumento de línea de comandos, y nada asocia una extensión con Editora salvo
que lo diga el instalador. El MSI registra Editora para esos tipos, que es lo
que permite que un gestor de archivos le pase un archivo.

**No se apropia de tus asociaciones predeterminadas.** En Windows 8 y
posteriores, la elección por usuario del shell tiene prioridad sobre lo que
escriba cualquier instalador, así que un tipo que ya abres con otra cosa sigue
abriéndose con ella y Editora se ofrece al lado. Una extensión que nadie más
reclama sí se abre con Editora, que es lo que se busca para tipos como
`.tfvars`.

La lista es cada extensión que Editora asocia a un lenguaje, menos `.html`,
`.htm`, `.xhtml` y `.svg`, que se dejan al navegador y al visor de imágenes. El
paquete de Linux hace la misma elección, así que los dos instaladores reclaman
los mismos tipos.

## Ejemplos

```bash
# A throwaway instance that won't touch your real config
editora --dev

# Open a folder as a project and jump to a line
editora --project ~/code/app src/main/java/App.java:88

# Start a quick scratch buffer in Zen mode
editora --new-file=scratch.md --zen

# Open a file in a second editor rather than the running one
editora --new-instance notes.md

# Bring the running editor to the front
editora

# What a desktop "Open With" entry passes: just these files, no saved session
editora --expert --single-window --no-session README.md
```

`--zen`, `--expert` y `--simple` solo afectan a la sesión actual; no cambian tus
preferencias guardadas. Las opciones de la carpeta de configuración están
documentadas en [Configuración](/docs/configuration).

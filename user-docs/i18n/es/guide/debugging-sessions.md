---
title: Sesiones de depuración y conexión
description: "Varias sesiones a la vez, configuraciones de launch.json, compuestos, conectarse a un programa en ejecución o remoto, y abrir un volcado de memoria."
source: 7a7b54d225fe
---

Forma parte de [Depuración](/docs/debugging), que explica cómo iniciar una sesión, describe la ventana Depurar y lista todos los comandos del depurador.

Además de Iniciar / Continuar y de **Depurar archivo** en el archivo actual, una sesión puede
iniciarse desde una configuración de launch.json, un compuesto, un programa que ya está
en ejecución, un servidor de depuración remoto o un volcado de memoria.

## Varias sesiones

Editora puede depurar varios programas a la vez, cada uno en su propia sesión: un
servidor y su cliente, o un programa y una de sus pruebas. Empieza a depurar
otro archivo mientras se ejecuta una sesión, con F5, **Depurar archivo** o **Depurar prueba en
el cursor**, y Editora te pregunta qué hacer:

- **Depurar ambos** depura el archivo nuevo en su propia sesión, junto a la que
  se está ejecutando.
- **Detener y depurar** detiene la sesión y depura en su lugar el archivo nuevo.
- **Cancelar** deja las cosas como están.

![La pregunta ¿Depurar otro archivo?: main.go se está depurando. ¿Depurar también shelf_test.go en una sesión propia, o detener main.go y depurar shelf_test.go en su lugar? con los botones Detener y depurar, Cancelar y Depurar ambos](/screenshots/docs/debug-both-question.png "Depurar otro archivo mientras se ejecuta una sesión pregunta primero.")

Mientras una sesión está en pausa, F5 la continúa en lugar de preguntar, así que en ese caso inicia el otro
archivo con **Depurar archivo** o **Depurar prueba en el cursor**. **Depurar ambos** se
ofrece junto a una sesión que ya ha empezado: mientras una todavía se está preparando
(su compilación, por ejemplo), la pregunta solo tiene **Detener y depurar** y **Cancelar**.
Pedir que se depure un archivo que ya depura una sesión no inicia nada: se muestra esa
sesión, y la barra de estado lo dice.

Con dos sesiones o más, una fila de pestañas en la parte superior de la ventana Depurar tiene una
pestaña por sesión, con su archivo (o su prueba) y su estado, como *main.go ·
suspendido*. Haz clic en una pestaña para mostrar esa sesión. Cada sesión tiene su propia consola,
pila de llamadas, variables e [historial de depuración](/docs/debugging-threads#debug-history). La barra de herramientas, las
teclas del depurador, la línea de ejecución, los valores en línea y lo que se muestra al pasar el puntero siguen a la sesión
mostrada. Una sesión que se detiene se muestra sola, para que veas dónde se detuvo;
una parada en un [punto de interrupción de registro](/docs/debugging-breakpoints#recording-breakpoints) no cambia de sesión.
Los puntos de interrupción, Silenciar, los puntos de interrupción de excepciones y los valores hexadecimales se aplican a todas
las sesiones.

![La ventana Depurar con dos sesiones de Go: las pestañas main.go · suspendido y TestCheckoutTotals · suspendido sobre la barra de herramientas, Detener todas a la derecha, y la sesión de la prueba mostrada, en pausa en la línea 8 de shelf_test.go con lines y total en Variables](/screenshots/docs/debug-sessions.png "Un programa y una de sus pruebas, cada uno en su propia sesión.")

**Detener** detiene la sesión mostrada. **Detener todas**, a la derecha de las pestañas mientras
se ejecutan dos o más sesiones, las termina todas; también está en el menú **Ejecutar** y en
la paleta como **Depurar: Detener todas las sesiones** (`debug.stopAll`). Una sesión que
termina conserva su pestaña y su salida, marcada como *terminada*, hasta que cierras la pestaña con
su ×, o con **Depurar: Cerrar la sesión terminada** (`debug.closeEndedSession`) mientras
se muestra. **Depurar: Cambiar de sesión de depuración…** (`debug.switchSession`) elige desde el teclado la
sesión que se muestra. Una ventana guarda hasta ocho sesiones: a partir de
ahí, una nueva ocupa el lugar de la terminada más antigua.

Una [configuración de launch.json](#launchjson-configurations) iniciada mientras se
ejecuta una sesión se depura junto a ella, como en VS Code, sin preguntar. Un
[compuesto](#compounds) inicia varios programas juntos, y los [subprocesos](/docs/python#debugging)
de un programa Python tienen sus propias sesiones.

## Configuraciones de launch.json

**Depurar: Iniciar configuración…** (`debug.startConfiguration`, en **Ejecutar ▸ Iniciar
y conectar**) lista las configuraciones del `.vscode/launch.json` del proyecto, o
del más cercano por encima del archivo activo, y sus [compuestos](#compounds), e
inicia la que eliges como lo haría VS Code. Una configuración iniciada mientras se
ejecuta una sesión se depura junto a ella, en su propia sesión
([Varias sesiones](#several-sessions)). Escribe para filtrar la lista; la configuración que iniciaste por última vez
aparece primero. Sin `launch.json`, la barra de estado lo dice.

| `type` | Depurador |
| --- | --- |
| `lldb`, `codelldb` | CodeLLDB, para Rust, C o C++. Su campo `cargo` ejecuta Cargo primero y depura el programa que compiló Cargo |
| `gdb` | El modo de adaptador de depuración propio de GDB (GDB 14 o posterior); se conecta por `pid` |
| `cppdbg` | GDB, o CodeLLDB cuando `MIMode` es `lldb`; se conecta por `processId` |
| `go` | Delve, con `exec` para un programa que compilaste tú; `"mode": "remote"` con un `port` se conecta a un Delve sin interfaz ([Adjuntar a un programa Go remoto](#attach-to-a-remote-go-program)) |
| `debugpy`, `python` | debugpy; una conexión se conecta a su dirección `connect` |
| `node`, `pwa-node` | vscode-js-debug; una conexión se conecta a su `address` y su `port` |
| `java` | el depurador de Java: `mainClass`, `projectName`, `args`, `vmArgs`, `cwd` y `env`; no puede conectarse (usa [Depurar: Conectar](/docs/debugging#commands-and-menus)) |
| `coreclr` | netcoredbg, siendo `program` el ensamblado compilado; se conecta por `processId` |
| `rdbg` | rdbg, con `useBundler` para `bundle exec`; una conexión se conecta a un `debugPort` local |
| `php` | PHP Debug; sin un `program`, escucha a Xdebug |
| `bashdb` | Bash Debug, que inicia un script con bashdb; no puede conectarse |
| `lua-local` | [Local Lua Debugger](/docs/lua#debugging), que inicia su `program` (`lua` y `file`) con sus `args`; no puede conectarse |
| `PowerShell` | [PowerShell Editor Services](/docs/powershell#debugging), que inicia un `script` (un archivo o un comando) con sus `args`; no puede conectarse |
| `chrome`, `msedge`, `pwa-chrome`, `pwa-msedge` | vscode-js-debug manejando un [navegador](/docs/javascript-typescript#debugging-in-a-browser): un inicio necesita una `url` o un `file`; una conexión se conecta a su `port` |
| `firefox` | vscode-firefox-debug manejando [Firefox](/docs/javascript-typescript#debugging-in-a-browser), iniciado o con conexión |
| `mix_task` | [ElixirLS](/docs/elixir#debugging), que ejecuta una `task` de Mix con sus `taskArgs`; no puede conectarse |

Un [adaptador de depuración propio](/docs/debugging-adapters#debug-adapters-of-your-own) también se usa por su
`type`. Cualquier otro tipo, como el `dotnet` de C# Dev Kit o el `dart` de la
extensión de Dart, se rechaza con un mensaje; Dart y Flutter se inician en cambio desde
[Iniciar / Continuar](/docs/dart#debugging).

El archivo se lee como lo lee VS Code: se admiten comentarios y comas finales,
y las partes `linux`, `osx` y `windows` de una configuración se aplican en ese sistema,
fusionadas con el resto (un `env` en ambas tiene las variables de las dos). Un
`envFile` (sintaxis `.env`) se lee cuando empieza la sesión, después de la
`preLaunchTask`, y sus variables se añaden a `env`, que tiene prioridad cuando ambos
nombran la misma, sea cual sea el depurador que ejecute la configuración. Una configuración
`attach` de Python o Node.js se envía tal como está escrita, así que se aplican sus
`pathMappings`, `localRoot`/`remoteRoot`, `justMyCode` o `skipFiles`.

- **Variables:** se rellenan `${workspaceFolder}`, `${file}` y el resto de la familia `${file…}`,
  `${relativeFile}`, `${lineNumber}`, `${selectedText}`, `${env:NAME}`,
  `${userHome}` y `${pathSeparator}`. `${input:id}` pide
  su valor una vez por inicio, como una lista entre la que elegir (`pickString`) o una petición de texto
  (`promptString`), antes de que se ejecute nada. `${command:…}` y `${config:…}` nombran
  comandos y ajustes propios de VS Code, así que se rechazan con un mensaje.
- **`preLaunchTask`:** una tarea de `.vscode/tasks.json` que sea un comando `shell` o
  `process` se ejecuta primero, en la consola de depuración, después de que Editora guarde los
  archivos editados de la carpeta. El comando es código propio de la carpeta, así que en una carpeta
  en la que no has confiado primero te pide que
  [confíes en la carpeta](/docs/trusted-folders), nombrando el comando;
  si lo rechazas, no se ejecuta nada. **Reiniciar** vuelve a ejecutar la tarea. Se ejecuta en la
  carpeta que nombra su `options.cwd`, con su `options.env`, y también se pide
  cualquier `${input:…}` que use. Cualquier otro tipo de tarea, o una con `dependsOn`,
  no se ejecuta: la barra de estado dice que la ejecutes tú primero. Tampoco una
  tarea en segundo plano (`isBackground`, un vigilante o un servidor), que nunca termina:
  iníciala tú y luego inicia la sesión.
- **`postDebugTask`:** una tarea de `tasks.json`, de los mismos tipos, que se ejecuta
  cuando termina la sesión, en la consola de depuración tras la salida del programa.
  **Reiniciar** la ejecuta antes de la `preLaunchTask` y del nuevo inicio, como hace VS Code,
  y vuelve a iniciar aunque la tarea falle.
- **`serverReadyAction`:** Editora vigila la salida del programa en busca de la
  dirección del servidor y, la primera vez que la ve, abre la dirección o
  la depura:

  ```json
  {
    "name": "Server", "type": "node", "request": "launch",
    "program": "${workspaceFolder}/server.js",
    "serverReadyAction": { "action": "debugWithChrome", "killOnServerStop": true }
  }
  ```

  - `pattern`: una expresión regular que se busca en cada línea de la salida, sin
    distinguir mayúsculas, quitando los códigos de color. Es `listening on.* (https?://\S+|[0-9]+)`
    cuando lo omites, que coincide con «listening on port 3000» y
    «Now listening on: https://localhost:5001».
  - `uriFormat`: la dirección formada con lo que capturó el primer grupo del patrón,
    donde `%s` lo representa. Un número de puerto da `http://localhost:%s` y
    una dirección se da a sí misma. Un patrón sin grupo usa `uriFormat` tal cual.
  - `action`: `openExternally` (el predeterminado) abre la dirección en tu
    navegador. `debugWithChrome` y `debugWithEdge` la abren en Chrome o Edge
    con el depurador, en una sesión junto a la del servidor, con `webRoot`
    (la carpeta del espacio de trabajo, salvo que lo ajustes) para los scripts de la página.
    `startDebugging` inicia otra configuración: la llamada `name`, o
    la indicada como `config`.
  - `killOnServerStop`: cuando termina la sesión del servidor, también se detiene la sesión que
    inició la dirección.

  La consola de depuración dice qué se hizo con la dirección. La salida del programa
  solo se vigila en la consola de depuración: un programa que ejecutas en una pestaña de Terminal
  ([entrada del programa](/docs/debugging#program-input-in-the-debug-console)) no se vigila.

## Compuestos

Un compuesto inicia varias configuraciones juntas, cada una en su propia
sesión ([Varias sesiones](#several-sessions)), en el orden en que las lista: un
servidor y su cliente, por ejemplo. Sale del `.vscode/launch.json` del proyecto,
o de las configuraciones de ejecución guardadas del propio proyecto.

Un **compuesto de launch.json** es una entrada de `compounds`, leída como la lee VS Code.
**Depurar: Iniciar configuración…** lo lista junto a las configuraciones, como
*compuesto · 2 configuraciones*:

```json
{
  "version": "0.2.0",
  "configurations": [
    { "name": "Server", "type": "debugpy", "request": "launch", "program": "${workspaceFolder}/server.py" },
    { "name": "Client", "type": "debugpy", "request": "launch", "program": "${workspaceFolder}/client.py" }
  ],
  "compounds": [
    { "name": "Server and client", "configurations": ["Server", "Client"], "stopAll": true }
  ]
}
```

- `configurations`: las configuraciones que inicia, por nombre.
- `preLaunchTask`: una tarea que se ejecuta una vez, antes de todas ellas. La
  `preLaunchTask` propia de cada configuración sigue ejecutándose antes de esa configuración.
- `stopAll`: detener una sesión del compuesto las detiene todas.

Un `${input:…}` que usan varias de sus configuraciones se pide una sola vez. Cuando un
compuesto nombra una configuración que no está en el archivo, no se inicia nada, y la
barra de estado nombra la que falta.

Un **compuesto de configuraciones de ejecución** depura juntas las
[configuraciones de ejecución](/docs/run-debug#run-configurations) guardadas del proyecto. **Depurar: Editar
compuestos…** (`debug.editCompounds`, en **Ejecutar ▸ Iniciar y conectar**) abre la
ventana **Compuestos**: los compuestos del proyecto a la izquierda y, para el
seleccionado, su **Nombre**, las **Configuraciones de ejecución que se depuran juntas** que hay que marcar,
y **Al detener una se detienen todas**. **Añadir** (`debug.addCompound`) crea un compuesto, **Quitar**
lo elimina y **Depurar** lo inicia. Cada cambio se guarda en cuanto lo haces, con
el proyecto. Las configuraciones marcadas se inician en el orden en que aparecen las configuraciones
de ejecución, y cada una se depura como la depura **Depurar una configuración de ejecución
guardada**, así que cada una debe ser de un tipo que se pueda depurar (consulta
[Qué puede lanzar una configuración](/docs/run-debug#what-a-configuration-can-launch)).

![La ventana Compuestos: un compuesto llamado Server and worker a la izquierda; a la derecha su Nombre, la lista Configuraciones de ejecución que se depuran juntas con API server y Restock worker marcadas y Web client y Price check sin marcar, Al detener una se detienen todas marcado, y los botones Añadir, Quitar, Depurar y Cerrar](/screenshots/docs/debug-compounds.png "Un compuesto de dos configuraciones de ejecución guardadas, creado en Depurar: Editar compuestos….")

**Depurar: Iniciar compuesto…** (`debug.startCompound`, en **Ejecutar ▸ Iniciar y conectar**) lista
los dos tipos, primero los propios del proyecto. Escribe para filtrar; **Nuevo compuesto…**, el último de
la lista, abre la ventana Compuestos con uno nuevo.

Las sesiones de un compuesto se compilan a la vez. Cuando el compuesto las detiene
todas, **Detener** en cualquiera de sus sesiones detiene todas las que siguen en ejecución.
**Detener todas** detiene todas las sesiones, sean de un compuesto o no, y un programa que termina por
sí solo termina solo su propia sesión.

## Adjuntar a un proceso

**Depurar: Adjuntar a un proceso…** (`debug.attachToProcess`, en **Ejecutar ▸ Iniciar y
conectar**) lista los programas Java, Node.js, Python, Go, Rust, C y C++
que se ejecutan en esta máquina con tu usuario, para que puedas conectarte a uno sin escribir su dirección.
También es la última fila, *Un programa de esta máquina…*, de la
[lista de Conectar](/docs/java#starting-a-java-session) que muestra un archivo Java una vez que el proyecto
se ha conectado antes. Escribe para filtrar la lista. Los programas que esperan a un
depurador aparecen primero:

- una **JVM** iniciada con el agente JDWP como servidor en un puerto fijo, como
  `-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=5005` (o
  `-Xrunjdwp:…`). A una JVM iniciada con `server=n` o `address=0` no se puede
  conectar;
- un **Node.js** iniciado con `--inspect`, `--inspect-brk` o `--inspect-wait`
  (puerto 9229 salvo que indique otro);
- un programa **Python** iniciado con debugpy mediante
  `python -m debugpy --listen 5678 app.py`;
- cualquier programa **Go**, en Linux y macOS. Delve se conecta a él por su id de
  proceso, así que no necesita ninguna opción; Editora reconoce un programa Go leyendo su
  ejecutable;
- un programa **Rust**, **C** o **C++** compilado con información de depuración, en
  Linux. CodeLLDB se conecta a él por su id de proceso. Editora distingue un programa Rust
  de uno en C o C++, listado como *Nativo (C, C++)*, leyendo su
  ejecutable. Un programa compilado sin información de depuración no aparece.

Cada fila nombra la clase principal, el jar, el script o el programa y el id de proceso, y
debajo el tipo de programa y dónde escucha, como *Java · escuchando
en localhost:5005*, *Go · Delve se adjunta por el id del proceso* o *Nativo (C, C++) ·
CodeLLDB se adjunta por el id del proceso*. Un programa de estos tipos que se inició sin depuración
también aparece, con lo que hay que usar para iniciarlo: *no se inició para depurar
(inícialo con --inspect)*. Elegir una fila así dice lo mismo en la barra de estado
y no conecta nada. Si no se está ejecutando ninguno de estos programas, la lista lo dice.

![La lista Adjuntar a un proceso sobre Main.java: com.example.inventory.InventoryServer (pid 11), Java · escuchando en localhost:5005; server.js (pid 13), Node.js · escuchando en localhost:9229; worker.py (pid 15), Python · escuchando en localhost:5678; después com.example.inventory.ReportJob (pid 12) y watch.js (pid 14), no iniciados para depurar, cada uno con lo que hay que usar para iniciarlo](/screenshots/docs/debug-attach-to-process.png "Adjuntar a un proceso: primero los programas que esperan a un depurador, después los iniciados sin depuración.")

Elegir un programa que escucha le conecta el depurador adecuado y abre la
ventana Depurar. **Detener** desconecta: el programa sigue en ejecución y puedes volver a
conectarte.

- **Java** se conecta como lo hace [Conectar a un programa en ejecución](/docs/java#starting-a-java-session),
  a través de un archivo Java del proyecto del programa: la pestaña activa si es
  uno, si no la primera pestaña Java abierta. Sin ningún archivo Java abierto, la barra de estado
  te pide que abras uno, ya que el depurador encuentra las clases del programa a través de
  él. La dirección se añade a la lista de Conectar del proyecto, así que
  **Depurar: Volver a conectar** vuelve a ella.
- **Node.js** se conecta mediante vscode-js-debug, como hace
  [Conectar a un programa en ejecución](/docs/javascript-typescript#debugging).
- **Python** se conecta al debugpy que hay dentro del programa, así que Editora no necesita
  un debugpy propio. Un programa que escucha solo en otra dirección de red de
  esta máquina, no en `localhost`, aún no admite conexiones.
- **Go** conecta [Delve](/docs/go#debugging) al proceso, con los puntos de interrupción
  de los archivos Go del proyecto. En Linux, un depurador solo puede conectarse a un programa que
  no inició cuando `kernel.yama.ptrace_scope` es 0, que muchas
  distribuciones no tienen como valor predeterminado; `sudo sysctl kernel.yama.ptrace_scope=0`
  lo establece hasta el siguiente reinicio. No en Windows.
- **Rust, C y C++** conectan [CodeLLDB](/docs/rust#debugging) al proceso por
  su id de proceso. Se aplica el mismo ajuste `ptrace_scope`. Un programa de macOS guarda su información de depuración
  fuera del ejecutable, así que no aparece ahí.

## Adjuntar a un programa remoto

**Depurar: Adjuntar a un programa remoto…** (`debug.attachRemote`, también en **Ejecutar ▸
Iniciar y conectar**) depura un programa C, C++ o Rust que se ejecuta en otra
máquina, en un contenedor o en una placa con un servidor de depuración: inícialo allí
con `gdbserver :2345 ./app` (o `lldb-server gdbserver :2345 ./app`). Editora
pide la dirección del servidor, como `board:2345` (un puerto solo significa esta
máquina), y después el programa aquí: la misma compilación, con sus símbolos de depuración,
para que el depurador conozca sus funciones y líneas de código fuente. Por último, cuando el programa
se compiló en otra carpeta allí, como `/build/app` en un contenedor,
indica esa carpeta, y déjala en blanco cuando las rutas son las mismas: el depurador
la asigna entonces a tu proyecto (o a la carpeta del programa) para que tus puntos de interrupción
se vinculen y cada parada abra el archivo aquí. Las respuestas se vuelven a ofrecer la
próxima vez.

C y C++ se conectan con el depurador elegido para ellos en **Ajustes →
Depuración** (CodeLLDB o GDB); Rust con CodeLLDB. El servidor retiene el
programa antes de su primera instrucción: Editora lo deja seguir hasta tus
puntos de interrupción en lugar de mostrar esa parada. **Detener** termina el programa, y el
servidor con él.

Una configuración `cppdbg` de [launch.json](#launchjson-configurations) con
`miDebuggerServerAddress`, o una conexión `gdb` con un `target`, se conecta de la
misma forma, como en VS Code. Su `sourceFileMap` asigna las carpetas, en GDB y en
CodeLLDB por igual (una configuración `lldb` tiene el `sourceMap` propio de CodeLLDB):

```json
"sourceFileMap": { "/build/app": "${workspaceFolder}" }
```

## Adjuntar a un programa Go remoto

**Depurar: Adjuntar a Delve remoto…** (`debug.attachRemoteGo`, también en **Ejecutar ▸
Iniciar y conectar**) depura un programa Go que se ejecuta con el servidor sin interfaz
de Delve en otra máquina, en un contenedor o en esta. Inícialo allí con:

```sh
dlv debug --headless --listen=:2345 --accept-multiclient ./cmd/app
```

`dlv exec --headless … ./app` ejecuta un binario que compilaste tú (con
`-gcflags="all=-N -l"` para el mejor paso a paso), y
`dlv attach --headless … <pid>` toma un programa que ya está en ejecución. Editora pide la
dirección del servidor, como `box:2345` (un puerto solo significa esta máquina). Cuando el
programa se compiló desde otra carpeta allí, como `/app` en un
contenedor, indica esa carpeta a continuación, y déjala en blanco cuando las rutas son las
mismas: Delve asigna entonces los archivos de tu proyecto a esa carpeta y viceversa, para que tus
puntos de interrupción se vinculen y cada parada abra el archivo aquí. Ambas respuestas se vuelven a ofrecer
la próxima vez. Editora no necesita un Delve propio para esto: habla con
el servidor.

Delve mantiene el programa en espera hasta que te conectas; después sigue hasta tus
puntos de interrupción. **Detener** quita tus puntos de interrupción, deja que el programa siga y
se desconecta. Con `--accept-multiclient` el servidor se queda, así que puedes volver a conectarte
más tarde; sin él, el servidor termina cuando detienes, y termina con él un programa que
inició (`dlv debug`, `dlv exec`).

Una configuración `go` de [launch.json](#launchjson-configurations) con
`"mode": "remote"`, un `port` y, si no es esta máquina, un `host`,
se conecta de la misma forma, como en VS Code; su `substitutePath` asigna las carpetas:

```json
{
  "name": "Container",
  "type": "go",
  "request": "attach",
  "mode": "remote",
  "host": "127.0.0.1",
  "port": 2345,
  "substitutePath": [{ "from": "${workspaceFolder}", "to": "/app" }]
}
```

## Abrir un volcado de memoria

**Depurar: Abrir volcado de memoria…** (`debug.openCoreDump`, también en **Ejecutar ▸ Iniciar y
conectar**) abre el archivo core que dejó un programa **Go**, **C**, **C++** o **Rust**
que se bloqueó, o uno creado con `gcore`, como hacen GoLand y CLion. Elige
el archivo core; en Linux, el programa del que es la memoria aparece nombrado dentro del
core, así que Editora lo encuentra. Si no, o cuando el programa se ha movido desde entonces,
Editora pide también el programa. Un core de Go se abre en [Delve](/docs/go#debugging),
los demás en [CodeLLDB](/docs/rust#debugging).

La sesión se abre detenida donde el programa falló, con la señal en la
línea de estado de la ventana Depurar, como *Volcado de memoria: SIGSEGV…*. La parada muestra el
primer marco del código propio del programa, no el marco del runtime o de la biblioteca de C
que lanzó la señal, así que la línea que se dibuja como fallo es tu línea. Todos
los hilos están ahí con su pila de llamadas y sus variables, y la
[evaluación](/docs/debugging-values#evaluating-expressions), las [inspecciones](/docs/debugging-values#watches), la
[vista de hilos](/docs/debugging-threads#threads-view) y el [volcado de hilos](/docs/debugging-threads#thread-dump) funcionan como en cualquier
parada.

Un core es la memoria de un programa que ha terminado, así que no se puede ejecutar: Continuar,
los pasos, Ejecutar hasta el cursor, Saltar a la línea, Reiniciar marco y Reanudar hilo están
desactivados, y su información sobre herramientas y la paleta de comandos dicen por qué. Una
[configuración de launch.json](#launchjson-configurations) que abre un core, como
el `"mode": "core"` de Delve, se trata de la misma forma.

---
title: Depuración
description: "Empieza a depurar mediante el Debug Adapter Protocol: la ventana Depurar, sus teclas y su consola, y todos los comandos y menús del depurador."
source: 74f8dddb1091
---

Editora depura [**Java**](/docs/java#debugging), [**Python**](/docs/python#debugging),
[**JavaScript y TypeScript**](/docs/javascript-typescript#debugging) (Node.js y navegadores),
[**Groovy**](/docs/groovy#debugging), [**Kotlin**](/docs/kotlin#debugging),
[**Clojure**](/docs/clojure#debugging), [**Scala**](/docs/scala#debugging), [**Go**](/docs/go#debugging),
[**Rust**](/docs/rust#debugging), [**C y C++**](/docs/c-cpp#debugging),
[**C#**](/docs/csharp#debugging), [**Ruby**](/docs/ruby#debugging),
[**PHP**](/docs/php#debugging), [**Bash**](/docs/shell#debugging),
[**Elixir**](/docs/elixir#debugging), [**PowerShell**](/docs/powershell#debugging),
[**Dart y Flutter**](/docs/dart#debugging) y [**Lua**](/docs/lua#debugging) mediante el Debug Adapter Protocol, con una ventana de herramientas Depurar al estilo de IntelliJ (`M-g d` en Emacs,
Ctrl+Shift+Y en CUA y Sublime Text, Ctrl+Shift+D en VS Code, Alt+5 en
IntelliJ IDEA; ⌘ en lugar de Ctrl, y ⌘5 en IntelliJ IDEA, en macOS). La depuración
está **activada de forma predeterminada**, y el depurador de cada lenguaje se inicia en cuanto se
encuentra su adaptador ([Instalar adaptadores](/docs/debugging-adapters#installing-adapters)); el interruptor es **Activar
la depuración (DAP)** en **Ajustes → Depuración**. Las configuraciones del
`.vscode/launch.json` de un proyecto se inician como las inicia VS Code
([Configuraciones de launch.json](/docs/debugging-sessions#launchjson-configurations)), y se puede añadir
cualquier otro depurador que hable el protocolo
([Adaptadores de depuración propios](/docs/debugging-adapters#debug-adapters-of-your-own)). Se pueden
depurar varios programas a la vez, cada uno en su propia sesión
([Varias sesiones](/docs/debugging-sessions#several-sessions)), y un [compuesto](/docs/debugging-sessions#compounds) inicia
varios juntos. Los scripts de shells distintos de Bash, como zsh o fish,
no se pueden depurar; [Ejecutar con traza](/docs/run-debug#run-with-trace) muestra cada línea de un
script a medida que se ejecuta.

Esta página explica cómo iniciar una sesión y describe la ventana Depurar y todos los comandos
del depurador; las sesiones, los puntos de interrupción, los valores, los hilos y los adaptadores tienen cada uno
su propia página ([Más sobre la depuración](#more-on-debugging)). La configuración propia de cada lenguaje,
la depuración de pruebas y sus particularidades están en su página, en **Lenguajes** en la barra lateral.

## Empezar a depurar

1. **Pon un punto de interrupción** en la línea donde el programa debe detenerse: haz clic en la
   franja a la izquierda de los números de línea, o usa **Depurar: Alternar punto de interrupción**
   (`debug.toggleBreakpoint`) en la línea del cursor. Su tecla es F9 en los mapas de teclado de VS
   Code, CUA y Sublime Text, Ctrl+F8 (⌘F8 en macOS) en el mapa de teclado de IntelliJ
   IDEA, y `C-c C-b` en Emacs. Un punto marca la línea.
2. **Inicia el programa** con el depurador mediante **Depurar: Iniciar / Continuar**
   (`debug.start`): F5 en los mapas de teclado de VS Code, CUA y Sublime Text, Shift+F9
   (⌃D en macOS) en el mapa de teclado de IntelliJ IDEA, y `C-c C-d d` en Emacs.
   Depura el archivo actual, como hace **Depurar archivo** en el menú contextual del
   editor. En un proyecto Maven o Gradle, **Depurar: Depurar clase principal…**
   (`debug.mainClass`) elige en cambio una clase principal.
3. Cuando el programa llega al punto de interrupción, se detiene ahí: la línea queda marcada
   y se abre la [ventana Depurar](#the-debug-window) con la pila de llamadas, las
   variables y la consola. Recorre el código con Saltar, Entrar
   y Salir, sigue hasta el siguiente punto de interrupción con Iniciar / Continuar, y termina
   la sesión con Detener. Las teclas están en
   [Comandos y menús](#commands-and-menus).

Lo que Iniciar / Continuar ejecuta para un archivo, como una prueba, el servidor de una aplicación web o un
script, está en la página de cada lenguaje, en **Lenguajes**. Para iniciar una sesión
de otra forma, desde una configuración de launch.json, una configuración de ejecución guardada o un
programa que ya está en ejecución, consulta [Iniciar una sesión](/docs/debugging-sessions).

Cuando un archivo no se puede depurar, la barra de estado dice por qué y qué hacer: la depuración de Python
o de JavaScript está desactivada, no se encontró debugpy para el intérprete
de Python, o no se encontró vscode-js-debug o Node.js.

## La ventana Depurar

![Un programa Java en pausa en un punto de interrupción de Shelf.java con la ventana de herramientas Depurar debajo: la pila de llamadas, un árbol de variables con la lista items desplegada y la consola](/screenshots/features/debugging.png "En pausa en un punto de interrupción: pila de llamadas, variables y consola en la ventana Depurar.")

La ventana Depurar tiene una vista de hilos y pila de llamadas, un árbol de variables que se carga bajo demanda, con
**cambio de valor**, **inspecciones**, un [campo de evaluación](/docs/debugging-values#evaluating-expressions) y una
consola. Mientras el programa está suspendido, aparecen **valores
en línea** tras cada línea, y al pasar el puntero sobre una variable se muestra su valor.
Al pasar sobre un atributo se muestra la expresión entera: la `x` de `p.x` muestra
`p.x`, no una variable llamada `x`. El puntero se detiene en una llamada o en un índice, así que
nunca ejecuta código.

En Variables y en las inspecciones, el nombre, el valor y el tipo de cada fila se colorean como
código en el tema actual del editor: cadenas, números, constantes como `true`,
`null` y `None`, y nombres de tipo, incluido cada elemento de un valor de lista o
diccionario. Una inspección que no se puede evaluar muestra en su lugar el mensaje del depurador en cursiva
roja.

Cuando el panel es lo bastante ancho, la pila de llamadas, las variables y la consola quedan una al lado
de otra; se apilan cuando es estrecho. Una pila de llamadas profunda muestra primero sus 50 marcos
superiores, y más cuando los pides ([La pila de llamadas](/docs/debugging-values#the-call-stack)). La
consola ajusta las líneas largas.
Se vacía en cada inicio y se conserva cuando termina la sesión, y su
menú contextual tiene **Limpiar consola**. La tecla Buscar de tu mapa de teclado en la consola,
o **Depurar: Buscar en la consola** (`debug.findInConsole`) desde cualquier sitio, abre una
barra de búsqueda sobre ella que busca mientras escribes: Intro va a la coincidencia siguiente,
Shift+Intro a la anterior, y ejecutar de nuevo el comando también va a la
siguiente. Guarda los últimos 200.000 caracteres;
cuando se descartó salida más antigua, la línea de estado de la ventana Depurar lo dice.

Un indicador giratorio junto al estado de la ventana Depurar gira mientras se ejecuta la compilación previa al inicio,
el inicio de la sesión o el programa, y se detiene mientras el programa está en
pausa (en un punto de interrupción, un paso o Pausar). Pausar solo funciona con un programa en ejecución,
así que aparece atenuado mientras el programa está en pausa, iniciándose o
compilándose. En Java, Pausar detiene todos los hilos del programa, y Continuar los reanuda
todos (consulta [Hilos en un programa Java](/docs/java#threads-in-a-java-program)).
**Reiniciar** está desactivado para un depurador conectado a una ejecución de pruebas o de compilación (su
información sobre herramientas dice por qué); una sesión iniciada con *Depurar → Conectar* sí se puede
reiniciar.

### Con qué entorno de ejecución se ejecuta una sesión

Junto a ese estado, la ventana Depurar nombra el entorno de ejecución con el que se ejecuta el programa
depurado, como hace la [ventana Ejecutar](/docs/run-debug#which-runtime-a-program-runs-under): el
JDK de un inicio de Java, el Python con el que debugpy ejecuta el script, o el
Node.js de un inicio de JavaScript. El nombre desaparece cuando termina la sesión. Una
sesión iniciada con *Depurar → Conectar* no muestra ninguno, porque el programa ya
estaba en ejecución.

### Teclas en la ventana Depurar

Iniciar una sesión o detenerse en un punto de interrupción nunca lleva el foco del teclado
a la ventana Depurar: el foco se queda en el editor, con el cursor en la
línea detenida. Una parada vuelve a abrir la ventana Depurar si la habías cerrado.

Cuando haces clic en la ventana Depurar, teclas sueltas controlan la sesión, como en
gdb:

| Tecla | Acción |
| --- | --- |
| `c` | Iniciar o continuar |
| `p` | Pausar |
| `n` | Saltar (step over) |
| `s` | Entrar (step into) |
| `f` | Salir (step out, finish) |
| `u` | Ejecutar hasta el cursor |
| `b` | [Paso atrás](/docs/debugging-values#stepping-backward) |
| Shift+C | [Continuar hacia atrás](/docs/debugging-values#stepping-backward) |
| Shift+K | Detener |
| Shift+R | Reiniciar |

Detener y Reiniciar necesitan Shift, así que una `k` o una `r` tecleadas por error en una lista no le hacen nada
al programa. Las teclas no se aplican mientras escribes en el campo de evaluación o en
el campo de entrada de la consola.
Avanzar paso a paso mantiene el foco en la ventana Depurar, así que puedes dar un paso tras otro.
La información sobre herramientas de un botón de la barra muestra tanto su tecla en tu mapa de teclado como su tecla en la
ventana Depurar, por ejemplo «Saltar (F10 · en esta ventana: N)».

### Entrada del programa en la consola de depuración

Un programa **Java**, **Python**, **JavaScript** o **Rust** depurado puede leer su
entrada estándar desde la consola de depuración, así que un programa Python que llama a `input()` espera
una línea escrita allí.
El campo hace una de dos cosas, y su indicación dice cuál:

- Mientras el programa **se ejecuta**, Intro envía la línea al programa (una línea
  vacía cuenta).
- Mientras está **en pausa**, Intro evalúa una expresión.

El campo acepta las teclas de edición de tu mapa de teclado, como los
[campos de evaluación](/docs/debugging-values#typing-an-expression).

Termina la entrada con `Ctrl+D` en el campo, con el menú contextual de la consola o con
*Depurar: Finalizar la entrada del programa (EOF)* (`debug.endProgramInput`).

En este modo, Editora inicia el programa él mismo en lugar de dejárselo al
depurador, y lo detiene con Detener, Reiniciar, un nuevo inicio, un inicio fallido o
al cerrar la ventana. La sesión termina cuando el programa sale, después de su última
salida, y la consola indica el código de salida. La salida de un programa Python no
usa búfer, así que una indicación aparece antes de que el programa espere. Las líneas escritas en stdout
y stderr casi en el mismo momento pueden aparecer en cualquier orden.

Está **activado de forma predeterminada**. El interruptor, **Ejecutar el programa depurado en la consola
de depuración (entrada del programa)**, está en la tarjeta **Programas depurados** de
**Ajustes → Depuración** (o usa
*Depurar: Alternar la entrada del programa en la consola de depuración*,
`debug.toggleProgramConsole`) y surte efecto en el siguiente inicio. Se aplica
a un programa Java o Rust iniciado, y a un programa Python o JavaScript
iniciado en este equipo; un archivo Python o JavaScript en un host remoto, en WSL o en un
contenedor no se ve afectado, y tampoco las sesiones conectadas.

**Ejecutar el programa en una pestaña de Terminal**, justo debajo, ejecuta ese programa
en una pestaña de la ventana de herramientas [Terminal](/docs/terminal#run-and-debug-programs-in-a-terminal)
en lugar de en la consola de depuración. Úsalo para un programa que dibuja en
la pantalla, lee teclas sueltas o pide una contraseña. Su salida y su entrada están
entonces en esa pestaña, que se titula *Depurar: \<file\>* y se queda cuando el programa
termina. La primera línea de la consola de depuración nombra la pestaña. La salida del programa sigue
terminando la sesión, y Detener termina el programa. Está desactivado de forma predeterminada y necesita
activado el interruptor de la consola del programa.

Con el interruptor desactivado, el depurador inicia él mismo un programa Java. Un programa que
imprime mucho recibe entonces su salida en la consola mucho después de escribirla; la
sesión termina, y aparece la línea de salida, cuando ha llegado lo último de ella. Hasta
entonces, el estado de la ventana Depurar dice *Programa terminado, la salida sigue llegando*. La
consola sigue indicando el código de salida del programa en Linux y macOS cuando el
programa se ejecuta en esta máquina. En Windows, y en un host remoto, en WSL o en un contenedor,
dice «El programa ha terminado.» en su lugar. La salida de un programa JavaScript, incluido
`process.stdout.write`, sigue llegando a la consola, pero el programa no puede leer
entrada.

### Valores y grupos en la consola de depuración

Un objeto en la consola de depuración se puede abrir en el sitio, como en el árbol
Variables. Una línea que empieza por ▸ tiene campos: haz clic en ella, o lleva el cursor a ella
y pulsa Intro, para mostrarlos sangrados debajo. Un campo con campos propios
se abre de la misma forma, y un segundo clic cierra el valor. Esto funciona con:

- Una expresión que evalúas en la consola mientras el programa está en pausa, con
  cualquier depurador. Si el depurador ya no tiene el valor después de que el programa
  siga (java-debug los olvida), al abrirlo lo dice.
- Un objeto que registra un programa JavaScript (`console.log("user", user)`), cuando el
  depurador de JavaScript informa de la propia llamada: en un navegador, y cuando te
  conectas a Node.js.

Cuando el depurador de JavaScript informa de un `console.log`, también muestra:

- **Grupos.** Las líneas de `console.group()` aparecen sangradas bajo su etiqueta,
  en la que puedes hacer clic para plegar y desplegar una vez que el grupo ha terminado.
  Un grupo `console.groupCollapsed()` se pliega solo al terminar.
- **Origen.** El archivo y la línea que imprimieron la línea, tras su texto
  (`app.js:12`). Haz clic en él para abrir esa línea.

Un programa Node.js que inicia Editora muestra su propia salida como texto, así que
los objetos registrados también se muestran ahí como texto plano. Para abrirlos en el sitio, inicia el
programa con `--inspect` y usa [Adjuntar a un proceso](/docs/debugging-sessions#attach-to-process).
Las expresiones que evalúas mientras el programa está en pausa se abren en el sitio en ambos casos.

## Comandos y menús

Cada acción del depurador es un comando, así que está en la paleta y se le puede asignar una
tecla en Ajustes → Mapas de teclado.

Cuando un archivo no se puede depurar porque su depurador no está instalado, y
Editora puede instalarlo, el archivo muestra un aviso con un botón **Instalar…**.
**Depurar: Mostrar registro del adaptador de depuración** (`debug.showAdapterLog`) abre lo que el
depurador de la última sesión escribió en su salida de errores; cuando una sesión termina
porque su depurador salió, el mensaje nombra el depurador y añade sus últimas
líneas.

El menú **Ejecutar** atenúa lo que la ventana no puede usar, y dice por qué cuando señalas
la fila:

- Una fila que solo sirve para algunos lenguajes los nombra: **Depurar clase principal (Java)…**,
  **Adjuntar a Delve remoto (Go)…**, **Escuchar a Xdebug (PHP)**, **Depurar en el
  navegador (JavaScript)…**, **Alternar punto de interrupción de método (Java)**. Aparece atenuada
  mientras está delante un archivo de otro lenguaje, o una sesión de otro depurador.
  Sin ningún archivo depurable y sin sesión, las filas de inicio siguen activas.
- Las filas de puntos de interrupción aparecen atenuadas en un archivo en el que el depurador no puede detenerse.
- Mientras se ejecuta una sesión, las filas que su depurador no ofrece aparecen atenuadas: Entrar
  de forma selectiva, los pasos por instrucción, Reiniciar marco, Desensamblado, Memoria, Fuentes
  cargadas, Módulos y los logpoints, según el depurador.

| Acción | Comando | Tecla de Emacs | Otros mapas de teclado |
| --- | --- | --- | --- |
| Iniciar / continuar | `debug.start` | `C-c C-d d` | CUA, Sublime Text, VS Code: F5; IntelliJ: Shift+F9 |
| Continuar | `debug.continue` | `C-c C-d c` | IntelliJ: F9 |
| Pausar | `debug.pause` | `C-c C-d p` | CUA, VS Code: F6 |
| Detener | `debug.stop` | `C-c C-d k` | CUA, Sublime Text, VS Code: Shift+F5; IntelliJ: Ctrl+F2 |
| Detener todas las sesiones ([Varias sesiones](/docs/debugging-sessions#several-sessions)) | `debug.stopAll` | (paleta) | — |
| Reiniciar | `debug.restart` | `C-c C-d r` | CUA, Sublime Text, VS Code: Ctrl+Shift+F5; IntelliJ: Ctrl+F5 |
| Saltar (step over) | `debug.stepOver` | `C-c C-d n` | CUA, Sublime Text, VS Code: F10; IntelliJ: F8 |
| Entrar (step into) | `debug.stepInto` | `C-c C-d i` | VS Code: F11; CUA, Sublime Text: F11 en pausa (si no, pantalla completa); IntelliJ: F7 |
| Salir (step out) | `debug.stepOut` | `C-c C-d o` | CUA, Sublime Text, VS Code: Shift+F11; IntelliJ: Shift+F8 |
| Saltar / entrar una instrucción de máquina ([Desensamblado](/docs/debugging-threads#disassembly-and-memory)) | `debug.stepOverInstruction`, `debug.stepIntoInstruction` | (paleta) | — |
| Ejecutar hasta el cursor | `debug.runToCursor` | `C-c C-d u` | IntelliJ: Alt+F9 |
| Ejecutar hasta el cursor pasando por alto todos los puntos de interrupción | `debug.forceRunToCursor` | `C-c C-d S-u` | IntelliJ: Ctrl+Alt+F9 |
| Saltar a una línea | `debug.jumpToLine` | `C-c C-d j` | — |
| Hacer que Entrar pase por encima del código de un marco ([No entrar](/docs/debugging-values#dont-step-into)) | `debug.dontStepIntoFrame` | (paleta) | — |
| [Paso atrás o continuar hacia atrás](/docs/debugging-values#stepping-backward) | `debug.stepBack`, `debug.reverseContinue` | (paleta) | — |
| Hacer que GDB grabe el programa ([Grabar la ejecución](/docs/debugging-values#stepping-backward)) | `debug.toggleRecording` | (paleta) | — |
| Alternar punto de interrupción | `debug.toggleBreakpoint` | `C-c C-b` | CUA, Sublime Text, VS Code: F9; IntelliJ: Ctrl+F8 |
| Alternar punto de interrupción temporal | `debug.toggleTemporaryBreakpoint` | `C-c C-d 1` | IntelliJ: Ctrl+Alt+Shift+F8 |
| Alternar [punto de interrupción de registro](/docs/debugging-breakpoints#recording-breakpoints) | `debug.toggleRecordingBreakpoint` | (paleta) | — |
| Alternar punto de interrupción de método (Java) | `debug.toggleMethodBreakpoint` | `C-c C-d S-m` | — |
| Alternar punto de vigilancia de campo (Java) | `debug.toggleFieldWatchpoint` | `C-c C-d S-w` | — |
| Alternar [punto de interrupción en lambda](/docs/debugging-breakpoints#lambda-breakpoints) (Java, JavaScript, TypeScript) | `debug.toggleLambdaBreakpoint` | `C-c C-d S-l` | CUA, Sublime Text, VS Code: Shift+F9 |
| Alternar [punto de interrupción en línea](/docs/debugging-breakpoints#inline-breakpoints) (JavaScript, TypeScript, Java) | `debug.toggleInlineBreakpoint` | (paleta) | — |
| Editar punto de interrupción | `debug.editBreakpoint` | `C-c C-d e` | — |
| Añadir un [logpoint](/docs/debugging-breakpoints#logpoints) | `debug.addLogpoint` | `C-c C-d g` | — |
| Añadir un [punto de interrupción activado](/docs/debugging-breakpoints#triggered-breakpoints) que espera a otro | `debug.addTriggeredBreakpoint` | (paleta) | — |
| Poner el punto de interrupción de la línea del cursor en un [grupo](/docs/debugging-breakpoints#breakpoint-groups) | `debug.moveBreakpointToGroup` | (paleta) | — |
| Activar o desactivar los puntos de interrupción de un grupo | `debug.toggleBreakpointGroup` | (paleta) | — |
| [Exportar o importar puntos de interrupción](/docs/debugging-breakpoints#exporting-and-importing-breakpoints) | `debug.exportBreakpoints`, `debug.importBreakpoints` | (paleta) | — |
| Elegir los puntos de interrupción de excepciones | `debug.toggleExceptionBreakpoints` | (paleta) | — |
| Dar a un filtro de excepciones una [condición que comprueba el depurador](/docs/debugging-breakpoints#exception-filter-conditions) | `debug.exceptionFilterCondition` | (paleta) | — |
| Detenerse en una excepción [de un tipo que indicas](/docs/debugging-breakpoints#exception-breakpoints-by-type) | `debug.addExceptionBreakpoint` | (paleta) | — |
| Volver a mostrar la [tarjeta de excepción](/docs/debugging-breakpoints#exception-card) | `debug.showException` | (paleta) | — |
| Depurar el archivo actual por sí solo, como hace **Depurar archivo** | `debug.debugFile` | (paleta) | — |
| Depurar una clase principal del proyecto | `debug.mainClass` | (paleta) | — |
| Depurar la clase principal en la que está el cursor | `debug.mainClassAtCaret` | (paleta) | — |
| Depurar una configuración de ejecución guardada | `debug.config` | (paleta) | — |
| Iniciar una [configuración de launch.json](/docs/debugging-sessions#launchjson-configurations) | `debug.startConfiguration` | (paleta) | — |
| Iniciar un [compuesto](/docs/debugging-sessions#compounds) | `debug.startCompound` | (paleta) | — |
| Crear o cambiar los compuestos del proyecto | `debug.editCompounds` | (paleta) | — |
| Abrir [`debug-adapters.json`](/docs/debugging-adapters#debug-adapters-of-your-own) | `debug.editCustomAdapters` | (paleta) | — |
| Depurar con la herramienta de compilación | `debug.viaBuild` | (paleta) | — |
| Conectar a una JVM o un Node.js en ejecución | `debug.attach` | `C-c C-d a` | — |
| Conectar a un programa de esta máquina ([Adjuntar a un proceso](/docs/debugging-sessions#attach-to-process)) | `debug.attachToProcess` | (paleta) | — |
| Conectar a un programa bajo gdbserver en otro lugar ([Adjuntar a un programa remoto](/docs/debugging-sessions#attach-to-a-remote-program)) | `debug.attachRemote` | (paleta) | — |
| Conectar a un programa Go bajo un Delve sin interfaz ([Adjuntar a Delve remoto](/docs/debugging-sessions#attach-to-a-remote-go-program)) | `debug.attachRemoteGo` | (paleta) | — |
| Volver a conectar a la última dirección | `debug.reattach` | `C-c C-d S-a` | — |
| Abrir un [volcado de memoria](/docs/debugging-sessions#opening-a-core-dump) | `debug.openCoreDump` | (paleta) | — |
| [Escuchar a Xdebug](/docs/php#debugging) | `debug.listenXdebug` | (paleta) | — |
| Abrir la [ventana Evaluar](/docs/debugging-values#the-evaluate-window) | `debug.evaluate` | `C-c C-d x` | IntelliJ: Alt+F8 |
| Ir al [campo de evaluación](/docs/debugging-values#the-evaluate-field-in-variables) de Variables | `debug.focusEvaluate` | (paleta) | — |
| Fijar un valor a la línea del cursor ([valores fijados](/docs/debugging-values#pinned-values)) | `debug.pinValue` | (paleta) | — |
| Quitar los valores fijados en la línea del cursor | `debug.unpinLine` | (paleta) | — |
| Mostrar los números en hexadecimal | `debug.toggleHex` | (paleta) | — |
| Mostrar un número en otra base ([Mostrar valor como](/docs/debugging-values#show-value-as)) | `debug.showSelectedAsHex`, `debug.showSelectedAsDecimal`, `debug.showSelectedAsBinary`, `debug.showSelectedAsOctal`, `debug.showSelectedAsCharacter`, `debug.showSelectedAsDefault` | (paleta) | — |
| Mostrar los valores sin tus [renderizadores de tipos](/docs/debugging-values#type-renderers) | `debug.muteRenderers` | (paleta) | — |
| Mostrar todos los hilos ([vista de hilos](/docs/debugging-threads#threads-view)) | `debug.threads` | (paleta) | — |
| Ocultar o listar las goroutines del runtime de Go, o filtrarlas ([Goroutines](/docs/go#goroutines)) | `debug.toggleRuntimeGoroutines`, `debug.filterGoroutines` | (paleta) | — |
| Tomar un [volcado de hilos](/docs/debugging-threads#thread-dump) | `debug.threadDump` | (paleta) | — |
| Dibujar la pila de todos los hilos como un solo árbol ([Pilas en paralelo](/docs/debugging-threads#parallel-stacks)) | `debug.parallelStacks` | (paleta) | — |
| Ir atrás o adelante por las paradas anteriores ([Historial de depuración](/docs/debugging-threads#debug-history)) | `debug.historyBack`, `debug.historyForward` | (paleta) | — |
| Listar las paradas de la sesión | `debug.showHistory` | (paleta) | — |
| Mostrar la [vista Desensamblado o Memoria](/docs/debugging-threads#disassembly-and-memory) | `debug.showDisassembly`, `debug.showMemory` | (paleta) | — |
| Listar las [fuentes cargadas o los módulos](/docs/debugging-threads#loaded-sources-and-modules) del programa | `debug.loadedSources`, `debug.modules` | (paleta) | — |
| Activar o desactivar el depurador de cualquier lenguaje, salvo el de Java y el de Firefox | `debug.toggleAdapter` | (paleta) | — |
| Establecer la ruta de un adaptador | `debug.setAdapterPath` | (paleta) | — |
| Cambiar un ajuste de **Ajustes → Depuración** | `debug.changeSetting` | (paleta) | — |

La columna **Tecla de Emacs** es el mapa de teclado de Emacs predeterminado; **Otros mapas de teclado** da
los atajos que asignan los mapas de teclado de CUA, Sublime Text, VS Code e IntelliJ IDEA (— donde
ninguno lo hace). En macOS, la mayoría usan ⌘ en lugar de Ctrl; la
[referencia de atajos de teclado](/keybindings) lista todos los mapas de teclado, y
[Teclas del depurador](/docs/keymaps#debugger-keys) los compara.

Los comandos de paso también son
botones de la ventana Depurar, y la mayoría de las acciones del depurador están en el menú **Ejecutar**.
Su nivel superior tiene Iniciar / Continuar, Depurar clase principal, Conectar, Detener, Detener todas
y Reiniciar. El resto está en cuatro submenús:

- **Iniciar y conectar**: Ejecutar y Depurar la configuración seleccionada (`run.selectedConfig`, `debug.selectedConfig`), Iniciar
  configuración, Iniciar compuesto, Editar compuestos, Adjuntar a un proceso, Adjuntar a un
  programa remoto, Adjuntar a Delve remoto, Volver a conectar, Abrir volcado de memoria, Escuchar a
  Xdebug, Depurar en el navegador y Adjuntar al navegador.
- **Paso a paso**: Pausar, los pasos por línea o por instrucción, Entrar de forma selectiva
  ([Java](/docs/java#stepping-through-java-code)), Ejecutar hasta el cursor, Forzar ejecución hasta el
  cursor, Reiniciar marco, No entrar aquí, y Grabar la ejecución, Paso atrás
  y Continuar hacia atrás.
- **Puntos de interrupción**: Alternar punto de interrupción y los demás tipos de punto de interrupción (con
  los logpoints y los puntos de interrupción activados), Editar punto de interrupción, la lista de puntos de interrupción,
  los grupos, exportar e importar, Silenciar puntos de interrupción, los puntos de interrupción de excepciones y
  Añadir punto de interrupción de excepción.
- **Depurador**: Aplicar cambios de código, evaluar, inspecciones, valores fijados,
  valores hexadecimales, Silenciar los renderizadores de tipos, Mostrar excepción, el historial de depuración, la
  vista de hilos, Volcado de hilos, Pilas en paralelo, las vistas Fuentes cargadas, Módulos,
  Desensamblado y Memoria, y Editar los adaptadores de depuración.

## Más sobre la depuración

El resto del depurador tiene sus propias páginas:

- [Sesiones de depuración y conexión](/docs/debugging-sessions): varias sesiones a la vez, configuraciones de launch.json, compuestos, conectarse a un programa en ejecución o remoto, y abrir un volcado de memoria.
- [Puntos de interrupción](/docs/debugging-breakpoints): puntos de interrupción de línea, condicionales, logpoints, temporales, activados, en lambda, en línea, de método, de campo y de excepción, y cómo gestionarlos, agruparlos y compartirlos.
- [Paso a paso e inspección de valores](/docs/debugging-values): avanzar paso a paso, ejecutar hasta el cursor y retroceder; el árbol Variables, las inspecciones, la evaluación de expresiones y las formas de ver un valor.
- [Hilos, historial y memoria](/docs/debugging-threads): el historial de depuración, la vista de hilos, los volcados de hilos, las pilas en paralelo, el desensamblado y la memoria, las fuentes cargadas y el código sin archivo.
- [Adaptadores de depuración y depuración remota](/docs/debugging-adapters): instalar el adaptador de depuración de cada lenguaje, añadir un depurador propio y depurar en un host remoto, en un contenedor o en WSL.

## Páginas relacionadas

Para enviar peticiones HTTP desde archivos `.http`, consulta el
[Cliente HTTP](/docs/http-client). Para las tareas de Maven, Gradle, npm, Cargo, Go, sbt,
Mill, Scala CLI, Clojure CLI, Leiningen y Babashka, consulta
[Herramientas de compilación](/docs/build-tools). La primera compilación en una carpeta, con wrapper o
sin él, te pide primero que [confíes en la carpeta](/docs/trusted-folders),
porque la compilación ejecuta código que aporta el repositorio; solo las compilaciones de Go no
lo preguntan, ya que `go build` nunca ejecuta el código de un módulo.

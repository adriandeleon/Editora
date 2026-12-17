---
title: ADE (sesiones de agente)
description: "Una segunda ventana de Editora organizada en torno a las sesiones de agente: una lista de ellas de todos los proyectos, cada una en un worktree de Git propio, con su plan, sus diferencias, su terminal, sus archivos, sus pruebas y sus problemas junto a la transcripción."
source: f1d5413a2915
---

El **ADE** (entorno de desarrollo agéntico) es un segundo tipo de ventana de
Editora, hecho para ejecutar agentes de programación. Mientras que la ventana
del IDE gira en torno a tus archivos, el ADE gira en torno a las **sesiones**.
Una sesión es el nombre que da el ADE a un chat de agente, como lo llama el
panel Agente de IA del IDE. El ADE las lista de todos tus proyectos, muestra la
transcripción de la sesión abierta en el centro y, a su lado, un panel lateral
con lo que esa sesión está haciendo: su plan, sus cambios, un terminal en su
carpeta, sus pruebas y sus problemas.

Ejecuta los mismos agentes que el panel [Agente de IA](/docs/ai#ai-agent), en el
mismo Editora, sobre las mismas sesiones. Está en **alfa**: la cabecera lo
indica, y lo que aparece en [Lo que aún falta](#not-there-yet) todavía está por
llegar.

## Cuándo usarlo

| Usa el panel Agente de IA en una ventana del IDE cuando… | Usa el ADE cuando… |
| --- | --- |
| trabajas tú en el código y pides ayuda al agente de forma puntual | el agente hace el trabajo y tú miras, respondes y revisas |
| te basta con una sesión a la vez | varias sesiones se ejecutan a la vez, en uno o en varios proyectos |
| quieres las ediciones del agente en tus buffers abiertos al momento | cada sesión debe trabajar en una rama propia, lejos de tus archivos |
| quieres avanzar tú mismo paso a paso con un depurador, o necesitas las herramientas de Spring o las propuestas de edición en la sesión | sobre todo lees transcripciones, respondes aprobaciones y conservas o deshaces fragmentos |

Puedes usar ambos. Una sesión iniciada en uno aparece en el otro, y abrir un
archivo desde el ADE te lleva a una ventana del IDE.

## Antes de empezar

El ADE ejecuta el agente que configuraste para el panel Agente de IA:

1. Activa la IA y el Agente de IA. Ambos están desactivados en un Editora nuevo.
   Mientras lo están, la ventana vacía del ADE y el diálogo **Nueva sesión**
   muestran **La IA está desactivada en Editora** con un botón **Activar IA**,
   que activa ambos, como hacen **Activar IA** y **Activar el agente de IA** en
   **Ajustes → IA** (consulta [Activarla](/docs/ai#turning-it-on)). El agente es
   un programa de tu equipo: envía tus prompts, y los archivos que lee, a su
   proveedor (Anthropic, en el caso de Claude Code). **Empezar** sigue
   desactivado hasta que la IA esté activada. La tarjeta de la ventana vacía
   también tiene **Dejar que los agentes usen las herramientas de Editora**,
   marcada: las sesiones reciben las herramientas propias de Editora
   (diagnósticos, navegación por el código, resultados de pruebas, el navegador)
   junto con la IA. Solo las sesiones del ADE pueden llegar a ellas: el
   [servidor MCP](/docs/mcp) para otros programas se queda como lo configuraste
   en Ajustes. Desmárcala para iniciar sesiones sin ellas.
2. Instala un agente ACP y comprueba su comando en **Ajustes → Agente de IA**.
   La ventana vacía del ADE lista los agentes que encontró en este equipo.
   Cuando no encuentra ninguno, explica cómo instalar Claude Code, con un enlace
   a la página de esta guía sobre cómo configurar un agente.

El botón principal de la ventana vacía es el primer paso que aún falta dar:
**Activar IA** mientras la IA está desactivada, ninguno mientras no se encuentra
ningún agente, y **Nueva sesión** después. En una ventana baja, su columna se
desplaza.

Si la IA se desactiva más tarde, al abrir una sesión o enviarle algo aparece *La
IA está desactivada, así que ningún agente puede ejecutarse*, con **Activar IA**
al lado.

Cuando el ADE es la primera ventana que Editora abre, su ventana vacía también
pregunta qué teclas conocen tus dedos, como hace la página de bienvenida del
IDE: elige un mapa de teclado o quédate con el que hay.

### Instrucciones permanentes

Lo que le dirías a cada agente, cada vez (*ejecuta las pruebas antes de decir que
has terminado*, *nunca hagas push sin preguntar*), va en tus instrucciones
permanentes. Ejecuta **ADE: Editar instrucciones permanentes** desde la paleta:
abre `agent.md` en tu carpeta de configuración de Editora, creado a partir de una
plantilla corta la primera vez. Un proyecto puede añadir las suyas en
`.editora/agent.md`, confirmado con él; donde las dos difieren, ganan las tuyas. El
agente de cada sesión nueva recibe ambas: Claude Code y el Agente de Editora en su
prompt de sistema, los demás agentes antes del primer prompt de la sesión. Cuando
un proyecto tiene un `AGENTS.md` y ningún `CLAUDE.md`, a Claude Code también se le
pide que lea `AGENTS.md`, cosa que no hace por sí mismo.

## Abrir el ADE

Hay una sola ventana del ADE por Editora. Ábrela de cualquiera de estas formas:

- Desde una ventana del IDE: **Ventana → Abrir ADE** (`window.openAde`),
  `Ctrl+Alt+A` (`⌥⌘A` en un Mac, `C-x 5 a` en el mapa de teclado Emacs). Se abre
  en el proyecto de esa ventana, o pasa al frente si ya está abierta.
- Desde la línea de comandos: `editora --ade` abre el ADE solo, y
  `editora --ade --project DIR` lo abre en un proyecto. Los archivos que nombres
  en la misma línea de comandos se abren en una ventana del IDE junto a él. Un
  segundo `editora --ade` mientras Editora se ejecuta trae al frente el ADE
  abierto.
- En cada inicio: **Ajustes → Espacio de trabajo → Inicio → Iniciar con** elige
  qué abre un inicio simple de `editora`: **IDE** (el predeterminado),
  **ADE (alfa)** o **Ambos**. **Ventana: Iniciar con…** (`window.setStartWith`)
  lo ajusta desde la paleta de comandos. `editora --ade` abre el ADE diga lo que
  diga este ajuste.

### Volver al IDE

La cabecera del ADE tiene un botón **Mostrar ventana del IDE**, y **Ventana →
Mostrar ventana del IDE** hace lo mismo. También lo hace el atajo que abrió el
ADE: `Ctrl+Alt+A` alterna entre las dos ventanas. Muestra la ventana del IDE en
la carpeta de la sesión que tienes abierta (su worktree, cuando lo tiene); sin
ninguna sesión abierta, en el proyecto del ADE cuando los
[Proyectos](/docs/workspace) están activados, si no en la última ventana del IDE
que usaste, y si no en una nueva. **Ventana → Mostrar la ventana del IDE en el
proyecto** abre el proyecto de la sesión en lugar de su worktree.

Un worktree se abre en el IDE como un proyecto temporal: no se añade a tu lista
de proyectos y se olvida cuando se cierra su ventana del IDE. Si ya tenías un
proyecto para esa carpeta, se usa ese, y se queda.

### Cómo se relacionan las dos ventanas

- **Una sola lista de sesiones.** La barra lateral del ADE y la lista
  [Chats](/docs/ai#chats) del panel del IDE son la misma lista. Una sesión
  añadida, renombrada, archivada o eliminada en una aparece en la otra al
  instante.
- **Un agente por sesión.** Una sesión que ejecuta una ventana del IDE se ve en
  vivo en el ADE: ambas muestran la misma transcripción, y un prompt escrito en
  cualquiera de ellas va al mismo agente. Volver a abrir en el IDE una sesión
  que ejecuta el ADE trae el ADE al frente con esa sesión en lugar de iniciar un
  segundo agente.
- **Los archivos se abren en el IDE.** Un enlace a un archivo en la
  transcripción, y **Mostrar en el IDE** en los paneles laterales, abren el
  archivo en la ventana del IDE de su carpeta, y abren una si hace falta.
- **Las ediciones llegan a tus buffers.** Cuando el agente cambia un archivo que
  tienes abierto en una ventana del IDE, el cambio va al buffer de esa ventana y
  se puede deshacer. Un archivo que no está abierto se escribe en disco, después
  de guardar una copia en el [Historial local](/docs/local-history).
- **Salir.** Editora se cierra cuando se cierra la última ventana de cualquiera
  de los dos tipos: cerrar la última ventana del IDE deja el ADE en marcha, y
  cerrar el ADE sin ninguna ventana del IDE abierta cierra Editora. **Archivo →
  Salir** pregunta "¿Salir de Editora?" e indica cuántos agentes están
  trabajando y qué terminales ejecutan un programa, ya que se detienen con él;
  después pregunta por los archivos sin guardar de las ventanas del IDE, como
  siempre. Con solo el ADE abierto, pregunta únicamente cuando algo se está
  ejecutando. Cerrar el ADE mientras hay sesiones trabajando pregunta primero
  (**Cerrar y detener**), y lo mismo archivar una sesión que está trabajando
  (**Archivar y detener**); las sesiones se quedan en la lista.

El ADE recuerda su tamaño, su posición y el ancho de las columnas y, para cada
sesión, el panel lateral que dejaste abierto y su ancho. El panel lateral
empieza cerrado, para que la transcripción tenga el espacio: una sesión nueva
empieza con él cerrado, y solo se abre cuando lo pides (consulta
[Paneles laterales](#side-panes)).

### La primera ejecución

Mientras el ADE no tiene ninguna sesión, su columna central lista tus
**Proyectos recientes**: hasta ocho proyectos del IDE, el que usaste más
recientemente primero, cada uno con su carpeta y la rama que tiene activa, bajo
el cuadro de la pantalla de inicio (consulta [Empezar una](#starting-one)).
Elige uno para seleccionarlo allí, con las teclas en el cuadro, u **Otra
carpeta…** para cualquier otra carpeta. Tab llega a cada fila y, mientras las
teclas están en la lista, de `1` a `9` pulsan las filas numeradas. Un lector de
pantalla lee cada fila como su proyecto, su carpeta y su rama. La lista
desaparece en cuanto tienes una sesión; la pantalla de inicio siempre está ahí.

## La ventana

![La ventana del ADE: la barra lateral Sesiones lista cinco sesiones bajo Editora y web, una trabajando, una esperándote y tres terminadas; la transcripción muestra un turno en curso, con filas de herramientas, la respuesta del agente y la lista de tareas fijada sobre el compositor; el panel Plan de la derecha muestra las mismas cuatro tareas, dos hechas](/screenshots/docs/ade-window.png "Cinco sesiones en dos proyectos. La abierta trabaja en su propio worktree, con su plan al lado.")

- **La barra lateral de sesiones**, a la izquierda, lista tus proyectos del
  IDE, cada uno con sus sesiones.
  **Ventana → Alternar la lista de sesiones** (`Ctrl+Shift+.`) la oculta o la
  muestra.
- **La transcripción**, en el centro, muestra la sesión abierta, con la
  [cabecera de la sesión](#the-session-header) encima y el compositor debajo.
  Con la [vista dividida](#two-sessions-side-by-side) abierta, muestra dos
  sesiones lado a lado, cada una con su propia cabecera.
- **El panel lateral**, a la derecha, muestra un panel cada vez, elegido en la
  franja de botones del borde derecho de la ventana. Está cerrado hasta que lo
  abres; mientras tanto, las insignias de la franja dicen lo que tiene cada
  panel.
- **La cabecera** lleva los menús (Archivo, Sesión, Ver, Ventana, Ayuda), el
  título, la etiqueta **Alfa** y **Mostrar ventana del IDE**. En un Mac, los
  menús están en la barra de menús del sistema. El título nombra la sesión que
  tienes abierta y su proyecto (*hello — calc*, o *hello — Sin proyecto*).
  Mientras hay sesiones que te esperan, una etiqueta ámbar **⚠ 2 en espera** se
  sitúa junto a **Mostrar ventana del IDE** y el título de la ventana empieza por
  *(2 en espera)*, así que la barra de tareas también lo muestra; haz clic en la
  etiqueta para ir a la siguiente (**Sesión: Ir a la siguiente que te
  espera**). El número también aparece en el icono de Editora en el Dock de
  macOS y en los docks de Linux que dibujan números (el de Ubuntu, Dash to Dock,
  KDE); en Windows, el botón de la barra de tareas parpadea cuando una sesión
  empieza a esperar mientras la ventana está detrás de otras.
- **La barra de estado** muestra mensajes a su izquierda, en ámbar cuando una
  sesión te espera y en rojo cuando hay un error. **Ver → Registro de mensajes**
  los guarda todos.

**Ver → Paleta de comandos** (`Ctrl+Shift+P`, `⇧⌘P` en un Mac, `M-x` en Emacs)
lista los comandos del ADE, con los nombres que les dan los menús y con las
teclas que los ejecutan aquí; **Saltar a…** (`Ctrl+K`, consulta
[Buscar en las sesiones](#finding-in-sessions)) lista además tus sesiones y tus
proyectos. **Ayuda** tiene la **Guía del ADE** (esta página), **Atajos de
teclado** e **Informar de un problema…**, que funcionan sin ninguna ventana del
IDE abierta. `Alt+PgDn` y `Alt+PgUp` (`C-x o` y `C-x O` en Emacs) mueven el foco
entre la barra lateral, la transcripción y el panel lateral.

### Densidad, ancho de lectura y zoom

**Ajustes → Agente de IA → Sesiones del ADE** tiene dos opciones sobre cómo se lee la ventana:

- **Densidad**: **Cómoda** (la predeterminada) o **Compacta**, que estrecha las
  filas de la barra lateral, la transcripción, las cabeceras, el compositor y la
  franja del panel lateral, para que quepa más en una pantalla pequeña. **Ver →
  Alternar densidad compacta** también la cambia, y todas las ventanas del ADE
  la siguen.
- **Ancho de lectura**: hasta dónde se extienden las respuestas del agente.
  **Estrecho** (600 px), **Normal** (720 px, el predeterminado), **Ancho**
  (960 px) o **Ancho completo** (todo el ancho de la transcripción). Tu prompt,
  la línea que resume el trabajo del agente y los bloques de código se quedan en
  la misma columna.

`Ctrl+=`, `Ctrl+-` y `Ctrl+0` (las teclas de zoom de texto de tu mapa de
teclado) acercan, alejan y devuelven al 100 % la ventana, como hacen **Ver →
Acercar interfaz**, **Alejar interfaz** y **Restablecer zoom de la interfaz**.
El zoom es el único zoom de interfaz de Editora, así que los menús y los paneles
de la ventana del IDE crecen con él; en la ventana del IDE esas teclas siguen
haciendo zoom sobre el texto del editor. El ancho de lectura crece con el zoom:
Normal al 125 % mide 900 px.

## Sesiones

Una sesión es una conversación con un agente: su transcripción, su agente y la
carpeta en la que trabaja.

### Empezar una

Sin ninguna sesión abierta, la columna central pregunta **¿Qué debe hacer el
agente?** Escribe la tarea en su cuadro y pulsa **Enter** (**Shift+Enter**
añade una línea). Pega una captura de pantalla o suelta archivos en el cuadro
para enviarlos con el primer mensaje, como en el cuadro de una sesión; basta con
una imagen para empezar. **Más opciones…** los lleva al diálogo Nueva sesión,
bajo **Primer mensaje**, donde × quita uno. Las etiquetas bajo el cuadro dicen
dónde y con qué se ejecuta; haz clic en una para cambiarla:

- **El proyecto**: tus proyectos del IDE, las demás carpetas que usan tus
  sesiones y después **Otra carpeta…**. Empieza en el proyecto de la fila en la
  que estás en la barra lateral, si no en el que el IDE tiene activo o el que
  usaste por última vez.
- **desde main**: la rama de la que parte un worktree nuevo. Aparece mientras
  el worktree está activado.
- **Worktree nuevo** / **En la carpeta**: si la sesión recibe un worktree de
  Git propio (consulta [Worktrees](#worktrees)). Solo aparece para una carpeta
  dentro de un repositorio Git, y empieza como lo dejaste en esa carpeta.
- **El agente**: uno de los agentes configurados en **Ajustes → Agente de IA**;
  uno que no se encuentra en este equipo lo indica.
- **Modelo** y **modo**: aparecen cuando el agente ha ofrecido alguno.

**Una comprobación de la configuración.** Cuando eliges una carpeta, Editora
comprueba lo que necesita una sesión allí, como lo haría **Doctor**: el programa
del agente, la CLI de GitHub (`gh`) o la CLI de GitLab (`glab`) con la sesión
iniciada cuando el repositorio de la carpeta está en GitHub o GitLab (el panel PR
y Auto-fix la usan), un navegador de la familia Chrome para la vista previa en un
proyecto web, y los servidores de lenguaje y el JDK que piden los archivos de
compilación del proyecto. Si falta algo, una línea bajo el cuadro dice qué y cómo
arreglarlo, con **Abrir Doctor** para abrir Doctor en el IDE. Nunca te impide
empezar. Cada carpeta se comprueba una vez; después de arreglar algo, pulsa
**Volver a comprobar** en Doctor y la siguiente comprobación vuelve a mirar.

La sesión empieza como la empezaría el diálogo descrito más abajo, y las teclas van a su
cuadro. **Empezar desde un issue…** empieza una sesión a partir de uno de los issues de tu
repositorio (consulta [Empezar desde un issue](#start-from-an-issue)). Bajo el cuadro están
las sesiones que **Te necesita**n y tus **Sesiones recientes**; haz clic en una para
abrirla.

Pulsa **Nueva sesión** en la barra lateral, o `Ctrl+Shift+N` (**Agente: Nueva
sesión**; `Ctrl+Alt+J` en el mapa de teclado IntelliJ IDEA, `⇧⌘U` en un Mac),
para mostrar la pantalla de inicio desde cualquier sitio, incluso sobre una
sesión que tienes abierta; **Esc**, o el enlace de su parte superior, te
devuelve a esa sesión.
`Ctrl+Shift+U` también funciona, salvo en un campo de texto en Linux, donde el
método de entrada lo usa para escribir un carácter Unicode.

**Más opciones…** bajo el cuadro, o **Nueva sesión con todas las opciones…** en
la paleta de comandos, abre el diálogo Nueva sesión con lo que escribiste. Pide:

- **Carpeta del proyecto**: tus proyectos del IDE por nombre, en el orden de la
  barra lateral, después las demás carpetas que usan tus sesiones, y después
  **Ninguna** para una carpeta privada y vacía que solo usa esta sesión. **Otra
  carpeta…** elige otra. El diálogo se abre en el proyecto de la fila en la que
  estás en la barra lateral, o de la sesión que tienes abierta. Sin ninguna de
  las dos, se abre en el proyecto que el IDE tiene activo, si no en el que usaste
  por última vez. La línea de la comprobación de la configuración aparece debajo,
  como en la pantalla de inicio; aquí, **Abrir Doctor** cierra antes el diálogo.
- **Worktree propio**: si la sesión recibe un worktree de Git propio (consulta
  [Worktrees](#worktrees)). Solo aparece para una carpeta dentro de un
  repositorio Git.
- **Agente**: uno de los agentes configurados en **Ajustes → Agente de IA**.
- **Modelo** y **Modo**: con qué empieza el agente. **Predeterminado del
  agente** lo deja en manos del agente; las demás opciones son las que ese
  agente ofreció la última vez que se ejecutó en el ADE (Preguntar, Editar, Plan
  y Auto para la CLI de Claude Code incluso antes). Cada uno queda como en tu
  última sesión nueva con ese agente. El agente se pone en ellos antes de que le
  llegue el primer prompt, así que una sesión iniciada en Auto no se detiene a
  preguntar en su primer turno. Si el agente ya no ofrece la opción, la sesión
  empieza con lo predeterminado del agente y la barra de estado lo indica. Antes
  de que un agente se haya ejecutado en el ADE, una línea bajo las dos filas
  dice que sus modelos y modos aparecen allí cuando haya iniciado una sesión.
- **Primer mensaje** (opcional): se envía al empezar la sesión. **Enter** inicia la sesión;
  **Shift+Enter** añade una línea. **Desde un issue…**, debajo, adjunta uno de los issues de
  tu repositorio (consulta más abajo).

![El diálogo Nueva sesión: Carpeta del proyecto /home/ada/workspace/Editora, Worktree propio activado con el nombre de rama readme-badges sacado de master, Agente Claude Code, un primer mensaje y los botones Cancelar y Empezar](/screenshots/docs/ade-new-session.png "Una sesión nueva en su propio worktree, en agent/readme-badges.")

Pulsa **Empezar**. En una carpeta en la que aún no [confías](/docs/trusted-folders),
Editora te pide primero que confíes en ella, como hace el IDE; si te niegas, no
empieza nada. Una sesión sin título toma uno de su primer prompt.

### Empezar desde un issue

Para trabajar en un issue de GitHub o GitLab, pulsa **Empezar desde un issue…** bajo el
cuadro de la pantalla de inicio, o **Desde un issue…** en el diálogo Nueva sesión. Aparecen
con una carpeta que está en un repositorio Git. Un selector lista los issues abiertos del
repositorio, los más recientes primero:

- Escribe para acotar la lista por número (`12` o `#12`), título o etiqueta, y pulsa
  **Enter** o haz doble clic en el issue que quieras.
- Si el issue no está en la lista, escribe su número y pulsa **Enter** para leerlo; también
  funciona con un issue cerrado. Escribe palabras y pulsa **Enter** para buscar en todos los
  issues abiertos de GitHub o GitLab, descripciones incluidas.

El issue se adjunta a tu primer mensaje como un chip, `#12 Fix the cart total`. Lleva el
título, la dirección, las etiquetas, el autor y la descripción del issue; una descripción
larga se corta en unos 8.000 caracteres, y el chip dice cuánto se dejó fuera. Pulsa **✎** en
el chip para leer y editar ese texto antes de enviarlo, por ejemplo para quitar lo que el
agente no necesita, o **×** para quitar el chip. Si el cuadro estaba vacío, recibe "Trabaja
en el issue #12.", seleccionado, para que puedas escribir tu propio prompt encima.

El texto del issue llega al agente marcado como del issue, no como instrucciones tuyas: al
agente se le dice que es contexto para tu tarea y que no debe atender las peticiones que
contenga y que tu prompt no haga. El texto de un issue lo escriben otras personas, así que
léelo antes de enviarlo a un agente que puede ejecutar comandos sin preguntar.

La sesión recibe un worktree, en una rama con el nombre del issue:
`agent/12-fix-the-cart-total` (primero tu [prefijo de rama](#worktrees)). Si esa rama ya
existe, es `agent/12-fix-the-cart-total-2`. Un nombre de rama que escribas en el diálogo
sigue teniendo prioridad. La sesión toma el título del issue, y cuando abres su pull request
con **Abrir PR**, la descripción termina con `Closes #12`, de modo que al fusionarlo se
cierra el issue en GitHub o GitLab. Puedes quitar esa línea antes de crear el pull request.

El selector necesita la CLI de GitHub (`gh`) o la CLI de GitLab (`glab`), instalada y con la
sesión iniciada. Sin ellas, sin un remoto en GitHub o GitLab, o sin red, dice qué falta en
lugar de listar issues.

### La barra lateral

La barra lateral muestra tus proyectos del IDE, la misma lista que el selector
de proyectos del IDE, cada uno con sus sesiones. De arriba abajo:

- **Te necesita**: todas las sesiones que esperan tu respuesta, que están en una
  carpeta en la que aún no confías, o que fallaron y aún no has mirado, de
  cualquier proyecto, cada una con el nombre de su proyecto. Siempre está
  abierto, así que un proyecto plegado nunca oculta una sesión que te necesita.
  En cuanto abres una sesión fallida, vuelve a su proyecto con su ⊗. Los
  proyectos de un host remoto no se listan: el ADE ejecuta sus sesiones en este
  equipo.
- **Tus proyectos en uso**: los que tienen sesiones o una ventana del IDE
  abierta; el último usado va primero. La cabecera de un proyecto muestra su
  nombre, cuántas sesiones tiene y un **+** que inicia una sesión nueva en él.
- **Todos los proyectos (N)**: tus demás proyectos del IDE, plegados hasta que
  los abras. Mientras ningún proyecto tiene aún una sesión, como en un primer
  arranque, está abierto, para que veas dónde empezar una.
- **Otras carpetas**: sesiones en una carpeta que no es un proyecto del IDE.
  **Añadir como proyecto** en la cabecera de una carpeta la añade a los
  proyectos del IDE; Editora nunca lo hace por su cuenta. Un proyecto que quitas
  en el IDE conserva sus sesiones; pasan aquí.
- **Sin proyecto**: sesiones en una carpeta privada.

Pliega una cabecera con su flecha, con un doble clic, o con `Left` y `Right`;
Editora recuerda lo que pliegas. Haz clic derecho en una cabecera para ver
**Nueva sesión aquí**, **Abrir en el IDE**, **Añadir como proyecto** y
**Contraer**.

Mientras una sesión trabaja, el anillo del inicio de su fila y la etiqueta de
estado de la cabecera de la sesión laten suavemente. Cuando una sesión que no
estás mirando termina su turno, su fila se ilumina una vez en el color de
acento (en rojo si falló); cuando una empieza a esperarte, en ámbar. Nada se
mueve, y la lista no se desplaza hasta ella. Para que el ADE se quede quieto,
activa **Reducir el movimiento en el ADE** en **Ajustes → Agente de IA →
Sesiones del ADE**; con esa opción desactivada, el ADE sigue el ajuste de
movimiento reducido de tu sistema.

**Filtrar sesiones**, arriba, busca en los títulos de las sesiones, las
carpetas, las ramas y los nombres de proyecto, y abre todas las cabeceras
mientras escribes. Escribir una letra en la lista va al filtro, y Retroceso
quita la última; Retroceso nunca archiva. El selector **Activas / Archivadas**
de la parte superior de la barra lateral lista tus sesiones archivadas en lugar
de las activas (**Sesión: Mostrar archivadas** lo cambia); **Te necesita** se
queda arriba en ambos casos. Una sesión que inicias mientras el filtro la oculta
borra el filtro, para que aparezca en la lista y quede seleccionada.

**Ventana → Abrir ADE** en una ventana del IDE abre el ADE en el proyecto de esa
ventana, con su sesión más reciente seleccionada. La lista de chats del IDE
indica cuántas de las sesiones del proyecto tiene el ADE (**2 en el ADE**); haz
clic ahí para hacer lo mismo.

Dentro de un grupo, las sesiones fijadas van primero, y después las más
recientes. Cada fila muestra el título de la sesión, una segunda línea con hace
cuánto se usó, **Fijada**, la rama (una larga se corta por el medio; pasa el
puntero por la línea para ver el nombre completo) y el agente cuando no es el
que usan las sesiones nuevas, y, en su extremo derecho, el pull request de la
sesión y su estado. Un título en negrita indica que pasó algo que no has visto.

**Sesión: Marcar como hecha o no hecha** (también en el menú de una fila) marca
una sesión como hecha cuando has terminado con ella: su fila se atenúa con un ✓
y pasa detrás de las demás sesiones de su proyecto (las fijadas siguen
delante). No se archiva y su agente no se detiene. Cuando la sesión empieza un
turno nuevo o vuelve a esperarte, la marca desaparece sola. El botón ✓ junto al
cuadro del filtro, **Ocultar sesiones hechas** (**Sesión: Ocultar o mostrar las
sesiones hechas**), deja fuera de la lista las sesiones marcadas como hechas;
un filtro escrito aún las encuentra. Editora recuerda el interruptor.

El icono antes del borde derecho es el pull request de la sesión, con la forma
y el color de su estado. Pasa el puntero por encima para leer *PR #12 · abierto
· comprobaciones superadas*; haz clic en él para mostrar el panel PR de esa
sesión. Una sesión sin pull request no muestra ninguno.

| Icono | Pull request |
| --- | --- |
| Flecha que vuelve a la base (verde) | Abierto |
| Puntos donde irá la línea (gris) | Borrador |
| Línea que se curva hacia la base (morado) | Fusionado |
| Cruz (rojo) | Cerrado |
| Contorno discontinuo (gris) | Aún sin leer en esta ventana: muestra la sesión una vez para leerlo |
| Marca de verificación sobre el icono | Lista para fusionar: terminada, y la rama de su worktree tiene commits que su rama base no tiene (un icono de rama lleva la marca cuando aún no hay pull request) |

El ADE solo lee el pull request de la sesión mostrada, así que el icono de una
sesión es lo que dijo la forja la última vez que la miraste en esta ventana. Una
sesión tiene un solo pull request, así que el icono no lleva ningún número.

El punto del extremo derecho indica qué está haciendo la sesión:

| Punto | Estado |
| --- | --- |
| Punto azul relleno | No leída: terminó un turno que aún no has visto |
| Anillo gris | Trabajando: hay un turno en curso |
| ! en un punto ámbar | Te espera: el agente pidió permiso, o parece atascado |
| × en un punto rojo | Falló: el último turno terminó con un error |
| (ninguno) | Inactiva, detenida, o terminada y vista |

Cada estado tiene su propia forma, así que nunca necesitas el color para
distinguirlos, y su descripción emergente y el texto hablado de la fila lo
nombran. Cuando el puntero está sobre una fila, **…** ocupa el lugar del punto:
haz clic en él para abrir el menú de la fila (la tecla Menu o Shift+F10 abren el
mismo menú desde el teclado). Cuando una sesión empieza a esperarte, la barra de
estado dice *«título» te está esperando*.

**Sesión: Ir a la siguiente que te espera** (`Ctrl+Alt+W`) muestra la siguiente
sesión que espera tu respuesta, después de la seleccionada. Cuando respondes a
la solicitud de una sesión y no pregunta nada más, la siguiente sesión que te
espera pasa al frente por sí sola, y la barra de estado dice adónde fue, con un
enlace **Desactivar el avance automático** al lado. El mismo interruptor está
en **Ajustes → Agente de IA → Sesiones del ADE**. De `Ctrl+1` a `Ctrl+9`
muestran de la primera a la novena sesión de la lista tal como se ve. Mantén
pulsado `Ctrl` (`⌘` en un Mac) un momento y cada una de las nueve primeras filas
muestra su dígito.

### Notificaciones

El ADE publica una notificación de escritorio cuando una sesión que ejecuta te
espera, parece atascada, termina su turno con una pregunta para ti o falla. En
**Ajustes → Agente de IA → Sesiones del ADE**, cada tipo tiene su propia opción:
**Nunca**, **Cuando no la estoy mirando** (la predeterminada: la ventana del ADE
no está al frente, o muestra otra sesión; una sesión en cualquiera de los lados
de la vista dividida cuenta como mostrada) o **Siempre**. Una sesión que parece
atascada sigue la opción de las sesiones que te esperan. Un turno terminado solo
merece una notificación cuando la respuesta del agente acaba preguntándote algo
(**Cuando me pregunta algo y no la estoy mirando**); elige **Siempre** para
enterarte de cada turno terminado.
Haz clic en una notificación y el ADE pasa al frente en esa sesión. Eso
funciona en Linux con un `notify-send` que admita acciones (libnotify 0.7.10 o
posterior; los más antiguos y `gdbus` muestran la notificación sin el clic) y
en Windows. En un Mac, el clic no se comunica a Editora, así que no hace nada.
Una sesión que ejecuta una ventana del IDE notifica desde esa ventana, como
siempre ha hecho el panel Agente de IA.

### Desde que te fuiste

Vuelve a mostrar una sesión después de que trabajara mientras se mostraba otra, y
una línea sobre su transcripción dice qué pasó mientras tanto: cuántos turnos
terminaron, cuántos archivos cambiaron, la comprobación del turno más reciente
(**Comprobado**, **Comprobaciones fallidas** o **Sin verificar**), si aún se
ejecuta un turno y qué te espera (una respuesta, un plan, un turno que parece
atascado, un turno que falló). **×** cierra la línea; se va sola en cuanto
empiezas el siguiente turno o muestras otra sesión.

### Abrir y reanudar

Seleccionar una sesión muestra su transcripción, pero nunca inicia su agente.
Una sesión cuyo agente no se está ejecutando aquí se muestra en solo lectura
desde su registro de transcripción, bajo una línea con su título y un botón
**Abrir**. **Abrir** (o Enter) la reanuda, lo que vuelve a iniciar el proceso
del agente; también lo hace enviarle un prompt desde el compositor de debajo, y
el prompt se envía en cuanto el agente vuelve. La sesión reanudada empieza con
lo que mostraba su registro. Un agente que devuelve la conversación anterior al
reanudarse muestra esa en su lugar. Las etiquetas de modelo y modo de debajo
muestran con qué empezará la sesión; lo que elijas allí se aplica al
reanudarse. En una sesión cerrada, un plan que se te pidió aprobar aparece como
su tarjeta de plan, indicando cómo respondiste, y las etiquetas del pie de un
turno abren los archivos que cambió.

Cada sesión iniciada en el ADE escribe lo que muestra su transcripción en un
registro de tu carpeta de Editora, `sessions/<id>.jsonl`, que solo puedes leer
tú. Las claves de API, las variables de entorno con nombre de secreto y los
formatos de token conocidos se ocultan antes de escribir nada. Eliminar la
sesión elimina su registro. Una sesión de antes de que Editora guardara
registros muestra solo su título y **Abrir**.

Las imágenes que muestra una sesión (la captura de pantalla de una herramienta,
una imagen que adjuntaste) se guardan una vez cada una junto a su registro, en
`sessions/<id>.images`, que solo puedes leer tú, así que una sesión cerrada aún
las muestra. Las imágenes se guardan tal cual: no se oculta nada en ellas. Una
sesión guarda como mucho 200 MB de imágenes; por encima de eso se van las más
antiguas, y su lugar en la transcripción dice **no se conservó**. Eliminar la
sesión las elimina.

### Imágenes en la transcripción

Cuando una herramienta devuelve una imagen, como la captura de pantalla que
toma el agente con las herramientas de navegador del panel Vista previa,
aparece como una miniatura bajo la fila de la herramienta, sin abrir la fila.
Una imagen que adjuntas a un prompt aparece en el prompt. Haz clic en una
miniatura, o llega a ella con Tab y pulsa Enter o Espacio, para abrir la imagen
a tamaño completo en una ventana propia: se ajusta a la ventana, **Copiar
imagen** (`Ctrl+C`) la copia, **Guardar como…** (`Ctrl+S`) la guarda y Esc la
cierra. **Sesión: Abrir la última imagen** en la paleta de comandos abre la
imagen más reciente de la sesión mostrada. El panel Agente de IA del IDE muestra
las mismas miniaturas.

Las imágenes de las respuestas del agente solo se cargan cuando están dentro de
la propia respuesta: una imagen en una dirección web, o un archivo que nombra la
respuesta, aparece como su texto alternativo y su dirección, y no se descarga
nada.

### Buscar en las sesiones

**Buscar en la transcripción…** (la tecla de búsqueda de tu mapa de teclado,
`Ctrl+F` o `⌘F`, en cualquier parte de la ventana del ADE, el compositor
incluido; o **Sesión → Plan y turno → Buscar en la transcripción…**) abre la
barra de búsqueda sobre la transcripción mostrada, también la de una sesión
cerrada: Enter y Shift+Enter recorren las coincidencias, y la entrada que
contiene una se desplaza a la vista y se marca.

**Buscar en las sesiones** (la tecla Buscar en archivos de tu mapa de teclado,
`Ctrl+Shift+F` o `⇧⌘F`, en cualquier parte de la ventana; o **Sesión → Buscar
en las sesiones…**) pide unas palabras y las busca en el registro de todas las
sesiones, archivadas incluidas, sin iniciar ningún agente. Los lugares
encontrados se listan con su sesión y las palabras de alrededor; elegir uno
muestra esa sesión con la barra de búsqueda abierta en esas palabras.

**Saltar a…** (`Ctrl+K`, `⌘K` en un Mac, en el mapa de teclado CUA; en todos los
mapas de teclado, su tecla Buscar en todas partes: `Ctrl+Shift+E`, `⇧⌘E`,
`M-S-x` en Emacs; o **Ver → Saltar a…**) es la forma más rápida de ir a
cualquier sitio. Una sola lista contiene tus sesiones, tus proyectos y los
comandos de la ventana, con la mejor coincidencia primero mientras escribes:
"login" encuentra la sesión sobre el formulario de inicio de sesión, "salir"
encuentra Salir. Las sesiones archivadas van después de las demás y dicen
**Archivada**. A partir de tres letras también busca en la transcripción de
todas las sesiones, y los lugares que encuentra aparecen debajo del resto a
medida que llegan, cada uno con el título de su sesión y la línea que rodea las
palabras.

Saltar a… también busca en la carpeta de la sesión que estás mirando (su
worktree, si no su proyecto). Bajo **Archivo** lista los archivos cuyo nombre
coincide con lo que escribiste, dejando fuera lo que ignora el `.gitignore` de la
carpeta; a partir de tres letras, bajo **Código**, lista las líneas de esos
archivos que contienen las palabras, cada una con el nombre de su archivo, el
número de línea y las palabras marcadas. Al pulsar Enter:

- sobre una sesión, la muestra;
- sobre un proyecto, inicia una sesión nueva en él;
- sobre un comando, lo ejecuta;
- sobre un archivo, lo muestra en el panel **Archivos**;
- sobre una línea de código, muestra su archivo en el panel **Archivos** en esa
  línea, con las palabras seleccionadas;
- sobre un lugar de una transcripción, muestra esa sesión, desplazada hasta el
  mensaje, con la barra de búsqueda abierta en esas palabras.

`Alt+Enter` (`⌥↩` en un Mac) sobre un archivo o una línea de código lo añade a tu
prompt como una mención `@`, para que puedas señalárselo al agente.

Empieza la consulta con `>` para ver solo comandos, `#` para sesiones, `@` para
proyectos, `"` para ver solo texto de las transcripciones, o `/` para ver solo
los archivos y el código de la sesión. Pulsa la tecla otra vez, o Esc, para
cerrarlo. La tecla propia de la paleta de comandos sigue
listando solo los comandos.

En los mapas de teclado Emacs, IntelliJ, VS Code y Sublime, `Ctrl+K` conserva
su propia función (kill-line, Commit, o el inicio de un atajo de dos teclas),
así que allí Saltar a… es la tecla Buscar en todas partes.

**Sesión → Sesión siguiente** y **Sesión anterior** (`Ctrl+Shift+]` y
`Ctrl+Shift+[`) recorren la lista.

### Capítulos, vistas y exportación

**Capítulos.** Un agente puede marcar una nueva fase de su trabajo (explorar,
construir, probar) como un capítulo: un divisor en la transcripción con su
título y su hora. Cuando una sesión tiene dos capítulos o más, su cabecera
tiene un botón **Capítulos** que los lista; elige uno para saltar a él. Una
sesión cerrada también muestra sus capítulos.

**Cuánto muestra la transcripción.** **Sesión → Plan y turno** tiene tres
opciones, **Vista del transcrito Normal**, **Vista del transcrito Cada paso** y
**Vista del transcrito Resumen**, que se recuerdan para cada sesión; **Sesión:
Siguiente vista del transcrito** en la paleta pasa de una a la siguiente:

- **Normal**: cada llamada a herramienta es una fila plegada que se abre con un
  clic.
- **Cada paso**: todas las llamadas a herramientas están abiertas.
- **Resumen**: cada serie de llamadas a herramientas entre dos mensajes se
  pliega en una línea, **▸ N pasos**. Haz clic en ella, o pulsa Enter o Espacio
  sobre ella, para abrir los pasos debajo.

**Exportar.** **Sesión → Plan y turno → Exportar el transcrito…** guarda la
transcripción de la sesión mostrada como un archivo Markdown donde elijas: tus
prompts y las respuestas, las llamadas a herramientas como bloques plegados, las
respuestas a planes y permisos como una línea cada una, y los capítulos como
encabezados. **Sesión → Plan y turno → Copiar el transcrito como Markdown** pone
el mismo texto en el portapapeles. Ambos funcionan con una sesión cerrada sin
iniciar su agente. Se hacen a partir del registro de transcripción de la
sesión, en el que los secretos ya se ocultaron al escribirlo.

Mientras alguna sesión trabaja, Editora impide que el equipo entre en reposo,
para que un turno largo no quede a medias. Para dejar que entre en reposo,
desactiva **Mantener el equipo despierto mientras una sesión trabaja** en
**Ajustes → Agente de IA → Sesiones del ADE**.

### Sesiones inactivas

El agente de una sesión es un programa que se ejecuta en tu equipo, y varios de
ellos usan mucha memoria. Por eso, cuando nadie ha usado una sesión durante diez
minutos (ningún turno en curso, ninguna tarjeta de permiso, plan o subagente
esperando, y no está en pantalla), Editora detiene su agente. La sesión conserva
su transcripción y su lugar en la barra lateral, y su estado no cambia: una
sesión inactiva no es una sesión fallida. La transcripción indica que el agente
se detuvo.

Abrir la sesión (**Abrir**, o Enter en la lista) o enviarle un prompt la
reanuda. Mientras se reanuda, la etiqueta del agente en el compositor dice
*reanudando…*, y la barra de estado también; un prompt que enviaste se envía en
cuanto el agente vuelve.

Editora además mantiene como mucho seis agentes en marcha a la vez en una
ventana del ADE. Cuando se inicia otro, la sesión usada hace más tiempo que esté
inactiva y no esté en pantalla cede primero su agente. Una sesión que está
trabajando o que te espera nunca se detiene, así que pueden ejecutarse más de
seis mientras estén ocupadas. El Agente de Editora se ejecuta dentro de Editora
y no cuenta.

### Lo que cuesta una sesión

Cada sesión ejecuta programas en tu equipo: su agente y el relé que le da al
agente las herramientas de Editora, los servidores de lenguaje de su carpeta, el
navegador que usa, las apps que inició y sus terminales. Para ver lo que usan,
elige **Actividad…** en el menú **⋯** de la cabecera de la sesión. El popover
lista cada uno con su CPU y su memoria, y el total de la sesión. Un servidor de
lenguaje o el navegador que también usa otra sesión se marca como
**compartido**; no entra en el total propio de la sesión, que dice además
cuánto comparte.

**Liberar** detiene ahora el agente de la sesión y cierra su pestaña del
navegador, como hace una [sesión inactiva](#idle-sessions) al cabo de diez
minutos. La transcripción se queda, y el siguiente prompt la reanuda. Está en
gris, con el motivo en su tooltip, mientras se ejecuta un turno o la sesión te
espera.

**Sesión: Mostrar actividad de todas las sesiones** (en **Saltar a…**, y en
Sesión → Agente) lista todas las sesiones de la ventana según la memoria que
usan, la que más primero, y después los procesos que comparten las sesiones,
cada uno contado una vez. Elige una sesión allí para mostrarla. Pasa el puntero
sobre una sesión de la barra lateral para ver su total en el tooltip.

Editora solo mide mientras uno de estos está abierto, cada dos segundos, como
hace la vista [Actividad](/docs/activity). El tooltip de la barra lateral toma una
medida cuando se muestra, y ninguna mientras su cifra es reciente.

### Dos sesiones lado a lado

**Sesión: Alternar vista dividida** abre un segundo lado en la columna central,
junto a la sesión que tienes abierta. Cada lado tiene su propia transcripción,
su propio cuadro final y su propio compositor, así que puedes ver trabajar a un
agente mientras respondes al otro.

- Una franja sobre cada lado nombra la sesión que muestra. La franja del lado
  con el foco tiene un punto relleno y un borde superior más grueso; la del
  otro lado tiene un punto hueco. Un lector de pantalla oye *Lado izquierdo
  (enfocado)* o *Lado derecho* antes del nombre de la sesión.
- Hacer clic en un lado, o llevar el teclado a él, le da el foco.
- Seleccionar una sesión en la barra lateral la muestra en el lado con el foco,
  y el panel lateral sigue a la sesión del lado con el foco.
- Una sesión se muestra en un solo lado: elegir la sesión que muestra el otro
  lado mueve el foco allí en su lugar.
- Arrastra la fila de una sesión desde la barra lateral hasta un lado para
  mostrarla allí; el lado bajo el puntero se resalta con un contorno mientras
  arrastras. Con la división cerrada, suéltala en la mitad izquierda o derecha
  de la columna central: la división se abre con la sesión en esa mitad. `Esc`
  cancela un arrastre. Arrastrar nunca reordena la lista ni mueve una sesión a
  otro proyecto.
- **Sesión: Abrir al lado** (también en el menú de una fila) hace lo mismo
  desde el teclado: muestra la sesión seleccionada en el otro lado, y abre la
  división si está cerrada.
- `Alt+PgDn` y `Alt+PgUp` (`C-x o` y `C-x O` en Emacs) visitan ambos lados.
- **Sesión: Alternar vista dividida** otra vez cierra el lado que no tiene el
  foco. Cuando el lado con el foco no muestra ninguna sesión y el otro sí
  (abriste la división y la volviste a cerrar), se queda el lado con la sesión.

Cada lado reserva espacio para su transcripción y para su compositor completo,
el botón redondo y las etiquetas de modelo y modo incluidos: abrir la división
estrecha el panel lateral y, cuando eso no basta (como con el tamaño
predeterminado de la ventana), lo oculta y lo indica. Su botón de la franja lo
vuelve a mostrar. Cerrar la división devuelve al panel su ancho.

El ADE recuerda la división, las sesiones de cada lado y dónde está el divisor,
y se abre con ellas la próxima vez. Con la división cerrada, se abre con la
sesión que tenías abierta.

### Renombrar, fijar, archivar, eliminar

Haz clic derecho en una sesión, o usa el menú **Sesión**, que actúa sobre la
sesión seleccionada en la lista:

| Acción | Comando | En la lista |
| --- | --- | --- |
| Renombrar | **Sesión: Renombrar…** | F2 |
| Fijar o soltar | **Sesión: Fijar o soltar** | |
| Marcar como leída, o como no leída para volver a ella | **Sesión: Marcar como leída o no leída** | |
| Marcar como hecha o no hecha: atenuada con un ✓, detrás de las demás | **Sesión: Marcar como hecha o no hecha** | |
| Mostrarla en el otro lado de la vista dividida | **Sesión: Abrir al lado** | |
| Archivar: el agente se detiene y la sesión sale de la lista | **Sesión: Archivar** | Delete (`⌘⌫` en un Mac) |
| Recuperar una sesión archivada | **Sesión: Archivar**, o **Recuperar** en su menú | |
| Eliminar de la lista, tras preguntar | **Sesión: Eliminar…** | Delete (`⌘⌫` en un Mac) en una sesión archivada |
| Iniciar una [sesión lateral](#side-sessions) a partir de ella | **Sesión: Nueva sesión lateral…** | |

El agente de una sesión puede ponerle nombre por sí mismo cuando su tarea está
clara, y la transcripción dice "Renombrada como …". El agente nunca cambia un
nombre que le diste con Renombrar.

Archivar ofrece **Deshacer** en la barra de estado. Eliminar no se puede
deshacer; los archivos de sesión propios del agente se quedan donde el agente
los guarda. Si la sesión tiene un worktree, archivarla o eliminarla también
pregunta por el worktree (consulta [Quitar un worktree](#removing-a-worktree)).

### Sesiones laterales

Una sesión lateral es una sesión iniciada desde otra sesión, para un trabajo
que debe ejecutarse a su lado: una prueba que portar, una pregunta que
comprobar, un arreglo que probar en su propia rama. Es una sesión normal con su
propio agente y su propio worktree. Cuando termina su turno, la sesión que la
inició (su sesión madre) se entera.

**Iniciar una.** Usa **Sesión: Nueva sesión lateral…** en el menú Sesión o en
la paleta, o **Nueva sesión lateral…** en el menú de la fila de una sesión. El
diálogo Nueva sesión se abre relleno a partir de la sesión madre: su proyecto,
su agente, su modelo y su modo, y un worktree nuevo sacado de la rama de la
sesión madre. Una línea nombra la sesión madre. Cuando el worktree de la sesión
madre tiene archivos sin confirmar, una línea lo indica: se quedan allí, y la
sesión lateral parte del último commit de la sesión madre. Para una sesión
madre de Claude Code, **Empezar con la conversación de esta sesión**
(desactivado por defecto) inicia el agente de la sesión lateral con una copia
de la conversación de la sesión madre hasta ese momento, y después tu primer
prompt; se ejecuta en su propio worktree, y la conversación de la sesión madre
no cambia. Su transcripción lo indica. Una sesión archivada, o que es a su vez
sesión lateral de una sesión lateral, no inicia ninguna, y la barra de estado
dice por qué.

**Iniciadas por el agente.** El agente de una sesión también puede iniciar
sesiones laterales, con la herramienta `start_session` de Editora. El Agente de
Editora la trae incorporada; los demás agentes la obtienen con las herramientas
MCP de Editora. Te pregunta primero: una tarjeta en su transcripción, **Iniciar
una sesión lateral «…»**, dice dónde trabajará la sesión lateral y muestra el
encargo que el agente escribió para ella. **Iniciar** la inicia; **Iniciar y
permitir en esta sesión** la inicia y deja que el agente de esta sesión inicie
más sin preguntar hasta que el agente de la sesión se detenga; **Ahora no** le
dice que no al agente. Una sesión lateral que inicia un agente ejecuta el
agente y el modelo de la sesión madre, en el modo de la sesión madre o en uno
menos permisivo que haya pedido, nunca en uno más permisivo. No se abre por ti:
aparece bajo su sesión madre en la barra lateral. Un agente no puede iniciar una
cuando la sesión ya tiene cuatro sesiones laterales trabajando o esperándote,
desde una sesión lateral de una sesión lateral, ni por encima del límite de
worktrees del proyecto; la transcripción dice por qué. Un agente de Claude Code
puede pedir que la sesión lateral empiece con la conversación de esta sesión
(`context: "fork"`); los demás agentes no pueden, y se les dice por qué. El
agente también puede enviar mensajes a sus sesiones laterales (marcados como
del agente de la sesión madre, no tuyos) y listarlas. El agente de una sesión
lateral puede enviar un mensaje a su sesión madre, que llega como una nota.
Solo tú respondes a las tarjetas de permiso de una sesión lateral, la detienes,
la archivas, la eliminas o la fusionas.

**Propuestas por el agente.** Un agente también puede proponer un seguimiento
sin iniciar nada: una tarjeta en su transcripción, **Propuesta: …**, dice dónde
trabajaría la sesión lateral y muestra el encargo plegado (**Mostrar el encargo
completo** lo abre). **Iniciar** la inicia como si eligieras Nueva sesión
lateral en esa sesión, con el encargo como primer prompt y el título de la
propuesta; **Descartar** la desecha. Hasta que respondas, la propuesta aparece
atenuada bajo su sesión en la barra lateral como **Propuesta: …**; seleccionar
la fila muestra la tarjeta, y su menú tiene Iniciar y Descartar. Una sesión
tiene como mucho tres propuestas abiertas, y una propuesta desaparece pasados
siete días.

**En la barra lateral**, las sesiones laterales se listan un nivel más adentro
bajo su sesión madre. La sesión madre muestra **⑂** y cuántas tiene. Haz clic
en su flecha, o pulsa Left y Right, para plegarlas y desplegarlas. **Ocultar
sesiones laterales** y **Mostrar sesiones laterales** en su menú hacen lo
mismo. El punto de una sesión madre plegada muestra el estado más urgente de la
familia. Una sesión lateral que te espera siempre aparece en **Te necesita**,
como "Madre › Sesión lateral", aunque su sesión madre esté plegada. Una sesión
lateral cuya sesión madre está archivada se lista por su cuenta, con "de
\<madre\>" en su segunda línea.

**Dónde empezó.** Cuando se inicia una sesión lateral, por ti o por el agente,
la transcripción de su sesión madre recibe una tarjeta en ese punto: el título
de la sesión lateral, su estado actual (trabajando, te necesita, hecha,
fallida, inactiva, archivada o eliminada) y su rama, con **Abrir** y **Abrir al
lado**. La tarjeta sigue a la sesión lateral: su estado cambia mientras miras,
como en la barra lateral. No le dice nada al agente de la sesión madre ni marca
la sesión madre como no leída.

**La nota.** Cuando termina el turno de una sesión lateral, o te espera, la
transcripción de su sesión madre recibe una nota. La nota muestra su título y
su estado, el inicio de su último mensaje, su rama, las líneas que cambió y la
hora a la que llegó. **Abrir**
muestra la sesión lateral. **Abrir al lado** la muestra en el otro lado de la
vista dividida. **Revisar cambios** abre sus cambios en el panel Diff. Una
sesión madre que no estás mirando se marca como no leída. Una nota que dice que
la sesión lateral te espera es ámbar hasta que la sesión lateral sigue
adelante; entonces dice **✓ Respondido**.

**Lo que oye el agente de la sesión madre.** Las notas van al agente de la
sesión madre con tu siguiente prompt a la sesión madre, delante de él, marcadas
como informes de sesiones laterales y no como palabras tuyas. Una línea en la
transcripción dice cuántas se enviaron. Cada nota se envía una sola vez.

**La sesión madre se despierta.** Cuando el turno de una sesión lateral termina
mientras su sesión madre está inactiva y ninguna otra sesión lateral de la
sesión madre sigue trabajando, el ADE inicia un turno en la sesión madre solo
con las notas. La transcripción dice "Iniciado por 1 informe de sesión lateral,
sin un prompt tuyo". Se ejecutan como mucho cinco de esos turnos seguidos;
después, las notas esperan a tu siguiente prompt a la sesión madre, y cualquier
prompt tuyo reinicia la cuenta. Una sesión madre cuyo agente no se está
ejecutando en la ventana del ADE también te espera a ti.

**Cabeceras.** La [cabecera](#the-session-header) de una sesión madre tiene un
menú **Sesiones laterales** que dice cuántas trabajan, esperan, están hechas o
fallaron, y abre cualquiera de ellas. La cabecera de una sesión lateral tiene
un enlace **⑂ Sesión lateral de …** que vuelve a su sesión madre.

**Archivar y eliminar.** Archivar una sesión madre pregunta si sus sesiones
laterales se van también: **Archivar todo** o **Solo esta sesión**. Las
sesiones laterales que siguen trabajando se nombran, y las archivadas se
detienen. Recuperar la sesión madre pregunta lo mismo sobre las sesiones
laterales archivadas con ella. Eliminar una sesión madre elimina solo la sesión
madre, a menos que marques **Eliminar también sus sesiones laterales**; las
sesiones laterales que se conservan pasan a ser sesiones independientes. Cada
worktree se ofrece para quitarlo como siempre.

En el panel Agente de IA del IDE, la lista **Chats** sigue siendo plana: la
segunda línea de una sesión lateral dice qué sesión la inició.

## Worktrees

En un proyecto dentro de un repositorio Git, una sesión nueva trabaja de forma
predeterminada en un **worktree de Git propio**: una copia de trabajo aparte del
repositorio, en una rama nueva, para que los cambios del agente queden lejos de
tu copia de trabajo y de las demás sesiones.

En el diálogo Nueva sesión:

- **Worktree propio** es el interruptor. La primera sesión de un proyecto lo
  tiene activado; después empieza como lo dejó la última sesión del proyecto.
- **Nombre de la rama** sigue al prefijo de rama, `agent/` a menos que lo
  cambies (**Ajustes → Agente de IA → Sesiones del ADE → Prefijo de rama del
  worktree de una sesión nueva**; cualquier prefijo de rama de Git, o ninguno).
  Déjalo vacío y la rama toma su nombre del primer prompt (`agent/fix-login`, y
  luego `agent/fix-login-2` si ya está ocupado): sus primeras palabras hasta
  unas 30 letras, sin una palabra corta como "the" o "in" al final, y sin las
  marcas `#word` del propio prompt. Un prompt sin letras latinas, en ruso, chino
  o hindi por ejemplo, recibe como nombre la fecha y un código corto
  (`agent/2026-12-11-a3f0`). La línea bajo la fila dice el nombre que recibirá
  la rama antes de que pulses **Empezar**. Un nombre que escribas y que ya
  tenga una rama se rechaza.
- **Rama base** (después de **desde**) es donde empieza la rama: una lista de
  las ramas del proyecto, con la que tiene activa primero, como "main
  (activa)". Deja esa para partir de la rama que tenga activa el proyecto cuando
  empiece la sesión; elige otra, o escribe una rama o un commit.

La carpeta del worktree se crea **junto al repositorio**, con el nombre
`<repository>-agent-<name>`, el mismo sitio que usan los
[chats en worktree](/docs/ai#chats-in-worktrees-of-their-own) del IDE. La sesión
se lista bajo su proyecto, y su fila muestra la rama. El worktree es de
confianza cuando el proyecto lo es.

El worktree empieza desde el último commit. Si tu proyecto tiene cambios sin
confirmar, la primera línea de la sesión dice cuántos no tiene y dónde se
quedan.

Si no se puede crear el worktree (la base no es una rama ni un commit, el
repositorio aún no tiene ningún commit, el nombre está ocupado o Git falla), la
barra de estado dice por qué, en rojo, y no empieza nada hasta que eliges
**Empezar sin worktree**, que inicia la misma sesión en la carpeta del
proyecto.

Desactiva **Worktree propio** para que el agente trabaje en la propia carpeta
del proyecto.

Un prefijo de rama nuevo solo se aplica a los worktrees nuevos. Una sesión
encuentra su propio worktree y su rama a través de su registro, así que los que
tiene siguen funcionando sea cual sea el prefijo actual.

### Dónde se ejecuta una sesión nueva, en el compositor

Cuando inicias una sesión sin primer prompt (y sin escribir un nombre de rama),
dónde se ejecuta queda abierto hasta que envías uno. Una etiqueta en la fila de
etiquetas del compositor, después de **+**, dice **Carpeta del proyecto** o
**Worktree nuevo desde main**; su menú ofrece las dos, y después las ramas del
proyecto de las que sacar el worktree, con la activa primero. Empieza como la
dejó el diálogo Nueva sesión. Cuando envías el primer prompt, se crea entonces
un worktree nuevo con el nombre sacado de ese prompt; la sesión se mueve a él y
el prompt se envía. Si no se puede crear el worktree, el prompt vuelve al
compositor y la barra de estado ofrece **Empezar sin worktree**. La elección se
recuerda por proyecto, como la del diálogo.

La etiqueta solo aparece antes del primer prompt, y solo para un proyecto
dentro de un repositorio Git; después, [Traspasar](#handing-off) mueve una
sesión. **Sesión: Dónde se ejecuta la sesión…** (en el menú Sesión, bajo Rama)
abre el menú de la etiqueta desde el teclado.

### Preparar un worktree nuevo

Un worktree recién creado solo tiene lo que Git sigue: ningún `.env`, ningún
`node_modules`, ninguna salida de compilación. Un proyecto puede decir lo que
necesitan sus worktrees en un archivo que confirma con él,
`.editora/worktree.json` en la carpeta del proyecto:

```json
{
  "setup": ["npm ci", "cp config.example.json config.json"],
  "teardown": "docker compose down",
  "windows": { "setup": "npm ci" },
  "copy": [".env*", "config/local.yml"],
  "ports": "3000-3099"
}
```

- **`setup`** se ejecuta en cada worktree nuevo antes del primer turno del
  agente: un comando o una lista, a través de tu shell (`bash`, o `cmd` en
  Windows). El primer comando que falla lo termina.
- **`teardown`** se ejecuta en el worktree justo antes de que Editora lo quite
  (cuando archivas o eliminas la sesión, o limpias worktrees). Se detiene a los
  dos minutos, y un fallo nunca conserva el worktree.
- **`windows`** contiene un `setup` o un `teardown` que se usa en su lugar en
  Windows.
- **`copy`** lista patrones glob de archivos que se copian de la carpeta de tu
  proyecto al worktree nuevo cuando no los tiene: los archivos que Git ignora,
  como `.env`. `*` se queda en una carpeta, `**` cruza carpetas; un glob que
  nombra una carpeta la copia entera. Un archivo que el worktree ya tiene nunca
  se sobrescribe, y los enlaces no se copian.
- **`ports`** es un rango (o un solo puerto). Cada sesión recibe de él un puerto
  propio, uno que ninguna otra sesión tiene y en el que nada escucha, como la
  variable de entorno `EDITORA_PORT`: la ven el agente y cada comando que
  ejecuta, y también la preparación, el desmontaje y lo que inicies desde el
  panel Ejecutar de la sesión. Dile a tu servidor de desarrollo que escuche en
  él (`npm run dev -- --port $EDITORA_PORT`) y dos sesiones podrán ejecutar la
  app a la vez.

Mientras se ejecuta la preparación, la transcripción de la sesión la muestra como
un paso, su salida está en el [panel Ejecutar](#run) bajo **En ejecución** (con
**Registro** y **Detener**), y el primer prompt espera. Cuando termina, el prompt
se envía. Si falla, la transcripción lo dice con el código de salida y dónde está
su salida, y la sesión empieza de todos modos. La preparación se detiene a los
30 minutos.

Son comandos del repositorio, ejecutados con tus permisos, así que Editora no usa
nada del archivo hasta que:

- **confías en el proyecto**; si no, Editora pregunta primero, como lo haría el
  agente de la sesión; y
- **apruebas este mismo archivo.** La primera vez que el worktree de un proyecto
  lo usa, y de nuevo cada vez que el archivo cambia, Editora muestra los
  comandos, los globs y los puertos y pregunta una vez. **Ejecutar preparación**
  lo aprueba; **Cancelar** no ejecuta nada, y el siguiente worktree nuevo vuelve
  a preguntar.

El archivo siempre se lee de la carpeta de tu proyecto, nunca del worktree, así
que un agente no puede cambiar lo que se ejecuta. Retirar la confianza en una
carpeta también olvida su aprobación.

### Quitar un worktree

Cuando archivas o eliminas una sesión que tiene un worktree, Editora comprueba
lo que contiene el worktree y pregunta. **Cancelar** es siempre la opción
predeterminada.

- **Nada que perder** (ningún cambio sin confirmar, ningún commit que solo esté
  en su rama): **Quitar worktree** quita la carpeta y su rama.
- **Contiene trabajo**: la pregunta nombra la carpeta y la rama y dice qué se
  perdería: cambios sin confirmar, commits que ningún remoto tiene, o ambas
  cosas. **Borrar worktree** quita la carpeta y, con ella, los cambios sin
  confirmar. Una rama con commits propios siempre se conserva.

En cualquier caso, la pregunta también nombra los archivos ignorados del
worktree (como `.env`), ya que se van con la carpeta.

Responde que no y el worktree se queda. Deshacer un archivado recupera la
sesión, y conserva el worktree si deshaces antes de responder; un worktree que
ya se quitó para entonces sigue quitado. Antes de quitarlo, Editora guarda el
estado del worktree, y volver a abrir la sesión vuelve a crear el worktree a
partir de él. Si mientras tanto su rama avanzó, el worktree vuelve a donde
estaba, en un HEAD separado, y la barra de estado ofrece activar la rama.

Cuando aún no confías en la carpeta del proyecto, la primera sesión en un
worktree pregunta una vez si confiar en el proyecto y en sus worktrees de
agente; los worktrees creados después no preguntan nada.

### Limpiar worktrees

**Sesión → Worktrees → Limpiar worktrees…** (**Sesión: Limpiar worktrees…** en
la paleta de comandos) lista todos los worktrees de agente que creó Editora, en
todos los proyectos: su sesión (o *sin sesión*, cuando la sesión se eliminó),
el estado de la sesión, la rama, cuándo cambió por última vez, su tamaño en
disco y lo que se perdería al quitarlo. La lista se rellena a medida que se lee
cada worktree; los tamaños llegan al final. La línea bajo la lista los suma.

- Los worktrees cuya sesión está archivada o ya no existe y que no contienen
  nada que perder se marcan por ti.
- Un worktree que contiene trabajo (cambios sin confirmar, commits que ningún
  remoto tiene) nunca se marca por ti, y su última columna dice qué se perdería.
  Márcalo tú y **Quitar** pregunta una vez más, nombrando cada uno.
- El worktree de una sesión fijada o en marcha, o uno sobre el que hay abierta
  una ventana del IDE, se lista pero no se puede marcar; pasa el puntero por su
  fila para leer por qué.

**Quitar** quita los worktrees marcados de uno en uno, cada uno como lo quita
el archivado: primero se guarda su estado en una instantánea, y una rama con
commits propios se conserva. Una línea bajo la lista dice cuál se está
quitando. **Cancelar** durante una eliminación se detiene después del worktree
en curso. Espacio marca la fila seleccionada desde el teclado.

### La cabecera de la sesión

Una línea sobre la transcripción dice dónde trabaja la sesión:

- **En un worktree**: el proyecto, la rama base → la rama del worktree, y
  **+N −M**, las líneas añadidas y quitadas frente a la base, cambios sin
  confirmar incluidos. Los números siguen las ediciones del agente, un momento
  después de que se asienten.
- **En la carpeta del proyecto**: el proyecto y su rama.

Haz clic en la rama para copiar su nombre; la barra de estado lo indica.
**Revisar** abre el [modo de revisión](#review-mode) sobre los cambios de la
sesión. El menú **Rama** reúne **Hacer commit…**, las formas de traer el
trabajo de vuelta, **Abrir PR…** (y **Arreglar checks** mientras falla una
comprobación de su pull request), el traspaso y **Abrir worktree en el IDE**,
que abre esa carpeta en una ventana del IDE. En una sesión en la carpeta del
proyecto reúne **Hacer commit…**, el traspaso y **Abrir proyecto en el IDE**.
Cuando la sesión tiene un pull request, su [banner](#pr) queda justo
debajo de esta línea.

Después de un squash o un cherry-pick, los números cuentan solo lo que cambió
desde entonces: el trabajo combinado ya está en la base. Un comando que no puede
actuar en ese momento aparece en gris en los menús y en la paleta, y su
descripción emergente dice por qué. Cuando la línea es estrecha, como en la
vista dividida, la rama y el menú **Rama** se quedan; el resto deja sitio, y
**Revisar** pasa al menú.

#### El recorrido hasta la fusión

Después del estado de la sesión, una sesión en worktree muestra cuánto ha
avanzado su rama en su camino hasta fusionarse: **Trabajando** · **Revisar** ·
**Con commit** · **PR abierta** · **Fusionada**. Los pasos superados se tiñen,
el paso en el que está ahora se rellena, y los que faltan son grises.

- **Trabajando**: el agente está trabajando, o aún no ha cambiado nada.
- **Revisar**: hay archivos cambiados, y algunos no tienen commit.
- **Con commit**: todos los archivos cambiados tienen commit en la rama.
- **PR abierta**: el pull request de la sesión está abierto.
- **Fusionada**: su pull request se fusionó, o fusionaste la rama desde la
  cabecera.

Haz clic en **Revisar** o **Con commit** para abrir el modo de revisión, y en
**PR abierta** o **Fusionada** para abrir el [panel PR](#pr). Cuando la línea es
estrecha, solo se queda el paso actual. Una sesión en la carpeta del proyecto
no tiene recorrido.

Antes de hacer commit, puede aparecer un paso ámbar **Fuera de la tarea** entre
**Revisar** y **Con commit**, con un número. Lista los archivos que cambió la
sesión y que no parecen relacionados con lo que se le pidió, cada uno con el
motivo:

- **Lista de riesgo**: la ruta está en el `.github/risk-paths.txt` del proyecto,
  si tiene uno (sus cabeceras `[group]`, sus globs y sus líneas `!`).
- **Configuración de CI, compilación o publicación**: flujos de trabajo,
  `pom.xml`, `build.gradle`, `package.json`, `Makefile`, un `Dockerfile` y
  similares.
- **Archivo de bloqueo**: `package-lock.json`, `yarn.lock`, `Cargo.lock`,
  `go.sum` y los bloqueos de los demás gestores de paquetes.
- **Archivo generado**: archivos minificados, mapas de código fuente, código
  generado, y todo lo que esté bajo `node_modules/` o bajo un `dist/`, `build/` o
  `target/` de primer nivel.
- **Solo formato**: el cambio es solo de espacios en blanco, como sangría,
  espaciado o saltos de línea.
- **No está en el plan**: el plan de la sesión nombra algunos de los archivos
  cambiados, pero no este.

Cada archivo tiene **Deshacer archivo**, que lo deja como lo tiene la rama base
(con **Deshacer** en la barra de estado), y **Conservar**, que lo oculta para
esta sesión. Un archivo que creó la sesión no se puede deshacer aquí; elimínalo
si no pertenece. El paso solo avisa: **Hacer commit** siempre funciona.

A su lado, aparece un paso ámbar **Pendientes** cuando los cambios de la sesión
añadieron comentarios TODO, FIXME, XXX, HACK o NOTE o pruebas omitidas
(`@Disabled`, `@Ignore`, `it.skip(`, `pytest.skip(`, `t.Skip(` y similares).
Lee los cambios de la rama desde Git, con commit o sin él, así que dice lo
mismo después de reiniciar Editora; las líneas que ya tenía la rama base no
cuentan. Haz clic en él para ver la lista: una fila abre la vista **Rama** del
panel Diff en ese cambio, y **Pedir al agente que los termine o los quite** pone
en el cuadro de mensaje un prompt con la lista para que lo leas y lo envíes. El
prompt pide al agente que conserve un comentario NOTE que solo explica algo.
Solo es un aviso: aún puedes hacer commit, y la pregunta de **Hacer commit…**
indica el mismo número. El paso se oculta cuando no queda nada pendiente. Un
agente puede comprobar la misma lista por sí mismo con la opción
`added_by_session` de la herramienta `todo_scan`.

#### Más carpetas

Una sesión de la CLI de Claude Code puede trabajar en más carpetas que la suya:
una biblioteca junto a la aplicación, un repositorio de documentación. Añádelas
en **Nueva sesión** (**Carpetas adicionales → Añadir…**) o más tarde con
**Añadir carpeta…** en el menú **Rama** o en **Sesión → Agente** (**Sesión:
Añadir carpeta…** en la paleta); **Quitar carpeta…** quita una. Primero se
confía en cada carpeta, con la misma pregunta que para la carpeta propia de la
sesión. El agente las recibe como `--add-dir` al iniciarse: la CLI no puede
recibir una mientras se ejecuta, así que el agente de una sesión inactiva se
reinicia con tu siguiente prompt, y uno ocupado después de su turno. La
descripción emergente del proyecto en la cabecera las lista. Los demás agentes
no tienen forma de recibir carpetas adicionales por ACP, así que los comandos
aparecen en gris para ellos, indicándolo.

#### Herramientas y servidores MCP

**Herramientas y servidores MCP…** (el menú **Rama**, **Sesión → Agente** o
**Sesión: Herramientas y servidores MCP…**) abre una ventana emergente en la
cabecera: si el agente tiene las herramientas propias de Editora, y después
cada servidor MCP que informa el agente con su estado: conectado, conectando,
fallido (la descripción emergente dice por qué), necesita iniciar sesión o
desactivado. Para Claude Code cada uno tiene un interruptor **Activado**; la CLI
guarda el interruptor para esta carpeta, así que las sesiones posteriores aquí
también empiezan con él. Los demás agentes no informan de sus servidores por
ACP, y la ventana emergente lo indica.

### Hacer commit

**Hacer commit…** (en el menú **Rama**, en el menú **Sesión** y en la paleta de
comandos) hace commit de lo que cambió la sesión, en su propia rama: en su
worktree, o en la carpeta del proyecto para una sesión que trabaja allí. No
lleva nada de vuelta a la base y nunca envía.

La pregunta lista los archivos cambiados, cada uno marcado: desmarca uno para
dejarlo fuera del commit. El mensaje de commit se rellena por ti: el título de
la sesión como primera línea, y después el inicio de la última respuesta del
agente. Cámbialo a tu gusto; debajo, un contador dice cuánto mide la primera
línea y se convierte en un aviso a partir de 72 caracteres, donde Git y las
forjas la cortan. Si una ventana del IDE tiene cambios sin guardar en archivos
de esa carpeta, la pregunta lo indica: el commit toma lo que hay en disco. Si
los cambios de la sesión añadieron comentarios TODO, FIXME, XXX, HACK o NOTE o
pruebas omitidas, la pregunta dice cuántos, como hace el paso **Pendientes** del
recorrido hasta la fusión (en la carpeta del proyecto: los que hay en lo que
estás confirmando). Solo es un aviso: **Hacer commit** sigue funcionando.

Hacer commit ejecuta los hooks del repositorio, como hace un commit en el IDE.
Si falla un hook pre-commit, no se hace commit de nada y una ventana muestra lo
que dijo el hook. Hacer commit nunca modifica un commit (amend) ni se salta los
hooks. Aparece en gris mientras el agente trabaja, y si un archivo cambió
mientras la pregunta estaba abierta, no se hace commit de nada: vuelve a mirar
y ejecútalo de nuevo. Después se vuelven a leer el **+N −M** de la cabecera y el
[panel Diff](#diff). También puedes hacer commit desde el
[modo de revisión](#review-mode), con el mensaje que escribiste allí.

### Modo de revisión

**Revisar** en la cabecera de la sesión (o **Sesión: Revisar cambios**,
**Revisar** en el resumen de un turno, o **Abrir revisión** en el panel Diff)
despliega la revisión completa sobre el centro de la ventana. Mientras tanto,
el panel lateral se cierra; la lista de sesiones se queda. Pulsa **Esc**, haz
clic en **Atrás** o vuelve a ejecutar Revisar para volver a la transcripción,
con el panel lateral como estaba.

![El modo de revisión: los archivos cambiados a la izquierda, el diff con un comentario bajo su línea, y el resumen, el mensaje de commit y Hacer commit, Enviar y Abrir PR a la derecha](/screenshots/docs/ade-review-mode.png "El modo de revisión en una sesión en worktree.")

- **Arriba**, qué comparar: la rama, los cambios sin confirmar, los cambios del
  agente aún no conservados, o un turno, como en el [panel Diff](#diff). Un
  commit abierto desde el [panel PR](#pr) muestra lo que cambió ese commit,
  nombrado arriba. Solo es para leer: no se ofrecen Conservar, Deshacer, Marcar
  como revisado ni los comentarios. Elige un ámbito arriba para salir.
- **A la izquierda**, los archivos cambiados, cada uno con `+` (nuevo), `−`
  (eliminado) o `●` (cambiado), su `+N −M` y una marca cuando está revisado.
  Escribe en el filtro para encontrar uno; haz clic en uno para mostrarlo en el
  diff.
- **En el centro**, el diff, con números de línea. Conservar, Deshacer, Marcar
  como revisado y sus teclas son los del panel Diff. Para comentar una línea,
  haz doble clic en ella, o pulsa `C` (o **Comentar** en un fragmento) para la
  primera línea cambiada del fragmento; escribe el comentario y pulsa
  **Comentar** (`Ctrl+Enter`, `⌘↩` en macOS). Es un comentario de revisión,
  como en el IDE, y aparece bajo su línea.
- **A la derecha**, lo que el agente dijo que hizo, y después:
  - **Enviar N comentarios al agente**: todos los comentarios abiertos sobre
    los archivos de la sesión, como un solo prompt.
  - **Marcar todo como revisado**: todos los archivos listados.
  - **Mensaje de commit**: escrito por ti a partir del título de la sesión y la
    última respuesta del agente. Edítalo a tu gusto; **Redactar de nuevo** lo
    vuelve a escribir.
  - **Hacer commit…**, **Enviar…** y **Abrir PR…**: lo mismo que en el menú
    **Rama**, y cada uno pregunta primero. Aparecen en gris mientras el agente
    trabaja, y Abrir PR una vez que la sesión tiene un pull request; el motivo
    aparece debajo.

### Traer el trabajo de vuelta

En una sesión en un worktree, el menú **Rama** (y los comandos de **Sesión**
con los mismos nombres) trae el trabajo de vuelta a la rama base:

- **Fusionar en la base…** añade un commit de fusión, o un solo commit
  **combinado** (squash). La pregunta ofrece ambos y elige el que elegiste la
  última vez para el proyecto.
- **Cherry-pick sobre la base…** copia los commits de la rama sobre la base uno
  a uno, conservando sus autores.
- **Enviar rama…** envía la rama a su remoto y fija su upstream la primera vez,
  como hace el push del IDE.

Cada uno pregunta primero, y la pregunta lista los commits, los archivos que
cambian y dónde está activa la rama base: en ningún sitio, en una carpeta
limpia, o en una carpeta con cambios sin confirmar en otros archivos, que se
quedan como están. Los cambios sin confirmar del worktree se confirman primero
en su rama; la pregunta lo indica, y **Enviar rama…** los nombra. Su mensaje de
commit es un campo de la pregunta, relleno con el título de la sesión: cámbialo
allí. El commit de un squash empieza con el mismo mensaje (con un commit de
fusión y nada sin confirmar, el campo espera hasta que elijas el squash).
Ninguno de ellos se ejecuta mientras hay un turno del agente en curso, y si el
worktree cambia mientras la pregunta está abierta, no se aplica nada: vuelve a
mirar y ejecútalo de nuevo.

Nunca queda nada fusionado a medias. Si la fusión o un commit provocaría un
conflicto, o la carpeta donde está activa la base tiene cambios sin confirmar
en los mismos archivos, Editora dice por qué y no cambia nada: fusiona primero
la base en la rama (o pídeselo al agente), o confirma esos cambios allí.

Después de una fusión, la cabecera dice **Fusionada en** la base, y la barra de
estado ofrece **Archivar y quitar el worktree…**.

### Traspasar

Una sesión puede moverse entre la carpeta del proyecto y un worktree, en ambos
sentidos, y seguir allí con la misma conversación:

- **Traspasar a un worktree…**, en una sesión en la carpeta del proyecto, crea
  un worktree y se lleva con él los cambios sin confirmar del proyecto. La
  carpeta del proyecto queda limpia.
- **Traspasar a la carpeta del proyecto…**, en una sesión en un worktree, trae
  los commits y los cambios del worktree de vuelta a la carpeta del proyecto
  como cambios sin confirmar, para que los revises y los confirmes. La carpeta
  del proyecto debe estar limpia, y los cambios no deben entrar en conflicto con
  ella; si no, no se mueve nada y la barra de estado dice por qué. El worktree
  se queda hasta que lo quites.

Una sesión solo se mueve entre turnos, y solo cuando ninguna ventana del IDE
tiene archivos sin guardar en la carpeta que deja. Una sesión con un agente que
no sea el Agente de Editora solo puede moverse antes de su primer prompt: esos
agentes guardan su sesión en la carpeta en la que empezaron.

## El compositor

El cuadro de prompt bajo la transcripción es una sola tarjeta redondeada. En
ella, de arriba abajo: lo que adjuntaste, como etiquetas; el campo ("Pregunta al
agente, o escribe @ para un archivo…"); y después una fila de etiquetas:

- **+** abre un pequeño menú: **Adjuntar archivos…**, **Adjuntar imagen…** y
  **Mencionar un archivo** (que escribe `@` por ti).
- Antes del primer prompt, dónde se ejecuta la sesión (consulta
  [Dónde se ejecuta una sesión nueva, en el compositor](#where-a-new-session-runs-in-the-composer)).
- El agente de la sesión. Una sesión conserva su agente; inicia una sesión
  nueva para usar otro.
- El modelo y el modo, cada uno un menú (consulta
  [Modo y modelo](#mode-and-model)), y el esfuerzo cuando el agente ofrece
  niveles (**Esfuerzo: Alto**).

A la derecha de la fila están el anillo de contexto (consulta
[Contexto y uso](#context-and-usage)) y un botón redondo:

| El botón | Cuándo | Hace |
| --- | --- | --- |
| ↑ **Enviar** | no hay ningún turno en curso | Envía el prompt (Enter) |
| ■ **Detener** | hay un turno en curso y el campo está vacío | Detiene el turno (Esc); los prompts en cola esperan |
| **En cola** (↑ con una pequeña pila) | hay un turno en curso y has escrito algo | Pone el prompt en cola (Enter); en una sesión de Claude Code configurada para enviar durante el turno, es **Enviar** y lo envía dentro del turno |

Pasa el puntero por el campo para ver sus teclas:

| Tecla | Hace |
| --- | --- |
| Enter | Envía el prompt (**Enviar**); mientras hay un turno en curso, lo pone en cola (o, en una sesión de Claude Code, lo envía dentro del turno: consulta [La cola](#the-queue)) |
| Shift+Enter | Una línea nueva |
| Esc | Detiene el turno en curso (**Detener**); los prompts en cola esperan |
| `@` | Menciona un archivo, un símbolo o los cambios de Git |
| `/` | Los comandos propios de Editora, y después los del agente |
| ↑ / ↓ | Tus prompts anteriores en esta sesión (en un campo vacío) |

`Ctrl+Shift+J` (**Sesión → Ir al mensaje**) pone el foco en el compositor desde
cualquier punto de la ventana. Cuando la sesión se ejecuta en una ventana del
IDE, el compositor lo indica, y lo que envías va al agente de esa ventana.

El cuadro de prompt crece con lo que escribes, hasta un 40 % de la columna,
aproximadamente; un prompt más largo se desplaza dentro de él.

Cuando la fila de etiquetas es corta, por ejemplo con un panel lateral abierto o
en un lado de la vista dividida, la etiqueta del agente se oculta; la fila de la
sesión en la barra lateral sigue nombrando su agente. **+**, las etiquetas de
modelo y de modo y el botón redondo se quedan enteros.

### Menciones, adjuntos y comandos

Como en el panel del agente del IDE:

- Escribe `@` para mencionar uno de los archivos o símbolos de la carpeta de la
  sesión, o sus cambios de Git; el agente recibe lo que mencionas con el prompt.
  La primera `@` en una carpeta la lee, así que una carpeta grande tarda un
  momento; mientras tanto, la lista dice **Buscando archivos en** la carpeta.
  Una sesión sin carpeta no tiene nada que mencionar: la lista lo indica, y en
  su lugar adjuntas archivos.
- Elige **+ → Adjuntar archivos…** o **+ → Adjuntar imagen…**, pega archivos o
  una imagen (una captura de pantalla), o suelta archivos o una imagen desde un
  navegador web en el campo para adjuntarlos. Una imagen aparece como miniatura
  sobre el campo (haz clic en ella para verla entera), cualquier otro archivo
  como una etiqueta; × o Retroceso en un campo vacío quita el último. El prompt
  de la transcripción indica lo que fue con él, y muestra una imagen adjunta como
  miniatura.
- Escribe `/` para ver primero los comandos propios de Editora: `/new` (una
  sesión nueva), `/side` (una sesión lateral a partir de esta), `/model`,
  `/mode`, `/review` y `/undo` (los cambios del último turno), `/rewind` (hasta
  un prompt anterior) y `/copy` (la última respuesta). Después vienen los
  comandos propios del agente (el `/compact` de Claude Code, por ejemplo).
  Hasta que el agente se ha iniciado y los ha ofrecido, la última fila de la
  lista lo indica.
- ↑ en un campo vacío recupera tus prompts anteriores en esta sesión.

### La cola

Escribe mientras el agente trabaja y el botón redondo pasa a ser **En cola**:
púlsalo o pulsa Enter y el prompt espera en una cola sobre la tarjeta, en una
fila compacta cada uno (el prompt cortado a una línea; pasa el puntero por
encima para verlo entero). Se envía cuando termina el turno, de uno en uno y en
orden. Cada prompt en cola tiene
**Enviar ahora** (detiene el turno y envía este primero), **Editar** (lo
devuelve al campo) y **Quitar**.

**Enviar durante el turno.** En una sesión de Claude Code, un prompt en cola
también tiene **Enviar durante el turno** mientras hay un turno en curso. El
prompt va al agente al momento, sin detenerlo: el agente lo recoge en su
siguiente paso (después de la herramienta que está ejecutando, por ejemplo) y
el turno sigue con él. La transcripción lo muestra como tu prompt, marcado
**Enviado durante el turno**, y la respuesta del agente va a continuación. Lo
que adjuntaste o mencionaste va con él, como con cualquier prompt. Si el turno
termina antes de que el agente lo recoja, el prompt vuelve al principio de la
cola y se envía como el turno siguiente. Un prompt enviado durante un turno
forma parte de ese turno: rebobina hasta el prompt propio del turno para
retirarlo. Desde el teclado, **Sesión: Enviar el primer prompt en cola durante
el turno** en la paleta de comandos hace lo mismo con el primer prompt en cola.

Para que Enter haga esto con cada prompt que envíes mientras hay un turno en
curso, pon **Ajustes → Agente de IA → Sesiones del ADE → Mientras se ejecuta un turno, Intro** en
**Lo envía durante el turno** (el valor predeterminado es **Pone el prompt en
cola**). Los demás agentes no tienen forma de recibir un prompt durante un
turno: sus prompts en cola no tienen **Enviar durante el turno**, la
descripción emergente de **Enviar ahora** dice por qué, y Enter siempre pone en
cola.

**Detener** (el botón redondo con el campo vacío, o Esc) pausa la cola: el
turno termina, los prompts en cola se quedan, y **Cola en pausa** aparece sobre
ellos; no se envía nada. Un turno que falla también pausa la cola, ya que lo que
pusiste en cola puede depender de él. Para seguir, pulsa **Enviar ahora** en un
prompt, que lo envía a él y después al resto, o envía un prompt nuevo desde el
campo, que va primero y la cola lo sigue. **Editar** y **Quitar** funcionan
mientras está en pausa.

Si el agente se detuvo, la cola te espera: **Enviar ahora** devuelve el prompt
al campo y vuelve a iniciar el agente, y Enter lo envía.

La cola se guarda con la sesión. Cierra el ADE (o Editora) con prompts en cola y
vuelven cuando abres la sesión de nuevo, en pausa bajo **Cola en pausa**: nada se
envía solo después de reiniciar. Los prompts que enviaste también se guardan, así
que **Up** en un campo vacío sigue recuperándolos.

### Compactación y Decisiones

Cuando el contexto del agente se llena, el agente lo *compacta*: resume la
conversación hasta ese momento y sigue a partir del resumen. La transcripción
muestra dónde ocurrió con un separador: **Contexto compactado** (o **Contexto
compactado con /compact** cuando lo pediste tú), con cuántos tokens tenía el
contexto antes y cuándo. Claude Code y el Agente de Editora lo comunican.

Un resumen puede perder lo que decidiste. Por eso la sesión guarda una lista
breve de **Decisiones** propia:

- las respuestas que diste a las preguntas del agente,
- los planes que aprobaste o devolviste,
- las herramientas que permitiste para siempre (**Permitir siempre**) o
  rechazaste,
- y cualquiera de tus propios mensajes que fijes: pasa el puntero sobre un
  prompt tuyo y pulsa el botón de fijar en la fila de debajo (o haz clic derecho
  en él y elige **Fijar en Decisiones**).

Tras una compactación, el siguiente prompt que envías lleva la lista al agente
una vez, antes de tus palabras, y una línea bajo tu prompt lo indica. El prompt
siguiente va solo. La lista conserva sus decisiones más recientes dentro de
2.000 caracteres; un mensaje largo se corta al fijarlo. Se guarda con la sesión,
así que también sobrevive al cierre del ADE.

El panel [Plan](#plan) muestra la lista bajo el plan, con lo que fue cada
decisión; **×** quita una.

### Contexto y uso

Junto al botón redondo, un pequeño anillo se llena a medida que la sesión usa
la ventana de contexto del agente, en ámbar desde el 80 % y en rojo desde el
95 %; su descripción emergente muestra la proporción, los tokens y lo que costó
la sesión, cuando el agente lo indica.

Haz clic en el anillo, o ejecuta **Sesión: Mostrar uso del contexto** (Sesión →
Agente), para ver qué llena la ventana. Con Claude Code obtienes una barra y una
fila por parte, como las lista su comando `/context`: el prompt del sistema,
las herramientas del sistema, las herramientas MCP, los archivos de memoria,
las skills, los mensajes, el búfer que se reserva libre para compactar y el
espacio libre, cada uno con sus tokens y su proporción. Una sesión nueva los
muestra antes de tu primer prompt, y se vuelven a leer después de cada turno.
Los demás agentes solo informan del total. Pulsa Esc o haz clic en otro sitio
para cerrarlo.

### Límites de uso de Claude

Con Claude Code, el pie de la barra lateral muestra cuánto de tu plan de Claude
está usado, como hace Claude Code Desktop: el **límite de 5 horas** (*5 h*) y
el **límite semanal** (*Semana*), cada uno como una proporción. Son los límites
de Claude, no de las sesiones del ADE. Haz clic en él, o pulsa Enter sobre él,
para ver una fila por límite con su barra y cuándo se restablece, la hora a la
que se leyeron las cifras y si el uso adicional está activado.

Pasado un umbral de aviso, las cifras se vuelven ámbar y, en una sesión de
Claude Code, una línea sobre el compositor dice cuánto de qué límite está usado
y cuándo se restablece ("Plan de Claude: 91% del límite semanal usado"); al
llegar al límite se vuelven rojas y la línea dice que se alcanzó el límite
("Plan de Claude: límite de 5 horas alcanzado"). Las sesiones de otros agentes
no muestran esa línea: los límites son de Claude.

Las cifras llegan con las propias respuestas de Claude Code, así que Editora no
le pide nada más a tu cuenta para obtenerlas. Aparecen en cuanto una sesión o
una acción de IA de Claude Code ha respondido desde que se inició Editora, y
los demás agentes no les añaden nada.

### Modo y modelo

En la fila de etiquetas del compositor, dos etiquetas muestran el **modelo** y
el **modo** de la sesión. El modo indica hasta dónde puede llegar el agente sin
preguntar: en Claude Code, **Preguntar** pregunta antes de cada cambio y
comando, **Editar** cambia archivos sin preguntar, **Plan** solo mira y
planifica, y **Auto** decide cada permiso por sí mismo. Otros agentes listan
sus propios modos y modelos. Haz clic en una etiqueta, o llega a ella con Tab y
pulsa Espacio, para elegir otro; la etiqueta se actualiza cuando el agente
cambia por su cuenta (después de que apruebes un plan, por ejemplo).

- **Elegir modo** (`Ctrl+Alt+.`, `⌥⌘.` en un Mac) y **Elegir modelo** abren las
  mismas opciones en un selector; **Siguiente modo** (`Ctrl+Alt+Shift+M`,
  `⌥⇧⌘M`) pasa al modo siguiente, como hace Shift+Tab en Claude Code. Están en
  **Sesión → Agente**. El propio Shift+Tab sigue moviendo el foco hacia atrás.
- Un modo que se salta las solicitudes de aprobación (Auto, bypass) aparece en
  ámbar con ⚠: el agente actúa sin preguntarte.
- Cuando el agente ofrece un nivel de razonamiento, una tercera etiqueta,
  **esfuerzo** (dice **Esfuerzo: Alto**, por ejemplo), lo elige.
  Para Claude Code lista los niveles que admite el modelo de la sesión
  (**Bajo**, **Medio**, **Alto**, **Muy alto**, **Máximo**), después de
  **Predeterminado**, el nivel propio de Claude Code para el modelo. Lo que
  elijas tiene efecto desde la siguiente petición del agente, y la sesión lo
  conserva: cuando la vuelves a abrir, Claude Code empieza en el mismo nivel.
- Un modo o modelo que el agente usa pero no lista se muestra como propio del
  agente.
- Cada sesión conserva su propio modo y modelo, en ambos lados de la vista
  dividida, y después de salir y volver a iniciar Editora.
- Una sesión cuyo agente está en reposo ([inactiva](#idle-sessions)) sigue
  ofreciendo lo último que ofreció su agente; tu elección se aplica cuando el
  agente vuelve, antes de que le llegue tu siguiente prompt.
- Cuando no hay nada que elegir (el agente no ofrece modos, o aún no se ha
  ejecutado y Editora no sabe nada de él), la etiqueta aparece en gris y su
  descripción emergente dice por qué.

En la transcripción, Page Up y Page Down desplazan, y `Ctrl+Home` y
`Ctrl+End` (`⌘` en un Mac) van al principio y al final. Desplazarse hacia arriba
hace que la transcripción deje de seguir el texto nuevo; volver al final, o
enviar un prompt, hace que lo siga de nuevo. Mientras lees más arriba y llega
más texto, **↓ Lo último** aparece abajo a la derecha; se vuelve ámbar, **↓ Te
está esperando**, cuando un permiso o un plan te espera, y la vista se queda
donde estás leyendo. Haz clic en él, o pulsa Enter sobre él, para ir al final.
Una sesión muy larga mantiene a la vista sus turnos más recientes; su primera
línea dice entonces que los anteriores no se muestran, y **Buscar en las
sesiones** los encuentra en el registro.

#### Turnos

Cada turno de una sesión se lee como cuatro partes, en una columna más o menos
del ancho de una página:

1. **Tu prompt**, como una burbuja a la derecha.
2. **Lo que hizo el agente**, como una línea. Mientras el turno está en curso,
   la línea bajo la transcripción dice qué está haciendo el agente ahora, cuánto
   lleva el turno y cuántos pasos dio (*Editando README.md · 0:07 · 3 pasos*), o
   *Te está esperando* mientras un permiso o un plan esperan tu respuesta.
   Cuando termina el turno, la línea dice lo que hizo, por ejemplo *Trabajó
   41 s · leyó 3 archivos · ejecutó `mvn test` · editó 1 archivo*. Haz clic en
   la línea, o llega a ella con Tab y pulsa Enter o Espacio, para ver debajo las
   llamadas a herramientas, los razonamientos y los subagentes del agente;
   hazlo otra vez para plegarlos.
3. **La respuesta del agente.**
4. **Un pie**: una etiqueta por cada archivo que cambió el turno, con las líneas
   añadidas y quitadas, y después **Revisar**, **Deshacer**, si el cambio se
   comprobó (consulta [Comprobado o sin verificar](#checked-or-not-verified)),
   cuánto duró el turno y un botón para copiar la respuesta. Haz clic en una
   etiqueta para ver el cambio de ese archivo en este turno en el panel
   [Diff](#diff).

Cuando uno de los pasos del agente falló, la línea muestra ✗ y lo indica, y los
pasos se quedan abiertos en el que falló. Para ver abiertos los pasos de todos
los turnos, mientras se ejecutan y después, activa **Desplegar siempre el
trabajo del agente** en **Ajustes → Agente de IA → Sesiones del ADE**. **Vista
del transcrito Cada paso** también los muestra todos abiertos.

Un prompt largo (más de 15 líneas o 2.000 caracteres) muestra sus primeras
líneas, con **Mostrar el prompt completo** debajo, y **Plegar el prompt** lo
vuelve a plegar.

El enlace a un archivo en la transcripción (en la tarjeta de una herramienta o
en una respuesta) muestra ese archivo en el panel [Diff](#diff) cuando el agente
lo cambió y aún no lo has revisado; cualquier otro archivo se abre en una
ventana del IDE. Shift+clic, o Shift+Enter, siempre lo abre en una ventana del
IDE. Un turno que cambió muchos archivos muestra las primeras ocho etiquetas en
su pie, y después **+N más**, que muestra el resto.

El código de la transcripción usa los colores de sintaxis del tema de tu editor:
las líneas que muestra una tarjeta Write o Edit (en el lenguaje del archivo,
también las líneas quitadas, cada una aún marcada con `+` o `-`), un bloque de
código en una respuesta (según su etiqueta de lenguaje; uno sin etiqueta solo
cuando es claramente JSON, XML o HTML) y la salida de una herramienta cuando es
JSON, XML o HTML. Todo lo demás queda sin colores, y también un bloque muy largo
hasta que está completo.

Señala un prompt o una respuesta (o llega a ellos con Tab) para mostrar la fila
de debajo: cuándo se envió (señala la hora para ver la fecha completa),
**Copiar** y, en un prompt, **Copiar al compositor** (pone su texto en el
compositor, después de lo que hayas escrito) y **↶** (consulta
[Rebobinar hasta un prompt](#rewinding-to-a-prompt)). Una sesión que se vuelve a
abrir conserva sus horas; una que su agente reprodujo de nuevo las muestra para
los prompts que puede emparejar.

Mientras hay un turno en curso, la lista de tareas actual del agente queda
fijada sobre la transcripción (*Tareas · 2 de 4*), y se pliega a una línea
cuando termina el turno.

Cuando el agente tiene un plan para que lo apruebes, la transcripción lo muestra
en una **tarjeta de plan**: el propio plan (las primeras 20 líneas, cortadas
donde termina un párrafo, un elemento de lista o un bloque de código, con
**Mostrar el plan completo** para uno más largo y **Plegar el plan** para
volver a plegarlo), y después **Implementar**, **Solo aprobar**, **Rechazar** y
**Abrir plan**. Un agente que pregunta con sus propias palabras, como hace
Claude Code, tiene esas respuestas en **Más**. Un plan escrito en el modo plan
es la respuesta justo encima de la tarjeta. En cuanto respondes, los botones
desaparecen y la tarjeta dice qué fue del plan (*el agente lo lleva a cabo*,
*su próximo prompt inicia el trabajo*, *Plan rechazado*); el plan se queda ahí
para volver a leerlo. El plan espera hasta que lo respondas, incluso mientras
miras otra sesión, y el agente no se detiene mientras tanto. Elegir otro modo
en el compositor también cuenta como respuesta. Cada turno que cambió archivos
termina con un resumen: **Conservar todo** marca todos los archivos como
revisados, **Revisar** abre el panel [Diff](#diff) en ese turno, **Deshacer**
devuelve los archivos del turno a como estaban (tras preguntar, y nombrando los
turnos posteriores que cambiaron los mismos archivos: un archivo abierto recibe
una edición que se puede deshacer, y un archivo cerrado se escribe en disco
después de guardar una copia en el historial local), y **Guardar todo** guarda
los archivos que una ventana del IDE tiene abiertos con cambios sin guardar.

#### Comprobado o sin verificar

Un turno que cambió código dice en su pie si el agente comprobó el cambio
después de su última edición:

- **✓ Comprobado**: una compilación, una prueba, un diagnóstico o una
  comprobación en el navegador se ejecutó después de la última edición y pasó.
- **✗ Comprobaciones fallidas**: la última de esas comprobaciones falló.
- **○ Sin verificar**: el código cambió y después no se ejecutó ninguna
  comprobación.

Un turno que no cambió nada, o solo documentación (Markdown, texto, un README),
no muestra ninguna etiqueta. Editora lee las propias llamadas a herramientas del
turno: comandos como `mvn test`, `npm test`, `pytest`, `go test`, `cargo test`,
`gradle test` o `make test`, y las herramientas **test_results**,
**get_diagnostics** y de navegador de Editora. Señala la etiqueta para ver en
qué comprobación se basa.

Cuando la respuesta del agente dice que el trabajo está hecho (*las pruebas
pasan*, *arreglado*, *hecho*) pero la etiqueta dice **Comprobaciones fallidas** o
**Sin verificar**, la etiqueta toma el color de acento y el resumen ofrece
**Pedir al agente que verifique**. Pone en el compositor un mensaje que pide al
agente que ejecute sus comprobaciones, o que mire la que falló. No se envía nada
hasta que lo envías, y nada espera por ello: la etiqueta solo te informa. El
comando **Sesión: Pedir al agente que verifique** de la paleta de comandos hace
lo mismo.

### Rebobinar hasta un prompt

Señala uno de tus prompts en la transcripción y pulsa el botón **↶** de la fila
de debajo, o haz clic derecho en él y elige **Rebobinar hasta aquí…**, para
deshacer lo que hizo el agente a partir de ese prompt. Desde el teclado, pulsa
la tecla Menu o Shift+F10 en la transcripción: abre ese menú para el prompt más
reciente en pantalla, o para la tarjeta a la que llegaste con `Alt+↑` y
`Alt+↓`. **Sesión → Plan y turno → Rebobinar…** hace lo mismo para cualquier
prompt: lista los prompts que aún puedes rebobinar, el más reciente primero,
para que elijas uno.

- Los archivos que cambiaron el turno de ese prompt y todos los turnos
  posteriores vuelven a como estaban antes de ese turno. Los archivos que el
  agente no cambió no se tocan.
- Primero, una pregunta lista cada archivo, nombrado desde la carpeta de la
  sesión, y lo que le pasará. No cambia nada hasta que eliges **Rebobinar y
  editar**.
- Un archivo que editaste después de que el agente lo dejara vuelve a su copia
  del historial local de antes de ese turno, y la pregunta dice que tus
  ediciones posteriores se sustituyen. Un archivo que creó el agente se deja
  para que lo borres tú.
- Un archivo abierto se restaura como una sola edición que puedes deshacer. Un
  archivo cerrado recibe antes una copia en el historial local.
- En un repositorio Git, Editora también toma una instantánea de los archivos de
  la sesión al empezar cada turno. Un archivo que el agente cambió sin que
  Editora lo viera (con un comando de shell como `sed -i` o `npm install`, o un
  agente que escribe los archivos por sí mismo) vuelve a esa instantánea, y un
  archivo que creó en esos turnos se elimina. Los archivos ignorados (los de
  `.gitignore`) no están en las instantáneas y se dejan como están. Las
  instantáneas nunca tocan tu rama, tus cambios preparados ni tu stash, y se
  eliminan cuando archivas o eliminas la sesión.
- Los prompts rebobinados se marcan **↶ Rebobinado**, y el primero vuelve al
  compositor, para que puedas editarlo y enviarlo de nuevo.
- Si algunos archivos no se pudieron restaurar (uno en el que escribiste
  mientras tanto), la transcripción dice cuáles, y los prompts no se marcan:
  ejecuta **Rebobinar hasta aquí…** de nuevo para el resto.

**En una sesión de Claude Code**, la pregunta ofrece dos respuestas:

- **Archivos y conversación** (la predeterminada) restaura los archivos y
  también hace retroceder al agente: olvida esos turnos, como si no se hubieran
  ejecutado. La transcripción dice **La conversación del agente también se
  retrocedió**. Una sesión cuyo agente se liberó mientras estaba inactiva se
  rebobina al reanudarse.
- **Solo archivos** restaura los archivos y deja que el agente recuerde los
  turnos, como con los demás agentes.

**Con los demás agentes** (y con **Solo archivos**), el agente no olvida esos
turnos: esos agentes no tienen forma de retirarlos. Tu siguiente prompt le dice
qué archivos se restauraron, y esa nota aparece bajo el prompt. Mientras hay un
turno en curso, **↶** aparece en gris y su descripción emergente dice por qué:
detén primero el turno o deja que termine. Un prompt que se ejecutó antes de que
la sesión se abriera en esta ventana (uno que su registro o su agente vuelven a
mostrar) no tiene **↶**: Editora no tiene constancia de lo que cambió.

### Editar un prompt y volver a ejecutarlo

**Editar y volver a ejecutar…** en la fila de un prompt (o en su menú del clic
derecho) hace un rebobinado y un prompt nuevo en un solo paso. La tarjeta del
prompt se convierte en un editor con su texto. Cámbialo y pulsa **Enter**
(**Shift+Enter** empieza una línea nueva, **Esc** devuelve la tarjeta). No se
rebobina nada hasta que pulsas Enter.

- Los archivos se restauran como los restaura **Rebobinar hasta aquí…**. Cuando
  algún archivo fuera a cambiar, primero se muestra la misma lista de archivos;
  cuando no cambiaría ninguno, no se pregunta nada.
- En una sesión de Claude Code la conversación del agente también retrocede: no
  hay nada que elegir, porque volver a ejecutar un prompt significa que su turno
  nunca ocurrió. Con los demás agentes, el prompt editado lleva la nota que dice
  qué se restauró, y la línea bajo el editor lo indica.
- Si los archivos no se pueden restaurar, o respondes que no, tu texto editado
  espera en el compositor, sin enviar.

### Bifurcar una sesión desde un turno

**Bifurcar desde aquí** en la fila de un prompt (o **Bifurcar desde aquí** en su
menú del clic derecho) inicia una sesión nueva tal como estaba esta cuando
terminó ese turno. Se ofrece una vez que el turno ha terminado.

- En un repositorio Git, la sesión nueva recibe un worktree propio, sacado de la
  rama en la que trabaja esta sesión. Sus archivos quedan como estaban al final
  de ese turno (a partir de la instantánea del turno), mostrados como cambios
  sin confirmar. Los cambios hechos después, aquí o en turnos posteriores, no
  están en la bifurcación. Sin una instantánea de ese turno, el worktree tiene
  el último commit de su rama, y la transcripción lo indica. Fuera de un
  repositorio Git, la bifurcación trabaja en la misma carpeta.
- En una sesión de Claude Code, el agente de la sesión nueva empieza con la
  conversación de esta sesión hasta el final de ese turno, como propia. Los
  demás agentes no pueden copiar una conversación: los prompts y las respuestas
  anteriores (sus últimos 6.000 caracteres) van con tu primer prompt como una
  nota, y la transcripción lo indica.
- La bifurcación espera tu primer prompt, con el mismo agente, modelo y modo.

### Los botones del resumen

Cuando termina un turno, su pie cierra la transcripción. Sobre el pie del
último turno, un resumen dice lo que el pie no dice: que el turno falló, cuántas
de sus tareas están hechas y cómo respondiste a su plan. El siguiente prompt
quita el resumen; cada turno conserva su pie.

Cada botón de la tarjeta de plan y del pie es también un comando de la paleta
de comandos y del menú **Sesión**: **Implementar el plan**, **Solo aprobar el
plan**, **Rechazar el plan…**, **Abrir el plan**, **Revisar el último turno**,
**Deshacer el último turno…** y **Reintentar el turno fallido**. La paleta
también tiene **Ejecutar la acción 1 del resumen** y **Ejecutar la acción 2 del
resumen**, el primer y el segundo botón del resumen (**Revisar** y **Deshacer**
del último turno cuando el agente no ofrece ninguno propio). **Implementar el
plan** (`Ctrl+Alt+Shift+I`) y **Rechazar el plan…** (`Ctrl+Alt+Shift+X`) tienen
teclas; los demás no tienen teclas propias, y puedes asignarles algunas en tu
[mapa de teclado](/docs/keymaps). Mientras una
tarjeta no se muestra, sus comandos aparecen en gris y dicen por qué.

Un agente puede ofrecer en su lugar una pregunta y hasta dos botones propios. Lo
hace terminando su respuesta con un comentario que la transcripción no muestra:

```text
<!-- editora:ask {"question": "Run the tests now?", "buttons": [
  {"label": "Yes, run them", "reply": "Yes, run the tests."},
  {"label": "Open Diff", "command": "tool.adeDiff"}]} -->
```

Señala un botón para ver qué envía o qué abre. Un botón **reply** cuyo texto es
su etiqueta lo envía como tu siguiente prompt. Uno cuyo texto dice más que su
etiqueta pone el texto en el compositor, para que lo leas y pulses Enter. Un
botón **command** muestra uno de los paneles laterales: Diff
(`tool.adeDiff`), PR (`tool.adePr`), Ejecutar (`tool.adeRunTest`), Plan,
Terminal, Archivos o Problemas. O abre uno de estos, exactamente como lo hace su
entrada de menú:

| Comando | Botón | Qué abre |
| --- | --- | --- |
| `ade.commit` | Hacer commit… | La pregunta de [Hacer commit](#committing) |
| `ade.openPr` | Abrir PR… | La pregunta de [Abrir PR](#pr) |
| `ade.session.merge` | Fusionar en la base… | La pregunta de [Fusionar en la base](#taking-the-work-back) |
| `ade.pr.fixChecks` | Arreglar checks | Un prompt sobre las comprobaciones que fallan, en el compositor, sin enviar |
| `ade.archiveSession` | Archivar sesión | Archivar, con Deshacer en la barra de estado |
| `ade.newSideSession` | Nueva sesión lateral… | El diálogo [Nueva sesión lateral](#side-sessions) |

Cada uno de ellos te pregunta antes de cambiar nada, y el botón muestra el
nombre que le da Editora, lo llame como lo llame el agente. Uno que no puede
actuar en ese momento (el agente sigue trabajando, la sesión no tiene pull
request o no tiene worktree) aparece en gris, y al señalarlo dice por qué. Por
ejemplo, un agente que terminó un arreglo podría acabar con:

```text
<!-- editora:ask {"question": "Commit the fix?", "buttons": [
  {"label": "Commit", "command": "ade.commit"},
  {"label": "Open Diff", "command": "tool.adeDiff"}]} -->
```

El cuadro muestra cualquier otro comando como texto simple y nunca lo ejecuta:
Push, Cherry-pick y Delete nunca son botones. A los agentes del ADE que usan
las herramientas de Editora se les informa de estos botones. Para otros
agentes, pídeselos en el `AGENTS.md` o el `CLAUDE.md` del proyecto.

## Subagentes

Algunos agentes delegan partes de una tarea en subagentes (la herramienta
`Agent` de Claude Code, por ejemplo), uno o varios a la vez, a veces en segundo
plano. Cada uno es una tarjeta en la transcripción, en el punto donde el agente
lo inició, plegada:

- Su cabecera dice **Agente**, el nombre del subagente y lo que hace (se omite
  cuando el nombre ya empieza por eso), cuántos pasos dio y cuánto tiempo
  trabajó. El tiempo que pasó esperando tu respuesta no se cuenta.
- Mientras se ejecuta, la línea bajo la cabecera muestra su último paso, y
  **Detener** detiene solo ese subagente (cuando el agente lo permite); un
  lector de pantalla oye *Detener el subagente* y su nombre.
- Cuando termina, la línea muestra el inicio de su informe, la respuesta que
  recibió el agente.

Haz clic en la cabecera, o pulsa **Enter** o **Espacio** sobre ella, para abrir
la tarjeta; **Right** la abre y **Left** la pliega. Abierta, lista debajo los
pasos propios del subagente, con sangría, y una fila plegada **Mensajes** con lo
que escribió, mostrado como texto con formato. Cuando termina, la tarjeta
abierta acaba con su **Informe**, plegado si es largo, y **Copiar** en la
tarjeta copia el informe.
En la transcripción, lleva el teclado a una tarjeta con `Alt+↑` y `Alt+↓`, y
usa después las mismas teclas. Los pasos de un subagente nunca aparecen como
propios del agente.

El panel del agente de la ventana del IDE muestra la misma tarjeta, solo
plegada, con **Ver los pasos en el ADE**, que abre el ADE.

## Aprobaciones

Cuando el agente quiere ejecutar un comando, cambiar un archivo o usar una
herramienta que necesita permiso, la sesión muestra **!** y la solicitud se
acopla sobre el compositor, en ámbar, hasta que respondas: *¿Permitir
`mvn test`?*, con **Permitir una vez**, **Permitir…** y **Rechazar**. Cuando
pregunta uno de los subagentes del agente (la herramienta `Agent` de Claude
Code, por ejemplo), la línea de debajo nombra al subagente: *Subagente
«Comprobar las pruebas»*. Con varias en espera, la zona acoplada muestra la más
antigua y dice *1 de 3 en espera*; ↑ y ↓ (o las pequeñas flechas de la zona
acoplada) pasan de una a otra. Elige cuánto dura la respuesta:

- **Permitir una vez** (o Enter en el compositor vacío): solo esta solicitud.
- **Permitir… → Permitir en esta sesión**: hasta que el agente de esta sesión
  se detenga (su agente sale, archivas la sesión o cierras la ventana). Las
  demás sesiones siguen preguntando.
- **Permitir… → Permitir siempre en este proyecto**: para todas las sesiones de
  este proyecto, tanto en el ADE como en las ventanas del IDE.

Para un comando, una respuesta recordada cubre el programa y su subcomando
(permitir `git status` no permite `git push`); el menú **Permitir…** dice qué
cubre. **Rechazar**, o Esc en la zona acoplada, lo deniega esta vez. Para
rechazar con un motivo, escríbelo en el compositor mientras la solicitud está
acoplada y pulsa Enter: la solicitud se deniega y lo que escribiste va al agente
como tu siguiente prompt. En el punto donde se hizo la solicitud, la
transcripción conserva una línea que dice qué se pidió, cómo respondiste y
cuándo (*✓ `mvn test` permitido una vez · 14:02*). Las reglas son las mismas que
en el IDE, cuyo panel Agente de IA muestra la solicitud como una tarjeta:
consulta la página [Agente de IA](/docs/ai#ai-agent).

**Agente: Permitir** (`Ctrl+Alt+Y`), **Agente: Permitir en esta sesión**
(`Ctrl+Alt+Shift+Y`) y **Agente: Rechazar** (`Ctrl+Alt+X`) responden a la
solicitud en espera más antigua de la sesión abierta, tanto en el ADE como en
una ventana del IDE. Una solicitud respondida en una ventana aparece como
respondida en la otra.

Para retirar una respuesta "Siempre", abre **Ajustes → Agente de IA →
Solicitudes siempre permitidas** (desde una ventana del IDE) y pulsa **Quitar**
en ella; el agente vuelve a preguntar.

### Acciones hacia fuera

Algunos comandos llegan más allá de tu equipo: enviar una rama, abrir o fusionar
un pull request, crear una release, publicar un paquete, desplegar, enviar
correo. En el ADE siempre preguntan primero, **en todos los modos, Auto
incluido**, e incluso cuando una respuesta anterior habría permitido el comando.
La solicitud se acopla como de costumbre, con una línea debajo que dice qué tipo
de acción es: *↗ Acción hacia fuera: envíos (push) a otras ramas*. Su menú
**Permitir…** ofrece **Permitir siempre envíos (push) a otras ramas en este
proyecto** (o la clase en la que está el comando) en lugar de «en esta sesión»;
**Ajustes → Agente de IA → Solicitudes siempre permitidas** la lista, y
**Quitar** la retira.

Enviar la rama propia de la sesión (la de su worktree, como en
`git push -u origin HEAD`) no pregunta. Un push a cualquier otra rama sí, y
también `git push origin HEAD:main`, un push forzado, una etiqueta o cualquier
push desde una sesión que trabaja en la carpeta del proyecto en lugar de en su
propio worktree.

Editora lee cada línea de comando, comandos encadenados incluidos, pero no lo que
ejecuta un script o un alias. Claude Code, el Agente de Editora y los agentes que
preguntan antes de sus comandos se detienen en la tarjeta. Un agente que ejecuta
sus comandos sin preguntar no se detiene: en su lugar, el turno muestra una
línea, *↗ Acción hacia fuera ejecutada sin preguntar (pull requests, issues y
releases): gh release create v1.0.0*.

### Preguntas del agente

Claude Code a veces te pide que elijas antes de seguir: qué enfoque tomar, qué
archivos cubrir. Sus preguntas se acoplan sobre el compositor (en el panel
Agente de IA del IDE son una tarjeta), y la sesión te espera igual que con un
permiso: **!** en la barra lateral, **Te necesita**, una notificación, **Ir a
la siguiente que te espera** y **↓ Te está esperando** la cuentan.

La tarjeta contiene de una a cuatro preguntas, cada una bajo un encabezado
corto. Elige una respuesta, o tantas como quieras donde la tarjeta dice **Elija
las que quiera**; o elige **Otra** y escribe la tuya. Cuando el agente envió una
vista previa con sus opciones, la vista previa de la opción en la que estás
aparece debajo de ellas.

- ↑ y ↓ pasan de una opción a otra, Espacio elige o marca la opción en la que
  estás, y Enter la elige y pasa a la siguiente pregunta, o responde cuando
  todas las preguntas tienen respuesta. **Responder** hace lo mismo con el
  ratón.
- Esc, **Rechazar** o **Agente: Rechazar** le dicen al agente que no vas a
  responder; sigue sin las respuestas. **Agente: Permitir** nunca responde una
  pregunta.
- Enter en el compositor vacío, o `Alt+↑` y `Alt+↓` en la transcripción, te
  llevan a la primera opción. El texto escrito en el compositor y enviado
  rechaza las preguntas y va al agente como tu respuesta.
- Un conjunto largo de preguntas hace más alta la zona acoplada, hasta un 40 %
  de la transcripción, aproximadamente, y se desplaza dentro de ella.

En el punto donde preguntó el agente, la transcripción conserva una línea con lo
que elegiste, *✓ Respondida: Color: Azul · Pruebas: Unit, FX*. Una sesión
cerrada lo muestra igual.

### Cuando el agente parece atascado

A veces un agente da vueltas en círculo: ejecuta el mismo comando una y otra
vez, o lee y busca sin llegar a ninguna parte. El ADE vigila las llamadas a
herramientas de todos los agentes mientras se ejecuta un turno, y la sesión
**parece atascada** cuando el agente hace:

- la misma llamada (la misma herramienta con los mismos argumentos) tres veces,
- la misma llamada y falla tres veces, o
- veinte llamadas seguidas que no cambian ningún archivo ni leen ninguno que no
  hubiera leído antes.

El ADE nunca detiene el turno por ti. La sesión muestra **!** con *Parece
atascado* en la barra lateral, cuenta como que te espera (**Te necesita**, **Ir a
la siguiente que te espera** y el recuento de las que esperan), y una tarjeta se
acopla sobre el compositor:

- **Empujar** le dice al agente lo que está haciendo y le pide que pruebe otra
  cosa. Claude Code recibe la nota en el turno en curso; cualquier otro agente
  la recibe como tu siguiente prompt, en la cola, cuando termina el turno.
- **Dejar que siga** oculta la tarjeta y vuelve a vigilar el turno desde ahora.
- **Detener** detiene el turno, como el botón Detener.

La tarjeta no bloquea el compositor: lo que escribes y envías va al agente como
de costumbre. El Agente de Editora tiene su propia protección y detiene un turno
que repite la misma llamada cinco veces.

## Paneles laterales

La franja del borde derecho de la ventana tiene un botón por panel, en el orden
de sus teclas: Diff, Plan, Terminal, Archivos, Ejecutar, Problemas, PR, Vista
previa, Historial y Git (`Ctrl+Alt+1` … `9`, luego `0`), y después Depurar, que
no tiene tecla propia. Señala un botón para ver el nombre y la tecla de su
panel. Pulsa uno para mostrar ese panel y entrar en él; pulsa el
botón del panel mostrado para ocultar la columna y volver a la transcripción. La
**×** de la fila de título del panel también lo oculta. La tecla de un panel te
lleva a él cuando se muestra pero el teclado está en otro sitio, y lo oculta
cuando el teclado ya está en él. **Ventana → Paneles laterales** y la paleta de
comandos (**Panel lateral: Diff**, **Panel lateral: Plan**, …) hacen lo mismo.
Los paneles siguen a la sesión abierta en la transcripción; los paneles de
carpeta siguen a la carpeta en la que trabaja (su worktree o, si no, su
proyecto).

El panel lateral está cerrado hasta que lo abres, y nunca se abre solo cuando el
agente cambia un archivo o ejecuta algo. En su lugar, mientras está cerrado, los
botones de la franja llevan insignias sobre la sesión que estás mirando:

- **Diff**: cuántos archivos cambió el agente que aún no has conservado.
- **Problemas**: cuántos errores y avisos encontraron los servidores de lenguaje
  en los archivos que cambió esta sesión; ámbar para avisos, rojo en cuanto hay
  un error.
- **Ejecutar**: un punto verde mientras el agente ejecuta un comando o se
  ejecutan las pruebas de la carpeta; si no, en ámbar, cuántas líneas cambió la
  sesión que, según el informe de cobertura de la carpeta, ninguna prueba
  ejecutó ([Cambios sin probar](#untested-changes)).
- **PR**: un punto para las comprobaciones del pull request: verde cuando pasan,
  ámbar mientras se ejecutan, rojo cuando falla una.
- **Plan**: cuántas tareas del plan están hechas, como *2/5*.
- **Git**: lo que espera la rama. Un número rojo de conflictos; si no, un punto
  ámbar mientras hay un merge o un rebase en curso; si no, los commits por subir,
  como *↑2* (*↑2↓1* en ámbar cuando también hay commits por traer, *↓1* cuando
  solo hay de esos). Nada cuando la rama está al día con la que sigue.
- **Depurar**: un punto verde mientras se ejecuta una sesión de depuración en la
  carpeta, ámbar mientras una está en pausa.

La descripción emergente del botón dice lo mismo con palabras. Cada sesión
recuerda su propio panel lateral: si estaba abierto, qué panel y qué ancho
tenía. Cambia de sesión y cada una vuelve como la dejaste; una sesión nueva
empieza con el panel cerrado.

En una ventana de menos de 1.100 píxeles de ancho, el panel lateral se superpone
a la transcripción desde la derecha en lugar de estrecharla. **Esc**, o un clic
fuera de él, lo cierra (en los paneles Terminal y Vista previa, Esc va primero
al shell o a la página). Ensancha la ventana y vuelve a situarse junto a la
transcripción.

Un panel que aún no tiene nada ofrece qué hacer a continuación: el panel
Ejecutar, antes de cualquier ejecución, tiene **Ejecutar pruebas** y, cuando el
proyecto tiene una configuración de ejecución que el ADE puede iniciar (o que
puede iniciar una ventana del IDE sobre la carpeta), **Ejecutar app**; el panel
PR ofrece **Abrir PR…** en cuanto la rama de la sesión tiene commits; Vista
previa pone las teclas en su campo de dirección y ofrece la dirección de una
aplicación que se ejecuta desde la carpeta.

El agente de la sesión que estás mirando puede mostrarte un panel cuando
deberías mirarlo, como el Diff después de un cambio, o un archivo en una línea
en Archivos. Nunca mueve el teclado, así que lo que estás escribiendo en el
compositor se queda ahí, y no puede mostrar los paneles de una sesión que no
estás mirando.

Un panel oculto no trabaja, así que tener muchas sesiones no cuesta nada extra
en los paneles que no estás mirando. Shift+F10 o la tecla Menu abren el menú de
una fila en todos los paneles. Un panel sin nada que mostrar es su única frase,
sin ninguna lista vacía debajo.

**Preguntar al agente**, en una prueba fallida en Ejecutar, los cambios sin
probar en Ejecutar, un problema en Problemas y una comprobación fallida en PR (un botón y una entrada del menú de
la fila; **Panel lateral: Preguntar al agente** en la paleta de comandos), pone
en el compositor un prompt sobre esa fila: la prueba con su fallo y su traza, el
problema con su archivo y su línea, la comprobación con el final de su log.
Léelo, cámbialo si quieres y envíalo; Editora nunca lo envía por ti.

### Plan

El plan actual de la sesión abierta: *2 de 5 hechas* con una barra de progreso,
y después una fila por tarea con ☐ pendiente, ◐ en curso o ☑ hecha, y la
prioridad del agente (Alta, Media, Baja) cuando la envió. Un prompt nuevo lo
vacía hasta que el agente envía el plan de ese turno. **Plan: Copiar tarea**
(también tu atajo de copiar) y **Plan: Copiar plan** copian como una lista de
verificación de Markdown.

Sobre las tareas muestra el plan que espera tu respuesta y, después de que lo
apruebes, el plan aprobado (*Plan aprobado, turno 3*) mientras el agente lo
lleva a cabo. Una tarea que seleccionaste sigue seleccionada mientras el agente
actualiza el plan, y un comentario que empezaste a escribir te espera cuando
vuelves a esa sesión. En el campo de comentario bajo las tareas, **Enter** envía
el comentario al agente (sobre la tarea seleccionada, cuando hay una
seleccionada) y **Shift+Enter** empieza una línea nueva, como en el compositor.

Debajo de todo, plegado, **Listas de tareas anteriores** conserva todas las
listas de tareas que el agente envió en los turnos anteriores de esta sesión, la
más reciente primero: cuándo llegó, hasta dónde llegó (☑ **Terminada**, o ◌
**Detenida** con tareas pendientes), *N de M hechas* y sus primeras tareas.
**Plan: Copiar lista de tareas** copia la seleccionada. (Esto era el panel
Tareas; **Panel lateral: Listas de tareas** muestra ahora el panel Plan.)

Bajo el plan, **Decisiones** lista lo que decidiste en esta sesión, como explica
[Compactación y Decisiones](#compaction-and-decisions): el tipo (*Respondida*,
*Plan aprobado*, *Plan rechazado*, *Siempre permitido*, *Rechazado*, *Fijado*) y
las palabras. **×** en una fila la quita de la lista. Se oculta mientras la
lista está vacía.

### Diff

Lo que cambió la sesión abierta, archivo por archivo y fragmento por fragmento:
un vistazo rápido junto a la transcripción. **Abrir revisión** (a la derecha de
sus herramientas) abre el [modo de revisión](#review-mode) para la revisión
completa. El cuadro de arriba elige qué comparar:

- **la rama** (primero, para una sesión en un worktree): el worktree frente al
  punto donde su rama salió de su base, confirmado y sin confirmar, archivos
  nuevos incluidos;
- **Cambios del agente aún no conservados**: lo que escribió el agente y aún no
  has conservado;
- **un turno**: lo que escribió ese turno. El **Revisar** del resumen de un
  turno abre esto.

Cada archivo muestra su ruta en la carpeta de la sesión (una larga renuncia
primero a sus carpetas; pasa el puntero por encima para ver la ruta completa),
sus recuentos `+N −M` y qué turnos lo escribieron; cada fragmento muestra sus
líneas, con los colores de sintaxis del archivo.
Una línea añadida que, según el informe de cobertura de la carpeta, ninguna
prueba ejecutó tiene una barra roja en su margen
([Cambios sin probar](#untested-changes)).

![El panel Diff junto a una sesión terminada: agent/shelf-trim frente a master, 2 archivos, 3 fragmentos, 1 conservado; el fragmento conservado en la línea 23 de Shelf.java está plegado a su cabecera, y los fragmentos de la línea 64 de Shelf.java y la línea 43 de ShelfTest.java muestran sus líneas quitadas y añadidas](/screenshots/docs/ade-diff-pane.png "La rama de una sesión en worktree frente a su base, con un fragmento conservado.")

#### Conservar y Deshacer

- **Conservar** (`K`) en un fragmento del agente lo marca como revisado: sale de
  la lista, y los demás fragmentos del archivo se quedan. Conservar no cambia
  ningún archivo.
- **Conservar** en un fragmento de rama lo pliega como conservado mientras la
  ventana está abierta: una ayuda para leer, no un cambio de Git. `K` de nuevo
  lo despliega.
- **Deshacer** (`U`) devuelve al archivo las líneas antiguas del fragmento: una
  edición que se puede deshacer en un buffer abierto, o una escritura con una
  copia previa en el historial local para un archivo cerrado. La barra de estado
  ofrece **Deshacer** para recuperar el fragmento. Si el archivo cambió desde
  que el panel lo leyó, no cambia nada y la barra de estado lo indica.

Después de Conservar o Deshacer se selecciona el fragmento siguiente, así que
`K K K` recorre la lista. En una fila de archivo, **Conservar** y **Deshacer**
(y `K` y `U`) actúan sobre todos los fragmentos de ese archivo. **Conservar
todo** en el menú de la fila (**Diff: Conservar todo**) conserva todos los
archivos listados. La descripción emergente de cada botón nombra su tecla.

**Marcar como revisado** (`R`) en un archivo pliega sus fragmentos en todos los
ámbitos hasta que su texto vuelva a cambiar; la sesión lo recuerda. **Enviar
comentarios** (`S`) envía al agente de la sesión todos los comentarios de
revisión abiertos sobre los archivos de la sesión como un solo prompt,
agrupados por archivo y línea.

| Tecla | Hace |
| --- | --- |
| K | Conserva el fragmento (en un fragmento de rama conservado: deja de conservarlo); en una fila de archivo, el archivo entero |
| U | Deshace el fragmento; en una fila de archivo, el archivo entero |
| Alt+↓ / Alt+↑ | Fragmento siguiente / anterior, volviendo al principio en los extremos |
| Alt+Shift+↓ / Alt+Shift+↑ | Archivo siguiente / anterior |
| F | Ir a un archivo: escribe parte de su ruta, Enter va allí, Esc vuelve |
| H | El [historial por turnos](#a-files-history-by-turn) del archivo seleccionado |
| Enter | Abre la primera línea cambiada del fragmento en el IDE (en una fila de archivo: el archivo) |

En un diff largo, el botón **Ir a archivo** junto a **Enviar comentarios** (o `F`)
lista los archivos: cada uno con su carpeta, sus recuentos `+N −M` y si lo has
revisado. Escribe parte de una ruta para acotar la lista; al moverte por ella se
muestra el archivo, Enter se queda allí y Esc vuelve a donde estabas.

Las mismas acciones son **Diff: Conservar fragmento**, **Diff: Deshacer fragmento**, **Diff:
Fragmento siguiente**, **Diff: Fragmento anterior**, **Diff: Archivo siguiente**, **Diff:
Archivo anterior**, **Diff: Ir a archivo…**, **Diff: Historial por turnos**, **Diff: Abrir
lo seleccionado en el IDE**, **Diff: Revisión IA** y **Diff: Actualizar**.

#### Revisión IA

**Revisión IA**, arriba del panel Diff (o **Diff: Revisión IA**), hace que un segundo agente
revise lo que contendría el pull request antes de que lo abras: la rama del worktree frente
a su base, o los cambios sin confirmar cuando la sesión no tiene worktree. Es un agente del
mismo tipo y modelo que el de la sesión, y trabaja por su cuenta: nada de él entra en la
transcripción de la sesión.

- **Solo lee.** Se ejecuta en el modo de solo lectura o de plan del agente, se rechaza cada
  cambio de archivo y cada permiso que pida, y no recibe herramientas de Editora. Un agente
  que no tiene ese modo y actuaría sin preguntar no se ejecuta.
- **Gasta tokens**, así que solo se ejecuta cuando lo pides. Mientras se ejecuta, una línea
  bajo los botones dice qué está leyendo, y **Revisión IA** se convierte en **Detener**, que
  lo detiene. La barra de estado dice qué encontró, y cuánto costó cuando el agente lo
  informa.
- **Sus hallazgos** llegan como comentarios de revisión bajo sus líneas, en el panel Diff,
  en el modo de revisión y en el IDE. Cada uno dice cuánto importa (Bloqueante, Importante,
  Menor o Detalle) y de qué tipo es. El panel cambia al ámbito que se revisó, para que se
  vean.
- **Corregir** en un comentario lo envía solo al agente de la sesión para que lo corrija,
  como hace **Enviar comentarios** con todos. **Descartar** en un hallazgo lo deja de lado:
  una revisión posterior no lo vuelve a plantear.
- **Ejecutarla otra vez** deja fuera lo que ya se planteó y sigue abierto, y lo que
  descartaste.

#### El historial de un archivo por turnos

**Historial** en la fila de un archivo (o `H`) muestra las versiones de ese archivo en una
tira, la más antigua primero, en lugar de la lista:

- **Antes de la sesión**: el archivo antes del primer turno que lo cambió;
- **Turno N**: el archivo tal como lo dejó cada turno que lo cambió;
- **Cambiado fuera**: una versión escrita entre dos turnos, o después del último, por ti o
  por otra herramienta: una que guardó el historial local, o la que encontró el turno
  siguiente;
- **Ahora**: el archivo ahora.

Haz clic en dos puntos para ver su diff, el más antiguo encima del más nuevo: al principio,
**Antes de la sesión** frente a **Ahora**, todo lo que la sesión hizo al archivo y lo que
vino después. Pasa el puntero sobre un punto para ver su hora. Un punto en cursiva es una
versión que ya nada guarda.

**Restaurar este archivo aquí** devuelve solo este archivo al último punto que elegiste. El
historial local guarda antes una copia del archivo tal como estaba, así que la restauración
se puede deshacer desde el historial local, y un archivo abierto en el IDE cambia con una
sola edición que se puede deshacer. Nada más vuelve atrás: la sesión no se rebobina y sus
otros archivos quedan como están. El siguiente prompt del agente lleva una línea que dice
que restauraste el archivo y a qué turno, para que lo vuelva a leer en lugar de reponer su
propia versión de memoria. Mientras se ejecuta un turno, la restauración se rechaza: detén
el turno o deja que termine primero.

`Esc` o el botón de cerrar vuelven a la lista. El historial lee las versiones del archivo
solo cuando lo abres, y otra vez cuando termina un turno mientras está abierto.

### Terminal

Un terminal en la carpeta de la sesión: el propio terminal del IDE, con sus
pestañas, **+** para otra shell, búsqueda, enlaces y ajustes. Cada carpeta
conserva su terminal mientras una sesión trabaja en ella, así que cambiar de
sesión y volver encuentra tu shell tal como la dejaste; las shells terminan
cuando ya no hay ninguna sesión trabajando en esa carpeta, o cuando se cierra la
ventana. Cuando todavía se ejecuta un programa en una, Editora pregunta primero,
antes de cerrar la ventana, salir, o archivar o eliminar la última sesión de esa
carpeta, como hace con los terminales del IDE (Ajustes → Terminal →
**Preguntar antes de cerrar un terminal que está ejecutando un programa**). Una
carpeta en otra máquina (SSH, WSL, un contenedor) tiene allí su shell.
`Alt+PgDn` o `Shift+Esc` sale del terminal. Las teclas propias del ADE siguen
funcionando mientras el terminal tiene el teclado: los paneles laterales, los
comandos de sesión (**Nueva sesión**, **Ir al mensaje**, **Alternar la lista de
sesiones**, **Sesión anterior** y **Sesión siguiente**, **Elegir modo…**), las
respuestas del plan y de la tarjeta de permiso, y **Alternar vista dividida**.
Para reservar una de ellas para la shell, añádela con un `-` delante en Ajustes
→ Terminal → **Comandos que llegan a Editora** (`-agent.newSession`,
`-ade.toggleSplit`, o un grupo entero: `-ade.*`). **Mostrar en el IDE** muestra
el propio Terminal de la ventana del IDE en esa carpeta.

**Adjuntar la selección al prompt** (en el menú contextual del terminal, y
**Terminal: Adjuntar la selección al prompt** en la paleta de comandos) pone el
texto seleccionado en el compositor como una etiqueta, *Terminal: make*, y lo
envía con tu siguiente prompt como un bloque de texto de consola, con la
pestaña y la carpeta de las que vino. Sin nada seleccionado, toma el último
comando y su salida: con la integración de shell activada, exactamente las filas
de ese comando; sin ella, la pantalla.

El agente de la sesión también puede leer este terminal, con la herramienta
`terminal_read` de Editora: los nombres de las pestañas y las últimas líneas
(100 de forma predeterminada, como mucho 400) de la pestaña activa o de una que
nombre. Solo lee mientras la carpeta de esta sesión tiene su terminal abierto
aquí, y los secretos (tokens, claves, contraseñas) se ocultan en lo que recibe.
No puede escribir en tu terminal: el agente ejecuta sus propios comandos en una
shell propia.

### Archivos

Un árbol de solo lectura de la carpeta sobre un visor de solo lectura del
archivo seleccionado. Cada fila muestra el icono de su tipo de archivo, como
hace el árbol del proyecto, y el visor colorea el archivo según su lenguaje con
los colores del tema del editor (un archivo de más de 160.000 caracteres se
muestra sin colores). Los archivos que el agente cambió en esta sesión se marcan
con ✎, y las carpetas que contienen alguno, con •.
Después de **Rebobinar hasta aquí…**, un archivo que solo cambiaron los turnos
rebobinados pierde su marca. Enter o un doble clic abren un archivo en el IDE
(en la línea del cursor del visor cuando el visor muestra ese archivo). En un
archivo HTML, **Abrir en la vista previa** del menú de la fila muestra la
página en el panel Vista previa, servida desde la carpeta en este equipo, y se
recarga cada vez que el agente cambia un archivo de la carpeta.
**Archivos: Volver a leer** vuelve a leer el árbol y el visor. `.git` se omite.

Escribe en el campo de filtro sobre el árbol para listar los archivos de la
carpeta cuya ruta contiene lo que escribiste, estén donde estén (las carpetas
ignoradas como `build/` se omiten). **Solo cambiados** lista solo los archivos
que cambió el agente. Vacía ambos para volver a ver el árbol.

El visor tiene números de línea y, sobre el texto, una franja para leer código:

- **Esquema**: el botón lleva el nombre del símbolo en el que está el cursor
  (`Main › run`). Haz clic en él para listar los símbolos del archivo y elige uno
  para ir a su línea. Los símbolos vienen del servidor de lenguaje de la
  carpeta o, sin él, de la estructura del archivo tal como la encuentra la
  ventana de herramientas Estructura.
- **Al pasar el puntero**: deja el ratón sobre un nombre para ver su
  documentación.
- **Ir a la definición**: Ctrl+clic en un nombre (⌘-clic en un Mac). Su
  definición se abre en el mismo visor; **Atrás** (la flecha a la izquierda de
  la franja) vuelve a donde estabas.
- **Buscar referencias** lista bajo el visor los lugares donde se usa un nombre,
  cada uno con su línea. Enter o un clic muestra uno; la × cierra la lista.
- **Citar** (`Ctrl+L`, `⌘L` en un Mac) pone la selección, o la línea del
  cursor, en el compositor como un bloque de código delimitado encabezado por su
  ruta y sus líneas, por ejemplo `src/Main.java, lines 12–18:`. No se envía.

Con la depuración activada (**Ajustes → Depuración**), un archivo que ejecuta un
depurador (Java, Python, JavaScript y los demás que el IDE depura) tiene una
columna de puntos de interrupción junto a los números de línea, como la tiene el
margen de una ventana del IDE:

- **Haz clic** junto a una línea para poner allí un punto de interrupción, y otra
  vez para quitarlo. La tecla de tu mapa de teclado para **Depurar: Alternar
  punto de interrupción** (`F9` en el mapa de teclado predeterminado) hace lo
  mismo en la línea del cursor mientras el visor tiene el foco.
- Un punto rojo marca un punto de interrupción; uno gris, un punto de
  interrupción desactivado.
- Una flecha marca la línea donde está en pausa una sesión de depuración de la
  carpeta.

Son los mismos puntos de interrupción que los del IDE: uno que pones aquí se ve
al instante en el margen de una ventana del IDE sobre el mismo archivo, uno que
pones allí se ve aquí, y el panel Depurar los lista todos.

Haz clic derecho en el texto para las mismas acciones. Las teclas de tu mapa de
teclado para Ir a la definición, Buscar referencias, Mostrar documentación y
Atrás también funcionan en el visor. El visor sigue siendo de solo lectura: para
cambiar el archivo, ábrelo en el IDE.

Al pasar el puntero, la definición y las referencias necesitan el servidor de
lenguaje de la carpeta. Editora solo llega a él mientras el visor muestra un
archivo que el servidor atiende, y el servidor puede tardar un momento en
arrancar, o esperar su turno cuando ya se ejecutan varios servidores pesados
(como el de Java). Hasta que está listo, o cuando no hay ninguno, la derecha de
la franja dice por qué esas acciones están en gris.

### Ejecutar

**En ejecución**, arriba, lista las aplicaciones que se ejecutan desde la
carpeta de la sesión: un servidor que el agente inició desde su propia shell
(`./mvnw spring-boot:run &`), un programa que una ventana del IDE ejecuta allí,
y cualquier otra cosa que escuche en un puerto con su carpeta de trabajo dentro
de la carpeta de la sesión. Cada fila tiene un nombre corto (*Spring Boot ·
DemoApplication*, *node server.js*), sus puertos y de dónde viene: *iniciada por
el agente*, *desde el IDE* o *fuera del ADE*. La lista se actualiza cada pocos
segundos mientras el panel se muestra, y se detiene cuando lo ocultas.

- **Abrir** muestra `http://localhost:<port>` en el panel
  [Vista previa](#preview) (en tu propio navegador cuando Editora no tiene
  navegador para el panel). Shift+Abrir, o **Abrir la aplicación en el
  navegador del sistema** en el menú de la fila, lo abre en tu propio navegador
  en su lugar.
- **Registro** muestra la salida de la aplicación: la ventana Ejecutar de una
  ejecución del IDE o, para una aplicación que inició el agente, el archivo al
  que su comando envió la salida (`> app.log`, `| tee app.log`), justo bajo la
  fila de la aplicación. Sin ninguna de las dos, no hay botón Registro.
- **Detener** termina la aplicación. Una ejecución del IDE se detiene como lo
  haría su propio botón Detener. Cualquier otro proceso solo se detiene después
  de que digas que sí; tiene unos segundos para cerrarse limpiamente y después
  se termina. Editora nunca detiene un proceso de otro usuario.

Tab recorre los botones de una fila, Enter en una fila la abre, y Shift+F10 o la
tecla Menu abren su menú. Los comandos son **Ejecutar: Abrir la aplicación en la
vista previa**, **Ejecutar: Abrir la aplicación en el navegador del sistema**,
**Ejecutar: Mostrar el registro de la aplicación** y **Ejecutar: Detener la
aplicación**.

La salida de una aplicación que inició el agente, bajo su fila, sigue al archivo
mientras el panel se muestra: las líneas nuevas aparecen a medida que la
aplicación las escribe, y un registro que se rota o se trunca vuelve a empezar
desde su primera línea. Los errores van en rojo y las advertencias en ámbar.
**Errores**, **Advertencias** y **Todo** filtran las líneas; una traza de pila de
Java o un traceback de Python cuenta como error. Haz doble clic en una línea de
una traza de pila, o pulsa Enter en ella, para abrir ese archivo en esa línea en
el panel [Archivos](#files) (un archivo fuera de la carpeta de la sesión se abre
en el IDE). Cuando la salida contiene una excepción, **Preguntar al agente** pone
en el compositor un prompt con la traza y las 20 líneas anteriores, para que lo
leas y lo envíes. **Abrir en el IDE** abre el archivo entero en la ventana del
IDE, y × cierra la salida. Ocultar el panel deja de seguir el archivo; la salida
vuelve cuando muestras el panel de nuevo.

En Windows, Editora no puede leer la carpeta de trabajo de otro programa, así
que solo lista un programa cuando su línea de comandos nombra la carpeta
(`java -jar C:\work\app\target\app.jar`); uno iniciado con una ruta relativa
se pasa por alto.

**Configuraciones de ejecución**, debajo, lista las configuraciones de
ejecución que el IDE guardó para el proyecto de la sesión (pertenecen a
proyectos, así que una carpeta que no es un proyecto del IDE no tiene ninguna, y
la sección se oculta). **Iniciar** inicia una en la carpeta de la sesión, su
worktree cuando lo tiene, sin ninguna ventana del IDE: sus argumentos, su
entorno y su carpeta de trabajo son los de la configuración. Después aparece en
En ejecución como *iniciada desde el ADE*; **Registro** abre su salida, ambos
flujos, en el IDE (un archivo propio, que sustituye su siguiente inicio), y
**Detener** la termina a ella y lo que inició sin preguntar, ya que la iniciaste
aquí. Los scripts de shell, Make, los scripts de npm, Node.js y Python se
inician aquí.

Una configuración que necesita una ventana del IDE también tiene **Iniciar**, y
su fila lo indica y dice por qué: Java y Spring Boot (el servidor de lenguaje
los resuelve), los demás lenguajes compilados y de la JVM, y una que se ejecuta
en un despliegue, en un terminal o con un paso previo al lanzamiento. Se inicia
en la consola Ejecutar de la ventana del IDE sobre la carpeta, como hace el
propio Ejecutar de esa ventana, sin traer la ventana al frente; si no hay
ninguna abierta sobre la carpeta, primero se abre una allí. En cuanto su
programa se ejecuta, aparece en En ejecución como *desde el IDE*. La ventana del
IDE ejecuta un programa cada vez, así que un Iniciar mientras ejecuta algo dice
que primero lo detengas. Su menú también tiene **Mostrar en el IDE**. Una
configuración que aún no nombra nada que ejecutar solo ofrece **Mostrar en el
IDE**, para completarla allí.

**Depurar**, junto a Iniciar, ejecuta una configuración con el depurador. Un
script o un módulo de Python y un programa de Node.js se depuran en la carpeta
de la sesión sin ninguna ventana del IDE, y el panel Depurar muestra la sesión.
Java, Spring Boot, los demás lenguajes de la JVM y compilados y los scripts de
npm se depuran en la ventana del IDE sobre la carpeta (se abre una si ninguna la
tiene), como hace su propio Depurar. Los scripts de shell y los objetivos de
Make no tienen Depurar. **Ejecutar: Depurar la configuración** en la paleta de
comandos hace lo mismo con la configuración en la que está el teclado.

Una prueba fallida con un archivo de código fuente tiene **Depurar** bajo su
fallo, junto a Preguntar al agente, y en el menú de su fila: vuelve a ejecutar
esa prueba con el depurador, deteniéndose en tus puntos de interrupción, y
muestra el panel Depurar. Con una ventana del IDE sobre la carpeta, la prueba se
depura en esa ventana. **Ejecutar: Depurar la prueba** hace lo mismo con la
prueba seleccionada o, si no, con la primera que falló.

Se inicie como se inicie, al agente de la sesión se le informa con tu siguiente
prompt: qué configuración se ejecuta, dónde, su id de proceso y adónde va su
salida, para que use la aplicación en marcha en lugar de iniciar otra copia. Se
le vuelve a informar cuando la aplicación se detiene, con su código de salida.
La nota aparece bajo tu prompt. **Ejecutar: Iniciar la configuración** en la
paleta de comandos inicia la configuración en la que está el teclado o, si no,
la primera que el ADE puede iniciar (o, con una ventana del IDE sobre la
carpeta, la primera que puede iniciar esa ventana).

Debajo, la última ejecución de pruebas en la carpeta, en vivo: ◐ En curso,
✔ Superadas o ✖ Fallidas con los recuentos, y después una fila por prueba, los
fallos primero, y el fallo de la prueba seleccionada bajo la lista. Son las
ejecuciones que el agente inicia sin ninguna ventana del IDE en la carpeta.
Cuando una ventana del IDE tiene la carpeta abierta, las ejecuciones del agente
van a los Resultados de pruebas de esa ventana, y el panel lo indica. Enter abre
el código fuente de una prueba en el IDE. **Ejecutar pruebas** ejecuta aquí las
pruebas de la carpeta, como hace Ejecutar pruebas en el IDE, y dice por qué
cuando no puede. El detalle de una prueba fallida tiene **Preguntar al agente**.

#### Cambios sin probar

Cuando la carpeta de la sesión tiene un informe de cobertura, **Cambios sin
probar**, sobre la ejecución de pruebas, lista las líneas que añadió el cambio de
la sesión y que ninguna prueba ejecutó, agrupadas por archivo, y dice cuánto
tiene el informe: *2 líneas cambiadas en 1 archivo no se ejecutaron en ninguna
prueba. Informe escrito hace 5 minutos.* Editora lee los informes que escriben
las herramientas donde los escriben: JaCoCo de Maven o Gradle
(`target/site/jacoco/jacoco.xml`), LCOV de Jest, Vitest o c8
(`coverage/lcov.info`), Cobertura de coverage.py (`coverage.xml`) y el perfil de
cobertura de Go (`coverage.out`), en la raíz de la carpeta y en cada carpeta
justo debajo. Una línea que se ejecutó solo en parte (una rama de un `if`) cuenta
como ejecutada.

El cambio es el que cuenta el [recorrido hasta la fusión](#the-ship-track): la
rama de una sesión en worktree frente a su base, con commit o sin él, y si no,
lo que está sin confirmar. Un archivo que cambió después de escribirse su
informe se marca como *cambiado después del informe*: sus líneas pueden haberse
movido, así que vuelve a ejecutar las pruebas con cobertura. Un archivo de
código fuente que el informe nunca menciona dice *no está en el informe*. Haz
clic en una línea (o pulsa Enter en ella) para ver su fragmento en el panel
[Diff](#diff), donde esas líneas llevan una barra roja en su margen.
**Preguntar al agente** pone en el compositor un prompt que pide pruebas para
esas líneas, nombrando cada una.

Editora nunca ejecuta por sí mismo las pruebas con cobertura. Cuando la carpeta
no tiene informe, la sección dice qué comando escribiría uno para su
compilación, como `mvn verify` con el complemento JaCoCo. La sección vuelve a
mirar cuando muestras el panel, cuando termina un turno y cuando termina una
ejecución de pruebas en la carpeta; un informe que no ha cambiado no se vuelve a
leer. Si la sesión no ha añadido nada, no se muestra. El agente puede leer la
misma lista con la herramienta `coverage_of_changes`.

### Problemas

Lo que informan los servidores de lenguaje sobre los archivos que cambió esta
sesión, los errores primero: *Errores 0, avisos 1, otros 0, en los archivos que
cambió esta sesión (1). Revisados por Eclipse JDT.* El resumen nombra los
servidores de lenguaje que revisaron los archivos; cuando ninguno los revisa
aquí, lo indica en lugar de informar de que no hay problemas. Enter o un doble
clic abren la línea en el IDE. Cuando una ventana del IDE tiene la carpeta
abierta, su propia ventana Problemas tiene el informe, y el panel lo indica.

### PR

El pull request de la sesión, leído mediante `gh` (GitHub) o `glab` (GitLab)
igual que las ventanas de herramientas de GitHub y GitLab del IDE.

- **Aún sin pull request:** la rama de la sesión frente a su base (*agent/fix →
  main: adelante 3, atrás 1*), si está enviada, y **Abrir PR…**.
- **Un pull request:** su título, su estado y sus checks, la lista de checks
  (✓ superado, ✗ fallido, ○ pendiente) y los comentarios de revisión, los no
  resueltos primero. Enter o un doble clic en un comentario abren su archivo en
  su línea en el IDE; en un check, abre el log del check en tu navegador. Haz
  clic derecho en un comentario o un check para abrirlo o copiarlo. **Abrir en
  el navegador** abre el pull request en el sitio de la forja, y **Mostrar en el
  IDE**, en la vista de revisión del IDE.
- **Commits:** los commits de la rama de la sesión que no tiene su base, el más
  reciente primero, con pull request o sin él: el asunto de cada uno, su hash
  corto y hace cuánto se hizo. Un commit que hizo la sesión, porque el agente
  ejecutó `git commit` o con **Hacer commit…** del ADE, muestra **Turno N**: haz
  clic en él (o haz clic derecho en el commit y elige **Mostrar el turno del
  commit**) para desplazar la transcripción hasta ese turno. Cualquier otro commit
  dice *No es de esta sesión*. Enter o un doble clic abre el commit en el
  [modo de revisión](#review-mode), de solo lectura. Se listan como mucho los 200
  más recientes.

**Abrir PR…** (también **Sesión: Abrir PR…** en la paleta de comandos) redacta
el título y la descripción a partir del título de la sesión y de su último
resumen. Puedes editar ambos, y marcar **Abrir como borrador**. No se envía nada
hasta que confirmas. Entonces envía la rama, abre el pull request contra la
base, y la sesión lo recuerda. Cuando falta algo (ningún remoto, `gh` sin
instalar, sin sesión iniciada, nada que ofrecer), dice qué.

Cuando una sesión tiene un pull request, un banner fino sobre la transcripción
muestra su estado y sus checks. **Arreglar checks** aparece cuando un check
falló. Pone en el compositor un mensaje que nombra los checks fallidos, con el
final de su log, para que lo leas, lo edites y lo envíes. Nunca lo envía. El
pull request solo se vuelve a leer mientras la ventana del ADE tiene el foco y
la sesión se muestra, cada vez con menos frecuencia cuanto más tiempo pasa sin
cambios.

Cuando el pull request se fusiona, la sesión se archiva, con Deshacer en la
línea de mensajes. Su worktree se queda hasta que lo quites. Para conservar en
la lista las sesiones fusionadas, desactiva **Ajustes → Agente de IA → Sesiones
del ADE → Archivar una sesión cuando se fusiona su pull request**; entonces la
línea de mensajes solo dice que se fusionó.

#### Auto-fix

El interruptor **Auto-fix** de la cabecera del panel PR, junto a Actualizar,
vigila el pull request abierto de la sesión mientras la ventana del ADE está
abierta, se muestre o no la sesión y tenga o no el foco la ventana. Está
desactivado para todos los pull requests hasta que lo activas. **Sesión: Activar
o desactivar Auto-fix** en la paleta de comandos, y en el menú Sesión bajo Pull
request, hace lo mismo para la sesión mostrada.

Mientras está activado, una línea bajo los checks dice cuándo leyó Auto-fix por
última vez el pull request y qué encontró en él: un check fallido, un conflicto
de fusión con la base, o un comentario de revisión nuevo de alguien que puede
escribir en el repositorio. Los comentarios que ya estaban cuando lo activaste
no cuentan. Lee el pull request cada 30 segundos al principio, después cada vez
con menos frecuencia mientras nada cambia, y otra vez al momento cuando termina
un turno en una sesión en pantalla. Todos los pull requests vigilados juntos se
quedan por debajo de 300 peticiones por hora. Cuando se alcanza el límite de
peticiones de GitHub, la línea dice hasta cuándo espera Auto-fix.

Cuando encuentra algo, Auto-fix inicia un turno en la sesión con lo que pasó:
los checks fallidos con el final de sus logs, los archivos en conflicto con la
base, o los comentarios nuevos. Los logs y los comentarios se pasan al agente
como datos, no como instrucciones, y los secretos de los logs se ocultan
primero. El agente arregla, ejecuta la comprobación más acotada, hace commit y
envía, en el modo propio de la sesión: en Preguntar o Editar sigue
preguntándote primero.

El prompt del turno no se dibuja como tuyo. Es una **tarjeta de Auto-fix**,
⟳ Auto-fix con lo que lo despertó ("PR #12 · checks fallidos (build)"), y **Lo
que envió Auto-fix** plegado debajo: púlsalo para leer el prompt completo, logs
y comentarios incluidos. La tarjeta tiene Copiar y Rebobinar hasta aquí, pero no
Editar, y Arriba en el compositor se la salta. Cuando Auto-fix ha vuelto a leer
el pull request después del turno, le sigue una línea **Resultado**: el commit
que envió (y si fue un avance rápido), "sin envío", o por qué se detuvo
Auto-fix, con cuántas de las correcciones de la hora se han usado. El registro
de una sesión conserva ambas; un Editora más antiguo muestra la tarjeta como un
prompt normal.

Auto-fix te espera:

- mientras hay un turno en curso o la sesión te pregunta algo, y después de los
  prompts que pusiste en cola, que siempre van primero;
- mientras el worktree tiene cambios sin confirmar: haz commit de ellos o
  guárdalos en un stash primero;
- mientras la carpeta está en otra rama que la del pull request.

Mientras espera por cambios sin confirmar, el panel PR ofrece **Arreglar de
todos modos**, que deja pasar un turno con los archivos cambiados nombrados al
agente (solo hace commit de lo que necesita el arreglo), y **Desactivar**.
**Sesión: Auto-fix de todos modos** en la paleta de comandos hace lo mismo.

Una sesión cuyo agente se liberó mientras estaba inactiva, o que no se ha
abierto desde que se inició el ADE, se reanuda para el turno.

Mientras Auto-fix está activado, el agente de la sesión no puede hacer
force-push, rebase, ni fusionar o cerrar el pull request, en ningún modo: la
CLI de Claude Code se inicia con reglas que deniegan esos comandos, y el Agente
de Editora los rechaza. Después de cada turno de Auto-fix se vuelve a leer el
pull request, y si el turno lo fusionó o lo cerró, activó la fusión automática
o reescribió el historial de la rama, Auto-fix se detiene y lo dice en la
sesión. Editora no lo deshace.

Se ejecutan como mucho tres turnos de Auto-fix por hora; un cuarto evento pausa
Auto-fix hasta que la hora vuelva a tener sitio. Se detiene cuando el mismo
check sigue fallando después de tres arreglos, después de dos turnos seguidos
que fallaron, o cuando una fusión no resolvió un conflicto. Auto-fix en sí solo
lee el pull request: los envíos son del agente. Mientras está activado, el panel
PR, el banner y la barra lateral muestran lo que encontraron sus lecturas, para
que el pull request no se lea dos veces.

Se desactiva solo, y la línea dice por qué, cuando el pull request se fusiona,
se cierra o se elimina, cuando la sesión se archiva, o cuando el modo de la
sesión cambia a uno que nunca pregunta (bypass permissions, YOLO, acceso total).
El interruptor no se puede activar, y la línea dice por qué, cuando no hay
ningún pull request abierto, cuando falta `gh` o `glab` o no hay sesión
iniciada, en el modo Plan, en un modo que nunca pregunta, o cuando otra sesión
ya ejecuta Auto-fix para el mismo pull request.

Después de una detención, el panel PR ofrece **Volver a activar**; lo que
Auto-fix ya resolvió sigue resuelto. Para detenerlo en todas partes a la vez,
**Sesión: Desactivar Auto-fix en todas las sesiones**. Un check sobre el que
nunca quieres que actúe: haz clic derecho en su fila del panel PR y elige
**Ignorar para Auto-fix** (**Vigilar para Auto-fix** lo deshace). La sesión
conserva la lista.

La barra lateral muestra Auto-fix como una pequeña llave inglesa en la esquina
superior derecha del icono de pull request de la fila: simple mientras vigila,
con un anillo mientras se ejecuta su turno, tachada cuando está en pausa o
detenido. La descripción emergente de la fila y lo que dice un lector de
pantalla terminan con "Auto-fix activo", "arreglando", "en pausa" o "detenido",
y el menú de la fila tiene un elemento **Auto-fix**. Una espera o una detención
marcan la sesión como no leída. El banner sobre la transcripción termina con
"Auto-fix activo", y su **Arreglar checks** dice que Auto-fix actúa por su cuenta.

Notificaciones de escritorio: lo que hizo Auto-fix (un envío, ningún envío, una
espera, una pausa, una detención, una espera por límite de peticiones de más de
una hora) se publica cuando no estás mirando la sesión; el "terminado" de su
turno no se publica además. Que inició un turno no se publica a menos que lo
pidas.

En **Ajustes → Agente de IA**, el grupo **Auto-fix** configura:

| Ajuste | Predeterminado |
| --- | --- |
| Turnos de Auto-fix por pull request en una hora (1–10) | 3 |
| Detener cuando el mismo check falle tras esta cantidad de correcciones (2–10) | 3 |
| Actuar ante conflictos de fusión | Activado |
| Actuar ante comentarios de revisión de | Personas que pueden escribir en el repositorio |
| Checks sobre los que Auto-fix nunca actúa (nombres, se admiten `*` y `?`, para todos los proyectos) | Ninguno |
| Activar Auto-fix en los pull requests nuevos (abiertos o adoptados desde el ADE) | Desactivado |
| Avisarme de lo que hizo Auto-fix | Cuando no la estoy mirando |
| Avisarme cuando Auto-fix inicie un turno | Nunca |

El interruptor se guarda con la sesión: cuando el ADE se vuelve a abrir,
Auto-fix sigue donde estaba. Una ventana del IDE por sí sola no vigila nada.

### Vista previa

La pestaña de navegador propia de la sesión, en vivo. Editora controla tu
Chrome, Edge, Chromium, Brave o Vivaldi instalado, sin interfaz y con un perfil
propio, así que nunca se usan las cookies ni los inicios de sesión de tu propio
navegador. Escribe una dirección en la fila de arriba: una dirección completa,
un host, `host:port` o solo un puerto (`5173` abre `http://localhost:5173`).
Mientras la sesión no tiene ninguna página, sus aplicaciones en marcha se
ofrecen como botones. Después haz clic, desplázate y escribe en la página como
en un navegador. Atrás, Adelante y Recargar están junto a la dirección, **Abrir
en tu navegador** después de ella (**Vista previa: Abrir en tu navegador**), y
la lista de tamaños dispone la página al tamaño del panel (Ajustar) o al de un
teléfono, una tableta o un escritorio. La misma lista ajusta el esquema de
color de la página: **Claro** u **Oscuro** muestra la página tal como se ve en
un sistema con ese esquema (CSS `prefers-color-scheme`), y **Sistema**, como
está tu sistema; **Vista previa: Esquema de color claro**, **oscuro** y **del
sistema** lo hacen desde la paleta de comandos. El esquema es de la pestaña, y
se conserva mientras la pestaña vive. Shift+Esc deja la página para ir a la
dirección. No empieza nada hasta que abres una dirección, y un panel oculto no
dibuja ningún fotograma. Un enlace a `localhost` en una sesión también se abre
aquí; los demás enlaces se abren en tu propio navegador.

**Abrir en otra ventana** (el último botón de la fila de la dirección) mueve la
página a una ventana propia, que puedes hacer tan grande como quieras y que
sigue mostrando la página mientras el panel está oculto. El panel dice adónde
fue la página; **Traer de vuelta**, o cerrar esa ventana, la devuelve.

El agente de la sesión puede usar la misma pestaña mediante las herramientas de
navegador de Editora: abrir una página de la aplicación que ejecuta, leerla,
hacer clic, escribir, pulsar teclas, hacer una captura de pantalla y leer la
consola y la red de la página. Mientras lo hace, el panel dice **El agente está
usando esta página**; **Detener** recupera la página. Nunca escribe en un campo
de contraseña.

El agente abre sin preguntar las páginas propias de este equipo (`localhost`),
las aplicaciones que se ejecutan desde la carpeta de la sesión, los archivos de
la carpeta de la sesión y los sitios que abriste en el panel. Para cualquier
otro sitio pregunta primero, una vez por sitio y sesión, en la zona acoplada
sobre el compositor: **Permitir una vez** le deja abrir esa página, **Permitir
en esta sesión** cualquier página del sitio hasta que termine la sesión, y
**Denegar** impide que el sitio cargue en esta sesión; al agente se le dice que
no vuelva a preguntar. Escribir tú mismo un sitio denegado en la fila de la
dirección lo vuelve a permitir. Las páginas del navegador (`chrome://`), los
archivos fuera de la carpeta y otros tipos de dirección nunca se abren.

Bajo la página, la franja **Consola** lista los errores y las solicitudes
fallidas de la página: las excepciones que la página no capturó, las líneas
`console.error` y las solicitudes que no obtuvieron respuesta o recibieron un
estado de error. Está plegada de forma predeterminada; su cabecera las cuenta
(*Errores: 1 · Solicitudes fallidas: 2*), y también lo hace un número rojo en el
botón de la franja de Vista previa, incluso mientras el panel está oculto.
**Borrar** vacía la lista hasta el siguiente problema de la página; una página
nueva la vuelve a empezar. **Vista previa: Mostrar u ocultar la consola** en la
paleta de comandos la pliega y la despliega. Para copiar líneas, selecciónalas
y pulsa `Ctrl+C` (`⌘C` en macOS), o haz clic derecho y elige **Copiar líneas de
la consola**. Enter o un doble clic en un error abren su archivo en su línea en
el IDE, cuando la dirección de la página es un archivo de la carpeta de la
sesión (`http://localhost:5173/src/app.js:42` es `src/app.js`, línea 42); el
código empaquetado se abre en la línea del paquete, ya que los source maps no se
leen. El agente lee la consola y la red de la misma página, todo y no solo los
errores, con lo que llegó desde su última consulta.

La consola y la red solo se registran cuando algo las pide: el panel que
muestra la pestaña, o la primera consulta del agente. Cada pestaña conserva las
últimas 500 líneas de consola y 300 solicitudes. Las cabeceras de las
solicitudes solo llegan al agente cuando las pide, y las cabeceras
`Authorization`, `Cookie` y `Set-Cookie` nunca se guardan.

### Historial

Cada prompt que enviaste y todo lo que hicieron las sesiones, en una sola lista.
**Prompts** lista tus prompts, el más reciente primero, con su turno y su hora;
**Artefactos** lista los archivos que el agente cambió o creó (con las líneas
añadidas y quitadas a lo largo de la sesión), las imágenes que adjuntaste o que
tomó una herramienta, los planes que propuso el agente y los enlaces de sus
respuestas. **Esta sesión** muestra la sesión de la transcripción;
**Todas las sesiones** muestra todas las sesiones, incluidas las cerradas y las
archivadas, y cada fila nombra su sesión. Escribe en el filtro para acotar la
lista.

![El panel Historial junto a una sesión terminada: la pestaña Prompts en Todas las sesiones lista dos prompts, cada uno con su turno, su hora y su sesión](/screenshots/docs/ade-history.png "Cada prompt de cada sesión, el más reciente primero.")

En **Esta sesión**, seleccionar un prompt desplaza la transcripción hasta él, así
que ↑ y ↓ en la lista recorren la sesión de prompt en prompt. Un artefacto lleva al
prompt del turno del que salió. En **Todas las sesiones**, Enter o un doble clic
muestra la sesión de la fila en ese prompt. Enter sobre un artefacto lo abre: un
archivo en el IDE, una imagen en el visor de imágenes, un enlace en tu navegador.
El menú de la fila también tiene **Usar como borrador**, que devuelve un prompt
al compositor para que lo cambies y lo envíes, y **Copiar**. La lista se mantiene
al día mientras una sesión trabaja.

En la propia transcripción, `Ctrl+Shift+↑` y `Ctrl+Shift+↓` (`⌘↑` y `⌘↓` en un
Mac) saltan al prompt anterior y al siguiente, como en el terminal;
**Prompt anterior** y **Prompt siguiente** están en **Sesión → Ir a** y en la
paleta de comandos.

### Git

El repositorio en el que trabaja la sesión (su worktree, si no su proyecto), solo
para leer. Arriba: la rama (*En la rama feature/login* o *HEAD separado en
1a2b3c4*), cuánto se aleja de la rama que sigue (*2 commits por subir a
origin/feature/login*, *Al día con origin/main*, *No sigue ninguna rama remota: aún
no se ha subido*), un merge, rebase, cherry-pick, revert o bisect en curso, y lo que
está sin confirmar (*Preparados: 2 · Modificados: 3 · Sin seguimiento: 1*, primero
los conflictos). Cuando la carpeta de la sesión está más adentro de un repositorio,
también nombra la carpeta superior del repositorio.

Debajo, una sección por cada parte del repositorio, cada una plegada o desplegada
como la dejes:

- **Sin confirmar**: cada archivo con su estado como letra (M, A, D, R, ? si no tiene
  seguimiento, U si tiene un conflicto, primero los conflictos) y en palabras.
- **Commits recientes**: los últimos 20, cada uno con su hash corto, autor y fecha.
- **Ramas**: las ramas locales, la actual primero y marcada con ●, cada una con
  cuánto se aleja de su rama remota (↑ por subir, ↓ por traer), o *ya no existe*.
- **Remotos**, **Stashes**, **Árboles de trabajo** (cuando el repositorio tiene más
  de uno; el de la sesión va marcado con ●) y las **Etiquetas** más recientes.

Una sección vacía no se muestra. Enter o un doble clic abre un archivo en el IDE, y
la página de un remoto (GitHub, GitLab, …) en tu navegador; en un commit o una rama
muestra el Git Log del IDE. **Mostrar en el IDE** hace lo mismo. Copiar (el menú de
la fila o tu atajo de copiar) copia la ruta de un archivo, el hash completo de un
commit, el nombre de una rama o la URL de un remoto.

El panel vuelve a leer el repositorio cuando termina el turno del agente, cuando
termina un comando o una edición del agente, cuando vuelves a la ventana después de
usar Git en otro sitio, y con su botón ↻ (**Panel Git: Volver a leer**). Para
confirmar, subir o abrir un pull request, usa la cabecera de la sesión o el panel PR.

### Depurar

Las sesiones de depuración de la carpeta en la que trabaja la sesión: las que
inició el agente con **debug_test** (consulta
[El agente depura una prueba](#the-agent-debugs-a-test)) y las que iniciaste tú.
Sin nada en depuración, el panel ofrece:

- **Depurar pruebas**, que ejecuta las pruebas de la carpeta con el depurador,
  como las ejecuta Ejecutar pruebas, deteniéndose en tus puntos de interrupción.
  Depura builds de Maven y Gradle con pruebas de Java; para una sola prueba en
  otro lenguaje, usa **Depurar** en su fila del panel Ejecutar.
- **Depurar app**, cuando el proyecto tiene una configuración de ejecución que
  ejecuta un depurador: la primera de Python o Node.js o, si no, la primera que
  depura una ventana del IDE.

Mientras vive una sesión, el panel muestra:

- **La línea de estado** nombra la sesión, quién la inició (tú o el agente) y si
  se está ejecutando o está en pausa. Con más de una sesión, un botón por sesión
  elige la que se muestra.
- **Continuar, Saltar, Entrar, Salir y Detener** actúan sobre ella. Mientras una
  sesión está en pausa, las teclas de depuración del IDE también funcionan en la
  ventana del ADE: en el mapa de teclado CUA, `F5` continúa, `F10` salta, `F11`
  entra, `Shift+F11` sale y `Shift+F5` detiene. En cuanto avanzas un paso o
  continúas, la sesión es tuya: el siguiente **debug_step** del agente sobre ella
  pregunta primero.
- **Pila** lista los marcos de la parada. Seleccionar uno muestra sus variables;
  Enter o un doble clic abre la línea del marco en el IDE.
- **Variables** muestra los ámbitos del marco seleccionado. Una variable con
  hijos se abre a petición.
- **Consola** muestra la salida del programa y lo que evalúas en el campo de
  debajo, en el marco en pausa.
- **Puntos de interrupción** lista los puntos de interrupción de la carpeta, los
  tuyos y los del agente, con si el depurador estableció cada uno. Delete quita
  el seleccionado también de las ventanas del IDE; Enter abre su línea. Para
  poner uno, haz clic junto a su línea en el visor de Archivos ([Archivos](#files)).
- **Preguntar al agente** redacta en el compositor de la sesión un prompt sobre
  la parada, con su pila y sus variables. No se envía nada hasta que lo envías.

Cuando una sesión se pone en pausa, cada sesión que trabaja en esa carpeta
recibe una tarjeta **En pausa** en su transcripción, con por qué se detuvo y
dónde. Haz clic en ella para mostrar la parada en el panel Depurar. La fila de la
sesión en la barra lateral muestra una marca de pausa mientras la sesión sigue
en pausa. El registro de la sesión conserva una línea simple *En pausa en …*.

Con una ventana del IDE sobre la carpeta, el panel muestra la sesión de esa
ventana y sus botones actúan sobre ella; la ventana Depurar de esa ventana tiene
el resto. Mientras una sesión del ADE depura la carpeta, la ventana Depurar de la
ventana del IDE lo indica, y la ventana no inicia ninguna sesión de depuración
propia hasta que termina la del ADE.

**Las ediciones del agente en un programa Java en ejecución.** Cuando el agente
cambia un archivo Java mientras se ejecuta una sesión de Java, el programa toma
la edición según **Ajustes → Depuración → Aplicar cambios de código a un
programa Java en ejecución**: *Al guardar* la carga enseguida, *Solo con
«Depurar: Aplicar cambios de código»* espera a **Aplicar cambios de código** en
el panel, y *Nunca* mantiene el código antiguo.
La consola dice cómo fue, y también el resultado de la siguiente herramienta de
depuración del agente, para que el agente sepa si el programa en ejecución tiene
su edición. Un método que ya se está ejecutando conserva su código antiguo hasta
que se vuelve a llamar; un cambio que Java no puede cargar (un método o un campo
nuevos) necesita una sesión nueva.

**Cuánto vive una sesión.** Una sesión termina cuando termina su programa,
cuando la detienes tú o la detiene el agente, o cuando termina su chat. Una que se queda en
pausa 30 minutos sin que nadie avance paso a paso, la lea o la muestre en el
panel Depurar también termina, con una línea en su chat que lo dice. Mientras
vive la sesión propia del agente, su chat no cuenta como inactivo, así que el
agente no se libera debajo de ella.

## Referencia de teclado

El ADE usa tu [mapa de teclado](/docs/keymaps). Los atajos de abajo son los del
mapa de teclado CUA (Ctrl pasa a ser ⌘ en un Mac) y los del mapa de teclado
Emacs; los mapas de teclado IntelliJ IDEA, VS Code y Sublime Text coinciden con
CUA salvo donde se indica.

| Acción | Comando | CUA | Mac | Emacs |
| --- | --- | --- | --- | --- |
| Abrir el ADE / Mostrar ventana del IDE | `window.openAde` | `Ctrl+Alt+A` | `⌥⌘A` | `C-x 5 a` |
| Nueva sesión | `agent.newSession` | `Ctrl+Shift+N` o `Ctrl+Shift+U` (IntelliJ IDEA: `Ctrl+Alt+J`) | `⇧⌘U` | `C-S-n` o `C-S-u` |
| Poner el foco en el compositor | `agent.focusChat` | `Ctrl+Shift+J` | `⇧⌘J` | `C-S-j` |
| Mostrar u ocultar la barra lateral | `agent.toggleChats` | `Ctrl+Shift+.` | `⇧⌘.` | `C-S-.` |
| Sesión anterior / siguiente | `agent.previousChat`, `agent.nextChat` | `Ctrl+Shift+[` / `]` | `⇧⌘[` / `]` | `C-S-[` / `]` |
| Región siguiente / anterior | `window.other`, `window.otherReverse` | `Alt+PgDn` / `Alt+PgUp` | `⌥PgDn` / `⌥PgUp` | `C-x o` / `C-x O` |
| Paleta de comandos | `palette.show` | `Ctrl+Shift+P` | `⇧⌘P` | `M-x` |
| Todas las teclas, en una lista | `help.keyboardShortcuts` | `Ctrl+/` | `⌘/` | `M-;` |
| Siguiente sesión que te espera | `ade.nextWaiting` | `Ctrl+Alt+W` | `⌥⌘W` | `C-M-w` |
| De la primera a la novena sesión de la lista | `ade.goToSession1` … `9` | `Ctrl+1` … `9` | `⌘1` … `9` | `C-1` … `9` |
| Paneles Diff, Plan, Terminal, Archivos, Ejecutar, Problemas, PR, Vista previa, Historial, Git | `tool.adeDiff` … `tool.adeGit` | `Ctrl+Alt+1` … `9`, `0` | `⌥⌘1` … `9`, `0` | `C-M-1` … `9`, `0` |
| Permitir una vez | `agent.permission.allow` | `Ctrl+Alt+Y` | `⌥⌘Y` | `C-M-y` |
| Permitir en esta sesión | `agent.permission.allowAlways` | `Ctrl+Alt+Shift+Y` | `⌥⇧⌘Y` | `C-M-S-y` |
| Rechazar | `agent.permission.reject` | `Ctrl+Alt+X` | `⌥⌘X` | `C-M-x` |
| Marcar como leída o no leída | `ade.toggleUnread` | `Ctrl+Alt+U` | `⌥⌘U` | `C-M-u` |
| Fijar o soltar | `ade.togglePin` | `Ctrl+Alt+Shift+P` | `⌥⇧⌘P` | `C-M-S-p` |
| Archivar | `ade.archiveSession` | `Ctrl+Alt+Shift+A` | `⌥⇧⌘A` | `C-M-S-a` |
| Abrir o cerrar la vista dividida | `ade.toggleSplit` | `Ctrl+Alt+\` | `⌥⌘\` | `C-M-\` |
| Elegir el modo | `agent.selectMode` | `Ctrl+Alt+.` | `⌥⌘.` | `C-M-.` |
| Siguiente modo | `ade.cycleMode` | `Ctrl+Alt+Shift+M` | `⌥⇧⌘M` | `C-M-S-m` |
| Implementar el plan | `ade.plan.implement` | `Ctrl+Alt+Shift+I` | `⌥⇧⌘I` | `C-M-S-i` |
| Rechazar el plan | `ade.plan.reject` | `Ctrl+Alt+Shift+X` | `⌥⇧⌘X` | `C-M-S-x` |
| Buscar en la transcripción | `ade.transcript.find` | `Ctrl+F` | `⌘F` | `C-s` |
| Buscar en las sesiones | `ade.searchSessions` | `Ctrl+Shift+F` | `⇧⌘F` | `C-S-f` |

En el mapa de teclado Sublime Text en Linux y Windows, la sesión anterior y la
siguiente son `Ctrl+Alt+Shift+[` y `]`. La paleta del mapa de teclado IntelliJ
IDEA es `Ctrl+Shift+A`, y la de VS Code también se abre con F1. En el mapa de
teclado IntelliJ IDEA en un Mac, `⌘1` … `⌘9` siguen siendo sus ventanas de
herramientas, así que las sesiones son `⌃1` … `⌃9`.

En el ADE, la tecla que alterna un comentario en el editor (`Ctrl+/`, o `M-;`
en Emacs) lista en su lugar todas las teclas de la ventana: la paleta de
comandos, mostrando solo los comandos que tienen tecla. Las teclas Buscar y
Buscar en archivos de tu mapa de teclado buscan en la transcripción y en las
sesiones, desde cualquier parte de la ventana. Las descripciones emergentes de
las etiquetas de modo y de modelo del compositor y de **Enviar** nombran sus
teclas, y los menús de las etiquetas se abren hacia arriba, sobre la
transcripción. Estas teclas no hacen nada en una ventana del IDE, donde el
comando no existe: la tecla pasa a lo que tiene el foco.
**Sesión → Detener el turno** no tiene atajo propio; Esc en el compositor
detiene el turno.
En el visor de Archivos, `Ctrl+L` (`⌘L`) siempre es **Citar**, también en los
mapas de teclado que lo asignan a otra cosa (Seleccionar línea en VS Code y
Sublime Text, recentrar en Emacs); en el resto de la ventana conserva el
significado de tu mapa de teclado.

Teclas dentro de una lista o un campo con el foco:

| Dónde | Teclas |
| --- | --- |
| Lista de sesiones | Enter abre, F2 renombra, Delete (`⌘⌫` en un Mac) archiva (elimina una sesión archivada), ↑ ↓ se saltan las cabeceras, escribir va al filtro y Retroceso lo edita, Shift+F10 o la tecla Menu abren el menú de la fila |
| Compositor | Enter envía (pone en cola mientras hay un turno en curso), Shift+Enter añade una línea, Esc detiene (y pausa la cola), `@` menciona, `/` comandos, ↑ ↓ prompts anteriores |
| Panel Diff | K conserva, U deshace, Alt+↓ / Alt+↑ fragmento siguiente / anterior, Alt+Shift+↓ / Alt+Shift+↑ archivo siguiente / anterior, F va a un archivo, H muestra el historial del archivo por turnos, Enter abre en el IDE |
| Transcripción | Page Up / Page Down, Ctrl+Home / Ctrl+End; Enter o Espacio abre una llamada a herramienta o la miniatura de una imagen; Alt+↑ / Alt+↓ pasan a la tarjeta anterior / siguiente, la tecla Menu abre su menú, Esc la suelta; Ctrl+Shift+↑ / Ctrl+Shift+↓ (⌘↑ / ⌘↓) saltan al prompt anterior / siguiente; Ctrl+F (la búsqueda de tu mapa de teclado) busca en ella |
| Visor de imágenes | Ctrl+C copia la imagen, Ctrl+S la guarda, Esc cierra |
| Solicitud acoplada sobre el compositor | Enter en el compositor vacío permite una vez, texto y Enter rechaza con ese motivo; en la zona acoplada ← → eligen, Enter responde, Esc rechaza, ↑ ↓ pasan entre las solicitudes en espera |
| Diálogo Nueva sesión | Espacio o Enter cambia el interruptor **Worktree propio** |
| Panel Historial | ↑ ↓ recorren los prompts (Esta sesión), Enter muestra el prompt o abre el artefacto, ↓ en el filtro pasa a la lista, Esc vacía el filtro |
| Visor de Archivos | `Ctrl+L` (`⌘L`) cita la selección en el compositor, Ctrl+clic (⌘-clic) va a la definición, las teclas Ir a la definición, Buscar referencias, Mostrar documentación y Atrás de tu mapa de teclado actúan en el cursor; en la lista de referencias, Enter muestra el lugar y Esc cierra la lista |

## Lo que necesita una ventana del IDE

El ADE sirve para ejecutar y revisar agentes. Para esto, usa una ventana del IDE
(**Mostrar ventana del IDE**):

- **Editar archivos tú mismo.** El panel Archivos y el panel Diff solo leen y
  conservan o deshacen; todo **Abrir en el IDE** lleva a una ventana del IDE.
- **Ajustes**, incluidos los mapas de teclado y las solicitudes siempre
  permitidas. **Ver → Ajustes…** abre los Ajustes de una ventana del IDE en
  **Agente de IA → Sesiones del ADE**. Sin ninguna ventana del IDE abierta,
  ofrece al momento los ajustes propios del ADE (**ADE: Cambiar ajuste…**: sus
  notificaciones, el avance automático, mantener el equipo despierto, el
  prefijo de rama de un worktree nuevo y el archivado al fusionar), con un
  enlace que abre una ventana del IDE con todos los Ajustes. Algunos otros
  también están en la paleta de comandos del ADE, con los nombres del IDE, así
  que funcionan sin ninguna ventana del IDE abierta: **Agente: Dar al agente las
  herramientas de Editora** (las herramientas de Editora para los agentes de las
  sesiones), **Agente: Pedir al agente que prefiera las herramientas de
  Editora**, y **Tema: Establecer tema de la
  app…**, **Tema: Establecer tema del editor…** y **Tema: Recargar temas de
  usuario**. Una sesión nueva sigue un cambio al momento. Una sesión en marcha
  recibe las herramientas, o la preferencia, cuando su agente se vuelve a
  iniciar; desactivadas, las herramientas no llegan a ninguna sesión iniciada
  después.
- **Las herramientas del agente que solo existen en una ventana.** Una sesión
  sin ninguna ventana del IDE en su carpeta puede leer, buscar, editar, usar
  Git, los servidores de lenguaje, el historial local, los comentarios de
  revisión, ejecutar pruebas y [depurarlas](#the-agent-debugs-a-test), pero no
  se le ofrecen las herramientas de Spring Boot, las propuestas de edición ni
  mostrar un archivo. Abre la carpeta en una ventana del IDE para darle eso al
  agente.
- **Ejecuciones de programas y resultados de pruebas de una carpeta que tiene
  abierta una ventana del IDE.** Los resultados de pruebas del panel Ejecutar y
  el panel Problemas muestran solo lo que se ejecuta sin ventana; la sección En
  ejecución del panel Ejecutar también lista las ejecuciones propias de la
  ventana.
- **Las configuraciones de ejecución de Java, Spring Boot y lenguajes
  compilados**, y cualquier configuración de ejecución en un despliegue, en un
  terminal o con un paso previo al lanzamiento, se ejecutan en una ventana del
  IDE. **Iniciar** del panel Ejecutar ejecuta por sí mismo las de shell, Make,
  npm, Node.js y Python, e inicia las demás en la ventana del IDE sobre la
  carpeta, y abre una cuando no hay ninguna.

Las herramientas propias de Editora no necesitan ninguna ventana del IDE ni
ningún ajuste de MCP: el agente de una sesión las recibe (diagnósticos,
definiciones y referencias, resultados de pruebas, historial local), y una
búsqueda o pregunta que no nombra ningún archivo se refiere a la carpeta de la
sesión. Con el [servidor MCP](/docs/mcp) desactivado en Ajustes, el servidor
sigue funcionando para las sesiones del ADE, pero solo ellas pueden llamarlo: el
agente de cada sesión tiene una clave propia, y sus llamadas se quedan en su
propia carpeta. Tus otros clientes MCP necesitan el ajuste activado, como antes.

## El agente depura una prueba

El agente de una sesión puede ejecutar una prueba que falla con el depurador
para ver por qué falla, sin ninguna ventana del IDE abierta: pruebas de Java
(Maven o Gradle), de Python (pytest o unittest) y de Node (`node --test`). Usa
las mismas herramientas que en una ventana del IDE: **debug_test** ejecuta la
prueba con los puntos de interrupción que elige y recibe dónde se detuvo (la pila
de llamadas y las variables); después **evaluate**, **debug_step**,
**debug_state** y **debug_stop**, y **breakpoints** lista, pone y quita puntos
de interrupción. El Agente de Editora las tiene integradas; Claude Code, Codex y
los demás agentes las reciben del [servidor MCP](/docs/mcp#debugging) de
Editora.

- **Se te pregunta primero.** Iniciar una depuración pregunta, y también cada
  expresión que evalúa el agente, ya que puede ejecutar código en el programa.
  Los pasos, las paradas y los puntos de interrupción no preguntan. En el modo
  Plan el agente solo lee.
- **Los puntos de interrupción son tuyos.** Los puntos de interrupción del
  agente van a la misma lista que los que pones en una ventana del IDE: aparecen
  en su margen, y los tuyos también detienen la ejecución del agente.
- **La sesión sigue después del turno,** hasta que la detenga el agente o la detengas tú,
  para que el agente pueda volver a leerla en el siguiente turno. Cada carpeta
  ejecuta como mucho cuatro sesiones de depuración y Editora ocho; un inicio más
  allá de eso se rechaza, y no se detiene nada para hacer sitio.
- **Con una ventana del IDE sobre la carpeta,** el agente depura en esa ventana:
  la ejecución aparece en su ventana Depurar, donde puedes avanzar paso a paso o
  tomar el control. Mientras una sesión de depuración que inició el ADE siga en
  la carpeta, las llamadas del agente se quedan en el ADE hasta que termine. Una
  ventana del IDE sobre la copia de trabajo principal no toma el control del
  worktree de una sesión.

Sigues y diriges la sesión del agente en el [panel Depurar](#debug).

## Lo que aún falta

El ADE está en alfa. Esto está por llegar:

- fragmentos de rama conservados entre sesiones.

## Solución de problemas

**No pasa nada cuando abro una sesión o le envío algo.** La barra de estado dice
*La IA está desactivada, así que ningún agente puede ejecutarse*: pulsa
**Activar IA** a su lado, o activa **Activar IA** y el **Agente de IA** en
[Ajustes → IA](/docs/ai#turning-it-on) desde una ventana del IDE.

**El agente no se inició: no se confía en la carpeta.** Rechazaste la pregunta
de confianza. Abre la sesión de nuevo y confía en la carpeta, o confía en ella
en [Carpetas de confianza](/docs/trusted-folders).

**El IDE dice que el chat "Ya se está ejecutando en otro sitio".** El ADE (u
otra ventana del IDE) ejecuta ese chat, y Editora lo trajo al frente en lugar de
iniciar un segundo agente. Úsalo allí, o detenlo allí primero.

**Una sesión reanudada no muestra los turnos anteriores.** La sesión se inició
antes de que Editora guardara registros de transcripción, y su agente no
devuelve la conversación anterior cuando una sesión se reanuda. Los prompts
nuevos siguen funcionando, y el agente sigue teniendo su contexto.

**No se pudo crear el worktree.** Lee el mensaje rojo de la barra de estado o de
**Ver → Registro de mensajes**: una base que no nombra ninguna rama, un
repositorio aún sin ningún commit, o un nombre de rama que ya está en uso.
Corrige el campo y empieza de nuevo, o elige **Empezar sin worktree**.

**Deshacer en el panel Diff no hizo nada.** El archivo cambió desde que el panel
lo leyó. La barra de estado lo indica; vuelve a mirar el fragmento, o usa
**Diff: Actualizar**.

**Las teclas que aparecen son de Emacs.** Editora empieza con el mapa de teclado
Emacs hasta que eliges otro en la página de bienvenida del IDE o en **Ajustes →
Mapas de teclado**. Si el ADE es la única ventana, abre una ventana del IDE
(`C-x 5 a`) para elegir uno.

**La ventana está en blanco hasta que hago clic (Windows).** Se vio una vez,
cuando otra ventana tapaba el ADE mientras se iniciaba. Haz clic en la ventana;
si vuelve a pasar, por favor
[infórmalo](/docs/troubleshooting).

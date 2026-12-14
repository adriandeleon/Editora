---
title: ADE (sesiones de agente)
description: "Una segunda ventana de Editora organizada en torno a las sesiones de agente: una lista de chats de todos los proyectos, cada uno en un worktree de Git propio, con su plan, sus diferencias, su terminal, sus archivos, sus pruebas y sus problemas junto a la transcripción."
source: d716d48ffda0
---

El **ADE** (entorno de desarrollo agéntico) es un segundo tipo de ventana de
Editora, hecho para ejecutar agentes de programación. Mientras que la ventana
del IDE gira en torno a tus archivos, el ADE gira en torno a las **sesiones**:
una sola lista de chats de agente de todos tus proyectos, la transcripción del
chat abierto en el centro y un panel lateral con lo que ese chat está haciendo:
su plan, sus cambios, un terminal en su carpeta, sus pruebas y sus problemas.

Ejecuta los mismos agentes que el panel [Agente de IA](/docs/ai#ai-agent), en el
mismo Editora, sobre los mismos chats. Está en **alfa**: la cabecera lo indica,
y lo que aparece en [Lo que aún falta](#not-there-yet) todavía está por llegar.

## Cuándo usarlo

| Usa el panel Agente de IA en una ventana del IDE cuando… | Usa el ADE cuando… |
| --- | --- |
| trabajas tú en el código y pides ayuda al agente de forma puntual | el agente hace el trabajo y tú miras, respondes y revisas |
| te basta con un chat a la vez | varios chats se ejecutan a la vez, en uno o en varios proyectos |
| quieres las ediciones del agente en tus buffers abiertos al momento | cada chat debe trabajar en una rama propia, lejos de tus archivos |
| necesitas el depurador, las herramientas de Spring o las propuestas de edición en el chat | sobre todo lees transcripciones, respondes aprobaciones y conservas o deshaces fragmentos |

Puedes usar ambos. Un chat iniciado en uno aparece en el otro, y abrir un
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
   desactivado hasta que la IA esté activada.
2. Instala un agente ACP y comprueba su comando en **Ajustes → Agente de IA**.
   La ventana vacía del ADE lista los agentes que encontró en este equipo.

Si la IA se desactiva más tarde, al abrir un chat o enviarle algo aparece *La IA
está desactivada, así que ningún agente puede ejecutarse*, con **Activar IA** al
lado.

Cuando el ADE es la primera ventana que Editora abre, su ventana vacía también
pregunta qué teclas conocen tus dedos, como hace la página de bienvenida del
IDE: elige un mapa de teclado o quédate con el que hay.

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
la carpeta del chat que tienes abierto (su worktree, cuando lo tiene); sin
ningún chat abierto, en el proyecto del ADE cuando los [Proyectos](/docs/workspace)
están activados, si no en la última ventana del IDE que usaste, y si no en una
nueva. **Ventana → Mostrar la ventana del IDE en el proyecto** abre el proyecto
del chat en lugar de su worktree.

Un worktree se abre en el IDE como un proyecto temporal: no se añade a tu lista
de proyectos y se olvida cuando se cierra su ventana del IDE. Si ya tenías un
proyecto para esa carpeta, se usa ese, y se queda.

### Cómo se relacionan las dos ventanas

- **Una sola lista de chats.** La barra lateral del ADE y la lista
  [Chats](/docs/ai#chats) del panel del IDE son la misma lista. Un chat añadido,
  renombrado, archivado o eliminado en una aparece en la otra al instante.
- **Un agente por chat.** Un chat que ejecuta una ventana del IDE se ve en vivo
  en el ADE: ambas muestran la misma transcripción, y un prompt escrito en
  cualquiera de ellas va al mismo agente. Volver a abrir en el IDE un chat que
  ejecuta el ADE trae el ADE al frente con ese chat en lugar de iniciar un
  segundo agente.
- **Los archivos se abren en el IDE.** Un enlace a un archivo en la
  transcripción, y **Abrir en el IDE** en los paneles laterales, abren el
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
  ejecutando. Cerrar el ADE mientras hay chats trabajando pregunta primero
  (**Cerrar y detener**), y lo mismo archivar una sesión que está trabajando
  (**Archivar y detener**); los chats se quedan en la lista.

El ADE recuerda su tamaño, su posición, el ancho de las columnas y el panel
lateral que dejaste abierto.

## La ventana

![La ventana del ADE: la barra lateral Sesiones lista cinco chats bajo Editora y web, uno trabajando, uno esperándote y tres terminados; la transcripción muestra un turno en curso, con filas de herramientas, la respuesta del agente y la lista de tareas fijada sobre el compositor; el panel Plan de la derecha muestra las mismas cuatro tareas, dos hechas](/screenshots/docs/ade-window.png "Cinco chats en dos proyectos. El abierto trabaja en su propio worktree, con su plan al lado.")

- **La barra lateral de sesiones**, a la izquierda, lista tus proyectos del
  IDE, cada uno con sus chats.
  **Ventana → Alternar la lista de chats** (`Ctrl+Shift+.`) la oculta o la
  muestra.
- **La transcripción**, en el centro, muestra el chat abierto, con la
  [cabecera de la sesión](#the-session-header) encima y el compositor debajo.
  Con la [vista dividida](#two-sessions-side-by-side) abierta, muestra dos chats
  lado a lado, cada uno con su propia cabecera.
- **El panel lateral**, a la derecha, muestra un panel cada vez, elegido en la
  franja de botones del borde derecho de la ventana.
- **La cabecera** lleva los menús (Archivo, Sesión, Ver, Ventana), el título, la
  etiqueta **Alfa** y **Mostrar ventana del IDE**. En un Mac, los menús están en
  la barra de menús del sistema. El título nombra el chat que tienes abierto y
  su proyecto (*hello — calc*, o *hello — Sin proyecto*).
- **La barra de estado** muestra mensajes a su izquierda, en ámbar cuando un
  chat te espera y en rojo cuando hay un error. **Ver → Registro de mensajes**
  los guarda todos.

**Ver → Paleta de comandos** (`Ctrl+Shift+P`, `⇧⌘P` en un Mac, `M-x` en Emacs)
lista los comandos del ADE. `Alt+PgDn` y `Alt+PgUp` (`C-x o` y `C-x O` en
Emacs) mueven el foco entre la barra lateral, la transcripción y el panel
lateral.

## Sesiones

Una sesión es un chat de agente: su transcripción, su agente y la carpeta en la
que trabaja.

### Empezar una

Pulsa **Nueva sesión** en la barra lateral, o `Ctrl+Shift+N` (**Agente: Nueva
sesión**; `Ctrl+Alt+J` en el mapa de teclado IntelliJ IDEA, `⇧⌘U` en un Mac).
`Ctrl+Shift+U` también funciona, salvo en un campo de texto en Linux, donde el
método de entrada lo usa para escribir un carácter Unicode. El diálogo pide:

- **Carpeta del proyecto**: tus proyectos del IDE por nombre, en el orden de la
  barra lateral, después las demás carpetas que usan tus chats, y después
  **Ninguna** para una carpeta privada y vacía que solo usa este chat. **Otra
  carpeta…** elige otra. El diálogo se abre en el proyecto de la fila en la que
  estás en la barra lateral, o del chat que tienes abierto.
- **Worktree propio**: si el chat recibe un worktree de Git propio (consulta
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
- **Primer mensaje** (opcional): se envía al empezar la sesión.

![El diálogo Nueva sesión: Carpeta del proyecto /home/ada/workspace/Editora, Worktree propio activado con el nombre de rama readme-badges sacado de master, Agente Claude Code, un primer mensaje y los botones Cancelar y Empezar](/screenshots/docs/ade-new-session.png "Un chat nuevo en su propio worktree, en agent/readme-badges.")

Pulsa **Empezar**. En una carpeta en la que aún no [confías](/docs/trusted-folders),
Editora te pide primero que confíes en ella, como hace el IDE; si te niegas, no
empieza nada. Un chat sin título toma uno de su primer prompt.

### La barra lateral

La barra lateral muestra tus proyectos del IDE, la misma lista que el selector
de proyectos del IDE, cada uno con sus chats. De arriba abajo:

- **Te necesita**: todos los chats que esperan tu respuesta, que están en una
  carpeta en la que aún no confías, o que fallaron y aún no has mirado, de
  cualquier proyecto, cada uno con el nombre de su proyecto. Siempre está
  abierto, así que un proyecto plegado nunca oculta un chat que te necesita. En
  cuanto abres un chat fallido, vuelve a su proyecto con su ⊗. Los proyectos de
  un host remoto no se listan: el ADE ejecuta sus chats en este equipo.
- **Tus proyectos en uso**: los que tienen chats o una ventana del IDE abierta;
  el último usado va primero. La cabecera de un proyecto muestra su nombre,
  cuántos chats tiene y un **+** que inicia una sesión nueva en él.
- **Todos los proyectos (N)**: tus demás proyectos del IDE, plegados hasta que
  los abras.
- **Otras carpetas**: chats en una carpeta que no es un proyecto del IDE.
  **Añadir como proyecto** en la cabecera de una carpeta la añade a los
  proyectos del IDE; Editora nunca lo hace por su cuenta. Un proyecto que quitas
  en el IDE conserva sus chats; pasan aquí.
- **Sin proyecto**: chats en una carpeta privada.

Pliega una cabecera con su flecha, con un doble clic, o con `Left` y `Right`;
Editora recuerda lo que pliegas. Haz clic derecho en una cabecera para ver
**Nueva sesión aquí**, **Abrir en el IDE**, **Añadir como proyecto** y
**Contraer**. Empieza a escribir en la lista para filtrarla: el filtro busca en
los títulos de los chats, las carpetas, las ramas y los nombres de proyecto, y
abre todas las cabeceras mientras escribes.

**Ventana → Abrir ADE** en una ventana del IDE abre el ADE en el proyecto de esa
ventana, con su chat más reciente seleccionado. La lista de chats del IDE indica
cuántos de los chats del proyecto tiene el ADE (**2 en el ADE**); haz clic ahí
para hacer lo mismo.

Dentro de un grupo, los chats fijados van primero, y después los más recientes.
Cada fila muestra el título del chat, una segunda línea con **Fijada**, la rama,
hace cuánto se usó y el agente, y, en su extremo derecho, el pull request del
chat y su estado. Un título en negrita indica que pasó algo que no has visto.

El icono antes del borde derecho es el pull request del chat, con la forma y el
color de su estado. Pasa el puntero por encima para leer *PR #12 · abierto ·
comprobaciones superadas*; haz clic en él para mostrar el panel PR de ese chat.
Un chat sin pull request no muestra ninguno.

| Icono | Pull request |
| --- | --- |
| Flecha que vuelve a la base (verde) | Abierto |
| Puntos donde irá la línea (gris) | Borrador |
| Línea que se curva hacia la base (morado) | Fusionado |
| Cruz (rojo) | Cerrado |
| Contorno discontinuo (gris) | Aún sin leer en esta ventana: muestra el chat una vez para leerlo |
| Marca de verificación sobre el icono | Lista para fusionar: terminada, y la rama de su worktree tiene commits que su rama base no tiene (un icono de rama lleva la marca cuando aún no hay pull request) |

El ADE solo lee el pull request del chat mostrado, así que el icono de un chat
es lo que dijo la forja la última vez que lo miraste en esta ventana. Un chat
tiene un solo pull request, así que el icono no lleva ningún número.

El punto del extremo derecho indica qué está haciendo el chat:

| Punto | Estado |
| --- | --- |
| Punto azul relleno | No leída: terminó un turno que aún no has visto |
| Anillo gris | Trabajando: hay un turno en curso |
| ! en un punto ámbar | Te espera: el agente pidió permiso |
| × en un punto rojo | Falló: el último turno terminó con un error |
| (ninguno) | Inactiva, detenida, o terminada y vista |

Cada estado tiene su propia forma, así que nunca necesitas el color para
distinguirlos, y su descripción emergente y el texto hablado de la fila lo
nombran. Cuando el puntero está sobre una fila, **…** ocupa el lugar del punto:
haz clic en él para abrir el menú de la fila (la tecla Menu o Shift+F10 abren el
mismo menú desde el teclado). Cuando un chat empieza a esperarte, la barra de
estado dice *«título» te está esperando*.

**Sesión: Ir a la siguiente que te espera** (`Ctrl+Alt+W`) muestra el siguiente
chat que espera tu respuesta, después del seleccionado. Cuando respondes a la
solicitud de un chat y no pregunta nada más, el siguiente chat que te espera
pasa al frente por sí solo; desactívalo en **Ajustes → Agente de IA → Sesiones
del ADE**. De `Ctrl+1` a `Ctrl+9` muestran del primer al noveno chat de la lista
tal como se ve.

### Notificaciones

El ADE publica una notificación de escritorio cuando un chat que ejecuta te
espera, termina su turno o falla. En **Ajustes → Agente de IA → Sesiones del
ADE**, cada uno de los tres tiene su propia opción: **Nunca**, **Cuando no la
estoy mirando** (la predeterminada: la ventana del ADE no está al frente, o
muestra otro chat; un chat en cualquiera de los lados de la vista dividida
cuenta como mostrado) o **Siempre**.
Un chat que ejecuta una ventana del IDE notifica desde esa ventana, como siempre
ha hecho el panel Agente de IA.

**Filtrar sesiones**, arriba, busca en títulos, carpetas y ramas. Escribir una
letra en la lista va al filtro. **Mostrar archivadas** cambia la lista a tus
chats archivados.

### Abrir y reanudar

Seleccionar un chat muestra su transcripción, pero nunca inicia su agente. Un
chat cuyo agente no se está ejecutando aquí se muestra en solo lectura desde su
registro de transcripción, bajo una línea con su título y un botón **Abrir**.
**Abrir** (o Enter) lo reanuda, lo que vuelve a iniciar el proceso del agente;
también lo hace enviarle un prompt desde el compositor de debajo, y el prompt se
envía en cuanto el agente vuelve. El chat reanudado empieza con lo que mostraba
su registro. Un agente que devuelve la conversación anterior al reanudarse
muestra esa en su lugar.

Cada chat iniciado en el ADE escribe lo que muestra su transcripción en un
registro de tu carpeta de Editora, `sessions/<id>.jsonl`, que solo puedes leer
tú. Las claves de API, las variables de entorno con nombre de secreto y los
formatos de token conocidos se ocultan antes de escribir nada. Eliminar el chat
elimina su registro. Un chat de antes de que Editora guardara registros muestra
solo su título y **Abrir**.

### Buscar en los chats

**Buscar en la transcripción** (`Ctrl+F` en la transcripción, la tecla de
búsqueda de tu mapa de teclado, o **Sesión → Plan y turno → Buscar en la
transcripción…**) abre la barra de búsqueda sobre la transcripción mostrada,
también la de un chat cerrado: Enter y Shift+Enter recorren las coincidencias, y
la entrada que contiene una se desplaza a la vista y se marca.

**Buscar en las sesiones** (**Sesión → Buscar en las sesiones…**) pide unas
palabras y las busca en el registro de todos los chats, archivados incluidos,
sin iniciar ningún agente. Los lugares encontrados se listan con su chat y las
palabras de alrededor; elegir uno muestra ese chat con la barra de búsqueda
abierta en esas palabras.

**Agente: Chat siguiente** y **Agente: Chat anterior** (`Ctrl+Shift+]` y
`Ctrl+Shift+[`) recorren la lista.

Mientras algún chat trabaja, Editora impide que el equipo entre en reposo, para
que un turno largo no quede a medias.

### Sesiones inactivas

El agente de un chat es un programa que se ejecuta en tu equipo, y varios de
ellos usan mucha memoria. Por eso, cuando nadie ha usado un chat durante diez
minutos (ningún turno en curso, ninguna tarjeta de permiso, plan o subagente
esperando, y no está en pantalla), Editora detiene su agente. El chat conserva
su transcripción y su lugar en la barra lateral, y su estado no cambia: un chat
inactivo no es un chat fallido. La transcripción indica que el agente se
detuvo.

Abrir el chat (**Abrir**, o Enter en la lista) o enviarle un prompt lo reanuda.
Mientras se reanuda, el nombre del agente bajo el compositor dice *reanudando…*,
y la barra de estado también; un prompt que enviaste se envía en cuanto el
agente vuelve.

Editora además mantiene como mucho seis agentes en marcha a la vez en una
ventana del ADE. Cuando se inicia otro, el chat usado hace más tiempo que esté
inactivo y no esté en pantalla cede primero su agente. Un chat que está
trabajando o que te espera nunca se detiene, así que pueden ejecutarse más de
seis mientras estén ocupados. El Agente de Editora se ejecuta dentro de Editora
y no cuenta.

### Dos sesiones lado a lado

**Sesión: Alternar vista dividida** abre un segundo lado en la columna central,
junto al chat que tienes abierto. Cada lado tiene su propia transcripción, su
propio cuadro final y su propio compositor, así que puedes ver trabajar a un
agente mientras respondes al otro.

- Un lado tiene el foco: una franja sobre él muestra un punto relleno, dice
  *(enfocado)* y tiene un borde superior más grueso. La franja del otro lado
  muestra un punto hueco.
- Hacer clic en un lado, o llevar el teclado a él, le da el foco.
- Seleccionar un chat en la barra lateral lo muestra en el lado con el foco, y
  el panel lateral sigue al chat del lado con el foco.
- Un chat se muestra en un solo lado: elegir el chat que muestra el otro lado
  mueve el foco allí en su lugar.
- `Alt+PgDn` y `Alt+PgUp` (`C-x o` y `C-x O` en Emacs) visitan ambos lados.
- **Sesión: Alternar vista dividida** otra vez cierra el lado que no tiene el
  foco.

Cada lado reserva espacio para su transcripción y para su compositor completo,
Enviar y los chips de modelo y modo incluidos: abrir la división estrecha el
panel lateral y, cuando eso no basta (como con el tamaño predeterminado de la
ventana), lo oculta y lo indica. Su botón de la franja lo vuelve a mostrar.
Cerrar la división devuelve al panel su ancho.

El ADE recuerda la división, los chats de cada lado y dónde está el divisor, y
se abre con ellos la próxima vez. Con la división cerrada, se abre con el chat
que tenías abierto.

### Renombrar, fijar, archivar, eliminar

Haz clic derecho en un chat, o usa el menú **Sesión**, que actúa sobre el chat
seleccionado en la lista:

| Acción | Comando | En la lista |
| --- | --- | --- |
| Renombrar | **Sesión: Renombrar…** | F2 |
| Fijar o soltar | **Sesión: Fijar o soltar** | |
| Marcar como leída, o como no leída para volver a ella | **Sesión: Marcar como leída o no leída** | |
| Archivar: el agente se detiene y el chat sale de la lista | **Sesión: Archivar** | Delete o Backspace |
| Recuperar un chat archivado | **Sesión: Archivar**, o **Recuperar** en su menú | |
| Eliminar de la lista, tras preguntar | **Sesión: Eliminar…** | Delete o Backspace en un chat archivado |

Archivar ofrece **Deshacer** en la barra de estado. Eliminar no se puede
deshacer; los archivos de sesión propios del agente se quedan donde el agente
los guarda. Si el chat tiene un worktree, archivarlo o eliminarlo también
pregunta por el worktree (consulta [Quitar un worktree](#removing-a-worktree)).

## Worktrees

En un proyecto dentro de un repositorio Git, una sesión nueva trabaja de forma
predeterminada en un **worktree de Git propio**: una copia de trabajo aparte del
repositorio, en una rama nueva, para que los cambios del agente queden lejos de
tu copia de trabajo y de los demás chats.

En el diálogo Nueva sesión:

- **Worktree propio** es el interruptor. La primera sesión de un proyecto lo
  tiene activado; después empieza como lo dejó la última sesión del proyecto.
- **Nombre de la rama** sigue a un prefijo fijo `agent/`. Déjalo vacío y la rama
  toma su nombre del primer prompt (`agent/fix-login`, y luego
  `agent/fix-login-2` si ya está ocupado). Un nombre que escribas y que ya tenga
  una rama se rechaza.
- **Rama base** (después de **desde**) es donde empieza la rama. Vacía significa
  la rama que tiene extraída tu proyecto; puedes escribir otra rama o un commit.

La carpeta del worktree se crea **junto al repositorio**, con el nombre
`<repository>-agent-<name>`, el mismo sitio que usan los
[chats en worktree](/docs/ai#chats-in-worktrees-of-their-own) del IDE. El chat
se lista bajo su proyecto, y su fila muestra la rama. El worktree es de
confianza cuando el proyecto lo es.

El worktree empieza desde el último commit. Si tu proyecto tiene cambios sin
confirmar, la primera línea del chat dice cuántos no tiene y dónde se quedan.

Si no se puede crear el worktree (la base no es una rama ni un commit, el
repositorio aún no tiene ningún commit, el nombre está ocupado o Git falla), la
barra de estado dice por qué, en rojo, y no empieza nada hasta que eliges
**Empezar sin worktree**, que inicia el mismo chat en la carpeta del proyecto.

Desactiva **Worktree propio** para que el agente trabaje en la propia carpeta
del proyecto.

### Quitar un worktree

Cuando archivas o eliminas un chat que tiene un worktree, Editora comprueba lo
que contiene el worktree y pregunta. **Cancelar** es siempre la opción
predeterminada.

- **Nada que perder** (ningún cambio sin confirmar, ningún commit que solo esté
  en su rama): **Quitar worktree** quita la carpeta y su rama.
- **Contiene trabajo**: la pregunta nombra la carpeta y la rama y dice qué se
  perdería: cambios sin confirmar, commits que ningún remoto tiene, o ambas
  cosas. **Borrar worktree** quita la carpeta y, con ella, los cambios sin
  confirmar. Una rama con commits propios siempre se conserva.

En cualquier caso, la pregunta también nombra los archivos ignorados del
worktree (como `.env`), ya que se van con la carpeta.

Responde que no y el worktree se queda. Deshacer un archivado recupera el chat,
y conserva el worktree si deshaces antes de responder; un worktree que ya se
quitó para entonces sigue quitado. Antes de quitarlo, Editora guarda el estado
del worktree, y volver a abrir el chat vuelve a crear el worktree a partir de
él. Si mientras tanto su rama avanzó, el worktree vuelve a donde estaba, en un
HEAD separado, y la barra de estado ofrece extraer la rama.

Cuando aún no confías en la carpeta del proyecto, el primer chat en un worktree
pregunta una vez si confiar en el proyecto y en sus worktrees de agente; los
worktrees creados después no preguntan nada.

### La cabecera de la sesión

Una línea sobre la transcripción dice dónde trabaja el chat:

- **En un worktree**: el proyecto, la rama base → la rama del worktree, y
  **+N −M**, las líneas añadidas y quitadas frente a la base, cambios sin
  confirmar incluidos. Los números siguen las ediciones del agente, un momento
  después de que se asienten.
- **En la carpeta del proyecto**: el proyecto y su rama.

Haz clic en la rama para abrir esa carpeta en una ventana del IDE. **Revisar**
muestra los cambios del chat en el [panel Diff](#diff). El menú **Rama** reúne
las formas de traer el trabajo de vuelta y el traspaso, que se explican abajo.
Cuando el chat tiene un pull request, su [banner](#pr) queda justo debajo de
esta línea.

Después de un squash o un cherry-pick, los números cuentan solo lo que cambió
desde entonces: el trabajo combinado ya está en la base. Un comando que no puede
actuar en ese momento aparece en gris en los menús y en la paleta, y su
descripción emergente dice por qué. Cuando la línea es estrecha, como en la
vista dividida, la rama y el menú **Rama** se quedan; el resto deja sitio, y
**Revisar** pasa al menú.

### Traer el trabajo de vuelta

En un chat en un worktree, el menú **Rama** (y los comandos de **Sesión** con
los mismos nombres) trae el trabajo de vuelta a la rama base:

- **Fusionar en la base…** añade un commit de fusión, o un solo commit
  **combinado** (squash). La pregunta ofrece ambos y elige el que elegiste la
  última vez para el proyecto.
- **Cherry-pick sobre la base…** copia los commits de la rama sobre la base uno
  a uno, conservando sus autores.
- **Enviar rama…** envía la rama a su remoto y fija su upstream la primera vez,
  como hace el push del IDE.

Cada uno pregunta primero, y la pregunta lista los commits, los archivos que
cambian y dónde está extraída la rama base: en ningún sitio, en una carpeta
limpia, o en una carpeta con cambios sin confirmar en otros archivos, que se
quedan como están. Los cambios sin confirmar del worktree se confirman primero
en su rama; la pregunta lo indica, y **Enviar rama…** los nombra. Ninguno de
ellos se ejecuta mientras hay un turno del agente en curso, y si el worktree
cambia mientras la pregunta está abierta, no se aplica nada: vuelve a mirar y
ejecútalo de nuevo.

Nunca queda nada fusionado a medias. Si la fusión o un commit provocaría un
conflicto, o la carpeta donde está extraída la base tiene cambios sin confirmar
en los mismos archivos, Editora dice por qué y no cambia nada: fusiona primero
la base en la rama (o pídeselo al agente), o confirma esos cambios allí.

Después de una fusión, la cabecera dice **Fusionada en** la base, y la barra de
estado ofrece **Archivar y quitar el worktree…**.

### Traspasar

Un chat puede moverse entre la carpeta del proyecto y un worktree, en ambos
sentidos, y seguir allí con la misma conversación:

- **Traspasar a un worktree…**, en un chat en la carpeta del proyecto, crea un
  worktree y se lleva con él los cambios sin confirmar del proyecto. La carpeta
  del proyecto queda limpia.
- **Traspasar a la carpeta del proyecto…**, en un chat en un worktree, trae los
  commits y los cambios del worktree de vuelta a la carpeta del proyecto como
  cambios sin confirmar, para que los revises y los confirmes. La carpeta del
  proyecto debe estar limpia, y los cambios no deben entrar en conflicto con
  ella; si no, no se mueve nada y la barra de estado dice por qué. El worktree
  se queda hasta que lo quites.

Un chat solo se mueve entre turnos, y solo cuando ninguna ventana del IDE tiene
archivos sin guardar en la carpeta que deja. Un chat con un agente que no sea el
Agente de Editora solo puede moverse antes de su primer prompt: esos agentes
guardan su sesión en la carpeta en la que empezaron.

## El compositor

El cuadro de prompt bajo la transcripción:

| Tecla | Hace |
| --- | --- |
| Enter | Envía el prompt (**Enviar**); mientras hay un turno en curso, lo pone en cola |
| Shift+Enter | Una línea nueva |
| Esc | Detiene el turno en curso (**Detener**) |
| `@` | Menciona un archivo, un símbolo o los cambios de Git |
| `/` | Los comandos propios del agente |
| ↑ / ↓ | Tus prompts anteriores en este chat (en un campo vacío) |

`Ctrl+Shift+J` (**Agente: Ir al chat**) pone el foco en el compositor desde
cualquier punto de la ventana. Cuando el chat se ejecuta en una ventana del IDE,
el compositor lo indica, y lo que envías va al agente de esa ventana.

Cuando la fila bajo el cuadro de prompt es corta, por ejemplo con un panel
lateral abierto o en un lado de la vista dividida, **📎 Adjuntar archivos**
muestra solo su clip. Cuando hay aún menos espacio, el nombre del agente se
oculta; la fila del chat en la barra lateral sigue nombrando su agente. Los
selectores de modelo y de modo y **Enviar** se quedan enteros.

### Menciones, adjuntos y comandos

Como en el panel del agente del IDE:

- Escribe `@` para mencionar uno de los archivos o símbolos de la carpeta del
  chat, o sus cambios de Git; el agente recibe lo que mencionas con el prompt.
  La primera `@` en una carpeta la lee, así que una carpeta grande tarda un
  momento.
- Haz clic en 📎, pega archivos o una imagen, o suelta archivos en el campo para
  adjuntarlos. Cada uno aparece como un chip sobre el campo; × o Backspace en un
  campo vacío lo quita. El prompt de la transcripción indica lo que fue con él.
- Escribe `/` para ver los comandos propios del agente (por ejemplo, el
  `/compact` de Claude Code).
- ↑ en un campo vacío recupera tus prompts anteriores en este chat.

### La cola

Envía mientras el agente trabaja y el prompt espera en una cola sobre el campo;
se envía cuando termina el turno, de uno en uno y en orden. Cada prompt en cola
tiene **Enviar ahora** (detiene el turno y envía este primero), **Editar** (lo
devuelve al campo) y **Quitar**. Si el agente se detuvo, la cola te espera:
**Enviar ahora** devuelve el prompt al campo y vuelve a iniciar el agente, y
Enter lo envía.

### Contexto y uso

Junto a **Enviar**, un indicador muestra cuánto de la ventana de contexto del
agente usa el chat, en ámbar desde el 80 % y en rojo desde el 95 %; su
descripción emergente muestra los tokens y lo que costó la sesión, cuando el
agente lo indica.

### Modo y modelo

Junto a **Enviar**, dos chips muestran el **modelo** y el **modo** de la sesión.
El modo indica hasta dónde puede llegar el agente sin preguntar: en Claude
Code, **Preguntar** pregunta antes de cada cambio y comando, **Editar** cambia
archivos sin preguntar, **Plan** solo mira y planifica, y **Auto** decide cada
permiso por sí mismo. Otros agentes listan sus propios modos y modelos. Haz clic
en un chip, o llega a él con Tab y pulsa Space, para elegir otro; el chip se
actualiza cuando el agente cambia por su cuenta (después de que apruebes un
plan, por ejemplo).

- **Elegir modo** (`Ctrl+Alt+.`, `⌥⌘.` en un Mac) y **Elegir modelo** abren las
  mismas opciones en un selector; **Siguiente modo** (`Ctrl+Alt+Shift+M`,
  `⌥⇧⌘M`) pasa al modo siguiente, como hace Shift+Tab en Claude Code. Están en
  **Sesión → Modo y modelo**. El propio Shift+Tab sigue moviendo el foco hacia
  atrás.
- Un modo que se salta las solicitudes de aprobación (Auto, bypass) aparece en
  ámbar con ⚠: el agente actúa sin preguntarte.
- Cuando el agente ofrece un nivel de razonamiento, un tercer chip,
  **esfuerzo**, lo elige.
- Un modo o modelo que el agente usa pero no lista se muestra como propio del
  agente.
- Cada sesión conserva su propio modo y modelo, en ambos lados de la vista
  dividida, y después de salir y volver a iniciar Editora.
- Una sesión cuyo agente está en reposo ([inactiva](#idle-sessions)) sigue
  ofreciendo lo último que ofreció su agente; tu elección se aplica cuando el
  agente vuelve, antes de que le llegue tu siguiente prompt.
- Cuando no hay nada que elegir (el agente no ofrece modos, o aún no se ha
  ejecutado y Editora no sabe nada de él), el chip aparece en gris y su
  descripción emergente dice por qué.

En la transcripción, Page Up y Page Down desplazan, y `Ctrl+Home` y
`Ctrl+End` (`⌘` en un Mac) van al principio y al final. Desplazarse hacia arriba
hace que la transcripción deje de seguir el texto nuevo; volver al final, o
enviar un prompt, hace que lo siga de nuevo.

El código de la transcripción usa los colores de sintaxis del tema de tu editor:
las líneas que muestra una tarjeta Write o Edit (en el lenguaje del archivo,
también las líneas quitadas, cada una aún marcada con `+` o `-`), un bloque de
código en una respuesta (según su etiqueta de lenguaje; uno sin etiqueta solo
cuando es claramente JSON, XML o HTML) y la salida de una herramienta cuando es
JSON, XML o HTML. Todo lo demás queda sin colores, y también un bloque muy largo
hasta que está completo.

Mientras hay un turno en curso, la lista de tareas actual del agente queda
fijada sobre la transcripción (*Tareas · 2 de 4*), y se pliega a una línea
cuando termina el turno.

Cuando el agente tiene un plan para que lo apruebes, la transcripción lo muestra
en una **tarjeta de plan**: el propio plan (las primeras 20 líneas, con
**Mostrar el plan completo** para uno más largo), y después **Implementar**,
**Solo aprobar**, **Rechazar** y **Abrir plan**. Un agente que pregunta con sus
propias palabras, como hace Claude Code, tiene esas respuestas en **Más**. Un
plan escrito en el modo plan es la respuesta justo encima de la tarjeta. En
cuanto respondes, los botones desaparecen y la tarjeta dice qué fue del plan
(*el agente lo lleva a cabo*, *su próximo prompt inicia el trabajo*, *Plan
rechazado*); el plan se queda ahí para volver a leerlo. El plan espera hasta que
lo respondas, incluso mientras miras otro chat, y el agente no se detiene
mientras tanto. Elegir otro modo en el compositor también cuenta como respuesta.
Cada turno que cambió archivos termina con un resumen: **Conservar todo** marca
todos los archivos como revisados, **Revisar** abre el panel [Diff](#diff) en
ese turno, **Deshacer** devuelve los archivos del turno a como estaban (tras
preguntar, y nombrando los turnos posteriores que cambiaron los mismos archivos:
un archivo abierto recibe una edición que se puede deshacer, y un archivo
cerrado se escribe en disco después de guardar una copia en el historial local),
y **Guardar todo** guarda los archivos que una ventana del IDE tiene abiertos
con cambios sin guardar.

### Rebobinar hasta un prompt

Señala uno de tus prompts en la transcripción y pulsa su botón **↶**, o haz clic
derecho en él y elige **Rebobinar hasta aquí…**, para deshacer lo que hizo el
agente a partir de ese prompt. Desde el teclado, pulsa la tecla Menu o
Shift+F10 en la transcripción: abre ese menú para el prompt más reciente en
pantalla, o para la tarjeta a la que llegaste con `Alt+↑` y `Alt+↓`.
**Sesión ▸ Rebobinar hasta aquí…** hace lo mismo para cualquier prompt: lista
los prompts que aún puedes rebobinar, el más reciente primero, para que elijas
uno.

- Los archivos que cambiaron el turno de ese prompt y todos los turnos
  posteriores vuelven a como estaban antes de ese turno. Los archivos que el
  agente no cambió no se tocan.
- Primero, una pregunta lista cada archivo, nombrado desde la carpeta del chat,
  y lo que le pasará. No cambia nada hasta que eliges **Rebobinar y editar**.
- Un archivo que editaste después de que el agente lo dejara vuelve a su copia
  del historial local de antes de ese turno, y la pregunta dice que tus
  ediciones posteriores se sustituyen. Un archivo que creó el agente se deja
  para que lo borres tú.
- Un archivo abierto se restaura como una sola edición que puedes deshacer. Un
  archivo cerrado recibe antes una copia en el historial local.
- Los prompts rebobinados se marcan **↶ Rebobinado**, y el primero vuelve al
  compositor, para que puedas editarlo y enviarlo de nuevo.
- Si algunos archivos no se pudieron restaurar (uno en el que escribiste
  mientras tanto), la transcripción dice cuáles, y los prompts no se marcan:
  ejecuta **Rebobinar hasta aquí…** de nuevo para el resto.

El agente no olvida esos turnos: los agentes no tienen forma de retirarlos. Tu
siguiente prompt le dice qué archivos se restauraron, y esa nota aparece bajo el
prompt. Mientras hay un turno en curso, el rebobinado espera: detén primero el
turno o deja que termine.

### Los botones del resumen

Cuando termina un turno, una tarjeta de resumen cierra la transcripción: si el
turno terminó, sus tareas y los archivos que cambió. Cuando el turno cambió
archivos, también tiene **Revisar** y **Deshacer**. El siguiente prompt quita la
tarjeta.

Cada botón de la tarjeta de plan y de la tarjeta de resumen es también un
comando de la paleta de comandos y del menú **Sesión**: **Implementar el plan**,
**Solo aprobar el plan**, **Rechazar el plan…**, **Abrir el plan**, **Revisar el
último turno**, **Deshacer el último turno…** y **Reintentar el turno fallido**.
La paleta también tiene **Pulsar el primer botón del resumen** y **Pulsar el
segundo botón del resumen**. No tienen teclas propias; puedes asignarles
algunas en tu [mapa de teclado](/docs/keymaps). Mientras una tarjeta no se
muestra, sus comandos aparecen en gris y dicen por qué.

Un agente puede ofrecer en su lugar una pregunta y hasta dos botones propios. Lo
hace terminando su respuesta con un comentario que la transcripción no muestra:

```text
<!-- editora:ask {"question": "Run the tests now?", "buttons": [
  {"label": "Yes, run them", "reply": "Yes, run the tests."},
  {"label": "Open Diff", "command": "tool.adeDiff"}]} -->
```

Un botón **reply** envía su texto como tu siguiente prompt. Un botón **command**
solo muestra uno de los paneles laterales: Diff (`tool.adeDiff`), PR
(`tool.adePr`), Ejecutar (`tool.adeRunTest`), Plan, Tareas, Terminal, Archivos o
Problemas. El cuadro muestra cualquier otro comando como texto simple y nunca lo
ejecuta. Para obtener estos botones, pídeselos a tu agente en el `AGENTS.md` o
el `CLAUDE.md` del proyecto.

## Aprobaciones

Cuando el agente quiere ejecutar un comando, cambiar un archivo o usar una
herramienta que necesita permiso, el chat muestra **!** y la transcripción
muestra la misma tarjeta de permiso que el panel del IDE. Cuando pregunta uno de
los subagentes del agente (la herramienta `Agent` de Claude Code, por ejemplo),
la tarjeta empieza con su nombre: *Subagente «Comprobar las pruebas»: Ejecutar
mvn test*. Elige cuánto dura la respuesta:

- **Permitir una vez**: solo esta solicitud.
- **Permitir en esta sesión**: hasta que termine la sesión del agente de este
  chat (su agente sale, archivas el chat o cierras la ventana). Los demás chats
  siguen preguntando.
- **Permitir siempre en este proyecto**: para todos los chats de este proyecto,
  tanto en el ADE como en las ventanas del IDE.

Para un comando, una respuesta recordada cubre el programa y su subcomando
(permitir `git status` no permite `git push`); la tarjeta dice qué cubre.
Rechazar, o Esc en la tarjeta, lo deniega esta vez. **Rechazar con un motivo…**
abre un campo: lo que escribas va al agente como tu siguiente prompt, después
de denegar la solicitud. Una tarjeta respondida se pliega a una línea que dice
qué se pidió y cómo respondiste. Las reglas de la tarjeta son las mismas que en
el IDE: consulta la página [Agente de IA](/docs/ai#ai-agent).

**Agente: Permitir** (`Ctrl+Alt+Y`), **Agente: Permitir en esta sesión**
(`Ctrl+Alt+Shift+Y`) y **Agente: Rechazar** (`Ctrl+Alt+X`) responden a la
solicitud en espera más antigua del chat abierto, tanto en el ADE como en una
ventana del IDE. Una solicitud respondida en una ventana aparece como
respondida en la otra.

Para retirar una respuesta "Siempre", abre **Ajustes → Agente de IA →
Solicitudes siempre permitidas** (desde una ventana del IDE) y pulsa **Quitar**
en ella; el agente vuelve a preguntar.

## Paneles laterales

La franja del borde derecho de la ventana tiene un botón por panel. Pulsa uno
para mostrar ese panel y entrar en él; púlsalo de nuevo para ocultar la columna
y volver a la transcripción. **Ventana → Paneles laterales** y la paleta de
comandos (**Panel lateral: Diff**, **Panel lateral: Plan**, …) hacen lo mismo.
Los paneles siguen al chat abierto en la transcripción; los paneles de carpeta
siguen a la carpeta en la que trabaja (su worktree o, si no, su proyecto).

Un panel oculto no trabaja, así que tener muchos chats no cuesta nada extra en
los paneles que no estás mirando. Shift+F10 o la tecla Menu abren el menú de una
fila en todos los paneles.

### Plan

El plan actual del chat abierto: *2 de 5 hechas* con una barra de progreso, y
después una fila por tarea con ☐ pendiente, ◐ en curso o ☑ hecha, y la
prioridad del agente (Alta, Media, Baja) cuando la envió. Un prompt nuevo lo
vacía hasta que el agente envía el plan de ese turno. **Plan: Copiar tarea**
(también tu atajo de copiar) y **Plan: Copiar plan** copian como una lista de
verificación de Markdown.

Sobre las tareas muestra el plan que espera tu respuesta y, después de que lo
apruebes, el plan aprobado (*Plan aprobado, turno 3*) mientras el agente lo
lleva a cabo. Una tarea que seleccionaste sigue seleccionada mientras el agente
actualiza el plan, y un comentario que empezaste a escribir te espera cuando
vuelves a ese chat.

### Tareas

Todas las listas de tareas que el agente ha enviado en esta sesión, la más
reciente primero: cuándo llegó, hasta dónde llegó (◐ **En curso**, ☑
**Terminada**, ◌ **Detenida** con tareas pendientes), *N de M hechas* y sus
primeras tareas. **Tareas: Copiar lista de tareas** copia la seleccionada.

### Diff

Lo que cambió el chat abierto, archivo por archivo y fragmento por fragmento. El
cuadro de arriba elige qué comparar:

- **la rama** (primero, para un chat en un worktree): el worktree frente al
  punto donde su rama salió de su base, confirmado y sin confirmar, archivos
  nuevos incluidos;
- **Cambios del agente aún no conservados**: lo que escribió el agente y aún no
  has conservado;
- **un turno**: lo que escribió ese turno. El **Revisar** del resumen de un
  turno abre esto.

Cada archivo muestra sus recuentos `+N −M` y qué turnos lo escribieron; cada
fragmento muestra sus líneas, con los colores de sintaxis del archivo.

![El panel Diff junto a un chat terminado: agent/shelf-trim frente a master, 2 archivos, 3 fragmentos, 1 conservado; el fragmento conservado en la línea 23 de Shelf.java está plegado a su cabecera, y los fragmentos de la línea 64 de Shelf.java y la línea 43 de ShelfTest.java muestran sus líneas quitadas y añadidas](/screenshots/docs/ade-diff-pane.png "La rama de un chat en worktree frente a su base, con un fragmento conservado.")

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
`K K K` recorre la lista.

**Marcar como revisado** (`R`) en un archivo pliega sus fragmentos en todos los
ámbitos hasta que su texto vuelva a cambiar; el chat lo recuerda. **Enviar
comentarios** (`S`) envía al agente todos los comentarios de revisión abiertos
sobre los archivos del chat como un solo prompt, agrupados por archivo y línea.

| Tecla | Hace |
| --- | --- |
| K | Conserva el fragmento (en un fragmento de rama conservado: deja de conservarlo) |
| U | Deshace el fragmento |
| Alt+↓ / Alt+↑ | Fragmento siguiente / anterior, volviendo al principio en los extremos |
| Enter | Abre la primera línea cambiada del fragmento en el IDE (en una fila de archivo: el archivo) |

Las mismas acciones son **Diff: Conservar fragmento**, **Diff: Deshacer
fragmento**, **Diff: Fragmento siguiente**, **Diff: Fragmento anterior**,
**Diff: Abrir en el IDE** y **Diff: Actualizar**.

### Terminal

Un terminal en la carpeta del chat: el propio terminal del IDE, con sus
pestañas, **+** para otra shell, búsqueda, enlaces y ajustes. Cada carpeta
conserva su terminal mientras un chat trabaja en ella, así que cambiar de chat y
volver encuentra tu shell tal como la dejaste; las shells terminan cuando ya no
hay ningún chat trabajando en esa carpeta, o cuando se cierra la ventana. Cuando
todavía se ejecuta un programa en una, Editora pregunta primero, antes de cerrar
la ventana, salir, o archivar o eliminar el último chat de esa carpeta, como
hace con los terminales del IDE (Ajustes → Terminal → **Preguntar antes de
cerrar un terminal que está ejecutando un programa**). Una carpeta en otra
máquina (SSH, WSL, un contenedor) tiene allí su shell. `Alt+PgDn` o `Shift+Esc`
sale del terminal. Las teclas propias del ADE siguen funcionando mientras el
terminal tiene el teclado: los paneles laterales, los comandos de sesión, las
respuestas del plan y de la tarjeta de permiso, y **Alternar vista dividida**.
Para reservar una de ellas para la shell, añádela con un `-` delante en Ajustes
→ Terminal → **Comandos que llegan a Editora** (`-ade.toggleSplit`, o un grupo
entero: `-ade.*`). **Abrir en el IDE** muestra el propio Terminal de la ventana
del IDE en esa carpeta.

### Archivos

Un árbol de solo lectura de la carpeta sobre un visor de solo lectura del
archivo seleccionado. Los archivos que el agente cambió en este chat se marcan
con ✎, y las carpetas que contienen alguno, con •. Después de **Rebobinar hasta
aquí**, un archivo que solo cambiaron los turnos rebobinados pierde su marca.
Enter o un doble clic abren un archivo en el IDE (en la línea del cursor del
visor cuando el visor muestra ese archivo).
**Archivos: Volver a leer** vuelve a leer el árbol y el visor. `.git` se omite.

### Ejecutar

**En ejecución**, arriba, lista las aplicaciones que se ejecutan desde la
carpeta del chat: un servidor que el agente inició desde su propia shell
(`./mvnw spring-boot:run &`), un programa que una ventana del IDE ejecuta allí,
y cualquier otra cosa que escuche en un puerto con su carpeta de trabajo dentro
de la carpeta del chat. Cada fila tiene un nombre corto (*Spring Boot ·
DemoApplication*, *node server.js*), sus puertos y de dónde viene: *iniciada por
el agente*, *desde el IDE* o *fuera del ADE*. La lista se actualiza cada pocos
segundos mientras el panel se muestra, y se detiene cuando lo ocultas.

- **Abrir** abre `http://localhost:<port>` en tu navegador.
- **Registro** muestra la salida de la aplicación: la ventana Ejecutar de una
  ejecución del IDE, o el archivo al que la envió el comando del agente
  (`> app.log`, `| tee app.log`). Sin ninguna de las dos, no hay botón
  Registro.
- **Detener** termina la aplicación. Una ejecución del IDE se detiene como lo
  haría su propio botón Detener. Cualquier otro proceso solo se detiene después
  de que digas que sí; tiene unos segundos para cerrarse limpiamente y después
  se termina. Editora nunca detiene un proceso de otro usuario.

Tab recorre los botones de una fila, Enter en una fila la abre, y Shift+F10 o la
tecla Menu abren su menú. Los comandos son **Ejecutar: Abrir la aplicación en el
navegador**, **Ejecutar: Mostrar el registro de la aplicación** y **Ejecutar:
Detener la aplicación**.

En Windows, Editora no puede leer la carpeta de trabajo de otro programa, así
que solo lista un programa cuando su línea de comandos nombra la carpeta
(`java -jar C:\work\app\target\app.jar`); uno iniciado con una ruta relativa
se pasa por alto.

Debajo, la última ejecución de pruebas en la carpeta, en vivo: ◐ En curso,
✔ Superadas o ✖ Fallidas con los recuentos, y después una fila por prueba, los
fallos primero, y el fallo de la prueba seleccionada bajo la lista. Son las
ejecuciones que el agente inicia sin ninguna ventana del IDE en la carpeta.
Cuando una ventana del IDE tiene la carpeta abierta, las ejecuciones del agente
van a los Resultados de pruebas de esa ventana, y el panel lo indica. Enter abre
el código fuente de una prueba en el IDE.

### Problemas

Lo que informan los servidores de lenguaje sobre los archivos que cambió este
chat, los errores primero: *Errores 0, avisos 1, otros 0, en los archivos que
cambió este chat (1)*. Enter o un doble clic abren la línea en el IDE. Cuando
una ventana del IDE tiene la carpeta abierta, su propia ventana Problemas tiene
el informe, y el panel lo indica.

### PR

El pull request del chat, leído mediante `gh` (GitHub) o `glab` (GitLab) igual
que las ventanas de herramientas de GitHub y GitLab del IDE.

- **Aún sin pull request:** la rama del chat frente a su base (*agent/fix →
  main: adelante 3, atrás 1*), si está enviada, y **Abrir PR…**.
- **Un pull request:** su título, su estado y sus checks, la lista de checks
  (✓ superado, ✗ fallido, ○ pendiente) y los comentarios de revisión, los no
  resueltos primero. Enter o un doble clic en un comentario abren su archivo en
  su línea en el IDE. Haz clic derecho en un comentario o un check para abrirlo
  o copiarlo. **Abrir en el IDE** abre el pull request en la vista de revisión
  del IDE.

**Abrir PR…** (también **Sesión: Abrir PR…** en la paleta de comandos) redacta
el título y la descripción a partir del título del chat y de su último resumen.
Puedes editar ambos. No se envía nada hasta que confirmas. Entonces envía la
rama, abre el pull request contra la base, y el chat lo recuerda. Cuando falta
algo (ningún remoto, `gh` sin instalar, sin sesión iniciada, nada que ofrecer),
dice qué.

Cuando un chat tiene un pull request, un banner fino sobre la transcripción
muestra su estado y sus checks. **Arreglar checks** aparece cuando un check
falló. Pone en el compositor un mensaje que nombra los checks fallidos, con el
final de su log, para que lo leas, lo edites y lo envíes. Nunca lo envía. El
pull request solo se vuelve a leer mientras la ventana del ADE tiene el foco y
el chat se muestra, cada vez con menos frecuencia cuanto más tiempo pasa sin
cambios.

Cuando el pull request se fusiona, el chat se archiva, con Deshacer en la línea
de mensajes. Su worktree se queda hasta que lo quites.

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
| Chat anterior / siguiente | `agent.previousChat`, `agent.nextChat` | `Ctrl+Shift+[` / `]` | `⇧⌘[` / `]` | `C-S-[` / `]` |
| Región siguiente / anterior | `window.other`, `window.otherReverse` | `Alt+PgDn` / `Alt+PgUp` | `⌥PgDn` / `⌥PgUp` | `C-x o` / `C-x O` |
| Paleta de comandos | `palette.show` | `Ctrl+Shift+P` | `⇧⌘P` | `M-x` |
| Todas las teclas, en una lista | `help.keyboardShortcuts` | `Ctrl+/` | `⌘/` | `M-;` |
| Siguiente chat que te espera | `ade.nextWaiting` | `Ctrl+Alt+W` | `⌥⌘W` | `C-M-w` |
| Del primer al noveno chat de la lista | `ade.goToSession1` … `9` | `Ctrl+1` … `9` | `⌘1` … `9` | `C-1` … `9` |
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

En el mapa de teclado Sublime Text en Linux y Windows, el chat anterior y el
siguiente son `Ctrl+Alt+Shift+[` y `]`. La paleta del mapa de teclado IntelliJ
IDEA es `Ctrl+Shift+A`, y la de VS Code también se abre con F1. En el mapa de
teclado IntelliJ IDEA en un Mac, `⌘1` … `⌘9` siguen siendo sus ventanas de
herramientas, así que los chats son `⌃1` … `⌃9`.

En el ADE, la tecla que alterna un comentario en el editor (`Ctrl+/`, o `M-;`
en Emacs) lista en su lugar todas las teclas de la ventana: la paleta de
comandos, mostrando solo los comandos que tienen tecla. Estas teclas no hacen
nada en una ventana del IDE, donde el comando no existe: la tecla pasa a lo que
tiene el foco.
**Agente: Detener** no tiene atajo propio; Esc en el compositor detiene el turno.

Teclas dentro de una lista o un campo con el foco:

| Dónde | Teclas |
| --- | --- |
| Lista de sesiones | Enter abre, F2 renombra, Delete o Backspace archiva (elimina un chat archivado), ↑ ↓ se saltan las cabeceras, escribir va al filtro, Shift+F10 o la tecla Menu abren el menú de la fila |
| Compositor | Enter envía (pone en cola mientras hay un turno en curso), Shift+Enter añade una línea, Esc detiene, `@` menciona, `/` comandos, ↑ ↓ prompts anteriores |
| Panel Diff | K conserva, U deshace, Alt+↓ / Alt+↑ fragmento siguiente / anterior, Enter abre en el IDE |
| Transcripción | Page Up / Page Down, Ctrl+Home / Ctrl+End; Enter o Space abre una llamada a herramienta; Alt+↑ / Alt+↓ pasan a la tarjeta anterior / siguiente, la tecla Menu abre su menú, Esc la suelta; Ctrl+F (la búsqueda de tu mapa de teclado) busca en ella |
| Tarjeta de permiso | ↑ ↓ eligen, Enter responde, Esc deniega |
| Diálogo Nueva sesión | Space o Enter cambia el interruptor **Worktree propio** |

## Lo que necesita una ventana del IDE

El ADE sirve para ejecutar y revisar agentes. Para esto, usa una ventana del IDE
(**Mostrar ventana del IDE**):

- **Editar archivos tú mismo.** El panel Archivos y el panel Diff solo leen y
  conservan o deshacen; todo **Abrir en el IDE** lleva a una ventana del IDE.
- **Ajustes**, incluidos los mapas de teclado y las solicitudes siempre
  permitidas.
- **Las herramientas del agente que solo existen en una ventana.** Un chat sin
  ninguna ventana del IDE en su carpeta puede leer, buscar, editar, usar Git,
  los servidores de lenguaje, el historial local, los comentarios de revisión y
  ejecutar pruebas, pero no se le ofrece depurar, las herramientas de Spring
  Boot, las propuestas de edición ni mostrar un archivo. Abre la carpeta en una
  ventana del IDE para darle eso al agente.
- **Ejecuciones de programas y resultados de pruebas de una carpeta que tiene
  abierta una ventana del IDE.** Los resultados de pruebas del panel Ejecutar y
  el panel Problemas muestran solo lo que se ejecuta sin ventana; la sección En
  ejecución del panel Ejecutar también lista las ejecuciones propias de la
  ventana.

Las herramientas propias de Editora no necesitan ninguna ventana del IDE:
mientras el [servidor MCP](/docs/mcp) está activado, el agente de un chat las
recibe (diagnósticos, definiciones y referencias, resultados de pruebas,
historial local), y una búsqueda o pregunta que no nombra ningún archivo se
refiere a la carpeta del chat.

## Lo que aún falta

El ADE está en alfa. Esto está por llegar:

- fragmentos de rama conservados entre sesiones;
- elegir entre la carpeta del proyecto y un worktree nuevo en el propio
  compositor, y una lista de ramas para la base;
- un ajuste para que el ADE no mantenga el equipo despierto mientras un chat
  trabaja;
- la pantalla de primer inicio del diseño, con tus proyectos recientes para
  elegir.

## Solución de problemas

**No pasa nada cuando abro un chat o le envío algo.** La barra de estado dice
*La IA está desactivada, así que ningún agente puede ejecutarse*: pulsa
**Activar IA** a su lado, o activa **Activar IA** y el **Agente de IA** en
[Ajustes → IA](/docs/ai#turning-it-on) desde una ventana del IDE.

**El agente no se inició: no se confía en la carpeta.** Rechazaste la pregunta
de confianza. Abre el chat de nuevo y confía en la carpeta, o confía en ella en
[Carpetas de confianza](/docs/trusted-folders).

**El IDE dice que el chat "Ya se está ejecutando en otro sitio".** El ADE (u
otra ventana del IDE) ejecuta ese chat, y Editora lo trajo al frente en lugar de
iniciar un segundo agente. Úsalo allí, o detenlo allí primero.

**Un chat reanudado no muestra los turnos anteriores.** El chat se inició antes
de que Editora guardara registros de transcripción, y su agente no devuelve la
conversación anterior cuando un chat se reanuda. Los prompts nuevos siguen
funcionando, y el agente sigue teniendo su contexto.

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

**Los menús muestran "Alternar la lista de chats".** Es el comando de la barra
lateral, con el nombre de la lista Chats del panel del IDE; muestra y oculta la
barra lateral de sesiones.

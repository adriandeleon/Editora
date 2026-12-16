---
title: Asistencia de IA
description: "Acciones de IA puntuales y un agente de programación integrado, con la API de Anthropic, un modelo local compatible con OpenAI, el proveedor del Agente de Editora, Codex o la CLI de Claude Code. Desactivada de forma predeterminada."
source: 084558b7a2a6
---

Editora tiene IA opcional, **desactivada de forma predeterminada** y configurada por ti. Se
compone de dos partes: acciones rápidas puntuales y un agente integrado completo.
Para ejecutar varios chats de agente en paralelo, cada uno en su propio worktree,
también está el [ADE](/docs/ade), una ventana construida en torno a las sesiones de agente (alfa).

## Activarla

1. Activa **Activar IA** en **Ajustes → IA** (o `view.toggleAiEnabled`). Este
   interruptor general controla todo lo de esta página: mientras está desactivado, todas las
   funciones de IA están desactivadas, diga lo que diga su propio ajuste.
2. Activa la parte que quieras: las **Acciones de IA** (`view.toggleAi`), el **Agente
   de IA** (`view.toggleAgent`), o ambas.
3. Para las Acciones de IA, elige un [proveedor](#providers), dale una clave o un
   endpoint y pulsa **Probar conexión** en la página Acciones de IA (o ejecuta
   **IA: Probar conexión**, `ai.testConnection`). Para el agente, instala un agente
   ACP y comprueba su comando en Ajustes → Agente de IA.
4. El autocompletado en línea tiene su propio interruptor en Acciones de IA
   (`view.toggleAiCompletion`) y sigue desactivado hasta que lo actives.

### El menú IA

Mientras el interruptor general está activado, la barra de menús tiene un menú **IA**, entre Herramientas
y Ventana; desactiva la IA y el menú desaparece. Reúne lo que de otro modo está
repartido entre la paleta y los menús contextuales. Las filas que usas a diario
están en el nivel superior; el resto, un nivel más abajo:

- el **Agente de IA**: abrirlo, iniciar una sesión, ir al chat, añadir la
  selección al prompt, pedirle que corrija el problema del cursor, detenerlo;
  **Chats** reúne reanudar una sesión, la lista de chats, el chat siguiente y el
  anterior, los chats en un worktree, copiar la última respuesta, mostrar cada paso y
  el diseño de agente;
- las **Acciones de IA** sobre el código del cursor (Explicar, Revisar, Corregir, Explicar
  error, Sugerir nombre), con **Editar con IA** para las que lo cambian
  (Reescribir, Simplificar, Convertir, Añadir tipos, Añadir documentación, Generar pruebas) y
  **Generar con IA** para las que escriben algo en otro sitio: un mensaje de
  commit, la descripción de una pull request, una regex, un comando de shell;
- **Revisar con el agente** (Revisar cambios, Desde la última revisión, Sin confirmar,
  Rama y Enviar comentarios de revisión al agente), **Cambios del agente en el archivo** y
  **Revertir turno**, para lo que cambió un agente;
- el interruptor general de la IA y tres submenús de ajustes, cada uno con el interruptor de su parte
  arriba: los del agente, los del proveedor de las Acciones de IA (con el autocompletado
  en línea), y el **Servidor MCP** y la conexión de Claude Code que usan los agentes
  externos.

Una fila cuya parte está desactivada aparece en gris, y su descripción emergente nombra el interruptor que
la activa.

![Ajustes en la página IA: el interruptor general Activar IA activado, con su descripción, y las páginas Agente de IA y Acciones de IA bajo IA en la barra lateral](/screenshots/docs/settings-ai.png "Ajustes → IA: el interruptor general de todas las funciones de IA.")

## Acciones de IA

Estas llaman directamente al modelo (en streaming) y se activan en **Ajustes → Acciones
de IA**:

| Acción | Comando |
| --- | --- |
| Generar un mensaje de commit a partir del diff preparado | `ai.generateCommitMessage` |
| Explicar la selección (en un búfer Markdown nuevo) | `ai.explainSelection` |
| Reescribir la selección según una instrucción (se puede deshacer) | `ai.rewriteSelection` |
| Corregir la selección, o el problema bajo el cursor, a partir de los diagnósticos del servidor de lenguaje (se puede deshacer) | `ai.fixSelection` |
| Simplificar la selección sin cambiar lo que hace (se puede deshacer) | `ai.simplifySelection` |
| Añadir anotaciones de tipo, sugerencias de tipo o anotaciones de nulabilidad (se puede deshacer) | `ai.addTypes` |
| Convertir la selección: estilo funcional, bucles simples, async/await, JSON, YAML o un destino que escribas (se puede deshacer) | `ai.convertSelection` |
| Escribir el comentario de documentación de la selección e insertarlo (se puede deshacer) | `ai.addDocs` |
| Escribir pruebas unitarias para la selección en una pestaña nueva | `ai.generateTests` |
| Revisar la selección en busca de errores (en un búfer Markdown nuevo) | `ai.reviewSelection` |
| Explicar el problema bajo el cursor, o un error o una traza seleccionados | `ai.explainError` |
| Sugerir nombres para el símbolo bajo el cursor y después renombrarlo | `ai.suggestName` |
| Escribir una expresión regular a partir de una descripción, en la barra de búsqueda | `ai.regexFromDescription` |
| Escribir un comando de shell a partir de una descripción, en el prompt del terminal | `ai.shellCommandFromDescription` |
| Escribir la descripción de una pull request a partir del diff de la rama | `ai.generatePrDescription` |
| Detener la generación en curso | `ai.cancel` |
| Probar la conexión con el proveedor | `ai.testConnection` |

**Reescribir selección** y **Generar mensaje de commit** ponen el texto del modelo en
tu trabajo, así que solo aplican una respuesta cuando está **completa**. Una respuesta que se
cortó en el límite de salida del modelo, terminó porque se cerró la conexión, llegó
vacía o fue rechazada se descarta, y la barra de estado dice cuál fue el caso. Una
reescritura también se descarta si el texto seleccionado cambió mientras se generaba
la respuesta. Explicar
escribe en un búfer propio, así que una explicación parcial se conserva y se marca como
incompleta.

Reescribir rechaza una selección de más de 120.000 caracteres en lugar de enviar
una parte, porque la respuesta sustituye a toda la selección. Corregir, Simplificar, Añadir
tipos y Convertir son Reescribir con una instrucción integrada, así que las mismas reglas
se les aplican.

La barra flotante sobre una selección tiene **Explicar** y **Reescribir**, y un menú
**Más** con el resto. El submenú **Acciones de IA** del menú contextual del editor
las enumera todas. Las acciones que cambian el texto se dejan fuera en un búfer de
solo lectura.

- **Corregir** sin selección toma las líneas del problema bajo el cursor. Le
  pasa al modelo los mensajes del servidor de lenguaje para esas líneas; sin
  servidor, le pide al modelo que encuentre los errores por sí mismo. También es la última fila de
  las correcciones rápidas (**Alt+Enter**, o la bombilla) en una línea con un problema,
  y la bombilla aparece en esa línea aunque el servidor no tenga ninguna corrección
  propia. Al pasar el puntero sobre un problema se muestran los enlaces **Corregir con IA** y **Explicar** bajo su
  mensaje; la descripción emergente se mantiene mientras el puntero se mueve sobre ella.
- **Añadir documentación** escribe el comentario de documentación que usa el lenguaje (Javadoc, JSDoc, KDoc,
  `///`, etc.) y lo inserta encima de la primera línea de la selección, con su
  indentación. En Python el docstring va dentro de la definición, bajo su
  primera línea.
- **Generar pruebas** abre una pestaña nueva sin guardar con el nombre del archivo de prueba
  (`FooTest.java`, `test_foo.py`, `foo.test.ts`, `foo_test.go`). Guárdala donde
  vivan tus pruebas.
- **Sugerir nombre** ofrece cinco nombres en un selector. El que elijas va al
  diálogo **Renombrar símbolo** del servidor de lenguaje, de modo que cambian todos sus usos. Donde ningún servidor
  puede renombrar, el nombre se copia al portapapeles.
- **Regex a partir de una descripción** (también el botón de IA al final de las opciones de la
  barra de búsqueda) pone el patrón en la barra de búsqueda con las expresiones regulares activadas. Un patrón que no compila se copia al portapapeles
  en su lugar, y la barra de estado lo indica.
- **Comando de shell a partir de una descripción** (también el botón de IA junto al
  **+** del terminal, y el menú contextual del terminal) escribe el comando en
  el prompt del terminal pero no lo ejecuta; revísalo y pulsa **Enter**. Si no hay ningún terminal
  listo, abre uno y pone el comando en el portapapeles.
- **Escribir descripción de la pull request** abre **Crear pull request** con la
  descripción en redacción. En ese formulario, **Escribir con IA** bajo
  *Descripción* hace lo mismo en cualquier momento. Sustituye lo que contiene el cuadro
  de descripción.

La parte superior de la página **Acciones de IA** tiene una píldora de estado que muestra si el
proveedor responde: *Conectado* en verde, o *No funciona* en rojo con el motivo.
Abrir Ajustes no envía ninguna petición. Editora solo comprueba mientras se muestra la página Acciones de IA,
con una petición mínima, y vuelve a mostrar un resultado de los últimos tres
minutos en lugar de preguntar dos veces. **Probar conexión**, junto a la píldora,
siempre vuelve a comprobar. Mientras **Activar IA** o **Acciones de IA** está desactivado, la píldora está
gris y nombra el interruptor desactivado, las filas de la página aparecen en gris y una nota
dice qué interruptor activar.

También hay **autocompletado en línea**: tras una pausa al escribir, aparece en el cursor una
sugerencia fantasma atenuada de una línea, y **Tab** la acepta. Usa su propio modelo
rápido (por defecto `claude-haiku-4-5`), distinto del modelo de las acciones (por defecto
`claude-opus-4-8`).

## Agente de IA

El **Agente de IA** es un chat con un agente de programación integrado mediante el
[Agent Client Protocol](https://agentclientprotocol.com) (ACP). El predeterminado es
el adaptador `claude-agent-acp` de Claude Code, pero funciona cualquier agente ACP
(Ajustes → Agente de IA). El agente es una **herramienta externa que instalas tú, nunca
incluida**. Cada cliente tiene una tarjeta con su comando y una línea que dice si
está presente, por ejemplo *claude-agent-acp: encontrado (/usr/local/bin/claude-agent-acp)*
o *gemini: no encontrado*; la tarjeta del cliente en uso lleva la marca **En uso**.

Elige un cliente en la lista **Cliente de agente activo**. Ocho son herramientas externas
con tarjetas propias, donde el campo de comando sustituye al comando predeterminado;
el noveno, el [Agente de Editora](#editora-agent), está integrado.

| Cliente | Comando predeterminado |
| --- | --- |
| Claude Code | `claude-agent-acp` (el adaptador ACP: `npm install -g @agentclientprotocol/claude-agent-acp`) |
| Claude Code CLI (tu plan de Claude) | `claude`, el propio programa oficial: consulta [Claude Code CLI](#claude-code-cli) |
| Gemini CLI | `gemini --acp` |
| GitHub Copilot CLI | `copilot --acp` |
| Codex CLI | `codex-acp` (el adaptador ACP: `npm install -g @agentclientprotocol/codex-acp @openai/codex`, y después `codex login`) |
| Qwen Code | `qwen --acp` |
| OpenCode | `opencode acp` |
| LM Studio / Bionic (OpenCode) | `opencode acp`, apuntando al modelo y al endpoint de API local configurados para LM Studio / Bionic en la página Acciones de IA |
| Agente de Editora | ninguno: se ejecuta dentro de Editora |

El adaptador de Claude Code cambió de nombre, y Editora solo ejecuta el comando nuevo, `claude-agent-acp`. El anterior, `claude-code-acp`, ya no recibe actualizaciones ni se ejecuta en su lugar: si un chat dice que no pudo iniciar el adaptador de Claude Code, instala el paquete indicado arriba.

- Mientras el [servidor MCP](/docs/mcp) está activado, cada sesión nueva también recibe
  **las herramientas propias de Editora**: tus archivos abiertos, ediciones que puedes deshacer o aprobar,
  diagnósticos, búsqueda, definiciones y referencias, comentarios de revisión, resultados de
  pruebas y estado de depuración. El agente inicia el `editora mcp` de Editora para ellas,
  y te pregunta antes de cada acción como con sus otras herramientas. **Ajustes → Agente
  de IA → Dar al agente las herramientas de Editora** lo desactiva; se aplica a la
  siguiente sesión. Los chats del [ADE](/docs/ade) también las reciben, sin ninguna
  ventana de IDE abierta.
- Sus lecturas de archivos ven el texto **sin guardar** de tus búferes abiertos.
- Sus ediciones en archivos abiertos se aplican como **ediciones del búfer que se pueden deshacer** y que tú revisas y
  guardas.
- Una escritura en un archivo que **no está abierto** va al disco. El texto anterior del archivo
  se guarda antes en el [historial local](/docs/local-history)
  (una fila llamada *Antes de una edición del agente de IA*), y la escritura se rechaza si no se puede hacer
  esa copia. Con el Historial local desactivado, la escritura se hace sin copia.
  El archivo conserva su codificación, su marca de orden de bytes y sus finales de línea.
- **No puede reemplazar texto que no ha visto**. Una escritura se rechaza cuando el archivo
  o el búfer cambió desde la última vez que el agente lo leyó, incluido texto que escribiste
  mientras tanto; al agente se le pide que vuelva a leer el archivo.
- Una acción que necesita permiso se pregunta en la transcripción, como una tarjeta
  ámbar: lo que el agente quiere hacer y, para un cambio en un archivo, sus primeras líneas
  (**Mostrar el cambio completo** muestra el resto). Elige cuánto dura la respuesta:
  **Permitir una vez**, **Permitir en esta sesión** (hasta que termine la sesión del
  agente; los demás chats siguen preguntando) o **Permitir siempre en este proyecto**. Una
  línea de la tarjeta dice qué cubre una respuesta recordada: para un comando, el programa y
  su subcomando (*comandos que empiezan por «git status»*, nunca `git push`); para un
  cambio, los cambios en archivos de este proyecto. Un comando que ejecuta un shell o un
  intérprete, o que encadena, usa tuberías, redirige o sustituye, se recuerda para ese
  texto exacto y solo durante la sesión. Un cambio fuera del proyecto o en los ajustes
  propios de Editora se pregunta cada vez. Rechazar, o **Esc**, lo deniega esta vez; una
  denegación nunca se recuerda salvo que elijas la respuesta «nunca» del propio agente.
- Tab llega a las respuestas de la tarjeta; **↑** y **↓** se mueven entre ellas, **Enter**
  responde y **Esc** deniega. Desde cualquier sitio, **Agente: Permitir**
  (`agent.permission.allow`), **Agente: Permitir en esta sesión**
  (`agent.permission.allowAlways`) y **Agente: Rechazar**
  (`agent.permission.reject`) la responden; «Siempre» solo se elige en la tarjeta. La
  tarjeta nunca toma el foco del teclado, así que lo que escribes en el editor se queda
  allí, y durante un momento después de que aparezca los clics, las teclas y los comandos
  no la responden. Una petición aún abierta cuando el turno termina se cierra sin
  respuesta. La barra de estado indica cuándo hay una esperando.
- **Ajustes → Agente de IA → Solicitudes siempre permitidas** muestra cada respuesta
  «Permitir siempre en este proyecto» con su proyecto; **Quitar** (o el menú contextual de
  la fila) retira una, y el agente vuelve a preguntar.
- En una carpeta de proyecto en la que no has confiado, el primer prompt te pide
  que confíes antes en la carpeta, como hacen los servidores de lenguaje y las compilaciones: un agente puede cargar
  los ajustes propios de la carpeta al arrancar (Claude Code ejecuta los hooks de su
  `.claude/settings.json`). No se inicia nada si lo rechazas.
- Trabaja en el proyecto abierto en su propia ventana: esa carpeta es donde se
  ejecuta, y sus lecturas y escrituras de archivos se limitan a ella. Sin proyecto,
  la carpeta es la del archivo activo. Sin ninguno de los dos, el agente recibe una carpeta nueva
  y vacía propia, que solo tú puedes abrir y que se elimina cuando
  termina la sesión; nunca se inicia en tu carpeta personal. Nunca puede
  tocar la configuración propia de Editora ni los metadatos del control de versiones como
  `.git/`, y puede leer pero no escribir la carpeta `.editora/` propia del proyecto
  (sus comandos de servidores de lenguaje, las configuraciones de ejecución compartidas y las revisiones).
- Cuando cambia el proyecto de la ventana (por ejemplo, si se desactivan los proyectos),
  la sesión termina y el panel lo indica. El siguiente prompt inicia una sesión nueva
  en la carpeta nueva, preguntando antes si esa carpeta no es de confianza.
- En un [archivo grande sin deshacer](/docs/undo-history#files-without-undo), una
  edición del agente va precedida de una copia en el Historial local, o se rechaza cuando no se puede
  hacer ninguna.
- Las respuestas aparecen a medida que llegan. Las imágenes remotas de una respuesta no se cargan; en su lugar
  se muestran el texto alternativo y la URL.
- Cada prompt inicia un turno, marcado **Tú**, con el archivo y la línea que el editor
  envió con él debajo.
- Cada llamada a una herramienta que hace el agente es una tarjeta de una línea: un icono de su tipo
  (leer, buscar, editar, ejecutar, descargar), su título y su estado, que cambia
  mientras se ejecuta y termina con ✓ o ✗ y lo que tardó. Haz clic en la tarjeta, o
  pulsa Enter o Space sobre ella, para abrirla: enumera los archivos que tocó la llamada,
  cada uno con un enlace al archivo en su línea, y lo que devolvió la llamada. Una llamada que
  falló se abre sola. Una llamada que sigue en marcha cuando termina el turno se marca como
  detenida.
- Lo que el agente piensa antes de responder (los modelos que envían su razonamiento,
  como el reasoner de DeepSeek) es una línea cerrada, *Pensando…* mientras llega
  y *Pensó durante 4 s* después. Ábrela para leerlo.
- La transcripción sigue el texto más reciente a medida que llega. Solo desplazarte hacia arriba
  tú mismo (la rueda del ratón, la barra de desplazamiento o Page Up) lo detiene: entonces se queda
  donde estás leyendo, e **Ir a lo último**, desplazarte de nuevo hasta el final o
  enviar un prompt vuelve a seguir el final.
- Una llamada que cambia archivos muestra el cambio: la cabecera de su tarjeta dice cuántas
  líneas añadió y quitó y, para el Agente de Editora, los errores y
  advertencias que el servidor de lenguaje informa después en esos archivos (*Sin problemas*,
  *2 errores*). Abre la tarjeta para ver las primeras líneas cambiadas de cada archivo.
- Un turno que cambió archivos termina con una barra: cuántos archivos, las líneas añadidas
  y quitadas, un enlace a cada archivo, **Revisar** (los archivos antes del turno
  frente a ahora, en una pestaña de diff) y **Deshacer** (los devuelve a como estaban, tras preguntar).
- Sobre el prompt, unos chips muestran lo que va con él. El primero nombra el archivo y la
  línea (o las líneas seleccionadas) que el editor envía como contexto; su × deja el
  contexto fuera solo del siguiente prompt. **@ Añadir contexto**, o escribir `@`, abre
  una lista para adjuntar más: la selección, los problemas del archivo activo o de
  todos los archivos abiertos, los cambios de Git frente a `HEAD`, y archivos y
  símbolos del proyecto del [índice del proyecto](/docs/code-navigation#go-to-symbol-in-project). Up y Down se mueven por la lista,
  Enter o Tab adjunta, Esc la cierra. Un archivo o un símbolo se envía como un enlace
  que el agente lee; la selección, los problemas y los cambios de Git se envían como texto.
- **📎 Adjuntar archivos** añade al prompt archivos de cualquier lugar del disco; también
  puedes soltar archivos sobre el panel, o pegarlos (o una captura de pantalla) en el
  prompt. Una imagen aparece como miniatura sobre el prompt (haz clic en ella para verla entera; × la quita); cualquier otro archivo, como un chip. Un archivo de texto va con el prompt como su texto
  (hasta 256 KB); una imagen (PNG, JPEG, GIF, WebP, hasta 5 MB) va como imagen
  a un agente que lee imágenes, como Claude Code. Un archivo demasiado
  grande, que no es de texto, o una imagen para un agente que no lee imágenes (los
  modelos de DeepSeek del Agente de Editora no las leen) no se envía, y la transcripción
  lo indica. Una captura de pantalla pegada se guarda en un archivo temporal privado, que se elimina
  cuando Editora se cierra.
- Escribir `/` al principio del prompt lista comandos: `/new`, `/model`,
  `/mode`, `/agent`, `/history`, `/review`, `/undo`, `/copy` y los comandos
  que ofrece el agente (el comando propio de un agente se escribe para que lo envíes).
- Up al principio del prompt recupera los prompts que enviaste en este chat
  (también los de un chat reabierto); Down al final avanza de nuevo, hasta lo que
  estabas escribiendo.
- Detén un turno (Esc, **Detener** o **Agente: Detener**) y su prompt vuelve al
  cuadro de redacción, con lo que tenía adjunto, para que puedas cambiarlo y volver a enviarlo.
  No sustituye algo que hayas empezado a escribir. Un prompt que no se pudo
  enviar (la carpeta no es de confianza, o el agente está desactivado) vuelve de la
  misma forma.
- El prompt sigue las teclas de edición de tu mapa de teclado, como los demás prompts: con el
  mapa de teclado de Emacs, C-a, C-e, C-f, C-b, M-f, M-b, C-d, C-k, M-d, C-y y el resto.
  C-n y C-p se mueven por la lista de @ y / y recorren los prompts que enviaste, como hacen Down
  y Up; C-g cierra la lista; C-y pega archivos o una imagen como hace Ctrl+V.
- Un prompt enviado mientras se ejecuta un turno espera como un chip **Siguiente:** y se envía cuando
  el turno termina; su × lo descarta. Envía más y cada uno espera con un chip
  propio: van de uno en uno, un turno cada uno, en el orden en que los enviaste.
- Backspace en un prompt vacío quita el último chip adjunto. Tab llega a
  todos los botones del cuadro de redacción (las × de los chips, **@ Añadir contexto**, **📎 Adjuntar
  archivos**) y, en la transcripción, al **Copiar** de una respuesta y al **Insertar** y
  **Pestaña nueva** de un bloque de código, que se muestran mientras el teclado está sobre ellos.
- En un acople estrecho, el modelo y lo que ha consumido la sesión pasan a una fila
  propia bajo los botones.
- La cabecera muestra el título de la sesión (su primer prompt). Bajo el prompt
  están el modo, el modelo, lo que la sesión ha consumido y costado, y una barra de
  cuánto está lleno el contexto del modelo (ámbar a partir del 70 %, rojo a partir del 90 %).
- Un bloque de código de una respuesta tiene **Insertar** (pone el código en el cursor del
  editor activo, sustituyendo la selección, como una sola edición que se puede deshacer) y **Pestaña
  nueva** (lo abre en una pestaña nueva sin guardar, resaltado según su lenguaje) junto a
  su botón Copiar.
- Mientras se ejecuta un turno, la barra de estado dice lo que está haciendo el agente (*Agente:
  Read Foo.java*); se pone ámbar mientras el agente espera tu respuesta.
  Haz clic en ella para mostrar el panel.
- Al agente se le puede preguntar desde donde está el problema: **Corregir con el Agente de IA** en una
  fila de la ventana Problemas, **Agente: Corregir problema en el cursor**
  (`agent.fixProblemAtCaret`) en el editor, y **Preguntar al Agente de IA por este
  fallo** en una prueba fallida de Resultados de pruebas (envía el fallo y la
  traza). El panel se abre y el prompt se envía, o espera al
  turno en curso. **Corregir con el agente** en un comentario de revisión espera de la misma forma.
- Mientras está vacío, el panel ofrece formas de empezar con el archivo activo
  y el proyecto (explicar el archivo, corregir sus problemas, revisar tus cambios sin
  confirmar). Cuando el Agente de Editora no tiene clave de API, ofrece **Configurar**
  en su lugar, que abre su página de Ajustes.
- Un turno que falla termina con el error y **Reintentar**, que vuelve a enviar el mismo
  prompt y los mismos adjuntos.
- Señala un prompt o una respuesta (o llega a él con Tab) para mostrar la fila que hay
  debajo: cuándo se envió (señala la hora para ver la fecha completa), **Copiar**, y
  **Editar en el cuadro de mensaje** en un prompt (pone su texto en el prompt, tras lo que
  hayas escrito, para cambiarlo y enviarlo de nuevo) o **Abrir en una pestaña nueva** en
  una respuesta (su Markdown en una pestaña nueva sin guardar). Un mensaje enviado hoy
  muestra solo la hora; uno más antiguo muestra también la fecha, y un chat que su agente
  volvió a reproducir no muestra horas. También puedes hacer clic derecho en una respuesta
  o en un prompt y elegir **Copiar**. Una respuesta se copia como Markdown. **Agente:
  Copiar última respuesta** (`agent.copyLastAnswer`) copia la última respuesta desde el
  teclado.
- La transcripción tiene límites: una entrada contiene hasta 200.000 caracteres (un resultado de
  herramienta más largo conserva su principio y dice cuánto se cortó), y toda la
  transcripción hasta 1.000.000 de caracteres o 2.000 entradas; las más antiguas se van
  primero.

### Claude Code CLI

**Claude Code CLI (tu plan de Claude)** maneja directamente el programa oficial `claude`,
sin ningún adaptador que instalar. Los chats usan el plan de Claude con el que ha iniciado sesión `claude`
(Pro, Max o un puesto de Team o Enterprise), como hace Claude Code
en un terminal.

- Instala Claude Code desde [claude.com/claude-code](https://claude.com/claude-code)
  e inicia sesión una vez en un terminal con `claude auth login`. Editora nunca lee las
  credenciales de Claude Code; inicia `claude` y deja que inicie sesión por sí mismo.
- Para que un chat se cobre a tu plan, Editora inicia `claude` sin ninguna
  variable de entorno `ANTHROPIC_` (una clave de API, un token u otro endpoint
  que hayas definido para otras herramientas).
- Un comando en blanco busca `claude` en el `PATH` y donde lo ponen sus instaladores
  (`~/.local/bin`, `~/.claude/local`, Homebrew, la carpeta global de npm, y en
  Windows `claude.exe` o el `claude.cmd` de npm), así que un Editora iniciado desde el
  Dock o el menú Inicio también lo encuentra. Pon en el comando de la tarjeta una ruta para usar
  otro; las palabras que siguen al programa se le pasan.
- Si `claude` falta o no ha iniciado sesión, el chat lo dice y qué hacer.
  La fila del agente del [Doctor](/docs/doctor) busca `claude` de la misma forma y dice
  si ha iniciado sesión.
- Las imágenes que adjuntas a un mensaje (PNG, JPEG, GIF o WebP) se envían a Claude
  Code como imágenes; otro tipo de imagen se nombra por su ruta.
- Claude Code ejecuta sus propias herramientas (leer y editar archivos, ejecutar comandos,
  buscar) y las herramientas de Editora como servidor MCP, como se ha descrito arriba. Mientras
  tiene las herramientas de Editora, unas pocas líneas añadidas a su prompt de sistema le piden
  que las prefiera donde funcionan mejor que las suyas: diagnósticos tras una edición,
  definiciones y referencias en lugar de buscar en el texto, la última ejecución de pruebas,
  el historial local. Aun así puede usar las suyas. **Ajustes → Agente de IA → Pedir al
  agente que prefiera las herramientas de Editora** lo desactiva; a los demás agentes no se
  les pide. La lista **Modo**
  es la de Claude Code: **Preguntar** pregunta antes de cada cambio y comando, **Editar**
  cambia archivos sin preguntar pero pregunta antes de los comandos, **Plan** solo mira;
  aprobar un plan cambia a Preguntar. **Auto** es el modo Auto de Claude Code
  Desktop: Claude Code toma él mismo las decisiones de permisos, comprobando el riesgo de cada
  acción. Donde tu plan o el modelo elegido no tiene Auto, Claude
  Code se queda en otro modo o vuelve a él, y la lista Modo muestra el modo en el que
  se ejecuta. La lista **Modelo** es la que Claude Code ofrece a tu plan.
- Cada permiso que pide Claude Code es la tarjeta de permiso habitual, con el
  diff de una edición y su menú de alcance; no se escribe nada en tus ajustes de Claude
  Code. Donde la tarjeta no tiene menú de alcance, **Permitir en este chat** conserva la
  regla propia de Claude Code solo para este chat, y el botón nombra las reglas
  que conserva (por ejemplo **Permitir en este chat: Bash(git log:\*)**); solo se conservan las reglas
  que permiten una herramienta, nunca una carpeta añadida ni un cambio de modo.
- Claude Code escribe los archivos él mismo en lugar de hacerlo a través de los búferes de Editora. Antes de
  que cambie un archivo, en cualquier modo, Editora guarda una copia en el
  [historial local](/docs/local-history) y añade el archivo a los cambios del
  turno, para que [Revisar](#reviewing-what-an-agent-changed) y Revertir lo vean. El
  cambio se rechaza si no se puede hacer esa copia, si el búfer del archivo tiene
  cambios sin guardar (guárdalos o reviértelos antes) o si el archivo es configuración de
  Editora, metadatos del control de versiones o la carpeta `.editora` de un proyecto.
  Un comando que ejecuta Claude Code sí puede cambiar archivos sin copia. Cuando
  Claude Code ha cambiado un archivo que está abierto sin cambios sin guardar, su pestaña
  muestra el texto nuevo al momento.
- **Detener** interrumpe Claude Code; si no se detiene en unos segundos, se
  termina, y el siguiente mensaje retoma el chat. Reabrir un chat desde
  **Chats** reanuda la propia sesión de Claude Code y muestra el chat como estaba.
  Editora guarda lo que mostró cada chat (tus prompts, con los adjuntos nombrados
  pero no copiados, las respuestas y las tarjetas de herramientas) en tu carpeta de
  configuración, legible solo por ti; se conservan los 40 chats más recientes, y **Eliminar…**
  borra la copia de un chat.

### Agente de Editora

El **Agente de Editora** es el agente propio de Editora. Se ejecuta dentro del editor, sin
nada que instalar, y habla con un proveedor de modelos que eliges en su tarjeta en
**Ajustes → Agente de IA**, con su propia clave y su propio modelo, distintos de los de las Acciones de IA.
Cada proveedor conserva su propia clave, así que cambiar de proveedor nunca envía la clave de un
proveedor a otro:

| Proveedor | Endpoint | Clave |
| --- | --- | --- |
| DeepSeek (el predeterminado) | `https://api.deepseek.com/chat/completions` | necesaria |
| OpenRouter | `https://openrouter.ai/api/v1/chat/completions` | necesaria |
| LM Studio / Bionic | `http://127.0.0.1:1234/v1/chat/completions` | opcional |
| Personalizado | cualquier URL de chat completions compatible con OpenAI; una URL de servidor o una base `/v1` se completa | opcional |

- Cada prompt lleva una breve descripción de lo que estás mirando: el
  archivo activo, la línea del cursor y el método o la clase que la rodea, la
  selección, los archivos abiertos y dónde se detuvo un depurador en pausa. Así, «¿qué hace
  esto?» funciona sin pegar código. **Incluir contexto del editor en los prompts**
  también lo desactiva.
- **Recorre el proyecto como lo harías tú en el editor:** el **esquema**
  de un archivo, el código fuente de un símbolo (**read_symbol**), la **definición**,
  las **referencias** y la **documentación emergente** del servidor de lenguaje, los **símbolos del espacio de
  trabajo** y, para el resto, **read_file**, **search**, **list_files**,
  **diagnostics** y **git status**. Cada llamada es una fila en el panel.
- **Cambia el código** con **edit_file** (texto exacto, reemplazado una vez salvo que
  pida todas las apariciones), **write_file** (un archivo nuevo, o uno corto
  entero) y **rename_symbol** (el renombrado del servidor de lenguaje, en varios archivos;
  **LSP: Deshacer la última refactorización** lo revierte). Sus ediciones siguen las reglas de arriba para
  todos los agentes: un archivo abierto recibe una edición sin guardar que se puede deshacer, un archivo que no está
  abierto se escribe tras una copia en el Historial local, y nada que no haya leído se
  sobrescribe. Tras cada edición recibe los **errores y advertencias del
  servidor de lenguaje** del archivo, así que corrige lo que rompió sin compilar.
- **Actúa sobre el editor:** **show_file** trae un archivo al frente en una línea,
  para mostrarte de qué está hablando; **list_commands** y **run_command**
  encuentran y ejecutan los comandos propios de Editora (compilar, ejecutar, probar, formatear, una ventana
  de herramientas), como lo harías desde la paleta; **open_project** abre una carpeta como
  proyecto en una ventana propia, dejando este chat donde está. Ejecutar un
  comando o abrir un proyecto siempre pregunta antes, en todos los modos, con **Permitir
  en este chat** para ese comando; el modo Plan no los ofrece. Nunca
  ejecuta comandos que terminarían el chat (salir, reiniciar, cerrar o cambiar el
  proyecto), que manejen el Agente de IA o los interruptores de IA, o que cambien un ajuste de complementos, de confianza
  o de seguridad.
- **Ejecuta y prueba:** **run_tests** ejecuta la prueba de una línea, una clase de prueba
  entera o todas las pruebas del proyecto con el ejecutor de pruebas propio de Editora, así que la
  ejecución aparece en la ventana **Resultados de pruebas**, y recibe cada fallo con su
  mensaje, su traza y su ubicación; **test_results** lee la última ejecución, tuya
  o suya. **run_shell** ejecuta una línea de comandos (una compilación, un script, `git`) en
  la carpeta del proyecto y recibe su código de salida y su salida; una salida larga conserva su
  principio y su final. Ambas preguntan antes, en todos los modos, y el modo Plan no las
  ofrece. **Permitir en esta sesión** o **Permitir siempre en este proyecto** en un
  comando cubre solo el mismo programa y subcomando (permitir `git status` no permite
  `git push`). Un comando cuya segunda palabra no es un subcomando simple (una opción,
  como en `git --no-pager log`, o una ruta), uno que ejecuta un shell, un intérprete,
  otro comando u otra máquina (`bash`, `sh`, `python`, `node`, `env`, `xargs`, `sudo`,
  `ssh` y similares), uno cuyo subcomando ejecuta lo que le sigue (`npm exec`,
  `uv run`, `docker run`) o prepara lo que se ejecutará después (`git config`), y uno
  que encadena, usa tuberías o redirige se permiten solo para ese texto exacto, y solo
  durante la sesión.
  Antes de que se ejecute cualquiera de los dos, se guardan los archivos que editó el agente, para que la ejecución vea sus
  cambios. **Detener** termina un comando en ejecución (y lo que haya iniciado) o una ejecución de pruebas.
  En un proyecto SSH, WSL o de contenedor, run_shell se ejecuta en ese host,
  distribución o contenedor (cuando la ejecución de comandos allí está activada y
  permitida para él), y Detener también termina el comando allí.
- **Depura la prueba que falla:** **debug_test** ejecuta una prueba (o su clase)
  con el depurador de Editora y los puntos de interrupción que elige, y recibe
  dónde se detuvo la prueba: la pila de llamadas y las variables del marco en pausa.
  Desde ahí, **evaluate** evalúa una expresión en ese marco, y están **debug_step**
  (continuar, por encima, hacia dentro, hacia fuera), **debug_state** y **debug_stop**. La
  sesión es la de la propia ventana Depurar, así que puedes observarla o tomar el control, y
  los puntos de interrupción que puso se quedan en el margen. Iniciar una depuración y
  evaluar (que puede ejecutar código) preguntan antes; **Permitir en este chat** en una
  evaluación cubre solo esa misma expresión. El modo Plan solo lee el estado.
  **breakpoints** lista, pone y quita tus puntos de interrupción, así que puede dejarte
  uno o quitar los suyos. En una sesión del [ADE](/docs/ade#the-agent-debugs-a-test)
  sin ninguna ventana del IDE en su carpeta, es el propio depurador de la carpeta el que
  ejecuta la prueba.
- **Conoce los proyectos Spring Boot:** **spring_mappings** encuentra el manejador de
  una URL, **spring_beans** muestra cómo se conectan los beans (y una inyección a la que ningún
  bean responde), y **spring_live** lee los mappings, los beans o el
  entorno de la aplicación en ejecución. Las tres solo leen; consulta
  [Spring Boot](/docs/spring-boot#for-agents-spring_beans-spring_mappings-spring_live).
- **Responde en el editor, no solo en el chat:** **add_review_comment**
  deja un comentario en unas líneas, en el margen y en la ventana Comentarios de revisión, para que lo
  respondas y lo resuelvas como cualquier comentario de revisión (también puede listar, responder y
  resolver hilos); **propose_edit** muestra un cambio como diff para que lo aceptes
  o lo rechaces, y nada cambia salvo que lo aceptes; **show_on_map** te guía
  por los lugares de los que trata su respuesta en el Mapa del proyecto, una tarjeta por parada
  con su nota al lado, que se recorren con la barra de recorrido (un recorrido sin guardar y
  de solo lectura: no se escribe nada en el proyecto). Ninguna de ellas cambia un archivo
  por sí misma, así que el modo Plan las conserva.
- **Modos**, en la lista de modos del panel: **Editar** (el predeterminado) cambia archivos
  sin preguntar; **Preguntar** pregunta antes de cada cambio, con **Permitir en este
  chat** para dejar de preguntar; **Plan** solo mira y describe cambios.
- Las consultas al servidor de lenguaje abren el archivo en una **pestaña en segundo plano**, nunca en tu
  pestaña activa, y esas pestañas se cierran cuando termina el turno (una pestaña que cambiaste o
  a la que cambiaste mientras tanto se queda). Todas las rutas se quedan dentro de la carpeta del proyecto,
  y las lecturas de archivos ven tu texto sin guardar.
- Un turno se detiene tras 40 peticiones al modelo, cuando la misma llamada a una herramienta falla tres
  veces, o cuando hace exactamente la misma llamada cinco veces (a partir de la tercera se le
  dice que ya tiene esa respuesta), y lo indica; tu siguiente mensaje le deja
  continuar.
- **Los secretos se quedan en tu equipo.** Antes de que nada vaya al modelo, cada
  resultado de herramienta (un archivo que leyó, la salida de un comando, resultados de búsqueda), el contexto
  del editor y los archivos adjuntos se analizan, y los secretos que contienen se sustituyen por
  `[REDACTED:<kind>]`: claves y tokens conocidos (nube, GitHub, GitLab, proveedores
  de IA, Slack, Stripe, Google, JWT), claves privadas (bloques enteros, y la
  parte de una que muestren un rango de líneas, la salida recortada de un comando largo o un resultado de búsqueda),
  contraseñas en
  URL, valores asignados a nombres como `password`, `token` o `api_key` en
  archivos de configuración y `.env` (no marcadores como `${API_KEY}` o
  `changeme`), las propias claves de API de Editora y los valores de tus variables de
  entorno cuyos nombres indican que son secretos. Al agente se le dice que se ocultaron valores, y una
  escritura que volvería a poner un marcador en un archivo se rechaza, así que un secreto real
  nunca se sobrescribe con él. Lo que escribes tú se envía tal como lo
  escribiste. Las filas de herramientas del panel muestran lo que vio el modelo.
- **Aguanta un mal momento del proveedor.** Un límite de peticiones, un servidor sobrecargado
  o con fallos o una conexión cortada se reintenta hasta tres veces más,
  esperando 1, 2 y después 4 segundos (o lo que pida el proveedor, como máximo
  30), y se muestra como un pensamiento; nunca una vez que se ha mostrado parte de la respuesta. Cuando
  el chat ya no cabe en el contexto del modelo, se compacta (ver
  más abajo) y el paso se vuelve a enviar; cuando un solo turno largo lo llena, también se descartan
  los resultados de herramientas más antiguos de ese turno (los últimos se conservan enteros). Un turno
  que falla después de ejecutar sus herramientas se conserva en el chat, con una nota del error,
  para que el siguiente prompt sepa qué cambió. Una respuesta cortada en el límite de longitud del modelo
  continúa donde se detuvo (dos veces como máximo), y a una que solo pensó y no dijo
  nada se le pide una vez su respuesta.
- Los `AGENTS.md` y `CLAUDE.md` del proyecto se dan al modelo como las
  instrucciones del proyecto.
- La cabecera del panel muestra lo que el chat ha consumido y costado hasta ahora, por ejemplo
  *$0.0031 · 12k / 128k tokens*. El coste usa la cifra del propio proveedor cuando
  la da (OpenRouter) y, si no, su precio de lista; un modelo sin precio conocido
  solo muestra tokens.
- **Límite de coste por chat** (por defecto 0,50 $; 0 para ninguno): una vez que un chat lo ha gastado,
  el agente se detiene y lo indica en lugar de enviar el siguiente prompt. Inicia un chat
  nuevo o sube el límite.
- La lista de modelos de la cabecera del panel cambia el modelo para el resto del
  chat. Un ajuste cambiado en Ajustes se aplica desde el siguiente chat.
- **Los chats se conservan entre ejecuciones.** Reabre uno desde la lista del historial (**Agente:
  Reanudar sesión**, o `/history`) y vuelven sus prompts, respuestas y filas de herramientas,
  y el modelo vuelve a tener el chat entero. No se vuelve a ejecutar nada: una llamada a una herramienta
  que se cortó (Editora se cerró o falló mientras se ejecutaba) aparece como fallida,
  y al agente se le dice que puede haber surtido efecto o no. Se conservan los 40
  chats más recientes, en la carpeta `agent-chats` de la
  [carpeta de configuración](/docs/configuration#config-directory), legibles solo por ti (en macOS y Linux la
  carpeta y cada archivo son solo tuyos desde el momento en que se crean). Un chat
  que eliminas sigue eliminado, aunque su turno siguiera en marcha.
- **Los chats largos se compactan.** Cuando una petición ha usado tres cuartas partes del
  contexto del modelo, se descartan los cuerpos de los resultados de herramientas antiguos (el agente
  vuelve a leer lo que necesite) y, si no basta, el agente resume
  los turnos más antiguos y continúa a partir del resumen. Los dos últimos turnos siempre se
  conservan enteros. **/compact** lo hace ahora.
- La clave se guarda como las claves de las Acciones de IA, según
  [Dónde se guardan las claves de API](#where-api-keys-are-kept), y se rechaza por
  `http` simple hacia cualquier sitio que no sea este equipo.

### Chats

La columna **Chats**, a la izquierda del panel del Agente de IA, lista los chats de este proyecto,
del más reciente al más antiguo, con cuándo se usó cada uno por última vez y qué agente lo ejecutó; el
que está abierto aparece marcado. Haz clic en uno (o selecciónalo y pulsa Enter) para reabrirlo, con
su transcripción cuando el agente la reproduce (el Agente de Editora lo hace). Escribe en
**Buscar chats** para filtrar por palabras de los títulos. Haz clic derecho en un chat (o pulsa
F2 o Supr) para **Renombrar** o **Eliminar**; eliminar un chat del Agente de Editora
también elimina su copia guardada, así que ya no se puede reabrir. **Todos los chats…**, bajo una
lista vacía, abre el selector con los chats de todos los proyectos (**Agente: Reanudar
sesión**).

La columna aparece sola cuando el panel es ancho, como en el
[diseño de agente](#agent-layout); el botón del reloj de la cabecera del panel (o
**Agente: Alternar la lista de chats**) la muestra u oculta, y esa elección se mantiene.
Se conservan los 40 chats más recientes. La barra lateral de sesiones de la ventana del
[ADE](/docs/ade) es la misma lista: un chat añadido, renombrado o eliminado en
cualquiera de las dos aparece en ambas.

**Agente: Chat siguiente** y **Agente: Chat anterior** (`Ctrl+Shift+]` y
`Ctrl+Shift+[`, `Cmd` en un Mac; `Ctrl+Alt+Shift+]` y `[` en el mapa de teclado de Sublime
en Linux y Windows, donde las teclas más cortas se pliegan) abren el chat de abajo o de arriba
en la lista, se muestre la columna o no. Un chat de worktree trae su ventana
al frente, y el siguiente paso continúa desde ella.

### Chats en worktrees propios

**Agente: Nuevo chat en worktree…** (también **Nuevo chat en worktree…** en la columna
Chats) inicia un chat que trabaja aparte de tus archivos: pregunta qué debe hacer el agente,
crea para él un worktree de Git junto al repositorio
(`<repo>-agent-<task>`, en una rama nueva `agent/<task>` a partir de la rama en la que
estás; cuando queda una rama con ese nombre de un chat anterior, se toma el siguiente nombre
libre, `agent/<task>-2`, etc.), lo abre en una ventana propia en el [diseño de agente](#agent-layout) y
envía allí la tarea como primer prompt. Inicia tantos como quieras; cada uno se ejecuta
por su cuenta mientras sigues trabajando, y ninguno toca los archivos de los demás ni
los tuyos. Un proyecto en el que confías tiene sus worktrees de confianza con él.

**Agente: Traspasar a un worktree…** hace lo mismo con un chat ya en marcha,
cuando resulta ser más grande de lo que pensabas. Crea el worktree a partir de la
rama en la que estás, con el nombre del título del chat, mueve allí tus cambios sin confirmar
(también los archivos nuevos; salen de esta carpeta), y el mismo chat continúa en la
ventana del worktree, con todo su historial. Esta ventana inicia un chat nuevo. Funciona
con chats del Agente de Editora, entre turnos, con todos los archivos abiertos guardados.

La columna Chats de la ventana principal también lista estos chats, cada uno con su rama y
si su agente está **trabajando** o **esperándote** (te hizo una pregunta).
Hacer clic en uno trae su ventana al frente (o la abre, reabriendo el chat). El menú
de un chat de worktree añade:

- **Fusionar en \<branch\>**: confirma todo lo que el chat cambió en su worktree
  (con el título del chat como mensaje, ejecutando tus hooks de commit) y fusiona
  su rama en la rama en la que estás, como hace **Git: Fusionar en la rama actual…**, tras
  preguntarte. No mientras su agente siga trabajando, ni mientras haya archivos sin guardar en la ventana
  de su worktree (el commit toma lo que hay en el disco): guárdalos
  antes.
- **Quitar worktree…**: cierra su ventana (preguntando por el trabajo sin guardar) y
  quita el worktree, preguntando antes, como hace **Git: Gestionar árboles de trabajo…**. La rama
  se queda.

Cuando el agente de una ventana que no estás usando te pregunta algo o termina
su turno, Editora muestra una notificación de escritorio con el nombre de la carpeta de la ventana, así
que puedes dejar chats en marcha y volver cuando uno te necesite. Desactívalo con
**Ajustes → IA → Avisarme cuando un chat de otra ventana me necesite**.

### Diseño de agente

**Ver: Diseño de agente** (en IA → Chats, `Ctrl+Shift+H`, `Cmd+Shift+H` en un Mac)
da al chat del Agente de IA toda la ventana, para cuando delegas una tarea en lugar
de programarla tú. No se reinicia nada: la misma ventana, los mismos búferes, servidores de
lenguaje y chat. La barra de herramientas y las franjas de las ventanas de herramientas se ocultan; la barra de menús,
las pestañas y la barra de estado se quedan, y la barra de estado empieza con la línea
propia del chat: su modo, cuánto está lleno su contexto y lo que ha consumido.

El chat es una columna centrada: su título arriba, la conversación, y el
prompt con el modo y el modelo debajo. Los pasos que solo miran (leer un
archivo, una búsqueda) se pliegan en una línea discreta que puedes abrir. Un cambio que hace el agente
aparece abierto, con sus primeras líneas cambiadas y **Abrir el diff junto al chat**; se
vuelve a cerrar cuando empieza tu siguiente prompt. **Agente: Mostrar cada paso** abre
todas las líneas discretas, salidas de herramientas y pensamientos del chat, para cuando quieres ver
exactamente lo que hizo el agente; ejecútalo otra vez para devolver cada uno a como estaba.

Junto a la lista Chats, los enlaces de **Espacio de trabajo** abren las ventanas Proyecto, Confirmar, Terminal,
Resultados de pruebas, Problemas y Depurar junto al chat, cada una con lo que
contiene ahora (los archivos cambiados, la última ejecución de pruebas, los problemas). Cuando el agente
te muestra un archivo, o abres uno desde una fila de herramienta o desde **Revisar**, el editor
se coloca junto al chat; el diseño se mantiene. **Agente: Ir al chat**
(`Ctrl+Shift+J`), el botón de la parte superior del chat o un clic en la línea del chat de la
barra de estado cierran lo que hay junto al chat y le devuelven la ventana.
Ejecuta **Ver: Diseño de agente** otra vez para salir del diseño. Cada ventana lo recuerda
con su proyecto; los modos Zen y Experto lo terminan, y él los termina a ellos.

`Ctrl+Shift+N` o `Ctrl+Shift+U` (`Ctrl+Alt+J` en el mapa de teclas de IntelliJ IDEA)
inicia un chat nuevo y `Ctrl+Shift+.` muestra u oculta la lista
Chats (`⇧⌘U` y `⇧⌘.` en un Mac). Desde un terminal, `editora --agent .` abre un proyecto
de esta forma, y `--prompt "…"` y `--resume` envían un primer prompt o reabren el
último chat del proyecto (consulta [Línea de comandos](/docs/cli#flags)).

### Añadir código al prompt

Tres comandos ponen código en el prompt que estás escribiendo, sin enviarlo, para
que puedas añadir tu pregunta debajo:

- **Agente: Añadir selección al prompt**: las líneas seleccionadas, o la línea del cursor,
  con la ruta del archivo y los números de línea.
- **Añadir hilo de revisión al prompt del agente**: el [hilo de revisión](/docs/code-review)
  del cursor, sus comentarios y sus líneas tal como están ahora.
- **Diff: Añadir cambio al prompt del agente**: el cambio en el cursor de un diff (muévelo
  con el cambio siguiente y anterior del diff), como un hunk unificado.

Cada uno abre el panel del Agente de IA y añade un bloque después de lo que ya has
escrito. Para que el agente corrija un hilo al momento, usa **Corregir hilo de revisión
con el agente**.

### Revisar lo que cambió un agente

Cada turno del Agente de IA (un prompt y su respuesta) guarda los archivos que escribió tal como
estaban antes de su primera escritura. Las ediciones de un cliente [MCP](/docs/mcp) se guardan de la
misma forma; no tienen turnos, así que cuentan como un solo turno hasta que pasan dos minutos
sin ninguna edición. Claude Code en un terminal también se sigue cuando está instalado su complemento
de Editora: antes de que escriba un archivo, el hook del complemento avisa a Editora,
que guarda el archivo tal como estaba, y cada turno de Claude Code pasa a ser un turno aquí. Cuando un turno ha cambiado archivos, la barra de estado dice cuántos, y
un turno del Agente de IA termina con una barra cuyos **Revisar** y **Deshacer** hacen lo que los dos
comandos de abajo hacen para ese turno. Cuando Editora ya no guarda ese turno (guarda
los últimos 20, menos con archivos muy grandes), los botones de su barra lo indican.

- **En el editor**, cada línea que cambió un agente y que no has revisado
  tiene una marca ámbar en el margen, junto a la barra de Git (una cuña donde
  quitó líneas), y en el minimapa. Las marcas comparan el archivo con el texto
  que revisaste por última vez, así que siguen siendo correctas mientras escribes. Haz clic en una marca, o usa
  **Agente: Ver cambio** (`agent.peekChange`), para ver una tarjeta que muestra lo que el
  cambio sustituyó, con **Conservar** (la marca se va, el texto se queda) y **Deshacer**
  (las líneas antiguas vuelven como una sola edición, que Editar → Deshacer revierte).
  **Agente: Cambio siguiente** y **Agente: Cambio anterior** se mueven entre ellas;
  **Agente: Conservar cambio**, **Agente: Deshacer cambio**, **Agente: Conservar todos los cambios del
  archivo** y **Agente: Deshacer todos los cambios del archivo** actúan en el cursor o sobre el
  archivo entero. Tus propias ediciones dentro de un cambio del agente cuentan como parte de él hasta que
  lo conservas. Si los pulsas justo después de escribir, antes de que las marcas se pongan al día, Conservar
  y Deshacer no hacen nada y te piden que lo vuelvas a intentar en un momento; en un archivo
  acotado, Deshacer un cambio que llega fuera de la región te pide que la amplíes
  antes. Para un archivo que creó el agente, Deshacer todos muestra el archivo en el
  árbol del proyecto para que lo elimines allí. Las marcas duran hasta que conservas los
  cambios o cierras Editora, y alcanzan los últimos 20 turnos.
- Fuera del editor, un archivo con cambios del agente por revisar tiene un punto ámbar en
  su pestaña y una marca ámbar en el árbol del proyecto, esté abierto o no, y la barra
  de estado cuenta los archivos (*2 archivos con cambios del agente por revisar*). Haz clic en el
  recuento, o usa **Agente: Revisar el siguiente cambio** (`agent.reviewNext`), para ir al
  siguiente cambio: en el archivo activo, o al primero del siguiente archivo. La barra de resumen
  de un turno tiene **Conservar todo**, que conserva todos los cambios que hizo el turno,
  y **Guardar todo**, que guarda los archivos abiertos que el turno dejó sin guardar (un archivo
  que un agente escribió mientras estaba cerrado ya está en el disco). También puedes pedir al
  Agente de Editora que guarde: su herramienta **save_file** guarda los archivos que nombres, como
  una edición (el modo Preguntar pregunta antes, el modo Plan no guarda).
- **Agente: Revisar cambios** abre el último turno que cambió archivos como una sola
  pestaña de revisión: cada archivo antes del turno, frente al archivo ahora. El lado derecho
  es tu archivo, así que puedes recuperar un solo cambio desde la izquierda, como en cualquier
  diff de tu archivo.
- **Revertir turno**, encima de esa revisión (o **Agente: Revertir turno**), devuelve todos los
  archivos que cambió el turno a como estaban antes del turno, tras preguntar. Cada archivo
  recibe una sola edición que se puede deshacer, y no se guarda nada. Un archivo que creó el turno se
  deja para que lo elimines tú. La barra de estado cuenta los archivos devueltos, no uno
  que es de solo lectura, que ya estaba como antes o que se eliminó. Revertir un turno anterior
  revierte también lo que los turnos posteriores cambiaron en los mismos archivos; la pregunta
  nombra esos turnos.
- **Agente: Revisar cambios desde la última revisión** muestra solo lo que cambiaron los agentes
  después de que abrieras por última vez una de estas revisiones. Cada archivo se muestra como lo viste
  entonces, frente al archivo ahora. Un archivo que nunca revisaste se muestra desde antes de
  la primera escritura del agente, y un archivo sin nada nuevo desde entonces se deja fuera. Cada
  revisión de cambios de agentes que abres cuenta como que has visto sus archivos.
- **El selector de alcance** está en la parte superior de estas revisiones: **Último turno**, **Desde la
  revisión**, **Sin confirmar** y **Rama**. Elige uno y su revisión se abre en
  lugar de la que tienes, de modo que la revisión junto al chat sigue lo que
  quieres ver. **Sin confirmar** es cada cambio desde el último commit, incluidos los archivos
  nuevos. **Rama** es lo que cambia esta rama desde que salió de la rama
  predeterminada (la de origin o, si no, main, master, trunk o develop), incluidos los cambios
  sin confirmar, tal como lo mostraría su pull request. **Agente: Revisar cambios sin
  confirmar** y **Agente: Revisar cambios de la rama** abren esas dos desde la
  paleta de comandos.

Los últimos 20 turnos se conservan mientras la ventana está abierta, con un máximo conjunto
de unos 64 MB de texto de archivos; a partir de ahí los turnos más antiguos se van primero, y un turno
que ya no está no se puede revisar ni revertir. Una escritura que se le rechazó al agente,
o que falló, no forma parte de su turno. Con más de un turno conservado, ambos
comandos preguntan antes qué turno, con el más reciente arriba.

Antes de que un turno cambie por primera vez un archivo que está abierto, el [Historial local](/docs/local-history)
guarda el archivo tal como estaba, etiquetado con el turno (por ejemplo *Antes de Turno 3 ·
Claude Code*), para que el turno tenga un punto de restauración también después de cerrar la ventana. Un
archivo escrito mientras no estaba abierto ya recibe una fila *Antes de una edición del agente de IA*.

Comandos: `tool.agent` (la ventana de herramientas), `agent.addSelection`, `agent.copyLastAnswer`, `agent.reviewNext`, `agent.peekChange`, `agent.keepChange`, `agent.undoChange`, `agent.nextChange`, `agent.previousChange`, `agent.keepFile`, `agent.undoFile`, `agent.fixProblemAtCaret`, `agent.permission.allow`, `agent.permission.allowAlways`, `agent.permission.reject`, `agent.reviewChanges`, `agent.reviewSinceLastReview`, `agent.reviewUncommitted`, `agent.reviewBranch`, `agent.revertTurn`, `agent.newSession`,
`agent.resumeSession`, `agent.selectClient`, `agent.selectMode`,
`agent.selectModel`, `agent.stop`. La IA depende de un interruptor general **Activar IA**
(desactivado de forma predeterminada) en **Ajustes → IA**.

![La pestaña Agente MCP: cambios (2 archivos): un botón Revertir turno, los dos archivos cambiados con una casilla cada uno y 0 de 2 vistos, y un diff en paralelo del primer archivo, antes del agente a la izquierda y el árbol de trabajo a la derecha](/screenshots/docs/agent-review-changes.png "Todo lo que cambió un agente en un turno, archivo por archivo.")

## Proveedores

Elige un proveedor en Ajustes:

- **API de Anthropic**: la clave de API viene de la variable de entorno `ANTHROPIC_API_KEY`
  o de un valor en Ajustes; los modelos se pueden configurar.
- **Local (compatible con OpenAI)**: apunta todas las funciones de IA a **LM Studio**,
  **Ollama** o cualquier servidor compatible con OpenAI. Tiene su propio endpoint, su propio modelo de
  acciones y su propio modelo en línea, y una clave opcional para un servidor que la pida.
- **LM Studio / Bionic**: un proveedor local aparte con su propio endpoint,
  modelo de acciones, modelo en línea y token opcional. También puede proporcionar el modelo
  para el preajuste del agente ACP **OpenCode** sin escribir archivos de configuración de OpenCode.
  Para el preajuste, instala la CLI de OpenCode, selecciona **LM Studio / Bionic** en la
  página Acciones de IA y rellena su modelo (el preajuste lo necesita; las propias Acciones de IA
  no tienen por qué estar activadas). Un cambio de modelo, endpoint o token se aplica
  desde la siguiente sesión del agente.
- **Agente de Editora**: las Acciones de IA usan el proveedor, el endpoint, el modelo y la clave del
  [Agente de Editora](#editora-agent), así que una sola clave de DeepSeek u OpenRouter sirve para
  ambos. Los campos de la página Acciones de IA muestran esos valores pero no pueden
  cambiarlos; cámbialos en la tarjeta del Agente de Editora. El autocompletado en línea usa el mismo
  modelo.
- **Codex**: usa el adaptador `codex-acp` que instalas tú y una sesión de Codex
  ya iniciada para todas las acciones de IA. Instala ambos con
  `npm install -g @agentclientprotocol/codex-acp @openai/codex` y después inicia sesión
  con `codex login`. El `codex` a secas inicia un programa de terminal y no se puede usar
  aquí. Estas acciones usan
  sesiones aparte solo de texto y dejan intacto tu chat del agente. Codex tiene su
  propio campo **Modelo** (en blanco usa el predeterminado de Codex). El autocompletado en línea
  no está disponible con este proveedor, y no lleva clave de API ni endpoint.
- **Claude Code CLI**: cada acción de IA se ejecuta mediante el programa oficial `claude`,
  con la sesión iniciada con `claude auth login`, así que usa tu plan Claude Pro, Max,
  Team o Enterprise en lugar de una clave de API. Es el mismo programa que usa el
  cliente **Claude Code CLI** del Agente de IA: indica su ruta una vez, en
  **Ajustes → Agente de IA → Claude Code CLI** (en blanco busca `claude` en tu
  `PATH` o en `~/.local/bin`). Cada acción inicia `claude` una vez, en una carpeta
  temporal vacía, con todas sus herramientas y servidores MCP desactivados: solo
  responde, y Editora aplica el texto. Se ejecuta en el modo seguro de Claude Code,
  así que tu propia configuración queda fuera: no va con el prompt ningún archivo `CLAUDE.md` ni
  memoria automática, y no se cargan tus hooks, los complementos instalados y sus skills,
  los comandos personalizados, los agentes ni los estilos de salida. Tu inicio de sesión y
  el modelo funcionan como siempre; los ajustes que gestiona tu organización (ajustes de directiva)
  se siguen aplicando. Un `claude` demasiado antiguo para tener modo seguro (`claude --help` lista
  `--safe-mode`) carga tu configuración como lo haría en un terminal. Cancelar o agotar el
  tiempo termina `claude` y todos los programas que inició. **Modelo** es opcional (`haiku`,
  `sonnet`, `opus` o un id de modelo completo; en blanco usa el predeterminado de la CLI). **Probar
  conexión** comprueba que `claude` se encuentra y tiene la sesión iniciada sin gastar
  nada, y que el modelo está en blanco, es uno de los alias de la CLI o un nombre de modelo
  completo: un alias mal escrito como `sonet` aparece en rojo en lugar de una
  píldora verde cuyas acciones fallarían todas. Con Codex o Claude Code CLI
  seleccionados, la página Acciones de IA muestra la nota propia de ese proveedor bajo
  **Proveedor** y oculta las filas de endpoint, clave de API y modelo en línea, y
  **Establecer endpoint**, **Fijar la clave de API** y **Establecer modelo de autocompletado** del menú IA aparecen
  en gris. El autocompletado en línea no está disponible con este proveedor, y no lleva
  clave de API ni endpoint.

Cuando las Acciones de IA están activadas y conectadas, el menú contextual del editor tiene un
submenú **Acciones de IA** con cada acción que funciona sobre la selección o el
cursor (Explicar, Revisar, Corregir, Explicar error, Sugerir nombre, Reescribir y las demás
ediciones). Los búferes generados `explanation.md`, `review.md` y `error.md` muestran el
proveedor y el modelo de la respuesta cuando el servidor lo informa. Una petición que falla,
o termina antes de que llegue ningún texto, cierra la pestaña de resultado vacía que abrió (Explicar,
Revisar, Explicar error, el recorrido por la revisión y Generar pruebas); la barra de
estado dice por qué.

Cada proveedor tiene su **propia** clave, endpoint y modelos guardados: los campos de Ajustes
muestran solo los del proveedor seleccionado, así que cambiar de proveedor nunca envía
la clave de un proveedor al servidor de otro. La alternativa de `ANTHROPIC_API_KEY` solo se aplica al proveedor
Anthropic. Y Editora no adjunta una clave a un endpoint `http://` simple en otra
máquina: se niega antes de conectarse y te pide que uses `https` o una dirección
de loopback, para que tu clave nunca cruce la red sin cifrar. El http simple en
`127.0.0.1` (la vía habitual de la inferencia local) no se ve afectado.

### Dónde se guardan las claves de API

Una clave escrita en Ajustes, para cualquier proveedor, se guarda en el **llavero del
sistema**: el Llavero de macOS, el Administrador de credenciales de Windows o el Secret
Service en Linux (GNOME Keyring o KWallet, mediante libsecret). Una clave encontrada en
`settings.json` mientras hay un llavero disponible se mueve al llavero al arrancar;
sale del archivo solo después de que el llavero la haya guardado y haya devuelto el
mismo texto. La nota bajo **Clave de API** en la página Acciones de IA
dice dónde están las claves.

Donde ningún llavero responde (libsecret no está instalado, o no se ejecuta ningún Secret Service,
como en una máquina sin pantalla o en una sesión SSH), las claves se guardan en un
archivo cifrado propio, `keys/secrets.enc` en tu
[carpeta de configuración](/docs/configuration) (`~/.editora/keys/secrets.enc`), nunca en
`settings.json`. Se cifra con AES-256-GCM con una clave aleatoria que Editora
genera a su lado, `keys/secrets.key`; donde el sistema de archivos tiene permisos,
la carpeta y ambos archivos solo los puedes leer tú. La nota lo indica. Lo mismo
ocurre cuando el llavero que contiene tus claves no responde al arrancar (una
clave escrita en esa sesión va al archivo, y pasa al llavero cuando
vuelve a responder) y cuando el llavero rechaza una clave.

Una clave que una versión anterior de Editora dejó en `settings.json`, o en una copia de seguridad de
él, se mueve al llavero o al archivo cifrado en el siguiente arranque y
se borra del archivo. Si `secrets.enc` no se puede descifrar, la nota lo indica y
Editora lo lee como si no contuviera claves; guardar una clave aparta entonces el archivo antiguo
en lugar de sobrescribirlo. El archivo protege las claves de cualquiera que copie tus
ajustes, no de alguien que pueda leer toda tu carpeta de configuración como tú. En una
máquina compartida sin llavero, puedes dejar vacío el campo de Anthropic y
definir `ANTHROPIC_API_KEY` en tu entorno.

Las claves de API de IA nunca se exportan, y la [Sincronización de ajustes](/docs/settings-sync) nunca
las transporta, estén donde estén. **Restablecer valores predeterminados** conserva tus claves; consulta
[Exportar y restablecer](/docs/configuration#export-and-reset).

## Qué sale de tu equipo

Las Acciones de IA envían lo siguiente al proveedor que seleccionaste: la API de Anthropic,
el endpoint que configuraste para un proveedor local o de LM Studio, el
adaptador `codex-acp` que se ejecuta en tu equipo para Codex, o el programa `claude`
de tu equipo (y, desde él, Anthropic) para Claude Code CLI. Los clientes externos del Agente de IA,
Claude Code CLI entre ellos, envían a su propio servicio lo que les das tú y lo que les dan sus propias
herramientas.

- **Generar mensaje de commit** envía el diff preparado (`git diff --cached`).
- **Explicar** envía el texto seleccionado y el nombre del lenguaje del archivo.
- **Reescribir** envía el texto seleccionado, el nombre del lenguaje y tu instrucción.
- **Corregir**, **Simplificar**, **Añadir tipos**, **Convertir**, **Añadir documentación**, **Generar
  pruebas** y **Revisar** envían el texto seleccionado y el nombre del lenguaje. Corregir también
  envía los mensajes del servidor de lenguaje para esas líneas, y Generar pruebas el
  nombre del archivo.
- **Explicar error** envía el mensaje del problema y hasta 12 líneas a cada
  lado, o el texto seleccionado cuando no hay ningún problema bajo el cursor.
- **Sugerir nombre** envía el nombre bajo el cursor y hasta 25 líneas a cada
  lado.
- **Regex a partir de una descripción** y **Comando de shell a partir de una descripción** envían lo que
  escribiste (y, para el comando, el shell habitual de tu plataforma).
- **Escribir descripción de la pull request** envía los asuntos de los commits de la rama y
  su diff confirmado frente a la rama base (`git diff base...HEAD`).
- **Explicar con IA** en una tarjeta del [Mapa del proyecto](/docs/project-map-code#explain-with-ai)
  envía el código que muestra la tarjeta; **Explicar la carpeta con IA** envía el
  listado de la carpeta (hasta 200 nombres, sin los ocultos) y los primeros 16 KB
  de su README de texto (`README`, `README.md`, `.txt`, `.rst`, `.adoc`…; un
  archivo binario con un nombre así no se envía).
- **Recorrido por la revisión con acciones de IA** envía el diff de cada archivo revisado, hasta
  80.000 caracteres en total.
- Un diff preparado, o una selección enviada a Explicar, de más de 120.000 caracteres
  se corta en esa longitud. Reescribir no envía en absoluto una selección de más de esa
  longitud.
- **Los secretos se ocultan** en las acciones que solo leen: el mensaje de commit, la
  descripción de la pull request, Explicar, Revisar, Explicar error, el recorrido por la
  revisión y el Explicar del Mapa. Antes de enviarlos, las claves, los tokens, las
  contraseñas en URL, los valores asignados a nombres como `password` o `api_key`,
  la clave de API del proveedor seleccionado y los valores de tus variables de entorno con nombre de
  secreto pasan a ser `[REDACTED:<kind>]`, como en el
  [Agente de Editora](#editora-agent). Las acciones que sustituyen tu texto (Reescribir,
  Corregir, Simplificar y las demás) y Generar pruebas envían la selección tal cual,
  ya que su respuesta se vuelve a escribir.
- El **autocompletado en línea** envía el nombre del lenguaje y el texto alrededor del cursor,
  hasta 4.000 caracteres antes y 1.000 después, una vez por pausa al escribir. Solo
  pregunta cuando el cursor está al final de una línea.

El **Agente de IA** recibe tu prompt. Con **Incluir contexto del editor en los prompts**
activado (el valor predeterminado; `view.toggleAgentContext`), cada prompt lleva además delante
la ruta del archivo activo, la línea del cursor y los primeros 200 caracteres de cualquier
selección. Todo lo demás que lee el agente lo pide él mismo, dentro de los límites
indicados en [Agente de IA](#ai-agent).

El **Agente de Editora** envía su conversación al proveedor de su tarjeta: tus
prompts, sus respuestas, los `AGENTS.md` y `CLAUDE.md` del proyecto, con cada
prompt la descripción del editor de arriba (rutas, la línea y el símbolo del cursor, hasta
4.000 caracteres de selección y el marco del depurador en pausa), y el resultado
de cada herramienta que llama: las partes de los archivos del proyecto, esquemas, resultados de búsqueda,
diagnósticos y estado de Git que pidió, hasta 20.000 caracteres cada uno.

El texto de un [archivo cifrado](/docs/encrypted-files#what-editora-keeps-out-of-an-encrypted-file) abierto
nunca se envía: las acciones de IA lo rechazan, y el contexto del editor del agente deja fuera su
selección.

## Relacionado

Para una ventana construida en torno a las sesiones de agente en lugar de los archivos, con
un worktree, un diff y un terminal por chat, consulta el [ADE](/docs/ade).

Para dejar que un agente externo maneje Editora (en lugar de que Editora llame a un
modelo), consulta el [Servidor MCP](/docs/mcp).

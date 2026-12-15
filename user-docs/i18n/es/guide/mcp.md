---
title: Servidor MCP
description: "Deja que un agente LLM observe el estado del editor y ejecute comandos mediante un servidor Model Context Protocol integrado."
source: e6aa0442acfb
---

Editora puede ejecutar un pequeño servidor [Model Context Protocol](https://modelcontextprotocol.io)
dentro del editor, para que un agente LLM (Claude Code, por ejemplo) vea en qué
estás trabajando y actúe mediante los propios comandos de Editora. Está **desactivado de forma predeterminada**
y protegido por un diálogo de aviso de seguridad; actívalo en **Ajustes → Servidor MCP**.

Las sesiones del [ADE](/docs/ade) reciben las herramientas de Editora sin ese ajuste. Con
el ajuste desactivado, el servidor sigue funcionando para ellas, pero solo ellas pueden llamarlo: el
agente de cada sesión tiene una clave propia, y sus llamadas se quedan en su propia carpeta. Los clientes
MCP que conectas tú mismo se rechazan hasta que activas el ajuste. **Ajustes → Agente de IA
→ Dar al agente las herramientas de Editora** desactiva las herramientas de las sesiones.

## Qué expone

Un servidor HTTP/JSON-RPC **solo de loopback** con **autenticación por token bearer** expone
estas herramientas, en cuatro grupos:

| Grupo | Herramientas |
| --- | --- |
| **Lecturas** | `list_open_files`, `list_tabs`, `read_buffer`, `get_selection`, `get_diagnostics`, `document_symbols`, `lsp_definition`, `lsp_references`, `lsp_hover`, `workspace_symbols`, `local_history`, `test_results`, `debug_state`, `spring_beans`, `spring_mappings`, `spring_live`, `git_status`, `todo_scan`, `find_in_files`, `list_commands` |
| **Escrituras** | `edit_buffer` (ediciones de reemplazo de cadena que se pueden deshacer), `propose_edit` (la misma edición, que se te muestra antes para que la aceptes o la rechaces), `save_buffer` |
| **Acciones** | `open_file`, `execute_command`, [`debug_test`, `debug_step`, `evaluate`, `debug_stop`, `breakpoints`](#debugging) |
| **Revisión** | `list_review_comments`, `add_review_comment`, `reply_to_review_comment`, `resolve_review_comment` |

Un chat que ejecuta el ADE también recibe `start_session`, `send_to_session` y
`list_sessions`, para iniciar y llegar a sus [sesiones laterales](/docs/ade#side-sessions),
y `terminal_read`, que lee el [panel Terminal](/docs/ade#terminal) de su carpeta: los
nombres de las pestañas y las últimas líneas (como máximo 400) de la pestaña activa o de
una con nombre, con los secretos ocultos. Solo lee; ninguna herramienta escribe en tu
terminal. Están ligadas a ese chat por un token en el entorno de su relé MCP, así que los
clientes MCP que conectas tú mismo nunca las ven.

Así, un agente puede observar el estado en vivo, hacer **ediciones que se pueden deshacer** y manejar el editor
mediante el mismo registro de comandos que usa la paleta. Funciona sobre el servidor HTTP
integrado del JDK, así que no hay ninguna dependencia nueva.

Cada herramienta indica si solo lee (`readOnlyHint`), y las que cambian
algo indican si el cambio se puede perder (`destructiveHint`): `save_buffer`
escribe un archivo y `execute_command` puede ejecutar cualquier cosa, mientras que `edit_buffer` se puede
deshacer y se queda en el búfer. Un agente puede usarlo para decidir qué preguntarte
antes de llamar a una herramienta.

### Recursos

Además de herramientas, el servidor ofrece **recursos**, que un agente puede listar, leer
y vigilar:

| Recurso | Qué lee |
| --- | --- |
| `file:///…` | El texto en vivo de cada archivo abierto en la ventana, incluidos los cambios sin guardar |
| `editora://diagnostics` | Los diagnósticos del servidor de lenguaje de cada archivo abierto, por ruta (JSON) |
| `editora://reviews` | Los [hilos de revisión](/docs/code-review) abiertos del repositorio de la ventana (JSON) |
| `editora://git/status` | El estado de Git de la ventana: rama, upstream, commits por delante/por detrás, archivos cambiados (JSON) |

Solo los archivos abiertos son recursos: un archivo que no está abierto en Editora no se puede leer
de esta forma. A un agente que vigila recursos se le avisa cuando abres o cierras un archivo
y cuando cambian un archivo vigilado, los diagnósticos o el estado de Git. Editora mira
una vez por segundo, y solo mientras un agente está escuchando.

### Versiones del protocolo

El servidor habla la revisión actual de MCP, **2026-07-28**, y las anteriores
desde la **2024-11-05** hasta la **2025-11-25**. Un agente con una revisión más antigua empieza
con `initialize` y recibe la revisión que pidió; uno con la revisión
actual pregunta con `server/discover`. Claude Code encuentra la adecuada por sí solo.

### Editar y guardar

`edit_buffer` reemplaza `old_text` por `new_text` en un búfer abierto, a través del
historial de deshacer del editor. No se escribe nada en el disco hasta `save_buffer`.

- `old_text` debe ser el texto exacto que se va a reemplazar y debe aparecer una sola vez en el
  búfer, salvo que `replace_all` sea `true`.
- Para reemplazar todo el texto del búfer, el agente pasa
  `replace_whole_buffer: true` y ningún `old_text`. Una edición con un
  `old_text` ausente o vacío se rechaza, nunca se amplía a todo el búfer. Un reemplazo del búfer
  entero también se rechaza cuando el búfer cambió desde la última vez que el agente lo leyó
  con `read_buffer`; el agente vuelve a leer el búfer y lo intenta de nuevo.

### Ediciones propuestas

`propose_edit` toma los argumentos de `edit_buffer` y un `reason` opcional, y
te muestra la edición antes de aplicarla: una pestaña **Propuesta** con un diff del
búfer ahora y después, el motivo del agente, **Rechazar** y **Aceptar**. El agente
espera tu respuesta hasta 4 minutos.

- **Aceptar** aplica la edición como un solo paso que se puede deshacer. No se guarda nada.
- **Editar** muestra el texto propuesto en un editor en lugar del diff, para que puedas
  cambiarlo antes (**Mostrar diff** vuelve atrás; el diff sigue mostrando la
  propuesta del agente, y una nota dice que tu texto es el que aplica Aceptar). Al agente se le
  comunica `accepted_with_changes`, con el texto tal como lo aceptaste.
- **Rechazar** envía al agente lo que escribiste en el campo de al lado, si
  escribiste algo, para que pueda probar otra cosa. Cerrar la pestaña también rechaza.
- Sin respuesta en 4 minutos, la pestaña se cierra y no cambia nada; al agente se le
  comunica que se agotó el tiempo. Una propuesta de la conexión de IDE de Claude Code espera hasta
  30 minutos, ya que Claude Code espera por su lado mientras su pregunta está
  abierta; Editar también funciona ahí, y Claude Code escribe el texto que aceptaste.
- Un agente cuyo cliente MCP admite **tareas** (MCP 2025-11-25, o la
  extensión de tareas de 2026-07-28) recibe una respuesta al momento, una tarea, y pide
  tu decisión más tarde; una propuesta así espera hasta 30 minutos, ya que no se
  mantiene abierta ninguna petición mientras tanto. Si el agente cancela la tarea, la pestaña
  se cierra y no cambia nada. Un cliente sin tareas espera como se ha descrito arriba, y
  cancelar su llamada (`notifications/cancelled`) cierra la pestaña de la misma forma.
- Una vez que has hecho clic en Aceptar, la edición se aplica y se le comunica al agente:
  una cancelación que llega después se rechaza.
- Cerrar la ventana rechaza sus propuestas abiertas, y al agente se le comunica que la
  ventana se cerró.
- Si escribes en el archivo mientras la propuesta está abierta, Aceptar no aplica nada
  y al agente se le pide que vuelva a leer el archivo: lo que escribes nunca se
  sobrescribe.

Cada edición de un agente se propone así salvo que desactives **Ajustes → Servidor
MCP → Preguntar antes de aplicar los cambios de un agente** (o ejecutes **MCP: Preguntar antes de aplicar
cambios de agentes** desde la paleta): `edit_buffer` también espera tu respuesta,
y un rechazo vuelve al agente como un error con tu motivo. Está
activado de forma predeterminada, y la actualización que lo hizo así también lo activó en las
instalaciones existentes; desactivado, `edit_buffer` se aplica al momento.

![Una pestaña Propuesta: Shelf.java: Claude Code propone este cambio en Shelf.java porque cada subtotal debería redondearse a céntimos, un campo ¿Por qué no? para un motivo que se envía con Rechazar, los botones Editar, Rechazar y Aceptar, y un diff en paralelo de la única línea cambiada](/screenshots/docs/mcp-proposed-edit.png "Una edición propuesta por un agente, a la espera de Aceptar o Rechazar.")

### Comandos que ejecuta un agente

Antes de que `execute_command` ejecute un comando, Editora pregunta: *¿Ejecutar «Git: Push» para
Claude Code?*, con el id del comando. Un comando puede ejecutar programas, cambiar archivos
y hacer push, así que **No ejecutar** es el botón predeterminado.

- **Ejecutar** lo ejecuta esta vez; por el siguiente comando del agente se vuelve a preguntar.
- **Permitir siempre** lo ejecuta y recuerda ese comando: a partir de entonces un agente lo ejecuta
  sin preguntar. **MCP: Olvidar los comandos de agentes permitidos siempre**
  vuelve a preguntar por todos ellos.
- **No ejecutar**, cerrar la pregunta o no responder en 4 minutos no ejecuta nada,
  y el agente recibe un error que lo indica.

Para ejecutar los comandos de agentes sin preguntar, desactiva **Ajustes → Servidor MCP → Preguntar
antes de ejecutar los comandos de un agente** (o ejecuta **MCP: Preguntar antes de ejecutar comandos
de agentes**).

`save_buffer` espera a la escritura. Su resultado es `saved` solo cuando el archivo está
en el disco, y un error cuando el guardado se rechazó, falló o sigue pendiente.
`execute_command` solo informa de que un comando se ejecutó, así que un agente que necesita
saber que un guardado llegó al disco usa `save_buffer` en lugar de ejecutar `file.save`.

Por `save_buffer` nunca se pregunta, ni siquiera con **Preguntar antes de aplicar los cambios de un
agente** activado. Ese ajuste protege los cambios en el texto de un búfer; un guardado no cambia
texto, escribe lo que el búfer ya contiene: lo que has escrito y las ediciones
ya aplicadas. Así que un agente puede guardar cualquier búfer abierto que tenga un archivo,
incluido texto que has escrito y aún no has guardado. No puede guardar un
búfer sin título (para eso hace falta Guardar como en el editor) ni un archivo que no puede escribir (consulta
[A qué archivos puede llegar un agente](#which-files-an-agent-can-reach)). Es el
guardado habitual del editor, y el [Historial local](/docs/local-history),
cuando está activado, lo registra como registra los tuyos.

### Inteligencia de código e Historial local

Estas herramientas de lectura responden como lo haría el editor, para un archivo abierto en la ventana:

- `lsp_definition`, `lsp_references` y `lsp_hover` toman una `line` y una
  `column` empezando en 1 en un archivo abierto (el activo cuando se omite `path`) y preguntan
  a su servidor de lenguaje. Un lugar dentro de una biblioteca tiene como ruta un URI como `jdt://`.
- `workspace_symbols` encuentra los símbolos del proyecto por parte de su nombre,
  mediante el servidor de lenguaje del archivo activo.
- `spring_beans`, `spring_mappings` y `spring_live` responden desde el
  servidor de lenguaje de [Spring Boot](/docs/spring-boot#for-agents-spring_beans-spring_mappings-spring_live):
  los beans del proyecto y cómo se conectan, sus
  mappings de peticiones y los datos en vivo de la aplicación en ejecución.
- `local_history` lista las revisiones del Historial local de un archivo abierto, de la más reciente a la más antigua
  (hora, motivo, etiqueta, tamaño), o devuelve el texto de una revisión con
  `revision` (0 es la más reciente).

Un archivo al que no atiende ningún servidor de lenguaje, un archivo que no está abierto y un archivo
cifrado se rechazan con el motivo.

Otras dos leen lo que muestra una ventana, sin ejecutar nada:

- `test_results` da la última ejecución de pruebas de la ventana Resultados de pruebas: si
  sigue en marcha, su código de salida y sus recuentos, y cada prueba que no pasó,
  con su mensaje, su traza (hasta 4.000 caracteres) y su archivo y línea.
  `include_passed` también lista las pruebas que pasan.
- `debug_state` da la sesión de depuración enfocada: su estado (`SUSPENDED` mientras
  está en pausa), la pila de llamadas, el marco seleccionado y las variables hasta donde las
  hayas expandido en la ventana Depurar. Para que un agente vea dentro de una
  variable, expándela allí.

### Depuración

Un agente también puede ejecutar una prueba con el depurador por sí mismo, con las mismas herramientas
y respuestas que el [Agente de Editora](/docs/ai):

- `debug_test` ejecuta la prueba de la línea `line` del archivo de `path` (o toda su
  clase, con `whole_class`) con los `breakpoints` que nombra (pares absolutos
  `path:line`, separados por comas), y responde dónde se detuvo: la
  pila de llamadas y las variables del marco en pausa. Espera hasta `timeout`
  segundos (180 por defecto) a que se detenga o termine.
- `debug_step` hace avanzar el programa en pausa (`continue`, `over`, `into`, `out`)
  y responde dónde se detiene a continuación; `evaluate` evalúa una expresión en el
  marco en pausa; `debug_stop` termina la sesión.
- `breakpoints` lista (`action: list`), pone o quita (`set`, `remove`,
  con `at` como un `path:line` absoluto) puntos de interrupción de línea. Son tus propios
  puntos de interrupción: el editor los muestra.

En una carpeta que tiene abierta una ventana del IDE, la ejecución es de esa ventana: aparece en su
ventana Depurar. En una carpeta en la que solo trabaja una sesión del [ADE](/docs/ade#the-agent-debugs-a-test),
la ejecuta el propio depurador de la carpeta, para pruebas de Java (Maven, Gradle),
Python y Node. `debug_test`, `debug_step`, `evaluate` y `debug_stop`
están marcadas como herramientas que ejecutan código, así que tu agente te pregunta antes de usarlas, como
hace antes de cualquier herramienta de ese tipo.

### Comentarios de revisión

Un agente puede participar en la [revisión de código](/docs/code-review) de cualquier archivo de un
repositorio Git, sin que tengas que abrir nada antes (consulta
[A qué archivos puede llegar un agente](#which-files-an-agent-can-reach)):

- `list_review_comments` lista los hilos (de un archivo, con `path`; del
  repositorio en `root`, ver más abajo), cada uno
  con sus líneas donde están ahora, su estado y sus comentarios.
- `add_review_comment` abre un hilo en unas líneas de un archivo, con una
  `suggestion` opcional y, para un hallazgo, una `severity` (`blocker`, `important`,
  `minor`, `nit`) y una `category`. Aparece después de esas líneas en el editor,
  como cualquier comentario de revisión, marcado como del agente.
- `reply_to_review_comment` responde a un hilo.
- `resolve_review_comment` resuelve un hilo abierto, con una nota que dice qué
  se hizo; la nota se conserva, con el nombre del agente.

Un hallazgo que descartaste en unas líneas no se vuelve a añadir allí:
`add_review_comment` lo rechaza y le da al agente tu motivo.

Estas herramientas no cambian ningún archivo: solo escriben los hilos de revisión. Un comentario solo se pone
en un archivo que el agente puede abrir (ver más abajo), y el archivo se abre en una ventana
antes de escribir el comentario, para que lo veas. Ninguno llega a GitHub.

### Prompts

El servidor también ofrece **prompts**, que Claude Code muestra como comandos de barra
(`/mcp__editora__<name>`). Cada uno se redacta a partir de lo que tiene la ventana en ese
momento:

| Prompt | Qué le pide al agente |
| --- | --- |
| `review_changes` | Revisar los cambios sin confirmar del repositorio (se listan los archivos cambiados; el agente lee el diff con `git`) y registrar cada hallazgo con `add_review_comment`. Opcionales: `focus`, p. ej. `security`, y `root`: el repositorio que se revisa. |
| `fix_open_comments` | Hacer lo que pide cada comentario de revisión abierto y resolverlo con una nota, o responder cuando no está de acuerdo. Opcionales: `path`, los comentarios de un archivo; `root`, los del repositorio. |
| `explain_selection` | Explicar el código seleccionado en el editor, o la línea del cursor. |

### A qué archivos puede llegar un agente

Una herramienta que nombra un archivo actúa en la ventana a la que corresponde: la ventana que muestra
el archivo o, si no, la ventana cuya carpeta de proyecto lo contiene. Así, un agente llega a
los archivos de todas las ventanas, sea cual sea la ventana que inició el servidor o tiene el foco, y
`list_open_files` lista los archivos abiertos de todas las ventanas. Una herramienta que no nombra ningún
archivo actúa sobre la ventana a la que pertenece el servidor MCP (la primera que lo
activó): `find_in_files` y `todo_scan` buscan en el proyecto de esa ventana, junto
con el texto sin guardar de sus búferes abiertos, y `todo_scan` da el archivo, la línea y la columna de cada
marcador. El agente de una sesión del ADE puede pasar `added_by_session` a
`todo_scan` para obtener solo los comentarios TODO, FIXME, XXX, HACK y NOTE y las pruebas omitidas
que añadieron sus propios cambios, tal como los lista el paso **Pendientes** de la sesión.
También puede llamar a `coverage_of_changes` para obtener las líneas que añadió su cambio y que, según
el informe de cobertura de la carpeta, ninguna prueba ejecutó, tal como las lista
[Cambios sin probar](/docs/ade#untested-changes) en el panel Ejecutar, con la antigüedad del informe
y cada archivo cambiado desde entonces marcado como desactualizado; sin informe, dice qué comando
escribiría uno. `get_selection` es la excepción: lee la ventana en la que
estuviste por última vez, donde seleccionaste el texto.

Un agente que trabaja en otra copia de trabajo o worktree la nombra con **`root`**, la
ruta absoluta del repositorio (o de una carpeta dentro de él): `git_status`,
`find_in_files`, `todo_scan`, `list_review_comments` y los prompts `review_changes` y
`fix_open_comments` responden entonces para ese repositorio, desde la ventana
cuyo proyecto lo contiene, sea cual sea la ventana que inició el servidor. Cuando ninguna ventana lo
tiene, su repositorio se abre como proyecto en una ventana propia, como con
`open_file` más abajo. Un `root` al que no se puede llegar (que no está en ningún repositorio Git, por ejemplo) se
rechaza; nunca se responde con el estado de otro repositorio. Sin `root`, estas herramientas
responden para la ventana del servidor, como antes; los recursos `git-status` y `reviews`
siempre lo hacen.

Editora no adivina el repositorio a partir de lo que el agente abrió por última vez: un
servidor atiende a todos los clientes conectados, así que una sesión de CLI que revisa un worktree
y una sesión de escritorio en otro se desviarían las respuestas mutuamente. Nada de un [archivo cifrado](/docs/encrypted-files)
llega a un agente: `read_buffer` lo rechaza, `find_in_files` y `todo_scan`
lo dejan fuera, y `get_selection` no da ningún texto seleccionado dentro de él.

`open_file` selecciona un archivo donde ya está abierto, o lo abre en la ventana
cuya **carpeta de proyecto** lo contiene. Cuando ninguna ventana lo tiene, un archivo de un **repositorio
Git** se abre igualmente, sin que tengas que hacer nada: el repositorio pasa a ser un
proyecto en una ventana propia, como lo haría **Abrir carpeta**, y la ventana
pasa al frente para que veas lo que abrió el agente. `add_review_comment` hace lo
mismo con un archivo que no tiene ninguna ventana, antes de escribir el comentario. Revisar una rama
activa en otro worktree simplemente funciona. Con los proyectos desactivados, el archivo
se abre en la ventana del servidor.

Abrir un repositorio así no concede confianza a nada: sus servidores de lenguaje, su compilación y sus
configuraciones de ejecución esperan tu confianza como cualquier carpeta que abras. `open_file`
rechaza un archivo que no está en **ningún repositorio Git ni en ningún proyecto abierto** (como un archivo
de tu carpeta personal), un archivo de un repositorio que contiene tu carpeta personal (un
repositorio de dotfiles), los metadatos del control de versiones como `.git/` y la
[carpeta de configuración](/docs/configuration) de Editora. Un enlace cuenta según adónde lleva. Una
petición rechazada le dice al agente que tienes que abrir el archivo tú.

Los archivos que abres tú, estén donde estén, el agente los puede leer y editar
como cualquier otro búfer abierto, con una excepción: `edit_buffer` y
`save_buffer` rechazan un búfer cuyo archivo está en la
[carpeta de configuración](/docs/configuration) de Editora, en metadatos del control de versiones como
`.git/`, o en la carpeta `.editora/` propia de un proyecto. Los ajustes, los mapas de teclado, los complementos
y los hooks de Git pueden hacer que el editor o Git ejecuten comandos, y la carpeta
`.editora/` de un proyecto contiene sus comandos de servidores de lenguaje, las configuraciones de ejecución compartidas y
las revisiones, que Editora ejecuta en tu siguiente reinicio o ejecución; así que ninguno de ellos se
escribe en nombre de un agente, tampoco a través de un enlace. Un agente puede seguir leyéndolos,
y `propose_edit` también los rechaza. El
[Agente de IA](/docs/ai#ai-agent) tiene el mismo límite.

### Complementos y confianza

Activar complementos e instalarlos son decisiones tuyas, nunca de un agente,
y también lo es confiar en una carpeta. `execute_command` rechaza todo comando cuyo id
menciona la confianza (como `workspace.trustFolder` y
`lsp.trustProjectSettings`) y los deja fuera de `list_commands`.
`execute_command` rechaza **Ver: Alternar complementos** (`view.togglePlugins`) y
todos los comandos **Complementos:**: explorar e instalar (`plugins.browse`,
`plugins.installFromDisk`), el requisito de registro firmado
(`plugins.toggleRequireSignature`) y la dirección del registro
(`plugins.setRegistryUrl`). Se dejan fuera de `list_commands`, y una petición
rechazada le dice al agente que te pida que lo ejecutes tú. Quitar un complemento solo se hace desde
Ajustes → Complementos, y `edit_buffer` y `save_buffer` rechazan los archivos de la
carpeta de complementos y `plugins.json`, que están en la carpeta de configuración.

`execute_command` también rechaza los comandos que deciden lo que un agente puede hacer
sin preguntar: los interruptores de aprobación de MCP (`mcp.toggleEditApproval`,
`mcp.toggleCommandApproval`), activar o desactivar MCP o la conexión de Claude Code,
dar al Agente de IA las herramientas de Editora, y las redes de seguridad de las que depende una edición:
el modo de solo lectura, el Historial local, la recuperación tras fallos, el guardado como administrador, la ejecución
remota y las imágenes remotas. También se dejan fuera de `list_commands`.

Un agente sí puede ejecutar los comandos que añade un complemento activado.

### Comprobación de argumentos

Cada herramienta valida sus argumentos antes de hacer nada:

- Un argumento que la herramienta no define se rechaza, con los nombres aceptados en el
  error, para que un argumento mal escrito no se ignore sin avisar.
- Una `path` debe ser absoluta. Una ruta vacía o relativa se rechaza. Las herramientas que
  aceptan una `path` opcional usan el búfer activo cuando se omite.

## Activación y conexión

1. Actívalo en **Ajustes → Servidor MCP** (o ejecuta **Ver: Alternar el servidor MCP**,
   `view.toggleMcp`) y acepta el aviso de seguridad.
2. Haz clic en **Copiar comando de conexión** en la página de Ajustes, haz clic en el indicador
   **MCP** de la barra de estado o ejecuta **MCP: Copiar comando de conexión** (`mcp.copyEndpoint`).
   Copia una línea como esta, con el lanzador de tu instalación:

   ```bash
   claude mcp add --scope user editora -- editora mcp
   ```

   Pégala una vez en un terminal. Claude Code inicia entonces
   [`editora mcp`](/docs/cli#connecting-an-agent-over-mcp), que hace de relé hacia el
   editor en ejecución y lo vuelve a encontrar tras un reinicio o un token nuevo, así que no hay
   nada que volver a configurar. Con `--scope user` funciona en todas las carpetas en las que
   ejecutes Claude Code.
3. La fila **Servidor** de la página muestra **En marcha en** la URL del endpoint, o **Apagado**.
   El endpoint también se escribe en `mcp-endpoint.json`, en tu
   [carpeta de configuración](/docs/configuration), para que se pueda descubrir.

Si Claude Code arranca antes que Editora, o el servidor está desactivado, sigue viendo las
herramientas, y cada llamada responde que hay que iniciar Editora con su servidor MCP
activado.

### El complemento de Claude Code

En lugar de `claude mcp add`, puedes instalar el complemento de Claude Code de Editora. Configura
`editora mcp` por ti y añade dos skills: una para revisar un cambio y dejar
los hallazgos como [comentarios de revisión](/docs/code-review), y otra para editar los archivos que
tienes abiertos sin perder los cambios sin guardar. Desde la raíz de una copia de Editora:

```bash
claude plugin marketplace add ./integrations/claude-code
claude plugin install editora@editora
```

Si `editora` no está en tu `PATH`, añade `--config editora_bin=` y el lanzador
que muestra **Copiar comando de conexión**. Las skills aprueban de antemano solo las herramientas de
solo lectura de Editora: Claude Code sigue preguntando antes de usar una que cambia algo.

El complemento llega al Editora que usa la carpeta de configuración habitual. Para llegar a uno
iniciado con `--dev`, inicia Claude Code con `EDITORA_DEV=1` definido; para uno iniciado
con otra carpeta de configuración, define `EDITORA_CONFIG_DIR` con esa carpeta (como quizá
ya hagas para Editora). El servidor y los hooks del complemento los transmiten.

Los hooks del complemento avisan a Editora cuando Claude Code está a punto de cambiar un archivo y
cuando termina su turno, así que **Agente: Revisar cambios** muestra cada turno. Un turno que
interrumpes termina cuando envías el siguiente prompt; que termine un subagente no termina
el turno.

### Conectarse por HTTP

Para un agente que se conecta a una URL en lugar de iniciar un programa, **Copiar comando
HTTP** (**MCP: Copiar comando HTTP**, `mcp.copyHttpEndpoint`) copia un
comando `claude mcp add --transport http` con la URL del endpoint y el token. Ese
comando solo es válido hasta que el servidor se detiene o recibe un token nuevo: vuelve a copiarlo
tras un reinicio.

![Ajustes en la página Servidor MCP: el interruptor Activar el servidor MCP activado, y la fila Servidor con En marcha en un endpoint http://127.0.0.1 y los botones Copiar comando de conexión y Nuevo token](/screenshots/docs/settings-mcp.png "Ajustes → Servidor MCP mientras el servidor está en marcha, con el botón que copia el comando de conexión.")

## Claude Desktop

Claude Desktop puede usar las mismas herramientas mediante la extensión **Editora** de
[`integrations/claude-desktop`](https://github.com/adriandeleon/Editora/tree/master/integrations/claude-desktop).
Abre su `editora.mcpb` con Claude Desktop y, cuando te pida el
**Editora command**, deja `editora` o indica la ruta completa que muestra **Copiar comando de
conexión**. Editora debe estar en marcha, con el servidor MCP activado. Para
un Editora iniciado con `--dev`, activa el ajuste **Development
instance** de la extensión; para uno iniciado con otra carpeta de configuración, indica esa
carpeta como su **Config folder**.

## La conexión de IDE de Claude Code (experimental)

Claude Code también puede conectarse a un editor como lo hacen sus complementos de VS Code y
JetBrains. **Ajustes → Servidor MCP → Dejar que Claude Code se conecte como a un IDE**
(o **Claude Code: Alternar la conexión de IDE (experimental)**) lo activa para cada ventana,
junto con el interruptor del servidor MCP:

- La ventana escribe un archivo de bloqueo en `~/.claude/ide` (`$CLAUDE_CONFIG_DIR/ide`
  cuando está definido). El archivo nombra la carpeta de proyecto de la ventana y contiene un
  token aleatorio, y solo tú puedes leerlo. Cerrar la ventana o desactivar el
  ajuste elimina el archivo.
- En Claude Code, ejecuta `/ide` y elige Editora. Un `claude` iniciado en uno de los
  terminales de Editora se conecta por sí solo a la ventana de ese terminal.
- Cuando Claude Code te pide permiso para una edición, el cambio se abre en
  Editora como una pestaña de diff **Propuesta**. **Aceptar** deja que Claude Code escriba el
  cambio, y tu archivo abierto lo muestra; **Rechazar** lo descarta. Un archivo que Claude
  Code está creando aparece como nuevo. Si respondes en Claude Code, la pestaña
  se cierra. En el modo automático Claude Code no pregunta, así que no se abre ningún diff.
- Lo que seleccionas se envía a Claude Code a medida que lo seleccionas, para que sepa qué
  significa «esto». **Claude Code: Enviar selección** envía las líneas seleccionadas como una
  @-mención. Claude Code también puede pedir los archivos abiertos, los diagnósticos (con
  sus rangos) y el estado de modificación, y puede abrir y guardar archivos.

Anthropic no documenta esta conexión. Editora sigue el comportamiento de los complementos
tal como otros lo han descrito, así que una actualización de Claude Code puede romperla.
El servidor MCP y `editora mcp` siguen siendo la vía admitida.

## Seguridad

El servidor solo escucha en loopback (nunca en la red), exige el token
bearer, permanece desactivado hasta que lo activas y antes muestra un aviso de seguridad.
`open_file` solo abre archivos de proyectos abiertos y de repositorios Git, nunca uno
de los archivos propios de tu carpeta personal, y las herramientas de escritura rechazan la carpeta de configuración
y los metadatos del control de versiones (consulta
[A qué archivos puede llegar un agente](#which-files-an-agent-can-reach)). Aun así,
`execute_command` puede ejecutar casi cualquier comando (no los de complementos ni de confianza;
consulta [Complementos y confianza](#plugins-and-trust)), así que se pregunta por cada uno antes
salvo que lo desactives (consulta [Comandos que ejecuta un agente](#commands-an-agent-runs)),
y las ediciones de los agentes se te muestran antes. Conecta solo agentes en los que confíes.
Ninguna herramienta MCP puede leer el texto de un
[archivo cifrado](/docs/encrypted-files#what-editora-keeps-out-of-an-encrypted-file) abierto. El modo
de interfaz simple lo desactiva.

`mcp-endpoint.json` contiene la URL del endpoint **y el token bearer**. Donde el
sistema de archivos admite permisos POSIX (o sea, no en Windows), Editora restringe el
archivo a tu cuenta de usuario. Elimina el archivo cuando el servidor se detiene y lo deja
fuera de Exportar configuración. El token es lo único que impide que otro
programa de tu equipo maneje el editor, así que cualquier programa que pueda leer
ese archivo puede conectarse. El puerto y el token son nuevos cada vez que se inicia el servidor.
`editora mcp` los lee del archivo en cada mensaje, así que un agente configurado
con el comando de conexión sigue funcionando; uno configurado con el comando HTTP lo necesita
de nuevo. El comando de conexión en sí no contiene ningún token.

**Nuevo token** en Ajustes → Servidor MCP sustituye el token mientras el servidor sigue
en marcha en el mismo puerto, y reescribe `mcp-endpoint.json`. Todo agente configurado
con el comando HTTP se rechaza a partir de entonces, y sus flujos de notificaciones abiertos
se cierran; dale el comando nuevo. Los agentes conectados mediante `editora mcp` recogen
el token nuevo por sí solos: el token antiguo sigue funcionando hasta que el archivo contiene
el nuevo.

`editora mcp` solo envía el token a una dirección `http://` simple en la interfaz
de loopback de este equipo; ignora un archivo de endpoint que nombre cualquier otra.

Una petición enviada por una página web (una cuyo `Origin` no es este equipo) se
rechaza, incluso con el token, así que un sitio abierto en tu navegador no puede llegar al
editor.

Comandos: `view.toggleMcp`, `mcp.copyEndpoint`, `mcp.copyHttpEndpoint`.

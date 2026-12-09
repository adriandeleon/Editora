---
title: Revisión de código
description: "Comenta líneas de los archivos de tu repositorio, sugiere cambios y responde, resuelve o descarta hilos de revisión, en el editor y en las comparaciones."
source: 53ce029cbda3
---

Editora te permite revisar el código allí donde lo lees. Un **hilo de revisión** es un
comentario sobre una o varias líneas de un archivo de un repositorio Git, con las respuestas
que ha recibido. Los hilos siguen a sus líneas a medida que el archivo cambia, y avisan cuando el código
del que trataban ya no está. Son tuyos y se quedan en este equipo salvo que
elijas [guardarlos en el proyecto](#keeping-threads-in-the-project).

## Comentar líneas

Selecciona las líneas (o pon el cursor en una) y ejecuta **Añadir comentario de revisión**
(`review.addComment`), desde la paleta de comandos o el menú contextual del
editor. Escribe el comentario en el cuadro que se abre; es Markdown. **Comentar**
lo guarda.

**Sugerir cambio** (`review.suggestChange`) empieza el comentario con las
líneas seleccionadas en un bloque de sugerencia, como en GitHub:

````markdown
Use a clearer name.

```suggestion
    int retryCount = 3;
```
````

Edita las líneas dentro del bloque para dejarlas como deberían quedar. Cualquier comentario puede
llevar una sugerencia de esta forma, también una respuesta.

## Leer y responder un hilo

Un hilo aparece como un marcador después de su última línea, como el code lens de un
servidor de lenguaje: `💬 2 · Use a clearer name.` indica el número de comentarios y el comienzo
del primero. Haz clic en él, o ejecuta **Mostrar hilo de revisión** (`review.showThread`) con
el cursor en sus líneas, para abrir su tarjeta bajo las líneas. La tarjeta muestra cada
comentario con su autor y su hora, y lo que propone una sugerencia. Desde ella
puedes:

| Botón | Qué hace |
| --- | --- |
| **Responder** | Añade lo que escribiste en el cuadro. Responder a un hilo resuelto o descartado lo vuelve a abrir. |
| **Resolver** / **Reabrir** | Marca el hilo como terminado, o como ya no terminado. |
| **Descartar…** | Cierra el hilo sin actuar sobre él, con el motivo que indiques. El motivo se conserva. |
| **Aplicar sugerencia** | Sustituye las líneas del hilo por la última sugerencia, como una sola edición que Deshacer revierte, y resuelve el hilo. No se guarda nada hasta que guardas. |
| **Editar** | Cambia tu último comentario del hilo. |
| **Eliminar** | Elimina el hilo y todos sus comentarios, después de preguntar. |

**Siguiente comentario de revisión** (`review.next`) y **Comentario de revisión anterior**
(`review.previous`) mueven el cursor de hilo en hilo por el archivo, y
vuelven al principio al llegar a los extremos.

![Un hilo de revisión abierto sobre la línea 50 de Shelf.java: la ruta y la línea, el comentario Round the subtotal to cents before it goes into total con su autor y su hora, un campo de respuesta y los botones Responder, Resolver, Descartar, Aplicar sugerencia, Corregir con el agente, Editar y Eliminar](/screenshots/docs/review-comment.png "El hilo de un comentario, abierto en su línea.")

## Cuando el código cambia

Un hilo está anclado al texto de sus líneas y a un poco de lo que las rodea,
como lo está una [nota personal](/docs/bookmarks-notes). Las ediciones mueven su marcador
con las líneas; cuando guardas, el hilo se conserva donde están ahora sus líneas.
Cuando sus líneas se cambian o se eliminan, el hilo queda **obsoleto**: su tarjeta
lo indica, y **Aplicar sugerencia** se rechaza, ya que las líneas que sustituiría
no están. Si las líneas vuelven, con un deshacer o una reversión, también vuelve el
hilo.

Un archivo que renombras o mueves en la ventana de herramientas Proyecto se lleva sus hilos consigo,
y lo mismo ocurre con una carpeta. **Guardar como** crea una copia sin hilos propios: el
original los conserva.

## En una comparación

En una comparación lado a lado cuyo lado es tu archivo tal como está en disco (un archivo
comparado con HEAD, una rama o una revisión, o un cambio del árbol de trabajo), el margen
de ese lado marca las líneas que tienen un hilo. Un clic en la marca abre el
archivo en el hilo con su tarjeta. **Añadir comentario de revisión** y **Sugerir
cambio** también funcionan ahí, con el cursor o la selección en el lado de tu archivo.

## Revisar varios archivos

Una revisión de varios archivos (**Revisar cambios de trabajo**, **Revisar cambios
preparados**, un stash, dos revisiones o un archivo de parche) los enumera por tipo: código fuente
primero, después pruebas, configuración, documentación y archivos generados como los archivos de bloqueo
y la salida minificada o compilada. Dentro del código fuente y dentro de las pruebas, un archivo que
otro archivo de la revisión usa va antes que ese archivo, así que lees lo que se
usa antes de lo que lo usa: un archivo cuenta como usado cuando otro lo nombra (su nombre
de archivo sin la extensión, como palabra completa). Los archivos de texto plano y los archivos cuyos
nombres tienen menos de tres caracteres quedan fuera de esto, y los archivos que
se usan entre sí, o que no usan nada, conservan su orden.

Los archivos generados están ocultos al principio: **Mostrar N archivos generados** bajo la lista
los vuelve a mostrar, atenuados, y **Ocultar archivos generados** los oculta de nuevo. Una revisión
que solo contiene archivos generados los muestra todos. Cuando la revisión tiene más de un
tipo, un pequeño encabezado marca dónde empieza cada tipo.

**Diff: Pedir al agente un recorrido por la revisión** envía los diffs de la revisión, en ese
orden, al [Agente de IA](/docs/ai) y le pregunta qué hace el cambio, dónde es
más probable que esté mal y en qué orden leerlo. Se le pide al agente que no
cambie ningún archivo. Cuando el Agente de IA está desactivado pero las Acciones de IA están activadas, el mismo
recorrido lo escriben las Acciones de IA; con ambos desactivados, la barra de estado
dice qué activar. Se envían hasta 80.000 caracteres de diff; el prompt dice
cuántos archivos quedaron fuera.

**Diff: Recorrido por la revisión con acciones de IA** siempre usa las Acciones de IA (el
proveedor y el modelo de Ajustes → Acciones de IA): el recorrido se va escribiendo en una nueva
pestaña `walkthrough.md` que se muestra como vista previa de Markdown, como **IA: Explicar
selección**, y termina con el proveedor y el modelo que lo escribieron.

## Archivos vistos

Una revisión de varios archivos (**Revisar cambios de trabajo**, **Revisar cambios
preparados**, un stash o dos revisiones) tiene una casilla junto a cada archivo para marcarlo como visto,
y cuenta los archivos vistos hasta el momento. Marcar el archivo que estás leyendo pasa
al siguiente que no has visto. **Diff: Marcar archivo de la revisión como visto**
hace lo mismo desde el teclado.

Las marcas se guardan por repositorio en la carpeta de configuración de Editora, nunca en el
proyecto, así que una revisión que vuelves a abrir las recuerda. Un archivo cuya comparación cambió
desde que lo marcaste vuelve a aparecer como no visto. Para las pull requests, consulta
[GitHub](/docs/github): sus marcas son las de GitHub.

## La ventana Comentarios de revisión

**Ventana de herramientas: Comentarios de revisión** (`tool.reviews`) enumera los hilos del
repositorio del archivo activo, por archivo. Escribe para filtrar por ruta, texto o autor.
**Resueltos y descartados** muestra también esos. **Enter** o un doble clic abre
un hilo en sus líneas con su tarjeta, **Delete** lo elimina, y el menú de cada fila
tiene **Abrir**, **Resolver** o **Reabrir**, y **Eliminar**.

![Shelf.java con un marcador de comentario y sus primeras palabras al final de la línea 50, y la ventana Comentarios de revisión a la derecha con ese hilo abierto bajo su archivo, un campo de filtro y un interruptor Resueltos](/screenshots/docs/review-comments-window.png "La ventana Comentarios de revisión enumera los hilos del proyecto por archivo.")

## Agentes

Un agente conectado por [MCP](/docs/mcp#review-comments), como Claude Code,
puede leer los hilos, añadir los suyos en las líneas que revisó, responder y resolver un
hilo cuando ha hecho lo que el hilo pide, con una nota que lo indica. Sus
comentarios llevan su nombre; un hallazgo que marca con una gravedad la muestra primero,
`◆ IMPORTANT · Off by one`, y su tarjeta indica la categoría. Tú los respondes, resuelves
o descartas como cualquier otro hilo.

En Claude Code, `/mcp__editora__review_changes` le pide que revise tus
cambios sin confirmar y deje aquí sus hallazgos, y
`/mcp__editora__fix_open_comments` le pide que trabaje los hilos abiertos uno a uno
(consulta [Prompts de MCP](/docs/mcp#prompts)).

## Hallazgos

Un hallazgo es un hilo que un agente marcó con una gravedad: bloqueante, importante,
menor o detalle. **Hallazgos** en la ventana Comentarios de revisión
(`review.toggleFindings`) enumera solo esos, de todos los archivos juntos, los más
graves primero. El menú de cada fila, como la tarjeta, tiene:

| Fila | Qué hace |
| --- | --- |
| **Corregir con el agente** | Envía al panel del [Agente de IA](/docs/ai#ai-agent) qué corregir: el archivo y sus líneas tal como están ahora, cada comentario y la sugerencia si la hay. Resuelve el hilo una vez hecho. |
| **Copiar instrucción de corrección** | Copia el mismo texto, para pegarlo en un agente en un terminal, como Claude Code. Incluye el id del hilo, para que un agente con las herramientas MCP de Editora pueda resolver el hilo por sí mismo. |
| **Descartar…** | Cierra el hallazgo con tu motivo. |

**Corregir hilo de revisión con el agente** (`review.fixWithAgent`) y **Copiar instrucción
de corrección** (`review.copyFixPrompt`) hacen lo mismo con el hilo del cursor.
Funcionan con cualquier hilo, también con un comentario tuyo.

Un hallazgo descartado sigue descartado: a un agente que intenta añadir un hallazgo en
las mismas líneas otra vez se le rechaza y se le comunica tu motivo.

### Enviar todos tus comentarios a la vez

**Enviar comentarios de revisión al agente** (`review.sendWaitingToAgent`, en IA →
Revisar con el agente, y **Enviar al agente** en la parte superior de la ventana Comentarios de revisión) envía al Agente
de IA cada hilo abierto del repositorio que estás revisando cuya última palabra es
tuya, en un solo mensaje, archivo por archivo y línea por línea. Comenta las líneas de una
comparación a medida que la lees y después envíalos todos: las correcciones del agente vuelven como su
siguiente turno, que revisas como cualquier otro. El botón cuenta los hilos
en espera. Cada hilo se envía una vez; respóndelo (después de que el agente haya contestado, por ejemplo)
y vuelve a quedar en espera. El propio hallazgo de un agente no se le devuelve hasta que
respondes. Resuelve cada hilo una vez hecho.

## Guardar los hilos en el proyecto

Los hilos se guardan en `reviews.json` en la
[carpeta de configuración](/docs/configuration) de Editora, por repositorio: privados para ti y este
equipo. Activa **Ajustes → Git → Guardar los comentarios de revisión en el proyecto** para
guardar los hilos de cada repositorio en su propio `.editora/reviews.json`,
que puedes confirmar y compartir. Los hilos ya escritos se quedan donde se
escribieron.

Todas las ventanas comparten una copia de los hilos de un repositorio. Cuando el archivo cambia
en disco (un pull, un cambio de rama, el commit de un compañero), tus cambios se fusionan
con él hilo por hilo y comentario por comentario, así que no se pierden los de ningún lado. Si
el archivo no se puede leer, por ejemplo porque una fusión dejó marcadores de conflicto en
él, o lo escribió un Editora más reciente, Editora nunca lo sobrescribe: la barra de estado
dice por qué, tus comentarios nuevos se conservan en memoria y se añaden al archivo
cuando se puede volver a leer (la próxima vez que abras uno de los archivos del
repositorio).

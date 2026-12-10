---
title: GitLab (alfa)
description: "Merge requests, issues y pipelines a través de tu propia CLI glab: revisa, obtén, crea, aprueba, comenta y lee los jobs fallidos."
source: 228a9646f752
---

> **Alfa.** La integración de GitLab es nueva y tiene asperezas. Está **desactivada de forma
> predeterminada**: actívala en **Ajustes → Control de versiones → GitLab** (marcada como
> *Alfa*) o con **GitLab: Alternar compatibilidad** (`view.toggleGitlab`).

Editora se comunica con GitLab a través de la [CLI `glab`](https://gitlab.com/gitlab-org/cli)
que ya tienes instalada y con la sesión iniciada. **Editora nunca maneja un token.**
Ejecuta `glab`, igual que la [integración de GitHub](/docs/github) ejecuta `gh`, así que
funcionan tanto gitlab.com como las instancias de GitLab autogestionadas, sin ninguna configuración
de hosts propia.

Funciona como la integración de GitHub, con las palabras de GitLab: una **merge request**
donde GitHub tiene una pull request, un **pipeline** donde GitHub tiene una ejecución de workflow,
y los **jobs** del pipeline del head donde GitHub tiene comprobaciones. Todo lo que sigue y que
no se describe aquí funciona como dice la [página de GitHub](/docs/github).

Una vez activada, permanece invisible hasta que se cumple todo esto:

1. La [compatibilidad con Git](/docs/git) está activada.
2. `glab` está en tu `PATH` (o su ubicación está establecida en **Comando / ruta de glab** en
   la página de Ajustes, o con **GitLab: Fijar el comando glab…**, `gitlab.setCommand`).
3. `glab` tiene la sesión iniciada (`glab auth status`).
4. Uno de los remotos del repositorio apunta a un host de GitLab: un host con `gitlab`
   en su nombre, o cualquier host en el que `glab` tenga una cuenta.
5. El repositorio tiene una merge request abierta, una issue abierta o un pipeline.

Si alguna de estas condiciones falla, la ventana de herramientas GitLab y el indicador de la barra de estado no
aparecen, y cada comando indica el motivo.

## Iniciar sesión

La autenticación se hace fuera del editor. Ejecuta:

```bash
glab auth login
```

Para una instancia autogestionada, añade `--hostname gitlab.example.com`. Después ejecuta
**GitLab: Actualizar** (`gitlab.refresh`), o simplemente usa cualquier comando de GitLab: un
comando que encuentra que `glab` falta o no tiene la sesión iniciada lo vuelve a comprobar.

## La ventana de herramientas GitLab

**Ventana de herramientas: GitLab** (`tool.gitlab`) abre una ventana como la de GitHub, con
cuatro segmentos:

- **Merge requests**: un doble clic (o **Revisar diff**) abre la merge request en
  una pestaña de revisión; **Obtener** ejecuta `glab mr checkout`.
- **Issues**: se abren en el navegador.
- **Ejecuciones** (los pipelines): **Ver registro de fallos** imprime el registro de los jobs fallidos del pipeline
  (no los que tienen permitido fallar) en la pestaña CI de la consola Salida; **Volver a ejecutar los jobs
  fallidos** reintenta sus jobs fallidos y cancelados; **Volver a ejecutar** inicia un nuevo
  pipeline en la misma rama o etiqueta; **Cancelar ejecución** pregunta antes. Un pipeline
  que espera un job manual se muestra como en espera; se inicia en GitLab.
- **Lista de pendientes**: tus tareas pendientes de GitLab para este proyecto; consulta
  [La lista de pendientes](#the-to-do-list).

El filtro de estado, **Míos** (las merge requests y las issues que abriste tú), el
cuadro de filtro, su búsqueda en GitLab y **cargar más** funcionan como en GitHub.

## La lista de pendientes

El segmento **Lista de pendientes** (**GitLab: Mostrar la lista de pendientes**,
`gitlab.showNotifications`, también en Git ▸ GitLab) es el equivalente en GitLab de
las notificaciones de GitHub. Enumera tus tareas pendientes solo para este proyecto
(`glab api todos?project_id=:id`), de la más reciente a la más antigua; las de otros proyectos se quedan
en GitLab. Cada fila muestra un punto mientras la tarea está pendiente, de qué trata
(merge request, issue, commit, épica, diseño, alerta, …), su título, por qué se
creó (revisión solicitada, asignada, mención, dirigida a ti, pipeline fallido,
aprobación requerida, no se puede fusionar, añadida por ti, …) y hace cuánto
cambió. El selector de estado alterna entre **Pendientes** y **Todos**, que también
enumera las ya hechas.

Un doble clic o `Enter` abre la tarea: una merge request abre su pestaña de revisión, como
hace su fila en Merge requests, y cualquier otra cosa se abre en GitLab en tu
navegador. Abrir una tarea pendiente la marca como hecha en GitLab. El menú de la fila ofrece
**Marcar como hecha**, abrir en GitLab y copiar la URL.

- **GitLab: Marcar como hecha la tarea seleccionada** (`gitlab.markNotificationRead`)
  marca como hecha la tarea seleccionada sin abrirla.
- **GitLab: Marcar como hechas todas las tareas de este proyecto**
  (`gitlab.markAllNotificationsRead`) marca como hechas las tareas pendientes de este proyecto,
  una a una, y después las vuelve a enumerar. El propio «marcar todas como hechas» de GitLab
  también marcaría como hechas las tareas de todos los demás proyectos, así que no se usa. Una tarea que
  llega mientras esto se ejecuta se queda pendiente.

La lista de pendientes necesita un token de `glab` con el alcance `api`. Cuando GitLab rechaza
el token por su alcance, el segmento lo indica; vuelve a iniciar sesión con `glab auth login`
usando un token así. Cualquier otro rechazo (un proyecto que no puedes ver, una cuenta
bloqueada) se muestra tal como lo da GitLab. Editora no consulta periódicamente las tareas pendientes ni muestra un distintivo para ellas.

## Los jobs y los artefactos de un pipeline

El menú de la fila de un pipeline también tiene **Mostrar jobs…** y **Descargar artefactos…**, para
cualquier pipeline, sea cual sea su estado. Están en la paleta como **GitLab: Mostrar los jobs
del pipeline seleccionado** (`gitlab.showRunJobs`) y **GitLab: Descargar los artefactos del
pipeline seleccionado** (`gitlab.downloadRunArtifacts`).

**Mostrar jobs…** enumera los jobs del pipeline, cada uno con su etapa, su estado y cuánto
duró (o *en curso*, *sin empezar*). Elige uno para ver su **registro completo** en
la pestaña CI, tal como está en ese momento, con los mismos marcos de pila clicables y el
mismo final de 3.000 líneas que un registro de fallos. Es la forma de entrar en un job que pasó, o en un job de
un pipeline que sigue en marcha. Un job reintentado se muestra una sola vez, con su último intento.

**Descargar artefactos…** enumera los jobs del pipeline que guardaron un archivo de artefactos,
cada uno con el nombre de su job y el tamaño del archivo. Elige uno y escoge una
carpeta: Editora descarga el archivo de ese job
(`glab api projects/:fullpath/jobs/<id>/artifacts`) y lo desempaqueta allí, en una carpeta con
el nombre del job, y la barra de estado dice dónde. El archivo se obtiene por el
id del job, así que siempre es el job de este pipeline, no el último con ese nombre en
la rama. Un archivo con una entrada que acabaría fuera de esa carpeta (una
ruta `../`, una ruta absoluta o una ruta a través de un enlace simbólico) se rechaza
entero, y no se desempaqueta nada. Un archivo que ha pasado su fecha de caducidad aparece como
*caducado* y no se descarga, porque GitLab ya no tiene sus archivos.

## Revisar una merge request

La pestaña de revisión muestra la descripción y los archivos modificados de la merge request, leídos
desde la API de GitLab. **Enviar revisión…** ofrece **Comentar** y **Aprobar** (GitLab
no tiene una revisión de «solicitar cambios» que un cliente de la API pueda enviar). Una revisión desde la pestaña
queda fijada al commit head que cargó: los comentarios de línea que redactaste en los diffs de sus
archivos se envían como discusiones de diff en esas líneas, luego el comentario y luego la
aprobación, que GitLab rechaza si mientras tanto se enviaron commits nuevos. Cuando el
head se ha movido antes de que envíes, no se envía nada y la línea de estado dice que
actualices.

Las discusiones de diff que ya tiene la merge request se marcan en sus líneas, con
**Responder** y **Resolver** / **Reabrir**. Una discusión situada en un head anterior se
enumera como obsoleta, con su línea original.

GitLab no guarda ninguna marca de «visto» por usuario que `glab` pueda leer, así que la pestaña de revisión
no tiene casillas **Vista** ni enlace **Cambios desde tu última revisión**.

## Estado del pipeline en la barra de estado

En una rama con una merge request abierta, la barra de estado muestra los jobs de su
pipeline del head, resumidos como en GitHub (✓, ✗ u ○ con los recuentos), y consulta
periódicamente mientras alguno está pendiente. Las merge requests se escriben como las escribe GitLab
(`!12`), aquí y en cualquier otra parte de Editora. Haz clic en él (o ejecuta **GitLab: Mostrar comprobaciones de la merge request**,
`gitlab.showChecks`) para ver la lista de jobs, con un enlace a cada uno y el registro de uno
fallido.

## Crear una merge request

**GitLab: Crear merge request…** (`gitlab.createPr`) abre el mismo formulario que en
GitHub, rellenado a partir de los commits de la rama y de la plantilla predeterminada del proyecto
(`.gitlab/merge_request_templates/Default.md`). La rama de destino, el borrador,
los revisores, los asignados y las etiquetas van a `glab mr create`; la descripción va por
su entrada estándar.

## Abrir en GitLab

**GitLab: Abrir archivo en GitLab** (`gitlab.openOnGitLab`) abre el archivo activo en
la línea del cursor en la rama actual.

## Límites conocidos de la versión alfa

- Los textos en idiomas distintos del inglés se adaptaron a partir de los de GitHub y necesitan la revisión
  de un hablante nativo.
- Una merge request de un proyecto cuya instancia se alcanza en un puerto no predeterminado
  se revisa a través del remoto que elige `glab`, no de la propia dirección de la
  merge request.
- Una instancia de GitLab instalada bajo una subruta (`example.com/gitlab/…`) todavía no
  se admite para las revisiones.

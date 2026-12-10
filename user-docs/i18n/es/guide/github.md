---
title: GitHub
description: "Revisa, obtén y crea pull requests, envía revisiones, sigue las comprobaciones de CI y lee los registros de CI fallidos, todo a través de tu propia CLI gh."
source: 334ebb1c0733
---

Editora se comunica con GitHub a través de la [CLI `gh`](https://cli.github.com) que
ya tienes instalada y con la sesión iniciada. **Editora nunca maneja un token.**
Ejecuta `gh`, igual que la [integración de Git](/docs/git) ejecuta
`git`, así que todo lo que `gh` puede alcanzar lo alcanza Editora, incluido GitHub
Enterprise, sin ninguna configuración de hosts propia.

Está **activada de forma predeterminada**, pero se activa sola, así que permanece invisible hasta que se cumple
todo esto:

1. La integración de GitHub está activada en **Ajustes → Control de versiones → GitHub**,
   y la [compatibilidad con Git](/docs/git) está activada.
2. `gh` está en tu `PATH` (o su ubicación está establecida en **Comando / ruta de gh** en
   esa página de Ajustes, o con **GitHub: Fijar el comando gh…**, `github.setCommand`;
   una ruta con espacios funciona). Cuando no se ejecuta nada en la ruta que estableciste, la
   fila **Detectado** de la página dice **No hay gh en** esa ruta.
3. `gh` tiene la sesión iniciada (`gh auth status`).
4. Uno de los remotos del repositorio apunta a un host de GitHub.
5. El repositorio tiene una pull request, una issue o una ejecución de workflow abierta.

Si alguna de estas condiciones falla, la ventana de herramientas y el indicador de la barra de estado no aparecen, y
cada comando indica el motivo.

### Requisitos y hosts

- **`gh` 2.50 o posterior** es necesario para el [indicador de comprobaciones de la
  barra de estado](#ci-checks-in-the-status-bar) y para **GitHub: Mostrar comprobaciones de la
  pull request**. Con un `gh` más antiguo todo lo demás funciona; Ajustes, Doctor y el
  comando de comprobaciones indican qué versión hace falta.
- **`gh` 2.81 o posterior** es necesario para el nombre de la cuenta en la
  [fila de información](#the-info-row) de la ventana de herramientas.
- **Cualquier remoto cuenta**, no solo `origin`, y se reconocen las dos formas de URL,
  incluida la forma scp sin usuario (`github.example.com:org/repo`).
- **Alias de host SSH y puerto 443**: un remoto como `git@github-work:org/repo.git`,
  cuyo host es un alias `Host` de `~/.ssh/config` (dos cuentas en un mismo sitio), se
  reconoce por el host que representa el alias, tal como lo indica `ssh -G` (en la
  máquina en la que está el repositorio, para una carpeta remota). La dirección de
  SSH sobre 443 de GitHub, `ssh.github.com`, cuenta como github.com. Después de editar
  `~/.ssh/config`, o un archivo que este incluye con `Include`, los nuevos alias se
  detectan solos; **GitHub:
  Actualizar** vuelve a preguntar a `ssh`.
- **GitHub Enterprise**: un host se trata como GitHub cuando `gh` tiene una cuenta en
  él, así que un host Enterprise para el que ejecutaste `gh auth login --hostname` funciona como
  github.com.
- **Carpetas remotas**: un repositorio en una [carpeta remota](/docs/remote) usa el
  propio `gh` del host, con la sesión iniciada allí (se puede establecer un comando **GitHub CLI** por host
  en Ajustes → Remoto). Los enlaces se siguen abriendo en tu navegador local.
- **Contenedores y WSL**: un proyecto cuyas herramientas [se ejecutan en un contenedor](/docs/remote#tools-in-a-container)
  o en una distribución de WSL usa el `gh` que hay allí, con la sesión iniciada allí.

### Cuando la compatibilidad con Git está desactivada o no se puede contactar con GitHub

GitHub funciona sobre la integración de Git. Con la compatibilidad con Git desactivada, todos los comandos de GitHub
indican que las funciones de GitHub necesitan la compatibilidad con Git y nombran el comando que la
activa (**Ver: Alternar compatibilidad con Git**, `view.toggleGit`).

Estar sin conexión no desactiva la integración. Si `gh` tiene una cuenta pero no se puede contactar con
GitHub para comprobar el inicio de sesión, los comandos y la ventana de herramientas siguen
disponibles, Ajustes muestra que no se pudo comprobar el inicio de sesión, y un comando
que sigue sin poder contactar con GitHub muestra el propio error de red de `gh`. Un inicio de sesión que
GitHub rechaza se indica como tal, con el consejo de ejecutar `gh auth refresh`.
Con cuentas en varios hosts, un repositorio en el host cuyo inicio de sesión fue
rechazado lo indica, con el comando para ese host (`gh auth refresh -h <host>`),
en lugar de que la ventana de herramientas simplemente siga oculta. Un fork con un remoto en ese host
y otro en un host con la sesión iniciada sigue funcionando, salvo que el remoto que usaría `gh`
(primero `upstream`, luego `github`, luego `origin`) sea el rechazado. Una organización que exige
inicio de sesión único (SAML) para el token de `gh` se indica una sola vez, con el consejo de
autorizar `gh`; Editora no sigue preguntando hasta que ejecutas **GitHub: Actualizar**.

## Iniciar sesión

La autenticación se hace fuera del editor. Ejecuta:

```bash
gh auth login
```

Editora lee el resultado, pero nunca guarda, pide ni transmite una
credencial propia. Un `gh` que falta o sin sesión iniciada se vuelve a comprobar la próxima
vez que un comando de GitHub lo necesita, así que instalar `gh` o iniciar sesión surte efecto
sin reiniciar. **GitHub: Actualizar** (`github.refresh`) lo vuelve a detectar cuando
quieras.

## Revisar una pull request

**GitHub: Revisar diff de la pull request…** (`github.viewPrDiff`) enumera las pull
requests abiertas y abre la que elijas como una pestaña de **archivos modificados**, inspirada en
la propia vista de revisión de GitHub:

- Cada archivo modificado aparece con su letra de estado y sus recuentos `+` / `−`
  por archivo.
- La descripción de la pull request se muestra como **Markdown** en una tarjeta encima de la lista.
  Las descripciones largas se contraen tras un conmutador *Mostrar más*.
- Hacer clic en un archivo abre el **diff de solo lectura** de ese archivo (base frente a head).
- **Abrir los N archivos** abre todos los archivos a la vez. A partir de una docena de archivos pide confirmación antes.

La pestaña también tiene los enlaces *Abrir en GitHub*, *Enviar revisión…* y *Actualizar*
(`github.openReviewedPr`, `github.submitReview`, `github.refreshReviewedPr`),
y **Abrir los N archivos** es **GitHub: Abrir todos los archivos revisados**
(`github.openReviewedFiles`) en la paleta. Una
pull request de un solo archivo abre la misma pestaña, así que su descripción y esos enlaces
siguen a mano. Volver a ejecutar el comando sobre una pull request que ya tienes abierta
vuelve a seleccionar y actualiza esa pestaña en lugar de abrir una segunda.

![Una pestaña de archivos modificados de una pull request: la descripción mostrada como Markdown en una tarjeta, los enlaces Abrir en GitHub, Enviar revisión… y Actualizar, y los archivos modificados con sus letras de estado y sus recuentos de más y menos](/screenshots/docs/github-pr-review.png "Revisar diff de la pull request: la descripción, la lista de archivos y un diff de solo lectura a un clic.")

Dentro de cualquier diff de solo lectura, `n` y `p` saltan al cambio siguiente y al anterior, así que
puedes leer un archivo de principio a fin sin recurrir al ratón. Cada bloque se muestra
con sus números de línea reales, y se marca la falta de un salto de línea final.

### Archivos vistos y cambios desde tu última revisión

Cada fila de archivo tiene una casilla **Vista**, y la cabecera cuenta cuántos archivos has
visto. Las marcas son las del propio GitHub, las mismas que en el sitio web: te
siguen a otros ordenadores, y GitHub quita la marca de un archivo que
cambia después de que lo vieras.

Cuando la pull request tiene commits nuevos desde tu última revisión enviada,
**Cambios desde tu última revisión** abre una pestaña de revisión con solo lo que cambió
entre el commit que revisaste y el head. Si desde entonces se hizo rebase de la rama o se
fusionó, GitHub compara los dos commits tal como están, así que también pueden aparecer cambios de la
rama base; la barra de estado lo indica. Si un push forzado eliminó el
commit que revisaste, GitHub no puede compararlo y Editora lo indica.

### Pull requests grandes

GitHub se niega a generar un único diff para una pull request con más de 300
archivos o 20.000 líneas. Editora construye entonces la revisión a partir de la lista de archivos de GitHub,
y un aviso en la pestaña de revisión lo indica. Los archivos cuyos cambios son demasiado
grandes para esa lista se cuentan en el aviso y se pueden abrir en GitHub. Si la
propia lista se corta, la pestaña dice cuántos archivos muestra.

Los selectores de **Revisar diff de la pull request…** y **Obtener pull request…**
enumeran las primeras 200 pull requests abiertas y lo indican cuando hay más; la ventana
de herramientas puede cargar el resto.

### Enviar una revisión

**GitHub: Enviar revisión de la pull request…** (`github.submitReview`), o el enlace *Enviar
revisión…* de la pestaña de revisión, abre un pequeño formulario: elige **Aprobar**, **Solicitar
cambios** o **Comentar**, y añade un texto. El formulario empieza en **Comentar**, así que
enviarlo sin escribir nada no hace nada; una aprobación hay que elegirla, y
solo entonces puede quedar vacío el texto. El formulario sigue abierto mientras `gh` se ejecuta y conserva
lo que escribiste si el envío falla.

Una revisión enviada desde la pestaña de revisión se aplica al commit que mostraba la pestaña: si
se enviaron commits nuevos mientras leías, tu aprobación es para el commit que
revisaste, no para ellos. Actualiza la pestaña para revisar el commit más reciente. Si la
actualización no puede volver a leer los detalles de la pull request, la pestaña conserva los archivos que
mostraba y lo indica, en lugar de mostrar cambios nuevos bajo el commit antiguo; vuelve a
actualizar antes de enviar. Si se envían commits mientras la pestaña se carga, los
archivos pueden pertenecer a otro commit que los detalles: la pestaña lo indica y, hasta que
la actualices, una revisión desde ella no está ligada a ningún commit. Una revisión de una pull
request en una dirección de GitHub Enterprise con número de puerto tampoco está ligada a un
commit.

### Comentarios de línea e hilos

El diff de un archivo abierto desde la pestaña de revisión muestra los hilos de revisión de la pull request
desde GitHub: una marca en el margen del lado y la línea en que está cada uno.
Haz clic en ella para leer el hilo, responder, **Resolver** o **Reabrir** el hilo, o abrirlo en
GitHub. La línea de resumen de la pestaña de revisión cuenta los hilos abiertos y resueltos.

Para comentar unas líneas, pon el cursor en ellas (o selecciona un rango) en cualquiera de los dos lados
y ejecuta **Añadir comentario de revisión** (`review.addComment`), o haz clic en **Comentar aquí**
en la tarjeta de una línea. El comentario es un **borrador**: se guarda en la pestaña de revisión, no
se envía. Un bloque `suggestion` dentro de él se convierte en un cambio sugerido de GitHub. Los borradores se
marcan como los hilos, y su tarjeta te permite editarlos o eliminarlos. **Enviar
revisión…** los envía todos con la revisión, como sus comentarios de línea, para el commit
que mostraba la pestaña. Cerrar la pestaña de revisión con borradores pregunta antes: **Conservar borradores**
la mantiene abierta.

Los borradores también se guardan, así que un cierre inesperado no los pierde: la próxima vez que abras la
pull request vuelven. Si para entonces tiene un commit head más reciente, sus líneas
pueden haberse movido, así que se muestran en la pestaña de revisión para leerlos o eliminarlos, y
nunca se envían. Mientras haya borradores esperando, **Actualizar** no lleva la pestaña a un commit head
más reciente; envíalos o elimínalos antes. Un comentario sobre un rango se queda dentro de un solo bloque
del diff.

Un hilo cuyas líneas ya no están en el diff (GitHub lo llama obsoleto) no tiene
línea que marcar. La pestaña de revisión enumera estas conversaciones bajo su resumen, donde
puedes leerlas, contestarlas y resolverlas.

Las respuestas y las resoluciones van a GitHub cuando haces clic en ellas; los borradores solo van con la
revisión que envías. Una respuesta que falla se queda en su tarjeta, y la barra de estado dice
lo que informó `gh`. Si una respuesta o una revisión tarda tanto que se detiene, puede
que aun así haya llegado a GitHub: los hilos se vuelven a leer, así que compruébalo antes de
enviarla de nuevo.

## Trabajar con pull requests

- **GitHub: Obtener pull request…** (`github.checkoutPr`) elige una pull
  request abierta y activa su rama. Los archivos abiertos sin modificar se recargan desde
  el disco, y las vistas de Git se actualizan, igual que cuando cambias de rama.
  Desde un HEAD separado, Editora pregunta primero si dejar los commits hechos
  allí que ninguna rama ni etiqueta conserva, como hace cualquier otro cambio de rama.
- **GitHub: Crear pull request…** (`github.createPr`) crea una a partir de la
  rama actual. Consulta [Crear una pull request](#creating-a-pull-request).
- **GitHub: Abrir archivo en GitHub** (`github.openOnGitHub`) abre el archivo activo
  en tu navegador en la línea del cursor, en la rama actual. Pasa por
  `gh browse`, así que sigue siendo correcto en GitHub Enterprise y en repositorios cuya
  rama predeterminada se ha renombrado.

### Crear una pull request

**GitHub: Crear pull request…** (también el botón *Crear pull request…* de la barra de herramientas
de la ventana de herramientas) primero comprueba la rama y después abre un formulario que ya está
rellenado.

Antes de que se abra el formulario:

- La **rama predeterminada** del repositorio se rechaza, con un mensaje que te pide
  cambiar a la rama que quieres que se revise. Lo mismo ocurre con un HEAD separado.
- Si la rama **ya tiene una pull request abierta**, Editora muestra su número
  y su título y ofrece **Abrir la pull request** en lugar de un formulario que `gh`
  rechazaría.

El formulario parte de lo que contiene la rama:

- El **título y la descripción** salen de los commits de la rama. Un solo commit aporta su
  asunto y su cuerpo. Varios commits dan un título formado a partir del nombre de la rama y una
  lista con viñetas de los asuntos de los commits, del más antiguo al más reciente.
- Si el repositorio tiene una **plantilla de pull request**, la descripción es la plantilla
  en su lugar.
- **Desde la rama** muestra la rama de la que viene la pull request.
- **Rama base** es un selector con las ramas del remoto, con la
  rama predeterminada del repositorio seleccionada. También puedes escribir el nombre de una rama; dejarlo
  vacío usa la rama predeterminada.
- **Revisores**, **Asignados** y **Etiquetas** aceptan valores separados por comas, y
  **Crear como borrador** abre la pull request como borrador.
- Cuando la rama no tiene upstream, o va por delante de él, se ofrece una casilla **Enviar primero la rama …
  a origin**, ya marcada, para que la pull request
  incluya tus commits más recientes.

El formulario sigue abierto mientras `gh` se ejecuta. Si la creación falla, conserva lo que escribiste.

## La ventana de herramientas

La ventana de herramientas **GitHub** (`M-g p`, o `tool.github`) tiene cuatro segmentos:

- **Pull requests** e **Issues**, donde un doble clic o `Enter` revisa el
  diff de la pull request o abre la issue en tu navegador. El menú de clic derecho de cada fila
  ofrece obtener, revisar el diff, abrir en GitHub y copiar la URL.
- **Ejecuciones**, que enumera las ejecuciones de workflow recientes de GitHub Actions con un símbolo de estado. El
  menú de la fila ofrece ver el registro de fallos, volver a ejecutar, volver a ejecutar los jobs fallidos, cancelar, abrir y
  copiar la URL, cada una activada solo donde tiene sentido para el estado de esa ejecución. Una ejecución
  que espera aprobación en GitHub (⏸, por ejemplo la pull request de alguien que contribuye
  por primera vez) no es un fallo: no tiene registro ni nada que volver a ejecutar aquí; ábrela
  en GitHub para aprobarla.
- **Notificaciones**, tus notificaciones de GitHub para este repositorio; consulta
  [Notificaciones](#notifications).

**GitHub: Mostrar pull requests** (`github.showPrs`), **GitHub: Mostrar issues**
(`github.showIssues`), **GitHub: Mostrar ejecuciones de workflow** (`github.showRuns`) y
**GitHub: Mostrar notificaciones** (`github.showNotifications`) abren la ventana en un
segmento concreto. Los menús de fila también se abren con la tecla Menu,
y a los botones de segmento se llega con Tab. Un indicador giratorio en la barra de herramientas aparece
mientras `gh` está trabajando.

![La ventana de herramientas GitHub en su segmento Ejecuciones: los botones Pull requests, Issues y Ejecuciones, una fila de información con la URL del repositorio, la rama master y la cuenta adriandeleon, un campo de filtro y las ejecuciones de workflow recientes, cada una con un símbolo de estado, el nombre del workflow y el asunto del commit](/screenshots/docs/github-tool-window.png "La ventana de herramientas GitHub: pull requests, issues y ejecuciones de workflow, directamente desde gh.")

La ventana está **ligada al repositorio, no al archivo**, así que no cambia cuando cambias de
pestaña, ni siquiera a la pestaña Bienvenido.

### La fila de información

Una fila bajo la barra de herramientas muestra lo que está mirando la ventana:

- La **URL del repositorio**, tal como `gh` la resolvió para esta carpeta. Haz clic en ella para abrir
  el repositorio en GitHub; haz clic derecho para copiar la URL. **GitHub: Abrir el
  repositorio en GitHub** (`github.openRepository`) y **GitHub: Copiar la URL
  del repositorio** (`github.copyRepositoryUrl`) hacen lo mismo desde la paleta.
  Las listas y todas las acciones sobre ejecuciones se dirigen a este repositorio.
- La **rama** activa.
- La **cuenta de GitHub** con la que `gh` ha iniciado sesión en ese host (requiere `gh` 2.81 o
  posterior).

### Estado, «Míos» y cargar más

Las listas de pull requests e issues se obtienen para un estado cada vez. El selector de
estado de la barra de herramientas ofrece **Abiertos** (el predeterminado), **Cerrados**, **Fusionados**
(solo pull requests) y **Todos**. **Míos** (`github.toggleMine`) acota la
lista a las que abriste tú; se aplica a las pull requests y a las issues a la vez.
Las ejecuciones no tienen ninguno de los dos controles, y las notificaciones solo tienen el selector de estado, con
**No leídas** (el predeterminado) y **Todos**. **GitHub: Actualizar lista** (`github.refreshList`)
vuelve a obtener la lista mostrada.

Una lista muestra las primeras 50 pull requests, issues o notificaciones, o las primeras 30 ejecuciones. Cuando
hay más, la última fila dice *Se muestran los primeros N — cargar más*; activarla
obtiene el siguiente lote.

### Filtrado y teclas

Todos los segmentos comparten **un único cuadro de filtro**. Coincide con todo lo que una fila
muestra o tiene en su información emergente (número, título, autor, rama, estado, etiquetas, y el
tipo y el motivo de una notificación), y el `#` inicial
es opcional, así que `42` y `#42` encuentran ambos la PR 42. El filtro se borra cuando cambias de
segmento (una consulta escrita para pull requests no significa nada para las ejecuciones) y se mantiene
tras una actualización.

El filtro busca en las filas ya cargadas. Cuando no encuentra ninguna y
GitHub tiene más, una fila ofrece **buscar en GitHub** el texto (pull requests
e issues), lo que enumera lo que encuentra GitHub, descripciones incluidas. En las pull
requests, un número como `#1234` ofrece abrir esa pull request en su lugar.
Cambiar el filtro vuelve a la lista normal.

La ventana se abre con el foco en el filtro y la primera fila seleccionada. `C-n` /
`C-p` mueven la selección **sin salir del cuadro**, Down entra en la lista (donde
`n` / `p` solas también mueven, porque la lista no tiene entrada de texto), y Enter abre.

### Actuar sobre la fila seleccionada desde la paleta

Estos comandos actúan sobre la fila seleccionada en la ventana de herramientas, así que se pueden ejecutar
desde la paleta o asignar a teclas:

- **GitHub: Abrir en GitHub la fila seleccionada** (`github.openSelected`) abre la
  pull request, la issue o la ejecución seleccionada en el navegador.
- **GitHub: Revisar la pull request seleccionada** (`github.reviewSelectedPr`) y
  **GitHub: Obtener la pull request seleccionada** (`github.checkoutSelectedPr`)
  revisan u obtienen la pull request seleccionada.
- **GitHub: Ver el registro de fallos de la ejecución seleccionada** (`github.viewSelectedRunLog`)
  muestra el registro de los jobs fallidos de la ejecución seleccionada.
- **GitHub: Mostrar los jobs de la ejecución seleccionada** (`github.showRunJobs`) y **GitHub:
  Descargar los artefactos de la ejecución seleccionada** (`github.downloadRunArtifacts`) entran
  en el detalle de la ejecución seleccionada; consulta [Los jobs y los artefactos de una ejecución](#a-runs-jobs-and-artifacts).

- **GitHub: Volver a ejecutar la ejecución seleccionada** (`github.rerunRun`) vuelve a ejecutar la
  ejecución seleccionada. Una ejecución todavía en curso tiene que terminar o cancelarse antes.
- **GitHub: Volver a ejecutar los jobs fallidos de la ejecución seleccionada** (`github.rerunFailedJobs`)
  vuelve a ejecutar solo los jobs fallidos de una ejecución fallida.
- **GitHub: Cancelar la ejecución seleccionada** (`github.cancelRun`) cancela una ejecución en cola
  o en curso, tras preguntar: una ejecución cancelada no se puede reanudar, solo volver a ejecutar
  desde el principio.
- **GitHub: Copiar la URL de la fila seleccionada** (`github.copyUrl`) copia la URL de GitHub
  de la pull request, la issue, la ejecución o la notificación seleccionada.
- **GitHub: Marcar notificación seleccionada como leída** (`github.markNotificationRead`)
  marca como leída en GitHub la notificación seleccionada.

Si no hay ninguna fila seleccionada, cada uno lo indica y te pide que selecciones una fila antes.

## Notificaciones

El segmento **Notificaciones** enumera tus notificaciones de GitHub solo para este
repositorio (las de otros repositorios se quedan en GitHub), de la más reciente a la más antigua. Cada fila
muestra un punto cuando no está leída, de qué trata la notificación (pull request,
issue, ejecución de workflow o conjunto de checks, versión, discusión, commit), su título, por qué
la recibiste (revisión solicitada, mención, asignada, autor, comentario, actividad de CI,
cambio de estado, suscrito, mención al equipo, …) y hace cuánto cambió. El
selector de estado alterna entre **No leídas** y **Todos**.

Un doble clic o `Enter` abre la notificación: una pull request abre su pestaña
de revisión, como hace su fila en Pull requests, y cualquier otra cosa se abre en GitHub en tu
navegador (una ejecución de workflow o un conjunto de checks abre la página Actions del repositorio).
Abrir una notificación la marca como leída en GitHub. El menú de la fila ofrece **Marcar como
leída**, abrir en GitHub y copiar la URL.

- **GitHub: Marcar notificación seleccionada como leída** (`github.markNotificationRead`)
  marca como leída la fila seleccionada sin abrirla.
- **GitHub: Marcar todas las notificaciones como leídas** (`github.markAllNotificationsRead`)
  marca como leídas todas las notificaciones de este repositorio y después las vuelve a enumerar.

Las notificaciones necesitan un token de `gh` con el alcance `notifications` (o `repo`). Cuando
el token no lo tiene, el segmento lo indica; ejecuta `gh auth refresh -s notifications`
y actualiza la lista. Editora no consulta periódicamente las notificaciones ni muestra un distintivo para
ellas: la lista se obtiene cuando abres el segmento o lo actualizas.

La ventana de GitLab tiene en su lugar un segmento **Lista de pendientes**; consulta
[GitLab (alfa)](/docs/gitlab#the-to-do-list).

## Leer una ejecución de CI fallida

Hacer doble clic en una ejecución fallida, o
ejecutar **GitHub: Ver registro de fallos de CI…** (`github.viewRunLog`), trae el
registro de fallos de esa ejecución a una pestaña **CI** de la consola compartida
[Salida](/docs/build-tools), con los errores y las advertencias en color.

**Los marcos de la pila son clicables.** Un registro de CI imprime las rutas tal como
existían en el runner, como
`/home/runner/work/your-repo/your-repo/src/main/java/…`, que no existe en
tu máquina. Editora las traduce a tu copia local haciendo coincidir
sufijos relativos al repositorio cada vez más cortos, así que hacer clic en un marco de una compilación
en rojo abre el archivo en esa línea.

Los registros se obtienen una sola vez, porque el registro de una ejecución terminada no crece. Un registro muy grande
se recorta a sus últimas 3.000 líneas, que es donde está el fallo, con una
nota de que se omitió la salida anterior. El botón **Detener** de la consola detiene `gh`
mientras un registro aún se está descargando, y pedir otro registro también lo hace.

## Los jobs y los artefactos de una ejecución

El menú de la fila de una ejecución también tiene **Mostrar jobs…** y **Descargar artefactos…**, para cualquier
ejecución, sea cual sea su estado.

**Mostrar jobs…** (`github.showRunJobs`) enumera los jobs de la ejecución con su estado y
cuánto duró cada uno (o *en curso*, *sin empezar*). Elige uno para ver su **registro
completo** en la pestaña CI, con los mismos marcos de pila clicables y el mismo final de 3.000
líneas que un registro de fallos. Es la forma de entrar en un job que pasó. GitHub solo da el
registro de un job cuando toda la ejecución ha terminado (`gh run view --log` se niega
antes), así que para un job todavía en curso, o un job de una ejecución que sigue en marcha, la
barra de estado lo indica en su lugar; en GitLab el registro de un job en curso se muestra tal como va
hasta ese momento.

**Descargar artefactos…** (`github.downloadRunArtifacts`) enumera lo que subió la ejecución,
con el tamaño de cada artefacto. Elige uno y escoge una carpeta: Editora
lo descarga y lo desempaqueta allí (`gh run download`) en una carpeta con el nombre del
artefacto, y la barra de estado dice dónde. Un artefacto que ha superado sus días de
retención aparece como *caducado* y no se descarga, porque GitHub ya no tiene sus
archivos. En un proyecto remoto (SSH, WSL o un contenedor) Descargar artefactos aún no está
disponible: `gh` se ejecuta en el host remoto y guardaría los archivos allí.

Los pipelines de GitLab también tienen ambas cosas; consulta [GitLab (alfa)](/docs/gitlab#a-pipelines-jobs-and-artifacts).

## Comprobaciones de CI en la barra de estado

Cuando la rama actual tiene una pull request, la barra de estado muestra un indicador compacto
de comprobaciones (una marca de verificación, una cruz o un círculo, más un recuento de fallos) que nombra la
pull request por su número. Aparece por sí solo: Editora obtiene las comprobaciones una vez
por repositorio y rama, sin esperar a un comando. Su información emergente da los recuentos de
aprobadas, fallidas, pendientes y omitidas.

Mientras una comprobación sigue pendiente, el indicador se actualiza solo. Editora vuelve a preguntar
a los 15 segundos, luego a los 30 segundos, 1 minuto y 2 minutos, después cada 5
minutos, y se detiene al cabo de unas dos horas. Una consulta que toca mientras la ventana
no tiene el foco espera hasta que vuelva a tenerlo. Cuando ya no hay nada pendiente, **no hay
consultas en segundo plano**; **GitHub: Actualizar** vuelve a obtener las comprobaciones.

El indicador necesita `gh` 2.50 o posterior.

### La lista de comprobaciones

Haz clic en el indicador, o ejecuta **GitHub: Mostrar comprobaciones de la pull request**
(`github.showChecks`), para abrir una lista de las comprobaciones de la pull request. Las comprobaciones fallidas
van primero, luego las pendientes. Cada fila muestra el estado de la comprobación, su nombre y
su workflow, con:

- **Abrir**, que abre esa comprobación en GitHub.
- **Ver registro del fallo**, en un job fallido de GitHub Actions, que carga el registro en
  la pestaña **CI** tal como se describe en [Leer una ejecución de CI
  fallida](#reading-a-failed-ci-run). Una comprobación informada por un servicio externo no tiene
  un registro que `gh` pueda obtener, así que solo ofrece el enlace.

La lista tiene su propio botón **Actualizar** y se puede usar con el teclado (Tab,
Enter, Escape).

Cuando `gh` no puede consultar las comprobaciones (sin conexión, un límite de peticiones, un inicio de sesión rechazado),
eso no se interpreta como que la rama no tiene pull request: el indicador conserva lo que
mostraba, la lista dice por qué falló la consulta, y Editora lo vuelve a intentar al cabo de
unos minutos (tres veces como máximo, y después con **GitHub: Actualizar**). Un reintento que
toca mientras la ventana no tiene el foco espera hasta que vuelva a tenerlo.

### Qué pregunta Editora a GitHub por su cuenta

Además de las comprobaciones, Editora llama a `gh` sin que se lo pidas en un caso. Para decidir si
mostrar la ventana de herramientas, comprueba que `gh` tiene la sesión iniciada y, una vez por
repositorio, pregunta a GitHub si hay una pull request abierta, una issue abierta o
una ejecución de workflow. Estas llamadas en segundo plano no hacen girar el indicador de la ventana de herramientas y
no se escriben en la transcripción **GitHub** de la consola Salida.

## El menú Git

**Git ▸ GitHub** es un submenú con los comandos de GitHub: la ventana de herramientas y
sus segmentos, crear, revisar, obtener y enviar una revisión, la lista de comprobaciones
y el registro de fallos de CI, las acciones sobre ejecuciones, **Abrir archivo en GitHub**, **Copiar la URL de la
fila seleccionada** y **Actualizar**.

## Comandos

| Comando | Id |
| --- | --- |
| GitHub: Revisar diff de la pull request… | `github.viewPrDiff` |
| GitHub: Enviar revisión de la pull request… | `github.submitReview` |
| GitHub: Obtener pull request… | `github.checkoutPr` |
| GitHub: Crear pull request… | `github.createPr` |
| GitHub: Abrir archivo en GitHub | `github.openOnGitHub` |
| GitHub: Mostrar pull requests | `github.showPrs` |
| GitHub: Mostrar issues | `github.showIssues` |
| GitHub: Mostrar ejecuciones de workflow | `github.showRuns` |
| GitHub: Mostrar notificaciones | `github.showNotifications` |
| GitHub: Marcar notificación seleccionada como leída | `github.markNotificationRead` |
| GitHub: Marcar todas las notificaciones como leídas | `github.markAllNotificationsRead` |
| GitHub: Mostrar comprobaciones de la pull request | `github.showChecks` |
| GitHub: Ver registro de fallos de CI… | `github.viewRunLog` |
| GitHub: Volver a ejecutar la ejecución seleccionada | `github.rerunRun` |
| GitHub: Volver a ejecutar los jobs fallidos de la ejecución seleccionada | `github.rerunFailedJobs` |
| GitHub: Cancelar la ejecución seleccionada | `github.cancelRun` |
| GitHub: Mostrar los jobs de la ejecución seleccionada | `github.showRunJobs` |
| GitHub: Descargar los artefactos de la ejecución seleccionada | `github.downloadRunArtifacts` |
| GitHub: Copiar la URL de la fila seleccionada | `github.copyUrl` |
| GitHub: Actualizar | `github.refresh` |
| Ventana de herramientas: GitHub | `tool.github` (`M-g p`) |
| GitHub: Alternar compatibilidad | `view.toggleGithub` |

## Limitaciones

La integración solo puede hacer lo que puede hacer `gh`, incluidas sus llamadas `gh api`. No se admiten comentarios en archivos que no están en el
diff de la pull request. Los diffs de las pull requests se obtienen enteros y no archivo por archivo
(consulta [Pull requests grandes](#large-pull-requests) para la excepción), y un archivo
sin cambios de texto, como un renombrado, un cambio de modo o un archivo binario, no tiene
diff que mostrar.

La integración también está desactivada en el [modo de interfaz simple](/docs/workspace), junto con
las demás funciones más pesadas.

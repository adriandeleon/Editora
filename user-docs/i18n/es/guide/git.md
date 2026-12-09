---
title: Git
description: "La integración de Git incorporada: ramas, barras de cambios, commits, conflictos, pull y push, historial, blame, stashes, etiquetas y parches."
source: 5ba83cc7ed4c
---

La compatibilidad de Editora con Git ejecuta el `git` que tienes instalado, sin ninguna
biblioteca incluida. Está **activada de forma predeterminada**; desactívala en **Ajustes → Control de versiones →
Git** o con `view.toggleGit`. Si `git` no está instalado, la integración se queda
inactiva.

## Integración con Git

- La **barra de estado** muestra la rama actual con los commits por delante y por detrás. Haz clic en ella
  para abrir un desplegable con el que cambiar de rama o crear ramas, hacer pull, fetch y push. Fuera de un
  repositorio indica «Sin Git» y ofrece clonar uno o inicializar uno nuevo. Mientras hay una fusión,
  un rebase, un cherry-pick o un revert en curso, lo nombra (`main · MERGING`).
  Un repositorio en el que Git se niega a trabajar (por ejemplo, por «dubious ownership») se
  indica con el motivo de Git en la barra de estado y en la ventana Confirmar.
- Las **barras de cambios del margen** marcan las líneas añadidas y modificadas respecto a HEAD; las líneas
  eliminadas aparecen como una marca en la esquina superior de la línea que las sigue. Pasa el puntero sobre una
  barra para ver el diff de ese bloque, o haz clic en ella para abrir una tarjeta con acciones (consulta
  [Cambios en el editor](#changes-in-the-editor)). Las pestañas del editor se tiñen según
  el estado de Git de su archivo, y el minimapa marca las líneas modificadas.
- El **árbol Proyecto marca los archivos según su estado de Git**, al estilo de IntelliJ: un prefijo de una
  letra (M / A / D / R / U) y un color, añadido (verde), modificado (azul), eliminado
  (gris), renombrado (violeta), sin seguimiento (oliva), con las carpetas modificadas teñidas. Las filas de la
  ventana Confirmar usan las mismas letras y colores, así que ambas se leen
  igual. Se actualiza a medida que editas, preparas, confirmas o cambias de rama.
- La ventana de herramientas **Confirmar** (`M-4` en Emacs, Alt+0 o Ctrl+K en IntelliJ
  IDEA) agrupa los archivos preparados, modificados y sin seguimiento
  con acciones para preparar, quitar de preparados y descartar, y un cuadro de commit (Ctrl/Cmd+Enter para confirmar).
  Consulta [La ventana Confirmar](#the-commit-window).
- Una ventana de herramientas **Historial de Git** (`C-x v S-l`), el historial de Git del archivo activo
  (**Mostrar historial de Git del archivo**, `git.fileHistory`, `C-x v l`), **anotaciones de blame** en
  una columna del margen (se alternan con `git.toggleBlame`) y los **stashes**
  (`git.stashes`).

En el historial de Git de un archivo, haz doble clic en un commit o pulsa Enter para abrir lo que ese
commit cambió en el archivo. **Comparar con el árbol de trabajo** en el menú de la fila
abre en su lugar la comparación editable: el visor de diferencias completo, con los controles de línea,
bloque, archivo entero, Resultado, Deshacer y Guardar. Consulta
[Historial de Git de un archivo](#git-history-of-one-file). Las revisiones que Editora registra
por su cuenta en cada guardado son una función aparte,
el [Historial local](/docs/local-history).

| Acción | Comando | Tecla de Emacs | Otros mapas de teclado |
| --- | --- | --- | --- |
| Confirmar (abrir la ventana Confirmar) | `git.commit` | `C-x v v` | VS Code: Ctrl+Shift+G |
| Cambiar de rama (desplegable) | `git.switchBranch` | `C-x v b s` | IntelliJ: Ctrl+Shift+\` |
| Nueva rama | `git.newBranch` | `C-x v b c` | — |
| Pull | `git.pull` | `C-x v S-=` | IntelliJ: Ctrl+T |
| Push | `git.push` | `C-x v S-p` | IntelliJ: Ctrl+Shift+K |
| Fetch | `git.fetch` | (paleta) | — |
| Cambio siguiente / anterior en el archivo | `git.nextChange` / `git.previousChange` | `C-x v ]` / `C-x v [` | VS Code: Alt+F5 / Alt+Shift+F5; IntelliJ: Ctrl+Alt+Shift+Down / Ctrl+Alt+Shift+Up |
| Historial de Git | `tool.gitLog` | `C-x v S-l` | IntelliJ: Alt+9 |
| Mostrar historial de Git del archivo (los commits del archivo activo) | `git.fileHistory` | `C-x v l` | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+Alt+Shift+H |
| Alternar las anotaciones de blame | `git.toggleBlame` | `C-x v g` | — |
| Clonar un repositorio | `git.clone` | (paleta) | — |
| Crear un repositorio en una carpeta | `git.init` | (paleta) | — |
| Actualizar | `git.refresh` | (paleta) | — |

La columna **Tecla de Emacs** es el mapa de teclado Emacs predeterminado; **Otros mapas de teclado** da
las combinaciones que asignan los mapas de teclado CUA, Sublime Text, VS Code e IntelliJ IDEA (— donde
ninguno lo hace). En macOS estos usan sobre todo ⌘ en lugar de Ctrl; la
[referencia de atajos](/keybindings) enumera todos los mapas de teclado.

El menú **Git** tiene las acciones diarias en el nivel superior (Confirmar, Confirmar y
enviar, Push, Pull, Fetch, Cambiar de rama, Historial de Git y Continuar / Omitir / Abortar)
y agrupa el resto en submenús: Cambios, Ramas, Remotos y árboles de trabajo, Etiquetas,
Stash, Parches, Historial y blame, Historial local, Comparar y GitHub.

Clonar pide una URL y un destino, y después abre un archivo del clon (su
README, si lo hay) para que Git se active sin crear un proyecto. El formulario de clonación
también acepta una rama (vacía es la predeterminada del remoto), una profundidad superficial (vacía es
todo el historial) y una opción para clonar los submódulos. El destino puede empezar por
`~` o ser relativo; las carpetas superiores que falten se crean, y se acepta una carpeta
vacía existente.

**Git: inicializar repositorio…** (`git.init`) crea un repositorio en una carpeta que
elijas. Una carpeta que ya está dentro de un repositorio de Git se rechaza, y la
barra de estado nombra el repositorio al que pertenece, así que nunca se crea un repositorio
dentro de otro por accidente.

Cambiar de rama, hacer pull y hacer push recargan los búferes abiertos sin modificar cuyos archivos cambiaron
en disco. Los cambios de rama, los descartes y los stashes nunca sustituyen en silencio una copia abierta
con cambios sin guardar; los búferes eliminados y editados siguen disponibles para recuperarlos. Revertir o
descartar los cambios de un archivo guarda antes su texto actual en el
[Historial local](/docs/local-history), y se rechaza si no se puede hacer esa
copia. Las rutas de Git se
pasan literalmente, incluidos los nombres que parecen opciones o contienen caracteres
inusuales, y las entradas en conflicto siguen visibles mientras una fusión no está resuelta.
Las modificaciones del historial y las actualizaciones también vuelven a validar el archivo activo y el estado del
árbol de trabajo antes de aplicar su resultado.

Editora usa el `git` de tu `PATH`; **Git: establecer el comando git**
(`git.setCommand`) o el campo **Comando git** de Ajustes → Control de versiones →
Git lo apuntan a otro sitio, y un valor vacío vuelve al del `PATH`. La
fila **Detectado** de esa página muestra la versión encontrada o, cuando no se ejecuta nada en
la ruta que estableciste, **No hay git en** esa ruta. **Activar Git** sigue disponible en ambos
casos. Mientras Git está desactivado, las filas de blame, **Modo de pull** y **Fetch
automático** de la página aparecen atenuadas; la ruta del comando sigue siendo editable.

### Credenciales

Editora nunca pide por sí mismo una contraseña, la frase de contraseña de una clave ni la confirmación
de una clave de host, y los comandos de Git nunca abren un editor externo ni esperan en una
terminal: un comando que necesitaría una respuesta escrita allí falla en su lugar con el motivo
de Git. Configura antes la autenticación fuera de Editora: un asistente de credenciales para los remotos
HTTPS, un agente SSH que tenga tu clave y una conexión desde una terminal para que la
clave del host sea conocida. Un programa askpass gráfico (`SSH_ASKPASS`) sigue preguntando en su
propia ventana cuando clonas, haces fetch, pull o push. Cuando un remoto se niega a iniciar tu
sesión, el error dice qué hay que configurar.

Los commits y las etiquetas firmados (`commit.gpgSign`, `tag.gpgSign`) necesitan un pinentry
gráfico, como pinentry-gnome3, pinentry-qt o pinentry-mac. Un pinentry solo de terminal
(pinentry-curses o pinentry-tty) puede preguntar en la terminal desde la que se inició gpg-agent,
donde nadie está mirando, y entonces el commit espera hasta que se agota el
tiempo.

## La ventana Confirmar

La ventana Confirmar (`tool.commit`; `M-4` en Emacs, Alt+0 o Ctrl+K en IntelliJ
IDEA, ⌘K en macOS) enumera los archivos **Preparados**, **Cambios** y
**Sin seguimiento**, cada fila con su número de líneas añadidas y eliminadas. Su cabecera
muestra cuántos commits esperan para enviarse o traerse, o que la rama
aún no se ha publicado. Cuando no hay nada que confirmar pero la rama tiene
commits que le faltan a su upstream, la lista lo dice bajo *Nada que confirmar — el árbol de trabajo
está limpio* (*2 confirmaciones pendientes de enviar a origin/main*) con un botón **Push**; una
rama sin upstream mantiene solo el `↑ publish` de la cabecera.

![La ventana de herramientas Confirmar junto al editor: Shelf.java bajo Cambios con +3 −2 líneas, dos entradas sin seguimiento, las casillas Enmendar y Firmar y un mensaje de commit a medio escribir; el margen del editor marca las líneas modificadas](/screenshots/docs/git-commit.png "La ventana Confirmar enumera los cambios y los archivos sin seguimiento con su número de líneas; el margen del editor muestra los mismos cambios.")

- **Space** prepara o quita de preparados las filas seleccionadas; sobre la cabecera de un grupo actúa sobre
  todo el grupo. Los menús de grupo ofrecen **Preparar todo el grupo**, **Quitar todo de preparados**
  (`git.unstageAll`) y **Descartar todos los cambios…** (`git.discardAll`), que
  devuelve los archivos con seguimiento al último commit y elimina los archivos sin seguimiento tras una
  confirmación. Ambos guardan antes una copia de cada archivo en el [Historial local](/docs/local-history),
  y no se descarta nada si no se puede hacer una copia.
- **Enmendar** (`git.commitAmend`) hace que el siguiente commit sustituya al último.
  No hace falta preparar nada para cambiar solo su mensaje. Si el commit ya
  está en el remoto, la ventana avisa de que enmendarlo requerirá un push
  forzado.
- **Confirmar y enviar** (`git.commitAndPush`) hace el commit y después hace push de la rama.
  Un commit que falla no hace push.
- **Firmar (sign-off)** (`git.toggleSignOff`) añade una línea `Signed-off-by`
  (`git commit -s`). La elección se recuerda para el repositorio hasta que Editora
  se cierra.
- **Hacer commit ahora** (`git.commitNow`) confirma los cambios preparados con el mensaje del
  cuadro, como hace el botón Confirmar, esté donde esté el teclado.
- Una **guía de longitud** bajo el mensaje muestra la longitud del asunto y cuenta las líneas largas
  del cuerpo, según la convención 50/72. Es solo un consejo y nunca bloquea
  un commit.
- **Mensajes de confirmación recientes…** (`git.commitMessageHistory`) vuelve a poner en el cuadro un mensaje que
  usaste antes en esta sesión. Cuando el repositorio tiene un
  `commit.template`, el cuadro empieza con él y sus líneas de comentario quedan fuera
  del commit.
- **Deshacer la última confirmación…** (`git.undoLastCommit`) quita el último commit de la
  rama, mantiene sus cambios preparados y vuelve a poner su mensaje en el cuadro de commit
  (`git reset --soft HEAD~1`). Pregunta antes, y avisa cuando el commit ya
  está en el remoto. Un commit de fusión o el primer commit de una rama no se
  deshacen de esta forma.

Ctrl/Cmd+Enter no hace nada cuando no hay nada preparado o mientras se está haciendo un commit.
La lista conserva su selección, los grupos contraídos y la posición de desplazamiento a medida
que el estado se actualiza.

## Operaciones en curso y conflictos

Una fusión, un rebase, un cherry-pick o un revert que se detiene a medias aparece en la
barra de estado y como un aviso en la parte superior de la ventana Confirmar, con **Continuar**,
**Omitir** y **Abortar**.

| Acción | Comando | Tecla de Emacs |
| --- | --- | --- |
| Continuar una vez resueltos los conflictos | `git.continueOperation` | (paleta) |
| Omitir el commit en el que se detuvo un rebase, un cherry-pick o un revert | `git.skipOperation` | (paleta) |
| Abortar y volver al estado anterior | `git.abortOperation` | (paleta) |
| Abrir el resolutor para el archivo activo | `merge.resolve` | (paleta) |

Cualquier comando de Git que se detiene por conflictos (pull, merge, rebase, revert,
cherry-pick, stash pop o un parche de 3 vías) abre la ventana Confirmar con los
archivos en conflicto en su propio grupo **Conflictos**. Cada uno tiene:

- **Resolver conflictos…**, que abre el
  [resolutor de tres vías](/docs/diff-merge#merge-conflicts). Aplicar una resolución
  completa guarda el archivo y lo prepara, lo que lo quita del grupo.
- Acciones que conservan un lado entero. Se llaman según lo que significa cada lado en
  la operación actual: **Aceptar la nuestra** / **Aceptar la suya** en una fusión,
  **Conservar la versión del upstream (ours)** / **Conservar la versión de mi commit (theirs)** en un rebase, y
  **Aceptar la versión del commit (theirs)** en un cherry-pick o un revert.
- **Marcar como resuelto**, para un archivo que arreglaste a mano.

Con varios archivos en conflicto seleccionados, **Aceptar lo nuestro en los conflictos seleccionados…**
(`git.acceptOursSelected`) y **Aceptar lo suyo en los conflictos seleccionados…**
(`git.acceptTheirsSelected`) los resuelven todos con un mismo lado, tras preguntar.

No se puede confirmar mientras haya conflictos sin resolver. Cuando una fusión está lista para
concluir, el cuadro de commit se rellena con el mensaje que preparó Git.

## Pull y push

El **Modo de pull** (Ajustes → Control de versiones → Git, o `git.setPullMode`) decide
cómo trae `git.pull` los commits remotos:

- **Solo fast-forward** (el predeterminado) nunca reescribe ni fusiona nada. Cuando
  la rama y su upstream han divergido, el pull ofrece **Rebase** o
  **Fusionar** para ese único pull.
- **Rebase** vuelve a aplicar tus commits locales encima de los remotos.
- **Fusión** une los dos historiales con un commit de fusión.

`git.pullRebase` y `git.pullMerge` hacen pull de una forma concreta, sea cual sea el ajuste.
Los pulls con rebase y con fusión trasladan los cambios sin confirmar con `--autostash` e
informan de lo que les pasó; si al volver a aplicarlos hay conflictos, se quedan en el
stash y los conflictos aparecen en la ventana Confirmar.

| Acción | Comando | Tecla de Emacs | Otros mapas de teclado |
| --- | --- | --- | --- |
| Push de la rama actual | `git.push` | `C-x v S-p` | IntelliJ: Ctrl+Shift+K |
| Push a otro remoto o con otro nombre de rama | `git.pushTo` | (paleta) | — |
| Push de todas las etiquetas locales que le faltan al remoto | `git.pushTags` | (paleta) | — |

El primer push de una rama la publica en el remoto de push configurado en Git
(el `pushRemote` de la rama y, si no, el `pushDefault` del repositorio) o en el
único remoto del repositorio. Una rama cuyo upstream tiene otro nombre (`feat`
que sigue a `origin/main`) se envía a una rama con su propio nombre en ese remoto,
que pasa a ser su upstream; nunca se envía sobre la otra rama. Un push
rechazado porque el remoto tiene commits que tú no tienes ofrece **Pull y luego push**,
**Forzar (con lease)** o Cancelar; no hay un comando aparte de push forzado. El
push forzado siempre usa `--force-with-lease` (y `--force-if-includes` con Git
2.30 o posterior) y nombra la única rama que sustituye: se rechaza si la rama remota
se ha movido desde tu último fetch, o si un fetch en segundo plano trajo commits
que nunca tuviste en local.

Clonar, fetch, pull y push nunca esperan una respuesta en una terminal, y en
Linux Git se ejecuta sin terminal de control. Cuando hay un programa askpass gráfico
configurado (`SSH_ASKPASS`, con una pantalla en Linux), ssh pide en su ventana la frase de contraseña de una clave o
la confirmación de una clave de host nueva. Si no, ssh se ejecuta en modo por lotes, salvo que configures un
comando ssh propio (`core.sshCommand` o `GIT_SSH_COMMAND`): una clave de host que
aún no se conoce, o una clave cuya frase de contraseña no está en tu agente ssh, falla de
inmediato con el mensaje de ssh («Host key verification failed.»): conéctate una vez desde una
terminal, o añade la clave a tu agente, y vuelve a intentarlo. En Windows, el modo por lotes
usa el ssh que viene con Git for Windows. Un remoto cuyas refspecs de push
(`remote.<name>.push`) envían todas `HEAD`, como la `HEAD:refs/for/main` de Gerrit,
las conserva, también en los pushes forzados. Otras refspecs de push (notas, una rama fija,
`refs/heads/*`) no deciden adónde va la rama actual: Editora nombra la
rama, así que un push nunca envía solo notas ni fuerza el push de todas las ramas.

### Fetch automático

El **Fetch automático** (Ajustes → Control de versiones → Git, o
`git.toggleAutoFetch`) hace fetch del repositorio activo en segundo plano para que
los commits entrantes aparezcan sin pedirlos. Está desactivado de forma predeterminada; el intervalo es de 10
minutos salvo que lo cambies (`git.setAutoFetchInterval`). El fetch en segundo plano
nunca pregunta, y solo se ejecuta en una carpeta de confianza o en un repositorio en el que hayas
hecho fetch, pull o push durante la sesión. Un repositorio en un
[host remoto](#repositories-on-a-remote-host) se actualiza en ese host, con su
`git`, con la misma regla.

## Ramas

El desplegable de ramas tiene un campo de búsqueda sobre tres secciones: **Acciones** (Nueva
rama, Pull, Fetch, Push y similares), luego las ramas **Local**, con la
actual primero, y luego las ramas de **Remoto**, agrupadas por remoto cuando hay
varios. Se abre con la rama actual seleccionada (con un HEAD separado, o con
**Local** plegada, no se selecciona nada que Enter fuera a ejecutar). Hacer clic en una fila
cambia a esa rama. Elegir una rama remota cambia a una rama local
que la sigue, se llame como se llame (primero la del mismo nombre).
Una rama activa en otro [árbol de trabajo](#remotes-and-worktrees) se
omite, porque Git no activa la misma rama dos veces. Cuando ninguna rama local
libre la sigue, se crea una nueva rama de seguimiento con el nombre de la rama
remota; si ya existe una rama local con ese nombre (sigue a otra
cosa, no sigue a nada o está activa en otro árbol de trabajo), pide un
nombre para la nueva rama de seguimiento. El botón `⋯` de una fila, un
clic derecho o la tecla Menu abren sus acciones; las mismas acciones están en la
paleta y en **Git ▸ Ramas**.

Cada sección se pliega en su cabecera: haz clic en la cabecera, o selecciónala y pulsa
Enter, ← o →. Una cabecera plegada muestra cuántas filas oculta, y la elección se
recuerda con el espacio de trabajo. Escribir en el campo de búsqueda busca en todas las
secciones, estén plegadas o no.

![La ventana emergente Ramas sobre un archivo Java: un campo de búsqueda, una sección Acciones con Nueva rama, Actualizar proyecto (Pull), Fetch, Push, Guardar cambios, Recuperar stash y Confirmar con sus combinaciones, luego Local con master marcada y su upstream origin/master, y Remoto con origin/master](/screenshots/docs/git-branches.png "La ventana emergente de ramas: primero las acciones, luego las ramas locales y remotas, cada sección plegable.")

| Acción | Comando |
| --- | --- |
| Nueva rama desde cualquier rama o etiqueta, cambiando a ella o no | `git.newBranchFrom` |
| Cambiar a una etiqueta, rama o commit por su nombre | `git.checkoutRevision` |
| Renombrar una rama local | `git.renameBranch` |
| Fusionar una rama en la actual | `git.mergeBranch` |
| Hacer rebase de la rama actual sobre otra | `git.rebaseOnto` |
| Reescribir los commits recientes de la rama ([rebase interactivo](#interactive-rebase)) | `git.interactiveRebase` |
| Revisar los archivos que difieren de la rama actual | `git.compareBranch` |
| Establecer o quitar el upstream | `git.setUpstream` / `git.unsetUpstream` |
| Eliminar una rama local | `git.deleteBranch` |
| Eliminar una rama en su remoto | `git.deleteRemoteBranch` |

Eliminar una rama local siempre pregunta antes; cuando tiene commits que no están
fusionados en la rama actual, la pregunta dice cuántos. Una rama activa
en otro árbol de trabajo no se ofrece para eliminarla, y su fila Eliminar dice
dónde está activa. Eliminar en el remoto siempre pregunta. Una rama local
cuyo upstream se eliminó se marca como «(perdida)».

Una rama nueva creada a partir de otra (**Nueva rama desde**) nunca sigue a aquella de la que
partió, ni siquiera desde una rama remota como `origin/main`; establece su upstream cuando
hagas push de ella. Fusionar y hacer rebase trasladan los cambios sin confirmar con
`--autostash`, igual que los pulls; si al volver a aplicarlos hay conflictos, se quedan en el
stash y los conflictos aparecen en la ventana Confirmar. Cambiar a una etiqueta o a un
commit informa del HEAD separado. Salir de un HEAD separado que tiene commits que ninguna
rama ni etiqueta conserva (cambiando de rama, cambiando a una revisión, a una etiqueta o a una
rama remota, creando una rama nueva y cambiando a ella, o convirtiendo un stash en
una rama) pregunta antes, porque
después solo el reflog lleva a ellos.

### Rebase interactivo

**Git: Rebase interactivo…** (`git.interactiveRebase`) pide el commit más antiguo
que reescribir, de entre los cien últimos de la rama hasta su fusión más reciente
(una fusión, y los commits que hay detrás, no se pueden reescribir aquí); en el Historial de Git,
**Rebase interactivo desde aquí…** en el menú de un commit
(`git.log.interactiveRebase`) empieza desde ese commit. El formulario lo enumera junto con
todos los commits posteriores, del más antiguo al más reciente. Cada fila es una de estas acciones:

| Acción | Tecla | Qué hace |
| --- | --- | --- |
| Conservar | `p` | Mantiene el commit tal cual |
| Cambiar mensaje | `r` | Lo mantiene con el mensaje que escribas en el cuadro de abajo |
| Fusionar | `s` | Lo integra en el commit de arriba, conservando ambos mensajes |
| Incorporar | `f` | Lo integra en el commit de arriba, descartando su mensaje |
| Descartar | `d`, `Delete` | Lo deja fuera |

`Alt+Up` y `Alt+Down`, o los botones de flecha, mueven el commit seleccionado.
**Iniciar rebase** (`Ctrl+Enter`) ejecuta el plan; se queda atenuado mientras el
plan no se pueda ejecutar, como una fusión (squash) sin ningún commit conservado encima, y dice por qué.
Cuando algunos de los commits ya están en el upstream de la rama, el formulario dice
cuántos encima de la lista: reescribirlos cambia un historial que otros pueden tener ya,
y la rama necesitará un push forzado. Un plan demasiado largo para una línea de
comandos (muchos commits con mensajes largos; Windows admite mucho menos que Linux o
macOS) se rechaza antes de que git empiece.
Los cambios sin confirmar se trasladan, igual que los traslada un pull; si al volver a aplicarlos
hay conflictos, se quedan en el stash, la ventana Confirmar se abre en los
conflictos y la barra de estado lo indica.

No se abre ningún editor por el camino: los mensajes que escribiste son los que reciben los commits,
nombre lo que nombre `GIT_EDITOR` o `GIT_SEQUENCE_EDITOR`. Un conflicto detiene el
rebase como se detiene cualquier rebase, y la ventana Confirmar te guía a través de él
([operaciones en curso](#operations-in-progress-and-conflicts)). Si omites
un commit con el mensaje cambiado o fusionado que se detuvo en un conflicto, su nuevo mensaje se va
con él: no se enmienda ningún otro commit. Un rango
que contiene un commit de fusión se rechaza: el rebase interactivo de aquí no reescribe
fusiones.

## Remotos y árboles de trabajo

**Gestionar remotos…** (`git.remotes`) enumera los remotos del repositorio con sus
URL de fetch y de push, y puede añadirlos, renombrarlos, cambiar su dirección (Cambiar URL…), hacer fetch, podarlos y
quitarlos; cada acción también es un comando (`git.addRemote`,
`git.renameRemote`, `git.setRemoteUrl`, `git.pruneRemote`, `git.removeRemote`)
que actúa sobre el remoto seleccionado en el gestor mientras está abierto, o sobre uno que
elijas. **Git ▸ Remotos y árboles de trabajo** tiene las variantes de pull, Push a, Enviar etiquetas,
Fetch de un remoto, el fetch automático y los dos gestores. **Fetch de un remoto…**
(`git.fetchRemote`) hace fetch de un remoto y poda sus ramas eliminadas; un fetch
o una poda iniciados desde el gestor informan en la barra de estado y dejan el
gestor cerrado.

**Gestionar árboles de trabajo…** (`git.worktrees`) enumera los árboles de trabajo (worktrees) del repositorio y puede
añadir uno (para una rama existente o una nueva; una carpeta relativa se crea
junto al repositorio), abrir uno en una ventana nueva, quitar uno y podar las entradas
cuya carpeta falta (`git.addWorktree`, `git.openWorktree`,
`git.removeWorktree`, `git.pruneWorktrees`). Añadir uno necesita una rama: el nombre de la
rama nueva, o la rama o el commit existentes que activar. Quitar un árbol de trabajo
elimina su carpeta y conserva su rama y sus commits; uno que contiene archivos modificados o
sin seguimiento vuelve a preguntar antes de eliminarlos. Un árbol de trabajo abierto en una ventana
nueva se convierte en un proyecto; cuando Editora quita o poda ese árbol de trabajo en la
misma sesión, el proyecto que creó también desaparece (un proyecto que ya tenías se conserva).
En un repositorio de un [host remoto](#repositories-on-a-remote-host), los árboles de trabajo
se añaden y se quitan en ese host, y Abrir en una ventana nueva indica que solo abre
árboles de trabajo locales.

## Etiquetas

| Acción | Comando |
| --- | --- |
| Nueva etiqueta en el commit seleccionado en el Historial de Git, o en HEAD | `git.tag.create` |
| Cambiar a una etiqueta | `git.tag.checkout` |
| Push de una etiqueta | `git.tag.push` |
| Eliminar una etiqueta | `git.tag.delete` |

Las mismas acciones están en el menú contextual de la fila de un commit en el Historial de Git. Una etiqueta nueva
con mensaje es anotada; dejar el mensaje vacío crea una etiqueta ligera.
Eliminar una etiqueta solo la quita en local.

## Cambios en el editor

Las marcas del margen también sirven para trabajar en un cambio cada vez, comparado
con HEAD.

| Acción | Comando | Tecla de Emacs | Otros mapas de teclado |
| --- | --- | --- | --- |
| Ir al cambio siguiente / anterior | `git.nextChange` / `git.previousChange` | `C-x v ]` / `C-x v [` | VS Code: Alt+F5 / Alt+Shift+F5; IntelliJ: Ctrl+Alt+Shift+Down / Ctrl+Alt+Shift+Up |
| Ver el cambio en el cursor | `git.peekChange` | (paleta) | — |
| Revertir el cambio en el cursor | `git.revertHunk` | (paleta) | — |
| Preparar el cambio en el cursor | `git.stageHunk` | (paleta) | — |
| Preparar / quitar de preparados el archivo entero | `git.stageFile` / `git.unstageFile` | (paleta) | — |
| Descartar los cambios del archivo | `git.discardFile` | (paleta) | — |

Siguiente y anterior vuelven al principio al llegar a los extremos del archivo e indican la posición
(«Cambio 2 de 5»). Hacer clic en una barra de cambios, o **Ver cambio en el cursor**, abre una
tarjeta que muestra las líneas antiguas y nuevas con **Revertir bloque**, **Preparar bloque**, **Copiar
texto antiguo**, **Abrir diff** y Anterior / Siguiente. Mientras la tarjeta está abierta, **Ver el
cambio siguiente** y **Ver el cambio anterior** (`git.peekNextChange`,
`git.peekPreviousChange`) la mueven, y `git.copyPeekedOldLines` copia sus líneas
antiguas.

![Shelf.java con dos líneas modificadas marcadas en el margen y la tarjeta del cambio en el cursor: Añadido, cambio 2 de 2, la línea del árbol de trabajo en verde y los botones Anterior, Siguiente, Revertir bloque, Preparar bloque, Copiar texto antiguo y Abrir diff](/screenshots/docs/git-peek-change.png "Ver cambio en el cursor muestra un bloque comparado con HEAD con los botones para revertirlo o prepararlo.")

**Revertir bloque** vuelve a poner las líneas de HEAD en el búfer como una edición normal
que se puede deshacer; no se escribe nada en disco. **Preparar bloque** guarda antes el archivo
y después prepara solo ese cambio. Las barras de cambios y las anotaciones de blame siguen
las inserciones y eliminaciones sin guardar mientras escribes.

## Historial de Git

El Historial de Git (`tool.gitLog`, `C-x v S-l`) enumera los commits de la rama actual y
carga más a medida que te desplazas, una página cada vez, así que llega a todo el historial
(`git.log.loadMore` hace lo mismo desde el teclado).

![El Historial de Git maximizado: un grafo de commits junto al hash de cada fila, etiquetas de rama y de etiqueta, asunto, autor y fecha, y debajo los detalles y los archivos modificados del commit de fusión seleccionado](/screenshots/docs/git-log.png "El Historial de Git con su grafo de commits; los detalles y los archivos del commit seleccionado están debajo.")

- **Todas las ramas** (`git.log.toggleAllBranches`) enumera los commits de todas las
  ramas, remotos y etiquetas.
- Se dibuja un **grafo de commits** junto a las filas cuando la lista es un recorrido simple
  del historial. Se oculta en el historial de un archivo, en un resultado de búsqueda y en una
  lista filtrada.
- El **área de detalles** muestra el mensaje completo, el autor, la fecha, el
  hash, los padres y las referencias del commit seleccionado, encima de los archivos que cambió.
- **Enter** sobre un commit (`git.log.reviewCommit`) abre todo lo que cambió como
  una revisión de varios archivos. Con dos commits seleccionados, **Comparar los commits seleccionados**
  (`git.log.compareSelected`) revisa la diferencia entre ellos.
- El menú contextual de un commit tiene Copiar hash, Cambiar a (checkout), Nueva rama desde aquí…, Nueva
  etiqueta…, Revertir commit, Cherry-Pick, Restablecer la rama actual aquí y Crear
  parche…. Revertir o hacer cherry-pick de un commit de fusión pregunta primero qué padre es
  la línea principal. Los comandos de la paleta `Git Log: …` correspondientes actúan sobre el commit seleccionado
  en el historial visible; cuando el historial está oculto, lo abren y piden un commit.
- El **historial de un archivo** sigue al archivo a través de los renombrados.

### Historial de Git de un archivo

**Mostrar historial de Git del archivo** (`git.fileHistory`; `C-x v l`, o Ctrl+Alt+Shift+H en los
demás mapas de teclado, ⌃⇧⌘H en macOS) enumera los commits que cambiaron el archivo activo, en la ventana de
herramientas Historial de Git bajo una etiqueta **Historial de Git: nombre**. También está en el menú de una pestaña, en el
árbol Proyecto y en **Git ▸ Historial y blame**.

- **Enter** o un doble clic sobre un commit abre lo que cambió en ese archivo.
  El menú de la fila empieza con **Mostrar diferencias** y **Comparar con el árbol de trabajo**,
  y sigue teniendo **Revisar commit** para el commit entero.
- La **✕** de la etiqueta, o Escape en la lista de commits, vuelve al historial de la rama.
- **Cargar más** sigue por todo el historial del archivo, una página de 200
  commits cada vez.
- Una búsqueda encuentra también commits de antes de un renombrado. Abarca los 5.000
  commits más recientes del historial del archivo, y la lista lo indica cuando no se buscó en los
  más antiguos. Un término `path:` se ignora en el historial de un archivo, y la barra de estado lo
  indica.
- Un archivo sin seguimiento o aún no confirmado dice que no tiene commits, y un
  clon superficial dice bajo su última fila que el historial anterior no está disponible
  localmente.
- En la lista de archivos bajo el commit, Enter compara esa revisión con el
  archivo de trabajo. Cuando el archivo ya no existe en el árbol de trabajo, muestra
  en su lugar el cambio del commit.

Escribir en el cuadro de filtro acota los commits ya cargados. Pulsar **Enter**
allí (o **Git: Buscar en todo el historial**, `git.log.searchHistory`) busca en
todo el historial lo que dice el cuadro; `git.log.search` pide antes los
términos:

| Término | Significado |
| --- | --- |
| cualquier otra palabra | texto del mensaje; todas las palabras deben coincidir |
| `author:name` | el nombre o el correo del autor contiene `name` |
| `content:text` | commits que añaden o quitan `text` |
| `since:date`, `until:date` | cualquier cosa que Git lea como fecha |
| `path:glob` | commits que tocan una ruta que coincide, desde la raíz del repositorio |

Los términos se separan con espacios, las comillas dobles mantienen los espacios dentro de un término, y
la coincidencia no distingue mayúsculas de minúsculas. Una búsqueda en curso se cancela cuando la sustituyes o
la borras.

**Restablecer** (Soft, Mixed o Hard) indica cuántos commits salen de la rama y
cuántos de ellos no están en el upstream, y pregunta antes de dejar alguno abandonado.
Revertir un commit de fusión pregunta qué padre es la línea principal.

## Blame

`git.toggleBlame` (`C-x v g`) muestra el último commit, el autor y la fecha de cada línea,
en una columna del margen; **Anotar el archivo actual** (`git.annotate`) lo activa. `git.blameShowCommit` abre el diff del commit que cambió por última vez
la línea del cursor.

![Un archivo Java con el margen de blame activado: cada línea muestra su autor y su fecha, y las tres líneas modificadas muestran You · Uncommitted changes](/screenshots/docs/git-blame.png "Anotaciones de blame en el margen; las líneas que aún no has confirmado lo indican.")

- **Anotar la revisión anterior** (`git.blamePreviousRevision`) abre el archivo tal como
  era antes del commit al que se atribuye la línea del cursor, anotado a su vez, para que
  puedas seguir una línea hacia atrás en el historial.
- **Ignorar cambios de espacios** (`git.blame.ignoreWhitespace`) pasa por alto los
  commits que solo cambiaron espacios en blanco (`git blame -w`).
- **Detectar líneas movidas y copiadas** (`git.blame.detectMoves`) sigue las líneas
  movidas o copiadas dentro de un archivo y entre archivos (`git blame -M -C`).
- Un archivo `.git-blame-ignore-revs` en la raíz del repositorio se usa automáticamente
  cuando el ajuste `blame.ignoreRevsFile` de Git no nombra ningún archivo. Un `blame.ignoreRevsFile`
  en tu configuración global de Git que nombra un archivo que este repositorio no tiene se
  omite, así que no impide el blame aquí. Lo mismo ocurre en un
  [host remoto](#repositories-on-a-remote-host), donde la configuración de Git que se lee
  es la del host.

Las dos opciones se aplican a la ventana en la que se activan.

## Enlaces permanentes

**Copiar enlace permanente** (`git.copyPermalink`, en **Git ▸ Historial y blame**) copia
la dirección web del archivo actual en el commit HEAD, con las líneas seleccionadas
(o la línea del cursor) marcadas, lista para pegarla en un chat o en una incidencia. En el
[Mapa del proyecto](/docs/project-map) está en el menú de una tarjeta de código y en el
menú de un archivo o de una carpeta (`projectMap.copyPermalink`).

- Funciona con remotos de GitHub, GitLab, Bitbucket (Cloud y Server / Data Center),
  Gitea, Forgejo, Codeberg, sourcehut y Azure DevOps, en el remoto que sigue la
  rama (si no, `origin`; si no, el primero). Un remoto SSH cuyo host es un
  alias de `~/.ssh/config` (`git@github-work:org/repo.git`) enlaza al host que representa
  el alias, y `ssh.github.com` a github.com.
- En GitHub, un enlace con líneas a un archivo que GitHub muestra renderizado (Markdown, un
  notebook, SVG, CSV) abre su vista de código fuente, donde las líneas aparecen marcadas.
- Las líneas siguen siendo correctas cuando el archivo tiene ediciones sin guardar o sin confirmar por encima
  de ellas. Cuando las líneas seleccionadas están todas sin confirmar, el enlace es al archivo
  entero.
- La barra de estado muestra el enlace que copió, avisa cuando HEAD aún no se ha enviado
  (el enlace funciona en cuanto se envíe) y dice por qué no hay ninguno: no hay repositorio, no hay
  commit, no hay un remoto en un host web o el archivo aún no está confirmado.

## Stashes

**Guardar cambios (stash)…** (`git.stash`) acepta un mensaje opcional y tres opciones:
incluir los archivos sin seguimiento, guardar solo los cambios preparados (Git 2.35 o posterior) y
mantener los cambios preparados en el índice.

**Stashes…** (`git.stashes`) enumera todos los stashes con los archivos que contienen. Enter
muestra los cambios de un stash como una revisión, y cada stash se puede aplicar, recuperar y quitar,
eliminar, convertir en una rama o copiar su nombre. `git.stashPop` aplica
y quita el stash más reciente, `git.unstash` aplica uno que elijas y
`git.stashDrop` elimina uno. Las demás acciones eligen primero un stash: **Recuperar y quitar
un stash…** (`git.stashPopChosen`), **Ver los cambios de un stash…** (`git.stashShow`),
**Crear una rama desde un stash…** (`git.stashBranch`) y **Copiar el nombre de un stash…**
(`git.stashCopyName`).

Un stash que se aplica con conflictos se conserva, y los archivos en conflicto aparecen en
la ventana Confirmar. Un stash que sobrescribiría cambios locales no se aplica.

## Parches

**Crear parche…** (`git.createPatch`) escribe como parche los cambios preparados, los cambios
sin preparar o un commit que elijas, en un archivo o en un búfer nuevo sin título.
**Crear parche…** en una fila del Historial de Git (`git.log.createPatch`) hace lo mismo con
ese commit.

**Aplicar parche…** (`git.applyPatch`) aplica un archivo `.patch`/`.diff`, o el
búfer activo si es un parche, al árbol de trabajo o al índice. El parche
se comprueba primero: uno que no encaja no cambia nada, muestra el mensaje de Git
y ofrece **Probar fusión a 3 bandas**, que aplica lo que encaja y deja marcadores de conflicto
donde no. Esos conflictos aparecen en la ventana Confirmar como cualquier
otro.

Para leer un parche antes de aplicarlo, consulta
[Diferencias y fusión](/docs/diff-merge#diff-viewer).

## Repositorios en un host remoto

Un repositorio en una [carpeta remota](/docs/remote) funciona como uno local, una vez
que su host [puede ejecutar comandos](/docs/remote#allowing-a-host-to-run-commands):
rama y commits por delante y por detrás, archivos modificados, barras de cambios, historial y blame,
preparar archivos enteros o bloques sueltos, confirmar, ramas, stashes, y fetch,
pull y push. Cada comando es el propio `git` del host, ejecutado por la misma conexión
SSH con las credenciales del host (sus claves SSH y sus asistentes de credenciales);
nada pregunta, así que un remoto HTTPS que necesita contraseña falla en lugar de
pedirla. Para usar un `git` distinto del que hay en el `PATH` del host, establece
**Git** para ese host en Ajustes → Remoto; *Git: establecer el comando git* es solo para esta
máquina.

Un proyecto remoto puede contener otros repositorios: un repositorio anidado, un submódulo
u otro árbol de trabajo. Las acciones de Git del árbol Proyecto y del menú de la pestaña sobre sus
archivos actúan sobre el repositorio al que pertenece el archivo, como en local. Editora pregunta
al host dónde están los repositorios del proyecto cuando el proyecto se abre, tras un
Clonar o un Inicializar, y cuando se actualiza el árbol Proyecto. Hasta que el host
responde, un archivo dentro de la carpeta del repositorio actual cuenta como parte de él.

En la ventana de un proyecto remoto, **Clonar** clona en ese host, en una carpeta que
escribes tal como la nombra el host (`~` es allí la carpeta personal de la cuenta); el formulario propone
la carpeta superior del proyecto, y el botón Examinar…, que elige una carpeta local,
se oculta. **Inicializar repositorio…** (`git.init`) también lo crea
en el host. La ventana de herramientas y los comandos de [GitHub](/docs/github) usan el
propio `gh` del host, con la sesión iniciada allí.

Un repositorio en un proyecto cuyas herramientas [se ejecutan en un contenedor](/docs/remote#tools-in-a-container)
o [en una distribución de WSL](/docs/remote#tools-in-wsl-windows) funciona igual,
con el `git` que hay allí y su configuración y credenciales. Los ajustes ignore-revs
del blame funcionan allí igual que en un host.

## Qué se ejecuta automáticamente

Algunos comandos de Git se ejecutan sin que los pidas: el estado, el diff del margen, el historial, el blame
y las lecturas del contenido de archivos ocurren a medida que abres archivos y cambias de pestaña. Editora ejecuta
esas lecturas en segundo plano de forma que la propia configuración de un repositorio no pueda iniciar un
programa a través de ellas. `core.fsmonitor` y los hooks se anulan, los controladores externos de diff
y de textconv se desactivan, y Git nunca espera en una pregunta de la terminal.
A un clon parcial también se le indica que no descargue bajo demanda los objetos que faltan; eso requiere
Git 2.45 o posterior (o una versión de mantenimiento 2.39.4–2.44.1), y las versiones anteriores
lo ignoran.

Los controladores de filtro, elegidos mediante `.gitattributes`, se ejecutan cuando Git tiene que volver a calcular el hash
de un archivo modificado. En una carpeta en la que no has [confiado](/docs/trusted-folders),
las lecturas en segundo plano vacían los que define el propio `.git/config` del repositorio,
así que un repositorio desempaquetado de un archivo comprimido no puede nombrar así un programa que ejecutar;
los de tu propia configuración de Git (Git LFS, por ejemplo) se ejecutan como siempre. En una
carpeta de confianza se ejecutan todos los filtros.

Los comandos que inicias tú (commit, checkout, pull, push y el resto) no
tienen restricciones, así que tus hooks se ejecutan como en una terminal. Un nombre de revisión
que empieza por `-` se rechaza en lugar de pasarse a Git, donde se
leería como una opción.

Ninguna de las lecturas automáticas contacta con un remoto. El único comando de red que Editora
inicia por su cuenta es el [fetch automático](#automatic-fetch) opcional, que está
desactivado de forma predeterminada.

## Ver qué se ejecutó

La consola **Salida** (`tool.buildOutput`) tiene una pestaña **Git** con una
transcripción de lo que Editora ejecutó en tu nombre: la línea de comandos, su salida, y
su código de salida y su duración.

Registra los comandos que *pediste*: commit, push, pull, fetch, checkout,
stash y clone. Deja fuera las lecturas de `status` y `diff` que vuelve a ejecutar en cada
cambio de pestaña, cambio de foco y guardado, que los enterrarían.

Clonar, fetch, pull y push abren la pestaña Git en cuanto empiezan y muestran el
comando en ejecución: la línea de comandos de `git`, luego el propio progreso de Git (contando,
recibiendo, resolviendo, escribiendo) actualizándose en el mismo sitio, y luego la línea de salida. Mientras uno
se ejecuta, el botón **Detener** de la pestaña o `git.cancel` lo cancela. Un comando que falla
también trae la pestaña al frente. Un comando local que tiene éxito no lo hace, así que una acción del
Historial de Git deja el historial a la vista y la transcripción está ahí cuando abres la
ventana.

Un push, un pull, un commit u otro comando de Git que sigue en ejecución cuando cierras su
ventana termina por su cuenta. Si después falla, no se abre ningún diálogo, porque nadie podría verlo. Otra ventana
de Editora abierta lo indica en su lugar, en su barra de estado y en su registro de mensajes como un error
no leído que nombra el proyecto, con la salida de Git en una línea: *Push failed (en la
ventana de site, ya cerrada): remote: rejected by policy · …*. Si no hay otra
ventana abierta, el fallo va al
[Registro de la aplicación](/docs/troubleshooting#seeing-errors-in-a-packaged-build).

Después de un pull, la transcripción enumera los archivos que cambió. Hacer clic en el gráfico de cambios
de un archivo (`4 ++--`) abre un diff de ese archivo entre el commit en el que estabas
y el que trajo el pull; hacer clic en el nombre del archivo abre el archivo.

Para comparar archivos y resolver conflictos de fusión, consulta
[Diferencias y fusión](/docs/diff-merge). Para pull requests, revisiones y ejecuciones de CI, consulta
[GitHub](/docs/github).

---
title: Historial local
description: "Cada guardado se conserva en tu equipo, con etiquetas, comparaciones con el texto actual, la restauración de una versión o de un archivo eliminado, y sus límites."
source: 2168ead55f41
---

Forma parte de [Proyectos, ventanas y archivos](/docs/workspace).

El **Historial local** guarda instantáneas de tus archivos locales a lo largo del tiempo, con independencia de
cualquier control de versiones, así que tienes una red de seguridad incluso fuera de Git. Se registra una
revisión al guardar y al guardar automáticamente. El primer guardado de una sesión conserva también el
texto que tenía el archivo antes, que aparece como *Antes del primer guardado*, de modo que la versión de
la que partiste también está en el historial; un guardado posterior que encuentra el archivo cambiado
por otra cosa conserva esa versión como *Cambio externo*. Un guardado que no cambia
nada no añade ninguna revisión, y los guardados automáticos separados por menos de cinco minutos se funden
en uno, para que una serie de ellos no expulse las revisiones anteriores.
Los [archivos cifrados](/docs/encrypted-files) no tienen revisiones: su texto queda fuera
del historial.

Editora también conserva el texto del archivo antes de que cualquier otra cosa lo reemplace o lo elimine,
y cada fila dice por qué:

| Fila | Cuándo |
| --- | --- |
| *Cambio externo* | Antes de recargar una pestaña porque el archivo cambió en el disco, y antes de que **Descifrar a un archivo…** reemplace un archivo existente |
| *Antes de Revertir* | Antes de que **Archivo: Revertir archivo** o **Búfer: Reabrir con codificación…** descarte ediciones sin guardar |
| *Antes de Reemplazar en archivos* | Antes de que Reemplazar en archivos, o **Actualizar versiones** de Maven, reescriba un archivo que no está abierto |
| *Antes de actualizar enlaces* | Antes de que una [actualización de enlaces de Markdown](/docs/markdown) reescriba un archivo que no está abierto |
| *Antes de una edición del agente de IA* | Antes de que el [agente de IA](/docs/ai) escriba en un archivo que no está abierto |
| *Antes de una respuesta HTTP* | Antes de que una línea `>>!` del [cliente HTTP](/docs/http-client) reemplace un archivo |
| *Antes de una restauración* | Antes de que una restauración desde la vista de carpeta sobrescriba un archivo |
| *Eliminado* | Antes de que Editora elimine un archivo: desde el árbol Proyecto, una edición del servidor de lenguaje o el descarte de archivos sin seguimiento de Git |
| *Antes de ‹operación› (sin deshacer)* | Antes de una edición masiva en un [archivo sin deshacer](/docs/undo-history#files-without-undo) |

**Rollback** y **Descartar** de Git sobre archivos con seguimiento también conservan antes el texto actual,
y se rechazan si no se puede hacer esa copia. **Guardar como administrador**
conserva la versión que reemplaza, igual que un guardado normal.

Una edición del servidor de lenguaje que elimina carpetas copia como máximo 200 de sus archivos.
Cuando eliminaría más, Editora dice cuántos se van sin copia y pregunta
antes de continuar.

Las versiones que reemplaza un guardado se conservan sea cual sea su tamaño. Las copias que se hacen antes de
eliminar o de restaurar desde la vista de carpeta guardan archivos de texto de hasta 5 MB: un archivo binario,
o uno más grande, se elimina o se reemplaza sin copia. Un paso que promete una
copia (una eliminación, una escritura del agente, un descarte de Git) sigue adelante sin ella cuando
el Historial local está desactivado.

La ventana de herramientas **Historial local** enumera las revisiones del archivo activo, de la más reciente
a la más antigua, bajo encabezados por día. Cada fila muestra su etiqueta si la tiene, la hora
y el motivo por el que se registró; el tamaño y la fecha completa están en la información emergente. La
fila más reciente lleva la marca *Actual* cuando coincide con el texto del editor y *Más reciente*
cuando el editor ha cambiado desde entonces (ediciones sin guardar, un deshacer o la restauración de una fila más
antigua). Cuando cambias a una pestaña sin archivo, como una comparación o un terminal, la
ventana se aparta, y vuelve en la siguiente pestaña que tenga un archivo local.

| Acción | Comando | Tecla Emacs | Otros mapas de teclado |
| --- | --- | --- | --- |
| Mostrar u ocultar el Historial local | `tool.fileHistory` | `M-g l` | CUA, Sublime Text, VS Code, IntelliJ: Alt+Shift+H (⌃⌘H en macOS) |
| Mostrar el historial del archivo actual (lo deja abierto) | `history.showActiveFile` | (paleta) | — |
| Poner etiqueta | `history.putLabel` | (paleta) | — |
| Cambios recientes | `history.recentChanges` | (paleta) | — |
| Activar o desactivar el Historial local | `view.toggleLocalHistory` | (paleta) | — |

![La ventana de herramientas Historial local junto a un archivo Java: las revisiones del archivo de la más reciente a la más antigua bajo encabezados por día, cada una con su hora y su motivo, y la seleccionada mostrada como comparación en paralelo con el texto actual y Restaurar](/screenshots/features/local-file-history.png "Historial local: cada guardado y guardado automático del archivo, cada uno a una comparación de distancia.")

**Git ▸ Historial local** tiene la ventana de herramientas, **Poner etiqueta…** y **Cambios
recientes…**, y *Mostrar historial local* está en el menú contextual de una pestaña y en el
árbol Proyecto. El Historial local se activa
en **Ajustes → Espacio de trabajo → Historial local** (*Activar Historial local*). El registro
por archivo de Git es un comando aparte, [Mostrar historial de Git del archivo](/docs/git#git-log).

Selecciona una revisión para verla comparada en paralelo con el archivo actual; la comparación
sigue las ediciones que hagas en el editor. **Ignorar espacios**
(`history.toggleIgnoreWhitespace`) compara las líneas sin sus espacios, y
**Resaltar palabras** (`history.toggleHighlightWords`) marca las palabras cambiadas
dentro de las líneas cambiadas. **Restaurar** reemplaza el texto del archivo por esa revisión,
o usa los **cheurones de aplicar para copiar fragmentos sueltos** de vuelta. En ambos casos
el cambio entra en la pestaña abierta como una edición que se puede deshacer y no se escribe nada en
el disco hasta que guardas; deshacer recupera lo que la restauración reemplazó. Restaurar pregunta
primero solo cuando la pestaña tiene ediciones sin guardar.

| Tecla | Resultado |
| --- | --- |
| `Enter` | Pasar a la comparación de la revisión seleccionada |
| `F2` | Poner o editar la etiqueta de la revisión |
| `F5` | Recargar la lista (`history.refresh`) |
| Tecla de menú o `Shift+F10` | Abrir el menú de la fila (*Restaurar esta versión*, *Poner etiqueta…*) |
| `Tab` | Salir de la comparación hacia el filtro y la lista |
| `Escape` | Borrar un filtro escrito y, después, volver al editor |

Las entradas del menú de la fila también son comandos, para la fila seleccionada:
`history.restoreSelected` y `history.labelSelected`.

Reproduce más partes del Historial local de IntelliJ:

- **Instantáneas con nombre** con *Poner etiqueta* (`history.putLabel`), que aparecen en negrita en la
  lista aunque el contenido no haya cambiado.
- Un **filtro** sobre la lista de revisiones que busca las palabras que muestran las filas
  (etiqueta, motivo, hora y día), además de un selector de **Cambios recientes**
  (`history.recentChanges`) con las revisiones más recientes del proyecto de la ventana
  (en una ventana sin proyecto, de todos los archivos). Al elegir una se abre; en el caso de un
  archivo eliminado, se abre la vista de carpeta con esa revisión seleccionada.
- Una **vista de carpeta**: haz clic derecho en una carpeta del árbol Proyecto y elige *Mostrar
  historial local* para enumerar todos los archivos que contiene con historial, con los **archivos
  eliminados tachados y marcados con una insignia**, y un filtro que busca el nombre de un archivo o
  la etiqueta, el motivo o la hora de una revisión. F2 (o el menú de la fila) pone la etiqueta de una revisión,
  y Delete en la fila de un archivo elimina el historial de ese archivo después de preguntar.
  Al seleccionar una revisión se muestra su comparación, y Enter o **Restaurar** la devuelve a su sitio,
  y vuelve a crear un archivo eliminado; un archivo que todavía existe pregunta antes de
  sobrescribirse, y un archivo abierto en cualquier ventana se restaura en su pestaña de esa ventana.
  La vista sigue abierta, sin perder tu posición, mientras restauras varios archivos, y el menú de
  la fila de un archivo tiene *Eliminar historial…* para ese archivo concreto
  (`localHistory.purgeSelectedFile`). *Historial local: Volver al historial del archivo*
  (`history.backToFile`) sale de ella. Al eliminar un archivo de texto de hasta 5 MB en
  Editora se toma antes una instantánea, lo hayas abierto o no, así que una eliminación
  accidental se puede recuperar.
- El historial **sigue al archivo**. Cambiar el nombre de un archivo o moverlo desde el árbol Proyecto
  conserva sus revisiones, y un archivo creado con **Guardar como** empieza con una copia del
  historial del original, de todas las ventanas, en cuanto se registra su primer guardado
  (el original conserva el suyo). La copia comparte el contenido almacenado, así que no añade
  nada al tamaño del proyecto.
- **Eliminar el historial definitivamente**: *Historial local: Eliminar el historial del archivo
  actual…* (`localHistory.purgeFile`) e *Historial local: Eliminar el historial del
  proyecto…* (`localHistory.purgeProject`) quitan las instantáneas de forma permanente, de los
  registros de todas las ventanas, tras una confirmación que indica cuántas instantáneas
  se van. Cuando una copia de Guardar como comparte algunas de las instantáneas de un archivo, la pregunta
  ofrece eliminar también las instantáneas compartidas de esas copias. Si el contenido no puede
  salir del disco en el momento, la barra de estado dice por qué: otro Editora en ejecución
  comparte la configuración, una copia de seguridad del índice todavía lo incluye o aún no se puede confiar en el
  índice del historial.

Restaurar valida la revisión almacenada y comprueba que el archivo no haya
cambiado mientras se cargaba. Si alguna de las dos comprobaciones falla, el archivo actual y el contenido del editor
quedan intactos, y la barra de estado dice qué comprobación falló. Una
restauración desde la vista de carpeta que sobrescribe un archivo en el disco guarda antes una copia de
lo que reemplaza (*Antes de una restauración*).

El Historial local de un archivo es el mismo en todas las ventanas, sea cual sea la ventana de proyecto que lo
registró, y un panel abierto sigue los guardados, las etiquetas y las eliminaciones hechos en
otra ventana.

Las instantáneas se deduplican por contenido y se guardan comprimidas con gzip en tu carpeta de
configuración, y se podan según límites configurables (**Ajustes → Espacio de trabajo → Historial local**,
o los tres comandos):

| Límite | Comando | Valor predeterminado |
| --- | --- | --- |
| Máximo de revisiones por archivo | `history.setMaxPerFile` | 50 |
| Antigüedad máxima en días; 0 significa sin límite de antigüedad | `history.setMaxAgeDays` | 30 |
| Tamaño máximo por proyecto, en MB de texto sin comprimir | `history.setMaxTotalMb` | 50 |

El límite de tamaño se aplica a cada proyecto y cuenta una sola vez el contenido que comparten varias
revisiones. Cuando un proyecto lo supera, un archivo que está por encima de su parte justa pierde
primero sus propias revisiones antiguas, para que un archivo grande no expulse el historial de los demás
archivos, incluso cuando los archivos grandes por sí solos superan el límite. El límite es
flexible: la revisión más reciente de un archivo, las revisiones con etiqueta y las copias hechas antes de
una eliminación nunca se quitan por tamaño. Las revisiones con etiqueta y las copias hechas antes de una
eliminación tampoco cuentan para las revisiones por archivo y, junto con la revisión más reciente
de un archivo, sobreviven al límite de antigüedad: se conservan seis veces más tiempo (al menos
180 días). Bajar un límite pregunta primero cuando eliminaría historial existente,
e indica cuántas instantáneas de cuántos archivos se irían. Está activado de forma
predeterminada, es solo local y está desactivado en el modo de interfaz simple.

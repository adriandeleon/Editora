---
title: "Mapa del proyecto: notas, cambios y recorridos"
description: "Notas en las tarjetas, cambios recientes y responsables, revisión de cambios, dependencias y métricas, vistas de trabajo, recorridos, carpetas grandes y exportación del mapa."
source: d54ae3533471
---

Parte del [Mapa del proyecto](/docs/project-map): lo que el mapa superpone a un proyecto, y las vistas, los recorridos y las imágenes que guardas de él.

## Notas en las tarjetas

Selecciona texto en una tarjeta de vista previa (de un archivo o de una declaración) y aparece
una pequeña barra sobre la selección con **Añadir nota personal**; la petición de la nota se abre sobre
la ventana del Mapa y nombra el archivo y las líneas. Los mismos atajos que añaden una nota
o alternan un marcador en un editor (`C-c n` y `C-c m` en el mapa de teclado Emacs) funcionan
dentro de una tarjeta con el foco, sobre el archivo de esa tarjeta.

El botón **Notas** antes de **Abrir** cuenta las notas de lo que muestra la tarjeta y
las pega a su lado como pequeñas hojas editables, cada una unida por un conector a su
línea, que se marca en el ámbar de la nota.

- Las teclas de cursor del mapa de teclado funcionan en una hoja como en el cuadro de Notas del editor (`C-f`,
  `C-b`, `C-n`, `C-p`, `C-a`, `C-e`, `M-f`, `M-b` en el mapa de teclado Emacs), y también
  en una tarjeta de notas.
- La **×** de una hoja quita esa nota de la tarjeta; sigue guardada y
  vuelve la próxima vez que la tarjeta muestre sus notas.
- Caben hasta dos pilas de hojas junto a una tarjeta; el resto se reúne en una sola hoja **+K
  notas más** que abre la tarjeta de notas del archivo.
- Las notas siguen los cambios hechos en el archivo fuera de Editora; una cuyo texto ya no
  se encuentra se marca como huérfana.
- Mientras **Ocultar todas las notas personales abiertas** está activado, el botón Notas lo dice.

La insignia de Notas personales de un archivo en el mapa, y **Notas personales** en el menú de su
fila, abren la tarjeta del archivo con sus notas ya fuera. Las notas de una carpeta se abren en
una tarjeta de notas propia. En una tarjeta de notas, cada nota lleva su línea como encabezado;
haz clic en el encabezado para abrir el archivo ahí.

## Cambios recientes y responsables

⋯ → **Mostrar cambios recientes** calienta cada fila según cuántas veces cambió en los últimos
90 días, con una barra de calor a lo largo del pie de la fila. Pasa el puntero sobre una fila para ver cuántos
commits la tocaron y quién la cambió por última vez. La opción está desactivada de forma predeterminada.

- Las fusiones se dejan fuera, y un historial muy largo solo se lee hasta un límite, para que
  el Mapa siga siendo rápido; un archivo renombrado o movido conserva su historial.
- Una carpeta nunca está más caliente que la carpeta en la que está.
- Un clon superficial solo cuenta el historial que contiene, así que un clon de un solo commit
  no muestra calor.
- Cuando no hay nada que mostrar (un clon superficial, sin historial de Git, sin commits en
  el periodo) o solo se leyeron los commits más recientes, activar la opción lo dice
  en la línea de estado del Mapa.

Si el proyecto tiene un archivo `CODEOWNERS` (en `.github/`, la raíz, `docs/` o
`.gitlab/`, con las secciones de GitLab y sus responsables predeterminados) o archivos
`OWNERS` al estilo de Kubernetes, la información emergente de cada fila dice quién es su responsable, y quién lo revisa cuando un
archivo `OWNERS` nombra revisores. Una carpeta cuyo archivo `OWNERS` solo nombra revisores
los muestra como revisores, y sus responsables vienen de la carpeta superior más cercana que
nombra aprobadores. Los equipos y los alias se muestran como los escribe el archivo: todo se
lee de los propios archivos del proyecto, sin red, y un archivo de responsables editado se
vuelve a leer.

La tarjeta de [Resumen del proyecto](/docs/project-map#project-overview) añade ambas cosas: **Lo más cambiado (90
días)** enumera las carpetas donde se hace más trabajo, contando los commits a
los archivos propios de cada carpeta y dejando fuera las carpetas generadas, de terceros e ignoradas,
y **Responsables** enumera quién es responsable del proyecto y de sus carpetas de nivel superior. La
línea de estado de una tarjeta termina con el último cambio de su archivo o su declaración; en un clon
superficial, un cambio más antiguo que el historial del clon se lee *anterior al historial de este
clon superficial*.

**Historial de la declaración**, en el submenú **Git** ▸ de una tarjeta de declaración o en el menú de una
fila de Estructura (`projectMap.declarationHistory`), abre a su lado una tarjeta
que enumera cada commit que cambió ese método, esa clase o ese campo, los más recientes
primero, con cuántos commits y autores hay y quién lo añadió.

- Bajo la lista, **Cambios** muestra lo que el commit elegido cambió en él, y
  **Blame** muestra quién cambió por última vez cada una de sus líneas.
- `Enter` o un doble clic (o **Abrir commit**) abre las diferencias del commit para el
  archivo en el editor.
- Las líneas que aún no se han confirmado no tienen historial, y la tarjeta lo dice.

## Revisar cambios

⋯ → **Revisar cambios** (`projectMap.reviewChanges`), o **Mostrar cambios**
(`projectMap.changes`) sobre un archivo o una carpeta con cambios, abre la tarjeta **Cambios**:
cada archivo cambiado frente a HEAD bajo la carpeta del Mapa, también los que no tienen seguimiento, con
las líneas que añade y quita cada uno, y bajo ellos las diferencias del archivo elegido, con sus
líneas numeradas como en el archivo antiguo y en el nuevo y marcadas las palabras que cambia una línea
cambiada.

- `F7` / `Shift+F7`, las flechas, o las teclas de Cambio siguiente / Cambio anterior de tu mapa de teclado
  (`git.nextChange`, `git.previousChange`) escritas en el Mapa recorren los
  fragmentos de todos los archivos.
- `Enter` sobre una línea abre ahí la tarjeta de ese archivo, `Ctrl+Enter` (**Abrir en el
  editor**) el editor, y **Comparar con HEAD** las
  [diferencias](/docs/diff-merge#diff-viewer) lado a lado.
- La tarjeta sigue el estado de Git mientras guardas y confirmas; **Actualizar** vuelve a preguntar
  a Git.

**Revisar una rama.** El menú **Frente a** de la tarjeta elige con qué se compara el árbol de trabajo:
*Cambios sin confirmar (frente a HEAD)*, *Esta rama, desde que salió de*
la rama predeterminada, o *Desde que salió de otra rama*. Las dos últimas muestran
todo lo que cambia tu rama, confirmado o no, como lo hace una pull request. Los archivos
cambiados de la rama reciben una franja en el mapa, y las carpetas que los contienen una
atenuada, con una información emergente que lo dice. **Comparar con la base** abre las diferencias
del editor de un archivo frente al commit en el que salió la rama.

## Dependencias y métricas de código

**Dependencias**, en el menú de una carpeta o de un archivo de código fuente en el Mapa o en el menú de una tarjeta
de código, y ⋯ → **Dependencias del proyecto**, abren una tarjeta que muestra qué usa un
archivo o una carpeta del proyecto y qué lo usa.

- **Alrededor** lo dibuja en el centro, lo que lo usa a la izquierda y lo que usa
  a la derecha, **Archivos** una caja por archivo o **Carpetas** una caja por carpeta,
  con lo que está en ambos lados marcado con **⇄**.
- Para una carpeta, **Dentro** muestra cómo se usan entre sí sus partes como una matriz
  ordenada para que los ciclos destaquen.
- Pulsa cualquier cosa (una caja o una celda) para enumerar las líneas de import que hay detrás, y
  pulsa una línea para abrirla; `Enter` lleva la tarjeta a un archivo o una carpeta, y
  `Backspace` vuelve atrás.

La tarjeta lee los imports de los archivos en Java, Kotlin, Groovy, Scala, C#, PHP,
Python, JavaScript, TypeScript, Go, Rust, C, C++, Ruby y Dart, sin
compilación ni servidor de lenguaje.

⋯ → **Mostrar dependencias de la selección**
(`projectMap.toggleDependencyOverlay`) tiñe las filas que usa el archivo o la carpeta
seleccionados (violeta), las filas que lo usan (oliva) y las filas que están en ambos lados
(ámbar), carpetas incluidas, para que una carpeta contraída siga mostrando que hay algo en
ella implicado. La información emergente dice en qué lado está una fila, y la línea de estado
cuántos archivos hay en cada sentido. Lee los mismos imports que la tarjeta Dependencias y
se recuerda por espacio de trabajo.

**Métricas de código**, en el menú de una carpeta en el Mapa, o ⋯ → **Métricas de código
del proyecto**, abre una tarjeta que enumera los archivos de la carpeta (**Archivos**) o sus
subcarpetas sumadas (**Partes**), con sus líneas de **Código** y
**Comentarios**, su **Complejidad** (puntos de decisión: `if`, bucles, `case`,
`catch`, `&&` y `||`, `?:`) y sus **Cambios**, los commits de los últimos 90
días.

- **Punto caliente** puntúa el código que es a la vez complejo y cambia a menudo, 100 para el
  más caliente, y los más calientes van primero; sin historial de Git, van primero los más
  complejos.
- Cualquier columna ordena. El resumen da los totales de la carpeta y su código por
  lenguaje.
- `Enter` abre la tarjeta de un archivo o entra en una subcarpeta, y `Backspace` vuelve
  atrás.

## Vistas de trabajo

Una vista de trabajo es una vista del Mapa a la que puedes volver.

- **Guarda una.** Elige ⋯ → **Vistas de trabajo** ▸ **Guardar la actual como…** y dale
  un nombre. Conserva las carpetas abiertas, la fila seleccionada, el zoom y el desplazamiento, y
  las tarjetas abiertas con sus columnas Estructura, fijaciones, cursor y posición de desplazamiento,
  y las respuestas que se pidieron desde ellas (referencias, llamadores y el resto, con sus
  conectores y su lista **+N más**), que vuelven sin preguntar otra vez al servidor
  de lenguaje. Guardar con un nombre que ya usaste reemplaza esa vista.
- **Vuelve a mostrarla.** Elige la vista en el mismo menú. Vuelve como lo haría un
  reinicio: la búsqueda se borra, un recorrido en reproducción termina, las tarjetas que
  tienes abiertas ahora se cierran, y las carpetas y las tarjetas de la vista vuelven con el zoom
  y el desplazamiento que guardaste. Lo que se haya eliminado desde entonces se descarta.
- **Eliminar** ▸ quita una.

### Varias vistas de trabajo a la vez

- **Añadir al mapa** ▸ *vista* (o **Mapa del proyecto: Añadir conjunto de trabajo al mapa**) abre las
  tarjetas de una vista junto a las tarjetas que tienes abiertas, sin cerrar nada, como un
  **grupo**: sus tarjetas quedan dentro de un contorno suave del color del grupo, con un
  chip que lo nombra arriba a la izquierda. Añade otra vista y llega como un grupo
  propio. Solo se abren tantas tarjetas como permite **Máximo de tarjetas abiertas**; ninguna de las tuyas
  se cierra por ellas, y la línea de estado dice cuántas se quedaron fuera.
- **Mueve un grupo** arrastrando su chip, o con `Alt` y las teclas de flecha
  mientras el chip tiene el teclado.
- **El menú del chip** (haz clic en él, o abre su menú contextual): **Guardar el grupo** guarda las
  tarjetas del grupo como la vista de trabajo de su nombre (cuando una vista de trabajo con ese
  nombre, en mayúsculas o minúsculas, ya muestra otra cosa, pregunta antes de
  reemplazarla), **Ordenar el grupo** aparta sus tarjetas
  unas de otras, **Cerrar el grupo** las cierra (las tarjetas fijadas se quedan), **Desagrupar**
  conserva las tarjetas y quita el contorno, y **Color** ▸ elige uno de seis
  colores.
- **Las tarjetas se unen a su grupo.** Una tarjeta que abres desde una tarjeta agrupada —Ir a
  la definición, llamadores, referencias— se une al grupo de esa tarjeta. El menú
  **Tarjeta** ▸ de una tarjeta tiene **Mover al grupo…** (un grupo del mapa, o uno nuevo al que
  das nombre) y **Quitar del grupo**.
- **Reunir tarjetas** mantiene junto cada grupo, en una fila propia.
- Los grupos, sus colores y sus tarjetas vuelven después de un reinicio.

Las vistas de trabajo se guardan por espacio de trabajo, y el menú solo enumera las vistas de la
carpeta que muestra el Mapa. Necesitan una carpeta local.

## Recorridos

Un recorrido es una visita guiada por el código. Se guarda en la carpeta
`.editora/map-trails/` del proyecto, así que el equipo puede confirmarlo y todos obtienen la
misma visita.

- **Crea un recorrido.** Elige ⋯ → **Recorridos** ▸ **Nuevo recorrido…** y dale un nombre.
  Luego abre una tarjeta sobre el código que quieres mostrar y elige **Añadir esta tarjeta como
  parada**, en el menú de la tarjeta o en ⋯ → **Recorridos**. Escribe una nota para la parada,
  o déjala vacía. Una parada conserva el archivo y las líneas de la tarjeta: la declaración de una
  tarjeta de declaración, si no, las líneas que seleccionaste, y si no, las líneas a la vista.
- **Reprodúcelo.** Elige ⋯ → **Recorridos** ▸ **Reproducir** y el nombre del recorrido. Una barra en
  la parte superior del mapa muestra *Parada 3 de 9* y el título de la parada, con **‹ ›** para
  avanzar, o `Ctrl+Right` / `Ctrl+Left` (`⌘` en macOS) desde el mapa, la barra
  o una nota. Los comandos de la paleta *Mapa del proyecto: Parada siguiente del recorrido*
  (`projectMap.trailNext`), *Parada anterior del recorrido* (`projectMap.trailPrevious`)
  y *Cerrar el recorrido* (`projectMap.trailClose`) hacen lo mismo y se pueden asignar a
  teclas.
- **Cada parada** abre su tarjeta en las líneas de la parada, con tu nota pegada a su
  lado; una tarjeta que fijas durante una parada se queda abierta cuando la visita avanza. Si
  cierras la tarjeta de la parada, el título de la barra dice *(tarjeta cerrada)* y hacer clic en él
  vuelve a mostrar la parada.
- **Termínalo** con la **×** de la barra, o con `Escape` en el mapa o en la barra. La
  visita termina antes de que se cierre ninguna tarjeta, y deja abierta la última tarjeta.
- **Edítalo.** **Editar** en la barra o en ⋯ → **Recorridos** abre las paradas del recorrido
  en una tarjeta sobre el mapa. **Subir** y **Bajar** (`Alt+Up` /
  `Alt+Down`), **Quitar** (`Delete`), **Renombrar…** y **Nota…** cambian una parada;
  **Reproducir desde aquí** (`Enter`, o un doble clic) empieza la visita en ella, y
  **Renombrar recorrido…** cambia el nombre del recorrido. Cada cambio se guarda al instante, salvo que
  el archivo haya cambiado en el disco mientras tanto (por un pull, por ejemplo): entonces el editor muestra el
  recorrido tal como está ahora y no guarda nada.

### Archivos de recorrido

- Una parada nueva va al recorrido que creaste, reprodujiste o editaste por última vez; si aún no hay ninguno,
  Editora pide primero el nombre de un recorrido nuevo.
- Un archivo de recorrido se puede nombrar o renombrar a mano.
- Una parada cuyo archivo ya no existe, o cuyas líneas están más allá del final de su archivo, lo dice
  en la línea de estado.
- Un archivo de recorrido que no se puede leer se enumera con el motivo y se deja como está,
  y uno escrito por un Editora más reciente, o con más de 200 paradas o con campos
  que Editora no conoce, se reproduce pero no se puede editar.
- Los recorridos necesitan una carpeta local.

## Carpetas grandes

- **Un proyecto local.** Una columna enumera su **carpeta completa**, hasta 50.000
  entradas, así que puedes desplazarte por una carpeta de miles de archivos de arriba abajo.
  Las carpetas completas enumeran como máximo 60.000 filas entre todas; pasado eso, una carpeta termina
  en **+N más…**.
- **Un [proyecto SSH](/docs/remote).** Una columna muestra hasta **300 filas** de una
  carpeta y termina en una fila **+N más…** que carga las 300 siguientes; después de
  cargarlas, la selección continúa en la primera fila nueva.
- El encabezado de una columna dice *mostradas/total* siempre que un filtro o un límite oculta
  filas, y su propio filtro busca en toda la carpeta, no solo en las filas ya
  cargadas.

El mapa en conjunto muestra como máximo **1.200 filas**; una carpeta larga cuenta como una
pantalla de ellas, para que no desplace a las demás columnas. La columna que
estás leyendo conserva sus filas cuando se abren otras columnas.

- Cuando se alcanza el límite, la línea de estado lo dice, y una carpeta que no
  cabe se queda abierta con una fila **Sin cargar** hasta que cierras una columna; cuando
  no hay otra columna que cerrar, escribe en el filtro de la carpeta larga para encontrar
  el resto.
- Una carpeta vacía o ilegible abre una columna que lo dice (una ilegible,
  también en la línea de estado).
- Una carpeta en un montaje lento o bloqueado muestra **No responde** en lugar de
  retener el mapa; el Mapa no vuelve a esperarla.

El Mapa vuelve a enumerar una carpeta solo cuando ha cambiado. Abrir un archivo desde el
Mapa o moverte entre las ventanas de Editora no vuelve a leer tus carpetas, y
volver desde otro programa solo comprueba cuáles cambiaron. En un proyecto SSH,
el listado de una carpeta se reutiliza durante 30 segundos.

Los archivos se ordenan en orden natural (`note-2` antes que `note-10`) aquí y en el árbol del
Proyecto. Una carpeta cuyos nombres son todos hashes (un corpus de fuzzing, una caché, un almacén
de objetos) se ordena en simple orden de caracteres, para que puedas buscar un prefijo de hash.

## Gestión de archivos

El mapa trabaja con **una fila a la vez**: su menú contextual, `F2` y `Delete` actúan sobre
el archivo o la carpeta seleccionados, con las acciones de Nuevo, Cambiar nombre, Eliminar y mover del árbol.
Cambiar a un nombre que ya existe lo dice, y un cambio de nombre que solo cambia mayúsculas y minúsculas
funciona en discos que no las distinguen. La selección múltiple y arrastrar para mover están en el
[árbol del Proyecto](/docs/workspace#projects), no en el Mapa. Las tarjetas de vista previa y de notas siguen a un
archivo que renombras o mueves dentro de Editora.

## Imprimir y exportar el mapa

**Imprimir…** y **PDF…** en el menú de opciones, o *Mapa del proyecto: Imprimir…*
(`projectMap.print`) y *Mapa del proyecto: Exportar a PDF…*
(`projectMap.exportPdf`), generan **todo el mapa**, no solo la parte en pantalla,
con la dirección, los filtros, las ramas abiertas y las posiciones de las columnas actuales. Las columnas
son claras sea cual sea el tema.

- Las tarjetas de vista previa, de notas y de Resumen abiertas, lo que tienen pegado y sus
  conectores se imprimen donde están en el mapa, como se ven en pantalla;
  las páginas crecen para abarcar una tarjeta que está más allá de las columnas.
- Un mapa más ancho que alto va en una página apaisada.
- Un mapa un poco demasiado grande para una página se reduce un poco, con etiquetas no
  menores de 6 pt; uno más grande se divide en varias páginas, y la
  barra de estado dice cuántas. Una impresión o un PDF ocupa como máximo 40 páginas: un mapa
  más grande se reduce para que quepa en ellas, y la barra de estado lo dice.
- Una carpeta larga se genera con sus primeras 300 filas y una fila **+N más**, no
  con todos los archivos.
- En el PDF se puede buscar: cada nombre que contiene es texto, así que la búsqueda, la
  selección y la copia de un visor de PDF llegan a él.

La vista previa de impresión y el diálogo Guardar se abren sobre la ventana del Mapa. Consulta
[Impresión y exportación a PDF](/docs/print-pdf) para la vista previa y el diálogo Guardar.

⋯ → **Exportar** ▸ guarda el mapa como imagen:

- **PNG…** guarda todo el mapa, incluidas las partes fuera de la vista, tal como se ve con el
  zoom actual y al doble de su tamaño, con las tarjetas y sus conectores pero sin la barra de zoom ni
  el resumen. Un mapa muy grande se guarda más pequeño, hasta 8.192 píxeles por lado.
- **SVG…** guarda todo el mapa, dispuesto como lo disponen Imprimir y PDF, con cada
  nombre como texto que puedes buscar y copiar. Deja fuera las tarjetas abiertas.

El diálogo Guardar se abre sobre la ventana del Mapa en la carpeta del proyecto, y la línea
de estado dice dónde fue a parar el archivo.

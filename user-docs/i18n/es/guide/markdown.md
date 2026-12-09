---
title: Markdown, Mermaid y vista previa
description: "La vista previa de Markdown en vivo, los comandos de formato, los enlaces wiki, el linting, las matemáticas LaTeX, Mermaid y la exportación a PDF, HTML, Word u OpenDocument."
source: f4bb37411445
---

Editora representa Markdown de forma nativa (sin navegador incrustado) y además ofrece a los archivos Markdown
un conjunto completo de ayudas de edición. Los archivos terminados en `.md`, `.markdown`, `.mdown`,
`.mkd`, `.mkdn`, `.mdwn`, `.mdx`, `.Rmd` y `.qmd` se abren todos como Markdown.

Esta página trata la [vista previa](#live-preview), la [edición](#editing),
las [tablas](#tables), el [formato](#formatting),
el [autocompletado y la navegación](#completion-and-navigation),
los [enlaces, enlaces wiki y enlaces entrantes](#links-wiki-links-and-backlinks),
el [linting](#linting-math-and-editing-aids), [Mermaid](#mermaid-diagrams),
la [exportación](#export-and-print) y los [ajustes](#settings).

## Vista previa en vivo

Los archivos Markdown tienen una vista de 3 modos al estilo de IntelliJ, desde un control flotante en la
parte superior derecha del editor:

- **Editor**: solo el código fuente.
- **Dividido**: el código fuente a la izquierda y la vista previa a la derecha.
- **Vista previa**: solo la página representada.

![Un archivo Markdown en modo Dividido: el código fuente a la izquierda y la vista previa representada a la derecha, con un encabezado, una lista de tareas, una tabla y un bloque de código, y el control Editor / Dividido / Vista previa arriba a la derecha](/screenshots/docs/markdown-preview.png "Modo Dividido: el código fuente a la izquierda y la vista previa en vivo a la derecha.")

Un archivo se abre en la vista en la que se mostró por última vez. Un archivo sin vista recordada,
y un búfer Markdown nuevo sin título, se abren en la vista predeterminada definida en
**Ajustes → Markdown** (*Abrir archivos Markdown en*, Editor de forma predeterminada).

En Dividido, los dos paneles se mantienen en el mismo bloque al desplazar cualquiera de ellos (desactívalo
con *Ver: Alternar la sincronización de desplazamiento de la vista previa de Markdown*), y el bloque que
contiene el cursor se marca en la vista previa. Al cambiar a Vista previa, la página se abre en
el lugar que estabas editando. El zoom y la posición del divisor de Dividido se
recuerdan por archivo.

La vista previa se construye a partir de CommonMark + GFM y busca parecerse a GitHub: casillas
reales en las listas de tareas, código en línea con forma de píldora, encabezados subrayados, tablas e imágenes
(locales y remotas, incluidas las insignias SVG; consulta [Imágenes remotas](#remote-images)).
Se actualiza en vivo mientras escribes, sigue
el tema activo o su propio interruptor claro/oscuro, y recuerda su modo por archivo.
Una edición reconstruye solo el bloque que toca, y un documento largo se construye
por partes.

Más allá de GFM, también representa:

- **Front matter YAML**, como una tabla en la parte superior. *Ocultar el front matter en la
  vista previa* lo omite, también en las impresiones.
- **Alertas de GitHub**: `> [!NOTE]`, `[!TIP]`, `[!IMPORTANT]`, `[!WARNING]` y
  `[!CAUTION]` como cuadros con color y título.
- **Notas al pie**, numeradas y enlazadas en ambos sentidos, incluidas las notas al pie en línea
  (`^[…]`).
- **Códigos cortos de emoji** (`:rocket:`), y texto `==highlight==`, `^superscript^`,
  `~subscript~` y `++inserted++`. Un solo par de virgulillas pegado a la palabra
  anterior es un subíndice (`H~2~O`); separado, `~struck~` es
  tachado, igual que `~~struck~~`.
- **Listas de definiciones** y **anclas de encabezado**.
- **Matemáticas LaTeX** (consulta [Matemáticas LaTeX](#latex-math)) y diagramas **Mermaid** (consulta
  [Diagramas Mermaid](#mermaid-diagrams)).
- **Un subconjunto seguro de HTML**: `<br>`, `<kbd>`, `<sub>` / `<sup>`, `<b>`, `<i>`,
  `<em>`, `<strong>`, `<code>`, `<a>`, `<img>`, `<details>` / `<summary>` y
  `align="center"`.

Los bloques de código muestran su lenguaje y se desplazan de lado en lugar de ajustar las líneas, igual que
las tablas anchas. Señala un bloque de código delimitado o sangrado y aparece un botón de copiar
en su esquina superior derecha, junto al lenguaje: un clic copia el código del
bloque, y una marca de verificación indica que ha funcionado. Un bloque ` ```console ` o ` ```shell-session ` se muestra como una sesión
de terminal: el prompt (`$ `, `# `, `user@host:~$ `, `(venv) $ `) aparece atenuado, el
comando que le sigue se resalta como shell, y las líneas que imprimió quedan sin formato. Una imagen que falta muestra su texto alternativo, y una imagen local que cambia
en el disco se vuelve a cargar. Un documento vacío dice *Todavía no hay nada que mostrar*. La
ventana de herramientas Estructura muestra el esquema de encabezados `#`…`######` del documento para
navegar rápidamente.

Un archivo Markdown de más de 2 millones de caracteres que además se ha abierto en
[modo de archivo grande](/docs/troubleshooting#performance) es demasiado para que la vista previa siga cada
edición: una franja lo indica, y su botón **Actualizar** (`preview.refresh`) lo vuelve a
representar. Hasta 2 millones de caracteres la vista previa sigue en vivo, incluso en modo de archivo
grande (una imagen `data:` pegada puede hacer una línea lo bastante larga para eso).

La vista previa limita las celdas de tabla y el anidamiento de bloques y en línea. El texto anidado más allá del
límite se muestra como texto sin formato. Una tabla que supera el **límite de tablas** (una tabla de 2,3 MB
lo alcanza) se señala en la vista previa en lugar de dejarla en blanco.

### Trabajar en la vista previa

Haz zoom con el control `−` / `+` o con Ctrl+rueda. En modo Vista previa, **Space** /
**PageDown** y **Backspace** / **PageUp** desplazan la página. El botón claro/oscuro de la
vista previa pasa de seguir el tema de la aplicación al otro tema, luego al
tema propio de la aplicación fijado, y luego vuelve a seguirlo.

Un **enlace en la vista previa se puede pulsar** y muestra un cursor de mano. Los enlaces `http`, `https`
y `mailto` se abren en el navegador o en el cliente de correo del sistema; un enlace relativo o
`file:` se abre dentro de Editora cuando apunta a un archivo del proyecto o de la
carpeta del documento; los enlaces `#heading`, `other.md#heading`, de referencia y wiki saltan
a su destino (consulta [Seguir enlaces](#following-links)). Cualquier otro enlace se
rechaza con un mensaje de estado. Hacer clic derecho en un enlace nunca lo abre.

- Las **casillas de tareas** se pueden pulsar para marcar o desmarcar el elemento en el código fuente.
- **Una imagen o un diagrama** se abre ampliado con un clic, con **Ver más grande** en el
  menú contextual, o con Enter o Space cuando tiene el foco del teclado. Esc
  lo cierra.
- **Tab** recorre los enlaces y las imágenes de la página.
- **Buscar** busca en el texto representado cuando solo se muestra la vista previa, con las
  mismas opciones de mayúsculas, palabra completa y expresión regular que el editor.
- **Ir al código fuente**: haz doble clic junto al texto de un bloque (o
  Ctrl/Cmd+doble clic en cualquier parte de él), o elige **Ir a la línea de origen** en el
  menú contextual, y el cursor del editor se coloca en la línea de la que procede el bloque.

Mientras solo se muestra la vista previa, los comandos de edición se rechazan con un mensaje
de estado en lugar de cambiar el código fuente oculto; cambia a Editor o Dividido para editar.

### Seleccionar y copiar

El texto de la vista previa se selecciona como el texto de un documento: arrastrar, doble clic en una palabra,
triple clic en un bloque, Shift+clic, Shift+flechas y Seleccionar todo funcionan a través de
párrafos, encabezados, listas, tablas, bloques de código y alertas. Copiar pone en el portapapeles tanto texto
sin formato como HTML con formato, así que al pegar en un procesador de textos o en un
correo se conserva el formato.

El menú contextual ofrece **Copiar** (cuando hay una selección), **Copiar todo**,
**Seleccionar todo**, **Ir a la línea de origen**, **Ver más grande** (sobre una imagen), **Copiar
dirección del enlace** (sobre un enlace), **Copiar bloque de código** (sobre un bloque de código) y **Copiar como
HTML**, y después las exportaciones e **Imprimir…**.

| Acción | Comando |
| --- | --- |
| Copiar la selección, o toda la página representada como texto enriquecido | `preview.copy` |
| Copiar la página representada como marcado HTML | `preview.copyHtml` |
| Copiar todo el texto representado | `preview.copyAll` |
| Copiar el bloque de código o el enlace en el que empieza la selección | `preview.copyCode` / `preview.copyLink` |
| Mostrar a tamaño completo la imagen o el diagrama en el que está la selección | `preview.enlarge` |
| Mover el cursor del editor al código fuente de la selección | `preview.goToSource` |

### Vista previa al lado o en una pestaña

La vista previa también puede tener una pestaña propia:

| Acción | Comando |
| --- | --- |
| Abrir una pestaña de vista previa en el siguiente grupo de editores | `view.markdownPreviewToSide` |
| Abrir una pestaña de vista previa en este grupo de editores | `view.markdownPreviewTab` |
| Fijar la pestaña de vista previa a su archivo, o dejar que vuelva a seguir | `view.toggleMarkdownPreviewLock` |

Una pestaña de vista previa sigue al archivo Markdown activo (su cabecera dice *Sigue*)
hasta que la fijas al archivo que muestra (*Fijada*). *Markdown: abrir vista previa al
lado* también está en el menú **Ver**.

### Imágenes remotas

**Cargar imágenes remotas en la vista previa**, en **Ajustes → Markdown**, elige qué
pasa con las imágenes de la web:

- **Siempre** las carga.
- **Preguntar para cada documento** (lo predeterminado) no descarga nada cuando se abre
  un documento; una barra en la parte superior de la vista previa indica que el documento tiene imágenes remotas
  y ofrece **Cargar**. Un README de un repositorio que acabas de clonar no puede descargar
  una imagen de seguimiento en el momento en que lo previsualizas.
- **Nunca** muestra su texto alternativo y no descarga nada.

*Markdown: Definir la carga de imágenes remotas…* elige una de las tres, y *Ver: Alternar
imágenes remotas en la vista previa de Markdown* alterna entre Siempre y Nunca.

## La barra de formato

Selecciona texto en un archivo Markdown y aparece una pequeña barra de formato encima de la
selección con negrita, cursiva, tachado, código en línea, enlace, listas con viñetas,
numeradas y de tareas, cita, insertar tabla y un selector de nivel de encabezado.
La barra muestra el nivel de encabezado actual y qué estilos están activos, y sus
descripciones emergentes nombran el atajo de cada comando cuando el mapa de teclado tiene uno. Las mismas
acciones son comandos con combinaciones de `markdown-mode` de Emacs:

![Un archivo Markdown con tres palabras seleccionadas y la barra de formato encima: negrita, cursiva, tachado, código, enlace, listas con viñetas, numeradas y de tareas, cita, tabla y un selector de nivel de encabezado que dice Normal](/screenshots/docs/markdown-format-bar.png "Selecciona texto y la barra de formato aparece encima.")

| Acción | Comando | Tecla de Emacs |
| --- | --- | --- |
| Negrita / cursiva / tachado / código | `markdown.bold` … | `C-c C-s b` / `i` / `s` / `c` |
| Lista con viñetas | `markdown.bulletList` | `C-c C-s u` |
| Insertar enlace | `markdown.link` | `C-c C-a l` |
| Subir / bajar el nivel del encabezado | `markdown.headingPromote` / `Demote` | `C-c C-h p` / `d` |
| Abrir el enlace bajo el cursor | `markdown.openLink` | `C-c C-o` |
| Reajustar la tabla | `markdown.reflowTable` | `C-c C-s t` |

Sin selección, negrita y cursiva actúan sobre la palabra bajo el cursor. Las listas y las
citas continúan automáticamente al pulsar Enter. Ctrl/Cmd+clic abre un enlace.
La barra de formato se puede desactivar en **Ajustes → Markdown → Edición** (o con
`markdown.toggleFormatBar`).

También puedes insertar un **índice** (`markdown.toc`) y una **lista de tareas**
(`markdown.taskList`, `C-c C-s k`).

## Editar Markdown

### Comandos de edición

Están en la paleta y en el submenú **Markdown** del menú contextual del
editor. Los comandos de Markdown dejan el cursor donde estaba en lugar de
seleccionar lo que cambiaron, y con varios cursores los reducen a uno y
lo indican.

| Acción | Comando | Tecla de Emacs |
| --- | --- | --- |
| Activar o desactivar una lista numerada | `markdown.orderedList` | (paleta) |
| Activar o desactivar una cita | `markdown.blockquote` | (paleta) |
| Envolver las líneas en un bloque de código delimitado, o desenvolverlo | `markdown.codeFence` | (paleta) |
| Marcar o desmarcar los elementos de tarea | `markdown.toggleTaskDone` | (paleta) |
| Volver a numerar en orden una lista ordenada | `markdown.renumberList` | (paleta) |
| Insertar una referencia a nota al pie y su definición | `markdown.insertFootnote` | (paleta) |
| Insertar la fecha de hoy (AAAA-MM-DD) | `markdown.insertDate` | (paleta) |
| Insertar una línea horizontal | `markdown.insertHorizontalRule` | (paleta) |
| Elegir una imagen, copiarla a la carpeta de recursos y enlazarla | `markdown.insertImage` | (paleta) |
| Pegar HTML o celdas de hoja de cálculo como Markdown | `markdown.pasteAsMarkdown` | (paleta) |

Un comando de encabezado sobre una línea de lista o de cita pone el encabezado detrás del marcador,
y subir de nivel un H1 lo deja como H1.

### Listas, citas y escritura

- **Tab** / **Shift-Tab** aumentan y reducen la sangría de un elemento de lista junto con sus
  hijos.
- **Enter** continúa una lista o una cita; en un elemento anidado vacío sale un
  nivel, y en la última fila vacía de una tabla sale de la tabla.
- Una lista ordenada se vuelve a numerar tras Enter, tras mover una línea o tras borrar o
  cortar y pegar elementos completos.
- `*` y `_` se escriben en pareja como las comillas invertidas, y escribir `*`, `_` o `~` sobre una
  selección la envuelve.
- Con **Tipografía inteligente** activada (**Ajustes → Markdown**, desactivada de forma predeterminada), las comillas
  rectas, los guiones dobles y los tres puntos se convierten en comillas tipográficas, rayas y puntos
  suspensivos mientras escribes prosa.
- Las listas y las citas se pliegan como los demás bloques.

El propio código fuente tiene estilo: los encabezados setext, las casillas de tarea marcadas y abiertas,
el tachado, las citas, los marcadores de lista, las barras de las tablas, las URL sueltas, el front matter y
el HTML en línea tienen cada uno su propio color, y el código delimitado se resalta según su
lenguaje. Los bloques de shell se pueden marcar como `sh`, `bash`, `zsh`, `shell` o
`shellscript`.

### Imágenes y pegado

Pega una imagen desde el portapapeles, o suelta archivos de imagen sobre un búfer Markdown
guardado, y el archivo se escribe en la carpeta de recursos del documento con el enlace
`![](…)` insertado. La carpeta (`assets` de forma predeterminada, relativa al
documento) y el nombre de archivo (`pasted-image`) se definen en **Ajustes → Markdown →
Edición**, que también puede pedir el texto alternativo en cada pegado. Si no, el
texto alternativo es el nombre del archivo. Una imagen soltada desde dentro de la propia carpeta
del documento se enlaza donde está en lugar de copiarse.

Al guardar un documento, una imagen pegada o soltada durante esta sesión que el
documento ya no menciona se mueve a la papelera (*Mover a la papelera al guardar las imágenes
pegadas que no se usan*, activado de forma predeterminada).

Un pegado normal convierte en Markdown el HTML copiado que contiene una tabla, un enlace, una lista o un encabezado;
*Markdown: Pegar como Markdown* hace lo mismo con cualquier HTML y con
celdas de hoja de cálculo, incluidas celdas combinadas, tablas anidadas y listas de definiciones.
Cuando el portapapeles contiene a la vez una imagen y texto, pegar inserta el texto.
Arrastrar un enlace web sobre un documento inserta un enlace.

### Recuento de palabras y modo máquina de escribir

En los archivos Markdown y de texto sin formato, la barra de estado muestra el **recuento de palabras** y un
**tiempo de lectura** estimado (a 200 palabras por minuto), o los de la selección cuando
la hay. Desactívalo con *Mostrar el recuento de palabras en la barra de estado* en
**Ajustes → Editor → Visualización** (o con `view.toggleStatusBarWordCount`).

El **modo máquina de escribir** (`view.toggleTypewriterMode`, en la misma página de ajustes, desactivado de forma
predeterminada) mantiene la línea que se está escribiendo en el centro de la ventana.

## Tablas

Las acciones de edición de Markdown están en un único submenú **Markdown** del
menú contextual del editor, con el submenú Tabla anidado dentro.

Además del reajuste de la barra de formato, el submenú **Tabla** del menú contextual (y la
paleta) edita la tabla bajo el cursor: **insertar** una tabla
(`markdown.insertTable`), **añadir / borrar** filas y columnas
(`markdown.tableAddRow` / `tableAddColumn` / `tableDeleteRow` /
`tableDeleteColumn`), y Tab se mueve entre celdas mientras que Enter añade una fila. El
selector de tamaño de *Tabla: Insertar…* se abre en el cursor y funciona con el teclado.
Los elementos que necesitan una tabla están desactivados cuando el cursor no está en una, y un
comando de tabla que no se puede aplicar dice por qué.

![El cuadro Insertar tabla sobre un archivo Markdown, que pide un tamaño en filas x columnas, con 3x3 escrito y los botones Cancelar y Aceptar](/screenshots/docs/markdown-insert-table.png "Tabla: Insertar… pide el tamaño y construye la tabla en el cursor.")

| Acción | Comando | Tecla de Emacs |
| --- | --- | --- |
| Insertar una fila encima | `markdown.tableAddRowAbove` | (paleta) |
| Insertar una columna a la izquierda | `markdown.tableAddColumnLeft` | (paleta) |
| Mover la fila arriba / abajo | `markdown.tableMoveRowUp` / `tableMoveRowDown` | (paleta) |
| Mover la columna a la izquierda / derecha | `markdown.tableMoveColumnLeft` / `tableMoveColumnRight` | (paleta) |
| Ordenar las filas por la columna del cursor | `markdown.tableSortAscending` / `tableSortDescending` | (paleta) |
| Alinear la columna | `markdown.tableAlignLeft` / `tableAlignCenter` / `tableAlignRight` | (paleta) |
| Borrar la tabla entera | `markdown.tableDelete` | (paleta) |

La ordenación compara los números por su valor. Las teclas de tabla no tocan los bloques de código, funcionan en
tablas dentro de una cita y alinean columnas de texto CJK.

Las tablas interoperan con CSV y con hojas de cálculo:

- Convierte **a CSV y desde CSV** (`markdown.tableToCsv` / `markdown.tableFromCsv`,
  con el delimitador detectado automáticamente y entrecomillado RFC-4180).
- Exporta la tabla a un archivo **CSV**, **Excel (`.xlsx`)** u **ODF (`.ods`)**
  (`markdown.tableExportCsv` / `tableExportExcel` / `tableExportOds`).

Consulta [CSV & TSV](/docs/csv) para editar archivos de datos directamente.

## Formato

*Markdown: Formatear documento* (`markdown.formatDocument`) da al documento una
forma coherente sin cambiar lo que dice: marcadores y numeración de listas,
estilo de énfasis y de negrita, encabezados ATX, estilo de las líneas horizontales, líneas en blanco alrededor de los bloques,
tablas alineadas y ningún espacio final. El código, el front matter y el HTML se dejan
exactamente como están escritos, y formatear un documento ya formateado no cambia nada.
*Markdown: Formatear selección* (`markdown.formatSelection`) hace lo mismo con las
líneas seleccionadas, o con la línea del cursor.

*Markdown: Añadir/actualizar números de encabezado* (`markdown.numberHeadings`) escribe
números de sección (1., 1.1., …) en los encabezados o los vuelve a numerar; un único encabezado
superior es el título y se queda sin número. *Markdown: Quitar números de encabezado*
(`markdown.removeHeadingNumbers`) los vuelve a quitar.

*Markdown: Insertar/actualizar tabla de contenido* (`markdown.toc`) inserta un índice
en el cursor, o regenera el bloque `<!-- toc -->` existente. Sus
enlaces se pueden seguir como cualquier otro. **Ajustes → Markdown → Edición** elige los
niveles de encabezado que enumera, si omite el título del documento, si está
numerado y si se actualiza en cada guardado.

## Autocompletado y navegación

El autocompletado en Markdown ofrece, además de palabras del diccionario:

- **Rutas relativas** después de `](`.
- **Anclas de encabezado** después de `#`, para este documento o para otro archivo
  (`guide.md#`).
- **Etiquetas de referencia** después de `[text][`.
- **Notas wiki** después de `[[`, y sus encabezados después de `[[note#`.
- **Emoji** después de `:`.
- **Lenguajes** después de una valla de código de apertura, y **palabras clave de Mermaid** dentro de una
  valla Mermaid.

Los enlaces de la ventana emergente de documentación del autocompletado se pueden seguir.

La ruta de navegación del archivo muestra la ruta de encabezados en el cursor, y *Proyecto: Ir a un
encabezado Markdown…* (`project.gotoMarkdownHeading`) busca en los encabezados de todos los
archivos Markdown del proyecto y salta al que elijas.

## Enlaces, enlaces wiki y enlaces entrantes

### Seguir enlaces

*Markdown: Abrir enlace* (`markdown.openLink`, `C-c C-o`), Ctrl/Cmd+clic en el
código fuente y un clic en la vista previa siguen:

- Enlaces web y de correo, en el navegador o en el cliente de correo.
- Enlaces relativos a archivos, dentro de Editora.
- Enlaces `#heading` dentro del documento, enlaces `other.md#heading` a otro
  archivo y enlaces de referencia (`[text][label]`).
- Enlaces wiki (más abajo).

El salto queda registrado, así que *Ir: Atrás* vuelve al enlace. Los destinos de enlace con
paréntesis o escritos en la forma `<…>` se leen correctamente.

| Acción | Comando | Tecla de Emacs |
| --- | --- | --- |
| Editar el texto y la dirección del enlace, o convertir la selección en un enlace | `markdown.editLink` | (paleta) |
| Sustituir el enlace por su texto | `markdown.removeLink` | (paleta) |
| Convertir un enlace en línea en un enlace de referencia | `markdown.linkToReference` | (paleta) |
| Convertir un enlace de referencia en un enlace en línea | `markdown.linkToInline` | (paleta) |
| Convertir un enlace wiki en un enlace Markdown, y al revés | `markdown.convertWikiLink` | (paleta) |

### Enlaces wiki

`[[note]]`, `[[note|label]]`, `[[note#heading]]` y `![[image.png]]` son enlaces,
en la vista previa y en todas las exportaciones. Un nombre encuentra:

1. Si lleva una carpeta (`[[guides/setup]]`), esa ruta, relativa a la
   carpeta del documento o, si no, a la raíz del proyecto.
2. Si no, el archivo con ese nombre junto al documento o, si no, el único archivo con
   ese nombre en el proyecto. Dos candidatos hacen el enlace ambiguo, y no lleva
   a ninguna parte.

Los nombres no distinguen mayúsculas, y la extensión de un archivo Markdown es opcional. Los enlaces wiki se pueden
seguir desde el código fuente y desde la vista previa, se autocompletan después de `[[`, se reescriben
cuando se renombra una nota y los comprueba el lint (`LINK003`). Desactívalos con
**Enlaces wiki** en **Ajustes → Markdown** (o con *Ver: Alternar enlaces wiki de Markdown*).

### Enlaces entrantes

La ventana de herramientas **Enlaces entrantes** (`markdown.showBacklinks`, o *Ventana de herramientas:
Enlaces entrantes*) enumera todos los enlaces de los archivos Markdown del proyecto que apuntan al
archivo activo, agrupados por archivo.

![ideas.md abierto con la ventana de herramientas Enlaces entrantes debajo: 6 enlaces a este archivo, agrupados bajo archive/old-plan.md e index.md, cada uno con su número de línea y el texto del enlace](/screenshots/docs/markdown-backlinks.png "La ventana Enlaces entrantes enumera todas las notas que enlazan a la abierta.")

### Cuando se renombra o mueve un archivo

Renombrar o mover un archivo del proyecto ofrece actualizar los enlaces Markdown que
apuntan a él, y los enlaces relativos propios de un documento movido. Se reescriben los enlaces en línea y de
referencia, las rutas `src` / `href` de HTML y los enlaces wiki. *Actualizar enlaces
al renombrar o mover un archivo*, en **Ajustes → Markdown**, elige **Preguntar cada vez**
(lo predeterminado), **Siempre** o **Nunca**.

Editora mantiene un índice de los enlaces del proyecto mientras está abierto, así que la actualización
no vuelve a leer todos los archivos. Un archivo que no está abierto recibe una entrada del Historial local
(*Antes de actualizar enlaces*) antes de cambiarse, y un archivo abierto en otra ventana se cambia a través de esa
ventana, como un solo paso de deshacer.

## Linting, matemáticas y ayudas de edición

- **Linting**: una buena parte de las reglas de markdownlint, más tres reglas
  propias de Editora, se muestran como subrayados ondulados en el texto con mensajes al pasar el puntero, **marcas en la barra de desplazamiento y en el
  minimapa**, un recuento de problemas en la barra de estado y una ventana de herramientas **Markdown Lint**.
  La **corrección automática** (`markdownLint.fix`) corrige los problemas
  puramente mecánicos en una sola edición que se puede deshacer, e indica cuántos corrigió y cuántos necesitan un
  cambio manual. Desactiva reglas concretas en **Ajustes → Markdown →
  Linting** o con
  `markdownLint.toggleRule`, usa comentarios `<!-- markdownlint-disable -->` en el texto,
  o un archivo de configuración de markdownlint del proyecto. Activado de forma predeterminada; actívalo o desactívalo con *Ver: alternar
  Markdown Lint*.
- **Matemáticas LaTeX**: consulta [Matemáticas LaTeX](#latex-math) más abajo.
- **Pegar y arrastrar imágenes**: consulta [Imágenes y pegado](#images-and-pasting).
- **Pegado inteligente de enlaces**: pega una URL sobre una selección para envolverla como
  `[selection](url)`.
- **Edición de tablas**: **Tab** / **Shift-Tab** se mueven entre las celdas de una tabla con barras, y
  **Enter** en la última fila añade una fila, reajustando la tabla sobre la marcha.

![lint.md con subrayados ondulados bajo sus problemas deliberados y la ventana de herramientas Markdown Lint debajo: lint.md 18 problemas, y luego filas como Ln 1:1 MD041 La primera línea del archivo debe ser un encabezado de nivel superior y Ln 6:1 MD001 Los niveles de encabezado deben aumentar de uno en uno; la barra de estado cuenta 18 problemas de lint](/screenshots/docs/markdown-lint.png "Problemas de lint como subrayados ondulados, un recuento en la barra de estado y la ventana Markdown Lint con la regla detrás de cada uno.")

### Reglas de lint

| Regla | Comprueba | Regla | Comprueba |
| --- | --- | --- | --- |
| MD001 | Los niveles de encabezado aumentan de uno en uno | MD031 | Bloques de código rodeados de líneas en blanco |
| MD003 | Estilo de encabezado | MD032 | Listas rodeadas de líneas en blanco ✎ |
| MD004 | Estilo del marcador de lista sin orden ✎ | MD033 | Sin HTML en línea (desactivada) |
| MD005 | Sangría coherente de los elementos de lista | MD034 | Sin URL ni direcciones de correo sueltas |
| MD007 | Sangría de las listas sin orden anidadas | MD035 | Estilo de la línea horizontal ✎ |
| MD009 | Espacios finales ✎ | MD036 | Sin énfasis usado como encabezado |
| MD010 | Tabulaciones ✎ | MD037 | Sin espacios dentro de los marcadores de énfasis ✎ |
| MD011 | Sin sintaxis de enlace invertida ✎ | MD038 | Sin espacios dentro del código en línea ✎ |
| MD012 | Varias líneas en blanco consecutivas ✎ | MD039 | Sin espacios dentro del texto del enlace ✎ |
| MD013 | Longitud de línea (desactivada) | MD040 | El bloque de código debe especificar un lenguaje |
| MD018 | Sin espacio tras el marcador de encabezado ✎ | MD041 | La primera línea debe ser un encabezado de nivel superior |
| MD019 | Varios espacios tras el marcador de encabezado ✎ | MD042 | Sin enlaces vacíos |
| MD022 | Encabezados rodeados de líneas en blanco | MD045 | Las imágenes tienen texto alternativo |
| MD023 | Los encabezados empiezan al inicio de la línea ✎ | MD046 | Estilo de bloque de código |
| MD024 | Sin encabezados duplicados (entre hermanos) | MD047 | El archivo debe terminar con una sola línea nueva ✎ |
| MD025 | Un único encabezado de nivel superior | MD048 | Estilo de las vallas de código |
| MD026 | Sin puntuación final en el encabezado ✎ | MD049 | Estilo de énfasis ✎ |
| MD029 | Numeración de listas ordenadas | MD050 | Estilo de negrita ✎ |
| MD030 | Espacios tras los marcadores de lista | MD051 | Los fragmentos de enlace coinciden con un encabezado |
| LINK001 | El archivo de un enlace o una imagen relativos existe | MD052 | Los enlaces de referencia tienen definición |
| LINK002 | El encabezado de un enlace existe en el otro archivo | MD053 | Las definiciones de referencia se usan ✎ |
| LINK003 | Un enlace wiki lleva a una nota | MD055 | Estilo de las barras de tabla |
| | | MD056 | Número de columnas de la tabla |
| | | MD058 | Tablas rodeadas de líneas en blanco ✎ |

✎ marca las reglas que la corrección automática puede corregir. MD013 y MD033 están desactivadas hasta que las
activas. Las reglas `LINK` son propias de Editora. Un `title:` en el front matter cuenta como el
encabezado de nivel superior del documento, como en markdownlint. El lint, y cada corrección, dejan
el código (delimitado, sangrado o anidado en listas y citas), los bloques y comentarios HTML
y el front matter YAML o TOML exactamente como están escritos.

Cada regla tiene una **gravedad** (Advertencia de forma predeterminada, o Error o Sugerencia), que se define junto a
ella en **Ajustes → Markdown → Linting** o con **Markdown Lint: Fijar la gravedad de una
regla…** (`markdownLint.setRuleSeverity`). **Corregir problemas de lint al guardar** aplica las
correcciones seguras cada vez que se guarda un archivo Markdown.

### Actuar sobre un problema

| Acción | Comando | Tecla de Emacs |
| --- | --- | --- |
| Ir al problema siguiente / anterior | `markdownLint.next` / `markdownLint.previous` | (paleta) |
| Corregir el problema en el cursor | `markdownLint.fixAtCaret` | (paleta) |
| Corregir los problemas de las líneas seleccionadas | `markdownLint.fixSelection` | (paleta) |
| Desactivar la regla en esta línea (un comentario `disable-next-line`) | `markdownLint.disableLine` | (paleta) |
| Desactivar la regla en este archivo (un comentario `disable-file`) | `markdownLint.disableFile` | (paleta) |
| Desactivar la regla en la configuración de markdownlint del proyecto | `markdownLint.disableProject` | (paleta) |
| Desactivar la regla en los Ajustes | `markdownLint.disableRule` | (paleta) |
| Abrir la documentación de markdownlint de la regla | `markdownLint.ruleHelp` | (paleta) |
| Analizar todos los archivos Markdown del proyecto | `markdownLint.lintProject` | (paleta) |
| Volver a analizar el archivo activo | `markdownLint.refresh` | (paleta) |

Las mismas acciones están en el menú contextual del editor sobre un problema y en la
ventana de herramientas **Markdown Lint** (`tool.markdownLint`), que sigue a la pestaña activa,
muestra el nombre del archivo, tiene un botón **Corregir problemas** y ofrece **Copiar** en el
menú de cada fila. **Markdown Lint: los más graves primero** (`markdownLint.toggleBySeverity`) enumera los errores
antes que las advertencias y las sugerencias. Los comandos `Markdown Lint: … Selected Issue`
(Corregir, Copiar, Desactivar en su línea, archivo o proyecto, Abrir la documentación de la regla) actúan
sobre la fila seleccionada allí. *Analizar el proyecto* enumera sus resultados agrupados por archivo. *Desactivar en este
proyecto* ofrece crear una configuración cuando el proyecto no tiene ninguna, y edita configuraciones JSON,
YAML y `.markdownlint-cli2` por igual. Con el minimapa visible, la
marca de la barra de desplazamiento se aparta, ya que el minimapa lleva las mismas marcas.

### Configuración del proyecto

El `.markdownlint.jsonc`, `.markdownlint.json`, `.markdownlint.yaml`,
`.markdownlint.yml`, `.markdownlint-cli2.jsonc` o `.markdownlint-cli2.yaml` más cercano,
buscado hasta la raíz del proyecto o de Git, se lee como lo lee markdownlint:
comentarios, YAML, alias y etiquetas de reglas, `extends` y las opciones de las reglas
que implementa Editora. Una regla que el proyecto activa prevalece sobre el «desactivado» global,
y la tarjeta Linting de los Ajustes indica cuándo una configuración del proyecto cambia la lista
de reglas. Los archivos abiertos se vuelven a analizar cuando cambia un archivo de configuración; fuera de un proyecto, el
cambio se detecta cuando la ventana recupera el foco.

Se respetan los comentarios en línea `markdownlint-disable`, `enable`, `disable-line`,
`disable-next-line`, `disable-file`, `enable-file`, `capture`, `restore` y
`configure-file`, que nombran una regla por su código o su alias.

### Matemáticas LaTeX

Las matemáticas en línea `$…$` y en bloque `$$…$$` se representan en la vista previa (y en todas las exportaciones)
mediante JLaTeXMath, con las reglas de delimitadores de GitHub, de modo que las cantidades en dólares de la prosa y
las variables de shell como `$HOME/bin:$PATH` no se tocan. Las vallas ```` ```math ````
y los delimitadores `\(…\)` / `\[…\]` también funcionan, un bloque puede abarcar
varias líneas, y las matemáticas dentro del código nunca se toman por una fórmula. Las fórmulas se
dibujan para el tema claro u oscuro propio de la vista previa. **Activado de forma predeterminada**; actívalo o desactívalo en
**Ajustes → Markdown → Vista previa y PDF** (*Renderizar matemáticas LaTeX*) o con *Ver:
alternar renderizado de matemáticas* (`view.toggleMath`).

## Diagramas Mermaid

Mermaid se representa en línea. Un bloque delimitado ` ```mermaid ` en Markdown se convierte en un
diagrama en la vista previa, y los archivos `.mmd` independientes tienen la misma vista previa de 3 modos.
Dentro de una valla Mermaid, el autocompletado ofrece palabras clave de Mermaid, y los diagramas se
dibujan para el tema claro u oscuro propio de la vista previa.

![Un archivo de diagrama de flujo Mermaid en modo Dividido: el código fuente a la izquierda y el diagrama de flujo representado a la derecha, con un nodo de decisión que se bifurca en sí y no](/screenshots/features/mermaid.png "Un diagrama de flujo Mermaid representado en la vista previa.")

Mermaid está **activado de forma predeterminada** y se activa solo al detectarse, así que permanece inactivo hasta que
se encuentra el comando `mmdc` (mermaid-cli). Instálalo con
`npm i -g @mermaid-js/mermaid-cli` (necesita Node.js) o con el botón
**Instalar…** de la aplicación en **Ajustes → Mermaid** (`install.mermaidSupport`). La
misma página contiene el interruptor y las dos rutas de herramientas: una ruta de `mmdc` en blanco resuelve
`mmdc` en tu `PATH`, y una ruta de `maid` en blanco (el linter opcional) lo ejecuta
como `npx -y @probelabs/maid`. Instala maid con `npm i -g @probelabs/maid`.
Con ese valor predeterminado, Editora encuentra maid por sus archivos y nunca ejecuta `npx` para preguntar,
ya que `npx` descargaría un paquete que falte. Busca una instalación global
(junto al Node.js definido en los Ajustes, el `node` de tu `PATH` o tu prefijo de
npm), un `maid` en tu `PATH` que sea ese paquete, y la propia caché de `npx`.
Una ruta de `maid` propia se ejecuta para comprobarla. Bajo cada ruta, una línea **Detectado**
indica si la herramienta está, por ejemplo
*mmdc: encontrado (/usr/local/bin/mmdc)* o
*maid: encontrado (0.0.29 · /usr/local/lib/node_modules/@probelabs/maid)*. Sin
maid, los archivos Mermaid no se analizan; los diagramas se siguen representando. Editora conserva esa
respuesta hasta que cambia una ruta, así que después de instalar una herramienta en un terminal pulsa
**Comprobar de nuevo**.

`mmdc` controla un Chrome sin interfaz. Si la representación falla con *"Could not find
Chrome"*, instálalo una vez con
`npx puppeteer browsers install chrome-headless-shell`; el instalador de la aplicación
lo hace por ti.

La representación usa `mmdc` y se guarda en caché por diagrama; los archivos `.mmd` tienen linting en vivo
que subraya los errores con mensajes precisos de línea y columna. Exporta un diagrama
a SVG, PNG o PDF con `mermaid.export`.

## Vista previa en vivo de HTML

La vista previa en vivo de los archivos HTML, que abre una página en tu navegador y la vuelve a cargar
mientras editas, se describe en la página [Vista previa en vivo de HTML](/docs/html-live-preview).

## Exportación e impresión

Exporta código a un PDF con resaltado de sintaxis, o la vista previa de Markdown / Mermaid a un
PDF con formato completo, con encabezados, listas, tablas, bloques de código e imágenes como
texto vectorial nativo. En la paleta son *Archivo: Exportar a PDF…* para el
texto fuente y *Archivo: Exportar vista previa a PDF…* para el documento con formato, con
*Archivo: Imprimir…* y *Archivo: Imprimir vista previa…* a su lado. También puedes
exportar la vista previa de un archivo Markdown a un **archivo `.html` independiente** con *Archivo:
Exportar vista previa a HTML…*, que abre el resultado en una pestaña nueva, o a **MS Word
(`.docx`)** y **OpenDocument Text (`.odt`)** con *Archivo: Exportar vista previa a
Word (.docx)…* y *Archivo: Exportar vista previa a OpenDocument (.odt)…*. Todos ellos
están en el menú **Archivo ▸ Exportar**. Los encabezados, los estilos, las listas, las tablas, el código, las matemáticas,
los diagramas Mermaid y las imágenes se conservan. O imprime cualquiera de los dos, con una
vista previa página a página antes (lo que ves en la vista previa es lo que se imprime). Los PDF y las impresiones
usan siempre el tema claro, y toda la salida se genera fuera del hilo de la interfaz.

El título del documento, en la página HTML y en los archivos Word y OpenDocument, es
el `title:` del front matter o, si no, el primer encabezado o, si no, el nombre del archivo. Las alertas
tienen color y título, y las listas de definiciones aparecen sangradas en PDF, Word y
OpenDocument por igual, y un enlace wiki se escribe como enlace.

**La página HTML exportada** es autónoma: lleva su hoja de estilos, incrusta
las imágenes locales del documento (*Incrustar imágenes locales en el HTML exportado*; las imágenes de
la web se quedan como enlaces), resalta los bloques de código (*Resaltar el código en el HTML exportado*),
dibuja las matemáticas como imágenes y los diagramas Mermaid cuando la CLI de Mermaid está disponible, y
da a cada encabezado un ancla. Sigue la preferencia clara u oscura del lector,
resaltado de código incluido, y prohíbe los scripts. Ambos ajustes están en
**Ajustes → Markdown → Exportación HTML** y están activados de forma predeterminada.

Los **documentos de Word** tienen estilos de encabezado reales, listas numeradas y con viñetas, alineación
de tablas, imágenes en línea, enlaces `#heading` que funcionan y un título de documento.
Los archivos **OpenDocument** también tienen alineación de tablas. En ambos, un salto de línea suave se
escribe como un espacio, así que los párrafos se reajustan.

Un PDF o una impresión de Markdown contiene:

- **Tablas** con negrita, código y enlaces dentro de las celdas, su alineación de
  columnas, columnas ajustadas a su contenido y la fila de cabecera repetida en
  cada página.
- **Listas de tareas** con sus casillas, y `~~strikethrough~~` tachado.
- **Resaltado**, **superíndice** y **subíndice**, y **emoji**, dibujados con una
  fuente de emoji monocroma incluida (Noto Emoji).
- **Código delimitado** en una fuente monoespaciada, coloreado según su lenguaje, con
  todas las líneas impresas por largo que sea el bloque.
- **Imágenes**, incluidas las insignias dentro de una línea de texto, además de matemáticas y diagramas
  Mermaid al tamaño del texto que los rodea en lugar de ampliados a toda la página.
  Una imagen que no se puede cargar imprime su texto alternativo.
- En el PDF, **enlaces que se pueden pulsar** (web, de correo y enlaces `#heading` dentro del
  documento), **marcadores** construidos a partir de los encabezados, y un título, un creador y una
  fecha. En papel, un enlace muestra su dirección.

Comandos: `editor.exportPdf`, `preview.exportPdf`, `preview.exportHtml`,
`preview.exportDocx`, `preview.exportOdt`, `editor.print`, `preview.print`. Los números
de línea, el resaltado de sintaxis, el pie de página y el tamaño de página,
la orientación y los márgenes del PDF están en **Ajustes → Editor → Exportación e impresión**. La
vista previa de impresión, el diálogo Guardar y a qué se aplica cada ajuste se describen en
[Impresión y exportación a PDF](/docs/print-pdf).

### Documentos largos

El Markdown impreso llena cada página. Una lista, cita, bloque de código, tabla o
párrafo largo empieza en la página actual y continúa en la siguiente en lugar de
saltar a una página nueva, y un encabezado se queda con el texto que le sigue.
El código en línea largo se ajusta en lugar de salirse de la página. Una tabla se divide entre
filas y repite su cabecera.

El texto sigue siendo vectorial en lugar de cortarse como imagen, así que se ve nítido en
papel. Los tramos largos se cortan en los espacios y ninguna palabra se parte.

Por eso, un documento que es casi todo una lista muy larga se imprime en tantas páginas
como necesite su texto, a tamaño completo. No se reduce nada para que quepa, salvo un único bloque,
como una imagen demasiado grande, que no se pueda dividir.

## Ajustes

**Ajustes → Markdown** tiene cuatro tarjetas. Cada ajuste es también un comando de la paleta.

| Ajuste | Predeterminado | Comando |
| --- | --- | --- |
| **Edición** | | |
| Mostrar la barra de formato al seleccionar texto | Activado | `markdown.toggleFormatBar` |
| Carpeta para imágenes pegadas | assets | `markdown.setAssetsFolder` |
| Nombre de archivo para imágenes pegadas | pasted-image | `markdown.setImageName` |
| Pedir el texto alternativo al pegar una imagen | Desactivado | `view.toggleMarkdownImageAltPrompt` |
| Mover a la papelera al guardar las imágenes pegadas que no se usan | Activado | `view.toggleMarkdownTrashUnusedImages` |
| Niveles del índice | 1–6 | *Markdown: Establecer el nivel superior del índice…* / *…el nivel más profundo del índice…* |
| Omitir el título del documento en el índice | Desactivado | `view.toggleMarkdownTocSkipTitle` |
| Numerar el índice | Desactivado | `view.toggleMarkdownTocOrdered` |
| Actualizar el índice al guardar | Desactivado | `view.toggleMarkdownTocOnSave` |
| Tipografía inteligente | Desactivado | `view.toggleMarkdownSmartTypography` |
| Enlaces wiki | Activado | `view.toggleMarkdownWikiLinks` |
| Actualizar enlaces al renombrar o mover un archivo | Preguntar cada vez | `markdown.setUpdateLinksOnRename` |
| **Vista previa y PDF** | | |
| Abrir archivos Markdown en | Editor | `markdown.setDefaultViewMode` |
| Tamaño de fuente de la vista previa (píxeles; 0 es el tamaño integrado) | 0 | `markdown.setPreviewFontSize` |
| Ancho del texto de la vista previa (píxeles; 0 es el ancho integrado) | 0 | `markdown.setPreviewWidth` |
| Desplazar el editor y la vista previa a la vez | Activado | `view.toggleMarkdownScrollSync` |
| Ocultar el front matter en la vista previa | Desactivado | `view.toggleMarkdownFrontMatter` |
| Tema de la vista previa (Sigue el tema de la aplicación / Claro / Oscuro) | Sigue el tema de la aplicación | `view.toggleMarkdownPreviewTheme` |
| Cargar imágenes remotas en la vista previa | Preguntar para cada documento | `markdown.setRemoteImagePolicy` |
| Renderizar matemáticas LaTeX ($…$, $$…$$) | Activado | `view.toggleMath` |
| **Exportación HTML** | | |
| Incrustar imágenes locales en el HTML exportado | Activado | `view.toggleHtmlExportEmbedImages` |
| Resaltar el código en el HTML exportado | Activado | `view.toggleHtmlExportHighlightCode` |
| **Linting** | | |
| Analizar archivos Markdown | Activado | `view.toggleMarkdownLint` |
| Corregir problemas de lint al guardar | Desactivado | `view.toggleMarkdownLintFixOnSave` |
| Cada regla: activada o desactivada, y su gravedad | Consulta [Reglas de lint](#lint-rules) | `markdownLint.toggleRule` |

El nombre de archivo de las imágenes pegadas se escribe sin extensión y puede usar `{name}`
(el nombre del documento), `{date}` y `{time}`; se añade un número cuando el nombre ya está
ocupado. **Ajustes → Editor → Visualización** contiene *Mostrar el recuento de palabras en la barra
de estado* (activado) y *Modo máquina de escribir* (desactivado), que también se aplican a Markdown.

---
title: Impresión y exportación a PDF
description: "Imprime o exporta cualquier archivo, una selección, una vista previa renderizada, una tabla CSV, una imagen o el Mapa del proyecto, con vista previa de impresión y ajustes de página."
source: 9285a07a9035
---

Editora imprime y exporta a PDF de dos formas: el **texto** de un archivo, tal como
lo ves en el editor, y la **vista previa renderizada** de un archivo que la tenga
(Markdown, un diagrama, un árbol de datos, una tabla CSV). Las páginas impresas y los PDF exportados
siempre son claros, sea cual sea el tema que use el editor.

![La vista previa de impresión de un archivo Java: la primera página con números de línea y líneas ajustadas, la navegación de páginas con Página 1 de 5, y los botones Imprimir y Cerrar](/screenshots/features/export-pdf-print.png "La vista previa de impresión, clara sea cual sea el tema del editor.")

## Comandos

| Acción | Comando | Tecla de Emacs | Otros mapas de teclado |
| --- | --- | --- | --- |
| Imprimir el texto del archivo actual | `editor.print` | (paleta) | CUA: Ctrl+P |
| Exportar el texto del archivo actual a PDF | `editor.exportPdf` | (paleta) | — |
| Imprimir las líneas seleccionadas | `editor.printSelection` | (paleta) | — |
| Exportar las líneas seleccionadas a PDF | `editor.exportSelectionPdf` | (paleta) | — |
| Imprimir la vista previa renderizada | `preview.print` | (paleta) | — |
| Exportar la vista previa renderizada a PDF | `preview.exportPdf` | (paleta) | — |
| Cancelar una exportación a PDF en curso | `file.cancelPdfExport` | (paleta) | — |
| Abrir el último archivo exportado | `file.openLastExport` | (paleta) | — |

La columna **Tecla de Emacs** es el mapa de teclado Emacs predeterminado; **Otros mapas de teclado** indica
los atajos que asignan los mapas de teclado CUA, Sublime Text, VS Code e IntelliJ IDEA (— donde
ninguno lo hace). En macOS suelen usar ⌘ en lugar de Ctrl; la
[referencia de atajos](/keybindings) recoge todos los mapas de teclado.

**Imprimir…** para el archivo actual está en el menú **Archivo**, y **Exportar a PDF…**
en **Archivo ▸ Exportar**, junto con los formatos de exportación de la vista previa (el modo de interfaz simple mantiene
ambos directamente en su menú Archivo). Los dos están también en el menú contextual de una pestaña y en el
menú contextual del editor. El menú contextual del editor tiene además **Imprimir selección…**
y **Exportar selección a PDF…**.

En la paleta, los comandos de la vista previa son *Archivo: Imprimir vista previa…* y
*Archivo: Exportar vista previa a PDF…*. No están disponibles cuando el archivo
activo no tiene una vista previa que se pueda exportar, cuando un archivo JSON, YAML, TOML o XML
no se puede analizar, ni para los archivos `.http`. El propio menú contextual de una vista previa ofrece
también la exportación.

## Qué se imprime

- El **texto fuente** se imprime en monoespaciado con números de línea y resaltado de sintaxis
  (ambos opcionales). Una línea larga se ajusta en un espacio cuando lo hay; el PDF marca
  una línea ajustada con `↪`.
- **Una selección** imprime las líneas seleccionadas, numeradas como en el archivo.
- **Markdown** se imprime como un documento con formato. Consulta la
  [exportación de Markdown](/docs/markdown#export-and-print) para saber qué contiene.
- **CSV y TSV** se imprimen como una tabla que se divide entre filas y repite su
  encabezado en cada página. Consulta [CSV & TSV](/docs/csv#print-and-export).
- Las **pestañas de imagen** imprimen y exportan la imagen. Una imagen ancha pone la página del PDF en
  horizontal, y una muy ancha se reparte en mosaico entre varias páginas.
- Las **vistas previas en árbol, de línea de tiempo y de resumen** (JSON, YAML, TOML, XML, archivos pom y los
  archivos de configuración decodificados) cortan las páginas entre filas. Un archivo OpenAPI genera su
  vista de documentación cuando es lo que muestra la vista previa. Un árbol se detiene en 4.000
  filas y la barra de estado lo indica.
- Los PDF de **Mermaid, Graphviz, PlantUML y Typst** los generan esas herramientas,
  que eligen ellas mismas el tamaño de página.
- **El Mapa del proyecto** imprime y exporta el mapa completo. Consulta
  [Imprimir y exportar el mapa](/docs/project-map-review#printing-and-exporting-the-map).

Una pestaña sin texto, como el visor de PDF o el visor hexadecimal, no tiene nada que
imprimir, y un documento vacío indica "No hay nada que imprimir".

## Vista previa de impresión

Al imprimir se abre primero la **Vista previa de impresión**, y lo que muestra la vista previa es lo que
se imprime. La hoja se dibuja al tamaño del papel con sus márgenes, y la ventana
indica la impresora, el papel y la orientación en uso.

- **Configurar página…** cambia el papel, la orientación y los márgenes; la vista previa se
  vuelve a componer para la nueva página. Si el diseño cambia en el diálogo de impresión
  del sistema, no se imprime nada hasta que hayas visto la nueva vista previa y elegido
  **Imprimir…** de nuevo.
- **Zoom**: Ajustar página, Ajustar ancho o 50–400 %, con `Ctrl` + rueda del ratón y
  `Ctrl +` / `Ctrl −` / `Ctrl 0`.
- **Paginación**: `Page Up` / `Page Down`, `Left` / `Right` y `Home` / `End`, o
  escribe un número de página en el campo de página.
- Se respeta un intervalo de páginas elegido en el diálogo de impresión del sistema.
- Mientras se ejecuta el trabajo, la ventana muestra "Imprimiendo página n de N…" con un botón
  **Cancelar**.

La vista previa bloquea solo la ventana a la que pertenece, y conserva su tamaño y su zoom
durante el resto de la sesión. Los enlaces de un documento impreso muestran su dirección,
ya que en el papel no se puede hacer clic.

Si no hay ninguna impresora instalada, Imprimir ofrece **Exportar a PDF…** en su lugar.

## Exportar a PDF

El diálogo Guardar se abre junto al documento (o, para un archivo sin carpeta, en la
última carpeta de exportación). Añade la extensión `.pdf` si la omites y pregunta
antes de reemplazar un archivo existente. Lo mismo se aplica a los diálogos de exportación a HTML, Word,
OpenDocument, hoja de cálculo y CSV.

La barra de estado muestra la página que se está escribiendo. Una segunda exportación iniciada mientras otra
está en curso queda en cola, y la barra de estado indica cuántas tiene por delante. *Archivo:
Cancelar la exportación a PDF* detiene la exportación en curso y las que estén en cola detrás. *Archivo:
Abrir el último archivo exportado* abre el último archivo que exportó la ventana: un PDF o una
página HTML en una pestaña, un archivo de Word, OpenDocument u hoja de cálculo en la aplicación
con la que lo abre tu sistema.

Un PDF exportado incluye:

- **Enlaces en los que se puede hacer clic**: direcciones web y de correo, y enlaces `#heading` dentro del
  documento.
- **Marcadores** creados a partir de los títulos del documento, para el panel de esquema del lector.
- **Metadatos**: un título, un creador y una fecha.

Un PDF que está abierto en una pestaña se recarga cuando una exportación reemplaza su archivo.

## Ajustes

**Ajustes → Editor → Exportación e impresión** reúne las opciones de página. La impresión toma
el papel, la orientación y los márgenes de Configurar página, así que varias de ellas solo se aplican al
PDF.

| Ajuste | Se aplica a |
| --- | --- |
| **Incluir números de línea** | Texto fuente, impreso y exportado |
| **Resaltado de sintaxis** | Texto fuente, impreso y exportado |
| **Pie de página** (nombre del documento y "Página n de N") | Texto fuente, Markdown y tablas CSV, impresos y exportados |
| **Tamaño de página del PDF** (Carta o A4) | PDF que Editora compone por sí mismo: texto fuente, Markdown, tablas CSV, imágenes y vistas previas en árbol |
| **Orientación del PDF** (Vertical u Horizontal) | PDF de texto fuente, Markdown y tablas CSV |
| **Márgenes del PDF** (Normales, Estrechos 0.5 in, Anchos 1 in) | PDF de texto fuente, Markdown y tablas CSV |
| **Tamaño de fuente del código en PDF** (7–12 pt) | PDF de texto fuente |

- El **Tamaño de página del PDF** de una instalación nueva sigue el papel de la región:
  Carta donde es el tamaño habitual, A4 en los demás lugares.
- Los PDF de imágenes y de árboles giran cada página para ajustarla a la imagen y conservan su propio
  margen, así que la orientación y los márgenes no se les aplican, y no llevan
  pie de página.
- Los PDF de Mermaid, Graphviz, PlantUML y Typst toman su tamaño de esas herramientas e ignoran
  estos ajustes.

Las tres casillas también son comandos de la paleta (`view.togglePdfLineNumbers`,
`view.togglePdfSyntaxHighlighting`, `view.togglePageFooter`), y
`editor.setPdfPageSize` elige el tamaño de página.

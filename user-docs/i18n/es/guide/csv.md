---
title: CSV & TSV
description: "Columnas arcoíris, indicador de campo y una vista previa editable en cuadrícula CSV con ordenación, filtro y exportación, además de alinear/contraer columnas e intercambio con tablas Markdown."
source: 4d6de2faaad9
---

Los archivos `.csv` y `.tsv` se abren con herramientas de estilo hoja de cálculo además de un
resaltado de sintaxis CSV/TSV correcto.

![people.csv en la vista previa en cuadrícula CSV: una fila de encabezado, seis filas de nombres, departamentos y salarios, un campo de filtro y el número de filas y columnas](/screenshots/features/csv.png "La vista previa en cuadrícula CSV de un archivo pequeño.")

## En el editor

- **Columnas arcoíris**: cada columna tiene su propio color (el ciclo se repite cada ocho),
  así las filas se alinean de un vistazo. Activadas de forma predeterminada; actívalas o desactívalas en **Ajustes → Editor →
  CSV** o con *Ver: Alternar columnas CSV arcoíris*.
- **Indicador de campo**: la barra de estado muestra *Campo N de M* para la columna del cursor.
- **Alinear / contraer**: *CSV: Alinear columnas* (`csv.align`) rellena los campos con espacios
  para que los delimitadores queden alineados en un editor de ancho fijo; *CSV: Contraer columnas*
  (`csv.shrink`) quita ese relleno. Ambos son reversibles y respetan los campos
  entre comillas.

## La cuadrícula CSV

La **cuadrícula CSV** muestra el archivo activo como una hoja de cálculo. No es una ventana de
herramientas: es la vista previa del archivo, integrada en el editor con la misma vista de 3 modos
(Editor / Dividido / Vista previa) que Markdown. Cambia de modo con el control
flotante de la esquina superior derecha del editor, o con `view.togglePreview` y
`view.toggleSplitPreview`.

- Anchos de columna ajustados al contenido, un **cuadro de filtro**, **ordenación por columna** y
  resaltado de las filas incoherentes.
- Celdas y encabezados **editables**, que se escriben directamente en el archivo.
- Haz clic derecho para **Exportar a PDF / Imprimir / Excel (`.xlsx`) / ODF (`.ods`)**.

Las acciones de la cuadrícula también son comandos y actúan sobre la celda enfocada:

| Acción | Comando |
| --- | --- |
| Ordenar por la columna enfocada, de menor a mayor o de mayor a menor | `csv.sortAscending` / `csv.sortDescending` |
| Volver al orden de filas del archivo | `csv.clearSort` |
| Cambiar el nombre de la columna enfocada (como un doble clic en su encabezado) | `csv.renameColumn` |
| Leer o no la primera fila como títulos de columna | `csv.toggleHeaderRow` |
| Llevar el cursor del editor al texto de la celda enfocada | `csv.revealFocusedCell` |

Está activada de forma predeterminada para los archivos CSV/TSV (**Ajustes → Editor → CSV**, o *Ver:
Alternar vista de cuadrícula CSV*).

## Imprimir y exportar

| Acción | Comando | Tecla de Emacs |
| --- | --- | --- |
| Imprimir la tabla | `csv.print` | (paleta) |
| Exportar la tabla a PDF | `csv.exportPdf` | (paleta) |
| Exportar a Excel (`.xlsx`) | `csv.exportExcel` | (paleta) |
| Exportar a una hoja de cálculo ODF (`.ods`) | `csv.exportOds` | (paleta) |

Las mismas cuatro acciones están en el menú contextual de la cuadrícula, y *Archivo: Imprimir
vista previa…* / *Archivo: Exportar vista previa a PDF…* imprimen o exportan la
tabla en un archivo CSV.

Mientras la cuadrícula está visible, las cuatro **generan lo que muestra la cuadrícula**: solo las
filas que el filtro deja visibles, en el orden mostrado, con el ajuste
*La primera fila es un encabezado* de la cuadrícula. Cuando hay un filtro activo, la barra de estado indica
el número de filas, para que una exportación parcial no se confunda con el archivo completo. Desde el
modo de código fuente, con la cuadrícula oculta, generan el **archivo completo** con la fila 1 como
encabezado.

Una tabla impresa o exportada más alta que una página se divide entre filas y
repite su encabezado en cada página; una celda más alta que una página continúa en la
siguiente, y una tabla muy ancha se condensa para que quepa. Las páginas siempre son claras.
El tamaño de página, la orientación, los márgenes y el pie de página se configuran en **Ajustes → Editor →
Exportación e impresión**; consulta [Impresión y exportación a PDF](/docs/print-pdf).

## Intercambio con tablas Markdown

- *CSV: Copiar como tabla Markdown* (`csv.copyAsMarkdownTable`) copia todo el archivo
  como una tabla GFM.
- Desde una tabla Markdown, convierte a CSV y desde CSV (`markdown.tableFromCsv` /
  `markdown.tableToCsv`) o expórtala a CSV, Excel u ODF (consulta la
  [guía de Markdown](/docs/markdown#tables)).

---
title: Typst
description: "Una vista previa en vivo de 3 modos para archivos .typ, un servidor de lenguaje tinymist, edición al estilo de Markdown y exportación a PDF, PNG o SVG."
source: 0ba0bf5f600c
---

Los archivos `.typ` ([Typst](https://typst.app)) independientes tienen la misma vista de 3 modos
(Editor / Dividido / Vista previa) que Markdown, renderizada fuera del hilo principal por la CLI externa
**`typst`** como una pila de **varias páginas**, una imagen por página.

El último renderizado correcto se queda en pantalla mientras editas, sin parpadeo, y un
error de compilación mantiene las páginas visibles bajo un pequeño
aviso. El zoom cambia el tamaño de las páginas.

![Un archivo Typst en modo Dividido: el código fuente a la izquierda y la página renderizada a la derecha con un título centrado, un encabezado numerado, texto y una fórmula compuesta](/screenshots/features/typst.png "Un documento Typst en modo Dividido.")

## Edición

Los archivos Typst tienen la comodidad de edición de Markdown:

- Enter continúa una lista `-` / `+` / `N.`.
- Al seleccionar texto aparece una **barra de formato** (negrita `*`, énfasis `_`, sin formato `` ` ``,
  enlace, viñeta, título), con las acciones equivalentes en el menú contextual y en la paleta
  (`typst.bold`, `typst.emph`, `typst.raw`, `typst.link`, `typst.bulletList`,
  `typst.headingPromote` / `Demote`).
- Inserta una tabla, una imagen o un índice (`typst.insertTable`,
  `typst.insertImage`, `typst.outline`).
- Los fragmentos incluidos cubren figuras, tablas y más.

Las acciones de edición se agrupan en un único submenú **Typst** del menú contextual
del editor. Ejecutar y Depurar se quedan en el nivel superior del menú.

## Servidor de lenguaje

La inteligencia de código viene del servidor de lenguaje **tinymist**. Editora puede
instalarlo por ti: haz clic en **Instalar** en el aviso que aparece cuando abres un
archivo `.typ` sin él, usa **Instalar…** junto a él en **Ajustes → LSP**, o ejecuta
**Instalar: Servidor de lenguaje…** (`install.languageServer`); consulta
[Instalación con un clic](/docs/lsp#one-click-install). Para instalarlo tú mismo, usa
`brew install tinymist` o un binario de las
[versiones de tinymist](https://github.com/Myriad-Dreamin/tinymist/releases) en
tu `PATH`.

## Estructura y plegado

Un archivo `.typ` **se pliega y se esquematiza por secciones**. Los encabezados (`=`, `==`, …) controlan
ambas cosas, así que la ventana Estructura se lee como el propio índice del documento y
una sección se pliega como tal. El plegado en los corchetes de `#align` / `#table` sigue
funcionando a la vez, y un listado incrustado largo se pliega en su valla ` ``` `,
que suele ser lo que más quieres quitar de en medio.

Los enlaces `#let` y `#show` se suman al esquema en el orden del documento, cada uno anidado
bajo la sección en la que está escrito (uno situado antes del primer encabezado se queda en la
raíz), así que un archivo de plantilla hecho casi solo de enlaces sigue teniendo esquema.

Se dejan fuera tres formas:

- **`#set`**, que configura el documento en lugar de definir algo. Una
  serie de `#set page` / `#set text` encabezaría la mayoría de los archivos.
- **Un `#let` indentado**, dentro del cuerpo de una función, que nombra algo que no significa
  nada fuera de él.
- **La desestructuración y las formas `#show:`**, que no nombran nada a lo que puedas saltar.

El analizador tiene que distinguir un marcador de sección de cualquier otro `=` de un archivo Typst
(una asignación en `#let x = 1`, una igualdad dentro de una fórmula, una línea de caracteres
`=`) y de cualquier cosa escrita dentro de un bloque sin formato, un comentario de línea o uno
de los comentarios de bloque anidables de Typst. El plegado y el esquema comparten un mismo
analizador, así que las dos vistas no pueden discrepar sobre dónde empieza una sección.

## Exportar

Exporta el documento con `typst.export`: **PDF** (un único archivo nativo), **PNG**
o **SVG** (también `typst.exportPng` / `typst.exportSvg`). Al imprimir se paginan las
páginas.

PNG y SVG escriben un archivo por página. Un documento de **una página** se escribe con
el nombre que elegiste (`report.png`); uno más largo se convierte en archivos de página numerados
(`report-1.png`, `report-2.png`, …). Cuando alguno de esos archivos de página ya existe,
la exportación los lista y pregunta antes de sustituirlos; cancelar no sustituye
nada.

El PDF lo compone el propio Typst, así que el tamaño de página, la orientación y los márgenes
vienen del documento (`#set page(…)`) y no de los
[ajustes de Exportación e impresión](/docs/print-pdf#settings) de Editora.

## Activación

Está **activado de forma predeterminada** y se activa solo al detectarlo, así que permanece inactivo hasta que se encuentra la
CLI `typst`. Instálala con tu gestor de paquetes
(`brew install typst`, `cargo install typst-cli`) o con el botón **Instalar…** de la aplicación
(`install.typstCli`). El interruptor y la ruta de la herramienta están en **Ajustes →
Typst**, con una línea **Detectado** debajo de la ruta, por ejemplo *typst: encontrado
(/usr/local/bin/typst)* o *typst: no encontrado* junto al botón Instalar….

---
title: Vistas previas inteligentes de archivos
description: "Vistas previas representadas y en lenguaje llano de archivos de datos y de configuración, desde árboles de JSON, YAML y TOML y documentación de OpenAPI hasta archivos de systemd, ssh y crontab."
source: 67fdd1b02919
---

Muchos tipos de archivo tienen la misma vista previa de 3 modos (Editor / Dividido / Vista previa) que
Markdown, que convierte los datos y la configuración en bruto en algo legible. Cada una está **activada de forma
predeterminada**, y cada tipo de vista previa tiene su propio interruptor en la tarjeta **Vistas previas de archivos**
de **Ajustes → Editor**.

Sea cual sea el archivo, los mismos dos comandos cambian la vista: **`view.togglePreview`**
alterna entre el editor y la vista previa completa, y **`view.toggleSplitPreview`**
alterna entre el editor y un editor dividido con la vista previa al lado. Actúan sobre la vista previa que tenga
el archivo activo, así que no hay nada que recordar por tipo. Un control flotante
de 3 modos aparece también arriba a la derecha de cualquier archivo con vista previa.

## Datos estructurados y documentación de API

- `.json`, `.yaml` y `.toml` se representan como un **árbol de datos** plegable y coloreado por tipo.
- JSON Lines (`.jsonl`, `.ndjson`, `.jsonlines`) representa sus registros como un árbol
  con el número de línea como clave; una línea que no es un único valor JSON muestra en su lugar un enlace
  a ella.
- `.xml` (xsd, xsl, fxml, wsdl, rss, etc.) se representa como un **árbol DOM**
  fiel de etiquetas, atributos y texto. Un `pom.xml` tiene en su lugar [su propia
  representación](#maven-poms). Cuando un archivo XML no se puede representar, la
  vista previa muestra el mensaje del analizador con un enlace **Línea N, columna M** que
  salta al punto (una vista solo de vista previa cambia a Dividido para mostrarlo). Un DTD
  (`.dtd`, `.ent`, `.mod`) no es un documento, así que no tiene vista previa; su
  Estructura enumera en su lugar sus declaraciones (consulta
  [Sin el servidor XML](/docs/xml#without-the-xml-server)).
- Un archivo JSON o YAML reconocido como especificación **OpenAPI 3 / Swagger 2** se
  representa en su lugar como **documentación de API** navegable: endpoints con insignias de método en color,
  parámetros, respuestas y esquemas. Alterna entre el árbol y la documentación con
  `structured.toggleView`.

![petstore.yaml en la vista Dividido: el YAML a la izquierda y, a la derecha, la documentación de API titulada Pet Store 1.0.0 con su servidor y las tarjetas de los endpoints GET y POST, que enumeran parámetros y respuestas](/screenshots/docs/openapi-preview.png "Una especificación OpenAPI se previsualiza como documentación de API junto a su código fuente.")

## Poms de Maven

Un `pom.xml` se previsualiza como un **resumen** en lugar de como el árbol XML genérico, que
reparte cada dependencia en cuatro filas anidadas. Obtienes las coordenadas, el padre,
la URL y el SCM, y después los módulos, las dependencias, las dependencias gestionadas, los plugins, los plugins
gestionados, los plugins de informes, los repositorios, las propiedades y el conjunto propio de cada perfil.
El nombre del artefacto y su versión están en columnas alineadas, así que las versiones
se leen de arriba abajo en una columna, y un nombre nunca se parte dentro de una palabra en una vista
dividida estrecha. Una fila de repositorio lleva la etiqueta *repositorio de plugins* cuando lo es, y
*no es Maven Central* cuando su URL está en otra parte. La fila de un perfil indica cuándo
lo activa Maven (*se activa cuando: jdk [17,), property env.CI*) junto a su
marca *activo por defecto*.

El resumen resuelve las indirecciones que de otro modo te harían volver a subir por el archivo:

- **Se resuelve una versión `${property}`**, conservando la referencia a su lado
  (`5.10.2  ${junit.version}`), incluidas las propiedades definidas en función de otras
  propiedades y las propiedades integradas `project.*`.
- **Se rellena una versión en blanco** a partir de los propios `<dependencyManagement>`
  o `<pluginManagement>` del archivo, con la etiqueta *gestionada* (`2.0.17  managed`).
- Para un archivo local, también se lee la **cadena de padres que tiene al lado**, a través de
  `<relativePath>` (el `../pom.xml` predeterminado de Maven) o, si eso falla, el
  pom del padre en tu repositorio local, y también los **BOM** que importa
  el archivo, buscados en el repositorio local. Una versión que ellos gestionan muestra su
  número con su origen: *de reactor-parent 2.0.0*, *de junit-bom 5.11.0
  (import)*. La línea del padre nombra los archivos que leyó.

Donde los archivos no pueden responder, el resumen lo dice: una versión en blanco bajo un
`<parent>` declarado que no se encontró aparece como *heredada*, un `${…}` sin resolver
aparece como *sin resolver*, y una versión que probablemente gestiona un BOM pero que el resumen
no puede fijar aparece como *probablemente de* ese BOM. Un archivo remoto (SFTP) conserva la
lectura de un solo archivo. El resumen sigue sin ser un pom efectivo: los perfiles, los BOM
importados por un padre y las reescrituras de `<relativePath>` mediante la configuración no se
siguen.

El resumen es un lugar desde el que trabajar, no solo para leer. Una fila te lleva a su
elemento en el editor, el título de una sección pliega sus filas (**Propiedades**
empieza plegada en un pom con más de doce), y un campo **Filtrar filas…**
en la parte superior reduce cada sección a las filas que mencionan el texto. Un pom que
no se puede analizar nombra la línea y la columna del error, y el mensaje es un
enlace a él.

Cumple los requisitos cualquier archivo llamado `pom.xml` o `*.pom`, además de cualquier cosa que parezca un
pom al examinarla, así que un `pom-template.xml` o un `effective-pom.xml` obtiene la misma vista.
**`pom.toggleView`**, o **Mostrar como árbol XML** en el menú contextual de la vista previa,
cambia a la representación XML estándar y vuelve. **Ajustes → Editor → Vistas previas
de archivos** desactiva el resumen por completo.

Los poms también llevan un [submenú Maven](/docs/maven#the-maven-submenu) en su
menú contextual.

![Un pom.xml en modo Vista previa: el nombre del artefacto shelf-debug-demo y sus coordenadas, luego Dependencias con junit-jupiter 5.13.4 en el ámbito test, Complementos con sus versiones en una columna y Propiedades con sus valores, bajo un filtro de filas](/screenshots/docs/pom-preview.png "La vista previa de resumen de un pom.xml: las versiones se leen en una sola columna.")

## Archivos de configuración, descifrados en lenguaje llano

![deploy.crontab en la vista Dividido: cada programación descifrada a la derecha, como Every 15 minutes y At 02:30, Monday through Friday, con sus próximas ejecuciones, y una línea errónea señalada con el minuto 99 fuera de rango](/screenshots/docs/crontab-preview.png "Un crontab descifrado: cada programación en lenguaje llano con sus próximas ejecuciones, y una línea mal formada señalada.")

- **crontab** (`crontab`, `*.cron`, `cron.d/*`): cada programación en lenguaje llano
  (`30 2 * * 1-5` se convierte en «At 02:30, Monday through Friday»), las próximas horas de ejecución
  y las macros `@reboot` / `@daily`. Las líneas mal formadas se señalan con el error
  del campo.
- **fstab**: cada línea de montaje descifrada, la especificación del dispositivo (UUID / LABEL / ruta / CIFS
  / NFS), el punto de montaje, el sistema de archivos y las opciones.
- Unidades de **systemd** (`.service` / `.timer` / `.socket` / …): cada directiva
  explicada, con el `OnCalendar=` de un `.timer` descifrado en lenguaje llano y sus próximos
  disparos.
- **Configuración de SSH**: un resumen de conexión de una línea por cada bloque `Host` más
  explicaciones de las opciones.
- **Dockerfile**: un resumen por etapa de compilación (imagen base, puertos, directorio de trabajo, usuario,
  punto de entrada, comprobación de estado).
- Flujos de trabajo de **GitHub Actions** (detectados por el contenido): un resumen en lenguaje llano de
  los disparadores (con los crons de `schedule:` descifrados) y del runner y los pasos de cada job.

## Líneas de tiempo de Markwhen

Un archivo de [Markwhen](https://markwhen.com) (`.mw` o `.markwhen`) se previsualiza como una
**línea de tiempo**. Cada línea es un evento: una fecha o un rango, dos puntos y después el
texto, como en `2026-02 / 2026-04: Design and prototype #Work`. Un encabezado `#`
empieza un grupo, una línea `#Tag: color` en la cabecera colorea los eventos que llevan esa
etiqueta, y `title:` da nombre a la línea de tiempo. Una línea que la vista previa no puede leer se omite, así que un
archivo a medio escribir sigue mostrando el resto.

- **Alternar vista línea de tiempo / calendario** (`markwhen.toggleView`, también en el
  menú contextual de la vista previa) cambia a un **calendario** mensual. Editora
  recuerda la vista de cada archivo. Los eventos que abarcan más de diez años son
  demasiado anchos para el calendario, que entonces indica que uses la línea de tiempo.
- **Exportar línea de tiempo a JSON…** (`markwhen.exportJson`, también en el menú
  contextual) guarda la línea de tiempo analizada: su título, los colores de las etiquetas, los grupos y la
  etiqueta, las etiquetas, la línea y las fechas de cada evento.
- La [plantilla de archivo](/docs/snippets-templates#file-templates) **Markwhen Timeline**
  empieza un año con grupos, rangos y etiquetas en color.

## Cuadernos Jupyter

Un cuaderno Jupyter (`.ipynb`) se abre como su texto JSON. Su vista previa muestra el
cuaderno como lo hace Jupyter, en lugar del árbol JSON:

- Las **celdas de Markdown** se representan como Markdown, con las imágenes adjuntas a la
  celda.
- Las **celdas de código** se resaltan en el lenguaje del cuaderno bajo su
  `In [n]:`. `In [ ]:` marca una celda que nunca se ejecutó.
- Las **salidas** van después de su celda:
  - el texto impreso, y lo que fue a `stderr`;
  - cada valor en su forma de texto, que es como se muestra una tabla de pandas; el
    valor propio de la celda (su última expresión) va bajo `Out [n]:`, como en
    Jupyter;
  - las imágenes (PNG, JPEG, GIF y SVG);
  - la traza de un error, sin sus códigos de color.

No se ejecuta nada de un cuaderno. Una salida que solo es HTML muestra su texto, y
un widget interactivo se nombra en lugar de dibujarse. La vista previa es de solo lectura:
edita el JSON en el editor, o el cuaderno en Jupyter, y la vista previa
lo sigue. Sus líneas no son las del JSON, así que no se desplaza junto con el
editor, y un doble clic no salta al código fuente. Se imprime y se exporta
a PDF como un archivo Markdown.

Un cuaderno en nbformat 3 o anterior, o uno que no es JSON válido, muestra por qué
no se puede leer. Desactiva la vista previa con **Vista previa de cuadernos Jupyter (celdas y salidas)** en la
tarjeta **Vistas previas de archivos**; el cuaderno recibe entonces el árbol JSON.

## Visores

- Los archivos `.pdf` se abren en un **visor de páginas** de solo lectura (rasterizado con PDFBox). Su
  barra superior pasa páginas y hace zoom: −, +, **Ajustar** y **1:1**. La rueda del
  ratón hace zoom alrededor del puntero, Ctrl/Cmd+rueda hace zoom más rápido, y pellizcar en el panel táctil
  también hace zoom; Shift+rueda desplaza en horizontal, Alt+rueda desplaza hacia abajo, deslizar de lado
  desplaza, y arrastrar desplaza, como en el [Mapa del proyecto](/docs/project-map#panning-and-zooming).
- Las imágenes (`.png`, `.jpg`, `.gif` y `.bmp`) se abren en un **visor de imágenes**
  de solo lectura con los mismos botones −, +, **Ajustar** y **1:1**; Ctrl+rueda hace zoom.
- Los archivos `.svg` siguen siendo XML editable pero ganan una vista previa **vectorial** en vivo: se dibuja
  mediante el lienzo JavaFX de JSVG y se vuelve a dibujar al tamaño al que se muestre, así que
  se mantiene nítida con cualquier zoom en lugar de perder definición por encima del 200 %, como le ocurre a un
  mapa de bits escalado. Los archivos transparentes tienen un damero detrás, así que un icono blanco
  sobre fondo transparente se ve en lugar de parecer un panel vacío.
  Un SVG que no se puede dibujar muestra el mensaje del analizador y un enlace **Línea N, columna
  M** al error, como la vista previa de XML.
  Las insignias de Markdown y todas las vías de exportación (PDF, impresión, Word, ODF) siguen rasterizando.
- Los archivos binarios se abren como un [volcado hexadecimal](/docs/editing#hex-viewer) de solo lectura.

Con un PDF o una imagen en la pestaña activa, **Ver: Acercar texto**, **Ver: Alejar
texto** y **Ver: Restablecer zoom de texto** (`view.textZoomIn`, `view.textZoomOut`,
`view.textZoomReset`) y sus teclas le hacen zoom, como hacen sus botones −, + y 1:1.

Cualquier vista previa se puede **exportar a PDF** desde su menú contextual, y *Archivo:
Imprimir vista previa…* (`preview.print`) y *Archivo: Exportar vista previa a
PDF…* (`preview.exportPdf`) actúan sobre la vista previa que tenga el archivo activo. Las
vistas previas de árbol y de resumen cortan las páginas entre filas, un archivo OpenAPI genera su
vista de documentación cuando es la que se está mostrando, y un archivo que no se puede analizar
no tiene nada que exportar hasta que se corrija el error de sintaxis. Un árbol muy largo se detiene en
4.000 filas y lo indica. Las pestañas de imagen se imprimen y exportan con *Archivo: Imprimir…* y
*Archivo: Exportar a PDF…*. Consulta [Impresión y exportación a PDF](/docs/print-pdf).

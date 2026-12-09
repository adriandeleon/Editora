---
title: EditorConfig
description: "Editora respeta el .editorconfig de un proyecto para la sangría, los finales de línea, el juego de caracteres y los ajustes al guardar."
source: ec6f2e534037
---

Editora lee el [`.editorconfig`](https://editorconfig.org) de un proyecto para que tus
archivos sigan las convenciones del proyecto sin retoques archivo por archivo. Está **activado de forma
predeterminada**; actívalo o desactívalo en **Ajustes → Editor → Indentación** o con *Ver:
Alternar compatibilidad con EditorConfig*.

## Cómo se resuelve

Cuando abres un archivo, Editora busca el `.editorconfig` más cercano subiendo por el
árbol de directorios hasta encontrar un archivo con `root = true`. Los directorios más cercanos ganan,
así que una configuración anidada se impone a la de un directorio superior.

Un archivo en un [host remoto](/docs/remote) sigue los archivos `.editorconfig` que tiene por encima
en ese host. Cada carpeta cuesta uno o dos viajes de ida y vuelta, así que lo que se leyó ahí se
conserva durante un minuto: una configuración que otra cosa cambia en el host llega a los
archivos abiertos en menos de un minuto, y una que guardas en Editora les llega al instante.

## Claves admitidas

| Clave | Efecto |
| --- | --- |
| `indent_style`, `indent_size`, `tab_width` | La sangría de Tab y Enter, y la sangría de los [archivos nuevos a partir de plantillas](/docs/snippets-templates#file-templates) |
| `end_of_line` | LF / CRLF / CR, se conserva al guardar |
| `charset` | utf-8, utf-8-bom, latin1, utf-16le/be, se conserva al leer y al guardar |
| `max_line_length` | Establece la primera regla; `off` las oculta todas |
| `trim_trailing_whitespace` | Recorta al guardar |
| `insert_final_newline` | Garantiza un salto de línea final al guardar |

Los ajustes al guardar (recortar, salto de línea final) y la conservación de la codificación se aplican cuando
se escribe el archivo, así que lo que hay en disco coincide con la configuración.

Cuando una regla `charset` hace que un guardado escriba el archivo en otra codificación, o
añade o quita su marca de orden de bytes, el mensaje de guardado de la barra de estado lo
dice: nombra la codificación anterior, la nueva y la regla `charset` que causó
el cambio. También avisa cuando `insert_final_newline = false` dejó fuera saltos de línea
finales.

Una codificación que eliges tú con *Búfer: Reabrir con codificación…* o *Búfer:
Guardar con codificación…* tiene prioridad sobre `charset`: Editora lee y escribe ese archivo en
la codificación que elegiste, y la recuerda para el archivo. Consulta
[Codificaciones de archivo](/docs/workspace#file-encodings).

### Reglas y max_line_length

Un `max_line_length` reemplaza solo la **primera**
[regla](/docs/editing#whitespace-and-the-column-ruler), así que las demás se quedan donde
las pusiste (si no hay reglas establecidas, añade una), y `max_line_length = off`
las oculta todas para los archivos que abarca la regla.

![Un archivo notes.txt en una carpeta cuyo .editorconfig establece max_line_length = 40 y end_of_line = crlf para los archivos de texto: la regla está en la columna 40 y la barra de estado dice EditorConfig y CRLF](/screenshots/docs/editorconfig.png "Un max_line_length de 40 mueve la primera regla a la columna 40; la barra de estado muestra que el archivo sigue un .editorconfig y sus finales CRLF.")

## Archivos con finales de línea mezclados

Un archivo que usa más de un tipo de final de línea (un archivo CRLF con unas pocas líneas
solo con LF, por ejemplo) aparece en la barra de estado como **Mezclados**, con su final
dominante entre paréntesis: «Mezclados (LF)». Esto se aplica con o sin un
`.editorconfig`.

- **Guardarlo sin editarlo vuelve a escribir el archivo byte a byte.** No se
  normaliza nada.
- **Guardar una edición** escribe el final dominante en todas las líneas. La barra de estado
  lo indica, y los bytes que tenía antes el archivo se copian primero a
  `line-ending-originals/` en la [carpeta de configuración](/docs/configuration), que
  conserva los últimos 30.
- Si el archivo también contiene **datos binarios**, reescribir sus saltos de línea
  cambiaría esos datos, así que el guardado pregunta antes (**Reescribir y guardar**).

## Scripts de shell

Bash no puede ejecutar un script con finales de línea de Windows (CRLF), y una marca de orden de bytes
(BOM) UTF-8 al principio de un script oculta su línea `#!` y pasa a formar
parte del primer comando. Por eso los scripts de shell tienen dos reglas especiales:

- **Un script de shell se queda con LF y sin BOM.** En un búfer de shell, una regla
  `end_of_line = crlf` (o `cr`) y una regla `charset = utf-8-bom` no se
  aplican, ni al abrir ni al guardar. Todas las demás reglas se siguen aplicando. Los archivos de shell nuevos
  creados con [plantillas y Archivo: Nuevo archivo de tipo…](/docs/snippets-templates) se
  escriben también con LF.
- **Un aviso ofrece corregir un script que los tiene.** Cuando un script de shell se abre
  con finales de línea CRLF o con un BOM, una barra encima del editor lo indica, con
  **Convertir a LF** (o **Quitar BOM**) y **Dejar así**. La acción convierte
  el búfer a LF sin BOM, y el siguiente guardado lo escribe. El aviso se
  decide de nuevo cada vez que se carga el archivo, así que desaparece una vez que el archivo está
  corregido.

Los demás archivos con finales de línea CRLF no se ven afectados. Para convertir cualquier archivo a
mano, usa **Búfer: Convertir fin de línea (LF/CRLF)…**
(`buffer.convertLineEndings`).

## Sin un .editorconfig

La unidad de sangría se deduce normalmente para cada archivo. Puedes forzarla con una preferencia global
de **Estilo de sangría** (Detectar del archivo / Espacios / Tabulaciones) en **Ajustes → Editor →
Indentación**, o
con el comando *Editor: establecer estilo de sangría…*. Si hay un `.editorconfig`, su
`indent_style` tiene prioridad sobre la preferencia global.

El comando *EditorConfig: abrir archivo activo* (`editorConfig.openActive`, también el
segmento EditorConfig de la barra de estado) abre el `.editorconfig` que rige el archivo
actual.

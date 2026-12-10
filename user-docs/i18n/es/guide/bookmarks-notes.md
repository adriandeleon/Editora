---
title: Marcadores y notas
description: "Marcadores y notas personales asociados al código o a carpetas del proyecto, con navegación entre archivos."
source: 02f6fa88ab9d
---

Dos formas de anotar el código. Ambas tienen alcance por proyecto y se guardan fuera de tus
archivos.

## Marcadores

Pon o quita un marcador en una línea con `C-c m`, o desde el menú contextual del editor
(**Añadir marcador** / **Quitar marcador**, que actúa sobre la línea en la que hiciste clic). Muestra una marca
en el margen y puede llevar una nota corta. La marca en sí solo se muestra. Hacer clic en
el margen no pone ni quita un marcador, porque la franja de puntos de interrupción y el ▶ de Ejecutar
son objetivos estrechos dentro de ese mismo margen y un clic un poco desviado añadiría un
marcador perdido en lugar de dar en lo que apuntabas.

![La ventana de herramientas Marcadores junto a Shelf.java: los marcadores agrupados bajo el proyecto actual y luego por archivo, cada uno con el texto y el número de su línea; el margen del editor marca la línea con el marcador](/screenshots/docs/bookmarks.png "La ventana de herramientas Marcadores agrupa los marcadores por proyecto y archivo.")

Los menús del árbol Proyecto y del Mapa pueden añadir un marcador en la primera línea de un archivo sin
abrirlo antes, o asociar un marcador directamente a una carpeta. Ambas vistas muestran
un indicador de marcador compacto tras el nombre del archivo o de la carpeta.

| Acción | Comando | Tecla de Emacs |
| --- | --- | --- |
| Poner o quitar un marcador | `bookmarks.toggle` | `C-c m` |
| Siguiente / anterior en el archivo | `bookmarks.next` / `previous` | `C-c ]` / `C-c [` |
| Saltar (entre archivos) | `bookmarks.jump` | `M-g b` |
| Asignar un mnemónico | `bookmarks.setMnemonic` | (paleta) |

### Mnemónicos

Un marcador puede llevar un **único carácter**, y ese carácter se convierte en un
atajo que salta a él desde cualquier parte del proyecto. Asígnalo con
`bookmarks.setMnemonic` en la línea del marcador; una respuesta vacía lo borra. En un búfer
[acotado](/docs/editing#the-emacs-editing-model), el comando te pide
que lo amplíes primero.

Un mnemónico es **único dentro de un proyecto**, así que `3` significa un lugar en el
proyecto y no un lugar por archivo. De esa forma su combinación siempre salta a una única
ubicación. Asignar uno que ya está ocupado lo traslada, sin mensaje de error.

Cada uno de los diez dígitos tiene su propio comando, de `bookmarks.gotoMnemonic0` a
`bookmarks.gotoMnemonic9`, así que puedes asignar a cada uno una sola combinación en
**Ajustes → Mapas de teclado** y saltar con una pulsación y sin preguntas.
Las letras también sirven como mnemónico y se alcanzan desde el selector de marcadores; solo
los dígitos tienen un comando propio que se pueda asignar.

El panel muestra el mnemónico **al principio de la fila**, porque es la única parte
de un marcador que, si no, es invisible.

### La ventana Marcadores

La ventana de herramientas **Marcadores** (`M-2`) los enumera de todos los archivos en un orden que
controlas tú: reordena un marcador o un grupo de archivo entero con Alt+Up/Down, con Mover en el menú
contextual o arrastrando y soltando. Agrupa por proyecto, y siempre muestra el grupo **General**
(sin proyecto) más el **proyecto actual**, con un botón **Mostrar de todos los proyectos**
(`bookmarks.toggleAllProjects`) para ver los marcadores de todos los demás
proyectos y saltar a ellos. Las acciones de fila también son comandos, que actúan sobre la
fila seleccionada: `bookmarks.moveSelectedUp` / `bookmarks.moveSelectedDown`,
`bookmarks.editSelectedNote`, `bookmarks.deleteSelected` y
`bookmarks.deleteAllInSelectedFile`. Los marcadores siguen
a su contenido a través de las ediciones, y se vuelven a anclar al texto guardado de la línea cuando
un archivo cambia fuera del editor, así que sobreviven a las ediciones externas. Se guardan en
`bookmarks.json`.

## Notas personales

Las notas personales asocian una anotación a una **palabra, línea, rango o carpeta del
proyecto**, guardada *fuera* del archivo. Están pensadas para código de solo lectura, generado o
compartido, y para contexto del proyecto que no pertenece a un archivo de código fuente.
Las notas están **activadas de forma predeterminada**; actívalas o desactívalas en **Ajustes → Espacio de trabajo → Funciones**
(*Activar notas personales*).

![La ventana de herramientas Notas personales junto a Shelf.java con una nota en la línea 48, Check the discount rounding before the release; la línea anotada aparece teñida en el editor y marcada en el margen](/screenshots/docs/notes.png "Una nota personal en una línea: teñida en el editor y enumerada en la ventana de herramientas Notas personales.")

| Acción | Comando | Tecla de Emacs |
| --- | --- | --- |
| Añadir una nota | `notes.add` | `C-c n` |
| Editar la nota en el cursor | `notes.editNote` | `C-c e` |
| Resolver / reabrir la nota | `notes.toggleResolved` | (paleta) |
| Siguiente / anterior | `notes.next` / `previous` | (paleta) |
| Saltar (entre archivos) | `notes.jump` | `M-g n` |
| Búsqueda de texto completo | `notes.search` | (paleta) |
| Eliminar la nota de la línea | `notes.delete` | (paleta) |
| Exportar las notas a JSON | `notes.export` | (paleta) |

Añade una desde el menú contextual del editor (*Añadir nota personal* / *Añadir nota a la
selección*) o con `C-c n`. Un tramo anotado recibe un resaltado suave y una marca de inicio
ámbar en la que puedes **hacer clic para editar**, y al pasar el puntero por encima se muestra el cuerpo de la nota representado como
Markdown. Los cuerpos de las notas se editan en un diálogo de varias líneas (Ctrl/Cmd+Enter guarda)
que respeta las teclas de movimiento del cursor de tu mapa de teclado.

También puedes añadir una nota en la primera línea de un archivo, o una nota directamente a una carpeta,
desde el menú del árbol Proyecto o del Mapa. Un indicador tras el nombre hace visibles las rutas
anotadas mientras navegas. Las notas de carpeta aparecen como descripciones emergentes en el árbol Proyecto;
activar una entrada de carpeta en la ventana Notas personales abre el explorador Proyecto con
esa carpeta seleccionada.

Las notas siguen a su ancla a través de las ediciones y se reubican por el texto que las rodea
cuando un archivo cambia externamente, y solo se marcan como huérfanas si el
ancla desaparece. La ventana de herramientas **Notas personales** (`M-5`) las agrupa por archivo
con un filtro y, como Marcadores, agrupa por proyecto, General más el actual,
con un botón **Mostrar notas de todos los proyectos** (`notes.toggleAllProjects`). Sus acciones de
fila actúan también sobre la nota seleccionada desde la paleta: `notes.editSelected`,
`notes.toggleSelectedResolved`, `notes.deleteSelected` y
`notes.deleteAllInSelectedFile`. Las filas de archivo y de carpeta usan iconos
a juego para que sus destinos sigan siendo claros. Se guardan en `notes.json`. Un segundo
interruptor, **Resaltar el texto que tiene una nota personal** (**Ajustes → Editor → Visualización**, o
`view.toggleNoteIndicators`), oculta solo el resaltado y su marca de inicio
y mantiene las notas activadas. El resaltado cubre solo el texto propio de la nota en cada
fila de una línea ajustada, y una nota en una línea plegada se muestra en cuanto se
despliega el pliegue.

Las referencias al código fuente en la ventana Notas personales usan el mismo estilo compacto y atenuado de número de línea
que Estructura y Marcadores, para que el texto de la nota siga siendo lo principal.

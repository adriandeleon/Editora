---
title: Resaltado de TODO
description: "Resalta TODO, FIXME y tus propios patrones de expresión regular en el editor y reúnelos en una ventana de herramientas."
source: 1b34f6e98c1a
---

Editora resalta los **patrones al estilo TODO / FIXME** allí donde aparecen,
como IntelliJ, y los reúne en una ventana de herramientas **TODO**. Está activado de forma predeterminada.

![Un archivo Java con comentarios TODO resaltados en el editor y, debajo, la ventana de herramientas TODO agrupada por archivo](/screenshots/features/todo-highlighting.png "Comentarios TODO resaltados en el editor y reunidos en la ventana de herramientas TODO.")

## En el editor y en la ventana de herramientas

- Las coincidencias se resaltan en el texto y se enumeran en la ventana de herramientas **TODO**
  (`tool.todo`, `M-g o`), agrupadas por archivo. Haz doble clic en un resultado para saltar a él.
- En una ventana de proyecto, la ventana de herramientas examina el árbol del proyecto y además los archivos
  abiertos que estén fuera de él. Omite lo que excluye `.gitignore`, y todas las carpetas
  `node_modules`, mientras **Excluir de la búsqueda los archivos y carpetas de .gitignore** esté
  activado (**Ajustes → Búsqueda**).
- En la ventana **Sin proyecto**, la ventana de herramientas enumera solo la pestaña actual y
  se mantiene al día mientras la editas. Se oculta, botón lateral incluido, mientras la pestaña
  no tiene TODO; un archivo nuevo sin guardar cuenta como si no tuviera ninguno. Si estaba abierta cuando
  se ocultó, vuelve con la siguiente pestaña o edición que tenga TODO.
- Las coincidencias también aparecen como **marcas de resumen** sobre la barra de desplazamiento y en el
  borde del minimapa, cada una con el color de su patrón. Haz clic en una marca para saltar, o pasa el puntero por encima para ver
  la línea.

## Patrones

Configura los patrones en **Ajustes → TODO → Resaltado de TODO**. Cada fila tiene
una casilla de activación, un nombre, una expresión regular, un selector de color, **Aa** (distinguir mayúsculas) y un
botón para quitarla. Se incluyen seis de forma predeterminada, cada uno con su propio color: **TODO**,
**FIXME**, **HACK**, **NOTE**, **XXX** y **DONE**. Añade uno rápido desde la
paleta con **TODO: añadir patrón…** (`todo.addPattern`).

- **Añadir patrón** añade una fila vacía con el cursor en su nombre. Escribe un nombre
  como `BUG` y la expresión regular se rellena como `\bBUG\b`, el nombre como palabra completa.
  Mientras la expresión regular sea todavía la del propio nombre, cambiar el nombre del patrón también la cambia;
  una expresión regular que hayas escrito tú no se toca.
- Una fila necesita un nombre y una expresión regular. Un nombre en blanco, una expresión regular vacía o una expresión regular que
  no es válida ponen el campo en rojo, con el motivo en su descripción emergente, y no se
  guardan hasta que los corrijas.
- El botón para quitar pregunta antes de borrar un patrón; **Cancelar** es la
  opción predeterminada.

## TODO estructurados

Una coincidencia puede llevar una etiqueta y una prioridad después de su palabra clave:

```
// TODO [auth] (high) fix token refresh
```

La forma es `KEYWORD [tag] (priority) description`. Solo la palabra clave es
obligatoria; la etiqueta y la prioridad son opcionales y van en ese orden. Se admiten dos puntos
justo después de la palabra clave (`TODO: fix it`). La prioridad es una de
`critical`, `high`, `medium` o `low`, en mayúsculas o minúsculas. Cada parte tiene
su propio color, que se define en **Ajustes → TODO → Colores de partes TODO** o con
`todo.setPartColor`.

El selector **Agrupar por:** de la ventana de herramientas agrupa las coincidencias por **Archivo**,
**Prioridad**, **Etiqueta** o **Palabra clave**. Haz clic derecho en una coincidencia para editarla en tu
código fuente: **Marcar como hecho** reescribe su palabra clave como `DONE` (**Reabrir** lo deshace),
**Prioridad** establece o quita la prioridad, y **Editar descripción…** cambia el
texto. Las mismas acciones actúan sobre la coincidencia seleccionada desde la paleta:
`todo.markSelectedDone`, `todo.reopenSelected`, `todo.setSelectedPriority` y
`todo.editSelectedDescription`.

## Comandos

| Acción | Comando | Tecla de Emacs |
| --- | --- | --- |
| Mostrar u ocultar la ventana de herramientas TODO | `tool.todo` | `M-g o` |
| Actualizar el examen | `todo.refresh` | (paleta) |
| Añadir un patrón | `todo.addPattern` | (paleta) |
| TODO siguiente / anterior | `todo.next` / `todo.previous` | `M-g ]` / `M-g [` |
| Definir el color de una parte | `todo.setPartColor` | (paleta) |

El resaltado se ejecuta fuera del hilo de la interfaz y con retardo, y el examen del proyecto es
perezoso (solo cuando la ventana de herramientas está abierta o se actualiza), así que sigue siendo barato.
Sin proyecto, `tool.todo` y `todo.refresh` en una pestaña sin TODO lo indican
en la barra de estado en lugar de abrir una ventana vacía. Usa
*Ver: alternar resaltado de TODO* para desactivarlo.

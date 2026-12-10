---
title: Historial de deshacer
description: "Vuelve a cualquier punto de control reciente de la sesión de edición y recupera los cambios sin guardar después de un fallo."
source: 23a070508669
---

Editora guarda durante la sesión una **línea de tiempo de puntos de control** mientras editas, uno por
cada ráfaga de escritura. Es más detallada que el
[Historial local](/docs/local-history), basado en los guardados, y solo dura la sesión
(no se conserva, y está desactivada en el modo de archivo grande y para documentos de más de un
millón de caracteres).

![Un archivo Python con el panel Historial de deshacer a la derecha, que enumera puntos de control con su hora, cada uno con la línea que tocó](/screenshots/features/undo-history.png "El panel Historial de deshacer: un punto de control por cada ráfaga de escritura.")

Se guardan hasta **50** puntos de control, dentro de un presupuesto de memoria, según qué límite se
alcance antes: un archivo normal recibe los 50, uno grande guarda menos. El presupuesto
lo comparten **todos los archivos abiertos juntos** (64 millones de caracteres), y los puntos de control
más antiguos se van primero. Cerrar una pestaña libera sus puntos de control de inmediato.

El deshacer normal (**Editar: Deshacer**, `C-/` en el mapa de teclado Emacs, `Ctrl+Z` en los
demás, `Cmd+Z` en macOS) retira una palabra o una línea cada vez, no una ráfaga
de escritura entera. Un paso de deshacer termina después de escribir algo que acaba en un espacio o un salto
de línea, después de borrar a través de un espacio, y después de una pausa de 400 milisegundos. Un
pegado, un fragmento o un formateo es un paso por sí mismo.

El deshacer normal tiene los mismos límites que los puntos de control: un documento guarda hasta
300 pasos de deshacer, y los pasos de deshacer de todos los documentos abiertos juntos no contienen
más de 64 millones de caracteres de texto. Por encima de eso, el documento editado hace más tiempo renuncia
primero a sus pasos más antiguos, y cada documento conserva al menos su último paso. Cerrar
una pestaña libera sus pasos de deshacer de inmediato.

## La ventana emergente (recomendada)

`undoHistory.jump` (`M-g v` en el mapa de teclado Emacs) abre los puntos de control del búfer activo en una
ventana emergente con filtro, cada uno con una vista previa de la línea del cursor y la hora en que se tomó. Escribe para
filtrar y elige uno para volver a ese estado. El salto es una única restauración
que se puede deshacer, así que puedes deshacerlo (`edit.undo`).

![La ventana emergente Historial de deshacer sobre shelf.py: un campo de filtro y cinco puntos de control, el más reciente primero, cada uno con la línea que tocó y la hora en que se tomó](/screenshots/docs/undo-history-popup.png "La ventana emergente Historial de deshacer: elige un punto de control para volver a él.")

## La ventana de herramientas

La ventana de herramientas **Historial de deshacer** (`M-g u`) muestra la misma línea de tiempo; haz doble clic
o pulsa Enter sobre un punto de control para volver a él. El menú contextual de un punto de control (o la
tecla Menu, o Shift+F10) tiene **Restaurar este estado**, que también es el comando
**Historial de deshacer: Restaurar este estado** (`undoHistory.restoreSelected`). Su botón de la barra lateral está desactivado de forma predeterminada
(la ventana emergente es la vía de entrada principal); actívalo en **Ajustes → Ventanas de herramientas**
o con `tool.undoHistory`.

## Archivos sin deshacer

Un archivo de 200.000 líneas o más (o de 16 MB o más), o uno con una línea de un millón de caracteres o más, se abre en
el [modo Visualización](/docs/editing#read-only-and-view-mode) y, una vez que activas la edición, en el
[modo de archivo grande](/docs/troubleshooting#performance), que no guarda ningún paso de
deshacer. Lo que escribas ahí no se puede deshacer. Una **edición masiva** se trata de otra forma,
porque cambia texto que no estás mirando: Reemplazar en archivos, una transformación
de líneas, la salida de una herramienta externa, una reescritura con IA, una edición del agente de IA,
del servidor MCP o de un complemento, una edición del servidor de lenguaje, y aplicar un cambio desde
un diff.

Antes de una edición así, Editora guarda el texto actual del archivo, cambios sin guardar
incluidos, en el [Historial local](/docs/local-history) como una
revisión con la etiqueta «Antes de ‹operación› (sin deshacer)», y la barra de estado dice dónde
está la copia. La edición espera un momento a que la copia llegue al disco. Si
no se puede hacer la copia (el Historial local está desactivado, el archivo no tiene título, es remoto o
está cifrado, o la escritura falla o no termina a tiempo), la edición **no se
aplica** y la barra de estado dice por qué.

## Recuperación tras fallos

Los pasos de deshacer y los puntos de control viven en memoria. Para proteger el texto sin guardar frente a un
fallo, Editora también guarda en disco una **copia de recuperación** de cada pestaña que tiene
cambios sin guardar, búferes sin título incluidos, en todas las ventanas. Las copias están en
la carpeta `recovery/` de la [carpeta de configuración](/docs/configuration).

Una copia se escribe un segundo o dos después de una pausa al escribir, y al menos
cada diez segundos mientras sigues escribiendo; los documentos muy grandes se copian con menos
frecuencia. Se elimina cuando guardas el archivo, lo reviertes, lo editas hasta dejarlo como su
texto guardado o cierras la pestaña. Un cierre normal no deja ninguna.
Los [Archivos cifrados](/docs/encrypted-files) no reciben copia de recuperación, así que su texto
nunca llega al disco sin cifrar.

### Después de un cierre anómalo

Si Editora no se cerró con normalidad (un fallo, un kill, un cierre de sesión, un corte de luz), el
siguiente inicio abre **Recuperar cambios sin guardar**. Enumera cada búfer conservado con su
nombre, su ubicación y la hora en que se tomó la copia, y marca los que requieren
atención:

- el archivo **cambió en disco** desde que se hicieron los cambios,
- el archivo **ya no existe**, o
- el archivo es **remoto**.

| Botón | Efecto |
| --- | --- |
| **Restaurar todo** (Enter), **Restaurar selección** | Abren el texto conservado como pestañas sin guardar |
| **Descartar selección…**, **Descartar todo…** | Eliminan las copias, tras una confirmación |
| **Decidir más tarde** (Escape) | No cambia nada; la lista se vuelve a ofrecer en el siguiente inicio |

**Restaurar nunca escribe en tus archivos.** El texto se abre en una pestaña marcada como
sin guardar, con la codificación y los finales de línea del archivo, y nada llega al
disco hasta que guardas. Un archivo restaurado que cambió en disco mientras tanto se
trata como cualquier otro archivo que cambió bajo cambios sin guardar: Editora te avisa
y pregunta antes de que un guardado lo sobrescriba. Si el archivo ya está abierto con cambios
sin guardar propios, o es un archivo remoto cuya conexión no está abierta, el
texto recuperado se abre en su lugar en un búfer sin título aparte.

`file.recoverUnsavedEdits` (**Archivo: Recuperar cambios sin guardar…**) vuelve a abrir la lista
en cualquier momento.

### Límites y el ajuste

- Un búfer de más de **16 millones de caracteres** no recibe copia de recuperación. La barra de estado
  lo dice una vez; guarda el archivo para conservar tus cambios.
- Las pestañas que no son editores de texto (vistas de imagen, hexadecimal, PDF, diferencias y fusión), un
  registro seguido y un archivo que solo se cargó en parte no están cubiertos.
- Una copia de recuperación es texto plano en tu carpeta de configuración, legible solo por tu
  cuenta de usuario donde la plataforma lo permite.

El ajuste es **Conservar una copia de recuperación de los cambios sin guardar** en **Ajustes →
Espacio de trabajo**, activado de forma predeterminada; `view.toggleCrashRecovery` (**Ver: Alternar recuperación
tras fallos**) también lo cambia. Desactivarlo elimina las copias actuales. Las copias
que dejó una ejecución anterior se siguen ofreciendo.

Otras cosas que Editora ofrece restaurar tras una interrupción (un guardado que no
terminó, una refactorización interrumpida) se enumeran en
[Solución de problemas](/docs/troubleshooting#after-a-crash-or-an-interrupted-save).

## Deshacer la última eliminación

Editora pregunta de la misma forma en todas partes antes de que se pierda algo. La pregunta
nombra lo que se va, su botón de confirmación lleva el nombre propio de la acción (Eliminar, Descartar,
Reemplazar, Sobrescribir, Restablecer) en rojo, y **Cancelar** es el botón predeterminado: Enter
conserva lo que tienes, y solo un clic en el botón rojo lo elimina. Donde la
pregunta ofrece una acción segura junto a la roja, como Guardar junto a Descartar,
la acción segura es la predeterminada. Todos los diálogos dibujan Cancelar a la izquierda de
sus acciones, por igual en Windows, macOS y Linux.

Algunas cosas se eliminan con una tecla y sin pregunta, porque preguntar cada
vez sería pesado: una expresión vigilada; un punto de interrupción con una condición, un mensaje de registro o
un número de pasadas; un grupo o filtro de puntos de interrupción; un punto de interrupción de método o un punto de
vigilancia de campo con una condición; un punto de interrupción de excepción; un valor fijado a una línea;
un marcador con un mnemónico; un atajo de teclado que quitaste o restableciste; una palabra de tu
diccionario personal; un ajuste devuelto a su valor predeterminado; y el valor de un proyecto
quitado de un ajuste. La barra de estado avisa cuando se va una de ellas, y
**Editar: Deshacer la última eliminación** (`edit.undoRemoval`, en el menú **Editar**) devuelve la
última tal como estaba: en su sitio de su lista, con su condición, su
estado de pausa o su mnemónico. No tiene tecla hasta que le asignes una.

- Guarda las veinte eliminaciones más recientes de una ventana, hasta que la ventana se cierra.
- Cuando algo ya no puede volver a donde estaba (su archivo se cerró, la
  línea dice otra cosa, la tecla ejecuta ahora otro comando, hay un punto de interrupción nuevo
  en la línea), lo dice y no cambia nada.
- Un punto de interrupción o un marcador simple no se registra: la tecla que lo quitó lo vuelve a
  poner.
- Una eliminación hecha en Ajustes se notifica en la barra de estado de la ventana del editor y
  se deshace desde la ventana del editor.

## Relacionado

Esto complementa el **deshacer por palabra o línea**, en el que un deshacer quita una palabra o una línea
en lugar de una ráfaga contigua entera. Para una recuperación a más largo plazo entre sesiones,
consulta el [Historial local](/docs/local-history), que registra los
guardados; la [recuperación tras fallos](#crash-recovery) es la única de las tres que
cubre el texto que no has guardado.

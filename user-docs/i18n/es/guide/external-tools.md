---
title: Herramientas externas
description: "Define tus propios comandos de CLI y ejecútalos sobre el archivo o el búfer actual, con macros, envío a la entrada estándar y una salida flexible."
source: 9aa8961caeef
---

Define tus propias herramientas de línea de comandos en **Ajustes → Herramientas externas** y ejecútalas
sobre el archivo o el búfer actual, al estilo de IntelliJ. Está disponible de forma predeterminada (la
lista empieza vacía hasta que añades una) y desactivada en el Modo de interfaz simple.

La página lista tus herramientas a la izquierda y los campos de la herramienta seleccionada a la
derecha: **Nombre**, **Comando** (con **Examinar…**), **Argumentos**, **Directorio
de trabajo** (con **Examinar…**; vacío significa el directorio del archivo), **Entrada
estándar**, **Salida**, y un interruptor **Activada**. Los cambios se aplican a medida que los haces:
un campo cuando pulsas Enter, lo dejas o cierras Ajustes, y las listas y
el interruptor al momento. No hay botón Guardar. **Quitar** pregunta antes (¿Eliminar «nombre»?),
con Cancelar como opción predeterminada, y elimina el atajo de teclado de la herramienta. Renombrar una
herramienta conserva su atajo de teclado. Se rechaza un nombre que daría el mismo comando que el de otra
herramienta.

![Ajustes en la página Herramientas externas con una herramienta, Prettier: Comando npx, Argumentos prettier --write $FilePath$, el directorio de trabajo vacío, Entrada estándar Ninguna, Salida Mostrar en la consola y Activada encendido, con la lista de macros debajo](/screenshots/docs/settings-external-tools.png "Una herramienta que ejecuta Prettier sobre el archivo actual.")

## Macros

El comando y los argumentos de una herramienta expanden macros `$Name$` a partir del archivo activo:

| Macro | Valor |
| --- | --- |
| `$FilePath$` | Ruta completa del archivo |
| `$FileDir$` | El directorio del archivo |
| `$FileName$` | El nombre del archivo |
| `$FileNameWithoutExtension$` | El nombre del archivo sin su extensión |
| `$SelectedText$` | La selección actual |
| `$LineNumber$` / `$ColumnNumber$` | Posición del cursor |
| `$ProjectFileDir$` | La raíz del proyecto |

## Entrada y salida

Una herramienta puede enviar la **selección** o **todo el búfer** a la entrada estándar (stdin) del
comando. Después elige qué hacer con la salida:

- mostrarla en una ventana de herramientas de **consola** de solo lectura,
- **reemplazar la selección**,
- **reemplazar todo el búfer** (se puede deshacer), o
- **insertarla en el cursor**.

Eso cubre tanto "ejecutar un comando y leer la salida" como las transformaciones de texto con
filtros como `jq`, `sort` o `sed`.

**Reemplazar selección** reemplaza el texto que estaba seleccionado cuando la herramienta
arrancó, dondequiera que se hayan movido el cursor o la selección cuando termina.
En un [archivo grande sin deshacer](/docs/undo-history#files-without-undo), el
texto del archivo se guarda en el Historial local antes de que la salida de una herramienta reemplace parte
de él.

## Ejecución

Cada herramienta que defines se convierte en su propio comando de la paleta (al que puedes asignar una tecla en
[Ajustes → Atajos de teclado](/docs/keymaps)). También están **Herramientas externas: Ejecutar…**
(`externalTool.run`, un selector) y **Reejecutar última** (`externalTool.rerunLast`).
Las herramientas se ejecutan fuera del hilo de la interfaz, una herramienta que sigue en marcha a los 2 minutos se detiene,
y la salida de consola aparece en la
ventana de herramientas Herramientas externas (`tool.externalTools`). Una herramienta que escribe en la
consola la abre al iniciarse, con un indicador giratorio que gira hasta que la herramienta termina; una
herramienta que escribe en el editor hace girar en su lugar la cabecera de Herramientas externas.
Sobre un archivo de una [carpeta remota](/docs/remote), una herramienta se ejecuta en el host de ese archivo,
por la misma conexión SSH: `$FilePath$`, `$FileDir$` y `$ProjectFileDir$`
son las rutas del host, y un **Directorio de trabajo** que establezcas es una carpeta del
host. Para ello hace falta tener activado *Ejecutar comandos en el host remoto*; si está desactivado, la línea
de estado lo indica y no se ejecuta nada.
Lo mismo ocurre con un proyecto local cuyas herramientas se ejecutan
[en un contenedor](/docs/remote#tools-in-a-container) o
[en WSL](/docs/remote#tools-in-wsl-windows): una herramienta se ejecuta ahí, con las rutas de ese
contenedor o esa distribución, así que una herramienta que abre un programa en este
equipo (`open`, `code`, `explorer.exe`) no se encuentra ahí. Hasta que permitas
ese contenedor o esa distribución, o con el interruptor desactivado, las herramientas se ejecutan aquí.

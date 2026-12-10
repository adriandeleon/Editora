---
title: "Disposición, ventanas y modos de enfoque"
description: "Grupos del editor y dos vistas de un archivo, disposición de las ventanas de herramientas, la página de bienvenida, los modos de enfoque Zen e interfaz simple, y los elementos de la ventana y la barra de herramientas."
source: a4af86f17b1a
---

Parte de [Proyectos, ventanas y archivos](/docs/workspace): cómo se organiza una ventana y cuánto de ella ves.

## Grupos del editor: dos archivos a la vez

El área del editor se divide en **grupos del editor** independientes, cada uno con sus propias
pestañas y su propia selección, así que una cabecera puede estar junto a su implementación o una
prueba junto a lo que prueba.

| Acción | Comando | Tecla de Emacs |
| --- | --- | --- |
| Dividir el grupo a la derecha | `view.splitEditorRight` | (paleta) |
| Dividir el grupo hacia abajo | `view.splitEditorDown` | (paleta) |
| Mover el archivo al siguiente grupo | `view.moveToNextGroup` | (paleta) |
| Enfocar el siguiente grupo | `view.focusNextGroup` | (paleta) |
| Unir todos los grupos en uno | `view.unsplitEditorGroups` | (paleta) |

Los cinco se pueden asignar en Ajustes → Mapas de teclado como cualquier otro comando.

- Las divisiones **se anidan**, así que una pareja lado a lado puede contener una pareja apilada y puedes
  construir una disposición en forma de L. Dividir dos veces en la **misma** dirección ensancha la
  fila existente en lugar de encadenar, lo que te da tres columnas iguales en lugar de
  una columna y un resto cada vez más estrecho.
- **Arrastra una pestaña a otro grupo** para moverla allí, o al **borde** de un grupo
  para dividir ese grupo y soltar el archivo en ese lado; un resaltado translúcido
  muestra dónde caerá.
- Cerrar el último archivo de un grupo lo **contrae**, así que nunca acabas mirando
  un panel vacío.
- La disposición **se guarda con la sesión** y se restaura en el siguiente inicio. Un
  archivo que ha desaparecido entretanto no deja un panel en blanco.

![Dos grupos del editor lado a lado: Shelf.java a la izquierda y ShelfTest.java a la derecha, cada uno con su propia barra de pestañas, cursor y barra de desplazamiento](/screenshots/docs/editor-groups.png "Dividir el grupo del editor a la derecha: una prueba junto a lo que prueba, cada grupo con sus propias pestañas.")

### Dos vistas de un archivo

Aparte de los grupos del editor, puedes dividir el *archivo actual* en dos vistas
del mismo búfer, lo que resulta útil para leer una parte mientras editas otra. Las dos cosas
se pueden combinar.

Ambas vistas comparten **un único historial de deshacer**: una edición hecha en un panel se puede deshacer
desde el otro, exactamente una vez, y deshacer mueve el cursor del panel en el que se
ejecutó.

| División | Comando | Tecla de Emacs | Otros mapas de teclado |
| --- | --- | --- | --- |
| Lado a lado | `view.splitVertical` | `C-x 3` | VS Code: Ctrl+\ |
| Apilado | `view.splitHorizontal` | `C-x 2` | — |
| Quitar división | `view.unsplit` | `C-x 1` | — |

Estos comandos están desactivados en las pestañas que no son búferes de texto: las páginas de bienvenida y
Doctor, y los visores de imágenes, hexadecimal, PDF y diferencias.

## Disposición de las ventanas de herramientas

Las ventanas de herramientas viven en tres franjas (izquierda, derecha y abajo), y puedes
reorganizarlas sin soltar el teclado ni buscar una preferencia.

| Acción | Comando | Tecla de Emacs |
| --- | --- | --- |
| Maximizar / restaurar la ventana de herramientas | `view.maximizeToolWindow` | `C-x f` |
| Desacoplarla en su propia ventana | `view.floatToolWindow` | (paleta) |
| Abrir una segunda ventana en un lado | `view.splitToolWindow` | (paleta) |
| Cerrar la ventana de herramientas con el foco | `view.closeFocusedToolWindow` | `C-x 0`, o `M-g` mientras la ventana de herramientas tiene el foco |

Maximizar y desacoplar también tienen cada uno un botón en la cabecera de la ventana de herramientas, y el
menú contextual de la cabecera lleva los tres. Cada uno actúa sobre la ventana de herramientas
con el foco, o sobre la única abierta; con dos abiertas y el foco en otra parte, el comando
lo dice en lugar de adivinar.

- **Maximizar** expande una ventana de herramientas sobre su división y vuelve atrás al repetirlo. Solo
  dura la sesión y nunca se guarda, así que una ventana maximizada no puede volver a abrirse
  en el siguiente inicio tapando el editor.
- **Vuelve a acoplarla arrastrando su botón de la franja** a otra franja. Soltarlo sobre
  un botón existente lo inserta antes o después; soltarlo en un espacio vacío de la franja
  lo añade al final de ese lado. Una ventana que estaba abierta sigue abierta en su nuevo
  lado.
- **Dos ventanas pueden compartir un lado**, por ejemplo Proyecto sobre Estructura. Usa **Abrir en
  división** en el menú contextual del botón de la franja, o `view.splitToolWindow`,
  que enumera solo las ventanas que podrían unirse a un lado en ese momento. Los lados izquierdo
  y derecho se dividen en vertical; el de abajo se divide **en horizontal**, para que dos
  consolas una junto a otra sigan siendo legibles. Una tercera ventana desplaza
  a la acompañante, no a la principal. Abrir una ventana de herramientas de cualquier otra forma
  *sustituye* a la que hay en su lado.
- **Desacoplar** pone una ventana de herramientas en su propia ventana, que pertenece al editor.
  Flota sobre el editor, se minimiza con él y se cierra con él. Se recuerdan sus límites,
  y se reutilizan solo cuando todavía se solapan con una pantalla, así que una ventana guardada en un
  monitor desconectado desde entonces se vuelve a centrar en lugar de abrirse en algún sitio al que no
  llegas. Cerrar una ventana desacoplada cierra la ventana de herramientas; volver a abrirla desde la
  franja la acopla de nuevo.

Cada ventana de herramientas recuerda **su propio tamaño**, en lugar de compartir un número por
lado, y toda la disposición se guarda con la sesión.

El botón de la franja de una ventana de herramientas ejecuta el comando de la ventana, así que un botón cuya
función está desactivada, o la ventana TODO para un archivo sin coincidencias, dice por qué en la
barra de estado en lugar de abrirse. Una ventana que está en pantalla se oculta con su botón, y cada
comando de ventana de herramientas (Historial de Git y los de las herramientas de compilación incluidos) oculta su ventana cuando
se ejecuta de nuevo. La descripción emergente de un botón sigue el título de su ventana.

**Ajustes → Ventanas de herramientas** enumera las ventanas bajo **Izquierda**, **Derecha** y
**Abajo**, en el orden en que están sus botones en cada franja. Cada fila tiene un
interruptor que muestra u oculta el botón de la franja de la ventana, el lado en el que se acopla
y ▲ ▼ para moverla un puesto entre los botones visibles de ese lado; la lista
sigue cada cambio. También se puede elegir el lado de una ventana oculta. Una ventana
cuya función está desactivada (Proyecto, Confirmar, Notas personales, Problemas, Depurar) tiene su
fila atenuada, con la página de Ajustes que la activa. La fila **Disposición**
dice que la disposición se guarda por proyecto (o por ventana cuando no hay ningún proyecto
abierto), así que los demás proyectos conservan la suya, y que **Restablecer valores predeterminados** no
la cambia. Su botón **Restaurar diseño predeterminado** devuelve cada ventana a su
lado, visible u oculta como en una instalación nueva, en el orden predeterminado; pregunta
antes salvo que la disposición ya sea la predeterminada.

![Ajustes en la página Ventanas de herramientas: una fila Disposición con Restaurar diseño predeterminado y, después, las ventanas enumeradas bajo Izquierda y Derecha, cada fila con un interruptor, un menú de lado y flechas arriba y abajo](/screenshots/docs/settings-tool-windows.png "Ajustes → Ventanas de herramientas: muestra u oculta el botón de cada ventana, elige su lado y ordena las franjas.")

## La página de bienvenida

Cuando no hay ninguna sesión que restaurar, Editora abre una página de **bienvenida** (una pestaña real).
Vuelve a abrirla desde **Ayuda → Página de bienvenida** (`view.welcome`). De arriba abajo contiene:

![La pestaña Bienvenido con el logotipo de Editora, una lista Inicio (Nuevo archivo, Abrir archivo, Abrir carpeta como proyecto, Clonar repositorio Git, Paleta de comandos) con atajos, y las listas Proyectos recientes y Archivos recientes](/screenshots/docs/welcome.png "La página de bienvenida, con la ventana de herramientas Proyecto abierta a su lado.")

- **Inicio**: Nuevo archivo, Abrir archivo, Abrir carpeta (como proyecto), Clonar repositorio
  Git y la Paleta de comandos, cada uno con su atajo cuando el mapa de teclado
  le asigna uno.
- **Proyectos recientes**, los más nuevos primero. Elegir uno abre o enfoca la ventana de ese
  proyecto. Un proyecto cuya carpeta ya no existe queda fuera.
- **Archivos recientes**. Cada fila muestra el nombre del archivo, el proyecto al que pertenece
  (o el host de un archivo remoto) y su carpeta: relativa al proyecto, o
  empezando por `~`. Una carpeta larga se acorta por el principio. Haz clic derecho en una
  fila para copiar su ruta o quitarla de la lista.
- **Sitios remotos**: tus sitios SFTP guardados; elegir uno abre el formulario de conexión
  ya rellenado.
- **Personalizar**: el mapa de teclado y el tema actuales; haz clic en cualquiera de los dos para cambiarlo. Con
  el mapa de teclado Emacs también explica la notación (`C-` es Ctrl, `M-` es Alt).
  En el primer inicio, antes de que haya nada reciente, este bloque está justo debajo de
  Inicio.
- **Ayuda**: Documentación, Novedades (las notas de la versión que
  ejecutas) y Doctor.

Los nueve primeros proyectos y archivos están numerados: pulsa **1**–**9** para abrir uno.
Cuando se abre la página, la primera entrada tiene el foco, así que Enter la abre. Las listas
largas muestran cinco entradas y un enlace «Mostrar N más».

Cerrar la última pestaña no vuelve a traer la página de bienvenida. El área del editor
muestra en su lugar una lista corta (Abrir archivo, Abrir carpeta, Paleta de comandos, Página de
bienvenida) con sus atajos.

## Modos de enfoque

- El **modo Zen** oculta los elementos de la ventana para escribir sin distracciones, con una pequeña
  «Z» flotante para salir. Actívalo desde la paleta (`view.toggleZen`), `C-c z`,
  o inicia con la opción `--zen`.
- El **modo Experto** es un modo de enfoque más ligero que Zen: quita solo los elementos
  de la ventana (la barra de menús, la barra de herramientas, la barra de pestañas, la ruta de navegación, las franjas de herramientas, las guías de espacios en blanco) pero
  **conserva la vista completa del editor**, los números de línea, la barra de estado, el minimapa, las reglas,
  las guías de sangría y el resaltado de la línea actual, para que no pierdas la orientación. Actívalo
  desde la paleta (`view.toggleExpert`), `C-c C-e`, Ajustes → Interfaz → Modos, el
  botón flotante «E» o la opción `--expert`. Experto y Zen se excluyen
  mutuamente y, como Zen, va por ventana y nunca cambia tus ajustes guardados.
  Con la barra de menús combinada con la barra de título, solo se van los menús; el título de la
  ventana y sus botones se quedan. Los comandos siguen en sus teclas y en la paleta.
- El **modo de interfaz simple** reduce el editor a lo esencial: oculta los grupos
  extra de la barra de herramientas, la franja de ventanas de herramientas, la ruta de navegación, el margen y el
  minimapa, y desactiva las funciones más pesadas (LSP, depuración, Git, varios
  cursores) para tener una superficie tranquila. Actívalo desde Ajustes → Interfaz → Modos, el
  botón de la barra de herramientas en el extremo derecho junto a Ajustes (nunca pasa al
  menú de desbordamiento), la paleta
  (`view.toggleSimpleMode`) o la opción `--simple` (solo para la sesión). Desactivarlo
  lo restaura todo.

  **Conserva una barra de menús**, reducida a Archivo, Editar, Buscar, Ver y Ayuda: se quitan
  los menús de las funciones que el modo desactiva (inteligencia de código, ejecución y
  depuración, control de versiones, ventanas de herramientas). El menú Ver reducido
  conserva el interruptor del modo de interfaz simple, así que puedes salir del modo por donde
  entraste.

  Los menús contextuales se recortan de la misma forma:

  - **Pestaña:** Guardar, Guardar como, Cifrar… (Bloquear archivo en un archivo cifrado), Imprimir,
    Exportar a PDF, Cerrar, Cerrar otras pestañas, Cerrar todas las pestañas, Mostrar en el mapa (cuando los proyectos
    están activados), Mostrar en el explorador de archivos, Copiar ruta y Renombrar archivo. Desfijar pestaña se queda en una pestaña
    que ya estaba fijada.
  - **Editor:** Comentar / Descomentar, las sugerencias de ortografía, Cortar, Copiar,
    Pegar, Deshacer, Rehacer, Seleccionar todo, Imprimir y Exportar a PDF.
  - **Árbol del proyecto:** Nuevo (un archivo o una carpeta), Renombrar, Deshacer movimiento, Eliminar,
    Mostrar en el mapa y Mostrar en el explorador de archivos.
  - **Vista previa** (Markdown, Typst, Markwhen, diagramas): las acciones de copiar, Ir a la línea de
    origen, Ver más grande, Exportar a PDF e Imprimir. Copiar como HTML y los demás formatos de
    exportación quedan ocultos.

  Git, Historial local, las acciones de comparación, Abrir terminal aquí, Fijar pestaña, los marcadores y
  las notas, Herramientas externas y los elementos de complementos, y los submenús Ejecutar, Depurar, servidor de lenguaje,
  compilación, IA, Markdown y Typst quedan fuera. Desactivar el modo simple devuelve todas las entradas.

## Elementos de la ventana

Cada fila de elementos de la ventana se puede ocultar por separado en **Ajustes → Interfaz →
Elementos de la ventana**: la barra de menús, la barra de herramientas, la barra de estado, la barra de pestañas, la ruta de navegación y la
franja de ventanas de herramientas. (Ocultar la franja de herramientas oculta el botón de todas las ventanas de herramientas,
diga lo que diga la página Ventanas de herramientas; las ventanas se siguen abriendo con sus
atajos de teclado y la paleta).

**Combinar la barra de menús con la barra de título** va un paso más allá: la ventana se dibuja
sin barra de título del sistema, y los menús, el título de la ventana y los botones del
sistema comparten esa única fila, lo que devuelve al editor una barra entera de espacio
vertical. Minimizar, maximizar, cerrar, arrastrar para mover, doble clic para maximizar,
redimensionar por los bordes y el ajuste a los bordes de la pantalla siguen siendo los de la plataforma; solo cambia la posición de los
menús. La ventana se arrastra desde el
título en el centro de la barra además de desde sus partes vacías.

Está **activado por defecto** y **se aplica al reiniciar**, porque el estilo de una ventana
queda fijado una vez que se ha mostrado. Desactívalo para tener la barra de título del sistema con la
barra de menús debajo. **Solo en Linux y Windows:** en
macOS los menús están en la barra de menús del sistema, así que la casilla está desactivada, con una
nota que explica por qué. También está en la paleta como `view.toggleExtendedWindow`.

La **ruta de navegación** está justo debajo del área del editor, tan ancha como el editor.
Escribe tu directorio personal como una sola miga `~`, que sigue llevando
allí. En un archivo Markdown continúa con la ruta de encabezados en
el cursor.

En la **barra de estado**, la sangría, los finales de línea y la codificación son un solo segmento
(`Tab 4 · LF · UTF-8`). Cada parte es su propio destino de clic, con su propia descripción emergente
y su propio comando, y el segmento solo aparece cuando hay un archivo abierto. En un
archivo Python que mezcla tabuladores y espacios de la forma que Python rechaza, la parte de la sangría
dice `Tab 4 · mixed indent` en el color de advertencia (consulta
[Edición](/docs/editing#python)). La codificación
se dibuja en el color de advertencia cuando Editora tuvo que adivinarla; consulta
[Codificaciones de archivo](/docs/workspace#file-encodings). Un archivo cuyas
líneas no terminan todas igual muestra **Mezclados** con su final dominante, por
ejemplo `Mixed (LF)`; consulta
[Archivos con finales de línea mezclados](/docs/editorconfig#files-with-mixed-line-endings).

### La barra de herramientas

**Ajustes → Barra de herramientas** añade, quita y reordena los iconos; haz clic derecho en la
barra de herramientas y elige *Personalizar barra de herramientas…* para arrastrarlos directamente sobre la barra (arrastra
uno fuera para quitarlo). *Restaurar diseño predeterminado* la deja como estaba.

La barra son dos contenedores en una fila. El **grupo de iconos** es lo que
personalizas, y es lo que se pliega en el chevrón de desbordamiento cuando la ventana
se estrecha. La **cola** está fijada al extremo derecho y nunca se desborda, así que una
ventana estrecha no puede ocultar el control que inicia una ejecución. Contiene el
selector de configuraciones de ejecución con sus botones Ejecutar, Depurar y Detener, el selector
de proyectos, Abrir carpeta, las insignias de compilación y Ajustes. El selector y sus botones Ejecutar,
Depurar y Detener no son elementos arrastrables en Ajustes → Barra de herramientas.

Un botón cuyo comando no puede actuar (Guardar como sin ningún archivo delante, Confirmar fuera
de un repositorio) aparece atenuado, igual que su fila de menú. Cada botón lleva el nombre de su
comando, con su tecla en la descripción emergente, y Tab salta los botones de la barra.

**Archivos recientes está en el grupo de iconos**, entre Guardar como y Deshacer, y se puede
arrastrar a otro sitio o quitar como cualquier otro icono.

Su lista desplegable es tan ancha como el nombre de archivo más largo, hasta un límite, con la etiqueta
de proyecto de cada archivo alineada en una columna. Pasa el puntero sobre una fila para ver la ruta completa del archivo.
El icono de papelera de una fila pregunta antes de quitar ese archivo de la lista, y la
pregunta muestra la ruta completa, así que dos archivos con el mismo nombre se distinguen
fácilmente.

Cortar, copiar y pegar no están en la disposición predeterminada. Son elementos del catálogo que
puedes arrastrar a la barra.

---
title: Mapa del proyecto
description: "Recorre un proyecto como columnas en un lienzo, previsualiza archivos en tarjetas, busca en el mapa y oriéntate con el resumen."
source: 6da82e76ffcf
---

El Mapa del proyecto muestra el proyecto en un lienzo espacial, en una **ventana
propia**: una columna por carpeta, la estructura de un archivo a continuación, y tarjetas de código
de solo lectura que responden a las preguntas sobre el código del editor junto al mapa. La
[ventana de herramientas Proyecto](/docs/workspace#projects) sigue mostrando el árbol.

## Inicio rápido

1. Pulsa `Alt+Shift+1` (`⇧⌘1` en macOS, `C-c o m` en Emacs) para abrir la ventana del Mapa.
2. Haz clic en una carpeta para abrir su columna; haz clic en un archivo para abrirlo en el editor.
3. Haz clic en el **ojo** de un archivo, o pulsa `Shift+Enter`, para obtener una tarjeta de vista previa de solo lectura.
4. Escribe en **Buscar en el mapa…** (`Ctrl+F`, `C-s` en Emacs) para encontrar cualquier archivo, `@declaration` o `%text`.
5. `Alt+Left` / `Alt+Right` retroceden y avanzan; **?** enumera todos los gestos y teclas.

## Teclado

El lienzo se puede recorrer por completo con el teclado.

| Tecla | Resultado |
| --- | --- |
| `Alt+Shift+1` (`⇧⌘1` en macOS, `C-c o m` en Emacs) | Abrir o cerrar la ventana del Mapa, desde cualquier sitio |
| `Alt+F1` (`C-c o r` en Emacs) | Mostrar el archivo activo en el Mapa, desde cualquier sitio |
| Teclas de flecha | Moverse a lo largo del flujo (dentro de una carpeta, la estructura de un archivo o una declaración; de vuelta al padre) y entre hermanos |
| `Ctrl+N` / `Ctrl+P` | Seleccionar el hermano siguiente o anterior |
| `Page Down` / `Page Up` | Moverse diez filas, deteniéndose al final de la columna |
| `Home` / `End` | Seleccionar la primera o la última fila de la columna (`Shift+Home`: la primera fila de la primera columna) |
| Escribir un nombre | Saltar a la siguiente fila de la columna cuyo nombre empieza por lo que escribiste |
| `Enter` o `Space` | Abrir el archivo seleccionado o la tarjeta de una declaración, o expandir o contraer la carpeta seleccionada |
| `Shift+Enter` | Abrir o cerrar la tarjeta de vista previa del archivo o la declaración seleccionados |
| `Backspace` | Seleccionar el padre (la carpeta del proyecto desde la primera columna) |
| `Alt+Left` / `Alt+Right` | Retroceder o avanzar por los lugares que visitaste |
| `Ctrl+F` (`⌘F` en macOS, `C-s` en Emacs) | Poner el foco en el campo de búsqueda del Mapa |
| `F3` / `Shift+F3` | Ir a la coincidencia siguiente / anterior de la búsqueda |
| `/` | Poner el foco en el filtro de la columna actual; `Enter` ahí vuelve al mapa en la primera coincidencia |
| `Ctrl+0` (`⌘0` en macOS) | Ajustar todo el mapa |
| `F2` | Cambiar el nombre del archivo o la carpeta seleccionados |
| `Delete` | Eliminar la selección, como en el árbol |
| Tecla de menú o `Shift+F10` | Abrir el menú contextual de la fila seleccionada, con Vista previa, Estructura, Notas personales, Dependencias, Cerrar columna y Cerrar las otras ramas |
| `Alt`+flechas / `Alt`+`Shift`+flechas | En una tarjeta con el foco: moverla / cambiar su tamaño |
| `Ctrl+F` (`⌘F` en macOS, `C-s` en Emacs) | En una tarjeta con el foco: buscar en la tarjeta; `Enter` / `Shift+Enter` o `F3` / `Shift+F3` recorren las coincidencias |
| `Alt+Page Up` / `Alt+Page Down` | En una tarjeta de declaración: mostrar la declaración anterior / siguiente del archivo. En una tarjeta de archivo: mover el cursor a la declaración anterior / siguiente |
| `Ctrl+Right` / `Ctrl+Left` (`⌘` en macOS) | Mientras se reproduce un recorrido: la parada siguiente / anterior |
| Tecla de menú o `Shift+F10` | En una tarjeta con el foco: abrir su menú en el cursor (consulta [Leer código en una tarjeta](/docs/project-map-code#reading-code-in-a-card)) |
| `Alt+7` (mapas de teclado Emacs e IntelliJ; `⌘7` en IntelliJ en macOS) | En una tarjeta con el foco: abrir su columna Estructura y entrar en ella, o volver a la tarjeta |
| `F12` / `Shift+F12` (mapas de teclado CUA y VS Code) | En una tarjeta con el foco, o en la fila de una declaración: Ir a la definición / Buscar usos, respondidos como tarjetas en el Mapa |
| `Ctrl+Shift`+flechas | Llevar el teclado a la tarjeta más cercana en esa dirección, desde una tarjeta o desde la fila seleccionada |
| Tecla de Archivos recientes (`Ctrl+E` en IntelliJ, `Ctrl+R` en VS Code) | Cambiar a otra tarjeta abierta por su nombre |
| `F7` / `Shift+F7` | El cambio siguiente / anterior en la tarjeta Cambios |
| `Escape` | En una tarjeta: cierra su barra de búsqueda y luego la tarjeta. En el mapa: termina un recorrido en reproducción, cierra las tarjetas abiertas (no las fijadas), luego borra la búsqueda (tu posición se mantiene; `Alt+Left` vuelve a antes de ella) y luego vuelve a la ventana del editor |

Estas teclas llegan al mapa en todos los mapas de teclado mientras tiene el foco, incluidas las
combinaciones que un mapa de teclado asigna a otra cosa, como `Ctrl+N` o `Ctrl+0`. `Tab`
solo se mueve entre los controles que puedes ver.

**Cada fila y cada botón del Mapa es un comando.** Las opciones y los elementos del menú ⋯,
los filtros y **Limpiar**, la barra de zoom, las flechas y la lista de los resultados de búsqueda,
el Mostrar ocultos, el candado y el cierre de una columna, las filas de los menús de una fila, de una
declaración y de una tarjeta, los botones, la barra de búsqueda y el margen de una tarjeta, y las
barras y los menús de las tarjetas Cambios, Historial, Dependencias, Métricas de código y Grafo de
símbolos tienen cada uno un comando *Mapa del proyecto:* (`projectMap.toggleFollowDebugger`,
`projectMap.showSymbolGraph`, `projectMap.cardPin`, …).

- Ejecútalos desde la paleta de comandos, o asígnales teclas en Ajustes →
  Mapas de teclado; una fila de menú muestra su tecla.
- Cada uno actúa sobre aquello en lo que está el teclado del Mapa: la fila seleccionada, la tarjeta, el
  lugar dentro de una tarjeta.
- Las vistas de trabajo, los recorridos, los lugares de la ruta de navegación y las tarjetas abiertas se eligen
  de una lista (`projectMap.showWorkingSet`, `projectMap.playTrail`,
  `projectMap.breadcrumb`, `projectMap.switchCard`).
- Donde la fila o el botón no harían nada, la línea de estado del Mapa dice por qué.

## La ventana del Mapa

Haz clic en **Mapa** junto al campo de búsqueda de la ventana de herramientas Proyecto, pulsa
`Alt+Shift+1` (`⇧⌘1` en macOS, `C-c o m` en Emacs) o ejecuta *Proyecto:
Abrir / cerrar la ventana del mapa del proyecto* (`project.toggleMapView`) para abrirla; si ya está
abierta, pasa al frente. La tecla y el comando funcionan incluso con la ventana de herramientas
Proyecto cerrada, y cierran la ventana del Mapa cuando es la ventana
en uso.

![La ventana del Mapa del proyecto: columnas para las carpetas debug, java y src, una columna titulada main / java / com / example / shelf para una cadena de carpetas con un solo hijo con Shelf.java seleccionado, la columna Estructura del archivo y una columna que enumera el record, el campo, el constructor y los métodos de la clase Shelf](/screenshots/docs/project-map.png "El Mapa del proyecto sigue al archivo abierto: una columna por carpeta, las carpetas con un solo hijo encadenadas en una columna y la estructura del archivo a continuación.")

- **Una ventana propia.** La ventana del Mapa se puede redimensionar y puede estar junto a la ventana
  del editor o en otra pantalla. No se queda por encima de la ventana del editor:
  abrir un archivo desde el Mapa trae al frente la ventana del editor. Se cierra con
  su ventana del editor o su proyecto.
- **Se recuerda.** Si la ventana estaba abierta, dónde y si estaba
  maximizada se recuerda por espacio de trabajo, así que un espacio de trabajo que tenía el Mapa
  abierto la última vez lo vuelve a abrir, incluso con la ventana de herramientas Proyecto cerrada.
- **Sin un proyecto**, el Mapa se queda en la carpeta sobre la que lo abriste mientras
  abres archivos y cambias de pestaña; ciérralo y vuelve a abrirlo para mapear la carpeta de la pestaña
  actual.
- **Su propia línea de estado.** Todo lo que el Mapa tiene que decirte aparece en la
  línea de estado bajo el mapa, no en la ventana del editor: una carpeta que no puede leer,
  el límite de filas, lo que encontró la búsqueda y el resultado de un movimiento, un deshacer o
  una eliminación.
- **Ayuda.** El botón **?** enumera todos los gestos del ratón y todas las teclas, incluidas las tarjetas,
  las notas, la búsqueda y cómo averiguar dónde estás, en tu idioma.
- **Los lectores de pantalla** leen las filas en pantalla como un árbol, y la fila seleccionada tiene
  el foco del lector. Anuncian sus estados, la carpeta en la que está, su posición
  entre las filas visibles y, durante una búsqueda, qué coincidencia es («coincidencia 2 de
  14»).

## Columnas

El mapa muestra el proyecto como columnas al estilo Miller: seleccionar una carpeta muestra
sus hijos en la columna siguiente, y varias ramas abiertas quedan una junto a otra
sin mezclarse.

La primera columna enumera los archivos y las carpetas propios del proyecto bajo el
nombre del proyecto. Haz clic en ese título (o en la primera miga de la ruta de navegación) para seleccionar la carpeta del proyecto,
y haz clic derecho en él para ver el menú de la carpeta.

Una cadena de carpetas con un solo hijo, como `src/main/java/com/acme` en un proyecto
Java, se abre con un clic y se muestra como **una sola columna** titulada
`src / main / java / com / acme`; cada carpeta de la cadena sigue estando en la
ruta de navegación.

- **Haz clic en un archivo** para abrirlo en una pestaña del editor. Si prefieres seleccionar archivos
  con un clic y abrirlos con un doble clic o con `Enter`, desactiva **Un clic
  abre los archivos** en el menú ⋯.
- **Haz clic en una carpeta** para seleccionarla y mostrar su columna; hacer clic en una carpeta que
  ya está abierta la selecciona y trae su columna a la vista. El **cheurón** de una carpeta
  la expande o la contrae, y la **×** de una columna cierra esa rama
  (toda una cadena de carpetas a la vez).
- ⋯ → **Contraer todo** reduce el mapa al camino en el que estás: cierra
  todas las columnas menos la primera y las que llevan a la selección, junto con las
  tarjetas abiertas desde ellas. **Cerrar las otras ramas** de una fila conserva solo el camino hasta
  esa fila.
- ⋯ → **Dirección** establece la dirección: de izquierda a derecha (la predeterminada), de derecha a izquierda,
  de arriba abajo o de abajo arriba. La dirección de los conectores y la navegación con las teclas de flecha
  cambian a la vez, y la dirección se recuerda por espacio de trabajo.
- Arrastra el encabezado de una columna para recolocarla y usa su candado para evitar movimientos
  accidentales. El candado solo se muestra mientras usas esa columna (el puntero está sobre
  ella o el teclado está en ella) o una vez bloqueada.
- Las columnas se dimensionan según el nombre cargado más largo, hasta un límite. Un nombre más largo
  se acorta donde difiere de sus vecinos, conservando su
  extensión, para que los nombres parecidos se distingan; la información emergente muestra el nombre completo.
- Los archivos y carpetas ignorados, de dependencias (`node_modules`), de terceros y generados
  se **dibujan atenuados**, y su información emergente dice por qué. ⋯ → **Ocultar lo ignorado y
  lo generado** los quita del mapa.
- Haz clic en el **icono de estructura** de un archivo, justo antes del ojo, para abrir una columna con
  sus clases, métodos o encabezados. Consulta [Estructura del archivo](/docs/project-map-code#file-structure).

Los archivos ocultos (con punto) siguen **Ajustes → Espacio de trabajo → Mostrar archivos ocultos en el
árbol del proyecto**, que está activado de forma predeterminada: `.github/`, `.editorconfig`,
`.gitignore` y `.env` son archivos del proyecto. El `.git` propio del repositorio nunca se
muestra, con el ajuste activado o desactivado. La casilla **Mostrar ocultos** de una columna
anula el ajuste solo para esa carpeta.

### Desplazamiento y zoom

- Arrastra en cualquier sitio para desplazarte, incluso desde una fila, y usa la rueda del ratón para hacer zoom
  alrededor del puntero; `Shift` o `Alt` con la rueda desplazan en lugar de hacer zoom.
- **Ajustar**, **Centrar la selección** y **Restablecer** recolocan la disposición. El zoom va
  del 15 % al 225 %, así que Ajustar puede mostrar incluso un mapa grande.
- Por debajo del 60 %, las columnas se convierten en **bloques con nombre**: cada fila es una barra, las coincidencias
  van en el color de acento, y cada columna lleva su título, cuántos
  elementos enumera y cuántos coinciden.
- Se puede hacer clic en el resumen de la esquina o arrastrarlo; se queda en el mapa y
  se oculta en las ventanas pequeñas. Cuando la barra de zoom o el resumen tapan una fila
  bajo el puntero, se atenúa y deja pasar el puntero hasta esa fila.

### Filtros

Filtra globalmente por estado abierto, sin guardar, con cambios en Git, con marcador, con Notas personales,
**Problemas** o **TODOs**, y por tipo de archivo. Las coincidencias y las carpetas que las contienen
siguen destacadas mientras todo lo demás se atenúa (aunque sigue siendo legible), o desaparece con
**Ocultar el resto**. El chip de Git incluye los archivos de dentro de una carpeta nueva sin
seguimiento. **Limpiar** desactiva los filtros y borra la búsqueda. Además, cada columna que no es la raíz
tiene un filtro difuso por nombre y una casilla **Mostrar ocultos**.

**Ocultar el resto**, una casilla de la fila de filtros, quita del mapa las filas con las que un filtro
no coincide en lugar de atenuarlas, así que solo quedan las coincidencias y las
carpetas que llevan a ellas. Sin ningún filtro activo no hace nada.

- Las filas ocultas siempre se cuentan: junto a la casilla aparece una insignia ámbar **N filas ocultas**,
  y el recuento del encabezado de cada columna dice *mostradas/total* (por
  ejemplo, `1/5`).
- Una línea en cursiva *N ocultas* aparece bajo las filas de la columna, o en su fila vacía
  cuando no queda nada en la columna.
- Las filas **+N más…** y **Carpeta vacía** se quedan, y las columnas abiertas de una carpeta oculta
  desaparecen con ella.
- Desmarca la casilla para recuperar las filas atenuadas. La elección se recuerda por
  espacio de trabajo.

### El menú de opciones

El **menú de opciones (⋯)** contiene, en tres grupos:

- las opciones **Mantener el zoom actual**, **Enfocar la columna nueva**, **Un clic abre
  los archivos**, **Compactar cadenas de carpetas**, **Filas compactas**, **Ocultar lo ignorado y
  lo generado**, **Mostrar cambios recientes**, **Mostrar dependencias de la selección**,
  **Seguir al depurador**, **Mostrar los llamadores como tarjetas**, **Apartar tarjetas**, **Ocultar todas las
  notas personales abiertas**, **Seleccionar siempre el archivo abierto**, **Dirección ▸** y **Máximo de tarjetas abiertas ▸**;
- **Mostrar el archivo activo**, **Resumen del proyecto**, **Dependencias del proyecto**,
  **Métricas de código del proyecto**, **Revisar cambios**, **Tarjetas abiertas**, **Ordenar tarjetas**,
  **Reunir tarjetas**, **Contraer todo**, **Vistas de trabajo ▸** y **Recorridos ▸**;
- **Imprimir…**, **PDF…** y **Exportar ▸**.

Mantener el zoom actual, Enfocar la columna nueva, Un clic abre los archivos, Compactar cadenas de
carpetas, Seguir al depurador, Mostrar los llamadores como tarjetas y Apartar tarjetas están activadas de forma predeterminada; todas las opciones de activar o desactivar salvo
Ocultar todas las notas personales abiertas se recuerdan por espacio de trabajo.

Con Mantener el zoom actual y Enfocar la columna nueva, abrir una carpeta conserva la
escala actual y trae su nueva columna a la vista, y una tarjeta nueva se centra en
la ventana. Desactivar la conservación del zoom restablece el ajuste al contenido cuando el mapa
se amplía.

**Filas compactas** muestra más filas en pantalla; entonces cada columna muestra su filtro,
Mostrar ocultos y el candado solo mientras el puntero está sobre ella, contiene la selección
o alguno de ellos está activado.

### Menús de fila

Haz clic derecho en un nodo para ver **Vista previa**, **Mostrar estructura**, **Notas personales**,
**Cerrar columna** y **Cerrar las otras ramas**, y luego las mismas acciones de Nuevo, Maven, cambiar nombre,
eliminar, mostrar, terminal, Historial local y Git que hay en el árbol.

- El menú de un archivo añade **Prueba / sujeto relacionado**, y el de una carpeta añade **Buscar en la
  carpeta…** y Git ▸ **Mostrar historial de Git** (consulta
  [Seguir el código](/docs/project-map-code#following-the-code)).
- Un archivo o una carpeta también tienen **Copiar enlace permanente**; una carpeta o un archivo de código fuente,
  **Dependencias**; una carpeta, **Métricas de código**; y un archivo o una carpeta con cambios,
  **Mostrar cambios** (consulta [Dependencias y métricas de código](/docs/project-map-review#dependencies-and-code-metrics)
  y [Revisar cambios](/docs/project-map-review#reviewing-changes)).
- Cambiar nombre, Nueva carpeta, Eliminar, Deshacer movimiento y Mostrar se quedan en la ventana del Mapa y
  preguntan ahí; una carpeta o un archivo creados desde el Mapa se muestran y se seleccionan en él.
  Las demás acciones traen al frente la ventana del editor.

## Tarjetas de vista previa

Haz clic en el **ojo** de un archivo (o selecciónalo y pulsa `Shift+Enter`) para obtener una tarjeta de vista previa
de solo lectura que se puede mover y redimensionar, con resaltado de sintaxis y en la fuente del editor;
haz clic otra vez en el ojo, o vuelve a pulsar `Shift+Enter`, para cerrarla.

- La vista previa usa el texto del búfer sin guardar cuando lo hay, lo indica y sigue
  las ediciones posteriores. **Abrir** la convierte en una pestaña normal del editor.
- Una tarjeta de código se abre después de la cabecera de licencia del archivo.
- La insignia de Notas personales de un archivo abre su tarjeta de vista previa con las notas pegadas
  al lado (consulta [Notas en las tarjetas](/docs/project-map-review#notes-on-cards)). La insignia de una carpeta abre una
  tarjeta de notas editable para la carpeta.

![Una tarjeta de vista previa de solo lectura de Shelf.java en el Mapa del proyecto, abierta a continuación de la columna del archivo y unida a su fila por un conector, que muestra Java con resaltado de sintaxis, con el último cambio del archivo y los botones de la tarjeta en su encabezado](/screenshots/docs/project-map-card.png "Una tarjeta de vista previa se abre en la dirección del mapa, a continuación de la columna del archivo.")

Las tarjetas sirven para echar un vistazo junto al mapa; **Abrir** lleva el archivo al editor
para leerlo y editarlo. El candado de una tarjeta lo dice: *Vista previa: solo lectura; ábrala para
editar*.

### Dónde se abre una tarjeta

Una tarjeta, de código o de notas, se abre igual que una columna nueva: a continuación de la columna de su fila
en la dirección del mapa (a la derecha cuando el mapa va de izquierda a derecha, debajo
cuando va hacia abajo, etc.), a la altura de su fila, y después de cualquier columna o tarjeta
que ya esté abierta ahí.

- Una segunda tarjeta abierta desde una fila de la misma columna se alinea con la primera:
  con el mismo borde izquierdo y debajo cuando el mapa va hacia los lados, con el mismo
  borde superior y al lado cuando va hacia arriba o hacia abajo.
- Después, el mapa se desplaza para poner la tarjeta en el centro de la ventana, con su fila
  todavía a la vista. Esto sigue a **Enfocar la columna nueva** del menú de opciones (⋯), igual que
  las columnas.
- Con Enfocar la columna nueva desactivada, el mapa nunca se desplaza por una tarjeta: la tarjeta se abre a continuación de
  su columna cuando hay sitio en la ventana y, si no, junto a la
  columna, a la altura de su fila, sin tapar las carpetas que llevan al
  archivo, el lugar donde se abrirá su siguiente columna, la barra de zoom ni el
  resumen.
- Una tarjeta de declaración abierta desde la columna Estructura de una tarjeta se abre a su derecha,
  a la altura de su fila, y una abierta desde la columna Estructura del mapa se abre a continuación
  de esa columna.
- **Mover a un espacio libre** del menú de una tarjeta vuelve a colocarla.
- **Las tarjetas se apartan unas de otras.** Cuando se abre una tarjeta de código, o la
  arrastras, la redimensionas o la mueves con las teclas, las tarjetas que tapa se apartan
  en sentido transversal al flujo del mapa (hacia abajo o hacia arriba cuando va de lado a lado, a la derecha o a la izquierda cuando
  va hacia abajo o hacia arriba) y, a su vez, empujan a las tarjetas que tapan entonces. La tarjeta que
  moviste se queda donde la pusiste. Una tarjeta que quedaría empujada por encima del borde superior del mapa
  (o más allá de su borde izquierdo) va hacia el otro lado, para que su barra de título siga
  al alcance. Desactívalo con ⋯ → **Apartar tarjetas**;
  las tarjetas recuperadas de una vista de trabajo o de la última sesión nunca empujan.
- ⋯ → **Ordenar tarjetas** mueve las tarjetas que se tapan unas a otras hasta que ninguna lo hace.
  Cada una se mueve en sentido transversal al flujo del mapa (hacia abajo cuando va de lado a lado, a la derecha cuando
  va hacia abajo o hacia arriba), hasta pasar la tarjeta que tapaba, con su columna Estructura y sus
  notas; las tarjetas que no tapan nada se quedan donde están.
- ⋯ → **Reunir tarjetas** coloca todas las tarjetas abiertas en filas dentro de la ventana, las usadas más
  recientemente primero, sin tapar la barra de zoom ni el resumen: una forma rápida de recuperar
  las tarjetas que se quedaron atrás al desplazarte. Las filas que no caben siguen más abajo.

### Moverse entre tarjetas

Las tarjetas de vista previa y de notas están en el mapa igual que las columnas: al desplazarte se mueven con él,
el zoom las escala junto con las columnas que las rodean, y puedes arrastrar una tarjeta más allá
del borde de la ventana y volver a ella desplazándote más tarde.

- El resumen marca todas las tarjetas abiertas, y ⋯ → **Tarjetas abiertas** las enumera, las
  usadas más recientemente primero; haz clic en una marca o elige una para traer esa tarjeta
  a la vista con el teclado en ella.
- **Cambiar de tarjeta…**, la primera de ese menú, o la tecla de Archivos recientes pulsada en el Mapa
  (`Ctrl+E` en el mapa de teclado IntelliJ, `Ctrl+R` en el de VS Code), enumera las tarjetas abiertas
  por nombre, empezando por aquella en la que estabas antes: escribe para filtrar y `Enter` para
  ir allí.
- `Ctrl+Shift`+teclas de flecha llevan el teclado a la tarjeta más cercana en esa
  dirección, desde una tarjeta o desde la fila seleccionada del mapa; el mapa solo se mueve
  cuando esa tarjeta está parcialmente fuera de la vista.
- Con una tarjeta con el foco, `Alt`+teclas de flecha la mueven y `Alt`+`Shift`+teclas de flecha
  cambian su tamaño. La esquina de redimensionar de una tarjeta se queda bajo el puntero con cualquier zoom.
- Las tarjetas, la barra de zoom y el resumen nunca se tapan entre sí. Además, cada tarjeta
  mantiene un conector vivo con su fila de origen.

### Qué muestra una tarjeta

- Las vistas previas de imágenes admiten los formatos de mapa de bits habituales.
- La tarjeta de un archivo binario muestra su tamaño, su tipo y su fecha con **Mostrar en el explorador de
  archivos** en lugar de sus bytes.
- Un archivo muy largo se colorea en sus primeras líneas, y la tarjeta dice
  cuántas. Una tarjeta recortada en su límite de visualización dice cuánto muestra (*Mostrando las líneas
  1–7.515 de 9.135*) y termina en una línea, *La vista previa termina aquí; Abrir para leer el
  resto*, que abre el archivo cuando haces clic en ella.
- Los botones **−** y **+** propios de una tarjeta de texto o de imagen ajustan el tamaño de su contenido por encima del
  zoom del mapa, para que una tarjeta siga siendo legible cuando el mapa está alejado.

Como máximo hay **ocho tarjetas** abiertas a la vez de forma predeterminada, contando juntas las de vista previa y las de notas;
abrir una más reemplaza la usada hace más tiempo que no esté
fijada. ⋯ → **Máximo de tarjetas abiertas ▸** elige otro límite (6, 8, 12, 16 o 24),
que se recuerda por espacio de trabajo; **Mapa del proyecto: Más tarjetas abiertas** y **Menos tarjetas
abiertas** pasan de uno a otro. Bajarlo cierra las tarjetas no fijadas usadas hace más tiempo
que superan el nuevo límite. Una pregunta respondida como tarjetas (Buscar usos, llamadores…)
abre dos menos que el límite, seis de forma predeterminada. Cada tarjeta de código abierta es un
editor vivo propio, de unos 2,3 MB de memoria, así que un límite más alto cuesta memoria, no
velocidad. Las tarjetas Resumen, Cambios, Historial, Dependencias, Métricas de código, Grafo de símbolos
y Documentación son una de cada tipo y no cuentan para el límite.

- **Fija** una tarjeta desde su barra de título, o con **Tarjeta** ▸ **Fijar tarjeta** en su menú, para mantenerla
  abierta hasta que la cierres con su propia **×**: nunca se cierra para hacer
  sitio, y cerrar su carpeta, **Contraer todo**, **Cerrar las otras ramas**,
  `Escape` en el mapa o un recorrido que avanza la dejan abierta. Cuando todas las tarjetas
  están fijadas, se rechaza una tarjeta nueva, y la línea de estado te pide que desfijes una.
- **Busca en una tarjeta** con `Ctrl+F` (`⌘F` en macOS, `C-s` en Emacs) mientras la
  tarjeta tiene el teclado, o con **Buscar en la tarjeta…** en su menú. Se abre una barra de búsqueda
  bajo la barra de título con *k de N*, anterior y siguiente, y **Aa** para distinguir mayúsculas
  y minúsculas. Se resaltan todas las coincidencias, la actual con más intensidad. `Enter` y
  `Shift+Enter` (o `F3` y `Shift+F3`) recorren las coincidencias. `Escape`
  cierra la barra de búsqueda con la coincidencia todavía seleccionada; un segundo `Escape` cierra
  la tarjeta.
- **Quién lo cambió por última vez.** En un proyecto Git, la línea de estado de una tarjeta termina con el
  último cambio de su archivo, o de las líneas de una tarjeta de declaración: *Último cambio: Ada,
  hace 3 días*. Pasa el puntero por encima para ver el asunto del commit. **Anotar**, en el submenú
  **Git** ▸ del menú de la tarjeta junto a **Mostrar historial de Git del archivo**, abre el archivo con
  [anotaciones de blame](/docs/git#blame).

## Buscar en el mapa

La ventana del Mapa tiene su propio campo de búsqueda, **Buscar en el mapa…**, en la parte superior (el
campo de la ventana de herramientas Proyecto solo filtra el árbol). `Ctrl+F` (`⌘F` en macOS,
`C-s` en Emacs) en la ventana del Mapa salta a él. La búsqueda abarca **todo el
proyecto**, hasta 200.000 archivos y 64 niveles de profundidad, y responde mientras escribes.

- Escribe un **nombre** para encontrar archivos y carpetas. Una carpeta que coincide se selecciona y se
  abre.
- Escribe parte de una **ruta**, como `core/v1/types.go` o `cmd/kube-scheduler`,
  para acotar un nombre de archivo común; varias palabras deben coincidir todas con la ruta. Termina
  la consulta con `/` para encontrar solo carpetas.
- Empieza con **`#`** para encontrar solo archivos, o con **`@`** para encontrar declaraciones
  (`@NewScheduler`), como en [Buscar en todas partes](/docs/navigation#search-everywhere).
  Una declaración se muestra en la columna Estructura de su archivo.
- Empieza con **`%`** para encontrar **texto dentro de los archivos** (`%needle`) en lugar de en sus
  nombres. Los archivos que lo contienen destacan en el mapa, y cada paso por
  las líneas encontradas abre la tarjeta de la declaración que contiene la línea, con
  el texto seleccionado. El paso siguiente reemplaza esa tarjeta salvo que la conserves con
  `Ctrl+Enter`, la muevas o la fijes. Buscar en archivos (`search.inFiles`) pulsado en
  la ventana del Mapa inicia la misma búsqueda, y **Buscar en la carpeta…** sobre una carpeta del
  Mapa la inicia limitada a esa carpeta; la línea de estado nombra la carpeta
  en la que se buscó.

La mejor coincidencia va primero: el nombre exacto, luego las palabras completas y luego las coincidencias
parciales; un nombre con las mayúsculas y minúsculas que escribiste; el código fuente antes que las pruebas, los fixtures, los recursos
y la documentación; tu código antes que el código de terceros; y un `README.md` de nivel superior antes que los
anidados. Una consulta de un solo carácter solo filtra lo que ya está en el mapa;
escribe al menos dos caracteres para buscar en todo el proyecto. La consulta también
coincide con las declaraciones de las columnas Estructura abiertas.

Mientras una consulta busca, una **franja de resultados** bajo el campo de búsqueda cuenta las
coincidencias (*3 de 49*), con botones de anterior y siguiente y una lista desplegable de todas
las coincidencias y su carpeta; las carpetas y las declaraciones van marcadas.

| Tecla (en el campo de búsqueda) | Resultado |
| --- | --- |
| `Enter` / `Shift+Enter` | Ir a la coincidencia siguiente / anterior (ambas dan la vuelta) |
| `F3` / `Shift+F3` | Lo mismo, también en el mapa |
| `Ctrl+Enter` (`⌘Enter` en macOS) | Abrir la coincidencia actual: un archivo en el editor, una declaración en su tarjeta |

Los límites mantienen legible una búsqueda amplia:

- La búsqueda conserva las 2.000 mejores coincidencias y abre solo las carpetas de las **30
  mejores**, para que una búsqueda amplia no convierta el mapa en una torre de columnas;
  ir a una coincidencia posterior abre sus carpetas.
- Durante una búsqueda, la fila **+N más** de una columna dice **+N sin coincidencia**, para que ninguna
  coincidencia quede escondida detrás.
- La línea de estado dice cuándo coincidieron más de las que se conservaron y cuándo la búsqueda
  no llegó a todo el proyecto (enumera hasta 200.000 archivos, 64 niveles de
  profundidad), y entonces la franja dice *parcial*.
- Cuando nada coincide, **Ningún archivo coincide** nombra tu consulta. Mientras **Excluir de la búsqueda
  los archivos y carpetas de .gitignore** (Ajustes → Búsqueda) está activado, los archivos ignorados
  no se buscan, y Ningún archivo coincide lo indica.
- En un [proyecto SSH](/docs/remote), el host enumera los archivos del proyecto con un solo
  comando.

**Borrar la búsqueda conserva tu posición.** Pulsa `Escape`, la **×** del campo o
**Limpiar**: la fila a la que te llevó la búsqueda sigue seleccionada, con las carpetas que
llevan a ella y las que abriste durante la búsqueda todavía abiertas. **Atrás** vuelve a
donde estabas antes de buscar.

## Orientarse

**Atrás** y **Adelante** (`Alt+Left` / `Alt+Right`) recorren los **lugares**
que visitaste: archivos que abriste o previsualizaste, donde aterrizó una búsqueda, lo que mostraste,
saltos de la ruta de navegación y filas en las que hiciste clic, y las tarjetas por las que
[seguiste el código](/docs/project-map-code#following-the-code), en el orden en que las
visitaste.

- Una serie de pulsaciones de flecha es un solo paso, así que Atrás vuelve a donde empezó la serie.
- El mismo historial responde a los botones, a `Alt+Left` / `Alt+Right` en el mapa
  y a Atrás y Adelante de tu mapa de teclado (`nav.back`, `nav.forward`) pulsados en cualquier parte
  de la ventana del Mapa, incluida una tarjeta; nunca mueven el editor.
- Una tarjeta vuelve con el cursor donde lo dejaste, y una que hayas cerrado
  desde entonces se vuelve a abrir en esa línea.
- Haz clic derecho en cualquiera de los dos botones, o ejecuta *Mapa del proyecto: Historial…*
  (`projectMap.history`), para ver la lista de lugares; el lugar de una tarjeta dice en qué
  línea estaba.

*Mapa del proyecto: Mostrar el archivo activo* (`projectMap.revealActiveFile`; `Alt+F1`,
`C-c o r` en Emacs) abre la ventana del Mapa, o la trae al frente, y selecciona el
archivo que estás editando.

- El botón de la **mira** que hay después de la ruta de navegación y ⋯ → **Mostrar el archivo activo**
  hacen lo mismo, y **mostrar en el mapa** en
  [Buscar en todas partes](/docs/navigation#search-everywhere) lo hace para el
  archivo resaltado.
- Para encontrar cualquier otro archivo en el Mapa, haz clic derecho en su pestaña del editor, o en el archivo en
  el árbol Proyecto, y elige **Mostrar en el mapa**.
- Activa **Seleccionar siempre el archivo abierto** en el menú ⋯ para que el Mapa siga
  cada archivo que abres. Un Mapa abierto sin nada seleccionado empieza en el archivo
  actual.

Una fila mostrada, como el aterrizaje de una búsqueda o un paso de Atrás, se muestra a un tercio
de la altura con las carpetas que llevan a ella (alejando el zoom hasta no menos del 70 % cuando
así se ve más), y parpadea brevemente (no cuando el ajuste del sistema de movimiento reducido
está activado).

En una columna, **escribe las primeras letras de un nombre** para saltar a él; una pausa de un segundo
vuelve a empezar, y la misma letra otra vez pasa a la siguiente fila con esa
inicial. `Home` y `End` van a la primera y a la última fila de la columna.

### Resumen del proyecto

La primera vez que el Mapa muestra una carpeta en una sesión (no de nuevo cuando cierras la
ventana y la abres más tarde en la misma sesión), una tarjeta **Resumen del proyecto** muestra
su README, su sistema de compilación y sus módulos, los lenguajes, las carpetas de nivel superior con su
número de archivos, los puntos de entrada probables y dónde están las pruebas y la documentación. Haz clic en cualquiera de
ellos para verlo en el mapa.

- Se abre antes de la columna propia del proyecto, en la dirección del mapa (a su izquierda,
  a su derecha, encima o debajo), y el mapa se aparta lo justo para hacerle
  sitio.
- Sus botones **−** y **+** hacen su texto más pequeño o más grande, como los de una tarjeta de archivo, y
  el siguiente resumen se abre con el mismo tamaño.
- Vuelve a abrirlo desde ⋯ → **Resumen del proyecto**; no cuenta para las ocho
  tarjetas.

Las carpetas de módulo llevan una pequeña insignia de paquete, y la información emergente de una carpeta da su
ruta relativa al proyecto y cuántas carpetas y archivos contiene.

### Qué recuerda el Mapa

**El Mapa recuerda tu exploración** de un proyecto local entre reinicios: las
carpetas que abriste, la fila seleccionada, Atrás y Adelante, el zoom y el desplazamiento, y las
tarjetas de código que tenías abiertas, con su posición, su tamaño, su columna Estructura, su cursor y su
posición de desplazamiento. Las respuestas pedidas desde una tarjeta (referencias, llamadores, una
definición y el resto) vuelven con sus aristas y su lista **+N más**,
sin volver a preguntar al servidor de lenguaje.

Todo esto se guarda unos instantes después de cambiar, así que también sobrevive a un fallo. Vuelve
la primera vez que el Mapa muestra de nuevo esa carpeta; lo que se haya eliminado
entretanto se descarta. Las tarjetas de notas no se conservan. Para conservar una vista a la que quieres volver
a propósito, guárdala como [vista de trabajo](/docs/project-map-review#working-sets).

## Más sobre el Mapa del proyecto

- [Mapa del proyecto: leer código](/docs/project-map-code): la estructura de un archivo en el mapa, leer código en tarjetas, seguir definiciones, llamadores y pruebas, jerarquías, problemas y el depurador.
- [Mapa del proyecto: notas, cambios y recorridos](/docs/project-map-review): notas en las tarjetas, cambios recientes y responsables, revisar cambios, dependencias y métricas, vistas de trabajo, recorridos, carpetas grandes y exportar el mapa.

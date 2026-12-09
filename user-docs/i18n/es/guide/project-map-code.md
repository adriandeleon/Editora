---
title: "Mapa del proyecto: leer código"
description: "La estructura de un archivo en el mapa, leer código en tarjetas, seguir definiciones, llamadores y pruebas, jerarquías, problemas y el depurador."
source: 0c5e8092f569
---

Parte del [Mapa del proyecto](/docs/project-map): lo que el mapa muestra dentro de un archivo y las tarjetas que leen y siguen su código.

## Estructura del archivo

Un archivo cuyo lenguaje puede esquematizar la ventana de herramientas **Estructura** (Java, Python,
JavaScript y TypeScript, Go, Kotlin, encabezados de Markdown, Typst, peticiones
`.http`, Clojure, YAML, Dockerfiles, Makefiles, poms de Maven y más) tiene un
**icono de estructura**, tres líneas escalonadas, justo antes de su ojo. Haz clic en él para abrir una
**columna de estructura** junto al archivo: sus declaraciones, en el orden en que están
escritas, tal como las enumera la ventana de herramientas Estructura.

- Una declaración que contiene otras, como los miembros de una clase o las
  subsecciones de un encabezado, tiene su propio cheurón y abre otra columna, como una carpeta.
- Un archivo con una sola clase de nivel superior abre directamente los miembros de esa clase.
- Haz clic otra vez en el icono, o en la **×** de la columna, para cerrarla.

**Haz clic en una declaración** para abrir una tarjeta de vista previa de **solo sus líneas**: su bloque,
con el comentario de documentación y las anotaciones escritos encima. Sus números de línea son los
del propio archivo, en el ámbar que usa el editor para un archivo acotado, y el título de la
tarjeta nombra la declaración con los tipos de sus parámetros, por ejemplo
*App.java › add(int, int)*, para que las sobrecargas se distingan con facilidad. En la tarjeta:

- **Abrir** abre el archivo acotado al bloque de la declaración.
- **Abrir acotado**, en el menú contextual de la tarjeta, hace lo mismo, como lo hace el botón
  [Restringir al bloque](/docs/editing#the-emacs-editing-model) de la ventana de
  herramientas Estructura.

El menú contextual propio de la fila de una declaración tiene **Vista previa**, **Abrir en la
declaración** y **Abrir acotado**; luego las preguntas del Mapa sobre ella (Mostrar
referencias, llamadores, llamados, implementaciones, supertipos o subtipos como tarjetas,
Ir a la definición del tipo, Ir al supermétodo, **Mostrar jerarquía de llamadas**, **Mostrar jerarquía
de tipos** y **Grafo de símbolos**, consulta [Seguir el código](#following-the-code));
**En el editor** ▸; y **Prueba / sujeto relacionado**, **Historial de la declaración** y
**Mostrar historial de Git del archivo**.

**Recuentos de usos.** La fila de un método, una clase o un campo, en las columnas Estructura del Mapa
y en la de una tarjeta, dice cuántas veces se usa (*12 usos*, *sin usos*), como lo hace la
lente de código del editor. Los recuentos vienen de un servidor de lenguaje que ya está en ejecución
para el archivo (el Mapa nunca inicia uno), y se actualizan un momento después de que
dejas de escribir. Sin servidor, una fila no muestra ningún recuento.

**Marcas de sobrescritura.** Una vez conocido el recuento de una fila, se pregunta al mismo servidor
si el método o el tipo sobrescribe o extiende algo (**↑**) y si
otro lo sobrescribe, implementa o extiende en otro lugar (**↓**), como las marcas del
margen de IntelliJ; las flechas van antes del recuento, y la información emergente de la fila dice
cuál. Ir al supermétodo y Mostrar implementaciones como tarjetas, en el menú de la fila,
van ahí. Solo se pregunta por métodos, funciones y tipos, los 40 primeros de un
archivo.

Los botones **‹ ›** de una tarjeta de declaración, o `Alt+Page Up` / `Alt+Page Down`, muestran
la declaración anterior o siguiente del mismo archivo en la misma tarjeta. **Mostrar en
Estructura**, en el submenú **Tarjeta** ▸ del menú de la tarjeta, selecciona la declaración en
la columna Estructura del archivo, y abre la columna si está cerrada.

Se pueden tener abiertas una junto a otra varias declaraciones de un mismo archivo, dentro del
límite de ocho tarjetas. Las columnas y las tarjetas siguen tus ediciones:

- Una tarjeta sigue a su declaración cuando se mueven líneas por encima de ella o cambia su
  firma. Una tarjeta cuya declaración se eliminó conserva sus últimas líneas y lo
  dice.
- Un archivo abierto en una pestaña se lee a partir de su texto sin guardar, con los
  símbolos del servidor de lenguaje cuando la ventana de herramientas Estructura los tiene.
- Cuando ya hay un servidor de lenguaje en ejecución para el lenguaje de un archivo, las
  columnas Estructura usan su esquema incluso para archivos que no has abierto. El Mapa
  nunca inicia un servidor para esto, y usa su propio esquema cuando no hay ninguno
  en ejecución.
- Un archivo cerrado se vuelve a leer cuando cambia en el disco.

Las columnas Estructura se incluyen cuando se imprime el mapa, y no se
recuerdan cuando Editora se reinicia.

Los esquemas siguen las convenciones propias de cada lenguaje, aquí y en la ventana de herramientas
Estructura:

- Los archivos **Go** se enumeran como los enumera gopls: los métodos por receptor
  (`(*Kubelet).Run`) bajo su tipo, los campos de struct, los métodos de interfaz y las
  constantes, una con tipo bajo su tipo. Las listas de parámetros se muestran como `(…)`.
- Los campos de **Java** se enumeran, y una clase Java o Kotlin cuya cabecera continúa en
  una línea `extends` o `implements` sigue conteniendo sus miembros. Las anotaciones de Kotlin
  no se enumeran como tipos.
- Los **scripts Kotlin de Gradle** (`*.gradle.kts`) enumeran sus bloques `plugins`,
  `dependencies` y de tareas.
- La tarjeta de una clave **YAML** muestra todo su bloque o su lista. Los **Dockerfiles** se
  esquematizan por etapa de compilación, y un objetivo de **Makefile** definido en varias ramas
  se etiqueta por línea e incluye su receta. También se enumeran los miembros de una línea, las reglas CSS y
  una petición `.http` con sus cabeceras y su cuerpo.

Una columna de estructura lee archivos de hasta **4 MB**, así que incluso un archivo de código fuente muy grande
enumera todas sus declaraciones, y una tarjeta de declaración muestra sus propias líneas incluso
más allá del límite de visualización de la tarjeta del archivo completo. Un archivo más grande dice que solo se
esquematizó su comienzo.

### La columna Estructura de una tarjeta

**Una tarjeta de vista previa también tiene una columna Estructura.** Cuando el archivo de la tarjeta se puede
esquematizar, su barra de título tiene un botón **Estructura**, antes de **Notas**. Pega
las declaraciones del archivo junto a la tarjeta como una lista sangrada, coloreada como la
colorea el editor.

La columna pertenece a la tarjeta: funciona incluso cuando la fila del archivo está filtrada
o fuera del mapa, se mueve, hace zoom y se cierra con la tarjeta, y no
cuenta para las ocho tarjetas. Siempre está a la derecha de la tarjeta, para que las
declaraciones continúen la lectura del código; si se abre en una tarjeta cerca del borde derecho, la
tarjeta primero se desplaza a la izquierda para dejarle sitio. Solo es tan ancha como lo necesitan las filas
que puedes ver, de 200 a 360 píxeles, así que un nombre largo dentro de una fila cerrada no
la ensancha; abrir o cerrar una fila la vuelve a ajustar.

- **Haz clic en una declaración**, o pulsa `Enter` sobre ella, para abrirla en una tarjeta
  propia, a la derecha de la columna, a la altura de su fila y conectada a ella. Cuando no hay
  sitio ahí, la tarjeta del archivo se desplaza a la izquierda para hacerlo.
- **Shift-clic** o `Shift+Enter` desplaza la tarjeta del archivo hasta la declaración
  en su lugar y resalta sus líneas.
- Una tarjeta de declaración sigue a la columna Estructura desde la que la abriste por última vez. Si
  la columna Estructura del archivo en el mapa también está abierta, hacer clic en la misma
  declaración ahí mueve su tarjeta junto a esa columna, con su conector desde esa
  fila; hacer clic en ella en la columna de la tarjeta la devuelve. Una tarjeta fijada se queda
  donde está, y solo se mueve su conector.
- Desde el teclado, la tecla de la ventana de herramientas Estructura (`Alt+7` en los mapas de teclado Emacs e
  IntelliJ, `⌘7` en IntelliJ en macOS) o **Tarjeta** ▸ **Mostrar la estructura de esta
  vista previa** en el menú de la tarjeta abre la columna y pone el
  teclado en ella; la misma tecla vuelve a la tarjeta. Las flechas y `C-n`,
  `C-p`, `C-f` y `C-b` se mueven por la columna, su menú contextual es el de la fila de una
  declaración, y `Escape` o su **×** la quitan.

## Leer código en una tarjeta

Una tarjeta de código se lee como el editor. Muestra el resaltado semántico
y las sugerencias insertadas del servidor de lenguaje, y fija las cabeceras de la clase o el método
en el que te has desplazado, como hace el [desplazamiento fijo](/docs/code-navigation#sticky-scroll);
cada uno sigue su ajuste del editor.

- **El margen.** Junto a cada número de línea, una tarjeta muestra el punto de interrupción, el
  marcador y la barra de cambios de Git de la línea, y un **▶** en una prueba JUnit o en un método Java
  `main` que la ejecuta, como lo hace el margen del editor. Cada columna aparece solo
  cuando el archivo tiene algo que mostrar en ella, y una tarjeta de declaración marca las
  líneas propias del archivo.
- **Puntos de interrupción.** Haz clic en la columna de puntos de interrupción para poner o quitar un
  punto de interrupción, esté el archivo abierto en una pestaña o no; una sesión de depuración en curso
  se entera al instante. *Mapa del proyecto: Alternar punto de interrupción en la tarjeta*
  (`projectMap.cardToggleBreakpoint`) y *Ejecutar desde el margen de la tarjeta*
  (`projectMap.cardRun`) hacen lo mismo en la línea del cursor.
- **Problemas.** Mientras hay un servidor de lenguaje en ejecución para el archivo, una tarjeta subraya
  sus errores y advertencias como lo hace el editor, y su línea de estado los cuenta;
  una tarjeta de declaración muestra solo los de su declaración. Deja el ratón sobre el texto
  para ver los problemas que hay ahí y, sobre un nombre, su documentación.
- **Moverse.** Las teclas de tu mapa de teclado mueven el cursor de la tarjeta, nunca el del
  editor. Ir a la línea (`nav.goToLine`) abre una pequeña barra bajo el título de la tarjeta,
  numerada como el archivo numera sus líneas, así que una tarjeta de declaración conserva
  los números de línea de su archivo; el corchete correspondiente e Inicio / Fin de la definición
  también funcionan.
- **Plegado.** Una tarjeta se pliega como el editor, para que quepa más de un archivo: el
  margen tiene los cheurones del editor (▾ abierto, ▸ plegado; haz clic en uno para alternar su
  bloque), y las teclas de Alternar plegado, Plegar, Desplegar, Plegar todo y Desplegar todo de tu mapa de teclado
  actúan sobre la tarjeta (`view.toggleFold`, `view.fold`, `view.unfold`,
  `view.foldAll`, `view.unfoldAll`). **Plegar cuerpos** (el menú de la tarjeta, o Plegar
  todo) pliega los cuerpos —los métodos de una clase, las funciones de un script— y mantiene
  abierta la declaración que los rodea, de modo que lo que queda es la forma del código;
  **Desplegar todo** los vuelve a abrir. Una parada del depurador dentro de un cuerpo plegado abre
  ese pliegue.
- **Saltar.** En una tarjeta de archivo, `Alt+Page Up` / `Alt+Page Down` mueven el cursor
  a la declaración anterior o siguiente. Siguiente problema y Problema anterior
  (`lsp.nextProblem`, `lsp.previousProblem`) recorren los problemas de la tarjeta.
  Cuando el cursor está sobre un nombre, se resaltan sus otros usos en la tarjeta.
- **Copiar.** Las teclas de Copiar y Seleccionar todo de tu mapa de teclado (`M-w` y `C-x h` en
  Emacs, Ctrl+C y Ctrl+A (⌘C, ⌘A) en los demás) funcionan en una tarjeta. **Copiar** en el menú de la tarjeta copia la
  selección, o todo el texto (**Copiar todo**) cuando no hay nada seleccionado.

**El menú contextual de la tarjeta** tiene, en este orden:

- Copiar, Seleccionar todo, **Buscar en la tarjeta…** e **Ir a la línea…**, luego **Plegar
  cuerpos** y **Desplegar todo** cuando el texto de la tarjeta se pliega (una tarjeta de declaración
  pone **Abrir acotado** primero);
- las preguntas sobre el código: **Ir a la definición** y **Mostrar referencias como tarjetas**, un
  submenú **Navegar** ▸ (Ir a la declaración, Ir a la definición del tipo, Mostrar
  implementaciones como tarjetas, Ir al supermétodo), un submenú **Jerarquía** ▸
  (Mostrar llamadores, llamados, supertipos y subtipos como tarjetas, Mostrar jerarquía
  de llamadas, Mostrar jerarquía de tipos y Grafo de símbolos), **Documentación rápida** y
  **En el editor** ▸;
- **Prueba / sujeto relacionado**, **Dependencias**, un submenú **Git** ▸
  (Historial de la declaración, Mostrar historial de Git del archivo, Anotar, Copiar enlace permanente), Añadir
  marcador y Añadir nota;
- un submenú **Tarjeta** ▸ (la columna Estructura de la tarjeta, Declaración anterior y
  Declaración siguiente, Mostrar en Estructura, Fijar tarjeta, Mover a un espacio libre).

Una fila a la que el lenguaje del archivo no puede responder, como Mostrar llamadores en un `pom.xml`,
aparece atenuada, y su información emergente dice por qué.

## Seguir el código

La navegación por el código del editor funciona dentro de las tarjetas del Mapa y responde con tarjetas
junto a ellas, sin salir del Mapa: Ir a la definición (y Vistazo a la definición),
Ir a la declaración, Ir a la definición del tipo, Ir a la implementación, Ir al
supermétodo, Buscar usos, Jerarquía de llamadas y Jerarquía de tipos.

- **Pregunta** escribiendo las teclas de tu mapa de teclado en una tarjeta (`lsp.gotoDefinition`,
  `lsp.findReferences` y el resto), desde el menú de una tarjeta o de la fila de una declaración,
  o con `Ctrl`+clic (`⌘`+clic en macOS) sobre un nombre. Con la fila de una declaración
  seleccionada, las mismas teclas preguntan por esa declaración.
- **Las respuestas** son tarjetas, cada una unida a la tarjeta de la que salió por un
  conector con etiqueta (*definición*, *implementa*, *extiende*, *llama*…). El teclado sigue una
  definición hasta su tarjeta, y [Atrás y Adelante](/docs/project-map#finding-your-way) se mueven
  entre las tarjetas que seguiste.
- **Documentación rápida** (`lsp.hover`) muestra la información emergente del servidor de lenguaje sobre
  una tarjeta. **Mantener como tarjeta**, bajo la documentación, la conserva en el mapa como una
  tarjeta Documentación junto al código, para que siga a la vista mientras sigues leyendo;
  **Mantener la documentación como tarjeta** en el menú de la tarjeta
  (`projectMap.keepDocumentation`) hace lo mismo en un solo paso. Solo hay una
  tarjeta Documentación abierta a la vez: conservar la documentación de otro nombre
  la rellena. Escape o su × la cierra.
- **Quién responde.** Responde un servidor de lenguaje que ya está en ejecución para el lenguaje,
  incluso para archivos sin pestaña en el editor, y el editor se queda donde
  está. Sin uno, Ir a la definición encuentra las declaraciones de ese nombre.
- **Una tarjeta para una cadena de pasos.** Como la
  [pestaña de vista previa](/docs/code-navigation#preview-tabs) de un editor, una tarjeta abierta por Ir a
  la definición, la declaración, la definición del tipo o el supermétodo es una vista previa, con
  su título en cursiva. El siguiente Ir a desde ella se abre donde estaba y
  la reemplaza, así que una cadena de pasos mantiene una sola tarjeta a la vista. Fija, arrastra o redimensiona
  una vista previa para conservarla.
- **Dentro de las bibliotecas.** En un proyecto Java, una definición, un llamador o un supertipo en
  el JDK o en una dependencia abre el código fuente de esa clase como tarjeta, como lo hacen las pestañas
  de biblioteca del editor. Se resalta, se esquematiza y se puede buscar en ella como en cualquier otra
  tarjeta, y dice que es código de biblioteca; su **Abrir** abre la pestaña de biblioteca del editor
  de esa clase.
- **En el editor** ▸, en el menú de una tarjeta y de la fila de una declaración, ejecuta Ir a la
  definición, Buscar usos, Ir a la implementación, Jerarquía de tipos y Jerarquía
  de llamadas en el editor, en ese punto, y trae al frente la ventana del
  editor.
- **Ir a archivo e Ir al símbolo.** Escritos en la ventana del Mapa, el buscador de archivos
  (`file.find` o `nav.gotoFile`; `Ctrl+P` en VS Code, `Ctrl+Shift+N` en IntelliJ, `C-x C-f` en
  Emacs) e Ir al símbolo en el espacio de trabajo (`lsp.gotoSymbol`) se abren sobre el Mapa, y
  lo que eliges se abre ahí como tarjeta, con su nombre seleccionado. El buscador empieza en
  la carpeta de la tarjeta en la que estás, Ir al símbolo pregunta al servidor de lenguaje de esa
  tarjeta, y Atrás vuelve a la tarjeta de la que viniste. Sin un servidor
  de lenguaje, Ir al símbolo inicia en su lugar una búsqueda `@name` en el Mapa.

### Llamadores, referencias y llamados como tarjetas

Para ver dónde se usa una declaración, haz clic derecho en ella, o en un nombre en una tarjeta, y
elige **Mostrar llamadores como tarjetas**, **Mostrar referencias como tarjetas**, **Mostrar
implementaciones como tarjetas** o **Mostrar subtipos como tarjetas**. **Mostrar llamados como
tarjetas** (`projectMap.showCallees`, que puedes asignar a una tecla) abre una tarjeta por
cada declaración a la que llama la función, a partir de la jerarquía de llamadas del servidor de lenguaje,
con el número de puntos de llamada en su conector.

- Los lugares encontrados se abren como tarjetas a su alrededor, cada una unida a ella por un conector que
  dice cómo: *llama*, *referencia* o *por nombre*. Cada una se abre en la llamada o el uso,
  con el nombre seleccionado.
- Se abren hasta seis (dos menos que ⋯ → **Máximo de tarjetas abiertas**), primero el código más cercano a la declaración y las pruebas al final, y un
  chip **+N más** en la tarjeta guarda el resto. Cuando las tarjetas fijadas no dejan sitio,
  los lugares sobrantes también van bajo el chip, y la línea de estado lo dice.
- Cerrar la tarjeta desde la que preguntaste cierra las tarjetas que abrió, salvo las
  fijadas, y llevarla a otra declaración termina su pregunta.
- Sin ningún servidor en ejecución, o cuando falla o no responde a tiempo, Editora
  busca el nombre en los archivos del proyecto: esos conectores son discontinuos y
  dicen *por nombre*, y la línea de estado dice por qué.

El chip **+N más** abre junto a la tarjeta una lista con **todos los lugares**,
agrupados por archivo, cada uno con el texto de su línea; los lugares que tienen tarjeta van
marcados. Escribe para filtrar por archivo o por texto, y desmarca **Pruebas** para dejar fuera los archivos
y las carpetas de pruebas. `Enter` o un doble clic abre un lugar como tarjeta en esa
misma línea. *Mapa del proyecto: Mostrar todos los lugares* (`projectMap.allPlaces`) abre la
lista desde el teclado.

### Pruebas, historial y carpetas

- **Prueba / sujeto relacionado**, en el menú de la fila de un archivo y de una tarjeta, encuentra la
  prueba del archivo, o la clase que prueba una prueba, y la muestra en el Mapa; cuando hay
  varias, eliges una.
- **Mostrar historial de Git del archivo** en el submenú **Git** ▸ de una tarjeta muestra el registro del archivo. El
  menú de una carpeta tiene Git ▸ **Mostrar historial de Git**, el
  [registro de Git](/docs/git#git-log) de esa carpeta.
- **Buscar en la carpeta…**, en el menú de una carpeta, busca en el texto de la carpeta en el
  Mapa (consulta [Buscar en el mapa](/docs/project-map#searching-the-map)); en el árbol del Proyecto
  abre [Buscar en archivos](/docs/navigation#find-in-files) sobre esa carpeta.

## Jerarquías y el Grafo de símbolos

**Mostrar jerarquía de llamadas** y **Mostrar jerarquía de tipos**, en el menú de una tarjeta o de la
fila de una declaración, o Jerarquía de llamadas y Jerarquía de tipos escritas ahí
(`lsp.callHierarchy`, `lsp.typeHierarchy`), abren un **árbol** junto a la tarjeta. Empieza
con los llamadores (o, para un tipo, sus subtipos); abre una fila para ver sus
propios llamadores, un nivel cada vez, con la profundidad que quieras.

- Funciona con un servidor de lenguaje y, para los llamadores, sin él, buscando
  nombres.
- Una función que se llama a sí misma a través de otras se marca como *(recursivo)* en lugar
  de repetirse sin fin.
- El botón **⇄** (`projectMap.hierarchyFlip`) invierte el árbol:
  llamadores ⇄ llamados, subtipos ⇄ supertipos.
- `Enter` o un doble clic abre la declaración de esa fila como tarjeta, y Atrás
  vuelve a donde estabas; `Escape` cierra el árbol.

**Grafo de símbolos** (`projectMap.showSymbolGraph`), en el menú de una tarjeta o de la fila de una
declaración, abre una tarjeta con el método o la clase en el centro: lo que lo llama
a la izquierda, lo que llama a la derecha, los tipos que extiende o implementa
arriba, y los que lo extienden o implementan abajo. `Enter` sobre cualquiera de ellos
mueve el grafo ahí (**Mostrar su grafo**), para que puedas recorrer el código;
`Backspace` vuelve atrás. Pulsa el centro, o elige **Abrir como tarjeta**, para abrir su
tarjeta. Solo hay una tarjeta Grafo de símbolos abierta a la vez.

## Problemas en el mapa

Los archivos con errores o advertencias, y las carpetas que los contienen, se marcan en el
mapa con un punto rojo o ámbar y nombres coloreados, tal como los enumera la ventana Problemas;
su información emergente dice cuántos. El chip **Problemas** de la fila de filtros
(`projectMap.filterProblems`) los destaca. Siguiente problema y Problema anterior
(`lsp.nextProblem`, `lsp.previousProblem`) escritos en el mapa recorren los problemas de
todo el proyecto, abriendo la tarjeta de cada uno; escritos en una tarjeta, recorren
primero los problemas de esa tarjeta.

## Explicar con IA

Con un [proveedor de IA](/docs/ai) configurado, **Explicar con IA** en el menú de una tarjeta de código
(`projectMap.explainWithAi`) envía el código que muestra la tarjeta —un archivo completo
o las líneas de una declaración— y la explicación llega poco a poco a la
tarjeta Documentación junto a ella, titulada *Explicación*, con el proveedor y el modelo
al final. **Explicar la carpeta con IA** en el menú de la fila de una carpeta
(`projectMap.explainFolderWithAi`) envía el listado de la carpeta y los primeros
16 KB de su README de texto (un `README.pdf` o una imagen se dejan fuera) y explica
para qué sirve la carpeta. Los secretos de lo que se envía se ocultan antes, como hacen las
[acciones de IA](/docs/ai#what-leaves-your-machine). Sin un proveedor, ambas filas aparecen
atenuadas y dicen por qué. Un archivo cifrado nunca se envía.

## Cobertura de pruebas en el mapa

Mientras la [cobertura de código](/docs/test-runner#code-coverage) está activada y se encuentra un
informe, cada archivo y cada carpeta del mapa de los que habla el informe tiene una
franja fina en su borde superior: verde para la parte de sus líneas que ejecutaron las pruebas, roja
para el resto. Una carpeta suma los archivos que contiene. La información emergente da el
porcentaje y los recuentos de líneas, como lo hace la barra de estado para el archivo activo. El
margen de una tarjeta tiene la franja de cobertura del editor junto a sus números de línea, atenuada
como la atenúa el editor cuando el archivo cambió después del informe. En la fila
seleccionada, la parte «ejecutada» de la franja y el punto de TODO se dibujan en el color del texto de la fila,
para que sigan viéndose sobre el color de acento. El Mapa
encuentra los archivos del informe en el propio proyecto (un informe de JaCoCo los nombra por
paquete), deja fuera lo que deja fuera `.gitignore`, y sigue a un informe nuevo.

## TODOs en el mapa

Los archivos con comentarios TODO, y las carpetas que los contienen, tienen un pequeño punto
del color de acento en la esquina superior de su icono; su información emergente dice cuántos. Son los
hallazgos de la [ventana TODO](/docs/todo): el Mapa examina todo el proyecto cuando se
muestra, y un momento después de que se guarda, se crea o se elimina un archivo bajo él vuelve a leer
solo los archivos de las carpetas que cambiaron. La ventana TODO, cuando está abierta,
muestra la misma respuesta, y su Actualizar vuelve a examinar todo el proyecto. El chip **TODOs** de la
fila de filtros (`projectMap.filterTodos`) los destaca. TODO siguiente y TODO
anterior (`todo.next`, `todo.previous`) escritos en el mapa recorren los TODOs de todo el
proyecto, abriendo la tarjeta de cada uno, y la línea de estado muestra la
línea del TODO. Con el resaltado de TODO desactivado, el Mapa no marca ninguno.

## Beans de Spring en el mapa

En un proyecto [Spring Boot](/docs/spring-boot), los archivos que declaran beans de Spring
tienen un pequeño punto verde en la esquina inferior izquierda de su icono. La información emergente de un archivo nombra
sus beans por estereotipo, como `@Controller OrderController (GET /orders)`.
La información emergente de una carpeta dice cuántos beans contiene. El chip **Spring** de la
fila de filtros (`projectMap.filterSpring`) los destaca. Solo aparece una vez que el
proyecto tiene beans.

Con **Mostrar dependencias de la selección** activado, los archivos a los que está conectado un bean
cuentan como usados, y los archivos cuyos beans lo inyectan cuentan como usuarios. Spring conecta
por tipo, así que la implementación de una interfaz inyectada y una clase del mismo
paquete también cuentan, sin ningún import.

Los beans vienen del índice del servidor de Spring Boot. El Mapa los pide cuando
se muestra, un momento después de que se guarda, se crea o se elimina un archivo bajo él, y
cada vez que el servidor dice que su índice del proyecto cambió: una vez que ha leído
el proyecto, y después de cada archivo Java que guardas. Solo pregunta a un servidor que ya está
en ejecución para el proyecto, así que sin ningún archivo Java del proyecto abierto todavía, no
se marca nada; los beans aparecen en cuanto hay uno abierto y el servidor ha leído el
proyecto.

## Seguir al depurador

Cuando una sesión de depuración se pausa mientras la ventana del Mapa está abierta, el Mapa abre la tarjeta
del método en el que se detuvo, marca la línea con la línea de ejecución ámbar
y la flecha del editor (rojas en una excepción), y muestra la **Pila de llamadas** junto a ella.

- Haz clic en un marco ahí, o pulsa `Enter`, para mostrarlo en el depurador; la tarjeta
  lo sigue.
- Con **Mostrar los llamadores como tarjetas** desactivado, cada paso reemplaza la tarjeta de parada donde
  estaba, salvo que la hayas fijado, movido o redimensionado.
- El Mapa se desplaza hasta la tarjeta pero deja el teclado donde está.
- Los métodos que lo llamaron también reciben tarjetas, hasta cuatro marcos de tu proyecto:
  cada una se abre junto a la tarjeta del método al que llamó, con su llamada marcada en gris,
  y con una flecha hacia esa tarjeta (discontinua cuando hay código de biblioteca en medio).
- La tarjeta de cada marco muestra los valores de sus variables locales al final de sus
  líneas, como lo hace el editor mientras está en pausa.
- Una tarjeta que un paso deja atrás se queda como una *parada anterior*: atenuada, con un
  marco discontinuo, su línea en gris y sus valores tal como eran entonces. Se quedan las tres
  más recientes; una más antigua se cierra salvo que la hayas fijado, movido o redimensionado.
- Reanudar quita las marcas y los valores en vivo; las paradas anteriores se quedan. Cuando la
  sesión termina (Detener, o el programa sale), sus paradas anteriores y las tarjetas de los
  llamadores también se van.
- Desactiva las tarjetas de los llamadores con ⋯ → **Mostrar los llamadores como tarjetas**
  (`projectMap.toggleCallerCards`).
- Desactívalo todo con ⋯ → **Seguir al depurador**
  (`projectMap.toggleFollowDebugger`). Ambas elecciones se recuerdan por espacio
  de trabajo.

Los puntos de interrupción puestos desde el margen de una tarjeta se describen en
[Leer código en una tarjeta](#reading-code-in-a-card).

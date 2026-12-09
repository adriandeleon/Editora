---
title: Navegación por el código
description: "El índice de símbolos del proyecto, el desplazamiento fijo, Vistazo a la definición, las pestañas de vista previa, los archivos relacionados y saltar sin perder tu sitio."
source: edbc2620efc9
---

Esta página cubre dos aspectos de moverse por el código. El **alcance** es si
algo se puede encontrar, y de eso se encarga el índice de símbolos que no
necesita servidor. La **fluidez** es si puedes saltar sin perder tu sitio, y de
eso se encargan los comandos de vistazo, vista previa y archivo relacionado.

Para los selectores, la búsqueda y la búsqueda en todo el proyecto, consulta
[Navegación y búsqueda](/docs/navigation).

## Ir a símbolo del proyecto

**Ir a símbolo del proyecto** (`index.gotoSymbol`) encuentra una clase, un
método o una función en cualquier lugar del proyecto **sin ningún servidor de
lenguaje instalado**. Editora incluye su propio analizador de declaraciones, así
que el comando funciona desde el primer arranque y en todos los lenguajes que
traen gramática pero no tienen servidor. Un proyecto en una
[carpeta remota](/docs/remote) no tiene símbolos.

![El selector Ir a símbolo del proyecto con las clases y métodos cuyo nombre coincide con Keymap, cada uno con su archivo y su línea](/screenshots/features/code-navigation.png "Ir a símbolo del proyecto, sin ningún servidor de lenguaje en marcha.")

Cubre Java, Kotlin, Groovy, Scala, Clojure, C#, Python, JavaScript, JSX,
TypeScript, TSX, Go, Dart, Rust, C, C++, Ruby, Elixir, PHP, shell y Lua.
Registra los tipos de símbolo que un patrón puede identificar con fiabilidad:
tipo, interfaz, enum, método, función, campo, variable y módulo. LSP tiene
veintiséis tipos, y la mayoría necesitan una resolución de tipos real para
distinguirse.

En Clojure registra el espacio de nombres y las definiciones escritas en la
primera columna (`def`, `defonce`, `defn`, `defn-`, `defmacro`, `defmulti`,
`deftest`, `defprotocol`, `definterface`, `defrecord`, `deftype`), así que una
forma dentro de un bloque `(comment …)` queda fuera. En Groovy, `task foo(…)` y
las demás llamadas de un build de Gradle no se toman por métodos.

En los scripts de shell registra las funciones en todas sus formas habituales
(`name()`, `function name`, `name ()` con la llave en la línea siguiente),
incluidos nombres como `mylib::helper`, `lib.fn` y `my-fn`. También registra las
variables a nivel de script declaradas al principio de una línea con `readonly`,
`declare`, `typeset` o `export NAME=`. Las variables `local` de una función y las
asignaciones simples `x=1` quedan fuera. El texto dentro de un here-document o de
una cadena entre comillas que abarca varias líneas se omite, así que un script
generado o un mensaje de uso no añaden nada. Un script sin extensión, como
`bin/release`, se indexa por su línea `#!`.

En Python registra clases, funciones y métodos (también `async def`), las
constantes escritas en mayúsculas al principio de una línea (`MAX_SIZE = 10`) y
los alias de tipo (`type Vector = list[float]`,
`Json: TypeAlias = dict[str, object]`). Un método muestra la clase bajo la que
está sangrado, incluidas las clases anidadas, así que `Point.norm` y el `norm`
de otra clase se distinguen. Un `def` o un `class` dentro de una cadena o de un
docstring se omite.

El mismo índice respalda las mitades de archivos y de símbolos de
[Buscar en todas partes](/docs/navigation#search-everywhere),
[Ir a archivo relacionado](#go-to-related-file) e
[Ir a la definición sin servidor de lenguaje](#go-to-definition-without-a-language-server).

### Se construye bajo demanda

El índice **no** se construye al abrir un proyecto, porque recorrer todos los
archivos es trabajo perdido si nunca pides un símbolo. La primera consulta hace
el recorrido. Tarda menos de un segundo en un proyecto de 650 archivos y se
anuncia en la barra de estado para que no parezca un bloqueo. A partir de ahí el
índice es incremental: guardar un archivo vuelve a analizar solo ese archivo, a
partir del texto que ya está en memoria.

No hay un segundo vigilante del sistema de archivos; el
[árbol del proyecto](/docs/workspace) ya ejecuta uno, y un archivo que este
informa como cambiado fuera del editor se vuelve a analizar por sí solo. Cuando
el árbol no puede dar cuenta de un cambio (muchos archivos a la vez, por
ejemplo), el índice se marca como obsoleto y la siguiente consulta vuelve a
recorrer el proyecto. **Reconstruir el índice de símbolos** (`index.rebuild`)
fuerza ese recorrido.

Respeta tu `.gitignore` igual que Buscar en archivos y el árbol del proyecto,
omite `node_modules` incluso sin `.gitignore` (consulta
[Buscar en archivos](/docs/navigation#find-in-files)),
omite los archivos de más de 2 MB y está limitado a 20.000 archivos y 400.000
símbolos para que no pueda crecer sin límite en segundo plano. Con **Excluir de
la búsqueda los archivos y carpetas de .gitignore** desactivado, también se
recorre `node_modules`, pero solo después de los archivos propios del proyecto,
así que un `node_modules` grande no puede llenar el índice y dejar fuera tu
propio código.

### Se queda corto a propósito

Cuando el analizador no está seguro, no registra nada. Una declaración que falta
te cuesta recurrir a la búsqueda, mientras que una inventada te manda a un sitio
que no existe.

El índice es un **recurso alternativo** para cuando no hay ningún servidor de
lenguaje en marcha. Donde hay un [servidor de lenguaje](/docs/lsp) en marcha,
este lo hace mejor en todos los aspectos, así que usa allí **LSP: Ir al símbolo
en el espacio de trabajo** (`lsp.gotoSymbol`).

Desactívalo en **Ajustes → Editor → Edición** ("Índice de símbolos del proyecto
(sin servidor de lenguaje)"), o con `view.toggleSymbolIndex`. Desactivarlo libera
los símbolos del proyecto.

## Ir a la definición sin servidor de lenguaje

**LSP: Ir a la definición** (`lsp.gotoDefinition`) pregunta primero al
[servidor de lenguaje](/docs/lsp). Cuando LSP está desactivado, cuando ningún
servidor gestiona el archivo o cuando el servidor no encuentra nada, Editora
busca por sí mismo el nombre que está bajo el cursor: primero en las propias
declaraciones del archivo y después en el índice de símbolos del proyecto. Una
coincidencia salta allí; varias abren el selector de símbolos. La barra de
estado indica cuándo respondió el índice, o que no se encontró ninguna
declaración.

Esto funciona en los lenguajes que lee el índice (consulta la lista de arriba).
En JavaScript y TypeScript, la búsqueda dentro del propio archivo sigue el
ámbito: un parámetro, una variable local o un enlace de `catch` van a su
declaración en la función o el bloque que los contiene, y un nombre importado a
su línea `import`, en lugar de a un nombre de nivel superior que coincida por
casualidad (consulta
[Lenguajes](/docs/languages#javascript-and-typescript)). En otros
lenguajes el comando sigue necesitando un servidor. Ctrl+clic sobre un nombre
también necesita un servidor en marcha.

En una página HTML, Ir a la definición y Ctrl/Cmd-clic sobre un `href` o un
`src` abren el archivo que nombra el enlace, en el elemento que nombra su
`#fragment`, con o sin servidor; consulta [Seguir enlaces](/docs/html#following-links).

Mantén pulsado Ctrl (Cmd en macOS) sobre el código para ver adónde llevaría
Ctrl/Cmd-clic: el símbolo bajo el ratón se subraya y el puntero se convierte en
una mano cuando Ir a la definición puede llevarte a algún sitio desde ahí, es
decir, un símbolo que el servidor de lenguaje resuelve, o el `href` o el `src`
de una página HTML. Haz clic para ir allí; suelta la tecla y el subrayado
desaparece. No se subraya nada donde un clic no encontraría nada, ni en un
archivo Markdown (sus enlaces ya tienen estilo de enlace) ni en un archivo
abierto en modo de archivo grande.

## Desplazamiento fijo

El **desplazamiento fijo** fija los encabezados de los ámbitos que te contienen
encima de la vista, así que, en lo profundo de un método largo, sigues viendo la
clase, el método y el bloque al que pertenece el código. Al hacer clic en una
fila fijada saltas a ese encabezado. Los encabezados son los bloques que se
pliegan, así que en Python salen de la sangría y no necesitan servidor de
lenguaje.

Dos reglas hacen que no estorbe:

- **Un encabezado que ya está en pantalla no se fija.** Fijarlo taparía la línea
  real con una copia de sí misma.
- **Cuando la cadena es más profunda que el límite (5 filas), se conservan las
  entradas *más externas*.** El ámbito más interno es el que puedes deducir del
  código que tienes delante; el tipo a nivel de archivo es el que lleva más
  tiempo fuera de la pantalla.

Las filas se reconstruyen a partir del resaltado que el editor ya ha aplicado,
así que coinciden con lo que hay en pantalla y no cuestan ningún análisis léxico
extra. Un encabezado fijado empieza en la misma columna que el código, pasado el
margen, así que queda alineado con las líneas de debajo. Está activado por
defecto, y desactivado en el
[modo de archivo grande](/docs/troubleshooting#performance) junto con el resto
del trabajo por vista. Actívalo o desactívalo en **Ajustes → Editor →
Visualización** o con `view.toggleStickyScroll`.

## Vistazo a la definición

**LSP: Vistazo a la definición** (`lsp.peekDefinition`) muestra una definición
*sobre* el editor y deja tu sitio, la posición de desplazamiento y el número de
pestañas como estaban.

A menudo lo único que necesitas de una definición es su firma y unas pocas
líneas del cuerpo, y eso no merece que abandones tu sitio. El vistazo muestra un
par de líneas de contexto y una docena de la definición, con resaltado de
sintaxis. **Enter** hace el salto real y **Esc** cierra el vistazo.

Un destino de biblioteca sin archivo que leer recurre al ir a la definición
completo en lugar de informar de un fallo.

Necesita un [servidor de lenguaje](/docs/lsp) para el archivo.

![Una ventana de vistazo sobre Main.java que muestra el método checkout de Shelf.java en la línea 39, con la línea de la definición resaltada entre las líneas que la rodean y "Intro para abrir · Esc para cerrar" abajo](/screenshots/docs/peek-definition.png "Vistazo a la definición sobre una llamada a checkout: el cuerpo del método, leído sin salir de Main.java.")

## Ir a la definición en una división

**LSP: Ir a la definición en división** (`lsp.gotoDefinitionInSplit`) pone la
definición en un nuevo [grupo de editores](/docs/workspace-layout#editor-groups-two-files-at-once)
y deja el origen donde estaba, así que la llamada y lo llamado quedan juntos en
pantalla.

Una definición en el *mismo archivo* salta sin dividir: solo hay una pestaña,
así que la división la movería y dejaría vacío el grupo del que vino.

## Pestañas de vista previa

Al curiosear se usa una sola pestaña, por muchos archivos que mires de pasada.
Recorrer un selector con las flechas, o seguir una definición para ver qué es
algo, reutiliza un único hueco cuyo título va en **cursiva** para indicar que aún
no es permanente, la misma idea que la marca de cambios sin guardar.

Se convierte en una pestaña permanente cuando te comprometes con ella:

- **editar el archivo** la promueve, y
- **abrirlo explícitamente** (desde el buscador de archivos, el árbol del
  proyecto, cualquier sitio que no sea un vistazo rápido) la promueve.

Un archivo ya abierto **nunca se degrada** al hueco. Lo abriste a propósito, y
en el hueco se sustituiría la próxima vez que miraras otra cosa. Un archivo con
cambios sin guardar tampoco se reutiliza nunca.

## Ir a archivo relacionado

**Ir: Archivo relacionado** (`nav.relatedFile`) empareja un archivo con su
contraparte: una prueba y la clase que prueba, una cabecera y su implementación,
un componente y su hoja de estilos. Funciona en ambas direcciones, y desde una
prueba se ofrece primero la clase probada. Está en el menú **Navegar**, en
`C-c S-t` en el mapa de teclado de Emacs y en Ctrl+Shift+T en el de IntelliJ.

| Desde | Ofrece |
| --- | --- |
| `Foo.java` | `FooTest.java`, `FooTests.java`, `FooSpec.java`, `FooIT.java` |
| `FooTest.java` | `Foo.java` |
| `test_foo.py` | `foo.py` |
| `foo.c` | `foo.h` |
| `foo.cpp` | `foo.hpp`, `foo.hxx`, `foo.h` |
| `util.ts` | `util.d.ts`, `util.js` |
| `util.d.ts` | `util.ts`, `util.js` |
| `util.mts`, `util.cts` | `util.d.mts` y `util.mjs`, `util.d.cts` y `util.cjs` |
| `Button.tsx` | `Button.jsx`, `Button.css`, `Button.scss` |
| `Button.jsx` | `Button.tsx`, `Button.css`, `Button.scss` |
| `app.js` | `app.ts`, `app.d.ts`, `app.css`, `app.scss`, `app.html` |
| `index.html` | las hojas de estilos y los scripts que carga (`<link href>`, `<script src>`) |
| `site.css`, `main.js`, `main.mjs` | las páginas del proyecto que lo cargan, primero |
| `x_test.go`, `x.test.ts`, `x.spec.ts` | `x.go`, `x.ts` |

Las dos filas de páginas web salen de los enlaces de las páginas y no de los
nombres. Desde una hoja de estilos o un script, Editora lee hasta 500 de las
páginas indexadas del proyecto para encontrar las que lo cargan, así que esa
dirección necesita el [índice de símbolos](#go-to-symbol-in-project).

Son convenciones, así que Editora propone nombres candidatos por orden de
preferencia y ofrece solo los que **existen**. Una convención que no se cumple
en tu proyecto no cuesta nada, y por eso la lista puede ser generosa. Una
contraparte rara vez está junto a su pareja (una prueba vive bajo `src/test`,
una cabecera bajo `include`), así que el directorio hermano es solo el primer
sitio donde se mira; el [índice de símbolos](#go-to-symbol-in-project) conoce
todos los archivos del proyecto y encuentra el resto.

Una coincidencia se abre. Varias ofrecen un selector, porque `Foo.css` y
`Foo.scss` pueden existir a la vez y solo tú sabes cuál querías.

A una clase Java bajo `src/main/java` sin prueba se le ofrece una: Editora
pregunta si crear una prueba de JUnit 5 en el mismo paquete bajo
`src/test/java`, la carpeta donde miran Maven y Gradle, y la abre.

## No perder tu sitio

Un salto (Ir a la definición, un clic en Estructura, un resultado de búsqueda)
se desplaza en horizontal hasta la columna del destino además de hasta su línea,
así que la línea nunca se muestra con el principio cortado y un destino muy
avanzado en una línea larga queda en pantalla.

Aquí colaboran tres cosas, y cada una está documentada donde vive:

- [**Atrás y Adelante**](/docs/navigation#back-and-forward) recorren la lista de
  saltos.
- [**Ubicaciones recientes**](/docs/navigation#recent-locations) muestra el
  recorrido de la sesión con la línea en la que estabas, y previsualiza a medida
  que lo recorres con las flechas.
- [**Marcadores**](/docs/bookmarks-notes) marcan los sitios a los que quieres
  volver deliberadamente, y un **mnemónico** convierte uno en un solo atajo.

Todos los mapas de teclado asignan Atrás y Adelante; los marcadores solo tienen
atajos por defecto en el mapa de teclado de Emacs. Vistazo a la definición está
asignado en el [mapa de teclado de IntelliJ](/docs/keymaps#java-chords)
(`Ctrl+Shift+I`) y en el de VS Code (`Alt+F12`), y Archivo relacionado en
IntelliJ (`Ctrl+Shift+T`) y Emacs (`C-c S-t`). Ir a símbolo del proyecto,
Ubicaciones recientes e Ir a la definición en división no tienen atajo por
defecto. Asigna los que uses desde **Ajustes → Atajos de teclado**.

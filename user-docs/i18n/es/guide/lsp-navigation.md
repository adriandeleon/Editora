---
title: Navegar y leer código
description: "Ir a la definición, referencias, símbolos, jerarquía de llamadas y de tipos, información emergente, ayuda de firma, sugerencias en línea, lentes de código y diagnósticos de un servidor de lenguaje."
source: f992b4dadda2
---

Lo que un [servidor de lenguaje](/docs/lsp) añade para orientarte en el código y leerlo.

## Navegación

| Función | Comando | Tecla en Emacs | Otros mapas de teclado |
| --- | --- | --- | --- |
| Ir a la definición | `lsp.gotoDefinition` | `M-.` | CUA, Sublime Text, VS Code: F12; IntelliJ: Ctrl+B |
| Vistazo a la definición | `lsp.peekDefinition` | (paleta) | VS Code: Alt+F12; IntelliJ: Ctrl+Shift+I |
| Ir a la definición en una división | `lsp.gotoDefinitionInSplit` | (paleta) | — |
| Ir a la implementación | `lsp.gotoImplementation` | `C-c l i` | VS Code: Ctrl+F12; IntelliJ: Ctrl+Alt+B |
| Ir a la definición del tipo | `lsp.gotoTypeDefinition` | `C-c l d` | IntelliJ: Ctrl+Shift+B |
| Ir a la declaración | `lsp.gotoDeclaration` | (paleta) | — |
| Buscar referencias | `lsp.findReferences` | `M-S-/` | CUA, VS Code: Shift+F12; IntelliJ: Alt+F7 |
| Ir al símbolo en el espacio de trabajo | `lsp.gotoSymbol` | `M-g s` | Sublime Text: Ctrl+Shift+R; VS Code: Ctrl+T; IntelliJ: Ctrl+N |
| Jerarquía de llamadas | `lsp.callHierarchy` | `C-c l c` | IntelliJ: Ctrl+Alt+H |
| Jerarquía de tipos | `lsp.typeHierarchy` | `C-c l h` | IntelliJ: Ctrl+H |
| Problema siguiente / anterior | `lsp.nextProblem`, `lsp.previousProblem` | `M-g M-n`, `M-g M-p` | CUA, Sublime Text, VS Code: F8; IntelliJ: F2 |
| Mostrar el problema en el cursor | `lsp.problemAtCaret` | `C-c l e` | IntelliJ: Ctrl+F1 |

La columna **Tecla en Emacs** es el mapa de teclado Emacs por defecto; **Otros
mapas de teclado** da las combinaciones que asignan los mapas de teclado CUA,
Sublime Text, VS Code e IntelliJ IDEA (— donde ninguno lo hace). En macOS
suelen usar ⌘ en lugar de Ctrl; la
[referencia de atajos](/keybindings) lista todos los mapas de teclado.

![Shelf.java con el cursor sobre discountFor y la ventana de herramientas Referencias debajo: 2 referencias a discountFor en 2 archivos, una en Shelf.java en 48:41 con su línea y otra en ShelfTest.java](/screenshots/docs/lsp-references.png "Buscar referencias en un proyecto Java, agrupadas por archivo.")

En las ventanas de herramientas Referencias y Jerarquía, el menú contextual de
una fila (o la tecla Menu, Shift+F10) tiene Abrir y Copiar, y la tecla Copiar
copia la fila seleccionada; los comandos son Referencias: Abrir referencia /
Copiar línea (`references.openSelected`, `references.copySelected`) y
Jerarquía: Abrir declaración / Copiar nombre (`hierarchy.openSelected`, `hierarchy.copySelected`).

Los comandos de ir a, de referencias y de información emergente también están
en el menú contextual del editor mientras hay un servidor activo, bajo un único
submenú **LSP**, y puedes hacer **Ctrl/Cmd-clic** en un símbolo para saltar a
su definición. **Ir a la implementación**
e **Ir a la definición del tipo** solo se suman a ese menú cuando el servidor
los admite, así que nunca ofrece una entrada muerta. **Ir al supermétodo** (menú
Navegar, y este submenú en Java) salta desde cualquier punto de un método, su `@Override`
y su Javadoc incluidos, al método que sobrescribe o implementa. Eso incluye el
método de una clase anónima, esté donde esté escrita la clase: en un método, un
campo, un inicializador o una constante de enum. La jerarquía de tipos
completa lo que se le escapa al servidor, así que el método por defecto de una
interfaz y un método que declaran dos interfaces tienen ambos adónde ir; de dos
donde uno sobrescribe al otro, se ofrece el más cercano. Un método estático o
privado, u otra sobrecarga, no tiene supermétodo. En
una lambda va al método de la interfaz funcional, en un constructor al
superconstructor al que llama (también a través de `this(...)`), y desde una
clase a sus supertipos, primero la superclase y cada uno nombrado por su tipo
(nunca
`java.lang.Object`, como en IntelliJ). Sobre la propia clase anónima (su
cabecera, desde el nombre del tipo hasta su `{`, o un campo dentro de ella)
abre el tipo que la clase instancia, también para un tipo anidado escrito con `<>`, como
`new Outer.Mid.Sink<>() {…}` o un `Map.Entry` importado. Un comentario justo
encima de un método, Javadoc o `//`, cuenta como del método. Varios destinos
abren un selector, y funciona igual en una pestaña de código fuente de una
biblioteca.

El submenú no cambia las acciones que aporta un servidor. Un
servidor completo ofrece hasta ocho. Agruparlas mantiene cortar, copiar, pegar
y las sugerencias ortográficas cerca de la parte de arriba del menú, y señala
entradas como "Ir a la definición" como procedentes del servidor de lenguaje.

Cuando una implementación está en el JDK o en una dependencia, Ir a la
implementación lista todas las implementaciones en un selector, cada una con su
paquete y una clase anidada por su propio nombre (`AbstractList.SubList`), y
abre la que elijas como código fuente de solo lectura.

**Buscar referencias** e Ir a la implementación listan varios resultados en una
ventana de herramientas **Referencias** navegable (`tool.references`), agrupados
por archivo con una línea y una vista previa; un único resultado salta
directamente allí. Cuando el archivo tiene una pestaña abierta, la vista previa
es la línea de la referencia con el resaltado de sintaxis del editor, en el
tema de color del editor activo; en un archivo sin pestaña, la línea se lee del
disco en segundo plano y se rellena un momento después. La cabecera de cada
archivo nombra su carpeta, así que dos `Main.java` en paquetes distintos se
pueden distinguir, el resumen nombra lo que se buscó ("5 referencias a area en
4 archivos"), y una referencia que escribe el símbolo (una asignación, `+=`, `++`)
se marca como **(escritura)**. La propia declaración no se lista, así que
Buscar referencias sobre un símbolo sin usar dice que no hay ninguna. Una
petición que falla o caduca lo dice en lugar de "Sin referencias".

**Ir al símbolo en el espacio de trabajo** abre una búsqueda en vivo sobre
todos los símbolos del proyecto, métodos incluidos, con los tipos del JDK y de
las bibliotecas después de los del propio proyecto, etiquetados con su módulo o
JAR. Donde el servidor envía las coincidencias a medida que las encuentra (como
hace Pyright), la lista se va rellenando mientras la búsqueda sigue en marcha,
y la fila a la que te moviste sigue seleccionada. Con un servidor de Java en marcha,
[Buscar en todas partes](/docs/navigation#search-everywhere) también lista esas
clases de biblioteca, en el mismo orden. Donde no hay ningún servidor en marcha,
el [índice de símbolos del proyecto](/docs/code-navigation#go-to-symbol-in-project)
propio de Editora responde a la misma pregunta.

**Vistazo a la definición** muestra la definición sobre el editor en lugar de
llevarte a ella, dejando tu sitio, la posición de desplazamiento y el número de
pestañas como estaban; Enter confirma el salto real. **Ir a la definición en
una división** pone la definición en un nuevo grupo de editores junto al código
que la referenciaba. Los dos se tratan en
[Navegación por el código](/docs/code-navigation).

**Las definiciones dentro de las bibliotecas también funcionan.** Una
definición de Java que está en el JDK o en una dependencia se obtiene del
servidor y se abre en una pestaña resaltada de solo lectura sobre la
declaración, no al principio de su Javadoc. Dentro de esa pestaña el servidor
de lenguaje sigue funcionando: Ir a la definición, la información emergente,
Buscar referencias (que encuentra las llamadas de tu proyecto), Ir a la
implementación, a la definición del tipo y a la declaración, Vistazo a la
definición y las dos jerarquías, hacia otra clase de biblioteca o de vuelta a
tu propio código. Vistazo a la definición sobre un miembro de una biblioteca
muestra su código fuente en la ventana de vistazo en lugar de abrir una pestaña.

**La jerarquía de llamadas y la de tipos** se abren en una ventana de
herramientas **Jerarquía**. La jerarquía de llamadas muestra quién llama al
método del cursor, o a qué llama él (cámbialo con el conmutador Llamadores /
Llamados); un miembro al que se llama más de una vez es una sola fila con su
recuento, como en `append(String) ×2`. La jerarquía de tipos muestra los
supertipos y subtipos de un tipo, y en una interfaz se abre en los subtipos,
sus implementaciones. Cada nivel se obtiene del servidor a medida que lo
despliegas, y Enter o un doble clic saltan a cualquier entrada, incluida una
del JDK o de una biblioteca.

**Siguiente problema** y **Problema anterior** mueven el cursor al error
siguiente o anterior del archivo, dando la vuelta al llegar al final (a sus
advertencias cuando no tiene errores), y dicen cuál es; **Mostrar el problema en
el cursor** dice el problema bajo el cursor, o el peor de su línea. En un
archivo de registro recorren en su lugar sus advertencias y errores (consulta
[el visor de registros](/docs/log-viewer)). Los mapas de teclado CUA y Sublime
los asignan a F8 y Shift+F8, como VS Code.

## Leer el código

| Función | Comando | Tecla en Emacs | Otros mapas de teclado |
| --- | --- | --- | --- |
| Documentación emergente | `lsp.hover` | `C-c h` | VS Code: Ctrl+K Ctrl+I; IntelliJ: Ctrl+Q |
| Ayuda de firma | `lsp.signatureHelp` | `C-c l s` (también automática) | VS Code: Ctrl+Shift+Space; IntelliJ: Ctrl+P |
| Alternar sugerencias en línea | `view.toggleInlayHints` | (paleta) | — |
| Alternar lentes de código | `view.toggleCodeLens` | (paleta) | — |

La **documentación emergente** se abre en una ventana emergente en el cursor. La
documentación larga, como la página de manual que muestra
bash-language-server para un comando como `ls`, se desplaza dentro de una
ventana emergente que no ocupa más que una parte de la ventana. **Page Down** y
**Page Up** la desplazan desde el teclado (y `C-v` / `M-v` en el mapa de
teclado Emacs); Escape la cierra. Una página de manual tiene sus 80 columnas
completas.

![Una ventana emergente sobre discountFor en Shelf.java con la firma Discount com.example.shelf.Pricing.discountFor(Item item), su Javadoc y su parámetro](/screenshots/docs/lsp-hover.png "Documentación emergente: la firma y el Javadoc en el cursor.")

La **ayuda de firma** muestra la lista de sobrecargas del servidor cuando
escribes `(` o `,` en una llamada: la firma activa con el parámetro actual
resaltado, un contador de sobrecargas *n/m* y la documentación de la firma (en
Java, el Javadoc del método, encabezado por el propio texto `@param` del parámetro actual). Sigue lo que escribes a
medida que introduces argumentos, sigue abierta en llamadas de varias líneas y
te deja moverte entre sobrecargas con `lsp.nextSignature` y `lsp.previousSignature`. Se
cierra cuando el cursor sale de la llamada, con Escape o al desplazarte. Las
llamadas sin argumentos ya terminadas y las referencias a métodos no abren una
ventana de firma que no viene al caso.

Las **sugerencias en línea** son las anotaciones del servidor con nombres de
parámetros y tipos inferidos, dibujadas en cursiva gris dentro de la línea, en
la posición que describen. Están **desactivadas por defecto**; actívalas en la
tarjeta **Funciones del servidor de lenguaje** de Ajustes →
Autocompletado o con `Toggle Inlay Hints`. Una sugerencia conserva el espacio
que pide el servidor, así que el tipo de una lambda se lee `String s ->`. Al
pasar el puntero sobre una sugerencia se muestra lo que dice de ella el
servidor (rust-analyzer y el servidor de TypeScript explican ahí un tipo), y
Ctrl-clic (Cmd-clic en macOS) sobre una sugerencia cuyo tipo localiza el
servidor va a la definición de ese tipo. Una sugerencia que el servidor puede
escribir en el código (el `: i32` de rust-analyzer después de un `let`, las
anotaciones de tipo de basedpyright) lo dice al pasar el puntero: haz doble
clic en ella y se convierte en texto, como un solo paso de deshacer. Por
defecto, una sugerencia de nombre de parámetro
solo aparece donde el argumento es un literal; **LSP: Definir filtro de sugerencias en línea**
(`lsp.setInlayHintMode`) alterna entre eso y sugerencias en todos los argumentos. Las sugerencias de tipo nunca se filtran; en Java
muestran el tipo inferido de un `var` y de los parámetros de una lambda. Los
argumentos nombrados solo por número (`List.of(e1: 1, e2: 2)`) no reciben
sugerencia. No cuestan nada mientras están desactivadas. No todos los servidores
las dan; Pyright, por ejemplo, no. Activar las sugerencias en línea en un
archivo así lo dice en la barra de estado (*Las sugerencias en línea están
activadas, pero Pyright no da ninguna para este archivo.*), y **Definir filtro
de sugerencias en línea** dice que no hay nada que filtrar en lugar de abrir su
lista. Activar **Ver: Alternar resaltado semántico** (`view.toggleSemanticHighlight`)
da el mismo aviso cuando el servidor del archivo no envía tokens semánticos, y
el archivo conserva los colores de su gramática.

Las **lentes de código** son los recuentos de referencias e implementaciones del
servidor, dibujados después de una declaración (`3 references`, `2 implementations`).
Una lente se ilumina bajo el puntero, y un clic abre lo que cuenta. Una lente de
referencias siempre abre la ventana de herramientas **Referencias** con su
primera fila seleccionada, también con una sola referencia y con `0 references`,
que muestra la lista vacía. Una lente de implementaciones ejecuta Ir a la
implementación. Cuando una declaración tiene más de una lente, una lista corta
pregunta cuál. Están **desactivadas por defecto**, porque cada recuento es una
búsqueda en el servidor; actívalas en Ajustes → Autocompletado ("Lentes de
código") o con `view.toggleCodeLens` (**Ver: Alternar lentes de código**). Activarlas en un
archivo cuyo servidor no da ninguna, como un archivo Python con Pyright, lo
dice en la barra de estado.

El **resaltado de apariciones** no necesita comando: deja el cursor sobre un
símbolo y cada aparición en el archivo recibe un tinte sutil, con las
escrituras (asignaciones) sombreadas en un tono más cálido que las lecturas. Es
semántico y no textual, así que una variable local `x` no ilumina un campo `x`
sin relación, y se borra en cuanto el cursor se mueve.

Los **diagnósticos** aparecen como subrayados ondulados en la línea, en la
ventana de herramientas **Problemas** (`M-8`) y como marcas en el minimapa y en
la barra de desplazamiento. Una pista (el nivel "style" de ShellCheck, por
ejemplo) se dibuja como una línea de puntos tenue en lugar de un subrayado
ondulado completo, el código que el servidor marca como sin usar, como una
variable que nada lee, se dibuja atenuado, y una llamada que el servidor marca
como obsoleta aparece tachada.
Esas marcas de sin usar y obsoleto no se listan en la ventana Problemas ni las
cuenta el contador de problemas.

![Shelf.java con un subrayado ondulado rojo bajo un error de tipos en la línea 44, una marca roja en el margen, el contador de problemas arriba a la derecha del editor indicando 1, y la ventana de herramientas Problemas debajo: 1 problema en 1 archivo, agrupado bajo Java y Shelf.java](/screenshots/docs/lsp-problems.png "Diagnósticos: un subrayado ondulado en el editor, un contador arriba a la derecha y la ventana Problemas con la lista.")

El **contador de problemas** arriba a la derecha del editor muestra los errores
y advertencias del archivo, y un recuento atenuado de notas (información y
pistas, como los consejos de ShellCheck sobre comillas). La marca verde
significa que el servidor no encontró ningún problema. Hasta que el servidor ha
revisado el archivo, dice **Analizando…** (en Java, hasta que el proyecto se ha
cargado, y otra vez después de un reinicio), y **Sin revisar** cuando el
proyecto del archivo no se importó. Sus flechas van al problema anterior y
siguiente de ese archivo, notas incluidas, y hacer clic en los recuentos
muestra u oculta Problemas. Mientras la ventana Problemas está abierta, sus
flechas y **Siguiente problema** / **Problema
anterior** seleccionan también allí el problema al que llegan, y el foco se
queda en el editor. Se oculta cuando el panel
de código mide menos de 520 píxeles de ancho. Cuando el cursor descansa en una
línea donde el servidor puede **corregir un error**, aparece en el margen una
**bombilla** roja con un `!`; una ámbar marca otras acciones rápidas, incluidas
las correcciones de una advertencia.
Haz clic en ella para ver la lista que muestra **Acciones de código** (`C-c l a`
en Emacs, `Ctrl+.` en los demás mapas de teclado, también `Alt+Enter` en
IntelliJ), para su propia línea.
Las refactorizaciones, las acciones de código fuente y Añadir Javadoc, que un
servidor ofrece casi en todas partes, no encienden la bombilla, y la bombilla
desaparece en cuanto editas su línea. En una
división solo aparece en la vista en la que escribes; una pestaña a la que
vuelves la conserva; y sus colores vienen del tema del editor (en Summer Dark,
Navy Dark, Fall Dark y Blacky, cuyo acento es el amarillo de los marcadores, la
bombilla de acciones rápidas toma el color del texto). Las dos
se pueden desactivar en Ajustes → Autocompletado → Funciones del servidor de lenguaje.
El **autocompletado** se fusiona con
la ventana emergente de [autocompletado](/docs/languages#autocomplete), que
conserva todas las filas que envía el servidor (`os.` en Python lista todos los
miembros del módulo). Cuando el servidor no ha respondido a los 300 ms, como
puede pasar con Pyright en un archivo muy grande, la ventana emergente muestra
las filas que tiene Editora sin él, con **Esperando a Pyright…**
(o el nombre del servidor del archivo) debajo, y la respuesta del servidor las
sustituye cuando llega. La ventana de herramientas **Estructura**
construye su esquema a partir de los símbolos de documento del servidor, con
tipos reales, iconos por tipo y firmas de métodos. Un servidor que lista sus
símbolos en plano, como hace bash-language-server, los tiene anidados bajo la
función que los contiene, y una variable asignada varias veces en un mismo
ámbito se lista una sola vez. En un `pom.xml`, el esquema nombra lo que el
servidor XML lista solo por elemento: un `dependency`, `plugin`, `exclusion` o
`extension` por su
`groupId:artifactId`, y un `profile`, `execution`, `repository` o
`pluginRepository` por su `id`, así que cinco filas "dependency" se convierten
en una lista en la que puedes elegir.

Cada fila de la ventana Problemas termina con el código de la regla cuando el
servidor da uno, por ejemplo `[SC2086]` (pero no los ids numéricos de problema
de jdtls, que no enlazan a ninguna parte). Haz clic derecho en una fila para ver
**Abrir la documentación de la regla**, que abre la página de la regla
(ShellCheck enlaza cada código a su wiki), y **Copiar código**, que pone el
código en el portapapeles.

El autocompletado de Java reacciona en cuanto accedes a un miembro y empieza a
completar identificadores tras una breve pausa. Su ventana emergente de
documentación muestra el Javadoc del elemento;
los **tipos excluidos** de la tarjeta Funciones del servidor de lenguaje (la
lista de vscode-java,
`sun.*`, `com.sun.*`, `jdk.*` y similares, más `java.awt.*` por defecto) no se
ofrecen, ni se importan, ni los listan Ir al símbolo y Buscar en todas partes;
los miembros estáticos de JUnit y Mockito
como `assertEquals` y `mock` se ofrecen sin importación, que se añade después; y
en un argumento o una asignación también ofrece una cadena de llamadas que da
el tipo esperado, como `Collectors.toList()` dentro de `collect(`. La
lista compara lo que escribes con el nombre, no con la lista de parámetros. Enter y Tab aceptan el elemento seleccionado sin
insertar además un salto de línea ni sangría; las listas de resultados
completas se filtran localmente, y las peticiones obsoletas se cancelan
mientras sigues escribiendo. Las sobrecargas se mantienen separadas, se
respetan los caracteres de confirmación y los rangos del servidor, y el
autocompletado de métodos reutiliza los paréntesis que ya hay en el archivo
antes de pedir la ayuda de firma. Las importaciones automáticas pueden seguir
sin problema a lo que sigues escribiendo y quedan agrupadas con el
autocompletado para deshacer y rehacer; una respuesta que ya no se puede
reubicar se descarta en lugar de tocar texto más reciente.

El **autocompletado por tipo** (Editar → Autocompletado por tipo; Ctrl+Shift+Space en los
mapas de teclado IntelliJ) abre la lista solo con lo que encaja en el tipo que
el código espera en el cursor, y la barra de estado nombra ese tipo. Editora
lee el tipo de:

- una declaración (`String s = `);
- una asignación, usando el tipo con el que se declaró el nombre;
- `return`, usando el tipo de retorno del método;
- una condición (`if (`, `while (`, después de `&&`, `||` o `!`), que espera
  `boolean`;
- el argumento de una llamada, usando el parámetro que muestra la ayuda de
  firma, en cada sobrecarga que pueda ser la llamada: `System.out.println(`
  ofrece un `int` además de un
  `char[]`, y la barra de estado nombra los demás tipos.

La variable de tipo de un método genérico toma el tipo que declara la línea,
comparado con el tipo de retorno del método: `List<String> l = List.of(` espera un `String`,
y `String[] a = names.toArray(` un `String[]`. Dentro del argumento de otra llamada
(`names.contains(requireNonNull(`) se deja abierta.

La lista conserva los campos, variables y métodos de un tipo que encaja, `null`
para un objeto, y `true` y `false` para un booleano. Después de `new`, conserva
las clases que implementan el tipo (`ArrayList` para un `List`). Una clase
propia que implementa o extiende el tipo esperado también se queda, porque
jdtls la clasifica como coincidencia. Donde el código no espera ningún tipo en
particular, se abre la lista completa y la barra de estado lo dice.

Las **sugerencias en línea** (texto fantasma) vienen de un servidor que las
ofrece, como el servidor de lenguaje de Copilot (LSP 3.18 `textDocument/inlineCompletion`).
Tras una breve pausa al escribir, la sugerencia del servidor aparece en texto
atenuado en el cursor; una que abarca varias líneas muestra sus otras líneas
debajo de la línea del cursor, sobre las líneas que hay ahí, hasta que se
acepta o se descarta. Nada de ella está en el archivo hasta que la aceptas: el
guardado, deshacer y los problemas no se tocan.

| Acción | Comando | Tecla |
| --- | --- | --- |
| Aceptar la sugerencia | — | Tab |
| Descartarla | — | Escape |
| Aceptar su siguiente palabra | `edit.inlineCompletion.acceptWord` | Ctrl+Right (macOS: Option+Right) |
| Sugerencia siguiente / anterior | `edit.inlineCompletion.next` / `.previous` | Alt+] / Alt+[ |
| Pedirla ahora | `edit.inlineCompletion` | Mapas de teclado VS Code: Alt+\ |
| Activarlas o desactivarlas | `view.toggleInlineCompletion` | (paleta) |

Tab solo acepta mientras se ve una sugerencia; si no, sangra, expande un
fragmento o toma la fila de la lista de autocompletado como siempre. Con la
lista de autocompletado abierta, su fila se envía junto con la petición y la
lista se queda con Tab y Enter. El texto que escribes y que coincide con la
sugerencia mantiene visible el resto; cualquier otra cosa la descarta, y cada
pulsación cancela la petición en curso. Una sugerencia aceptada sustituye el
texto que el servidor dice que reescribe (un `)` cerrado automáticamente, tapado
mientras se ve el texto fantasma), se expande como fragmento cuando lo es, y
después ejecuta el comando de seguimiento del servidor. En el modo Vim solo se
muestra en el modo de inserción. Desactívala con
**Sugerencias en línea (texto fantasma) del servidor de lenguaje** en Ajustes →
Autocompletado; mientras un servidor del archivo las ofrezca, sustituyen ahí el
[autocompletado en línea con IA](/docs/ai).

La ventana Problemas tiene un selector **Archivos abiertos / Todo el proyecto**
(`lsp.toggleProjectProblems`), además de un comando **Compilar proyecto**
(`lsp.buildWorkspace`) que recompila el proyecto Java y la rellena; dice
cuándo la compilación encontró errores. Con **Archivos abiertos** seleccionado,
los problemas solo vienen de los archivos que tienes abiertos, así que un error
de compilación en un archivo que no has tocado no se lista. Archivos abiertos
es la opción por defecto, así que la ventana solo lista más cuando lo pides.
Con **Todo el proyecto** seleccionado, guardar un archivo Java lanza una
compilación incremental silenciosa, así que un error en un archivo cerrado
desaparece en cuanto se corrige su causa.
Con Archivos abiertos, la misma compilación se lanza cuando hay otro archivo
del proyecto abierto, en esta ventana o en otra sobre el mismo proyecto, así
que un archivo que llama a un método que acabas de renombrar en otro sitio
muestra el error al momento.

En Python, **Todo el proyecto** hace que Pyright revise cada archivo Python del
proyecto, abierto o no, lo que puede tardar en un proyecto grande; **Archivos
abiertos** hace que revise solo los abiertos. **Compilar proyecto** en un
archivo Python cambia Problemas a Todo el proyecto y lo dice en la barra de
estado.

Un servidor de lenguaje que informa de todo su proyecto cuando se le pide (los
diagnósticos del espacio de trabajo de LSP, que ofrecen servidores como
basedpyright, vtsls y Roslyn) rellena **Todo el proyecto** de la misma forma:
los archivos se listan a medida que el servidor los revisa, un guardado vuelve
a preguntar por lo que cambió, y **Compilar proyecto** en uno de sus archivos
le vuelve a preguntar desde cero. Un archivo abierto conserva los problemas que
da el servidor para su texto actual. Se listan como mucho 5.000 archivos con
problemas por servidor.

Los problemas del proyecto y no de un archivo, como una versión del JDK que la
compilación espera y que la máquina no tiene, se notifican después de importar
un proyecto de Maven o Gradle: se dicen en la línea de estado y se listan en
Problemas en cualquiera de los dos ámbitos.

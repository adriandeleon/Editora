---
title: Edición
description: "Cursores múltiples, sangría automática, corchetes emparejados, comentarios y las pequeñas operaciones de texto."
source: 50d95a4fcc89
---

El editor tiene números de línea, un margen de plegado, un minimapa y el resaltado de la
línea actual. La mayor parte de la ayuda a la edición es automática;
el resto está a un comando de distancia. Consulta la lista completa en la página [Comandos](/commands).

## Cursores múltiples

Edita muchos sitios a la vez, al estilo de VS Code.

![Shelf.java con todas las apariciones de Item seleccionadas a la vez: cada aparición resaltada con su propio cursor, a lo largo de la lista de ejemplo y en los métodos de debajo](/screenshots/docs/multiple-cursors.png "Seleccionar todas las apariciones convierte cada Item del archivo en un cursor.")

- **Añadir un cursor en la siguiente coincidencia** de la selección
  (`edit.addCaretNextOccurrence`: `Ctrl+D` en los mapas de teclado VS Code y Sublime,
  `⌘D` en macOS; `Alt+J` en IntelliJ, `Ctrl+G` en macOS), o **arriba** /
  **abajo** de la línea actual (`edit.addCaretAbove` / `Below`: `Ctrl+Alt+Up` /
  `Down` en los mapas de teclado VS Code y Sublime, `⌥⌘↑` / `⌥⌘↓` en macOS). Los
  mapas de teclado Emacs y CUA dejan estos comandos a la paleta.
- **Seleccionar todas las apariciones** (`edit.selectAllOccurrences`: `Ctrl+Shift+L` en el
  mapa de teclado VS Code, `Alt+F3` en Sublime, `Ctrl+Cmd+G` en Sublime para macOS) convierte cada
  aparición de la selección, o de la palabra bajo el cursor, en un cursor a la
  vez. La coincidencia es literal y distingue mayúsculas de minúsculas.
- **Omitir coincidencia** (`edit.skipOccurrence`: `Ctrl+K Ctrl+D` en los mapas de teclado VS Code
  y Sublime) mueve la selección más reciente a la siguiente coincidencia
  en lugar de añadir otra, así que puedes saltarte una coincidencia que no quieres. Vuelve
  al principio al llegar al final y pasa por alto las coincidencias que ya tienen otros cursores.
- **Quitar el último cursor añadido** (`edit.undoLastCaret`: `Ctrl+U` en los mapas de teclado VS Code
  y Sublime, `Alt+Shift+J` en IntelliJ) retira el cursor que añadiste
  más recientemente, y luego el anterior. El cursor principal nunca se quita.
- **Dividir la selección en líneas** (`edit.splitSelectionIntoLines`:
  `Ctrl+Shift+L` en el mapa de teclado Sublime, y en el menú Editar) convierte una selección
  en una selección por cada línea que abarca, cada una con la parte seleccionada de esa línea.
  Una selección que termina justo al principio de una línea deja esa línea fuera.
- **Añadir cursores al final de las líneas** (`edit.addCaretsToLineEnds`: `Shift+Alt+I` en los
  mapas de teclado VS Code y CUA, `Alt+Shift+G` en IntelliJ) pone un cursor sin selección al
  final de cada línea seleccionada, listo para añadir texto a todas ellas.
- Desde la barra de búsqueda, **Alt+Enter** (`find.selectAllMatches`) hace lo mismo con
  cada coincidencia de la consulta actual y cierra la barra, así que las opciones de mayúsculas,
  expresión regular y palabra completa de la consulta deciden qué recibe un cursor.
- **Arrastra con Alt** para hacer una selección de columna o de bloque.
- Escribe, y la edición se reparte a todos los cursores. Deshacer retira de una vez lo escrito
  en todos los cursores, igual que con un solo cursor. **Esc** vuelve
  a dejar uno solo.
  Las selecciones que se tocan al ampliarlas se fusionan en una.
- Con más de un cursor, las ayudas pensadas para un solo cursor se apartan: Enter inserta un
  salto de línea simple sin sangría, los corchetes y las comillas no se cierran solos, y un
  corchete de cierre escrito no se recoloca en la sangría de su bloque. Vuelve a un solo
  cursor (**Esc**) para recuperarlas.

En macOS los mapas de teclado VS Code y Sublime usan `Cmd` donde aquí pone `Ctrl`
(`Cmd+D`, `Cmd+K Cmd+D`, `Cmd+U`, `Cmd+Shift+L`). El mapa de teclado Emacs deja todos
estos comandos a la paleta.

Los acordes de movimiento también se reparten: `C-f`, `C-b`, `C-n`, `C-p`, `C-a`, `C-e`, `M-f` y
`M-b` mueven todos los cursores, como las flechas. Los movimientos por documento, párrafo, oración y
página se quedan en el cursor principal. Los cursores múltiples se pueden desactivar con
**Activar cursores múltiples y selección de columna** (Ajustes → Editor → Edición),
y están desactivados en el modo de interfaz simple.

## Sangría automática

**Enter** hace lo correcto en cada lenguaje: conserva la sangría de la línea actual,
añade un nivel después de lo que abre un bloque (llaves, un `:` final en Python o YAML,
`do` / `then` en shell, una etiqueta de apertura en XML o HTML), y separa un par emparejado
en un bloque sangrado con el cierre en la línea de debajo. Escribir un cierre como
`)`, `]`, `}`, o una palabra clave como `end` / `fi` / `done` vuelve a alinear la línea con su
apertura. Dentro del `<script>` o el `<style>` de una página HTML, Enter sigue las reglas de llaves
del código que hay ahí: sangra después de `{`, y un `}` escrito se alinea con su
apertura. Enter entre `<style>` y `</style>` pone la etiqueta de cierre en su propia línea,
y Tab dentro de `<pre>` o `<textarea>` deja la línea como está escrita (consulta
[HTML](/docs/html#comments-and-indentation)).

En los lenguajes con llaves (JavaScript, TypeScript, Java, C, Go y los demás), Enter
también sigue estas formas:

- **Cuerpos de `case`.** Después de una etiqueta `case …:` o `default:`, el cuerpo
  se sangra. Una nueva etiqueta escrita al nivel del cuerpo retrocede al nivel de
  la etiqueta de arriba.
- **Cabeceras sin llaves.** La única instrucción bajo un `if (…)`,
  `for (…)`, `while (…)` o `else` sin llaves se sangra, y la línea siguiente vuelve
  al nivel de la cabecera.
- **Listas de argumentos abiertas.** Después de `foo(a,` el siguiente argumento se sangra, y
  después de la línea que cierra la llamada (`b);`) la línea siguiente vuelve al nivel de la
  instrucción.
- **Cadenas de llamadas.** Una línea que empieza por `.` continúa la instrucción de arriba,
  como `.then(…)` bajo `return fetch(url)`, y la línea siguiente al final de la cadena
  vuelve a la primera línea de la cadena.
- **Comentarios de documentación.** Enter dentro de un comentario `/** … */` (JSDoc, Javadoc) empieza
  la nueva línea con ` * `. Enter justo después de un `/**` nuevo añade también el cierre
  ` */` debajo.
- **Etiquetas JSX.** En los archivos JavaScript, JSX y TSX, Enter después de una etiqueta de apertura
  como `<div className="x">` sangra la línea siguiente un nivel. Enter entre
  `<div>` y `</div>` deja el cursor en una línea sangrada, con la etiqueta de cierre
  debajo, a la sangría de la etiqueta de apertura. Los fragmentos (`<>` y `</>`) funcionan igual.

El **Backspace inteligente** borra la sangría de una línea de una sola pulsación. En una línea en blanco
con sangría automática, un solo Backspace salta al final de la línea
anterior. En Python y YAML, donde la sangría es sintaxis, Backspace en la
sangría quita en su lugar un nivel de sangría y nunca une la línea con la de arriba.
La unidad de sangría (tabulaciones o espacios) se deduce del archivo, incluido su
ancho: un archivo con 2 espacios recibe Tab, Enter y Shift-Tab de 2 espacios diga lo que diga el ajuste
de tamaño de tabulación. Un archivo que todavía no tiene nada sangrado, como uno nuevo, toma
la unidad propia de su lenguaje: 2 espacios en JavaScript, TypeScript, JSON y YAML, y el
tamaño de tabulación en los demás. Una regla de sangría de `.editorconfig`, o un **Estilo de sangría** de
espacios o tabulaciones, sigue teniendo prioridad. Un carácter de tabulación se dibuja con el tamaño
de tabulación configurado (el ajuste o `.editorconfig`), 4 columnas de forma predeterminada.

### Scripts de shell

En un script de shell (qué archivos cuentan como tal se explica en
[Resaltado, autocompletado y ortografía](/docs/languages#shell-scripts)) la sangría sale de la
estructura del script, no de la forma de una sola línea. Editora lee las comillas y los `$( … )` que abarcan varias líneas, los comentarios,
los here-documents y los bloques de palabras clave (`if … fi`, `for` / `while` / `until` /
`select … done`, `case … esac`, `{ … }` y `( … )`). Una palabra clave solo cuenta donde
el shell la trata como tal, al principio de un comando, así que `echo what to do`
no abre nada.

- Un cuerpo se sangra un nivel más que la línea en la que empieza su instrucción: después de
  `then`, `do`, `else`, `case … in`, un `{` o `(`, y un patrón de case como
  `start|run)`.
- En un elemento de `case`, `;;` (o `;&`, `;;&`) se queda al nivel del cuerpo del elemento,
  la disposición que usan shfmt y la guía de estilo de shell de Google. La línea siguiente vuelve
  al nivel del patrón.
- `fi`, `else`, `elif`, `done` y `esac` se alinean con la línea que abrió
  su bloque. La apertura se encuentra por emparejamiento, así que una condición partida en varias líneas o un
  `$( … )` en medio no la despistan. `done=false` es una asignación, no
  un cierre.
- Dentro de un here-document no se vuelve a sangrar nada, porque el cuerpo son datos. Cuando
  **Enter** termina la línea del delimitador (`EOF`), se quita su sangría, ya que
  bash solo termina `<<EOF` en un delimitador sin sangría (`<<-EOF` conserva las tabulaciones). La
  línea siguiente vuelve al nivel de la línea `cat <<EOF`.
- **Tab** en el espacio inicial de una línea sigue las mismas reglas.
- **Tab** o **Aumentar sangría de líneas** sobre una selección desplaza sus líneas pero deja el
  shebang, el texto de un here-document y su delimitador donde están (un here-document
  `<<-` se mueve solo por tabulaciones), ya que moverlos cambiaría lo que
  hace el script.

Con el servidor de lenguaje desactivado, el autocompletado en un script de shell ofrece los nombres de funciones
y variables del propio script después de los fragmentos, y solo variables después de
`$` o `${`. Con el [servidor de Bash](/docs/shell#language-server) activado, el autocompletado
viene del servidor, y los fragmentos de shell de Editora se quedan en la lista.

Los bloques de shell también [se pliegan](/docs/navigation#folding): las funciones (desde la línea
con su nombre), los grupos `{ }`, `if … fi`, los bucles, `case … esac` y cada elemento
de case, los `( )` y `$( )` de varias líneas, y los here-documents. El desplazamiento fijo ancla
los mismos bloques. Un doble clic toma entera una palabra de shell con guiones, como
`--long-flag`, `my-func` o `a-b` en `a-b.sh`.

Un script con finales de línea de Windows (CRLF) o una marca de orden de bytes recibe un aviso
encima del editor que lo convierte. Consulta
[EditorConfig](/docs/editorconfig#shell-scripts).

### Python

En un archivo Python, Enter sigue la propia estructura de Python, así que un bloque escrito línea
a línea queda anidado tal como lo lee Python:

- Después de una línea que termina en `:` la línea siguiente entra un nivel, medido desde
  la línea en la que empieza la instrucción. El cuerpo de un
  `if (this_is_one_thing and` / `that_is_another_thing):` partido en dos líneas entra un nivel respecto
  al `if`, no respecto a la línea de continuación.
- Después de `return`, `pass`, `raise`, `break` o `continue` al final de una línea,
  Enter sale un nivel, ya que en ese bloque no se ejecuta nada más.
- Escribir los `:` de `else`, `elif …`, `except …`, `finally` o `case …` mueve
  la línea a la instrucción a la que pertenece: el `if`, `for`, `while` o `try` de
  un `else`, el `try` de un `except` o `finally`, el `case` anterior. Un
  `finally` después de un `if`/`else` dentro del cuerpo del `try` sigue yendo al `try`.
- Una cláusula sin nada encima con lo que alinearse se queda donde la escribiste. El
  primer `case` bajo un `match` se queda un nivel dentro del `match`, y Enter al
  final de una línea `case` que ya está bien la deja ahí.
- Dentro de un corchete abierto que termina su línea, la línea siguiente cuelga un nivel hacia dentro.
  Cuando un argumento sigue al corchete (`result = some_function(arg_one,`), la
  línea siguiente se alinea con ese argumento, como muestra PEP 8. Después del corchete de
  cierre, la línea siguiente vuelve a la sangría de la instrucción.
- Una `\` final continúa la instrucción un nivel hacia dentro.
- Dentro de un docstring u otra cadena entre comillas triples, Enter conserva la sangría propia
  de la línea. Enter entre unas `"""` de apertura y sus `"""` de cierre deja el
  cursor en una línea sangrada propia, con las comillas de cierre debajo.
- Las comillas dentro de las `{ }` de una f-string se leen como código, así que una f-string que
  reutiliza sus propias comillas (`f"{d["key"]}"`) no desbarata la sangría.
- **Tab** en el espacio inicial de una línea la sangra hasta donde Enter la habría
  puesto.
- Backspace en la sangría quita un nivel.

El tamaño de sangría se deduce de las líneas que empiezan una instrucción, así que las sangrías
colgantes de las llamadas y firmas partidas no hacen que un archivo de 4 espacios parezca uno de
8 espacios.

Un archivo que mezcla tabulaciones y espacios de una forma que Python rechaza con un `TabError`
lo muestra en la barra de estado: el segmento de sangría dice `Tab 4 · mixed indent` en
el color de advertencia, y su descripción emergente nombra la línea que hay que corregir.

**Edición: Restringir a la función** (`C-x n d`) en un archivo Python restringe al `def`
o `class` más interior alrededor del cursor, con sus decoradores, como hace python-mode de Emacs.
**Ir: Inicio de la definición** e **Ir: Fin de la definición** (`C-M-a`, `C-M-e`) usan la
misma regla.

Los bloques de Python [se pliegan](/docs/navigation#folding) por sangría, con o sin
servidor de lenguaje. Una instrucción que termina en `:` se pliega sobre su cuerpo, y una
instrucción que ocupa varias líneas (una llamada partida, una lista o un dict de varias líneas, un
docstring) se pliega sobre sus propias líneas. Un comentario al nivel del propio bloque no
lo termina. El desplazamiento fijo ancla los mismos bloques.

## Corchetes y comillas

Escribir `(`, `[`, `{`, `"`, `'`, o `` ` `` inserta el cierre correspondiente y deja
el cursor entre ambos. Escribe el cierre cuando ya está junto al cursor y
Editora lo sobrescribe. Escribe una apertura con una selección y envuelve la
selección. Backspace dentro de un par vacío borra las dos mitades. Un corchete se empareja
solo donde puede ir su cierre: antes de un espacio, un corchete de cierre, un
separador (`;`, `:`, `.`, `,`, `=`, `>`), una comilla, o al final de la línea.
Escribir `(` justo antes de `foo` da `(foo`, así que puedes escribir el cierre donde
corresponde. Esto vale en todos los lenguajes. Las comillas no se emparejan junto a un carácter
de palabra, así que el apóstrofo de `don't` se deja tal cual. Siempre que el cursor está
junto a un corchete, este y su pareja se resaltan.

En Python también se empareja una comilla después de un prefijo de cadena (`f`, `r`, `b`, `u`, `t`, y
combinaciones como `rb` o `fr`), así que `f'` da `f''`. La tercera comilla de `"""` o
`'''` añade las comillas triples de cierre, con el cursor entre ambas. Un acento grave
no es sintaxis de Python, así que ahí no se empareja.

En una etiqueta de apertura HTML, escribir `=` después del nombre de un atributo inserta las comillas
elegidas en **Comillas tras un = escrito o completado** (Ajustes → Editor →
Edición); consulta [comillas de atributos](/docs/html#editing-tags).

**Ir: Corchete correspondiente** (`nav.matchingBracket`, `Ctrl+Shift+\` en el mapa de teclado
VS Code) lleva el cursor al corchete que forma pareja con el que tiene al lado, y si lo pulsas
de nuevo vuelve. **Editar: Seleccionar hasta el corchete** selecciona todo lo que hay entre un
par, ambos corchetes incluidos. El emparejamiento se basa en el texto, como el resaltado, así que un
corchete dentro de una cadena o un comentario puede emparejarse con el que no es.

### Coloreado de pares de corchetes

Aparte de ese resaltado, cada `()`, `[]` y `{}` se **colorea según su
nivel de anidamiento**, así que ves a qué profundidad estás sin contar. El
resaltado muestra dónde se cierra *este* corchete y el color muestra a qué profundidad está,
y ambos se combinan en el mismo carácter.

Los corchetes dentro de cadenas y comentarios se omiten, porque una `{` suelta en una
cadena cambiaría si no el color de todos los corchetes de debajo. Se alternan seis colores
de profundidad, y un cierre sin pareja es rojo.

Activado de forma predeterminada. Desactívalo con **Coloreado de pares de corchetes** (Ajustes → Editor
→ Visualización) o con `view.toggleBracketColors`.

## Ampliar y reducir la selección

**Editar: Ampliar selección** hace crecer la selección hacia fuera por niveles sintácticos:
la palabra, luego los corchetes o la cadena que la rodean, la línea, la definición que la contiene,
el párrafo, el documento entero. **Editar: Reducir selección** recorre
los mismos pasos a la inversa. `Shift+Alt+Right` / `Left` en los mapas de teclado VS Code, CUA y
Sublime (`Ctrl+Cmd+Shift+Right` / `Left` en macOS); `Ctrl+W` / `Ctrl+Shift+W` en
el mapa de teclado IntelliJ (`Option+Up` / `Down` en macOS); se encuentran en la paleta
en todas partes, y sin asignar en el mapa de teclado Emacs.

Donde hay un [servidor de lenguaje](/docs/lsp-editing#folding-and-selection) en ejecución, la escalera
sale del propio análisis del servidor, así que respeta las cadenas y los comentarios. Sin
él recurre al emparejamiento de corchetes y cadenas basado en texto, que es la
base siempre disponible.

## Comentarios

`M-;` (comment-dwim de Emacs) comenta o descomenta usando la sintaxis propia
del lenguaje. Una sola línea alterna un comentario de línea; una selección de varias líneas alterna un
comentario de bloque o de región. Abarca `//` y `/* */`, `#`, `<!-- -->`, `--`, y
los demás, conserva la sangría, y vuelve a quitarlos cuando el texto ya está
comentado. Cuando se comentan varias líneas, todos los marcadores van en una misma columna,
a la sangría de la línea menos sangrada, así que los marcadores quedan alineados.

**Editar: Alternar comentario** (`edit.toggleComment`, también en el menú Editar y como
**Comentar / Descomentar** en el menú contextual del editor) es la misma acción.
Dos tipos de línea de un script se dejan tal cual, y la barra de estado dice por qué:

- Una línea shebang `#!` al principio de un archivo no es un comentario, así que nunca se
  alterna, en ningún lenguaje: quitarle el `#` rompe un script de shell o de Python,
  y `// #!/usr/bin/env node` rompe un script de Node.js. Una selección que la
  incluye alterna solo las líneas posteriores. (El `#![…]` de Rust es código, y
  se alterna como siempre.)
- El cuerpo y el delimitador de un here-document son datos. Una selección que entra
  en uno sin su línea `cat <<EOF` no alterna nada, porque un `#` ahí
  acabaría en la salida del script. Seleccionar la instrucción entera la comenta
  como un solo bloque, y descomentarla la restaura.

En un archivo INI como `setup.cfg`, `tox.ini` o `.flake8`, el carácter de
comentario es el que ya usa el archivo: `#` cuando la mayoría de sus comentarios empiezan
por `#`, y si no `;`.

Un archivo `requirements.txt` de pip comenta con `#`. Un tipo de archivo sin sintaxis de
comentarios, como el texto plano, se deja como está.

En páginas HTML, plantillas y archivos PHP la sintaxis depende de dónde está la selección
(marcado, `<style>`, `<script>`, código de plantilla o un bloque PHP); consulta
[comentarios en HTML](/docs/html#comments-and-indentation).

En los archivos JavaScript, JSX y TSX, una línea de marcado JSX (entre una etiqueta de apertura y
una de cierre, donde `//` sería texto de la página) recibe `{/* … */}`, y alternar
de nuevo lo quita. Una selección de varias líneas de marcado se envuelve en un solo
`{/* … */}`. Las líneas de código del mismo archivo conservan `//`.

## Operaciones pequeñas

| Operación | Comando | Tecla de Emacs | Otros mapas de teclado |
| --- | --- | --- | --- |
| Transponer caracteres | `edit.transposeChars` | `C-t` | — |
| Transponer palabras | `edit.transposeWords` | `M-t` | — |
| Transponer líneas | `edit.transposeLines` | `C-x C-t` | — |
| Duplicar línea | `edit.duplicateLine` | (paleta) | CUA, Sublime Text: Ctrl+Shift+D; VS Code: Alt+Shift+Down; IntelliJ: Ctrl+D |
| Mover línea arriba / abajo | `edit.moveLineUp` / `Down` | (paleta) | CUA, Sublime Text, VS Code: Alt+Up / Alt+Down; IntelliJ: Alt+Shift+Up / Alt+Shift+Down |
| Insertar línea debajo / encima | `edit.insertLineBelow` / `Above` | (paleta) | CUA, Sublime Text, VS Code: Ctrl+Enter / Ctrl+Shift+Enter; IntelliJ: Shift+Enter / Ctrl+Alt+Enter |
| Completar instrucción | `edit.completeStatement` | (paleta) | IntelliJ: Ctrl+Shift+Enter |
| Eliminar línea | `edit.deleteLine` | (paleta) | CUA, Sublime Text, VS Code: Ctrl+Shift+K; IntelliJ: Ctrl+Y |
| Seleccionar línea | `edit.selectLine` | (paleta) | Sublime Text, VS Code: Ctrl+L |
| Aumentar / reducir sangría de líneas | `edit.indentLines` / `edit.outdentLines` | (paleta) | Sublime Text, VS Code: Ctrl+] / Ctrl+[ |
| Volver a sangrar líneas | `edit.reindentLines` | (paleta) | Modo Vim: `=` |
| Seleccionar todo | `edit.selectAll` | `C-x h` | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+A |
| Rellenar párrafo | `edit.fillParagraph` | `M-q` | — |
| Establecer columna de relleno | `edit.setFillColumn` | (paleta) | — |
| Subpalabra siguiente / anterior | `nav.subwordForward` / `Backward` | (paleta) | — |
| Eliminar subpalabra siguiente / anterior | `edit.deleteSubword…` | (paleta) | — |
| Convertir sangría a espacios / tabulaciones | `edit.indentationTo…` | (paleta) | — |
| Convertir región en tabulaciones / espacios | `edit.tabify` / `edit.untabify` | (paleta) | — |
| Alinear con regex | `edit.alignRegexp` | (paleta) | — |
| Copiar con resaltado de sintaxis | `edit.copyWithHighlighting` | (paleta) | — |

La columna **Tecla de Emacs** es el mapa de teclado Emacs predeterminado; **Otros mapas de teclado** da
los acordes que asignan los mapas de teclado CUA, Sublime Text, VS Code e IntelliJ IDEA (— donde
ninguno lo hace). En macOS estos usan casi siempre ⌘ en lugar de Ctrl; la
[referencia de atajos](/keybindings) enumera todos los mapas de teclado.

Rellenar vuelve a ajustar un párrafo a la columna de relleno (70 de forma predeterminada), repitiendo cualquier
prefijo de comentario o de cita en cada línea ajustada. El **modo de autorelleno**
(`view.toggleAutoFill`, desactivado de forma predeterminada) lo hace mientras escribes, partiendo la línea
cuando pasa de la columna de relleno. Es solo para prosa, así que nunca ajusta código, y
cada línea ajustada conserva la sangría del párrafo. En los lenguajes de código, Rellenar
párrafo y Rellenar región rellenan **solo los comentarios** (comentarios de línea, y comentarios de bloque
que empiezan una línea); nunca unen instrucciones de código.

Mover línea arriba/abajo y Duplicar línea actúan sobre **todas las líneas de una selección**, no
solo sobre la línea del cursor.

Los **comandos de línea** funcionan esté donde esté el cursor en la línea, y se ejecutan en todos los
cursores como un solo paso de deshacer. Abren un pliegue contraído antes de cambiarlo, renumeran
una lista ordenada de Markdown que modifican, y funcionan también con los cursores múltiples
desactivados.

- **Insertar línea debajo** abre una línea nueva bajo la actual, sangrada como lo haría
  Enter al final de la línea (un nivel más después de `{`). No
  continúa una lista de Markdown ni de Typst. **Insertar línea encima** abre una encima, con
  la sangría de la línea actual.
- **Completar instrucción** (Código → Completar instrucción) es el Complete Current Statement de
  IntelliJ. Termina la instrucción de la línea del cursor esté donde esté el
  cursor: cierra una cadena abierta y los corchetes que la instrucción dejó abiertos,
  incluidos los abiertos en líneas anteriores, y añade lo que la instrucción necesita.
  - Una llamada o una asignación recibe su `;`: `println("done` pasa a ser
    `println("done");`.
  - Una cabecera de control, un tipo o un método recibe un bloque `{ }` con el cursor en
    su línea vacía: `if (ready` pasa a ser `if (ready) {`, una línea de cuerpo y `}`.
    Lo mismo vale para `else`, `try`, `catch (…)`, `class Foo` y `void run(`.
  - Un método `abstract`, o uno de una interfaz, recibe `;` en su lugar.
  - Una línea que termina en `{` o `{}` abre su cuerpo.
  - Una instrucción que ya está terminada, una anotación o una etiqueta `case`
    recibe una línea nueva debajo.

  Funciona en Java, C, C++, C#, JavaScript, TypeScript, PHP y Kotlin (donde
  no añade `;`). Los demás lenguajes reciben Insertar línea debajo.
- **Eliminar línea** borra la línea, o todas las líneas que toca una selección, y el
  cursor conserva su columna en la línea que sube. No toca el
  portapapeles ni el kill ring; el *Kill Whole Line* de Emacs (`C-S-backspace`) sigue
  cortando al kill ring. Eliminar línea también está en el menú Editar.
- **Seleccionar línea** selecciona la línea entera con su salto de línea; ejecútalo de nuevo para
  añadir la línea siguiente.
- **Aumentar sangría de líneas** / **Reducir sangría de líneas** desplazan la línea, o todas las líneas de una
  selección, según la unidad de sangría propia del archivo, y el cursor se queda con su texto.
- **Volver a sangrar líneas** sangra la línea, o todas las líneas de una selección, como lo
  habría hecho escribirla: como sangra Enter después de la línea de arriba, con un
  `}`, `end`, `fi` o `</tag>` de cierre alineado con su apertura. Las líneas en blanco se vacían.
  Es un solo paso de deshacer, y es lo que ejecuta el `=` del modo Vim. No funciona en
  Python ni en texto plano, donde las líneas de arriba no pueden decir cuál debería ser
  la sangría.

| Comando de línea | VS Code, Sublime | CUA | IntelliJ |
| --- | --- | --- | --- |
| Insertar línea debajo | `Ctrl+Enter` | `Ctrl+Enter` | `Shift+Enter` |
| Insertar línea encima | `Ctrl+Shift+Enter` | `Ctrl+Shift+Enter` | `Ctrl+Alt+Enter` |
| Completar instrucción | (paleta) | (paleta) | `Ctrl+Shift+Enter` |
| Eliminar línea | `Ctrl+Shift+K` | `Ctrl+Shift+K` | `Ctrl+Y` |
| Seleccionar línea | `Ctrl+L` | (paleta) | (paleta) |
| Aumentar / reducir sangría de líneas | `Ctrl+]` / `Ctrl+[` | (paleta) | (paleta) |

En macOS, `Cmd` ocupa el lugar de `Ctrl` en los mapas de teclado VS Code, Sublime y CUA,
salvo en el Eliminar línea de Sublime, que sigue siendo `Ctrl+Shift+K`. El mapa de teclado
IntelliJ de macOS usa `Shift+Enter`, `Option+Cmd+Enter`, `Cmd+Shift+Enter` y
`Cmd+Backspace`. CUA
deja Seleccionar línea sin asignar porque `Cmd+L` es Ir a la línea en macOS. El mapa de teclado
Emacs deja los comandos de línea a la paleta.

Un **clic derecho fuera de la selección** mueve el cursor al punto del clic y descarta los
cursores adicionales, así que Pegar, Ejecutar/Depurar, los elementos del servidor de lenguaje, las sugerencias
ortográficas y Añadir marcador actúan sobre el sitio donde hiciste clic. Un clic derecho dentro
de una selección la deja como está.

La **navegación por subpalabras** mueve y borra por partes de camelCase y snake_case:
recorrer `getUserName` se detiene en `get`, `User`, `Name`, y los acrónimos se separan
correctamente (`HTMLParser` da `HTML` y `Parser`). No tienen tecla predeterminada, así que
asígnalas desde Ajustes → Atajos de teclado si quieres el `Ctrl+Alt+←/→` de VS Code.

**Convertir sangría** reescribe el espacio en blanco *inicial* de todo el archivo entre
tabulaciones y espacios. La alineación dentro de una línea y el contenido de las cadenas se dejan como están, y
cada dirección deshace la otra. **Convertir en tabulaciones / en espacios** funcionan al
revés, convirtiendo las secuencias de espacio en blanco en cualquier parte de la selección (o del búfer) usando
el ancho de tabulación. **Alinear con regex** rellena con espacios las líneas de una selección para que una expresión
regular quede alineada en una columna, que es como se alinea un bloque de asignaciones con `=`;
solo añade espacios, así que volver a ejecutarlo no cambia nada.

**Copiar con resaltado de sintaxis** pone en el portapapeles una versión HTML con colores
junto al texto plano, así que el código pegado en Slack, un correo o un documento conserva
su resaltado. Está activado de forma predeterminada para las copias normales (Ajustes → Editor →
Portapapeles, o `view.toggleCopyWithHighlighting`) y usa una paleta clara al estilo de GitHub, ya que
el código pegado suele acabar sobre un fondo claro. El comando explícito ignora
tanto el ajuste como el límite de tamaño. El texto plano siempre está también en el portapapeles, así que
pegar en un campo de texto plano no cambia.

## Abreviaturas

Un diccionario de sustitución de texto: define una abreviatura corta que se expande a un texto
más largo. Expande la palabra anterior al cursor cuando quieras con `C-x a e`, o activa el
**modo abreviaturas** (`view.toggleAbbrevMode`) para expandir automáticamente al escribir un
espacio o un signo de puntuación. Define una nueva con `C-x a g`, y gestiona todo el
diccionario en **Ajustes → Abreviaturas** (`abbrev.manage`).

En esa página una expansión puede ocupar varias líneas. Los cambios se aplican a medida que los
haces, sin botón de guardar: la expansión en cuanto dejas de escribir, la
abreviatura en sí cuando pulsas Enter o sales de su campo. **Quitar** pregunta
antes de eliminar una abreviatura. Una abreviatura que repite otra,
sin distinguir mayúsculas, se rechaza con un mensaje y se restaura la anterior, porque
una ocultaría a la otra.

Una abreviatura puede contener signos de puntuación además de letras y dígitos: `;sig`,
`e.g`, `adl-fn`. Cuando más de una abreviatura termina en el cursor, gana la
más larga, así que `adl-fn` se expande como ella misma aunque `fn` también esté definida.

Las mayúsculas que escribes se trasladan a la expansión, así que `btw` da *by the way*, `Btw`
da *By the way* y `BTW` da *BY THE WAY*; una abreviatura en minúsculas conserva
las mayúsculas que haya dentro de su expansión.

Con el modo abreviaturas activado, una abreviatura escrita completa al final de una línea
muestra en qué se convertirá como texto atenuado después del cursor (`btw → by the way`),
igual que un disparador de fragmento. **Tab** la expande al momento, **Esc** oculta la
pista, y escribir un espacio o un signo de puntuación la expande como siempre. La pista forma parte del
autocompletado, así que no aparece mientras el autocompletado está desactivado, y un
disparador de fragmento escrito en el mismo sitio se queda Tab para sí.

## El modelo de edición de Emacs

Más allá del mapa de teclado, Editora implementa los conceptos que busca un usuario de Emacs.
Consulta [La herencia de Emacs](/features/emacs-heritage) para el recorrido completo.

| Función | Teclas |
| --- | --- |
| Kill ring, yank, yank-pop | `C-k` / `M-d` / `M-DEL` …, `C-y`, `M-y` |
| Anillo de marcas, volver a la marca | `C-SPC`, `C-x C-SPC` |
| Restringir / ampliar | `C-x n n` / `d` / `f`, `C-x n w` |
| Rectángulos | `C-x r k` / `M-w` / `y` / `d` / `c` / `o` / `t` / `N` |
| Registros | `C-x r s` / `i` / `SPC` / `j` |
| Reemplazo con consulta, regexp | `M-%`, `C-M-%` |
| Occur | `M-s o` |
| Argumento universal | `C-u` |

El **kill ring** guarda los últimos 120 cortes, y los cortes consecutivos se acumulan en
una sola entrada, así que `C-k C-k C-k` y luego `C-y` restaura las tres líneas. Los cortes se siguen
escribiendo en el portapapeles del sistema, y el texto copiado en otra aplicación tiene prioridad sobre
una entrada antigua del anillo. *Edición: Pegar desde el kill ring…*
elige directamente una entrada más antigua. El anillo es de cada ventana y dura lo que la sesión.

El **anillo de marcas** es de cada búfer. `C-SPC` registra el sitio, `C-x C-SPC` vuelve
por las marcas más antiguas y da la vuelta hasta donde empezaste, y las marcas siguen a su texto
cuando editas por encima de ellas.

**Restringir** (narrowing) limita el propio búfer y es más que un filtro de visualización:
la búsqueda, el reemplazo, las macros y Seleccionar todo solo ven la región. El editor lo indica
donde estás mirando: una franja ámbar encima del texto nombra las líneas
accesibles (*Restringido a las líneas 32–36 de 81*) y tiene un botón **Ampliar**, y el
margen conserva los números de línea del archivo mientras está restringido, así que la primera fila de la región
sigue diciendo 32, no 1. El **Ln** de la barra de estado y los números de fila de la ventana Estructura
cuentan de la misma forma. La insignia ámbar **Restringido · Ampliar** de la barra
de estado también muestra el estado y amplía al hacer clic. Guardar siempre escribe el archivo entero.
El soporte del servidor de lenguaje queda en pausa mientras está restringido, los marcadores, las notas y
los puntos de interrupción dejan de guardarse hasta que amplías, y el historial de deshacer se descarta en el
límite de la restricción (las ediciones hechas mientras está restringido se deshacen con normalidad).

La ventana de herramientas **Estructura** (`tool.structure`) restringe por símbolo con un
interruptor al final de su fila de ordenación: **Restringir al bloque**. Un clic restringe
el editor al bloque propio del símbolo elegido — en un método sangrado, el método
mismo — y activa el modo; si no hay ninguna fila elegida, se usa el bloque alrededor de la
línea del cursor. Un segundo clic vuelve a mostrar el archivo entero y termina el
modo. Mientras está activo, un clic en otro símbolo, o Enter sobre él, restringe a
ese en lugar de solo desplazarse hasta él, así que puedes recorrer un archivo función
a función. Solo una activación restringe: las flechas, el campo de filtro y un
clic derecho seleccionan una fila y mueven el cursor dentro de la región, nada más.
El esquema sigue siendo el del archivo entero mientras está restringido, con los números de línea
del archivo; las filas fuera de la región aparecen atenuadas, y con el modo desactivado, Enter sobre una
amplía y va hasta ella. En Markdown, el interruptor restringe un encabezado a su
sección. Está deshabilitado para un archivo que no se puede restringir y oculto en el modo de interfaz
simple. Desde el teclado, `f` lo alterna mientras el esquema tiene el foco, y el
comando `structure.narrowFold` se puede asignar en cualquier mapa de teclado. El interruptor refleja
el búfer: encendido en ámbar mientras la ventana lo restringió, apagado con un borde ámbar
mientras lo hizo un acorde como `C-x n n` (un clic entonces restringe al bloque
en su lugar). Ampliar por cualquier medio — la insignia, la franja, `C-x n w` — termina el
modo. `C-x n d` y `C-x n f` buscan su definición y su bloque en todo el
documento, como hace Emacs, así que un búfer restringido se puede restringir a la
definición que lo rodea.

Los **rectángulos** actúan sobre las columnas entre el punto y la marca, y cada comando es un solo
paso de deshacer. Son columnas de caracteres, así que una tabulación cuenta como una, y el rectángulo
se recuerda aparte del kill ring, como en Emacs.

Los **registros** guardan un fragmento de texto o un sitio al que volver, cada uno bajo un
nombre de una sola tecla:

| Comando de registro | Comando | Tecla de Emacs |
| --- | --- | --- |
| Copiar la selección a un registro (`C-u` la corta) | `edit.copyToRegister` | `C-x r s` |
| Insertar el texto de un registro, con el cursor delante | `edit.insertRegister` | `C-x r i` |
| Guardar el archivo y la posición del cursor | `edit.pointToRegister` | `C-x r space` |
| Saltar a una posición guardada | `edit.jumpToRegister` | `C-x r j` |
| Listar registros | `edit.viewRegisters` | (paleta) |

Cada comando lee el nombre del registro de la siguiente tecla que pulses, con un aviso
en la línea de estado; Escape, mover el cursor o salir del editor lo cancela.
Saltar abre el archivo de la posición si está cerrado, y una posición guardada sigue
las ediciones de su archivo mientras ese archivo está abierto. Un búfer sin guardar no tiene posición que
guardar. *Editar: Listar registros* los muestra todos en un selector, y elegir uno inserta
su texto o salta a su posición. Los registros duran lo que la sesión, un conjunto por
ventana. Solo el mapa de teclado Emacs los asigna, pero todos los comandos de registro están en la
paleta.

El **reemplazo con consulta** se detiene en cada coincidencia y espera: `y` o Space reemplaza, `n` o
Backspace la omite, `!` reemplaza todas las restantes, `.` reemplaza esta y se detiene, y
`q`, Enter o Escape salen. El modo regexp expande las referencias de grupo `$1`. En el
mapa de teclado Emacs, `M-%` ejecuta el reemplazo con consulta en lugar de abrir el modo de reemplazo
de la barra de búsqueda; los demás mapas de teclado no cambian.

El **argumento de prefijo `C-u`** da al siguiente comando un número: `C-u 5 C-n` baja
cinco líneas, `C-u 3 C-k` corta tres, `C-u 40 -` inserta cuarenta guiones. Un
`C-u` solo vale 4 y repetirlo multiplica por cuatro, los dígitos que lo siguen son ese número,
y `C-g` cancela un argumento a medio escribir. `C-u C-SPC` tiene un caso especial para
volver a la marca. Solo el mapa de teclado Emacs asigna `C-u`.

Algunas partes de Emacs quedan fuera de la adaptación:

- Un número `C-u` repite el siguiente comando. No es un verdadero argumento numérico, así que
  un número negativo no invierte un movimiento.
- Los registros guardan solo texto y posiciones: no hay registros de números, de rectángulos ni
  de configuración de ventanas.
- El anillo de marcas es de cada búfer; no hay un anillo de marcas global entre búferes.
- No hay dabbrev. `M-/` abre el autocompletado en su lugar, como `C-M-i`.

## Manipulación de cadenas

Convierte el **estilo de nombre** de la selección o del identificador bajo el cursor
(camelCase, PascalCase, snake_case, SCREAMING_SNAKE_CASE, kebab-case, dot.case),
con un *Alternar estilo de nombre* que hace pasar un token por los estilos con pulsaciones
repetidas (`edit.case.cycle`) y un *Invertir mayúsculas/minúsculas* (`edit.case.swap`). Las transformaciones
de líneas enteras funcionan sobre la selección o el archivo entero: ordenar de forma ascendente/descendente
(con números en orden numérico, sin distinguir mayúsculas), ordenar por longitud, invertir, barajar, quitar
líneas duplicadas o vacías, y recortar el espacio en blanco final. Cada una es un comando de la
paleta, o puedes llegar a todas desde un único selector con filtro, *Editar: Manipulación
de cadenas…* (`C-c x`).

Junto a ellas hay otras dos ordenaciones: *Ordenar líneas (distingue mayúsculas)*
(`edit.sortLinesCaseSensitive`) usa el orden simple de caracteres, así que las mayúsculas van
antes que las minúsculas y los dígitos se comparan uno a uno, y *Ordenar líneas, únicas*
(`edit.sortLinesUnique`) ordena en orden natural y conserva una de cada línea.

*Conservar líneas que coinciden…* (`edit.keepLines`) y *Quitar líneas que coinciden…*
(`edit.removeLines`) piden una expresión regular y conservan, o quitan, las líneas
que coinciden con ella, en las líneas de la selección o en el archivo entero, como el
keep-lines y el flush-lines de Emacs.

*Incrementar número* (`edit.incrementNumber`, `C-c =`) y *Decrementar número*
(`edit.decrementNumber`, `C-c -`) cambian el número de cada cursor, o el siguiente
de su línea; con una selección, el primer número que contiene. Entienden los
negativos (`x = -1`, mientras que `a-1` es una resta), conservan los ceros a la izquierda (`007`
pasa a ser `008`), conservan las mayúsculas y el ancho de un número hexadecimal (`0x0f` pasa a ser
`0x10`), y manejan números de cualquier tamaño. `C-u 10 C-c =` avanza de diez en diez. Los
mapas de teclado gráficos los dejan a la paleta.

Los comandos de **codificar y decodificar** reescriben el texto seleccionado, en todas las selecciones
a la vez, como un solo paso de deshacer. Necesitan una selección. Si una decodificación no puede leer alguna
de las selecciones, no cambia nada en ninguna parte y la línea de estado lo indica.

| Codificar / decodificar | Comandos | Qué hace |
| --- | --- | --- |
| Base64 | `edit.encode.base64` / `edit.decode.base64` | Los bytes UTF-8 del texto como Base64; al decodificar acepta los alfabetos estándar y seguro para URL e ignora los espacios en blanco |
| URL | `edit.encode.url` / `edit.decode.url` | Codificación por porcentajes, con los espacios como `%20`; al decodificar también lee `+` como un espacio |
| Cadena JSON | `edit.escape.json` / `edit.unescape.json` | Escapa el texto para usarlo dentro de una cadena JSON, sin añadir las comillas |
| HTML | `edit.escape.html` / `edit.unescape.html` | Escapa `&`, `<`, `>`, `"` y `'`; al desescapar conoce las entidades con nombre habituales y todas las numéricas, y deja como están las desconocidas |
| Unicode | `edit.escape.unicode` / `edit.unescape.unicode` | Cada carácter no ASCII como un escape `\uXXXX`, y a la inversa |

## Visor hexadecimal

Abrir un archivo **binario** (un ejecutable, un archivo comprimido, un `.class`, etc.) muestra un
volcado de solo lectura `offset | hex | ASCII` en lugar de texto ilegible. Los PDF y las imágenes
son la excepción: se abren en sus propios visores de páginas e imágenes. Los binarios
se detectan por su contenido, y los archivos grandes muestran su primer tramo con una
nota de truncado. *Ver: abrir como hexadecimal* (`view.openAsHex`) fuerza a abrir en hexadecimal los
bytes de cualquier archivo, y *Ver: abrir como texto* vuelve atrás.

El menú contextual del volcado tiene **Copiar** y **Seleccionar todo**, y Editar → Copiar y
Seleccionar todo, con sus teclas, actúan sobre él mientras tiene el teclado. Su pestaña es una
pestaña como cualquier otra: tiene el menú de pestaña completo, se puede fijar, y **Reabrir pestaña
cerrada** la recupera en hexadecimal.

![sample.bin abierto en solo lectura en el visor hexadecimal: una columna de desplazamiento, dieciséis bytes por fila en hexadecimal y los caracteres imprimibles a la derecha](/screenshots/docs/hex-viewer.png "Un archivo binario se abre como un volcado de desplazamiento, hexadecimal y ASCII.")

## Solo lectura y modo Visualización

Alterna un búfer a solo lectura con `C-x C-q` para que no se pueda editar por accidente.
La escritura y los comandos de edición se bloquean, mientras que el resaltado, el plegado, la búsqueda y
la copia siguen funcionando. Un archivo que no se puede escribir en disco se abre en solo lectura
automáticamente, y nunca se reemplaza sin avisar: Guardar pregunta antes (una vez por archivo),
y el guardado automático informa de que no puede escribir. Una **franja del modo Visualización**, al estilo de Word, se acopla encima del editor con
un botón *Activar edición* cuando el archivo se puede escribir, y mientras está en solo lectura,
**Space** avanza una página y **Backspace** retrocede una página, como en un paginador.

Algunos archivos son lentos o arriesgados de editar, así que la primera vez que una pestaña carga uno
se abre en el modo Visualización, y la franja dice por qué:

- **Un archivo de 200.000 líneas o más**, o de 16 MB o más. Se abre en
  [modo de archivo grande](/docs/troubleshooting#performance), que no guarda deshacer.
- **Un archivo con una línea de un millón de caracteres o más** (1.048.576). Una línea así
  es demasiado ancha para maquetarla rápido, así que el archivo también se abre sin deshacer.
- **Código minificado o generado**: un archivo de al menos 100.000 caracteres cuyas
  líneas tienen de media 500 caracteres o más, como `dist/bundle.min.js`. Conserva
  el deshacer. Markdown, Typst, el texto plano, los registros, CSV y TSV, Markwhen y los diffs nunca
  cuentan como minificados, ya que sus líneas largas son párrafos o registros.

**Activar edición** hace editable el archivo, y recargarlo no lo devuelve
al modo Visualización. Mientras un archivo editable no tiene deshacer, la barra de estado dice
**Editable, sin deshacer**; su descripción emergente dice por qué, y al hacer clic el archivo vuelve a ser
de solo lectura. Consulta [Archivos sin deshacer](/docs/undo-history#files-without-undo)
para ver cómo se protegen ahí las ediciones masivas.

![Un archivo de texto de solo lectura en disco, abierto con la franja del modo Visualización encima: Este archivo está abierto solo para verlo, Espacio avanza una página, Retroceso retrocede una página, y Solo lectura en disco (sin permiso de escritura) a la derecha; la barra de estado dice Solo lectura](/screenshots/docs/view-mode.png "Un archivo sin permiso de escritura se abre en el modo Visualización, y la franja dice por qué.")

En los archivos locales existentes, Guardar escribe un reemplazo preparado y solo lo pone
en su sitio cuando el contenido nuevo completo está listo. Si Editora no puede crear un
archivo de preparación seguro, Guardar falla sin tocar los bytes existentes. Un
archivo con enlaces duros, o uno que pertenece a otro usuario, se escribe en su lugar directamente, así que
todos los nombres del archivo reciben el contenido nuevo y se conserva su propietario.

Un archivo cuya codificación Editora no puede detectar, como un archivo Shift_JIS o GBK,
se abre sin perder ni un byte, con su codificación en el color de advertencia; consulta
[Codificaciones de archivo](/docs/workspace#file-encodings).

## Espacios en blanco y la regla de columna

La tarjeta **Visualización** de Ajustes → Editor activa o desactiva los marcadores de espacios en blanco, las
reglas, las guías de sangría, el minimapa y los números de línea. Se dibujan como
capas ligeras solo para las líneas visibles, así que siguen siendo baratas en
archivos grandes. Las demás tarjetas de la página son **Edición** (cursores múltiples, renombrado y
cierre automático de etiquetas, [comprobaciones de marcado HTML](/docs/html#markup-checks),
autorelleno, el índice de símbolos del proyecto),
**Portapapeles**, **Indentación**, **Guardado** (guardado automático, guardar como administrador),
**Rendimiento**, **Registros**, **CSV**, **Vistas previas de archivos** y **Exportación e impresión**.
Mientras el modo de interfaz simple está activado, la tarjeta Visualización indica que los números de línea, el
minimapa y las guías de sangría siguen ocultos digan lo que digan sus interruptores.

Las **reglas** son líneas verticales en las columnas que elijas, 80 de forma predeterminada. En Ajustes →
Editor, **Reglas** acepta una lista (`80, 120`; en blanco para ninguna) y **Reglas por
lenguaje** acepta listas que la reemplazan para un tipo de archivo
(`java: 100; python: 79, 88`; un tipo de archivo sin nada después de los dos puntos no tiene reglas). Los nombres son los
tipos de archivo de la lista **Tipos de archivo** de la página Ortografía (`java`, `python`,
`shell`…), con mayúsculas o minúsculas; se guardan en minúsculas. Un texto que no se puede
leer, como una columna por encima de 1000 o un nombre que no tiene ningún tipo de archivo, pone el campo
en rojo con el motivo en su descripción emergente, y no se guarda nada hasta que lo corrijas. Las dos
filas aparecen atenuadas mientras **Mostrar reglas** está desactivado. Desde la paleta,
*Editor: Establecer reglas…* (`editor.setRulers`) establece la lista global y *Editor: Establecer
reglas para este lenguaje…* (`editor.setLanguageRulers`) establece las del lenguaje del archivo actual,
donde una respuesta en blanco vuelve a las reglas globales. Un
`.editorconfig` puede mover la primera regla u ocultarlas todas; consulta
[Reglas y max_line_length](/docs/editorconfig#rulers-and-max_line_length).
*Ver: Alternar reglas* (`view.toggleColumnRuler`) las muestra u oculta.

Las **guías de sangría** son líneas verticales tenues en cada nivel de sangría, que continúan
a través de las líneas en blanco y saltan las líneas plegadas, en un color que sigue al
tema. Cada guía se sitúa en la columna donde empieza el texto de su nivel, medida
a partir del texto tal como está maquetado: sigue al texto cuando los números de línea se hacen más
anchos o se desactivan y cuando cambia la fuente, y cae en las tabulaciones
de un archivo sangrado con tabulaciones y en los espacios de una fuente proporcional. Cuando te desplazas
de lado, se oculta una guía cuya columna ha pasado por debajo de los números de línea. Están
activadas de forma predeterminada; desactívalas en Ajustes → Editor o con *Ver: Alternar
guías de sangría* (`view.toggleIndentGuides`). Están ocultas en el modo Zen, el modo de interfaz
simple y el modo de archivo grande.

### Ajuste de línea

El ajuste de línea se configura por tipo de archivo. Markdown y el texto plano ajustan las líneas largas
al ancho del editor de forma predeterminada, porque sus líneas son párrafos; el código no,
y en su lugar se desplaza de lado. Cada uno tiene su propia fila en **Ajustes → Editor →
Visualización**:

| Fila de ajustes | Se aplica a | Predeterminado |
| --- | --- | --- |
| Ajustar líneas largas en código | Todos los lenguajes salvo Markdown y texto plano | Desactivado |
| Ajustar líneas largas en Markdown y texto plano | Markdown y texto plano | Activado |

*Ver: Alternar ajuste de línea* (`view.toggleWordWrap`, sin tecla predeterminada) cambia la fila
que rige el archivo que tienes delante, y la barra de estado dice cuál ha cambiado.

Un búfer que recibe una línea de 10.000 caracteres o más, o una secuencia de 2.000
caracteres sin ningún espacio (un archivo minificado, una URI `data:` pegada), se queda
sin ajustar, porque ajustar ese texto es muy lento. *Ver: Alternar ajuste de línea*
ajusta ese búfer de todos modos.

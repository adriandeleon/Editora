---
title: Fragmentos y plantillas
description: "Expande código repetitivo con fragmentos de tabuladores y crea archivos nuevos a partir de plantillas."
source: 8aca0b1f1e29
---

Editora tiene dos formas relacionadas de dejar de reescribir código repetitivo: los **fragmentos** para
expansiones dentro del texto, y las **plantillas de archivo** para archivos nuevos completos. Las dos tienen
sintaxis distintas: el cuerpo de un fragmento usa la sintaxis de tabuladores de VS Code / TextMate,
y el cuerpo de una plantilla es un archivo con marcadores `${variable}` con nombre.

## Fragmentos

Escribe un activador y pulsa **Tab**, o elige uno de la lista **Fragmento: Insertar…**
(`C-c i`). Una vez expandido:

- Los marcadores vienen preseleccionados para que puedas escribir encima.
- **Tab** / **Shift-Tab** recorren los campos, y los reflejos se actualizan en vivo.
- Un campo de elección muestra una lista desplegable.
- `$0` es donde queda el cursor cuando terminas.
- Cada campo está recuadrado, los reflejos van subrayados y la posición final del cursor
  está marcada. La barra de estado muestra dónde estás, como en **Fragmento 2/3**.
- **Esc**, un clic en ese segmento de la barra de estado o **Fragmento: Abandonar los tabuladores**
  (`snippets.endSession`) abandona los campos y conserva el texto. Mover el cursor
  fuera de los campos hace lo mismo, así que Tab vuelve a sangrar.

Los cuerpos usan la sintaxis estándar: `$1`, `${1:default}`, reflejos (un número
repetido), elecciones `${1|a,b|}` y [variables](#snippet-variables). Se incluyen fragmentos
para 35 lenguajes, además de un conjunto global que se aplica a todos los archivos. El conjunto
de TypeScript se aplica también a los archivos JSX y TSX.

![El selector Insertar fragmento sobre un archivo Java: cada activador (main, psvm, cmain, class, interface, record, enum, sealed, package, import, ctor, method) con su descripción y una vista previa de su cuerpo](/screenshots/docs/snippet-picker.png "Fragmento: Insertar… enumera los fragmentos del lenguaje del archivo, cada uno con su activador y una vista previa.")

### Expandir con Tab

Un activador puede ser una palabra (`fori`), un token con puntuación (`#include`) o hasta
tres palabras (`else if`). Tab no expande un activador dentro de un comentario o de una
cadena, ni en un archivo CSV/TSV; ahí sangra como siempre. Un nombre escrito justo
después de un `.` es un miembro, no un activador, así que Tab después de `self.property`,
`re.match` u `os.s` nunca expande un fragmento, en ningún lenguaje.

En Markdown y en texto plano, donde activadores como `code`, `link`, `bold` o
`note` son también palabras corrientes, Tab tiene cuidado de no expandir uno en mitad
de una frase:

- Un fragmento que forma un bloque propio (un encabezado, una cita o un aviso, una lista,
  una tabla, un bloque delimitado o cualquier cosa de varias líneas) solo se expande cuando su
  activador empieza la línea, después de cualquier sangría o de las marcas de cita `>`.
- Un activador formado solo por letras solo se expande cuando está solo en su línea.
  Uno con dígitos o puntuación (`h2`, `;sig`), o uno pegado al
  carácter anterior (`(code`), se expande en cualquier sitio.

La ventana de autocompletado sigue ofreciendo el fragmento en mitad de una frase, así que puedes elegirlo
ahí.

Un activador escrito entero va por delante de las demás sugerencias. En Markdown y
texto plano no se muestra encima ninguna sugerencia del diccionario ni sugerencia de IA en línea, así que Tab
expande el fragmento. Con un servidor de lenguaje, el fragmento del activador es la primera
fila, resaltada, de la lista de autocompletado, así que Tab o Enter lo toman.

Los fragmentos incluidos `date` y `time` son palabras corrientes, así que Tab por sí solo los
deja tal cual. Se ofrecen en la ventana de autocompletado y en la lista **Fragmento: Insertar…**,
y en Markdown y texto plano como sugerencia en línea al final de una
línea (`date → Current date (YYYY-MM-DD)`), que Tab acepta.

### Fragmentos de shell

Los fragmentos de shell incluidos se adaptan al script en el que se expanden. En un script cuya
línea `#!` nombra un shell POSIX sin el `[[ ]]` de bash (`sh`, `dash`, `ash` o
`posh`), `if`, `elif`, `while` y `until` escriben su condición como `[ condition ]`
en lugar de `[[ condition ]]`. Sin línea `#!`, el script se trata como bash.

Los activadores incluyen `if`, `elif` (también `elseif`), `else`, `for_in`, `for_i`,
`while`, `until`, `case`, `function`, `arith` (también `expr`, para `$(( … ))`),
`echo`, `read` y `break`. El fragmento `case` pone cada `;;` al nivel del
cuerpo de su elemento, como sangra el editor uno que escribes tú.

Varios de estos activadores son también palabras clave del shell. Por eso, en un script de shell,
**Enter** sobre una fila de autocompletado que solo repite la palabra que acabas de escribir cierra
la ventana emergente y empieza una línea nueva: escribir `else`, hacer una pausa y luego pulsar Enter
da una línea nueva, no el fragmento `else`. **Tab** sigue expandiéndolo, y Enter
sigue tomando una fila más larga como `elseif`.

**Ajustes → Fragmentos → Expandir fragmentos con Tab** (activado de forma predeterminada; también **Ver:
Alternar expansión de fragmentos con Tab**, `view.toggleSnippetTabExpansion`) desactiva por completo la
expansión con Tab. Entonces los fragmentos solo salen de la ventana de autocompletado y de
**Fragmento: Insertar…**.

### Fragmentos de Python

Los fragmentos de Python incluidos cubren las sentencias habituales: `def` y `defs` (un
método con `self`), `deft` y `defst` (con tipo de retorno), `class`, `classd`
(con una clase base) y `classi` (con un docstring y un `__init__`), `if`,
`elif`, `else`, `ifelse`, `ifmain` (la guarda `if __name__ == "__main__":`),
`for`, `forr` (sobre un `range`), `while`, `with`, `try`, `trya`, `tryf` y
`tryef` (con bloques `else` y `finally`), `except`, `exceptas`, `match`,
`case`, `casew` (el comodín `case _:`), `lambda`, `property`, `import` y
`fromim`. Los cuerpos de `except` vuelven a lanzar con un `raise` sin argumentos, que conserva la
traza original. `#env` escribe una línea `#!/usr/bin/env python3`, y `#cell`
y `#mark` escriben marcadores de celda `# %%`.

Algunos escriben un trozo de línea: `self` escribe `self.`, `dunder` un
nombre al estilo de `__init__` con el nombre seleccionado, `doc` un docstring cuyas comillas de cierre
quedan en la línea siguiente y `##` uno de una sola línea, y `#ignore` un comentario `# pyright: ignore[]`
con el cursor entre los corchetes. Ningún activador de Python es un solo carácter, así que
Tab después de una `s` o un `#` sueltos sangra.

Varios llevan el nombre de una palabra clave (`try`, `if`, `for`). Cuando la
ventana emergente enumera un fragmento que solo repite la palabra que escribiste, Enter termina la línea
como siempre; pulsa Tab para expandir el fragmento.

### Fragmentos de Java

Los fragmentos de Java incluidos cubren:

- **Declaraciones:** `class`, `interface`, `record` y `enum` con el nombre del
  archivo, `sealed` (una interfaz sellada con dos implementaciones de record),
  `package` (el paquete de la carpeta bajo `src/main/java` o
  `src/test/java`), `import`, `ctor` (un constructor para la clase del archivo),
  `main` (también `psvm`) y `cmain` (el `void main()` de un archivo de código fuente
  compacto).
- **Métodos y campos:** `method`, `static_method` y `field` (cada uno con una
  elección de modificador de acceso), `private_method`, `public_method`,
  `protected_method`, `private_static_method`, `public_static_method`,
  `private_field`, `protected_field`, `public_field`, `const` (también `psf`, una
  constante `static final`) y `new`.
- **Salida y registro:** `sysout` (también `sout`), `soutv` (un valor con su
  nombre), `souf` (también `printf`), `syserr` (también `serr`), `ioprintln` (también
  `iop`) e `ioreadln` para la clase IO de JDK 25, `logger` (un campo `System.Logger`,
  sin ninguna dependencia) y `slf4j` (un campo de logger de SLF4J con sus
  imports).
- **Sentencias:** `if`, `ifelse`, `ifnull` (también `ifn`), `ifnotnull` (también
  `inn`), `instanceof` (también `inst`, con una variable de patrón), `switch` (con
  casos de flecha), `switchexpr` (también `sw`), `fori`, `forr` (en cuenta atrás),
  `foreach` (también `iter`), `formap` (sobre las entradas de un mapa), `while`,
  `dowhile`, `try_catch`, `try_finally`, `try_resources` (también `twr`), `throw`
  (también `thr`) y `synchronized`.
- **Expresiones e hilos:** `lambda`, `stream` (una canalización de filter, map y toList),
  `textblock` (también `tb`), `vthread` (inicia un hilo virtual) y
  `vexecutor` (un ejecutor de un hilo virtual por tarea, que se cierra al terminar).
- **JUnit 5:** `test`, `ptest` (una prueba parametrizada), `beforeeach`,
  `aftereach` y `assertthrows`.

**Rodear con.** Selecciona líneas completas y elige `if`, `ifelse`, `ifnull`,
`ifnotnull`, `fori`, `forr`, `foreach`, `while`, `dowhile`, `try_catch`,
`try_finally`, `try_resources` o `synchronized`, y las líneas pasan a ser el
cuerpo del bloque, con la sangría ajustada. **Código ▸ Rodear con…**
(`snippets.surround`; Ctrl+Alt+T, ⌥⌘T en macOS, en el mapa de teclado IntelliJ) enumera
solo los fragmentos que rodean una selección; sin nada seleccionado rodea la
línea actual, y una selección de varias líneas rodea las líneas completas que
toca. Esc devuelve el cursor y la selección que tenías. **Fragmento: Insertar…**
(Ctrl+J, ⌘J en macOS, en el mapa de teclado IntelliJ) ofrece los mismos fragmentos entre todos
los demás, y sin nada seleccionado se expanden como siempre. Cualquier fragmento que
use `$TM_SELECTED_TEXT` rodea una selección de la misma forma: el valor de una variable
de varias líneas toma la sangría de la línea en la que está.

El servidor de lenguaje de Java ofrece plantillas propias con algunos de los mismos
nombres (`sysout`, `fori`, `try_catch` y otros). Una plantilla del servidor que se llama como
uno de tus fragmentos, incluido o propio, se deja fuera de la lista de autocompletado,
así que la ventana emergente muestra una sola fila para el activador: el fragmento que expande Tab.

### Fragmentos de HTML

Los fragmentos de HTML cubren los elementos por su nombre (`div`, `ul`, `table`, `form`,
`video` y el resto), además de `div.`, `div#` y `div.#` (y lo mismo para `p`,
`ul` y `ol`) para un elemento con una clase, un id o ambos.

- `!` y `html5` insertan una página completa. El primer campo es el valor de `lang`
  (`en`), y el cursor termina en el `<body>`. `html5` además enlaza una hoja de estilos.
- `doctype` inserta `<!DOCTYPE html>`, y `link` un enlace a una hoja de estilos
  (`<link rel="stylesheet" href="">`).
- Los elementos obsoletos (`big`, `command`, `keygen`, `menuitem`) no se ofrecen.

En una página HTML, los fragmentos que se ofrecen dependen de dónde escribes: fragmentos de CSS
dentro de un `<style>`, fragmentos de JavaScript dentro de un `<script>`, y ninguno
dentro de una etiqueta, así que `col` en una hoja de estilos ofrece `color` en lugar de `<col>`.
Dónde estás se determina leyendo hacia atrás hasta la etiqueta de apertura `<script>` o `<style>`, hasta
100.000 caracteres atrás, así que un script en línea largo también cuenta. Las plantillas HTML
(Jinja, Twig, ERB…) y los archivos Handlebars reciben los fragmentos de HTML. Donde ningún
fragmento coincide, Tab expande una [abreviatura de Emmet](/docs/html#emmet).

### Fragmentos de XML

Los 25 fragmentos de XML cubren:

- **Marcado:** `?xml` (la declaración XML), `tag` (un elemento cuyo nombre se
  refleja en la etiqueta de cierre), `tagc` (de cierre automático), `taga` (con un atributo),
  `tagb` (su contenido en líneas propias con sangría), `attr`, `comment`, `cdata` y
  `pi` (una instrucción de procesamiento).
- **Vincular una gramática:** `xsi` (un XSD sin espacio de nombres de destino), `xsins` (un
  XSD con espacio de nombres de destino), `xml-model` (un esquema RELAX NG u otro) y
  `doctype` (una DTD externa).
- **XSD:** `xsschema`, `xselement`, `xscomplex` (un elemento con un tipo complejo
  y una secuencia), `xsattribute` y `xssimple` (un tipo simple restringido a una
  enumeración).
- **XSLT:** `xslstylesheet`, `xsltemplate`, `xslvalue`, `xslforeach`, `xslif`,
  `xslchoose` y `xslapply`.

`tag`, `taga`, `tagb`, `comment`, `cdata`, `xscomplex`, `xsltemplate`,
`xslforeach`, `xslif` y `xslchoose` rodean la selección, así que **Rodear con**
funciona en XML: selecciona unas líneas y rodéalas con un elemento, un comentario, CDATA o
un bloque XSLT.

### Fragmentos de pom de Maven

Un `pom.xml` (o cualquier archivo que
[se previsualiza como un pom](/docs/previews#maven-poms)) recibe sus propios fragmentos además de
los de XML: `dep` (una dependencia con grupo, artefacto y versión), `depm` (una
dependencia sin versión, gestionada por un padre o un BOM), `dept` (una
dependencia con ámbito de prueba), `bom` (una importación de BOM para `<dependencyManagement>`),
`plugin` (un plugin con un bloque `<configuration>`), `exec` (una `<execution>`
que vincula un objetivo a una fase), `profile` (un perfil activado por una propiedad),
`prop` (una entrada de `<properties>` cuyo nombre se refleja en la etiqueta de cierre),
`module` y `repo`. Están en `maven-pom.json`, así que los tuyos van en
`snippets/maven-pom.json`.

### Variables de fragmentos

Una variable se escribe `$NAME` o `${NAME}`, y `${NAME:default}` proporciona un
valor para cuando está vacía. Un `$name` que Editora no conoce se queda en el texto tal como
se escribió.

| Variables | Valor |
| --- | --- |
| `TM_FILENAME`, `TM_FILENAME_BASE`, `TM_DIRECTORY`, `TM_FILEPATH` | El nombre del archivo, el nombre sin extensión, la carpeta y la ruta completa |
| `RELATIVE_FILEPATH` | La ruta del archivo relativa al proyecto |
| `WORKSPACE_NAME`, `WORKSPACE_FOLDER` | El nombre y la carpeta del proyecto abierto en la ventana del fragmento (vacíos si no hay ninguno, y en un búfer sin título) |
| `TM_SELECTED_TEXT`, `SELECTION` | La selección en el momento de insertar el fragmento |
| `TM_CURRENT_LINE`, `TM_CURRENT_WORD` | La línea y la palabra en el cursor |
| `TM_LINE_INDEX`, `TM_LINE_NUMBER` | La línea del cursor, contada desde 0 y desde 1 |
| `CLIPBOARD` | El texto del portapapeles |
| `CURRENT_YEAR`, `CURRENT_YEAR_SHORT`, `CURRENT_MONTH`, `CURRENT_MONTH_NAME`, `CURRENT_MONTH_NAME_SHORT`, `CURRENT_DATE`, `CURRENT_DAY_NAME`, `CURRENT_DAY_NAME_SHORT` | Partes de la fecha de hoy |
| `CURRENT_HOUR`, `CURRENT_MINUTE`, `CURRENT_SECOND`, `CURRENT_SECONDS_UNIX`, `CURRENT_TIMEZONE_OFFSET` | Partes de la hora actual |
| `UUID`, `RANDOM`, `RANDOM_HEX` | Un UUID aleatorio, seis dígitos aleatorios, seis dígitos hexadecimales aleatorios |
| `LINE_COMMENT`, `BLOCK_COMMENT_START`, `BLOCK_COMMENT_END` | Los marcadores de comentario del lenguaje del archivo |

### Tus propios fragmentos

Los fragmentos de usuario están en tu carpeta de configuración, en `snippets/<language>.json` (o
`global.json`). Los fragmentos se combinan por nombre en el orden incluidos, complementos, usuario,
así que tu fragmento sustituye a uno incluido o de un complemento con el mismo nombre. Cuando dos
fragmentos comparten un activador, ambos siguen en la ventana de autocompletado y en el selector, y
Tab expande el tuyo antes que el de un complemento o uno incluido. Tres comandos los
gestionan:

- **Fragmento: Gestionar…** abre **Ajustes → Fragmentos**, donde los añades, editas y
  eliminas sin tocar el JSON. La lista tiene un filtro y una columna de activadores,
  y el selector **Lenguaje** enumera todos los lenguajes que Editora conoce, así que
  puedes empezar fragmentos para un lenguaje que todavía no tiene ninguno.
- **Fragmento: Editar fragmentos del usuario…** abre el archivo del lenguaje actual. Se
  recarga al guardarlo.
- **Fragmento: Recargar fragmentos** recoge los cambios sin reiniciar.

La página Fragmentos no tiene botón Guardar. Un cambio se aplica cuando pulsas Enter,
cuando sales del campo o un momento después de dejar de escribir. Un **Nombre** nuevo
solo se aplica con Enter o al salir de ese campo, así que un nombre a medio escribir nunca
cambia el nombre del fragmento. **Eliminar** pregunta antes de borrar uno de tus fragmentos. Un
activador no puede contener espacios, porque Tab nunca podría expandirlo: el
campo **Activadores** se pone en rojo y dice por qué, y no se guarda nada hasta que lo corriges.

Un cambio en la página Fragmentos reescribe todo el archivo del lenguaje como JSON plano,
así que se pierden los comentarios que tuviera. Cuando el archivo tiene comentarios, Editora pregunta antes
del primer cambio; **No** no escribe nada y deja el archivo como estaba. Para conservar
tus comentarios, edita el archivo con **Fragmento: Editar fragmentos del usuario…**.

El formato es el JSON de fragmentos de VS Code, y el lector es tolerante con
los archivos del mundo real. Un fragmento puede tener varios activadores: un `prefix` que sea un array en el
JSON, o una lista separada por comas en el campo **Activadores** de los Ajustes. Un campo `scope`
(una lista separada por comas de ids de lenguaje) limita un fragmento a esos
lenguajes. Un archivo con un error se notifica con su nombre, el motivo y la
línea, y solo se omite la entrada incorrecta.

Un archivo de fragmentos que escribe Editora lleva `"schemaVersion": 1`, que indica en qué
formato está. Un archivo sin él se carga como antes y recibe la marca la próxima
vez que Editora lo guarda. Un archivo de fragmentos escrito por un Editora más reciente en un formato más
nuevo no se carga: se deja exactamente como está, se guarda una copia a su lado
(`java.json.v2.bak`, por ejemplo), se rechaza guardar en él y la
[Sincronización de ajustes](/docs/settings-sync) no lo combina.

### Cambiar o desactivar un fragmento incluido

Los fragmentos incluidos aparecen en **Ajustes → Fragmentos** junto a los tuyos. Editar uno
guarda tu propia versión con el mismo nombre, que sustituye al fragmento incluido
en todos sus activadores; **Eliminar** recupera el incluido. **Desactivar**
apaga un fragmento sin borrar nada, y **Activar** lo restablece. En
el JSON, un fragmento incluido desactivado es una entrada con el nombre de ese fragmento y
`"disabled": true`.

## Plantillas de archivo

**Nuevo archivo desde plantilla** (`C-c C-n`, también un botón de la barra de herramientas) crea un archivo,
o todo un conjunto de archivos, a partir de una plantilla reutilizable. Un selector elige la
plantilla y muestra de dónde viene cada una (incluida, tuya o de un complemento), y luego
un pequeño asistente pide las variables que declara y que Editora no puede rellenar
por sí mismo.

![El selector Nuevo archivo desde plantilla: Java Class, Java Compact Source, HTML Page, Markdown Document, Python Script, Node.js Script, Shell Script, Zsh Script, JUnit 5 Test y más, cada una marcada como Incluida y con una descripción](/screenshots/docs/template-picker.png "Nuevo archivo desde plantilla muestra de dónde viene cada plantilla y qué crea.")

Editora incluye 37 plantillas:

- **Código:** una clase Java, un archivo de código fuente compacto de Java, una prueba de JUnit 5, un script
  Java con shebang (un archivo sin extensión que el lanzador `java` ejecuta directamente), un
  `pom.xml` de Maven (con la forma de quickstart: Java 21, JUnit 5 a través de su BOM,
  Surefire 3), un script de Python, un módulo de pruebas de pytest, un script de Node.js, scripts de shell
  y de Zsh, una página HTML (**HTML Page**) y una página HTML con una
  hoja de estilos que enlaza (**HTML Page + CSS**), ambas con `<!DOCTYPE html>`,
  `UTF-8` y la meta viewport.
- **XML:** un XML Schema (XSD) con un espacio de nombres de destino y un elemento, una hoja de estilos
  XSLT con la plantilla de identidad, y un documento XML vinculado a un esquema
  (`xsi:noNamespaceSchemaLocation`), para que el
  [servidor de XML](/docs/xml#language-server) lo valide y lo complete desde el principio.
- **Archivos que Editora previsualiza o ejecuta:** un documento Markdown, un documento Typst
  (solo, o con la configuración de página en un `template.typ` reutilizable), un diagrama
  Mermaid, una línea de tiempo de Markwhen, y peticiones HTTP con comprobaciones `@assert` y `@capture`
  junto con archivos de entorno de dev y prod.
- **Escritura:** un README, un registro de cambios en formato Keep a Changelog, un
  registro de decisiones de arquitectura, una entrada de blog con front matter YAML y notas
  de reunión.
- **Archivos de proyecto:** la licencia MIT (con el año actual y tu nombre de autor) y
  la licencia Apache 2.0, archivos `.gitignore` para Java, Python y Node, un
  `.editorconfig`, plantillas de issue y de pull request de GitHub, y un Dockerfile
  de Java multietapa, solo o con un `compose.yaml` y un `.dockerignore`.
- **Proyectos:** un proyecto de Python y un proyecto de Node.js con TypeScript (que instala
  TypeScript 5.9; consulta [por qué](/docs/javascript-typescript#language-server)). El
  `npm start` del proyecto de TypeScript ejecuta `tsx src/index.ts`, y su `npm test`
  ejecuta `node --import tsx --test` sobre los archivos `src/**/*.test.ts`; `tsx`,
  `typescript` y `@types/node` son sus dependencias de desarrollo, y `npm run build` compila en
  `dist/` con `tsc`.

Todos los campos que muestra el asistente empiezan rellenos, así que pulsar **Crear** sin
cambiar nada da un archivo que funciona.

### Sintaxis de las plantillas

El cuerpo de una plantilla es un archivo, no un fragmento. Exactamente tres formas son especiales, en un
cuerpo, un nombre de archivo o una ruta:

| Forma | Significado |
| --- | --- |
| `${variable}` | Una variable: una integrada, o una que pide el asistente |
| `${variable:default}` | Lo mismo, con el valor que se usa cuando nada proporciona uno. El asistente lo rellena de antemano. |
| `${cursor}` | Dónde queda el cursor cuando se abre el archivo. Se quita del texto. |

Todo lo demás se escribe tal cual: `$1`, `$HOME`, `$@`, `${arr[0]}`, `$(date)`
y las barras invertidas son literales, así que el contenido de shell y de awk no necesita escapes. Para
escribir un `${name}` literal, duplica el dólar: `$${name}`.

Estas variables se rellenan por ti en lugar de pedirse: `${author}`,
`${projectName}`, `${packageName}`, `${packageDeclaration}`, `${fileName}`,
`${baseName}`, `${extension}`, `${date}`, `${year}` y `${time}`.
`${packageDeclaration}` es una línea `package x.y;` completa seguida de una línea en blanco,
o nada cuando el archivo está fuera de un paquete. Las variables de fragmentos que empiezan
por `TM_` o `CURRENT_` también funcionan en las plantillas.

### El asistente

El asistente pide todas las variables que no son integradas, además de las integradas que
no puede deducir. Eso incluye el nombre principal de la plantilla (el nombre de la clase, el
nombre base del archivo o el paquete) cuando el nombre de archivo depende de él, y el
nombre del proyecto cuando no hay ningún proyecto abierto. Los campos tienen etiquetas legibles: una plantilla
puede proporcionar las suyas y, si no, un nombre como `issueTitle` se muestra como *Issue
title*.

El asistente tiene un campo **Carpeta** (con un botón Examinar…). En una plantilla de un solo archivo
es opcional: déjalo en blanco para crear un búfer sin guardar, o elige una
carpeta para escribir el archivo en el disco. Una plantilla de varios archivos requiere una carpeta.
Invocar **Nuevo → Desde plantilla…** desde el menú contextual de una carpeta del proyecto
rellena de antemano esa carpeta. Los dos flujos son también los comandos `template.new` y
`template.newInFolder`.

Antes de escribir nada, el asistente enumera los archivos que ya existen en la
carpeta. Se conservan tal cual; pulsar **Crear** otra vez crea solo los
que faltan. Una plantilla nunca sobrescribe un archivo. Al terminar, se abre el archivo que
contiene `${cursor}` con el cursor en ese punto.

Los archivos creados terminan con un salto de línea y siguen el
[`.editorconfig`](/docs/editorconfig) del proyecto: sus finales de línea, y su
`indent_style` y su `indent_size`. Los cuerpos de las plantillas se escriben con niveles de cuatro
espacios, y cada nivel se convierte en un tabulador o en el número de espacios configurado. Un
script de shell es la excepción para los finales de línea: siempre se escribe con LF,
porque bash no puede ejecutar un script con finales de línea CRLF.

La plantilla **Node.js Script** escribe un archivo `.js` con un shebang `#!/usr/bin/env node`
y un `async function main(args)`. Un error lanzado desde `main` se
imprime y establece un código de salida distinto de cero. Se ejecuta desde su ▶ del margen (consulta
[Scripts de Node.js](/docs/javascript-typescript#running)). **Nuevo ▸ Scripts ▸
Node.js** en el menú contextual del árbol Proyecto crea el mismo tipo de archivo
sin el asistente.

Un archivo que empieza por `#!`, como los scripts de shell, de Zsh y de Node.js, se
crea ejecutable en Linux y macOS. En un sistema de archivos sin ese permiso
(Windows, FAT, algunas unidades de red), la barra de estado lo dice: ejecuta el script con
su intérprete (`bash tool.sh`) y márcalo como ejecutable en Git con
`git update-index --chmod=+x tool.sh`.

### Paquetes de Java

Una plantilla de Java creada en una carpeta recibe el paquete de esa carpeta. Editora
busca una carpeta `src/main/java` o `src/test/java` por encima del archivo, o un `src`
simple justo debajo de la raíz del proyecto, y lee el paquete de la ruta que hay por debajo.
La búsqueda se detiene en la raíz del proyecto, y carpetas como
`src/main/resources` no son raíces de código fuente. La plantilla Java Class escribe la
línea `package` correspondiente, o ninguna fuera de un paquete.

### Tus propias plantillas

Deja archivos JSON de plantilla en tu carpeta de configuración, en `templates/`. El nombre del archivo
sin `.json` es el id de la plantilla, y las plantillas se sustituyen unas a otras por id en
el orden incluidas, complementos, usuario. El nombre de autor que usa `${author}` sale de
**Ajustes → Plantillas → Autor** (de forma predeterminada es tu usuario del sistema operativo).

- **Plantilla: gestionar…** abre **Ajustes → Plantillas** para añadir, editar o eliminar
  plantillas de un solo archivo, incluidas las que proporcionan los complementos. Editar una plantilla incluida
  o de un complemento guarda en tu carpeta `templates/` una copia que la sustituye;
  **Eliminar** pregunta primero, borra tu copia y vuelve la original. No hay
  botón Guardar: un cambio se aplica con Enter, al salir del campo o un
  momento después de dejar de escribir. El **Id** es el nombre del archivo, así que solo se aplica
  con Enter o al salir de él, y un Id en blanco conserva el anterior.
- **Plantilla: Editar plantillas de usuario…** (`template.editUser`) abre una lista: elige
  una de tus plantillas para abrirla como JSON, elige **Nueva plantilla…** para un archivo
  de partida, o elige **Personalizar** en una plantilla incluida o de un complemento para copiarla a
  tu carpeta. Las plantillas de varios archivos se editan así.
- **Plantilla: Recargar plantillas** vuelve a leer la carpeta. Guardar un archivo de plantilla en
  Editora lo aplica al momento.

Una plantilla de un solo archivo tiene este aspecto:

```json
{
  "name": "Java Class",
  "description": "A public Java class with a main method",
  "language": "java",
  "fileName": "${className:Main}.java",
  "labels": { "className": "Class name" },
  "body": ["${packageDeclaration}public class ${className:Main} {", "    ${cursor}", "}"]
}
```

- `name` es obligatorio. `body` es una cadena o un array de líneas.
- `fileName` es el nombre del archivo creado y puede contener variables.
- `language` establece la gramática del archivo creado cuando su nombre por sí solo no
  selecciona ninguna.
- `labels` asigna a una variable la etiqueta que muestra su campo del asistente.
- Una plantilla de varios archivos tiene `"files": [{ "path": "...", "body": "..." }]`
  en lugar de `fileName` y `body`. Las rutas son relativas a la carpeta elegida, pueden
  contener variables y no pueden llevar fuera de esa carpeta.

Un archivo que no tiene esta forma se omite. El selector y **Plantilla: Recargar
plantillas** indican el archivo, el motivo y la línea de un error de sintaxis JSON.

Una plantilla que guardas lleva `"schemaVersion": 1`, que indica en qué formato
está; una plantilla sin él se carga como antes. Una plantilla escrita por un Editora más
reciente en un formato más nuevo no se carga: se deja exactamente como está, y se guarda una copia
a su lado (`<id>.json.v2.bak`, por ejemplo).

### Empezar un proyecto

**Nuevo proyecto desde plantilla** (`project.newFromTemplate`) usa una plantilla de varios archivos
para empezar un proyecto. Elige la plantilla y luego escribe un **Nombre del proyecto**
y una **Ubicación**; el asistente muestra la carpeta que crea. Editora crea
`<location>/<name>`, escribe ahí los archivos de la plantilla y abre la carpeta como
proyecto en su propia ventana, en el archivo principal de la plantilla. La ubicación predeterminada es
la carpeta junto al proyecto activo, o tu carpeta personal. Una carpeta que
ya existe y no está vacía se rechaza. El nombre que escribes es
`${projectName}` y, en una forma válida para un paquete (`my-app` pasa a ser `my_app`),
el valor predeterminado de `${packageName}`.

La plantilla **Python Project** escribe una estructura `src`: `src/<package>/` con
`__init__.py` y `main.py`, un `tests/test_main.py` que se ejecuta con `unittest` o
pytest, un `pyproject.toml` con un comando de consola para `main()` y los ajustes de pytest
que encuentran `src/`, un `.gitignore` y un README. Los comandos del README
funcionan en el proyecto recién creado: crea un entorno virtual con
`python3 -m venv .venv`, instala el paquete en él con `pip install -e .`,
y luego ejecútalo con `python -m <package>.main` (o con el comando instalado) y pruébalo
con `python -m unittest discover -s tests` o `pytest`.

La plantilla **Node.js TypeScript Project** escribe un módulo, una prueba `node:test`,
`package.json`, `tsconfig.json`, un `.gitignore` y un README. Todas las demás
plantillas de varios archivos, incluidas las tuyas, aparecen en el mismo selector.

## Archivos nuevos por tipo

**Archivo: Nuevo archivo de tipo…** (`file.newFileOfType`, también **Nuevo** en el menú contextual del
árbol Proyecto) crea un archivo vacío o mínimo del tipo elegido
(una clase, interfaz, record o enum de Java, un archivo Markdown, un script de Python,
YAML, etc.) en la carpeta actual. Solo pide un nombre.

- Se añade la extensión del tipo salvo que el nombre ya termine en una conocida, así que
  `release-1.2` como archivo Markdown pasa a ser `release-1.2.md`.
- Un tipo de Java recibe la línea `package` de su carpeta, como se describe en
  [Paquetes de Java](#java-packages).
- Un archivo de shell empieza con `#!/usr/bin/env bash` y `set -euo pipefail`, y un
  archivo de Zsh con `#!/usr/bin/env zsh`, `emulate -L zsh` y
  `setopt errexit nounset pipefail` (el mismo preámbulo que la plantilla Zsh
  Script). El cursor espera después de una línea en blanco. Ambos se crean ejecutables
  y, como las plantillas, siguen el `.editorconfig`.
- Un archivo de Python empieza como la plantilla Python Script: una
  línea `#!/usr/bin/env python3`, un docstring, una función `main()` y una
  guarda `if __name__ == "__main__":`, con el cursor en `main()`. También se crea
  ejecutable.
- **HTML** empieza con una página HTML5: el doctype, `lang="en"`, las metas de charset
  y viewport, y un `<title>` con el nombre que escribiste, con el cursor
  en el `<body>`.
- **XML** empieza con una declaración XML y un elemento `<root>`, con el cursor
  dentro. **XML Schema** (`.xsd`) empieza con un `xs:schema` y un
  elemento, **XSLT** (`.xsl`) con una hoja de estilos que contiene la plantilla de identidad,
  y **SVG** con un elemento `<svg>` y su `viewBox`.
- Un nombre que no puede funcionar se rechaza con el motivo: un nombre que Windows reserva
  (`CON`, `NUL`, `COM1`), uno de los caracteres `< > : " | ? *`, un punto o un espacio
  al final, o un nombre que empieza por `~`. En los tipos de Java, también se rechaza una palabra clave o un nombre
  con otra extensión (`Foo.txt`).

## Coincidencia con el autocompletado

Los prefijos de los fragmentos también aparecen en el [autocompletado](/docs/languages#autocomplete):
aceptar un fragmento desde la ventana de autocompletado inicia una sesión completa de tabuladores
en lugar de insertar texto plano.

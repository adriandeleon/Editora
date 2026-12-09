---
title: Resaltado, autocompletado y ortografía
description: "Gramáticas TextMate, los lenguajes compatibles, el autocompletado y la corrección ortográfica."
source: 87eaca980508
---

## Resaltado de sintaxis

El resaltado usa **gramáticas TextMate** a través de tm4e. Cuando abres un
archivo, Editora asocia su extensión (o, en un `Dockerfile`, su nombre) con una
gramática incluida y divide el documento en tokens línea a línea. La
tokenización **conserva el estado**, así que los comentarios de bloque y los
heredocs se resaltan bien a lo largo de varias líneas, y es **incremental**,
así que una edición solo vuelve a tokenizar desde la línea cambiada, fuera del
hilo de la interfaz. Los colores de los tokens vienen del tema del editor activo.

Los archivos sin gramática incluida se dejan sin estilo en lugar de adivinar.

Las líneas largas solo se colorean mientras sale barato. Una línea de 2.000
caracteres o más que se divide en más de 400 tokens, o que no termina dentro
del medio segundo que una pasada de resaltado da a las líneas largas, se
muestra como texto sin formato, con sus corchetes sin colorear. Un comentario,
una cadena o un párrafo de Markdown largos tienen pocos tokens, así que
conservan sus colores. Los colores semánticos de un servidor de lenguaje no se
dibujan en líneas de 2.000 caracteres o más, y una línea de más de 20.000
caracteres nunca se resalta. Los archivos que son sobre todo líneas largas se
abren en [modo Visualización](/docs/editing#read-only-and-view-mode).

### Lenguajes compatibles

Editora incluye una gramática para cada uno de estos:

| Grupo | Lenguajes y tipos de archivo |
| --- | --- |
| JVM | Java, Kotlin, Groovy (y los archivos de compilación de Gradle), Scala (y las compilaciones de sbt y Mill), Clojure (y EDN) |
| Sistemas | C, C++, C#, Go, Rust |
| Scripting | Python, Ruby, Elixir, PHP, Lua, Dart, JavaScript, TypeScript, JSX y TSX |
| Shells y compilaciones | Bash y otros scripts de shell, PowerShell, archivos por lotes de DOS, Makefile, `justfile` |
| Web y documentos | HTML (y plantillas HTML), CSS, Astro, XML y sus dialectos, Markdown, Typst |
| Datos y configuración | JSON, JSON Lines, YAML, TOML, INI, `.properties` de Java, CSV y TSV, `.env`, SQL, GraphQL, Protocol Buffers, Terraform y HCL, Dockerfile, `requirements.txt` de pip |
| Diagramas y peticiones | Mermaid, Markwhen, Graphviz DOT, PlantUML, archivos de peticiones `.http` |
| Archivos del sistema | unidades de systemd, entradas de escritorio, crontab, Caddyfile, `/etc/hosts`, `fstab`, configuración de SSH, configuración de Git, `.gitattributes`, `.gitignore` y los demás archivos de exclusión, archivos de control y changelogs de Debian, fuentes de APT, `interfaces` de red, archivos de registro, diffs y parches |

Dos de sus gramáticas solo funcionan dentro de otras: una para los comentarios
Javadoc y otra para el HTML de un archivo Markdown. JavaScript usa la gramática de TSX, así que el JSX de un archivo `.js` se resalta.

XML cubre también sus dialectos: los DTD (`.dtd`, `.ent`, `.mod`), RELAX NG,
XSL-FO, Schematron, los archivos de proyecto de MSBuild y NuGet, `.resx`, XAML,
XLIFF, las listas de propiedades, KML, GPX, DITA y otros se abren como XML (la
lista completa está en
[XML](/docs/xml#language-server)). Las declaraciones DTD (`<!ELEMENT>`, `<!ATTLIST>`,
`<!NOTATION>`, como `<!ENTITY>`) se resaltan en un DOCTYPE y en un archivo
DTD. Un `go.mod` se queda como texto sin formato, y `.xhtml` es HTML. Un archivo `.mod`, `.sch`,
`.props`, `.targets` o `.fo` solo es XML cuando su texto empieza por `<`,
así que un módulo de Modula-2 o un esquemático de KiCad se abren como texto sin
formato.

Los archivos **JSON Lines** (`.jsonl`, `.ndjson`, `.jsonlines`) contienen un
valor JSON por línea. Cada línea se colorea como JSON, y una línea que no es
exactamente un valor JSON (una coma final, dos registros en una línea, un
registro partido en dos líneas) se subraya con lo que está mal. JSON Lines está
en **Archivo ▸ Nuevo**, y un bloque
`jsonl` en Markdown también se colorea. La vista previa está en
[Vistas previas inteligentes de archivos](/docs/previews#structured-data-and-api-docs).

La barra de estado y la ventana Problemas escriben el nombre de cada lenguaje
como se suele escribir: XML, JSON, YAML, HTML, CSS, SQL, TOML, C++, C#, GraphQL,
PowerShell, y Texto sin formato para un archivo sin lenguaje.

Las plantillas HTML usan la gramática de HTML: los archivos de Jinja, Nunjucks,
Twig, Liquid, Mustache, ERB y EJS se abren como **HTML Template**, y los
archivos `.hbs` / `.handlebars` como **Handlebars**, con la edición de
etiquetas HTML, el plegado y la Estructura de Editora. Una
plantilla con el nombre del archivo que genera (`nginx.conf.j2`, `config.yml.erb`)
se abre en el lenguaje de ese archivo. Consulta [HTML](/docs/html#opening-html-files).

Muchos de estos lenguajes tienen página propia, con su servidor de lenguaje, la
ejecución, las pruebas y la depuración: [Java](/docs/java), [Kotlin](/docs/kotlin),
[Groovy](/docs/groovy), [Spring Boot](/docs/spring-boot), [Scala](/docs/scala), [Clojure](/docs/clojure),
[Python](/docs/python), [JavaScript & TypeScript](/docs/javascript-typescript),
[Go](/docs/go), [Rust](/docs/rust), [C & C++](/docs/c-cpp), [C#](/docs/csharp),
[Ruby](/docs/ruby), [PHP](/docs/php), [Elixir](/docs/elixir),
[Dart](/docs/dart), [Lua](/docs/lua), [Shell & Bash](/docs/shell),
[PowerShell](/docs/powershell), [HTML](/docs/html), [CSS & JSON](/docs/html-css-json),
[XML & pom.xml](/docs/xml), [Markdown](/docs/markdown) y
[Typst](/docs/typst). YAML, TOML, Dockerfile, SQL, Terraform y Astro también
tienen servidor de lenguaje, descrito en
[Servidores sin página propia](/docs/lsp#servers-without-a-page-of-their-own).

Los archivos de Astro usan la gramática TextMate oficial de Astro, incluidas
las regiones mixtas de frontmatter, HTML y CSS. La misma integración del
lenguaje aporta los símbolos de Estructura y puede conectarse a `astro-ls` para
la inteligencia de código.

El plegado, la sintaxis de los comentarios y las reglas de sangría automática
se configuran por lenguaje junto con la gramática. Muchos dotfiles sin
extensión y archivos de configuración con nombre propio (p. ej.
`.editorconfig`, `.gitignore` y los demás archivos `.*ignore`) se reconocen por
el nombre, así que también se resaltan (y reciben el servidor de lenguaje
correspondiente cuando está activado).

### Lenguajes propios

Un lenguaje que Editora no incluye se puede añadir con una gramática TextMate,
los archivos `.tmLanguage.json` que usan VS Code, Sublime Text y shiki. Pon la
gramática en la carpeta `grammars` de la [carpeta de configuración](/docs/configuration#config-directory).
Una gramática que lista sus extensiones en su propio `fileTypes` ya es un
lenguaje tal cual: sus archivos se abren en él, y aparece en el selector de
lenguaje de la barra de estado.

Para algo más, ejecuta **Lenguajes: Editar tus lenguajes**
(`languages.editUserLanguages`). Abre `languages.json`, escrito con un ejemplo
comentado la primera vez:

```jsonc
{
  "languages": [
    {
      "id": "zig",
      "name": "Zig",
      "grammar": "grammars/zig.tmLanguage.json",
      "extensions": ["zig", "zon"],
      "fileNames": [],
      "lineComment": "//",
      "blockComment": ["/*", "*/"],
      "indentation": "braces"
    },
    { "id": "groovy", "fileNames": ["Jenkinsfile"] }
  ]
}
```

- `id` va en minúsculas. Es el lenguaje que nombra un
  [servidor de lenguaje propio](/docs/lsp#language-servers-of-your-own),
  y no puede ser uno de los de Editora.
- `extensions` y `fileNames` son los archivos que se abren en el lenguaje. Los
  tuyos ganan a los de Editora, así que `"extensions": ["conf"]` en una
  gramática de nginx pasa los archivos `.conf` de INI a ella.
- `lineComment` y `blockComment` son lo que escribe **Alternar comentario**.
- `indentation` es `braces` (el valor por defecto: Enter sangra después de `{`,
  y los bloques se pliegan por sus llaves), `indent` (Enter conserva la sangría
  de la línea, y una línea pliega las líneas sangradas bajo ella) o `none`.
- Una entrada sin `grammar` solo añade nombres a un lenguaje que sí la tiene, de
  Editora o tuyo: la segunda entrada de arriba abre un `Jenkinsfile` como Groovy.

Ajustes → LSP lista tus lenguajes, con **Editar…** para abrir `languages.json`.
Guardar `languages.json`, o una gramática de la carpeta `grammars`, en Editora
los vuelve a leer, y los archivos abiertos toman su nuevo lenguaje; un archivo
cuyo lenguaje elegiste en la barra de estado, o que nombraba un shebang o una
modeline, lo conserva.
**Lenguajes: Recargar tus
lenguajes** (`languages.reloadUserLanguages`) hace lo mismo después de una
edición hecha en otro sitio. Una entrada que Editora no puede usar se nombra en
la barra de estado con el motivo. Una gramática puede incrustar las gramáticas
propias de Editora por ámbito (`source.js`,
`text.html.basic`), pero no puede sustituir una: se rechaza una gramática cuyo
`scopeName` es uno de los de Editora.

Un [complemento](/docs/plugins#languages-and-language-servers) también puede
traer un lenguaje, de la misma forma. Los tuyos ganan: un lenguaje tuyo con el
id de uno de un complemento sustituye al del complemento, y una extensión o un
nombre de archivo que asocias es tuyo, mientras que una entrada tuya sin
`grammar` puede añadir nombres al lenguaje de un complemento. Ajustes
→ LSP lista los lenguajes de un complemento junto con los tuyos, cada uno con
el nombre del complemento.

### Cuando el nombre del archivo no dice nada

Un archivo cuyo nombre no indica ningún lenguaje (un script sin extensión, o un
archivo `.txt`) lo toma de sus propias primeras líneas:

- **Un shebang** en la primera línea: `#!/bin/sh`, `#!/usr/bin/env bash`,
  `#!/usr/bin/env -S bash -e`, `#!/usr/bin/env -u NAME bash`, `#!/bin/busybox sh`,
  y lo mismo para zsh, dash, ksh, mksh, ash y Bats, así como los intérpretes de
  Python (y PyPy), Node, Deno, Bun, Ruby, PHP, Lua, Groovy y PowerShell,
  y `kotlin`, `scala`, `scala-cli` (`#!/usr/bin/env -S scala-cli shebang`),
  `clojure`, `clj` y el `bb` de Babashka. Un sufijo de versión o de compilación
  se ignora (`python3.12`, el `python3.14t` sin GIL y `python3-dbg` son Python),
  y `ipython`, `graalpy`, `micropython` y `pythonw` también son Python.
  Un lanzador de Python también cuenta: `#!/usr/bin/env -S uv run --script` (un
  script con dependencias en línea), `pipx run`, y `poetry`, `pdm`, `hatch`,
  `rye` o `pipenv` ejecutando `python`. Un shebang `java` cuenta cuando le sigue
  un `--source N` (`#!/usr/bin/env -S java --source 25`).
- **Una modeline**, cuando no hay ningún shebang que Editora conozca: una
  modeline de vim en las cinco primeras o las cinco últimas líneas (`# vim: ft=sh`,
  `# vim: set filetype=bash :`), o una línea de emacs en la primera línea, o en
  la segunda después de un shebang
  (`# -*- mode: sh -*-`, `# -*- sh -*-`).
- **Una declaración XML**, cuando ninguno de esos nombra un lenguaje: un archivo
  que empieza por `<?xml` (un `AndroidManifest`, por ejemplo) es XML. Un archivo
  `.txt` o `.text` nunca se lee como XML de esta forma.
- **Un comienzo HTML**, cuando ninguno de esos nombra un lenguaje: un archivo
  que empieza por `<!doctype html` o por una etiqueta `<html>`, en mayúsculas o
  minúsculas, después de cualquier línea en blanco y comentario `<!-- -->`, es
  HTML (una página guardada, la salida de un CGI). Un archivo `.txt`
  o `.text` se queda como texto sin formato.

Un shebang escrito en un archivo nuevo o sin extensión cambia el lenguaje en
cuanto dejas de escribir. Una extensión o un nombre que indican un lenguaje
siempre ganan a los dos.

Para fijar tú el lenguaje, haz clic en el lenguaje de la barra de estado, o
ejecuta **Búfer: Establecer lenguaje…** (`buffer.setLanguage`). La elección se
aplica al momento a todo lo que depende del lenguaje: el resaltado, la sintaxis
de los comentarios, la barra de estado, el icono de tipo de archivo de la
pestaña, el [servidor de lenguaje](/docs/lsp) y el
Run ▶ de los scripts. Dura mientras el archivo sigue abierto.

### Scripts de Java

La página de [Java](/docs/java) trata el servidor de lenguaje de Java, los
proyectos y la depuración.

Un archivo Java sin nombre `.java`, como un script shebang sin extensión con
`java --source 25` o un archivo marcado como Java en la barra de estado, lo
sirve el [servidor de lenguaje de Java](/docs/lsp) cuando está configurado,
igual que a un archivo `.java`: autocompletado, información emergente, el
esquema y los errores de sintaxis.
Un autocompletado que añade una importación la pone debajo de la línea `#!`,
así que el script sigue ejecutándose. El servidor ve el script por sí solo,
fuera de cualquier proyecto, así que informa de los errores de sintaxis pero no
de los errores de tipos, como con cualquier archivo `.java` fuera de un
proyecto. Esto funciona para los scripts de esta máquina, no para uno de una
[carpeta remota](/docs/remote). Consulta [Ejecución y depuración](/docs/run-debug)
para ejecutar y depurar uno.

### Scala y Clojure

Las páginas de [Scala](/docs/scala) y [Clojure](/docs/clojure) tratan sus
servidores de lenguaje, la ejecución y la depuración.

Los archivos de **Scala** son `.scala`, los scripts de Scala CLI y Ammonite
(`.sc`), las compilaciones de sbt (`.sbt`) y las de Mill (`.mill`). Se
entienden las llaves opcionales de Scala 3: Enter sangra después de una línea
que abre un bloque (`class Shelf:`, `def f =`,
`case x =>`, `if … then`, `for … do`, `match`, `else`), y un bloque así se
pliega desde su primera línea hasta el final de su sangría, pasando por su
marcador `end` cuando lo tiene. El código de Scala 2 con llaves se pliega por
sus llaves, y un literal `'symbol` no se lee como el comienzo de una cadena.

Los archivos de **Clojure** son `.clj`, `.cljs` de ClojureScript, `.cljc`
compartidos (y los antiguos `.cljx`), datos EDN (`.edn`, incluidos `deps.edn` y
`bb.edn`), scripts de Babashka (`.bb`) y el project.clj de Leiningen.

- Alternar comentario usa `;;`.
- Enter y Tab sangran como se escribe Clojure: los argumentos de una llamada se
  alinean bajo su primer argumento, el cuerpo de una forma de definición o de
  enlace (`defn`, `let`, `when`, `ns`, `with-…` y similares) va dos espacios
  hacia dentro, y los elementos de un vector o un mapa se alinean después del
  corchete. Tab fija una línea exactamente en esa sangría, retirando una línea
  que está demasiado adentro.
- Toda forma que abarca varias líneas se pliega. Se saltan los corchetes dentro
  de cadenas, comentarios, literales de carácter (`\(`) y expresiones regulares (`#"…"`).
- Escribir `'` o un acento grave inserta solo ese carácter: en Clojure son la
  cita, no delimitadores de cadena.
- El panel Estructura lista el espacio de nombres y las formas `def`, `defn`,
  `defmacro`, `defmulti`, `deftest`, `defprotocol` y `defrecord` de nivel
  superior, con el vector de parámetros de una función junto a su nombre.

Los dos lenguajes tienen fragmentos, iconos de archivo, [Ir a símbolo](/docs/code-navigation)
sin servidor de lenguaje, y entradas en el menú **Nuevo ▸** del árbol del
proyecto: **Scala** y **Clojure** en Lenguajes, **Scala CLI** y **Babashka** en
Scripts.

### Scripts de shell

La página de [Shell & Bash](/docs/shell) trata el servidor de Bash, ShellCheck,
y la ejecución y depuración de scripts.

Estos se abren como scripts de shell (bash, zsh, ksh y POSIX sh comparten una
gramática):

- **Extensiones:** `.sh`, `.bash`, `.zsh`, `.ksh`, `.mksh`, `.command`, `.bats`,
  `.ebuild`, `.eclass`, y los nombres que terminan en `.bashrc`, `.zshrc` o `.profile`.
- **Archivos de inicio**, como `.bashrc`, `.bash_profile`, `.bash_login`,
  `.bash_logout`, `.bash_aliases`, `.profile`, `.zshrc`, `.zshenv`, `.zprofile`,
  `.zlogin`, `.zlogout`, `.kshrc`, `.mkshrc`, `.xinitrc`, `.xprofile`,
  `.xsession`, `.bashrc.local` y `.zshrc.local`, más el `.envrc` de direnv.
- **Copias del sistema:** `/etc/profile`, `/etc/bashrc`, `/etc/bash.bashrc`,
  `/etc/zshrc` y los archivos de `/etc/zsh/`.
- **Otros nombres:** los wrappers de compilación `mvnw` y `gradlew`, las recetas
  de paquetes `PKGBUILD` y
  `APKBUILD`, y los scripts de bash-completion (cualquier cosa en una carpeta
  `bash-completion/completions` o `bash_completion.d`).
- Cualquier archivo con un shebang o una modeline de shell, como arriba, o una
  línea `# shellcheck shell=bash` (o `sh`, `dash`, `ksh`, `zsh`) en sus primeras
  20 líneas, como un archivo `.inc` que se incluye con source.

La gramática de shell es la que usa VS Code, con correcciones propias de
Editora. Se colorean los comandos, las palabras clave, las variables, las
cadenas entre comillas, el texto de los here-docs y los comentarios; los
argumentos y opciones sueltos de un comando son texto sin formato. Los
here-docs terminan en su delimitador en todas sus formas (`<<EOF`, `<<-EOF`, `<<'EOF'`, `<<"EOF"`, `<<\EOF`),
`$(( … ))` se colorea como aritmética, el lado derecho de `[[ … =~ … ]]` como
una expresión regular, y el `)` que cierra un patrón de `case` no lo cuenta el
coloreado de pares de corchetes. Los archivos de zsh usan la misma gramática,
así que la sintaxis exclusiva de zsh, como `${(k)map}`, se queda sin color.

Los archivos de inicio de zsh (`.zshrc`, `.zprofile`, `/etc/zsh/zshenv` y
similares) no se abren con el servidor de lenguaje de Bash: nada en ellos dice
que sean de zsh, así que los revisaría como bash e informaría de zsh válido como
errores. Los scripts `.zsh` siguen con el servidor. Consulta
[Servidores de lenguaje (LSP)](/docs/lsp) para el servidor de Bash, y
[Ejecución y depuración](/docs/run-debug) para ejecutar scripts.

### Python

La página de [Python](/docs/python) trata Pyright, el intérprete, la ejecución
y la depuración.

Los archivos `.py`, `.pyw` y `.pyi` se abren como Python, igual que cualquier
archivo con un shebang o una modeline de Python (ver arriba). La gramática
cubre el Python actual: f-strings con comillas anidadas y especificaciones de
formato (`f"{when:%Y-%m-%d}"`), t-strings
(`t"Hi {name}"`), sentencias `match` y `case` (un `match` usado como nombre
normal o como llamada se queda como nombre), parámetros de tipo (`def first[T](items: list[T])`,
`class Box[T]:`) y la sentencia de alias `type`. Un nombre después de `def` o
`class` se colorea como declaración, incluidos `__init__` y un método que se
llama como una función integrada (`def open`), y los decoradores se leen como
decoradores, desde `@property` hasta cualquier expresión después de la `@` (`@buttons[0].clicked.connect`).
Los prefijos y sufijos de los números (`0x`, `0b`, `3j`) forman parte del número.

Algunos archivos se abren como Python con otro nombre. Reciben la gramática de
Python, los comentarios con `#`, la sangría y el plegado, pero no Pyright ni
Ejecutar:

- **Starlark** (archivos de compilación de Bazel, Buck y Tilt): archivos `.bzl`
  y `.star`, `BUILD.bazel`, `WORKSPACE.bazel`, `MODULE.bazel`, `Tiltfile`, y
  `BUILD` y `WORKSPACE` escritos en mayúsculas (un `build` en minúsculas se deja
  al shell).
- **Cython:** archivos `.pyx`, `.pxd` y `.pxi`.

Los scripts de compilación de SCons (`SConstruct`, `SConscript`) y un archivo de
inicio de Python (`.pythonrc`, `.pythonstartup`) se abren como Python sin más.

Sin un [servidor de lenguaje](/docs/lsp), los archivos de Python siguen
plegándose por sangría y tienen desplazamiento fijo (consulta [Edición](/docs/editing#python)),
la ventana de herramientas Estructura lista las clases, funciones y métodos
anidados por sangría, e
[Ir a símbolo del proyecto](/docs/code-navigation#go-to-symbol-in-project) los
encuentra en todo el proyecto. Estructura también lista los nombres que asigna
un módulo o el cuerpo de una clase: un nombre en mayúsculas como constante, los
demás nombres del módulo como variables, y los nombres del cuerpo de una clase
como campos. Los nombres asignados dentro de una función o de un bloque se
dejan fuera. La fila de un def lleva una pequeña marca con el tipo de def que
es, con o sin servidor: `async`, `property`, `classmethod`, `staticmethod`,
`abstract`, `setter`, `deleter` u `overload`, leída de la palabra clave `async`
y de los decoradores que tiene encima.

Los demás archivos de un proyecto Python también se abren con un formato:

- **Requisitos de pip:** `requirements.txt` y sus variantes
  (`requirements-dev.txt`, `dev-requirements.txt`, `requirements.in`,
  `constraints.txt`, los archivos que terminan en `.pip`, y cualquier archivo
  `.txt` o `.in` de una carpeta `requirements`). Se colorean los nombres de los
  paquetes, los extras, los especificadores de versión, los marcadores de
  entorno, las opciones `-r`, `-c` y `-e` y las URL;
  Alternar comentario usa `#`, y solo se revisa la ortografía de los comentarios.
- **TOML:** `Pipfile`, `poetry.lock`, `uv.lock` y `pdm.lock`.
- **JSON:** `Pipfile.lock` y los cuadernos de Jupyter (`.ipynb`). Un cuaderno se
  abre como su texto JSON, y su vista previa muestra sus celdas y salidas;
  consulta [Cuadernos de Jupyter](/docs/previews#jupyter-notebooks).

### JavaScript y TypeScript

La página de [JavaScript & TypeScript](/docs/javascript-typescript) trata el
servidor de TypeScript, la ejecución, las pruebas y la depuración.

Los archivos `.js`, `.mjs` y `.cjs` se abren como JavaScript, `.jsx` como JSX,
`.ts`, `.mts` y `.cts` como TypeScript, y `.tsx` como TSX. JavaScript, JSX y TSX
comparten una gramática, así que el marcado JSX también se colorea en un
archivo `.js` normal. Los archivos de espacio de trabajo de VS Code
(`.code-workspace`) y el archivo de bloqueo en texto de Bun (`bun.lock`) se abren
como JSON.

Sin un [servidor de lenguaje](/docs/lsp):

- **Plegado.** Las llaves se pliegan en todos los archivos JavaScript y
  TypeScript. En los archivos JavaScript, JSX y TSX, los paréntesis que abarcan
  varias líneas también se pliegan (un bloque
  `return (` … `);` o una llamada partida), y lo mismo cada elemento JSX
  escrito en varias líneas, desde su etiqueta de apertura hasta la etiqueta de
  cierre con la misma sangría.
- **Estructura.** La ventana Estructura lista las funciones, clases y métodos, y
  las constantes de nivel superior cuyo valor abarca varias líneas, como `const routes = { … }`.
  Una asignación como `module.exports.formatBytes = …` se lista por su nombre.
- **Ir a la definición** resuelve un nombre por ámbito. Un
  parámetro, un `const`, `let` o `var` local (también los desestructurados) o
  un enlace de `catch` van a su declaración en el ámbito que los contiene, y un
  nombre importado va a su línea `import`. Solo un nombre que no declara ningún
  ámbito contenedor recurre a las declaraciones de nivel superior del archivo y
  al [índice de símbolos](/docs/code-navigation#go-to-definition-without-a-language-server).
- **Archivo relacionado** empareja un código fuente TypeScript con el JavaScript
  compilado a partir de él y con su archivo de declaraciones: `util.ts`, `util.js` y `util.d.ts` (y las
  familias `.mts` / `.mjs` / `.d.mts` y `.cts` / `.cjs` / `.d.cts`). Un archivo
  `.tsx` se empareja con el `.jsx` del mismo nombre. Consulta
  [Ir a archivo relacionado](/docs/code-navigation#go-to-related-file).
- **Edición.** Alternar comentario escribe `{/* … */}` en el marcado JSX, y
  Enter después de una etiqueta de apertura sangra un nivel (consulta
  [Edición](/docs/editing#auto-indent)). Un archivo nuevo sangra con 2 espacios.
- **La revisión ortográfica** lee el texto entre etiquetas JSX además de los
  comentarios y las cadenas.

## Autocompletado

El autocompletado aparece mientras escribes, con un retardo y fuera del camino
crítico. El autocompletado de miembros de Java se dispara justo después de `.`,
mientras que el de identificadores empieza tras una breve pausa. El resto del
autocompletado de palabras no se dispara con un prefijo de menos de dos
caracteres.

- Los **búferes de código** tienen una ventana emergente que combina fuentes y
  las ordena: los resultados del servidor de lenguaje (cuando [LSP](/docs/lsp)
  está activado) y después los fragmentos.
  Pulsa **Enter** o **Tab** para aceptar. Se lista cada elemento que envía el
  servidor (`os.` en Python lista todos los miembros del módulo). Mientras un
  servidor lento sigue respondiendo, la ventana emergente muestra al cabo de un
  momento una fila que lo nombra, como **Esperando a
  Pyright…**. Las listas de resultados completas se filtran localmente y las
  peticiones obsoletas al servidor se cancelan mientras sigues escribiendo.
  Aceptar un fragmento inicia una sesión de tabulaciones; aceptar un elemento
  de LSP de Java puede añadir su importación sin problema aunque sigas
  escribiendo, agrupada con el autocompletado como una sola acción de
  deshacer/rehacer.
- Los **búferes de prosa** (texto sin formato y Markdown) tienen **texto
  fantasma** en línea, un sufijo atenuado que aceptas con **Tab**.

Lánzalo a mano con `C-M-i` o `M-/`. El autocompletado también se dispara con
los caracteres de activación que anuncia un servidor de lenguaje, así que `<`
en HTML o `:` en CSS abren la ventana emergente. En la ventana emergente,
**Up** / **Down** y `C-n` / `C-p` mueven la selección, y
**Esc** o `C-g` la descartan.

La ventana emergente de código es al estilo de IntelliJ: iconos por tipo
(clase, método, palabra clave, fragmento, etc.), los caracteres que coinciden
resaltados, los elementos obsoletos tachados, y una **ventana emergente de
documentación** junto a la lista. La ventana de documentación se muestra
automáticamente y se alterna con `C-q` (*Editar: Alternar documentación de autocompletado*).
Se ensancha para que quepa una firma larga, y se estrecha junto a la lista
donde la pantalla va justa.

Los interruptores están en **Ajustes → Autocompletado**: uno general más uno
por fuente para las palabras (prosa), los fragmentos y las palabras clave de
Mermaid. Los equivalentes en la paleta son
`view.toggleAutocomplete` y las variantes por fuente.

## Corrección ortográfica

Las palabras mal escritas tienen un subrayado ondulado rojo. Haz clic derecho
para ver **sugerencias** (elige una para sustituir la palabra), **Añadir al
diccionario** o **Ignorar en esta sesión**. **Ignorar en esta sesión** deja de
marcar la palabra en todos los archivos abiertos hasta que se cierra Editora;
**Añadir al diccionario** la conserva para siempre.

![Un archivo Java cuyos comentarios y cadena contienen palabras mal escritas subrayadas en rojo, mientras que los identificadores y las palabras clave se dejan en paz](/screenshots/docs/spell-check.png "En el código, la revisión ortográfica lee los comentarios y las cadenas, no los identificadores.")

Lo que se revisa depende del tipo de archivo:

- **El texto sin formato y Markdown** se revisan enteros, salvo el código en
  línea y las direcciones de los enlaces; en Markdown también se saltan los
  bloques de código delimitados, el front matter, las definiciones de enlaces,
  las etiquetas HTML y las directivas de lint, mientras que el texto de los
  enlaces y el texto alternativo de las imágenes sí se revisan.
- En **HTML** (y en las plantillas HTML) se revisa el texto que leen los
  visitantes, más los comentarios y los valores de `alt`, `title`, `placeholder`,
  `aria-label` y
  `aria-description`. Las etiquetas, los demás atributos y el contenido de
  `<script>`, `<style>`, `<pre>`, `<code>`, `<kbd>`, `<samp>` y `<var>` se
  dejan en paz; el resto de una línea que contiene un `<script>` en línea se
  sigue revisando. Las expresiones y etiquetas de plantilla (`{{ }}`, `{% %}`, `<% %>`)
  también se dejan en paz, también en los valores de `title` y `alt`, igual que
  los nombres de etiquetas mencionados en los comentarios. Consulta [HTML](/docs/html#spell-checking).
- En **Typst** se revisa el texto del documento, más los comentarios. Las
  fórmulas de Typst y las líneas que empiezan con una instrucción `#` se dejan
  en paz.
- En el **código fuente** solo se revisan los comentarios y los literales de
  cadena, así que los identificadores no se marcan. En los scripts de shell no
  se revisan los argumentos y opciones sueltos de un comando
  (`pipefail`, nombres de paquetes, `-xzf`); las cadenas entre comillas, el texto
  de los here-docs y los comentarios sí. En Python, la primera palabra de una
  cadena con prefijo (`f"…"`, `rb'…'`) se revisa como el resto, sin su prefijo,
  y en un archivo de requisitos de pip solo se revisan los comentarios. En
  JavaScript, JSX y TSX también se revisa el texto entre etiquetas JSX.
- **Los formatos de datos y de configuración** están desactivados por defecto:
  JSON, JSON Lines, YAML, TOML, XML, CSV, INI, properties, `.env`, la
  configuración de Git y de SSH, los archivos de configuración del sistema, los
  registros y los diffs.

**Ajustes → Ortografía → Tipos de archivo** tiene una casilla por tipo de
archivo, y **Ortografía: Alternar para este tipo de archivo**
(`spell.toggleForLanguage`) cambia el del tipo del archivo activo. `view.toggleSpellCheck` activa o desactiva la revisión en todas partes.

### Comandos de ortografía

Todo lo que hay en el menú contextual también es un comando, así que puedes
recorrer un archivo desde el teclado.

| Acción | Comando | Tecla en Emacs |
| --- | --- | --- |
| Siguiente error ortográfico | `spell.nextMisspelling` | (paleta) |
| Error ortográfico anterior | `spell.previousMisspelling` | (paleta) |
| Corregir la palabra en el cursor | `spell.correctWord` | `M-S-4` (`M-$`) |
| Añadir al diccionario la palabra en el cursor | `spell.addWord` | (paleta) |
| Ignorar la palabra en el cursor | `spell.ignoreWord` | (paleta) |
| Fijar el diccionario del archivo | `spell.setLanguage` | (paleta) |
| Recargar el diccionario personal | `spell.reloadDictionary` | (paleta) |

**Corregir la palabra en el cursor** abre una lista de sugerencias para filtrar
y elegir. Los demás mapas de teclado asignan las teclas de navegación: en
**CUA**, `F7` y `Shift+F7` van al error ortográfico siguiente y al anterior; en
**Sublime Text**, `F6` activa o desactiva la revisión ortográfica
y `Ctrl+F6` / `Ctrl+Shift+F6` van al error ortográfico siguiente y al anterior.

### Diccionarios

La revisión ortográfica usa el motor **Hunspell** en Java puro de Apache
Lucene, sin dependencias nativas. El inglés (EE. UU. y Reino Unido), el español
(España y México) y el francés vienen con la aplicación. El diccionario
predeterminado se fija en **Ajustes → Ortografía**. La barra de estado muestra
el diccionario con el que se revisa el archivo activo; haz clic en él, o
ejecuta **Ortografía: Establecer idioma…**, para darle otro al archivo. El
selector lista los idiomas por su nombre, marca el actual y tiene una entrada
que devuelve el archivo al predeterminado.

Las palabras que añades se guardan en `dictionary.txt`, en tu carpeta de
configuración. **Ajustes → Ortografía** tiene un editor para la lista (`spell.manageDictionary`)
y un interruptor que desactiva el diccionario personal. Después de editar
`dictionary.txt` fuera de Ajustes, ejecuta **Ortografía: Recargar diccionario personal**.

Un **diccionario de términos técnicos** incluido (`config`, `async`, `middleware`,
`kubernetes` y similares, más palabras habituales de Python como `kwargs`,
`asyncio`, `argparse` y `noqa`) evita que se marquen palabras cercanas al código
en cualquier idioma; actívalo o desactívalo en Ajustes o con `view.toggleTechnicalDictionary`.
Sus más de 2.000 términos cubren Git (`worktree`, `unstaged`, `rebasing`),
palabras de editores e interfaces (`submenu`, `breakpoint`, `monospace`),
herramientas de shell (`ripgrep`, `fzf`), Unix y C (`inode`, `glibc`, `malloc`),
criptografía, fuentes y gráficos
(`harfbuzz`, `grayscale`), la cadena de herramientas de Java (`jlink`, `jpackage`),
nombres de servidores de lenguaje, web, devops e IA, las formas en -ed e -ing de
las palabras que lista (`deserialized`, `symlinking`), y la ortografía
británica (`tokenised`). Deja fuera palabras cortas que podría producir una
errata, como "nat" por "not" o "elt" por "let".

El posesivo de una palabra se acepta cuando se acepta la propia palabra:
"someone else's" y "another's" pasan porque el diccionario recoge "else" y
"another". Una palabra de tu diccionario personal o del diccionario técnico
también acepta su plural (`configs`, `regexes`), así que lista solo la forma
base.

---
title: Cambiar código con un servidor
description: "Acciones de código, correcciones rápidas, renombrar con vista previa, refactorizaciones de Java, formato, y los rangos de plegado y de selección del servidor."
source: b0415fdb00d6
---

Lo que un [servidor de lenguaje](/docs/lsp) añade para cambiar código.

## Cambiar el código

| Función | Comando | Tecla en Emacs | Otros mapas de teclado |
| --- | --- | --- | --- |
| Acciones de código / correcciones rápidas | `lsp.codeActions` | `C-c l a` | CUA, Sublime Text, VS Code: Ctrl+.; IntelliJ: Alt+Enter, Ctrl+. |
| Generar (Java) | `lsp.generate` | `C-c l g` | IntelliJ: Alt+Insert |
| Refactorizar esto (Java) | `lsp.refactorThis` | `C-c l t` | IntelliJ: Ctrl+Alt+Shift+T |
| Deshacer la última refactorización | `lsp.undoRefactoring` | `C-c l u` | — |
| Renombrar símbolo | `lsp.rename` | `C-c l r` | CUA, Sublime Text, VS Code: F2; IntelliJ: Shift+F6 |
| Formatear documento (o la selección) | `lsp.formatDocument` | `C-c l f` | CUA, Sublime Text, VS Code: Alt+Shift+F; IntelliJ: Ctrl+Alt+L |
| Organizar importaciones | `lsp.organizeImports` | `C-c l o` | VS Code: Alt+Shift+O; IntelliJ: Ctrl+Alt+O |
| Limpiar archivo (Java) | `lsp.cleanUp` | (paleta) | — |
| Autocompletado por tipo (Java) | `lsp.smartTypeCompletion` | (paleta) | IntelliJ: Ctrl+Shift+Space |
| Copiar nombre completo | `lsp.copyQualifiedName` | (paleta) | IntelliJ: Ctrl+Alt+Shift+C |
| Recargar configuración del proyecto | `lsp.reloadProject` | (paleta) | — |
| Reindentar al escribir | `view.toggleOnTypeFormatting` | (paleta) | — |
| Añadir importaciones al pegar Java | `view.togglePasteImports` | (paleta) | — |
| Colocación inteligente del punto y coma | `view.toggleSmartSemicolon` | (paleta) | — |

Las **acciones de código** preguntan al servidor qué puede hacer en el cursor o
en la selección: correcciones rápidas para los diagnósticos de ese punto,
asistencias y refactorizaciones de extraer e integrar. La lista **se abre en el
cursor**, donde estás mirando, con las correcciones primero y después las
asistencias, las refactorizaciones y las acciones de código fuente, cada fila
etiquetada con palabras como **Corrección**, **Asistencia**, **Refactorización**
o **Generar**, y un título que el servidor ofrece dos veces aparece una sola
vez. Las correcciones para el problema de una línea se ofrecen desde cualquier
punto de esa línea, no solo sobre el subrayado ondulado. Al escribir, la lista
se reduce a los títulos que contienen lo que escribes (Backspace la vuelve a
ampliar) en lugar de editar el código que hay detrás; las flechas o
`C-n` / `C-p` te mueven, Enter aplica, Escape o `C-g` la descarta. Se admite toda forma de acción, incluido un comando del servidor cuyas
ediciones
llegan de vuelta por `workspace/applyEdit`. Una edición en el archivo abierto es
un solo paso de deshacer; una que cambia otros archivos se aplica y se guarda
como una sola [refactorización](/docs/java#java-refactorings-that-ask-a-question), que se deshace entera. `Ctrl-.` / `Cmd-.` está asignado en los mapas de teclado VS Code, CUA, Sublime e
IntelliJ, y `C-c l a` en el mapa de teclado Emacs; el comando está en la paleta y
en el menú contextual con todos los mapas de teclado.

**Organizar importaciones** funciona como lo hace el servidor del archivo: la
petición propia de jdtls, el comando de organizar importaciones de Pyright o la
acción de código de organizar importaciones del servidor. Si el servidor no
tiene ninguna de ellas, la barra de estado lo dice. En un archivo Python,
**Formatear documento** usa Ruff o Black; consulta
[Formatear Python](/docs/python#formatting-python). Pyright no ofrece
correcciones rápidas propias, así que en un archivo Python Editora añade
**Importar**, **Quitar la importación sin usar** e **Ignorar en esta línea**;
consulta [Correcciones rápidas de Python](/docs/python#python-quick-fixes).

Una edición de varios archivos se aplica **entera o no se aplica**. Una acción
que borraría una carpeta o sustituiría un archivo existente pregunta antes y
nombra las rutas, y lo que una edición borra o sustituye se copia antes en el
[historial local](/docs/local-history) (archivos
de texto de hasta 5 MB, mientras el historial local está activado). Si Editora
se interrumpe en medio de una edición que mueve o borra archivos, la próxima
vez que se abre el proyecto un diálogo **Refactorización interrumpida** ofrece
devolver los archivos a su sitio.

![Shelf.java con el cursor en una línea cuyo tipo es incorrecto y la lista de acciones de código abierta en el cursor: dos filas de Corrección, Change type of label to double y Change type of total to String, y después una fila de Asistencia, Add final modifier for label, cada una etiquetada con palabras](/screenshots/docs/lsp-code-actions.png "Las acciones de código se abren en el cursor: primero las correcciones, después las asistencias y las refactorizaciones.")

La **generación de código Java** tiene su propia lista, **Generar…** (`lsp.generate`,
Alt+Insert en el mapa de teclado IntelliJ): **Generate toString()**, **Generate
hashCode() and equals()**, **Generate Constructors**, **Generate Getters and
Setters**, **Generate Delegate Methods** y **Sobrescribir/implementar métodos**
(`lsp.overrideMethods`, Ctrl+O en el mapa de teclado IntelliJ). En Java no se
repiten en la lista de correcciones rápidas. Cada una abre una lista de casillas
para que elijas qué campos o métodos incluir, con Space para marcar o desmarcar
y Enter para generar; hashCode() and equals() empieza con todos los campos
marcados, y Enter sin nada marcado lo dice. Delegate Methods pregunta primero
por el campo al que delegar y después lista los métodos de ese campo. El
servidor solo los ofrece cuando el editor declara que puede manejar el
selector, y Editora lo hace.

![La lista Generar… sobre Shelf.java: Generate Getters, Generate Constructors…, Generate hashCode() and equals()…, Generate toString()…, Override/Implement Methods… y Generate Delegate Methods…, cada una etiquetada como Generar](/screenshots/docs/lsp-generate.png "Generar… en una clase Java.")

**Las refactorizaciones tienen comandos propios**, en el submenú **Código ▸ Refactorizar**
y en la paleta: **Refactorizar esto…** (`lsp.refactorThis`) lista las que hay en
el cursor, y **Extraer variable**, **Extraer constante**, **Extraer campo**,
**Extraer método**, **Introducir parámetro**, **Integrar (inline)**, **Mover…** y
**Cambiar firma…** (`lsp.extractVariable`, `lsp.extractConstant`, `lsp.extractField`,
`lsp.extractMethod`, `lsp.introduceParameter`, `lsp.inline`, `lsp.move`,
`lsp.changeSignature`) ejecutan cada uno la que jdtls ofrece ahí.

Las refactorizaciones de extraer funcionan **con el cursor solo**: sin nada
seleccionado, Editora pregunta al servidor qué expresiones hay ahí y te deja
elegir una cuando hay varias. Extraer a campo y Convertir variable local en
campo preguntan dónde inicializar el campo cuando hay opción. Después de una
extracción, **Renombrar se abre sobre el nombre que eligió el servidor** (`d`,
`getTotal`), así que puedes ponerle nombre en el acto.

Java tiene tres refactorizaciones más que hacen antes una pregunta (Mover,
Extraer interfaz y Cambiar firma): consulta
[Refactorizaciones de Java que hacen una pregunta](/docs/java#java-refactorings-that-ask-a-question).

**Una refactorización es un solo cambio a través de varios archivos.** Cada
archivo que una refactorización renombra, mueve o crea se guarda, así que el
proyecto compila enseguida, y un archivo que abrió solo para editarlo se guarda
y su pestaña se cierra. Renombrar un archivo `.java` en el
árbol del proyecto, o arrastrarlo (a él o a una carpeta de paquete) a otro
paquete, también es una refactorización de este tipo: la clase se renombra o su
línea de paquete cambia con él, y los archivos que la usan se actualizan;
**Deshacer movimiento** lo devuelve a su sitio de la misma forma.
Arrastrar varios archivos es una sola refactorización: **Deshacer movimiento** y
**Deshacer la última refactorización** devuelven cada uno todos ellos, y
cualquiera de los dos anula al otro. Arrastrar solo archivos en los que jdtls
no tiene nada que cambiar, como un archivo de texto, no es una refactorización,
así que la anterior se puede seguir deshaciendo. Solo se ejecuta un arrastre a
la vez: soltar mientras otro está en marcha te dice que vuelvas a soltar cuando
termine, y Deshacer movimiento te dice que lo deshagas cuando termine. Mientras
jdtls todavía está cargando, o
no responde, Editora pregunta una vez antes de mover archivos Java sin
actualizar sus líneas de paquete. **Deshacer** en uno de esos archivos
ofrece deshacer la refactorización en todos ellos, y **Deshacer la última
refactorización** (`lsp.undoRefactoring`) hace eso desde cualquier sitio,
devolviendo los archivos renombrados a su sitio y quitando los creados. Un
renombrado a un nombre que ya está ocupado se notifica después de aplicarse,
con la forma de volver atrás.

Tres comandos quedan fuera del menú: **Organizar importaciones** ordena y poda
directamente las importaciones de un archivo (en Java, JavaScript y TypeScript), **Copiar nombre completo** pone en el portapapeles el nombre completo del
símbolo del cursor, y **Recargar configuración del proyecto** hace que el
servidor vuelva a leer `pom.xml` o `build.gradle`, también desde la propia
pestaña de `pom.xml`. Un archivo de compilación que guardas se recoge solo, así
que Recargar rara vez hace falta. En Java, Organizar importaciones pregunta a
qué clase se refiere un nombre ambiguo como
`Date` o `List`, y lo mismo hace la corrección rápida **Add all missing imports**.
La pregunta te espera: no caduca mientras está abierta y desaparece cuando el
servidor se detiene (un reinicio). Un segundo Organizar importaciones mientras
está abierta te dice que la respondas primero, y al guardar no se organiza el
archivo que hay debajo. Si el archivo cambia mientras la pregunta está abierta,
la respuesta deja de valer y la barra de estado te dice que vuelvas a ejecutar
Organizar importaciones.
Después de una importación de Gradle fallida, guardar el archivo de compilación
corregido vuelve a importar el proyecto, como hace **Recargar configuración del
proyecto** desde cualquiera de sus pestañas.

**Renombrar símbolo** renombra en todo el espacio de trabajo. El aviso viene
rellenado con el nombre actual, y el servidor valida antes el punto, así que se
te avisa de entrada cuando algo no se puede renombrar. Renombrar una clase Java
pública también **mueve su archivo `.java`**, y la pestaña, el estado de la
sesión y el servidor de lenguaje siguen todos a la nueva ruta. Renombrar un
archivo `.java` o una carpeta de paquete en el árbol de **Proyecto** también
renombra la clase o el paquete, así que las referencias, las líneas `package`
y las importaciones siguen el cambio. `F2` está asignado en los mapas de
teclado VS Code, CUA y Sublime, `Shift+F6` en el mapa de teclado IntelliJ y
`C-c l r` en el mapa de teclado Emacs.

![El aviso Renombrar símbolo sobre Shelf.java: un campo Nuevo nombre rellenado con discountFor, el símbolo bajo el cursor, con los botones Cancelar y Aceptar](/screenshots/docs/lsp-rename.png "Renombrar símbolo: el aviso viene rellenado y el servidor ya ha comprobado el punto.")

<a id="rename-preview"></a>Un renombrado que llega **más allá del archivo que estás mirando** te muestra
antes lo que va a hacer: cada archivo afectado, su número de cambios y adónde
se mueve, con una casilla junto a cada uno para que puedas dejar fuera un
archivo. La vista previa también lista cualquier archivo o carpeta que el
renombrado **borraría** y cualquier archivo existente que **sustituiría**, cada
uno marcado como tal. Un renombrado limitado al archivo actual se aplica
directamente, porque el resultado está en pantalla y a un deshacer de distancia.

**Formatear documento** reformatea el archivo entero a través del servidor
cuando este anuncia que formatea (se puede deshacer, desde la paleta o el menú
contextual), incluidos `.json`, `.css` y
`.html` (para HTML, consulta [Formato](/docs/html#formatting) en la página de HTML:
`<pre>`, `<code>` y `<textarea>` se mantienen tal como están escritos, y sin el
servidor Editora lo formatea por su cuenta). Con una selección formatea solo
las líneas seleccionadas. Le dice al servidor la sangría propia del archivo: el `indent_style` y
el `indent_size` de [EditorConfig](/docs/editorconfig) cuando los hay, si no,
lo que el archivo ya usa, no el tamaño de tabulación global. Un script con dos
espacios sigue con dos espacios. También le pasa el `trim_trailing_whitespace` y
el `insert_final_newline` del archivo (o las reglas de guardado del proyecto),
así que el archivo formateado ya queda como lo escribe el guardado; el servidor
XML añade el salto de línea final solo cuando se le pide. En un lenguaje cuyo
servidor admite formatear rangos, **Tab** también ajusta la sangría de la línea
actual a la convención del servidor.

<a id="format-on-save"></a>**Formatear al guardar con el servidor de lenguaje** (Ajustes → LSP, desactivado por defecto) ejecuta
**Formatear documento** después de cada guardado que haces, en cada archivo cuyo servidor formatea: Go con
gopls, Rust, C y C++, scripts de shell con shfmt, TOML, YAML, XML, HTML, CSS, JSON, Lua, Dart, C#,
Terraform y los demás. El formato y tu guardado son un solo paso de deshacer, y el archivo se vuelve a
guardar con el formato. El guardado automático nunca formatea, y escribir mientras el servidor responde
descarta el formato en lugar de guardar lo que escribiste.
**LSP: Alternar formatear al guardar para este lenguaje** (`lsp.toggleFormatOnSaveForLanguage`) deja fuera
el lenguaje del archivo activo, o lo vuelve a incluir; los lenguajes que quedan fuera son el ajuste
*Lenguajes que no se formatean al guardar* (`lspFormatOnSaveOff` en `settings.json`), que la paleta
también edita. Java,
JavaScript y TypeScript, y Python tienen su propio formatear al guardar, en sus tarjetas, que este ajuste
no toca: [Java](/docs/java#java-only-assists),
[JavaScript y TypeScript](/docs/javascript-typescript#actions-on-save) y
[Python](/docs/python#formatting-python).

## Plegado y selección

Donde hay un servidor en marcha, **el plegado de código sale de lo que el propio
servidor entiende del archivo** en lugar de buscar llaves y sangrías: un bloque
de importaciones se pliega como una sola región, los javadoc y los comentarios
de bloque se pliegan, y las expresiones de varias líneas se anidan
correctamente. [Ampliar y reducir la
selección](/docs/editing#expand-and-shrink-selection) usa la misma fuente, así
que respeta las cadenas y los comentarios en lugar de adivinar por los
corchetes.

Los dos vuelven al comportamiento integrado cuando LSP está desactivado, el
archivo está en un [host remoto](/docs/remote) que no puede ejecutar comandos o
el servidor no ofrece ninguno de los dos, así que un archivo nunca se puede
plegar peor con un servidor que sin él.

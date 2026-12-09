---
title: Modo Vim
description: "La edición modal de Vim sobre cualquier mapa de teclado, con sus movimientos, operadores, registros, macros y línea de órdenes."
source: 5ad622c9f7f1
---

El modo Vim da a Editora la edición modal de Vim: modos normal, inserción y visual,
operadores con movimientos y objetos de texto, contadores, registros, `.`, macros y la
línea de órdenes `:`. Funciona sobre el mapa de teclado que usas, así que todo lo que Vim no
toma, como la paleta de comandos, Buscar en archivos y las ventanas de herramientas, conserva los
acordes del mapa de teclado.

**El modo Vim está en alfa.** Es nuevo: se comprueba contra Neovim, pero tiene
asperezas y carencias (listadas al final de esta página). Por favor, informa de lo que
falle o se comporte de forma distinta a Vim.

## Activarlo

- En la tarjeta del primer inicio de la página de bienvenida, elige **Vim**. Eso activa el modo Vim
  sobre el mapa de teclado de VS Code.
- O activa **Ajustes → Atajos de teclado → Vim → Modo Vim**, sobre el mapa de teclado que esté
  seleccionado encima.
- O ejecuta **Mapa de teclado: Activar o desactivar el modo Vim (Alfa)** (`vim.toggleVimMode`) desde la paleta.

Mientras está activado, el extremo izquierdo de la barra de estado muestra el modo (`NORMAL`,
`INSERT`, `VISUAL`, …), la orden que llevas a medio escribir y
`recording @a` mientras `q` graba. En el modo normal el cursor es un bloque sobre el
carácter en el que está. Haz clic en el modo para abrir los ajustes de Vim.

El modo Vim funciona en el texto del editor activo, en las dos mitades de una división,
en los propios campos de texto de Editora (consulta [Campos de texto](#text-fields)) y en las listas y los árboles de las
ventanas de herramientas (consulta [Ventanas de herramientas](#tool-windows)). La terminal y las
tarjetas del Mapa del proyecto conservan sus propias teclas. En un documento de solo
lectura puedes moverte, pero no cambiarlo.

## Qué hace

El motor se comprueba contra Neovim: cada caso de su batería de pruebas se ejecutó
en Neovim 0.10, y Editora tiene que terminar con el mismo texto, el mismo cursor y el mismo modo.

- **Modos:** normal, inserción, reemplazo (`R`), visual por carácter (`v`), por línea
  (`V`) y por bloque (`Ctrl+V`), y la línea de órdenes. `Ctrl+O` en el modo de inserción
  ejecuta una orden del modo normal.
- **Contadores y registros:** `3dw`, `d3w`, `2"ayy`, el registro sin nombre, `a`–`z`
  (`A`–`Z` añaden), `0`–`9`, `-`, `_` (descartar) y `+` / `*` para el portapapeles
  del sistema. `:set clipboard=unnamedplus` hace del portapapeles el registro predeterminado.
- **Operadores:** `d`, `c`, `y`, `>`, `<`, `g~`, `gu`, `gU`, `gc` (comentar,
  mediante Alternar comentario de Editora), `gq` (rellenar, mediante Rellenar región), `=`
  (volver a sangrar, mediante Volver a sangrar líneas) y las formas dobladas (`dd`, `yy`, `cc`,
  `>>`, `gcc`, `gUU`, `==`).
- **Movimientos:** `h j k l`, `w b e ge` y sus formas WORD, `0 ^ $ g_ |`,
  `f F t T ; ,`, `gg G`, `{ }`, `( )`, `%` (y `50%`), `H M L`, `+ - _`,
  marcas con `` ` `` y `'`, y búsquedas con `/`, `?`, `n`, `N`, `*`, `#`.
- **Objetos de texto:** `iw aw iW aW`, oraciones `is as`, párrafos `ip ap`,
  corchetes y paréntesis `i( a( i[ a[ i{ a{ i< a<` (y `ib`, `iB`), comillas
  `` i" a" i' a' i` a` ``, y etiquetas `it at`.
- **Ediciones:** `x X s S C D Y`, `p P gp gP`, `J gJ`, `r`, `~`, `o O`,
  `i a I A gi gI`, `Ctrl+A` / `Ctrl+X` sobre números, `u` y `Ctrl+R`, y `.`.
- **Modo visual:** todos los operadores, `o` para cambiar de extremo, `gv` para volver a seleccionar,
  `p` para reemplazar la selección, `r`, `J`, `u` / `U` / `~`, `Ctrl+A` y
  `g Ctrl+A`, y, sobre un bloque, `I`, `A` (con `$`) y `c` escribiendo en todas las líneas.
- **Macros:** `qa` … `q`, `@a`, `@@`, un contador, `@:` para la última línea de órdenes.
- **Desplazamiento y plegado:** `Ctrl+D Ctrl+U Ctrl+F Ctrl+B Ctrl+E Ctrl+Y`,
  `zz zt zb`, y `zo zc za zR zM` sobre los plegados de Editora.
- **Hacia Editora:** `gd` va a la definición, `gr` lista las referencias, `K`
  muestra la información emergente, `gR` renombra, `[d` y `]d` se mueven entre problemas, `gf` abre
  el archivo cuyo nombre está bajo el cursor, `gt` / `gT` cambian de pestaña, y `Ctrl+O` /
  `Ctrl+I` van atrás y adelante por los lugares desde los que saltaste.

Deshacer es el del propio editor: una sesión de inserción, o un cambio del modo normal, es
un paso de deshacer, y el documento vuelve a quedar limpio cuando deshaces hasta donde
guardaste. En el modo de inserción el editor escribe como siempre, con sangría automática,
cierre de corchetes, fragmentos y autocompletado. Escape cierra primero una lista de autocompletado
que esté abierta, y sale del modo de inserción la segunda vez.

## La línea de órdenes

`:` la abre en la barra de estado. `Up` y `Down` (o `Ctrl+P` y `Ctrl+N`) recorren
su historial, `Tab` completa el nombre de una orden, y `Ctrl+R` seguido de
un registro inserta ese registro. `Left`, `Right`, `Home` y `End` (o
`Ctrl+B` y `Ctrl+E`) mueven el cursor, que se muestra como una barra fina en cuanto deja
el final; escribir, `Backspace`, `Delete`, `Ctrl+W` y `Ctrl+U` actúan en él. Un rango va primero, como en Vim: `%`, `.`, `$`, números de línea, `'a`,
`'<,'>` para la selección visual, `/pattern/` y desplazamientos como `.,+3`.

| Orden | Qué hace |
| --- | --- |
| `:w`, `:wa`, `:q`, `:wq`, `:x`, `:qa`, `ZZ`, `ZQ` | Guardar, guardar todo, cerrar la pestaña, salir (se pregunta por los archivos sin guardar, como en Editora) |
| `:e file`, `:e!`, `:enew`, `:sp`, `:vs` | Abrir un archivo, revertir, un archivo nuevo, dividir el editor |
| `:s/pat/rep/flags`, `:&`, `:&&`, `&` | Sustituir, con los indicadores `g`, `c`, `i`, `I`, `n`, `e` y `&` |
| `:g/pat/cmd`, `:v/pat/cmd` | Ejecutar una orden en cada línea que coincide (o que no) |
| `:d`, `:y`, `:m`, `:t` / `:co`, `:j`, `:>`, `:<`, `:pu` | Órdenes de línea |
| `:sort`, `:sort n`, `:sort u`, `:sort!` | Ordenar líneas |
| `:norm keys` | Ejecutar teclas del modo normal en cada línea del rango |
| `:noh`, `:set` | Quitar el resaltado de búsqueda; establecer una opción |
| `:cmd edit.toggleComment` | Ejecutar cualquier comando de Editora por su id |

Los patrones usan la sintaxis de Vim, traducida para Java: grupos `\(…\)`, `\|`, `\+`,
`\=`, `\{n,m}`, `\<` y `\>`, `\v` para "very magic", `\c` y `\C`. En un
reemplazo, `&` es la coincidencia, `\1` un grupo y `\r` un salto de línea. Una búsqueda
puede llevar un desplazamiento (`/foo/e`, `/foo/+1`).

Con el indicador `c`, `:s` pregunta por cada coincidencia por turnos. La coincidencia se selecciona,
y la barra de estado pregunta `replace with … (y/n/a/q/l/^E/^Y)?`: `y` la reemplaza,
`n` la deja, `a` la reemplaza a ella y a todas las demás, `l` la reemplaza y se detiene, y
`q` o `Esc` se detiene. `Ctrl+E` y `Ctrl+Y` desplazan la vista. Cada reemplazo es su propio
paso de deshacer, como en Vim. No se puede ejecutar dentro de `:g`.

`:set` conoce `ignorecase`, `smartcase`, `hlsearch`, `incsearch`, `wrapscan`,
`clipboard`, `timeoutlen`, `surround`, `number` y `wrap` (los dos últimos son
los números de línea y el ajuste de línea de Editora).

`:registers` lista los registros que contienen algo; elige uno para ponerlo tras
el cursor. `:marks` lista las marcas; elige una para saltar a ella. Las marcas conservan su
línea y su columna como las de Vim: las líneas añadidas o borradas encima de una marca la desplazan, y una
marca se va con su línea cuando la línea se borra.

![Shelf.java en modo Vim con tres líneas seleccionadas en el modo Visual Line y la línea de órdenes de la barra de estado con :'<,'>s/total/sum/g](/screenshots/docs/vim-mode.png "Una sustitución sobre una selección Visual Line, escrita en la línea de órdenes.")

## Tu vimrc

El modo Vim lee `vimrc` en la carpeta de configuración de Editora (`~/.editora/vimrc`).
**Mapa de teclado: Editar el vimrc del modo Vim** (`vim.editVimrc`) lo abre, y la primera vez escribe
uno inicial con ejemplos. Se lee cuando arranca el modo Vim y
de nuevo cuando cambias de pestaña después de guardarlo; **Mapa de teclado: Volver a leer el vimrc
del modo Vim** lo lee al momento, y lo mismo hace `:source $MYVIMRC`.

```vim
let mapleader = "\<Space>"
nnoremap <leader>w :w<CR>
nnoremap <leader>p <Action>(palette.show)
nnoremap <leader>f <Cmd>nav.gotoFile<CR>
inoremap jk <Esc>
cnoremap <C-a> <Home>
set ignorecase smartcase
source ~/.vimrc
```

- **Asignaciones:** `map`, `noremap`, y sus formas `n`, `v`, `x`, `o`, `i` y `c`
  (línea de órdenes), `map!` y `noremap!` (modo de inserción y línea
  de órdenes), `unmap` y `mapclear` en las mismas formas, `<leader>`, `<Nop>`, y
  `<silent>`, `<buffer>` y `<nowait>`, que se aceptan y no hacen nada más.
  Una tecla que inicia una asignación más larga espera al resto, hasta `timeoutlen`
  (un segundo), y la indicación de la parte inferior de la ventana lista lo que puede seguir:
  pulsa `<Space>` y espera para ver tus asignaciones de leader.
- **Los comandos de Editora:** `<Action>(id)`, como en IdeaVim, o `<Cmd>id<CR>`. La
  página [Comandos](/commands) lista todos los comandos con su id.
- **Asignaciones `<expr>` y `let`:** el lado derecho de una asignación `<expr>`
  es una expresión, y su valor son las teclas. Por ejemplo,
  `nnoremap <expr> j v:count ? 'j' : 'gj'` y `nnoremap <expr> n 'Nn'[v:searchforward]`.
  Las expresiones tienen números y cadenas (con `"\<Esc>"` para una tecla), `?:`,
  `&&`, `||`, comparaciones incluida `=~`, aritmética, `.` y `..`, indexación
  y troceado, `v:count`, `v:count1`, `v:searchforward`, `v:register`, opciones
  (`&ignorecase`) y variables establecidas con `let g:name = …`. Las funciones son
  `mode()`, `col()`, `line()`, `getline()`, `getcmdtype()`, `getcmdline()`,
  `getcmdpos()`, `expand('%')` (y `%:p`, `%:t`, `%:h`, `<cword>`), `has()`,
  `exists()`, `len()`, `empty()`, `toupper()`, `tolower()`, `repeat()` y unas
  pocas más. No se leen las funciones de Vimscript propias (`function!`).
- **Un archivo para todos los editores:** las líneas que el modo Vim no puede usar se saltan y
  se cuentan una vez, en el registro de mensajes; las líneas de complementos y de visualización (`Plug`,
  `syntax`, `colorscheme`, `autocmd`, …) se pasan por alto sin avisar. Las líneas dentro de
  `if has('editora')` (o el `has('ide')` de IdeaVim) se leen y los demás bloques `if`
  no, así que las secciones `if has('nvim')` siguen siendo de Neovim.

## Surround y ventanas

Las órdenes de vim-surround vienen incorporadas (`:set nosurround` las desactiva):

| Teclas | Qué hace |
| --- | --- |
| `ysiw)` | Rodear una palabra con `(` `)`; `ys` acepta cualquier movimiento u objeto de texto |
| `yss]` | Rodear el texto de la línea |
| `cs"'` | Cambiar las `"` que rodean por `'` |
| `cst<em>` | Cambiar la etiqueta que rodea por `<em>` |
| `ds(` | Borrar los paréntesis que rodean, y los espacios dentro de ellos |
| `S"` en modo visual | Rodear la selección (en líneas propias en `V`) |

`(`, `[` y `{` rodean con un espacio dentro, `)`, `]`, `}` (o `b`, `r`,
`B`) sin él; `<` o `t` piden una etiqueta.

`Ctrl+W` seguido de `s` o `v` divide el editor, `w`, `p` o `h j k l`
pasa a la otra mitad, `q` o `c` cierra la división y `o` deja solo esta.
`Ctrl+W` es de Editora en el modo normal hasta que se la das a Vim en
**Ajustes → Atajos de teclado → Vim**.

## Varios cursores

Con varios cursores (añadidos con `Alt`+clic, **Añadir cursor arriba/abajo** o
**Seleccionar todas las apariciones**), una orden del modo normal se ejecuta en cada cursor:

- `x`, `dw`, `ciw`, `yss)`, un contador, un registro o `.` actúan en cada cursor, y
  `u` los deshace todos a la vez.
- Una orden que inicia el modo de inserción (`A`, `o`, `cw`) escribe en cada cursor, y
  `Esc` hace retroceder cada cursor un carácter, como en Vim. Un segundo `Esc`
  deja un solo cursor.
- El modo visual, la línea de órdenes `:`, la búsqueda con `/` y `?`, deshacer y
  grabar una macro afectan a la ventana, no a un cursor. Se ejecutan una vez, en el
  cursor principal, y los demás cursores desaparecen.
- Copiar (yank) con varios cursores guarda en el registro el texto del último.

## Campos de texto

Un cuadro de texto para escribir, como el mensaje de commit, el cuerpo de una pull request o de una
nota, o la solicitud del agente, también tiene los modos de Vim. Empieza en el modo de
inserción, así que puedes escribir enseguida. `Esc` da el modo normal, en el que el texto
toma un tinte claro, y la barra de estado muestra el modo mientras el cuadro tiene el
foco del teclado. Sin nada a medio escribir, un segundo `Esc` hace lo que hace sin
Vim (cierra el diálogo), y `Tab` sigue pasando al siguiente control. `u` es el
deshacer propio del cuadro. Los registros, las opciones y las asignaciones de tu vimrc son los del editor.
Las órdenes que actúan sobre archivos, como `:w`, no hacen nada ahí.

Un campo de una sola línea, como Buscar, la paleta de comandos o una solicitud, no tiene
modos. Recibe las teclas de edición de la línea de órdenes de Vim: `Ctrl+W` borra la
palabra anterior al cursor, `Ctrl+U` todo lo anterior, `Ctrl+H` un carácter,
y `Ctrl+R` seguido del nombre de un registro inserta ese registro. Cada una funciona
solo mientras la tabla del modo de inserción de abajo da esa tecla a Vim. Todas las demás teclas
escriben, como siempre.

## Ventanas de herramientas

En la lista, el árbol o la tabla de una ventana de herramientas, como el árbol Proyecto, Estructura,
Marcadores, Problemas o el historial de Git, los movimientos de Vim mueven la selección:

| Teclas | Qué hace |
|------|------|
| `j` / `k` | Bajar / subir una fila, con contador (`5j`) |
| `h` / `l` | En un árbol: contraer o ir al padre / expandir o entrar |
| `gg` / `G` | La primera / última fila; `5G` la fila 5 |
| `Ctrl+D` / `Ctrl+U` | Una página abajo / arriba |
| `o` | Abrir la fila, como hace `Enter` |
| `/` | Ir al campo de filtro de la ventana de herramientas, cuando lo tiene |

Cada tecla hace lo que hace en esa ventana de herramientas la tecla de flecha correspondiente o `Enter`,
así que se sigue aplicando su propio comportamiento. Todas las demás teclas son de la ventana de herramientas, como
sin Vim, y `Esc` descarta un contador a medio escribir.

## Sneak y easymotion

vim-sneak y vim-easymotion vienen incorporados, y desactivados hasta que los actives, como
en IdeaVim. Usa `:set sneak` y `:set easymotion`, o conserva en tu vimrc las líneas
`Plug 'justinmk/vim-sneak'` y `Plug 'easymotion/vim-easymotion'`,
que los activan.

- **Sneak:** `s` y dos caracteres saltan a donde aparecen a continuación, y `S` a
  donde aparecieron antes. Funciona a través de las líneas, un contador elige una coincidencia posterior, y
  distingue mayúsculas de minúsculas, como hace vim-sneak de forma predeterminada. `;` y `,` repiten el
  último sneak (hasta un `f` o un `t`), y `s` y luego `Enter` lo hace de nuevo. Tras un
  operador es `z` / `Z` (`dzab` borra hasta `ab`), y en modo visual
  `s` / `Z`. Mientras está activado, `s` y `S` dejan de ser las órdenes de sustitución
  de Vim; usa `cl` y `cc`.
- **easymotion:** `<leader><leader>` seguido de `w`, `b`, `e`, `ge`, `W`, `B`,
  `E` o `gE` etiqueta cada palabra visible (**Ir: AceJump a palabra**). `j` o `k`
  etiqueta cada línea visible, y `f`, `F`, `t`, `T` o `s` piden primero un
  carácter. Escribe una etiqueta para saltar. Las etiquetas cubren todo el texto
  visible, no solo una dirección, y no funcionan tras un operador.

## Teclas Control

Algunas teclas Control significan una cosa para Vim y otra para tu mapa de teclado: `Ctrl+D`
desplaza en Vim y añade la siguiente coincidencia en VS Code, `Ctrl+P` sube en Vim y
abre archivos en la mayoría de los editores. **Ajustes → Atajos de teclado → Vim** lista todas las teclas
Control que conoce el modo Vim, para el modo normal y para el modo de inserción, y te deja dar cada
una a Vim o a Editora; **Mapa de teclado: Asignar tecla Control de Vim…** (`vim.setControlKey`)
hace lo mismo desde la paleta. Una tecla dada a Editora hace lo que le asigne el mapa de teclado
de arriba.

Los valores predeterminados dan a Vim las teclas que sus usuarios usan sin pensar:
desplazamiento, rehacer, la lista de saltos, incrementar y decrementar, la selección por bloque y,
en el modo de inserción, borrar la palabra o la línea anterior al cursor. Dejan a
Editora copiar (`Ctrl+C`), la paleta de comandos y los archivos (`Ctrl+P`), `Ctrl+G`,
`Ctrl+N`, `Ctrl+H` y el `Ctrl+W` del modo normal. Los acordes con Alt y ⌘ siempre son
de Editora.

## Lo que aún falta

- El modo de etiquetas de Sneak, easymotion tras un operador, y las funciones de Vimscript
  propias (`function!`), las listas y los diccionarios.
- `=` en Python y en texto plano.
- En los campos de texto: las selecciones por bloque (un campo tiene una sola selección), el
  resaltado de búsqueda y las órdenes `:` que actúan sobre archivos.
- Los complementos en Lua de Neovim, que quedan fuera del alcance.

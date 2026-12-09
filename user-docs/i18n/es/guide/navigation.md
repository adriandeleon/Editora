---
title: Navegación y búsqueda
description: "Los selectores de salto, el buscador de archivos, el selector de pestañas, la búsqueda en el archivo, la búsqueda en todo el proyecto y AceJump."
source: 5e3acdff0514
---

Esta página trata los selectores difusos y los comandos de búsqueda que te llevan a cualquier parte
sin el ratón.

Para moverte por el *código* en particular (símbolos, definiciones, el ámbito en el que
estás), consulta [Navegación por el código](/docs/code-navigation).

## Paleta de comandos

La **paleta de comandos** (`palette.show`) enumera todos los comandos por nombre. Escribe unas pocas
letras (la coincidencia es difusa, consulta [Cómo funciona la coincidencia](/docs/navigation#how-matching-works)),
pulsa Enter y se ejecuta.

| Mapa de teclado | Combinación |
| --- | --- |
| Emacs | `M-x` |
| CUA, Sublime, VS Code | `Ctrl`/`Cmd`+`Shift`+`P` (VS Code también `F1`) |
| IntelliJ | `Ctrl`/`Cmd`+`Shift`+`A` |

Cada fila muestra el atajo actual del comando, y la descripción de la fila resaltada
aparece bajo la lista. La **tecla de documentación** abre la documentación de ese comando
en tu navegador: `C-h` en el mapa de teclado Emacs, y `F1` o
`Shift+F1` en los mapas de teclado que ya usan `Ctrl+H` o `F1` para otra cosa.
La línea de ayuda de la parte inferior nombra la tecla que corresponde.

Un comando también se encuentra por la primera palabra de su id cuando su título no
la lleva, así que «markdown table» encuentra los comandos *Tabla: …* de Markdown. Esas
coincidencias se ordenan por debajo de cualquier coincidencia en un título.

Un comando que no se puede ejecutar ahora mismo sigue en la lista y atenuado, con una explicación
de lo que lo habilitaría, en lugar de desaparecer.

Un lector de pantalla anuncia la fila seleccionada a medida que las flechas la mueven, con el
título y las teclas del comando, y el motivo cuando el comando no se puede ejecutar. Los demás
selectores anuncian su fila seleccionada de la misma forma.

La paleta también llega a todos los ajustes. La mayoría de las páginas de ajustes tienen un comando que
enumera los ajustes de la página con sus valores y cambia el que elijas, como
**Terminal: Cambiar un ajuste…** o **Depuración: Cambiar un ajuste…**; consulta
[La ventana de ajustes](/docs/configuration#the-settings-window).

![La paleta de comandos sobre un archivo Java con fold escrito: Ver: Plegar, Plegar todo, Alternar plegado y Plegar nivel 1 a 5, cada uno con su combinación, la descripción de la fila resaltada debajo y una línea de ayuda que nombra las teclas](/screenshots/docs/command-palette.png "La paleta después de escribir fold: cada comando que coincide, su tecla y lo que hace el resaltado.")

## Buscar en todas partes

**Buscar en todas partes** (`search.everywhere`) es un único selector sobre **comandos,
archivos del proyecto y símbolos**, así que puedes escribir el *nombre* de lo que buscas en lugar de
decidir primero en cuál de los cinco selectores de Editora, cada uno con su propia combinación,
se encuentra.

![Buscar en todas partes abierto sobre un archivo Java con la consulta theme, que enumera los archivos del proyecto que coinciden y luego los símbolos que coinciden, cada uno con su ruta](/screenshots/features/search-everywhere.png "Buscar en todas partes: archivos y símbolos desde una sola consulta.")

Con un servidor de lenguaje de Java en ejecución, los símbolos incluyen las clases del JDK y de tus
dependencias (`List`, `Assertions`), enumeradas después de las del propio proyecto y
abiertas como código fuente de biblioteca de solo lectura.

Un sigilo inicial lo restringe a una sola fuente cuando ya lo sabes:

| Prefijo | Busca |
| --- | --- |
| (ninguno) | comandos, archivos y símbolos a la vez |
| `>` | solo comandos |
| `#` | solo archivos |
| `@` | solo símbolos |

Son los sigilos de VS Code, elegidos porque la memoria muscular para ellos ya
existe.

**Ir a archivo** (`nav.gotoFile`: Ctrl+P en los mapas de teclado VS Code y Sublime,
Ctrl+Shift+N en el de IntelliJ, ⌘P y ⌘⇧O en macOS) lo abre con `#` ya
escrito, así que el nombre que escribas a continuación encuentra un archivo del proyecto esté donde esté. En una
ventana sin proyecto abre en su lugar Buscar archivo (`file.find`). El código fuente va
primero: la salida de compilación (archivos `.class`, y archivos bajo carpetas como `target/`
y `build/`) se enumera después de todos los archivos fuente que coinciden.

Mientras se construye el primer índice de un proyecto, el selector dice
**Indexando el proyecto…** en lugar de **No se encontró nada**, y un Enter pulsado
entonces abre el primer archivo en cuanto llega el índice.

Los resultados se mantienen **agrupados por fuente** en lugar de intercalarse por puntuación bruta. Las
fuentes difieren en tamaño en órdenes de magnitud (decenas de miles de símbolos,
miles de archivos, unos cientos de comandos), así que una mezcla plana llenaría la
lista con la fuente más grande y dejaría fuera las otras dos. Cada
fuente tiene una cuota garantizada (8 filas, 24 en total), los grupos compiten por su
*mejor* resultado y no por su volumen, y el límite total recorta la cola de un grupo
en lugar de eliminar una fuente por completo.

**Una consulta de una sola fuente no tiene límite.** Cuando un sigilo restringe el selector a
una fuente, o cuando la consulta está vacía (lo que enumera los comandos), no hay
una fuente más pequeña que una grande pueda desplazar, así que obtienes la lista completa: una búsqueda con `>`
enumera tantos comandos como la paleta de comandos.

Una **consulta vacía enumera todos los comandos** y no toca ningún otro corpus, así que al abrirlo
se ve una lista que se puede recorrer en lugar de un cuadro en blanco. Un sigilo solo es un *ámbito* y no
una consulta vacía: nombra lo que va a buscar y no recorre nada.

Una selección de una sola línea sirve de consulta inicial, igual que en la barra de búsqueda y en Buscar en
archivos.

Los **resultados de archivos** vienen de la misma lista de archivos del proyecto que la
búsqueda del [Mapa del proyecto](/docs/project-map#searching-the-map) y el
[filtro del árbol del proyecto](/docs/workspace#projects), actualizada mientras trabajas,
y se ordenan de la misma forma: primero el nombre tal como lo escribiste, luego el código fuente propio
del proyecto, luego el código incluido de terceros y luego las pruebas. Así los tres encuentran el mismo archivo
en primer lugar. Los proyectos se buscan hasta 200 000 archivos y 64 niveles de profundidad, y una ruta como
`core/v1/types.go` acota un nombre común.

**Mostrar en el mapa** selecciona el archivo resaltado, o el archivo de un símbolo, en el
[Mapa del proyecto](/docs/project-map), y abre la ventana del mapa si hace falta.
Su tecla es `Alt-Enter` donde el mapa de teclado la deja libre, y si no `Shift-Enter` o
`Alt-M`; la línea de ayuda la nombra.

La mitad de símbolos se apoya en el propio
[índice de símbolos del proyecto](/docs/code-navigation#go-to-symbol-in-project) de Editora, así que
funciona sin ningún servidor de lenguaje instalado.

En un [proyecto remoto](/docs/remote) cuyo host
[puede ejecutar comandos](/docs/remote#allowing-a-host-to-run-commands), el host enumera
los archivos del proyecto con un solo comando, así que los archivos se ofrecen sin recorrer la
carpeta por la red. No hay símbolos para un proyecto remoto: encontrarlos
supondría leer todos los archivos fuente a través de la conexión.

### Comandos que aún no puedes ejecutar

Un comando cuya función está desactivada se **enumera, en gris, con una explicación
que nombra el ajuste que lo habilitaría**, igual que lo trata la
[paleta de comandos](/docs/navigation#command-palette), para que sepas que el
comando existe. Las filas en gris se ordenan después de todo lo que puedes ejecutar, y tanto el cursor como el ratón las saltan.

La **descripción** de la fila resaltada aparece bajo la lista, y la tecla de documentación
(**`C-h`** en el mapa de teclado Emacs) abre la documentación de ese comando en tu
navegador. Ambas cosas coinciden con la paleta. La línea de ayuda de la parte inferior las nombra, junto a `C-n`/`C-p`.

### Abrirlo

| Mapa de teclado | Combinación |
| --- | --- |
| Emacs | `M-S-x` |
| CUA, Sublime, VS Code, IntelliJ | `Ctrl`/`Cmd`+`Shift`+`E` |

Se eligió `M-S-x` porque está junto a `M-x`.

También puede **quedarse con el atajo de la paleta de comandos**: activa *El atajo de la paleta
abre Buscar en todas partes* en **Ajustes → Interfaz → Selectores**, o
ejecuta `view.togglePaletteSearchEverywhere`. Está desactivado de forma predeterminada, porque qué selector abre una
combinación es memoria muscular y una versión nueva no debería cambiártelo. No se pierde nada al cambiarlo: una consulta vacía
enumera todos los comandos exactamente como la paleta, y al escribir también se llega a los archivos
y símbolos del proyecto. Buscar en todas partes conserva su propia combinación en ambos casos.

## Cómo funciona la coincidencia

Cada selector puntúa lo que escribiste en lugar de solo comprobar si
coincide, y pone en negrita los caracteres responsables de la coincidencia.

- **Contigüidad, límites y mayúsculas.** Un carácter gana una bonificación por caer en
  un límite de palabra (el inicio, tras un separador, una joroba de camelCase, una
  transición de letra→dígito) o por continuar una secuencia. Las coincidencias dispersas se
  penalizan. Así, un prefijo exacto gana a un acrónimo, que gana a una subsecuencia dispersa.
- **La mejor alineación, no la primera.** La coincidencia se calcula por programación
  dinámica en lugar de con avidez de izquierda a derecha, así que `mc` coincide con las dos
  jorobas de `MainController` y no con la primera `c` que aparezca.
- **Varios términos, en cualquier orden.** Los espacios dividen la consulta en términos que deben
  coincidir todos, en cualquier orden, así que `toggle git` encuentra *Git: Alternar anotaciones de blame*.
- **Las rutas conocen su nombre base.** El filtro del árbol del proyecto, los archivos de Buscar
  en todas partes y la búsqueda del Mapa del proyecto coinciden con el nombre de un archivo, y una
  consulta con una `/` coincide con la ruta relativa, así que `core/v1/types.go` o
  `cmd/kube-scheduler` pueden nombrar una carpeta además de un archivo.

Las listas agrupadas y estructurales (acciones de compilación, ramas, el árbol de Estructura)
usan el mismo algoritmo de coincidencia pero conservan su propio orden, porque un árbol que se reordena
bajo un filtro es más difícil de leer.

## Selectores de salto

Cada uno abre un selector en la propia ventana con una leyenda de sus teclas al pie. Escribe para
filtrar; Enter abre.

| Ir a | Comando | Tecla de Emacs | Otros mapas de teclado |
| --- | --- | --- | --- |
| Archivos recientes | `recent.jump` | `C-x C-r` | VS Code: Ctrl+R; IntelliJ: Ctrl+E |
| Símbolos / estructura del archivo | `structure.jump` | `M-g i` | Sublime Text: Ctrl+R; VS Code: Ctrl+Shift+O; IntelliJ: Ctrl+F12 |
| Pestañas abiertas | `buffer.jump` | `C-x b` | — |
| Ventanas de herramientas | `tool.jump` | `M-g t` | — |
| Marcadores (entre archivos) | `bookmarks.jump` | `M-g b` | — |
| Notas (entre archivos) | `notes.jump` | `M-g n` | — |
| Encabezados de Markdown, en todo el proyecto ([más](/docs/markdown#completion-and-navigation)) | `project.gotoMarkdownHeading` | (paleta) | — |

La columna **Tecla de Emacs** es el mapa de teclado Emacs predeterminado; **Otros mapas de teclado** da
las combinaciones que asignan los mapas de teclado CUA, Sublime Text, VS Code e IntelliJ IDEA (— donde
ninguno lo hace). En macOS estos usan sobre todo ⌘ en lugar de Ctrl; la
[referencia de atajos](/keybindings) enumera todos los mapas de teclado.

Los selectores comparten estilo y marcas de archivos modificados, así que un búfer sin guardar muestra el
mismo punto que ves en su pestaña. Un selector sin nada que enumerar lo dice («No hay
marcadores en este proyecto»), y muestra «Sin coincidencias» cuando lo que escribiste
no coincide con nada.

## El buscador de archivos

`C-x C-f` abre un buscador de rutas al estilo de `find-file` de Emacs con autocompletado
de prefijos. Escribe y pulsa Tab para completar, Enter para entrar en una carpeta o
abrir (o crear) un archivo. Hay un buscador de carpetas equivalente para elegir una
carpeta.

**`C-d` abre una carpeta como proyecto**, igual que
[*Proyecto: Abrir carpeta…*](/docs/workspace) (`project.open`), y cierra el buscador.
La carpeta que abre es:

- la carpeta resaltada, cuando la elegiste: escribiste su nombre o moviste el
  resaltado sobre ella;
- la carpeta que se está enumerando, cuando el campo termina en un separador de ruta y no
  has movido el resaltado (la primera fila es solo la primera entrada de la carpeta,
  no una elección);
- en la fila de un archivo, la carpeta en la que está ese archivo.

La leyenda de teclas lo muestra como «C-d abrir como proyecto». Solo se ofrece cuando
los proyectos están activados (Ajustes → Espacio de trabajo), no en el selector *Proyecto: Abrir carpeta…*
(cuyo Enter ya elige una carpeta), y no en el mapa de teclado IntelliJ de macOS,
donde `C-d` es Iniciar la depuración.

**Guardar como desde el teclado** (`file.saveAs`: `C-x C-w` en el mapa de teclado Emacs,
`Ctrl+Shift+S`, o `Cmd+Shift+S` en macOS, en los demás)
usa la misma tarjeta. Empieza desde la ruta actual del archivo con el nombre
seleccionado, así que al escribir un nombre nuevo lo sustituyes. Se enumera la carpeta en la que estás escribiendo,
y Tab completa nombres de carpetas y archivos. Enter sobre una carpeta entra en ella
y conserva el nombre del archivo, así que un segundo Enter guarda ahí. En otro caso Enter guarda
exactamente con lo que escribiste: la primera fila solo está resaltada, así que escribir
`notes` junto a `notes.txt` guarda `notes`. Mueve el resaltado sobre una fila con
las flechas para elegir ese archivo o carpeta. Un nombre relativo se guarda junto al
archivo actual, y `~` es tu carpeta personal.

## El selector de pestañas

`C-x C-b` (`switcher.show`) abre un selector al estilo de IntelliJ sobre los archivos
abiertos, enumerados en el orden de las pestañas con la pestaña actual preseleccionada. `C-n` / `C-p` o
las flechas recorren la lista, soltar Ctrl o pulsar Enter cambia de pestaña,
y `C-g` o Esc cancela. La combinación es la del mapa de teclado Emacs; los demás mapas de teclado
dejan el comando sin asignar, así que ejecútalo desde la paleta o asígnale una tecla en
Ajustes → Atajos de teclado.

**Búfer: Siguiente** (`buffer.next`) y **Búfer: Anterior** (`buffer.previous`)
pasan a la pestaña siguiente o anterior a la seleccionada, volviendo al principio en los extremos.
Ambos están en el menú **Ventana** y no tienen tecla hasta que les asignes una.

## Buscar en el archivo actual

`C-s` / `C-r` abren la barra de búsqueda y reemplazo en la parte superior del editor. Busca a medida que
escribes (de forma incremental), resalta todas las coincidencias y muestra un recuento «{n} de {total}».
Repetir `C-s` / `C-r` pasa a la coincidencia siguiente o anterior, y lo mismo hacen
Enter y Shift+Enter en el campo de búsqueda; `C-g` cierra la barra. Los interruptores de mayúsculas, regex y palabra completa están en la barra, junto con
**`AB`** (conservar mayúsculas y minúsculas) y **`Sel`** (buscar en la selección); un botón de borrar (`✕`)
vacía un campo con un clic.

**Conservar mayúsculas y minúsculas** adapta cada sustitución al uso de mayúsculas del texto que reemplaza, así que
reemplazar `foo` por `bar` reescribe `FOO` como `BAR` y `Foo` como `Bar` en lugar de
pasarlo todo a minúsculas. `snake_case` y `kebab-case` se adaptan por
segmento. **Buscar en la selección** se activa automáticamente cuando abres la barra
con una selección de *varias líneas*, limitando a ella tanto la búsqueda como Reemplazar todo y
siguiendo la región mientras editas; una selección de una sola línea sirve en cambio como consulta
inicial.

Reemplazar entiende los **grupos de captura de regex**: busca `(\w+)_(\w+)` y reemplaza
con `$2-$1`. En modo regex, `\n` y `\t` en el reemplazo insertan un salto de línea y
una tabulación, y `\\` y `\$` una barra invertida y un signo de dólar. Un reemplazo que nombra un
grupo que el patrón no tiene informa del error y deja el búfer
intacto. En modo literal (sin regex), `$` y `\` se insertan tal cual.
**Alt+Enter** pone un cursor en cada coincidencia a la vez (consulta
[Varios cursores](/docs/editing#multiple-cursors)).

Abre la barra en modo de reemplazo con `Ctrl+H` en los mapas de teclado CUA, Sublime y VS Code
o `Ctrl+R` en IntelliJ (`Option+Cmd+F` y `Cmd+R` en macOS). El
**mapa de teclado Emacs** no tiene combinación para ello: ahí `M-%` ejecuta en su lugar
[query-replace](/docs/editing#the-emacs-editing-model), el bucle de
reemplazo con confirmación, y el reemplazo propio de la barra de búsqueda sigue estando en la
barra y en la paleta.

Los interruptores de la barra de búsqueda también son comandos, así que una tecla propia puede alternarlos:
**Buscar: activar o desactivar Coincidir mayúsculas y minúsculas**, **Buscar: activar o desactivar Expresión regular**, **Buscar: activar o desactivar
Palabra completa**, **Buscar: activar o desactivar Conservar mayúsculas** y **Buscar: activar o desactivar En la selección**.
**Editar: Vaciar el campo de búsqueda** (`edit.clearSearchField`) vacía el campo de búsqueda o de
filtro en el que está el teclado, como hace su `✕`.

## Buscar en una consola

Las consolas Salida, Ejecutar, Herramientas externas y Depurar, la salida de las pruebas en Resultados
de pruebas y el Registro de la aplicación tienen cada una una barra de búsqueda. Pulsa la tecla Buscar de tu mapa de teclado
mientras la consola tiene el teclado (el Registro de la aplicación también tiene un botón **Buscar**),
o ejecuta el comando propio de la consola desde la paleta:

| Consola | Comando |
| --- | --- |
| Salida (compilaciones) | `buildOutput.find` |
| Ejecutar | `run.findInOutput` |
| Herramientas externas | `externalTool.findInOutput` |
| Depurar | `debug.findInConsole` |
| Resultados de pruebas | `test.findInOutput` |
| Registro de la aplicación | `debugLog.find` |

Ninguno tiene una tecla predeterminada; asígnales una en Ajustes → Atajos de teclado. Cada uno
muestra su panel y abre la barra. La barra busca a medida que escribes, empezando desde
donde estaba el cursor al abrirse, resalta todas las coincidencias y muestra un recuento.
Enter va a la coincidencia siguiente y Shift+Enter a la anterior, volviendo al principio,
y pulsar Buscar otra vez, o ejecutar otra vez el comando, también va a la
coincidencia siguiente. Escape cierra la barra y devuelve el teclado al texto. En el
terminal también, pulsar Buscar mientras su barra está abierta va a la coincidencia siguiente; consulta
[Buscar en el terminal](/docs/terminal#find-in-the-terminal).

## Occur

**Edición: Ocurrencias…** (`edit.occur`; `M-s o` en el mapa de teclado Emacs) es **Buscar ▸ Listar
líneas coincidentes…** en la barra de menús. Enumera cada línea del búfer actual que coincide con una
expresión regular en un selector de teclado, y elegir una salta a ella. Es la
contrapartida limitada al búfer de Buscar en archivos, y el filtro propio del selector acota
la lista aún más a medida que escribes.

## Buscar en archivos

`C-S-f` abre la ventana de herramientas **Buscar en archivos** y pone el cursor en su
campo de consulta; cuando la ventana ya está abierta, mueve el cursor ahí, y
pulsarlo de nuevo desde dentro de la ventana la cierra. Busca en el
proyecto activo (omitiendo las carpetas que empiezan por punto, los archivos binarios y los archivos de más de 2 MB) además del
texto en memoria de los búferes abiertos, así que se incluyen las ediciones sin guardar. Los resultados se
agrupan por archivo; Enter o doble clic salta a una coincidencia. Mayúsculas, regex y
palabra completa también se aplican aquí. El menú contextual de una coincidencia (o la tecla Menu, o
Shift+F10) tiene **Abrir** y **Copiar**, y la tecla Copiar de tu mapa de teclado copia la
línea de la coincidencia seleccionada, o la ruta del encabezado de un archivo. Como comandos son
**Buscar en archivos: abrir coincidencia** (`searchResults.openSelected`) y
**Buscar en archivos: copiar línea** (`searchResults.copySelected`).

![La ventana de herramientas Buscar en archivos junto a un archivo Java: la consulta discountFor, los interruptores de mayúsculas, regex y palabra completa, los campos de reemplazo, inclusión y exclusión, y luego 4 coincidencias en 4 archivos agrupadas bajo Pricing.java, Shelf.java, ShelfTest.java y README.md](/screenshots/docs/find-in-files.png "Buscar en archivos: coincidencias agrupadas por archivo, con una insignia de ripgrep cuando hizo la búsqueda.")

Mientras **Excluir de la búsqueda los archivos y carpetas de .gitignore** está activado (Ajustes →
Búsqueda, activado de forma predeterminada), Buscar en archivos omite lo que excluye el `.gitignore`
del proyecto. También omite todas las carpetas `node_modules`, incluso en un proyecto que aún no tiene
`.gitignore`, porque un `node_modules` suele contener decenas de miles de
archivos. El índice de símbolos, Ir a archivo, Buscar en todas partes, la ventana TODO y el
filtro del árbol del proyecto lo omiten de la misma forma. Para buscar dentro, añade
`!node_modules/` al `.gitignore`, o nómbralo en un glob de inclusión como
`node_modules/react/**`. Con el ajuste desactivado, el índice de símbolos e Ir a archivo
toman primero los archivos propios del proyecto y `node_modules` después, para que su límite de
archivos no se agote antes de llegar a tu propio código.

Buscar en archivos se detiene en 5000 coincidencias, y lo dice cuando se detiene ahí. La
búsqueda integrada y ripgrep omiten ambos los archivos de más de 2 MB, como un
`dist/bundle.min.js` compilado, sin contarlos, así que los resultados dicen *(truncado)*
solo cuando la búsqueda se quedó corta: en el límite de coincidencias o de archivos, o en una carpeta
que no pudo leer.

**Reemplazar en archivos** reescribe las coincidencias en todo el proyecto tras una confirmación:
los búferes abiertos se editan en memoria (se puede deshacer) y los archivos cerrados se reescriben en
disco, conservando sus finales de línea. La búsqueda se vuelve a ejecutar después para actualizar el
panel.

También hay una **ventana emergente de Buscar en archivos** ligera (`search.inFilesPopup`) si
prefieres una búsqueda rápida, centrada en el teclado, sin abrir la ventana de herramientas.

Cuando ripgrep está instalado, Buscar en archivos lo usa para buscar más rápido (**Usar ripgrep
si está disponible** en Ajustes → Búsqueda, activado de forma predeterminada). En una
[carpeta remota](/docs/remote), el ripgrep propio del host hace la búsqueda con un solo
comando cuando el host [puede ejecutar comandos](/docs/remote#allowing-a-host-to-run-commands)
y tiene `rg`; si no, cada archivo se lee a través de la conexión. Que esta
máquina tenga ripgrep no importa en ese caso.

## Plegado

El margen lleva un chevrón de plegado junto a cada región plegable. Además de hacer clic
en él:

| Acción | Comando | Tecla de Emacs | Otros mapas de teclado |
| --- | --- | --- | --- |
| Plegar en el cursor | `view.fold` | `C-c C-f` | Sublime Text: Ctrl+Shift+[ |
| Desplegar en el cursor | `view.unfold` | `C-c C-u` | Sublime Text: Ctrl+Shift+] |
| Alternar el pliegue en el cursor | `view.toggleFold` | `C-c C-t` | — |
| Plegar todo | `view.foldAll` | `C-c f` | IntelliJ: Ctrl+Shift+- |
| Desplegar todo | `view.unfoldAll` | `C-c u` | Sublime Text: Ctrl+K Ctrl+0; IntelliJ: Ctrl+Shift+= |
| Plegar por nivel de anidamiento (1 a 7) | `view.foldLevel1` … `7` | (paleta) | — |
| Plegar / desplegar recursivamente | `view.foldRecursively` / `view.unfoldRecursively` | (paleta) | — |
| Ir al pliegue superior / siguiente / anterior | `view.gotoParentFold` … | (paleta) | — |
| Plegar la selección | `view.createFoldFromSelection` | (paleta) | — |
| Quitar tus pliegues manuales | `view.removeManualFolds` | (paleta) | — |
| Plegar todos los comentarios de bloque | `view.foldAllBlockComments` | (paleta) | — |
| Plegar / desplegar todos los marcadores `#region` | `view.foldAllMarkerRegions` | (paleta) | — |
| Plegar / desplegar todo excepto el cursor | `view.foldAllExcept` / `view.unfoldAllExcept` | (paleta) | — |

![Shelf.java después de Plegar todo: cada método y los comentarios javadoc plegados a una línea cada uno, con un chevrón de plegado en el margen junto a cada región](/screenshots/docs/fold-all.png "Plegar todo contrae todas las regiones; los chevrones del margen las abren de una en una.")

**Plegar nivel *n*** contrae todo lo que está en esa profundidad de anidamiento, como
`Ctrl+K Ctrl+1..7` de VS Code. **Plegar recursivamente** contrae la región del cursor *y*
todo lo anidado dentro de ella, y desplegar recursivamente muestra todo el subárbol.
Los tres comandos **Ir al pliegue …** mueven el cursor a la cabecera de un pliegue, mostrándola
antes si está oculta. Ninguno tiene una tecla predeterminada; asígnalas desde
Ajustes → Atajos de teclado.

### Pliegues propios

**Plegar la selección** crea un rango de plegado con las líneas que elegiste, sin
base sintáctica. A diferencia de una región detectada, que se recalcula a partir del texto mientras
escribes, un rango manual se sigue a través de tus ediciones, y **se conserva entre
reinicios** con el resto de tu sesión. **Quitar rangos de plegado manuales** los borra
del archivo, tras preguntar; el texto en sí no cambia.

**Plegar todos los comentarios de bloque** y **Plegar todos los marcadores `#region`** pliegan exactamente
eso. Las familias de marcadores reconocidas son `//#region`, `//region`, `#region`,
`# region`, `#pragma region`, `<!-- #region -->` y `--region`; Markdown y
Markwhen quedan excluidos, ya que ahí `# region` es un encabezado válido.
**Plegar todo excepto el cursor** contrae todo menos el bloque en el que estás. Plegar
todo, Desplegar todo y los demás dejan el cursor donde estaba, o lo ponen en el
pliegue que ahora lo oculta.

Todos ellos se **combinan** con los pliegues que detecta Editora, y con los que informe un
servidor de lenguaje, en lugar de sustituirlos.

Donde hay un [servidor de lenguaje](/docs/lsp-editing#folding-and-selection) en ejecución, las
regiones de plegado vienen del servidor en lugar del análisis de llaves e indentación, así que
los bloques de importaciones y los javadoc se pliegan como regiones únicas. Las regiones contraídas se guardan por
archivo y se restauran con tu sesión.

## Atrás y adelante

Salta de un sitio a otro y recorre tu historial de navegación con **Ir: Atrás**
(`nav.back`) e **Ir: Adelante** (`nav.forward`), como el atrás/adelante de un navegador
para el cursor.

| Mapa de teclado | Atrás | Adelante |
| --- | --- | --- |
| Emacs | `M-,` | `C-M-,` |
| CUA | `Ctrl+Alt+Left` (`Cmd+[` en macOS) | `Ctrl+Alt+Right` (`Cmd+]` en macOS) |
| Sublime | `Alt+-` (`Ctrl+-` en macOS) | `Alt+Shift+-` (`Ctrl+Shift+-` en macOS) |
| VS Code | `Ctrl+Alt+-` (`Ctrl+-` en macOS) | `Ctrl+Shift+-` |
| IntelliJ | `Ctrl+Alt+Left` (`Option+Cmd+Left` o `Cmd+[` en macOS) | `Ctrl+Alt+Right` (`Option+Cmd+Right` o `Cmd+]` en macOS) |

### Ubicaciones recientes

**Ir: Ubicaciones recientes…** (`nav.recentLocations`) enumera el recorrido de la sesión
de la más reciente a la más antigua, y cada fila muestra **la línea en la que estabas**. Una ubicación como
`Foo.java:214` no dice nada de por qué estabas ahí, y el texto de la línea
normalmente sí.

Lee el mismo recorrido que sigue Atrás en lugar de llevar un segundo registro, así que el
selector y Atrás nunca pueden discrepar sobre dónde has estado.

El selector también **muestra una vista previa**: la fila resaltada se muestra en el editor a medida que
se mueve la selección, y al descartar el selector todo vuelve a donde estaba.
Sin esa restauración, recorrer una lista con las flechas y pulsar Escape te dejaría
donde se hubiera detenido el cursor. La vista previa navega sin tomar el foco y sin registrar
historial, así que recorrer un selector no puede convertirse en algo a lo que volver
con Atrás, y una ubicación cuyo archivo no está abierto aparece en la
[pestaña de vista previa](/docs/code-navigation#preview-tabs), así que una lista de veinte ubicaciones
cuesta una pestaña en lugar de veinte.

## AceJump

`M-g j` etiqueta cada aparición visible del siguiente carácter que escribas. Escribe una
etiqueta para saltar con el cursor ahí. **Esc** o `C-g` cancela. Es la forma más rápida de
mover el cursor a algo que puedes ver. El **modo de línea** (`nav.aceJumpLine`,
`M-g S-l`) etiqueta cada línea visible para que puedas saltar directamente a una.

## Entre el editor y las ventanas de herramientas

**Ventana: Otra** (`window.other`) lleva el teclado del editor a la
siguiente ventana de herramientas abierta, y en ciclo de vuelta al editor. **Ventana: Otra,
inverso** (`window.otherReverse`) va en sentido contrario. Todos los mapas de teclado asignan ambos,
y ambos están en el menú **Ventana**:

| Mapa de teclado | Otra | Otra, inverso |
| --- | --- | --- |
| Emacs | `C-x o` | `C-x S-o` |
| CUA, Sublime, VS Code, IntelliJ | `Alt+Page Down` (`Option+Page Down` en macOS) | `Alt+Page Up` (`Option+Page Up` en macOS) |

## Cerrar ventanas de herramientas

`M-g` cierra una ventana de herramientas con el foco (cualquiera de ellas) y devuelve el foco al
editor. *Vista: cerrar ventana de herramientas actual* (`view.closeFocusedToolWindow`,
`C-x 0`) hace lo mismo como un comando normal.

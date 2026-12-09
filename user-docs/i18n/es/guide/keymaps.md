---
title: Mapas de teclado y atajos
description: "Cambia entre cinco mapas de teclado incluidos y reasigna cualquier comando."
source: 9460edf453f0
---

Editora está pensado para el teclado, y cada acción es un comando, así que la capa del teclado
es completamente tuya para cambiarla.

## Los cinco mapas de teclado

Editora incluye cinco mapas de teclado completos, que puedes elegir en **Ajustes → Atajos de teclado** o con
`keymap.select`:

- **Emacs** (predeterminado)
- **CUA**
- **Sublime Text**
- **VS Code**
- **IntelliJ IDEA**

Ninguno es modal: son distintas correspondencias de acordes a comandos
sobre los mismos ids de comando, así que cambiar de uno a otro cambia los aceleradores sin
dejar ninguna función fuera de alcance. Para la edición modal de Vim, activa el
[Modo Vim](/docs/vim) sobre cualquiera de ellos. El cambio se aplica **al momento, sin reiniciar**, y todas las
indicaciones de acordes se actualizan con él: la barra de menús, los menús contextuales y las listas desplegables, las
descripciones emergentes de la barra de herramientas y de los botones, la paleta de comandos, las descripciones emergentes de las ventanas de herramientas y los
atajos de la página de bienvenida. Las indicaciones se escriben en la notación del
mapa de teclado y la plataforma activos: `Ctrl+Shift+P`, `⇧⌘P`, o la notación de Emacs en el
mapa de teclado Emacs.

Deshacer y comentar/descomentar también tienen acordes que se pueden escribir en teclados donde
`/` requiere Shift: `C-x u`, `C-_` y Ctrl+Shift+7 deshacen en el mapa de teclado Emacs,
y Ctrl+Shift+7 o la barra del teclado numérico comentan o descomentan en los demás mapas de teclado.

En macOS los mapas de teclado distintos de Emacs usan casi siempre ⌘ donde la
[referencia de atajos de teclado](/keybindings) muestra Ctrl. Unos pocos acordes difieren más allá del
modificador, cuando macOS se reserva el evidente: Reemplazar es ⌥⌘F en lugar de
Ctrl+H en los mapas de teclado CUA, Sublime Text y VS Code, por ejemplo. La paleta
de comandos siempre muestra el acorde que se aplica en tu equipo. Emacs usa Control
en todas las plataformas.

La notación de Emacs lee `C-` como Ctrl, `M-` como Alt (Option en macOS) y `S-` como
Shift, y un espacio separa los pasos de una secuencia: `C-x C-s` es Ctrl+X y luego
Ctrl+S.

## Teclas que pueden seguir a un prefijo

Pulsa la primera tecla de una secuencia, como `C-x` en el mapa de teclado Emacs o
`Ctrl+K` en el de VS Code, y espera un momento: una tarjeta en la parte inferior de la
ventana lista todas las teclas que pueden venir a continuación, con el comando que ejecutan. Una tecla que
lleva más allá, como `C-x v`, muestra cuántos comandos hay detrás de ella, y
al pulsarla se listan a su vez esas teclas. La lista sigue el mapa de teclado vigente y
tus propias asignaciones, se reparte en columnas cuando es larga y desaparece en cuanto
la secuencia se ejecuta o se cancela.

La tarjeta nunca toma el control del teclado: la siguiente tecla hace lo que habría hecho
sin ella. Una secuencia escrita deprisa, como `C-x C-s`, termina antes de que
aparezca la tarjeta, así que nunca se muestra.

![Shelf.java tras C-x en el mapa de teclado Emacs: una tarjeta en la parte inferior de la ventana lista, en cuatro columnas, todas las teclas que pueden seguir con su comando, como C-s Guardar, C-f Buscar archivo…, o Otro (Editor / Ventana de herramientas), y v +11 comandos para una tecla que lleva más allá](/screenshots/docs/keymap-prefix-card.png "La tarjeta tras C-x: cada tecla siguiente y el comando que ejecuta.")

## Menús y botones desde el teclado

**Vista: enfocar la barra de menús** (`view.focusMenuBar`) abre el primer menú, y
las teclas de flecha recorren la barra de menús desde ahí. Está en F10 en los mapas de teclado Emacs e IntelliJ
IDEA y en Ctrl+Shift+F10 en los mapas de teclado CUA, VS Code y Sublime Text,
donde F10 avanza un paso en el depurador. En macOS la barra de menús es la del sistema, así que el
comando indica que uses en su lugar el atajo propio del sistema.

La **tecla Menú** o **Shift+F10** (también en macOS) abre el menú contextual de la fila
seleccionada en cualquier lista, árbol y tabla, sobre esa fila. Una fila de un
menú contextual o de una lista desplegable muestra la tecla del comando que ejecuta, igual que la
barra de menús, y una fila que elimina, descarta, revierte o restablece algo se
dibuja en rojo.

Cada fila de un menú contextual y cada botón de un panel es también un comando,
así que la paleta llega a él y puedes asignarle una tecla en
[Reasignar comandos](#rebinding-commands). Un comando así actúa sobre aquello en lo que está el
teclado: la fila seleccionada, la tarjeta o la pestaña activa. Si no hay nada
ahí, o en una fila cuyo menú no lo ofrecería, la barra de estado lo indica y
no pasa nada. La descripción emergente de un botón muestra la tecla de su comando. Para las listas
de las páginas de Ajustes y de las demás ventanas, los comandos **Lista** hacen lo que hace el
menú de una fila: *Lista: Abrir*, *Lista: Copiar*, *Lista: Renombrar…*, *Lista: Activar o
desactivar*, *Lista: Eliminar*, *Lista: Subir* y *Lista: Bajar*.

Tab recorre el contenido de una ventana y se salta la barra de herramientas, las
franjas de ventanas de herramientas, los botones de cabecera de una ventana de herramientas y los botones de panel que
también ejecuta un comando; llega a ellos con sus comandos, la paleta o los menús.

## Teclas en los campos de texto

Las teclas de edición de tu mapa de teclado también funcionan en los campos de texto de Editora: el buscador
de archivos y todos los selectores y solicitudes, las barras de búsqueda del editor, las consolas, la
terminal y las tarjetas del Mapa del proyecto, y los campos de los diálogos. En el mapa de teclado
Emacs eso es `C-a` y `C-e`, `C-k` y `C-y`, y `M-DEL`, que borra la
palabra anterior al cursor (una carpeta cada vez en una ruta); en los demás mapas de teclado,
Ctrl+V, Ctrl+X, Ctrl+C y Ctrl+Z (⌘ en macOS). Un campo sigue usando su propio
Enter, Tab y Esc.

## Teclas del depurador

Todos los mapas de teclado asignan los comandos del depurador. Los del mapa de teclado Emacs se listan en
[Depuración](/docs/debugging); además de esos, `C-c C-d` seguido de
`r` reinicia, `v` muestra el valor en el cursor, `x` evalúa, `w` añade una
inspección, `l` lista los puntos de interrupción, `m` los silencia, `t` activa o desactiva el
punto de interrupción de la línea del cursor, `1` alterna un punto de interrupción temporal, `s` entra de forma
selectiva, `f` reinicia el marco y `h` aplica los cambios de código. Con Shift,
`C-c C-d S-u` ejecuta hasta el cursor pasando por encima de todos los puntos de interrupción, `C-c C-d S-a`
se vuelve a conectar a la última dirección, y en Java `C-c C-d S-m` alterna un punto de interrupción
de método, `C-c C-d S-w` un punto de observación de campo y `C-c C-d S-l` un
[punto de interrupción en lambda](/docs/debugging-breakpoints#lambda-breakpoints). Los demás mapas de teclado no tienen
teclas para los puntos de interrupción de método ni los puntos de observación de campo.

Los mapas de teclado CUA y Sublime Text usan las teclas de función de VS Code:

| Tecla | Acción |
| --- | --- |
| F5 | Iniciar o continuar |
| Shift+F5 | Detener |
| Ctrl+Shift+F5 | Reiniciar |
| F6 | Pausar (solo en CUA: en Sublime Text, F6 es la revisión ortográfica) |
| F9 | Alternar punto de interrupción |
| Shift+F9 | Alternar punto de interrupción en lambda (Java) |
| F10 | Saltar (paso por encima) |
| F11 | Entrar mientras el programa está en pausa; si no, pantalla completa |
| Shift+F11 | Salir |
| Ctrl+Shift+Y | Abrir la ventana Depurar (⌘⇧Y en macOS) |

Como F11 solo entra mientras un programa está en pausa, la pantalla completa también tiene
Ctrl+Alt+F en estos dos mapas de teclado (Ctrl+⌘F en macOS). El mapa de teclado de VS Code tiene las
mismas teclas del depurador, con F11 siempre como Entrar y Ctrl+Shift+D (⌘⇧D) para la
ventana Depurar. No tiene tecla para la pantalla completa; usa **Ventana ▸ Alternar pantalla completa** o la
paleta.

El mapa de teclado de IntelliJ IDEA añade a sus teclas habituales del depurador Ctrl+F5 Reiniciar, Alt+F8 Evaluar, Ctrl+Alt+F8
Mostrar valor en el cursor, Ctrl+Shift+F8 Puntos de interrupción, Ctrl+Alt+Shift+F8 Alternar
punto de interrupción temporal (⌥⇧⌘F8 en macOS), Ctrl+Alt+F9 Forzar ejecución hasta el cursor (⌥⌘F9
en macOS), Shift+F7 Entrar de forma selectiva y Ctrl+F9 Aplicar cambios de código.

Algunas teclas del depurador son las mismas en todos los mapas de teclado. Mientras el programa está en pausa,
Ctrl+Space completa una expresión en el campo de evaluación, la ventana Evaluar,
la solicitud de una inspección y la condición y el mensaje de registro de un punto de interrupción, y escribir `.`
abre la misma lista. En los campos de evaluación, Shift+Enter empieza un fragmento de
varias líneas, que Ctrl+Enter evalúa; las teclas de edición de tu propio mapa de teclado también funcionan
ahí. Alt+clic sobre una expresión en el editor la evalúa
([Evaluación rápida](/docs/debugging-values#quick-evaluate)).
En la ventana emergente de valores de Mostrar valor en el cursor, las teclas de flecha se mueven y despliegan,
Enter despliega una fila o carga la página siguiente, Shift+Enter añade la fila a las
inspecciones, Ctrl+C (⌘C en macOS) copia su valor y Esc cierra la ventana emergente. Consulta
[Inspeccionar valores](/docs/debugging-values#inspecting-values).

## Acordes de Java

El mapa de teclado **IntelliJ IDEA** usa los acordes de IntelliJ para las herramientas de Java:

| Acorde | Comando |
| --- | --- |
| Alt+Enter | Correcciones rápidas |
| Shift+F6 | Renombrar |
| F2 / Shift+F2 | Problema siguiente / anterior |
| Ctrl+F1 | Mostrar el problema en el cursor |
| Alt+Insert | Generar (Nuevo en el árbol Proyecto) |
| Ctrl+O / Ctrl+I | Sobrescribir / implementar métodos |
| Ctrl+Alt+L / Ctrl+Alt+O | Formatear / organizar importaciones |
| Ctrl+N, Ctrl+Alt+Shift+N | Ir al símbolo en el espacio de trabajo |
| Ctrl+Alt+B / Ctrl+Shift+B | Ir a la implementación / a la definición del tipo |
| Ctrl+H / Ctrl+Alt+H | Jerarquía de tipos / de llamadas |
| Ctrl+P | Información de parámetros |
| Ctrl+Shift+I | Vistazo a la definición |
| Ctrl+Shift+T | Archivo relacionado (prueba ⇄ clase) |
| Ctrl+Alt+V / C / F / M / P / N | Extraer variable / constante / campo / método, introducir parámetro, integrar (inline) |
| F6 / Ctrl+F6 | Mover / cambiar firma |
| Ctrl+Alt+Shift+T | Refactorizar esto |
| Ctrl+Alt+T | Rodear con |
| Ctrl+J | Insertar fragmento |
| Ctrl+Shift+Enter | Completar instrucción |
| Ctrl+Shift+Space | Autocompletado inteligente por tipo |
| Ctrl+Alt+Left / Right | Atrás / adelante |
| Ctrl+Shift+F10 | Ejecutar el contexto del cursor: la prueba del cursor (la clase, encima de su declaración), si no, el `main` de la clase, y si no, el archivo |
| Ctrl+U | Ir al supermétodo |
| Ctrl+Alt+Shift+C | Copiar el nombre completo (Copy Reference de IntelliJ) |
| Ctrl+Alt+F7 | Buscar usos |
| Ctrl+Shift+= / Ctrl+Shift+- (también en el teclado numérico) | Desplegar todo / plegar todo |

Así que en ese mapa de teclado F2 no es Renombrar (lo es Shift+F6), y Alt+Insert es Nuevo solo en el
árbol Proyecto; Nuevo archivo en el resto de sitios es Ctrl+Alt+Insert. En macOS el mapa de teclado sigue
al de IntelliJ: ⌘N es Generar en el editor y Nuevo en el árbol Proyecto, Nuevo archivo
es ⌃⌘N, ⌃I es Sobrescribir/implementar métodos, ⌘J es Insertar fragmento, ⌃⇧R ejecuta el
contexto del cursor, ⌘U va al supermétodo, ⌘⇧= / ⌘⇧- despliegan y pliegan todo, y ⌘[ / ⌘] van atrás
y adelante. El zoom del texto conserva Ctrl+= / Ctrl+- (⌘= / ⌘-). La paleta de comandos también
encuentra los comandos por los nombres que les dan IntelliJ y VS Code: **Optimize Imports**,
**Show Context Actions**, **Reformat Code**, **Find Usages**, **Go to Test**,
**Copy Reference**, **Show Call Hierarchy**, **Find Action**, **Super Method** y otros; escrito
completo, uno de esos nombres aparece el primero. Los menús de este mapa de teclado muestran Alt+Enter para Acciones de código. El
mapa de teclado **VS Code** asigna Ctrl+F12 Ir a la implementación, Alt+F12 Vistazo a la definición,
Ctrl+T Ir al símbolo en el espacio de trabajo, Shift+Alt+F Formatear documento, Shift+Alt+O
Organizar importaciones y Ctrl+Shift+Space Ayuda de firma (⌘F12, ⌥F12, ⌘T, ⇧⌥F, ⇧⌥O
y ⇧⌘Space en macOS). El mapa de teclado **CUA** tiene las mismas teclas de servidor de lenguaje
que VS Code: F2 Renombrar, F12 Ir a la definición, Shift+F12 Buscar referencias, Ctrl+.
Acciones de código (⌘. en macOS) y Shift+Alt+F Formatear documento. Ctrl+Space abre
la lista de autocompletado en todos los mapas de teclado salvo Emacs, donde pone la marca y
`C-M-i` o `M-/` completan. **Sublime Text**
añade Ctrl+Shift+R Ir al símbolo en el espacio de trabajo (⌘⇧R) y Shift+Alt+F Formatear
documento. El mapa de teclado predeterminado, **Emacs**, reúne los comandos del
servidor de lenguaje bajo un prefijo `C-c l` (`C-c l a` acciones de código, `C-c l g` generar,
`C-c l t` refactorizar esto, `C-c l r` renombrar, `C-c l f` formatear, `C-c l o` organizar
importaciones, `C-c l e` problema en el cursor, `C-c l u` deshacer la última refactorización, y
otros), `M-g s` para Ir al símbolo en el espacio de trabajo, con `M-g M-n` / `M-g M-p` para el problema siguiente y el anterior, y `M-,` /
`C-M-,` para atrás y adelante. Todos los mapas de teclado asignan Atrás y Adelante. La
página [Atajos de teclado](/keybindings) los lista todos.

## Reasignar comandos

La página **Ajustes → Atajos de teclado** lista cada comando con su acorde actual.
**Ayuda → Atajos de teclado** (`help.keyboardShortcuts`, *Atajos de teclado*
en la paleta) la abre desde cualquier sitio. Haz clic en una fila, o llega a ella con las
teclas de flecha y pulsa Enter, para mostrar sus botones:

- **Grabar** captura un acorde nuevo. Funcionan las secuencias de varias teclas como `C-x C-s`.
  El campo muestra el acorde en la notación del mapa de teclado activo (`Ctrl+Shift+K`,
  `⇧⌘K`, o `C-S-k` en el mapa de teclado Emacs), y lo mismo hacen la pregunta sobre un
  acorde en conflicto y el mensaje de la barra de estado. Enter lo guarda y Esc lo cancela.
- **Restablecer** devuelve el acorde predeterminado de ese comando. Si otro comando ha tomado
  ese acorde, Editora pregunta primero, porque el otro comando lo pierde.
- **Quitar** deja el comando sin asignar. Delete o Backspace sobre una fila hace lo mismo.
  Una asignación que quitaste o restableciste vuelve con
  [Editar: Deshacer la última eliminación](/docs/undo-history#undo-last-removal).
- **Restablecer todos los atajos** borra todas las personalizaciones del mapa de teclado en uso. Las personalizaciones
  hechas con otro mapa de teclado se quedan en ese mapa de teclado.

Un acorde no puede empezar con una tecla que escribe un carácter, como una letra, un
dígito, un signo de puntuación o Space sin otro modificador que Shift. Asignada, esa tecla
ejecutaría el comando en todos los sitios donde escribes, así que Editora la rechaza y te pide
que añadas Ctrl, Alt u otro modificador. Cuando un acorde nuevo choca con asignaciones
existentes, Editora las lista y pregunta antes de asignarlo.

![Ajustes en la página Atajos de teclado: el menú de mapa de teclado en Emacs y, debajo, una lista filtrable de todos los comandos con su acorde o Sin asignar](/screenshots/docs/settings-keymaps.png "Ajustes → Atajos de teclado: elige un mapa de teclado y luego reasigna cualquier comando de la lista de abajo.")

El campo **Filtrar comandos…** busca cada palabra que escribes, en cualquier orden, así que
`save file` encuentra **Archivo: Guardar**. También puedes escribir un acorde en cualquier notación:
`Ctrl+S`, `C-s`, `⇧⌘S` o una secuencia como `Ctrl+K Ctrl+W` lista los comandos de
ese acorde, escrito como lo escribe el mapa de teclado activo.

Los cambios se aplican al momento en todas las ventanas. Tus personalizaciones se guardan en
`settings.json` (el nombre `keymap` más entradas por comando) y se superponen al
mapa de teclado activo, así que solo guardas lo que cambias. Las personalizaciones se guardan **por
mapa de teclado**: cambiar de mapa de teclado no desasigna teclas que no tienen que ver, y volver
restaura las reasignaciones que hiciste ahí. En cambio, los atajos de comandos que ningún mapa de teclado asigna
de forma predeterminada (macros guardadas, herramientas externas y configuraciones de ejecución) te acompañan al
nuevo mapa de teclado. Cuando el nuevo mapa de teclado ya usa ese acorde, o el
acorde chocaría con uno de sus acordes, el atajo se queda en el mapa de teclado en el que
se hizo y vuelve cuando regresas a él.

Tus personalizaciones son **un único conjunto para todos los sistemas operativos**. En un mapa de teclado con una
variante para macOS (CUA, VS Code, IntelliJ IDEA y Sublime Text), un acorde que grabas
con Ctrl se usa con ⌘ en un Mac, y un acorde grabado con ⌘ en un Mac se usa
con Ctrl en Windows y Linux. Los acordes del mapa de teclado Emacs son los mismos
en todas partes. Un acorde que solo un Mac puede escribir (la tecla Control en un mapa de teclado que pone
⌘ donde los demás tienen Ctrl, o ⌘ en el mapa de teclado Emacs) sigue siendo propio del Mac,
y Windows y Linux conservan el acorde que tenían para ese comando.
La [Sincronización de ajustes](/docs/settings-sync#shortcuts) puede llevar tus personalizaciones, de
todos los mapas de teclado, a tus otros equipos; el mapa de teclado que usa cada uno sigue siendo
cosa suya.

## Las páginas de referencia

- La página [Comandos](/commands) lista todos los comandos agrupados por área, con su
  descripción y su acorde predeterminado en cada mapa de teclado.
- La página [Atajos de teclado](/keybindings) muestra las asignaciones de cada mapa de teclado agrupadas por
  área, con una pestaña por mapa de teclado.

## Modo Vim

El [Modo Vim](/docs/vim) (alfa) no es un sexto mapa de teclado, sino una capa sobre el que
elijas: Vim toma las teclas que necesita y los acordes del mapa de teclado hacen todo lo demás.
**Ajustes → Atajos de teclado → Vim** lo activa e indica qué teclas Control van a Vim
y cuáles al mapa de teclado.

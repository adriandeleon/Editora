---
title: Terminal
description: "Shells en este equipo, un host remoto, un contenedor o WSL, con integración con el shell, búsqueda en el historial, enlaces en los que se puede hacer clic y programas ejecutados o depurados en una pestaña."
source: 05085f5a6a11
---

La ventana de herramientas **Terminal** ejecuta shells dentro de Editora, uno por pestaña, en la
parte inferior de la ventana: en tu equipo, o donde se ejecutan los comandos de un proyecto,
en un [host remoto](#terminals-on-a-host-in-a-container-or-in-wsl), en un contenedor de
desarrollo o en una distribución de WSL. Un terminal enfocado se queda con el teclado, así que
Ctrl+C, Escape y los atajos propios de tu shell funcionan como en cualquier terminal.
Sus colores siguen el tema del editor a menos que
[elijas un tema de terminal](#colors-and-font), su fuente es la del editor, y un
Ctrl+clic (⌘-clic en macOS) sobre un nombre de archivo en la salida abre ese archivo en
el editor.

## Abrir un terminal

**Ventana de herramientas: Terminal** (`tool.terminal`) muestra la ventana de herramientas e inicia un
shell si no hay ninguno en ejecución. Cuando el Terminal está abierto pero el teclado está
en otro sitio, lleva el teclado al terminal; ejecútalo desde dentro del
terminal para ocultar la ventana. Los shells de un Terminal oculto siguen ejecutándose, y la
siguiente vez que lo alternas vuelven a aparecer. El menú Ventana tiene **Terminal** y **Nuevo
terminal**, y el menú Archivo tiene **Abrir terminal aquí**.

![La ventana de herramientas Terminal bajo el editor, ejecutando git status --short y git log --oneline en la carpeta del proyecto](/screenshots/docs/terminal.png "La ventana de herramientas Terminal, iniciada en la carpeta del proyecto.")

| Acción | Comando | Emacs | IntelliJ IDEA | VS Code, CUA, Sublime Text |
| --- | --- | --- | --- | --- |
| Mostrar, enfocar u ocultar el Terminal | `tool.terminal` | `M-0` | Alt+F12 (⌥F12 en macOS) | Ctrl+\` |
| Abrir otro terminal | `terminal.new` | (paleta) | (paleta) | Ctrl+Shift+\` |
| Volver al editor, dejando el Terminal abierto | `terminal.focusEditor` | Shift+Escape | Shift+Escape | Shift+Escape |
| Cerrar el terminal seleccionado | `terminal.close` | (paleta) | (paleta) | (paleta) |
| Buscar en el terminal seleccionado | `terminal.find` | (paleta) | (paleta) | (paleta) |
| Pestaña de terminal siguiente o anterior | `terminal.next`, `terminal.previous` | (paleta) | (paleta) | (paleta) |
| Cambiar el nombre de la pestaña seleccionada | `terminal.rename` | (paleta) | (paleta) | (paleta) |
| Mover la pestaña seleccionada a la izquierda o a la derecha | `terminal.moveTabLeft`, `terminal.moveTabRight` | (paleta) | (paleta) | (paleta) |

Ctrl+\` es la tecla Control también en macOS, como en VS Code. Ejecuta los comandos
marcados con (paleta) desde la paleta de comandos, que también funciona desde dentro de un
terminal (consulta [Teclas](#keys)). Dentro de un terminal, Buscar, cambiar de pestaña y
mover pestañas también tienen teclas propias, iguales en todos los mapas de teclado: consulta
[Las teclas propias del terminal](#the-terminals-own-keys). El **+** del extremo derecho
de la barra de pestañas también abre otro terminal.

Un Terminal que queda abierto cuando sales de Editora vuelve a estar abierto en el siguiente inicio, con
un shell nuevo; se inicia sin quitarle el teclado al editor.

## Pestañas del terminal

Cada pestaña lleva una etiqueta que indica dónde se ejecuta su shell (**Local**, o el nombre del host, del
contenedor o de la distribución). Su título es el que establece el shell o su
programa; si no, mientras el shell ejecuta algo, el nombre de ese programa
(`vim`, `npm`, `ssh`); si no, el nombre de su carpeta actual. Al señalar la pestaña
se muestra la carpeta completa. Las pestañas con el mismo título se numeran: `project`,
`project (2)`. El nombre del programa se lee en este equipo, así que una pestaña en un host,
en un contenedor o en WSL muestra su carpeta en su lugar.

El menú contextual de una pestaña tiene **Cambiar nombre de la pestaña…**, **Nuevo terminal**, **Cerrar**,
**Cerrar otras pestañas**, **Cerrar pestañas a la derecha**, **Mover pestaña a la izquierda**,
**Mover pestaña a la derecha** y [**Mover al editor**](#a-terminal-in-an-editor-tab).
**Terminal: Cerrar los otros terminales** (`terminal.closeOthers`) y **Terminal:
Cerrar los terminales de la derecha** (`terminal.closeRight`) hacen lo mismo desde la
paleta. Una pestaña renombrada conserva su nombre aunque su shell establezca otro;
renombrarla con un nombre vacío le devuelve el título del shell. Arrastra una pestaña por
su encabezado para moverla.

Cuando un programa hace sonar la campana en una pestaña que no ves, la pestaña queda marcada hasta
que la miras. Una [notificación](#notifications-and-the-clipboard) de un
programa también la marca, con el color de acento.

Una pestaña se cierra cuando haces clic en su **✕**, ejecutas **Terminal: Cerrar terminal** o el
shell termina (`exit`, o Ctrl+D en un prompt vacío). Cuando el último shell termina
o se cierra su pestaña, la ventana de herramientas Terminal se oculta y el editor recupera el
teclado. Cerrar la ventana termina sus shells. Cerrar una pestaña, una ventana o
Editora mientras un shell ejecuta un programa
[pregunta antes](#closing-a-busy-terminal).

## Un terminal en una pestaña del editor

**Mover al editor**, en el menú contextual de una pestaña de terminal, en el menú Ventana
o como **Terminal: Mover al editor** (`terminal.moveToEditor`), muestra el
terminal seleccionado como una pestaña del editor junto a tus archivos, como hace el terminal de
IntelliJ. Su shell sigue ejecutándose y conserva lo que imprimió. Si no hay ningún terminal abierto,
Mover al editor abre uno nuevo en el editor.

El menú contextual de la pestaña del editor le cambia el nombre, la cierra o la devuelve con
**Mover a la ventana de Terminal** (`terminal.moveToToolWindow`), que abre el
Terminal con ella seleccionada. Al cerrarla se pregunta antes si su shell está ejecutando
algo, como en la ventana de herramientas, y al cerrar la ventana aparece en la lista con
los demás.

## Abrir terminal aquí

**Abrir terminal aquí** abre una pestaña de terminal nueva en una carpeta concreta. Está en
el menú contextual de una pestaña, en el menú contextual del árbol del proyecto, en el
menú de la ruta de navegación y en el menú Archivo, y es el comando **Archivo: Abrir terminal
aquí** (`file.openTerminal`), que usa la carpeta del archivo activo. Sobre una
carpeta del árbol del proyecto usa esa carpeta; sobre un archivo, la carpeta del archivo.
Si la ventana de herramientas Terminal todavía no tenía ningún shell, se abre solo con esa pestaña, no
con un segundo shell en la carpeta del proyecto a su lado.

Para usar la aplicación de terminal de tu sistema en su lugar, activa **Ajustes → Terminal →
«Abrir terminal aquí» usa el terminal del sistema**. Abrir terminal aquí inicia entonces
la aplicación de terminal de tu sistema, y la ventana de herramientas Terminal no se toca.

Sobre un archivo o una carpeta de un [proyecto remoto](/docs/remote), Abrir terminal aquí
abre un terminal en ese host, en esa carpeta, diga lo que diga el ajuste del terminal
del sistema. En el [modo de interfaz simple](/docs/workspace-layout#focus-modes) los
menús contextuales reducidos no lo incluyen; el comando sigue funcionando.

Para un [despliegue](/docs/deployments), **Ejecutar → Despliegue → Abrir terminal en el
despliegue** (`deploy.terminal`) abre una pestaña en el host, en la carpeta del
despliegue.

## Dónde se inicia un shell

Un shell nuevo iniciado desde la ventana de herramientas Terminal, y no con Abrir
terminal aquí, se inicia en el primero de estos lugares que corresponda:

1. La carpeta del proyecto: en este equipo, o en su host en un
   [proyecto remoto](/docs/remote).
2. La carpeta del archivo activo, cuando es un archivo de este equipo.
3. Tu carpeta personal.

En este equipo el shell es el que indica **Ajustes → Terminal → Shell**,
o si no, el tuyo:

- **macOS y Linux:** tu shell de inicio de sesión (`$SHELL`), iniciado como shell de inicio de sesión
  para que lea tu perfil. Sin `$SHELL` es zsh en macOS y bash en
  Linux, y si no, `sh`.
- **Windows:** PowerShell 7 (`pwsh`) cuando está instalado, si no Windows
  PowerShell, y si no el símbolo del sistema (`%COMSPEC%`, `cmd.exe`).

El ajuste admite una ruta o un programa de tu `PATH`, seguido de los
argumentos que quieras, como `/bin/bash --norc` o `pwsh -NoLogo`. Un shell indicado sin
argumentos se inicia como shell de inicio de sesión (en Windows, solo bash y zsh lo hacen). Cuando
no se encuentra o no se puede ejecutar el shell indicado, el terminal inicia tu propio shell
en su lugar y la barra de estado explica por qué.

El shell se ejecuta con los mismos añadidos al `PATH` que los programas que ejecuta Editora, y
con `TERM=xterm-256color`, `COLORTERM=truecolor`, `TERM_PROGRAM=Editora` y
`TERM_PROGRAM_VERSION` establecidos.

## Terminales en un host, en un contenedor o en WSL

Una carpeta cuyos comandos se ejecutan en otro sitio también tiene allí su terminal: el
terminal de un proyecto remoto es un shell en su host SSH, y una carpeta cuyas herramientas
se ejecutan en un [contenedor de desarrollo](/docs/remote#tools-in-a-container) o en una
[distribución de WSL](/docs/remote#tools-in-wsl-windows) tiene un shell dentro de él.
La etiqueta de la pestaña nombra el host, el contenedor o la distribución, así que puedes saber de un
vistazo dónde se ejecutará un comando. Forman parte de [Remoto](/docs/remote),
que está en beta.

- **Es un terminal de verdad.** vim, htop, less y el cambio de tamaño funcionan, como en `ssh`.
- **Es el shell de inicio de sesión de la cuenta allí**: `$SHELL`, si no bash, y si no sh.
  Ajustes → Terminal → Shell indica un programa de este equipo, así que nunca
  se envía a un host.
- **Solo lugares permitidos.** Un terminal ejecuta comandos allí, así que solo se abre
  donde Editora puede ejecutar comandos: un host al que
  [diste permiso](/docs/remote#allowing-a-host-to-run-commands), o un
  [contenedor](/docs/remote#allowing-a-container) o una
  [distribución](/docs/remote#allowing-a-distribution) permitidos. Es el mismo permiso
  que usan Ejecutar, Git y los servidores de lenguaje.
- **Se abre sin congelar la ventana.** La pestaña dice *Conectando con …*
  hasta que el shell está listo.
- **Cada terminal en un host SSH usa uno de los canales de la conexión para
  programas de larga duración**, como lo hace una ejecución o un servidor de lenguaje. Cuando todos están en
  uso, al abrir otro se indica; cierra antes un terminal o detén un programa.

**Cuando se cae la conexión**, el host termina el shell y los programas en
primer plano, como ocurre cuando se cae una sesión `ssh`. Los programas iniciados con
`nohup` o dentro de tmux o screen sobreviven. La pestaña conserva lo que imprimió bajo un
aviso **Se perdió la conexión** con **Reconectar**, que inicia un shell nuevo en la
misma carpeta en cuanto vuelve la conexión.

En un contenedor o en WSL no hay conexión que perder: cuando el contenedor se detiene,
el shell termina y su pestaña se cierra. Cerrar un terminal también termina el shell dentro del
contenedor.

## Integración con el shell

Con bash o zsh, el terminal sabe dónde está el shell y dónde empieza y termina cada
comando. Editora inicia el shell con un pequeño script propio que
primero ejecuta tus archivos de inicio habituales (`~/.bash_profile`, `~/.zshrc` y el
resto), así que tu prompt, tus alias y tu `PATH` son los de siempre, y ninguno de tus
archivos se modifica. Funciona igual en un host, en un contenedor y en WSL,
donde el script se guarda en `~/.cache/editora`.

Qué te ofrece:

- **La pestaña sigue la carpeta del shell**, en cualquier máquina, y las rutas relativas
  de la salida abren el archivo correcto (consulta
  [Abrir archivos y enlaces](#open-files-and-links-from-the-output)).
- **Nuevo terminal aquí**, en el menú contextual del terminal, abre otra pestaña en
  la carpeta actual del shell.
- **Saltar entre prompts** con **Ctrl+Shift+Up** y **Ctrl+Shift+Down**
  (**⌘↑** y **⌘↓** en macOS), para volver a donde empezó cada comando.
- **Copiar la salida del último comando**, en el menú contextual, copia lo que imprimió el último
  comando. La opción solo aparece cuando el shell ha marcado sus
  prompts.

Está activada de forma predeterminada; desactívala con **Ajustes → Terminal → Integración
con la shell**, que se aplica a partir del siguiente terminal que abras. Un terminal
se inicia sin ella:

- con otros shells, como fish o PowerShell;
- con un bash o zsh que se ejecuta en el propio Windows, como Git Bash (un terminal de
  WSL sí la tiene);
- cuando **Ajustes → Terminal → Shell** le da al shell argumentos propios,
  como `/bin/bash --norc`. Solo un shell indicado solo, o únicamente con `-l`,
  la recibe.

## Buscar en el terminal

**Ctrl+Shift+F** (**⌘F** en macOS), **Terminal: Buscar** (`terminal.find`) o
**Buscar…** en el menú contextual del terminal abre una barra de búsqueda sobre el
terminal. Se resaltan todas las coincidencias del historial y de la pantalla, y
la actual empieza en la coincidencia más reciente:

- **Enter** va a la siguiente coincidencia hacia arriba, hacia la salida más antigua, y **Shift+Enter**
  hacia abajo. Ambas dan la vuelta.
- **Aa** distingue mayúsculas y minúsculas.
- **Escape** cierra la barra y devuelve el teclado al shell.

La barra cuenta las coincidencias, hasta 1.000; a partir de ahí dice *1000+* y conserva
las más recientes. Las coincidencias se quedan sobre su texto mientras llega más salida. El texto
seleccionado en una línea, si lo hay, es con lo que empieza la barra.

![La ventana de herramientas Terminal después de git log --oneline, con la barra de búsqueda abierta encima: map escrito, todas las coincidencias resaltadas en los asuntos de los commits, 4 de 4, un conmutador Aa, flechas arriba y abajo y un botón de cerrar](/screenshots/docs/terminal-find.png "Buscar en el terminal resalta todas las coincidencias del historial y las cuenta.")

## Teclas

Mientras un terminal tiene el foco, las teclas van al shell, no a Editora:

- **Ctrl+C** interrumpe el programa en ejecución, **Ctrl+W** borra una palabra y
  **Ctrl+R** busca en el historial del shell.
- **Escape** llega a vim, less y otros programas de pantalla completa. **Shift+Escape**
  (`terminal.focusEditor`) es la forma de volver al editor sin cerrar
  el Terminal.
- Las secuencias de teclas pertenecen al shell: en el mapa de teclado Emacs, `C-x` y las
  secuencias `M-g …` dentro del terminal son de Emacs o de readline, no
  de Editora.

Solo unos pocos comandos siguen llegando a Editora desde un terminal. De forma predeterminada son:

- los conmutadores de las ventanas de herramientas (`tool.*`), para que puedas abrir el árbol del proyecto u ocultar
  el Terminal sin salir de él;
- la paleta de comandos (`palette.show`);
- Buscar en todas partes (`search.everywhere`);
- los comandos del terminal (`terminal.*`).

Incluso esos solo llegan a Editora con una tecla que un shell no usa, como un
atajo Ctrl+Shift o Alt+Shift, Ctrl+\` o Alt+F12. Una tecla que usa un shell va al
shell sea cual sea el comando que le asigne el mapa de teclado: un Ctrl+letra, Ctrl+dígito,
Alt+letra o Alt+dígito simples, y cualquier tecla sin Ctrl ni Alt, incluidas las teclas F. Así,
Ctrl+K de IntelliJ, Ctrl+B y F1 de VS Code, `M-1` … `M-9` del mapa de teclado Emacs
y Alt+1 … Alt+9 de las ventanas de herramientas de IntelliJ van al shell. Un comando
pasa solo cuando su atajo es un único acorde.

De los comandos de la lista, dos tipos pasan con cualquier tecla:

- los comandos propios del Terminal (`tool.terminal` y `terminal.*`), para que siempre
  haya una salida: `M-0` en el mapa de teclado Emacs y Shift+Escape en todos los
  mapas de teclado funcionan desde dentro de un terminal;
- el `M-x` del mapa de teclado Emacs, que abre la paleta de comandos desde un terminal.

En macOS, todos los atajos con ⌘ también llegan a Editora, estén en la lista o no, ya que un shell
no usa ⌘. Las teclas ⌘ propias del terminal, que se ven abajo, se quedan en el terminal.

Cambia la lista en **Ajustes → Terminal → Comandos que llegan a Editora**:
entradas separadas por comas, donde una entrada es un id de comando, o termina en `.*`
para abarcar todos los comandos que empiezan así. Una entrada también puede ser una tecla,
escrita como la escriben los mapas de teclado de Editora, por ejemplo `M-1`: esa tecla llega entonces a
Editora sea cual sea el comando al que esté asignada. Todas las demás teclas se quedan en el shell.
Los cambios se aplican a los terminales abiertos.

### Las teclas propias del terminal

Estas pertenecen al propio terminal, en todos los mapas de teclado, y no llegan ni al
shell ni al mapa de teclado de Editora:

| Acción | Linux y Windows | macOS |
| --- | --- | --- |
| Copiar la selección | Ctrl+Shift+C, Ctrl+Insert | ⌘C |
| Pegar | Ctrl+Shift+V, Shift+Insert | ⌘V |
| [Buscar](#find-in-the-terminal) | Ctrl+Shift+F | ⌘F |
| [Saltar al prompt anterior o siguiente](#shell-integration) | Ctrl+Shift+Up, Ctrl+Shift+Down | ⌘↑, ⌘↓ |
| Pestaña de terminal siguiente o anterior | Ctrl+PageDown, Ctrl+PageUp | Ctrl+PageDown, Ctrl+PageUp |
| Mover la pestaña seleccionada a la derecha o a la izquierda | Ctrl+Shift+PageDown, Ctrl+Shift+PageUp | Ctrl+Shift+PageDown, Ctrl+Shift+PageUp |
| Desplazar el historial una página arriba o abajo | Shift+PageUp, Shift+PageDown | Shift+PageUp, Shift+PageDown |
| Desplazarse al principio del historial, o volver al prompt | Shift+Home, Shift+End | Shift+Home, Shift+End |

Las teclas del historial desplazan el historial del terminal. En un programa de pantalla completa
como vim o less, que no tiene historial, van al programa.

### Programas que piden más teclas

Normalmente un terminal no puede distinguir algunas teclas: Ctrl+I es Tab, Ctrl+M es Enter,
y Escape es el comienzo de cada tecla Alt. Los programas que conocen el **protocolo de teclado
de kitty**, como Neovim, Helix, fish y nushell, piden al terminal
teclas sin ambigüedad, y el terminal de Editora se las da: Escape por sí sola,
Ctrl+I distinta de Tab, Shift+Enter como tecla propia y, cuando el programa
lo pide, repeticiones y liberaciones de teclas. No hace falta activar nada. Un programa que
no lo pide, y tu shell en su prompt, reciben las teclas habituales del terminal, y la
petición de un programa de pantalla completa termina con él.

### Alt y Option

En Linux y Windows, Alt es la tecla Meta del shell: Alt+B y Alt+F se mueven por
palabras en readline, como `M-b` y `M-f`. En macOS, Option escribe los caracteres
que tu distribución de teclado le asigna, como @ [ ] { } en muchas distribuciones. Activa
**Ajustes → Terminal → Tecla Option como Meta (macOS)** para que Option sea la
tecla Meta del shell.

### Copiar y pegar

Copiar y Pegar propios del terminal son **Ctrl+Shift+C** y **Ctrl+Shift+V**
(**⌘C** y **⌘V** en macOS), y **Ctrl+Insert** y **Shift+Insert** como en
otros terminales. Ctrl+C y Ctrl+V simples pertenecen al shell. En un programa que
lee el ratón, como htop, vim o tmux, mantén pulsada **Shift** para seleccionar texto
en lugar de hacer clic en el programa.

Seleccionar texto:

- **Arrastra** para seleccionar. La selección termina en el borde entre caracteres
  más cercano al puntero, y lo que se resalta es exactamente lo que se copia.
- **Doble clic** selecciona una palabra y **triple clic** una línea.
- **Arrastra más allá del borde superior o inferior** del terminal para desplazar el historial mientras
  seleccionas; cuanto más lejos esté el puntero, más rápido se desplaza.
- **Alt+arrastrar** (**Option+arrastrar** en macOS) selecciona un bloque de columnas, como
  una columna de `ls -l`; se copia una fila por línea. Donde tu escritorio
  mueve las ventanas con Alt+arrastrar, como hacen GNOME y KDE, usa **Ctrl+Alt+arrastrar**.
- Escribir no borra la selección, así que puedes escribir un comando bajo una
  selección de la salida de encima. La selección desaparece cuando se redibuja el texto que tiene
  debajo, y se queda sobre su texto cuando cambias el tamaño del terminal.
- **Ajustes → Terminal → Copiar al seleccionar** copia una selección al portapapeles
  en cuanto la haces.

En Linux, una selección también es la *selección primaria* que otras aplicaciones de Linux pegan
con el botón central del ratón, y un **clic central** en el terminal pega la
selección primaria. Esto usa `wl-copy` y `wl-paste` en Wayland, o `xclip` o
`xsel` en X11; sin ellos, y en macOS y Windows, un clic central pega
el portapapeles.

El menú contextual del terminal tiene Copiar, Pegar, Seleccionar todo, Copiar la salida del último
comando, Borrar el historial, Nuevo terminal aquí y Buscar…, y, sobre un enlace, Abrir
enlace y Copiar dirección del enlace (consulta
[Abrir archivos y enlaces](#open-files-and-links-from-the-output)). Borrar
el historial descarta el historial y conserva lo que hay en la pantalla.

Un pegado es texto, nunca pulsaciones de teclas: los caracteres de control del portapapeles se
descartan, así que un pegado no puede ejecutar un comando por sí solo ni terminar antes de tiempo el
pegado entre corchetes de bash. Pegar varias líneas en un programa que ejecutaría cada línea a medida que
llega, como `sh`, un REPL o un shell remoto antiguo, pregunta antes, con
**Cancelar** como opción predeterminada. bash y zsh marcan el pegado y nunca preguntan. **No volver
a preguntar** en la pregunta desactiva **Ajustes → Terminal → Confirmar al pegar
varias líneas**.

## Abrir archivos y enlaces desde la salida

Mantén pulsada **Ctrl** (**⌘** en macOS) y señala un nombre de archivo, una ruta o una URL en la
salida del terminal: se subraya cuando se puede abrir. Haz clic para abrirlo:

- **Un archivo** se abre en el editor. Una posición detrás de él, como la imprimen los compiladores, los
  ejecutores de pruebas y las trazas de pila (`src/Main.java:42` o
  `src/Main.java:42:7`), pone el cursor en esa línea y columna.
- **Una carpeta** se muestra en el árbol del proyecto.
- **Una URL** (`http`, `https`, `ftp`, `ftps` o `mailto`) se abre en tu navegador
  o tu aplicación de correo. Una URL `file://` se trata como la ruta que nombra, incluida una
  que nombra este equipo, como las escribe `ls --hyperlink`.

Una ruta relativa se interpreta respecto a la carpeta actual del shell, así que un nombre suelto de
`ls` o una ruta de `grep -n` funciona tal como se imprime. En un host, es una ruta del
host, y el archivo se abre desde allí. Solo se subraya una ruta que existe,
así que las palabras normales nunca se convierten en enlaces. Sobre un enlace, el menú contextual
del terminal tiene **Abrir enlace**, que hace lo mismo que el clic, y
**Copiar dirección del enlace**.

**Los hipervínculos que imprimen los programas** funcionan igual. Herramientas como
`ls --hyperlink`, gcc y git pueden marcar texto como enlace a una dirección que
elijan (hipervínculos OSC 8); Ctrl+clic abre esa dirección. Cuando el texto
no es la propia dirección, al señalarlo con Ctrl pulsada se muestra antes la dirección
real. Solo se abren los enlaces `http`, `https`, `ftp`, `mailto` y `file`.

Un clic simple nunca abre un enlace: inicia una selección, o va a un programa
como vim o tmux que lee el ratón.

## Notificaciones y el portapapeles

**Notificaciones.** Un programa puede pedir una notificación de escritorio, como hace una compilación
o una ejecución de pruebas larga al terminar; Editora entiende las dos formas
habituales, OSC 9 y OSC 777. Por ejemplo:

```sh
make; printf '\e]777;notify;make;finished\a'
```

La pestaña de la notificación queda marcada si no la ves, y la notificación
llega a tu escritorio a menos que estés mirando ese terminal en la ventana
enfocada. Se muestra con `notify-send` en Linux (o directamente mediante el
servicio de notificaciones del escritorio cuando esa herramienta no está instalada), con
el Centro de notificaciones en macOS y como notificación emergente en Windows. Un terminal publica como
máximo una notificación cada dos segundos; las demás solo marcan su pestaña. Desactiva la
parte de escritorio con **Ajustes → Terminal → Notificaciones de escritorio**.

**El portapapeles.** Un programa puede poner texto en tu portapapeles (OSC 52), que es
como tmux y los editores de terminal copian por SSH. Un programa nunca puede leer el
portapapeles: esa petición queda sin respuesta. Desactiva las escrituras con **Ajustes →
Terminal → Permitir que los programas copien al portapapeles**.

## Escribir con una conexión lenta

En un enlace lento con un host, lo que escribes aparece al instante, atenuado, antes de que el
shell lo devuelva como eco, y se reemplaza por el eco real cuando llega. Esto es la
**escritura anticipada**. Solo empieza cuando los ecos tardan más de 100 ms, así que un shell en
este equipo nunca se ve afectado, y no interviene en los programas de pantalla completa
como vim. Desactívala con **Ajustes → Terminal → Escritura anticipada**.

## Ejecutar y depurar programas en un terminal

Los programas que dibujan en la pantalla, leen teclas sueltas o piden una contraseña necesitan
un terminal de verdad, y las consolas de Ejecutar y Depurar no lo son. Para esos:

- La opción **Consola:
  Ejecutar en una pestaña de Terminal** de una [configuración de ejecución](/docs/run-debug#run-configurations) ejecuta su programa en la ventana de herramientas Terminal. Un
  paso previo al lanzamiento sigue ejecutándose en la consola de Ejecutar.
- **Ejecutar el programa en una pestaña de Terminal**, en la tarjeta **Programas depurados**
  de **Ajustes → Depuración**, hace lo mismo para un programa Java, Python o
  JavaScript que depuras. Necesita que **Ejecutar el programa depurado en la
  consola de depuración (entrada del programa)**, a su lado, también esté activado (consulta
  [Entrada del programa](/docs/debugging#program-input-in-the-debug-console)). La
  primera línea de la consola de depuración nombra la pestaña en la que se ejecuta el programa.

El programa se ejecuta donde se ejecuta su configuración o su archivo: en este equipo, en
el host del proyecto, o en su contenedor o distribución de WSL. Su pestaña lleva el nombre
de la configuración o del archivo, y el botón Detener y la
franja de la ventana de herramientas Ejecutar lo siguen. Las variables de entorno de la configuración prevalecen sobre las que
establece el perfil de inicio de sesión, y una carpeta de trabajo que no existe hace fallar la ejecución, como
en la consola.

Cuando el programa termina, la pestaña se queda, con lo que imprimió y su código de salida en
la esquina. La siguiente ejecución de la misma configuración ocupa el lugar de esa pestaña
en vez de abrir otra; una ejecución que sigue en marcha conserva su pestaña. Cerrar la pestaña
mientras el programa sigue ejecutándose pregunta antes.

## Colores y fuente

El terminal toma sus colores del
[tema del editor](/docs/themes-fonts) activo: el color de las palabras clave del tema pasa a ser el
rojo del terminal, su color de los números el azul, y así sucesivamente, con los colores de
fondo y de texto del editor detrás y delante. Cambiar de tema vuelve a colorear
al instante los terminales abiertos.

Para darle al terminal colores propios, elige un esquema en **Ajustes →
Terminal → Tema**. **Tema del editor**, el predeterminado, es el comportamiento descrito arriba. Las
demás opciones son esquemas de colores de terminal fijos, agrupados bajo los encabezados **Claros** y
**Oscuros**:

- **Editora Dark** y **Editora Light**: los colores de terminal de los temas principales del editor,
  que se mantienen muestre lo que muestre el editor
- **Solarized Dark** y **Solarized Light**
- **Dracula**
- **Nord**
- **Gruvbox Dark** y **Gruvbox Light**
- **One Half Dark** y **One Half Light**
- **Tango Dark** y **Tango Light**
- **Campbell**, el predeterminado de Windows Terminal

Un esquema usa los dieciséis colores que publican sus autores, así que un shell se ve como
en otros terminales con ese esquema. No cambia cuando cambias de tema del
editor, así que un editor claro puede estar junto a un terminal oscuro. Elegir un
esquema vuelve a colorear al instante los terminales abiertos. El texto demasiado tenue sobre el
fondo de un esquema se oscurece o se aclara lo justo para seguir siendo legible.

La fuente siempre es la del editor. **Ajustes → Terminal → Tamaño del texto** establece el
tamaño del terminal por separado; 0 mantiene el tamaño del editor. En ambos casos el
terminal sigue el zoom de texto del editor.

Los iconos que imprimen herramientas como `eza`, `lsd` y los prompts de powerline se dibujan con una
[Nerd Font](https://www.nerdfonts.com): la versión Nerd Font de la fuente del editor
si la tienes instalada, y si no Symbols Nerd Font, que viene con
Editora, así que los iconos se ven sin instalar nada. Sus iconos se dibujan un
poco más anchos que un carácter, como los dibujan las versiones Nerd Font de las fuentes de texto;
los separadores de powerline se quedan al tamaño del texto.

## Cerrar un terminal ocupado

Cerrar un terminal cuyo shell está ejecutando un programa, como una compilación o un
servidor, pregunta antes y nombra el programa. **Cancelar** es la opción predeterminada; **Cerrar**
termina el programa junto con el shell. En un host, un contenedor o WSL, Editora pregunta a
esa máquina qué programas está ejecutando el shell; cuando la máquina no
responde en unos segundos, la pestaña se cierra sin preguntar. Una pestaña que ejecuta un
programa de Ejecutar o Depurar pregunta igual mientras el programa se ejecuta.

Cerrar una ventana, o salir de Editora, pregunta una sola vez por todos los terminales que
están ejecutando programas, con una lista de cada pestaña y lo que ejecuta. Desactiva ambas preguntas
con **Ajustes → Terminal → Preguntar antes de cerrar un terminal que está ejecutando
un programa**.

## Ajustes

**Ajustes → Terminal** (en Lenguajes y herramientas), o **Terminal: Cambiar un
ajuste…** (`terminal.changeSetting`) para elegir uno desde la paleta:

| Ajuste | Predeterminado | Qué hace |
| --- | --- | --- |
| Shell | (vacío) | El shell que se inicia en este equipo, con sus argumentos. Vacío usa tu propio shell; consulta [Dónde se inicia un shell](#where-a-shell-starts). |
| Integración con la shell | Activado | Inicia bash y zsh con la [integración con el shell](#shell-integration) de Editora. |
| Escritura anticipada | Activado | Muestra lo que escribes antes de que un shell lento lo devuelva como eco; consulta [Escribir con una conexión lenta](#typing-over-a-slow-connection). |
| «Abrir terminal aquí» usa el terminal del sistema | Desactivado | Desactivado: [Abrir terminal aquí](#open-terminal-here) abre una pestaña en la ventana de herramientas Terminal. Activado: inicia la aplicación de terminal de tu sistema. |
| Tema | Tema del editor | Los colores del terminal. Tema del editor sigue el tema del editor; cualquier otra opción es un esquema de colores fijo. Consulta [Colores y fuente](#colors-and-font). |
| Tamaño del texto | 0 | El tamaño del texto del terminal, de 6 a 72. 0 usa el tamaño del editor. |
| Cursor | Bloque | Bloque, Subrayado o Barra. |
| Destellar con el carácter de campana | Activado | Hace destellar el terminal cuando un programa hace sonar la campana, y marca su pestaña cuando no está a la vista. |
| Líneas de historial | 5.000 | Líneas de historial que se conservan por encima de la pantalla, hasta 50.000. Cada terminal puede usar unos 1 MB por cada 1.000 líneas. |
| Comandos que llegan a Editora | `tool.*, palette.show, search.everywhere, terminal.*` | Consulta [Teclas](#keys). |
| Tecla Option como Meta (macOS) | Desactivado | Activado: Option+tecla es la tecla Meta del shell. Desactivado: Option escribe los caracteres de tu distribución de teclado. Consulta [Alt y Option](#alt-and-option). |
| Confirmar al pegar varias líneas | Activado | Pregunta antes de pegar varias líneas en un programa que ejecutaría cada una al instante; consulta [Copiar y pegar](#copy-and-paste). |
| Copiar al seleccionar | Desactivado | Copia una selección al portapapeles en cuanto se hace; consulta [Copiar y pegar](#copy-and-paste). |
| Permitir que los programas copien al portapapeles | Activado | Los programas pueden poner texto en el portapapeles (OSC 52); consulta [Notificaciones y el portapapeles](#notifications-and-the-clipboard). |
| Notificaciones de escritorio | Activado | La notificación de un programa llega al escritorio además de marcar su pestaña; consulta [Notificaciones y el portapapeles](#notifications-and-the-clipboard). |
| Preguntar antes de cerrar un terminal que está ejecutando un programa | Activado | Consulta [Cerrar un terminal ocupado](#closing-a-busy-terminal). |

El tema, el tamaño del texto, el cursor, la campana, la escritura anticipada, la lista de comandos, la tecla Option, la
pregunta al pegar, copiar al seleccionar, los interruptores del portapapeles y de las notificaciones y la
pregunta al cerrar se aplican a los terminales abiertos. El shell, la integración con
el shell y el historial se aplican a partir del siguiente terminal que abras.

## Limitaciones conocidas

- **Los prompts pensados para terminales oscuros se leen mal con temas claros.** Algunos
  temas de prompt, como *agnoster* de Oh My Bash, dibujan el texto en el color
  predeterminado sobre un segmento negro, que queda oscuro sobre oscuro con un tema de editor claro.
  Ninguna paleta de terminal lo arregla; usa un tema de prompt adecuado para fondos
  claros, un tema de editor oscuro o un
  [tema de terminal](#colors-and-font) oscuro.
- Sin [integración con el shell](#shell-integration) (otro shell, un bash o
  zsh en Windows como Git Bash, un ajuste Shell con argumentos propios,
  o el ajuste desactivado), Editora lee la carpeta actual de un shell solo en Linux y macOS.
  En Windows, los títulos de las pestañas no siguen entonces la carpeta, y solo las rutas absolutas
  y las URL de la salida se convierten en enlaces, no las rutas relativas. Un terminal en un host
  necesita la integración con el shell para conocer la carpeta.
- El `/bin/bash` propio de macOS es la versión 3.2, que no puede marcar dónde empieza la salida
  de un comando: Copiar la salida del último comando necesita zsh o bash 4.4 o posterior.
- Buscar encuentra coincidencias dentro de una línea de la pantalla. Para él, el texto que se ajustó a la
  línea siguiente son dos líneas.
- Los shells no sobreviven a Editora: un Terminal que vuelve a abrirse en el siguiente inicio tiene shells
  nuevos, sin la salida de los anteriores.

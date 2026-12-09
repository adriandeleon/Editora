---
title: Proyectos, ventanas y archivos
description: "Proyectos y varias ventanas, el árbol del Proyecto, pestañas, guardar y revertir, codificaciones de archivo y detección de cambios externos."
source: d74d636e5b0a
---

**En esta página:** [Proyectos](#projects) · [Mapa del proyecto](#project-map) ·
[Empezar un proyecto desde una plantilla](#starting-a-project-from-a-template) ·
[Ajustes que un proyecto puede confirmar](#settings-a-project-can-commit) ·
[Varias ventanas](#multiple-windows) · [Pestañas](#tabs) ·
[Guardar y revertir](#saving-and-reverting) ·
[Codificaciones de archivo](#file-encodings) ·
[Detección de cambios externos](#external-change-detection). Los grupos de editores, las ventanas
de herramientas y los modos de enfoque están en [Disposición, ventanas y modos de enfoque](/docs/workspace-layout);
[Historial local](/docs/local-history) y [Carpetas de confianza](/docs/trusted-folders)
tienen páginas propias.

## Proyectos

Un proyecto es un espacio de trabajo de una sola carpeta al estilo de VS Code: una carpeta raíz más su
**propia sesión guardada** (archivos abiertos con cursores y fijaciones, la pestaña activa, los pliegues,
la disposición de los grupos de editores y la disposición de las ventanas de herramientas). Los proyectos están **activados de forma predeterminada**;
Ajustes → Espacio de trabajo los desactiva.

| Acción | Comando | Tecla de Emacs |
| --- | --- | --- |
| Abrir una carpeta como proyecto | `project.open` | `C-x C-p` |
| Cambiar de proyecto | `project.switch` | `C-x p` |
| Nuevo proyecto desde una plantilla | `project.newFromTemplate` | (paleta) |
| Editar los ajustes de este proyecto | `project.editSettings` | (paleta) |

Desde el [buscador de archivos](/docs/navigation#the-file-finder) (`C-x C-f`), `C-d`
también abre como proyecto la carpeta resaltada.

La ventana de herramientas **Proyecto** muestra el árbol de carpetas con navegación por teclado, un
filtro que busca en todo el proyecto por nombre de archivo, iconos por tipo de archivo y
acciones de clic derecho: nuevo archivo, **nueva carpeta**, nuevo desde plantilla, renombrar, mostrar,
**Mostrar en el mapa**, abrir terminal, Mostrar historial local y preparar/revertir en Git. El
menú de una carpeta también tiene **Buscar en la carpeta…** y Git ▸ **Mostrar historial de Git**.
Escribir en el filtro resalta la primera coincidencia, así que Enter la abre y Down
sigue desde ahí. La **raíz del proyecto también tiene su propio menú** (sin
renombrar, para que no puedas mover el proyecto entero).

El filtro busca en todos los archivos del proyecto, por profundos que estén, y nunca enumera
`.git`. Una ruta como `core/v1/types.go` acota un nombre común. Buscar
en todas partes, la búsqueda del Mapa del proyecto y el filtro del árbol comparten una lista de los
archivos del proyecto, actualizada mientras trabajas, y ordenan las coincidencias de la misma forma: primero el
nombre tal como lo escribiste, luego el código fuente propio del proyecto, luego el código de terceros,
luego las pruebas. Así, cada uno de ellos encuentra primero el mismo archivo.
Desde el teclado, **F2** cambia el nombre y **Delete** elimina el archivo seleccionado, y
la **tecla de menú** o **Shift+F10** abre el menú contextual de la fila seleccionada (también en
las ventanas de herramientas Marcadores, Notas, TODO, Historial de Git y Estructura). Renombrar o
mover un archivo o una carpeta conserva sus marcadores, notas personales, puntos de interrupción, estado
de plegado y demás ajustes por archivo.
Los marcadores y las notas son propios de cada proyecto. Cerrar un proyecto te devuelve a la
sesión global, sin proyecto.

Una carpeta en otra máquina también puede ser un proyecto: conectarse a ella por SFTP
la abre como proyecto en su propia ventana. Consulta
[Carpetas remotas como proyectos](/docs/remote#remote-folders-as-projects).

**Eliminar** mueve los archivos a la papelera del sistema en Linux y macOS, y la
confirmación dice qué va a pasar. Windows elimina de forma permanente, igual que con cualquier
archivo que la papelera no puede aceptar; una eliminación permanente pregunta con **Cancelar** como
botón predeterminado.

Selecciona varios archivos y carpetas en el árbol con Ctrl/Cmd-clic y Shift-clic, y
arrástralos sobre una carpeta para moverlos, con las pestañas abiertas siguiendo a la nueva ruta; un
conflicto de nombres se omite en lugar de sobrescribirse, y una carpeta no se puede mover dentro de
su propio subárbol. Arrastrar un solo archivo lo mueve al instante; arrastrar una **carpeta** o
**varios elementos** pregunta antes. **Deshacer movimiento** en el menú contextual del árbol devuelve
el último movimiento por arrastre. **Eliminar** actúa sobre toda la selección a la vez: los archivos sin guardar
reciben una sola decisión Guardar/Descartar/Cancelar antes de que empiece el lote, y Editora guarda
una copia en el Historial local de cada archivo de texto (hasta 5 MB) antes de quitar nada.

Los archivos abiertos en cualquier pestaña del editor llevan una marca de acento en el árbol; el archivo activo
usa una marca más intensa. El menú de un archivo o una carpeta también puede añadir directamente un marcador en la primera línea
o una nota personal, con indicadores compactos que muestran ambas anotaciones.

Sin ningún proyecto abierto, la ventana de herramientas Proyecto se convierte en un explorador
**Carpeta actual** con raíz en el directorio padre del archivo activo, y
sigue a la pestaña con el foco mientras cambias de archivo. La ventana del [Mapa del proyecto](/docs/project-map)
no lo sigue: se queda en la carpeta sobre la que se abrió.

### Mapa del proyecto

El **Mapa del proyecto** muestra el proyecto en un lienzo espacial, en una ventana
propia: columnas de carpetas al estilo Miller, la estructura de un archivo y tarjetas de código
de solo lectura que responden a Ir a la definición, Buscar usos y las demás preguntas sobre el código
junto al mapa. Ábrelo con **Mapa** junto al campo de búsqueda de la ventana de herramientas Proyecto,
`Alt+Shift+1` (`⇧⌘1` en macOS, `C-c o m` en Emacs) o
`project.toggleMapView`. Consulta [Mapa del proyecto](/docs/project-map) para la guía
completa.

### Empezar un proyecto desde una plantilla

**Nuevo proyecto desde plantilla** (`project.newFromTemplate`) crea una carpeta nueva
a partir de una plantilla de varios archivos y la abre como proyecto en su propia ventana; consulta
[Empezar un proyecto](/docs/snippets-templates#starting-a-project).

### Ajustes que un proyecto puede confirmar

Un proyecto puede llevar un archivo `.editora/settings.json` con valores que sustituyen
los tuyos para cualquiera que abra ese proyecto, así que viajan con el repositorio:

- cómo se editan sus archivos: estilo de sangría, tamaño de tabulación, reglas (también por lenguaje),
  ajuste de línea para el código y para la prosa, eliminar los espacios en blanco finales y terminar
  los archivos con un salto de línea al guardar, y el idioma de la revisión ortográfica;
- el comando que ejecuta cada herramienta de compilación, y el programa de los depuradores de Java, Python y
  JavaScript;
- **qué servidor de lenguaje ejecutar para un lenguaje, y si ejecutarlo**, y
  las opciones del servidor de Bash, como los argumentos de ShellCheck y el estilo de shfmt
  (consulta [Opciones del servidor de Bash](/docs/shell#bash-server-options)).

Así, un repositorio puede usar sangría de dos espacios y un servidor de lenguaje con JDK 17
mientras otro usa tabulaciones y uno con JDK 25, y nadie tiene que cambiar una
preferencia global al pasar de uno a otro.

Los valores solo se aplican una vez que la carpeta es de confianza: ejecuta *Proyecto: Confiar en los ajustes
de este proyecto* (`lsp.trustProjectSettings`), o usa **Confiar en la carpeta…** en
Ajustes. Las reglas de `.editorconfig` de un archivo siguen teniendo prioridad sobre los
valores del proyecto.

En la ventana de un proyecto, Ajustes tiene arriba un selector **Editar ajustes de Todos los proyectos | Este proyecto: nombre**.
Elige **Este proyecto** (el título de la ventana nombra entonces también el proyecto)
para cambiar los valores del proyecto en las mismas filas que usas para
los tuyos; el cambio se escribe en `.editora/settings.json`. En **Todos los proyectos**, una fila
que fija el proyecto dice «Sustituido por este proyecto», y en **Este proyecto** dice
«Fijado para este proyecto» y ofrece **Usar mi ajuste**.

**Proyecto: editar los ajustes del proyecto…** (`project.editSettings`) crea el archivo
con un ejemplo y lo abre. La apariencia, el mapa de teclado y las fuentes siguen siendo personales,
porque descargar un repositorio no debería reorganizar el editor de otra persona.
La lista completa, las claves del archivo y las reglas de confianza están en
[Configuración](/docs/configuration#inside-a-project). Las configuraciones de ejecución tienen
su propio archivo compartido, descrito en [Ejecución y depuración](/docs/run-debug).

## Varias ventanas

Cuando los proyectos están activados, **cada proyecto se abre en su propia ventana**, con sus propias
pestañas, ventanas de herramientas y sesión. El selector de proyectos de la ventana actúa como selector
de ventanas: elegir un proyecto pone el foco en esa ventana o la abre. El conjunto de ventanas abiertas
se recuerda y se restaura en el siguiente arranque. Con los proyectos desactivados,
Editora se queda en una sola ventana.

Todo lo que hay en una ventana actúa sobre el proyecto de esa ventana, sea cual sea la ventana que usaste
por última vez: Git, *Proyecto: editar los ajustes del proyecto…*, exportar e importar configuraciones
de ejecución, dónde se ofrece un archivo nuevo y dónde empieza el buscador de archivos, el
`${projectName}` de una plantilla, las variables de fragmentos como `$WORKSPACE_FOLDER`, la
carpeta de trabajo del agente de IA y la búsqueda de los archivos de una traza de pila. Un archivo
reciente que pertenece a otro proyecto abierto se abre en la ventana de ese proyecto.

Volver a lanzar Editora mientras está en ejecución pasa el lanzamiento al editor
en ejecución en lugar de iniciar un segundo proceso. Arranca con `--new-instance` cuando
quieras uno aparte; consulta la [línea de comandos](/docs/cli).

## Pestañas

Las pestañas se pueden arrastrar para reordenarlas y se pueden **fijar**. La barra de pestañas, el
selector y el selector de archivos abiertos muestran la misma marca de archivo sin guardar. Cierra
la última pestaña y el editor queda vacío (no vuelve a crear un búfer
Sin título). Dos archivos abiertos con el mismo nombre muestran su carpeta en la pestaña
(`pom.xml · core`, `pom.xml · web`); el sufijo aparece cuando se abre el segundo
y desaparece cuando se cierra.

Las pestañas de imagen, de PDF y hexadecimales son pestañas como cualquier otra: su menú contextual tiene
Cerrar, Cerrar otras pestañas, Cerrar todas las pestañas, Cerrar pestañas sin modificar, Cerrar pestañas a la
izquierda y a la derecha, Mostrar en el mapa, Mostrar en el explorador de archivos, Abrir terminal aquí,
Copiar ruta y Fijar pestaña, y una fijación se conserva tras un reinicio. Unas diferencias, la revisión
de una pull request, una vista previa de Markdown, un terminal movido al editor, Bienvenido y Doctor
también tienen las filas de Cerrar, después de las suyas propias. La información emergente de una pestaña es la ruta completa del archivo
y, debajo, su estado de Git («Git: modificado», «Git: sin seguimiento»), y las pestañas de imagen, de PDF
y hexadecimales se tiñen según ese estado igual que las pestañas del editor.

Un archivo que solo estás *mirando de pasada*, por ejemplo mientras recorres un selector con las flechas
o sigues una definición, va a parar a una única **pestaña de vista previa** reutilizable, en cursiva,
así que curiosear cuesta una pestaña en lugar de una por vistazo. Editarlo, o abrirlo
explícitamente, lo hace permanente. Consulta
[pestañas de vista previa](/docs/code-navigation#preview-tabs).

¿Cerraste una pestaña por error? **Búfer: Reabrir pestaña cerrada** (`buffer.reopenClosed`)
recupera el archivo cuya pestaña cerraste en último lugar, con el cursor donde estaba.
Ejecútalo otra vez para la anterior, hasta las últimas 20 pestañas cerradas en la ventana
durante esta sesión. Un archivo eliminado desde entonces se omite, y un archivo que vuelve a estar abierto
simplemente recibe el foco. Cuenta las pestañas que cierras tú (el comando
de cerrar, *Cerrar otras pestañas* y los demás cierres del menú de pestañas, o la **×** de una pestaña), no las
que se van cuando se cierra una ventana o cambias de proyecto, y solo recupera
archivos, no pestañas de diferencias ni de vista previa; una pestaña de imagen, de PDF o hexadecimal vuelve en el
visor en el que estaba. Es `Ctrl+Shift+T` (`⇧⌘T` en macOS) en
los mapas de teclado VS Code, Sublime Text y CUA, y está en el menú **Archivo**
bajo Abrir proyecto. El `Ctrl+Shift+T` de IntelliJ IDEA sigue siendo Ir a la prueba, así que ahí,
como en el mapa de teclado Emacs, es un comando de la paleta.

## Guardar y revertir

| Acción | Comando | Tecla de Emacs | Otros mapas de teclado |
| --- | --- | --- | --- |
| Guardar todos los archivos modificados de la ventana | `file.saveAll` | `C-x s` | VS Code: Ctrl+K S |
| Descartar los cambios sin guardar y volver a leer el archivo | `file.revert` | (paleta) | — |

La columna **Tecla de Emacs** es el mapa de teclado Emacs predeterminado; **Otros mapas de teclado** da
los acordes que asignan los mapas de teclado CUA, Sublime Text, VS Code e IntelliJ IDEA (— donde
ninguno lo hace). En macOS, la mayoría usan ⌘ en lugar de Ctrl; la
[referencia de atajos](/keybindings) enumera todos los mapas de teclado.

**Archivo: Guardar todo** guarda todos los archivos modificados abiertos en la ventana, en todos sus
grupos de editores, exactamente como lo haría *Archivo: Guardar* con cada uno, así que se aplican un archivo que necesita
derechos de administrador, las correcciones de Markdown al guardar y la comprobación de un archivo cambiado
en el disco. Los búferes sin título se omiten. Cuando termina, una línea en la
barra de estado da el recuento: cuántos se guardaron, cuántos no se pudieron guardar y cuántos
búferes sin título se omitieron. En el mapa de teclado de VS Code es `Ctrl+K S` (`⌥⌘S`
en macOS), y está en el menú **Archivo** bajo Guardar como.

**Archivo: Revertir archivo** vuelve a leer el archivo desde el disco. Solo pregunta antes cuando
eso descartaría cambios sin guardar, y el [Historial local](/docs/local-history)
guarda una copia de ellos. El cursor, la posición de desplazamiento y los pliegues se quedan donde estaban,
y el archivo se lee en la [codificación elegida para él](#file-encodings), si la hay. Un
búfer sin título o un archivo que ya no existe en el disco no tiene a qué revertir,
y la barra de estado lo dice. Está en el menú **Archivo** bajo Guardar como
administrador.

## Codificaciones de archivo

Editora lee un archivo como UTF-8 salvo que una marca de orden de bytes o una regla `charset` de un
[`.editorconfig`](/docs/editorconfig) digan otra cosa. Un archivo que no es válido en
esa codificación se abre igualmente sin perder un byte: se muestra a través de un
sustituto de un solo byte (Windows-1252 o ISO-8859-1), y la barra de estado dibuja su
codificación en el **color de advertencia**, con una información emergente que dice que la codificación real es
desconocida. Hasta que lo vuelvas a abrir en su codificación real, el archivo rechaza un guardado que
lo recodificaría. Si escribes un carácter que el sustituto no puede almacenar, la
barra de estado nombra el carácter y su línea, y el archivo se puede volver a guardar
una vez que se quita.

Haz clic en la codificación de la barra de estado (*Búfer: Cambiar codificación…*,
`buffer.chooseEncoding`) para corregirla, o usa desde la paleta los dos comandos que
ofrece:

| Acción | Comando |
| --- | --- |
| Volver a leer el archivo en otra codificación | `buffer.reopenWithEncoding` |
| Elegir la codificación en la que se escribe el archivo | `buffer.saveWithEncoding` |

La lista pone primero unas 45 codificaciones comunes, agrupadas por escritura (Unicode,
occidental, centroeuropea, cirílica, griega, turca, hebrea, árabe, báltica,
vietnamita, tailandesa, japonesa, china, coreana y DOS), con Shift_JIS, EUC-JP,
ISO-2022-JP, GB18030, GBK, Big5, EUC-KR, windows-1251 y KOI8-R entre ellas,
seguidas de todas las demás codificaciones disponibles. La lista es la misma en todos los
sistemas operativos.

- **Reabrir con codificación…** vuelve a leer el archivo desde el disco en la codificación que
  elijas. Si los bytes no son válidos en ella, no cambia nada, y la barra de estado
  nombra la primera línea y columna que no se pudieron leer. Con cambios sin guardar,
  pregunta antes, y el Historial local guarda una copia de ellos.
- **Guardar con codificación…** fija la codificación en la que se escribe el archivo a partir de su siguiente
  guardado, diga lo que diga el `.editorconfig`. La pestaña se muestra como modificada hasta que
  guardas; elegir la codificación que el archivo ya tiene en el disco lo deja limpio de nuevo.
  Si el texto contiene un carácter que la codificación no puede almacenar, el comando se niega
  y nombra el carácter y su línea, y un guardado posterior que encuentre un carácter así
  también se niega, en lugar de escribir UTF-8 sin avisar. Para un archivo cuya
  codificación Editora no pudo detectar, vuelve a abrirlo primero en la codificación correcta.

La codificación que eliges **se recuerda para ese archivo**: se usa la próxima vez
que lo abres, tras un reinicio y cuando se restaura una sesión, sigue al archivo
cuando lo renombras, y también funciona con los [archivos remotos](/docs/remote). Si el
archivo deja de ser válido más tarde en esa codificación, Editora olvida la elección y
lo dice en la barra de estado. Una copia de recuperación tras un fallo conserva una elección que aún no se había
guardado.

La ventana de herramientas **Información del archivo** (`tool.fileInformation`) muestra la
codificación del archivo.

Ninguno de los tres tiene una tecla predeterminada ni un sitio en el menú **Archivo**; llega a ellos
desde la barra de estado o la paleta, y asígnales teclas en Ajustes → Atajos de teclado si
los usas a menudo.

## Detección de cambios externos

Cuando un archivo cambia en el disco sin que lo sepas, Editora lo detecta al recibir el foco la ventana y al cambiar
de pestaña, y te pregunta si recargarlo o conservar tu versión. Cuando el búfer tiene ediciones sin
guardar, la pregunta lo dice y **Conservar la mía** es la opción predeterminada, así que pulsar Enter
conserva tu versión; sin ediciones sin guardar, **Recargar** es la predeterminada. El árbol del Proyecto también
vuelve a examinar al recibir el foco para que aparezcan los archivos añadidos o quitados fuera del editor, conservando
tus carpetas expandidas y tu selección, y una carpeta se enumera de nuevo cada vez que la
abres.

Un archivo **eliminado** fuera de Editora conserva su pestaña y su texto: la pestaña se marca
como sin guardar, la barra de estado dice que el archivo ya no existe en el disco, y el guardado automático
no lo vuelve a escribir. Guárdalo tú para volver a crear el archivo.

La carpeta de un [proyecto remoto](/docs/remote) se vigila en su host cuando ese host
[puede ejecutar comandos](/docs/remote#allowing-a-host-to-run-commands), así que un
`git pull` o una compilación ahí actualizan el árbol del Proyecto, Git, los servidores de lenguaje y
un archivo abierto que haya cambiado, como en una carpeta local. Un host con `inotifywait`
informa de los cambios al instante; los demás se comprueban cada pocos segundos.

Un proyecto cuyas herramientas se ejecutan en un contenedor se vigila aquí, porque una carpeta montada
con bind es de esta propia máquina. Un proyecto dentro de una distribución WSL se vigila
desde dentro de la distribución mientras sus herramientas [se ejecutan ahí](/docs/remote#outside-changes-in-wsl),
porque Windows no puede vigilar el recurso compartido `\\wsl.localhost`.

## Más sobre el espacio de trabajo

- [Disposición, ventanas y modos de enfoque](/docs/workspace-layout): grupos de editores y dos vistas de un archivo, la disposición de las ventanas de herramientas, la página de bienvenida, los modos de enfoque Zen e interfaz simple, y el marco de la ventana y la barra de herramientas.
- [Historial local](/docs/local-history): cada guardado conservado en tu máquina, con etiquetas, diferencias frente al texto actual, restaurar una versión o un archivo eliminado, y sus límites.
- [Carpetas de confianza](/docs/trusted-folders): lo que Editora pregunta antes de ejecutar el propio código de una carpeta: compilaciones, servidores de lenguaje que cargan la compilación de un proyecto y esquemas que descarga.

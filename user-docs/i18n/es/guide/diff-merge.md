---
title: Diferencias y fusión
description: "Revisiones de archivos, carpetas, parches y Git; resultados editables; acciones por bloque; y resolución de fusiones a tres bandas."
source: 734d5d8b4c11
---

Editora tiene un visor de diferencias y un resolvedor de conflictos de fusión integrados. Las
comparaciones que dependen de Git necesitan [Git](/docs/git) activado; comparar dos archivos cualesquiera
no lo necesita.

## Visor de diferencias

Compara archivos en una pestaña propia, **lado a lado** o **unificado**, con fondos por
línea, énfasis de palabras dentro de la línea, cintas de cambio entre bloques relacionados
y una vista general de todo el documento en el borde derecho.

![Una comparación lado a lado de Themes.java, HEAD a la izquierda y el árbol de trabajo a la derecha, con una línea cambiada resaltada, énfasis por palabras dentro de ella y las líneas sin cambios plegadas](/screenshots/features/diff-merge.png "El visor de diferencias, lado a lado, con las líneas sin cambios plegadas.")

| Comparar | Comando | Tecla de Emacs |
| --- | --- | --- |
| Con HEAD | `diff.vsHead` | `C-x v =` |
| Con un commit | `diff.vsCommit` | (paleta) |
| Con una rama | `diff.vsBranch` | (paleta) |
| Con una etiqueta | `diff.vsTag` | (paleta) |
| Con otro archivo | `diff.compareWith` | (paleta) |
| El portapapeles o un texto vacío con el archivo activo | `diff.compareClipboard` / `diff.compareBlank` | (paleta) |
| Dos carpetas de forma recursiva | `diff.compareDirectories` | (paleta) |
| Todos los cambios preparados | `diff.reviewStaged` | (paleta / ventana Confirmar) |
| Todos los cambios sin preparar y sin seguimiento | `diff.reviewUnstaged` | (paleta / ventana Confirmar) |
| Abrir un `.patch`/`.diff` en el visor | `diff.openPatchFile` | (paleta) |

Los demás mapas de teclado no asignan ninguno de estos por defecto; la
[referencia de atajos](/keybindings) enumera todos los mapas de teclado.

Cuando un archivo está abierto, su texto en vivo (quizá sin guardar) se usa como el lado
de trabajo. Un archivo `.patch`/`.diff` unificado se abre como una única revisión navegable de varios archivos
con el estado y las estadísticas de cada archivo, y cada bloque lleva los números de línea que indica
su cabecera, así que un bloque en la línea 500 se numera desde 500 y el hueco entre
dos bloques se ve. Las revisiones de Git ofrecen la misma navegación por cada
archivo preparado o del árbol de trabajo. Las comparaciones abiertas **se actualizan en vivo** cuando los
archivos subyacentes cambian en disco o tras una operación de Git como un commit, preparar
o checkout, y conservan el cambio seleccionado, las posiciones de desplazamiento, el lado
con el foco y el divisor de la lista de archivos.

Los controles de comparación pueden ignorar los espacios en blanco o las mayúsculas, usar la alineación inteligente de líneas,
contraer el contexto sin cambios, ajustar las líneas largas, cambiar la disposición, intercambiar los lados y
exportar un parche. Las entradas binarias o muy grandes se degradan a metadatos seguros o a comparaciones
de líneas acotadas en lugar de decodificarse o mostrarse como texto normal, y
esas comparaciones degradadas son de solo lectura. En un bloque de líneas reescritas, las
líneas eliminadas aparecen primero y sus sustituciones después, con o
sin alineación inteligente.

Los controles también son comandos, y actúan sobre la comparación en la que está el teclado:

| Acción | Comando |
| --- | --- |
| Comparar los espacios exactamente, recortados o nada | `diff.cycleWhitespace` |
| Plegar o mostrar las líneas sin cambios | `diff.toggleCollapseContext` |
| Ajustar las líneas largas | `diff.toggleWrapLines` |
| Marcar las palabras cambiadas dentro de las líneas cambiadas | `diff.toggleWordHighlight` |
| Archivo siguiente / anterior de una revisión de parche o de carpeta | `diff.nextFile` / `diff.previousFile` |
| Abrir el archivo en la línea cambiada del cursor | `diff.openLineInEditor` |
| Exportar la comparación como parche | `diff.exportPatch` |

**Exportar parche…** guarda la comparación actual como un archivo `.patch` unificado. El
parche conserva los finales de línea de cada lado, así que uno hecho a partir de un archivo con finales
de Windows (CRLF) se aplica a ese archivo, y conserva la ausencia de salto de línea final en
cualquiera de los lados cambiados. Un archivo en una codificación de un solo byte como Latin-1 o
Windows-1252 recibe su parche en esa codificación; si no, el parche es UTF-8. El
parche se calcula en segundo plano, y dos textos que casi no tienen nada en
común se escriben como un solo bloque. Exportar no está disponible cuando un lado es binario o
demasiado grande para cargarse.

Un `.patch`/`.diff` abierto para revisión se puede aplicar desde el visor:
**Diff: aplicar el parche revisado al árbol de trabajo** (`diff.applyPatchToWorkingTree`)
o **Diff: aplicar el parche revisado al índice** (`diff.applyPatchToIndex`).

Para crear un parche a partir de cambios preparados, cambios sin preparar o un commit, o para aplicar
uno al árbol de trabajo o al índice, consulta [Parches de Git](/docs/git#patches).

### Inteligencia de código en una comparación

Cuando un lado de una comparación es tu archivo (un cambio del árbol de trabajo, o un archivo
comparado con HEAD, una rama o una revisión), estos comandos funcionan desde ese
lado, en la vista lado a lado:

- **Mostrar documentación (hover)** responde sobre la comparación, en el cursor.
- **Ir a la definición** y **Buscar referencias** abren el archivo en la línea y la columna
  del cursor y se ejecutan desde ahí.
- **Mapa del proyecto: Mostrar el archivo activo** (`projectMap.revealActiveFile`) muestra ese archivo en el
  Mapa del proyecto.

Usan tus atajos habituales y funcionan dondequiera que esté el cursor en una línea de
tu archivo: en su lado, en las líneas sin cambios del otro lado (son las mismas
líneas) y, en la vista unificada, en las líneas sin cambios y en las añadidas.

En una línea que tu archivo no tiene, como una línea cambiada de la revisión o una
línea eliminada en la vista unificada, **Mostrar documentación (hover)** e **Ir a la definición** preguntan
por la propia revisión. Editora entrega el texto de la revisión al servidor de lenguaje de tu archivo
como un documento temporal, junto al archivo pero nunca escrito en
disco, hace esa única pregunta y lo vuelve a cerrar. Una definición dentro de la
revisión mueve allí el cursor de la comparación; una definición en otro lugar se abre como siempre.
El servidor de lenguaje del archivo tiene que estar en ejecución (abre el archivo una vez si no
lo está), y una revisión demasiado grande para él no se envía. La mayoría de los servidores responden para
un documento así. El servidor de Java solo responde en una carpeta de confianza, donde
carga tu compilación; en otros lugares ve cada archivo por separado. gopls lo lee como parte del paquete del archivo, así que durante un momento
informa de que las declaraciones de la revisión están declaradas dos veces. rust-analyzer no da
ninguna respuesta, porque el documento no forma parte del crate. **Buscar referencias** y **Mostrar en el mapa** dicen que la línea
no está en tu archivo. En una comparación de dos revisiones no hay archivo, y los
comandos funcionan como en cualquier otro lugar.

## Comparaciones de carpetas

Haz clic derecho en una carpeta del árbol Proyecto para compararla de forma recursiva con HEAD, una
rama, una etiqueta o una revisión elegida. `git.compareBranch` revisa cada archivo que
difiere entre una rama y la actual, y el Historial de Git revisa un commit
o la diferencia entre dos commits seleccionados (consulta
[Historial de Git](/docs/git#git-log)). También puedes comparar dos directorios cualesquiera con
`editora --diff-ui DIR DIR`. El análisis se ejecuta en segundo plano, respeta las reglas de
exclusión de Git en ambos lados, excluye `.git` y enumera solo los archivos cambiados, solo a la izquierda
o solo a la derecha en una revisión diferida.

`editora --diff-ui LEFT RIGHT` inicia un espacio de trabajo de comparación aislado sin
restaurar una sesión normal de Editora. Usa el botón con la marca de Editora de su barra de herramientas
(o **Diff: Salir de la ventana de solo diff**, `diff.exitDiffMode`) para restaurar la
interfaz completa sin cerrar ni recargar la comparación. Cuando Editora ya está
en ejecución, la comparación se abre en su propia ventana de ese editor
(consulta [Un editor, no dos](/docs/cli#one-editor-not-two)).

## Aplicar cambios

En el lado editable, las flechas del margen te permiten **aplicar los cambios bloque a bloque**: un
chevrón simple en cada fila cambiada, y un chevrón doble al principio de todo un
bloque. **Aplicar todos los cambios al archivo local** en la barra de herramientas sustituye el archivo editable por el otro lado
por completo (tras una confirmación). Las comparaciones de Git también ofrecen las acciones Preparar, Retirar
y Revertir para el bloque o la línea seleccionados, además de Copiar bloque y Abrir línea cambiada
en el editor.

Las aplicaciones pasan por un búfer que se puede deshacer, así que **Deshacer** y **Guardar** de la barra de herramientas
actúan sobre ellas y no se escribe nada en disco hasta que guardas. Qué lado es
editable depende de la comparación (el archivo de trabajo para la comparación con HEAD y con un commit,
tu archivo local para Comparar con…). Los finales de línea y el estado del salto de línea final se
conservan, y el contenido local obsoleto se rechaza en lugar de sobrescribirse.

En una comparación local, **Editar resultado** abre debajo de la comparación un borrador de resultado con resaltado de sintaxis.
Editar el borrador vuelve a comparar tras una breve pausa; aplicarlo
cambia el editor real en una sola operación protegida que se puede deshacer. Nunca se guarda
de forma implícita. Los borradores de resultado participan en la protección al cerrar pestañas y ventanas, así que un
resultado editado no puede desaparecer sin la misma elección Guardar / Descartar / Cancelar
que un búfer normal. Los bloques obsoletos de Git o del índice se rechazan en lugar de aplicarse
a un árbol de trabajo más reciente.

Las mismas acciones funcionan desde el teclado:

| Acción | Comando |
| --- | --- |
| Aplicar al archivo local el cambio del cursor, o solo su línea | `diff.applyChange` / `diff.applyLine` |
| Copiar el salto de línea final del otro lado, o su ausencia | `diff.applyFinalNewline` |
| Retirar el último cambio aplicado | `diff.undoApplied` |
| Guardar el archivo al que se aplicaron los cambios | `diff.saveResult` |
| Preparar, retirar o revertir solo la línea del cursor | `diff.stageLine` / `diff.unstageLine` / `diff.revertLine` |
| Aplicar o restablecer el resultado editado | `diff.applyResult` / `diff.resetResult` |

## Conflictos de fusión

Cuando Git tiene etapas del índice sin fusionar, `merge.resolve` abre un resolvedor
a tres bandas con el ancestro común, la versión nuestra y la suya. Las ediciones independientes e idénticas
se combinan automáticamente; las regiones divergentes ofrecen las opciones Base, Nuestro y Suyo
sobre un Resultado editable. Aplicar se puede deshacer y está protegido frente a un
búfer que cambió mientras el resolvedor estaba abierto. Una vez que editas el Resultado a
mano, elegir otra resolución no puede borrar esas ediciones sin avisar.

El resolvedor agrupa los cambios como lo hace Git: las ediciones en líneas vecinas son
un solo conflicto, así que se muestra cada región que Git informó como conflicto y ninguna se
combina sin que la veas. Cada conflicto admite **Aceptar el nuestro**, **Aceptar el suyo**,
**Aceptar ambos** o **Aceptar la base**, y la cabecera cuenta cuántos están
resueltos. Un conflicto que dejas sin resolver se escribe de vuelta exactamente como estaba.

Si el archivo difiere de la fusión de Git de las tres versiones, por ejemplo
porque ya resolviste algunos conflictos a mano, el resolvedor trabaja a partir de
los marcadores de conflicto que el archivo aún tiene, y lo que resolviste sigue resuelto.
Cuando no puede saber qué quieres, casi siempre porque el archivo no tiene marcadores
y ya parece resuelto, pregunta: **Empezar desde las versiones de Git** muestra
de nuevo cada conflicto, y aplicar ese resultado sustituye lo que contiene el archivo;
**Usar los marcadores del archivo** se ofrece cuando el archivo aún tiene marcadores; Cancelar
deja el archivo como está.

Cuando el archivo es uno de los archivos en conflicto del repositorio y el resultado no tiene
ningún conflicto pendiente, aplicarlo también guarda el archivo y lo prepara, lo que lo quita
del grupo Conflictos de la ventana Confirmar. Una resolución parcial solo se escribe
en el búfer. La ventana Confirmar es donde se enumeran los archivos en conflicto, con
las acciones para quedarse con un lado y Marcar como resuelto, y los controles Continuar / Omitir / Abortar
de la operación; consulta
[Operaciones en curso y conflictos](/docs/git#operations-in-progress-and-conflicts).

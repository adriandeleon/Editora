---
title: Puntos de interrupción
description: "Puntos de interrupción de línea, condicionales, logpoints, temporales, activados, en lambda, en línea, de método, de campo y de excepción, y cómo gestionarlos, agruparlos y compartirlos."
source: c3e0b7b9a38c
---

Forma parte de [Depuración](/docs/debugging), que explica cómo iniciar una sesión, describe la ventana Depurar y lista todos los comandos del depurador.

Los puntos de interrupción viven en una franja del margen situada más a la izquierda y se guardan por proyecto. Haz clic
en la franja para poner o quitar uno; cada tipo de los que siguen tiene su propio comando y su propio glifo.

## Editar punto de interrupción

**Editar punto de interrupción** (`debug.editBreakpoint`, `C-c C-d e` en el mapa de teclado de Emacs,
también en el menú contextual de un punto de interrupción) es un formulario con una **condición**, un **número de pasadas**, un **mensaje
de registro** (que lo convierte en un [logpoint](#logpoints) que registra y nunca suspende), un
interruptor **Activado**, **Eliminar al alcanzarse**, que lo convierte en un
[punto de interrupción temporal](#temporary-breakpoints), **Registrar y continuar**,
que lo convierte en un [punto de interrupción de registro](#recording-breakpoints), **Esperar a**,
que lo convierte en un [punto de interrupción activado](#triggered-breakpoints),
**Grupo**, que lo pone en un [grupo](#breakpoint-groups), y tres
[filtros](#breakpoint-filters) que lo limitan a ciertos hilos, llamadores o un
objeto. Su título nombra el archivo y la línea, como *Editar
punto de interrupción — Main.java:27*, y el código de la línea se muestra encima de los campos, ya que
el formulario puede tapar esa línea. El número de pasadas hace que solo se detenga en esa pasada: `5`
se detiene en la quinta. Python también acepta formas como `>= 3` o `% 2`; los demás
depuradores solo aceptan un número, y la indicación del campo dice cuál. Un punto de interrupción
con una condición o un número de pasadas se dibuja como condicional. Los puntos de interrupción de archivos
cerrados también se respetan.

![El formulario Editar punto de interrupción de la línea 50 de Shelf.java sobre el editor: el código de la línea encima de los campos, un campo Condición con item.price() > 1.0 escrito, un Mensaje de registro vacío, un campo Número de pasadas cuya indicación dice Cada pasada, o un número: 5 para en la quinta, Activado marcado, Eliminar al alcanzarse, y los botones Cancelar y Aceptar](/screenshots/docs/edit-breakpoint.png "Editar punto de interrupción: una condición, un número de pasadas o un mensaje de registro que lo convierte en un logpoint.")

## Puntos de interrupción movidos y sin verificar

El depurador puede poner un punto de interrupción en otra línea distinta de la que elegiste: en
Python, un punto de interrupción en una línea en blanco o de comentario pasa a una línea cercana con código.
El punto de interrupción se mueve entonces a esa línea, y la barra de estado lo dice. Si esa línea
ya tiene un punto de interrupción, el movido se quita y se conserva el que ya estaba,
con su condición.

Mientras se ejecuta una sesión, un punto de interrupción que el depurador **no ha verificado** (su código
aún no se ha cargado, o la línea no tiene código) se dibuja como un anillo hueco, con la
explicación del depurador al pasar el puntero. Todo punto de interrupción es hueco desde el inicio de
la sesión hasta que el depurador responde, y las marcas vuelven a la normalidad cuando
termina la sesión.

## Gestionar los puntos de interrupción

El glifo de un punto de interrupción muestra su tipo tanto por la forma como por el color: un punto para un
punto de interrupción simple, un rombo para un logpoint, dos barras «=» para un punto de interrupción con
una condición o un número de pasadas, un «1» para un
[punto de interrupción temporal](#temporary-breakpoints), una λ para un
[punto de interrupción en lambda](#lambda-breakpoints), morado con un anillo para un
[punto de interrupción de registro](#recording-breakpoints), un reloj de arena para un
[punto de interrupción activado](#triggered-breakpoints), y gris para uno desactivado. Los
[puntos de interrupción de método y puntos de vigilancia de campo](#method-breakpoints-and-field-watchpoints)
de Java tienen sus propias marcas en la línea de su miembro.
Al pasar el puntero se nombran la condición, el mensaje de registro, el número de pasadas y el grupo, y se dice si está
desactivado, si se elimina al alcanzarse, si se registra en el historial de depuración o si espera a otro
punto de interrupción. Un número de
pasadas también se detiene en esa pasada en Java: `3` se detiene la tercera vez que se ejecuta la línea.

Haz clic derecho en un glifo para **Editar punto de interrupción…**, **Activar punto de interrupción** o
**Desactivar punto de interrupción**, **Quitar punto de interrupción**, **Añadir punto de interrupción activado…**,
**Mover punto de interrupción a un grupo…** y **Puntos de interrupción…**; en una línea que inicia una
lambda o, en JavaScript y TypeScript, una función, el menú también tiene
**Detenerse en la línea** y **Detenerse en la lambda n** (consulta
[Puntos de interrupción en lambda](#lambda-breakpoints)). El menú contextual del editor tiene un
submenú **Puntos de interrupción** con todas las acciones de puntos de interrupción para la línea: Alternar
punto de interrupción, Alternar punto de interrupción temporal, Alternar punto de interrupción de registro, Alternar
punto de interrupción en lambda en una línea que inicia una lambda, Añadir logpoint, Añadir punto de interrupción
activado, Editar punto de interrupción, Mover punto de interrupción a un grupo, Activar / desactivar
punto de interrupción, y después Puntos de interrupción… y Silenciar puntos de interrupción. Mientras el programa está
en pausa, el menú del editor también tiene Ejecutar hasta el cursor,
[Forzar ejecución hasta el cursor](/docs/debugging-values#force-run-to-cursor), Mostrar valor en el cursor,
[Evaluar expresión](/docs/debugging-values#the-evaluate-window) y Añadir a inspecciones.

Haz clic en la franja del margen para alternar un punto de interrupción; Shift+clic para añadir un
[logpoint](#logpoints). No se puede poner un punto de interrupción en una línea en blanco ni en una línea que solo contiene un
comentario; la barra de estado lo dice. Quitar uno siempre es posible. Una línea con
solo un `}` de cierre admite un punto de interrupción.

Quitar un punto de interrupción que has configurado no pregunta nada: uno con una condición, un mensaje
de registro, un número de pasadas, un grupo o un filtro, un punto de interrupción de método o punto de
vigilancia de campo con una condición, o un
[punto de interrupción de excepción por tipo](#exception-breakpoints-by-type). La barra de estado
dice que se quitó, y
[**Editar: Deshacer la última eliminación**](/docs/undo-history#undo-last-removal)
(`edit.undoRemoval`, en el menú Editar; sin tecla hasta que le asignes una) vuelve a poner el
último tal como estaba, con su condición, su grupo y sus filtros. Hace lo
mismo con una [inspección](/docs/debugging-values#watches) y un [valor fijado](/docs/debugging-values#pinned-values). Cuando el punto de interrupción
no puede volver a donde estaba (el archivo se cerró, la línea dice otra cosa,
o hay un punto de interrupción nuevo en ella), lo dice y no cambia nada. Un punto de interrupción
simple no se registra: un clic lo vuelve a poner.

**Depurar: Puntos de interrupción…** (`C-c C-d l`; Ctrl+Shift+F8 en el mapa de teclado de IntelliJ,
⇧⌘F8 en macOS) lista todos los puntos de interrupción. Cada fila tiene el glifo del margen para su tipo, su archivo,
su línea y su código, y debajo lo que hace (su condición o su mensaje de registro) y
su carpeta, relativa al proyecto (ninguna para un archivo en la raíz del proyecto), o con
tu carpeta personal abreviada como `~`. Sin puntos de interrupción, la lista dice cómo poner
uno. Un punto de interrupción que espera a otro dice a cuál, como *Espera hasta que se alcance
shelf.js:12*, y uno que está en un [grupo](#breakpoint-groups) lo nombra, como
*Grupo: checkout*. Escribe para filtrarla, por archivo, código o nombre de grupo; Intro salta
al punto de interrupción seleccionado, Alt+E lo activa o lo desactiva, Alt+D lo quita,
Alt+G activa o desactiva todo su grupo, y Alt+M los silencia todos. Estas teclas son
propias de la lista en todos los mapas de teclado: en Emacs, Alt+G aquí no inicia las teclas de salto
`M-g`. Los
[puntos de interrupción de método y puntos de vigilancia de campo](#method-breakpoints-and-field-watchpoints)
de Java aparecen después de los puntos de interrupción de línea.

**Depurar: Silenciar puntos de interrupción** (`C-c C-d m`) desactiva todos los puntos de interrupción sin
quitarlos, hasta que lo vuelvas a ejecutar. También impide que los puntos de interrupción de excepción
detengan el programa; tus elecciones de capturadas y no capturadas vuelven cuando lo
desactivas. Mientras los puntos de interrupción están silenciados, todos los glifos aparecen atenuados, la información al pasar sobre un glifo dice
que ninguno detiene el programa, Silenciar puntos de interrupción aparece marcado en
Ejecutar ▸ Puntos de interrupción, y la línea de estado de la ventana Depurar dice «puntos de interrupción silenciados».
Editora guarda la elección para cada proyecto, así que un proyecto silenciado sigue silenciado
cuando lo vuelves a abrir. **Depurar: Activar / desactivar punto de interrupción** (`C-c C-d t`)
activa o desactiva el punto de interrupción de la línea del cursor. Estos comandos están en
**Ejecutar ▸ Puntos de interrupción**.

## Logpoints

Un logpoint registra un mensaje cada vez que se ejecuta su línea, y el programa sigue
sin detenerse, como un `print` que no tienes que añadir al código y luego quitar
otra vez. IntelliJ IDEA los llama puntos de interrupción sin suspensión con un mensaje de registro,
y VS Code los llama logpoints.

Para añadir uno en un solo paso, haz **Shift+clic** en el margen de puntos de interrupción de la línea,
como en IntelliJ, o ejecuta **Depurar: Añadir logpoint…** (`debug.addLogpoint`;
`C-c C-d g` en el mapa de teclado de Emacs) en la línea del cursor. También está en el submenú
**Puntos de interrupción** del menú contextual del editor y en **Ejecutar ▸ Puntos de interrupción**. Un formulario pequeño,
*Añadir logpoint* con el archivo y la línea en su título, solo pide el
**Mensaje de registro**. Pon una expresión entre llaves para incluir su valor:
`{item.name}: total = {total}`. Mientras el programa está en pausa, el campo completa
la `{expression}` del cursor, como hace el formulario completo
[Editar punto de interrupción](#edit-breakpoint).

![El formulario Añadir logpoint — shelf.js:13 sobre el editor: el código de la línea total += subtotal; encima de un campo Mensaje de registro con {item.name}: total = {total}, una indicación de que se registra cada vez que se ejecuta la línea y el programa no se suspende, y los botones Cancelar y Aceptar](/screenshots/docs/debug-add-logpoint.png "Añadir logpoint solo pide el mensaje; las llaves incluyen un valor.")

Aceptar convierte la línea en un logpoint, dibujado como un rombo azul, y la barra de estado dice
que registra y nunca suspende. Aceptar aparece atenuado mientras el mensaje está vacío, así que el
formulario nunca deja un punto de interrupción que detenga el programa; Cancelar no añade nada.
En una línea que ya tiene un punto de interrupción, el formulario se abre con su mensaje
actual, y Aceptar solo cambia el mensaje: su condición y su número de pasadas se mantienen.
Una línea sin código se rechaza, como para un punto de interrupción. Un clic normal en el
margen sigue alternando un punto de interrupción corriente.

Cada vez que se ejecuta la línea, el mensaje, con los valores rellenados, aparece en
la consola de la ventana Depurar. Una condición o un número de pasadas, ajustados en
**Editar punto de interrupción**, deciden qué ejecuciones de la línea registran.

Un mensaje también puede decir dónde se ejecutó, con los tokens de tracepoint de Visual Studio:
`$FUNCTION` para la función o el método, `$CALLER` para quien lo llamó,
`$CALLSTACK` para toda la pila de llamadas (un marco por línea, debajo del mensaje),
y `$TID` y `$TNAME` para el id y el nombre del hilo, como en
`total = {total} in $FUNCTION, called from $CALLER`. Ningún depurador conoce estos
tokens, así que un logpoint que usa uno pausa brevemente el programa en cada pasada
mientras Editora escribe el mensaje, y después lo deja seguir.

![Una sesión de JavaScript en pausa en la línea 20 de shelf.js, el rombo azul del logpoint en la línea 13, y la consola de la ventana Depurar con cuatro líneas registradas: 'Pencil': total = 0, 'Notebook': total = 4.800000000000001, 'Stapler': total = 13.05 y 'Marker': total = 21.950000000000003](/screenshots/docs/debug-logpoint-console.png "Cada pasada por el bucle registra una línea en la consola; el programa nunca se detuvo ahí.")

El depurador de JVM propio de Editora, que depura [Groovy](/docs/groovy#debugging),
[Kotlin](/docs/kotlin#debugging), [Clojure](/docs/clojure#debugging) y
[scripts de Scala](/docs/scala#debugging), aún no admite logpoints: un
logpoint ahí no se establece, y la información al pasar el puntero dice por qué. netcoredbg, el depurador de C#, no los registra él mismo, así que
lo hace Editora: en cada pasada el programa se pausa brevemente, cada `{expression}` se
evalúa donde se detuvo, el mensaje se escribe en la consola de depuración y
el programa sigue. El editor no salta a la línea, y la parada no se
guarda en el [historial de depuración](/docs/debugging-threads#debug-history).

## Puntos de interrupción temporales

Un punto de interrupción temporal se quita en cuanto el programa se detiene en él, así que solo detiene
el programa una vez. **Depurar: Alternar punto de interrupción temporal**
(`C-c C-d 1`; Ctrl+Alt+Shift+F8 en el mapa de teclado de IntelliJ, ⌥⇧⌘F8 en macOS) actúa
sobre la línea del cursor:

- en una línea sin punto de interrupción, añade uno temporal;
- en una línea con un punto de interrupción corriente, convierte ese punto de interrupción en temporal,
  conservando su condición y su número de pasadas;
- en una línea con un punto de interrupción temporal, lo quita.

El comando también está en **Ejecutar ▸ Puntos de interrupción** y en el submenú
**Puntos de interrupción** del menú contextual del editor. En **Editar punto de interrupción**, **Eliminar al alcanzarse** convierte cualquier punto de interrupción en
temporal, o al revés.

El punto de un punto de interrupción temporal lleva un «1» (uno con una condición o un número de pasadas
muestra en su lugar las barras «=»), y la información al pasar el puntero y su fila en **Depurar: Puntos de interrupción…**
dicen *Se elimina al alcanzarse*. Cuando el programa se detiene en él, Editora lo quita, también
de la sesión en ejecución, y la barra de estado dice *Punto de interrupción temporal de la línea
N alcanzado y eliminado.* Un punto de interrupción temporal con una condición o un número de pasadas se
quita solo cuando de verdad detiene el programa. Un logpoint nunca detiene el
programa, así que nunca se quita.

## Puntos de interrupción de registro

Un punto de interrupción de registro guarda una parada en lugar de quedarse detenido. Cada vez que se
alcanza, el [historial de depuración](/docs/debugging-threads#debug-history) guarda esa parada, con su pila de llamadas,
los valores locales del marco detenido, tus inspecciones y los valores en línea de la línea,
y el programa sigue enseguida. El editor no salta a la línea, y la
consola de depuración anota cada una como *Parada n registrada:* seguido de dónde fue.
Después, Atrás, Adelante y Mostrar historial del valor leen las paradas registradas como
cualquier otra, así que puedes seguir cómo cambió un valor a lo largo de muchas pasadas de un bucle
sin recorrer cada una paso a paso. Es lo que hacen los tracepoints de Visual Studio y
los puntos de interrupción sin suspensión de IntelliJ, con los valores guardados en lugar de
registrados en un mensaje.

**Depurar: Alternar punto de interrupción de registro** (`debug.toggleRecordingBreakpoint`, en
**Ejecutar ▸ Puntos de interrupción** y en el submenú **Puntos de interrupción** del menú contextual del editor) actúa
sobre la línea del cursor:

- en una línea sin punto de interrupción, añade uno de registro;
- en una línea con un punto de interrupción corriente, hace que ese punto de interrupción registre,
  conservando su condición y su número de pasadas;
- en una línea con un punto de interrupción de registro, lo quita.

En **Editar punto de interrupción**, **Registrar y continuar** convierte cualquier punto de interrupción en
uno de registro, o al revés. Un punto de interrupción de registro se dibuja morado con un anillo,
y la información al pasar el puntero dice *Se registra en el historial de depuración; el programa sigue*. Una
condición o un número de pasadas siguen decidiendo cuándo registra. Un logpoint nunca detiene
el programa, así que no registra nada.

Una sesión registra como mucho 500 paradas. A partir de ahí, un punto de interrupción de registro detiene
el programa como uno corriente, y la barra de estado dice por qué. También
se detiene como de costumbre cuando el historial de depuración está desactivado en **Ajustes → Depuración →
Historial**, ya que no hay dónde guardar la parada.

## Puntos de interrupción activados

Un punto de interrupción activado espera hasta que se alcanza otro punto de interrupción. Hasta entonces
no detiene el programa; a partir de entonces se detiene como cualquier otro punto de interrupción,
durante el resto de esa sesión de depuración. En la siguiente sesión vuelve a esperar. Usa uno
cuando una línea se ejecuta a menudo pero solo importa después de que haya pasado otra cosa: un
punto de interrupción en un bucle que solo debe detenerse cuando ha llegado una petición
concreta, por ejemplo. Es el triggered breakpoint de VS Code, el
*Disable until hitting the following breakpoint* de IntelliJ IDEA y el *Only
enable when the following breakpoint is hit* de Visual Studio.

**Depurar: Añadir punto de interrupción activado…** (`debug.addTriggeredBreakpoint`) actúa sobre
la línea del cursor. Lista los demás puntos de interrupción de línea, con su archivo, su línea y su
código; elige al que esperar. La línea recibe un punto de interrupción si no tiene ninguno,
y uno corriente conserva su condición y su número de pasadas. El punto de interrupción al que
ya espera aparece marcado, y elegirlo de nuevo hace que el punto de interrupción se detenga como
de costumbre. La lista omite cualquier punto de interrupción que espere, directamente o a través de
otros, a este, así que dos puntos de interrupción nunca se esperan entre sí. Si no hay
otro punto de interrupción al que esperar, la barra de estado dice que pongas ese primero. El
comando está en la paleta, en **Ejecutar ▸ Puntos de interrupción**, en el submenú **Puntos de interrupción** del menú contextual del editor
y en el menú del margen de un punto de interrupción. En **Editar
punto de interrupción**, el campo **Esperar a** hace lo mismo; elige *Ningún otro
punto de interrupción* para dejar de esperar.

![shelf.js con puntos de interrupción en las líneas 12 y 13 y, en la línea 21, un punto de interrupción con un reloj de arena; sobre el editor, la lista Depurar: Añadir punto de interrupción activado… de la línea 21 con shelf.js:12 const subtotal = item.price * item.qty; marcado y shelf.js:13 total += subtotal; debajo](/screenshots/docs/debug-triggered-breakpoint.png "Un punto de interrupción activado en la línea 21 espera al de la línea 12.")

Un punto de interrupción activado lleva un reloj de arena en su punto, y la información al pasar el puntero dice
*Espera hasta que se alcance shelf.js:12*. Mientras se ejecuta una sesión y su disparador no se ha
alcanzado, se dibuja hueco y la información al pasar el puntero dice *En espera: shelf.js:12 aún no se ha
alcanzado en esta sesión*. Cuando el disparador detiene el programa, la barra de estado
y la consola de depuración lo dicen, como *Se alcanzó shelf.js:12: el punto de interrupción que
lo espera ahora se detiene*. Un [punto de interrupción de registro](#recording-breakpoints) también puede
ser un disparador: registra la parada y deja que se detengan los puntos de interrupción que esperan.

La espera la hace Editora, no el depurador, así que los puntos de interrupción activados
funcionan con todos los depuradores que ejecuta Editora, y en archivos que no están abiertos. Se
guardan con los puntos de interrupción del proyecto, y el vínculo se mantiene cuando editas el archivo
y las líneas se mueven. Si quitas el punto de interrupción al que espera, un punto de interrupción
activado se convierte en uno corriente y se detiene enseguida. Solo los puntos de interrupción de línea pueden
ser disparadores; un [punto de interrupción de método o punto de vigilancia
de campo](#method-breakpoints-and-field-watchpoints) no.

## Filtros de puntos de interrupción

A un punto de interrupción en una línea por la que pasan muchos hilos o llamadores se le puede indicar que se detenga
solo para los que te interesan, como hacen los filtros de puntos de interrupción de IntelliJ IDEA.
[Editar punto de interrupción](#edit-breakpoint) tiene tres campos para ello:

- **Solo en los hilos:** se detiene solo en los hilos cuyo nombre coincide, como
  `worker-*`.
- **Solo si lo llama:** se detiene solo cuando la función que llamó a esta
  coincide, como `OrderService.save`.
- **Solo en el objeto marcado:** se detiene solo cuando `this` (`self` en Python, Ruby
  y Rust, `$this` en PHP) es el objeto al que diste esa etiqueta con
  [Marcar objeto](/docs/debugging-values#marking-objects).

Los patrones se separan con comas, `*` y `?` son comodines, `!` delante de un
patrón lo excluye, y no se distinguen mayúsculas: `worker-*, !worker-0` es todos los
workers menos el primero. Un punto de interrupción con filtros se dibuja como condicional, y
la información al pasar el puntero y la lista de puntos de interrupción los nombran, como *Solo en los hilos:
`worker-*`*.

Los filtros los comprueba Editora, no el depurador, así que funcionan con
todos los lenguajes. En cada pasada, Editora mira el hilo, el llamador y el
objeto, y cuando uno no coincide, deja que el programa siga sin mostrar la
parada. El [número de pasadas](#edit-breakpoint) y el
[mensaje de registro](#logpoints) de un punto de interrupción filtrado solo cuentan las pasadas que superan los filtros.

Para detenerte en un objeto, márcalo en la primera parada del punto de interrupción: mientras ningún objeto
lleva la etiqueta, el filtro de instancia deja pasar todas las pasadas, y en cuanto uno
la lleva, las siguientes paradas son las de ese objeto.

## Grupos de puntos de interrupción

Los puntos de interrupción se pueden poner en grupos con nombre, como en IntelliJ IDEA, y activar o
desactivar un grupo entero de una vez: los puntos de interrupción de un error, o de una parte del
programa, pueden quedarse puestos mientras trabajas en otra cosa.

**Depurar: Mover punto de interrupción a un grupo…** (`debug.moveBreakpointToGroup`) pide
el grupo del punto de interrupción de la línea del cursor: elige uno de los grupos que hay,
escribe un nombre nuevo, o déjalo en blanco para ninguno. Está en **Ejecutar ▸ Puntos de interrupción**, en el
submenú **Puntos de interrupción** del menú contextual del editor y en el menú del margen de un punto de interrupción. En
una línea sin punto de interrupción, la barra de estado lo dice. En **Editar punto de interrupción**,
el campo **Grupo** hace lo mismo.

**Depurar: Activar o desactivar grupo de puntos de interrupción…** (`debug.toggleBreakpointGroup`)
lista los grupos, cada uno con cuántos puntos de interrupción tiene, marcado (✓) cuando todos
están activados y marcado con – cuando solo lo están algunos. Elegir un grupo activa todos sus
puntos de interrupción, o los desactiva todos cuando ya están todos activados. A una sesión en ejecución
se le avisa enseguida. Los puntos de interrupción de archivos que no están abiertos también siguen el cambio, y también
los puntos de interrupción de método y los puntos de vigilancia de campo que entraron en un grupo desde
[un archivo importado](#exporting-and-importing-breakpoints).

En **Depurar: Puntos de interrupción…**, cada fila nombra su grupo, escribir el nombre de un grupo
lista sus puntos de interrupción, y Alt+G activa o desactiva el grupo de la fila seleccionada.

![La lista Puntos de interrupción sobre shelf.js: shelf.js:12 y shelf.js:13, huecos, marcados Desactivado · Grupo: checkout, y shelf.js:21 marcado Espera hasta que se alcance shelf.js:12 · Grupo: report; la línea de teclas termina con Alt+G grupo sí/no y Alt+M silenciar todos](/screenshots/docs/debug-breakpoint-groups.png "La lista Puntos de interrupción con el grupo checkout desactivado.")

## Exportar e importar puntos de interrupción

**Depurar: Exportar puntos de interrupción…** (`debug.exportBreakpoints`) escribe tus
puntos de interrupción en un archivo que puedes guardar o compartir con un compañero, como hace
Export Breakpoints de Visual Studio. Cuando algunos puntos de interrupción están en grupos, primero
pregunta si escribirlos todos o los de un grupo. El archivo conserva de cada
punto de interrupción la condición, el mensaje de registro, el número de pasadas, las lambdas, si registra o
se elimina al alcanzarse, su grupo y el punto de interrupción al que espera, junto con
los puntos de interrupción de método y los puntos de vigilancia de campo. Los archivos de dentro del proyecto se escriben
relativos a él, así que el archivo funciona en otra copia del proyecto. El código de una
línea de un [archivo cifrado](/docs/encrypted-files) se deja fuera.

**Depurar: Importar puntos de interrupción…** (`debug.importBreakpoints`) vuelve a poner los puntos de interrupción
de un archivo así. Cada uno va a la línea en la que está ahora su código, así que las ediciones
desde la exportación no lo ponen en la línea equivocada. Una línea que ya tiene un
punto de interrupción conserva el suyo, y los puntos de interrupción de archivos que no están se
omiten. La barra de estado los cuenta, como *5 puntos de interrupción importados; 1 ya
establecido, 0 en archivos no encontrados.* Una sesión en ejecución recibe enseguida los puntos de interrupción importados,
en archivos abiertos y cerrados. Un archivo que no es un archivo de puntos de interrupción
de Editora, o uno escrito por un Editora más reciente, se rechaza, y no se importa nada.

Ambos comandos están en **Ejecutar ▸ Puntos de interrupción** y en la paleta.

## Puntos de interrupción en lambda

En Java, un punto de interrupción de línea se detiene una vez, cuando se ejecuta su línea, y nunca dentro de una
lambda de esa línea. En `items.forEach(x -> System.out.println(x));`
se detiene antes de que se llame a `forEach`, no cada vez que se ejecuta el cuerpo de la lambda, porque el cuerpo
se ejecuta más tarde, como código propio. Un punto de interrupción en lambda se detiene ahí. En JavaScript
y TypeScript ocurre lo mismo con las funciones flecha y las expresiones de función:
en `items.filter((item) => item.price < 1)`, un punto de interrupción en lambda se detiene en
`item.price < 1` una vez por cada elemento.

**Depurar: Alternar punto de interrupción en lambda** (`debug.toggleLambdaBreakpoint`) pone un
punto de interrupción que se detiene dentro de la lambda en la que está el cursor, o en la primera de
la línea del cursor, cada vez que se ejecuta su cuerpo, con los parámetros de la lambda en
Variables. Sus teclas son Shift+F9 (⇧F9 en macOS) en los mapas de teclado de VS Code, CUA y Sublime
Text y `C-c C-d S-l` en el mapa de teclado de Emacs. Está en
**Ejecutar ▸ Puntos de interrupción**, y en el submenú **Puntos de interrupción** del menú contextual del editor en
una línea que inicia una lambda.

- En una línea sin punto de interrupción, añade uno que solo se detiene en esa lambda.
- En una línea con un punto de interrupción, añade esa lambda a los sitios donde se detiene.
- En una lambda en la que el punto de interrupción ya se detiene, quita la lambda, y
  quita el punto de interrupción cuando ya no se detiene en ningún otro sitio.

La barra de estado dice cuál, como *Punto de interrupción en la lambda 1 de la línea 12.* En una
línea que no inicia ninguna lambda, lo dice, y en otros lenguajes dice que los puntos de interrupción
en lambda son para archivos Java, JavaScript y TypeScript.

Haz clic derecho en el punto de un punto de interrupción en una línea con lambdas para elegir dónde
se detiene, en cualquier combinación: **Detenerse en la línea** (**Depurar: Alternar Detenerse en la
línea**, `debug.toggleStopOnLine`, en la línea del cursor), y **Detenerse en la lambda 1**,
**Detenerse en la lambda 2**… para cada lambda que inicia la línea, numeradas desde la izquierda,
cada una seguida del comienzo de su lambda.
Al menos una sigue activada: sin ninguna lambda marcada, el punto de interrupción vuelve a detenerse en la línea.

![Shelf.java con un punto de interrupción en la línea 56, .filter(item -> item.price() < 1.0), cuyo punto lleva una λ, y el menú contextual del punto: Editar punto de interrupción…, Desactivar punto de interrupción, Quitar punto de interrupción, Detenerse en la línea sin marcar, Detenerse en la lambda 1: item -> item.price() < 1.0) marcado, y Puntos de interrupción…](/screenshots/docs/debug-lambda-breakpoint.png "Un punto de interrupción en lambda: la λ en su punto, y el menú que elige dónde se detiene.")

Un punto de interrupción así lleva una λ en su punto, y la información al pasar el puntero dice *También se detiene en la
lambda 1* o *Solo se detiene en la lambda 1*. Conserva su condición, su número de pasadas y su
mensaje de registro para cada sitio donde se detiene, y se guarda con los puntos de interrupción
del proyecto. Las lambdas se guardan por su número en la línea, así que editar antes
en la línea no las pierde; cuando la línea ya no tiene esa lambda, el
punto de interrupción se detiene en la línea en su lugar.

En JavaScript y TypeScript, las lambdas de una línea son sus funciones flecha
(incluidas las `async` y las que tienen un tipo de retorno de TypeScript, como
`async (id): Promise<Item> => …`) y las expresiones `function`
que no empiezan la línea, como un callback pasado como
`function (item) { … }`. Una declaración de función que empieza su línea no necesita
punto de interrupción en lambda: un punto de interrupción de línea ahí ya se detiene en ella. Las flechas dentro de
cadenas, plantillas literales y comentarios no cuentan. El punto de interrupción se detiene donde
empieza el cuerpo de la función: la expresión tras `=>`, o la primera sentencia
dentro de sus llaves.

Java, JavaScript y TypeScript tienen puntos de interrupción en lambda. Los demás lenguajes de la JVM
y los demás depuradores usan puntos de interrupción de línea.

## Puntos de interrupción en línea

Un punto de interrupción de línea se detiene donde empieza su línea. En `load(); render(items);`
se detiene antes de que se ejecute `load()`. Un punto de interrupción en línea se detiene en cambio en una posición posterior
de la línea: antes de `render(items)`, una vez que `load()` se ha ejecutado.

**Depurar: Alternar punto de interrupción en línea** (`debug.toggleInlineBreakpoint`) pone uno
en el cursor. Está en el submenú **Puntos de interrupción** del menú contextual del editor en
archivos Java, JavaScript y TypeScript, y en la paleta de comandos; no tiene
tecla propia. Dónde va depende del depurador:

- **Mientras depuras con el depurador de JavaScript, o con el depurador de Java en una
  línea que ya tiene un punto de interrupción,** Editora pregunta al depurador dónde puede detenerse
  la línea. El punto de interrupción va en la última de esas posiciones en el cursor o
  antes de él.
- **En JavaScript y TypeScript sin ningún depurador en ejecución,** va al
  principio de la palabra del cursor. El depurador lo mueve al sitio más cercano en el que
  puede detenerse cuando empieza la sesión.
- **En Java, con el cursor en una lambda,** es un
  [punto de interrupción en lambda](#lambda-breakpoints) en esa lambda.
- **Los demás lenguajes** necesitan un depurador en ejecución que diga dónde pueden detenerse
  sus líneas. El de Python y los de Rust/C/C++ (CodeLLDB, GDB) no informan de
  columnas, así que por ahora esto es para JavaScript, TypeScript y Java.

En una línea sin punto de interrupción, añade uno que solo se detiene ahí. En una línea
con un punto de interrupción, añade esa posición a donde se detiene. De nuevo en la misma
posición, quita la posición, y quita el punto de interrupción cuando ya no
se detiene en ningún otro sitio. La barra de estado dice cuál, como
*Punto de interrupción en línea en la línea 12, columna 9.*

Cada posición muestra un pequeño punto rojo en el código, gris mientras el punto de interrupción está
desactivado. El punto del punto de interrupción en el margen lleva la λ que tienen los puntos de interrupción
en lambda, y la información al pasar el puntero dice *También se detiene en la columna 9* o *Solo se detiene en la columna 9*.
Las posiciones se guardan con los puntos de interrupción del proyecto. Siguen lo que escribes en
su línea; una posición situada tras un salto de línea que escribes o borras ahí se
descarta.

## Puntos de interrupción de método y puntos de vigilancia de campo

En Java, un punto de interrupción puede estar en un método o en un campo en lugar de en una línea.

**Depurar: Alternar punto de interrupción de método** (`debug.toggleMethodBreakpoint`,
`C-c C-d S-m`) detiene el programa cuando se entra en el método en el que está el cursor,
antes de que se ejecute su cuerpo. Abarca todas las sobrecargas de ese nombre en esa clase, pero
no el método en una subclase. **Depurar: Alternar punto de vigilancia de campo**
(`debug.toggleFieldWatchpoint`, `C-c C-d S-w`) detiene el programa cuando se asigna el
campo declarado en la línea del cursor, en cualquier instancia de la clase.
Ejecuta cualquiera de los dos de nuevo sobre el mismo método o campo para quitarlo; la barra de estado dice
qué se añadió o se quitó. Ambos están en **Ejecutar ▸ Puntos de interrupción**. El mapa de teclado de IntelliJ IDEA
no tiene teclas para ellos.

Lejos de un método o un campo, piden uno por su nombre: la clase, `#`, y el
miembro, como `com.example.Order#total` o `com.example.Order#count`. La
petición empieza con la clase del cursor ya rellenada. Una clase anidada se escribe con
`$`, como en `com.example.Order$Line#price`. `com.example.Order::total` y
`com.example.Order.total()` se leen de la misma forma.

Mientras el programa está en pausa, **Detener cuando cambie el valor** en el menú contextual del árbol
Variables (`debug.watchSelectedField`) pone un punto de vigilancia de campo en el campo que muestra una fila, como
un campo de `this` o de un objeto que desplegaste. Una variable local no se puede
vigilar, y la barra de estado lo dice.

Los puntos de interrupción de método y los puntos de vigilancia de campo se guardan por proyecto con los
puntos de interrupción de línea, y todas las sesiones de Java los reciben. **Depurar: Puntos de interrupción…** los lista
después de los puntos de interrupción de línea, como *Punto de interrupción de método* o *Punto de vigilancia de campo,
se detiene en: asignación*. Ahí Alt+E activa o desactiva uno, Alt+D lo quita,
e Intro abre el método o el campo, que se encuentra mediante el servidor de lenguaje de Java.
**Silenciar puntos de interrupción** los silencia junto con los demás, y
[Forzar ejecución hasta el cursor](/docs/debugging-values#force-run-to-cursor) pasa por encima de ellos. Cuando uno detiene el programa,
la línea de estado de la ventana Depurar dice *Suspendido al entrar en un método* o
*Suspendido en un acceso a un campo*.

Cada uno se marca en el margen en la línea de declaración de su miembro, en un archivo
Java abierto: un punto con una flecha que entra en él para un punto de interrupción de método, en la línea de
cada sobrecarga en la que se detiene, y un punto con un ojo para un punto de vigilancia de campo. Una
marca es dorada cuando el punto de interrupción tiene una condición o un número de pasadas, gris cuando
está desactivado, y atenuada mientras los puntos de interrupción están silenciados. Pasa el puntero sobre ella para ver qué es,
como el nombre del método y *Punto de interrupción de método*; haz clic en ella para quitarlo.
Haz clic derecho en ella para **Desactivar punto de interrupción** o **Activar punto de interrupción**,
**Quitar punto de interrupción de método** o **Quitar punto de vigilancia de campo**, y
**Puntos de interrupción…**. Desde el teclado, **Depurar: Activar o desactivar los puntos de interrupción
de método de la línea** (`debug.toggleMarkedMembersEnabled`) y **Depurar: Quitar los puntos de interrupción
de método de la línea** (`debug.removeMarkedMembers`) actúan sobre las marcas de
la línea del cursor. La marca sigue a su miembro mientras editas. Cuando una línea también tiene un
punto de interrupción de línea, el margen muestra el punto de interrupción de línea, y un clic en una
línea sin marca sigue poniendo un punto de interrupción de línea.

![Shelf.java con la marca de un punto de vigilancia de campo, un punto con un ojo, junto a la línea 13, private final List\<Item\> items;, y la marca de un punto de interrupción de método, un punto con una flecha que entra en él, junto a la línea 39, Receipt checkout(int limit) {](/screenshots/docs/debug-member-marks.png "Un punto de vigilancia de campo marcado en su campo y un punto de interrupción de método en su método.")

Las marcas se colocan a partir del esquema del archivo que da el servidor de lenguaje de Java, así que
sin él no hay ninguna; los puntos de interrupción siguen deteniendo el programa. Solo el
depurador de Java tiene puntos de interrupción de método y puntos de vigilancia de campo.

## Puntos de interrupción de excepciones

**Depurar: Puntos de interrupción de excepciones** (`debug.toggleExceptionBreakpoints`) lista
los filtros de excepciones del depurador para el lenguaje de la sesión actual (o
el del archivo activo, cuando no hay ninguna sesión en ejecución). Una marca de verificación señala los que están
activados; elegir uno lo activa o lo desactiva, también durante una sesión.

| Lenguaje | Filtros | Activados al inicio |
| --- | --- | --- |
| Python | Excepciones lanzadas, Excepciones no capturadas, Excepciones no capturadas en tu código | Excepciones no capturadas |
| Java | Excepciones capturadas, Excepciones no capturadas | ninguno |
| JavaScript | Excepciones capturadas, Excepciones no capturadas | ninguno |
| Groovy, Kotlin, Clojure, Scala | Excepciones capturadas, Excepciones no capturadas | Excepciones no capturadas |
| Rust | Rust: on panic | Rust: on panic |
| C y C++ (CodeLLDB) | C++: on throw, C++: on catch | C++: on throw |
| C# | C#: user-unhandled exceptions, C#: all exceptions | C#: user-unhandled exceptions |
| Ruby | Ruby: any raised exception, Ruby: RuntimeError | ninguno |
| PHP | PHP: exceptions, errors, warnings, notices, deprecations, everything | ninguno |
| Dart y Flutter | Todas las excepciones, Excepciones no capturadas | Excepciones no capturadas |
| JavaScript en Firefox | Todas las excepciones, Excepciones no capturadas, Debugger Statements | Debugger Statements |

Go no tiene ninguno que elegir: Delve se detiene por sí mismo en un panic. El depurador de Lua se detiene
también por sí mismo en un error no capturado. Elixir y PowerShell no tienen ninguno, y Bash
no tiene excepciones.

### Condiciones de los filtros de excepciones

Algunos depuradores aceptan una condición en sus propios filtros de excepciones: las
Excepciones capturadas y no capturadas del depurador de JavaScript, por ejemplo.
**Depurar: Condición de filtro de excepciones…** (`debug.exceptionFilterCondition`)
ofrece los filtros del depurador de la sesión en ejecución que aceptan una y pide
la condición, que el depurador comprueba cuando se lanza una excepción: solo
se detiene cuando la condición se cumple. Lo que puede nombrar una condición depende del
depurador; el depurador de JavaScript llama a la excepción `error`, como en
`error.name === "TypeError"` o `error.message.includes("timeout")`. La petición
dice lo que el depurador le contó a Editora sobre ello. Dar una condición a un filtro
desactivado lo activa; una condición vacía la borra. La lista de Puntos de interrupción
de excepciones muestra la condición de cada filtro tras su nombre, y las
condiciones se guardan con el proyecto.

Esta no es la condición de un
[punto de interrupción de excepción por tipo](#exception-breakpoints-by-type), que Editora
evalúa en el marco que lanzó la excepción, para todos los depuradores. Una condición de filtro es
del depurador, así que solo la tienen los depuradores que la ofrecen, y solo cuando ha empezado una
sesión puede saber Editora cuáles de sus filtros la aceptan.

**Depurar: Detener en excepciones capturadas** se detiene dondequiera que se lance una excepción,
incluso una que el programa captura. **Depurar: Detener en excepciones no capturadas** se detiene en
una excepción que nada captura. Ambos están en Ejecutar ▸ Puntos de interrupción, marcados cuando están activados,
y en el menú del botón ⚠ de la barra de herramientas de la ventana Depurar. Mientras cualquiera de los dos está
activado, el ⚠ se dibuja en el color de acento, y su información sobre herramientas dice cuáles están activados.
Actúan sobre el lenguaje de la sesión en ejecución o, si no, sobre el del archivo activo, y
Editora guarda tu elección para cada proyecto. Para detenerte solo en algunas clases de excepción
de Java, lístalas, separadas por comas, en **Puntos de interrupción de excepción: solo estas
clases** en la tarjeta Java de **Ajustes → Depuración** (por ejemplo
java.lang.IllegalStateException). Si se deja en blanco, ambos se detienen en cualquier excepción.

En una parada por excepción, la línea que la lanzó se dibuja en rojo, la
[tarjeta de excepción](#exception-card) se abre bajo ella, y el tipo y el
mensaje de la excepción son la fila superior de Variables.

Una sesión empieza con los filtros que su depurador activa de forma predeterminada, así que un
programa Python se detiene donde se lanza una excepción no capturada, con el
tipo y el mensaje de la excepción en la ventana Depurar y en la barra de estado. En
Python, `sys.exit()` con un código distinto de cero también cuenta como excepción no capturada;
Continuar termina entonces el programa. Editora guarda tu elección para cada lenguaje y
cada proyecto.

## Puntos de interrupción de excepción por tipo

Para detenerte solo en algunas excepciones, indica su tipo, como hacen los puntos de interrupción de excepción
de IntelliJ IDEA. **Depurar: Añadir punto de interrupción de excepción…**
(`debug.addExceptionBreakpoint`, también en **Ejecutar ▸ Puntos de interrupción**) abre un formulario
con:

- **Tipo de excepción**: un tipo, o patrones separados por comas. `*` y `?` son
  comodines y `!` delante de un patrón lo excluye, así que `java.io.*`, `*Error`
  y `!InterruptedException` funcionan. Un patrón coincide con el tipo completo o con su
  última parte, así que `KeyError` coincide con el `KeyError` de Python. En blanco es cualquier tipo.
- **Lenguaje**: el lenguaje de cuyas excepciones se trata.
- **Condición** (opcional): una expresión que se evalúa donde se lanzó la
  excepción. `KeyError` con `order.id == 42` se detiene en el error de ese pedido y
  deja pasar el resto.
- **Activado**.

Cuando el programa está detenido en una excepción, el formulario ofrece el tipo de esa
excepción. Las subclases no coinciden por sí solas: nómbralas, o usa un patrón
como `*IOException`.

El programa se detiene entonces solo en una excepción que coincida; las demás pasan.
Una excepción que nada captura siempre se detiene, y mientras **Detener en excepciones
capturadas** está activado, todas las excepciones se detienen como antes. Si la condición no se puede
evaluar, el programa se detiene y la barra de estado dice por qué.

Los puntos de interrupción de excepción aparecen en **Depurar: Puntos de interrupción de excepciones**, después de
los filtros propios del depurador. Elige uno para editarlo, desactivarlo o quitarlo.
Se guardan por proyecto, con los demás puntos de interrupción, y funcionan con todos los
lenguajes cuyo depurador se detiene en excepciones.

## Tarjeta de excepción

Cuando el programa se detiene en una excepción, se abre una tarjeta bajo la línea que la
lanzó, una vez por parada. Su título dice qué tipo de parada es:

- **Excepción no capturada**, en rojo, para una excepción que nada captura;
- **Excepción (capturada)** para una que el programa captura;
- **Excepción** cuando el depurador no dice cuál. El depurador de Java sí
  lo dice.

Bajo el título están el tipo de la excepción y su mensaje. Cuando el depurador
los envía, la tarjeta también lista las excepciones que la causaron, cada una en una
línea **Causada por**, y la traza de la pila. Los depuradores de Python y JavaScript
los envían; el depurador de Java solo envía el tipo y el mensaje.

- **Copiar** copia el tipo, el mensaje, las causas y la traza de la pila; lo mismo
  hace **Depurar: Copiar la excepción** (`debug.copyException`).
- **No detenerse en excepciones capturadas** aparece en una excepción capturada mientras
  **Detener en excepciones capturadas** está activado, y lo desactiva, así que el programa ya
  no se detiene en las excepciones que captura.

La tarjeta nunca toma el foco, así que lo que escribes sigue yendo al editor. Esc en el editor,
la ✕ de la tarjeta o un clic en cualquier otro sitio la cierran, y también Continuar, un paso,
elegir otro marco en la pila de llamadas o el fin de la sesión. Sigue a su
línea cuando te desplazas, y se cierra cuando la línea sale de la pantalla.

**Depurar: Mostrar excepción** (`debug.showException`, en **Ejecutar ▸ Depurador** mientras
el programa está en pausa) vuelve a abrir la tarjeta. Si se muestra otro marco, primero vuelve
al marco que lanzó la excepción. Cuando el programa no se detuvo en una
excepción, la barra de estado lo dice.

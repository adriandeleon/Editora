---
title: Paso a paso e inspección de valores
description: "Avanzar paso a paso, ejecutar hasta el cursor y retroceder; el árbol Variables, las inspecciones, la evaluación de expresiones y las formas de ver un valor."
source: 6388f083492c
---

Forma parte de [Depuración](/docs/debugging), que explica cómo iniciar una sesión, describe la ventana Depurar y enumera todos los comandos del depurador.

## Paso a paso

Saltar, Entrar y Salir mueven el programa una línea cada vez, Continuar
lo ejecuta hasta el siguiente punto de interrupción, y Pausar lo detiene donde está; sus teclas están
en [Comandos y menús](/docs/debugging#commands-and-menus).

### Forzar ejecución hasta el cursor

**Ejecutar hasta el cursor** (`debug.runToCursor`) ejecuta el programa hasta la línea del cursor
y se detiene ahí, salvo que antes lo detenga un punto de interrupción por el camino.
**Forzar ejecución hasta el cursor** (`debug.forceRunToCursor`) ejecuta hasta la línea del cursor como Ejecutar hasta el cursor, pero ningún
punto de interrupción ni logpoint del camino lo detiene, en ningún archivo. Los puntos de interrupción de excepciones
siguen deteniendo el programa. Los puntos de interrupción vuelven en la siguiente parada, sea cual
sea: la línea del cursor, una excepción o Pausar. Sus teclas son `C-c C-d S-u` en
el mapa de teclado de Emacs y Ctrl+Alt+F9 (⌥⌘F9 en macOS) en el de IntelliJ IDEA;
también está en **Ejecutar ▸ Paso a paso** y, mientras el programa está en pausa, en el
menú contextual del editor.

Mientras el programa está en pausa, al apuntar a un número de línea este se convierte en una flecha,
y su información emergente nombra la línea: haz clic para ejecutar hasta esa línea, como hace Ejecutar hasta el cursor,
o Shift+clic para llegar ahí saltándote todos los puntos de interrupción del camino, como hace Forzar
ejecución hasta el cursor.

### Saltar a la línea

**Saltar a la línea** mueve el programa a otra línea sin ejecutar el código que hay
entre medias. Necesita un depurador capaz de hacerlo: debugpy de Python puede. Los depuradores de Java
y de JavaScript no pueden, y entonces Saltar a la línea dice que no es compatible.

### Tiempo de cada paso

Después de un paso o de Continuar, el tiempo que el programa se ejecutó hasta detenerse aparece
tenue tras la línea en la que se detuvo, como lo muestran los PerfTips de Visual Studio.
**Mostrar cuánto tardó cada paso**, arriba del todo en **Ajustes → Depuración** (activado de forma
predeterminada), lo desactiva.

### No entrar

**No entrar**, en **Ajustes → Depuración**, enumera el código que Entrar
salta: un paso que cae ahí sale enseguida. Una entrada puede nombrar:

- una clase o un paquete: `com.shop.util.*`
- un módulo: `requests`
- una función: `fmt.*`, `std::*`
- un archivo: `**/vendor/**`

`*` representa cualquier texto. Cada entrada es para un lenguaje o para todos, y
tiene su propio interruptor. **Añadir…**, **Editar…** y **Quitar** cambian la lista.

Para añadir el código en el que estás, haz clic con el botón derecho en un marco de la pila de llamadas y elige
**No entrar aquí…** (`debug.dontStepIntoFrame`, también en
**Ejecutar ▸ Paso a paso**). Ofrece el código del marco tal como lo nombra su lenguaje: la
clase en Java, el archivo en Python (o el paquete npm en JavaScript), el
paquete en Go y C#, o el espacio de nombres exterior en C++ y Rust.

Un punto de interrupción dentro de código de la lista sigue deteniendo. Los depuradores de Java, Python y
JavaScript, y los de los otros lenguajes de la JVM, saltan el código por sí mismos;
con Go, Rust, C y C++ y el resto, Editora vuelve a salir cuando un paso
cae ahí.

### Retroceder

En una sesión que puede ejecutar el programa hacia atrás, la ventana Depurar tiene dos botones
más: **Paso atrás** (`debug.stepBack`) retrocede sobre la última instrucción, con las
variables como estaban antes de ella, y **Continuar hacia atrás**
(`debug.reverseContinue`) se ejecuta hacia atrás hasta el punto de interrupción anterior, o hasta donde
se haya grabado el programa. Ambos están también en **Ejecutar ▸ Paso a paso** y,
en la ventana Depurar, en las teclas `b` y Shift+C. A diferencia del
[historial de depuración](/docs/debugging-threads#debug-history), que muestra una parada tal como era sin tocar
el programa, estos mueven el propio programa hacia atrás, y desde ahí puedes volver a avanzar
paso a paso.

En C y C++ depurados con **GDB** (**Depurador de C y C++** en la
[tarjeta Rust, C y C++](/docs/c-cpp#debugging) de **Ajustes → Depuración**), activa
**Grabar la ejecución** (`debug.toggleRecording`, un botón de alternancia en la ventana Depurar
y en **Ejecutar ▸ Paso a paso**) mientras el programa está en pausa. GDB graba el programa desde ahí, la línea de
estado de la ventana Depurar dice *grabando*, y Paso atrás y Continuar hacia atrás vuelven sobre
lo que se ejecutó desde entonces. Ejecútalo otra vez para dejar de grabar. Grabar ralentiza mucho el
programa, así que actívalo justo antes de la parte que quieres repetir, no
al principio. El grabador de GDB no necesita nada instalado, y graba hasta
200.000 instrucciones de máquina de forma predeterminada. En una sesión de GDB, Paso atrás y
Continuar hacia atrás están ahí desde el principio, pero desactivados hasta que se activa Grabar la ejecución.

Un depurador que dice que puede retroceder por sí mismo se usa tal cual: los botones
aparecen en sus sesiones, y Grabar la ejecución no hace falta. En una sesión que
no puede ejecutarse hacia atrás, los comandos aparecen en gris en la paleta de comandos y dicen
por qué.

## Inspeccionar valores

La línea en la que está detenido el programa es ámbar, con una flecha en el margen, y
se desplaza a la vista por debajo de cualquier encabezado fijo. Los valores en línea aparecen solo en
las líneas hasta la línea detenida. Cuando el servidor de lenguaje del archivo puede decir
qué valores van en qué líneas (los valores en línea de LSP, que ofrece el servidor Roslyn de C#
cuando lo eliges como servidor de C#; la mayoría de servidores aún no lo hacen),
Editora muestra los valores del servidor en lugar de su propia estimación.
Las expresiones que nombra solo se muestran cuando evaluarlas no puede cambiar tu
programa. Al pasar el puntero sobre un nombre se muestra su valor en cuanto el
ratón se detiene; los nombres en comentarios y cadenas se omiten. **Depurar: Mostrar valor en el
cursor** (`C-c C-d v`) hace lo mismo desde el teclado.

Un valor simple, como un número, se muestra en una línea. Un objeto, un array o una
colección se muestra como un árbol que se abre con su primer nivel desplegado; despliega una
fila para ver sus campos o elementos. Un `String` de Java muestra su texto entero,
ajustado, bajo una línea que indica su longitud, con un botón **Copiar valor**. Un
array grande llega por páginas: su última fila es "Mostrar N más…". Haz clic con el botón derecho en una
fila para **Copiar valor**, **Añadir a inspecciones** y **Fijar en la línea**, que
[fija](#pinned-values) su expresión a la línea para la que se abrió la ventana emergente; el
menú de un valor de una sola línea tiene Copiar valor y Fijar en la línea. La ventana emergente se cierra con Esc o cuando el ratón sale de ella. Cuando la abres
con Mostrar valor en el cursor, el teclado la maneja mientras está abierta:

| Tecla | Acción |
| --- | --- |
| Up / Down | Moverse entre filas |
| Right | Desplegar la fila |
| Left | Plegar la fila, o ir a su fila padre |
| Enter | Desplegar o plegar la fila, o cargar la página siguiente en "Mostrar N más…" |
| Shift+Enter | Añadir la expresión de la fila a Inspecciones |
| Ctrl+C (⌘C en macOS) | Copiar el valor de la fila |
| Esc | Cerrar la ventana emergente |

Cualquier otra tecla cierra la ventana emergente y hace lo de siempre en el editor. Cuando la
ventana emergente se abrió con el ratón, cualquier tecla la cierra.

Los emoji y otros caracteres fuera del plano multilingüe básico se muestran tal como
están escritos en los valores de cadena de Java: en Variables, las inspecciones, la ventana emergente y los
valores en línea. Queda un límite, por un fallo del depurador del servidor de lenguaje
de Java: una cadena que construye una evaluación, como `name + "!"`, y el
texto dentro del resultado de un `toString()` todavía pueden mostrar esos caracteres corruptos.

Después de un paso o de cualquier otra parada, un valor de Variables o de Inspecciones que cambió
desde la parada anterior aparece **resaltado**: su fila se tiñe y el valor está
en negrita, manteniendo sus colores. Cada marco se compara con lo que ese mismo marco
mostró en la parada anterior, así que cuando sales de una llamada, las
variables del llamador se comparan con lo que eran antes de la llamada. Una variable que
no existía antes, como una recién declarada, no se resalta, y una sesión nueva
empieza sin nada con que comparar. Elegir otro marco y volver,
o fijar un valor, conserva los resaltados de la parada actual.

### El árbol Variables

En el árbol Variables, el menú contextual tiene **Copiar valor** (una cadena se
copia sin sus comillas ni sus escapes), **Copiar nombre**, **Copiar como expresión**,
**Añadir a inspecciones**, que añade la expresión completa de la fila, como
`order.items`, **Establecer valor…**, **Ir al código del tipo**,
[Ir al índice…](#long-lists-and-arrays) en una lista o un array largos, en Java
[Detener cuando cambie el valor](/docs/debugging-breakpoints#method-breakpoints-and-field-watchpoints) en un
campo, [Marcar objeto…](#marking-objects) en un objeto,
[Ver como](#viewing-a-string-as-json-xml-or-text) en una cadena, y **Mostrar
números en hexadecimal**. Ctrl+C (⌘C en macOS) copia el valor seleccionado, y Delete quita la
[inspección](#watches) o el resultado de evaluación seleccionados.

**Copiar como expresión** copia lo que da el valor en el código detenido, tal como lo
nombra el propio depurador: `items.get(0)` en Java o `d['k']` en Python, en lugar
de `items[0]`. Añadir a inspecciones, Establecer valor y Ver como usan la misma
expresión. **Ir al código del tipo** abre la clase que el valor tiene realmente, que
puede ser una subclase del tipo de la variable, en tu código o en el del JDK; se
ofrece donde el servidor de lenguaje del archivo puede encontrar un tipo por su nombre.

Cada una de estas filas es también un comando que actúa sobre la fila seleccionada, así que se le puede
asignar una tecla en Ajustes → Mapas de teclado: **Depurar: Copiar el valor seleccionado**
(`debug.copySelectedValue`), **Depurar: Copiar el nombre seleccionado**
(`debug.copySelectedName`), **Depurar: Copiar la variable seleccionada como expresión**
(`debug.copySelectedExpression`), **Depurar: Añadir lo seleccionado a las inspecciones…**
(`debug.watchSelected`) y **Depurar: Ir al código del tipo del valor seleccionado**
(`debug.jumpToSelectedType`); los comandos de las demás filas se nombran en sus
secciones más abajo.

En Java, **Establecer valor…** fija directamente un número, un booleano, un carácter o un String,
y una variable `Integer`, un record o un enum asignando lo que escribes como una
expresión, como `Color.RED`.

En Java, un objeto cuya clase tiene su propio `toString()`, como un record, un
enum o una fecha, muestra ese texto tras su tipo, por ejemplo
`Main$Point@17 "Point[x=3, y=4]"`, y se sigue desplegando en sus campos. Un número
envuelto, como un `Integer`, muestra solo su valor: `42`. Una lambda se lee
`lambda@19`. Variables, las inspecciones, los valores en línea y la ventana emergente muestran todos
los valores así. Una fila de Variables muestra como mucho 200 caracteres de un valor; Mostrar
valor y Copiar valor dan el texto entero.

Cada `toString()` es código de tu propio programa, que se ejecuta una vez por objeto en cada parada,
así que una parada les da 1,5 segundos en total. Una fila cuyo `toString()` no ha
respondido para entonces dice *(toString() aún no cargado: haz clic para cargarlo)*, y se carga
cuando haces clic en ella, pulsas Enter sobre ella o la despliegas. Tras Pausar, los objetos dicen
`Type@id` con *(toString() no disponible tras Pausar)*. Mientras un `toString()`
no ha terminado, el depurador no atiende ninguna otra petición, y la barra de estado lo
dice: espera o pulsa Detener. **Mostrar valores de toString()** en la tarjeta Java de
**Ajustes → Depuración** (activado de forma predeterminada) desactiva estas llamadas: entonces los objetos
dicen `Type@id`, a partir de la siguiente sesión de depuración.

### Automáticas

En cada parada, al final de la vista Variables hay una lista **Automáticas**, como la que tiene Visual
Studio: ábrela para ver los valores de las variables y los campos usados en la
línea en la que se detuvo el programa y en la anterior. Una vez abierta, se queda
abierta de una parada a otra. Funciona con todos los depuradores que ejecuta Editora.

### Valores de retorno

Cuando un paso sale de una función, Variables muestra lo que devolvió la función,
al principio de las variables locales del llamador, como `(return) name`. Esto funciona en Python, y en
Kotlin, Groovy y Clojure con el depurador JVM propio de Editora, para la función de la que
sales. El depurador de JavaScript muestra un "Return value" propio.

### La pila de llamadas

La lista de hilos omite los hilos de mantenimiento propios de la JVM y pone primero el
hilo detenido, marcado "(en pausa)". La [vista de hilos](/docs/debugging-threads#threads-view)
muestra todos los hilos a la vez. Cuando el programa termina, la línea de estado
conserva "Terminado con el código N".

Una pila profunda enumera primero sus 50 marcos superiores, y luego una fila como
*… 250 marcos más (haz clic para verlos)*: al elegirla se enumeran los marcos de debajo,
hasta 1.000 en total. Avanzar paso a paso sigue siendo rápido en una recursión profunda o en la pila de un framework.

**Copiar pila de llamadas**, en el menú contextual de la pila de llamadas, copia la pila
entera del hilo mostrado como texto (antes se obtienen los marcos aún no enumerados), lista para pegar en un informe de fallo o en un chat.
Ctrl+C (⌘C en macOS) en la pila de llamadas hace lo mismo. Los marcos plegados en una
fila también se copian. El texto se lee como un stack trace de Java: el nombre del hilo,
y luego una línea por marco, primero el marco superior:

```text
Thread "main"
    at Main.total(Main.java:12)
    at Main.main(Main.java:5)
```

Un marco sin archivo de código se copia solo con su nombre.

### Evaluar expresiones

Mientras el programa está en pausa, se puede evaluar una expresión en el marco
seleccionado en la pila de llamadas, como en IntelliJ IDEA: en el campo de arriba de
Variables, en una ventana Evaluar, o con Alt+clic en el editor. Una
expresión puede llamar a un método, como `items.add(7)`, y la llamada se ejecuta en
tu programa. Después de una evaluación, Variables, las inspecciones y los valores en línea se
vuelven a obtener, así que una asignación como `count = 5` se ve enseguida. Una
expresión que lanza una excepción dice qué lanzó, como *La expresión lanzó
NullPointerException en length()*.

Las expresiones solo se evalúan en una parada. Mientras miras una parada anterior en el
[historial de depuración](/docs/debugging-threads#debug-history), los campos indican que primero vuelvas a la parada
actual. Un paso pulsado mientras se ejecuta una evaluación se rechaza, y la barra de estado
dice por qué.

#### El campo de evaluación en Variables

Las Variables de la ventana Depurar empiezan con un campo de evaluación. Escribe una expresión
y pulsa Enter: su resultado es la primera fila del árbol, y un objeto, una lista
o un mapa se abre debajo, una fila por campo o elemento. Esas filas funcionan como cualquier
otra fila de Variables, con **Establecer valor…**, **Copiar valor**, **Copiar nombre** y
**Añadir a inspecciones** en su menú contextual. El resultado se queda hasta que el
programa sigue adelante; **Quitar el resultado**, en el menú de la fila del resultado, o Delete sobre ella,
lo quita antes (`debug.clearResult`).

El botón junto al campo añade la expresión a las [inspecciones](#watches), para que
puedas seguirla en cada parada (`debug.watchEvaluated`). **Depurar: Ir al campo de evaluación**
(`debug.focusEvaluate`) lleva el teclado al campo desde cualquier sitio.

#### La ventana Evaluar

**Depurar: Evaluar expresión** (`debug.evaluate`: Alt+F8 en el mapa de teclado de IntelliJ IDEA,
`C-c C-d x` en Emacs, y en el menú contextual del editor mientras el
programa está en pausa) abre una ventana **Evaluar**. Se abre con la selección,
o la expresión en el cursor, lista para evaluar o para escribir encima. La ventana
no es modal: tenla junto al editor mientras avanzas paso a paso, o abre varias a
la vez, cada una con su propia expresión.

Enter, o el botón **Evaluar**, muestra el resultado debajo como un árbol, que
se abre como el de Variables, con Copiar valor, Copiar nombre y Añadir a inspecciones
en sus filas. Un fallo muestra en su lugar el motivo del depurador. La línea
junto a los botones, *Evalúa en …*, nombra el marco en el que evalúa la ventana,
con su línea y su archivo. Mientras el programa se ejecuta, la línea dice que no está en pausa y Evaluar aparece
en gris. **Añadir a inspecciones** añade la expresión a Inspecciones, y el
botón Historial junto al campo (`debug.evaluateHistory`) enumera tus últimas expresiones; elige una para volver a ponerla
en el campo. Esc o **Cerrar** cierran la ventana. Cuando el programa sigue
adelante, el último resultado todavía se puede leer pero no desplegar; evalúa de nuevo para la
parada nueva.

Para escribir en el campo de evaluación de Variables, usa
[Ir al campo de evaluación](#the-evaluate-field-in-variables).

#### Escribir una expresión

El campo de evaluación y el campo de la ventana Evaluar son pequeños editores de código:

- Están **resaltados** en el lenguaje en el que está detenido el programa.
- Aceptan las teclas de movimiento y edición de tu **mapa de teclado**. En el mapa de teclado de Emacs
  son `C-a` y `C-e`, `M-f` y `M-b`, `C-d`, `C-k`, `M-d`, `M-DEL`,
  `C-w`, `M-w` y `C-y`, y `C-/` para deshacer.
- El **autocompletado** enumera lo que el depurador puede completar: pulsa Ctrl+Space o
  escribe `.` (ver más abajo).
- Comparten un **historial**, que se conserva entre sesiones. Up y Down recuperan
  las expresiones que evaluaste antes; en Emacs, `C-p` y `C-n` también lo hacen en la
  primera y la última línea, y lo mismo `M-p` y `M-n`.
- **Shift+Enter**, o el botón de expandir junto al campo, lo convierte en un fragmento de
  código de varias líneas, donde Enter empieza una línea nueva y **Ctrl+Enter**
  evalúa.

Java y JavaScript dan el valor de un fragmento: `int x = 2; return x * 3;` en
Java, o `let x = 2; x * 3` en JavaScript, muestra 6. Python ejecuta un fragmento pero
no muestra ningún valor; evalúa una expresión por sí sola para ver uno.

Mientras el programa está en pausa, el **autocompletado** funciona en el
[campo de evaluación](#the-evaluate-field-in-variables) sobre Variables, la
[ventana Evaluar](#the-evaluate-window), el campo de entrada de la consola de depuración, las
peticiones Añadir inspección y Editar inspección, y la condición y el mensaje de registro de un punto de interrupción.
Pulsa Ctrl+Space, o escribe `.`, para enumerar lo que el depurador puede completar en el
marco detenido. Sigue escribiendo para acotar la lista, usa Up y Down para moverte por ella,
Enter o Tab para insertar el elemento seleccionado, y Esc para cerrarla. En un campo que
evalúa, Enter inserta el elemento y todavía no evalúa. En un mensaje de registro, solo se completa la parte `{expression}` en el cursor.
Cuando el programa no está en pausa, Ctrl+Space indica bajo el campo que el
autocompletado necesita una pausa. La condición de un punto de interrupción se completa con el
marco en el que está detenido el programa, no con la propia línea del punto de interrupción.

#### Evaluación rápida

Mientras el programa está en pausa, haz **Alt+clic** en una expresión del editor para
evaluarla al instante. Hacer clic en un nombre lo evalúa con los nombres anteriores, como
al pasar el puntero: `order.total` para el `total` de `order.total`, y `order`
solo para `order`. Hacer clic en el nombre de un método incluye la llamada y sus
argumentos, así que sobre `get` en `list.get(i + 1)` ejecuta `list.get(i + 1)`, cosa que
pasar el puntero nunca hace. Alt+clic dentro de una selección evalúa la selección
en su lugar. El valor se muestra en la misma
ventana emergente que al [pasar el puntero](#inspecting-values), como un árbol para un objeto, y una
expresión que falla muestra el motivo del depurador. A diferencia de pasar el puntero, la Evaluación
rápida ejecuta código, así que una llamada que evalúa tiene sus efectos. **Depurar: Evaluación
rápida en el cursor** (`debug.quickEvaluate`) hace lo mismo desde el teclado,
para la selección o la expresión en el cursor.

#### Tiempo límite

Una expresión que llama a una función que nunca devuelve, en una inspección, la
consola de depuración o al pasar el puntero, retendría el programa en pausa para siempre. Con GDB y el
depurador de Python, la llamada se detiene tras un tiempo límite: el programa sigue
en pausa en la misma línea, y la siguiente expresión se evalúa ahí. Fíjalo
con **Tiempo límite** en **Evaluar expresiones** en
**Ajustes → Depuración**: 10 s de forma predeterminada, o 5 s, 30 s, 60 s, 300 s, o
**El de cada depurador**. Se aplica a partir de la siguiente sesión.

CodeLLDB detiene por sí mismo una llamada así en una inspección o al pasar el puntero. Los depuradores de Java,
JavaScript y Go no tienen límite que fijar: a los 30 segundos Editora
deja de esperar y dice que el programa sigue ejecutando la expresión.

### Inspecciones

Una inspección es una expresión que se evalúa en cada parada y aparece bajo **Inspecciones**
en Variables. Añade una con **Añadir a inspecciones** en el menú de una fila de Variables, el
botón junto al [campo de evaluación](#the-evaluate-field-in-variables), la
ventana Evaluar, el menú contextual del editor durante la pausa (**Depurar: Añadir la
expresión del cursor a las inspecciones…**, `debug.addWatchAtCaret`), o
*Depurar: Añadir inspección* (`C-c C-d w`). Delete, o **Depurar: Eliminar la inspección seleccionada**
(`debug.removeSelectedWatch`), quita la inspección seleccionada, y
[Deshacer la última eliminación](/docs/undo-history#undo-last-removal) la devuelve a su sitio, en pausa
o no. **Editar inspección…** (`debug.editSelectedWatch`) cambia su expresión.

El menú contextual de una fila de inspección tiene:

- **Pausar inspección**: la inspección sigue en la lista, marcada *(en pausa)*, pero no se
  evalúa en cada parada. Úsalo para una expresión que es lenta o que
  solo necesitas de vez en cuando. **Reanudar inspección** vuelve a evaluarla en cada parada.
  Una inspección en pausa sigue en pausa en sesiones posteriores. Ambos son
  `debug.pauseSelectedWatch`.
- **Evaluar una vez** (`debug.evaluateSelectedWatchOnce`), en una inspección en pausa
  mientras el programa está en pausa: la evalúa para la parada mostrada, y sigue
  en pausa.
- **Establecer valor…**, mientras el programa está en pausa y la inspección tiene un valor: da
  un valor nuevo a la expresión de la inspección, como una variable, un campo o un
  elemento. La petición empieza con el valor actual, y después se vuelven a evaluar todas las inspecciones y los valores
  mostrados. Python y JavaScript fijan la propia expresión;
  Java, Go y C y C++ fijan la variable que nombra la inspección, y Java
  evalúa una asignación para un campo como `o.n`.
- **Quitar todas las inspecciones**, también en el encabezado Inspecciones: quita todas las inspecciones.

### Valores fijados

Un valor fijado es una expresión guardada en una línea y mostrada al final de esa
línea en cada parada, como los DataTips fijados de Visual Studio y las inspecciones en línea
de IntelliJ, para que puedas seguirla junto al código en lugar de en Inspecciones.

**Depurar: Fijar valor en la línea** (`debug.pinValue`, en **Ejecutar ▸ Depurador**) fija la
selección, o la expresión en el cursor, a la línea del cursor. Sin ninguna de las dos,
pide una expresión. Ejecutarlo otra vez sobre la misma expresión la desfija.
**Fijar en la línea** en el menú contextual de la [ventana emergente del valor](#inspecting-values),
que aparece como *Fijar `total` en la línea 12*, fija la expresión de la ventana emergente a la línea para la que
se abrió (`debug.pinShownValue`). Una línea admite como mucho cuatro valores fijados. **Depurar: Quitar los valores fijados en la
línea** (`debug.unpinLine`) quita todos los valores fijados en la línea del cursor. La
barra de estado dice qué se fijó o se desfijó, y
[Deshacer la última eliminación](/docs/undo-history#undo-last-removal) devuelve un valor, o los valores
de una línea, que desfijaste.

En cada parada, y cuando eliges otro marco, cada valor fijado en los archivos
abiertos se evalúa en el marco seleccionado y se pinta tras los valores que el
editor muestra por sí mismo, en el color de información:

```
◆ total = 3  ·  items.size() = 2
```

Un valor se corta a 60 caracteres. Uno que no se puede evaluar ahí, como una
variable fuera de ámbito, muestra *no disponible:* y el mensaje del depurador. Los
valores se borran mientras el programa se ejecuta y cuando termina la sesión.

![Shelf.java en pausa en la línea 52 en checkout, con total, subtotal e item.name() fijados a la línea 54, la llave de cierre del bucle, que muestra ◆ total = 4.560000 · subtotal = 8.250000 · item.name() = "Notebook", y debajo la ventana Depurar con la pila de llamadas y Variables](/screenshots/docs/debug-pinned-values.png "Tres valores fijados a una línea, evaluados en la parada.")

Los valores fijados se conservan cuando no hay ninguna sesión, aunque solo se muestran mientras el programa está
en pausa. Siguen a su línea cuando editas por encima, se guardan con los
puntos de interrupción del proyecto, y vuelven a su línea cuando el archivo se abre de nuevo.

### Filtrar Variables

El campo **Filtrar** junto al encabezado Variables reduce cada ámbito a las
variables cuyo nombre contiene lo que escribes, sin distinguir mayúsculas: `id` conserva `id`,
`userId` e `ID_PREFIX`. Las filas que llegan después, como la página siguiente de un
ámbito, se filtran a medida que llegan. Las inspecciones nunca se filtran. En el campo, Esc
lo vacía y Down pasa al árbol Variables.

### Listas y arrays largos

Una lista o un array se abre de 100 en 100 elementos en Variables y en Inspecciones; la última
fila dice *Mostrar N más… (M restantes)*. Una vez abierta una lista o un array con más de
100 elementos, su menú contextual tiene **Ir al índice…**
(`debug.goToSelectedIndex`), que pide
un índice de 0 al último y muestra los elementos desde ahí, todavía de 100 en
100. El índice se puede escribir `250`, `[250]`, `1_000` o `1,000`. Ir al
índice 0 vuelve al principio. Mientras miras una parte de una lista de esta forma,
sus otros hijos, como los campos de una lista de Java, se omiten.

### Valores hexadecimales

**Depurar: Mostrar números en hexadecimal** (`debug.toggleHex`), también en
**Ejecutar ▸ Depurador** y como elemento marcable en el menú contextual del árbol Variables,
muestra
los valores enteros en hexadecimal en Variables, las inspecciones, la ventana emergente y los valores
en línea, así que `255` se lee `0xff`. Ejecútalo otra vez para volver a decimal. Los valores
se vuelven a obtener enseguida, y el interruptor se mantiene en sesiones posteriores hasta que
lo desactivas o sales de Editora. Cambiarlo no marca todos los números como
[cambiados](#inspecting-values).

El depurador da formato a los números: los depuradores de Java y Python lo hacen,
el de JavaScript no, así que los números de un programa JavaScript siguen en decimal. CodeLLDB
y Delve también lo ignoran; [Mostrar valor como](#show-value-as) funciona con todos los
depuradores.

### Mostrar valor como

Haz clic con el botón derecho en un número entero en Variables o en una inspección y elige **Mostrar valor como ▸
Decimal**, **Hexadecimal**, **Binario**, **Octal** o **Carácter** para ver ese
valor de esa forma, mientras los demás se quedan como están. **Como lo muestra el
depurador** vuelve atrás.

- Un número negativo se muestra como su complemento a dos para su tipo: `-42` como
  `int` es `0xffffffd6`. Un `char` muestra su código.
- Si lo eliges en un array o un objeto, se aplica a los números de dentro, salvo
  a uno que tenga su propia elección.
- La elección se mantiene en la siguiente parada y en la siguiente sesión, hasta que se cierra la
  ventana.
- **Copiar valor** copia lo que se muestra.
- En un valor que no es un número, el submenú aparece en gris y dice por qué.

Funciona con todos los depuradores. GDB y Delve no dan el tipo de un valor, así que con
ellos un número negativo conserva su signo, como `-0x2a`.

### Marcar objetos

**Marcar objeto…**, en el menú contextual de una fila de Variables, de inspección o de
[resultado de evaluación](#evaluating-expressions) que muestra un objeto, da a
ese objeto una etiqueta tuya, como hace Mark Object de IntelliJ IDEA. La
petición empieza con el nombre de la fila; escribe otro, de hasta 40 caracteres, y
pulsa Enter. La etiqueta aparece entonces entre corchetes delante del valor del objeto
dondequiera que ese objeto aparezca en la sesión: en Variables, las inspecciones, los resultados
de evaluación, la ventana emergente del valor y el [historial de depuración](/docs/debugging-threads#debug-history). Así, cuando el mismo
objeto aparece en otra variable, un campo o una colección, sabes que
es el que marcaste. En una fila marcada el menú tiene **Editar marca…** y
**Quitar marca**, y en cuanto hay algo marcado, **Quitar todas las marcas**. **Depurar:
Marcar el objeto seleccionado…** (`debug.markSelectedObject`) y **Depurar: Quitar la marca
del objeto seleccionado** (`debug.unmarkSelectedObject`) lo hacen para la fila seleccionada.

![Shelf.java en pausa en la línea 48 en checkout, y debajo las Variables de la ventana Depurar: la inspección items.get(0) y la variable local item dicen ambas [pencil] Item@11 "Item[sku=A-1, name=Pencil, quantity=12, price=0.4]"](/screenshots/docs/debug-mark-object.png "El objeto marcado como pencil, reconocido en una inspección y en una variable.")

Un objeto se reconoce por la identidad que le muestra su depurador, así que Marcar
objeto se ofrece donde el depurador muestra una: objetos de Java (`Item@11`),
objetos de Python con una dirección (`<Box object at 0x7f…>`), y punteros en
código nativo, como C y C++. El depurador de JavaScript no muestra ninguna identidad para
un objeto, así que los objetos de JavaScript y TypeScript no se pueden marcar, ni
tampoco un número o una cadena.

Las marcas pertenecen a la sesión de depuración. Se mantienen tras Detener, para que el historial de depuración
las siga mostrando, y se borran cuando el programa se vuelve a depurar, ya que un
objeto de una ejecución no es el mismo objeto en la siguiente. Una etiqueta solo muestra el
objeto; no se puede usar en una expresión. *Referring
Objects* de IntelliJ IDEA no se ofrece: el depurador de Java no tiene forma de encontrar qué objetos
hacen referencia a otro.

### Ver una cadena como JSON, XML o texto

**Ver como ▸ JSON**, **Ver como ▸ XML** y **Ver como ▸ Texto**, en el
menú contextual de una fila de Variables, de inspección o de resultado de evaluación que contiene una
cadena, abren el texto entero de la cadena en una pestaña de solo lectura, para que puedas plegarlo,
buscar en él y copiarlo. JSON y XML se formatean y resaltan; Texto lo abre tal
cual. La pestaña lleva el nombre de la fila, como *order (JSON)*. Una cadena que
no es JSON o XML válido se abre como texto, y la línea de estado dice por qué, como
*No es JSON válido, así que se muestra como texto: …*. Los tres son también
`debug.viewSelectedAsJson`, `debug.viewSelectedAsXml` y
`debug.viewSelectedAsText`, para la fila seleccionada.

![Una pestaña de solo lectura llamada order (JSON) que muestra la cadena formateada como JSON con sangría, con lines, sku, qty y total, y debajo la ventana Depurar con Variables filtrado a order, cuya fila dice '{"customer":"Ada","lines":[{"sku":"A-1","qty":12},…'](/screenshots/docs/debug-view-as-json.png "Una cadena de JavaScript abierta con Ver como ▸ JSON.")

El texto es el de la propia cadena, sin las comillas ni los escapes que muestra el depurador,
y se vuelve a obtener entero mientras el programa está en pausa, así que una cadena larga
que una fila recorta (JavaScript muestra unos 1.000 caracteres) se abre
completa. En una parada anterior del historial de depuración, abre lo que guardó esa parada.
El XML se lee sin su DTD y sin cargar nada externo al texto.

### Ver una colección como tabla

**Ver como tabla** (`debug.viewSelectedAsTable`), en el menú contextual de una fila de
Variables, de inspección o de resultado de evaluación que contiene una lista, un array, un slice, un conjunto
o un mapa, abre la colección en
una ventana propia, como hacen IntelliJ IDEA y Visual Studio: una fila por cada
elemento y una columna por cada uno de sus campos, así que una lista de pedidos se lee como una
tabla de sus ids, clientes y totales. La primera columna es el índice del elemento,
o la clave de un mapa; un elemento sin campos, como un número, muestra su
valor. Las filas propias del depurador bajo una colección, como las *special
variables* de Python o el `length` de un array, se omiten.

- Haz clic en el encabezado de una columna para ordenar por ella. Los números se ordenan por su valor, así que `10` va
  después de `9`.
- El campo **Filtrar filas** conserva las filas que mencionan lo que escribes en alguna
  celda.
- **Copiar** (Ctrl+C) pone las filas seleccionadas, o todas las mostradas, en el
  portapapeles como texto separado por tabuladores, listo para pegar en una hoja de cálculo.
- **Abrir como CSV** (`debug.openTableAsCsv`) abre las filas mostradas en una pestaña
  [CSV](/docs/csv).
- **Actualizar** (`debug.refreshTable`) vuelve a evaluar la colección en la
  parada actual y muestra lo que contiene ahora; necesita el programa en pausa.

La tabla conserva los valores de la parada en la que se abrió, y su nota lo dice,
como *12 elementos, tal como en esta parada*, para que puedas seguir avanzando y comparar. Una colección
grande muestra sus primeros 1.000 elementos, y la nota dice cuántos
hay. Cada colección abre su propia ventana. Los [renderizadores de tipos](#type-renderers)
se aplican a las celdas. Probado con Python, Java y Go.

#### DataFrames y arrays de numpy

En un programa Python, la fila se llama **Ver como DataFrame** en un DataFrame
o una Series de pandas, y **Ver como array** en un array de numpy, como hace el visor de datos de
PyCharm. Abre las filas de los datos, no los atributos del objeto:

- Las columnas conservan sus nombres, y al pasar el puntero sobre el encabezado de una columna se muestra su dtype.
  El encabezado de la ventana indica el tipo y la forma.
- Una Series, o un array de una dimensión, es una sola columna de valores. Los campos de un
  array estructurado son sus columnas.
- Un array de más dimensiones se presenta como filas de su última dimensión, cada fila
  nombrada por los índices anteriores, como `(1, 2)`.
- Se muestran las primeras 1.000 filas; **Cargar más** trae las 1.000 siguientes.

Filtrar, ordenar, Copiar y Abrir como CSV funcionan como en cualquier tabla, y Actualizar vuelve a leer
las primeras filas mientras el programa está en pausa.

### Renderizadores de tipos

Un renderizador de tipos elige cómo muestra el depurador un valor de un tipo, como hacen los type renderers
de IntelliJ IDEA y los natvis de Visual Studio: un `Money` como `12.50 EUR`
en lugar de `Money@1f3a`, y, al desplegarlo, los campos o las expresiones que
importan en lugar de todos los campos. Los hijos propios del depurador quedan bajo una última
fila, **[Raw View]**.

Haz clic con el botón derecho en un valor en Variables y elige **Personalizar la representación…**
(`debug.customizeSelectedRendering`) para crear uno para el tipo de ese valor, o para cambiar el que tiene. El formulario tiene:

- **Tipo:** el nombre del tipo, rellenado a partir de la fila, como `com.shop.Money`
  o `Money`.
- **Lenguaje:** el lenguaje depurado al que se aplica, o **Cualquier lenguaje**.
- **Valor:** una expresión para el valor que se muestra en la fila, como
  `this.amount + " " + this.currency`. Vacío conserva el del depurador.
- **Hijos:** un `name = expression` por línea, como
  `owner = this.owner.name`. Vacío conserva los hijos propios del depurador.
- **Activado**, para conservar un renderizador sin usarlo.

Las expresiones se escriben en el lenguaje del programa depurado y se evalúan donde
se detuvo, con `this` (o `self`) para el valor. Un valor de una subclase tiene su
propio tipo, así que un renderizador para `Item` no se aplica a un `SpecialItem`. Un valor
o un hijo que no se puede evaluar conserva el valor del depurador, o muestra su
mensaje.

Los renderizadores aparecen en **Ajustes → Depuración → Renderizadores de tipos**, donde
**Añadir…**, **Editar…** y **Quitar** los gestionan. Se aplican en Variables,
las [inspecciones](#watches), la [ventana Evaluar](#the-evaluate-window), la ventana emergente
al pasar el puntero y [Ver como tabla](#viewing-a-collection-as-a-table). Una inspección o una
evaluación cuya expresión llama a un método o asigna no se evalúa una segunda
vez para su renderizador, así que nunca se ejecuta dos veces. Fijar el valor de un
hijo de un renderizador asigna a su expresión.

**Silenciar los renderizadores de tipos** (`debug.muteRenderers`), en el menú contextual del árbol Variables
y en **Ejecutar ▸ Depurador**, muestra cada valor tal como lo da el
depurador; ejecútalo otra vez para volver a activar los renderizadores. Probado con Java, Python y
Go.

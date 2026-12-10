---
title: Hilos, historial y memoria
description: "El historial de depuración, la vista de hilos, los volcados de hilos, las pilas en paralelo, el desensamblado y la memoria, las fuentes cargadas y el código sin archivo."
source: 575ac7a824dc
---

Forma parte de [Depuración](/docs/debugging), que explica cómo iniciar una sesión, describe la ventana Depurar y enumera todos los comandos del depurador.

Estas vistas muestran una sesión desde otros ángulos: sus paradas anteriores, todos los hilos
a la vez, y el código y la memoria que hay debajo del código fuente.

## Historial de depuración

La ventana Depurar guarda cada parada de una sesión tal como se mostró: la pila de llamadas,
los valores que miraste en Variables, tus inspecciones, los valores en línea y los
valores fijados. Cuando el programa ya ha seguido adelante, puedes volver a una parada
anterior y leerlos de nuevo. Editora guarda las paradas por su cuenta y no le pide nada
al depurador, así que esto funciona con el depurador de cualquier lenguaje.

- **Atrás** y **Adelante**, los botones ‹ y › de la barra de herramientas de la ventana Depurar
  (o **Depurar: Atrás (historial)** y **Depurar: Adelante (historial)**), van a la parada anterior o
  siguiente a la que se muestra.
- **Depurar: Mostrar historial…** (`debug.showHistory`) enumera las paradas, cada una con
  su número, la hora, por qué se detuvo y dónde. Elige una para volver a ella.

![La lista del historial de depuración: Parada 7, punto de interrupción, main.checkout — shelf.go:46, y luego las paradas 6 a 1, cada una un punto de interrupción en main.checkout en shelf.go:42, con la hora de cada parada](/screenshots/docs/debug-history-list.png "Depurar: Mostrar historial… enumera las paradas de la sesión, de la más reciente a la más antigua.")

Una parada anterior se muestra en solo lectura. Un aviso encima de la ventana Depurar indica qué
parada es, cuándo y dónde se detuvo, y que los valores son los de aquel
momento; su botón **Volver a la parada actual** regresa al programa tal como está ahora.
La pila de llamadas y los valores de la parada llenan la ventana Depurar, los valores que cambiaron
desde la parada anterior aparecen [resaltados](/docs/debugging-values#inspecting-values) como siempre, y el
editor marca en gris la línea de la parada, con sus valores en línea y fijados. Pasar el puntero
sobre un nombre no evalúa nada ahí. Avanzar desde la última parada, un paso, Continuar o
una parada nueva también devuelven a la parada actual.

![shelf.go durante una sesión de depuración de Go, mostrado en la parada 4 de 7: la línea 42, total += subtotal, está marcada en gris con sus valores en línea, total: 19.919 y subtotal: 4.8; debajo, la ventana Depurar tiene el aviso Parada 4 a las 22:33:59, punto de interrupción: main.checkout (shelf.go:42). Valores tal como eran entonces; el programa ha seguido adelante, con un enlace Volver a la parada actual, la pila de llamadas en main.checkout, Variables con los valores que cambiaron desde la parada 3 resaltados, y la consola que enumera de Parada 1 registrada a Parada 6 registrada](/screenshots/docs/debug-history.png "Una parada anterior, leída desde el historial de depuración: un punto de interrupción de registro guardó seis paradas mientras el programa seguía adelante.")

Solo se guardan los valores que se obtuvieron mientras la parada estaba activa. Una fila que nadie
desplegó en esa parada dice *(no se abrió en esa parada)*, ya que nunca se pidieron sus hijos
y el programa ya ha seguido adelante.

**Mostrar historial del valor**, en el menú contextual de una fila de Variables o de Inspecciones
(`debug.selectedValueHistory`), enumera el valor de esa fila en cada parada guardada del mismo marco y marca las que
cambiaron. Elige una para volver a esa parada. En una parada anterior, el menú
también tiene Copiar valor y Copiar nombre, ya que ahí no se puede cambiar nada.

Las paradas se guardan solo en memoria, nunca en disco. Una sesión guarda 200 de
forma predeterminada y olvida las más antiguas a partir de ahí; **Paradas guardadas** en **Ajustes →
Depuración → Historial** lo fija en Desactivado, 50, 200, 1.000 o 5.000. Una sesión nueva
empieza con el historial vacío, pero cuando el programa termina todavía puedes leer las
paradas de la última sesión hasta que inicies la siguiente.
Los [puntos de interrupción de registro](/docs/debugging-breakpoints#recording-breakpoints) añaden paradas al historial
sin detener el programa.

## Vista de hilos

La pila de llamadas muestra un hilo cada vez, el elegido en la lista desplegable de hilos
que hay encima (**Depurar: Elegir el hilo…**, `debug.chooseThread`, la abre
desde el teclado). El interruptor **Hilos** junto a esa lista desplegable
(`debug.toggleThreadsView`) sustituye los marcos y la lista desplegable por todos los
hilos del programa. **Depurar: Hilos**
(`debug.threads`, también en **Ejecutar ▸ Depurador**) abre la ventana Depurar en esa vista.
Desactiva el interruptor para volver a ver los marcos.

Cada fila nombra un hilo y su estado: **En ejecución**, o suspendido y por qué:

- **Suspendido en un punto de interrupción**
- **Suspendido tras un paso**
- **Suspendido en una excepción**
- **En pausa**
- **Suspendido al inicio**
- **Suspendido al entrar en un método**
- **Suspendido en un acceso a un campo**

El hilo en pantalla, cuyos marcos y variables muestra la ventana Depurar, aparece en
negrita y marcado con ▶. Los hilos de mantenimiento propios de la JVM se omiten, salvo que uno
de ellos esté suspendido.

Haz clic con el botón derecho en un hilo para actuar solo sobre él:

- **Pausar hilo** (`debug.pauseSelectedThread`), en un hilo en ejecución, suspende solo ese hilo; los demás
  siguen ejecutándose. Su parada se muestra, como cualquier parada.
- **Reanudar hilo** (`debug.resumeSelectedThread`), en un hilo suspendido, reanuda solo ese hilo; los
  demás siguen suspendidos. Si era el hilo en pantalla, se muestra el siguiente hilo
  suspendido.
- **Mostrar la pila** (`debug.showSelectedThreadFrames`), en un hilo suspendido, desactiva el interruptor y muestra la
  pila de llamadas y las variables de ese hilo. Enter o un doble clic en la fila hacen lo
  mismo.
- **Terminar el hilo** (`debug.terminateSelectedThread`) termina solo ese hilo, tras una pregunta que lo nombra,
  ya que no se puede deshacer; el programa sigue sin él. Solo aparece con un depurador que puede terminar un
  hilo, como CodeLLDB, netcoredbg o el depurador de JavaScript para un worker. GDB no puede.

La lista sigue cada parada y cada Continuar, y los hilos que empiezan o terminan mientras
el programa se ejecuta la actualizan.

Con Python (debugpy), Pausar hilo y Reanudar hilo pausan o reanudan el programa
entero, no un solo hilo.

## Volcado de hilos

**Depurar: Volcado de hilos** (`debug.threadDump`, también en **Ejecutar ▸ Depurador** y en los
menús contextuales de la [vista de hilos](#threads-view) y de la pila de llamadas)
muestra todos los hilos del programa con su pila de llamadas, en una ventana propia,
como hace Get Thread Dump de IntelliJ IDEA. Los hilos aparecen a la izquierda
con su estado, primero el hilo en pantalla; la pila de llamadas del seleccionado está
a la derecha.

También funciona con un programa en ejecución: Editora lo pausa un momento, toma el
volcado y lo deja seguir, sin llevar el editor a donde estaba. Esa es la
forma de ver qué hace un programa que se ha colgado. En un programa en pausa, el volcado es
el de la parada.

- **Agrupar pilas idénticas**, activado de forma predeterminada, pone en una sola fila los hilos cuyas pilas son
  iguales, como *worker-0 y otros 19*, así que veinte workers de un pool
  esperando en el mismo sitio se leen como uno.
- El campo **Filtrar hilos y marcos** busca un hilo por su nombre o por el texto de
  un marco.
- Enter o un doble clic en un marco abre su código en su línea, aunque el
  programa haya seguido adelante: el volcado es una instantánea.
- **Copiar** (`debug.copyDump`) pone el volcado en el portapapeles como texto, con
  el formato con el que lo imprime `jstack`; **Abrir como texto** (`debug.openDumpAsText`) lo abre
  en una pestaña de solo lectura; **Tomar de nuevo** toma uno nuevo.

Un hilo que se estaba ejecutando cuando se tomó el volcado no tiene pila de llamadas, y la
ventana lo dice y sugiere Pausar y luego Tomar de nuevo. Eso ocurre con Java cuando
un punto de interrupción detiene solo su propio hilo (consulta
[Hilos en un programa Java](/docs/java#threads-in-a-java-program)). El volcado de hilos funciona
con Java, Python, Go y cualquier otro depurador que enumere hilos; las goroutines
de Go aparecen como hilos.

## Pilas en paralelo

**Depurar: Pilas en paralelo** (`debug.parallelStacks`, junto a Volcado de hilos en
**Ejecutar ▸ Depurador** y en los menús de la vista de hilos y de la pila de llamadas) dibuja la
pila de llamadas de todos los hilos como un solo árbol, como hace la ventana Parallel Stacks de Visual Studio.
Las llamadas más externas están abajo. Los hilos que pasaron por las mismas
llamadas comparten un cuadro, que indica cuántos hilos contiene, y el árbol se ramifica
donde tomaron caminos distintos, así que veinte workers esperando en el mismo sitio son un
cuadro de veinte hilos. Un marco cuyos hilos están en líneas distintas de la misma
función dice *varias líneas*.

El hilo en pantalla se resalta hasta arriba del todo, en cada cuadro por el que pasa
y en su propio marco superior. Un clic en un marco, o Enter sobre él, abre su línea.
**Copiar** (también `debug.copyDump`) pone el árbol en el portapapeles como texto
con sangría, y **Tomar de nuevo** lo vuelve a dibujar. Como con el volcado de hilos, un programa en ejecución se pausa un momento
y sigue, y los hilos que se estaban ejecutando en una parada, sin pila que dibujar,
se cuentan en una nota. Probado con Python, Java y Go.

## Desensamblado y memoria

En C, C++, Rust y Go, la tercera zona de la ventana Depurar muestra el código máquina
y la memoria del programa además de su consola, como hacen VS Code, Visual
Studio e IntelliJ. Tres interruptores en la cabecera de la zona alternan entre
**Consola** (`debug.showConsoleArea`), **Desensamblado** y **Memoria**. **Depurar: Mostrar el desensamblado**
(`debug.showDisassembly`) y **Depurar: Mostrar la memoria** (`debug.showMemory`), también
en **Ejecutar ▸ Depurador**, abren la ventana Depurar en ellas. Ambas vistas necesitan un
depurador que las ofrezca: CodeLLDB, que depura Rust, C y C++, GDB, que
depura C y C++, y Delve, que depura Go, lo hacen. Con otro depurador, la vista dice que no puede.

**Desensamblado** muestra las instrucciones de máquina en torno al marco seleccionado,
unas 120, con sus direcciones. La instrucción en la que está el marco aparece
marcada y seleccionada, y cada tramo de instrucciones lleva la etiqueta de la línea de código
de la que procede. Haz doble clic en una instrucción para abrir su línea de código. La
lista se vuelve a llenar en cada parada y cuando eliges otro marco en la pila
de llamadas.

![shelf.go en pausa en la línea 39 en un programa Go, con la vista Desensamblado de la ventana Depurar abierta junto a Variables: instrucciones de máquina como CALL main.discountFor(SB) y MOVSD_XMM X0, 0x58(SP) con sus direcciones, tramos etiquetados shelf.go:37, shelf.go:38 y shelf.go:39, y resaltada la instrucción en la que está el marco](/screenshots/docs/debug-disassembly.png "La vista Desensamblado: las instrucciones en torno a la línea detenida, cada tramo etiquetado con su línea de código.")

Mientras la lista Desensamblado tiene el teclado, **Saltar** y **Entrar**
avanzan una instrucción cada vez en lugar de una línea, como en la vista
Disassembly de VS Code. **Depurar: Pasar por encima de la instrucción**
(`debug.stepOverInstruction`) y **Depurar: Entrar en la instrucción**
(`debug.stepIntoInstruction`), en **Ejecutar ▸ Paso a paso**, lo hacen desde cualquier sitio; Entrar
en la instrucción sigue una llamada hasta la función llamada. Con un depurador que
solo avanza por líneas, lo indican en la barra de estado.

**Memoria** muestra la memoria del programa en filas de 16 bytes: la dirección, los
bytes en hexadecimal y los mismos bytes como texto. Lee 256 bytes cada vez;
los botones ◀ y ▶ (`debug.memoryPreviousPage`, `debug.memoryNextPage`) muestran
los 256 bytes anteriores o siguientes. Escribe una dirección
(`0x…`) o una expresión, como el nombre de una variable, en su campo y pulsa
Enter: una expresión muestra la memoria donde está su valor. **Ver la memoria**
(`debug.viewSelectedMemory`), en el menú contextual de una variable en Variables,
abre la vista en esa variable.
La vista indica cuándo la memoria no se puede leer o una expresión no tiene
dirección.

Para cambiar la memoria mientras el programa está en pausa, haz doble clic en una fila de la
vista Memoria, pulsa F2 o elige **Editar bytes…** en su menú contextual, y
escribe los bytes nuevos, en hexadecimal o como "texto entre comillas". Solo se escriben los bytes que
cambiaste, y la vista Memoria y Variables muestran los valores nuevos.
Esto funciona con CodeLLDB, GDB y Delve.

Cuando el depurador avisa de que la memoria cambió, por ejemplo después de que fijes el
valor de una variable, la vista Memoria vuelve a leer su página si el cambio cae
en ella.

### Puntos de interrupción de datos en una dirección

**Depurar: Añadir punto de interrupción de datos en una dirección…** (`debug.addDataBreakpointAtAddress`),
también en el menú contextual de una fila de la vista Memoria, detiene el programa cuando se escriben bytes en
una dirección, como New Data Breakpoint de Visual Studio. Pide
la dirección (a partir del primer byte de la fila seleccionada, o escrita como `0x…`) y cuántos
bytes vigilar, 4 de entrada. La lista Puntos de interrupción muestra cada uno: Enter abre la
vista Memoria en él, y Alt+D lo quita. Una dirección pertenece a una ejecución del
programa, y cambia de una ejecución a otra, así que estos duran lo que la sesión de depuración y no
se guardan. Necesitan un depurador que vigile la memoria por dirección (el
`supportsDataBreakpointBytes` de DAP), como CodeLLDB; el adaptador de depuración de GDB no
ofrece puntos de interrupción de datos, así que ahí el comando lo dice.

### Puntos de interrupción de instrucción

En la vista Desensamblado, haz clic en el margen delante de la dirección de una instrucción,
pulsa F9 o usa el menú contextual de la fila para poner un punto de interrupción en esa
instrucción de máquina. El programa se detiene ahí, y la vista Desensamblado se abre
en ella. **Editar punto de interrupción…** en la fila le da una condición y un número de pasadas,
como los que tiene un punto de interrupción de línea. La lista Puntos de interrupción también muestra los
puntos de interrupción de instrucción de la sesión: Enter abre la vista Desensamblado en uno, y
Alt+D lo quita. Una dirección pertenece a una ejecución del programa, así que los puntos de interrupción
de instrucción duran lo que la sesión de depuración. Funcionan con CodeLLDB, GDB y Delve.

## Fuentes cargadas y módulos

Mientras se ejecuta una sesión, dos listas muestran lo que el programa ha cargado. Ambas están en
**Ejecutar ▸ Depurador** y en la paleta, donde aparecen en gris cuando no hay ninguna sesión
en marcha.

**Depurar: Fuentes cargadas…** (`debug.loadedSources`), como Loaded
Scripts de VS Code, enumera los scripts y archivos de código que el programa ha cargado: primero los
archivos de tu proyecto, luego otros archivos, y luego el código que el depurador solo tiene en
memoria, como los módulos propios de Node.js (`<node_internals>/…`) y el código ejecutado
con `eval`. Escribe para filtrarla. Enter en un archivo lo abre en su pestaña, donde
los puntos de interrupción funcionan como en cualquier otro sitio. Enter en código en memoria lo abre en solo lectura, con
el texto que da el depurador, como describe [Código sin archivo](#code-without-a-file).

![La lista Depurar: Fuentes cargadas… sobre una sesión de JavaScript en pausa: primero shelf.js, marcado como carpeta del proyecto, y luego \<node_internals\>/_http_agent, _http_client, async_hooks, buffer y otros, cada uno marcado como de solo lectura, del depurador · Omitido por skipFiles](/screenshots/docs/debug-loaded-sources.png "Fuentes cargadas en una sesión de Node.js: primero el archivo del proyecto, luego los módulos propios de Node.js.")

**Depurar: Módulos…** (`debug.modules`), como la ventana Modules de Visual Studio,
enumera las bibliotecas, ensamblados o módulos que el programa ha cargado, primero tu
código. Cada fila muestra lo que el depurador dice de él: si sus símbolos están
cargados, su versión, si es tu código o está optimizado, su rango de direcciones
y su ruta. Enter o Alt+C copian la ruta del módulo.

![La lista Depurar: Módulos… sobre una sesión de C# en pausa en Checkout.cs: primero Shelf.dll con Symbols loaded. y su ruta en la carpeta bin/Debug/net10.0 del proyecto, luego System.Collections.dll, System.Console.dll, System.Linq.dll, System.Private.CoreLib.dll, System.Runtime.dll y System.Runtime.InteropServices.dll, cada uno con Symbols not found. y su ruta en el runtime compartido de .NET](/screenshots/docs/debug-modules.png "Módulos en una sesión de C#: primero el propio ensamblado del programa, con sus símbolos cargados, y luego los ensamblados de .NET que usa.")

Qué lista llena cada depurador:

| Depurador | Fuentes cargadas | Módulos |
| --- | --- | --- |
| JavaScript y TypeScript (vscode-js-debug) | sí | no |
| Rust, C y C++ (CodeLLDB) | no | sí, con el estado de los símbolos |
| C# (netcoredbg) | no | sí |
| Python (debugpy) | no | los módulos cuyo código se ha ejecutado bajo el depurador, como tu script como `__main__`; no todos los import |
| Java, Go | no | no |

Cuando el depurador no llena una lista, como los de Java y Go, que no llenan ninguna, el
comando lo indica en la barra de estado. Las listas siguen al programa mientras
se ejecuta: una fuente o un módulo que descarga desaparece de ellas.

## Código sin archivo

Cuando un programa JavaScript o TypeScript se detiene o entra paso a paso en código que el
depurador solo tiene en memoria, como el código ejecutado con `eval`, ese código se abre en una pestaña de solo lectura, con el nombre que le da el depurador
(como `<eval>/VM46947589`), con la línea actual marcada, como lo muestra VS Code. La pestaña se abre una vez por
sesión; una parada posterior en el mismo código la trae al frente. La pila de llamadas
muestra esos marcos como cualquier otro, y al hacer clic en uno se abre su código.

![Una pestaña de solo lectura llamada \<eval\>/VM46947589 con las cinco líneas de una función report, la línea 3 debugger; marcada como línea actual, y la ventana Depurar con la pila de llamadas global.report:3, VM46947589 encima de \<anonymous\>:26, shelf.js](/screenshots/docs/debug-eval-source.png "Código ejecutado con eval, mostrado en solo lectura donde se detuvo.")

En esa pestaña se pueden poner puntos de interrupción. Duran solo esa sesión de depuración:
no se guardan, y desaparecen cuando termina la sesión, porque el código solo existe
en esa ejecución del programa.

Una pausa mientras el programa espera dentro del código propio de Node.js, en un temporizador por
ejemplo, sigue mostrando tu propia línea, no las entrañas de Node.js. El depurador de Python
deja fuera de la pila de llamadas el código ejecutado con `exec` de forma predeterminada, así que en la práctica
esto es para JavaScript y TypeScript. Una parada anterior en ese código, vista en el
[historial de depuración](#debug-history), sigue diciendo que no hay código fuente.

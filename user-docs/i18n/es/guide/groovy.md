---
title: Groovy
description: "El servidor de lenguaje de Groovy, ejecutar scripts de Groovy, las pruebas de Groovy y Spock, y la depuración de Groovy."
source: 82061bb00516
---

Groovy obtiene la inteligencia de código de `gls`, ejecuta scripts y clases desde el margen, y depura con el depurador de Java.

![shelf.groovy en el editor con un marcador de ejecución en la línea 1, la lista de artículos, y la ventana de herramientas Estructura listando los métodos checkout y parseQuantity con sus tipos de retorno](/screenshots/docs/lang-groovy.png "Un script de Groovy y su esquema en la ventana de herramientas Estructura.")

## Servidor de lenguaje

El servidor de Groovy es `gls`, del proyecto gvy. Instálalo desde su tarjeta de Ajustes → LSP, desde el aviso
de un archivo `.groovy`, o con **Instalar: Servidor de lenguaje…**. No tiene comando hasta
que se instala. El instalador fija su comando en `java -jar` con el
jar descargado, y Editora lo ejecuta con el JDK elegido para Maven, Gradle y
Ejecutar, no con el primer `java` de tu `PATH`.

Informa de los errores del compilador de Groovy, y ofrece autocompletado, información al pasar el ratón, ir a la
definición, referencias, cambio de nombre, el esquema y formato. Las reglas de estilo de
CodeNarc están desactivadas: señalan casi cada línea de Groovy corriente.

Al arrancar, el servidor resuelve las dependencias de una compilación de Gradle o Maven,
lo que ejecuta la compilación. En una carpeta en la que no has confiado, una compilación ahí lo hace
esperar hasta que confíes en la carpeta (consulta
[Servidores que cargan la compilación de un proyecto](/docs/lsp#servers-that-load-a-projects-build));
un script suelto o un `Jenkinsfile` sin compilación al lado arranca como siempre.

Un `Jenkinsfile` en la raíz de un proyecto hace que [Doctor](/docs/doctor)
espere el servidor de Groovy, igual que un archivo `.groovy` abierto. Un `build.gradle` por sí solo
no, porque la mayoría de los proyectos Gradle con un script de compilación de Groovy son proyectos
Java.

## Ejecutar

<a id="running-groovy-scripts"></a>Un archivo de Groovy se ejecuta con `groovy` sobre el JDK elegido en Ajustes para compilaciones y
ejecuciones (el que usan Maven, Gradle y Java), que Editora pasa como
`JAVA_HOME`. Editora encuentra `groovy` a través de `GROOVY_HOME`, después en tu `PATH`,
y después en SDKMAN. Cuando ninguno lo tiene, Ejecutar dice que Groovy no está instalado en lugar
de arrancar nada. Un script de compilación de Gradle (`build.gradle`) y un
`Jenkinsfile` también son Groovy, pero no reciben ▶: nadie los ejecuta como
programa.

## Pruebas

En un proyecto Maven o Gradle, un archivo de pruebas de Groovy recibe un ▶ en el margen en cada
prueba y en su clase, y **Ejecutar prueba en el cursor** (`test.runAtCaret`) ejecuta la
prueba en la que está el cursor, o la clase entera cuando el cursor está entre pruebas:

- Pruebas **JUnit**: un método `void` o `def` marcado con `@Test` (o
  `@ParameterizedTest`, `@RepeatedTest`, `@TestFactory`, `@TestTemplate`).
- Especificaciones de **Spock**: una clase que extiende `Specification`. Cada método
  de característica, como `def "adds a book"()`, es una prueba, sin anotación.

Ejecutar prueba en el cursor y Depurar prueba en el cursor necesitan un proyecto Maven o Gradle, igual que
los iconos ▶ del margen. La prueba se ejecuta a través de la tarea de pruebas de la compilación (el
`-Dtest=` de Maven, el `--tests` de Gradle), y sus resultados llenan
[Resultados de pruebas](/docs/test-runner). **Depurar prueba en el cursor**
(`test.debugAtCaret`) arranca la JVM de pruebas suspendida y le conecta el depurador,
como en una [prueba de Java](/docs/test-runner).

## Depuración

Groovy se depura con un depurador integrado en Editora, así que no hay nada que
instalar. Depurar en un archivo de Groovy lo ejecuta como [lo hace Ejecutar](#running), y
Depurar en una configuración de ejecución Script de Groovy usa el script, los
argumentos, la carpeta, el entorno, el JDK y los argumentos de la JVM de esa configuración.

- Los **puntos de interrupción** funcionan en scripts, clases y closures.
- El **paso a paso** va de línea en línea por tu código y pasa por encima del propio
  runtime de Groovy, que se interpone entre casi cada par de llamadas que hace un script.
- **Variables** muestra las variables locales del marco, `this`, y los campos de cualquier objeto o
  los elementos de un array. El marco de una closure lleva el nombre del método en el que
  está, como `Report.run { closure }`.
- **La información al pasar el ratón y las inspecciones** leen una variable o una ruta de campos como `order.total`.
  Nunca llaman a un método, así que mirar no puede cambiar el programa.
- **Excepciones**: una excepción que sale de tu código sin capturar se detiene donde se
  lanzó. Esto está activado por defecto para Groovy; **Detener en excepciones capturadas** también
  se detiene en las excepciones que captura tu propio código. Las excepciones que Groovy lanza y captura dentro
  de su runtime nunca se detienen.

Aún no se admiten: condiciones, números de pasadas y mensajes de registro en un punto de interrupción (ese
punto de interrupción aparece hueco y lo dice), evaluar expresiones o llamadas a métodos,
el reemplazo de código en caliente, ni depurar en un host remoto o en un contenedor.

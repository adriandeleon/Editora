---
title: Scala
description: "Metals, ejecutar programas y scripts de Scala, y la depuración de Scala."
source: 07d72af1515b
---

Scala obtiene la inteligencia de código de Metals, ejecuta programas y scripts `.sc` desde el margen, y depura a través de Metals.

![Shelf.test.scala en el editor, una suite de munit cuyas pruebas hacen el checkout de la estantería, y la ventana de herramientas Estructura listando ShelfSuite y las llamadas Shelf, Pricing y Restock dentro de sus pruebas](/screenshots/docs/lang-scala.png "Una suite de munit en Scala y su esquema en la ventana de herramientas Estructura.")

## Servidor de lenguaje

El servidor de Scala es [Metals](https://scalameta.org/metals/) 1.6.9. Instálalo
desde su tarjeta de Ajustes → LSP, desde el aviso de un archivo `.scala`, o con **Instalar:
Servidor de lenguaje…**. No tiene comando hasta que se instala: el instalador
lo fija en `java` con las opciones de la JVM de Metals y los jars descargados, y Editora
lo ejecuta con el JDK elegido para Maven, Gradle y Ejecutar, no con el primer `java`
de tu `PATH`.

Metals trabaja con la compilación que encuentra en la raíz del espacio de trabajo: una compilación de sbt
(`build.sbt`), una compilación de Mill (`build.mill`, o un `build.sc` de Mill 0.x), un proyecto de Scala
CLI (`project.scala`), una compilación ya exportada por BSP (`.bsp/`), o una
compilación de Gradle o Maven. La primera vez que ve una pregunta si quieres **importar
la compilación**; la pregunta aparece como un diálogo, y el editor sigue siendo usable mientras
está abierto. Cualquier pregunta con botones de un servidor recibe el mismo diálogo. Una importación ejecuta la herramienta de compilación y compila el proyecto, lo que tarda
un minuto o más la primera vez. Metals muestra su progreso en la barra de estado.
En una carpeta en la que no has confiado, Metals espera hasta que confíes en ella (consulta
[Servidores que cargan la compilación de un proyecto](/docs/lsp#servers-that-load-a-projects-build)).

Informa de los errores del compilador, y ofrece autocompletado, información al pasar el ratón, ir a la definición,
referencias, cambio de nombre, el esquema y formato (con un `.scalafmt.conf`). Cuando
Metals pide un valor o una elección propios, se abre un campo de texto o un selector.

Un `build.sbt`, `build.mill`, `build.sc` o `project.scala` en la raíz de un proyecto
hace que [Doctor](/docs/doctor) espere Metals.

## Ejecutar

<a id="running-scala-files"></a>Cómo se ejecuta un archivo de Scala depende de la compilación a la que pertenece:

- Un archivo de una compilación de **sbt** (con un `build.sbt` por encima) ejecuta su clase principal
  a través de sbt, en la consola de sbt de la [ventana Salida](/docs/build-tools):
  `sbt "runMain demo.hello"` con tus argumentos, desde la raíz de la compilación (la
  carpeta más alta con un `build.sbt`).
- Un archivo de una compilación de **Mill** se ejecuta a través de Mill de la misma manera:
  `./mill app.runMain demo.hello`, donde `app` es el módulo cuya carpeta `src`
  contiene el archivo. Se usa el propio lanzador `./mill` del proyecto cuando tiene uno.
- Un archivo de una compilación de **Gradle** o **Maven** se ejecuta desde la ventana de herramientas
  de esa compilación; Ejecutar lo dice en lugar de ejecutar el archivo por sí solo.
- Cualquier otro archivo, y un script `.sc`, se ejecuta con **Scala CLI**:
  `scala-cli run Main.scala -- args`. En un proyecto de Scala CLI (una carpeta con
  `project.scala`), se ejecuta la carpeta entera, con la clase principal del archivo. Scala
  CLI lee las directivas `//> using` para las dependencias y la versión de Scala.

sbt y Mill compilan y ejecutan el propio código Scala de la compilación (`build.sbt` y
`project/`, `build.mill` o `build.sc`), y Scala CLI, cuando recibe una carpeta de proyecto,
ejecuta las macros y los plugins del compilador de todas las fuentes que hay ahí. Por eso la primera ejecución en
una carpeta en la que no has confiado te pide
[confiar en la carpeta](/docs/trusted-folders), como hacen las
[herramientas de compilación](/docs/build-tools), y lo mismo hace Depurar; si lo rechazas no se ejecuta nada.
Un archivo que Scala CLI ejecuta por sí solo se ejecuta sin preguntar.

Scala CLI se ejecuta sobre el JDK elegido en Ajustes para compilaciones y ejecuciones, que Editora
pasa como `JAVA_HOME`. Editora lo encuentra como `scala-cli` en tu `PATH`, después como
`scala` (el comando `scala` es Scala CLI desde Scala 3.5), y después como el
`scalacli` y el `scala` de SDKMAN. Cuando no hay ninguno, Ejecutar dice que Scala CLI no está instalado
en lugar de arrancar nada. La primera ejecución de una versión de Scala descarga su
compilador, así que tarda más.

## Pruebas

Las pruebas de Scala se ejecutan con la propia tarea de pruebas de la compilación desde su
[ventana de tareas](/docs/build-tools): `test` en sbt, `__.test` en Mill, `test` en
Scala CLI. Su salida se queda en la consola Salida, porque la ventana
[Resultados de pruebas](/docs/test-runner) aún no la lee, y un
archivo de pruebas de Scala no tiene ▶ por prueba.

## Depuración

Un archivo de una compilación de sbt, Mill, Gradle o Maven lo depura
[Metals](#language-server), que ha importado la compilación: Depurar pide a Metals que
compile el objetivo de compilación del archivo y arranque su adaptador de depuración, que ejecuta el
programa con el classpath de la compilación. Metals tiene que estar instalado, en ejecución para el
archivo y haber terminado de importar la compilación; si no, Depurar lo dice. La primera sesión
espera a la compilación.

Un script `.sc`, un archivo fuera de cualquier compilación y un proyecto de Scala CLI se depuran
con un depurador integrado en Editora, así que no hay nada que instalar: el programa
se ejecuta con Scala CLI como lo ejecuta Ejecutar, con el agente del depurador pasado como un
`--java-opt`. Los puntos de interrupción se enlazan por nombre de archivo, porque el paquete de un archivo de Scala
no tiene por qué coincidir con su carpeta. El paso a paso se salta la biblioteca estándar
(`scala.runtime`, las colecciones, `Predef`). El marco de una lambda se lee
`Main { lambda }`, el de una definición de nivel superior `Main.greet`, y los métodos
de un objeto `Util.twice`. Las variables locales, `this` y los campos se muestran sin ejecutar ningún
código en el programa. Los puntos de interrupción condicionales y los logpoints aún no se admiten
ahí.

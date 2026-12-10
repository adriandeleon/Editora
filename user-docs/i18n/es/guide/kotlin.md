---
title: Kotlin
description: "El servidor de lenguaje de Kotlin de JetBrains, ejecutar archivos y scripts de Kotlin, las pruebas de Kotlin y la depuración de Kotlin."
source: 7e017d9531c0
---

Kotlin obtiene la inteligencia de código del Kotlin LSP de JetBrains, ejecuta archivos `.kt` y scripts `.kts` desde el margen, y depura con el depurador de Java.

![ShelfTest.kt en el editor con marcadores de ejecución en el margen junto a la clase de prueba y a cada método de prueba, y la ventana de herramientas Estructura listando las pruebas por sus nombres entre comillas invertidas](/screenshots/docs/lang-kotlin.png "Una clase de pruebas JUnit 5 en Kotlin: cada prueba tiene su propio marcador de ejecución.")

## Servidor de lenguaje

El servidor de Kotlin es el Kotlin LSP de JetBrains. Instálalo desde su tarjeta de Ajustes → LSP,
desde el aviso de un archivo `.kt`, o con **Instalar: Servidor de lenguaje…**; Editora dice
cuánto ocupa la descarga y espera tu respuesta. El instalador fija el comando del
servidor en el lanzador descargado. Si se deja en blanco, el comando es
`kotlin-lsp --stdio`, el nombre que le da el `kotlin-lsp` de Homebrew. Un comando que
fijes tú mismo se conserva, así que el `kotlin-language-server` de fwcd sigue funcionando ahí.

El servidor importa la compilación de Gradle o Maven del proyecto, así que su raíz es la
carpeta con `settings.gradle.kts` (o `settings.gradle`) o, si no, el
`build.gradle.kts`, `build.gradle` o `pom.xml` más cercano: todos los módulos de una compilación de varios módulos
comparten un servidor. En una carpeta en la que no has confiado, el servidor espera
hasta que confíes en ella, porque la importación ejecuta la compilación (consulta
[Servidores que cargan la compilación de un proyecto](/docs/lsp#servers-that-load-a-projects-build)).
Cuando termina la importación (unos segundos para un proyecto
pequeño, más la primera vez que Gradle descarga sus plugins) informa de los
errores y advertencias del compilador y ofrece autocompletado, información al pasar el ratón, ir a la definición,
referencias, cambio de nombre, el esquema, formato y acciones de código.

El servidor está en fase alfa. Revisa los archivos `.kt` de las carpetas de fuentes
de la compilación; un script `.kts`, `build.gradle.kts` y un archivo `.kt` fuera de una compilación
no reciben de él diagnósticos ni información al pasar el ratón. Una carpeta sin archivo de compilación no se
importa en absoluto.

## Ejecutar

<a id="running-kotlin-files"></a>Kotlin se ejecuta con el compilador de Kotlin, `kotlinc`, sobre el JDK elegido en Ajustes
para compilaciones y ejecuciones (el que usan Maven, Gradle y Java). Editora encuentra
`kotlinc` a través de `KOTLIN_HOME`, después en tu `PATH`, y después en SDKMAN (`sdk install kotlin`). Cuando ninguno lo tiene, Ejecutar dice que Kotlin no está instalado en lugar de
arrancar nada. Solo se usa `kotlinc`: el comando del nuevo toolchain de Kotlin de JetBrains
también se llama `kotlin` y no es el compilador.

- Un **script** (`.kts`, `.main.kts`) se ejecuta con `kotlinc -script`, desde el principio.
- Un **programa** (un archivo `.kt` con un `fun main` de nivel superior) se compila primero,
  junto con la biblioteca estándar de Kotlin, en un jar que Editora guarda
  en su carpeta de configuración, y después se ejecuta con `java -jar`. La compilación aparece en la
  ventana Ejecutar, y Detener la termina. Volver a ejecutar el archivo sin cambiarlo
  se salta la compilación; tras una edición el archivo se vuelve a compilar y el jar antiguo
  se borra. El archivo se compila por sí solo, así que un archivo `.kt` que usa otros
  archivos de un proyecto Gradle se ejecuta en su lugar a través de la herramienta de compilación.

Un script de compilación de Gradle (`build.gradle.kts`, `settings.gradle.kts`) no recibe ▶. Un
programa de Kotlin en una [carpeta remota](/docs/remote) no se compila desde aquí;
un script de Kotlin ahí se ejecuta en su host.

## Pruebas

En un proyecto Maven o Gradle, un archivo de pruebas de Kotlin recibe un ▶ en el margen en cada
prueba y en su clase, y **Ejecutar prueba en el cursor** (`test.runAtCaret`) ejecuta la
prueba en la que está el cursor, o la clase entera cuando el cursor está entre pruebas:

- Pruebas **JUnit**: una función marcada con `@Test` (o `@ParameterizedTest`,
  `@RepeatedTest`, `@TestFactory`, `@TestTemplate`), también con un nombre entre comillas invertidas
  como ``fun `adds a book`()``.
- Specs de **Kotest**: una clase que extiende `StringSpec`, `FunSpec`,
  `DescribeSpec`, `ShouldSpec`, `BehaviorSpec`, `WordSpec`, `FreeSpec`,
  `FeatureSpec`, `ExpectSpec` o `AnnotationSpec`. Una spec de Kotest se ejecuta
  entera: sus pruebas son cadenas, no funciones, así que no se puede ejecutar una sola
  por separado (las funciones `@Test` de un `AnnotationSpec` sí).

Ejecutar prueba en el cursor y Depurar prueba en el cursor necesitan un proyecto Maven o Gradle, igual que
los iconos ▶ del margen. La prueba se ejecuta a través de la tarea de pruebas de la compilación (el
`-Dtest=` de Maven, el `--tests` de Gradle), y sus resultados llenan
[Resultados de pruebas](/docs/test-runner). **Depurar prueba en el cursor**
(`test.debugAtCaret`) arranca la JVM de pruebas suspendida y le conecta el depurador,
como en una [prueba de Java](/docs/test-runner).

## Depuración

Kotlin se depura con un depurador integrado en Editora, así que no hay nada que
instalar aparte del compilador de Kotlin. Depurar en un archivo de Kotlin lo ejecuta como
[lo hace Ejecutar](#running), compilando primero un programa, y Depurar en una configuración
de ejecución de Kotlin usa el archivo, los argumentos, la carpeta, el entorno, el
JDK y los argumentos de la JVM de esa configuración.

- Los **puntos de interrupción** funcionan en programas, scripts y lambdas, esté o no el
  archivo en una carpeta con el nombre de su paquete.
- Los **marcos** se nombran como los nombra Kotlin: `Hello.main` para una función de nivel superior
  en `Hello.kt`, y `Hello.main { lambda }` para una lambda dentro de ella.
- El **paso a paso** va de línea en línea por tu código y pasa por encima de la biblioteca
  estándar de Kotlin y de la maquinaria de las corrutinas.
- **Variables** muestra las variables locales del marco, `this`, y los campos de cualquier objeto o
  los elementos de un array. **La información al pasar el ratón y las inspecciones** leen una variable o una ruta
  de campos; nunca llaman a un método.
- **Excepciones**: una excepción que sale de tu código sin capturar se detiene donde se
  lanza, activado por defecto; **Detener en excepciones capturadas** también se detiene en
  las excepciones que captura tu código.

Para un proyecto Gradle, abre un archivo de Kotlin y usa
[Depurar con la herramienta de compilación](/docs/java#debug-via-the-build-tool): Gradle arranca la aplicación en
una JVM suspendida y el depurador de Kotlin de Editora se conecta a ella, así que los puntos de interrupción de los
archivos `.kt` se enlazan. **Depurar: Conectar a un programa en ejecución…** (`debug.attach`) desde un archivo de Kotlin se conecta de la misma
manera a cualquier JVM que espere a un depurador.

Aún no se admiten: condiciones, números de pasadas y mensajes de registro en un punto de interrupción (ese
punto de interrupción aparece hueco y lo dice), evaluar expresiones o llamadas a métodos,
el reemplazo de código en caliente, ni depurar en un host remoto o en un contenedor.

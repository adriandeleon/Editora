---
title: Clojure
description: "clojure-lsp, ejecutar archivos de Clojure con la Clojure CLI, Leiningen o Babashka, y la depuración de Clojure."
source: bbd802d6db58
---

Clojure obtiene la inteligencia de código de `clojure-lsp`, ejecuta archivos con la Clojure CLI, Leiningen o Babashka, y depura con el depurador de Java.

![src/shelf/core.clj en el editor con un marcador de ejecución en la forma ns, y la ventana de herramientas Estructura listando el espacio de nombres shelf.core, items, checkout y parse-quantity con sus vectores de argumentos](/screenshots/docs/lang-clojure.png "Un espacio de nombres de Clojure y su esquema en la ventana de herramientas Estructura.")

## Servidor de lenguaje

El servidor de Clojure es clojure-lsp. Editora usa el `clojure-lsp` de tu `PATH`,
o instala su propia copia desde la tarjeta del servidor en Ajustes → LSP, desde el aviso de un
archivo de Clojure, o con **Instalar: Servidor de lenguaje…**. La instalación es la compilación nativa
para tu plataforma (Linux y macOS en x64 y arm64, Windows en x64), fijada a
una versión y comprobada contra su SHA-256.

Sirve archivos `.clj`, `.cljs`, `.cljc` y `.edn` con los diagnósticos de clj-kondo,
autocompletado, información al pasar el ratón, ir a la definición, referencias, cambio de nombre, acciones de código, el
esquema y formato. Para resolver las dependencias del proyecto pide a la propia herramienta
del proyecto el classpath (`clojure -Spath`, `lein classpath`,
`bb print-deps` o `npx shadow-cljs classpath`), que encuentra en el mismo
`PATH` que Editora da a todos los servidores de lenguaje. Sin esa herramienta sigue funcionando con
los propios archivos del proyecto. En una carpeta en la que no has confiado, un `project.clj`,
`build.boot`, `shadow-cljs.edn` o `.lsp/config.edn` hace que el servidor espere hasta que confíes en ella
(consulta [Servidores que cargan la compilación de un proyecto](/docs/lsp#servers-that-load-a-projects-build)).

Se ejecuta un servidor por raíz de proyecto: la carpeta con un `deps.edn`, `project.clj`,
`bb.edn`, `shadow-cljs.edn` o `build.boot` o, si no, el repositorio. Cualquiera de esos
archivos en la raíz de un proyecto también hace que [Doctor](/docs/doctor)
espere el servidor de Clojure.

## Ejecutar

<a id="running-clojure-files"></a>Un archivo de Clojure se ejecuta con una de tres herramientas, elegida a partir del archivo y de su
proyecto, la carpeta más cercana por encima de él con un `deps.edn`, `project.clj` o
`bb.edn`:

| El archivo | Se ejecuta como |
| --- | --- |
| un espacio de nombres con `-main` en un proyecto `deps.edn` | `clojure -M -m my-app.core`, en la carpeta del proyecto |
| un espacio de nombres con `-main` en un proyecto `project.clj` | `lein run -m my-app.core`, en la carpeta del proyecto |
| un espacio de nombres con `-main` sin proyecto | `clojure -M -m hello`, con la carpeta del archivo en el classpath |
| cualquier otro archivo `.clj` o `.cljc` | un script: `clojure -M <file>` (o `lein run -m clojure.main <file>`) |
| un archivo `.bb`, un script `#!/usr/bin/env bb`, o cualquier archivo de un proyecto con solo un `bb.edn` | `bb <file>` |

Un espacio de nombres se ejecuta a través de `-m` solo cuando su nombre coincide con su ruta, como
`my-app.core` en `src/my_app/core.clj`, para que la herramienta pueda encontrarlo en el
classpath. Un espacio de nombres fuera de `src` se añade a él para la ejecución. Un proyecto con
un `deps.edn` y un `project.clj` a la vez se ejecuta con la Clojure CLI.

Una ejecución en una carpeta de proyecto carga el propio archivo del proyecto, que puede ejecutar código
propio: Leiningen evalúa `project.clj` y sus plugins, un alias de `deps.edn`
puede añadir opciones de la JVM como un `-javaagent`, y Babashka lee `bb.edn`. Por eso
Ejecutar y Depurar en un archivo de un proyecto así te piden primero
[confiar en la carpeta](/docs/trusted-folders), como hace la
[ventana de tareas](/docs/build-tools#clojure) de la herramienta; si lo rechazas no se ejecuta nada, y
Volver a ejecutar vuelve a preguntar si has revocado la confianza desde entonces. Un archivo sin proyecto se ejecuta
sin preguntar.

La Clojure CLI y Leiningen se ejecutan sobre el JDK elegido en Ajustes para compilaciones y
ejecuciones. Desde Clojure 1.10.1 la CLI escribe la traza de pila de una excepción no capturada
en un archivo temporal y solo imprime un resumen; Ejecutar fija
`clojure.main.report=stderr`, así que el informe completo está en la consola de ejecución y sus
marcos son enlaces.

Editora encuentra `clojure`, `lein` y `bb` en tu `PATH`. Cuando falta el que necesita un archivo,
Ejecutar lo dice en lugar de arrancar nada. En Windows la
Clojure CLI se usa mejor bajo WSL; consulta
[Ejecutar en un contenedor o en WSL](/docs/run-debug#running-in-a-container-or-wsl).

El comando `clojure` del paquete `clojure` de Debian y Ubuntu (y del
de Fedora) no es la Clojure CLI: solo arranca `clojure.main`, sin `-M`,
sin bibliotecas de `deps.edn` y sin alias. Cuando ese es el `clojure` de tu
`PATH`, Ejecutar y Depurar arrancan el archivo con `java` usando el jar de Clojure de ese paquete
y `clojure.main` en su lugar (`java -cp <jar>:src clojure.main -m my-app.core`),
y la barra de estado lo dice. Un proyecto `deps.edn` que lista bibliotecas no puede
ejecutarse así, y Ejecutar dice qué instalar. Doctor señala un `clojure` así en
Herramientas de compilación. Para obtener la CLI de verdad, sigue
[Install Clojure](https://clojure.org/guides/install_clojure).

## Pruebas

Las pruebas de Clojure se ejecutan desde la [ventana de la Clojure CLI, Leiningen o
Babashka](/docs/build-tools#clojure), como el alias `-M:test` o `lein test`.
Su salida se queda en la consola Salida, porque la ventana
[Resultados de pruebas](/docs/test-runner) no lee la salida de los ejecutores de
pruebas de Clojure, y un archivo de pruebas de Clojure no tiene ▶ por prueba.

## Depuración

Clojure se depura con el mismo depurador integrado que Groovy, sin nada que
instalar. Depurar en un archivo de Clojure lo ejecuta como [lo hace Ejecutar](#running), con
la Clojure CLI o Leiningen, y Depurar en una configuración de ejecución Script de Clojure
usa el archivo, los argumentos, la carpeta, el entorno, el JDK y los argumentos de la JVM
de esa configuración.

- Los **puntos de interrupción** funcionan en las funciones de un espacio de nombres y en las formas
  de nivel superior de un script. Clojure compila `src/my_app/core.clj` en clases que nombran
  `core.clj` como su fuente, que es como las encuentra un punto de interrupción.
- El **paso a paso** va de línea en línea por tu código y pasa por encima del runtime
  de Clojure y de `clojure.core`.
- Los **marcos** se nombran como Clojure nombra la función, como
  `my-app.core/greet` (no la clase `my_app.core$greet`).
- **Variables** muestra las variables locales de un marco, que se mantienen vivas durante toda la función en
  una sesión (`clojure.compiler.disable-locals-clearing`), así que una variable local se sigue leyendo
  después de su último uso. Un valor se muestra como su clase, como `PersistentVector`;
  despliégalo para ver sus campos. No se llama a nada del programa para mostrarlo.
- **Excepciones**: una excepción que sale de tu código sin capturar se detiene donde se
  lanzó, activado por defecto como en Groovy.

Los scripts de Babashka no se pueden depurar: `bb` es un programa nativo, sin una JVM a la
que conectar el depurador. Depurar lo dice y no ejecuta nada; ejecuta el script, o
depura el mismo código con la Clojure CLI.

El depurador ve las clases en las que se compilaron tus archivos cuando el programa
las cargó. Una función que redefines desde un REPL se vuelve a compilar en una nueva
clase, así que un punto de interrupción puesto antes de la redefinición no se detiene en ella, y
el código evaluado en un REPL no tiene archivo en el que detenerse. Las condiciones y los mensajes de
registro de los puntos de interrupción, evaluar expresiones y depurar en un host remoto aún no
se admiten, como en Groovy.

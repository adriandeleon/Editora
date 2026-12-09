---
title: Ejecutar programas
description: "Ejecuta archivos desde el margen, ejecuta la clase principal de un proyecto y guarda configuraciones de ejecución, en local, en un host remoto o en un contenedor."
source: 831d3358d5ac
---

Esta página trata de ejecutar programas y guardar configuraciones de ejecución. Los puntos de interrupción,
la ejecución paso a paso y la ventana Depurar están en [Depuración](/docs/debugging), y lo que es
propio de un lenguaje está en su página, en **Lenguajes** en la barra lateral.

## Ejecutar archivos

Puedes ejecutar programas Java de un solo archivo, scripts de Python, Node.js, Deno y shell,
archivos de Groovy, Kotlin, Clojure, Scala, PHP, Ruby, Elixir, PowerShell y Dart,
y programas de C, C++, Go y Rust, incluso con los
[servicios de lenguaje](/docs/lsp) desactivados. Aparece un ▶ verde en el margen de un
archivo ejecutable:

- un **archivo fuente compacto de Java** (JEP 512, un `.java` con un
  `void main` de nivel superior) o un archivo Java sin extensión con un shebang
  `java --source 25+`,
- un **programa Java de un solo archivo**: un `.java` fuera de un proyecto Maven o Gradle
  cuya primera clase tiene un `static void main(String[] args)`. El ▶ está en ese
  `main`, y Ejecutar archivo ejecuta el archivo con el lanzador de código fuente
  (`java Hello.java`), que primero lo compila en memoria. Un main `public` se ejecuta
  con JDK 11 o posterior; uno que no es `public` necesita JDK 25. El lanzador ejecuta
  la primera clase del archivo, así que un `main` en una clase posterior no tiene ▶. En un
  proyecto Maven o Gradle, el `main` de una clase se ejecuta en cambio a través de la compilación, desde
  su propio ▶ (consulta [Ejecutar la clase principal de un proyecto](#running-a-projects-main-class)),
- un script de **Python** (el ▶ está en la guarda `if __name__ == "__main__"`,
  escrita en cualquier orden, con cualquier tipo de comillas o entre paréntesis; consulta
  [Scripts de Python](/docs/python#running)),
- un archivo de **JavaScript o TypeScript** (`.js`, `.mjs`, `.cjs`, `.ts`, `.mts`,
  `.cts`) o un script cuyo shebang indica `node` (consulta
  [Scripts de Node.js](/docs/javascript-typescript#running)). En un
  proyecto **Deno** (la carpeta más cercana por encima del archivo con un `deno.json` o
  `deno.jsonc`), el archivo se ejecuta con `deno run --allow-all` desde esa carpeta,
  y un archivo de pruebas con `deno test`,
- un script de **shell**: `.sh`, `.bash`, `.zsh`, `.ksh` y los demás tipos de
  shell, o un archivo cuyo shebang indica un shell (consulta
  [Scripts de shell](/docs/shell#running)). Los archivos de inicio que un shell lee en lugar
  de ejecutar, como `.bashrc`, `.profile`, `.zshrc`, `.bash_logout`,
  `.xinitrc` y `.envrc`, no tienen ▶.
- un script o una clase de **Groovy** (`.groovy`): el ▶ está en su
  `static void main` cuando lo tiene, si no en la primera línea. Consulta
  [Scripts de Groovy](/docs/groovy#running).
- un script de **Kotlin** (`.kts`, `.main.kts`), con el ▶ en su primera línea, o un
  archivo `.kt` con un `fun main` de nivel superior, con el ▶ en esa línea. Consulta
  [Archivos de Kotlin](/docs/kotlin#running).
- un archivo de **Clojure** (`.clj`, `.cljc`, `.bb`, o un script con un shebang de `clojure` o
  `bb`): el ▶ está en su `(defn -main` cuando lo tiene, si no en la
  primera línea. Los archivos EDN (`deps.edn` y similares), `project.clj` y
  ClojureScript (`.cljs`) no tienen ▶. Consulta [Archivos de Clojure](/docs/clojure#running).
- un programa de **Scala**: el ▶ está en un `@main def`, un `object … extends App`
  o el `def main(args: Array[String])` de un objeto, y en la primera línea de un
  script `.sc`. Una definición de compilación (`build.sbt`, `build.mill`, `build.sc`) no tiene
  ninguno. Consulta [Archivos de Scala](/docs/scala#running).
- un script de **PHP** con código propio, el `index.php` de una aplicación web, el
  `artisan` de Laravel (el ▶ en la primera línea), o un archivo de pruebas de PHPUnit (el ▶ en su
  clase). Un archivo que solo tiene clases no tiene ninguno. Consulta [Archivos de PHP](/docs/php#running).
- un script de **Ruby**, un archivo de RSpec o Minitest, o el punto de entrada de una aplicación Rails o Rack,
  como `config.ru`. Un archivo que solo tiene clases, módulos y métodos no tiene ninguno.
  Consulta [Archivos de Ruby](/docs/ruby#running).
- un archivo de pruebas de **Elixir** (`…_test.exs`, el ▶ en su `defmodule`) o un script
  (`.exs`, el ▶ en su primera línea): `mix test` o `mix run` en un proyecto Mix,
  `elixir file` fuera de uno. Un módulo (`.ex`) no tiene ▶. Consulta
  [Elixir](/docs/elixir#running).
- un script de **PowerShell** (`.ps1`), el ▶ en su primera línea, que se ejecuta con `pwsh`.
  Un módulo (`.psm1`) o un archivo de datos (`.psd1`) no tiene ninguno. Consulta
  [PowerShell](/docs/powershell#running).
- un programa de **C, C++, Go o Rust**: un archivo de C o C++ suelto, o uno de un proyecto CMake o
  Make, con un `main`; un archivo de Go de `package main` (o un archivo de pruebas de Go);
  un archivo de Rust de un paquete de Cargo con un `main`. Ejecutar archivo lo compila como
  lo hace [Depurar archivo](/docs/debugging#start-debugging) (`cc -g -O0` para un archivo de C suelto, la
  compilación propia del proyecto en los demás casos) y ejecuta el programa en la consola Ejecutar, con
  su salida y su código de salida.
- un archivo de **Dart** con un `main` de nivel superior, que se ejecuta con `dart run`, o con
  `flutter run` en una aplicación Flutter. Consulta [Dart](/docs/dart#running).

Haz clic en el ▶, usa *Ejecutar archivo* en el menú contextual, o pulsa la tecla de **Ejecutar archivo**
(`file.run`: `C-c r` en Emacs, Ctrl+Shift+B en VS Code). La salida
llega a la ventana de herramientas **Ejecutar** (`M-9`), que acepta **stdin**, así que
los programas de consola funcionan. Haz doble clic en una **línea de una traza de pila** para saltar al
archivo y la línea: marcos de la JVM de código Java, Kotlin, Groovy, Scala y Clojure
(y los propios de Clojure, `at my-app.core/f (core.clj:4)`), marcos de Python y de Node, y
errores de shell como `deploy.sh: line 12: …`. Un marco de Node o un error de `tsc` se abre
también en su columna, incluso para la ruta `file://` de un módulo ES y una ruta con espacios.
En Python eso cubre los marcos de traceback de cualquier archivo (también un script sin extensión
`.py`), las ubicaciones `app.py:12:` en los avisos y en la salida de pytest, mypy o Ruff,
y las líneas `> app.py(12)` de pdb; los marcos `<stdin>` y `<frozen …>` no tienen
archivo que abrir.

La primera línea de la consola, atenuada, es el comando que inició un script o
una ejecución de pruebas: qué intérprete se ejecutó, con qué opciones y sobre qué archivo.

![hello.py con una flecha verde de ejecución en el margen, en su guarda __main__, y la ventana de herramientas Ejecutar debajo con el chip de entorno de ejecución Python 3.13, Proceso finalizado con código de salida 0, la línea de comandos atenuada y la salida del script](/screenshots/docs/run-file.png "Un script de Python tras una ejecución: el ▶ en el margen, el chip del entorno de ejecución y la línea de comandos encima de la salida.")

La consola interpreta los códigos de terminal que imprimen los programas: los colores se dibujan con los
colores del tema, un retorno de carro (`\r`) reescribe la línea actual para que una
barra de progreso se quede en una sola línea, y `clear` vacía la consola. Los demás códigos
de cursor se descartan. Detener termina el programa y todo lo que este inició, y la
consola dice entonces **Detenido**. En macOS y Linux, un programa de Python o Node.js
(y npm, pnpm, yarn o bun) iniciado en este ordenador recibe primero Ctrl-C
(SIGINT), para que pueda hacer limpieza (se ejecutan los bloques `finally` y los manejadores
`atexit` de un programa de Python), y solo se termina si sigue en marcha un momento después.

La consola conserva la salida más reciente. Cuando un programa imprime más rápido de lo que la
consola puede mostrar, se omiten algunas líneas (el programa nunca se ralentiza),
pero la última pantalla siempre está completa, y la consola indica que se omitió
salida. Cuando la consola alcanza su límite de tamaño, descarta la salida más
antigua y lo indica al principio. **Terminar entrada** en la cabecera de la consola, o
`Ctrl+D` en el campo de entrada vacío, cierra la entrada del programa, para que un bucle que
lee líneas hasta el final de la entrada pueda terminar (*Ejecutar: Terminar la entrada del programa*,
`run.endInput`).

Mientras un programa se ejecuta, un pequeño **indicador de actividad** gira junto al estado de la ventana Ejecutar,
desde el lanzamiento (incluido el comando previo al lanzamiento de una configuración) hasta que el
programa termina, se detiene o no consigue arrancar, para que un script que imprime poco
no parezca atascado. El botón Ejecutar de la franja de ventanas de herramientas muestra el mismo
indicador sobre su icono, lo que indica que hay una ejecución activa aunque la ventana Ejecutar esté cerrada u
otra ventana ocupe su lugar.

### Con qué entorno de ejecución se ejecuta un programa

Junto al estado, la ventana Ejecutar indica el entorno de ejecución con el que se ejecuta el programa:
**Java 25.0.4 (Temurin)**, **Python 3.13.5**, **Node.js 24.18.1**,
**Groovy 5.1.3 (Java 25.0.4)**, **Kotlin 2.4.21 (Java 25.0.4)**, **Clojure CLI 1.12.6.1673**,
**Leiningen 2.13.0**, **Babashka 1.13.226**, **Scala CLI 1.18.0 (Scala 3.9.0)**, **Bash 5.2.37** o **GNU Make 4.4.1**. Un entorno de Java también muestra su
distribución (Temurin, Corretto, Zulu, GraalVM CE y otras) cuando el JDK
la indica. Pasa el puntero sobre el nombre para ver el texto de versión propio del entorno y, en Java,
la carpeta del JDK.

El nombre sale del mismo programa que inicia la ejecución, consultado en la carpeta de la ejecución
y con su entorno. Por eso lo que muestra es el JDK de una configuración de ejecución, el
`python` de un entorno virtual, una versión elegida por pyenv y el entorno propio de un host remoto o de un
contenedor, y no lo primero que haya en tu
PATH. Aparece un momento después del lanzamiento (el programa no lo
espera), se mantiene después de que el programa termine y lo sustituye la siguiente ejecución. Un simple
script `sh` y un programa compilado no muestran entorno, como tampoco el comando
previo al lanzamiento de una configuración.

Un marco de **Java** en el que haces clic en la consola Ejecutar, de pruebas o de compilación lo resuelve el
servidor de lenguaje, así que un marco dentro de una dependencia o del JDK abre su código fuente
en lugar de indicar "no encontrado". Los marcos de tu propio código se abren como siempre, y
la coincidencia por nombre de archivo se encarga de lo que el servidor no sabe ubicar, además de toda
traza que no sea de Java.

Pasa **argumentos del programa** por archivo con `file.runWithArgs` (se recuerdan entre
ejecuciones y los reutiliza el depurador), y repite la última ejecución con `run.rerun`.
Repetir guarda primero el archivo que ejecuta, aunque haya otra pestaña delante. *Ejecutar: Buscar en la
salida* (`run.findInOutput`) abre una barra de búsqueda sobre la consola Ejecutar, con todas las
coincidencias resaltadas.

La salida de registro se colorea por partes, como la mostraría una terminal: la
marca de tiempo, el nivel, el id de proceso, el hilo, el logger, las excepciones que
nombra un mensaje, y los marcos de una traza de pila con sus ubicaciones `File.java:12`.
Los formatos de Spring Boot, Logback, Log4j, java.util.logging y `logging` de Python
se leen tal cual; una línea que el propio programa coloreó conserva sus colores.
El botón **Filtrar** (el embudo), o *Ejecutar: Filtrar la salida*
(`run.filterOutput`), abre la barra de filtro del [visor de registros](/docs/log-viewer) sobre
la consola: un nivel mínimo, un patrón de líneas que mostrar y otro de líneas que ocultar. Una
línea ERROR conserva su traza de pila, y la salida que llega mientras hay un filtro definido
se filtra a medida que llega. Cierra la barra para volver a verlo todo.
Los argumentos se separan como los separa un shell: entrecomilla un argumento que
contenga espacios (`"two words"` o `'two words'`), y pon una barra invertida antes de un
espacio, una comilla o una barra invertida para conservarlo (`O\'Brien`). Dentro de comillas dobles, `\"`
y `\\` son secuencias de escape; una barra invertida antes de cualquier otro carácter se conserva, así que una
ruta de Windows como `C:\tools\x.exe` se mantiene tal como se escribió. Una comilla sin cerrar
detiene la ejecución con un mensaje en lugar de unir el resto de la línea en un solo
argumento. `$NAME` en un argumento se pasa tal como está escrito.
Un archivo fuente compacto de Java necesita JDK 25 o posterior; un programa de un solo archivo necesita
el JDK indicado más arriba. Editora comprueba el lanzador exacto que eligió antes de
ejecutar, y un shebang sin extensión puede pedir una release de código fuente más reciente.

El JDK que ejecuta Java es el del propio proyecto cuando este indica uno, si no
**Ajustes → Herramientas de compilación → JDK predeterminado**, si no el `java` de tu `PATH`. Un
proyecto lo indica en `.sdkmanrc`; en `jkit.toml`, `.tool-versions` o
`.java-version` cuando [jkit](/docs/build-tools#jkit) está instalado; o en
`.editora/settings.json` en una carpeta de confianza (consulta
[El JDK del proyecto](/docs/build-tools#the-projects-jdk-maven-gradle-sbt-and-graalvm)).
Ese JDK lo usan Ejecutar, Depurar, la resolución del classpath de Maven, las tareas de Maven y
los pasos previos al lanzamiento, tanto en un proyecto Maven como en un archivo o una carpeta de Java sin
Maven ni Gradle, y el servidor de lenguaje de Java compila para él. Los JDK
instalados se descubren en las ubicaciones habituales de la plataforma y en los gestores de versiones
comunes. El campo **JDK** de una configuración de ejecución puede heredar esa elección o
sustituirla para una configuración. Un cambio en el
JDK predeterminado llega a un servidor de lenguaje en marcha al instante, sin reiniciarlo.

### Ejecutar con traza

**Ejecutar: Ejecutar con traza** (`run.trace`, también en el menú Ejecutar y en el
menú contextual del editor sobre un script de shell) ejecuta el script de shell activo con `-x`,
conservando el intérprete del shebang. Con bash, cada comando se imprime antes de
ejecutarse, con su archivo y su línea:

```
+/home/me/deploy.sh:12: tar czf site.tgz public
```

Haz doble clic en una línea de traza para abrir esa línea. Las líneas de traza se dibujan atenuadas, no
como errores. Un script ejecutado con `sh` o `dash` también se traza, pero sus líneas de traza
no llevan archivo ni línea, porque esos shells no pueden imprimirlos. Los scripts de zsh y
los scripts en otros lenguajes no se pueden trazar.

Para trazar una [configuración de ejecución](#run-configurations), pon `-x` en sus
**Opciones del intérprete**; las líneas de traza enlazan con su código fuente de la misma forma.

### Ejecutar en un host remoto

Un archivo de una [carpeta remota](/docs/remote) se ejecuta en su host, cuando ese host
[puede ejecutar comandos](/docs/remote#allowing-a-host-to-run-commands); si no,
Ejecutar lo indica cuando lo lanzas. Remoto está en beta. Eso abarca Ejecutar en un archivo, la clase
principal de un proyecto Java (el ▶ del margen, *Ejecutar clase principal* o una configuración guardada, con el classpath
que dan el `jdtls` o el Maven del host), y las configuraciones de script, make y npm
de un proyecto remoto. Un script de shell se ejecuta con el intérprete que
indica su shebang, buscado en el host, y Ejecutar con traza también funciona allí; los avisos de
`read -p` descritos más arriba solo se muestran en una ejecución local. La salida, la entrada y
Detener funcionan como en una ejecución local, por la misma conexión SSH, y un makefile en la raíz de un proyecto remoto
muestra la barra de herramientas de configuraciones de ejecución igual que en local. El directorio
de trabajo de una configuración es una carpeta del host.

Se usa el propio `java` del host, o la **Carpeta del JDK** definida para ese host en
Ajustes → Remoto. Tu JDK predeterminado local y el JDK personalizado de una configuración
son rutas de esta máquina, así que no se envían al host.

Un script o una configuración de Python se ejecuta con el
**Intérprete** de la configuración, el intérprete elegido para el proyecto, o el venv del proyecto
en el host (una carpeta `.venv`, `venv`, `env` o `.env` allí). Si no hay ninguno,
usa el **Python para Ejecutar y pruebas** del host de Ajustes → Remoto → Este host
(consulta [Remoto](/docs/remote#what-runs-on-the-host)), después el **Intérprete de
Python** de **Ajustes → LSP → Python** cuando es un simple nombre de comando
y no una ruta de esta máquina, y después el `python3` del host. `PYTHONPATH` recibe
la raíz del proyecto y su carpeta `src/`; el `PYTHONPATH` propio del host no se
conserva, porque Editora no lo conoce. Detener termina un programa remoto de
inmediato, sin el Ctrl-C que recibe antes un programa de Python local.

Un script de Node.js se ejecuta allí desde su carpeta de paquete, la carpeta más cercana por encima
de él en el host con un `package.json`, igual que en local. Esto también se cumple en un
contenedor y en WSL. Un `.nvmrc` o `.node-version` en el host elige su
Node.js del nvm del host (consulta [Scripts de Node.js](/docs/javascript-typescript#running)).

Un proyecto de esta máquina también se puede ejecutar en un host: define el campo **Ejecutar
en** de una configuración con un [despliegue](/docs/deployments), y Editora copia lo que cambió en el
proyecto a una carpeta del host antes de cada ejecución, y después ejecuta allí el programa.

### Ejecutar en un contenedor o en WSL

Un proyecto cuyas herramientas [se ejecutan en un contenedor](/docs/remote#tools-in-a-container)
o, en Windows, [en una distribución de WSL](/docs/remote#tools-in-wsl-windows) ejecuta
allí sus programas: Ejecutar en un archivo, una clase principal y todo tipo de configuración
de ejecución, con el `java`, los intérpretes y el entorno que tiene el contenedor o la
distribución. La salida, la entrada y Detener funcionan como en una ejecución local, y Detener termina
lo que el programa inició dentro. Los archivos se pasan con los nombres que
tienen dentro, y el directorio de trabajo absoluto de una configuración se interpreta como una
carpeta de allí. Los contenedores y WSL forman parte de [Remoto](/docs/remote), que está en
beta.

Un script de Python elige su intérprete como en un host remoto: el
**Intérprete** de la configuración, el elegido para el proyecto, o el venv del proyecto (uno creado dentro
del contenedor o de la distribución, indicado por su ruta allí), si no el `python3`
que se encuentre dentro. Detener lo termina de inmediato, como en un host remoto.

## Ejecutar la clase principal de un proyecto

Además de archivos sueltos, **Ejecutar: Ejecutar clase principal…** (`run.mainClass`) y
**Depurar: Depurar clase principal…** (`debug.mainClass`) eligen cualquier clase principal del
**proyecto Maven o Gradle** del archivo activo y la ejecutan en la consola Ejecutar o la depuran
con puntos de interrupción. También aparece un ▶ verde en el margen junto a cada
`public static void main`, y el menú contextual del editor ofrece
*Ejecutar '….main()'* y *Depurar '….main()'* (**Depurar: Depurar la clase principal
en el cursor**, `debug.mainClassAtCaret`).

**Ejecutar: Ejecutar el contexto del cursor** (`run.context`; Ctrl+Shift+F10, o ⌃⇧R en
macOS, en los mapas de teclado de IntelliJ) ejecuta aquello en lo que está el cursor: la prueba del
cursor (toda la clase de pruebas cuando el cursor está por encima de su declaración), si no el
`main` de la clase como lo hace su ▶, si no el archivo. Una clase Java sin ninguno de los dos lo indica.

Por debajo hay dos rutas, que se eligen automáticamente:

- Con el **servidor de lenguaje de Java** configurado, Editora le pide las
  clases principales y el classpath resuelto del proyecto. Es la ruta rápida, para todo el proyecto, y
  la única que puede depurar. En una carpeta en la que no has confiado, el
  servidor se ejecuta sin la compilación, así que solo conoce las clases del JDK y el
  código fuente del proyecto (consulta
  [Servidores que cargan la compilación de un proyecto](/docs/lsp#servers-that-load-a-projects-build)).
- Sin él, el simple **Ejecutar** recurre a la **herramienta de compilación**: Maven resuelve el
  classpath (`compile dependency:build-classpath`) y ejecuta el
  `main` del archivo, y Gradle delega en su tarea `run`, o en `bootRun` en un proyecto
  Spring Boot. En una compilación Maven multimódulo, la alternativa encuentra el
  reactor del módulo mediante los `<modules>` de los poms (cuenta un agregador un nivel más abajo, o una
  carpeta `modules/` sin pom propio; la búsqueda nunca sale
  del proyecto abierto) y, cuando la raíz lista el módulo, ejecuta desde la raíz
  con `-pl <module> -am`, así que un submódulo que depende de un hermano no instalado
  sigue ejecutándose. Un módulo que el reactor no contiene se compila solo, y una compilación que
  falla con "Could not find the selected project in the reactor" se reintenta
  con el módulo solo; la consola Ejecutar indica qué modo se ejecutó. Se añaden los
  perfiles y las opciones marcados de la ventana de Maven (su interruptor *Reactor*
  no: la alternativa lo decide por sí misma). El Maven que ejecuta es el mismo que ejecuta la ventana
  de Maven (`./mvnw` una vez que es de confianza, el comando personalizado, si no `mvn` de
  tu `PATH`), en la consola Ejecutar: su salida llega allí, Detener lo termina, y
  se rechaza un segundo Ejecutar mientras se ejecuta. Cuando falla, el estado cita la
  primera línea `[ERROR]` de Maven. El classpath del programa incluye solo los ámbitos compile y
  runtime; una clase de `src/test` recibe el classpath de pruebas. El
  programa se ejecuta con el `java` del JDK predeterminado; si no hay ninguno seleccionado, con
  `$JAVA_HOME/bin/java`, el que usó Maven para compilar, y solo si no hay
  `JAVA_HOME`, con el `java` de tu `PATH`.

La alternativa compila como parte de la resolución del classpath, y en un proyecto Maven o
Gradle de este ordenador la ruta del servidor de lenguaje también **compila primero**:
el `compile` de Maven (`test-compile` para una clase de `src/test`) o el
`compileJava` de Gradle (`compileTestJava`) se ejecuta en la consola Ejecutar o Depurar antes del
lanzamiento, mediante el wrapper del proyecto una vez que es de confianza, el comando personalizado, o
la herramienta de tu `PATH`. La compilación de Maven compila desde la raíz del reactor con
`-pl <module> -am` cuando la raíz lista el módulo, si no el módulo solo, y
lleva los perfiles y las opciones marcados de la ventana de Maven, como hace la alternativa.
Una compilación fallida aborta el lanzamiento, así que un clon recién hecho no
se detiene con `ClassNotFoundException` y un archivo editado nunca ejecuta el
binario anterior. Para omitir esta compilación, desactiva **Compilar antes de ejecutar y depurar**
en **Ajustes → Herramientas de compilación** (está activado por defecto); una configuración de ejecución con su propio
[paso previo al lanzamiento](#a-step-before-the-launch) conserva ese paso y no se
compila dos veces. Un lanzamiento que se hizo sin la compilación imprime una sugerencia para compilar cuando
la JVM no encuentra la clase principal.

## Ejecutar pruebas

Un archivo de pruebas tiene un ▶ junto a cada prueba que contiene, en los lenguajes cuyas pruebas
ejecuta Editora. **Ejecutar prueba en el cursor** (`test.runAtCaret`) ejecuta la prueba en la que
está el cursor, **Depurar prueba en el cursor** (`test.debugAtCaret`) la depura, y
**Ejecutar pruebas** (`test.run`) ejecuta la tarea de pruebas de la herramienta de compilación. Los resultados llenan
la ventana [Resultados de pruebas](/docs/test-runner), con una fila por prueba
para volver a ejecutarla, depurarla o abrirla. La página de cada lenguaje, en **Lenguajes**, indica qué
frameworks de pruebas ejecuta.

## Configuraciones de ejecución

Una configuración de ejecución guarda cómo se lanza algo: un nombre, qué
lanzar, **argumentos del programa**, **argumentos de la JVM**, **variables de entorno**, un
**JDK personalizado** opcional y un directorio de trabajo.

Las configuraciones de ejecución pertenecen a un [proyecto](/docs/workspace#projects): cada
ventana de proyecto tiene su propia lista. La ventana Sin proyecto no tiene ninguna; allí, un
script o un archivo Java compacto se ejecuta desde su ▶ del margen o con **Archivo: Ejecutar**
(`file.run`), como se describe en [Ejecutar archivos](#running-files).

**Entorno** acepta pares `KEY=value`, entrecomillados y escapados como los
[argumentos del programa](#running-files). `$NAME` y `${NAME}` en un valor se expanden
a esa variable: una definida antes en el mismo campo, o si no el entorno
que el programa recibiría de todos modos, así que `PATH=/opt/tools/bin:$PATH` añade una carpeta al
`PATH` real. Las comillas simples conservan `$` tal cual. En un proyecto remoto, una
variable que no se definió antes en el campo se pasa al host tal como está escrita.

Una entrada `@path`, sin `=`, carga un **archivo `.env`**, como hace el `envFile` de VS Code:
`@.env`, o `"@config/dev env/.env"` entre comillas cuando la ruta tiene espacios.
Una ruta relativa es relativa al directorio de trabajo de la configuración. El archivo
contiene un `NAME=value` por línea, leído como lo leen las herramientas de dotenv:

- las líneas en blanco y las que empiezan por `#` se omiten, y un `export` antes
  del nombre se descarta;
- un valor entre comillas simples se toma tal como está escrito;
- un valor entre comillas dobles expande `$NAME` y `${NAME}`, e interpreta `\n`, `\t`,
  `\"` y `\\` como secuencias de escape;
- un valor sin comillas termina en un comentario ` #`, se recorta y expande `$NAME` y
  `${NAME}`.

Un nombre se expande a una variable definida antes en el archivo o en el campo, si no al
entorno que el programa recibiría de todos modos. Las variables del archivo se definen donde
está la entrada, así que un `NAME=value` posterior sustituye a una de ellas y puede usarla
como `$NAME`: `@.env DEBUG=1` conserva los valores del archivo pero activa `DEBUG`. Cuando
el archivo no se puede leer, Ejecutar y Depurar se detienen antes del lanzamiento, y la barra de estado
indica la configuración y el archivo, como *Configuración "API": no se puede leer
el archivo de entorno /home/me/api/.env*.

Un **Directorio de trabajo** relativo es relativo a la raíz del proyecto, y uno en blanco
significa la raíz del proyecto, salvo para un script de Python: ese se ejecuta en la
carpeta del propio script, como hace su ▶ del margen. Una ruta de script relativa también es relativa
a la raíz del proyecto, sea cual sea el directorio de trabajo.
Ejecutar indica un directorio de trabajo o un script que no existe, y abre la
configuración en el campo que hay que corregir.

**Ejecutar en** elige dónde se ejecuta la configuración: **Esta máquina**, o uno de los
[despliegues](/docs/deployments) del proyecto, una carpeta de un host SSH a la que se
copia el proyecto antes de la ejecución. **Despliegues…** a su lado abre la lista.

### Qué puede lanzar una configuración

Elige un **Tipo** en la ventana **Configuraciones de ejecución** del proyecto:

| Tipo | Lanza |
| --- | --- |
| Clase main de Java | un `main` del proyecto, mediante el servidor de lenguaje o la herramienta de compilación |
| Aplicación Spring Boot | el `main` de una aplicación Spring Boot, como se ejecuta una clase main de Java, con sus perfiles activos y los datos en vivo activados (consulta [Spring Boot](/docs/spring-boot#running-a-spring-boot-app)) |
| Script de Python | un archivo `.py` con el Python del proyecto (consulta [Scripts de Python](/docs/python#running)) |
| Módulo de Python | un módulo por su nombre, como hace `python -m app.main`, desde la raíz del proyecto |
| Script de shell | un script con el intérprete que indica su shebang (o `bash`), salvo que se defina **Intérprete** |
| Script de Node.js | un archivo `.js` o `.ts` con Node.js |
| Script de Groovy | un archivo `.groovy` con `groovy`, con el JDK de la configuración; sus argumentos de la JVM van a `JAVA_OPTS` |
| Archivo de Kotlin | un script `.kts` con `kotlinc -script`, o un programa `.kt` compilado y ejecutado con `java -jar`, con el JDK de la configuración |
| Script de Clojure | un archivo de Clojure con la herramienta que [elige Ejecutar archivo](/docs/clojure#running), con el JDK de la configuración; sus argumentos de la JVM van a la JVM del programa (argumentos `-J` para la CLI de Clojure, `JVM_OPTS` para Leiningen) |
| Scala (Scala CLI) | un archivo `.scala` o `.sc` con Scala CLI, con el JDK de la configuración; sus argumentos de la JVM se pasan como `--java-opt` |
| Programa en C / Programa en C++ | un archivo de C o C++, compilado como lo compila Depurar: su proyecto CMake o Make, o el archivo solo con `cc` o `c++` |
| Programa en Go | el paquete de un archivo de Go (o el archivo solo fuera de un módulo); un archivo de pruebas ejecuta todas sus pruebas |
| Programa en Rust (Cargo) | el paquete de Cargo de un archivo de Rust; un archivo de pruebas ejecuta todas sus pruebas |
| Programa en Dart (dart o flutter) | un archivo de Dart con `dart run`, o con `flutter run` en una aplicación Flutter, como lo ejecuta [Ejecutar archivo](/docs/dart#running) |
| Objetivo de make | un objetivo de un makefile |
| Script de npm | un script de `package.json` por su nombre, ejecutado con el gestor de paquetes del proyecto |

Una configuración de C, C++, Go, Rust o Dart indica un archivo fuente y lo compila
como lo hace Depurar; después, Ejecutar inicia el programa en la consola Ejecutar (o en una pestaña de
Terminal) y Depurar lo inicia con CodeLLDB (GDB cuando ese es el depurador de C y
C++), Delve o el depurador del SDK de Dart. Ambos usan los argumentos, las variables de entorno, el directorio
de trabajo y el paso previo al lanzamiento de la configuración; un directorio de trabajo en blanco es la carpeta que Depurar
usa para el archivo. Estas configuraciones se compilan y se ejecutan solo en este ordenador,
no en un host remoto, en un contenedor ni en un despliegue, y Ejecutar en un archivo de Go
de un paquete distinto de `main` indica que el archivo no tiene ningún programa que ejecutar.

El formulario **muestra solo los campos que usa el tipo seleccionado**. Una clase main de Java
no tiene campo Script / objetivo; una configuración de Python, Node.js, shell, Make o npm
no tiene Clase principal, Módulo, Argumentos de la JVM ni JDK, y una de Groovy,
Clojure o Scala conserva de ellos solo Argumentos de la JVM y JDK. Un campo oculto
conserva su valor, así que cambiar de tipo y volver no pierde nada. Un archivo de Python,
Node.js, shell, Groovy, Clojure o Scala se puede elegir con **Examinar…**
junto a Script / objetivo;
un script dentro del proyecto se guarda con una ruta relativa a la raíz del proyecto. Una
configuración de Clojure sin directorio de trabajo se ejecuta en la carpeta de su proyecto. En una
configuración de npm, **Examinar…** lista en cambio los scripts del `package.json`.

Una configuración de clase main de Java tiene **Examinar…** junto a **Clase principal**: elige un
archivo `.java` y se rellena su nombre de clase completo, así que
`src/main/java/test/App.java` da test.App. El nombre sale de un método `main`
que declara el archivo, o si no del paquete y el nombre del archivo. Una
configuración que todavía se llama "Nueva configuración", o que se llama como la clase que
lanzaba antes, se renombra según la nueva clase; un nombre que escribiste se conserva.

Una configuración de **Script de Node.js** tiene **Script**, **Opciones de Node.js** (como
`--max-old-space-size=4096`), **Node.js**, argumentos del programa y
entorno. Si se deja en blanco, **Node.js** se elige como lo elige Ejecutar (consulta
[Scripts de Node.js](/docs/javascript-typescript#running)), y un directorio de trabajo en blanco es la
carpeta del paquete, la más cercana con un `package.json`. Una ruta de **Node.js** que
no existe detiene la ejecución con un mensaje que la indica, y la
configuración se abre para que la corrijas. **Antes de lanzar** puede ejecutar un comando
primero, como `npm run build`.

Una configuración de **Script de npm** ejecuta `<manager> run <name>`, con sus argumentos
después de `--`. El gestor es el que usa el proyecto (npm, pnpm, yarn o bun), como
en la ventana [Scripts del paquete](/docs/build-tools#npm-and-other-package-managers),
así que un miembro de un workspace de pnpm también ejecuta pnpm. El comando de npm definido en
Ajustes → Herramientas de compilación solo se aplica cuando indica ese mismo gestor, o es un
script envoltorio. Un script de paquete también ejecuta sus scripts `pre` y `post`, así que
Ejecutar y Depurar en una configuración de npm te piden primero
[confiar en la carpeta](/docs/trusted-folders), como hace la ventana Scripts del
paquete; si te niegas, no se ejecuta nada.

Una configuración de shell también tiene **Intérprete** y **Opciones del intérprete**.
Si se dejan en blanco, decide el shebang del script (consulta [Scripts de shell](/docs/shell#running));
si se definen, lo sustituyen, por ejemplo `/opt/homebrew/bin/bash` con `-eu`. Solo las opciones
conservan el intérprete del shebang y sustituyen sus opciones.

Una configuración de script o de módulo de Python también los tiene. **Intérprete** indica el
Python para esta configuración (funciona una ruta relativa a la raíz del proyecto, como
`.venv-311/bin/python`); si se deja en blanco, la ejecuta el Python del proyecto, elegido
como se describe en [Scripts de Python](/docs/python#running). Las **Opciones del intérprete** van
entre el intérprete y el script, por ejemplo `-X dev -W error`. Una configuración de módulo
de Python recibe el nombre del módulo en Script / objetivo, la parte que va después de
`python -m` (por ejemplo app.main).

Las configuraciones de script y de make **no necesitan servidor de lenguaje**.
Todos los tipos salvo Script de shell y Objetivo de make se pueden depurar: Java, script
y módulo de Python, script de Node.js, script de npm, Groovy, Kotlin, Clojure, Scala,
C, C++, Go, Rust y Dart. Una configuración de Node.js
o npm se depura de la misma forma en que la inicia Ejecutar, con el mismo Node.js,
gestor de paquetes, carpeta y entorno (consulta
[Depurar JavaScript y TypeScript](/docs/javascript-typescript#debugging)).
Depurar una configuración de Node.js o npm de un proyecto remoto todavía no está
disponible. Depurar en cualquier otro tipo lo indica. En una configuración de shell dice que
abras su script de Bash y [lo depures allí](/docs/shell#debugging), o que uses
[Ejecutar con traza](#run-with-trace).

### El selector de la barra de herramientas

La barra de herramientas tiene una lista desplegable de configuraciones con **Ejecutar**, **Depurar** y **Detener**
al lado; tu elección se recuerda entre reinicios. La lista desplegable termina con
**Editar configuraciones…**, que abre la ventana Configuraciones de ejecución, aparte,
con la configuración que tenías seleccionada ya elegida. La misma ventana está
disponible como **Ejecutar: Editar configuraciones de ejecución…** (`run.editConfigs`).

Si no hay ninguna configuración seleccionada, la lista desplegable muestra en su lugar la última ejecución, como
*HelloApp (última ejecución)* después de un ▶ en el margen, y su botón **Ejecutar** la vuelve
a iniciar, como hace **Ejecutar: Repetir última** (`run.rerun`). Guárdala con **Ejecutar: Guardar configuración
de ejecución…** para conservarla.

Iniciar un archivo o una configuración siempre abre y enfoca la ventana de herramientas **Ejecutar**.
Si ese proceso ya está activo, Ejecutar recupera su consola existente
en lugar de ocultar la salida útil detrás de un mensaje de ocupado.

El grupo solo aparece en una ventana de proyecto en la que podrías lanzar algo: un
archivo de compilación de Maven, Gradle, npm, Cargo o Go *dentro* del proyecto, o un makefile
en su raíz. Cualquier cosa que ya hayas guardado mantiene el grupo visible
en cualquier caso, porque una configuración solo necesita un método `main` y una simple carpeta
de Java puede contener uno. Los comandos de la paleta funcionan en cualquier proyecto de todos modos. La
ventana Sin proyecto nunca muestra el grupo, y sus comandos de configuraciones de ejecución dicen
que abras un proyecto.

Cada configuración además **se convierte en un comando real**, así que aparece en la paleta
por su nombre y se le puede asignar su propio atajo de teclado en Ajustes → Mapas de teclado, igual
que funcionan las [macros](/docs/macros) y las
[herramientas externas](/docs/external-tools) guardadas.

### Un paso antes del lanzamiento

Una configuración puede indicar un comando que se ejecute primero, como una compilación o un paso
de generación de código. Una
**salida distinta de cero aborta el lanzamiento**, así que nunca se ejecuta por accidente un binario desactualizado.
El paso se ejecuta en el directorio de trabajo de la configuración; en un script de Python
con uno en blanco, se ejecuta en la raíz del proyecto. El paso de una configuración de Java
siempre se ejecuta en la raíz de su proyecto, sea cual sea el directorio de trabajo, porque
suele ser una compilación.

El paso puede indicar una herramienta de compilación en lugar de un programa: `maven:compile` o
`gradle:compileJava` ejecuta ese objetivo o tarea mediante el propio Maven o
Gradle del proyecto (su wrapper una vez que es de confianza, el comando personalizado, si no la herramienta de tu
`PATH`), resuelto en el momento de la ejecución, así que la configuración guardada no congela un
comando que deja de valer cuando tu Maven cambia de sitio. Un proyecto generado por
[Nuevo proyecto Maven](/docs/maven#new-maven-project) guarda `maven:compile`
y deja en blanco el directorio de trabajo, lo que significa la raíz del proyecto. Una configuración
de Java guardada se compila y se ejecuta en el módulo al que pertenece su nombre de proyecto (el
`artifactId` del pom) o el archivo fuente de su clase principal, sea cual sea el archivo
activo cuando la ejecutas.
Una configuración de Java con un paso propio ejecuta ese paso en lugar de la
compilación automática antes de un lanzamiento.

### Ejecutar en una pestaña de Terminal

La opción **Consola** de una configuración, **Ejecutar en una pestaña de Terminal**, ejecuta su
programa en la ventana de herramientas [Terminal](/docs/terminal#run-and-debug-programs-in-a-terminal)
en lugar de en la consola Ejecutar. Úsala para programas que dibujan en la
pantalla, leen teclas sueltas o piden una contraseña, que necesitan una terminal real.
Funciona con todos los tipos, en este ordenador, en el host del proyecto y en su
contenedor o distribución de WSL.

- **El paso previo al lanzamiento** se sigue ejecutando antes en la consola Ejecutar.
- **La pestaña** lleva el nombre de la configuración. Cuando el programa termina,
  se queda, con el código de salida del programa en la esquina, y la barra de estado también da
  el código de salida. Cerrar la pestaña mientras el programa se ejecuta pide confirmación antes.
- **Las herramientas propias de la consola Ejecutar no se aplican.** Los enlaces de las trazas de pila, el
  chip del entorno de ejecución, Terminar entrada y Detener pertenecen a la consola. Repetir repite la última ejecución
  que usó la consola, así que después de una ejecución en la terminal no está disponible hasta la
  siguiente ejecución en la consola.

### Compartirlas con tu equipo

| Acción | Comando |
| --- | --- |
| Escribirlas en el proyecto | `run.exportConfigs` |
| Volver a combinar las del proyecto | `run.importConfigs` |

**Exportar configuraciones al proyecto** las escribe en
`.editora/run-configurations.json` dentro del proyecto, donde se pueden
confirmar junto con los [ajustes confirmados](/docs/workspace) del proyecto.
**Importar** las vuelve a combinar **por nombre**, así que importar dos veces no las duplica y
la edición de un compañero actualiza una configuración en lugar de duplicarla.

#### Qué contiene el archivo

Exportar escribe todas las configuraciones de la ventana, y los
[despliegues](/docs/deployments#sharing-them) del proyecto, sustituyendo el archivo. Es
JSON sin más, un objeto por configuración:

```json
{
  "configurations": [
    {
      "name": "App",
      "type": "java",
      "mainClass": "com.example.App",
      "args": "--port 8080",
      "vmArgs": "-Xmx512m",
      "env": "LOG_LEVEL=debug",
      "beforeLaunch": "maven:compile"
    },
    {
      "name": "serve.py",
      "type": "python",
      "target": "scripts/serve.py",
      "workingDir": ""
    }
  ]
}
```

`type` es `java`, `python`, `python-module`, `shell`, `make`, `npm`, `node`,
`groovy`, `kotlin`, `scala`, `clojure`, `c`, `cpp`, `go`, `rust` o `dart`. Un campo que se omite está en blanco, y un
campo en blanco significa el valor predeterminado descrito más arriba. Las rutas relativas de `target` y
`workingDir` son relativas a la raíz del proyecto.

Antes de confirmarlo:

- **Las rutas de la máquina también viajan.** Un JDK (`jdkHome`), una ruta de intérprete o de Node.js
  (`interpreter`), o el archivo de clave de un despliegue se escribe tal como lo definiste,
  así que una ruta que solo existe en tu ordenador falla en el de un compañero. Déjalos
  en blanco para usar el valor predeterminado de cada máquina. Un intérprete de Python también puede ser
  una ruta relativa a la raíz del proyecto, como `.venv/bin/python`.
- **Los valores de entorno se escriben tal como se teclearon.** No pongas secretos en una
  configuración que compartas.
- **Un archivo que no se puede leer cuenta como vacío.** Una edición a mano que rompe el
  JSON hace que Importar diga que no hay configuraciones compartidas, en lugar de
  indicar el error. Las claves desconocidas se ignoran.

### Crearlas y editarlas

La ventana **Configuraciones de ejecución** (`run.editConfigs`, o **Editar
configuraciones…** en la lista desplegable de la barra de herramientas) es un editor maestro-detalle de la
lista, y
**Ejecutar: Guardar configuración de ejecución…** crea una desde la paleta;
**Ejecutar: Configuración de ejecución…** ejecuta una y **Ejecutar: Eliminar configuración de ejecución…**
elimina una.

![La ventana Configuraciones de ejecución con una entrada hello.py en la lista y su formulario: Nombre, Tipo (Script de Python), Script, Intérprete, Opciones del intérprete, Argumentos del programa, Directorio de trabajo, Entorno, Antes de lanzar, Consola y Ejecutar en](/screenshots/docs/run-configurations.png "Añadir parte del archivo abierto: aquí, una configuración de script de Python rellenada a partir de hello.py.")

**Añadir** (`run.addConfig`) parte del archivo que estás mirando en lugar de una
entrada en blanco. Para un script de Python, Node.js o shell activo, añade una configuración
de ese tipo para el script, con el nombre del archivo; un archivo de C, C++, Go o Rust también recibe
una configuración de su tipo. Con un makefile delante, Añadir crea una configuración de **Objetivo
de make**, y con un `package.json`, una de **Script de npm**, cada una configurada
para ejecutarse en la carpeta de ese archivo. Un archivo de Python, shell, Node.js, Groovy, Kotlin, Scala o
Clojure que todavía no se ha guardado también recibe una configuración de su tipo, y un
archivo que ningún tipo lanza (una nota, un archivo de C#) recibe una de Java. El cuadro **Tipo** muestra
cada tipo con el icono que llevan sus archivos en las pestañas y en el árbol Proyecto. Para un archivo Java
rellena la clase principal a partir del archivo Java activo (o la que tu compilación de Gradle
declara como `mainClass`, `mainClass.set(…)`, o el antiguo `mainClassName`), pone a
la configuración el nombre de esa clase y coloca el cursor en el campo que aún
te necesita. Añadir dos veces desde el mismo archivo te da "App" y "App (2)" en lugar de
dos entradas con el mismo nombre.

**Ejecutar: Guardar configuración de ejecución…** guarda la clase principal del archivo Java activo, o el
script de Python, Node.js o shell activo, con los argumentos del programa del archivo. Para
un script, Añadir y Guardar escriben en **Directorio
de trabajo** la carpeta en la que lo ejecuta su ▶ del margen, así que la configuración se ejecuta exactamente como el ▶.
Se deja en blanco cuando esa carpeta es la raíz del proyecto, y para un script de Node.js, que se ejecuta desde su
carpeta de paquete.

Ejecutar una configuración **incompleta** abre su formulario en el campo que tienes que
rellenar, en lugar de nombrar el problema y dejar que lo busques. Los argumentos de la JVM
y las variables de entorno se aplican tanto a Ejecutar como a Depurar. Antes de que se ejecute una configuración
de script, Editora guarda ese script si tiene ediciones sin guardar en alguna
pestaña.

Una configuración guardada no depende de qué pestaña esté delante: sirve cualquier archivo
Java abierto del proyecto, y solo da error cuando no hay ninguno.

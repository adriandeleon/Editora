---
title: Herramientas de compilación
description: "Maven, npm, Cargo, Go, Gradle, sbt, Mill, Scala CLI, la CLI de Clojure, Leiningen y Babashka tienen cada uno una ventana de herramientas de tareas al estilo de IntelliJ que envía su salida a una consola Salida compartida."
source: 3e07b8f857c6
---

Cada herramienta de compilación detectada tiene su propia **ventana de herramientas de tareas** (su franja
aparece cuando está presente el archivo marcador de la herramienta, acoplada a la derecha por defecto): un
árbol navegable con los objetivos, scripts o targets de la herramienta y una pequeña barra de herramientas
(Ejecutar / Recargar / Detener / Ejecutar personalizado…).
Un doble clic o Enter ejecuta una tarea, y la salida llega a la ventana compartida **Salida**,
que tiene **una pestaña por herramienta** (se crea en la primera ejecución y queda
seleccionada mientras se ejecuta), así que dos compilaciones que corren a la vez se quedan en pestañas separadas
en lugar de mezclarse. También hay una ventana emergente de acciones con búsqueda desde la
paleta (`<tool>.showActions`, p. ej. *Maven: Mostrar acciones*). `tool.<tool>` abre
la ventana de tareas; `tool.buildOutput` abre la consola Salida. Está **activado por
defecto**, y cada herramienta permanece inactiva hasta que se encuentra su archivo marcador.

La consola contiene algo más que la salida de las compilaciones. Junto a una pestaña por herramienta de compilación,
tiene una pestaña **CI** para un [registro fallido de GitHub Actions](/docs/github), y una pestaña
**Git** y otra **GitHub** con la transcripción de los comandos `git` / `gh`
que Editora ejecutó por ti, cada uno con su salida, su código de salida y su duración.

Mientras se ejecuta una compilación, un indicador de actividad gira junto a su estado y en el título de su pestaña,
así que una compilación en una pestaña que no estás mirando sigue mostrando que está en marcha; una pestaña **Git**
gira mientras se transmite un clon. En **Resultados de pruebas** el indicador también cubre
el paso de compilación antes de que informe la primera prueba.

| Herramienta | Marcador | Acciones |
| --- | --- | --- |
| Maven | `pom.xml` | Fases del ciclo de vida, perfiles (de tres estados: desactivado, `-P`, `-P!id`, con la condición que activa cada uno), los objetivos vinculados de cada plugin y su lista completa de objetivos, un interruptor *Reactor* en un módulo, una sección *Proyectos* cuando los archivos de compilación están por debajo de la raíz, y *Ejecutar personalizado…* |
| npm (la ventana **Scripts del paquete**) | `package.json` | Una entrada por cada nombre de `scripts`, más `install` / `ci` |
| Cargo | `Cargo.toml` | Subcomandos estándar, targets `[[bin]]` / `[[example]]` y un interruptor `--release` |
| Go | `go.mod` / `go.work` | Subcomandos estándar sobre todo el módulo |
| Gradle | `build.gradle[.kts]` | Tareas habituales, más *Cargar todas las tareas…* |
| sbt | `build.sbt` | Tareas habituales (`compile`, `test`, `run`, `clean`, `package`, …), más *Cargar todas las tareas…*: `compile`, `test` y `run` de cada subproyecto |
| Mill | `build.mill` (o un `build.sc` de Mill 0.x) | `__.compile`, `__.test`, `clean` y `resolve _`, más *Cargar todas las tareas…*: `compile` y `run` de cada módulo, y cada módulo de pruebas |
| Scala CLI | `project.scala` | `compile`, `run`, `test`, `package`, `fmt` y `clean` sobre la carpeta del proyecto |
| Clojure CLI | `deps.edn` | Los alias que ejecutan algo (`-M:test`, `-X:build`, `-T:build`), más preparar (`-P`), `deps tree`, `deps list` y el classpath |
| Leiningen | `project.clj` | `run`, `test`, `check`, `compile`, `jar`, `uberjar`, `install`, `deps`, `clean` |
| Babashka | `bb.edn` | Cada tarea de `:tasks` (`bb run <task>`), más `bb tasks` |

Maven, Gradle y Mill prefieren el lanzador propio del proyecto, `./mvnw` / `./gradlew` /
`./mill`, y si no lo hay usan `mvn` / `gradle` / `mill` de tu `PATH`. sbt
ejecuta `sbt` y Scala CLI `scala-cli` desde tu `PATH`; sbt ejecuta cada tarea como un
único comando por lotes (`sbt compile`), que con sbt 2 arranca el servidor de sbt en
segundo plano y lo conserva para la siguiente tarea. *Cargar todas las tareas…* ejecuta la herramienta una vez
para listar la compilación (`sbt projects`, `mill resolve __.compile`), lo que lleva un
rato la primera vez. Un proyecto con `package.json` usa su propio gestor de paquetes
(npm, pnpm, yarn o bun); consulta
[npm y otros gestores de paquetes](#npm-and-other-package-managers).

Una compilación ejecuta código que aporta el repositorio, con tus privilegios, más allá de la
tarea que elijas: un `./mvnw`, `./gradlew` o `./mill` incluido, los plugins del pom
y los archivos de `.mvn/`, cada script de compilación de Gradle, el `build.sbt` y
`project/` de sbt y el `build.mill` de Mill (Scala que la compilación compila y ejecuta),
el `project.clj` de Leiningen y sus plugins, el `:init` y
`:depends` de una tarea de Babashka, las opciones de la JVM que añade un alias de `deps.edn` (como un `-javaagent`),
los scripts `build.rs` y las macros procedurales de Cargo, las macros y los plugins del
compilador que ejecuta una compilación de Scala CLI, y los scripts `pre` y `post` de npm, los hooks
de instalación y un yarn que el repositorio incluye mediante el `yarnPath` de `.yarnrc.yml`. Por eso
la **primera compilación de cualquier tipo** en una carpeta en la que no has confiado pregunta una vez,
tanto si ejecutaría el lanzador del repositorio como tu propio `mvn`, `sbt`,
`mill`, `lein`, `cargo` o `npm`. El aviso de **Confianza del espacio de trabajo** lista lo que
encontró: el script lanzador, las coordenadas de los plugins del pom (las ocho primeras, luego
"y *n* más"), los archivos de `.mvn/`, los scripts de compilación de Gradle, los archivos de compilación de sbt y Mill
con una metacompilación `mill-build/`, los archivos de opciones del lanzador
(`.jvmopts`, `.sbtopts`, `.mill-jvm-opts`, `.lein-classpath`), los ajustes de Cargo y
del gestor de paquetes (`.cargo/config.toml`, `rust-toolchain.toml`,
`.npmrc`, `.yarnrc.yml`, `.pnpmfile.cjs`), y un
`.editora/settings.json` del proyecto que sustituye el comando de compilación, con el comando que
define. La confianza se recuerda
para la carpeta que incluye el wrapper, si no para el proyecto abierto, y para las
carpetas que contiene; un módulo nunca cubre en silencio un script un nivel más arriba. La
cabecera de la ventana de tareas muestra **De confianza** o **Aún sin confianza** con un
botón **Revocar**. La misma pregunta aparece antes de *Cargar todas las tareas…*, Resultados de pruebas,
la compilación previa a Ejecutar y Depurar, Ejecutar y Depurar en un archivo de un proyecto de Leiningen,
`deps.edn`, `bb.edn` o Scala CLI o de una compilación de sbt o Mill, una
[configuración de ejecución](/docs/run-debug#what-a-configuration-can-launch) de npm, y
la resolución alternativa del classpath de Maven. Si te niegas, se cancela la ejecución; no se ejecuta nada más discreto
en su lugar. Revisa o revoca la confianza en
[Carpetas de confianza](/docs/trusted-folders). Solo las compilaciones de Go no
preguntan: `go build` nunca ejecuta código de un módulo, y `go run` y `go test`
lo ejecutan porque esa es la tarea que elegiste.

Elige el JDK que usa Maven en **Ajustes → Herramientas de compilación → JDK predeterminado**.
El selector encuentra los JDK instalados en las ubicaciones estándar de la plataforma y mediante SDKMAN, asdf, mise, Jabba y las instalaciones gestionadas por JetBrains;
**Predeterminado del sistema** sigue usando `JAVA_HOME` / `PATH`. La elección aporta tanto
`JAVA_HOME` como el ejecutable `java` correspondiente a las tareas de Maven, a la resolución del classpath
de Maven, a Ejecutar y Depurar de Java y a los comandos previos al lanzamiento, y el mismo JDK
ejecuta sbt, Mill, Scala CLI y Ejecutar y Depurar de Scala, el Maven del asistente
[Nuevo proyecto Maven](/docs/maven#new-maven-project) y el
[servidor de Maven para `pom.xml`](/docs/xml#pomxml-and-the-maven-server).
Un archivo Java sin herramienta de compilación (un archivo suelto, o una carpeta de proyecto sin
`pom.xml` ni compilación de Gradle) también se ejecuta y se depura con él, y es el JDK predeterminado
del [servidor de lenguaje de Java](/docs/java#language-server): el
JDK para el que compila esos archivos, del que muestra las fuentes del JDK y con el que ejecuta las importaciones
de Gradle. Con **Predeterminado del sistema**, usan el `java` de tu `PATH`. Un cambio en el
JDK predeterminado llega a un servidor de lenguaje en marcha al instante, sin reiniciarlo.
Una configuración de ejecución guardada puede sustituirlo para un proyecto o un lanzamiento. Con
**Predeterminado del sistema** y sin `JAVA_HOME`, el programa que lanza una ejecución de Maven usa el
`java` de tu `PATH`, que puede no ser la versión con la que compiló Maven.
El comando previo al lanzamiento de una configuración de ejecución de Java se ejecuta en la raíz del proyecto,
sea cual sea el directorio de trabajo de la configuración, así que un paso `mvn compile` o
`gradle classes` encuentra el archivo de compilación.

## El JDK, Maven, Gradle, sbt y GraalVM del proyecto

Un proyecto puede indicar su propio JDK, Maven, Gradle, sbt y GraalVM, para que todo el que
lo abra compile con las mismas versiones. Editora los lee, en este orden para
cada herramienta:

1. **Los ajustes de proyecto de Editora** (`toolchain` en `.editora/settings.json`),
   que solo se aplican en una [carpeta de confianza](/docs/trusted-folders).
2. **Los archivos del proyecto**, tal como los lee [jkit](https://jkit-project.dev/):
   `jkit.toml` (o `.jkit.toml`), o si no `.sdkmanrc`, `.tool-versions`
   (asdf, mise) y `.java-version` juntos. Cuando jkit está instalado, Editora
   se lo pregunta al propio jkit (`jkit status`), para que el editor, tus shells y la CI coincidan;
   sin jkit, Editora lee el `.sdkmanrc`.
3. Tu propia elección en Ajustes (el **JDK predeterminado** de arriba), si no el `PATH`.

El JDK que se encuentra así ejecuta Ejecutar y Depurar de Java, las compilaciones de Maven y Gradle y el
servidor de lenguaje de Java; el Maven, Gradle o sbt ejecuta las compilaciones de ese proyecto cuando
no tiene wrapper. Las versiones se buscan entre lo que instalaron jkit y SDKMAN
y cualquier otro JDK de la máquina. Cuando el proyecto indica una que no está
instalada, la línea de estado lo dice una vez; **Toolchain Java: Instalar las herramientas del proyecto**
(`toolchain.installProjectTools`) la instala con `jkit sync`.

**Toolchain Java: Elegir el JDK del proyecto…** (y Maven, Gradle, sbt, GraalVM) elige una
instalación y pregunta dónde guardar la elección: `jkit.toml` (escrito por `jkit pin`,
lo lee jkit en todas partes), `.sdkmanrc` o los ajustes de proyecto de Editora. Un
`jkit.toml` nuevo sustituye para jkit a los `.sdkmanrc`, `.tool-versions` y
`.java-version` de la carpeta, así que primero se copian en él las versiones que fijaban.
Elegir **El mío (Ajustes)** quita la elección del proyecto de los tres.

### jkit

[jkit](https://jkit-project.dev/) instala JDK, Maven, Gradle y
sbt y cambia entre ellos. Editora lo maneja mediante su salida `--json`: cada comando de jkit está en la
paleta de comandos bajo **Toolchain Java**, y en **Herramientas ▸ Toolchain Java**.
Están activos en la ventana Sin proyecto y en un proyecto en el que se encontró Maven, Gradle,
sbt, Mill, Scala CLI o una compilación de Clojure; en cualquier otro proyecto aparecen
en gris.

| Comando | jkit |
| --- | --- |
| Instalar un JDK / GraalVM / Maven / Gradle / sbt con jkit… | `jkit search`, `jkit install` |
| Sincronizar el proyecto con jkit | `jkit sync` (primero una prueba en seco; las compilaciones que jkit no puede verificar, solo si lo indicas) |
| Mostrar el estado de jkit | `jkit status`: la versión fijada de cada herramienta, lo que elige y las sugerencias de jkit |
| Actualizar las instalaciones de jkit | `jkit upgrade` (la compilación más reciente de cada versión instalada) |
| Mostrar las instalaciones de jkit… / Elegir el predeterminado de jkit… / Quitar una instalación de jkit… | `jkit list`, `jkit use --global`, `jkit remove` |
| Quitar compilaciones antiguas de jkit… | `jkit prune` |
| Ajustes de jkit… / Elegir el proveedor de JDK o GraalVM predeterminado de jkit… / Alternar el cambio de jkit al hacer cd | `jkit config` |
| Comprobar la configuración (y la red) de jkit | `jkit doctor` |
| Añadir jkit a mi shell… | `jkit hook --install` |
| Actualizar jkit | `jkit self-update` |

**Ajustes → Herramientas de compilación → jkit** define el programa jkit (en blanco busca `jkit` en el
`PATH`), muestra si se encontró y enlaza a **Ajustes de jkit…** y
**Comprobar configuración**. Los ajustes propios de jkit (los proveedores predeterminados, el cambio al hacer `cd`)
están en el `~/.jkit/config.toml` de jkit; un valor definido por una variable de entorno
tiene prioridad allí y se muestra, pero no se puede cambiar. La sección
Herramientas de compilación de [Doctor](/docs/doctor) tiene una fila de jkit con el primer problema que encuentra `jkit doctor`.
Editora necesita jkit 0.4.0 o posterior para sus ajustes y para **Actualizar jkit**; un jkit
más antiguo lo indica.

En un [proyecto remoto](/docs/remote#allowing-a-host-to-run-commands), las compilaciones y las ejecuciones de pruebas de Maven,
Gradle, npm, Cargo y Go se inician en el host, por la misma
conexión SSH, con salida y Detener como en una compilación local (la consola Salida
no acepta entrada: una compilación no es interactiva). Los wrappers se buscan en el
host, y Java es el propio del host (o la **Carpeta del JDK** definida para ese host en
Ajustes → Remoto), nunca el JDK predeterminado local. También se puede definir un comando de **Maven**
por host allí, junto a la carpeta del JDK, para un host cuyo `PATH` encuentra el
`mvn` equivocado o ninguno.

Un proyecto cuyas herramientas [se ejecutan en un contenedor](/docs/remote#tools-in-a-container)
o, en Windows, [en una distribución de WSL](/docs/remote#tools-in-wsl-windows) ejecuta
allí sus compilaciones y sus ejecuciones de pruebas de la misma forma, con los wrappers, Java y el
entorno que hay dentro. El wrapper que se ejecuta allí es el `./mvnw` o el
`./gradlew` POSIX, también cuando Editora se ejecuta en Windows.

La detección analiza directamente el archivo marcador, sin lanzar un shell ni añadir ninguna
dependencia, así que es instantánea y funciona sin conexión. Activa o desactiva cada una en **Ajustes → Herramientas
de compilación**.

La tarjeta de cada herramienta tiene allí un campo **Comando personalizado** con **Examinar…** y una
línea **Detectado** para el programa que usa una ejecución cuando el proyecto no tiene wrapper:
el comando personalizado, o si no el comando propio de la herramienta. Por ejemplo *mvn: encontrado
(/usr/bin/mvn)* o *gradle: no encontrado*. Un comando personalizado mal escrito se guarda igualmente;
la línea muestra que no se encuentra. Debajo, **Proyecto** indica si el
proyecto del archivo activo usa la herramienta y, para Maven y Gradle, qué programa ejecuta
de verdad una compilación del proyecto: *./mvnw (de confianza)*, *./mvnw (aún sin confianza)*, *mvn
en el PATH*, o el comando personalizado. La sección Herramientas de compilación de [Doctor](/docs/doctor)
dice lo mismo. La fila del comando aparece en gris mientras esa herramienta está desactivada.

La misma página tiene **Compilar antes de ejecutar y depurar** (activado): en un proyecto Maven o Gradle,
Ejecutar, **Depurar: Depurar clase principal…** y Depurar en una configuración de ejecución
compilan primero con la herramienta de compilación (`compile` o `compileJava`, o la variante de pruebas para
una clase de `src/test`), como se describe en
[Ejecutar la clase principal de un proyecto](/docs/run-debug#running-a-projects-main-class).
Una configuración de ejecución con su propio paso previo al lanzamiento ejecuta ese paso en su lugar.
Si lo desactivas, Ejecutar lanza lo que haya en `target/classes`, mientras que Depurar compila
con el servidor de lenguaje de Java.

Depurar en un archivo (**Depurar: Iniciar / Continuar** en un archivo Java, o el
▶ Depurar del margen) siempre compila con el servidor de lenguaje de Java, y se detiene ante errores de
compilación. En un
proyecto Gradle el servidor de lenguaje escribe sus clases en `bin/` dentro de la carpeta
del proyecto, así que añade `bin/` a tu `.gitignore`. Los daemons de Gradle que arranca para
sus importaciones se detienen tras 10 minutos de inactividad.

## Clojure

Un `deps.edn` tiene una ventana de tareas **Clojure CLI**. Un alias con `:main-opts` se
lista como `-M:<alias>`, uno con `:exec-fn` como `-X:<alias>`, y uno que solo tiene
`:ns-default` como la herramienta `-T:<alias>`; un alias que solo añade dependencias o
rutas no ejecuta nada por sí mismo y no se lista. Después vienen los comandos propios de la CLI:
descargar las dependencias (`clojure -P`), imprimir el árbol y la lista de dependencias,
e imprimir el classpath.

Un `project.clj` tiene una ventana **Leiningen** con las tareas habituales de `lein`. Un
`project.clj` es código Clojure, así que sus alias y las tareas de sus plugins no
se leen; ejecútalos con *Ejecutar personalizado…*.

Un `bb.edn` tiene una ventana **Babashka** con una entrada por cada tarea de su `:tasks`,
en el orden del archivo, que se ejecuta como `bb run <task>`. Las tareas privadas (un nombre que empieza por `-`)
se omiten, igual que las omite `bb tasks`.

Las tres herramientas ejecutan `clojure`, `lein` y `bb` desde tu `PATH`, o el
comando personalizado de sus tarjetas de Ajustes. Sus tareas de pruebas envían la salida a la consola Salida;
la ventana Resultados de pruebas no lee la salida de los ejecutores de pruebas de Clojure. Cómo ejecutar y
depurar un único archivo de Clojure se explica en
[Archivos de Clojure](/docs/clojure#running).

## npm y otros gestores de paquetes

Los scripts de `package.json` están en la ventana de herramientas **Scripts del paquete**
(`tool.npm`). Cada fila muestra el nombre de un script; pasa el puntero por encima para ver el comando que
ejecuta. Ejecuta uno con doble clic o Enter. Los scripts se ejecutan como
`<manager> run <name>`, donde el gestor es el que usa el proyecto:

1. el campo `packageManager` de `package.json` (por ejemplo `"pnpm@9.12.0"`);
2. si no, el archivo de bloqueo: `pnpm-lock.yaml` → pnpm, `yarn.lock` → yarn, un archivo de bloqueo
   de `bun` → bun;
3. si no, npm.

En un **workspace** (un monorepo), un paquete miembro no tiene archivo de bloqueo propio, así que
Editora sube hasta la raíz del workspace que tiene el campo `packageManager`,
el archivo de bloqueo o un `pnpm-workspace.yaml`, y se detiene en la raíz del proyecto. Por tanto, un miembro
de un workspace de pnpm ejecuta pnpm, no npm, y nunca se le ofrece
`npm install`. `install` desde un miembro se ejecuta en la carpeta del miembro; pnpm, yarn
y npm 7 o posterior encuentran la raíz del workspace por sí mismos. Las configuraciones de ejecución
de tipo npm usan el mismo gestor.

Sus comandos son **Scripts del paquete: Mostrar acciones** (`npm.showActions`),
**Scripts del paquete: Ejecutar tarea personalizada…** (`npm.runCustom`), **Scripts del paquete:
Detener** (`npm.stop`), **Scripts del paquete: Repetir última ejecución** (`npm.rerunLast`) y
**Scripts del paquete: Actualizar package.json** (`npm.refresh`). **Ver: Alternar
Scripts del paquete** (`view.toggleNpmSupport`) activa o desactiva la ventana, su ventana emergente de acciones
y su pestaña de Salida.

La tarjeta **Node.js** de **Ajustes → Herramientas de compilación**, justo
encima de la tarjeta de npm, tiene el campo **Node.js**: el Node.js para Ejecutar, los scripts de npm,
Depurar, los servidores de lenguaje y los scripts HTTP. Si lo dejas en blanco, Editora usa `node`
de tu `PATH`. El `.nvmrc` o `.node-version` de un proyecto tiene prioridad sobre el campo
cuando nvm tiene esa versión (consulta
[Qué Node.js se ejecuta](/docs/javascript-typescript#running)). La tarjeta se puede editar
mientras la depuración de JavaScript está desactivada.

La tarjeta de npm de la misma página indica el gestor
que usa el proyecto activo y por qué, por ejemplo *pnpm (pnpm-lock.yaml)*. Su
**Comando personalizado** solo se aplica cuando indica ese mismo gestor, o es un
script envoltorio tuyo; un comando personalizado de `npm` no hace que un proyecto de pnpm o yarn
ejecute npm.

La ventana siempre muestra el `package.json` propio del proyecto: abrir un archivo dentro de
`node_modules` no la cambia a los scripts de esa dependencia.

![package.json abierto junto a la ventana de herramientas Scripts del paquete: la raíz de compilación de npm, un campo de filtro, la sección Scripts con start, build, test y lint, y una sección Comunes con install y ci](/screenshots/docs/package-scripts.png "Scripts del paquete lista los scripts del package.json del proyecto, más install y ci; un doble clic ejecuta uno.")

**Cuando falta algo,** la consola Salida explica cómo arreglarlo en lugar de
mostrar un error de Java:

- si falta npm, dice que instales Node.js (npm viene con él);
- si falta pnpm o yarn, dice qué archivo lo pidió, y que ejecutes
  `corepack enable` (corepack viene con Node.js) o lo instales;
- si falta bun, dice que lo instales desde bun.sh;
- un script que falla mientras el paquete no tiene `node_modules` sugiere ejecutar
  primero `<manager> install`;
- un `package.json` que no se puede leer indica dónde está el error.

Las ejecuciones van a la pestaña **Scripts del paquete** de la ventana Salida, que muestra
los colores que imprime el script y el Node.js con el que se ejecuta, como
**Node.js 24.18.1**. La pestaña, y la consola Ejecutar de una configuración de script de npm,
empiezan con la línea de comandos que se ejecuta, y la barra de estado indica
el gestor que se ejecutó, por ejemplo *pnpm finalizó correctamente*.

Los scripts usan el mismo Node.js que [Ejecutar](/docs/javascript-typescript#running): la
carpeta de ese Node.js va primero en el `PATH` del script, y se ejecuta el npm que está a su lado.
Así que el `node` al que llaman los propios comandos de un script es también el mismo Node.js. Detener
envía primero Ctrl+C (SIGINT), para que el script y sus procesos hijos puedan hacer
limpieza.

## Más sobre compilaciones

- [Maven](/docs/maven): la ventana de herramientas de Maven: lo que lee el árbol, perfiles, módulos, cada objetivo de plugin, el menú Compilación y la consola Salida, proyectos Maven nuevos y actualización de versiones.
- [Ejecutor de pruebas](/docs/test-runner): ejecuta y depura pruebas desde el margen o la ventana Resultados de pruebas, con resultados en vivo, repetición de los fallos, y Java, Python, JavaScript, Go, Rust y otros frameworks.

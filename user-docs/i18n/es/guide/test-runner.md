---
title: Ejecutor de pruebas
description: "Ejecuta y depura pruebas desde el margen o la ventana Resultados de pruebas, con resultados en vivo, repetición de los fallos, y Java, Python, JavaScript, Go, Rust y otros frameworks."
source: 4c66ff6da0f9
---

Forma parte de [Herramientas de compilación](/docs/build-tools).

Ejecutar la tarea de **pruebas** de una herramienta de compilación, desde el árbol de tareas, la paleta
(`test.run`) o un icono del margen, se intercepta y se muestra en una ventana de herramientas dedicada, **Resultados
de pruebas** (`M-g e` en el mapa de teclado de Emacs), en lugar de solo como texto en bruto en la consola. Se sigue ejecutando el mismo
proceso único, y su salida en bruto sigue llegando a la consola Salida.

La ventana muestra una cabecera de estado con los recuentos de superadas / fallidas / omitidas, una barra de progreso
y el tiempo transcurrido, sobre un árbol de suites y pruebas. Al seleccionar una prueba se muestra su
mensaje de fallo, su traza de pila y la salida capturada en el panel de detalle, con
**marcos de pila en los que se puede hacer clic**. Un doble clic o `Enter` en una prueba salta a su
código fuente. Un clic derecho en una fila de prueba ofrece **Ir a la prueba**, **Reejecutar esta prueba**
y **Depurar esta prueba**; en una fila de clase, **Ir a la clase de prueba**, **Reejecutar esta
clase** y **Depurar esta clase**. La entrada de depuración aparece donde el depurador de Java
está disponible. Las mismas filas se ejecutan desde el teclado sobre la prueba seleccionada:
`test.goToSelected`, `test.rerunSelected` y `test.debugSelected`. Los
botones de filtro son `test.togglePassed`, `test.toggleFailed` y
`test.toggleSkipped`, `test.toggleFollow` mantiene a la vista el resultado más reciente, y
`test.findInOutput` busca en la salida de la prueba seleccionada. La salida, el mensaje de fallo y la traza de pila de una prueba se
conservan hasta 200.000 caracteres; a partir de ahí se muestran el principio y el final, con
una línea entre ellos que dice cuánto se dejó fuera.

Los resultados se analizan según la herramienta: Maven y Gradle leen los informes XML de JUnit a medida que
se escriben (también se lee un `<reportsDirectory>` de Surefire o Failsafe del propio pom, o
de su padre), Go usa `go test -json`, npm lee TAP cuando el
reporter lo emite, y Cargo analiza la salida de libtest. Para `node --test`, Resultados de pruebas también lee
la salida predeterminada propia de node:test, así que `"test": "node --test"` llena el árbol sin
ninguna opción de reporter. En la salida TAP, un bloque `describe` es un grupo, no una prueba fallida,
y un fallo muestra su error y su pila.

Un archivo de pruebas que *Ejecutar archivo* o *Ejecutar prueba en el cursor* ejecuta con su propio ejecutor
también llena Resultados de pruebas, mientras la consola Ejecutar muestra el informe habitual del ejecutor:

| Ejecutor | Cómo lo lee Resultados de pruebas |
| --- | --- |
| Jest | `--json --outputFile`, cuando termina la ejecución |
| Vitest | su reporter `json` junto al predeterminado, cuando termina la ejecución |
| Deno | `deno test --junit-path`, cuando termina la ejecución |
| RSpec | `--format json --out` junto al formato de consola que indica tu `.rspec` (si no, `progress`), cuando termina la ejecución |
| Minitest, `bin/rails test` | la consola detallada (`-v`), prueba a prueba |
| PHPUnit | `--log-junit`, cuando termina la ejecución |
| ExUnit | `mix test --trace`, prueba a prueba |
| `dart test`, `flutter test` | `--file-reporter json:`, cuando termina la ejecución |
| GoogleTest | `--gtest_output=xml:`, cuando termina la ejecución |
| Catch2 | su reporter XML junto al de consola (Catch2 2: solo el reporter XML), cuando termina la ejecución |
| doctest | su reporter XML, cuando termina la ejecución (la consola dice poco) |

Una fila abre su prueba donde falló, si no donde está declarada. **Reejecutar pruebas
fallidas** y **Reejecutar esta prueba** acotan la ejecución del archivo con el
filtro propio del ejecutor: `-t` para Jest y Vitest, `--filter` para Deno y PHPUnit, `--example`
para RSpec, `-n` para Minitest, `--only test:` para ExUnit, `--name` para Dart,
`--gtest_filter` para GoogleTest, una especificación de prueba para Catch2 y `--test-case` para
doctest. Un programa de pruebas de C o C++ se vuelve a compilar antes de ellas
([C & C++](/docs/c-cpp#tests)).
*Ejecutar archivo* en un archivo de pruebas de Dart ejecuta `dart test` (`flutter test` en un
paquete de Flutter). Las pruebas de sbt, Mill y Scala CLI aún no
se leen: su salida se queda en la consola Salida. Donde no hay un formato estructurado disponible, la
ventana lo indica y remite a la consola Salida.

En una ejecución de JVM sin filtrar, Editora examina de antemano las fuentes de pruebas del proyecto y
**precarga en gris la lista completa esperada**, y cambia cada entrada a verde o
rojo a medida que llegan los resultados, así que una ejecución larga se lee como una barra de progreso en lugar de clases
que aparecen ya terminadas. Las pruebas parametrizadas y dinámicas se dejan fuera de la
precarga, ya que sus ids de caso se generan en tiempo de ejecución.

![La ventana de herramientas Resultados de pruebas tras una ejecución de Maven: 9 de 9 pruebas superadas con una barra verde completa y 2.0 s, un campo de filtro, el árbol de métodos de ShelfTest, cada uno marcado con su tiempo, y el resumen de la ejecución a la derecha: 9 superadas, 0 fallidas, 0 omitidas](/screenshots/docs/test-results.png "Resultados de pruebas tras una ejecución de pruebas de Maven: los recuentos en la cabecera, cada prueba en el árbol.")

Una prueba que Surefire volvió a ejecutar (`rerunFailingTestsCount`) muestra sus reintentos: una
prueba que pasó en un reintento se marca como **inestable ×n**, una que falló en todos los intentos como
**reintentado ×n**, y el panel de detalle contiene la traza de cada intento. Un filtro que
no coincide con nada, como un `-Dtest=` escrito a mano en *Ejecutar personalizado…*, muestra
*Ninguna prueba coincidió con el filtro: no se ejecutó nada* en lugar de una compilación fallida.

Las clases y los métodos de prueba de JUnit también tienen un **icono de ejecución en el margen** (con una
información emergente que indica lo que ejecuta), y el menú contextual de un archivo de pruebas ofrece **Ejecutar
pruebas** para toda la clase. `test.runAtCaret` y `test.runClassAtCaret` hacen lo
mismo desde el teclado (`test.debugClassAtCaret` depura la clase), y `test.rerun`, `test.rerunFailed` y `test.stop`
controlan la ejecución. Estos iconos de JUnit en el margen necesitan un proyecto de Maven o Gradle
detectado. Los archivos de pruebas de Kotlin y Groovy también los tienen: una prueba de JUnit en Kotlin puede
tener un nombre entre comillas invertidas (``fun `adds a book`()``), los métodos de característica de una especificación de Spock
(`def "adds a book"()`) son pruebas, y una spec de Kotest (`StringSpec`,
`FunSpec`, `DescribeSpec` y los demás estilos de spec) se ejecuta como una clase completa (consulta
[Pruebas de Kotlin](/docs/kotlin#tests) y [Pruebas de Groovy](/docs/groovy#tests)).
Los archivos de pruebas de Python tienen los suyos, uno por prueba (consulta
[Pruebas de Python](#python-tests)). Un archivo de pruebas de JavaScript o TypeScript tiene un ▶ para
todo el archivo, que lo ejecuta con Jest, Vitest, Deno o `node --test` (consulta
[Pruebas de JavaScript y TypeScript](/docs/javascript-typescript#tests)); sus
resultados se pueden volver a ejecutar de prueba en prueba o solo los fallidos.

**Ejecutar prueba en el cursor** (`test.runAtCaret`) también ejecuta una sola prueba en los demás
archivos de pruebas que Editora depura en el cursor, sin el depurador: ejecuta el archivo como lo hace
*Ejecutar archivo*, acotado a la prueba en la que está el cursor (todo el archivo cuando el
cursor no está en ninguna). Eso es una prueba de Go (`-test.run`), un `#[test]` de Rust (su ruta,
exacta), un `test` o `group` de Dart (`dart test --plain-name`), una prueba de `node:test`
(`--test-name-pattern`, en Resultados de pruebas), una prueba de Deno, una prueba de Jest o Vitest,
un ejemplo de RSpec (`rspec file:line`), una prueba de Minitest (`bin/rails test file:line`
en una aplicación Rails; si no, `-n`), una prueba de PHPUnit (`--filter`), una prueba de ExUnit
(`mix test file:line`) y una prueba de C# (`dotnet test --filter`). Su salida
va adonde va la de *Ejecutar archivo*: la consola Ejecutar, y Resultados de pruebas para todos
estos ejecutores menos Go, Rust y C#.

Las pruebas en **clases anidadas** tienen sus propios iconos: un método dentro de una clase
`@Nested` de JUnit, o dentro de una clase de pruebas anidada estática, tiene un ▶, y también lo tiene
la propia clase anidada. Ejecutar y Depurar se refieren a la clase anidada como
`Outer$Inner`, así que solo se ejecutan las pruebas de esa clase. Una clase cuyas pruebas están todas en
clases anidadas se marca de la misma forma.

**Depurar prueba en el cursor** (`test.debugAtCaret`) y el menú contextual de los resultados de pruebas
lanzan el método o la clase de JUnit seleccionados mediante Maven o Gradle con su JVM
suspendida, y después conectan automáticamente el depurador de Java de Editora. Esto necesita el
mismo adaptador de depuración de Java que la depuración normal de Java. Con Maven, Editora elige un
puerto de loopback libre antes del lanzamiento, lo pasa en `-Dmaven.surefire.debug`
y se conecta en cuanto la JVM bifurcada escucha en él, porque Surefire 3 imprime
el aviso "Listening for transport" de JDWP solo después de que se haya ejecutado la prueba. Mientras
espera, la cabecera de Resultados de pruebas muestra *Depuración: esperando a que la JVM de prueba abra el
puerto N…*, y **Depurar: Detener** (`debug.stop`) termina la ejecución de Maven antes de que exista una sesión. Tras
60 s sin nadie escuchando, el estado lo indica y remite a la ventana Salida. Una
bifurcación posterior de la misma ejecución (varias bifurcaciones, repeticiones) se conecta después de que
termine la primera; las bifurcaciones se depuran de una en una. La JVM de prueba imprime una
línea "Debugger failed to attach: handshake failed" en la consola Salida: es
la comprobación de puerto de Editora, no un error. Gradle conserva su propio aviso. En un archivo de pruebas de JavaScript o TypeScript,
Depurar prueba en el cursor depura la prueba del cursor con su ejecutor (consulta
[Depurar JavaScript y TypeScript](/docs/javascript-typescript#debugging)). En un archivo de pruebas de Go depura la
función de prueba del cursor con Delve, y en una función `#[test]` de Rust, esa
prueba sola con CodeLLDB (consulta [Depurar Go](/docs/go#debugging) y
[Depurar Rust](/docs/rust#debugging)).

## Testcontainers

Las pruebas de JUnit que usan [Testcontainers](https://testcontainers.com) no necesitan nada
de Editora más allá de lo que necesita cualquier prueba de Maven o Gradle: la herramienta de compilación las
ejecuta, Testcontainers arranca sus contenedores, y Resultados de pruebas, el ▶ del margen y
Ejecutar y Depurar prueba en el cursor funcionan como con cualquier otra prueba. Lo que sí necesitan
es un motor de contenedores al que Testcontainers pueda llegar: Docker, o Podman con su socket de
API activado (`systemctl --user enable --now podman.socket` en Linux).

La JVM de prueba recibe el entorno de Editora, con el `PATH` de tu shell de inicio de sesión añadido,
pero no las demás variables que definen los archivos de inicio de tu shell. Si se inicia desde una
terminal, Editora transmite `DOCKER_HOST` y las demás variables `TESTCONTAINERS_`.
Si se inicia desde el escritorio, no las tiene, así que un socket de Podman definido solo
en `DOCKER_HOST` no se encuentra. Pon el socket en `~/.testcontainers.properties`
en su lugar, que Testcontainers lee se haya iniciado como se haya iniciado la JVM:

```properties
docker.host=unix:///run/user/1000/podman/podman.sock
```

Usa tu propio id de usuario en lugar de `1000` (`id -u`). Docker Desktop, y el
propio socket de Docker en Linux, no necesitan ningún ajuste.

La primera ejecución descarga cada imagen, lo que puede llevar un rato. Testcontainers registra la
descarga y el arranque del contenedor mediante SLF4J, así que un `slf4j-simple` con ámbito de prueba
los muestra en la consola Salida, mientras Resultados de pruebas espera el primer
resultado. Marca la clase con `@Testcontainers(disabledWithoutDocker = true)` para que
se omita, en lugar de fallar, en una máquina sin ningún motor en marcha.

![Resultados de pruebas tras una ejecución de Maven de ShelfTest, cuyas pruebas usan PostgreSQL en un contenedor: 1 de 7 pruebas fallidas, 5 superadas, 1 fallida y 1 omitida. La prueba que falla está seleccionada, y el panel de detalle muestra su aserción, se esperaba 0.00 pero era 0. El editor de arriba tiene la clase @Testcontainers y su campo PostgreSQLContainer.](/screenshots/docs/test-results-testcontainers.png "Una clase de pruebas de Testcontainers en Resultados de pruebas: el contenedor arranca una vez y después se va rellenando el resultado de cada prueba.")

`samples/tests/testcontainers/` en el árbol de código fuente es un proyecto Maven cuyas pruebas
se ejecutan contra PostgreSQL de esta forma.

## Pruebas de Python

Las pruebas de Python no necesitan herramienta de compilación. Un archivo de pruebas (`test_*.py` o `*_test.py`) tiene
un ▶ en cada prueba que recogería pytest: cada función `test`, cada clase llamada
`Test…` o que deriva de `unittest.TestCase`, y cada uno de sus métodos `test`.
La primera línea tiene un ▶ más, **Ejecutar las pruebas de este archivo**. Ejecutar archivo
(`file.run`) en un archivo de pruebas ejecuta sus pruebas en lugar del archivo. El menú
contextual ofrece **Ejecutar esta prueba** o **Ejecutar pruebas**, y **Ejecutar prueba en el cursor**
(`test.runAtCaret`) y **Ejecutar clase de prueba en el cursor** (`test.runClassAtCaret`)
funcionan desde el teclado. **Ejecutar pruebas** (`test.run`) ejecuta todas las pruebas del
proyecto cuando hay un archivo de Python delante, o cuando no se encuentra ninguna herramienta de compilación y la
raíz del proyecto tiene un `pyproject.toml`, `setup.py`, `setup.cfg`, `pytest.ini`,
`tox.ini` o `conftest.py`.

Las pruebas se ejecutan con el mismo Python que Ejecutar (consulta
[Scripts de Python](/docs/python#running)), con la raíz del proyecto y su carpeta
`src/` en el `PYTHONPATH`:

- **Con pytest** instalado para ese Python, Editora ejecuta `python -m pytest`
  desde la raíz del proyecto (la carpeta del archivo cuando no hay proyecto) y lee
  su informe XML de JUnit en Resultados de pruebas. Las ubicaciones de los fallos, como
  `tests/test_cart.py:14`, son enlaces en los que se puede hacer clic.
- **Sin pytest**, las pruebas escritas con `unittest.TestCase` se ejecutan con el propio
  `python -m unittest` de Python, desde la carpeta del archivo de pruebas (una ejecución de todo el proyecto,
  desde la carpeta `tests` del proyecto, si no desde su raíz), y la línea de estado lo
  indica. Sus resultados llenan Resultados de pruebas a medida que se imprimen.
- **En otro caso**, la línea de estado indica el Python y cómo instalar pytest
  en él, por ejemplo `.venv/bin/python -m pip install pytest`.

La salida del comando llega a la consola **Ejecutar**, que empieza con la
línea de comandos; Detener allí o en Resultados de pruebas detiene las pruebas. **Reejecutar pruebas
fallidas** (`test.rerunFailed`) ejecuta solo las pruebas que fallaron, y
**Reejecutar esta prueba**, **Ir a la prueba** y **Reejecutar pruebas** (`test.rerun`) funcionan como
con JUnit; **Repetir última** en la ventana Ejecutar también repite la ejecución de pruebas.
**Depurar esta prueba** y Depurar prueba en el cursor se describen en
[Depuración](/docs/debugging). Con el ejecutor de pruebas desactivado, las pruebas de Python
se siguen ejecutando, solo en la consola Ejecutar.

Activa o desactiva toda la función en **Ajustes → Herramientas de compilación**
(`view.toggleTestRunner`). Está desactivada en el [modo de interfaz simple](/docs/workspace).

## Cobertura de código

Editora muestra la cobertura que miden tus propias herramientas: lee los informes que
escriben, y **Ejecutar pruebas con cobertura** puede hacer que escriban uno. Cada archivo que cubre un informe
tiene una franja fina en el margen, antes de las barras de cambios de Git:

- **verde**: las pruebas ejecutaron la línea;
- **ámbar**: la línea se ejecutó, pero algunas de sus ramas nunca;
- **rojo**: las pruebas nunca ejecutaron la línea.

Pasa el puntero sobre una franja para ver qué significa. La barra de estado muestra la proporción de
líneas cubiertas del archivo, como **Cobertura 82 %**. Su información emergente da los recuentos, y
un clic en ella va a la siguiente línea roja o ámbar
(**Cobertura: Ir a la siguiente línea sin cubrir**, `coverage.nextUncoveredLine`,
volviendo al principio al llegar al final).

Editora busca los informes en la carpeta del proyecto, y en cada carpeta justo
debajo de ella (un módulo de Maven, un subproyecto de Gradle, un paquete de un monorepo), donde
las herramientas habituales los escriben por defecto:

| Formato | Lo escribe | Se busca en |
|---|---|---|
| LCOV | Jest, Vitest, c8, nyc, Karma, Dart y Flutter, `cargo llvm-cov --lcov` | `coverage/lcov.info`, `lcov.info`, `coverage/lcov/lcov.info` |
| Cobertura XML | coverage.py (`coverage xml`, `pytest --cov-report=xml`), el reporter cobertura de Jest | `coverage.xml`, `coverage/cobertura-coverage.xml`, `cobertura.xml`, `target/site/cobertura/coverage.xml` |
| JaCoCo XML | Maven y Gradle con JaCoCo, Kover | `target/site/jacoco/jacoco.xml`, `target/site/jacoco-aggregate/jacoco.xml`, `build/reports/jacoco/test/jacocoTestReport.xml`, `build/reports/kover/report.xml` |
| Perfil de cobertura de Go | `go test -coverprofile=…` | `coverage.out`, `cover.out`, `coverage.txt`, `c.out` |

Varios informes se combinan: una línea cuenta como ejecutada si algún informe dice que
se ejecutó. Las rutas relativas de un informe pertenecen a la carpeta para la que se escribió (el
módulo o paquete cuyo `coverage/` o `target/` lo contiene): una ruta de LCOV es un archivo de esa
carpeta, y una ruta de JaCoCo, Cobertura o Go solo coincide con archivos de esa
carpeta. Así, el `src/index.ts` de dos paquetes conserva cada uno su propia cobertura. Un perfil de Go
nombra los archivos por su ruta de importación, y Editora asigna esas rutas a archivos usando el
módulo de `go.mod`.

Los informes se vuelven a buscar cuando termina una ejecución de pruebas, cuando la ventana vuelve
al primer plano, cuando cambias de pestaña (como mucho cada pocos segundos) y con
**Cobertura: Recargar** (`coverage.reload`), que además dice lo que encontró. Un
informe que no ha cambiado no se vuelve a leer. En un proyecto en otro ordenador (por
SSH) se busca una vez al abrirlo; después, solo cuando termina una ejecución de pruebas y
con **Cobertura: Recargar**, ya que allí cada búsqueda supone un viaje de ida y vuelta por cada sitio. Una búsqueda
lee como mucho 256 MB de informes, cada uno de hasta 128 MB. Las franjas se mueven con las líneas que
insertas o eliminas, y se quedan en esas líneas al guardar. Una línea que escribiste después
del informe no tiene franja. En cuanto guardas un archivo más reciente que el informe, sus
franjas se atenúan hasta que las pruebas se vuelven a ejecutar.

### Ejecutar pruebas con cobertura

**Ejecutar pruebas con cobertura** (`test.runWithCoverage`, en **Ejecutar → Compilación**) ejecuta las
pruebas del proyecto mediante su herramienta de compilación midiendo la cobertura, sin necesitar ningún
cambio en el proyecto. Sus resultados llenan Resultados de pruebas como de costumbre, y el margen
muestra la cobertura cuando termina la ejecución, también cuando Resultados de pruebas está desactivado u ocupado con
otra ejecución.

| Herramienta de compilación | Cómo | Informe |
|---|---|---|
| Maven | JaCoCo nombrado por completo alrededor de `test` (`-Dmaven.test.failure.ignore=true org.jacoco:jacoco-maven-plugin:0.8.16:prepare-agent test …:report`) | `target/site/jacoco/jacoco.xml` |
| Gradle (7 o posterior) | JaCoCo aplicado por un script de inicialización que Editora escribe en su carpeta de configuración, para cada proyecto con el plugin de Java | `build/reports/jacoco/test/jacocoTestReport.xml` |
| Go | `go test ./... -coverprofile=coverage.out` | `coverage.out` |
| npm | `npm run test -- --coverage`, que Jest acepta | `coverage/lcov.info` |

- **Maven con pruebas que fallan** escribe igualmente el informe: la ejecución continúa hasta
  `jacoco:report` tras una prueba fallida. Resultados de pruebas muestra los fallos, leídos
  de los informes de Surefire, aunque Maven termine con BUILD SUCCESS.
- **Vitest** escribe LCOV solo cuando su configuración lo pide:
  `coverage: { reporter: ['text', 'lcov'] }`.
- **Otras herramientas** no pueden hacerlo sin cambios en el proyecto, y el comando lo indica.
  Para Cargo, `cargo llvm-cov --lcov --output-path lcov.info` escribe un informe
  que Editora lee.
- **Python:** ejecuta pytest con pytest-cov (`pytest --cov --cov-report=xml`).
- **Gradle en un host remoto** no se ofrece, ya que el script de inicialización está en esta
  máquina.
- **Cobertura desactivada:** el comando te pide que la actives primero.

Desactiva la cobertura en **Ajustes → Herramientas de compilación → Mostrar cobertura de código**, o con
**Cobertura: Alternar cobertura** (`coverage.toggle`). La cobertura necesita un proyecto
abierto, y un informe guardado en otro sitio no se encuentra.

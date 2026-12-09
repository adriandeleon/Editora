---
title: Maven
description: "La ventana de herramientas de Maven: lo que lee el árbol, perfiles, módulos, cada objetivo de plugin, el menú Compilación y la consola Salida, proyectos Maven nuevos y actualización de versiones."
source: 44eb6b318416
---

Forma parte de [Herramientas de compilación](/docs/build-tools).

![La ventana de herramientas de Maven junto a un pom.xml abierto: una barra de herramientas, la raíz de compilación marcada De confianza, un campo de búsqueda, las fases del ciclo de vida de clean a deploy, y los perfiles del proyecto](/screenshots/docs/maven.png "La ventana de herramientas de Maven lista las fases del ciclo de vida y los perfiles que declara el pom.")

## Lo que lee el árbol

El árbol se construye a partir del `pom.xml` más cercano **combinado con la cadena de `<parent>`
que se encuentra junto a él en el disco**, seguida mediante `<relativePath>` (el valor predeterminado de Maven,
`../pom.xml`) mientras el archivo esté dentro del proyecto abierto y sus
coordenadas sean las que indica el hijo. En la disposición multimódulo habitual, los
perfiles, los plugins y `<pluginManagement>` se declaran una vez en el padre, así que
el árbol de un módulo incluye los perfiles y los plugins de su padre, una
entrada de `pluginManagement` tiene un grupo de objetivos titulado *(gestionado)*, y una
versión de plugin escrita como `${property}` se resuelve con las propiedades combinadas, así que
la lista de objetivos se lee de la versión que ejecuta la compilación. No es un
pom efectivo: no se lee nada de un repositorio, y un padre que no está en el
disco dentro del proyecto no aporta nada.

Una ejecución vinculada con un id propio se ejecuta como `prefix:goal@id`, así que un plugin
vinculado dos veces ejecuta la ejecución que elegiste, no las dos. Un pom que no se puede analizar
conserva la sección **Ciclo de vida**, así que `clean` o `compile` siguen funcionando, y muestra
el error de análisis bajo el árbol con un enlace **Abrir pom.xml**. **Ejecutar** en la
pequeña barra de herramientas aparece en gris hasta que se selecciona una fila de tarea y mientras se ejecuta una compilación.
En el [modo de interfaz simple](/docs/workspace-layout#focus-modes) las herramientas de compilación están desactivadas, y
un comando de compilación lo indica.

## Perfiles

Cada `<profile>` es un interruptor de **tres estados**. El primer clic lo activa
(`-Pid`); el segundo lo desactiva aunque Maven lo fuera a activar por sí solo
(`-P!id`); el tercero lo deja como dice el pom. La fila de un perfil indica por qué Maven
lo activaría sin `-P`: *activo salvo que otro perfil lo esté*
(`activeByDefault`), o su condición `<activation>` (`jdk [17,)`, `os linux`,
`property env.CI`, `file exists src/main/native`). Un perfil que tu
`~/.m2/settings.xml` lista en `<activeProfiles>` aparece marcado y
bloqueado: está activo diga lo que diga la línea de comandos. El árbol y la ventana emergente
*Mostrar acciones* comparten un único conjunto de perfiles marcados por raíz de compilación, y
todas las tareas de esa raíz los llevan.

## Proyectos por debajo de la raíz

Un proyecto cuyos archivos de compilación están una o dos carpetas por debajo de la raíz (una subcarpeta
`java/`, un repositorio con varias compilaciones pequeñas) los lista en una
sección **Proyectos** al principio del árbol. Elegir uno lo convierte en la raíz de compilación
hasta que cambias a un archivo de otro; el actual se marca como
*(actual)*. La detección nunca sube por encima de la carpeta que abriste, así que un proyecto
abierto dentro de un módulo nunca compila el pom que tiene encima.

## Todos los objetivos que ofrece un plugin

Una lectura literal de `pom.xml` solo puede mostrar un objetivo escrito dentro de una
`<execution>` explícita. Un plugin declarado para **invocación directa**, como
javafx-maven-plugin, spring-boot-maven-plugin o exec-maven-plugin, solo lleva
`<configuration>` y ninguna ejecución, así que esa lectura no le da ninguna fila, y
`javafx:run` solo se podría alcanzar escribiéndolo en *Ejecutar personalizado…*.

Por eso cada plugin tiene una **sección contraída que lista todos los objetivos que ofrece**,
leídos del propio descriptor del plugin, con la descripción de cada objetivo (sin su marcado
Javadoc) como información emergente. Como los objetivos salen del
descriptor y no de una tabla integrada de objetivos conocidos, la sección
cubre cualquier plugin que haya en tu pom. La información emergente del grupo indica la versión
que leyó; cuando el pom no fija ninguna versión que Editora pueda leer, dice que los objetivos son
los de la versión instalada más reciente y que la compilación puede ejecutar otra.

La sección plana *Complementos* y estos grupos por plugin se solapan a propósito y
responden a preguntas distintas: la plana es *lo que ejecuta esta compilación* (con la
fase y el id de ejecución en su información emergente), un grupo es *lo que puede ejecutar este plugin*.

Lee **solo tu repositorio local, nunca la red**, así que abrir un proyecto
nunca descarga nada y un plugin que no has descargado no aporta
nada. Los resultados se guardan en caché, ya que la detección se repite en cada guardado y cada cambio
de pestaña. Un objetivo de un plugin declarado solo dentro de un perfil no se
lista, aunque ese perfil esté marcado.

## Compilar un módulo desde la raíz de su reactor

En un proyecto multimódulo, la ventana de herramientas de Maven de un módulo empieza con una
sección **Reactor** que contiene un interruptor, *Compilar desde \<root\> (-pl \<module\> -am)*.
Con él activado, cada tarea se ejecuta desde la raíz del reactor como
`mvn -f <root>/pom.xml -pl <module> -am <task>`, así que `compile` o `test` en un
módulo que depende de un hermano compila también el hermano, en lugar de fallar con
"Could not find artifact" hasta que el hermano esté instalado. El interruptor solo se ofrece cuando el pom raíz
lista el módulo y la raíz está dentro del proyecto abierto; un proyecto de nivel superior
no tiene sección Reactor.

## Ejecutar personalizado… y Repetir última ejecución

**Ejecutar personalizado…** (`maven.runCustom`) acepta una cadena libre de objetivos. El aviso
empieza con la última cadena que ejecutaste, las comillas agrupan un argumento (`"a b"` es
uno), y dice qué interruptores marcados (perfiles, el interruptor del reactor) *no*
añadirá, para que los escribas cuando los quieras. Cada proyecto guarda un
**historial** de las cadenas que ejecutó, que aparecen como filas **Recientes** al principio de la ventana emergente
*Mostrar acciones*. **Repetir última ejecución** (`maven.rerunLast`) repite la última
invocación con la misma raíz, la misma tarea y los mismos interruptores, y la línea de estado indica
la carpeta en la que se ejecuta cuando no es la del archivo activo.

## El menú Compilación y las teclas

El submenú **Ejecutar ▸ Compilación** contiene *Mostrar acciones*, *Ejecutar objetivo personalizado…*,
*Repetir última ejecución*, *Detener* y *Actualizar pom.xml*, y después las ventanas de herramientas Maven y Salida,
para que se puedan alcanzar desde el menú además de desde la franja y la
paleta.
**Repetir última ejecución** no tiene tecla predeterminada en ningún mapa de teclado. El mapa de teclado de IntelliJ asigna la
ventana Salida a `Alt+Shift+B` (`⌥⇧B`), como hace IntelliJ IDEA; los demás
mapas de teclado no asignan nada por defecto, y cualquier comando `maven.*` se puede asignar
en [Mapas de teclado](/docs/keymaps).

## La consola Salida

La pestaña Maven de la consola Salida colorea las líneas `[ERROR]`, `[WARNING]`, `BUILD SUCCESS` y `BUILD FAILURE` con cualquier tema del editor (y, en cualquier pestaña, la marca de tiempo, el nivel, el hilo, el logger, las excepciones y los marcos de pila
de una línea de registro), y una ubicación del compilador
como `App.java:[5,18]` es un enlace que abre el archivo en esa línea
y columna, como ya ocurría con las líneas de las trazas de pila. Su cabecera tiene cuatro controles
junto a Detener y Limpiar:

- **Buscar** (la lupa, o la combinación de Buscar del editor mientras la consola tiene el
  foco) abre una barra de búsqueda sobre la salida. Cada coincidencia se resalta mientras la
  barra está abierta, la actual con más intensidad, y la salida que llega mientras tanto
  también se resalta y se cuenta.
- **Filtrar** (el embudo, o *Salida: Filtrar*, `buildOutput.filter`) muestra solo
  las líneas de un nivel o superior, o las que coinciden con un patrón, como el
  [visor de registros](/docs/log-viewer) filtra un registro. Una traza de pila se queda con su
  línea ERROR, y la salida nueva se filtra a medida que llega.
- **Ejecución anterior** guarda la ejecución anterior a esta tras un interruptor, para que un fallo
  se pueda comparar con la compilación anterior sin volver a ejecutarla; Limpiar la descarta.
  Los botones de la cabecera también son comandos: *Salida: Vaciar la salida*
  (`buildOutput.clear`), *Salida: Mostrar la ejecución anterior* (`buildOutput.previousRun`)
  y *Salida: Detener el trabajo de la salida* (`buildOutput.stop`).
- **Guardar salida…** escribe la consola en un archivo (se sugiere `maven-output.txt`).
- **Detener** termina la compilación, y la cabecera de la consola, la barra de estado y Resultados
  de pruebas muestran entonces **Detenido**, no un código de salida ni "La ejecución falló".

Iniciar una tarea mientras se ejecuta otra pregunta **Detener y ejecutar**: la nueva tarea empieza
en cuanto la compilación detenida ha terminado. La consola conserva los 200.000
caracteres más recientes y avisa al principio cuando descarta salida anterior.

## El submenú Maven

Aparece un submenú **Maven** dondequiera que haya un pom a mano: en un `pom.xml` en el
menú contextual del editor, y en una carpeta o una fila `pom.xml` del árbol
Proyecto. Contiene **Actualizar versiones**, **Mostrar acciones** y **Ejecutar personalizado…**, y
cada uno actúa sobre el pom en el que se abrió: haz clic derecho en `moduleB/pom.xml` (o en su
carpeta) y leen, listan y ejecutan ese módulo, no el de la pestaña del editor
activa. Cuando esa carpeta no es la de la pestaña activa, la línea de estado la indica.
*Repetir última ejecución* y *Detener* afectan a toda la ventana, así que no están en el submenú; la
paleta y la ventana de herramientas los conservan. Dentro del submenú las entradas pierden
su prefijo "Maven:", ya que el submenú ya lo dice.

Un único constructor sirve a las tres superficies, así que siempre ofrecen las mismas acciones.
No ofrece nada cuando Maven está desactivado, cuando no hay ningún pom por encima de la carpeta, o en
un archivo que no es en sí un `pom.xml`.

## Nuevo proyecto Maven

**Maven: Nuevo proyecto Maven…** (`maven.newProject`) crea un proyecto a partir de un
arquetipo y lo abre en su propia ventana. Está en el menú Archivo (**Nuevo proyecto ▸
Nuevo proyecto Maven…**), en el submenú **Nuevo ▸** del árbol Proyecto sobre una carpeta, y en la paleta, donde
**Maven: Nuevo proyecto Maven en la carpeta…** (`maven.newProjectHere`) pregunta primero por la carpeta
padre. Ejecuta tu propio Maven (el comando personalizado, si no `mvn` de tu
`PATH`), nunca un wrapper que encuentre en la carpeta de destino, y lo dice antes de que se abra el
asistente cuando no hay ninguno. Ese Maven se ejecuta con el **JDK predeterminado** elegido
en Herramientas de compilación, y mientras genera, la ventana Salida se abre en una pestaña **Proyecto
nuevo** y aparece una tarea en segundo plano en la barra de estado.

El selector de arquetipos empieza con una **lista seleccionada de ocho** que generan y
compilan con un JDK actual: `maven-archetype-quickstart`, `-webapp`,
`-simple`, `-site` y `-plugin` (1.5) de Apache, `javafx-archetype-simple` y
`javafx-archetype-fxml` de OpenJFX, y `camel-archetype-java` de Apache Camel. Debajo,
**Arquetipo personalizado…** acepta un `groupId:artifactId:version`, y **Cargar el catálogo
completo…** descarga el catálogo de Maven Central. Ese archivo ocupa unos 18 MB y lista
todas las versiones publicadas de todos los arquetipos; Editora lo procesa en una fila por
arquetipo en su versión más reciente (unas 3.800 filas) y guarda el resultado en caché en
`~/.editora/cache/archetype-catalog.json` durante un día, tras el cual la siguiente carga
pregunta a Central si el archivo cambió antes de volver a descargarlo. Una descarga que
falla recurre a las filas en caché, o a la lista seleccionada, mostrando el
error. Cada fila dice `groupId:artifactId:version — description`, lo que escribes
filtra por ambos, y donde el catálogo lista un arquetipo seleccionado, gana la versión fijada
de la lista seleccionada. Un arquetipo seleccionado se ejecuta enseguida; uno que escribiste o cargaste es
código de terceros, así que el asistente pregunta antes de que Maven lo descargue y lo ejecute. La
pregunta indica el repositorio del arquetipo; **Generar** lo permite una vez,
**Confiar y generar** además omite la pregunta para ese arquetipo hasta que se cierre
Editora, y **Cancelar** vuelve al formulario conservando tus campos.
**Maven: Definir URL del catálogo de arquetipos…** (`maven.setArchetypeCatalogUrl`) hace que
*Cargar el catálogo completo…* apunte a otro sitio (solo `https`).

Después, el formulario pide el nombre, la ubicación y las coordenadas. El paquete se
deriva de los ids de grupo y de artefacto en minúsculas, como hace IntelliJ
(`my-app` pasa a ser `my_app`). La línea de estado bajo el formulario indica qué campo
sigue bloqueando **Crear**, y cuando el formulario está completo dice *Se creará
\<folder\>*, con una ubicación relativa o con `~` resuelta a la carpeta a la que se refiere.
La carpeta puede existir si está vacía; una carpeta con archivos se rechaza. Una
sección contraída **Avanzado** acepta la `<url>` del proyecto, la release de Java
(para el arquetipo quickstart se pasa como el propio
`javaCompilerVersion` del arquetipo) y la opción **Actualizar dependencias y plugins a las últimas
versiones** que se describe más abajo. Cuando el arquetipo está en tu repositorio
local, una sección **Propiedades del arquetipo** lista las propiedades que
declara el arquetipo (una versión de JavaFX o de JUnit, por ejemplo) con sus valores predeterminados; un
valor que dejas vacío conserva lo que escribe el arquetipo.

El `pom.xml` generado se abre en la ventana del proyecto nuevo, y el proyecto
recibe una configuración de ejecución para su clase principal cuyo
[paso previo al lanzamiento](/docs/run-debug#a-step-before-the-launch) es
`maven:compile` y cuyo directorio de trabajo está en blanco (la raíz del proyecto), así que
la primera ejecución compila antes de lanzar. Un arquetipo de JavaFX no recibe configuración
de ejecución, porque su clase principal no se puede lanzar como un simple programa con classpath;
la línea de estado dice que lo ejecutes con `javafx:run`. Un proyecto generado
dentro de un agregador abierto se añade a los `<modules>` de ese agregador y sigue siendo un
módulo suyo, en lugar de abrirse como un segundo proyecto.

## Actualizar las versiones de un proyecto existente

**`maven.updateVersions`** comprueba las dependencias y los
plugins del `pom.xml` más cercano con Maven Central y **muestra lo que cambiaría antes de escribir
nada**. Las consultas se ejecutan en paralelo en una tarea en segundo plano; se detienen en
el primer fallo de conexión (*No se pudo contactar con Maven Central.*), y
volver a ejecutar el comando mientras hay una comprobación en curso cancela la primera. El
diálogo muestra una **casilla por fila**, actual → más reciente, agrupadas en
**Dependencias**, **Importaciones BOM**, **Plugins**, **Padre** y **Propiedades**;
un salto del número principal (JUnit 5 → 6) lleva una etiqueta **mayor**, y una importación
BOM tiene su propio grupo porque su subida cambia la versión de todo lo que gestiona.
Desmarca las filas que no quieras, o rechaza el diálogo entero. No se
escribe nada hasta que aceptas.

La actualización se aplica **a través del búfer abierto como una sola edición**, así que un
`C-z` lo deshace todo y el búfer queda modificado para que lo guardes.
Solo un pom que no está abierto se escribe en el disco.

Tiene tres límites:

- No se **confía** en el marcador `<release>` de Maven Central. Significa "la versión más reciente
  publicada que no es snapshot", que para `maven-surefire-plugin` fue un hito durante
  años; en su lugar se filtra la lista completa de versiones por estabilidad.
- Una versión **nunca retrocede**, cosa que haría un "poner la última" sin protección
  con un pom fijado a propósito. Las versiones se ordenan con las propias
  reglas de Maven (un port de su `ComparableVersion`), no como semver, así que un número gana a un
  calificador y `guava 33.0.0-jre` nunca se "actualiza" a `r09`; tampoco se ofrece nunca un candidato cuyo
  número principal sea inferior al actual.
- Una **versión definida por una propiedad** (`${junit.version}`) nunca se reescribe en
  su sitio, y tampoco un rango (`[2.0,3.0)`) ni `LATEST` / `RELEASE`. Cuando la
  propiedad se declara en este pom y se referencia **solo desde elementos `<version>`**,
  el diálogo ofrece la propiedad en sí en **Propiedades**, así que
  la forma moderna de fijar versiones está cubierta. Una propiedad que también se usa en otro sitio (la
  configuración de un plugin, un filtro de recursos) se deja como está, y lo mismo un nombre que los
  `<properties>` del propio pom no declaran, como `${project.version}`.

El pie del diálogo cuenta lo que no se comprobó y por qué: *3 versiones no se comprobaron:
2 por propiedad, 1 heredada*. Si una dependencia o un plugin no tiene
`<version>` propia, su versión es *heredada*: viene de un padre o de un
BOM, y escribir una cambiaría cómo se resuelve. En un módulo, el diálogo
ofrece la **versión del padre** como una fila y un botón **Comprobar el pom.xml padre**
que ejecuta la misma comprobación en el padre encontrado mediante `<relativePath>`.
Un pom que no fija nada propio lo dice con los mismos dos recuentos. Cada
artefacto se resuelve por separado, así que una coordenada que falta en Central
deja esa versión como está en lugar de hacer fallar el resto.

La misma opción se ofrece de entrada al
[generar un proyecto nuevo](#new-maven-project): la opción del asistente **Actualizar
dependencias y plugins a las últimas versiones** resuelve ambos mediante esta
misma ruta de Maven Central y el mismo filtro de estabilidad, así que un proyecto recién creado nunca
empieza con un hito o una beta, y el estado informa de ambos recuentos (*Versiones
actualizadas: 3 dependencias, 2 plugins*).

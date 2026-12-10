---
title: Spring Boot
description: "Autocompletado, información al pasar el ratón y comprobaciones para los application.properties y application.yml de un proyecto Spring Boot, y sus beans y mapeos de peticiones en los archivos Java, desde el propio servidor de lenguaje de Spring."
source: f6dbe4fcd349
---

En un proyecto Spring Boot, `application.properties` y `application.yml` conocen
las claves de configuración de Spring Boot, y los archivos Java conocen los beans y los
mapeos de peticiones del proyecto. Tienes autocompletado mientras escribes una clave, el
tipo, el valor predeterminado y la descripción de la clave al pasar el ratón, y un informe de las claves y los valores
incorrectos. La ayuda viene del servidor de lenguaje de Spring Boot incluido en Spring
Tools, el mismo servidor que usan VS Code y Eclipse. Lee los metadatos de
configuración de cada biblioteca del classpath del proyecto, así que también conoce las claves
de esa biblioteca.

El resto de un proyecto Spring Boot es Java, Maven y Gradle: consulta [Java](/docs/java)
para su servidor de lenguaje, la ejecución y la depuración (*Depurar con la herramienta de compilación* ejecuta
`spring-boot:run` o `bootRun`), y [Maven](/docs/maven) y
[Herramientas de compilación](/docs/build-tools) para la compilación.

## Crear un proyecto Spring Boot

**Archivo → Nuevo proyecto → Nuevo proyecto Spring Boot…** (o **Spring Boot: Nuevo
proyecto…** en la paleta de comandos, o **Nuevo → Proyecto Spring Boot…** sobre una carpeta
del árbol del proyecto) crea un proyecto nuevo con
[Spring Initializr](https://start.spring.io), el servicio que hay detrás del generador de proyectos
del propio Spring. El formulario pide:

- el nombre del proyecto, la carpeta en la que va, su grupo y su paquete
  (rellenado a partir del grupo y el nombre hasta que lo cambies). La carpeta
  empieza junto al proyecto de la ventana, no dentro de él; se permite una carpeta dentro de un proyecto,
  y el formulario lo dice;
- la compilación (Maven, o Gradle con el DSL de Groovy o de Kotlin), el lenguaje,
  la versión de Spring Boot, la versión de Java, el empaquetado (jar o war) y el
  formato de configuración (`.properties` o YAML), cada uno empezando en lo que
  sugiere start.spring.io;
- los starters, agrupados por categoría, cada uno con su descripción: escribe para
  buscarlos por nombre, id, grupo o descripción. <kbd>Enter</kbd> en la
  búsqueda elige la primera coincidencia (está resaltada), y <kbd>Down</kbd> entra
  en la lista, donde <kbd>Space</kbd> o <kbd>Enter</kbd> elige la fila.
  Lo que has elegido aparece como chips encima de la lista: haz clic en la × de un chip, o pulsa
  <kbd>Enter</kbd> sobre él, para quitarlo. Un starter que no funciona con la
  versión de Spring Boot elegida no aparece, y uno que elegiste se descarta cuando
  cambias a una versión que no lo admite: el formulario indica lo que
  descartó.

**Crear** (o <kbd>Ctrl</kbd>+<kbd>Enter</kbd>, <kbd>Cmd</kbd>+<kbd>Enter</kbd>
en macOS) descarga el proyecto de start.spring.io, lo descomprime en la
carpeta y lo abre en su propia ventana. El formulario sigue abierto mientras se descarga;
si falla, el motivo aparece en el formulario y todo lo que elegiste sigue
ahí para volver a intentarlo. Un proyecto Java se abre en su clase de
aplicación, con una configuración de ejecución **Spring Boot** que compila el proyecto con
su propio wrapper de Maven o Gradle primero. Un proyecto Kotlin o Groovy se abre en su
archivo de compilación, sin configuración de ejecución, y la barra de estado dice cómo ejecutarlo:
con **Depurar con la herramienta de compilación** (`spring-boot:run` o `bootRun`). **Crear** sigue desactivado mientras la carpeta
contenga algo, y nunca sustituye un archivo o carpeta que aparezca ahí entretanto.

Lo que eliges se envía a start.spring.io, que crea el proyecto; el formulario
lo dice. Sin conexión con start.spring.io, el comando dice que no puede
alcanzarlo y no abre nada. Para un proyecto a partir de un arquetipo de Maven, usa
**Archivo → Nuevo proyecto → Nuevo proyecto Maven…** (consulta [Maven](/docs/maven)).

### Añadir starters a un proyecto

**Spring Boot: Añadir starters…** en la paleta de comandos (o **Añadir starters…** en
la ventana de herramientas Spring Boot) añade starters al proyecto en el que estás, como
*Edit Starters* de IntelliJ IDEA:

1. Busca el `pom.xml`, `build.gradle` o `build.gradle.kts` del proyecto (el
   más cercano por encima del archivo activo, en un proyecto que usa Spring Boot) y
   lo abre.
2. Pide a Spring Initializr los starters de la versión de Spring Boot del proyecto,
   leída de la compilación: la versión de `spring-boot-starter-parent` o
   `spring-boot-dependencies` en un pom, o la versión del plugin
   `org.springframework.boot` en una compilación de Gradle. Cuando el
   archivo de compilación no la indica, la versión sale de lo que la compilación
   hereda: los poms padre de un módulo (y sus propiedades), o la compilación raíz de un
   subproyecto de Gradle, el `pluginManagement` de `settings.gradle`, el
   catálogo de versiones (`gradle/libs.versions.toml`) o `gradle.properties`. El
   formulario indica el archivo del que se leyó. Cuando nada la indica (un pom padre
   de empresa sacado de un repositorio), Editora te pide la versión en lugar de
   usar la más reciente de Initializr, cuyos starters pueden no existir en el
   Spring Boot de tu compilación.
3. El selector es el de Nuevo proyecto Spring Boot: starters agrupados por categoría con
   sus descripciones, una búsqueda donde **Enter** elige la coincidencia resaltada y
   **Down** entra en la lista, y lo que eliges mostrado como chips. Los starters que la
   compilación ya tiene, incluidos los que una compilación de Gradle nombra a través de su catálogo
   de versiones (`libs.spring.boot.starter.web`), aparecen marcados y señalados como *en el
   build*. Elige los que quieras añadir y pulsa **Revisar cambios**.
4. El cambio se abre como diff: cada starter escrito como lo escribe Initializr
   (ámbito, `optional` para un procesador de anotaciones como Lombok, la
   versión cuando Spring Boot no la gestiona), con el BOM que necesita (una
   importación `dependencyManagement` en un pom, un `mavenBom` en Gradle, o una
   dependencia `platform` cuando la compilación no aplica el plugin de gestión de
   dependencias de Spring) y cualquier repositorio en el que esté publicado. Un
   procesador de anotaciones también va en los `annotationProcessorPaths` de un pom,
   porque JDK 23 no ejecuta ningún procesador que solo esté en el class path: se añade a
   las rutas que tiene el pom o, en un pom que no tiene ninguna, a `maven-compiler-plugin`
   como lo escribe Initializr, con los procesadores que Initializr conoce y que la
   compilación ya tiene (con rutas fijadas, Maven solo ejecuta los procesadores listados
   ahí; el diff lo dice). El resto de la compilación queda como lo escribiste.
5. Acéptalo y el cambio entra en la pestaña del archivo de compilación, como una sola edición que
   puedes deshacer; guarda el archivo para conservarlo. Si el archivo cambió mientras mirabas,
   no se añade nada.

Initializr solo conoce las versiones de Spring Boot que ofrece para proyectos nuevos (4.0
y posteriores en start.spring.io, en el momento de escribir esto). Para un proyecto más antiguo,
como uno de Spring Boot 3, una tarjeta dice qué versiones sirve ese Initializr
y qué puedes hacer: añadir los starters a mano, pasar la compilación a una
versión que sirva, o usar un Initializr que aún sirva la tuya (**Spring
Boot: Definir URL de Initializr…**).

### El Initializr propio de tu empresa

Si tu empresa tiene su propio Spring Initializr, con sus propios starters y
valores predeterminados, indica su dirección en **Ajustes → Herramientas de compilación → Maven → URL de
Spring Initializr** (o ejecuta **Spring Boot: Definir URL de Initializr…** en la paleta
de comandos), por ejemplo `https://start.example.com`. El siguiente Nuevo proyecto
Spring Boot lee ese Initializr en su lugar, crea el proyecto con él y lo nombra
en el formulario y en la barra de estado. Vacía el campo para volver a
start.spring.io.

La dirección debe usar `https`, o `http` hacia este equipo (`http://localhost:8080`,
para un Initializr que ejecutes tú mismo), porque el proyecto que envía se abre y
se ejecuta su wrapper de compilación. Otra dirección no se usa: el campo de Ajustes se pone en rojo
y dice por qué, y el comando lo dice en la barra de estado. Lo que ofrece un Initializr
se vuelve a leer al cabo de una hora, así que una versión que retira deja de ofrecerse
sin reiniciar. Por la misma razón, una importación de ajustes conserva la
dirección que tienes, y un agente de IA conectado por MCP no puede cambiarla.

## Qué archivos

Un archivo va al servidor de Spring Boot cuando se cumplen estas dos condiciones:

- Su nombre es de Spring Boot: `application.properties`, `application.yml` o
  `application.yaml`, el `application-<profile>.properties` de un perfil o
  `.yml`, o un archivo `bootstrap` con las mismas formas.
- Pertenece a un proyecto Spring Boot: un `pom.xml`, `build.gradle` o
  `build.gradle.kts` en su carpeta o en una carpeta superior (hasta la raíz
  del repositorio) usa Spring Boot como padre, como BOM, con un starter o con su
  plugin de Gradle. Cuenta un módulo cuyo padre Spring Boot lo declara la compilación
  de encima, y también una compilación de Gradle que toma Spring Boot de un
  catálogo de versiones (`alias(libs.plugins.spring.boot)` o
  `libs.spring.boot.starter.web`, de `gradle/libs.versions.toml`).

Un archivo con el mismo nombre en un proyecto Quarkus, Micronaut o Java simple se queda
donde estaba: `.properties` solo con resaltado, `.yml` en el servidor de YAML.
Lo mismo ocurre con un archivo de Spring Boot mientras el servidor de Spring Boot no está instalado o está
desactivado.

El archivo conserva su propio resaltado, plegado y Estructura. Solo cambia su servidor
de lenguaje: un `.yml` de Spring Boot lo sirve el servidor de Spring Boot
en lugar del servidor de YAML, como en VS Code.

## Instalar el servidor

El servidor es un único programa Java, de unos 98 MB, descargado de
`cdn.spring.io` de Spring y comprobado contra el hash que Editora espera. Instálalo desde
el aviso del primer archivo de configuración de Spring Boot que abras, desde su
tarjeta de Ajustes → LSP (**Spring Boot**), o con **Instalar: Servidor de lenguaje…**.
No tiene comando hasta que se instala. El instalador fija su comando en
`java … -jar` con el jar descargado. Editora lo ejecuta con el JDK elegido para
Maven, Gradle y Ejecutar, que debe ser Java 21 o posterior.

El servidor arranca cuando abres el primer archivo de configuración de Spring Boot o el primer archivo
Java de un proyecto, no antes. Tarda unos segundos, y ocupa alrededor de medio gigabyte de
memoria mientras se ejecuta. Un proyecto que no es un proyecto Spring Boot nunca lo arranca.
[Doctor](/docs/doctor) espera el servidor mientras hay abierto un archivo de configuración
de Spring Boot.

## Lo que hace

- **Autocompletado** de claves (escribe `server.` para ver todas las claves que cuelgan de ella), y en YAML
  del siguiente nivel de una clave.
- **Información al pasar el ratón** sobre una clave: su tipo, su valor predeterminado y su descripción.
- **Comprobaciones**, notificadas mientras escribes:
  - una clave que no define ninguna biblioteca del classpath, con la clave real más cercana
    cuando la hay (*Did you mean `server.port`?*);
  - un valor del tipo incorrecto (`server.port=eighty`);
  - la misma clave fijada dos veces en un archivo;
  - YAML que no tiene la forma que debería tener el valor de una clave.

Las dependencias del proyecto tienen que estar descargadas para que el servidor conozca sus
claves: compila el proyecto una vez, o deja que el servidor las resuelva al arrancar.
Una clave que viene de una clase `@ConfigurationProperties` tuya se conoce en cuanto
el proyecto se ha compilado con el procesador de configuración de Spring Boot.

## En los archivos Java

Los archivos `.java` de un proyecto Spring Boot conservan jdtls como servidor de lenguaje (consulta
[Java](/docs/java)), y el servidor de Spring Boot también los sirve, a su lado:

- **Autocompletado de claves de configuración** dentro de `@Value("${…}")`: escribe
  `@Value("${server.` para ver todas las claves bajo `server.`.
- **Beans y mapeos de peticiones en Ir al símbolo en el espacio de trabajo**: busca `@/`
  para listar todos los mapeos de peticiones (`@/orders -- GET`), y `@+` para listar todos los
  beans, cada uno con su estereotipo (`@RestController`, `@Service`, …). Elegir
  uno abre su declaración.
- **Las propias comprobaciones de Spring Boot** sobre el código Java, cuando informa de alguna, aparecen junto a
  las de jdtls en el editor y en Problemas.
- **Información al pasar el ratón**: lo que el servidor de Spring Boot dice de un símbolo sigue a lo que dice jdtls,
  bajo una línea.
- **Marcas en el margen**: una hoja verde junto a la declaración de cada bean (una
  clase `@Service`, `@Component`, `@Configuration`…, o un método `@Bean`), y
  un globo azul junto a cada mapeo de peticiones. Pasa el ratón por encima de una para ver qué es. Haz clic en una
  hoja para elegir dónde se inyecta el bean o qué inyecta, e ir ahí;
  haz clic en un globo para añadir una petición para el mapeo al
  [Cliente HTTP](/docs/http-client). Las marcas vienen del índice del servidor
  de Spring Boot, así que aparecen en cuanto se ejecuta para el proyecto, y lo
  siguen a medida que guardas. Si un complemento pone una marca en la misma línea, se muestra la suya en su lugar.
- **Sin «0 references» en los puntos de entrada de Spring**: Spring llama él mismo al `main` de la
  aplicación, a los métodos de mapeo de peticiones, `@Bean`, `@EventListener` y
  `@Scheduled` y a sus clases de estereotipo, así que se oculta el
  «0 references» de jdtls sobre ellos. Un recuento mayor que cero sigue apareciendo.

Todo lo demás (ir a la definición, referencias, cambio de nombre, correcciones rápidas, formato,
el esquema de Estructura) sigue siendo solo de jdtls. La respuesta del servidor de Spring Boot a un
autocompletado se espera un momento como mucho: una respuesta lenta nunca retiene los
elementos de jdtls.

## Actualizar al último parche

En el `pom.xml` de un proyecto Maven, cuando ha salido una versión de parche más reciente de la
versión de Spring Boot del proyecto (3.5.3 → 3.5.16, por ejemplo), el servidor de Spring Boot lo
dice en la línea del `<version>` del padre: **Actualizar Spring Boot a 3.5.16…**.

Haz clic y el servidor calcula el cambio: cada versión
`org.springframework.boot` del pom, la del padre y cualquiera que hayas escrito
tú, pasa a esa versión (usa OpenRewrite, como hacen Spring Tools en
VS Code y Eclipse). El cambio se abre en una pestaña como un diff del pom, con un
enlace a las notas de la versión:

- **Aceptar** lo aplica al `pom.xml` abierto, como un solo paso que puedes deshacer. Guarda
  el pom para que la compilación lo use.
- **Editar** te deja cambiar antes el texto propuesto; **Aceptar** aplica entonces
  el tuyo.
- **Rechazar**, o cerrar la pestaña, no cambia nada.

La oferta viene del servidor de Spring Boot. Con un servidor de lenguaje de XML
(lemminx) instalado, se ejecuta a su lado sobre el pom; sin él, el servidor de Spring Boot
sirve el pom por su cuenta, así que la oferta sigue apareciendo.

No se aplica nada sin esa revisión. La oferta sigue el texto del pom: en cuanto
indica el último parche, la línea no dice nada. Solo se ofrecen versiones de parche
(una versión menor o mayor nueva necesita algo más que un cambio de versión), y
solo para proyectos Maven; para otras versiones, **Maven: Actualizar versiones de dependencias y
plugins…** lista lo que hay más reciente.

## Ejecutar una aplicación Spring Boot

Una configuración de ejecución **Aplicación Spring Boot** ejecuta el `main` de una aplicación Spring Boot
igual que una configuración de clase principal de Java: Ejecutar, Depurar, el selector
de la barra de herramientas, los pasos previos al inicio y los despliegues funcionan igual. Los datos
en vivo (más abajo) vienen con Ejecutar y Volver a ejecutar; una aplicación iniciada con Depurar se ejecuta con las mismas
opciones pero no se conecta. Añade, debajo de **Clase principal**:

- **Perfiles**: los perfiles que activar, como `dev, local`. Se pasan
  como `--spring.profiles.active=dev,local`, delante de los argumentos del programa. Un
  `--spring.profiles.active=…` tuyo en los argumentos del programa añade sus
  perfiles a estos: Spring Boot une los dos. En blanco ejecuta el perfil
  predeterminado. **Examinar…** lista los perfiles para los que el proyecto tiene archivos
  (`application-<profile>.properties`, `.yml` o `.yaml`): elige uno para añadirlo,
  o vuelve a elegirlo para quitarlo.
- **Datos en vivo** (activado salvo que lo desmarques): la aplicación arranca con JMX habilitado y
  sus endpoints de actuator legibles por JMX (no por HTTP), con el nombre de su
  proyecto. Es lo que permite al servidor de Spring Boot leer los beans,
  los mapeos y el entorno de una aplicación en ejecución. Cada una de estas opciones que fijes tú mismo en **Argumentos
  de la JVM** se conserva tal como la fijaste. Desmarcado, la aplicación se ejecuta sin ninguna de ellas
  y no se conecta.

Cuando un proyecto Spring Boot se abre sin ninguna configuración de ejecución, Editora
crea una para su clase `@SpringBootApplication` (en el proyecto, o en un
módulo uno o dos niveles por debajo) y lo dice en la barra de estado. Lo hace
una vez por proyecto: bórrala y no se vuelve a crear. Un proyecto que comparte
sus configuraciones en `.editora/run-configurations.json` no recibe ninguna.

**Ejecutar: Guardar configuración de ejecución…** (`run.saveConfig`) sobre una clase anotada con
`@SpringBootApplication` crea una configuración Aplicación Spring Boot. En la
ventana Configuraciones de ejecución de un proyecto Spring Boot, **Añadir** también crea una.

Los datos en vivo necesitan el actuator (`spring-boot-starter-actuator`) en la
compilación del proyecto. Sin él la aplicación se ejecuta como siempre, y la pestaña Aplicación en ejecución lo dice al
momento, con **Añadir actuator**: añade el starter al `pom.xml` del proyecto
(o al bloque `dependencies` de nivel superior de su compilación de Gradle) en el editor,
como un cambio que puedes deshacer. Guarda el archivo y vuelve a ejecutar la aplicación. Una compilación de Gradle
sin ese bloque recibe en su lugar la línea que añadir.

### Los datos en vivo de la aplicación en ejecución

Mientras se ejecuta la aplicación de una configuración de ejecución Aplicación Spring Boot, la pestaña
**Aplicación en ejecución** de la ventana de herramientas Spring Boot muestra lo que la aplicación dice de sí misma:

- **Mapeos de peticiones**: cada mapeo con sus métodos como insignias, como en la
  pestaña Estructura, y el método que lo atiende; primero los de la propia aplicación, después los de Spring (como `/error`), y después los del
  actuator. **Enter** o un doble clic abre el código fuente del manejador (a través de
  la fila del mismo mapeo en la pestaña Estructura). El menú de fila de un mapeo tiene
  **Abrir** y **Nueva petición HTTP**, como en la pestaña Estructura.
- **Beans**: cada bean que creó la aplicación, los suyos primero.
- **Entorno**: cada propiedad y de dónde viene. Spring Boot enmascara
  los valores (`******`) salvo que la aplicación los muestre. Para verlos mientras trabajas,
  fija `management.endpoint.env.show-values=always` en un perfil que ejecutes, nunca
  en producción.

Mientras se ejecuta, los archivos Java de la aplicación muestran **notas en vivo** después de sus líneas, como
hacen las lentes de código, incluso con las lentes de código desactivadas:

- Sobre un bean, a qué está conectado: `→ OrderController` (este bean se inyecta
  ahí) o `← OrderService` (ese se inyecta aquí). Haz clic para ver la
  información emergente de la aplicación en ejecución sobre él, con los detalles.
- Sobre un mapeo de peticiones, su URL en la aplicación en ejecución, como
  `http://127.0.0.1:8080/orders`. Haz clic para abrirla en el navegador.

Las notas desaparecen cuando la aplicación se detiene.

Mientras no se ejecuta ninguna aplicación iniciada por Editora, la pestaña ofrece **Ejecutar app Spring Boot**:
ejecuta la configuración Aplicación Spring Boot del proyecto, o crea una primero cuando el
proyecto no tiene ninguna.

La pestaña se conecta cuando la aplicación arranca, y la suelta cuando termina. Tarda
unos segundos tras el inicio, mientras la aplicación arranca: la pestaña lo dice. Para encontrar
la aplicación, el servidor de Spring Boot mira los procesos Java de tu propio usuario
(a través de la API de attach del JDK) y se conecta solo al que inició Editora.
Lee los datos en vivo de una aplicación iniciada desde la consola de ejecución. Una aplicación ejecutada en una
pestaña de Terminal o en un despliegue no se conecta.

## La ventana de herramientas Spring Boot

**Ventana de herramientas: Spring Boot** (`tool.springBoot`, también en el menú **Ventana**)
muestra el proyecto tal como lo ve el servidor de
Spring Boot. Su botón está en la franja derecha cuando el proyecto de la ventana
es un proyecto Spring Boot (su propio `pom.xml` o su compilación de Gradle usa Spring
Boot o, en una compilación de varios módulos, lo usa uno de sus módulos), y en ningún
otro caso.

- El **proyecto**, sus **paquetes**, y en cada uno los grupos que encuentra el servidor:
  **Request Mappings**, **Configuration classes**, **Controllers**,
  **Services**, **Repositories** y los demás estereotipos de Spring, cada uno listando
  sus clases y métodos, con un icono para cada tipo. Request Mappings se abre
  desplegado, cada mapeo con una insignia para su método HTTP.
- **Filtrar filas** (encima del árbol) reduce las filas a las que contienen
  lo que escribes, junto con las filas que las contienen. Vacíalo para recuperar el árbol
  plegado como lo tenías.
- **Doble clic** en una fila, o pulsa **Enter** sobre ella, para abrir su código fuente en esa
  línea.
- Sobre un mapeo de peticiones (una fila como `@/orders -- GET`), **Nueva petición HTTP**
  (el botón de petición de la barra de herramientas, o el menú contextual de la fila) añade una petición para él al
  [Cliente HTTP](/docs/http-client): al archivo `.http` que tengas abierto o, si no, a
  una pestaña nueva `requests.http`. Va a `http://localhost:<port>`. Mientras se
  ejecuta la aplicación que iniciaste desde una configuración de ejecución de Spring Boot, el puerto es el
  que su servidor web dice que tomó en la consola de ejecución (*Tomcat started on port
  8081*), así que el archivo de un perfil, un argumento `--server.port` y un puerto aleatorio
  (`server.port=0`) son todos correctos. Si no, es el puerto que recibiría la aplicación
  según la configuración de ejecución de Spring Boot de la ventana (la seleccionada o, si no, la
  primera): un argumento `--server.port`, una opción `-Dserver.port` o una
  variable `SERVER_PORT` (la suya, o una que pasa el entorno de Editora) o, si no, el `server.port` del proyecto para los
  perfiles que activa (su campo Perfiles, un argumento `--spring.profiles.active`,
  una opción `-D` o `SPRING_PROFILES_ACTIVE`; sin ninguno, el
  `spring.profiles.active` de `application.properties` o `.yml`; sin ninguno en
  absoluto, `default`). Los perfiles incluidos (`spring.profiles.include`, o el mismo
  argumento, opción o variable) van antes que los activos, y cada perfil
  trae justo detrás los miembros de su grupo (`spring.profiles.group.<name>`).
  Como en Spring Boot, el archivo `application-<profile>` de un perfil gana a `application`, el último
  perfil gana al primero, un archivo en `config/` gana a uno a su lado,
  `.properties` gana a YAML, y un documento de un archivo de varios documentos solo cuenta
  para los perfiles que nombra su `spring.config.activate.on-profile`. Un
  marcador como `${PORT:8081}` se resuelve como lo haría Spring Boot: a partir de
  los argumentos, las opciones `-D` y las variables de la configuración (o el
  entorno que hereda la aplicación donde se ejecuta), después de las propiedades de los propios
  archivos de configuración, y después de su valor predeterminado. Dónde se ejecuta decide ese
  entorno: este equipo para un proyecto local; el host de un proyecto
  remoto; y, para una configuración que se ejecuta en un despliegue, el host de ese
  despliegue, leído solo mientras haya una conexión abierta con él (Editora nunca
  inicia sesión solo para esto, y no usa en su lugar las variables de este equipo). 8080 cuando nada
  fija un puerto. Un `POST`, `PUT` o `PATCH`
  recibe un cuerpo JSON que rellenar, y una variable de ruta como `{id}` se deja para
  que la sustituyas.
- **Actualizar** (la flecha de la barra de herramientas), o **Spring Boot: Actualizar estructura**
  (`springBoot.refresh`), vuelve a preguntar al servidor por la pestaña en la que estás. Rara vez lo necesitas: cuando guardas un archivo Java la
  ventana vuelve a preguntar por sí sola, manteniendo el árbol como lo dejaste (plegado,
  selección, desplazamiento) hasta que llega la nueva estructura.

La ventana muestra el proyecto del archivo que tienes abierto (un módulo, en una
compilación de varios módulos) o, si no, el proyecto de la ventana. Arranca el servidor de Spring Boot
para el proyecto cuando aún no se está ejecutando. En una compilación de varios módulos, un solo
servidor, sobre la raíz de la compilación, sirve a todos los módulos: la ventana de herramientas, los
archivos de configuración de los módulos y sus archivos Java hablan con él. Una segunda ventana sobre el
mismo proyecto se une a ese servidor, como se une a jdtls, en lugar de arrancar otro;
las notas en vivo de la aplicación en ejecución aparecen en todas las ventanas que tienen el archivo abierto. Cuando no puede, dice
por qué: el proyecto no es un proyecto Spring Boot, el servidor está desactivado o no
instalado (con **Instalar**), o la carpeta no es de confianza.

## En el Mapa del proyecto

En un proyecto Spring Boot, el [Mapa del proyecto](/docs/project-map-code#spring-beans-on-the-map)
marca con un pequeño punto verde los archivos que declaran beans de Spring, y su
chip **Spring** los resalta. Con **Mostrar dependencias de la selección** activado,
seleccionar un archivo también tiñe los archivos a los que están conectados sus beans, y los archivos
cuyos beans lo inyectan. Spring conecta los beans por tipo, así que un controlador que inyecta
una interfaz `OrderService` aparece usando su `OrderServiceImpl`, sin ninguna
importación entre los dos.

El Mapa lee esto del índice del código fuente del servidor de Spring Boot, así que la
aplicación no tiene que estar en ejecución. Solo pregunta a un servidor que ya se esté ejecutando para el
proyecto, como ocurre en cuanto hay abierto un archivo Java del proyecto, y vuelve a preguntar cada
vez que cambia el índice del proyecto en el servidor, como ocurre después de guardar un
archivo Java. Una ventana de herramientas Spring Boot abierta también muestra entonces la nueva estructura.
Mientras el servidor está en ejecución pero aún no ha indexado el proyecto, el chip **Spring**
aparece atenuado y dice que está esperando al índice.

## Para agentes: spring_beans, spring_mappings, spring_live

Tres herramientas de solo lectura permiten a un agente responder preguntas sobre Spring sin leer
todos los archivos. Son a la vez [herramientas MCP](/docs/mcp) y herramientas del
[Editora Agent](/docs/ai):

- **spring_beans** lista los beans del proyecto a partir del índice del servidor: el estereotipo,
  el tipo y el archivo de cada bean, lo que inyecta y a qué bean está conectada cada
  inyección, los beans que lo inyectan y sus mapeos de peticiones.
  Una inyección no conectada a ningún bean del proyecto es un `@Value`, un bean que Spring
  Boot configura por sí mismo, o uno que falta, lo que responde a «¿por qué no se inyecta este
  bean?».
- **spring_mappings** lista los mapeos de peticiones: método, ruta, manejador y
  dónde está. Responde a «¿qué endpoint atiende `/orders`?».
- **spring_live** lee los mapeos de peticiones, los nombres de los beans o el
  entorno de la aplicación en ejecución, como hace la [pestaña Aplicación en ejecución](#the-running-apps-live-data). Sus
  valores de propiedades aparecen enmascarados como los enmascara el actuator.

Las dos primeras trabajan sobre el proyecto del archivo activo o, si no, sobre el proyecto de la ventana,
y arrancan el servidor de Spring Boot si no se está ejecutando. La primera
respuesta puede tardar un minuto mientras el servidor indexa el proyecto.

## Convertir entre .properties y YAML

Con un `application.properties` abierto, **Herramientas → Spring Boot → Convertir
.properties a YAML**, o **Spring Boot: Convertir .properties a
YAML** (`springBoot.propertiesToYaml`) lo convierte en `application.yml`, con los
mismos ajustes: el texto del archivo pasa a ser el YAML y el archivo se renombra. **Spring
Boot: Convertir YAML a .properties** (`springBoot.yamlToProperties`) hace lo
contrario. Cada uno solo se ofrece mientras está activo un archivo del tipo desde el que
convierte. La conversión es la del servidor de Spring Boot, como en VS Code y Eclipse,
y es una sola edición: **Deshacer** la revierte.

- Los comentarios no sobreviven a la conversión. El nuevo archivo empieza con un comentario que
  lo dice, y lista cualquier otra cosa que la conversión haya tenido que cambiar. Un ejemplo: una
  clave fijada dos veces se convierte en una lista con los dos valores.
- El archivo de un perfil conserva su nombre: `application-dev.properties` pasa a ser
  `application-dev.yml`.
- La conversión se detiene, y lo dice, cuando ya existe un archivo con el nuevo nombre.

## Confianza

Para conocer el classpath, el servidor construye el modelo Maven del proyecto, o su
modelo Gradle, lo que ejecuta los scripts de compilación de Gradle. En una carpeta en la que no has
[confiado](/docs/trusted-folders), un archivo de configuración de Spring Boot se queda en el
servidor de su lenguaje sin más, y un archivo Java solo en jdtls, hasta que confías en la
carpeta (consulta
[Servidores que cargan la compilación de un proyecto](/docs/lsp#servers-that-load-a-projects-build)).

## Ajustes

**Ajustes → LSP → Spring Boot** activa o desactiva el servidor, y contiene su
comando. Desactivarlo devuelve los archivos de configuración de Spring Boot al servidor
de su lenguaje sin más, y deja los archivos Java solo a jdtls.

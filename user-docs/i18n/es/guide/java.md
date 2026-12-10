---
title: Java
description: "El servidor de lenguaje de Java y sus refactorizaciones, los proyectos Java y la depuración de Java: reemplazo de código en caliente, hilos y depuración a través de Maven o Gradle."
source: 189317ad4854
---

Java obtiene la inteligencia de código de Eclipse JDT LS (`jdtls`), ejecuta un archivo fuente compacto, un programa de un solo archivo o cualquier clase principal desde el margen, y depura con el adaptador de depuración de Java. Lo que comparten todos los lenguajes está en las páginas [Servidores de lenguaje (LSP)](/docs/lsp), [Ejecutar programas](/docs/run-debug) y [Depuración](/docs/debugging); esta página trata lo que es propio de Java.

## Servidor de lenguaje

<a id="the-java-server-and-your-project"></a>

- **Carpetas que no son de confianza.** En una carpeta en la que no has confiado, jdtls arranca
  sin la compilación de Maven o Gradle del proyecto, y el archivo lo dice con
  **Confiar en la carpeta**; consulta
  [Servidores que cargan la compilación de un proyecto](/docs/lsp#servers-that-load-a-projects-build).
- **Qué jdtls.** Instalar descarga jdtls **1.63.0**. [Doctor](/docs/doctor)
  indica la versión instalada y avisa cuando es más antigua, con un botón
  [Actualizar…](/docs/doctor#update-for-servers-older-than-editoras)
  que instala la 1.63.0 y reinicia el servidor con ella.
- **Qué JDK.** jdtls necesita un Java reciente (25 para jdtls 1.63, leído del
  jdtls instalado), y recibe uno que Editora encuentra aunque `JAVA_HOME` sea
  más antiguo; cuando no hay ninguno, lo dice, y la fila de jdtls de Doctor indica el Java
  con el que se ejecuta y su versión. De dos JDK de la misma versión, un proyecto recibe el que
  tiene sus fuentes, para que se vean los nombres de parámetros y la documentación del JDK; cuando ningún JDK de esa
  versión las tiene, Doctor dice qué paquete las añade, leyendo el JDK con el que compila
  la compilación (el `<release>` del plugin del compilador, un pom padre, un toolchain de Gradle
  o un catálogo de versiones). El
  JDK predeterminado de tus proyectos, con el que también se ejecuta Gradle, es Ajustes → Herramientas de
  compilación → JDK predeterminado; si no, el JDK del `java` de tu `PATH`; si no,
  `JAVA_HOME`; y si no, el JDK más reciente instalado. Es el JDK con el que se ejecuta un archivo Java sin
  herramienta de compilación, así que jdtls compila un archivo suelto o una carpeta simple para el
  Java que lo ejecuta, y una clase del JDK abierta durante la depuración muestra las fuentes de ese
  JDK. Un cambio del JDK predeterminado llega al momento a un jdtls en ejecución; solo el Java
  con el que se ejecuta el propio jdtls espera a **LSP: Reiniciar servidor…** (o a un reinicio de todos
  los servidores). Los daemons de Gradle
  que jdtls arranca para sus importaciones se detienen tras 10 minutos inactivos.
- **Fuentes de bibliotecas.** Una clase de una biblioteca de Maven que abras (con Ir a la definición,
  por ejemplo) recibe sus fuentes cuando un repositorio las tiene: la pestaña muestra el código real,
  con sus nombres de parámetros y su Javadoc. Una clase que no las tiene se muestra
  descompilada, y su pestaña lo dice con dos botones: **Descargar fuentes** las busca en
  tu repositorio local y en Maven Central (a cuya búsqueda puede preguntar por la
  suma de comprobación del jar), y **Elegir fuentes…** adjunta un `-sources.jar` o
  un zip del disco, para un jar de `lib/` o un artefacto instalado solo en local. La
  paleta tiene ambos como **LSP: Descargar las fuentes de la biblioteca**
  (`lsp.downloadLibrarySources`) y **LSP: Elegir las fuentes de la biblioteca…**
  (`lsp.attachLibrarySources`). Las fuentes de una biblioteca de Gradle vienen de su compilación,
  y una clase del JDK sin fuentes es un JDK sin `src.zip` (consulta «Qué JDK»
  más arriba). En cuanto una biblioteca tiene sus fuentes, todas sus pestañas abiertas las muestran
  al momento. Para descargar de antemano las fuentes de todas las dependencias, activa Ajustes → LSP →
  **Descargar las fuentes de las bibliotecas al importar un proyecto Java** (desactivado por defecto;
  solo Maven), o ejecuta **Ver: Alternar la descarga de fuentes de bibliotecas al importar**
  (`view.toggleJavaDownloadSources`). Se aplica en la siguiente importación; **LSP: Limpiar el espacio de trabajo
  de Java y reiniciar** lo aplica ya. La primera vez que un proyecto Maven se importa
  con él desactivado, su archivo Java lo ofrece una vez (el autocompletado muestra `arg0` para los
  parámetros de un método de biblioteca hasta que llegan las fuentes): **Descargar fuentes**
  lo activa y vuelve a importar el proyecto desde cero; **Ahora no** lo deja desactivado.
- **Una importación fallida dice por qué.** Cuando jdtls no puede importar el proyecto, la barra
  de estado indica el motivo, cada uno de sus archivos abiertos dice **Sin revisar**, y Problemas
  lista los errores del propio archivo de compilación. Eso abarca una compilación de Gradle que no se ejecuta
  (un archivo de settings que hace `include` de una carpeta que no existe, por ejemplo), un pom que
  no se puede analizar y un pom del que Maven no puede construir un modelo: una dependencia sin
  `<version>`, un padre que no puede resolver. Un fallo que pertenece a un módulo o
  carpeta se indica con su nombre, como en **jdtls (app): el proyecto no se importó**, y
  el resto del proyecto se sigue revisando. Un módulo con
  `<packaging>pom</packaging>` que contiene fuentes Java dice que Maven no compila ninguna
  de ellas. Corrige el archivo de compilación y guárdalo, o ejecuta **Recargar configuración del proyecto**:
  el proyecto se vuelve a importar, tras un error del modelo de un pom con un espacio de trabajo limpio,
  y una corrección que llega con `git pull` o desde otro editor hace lo mismo. Un proyecto
  que se importa con problemas de compilación (una dependencia de Maven o de Gradle que no se
  encuentra) se carga y se revisa, y Problemas los lista. Un archivo que la compilación
  deja fuera a propósito (un proyecto de ejemplo anidado, `buildSrc`, una fuente excluida)
  no hace que un proyecto sano parezca roto.
- **La carpeta de tu proyecto sigue limpia.** jdtls guarda los `.project`,
  `.classpath` y `.settings/` de Eclipse en su propio espacio de trabajo, no en tu proyecto.
- **Los archivos de compilación se sincronizan al guardar.** Un cambio en `pom.xml` o `build.gradle` llega
  al classpath cuando lo guardas, también el de un módulo en una carpeta que nunca has desplegado,
  y lo mismo ocurre con uno hecho fuera de Editora (un `git pull`, un cambio de rama).
- **Un servidor por compilación.** Los archivos de los módulos de un reactor de Maven o de una compilación
  de Gradle comparten un servidor incluso sin un proyecto abierto. Una carpeta simple de archivos `.java`
  con paquetes y sin archivo de compilación recibe la carpeta de fuentes correcta en cuanto
  se abre un archivo. Los archivos Java conservan su servidor hasta 50 000 líneas.
- **El propio estilo de código del proyecto.** Los ajustes de importación de IntelliJ en el
  `.editorconfig` del proyecto (`ij_java_imports_layout`,
  `ij_java_class_count_to_use_import_on_demand`,
  `ij_java_names_count_to_use_import_on_demand`) fijan el orden de las importaciones y cuándo
  se convierten en `*`. El perfil del formateador de Eclipse con el que formatea tu compilación
  (el `<eclipse><file>` de Spotless o `eclipse().configFile(…)`; si no,
  `eclipse-formatter.xml` en la raíz del proyecto) es el que usa Formatear documento.
  Editar el perfil, o quitarlo, se aplica sin reiniciar el servidor,
  también para un perfil guardado en el `.settings` de Eclipse o en una carpeta `config`, y un
  perfil quitado mientras Editora estaba cerrado deja de formatear a la manera antigua. Un
  proyecto que ya tiene una carpeta `.settings` de Eclipse recibe en ella los ajustes del compilador
  de jdtls (un `org.eclipse.jdt.core.prefs` confirmado en el repositorio cambia);
  un proyecto sin ella no recibe ninguno.
- **Lombok.** En un proyecto cuya compilación declara Lombok, jdtls se ejecuta con él como
  agente, usando el jar de Lombok más reciente que ya esté en tu caché local de Maven o de Gradle,
  para que se vean los miembros que genera Lombok. Cuando aún no se ha descargado
  ninguno, Editora ofrece descargar Lombok de Maven Central y reinicia el
  servidor con él.
- **Análisis de nulos.** En un proyecto con anotaciones de nulos de JSpecify, `javax.annotation`, Spring o
  Eclipse, jdtls comprueba el uso de `@Nullable` y `@NonNull`:
  desreferenciar un `@Nullable`, o devolver null donde se declara `@NonNull`.
  Calla sobre el código que el propio proyecto no anota: un
  valor del JDK o de una biblioteca no es una «unchecked conversion», y
  sobrescribir un método de biblioteca sin anotar (`Application.start(Stage)`) en un
  paquete `@NullMarked` no es una «illegal redefinition», como con NullAway.
- **Empezar de cero.** **LSP: Limpiar el espacio de trabajo de Java y reiniciar**
  (`lsp.cleanJavaWorkspace`) borra el índice de jdtls del proyecto y el
  classpath que calculó, y después vuelve a importar el proyecto: el remedio para un índice
  desfasado o corrupto.

![Shelf.java con el cursor en una línea cuyo tipo es incorrecto y la lista de acciones de código abierta en el cursor: dos filas de Corrección, Change type of label to double y Change type of total to String, y después una fila de Asistencia, Add final modifier for label, cada una con su etiqueta en palabras](/screenshots/docs/lsp-code-actions.png "Acciones de código abiertas en el cursor: primero las correcciones, después las asistencias y refactorizaciones.")

### Refactorizaciones de Java que hacen una pregunta

Tres refactorizaciones del menú Acciones de código necesitan algo más que la posición del cursor,
así que cada una pregunta antes de ejecutarse. Necesitan el servidor de lenguaje de Java.

**Move** depende de lo que haya bajo el cursor:

| Sobre | Lo mueve a |
| --- | --- |
| Una clase | otro paquete, elegido de una lista |
| Una clase anidada | su propio archivo nuevo, u otra clase |
| Un miembro estático | otra clase |
| Un método de instancia | uno de sus parámetros o campos |

Mover una clase lista los paquetes de sus propias carpetas de fuentes (para una clase del código
principal: solo los paquetes principales), y termina con **Paquete nuevo…**: escribe un paquete que aún no exista y su carpeta
se crea bajo la carpeta de fuentes actual. Un Move Instance Method en el que jdtls
encuentra problemas los muestra primero y solo mueve si continúas.

**Extract Interface** muestra los métodos de la clase como una lista de casillas, y después pide
el nombre de la interfaz y su paquete.

**Change Signature** presenta la firma del método como una línea de texto que
editar:

```java
public String greet(Helper helper, int n)
```

En esa línea puedes renombrar el método, cambiar su visibilidad o su tipo de retorno,
y reordenar, renombrar, cambiar el tipo o quitar parámetros. Para **añadir** un parámetro, escríbelo
como `type name = value`; el valor es lo que le pasan los llamadores existentes:

```java
public String greet(Helper helper, int n, boolean loud = false)
```

Una línea que no se puede leer como firma de método se rechaza y no cambia
nada. Cuando Change Signature o Move cambian otros archivos, se listan
primero, marcados, igual que en un [cambio de nombre](/docs/lsp-editing#rename-preview), y un archivo que desmarcas
se deja como está.

### Asistencias solo de Java

**El código pegado se importa solo.** Pega un fragmento en un archivo Java y se pregunta
al servidor qué importaciones necesita el texto pegado; se añaden por ti, y solo
para los nombres que usa el texto pegado. Solo el
servidor de lenguaje puede hacerlo, porque necesita el resolutor de tipos. Una respuesta que
perdió la carrera contra lo que escribes se descarta en lugar de aplicarse a un texto para el que no
se calculó. En el mapa de teclado Emacs, un yank (`C-y`) y cada `M-y` reciben las importaciones
que necesita su texto, cada entrada del kill ring con el archivo del que se cortó, y `M-y`
sigue funcionando después de que lleguen esas importaciones.

**Pegar dentro de una cadena escapa el texto.** Pegado entre las comillas de una cadena
de Java, `C:\temp "x"` se convierte en `C:\\temp \"x\"`, y las líneas pegadas se convierten en
cadenas concatenadas, cada una terminada en `\n`. El texto copiado desde dentro de un literal
de cadena se pega tal cual, ya escapado. En un bloque de texto solo se escapan las barras invertidas (y un
`"""`), y en un literal de carácter su barra invertida y su comilla. Un solo Deshacer
revierte el pegado.

**Colocación inteligente del punto y coma.** Escribir `;` a mitad de una expresión lo pone
al final de la sentencia: `compute(1, 2|)` se convierte en `compute(1, 2);|`. El
punto y coma nunca se retiene a la espera del servidor, porque eso haría que una
pulsación esperara un viaje de ida y vuelta. Aparece donde lo escribiste y se mueve después
si el servidor no está de acuerdo, como un único paso de deshacer. Si sigues escribiendo (lo muy
habitual: `;` y luego Enter), el documento ya ha ido más allá de la respuesta, así que la
corrección se omite en lugar de aplicarse tarde.

Ambas necesitan el servidor de lenguaje de Java en ejecución. Las importaciones del código pegado están **activadas por
defecto**; la colocación inteligente del punto y coma está **desactivada por defecto**. Cambia cualquiera de ellas en
Ajustes → Autocompletado, o con `view.togglePasteImports` y
`view.toggleSmartSemicolon`.

**Reindentar al escribir** hace lo mismo con `;`, `}` y Enter. Es solo
indentación, nunca un reformateo de la línea en la que estás, y la autoindentación local sigue
actuando primero, así que nada se nota más lento y el servidor solo corrige los casos en que
la heurística se equivoca. Desactivado por defecto: actívalo en Ajustes → Autocompletado o
con `view.toggleOnTypeFormatting`.

**Un Javadoc para la declaración de debajo.** Escribir `/**` encima de un método o una clase
cierra el comentario y ofrece la plantilla **Javadoc comment** del servidor, con
`@param`, `@return` y `@throws` para esa declaración. Pulsar Enter en su lugar
parte el comentario como de costumbre.

**Organizar importaciones y formatear al guardar.** **Organizar importaciones al guardar (Java)** y
**Formatear al guardar (Java)** en Ajustes → Autocompletado → Funciones del servidor
de lenguaje ordenan un archivo Java después de guardarlo, y lo vuelven a guardar si eso lo
cambió, como hacen las Actions on Save de IntelliJ. Ambos están desactivados por defecto. El guardado automático nunca
los ejecuta, porque organizar las importaciones mientras escribes quitaría una que acabas
de añadir, y una importación ambigua se deja fuera en lugar de preguntar por ella. Mientras
Organizar importaciones te pregunta qué clase importar, un guardado no ejecuta ninguno de ellos,
así que tu respuesta sigue aplicándose.

**Limpiezas.** **Código → Limpiar archivo** aplica las limpiezas de jdtls que marques
en **Limpiezas de Java → Elegir…** en la misma página de Ajustes: añadir `@Override`
y `@Deprecated`, quitar modificadores redundantes y llamadas a `super()`, cualificar
miembros, añadir `final`, usar `instanceof` con coincidencia de patrones, expresiones switch,
lambdas, try-with-resources y bloques de texto, y más (19 en total). Las cuatro
primeras están activadas por defecto; las demás reescriben código, así que te toca elegirlas.
**Limpiar al guardar (Java)** las ejecuta tras un guardado explícito, antes de Organizar
importaciones y Formatear.

## Ejecutar

**Ejecutar archivo** (`file.run`: `C-c r` en el mapa de teclado Emacs, Ctrl+Shift+B (⌘⇧B en macOS) en VS Code) ejecuta un archivo fuente
compacto, un programa de un solo archivo (`java File.java`) o un script shebang
`java --source`. En un proyecto Maven o Gradle, cada `main` recibe un ▶ en el margen y
se ejecuta con el classpath del proyecto. También se ejecuta una aplicación JavaFX: sus jars de JavaFX
van al module path con `--add-modules`, como los pone `javafx:run`,
salvo que las opciones de la VM de la configuración ya fijen `--module-path` o
`--add-modules`. Ejecutar y Depurar hacen ambos esto. Con JavaFX 24 o posterior también
concede `--enable-native-access` a los módulos de JavaFX que cargan código nativo, para que
JDK 24 y posteriores no muestren un aviso de «restricted method» en cada ejecución. Consulta
[Ejecutar archivos](/docs/run-debug#running-files) y
[Ejecutar la clase principal de un proyecto](/docs/run-debug#running-a-projects-main-class).

## Pruebas

Las pruebas JUnit de un proyecto Maven o Gradle reciben un ▶ en el margen en cada prueba
y clase de prueba. **Ejecutar prueba en el cursor** (`test.runAtCaret`) ejecuta la prueba en la que
está el cursor a través de la herramienta de compilación, y los resultados llenan Resultados de pruebas; consulta el
[ejecutor de pruebas](/docs/test-runner). Las pruebas que arrancan contenedores con Testcontainers
se ejecutan igual, con Docker o Podman; consulta
[Testcontainers](/docs/test-runner#testcontainers).

![La ventana de herramientas Resultados de pruebas tras una ejecución de Maven: 9 de 9 pruebas superadas con la barra verde completa y 2.0 s, un campo de filtro, el árbol de los métodos de ShelfTest, cada uno marcado con su tiempo, y el resumen de la ejecución a la derecha: 9 superadas, 0 fallidas, 0 omitidas](/screenshots/docs/test-results.png "Resultados de pruebas tras una ejecución de pruebas de Maven: los recuentos en la cabecera, cada prueba en el árbol.")

## Depuración

Los fuentes `.java` compactos y los archivos shebang de Java `--source 25+` sin extensión se pueden
depurar con puntos de interrupción, paso a paso y variables locales. Editora asigna
los puntos de interrupción y los marcos de pila al archivo original y quita sus archivos
compilados temporales al terminar la sesión. La depuración de Java necesita el servidor de lenguaje de Java
y el adaptador de depuración que se describen más abajo. En una carpeta en la que no has
[confiado](/docs/trusted-folders), el servidor de lenguaje de Java se ejecuta
sin la compilación de Maven o Gradle del proyecto, así que confía en la carpeta antes de
depurar el código de un proyecto.

Las pruebas JUnit se depuran desde su icono del margen, con *Depurar prueba en el cursor*, o
con Depurar en el archivo de pruebas (consulta [Iniciar una sesión de Java](#starting-a-java-session)),
incluidas las pruebas dentro de clases `@Nested`; consulta el
[ejecutor de pruebas](/docs/test-runner).

### Iniciar una sesión de Java

**Depurar** en un archivo Java depura el propio `main` de ese archivo. Cuando el archivo no tiene
`main` y su carpeta tiene una sola clase principal, Depurar ejecuta esa clase, y la
consola de depuración dice qué programa se ejecuta. El ▶ de Depurar del margen y Depurar en un archivo
usan la [configuración de ejecución](/docs/run-debug#run-configurations) guardada que nombra la misma
clase, así que se aplican sus argumentos, opciones de la VM, entorno, directorio de trabajo y JDK,
como ocurre con el ▶ de Ejecutar. Antes de un inicio de Java, Editora guarda todos los archivos Java
sin guardar del proyecto.

En un archivo de pruebas JUnit de un proyecto Maven o Gradle, Depurar depura la prueba en la que está el
cursor, o la clase entera cuando el cursor está fuera de una prueba, como hace Depurar prueba.
El cursor sobre las anotaciones de una prueba, como `@Test`, cuenta como dentro de esa
prueba. Un archivo con un `main` propio se inicia como programa.

En un proyecto Maven o Gradle, Depurar compila primero, para que el programa ejecute el código
que ves. Depurar en un archivo compila el proyecto con el servidor de lenguaje de Java: si
esa compilación encuentra errores de compilación, no se inicia nada, la consola de depuración lista
los errores como enlaces a sus líneas (con rutas relativas al proyecto), la
barra de estado da su número, y la ventana de depuración dice «No iniciado: la
compilación falló». Si el proyecto no se pudo importar, la consola lo dice
en su lugar; cuando sus errores mencionan una versión de Java, elige otro JDK predeterminado en
**Ajustes → Herramientas de compilación**. Si la compilación no se puede ejecutar, el programa arranca igualmente,
y la consola te avisa cuando falta un archivo de clase o es más antiguo que su
fuente.

*Depurar clase principal* y Depurar en una configuración guardada compilan con la herramienta de
compilación cuando **Compilar antes de ejecutar y depurar** está activado (lo predeterminado): Maven `compile`,
o `test-compile` para una clase bajo `src/test`; Gradle `compileJava` o
`compileTestJava`. La compilación se ejecuta en la consola de depuración, con el mismo Maven
o Gradle que ejecuta el árbol de tareas, y una compilación fallida aborta el inicio. Con el
ajuste desactivado, compilan con el servidor de lenguaje de Java, como hace Depurar en un archivo.
En un proyecto Gradle el servidor de lenguaje de Java también compila después de Gradle, porque
el programa se ejecuta desde los archivos de clase que escribe, así que el programa ejecuta el código
que editaste. El daemon de Gradle que arranca esta compilación se detiene tras 10 minutos
sin trabajo. Detener durante cualquiera de las dos compilaciones cancela el inicio. Una configuración de ejecución
con un [paso previo al inicio](/docs/run-debug#a-step-before-the-launch) usa ese paso como
compilación. El paso de una configuración de Java se ejecuta en la raíz del proyecto, sea cual sea el
directorio de trabajo de la configuración.

Una clase con una línea `package` en una carpeta que no tiene `pom.xml` ni compilación de Gradle
también se puede depurar, y esa clase tiene **Depurar archivo** en el menú contextual
del editor. En una ventana de proyecto de esa carpeta, *Depurar clase principal* y
Depurar en una configuración de Java guardada funcionan, y el programa se ejecuta en la raíz
del proyecto.

Un archivo `.java` suelto, o una carpeta de proyecto sin Maven ni Gradle, lo compila
el servidor de lenguaje de Java antes de cada Depurar, así que el programa siempre ejecuta el
código que guardaste. Cuando esa compilación informa de errores o no se puede ejecutar (una carpeta con
varios paquetes puede ser más de lo que el servidor de lenguaje resuelve sin una
herramienta de compilación), Editora compila el archivo con `javac` desde la raíz de fuentes que nombra su
línea `package`. `javac` compila solo el código que usa el programa, así que solo los
errores ahí detienen el inicio, listados en la consola de depuración como en un proyecto
Maven; un archivo roto que el programa nunca usa, o una prueba JUnit sin JUnit,
no lo hace. El código que no compila nunca se ejecuta. El paso previo al inicio de una configuración
se ejecuta primero, y la compilación después. El programa se ejecuta con el
JDK predeterminado o, si no, con el `java` de tu `PATH` (consulta
[Con qué entorno de ejecución se ejecuta un programa](/docs/run-debug#which-runtime-a-program-runs-under)).
Cuando la carpeta del JDK predeterminado ya no existe, la consola de depuración lo dice y
el `java` de tu `PATH` ejecuta el programa. Un archivo fuente compacto siempre lo
compila `javac`.

Mientras el servidor de lenguaje compila antes de un inicio, la ventana de depuración dice
*Compilando…* desde el momento en que pulsas Depurar, y Detener cancela el inicio.

**Iniciar / Continuar** (y el ▶ verde de la ventana de depuración), **Depurar archivo** en el
menú contextual del editor y Depurar prueba hacen una comprobación antes de iniciar.
Iniciar / Continuar sobre una sesión en pausa la continúa. Para otro archivo, una sesión
que está en pausa, en ejecución o aún arrancando (compilando, esperando a que
arranque una prueba o esperando a que elijas una clase principal) solo se sustituye
después de que aceptes, por ejemplo a *Main.java está en pausa en el depurador. ¿Detenerlo
y depurar App.java en su lugar?* Para el mismo archivo, la barra de estado dice que ya
se está depurando y si está en ejecución, en pausa o aún arrancando. Esc
en el selector de clase principal cancela el inicio.

**Depurar: Conectar a un programa en ejecución…** (`debug.attach`) en un archivo Java se conecta
a una JVM que espera a un depurador. La primera vez en un proyecto, pide el
`host:port`, ofreciendo `localhost:5005`. Después lista las direcciones a las que este
proyecto se conectó, como mucho ocho y la más reciente primero, luego **Otra
dirección…**, que pide una, ofreciendo la más reciente, y por último
**Un programa de esta máquina…**, que abre
[Adjuntar a un proceso](/docs/debugging-sessions#attach-to-process). La lista se guarda
con el proyecto, así que sigue ahí tras un reinicio. Cuando nada escucha en la
dirección, la consola de depuración muestra la opción `-agentlib:jdwp` que arranca una JVM
escuchando en ella.

**Depurar: Volver a conectar** (`debug.reattach`, `C-c C-d S-a`) se conecta de nuevo a la
dirección a la que este proyecto se conectó por última vez, sin preguntar. Antes de la primera conexión,
la barra de estado dice que uses Conectar a un programa en ejecución. Volver a conectar está en
**Ejecutar ▸ Iniciar y conectar**.

Cuando la depuración de Java no puede arrancar, la barra de estado indica la pieza
que falta: LSP está desactivado, el servidor de lenguaje de Java está desactivado, o no se encontró jdtls o
java-debug. La tarjeta Java de **Ajustes → Depuración** tiene un
botón **Instalar…** para lo que falte.

### Avanzar paso a paso por código Java

Entrar omite las clases del JDK (`java.*`, `javax.*`, `jdk.*`, `sun.*`, `com.sun.*`
y algunas más) y los métodos sintéticos, y las variables de un marco incluyen los campos estáticos
de su clase. Puedes desactivar cualquiera de los dos en la tarjeta Java de
**Ajustes → Depuración**: **Entrar omite las clases del JDK y los métodos sintéticos**
y **Mostrar los campos estáticos en Variables**. Para que Entrar pase también por encima de tus propias clases o
de las de una biblioteca, añádelas a [No entrar](/docs/debugging-values#dont-step-into).

Cuando entras de todos modos en código del JDK o de una biblioteca, o haces clic en uno de esos marcos en la
pila de llamadas, su código fuente se abre en una pestaña de solo lectura. Una parada en un punto de interrupción, una
Pausa o una excepción sigue seleccionando el marco más cercano de tu propio código.

**Depurar: Entrar de forma selectiva…** (`C-c C-d s`, también en Ejecutar ▸ Paso a paso) lista las
llamadas de la línea actual en el orden en que se ejecutan, por ejemplo `twice(1)`,
`twice(2)` y `add(twice(1), twice(2))`. Elige una para entrar en ella. En una línea
con una sola llamada entra directamente. La lista se cierra cuando el programa sigue
ejecutándose.

**Depurar: Reiniciar marco** (`C-c C-d f`, el menú contextual de la pila de llamadas, o
Ejecutar ▸ Paso a paso) vuelve a ejecutar el método del marco seleccionado desde su primera línea
y se detiene ahí. Aparece en gris en el marco inferior.

Si se pierde la conexión con el depurador, Editora termina el programa al momento y
lo dice en la consola de depuración y en la barra de estado.

![Shelf.java en pausa en la línea 52 dentro de checkout, con total, subtotal e item.name() fijados a la línea 54, la llave de cierre del bucle, que muestra ◆ total = 4.560000 · subtotal = 8.250000 · item.name() = "Notebook", y debajo la ventana de depuración con la pila de llamadas y Variables](/screenshots/docs/debug-pinned-values.png "Tres valores fijados a una línea, evaluados en la parada.")

### Hilos en un programa Java

**Pausar** detiene todo el programa Java: se suspenden todos los hilos, no solo el
que está en pantalla. **Continuar** después de una pausa reanuda todos los hilos. Un paso entre
ambos ejecuta solo el hilo con el que avanzas, y el siguiente Continuar sigue reanudándolos
todos.

Por defecto, un punto de interrupción, una excepción o un paso detienen solo el hilo que
llegó a él, y los demás hilos del programa siguen ejecutándose. Para detenerlos todos, activa
**Suspender todos los hilos cuando uno se detiene** en la tarjeta Java de **Ajustes →
Depuración** (desactivado por defecto). Entonces Continuar reanuda todos los hilos. El ajuste
surte efecto en la siguiente sesión de depuración.

Para pausar o reanudar un hilo y dejar los demás como están, usa la
[vista de hilos](/docs/debugging-threads#threads-view).

### Editar durante una sesión

El programa en ejecución conserva el código con el que se inició. Cuando editas un archivo
durante una sesión, Editora hace corresponder los puntos de interrupción y la línea detenida con el código
que ejecuta el programa, para que sigan en las líneas correctas. En una parada en un archivo editado,
la barra de estado dice que el programa sigue ejecutando el código con el que arrancó. Un
punto de interrupción en una línea que cambias en el sitio, reindentas o envuelves en un bloque (como
un `if`) sigue funcionando y deteniéndose ahí; cuando partes una línea en dos, el
punto de interrupción se queda en su primera mitad. Un punto de interrupción en una línea que añadiste durante
la sesión se conserva, y su descripción emergente dice que surte efecto en la siguiente
sesión. Para ejecutar el código nuevo, reinicia la sesión, o deja que el
[reemplazo de código en caliente](#hot-code-replace) cargue un cambio en el cuerpo de un método.

### Reemplazo de código en caliente

Durante una sesión de Java, guardar un archivo `.java` carga el cambio en el programa
en ejecución sin reiniciarlo. Editora compila el proyecto con el servidor de lenguaje
de Java y envía las clases cambiadas al programa. La consola de depuración
y la barra de estado dicen qué clases se reemplazaron, o por qué no se reemplazó
nada:

- el proyecto tiene errores de compilación: corrígelos y vuelve a guardar;
- el programa rechazó el cambio, con su motivo. Un cambio en el cuerpo de un método
  se puede cargar; un cambio como añadir o quitar un método o un campo necesita
  un reinicio, y la consola te lo dice;
- para un archivo sin Maven ni Gradle, el programa usa un Java más antiguo que aquel para el que
  se compiló el código («el programa usa Java N, pero el código se compiló para
  Java M»): elige el JDK del programa como JDK predeterminado en **Ajustes → Herramientas de
  compilación**, o reinicia la sesión;
- el servidor de lenguaje de Java no pudo compilar el proyecto;
- la sesión ejecuta clases compiladas con `javac`, porque el servidor de lenguaje de Java
  no puede compilar la carpeta: reinicia la sesión para ejecutar tus cambios;
- el programa ya ejecuta este código.

También se aplica un cambio en un método que se está ejecutando cuando guardas. Ese método
sigue con su código antiguo hasta que retorna, y su marco en la pila de llamadas
dice «código antiguo (reemplazado mientras se ejecutaba)». Para volver a ejecutarlo con el código nuevo,
selecciona su marco y usa **Depurar: Reiniciar marco**. El primer método de un
hilo, como `main`, no tiene un llamador que lo vuelva a ejecutar, así que conserva su código antiguo
hasta que el programa se reinicia, y la consola lo dice.

Elige cuándo ocurre esto con **Aplicar cambios de código a un programa Java en ejecución**
en la tarjeta Java de **Ajustes → Depuración**:

| Opción | Qué hace un guardado |
| --- | --- |
| **Al guardar** (predeterminado) | carga el cambio cuando guardas un archivo tú mismo; el guardado automático no |
| **Solo con «Depurar: Aplicar cambios de código»** | muestra una indicación en la barra de estado; ejecuta **Depurar: Aplicar cambios de código** (`C-c C-d h`, Ejecutar ▸ Depurador) para cargar los cambios guardados |
| **Nunca** | nada; Depurar: Aplicar cambios de código dice que está desactivado |

Depurar: Aplicar cambios de código carga solo lo que está guardado. Cuando la pestaña Java activa
tiene ediciones sin guardar, la consola lo dice.

El reemplazo de código en caliente también funciona en una sesión conectada y en las sesiones de Depurar prueba y de Depurar
con la herramienta de compilación. Ahí el programa ejecuta las clases que compiló tu herramienta de
compilación, así que puede rechazarse un cambio que una sesión iniciada por Editora
aceptaría; la consola te dice entonces que reinicies.

## Depurar con la herramienta de compilación

Algunas aplicaciones están pensadas para que las arranque la herramienta de compilación y no un simple
comando `java`. **Depurar: Depurar con la herramienta de compilación** (`debug.viaBuild`) inicia la
aplicación en una JVM suspendida a través de Gradle (`run` o `bootRun`) o, para un proyecto
Maven de Spring Boot, `spring-boot:run` con un agente JDWP. Editora
vigila la salida de la compilación en busca del aviso de JDWP y conecta el depurador cuando la
aplicación está escuchando. Complementa a *Depurar clase principal*, que usa el servidor de
lenguaje; un `main` de Maven corriente no tiene un mecanismo uniforme de depuración con la herramienta de compilación, así que usa
*Depurar clase principal* ahí. La barra de estado señala dos casos: un
`spring-boot-maven-plugin` cuya configuración fija sus propios `<jvmArguments>`
reemplaza el agente de depuración que pasa Editora, así que el inicio avisa de antemano, y una
compilación que sigue en marcha tras 45 segundos sin el aviso dice que la aplicación puede haber
arrancado sin el agente y remite a *Depurar clase principal* o a la configuración
del plugin.

Para [Depurar prueba](/docs/test-runner) y Depurar con la herramienta de compilación, en
Maven y en Gradle, cada JVM que arranca la compilación escucha en un puerto libre, así que un
puerto 5005 ocupado no estorba. Gradle y `spring-boot:run` imprimen el
aviso de JDWP, que Editora lee para saber el puerto. Una JVM de pruebas de Maven es distinta:
Surefire 3 imprime ese aviso solo después de que la prueba se ha ejecutado, así que Editora elige
el puerto él mismo, lo pasa en `-Dmaven.surefire.debug` y se conecta en cuanto
el fork escucha; la única línea «Debugger failed to attach: handshake failed»
que imprime la JVM es la comprobación de puerto de Editora, no un error. Para Gradle, Editora
pasa un script de inicialización que añade el agente de depuración a
la tarea `test`, `run` o `bootRun`. Una compilación de Gradle que se ejecuta en otra
máquina usa `--debug-jvm` y su puerto fijo 5005 en su lugar. Cuando una ejecución arranca
varias JVM, por ejemplo JVM de pruebas en fork, Editora se conecta a cada una por turno,
a medida que termina la sesión anterior. **Detener** en
una sesión así también termina la ejecución de pruebas o de compilación que arrancó la JVM, junto con las
JVM que sigan esperando.

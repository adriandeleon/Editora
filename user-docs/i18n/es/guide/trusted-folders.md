---
title: Carpetas de confianza
description: "Lo que Editora pregunta antes de ejecutar el código propio de una carpeta: compilaciones, servidores de lenguaje que cargan la compilación de un proyecto y esquemas que descarga."
source: e7f7f8f6cd7e
---

Forma parte de [Proyectos, ventanas y archivos](/docs/workspace).

Abrir una carpeta no ejecuta el código que viene con ella. Varias funciones sí lo harían, así que
cada una espera hasta que confíes en la carpeta. La confianza es una sola lista, compartida por todas ellas:

| Confiar en una carpeta permite… | Hasta entonces |
| --- | --- |
| Que se ejecute una [compilación de Maven o Gradle](#builds) (con wrapper o sin él), incluida la compilación previa a Ejecutar y Depurar | La primera compilación pregunta; si lo rechazas, no se ejecuta ninguna compilación |
| Que se apliquen los [ajustes confirmados en el repositorio](/docs/workspace#settings-a-project-can-commit) del proyecto (`.editora/settings.json`), incluidos los comandos de servidores de lenguaje, los comandos de compilación y las rutas del depurador | Se aplican tus propios ajustes |
| Que los servidores de lenguaje [carguen la compilación del proyecto](/docs/lsp#servers-that-load-a-projects-build) o sus propios paquetes (Java, Kotlin, Groovy, Scala, Rust, Ruby, C#, Clojure, Dart, Elixir, Astro, Terraform, PHP) | Java arranca sin su compilación de Maven o Gradle; los demás esperan |
| Que el [servidor de `pom.xml` de Maven](/docs/xml#pomxml-and-the-maven-server) resuelva padres, plugins y repositorios | El pom se edita con el servidor XML simple |
| Que el servidor XML descargue los esquemas que nombra un archivo (con *Descargar esquemas* en *Solo en carpetas de confianza*) | No se descarga ningún esquema |
| Que [ESLint](/docs/javascript-typescript#eslint) cargue la configuración y los plugins del proyecto, y que Prettier o Biome formateen | ESLint avisa una vez de que no se está ejecutando; el formateador *Auto* usa el servidor de TypeScript, y una elección explícita de Prettier o Biome indica que necesita confianza |
| Que se ejecuten los [manejadores de respuestas](/docs/http-client-scripts#response-handlers) de un archivo `.http` y lean [secretos](/docs/http-client#secrets-and-trusted-folders) del entorno o de `.env` | Editora pregunta antes de la primera ejecución |
| Que se ejecute la [obtención automática en segundo plano](/docs/git) de Git (también después de que tú mismo hagas fetch, pull o push allí) | No hay obtención en segundo plano |
| Que Python use el [entorno virtual](/docs/python#the-python-interpreter) propio de la carpeta (`.venv`, `venv`, …) para Pyright, la barra de estado, Doctor y el formateo: su `python` es lo que la carpeta traiga | Tu ajuste o el Python del `PATH`; la descripción emergente del elemento de estado indica que el entorno de la carpeta espera a la confianza. Un intérprete que eliges tú se usa en cualquier caso |

Hay una cosa que queda fuera de esto a propósito: las compilaciones de [Go](/docs/go) y `gopls` se ejecutan
sin confianza, porque las propias herramientas de Go nunca ejecutan el código de un módulo para una
compilación. Los [controladores de filtro](/docs/git#what-runs-automatically) de Git que define el propio
`.git/config` de un repositorio (`git clone` nunca copia uno, pero un
archivo comprimido desempaquetado puede traerlo) se vacían en las lecturas de Git en segundo plano de Editora
hasta que confíes en la carpeta; los tuyos, como Git LFS, se ejecutan con normalidad.

Un cliente MCP no puede confiar en una carpeta por ti: todos los comandos de confianza
[se deniegan a los agentes](/docs/mcp#plugins-and-trust).

## Compilaciones

Una compilación de Maven o Gradle ejecuta código que vive en el repositorio y no en
tu máquina: un wrapper incluido (`./mvnw`, `./gradlew`), los plugins y
extensiones del pom, los archivos de `.mvn/`, cada script de compilación de Gradle. Un repositorio
que solo has clonado y abierto podría ejecutar su propio código en la primera compilación,
con tus privilegios, traiga o no un wrapper.

Editora pregunta primero. La **primera compilación de cualquier tipo** en una carpeta en la que no
se le ha dicho que confíe muestra lo que se ejecutaría y espera: el wrapper, las coordenadas de los
plugins del pom, los archivos de `.mvn/`, los scripts de Gradle y una sustitución del comando de compilación en
`.editora/project.json`. La confianza se recuerda para la
carpeta que incluye el wrapper o, si no, para el proyecto que abriste, y **la heredan las
subcarpetas**, así que un repositorio con varios módulos pregunta una vez y un módulo nunca
cubre en silencio un script un nivel más arriba. Lo predeterminado es siempre sin confianza,
también cuando no se puede leer el archivo de confianza. La misma pregunta precede a
*Cargar todas las tareas…* de Gradle, a la compilación previa a Ejecutar y Depurar, y a la
alternativa de classpath de Maven.

![El diálogo ¿Compilar en la carpeta java?: una compilación en esta carpeta ejecuta código que aporta la propia carpeta, los plugins de pom.xml que ejecutaría enumerados por coordenadas, una advertencia de que una compilación puede leer, cambiar o borrar tus archivos, la ruta de la carpeta, y los botones Cancelar y Confiar en la carpeta y ejecutar](/screenshots/docs/trust-folder.png "Antes de la primera compilación en una carpeta, Editora enumera lo que se ejecutaría y pregunta.")

Rechazarlo significa que **no se ejecuta ninguna compilación**. Editora no recurre al
`mvn` o al `gradle` de tu `PATH`, porque eso no sería más seguro: un `pom.xml` o un
`build.gradle` hostil también ejecuta código a través de ellos, ya que los plugins de compilación y los scripts de Gradle
se ejecutan dentro del proceso.

Solo preguntan las compilaciones de Maven y Gradle. Cualquier otra herramienta de compilación (npm, Cargo, Go) lanza
tu propia cadena de herramientas, y Ejecutar y Depurar siempre invocan un intérprete del `PATH`, así que
ninguno de ellos pregunta. Las demás funciones protegidas de la tabla anterior tampoco preguntan:
cada una ofrece **Confiar en la carpeta** donde corresponde.

## Servidores de lenguaje y esquemas

La misma confianza cubre los servidores de lenguaje que ejecutan la compilación de un proyecto para cargarlo:
en una carpeta sin confianza, jdtls de Java arranca sin su compilación de Maven o Gradle,
y los servidores de Kotlin, Scala, Rust, Ruby, C# y Clojure esperan. Consulta
[Servidores que cargan la compilación de un proyecto](/docs/lsp#servers-that-load-a-projects-build).

También cubre dos funciones de XML. El
[servidor de `pom.xml` de Maven](/docs/xml#pomxml-and-the-maven-server) resuelve los
padres, plugins y repositorios que nombra un pom y puede ejecutar su código, así que un
`pom.xml` en una carpeta sin confianza se edita con el servidor XML simple hasta que
confíes en ella. Con [Descargar esquemas](/docs/xml#xml-settings) en *Solo en
carpetas de confianza*, el servidor XML descarga los esquemas que nombra un archivo solo en una
carpeta de confianza. En cada uno de estos casos el archivo ofrece **Confiar en la carpeta**, y
**Espacio de trabajo: confiar en esta carpeta** en la paleta confía en la carpeta del archivo activo:
el proyecto abierto cuando el archivo está en él o, si no, el propio proyecto Maven de un pom. Pregunta
primero, con Cancelar como opción predeterminada, y cubre también las compilaciones. Revocar la
carpeta vuelve a desactivarlas.

Revisa o revoca la confianza en **Ajustes → Avanzado → Carpetas de confianza**, con el
botón **Revocar** de la cabecera de la ventana de Maven o de Gradle (que muestra
*De confianza* o *Aún sin confianza*), o desde la paleta con
`workspace.manageTrust` y `workspace.revokeTrust`. Revocar una carpeta que
sigue cubierta por una carpeta padre de confianza te lo indica, en lugar de dar por hecha una revocación
que la carpeta padre anularía. **Eliminar todas** de la lista pregunta primero e indica cuántas
carpetas pierden la confianza.

Una carpeta en un [host remoto](/docs/remote) recibe la confianza por separado: confiar en
`/srv/app` en un servidor no confía en un `/srv/app` local, ni al revés.

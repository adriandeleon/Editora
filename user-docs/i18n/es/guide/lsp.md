---
title: Servidores de lenguaje (LSP)
description: "29 servidores de lenguaje: cómo los encuentra e instala Editora, las raíces del espacio de trabajo, los servidores en un host remoto o en un contenedor, y qué hacer mientras uno trabaja."
source: 0c6455c3e758
---

Editora habla el **Language Server Protocol**, así que con un servidor instalado
obtienes inteligencia real del lenguaje. LSP está **activado por defecto**: cada
servidor arranca en cuanto está instalado, y un archivo cuyo servidor falta
ofrece instalarlo. En una carpeta en la que no confías, los servidores que
ejecutarían la compilación del proyecto esperan
(consulta [Servidores que cargan la compilación de un proyecto](#servers-that-load-a-projects-build)).
El interruptor general es **Activar LSP (servidores de lenguaje)** en **Ajustes → LSP**.

Esta página trata de cómo encontrar, instalar y ejecutar servidores. Lo que
ofrece cada servidor está en [Navegar y leer código](/docs/lsp-navigation) y
[Cambiar código con un servidor](/docs/lsp-editing). Lo que es propio de un
lenguaje (los ajustes de su servidor, refactorizaciones adicionales, la
configuración del proyecto, la ejecución y la
depuración) está en la página de ese lenguaje: [Java](/docs/java),
[Python](/docs/python), [JavaScript & TypeScript](/docs/javascript-typescript),
[HTML](/docs/html), [CSS & JSON](/docs/html-css-json), [XML & pom.xml](/docs/xml),
[Shell & Bash](/docs/shell), [Kotlin](/docs/kotlin), [Groovy](/docs/groovy),
[Spring Boot](/docs/spring-boot), [Scala](/docs/scala), [Clojure](/docs/clojure), [Go](/docs/go),
[Rust](/docs/rust), [C & C++](/docs/c-cpp), [C#](/docs/csharp),
[Ruby](/docs/ruby), [PHP](/docs/php), [Elixir](/docs/elixir),
[PowerShell](/docs/powershell), [Dart](/docs/dart), [Lua](/docs/lua) y
[Typst](/docs/typst#language-server). Los lenguajes cuyo servidor no necesita
nada especial (YAML, TOML, Dockerfile, SQL, Terraform y Astro) se describen
en [Servidores sin página propia](#servers-without-a-page-of-their-own).

## Mientras el servidor trabaja

Los servidores que informan del trabajo largo por el canal de progreso de LSP
(jdtls importando e indexando un proyecto, gopls cargando paquetes, la primera
comprobación de rust-analyzer) mueven la barra de carga de la barra de estado y
muestran lo que están haciendo, con un título y un porcentaje, en el área de
eco. Cada mensaje empieza con el nombre del servidor del que viene, por
ejemplo `bash-language-server: …`.

El arranque termina con una línea que dice que ha acabado, como
`jdtls: Loaded and ready`. Aparece en cuanto el servidor está listo y lleva un momento sin trabajo
pendiente; en jdtls eso es después de importar el proyecto, no en su propio
"Ready" anterior. A partir de ahí, el trabajo en segundo plano (diagnósticos
tras una edición, una búsqueda) solo se muestra cuando sigue en marcha pasado
ese momento, y el trabajo que se mostró termina con otra línea de listo, así
que la última línea nunca parece una tarea a medias. El trabajo que un servidor
listo empezó pero nunca dio por terminado se considera acabado cuando el
servidor lleva 30 segundos en silencio, así que la línea de listo, y el final
de la barra de carga, siempre llegan. Una línea que repite la que se acaba de
mostrar se omite.

El elemento **LSP** de la barra de estado nombra el servidor del archivo que
tienes delante y lo que está haciendo: **LSP: jdtls · iniciando**, **· trabajando**
mientras importa o indexa, **· no responde** cuando sus peticiones caducan, y
nada después del nombre cuando está listo. Cuando se ha dado el servidor por
perdido (no paraba de fallar, fallaban sus peticiones o se negaba a arrancar),
el elemento se queda, marcado, como **· detenido**. Haz clic en él para abrir un
menú: reiniciar ese servidor, mostrar su registro, abrir Problemas, Doctor o
sus ajustes. La barra de carga sigue al mismo servidor: que el servidor de otro
archivo termine su trabajo no la detiene.

*LSP: Mostrar registro del servidor…* (`lsp.showServerLog`) abre lo que dijo un
servidor, el del archivo activo salvo que elijas otro: lo que escribió en
stderr, cada mensaje de registro que envió (también los de tipo Info, que el
Registro de la aplicación deja fuera) y sus avisos. Un servidor que falló o se
detuvo conserva su último registro hasta que termina otro del mismo tipo.

Los cambios externos en los archivos se reenvían a los servidores en marcha,
así que el modelo del proyecto de un servidor se mantiene al día después de un
`git checkout`, un cambio de rama, una compilación desde la línea de comandos o
una edición en un editor externo. En una ventana sin proyecto, y para un
servidor cuya carpeta está fuera del proyecto, Editora vigila él mismo la
carpeta del servidor (salvo las carpetas ocultas, `node_modules`, `__pycache__`
y los entornos virtuales), así que un módulo creado por `git` o por un terminal
se resuelve sin reiniciar.
Un servidor que muere a mitad de sesión (un fallo, una
terminación por falta de memoria, un handshake fallido) se anuncia en la barra
de estado, se borran sus diagnósticos obsoletos y se reinicia para los archivos
afectados, con un límite para que un servidor que no para de fallar no se
relance para siempre.

Un servidor que *responde* a una petición con un error interno no se confunde
con uno que no tiene nada que decir. El error se registra con el detalle del
propio servidor, y el primer fallo de cada tipo de petición se anuncia en la
barra de estado, como
`lemminx-maven: internal error on hover — see the log`. La información emergente dice entonces
*Falló la documentación emergente: …* con el motivo, en lugar de "No hay documentación en el cursor".
Tres errores internos seguidos sin una respuesta buena entre ellos detienen el
servidor solo para ese proyecto: el mismo servidor en otro proyecto sigue
funcionando. La barra de estado lo dice, Doctor muestra el servidor como una
advertencia con el motivo, y *LSP: Reiniciar servidor…* (`lsp.restartServer`) lo vuelve a intentar. Una respuesta que solo dice que la posición de la petición está desactualizada (algo
que puede causar una edición rápida) o que al servidor le falta la función se
anuncia, pero nunca detiene el servidor.

Un servidor que envía un mensaje de error propio, como el
*Failed to load workspace* de rust-analyzer, lo muestra como un error y lo
conserva en el Registro de mensajes, en lugar de como una línea de estado que
la siguiente sustituye.

Una sesión de depuración de Java se ejecuta dentro del servidor de lenguaje de
Java. *Reiniciar servidores de lenguaje* pregunta antes de terminar una, y un
reinicio que Editora haría por su cuenta (después de instalar Lombok, cuando
cambia el paquete del depurador, cuando confías en la carpeta o cambias el
comando del servidor) espera hasta que termina la sesión de depuración.
Retirar la confianza en una carpeta detiene el servidor al momento.

## Los servidores se detectan solos, nunca vienen incluidos

Editora no incluye servidores de lenguaje. Busca cada uno en tu `PATH` (un
campo de Ajustes puede sustituir el comando de cada servidor) y lo usa si está.
Se admiten veintinueve servidores:

- **Java** (`jdtls`), **TypeScript / JavaScript** (`typescript-language-server`),
  **Python** (`pyright-langserver`), **Go** (`gopls`), **Rust**
  (`rust-analyzer`), **C / C++** (`clangd`), **C#** (`csharp-ls`)
- **Ruby** (`ruby-lsp`), **PHP** (`phpactor`), **Kotlin**
  (el Kotlin LSP de JetBrains, `kotlin-lsp`), **Groovy** (`gls`, de gvy), **Clojure** (`clojure-lsp`),
  **Scala** (Metals), **Lua** (`lua-language-server`), **Elixir** (ElixirLS, `elixir-ls`),
  **PowerShell** ([PowerShell Editor Services](/docs/powershell#language-server), sobre `pwsh`),
  **Dart** ([el servidor de análisis de Dart](/docs/dart#language-server), `dart language-server`)
- **Astro** (`astro-ls`), **HTML** (`vscode-html-language-server`), **CSS**
  (`vscode-css-language-server`), **JSON** (`vscode-json-language-server`),
  **YAML** (`yaml-language-server`), **XML** (`lemminx`), **Bash**
  (`bash-language-server`), **Dockerfile** (`docker-langserver`), **SQL**
  (`sqls`), **Terraform** (`terraform-ls`), **TOML** (`taplo`), **Typst**
  (`tinymist`)

Los servidores de HTML, CSS y JSON vienen de un solo paquete npm,
**vscode-langservers-extracted** (los servidores sacados de VS Code), así que
una instalación trae los tres; consulta [CSS & JSON](/docs/html-css-json#language-servers)
e [Instalarlo](/docs/html-language-server#installing-it) en la página de HTML.

También hay un **servidor de `pom.xml` que conoce Maven** (lemminx en la JVM más
la extensión lemminx-maven), que aparece como **lemminx-maven** en Ajustes,
Doctor y la barra de estado, donde el servidor XML es **lemminx**. Un `pom.xml`
en una carpeta de confianza recibe de él el completado de dependencias, plugins
y GAV, mientras todos los demás archivos XML siguen con el lemminx nativo y
rápido; consulta
[pom.xml y el servidor de Maven](/docs/xml#pomxml-and-the-maven-server).

### Servidores sin página propia

Estos servidores no necesitan nada más de lo que describe esta página. Cada uno
tiene una tarjeta en **Ajustes → LSP** con su comando y un botón **Instalar…**:

| Lenguaje | Servidor | Archivos | Se instala con |
| --- | --- | --- | --- |
| YAML | `yaml-language-server` | `.yaml`, `.yml` | npm |
| TOML | `taplo` | `.toml`, como `Cargo.toml` y `pyproject.toml` | npm |
| Dockerfile | `docker-langserver` | `Dockerfile` y `Containerfile`, también con un sufijo como `Dockerfile.dev` | npm |
| SQL | `sqls` | `.sql` | `go install` (necesita Go) |
| Terraform | `terraform-ls` | `.tf`, `.tfvars`, `.hcl` | una versión descargada |
| Astro | `astro-ls` | `.astro` | npm, con un SDK de TypeScript (consulta [Instalación con un clic](#one-click-install)) |

Dan lo que ofrece el servidor: diagnósticos, autocompletado, información
emergente, el esquema y, donde el servidor formatea, Formatear documento. Las
gramáticas que colorean estos archivos aparecen en [Lenguajes compatibles](/docs/languages#supported-languages).

**Ajustes → LSP** muestra los servidores de un lenguaje cada vez: elígelo en
**Lenguaje**. Una búsqueda en Ajustes ignora esa elección y muestra todos los
lenguajes con alguna coincidencia. Cada servidor tiene ahí una tarjeta: su
interruptor de activación, su campo de comando con **Examinar…**, y una línea
**Detectado** como *jdtls: encontrado (/usr/bin/jdtls)* o *rust-analyzer: no
encontrado*, con un botón **Instalar…** mientras falta. Un comando en blanco usa
el programa de tu `PATH`. Mientras **Activar LSP (servidores de lenguaje)** está
desactivado, las tarjetas aparecen en gris y una nota te dice que lo actives.
Los interruptores de las sugerencias en línea, las lentes de código y las demás
funciones del servidor están en la tarjeta **Funciones del servidor de lenguaje**
de Ajustes → Autocompletado; la página LSP enlaza allí.
[Doctor](/docs/doctor) informa de la misma detección para todos los servidores
activados en un solo sitio.

### Servidores de lenguaje propios

Un lenguaje para el que Editora no tiene servidor puede tener uno tuyo:
cualquier programa que hable el Language Server Protocol por la entrada y la
salida estándar. Ejecuta
**LSP: Editar servidores de lenguaje** (`lsp.editCustomServers`); abre
`language-servers.json` en la [carpeta de configuración](/docs/configuration#config-directory),
escrito con un ejemplo comentado la primera vez:

```jsonc
{
  "servers": [
    {
      "id": "zls",
      "name": "ZLS",
      "command": ["zls"],
      "languages": ["zig"],
      "rootMarkers": ["build.zig", ".git"],
      "initializationOptions": {},
      "settings": { "zls": { "enable_snippets": true } }
    }
  ]
}
```

- `command` es el programa y sus argumentos, una cadena cada uno. Un nombre
  solo se busca en tu `PATH`.
- `languages` son ids de lenguaje del editor: uno de los de Editora (el nombre
  de la barra de estado) o uno de los [tuyos](/docs/languages#languages-of-your-own).
  Un lenguaje al que sirve uno de los servidores de Editora se queda con él;
  para ejecutar otro programa para ese lenguaje, cambia el comando de ese
  servidor en Ajustes → LSP.
- `rootMarkers` son los archivos que marcan la raíz de un proyecto: la carpeta
  más cercana por encima de un archivo que tenga uno es el espacio de trabajo
  del servidor. Sin ellos es el repositorio (`.git`).
- `initializationOptions` se envía cuando el servidor arranca. `settings`
  responde a las peticiones `workspace/configuration` del servidor por sección
  (`zls`, o `zls.enable_snippets`), y se envía como `workspace/didChangeConfiguration`.
- `"enabled": false` mantiene un servidor en el archivo sin arrancarlo.

Guardar el archivo en Editora arranca los servidores que añade y detiene los
que quita. Ajustes → LSP lista tus servidores al principio de la página, con
**Editar…** para abrir el archivo, y [Doctor](/docs/doctor) comprueba cada uno
igual que comprueba los de Editora: si se encuentra su programa y si sigue
fallando. Su **Ajustes…** abre `language-servers.json`. Un servidor tuyo recibe lo que Editora da a todos los servidores: diagnósticos
en Problemas, autocompletado, información emergente, Ir a la definición,
referencias, renombrado, acciones de código, formato y lo demás, en la medida
en que el servidor lo ofrezca. Se ejecuta también en un
[host remoto](#language-servers-on-a-remote-host) o en un contenedor, con el
mismo comando allí. El archivo es de la propia carpeta de configuración; un
proyecto no puede añadir servidores.

Un [complemento](/docs/plugins#languages-and-language-servers) puede traer un
servidor de la misma forma, y se ejecuta como los tuyos: solo mientras LSP está
activado, con las mismas comprobaciones de Doctor, y aparece en Ajustes → LSP y
en Doctor con el nombre del complemento. Un servidor tuyo gana al de un
complemento: uno con el mismo `id` lo sustituye (así
`{"id": "<its id>", "command": ["x"], "languages": ["x"], "enabled": false}`
lo desactiva sin desactivar el complemento), y un lenguaje al que sirve tu
servidor se queda con el tuyo. El servidor de un complemento nunca se queda
con un lenguaje al que sirve uno de los servidores de Editora.

### Sustituciones por proyecto

Un proyecto puede incluir en el repositorio un `.editora/settings.json` que diga
**qué servidor ejecutar para un lenguaje y si ejecutarlo**, lo que sustituye tu
preferencia global para cualquiera que abra ese proyecto. También puede fijar
las [opciones del servidor de Bash](/docs/shell#bash-server-options) y las
[del servidor de HTML](/docs/html-language-server#settings--lsp--html). Esto
resuelve el caso de un repositorio que necesita un servidor con JDK 17 y otro
que necesita uno con JDK 25, sin que nadie tenga que acordarse de cambiar un
ajuste al pasar de uno a otro. El mismo archivo también puede fijar la sangría,
las reglas verticales, los comandos de compilación y los programas del
depurador; consulta
[proyectos](/docs/workspace#settings-a-project-can-commit) y la lista completa en
[Configuración](/docs/configuration#inside-a-project).

Como esos comandos son programas que se ejecutan en tu máquina, solo se aplican
a una **carpeta de confianza**. En una carpeta que no es de confianza, los
comandos de servidor del proyecto (y cualquier intento de volver a activar un
servidor que desactivaste) se ignoran hasta que ejecutas
*Proyecto: Confiar en los ajustes de este proyecto* (`lsp.trustProjectSettings`).

Ajustes → LSP muestra tus propios comandos. Cuando el proyecto de la ventana
sustituye un servidor, la tarjeta de ese servidor lo dice: qué comando ejecuta
el proyecto, cuál pide ejecutar hasta que confíes en él, o que activa o
desactiva el servidor.

El `.editora/settings.json` de un proyecto remoto no se lee; fija el comando de
un servidor para un host en Ajustes → Remoto (consulta
[Servidores de lenguaje en un host remoto](#language-servers-on-a-remote-host)).

### Servidores que cargan la compilación de un proyecto

Algunos servidores ejecutan el propio código del proyecto solo para cargarlo:
los scripts de una compilación de Gradle, las extensiones de compilación de
Maven, los scripts de compilación y las macros procedurales de Rust, un
`Gemfile` y los complementos de Ruby LSP, los proyectos de MSBuild, Leiningen,
los paquetes npm propios de un proyecto, los proveedores de Terraform, un
autoloader de Composer. En una carpeta en la que no has
[confiado](/docs/trusted-folders), Editora lo frena:

| Servidor | En una carpeta que no es de confianza |
| --- | --- |
| Java (jdtls) | Arranca sin la compilación de Maven o Gradle. Las comprobaciones de sintaxis, los tipos del JDK y la navegación dentro del archivo siguen funcionando. |
| Kotlin | Espera cuando la carpeta tiene un `pom.xml`, `build.gradle(.kts)` o `settings.gradle(.kts)`. |
| Groovy | Espera cuando la carpeta, o una carpeta un nivel por debajo, tiene una compilación de Gradle o Maven (o su wrapper) o una carpeta `.bsp`, o una carpeta superior tiene un `settings.gradle(.kts)`: el servidor resuelve las dependencias de la compilación al arrancar. |
| Spring Boot | No se usa: un `application.properties` o `.yml` de Spring Boot se queda en el servidor de su lenguaje sin más. El servidor construye el modelo Maven del proyecto, o su modelo Gradle, lo que ejecuta los scripts de compilación. |
| Scala (Metals) | Espera cuando la carpeta tiene un `build.sbt`, `build.sc`, `build.mill`, `build.mill.yaml` o `project.scala`, o una carpeta `.bsp` o `.bloop`. |
| Rust (rust-analyzer) | Espera cuando la carpeta o cualquier carpeta un nivel por debajo (incluidas las carpetas que empiezan por punto y `build/`) tiene un `Cargo.toml` o `rust-project.json`, o una carpeta superior tiene uno. |
| Ruby (Ruby LSP) | Siempre espera: el servidor carga cada complemento de Ruby LSP (`ruby_lsp/**/addon.rb`) en cualquier lugar de la carpeta y ejecuta Bundler sobre un `Gemfile` aquí o en una carpeta superior. |
| C# (csharp-ls) | Espera cuando la carpeta, o una carpeta hasta dos niveles por debajo, tiene una solución, un archivo de proyecto o `Directory.Build.props`/`.targets`, o una carpeta superior tiene `Directory.Build.props`/`.targets`. |
| Clojure (clojure-lsp) | Espera cuando la carpeta tiene un `project.clj`, `build.boot`, `shadow-cljs.edn` o `.lsp/config.edn` (que puede nombrar el comando del classpath). Un `deps.edn` o `bb.edn` se lee como datos y no lo frena. |
| Dart (servidor de análisis) | Espera cuando la carpeta o una carpeta superior tiene un `analysis_options.yaml`, que puede nombrar complementos del analizador que el servidor ejecuta. |
| Elixir (ElixirLS) | Espera cuando la carpeta tiene un `mix.exs`: el servidor compila el proyecto Mix, y `mix.exs` es código Elixir. |
| Astro (astro-ls) | Espera cuando la carpeta o una carpeta superior tiene un `node_modules`: el servidor carga de ahí los paquetes del framework del proyecto y Prettier. |
| Terraform (terraform-ls) | Espera cuando un módulo hasta tres niveles por debajo tiene una carpeta `.terraform`: el servidor arranca los proveedores instalados ahí para obtener sus esquemas. |
| PHP (Phpactor) | Espera cuando la carpeta tiene un `vendor/autoload.php`, `.phpactor.json` o `.phpactor.yml`: el servidor carga el autoloader de Composer, y su configuración puede activar herramientas de `vendor/bin`. |

Una carpeta demasiado grande para terminar de recorrerla (más de 400 carpetas)
se da por que tiene compilación, así que el servidor espera en lugar de arrancar
en una carpeta que no se ha revisado entera.

Un archivo de uno de estos lenguajes lo dice, con **Confiar en la carpeta** y
**Ahora no**. El botón confía en la carpeta al momento; **¿Qué permite confiar?**
junto al mensaje lista todo lo que la confianza permite ejecutar a la carpeta, y
pregunta ahí. **Espacio de trabajo: Confiar en esta carpeta** hace la misma
pregunta. Hasta entonces la barra de estado dice que el servidor se ejecuta sin
la compilación del proyecto (solo comprobaciones de sintaxis).
Confiar reinicia el servidor con la compilación; quitar la confianza en Ajustes → Avanzado →
Carpetas de confianza lo vuelve a detener. Un archivo suelto sin compilación al
lado arranca su servidor como siempre. Los demás servidores, Pyright entre
ellos, no se frenan.

## Instalación con un clic

Si un servidor no está instalado, Editora puede descargarlo por ti. Todos los
servidores menos dos se cubren con uno de los canales de abajo, elegido para
cada servidor. Las dos excepciones vienen con algo que instalas tú: el servidor
de análisis de **Dart** forma parte del SDK de Dart (y por tanto del de
Flutter), y el servidor de **PowerShell**, PowerShell Editor Services, viene de
la extensión de PowerShell de VS Code o de su zip de versión
(consulta [Instalar PSES](/docs/powershell#installing-pses)). Los
canales:

- Paquetes **npm** (Astro, Bash, YAML, Dockerfile, TOML, Python/Pyright), que
  necesitan Node.
- **Paquetes npm fijados** para TypeScript / JavaScript, typescript-language-server
  5.3.0 y TypeScript 5.9.3, instalados con npm en la carpeta propia de Editora
  en lugar de globalmente (consulta [TypeScript y JavaScript](/docs/javascript-typescript#language-server)).
  Necesitan Node.
- Un **paquete npm fijado** para HTML, CSS y JSON, vscode-langservers-extracted
  4.10.0, instalado con npm en la carpeta propia de Editora en lugar de
  globalmente (consulta [Instalarlo](/docs/html-language-server#installing-it)). Necesita Node.
- Instalaciones con la **cadena de herramientas** que usan el gestor de paquetes
  del propio lenguaje (Go, Ruby, C#, Rust, PHP, y SQL, cuyo `sqls` se instala
  con `go install`), que solo se ejecutan cuando esa cadena de herramientas ya
  está en tu `PATH`.
- Versiones **binarias** descargadas por sistema operativo y arquitectura
  (clangd, terraform-ls, Lua y tinymist para Typst), cada una comprobada contra
  el SHA-256 que publica su autor (el digest de la versión en GitHub, o el
  `SHA256SUMS` de HashiCorp) y extraída en tu carpeta de configuración. Una
  descarga que no coincide no se instala.
- **ElixirLS**, el servidor y depurador de Elixir en uno, desde el zip de su
  versión fijada 0.31.1 comprobado contra su SHA-256 (**Instalar…** en la
  tarjeta de Elixir de **Ajustes → Depuración**). Su primer arranque lo compila
  con tu Elixir, lo que lleva uno o dos minutos. También compila tu proyecto
  Mix, así que espera hasta que confíes en la carpeta.
- Un **binario nativo fijado** para lemminx, el servidor XML, de una versión de
  vscode-xml, con el zip y el programa comprobados contra el SHA-256 de la
  versión (consulta [Instalar lemminx](/docs/xml#installing-lemminx)).
- Una **versión fijada** para el servidor de Java, Eclipse JDT LS (la versión
  está en [El servidor de Java y tu proyecto](/docs/java#language-server)),
  comprobada contra su SHA-256 fijado y desempaquetada en tu carpeta de configuración. Un servidor instalado antes conserva su versión hasta
  que lo vuelves a instalar.
- Una **distribución fijada** para el servidor de Kotlin, comprobada contra su
  suma de comprobación publicada. Son unos 370 MB de descarga y unos 1,2 GB una
  vez instalada, porque trae su propio entorno de ejecución de Java, así que
  Editora pregunta antes de empezar.
- Un **zip para la JVM con sus dependencias** para el servidor de `pom.xml` que
  conoce Maven, que necesita un JDK, más tres JAR de Maven Central que el zip
  deja fuera, cada uno comprobado contra su suma de comprobación publicada. El
  servidor se arranca y se le hace una petición antes de conservar la
  instalación.
- Un **único JAR** para el servidor de Groovy (`gls`, de gvy), fijado a una versión y comprobado
  contra su suma de comprobación publicada. Se ejecuta con el JDK elegido para
  compilaciones y ejecuciones (Java 17 o posterior).
- Un **binario nativo fijado** para clojure-lsp, uno por sistema operativo y
  arquitectura, cada uno comprobado contra su SHA-256 antes de desempaquetarlo.
  No necesita JVM.
- **Coursier** para Metals, el servidor de Scala, que solo se publica como
  artefactos de Maven: Editora descarga el lanzador de coursier (fijado, y
  comprobado contra su suma de comprobación publicada), que descarga los JAR de
  Metals en tu carpeta de configuración.
  Se ejecuta con el JDK elegido para compilaciones y ejecuciones (Java 17 o posterior).

Hay tres puntos de entrada: un botón **Instalar…** por servidor en **Ajustes → LSP**, un
**banner** en el editor cuando abres un archivo cuyo servidor falta (desactiva
el aviso con `view.toggleInstallPrompts`; su **Ahora no** dura para todos los
archivos de ese tipo en la ventana), y el selector **Instalar: Servidor de lenguaje…**
(`install.languageServer`). Después de instalarlo, el servidor se detecta solo
y se activa sin reiniciar. Editora nunca instala los entornos de ejecución de
base (Node, Python, Go, …); si falta uno, te dice cuál instalar primero.

Un servidor que Editora no puede instalar (el de Dart, el de PowerShell o uno
de los tuyos en `language-servers.json`) también recibe un banner cuando está
activado pero no se encuentra: nombra el programa que buscó Editora, y su botón
abre el lugar donde se fija ese
comando (la tarjeta del servidor en Ajustes → LSP, o `language-servers.json`
para uno de los tuyos). **Ahora no** funciona igual que para Instalar.

**LSP: Alternar servidor…** y **LSP: Establecer comando del servidor…** listan
todos los servidores por nombre, los tuyos al final; elegir uno de los tuyos
abre `language-servers.json`, donde están su interruptor y su comando. Un
comando que fijas ahí y que no está en tu
`PATH` ni es un archivo ejecutable se guarda igualmente (puede estar pensado
para un host remoto), y la barra de estado avisa de que puede que el servidor
no arranque.

El servidor de Bash analiza con ShellCheck y formatea con shfmt, que no instala
él mismo. Editora instala esos dos por separado; consulta
[ShellCheck y shfmt](/docs/shell#shellcheck-and-shfmt).

Instalar encima de una versión existente se puede reintentar sin riesgo. Un
servidor descargado se desempaqueta junto al instalado y lo sustituye solo
cuando está completo y es la herramienta esperada, así que una instalación
fallida o interrumpida deja en su sitio la versión que funciona.

Para Astro, el arranque también localiza el SDK de TypeScript que necesita
`astro-ls`, ya esté elevado en el espacio de trabajo o sea el TypeScript 5.9.3
propio de Editora, la misma copia que usa el
[servidor de TypeScript / JavaScript](/docs/javascript-typescript#language-server).
Un SDK de TypeScript dentro del proyecto solo se carga desde una carpeta de
confianza; si no, Editora usa el suyo o el que está junto al servidor, o no
arranca el servidor hasta que confíes en la carpeta. El aviso de confianza lista el SDK cuando la carpeta tiene un
`astro.config.*` o hay un archivo `.astro` abierto.

## Raíces del espacio de trabajo y ciclo de vida

Un servidor se ejecuta una vez por cada raíz del espacio de trabajo. La raíz es
el proyecto activo; si no, el marcador de compilación más cercano (`pom.xml`,
`package.json`, `go.mod`, `Cargo.toml`, etc.); si no, la carpeta del archivo.
Los archivos del mismo lenguaje en un proyecto comparten
un único servidor. Python busca antes sus propios marcadores, y un subproyecto
de Python dentro de un proyecto recibe un servidor propio; consulta
[Subproyectos de Python](/docs/python#python-sub-projects).
Una página HTML sin proyecto, y sin `package.json` ni `.git` por encima (uno en
tu carpeta personal o por encima de ella no cuenta), tiene su raíz en la raíz de
su sitio, según la misma regla que usa la vista previa en vivo de HTML: la
carpeta más cercana con un
`index.html`, y después hacia arriba mientras la carpeta de encima también
tenga uno, sin entrar nunca en tu carpeta personal, Descargas, Escritorio,
Documentos ni una carpeta temporal. Así todo el sitio estático comparte un
servidor, sus enlaces `/css/…` se resuelven, y Ctrl-clic y
el navegador coinciden. Una página con un `package.json` o `.git` por encima
tiene ahí su raíz, mientras la vista previa sigue sirviendo la raíz de su sitio,
así que las dos solo coinciden cuando esa carpeta es la raíz del sitio (consulta
[Qué se sirve](/docs/html-live-preview#what-is-served)). Ir a la definición en un enlace `/…`
y las comprobaciones del marcado usan la raíz del servidor para una página
fuera del proyecto aunque no haya ningún servidor en marcha.

Un archivo directamente en tu carpeta personal, en la carpeta de archivos
temporales o en lo más alto de una unidad (`~/.bashrc`, `/tmp/x.sh`) tiene esa
carpeta entera como raíz. Editora le dice al servidor de Bash que no recorra
esa carpeta en busca de otros scripts, así que abrir un archivo suelto no
recorre toda tu carpeta personal. El propio archivo sigue recibiendo
diagnósticos, autocompletado y navegación.

**Un proceso de servidor puede servir a varias raíces.** Un servidor que acepta
carpetas del espacio de trabajo a medida que llegan y se van (Pyright, gopls,
rust-analyzer, yaml-language-server y otros que lo dicen al arrancar) recibe
una segunda raíz de la misma ventana como una carpeta más del espacio de
trabajo en lugar de un segundo proceso: un subproyecto de Python, o un archivo
Go de otro repositorio. Cada raíz conserva sus propios ajustes, como el `.venv`
propio de un subproyecto de Python, y sus diagnósticos e Ir a la definición
funcionan como antes. Una raíz sale del espacio de trabajo del servidor tres
minutos después de que se cierre su último archivo, y vuelve cuando abres uno
otra vez. Los servidores de Java, XML, Maven, HTML, Bash, TypeScript y Astro,
que arrancan con ajustes tomados de su raíz, se siguen ejecutando una vez por
raíz, igual que un servidor que no acepta
carpetas del espacio de trabajo (typescript-language-server), y todos los
servidores de un proyecto en un host remoto, en un contenedor o en WSL. Un
servidor que carga la compilación de un proyecto
(rust-analyzer, por ejemplo) solo añade una raíz cuando las dos son carpetas de
confianza, y retirar la confianza en una raíz unida lo reinicia. Arranca Editora con
`-Deditora.lsp.multiRoot=false` para volver a ejecutar un servidor por raíz.

Los servidores arrancan **por pestaña, a medida que la visitas**, en lugar de
todos a la vez mientras se restaura una sesión, y **se apagan cuando se cierra
su último archivo**, tras un periodo de gracia de tres minutos para que volver
a abrir un archivo encuentre el servidor ya caliente. Una pregunta que un agente
hace al servidor de un proyecto sin ningún archivo abierto (sus problemas,
referencias, símbolos, una definición o un hover) cuenta como uso: el servidor
se detiene tres minutos después de que se cerrara su último archivo y se hiciera
su última pregunta, lo que ocurra más tarde.

**Los servidores grandes se turnan.** jdtls (Java), el servidor de Kotlin y
Metals (Scala) ocupan uno o dos gigabytes cada uno, e indexar un proyecto grande
mantiene ocupados varios núcleos durante un minuto. pyright (Python) se les une
en un proyecto grande (2.000 archivos Python o más): buscar en todo el proyecto
(Ir al símbolo en el espacio de trabajo, Buscar referencias, la búsqueda de
símbolos de un agente) le hace leer todos los archivos, y después ocupa
1,5–4 GB. Tengas abiertas las ventanas y los worktrees de agente que tengas,
Editora ejecuta como máximo de uno a seis de ellos a la vez, según la memoria de
tu equipo (uno con 8 GB, dos con 16 GB, cinco con 32 GB, seis con 64 GB o más),
y deja que como máximo de uno a tres indexen un proyecto desde cero a la vez
(más con 32 GB y 8 núcleos). Un servidor por encima del límite espera, y la
barra de estado lo dice («jdtls: Java espera un hueco libre»); arranca cuando
otro se detiene. Un servidor cuyos archivos están todos cerrados, y al que
ningún agente ha preguntado nada en los últimos tres minutos, se detiene en el
acto para hacer sitio, en lugar de tras su periodo de gracia. Un proyecto Java
abierto antes vuelve a arrancar desde su índice guardado en unos segundos y no
espera a que se indexe otro proyecto. Un servidor de TypeScript con más memoria
que la predeterminada de Node (consulta
[JavaScript & TypeScript](/docs/javascript-typescript#language-server)) también
cuenta en un proyecto grande (2.000 archivos TypeScript y JavaScript o más),
ponderado por su memoria. Los demás servidores (TypeScript con su memoria
predeterminada o en un proyecto más pequeño, XML, …), y pyright en un proyecto
más pequeño, nunca esperan.
pyright y TypeScript nunca esperan a que se indexe otro proyecto, solo a un
hueco.

**Dos ventanas sobre un mismo proyecto comparten sus servidores de lenguaje.** La
segunda ventana se une a los servidores que ejecuta la primera, así que un
proyecto Java no se importa dos veces y la segunda ventana no cuesta memoria
adicional (un jdtls ocupa unos 1,5 GB). Lo mismo vale para todos los servidores
que se ejecutan en este equipo (pyright, gopls, rust-analyzer, …); los servidores
de un proyecto remoto pertenecen a su ventana. Las dos ventanas muestran sus diagnósticos; una ventana que
se abre mientras jdtls todavía está importando el proyecto espera a que termine
antes de decir que el proyecto está listo. Una pregunta
que hace el servidor, como qué clase importar,
va a la ventana en la que estás trabajando. Cerrar una ventana deja el
servidor a la otra, y se detiene cuando se cierra la última ventana. Reiniciarlo
en cualquiera de las dos ventanas lo reinicia para ambas, y la otra ventana
vuelve a abrir sus archivos en el nuevo servidor. El servidor de Spring Boot se
comparte entre ventanas de la misma forma.

*LSP: Reiniciar servidor…* (`lsp.restartServer`) reinicia un servidor, el del
archivo activo salvo que elijas otro, y deja en marcha todos los demás. *LSP:
Reiniciar servidores de lenguaje* (`lsp.restartServers`) reinicia todos los
servidores de la ventana, en todos los proyectos. Los dos preguntan antes
cuando hay una sesión de depuración de Java en marcha dentro del servidor de
Java, ya que reiniciarlo termina esa sesión. Los proyectos en un host remoto, en un contenedor o en
WSL siguen teniendo un servidor por ventana.

jdtls conserva un índice por cada carpeta Java que has abierto, en
`jdtls-workspaces` dentro de tu carpeta de configuración: unos 40 MB cada uno, y
a menudo mucho más.
**LSP: Borrar cachés de índice de Java** (`lsp.clearJavaIndexCaches`) borra
todos los índices que no está usando ningún servidor en marcha e informa del
espacio que liberó; los que están en uso se conservan y se cuentan. jdtls
reconstruye el índice de un proyecto la próxima vez que se abre el
proyecto. También funciona con LSP desactivado.

Los índices del JDK y de tus bibliotecas se guardan una sola vez para todos los
proyectos, en `jdtls-shared-index` junto a `jdtls-workspaces`, así que cada
proyecto o worktree adicional solo añade sus propias fuentes. El comando también
vacía esa carpeta, pero solo cuando no hay ningún servidor de Java en marcha, ni
en esta ventana ni en ningún otro Editora; si no, la conserva y la cuenta con los
que están en uso.

Un archivo Java sin nombre `.java` (un script shebang sin extensión con
`java --source 25`, o un archivo marcado como Java en la barra de estado) se le
muestra a jdtls como una copia `.java` temporal, ya que jdtls solo trabaja con
archivos llamados `.java`. Recibe autocompletado, información emergente, el
esquema y los errores de sintaxis, y una importación que añade un autocompletado
va debajo de la línea `#!`. La copia está fuera de cualquier proyecto, así que
no se informa de errores de tipos. A un script en una carpeta remota no se le da
copia.

## Servidores de lenguaje en un host remoto

A un archivo de una [carpeta remota](/docs/remote) lo sirve un servidor de
lenguaje que se ejecuta en su host, una vez que ese host
[puede ejecutar comandos](/docs/remote#allowing-a-host-to-run-commands): el
autocompletado, la información emergente, los diagnósticos, ir a la definición,
renombrar y lo demás funcionan igual que en un archivo local. El servidor es el
que encuentra el `PATH` del host. Para usar otro, añade una línea
`server = command` para ese host en **Servidores de lenguaje**, en Ajustes →
Remoto, por ejemplo `python = basedpyright-langserver --stdio`. Un comando
fijado en Ajustes → LSP solo se usa en el host cuando es un nombre de programa
solo y no una ruta de esta máquina.

- Todos los archivos del host del proyecto comparten el servidor del proyecto,
  incluido un archivo fuera de la carpeta del proyecto, como el código fuente de
  una biblioteca al que se llega con Ir a la definición.
- Los renombrados y demás ediciones entre archivos crean, mueven y borran
  archivos en el host.
- **`pom.xml`** usa el servidor XML normal del host, salvo que una línea
  `maven-pom = command` para el host, o un nombre de programa solo fijado en
  Ajustes → LSP, nombre allí un servidor de Maven. La copia propia de Editora,
  que se ejecuta desde una carpeta de esta máquina, nunca se envía al host. Lo
  mismo vale en un contenedor o en WSL.
- **Python**: a Pyright en el host se le indica el entorno virtual del proyecto
  tal como lo nombra el host, encontrado allí igual que lo encuentra
  [Ejecutar](/docs/run-debug), y si no, la herramienta `python` propia del host.
  El elemento de la barra de estado lo nombra, por ejemplo
  `python (.venv)`, sin ejecutarlo en esta máquina. Si se cae la conexión, se
  usa el `python3` propio del host.
- **Java** también funciona: jdtls se ejecuta en el host con los JDK del host y
  guarda su índice allí en `~/.cache/editora`.
  *LSP: Borrar cachés de índice de Java* solo borra los índices de esta máquina.
- Los archivos que cambian en el host, por ejemplo con `git pull` en un
  terminal, llegan al servidor cuando la ventana de Editora vuelve al frente, y
  cada minuto mientras sigue ahí. Cada comprobación lista hasta 300 carpetas y
  5.000 archivos, y se salta los entornos virtuales.
- Perder la conexión detiene los servidores del host sin informar de un fallo,
  y reconectar los vuelve a arrancar.
- El servidor de Astro todavía no se ejecuta en un host.

## Servidores de lenguaje en un contenedor o en WSL

Un proyecto cuyas herramientas [se ejecutan en un contenedor](/docs/remote#tools-in-a-container)
o, en Windows, [en una distribución de WSL](/docs/remote#tools-in-wsl-windows)
ejecuta allí sus servidores de lenguaje, cada uno el que encuentra el `PATH`
del contenedor o de la distribución, y se les indican los archivos por los
nombres que tienen dentro. Un comando
fijado en Ajustes → LSP solo se usa allí cuando es un nombre de programa solo.

- Cuando las herramientas del proyecto entran en un contenedor o salen de él,
  un servidor arrancado en el otro lado se detiene y sus archivos se vuelven a
  abrir en el correcto.
- **Java**: jdtls se ejecuta dentro con los JDK que encuentra allí, y guarda su
  índice en `~/.cache/editora` dentro, así que se conserva entre reinicios de
  Editora mientras dure el contenedor. *LSP: Borrar cachés de índice de Java*
  solo borra los índices de esta máquina.
- **Python**: a Pyright dentro se le indica el entorno virtual del proyecto por
  el nombre que tiene dentro, como en un host remoto.
- Los archivos que cambian dentro llegan al servidor igual que en un host
  remoto: cuando la ventana vuelve al frente, y cada minuto mientras sigue ahí.
- El servidor de Astro todavía no se ejecuta en un contenedor ni en una
  distribución.

## Encontrar el binario del servidor

Una aplicación lanzada desde la interfaz gráfica hereda un `PATH` recortado que
a menudo no incluye las carpetas de Homebrew, npm y los gestores de versiones.
Editora reconstruye el `PATH` a partir de tu shell de inicio de sesión más las
ubicaciones de instalación habituales antes de lanzar un servidor, lo que
recupera cosas como la carpeta bin del `node` de cada versión de nvm. Si aun así
no se encuentra un servidor, fija su ruta absoluta en Ajustes. Consulta
[Solución de problemas](/docs/troubleshooting#external-tools-arent-found)
para más detalles.

## Notas y límites

Un archivo llega a su servidor cuando ha terminado de cargarse, con todo su
texto en el único mensaje de apertura. El servidor nunca lo ve vacío primero,
así que un archivo XML no muestra un error pasajero "Premature end of file"
mientras se abre. La sangría que se le indica al servidor, que siguen las
correcciones rápidas y los archivos generados, se lee del archivo y se mantiene
al día mientras editas. La sincronización de documentos es **incremental** en
los servidores que la aceptan (la mayoría), con una resincronización completa
periódica como red de seguridad ante divergencias, y el resaltado semántico
transfiere solo lo que cambió en los servidores que admiten deltas de tokens.
Los diagnósticos de los archivos que no están abiertos se descartan por
defecto, para que la ventana Problemas se centre en lo que estás editando, y el
selector de todo el proyecto que hay encima lo levanta cuando lo quieres. Java
puede [organizar las importaciones y formatear al
guardar](/docs/java#java-only-assists), JavaScript y TypeScript tienen sus
propias [acciones al guardar](/docs/javascript-typescript#actions-on-save), y
Python puede [formatear al guardar](/docs/python#formatting-python) con Ruff o
Black; cualquier otro lenguaje cuyo servidor formatea puede
[formatear al guardar con el servidor de lenguaje](/docs/lsp-editing#format-on-save).

La biblioteca del protocolo es **LSP 3.18 / DAP 1.70**. Dos campos que amplió
afectan a Editora. El mensaje de un diagnóstico puede ser marcado en lugar de
texto sin formato; se usa el texto del marcado, así que un subrayado ondulado
siempre lleva su explicación. Una edición de documento puede ser una edición
de **fragmento** con marcadores `${1:name}`.
Editora la **rechaza** en lugar de aplicarla, ya que insertarla como texto sin
formato escribiría el marcado del marcador en tu archivo. Es la misma regla de
todo o nada que ya cubre la creación y el borrado de archivos, y en la práctica
ningún servidor envía una, porque Editora no anuncia esa capacidad.

## Lo que hacen los servidores

- [Navegar y leer código](/docs/lsp-navigation): ir a la definición, referencias, símbolos, jerarquía de llamadas y de tipos, información emergente, ayuda de firma, sugerencias en línea, lentes de código y diagnósticos de un servidor de lenguaje.
- [Cambiar código con un servidor](/docs/lsp-editing): acciones de código, correcciones rápidas, renombrar con vista previa, refactorizaciones de Java, formato, y los rangos de plegado y de selección del servidor.

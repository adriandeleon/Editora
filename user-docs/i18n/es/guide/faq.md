---
title: Preguntas frecuentes
description: "Licencia, telemetría, plataformas, firma, qué funciones están activadas por defecto, herramientas externas, velocidad de arranque y personalización."
source: c922200a798d
---

## ¿Editora es gratuito y de código abierto?

Sí, es gratuito y se publica bajo la licencia MIT. El código fuente está en
[GitHub](https://github.com/adriandeleon/Editora).

## ¿Se comunica con casa o recoge telemetría?

No hay cuentas, ni telemetría, ni analíticas, ni envío de informes de fallos (un
informe de problema es un archivo que tú decides adjuntar). No se recoge nada
sobre ti ni sobre tu código. Esto es todo lo que Editora envía por sí mismo a
través de la red:

- **La comprobación de actualizaciones.** En el primer arranque, la página de
  bienvenida pregunta si quieres buscar versiones nuevas, y no se envía nada
  hasta que respondes. Si dijiste que sí, unos segundos después de arrancar y
  como mucho una vez al día, Editora pregunta a la API de GitHub si existe una
  versión más reciente. No lleva nada sobre ti ni sobre tus archivos; GitHub ve
  tu dirección IP, como en cualquier petición, y la versión de Editora en el
  User-Agent. Es una casilla en **Ajustes → Avanzado → Actualizaciones**, o
  arranca con `-Deditora.updateCheck=off`. **Acerca de Editora** muestra la
  respuesta bajo la versión, cuándo respondió la última comprobación y un enlace
  **Comprobar ahora**.
- **GitHub, a través de tu propio `gh`.** Cuando la [CLI de GitHub](/docs/github)
  está instalada y con la sesión iniciada, abrir un repositorio de GitHub
  muestra sus pull requests, incidencias y ejecuciones de flujos de trabajo, y
  las comprobaciones de la rama en la que estás, con tus credenciales de `gh` y
  solo hacia GitHub. Desactiva **GitHub** en Ajustes para detenerlo.
- **Lo que pide una carpeta en la que confiaste.** Una vez que
  [confías en una carpeta](/docs/trusted-folders), su build de Maven o Gradle y
  los servidores de lenguaje que lo cargan descargan las dependencias del
  proyecto, y el servidor XML obtiene los esquemas que nombra un archivo
  (Ajustes → LSP → XML: *Descargar esquemas*).
- **Lo que pulsas.** Instalar un servidor de lenguaje o un depurador,
  **Buscar versiones más recientes** de Doctor, **Actualizar versiones** de Maven, las
  imágenes remotas en una vista previa de Markdown (pregunta antes), el registro
  de complementos y todo lo que ejecutes.
- **Las funciones de IA**, que están desactivadas por defecto. Si las activas,
  el texto sobre el que actúas se envía al punto de conexión que configures (un
  modelo local, o un proveedor para el que pongas una clave). Así es como
  funciona la función, y es la única parte de Editora que transmite tu código,
  así que sigue siendo opcional.

Las herramientas que Editora inicia por ti (ejecuciones, builds, el terminal,
los servidores de lenguaje) son tus propios programas. Al SDK de .NET y a
PowerShell se les indica que no envíen su telemetría
(`DOTNET_CLI_TELEMETRY_OPTOUT=1`, `POWERSHELL_TELEMETRY_OPTOUT=1`) salvo que tú
mismo definas esas variables; cualquier otra herramienta conserva sus propios
ajustes.

La [Sincronización de ajustes](/docs/settings-sync), también desactivada por
defecto, envía tus fragmentos, abreviaturas, plantillas, diccionario y los
atajos que cambiaste a un repositorio Git que tú nombras y que es tuyo, y a
ningún otro sitio.

Los complementos que instalas se ejecutan con acceso completo y pueden hacer lo
que quieran (ver más abajo).

## ¿Qué plataformas se admiten?

macOS (Intel y Apple Silicon), Windows (x64) y Linux (x64 y arm64).
Windows en ARM ejecuta el instalador x64 mediante emulación.

## ¿Necesito tener Java instalado?

No con los instaladores normales de cada plataforma; incluyen su propio entorno
de ejecución de Java. El fat jar portable sí necesita JDK 25 (`java -jar`).

Ejecutar tu propio código Java necesita un JDK, pero no necesariamente JDK 25.
Un programa de un solo archivo cuyo `main` es `public` se ejecuta en JDK 11 o
posterior; un archivo fuente compacto (un `void main` de nivel superior) o un
`main` que no es `public` necesita JDK 25. Un proyecto puede nombrar su propio
JDK (en `.jkit.toml`, `.sdkmanrc` y similares); si no, Editora usa el JDK
predeterminado de **Ajustes → Herramientas de compilación** y, si no, el `java`
de tu `PATH`. Consulta
[Ejecutar programas](/docs/run-debug#running-files) y
[El JDK del proyecto](/docs/build-tools#the-projects-jdk-maven-gradle-sbt-and-graalvm).

## El instalador dice que es de un desarrollador no identificado.

Es el instalador de Windows, que no está firmado. SmartScreen detiene el `.msi`
hasta que lo permites, y la petición de administrador que viene después (instala
para todos los usuarios) nombra al editor como *Desconocido*. Los pasos están en
[Solución de problemas](/docs/troubleshooting#a-launcher-is-blocked-on-first-run).

La aplicación de macOS está firmada y notarizada por Apple: macOS pregunta una
vez si abrir una aplicación descargada de Internet, y nada más. Las descargas de
Linux llevan firmas OpenPGP, y cada archivo de la versión tiene una atestación
de procedencia de compilación:
[Comprobar una descarga](/docs/getting-started#checking-a-download).

## ¿Qué funciones están desactivadas por defecto?

Menos de las que podrías pensar: solo las pocas que ejecutan código o acceden a
la red, como los complementos y las funciones de IA. Todo lo demás está
activado. Las funciones que manejan una herramienta externa, como Git o un
servidor de lenguaje, permanecen ocultas hasta que Editora encuentra esa
herramienta, así que una instalación nueva está despejada e instalar la
herramienta más adelante hace que la función aparezca sola.

[Activar las funciones más grandes](/docs/getting-started#turning-on-the-bigger-features)
enumera ambos grupos, con lo que necesita cada función. Los proyectos también
están activados desde el principio; **Ajustes → Espacio de trabajo** los
desactiva.

## ¿Qué pasa con los cambios sin guardar si Editora se bloquea?

Mientras una pestaña tiene cambios sin guardar, Editora guarda una copia de
recuperación de su texto en la carpeta de configuración, incluidos los búferes
sin título. Si el editor no se cierra con normalidad (un bloqueo, un kill, un
cierre de sesión, un corte de luz), el siguiente arranque muestra esas copias y
ofrece restaurarlas como pestañas sin guardar. Restaurar nunca escribe en tus
archivos. Consulta [recuperación tras un bloqueo](/docs/undo-history#crash-recovery).

Las versiones guardadas son otro asunto: cada guardado que cambia el archivo
queda registrado en el [Historial local](/docs/local-history).

## ¿Puedo usar los mismos fragmentos y plantillas en varios ordenadores?

Sí, con la [Sincronización de ajustes](/docs/settings-sync) (Beta, desactivada
por defecto). Mantiene iguales en todos los ordenadores los fragmentos, las
abreviaturas, las plantillas, tu diccionario personal y los atajos que cambiaste
(en todos los mapas de teclado) mediante un repositorio Git privado que es tuyo.
No se sincroniza qué mapa de teclado usas, ni tus demás preferencias, macros y
temas; para llevarlos a otro sitio, copia la
[carpeta de configuración](/docs/configuration) o usa **Exportar
configuración…**.

## ¿Cómo añado un lenguaje, un fragmento o una palabra al diccionario?

Lenguajes: pon una gramática de TextMate (`.tmLanguage.json`) en la carpeta
`grammars` de la carpeta de configuración, y sus archivos se abrirán con ella;
`languages.json` le da más extensiones, sus marcas de comentario y su sangría
([lenguajes propios](/docs/languages#languages-of-your-own)). Un servidor de
lenguaje propio para él va en `language-servers.json`
([servidores de lenguaje propios](/docs/lsp#language-servers-of-your-own)). Para
un solo archivo, haz clic en el lenguaje en la barra de estado, o ejecuta
**Búfer: Establecer lenguaje…** (`buffer.setLanguage`). Para pedir que un
lenguaje venga incluido en Editora,
[abre una incidencia](https://github.com/adriandeleon/Editora/issues).

Fragmentos: deja un `snippets/<language>.json` en tu carpeta de configuración
(sustituyen a los incluidos). Ortografía: "Añadir al diccionario" guarda en
`dictionary.txt`, y eliges un idioma por archivo con "Ortografía: Establecer
idioma…". Consulta [Configuración](/docs/configuration) y
[Resaltado, autocompletado y ortografía](/docs/languages).

## ¿Necesito instalar algo más?

No, para editar, las vistas previas y todo lo que funciona con texto plano. Sí,
para las funciones que manejan una herramienta externa, y es a propósito:
Editora recurre a `git`, `ripgrep`, los servidores de lenguaje y las
herramientas de diagramas que ya tienes en tu máquina en lugar de incluir sus
propias copias, así que obtienes tus versiones y tu configuración.

No se rompe nada cuando falta una herramienta. La función permanece oculta hasta
que la herramienta aparece. Ejecuta **Doctor** (`view.doctor`) para ver qué se
encontró, qué está configurado solo a medias y qué falta, con un botón de
instalación en las que Editora puede descargar por ti. Consulta
[Doctor](/docs/doctor).

## ¿Es un clon de Emacs? ¿Necesito saber Emacs?

No, y no. Emacs es el mapa de teclado predeterminado porque el modelo de edición
se hereda de Emacs: un kill ring, un mark ring, rectángulos con `C-x r`,
narrowing, query-replace, argumentos de prefijo con `C-u`. Si esa es tu memoria
muscular, la mayor parte ya está aquí, y
[La herencia de Emacs](/features/emacs-heritage) enumera lo que se trasladó y lo
que deliberadamente no.

Si no lo es, elige CUA, Sublime Text, VS Code o IntelliJ IDEA en
**Ajustes → Mapas de teclado** y nunca te encontrarás con un atajo `C-x`. No
hay Elisp, y todos los comandos se pueden descubrir por su nombre en la paleta,
en lugar de ser algo que tengas que saber de antemano. Para la edición modal,
activa el [Modo Vim](/docs/vim).

## ¿Cómo se compara con VS Code o IntelliJ?

Hay una página para eso: [cómo se compara Editora](/compare). Cubre mediciones
de arranque tomadas en una sola máquina con un solo método, en qué es más fuerte
cada editor y una sección sobre cuándo Editora probablemente no es la opción
adecuada para ti.

## ¿Puedo reasignar teclas o usar otro mapa de teclado?

Sí. En **Ajustes → Mapas de teclado** puedes cambiar entre Emacs
(predeterminado), CUA, Sublime Text, VS Code e IntelliJ IDEA, y reasignar
cualquier comando con el editor integrado. Los cambios se aplican al momento y
se guardan en `settings.json`. Consulta
[Mapas de teclado y atajos](/docs/keymaps).

## ¿Son seguros los complementos?

Los complementos están desactivados por defecto y se ejecutan con acceso
completo (sin sandbox), como una extensión de VS Code o de IntelliJ. El registro
añade defensas (una declaración de capacidades antes de activar uno, la
verificación sha-256 de las descargas y un índice firmado con Ed25519), pero aun
así solo deberías instalar complementos en los que confíes. Consulta
[Complementos](/docs/plugins).

## ¿Dónde están mis ajustes y cómo los restablezco?

En una carpeta de configuración (`~/.editora/` por defecto). Su ruta actual
aparece en **Acerca de Editora**. Puedes exportarla o restablecer los valores
predeterminados desde **Ajustes → Avanzado**, y usar una configuración
desechable con `--dev` o `--config-dir`. Un restablecimiento guarda antes las
preferencias anteriores como `settings.json.before-reset-<date>.bak` en esa
carpeta. Consulta [Configuración](/docs/configuration).

## ¿Tarda en arrancar? Es una aplicación Java.

Es lo que se suele suponer, así que aquí hay mediciones, tomadas con Editora
0.22.0 en octubre de 2026. En un MacBook Pro de 14 pulgadas con un Apple M5,
abriendo un solo archivo, Editora tenía su ventana en pantalla en unos 0,52
segundos, frente a 0,59 de VS Code y 2,2 de IntelliJ IDEA. Abriendo una carpeta
de proyecto real, tardó unos 0,58 segundos frente a 0,66 de VS Code y 3,2 de
IntelliJ. Una ventaja de menos de una décima de segundo sobre VS Code es real,
pero no la vas a notar, y son rearranques en caliente cronometrados hasta que
aparece la ventana, no arranques en frío ni indexación. La máquina, el método,
las salvedades y la variación entre ejecuciones están en
[cómo se compara Editora](/compare).

Las compilaciones nativas incorporan una caché de clases AOT, que por sí sola
supone aproximadamente un tercio del tiempo de arranque. Si el arranque o la
edición te parecen lentos alguna vez, consulta
[Solución de problemas](/docs/troubleshooting#performance).

## ¿Por qué JavaFX?

Editora es una sola base de código para macOS, Windows y Linux, distribuida como
una aplicación por plataforma con su propio entorno de ejecución de Java y sin
ningún motor de navegador dentro. JavaFX es lo que hace posible esa única base
de código:

- **Dibuja con la GPU y aplica estilos con CSS** en las tres plataformas, que es
  como funcionan los temas, la barra de título personalizada y las superficies
  propias del editor.
- **La JVM ya tiene la mayoría de las piezas de un editor:** LSP4J habla con los
  servidores de lenguaje, Apache MINA SSHD hace el desarrollo remoto, JediTerm y
  pty4j forman el terminal, y Jackson lee todos los archivos de configuración.
  La mayoría de los servidores de lenguaje que merecen la pena (jdtls, los
  servidores de Kotlin y Groovy, Metals, lemminx) también son programas de la
  JVM.
- **Las herramientas de Java mantienen a raya una base de código grande:** la
  comprobación de nulos es un error de compilación (NullAway), y las reglas de
  arquitectura son pruebas que hacen fallar la compilación.

Lo que cuesta, sin rodeos:

- **Memoria.** Unos 600 MB con la página de bienvenida abierta, y más en un
  proyecto grande. Un servidor de lenguaje como jdtls es una segunda JVM con su
  propio heap. Un editor en código nativo usa menos.
- **Arranque.** Una JVM arranca más despacio que el código nativo. Las
  compilaciones empaquetadas usan un entorno de ejecución recortado (jlink) y
  una caché de clases AOT para tener la ventana en pantalla en más o menos un
  segundo; consulta [¿Tarda en arrancar?](#is-it-slow-to-start-its-a-java-app).
- **La superficie de texto necesitó trabajo.** Editora edita con RichTextFX, e
  incluye sus propias bifurcaciones de esta (para las pistas en línea) y de
  Flowless, la lista virtual que hay debajo (para la velocidad de maquetación en
  archivos largos).

¿No has encontrado tu respuesta?
[Abre una incidencia](https://github.com/adriandeleon/Editora/issues).

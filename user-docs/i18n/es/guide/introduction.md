---
title: Introducción
description: "Qué es Editora y cómo está organizada la documentación."
source: 58cd23009fde
---

**Editora** es un editor de texto para programadores rápido, pensado para el teclado y multiplataforma.
Cada acción es un comando registrado, al que llegas con el mapa de teclado que elijas
(Emacs, CUA, Sublime Text, VS Code o IntelliJ IDEA) o con una paleta de comandos de búsqueda
difusa. Es libre y de código abierto bajo la licencia MIT.

Funciona en macOS, Windows y Linux, incluye su propio entorno de ejecución de Java en los
instaladores nativos y lo mantiene todo en local: sin cuentas, sin telemetría, sin llamadas
de analítica.

Editora se escribe con Claude Code, bajo salvaguardas que la compilación impone (la comprobación
de nulos como error de compilación, las reglas de arquitectura como pruebas, una prueba de regresión
para cada corrección): el [README](https://github.com/adriandeleon/Editora#how-its-built)
explica cómo, con las cifras.

![La ventana de Editora: la barra de menús y la barra de herramientas, dos pestañas de Java con ChordFormat.java en el editor, la ventana de herramientas Estructura a la derecha con los campos y métodos de la clase, la barra de ventanas de herramientas en la parte inferior y la barra de estado con la rama, la posición del cursor, el lenguaje, la sangría y la codificación](/screenshots/docs/main-window.png "La ventana principal: el editor en el centro, las ventanas de herramientas a los lados y abajo, y la barra de estado debajo de ellas.")

## Empieza aquí

- **[Primeros pasos](/docs/getting-started)**: instala Editora y aprende el
  puñado de teclas que lo hacen sentir rápido.
- **[Configuración](/docs/configuration)**: la carpeta de configuración, `settings.json`,
  y cómo se guardan las preferencias y el estado de la sesión.
- **[Mapas de teclado y atajos](/docs/keymaps)**: cambia de mapa de teclado o reasigna lo que quieras.

## Por área

Siguen los grupos de la barra lateral.

Primeros pasos:

- **[Primeros pasos](/docs/getting-started)**, **[Mapas de teclado y
  atajos](/docs/keymaps)** y **[Configuración](/docs/configuration)**,
  listados arriba en *Empieza aquí*.

Edición:

- **[Edición](/docs/editing)**: varios cursores, sangría automática, corchetes,
  comentarios y las pequeñas operaciones de texto.
- **[Fragmentos y plantillas](/docs/snippets-templates)**: expande código repetitivo y
  genera el esqueleto de archivos nuevos.
- **[Markdown, Mermaid y vista previa](/docs/markdown)**: la vista previa en vivo, la
  barra de formato, Mermaid y la exportación a PDF.
- **[EditorConfig](/docs/editorconfig)**: respeta el `.editorconfig` de un proyecto.
- **[Macros de teclado](/docs/macros)**: graba y reproduce ediciones.
- **[Historial de deshacer](/docs/undo-history)**: vuelve a cualquier punto de control reciente
  y recupera las ediciones sin guardar tras un cierre inesperado.
- **[Diagramas como código](/docs/diagrams)**: vista previa y exportación de DOT y PlantUML.
- **[Vistas previas inteligentes de archivos](/docs/previews)**: árboles de JSON/YAML/TOML/XML, documentación
  OpenAPI y archivos de configuración decodificados.

Inteligencia de código:

- **[Resaltado, autocompletado y ortografía](/docs/languages)**: gramáticas, lenguajes
  compatibles y autocompletado.
- **[Servidores de lenguaje (LSP)](/docs/lsp)**: definiciones, referencias, diagnósticos
  y autocompletado.

Navegación:

- **[Navegación y búsqueda](/docs/navigation)**: selectores de salto, búsqueda y
  búsqueda en todo el proyecto.
- **[Navegación por el código](/docs/code-navigation)**: ir a un símbolo, vistazo a la definición,
  desplazamiento fijo y archivos relacionados.

Ejecución y depuración:

- **[Ejecutar programas](/docs/run-debug)**: ejecuta archivos, la clase principal de un proyecto
  y configuraciones de ejecución guardadas, en local, en un host remoto o en un contenedor.
- **[Depuración](/docs/debugging)**: puntos de interrupción, paso a paso, valores, expresiones vigiladas e
  hilos en todos los lenguajes con un adaptador de depuración, desde Java, Python y
  JavaScript hasta Go, Rust, C y C++, C#, Ruby, PHP, Dart, Lua, Elixir, Bash
  y PowerShell.
- **[Herramientas de compilación](/docs/build-tools)**: Maven, npm, Cargo, Go y Gradle.
- **[Cliente HTTP](/docs/http-client)**: envía peticiones desde archivos `.http`.
- **[Despliegues](/docs/deployments)**: mantén un proyecto aquí y ejecútalo o depúralo
  en un host SSH.

Lenguajes:

- Lo que es propio de un lenguaje (su servidor de lenguaje, cómo se ejecuta, cómo se
  depura, sus frameworks de pruebas) está en su propia página, como [Java](/docs/java),
  [Python](/docs/python), [JavaScript &
  TypeScript](/docs/javascript-typescript), [Go](/docs/go) y
  [Rust](/docs/rust).
- **[HTML](/docs/html)**: edición de etiquetas, enlaces, comprobaciones del marcado, el servidor
  de lenguaje HTML y una vista previa en vivo en tu navegador.
- **[CSS & JSON](/docs/html-css-json)**: los servidores de lenguaje de CSS y JSON.
- **[Typst](/docs/typst)**: vista previa en vivo y exportación para archivos `.typ`.

Control de versiones:

- **[Git](/docs/git)**: la integración con Git incorporada.
- **[Diferencias y fusión](/docs/diff-merge)**: el visor de diff y el resolutor de fusiones.
- **[GitHub](/docs/github)**: pull requests, revisiones y registros de CI mediante la
  CLI `gh`.

Espacio de trabajo:

- **[Proyectos, ventanas y archivos](/docs/workspace)**: espacios de trabajo, pestañas, grupos
  de editores, modos de enfoque e Historial local.
- **[Mapa del proyecto](/docs/project-map)**: el proyecto como columnas de carpetas,
  archivos y símbolos, con tarjetas de código que puedes abrir una al lado de otra.
- **[Marcadores y notas](/docs/bookmarks-notes)**: marca líneas y anota el código.
- **[Archivos remotos (SFTP)](/docs/remote)**: edita por SSH y ejecuta Git, compilaciones,
  servidores de lenguaje y depuradores en el host.
- **[Resaltado de TODO](/docs/todo)**: resalta y lista los patrones TODO/FIXME.

Herramientas:

- **[Terminal](/docs/terminal)**: shells en una ventana de herramientas, con el tema del editor.
- **[Visor de registros del servidor](/docs/log-viewer)**: resaltado por gravedad, seguimiento y filtrado para archivos `.log`.
- **[CSV & TSV](/docs/csv)**: columnas en colores y una cuadrícula editable para archivos de datos.
- **[Impresión y exportación a PDF](/docs/print-pdf)**: imprime o exporta un archivo, una
  selección, una vista previa o una tabla, con vista previa de impresión y ajustes de página.
- **[Archivos cifrados](/docs/encrypted-files)**: abre y guarda archivos cifrados con GnuPG
  como su texto, y firma y verifica.

Personalización:

- **[Temas y fuentes](/docs/themes-fonts)**: apariencia y zoom.
- **[Sincronización de ajustes](/docs/settings-sync)**: los mismos fragmentos, abreviaturas,
  plantillas, diccionario y atajos en todos tus equipos.
- **[Herramientas externas](/docs/external-tools)**: ejecuta tus propios comandos de CLI.

Integraciones:

- **[Asistencia de IA](/docs/ai)**: acciones de IA y un agente de programación integrado.
- **[ADE](/docs/ade)** (alfa): una ventana para ejecutar sesiones de agente en paralelo,
  cada una en su propio worktree.
- **[Servidor MCP](/docs/mcp)**: deja que un agente LLM observe y maneje el editor.
- **[Complementos](/docs/plugins)**: instala y escribe extensiones.

Ayuda:

- **[Preguntas frecuentes](/docs/faq)**, **[Solución de problemas](/docs/troubleshooting)**,
  **[Doctor](/docs/doctor)** (el informe de estado de las herramientas que usa Editora) y
  **[Línea de comandos](/docs/cli)**.

Acerca de:

- **[Conformidad con Pauta](/docs/pauta)**: la edición de Pauta, las directrices que sigue
  la familia de aplicaciones de Editora, hasta qué punto Editora las cumple y cada regla
  que no cumple tal como está escrita.

## Esta guía dentro de Editora

**Ayuda ▸ Documentación** (`help.documentation`) abre esta guía en tu
navegador desde la copia que viene dentro de Editora: las mismas páginas que el sitio web,
con sus imágenes, la búsqueda y la página de cada comando, para la versión que estás
usando y sin conexión a la red. La página de un comando desde la
Paleta de comandos (la tecla de ayuda que indica su pie, sobre el comando seleccionado), los
enlaces *Ayuda sobre* de Ajustes y Conformidad con Pauta también la abren. Los enlaces a páginas que
no contiene, como las noticias, van al sitio web. **Ayuda ▸ Documentación
en línea** (`help.onlineDocumentation`) abre en su lugar la copia del sitio web para tu
versión. Una compilación que no trae copia, como una compilada desde el código fuente
sin el sitio web al lado, abre el sitio web en ambos casos.

## Referencia

- **[Comandos](/commands)**: todos los comandos, agrupados por área.
- **[Atajos de teclado](/keybindings)**: el mapa de teclado Emacs predeterminado y los otros cuatro.

Editora se desarrolla de forma abierta. El código fuente, las incidencias y el registro de cambios están en
[GitHub](https://github.com/adriandeleon/Editora).

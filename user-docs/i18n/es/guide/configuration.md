---
title: Configuración
description: "La carpeta de configuración, settings.json, el estado de la sesión y cómo exportarlo o restablecerlo."
source: 865b15f87257
---

Editora guarda las preferencias y el estado de la sesión en una carpeta de
configuración. La mayoría de los ajustes tienen una interfaz en la ventana de
ajustes; todo lo que hay debajo es texto plano que puedes editar a mano.

## La ventana de ajustes

Ábrela con **Ver: Ajustes** (`view.settings`: `Ctrl+,` en los mapas de teclado CUA, Sublime
y VS Code, `Ctrl+Alt+S` en IntelliJ, `⌘,` en los cuatro en macOS). La
barra lateral agrupa las páginas, cada una con un icono delante de su nombre (las páginas que tienen un icono en otra parte de Editora, como Git o Terminal,
usan el mismo); una página cuya función sigue en beta (IA, Agente de IA, Acciones de IA, Remoto, Sincronización, Servidor
MCP, Complementos) lleva una píldora **Beta** en la barra lateral y junto a su título, y GitLab, que está en una fase
aún más temprana, una píldora **Alfa**. El título de
cada página tiene un enlace **?** que abre la documentación de esa página para la
versión de Editora que estás usando. La ventana cabe en su ancho mínimo de 900 px en
todos los idiomas.

![La ventana de ajustes en su página Apariencia: los botones de ámbito Usuario y Proyecto, un campo de búsqueda, una barra lateral de páginas con iconos, y los ajustes de idioma, fuente, tema y tema del editor de la página sobre una vista previa en vivo](/screenshots/docs/settings.png "La ventana de ajustes: las páginas en la barra lateral, cada una con su icono.")

- Los cambios se aplican a medida que los haces. No hay botón Aceptar ni Guardar, y el pie
  de la ventana lo dice. Cada ajuste es también un comando de la paleta; consulta
  [Ajustes desde la paleta](#settings-from-the-palette).
- La ventana se abre centrada sobre la ventana del editor la primera vez. Después
  se queda donde la pongas durante el resto de la sesión.
- Un campo de texto se aplica al pulsar Enter, al salir de él y al
  cerrar la ventana.
- Un campo numérico admite un número entero dentro de su rango. Un número fuera de rango, o
  cualquier otro texto, se queda en el campo, marcado en rojo, con una descripción emergente que indica el
  rango; el ajuste conserva su valor hasta que corrijas el texto o uses las flechas.
- Otras entradas que no se pueden usar, como una lista de reglas, un patrón TODO, un
  host o puerto de Remoto, una URL de registro de complementos o una rama de sincronización, también ponen su
  campo en rojo con el motivo y conservan lo que escribiste.
- Las filas que solo importan mientras un interruptor está activado aparecen en gris mientras está desactivado,
  con la nota «Activa «…» para cambiar estos ajustes.». Esto se cumple en todas las
  páginas. Un interruptor desactivado se dibuja de forma que se vea en todos los temas, y uno
  deshabilitado aparece en gris.
- Los editores de listas (Fragmentos, Plantillas, Abreviaturas, Herramientas externas y
  sitios de Remoto) también guardan cada cambio a medida que lo haces; solo Macros conserva Guardar
  y Revertir. Eliminar una entrada de una lista pregunta antes «¿Eliminar «…»?», con
  Cancelar como botón predeterminado.
- Cada lista de una página (Abreviaturas, Herramientas externas, Macros y sus pasos,
  Plantillas, Fragmentos, el diccionario personal, Carpetas de confianza, las listas de la
  barra de herramientas, los sitios de Remoto, los renderizadores de tipos y el resto) tiene un menú contextual con
  lo que sus botones hacen con una fila: Editar…, Renombrar…, Subir y Bajar, Quitar,
  Desactivar o Activar, y Copiar donde la fila tiene texto. La tecla Menu o Shift+F10
  lo abre en la fila seleccionada. Los comandos de **Lista** (*Lista: Abrir*,
  *Lista: Copiar*, *Lista: Renombrar…*, *Lista: Activar o desactivar*, *Lista: Eliminar*,
  *Lista: Subir*, *Lista: Bajar*) hacen lo mismo desde la paleta o con una tecla
  propia, y traen antes al frente la ventana de ajustes.
- Los botones y enlaces de la ventana que realizan una acción también son comandos, como
  **Ajustes: Restablecer todo a los valores predeterminados…**, **Ajustes: Restaurar una copia de los ajustes…**,
  **Ajustes: Abrir la ayuda de la página mostrada** y **Ajustes: Activar o desactivar Solo modificados**.
- La página Editor se agrupa en Visualización, Edición, Portapapeles, Indentación y
  Guardado, seguidos de Rendimiento, Registros, CSV, Vistas previas de archivos y Exportación e impresión.
  Actualizaciones, Carpetas de confianza y
  [Mostrar registro de la aplicación…](/docs/troubleshooting#seeing-errors-in-a-packaged-build)
  están en la página Avanzado.
- El **Idioma** de la página Apariencia fija el idioma de la interfaz:
  **Automático (sistema)**, que sigue el idioma del sistema y recurre al
  inglés, o inglés, español, francés, alemán, italiano, portugués, neerlandés,
  polaco, ruso, chino simplificado o hindi. Todos los
  menús, diálogos y mensajes están traducidos a cada uno de ellos. El hindi usa una fuente
  que viene con Editora; el chino se dibuja con la fuente china de tu sistema.
- Unos pocos ajustes se aplican solo al iniciar Editora: el **Idioma** de la
  página Apariencia, integrar la barra de menús en la barra de título, y activar o
  desactivar los complementos. En cuanto cambias uno, su fila dice que se aplica tras un reinicio, y
  el pie dice «Reinicia Editora para aplicar N cambios.» con un botón **Reiniciar ahora**.
  Reiniciar ahora, o **Aplicación:
  Reiniciar** (`app.restart`) en la paleta, sale de la forma habitual, preguntando por los
  archivos sin guardar, y vuelve a iniciar Editora; cancelar la salida cancela el
  reinicio.

### Ajustes desde la paleta

Todos los ajustes se pueden cambiar sin abrir la ventana. La mayoría de las páginas tienen un
comando que enumera los ajustes de la página por nombre con sus valores: elige uno para
alternarlo, escoge entre sus opciones o escribe su valor.

| Comando | Abarca |
| --- | --- |
| **Terminal: Cambiar un ajuste…** | El shell, el tema, el tamaño del texto, el cursor, las notificaciones de escritorio y el resto de la página Terminal |
| **Depuración: Cambiar un ajuste…** | La página Depuración |
| **LSP: Cambiar un ajuste de lenguaje…** | ShellCheck y shfmt, el formato de XML y HTML, ESLint y los formateadores, las acciones al guardar |
| **Compilación: Cambiar un ajuste…** | El comando de cada herramienta de compilación, el JDK predeterminado de Maven, Node.js, compilar antes de ejecutar |
| **Cifrado: Cambiar un ajuste…** | La página Cifrado |
| **Sincronización de ajustes: Cambiar un ajuste…** | La página Sincronización |
| **Web: Cambiar un ajuste…** | Los scripts del cliente HTTP y el navegador que abre |
| **Editor: Cambiar un ajuste de PDF…** | La orientación, los márgenes y el tamaño de la fuente de código de los PDF exportados e impresos |

Los ajustes independientes tienen un comando propio, entre ellos **Ver:
Activar/desactivar una vista previa de archivo…**, **Ver: Activar/desactivar ajuste de línea en prosa**, **Ver: Activar/desactivar
la bombilla de correcciones**, **Ver: Activar/desactivar el contador de problemas**, **GitHub: Fijar el
comando gh…**, **Remoto: Fijar el motor de contenedores…**, **Ortografía: Fijar el idioma
predeterminado…**, **IA: Fijar la clave de API…** (que se escribe en un campo de puntos), **Agente de IA: Fijar
el comando de un cliente…** y **Markdown Lint: Fijar la gravedad de una regla…**.

Cada uno guarda lo que guardaría su fila de ajustes, y una ventana de ajustes abierta muestra
el cambio al instante. La pregunta antes de pegar varias líneas en un terminal
no tiene comando: te protege, así que solo su fila la desactiva.

### Ajustes que cambiaste

Una fila cuyo valor difiere del predeterminado lleva una marca en su borde inicial,
y un lector de pantalla la lee como «Modificado». La barra lateral muestra junto a cada página
cuántos de sus ajustes difieren del predeterminado.

Una fila modificada tiene un enlace **Restablecer el valor predeterminado** bajo su texto, y el mismo
elemento en su menú contextual. Devuelve los ajustes de esa fila a sus
valores predeterminados y deja intactas las demás filas. Las claves de API y los límites del
Historial local nunca se marcan ni se restablecen fila a fila. Una fila restablecida por error se recupera
con [Editar: Deshacer la última eliminación](/docs/undo-history#undo-last-removal), ejecutado desde
la ventana del editor.

El interruptor **Modificados** junto al cuadro de búsqueda enumera solo los ajustes que
difieren de sus valores predeterminados; escribir `@modified` en la búsqueda hace lo mismo. Una
fila que devuelves a su valor predeterminado sale de la lista.

En una ventana de proyecto, el selector **Editar ajustes de Todos los proyectos | Este proyecto: nombre**
de la parte superior de la ventana elige de quién son los ajustes que editan las páginas; consulta
[Dentro de un proyecto](#inside-a-project).

![La ventana de ajustes con Modificados activado: la página Editor muestra solo sus cuatro ajustes cambiados, Mostrar minimapa y Desplazamiento fijo desactivados, Ajustar líneas largas en código activado y Tamaño de tabulación 2, cada uno con Restablecer el valor predeterminado, y las categorías sin cambios en gris en la barra lateral](/screenshots/docs/settings-changed.png "Los ajustes filtrados a los valores que cambiaste.")

### Búsqueda

El cuadro de búsqueda de la parte superior de la barra lateral encuentra un ajuste por su título, su
descripción, los nombres de su tarjeta y su página, las opciones de una lista y palabras
clave adicionales. Cada palabra que escribas debe aparecer, en cualquier orden. Las páginas sin coincidencia
aparecen en gris en la barra lateral, y las filas cuyo título o descripción coincide se
resaltan.

Se abre la página con la mejor coincidencia. Una coincidencia en el título de una fila cuenta más que
una en su descripción o sus palabras clave, y una palabra completa más que una parte de ella;
las palabras que nombran una página (*mapas de teclado*, *herramientas de compilación*) abren esa página. Algunos ajustes
se encuentran también por otros nombres: *zoom* encuentra Tamaño de fuente, *finales de línea* y *crlf*
la fila de EditorConfig (fin de línea), *codificación* su charset, *hotkey* y
*keybinding* los atajos, *esquema de colores* los temas, *soft wrap* las filas de
ajuste de línea, y *gutter* los números de línea. El nombre de un comando encuentra la página Atajos de teclado y
pone tus palabras en su filtro de atajos.

- `Ctrl+F` (`Cmd+F` en macOS) va al cuadro de búsqueda desde cualquier parte de la
  ventana. Escribir una letra o un dígito mientras la barra lateral tiene el foco inicia una
  búsqueda, y Abajo en el cuadro de búsqueda vuelve a la barra lateral.
- Escape borra la búsqueda; un segundo Escape cierra la ventana.
- `@modified` en el cuadro de búsqueda muestra solo los ajustes que cambiaste; consulta
  [Ajustes que cambiaste](#settings-you-changed).
- Un comando que abre los ajustes en una página, como **Fragmento: Gestionar…** o
  **Sincronización de ajustes: Configurar…**, borra antes la búsqueda. Volver a abrir la ventana
  conserva la última búsqueda, seleccionada para que lo que escribas la sustituya.

## Carpeta de configuración

La carpeta se elige con esta precedencia:

| Origen | Ubicación |
| --- | --- |
| `--config-dir <path>` (CLI) | esa ruta |
| opción `--dev` | `~/.editora-dev/` |
| `EDITORA_CONFIG_DIR` (variable de entorno) | esa ruta |
| predeterminada | `~/.editora/` |

`--dev` tiene prioridad sobre la variable, así que un arranque de desarrollo nunca usa tu carpeta
de todos los días; para ejecutar una instancia de desarrollo sobre otra carpeta, indícala con
`--config-dir`.

`~` es tu carpeta personal; en Windows es `%USERPROFILE%`, así que la carpeta
predeterminada es `%USERPROFILE%\.editora`.

Usa `--dev` para ejecutar una instancia de desarrollo que nunca toque tus ajustes
ni tu sesión de todos los días. La ruta en uso se muestra en **Acerca de Editora**. Consulta la
[referencia de la línea de comandos](/docs/cli) para ver todas las opciones.

### Dos editores en una carpeta de configuración

Un segundo arranque normalmente va al editor que ya se está ejecutando con la misma
carpeta de configuración, de modo que una carpeta tiene un solo proceso. Iniciar otro con
[`--new-instance`](/docs/cli#one-editor-not-two) da dos procesos que comparten
la carpeta. Es seguro: cada uno escribe solo lo que cambió, así que se conservan los ajustes,
sesiones, proyectos, notas, marcadores, puntos de interrupción, macros, el diccionario y el
Historial local de ambos.

El segundo proceso muestra un aviso único en su barra de estado. Un cambio hecho en
un proceso aparece en el otro solo después de que este se reinicie, y cuando ambos
cambian el mismo ajuste o la misma entrada, gana el que se guardó en último lugar.
La [Sincronización de ajustes](/docs/settings-sync) solo se ejecuta en el primer proceso.

## Archivos

| Archivo | Contiene |
| --- | --- |
| `settings.json` | Preferencias: fuente, tema, mapa de teclado, tamaño de tabulación, opciones de vista, guardado automático, atajos redefinidos. Nunca las claves de API de IA |
| `workspace-state.json` | La sesión de la ventana sin proyecto: archivos abiertos, pliegues, disposición de las ventanas de herramientas, geometría de la ventana y el [intérprete de Python](/docs/python#the-python-interpreter) elegido para los archivos sueltos |
| `windows/<id>.json` | La sesión de cada ventana adicional sin proyecto |
| `recent-files.json` | La lista de archivos recientes |
| `search-history.json` | Tus búsquedas recientes de [Buscar en archivos](/docs/navigation#find-in-files) |
| `agent-sessions.json` | Tus chats recientes del [Agente de IA](/docs/ai#ai-agent), para que puedas reanudarlos. El título de cada uno se toma de su primer mensaje |
| `projects.json` + `projects/<id>.json` | El índice de proyectos y la sesión de cada proyecto, incluido el [intérprete de Python](/docs/python#the-python-interpreter) elegido para él |
| `bookmarks.json` | Marcadores (por proyecto) |
| `notes.json` | Notas personales (por proyecto) |
| `reviews.json` | Hilos de [revisión de código](/docs/code-review) (por repositorio) |
| `breakpoints.json` | Puntos de interrupción del depurador (por proyecto) |
| `debug-adapters.json` | Tus propios [adaptadores de depuración](/docs/debugging-adapters#debug-adapters-of-your-own), que abre **Depurar: Editar los adaptadores de depuración** |
| `languages.json`, `grammars/*.json` | Tus propios [lenguajes](/docs/languages#languages-of-your-own) y sus gramáticas TextMate, que abre **Lenguajes: Editar tus lenguajes** |
| `language-servers.json` | Tus propios [servidores de lenguaje](/docs/lsp#language-servers-of-your-own), que abre **LSP: Editar servidores de lenguaje** |
| `connections.json` | Las conexiones SFTP guardadas (sin secretos), con si cada host puede [ejecutar comandos](/docs/remote) y sus comandos de herramientas, y qué contenedores y distribuciones WSL pueden ejecutar las herramientas de un proyecto |
| `plugins.json` + `plugins/<id>/` | Los complementos activados y sus carpetas |
| `dictionary.txt` | Las palabras que añadiste a la revisión ortográfica |
| `macros.json` | Las macros de teclado guardadas (versión de formato 2; un archivo anterior se convierte al leerlo y se conservan sus atajos) |
| `abbreviations.json` | Tus abreviaturas |
| `trusted-folders.json` | Las carpetas en las que confías: sus compilaciones, ajustes de proyecto, herramientas de JavaScript y scripts HTTP pueden ejecutarse, y los servidores de lenguaje pueden cargar sus compilaciones ([lo que permite la confianza](/docs/trusted-folders)) |
| `snippets/<lang>.json`, `templates/*.json` | Tus fragmentos y plantillas de archivo |
| `themes/*.css`, `editor-themes/*.css` | Tus [propios temas](/docs/themes-fonts) |
| `history/` | [Historial local](/docs/local-history) |
| `http-history/` | Las últimas respuestas del [cliente HTTP](/docs/http-client) y el entorno elegido para cada archivo `.http` |
| `keys/secrets.enc` + `keys/secrets.key` | Las claves de API de IA, cifradas con AES-256-GCM, solo donde no responde ningún llavero del sistema (consulta [dónde se guardan las claves de API](/docs/ai#where-api-keys-are-kept)). La exportación de ajustes deja fuera la carpeta |
| `cache/` | Datos que Editora descarga o genera y puede volver a generar: esquemas XML, el catálogo de arquetipos de Maven, scripts de Kotlin compilados, el ejecutor de scripts del cliente HTTP. La exportación de ajustes la deja fuera |

Las preferencias, las sesiones y los archivos de listas son **JSON**. Si no existe `settings.json`,
Editora convierte automáticamente un `settings.toml` existente. Una vez escrito de forma segura
el JSON que lo sustituye, el archivo antiguo se renombra a
`settings.toml.migrated` y se conserva, porque el archivo JSON no conserva sus
comentarios.

### Copias de seguridad

Estas carpetas y archivos contienen copias que Editora hace antes de sustituir algo.
Solo se crean cuando hacen falta.

| Ruta | Contiene |
| --- | --- |
| `recovery/` | El texto de las pestañas con cambios sin guardar, para la [recuperación tras un fallo](/docs/undo-history#crash-recovery). Se borra a medida que guardas o cierras |
| `save-backups/` | El contenido anterior de un archivo que se está sobrescribiendo en su sitio, hasta que termina ese guardado. Uno que deja un guardado interrumpido se ofrece en el siguiente arranque |
| `line-ending-originals/` | Los bytes originales de los últimos 30 archivos cuyos [finales de línea mezclados](/docs/editorconfig#files-with-mixed-line-endings) reescribió un guardado |
| `sync/` | La copia de trabajo de la [Sincronización de ajustes](/docs/settings-sync) (`sync/repo/`) y copias de los archivos que sustituyó una sincronización (`sync/backups/`) |
| `settings.json.before-reset-<date>.bak` | Las preferencias tal como estaban antes de **Restablecer valores predeterminados** o **Restaurar desde copia…** |
| `backups/config.before-import-<date>.zip` | Toda la configuración tal como estaba antes de **Importar configuración…**, incluido el historial HTTP (nunca las claves de API de IA), legible solo por ti |
| `<name>.v<n>.bak` | Un archivo escrito por un Editora más nuevo, apartado por uno más antiguo (consulta [Versiones del esquema](#schema-versioning)) |
| `<name>.corrupt.bak` | Un archivo de configuración que estaba vacío, dañado o no era UTF-8 válido al leerlo |

Un archivo de configuración que no se puede leer nunca se sustituye en silencio por los valores predeterminados: el
original se copia a `<name>.corrupt.bak` y el problema se informa en la
barra de estado al arrancar.

### Dentro de un proyecto

Estos archivos viven en el propio proyecto y no en tu carpeta de configuración, de modo que
pueden confirmarse en el repositorio y compartirse:

| Archivo | Contiene |
| --- | --- |
| `.editora/settings.json` | Los valores propios de este proyecto para cómo se editan sus archivos, sus comandos de compilación, los programas del depurador y los servidores de lenguaje (la lista sigue) |
| `.editora/run-configurations.json` | [Configuraciones de ejecución](/docs/run-debug) exportadas para el equipo |
| `.editora/debug-adapters.json` | Los [adaptadores de depuración](/docs/debugging-adapters#debug-adapters-of-your-own) propios del proyecto, que se usan una vez que confías en la carpeta |

El `.editora/settings.json` de un proyecto solo puede fijar estos:

| Ajuste | En el archivo |
| --- | --- |
| Estilo de indentación (detectar, espacios o tabulaciones) y tamaño de tabulación (1 a 16) | `editor` → `indentStyle`, `tabSize` |
| Reglas, y reglas por lenguaje (columnas 1 a 1000) | `editor` → `rulers`, `languageRulers` |
| Ajustar líneas largas en código, y en Markdown y texto plano | `editor` → `wordWrap`, `wordWrapProse` |
| Recortar los espacios finales al guardar, y terminar los archivos con un salto de línea al guardar | `editor` → `trimTrailingWhitespace`, `insertFinalNewline` |
| Idioma de la revisión ortográfica (`en_US`, `en_GB`, `es`, `es_MX` o `fr`) | `editor` → `spellLanguage` |
| El comando que ejecuta cada herramienta de compilación (Maven, npm, Cargo, Go, Gradle, sbt, Mill, Scala CLI, Clojure, Leiningen, Babashka) | `buildCommands`, por herramienta |
| El programa de los depuradores de Java, Python, JavaScript, Go, Rust, C#, Ruby y PHP, y GDB | `debugTools`, por depurador |
| Qué servidor de lenguaje ejecutar para un lenguaje, y si ejecutarlo | `lspCommands`, `lspEnabled`, por servidor |
| Las [opciones del servidor de Bash](/docs/shell#bash-server-options) | `bashIde` |
| Las [opciones del servidor HTML](/docs/html-language-server#settings--lsp--html) (con los nombres `html.*` de VS Code) | `html`, o las claves con puntos `html.…` de VS Code en el nivel superior |

```json
{
  "version": 2,
  "editor": { "tabSize": 2, "rulers": [100], "trimTrailingWhitespace": true },
  "buildCommands": { "maven": "./mvnw" },
  "lspEnabled": { "rust": false }
}
```

La apariencia, el mapa de teclado y las fuentes siguen siendo personales, porque clonar un repositorio
no debería reorganizar el editor de otra persona. Recortar los espacios finales y
el salto de línea final existen solo por proyecto: para ti solo, se dejan a
`.editorconfig`. Un valor fuera de rango se ignora en lugar de ajustarse.

- **Confianza.** Los valores del proyecto se aplican solo cuando confías en la carpeta
  (*Proyecto: Confiar en los ajustes de este proyecto*, `lsp.trustProjectSettings`, o
  **Confiar en la carpeta…** en los ajustes). Sin confianza, un proyecto aún puede desactivar un
  servidor de lenguaje, ya que eso solo ejecuta menos, fijar las opciones del servidor de Bash
  distintas de las rutas de sus programas y del servidor de explainshell, y fijar las
  opciones del servidor HTML, ninguna de las cuales ejecuta un programa.
- **`.editorconfig` gana** allí donde dice algo: los valores del proyecto ocupan
  el lugar de los tuyos, y las reglas de `.editorconfig` de un archivo siguen teniendo prioridad.
- **En los ajustes.** En una ventana de proyecto, la parte superior de los ajustes dice **Editar
  ajustes de Todos los proyectos | Este proyecto: nombre**. *Este proyecto* nombra el
  proyecto (el nombre que muestra el título de la ventana, con la carpeta en su descripción emergente);
  la descripción emergente de *Todos los proyectos* dice que se usa en todas las ventanas salvo que un proyecto
  fije los suyos. Mientras está elegido **Este proyecto**, la barra se tiñe, la ventana
  se titula *Ajustes — Proyecto: nombre*, y la nota bajo la barra nombra el
  proyecto y el `.editora/settings.json` al que van los cambios. En **Todos los
  proyectos**, cada fila edita tus propios ajustes, y una fila
  que fija el proyecto dice «Sustituido por este proyecto». En **Este proyecto**, solo se pueden cambiar las
  filas de la lista anterior; cada una muestra el valor del proyecto, o el tuyo
  como punto de partida, y un cambio se escribe en el archivo del proyecto, conservando
  el resto. Una fila que fija el proyecto dice «Fijado para este proyecto» y tiene
  **Usar mi ajuste**, que quita el valor del proyecto. Mientras no confías en la carpeta,
  la barra lo dice y tiene **Confiar en la carpeta…**, y las filas dicen que el
  valor no se aplica hasta que confíes en la carpeta.
- Un archivo escrito por un Editora más nuevo no se cambia desde los ajustes; edítalo como
  archivo. El archivo de un proyecto remoto no se lee.

**Proyecto: editar los ajustes del proyecto…** (`project.editSettings`) crea el archivo
con un ejemplo. Un archivo TOML de proyecto existente sigue siendo legible y se
convierte al abrir **Editar los ajustes del proyecto**. Consulta
[proyectos](/docs/workspace#settings-a-project-can-commit).

## Preferencias (settings.json)

Edítalas en la ventana de ajustes, o directamente:

```json
{
  "fontFamily": "JetBrains Mono",
  "fontSize": 14,
  "theme": "Editora Dark",
  "tabSize": 4,
  "autoSave": "afterDelay"
}
```

`autoSave` acepta `off`, `afterDelay` u `onFocusChange`. El zoom del texto se guarda
aparte como `fontZoom` (se ajusta con `C-=` / `C--` / `C-0` o Ctrl+rueda del ratón).
Mientras no está al 100 %, la página Apariencia lo dice, con un enlace
**Restablecer zoom**.

### Editar settings.json a mano

El enlace **Ruta** de la página Avanzado abre `settings.json` en una pestaña del editor.
Guardarlo ahí lo aplica al instante en todas las ventanas, incluidas las de ajustes,
y la barra de estado dice «Se aplicó el settings.json guardado.». Un archivo que no es
JSON válido no aplica nada; corrígelo y vuelve a guardar. Los cambios hechos con otro
programa se aplican la próxima vez que se inicia Editora.

Bajo la ruta, la página Avanzado enumera los valores que no se usan tal como están
escritos:

- una clave que no es un ajuste: se ignora y se elimina en el siguiente guardado;
- un valor de tipo incorrecto: se usa el predeterminado;
- un valor que se ajustó para que encaje, como un tamaño de fuente de -5, que se usa como 6.

### Contenedores

`containerEngine` es el comando que Editora ejecuta para un proyecto cuyas
[herramientas se ejecutan en un contenedor](/docs/remote#tools-in-a-container): vacío (el
valor predeterminado) significa `docker`; `podman` también funciona, igual que una línea de comandos como
`flatpak-spawn --host docker`. Es el campo **Motor de contenedores**
en Ajustes → Remoto. `containerBindings` recuerda el contenedor que
elegiste para cada carpeta de proyecto con *Contenedores: Ejecutar las herramientas de este proyecto en un
contenedor…*, de la ruta de la carpeta al nombre del contenedor; *Contenedores: Ejecutar las herramientas
de este proyecto aquí* quita la entrada de la carpeta. Si un contenedor o una distribución WSL
puede ejecutar las herramientas de un proyecto se guarda en `connections.json`, con las
respuestas de los hosts.

### Herramientas de JavaScript y TypeScript

`nodePath` es el Node.js que usan Ejecutar, las configuraciones de ejecución, Depurar, los scripts de paquete,
los servidores de lenguaje y los scripts HTTP. Es el campo **Node.js** en su
propia tarjeta en **Ajustes → Herramientas de compilación**, junto a npm. Vacío (el valor predeterminado) significa
automático: la versión del `.nvmrc` o `.node-version` del proyecto cuando nvm la tiene,
y si no, `node` del PATH.

ESLint y el formato son las filas de **ESLint y formato** de la tarjeta TypeScript
en **Ajustes → LSP**. ESLint, Prettier y Biome solo se ejecutan en una
carpeta de confianza:

| Clave | Fila de ajustes | Valor predeterminado |
| --- | --- | --- |
| `eslintEnabled` | Revisar con ESLint | `true` |
| `jsFormatter` | Formateador: `auto` (Automático), `prettier`, `biome` o `server` (Servidor de TypeScript) | `auto` |
| `jsOrganizeImportsOnSave` | Organizar importaciones al guardar | `false` |
| `eslintFixOnSave` | Aplicar correcciones de ESLint al guardar | `false` |
| `jsFormatOnSave` | Formatear al guardar | `false` |

**Automático** formatea con el Prettier o el Biome propio del proyecto cuando tiene uno,
y si no, con el servidor de TypeScript. Las tres acciones al guardar se ejecutan en ese orden
después de un guardado que haces tú, nunca después del guardado automático. Cuando cambian el
archivo, se vuelve a guardar, y sus cambios se deshacen en un solo paso. Consulta
[Servidores de lenguaje](/docs/lsp).

### Python

Los ajustes de Python están en la tarjeta **Python** en **Ajustes → LSP**. La
tarjeta sigue siendo editable con los servidores de lenguaje y la depuración desactivados, ya que Ejecutar
y las pruebas también usan el intérprete:

| Clave | Fila de ajustes | Valor predeterminado |
| --- | --- | --- |
| `pythonDebugCommand` | Intérprete de Python (por defecto para Ejecutar, Depurar e inteligencia de código) | vacío (el primer Python del `PATH`) |
| `pythonFormatOnSave` | Formatear al guardar (Ruff/Black) | `false` |

El intérprete es el de respaldo: se usa cuando un proyecto no tiene entorno
virtual (`.venv` o `venv`) y no se eligió ninguno para él. Funciona una ruta o un nombre
sin ruta como `python3.12`; un nombre sin ruta se busca en el `PATH`, tanto para
Ejecutar y Depurar como para Pyright. El botón **Elegir…** de la tarjeta ejecuta
**Python: Seleccionar intérprete** (`python.selectInterpreter`), que elige el
intérprete para el proyecto de la ventana; esa elección se guarda con la
sesión del proyecto, no en `settings.json`. Consulta
[El intérprete de Python](/docs/python#the-python-interpreter).

**Formatear al guardar (Ruff/Black)** formatea un archivo Python con Ruff o Black (primero el del
propio proyecto) después de un guardado que haces tú, y lo vuelve a guardar cuando
eso lo cambió. El guardado automático no formatea.

### Depuración de Java

Los ajustes del depurador de Java están en la tarjeta **Java** en **Ajustes →
Depuración**:

| Clave | Fila de ajustes | Valor predeterminado |
| --- | --- | --- |
| `debugHotCodeReplace` | Aplicar cambios de código a un programa Java en ejecución: `auto` (Al guardar), `manual` (Solo con «Depurar: Aplicar cambios de código») u `off` (Nunca) | `auto` |
| `debugStepFilters` | Entrar omite las clases del JDK y los métodos sintéticos | `true` |
| `debugShowStatics` | Mostrar los campos estáticos en Variables | `true` |
| `debugShowToString` | Mostrar valores de toString() | `true` |
| `debugSuspendAllThreads` | Suspender todos los hilos cuando uno se detiene | `false` |
| `debugExceptionTypes` | Puntos de interrupción de excepción: solo estas clases (separadas por comas) | vacío (todas las excepciones) |

**Mostrar valores de toString()** muestra lo que devuelve el `toString()` de cada objeto,
lo que ejecuta código de tu programa en cada parada; desactivado, los objetos se leen `Type@id`. Surte
efecto en la siguiente sesión de depuración. Consulta
[Inspeccionar valores](/docs/debugging-values#inspecting-values).

**Suspender todos los hilos cuando uno se detiene** hace que un punto de interrupción, una excepción o un
paso detenga todos los hilos del programa, y que Continuar los reanude todos; desactivado, solo
se detiene el hilo que lo alcanzó. Surte efecto en la siguiente sesión de depuración. Consulta
[Hilos en un programa Java](/docs/java#threads-in-a-java-program).

### Depuración de Python

La tarjeta **Python** en **Ajustes → Depuración** tiene:

| Clave | Fila de ajustes | Valor predeterminado |
| --- | --- | --- |
| `debugPythonSubprocesses` | Depurar subprocesos de Python | `true` |
| `debugPythonTemplates` | Puntos de interrupción en plantillas: `auto` (Automático), `on` (Django y Jinja) u `off` (Desactivado) | `auto` |

Activado, un proceso que inicia un programa Python depurado (`multiprocessing`, un
subproceso de Python) también se depura, en una sesión propia; desactivado, se ejecuta
sin el depurador. **Puntos de interrupción en plantillas** hace que un punto de interrupción en una plantilla de Django
o Jinja se detenga en su línea; Automático lo activa para un proyecto que
usa Django o Jinja. Consulta
[Depurar Python](/docs/python#debugging).

### Depuración de Go

Las filas de **Goroutines de Go** en **Ajustes → Depuración** eligen qué
goroutines enumera la vista de hilos:

| Clave | Fila de ajustes | Valor predeterminado |
| --- | --- | --- |
| `debugGoHideRuntimeGoroutines` | Ocultar las goroutines del runtime | `true` |
| `debugGoPprofLabels` | Etiquetas pprof en los nombres (`*` para todas las etiquetas, o claves como `job, region`) | `*` |
| `debugGoGoroutineFilter` | Filtro de goroutines, con la sintaxis de Delve (`-with label job=*`) | vacío (todas las goroutines) |

Consulta [Goroutines](/docs/go#goroutines).

### Evaluar expresiones

**Evaluar expresiones** en **Ajustes → Depuración** tiene:

| Clave | Fila de ajustes | Valor predeterminado |
| --- | --- | --- |
| `debugEvaluationTimeLimit` | Tiempo límite, en segundos (`0` es el de cada depurador) | `10` |

GDB y el depurador de Python detienen la llamada de una expresión pasado este tiempo, y el
programa sigue en pausa donde estaba. Consulta
[Tiempo límite](/docs/debugging-values#time-limit).

### Reglas y guías de sangría

Estas son las filas en **Ajustes → Editor → Visualización**:

| Clave | Fila de ajustes | Valor predeterminado |
| --- | --- | --- |
| `showColumnRuler` | Mostrar reglas | `true` |
| `rulers` | Reglas, como `80, 120` (vacío para ninguna) | `[80]` |
| `languageRulers` | Reglas por lenguaje, como `java: 100; python: 79, 88` | ninguna |
| `showIndentGuides` | Mostrar guías de sangría | `true` |

`languageRulers` asigna a un lenguaje sus propias columnas, que se usan en lugar de `rulers`
para los archivos de ese lenguaje; una lista vacía significa que ese lenguaje no tiene reglas.
Las columnas van de 1 a 1000. Un `max_line_length` de `.editorconfig` sustituye la
primera regla (consulta [EditorConfig](/docs/editorconfig#rulers-and-max_line_length)).
En el modo de archivos grandes las guías de sangría están desactivadas, diga lo que diga el ajuste.

Los comandos de la paleta que los fijan, y cómo se dibujan las reglas y las guías de sangría,
se describen en
[Espacios en blanco y la regla de columna](/docs/editing#whitespace-and-the-column-ruler).

```json
{
  "rulers": [80, 120],
  "languageRulers": { "java": [100], "python": [79, 88], "markdown": [] },
  "showIndentGuides": true
}
```

### Ajuste de línea

Dos filas en **Ajustes → Editor → Visualización**, una para el código y otra para la prosa
(consulta [Ajuste de línea](/docs/editing#word-wrap)):

| Clave | Fila de ajustes | Valor predeterminado |
| --- | --- | --- |
| `wordWrap` | Ajustar líneas largas en código | `false` |
| `wordWrapProse` | Ajustar líneas largas en Markdown y texto plano | `true` |

*Ver: Alternar ajuste de línea* (`view.toggleWordWrap`) alterna cualquiera de los dos que
rija el archivo que tienes delante.

## Versiones del esquema

Cada archivo de configuración estructurado lleva un `schemaVersion`. Editora migra automáticamente
los archivos más antiguos al leerlos. Un archivo escrito por un Editora **más nuevo** que el que estás ejecutando
se guarda como copia en `<name>.v<n>.bak` y se cargan los valores predeterminados, así que una versión más antigua
nunca machaca una configuración más nueva. Cuando vuelves a la versión más nueva, esta restaura esa
copia, siempre que el archivo que quedó en su lugar siga conteniendo solo valores predeterminados.

## Exportar y restablecer

- **Exportar configuración…** (Ajustes → Avanzado, o `config.export`) comprime la
  carpeta de configuración activa en un archivo ZIP con fecha y hora en tu carpeta personal.
  Se incluyen las copias `.bak` y los complementos instalados. El Historial local se deja fuera,
  porque contiene el texto de tus archivos y no configuración. Un diálogo
  pregunta antes de exportar cuando hay algo delicado que dejar fuera:
  - Las claves de API de IA nunca se exportan: ni el llavero del sistema ni la carpeta
    cifrada `keys/` que las guarda donde no hay llavero (consulta
    [Dónde se guardan las claves de API](/docs/ai#where-api-keys-are-kept)).
  - El historial de respuestas del cliente HTTP se deja fuera salvo que marques **Incluir
    el historial de respuestas HTTP**: las respuestas guardadas contienen cuerpos de respuesta y URL
    de petición completas, que pueden contener tokens o claves.

  Una contraseña o un token en la URL del repositorio de la [Sincronización de ajustes](/docs/settings-sync)
  siempre se quita de la exportación. Los archivos de tiempo de ejecución nunca se incluyen:
  los servidores de lenguaje y adaptadores de depuración descargados, ShellCheck y
  shfmt instalados, la CLI de Typst, los espacios de trabajo de `jdtls`, la carpeta `sync/`, los archivos de bloqueo,
  el archivo del endpoint MCP con su token activo y el registro de la sesión.
- **Restablecer valores predeterminados** (el pie de la ventana, o Ajustes → Avanzado) pregunta
  primero, y **Cancelar** es el botón predeterminado. El diálogo enumera lo que se restablece
  y lo que se conserva, y nombra la copia que está a punto de escribir.
  - Se restablece: apariencia, ajustes del editor y de idioma, la elección del mapa de teclado (vuelve a
    Emacs), los comandos de herramientas y servidores, las opciones de IA y de servidores de lenguaje, las herramientas
    externas, los patrones TODO, la disposición de la barra de herramientas y los complementos (desactivados).
  - Se conserva: las claves de API de IA, la conexión de sincronización, los sitios de Remoto guardados, el zoom del texto, tus
    atajos personalizados (guardados con el mapa de teclado en el que los creaste; los atajos de
    macros, herramientas externas y configuraciones de ejecución pasan al mapa de teclado
    predeterminado), los fragmentos, las plantillas, las abreviaturas, las macros y el diccionario
    personal. Un límite del Historial local mayor que el predeterminado también se conserva,
    para que un restablecimiento nunca borre revisiones.

  Antes de restablecer nada, las preferencias actuales se guardan junto a
  `settings.json` como `settings.json.before-reset-<date>.bak`, y la barra de estado
  nombra ese archivo. Si no se puede escribir la copia, no se restablece nada.
- **Importar configuración…** (Ajustes → Avanzado, o *Configuración: Importar
  desde ZIP*, `config.import`) lee un ZIP creado con Exportar configuración. Su
  diálogo enumera las partes: preferencias, el mapa de teclado y los atajos, las herramientas
  externas, los fragmentos, las plantillas de archivo, las abreviaturas, el diccionario personal,
  las macros, tus propios temas, los sitios de Remoto, los marcadores, las notas y los puntos de interrupción, y los
  complementos. Cada parte dice si el ZIP la tiene y qué sustituiría,
  añadiría y quitaría aquí. Desmarca una parte para conservar la tuya. Los marcadores, las notas y
  los puntos de interrupción (nombran archivos por las rutas del otro equipo) y los complementos
  (ejecutan código) empiezan desmarcados.
  - Una parte que importas sustituye la tuya por completo. Una clave de API de IA vacía en el ZIP
    conserva la clave que tienes, y un complemento cuya copia en el ZIP no tiene `data/`
    conserva aquí sus datos.
  - Los ajustes de seguridad nunca se importan: la compatibilidad con complementos, la URL del registro de
    complementos y su comprobación de firma, la compatibilidad con MCP, sus aprobaciones de ediciones y comandos
    y los comandos que permitiste, y la conexión con el IDE de Claude Code se quedan como
    están aquí, diga lo que diga el ZIP. El diálogo lo dice bajo
    las preferencias.
  - Los complementos importados que estaban activados en el ZIP también lo están aquí, pero ninguno
    se ejecuta hasta que vuelvas a aceptar lo que hace: Ajustes → Complementos muestra
    cada uno como *Ha cambiado desde que lo activaste*, y al marcarlo se muestra lo que puede
    hacer. Las actualizaciones o eliminaciones que esperaban un reinicio en el otro
    equipo nunca se importan.
  - Las disposiciones de ventanas, los archivos recientes, los proyectos, las carpetas de confianza y el Historial local
    pertenecen al otro equipo y nunca se importan; el diálogo dice cuántos
    archivos deja fuera.
  - Antes de sustituir nada, tu configuración actual se copia a
    `backups/` en la carpeta de configuración.
  - Las preferencias, los atajos, las herramientas externas, los fragmentos, las plantillas,
    las abreviaturas y el diccionario se aplican al instante en todas las ventanas abiertas.
    Las macros, los temas, los sitios de Remoto, los marcadores y los complementos se aplican tras un reinicio,
    que el último diálogo ofrece con **Reiniciar ahora**.
  - Un archivo que no es un ZIP, un ZIP sin `settings.json` en su nivel superior, una
    entrada fuera de la carpeta de configuración, un ZIP mayor de lo que sería una exportación, o
    una exportación de un Editora más nuevo se rechazan, y no se importa nada.
- **Restaurar desde copia…** (Ajustes → Avanzado, junto a **Restablecer valores predeterminados**)
  enumera esas copias, de la más reciente a la más antigua, en un selector (escribe para filtrar, Enter para
  elegir, Esc para cancelar), y restaura la que elijas. Los
  ajustes vigentes se guardan antes como una copia nueva, así que una restauración se puede deshacer
  de la misma forma.

## Más

- Mapas de teclado y reasignación: [Mapas de teclado y atajos](/docs/keymaps).
- Temas, fuentes y zoom: [Temas y fuentes](/docs/themes-fonts).
- Fragmentos y plantillas: [Fragmentos y plantillas](/docs/snippets-templates).
- Los mismos fragmentos, abreviaturas, plantillas, diccionario y atajos en
  todos tus equipos: [Sincronización de ajustes](/docs/settings-sync).

Los detalles internos completos están en el
[README](https://github.com/adriandeleon/Editora/blob/master/README.md).

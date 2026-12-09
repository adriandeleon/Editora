---
title: Ejecutar peticiones y respuestas
description: "Ejecutar una petición o un archivo, resultados en las líneas de petición, la vista de la respuesta, peticiones fallidas, resultados de Ejecutar todas e historial de peticiones."
source: 15b148cf72ec
---

Forma parte del [Cliente HTTP](/docs/http-client).

| Acción | Comando | Tecla de Emacs | Otros mapas de teclado |
| --- | --- | --- | --- |
| Ejecutar la petición en el cursor | `http.runRequest` | `C-c C-c` (o el ▶ del margen) | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+Alt+R |
| Ejecutar todas las peticiones del archivo | `http.runFile` | `C-c C-r` | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+Alt+Shift+Enter |
| Cancelar la petición en curso | `http.cancelRequest` | `C-c C-k` | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+Alt+K |
| Seleccionar entorno | `http.selectEnvironment` | (paleta, píldora Entorno o barra de estado) | — |
| Mostrar u ocultar los resultados tras las líneas de petición | `http.toggleInlineResults` | (paleta) | — |
| Copiar la petición como comando curl | `http.copyAsCurl` | (icono Copiar como cURL) | — |
| Convertir un comando curl del portapapeles en una petición | `http.importCurl` | (paleta) | — |
| Abrir el cuerpo de la respuesta en su propia pestaña | `http.openResponseInTab` | (icono Abrir en pestaña) | — |

La columna **Tecla de Emacs** es el mapa de teclado de Emacs predeterminado; **Otros mapas de teclado** da
los atajos que asignan los mapas de teclado de CUA, Sublime Text, VS Code e IntelliJ IDEA (— donde
no asigna ninguno). En macOS suelen usar ⌘ en lugar de Ctrl; la
[referencia de atajos](/keybindings) enumera todos los mapas de teclado.

![Un archivo .http con una petición GET y su manejador de respuesta, y el panel de la respuesta al lado: un botón Ejecutar, una píldora de estado 200 OK, el selector de respuestas, las pestañas Cuerpo, Cabeceras, Petición y Notas, y el cuerpo JSON formateado](/screenshots/docs/http-response.png "Ejecutar una petición: la respuesta se abre junto al archivo.")

En los otros mapas de teclado, Ejecutar petición es `Ctrl+Alt+R`, Ejecutar todas es
`Ctrl+Alt+Shift+Enter` y Cancelar es `Ctrl+Alt+K` (`Option+Cmd+R`,
`Option+Cmd+Shift+Enter` y `Option+Cmd+K` en macOS en los mapas de teclado de CUA, Sublime y VS
Code). El cursor puede estar en cualquier parte de la sección de una petición, incluida su línea
`###`. **Ejecutar archivo** y el menú contextual del editor en un archivo `.http`
también ejecutan sus peticiones. Mientras se ejecuta una petición, su ▶ se convierte en ■; haz clic en él
para cancelarla.

No hace falta guardar un archivo `.http` para enviar peticiones. Uno sin título usa
los archivos de entorno del proyecto, y sus respuestas se conservan cuando lo guardas. Una
petición que necesita la carpeta del archivo (un archivo de cuerpo, un destino `>>`, `$dotenv`)
no se envía hasta que se guarda el archivo. Las peticiones de un archivo remoto (SFTP) todavía no se pueden ejecutar
desde este equipo; Editora lo dice en lugar de enviarlas.

La respuesta aparece como la **vista previa** propia del archivo `.http`, en la misma
vista Editor / Dividido / Vista previa que usan todos los demás tipos de archivo enriquecidos, así que la respuesta
queda junto a la petición que la produjo. Ejecutar una petición desde el ▶ del margen
abre la vista dividida automáticamente, y el modo de vista se recuerda por archivo. Cambia de
vista con `view.togglePreview` y `view.toggleSplitPreview`, o con el selector flotante
de 3 modos arriba a la derecha. Escape en la vista de la respuesta vuelve al
editor, y el cuerpo, las cabeceras y el texto de Petición responden a las teclas de movimiento
y de copia de tu mapa de teclado (`M-w`, `C-n`, `M->` en Emacs).

## Resultados en las líneas de petición

Después de ejecutar una petición, su línea de método y URL muestra cómo fue, tras el
texto: `200 OK · 83 ms · ✗ 1 of 3 tests`, `404 Not Found · 1 ms`,
`Connection refused` o `Not sent`. El estado va en el color del resultado,
las pruebas fallidas y los errores de script en rojo, y las pruebas correctas se muestran discretamente
(`✓ 3 tests`). El ▶ del margen también toma el color del resultado: ámbar para un
4xx, rojo para un 5xx, un fallo o pruebas fallidas, y el color de acento para un 3xx;
un éxito conserva el ▶ verde.

- Haz clic en un resultado para mostrar esa respuesta (una vista Editor pasa a Dividido);
  pasa el puntero por encima para ver cuándo se ejecutó.
- El texto se dibuja tras la línea, nunca se añade a ella: no se copia,
  no se busca, no se guarda ni se deshace.
- Los resultados vienen del [historial](#history) del archivo, así que vuelven cuando
  reabres el archivo. Un resultado se mantiene mientras la línea de método y URL dice lo mismo que
  cuando se ejecutó la petición; edita esa línea y el resultado desaparece. Editar las
  cabeceras o el cuerpo lo conserva.
- Una petición cancelada deja el resultado anterior, ya que no se guarda en el
  historial.

**Mostrar los resultados tras cada línea de petición**, en la sección Cliente HTTP de
**Ajustes → Web**, los desactiva (activado de forma predeterminada), igual que
**HTTP: Alternar los resultados tras las líneas de petición**.

## La vista de la respuesta

La vista de la respuesta tiene una fila de cabecera, una fila de pestañas y el contenido de la pestaña.

**La fila de cabecera** contiene **Ejecutar**, con la tecla de Ejecutar al lado, y luego el estado
como una píldora de color (`200 OK`), el tiempo y el tamaño (`32 ms · 44 B`), el
entorno en el que se envió la petición, y el selector **Historial**. Pasa el puntero sobre el
estado para ver la línea de estado completa y cuándo se envió la petición. **Ejecutar** vuelve a enviar
la petición de la que procede la respuesta mostrada, encontrada por su nombre (o por su
método y su URL) aunque el archivo haya cambiado desde entonces; se convierte en **Cancelar** mientras
se ejecuta una petición.

**Las pestañas** son:

| Pestaña | Qué muestra |
| --- | --- |
| **Cuerpo** | El cuerpo de la respuesta (la pestaña predeterminada) |
| **Cabeceras** | El protocolo y el estado (`HTTP/2 200 OK`), y luego las cabeceras como una tabla de nombre y valor, con su número en la pestaña |
| **Pruebas** | Las [pruebas](/docs/http-client-scripts) de la petición, el registro de los scripts y cualquier error; el contador indica las correctas sobre el total, en rojo cuando falla una |
| **Petición** | La petición tal como se envió, con las variables rellenadas, y la dirección en la que terminó una redirección |
| **Notas** | Los avisos (variables sin resolver, scripts omitidos, cabeceras que no se pudieron enviar, una redirección a otro host que llevaba cabeceras personalizadas) y los archivos que escribió `>>`; el contador es ámbar cuando hay un aviso |

Cabeceras, Pruebas y Notas solo aparecen cuando tienen algo dentro. Una ejecución
se abre en **Pruebas** cuando falla una prueba o un script, y en **Cuerpo** cuando la
petición no obtuvo respuesta; los avisos nunca cambian de pestaña. Si no, una pestaña que elegiste
se mantiene entre ejecuciones mientras la respuesta la tenga. Las flechas, Home y End se mueven
entre pestañas. En la tabla Cabeceras, haz clic con el botón derecho para copiar un valor, una cabecera o todas
ellas; la tecla de copiar copia las filas seleccionadas (`http.copyHeaderValue`,
`http.copyAllHeaders`).

**Las acciones** están al final de la tira de pestañas como iconos: **Ajustar** (las líneas largas
del cuerpo, `http.toggleResponseWrap`; la pestaña Petición siempre ajusta), **Copiar como cURL**, **Abrir en pestaña** y
**Guardar respuesta**. Sus informaciones emergentes muestran sus teclas. **Limpiar** está en el menú
**⋯**. En un panel estrecho, primero se estrecha el selector Historial, luego se ocultan el tiempo y el tamaño,
y luego Historial pasa a una segunda fila; los iconos se pliegan en el menú ⋯, y
después las pestañas solo muestran sus contadores.

**El cuerpo** se descomprime de gzip o deflate y se presenta según su tipo:

- JSON se formatea con una sangría de 2 espacios, un campo o elemento de array por
  línea (`"id": 42`), y `[]` / `{}` para los vacíos. NDJSON muestra un valor por
  línea, y **Guardar respuesta** y **Abrir en pestaña** dan a un cuerpo enviado como
  `application/x-ndjson` la extensión `.jsonl`, para que se abra como
  [JSON Lines](/docs/languages#supported-languages).
- El HTML de una sola línea se sangra, un elemento de bloque por línea, con el texto en línea en
  la línea de su bloque (`<h1>Not Found</h1>`). `pre`, `script`, `style` y
  los comentarios se conservan exactamente; el HTML que el servidor ya sangró se deja como está.
- El XML de una sola línea se sangra.
- Una imagen se muestra como imagen, con un pie (`PNG · 160 × 160 · 858 B`), un
  tablero de ajedrez bajo los píxeles transparentes, y **Ajustar** / **100 %**
  (`http.imageFit`, `http.imageActualSize`). Ajustar, la opción predeterminada, solo
  reduce una imagen, nunca la amplía.
- Los demás cuerpos binarios se resumen.

La presentación es solo para la vista: **Guardar respuesta** y **Abrir en pestaña** tienen el
cuerpo exactamente como se recibió. Las respuestas de más de 50 MB se cortan, y la vista lo dice.

**Copiar como cURL** produce un comando para bash o zsh que se puede pegar con seguridad y
reproduce lo que se envió, incluidos los cuerpos de archivo, los formularios, la autenticación Digest y
las redirecciones, los tipos de las partes multipart y la versión de HTTP, también para una respuesta
restaurada del historial. **Importar cURL** lee un comando curl del portapapeles
(el "Copy as cURL" de un navegador, `curl.exe` o una línea `$ curl` de un README) en el archivo `.http` activo, o en una pestaña nueva cuando
no hay ningún archivo `.http` activo; las líneas del cuerpo que el formato no enviaría (a partir de una línea `>`,
`<>` o `###`) se convierten en comentarios, así que un comando pegado nunca añade un
manejador. **Guardar respuesta** escribe el cuerpo exactamente como se
recibió (una imagen se guarda como imagen); el texto con el estado y las cabeceras es la
segunda opción del diálogo.

## Antes, durante y después de una ejecución

- **Antes de la primera ejecución**, y tras **Limpiar**, la pestaña Cuerpo dice qué enviará Ejecutar
  ("Ejecutar enviará **Get a user**", la petición en el cursor), muestra la tecla de
  Ejecutar y enumera las peticiones del archivo. Haz clic en una, o muévete a ella y pulsa Enter,
  para ejecutarla.
- **Mientras se ejecuta una petición**, el estado dice "Enviando Get a user… 1,2 s"
  ("Enviando 3 de 10: …" en un Ejecutar todas), con una fina línea de progreso bajo la
  fila de cabecera. La pestaña Cuerpo muestra una fila **Anterior** ("Anterior: 200 OK ·
  16:42:31 · Get a user") en lugar del cuerpo antiguo; haz clic en ella para ver esa respuesta.
- **Tras Cancelar**, el estado dice "Cancelado tras 4,2 s", la fila Anterior
  vuelve, y el historial muestra esa respuesta seleccionada.
- **Mientras espera una pregunta de confianza** (por [secretos](/docs/http-client#secrets-and-trusted-folders) o
  por [scripts](/docs/http-client-scripts#what-a-handler-may-do)), el panel dice "Esperando tu respuesta…",
  sin reloj: todavía no se ha enviado nada, y el tiempo empieza cuando respondes.
  Cancelar mientras la pregunta está abierta vuelve a lo que se mostraba antes.

## Cuando falla una petición

Una petición que no obtuvo respuesta se abre en la pestaña Cuerpo con una tarjeta:

- un título que nombra lo que salió mal: **Conexión rechazada**, **Host no encontrado**,
  **Host inalcanzable**, **Tiempo agotado**, **Problema con el certificado**, **Falló la conexión
  segura**, **Conexión cerrada**, **No es un servidor HTTP**, **URL no
  válida**, **No enviada** o **El script previo a la petición no se ejecutó**;
- la explicación, como una frase que puedes seleccionar y copiar, como
  "Conexión rechazada: ¿hay un servidor escuchando en …?";
- **Ejecutar de nuevo** y **Copiar como cURL** (desactivado para una petición que nunca se envió),
  más **Mostrar la salida del script** cuando un script previo a la petición no se ejecutó.

## Resultados de Ejecutar todas

Tras un Ejecutar todas, una lista de sus peticiones aparece entre la fila de cabecera y las
pestañas.

- **La línea de título** da el resultado como una píldora de color ("fallaron 3 de 10",
  "Las 10 correctas", "Cancelado · se ejecutaron 2 de 4"), "fallaron pruebas en 2 peticiones" en
  rojo cuando las hubo, y cuánto tardó la ejecución. **Solo fallos** conserva las
  peticiones que fallaron, no se enviaron o tuvieron una prueba fallida
  (`http.toggleOnlyFailures`), y el chevrón contrae la lista.
- **Cada fila** muestra el estado (el código, "falló" o "sin enviar"), el
  nombre de la petición con su método y su ruta, su tiempo y sus pruebas (`✗ 2/3`,
  `✓ 3` o `—`).
- **Seleccionar una fila** muestra esa respuesta en las pestañas. La primera petición fallida,
  o si no la primera cuyas pruebas fallaron, se selecciona cuando termina la ejecución.
  Enter o un doble clic van a la petición en el editor; haz clic con el botón derecho para
  **Ejecutar de nuevo**, **Copiar como cURL** o **Ir a la petición**
  (`http.runSelectedAgain`, `http.goToSelectedRequest`).

La lista ocupa como mucho un 40 % del panel y tiene su propio desplazamiento. Desaparece
en la siguiente ejecución y con **Limpiar**. Un Ejecutar todas cancelado conserva y enumera las
peticiones que habían terminado.

## Historial

El selector **Historial** de la fila de cabecera contiene las respuestas recientes del archivo,
cada una con el nombre y la hora de su petición. Las 10 últimas se guardan en la carpeta de configuración
de Editora y vuelven cuando reabres el archivo. Los cuerpos guardados se limitan a 1 MB,
y los valores de las cabeceras de credenciales (Authorization, cookies y cabeceras con nombres
de tokens, secretos, claves de API y contraseñas) se enmascaran, igual que cualquier valor que una
ejecución leyó de `$processEnv`, `$env` o `$dotenv`. Una petición marcada
`# @no-log` nunca se guarda. **HTTP: Mostrar el historial de respuestas…**
(`http.showHistory`) abre el selector desde el teclado, y **HTTP: Volver a ejecutar la petición
mostrada** (`http.runShownAgain`) envía la petición de la respuesta pasada
que se muestra. **Limpiar**, en el menú ⋯ (`http.clearHistory`), vacía el
historial del archivo, incluida la copia guardada. El historial sigue a un archivo renombrado o movido, se
elimina con un archivo borrado, y lo comparten todas las ventanas que muestran el archivo.
**Exportar configuración** lo incluye solo cuando marcas "Incluir el historial de respuestas
HTTP".

Las cookies duran una ejecución: Ejecutar todas las comparte entre sus peticiones, y una
petición ejecutada por sí sola empieza sin ninguna.

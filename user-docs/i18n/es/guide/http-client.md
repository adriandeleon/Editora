---
title: Cliente HTTP
description: "Envía peticiones HTTP desde archivos .http y .rest, con entornos, variables y encadenamiento de peticiones."
source: 4f93c48e1fad
---

Abre un archivo `.http` o `.rest` y haz clic en el ▶ verde junto a una petición para
enviarla. Usa el cliente HTTP integrado en el JDK, así que no hay ninguna herramienta externa que
instalar. El cliente HTTP está **activado de forma predeterminada**; su interruptor está en la sección Cliente HTTP
de **Ajustes → Web** (o `view.toggleHttpClient`).

El formato de archivo es el formato de peticiones HTTP de JetBrains, más parte de la sintaxis de la extensión
REST Client de VS Code (`$dotenv`, `$processEnv`, `$datetime`, `$shared` y las
referencias `{{name.response…}}`).

## Escribir peticiones

Separa las peticiones con una línea `###`. Una petición es un método y una URL seguidos de
cabeceras y un cuerpo opcional, separado de las cabeceras por una línea en blanco:

```http
### Get a user
GET https://api.example.com/users/42
Accept: application/json

### Create one
POST https://api.example.com/users
Content-Type: application/json

{ "name": "Ada" }
```

- **La línea de petición.** El método puede ir en mayúsculas o minúsculas (`get` se envía como `GET`), y
  los métodos personalizados como `PROPFIND` o `QUERY` se envían tal como están escritos. Una línea con
  solo una URL es un `GET`. Una URL sin esquema recibe `http://`, y
  `GET /path` con una cabecera `Host:` toma el host de esa cabecera. Una consulta puede
  continuar en líneas con sangría que empiezan por `?` o `&`. `HTTP/1.1` o `HTTP/2` al
  final de la línea elige el protocolo; sin él, las peticiones `http://` usan
  HTTP/1.1 y las peticiones `https://` negocian HTTP/2.
- **Cabeceras.** Una línea con sangría bajo una cabecera continúa su valor. Se puede fijar una cabecera `Host`
  para llegar a un host virtual por IP.
- **Comentarios.** Las líneas que empiezan por `#` o `//` son comentarios, también dentro de un cuerpo:
  no se envían. Para enviar esas líneas, pon el cuerpo en un archivo y usa
  `< ./file` (consulta [Encadenamiento, cuerpos y autenticación](#chaining-bodies-and-auth)).
- **Un `{{` literal.** Escribe `\{{` para enviar `{{` como texto (el cuerpo de una plantilla, por ejemplo);
  Importar cURL escribe así cada `{{` de un comando pegado, para que el texto pegado
  nunca lea tus variables.
- **No compatible.** Las peticiones `GRAPHQL`, `WEBSOCKET` y `GRPC` se señalan como
  no compatibles y no se envían. Los scripts JavaScript previos a la petición (`< {% … %}`) y
  los manejadores de respuestas (`> {% … %}`) sí se ejecutan: consulta
  [Pruebas HTTP y manejadores de respuestas](/docs/http-client-scripts).

### Directivas

Las líneas de comentario encima de la línea de petición fijan opciones para esa petición:

| Directiva | Efecto |
| --- | --- |
| `# @name login` | Da nombre a la petición, para [encadenarla](#naming-a-request) |
| `# @no-redirect` | No seguir las redirecciones |
| `# @no-cookie-jar` | No enviar ni guardar cookies |
| `# @no-auto-encoding` | Enviar la URL exactamente como está escrita |
| `# @no-log` | Dejar la respuesta fuera del [historial](/docs/http-client-responses#history) guardado |
| `# @timeout 5 s` | Rendirse cuando el servidor lleva este tiempo en silencio |
| `# @connection-timeout 2 s` | Dejar de intentar conectar tras este tiempo |
| `# @assert status == 200` | Probar la respuesta (consulta [Comprobaciones sin JavaScript](/docs/http-client-scripts#checks-without-javascript)) |
| `# @capture token = $.token` | Guardar un valor de la respuesta como `{{token}}` |

Los tiempos límite admiten `ms`, `s` o `m`; un número solo son segundos. Sin ellos, una
conexión tiene 15 s, las cabeceras de la respuesta 60 s y el cuerpo entero 5 minutos.

## Variables y entornos

`{{name}}` se sustituye por el valor de una variable, en la URL, las cabeceras, el cuerpo y las
rutas `>>`. Las variables vienen de:

- **Líneas `@name = value`** del archivo. Una declaración se aplica a las peticiones
  que hay debajo; una posterior con el mismo nombre toma el relevo a partir de ahí.
- **Entornos**, definidos en `http-client.env.json`, con los secretos en
  `http-client.private.env.json` (deja ese fuera de Git). Editora los lee
  de la carpeta del archivo de peticiones, o de la carpeta más cercana por encima, hasta la raíz del
  proyecto abierto; si no, de la raíz del repositorio Git (o Mercurial, Subversion) del archivo;
  fuera de un repositorio solo cuenta la carpeta del propio archivo. Elige uno como se describe
  en [Elegir un entorno](#choosing-an-environment); la lista incluye
  los entornos definidos solo en el archivo privado. Una sección `$shared` se aplica
  a todos los entornos. El archivo privado prevalece
  sobre el público, y un entorno con nombre prevalece sobre `$shared`. A los objetos
  anidados se llega con puntos (`{{client.host.url}}`) o índices
  (`{{users[0].name}}`), y un valor puede hacer referencia a otro valor del entorno
  (no a las líneas `@var` del archivo). Los archivos pueden contener comentarios `//` y comas
  finales; uno que no se puede leer se nombra en el menú de entornos, en los avisos
  de la respuesta y en las marcas del editor.
- **Variables dinámicas**: `{{$uuid}}`, `{{$timestamp}}`, `{{$isoTimestamp}}`,
  `{{$randomInt}}` (o `{{$randomInt 1 10}}`), `{{$random.integer(1, 100)}}`,
  `{{$random.float}}`, `{{$random.alphabetic(8)}}`,
  `{{$random.alphanumeric(8)}}`, `{{$random.hexadecimal(8)}}`,
  `{{$random.email}}`, y `{{$datetime iso8601}}` /
  `{{$localDatetime "DD-MM-YYYY" -1 d}}` con un formato (`iso8601`, `rfc1123`, o un patrón de Day.js o de
  Java; en Day.js, pon el texto literal entre `[brackets]`, ya que una letra desconocida se
  señala) y un desplazamiento opcional (`y`, `M`, `w`, `d`, `h`, `m`, `s`, `ms`).
  `{{$timestamp}}`, `{{$isoTimestamp}}` y `{{$datetime}}` están en UTC estés donde
  estés; `{{$localDatetime}}` usa tu zona horaria.
- **Tu sistema**: `{{$env.NAME}}` o `{{$processEnv.NAME}}` lee una
  variable de entorno, y `{{$dotenv.NAME}}` lee un archivo `.env` junto al
  archivo de peticiones (un archivo normal de 1 MB como máximo dentro de esa carpeta; un enlace que
  lleva a otro sitio no se lee).

Una variable que no se puede resolver (una errata, ningún entorno seleccionado, una petición
que el archivo no tiene) se subraya mientras escribes; pasa el puntero por encima para ver el motivo.
Cuando uno de los entornos del archivo la define, una corrección rápida **Usar el entorno dev**
selecciona ese entorno: está en el menú contextual y en la ventana emergente de acciones
de código (`lsp.codeActions`), que atiende a un archivo `.http` sin
servidor de lenguaje. Con otro entorno seleccionado, el motivo dice qué
entornos definen la variable. Si la envías de todos modos, sale como un valor
vacío, y la respuesta la enumera entre sus avisos, nombrando también esos entornos.
Al escribir `{{` se ofrecen las variables disponibles en ese punto, las variables
dinámicas, las claves del archivo `.env`, y `name.response.` para cada petición del
archivo.

### Elegir un entorno

El entorno se elige por archivo `.http`, desde el momento en que se abre el archivo, así que
la primera ejecución de un archivo ya sale en él:

- **La píldora Entorno** está junto al selector Editor / Dividido / Vista previa en todos los modos
  de vista: "● Entorno: dev", o un "Sin entorno" atenuado. Haz clic en ella para abrir su menú: los
  entornos del archivo, **Sin entorno**, cualquier problema al leer los archivos de entorno,
  y **Abrir http-client.env.json** (y el archivo privado, cuando lo hay).
  En una carpeta sin archivo de entorno, el menú dice que no se encontró ningún `http-client.env.json`
  junto al archivo.
- **La barra de estado** muestra la misma elección ("Entorno: dev", o "Sin entorno") para
  el archivo `.http` activo; haz clic en ella para abrir el mismo menú.
- **HTTP: Seleccionar entorno** (`http.selectEnvironment`) abre el menú desde el
  teclado, también antes de cualquier ejecución. Las flechas y Enter eligen; Escape vuelve
  al editor.

![environments.http abierto con el menú de entornos desplegado desde su píldora Entorno: dev, prod y local, Sin entorno marcado, y Abrir http-client.env.json y Abrir http-client.private.env.json](/screenshots/docs/http-environments.png "El menú de la píldora Entorno: elige un entorno, o abre los archivos que los definen.")

La elección se recuerda con el historial del archivo, así que vuelve cuando
reabres el archivo. Cada respuesta registra el entorno en el que se envió: la
vista de la respuesta lo muestra junto al tiempo y el tamaño ("entorno dev"), y el historial lo
conserva.

### Secretos y carpetas de confianza

Una petición que lee `$processEnv`, `$env` o `$dotenv` (de cualquier forma: directamente,
a través de una línea `@var` o de un valor del entorno, en una cabecera, un archivo de cuerpo `<@` o
una parte multipart `<@`) solo se ejecuta desde una carpeta **de confianza**. En una carpeta en la que
no has confiado, Editora pregunta antes, nombrando las variables tal como están escritas (nunca sus
valores) y los hosts a los que va la petición, o que un host lo elige una respuesta
anterior; una redirección puede llevar a otro host. **Cancelar** es el botón predeterminado.
Si te niegas, no se envía nada que lea un secreto; en un Ejecutar todas, las peticiones
que no leen ninguno sí salen.
Es la misma confianza que permite ejecutar los scripts de compilación de un proyecto, así que a un proyecto
en el que has confiado no se le vuelve a preguntar. Las peticiones que no leen secretos nunca
provocan la pregunta.

## Encadenamiento, cuerpos y autenticación

- El **encadenamiento de peticiones** hace referencia a la respuesta de una petición anterior, así que un inicio de sesión puede
  pasar un token a la siguiente llamada. Consulta [Dar nombre a una petición](#naming-a-request).
- Los **cuerpos** pueden ir en línea o venir de un archivo: `< ./body.json` envía el archivo
  tal cual, y `<@ ./body.json` (o `<@latin1 ./body.json`) rellena antes sus
  `{{variables}}`. La ruta también puede usar variables (`< ./fixtures/{{env}}.json`). Los cuerpos de texto se codifican en el juego de caracteres que nombra la
  cabecera `Content-Type` (UTF-8 si no nombra ninguno).
- Los cuerpos de formulario **multipart** admiten partes en línea y partes `< ./file`, y rellenan
  las variables en las cabeceras de las partes y en las rutas de archivo. Las partes de archivo se transmiten desde el disco,
  así que una subida grande no se lee en memoria. Las URL se codifican con porcentajes automáticamente, incluidos los emoji y
  los nombres de host no ASCII. Los archivos de cuerpo y los destinos `>>` se quedan dentro de la
  carpeta de la petición; un enlace simbólico que sale de ella se rechaza.
- Abreviatura de **autenticación Basic / Digest**: `Authorization: Basic user password` se
  codifica por ti, y `Authorization: Digest user password` responde al
  desafío del servidor (MD5, SHA-256 o SHA-512-256). La contraseña puede contener
  espacios.

### Dar nombre a una petición

Una petición posterior hace referencia a una anterior por su nombre, como
`{{name.response.body.$.path}}`, `{{name.response.headers.Header-Name}}` o
`{{name.response.status}}`. Una petición recibe su nombre de una de estas dos formas:

- Un comentario `# @name login` (o `// @name login`) en cualquier parte de la sección
  de la petición antes de la línea de petición, tenga o no título el separador `###` que hay
  encima.
- Su `### Title`, cuando la petición no tiene `@name`. Un `@name` tiene prioridad
  sobre el título.

```http
### Sign in
# @name login
POST https://api.example.com/login
Content-Type: application/json

{ "user": "ada", "password": "{{password}}" }

### Fetch the profile
GET https://api.example.com/me
Authorization: Bearer {{login.response.body.$.token}}
```

Cada archivo `.http` conserva las respuestas de sus ejecuciones mientras está abierto, así que puedes
ejecutar `Sign in` una vez y luego ejecutar `Fetch the profile` por sí sola. Ejecutar el
archivo entero (`http.runFile`) envía las peticiones en orden, así que cada una puede hacer referencia
a las anteriores. Las respuestas capturadas se borran cuando eliges otro
entorno o cierras el archivo. Una referencia a una petición que no se ha ejecutado, o que
falló, aparece entre los avisos de la respuesta.

### Guardar una respuesta en un archivo

Una línea `>>` tras una petición escribe el cuerpo de la respuesta en un archivo de la
carpeta de la petición; la ruta puede usar `{{variables}}`. Las dos formas difieren en lo que hacen
cuando el archivo ya existe:

- `>> file.json` nunca toca un archivo existente: escribe `file-1.json`, luego
  `file-2.json`, y así sucesivamente.
- `>>! file` reemplaza un archivo existente, pero solo con una respuesta completa y
  correcta. Un estado de error, o un cuerpo que llegó cortado, deja el archivo como
  está. Antes de reemplazarlo, Editora guarda el contenido anterior en el
  [historial local](/docs/local-history) (*Antes de una respuesta HTTP*), y deja el archivo en paz cuando
  está abierto en el editor con cambios sin guardar.

La pestaña **Notas** de la respuesta informa de lo que pasó con cada destino: qué archivos
se escribieron o se reemplazaron, y cuáles no y por qué.

## Desde la línea de comandos

`editora http api.http` ejecuta las peticiones de un archivo sin ventana, como hace Ejecutar todas,
e imprime cada respuesta y resultado de prueba, para CI y scripts. Sus
opciones eligen el entorno, fijan variables y escriben un informe JUnit XML;
termina con 1 cuando falla una petición o una prueba. Consulta
[Ejecutar archivos .http](/docs/cli#running-http-files).

## Más sobre el cliente HTTP

- [Pruebas HTTP y manejadores de respuestas](/docs/http-client-scripts): comprobaciones sin JavaScript, manejadores de respuestas y scripts previos a la petición, cómo depurarlos, variables de sesión y lo que puede hacer un manejador.
- [Ejecutar peticiones y respuestas](/docs/http-client-responses): ejecutar una petición o un archivo, resultados en las líneas de petición, la vista de la respuesta, peticiones fallidas, resultados de Ejecutar todas e historial de peticiones.

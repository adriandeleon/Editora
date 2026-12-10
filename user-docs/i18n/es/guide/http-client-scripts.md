---
title: Pruebas HTTP y manejadores de respuestas
description: "Comprobaciones sin JavaScript, manejadores de respuestas y scripts previos a la petición, cómo depurarlos, variables de sesión y lo que puede hacer un manejador."
source: 8946404cd642
---

Forma parte del [Cliente HTTP](/docs/http-client).

Una petición puede probar su respuesta y guardar valores de ella para peticiones posteriores,
con líneas `# @assert` y `# @capture` o con un manejador de respuesta en JavaScript.
Cada prueba aparece en la pestaña **Pruebas** de la vista de la respuesta, con ✓ o ✗ y el motivo por el que
falló. El contador de la pestaña indica las correctas sobre el total (`2/3`), en rojo cuando una prueba falló,
y una ejecución con una prueba fallida se abre en esa pestaña. La línea de la petición en el editor
también muestra el resultado (consulta [Resultados en las líneas de petición](/docs/http-client-responses#results-on-the-request-lines)).

## Comprobaciones sin JavaScript

Las líneas `# @assert` y `# @capture` van encima de la línea de petición, con las demás
[directivas](/docs/http-client#directives). No necesitan ni Node.js ni una carpeta de confianza:

```http
### Sign in
# @assert status == 200
# @assert header Content-Type contains json
# @assert $.user.id == 7
# @assert $.token exists
# @capture token = $.token
POST https://api.example.com/login
Content-Type: application/json

{ "user": "ada", "password": "{{password}}" }

### Fetch the profile
GET https://api.example.com/me
Authorization: Bearer {{token}}
```

Un `@assert` lee de la respuesta uno de estos:

- `status`, o `time` (milisegundos);
- `header Name` (el primer valor; los nombres no distinguen mayúsculas);
- `body` (el texto);
- un JSONPath dentro de un cuerpo JSON: `$.user.id`, `$.items[0].name`, `$["a b"]`.

Lo compara con `==`, `!=`, `<`, `<=`, `>` o `>=` (como números cuando ambos
lados son números, si no como texto), `contains` (texto, o un elemento de un
array), `matches` (una expresión regular encontrada en cualquier parte; ánclala con `^…$`),
o comprueba `exists` / `!exists`. El valor se escribe tal cual: `200`, `true`,
`null`, `"quoted text"` o texto sin comillas, nunca una `{{variable}}`.

`# @capture name = subject` guarda `status`, `header Name`, `body` o un valor de
JSONPath como `{{name}}`. Una captura que no encuentra nada borra el nombre y lo dice en
los avisos.

## Manejadores de respuestas

Un manejador de respuesta en JavaScript se ejecuta cuando llega la respuesta, en tu propio
[Node.js](https://nodejs.org). Escríbelo tras la petición, en línea o en un archivo
junto al archivo `.http`:

```http
### Sign in
POST https://api.example.com/login
Content-Type: application/json

{ "user": "ada", "password": "{{password}}" }

> {%
  client.test("signed in", () => {
    client.assert(response.status === 200, "status " + response.status);
    client.assert(response.body.token, "no token");
  });
  client.global.set("token", response.body.token);
  client.log("token for", response.body.user.name);
%}

> ./checks/login.js
```

Los manejadores usan la API de JetBrains:

| Objeto | Qué tiene |
| --- | --- |
| `client` | `test(name, fn)`, `assert(condition, message)`, `log(…)` (también `console.log`), `exit()`, `global.get/set/clear/clearAll/isEmpty` |
| `response` | `body` (analizado cuando la respuesta es JSON, si no texto), `status`, `headers.valueOf(name)` / `valuesOf(name)`, `contentType.mimeType` / `.charset`, `cookies()`, `cookiesByName(name)` |
| `request` | `method`, `url`, `body` y `headers` tal como se enviaron (`tryGetSubstituted()`, y `getRaw()` tal como están escritos), `environment.get(name)`, `variables.get(name)` |
| `jsonPath(value, path)` | Un valor de un objeto o de un texto JSON: `jsonPath(response.body, "$.items[0].id")` |

Una prueba cuya función devuelve una promesa se espera, así que se puede usar `fetch`
con `await`. Un error detiene el manejador y aparece en la pestaña Pruebas con su
línea en el archivo `.http` (o en el archivo del manejador); si no hay ninguna prueba que contar, el
encabezado de la pestaña dice **Error del script de manejo de la respuesta** y su contador es una ✗ roja.
Las líneas de `client.log` también aparecen ahí, bajo **Salida del script** cuando son lo único
que hay. `xpath`, las respuestas transmitidas por streaming y
`crypto.subtle` todavía no son compatibles.

## Scripts previos a la petición

Un script previo a la petición se ejecuta antes de que su petición se resuelva y se envíe. Escríbelo
encima de la línea de petición, en línea o en un archivo:

```http
### Signed upload
< {%
  const body = request.body.tryGetSubstituted();
  const signature = crypto.hmac.sha256()
    .withTextSecret(request.environment.get("signingKey"))
    .updateWithText(body)
    .digest().toHex();
  request.variables.set("signature", signature);
  request.variables.set("token", jwt.sign({ sub: "ada" }, request.environment.get("signingKey"), { expiresIn: 300 }));
%}
POST https://api.example.com/upload
X-Signature: {{signature}}
Authorization: Bearer {{token}}
Content-Type: application/json

{ "name": "report", "size": {{size}} }
```

Un script previo a la petición tiene `client` (como en un manejador), `request` (`url`, `headers`
y `body` con `tryGetSubstituted()` para la petición tal como se resuelve
antes del script y `getRaw()` tal como está escrita, `method`, `environment.get`,
`variables.get`) y:

| Utilidad | Qué hace |
| --- | --- |
| `request.variables.set(name, value)` | Una variable solo para esta petición, usada como `{{name}}`. Prevalece sobre cualquier otra variable, incluidas las líneas `@name = value` del archivo |
| `crypto.sha256()`, `crypto.md5()`, `crypto.sha1()`, `crypto.sha384()`, `crypto.sha512()`, `crypto.sha3("256")` | Un hash: `.updateWithText(text)`, `.updateWithHex(hex)` o `.updateWithBase64(text)`, y luego `.digest().toHex()` o `.digest().toBase64(urlSafe)` |
| `crypto.hmac.sha256()` (y los demás) | Un HMAC: primero `.withTextSecret(secret)`, `.withHexSecret(hex)` o `.withBase64Secret(text)`, y luego como un hash |
| `jwt.sign(payload, key, options)` / `jwt.verify(token, key, options)` / `jwt.decode(token)` | JSON Web Tokens con un secreto (HS256/384/512) o una clave PEM (algoritmos RS, PS y ES); las opciones incluyen `algorithm`, `expiresIn`, `audience`, `issuer`, `subject` |

`crypto` y `jwt` también funcionan en los manejadores de respuestas. Si un script previo a la petición no se puede
ejecutar (una carpeta que no es de confianza, falta Node.js, un error, un tiempo agotado), su petición
**no se envía**, y la vista de la respuesta se abre en una tarjeta **El script previo a la petición no se
ejecutó** que dice por qué (consulta [Cuando falla una petición](/docs/http-client-responses#when-a-request-fails));
las demás peticiones de un Ejecutar todas se siguen ejecutando. Un script que se detuvo con un error
lo muestra en la pestaña Pruebas, bajo **Error del script previo a la petición**; el botón
**Mostrar la salida del script** de la tarjeta lo abre. `client.exit()` termina el script y
envía la petición.

## Depurar scripts

**HTTP: Depurar la petición en el cursor** (`http.debugRequest`) envía la petición en el
cursor con sus scripts previos a la petición y sus manejadores de respuestas bajo el
[depurador de JavaScript](/docs/javascript-typescript#debugging). También es **Depurar petición** en
el menú contextual de un archivo `.http`, y lo que hace Depurar en un archivo `.http`. Un
script se detiene en sus puntos de interrupción con la pila de llamadas, las variables, las inspecciones y el
paso a paso de cualquier sesión de JavaScript. Cuando continúas, la petición sigue adelante.

- Pon puntos de interrupción en las líneas de un bloque `{% %}` del propio archivo `.http`,
  o en un archivo de script `./check.js`. En el resto de un archivo `.http` no hay
  nada en lo que detenerse, así que ahí no se pone ningún punto de interrupción.
- Necesita la depuración de JavaScript, como para un archivo `.js`:
  [instala vscode-js-debug](/docs/debugging-adapters#installing-adapters), y mantén
  **Activar la depuración (DAP)** activado en **Ajustes → Depuración** (lo está de forma predeterminada).
- Un script en pausa no lo detiene el tiempo límite de los scripts. Si el depurador no se ha
  conectado al cabo de 30 segundos, el script se detiene.
- **Reiniciar** no vuelve a enviar la petición; ejecuta Depurar petición de nuevo.
- El script se ejecuta como siempre: solo desde una carpeta de confianza, sin tus
  variables de entorno, bajo el modelo de permisos de Node. El inspector de Node solo se
  permite para Depurar petición, en un puerto aleatorio de este equipo. Node puede
  dejar entrar a un depurador bajo su modelo de permisos a partir de Node.js 24.12; con un
  Node más antiguo, un script que se está depurando se ejecuta sin el modelo de permisos, y
  la consola de depuración, la barra de estado y los avisos de la respuesta lo dicen.

## Variables de sesión

Lo que guarda `client.global.set` o `@capture` lo usan las peticiones posteriores como
`{{name}}`: las siguientes peticiones de un **Ejecutar todas**, o cuando las ejecutas una a
una, mientras el archivo esté abierto. Tiene prioridad sobre una variable de entorno
con el mismo nombre, y una línea `@name = value` del archivo tiene
prioridad sobre ella. Su valor se envía tal cual: un `{{…}}` dentro de él no se
rellena. Las variables de sesión se borran cuando eliges otro entorno o
cierras el archivo. Un `{{name}}` que el archivo fija de esta forma (con `@capture`, o con
`client.global.set` o `request.variables.set` en un script en línea o en un archivo de script
que ejecuta el archivo) no se subraya como sin resolver. Cuando editas un archivo
de script, los subrayados se ponen al día la próxima vez que se comprueba el archivo `.http`: cuando
lo editas o eliges otro entorno.

`client.global.headers.set(name, value)` añade una cabecera a las peticiones que
siguen, y a su propia petición cuando la fija un script previo a la petición. La cabecera
propia de una petición con ese nombre prevalece, una cabecera `Host` nunca se fija, y
`client.global.headers.clear(name)` quita una. Las cabeceras globales se borran con
las variables de sesión.

## Lo que puede hacer un manejador

Los manejadores y los scripts previos a la petición son código que venía con la carpeta, así que
solo se ejecutan desde una carpeta **de confianza**: Editora pregunta una vez por ejecución, con **Cancelar** como
botón predeterminado, y la respuesta es la misma confianza que usan los
[secretos](/docs/http-client#secrets-and-trusted-folders) y los scripts de compilación. En una carpeta en la que
no confías, los manejadores se omiten con un aviso mientras `@assert` y `@capture`
siguen ejecutándose, y una petición con un script previo no se envía. Un archivo de script
también debe estar en una carpeta de confianza, y ocupar como mucho 1 MB.

Node.js se inicia sin tus variables de entorno, así que un manejador no puede leer un
token de `process.env`. Con Node.js 20 o posterior se ejecuta bajo el modelo de permisos
de Node: no puede escribir archivos, iniciar procesos ni usar worker threads. Un valor que la
petición leyó de `$processEnv`, `$env` o `$dotenv` llega enmascarado al manejador.
Un script **sí puede** hacer peticiones de red. Se detiene a los 10 segundos. Los scripts
de un archivo remoto (SFTP) no se ejecutan.

Los scripts nunca ven secretos: `request.environment.get` devuelve los valores del entorno
tal como están escritos, así que `{{$dotenv KEY}}` se queda como ese texto. Guarda una clave de firma en
`http-client.private.env.json` como un valor normal. Un valor que fija un script se envía tal
cual, nunca se rellena, así que un script no puede hacer que una petición lea `$env` ni
`$dotenv`. Cuando una petición que lee un secreto va a un host construido a partir del valor de un
script (o de una respuesta anterior), la pregunta de secretos dice que el host lo
elige una respuesta anterior o un script.

**Ajustes → Web** desactiva los scripts, elige el Node.js que se usa y fija el
tiempo límite. Si lo dejas vacío, los scripts se ejecutan en el mismo Node.js que Ejecutar: el
`.nvmrc` o el `.node-version` de un proyecto, luego el ajuste **Node.js**, y luego `node` en el
`PATH` (consulta [Qué Node.js se ejecuta](/docs/javascript-typescript#running)). Una línea Detectado
bajo **Node.js para los scripts HTTP** dice si ese node está (*node: encontrado
(/usr/bin/node)* o *node: no encontrado*), y las filas de los scripts aparecen en gris mientras
el cliente HTTP o sus scripts están desactivados. El
[Doctor](/docs/doctor) muestra qué Node.js los ejecuta y si el modelo de permisos
está activado.

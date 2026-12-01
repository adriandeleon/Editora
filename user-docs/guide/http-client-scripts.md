---
title: "HTTP tests & response handlers"
description: "Checks without JavaScript, response handlers and pre-request scripts, debugging them, session variables, and what a handler may do."
category: Run & debug
order: 12
---

Part of the [HTTP client](/docs/http-client).

A request can test its response and keep values from it for later requests,
with `# @assert` and `# @capture` lines or with a JavaScript response handler.
Each test shows in the response view's **Tests** tab, with ✓ or ✗ and why it
failed. The tab's count reads passed of total (`2/3`), red when a test failed,
and a run with a failed test opens on that tab. The request's line in the editor
shows the result too (see [Results on the request lines](/docs/http-client-responses#results-on-the-request-lines)).

## Checks without JavaScript

`# @assert` and `# @capture` lines go above the request line, with the other
[directives](/docs/http-client#directives). They need neither Node.js nor a trusted folder:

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

An `@assert` reads one of these from the response:

- `status`, or `time` (milliseconds);
- `header Name` (the first value; names are case-insensitive);
- `body` (the text);
- a JSONPath into a JSON body: `$.user.id`, `$.items[0].name`, `$["a b"]`.

It compares it with `==`, `!=`, `<`, `<=`, `>` or `>=` (as numbers when both
sides are numbers, otherwise as text), `contains` (text, or an element of an
array), `matches` (a regular expression found anywhere; anchor it with `^…$`),
or checks `exists` / `!exists`. The value is written as it is: `200`, `true`,
`null`, `"quoted text"` or bare text, never a `{{variable}}`.

`# @capture name = subject` keeps `status`, `header Name`, `body` or a JSONPath
value as `{{name}}`. A capture that finds nothing clears the name and says so in
the warnings.

## Response handlers

A JavaScript response handler runs after the response arrives, on your own
[Node.js](https://nodejs.org). Write it after the request, inline or in a file
next to the `.http` file:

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

Handlers use the JetBrains API:

| Object | What it has |
| --- | --- |
| `client` | `test(name, fn)`, `assert(condition, message)`, `log(…)` (also `console.log`), `exit()`, `global.get/set/clear/clearAll/isEmpty` |
| `response` | `body` (parsed when the response is JSON, otherwise text), `status`, `headers.valueOf(name)` / `valuesOf(name)`, `contentType.mimeType` / `.charset`, `cookies()`, `cookiesByName(name)` |
| `request` | `method`, `url`, `body` and `headers` as sent (`tryGetSubstituted()`, and `getRaw()` as written), `environment.get(name)`, `variables.get(name)` |
| `jsonPath(value, path)` | A value from an object or JSON text: `jsonPath(response.body, "$.items[0].id")` |

A test whose function returns a promise is waited for, so `fetch` can be used
with `await`. An error stops the handler and shows in the Tests tab with its
line in the `.http` file (or the handler file); with no test to count, the
tab's heading reads **Response handler error** and its count is a red ✗.
`client.log` lines show there too, under **Script output** when they are all
there is. `xpath`, streamed responses and
`crypto.subtle` are not supported yet.

## Pre-request scripts

A pre-request script runs before its request is resolved and sent. Write it
above the request line, inline or in a file:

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

A pre-request script has `client` (as in a handler), `request` (`url`, `headers`
and `body` with `tryGetSubstituted()` for the request as far as it resolves
before the script and `getRaw()` as written, `method`, `environment.get`,
`variables.get`) and:

| Helper | What it does |
| --- | --- |
| `request.variables.set(name, value)` | A variable for this request only, used as `{{name}}`. It wins over every other variable, including the file's `@name = value` lines |
| `crypto.sha256()`, `crypto.md5()`, `crypto.sha1()`, `crypto.sha384()`, `crypto.sha512()`, `crypto.sha3("256")` | A hash: `.updateWithText(text)`, `.updateWithHex(hex)` or `.updateWithBase64(text)`, then `.digest().toHex()` or `.digest().toBase64(urlSafe)` |
| `crypto.hmac.sha256()` (and the others) | An HMAC: `.withTextSecret(secret)`, `.withHexSecret(hex)` or `.withBase64Secret(text)` first, then as a hash |
| `jwt.sign(payload, key, options)` / `jwt.verify(token, key, options)` / `jwt.decode(token)` | JSON Web Tokens with a secret (HS256/384/512) or a PEM key (RS, PS and ES algorithms); options include `algorithm`, `expiresIn`, `audience`, `issuer`, `subject` |

`crypto` and `jwt` work in response handlers too. If a pre-request script can't
run (an untrusted folder, no Node.js, an error, a timeout), its request is
**not sent**, and the response view opens on a **Pre-request script did not
run** card that says why (see [When a request fails](/docs/http-client-responses#when-a-request-fails));
the other requests of a Run All still run. A script that stopped with an error
shows it in the Tests tab, under **Pre-request script error**; the card's
**Show script output** button opens it. `client.exit()` ends the script and
sends the request.

## Debugging scripts

**HTTP: Debug Request at Caret** (`http.debugRequest`) sends the request at the
caret with its pre-request scripts and response handlers under the
[JavaScript debugger](/docs/javascript-typescript#debugging). It is also **Debug Request** in
a `.http` file's right-click menu, and what Debug does in a `.http` file. A
script stops at its breakpoints with the call stack, variables, watches and
stepping of any JavaScript session. When you continue, the request goes on.

- Set breakpoints on the lines of a `{% %}` block in the `.http` file itself,
  or in a `./check.js` script file. Elsewhere in a `.http` file there is
  nothing to stop at, so no breakpoint is set there.
- It needs JavaScript debugging, as for a `.js` file:
  [install vscode-js-debug](/docs/debugging-adapters#installing-adapters), and keep
  **Enable debugging (DAP)** on in **Settings → Debugging** (it is on by default).
- A paused script is not stopped by the script timeout. If the debugger hasn't
  attached after 30 seconds, the script is stopped.
- **Restart** doesn't send the request again; run Debug Request again.
- The script runs as usual: only from a trusted folder, without your
  environment variables, under Node's permission model. Node's inspector is
  allowed only for Debug Request, on a random port on this machine. Node can
  let a debugger in under its permission model from Node.js 24.12 on; on an
  older Node, a script being debugged runs without the permission model, and
  the Debug console, the status bar and the response's warnings say so.

## Session variables

What `client.global.set` or `@capture` keeps is used by later requests as
`{{name}}`: by the next requests of a **Run All**, or when you run them one by
one, for as long as the file is open. It takes precedence over an environment
variable of the same name, and an `@name = value` line in the file takes
precedence over it. Its value is sent as it is: a `{{…}}` inside it is not
filled in. Session variables are cleared when you pick another environment or
close the file. A `{{name}}` the file sets this way (with `@capture`, or with
`client.global.set` or `request.variables.set` in an inline script or a script
file the file runs) is not underlined as unresolved. After you edit a script
file, the underlines catch up the next time the `.http` file is checked: when
you edit it or pick another environment.

`client.global.headers.set(name, value)` adds a header to the requests that
follow, and to its own request when a pre-request script sets it. A request's
own header of that name wins, a `Host` header is never set, and
`client.global.headers.clear(name)` removes one. Global headers are cleared with
the session variables.

## What a handler may do

Handlers and pre-request scripts are code that came with the folder, so they
only run from a **trusted** folder: Editora asks once per run, with **Cancel** as
the default button, and the answer is the same trust that
[secrets](/docs/http-client#secrets-and-trusted-folders) and build scripts use. In a folder you
don't trust, handlers are skipped with a warning while `@assert` and `@capture`
still run, and a request with a pre-request script is not sent. A script file
must be in a trusted folder too, and at most 1 MB.

Node.js is started without your environment variables, so a handler can't read a
token from `process.env`. On Node.js 20 or later it runs under Node's permission
model: it can't write files, start processes or use worker threads. A value the
request read from `$processEnv`, `$env` or `$dotenv` reaches the handler masked.
A script **may** make network requests. It is stopped after 10 seconds. Scripts
in a remote (SFTP) file don't run.

Scripts never see secrets: `request.environment.get` returns environment values
as written, so `{{$dotenv KEY}}` stays that text. Keep a signing key in
`http-client.private.env.json` as a plain value. A value a script sets is sent as
it is, never filled in, so a script can't make a request read `$env` or
`$dotenv`. When a request that reads a secret goes to a host built from a
script's value (or an earlier response's), the secrets prompt says the host is
chosen by an earlier response or a script.

**Settings → Web** turns scripts off, picks the Node.js to use and sets the
timeout. Left empty, scripts run on the same Node.js as Run: a project's
`.nvmrc` or `.node-version`, then the **Node.js** setting, then `node` on the
`PATH` (see [Which Node.js runs](/docs/javascript-typescript#running)). A Detected line
under **Node.js for HTTP scripts** says whether that node is there (*node: found
(/usr/bin/node)* or *node: not found*), and the script rows are greyed out while
the HTTP client or its scripts are off. The
[Doctor](/docs/doctor) shows which Node.js runs them and whether the permission
model is on.

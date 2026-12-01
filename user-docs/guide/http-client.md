---
title: HTTP client
description: Send HTTP requests from .http and .rest files, with environments, variables, and request chaining.
category: Run & debug
order: 11
---

Open a `.http` or `.rest` file and click the green ▶ next to a request to send
it. It uses the JDK's built-in HTTP client, so there's no external tool to
install. The HTTP client is **on by default**; its switch is the HTTP Client
section of **Settings → Web** (or `view.toggleHttpClient`).

The file format is JetBrains' HTTP request format, plus some syntax from the VS
Code REST Client extension (`$dotenv`, `$processEnv`, `$datetime`, `$shared`, and
`{{name.response…}}` references).

## Writing requests

Separate requests with a `###` line. A request is a method and URL followed by
headers and an optional body, separated from the headers by a blank line:

```http
### Get a user
GET https://api.example.com/users/42
Accept: application/json

### Create one
POST https://api.example.com/users
Content-Type: application/json

{ "name": "Ada" }
```

- **The request line.** The method can be any case (`get` is sent as `GET`), and
  custom methods such as `PROPFIND` or `QUERY` are sent as written. A line with
  only a URL is a `GET`. A URL without a scheme gets `http://`, and
  `GET /path` with a `Host:` header takes its host from that header. A query can
  continue on indented lines starting with `?` or `&`. `HTTP/1.1` or `HTTP/2` at
  the end of the line chooses the protocol; without it, `http://` requests use
  HTTP/1.1 and `https://` requests negotiate HTTP/2.
- **Headers.** An indented line under a header continues its value. A `Host`
  header can be set to reach a virtual host by IP.
- **Comments.** Lines starting with `#` or `//` are comments, inside a body too:
  they are not sent. To send such lines, put the body in a file and use
  `< ./file` (see [Chaining, bodies, and auth](#chaining-bodies-and-auth)).
- **A literal `{{`.** Write `\{{` to send `{{` as text (a template body, say);
  Import cURL writes every `{{` of a pasted command this way, so pasted text
  never reads your variables.
- **Not supported.** `GRAPHQL`, `WEBSOCKET` and `GRPC` requests are reported as
  not supported and not sent. JavaScript pre-request scripts (`< {% … %}`) and
  response handlers (`> {% … %}`) run: see
  [Tests and response handlers](/docs/http-client-scripts).

### Directives

Comment lines above the request line set options for that request:

| Directive | Effect |
| --- | --- |
| `# @name login` | Names the request, for [chaining](#naming-a-request) |
| `# @no-redirect` | Don't follow redirects |
| `# @no-cookie-jar` | Don't send or keep cookies |
| `# @no-auto-encoding` | Send the URL exactly as written |
| `# @no-log` | Keep the response out of the saved [history](/docs/http-client-responses#history) |
| `# @timeout 5 s` | Give up when the server is silent this long |
| `# @connection-timeout 2 s` | Give up connecting after this long |
| `# @assert status == 200` | Test the response (see [Checks without JavaScript](/docs/http-client-scripts#checks-without-javascript)) |
| `# @capture token = $.token` | Keep a value of the response as `{{token}}` |

Timeouts take `ms`, `s` or `m`; a number on its own is seconds. Without them a
connection gets 15 s, the response headers 60 s, and the whole body 5 minutes.

## Variables and environments

`{{name}}` is replaced by a variable's value, in the URL, headers, body, and
`>>` paths. Variables come from:

- **`@name = value` lines** in the file. A declaration applies to the requests
  below it; a later one with the same name takes over from there.
- **Environments**, defined in `http-client.env.json`, with secrets in
  `http-client.private.env.json` (keep that one out of Git). Editora reads them
  from the request file's folder, or the nearest folder above it, up to the open
  project's root, else the file's Git (or Mercurial, Subversion) repository root;
  outside a repository only the file's own folder counts. Pick one as described
  in [Choosing an environment](#choosing-an-environment); the list includes
  environments defined only in the private file. A `$shared` section applies
  to every environment. The private file wins
  over the public one, and a named environment wins over `$shared`. Nested
  objects are reached with dots (`{{client.host.url}}`) or indexes
  (`{{users[0].name}}`), and a value may refer to another environment value
  (not to the file's `@var` lines). The files may hold `//` comments and trailing
  commas; one that can't be read is named in the environment menu, the
  response's warnings and the editor marks.
- **Dynamic variables**: `{{$uuid}}`, `{{$timestamp}}`, `{{$isoTimestamp}}`,
  `{{$randomInt}}` (or `{{$randomInt 1 10}}`), `{{$random.integer(1, 100)}}`,
  `{{$random.float}}`, `{{$random.alphabetic(8)}}`,
  `{{$random.alphanumeric(8)}}`, `{{$random.hexadecimal(8)}}`,
  `{{$random.email}}`, and `{{$datetime iso8601}}` / `{{$localDatetime
  "DD-MM-YYYY" -1 d}}` with a format (`iso8601`, `rfc1123`, or a Day.js or Java
  pattern; in Day.js, put literal text in `[brackets]`, as an unknown letter is
  reported) and an optional offset (`y`, `M`, `w`, `d`, `h`, `m`, `s`, `ms`).
  `{{$timestamp}}`, `{{$isoTimestamp}}` and `{{$datetime}}` are in UTC wherever
  you are; `{{$localDatetime}}` uses your time zone.
- **Your system**: `{{$env.NAME}}` or `{{$processEnv.NAME}}` reads an
  environment variable, and `{{$dotenv.NAME}}` reads a `.env` file beside the
  request file (a regular file of at most 1 MB inside that folder; a link that
  leads elsewhere is not read).

A variable that can't be resolved (a typo, no environment selected, a request
the file doesn't have) is underlined as you type; hover it for the reason.
When one of the file's environments defines it, a **Use environment dev** quick
fix selects that environment: it is in the right-click menu and in the Code
Actions popup (`lsp.codeActions`), which serves a `.http` file without a
language server. With another environment selected, the reason says which
environments define the variable. If you send it anyway it goes out as an empty
value, and the response lists it under its warnings, naming those environments
too. Typing `{{` offers the variables available at that point, the dynamic
variables, the keys of the `.env` file, and `name.response.` for each request in
the file.

### Choosing an environment

The environment is chosen per `.http` file, from the moment the file opens, so
the first run of a file already goes out in it:

- **The Env pill** sits beside the Editor / Split / Preview toggle in every view
  mode: "● Env: dev", or a muted "No environment". Click it for its menu: the
  file's environments, **No environment**, any problem reading the env files,
  and **Open http-client.env.json** (and the private file, when there is one).
  In a folder without an env file, the menu says that no `http-client.env.json`
  was found beside the file.
- **The status bar** shows the same choice ("Env: dev", or "No environment") for
  the active `.http` file; click it for the same menu.
- **HTTP: Select Environment** (`http.selectEnvironment`) opens the menu from the
  keyboard, before any run too. The arrow keys and Enter pick; Escape goes back
  to the editor.

![environments.http open with the environment menu dropped from its Env pill: dev, prod and local, No environment ticked, and Open http-client.env.json and Open http-client.private.env.json](/screenshots/docs/http-environments.png "The Env pill's menu: pick an environment, or open the files that define them.")

The choice is remembered with the file's history, so it comes back when you
reopen the file. Each response records the environment it was sent in: the
response view shows it beside the time and size ("env dev"), and History keeps
it.

### Secrets and trusted folders

A request that reads `$processEnv`, `$env` or `$dotenv` (in any form: directly,
through an `@var` line or an environment value, in a header, a `<@` body file or
a multipart `<@` part) only runs from a **trusted** folder. In a folder you
haven't trusted, Editora asks first, naming the variables as written (never their
values) and the hosts the request goes to, or that a host is chosen by an earlier
response; a redirect may lead to another host. **Cancel** is the default button.
If you decline, nothing that reads a secret is sent; in a Run All, the requests
that read none still go out.
This is the same trust that lets a project's build scripts run, so a project
you've trusted is not asked again. Requests that read no secrets are never
asked about.

## Chaining, bodies, and auth

- **Request chaining** references an earlier request's response, so a login can
  feed a token into the next call. See [Naming a request](#naming-a-request).
- **Bodies** can be inline, or come from a file: `< ./body.json` sends the file
  as is, and `<@ ./body.json` (or `<@latin1 ./body.json`) fills in its
  `{{variables}}` first. The path may use variables too (`< ./fixtures/{{env}}.json`). Text bodies are encoded in the charset the
  `Content-Type` header names (UTF-8 if none).
- **Multipart** form bodies take inline parts and `< ./file` parts, and fill in
  variables in part headers and file paths. File parts are streamed from disk,
  so a large upload isn't read into memory. URLs are percent-encoded automatically, emoji and
  non-ASCII host names included. Body files and `>>` targets stay inside the
  request's folder; a symlink that leads out of it is refused.
- **Basic / Digest auth** shorthand: `Authorization: Basic user password` is
  encoded for you, and `Authorization: Digest user password` answers the
  server's challenge (MD5, SHA-256 or SHA-512-256). The password may contain
  spaces.

### Naming a request

A later request refers to an earlier one by name, as
`{{name.response.body.$.path}}`, `{{name.response.headers.Header-Name}}` or
`{{name.response.status}}`. A request gets its name in one of two ways:

- A `# @name login` comment (or `// @name login`) anywhere in the request's
  section before the request line, whether or not the `###` separator above it
  has a title.
- Its `### Title`, when the request has no `@name`. A `@name` takes precedence
  over the title.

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

Each `.http` file keeps the responses of its runs while it is open, so you can
run `Sign in` once and then run `Fetch the profile` on its own. Running the
whole file (`http.runFile`) sends the requests in order, so each one can refer
to those before it. The captured responses are cleared when you pick another
environment or close the file. A reference to a request that hasn't run, or that
failed, is listed in the response's warnings.

### Saving a response to a file

A `>>` line after a request writes the response body to a file in the request's
folder; the path can use `{{variables}}`. The two forms differ in what they do
when the file already exists:

- `>> file.json` never touches an existing file: it writes `file-1.json`, then
  `file-2.json`, and so on.
- `>>! file` replaces an existing file, but only with a complete, successful
  response. An error status, or a body that was cut short, leaves the file as it
  is. Before replacing, Editora records the previous content in
  [Local History](/docs/local-history) (*Before HTTP response*), and it leaves the file alone when the file
  is open in the editor with unsaved changes.

The response's **Notes** tab reports what happened to every target: which files
were written or replaced, and which were not and why.

## From the command line

`editora http api.http` runs a file's requests without a window, as Run All
does, and prints each response and test result, for CI and scripts. Its
options choose the environment, set variables, and write a JUnit XML report;
it exits with 1 when a request or a test fails. See
[Running .http files](/docs/cli#running-http-files).

## More on the HTTP client

- [HTTP tests & response handlers](/docs/http-client-scripts): checks without JavaScript, response handlers and pre-request scripts, debugging them, session variables, and what a handler may do.
- [Running requests & responses](/docs/http-client-responses): running one request or a file, results on the request lines, the response view, failed requests, Run All results and request history.

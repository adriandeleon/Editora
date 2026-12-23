---
title: Language servers (LSP)
description: "29 language servers: how Editora finds and installs them, workspace roots, servers on a remote host or in a container, and what to do while one works."
category: Code intelligence
order: 2
---

Editora speaks the **Language Server Protocol**, so with a server installed you
get real language smarts. LSP is **on by default**: each server starts once it
is installed, and a file whose server is missing offers to install it. In a
folder you have not trusted, servers that would run the project's build wait
(see [Servers that load a project's build](#servers-that-load-a-projects-build)).
The master switch is **Enable LSP (language servers)** in **Settings → LSP**.

This page covers finding, installing and running servers. What every server
offers is on [Navigating & reading code](/docs/lsp-navigation) and
[Changing code with a server](/docs/lsp-editing). What is particular to one language
(its server's settings, extra refactorings, project setup, running and
debugging) is on that language's page: [Java](/docs/java),
[Python](/docs/python), [JavaScript & TypeScript](/docs/javascript-typescript),
[HTML](/docs/html), [CSS & JSON](/docs/html-css-json), [XML & pom.xml](/docs/xml),
[Shell & Bash](/docs/shell), [Kotlin](/docs/kotlin), [Groovy](/docs/groovy),
[Spring Boot](/docs/spring-boot), [Scala](/docs/scala), [Clojure](/docs/clojure), [Go](/docs/go),
[Rust](/docs/rust), [C & C++](/docs/c-cpp), [C#](/docs/csharp),
[Ruby](/docs/ruby), [PHP](/docs/php), [Elixir](/docs/elixir),
[PowerShell](/docs/powershell), [Dart](/docs/dart), [Lua](/docs/lua) and
[Typst](/docs/typst#language-server). Languages whose server needs nothing
particular (YAML, TOML, Dockerfile, SQL, Terraform and Astro) are described
under [Servers without a page of their own](#servers-without-a-page-of-their-own).

## While the server works

Servers that report long-running work through the LSP progress channel (jdtls
importing and indexing a project, gopls loading packages, rust-analyzer's first
check) drive the status-bar loading bar and show what they are doing, with a
title and percentage, in the echo area. Each message starts with the name of the
server it comes from, for example `bash-language-server: …`.

Startup ends with a line that says it is done, such as
`jdtls: Loaded and ready`. It appears once the server is ready and has had no work outstanding for
a moment; for jdtls that is after the project import, not at its own earlier
"Ready". After that, background work (diagnostics after an edit, a search) is
shown only when it is still running after that moment, and work that was shown
ends with another ready line, so the last line never reads as a job left
unfinished. Work that a ready server began but never reported as done counts as
over once the server has been silent for 30 seconds, so the ready line, and the
end of the loading bar, always come. A line that repeats the one just shown is
skipped.

The status bar's **LSP** item names the server of the file in front and what it
is doing: **LSP: jdtls · starting**, **· working** while it imports or indexes,
**· not responding** when its requests time out, and nothing after the name
once it is ready. When the server was given up on (it kept crashing, failed its
requests, or refused to start) the item stays, marked, as **· stopped**. Click
it for a menu: restart that server, show its log, open Problems, Doctor, or its
settings. The loading bar follows the same server: another file's server
finishing its work does not stop it.

*LSP: Show Server Log…* (`lsp.showServerLog`) opens what a server said, the
active file's unless you pick another: what it wrote to stderr, every log
message it sent (the Info ones too, which the Application Log leaves out) and
its notices. A server that crashed or was stopped keeps its last log until
another one of the same kind ends.

External file changes are forwarded to the running servers, so a server's
project model stays current after a `git checkout`, a branch switch, a CLI build
or an edit in an external editor. In a window without a project, and for a
server whose folder is outside the project, Editora watches the server's folder
itself (hidden folders, `node_modules`, `__pycache__` and virtual environments
aside), so a module created by `git` or a terminal resolves without a restart.
A server that dies mid-session (a crash, an
OOM-kill, a failed handshake) is announced in the status bar, has its stale
diagnostics cleared, and is restarted for the affected files, with a cap so a
server that keeps crashing is not relaunched forever.

A server that *answers* a request with an internal error is not mistaken for
one with nothing to say. The error is logged with the server's own detail, and
the first failure of each request kind is announced in the status bar, such as
`lemminx-maven: internal error on hover — see the log`. Hover then says
*Hover failed: …* with the reason instead of "No documentation at the caret".
Three internal errors in a row with no good answer between them stop the
server for that project only: the same server on another project keeps
running. The status bar says so, Doctor shows the server as a warning with the
reason, and *LSP: Restart Server…* (`lsp.restartServer`) tries it again. An answer that only says the request's position is out of date (which a
fast edit can cause) or that the server lacks the feature is announced, but
never stops the server.

A server that sends an error message of its own, such as rust-analyzer's
*Failed to load workspace*, shows it as an error and keeps it in the Message
Log, rather than as a status line the next one replaces.

A Java debug session runs inside the Java language server. *Restart Language
Servers* asks before it ends one, and a restart Editora would make on its own
(after installing Lombok, when the debugger's bundle changes, when you trust
the folder or change the server's command) waits until the debug session ends.
Revoking a folder's trust stops the server at once.

## Servers are auto-detected, never bundled

Editora doesn't ship language servers. It looks for each one on your `PATH` (a
Settings field can override the command per server) and uses it if present.
Twenty-nine servers are supported:

- **Java** (`jdtls`), **TypeScript / JavaScript** (`typescript-language-server`),
  **Python** (`pyright-langserver`), **Go** (`gopls`), **Rust**
  (`rust-analyzer`), **C / C++** (`clangd`), **C#** (`csharp-ls`)
- **Ruby** (`ruby-lsp`), **PHP** (`phpactor`), **Kotlin**
  (JetBrains' Kotlin LSP, `kotlin-lsp`), **Groovy** (`gls`, from gvy), **Clojure** (`clojure-lsp`),
  **Scala** (Metals), **Lua** (`lua-language-server`), **Elixir** (ElixirLS, `elixir-ls`),
  **PowerShell** ([PowerShell Editor Services](/docs/powershell#language-server), on `pwsh`),
  **Dart** ([Dart's analysis server](/docs/dart#language-server), `dart language-server`)
- **Astro** (`astro-ls`), **HTML** (`vscode-html-language-server`), **CSS**
  (`vscode-css-language-server`), **JSON** (`vscode-json-language-server`),
  **YAML** (`yaml-language-server`), **XML** (`lemminx`), **Bash**
  (`bash-language-server`), **Dockerfile** (`docker-langserver`), **SQL**
  (`sqls`), **Terraform** (`terraform-ls`), **TOML** (`taplo`), **Typst**
  (`tinymist`)

The HTML, CSS and JSON servers come from one npm package,
**vscode-langservers-extracted** (the servers taken out of VS Code), so one
install gives all three; see [CSS & JSON](/docs/html-css-json#language-servers)
and [Installing it](/docs/html-language-server#installing-it) on the HTML page.

There is also a **Maven-aware `pom.xml` server** (JVM lemminx plus the
lemminx-maven extension), shown as **lemminx-maven** in Settings, Doctor and
the status bar where the XML server is **lemminx**. A `pom.xml` in a trusted
folder gets dependency, plugin and GAV completion from it while every other XML
file keeps the fast native lemminx; see
[pom.xml and the Maven server](/docs/xml#pomxml-and-the-maven-server).

### Servers without a page of their own

These servers need nothing beyond what this page describes. Each has a card in
**Settings → LSP** with its command, and an **Install…** button:

| Language | Server | Files | Installed with |
| --- | --- | --- | --- |
| YAML | `yaml-language-server` | `.yaml`, `.yml` | npm |
| TOML | `taplo` | `.toml`, such as `Cargo.toml` and `pyproject.toml` | npm |
| Dockerfile | `docker-langserver` | `Dockerfile` and `Containerfile`, also with a suffix such as `Dockerfile.dev` | npm |
| SQL | `sqls` | `.sql` | `go install` (needs Go) |
| Terraform | `terraform-ls` | `.tf`, `.tfvars`, `.hcl` | a downloaded release |
| Astro | `astro-ls` | `.astro` | npm, with a TypeScript SDK (see [One-click install](#one-click-install)) |

They give what the server offers: diagnostics, completion, hover, the outline
and, where the server formats, Format Document. The grammars that colour these
files are listed under [Supported languages](/docs/languages#supported-languages).

**Settings → LSP** shows one language's servers at a time: pick it in
**Language**. A search in Settings ignores the pick and shows every language
with a match. Each server has a card there: its enable switch, its
command field with **Browse…**, and a **Detected** line such as *jdtls: found
(/usr/bin/jdtls)* or *rust-analyzer: not found*, with an **Install…** button
while it is missing. A command left blank uses the program on your `PATH`. While
**Enable LSP (language servers)** is off, the cards are greyed and a note says to
turn it on. The switches for inlay hints, code lenses and the other server
features are in the **Language server features** card on Settings → Code
Completion; the LSP page links there.
[Doctor](/docs/doctor) reports the same detection for every
enabled server in one place.

### Language servers of your own

A language Editora has no server for can have one of yours: any program that
speaks the Language Server Protocol over standard input and output. Run
**LSP: Edit Language Servers** (`lsp.editCustomServers`); it opens
`language-servers.json` in the [config folder](/docs/configuration#config-directory),
written with a commented example the first time:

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

- `command` is the program and its arguments, one string each. A bare name is
  looked for on your `PATH`.
- `languages` are editor language ids: one of Editora's (the name in the status
  bar) or one of [yours](/docs/languages#languages-of-your-own). A language one
  of Editora's servers serves stays with it; to run another program for it,
  change that server's command in Settings → LSP.
- `rootMarkers` are the files that mark a project's root: the nearest folder
  above a file that has one is the server's workspace. Without them it is the
  repository (`.git`).
- `initializationOptions` is sent when the server starts. `settings` answers
  the server's `workspace/configuration` requests by section (`zls`, or
  `zls.enable_snippets`), and is sent as `workspace/didChangeConfiguration`.
- `"enabled": false` keeps a server in the file without starting it.

Saving the file in Editora starts the servers it adds and stops the ones it
takes out. Settings → LSP lists your servers at the top of the page, with
**Edit…** to open the file, and [Doctor](/docs/doctor) checks each one as it
checks Editora's own: whether its program is found, and whether it keeps
failing. Its **Settings…** opens `language-servers.json`. A server of yours gets what Editora gives every server: diagnostics
in Problems, completion, hover, Go to Definition, references, rename, code
actions, formatting and the rest, as far as the server offers them. It runs on a
[remote host](#language-servers-on-a-remote-host) or in a container too, with
the same command there. The file is the config folder's own; a project cannot
add servers.

A [plugin](/docs/plugins#languages-and-language-servers) can bring a server in
the same form, and it runs as yours do: only while LSP is on, through the same
Doctor checks, listed in Settings → LSP and Doctor with the plugin's name. A
server of yours wins over a plugin's: one with the same `id` replaces it (so
`{"id": "<its id>", "command": ["x"], "languages": ["x"], "enabled": false}`
switches it off without switching off the plugin), and a language your server
serves stays with yours. A plugin's server never takes a language one of
Editora's servers serves.

### Per-project overrides

A project can commit a `.editora/settings.json` naming **which server to run for
a language and whether to run it**, which overrides your global preference for
anyone who opens that project. It can also set the
[Bash server's options](/docs/shell#bash-server-options) and the
[HTML server's](/docs/html-language-server#settings--lsp--html). This covers one repository needing a
JDK 17 server and another a JDK 25 one, where nobody has to remember to flip a
setting when switching between them. The same file can also set indentation,
rulers, build commands and debugger programs; see
[projects](/docs/workspace#settings-a-project-can-commit) and the full list in
[Configuration](/docs/configuration#inside-a-project).

Because those commands are programs that run on your machine, they apply only
to a **trusted folder**. In an untrusted folder the project's server commands
(and any attempt to re-enable a server you switched off) are ignored until you
run *Project: Trust This Project's Settings* (`lsp.trustProjectSettings`).

Settings → LSP shows your own commands. When the project in the window
overrides a server, that server's card says so: which command the project runs,
which one it asks to run until you trust it, or that it turns the server on or
off.

A remote project's `.editora/settings.json` is not read; set a server's command
for a host in Settings → Remote instead (see
[Language servers on a remote host](#language-servers-on-a-remote-host)).

### Servers that load a project's build

Some servers run the project's own code just to load it: a Gradle build's
scripts, Maven build extensions, Rust build scripts and proc macros, a
`Gemfile` and Ruby LSP add-ons, MSBuild projects, Leiningen, a project's own
npm packages, Terraform providers, a Composer autoloader. In a folder you have
not [trusted](/docs/trusted-folders), Editora holds that back:

| Server | In an untrusted folder |
| --- | --- |
| Java (jdtls) | Starts without the Maven or Gradle build. Syntax checks, the JDK's types and navigation within the file still work. |
| Kotlin | Waits when the folder has a `pom.xml`, `build.gradle(.kts)` or `settings.gradle(.kts)`. |
| Groovy | Waits when the folder, or a folder one level down, has a Gradle or Maven build (or its wrapper) or a `.bsp` folder, or a parent folder has a `settings.gradle(.kts)`: the server resolves the build's dependencies when it starts. |
| Spring Boot | Not used: a Spring Boot `application.properties` or `.yml` stays on its plain language's server. The server builds the project's Maven model, or its Gradle model, which runs the build scripts. |
| Scala (Metals) | Waits when the folder has a `build.sbt`, `build.sc`, `build.mill`, `build.mill.yaml` or `project.scala`, or a `.bsp` or `.bloop` folder. |
| Rust (rust-analyzer) | Waits when the folder or any folder one level down (dot folders and `build/` included) has a `Cargo.toml` or `rust-project.json`, or a parent folder has one. |
| Ruby (Ruby LSP) | Always waits: the server loads every Ruby LSP add-on (`ruby_lsp/**/addon.rb`) anywhere in the folder, and runs Bundler on a `Gemfile` here or in a parent folder. |
| C# (csharp-ls) | Waits when the folder, or a folder up to two levels down, has a solution, a project file or `Directory.Build.props`/`.targets`, or a parent folder has `Directory.Build.props`/`.targets`. |
| Clojure (clojure-lsp) | Waits when the folder has a `project.clj`, `build.boot`, `shadow-cljs.edn` or `.lsp/config.edn` (which can name the classpath command). A `deps.edn` or `bb.edn` is read as data and does not hold it back. |
| Dart (analysis server) | Waits when the folder or a parent folder has an `analysis_options.yaml`, which can name analyzer plugins that the server runs. |
| Elixir (ElixirLS) | Waits when the folder has a `mix.exs`: the server compiles the Mix project, and `mix.exs` is Elixir code. |
| Astro (astro-ls) | Waits when the folder or a parent folder has a `node_modules`: the server loads the project's framework packages and Prettier from it. |
| Terraform (terraform-ls) | Waits when a module up to three levels down has a `.terraform` folder: the server starts the providers installed there for their schemas. |
| PHP (Phpactor) | Waits when the folder has a `vendor/autoload.php`, `.phpactor.json` or `.phpactor.yml`: the server loads the Composer autoloader, and its config can turn on tools from `vendor/bin`. |

A folder too big to finish searching (over 400 folders) is taken to have a
build, so the server waits rather than start on a folder not fully looked at.

A file of one of these languages says so, with **Trust Folder** and **Not
now**. The button trusts the folder at once; **What does trusting allow?**
beside the message lists everything trust lets the folder run, and asks there.
**Workspace: Trust This Folder** asks the same question. Until then the status
bar says the server runs without the project's build (syntax checks only).
Trusting restarts the server with the build; removing the trust in Settings → Advanced →
Trusted folders stops it again. A loose file with no build next to it starts its
server as usual. Other servers, Pyright among them, are not held back.

## One-click install

If a server isn't installed, Editora can fetch it for you. Every server but
two is covered through one of the channels below, picked per server. The two
exceptions come with something you install yourself: **Dart**'s analysis server
is part of the Dart SDK (and so of Flutter's), and **PowerShell**'s server,
PowerShell Editor Services, comes from VS Code's PowerShell extension or its
release zip (see [Installing PSES](/docs/powershell#installing-pses)). The
channels:

- **npm** packages (Astro, Bash, YAML, Dockerfile, TOML, Python/Pyright),
  needing Node.
- **Pinned npm packages** for TypeScript / JavaScript, typescript-language-server
  5.3.0 and TypeScript 5.9.3, installed with npm into Editora's own folder
  rather than globally (see [TypeScript and JavaScript](/docs/javascript-typescript#language-server)).
  They need Node.
- A **pinned npm package** for HTML, CSS and JSON, vscode-langservers-extracted
  4.10.0, installed with npm into Editora's own folder rather than globally
  (see [Installing it](/docs/html-language-server#installing-it)). It needs Node.
- **Toolchain** installs that use the language's own package manager (Go, Ruby,
  C#, Rust, PHP, and SQL, whose `sqls` installs with `go install`), which run
  only when that toolchain is already on your `PATH`.
- **Binary** releases downloaded per OS/architecture (clangd, terraform-ls,
  Lua, and tinymist for Typst), each checked against the SHA-256 its publisher
  lists (GitHub's release digest, or HashiCorp's `SHA256SUMS`) and extracted
  into your config folder. A download that does not match is not installed.
- **ElixirLS**, the Elixir server and debugger in one, from its pinned 0.31.1
  release zip checked against its SHA-256 (**Install…** on the Elixir card of
  **Settings → Debugging**). Its first start compiles it with your Elixir,
  which takes a minute or two. It compiles your Mix project too, so it waits
  until you trust the folder.
- A **pinned native binary** for lemminx, the XML server, from one vscode-xml
  release, with both the zip and the program checked against the release's
  SHA-256 (see [Installing lemminx](/docs/xml#installing-lemminx)).
- A **pinned release** for the Java server, Eclipse JDT LS (the version is
  under [The Java server and your project](/docs/java#language-server)),
  checked against its pinned SHA-256 and unpacked into your config folder. A server installed earlier keeps its version until
  you install it again.
- A **pinned distribution** for the Kotlin server, checked against its published
  checksum. It is about 370 MB to download and about 1.2 GB once installed,
  because it brings its own Java runtime, so Editora asks before it starts.
- A **JVM zip with its dependencies** for the Maven-aware `pom.xml` server, which
  needs a JDK, plus three jars from Maven Central that the zip leaves out, each
  checked against its published checksum. The server is started and asked one
  request before the install is kept.
- A **single jar** for the Groovy server (`gls`, from gvy), pinned to one release and checked
  against its published checksum. It runs on the JDK chosen for builds and runs
  (Java 17 or later).
- A **pinned native binary** for clojure-lsp, one per OS and architecture, each
  checked against its SHA-256 before it is unpacked. It needs no JVM.
- **Coursier** for Metals, the Scala server, which is published only as Maven
  artifacts: Editora downloads coursier's launcher (pinned, and checked against
  its published checksum), which fetches Metals' jars into your config folder.
  It runs on the JDK chosen for builds and runs (Java 17 or later).

There are three entry points: an **Install…** button per server in **Settings → LSP**, an
in-editor **banner** when you open a file whose server is missing (turn the nudge
off with `view.toggleInstallPrompts`; its **Not now** lasts for every file of
that kind in the window), and the **Install: Language Server…**
picker (`install.languageServer`). After installing, the server is auto-detected
and activates without a restart. Editora never installs the underlying runtimes
(Node, Python, Go, …); if one is missing it tells you which to install first.

A server Editora cannot install (Dart's, PowerShell's, or one of your own in
`language-servers.json`) gets a banner too when it is switched on but not
found: it names the program Editora looked for, and its button opens where that
command is set (the server's card in Settings → LSP, or `language-servers.json`
for one of yours). **Not now** works as it does for Install.

**LSP: Toggle Server…** and **LSP: Set Server Command…** list every server by
name, yours last; picking one of yours opens `language-servers.json`, where its
switch and command live. A command you set there that is neither on your
`PATH` nor an executable file is still saved (it may be meant for a remote
host), and the status bar warns that the server may not start.

The Bash server lints with ShellCheck and formats with shfmt, which it does not
install itself. Editora installs those two separately; see
[ShellCheck and shfmt](/docs/shell#shellcheck-and-shfmt).

Installing over an existing version is safe to retry. A downloaded server is
unpacked beside the installed one and replaces it only once it is complete and
is the expected tool, so a failed or interrupted install leaves the working
version in place.

For Astro, startup also locates the TypeScript SDK required by `astro-ls`,
whether it is hoisted in the workspace or Editora's own TypeScript 5.9.3, the
same copy the [TypeScript / JavaScript server](/docs/javascript-typescript#language-server)
uses. A TypeScript SDK inside the project is loaded only from a trusted
folder; otherwise Editora uses its own or the one beside the server, or does
not start the server until you trust the folder. The trust prompt lists the SDK when the folder has an
`astro.config.*` or an `.astro` file is open.

## Workspace roots and lifetime

A server runs once per workspace root. The root is the active project, else the
nearest build marker (`pom.xml`, `package.json`, `go.mod`, `Cargo.toml`, and so
on), else the file's directory. Files of the same language in one project share a
single server. Python looks for its own markers first, and a Python sub-project
inside a project gets a server of its own; see
[Python sub-projects](/docs/python#python-sub-projects).
An HTML page with no project, and no `package.json` or `.git` above it (one in
your home folder or above it does not count), is rooted at its site root, by
the one rule HTML Live Preview uses too: the nearest folder with an
`index.html`, then on up while the folder above holds one too, never into your
home folder, Downloads, Desktop, Documents or a temporary folder. So the whole
static site shares one server, its `/css/…` links resolve, and Ctrl-click and
the browser agree. A page with a `package.json` or `.git` above it is rooted
there instead, while the preview still serves its site root, so the two agree
only when that folder is the site root (see
[What is served](/docs/html-live-preview#what-is-served)). Go to Definition on a `/…` link
and the markup checks use the server's root for a page outside the project
even when no server is running.

A file directly in your home folder, the temporary-files folder or at the top of
a drive (`~/.bashrc`, `/tmp/x.sh`) has that whole folder as its root. Editora
tells the Bash server not to scan such a folder for other scripts, so opening
one loose file does not walk your whole home folder. The file itself still gets
diagnostics, completion and navigation.

**One server process can serve several roots.** A server that takes workspace
folders as they come and go (Pyright, gopls, rust-analyzer, yaml-language-server
and others that say so when they start) gets a second root of the same window
as one more workspace folder instead of a second process: a second Python
sub-project, or a Go file from another repository. Each root keeps its own
settings, such as a Python sub-project's own `.venv`, and its diagnostics and Go
to Definition work as before. A Python root inside another one, such as a
sub-project in its project, does not share that one's Pyright, which would check
its files with the wrong interpreter. A root leaves the server's workspace three minutes after its
last file closes, and comes back when you open one again. The Java, XML, Maven,
HTML, Bash, TypeScript and Astro servers, which start with settings taken from
their root, still run once per root, as does a server that does not take
workspace folders (typescript-language-server), and every server of a project on
a remote host, in a container or in WSL. A server that loads a project's build
(rust-analyzer, for one) adds a root only when both are trusted folders, and
revoking a joined root's trust restarts it. Start Editora with
`-Deditora.lsp.multiRoot=false` to run one server per root again.

Servers start **per tab, as you visit it**, rather than all at once while a
session restores, and they **shut down when their last file closes**, after a
three-minute grace period so reopening a file keeps the server warm. A question
an agent asks a project's server with no file open (its problems, references,
symbols, a definition or a hover) counts as use: the server stops three minutes
after its last file closed and its last question was asked, whichever is later.

**The big servers take turns.** jdtls (Java), the Kotlin server and Metals
(Scala) take a gigabyte or two each, and indexing a large project keeps several
cores busy for a minute. pyright (Python) joins them on a large project (2,000
Python files or more): searching the whole project (Go to Symbol in Workspace,
Find References, an agent's symbol search) makes it read every file, and it
then holds 1.5–4 GB. However many windows and agent worktrees you have
open, Editora runs at most one to six of them at once, by your computer's
memory (one at 8 GB, two at 16 GB, five at 32 GB, six at 64 GB or more), and
lets at most one to three index a project from scratch at once (more with 32 GB
and 8 cores). A server over the limit waits, and the status bar says so
("jdtls: Java is waiting for a free slot"); it starts when another one stops.
A server whose files are all closed, and that no agent has asked anything in
the last three minutes, is stopped at once to make room, instead of after its
grace period. A Java project opened before starts again from its
saved index in a few seconds and does not wait for another project's indexing.
A TypeScript server given more memory than Node's default (see
[JavaScript & TypeScript](/docs/javascript-typescript#language-server)) counts
too on a large project (2,000 TypeScript and JavaScript files or more), weighted
by its memory. Other servers (TypeScript on its default memory or on a smaller
project, XML, …), and pyright on a smaller project, never wait.
pyright and TypeScript never wait for another project's indexing, only for a
slot.

**Two windows on one project share its language servers.** The second window
joins the servers the first one runs, so a Java project isn't imported twice and
the second window costs no extra memory (a jdtls takes about 1.5 GB). The same
goes for every server that runs on this computer (pyright, gopls,
rust-analyzer, …); a remote project's servers belong to its window. Both windows
show its diagnostics; a window that opens while jdtls is still importing the
project waits for it to finish before it says the project is ready. A question
the server asks, such as which class to import,
goes to the window you are working in. Closing one window leaves the server to
the other, and it stops when the last window closes. Restarting it in either
window restarts it for both, and the other window reopens its files on the new
server. The Spring Boot server is shared between windows the same way.

*LSP: Restart Server…* (`lsp.restartServer`) restarts one server, the active
file's unless you pick another, and leaves every other server running. *LSP:
Restart Language Servers* (`lsp.restartServers`) restarts every server in the
window, on every project. Either asks first when a Java debug session is running
inside the Java server, since restarting it ends that session. Projects on a remote host, in a container or in
WSL still get one server per window.

jdtls keeps an index for every Java folder you have opened, under
`jdtls-workspaces` in your config folder: about 40 MB each, and often far more.
**LSP: Clear Java Index Caches** (`lsp.clearJavaIndexCaches`) deletes every
index that no running server is using and reports the space it freed; the ones
in use are kept and counted. jdtls rebuilds a project's index the next time the
project opens. It works with LSP turned off too.

The indexes of the JDK and of your libraries are kept once for all projects, in
`jdtls-shared-index` next to `jdtls-workspaces`, so each further project or
worktree adds only its own sources. The command clears that folder too, but only
when no Java server is running, in this window or any other Editora; otherwise
it keeps it and counts it with the ones in use.

A Java file without a `.java` name (an extension-less `java --source 25`
shebang script, or a file set to Java in the status bar) is shown to jdtls as a
temporary `.java` copy, since jdtls works only on files named `.java`. It gets
completion, hover, the outline and syntax errors, and an import a completion
adds goes below the `#!` line. The copy sits outside any project, so type
errors are not reported. A script in a remote folder is not given a copy.

## Language servers on a remote host

A file in a [remote folder](/docs/remote) is served by a language server running
on its host, once that host
[may run commands](/docs/remote#allowing-a-host-to-run-commands): completion,
hover, diagnostics, go to definition, rename and the rest work as for a local
file. The server is the one the host's `PATH` finds. To use another, add a
`server = command` line for that host under **Language servers** in Settings →
Remote, for example `python = basedpyright-langserver --stdio`. A command set in
Settings → LSP is used on the host only when it is a bare program name rather
than a path on this machine.

- All files on the project's host share the project's server, including a file
  outside the project folder, such as a library source reached by Go to
  Definition.
- Renames and other cross-file edits create, move and delete files on the host.
- **`pom.xml`** uses the host's plain XML server, unless a `maven-pom = command`
  line for the host, or a bare program name set in Settings → LSP, names a
  Maven server there. Editora's own copy, which runs from a folder on this
  machine, is never sent to the host. The same holds in a container or WSL.
- **Python**: Pyright on the host is told the project's virtual environment as
  the host names it, found there the way [Run](/docs/run-debug) finds it, else
  the host's own `python` tool. The status-bar item names it, for example
  `python (.venv)`, without running it on this machine. If the connection
  drops, the host's own `python3` is used.
- **Java** works too: jdtls runs on the host with the host's JDKs and keeps its
  index in `~/.cache/editora` there.
  *LSP: Clear Java Index Caches* clears only the indexes on this machine.
- Files changed on the host, by `git pull` in a terminal for example, reach the
  server when the Editora window comes back to the front, and every minute while
  it stays there. Each check lists up to 300 folders and 5,000 files, and skips
  virtual environments.
- Losing the connection stops the host's servers without reporting a crash, and
  reconnecting starts them again.
- The Astro server does not run on a host yet.

## Language servers in a container or WSL

A project whose tools [run in a container](/docs/remote#tools-in-a-container)
or, on Windows, [in a WSL distribution](/docs/remote#tools-in-wsl-windows) has
its language servers run there, each the one the container's or distribution's
`PATH` finds, and told about the files by the names they have inside. A command
set in Settings → LSP is used there only when it is a bare program name.

- When the project's tools move into a container or back out, a server started
  on the other side is stopped and its files reopen on the right one.
- **Java**: jdtls runs inside with the JDKs found there, and keeps its index in
  `~/.cache/editora` inside, so it is kept across restarts of Editora for as long
  as the container lasts. *LSP: Clear Java Index Caches* clears only the indexes
  on this machine.
- **Python**: Pyright inside is told the project's virtual environment by the
  name it has inside, as on a remote host.
- Files changed inside reach the server the same way as on a remote host: when
  the window comes back to the front, and every minute while it stays there.
- The Astro server does not run in a container or distribution yet.

## Finding the server's binary

A GUI-launched app inherits a stripped `PATH` that often misses Homebrew, npm,
and version-manager directories. Editora rebuilds the `PATH` from your login
shell plus the usual install locations before launching a server, which recovers
things like nvm's per-version `node` bin. If a server still isn't found, set its
absolute path in Settings. See [Troubleshooting](/docs/troubleshooting#external-tools-arent-found)
for details.

## Notes and limits

A file reaches its server once it has loaded, with its whole text in the one
open message. The server never sees it empty first, so an XML file shows no
passing "Premature end of file" error while it opens. The indentation the server is
told, which quick fixes and generated files follow, is read from the file and
kept up to date as you edit. Document sync is **incremental** for servers that
accept it (most of them), with a periodic full resync as a divergence safety net, and semantic highlighting
transfers only what changed on servers that support token deltas. Diagnostics for
files that aren't open are dropped by default, to keep the Problems window
focused on what you're editing, and the whole-project selector above lifts that
when you want it. Java can [organize imports and format on
save](/docs/java#java-only-assists), JavaScript and TypeScript have their own
[actions on save](/docs/javascript-typescript#actions-on-save), and Python can
[format on save](/docs/python#formatting-python) with Ruff or Black; every other
language whose server formats can
[format on save with the language server](/docs/lsp-editing#format-on-save).

The protocol library is **LSP 3.18 / DAP 1.70**. Two fields it widened affect
Editora. A diagnostic's message may be markup rather than plain text;
the markup's text is used, so a squiggle always carries its explanation. A
document edit may be a **snippet** edit carrying `${1:name}` placeholders.
Editora **refuses** one rather than applying it, since inserting it as plain
text would write the placeholder markup into your file. That is the same
all-or-nothing rule that already covers file creates and deletes, and in
practice no server sends one, because Editora does not advertise the
capability.

## What the servers do

- [Navigating & reading code](/docs/lsp-navigation): go to definition, references, symbols, call and type hierarchy, hover, signature help, inlay hints, code lenses and diagnostics from a language server.
- [Changing code with a server](/docs/lsp-editing): code actions, quick fixes, rename with a preview, Java refactorings, formatting, and the server's folding and selection ranges.

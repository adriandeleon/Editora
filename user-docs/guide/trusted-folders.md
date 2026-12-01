---
title: "Trusted folders"
description: "What Editora asks before it runs a folder's own code: builds, language servers that load a project's build, and schemas it fetches."
category: Workspace
order: 4
---

Part of [Projects, windows & files](/docs/workspace).

Opening a folder does not run code that came with it. Several features would, so
each waits until you trust the folder. Trust is one list, shared by all of them:

| Trusting a folder lets… | Until then |
| --- | --- |
| A [Maven or Gradle build](#builds) run (wrapper or not), including the build before Run and Debug | The first build asks; declining runs no build |
| The project's [committed settings](/docs/workspace#settings-a-project-can-commit) (`.editora/settings.json`) apply, including language-server commands, build commands and debugger paths | Your own settings apply |
| Language servers [load the project's build](/docs/lsp#servers-that-load-a-projects-build) or its own packages (Java, Kotlin, Groovy, Scala, Rust, Ruby, C#, Clojure, Dart, Elixir, Astro, Terraform, PHP) | Java starts without its Maven or Gradle build; the others wait |
| The [Maven `pom.xml` server](/docs/xml#pomxml-and-the-maven-server) resolve parents, plugins and repositories | The pom is edited with the plain XML server |
| The XML server download the schemas a file names (with *Download schemas* at *Only in trusted folders*) | No schemas are fetched |
| [ESLint](/docs/javascript-typescript#eslint) load the project's configuration and plugins, and Prettier or Biome format | ESLint says once that it is not running; the *Auto* formatter uses the TypeScript server, and an explicit Prettier or Biome choice says it needs trust |
| An `.http` file's [response handlers](/docs/http-client-scripts#response-handlers) run, and read [secrets](/docs/http-client#secrets-and-trusted-folders) from the environment or `.env` | Editora asks before the first run |
| Git's [background auto-fetch](/docs/git) run (also after you fetch, pull or push there yourself) | No background fetch |
| Python use the folder's own [virtual environment](/docs/python#the-python-interpreter) (`.venv`, `venv`, …) for Pyright, the status bar, Doctor and formatting: its `python` is whatever the folder ships | Your setting or `PATH`'s Python; the status item's tooltip says the folder's environment waits for trust. An interpreter you pick yourself is used either way |

One thing is deliberately outside this: [Go](/docs/go) builds and `gopls` run
without trust, because Go's own tools never execute a module's code for a
build. Git's [filter drivers](/docs/git#what-runs-automatically) that a
repository's own `.git/config` defines (`git clone` never copies one, but an
unpacked archive can bring it) are emptied in Editora's background Git reads
until you trust the folder; your own, such as Git LFS, run as usual.

An MCP client can't trust a folder for you: every trust command is
[refused to agents](/docs/mcp#plugins-and-trust).

## Builds

A Maven or Gradle build runs code that lives in the repository rather than on
your machine: a shipped wrapper (`./mvnw`, `./gradlew`), the pom's plugins and
extensions, the files under `.mvn/`, every Gradle build script. A repository
you merely cloned and opened could execute its own code on the first build,
with your privileges, whether or not it ships a wrapper.

Editora asks first. The **first build of any kind** in a folder it hasn't
been told to trust shows what would run and waits: the wrapper, the pom's
plugin coordinates, the `.mvn/` files, the Gradle scripts, and a
`.editora/project.json` build-command override. Trust is remembered for the
folder that ships the wrapper, else the project you opened, and **inherited by
subfolders**, so a multi-module repository asks once and a module never
silently covers a script one level up. The default is always untrusted,
including when the trust file can't be read. The same question fronts
Gradle's *Load all tasks…*, the build before Run and Debug, and Maven's
classpath fallback.

![The Build in the folder java? dialog: a build in this folder runs code the folder supplies itself, the pom.xml plugins it would run listed by coordinate, a warning that a build can read, change or delete your files, the folder's path, and Cancel and Trust folder and run buttons](/screenshots/docs/trust-folder.png "Before the first build in a folder, Editora lists what would run and asks.")

Declining means **no build** runs at all. Editora does not fall back to the
`mvn` or `gradle` on your `PATH`, because that would not be safer: a hostile `pom.xml` or
`build.gradle` executes code through those too, since build plugins and Gradle
scripts run in-process.

Only Maven and Gradle builds ask. Every other build tool (npm, Cargo, Go) launches
your own toolchain, and Run and Debug always invoke a `PATH` interpreter, so
none of them prompt. The other gated features in the table above don't prompt
either: each offers **Trust Folder** where it applies.

## Language servers and schemas

The same trust covers language servers that run a project's build to load it:
in an untrusted folder, Java's jdtls starts without its Maven or Gradle build,
and the Kotlin, Scala, Rust, Ruby, C# and Clojure servers wait. See
[Servers that load a project's build](/docs/lsp#servers-that-load-a-projects-build).

It also covers two XML features. The
[Maven `pom.xml` server](/docs/xml#pomxml-and-the-maven-server) resolves the
parents, plugins and repositories a pom names and can run their code, so a
`pom.xml` in an untrusted folder is edited with the plain XML server until you
trust it. With [Download schemas](/docs/xml#xml-settings) left at *Only in
trusted folders*, the XML server fetches the schemas a file names only in a
trusted folder. In each of these cases the file offers **Trust Folder**, and
**Workspace: Trust This Folder** in the palette trusts the active file's folder:
the open project when the file is in it, else a pom's own Maven project. It
asks first, with Cancel as the default, and covers builds too. Revoking the
folder turns them off again.

Review or revoke trust in **Settings → Advanced → Trusted folders**, with the
**Revoke** button in the Maven or Gradle window's header (which shows
*Trusted* or *Not trusted yet*), or from the palette with
`workspace.manageTrust` and `workspace.revokeTrust`. Revoking a folder that is
still covered by a trusted parent tells you so, rather than claiming a revoke
that the parent would override. The list's **Remove All** asks first and names how many
folders lose their trust.

A folder on a [remote host](/docs/remote) is trusted on its own: trusting
`/srv/app` on a server does not trust a local `/srv/app`, or the other way round.

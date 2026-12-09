---
title: "Spring Boot"
description: "Completion, hover and checks for a Spring Boot project's application.properties and application.yml, and its beans and request mappings in Java files, from Spring's own language server."
category: Languages
order: 23
---

In a Spring Boot project, `application.properties` and `application.yml` know
Spring Boot's configuration keys, and the Java files know the project's beans
and request mappings. You get completion as you type a key, the
key's type, default and description on hover, and a report of keys and values
that are wrong. The help comes from the Spring Boot language server in Spring
Tools, the same server that VS Code and Eclipse use. It reads the configuration
metadata of every library on the project's classpath, so it knows that
library's keys too.

The rest of a Spring Boot project is Java, Maven and Gradle: see [Java](/docs/java)
for its language server, running and debugging (*Debug via Build Tool* runs
`spring-boot:run` or `bootRun`), and [Maven](/docs/maven) and
[Build tools](/docs/build-tools) for the build.

## Creating a Spring Boot project

**File → New Project → New Spring Boot Project…** (or **Spring Boot: New
Project…** in the command palette, or **New → Spring Boot Project…** on a folder
in the project tree) makes a new project with
[Spring Initializr](https://start.spring.io), the service behind Spring's own
project generator. The form asks for:

- the project's name, the folder it goes in, its group and its package
  (filled in from the group and the name until you change it). The folder
  starts beside the window's project, not inside it; a folder inside a project
  is allowed, and the form says so;
- the build (Maven, or Gradle with the Groovy or Kotlin DSL), the language,
  the Spring Boot version, the Java version, the packaging (jar or war) and the
  configuration format (`.properties` or YAML), each starting on what
  start.spring.io suggests;
- the starters, grouped by category, each with its description: type to
  search them by name, id, group or description. <kbd>Enter</kbd> in the
  search picks the first match (it is highlighted), and <kbd>Down</kbd> moves
  into the list, where <kbd>Space</kbd> or <kbd>Enter</kbd> picks the row.
  What you picked shows as chips above the list: click a chip's ×, or press
  <kbd>Enter</kbd> on it, to take it out. A starter that does not work with the
  Spring Boot version chosen is not listed, and one you picked is dropped when
  you change to a version it does not support: the form names what it
  dropped.

**Create** (or <kbd>Ctrl</kbd>+<kbd>Enter</kbd>, <kbd>Cmd</kbd>+<kbd>Enter</kbd>
on macOS) downloads the project from start.spring.io, unpacks it into the
folder and opens it in its own window. The form stays open while it downloads;
if that fails, the reason shows in the form and everything you chose is still
there to try again. A Java project opens on its application
class, with a **Spring Boot** run configuration that builds the project with
its own Maven or Gradle wrapper first. A Kotlin or Groovy project opens on its
build file, with no run configuration, and the status bar says how to run it:
with **Debug via Build Tool** (`spring-boot:run` or `bootRun`). **Create** stays disabled while the folder
holds something, and never replaces a file or folder that appears there in the
meantime.

What you choose is sent to start.spring.io, which makes the project; the form
says so. Without a connection to start.spring.io the command says it cannot
reach it and opens nothing. For a project from a Maven archetype instead, use
**File → New Project → New Maven Project…** (see [Maven](/docs/maven)).

### Adding starters to a project

**Spring Boot: Add Starters…** in the command palette (or **Add Starters…** in
the Spring Boot tool window) adds starters to the project you are in, like
IntelliJ IDEA's *Edit Starters*:

1. It finds the project's `pom.xml`, `build.gradle` or `build.gradle.kts` (the
   nearest one above the active file, in a project that uses Spring Boot) and
   opens it.
2. It asks Spring Initializr for the starters of the project's Spring Boot
   version, read from the build: the `spring-boot-starter-parent` or
   `spring-boot-dependencies` version in a pom, or the
   `org.springframework.boot` plugin's version in a Gradle build. When the
   build file does not name it, the version comes from what the build
   inherits: a module's parent poms (and their properties), or a Gradle
   subproject's root build, `settings.gradle`'s `pluginManagement`, the
   version catalog (`gradle/libs.versions.toml`) or `gradle.properties`. The
   form names the file it was read from. When nothing names it (a company
   parent pom from a repository), Editora asks you for the version rather
   than use Initializr's newest one, whose starters may not exist in your
   build's Spring Boot.
3. The picker is New Spring Boot Project's: starters grouped by category with
   their descriptions, a search where **Enter** picks the highlighted match and
   **Down** goes into the list, and your picks shown as chips. Starters the
   build has already, including those a Gradle build names through its version
   catalog (`libs.spring.boot.starter.web`), are ticked and marked *in the
   build*. Pick the ones to add and choose **Review Changes**.
4. The change opens as a diff: each starter written as Initializr writes it
   (scope, `optional` for an annotation processor such as Lombok, the
   version when Spring Boot does not manage it), with the BOM it needs (a
   `dependencyManagement` import in a pom, a `mavenBom` in Gradle, or a
   `platform` dependency when the build does not apply Spring's
   dependency-management plugin) and any repository it is published to. An
   annotation processor also goes in a pom's `annotationProcessorPaths`,
   since JDK 23 runs no processor that is only on the class path: added to
   the paths the pom has, or, in a pom with none, to `maven-compiler-plugin`
   as Initializr writes it, with the processors Initializr knows that the
   build has already (with paths set, Maven runs only the processors listed
   there; the diff says so). The rest of the build is left as you wrote it.
5. Accept it and the change goes into the build file's tab, as one edit you
   can undo; save the file to keep it. If the file changed while you looked,
   nothing is added.

Initializr only knows the Spring Boot versions it offers new projects (4.0
and later on start.spring.io, at the time of writing). For an older project,
such as a Spring Boot 3 one, a card says which versions that Initializr
serves and what you can do: add the starters by hand, move the build to a
version it serves, or use an Initializr that still serves yours (**Spring
Boot: Set Initializr URL…**).

### Your company's own Initializr

If your company runs its own Spring Initializr, with its own starters and
defaults, set its address in **Settings → Build Tools → Maven → Spring
Initializr URL** (or run **Spring Boot: Set Initializr URL…** in the command
palette), for example `https://start.example.com`. The next New Spring Boot
Project reads that Initializr instead, makes the project with it, and names it
on the form and in the status bar. Clear the field to go back to
start.spring.io.

The address must use `https`, or `http` to this computer (`http://localhost:8080`,
for an Initializr you run yourself), since the project it sends is opened and
its build wrapper run. Another address is not used: the Settings field turns red
and says why, and the command says so in the status bar. What an Initializr
offers is read again after an hour, so a version it drops stops being offered
without a restart. For the same reason a settings import leaves the
address you have, and an AI agent connected over MCP cannot change it.

## Which files

A file goes to the Spring Boot server when both of these hold:

- Its name is Spring Boot's: `application.properties`, `application.yml` or
  `application.yaml`, a profile's `application-<profile>.properties` or
  `.yml`, or a `bootstrap` file of the same forms.
- It belongs to a Spring Boot project: a `pom.xml`, `build.gradle` or
  `build.gradle.kts` in its folder or a folder above it (up to the
  repository's root) uses Spring Boot as its parent, its BOM, a starter or its
  Gradle plugin. A module whose Spring Boot parent is declared by the build
  above it counts, and so does a Gradle build that takes Spring Boot from a
  version catalog (`alias(libs.plugins.spring.boot)` or
  `libs.spring.boot.starter.web`, from `gradle/libs.versions.toml`).

A file of the same name in a Quarkus, Micronaut or plain Java project stays
where it was: `.properties` with highlighting only, `.yml` on the YAML server.
So does a Spring Boot file while the Spring Boot server is not installed or is
switched off.

The file keeps its own highlighting, folding and Structure. Only its language
server changes: a Spring Boot `.yml` is served by the Spring Boot server
instead of the YAML server, as in VS Code.

## Installing the server

The server is a single Java program, about 98 MB, downloaded from Spring's
`cdn.spring.io` and checked against the hash Editora expects. Install it from
the banner on the first Spring Boot configuration file you open, from its
Settings → LSP card (**Spring Boot**), or with **Install: Language Server…**.
It has no command until it is installed. The installer sets its command to
`java … -jar` with the downloaded jar. Editora runs it with the JDK chosen for
Maven, Gradle and Run, which must be Java 21 or newer.

The server starts when you open the first Spring Boot configuration file or Java
file of a project, not before. It takes a few seconds, and about half a gigabyte of
memory while it runs. A project that is not a Spring Boot project never starts it.
[Doctor](/docs/doctor) expects the server while a Spring Boot configuration
file is open.

## What it does

- **Completion** of keys (type `server.` for every key under it), and in YAML
  of the next level of a key.
- **Hover** on a key: its type, its default and its description.
- **Checks**, reported as you type:
  - a key that no library on the classpath defines, with the nearest real key
    when there is one (*Did you mean `server.port`?*);
  - a value of the wrong type (`server.port=eighty`);
  - the same key set twice in one file;
  - YAML that is not shaped as a key's value should be.

The project's dependencies need to be downloaded for the server to know their
keys: build the project once, or let the server resolve them when it starts.
A key that comes from your own `@ConfigurationProperties` class is known once
the project has been compiled with Spring Boot's configuration processor.

## In Java files

A Spring Boot project's `.java` files keep jdtls as their language server (see
[Java](/docs/java)), and the Spring Boot server serves them too, beside it:

- **Completion of configuration keys** inside `@Value("${…}")`: type
  `@Value("${server.` for every key under `server.`.
- **Beans and request mappings in Go to Symbol in Workspace**: search for `@/`
  to list every request mapping (`@/orders -- GET`), and `@+` to list every
  bean, each with its stereotype (`@RestController`, `@Service`, …). Choosing
  one opens its declaration.
- **Spring Boot's own checks** of Java code, when it reports any, show beside
  jdtls's in the editor and Problems.
- **Hover**: what the Spring Boot server says of a symbol follows what jdtls
  says, under a line.
- **Gutter marks**: a green leaf beside each bean's declaration (a
  `@Service`, `@Component`, `@Configuration`… class, or a `@Bean` method), and
  a blue globe beside each request mapping. Hover one for what it is. Click a
  leaf to pick where the bean is injected or what it injects, and go there;
  click a globe to add a request for the mapping to the
  [HTTP Client](/docs/http-client). The marks come from the Spring Boot
  server's index, so they show once it is running for the project, and follow
  it as you save. A plugin's mark on the same line shows instead.
- **No "0 references" on Spring's entry points**: Spring calls the
  application's `main`, request-mapping, `@Bean`, `@EventListener` and
  `@Scheduled` methods and its stereotype classes itself, so jdtls's
  "0 references" over them is hidden. A count above zero still shows.

Everything else (go to definition, references, rename, quick fixes, formatting,
the Structure outline) stays jdtls's alone. The Spring Boot server's answer to a
completion is waited for a moment at most: a slow answer never holds jdtls's
items back.

## Upgrading to the latest patch

In a Maven project's `pom.xml`, when a newer patch release of the project's
Spring Boot version is out (3.5.3 → 3.5.16, say), the Spring Boot server says
so on the line of the parent's `<version>`: **Upgrade Spring Boot to 3.5.16…**.

Click it, and the server works out the change: every
`org.springframework.boot` version in the pom, the parent's and any you wrote
yourself, moved to that release (it uses OpenRewrite, as Spring Tools in
VS Code and Eclipse do). The change opens in a tab as a diff of the pom, with a
link to the release notes:

- **Accept** applies it to the open `pom.xml`, as one step you can undo. Save
  the pom for the build to use it.
- **Edit** lets you change the proposed text first; **Accept** then applies
  yours.
- **Reject**, or closing the tab, changes nothing.

The offer comes from the Spring Boot server. With an XML language server
(lemminx) installed it runs beside it on the pom; without one, the Spring Boot
server serves the pom on its own, so the offer still shows.

Nothing is applied without that review. The offer follows the pom's text: once
it names the latest patch, the line says nothing. Only patch releases are
offered (a new minor or major version needs more than a version change), and
only for Maven projects; for other versions, **Maven: Update Dependency and
Plugin Versions…** lists what is newer.

## Running a Spring Boot app

A **Spring Boot app** run configuration runs a Spring Boot application's `main`
the way a Java main class configuration does: Run, Debug, the toolbar's
chooser, before-launch steps and deployments all work the same way. Live data
(below) comes with Run and Rerun; an app started with Debug runs with the same
options but is not connected. It adds, below **Main class**:

- **Profiles**: the profiles to activate, such as `dev, local`. They're passed
  as `--spring.profiles.active=dev,local`, ahead of the program arguments. A
  `--spring.profiles.active=…` of your own in the program arguments adds its
  profiles to these: Spring Boot joins the two. Blank runs the default
  profile. **Browse…** lists the profiles the project has files for
  (`application-<profile>.properties`, `.yml` or `.yaml`): pick one to add it,
  or pick it again to take it out.
- **Live data** (on unless you clear it): the app starts with JMX enabled and
  its actuator endpoints readable over JMX (not over HTTP), named for its
  project. That is what lets the Spring Boot server read a running app's beans,
  mappings and environment. Each of these options you set yourself in **VM
  arguments** is kept as you set it. Cleared, the app runs with none of them
  and is not connected.

When a Spring Boot project opens with no run configurations at all, Editora
makes one for its `@SpringBootApplication` class (in the project, or in a
module one or two folders down) and says so in the status bar. It does this
once per project: delete it, and it is not made again. A project that shares
its configurations in `.editora/run-configurations.json` gets none.

**Run: Save Run Configuration…** (`run.saveConfig`) on a class annotated
`@SpringBootApplication` makes a Spring Boot app configuration. In the
Run Configurations window of a Spring Boot project, **Add** makes one too.

Live data needs the actuator (`spring-boot-starter-actuator`) in the project's
build. Without it the app runs as usual, and the Running app tab says so at
once, with **Add Actuator**: it adds the starter to the project's `pom.xml`
(or to the top-level `dependencies` block of its Gradle build) in the editor,
as a change you can undo. Save the file and run the app again. A Gradle build
with no such block gets the line to add instead.

### The running app's live data

While a Spring Boot app run configuration's app runs, the Spring Boot tool
window's **Running app** tab shows what the app says about itself:

- **Request mappings**: each mapping with its methods as badges, as on the
  Structure tab, and the method that handles it, the app's own first, then Spring's (such as `/error`), then the
  actuator's. **Enter** or a double click opens the handler's source (through
  the Structure tab's row for the same mapping). A mapping's row menu has
  **Open** and **New HTTP Request**, as on the Structure tab.
- **Beans**: every bean the app made, its own first.
- **Environment**: every property and where it comes from. Spring Boot masks
  the values (`******`) unless the app shows them. To see them while you work,
  set `management.endpoint.env.show-values=always` in a profile you run, never
  in production.

While it runs, the app's Java files show **live notes** after their lines, as
code lenses do, even with code lenses switched off:

- On a bean, what it is wired to: `→ OrderController` (this bean is injected
  there) or `← OrderService` (this one is injected here). Click it to see the
  running app's hover for it, with the details.
- On a request mapping, its URL in the running app, such as
  `http://127.0.0.1:8080/orders`. Click it to open it in the browser.

The notes go when the app stops.

While no app Editora started runs, the tab offers **Run Spring Boot App**: it
runs the project's Spring Boot app configuration, or makes one first when the
project has none.

The tab connects when the app starts, and lets go of it when it ends. It takes
a few seconds after startup, while the app starts up: the tab says so. To find
the app, the Spring Boot server looks at your own user's Java processes
(through the JDK's attach API) and connects only to the one Editora started. It
reads live data in an app started from the Run console. An app run in a
Terminal tab or on a deployment is not connected.

## The Spring Boot tool window

**Tool Window: Spring Boot** (`tool.springBoot`, also in the **Window** menu)
shows the project as the Spring
Boot server sees it. Its button is on the right-hand stripe when the window's
project is a Spring Boot project (its own `pom.xml` or Gradle build uses Spring
Boot, or, for a multi-module build, one of its modules' does), and nowhere
else.

- The **project**, its **packages**, and in each the groups the server finds:
  **Request Mappings**, **Configuration classes**, **Controllers**,
  **Services**, **Repositories** and the other Spring stereotypes, each listing
  its classes and methods, with an icon for each kind. Request Mappings opens
  unfolded, each mapping with a badge for its HTTP method.
- **Filter** (above the tree) narrows the rows to those whose text contains
  what you type, with the rows that hold them. Clear it to get the tree back
  as you had it folded.
- **Double-click** a row, or press **Enter** on it, to open its source at that
  line.
- On a request mapping (a row such as `@/orders -- GET`), **New HTTP Request**
  (the toolbar's request button, or the row's context menu) adds a request for it to the
  [HTTP Client](/docs/http-client): to the `.http` file you have open, else to
  a new `requests.http` tab. It goes to `http://localhost:<port>`. While the
  app you started from a Spring Boot run configuration runs, the port is the
  one its web server says it took in the Run console (*Tomcat started on port
  8081*), so a profile's file, a `--server.port` argument and a random port
  (`server.port=0`) are all right. Otherwise it is the port the app would get
  from the window's Spring Boot run configuration (the selected one, else the
  first): a `--server.port` argument, a `-Dserver.port` option or a
  `SERVER_PORT` variable (its own, or one Editora's environment passes on), else the project's `server.port` for the
  profiles it activates (its Profiles field, a `--spring.profiles.active`
  argument, a `-D` option or `SPRING_PROFILES_ACTIVE`; without one, the
  `spring.profiles.active` of `application.properties` or `.yml`; with none at
  all, `default`). Included profiles (`spring.profiles.include`, or the same
  argument, option or variable) come before the active ones, and each profile
  brings its group's members (`spring.profiles.group.<name>`) right after it.
  As in Spring Boot, a profile's `application-<profile>` file beats `application`, the last
  profile beats the first, a file in `config/` beats one beside it,
  `.properties` beats YAML, and a document of a multi-document file counts only
  for the profiles its `spring.config.activate.on-profile` names. A
  placeholder such as `${PORT:8081}` is resolved as Spring Boot would: from
  the configuration's arguments, `-D` options and variables (or the
  environment the app inherits where it runs), then from the configuration
  files' own properties, then its default. Where it runs decides that
  environment: this computer for a local project; the host of a remote
  project; and, for a configuration that runs on a deployment, that
  deployment's host, read only while a connection to it is open (Editora never
  logs in just for this, and does not use this computer's variables instead). 8080 when nothing
  sets a port. A `POST`, `PUT` or `PATCH`
  gets a JSON body to fill in, and a path variable such as `{id}` is left for
  you to replace.
- **Refresh** (the toolbar's arrow), or **Spring Boot: Refresh Structure**
  (`springBoot.refresh`), asks the server again for the tab you are on. You rarely need it: when you save a Java file the
  window asks again by itself, keeping the tree as you left it (folding,
  selection, scroll) until the new structure comes.

The window shows the project of the file you have open (a module, in a
multi-module build), else the window's project. It starts the Spring Boot
server for the project when it is not running yet. In a multi-module build one
server, on the build's root, serves every module: the tool window, the modules'
configuration files and their Java files all talk to it. A second window on the
same project joins that server, as it joins jdtls, rather than starting another;
the running app's live notes show in every window that has the file open. When it cannot, it says
why: the project isn't a Spring Boot project, the server is switched off or not
installed (with **Install**), or the folder isn't trusted.

## On the Project Map

In a Spring Boot project, the [Project Map](/docs/project-map-code#spring-beans-on-the-map)
marks the files that declare Spring beans with a small green dot, and its
**Spring** chip highlights them. With **Show dependencies of the selection** on,
selecting a file also tints the files its beans are wired to, and the files
whose beans inject it. Spring wires beans by type, so a controller that injects
an `OrderService` interface is shown using its `OrderServiceImpl`, with no
import between the two.

The Map reads this from the Spring Boot server's index of the source, so the
app does not have to run. It asks only a server that is already running for the
project, as it is once a Java file of the project is open, and asks again each
time the server's index of the project changes, as it does after you save a
Java file. An open Spring Boot tool window shows the new structure then too.
While the server is running but has not indexed the project yet, the **Spring**
chip shows dimmed and says it is waiting for the index.

## For agents: spring_beans, spring_mappings, spring_live

Three read-only tools let an agent answer Spring questions without reading
every file. They are both [MCP tools](/docs/mcp) and tools of the
[Editora Agent](/docs/ai):

- **spring_beans** lists the project's beans from the server's index: each
  bean's stereotype, type and file, what it injects and which bean each
  injection is wired to, the beans that inject it, and its request mappings.
  An injection wired to no bean of the project is a `@Value`, a bean Spring
  Boot configures itself, or a missing one, which answers "why is this bean
  not injected?".
- **spring_mappings** lists the request mappings: method, path, handler and
  where it is. It answers "which endpoint handles `/orders`?".
- **spring_live** reads the running app's request mappings, bean names or
  environment, as the [Running app tab](#the-running-apps-live-data) does. Its
  property values are masked as the actuator masks them.

The first two work on the project of the active file, else the window's
project, and start the Spring Boot server if it is not running. The first
answer can take a minute while the server indexes the project.

## Converting between .properties and YAML

With an `application.properties` open, **Tools → Spring Boot → Convert
.properties to YAML**, or **Spring Boot: Convert .properties to
YAML** (`springBoot.propertiesToYaml`) turns it into `application.yml`, with the
same settings: the file's text becomes the YAML and the file is renamed. **Spring
Boot: Convert YAML to .properties** (`springBoot.yamlToProperties`) does the
reverse. Each is offered only while a file of the kind it converts from is
active. The conversion is the Spring Boot server's, as in VS Code and Eclipse,
and it is one edit: **Undo** takes it back.

- Comments don't survive the conversion. The new file starts with a comment that
  says so, and lists anything else the conversion had to change. One example: a
  key set twice becomes a list of both values.
- A profile's file keeps its name: `application-dev.properties` becomes
  `application-dev.yml`.
- The conversion stops, and says so, when a file of the new name already exists.

## Trust

To learn the classpath, the server builds the project's Maven model, or its
Gradle model, which runs the Gradle build scripts. In a folder you have not
[trusted](/docs/trusted-folders), a Spring Boot configuration file stays on its
plain language's server, and a Java file on jdtls alone, until you trust the
folder (see
[Servers that load a project's build](/docs/lsp#servers-that-load-a-projects-build)).

## Settings

**Settings → LSP → Spring Boot** turns the server on or off, and holds its
command. Turning it off sends Spring Boot configuration files back to their plain
language's server, and leaves Java files to jdtls alone.

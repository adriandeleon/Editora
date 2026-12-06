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

## Which files

A file goes to the Spring Boot server when both of these hold:

- Its name is Spring Boot's: `application.properties`, `application.yml` or
  `application.yaml`, a profile's `application-<profile>.properties` or
  `.yml`, or a `bootstrap` file of the same forms.
- It belongs to a Spring Boot project: a `pom.xml`, `build.gradle` or
  `build.gradle.kts` in its folder or a folder above it (up to the
  repository's root) uses Spring Boot as its parent, its BOM, a starter or its
  Gradle plugin. A module whose Spring Boot parent is declared by the build
  above it counts.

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

Everything else (go to definition, references, rename, quick fixes, formatting,
the Structure outline) stays jdtls's alone. The Spring Boot server's answer to a
completion is waited for a moment at most: a slow answer never holds jdtls's
items back.

## The Spring Boot tool window

**Tool Window: Spring Boot** (`tool.springBoot`) shows the project as the Spring
Boot server sees it. Its button is on the right-hand stripe in a Spring Boot
project, and nowhere else.

- The **project**, its **packages**, and in each the groups the server finds:
  **Request Mappings**, **Configuration classes**, **Controllers**,
  **Services**, **Repositories** and the other Spring stereotypes, each listing
  its classes and methods.
- **Double-click** a row, or press **Enter** on it, to open its source at that
  line.
- On a request mapping (a row such as `@/orders -- GET`), **New HTTP Request**
  (the toolbar button, or the row's context menu) adds a request for it to the
  [HTTP Client](/docs/http-client): to the `.http` file you have open, else to
  a new `requests.http` tab. It goes to `http://localhost:<port>`, where the
  port is the project's `server.port` in `application.properties` or
  `application.yml` (8080 when neither sets one). A `POST`, `PUT` or `PATCH`
  gets a JSON body to fill in, and a path variable such as `{id}` is left for
  you to replace.
- **Refresh**, or **Spring Boot: Refresh Structure** (`springBoot.refresh`),
  asks the server again after you change the code.

The window shows the project of the file you have open (a module, in a
multi-module build), else the window's project. It starts the Spring Boot
server for the project when it is not running yet. When it cannot, it says
why: the project isn't a Spring Boot project, the server is switched off or not
installed (with **Install**), or the folder isn't trusted.

## Converting between .properties and YAML

With an `application.properties` open, **Spring Boot: Convert .properties to
YAML** (`springBoot.propertiesToYaml`) turns it into `application.yml`, with the
same settings: the file's text becomes the YAML and the file is renamed. **Spring
Boot: Convert YAML to .properties** (`springBoot.yamlToProperties`) does the
reverse. The conversion is the Spring Boot server's, as in VS Code and Eclipse,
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

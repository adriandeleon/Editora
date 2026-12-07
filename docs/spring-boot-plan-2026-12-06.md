# First-class Spring Boot support — plan (2026-12-06)

Goal: Editora should feel like a Spring Boot IDE in a Spring Boot project, not only a Java editor that
can run one. That means knowing the configuration keys, the beans, the request mappings and the running
app, the way IntelliJ Ultimate and VS Code with Spring Tools do.

This plan comes from a spike that drove Spring's own language server by hand. The numbers and behaviours
below were measured on 2026-12-06, not taken from documentation.

## What Editora already does

- **Run.** A Gradle project with the Spring Boot plugin runs `bootRun`
  ([SpringBoot.java](../src/main/java/com/editora/build/SpringBoot.java)). A Maven project runs `main` with
  the full classpath.
- **Debug.** *Debug via Build Tool* runs `spring-boot:run` or `bootRun` with a JDWP agent and warns when
  `<jvmArguments>` would replace it (`RunConfigurationCoordinator` 869–959, `BuildDebug`).
- **JDK.** The JDK level is read from `spring-boot-starter-parent`'s `java.version`
  (`JavaRuntimes:439`).
- **Tooling around Java.** jdtls checks Spring's null annotations. The Maven tool window lists every
  `spring-boot-maven-plugin` goal. The log viewer can hide `at org.springframework` frames.

What's missing: no help in `application.properties` or `application.yml`, no Spring-aware navigation,
nothing about the running app, and no way to create a Boot project.

## The decision: use Spring Tools' standalone language server

Spring publishes the server behind its VS Code and Eclipse tools as a standalone, executable jar:

`https://cdn.spring.io/spring-tools/release/language-server/spring-boot/<v>/spring-boot-language-server-standalone-exec.jar`

- **Releases.** 2.3.0 (Spring Tools 5.3) and 2.4.0 (Spring Tools 5.4, 2026-09) are published. 2.4.0 is
  98,363,589 bytes, SHA-256 `ea07bb198907039be8dfc14ad36d69dad1ced4341ef97481cb0001a306056b48`.
- **License.** EPL, the same as jdtls and lemminx.
- **Precedent.** The Zed Spring Tools extension
  ([zed-industries/extensions#6875](https://github.com/zed-industries/extensions/pull/6875)) uses this same
  jar beside Zed's own Java extension, with no bridge into jdtls.

Rebuilding the configuration metadata, bean indexing and live data ourselves would take months and would
always lag Spring's releases. Using the server makes Editora track Spring's own understanding of each Boot
version for free.

Rejected for now: the VS Code mode, which loads Spring's jdt.ls extension bundles into jdtls and forwards
`sts/*` requests between the two servers. It shares jdtls's classpath instead of building its own, but it
needs server-to-server forwarding that Editora doesn't have (see M2), and bundles pulled out of a VSIX.
Standalone mode works today with plain LSP. Revisit it only if the duplicate project model costs too much.

### Launch, as measured

```
java -Xmx1024m -Dspring.config.location=classpath:/application.properties \
     -Djdk.util.zip.disableZip64ExtraFieldValidation=true \
     -Dspring.main.web-application-type=NONE -Xlog:jni+resolve=off \
     -Dspring.boot.ls.project.dir=<project root> -jar spring-boot-language-server-standalone-exec.jar
```

- **Protocol.** LSP over stdio. The server needs Java 21 or newer (`Java-Version: 21` in the manifest),
  so it runs on the JDK Editora already resolves for jdtls (`JvmServerCommand.withJdk`).
- **Turn off the bundled web server.** The jar also contains a Spring AI MCP server on a random port.
  `web-application-type=NONE` keeps it, and Tomcat, from starting.
- **Settings.** The server reads them from `workspace/didChangeConfiguration` under `boot-java.*`, for
  example `boot-java.live-information.all-local-java-processes`, `boot-java.validation.*` and
  `boot-java.inlay-hints`.
- **Startup.**
  - `initialize` answered in 3.6 s warm, 27.6 s on the very first start (JIT and index cold).
  - The project was indexed about 25 s after `initialized`.
  - Resident memory was 480–600 MB on a one-class project.

### What worked in the spike

Sample: Spring Boot 3.5.3 Maven, starter-web (+ actuator for live data), one controller and one service.

| Feature | Result |
| --- | --- |
| `.properties` completion | `server.po` → `server.port`, `server.servlet.…`, ranked |
| `.properties` hover | `server.port`: type `Integer`, default `8080`, description |
| `.properties` checks | unknown key, *Did you mean `server.port`?*, duplicate key, `Expecting 'int'`, syntax |
| `.yml` completion and checks | `spring.application.na` → `name`; unknown key; bad structure |
| `@Value("${…}")` completion | `${server.po` → `server.port` … |
| Spring symbols | `@/hello -- GET` (mappings), `@+ 'helloController' (@RestController …)` (beans), via `workspace/symbol` and `documentSymbol` |
| Logical structure | `sts/spring-boot/structure` returns a tree: project → package → *Request Mappings*, *Configuration classes*, … |
| Live process | after `boot-java.live-information.all-local-java-processes=true`, `sts/livedata/listProcesses` lists local JVMs; `sts/livedata/connect` attaches over JMX |
| Live data | `sts/livedata/get {endpoint: beans}` returns the running app's beans; live lenses arrive as an `sts/highlight` notification: `→ HelloController`, `← GreetingService`, `http://127.0.0.1:18091/hello` |
| Boot upgrade | an `Upgrade to Version 3.5.16` lens with its release notes |

Spike lessons that the implementation must handle:

1. **URIs must be absolute `file:///` URIs.** A relative path became a URI authority and crashed
   `inlayHint`.
2. **Live lenses don't come through `textDocument/codeLens`.** That returned `[]` even while connected.
   They're pushed in the custom `sts/highlight` notification, per document version, and Editora needs a
   handler for it. The lens commands are custom too: `sts.showHoverAtPosition`, `sts/show/document`.
3. **The live process list includes every local JVM** (it listed Editora, Termina, Torrenta and surefire
   forks on this machine). Editora should connect only to apps it launched, matching by pid, and never to
   the first entry in the list.
4. **Live data needs `spring-boot-starter-actuator` in the app.** The app must also start with
   `-Dspring.jmx.enabled=true -Dmanagement.endpoints.jmx.exposure.include=* -Dspring.application.admin.enabled=true`.
   Without actuator, the connect succeeds but no data ever arrives. The run configuration should add the
   flags and say when actuator is missing.
5. **The server builds its own Maven/Gradle model** for the classpath. That counts as reading project
   build files, so it starts only in trusted folders (`UntrustedBuilds`), like jdtls's build import.
6. **Static hover on `@Value` was empty.** Completion works there. Hover may be live-only. Check this in M2
   before promising it.

## How it fits Editora

From a read of the codebase (file:line are on master 9f383affd):

- **One server per language.** `LspServerRegistry.serverIdFor` (285–371) picks a single server, sessions
  are keyed by (server, root), and a document maps to one session (`LspManager` 232, 3040).
  - `.properties` has no server today. `.yaml` goes to yaml-language-server.
  - The only precedent for re-routing is `pom.xml` → pseudo-language `maven-pom` → lemminx
    (`LspServerRegistry` 282, 327).
- **Installs.** Pinned downloads with SHA-256 live in `InstallCatalog` (jdtls 149–198, Lombok 310–320),
  with a host allowlist (`DOWNLOAD_HOSTS`, 512–541). `cdn.spring.io` would join that list.
- **Run configurations** have no profiles field.
  - Model: `config/RunConfiguration`.
  - Type list: `RunConfigurationsWindow.TYPES` (604).
  - Fields and defaults: `RunConfigFields`, `RunConfigDefaults`.
  - Dispatch: `RunCoordinator.runConfig` (1932).
- **HTTP Client** has no "create request" API. The closest is `HttpClientCoordinator.applyCurlImport`
  (1109–1129): append `###` + request to the active `.http` buffer, or open `requests.http`.
- **New projects:** `TemplateCoordinator.newProjectFromTemplate` (328) and the Maven archetype wizard
  (`MavenProjectCoordinator` 245).
- **Tool windows:** `new ToolWindow(…)` plus `toolWindows.register` (`ToolWindowManager` 339).
- **Project Map** has no framework layers or extension point.
- **Samples:** there's no Spring Boot sample, and `samples/tests/` has no Java suite.

## Status

- **M1 built** on branch `feat/spring-boot` (2026-12-06): install, routing, trust gate, install banner, Doctor,
  sample, user-guide page. `SpringBootServerProbeTest` passes against the real 2.4.0 jar. PR #2072.
- **M2 built** (2026-12-06, same branch and PR): companion servers (`LspCompanions`): diagnostics, completion,
  hover and workspace symbols merged; the Spring Boot server attached to a Spring Boot project's `.java` files.
  Moved out: the outline stays jdtls's (Spring's `@+`/`@/` entries would crowd it); inlay hints and the
  `sts/highlight` lenses go to M4 (they are live data, empty without a running app).

- **M4, first part built** (2026-12-06, branch `feat/spring-boot-run`): the Spring Boot app run configuration type
  (`spring-boot`, `RunConfiguration.isSpringBoot`): launched and debugged as a Java main class (`isJava()` covers
  it), its `target` field holding the active profiles (no new field, no store migration), JMX/live-data options and
  the profiles argument added in `JavaLaunchPlan.forConfiguration` (so Run, deployed Run and Debug all get them).
  Then the live connection and live view (after M3 merged): `RunCoordinator` tells the Spring Boot coordinator a
  Spring Boot run's pid when it starts and ends; the server is pushed `boot-java.live-information.all-local-java-
  processes` (attach API, this user's JVMs only), finds the pid with `sts/livedata/listProcesses`, connects to it
  alone, and the tool window's Running app tab reads `mappings`, `beans` and `properties` (`lsp.SpringBootLive`).
  Environment values come masked unless the app sets `management.endpoint.env.show-values`. Then, after M2 merged, the
  live notes in Java files: `sts/highlight` through `LanguageServerSession.stsHighlight` → `LspClientUi` →
  `LspCoordinator.showSpringBootLenses`, drawn with the code lenses; a click opens the URL or shows the hover.
  Inlay hints were not needed: the server sends its live data as these lenses.

- **M5 built** (2026-12-06, branch `feat/spring-boot-initializr`): New Spring Boot Project
  (`ui.SpringInitializrCoordinator`, pure model `build.SpringInitializr`) on start.spring.io's
  `/metadata/client` (v2.3) and `/starter.zip`; read once a run; starters filtered by their `versionRange`; the zip
  unpacked with `plugin.Unzip` (zip-slip guard and caps) into a scratch folder, moved into place, `mvnw`/`gradlew`
  made executable (a Java unzip drops the bit); opened as a project seeded with a `spring-boot` run configuration
  built by the project's own tool (`NewMavenProjectSession.openSpringBoot`). Decision 5 taken as recommended: the
  form says the choices go to start.spring.io. Left for later: a custom Initializr URL (a company's own), and *Add
  starters* to an existing build. **Custom Initializr URL built** (2026-12-07, branch
  `feat/spring-boot-initializr-url`): setting `springInitializrUrl` (blank = start.spring.io, schema 207 → 208),
  https only or http to loopback, edited in Settings → Build Tools → Maven and by *Spring Boot: Set Initializr
  URL…*; the metadata is kept per URL, the form keeps the URL it was read from for its zip, and the privacy line,
  status and errors name the Initializr's host. A security key: not imported from a settings zip, and the command
  is refused to MCP clients (the project's wrapper runs). **Add Starters built** (2026-12-07, branch `feat/spring-boot-add-starters`):
  *Spring Boot: Add Starters…* and a tool-window button (`ui.SpringStartersCoordinator`, pure `build.SpringStarters`).
  Initializr's `/dependencies?bootVersion=` gives each starter's coordinates, scope, BOM and repository for the
  build's own Boot version (read from the parent / `spring-boot-dependencies` import / Gradle plugin; Initializr's
  default when the build does not say); start.spring.io answers only for versions it offers (4.0+ today) and its
  error is shown. The build's text gets the starters, BOM imports (`mavenBom`, or `platform` without the
  dependency-management plugin) and repositories, plus `annotationProcessorPaths` entries for processors; the change
  is a diff review (`ProposalTabs`) and goes into the buffer as one undoable edit. Not done: removing starters, and
  the companion test starters Initializr adds to new projects (`spring-boot-starter-webmvc-test` for Spring Web). The File menu was at the height a 1024-pixel screen allows, so the three project
  creators moved into a **File → New Project** submenu.
- **Boot upgrade lens built** (2026-12-06, branch `feat/spring-boot-upgrade`). Probed on the 2.4.0 jar: the offer
  is an inlay hint on a pom's parent `<version>` (*Upgrade to the Latest Patch*, `sts/upgrade/spring-boot-patch` with
  the project URI, the version and `false` for the server's own preview), answered right after the pom opens and
  following the document's text (gone once the text names the latest patch). The command sends one versioned
  `workspace/applyEdit` of the pom and answers only after the client did. Editora opens the pom on the Spring Boot
  server as a companion of lemminx (route `spring-boot-pom`), draws the offer as a lens, and holds the command's edit
  for a review tab (a diff, Accept / Edit / Reject, a release-notes link). Only Maven and only patch upgrades: the
  server's limits. The Spring Boot buffer code moved out of `LspCoordinator` into `ui/LspSpringBoot` to keep it under
  7000 lines.
- **Map refresh on `spring/index/updated` built** (2026-12-06, branch `feat/spring-boot-index-updated`). Probed on
  the 2.4.0 jar: `{affectedProjects: [names]}`, sent once the first index is done (about 3 s), after a Java file is
  saved (not on an unsaved change) and after a watched file is created. The names are `bootProjectInfo`'s; Editora
  maps them back to the folders it asked about, re-asks the Map and refreshes an open tool window.
- **M6 built** (2026-12-06, branch `feat/spring-boot-map-agent`): the Map's Spring layer and the `spring_beans`,
  `spring_mappings` and `spring_live` tools (MCP and the Editora Agent). Both read `spring/index/beans`, not
  `sts/spring-boot/structure`: the bean index has each bean's type, supertypes, stereotype annotations, injection
  points and request mappings, which the structure tree lacks, so the injection edges come from it. The index is
  asked by the server's own project name (`sts/spring-boot/bootProjectInfo`: the pom's artifactId, not its `<name>`
  nor the folder). The Map asks only a server already running; the tools start one. Not done: a Spring-only Map
  view grouped by stereotype (the layer marks the file tree instead), and refreshing on the server's
  `spring/index/updated` push rather than on save.

- **M3 built** (2026-12-06, branch `feat/spring-boot-tool-window`): the Spring Boot tool window (structure tree,
  open, New HTTP Request on the project's `server.port`), and the .properties ⇄ YAML conversions. Found on the way:
  Spring's server installs its command handlers only for a client that declares `workspace/executeCommand`, which
  Editora declared for lemminx alone. It now does for the Spring Boot server too, so before M3 no `sts/*` command
  could run. The Boot upgrade lens (`sts/upgrade/spring-boot-patch`, OpenRewrite) moved to its own milestone: it
  rewrites the build and needs a review flow of its own.

## Milestones

Each milestone is shippable on its own and adds the user-guide page, the sample and the tests it needs.

### M1 — Spring configuration files

The biggest gain for the least code.

- **Install.** `InstallCatalog` step for the standalone jar, pinned to 2.4.0 with its SHA-256, under
  `plugins/lsp/spring-boot`. Download on demand with the usual large-download prompt (98 MB). Shown in
  `PinnedVersions` and Doctor.
- **Routing.** A `ServerDef.SPRING_BOOT` and pseudo-languages `spring-boot-properties` and
  `spring-boot-properties-yaml` (VS Code's ids). They take `application*.properties`, `application*.yml`
  and `bootstrap*.yml`, and only inside a Spring Boot project, detected from the pom parent or
  dependencies and from the Gradle plugin (extend `SpringBoot`).
  - This follows the `maven-pom` precedent, so no multi-server work is needed yet.
  - Those YAML files lose yaml-language-server, as they do in VS Code. Spring's server validates their
    structure itself.
- **Start-up.** Start lazily on the first such file, never in a project without Spring Boot. Folder trust
  gates it (`UntrustedBuilds`).
- **Settings.** The server's on/off switch and command in Settings → LSP. A `boot-java` section sent through
  `didChangeConfiguration` (validation switches) moved to M4, where live data needs it: the defaults serve M1.
- **Commands.** *Convert .properties ⇄ .yml* (`sts/boot/props-to-yaml`, `yaml-to-props`). Moved to M3 (with the
  other `sts/*` commands): M1 stays plain LSP.
- **Tests.**
  - A real-server probe test, in the same lane as the other real-LS probes, on a new
    `samples/spring-boot/` project.
  - Unit tests for detection and routing.
- **Perf.** No cost outside Spring Boot projects. Inside one, it's a separate JVM of about 0.5 GB, started
  only when needed. Record it in docs/performance.md.

### M2 — Spring intelligence in Java files

- **Companion servers in `LspManager`.** A document can have one primary server (jdtls) plus companions
  (Spring).
  - Completion: union of both, primary first.
  - Hover: concatenated.
  - Diagnostics: per server.
  - Document and workspace symbols: merged.
  - Code actions and code lenses: from both.
  - This is the core engineering piece. Keep it general: XML-in-Java, SQL-in-Java and Tailwind-style
    servers would use it too.
- **Spring features in `.java`.** `@Value` and `@ConditionalOnProperty` completion, bean and mapping
  symbols in *Go to Symbol* (`@/`, `@+`), Spring checks (`boot-java.validation.java.*`), and inlay hints
  for injection points.
- **Lenses.** A handler for the `sts/highlight` notification that renders its lenses.

### M3 — Spring Boot tool window

- **Tree.** From `sts/spring-boot/structure`: request mappings, beans, configuration classes and
  stereotypes. Click to open the source.
- **Mapping → HTTP request.** A public `HttpClientCoordinator.addRequest(…)` that appends a request to the
  project's `requests.http`, generalising `applyCurlImport`. Base URL from `server.port`, or the live port
  once M4 lands.
- **Boot upgrade lens.** OpenRewrite in the server (`sts/upgrade/spring-boot-patch`), opened as a
  reviewable diff, never applied silently.

### M4 — The running app

- **A *Spring Boot* run-configuration type.** Fields:
  - main class, from `sts/spring-boot/executableBootProjects`;
  - active profiles, as a picker fed from `application-*.{properties,yml}`;
  - env, args, VM args;
  - Maven `spring-boot:run` or Gradle `bootRun`, or a direct `java`.

  It adds the JMX flags automatically and warns when actuator is missing.
- **Live connect.** Connect by pid to the app Editora started (lesson 3). Disconnect on stop.
- **Live view in the tool window.** Beans with their wiring, mappings on the real port, `env` and
  `conditions` (why an auto-configuration did or didn't apply), metrics, and log levels changeable at
  runtime (`sts/livedata/configure/logLevel`).
- **Live lenses and hovers in the editor**, from `sts/highlight` (built in M2).
- **Debug** reuses the existing build-tool debug path, with profiles added.
- **Log viewer.** A Spring Boot log-format preset.

### M5 — New Spring Boot project (Initializr)

- **Wizard.** A *New Spring Boot Project* dialog on the start.spring.io metadata API (`/metadata/client`):
  Boot version, Maven or Gradle, language, Java version, group and artifact, searchable dependencies.
- **After download.** The zip is downloaded, unpacked and opened.
- **Scope.** Lives next to the archetype wizard. Online only, with a clear offline message.
- **Later.** *Add starters* to an existing pom or Gradle file, like IntelliJ's *Edit Starters*.

### M6 — Map and agent

- **Project Map.** A Spring layer: controllers, services, repositories and configuration grouped by
  stereotype from `sts/spring-boot/structure`, with injection edges. This serves the best-in-class Map
  goal.
- **Agent and MCP tools.** `spring_mappings`, `spring_beans` and `spring_live` (read-only), so the Editora
  Agent and MCP clients can answer "which endpoint handles /orders?" or "why is this bean missing?".

## Decisions for adl

1. **Standalone server, jdtls bundles later** — recommended above. OK?
2. **PR boundaries.** You prefer one PR per feature. Proposed split:
   - **PR 1 = M1 + M2:** editing intelligence. It needs the multi-server change.
   - **PR 2 = M3 + M4:** see and run the app.
   - **PR 3 = M5:** Initializr.
   - **PR 4 = M6:** Map and agent.

   Or one long-lived branch for M1–M4?
3. **Pin policy.** Pin 2.4.0 and bump it at each Editora release, the same as jdtls. Alternatively take
   the latest from the CDN, the way java-debug comes from Open VSX.
4. **YAML ownership.** In Spring Boot projects, `application*.yml` goes to Spring's server only, as in
   VS Code. Accept that, or wait for M2's companion servers so yaml-language-server keeps running too?
5. **Initializr** sends the chosen dependencies to start.spring.io. That's fine for an explicit wizard,
   but say so in the dialog?

## Spike artifacts

Throwaway, kept in the session scratchpad only: the jar, a Python LSP driver, the demo project and the
LSP trace. Nothing was added to the repository except this file.

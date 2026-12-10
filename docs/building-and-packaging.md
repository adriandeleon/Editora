# Building & packaging

Run Maven from the project root. The bundled `./mvnw` wrapper is fine.

## Everyday

| Command | What it does |
| --- | --- |
| `mvn javafx:run` | Run the app from the classpath. |
| `mvn test` | Run the test suite (pure + the headless-FX harness — see [testing.md](testing.md)). |
| `mvn spotless:apply` | Auto-format (run before committing). |
| `mvn verify` | Full gate: tests + `spotless:check` + the JaCoCo coverage floors. |

The `javafx:run`/`compile` dev loop deliberately skips the Spotless check (it runs only at
`verify`/`package`), so iterating is fast.

## Precompiled stylesheets (`.bss`)

Every bundled JavaFX stylesheet under `src/main/resources/com/editora/styles` (`app.css`, `syntax.css`,
`ui-font.css`, the AtlantaFX themes and the editor themes — not `markdown-export.css`, which is HTML CSS) is
compiled to JavaFX's binary form at `process-classes`, into `target/classes` beside the `.css`:
`scripts/css2bss.java`, run by the `css-to-bss` `exec-maven-plugin` execution on the build JDK with only
`javafx.base` and `javafx.graphics` on its classpath (the `css-to-bss-classpath` `maven-dependency-plugin`
execution resolves those two jars; no toolkit starts). The step is incremental (a `.bss` newer than its `.css`
is kept), takes under a second, and a stylesheet that does not parse cleanly fails the build rather than
shipping a binary with the broken rule dropped.

Nothing in the application names a `.bss`: JavaFX's `StyleManager` looks for `name.bss` before parsing
`name.css` whatever the sheet was named by, and falls back to the text when the binary is missing or
written by another JavaFX version — so a build that skips the step still runs, only with the text parse
(see [performance.md](performance.md#startup) for the numbers). Because `javafx:run`, the tests, the jlink
image and the fat jar are all built from `target/classes`, they all carry the binaries; the `fatjar` profile
wipes `target/classes` and the `dist` profile cleans, and both pass through `process-classes` again.
`StylesheetBinaryTest` checks that each precompiled sheet is present, loads, and says exactly what the
text says. The `.bss` files add about 4 MB to the jar (one per theme).

Two things kept the binaries from being the same on every build, and both are handled for
[reproducible builds](#reproducible-builds). JavaFX writes each selector's pseudo-classes
(`:focused:hover`) in the order of an immutable `Set`, which the JDK salts afresh on every run; while the JVM
records an AOT configuration it uses a fixed salt instead, so the `css-to-bss` execution runs with
`-XX:AOTMode=record` and throws the configuration away. And a sheet with `url()` values stores its own URL as
their base, which was the build folder (`file:/home/runner/work/…`); `css2bss` rewrites it to
`file:/com/editora/styles/<sheet>.css`. It never resolved anything at run time, where that folder does not
exist: the sheets' `url()`s are `data:` URLs and class-path resources.

## Reproducible builds

Building the same commit twice gives the same application jar (`target/editora-<version>.jar`) when
`SOURCE_DATE_EPOCH` is set, as the release workflow sets it to the tagged commit's time. The
`source-date-epoch` profile, active whenever the variable is, makes it `project.build.outputTimestamp` (every
entry's time in the jar) and the About dialog's build time. To check a release jar against the tag:

```bash
git checkout v0.30.0
SOURCE_DATE_EPOCH=$(git log -1 --format=%ct) ./mvnw clean package -DskipTests -Ddocs.render=skip
sha256sum target/editora-0.30.0.jar
```

The same JDK and the same platform are needed: JavaFX's jars are per-platform, and the `.bss` salt comes from
the JDK build. The native packages are not reproducible, because the AOT cache is written by a training run
(timing-dependent), and jpackage's installers carry their own timestamps; the jar inside them is.

## Native installer (`-Pdist`)

```
mvn clean -Pdist package
```

Produces `target/dist/Editora.app` on macOS; the OS profiles auto-select DMG/MSI/DEB+RPM. There is
**no cross-building** — jpackage + JavaFX are host-specific, so each platform builds for itself.

**Windows: two launchers and the PATH.** `Editora.exe` is a GUI-subsystem program, so a shell neither waits for
it nor shows its output. A Windows-activated profile, `windows-cli-launcher`, adds a second launcher, `editora-cli.exe`, the same app
built as a console program (`packaging/windows/editora-cli.properties`, merged into the `dist` app-image execution
by its id; declared after `dist`, or Maven runs `aot_build.java` before jpackage) for `editora-cli http …`, `--version` and `--help`. The MSI puts the install folder on the system PATH
(appended, removed on uninstall) through `packaging/windows/msi/os-condition.wxf`, passed by `aot_build.java` as
`--resource-dir`: jpackage has no option for it, and that fragment's component group is the one its main feature
already installs. `WindowsCommandLineTest` pins all three; the Terminal image workflow runs the launcher and
installs and uninstalls the MSI on `windows-latest`.

**`clean` is mandatory, and the profile enforces it.** An incremental compile can leave a synthetic
enum-switch class (`KeyDispatcher$1`) out of `target/classes`; jlink then ships an app whose keyboard
dies on the first keypress (commit b9748039 did). The `dist` profile binds `maven-clean-plugin:clean`
to the `initialize` phase, so `mvn -Pdist package` now starts from an empty `target/` even when the
`clean` is forgotten; typing it remains the documented form.

Quick unpackaged bundle (skips the installer):

```
mvn clean -Pdist -DskipTests -Djpackage.type=APP_IMAGE package    # → target/dist/Editora.app
```

To check that the integrated terminal's native stack works in the bundle, run its launcher with
`--check-terminal` (for example `target/dist/Editora/bin/Editora --check-terminal`). It prints one line and
exits 0 when a shell on a pseudo-terminal answered with the right size. The Terminal image workflow does this
on all three platforms; see [dependencies.md](dependencies.md#the-integrated-terminal--jediterm-pty4j-jna-kotlin).

### What the dist profile does

- it consumes the **moditect**-patched jars. The `moditect-maven-plugin` execution
  (`patch-automatic-modules`) lives in the **main build**, not in this profile: every `package` writes
  `module-info` descriptors for the automatic-module dependencies into `target/modules`, and the
  profile's antrun step overlays them onto the module path so `jlink` can link them (see
  [dependencies.md](dependencies.md)). A broken descriptor therefore fails a plain `mvn verify` too.
- an antrun step strips `META-INF/*.SF,*.RSA,*.DSA,*.EC` from the **code-signed** tm4e jar —
  `jlink` rejects signed modular jars.
- `jlink` builds a stripped runtime (`--strip-debug --no-man-pages --no-header-files
  --compress=zip-6 --vm=server`). `--vm=server` keeps only the VM the launcher starts: the release JDK
  (Liberica) also carries the client and minimal VMs, which jlink copies by default (22 MB in 0.21.0). `--strip-native-commands` is deliberately **omitted** so `bin/java`
  survives for the AOT training step; the helper deletes `bin/` afterward.
- jpackage `<javaOptions>` (mirrored into `javafx:run` so dev == prod) set the heap/GC caps,
  the texture-pool safety net, and the per-OS Prism pipeline.

### JNA's native library (`$APPDIR/native`)

Before training, `aot_build.java` copies JNA's `jnidispatch` for the build's platform out of the image's own runtime
into `$APPDIR/native` (`Contents/app/native` on macOS, `lib/app/native` on Linux, `app\native` on Windows), and the
launcher passes `-Djna.boot.library.path=$APPDIR/native`. Without it JNA unpacks the library from its module into a
temp folder and loads that fresh file at every launch, and the keychain client (JNA, since 0.23.0) is built while
JavaFX starts: on macOS a newly written library is checked before it may load, which cost 78 ms before `start()` and
62 ms of first paint (packaged builds, M5 Mac, 12 interleaved runs, 2026-12-06). The Developer ID step signs it with
every other Mach-O file. `jna.nounpack` is deliberately not set, so a missing copy only means JNA unpacks one, as
before. `JnaDispatchStagingTest` pins the option and the copy; `AotTrainerOptionsTest` keeps the trainer's option the
same as the launcher's.

### AOT cache (JDK 25 Leyden)

The training launch uses a seeded config directory (a `settings.json` and a session naming three generated
files) and passes one of them as the FILE argument, so settings deserialization, file load, a grammar and
first paint are all in the cache; it no longer launches `--new-file` on an empty config.

Measured on the packaged Linux app image (2026-11-28, master `e27188d5c`, Xvfb with software rendering, a fresh
config directory and a Java file argument per launch, five launches each): the first window maps in **1.01–1.05 s
with the cache and 1.54–2.05 s without it** (the `-XX:AOTCache` line removed from `lib/app/Editora.cfg`), so the
106 MB `editora.aot` (about 42% of the 251 MB image) saves about half a second, a third of start-up. Resident
memory 6 s after the window maps is 617–647 MB with it and 654–718 MB without.

The build is **two-phase**: phase 1 jlinks an `APP_IMAGE` with `-XX:AOTCache=$APPDIR/editora.aot`
baked into the launcher `.cfg`; then [`scripts/aot_build.java`](../scripts/aot_build.java) trains
a full-GUI cache against the image's own runtime (a real window renders, settles ~2.5 s, then
`System.exit` via `-Deditora.aotTrainExit`), writes `editora.aot`, strips `bin/`, and either
copies the image or wraps it into the installer.

It is **failure-tolerant by default** — on a display-less machine training is skipped and the build
ships without the cache (a missing `-XX:AOTCache` just starts normally under `AOTMode=auto`) — but
never *silently*: `aot_build.java` reports the trainer's exit code on stderr, raises a GitHub
`::error` annotation naming the target, and writes a row into the job summary. **`EDITORA_REQUIRE_AOT=1`
turns that report into a build failure**, and `release.yml` sets it, so a release tag never ships an
uncached target. On Linux CI the helper auto-wraps training in `xvfb-run`. The win is ~28% /
≈300–480 ms faster cold start (it's JavaFX scene/control/CSS class loading, which is why a *headless*
trainer gives ≈0). Cost: the cache is ~72 MB.

**Adapter caching is deliberately off** (`-XX:+UnlockDiagnosticVMOptions -XX:-AOTAdapterCaching`, on
the packaged launcher *and* the trainer — `AotTrainerOptionsTest` fails the build if either side drops
them). The cache archives generated machine code, and the call adapters in it are compiled for the CPU
that trained it: v0.13.0 shipped adapters carrying AVX-512 (EVEX) register spills from a Xeon runner,
which any CPU without AVX-512 refuses with `SIGILL` — 4 launches in 6 on a Raptor Lake desktop, on a
different thread each time. The JVM maps such an archive without complaint, so **CI cannot catch this**;
the instructions are legal on the machine that generated them. Turning the adapters off costs nothing
measurable (first paint 1024 ms without them, against 1704 ms with the whole cache disabled).

### Per-OS Prism pipeline

Set via the `${prism.pipeline}` property in the `os-mac`/`os-windows`/`os-linux` profiles and
passed as `-Dprism.order`:

- **macOS** = `mtl,es2,sw` — the **Metal** pipeline, JavaFX 27's default, fixes
  render-to-texture glitches on Apple silicon; es2/sw are fallbacks.
- **Windows** = `d3d,es2,sw` — must keep Direct3D.
- **Linux** = `es2,sw`.

JavaFX 27 requires JDK 25+, matching Editora's JDK baseline.

### Trying LibreFX (`-Dlibrefx`)

`-Dlibrefx` builds and runs Editora on [LibreFX](https://github.com/palexdev/LibreFX) (`io.github.palexdev`), a
third-party OpenJFX 27 build with reworked text rendering and a GTK 4 glass for Wayland, in place of OpenJFX:

```sh
./mvnw -Dlibrefx javafx:run
```

It is a trial switch, never used for releases. The JavaFX Maven group is the `javafx.groupId` property, so no other
dependency may bring its own `org.openjfx` jars (exclude them, as AtlantaFX and jsvg-javafx do). On Linux it sets
`prism.order` to `vk,gl,es2egl,sw`: under LibreFX's GTK 4 glass, Editora's usual `es2` is the GLX pipeline and
crashes the first `Stage.show()`. The 2026-12-09 trial and its verdict, "not now", are in
[librefx-trial-2026-12-09.md](librefx-trial-2026-12-09.md).

## Runnable fat jar (`-Pfatjar`)

```
mvn -Pfatjar package      # → target/Editora-<version>.jar, run with java -jar
```

Bundles JavaFX (classes + natives) for **the build host's platform only** and runs from the
classpath via the non-`Application` `com.editora.Launcher` main class. The profile deletes
`target/classes` first (the same stale-class hazard as `-Pdist`) but deliberately leaves the rest of
`target/` alone: the release workflow runs it right after `-Pdist` and still needs `target/dist`. A single all-platforms jar
is impossible (JavaFX's macOS/Linux x64 and arm64 natives share filenames and collide), so the
release CI builds one fat jar per runner.

## Bundled user guide

Release builds carry the user guide as HTML, so **Help ▸ Documentation** works offline and shows the docs of
the version that is running. The source is [`user-docs/`](../user-docs/README.md); the HTML is made by the
website's own Astro build, so it is the website's pages exactly, styles, search and all.

- **Rendering.** A local build does it itself. Its `render-app-docs` step (`scripts/RenderAppDocs.java`,
  `generate-resources`) runs the website's `scripts/build-app-docs.mjs` into `.docs-site/` when the copy is stale:
  the contents of `user-docs/` or `pauta.json`, the version in `pom.xml` or the website checkout's commit changed
  (a fingerprint in `.docs-site.stamp`). About 20–35 s when it renders, a second when it doesn't. It needs an
  `editora-website` checkout (`-Deditora.website.dir`, else `$EDITORA_WEBSITE`, else the first `editora-website`
  folder beside this checkout or beside one of its parents) with `npm ci` done, and Node on the PATH; without
  them it prints one line and the build has whatever copy it had. It never fails the build and is skipped on CI.
  Command titles come from the sources but are not in the fingerprint, so a string change alone does not
  re-render: `-Ddocs.render=force` does; `-Ddocs.render=skip` turns the step off. By hand, in `editora-website`:
  `node scripts/build-app-docs.mjs --editora <Editora checkout> --out <Editora checkout>/.docs-site`. The script
  runs the generators against that checkout (the guide, the command pages, the Pauta page), builds only this
  version's docs with no analytics (`EDITORA_APP_DOCS=1`), copies the pages, the styles and the pictures they
  use, and indexes them with Pagefind. About 60 MB, most of it the 1,600 command pages and the screenshots.
- **Packaging.** `pom.xml` copies `${docs.site.dir}` (default `.docs-site/`, git-ignored, outside `target/` because
  `-Pdist` runs `clean`) into the jar at `com/editora/docs-site/`. No folder, no copy: a local build without it
  behaves as before and every docs link goes to the website. The release workflow's `docs-site` job renders it
  once from the website's `master` and every build leg downloads it before `-Pdist`, so the installers and the
  fat jar carry it. The experimental Native Image build does not.
- **Serving.** `com.editora.web.AppDocs` serves the copy from `127.0.0.1` (port 47831 when free, so the page keeps
  its theme between runs, any free port otherwise) with the JDK's HTTP server, started on the first docs link.
  The link opener (`ExternalLinks`) turns every link into this version's docs (Help, the palette's per-command
  help, Settings' *Help for*, Pauta Conformance) into the local address, off the FX thread. The pages use
  absolute paths, which is why they are served rather than opened as `file:` pages, where search could not load
  its index either. A path the copy lacks (News, Features, an older version) is redirected to the website.
  **Help ▸ Online Documentation** opens the website's copy directly.
- The copy is used only when its `app-docs.json` names this build's release version.
- **Development builds say so.** When a `-SNAPSHOT` build sends a docs link to the website because it has no copy,
  or a copy for another version, the status bar says why and points here (`status.docs.notBundled`,
  `status.docs.otherVersion`). `clean` keeps `.docs-site/`, which lives outside `target/`.

## Licences in the artifacts

Every build carries the licence material; nothing has to be added by hand.

- **Inside the application jar** (so in the jlink image behind every installer, and in the fat jar):
  `META-INF/editora/LICENSE` and `META-INF/editora/NOTICE` — copied from the repository root by a
  `<resource>` entry in `pom.xml`, not duplicated in `src/` — plus
  `META-INF/editora/licenses/Apache-2.0.txt` and each font family's
  `com/editora/fonts/<family>/OFL.txt`.
- **Fat jar:** the shade profile drops the per-dependency `META-INF/LICENSE` duplicates, merges every
  dependency `NOTICE` into one `META-INF/NOTICE` (Apache-2.0 §4(d)) and puts Editora's MIT licence at
  `META-INF/LICENSE`. The texts of the other third-party licences (BSD, EPL, GPL+CE) are not bundled
  as files; `NOTICE` names each library, its licence and where to find it.
- **Plain files:** the tarball (`LICENSE`, `NOTICE` beside `install.sh`, copied into the install
  directory), the AppImage (`usr/share/licenses/editora/`) and the experimental Native Image
  archives.
- **Installers:** `aot_build.java` passes `--license-file LICENSE` for `.deb` (it becomes
  `/opt/editora/share/doc/copyright`), `.rpm` (with `--linux-rpm-license-type MIT`) and `.msi` (a
  licence page in the wizard). Not for `.dmg`: jpackage would turn it into a click-through agreement
  on the disk image, which cannot be tested off a Mac.

`NOTICE` must name every runtime dependency declared in `pom.xml` by `groupId:artifactId`
(`NoticeCoverageTest`). Transitive dependencies are listed by hand — run
`mvn dependency:list -DincludeScope=runtime` when you bump one that brings new ones.

## App icon / branding

The source logo is `branding/editora-icon.svg`. Window-icon PNGs live in
`resources/com/editora/icons/`; native-installer icons `branding/editora.{icns,ico,png}` are
generated from the SVG and passed to jpackage via `${jpackage.icon}` (set per-OS in the
profiles). Regenerate after editing the SVG.

See also: [dependencies.md](dependencies.md) for the vendored/forked deps, and
[release.md](release.md) for cutting a release.

## Experimental closed-world build

`-Pnative` is an isolated [StaticFX/GraalVM experiment](native-image-staticfx.md), with its own
metadata and acceptance evidence. Its separate best-effort release jobs do not alter jlink,
jpackage, the AOT trainer or the required JVM release matrix.
Do not combine it with `dist` or `fatjar`; use clean builds when changing profiles.

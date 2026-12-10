# jr evaluation (2026-12-08)

A commenter in the r/JavaFX thread about Editora suggested distributing it with
[jr](https://github.com/jarrunner/jr): "a 600KB executable binary" that downloads the JDK
and the jar, or a GraalVM native library, and swaps its own exe on update.

**Verdict: jr is well built, but it is not a good fit for shipping Editora.**

Evaluated against jr v1.6.1 (released 2026-12-08) by reading its source and docs, and
comparing with Editora v0.30.1's release assets. jr was not run: it publishes no Linux
binary, and running an untrusted binary on the Mac was out of scope.

## What jr is

A launcher of about 600 KB for Windows and macOS, written in Java and compiled to native
code through TeaVM and C (llvm-mingw on Windows, Apple clang on macOS).

- The app gets its own exe (or macOS binary and `.app`) with its name, icon and version; the
  launch settings are stored inside it. jr-maven-plugin builds it.
- On first run it looks for an installed Java that fits, or offers to download a Temurin JRE
  into jbang's cache folder, checked against its SHA-256.
- On Java 25 and newer it keeps an AOT cache for each jar, built on the first run.
- `-Xjr:update` replaces the exe, binary or `.app` from an update file with channels
  (stable, beta).
- `jvm=dll` runs the JVM inside the launcher's process, so the app shows under its own name.
- 1.5.0 added running an app's GraalVM native-image library inside jr's process.

The engineering is good: Windows API bindings are generated from the real system headers and
checked by the C compiler, there are Windows and POSIX test suites, and the README is honest
about size costs.

## Why it doesn't suit Editora

1. **It doesn't make the download smaller.** Editora's fat jar is 121 MB. With jr a user gets
   the 0.6 MB exe, plus that 121 MB jar, plus a JRE of about 45 MB fetched on first run: about
   the same as today's 166 MB MSI, just split into pieces.
2. **We'd lose the pre-built startup cache.** Editora ships an `editora.aot` trained in CI,
   worth about 0.5 s on cold start (see [building-and-packaging.md](building-and-packaging.md)).
   jr builds the cache during the user's first real session instead, so the first launch is
   slower and there is no cache until then.
3. **macOS gets worse.** jr signs only ad hoc (no developer identity) and re-signs the `.app`
   when it installs it, which would replace Editora's Developer ID signature and
   notarization. Its own docs say a browser download is blocked, so installs go through
   `curl`, and every update counts as a new program, so macOS may ask for permissions again.
4. **Windows gets worse too.** jr's suggested install is `curl.exe` precisely because it
   skips the SmartScreen and Gatekeeper download checks. Editora goes the other way: a signed
   MSI, winget, a Homebrew cask, Sigstore attestations and GPG `.asc` files. A self-replacing
   exe also conflicts with installs that MSI or winget manage.
5. **Weaker update checks.** An update is verified only by a SHA-256 taken from an update file
   on the same server over HTTPS (`SelfUpdate.java`); there is no signature. The JRE it
   downloads has no JavaFX, so the jar must carry it (as Editora's per-platform fat jars do).
6. **No Linux support.** jr releases no Linux binary; Linux users would keep the
   deb/rpm/AppImage/tar packages as they are.
7. **Things Editora already has.** The jpackage launcher already runs the JVM in the app's own
   process under its own name, the bundled runtime pins the Java version, and the startup
   cache is already shipped.
8. **Maturity.** About a year old, 17 stars, no forks, essentially one maintainer. It builds on
   its own TeaVM fork (`0.17.0-jr.1`) and changes fast (four releases since 2026-12-01).

## Where jr does make sense

Small command-line tools or utilities, mostly on Windows, where shipping 150 MB is out of
proportion and users already have Java installed.

## An idea worth keeping (separate from jr)

**Jar-only updates.** The bundled runtime rarely changes, so a future Editora updater could
download just the app jar instead of a full installer. The catch: the AOT cache only matches
the classpath it was trained on, so an update would have to retrain it or ship a new one.
This belongs with the deferred self-update work (today Editora shows how to update, from
#2003), not with jr.

# LibreFX trial (2026-12-09)

Should Editora run on [LibreFX](https://github.com/palexdev/LibreFX) instead of OpenJFX? This is a hands-on trial on
Linux: build it, run it, compare the text, measure it.

**Machine:** Debian 13, GNOME on Wayland, GTK 4.18.6, NVIDIA RTX 4080 (driver 620.70), one 3840×2160 monitor at
1.25 fractional scale (text scaling 1.25), JDK 25.0.5 (Temurin). **Builds:** OpenJFX 27.0.1.1 (what Editora ships)
vs LibreFX 27.3 (published to Maven Central on 2026-12-09). **Editora:** master at 5a07d8717 plus the build
profile below (branch `exp/librefx`).

## Verdict

**Not now.** On this Linux machine LibreFX gives Editora no visible text improvement on the GPU (the glyphs are
the same as OpenJFX's at 1x), costs time (typing +19 % FX time and +30 % allocation per key in the headless probe,
startup +8 % median), crashes with Editora's current Linux pipeline setting, and changes Editora's size for every
GNOME Wayland user with fractional or text scaling. It is also one developer's build, on Maven Central for a week,
with macOS untested by hand.

What it does do better: its software renderer draws text much like its GPU renderer (3.5x closer than OpenJFX's),
which would make the headless screenshots and FX tests look like the real app, and its GTK 4 glass follows the
Wayland monitor scale like native apps do.

Worth a second look when it has tagged releases and some users, and after a Windows test, where the README claims
the biggest text change (DirectWrite) and which this trial could not cover. The `-Dlibrefx` profile makes that a
one-flag retest.

## What LibreFX is

A build of OpenJFX 27 by one developer (Alessandro Parisi, `palexdev`), under the same license (GPL v2 with the
Classpath Exception). The module and package names are OpenJFX's; only the Maven group differs
(`io.github.palexdev`). Versions 27.1, 27.2 and 27.3 are on Central; the GitHub repository has no releases, 4 stars,
and the README says macOS "builds and passes the unit tests, but nobody has checked it by hand". `javafx.web` and
`javafx.media` are not published (Editora uses neither).

What it changes, as the README describes it and as found in the jar:

- **Text:** grayscale antialiasing, hinting and positions matched to GTK 4 (Linux) and DirectWrite (Windows),
  HarfBuzz/DirectWrite shaping, variable fonts, numeric weights, and a software renderer that draws text like the
  GPU ones.
- **Linux windows:** a new GTK 4 glass (`com.sun.glass.ui.gtk4`, 298 classes, written in Java over FFM, so no new
  native library), chosen on Wayland when GTK 4.14+ is present, with new Prism pipelines `vk` (Vulkan), `gl` and
  `es2egl` (also FFM). On X11, or with `-Dglass.platform=gtk`, it is OpenJFX's GTK 3 glass with fixes.
- The native libraries in the Linux jar are OpenJFX's (same names, same dependencies, slightly larger).

## The build profile

`-Dlibrefx` (a property-activated profile, so it also works with `-P`-free commands such as `javafx:run`):

```sh
./mvnw -Dlibrefx javafx:run
./mvnw -Dlibrefx -Pdist package
```

- The JavaFX group is now the property `javafx.groupId` (default `org.openjfx`); the profile sets it and
  `javafx.version=27.3`.
- AtlantaFX and jsvg-javafx now exclude their own `org.openjfx` jars. On the default build that changes nothing (our
  declarations already won; `dependency:tree` is byte-identical), but on LibreFX they would have put a second copy
  of each JavaFX module on the path.
- On Linux a second profile, `librefx-linux`, sets `prism.order=vk,gl,es2egl,sw`. See the crash below.

## Findings

### 1. Crash: Editora's `prism.order=es2,sw` kills LibreFX under GTK 4

Editora passes `-Dprism.order=es2,sw` on Linux (the os-linux profile, mirrored in the packaged launcher). An
explicit order replaces LibreFX's own default, which depends on the glass: `vk,gl,es2egl,sw` under GTK 4, `es2,sw`
under GTK 3. Under GTK 4 `es2` is the GLX pipeline (`X11GLFactory`), and the first `Stage.show()` dies:

```
(process): Gdk-WARNING **: gdk_gl_context_make_current() failed
#  SIGSEGV (0xb) ... Problematic frame: C [libc.so.6+0xbae0d]
j  com.sun.glass.ui.gtk4.wrappers.GtkWidget.setVisible(Z)V
j  com.sun.glass.ui.gtk4.Gtk4Window._setVisible(JZ)Z
...
j  com.editora.ui.WindowManager.buildWindow(...)
```

Every other combination ran for 25 s without an error or a warning that OpenJFX does not also print: LibreFX's
default (`vk`), `es2egl`, `gl`, `vk` with `sw` fallback, and GTK 3 (`-Dglass.platform=gtk`) with `es2` or `vk`.
The profile therefore sets the GTK 4 order on Linux. Upstream, an unusable pipeline should fail over to the next
one rather than crash the JVM; worth an issue on LibreFX.

### 2. Scale: Editora draws at half the size on this screen

| | OpenJFX 27.0.1.1 (GTK 3 on XWayland) | LibreFX 27.3 (GTK 4 on Wayland) |
| --- | --- | --- |
| Screen output scale | 2.5 | 1.25 |
| Screen in JavaFX units | 2457 × 1382 | 3072 × 1728 |

OpenJFX's GTK 3 glass takes its scale from `Xft.dpi` (240 here, 96 × 2.5: GNOME folds the 1.25 text scaling into
XWayland's DPI). LibreFX's GTK 4 glass takes the Wayland monitor scale, 1.25, as native GTK 4 apps do. LibreFX is
arguably right, but every Linux user on GNOME Wayland with fractional scaling or text scaling would see Editora
change size on the switch, and the text-scaling factor would no longer reach Editora at all.
`-Dglass.gtk.uiScale=<n>` overrides it on both.

The window content is also 17 px shorter under GTK 4 for the same requested window size (673 vs 690 px at 1x):
GTK 4's client-side title bar comes out of the content area.

### 3. Text: same glyphs on the GPU, better software rendering

Pictures: one Java file in the editor (`scripts/screenshots` harness, light theme), taken as scene snapshots, so
they show what each pipeline draws, not what the compositor does afterwards. "Text pixels" are pixels that are not
background in either picture.

| Pair | Text pixels changed | Mean difference on text (0–255) |
| --- | --- | --- |
| OpenJFX GPU (`es2`) vs LibreFX GPU (`vk`), comment block, 1x | 2.2 % | 0.51 |
| OpenJFX software vs LibreFX software, 1x | 59.5 % | 20.3 |
| OpenJFX software vs OpenJFX GPU (aligned) | 95.3 % | 26.3 |
| LibreFX software vs LibreFX GPU (aligned) | 92.9 % | 7.5 |

- **On the GPU, at 1x, the glyphs are the same.** The only changes are where text runs start after a style change
  (the code after `package`/`import`, the menu titles after the first few): LibreFX's quarter-pixel positions. The
  comment block is identical. (`diff-full-gpu1x.png`: black is identical, white is changed.)
- **LibreFX's software text is about 3.5x closer to its GPU text** than OpenJFX's is. That matters for Editora in
  two places: the website/guide screenshots and the FX tests render headlessly in software, and a user whose GPU
  pipeline fails falls back to software (the "software rendering" warning in `WindowManager`).
- Not measured: Windows (DirectWrite, where the README claims the biggest change), macOS, fractional scales other
  than through the snapshot, and on-screen captures after the compositor.

![OpenJFX vs LibreFX, editor text at 1x, 3x zoom](librefx-trial-2026-12-09/cmp-gpu1x-code.png)

![OpenJFX vs LibreFX, menu and tabs at 1x, 3x zoom](librefx-trial-2026-12-09/cmp-gpu1x-chrome.png)

### 4. Performance

`scripts/perf-ab.sh`, 3 reps a side, interleaved, headless with the **software** pipeline (the probe cannot
drive a GPU window). Rows more than 10 % worse beyond the run-to-run spread (▲), and the notable rest:

| Metric | OpenJFX | LibreFX | Change | Spread | |
| --- | ---: | ---: | ---: | ---: | --- |
| typing-2000.fx_ms_per_key | 5.92 | 7.05 | +19 % | 14 % | ▲ |
| typing-2000.fx_alloc_kb_per_key | 2895 | 3757 | +30 % | 2 % | ▲ |
| hl-79000.load_fx_ms | 954 | 1122 | +18 % | 13 % | ▲ |
| scroll-20000.fx_alloc_kb_per_step | 2362 | 2608 | +10 % | 3 % | ▲ |
| typing-2000.dispatch_us | 2254 | 2599 | +15 % | 23 % | ▲? |
| memory.open_fx_ms_per_tab | 222 | 251 | +13 % | 28 % | ▲? |
| open-20mb.longest_stall_ms | 478 | 562 | +18 % | 44 % | ▲? |
| bare-2000.control_fx_ms_per_key | 3.46 | 3.77 | +9 % | 4 % | |
| idle, find, save, memory per tab | | | within ±6 % | | |

Typing, highlighting and scrolling all lay out text, and LibreFX's README says a word it has not shaped before costs
about twice as much (cached layout is as fast). Over Editora's per-project rule (>10 % worse = fix or justify) this
alone blocks adoption. The GPU pipelines may differ; they were not measured.

### 5. Startup

`scripts/measure-startup.sh -n 7` on the real display, a scratch config, `--no-session`, one Java file:

| Variant | Median first paint | Min |
| --- | ---: | ---: |
| OpenJFX 27.0.1.1, GTK 3, `es2` (today's Linux app) | 2021 ms | 1834 ms |
| LibreFX 27.3, GTK 4, `vk`, scale 1.25 | 2187 ms (+8 %) | 2111 ms (+15 %) |
| LibreFX 27.3, GTK 4, `vk`, `-Dglass.gtk.uiScale=2.5` | 2162 ms (+7 %) | 2115 ms |

The extra time is in toolkit start (`fx-start` +175 ms: the GTK 4 glass and Vulkan set up over FFM) and in showing
the window (`window-shown` +150 ms), not in drawing more pixels: forcing the 2.5 scale costs nothing more.

## Risks of adopting it

- **One maintainer, days old on Central.** 27.1–27.3 all appeared within a week; no GitHub releases, no issue
  history to judge. Editora would depend on one person tracking OpenJFX's security and bug fixes, on top of the
  RichTextFX and Flowless forks Editora already maintains.
- **macOS untested by hand** (the README's words), and Editora relies on the mac glass (`MacAppMenu`,
  `MacOpenFiles`) and the Metal pipeline.
- **Linux behaviour changes for every Wayland user:** new window code (GTK 4, client-side decorations), a new
  renderer (Vulkan), a different UI scale, and no automatic fallback to GTK 3.
- **Pipeline order is now per-glass,** so Editora's single `prism.order` per OS is no longer enough on Linux
  (finding 1). `RenderPipeline`'s software-fallback check still works (it asks `ConditionalFeature.SCENE3D`).

## How this was measured

- Runs: `java --module-path target/classes:<runtime classpath> -m com.editora/com.editora.Launcher` with the
  javafx:run options and a scratch `user.home`, for each build and pipeline, 25 s each, logs diffed against the
  OpenJFX run.
- Pictures: `scripts/screenshots/Shoot.java` with two local-only hooks not in the branch (a `editora.shotScale`
  property for 1x shots and `SHOT_JAVA_OPTS` to run on the real display with `-Dglass.platform=gtk|gtk4`).
- Perf: `scripts/perf-ab.sh` (headless, software pipeline, 4 pinned cores), the baseline worktree at the profile
  commit built without `-Dlibrefx`, the new side built with it.
- Startup: `scripts/measure-startup.sh` on the real display.

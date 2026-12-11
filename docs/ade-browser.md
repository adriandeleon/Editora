# ADE: a browser pane the agent can use (plan, 2026-12-10)

Status: plan, nothing built. adl took all six recommended decisions on 2026-12-10 (see [Decisions](#decisions)).

## Problem

In the ADE, the loop for a web app stops at the browser. On 2026-12-10, adl asked the Claude Code CLI agent to review
and run a Spring Boot app. It wrote the code, started the app on port 8081 and checked it with `curl`. Then:

1. **The agent cannot see the page.** It checks status codes and greps HTML. A broken layout, a script error in the
   console or a form that does nothing all pass a `curl`.
2. **The user cannot see it in the ADE.** They switch to their own browser and type the port.
3. **Nothing links the two.** The user cannot point at what they see, and the agent cannot show what it checked.

Claude Code Desktop, Codex, Cursor and Air all close this loop with a browser the agent can drive and the user can
watch (compared in [harness-ui-comparison-2026-12-06.md](harness-ui-comparison-2026-12-06.md), where "an
agent-driven browser" was rated L and left for when web projects became a focus). With the ADE as a full agent harness,
the Running section ([ade-side-panes.md](ade-side-panes.md)) finding the agent's apps, and Editora's tools offered to
ADE chats, web projects are now that focus.

## Goal

- A **Preview** pane in the ADE shows a page: an app the chat runs, a URL the agent opened, or any URL typed in.
- The agent in that chat can drive the same page through Editora's MCP tools: open a URL, read it, click, type, take
  a screenshot, and read the console and network.
- The user and the agent see the same page. The user can take over at any time.
- Nothing is added to Editora's install, and nothing runs until the pane or a browser tool is first used.

Non-goals:

- A general web browser in Editora: no bookmarks, history UI, extensions or password manager.
- Replacing the HTML Live Preview or the HTTP Client. They keep working as they do; the Preview pane can show the
  Live Preview's URL (see [Links to the rest of Editora](#links-to-the-rest-of-editora)).
- The IDE window. The pane and tools are the ADE's first; the IDE's agent panel can get the tools later (D5).
- Safari. Firefox comes after Chromium, through WebDriver BiDi (see [Firefox](#firefox)).

## What the others do

| Product | Browser | Agent tools |
| --- | --- | --- |
| Claude Code Desktop | A built-in browser pane with tabs, and dev-server previews from a launch file | Navigate, read page, find, click and type, screenshots, console, network, JavaScript |
| Codex (desktop) | Attaches the user's Chrome | Through the attached browser |
| Cursor | A built-in browser tab | Navigate, click, type, screenshot, console |
| VS Code | Simple Browser (a webview, no tools); Playwright MCP as an add-on | Playwright MCP's tools, in a separate browser window |
| IntelliJ / Air | JCEF (Chromium in Swing) for previews | Air: through its own browser tool set |

The pattern: one Chromium the agent drives over the DevTools protocol, shown to the user in or next to the app.

## Engine

Four ways to get a browser, compared:

| Option | Size added | Fidelity | Agent tools | Fits JavaFX |
| --- | --- | --- | --- | --- |
| JavaFX `WebView` (`javafx.web`) | The Linux jar alone is 48 MB compressed (26.0.1), mostly WebKit | WebKit on JavaFX's release cycle; no WebGL | No DevTools protocol: every tool hand-made through `executeScript` | Yes |
| JCEF (Chromium Embedded) | Hundreds of MB per platform | Chromium | DevTools protocol | No: Swing only, through `SwingNode` |
| **Drive the user's installed Chromium over the DevTools protocol (CDP)** | **None** | **The browser the user tests in** | **The protocol has them all** | **Frames drawn in an `ImageView`** |
| External only (system browser, or the agent's own Playwright MCP) | None | Full | Only if the user installs Playwright MCP | No pane: the user and agent do not share a view |

**Recommended: CDP with the user's own Chromium-family browser** (Chrome, Edge, Chromium, Brave, Vivaldi). Most
users have one: adl's machine has Chrome and Edge, and `web/Browsers` already detects them on all three OSes. CDP
needs only a WebSocket, which the JDK's `java.net.http.HttpClient` has, so the work adds no dependency. Everything
the pane and tools do goes through a `BrowserEngine` interface, so a second protocol can sit behind it (see
[Firefox](#firefox)). Safari has no protocol Editora can use.

`javafx.web` was also ruled out by the native-image build, which leaves WebView out
([native-image-staticfx.md](native-image-staticfx.md)), and by running pages inside Editora's JVM: a heavy page would
share the editor's heap and UI thread.

### Firefox

Firefox dropped its CDP support for **WebDriver BiDi**, the W3C protocol Puppeteer and Selenium now use for it. BiDi is
also a WebSocket (Firefox started with `--remote-debugging-port`), so it adds no dependency either. It covers almost
everything the plan needs:

| Need | CDP (Chromium) | BiDi (Firefox) |
| --- | --- | --- |
| Open, back, forward, reload | `Page.navigate` … | `browsingContext.navigate`, `traverseHistory`, `reload` |
| Click, type, keys | `Input.dispatch*` | `input.performActions` |
| Screenshot | `Page.captureScreenshot` | `browsingContext.captureScreenshot` |
| Console | `Runtime.consoleAPICalled`, `Log` | `log.entryAdded` |
| Network | `Network.*` | `network.beforeRequestSent`, `responseCompleted`, `fetchError` |
| Size presets | `Emulation.setDeviceMetricsOverride` | `browsingContext.setViewport` |
| Elements by role and name | `Accessibility.getFullAXTree` | `browsingContext.locateNodes` with the accessibility locator; the tree built in the page |
| **Live frames for the pane** | **`Page.startScreencast`** | **None.** The pane polls `captureScreenshot` while the page changes |

The gap is the live view: without a screencast, the Firefox pane would be noticeably less smooth (a few frames a
second while something moves) and costs more CPU while on screen. The agent's tools work the same on both.

So Firefox is milestone B6, after the Chromium version has had use: a BiDi `BrowserEngine`, Firefox found by
`web/Browsers`, and a setting to pick the engine when both are installed (D6). A user with only Firefox gets the
preview from B6 on; before it, they get "Open in your browser" and no browser tools.

## Design

### The browser process

- **One per app, started on first use**, when a Preview pane first shows a URL or the agent first calls a browser
  tool. It is not started at launch, and not on an IDE-only start (`AdeClassesNotLoadedTest`).
- **Its own profile**, a folder under the config directory (`ade-browser/profile`), never the user's real profile.
  The agent never sees the user's cookies, logins or extensions. Clearing it is a button in Settings.
- **Headless by default** (`--headless=new`). The pane draws its frames. **Pop out** restarts the target in a visible
  window of the same profile, for DevTools or a long session; the pane says "Shown in its own window" until it is
  closed.
- **Started with** `--remote-debugging-port=0 --user-data-dir=<profile>`, then the port read from the profile's
  `DevToolsActivePort` file. The WebSocket listens on loopback only. Downloads are off
  (`Browser.setDownloadBehavior deny`) unless D4 says otherwise.
- **Ended** when the last ADE window closes, when idle for 10 minutes with no Preview pane shown (the idle-release
  rule of #2207), or on quit. The process tree is ended the same way the terminal's is.

### One tab per chat

Each chat gets its own target (tab) in the shared process, made on first use and closed when the chat is archived,
released or deleted. A tool call from a chat acts on its tab only. Two chats testing two apps don't fight over one
page. The relay that serves a chat's MCP tools learns its chat id when the session starts (an argument on the relay
command, which the ADE already builds per chat), and the router passes it to the browser tools.

### The Preview pane

A new side pane, `AdePreviewPane`, on the stripe after Run (`tool.adePreview`). It follows the shown chat like the
folder panes do:

- **An address row:** back, forward, reload, the URL (editable; Enter goes), and Pop out. A host the chat may not open
  yet shows the [site rule](#which-sites-the-agent-may-open) instead of loading.
- **The page:** CDP screencast frames (`Page.startScreencast`, JPEG, sized to the pane, every frame while it changes)
  drawn in an `ImageView`. Mouse, wheel and keys go back as `Input.dispatchMouseEvent` and `Input.dispatchKeyEvent`;
  text input and IME as `Input.insertText`. The cursor follows the page (`Overlay`/cursor events where the browser
  sends them).
- **Size presets:** Fit, Mobile (375 × 812), Tablet (768 × 1024), Desktop (1280 × 800), through
  `Emulation.setDeviceMetricsOverride`.
- **A console strip**, folded by default, with the tab's console errors and failed requests and a count on the stripe
  icon, so the user sees what the agent will read.
- **"The agent is driving"**: while a browser tool call runs, a thin bar says so, and input from the user is held
  until it ends. The user can press Stop to take over, which cancels the tool call.
- **Empty states:** no chat, no page yet ("Open a URL, or ask the agent to open your app"), no browser found
  ("Editora needs Chrome, Edge or Chromium for the preview. Open in your browser instead"), the browser exited.

The screencast runs only while the pane is on screen and the window is not minimised. Off screen, the tab keeps
running but sends no frames.

### The agent's tools

Added to Editora's MCP tools (`McpToolCatalog`), offered with the rest of Editora's tools
([the tools fix](ade-sessions.md)). Each acts on the calling chat's tab:

| Tool | What it does | Notes |
| --- | --- | --- |
| `browser_open` | Open a URL in the chat's tab; wait for load or a timeout | Follows the site rule |
| `browser_read` | The page as text: title, URL, then the accessibility tree with a `ref` per element, cut to a size | From `Accessibility.getFullAXTree` |
| `browser_find` | Elements matching a text or role, with refs | |
| `browser_click` | Click a ref (or x, y) | Scrolls it into view first |
| `browser_type` | Type into a ref; `submit` presses Enter after | Refuses password fields (D3) |
| `browser_key` | Press keys (Tab, Escape, shortcuts) | |
| `browser_screenshot` | The page, or one ref, as an MCP image result | Sized down to a cap |
| `browser_console` | Console messages since the last call, errors first | |
| `browser_network` | Requests since the last call: method, URL, status, time; failed ones first | No bodies by default |
| `browser_resize` | Apply a size preset | |

Not in the first version: running arbitrary JavaScript in the page (`Runtime.evaluate`). It is powerful and easy to
misuse; it can come later behind its own setting.

The MCP image result (`{"type": "image", "data": …, "mimeType": "image/png"}`) is new to `McpTools`, which returns only
text today.

Page content is data, not instructions. Every tool result that carries page text starts with one line saying so; the
appended prompt from the tools fix gets one more sentence about it.

### Which sites the agent may open

- **Without asking:** loopback (`localhost`, `127.0.0.1`, `[::1]`, `*.localhost`), the ports the Running section lists
  for the chat's folder, and `file://` inside the chat's folder.
- **Anything else asks once per host per chat**: a permission card in the transcript ("Let the agent open
  example.com?" with Allow once, Allow for this chat, Deny). The card goes through the same path as the agent's other
  permission requests. A host the user types in the address row is allowed for the chat.
- **Never:** `file://` outside the folder, `chrome://` and other browser-internal pages, and the DevTools endpoint.
- The rules hold across the chat's tab only; another chat asks again.

### Links to the rest of Editora

- **Running section:** each row's Open shows the URL in the Preview pane. Shift+Open, or the menu, opens the system
  browser as today.
- **Transcript links:** a `localhost` link in an agent message opens in the Preview pane; other links open the system
  browser, as today.
- **HTML Live Preview:** an HTML file's preview can open in the Preview pane as well as in a browser; the live-reload
  server is the same.
- **IDE:** "Open in IDE" is not relevant to pages. A source-map link from a console error (`file.js:42`) opens the
  file in the IDE.

## Performance and memory

- **Cost to the user only on use:** no process, thread or class is loaded until the first preview or browser tool.
- **One browser process per app.** Each extra chat's tab adds about what a Chrome tab costs. Measure it and the
  process's baseline in B1, and add it to [ade-lsp-memory-2026-12.md](ade-lsp-memory-2026-12.md)'s budget.
- **Frames:** decode off the FX thread; at most one frame waiting at a time (drop the older); sized to the pane, not
  the screen; ack each frame (`Page.screencastFrameAck`) only after drawing, so a slow pane slows the browser instead
  of queueing.
- **No per-frame work on the FX thread** beyond setting the image. Check it with the FX pulse guard tests.
- **A/B** of ADE startup, and of transcript streaming with a preview on screen, more than 10 % worse = fix or justify.

## Milestones

Each is one PR against `feat/ade`.

| | What | Done when |
| --- | --- | --- |
| B1 | `BrowserEngine` (CDP over `java.net.http` WebSocket), the process (find, start, profile, port, end), one target per chat | A test starts headless Chrome, opens a test page from a local server, reads its title; the process ends with the app; memory measured |
| B2 | Preview pane: address row, screencast, input, size presets, empty states | An app from the Running section shows and can be clicked and typed in; no frames while hidden |
| B3 | Agent tools: open, read, find, click, type, key, screenshot (MCP image result) | A `FakeAcpAgent` turn opens a test page, clicks a button and reads the changed text |
| B4 | Console and network: tools, the pane's strip, the stripe count | A page's thrown error shows in both |
| B5 | Site rule and permission cards; Pop out; links from Running, the transcript and the HTML preview | A non-loopback host asks once per chat; a denied host does not load |
| B6 | Firefox: a WebDriver BiDi `BrowserEngine`, the pane by polled screenshots, the engine setting | The B1–B5 tool tests pass against headless Firefox too |

Tests run against a real headless Chromium when one is found (CI's Linux runners have Chrome) and skip with a reason
when none is. The CDP message layer is pure and tested with recorded messages.

## Risks

- **CDP changes between Chrome versions.** Use only the stable domains (Page, Runtime, Input, DOM, Accessibility,
  Network, Emulation, Target, Browser) and test against the oldest Chrome in the support window.
- **No Chromium installed.** The pane says so and offers the system browser; the tools say so to the agent.
- **Managed Chrome.** Enterprise policy can block remote debugging. Same message as no Chromium, with the reason.
- **Wayland and HiDPI.** Frames at the pane's pixel size times the output scale; input coordinates scaled back.
- **Agent on an untrusted page.** Prompt injection through page text. The data-not-instructions line, the site rule
  and no JavaScript tool limit it; they do not remove it.

## Decisions

| # | Question | Decision (adl, 2026-12-10: the recommendation) |
| --- | --- | --- |
| D1 | Engine: CDP with the user's Chromium, or `javafx.web`? | CDP. No install growth, real fidelity, tools for free. |
| D2 | Headless with frames in the pane, or a visible browser window beside Editora? | Headless in the pane, plus Pop out. One view shared by user and agent, inside the ADE. |
| D3 | May the agent type into password fields? | No. The user types those; the agent is told the field is the user's. Test logins go in the app's seed data. |
| D4 | Downloads in the agent's tab? | Off. A download asks the user, and saves to the chat's folder. |
| D5 | Also in the IDE's agent panel? | Later. The tools work there once the IDE offers them; the pane is the ADE's first. |
| D6 | Firefox: when, and which engine wins when both are installed? | B6, after the Chromium version. Chromium by default (smoother pane); a setting picks Firefox. |

---
title: "Running requests & responses"
description: "Running one request or a file, results on the request lines, the response view, failed requests, Run All results and request history."
category: Run & debug
order: 13
---

Part of the [HTTP client](/docs/http-client).

| Action | Command | Emacs key | Other keymaps |
| --- | --- | --- | --- |
| Run the request at the caret | `http.runRequest` | `C-c C-c` (or the gutter ▶) | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+Alt+R |
| Run every request in the file | `http.runFile` | `C-c C-r` | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+Alt+Shift+Enter |
| Cancel the running request | `http.cancelRequest` | `C-c C-k` | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+Alt+K |
| Select environment | `http.selectEnvironment` | (palette, Env pill or status bar) | — |
| Show or hide the results after request lines | `http.toggleInlineResults` | (palette) | — |
| Copy the request as a curl command | `http.copyAsCurl` | (Copy as cURL icon) | — |
| Turn a curl command on the clipboard into a request | `http.importCurl` | (palette) | — |
| Open the response body in its own tab | `http.openResponseInTab` | (Open in tab icon) | — |

The **Emacs key** column is the default Emacs keymap; **Other keymaps** gives
the chords the CUA, Sublime Text, VS Code and IntelliJ IDEA keymaps bind (— where
none does). On macOS those mostly use ⌘ for Ctrl; the
[keybindings reference](/keybindings) lists every keymap.

![An .http file with a GET request and its response handler, and the response pane beside it: a Run button, a 200 OK status pill, the response picker, Body, Headers, Request and Notes tabs, and the formatted JSON body](/screenshots/docs/http-response.png "Running a request: the response opens beside the file.")

In the other keymaps, Run Request is `Ctrl+Alt+R`, Run All is
`Ctrl+Alt+Shift+Enter` and Cancel is `Ctrl+Alt+K` (`Option+Cmd+R`,
`Option+Cmd+Shift+Enter` and `Option+Cmd+K` on macOS in the CUA, Sublime and VS
Code keymaps). The caret can be anywhere in a request's section, its
`###` line included. **Run File** and the editor's right-click menu on a `.http`
file run its requests too. While a request runs, its ▶ turns into a ■; click it
to cancel.

A `.http` file doesn't have to be saved to send requests. An untitled one uses
the project's environment files, and its responses are kept when you save it. A
request that needs the file's folder (a body file, a `>>` target, `$dotenv`) is
not sent until the file is saved. Requests from a remote (SFTP) file can't run
from this machine yet; Editora says so instead of sending them.

The response appears as the `.http` file's own **preview**, in the same
Editor / Split / Preview view every other rich file type uses, so the response
sits beside the request that produced it. Running a request from the gutter ▶
opens the split automatically, and the view mode is remembered per file. Switch
views with `view.togglePreview` and `view.toggleSplitPreview`, or the floating
3-mode toggle at the top right. Escape in the response view goes back to the
editor, and the body, headers and Request text answer your keymap's movement
and copy keys (`M-w`, `C-n`, `M->` in Emacs).

## Results on the request lines

After a request runs, its method and URL line shows how it went, after the
text: `200 OK · 83 ms · ✗ 1 of 3 tests`, `404 Not Found · 1 ms`,
`Connection refused` or `Not sent`. The status is in the outcome's colour,
failed tests and script errors are red, and passing tests show quietly
(`✓ 3 tests`). The gutter ▶ takes the colour of the outcome too: amber for a
4xx, red for a 5xx, a failure or failed tests, and the accent colour for a 3xx;
a success keeps the green ▶.

- Click a result to show that response (an Editor view switches to Split);
  hover it to see when it ran.
- The text is drawn after the line, never added to it: it isn't copied,
  searched, saved or undone.
- The results come from the file's [history](#history), so they are back when
  you reopen the file. A result stays while the method and URL line reads as it
  did when the request ran; edit that line and the result goes. Editing the
  headers or the body keeps it.
- A cancelled request leaves the previous result, since it isn't kept in
  History.

**Show results after each request line**, in the HTTP Client section of
**Settings → Web**, turns them off (on by default), as does
**HTTP: Toggle Results After Request Lines**.

## The response view

The response view has one header row, a row of tabs, and the tab's content.

**The header row** holds **Run**, with the Run key beside it, then the status
as a coloured pill (`200 OK`), the time and size (`32 ms · 44 B`), the
environment the request was sent in, and the **History** picker. Hover the
status for the full status line and when the request was sent. **Run** sends
the request the shown response came from again, found by its name (or its
method and URL) even if the file changed since; it turns into **Cancel** while
a request runs.

**The tabs** are:

| Tab | What it shows |
| --- | --- |
| **Body** | The response body (the default tab) |
| **Headers** | The protocol and status (`HTTP/2 200 OK`), then the headers as a name and value table, with their count on the tab |
| **Tests** | The request's [tests](/docs/http-client-scripts), the scripts' log and any error; the count reads passed of total, red when one failed |
| **Request** | The request as it was sent, variables filled in, and the address a redirect ended at |
| **Notes** | The warnings (unresolved variables, skipped scripts, headers that couldn't be sent, a redirect to another host that carried custom headers) and the files `>>` wrote; the count is amber when there is a warning |

Headers, Tests and Notes show only when they have something in them. A run
opens on **Tests** when a test or a script failed, and on **Body** when the
request got no response; warnings never switch tabs. Otherwise a tab you picked
stays across runs while the response has it. The arrow keys, Home and End move
between tabs. In the Headers table, right-click to copy a value, a header or all
of them; the copy key copies the selected rows (`http.copyHeaderValue`,
`http.copyAllHeaders`).

**The actions** sit at the end of the tab strip as icons: **Wrap** (long body
lines, `http.toggleResponseWrap`; the Request tab always wraps), **Copy as cURL**, **Open in tab** and
**Save response**. Their tooltips show their keys. **Clear** is in the **⋯**
menu. In a narrow panel the History picker narrows first, then the time and size
hide, then History moves to a second row; the icons fold into the ⋯ menu, and
then the tabs show only their counts.

**The body** is decoded from gzip or deflate and laid out by its type:

- JSON is pretty-printed with a 2-space indent, one field or array element per
  line (`"id": 42`), and `[]` / `{}` for empty ones. NDJSON shows one value per
  line, and **Save response** and **Open in tab** give a body sent as
  `application/x-ndjson` the `.jsonl` extension, so it opens as
  [JSON Lines](/docs/languages#supported-languages).
- One-line HTML is indented, one block element per line, with inline text kept
  on its block's line (`<h1>Not Found</h1>`). `pre`, `script`, `style` and
  comments are kept exactly; HTML the server already indented is left as it is.
- One-line XML is indented.
- An image is shown as a picture, with a caption (`PNG · 160 × 160 · 858 B`), a
  checkerboard under transparent pixels, and **Fit** / **100%**
  (`http.imageFit`, `http.imageActualSize`). Fit, the default, only ever
  scales a picture down.
- Other binary bodies are summarised.

The layout is only for the view: **Save response** and **Open in tab** have the
body exactly as received. Responses over 50 MB are cut, and the view says so.

**Copy as cURL** produces a command for bash or zsh that is safe to paste and
reproduces what was sent, including file bodies, forms, Digest auth and
redirects, multipart part types and the HTTP version, also for a response
restored from history. **Import cURL** reads a curl command from the clipboard
(a browser's "Copy as cURL", `curl.exe` or a `$ curl` line from a README) into the active `.http` file, or into a new tab when
no `.http` file is active; body lines the format would not send (from a `>`,
`<>` or `###` line on) become comments, so a pasted command never adds a
handler. **Save response** writes the body exactly as
received (an image saves as the image); the status-and-headers text is the
second choice in the dialog.

## Before, during and after a run

- **Before the first run**, and after **Clear**, the Body tab says what Run will
  send ("Run will send **Get a user**", the request at the caret), shows the Run
  key, and lists the file's requests. Click one, or move to it and press Enter,
  to run it.
- **While a request runs**, the status reads "Sending Get a user… 1.2 s"
  ("Sending 3 of 10: …" in a Run All), with a thin progress line under the
  header row. The Body tab shows a **Previous** row ("Previous: 200 OK ·
  16:42:31 · Get a user") instead of the old body; click it to see that response.
- **After Cancel**, the status reads "Cancelled after 4.2 s", the Previous row
  comes back, and History shows that response selected.
- **While a trust prompt waits** (for [secrets](/docs/http-client#secrets-and-trusted-folders) or
  [scripts](/docs/http-client-scripts#what-a-handler-may-do)), the panel says "Waiting for your answer…",
  with no clock: nothing has been sent yet, and the time starts when you answer.
  Cancelling while the prompt is open goes back to what was shown before.

## When a request fails

A request that got no response opens on the Body tab with a card:

- a title naming what went wrong: **Connection refused**, **Host not found**,
  **Host unreachable**, **Timed out**, **Certificate problem**, **Secure
  connection failed**, **Connection closed**, **Not an HTTP server**, **Invalid
  URL**, **Not sent** or **Pre-request script did not run**;
- the explanation, as a sentence you can select and copy, such as
  "Connection refused — is a server listening on …?";
- **Run again** and **Copy as cURL** (off for a request that was never sent),
  plus **Show script output** when a pre-request script did not run.

## Run All results

After a Run All, a list of its requests sits between the header row and the
tabs.

- **The title line** gives the outcome as a coloured pill ("3 of 10 failed",
  "All 10 succeeded", "Cancelled · 2 of 4 ran"), "tests failed in 2 requests" in
  red when any did, and how long the run took. **Only failures** keeps the
  requests that failed, weren't sent or had a failed test
  (`http.toggleOnlyFailures`), and the chevron collapses the list.
- **Each row** shows the status (the code, "failed" or "not sent"), the
  request's name with its method and path, its time, and its tests (`✗ 2/3`,
  `✓ 3` or `—`).
- **Selecting a row** shows that response in the tabs. The first failed
  request, else the first whose tests failed, is selected when the run ends.
  Enter or a double-click goes to the request in the editor; right-click to
  **Run again**, **Copy as cURL** or **Go to request**
  (`http.runSelectedAgain`, `http.goToSelectedRequest`).

The list takes at most about 40% of the panel and scrolls on its own. It goes
away at the next run and on **Clear**. A cancelled Run All keeps and lists the
requests that had finished.

## History

The **History** picker in the header row holds the file's recent responses,
each with its request's name and time. The last 10 are saved in Editora's config
folder and come back when you reopen the file. Saved bodies are capped at 1 MB,
and the values of credential headers (Authorization, cookies, and headers named
like tokens, secrets, API keys and passwords) are masked, and so is any value a
run read from `$processEnv`, `$env` or `$dotenv`. A request marked
`# @no-log` is never saved. **HTTP: Show Response History…**
(`http.showHistory`) opens the picker from the keyboard, and **HTTP: Run Shown
Request Again** (`http.runShownAgain`) sends the request of the past response
shown. **Clear**, in the ⋯ menu (`http.clearHistory`), empties the file's
history, saved copy included. The history follows a renamed or moved file, is
removed with a deleted one, and is shared by every window showing the file.
**Export Configuration** includes it only when you tick "Include HTTP response
history".

Cookies last for one run: Run All shares them between its requests, and a
request run on its own starts without any.

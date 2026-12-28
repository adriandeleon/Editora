# ADE: the `apply_changes` agent tool (design, 2026-12-27)

Status: built with this document. It is step 3 of the "dev loop" work: step 1 loads an agent's Java edits into a
debugged program ([ade-debugger.md](ade-debugger.md) §2h), step 2 shows when a running app is behind its source and
restarts it ([ade-side-panes.md](ade-side-panes.md), "Changed since it started", "Restart").

**The gap.** After an edit, an agent cannot tell whether the app it is about to test runs that edit. It guesses: it
starts a second copy on another port, kills a process by name, or tests the old code.

**The tool.** One call after a set of edits: *make what runs here run my edits, and tell me when it does.*

| Argument | Meaning |
| --- | --- |
| `app` | The app's name or process id. Only needed when several apps are behind. |
| `force` | Restart although no source file changed: a `.env`, a dependency. |
| `timeout` | Seconds to wait until the restarted app is up (60; at most 600). |

## What it does

1. **A program under the folder's debugger** (no `app` named). Java files changed since the session started, or since
   the last call, are handed to it as an edit is (`ProjectServices.javaSourceWritten`), and the call waits for the
   replace to end and answers its outcome. This also catches a file a shell command changed in the middle of a turn,
   which the chat only hears of when the turn ends. The user's setting decides: with hot code replace *manual* or
   *off* nothing is loaded and the answer says so. A program that cannot take edits is named; `debug_stop` and a new
   debug run are the way.
2. **Running apps**, as the Run pane lists them. An app that reloads itself needs nothing. An app that is behind and
   that Editora can restart is restarted as the pane's Restart does. When several are, none is: the answer names them
   and asks for `app`. An app Editora did not start (the agent's shell, a terminal) is named as behind, and left alone.
3. **Waiting.** The app is up when it listens on the ports it listened on before; on other ports, once those stay for
   three seconds; and when it listened on none, once it has run for two seconds, which the answer says is no proof
   that it is ready. An app that ends instead is an error, with its exit code and the end of its output.

Nothing is counted while no call runs, so the tool costs nothing until it is used.

## Decisions

- **One tool, not three.** Restart, list and reload tools would leave the agent the choice this tool exists to make.
- **It asks.** The Editora Agent asks before a restart, with the app and how many files changed; "Allow for this chat"
  covers that app only. In the MCP catalog it is a tool that runs code, so a client asks as for `debug_test`, and a
  session whose limits forbid running commands does not have it. Loading edits into a debugged program asks nothing in
  the Editora Agent: that already happens by itself after each edit.
- **It never stops what Editora cannot start again.**
- **Every client gets it**, in an IDE window too. There it restarts that window's Run console; a program in that
  window's own debugger takes edits when a file is saved, as before, and the answer says so.

## Where it lives

`mcp.AppCalls` decides and words the answer, for the Editora Agent (`harness.AppTools`) and the MCP catalog alike. The
bridge has three calls: `runningApps`, `restartApp` and `applyToDebugged`. `ui.AdeAppCalls` answers the first two for a
folder's windowless bridge and for a window's, from the ADE's own `AdePaneServices`, or, with no ADE window, from one
that knows the IDE windows' runs only.

## Limits

- It takes the same count as the pane, with the same blind spots: the whole folder counts, and an app Editora cannot
  read a start time for is never "behind".
- "Up" means listening, not healthy: there is no health check.
- Applying edits in an IDE window's debugger is not started from here.

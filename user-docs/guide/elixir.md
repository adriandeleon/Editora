---
title: "Elixir"
description: "ElixirLS for code intelligence and debugging, running Mix projects, Phoenix apps and ExUnit tests."
category: Languages
order: 5
---

Elixir gets code intelligence and debugging from ElixirLS, the server and
debugger in one, and runs with Mix.

![lib/shelf.ex in the editor, a defmodule with its moduledoc, and the Structure panel listing the Shelf module's functions: main, checkout, parse_quantity and the private parse_or and format](/screenshots/docs/lang-elixir.png "An Elixir module and its outline in the Structure panel.")

## Language server

Elixir's language server is ElixirLS (see
[language servers](/docs/lsp#servers-are-auto-detected-never-bundled)); it is
installed with the debugger, as described under [Installing
ElixirLS](#installing-elixirls).

Phoenix's templates, EEx (`.html.eex`, `.leex`) and HEEx (`.heex`), are
[HTML templates](/docs/html) whose Elixir is coloured as Elixir, and so is the
Elixir inside an Elixir file's `~H` and `~L` sigils.

## Running

*Run File* (`file.run`: `C-c r` in the Emacs keymap, Ctrl+Shift+B (⌘⇧B on macOS) in VS Code) in a Mix project (the
nearest folder with a `mix.exs`) runs, in the project's folder:

- a test file (`…_test.exs`): `mix test` on it;
- another script (`.exs`): `mix run script.exs`, with the project loaded.
  Mix's own configuration files, such as `mix.exs` and `config/*.exs`, get no
  ▶;
- a module (`.ex`): the project, `mix run` (with `--no-halt` when its
  application starts a supervision tree, which runs until you stop it);
- a module of a **Phoenix** app (`:phoenix` among the dependencies in
  `mix.exs`): its web server, `mix phx.server`, on the port the app's own
  configuration sets (4000 unless it says otherwise).

Mix compiles the project and its dependencies, which runs their code, so
Editora asks you to [trust the folder](/docs/workspace#trusted-folders) first.
A file outside a Mix project runs with `elixir file`.

## Tests

**Run Test at Caret** (`test.runAtCaret`) in a test file runs only the test or
`describe` at the caret (`mix test file:line`), and its results fill
[Test Results](/docs/build-tools#test-runner) test by test. Debugging a test is
described under [Debugging](#debugging).

## Debugging

Elixir is debugged with ElixirLS (the debugger of VS Code's ElixirLS
extension), which runs a Mix task with your project's modules under Erlang's
debugger. **Debug: Start / Continue** (`debug.start`: `C-c C-d d` in the Emacs
keymap, F5 in the VS Code, CUA and Sublime Text keymaps, Shift+F9 (⌃D on macOS) in the IntelliJ IDEA keymap) or **Debug File** in a
Mix project (a folder with a `mix.exs`):

- on a test file (`…_test.exs`) runs `mix test` on it. **Debug Test at Caret**
  (`test.debugAtCaret`) runs only the test or `describe` at the caret
  (`mix test file:line`);
- on another script (`.exs`) runs it with the project loaded, `mix run
  script.exs`;
- on a module (`.ex`) runs the project, `mix run` (with `--no-halt` when its
  application starts a supervision tree, which runs until you stop it);
- on a module of a **Phoenix** app runs its web server, `mix phx.server`: open
  a page in the browser, and a breakpoint in a controller, a LiveView or a plug
  stops while that request waits. The server runs until you press **Stop**.

Breakpoints stop in your project's modules and tests, with their variables.
ElixirLS runs Mix tasks only, so a script outside a Mix project isn't debugged:
Editora says so, and *Run File* runs it with `elixir`. Debug asks the same
trust question as Run File. The first debug run of a project compiles it and
its dependencies first, which can take a minute or more; the compiler's output
shows in the Debug console meanwhile. Pressed while Elixir's language server is
still starting, Debug waits for it first (the status bar says so): both start
from the one ElixirLS install, and ElixirLS's debugger fails when it starts
beside it. On a busy machine ElixirLS's debugger sometimes stops while it
starts, before your program runs (a race in ElixirLS itself): Editora starts it
again once, and the Debug console says so.

## Installing ElixirLS

Editora finds ElixirLS as set on the **Elixir (ElixirLS)** card of **Settings →
Debugging** (its `debug_adapter.sh`, or the unpacked release folder), else in
its own install, else in VS Code's ElixirLS extension. The card's **Install…**
downloads ElixirLS 0.31.1, which is also Elixir's
[language server](/docs/lsp). ElixirLS needs Elixir and Erlang on your `PATH`;
its first start compiles it, which takes a minute or two. Debian and Ubuntu
split Erlang into packages: the debugger needs `erlang-debugger`, and the first
start needs `erlang-dev` (`sudo apt install erlang-dev erlang-debugger`).

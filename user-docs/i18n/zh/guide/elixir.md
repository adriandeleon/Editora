---
title: Elixir
description: "用 ElixirLS 获得代码智能和调试，运行 Mix 项目、Phoenix 应用和 ExUnit 测试。"
source: ebb2422c9752
---

Elixir 的代码智能和调试来自 ElixirLS（服务器和
调试器合为一体），并用 Mix 运行。

![编辑器中的 lib/shelf.ex，一个带有 moduledoc 的 defmodule，结构工具窗口列出 Shelf 模块的函数：main、checkout、parse_quantity 以及私有的 parse_or 和 format](/screenshots/docs/lang-elixir.png "一个 Elixir 模块及其在结构工具窗口中的大纲。")

## 语言服务器

Elixir 的语言服务器是 ElixirLS（见
[语言服务器](/docs/lsp#servers-are-auto-detected-never-bundled)）；它
与调试器一起安装，如[安装
ElixirLS](#installing-elixirls) 所述。

Phoenix 的模板，即 EEx（`.html.eex`、`.leex`）和 HEEx（`.heex`），是
[HTML 模板](/docs/html)，其中的 Elixir 按 Elixir 着色；Elixir 文件中
`~H` 和 `~L` sigil 里的 Elixir 也是如此。

## 运行

在 Mix 项目（最近的带有 `mix.exs` 的文件夹）中，*运行文件*（`file.run`：Emacs 键位映射中为 `C-c r`，VS Code 中为 Ctrl+Shift+B（macOS 上为 ⌘⇧B））
会在项目的文件夹中运行：

- 测试文件（`…_test.exs`）：对它运行 `mix test`；
- 其他脚本（`.exs`）：`mix run script.exs`，并加载项目。
  Mix 自己的配置文件，例如 `mix.exs` 和 `config/*.exs`，没有
  ▶；
- 模块（`.ex`）：运行项目，即 `mix run`（如果其
  应用会启动监督树，则加上 `--no-halt`，它会一直运行直到你停止它）；
- **Phoenix** 应用（`mix.exs` 的依赖中有 `:phoenix`）的模块：
  运行其 Web 服务器 `mix phx.server`，使用应用自己的
  配置所设置的端口（除非另有设置，否则为 4000）。

Mix 会编译项目及其依赖，这会运行它们的代码，因此
Editora 会先请你[信任该文件夹](/docs/trusted-folders)。
Mix 项目之外的文件用 `elixir file` 运行。

## 测试

在测试文件中，**运行光标处的测试**（`test.runAtCaret`）只运行光标处的测试或
`describe`（`mix test file:line`），其结果逐个测试填入
[测试结果](/docs/test-runner)。调试测试的方法
在[调试](#debugging)中介绍。

## 调试

Elixir 用 ElixirLS（VS Code 的 ElixirLS
扩展所用的调试器）调试，它会运行一个 Mix 任务，让项目的模块在 Erlang 的
调试器下运行。在 Mix 项目（带有 `mix.exs` 的文件夹）中，**调试: 开始 / 继续**（`debug.start`：Emacs
键位映射中为 `C-c C-d d`，VS Code、CUA 和 Sublime Text 键位映射中为 F5，IntelliJ IDEA 键位映射中为 Shift+F9（macOS 上为 ⌃D））或**调试文件**：

- 在测试文件（`…_test.exs`）上，对它运行 `mix test`。**调试光标处的测试**
  （`test.debugAtCaret`）只运行光标处的测试或 `describe`
  （`mix test file:line`）；
- 在其他脚本（`.exs`）上，加载项目并运行它，即
  `mix run script.exs`；
- 在模块（`.ex`）上，运行项目，即 `mix run`（如果其
  应用会启动监督树，则加上 `--no-halt`，它会一直运行直到你停止它）；
- 在 **Phoenix** 应用的模块上，运行其 Web 服务器 `mix phx.server`：在浏览器中
  打开一个页面，控制器、LiveView 或 plug 中的断点
  会在该请求等待时停下。服务器会一直运行，直到你按下**停止**。

断点会在项目的模块和测试中停下，并显示其变量。
ElixirLS 只运行 Mix 任务，因此 Mix 项目之外的脚本不能调试：
Editora 会说明这一点，*运行文件*则用 `elixir` 运行它。“调试”会提出与“运行文件”相同的
信任问题。项目的第一次调试运行会先编译项目及其
依赖，这可能需要一分钟或更久；在此期间，编译器的输出
会显示在调试控制台中。如果在 Elixir 的语言服务器
仍在启动时按下“调试”，它会先等待语言服务器（状态栏会说明这一点）：两者都从
同一个 ElixirLS 安装启动，而 ElixirLS 的调试器如果与语言服务器同时启动会失败。
在繁忙的机器上，ElixirLS 的调试器有时会在
启动时、你的程序运行之前停止（这是 ElixirLS 自身的竞态问题）：Editora 会重新启动它
一次，调试控制台会说明这一点。

## 安装 ElixirLS

Editora 按以下顺序查找 ElixirLS：**设置 →
调试**中 **Elixir (ElixirLS)** 卡片上的设置（其 `debug_adapter.sh`，或解压后的发布文件夹），然后是
它自己的安装，再然后是 VS Code 的 ElixirLS 扩展。卡片上的**安装…**
会下载 ElixirLS 0.31.1，它同时也是 Elixir 的
[语言服务器](/docs/lsp)。ElixirLS 需要 `PATH` 中有 Elixir 和 Erlang；
它第一次启动时会编译自身，需要一两分钟。Debian 和 Ubuntu
把 Erlang 拆分成多个包：调试器需要 `erlang-debugger`，第一次
启动需要 `erlang-dev`（`sudo apt install erlang-dev erlang-debugger`）。

---
title: Rust
description: "rust-analyzer、用 Cargo 运行 Rust 程序和测试，以及用 CodeLLDB 调试 Rust：Rust 值和 panic。"
source: d4193b5a4da5
---

Rust 的代码智能来自 `rust-analyzer`，用 Cargo 运行和测试，
并用 CodeLLDB 调试。

## 语言服务器

Rust 的语言服务器是 `rust-analyzer`。Editora 会在 PATH 中找到它，或者
为你安装它；见[语言服务器](/docs/lsp#servers-are-auto-detected-never-bundled)。

在项目中，Rust 文件的服务器在其 Cargo 工作区中启动：即文件上方、
项目之内、其 `Cargo.toml` 带有
`[workspace]` 表的最外层文件夹。没有这样的文件夹时，它在文件自己的 crate 中启动，即
文件上方最近的 `Cargo.toml`。因此深嵌在项目中的 crate，例如
`services/api`，也能获得代码智能，同一个 crate 或
工作区的所有文件共用一个服务器。

## 运行

**运行文件**（`file.run`：Emacs 键位映射中为 `C-c r`，VS Code 中为 Ctrl+Shift+B（macOS 上为 ⌘⇧B））会运行
带有 `fn main` 的 Rust 文件，从其 Cargo 包（文件上方最近的 `Cargo.toml`）运行。
不在包中的文件不能运行；状态行会说明这一点。Editora 会保存
包中已编辑的 Rust 文件，在包的文件夹中运行 `cargo build`（对于 `examples/` 中的文件为 `cargo build --example name`），
然后运行由该文件构建出的程序：`src/bin/` 程序或示例按其自身文件运行，否则
运行包的主程序。构建和程序的输出会流式显示在
**运行**窗口中。

构建会运行包及其依赖的 `build.rs` 脚本和过程宏，
因此在某个文件夹中的第一次构建会请你
[信任该文件夹](/docs/trusted-folders)；拒绝时不会构建任何东西。
**文件: 带参数运行…**（`file.runWithArgs`）会询问程序的
参数；它们会为该文件保存，并用于之后的每次“运行文件”。

## 测试

在 `#[test]` 函数（或
`#[tokio::test]` 之类）中，**运行光标处的测试**（`test.runAtCaret`）会构建测试二进制文件（`cargo test --no-run`，
对于 `tests/` 中的集成测试加上 `--test name`），并按其路径精确地
单独运行该测试。其输出进入“运行”窗口。

在 Cargo 项目中，**运行测试**（`test.run`）会运行 `cargo test` 并填充
[测试结果](/docs/test-runner)窗口，在那里可以重新运行失败的
测试。调试测试的方法在[调试](#debugging)中介绍。

## 调试

Rust 用 [CodeLLDB](https://github.com/vadimcn/codelldb) 调试，即带有 Rust 格式化器的 LLDB，
与 VS Code 配合 rust-analyzer 调试 Rust 的方式相同。Rust 文件
从其 Cargo 包（文件上方最近的 `Cargo.toml`）调试；不在
包中时，“调试”会说明这一点。**调试: 开始 / 继续**（`debug.start`：
Emacs 键位映射中为 `C-c C-d d`，VS Code、CUA 和 Sublime Text
键位映射中为 F5，IntelliJ IDEA 键位映射中为 Shift+F9（macOS 上为 ⌃D）），或编辑器右键菜单中的**调试文件**，会根据
光标所在的位置调试：

- 在 `#[test]` 函数（或 `#[tokio::test]` 之类）中：在其测试二进制文件中
  单独调试该测试。**调试光标处的测试**（`test.debugAtCaret`）的作用
  相同。
- 在集成测试文件（`tests/*.rs`）中、测试之外：调试其所有测试。
- 在 `examples/` 中的文件中：调试该示例。
- 其他任何位置：调试包的程序。在没有程序的库中，调试该
  文件的测试。

Cargo 会先在调试控制台中构建，构建前 Editora 会保存包中
已编辑的 Rust 文件。构建会运行包及其依赖的 `build.rs` 脚本和过程宏，
因此在某个文件夹中的第一次构建会请你
[信任该文件夹](/docs/trusted-folders)，与 Cargo 任务相同；
拒绝时不会构建任何东西。“停止”会结束构建，构建失败时不会启动
任何东西。随后 CodeLLDB 会调试 Cargo 构建出的程序或测试二进制文件，并带上
用**文件: 带参数运行…** 设置的参数。**重新启动**会再次构建并运行
同一个程序或测试。

- **值**显示为 Rust 值：`String` 或 `&str` 显示为其文本，
  `Vec` 或 `HashMap` 会展开为其各项。
- **panic** 会让程序停在发生的位置：**Rust: on panic**
  [异常断点](/docs/debugging-breakpoints#exception-breakpoints)默认开启。
- **断点**支持条件、命中次数和日志消息，
  **单步执行**、**监视**和[线程视图](/docs/debugging-threads#threads-view)都可以使用。
- 开启[程序输入](/docs/debugging#program-input-in-the-debug-console)时，Editora 会为 CodeLLDB
  启动程序，因此程序可以读取在调试控制台中输入的行。
- [反汇编和内存视图](/docs/debugging-threads#disassembly-and-memory)会显示
  程序的机器码和内存，并可按指令单步执行。

![shelf.rs 暂停在第 49 行 total += subtotal 处，上面几行显示行内值，例如 item: {sku:"A-2", name:"Notebook", quantity:3, …}，下方是“调试”窗口：调用栈位于 shelf::shelf::checkout，变量中有 lines，一个大小为 2 的 Vec\<String\>，展开为 "A-1  Pencil …" 和 "A-2  Notebook …"，然后是 total、item 和 discount = None](/screenshots/docs/debug-rust-values.png "停在断点处的 Rust 程序：Vec 展开为其各项，每个 String 显示为其文本。")

[附加到进程](/docs/debugging-sessions#attach-to-process)会把 CodeLLDB 附加到
已在运行、且带调试信息构建的 Rust 程序上，支持 Linux。
“停止”会让该程序继续运行。
[附加到远程程序](/docs/debugging-sessions#attach-to-a-remote-program)可以调试另一台机器或容器中
在 `gdbserver` 下运行的 Rust 程序。
[打开核心转储](/docs/debugging-sessions#opening-a-core-dump)
会在 CodeLLDB 中打开崩溃的 Rust 程序留下的 core 文件。

## 安装 CodeLLDB

CodeLLDB 不随附。Editora 按以下顺序查找它：**设置 → 调试**中 **Rust、C 和 C++
(CodeLLDB)** 卡片上的设置（`codelldb` 程序，或
解压后的 CodeLLDB 扩展的文件夹），然后是它自己的安装，再然后是
VS Code 的 CodeLLDB 扩展（`vadimcn.vscode-lldb`），最后是 PATH。
卡片上的**安装…** 会下载 CodeLLDB 1.12.3（经 Editora 测试的版本），
适用于 Linux、macOS 或 Windows，校验其 SHA-256 校验和，并解压到
你的配置文件夹中。Cargo 和 Rust 来自 rustup；Editora 不会安装
它们。卡片上的开关**启用 Rust 调试 (CodeLLDB)** 默认
开启，[诊断](/docs/doctor)也会检查 CodeLLDB。

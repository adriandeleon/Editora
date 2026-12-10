---
title: C & C++
description: "clangd，运行 C 和 C++ 程序以及 GoogleTest、Catch2 和 doctest 测试，并用 CodeLLDB 或 GDB 调试。"
source: 0a7768471bfd
---

C 和 C++ 的代码智能来自 `clangd`，可以通过 CMake、Make 或单个文件
运行其程序和测试，并用 CodeLLDB 或 GDB 调试。

## 语言服务器

C 和 C++ 的语言服务器是 `clangd`。Editora 会在 PATH 中找到它，或者
为你安装它；见[语言服务器](/docs/lsp#servers-are-auto-detected-never-bundled)。

## 运行

在带有 `main` 的 C 或 C++ 文件上，**运行文件**（`file.run`：Emacs 键位映射中为 `C-c r`，VS Code 中为 Ctrl+Shift+B（macOS 上为 ⌘⇧B））
会像[调试文件](#debugging)那样构建程序（CMake、Make
或仅该文件），并提出同样的信任问题，然后在**运行**
窗口中运行它，带上用**文件: 带参数运行…**
（`file.runWithArgs`）设置的参数。测试文件则运行其测试（见[测试](#tests)）。

## 测试

包含 GoogleTest（`gtest/gtest.h`、`gmock/gmock.h`）、
Catch2（`catch2/catch_…`，或 Catch2 2 的 `catch.hpp`）或 doctest
（`doctest/doctest.h`、`doctest.h`）的 C 或 C++ 文件是测试文件。每个测试在
边栏中都有一个 ▶，第一行还有一个用于整个文件：

- **GoogleTest：**`TEST`、`TEST_F`、`TEST_P`（实例化时使用的
  每个值）、`TYPED_TEST` 和 `TYPED_TEST_P`。
- **Catch2：**`TEST_CASE`、`TEST_CASE_METHOD`、`SCENARIO`、`SCENARIO_METHOD`
  以及模板测试用例（每种类型）。
- **doctest：**`TEST_CASE`、`TEST_CASE_FIXTURE`、`SCENARIO` 和
  `TEST_CASE_TEMPLATE`。

由你的项目自己的宏生成的测试无法识别。

其程序会像[调试文件](#debugging)那样构建（CMake、Make 或
仅该文件），然后用测试自己的过滤器运行：GoogleTest 用 `--gtest_filter`，
Catch2 用测试名称作为测试规格，doctest 用 `--test-case`。

- **运行文件**和第一行的 ▶ 运行程序的所有测试。
- **运行光标处的测试**（`test.runAtCaret`）和测试的 ▶ 运行该测试；
  光标不在任何测试中时，运行所有测试。
- **调试光标处的测试**（`test.debugAtCaret`）以及 ▶ 菜单中的**调试此测试**
  会在 CodeLLDB 或 GDB 上调试程序，并用测试的过滤器运行。

结果会填入[测试结果](/docs/test-runner)：每个测试
通过、失败或跳过，失败的检查附带其值和所在的 section，以及
一行可打开失败位置的条目。**重新运行**、**重新运行失败的测试**和
**重新运行此测试**会先重新构建程序。Editora 不会安装测试框架；
由 CMake 的 `find_package`（或你的 Makefile）找到它们。
不运行 CTest：测试程序直接运行。

## 调试

C 和 C++ 使用与 Rust 相同的 [CodeLLDB](/docs/rust#debugging) 调试，
如果你选择了 GDB，则用 GDB 调试。**调试: 开始 / 继续**（`debug.start`：
Emacs 键位映射中为 `C-c C-d d`，VS Code、CUA 和 Sublime Text
键位映射中为 F5，IntelliJ IDEA 键位映射中为 Shift+F9（macOS 上为 ⌃D））或编辑器右键菜单中的**调试文件**会先在调试控制台中
构建程序，构建前 Editora 会保存项目中已编辑的 C 和 C++
文件：

- **在 CMake 项目中**（文件所在文件夹或其上级有 `CMakeLists.txt`），
  它会在 `build/editora-debug` 中配置 Debug 构建并构建，然后
  调试其源码包含该文件的程序，否则调试项目中唯一的
  程序。
- **在 Make 项目中**（文件上方最近的 makefile），它会在该文件夹中运行 `make`，
  然后调试构建出的程序：以文件命名的那个（在该文件夹或其
  `bin/` 或 `build/` 中），否则是唯一的那个，再否则是
  最新的那个。
- **项目之外的文件**用 `cc`（C++ 用 `c++`）以
  `-g -O0` 编译到 Editora 的缓存文件夹中。项目之外的头文件会提示
  改为打开其源文件。

CMake 和 Make 会运行项目自己的代码，因此第一次构建会请你
[信任该文件夹](/docs/trusted-folders)，与 Maven 和 Cargo 一样。用 `cc` 编译的
单个文件不会询问。构建失败时不会启动任何东西。
**重新启动**会再次构建，用**文件: 带参数
运行…** 设置的参数会传给程序。

- **值：**`std::string` 显示为其文本，`std::vector` 和
  `std::map` 会展开为其各项。
- **抛出的 C++ 异常**会让程序停在抛出它的位置：
  **C++: on throw** [异常断点](/docs/debugging-breakpoints#exception-breakpoints)默认
  开启。
- **断点**、**单步执行**、**监视**、
  [线程视图](/docs/debugging-threads#threads-view)以及
  [反汇编和内存视图](/docs/debugging-threads#disassembly-and-memory)都可以使用。

[附加到进程](/docs/debugging-sessions#attach-to-process)会列出 Linux 上正在运行的、带调试信息构建的
C 和 C++ 程序，并把 CodeLLDB 附加到你选择的那个。
[打开核心转储](/docs/debugging-sessions#opening-a-core-dump)会在 CodeLLDB 中打开崩溃程序的 core 文件。
[附加到远程程序](/docs/debugging-sessions#attach-to-a-remote-program)
可以调试在另一台机器、容器或开发板上的 `gdbserver` 下运行的程序。
使用 GDB 时，**录制执行过程**可以让你
[反向单步](/docs/debugging-values#stepping-backward)查看程序刚才做了什么。

## 安装调试器

CodeLLDB 从**设置 → 调试**中的 **Rust、C 和 C++ (CodeLLDB)** 卡片安装，
如 [Rust 页面](/docs/rust#installing-codelldb)所述。同一张卡片上有开关
**启用 C 和 C++ 调试 (CodeLLDB)**（默认开启），以及 **C 和 C++
调试器**，用于选择 **CodeLLDB** 或 **GDB**。GDB 通过它自己的
调试适配器协议模式（`gdb -i dap`）调试，需要 GDB 14 或更高版本。Editora
按同一张卡片上 **GDB 路径**的设置查找 `gdb`，否则在 PATH 中查找；找不到
时，调试会提示未找到 GDB。Editora 不会安装 GDB。

![设置 → 调试中的语言选择器设为 Rust、C 和 C++ (CodeLLDB)，下方是该卡片：启用 Rust 调试 (CodeLLDB) 已开启，启用 C 和 C++ 调试 (CodeLLDB) 已开启，C 和 C++ 调试器设为 CodeLLDB，并提示 GDB 通过自己的 DAP 模式调试（GDB 14 或更高版本），GDB 路径为空，CodeLLDB (codelldb) 路径为空并带有“浏览…”，以及检测结果 codelldb：已找到](/screenshots/docs/debug-settings-cpp.png "Rust、C 和 C++ 卡片：C 和 C++ 可以从 CodeLLDB 切换到 GDB。")

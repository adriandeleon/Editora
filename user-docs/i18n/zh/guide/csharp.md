---
title: C#
description: "csharp-ls、运行光标处的 C# 测试，以及用 netcoredbg 调试 C#。"
source: 766d1287bc0e
---

C# 的代码智能来自 `csharp-ls`，用 `dotnet test` 运行测试，并用
netcoredbg 调试。

![编辑器中带有顶级语句的 Program.cs，结构工具窗口列出 Shelf 类及其 WriteLine、ParseQuantity 和 Run 成员](/screenshots/docs/lang-csharp.png "一个 C# 程序及其在结构工具窗口中的大纲。")

## 语言服务器

C# 的语言服务器是 `csharp-ls`。Editora 会在 PATH 中找到它，或者为你
安装它；见[语言服务器](/docs/lsp#servers-are-auto-detected-never-bundled)。

## 运行

“运行文件”不运行 C# 文件。请按[调试](#debugging)中的说明调试 C# 程序，
或在[终端](/docs/terminal)中用 `dotnet run` 运行它。

## 测试

在测试项目（使用
`Microsoft.NET.Test.Sdk`、xUnit、NUnit 或 MSTest 的项目，即文件上方最近的 `.csproj`）中，
**运行光标处的测试**（`test.runAtCaret`）会运行光标所在的测试方法；光标
在类中但不在任何测试中时，运行该类的所有测试。它会在项目的文件夹中运行 `dotnet test`，并以
测试的全名作为 `--filter`，之前会提出与调试构建相同的
信任问题（见下文）。其输出进入**运行**
窗口。调试测试的方法在[调试](#debugging)中介绍。

## 调试

C# 使用 [netcoredbg](https://github.com/Samsung/netcoredbg) 调试，这是
开源的 .NET 调试器。**调试: 开始 / 继续**（`debug.start`：Emacs
键位映射中为 `C-c C-d d`，VS Code、CUA 和 Sublime Text 键位映射中为 F5，IntelliJ IDEA 键位映射中为 Shift+F9（macOS 上为 ⌃D））或
编辑器右键菜单中的**调试文件**会在调试控制台中用
`dotnet build` 构建程序（之前 Editora 会保存项目中已编辑的
C# 文件），然后调试它：

- **在项目中**，构建文件所在文件夹或其上级中最近的 `.csproj`（有
  多个时，取以文件夹命名的那个）。MSBuild 会运行
  项目自己的构建步骤，因此第一次构建会请你
  [信任该文件夹](/docs/trusted-folders)。
- **单个 `.cs` 文件**会作为 .NET 10 基于文件的应用构建和调试。
  SDK 构建它时会读取其上级文件夹中的 `Directory.Build.props` 和
  `Directory.Build.targets`，它们也是代码，因此
  也会先请求同样的信任。

拒绝信任问题时，不会构建或运行任何东西。程序在项目的文件夹中用 `dotnet` 运行，带上用
**文件: 带参数运行…** 设置的参数；其输出进入调试控制台。
你的代码没有处理的异常会让它停下，就像在 Visual Studio 中一样：**C#:
user-unhandled exceptions** [异常断点](/docs/debugging-breakpoints#exception-breakpoints)默认
开启，**C#: all exceptions** 会在每次抛出时停下。

netcoredbg 自己不记录[日志点](/docs/debugging-breakpoints#logpoints)，因此由 Editora 记录：
每次命中时程序会短暂暂停，同时把消息写入
调试控制台。

在测试项目（使用
`Microsoft.NET.Test.Sdk`、xUnit、NUnit 或 MSTest 的项目）中，**调试光标处的测试**（`test.debugAtCaret`）会运行光标所在的测试；
光标在类中但不在任何测试中时，运行该类的所有测试，
在调试控制台中以 `dotnet test` 运行。测试宿主会等待调试器，
netcoredbg 附加到它，测试在调试器下运行，因此其
断点会带着测试的值停下。测试是标记了 `[Fact]`、
`[Theory]`、`[Test]`、`[TestCase]`、`[TestMethod]` 或 `[DataTestMethod]` 的方法，
嵌套测试类中的也算。项目按上述方式构建，之前同样会提出
信任问题。**停止**会结束 `dotnet test` 运行，关闭
会话的标签页或窗口，或附加失败，也会结束它；**重新启动**会再次运行同一个
测试。

不提供附加到正在运行的 .NET 程序；
[launch.json](/docs/debugging-sessions#launchjson-configurations) 中的 `coreclr` 配置可以
按进程 id 附加。

## 安装 netcoredbg

netcoredbg 不随附。Editora 按以下顺序查找它：**设置 → 调试**中
**C# (netcoredbg)** 卡片上的设置，然后是它自己的安装，再然后是适用于 VS Code 兼容编辑器的免费 C#
扩展（`muhammad-sammy.csharp`），最后是
PATH。Microsoft 自己的 C# 扩展所带的调试器只授权用于
Microsoft 的工具，因此 Editora 不使用它。卡片上的**安装…** 会下载
netcoredbg 3.2.0-1092 并校验其 SHA-256 校验和；Samsung 没有为
Intel Mac 提供构建。Editora 不会安装 .NET SDK；它会在 PATH
和 `~/.dotnet`（Microsoft 的安装脚本放置它的位置）中查找。

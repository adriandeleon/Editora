---
title: Dart
description: "Dart 和 Flutter：来自 Dart 分析服务器的代码智能、运行文件、测试，以及在 SDK 自带调试器上调试。"
source: 204f9d1a622f
---

Editora 认识 Dart：语法着色、注释、缩进和折叠、
结构工具窗口和转到符号、代码片段、新建文件模板以及文件
图标。其余功能来自 Dart SDK，或 Flutter 内附带的 SDK：安装
其中之一，并把 `dart`（以及用于 Flutter 应用的 `flutter`）放到 `PATH` 中。

文件属于其上方最近的带有
`pubspec.yaml` 的文件夹中的**包**。`pubspec.yaml` 依赖 Flutter SDK 的包是
**Flutter 应用**；只在开发依赖中列出 `flutter_test` 的包
则不是。

## 语言服务器

<a id="code-intelligence"></a>Dart 自己的分析服务器（`dart language-server`）就是 Dart 的
[语言服务器](/docs/lsp)：提供错误和警告、补全、导航、
重命名和格式化。它在**设置 → LSP** 中的卡片是 **Dart**；
命令留空时运行 `PATH` 中的 `dart`。

`analysis_options.yaml` 可以指定分析器插件，由服务器运行它们，因此
在你尚未[信任](/docs/trusted-folders)的文件夹中，如果该文件夹有这样的文件，
服务器会等待
（见[加载项目构建的服务器](/docs/lsp#servers-that-load-a-projects-build)）。

## 运行

带有顶层 `main` 的 Dart 文件在那一行上有一个 ▶。**运行文件**
（`file.run`：Emacs 键位映射中为 `C-c r`，VS Code 中为 Ctrl+Shift+B（macOS 上为 ⌘⇧B））会运行它：

- 普通 Dart 程序用 `dart run` 运行，位于其包的文件夹中（不在包中时为文件
  自己的文件夹）；
- Flutter 应用的文件用 `flutter run -t` 运行，位于应用的文件夹中，在这台
  计算机的桌面上（`linux`、`macos` 或 `windows`），或者在
  **设置 → 调试**的 Dart 卡片上 **Flutter 设备**中指定的设备上：即
  `flutter devices` 所列出的设备 id，例如 `chrome` 或某个模拟器。

用**文件: 带参数运行…** 设置的参数会传给程序。Dart 运行
配置以同样的方式运行和调试。

![编辑器中的 bin/shelf_sample.dart，main 旁边有运行标记，结构工具窗口列出 main，“运行”工具窗口显示程序的 total 和 restock 行以及 Process finished with exit code 0](/screenshots/docs/lang-dart.png "在 Dart 程序上使用“运行文件”。")

## 测试

测试文件（`_test.dart`）在 `dart test` 下运行，在 Flutter 包中则用 `flutter test`，
其结果进入[测试结果](/docs/test-runner)。
**运行光标处的测试**（`test.runAtCaret`）只运行光标所在的 `test`、`testWidgets`
或 `group`（`--plain-name`）；在它们之外时，运行该文件的所有测试。

## 调试

**调试: 开始 / 继续**（`debug.start`：Emacs 键位映射中为 `C-c C-d d`，
VS Code、CUA 和 Sublime Text 键位映射中为 F5，IntelliJ IDEA 键位映射中为 Shift+F9（macOS 上为 ⌃D））或**调试文件**会在
SDK 自带的调试器上调试 Dart 文件：Dart 程序用 `dart debug_adapter`，
Flutter 应用的文件用 `flutter debug_adapter`，使用与“运行文件”相同的
设备。

- **断点**，支持条件，以及日志点。
- **单步执行**、**调用栈**、**变量**、监视和悬停。
- **异常**：程序会在未捕获的异常处停下，与 VS Code 相同；
  在断点列表中，**所有异常**会在每次抛出异常时停下。
- 停止位置保持在你自己的代码中：SDK 和其他包的库会被
  单步跳过。

在 `_test.dart` 文件中，**调试光标处的测试**会在 Dart（或 Flutter）的测试运行器上
单独调试光标所在的 `test`、`testWidgets`
或 `group`；在它们之外时，调试该文件的所有测试。

## 安装

Dart SDK 或 Flutter 的 SDK 会带来语言服务器和调试器：把
`dart`（以及 `flutter`）放到 `PATH` 中，或设置它们的路径。
**设置 → 调试**中的 Dart 卡片 **Dart 和 Flutter (dart debug_adapter)** 有
**dart 路径**和 **flutter 路径**字段（留空：使用 `PATH` 中的那个）、
**Flutter 设备**，以及**启用 Dart 和 Flutter 调试**。它和
设置 → LSP 中的 Dart 卡片都没有“安装”按钮。
[诊断](/docs/doctor)中有 `dart` 和
`flutter` 的行。

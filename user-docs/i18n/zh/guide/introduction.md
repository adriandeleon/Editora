---
title: 简介
description: "Editora 是什么，以及本文档的组织方式。"
source: 52736c6218ef
---

**Editora** 是一款快速、以键盘驱动、跨平台的程序员文本编辑器。
每个操作都是一个注册的命令，可以通过你选择的键位映射
（Emacs、CUA、Sublime Text、VS Code 或 IntelliJ IDEA）或模糊匹配的命令
面板来使用。它免费开源，采用 MIT 许可证。

它可以在 macOS、Windows 和 Linux 上运行，原生安装包自带 Java 运行时，
并且一切都留在本地：没有账户，没有遥测，没有分析调用。

Editora 是用 Claude Code 编写的，并受构建强制执行的护栏约束（空值
检查失败即构建错误，架构规则写成测试，每个修复都配有回归测试）：
[README](https://github.com/adriandeleon/Editora#how-its-built)
用具体数字说明了是怎么做的。

![Editora 窗口：菜单栏和工具栏，两个 Java 标签页，编辑器中是 ChordFormat.java，右侧的“结构”工具窗口列出该类的字段和方法，底部是工具窗口栏，状态栏显示分支、光标位置、语言、缩进和编码](/screenshots/docs/main-window.png "主窗口：编辑器在中间，工具窗口在两侧和底部，状态栏在它们下方。")

## 从这里开始

- **[入门](/docs/getting-started)**：安装 Editora，并学会让它用起来飞快的
  几个按键。
- **[配置](/docs/configuration)**：配置文件夹、`settings.json`，
  以及设置和会话状态是如何存储的。
- **[键位映射与键绑定](/docs/keymaps)**：切换键位映射或重新绑定任何命令。

## 按领域

以下分组与侧边栏中的分组一致。

入门：

- **[入门](/docs/getting-started)**、**[键位映射与键绑定](/docs/keymaps)**
  和 **[配置](/docs/configuration)**，
  已在上面的“从这里开始”中列出。

编辑：

- **[编辑](/docs/editing)**：多光标、自动缩进、括号、
  注释，以及各种小型文本操作。
- **[代码片段与模板](/docs/snippets-templates)**：展开样板代码并
  生成新文件的骨架。
- **[Markdown、Mermaid 与预览](/docs/markdown)**：实时预览、
  格式栏、Mermaid，以及导出为 PDF。
- **[EditorConfig](/docs/editorconfig)**：遵循项目的 `.editorconfig`。
- **[键盘宏](/docs/macros)**：录制并重放编辑操作。
- **[撤销历史](/docs/undo-history)**：跳回任意最近的检查点，
  并在崩溃后恢复未保存的编辑。
- **[图表即代码](/docs/diagrams)**：DOT 和 PlantUML 的预览与导出。
- **[智能文件预览](/docs/previews)**：JSON/YAML/TOML/XML 树、OpenAPI
  文档，以及解码后的配置文件。

代码智能：

- **[高亮、补全与拼写](/docs/languages)**：语法、支持的
  语言和自动补全。
- **[语言服务器（LSP）](/docs/lsp)**：定义、引用、诊断
  和补全。

导航：

- **[导航与搜索](/docs/navigation)**：跳转选择器、查找和
  全项目搜索。
- **[代码导航](/docs/code-navigation)**：转到符号、速览定义、
  粘性滚动和相关文件。

运行与调试：

- **[运行程序](/docs/run-debug)**：在本地、远程主机或容器中运行文件、
  项目的主类和已保存的运行配置。
- **[调试](/docs/debugging)**：在所有拥有调试适配器的语言中使用断点、单步执行、查看值、监视和
  线程，从 Java、Python 和
  JavaScript 到 Go、Rust、C 和 C++、C#、Ruby、PHP、Dart、Lua、Elixir、Bash
  和 PowerShell。
- **[构建工具](/docs/build-tools)**：Maven、npm、Cargo、Go 和 Gradle。
- **[HTTP 客户端](/docs/http-client)**：从 `.http` 文件发送请求。
- **[部署](/docs/deployments)**：项目留在本机，在 SSH 主机上运行或调试
  它。

语言：

- 某一种语言特有的内容（它的语言服务器、如何运行、如何
  调试、它的测试框架）都在它自己的页面上，例如 [Java](/docs/java)、
  [Python](/docs/python)、[JavaScript &
  TypeScript](/docs/javascript-typescript)、[Go](/docs/go) 和
  [Rust](/docs/rust)。
- **[HTML](/docs/html)**：标签编辑、链接、标记检查、HTML 语言
  服务器，以及在浏览器中的实时预览。
- **[CSS & JSON](/docs/html-css-json)**：CSS 和 JSON 语言服务器。
- **[Typst](/docs/typst)**：`.typ` 文件的实时预览和导出。

版本控制：

- **[Git](/docs/git)**：内置的 Git 集成。
- **[差异与合并](/docs/diff-merge)**：差异查看器和合并解决工具。
- **[GitHub](/docs/github)**：通过 `gh` CLI 处理拉取请求、审查和 CI 日志。

工作区：

- **[项目、窗口与文件](/docs/workspace)**：工作区、标签页、编辑器
  组、专注模式和本地历史。
- **[项目地图](/docs/project-map)**：以文件夹、文件和符号的分栏
  展示项目，还有可以并排打开的代码卡片。
- **[书签与笔记](/docs/bookmarks-notes)**：标记行并为代码添加注解。
- **[远程文件（SFTP）](/docs/remote)**：通过 SSH 编辑，并在主机上运行 Git、构建、
  语言服务器和调试器。
- **[TODO 高亮](/docs/todo)**：高亮并列出 TODO/FIXME 模式。

工具：

- **[终端](/docs/terminal)**：工具窗口中的 shell，采用编辑器的主题。
- **[服务器日志查看器](/docs/log-viewer)**：为 `.log` 文件提供严重级别高亮、跟随和筛选。
- **[CSV & TSV](/docs/csv)**：彩虹列和可编辑的网格，用于数据文件。
- **[打印与 PDF 导出](/docs/print-pdf)**：打印或导出文件、
  选区、预览或表格，带打印预览和页面设置。
- **[加密文件](/docs/encrypted-files)**：以文本形式打开和保存 GnuPG 加密的
  文件，并进行签名和验证。

自定义：

- **[主题与字体](/docs/themes-fonts)**：外观和缩放。
- **[设置同步](/docs/settings-sync)**：在每台电脑上使用相同的代码片段、缩写、
  模板、词典和快捷键。
- **[外部工具](/docs/external-tools)**：运行你自己的 CLI 命令。

集成：

- **[AI 辅助](/docs/ai)**：AI 操作和内嵌的编码智能体。
- **[MCP 服务器](/docs/mcp)**：让 LLM 智能体观察并操控编辑器。
- **[插件](/docs/plugins)**：安装和编写扩展。

帮助：

- **[常见问题](/docs/faq)**、**[故障排除](/docs/troubleshooting)**、
  **[诊断](/docs/doctor)**（Editora 所用工具的健康报告）和
  **[命令行](/docs/cli)**。

关于：

- **[Pauta 一致性](/docs/pauta)**：Editora 系列应用所遵循的准则 Pauta 的版本、
  Editora 的符合程度，以及它未按原文满足的每一条
  规则。

## Editora 内置的本指南

**帮助 ▸ 文档**（`help.documentation`）会在浏览器中打开 Editora 内置的
这份指南：与网站相同的页面，
包括图片、搜索和每个命令的页面，对应你正在运行的版本，
而且无需网络连接。命令面板中命令的页面
（在所选命令上按其底部提示的帮助键）、设置中的
帮助链接（“……的帮助”）以及 Pauta 一致性窗口也会打开它。指向它不包含的页面（例如新闻）的链接
会转到网站。
**帮助 ▸ 在线文档**（`help.onlineDocumentation`）则会打开网站上对应你版本的副本。
不带副本的构建（例如从源码构建且旁边没有网站的构建）
两者都会打开网站。

## 参考

- **[命令](/commands)**：所有命令，按领域分组。
- **[键绑定](/keybindings)**：默认的 Emacs 键位映射和另外四种。

Editora 是公开开发的。源码、问题和更新日志都在
[GitHub](https://github.com/adriandeleon/Editora) 上。

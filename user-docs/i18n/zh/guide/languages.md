---
title: 高亮、补全与拼写
description: "TextMate 语法、支持的语言、自动补全和拼写检查。"
source: 87eaca980508
---

## 语法高亮

高亮通过 tm4e 使用 **TextMate 语法**。打开文件时，
Editora 会根据其扩展名（对于 `Dockerfile` 则根据其名称）匹配一个内置语法，并逐行对文档进行词法分析。词法分析是**有状态的**，
因此块注释和 heredoc 能跨行正确高亮；它也是**增量的**，因此一次编辑只会从更改的行开始重新分析，并且不在 UI
线程上进行。标记的颜色来自当前的编辑器主题。

没有内置语法的文件不会被着色，而不是去猜测。

长行只有在开销仍然很小时才会着色。2,000 个字符或更长的行，如果拆分成超过 400 个标记，或者在高亮过程留给长行的半秒内无法完成，
就会以纯文本显示，其中的括号也不着色。长注释、长字符串或长 Markdown 段落的标记很少，因此会保留颜色。语言服务器的语义颜色
不会绘制在 2,000 个字符或更长的行上，超过 20,000
个字符的行永远不会高亮。主要由长行组成的文件会以
[查看模式](/docs/editing#read-only-and-view-mode)打开。

### 支持的语言

Editora 为以下每一项都附带了语法：

| 分组 | 语言和文件类型 |
| --- | --- |
| JVM | Java、Kotlin、Groovy（以及 Gradle 构建文件）、Scala（以及 sbt 和 Mill 构建）、Clojure（以及 EDN） |
| 系统 | C、C++、C#、Go、Rust |
| 脚本 | Python、Ruby、Elixir、PHP、Lua、Dart、JavaScript、TypeScript、JSX 和 TSX |
| Shell 与构建 | Bash 和其他 shell 脚本、PowerShell、DOS 批处理、Makefile、`justfile` |
| Web 与文档 | HTML（以及 HTML 模板）、CSS、Astro、XML 及其方言、Markdown、Typst |
| 数据与配置 | JSON、JSON Lines、YAML、TOML、INI、Java `.properties`、CSV 和 TSV、`.env`、SQL、GraphQL、Protocol Buffers、Terraform 和 HCL、Dockerfile、pip `requirements.txt` |
| 图表与请求 | Mermaid、Markwhen、Graphviz DOT、PlantUML、`.http` 请求文件 |
| 系统文件 | systemd 单元、桌面项、crontab、Caddyfile、`/etc/hosts`、`fstab`、SSH 配置、Git 配置、`.gitattributes`、`.gitignore` 和其他 ignore 文件、Debian control 文件和 changelog、APT 源、网络 `interfaces`、日志文件、diff 和补丁 |

其中两个语法只能在其他语法内部使用：一个用于 Javadoc 注释，一个用于 Markdown 文件中的 HTML。JavaScript 使用 TSX 语法，因此 `.js` 文件中的 JSX 也会高亮。

XML 也涵盖其方言：DTD（`.dtd`、`.ent`、`.mod`）、RELAX NG、
XSL-FO、Schematron、MSBuild 和 NuGet 项目文件、`.resx`、XAML、XLIFF、
属性列表、KML、GPX、DITA 等都会以 XML 打开（完整列表见
[XML](/docs/xml#language-server)）。DTD 声明（`<!ELEMENT>`、`<!ATTLIST>`、
`<!NOTATION>`，与 `<!ENTITY>` 一样）在 DOCTYPE 和 DTD
文件中都会高亮。`go.mod` 保持为纯文本，`.xhtml` 是 HTML。`.mod`、`.sch`、
`.props`、`.targets` 或 `.fo` 文件只有在其文本以 `<` 开头时才是 XML，
因此 Modula-2 模块或 KiCad 原理图会以纯文本打开。

**JSON Lines** 文件（`.jsonl`、`.ndjson`、`.jsonlines`）每行保存一个 JSON 值。每一行都按 JSON 着色，
不恰好是一个 JSON 值的行（末尾多了逗号、一行中有两条记录、一条记录拆成两行）会加下划线并说明问题所在。JSON Lines 位于 **文件 ▸ 新建** 中，
Markdown 中的
`jsonl` 围栏代码块也会着色。预览见
[智能文件预览](/docs/previews#structured-data-and-api-docs)。

状态栏和“问题”窗口按通常的写法书写每种语言的名称：XML、JSON、YAML、HTML、CSS、SQL、TOML、C++、C#、GraphQL、
PowerShell，没有语言的文件则写作“纯文本”。

HTML 模板使用 HTML 语法：Jinja、Nunjucks、Twig、Liquid、Mustache、
ERB 和 EJS 文件以 **HTML Template** 打开，`.hbs` / `.handlebars` 文件以 **Handlebars** 打开，
并具备 Editora 的 HTML 标签编辑、折叠和结构功能。以其所渲染文件命名的模板（`nginx.conf.j2`、`config.yml.erb`）
会以那个文件的语言打开。请参阅 [HTML](/docs/html#opening-html-files)。

其中许多语言都有自己的页面，介绍其语言服务器、运行、测试和调试：[Java](/docs/java)、[Kotlin](/docs/kotlin)、
[Groovy](/docs/groovy)、[Spring Boot](/docs/spring-boot)、[Scala](/docs/scala)、[Clojure](/docs/clojure)、
[Python](/docs/python)、[JavaScript & TypeScript](/docs/javascript-typescript)、
[Go](/docs/go)、[Rust](/docs/rust)、[C & C++](/docs/c-cpp)、[C#](/docs/csharp)、
[Ruby](/docs/ruby)、[PHP](/docs/php)、[Elixir](/docs/elixir)、
[Dart](/docs/dart)、[Lua](/docs/lua)、[Shell & Bash](/docs/shell)、
[PowerShell](/docs/powershell)、[HTML](/docs/html)、[CSS & JSON](/docs/html-css-json)、
[XML & pom.xml](/docs/xml)、[Markdown](/docs/markdown) 和
[Typst](/docs/typst)。YAML、TOML、Dockerfile、SQL、Terraform 和 Astro 也有语言服务器，在
[没有独立页面的服务器](/docs/lsp#servers-without-a-page-of-their-own)中介绍。

Astro 文件使用官方的 Astro TextMate 语法，包括混合的 frontmatter、HTML 和 CSS 区域。同一套语言集成还提供结构符号，
并可以连接 `astro-ls` 获得代码智能。

折叠、注释语法和自动缩进规则按语言与语法一起配置。许多没有扩展名的点文件和具名配置文件（例如
`.editorconfig`、`.gitignore` 和其他 `.*ignore` 文件）按名称匹配，因此它们也会高亮（启用时也会使用相应的语言服务器）。

### 你自己的语言

Editora 未附带的语言可以通过 TextMate 语法添加，也就是 VS Code、Sublime Text 和 shiki 使用的
`.tmLanguage.json` 文件。把语法放到[配置文件夹](/docs/configuration#config-directory)的 `grammars` 文件夹中。
在自己的 `fileTypes` 中列出扩展名的语法本身就是一种语言：相应的文件会以它打开，它也会出现在状态栏的语言选择器中。

如果需要更多功能，请运行 **语言: 编辑你的语言**
（`languages.editUserLanguages`）。它会打开 `languages.json`，首次打开时会写入一个带注释的示例：

```jsonc
{
  "languages": [
    {
      "id": "zig",
      "name": "Zig",
      "grammar": "grammars/zig.tmLanguage.json",
      "extensions": ["zig", "zon"],
      "fileNames": [],
      "lineComment": "//",
      "blockComment": ["/*", "*/"],
      "indentation": "braces"
    },
    { "id": "groovy", "fileNames": ["Jenkinsfile"] }
  ]
}
```

- `id` 使用小写。它是[你自己的语言服务器](/docs/lsp#language-servers-of-your-own)所指定的语言，
  不能是 Editora 的语言之一。
- `extensions` 和 `fileNames` 是以该语言打开的文件。你的设置优先于 Editora 的，因此在 nginx 语法上设置 `"extensions": ["conf"]` 会把 `.conf`
  文件从 INI 移到它那里。
- `lineComment` 和 `blockComment` 是**切换注释**写入的内容。
- `indentation` 为 `braces`（默认值：Enter 在 `{` 之后缩进，代码块按花括号折叠）、`indent`（Enter 保持该行的缩进，
  一行会折叠其下缩进更深的各行）或 `none`。
- 没有 `grammar` 的条目只会为已有语法的语言（Editora 的或你的）添加名称：上面的第二个条目会把 `Jenkinsfile` 以 Groovy 打开。

“设置 → LSP”会列出你的语言，并带有用于打开 `languages.json` 的 **编辑…**。
在 Editora 中保存 `languages.json` 或 `grammars` 文件夹中的语法，会重新读取它们，已打开的文件会采用新的语言；
你在状态栏中选择了语言的文件，或由 shebang 或 modeline 指定了语言的文件，则保持原来的语言。
**语言: 重新加载你的语言**（`languages.reloadUserLanguages`）在其他地方编辑后执行同样的操作。Editora 无法使用的条目会在状态栏中写出，并附上原因。
语法可以按作用域嵌入 Editora 自己的语法（`source.js`、
`text.html.basic`），但不能替换它们：`scopeName` 与 Editora 某个语法相同的语法会被拒绝。

[插件](/docs/plugins#languages-and-language-servers)也可以以同样的形式带来语言。你的优先：与插件 id 相同的你自己的语言会替换插件的语言，
你映射的扩展名或文件名归你所有，而你没有 `grammar` 的条目可以为插件的语言添加名称。“设置
→ LSP”会把插件的语言与你的语言一起列出，每一项都带有插件的名称。

### 文件名无法说明语言时

名称无法给出语言的文件（没有扩展名的脚本，或 `.txt`
文件）会从它自己的前几行获取语言：

- 第一行的 **shebang**：`#!/bin/sh`、`#!/usr/bin/env bash`、
  `#!/usr/bin/env -S bash -e`、`#!/usr/bin/env -u NAME bash`、`#!/bin/busybox sh`，
  以及 zsh、dash、ksh、mksh、ash 和 Bats 的同类写法，还有 Python（以及
  PyPy）、Node、Deno、Bun、Ruby、PHP、Lua、Groovy 和 PowerShell 解释器，
  以及 `kotlin`、`scala`、`scala-cli`（`#!/usr/bin/env -S scala-cli shebang`）、
  `clojure`、`clj` 和 Babashka 的 `bb`。版本或构建后缀会被忽略
  （`python3.12`、自由线程的 `python3.14t` 和 `python3-dbg` 都是 Python），
  `ipython`、`graalpy`、`micropython` 和 `pythonw` 也是 Python。
  Python 运行器同样算数：`#!/usr/bin/env -S uv run --script`（带内联依赖的脚本）、`pipx run`，
  以及运行 `python` 的 `poetry`、`pdm`、`hatch`、`rye` 或
  `pipenv`。`java` shebang 在其后跟有 `--source N` 时也算数
  （`#!/usr/bin/env -S java --source 25`）。
- **modeline**，在没有 Editora 认识的 shebang 时使用：前五行或最后五行中的 vim modeline
  （`# vim: ft=sh`、`# vim: set filetype=bash :`），或者第一行（有 shebang 时为第二行）的 emacs 行
  （`# -*- mode: sh -*-`、`# -*- sh -*-`）。
- **XML 声明**，在以上两者都没有指定语言时使用：以 `<?xml` 开头的文件（比如 `AndroidManifest`）是 XML。`.txt` 或 `.text`
  文件永远不会以这种方式读作 XML。
- **HTML 开头**，在以上都没有指定语言时使用：在任何空行和 `<!-- -->` 注释之后，以 `<!doctype html` 或 `<html>` 标签开头
  （大小写均可）的文件是 HTML（保存的网页、CGI 输出）。`.txt`
  或 `.text` 文件保持为纯文本。

在新文件或没有扩展名的文件中输入 shebang，会在你停止输入后切换语言。能给出语言的扩展名或名称总是优先于这两者。

要自己设置语言，请单击状态栏中的语言，或运行
**缓冲区: 设置语言…**（`buffer.setLanguage`）。这一选择会立即作用于所有依赖语言的功能：高亮、注释语法、
状态栏、标签页的文件类型图标、[语言服务器](/docs/lsp)，以及脚本的
运行 ▶。它在文件保持打开期间一直有效。

### Java 脚本

[Java](/docs/java) 页面介绍 Java 语言服务器、项目和调试。

没有 `.java` 名称的 Java 文件，例如没有扩展名的
`java --source 25` shebang 脚本，或在状态栏中设为 Java 的文件，在设置好
[Java 语言服务器](/docs/lsp)后会像 `.java` 文件一样由它提供服务：补全、悬停、大纲和语法错误。
添加导入的补全会把导入放在 `#!` 行下方，因此脚本仍然可以运行。服务器单独看待该脚本，不属于任何项目，因此它会报告语法错误，
但不报告类型错误，就像对任何项目之外的 `.java` 文件一样。这适用于本机上的脚本，而不适用于
[远程文件夹](/docs/remote)中的脚本。关于运行和调试此类脚本，请参阅[运行与调试](/docs/run-debug)。

### Scala 和 Clojure

[Scala](/docs/scala) 和 [Clojure](/docs/clojure) 页面介绍它们的语言服务器、运行和调试。

**Scala** 文件包括 `.scala`、Scala CLI 和 Ammonite 脚本（`.sc`）、sbt 构建
（`.sbt`）以及 Mill 构建（`.mill`）。Editora 理解 Scala 3 的可选花括号：
在开启代码块的行（`class Shelf:`、`def f =`、
`case x =>`、`if … then`、`for … do`、`match`、`else`）之后按 Enter 会缩进，这样的代码块从其第一行折叠到其缩进结束处，
如果有 `end` 标记则一直折叠到该标记。花括号风格的 Scala 2 代码按花括号折叠，`'symbol`
字面量不会被当作字符串的开始。

**Clojure** 文件包括 `.clj`、ClojureScript `.cljs`、共享的 `.cljc`（以及较旧的 `.cljx`）、EDN 数据（`.edn`，包括 `deps.edn` 和 `bb.edn`）、Babashka
脚本（`.bb`）以及 Leiningen 的 project.clj。

- 注释切换使用 `;;`。
- Enter 和 Tab 按 Clojure 的书写习惯缩进：调用的参数对齐到其第一个参数下方，定义或绑定形式（`defn`、
  `let`、`when`、`ns`、`with-…` 等）的主体缩进两个空格，向量或映射的元素对齐到括号之后。Tab 会把一行精确设为该缩进，
  并把缩进过深的行拉回来。
- 每个跨行的形式都可以折叠。字符串、注释、字符字面量（`\(`）和正则表达式（`#"…"`）中的括号会被跳过。
- 输入 `'` 或反引号只会插入该字符本身：它们是 Clojure 的引用符号，不是字符串定界符。
- “结构”面板列出命名空间以及顶层的 `def`、`defn`、
  `defmacro`、`defmulti`、`deftest`、`defprotocol` 和 `defrecord` 形式，函数的参数向量显示在其名称旁边。

两种语言都有代码片段、文件图标、无需语言服务器的[转到符号](/docs/code-navigation)，以及项目树 **新建 ▸** 菜单中的条目：
**语言**下的 **Scala** 和 **Clojure**，**脚本**下的 **Scala CLI** 和 **Babashka**。

### Shell 脚本

[Shell & Bash](/docs/shell) 页面介绍 Bash 服务器、ShellCheck，以及脚本的运行和调试。

以下文件会以 shell 脚本打开（bash、zsh、ksh 和 POSIX sh 共用一个语法）：

- **扩展名：** `.sh`、`.bash`、`.zsh`、`.ksh`、`.mksh`、`.command`、`.bats`、
  `.ebuild`、`.eclass`，以及以 `.bashrc`、`.zshrc` 或 `.profile` 结尾的名称。
- **启动文件**，例如 `.bashrc`、`.bash_profile`、`.bash_login`、
  `.bash_logout`、`.bash_aliases`、`.profile`、`.zshrc`、`.zshenv`、`.zprofile`、
  `.zlogin`、`.zlogout`、`.kshrc`、`.mkshrc`、`.xinitrc`、`.xprofile`、
  `.xsession`、`.bashrc.local` 和 `.zshrc.local`，以及 direnv 的 `.envrc`。
- **系统副本：** `/etc/profile`、`/etc/bashrc`、`/etc/bash.bashrc`、
  `/etc/zshrc` 以及 `/etc/zsh/` 中的文件。
- **其他名称：** `mvnw` 和 `gradlew` 构建包装器、`PKGBUILD` 和
  `APKBUILD` 软件包配方，以及 bash-completion 脚本（位于
  `bash-completion/completions` 或 `bash_completion.d` 文件夹中的任何文件）。
- 任何带有 shell shebang 或 modeline（如上所述）的文件，或者前
  20 行中有一行 `# shellcheck shell=bash`（或 `sh`、`dash`、`ksh`、`zsh`）的文件，例如被 source 的 `.inc` 文件。

shell 语法就是 VS Code 使用的那个，加上 Editora 自己的修正。命令、关键字、变量、带引号的字符串、here-doc 文本和注释都会着色；
命令的裸参数和选项是纯文本。here-doc 在其各种形式的定界符处结束（`<<EOF`、`<<-EOF`、`<<'EOF'`、`<<"EOF"`、`<<\EOF`），
`$(( … ))` 按算术表达式着色，`[[ … =~ … ]]` 的右侧按正则表达式着色，结束 `case` 模式的 `)` 不计入括号对着色。
zsh 文件使用同一个语法，因此 `${(k)map}` 这样仅 zsh 才有的语法保持为普通文本。

zsh 启动文件（`.zshrc`、`.zprofile`、`/etc/zsh/zshenv` 等）不会在 Bash 语言服务器上打开：其中没有任何内容表明它们是 zsh，
因此服务器会把它们当作 bash 检查，并把有效的 zsh 报告为错误。`.zsh` 脚本仍使用该服务器。关于 Bash 服务器，请参阅[语言服务器](/docs/lsp)；
关于运行脚本，请参阅[运行与调试](/docs/run-debug)。

### Python

[Python](/docs/python) 页面介绍 Pyright、解释器、运行和调试。

`.py`、`.pyw` 和 `.pyi` 文件以 Python 打开，任何带有 Python shebang 或 modeline（见上文）的文件也是如此。该语法涵盖当前的 Python：
带嵌套引号和格式说明符的 f-string（`f"{when:%Y-%m-%d}"`）、t-string
（`t"Hi {name}"`）、`match` 和 `case` 语句（作为普通名称或调用使用的 `match` 仍然是名称）、类型参数（`def first[T](items: list[T])`、
`class Box[T]:`）以及 `type` 别名语句。`def` 或 `class` 之后的名称按声明着色，包括 `__init__` 以及与内置函数同名的方法（`def open`），
装饰器会被识别为装饰器，从 `@property` 到 `@` 之后的任何表达式（`@buttons[0].clicked.connect`）。
数字的前缀和后缀（`0x`、`0b`、`3j`）属于数字的一部分。

有些文件以另一个名称作为 Python 打开。它们获得 Python 语法、`#` 注释、缩进和折叠，但没有 Pyright，也没有运行功能：

- **Starlark**（Bazel、Buck 和 Tilt 构建文件）：`.bzl` 和 `.star` 文件、
  `BUILD.bazel`、`WORKSPACE.bazel`、`MODULE.bazel`、`Tiltfile`，以及大写拼写的 `BUILD`
  和 `WORKSPACE`（小写的 `build` 留给 shell）。
- **Cython：** `.pyx`、`.pxd` 和 `.pxi` 文件。

SCons 构建脚本（`SConstruct`、`SConscript`）和 Python 启动文件
（`.pythonrc`、`.pythonstartup`）本身就以 Python 打开。

没有[语言服务器](/docs/lsp)时，Python 文件仍然按缩进折叠，并具有粘性滚动（请参阅[编辑](/docs/editing#python)）；结构工具窗口
列出按缩进嵌套的类、函数和方法，
[转到项目中的符号](/docs/code-navigation#go-to-symbol-in-project)可以在整个项目中找到它们。结构还会列出模块或类体所赋值的名称：
大写的名称作为常量，其他模块级名称作为变量，类体中的名称作为字段。在函数或代码块内部赋值的名称不会列出。
无论有没有服务器，def 的行都带有一个小标记，表示它是哪种 def：`async`、`property`、`classmethod`、`staticmethod`、
`abstract`、`setter`、`deleter` 或 `overload`，从 `async` 关键字和其上方的装饰器读取。

Python 项目的其他文件也会以相应的格式打开：

- **pip requirements：** `requirements.txt` 及其变体
  （`requirements-dev.txt`、`dev-requirements.txt`、`requirements.in`、
  `constraints.txt`、以 `.pip` 结尾的文件，以及
  `requirements` 文件夹中的任何 `.txt` 或 `.in` 文件）。包名、extras、版本说明符、
  环境标记、`-r`、`-c` 和 `-e` 选项以及 URL 都会着色，
  “切换注释”使用 `#`，并且只检查注释的拼写。
- **TOML：** `Pipfile`、`poetry.lock`、`uv.lock` 和 `pdm.lock`。
- **JSON：** `Pipfile.lock` 和 Jupyter 笔记本（`.ipynb`）。笔记本以其 JSON 文本打开，其预览显示单元格和输出；请参阅
  [Jupyter 笔记本](/docs/previews#jupyter-notebooks)。

### JavaScript 和 TypeScript

[JavaScript & TypeScript](/docs/javascript-typescript) 页面介绍 TypeScript 服务器、运行、测试和调试。

`.js`、`.mjs` 和 `.cjs` 文件以 JavaScript 打开，`.jsx` 以 JSX 打开，`.ts`、
`.mts` 和 `.cts` 以 TypeScript 打开，`.tsx` 以 TSX 打开。JavaScript、JSX 和 TSX
共用一个语法，因此普通 `.js` 文件中的 JSX 标记也会着色。VS Code
工作区文件（`.code-workspace`）和 Bun 的文本锁文件（`bun.lock`）以 JSON 打开。

没有[语言服务器](/docs/lsp)时：

- **折叠。** 每个 JavaScript 和 TypeScript 文件中的花括号都可以折叠。在
  JavaScript、JSX 和 TSX 文件中，跨行的圆括号也可以折叠（`return (` … `);` 块或换行的调用），
  每个写成多行的 JSX 元素也可以折叠，从其开始标签到相同缩进处的结束标签。
- **结构。** “结构”窗口列出函数、类和方法，以及值跨越多行的顶层常量，例如 `const routes = { … }`。
  像 `module.exports.formatBytes = …` 这样的赋值按其名称列出。
- **转到定义**按作用域解析名称。参数、局部的 `const`、`let` 或 `var`（包括解构的）或
  `catch` 绑定会转到其在外层作用域中的声明，导入的名称会转到其 `import` 行。只有没有任何外层作用域声明的名称，
  才会退回到文件的顶层声明和
  [符号索引](/docs/code-navigation#go-to-definition-without-a-language-server)。
- **相关文件**把 TypeScript 源文件与由它编译出的 JavaScript 及其声明文件配对：`util.ts`、`util.js` 和 `util.d.ts`（以及
  `.mts` / `.mjs` / `.d.mts` 和 `.cts` / `.cjs` / `.d.cts` 系列）。`.tsx`
  文件与同名的 `.jsx` 配对。请参阅
  [转到相关文件](/docs/code-navigation#go-to-related-file)。
- **编辑。** “切换注释”在 JSX 标记中写入 `{/* … */}`，在开始标签后按 Enter 会缩进一级（请参阅
  [编辑](/docs/editing#auto-indent)）。新文件使用 2 个空格缩进。
- **拼写检查**会读取 JSX 标签之间的文本，以及注释和字符串。

## 自动补全

补全会在你输入时出现，经过防抖处理，不占用关键路径。Java 成员补全在 `.` 之后立即触发，标识符补全则在短暂停顿后开始。
其他单词补全在前缀少于两个字符时不会触发。

- **代码缓冲区**会弹出一个合并多个来源并排序的弹出窗口：语言服务器的结果（当 [LSP](/docs/lsp) 开启时），然后是代码片段。
  按 **Enter** 或 **Tab** 接受。服务器发送的每一项都会列出
  （在 Python 中输入 `os.` 会列出该模块的所有成员）。当较慢的服务器仍在回答时，弹出窗口会在片刻后显示一行写出它的名称，例如**正在等待
  Pyright…**。完整的结果列表在本地过滤，你继续输入时过时的服务器请求会被取消。接受代码片段会开始一次制表位会话；
  接受 Java LSP 项后，即使你继续输入也可以安全地添加其导入，并与补全合为一个撤销/重做操作。
- **散文缓冲区**（纯文本和 Markdown）会显示内联**幽灵文本**，即一段淡色的后缀，按 **Tab** 接受。

用 `C-M-i` 或 `M-/` 手动触发。补全也会在语言服务器声明的触发字符上触发，因此在 HTML 中输入 `<` 或在 CSS 中输入 `:` 会弹出弹出窗口。
在弹出窗口中，**Up** / **Down** 和 `C-n` / `C-p` 移动选择，
**Esc** 或 `C-g` 关闭它。

代码弹出窗口采用 IntelliJ 风格：按种类区分的图标（类、方法、关键字、代码片段等）、高亮显示的匹配字符、加删除线的已弃用项，
以及列表旁边的**文档弹出窗口**。文档弹出窗口会自动显示，可以用 `C-q`（*编辑: 切换补全文档*）切换。
它会变宽以容纳较长的签名，在屏幕空间紧张时则在列表旁边变窄。

开关位于**设置 → 代码补全**中：一个总开关，以及按来源区分的开关，分别用于单词（散文）、代码片段和 Mermaid 关键字。
对应的命令面板命令是
`view.toggleAutocomplete` 以及各个来源的变体。

## 拼写检查

拼错的单词会显示红色波浪下划线。右键单击可获得**建议**（选择一个进行替换）、**添加到词典**或**在本次会话中忽略**。
**在本次会话中忽略**会在 Editora 关闭之前不再在任何打开的文件中标记该单词；**添加到词典**则会永久保留它。

![一个 Java 文件，其注释和字符串中拼错的单词带有红色下划线，而标识符和关键字不受影响](/screenshots/docs/spell-check.png "在代码中，拼写检查读取注释和字符串，而不读取标识符。")

检查哪些内容取决于文件类型：

- **纯文本和 Markdown** 会全部检查，但行内代码和链接地址除外；在 Markdown 中，围栏代码块、front matter、链接定义、
  HTML 标签和 lint 指令也会跳过，而链接文本和图片替代文本会被检查。
- **HTML**（以及 HTML 模板）会检查访问者阅读的文本，以及注释和 `alt`、`title`、`placeholder`、`aria-label` 和
  `aria-description` 的值。标签、其他属性以及
  `<script>`、`<style>`、`<pre>`、`<code>`、`<kbd>`、`<samp>` 和 `<var>` 的内容不受影响；包含内联 `<script>` 的行，其余部分仍会检查。
  模板表达式和标签（`{{ }}`、`{% %}`、`<% %>`）同样不受影响，在 `title` 和 `alt` 值中也是如此，注释中提到的标签名也不受影响。
  请参阅 [HTML](/docs/html#spell-checking)。
- **Typst** 会检查文档的文本以及注释。Typst 数学公式和以 `#` 指令开头的行不受影响。
- **源代码**只检查注释和字符串字面量，因此标识符不会被标记。在 shell 脚本中，命令的裸参数和选项
  （`pipefail`、包名、`-xzf`）不会被检查；带引号的字符串、here-doc 文本和注释会被检查。在 Python 中，带前缀字符串
  （`f"…"`、`rb'…'`）的第一个单词会去掉前缀后与其余部分一样检查；在 pip
  requirements 文件中只检查注释。在 JavaScript、JSX 和 TSX 中，JSX 标签之间的文本也会被检查。
- **数据和配置格式**默认关闭：JSON、JSON Lines、YAML、TOML、XML、
  CSV、INI、properties、`.env`、Git 和 SSH 配置、系统配置文件、日志和 diff。

**设置 → 拼写检查 → 文件类型** 为每种文件类型提供一个勾选框，**拼写检查: 切换此文件类型**（`spell.toggleForLanguage`）
切换当前文件的类型。`view.toggleSpellCheck` 在所有地方开启或关闭检查。

### 拼写检查命令

右键菜单中的所有内容也都是命令，因此你可以用键盘逐个处理文件中的问题。

| 操作 | 命令 | Emacs 按键 |
| --- | --- | --- |
| 下一个拼写错误 | `spell.nextMisspelling` | （面板） |
| 上一个拼写错误 | `spell.previousMisspelling` | （面板） |
| 更正光标处的单词 | `spell.correctWord` | `M-S-4`（`M-$`） |
| 将光标处的单词添加到词典 | `spell.addWord` | （面板） |
| 忽略光标处的单词 | `spell.ignoreWord` | （面板） |
| 设置文件的词典 | `spell.setLanguage` | （面板） |
| 重新加载个人词典 | `spell.reloadDictionary` | （面板） |

**更正光标处的单词**会打开一个建议列表，供你筛选和选择。
其他键位映射绑定了导航键：在 **CUA** 中，`F7` 和 `Shift+F7` 转到下一个和上一个拼写错误；在 **Sublime Text** 中，`F6` 切换拼写检查，
`Ctrl+F6` / `Ctrl+Shift+F6` 转到下一个和上一个拼写错误。

### 词典

拼写检查使用 Apache Lucene 的纯 Java **Hunspell** 引擎，没有原生依赖。应用内置英语（美国和英国）、西班牙语（西班牙和墨西哥）和法语。
默认词典在**设置 → 拼写检查**中设置。状态栏显示检查当前文件所用的词典；单击它，或运行
**拼写检查: 设置语言…**，可以为该文件指定另一个词典。选择器按名称列出语言，标记当前的语言，并有一个让文件恢复使用默认词典的条目。

你添加的单词保存在配置文件夹的 `dictionary.txt` 中。**设置 → 拼写检查**中有一个列表编辑器（`spell.manageDictionary`），
以及一个关闭个人词典的开关。在设置之外编辑 `dictionary.txt` 后，请运行**拼写检查: 重新加载个人词典**。

内置的**技术术语词典**（`config`、`async`、`middleware`、
`kubernetes` 等，以及常见的 Python 词，例如 `kwargs`、
`asyncio`、`argparse` 和 `noqa`）可防止与代码相关的词在任何语言中被标记；可以在设置中或用 `view.toggleTechnicalDictionary` 切换它。
它的 2,000 多个术语涵盖 Git（`worktree`、`unstaged`、`rebasing`）、编辑器和
UI 用词（`submenu`、`breakpoint`、`monospace`）、shell 工具（`ripgrep`、`fzf`）、
Unix 和 C（`inode`、`glibc`、`malloc`）、密码学、字体和图形
（`harfbuzz`、`grayscale`）、Java 工具链（`jlink`、`jpackage`）、语言服务器、Web、devops 和 AI 名称、它所列单词的 -ed 和 -ing 形式
（`deserialized`、`symlinking`），以及英式拼写（`tokenised`）。它不收录可能由拼写错误产生的短词，例如把“not”打成的“nat”或把“let”打成的“elt”。

当单词本身被接受时，其所有格形式也会被接受：“someone else's”和“another's”能通过，因为词典中有“else”和“another”。
你的个人词典或技术词典中的单词也接受其复数形式（`configs`、`regexes`），因此只需列出基本形式。

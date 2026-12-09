---
title: 通过服务器修改代码
description: "代码操作、快速修复、带预览的重命名、Java 重构、格式化，以及服务器提供的折叠范围和选择范围。"
source: b0415fdb00d6
---

[语言服务器](/docs/lsp)在修改代码方面带来的功能。

## 修改代码

| 功能 | 命令 | Emacs 按键 | 其他键位映射 |
| --- | --- | --- | --- |
| 代码操作 / 快速修复 | `lsp.codeActions` | `C-c l a` | CUA、Sublime Text、VS Code：Ctrl+.；IntelliJ：Alt+Enter、Ctrl+. |
| 生成（Java） | `lsp.generate` | `C-c l g` | IntelliJ：Alt+Insert |
| 重构此项（Java） | `lsp.refactorThis` | `C-c l t` | IntelliJ：Ctrl+Alt+Shift+T |
| 撤销上次重构 | `lsp.undoRefactoring` | `C-c l u` | — |
| 重命名符号 | `lsp.rename` | `C-c l r` | CUA、Sublime Text、VS Code：F2；IntelliJ：Shift+F6 |
| 格式化文档（或选区） | `lsp.formatDocument` | `C-c l f` | CUA、Sublime Text、VS Code：Alt+Shift+F；IntelliJ：Ctrl+Alt+L |
| 整理导入 | `lsp.organizeImports` | `C-c l o` | VS Code：Alt+Shift+O；IntelliJ：Ctrl+Alt+O |
| 清理文件（Java） | `lsp.cleanUp` | （面板） | — |
| 智能类型补全（Java） | `lsp.smartTypeCompletion` | （面板） | IntelliJ：Ctrl+Shift+Space |
| 复制完全限定名 | `lsp.copyQualifiedName` | （面板） | IntelliJ：Ctrl+Alt+Shift+C |
| 重新加载项目配置 | `lsp.reloadProject` | （面板） | — |
| 输入时重新缩进 | `view.toggleOnTypeFormatting` | （面板） | — |
| 为粘贴的 Java 代码添加导入 | `view.togglePasteImports` | （面板） | — |
| 智能分号位置 | `view.toggleSmartSemicolon` | （面板） | — |

**代码操作**会询问服务器在光标处或选区上能做什么：针对那里诊断的快速修复、辅助操作，以及提取和内联重构。
列表**在光标处打开**，也就是你正在看的位置。修复排在最前，然后是辅助操作、重构和源代码操作，每一行都用文字标明
**修复**、**辅助**、**重构**或**生成**，服务器提供了两次的同一标题只列出一次。针对某一行问题的修复在该行的任何位置都能使用，
而不仅限于波浪线上。输入文字会把列表缩小到包含所输入内容的标题（Backspace 会再次放宽），而不会编辑列表背后的代码；
方向键或
`C-n` / `C-p` 用于移动，Enter 应用，Escape 或 `C-g` 关闭。所有形式的操作都受支持，包括服务器端命令，其编辑通过
`workspace/applyEdit` 传回。对已打开文件的一次编辑是一个撤销步骤；改动其他文件的编辑会作为一次
[重构](/docs/java#java-refactorings-that-ask-a-question)应用并保存，并一起撤销。`Ctrl-.` / `Cmd-.` 绑定在 VS Code、CUA、Sublime 和 IntelliJ
键位映射中，`C-c l a` 绑定在 Emacs 键位映射中；在每种键位映射中，该命令都在命令面板和右键菜单里。

**整理导入**按文件所用服务器的方式工作：jdtls 自己的请求、Pyright 的整理导入命令，或服务器的整理导入代码操作。
如果服务器都不提供，状态栏会说明。在 Python 文件中，**格式化文档**使用 Ruff 或 Black；请参阅
[格式化 Python](/docs/python#formatting-python)。Pyright 自身不提供快速修复，因此在 Python 文件中，Editora 会添加
**导入**、**移除未使用的导入**和**在此行忽略**；请参阅 [Python 快速修复](/docs/python#python-quick-fixes)。

多文件编辑要么**完整应用，要么完全不应用**。会删除文件夹或替换现有文件的操作会先询问，并列出路径；编辑删除或替换的内容都会事先复制到
[本地历史](/docs/local-history)中（文本文件不超过 5 MB，且本地历史已开启）。如果 Editora
在移动或删除文件的编辑过程中被中断，下次打开该项目时，**中断的重构**对话框会提供把文件放回原处的选项。

![Shelf.java，光标位于一个类型错误的行上，代码操作列表在光标处打开：两行“修复”，分别是 Change type of label to double 和 Change type of total to String，然后是一行“辅助”，Add final modifier for label，每一行都用文字标明](/screenshots/docs/lsp-code-actions.png "代码操作在光标处打开：修复在前，然后是辅助操作和重构。")

**Java 代码生成**有自己的列表 **生成…**（`lsp.generate`，
IntelliJ 键位映射中为 Alt+Insert）：**Generate toString()**、**Generate
hashCode() and equals()**、**Generate Constructors**、**Generate Getters and
Setters**、**Generate Delegate Methods** 和 **重写/实现方法**
（`lsp.overrideMethods`，IntelliJ 键位映射中为 Ctrl+O）。对于 Java，它们不会在快速修复列表中重复出现。
每一项都会打开一个复选框列表，让你选择要包含哪些字段或方法，用 Space 切换，用 Enter 生成；
hashCode() 和 equals() 一开始会勾选所有字段，什么都没勾选时按 Enter 会提示这一点。Delegate Methods 会先询问要委托给哪个字段，
然后列出该字段的方法。只有当编辑器声明自己能驱动选择器时，服务器才会提供这些功能，而 Editora 正是如此。

![Shelf.java 上方的“生成…”列表：Generate Getters、Generate Constructors…、Generate hashCode() and equals()…、Generate toString()…、Override/Implement Methods… 和 Generate Delegate Methods…，每一项都标为“生成”](/screenshots/docs/lsp-generate.png "在 Java 类上使用“生成…”。")

**重构有各自的命令**，位于 **代码 ▸ 重构** 子菜单和命令面板中：**重构此项…**（`lsp.refactorThis`）列出光标处可用的重构，
而 **提取变量**、**提取常量**、**提取字段**、
**提取方法**、**引入参数**、**内联**、**移动…** 和 **更改签名…**（`lsp.extractVariable`、`lsp.extractConstant`、`lsp.extractField`、
`lsp.extractMethod`、`lsp.introduceParameter`、`lsp.inline`、`lsp.move`、
`lsp.changeSignature`）各自运行 jdtls 在该处提供的那一项。

提取类重构**在没有选区的光标处**也能使用：什么都没选中时，Editora 会询问服务器那里有哪些表达式，
有多个时让你选择一个。“提取到字段”和“将局部变量转换为字段”在有多种选择时会询问在哪里初始化字段。
提取之后，**重命名会在服务器选定的名称上打开**（`d`、`getTotal`），让你立即为它命名。

Java 还有三个会先提问的重构（移动、提取接口和更改签名）：请参阅
[先提问的 Java 重构](/docs/java#java-refactorings-that-ask-a-question)。

**一次重构就是跨文件的一次更改。** 重构重命名、移动或创建的每个文件都会被保存，因此项目可以立即编译；
它仅为编辑而打开的文件会被保存，并关闭其标签页。在项目树中重命名 `.java` 文件，或把它（或一个包文件夹）拖到另一个包中，
也是这样的重构：类会随之重命名或更改其 package 行，使用它的文件也会被更新；**撤销移动**会以同样的方式把它移回去。
拖动多个文件是一次重构：**撤销移动**和**撤销上次重构**都会把它们全部移回，而且执行其中一个就结束了另一个。
只拖动 jdtls 无需更改任何内容的文件（例如文本文件）不算重构，因此之前的那次重构仍然可以撤销。
一次只运行一个拖动：在拖动进行中再次放下时，会提示等它完成后再放下；“撤销移动”也会提示等它完成后再撤销。
当 jdtls 仍在加载，或者没有响应时，Editora 会在移动 Java 文件而不更新其 package 行之前询问一次。
在其中某个文件中执行**撤销**，会提议在所有这些文件中撤销该重构；**撤销上次重构**
（`lsp.undoRefactoring`）可以在任何地方做到这一点，它会把重命名的文件移回去，并删除新建的文件。
重命名到一个已被占用的名称时，会在完成后报告，并告诉你如何恢复。

有三个命令不在菜单中：**整理导入**直接排序并精简文件的导入（适用于 Java、JavaScript 和 TypeScript），**复制完全限定名**把光标处符号的完整名称放到剪贴板上，
**重新加载项目配置**让服务器重新读取 `pom.xml` 或 `build.gradle`，也可以在 `pom.xml` 标签页本身中执行。
你保存的构建文件会被自动识别，因此很少需要重新加载。
在 Java 中，“整理导入”会询问 `Date` 或 `List` 这类有歧义的名称指的是哪个类，**添加所有缺少的导入**快速修复也是如此。
这个问题会等你回答：打开期间不会超时，服务器停止（重启）时它会消失。问题打开时再次执行“整理导入”会提示先回答它，
保存也不会在它下面整理该文件。
如果问题打开期间文件发生了变化，答案就不再适用，状态栏会提示重新运行“整理导入”。
Gradle 导入失败后，保存修复后的构建文件会再次导入项目，与在其任一标签页中执行**重新加载项目配置**的效果相同。

**重命名符号**在整个工作区内重命名。提示框中预先填入当前名称，服务器会先验证该位置，因此不能重命名时你会预先得知。
重命名公共 Java 类还会**移动其 `.java` 文件**，标签页、会话状态和语言服务器都会跟随到新路径。
在**项目**树中重命名 `.java` 文件或包文件夹，也会重命名类或包，因此引用、`package`
行和导入都会随之更新。`F2` 绑定在 VS Code、CUA 和 Sublime 键位映射中，`Shift+F6` 绑定在 IntelliJ 键位映射中，
`C-c l r` 绑定在 Emacs 键位映射中。

![Shelf.java 上方的“重命名符号”提示框：“新名称”字段预先填入光标下的符号 discountFor，带有“取消”和“确定”按钮](/screenshots/docs/lsp-rename.png "重命名符号：提示框预先填好了名称，服务器也已检查过该位置。")

<a id="rename-preview"></a>影响**超出当前所看文件**的重命名会先告诉你它将做什么：每个受影响的文件、其更改数量，以及它移动到哪里，
每一项旁边都有一个勾选框，让你可以排除某个文件。预览还会列出重命名**将删除**的任何文件或文件夹，以及它**将替换**的任何现有文件，
并分别加以标记。仅限于当前文件的重命名会立即应用，因为结果就在屏幕上，撤销一步即可恢复。

当服务器声明支持格式化时，**格式化文档**会通过服务器重新格式化整个文件（可撤销，可从命令面板或右键菜单执行），包括 `.json`、`.css` 和
`.html`（关于 HTML，请参阅 HTML 页面上的[格式化](/docs/html#formatting)：
`<pre>`、`<code>` 和 `<textarea>` 会保持原样，没有服务器时 Editora
会自行格式化）。有选区时，它只格式化选中的行。它会把文件自身的缩进告诉服务器：如果有 [EditorConfig](/docs/editorconfig) 中的 `indent_style` 和
`indent_size`，就用它们，否则使用文件已经在用的缩进，而不是全局制表符宽度。两个空格缩进的脚本仍然保持两个空格。
它还会传递文件的 `trim_trailing_whitespace` 和
`insert_final_newline`（或项目的保存规则），因此格式化后的文件已经是保存时写出的样子；XML 服务器只有在被要求时才添加末尾换行符。
在服务器支持范围格式化的语言中，**Tab** 也会把当前行的缩进对齐到服务器的约定。

<a id="format-on-save"></a>**保存时用语言服务器格式化**（设置 → LSP，默认关闭）会在你每次保存后运行
**格式化文档**，适用于服务器支持格式化的所有文件：通过 gopls 格式化的 Go、Rust、
C 和 C++、通过 shfmt 格式化的 shell 脚本、TOML、YAML、XML、HTML、CSS、JSON、Lua、Dart、C#、Terraform 以及其他语言。
格式化和你的保存是一个撤销步骤，文件会连同格式化结果再保存一次。自动保存从不格式化；服务器回答期间如果你继续输入，
会放弃这次格式化，而不是保存你输入的内容。
**LSP: 切换此语言保存时格式化**（`lsp.toggleFormatOnSaveForLanguage`）把当前文件的语言排除在外，或者重新纳入；
被排除的语言就是设置项*保存时不格式化的语言*（`settings.json` 中的 `lspFormatOnSaveOff`），命令面板也可以编辑它。Java、
JavaScript 和 TypeScript 以及 Python 在各自的卡片上有自己的保存时格式化，此设置不会影响它们：[Java](/docs/java#java-only-assists)、
[JavaScript 和 TypeScript](/docs/javascript-typescript#actions-on-save) 以及
[Python](/docs/python#formatting-python)。

## 折叠与选择

在运行着服务器的地方，**代码折叠来自服务器自己对文件的理解**，而不是扫描花括号和缩进：导入块作为一个区域折叠，
javadoc 和块注释可以折叠，多行表达式也能正确嵌套。[扩大和缩小选区](/docs/editing#expand-and-shrink-selection)使用同一来源，
因此它会尊重字符串和注释，而不是去猜测括号。

每当 LSP 关闭、文件位于不允许运行命令的[远程主机](/docs/remote)上，或者服务器两者都不提供时，两者都会回退到内置行为，
因此有服务器时文件的可折叠性绝不会比没有服务器时更差。

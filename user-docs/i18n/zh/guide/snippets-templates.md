---
title: 代码片段与模板
description: "用带制表位的代码片段展开样板代码，并从模板搭建新文件。"
source: 8aca0b1f1e29
---

Editora 有两种相关的方式让你不必反复输入样板代码：用于行内展开的**代码片段**，以及用于整个新文件的
**文件模板**。两者的语法不同：代码片段正文使用 VS Code / TextMate 的制表位语法，而模板正文是一个带有
具名 `${variable}` 占位符的文件。

## 代码片段

输入触发词并按 **Tab**，或从**代码片段: 插入…** 列表中选择
（`C-c i`）。展开之后：

- 占位符已预先选中，你可以直接覆盖输入。
- **Tab** / **Shift-Tab** 在各字段之间循环，镜像会实时更新。
- 选项字段会显示一个下拉列表。
- `$0` 是你完成时光标落下的位置。
- 每个字段都带有轮廓，镜像带有下划线，最终光标位置也有标记。状态栏会显示你所在的位置，例如
  **代码片段 2/3**。
- **Esc**、单击状态栏中的这一段，或**代码片段: 退出制表位**
  （`snippets.endSession`）会离开这些字段并保留文本。把光标移出这些字段也有同样的效果，于是 Tab
  重新用于缩进。

正文使用标准语法：`$1`、`${1:default}`、镜像（重复的
编号）、`${1|a,b|}` 选项，以及[变量](#snippet-variables)。Editora 为 35 种语言提供代码片段，
另外还有一套适用于所有文件的全局代码片段。TypeScript 那一套也适用于 JSX 和 TSX 文件。

![Java 文件上的插入代码片段选择器：每个触发词（main、psvm、cmain、class、interface、record、enum、sealed、package、import、ctor、method）都带有说明和正文预览](/screenshots/docs/snippet-picker.png "代码片段: 插入… 列出该文件语言的代码片段，每个都带有触发词和预览。")

### 用 Tab 展开

触发词可以是一个单词（`fori`）、带标点的记号（`#include`），或最多
三个单词（`else if`）。在注释或字符串中，或在 CSV/TSV 文件中，Tab 不会展开触发词，而是照常缩进。
紧跟在 `.` 之后输入的名称是成员，而不是触发词，因此在 `self.property`、
`re.match` 或 `os.s` 之后按 Tab 永远不会展开代码片段，在任何语言中都是如此。

在 Markdown 和纯文本中，`code`、`link`、`bold` 或
`note` 这类触发词同时也是普通单词，因此 Tab 会小心避免在句子中间展开它们：

- 自成一个块的代码片段（标题、引用或提示框、列表、表格、围栏代码块，或任何多行内容）只有在其触发词
  位于行首时才会展开，行首之前可以有缩进或 `>` 引用标记。
- 只由字母组成的触发词，只有当它独占一行时才会展开。
  带有数字或标点的触发词（`h2`、`;sig`），或紧贴前一个字符的触发词（`(code`），在任何位置都会展开。

补全弹出框仍会在句子中间提供该代码片段，所以你可以在那里选择它。

完整输入的触发词会排在其他补全项之前。在 Markdown 和纯文本中，不会在它上面显示词典或 AI 行内建议，
因此 Tab 会展开该代码片段。有语言服务器时，触发词对应的代码片段是补全列表的第一行并处于高亮状态，
因此按 Tab 或 Enter 就会选中它。

内置的 `date` 和 `time` 代码片段是普通单词，因此单按 Tab 不会去动它们。它们出现在补全弹出框和
**代码片段: 插入…** 列表中；在 Markdown 和纯文本中，还会在行尾作为行内建议出现
（`date → Current date (YYYY-MM-DD)`），按 Tab 即可接受。

### Shell 代码片段

内置的 Shell 代码片段会适应它们所展开的脚本。如果脚本的
`#!` 行指定的是不支持 bash `[[ ]]` 的 POSIX shell（`sh`、`dash`、`ash` 或
`posh`），那么 `if`、`elif`、`while` 和 `until` 会把条件写成 `[ condition ]`，
而不是 `[[ condition ]]`。没有 `#!` 行的脚本按 bash 处理。

触发词包括 `if`、`elif`（也可用 `elseif`）、`else`、`for_in`、`for_i`、
`while`、`until`、`case`、`function`、`arith`（也可用 `expr`，用于 `$(( … ))`）、
`echo`、`read` 和 `break`。`case` 代码片段会把每个 `;;` 放在
其分支正文的层级上，与编辑器为你手动输入的内容缩进的方式一致。

其中有几个触发词同时也是 shell 关键字。因此在 shell 脚本中，如果补全行只是重复你刚输入的单词，
在这一行上按 **Enter** 会关闭弹出框并另起一行：输入 `else`，停顿一下，再按 Enter，
得到的是新的一行，而不是 `else` 代码片段。**Tab** 仍然会展开它，Enter 也仍然会选中更长的行，例如
`elseif`。

**设置 → 代码片段 → 用 Tab 展开代码片段**（默认开启，也可用**视图:
切换按 Tab 展开代码片段**，`view.toggleSnippetTabExpansion`）会完全关闭 Tab
展开。此后代码片段只能来自补全弹出框和**代码片段: 插入…**。

### Python 代码片段

内置的 Python 代码片段涵盖常见的语句：`def` 和 `defs`（带
`self` 的方法）、`deft` 和 `defst`（带返回类型）、`class`、`classd`
（带基类）和 `classi`（带文档字符串和 `__init__`）、`if`、
`elif`、`else`、`ifelse`、`ifmain`（`if __name__ == "__main__":` 守卫）、
`for`、`forr`（遍历 `range`）、`while`、`with`、`try`、`trya`、`tryf` 和
`tryef`（带 `else` 和 `finally` 块）、`except`、`exceptas`、`match`、
`case`、`casew`（`case _:` 通配分支）、`lambda`、`property`、`import` 和
`fromim`。`except` 的正文用一个单独的 `raise` 重新抛出异常，从而保留
原始的回溯信息。`#env` 写入一行 `#!/usr/bin/env python3`，`#cell`
和 `#mark` 写入 `# %%` 单元格标记。

有几个代码片段只写入一行中的一部分：`self` 写入 `self.`，`dunder` 写入一个
`__init__` 风格的名称并选中其中的名字，`doc` 写入一个结束引号位于下一行的文档字符串，
`##` 写入单行文档字符串，`#ignore` 写入一条 `# pyright: ignore[]` 注释
并把光标放在方括号中。没有任何 Python 触发词只有一个字符，因此
在单独的 `s` 或 `#` 之后按 Tab 会缩进。

其中有几个以关键字命名（`try`、`if`、`for`）。当弹出框列出的代码片段只是重复你输入的单词时，
Enter 会照常结束这一行；按 Tab 才会展开代码片段。

### Java 代码片段

内置的 Java 代码片段涵盖：

- **声明**：以文件命名的 `class`、`interface`、`record` 和 `enum`，
  `sealed`（一个带有两个 record 实现的密封接口），
  `package`（位于 `src/main/java` 或
  `src/test/java` 之下的文件夹所对应的包）、`import`、`ctor`（文件中类的构造函数）、
  `main`（也可用 `psvm`）和 `cmain`（紧凑源文件的 `void main()`）。
- **方法和字段**：`method`、`static_method` 和 `field`（各自可选择
  访问修饰符）、`private_method`、`public_method`、
  `protected_method`、`private_static_method`、`public_static_method`、
  `private_field`、`protected_field`、`public_field`、`const`（也可用 `psf`，一个
  `static final` 常量）和 `new`。
- **输出和日志**：`sysout`（也可用 `sout`）、`soutv`（带名称的值）、
  `souf`（也可用 `printf`）、`syserr`（也可用 `serr`）、`ioprintln`（也可用
  `iop`）和 `ioreadln`（用于 JDK 25 的 IO 类）、`logger`（一个 `System.Logger`
  字段，无需依赖）和 `slf4j`（一个 SLF4J 日志记录器字段及其
  导入）。
- **语句**：`if`、`ifelse`、`ifnull`（也可用 `ifn`）、`ifnotnull`（也可用
  `inn`）、`instanceof`（也可用 `inst`，带模式变量）、`switch`（带
  箭头分支）、`switchexpr`（也可用 `sw`）、`fori`、`forr`（倒数）、
  `foreach`（也可用 `iter`）、`formap`（遍历映射的条目）、`while`、
  `dowhile`、`try_catch`、`try_finally`、`try_resources`（也可用 `twr`）、`throw`
  （也可用 `thr`）和 `synchronized`。
- **表达式和线程**：`lambda`、`stream`（filter、map 和 toList
  管道）、`textblock`（也可用 `tb`）、`vthread`（启动一个虚拟线程）和
  `vexecutor`（每个任务一个虚拟线程的执行器，用完后关闭）。
- **JUnit 5**：`test`、`ptest`（参数化测试）、`beforeeach`、
  `aftereach` 和 `assertthrows`。

**环绕**。选中整行后选择 `if`、`ifelse`、`ifnull`、
`ifnotnull`、`fori`、`forr`、`foreach`、`while`、`dowhile`、`try_catch`、
`try_finally`、`try_resources` 或 `synchronized`，这些行就会成为该块的正文，并重新缩进以适应。
**代码 ▸ 环绕…**
（`snippets.surround`；在 IntelliJ 键位映射中为 Ctrl+Alt+T，macOS 上为 ⌥⌘T）只列出
能包裹选区的代码片段；没有选中任何内容时它会包裹当前行，跨越多行的选区会包裹它所涉及的整行。
Esc 会还原你原来的光标和选区。**代码片段: 插入…**
（在 IntelliJ 键位映射中为 Ctrl+J，macOS 上为 ⌘J）在所有其他代码片段中同样提供这些代码片段，
没有选中内容时它们照常展开。任何使用
`$TM_SELECTED_TEXT` 的代码片段都会以同样的方式包裹选区：多行的变量
值会采用它所在行的缩进。

Java 语言服务器也会以其中一些相同的名称提供它自己的模板
（`sysout`、`fori`、`try_catch` 等）。与你的某个代码片段（无论是内置的还是你自己的）同名的服务器模板
不会出现在补全列表中，因此弹出框中该触发词只有一行：就是 Tab 会展开的那个代码片段。

### HTML 代码片段

HTML 代码片段按名称涵盖各个元素（`div`、`ul`、`table`、`form`、
`video` 等），另外还有 `div.`、`div#` 和 `div.#`（`p`、
`ul` 和 `ol` 也有同样的形式），用于带 class、id 或两者都带的元素。

- `!` 和 `html5` 插入一个完整的页面。第一个字段是 `lang` 的值
  （`en`），光标最终位于 `<body>` 中。`html5` 还会链接一个样式表。
- `doctype` 插入 `<!DOCTYPE html>`，`link` 插入一个样式表链接
  （`<link rel="stylesheet" href="">`）。
- 已废弃的元素（`big`、`command`、`keygen`、`menuitem`）不会提供。

在 HTML 页面中，提供的代码片段取决于你输入的位置：在 `<style>` 中提供 CSS
代码片段，在 `<script>` 中提供 JavaScript 代码片段，在标签内部则不提供，
因此在样式表中输入 `col` 会提供 `color`，而不是 `<col>`。
判断位置时会向回读取到 `<script>` 或 `<style>` 的开始标签，最多回溯
100,000 个字符，因此很长的内联脚本也算在内。HTML 模板
（Jinja、Twig、ERB…）和 Handlebars 文件使用 HTML 代码片段。在没有
代码片段匹配的地方，Tab 会展开 [Emmet 缩写](/docs/html#emmet)。

### XML 代码片段

25 个 XML 代码片段涵盖：

- **标记**：`?xml`（XML 声明）、`tag`（一个元素，其名称会
  镜像到结束标签中）、`tagc`（自闭合）、`taga`（带一个属性）、
  `tagb`（其内容位于单独缩进的行上）、`attr`、`comment`、`cdata` 和
  `pi`（处理指令）。
- **绑定语法**：`xsi`（没有目标命名空间的 XSD）、`xsins`（有
  目标命名空间的 XSD）、`xml-model`（RELAX NG 或其他模式）和
  `doctype`（外部 DTD）。
- **XSD**：`xsschema`、`xselement`、`xscomplex`（带复杂类型和
  sequence 的元素）、`xsattribute` 和 `xssimple`（限定为
  枚举的简单类型）。
- **XSLT**：`xslstylesheet`、`xsltemplate`、`xslvalue`、`xslforeach`、`xslif`、
  `xslchoose` 和 `xslapply`。

`tag`、`taga`、`tagb`、`comment`、`cdata`、`xscomplex`、`xsltemplate`、
`xslforeach`、`xslif` 和 `xslchoose` 会包裹选区，因此**环绕**
在 XML 中也可以使用：选中几行，把它们包裹在元素、注释、CDATA 或
XSLT 块中。

### Maven pom 代码片段

`pom.xml`（或任何
[作为 pom 预览](/docs/previews#maven-poms)的文件）在 XML 代码片段之外还有自己的代码片段：
`dep`（带 group、artifact 和 version 的依赖）、`depm`（没有版本的
依赖，由父项目或 BOM 管理）、`dept`（
test 作用域的依赖）、`bom`（用于 `<dependencyManagement>` 的 BOM 导入）、
`plugin`（带 `<configuration>` 块的插件）、`exec`（把目标绑定到阶段的
`<execution>`）、`profile`（由属性激活的 profile）、
`prop`（名称会镜像到结束标签中的 `<properties>` 条目）、
`module` 和 `repo`。它们位于 `maven-pom.json` 中，因此你自己的代码片段应放在
`snippets/maven-pom.json` 中。

### 代码片段变量

变量写作 `$NAME` 或 `${NAME}`，`${NAME:default}` 则提供一个
在变量为空时使用的值。Editora 不认识的 `$name` 会按原样
留在文本中。

| 变量 | 值 |
| --- | --- |
| `TM_FILENAME`, `TM_FILENAME_BASE`, `TM_DIRECTORY`, `TM_FILEPATH` | 文件的名称、不含扩展名的名称、所在文件夹和完整路径 |
| `RELATIVE_FILEPATH` | 文件相对于项目的路径 |
| `WORKSPACE_NAME`, `WORKSPACE_FOLDER` | 代码片段所在窗口中打开的项目的名称和文件夹（没有项目时以及在未命名缓冲区中为空） |
| `TM_SELECTED_TEXT`, `SELECTION` | 插入代码片段时的选区 |
| `TM_CURRENT_LINE`, `TM_CURRENT_WORD` | 光标所在的行和单词 |
| `TM_LINE_INDEX`, `TM_LINE_NUMBER` | 光标所在的行，分别从 0 和从 1 开始计数 |
| `CLIPBOARD` | 剪贴板文本 |
| `CURRENT_YEAR`, `CURRENT_YEAR_SHORT`, `CURRENT_MONTH`, `CURRENT_MONTH_NAME`, `CURRENT_MONTH_NAME_SHORT`, `CURRENT_DATE`, `CURRENT_DAY_NAME`, `CURRENT_DAY_NAME_SHORT` | 今天日期的各个部分 |
| `CURRENT_HOUR`, `CURRENT_MINUTE`, `CURRENT_SECOND`, `CURRENT_SECONDS_UNIX`, `CURRENT_TIMEZONE_OFFSET` | 当前时间的各个部分 |
| `UUID`, `RANDOM`, `RANDOM_HEX` | 随机 UUID、六位随机数字、六位随机十六进制数字 |
| `LINE_COMMENT`, `BLOCK_COMMENT_START`, `BLOCK_COMMENT_END` | 文件所用语言的注释标记 |

### 你自己的代码片段

用户代码片段位于配置文件夹中的 `snippets/<language>.json`（或
`global.json`）。代码片段按名称依次合并内置、插件、用户三者，
因此你的代码片段会替换同名的内置或插件代码片段。当两个
代码片段共用一个触发词时，两者都会保留在补全弹出框和选择器中，
Tab 会优先展开你的代码片段，然后才是插件的或内置的。有三个命令用于管理
它们：

- **代码片段: 管理…** 会打开**设置 → 代码片段**，你可以在那里添加、编辑和
  移除代码片段，而不必碰 JSON。列表带有筛选框和触发词
  列，**语言**选择器列出 Editora 认识的每一种语言，因此
  你可以为还没有代码片段的语言开始编写代码片段。
- **代码片段: 编辑用户代码片段…** 会打开当前语言的文件。保存时它会
  重新加载。
- **代码片段: 重新加载代码片段**无需重启即可读入更改。

代码片段页面没有“保存”按钮。更改在你按 Enter、
离开字段，或停止输入片刻之后生效。新的**名称**
只在按 Enter 或离开该字段时生效，因此输入了一半的名称永远不会
重命名代码片段。**移除**在删除你的某个代码片段之前会先询问。
触发词不能包含空格，因为 Tab 永远无法展开它：
**触发词**字段会变红并说明原因，在你修正之前不会保存任何内容。

在代码片段页面上的更改会把整个语言文件重写为纯 JSON，
因此其中的注释都会丢失。如果文件中有注释，Editora 会在
第一次更改之前询问；选择**否**不会写入任何内容，文件保持原样。要保留
你的注释，请改用**代码片段: 编辑用户代码片段…** 编辑该文件。

格式是 VS Code 的代码片段 JSON，读取器对
实际使用中的文件比较宽容。一个代码片段可以有多个触发词：在 JSON 中写成数组形式的 `prefix`，
或者在设置的**触发词**字段中写成逗号分隔的列表。
`scope` 字段（逗号分隔的语言 id 列表）会把代码片段限制在这些
语言中。有错误的文件会连同其名称、原因和
行号一起报告，并且只跳过有问题的那一项。

Editora 写入的代码片段文件带有 `"schemaVersion": 1`，用于说明它所采用的
格式。没有该标记的文件照常加载，并在 Editora 下一次保存它时
获得该标记。由更新版本的 Editora 以更新格式写入的代码片段文件
不会被加载：它会原封不动地保留，旁边会保存一份副本
（例如 `java.json.v2.bak`），向其中保存会被拒绝，并且
[设置同步](/docs/settings-sync)不会合并它。

### 更改或禁用内置代码片段

内置代码片段会与你的代码片段一起出现在**设置 → 代码片段**中。编辑其中一个
会以相同名称保存你自己的版本，它会在所有触发词下替换内置代码片段；
**移除**会让内置版本恢复。**禁用**
会关闭一个代码片段而不删除任何内容，**启用**则恢复它。在
JSON 中，被禁用的内置代码片段是一个带有该代码片段名称和
`"disabled": true` 的条目。

## 文件模板

**从模板新建文件**（`C-c C-n`，也可以使用工具栏按钮）会从可重用的模板搭建一个文件，
或一整组文件。先由选择器选择
模板，并显示每个模板的来源（内置、你自己的或插件），然后
一个小向导会询问模板声明的、Editora 无法自行填写的
变量。

![从模板新建文件选择器：Java Class、Java Compact Source、HTML Page、Markdown Document、Python Script、Node.js Script、Shell Script、Zsh Script、JUnit 5 Test 等，每项都标为内置并带有说明](/screenshots/docs/template-picker.png "从模板新建文件会显示每个模板的来源及其生成的内容。")

Editora 自带 37 个模板：

- **代码**：Java 类、Java 紧凑源文件、JUnit 5 测试、Java
  shebang 脚本（一个由 `java` 启动器直接运行的无扩展名文件）、
  Maven `pom.xml`（quickstart 结构：Java 21、通过 BOM 引入的 JUnit 5、
  Surefire 3）、Python 脚本、pytest 测试模块、Node.js 脚本、shell
  和 Zsh 脚本、HTML 页面（**HTML Page**），以及带有链接样式表的 HTML 页面
  （**HTML Page + CSS**），两者都带有 `<!DOCTYPE html>`、
  `UTF-8` 和 viewport meta。
- **XML**：带目标命名空间和一个元素的 XML Schema（XSD）、带恒等模板的 XSLT
  样式表，以及绑定到模式的 XML 文档
  （`xsi:noNamespaceSchemaLocation`），因此
  [XML 服务器](/docs/xml#language-server)从一开始就能验证并补全它。
- **Editora 能预览或运行的文件**：Markdown 文档、Typst 文档
  （单独一个，或把页面设置放在可重用的 `template.typ` 中）、Mermaid
  图表、Markwhen 时间线，以及带有 `@assert` 和 `@capture`
  检查的 HTTP 请求，外加 dev 和 prod 环境文件。
- **写作**：README、Keep a Changelog 格式的变更日志、
  架构决策记录、带 YAML 前置元数据的博客文章，以及会议
  记录。
- **项目文件**：MIT 许可证（带有今年的年份和你的作者名）和
  Apache 2.0 许可证、适用于 Java、Python 和 Node 的 `.gitignore` 文件、
  `.editorconfig`、GitHub issue 和 pull request 模板，以及多阶段构建的
  Java Dockerfile（单独一个，或带有 `compose.yaml` 和 `.dockerignore`）。
- **项目**：Python 项目和 Node.js TypeScript 项目（它会安装
  TypeScript 5.9；参见[原因](/docs/javascript-typescript#language-server)）。
  TypeScript 项目的 `npm start` 运行 `tsx src/index.ts`，其 `npm test`
  对 `src/**/*.test.ts` 文件运行 `node --import tsx --test`；
  `tsx`、`typescript` 和 `@types/node` 是它的开发依赖，`npm run build` 用 `tsc` 编译到
  `dist/`。

向导显示的每个字段一开始都已填好，因此不做任何更改直接按**创建**
也能得到一个可用的文件。

### 模板语法

模板正文是一个文件，而不是代码片段。只有三种形式是特殊的，无论在
正文、文件名还是路径中：

| 形式 | 含义 |
| --- | --- |
| `${variable}` | 变量：内置变量，或向导询问的变量 |
| `${variable:default}` | 同上，并带有在没有任何来源提供值时使用的值。向导会预先填入该值。 |
| `${cursor}` | 文件打开时光标落下的位置。它会从文本中移除。 |

其他一切都按原样写入：`$1`、`$HOME`、`$@`、`${arr[0]}`、`$(date)`
和反斜杠都是字面内容，因此 shell 和 awk 内容无需转义。要
写出字面的 `${name}`，请把美元符号写两次：`$${name}`。

以下变量会自动填写，而不会询问你：`${author}`、
`${projectName}`、`${packageName}`、`${packageDeclaration}`、`${fileName}`、
`${baseName}`、`${extension}`、`${date}`、`${year}` 和 `${time}`。
`${packageDeclaration}` 是完整的一行 `package x.y;` 后跟一个空行，
文件不在包中时则为空。以
`TM_` 或 `CURRENT_` 开头的代码片段变量在模板中同样可用。

### 向导

向导会询问每一个非内置的变量，以及它无法推断出的内置变量。
其中包括模板的主名称（类名、
文件的基本名称或包名，当文件名依赖于它时），以及
没有打开项目时的项目名称。字段带有易读的标签：模板
可以提供自己的标签，否则像 `issueTitle` 这样的名称会显示为 *Issue
title*。

向导有一个**文件夹**字段（带“浏览…”按钮）。对于单文件
模板，它是可选的：留空则创建一个未保存的缓冲区，或者选择一个
文件夹把文件写入磁盘。多文件模板必须指定文件夹。
从项目文件夹的右键菜单中调用**新建 → 从模板…** 会
预先填入该文件夹。这两种流程也分别对应 `template.new` 和
`template.newInFolder` 命令。

在写入任何内容之前，向导会列出文件夹中已存在的
文件。它们会保持原样；再次按**创建**只会创建
缺少的文件。模板永远不会覆盖文件。完成后，包含
`${cursor}` 的文件会打开，光标就位于该处。

创建的文件以换行符结尾，并遵循项目的
[`.editorconfig`](/docs/editorconfig)：其中的换行符，以及
`indent_style` 和 `indent_size`。模板正文以四个空格为一级缩进写成，
每一级会变成一个制表符或配置的空格数。在换行符方面，shell
脚本是例外：它总是以 LF 写入，
因为 bash 无法运行使用 CRLF 换行符的脚本。

**Node.js Script** 模板会写入一个 `.js` 文件，其中带有 `#!/usr/bin/env node`
shebang 和一个 `async function main(args)`。从 `main` 抛出的错误会
被打印出来，并设置非零退出码。它可以从其行号栏中的 ▶ 运行（参见
[Node.js 脚本](/docs/javascript-typescript#running)）。项目树右键菜单中的**新建 ▸ 脚本 ▸
Node.js** 无需向导即可创建同类文件。

以 `#!` 开头的文件，例如 shell、Zsh 和 Node.js 脚本，在 Linux 和 macOS 上
创建时即可执行。在不支持该权限的文件系统上
（Windows、FAT、某些网络驱动器），状态栏会说明这一点：请用
解释器运行该脚本（`bash tool.sh`），并在 Git 中用
`git update-index --chmod=+x tool.sh` 把它标记为可执行。

### Java 包

在某个文件夹中创建的 Java 模板会获得该文件夹的包。Editora
会在文件上方查找 `src/main/java` 或 `src/test/java` 文件夹，或者直接位于项目根目录下的普通
`src`，并根据其下的路径读出包名。
搜索在项目根目录处停止，像
`src/main/resources` 这样的文件夹不是源代码根目录。Java Class 模板会写入
相应的 `package` 行，不在包中时则不写。

### 你自己的模板

把模板 JSON 文件放到配置文件夹中的 `templates/` 下。文件名
去掉 `.json` 就是模板的 id，模板按 id 依次以内置、插件、用户的顺序
相互覆盖。`${author}` 使用的作者名来自
**设置 → 模板 → 作者**（默认为你的操作系统用户名）。

- **模板: 管理…** 会打开**设置 → 模板**，用于添加、编辑或移除
  单文件模板，包括插件提供的模板。编辑内置
  或插件模板会在你的 `templates/` 文件夹中保存一份覆盖它的副本；
  **移除**会先询问，删除你的副本，原模板随之恢复。这里
  没有“保存”按钮：更改在按 Enter、离开字段，或
  停止输入片刻之后生效。**ID** 就是文件名，因此它只在
  按 Enter 或离开该字段时生效，空白的 ID 会保留原来的值。
- **模板: 编辑用户模板…**（`template.editUser`）会打开一个列表：选择
  你的某个模板以 JSON 形式打开，选择**新建模板…** 创建一个初始
  文件，或在内置或插件模板上选择**自定义**，把它复制到
  你的文件夹中。多文件模板就是这样编辑的。
- **模板: 重新加载模板**会重新读取该文件夹。在
  Editora 中保存模板文件会立即应用它。

单文件模板如下所示：

```json
{
  "name": "Java Class",
  "description": "A public Java class with a main method",
  "language": "java",
  "fileName": "${className:Main}.java",
  "labels": { "className": "Class name" },
  "body": ["${packageDeclaration}public class ${className:Main} {", "    ${cursor}", "}"]
}
```

- `name` 是必需的。`body` 是一个字符串或由行组成的数组。
- `fileName` 是所创建文件的名称，可以包含变量。
- 当文件名本身不足以选定语法时，`language` 会设置所创建文件的
  语法。
- `labels` 把变量映射到其向导字段显示的标签。
- 多文件模板使用 `"files": [{ "path": "...", "body": "..." }]`
  代替 `fileName` 和 `body`。路径相对于所选文件夹，可以
  包含变量，并且不能指向该文件夹之外。

不符合这种结构的文件会被跳过。选择器和**模板: 重新加载模板**
会给出文件名、原因，以及 JSON 语法错误所在的行。

你保存的模板带有 `"schemaVersion": 1`，用于说明它所采用的格式；
没有该标记的模板照常加载。由更新版本的
Editora 以更新格式写入的模板不会被加载：它会原封不动地保留，旁边
会保存一份副本（例如 `<id>.json.v2.bak`）。

### 新建项目

**项目: 从模板新建项目…**（`project.newFromTemplate`）使用多文件
模板来新建项目。选择模板，然后输入**项目名称**
和**位置**；向导会显示它将创建的文件夹。Editora 会创建
`<location>/<name>`，把模板的文件写入其中，并在独立窗口中把该文件夹作为
项目打开，定位到模板的主文件。位置默认
为当前项目旁边的文件夹，或你的主文件夹。已经
存在且不为空的文件夹会被拒绝。你输入的名称就是
`${projectName}`，并且在转换为合法的包名形式后（`my-app` 变成 `my_app`），
作为 `${packageName}` 的默认值。

**Python Project** 模板会写出 `src` 布局：`src/<package>/`，其中有
`__init__.py` 和 `main.py`；一个可以用 `unittest` 或
pytest 运行的 `tests/test_main.py`；一个带有 `main()` 控制台命令以及能找到 `src/` 的 pytest
设置的 `pyproject.toml`；一个 `.gitignore`；以及一个 README。README 中的命令
在新项目上即可使用：用
`python3 -m venv .venv` 创建虚拟环境，用 `pip install -e .` 把包安装到其中，
然后用 `python -m <package>.main`（或已安装的命令）运行它，并用
`python -m unittest discover -s tests` 或 `pytest` 测试它。

**Node.js TypeScript Project** 模板会写出一个模块、一个 `node:test`
测试、`package.json`、`tsconfig.json`、一个 `.gitignore` 和一个 README。其他所有
多文件模板，包括你自己的，都会出现在同一个选择器中。

## 按类型新建文件

**文件: 按类型新建文件…**（`file.newFileOfType`，也可使用项目
树右键菜单中的**新建**）会在当前文件夹中创建一个所选类型的空文件或最简文件
（Java 类、接口、record 或枚举，Markdown 文件，Python 脚本，
YAML 等）。它只询问名称。

- 除非名称已经以已知扩展名结尾，否则会添加该类型的扩展名，因此
  作为 Markdown 文件的 `release-1.2` 会变成 `release-1.2.md`。
- Java 类型会获得其所在文件夹的 `package` 行，如
  [Java 包](#java-packages)中所述。
- Shell 文件以 `#!/usr/bin/env bash` 和 `set -euo pipefail` 开头，
  Zsh 文件以 `#!/usr/bin/env zsh`、`emulate -L zsh` 和
  `setopt errexit nounset pipefail` 开头（与 Zsh Script
  模板的开头相同）。光标停在一个空行之后。两者创建时都可执行，
  并且与模板一样遵循 `.editorconfig`。
- Python 文件的开头与 Python Script 模板相同：一行
  `#!/usr/bin/env python3`、一个文档字符串、一个 `main()` 函数和一个
  `if __name__ == "__main__":` 守卫，光标位于 `main()` 中。它创建时
  也可执行。
- **HTML** 以一个 HTML5 页面开头：doctype、`lang="en"`、charset
  和 viewport 的 meta，以及一个包含你所输入名称的 `<title>`，光标
  位于 `<body>` 中。
- **XML** 以 XML 声明和一个 `<root>` 元素开头，光标位于
  其中。**XML Schema**（`.xsd`）以一个 `xs:schema` 和一个
  元素开头，**XSLT**（`.xsl`）以一个包含恒等模板的样式表开头，
  **SVG** 则以一个带有 `viewBox` 的 `<svg>` 元素开头。
- 不可用的名称会被拒绝并说明原因：Windows 保留的名称
  （`CON`、`NUL`、`COM1`）、包含 `< > : " | ? *` 中的字符、以点
  或空格结尾，或者以 `~` 开头的名称。对于 Java 类型，关键字或带有
  其他扩展名的名称（`Foo.txt`）也会被拒绝。

## 与自动补全的重叠

代码片段前缀也会出现在[自动补全](/docs/languages#autocomplete)中：
从补全弹出框中接受代码片段会启动完整的制表位会话，
而不是插入纯文本。

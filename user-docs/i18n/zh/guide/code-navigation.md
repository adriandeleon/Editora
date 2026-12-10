---
title: 代码导航
description: "项目符号索引、粘性滚动、速览定义、预览标签页、相关文件，以及不丢失当前位置的跳转。"
source: edbc2620efc9
---

本页介绍在代码中移动的两个方面。**可达**指的是能否找到目标，由无需服务器的符号索引负责。**流畅**指的是跳转时能否不丢失当前位置，由速览、预览和相关文件命令负责。

关于选择器、查找和项目范围的搜索，请参阅
[导航与搜索](/docs/navigation)。

## 转到项目中的符号

**转到项目中的符号**（`index.gotoSymbol`）可以在项目中的任何位置查找类、方法或函数，**无需安装语言服务器**。Editora 自带声明扫描器，因此该命令在首次运行时就能使用，并且适用于每一种附带语法但没有服务器的语言。位于[远程文件夹](/docs/remote)中的项目没有符号。

![“转到项目中的符号”选择器，列出名称与 Keymap 匹配的类和方法，每一项都带有文件和行号](/screenshots/features/code-navigation.png "转到项目中的符号，没有运行任何语言服务器。")

它支持 Java、Kotlin、Groovy、Scala、Clojure、C#、Python、JavaScript、JSX、TypeScript、TSX、Go、Dart、Rust、C、C++、Ruby、Elixir、PHP、shell 和 Lua。它只记录模式能够可靠识别的符号种类：类型、接口、枚举、方法、函数、字段、变量和模块。LSP 有二十六种符号种类，其中大多数需要真正的类型解析才能区分。

在 Clojure 中，它记录命名空间以及写在第一列的定义（`def`、`defonce`、`defn`、`defn-`、`defmacro`、`defmulti`、`deftest`、`defprotocol`、`definterface`、`defrecord`、`deftype`），因此位于 `(comment …)` 块中的形式不会被记录。在 Groovy 中，`task foo(…)` 以及 Gradle 构建中的其他调用不会被当作方法。

在 shell 脚本中，它记录各种常见形式的函数（`name()`、`function name`、花括号在下一行的 `name ()`），包括 `mylib::helper`、`lib.fn` 和 `my-fn` 这样的名称。它还记录在行首用 `readonly`、`declare`、`typeset` 或 `export NAME=` 声明的脚本级变量。函数的 `local` 变量和普通的 `x=1` 赋值不会被记录。here-document 中的文本或跨行的带引号字符串会被跳过，因此生成的脚本或用法说明不会添加任何内容。没有扩展名的脚本（例如 `bin/release`）按其 `#!` 行进行索引。

在 Python 中，它记录类、函数和方法（包括 `async def`）、在行首以大写字母书写的常量（`MAX_SIZE = 10`），以及类型别名（`type Vector = list[float]`、`Json: TypeAlias = dict[str, object]`）。方法会显示它缩进所在的类（包括嵌套类），因此 `Point.norm` 和另一个类的 `norm` 能够区分开。字符串或文档字符串中的 `def` 或 `class` 会被跳过。

同一个索引还支撑着
[随处搜索](/docs/navigation#search-everywhere)中的文件和符号部分、
[转到相关文件](#go-to-related-file)，以及
[无需语言服务器的转到定义](#go-to-definition-without-a-language-server)。

### 按需构建

打开项目时**不会**构建索引，因为如果你从不查询符号，遍历每个文件就是白费功夫。第一次查询时才会进行遍历。在一个 650 个文件的项目上，这只需要不到一秒，并且会在状态栏中提示，以免看起来像是卡住了。此后索引是增量更新的：保存文件时只会根据内存中已有的文本重新扫描该文件。

没有第二个文件系统监视器；[项目树](/docs/workspace)已经在运行一个，它报告在编辑器外部发生更改的文件会被自动重新扫描。当项目树无法解释某次更改时（例如一次更改了很多文件），索引会被标记为过时，下一次查询会重新遍历项目。**重建符号索引**（`index.rebuild`）会强制执行这次遍历。

它与“在文件中查找”和项目树一样遵循你的 `.gitignore`，即使没有 `.gitignore` 也会跳过 `node_modules`（请参阅
[在文件中查找](/docs/navigation#find-in-files)），跳过大于 2 MB 的文件，并限制在 20,000 个文件和 400,000 个符号以内，以免在后台无限增长。关闭**搜索时排除 .gitignore 中的文件和文件夹**后，`node_modules` 也会被遍历，但只会在项目自身的文件之后进行，因此庞大的 `node_modules` 无法填满索引而把你自己的代码挤出去。

### 有意少报

当扫描器不确定时，它什么也不记录。缺少一个声明只会让你退回到一次搜索，而凭空捏造的声明会把你带到一个不存在的地方。

该索引是没有语言服务器运行时的**后备方案**。在运行着[语言服务器](/docs/lsp)的地方，语言服务器在各方面都做得更好，因此请在那里使用 **LSP: 转到工作区中的符号**（`lsp.gotoSymbol`）。

在**设置 → 编辑器 → 编辑**中（“项目符号索引（无需语言服务器）”）或用 `view.toggleSymbolIndex` 将其关闭。禁用后会释放项目的符号。

## 无需语言服务器的转到定义

**LSP: 转到定义**（`lsp.gotoDefinition`）首先询问
[语言服务器](/docs/lsp)。当 LSP 关闭、没有服务器处理该文件，或服务器什么也没找到时，Editora 会自己查找光标处的名称：先在文件自身的声明中查找，然后在项目的符号索引中查找。只有一个匹配时直接跳转；有多个匹配时打开符号选择器。状态栏会提示何时由索引给出了结果，或者没有找到声明。

这适用于索引能读取的语言（见上面的列表）。在 JavaScript 和 TypeScript 中，文件自身的查找按作用域进行：参数、局部变量或 `catch` 绑定会跳转到其在所属函数或代码块中的声明，导入的名称会跳转到它的 `import` 行，而不是跳到碰巧同名的顶层名称（请参阅
[语言](/docs/languages#javascript-and-typescript)）。在其他语言中，该命令仍然需要服务器。按住 Ctrl 单击名称同样需要正在运行的服务器。

在 HTML 页面中，对 `href` 或 `src` 使用“转到定义”或 Ctrl/Cmd 单击，会打开链接指向的文件，并定位到其 `#fragment` 指向的元素，无论有没有服务器都可以；请参阅[跟随链接](/docs/html#following-links)。

在代码上按住 Ctrl（macOS 上为 Cmd），即可看到 Ctrl/Cmd 单击会跳到哪里：当“转到定义”能从那里把你带到某处时（即语言服务器能解析的符号，或 HTML 页面的 `href` 或 `src`），鼠标下的符号会加上下划线，指针变成手形。单击即可跳转；松开按键，下划线随之消失。在单击找不到任何东西的地方不会显示下划线，在 Markdown 文件中（其链接已经显示为链接样式）或以大文件模式打开的文件中也不会显示。

## 粘性滚动

**粘性滚动**会把外围作用域的标题固定在视口上方，因此即使深入一个很长的方法，你仍能看到它所属的类、方法和代码块。单击固定的行会跳转到该标题。这些标题就是可以折叠的代码块，因此在 Python 中它们来自缩进，不需要语言服务器。

有两条规则让它不碍事：

- **已经显示在屏幕上的标题不会被固定。** 固定它会用自身的副本盖住真正的那一行。
- **当层级链超过上限（5 行）时，保留*最外层*的条目。** 最内层的作用域可以从眼前的代码推断出来；文件级的类型则是离开屏幕最久的那个。

这些行根据编辑器已经应用的高亮重建，因此它们与屏幕上显示的一致，并且不需要额外的分词开销。固定的标题与代码从同一列开始，位于行号槽之后，因此与下方的行对齐。它默认开启，在
[大文件模式](/docs/troubleshooting#performance)下与其他针对视口的工作一起关闭。
在**设置 → 编辑器 → 显示**中或用 `view.toggleStickyScroll` 切换它。

## 速览定义

**LSP: 速览定义**（`lsp.peekDefinition`）在编辑器*上方*显示定义，你的位置、滚动位置和标签页数量都保持不变。

很多时候你只需要定义的签名和几行主体，为此离开当前位置并不值得。速览会显示几行上下文和十来行定义，并带有语法高亮。**Enter** 执行真正的跳转，**Esc** 关闭速览。

如果库中的目标没有可读取的文件，它会退化为完整的转到定义，而不是报告失败。

需要该文件的[语言服务器](/docs/lsp)。

![Main.java 上方的速览窗口，显示 Shelf.java 第 39 行的 checkout 方法，其定义行在周围的行中高亮显示，底部有“按 Enter 打开 · 按 Esc 关闭”](/screenshots/docs/peek-definition.png "对 checkout 调用执行速览定义：无需离开 Main.java 即可阅读该方法的主体。")

## 在拆分窗格中转到定义

**LSP: 在拆分窗格中转到定义**（`lsp.gotoDefinitionInSplit`）把定义放到一个新的[编辑器组](/docs/workspace-layout#editor-groups-two-files-at-once)中，原来的位置保持不变，这样调用处和被调用的东西可以同时显示在屏幕上。

*同一文件*中的定义会直接跳转而不拆分：因为只有一个标签页，拆分会把它移走，让它原来所在的组变空。

## 预览标签页

无论你浏览多少个文件，都只占用一个标签页。在选择器中用方向键浏览，或者跟随定义查看某个东西是什么时，会重复使用同一个位置，其标题显示为**斜体**，表示它还不是永久的，这与未保存标记的思路相同。

当你确定要用它时，它会变成永久标签页：

- **编辑该文件**会使其转正，以及
- **显式打开它**（从文件查找器、项目树，或任何不属于“看一眼”的地方）会使其转正。

已经打开的文件**永远不会被降级**到这个位置。你是有意打开它的，而放在这个位置上，下次你浏览别的东西时它就会被替换掉。有未保存更改的文件也永远不会被重复使用。

## 转到相关文件

**转到: 相关文件**（`nav.relatedFile`）把一个文件与其对应文件配对：测试与它测试的类、头文件与其实现、组件与其样式表。它在两个方向上都可用，从测试出发时会优先提供被测试的类。它位于**导航**菜单中，在 Emacs 键位映射中绑定到 `C-c S-t`，在 IntelliJ 键位映射中绑定到 Ctrl+Shift+T。

| 从 | 提供 |
| --- | --- |
| `Foo.java` | `FooTest.java`、`FooTests.java`、`FooSpec.java`、`FooIT.java` |
| `FooTest.java` | `Foo.java` |
| `test_foo.py` | `foo.py` |
| `foo.c` | `foo.h` |
| `foo.cpp` | `foo.hpp`、`foo.hxx`、`foo.h` |
| `util.ts` | `util.d.ts`、`util.js` |
| `util.d.ts` | `util.ts`、`util.js` |
| `util.mts`、`util.cts` | `util.d.mts` 和 `util.mjs`、`util.d.cts` 和 `util.cjs` |
| `Button.tsx` | `Button.jsx`、`Button.css`、`Button.scss` |
| `Button.jsx` | `Button.tsx`、`Button.css`、`Button.scss` |
| `app.js` | `app.ts`、`app.d.ts`、`app.css`、`app.scss`、`app.html` |
| `index.html` | 它加载的样式表和脚本（`<link href>`、`<script src>`） |
| `site.css`、`main.js`、`main.mjs` | 项目中加载它的页面，排在最前 |
| `x_test.go`、`x.test.ts`、`x.spec.ts` | `x.go`、`x.ts` |

两行网页相关的条目来自页面中的链接，而不是名称。从样式表或脚本出发时，Editora 会读取项目中最多 500 个已索引的页面，以找出加载它的页面，因此这个方向需要
[符号索引](#go-to-symbol-in-project)。

这些都是约定，因此 Editora 按优先顺序提出候选名称，并只提供那些**存在**的文件。在你的项目中不成立的约定不会带来任何代价，所以这个列表可以列得很宽泛。对应文件很少与其搭档放在一起（测试位于 `src/test` 下，头文件位于 `include` 下），因此同级目录只是首先查找的地方；
[符号索引](#go-to-symbol-in-project)知道项目中的每一个文件，会找到其余的。

只有一个匹配时直接打开。有多个匹配时提供选择器，因为 `Foo.css` 和 `Foo.scss` 可能同时存在，只有你知道想要的是哪一个。

如果 `src/main/java` 下的 Java 类没有测试，会为它提供一个：Editora 会询问是否在 `src/test/java` 下的同一个包中创建一个 JUnit 5 测试（Maven 和 Gradle 正是在这个文件夹中查找测试），然后打开它。

## 保持你的位置

跳转（转到定义、在“结构”中单击、搜索结果）不仅会滚动到目标所在的行，还会横向滚动到目标所在的列，因此这一行的开头永远不会被截掉，长行中靠后的目标也会显示在屏幕上。

这里有三样东西协同工作，每一样都在其所属的位置有文档说明：

- [**后退和前进**](/docs/navigation#back-and-forward)在跳转列表中逐步移动。
- [**最近的位置**](/docs/navigation#recent-locations)列出本次会话的足迹以及你当时所在的行，并在你用方向键浏览时显示预览。
- [**书签**](/docs/bookmarks-notes)标记你想有意返回的位置，**助记符**可以把书签变成一个单独的组合键。

每种键位映射都绑定了后退和前进；书签只在 Emacs 键位映射中有默认组合键。速览定义在
[IntelliJ 键位映射](/docs/keymaps#java-chords)（`Ctrl+Shift+I`）和 VS Code 键位映射（`Alt+F12`）中有绑定，相关文件在 IntelliJ（`Ctrl+Shift+T`）和 Emacs（`C-c S-t`）中有绑定。转到项目中的符号、最近的位置和在拆分窗格中转到定义没有默认组合键。请在**设置 → 键位映射**中绑定你常用的命令。

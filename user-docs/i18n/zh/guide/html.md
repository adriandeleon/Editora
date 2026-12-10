---
title: HTML
description: "标签自动闭合与重命名、style 和 script 中的注释与缩进、可跟随的链接、标记检查、模板以及格式化。"
source: 645205c73e42
---

以 `.html`、`.htm` 和 `.xhtml` 结尾的文件以 HTML 打开。本页介绍的大部分功能开箱即用：高亮、标签编辑、注释、
折叠、结构、拼写检查、代码片段、跟随链接、标记检查和格式化文档都不需要安装任何东西。
[HTML 语言服务器](/docs/html-language-server)会带来补全、悬停提示、
嵌入 CSS 和 JavaScript 中的问题，以及它自己的格式化程序。
[实时预览](/docs/html-live-preview)会在浏览器中打开页面，并在你编辑时重新加载。

## 打开 HTML 文件

除了这三个扩展名之外，名称说明不了什么（没有扩展名）的文件，如果以 `<!doctype html` 或 `<html>` 标签开头
（不区分大小写，前面可以有字节顺序标记、空行和 `<!-- -->` 注释），也会以 HTML 打开。
`.txt` 文件仍然是纯文本。

**模板**也以 HTML 打开：

- Jinja、Nunjucks、Twig、Liquid、Mustache、ERB、EJS 以及 Elixir 的 EEx 和
  HEEx 文件（`.html.erb`、`.erb`、`.ejs`、`.njk`、`.jinja`、`.jinja2`、`.j2`、
  `.twig`、`.liquid`、`.mustache`、`.html.eex`、`.leex`、`.heex`）在状态栏中显示为 **HTML
  Template**。EEx 和 HEEx 会把其中的 Elixir 按 Elixir 着色：`<%= %>`，以及 HEEx 中的 `{@assigns}` 和
  `:if={…}` 这样的属性，还有 `<.component>` 标签。
- Handlebars 文件（`.hbs`、`.handlebars`）显示为 **Handlebars**。

两者都有 HTML 的着色、标签自动闭合与重命名、折叠、结构、
拼写检查、HTML 代码片段和 `<!-- -->` 注释（包含模板代码的行会使用模板引擎自己的注释；见
[注释与缩进](#comments-and-indentation)）。HTML 语言服务器读取 HTML 模板时会把其中的模板标签清空，因此模板标签周围的
HTML 能获得补全、悬停提示、标签配对和大纲，而模板语法永远不会被报告为错误。模板不会被格式化
（见[服务器上的 HTML 模板](/docs/html-language-server#html-templates)）。
Handlebars 文件按原样获得服务器的补全、悬停提示和格式化。以其所渲染的文件命名的模板，
例如 `nginx.conf.j2`、`config.yml.erb` 或 `theme.css.liquid`，会改为以那个文件的语言打开，因此 Ansible 或 Chef
模板不会被称为 HTML。`page.html.erb` 仍然是 HTML 模板。要自己选择语言，请点击状态栏中的语言
（见[高亮、补全与拼写](/docs/languages#when-the-file-name-says-nothing)）。

## 编辑标签

- **自动闭合。** 输入结束开始标签的 `>` 时，会在光标后插入它的结束标签：
  `<section>` 会得到 `<section>|</section>`。`<br>`、`<img>` 和 `<input>` 这样的空元素
  不会得到结束标签。
- **照样输入结束标签。** 如果你习惯性地输入 `</section>`，`/` 会并入已经存在的结束标签，其余字符会越过它，
  因此不会得到第二个结束标签。只有你正在闭合的元素的结束标签才会被并入：在
  `<p>Hello <b>world|</p>` 中输入 `</b>` 会把 `</b>` 写在
  `</p>` 之前。标签名匹配不区分大小写。越过它输入时不会弹出补全列表。
- **自动重命名。** 编辑开始标签的名称会重命名它的结束标签，反之亦然。如果语言服务器知道哪些标签成对（HTML
  服务器、XML 的 lemminx、JSX 和 TSX 标签（包括片段）的 TypeScript 服务器，以及 Astro 服务器），
  一旦光标停在标签名中，Editora 就会询问它，并按它的回答进行。输入空格或其他不能作为名称一部分的字符会结束配对，
  因此 `<div class` 不会重命名结束标签。一次撤销会同时撤回一次按键和与之配对的重命名。
- **属性引号。** 在开始标签中，紧跟属性名输入 `=` 会插入在**输入或补全 = 之后的引号**
  （设置 → 编辑器 → 编辑，位于**自动闭合 HTML/XML 标签**旁边）中选择的引号，并把光标放在引号内：
  选择*双引号*（默认）时，`<a class=` 会得到 `<a class="|">`；选择*单引号*时会得到 `<a class='|'>`；
  *无引号*则让 `=` 保持原样。同样的选择也适用于从语言服务器的补全中选择的属性，并且在语言服务器关闭时也可以更改。
  - Angular 绑定也算作属性名：`(click)`、`[value]`、
    `[(ngModel)]` 或 `*ngIf` 之后的 `=` 同样会带来引号，例如
    `<button (click)="|">`。
  - 如果你接着自己输入了同样的引号，它会被当作开引号，因此输入 `class="x"` 仍然得到 `class="x"`。
  - 输入另一种引号会替换这一对引号，因此即使选择了双引号，输入 `class='x'` 也会得到
    `class='x'`。
  - 在这对引号仍为空时输入空格或 `>` 会撤回这对引号，
    因此输入 `a=>` 会得到 `a=>`。
  - 在模板标签（`{% %}`、`{{ }}`、`<% %>`）中，或在 `<script>` 的代码中（即使很长），不会添加引号。

  这属于自动闭合，适用于 HTML 页面和模板，不适用于 XML。

自动闭合和自动重命名默认开启。可以用设置 → 编辑器 →
编辑中的**自动闭合 HTML/XML 标签**和**自动重命名成对的 HTML/XML 标签**关闭它们，或者用
*视图: 切换自动闭合标签*（`view.toggleAutoCloseTags`）
和*视图: 切换自动重命名标签*（`view.toggleAutoRenameTag`）。

## 注释与缩进

**编辑: 切换注释**（`edit.toggleComment`；Emacs 键位映射中为 `M-;`，
其他键位映射中为 Ctrl+/，macOS 上为 ⌘/）会使用选区所在位置的语法：

- 标记中使用 `<!-- -->`，
- `<style>` 中使用 `/* */`，
- `<script>` 中使用 `//`。

在同时包含标签的行上，例如 `<script>init()</script>`，只有代码会被注释，使用 `/* */`。从标记延伸到
脚本或样式中的选区会被拒绝，状态栏会显示*选区从 HTML 延伸到了脚本、样式或 PHP 块：请分别注释各部分*。
`<script type="text/x-template">` 的内容算作标记。

**在模板中**，包含模板代码（`{% %}`、`{{ }}`、`{# #}`、
`<% %>`）的行会以模板引擎自己的语法注释，因为 HTML 注释阻止不了模板引擎：`<!-- {% include "x" %} -->` 仍然会包含，
`<!-- <% deleteAll() %> -->` 仍然会运行。

| 引擎 | 文件 | 注释 |
| --- | --- | --- |
| Jinja、Twig、Nunjucks | `.jinja`, `.jinja2`, `.j2`, `.twig`, `.njk` | `{# … #}` |
| Liquid | `.liquid` | `{% comment %} … {% endcomment %}` |
| ERB、EJS | `.erb`, `.ejs` | 每个标签都变成注释标签：`<%= x %>` 变为 `<%#= x %>` |
| Handlebars | `.hbs`, `.handlebars` | `{{!-- … --}}` |
| Mustache | `.mustache` | `<!-- … -->`，并且每个标签都变成注释标签：`{{x}}` 变为 `{{!x}}` |

Mustache 没有块注释：它的 `{{! }}` 在第一个 `}}` 处结束，因此被注释的行会提前结束。改为把行中的每个标签都变成注释标签
（`{{{x}}}` 变为 `{{!{x}}`，注释 `{{! c}}` 变为 `{{!! c}}`），
再把整行包在 `<!-- -->` 中。取消注释会同时撤销这两者。

在 ERB 和 EJS 中，已经是注释的标签（`<%# note %>`）在你注释它所在的块时会再得到一个
`#`，取消注释则会从每个标签上去掉一个 `#`，因此注释再取消注释一个块会还原你自己的
`<%# … %>` 注释。

`.html` 页面按它所使用的内容来判断：

- `<% %>` 是 ERB。
- 在带有 front matter 或位于 `_includes/` 或
  `_layouts/`（Jekyll）下的页面中，`{%` 或 `{#` 是 Liquid。否则是 Django 或 Jinja，每行各自得到
  `{# #}`，因为 Django 的注释只能有一行。
- Handlebars 块（`{{#each}}`、`{{/if}}`）使用 `{{!-- --}}`。
- Go 模板动作（Hugo 的 `{{ if }}`、`{{ range }}`）使用 `{{/* */}}`。
- 只有 Angular 或 Vue `{{ value }}` 的页面保留 `<!-- -->`。

不含模板代码的行保留 `<!-- -->`，会造成嵌套的注释会被拒绝。

**在 PHP 文件中**，HTML 部分用 `<!-- -->` 注释，开启 PHP 块的行中的代码在块内注释：`<?php echo 1; ?>` 变为
`<?php /* echo 1; */ ?>`。从单独的 `<?php` 行开始的选区会注释其下方的代码行。在只有 `<?php` 或 `<?=`
输出语句的行上，状态栏会显示*此行开启了一个 PHP 块：请注释开头标记之后的代码，或选中其下方的行*。

在开始标签之后按 **Enter** 会缩进下一行。在 `<script>` 或
`<style>` 中，Enter 改为遵循花括号规则：在 `{` 之后缩进，输入的 `}` 与其开头对齐。在 `<style>` 和 `</style>`（或
`<script>` 和 `</script>`）之间按 Enter 会打开一个缩进的行，并把结束标签放到下方单独的一行。

在行首空白中按 **Tab** 会重新缩进该行：

- 在内联的 `<script>` 或 `<style>` 中，Tab 遵循其中代码的花括号。第一行代码位于开始标签内一级，
  `</script>` 与 `<script>` 对齐。
- 在 `<pre>` 或 `<textarea>`（或 `<listing>`、`<xmp>`、
  `<plaintext>`）内的行上，Tab 保留该行的空白，并把光标移到缩进的末尾。在空行上，或光标位于行中间时，它会插入
  一级缩进。

这些行永远不会发送给语言服务器重新缩进，因此代码和预格式化文本不会被推到标记的缩进位置。

Enter 和 Tab 会像浏览器那样找到它们所在的 `<script>` 或 `<style>`，最多向回读取 100,000 个字符：长的内联脚本
一直到底都保持花括号规则，而脚本中包含 `'<style>'`
或 `'<pre>'` 的字符串不会让它结束，因为只有 `</script>` 才会。

## 折叠与结构

跨越多行的元素可以折叠。没有语言服务器时，Editora 会自己折叠它们：标签名匹配不区分大小写（`<DIV>`…`</div>`），
空元素不开启任何东西，`<script>` 和 `<style>` 的内容会被跳过，
因此包含 `a < b` 的脚本不会破坏它下方的折叠。服务器运行时，会使用它的折叠范围（见
[折叠与选择](/docs/lsp-editing#folding-and-selection)）。

**结构**会为页面生成大纲：

- **有服务器时**，结构、**结构: 跳转…** 和面包屑会列出每个元素，包括重复的同级元素（`<nav>` 中的每个链接、
  第二个 `<script>`），以及每个内联脚本中的函数。
- **没有服务器时**，Editora 以与服务器相同的方式标注元素
  （`header#hero.card`，先是标签，然后是 `#id`，再是 `.class`），并列出跨越多行的元素，以及单行的标题
  （`<h1>` 到 `<h6>`）和带有 `id` 的元素。省略的结束标签、空元素和脚本内容都会得到处理。
  XML 服务器的**结构元素上限**（见
  [XML 设置](/docs/xml#xml-settings)，默认为 5,000）限制列出的数量。

![打开了结构工具窗口且没有语言服务器的 widget.html：html、head、body、main.widget、h1、p#count.count 和 div.buttons，每项都带有行号](/screenshots/docs/html-structure.png "没有语言服务器时的结构：元素依次以标签、#id、.class 标注。")

## 拼写检查

在 HTML 页面中，访问者阅读的文本和注释会被检查。标签和属性名不会被检查，大多数属性值也不会。访问者确实会阅读的值会被检查：
`alt`、`title`、`placeholder`、`aria-label` 和
`aria-description`。`<script>`、`<style>`、`<pre>`、`<code>`、
`<kbd>`、`<samp>` 和 `<var>` 的内容会被跳过，而包含内联 `<script>` 的行的其余部分仍会被检查。注释中提到的标签
不会关闭检查，其名称也不会作为单词检查。模板表达式和标签（`{{ … }}`、`{% … %}`、`<% … %>`）无论在哪里都会被跳过，
`title` 和 `alt` 值中也是如此；模板注释（`{# #}`、
`<%# %>`）会作为正文检查。见
[拼写检查](/docs/languages#spell-checking)。

## 代码片段与新文件

代码片段按名称涵盖各个元素，带有 `div.` 和 `div#` 形式，`!` 和
`html5` 用于整个页面，`<style>` 和
`<script>` 中还有 CSS 和 JavaScript 代码片段；见 [HTML 代码片段](/docs/snippets-templates#html-snippets)。

**从模板新建文件**（`template.new`）中有 **HTML Page**（一个最小的
HTML5 页面）和 **HTML Page + CSS**（页面以及它所链接的样式表），两者都带有
`<!DOCTYPE html>`、`UTF-8` 和 viewport meta。**文件: 按类型新建文件…**
（`file.newFileOfType`）→ **HTML** 会创建同类页面。

## Emmet

在 [Emmet](https://emmet.io) 缩写之后按 Tab 会展开它，适用于 HTML 文件和 HTML 模板：

| 你输入 | 你得到 |
| --- | --- |
| `ul>li.item$*3` | 一个包含三项的列表，类名为 `item1` 到 `item3` |
| `nav>a{Home}+a{About}` | 一个带两个链接的 nav |
| `.card>h2+p` | 一个类为 `card` 的 `div`，其中包含一个标题和一个段落 |
| `table>tr*2>td*3` | 一个两行三列的表格 |
| `form>label+input[type=email name=email]` | 一个带有标签字段的表单 |

语法与 Emmet 相同：元素名（省略时为 `div`，或者父元素所暗示的元素：列表中为 `li`，行中为 `td`）、`#id`、`.class`、`[attr=value]` 和
`{text}`；`>` 进入内部，`+` 添加同级元素，`^` 向外退出，`*N` 重复，
`(…)` 分组。`$` 为重复的元素编号（`$$` 补零，`$@3` 从 3 开始，
`$@-` 倒数）。空的属性和元素是制表位：Tab 会依次经过它们，就像在代码片段中一样。花括号中的文本可以包含空格。

Tab 只展开明确是缩写的内容：使用了运算符的缩写，或者命名了单个 HTML 元素的缩写。像 `hello`、`file.txt` 或
`self-contained` 这样的普通单词保持输入的样子，`<script>`、
`<style>` 中、标签内部或模板标签（`{{ … }}`、`{% … %}`）内部的任何内容也是如此。当代码片段的触发词位于缩写末尾时
（`ul>li`），会展开整个缩写；单独输入的触发词（`a`）仍然是代码片段。**Emmet: 展开缩写**（`emmet.expandAbbreviation`）
会展开任何缩写，包括 `my-card` 这样的自定义元素。设置 → 代码片段中的**在 HTML 中用 Tab 展开 Emmet 缩写**
会关闭 Tab 展开。

## 跟随链接

在 `href`、`src`、`poster`、`action` 或类似属性上使用**转到定义**（`lsp.gotoDefinition`：Emacs 键位映射中为 `M-.`，
VS Code、CUA 和 Sublime 键位映射中为 F12，IntelliJ 键位映射中为 Ctrl+B）或 **Ctrl/Cmd-点击**，
会打开它所指定的文件。无论有没有 HTML 语言服务器都可以使用，LSP 关闭时也一样。

Editora 会先像浏览器那样自己解析链接，只有当结果在磁盘上找不到任何东西时才询问语言服务器：

- 会遵循页面的 `<base href>`，丢弃 `?query`，解码 `%20`、`%23`
  和其他转义。因此，带缓存刷新参数的 `style.css?v=3`、使用
  `<base href>` 的页面，以及名为 `C#notes.html` 的文件（链接写作
  `C%23notes.html`）都能打开各自的文件，HTML 服务器运行时也一样。
- 以根开头的链接（`/css/site.css`）从
  [HTML 语言服务器](/docs/html-language-server)为该页面使用的根目录开始，无论服务器是否在运行：对于项目中的页面，就是项目。
  对于项目之外的页面，是从页面自己的文件夹向上最近的一个包含
  `package.json` 或 `.git` 的文件夹（位于你的主文件夹或更上层的不算），否则是页面自己的站点，即包含其顶层 `index.html` 的文件夹，
  与[实时预览](/docs/html-live-preview#what-is-served)找到的一样。
  [标记检查](#markup-checks)使用同一个根目录。
- 带有 `#fragment` 的链接会在 `id`（或
  `<a name>`）匹配的元素处打开文件。只有 `#top` 的链接会在页面内移动。没有指向任何元素的片段
  会显示*没有 id 为“top”的元素*。
- 指向文件夹的链接会打开其 `index.html`。没有 index.html 的文件夹会显示
  *pages/ 是没有 index.html 的文件夹*。
- 网址每次都会询问 **在浏览器中打开 https://…？**，并提供**打开**，然后在你的浏览器中打开。
- 指向不存在的文件的链接会显示*未找到文件：missing.html*。
  `mailto:`、`javascript:` 和模板值（`{{ url }}`）会显示 *… 没有可打开的内容*。

## 标记检查

Editora 会自己检查 HTML 页面的标记，并把三种情况标为警告：

- 从未闭合的元素：*元素 \<div\> 未闭合*；
- 没有闭合任何东西的结束标签：*结束标签 \</span\> 没有对应的打开元素*；
- 指向不存在的本地文件的链接：*未找到文件：missing.html*。

结束标签可选的元素（`<li>`、`<p>`、`<td>`、`<option>` 以及 HTML 允许的其他元素）、空元素、注释以及 `<script>` 和
`<style>` 的内容永远不计入。与浏览器中一样，`/>` 只闭合空元素或
`<svg>` 或 `<math>` 内的元素：`<div/>` 和 `<x-icon/>` 会打开它们的元素，
而压缩后的 `<a href=/about/>` 是普通的开始标签。

**Angular 模板**由 Angular 编译，它会用 `/>` 闭合任何元素，
因此 `<app-header />` 在那里是闭合的。当页面是 `*.component.html` 文件、其上方的某个文件夹中有 `angular.json`（直到项目根目录为止），
或者它在仅用于展示的代码之外使用了 Angular 语法（`@if (…) {`、
`@for`、`@switch`、`@defer`、`*ngIf=`、`[value]="…"`、`(click)="…"`）时，页面就算作 Angular 模板。
普通 HTML 页面仍会把 `<my-el />` 报告为未闭合。

缺失文件检查只查看最后一部分带有扩展名的链接，因此
`/about` 和 `docs/` 这样的路由不会被标出；它还会跳过网址、表单的
`action` 和 `<base>`。它只对本机上的页面运行。当文件是为站点的构建工具准备的时，链接不会被报告：

- 以根开头的链接（或以根开头的 `<base href>` 下的任何链接）指向项目
  `public/` 或 `static/` 文件夹中的文件（Vite、Create React
  App、Angular、SvelteKit、Hugo）；没有项目时，页面旁边的这些文件夹也算；
- 相对于页面的链接指向
  `public/` 或 `static/` 下同一路径的文件，而项目根目录中有构建工具的文件：`package.json`、
  `angular.json`、`vite.config.*`、`svelte.config.*`、`hugo.toml`（`.yaml`、
  `.json`）或 `config.toml`。在一个都没有的普通静态站点上，文件只存在于 `public/` 下的相对于页面的链接会被报告为
  缺失，因为没有东西会从那里提供它；
- `assets/` 不是这些文件夹之一（Angular 在 `/assets/` 提供 `src/assets`，
  而 Hugo 会构建它的 `assets/` 而不是直接发布）：文件只在 `assets/img/logo.png` 的
  `img/logo.png` 链接会被报告为缺失；
- 在 Angular 模板中，相对于页面的链接指向应用源码文件夹
  （上方最近的一个包含 `index.html` 的文件夹，通常是 `src/`）或项目的 `public/` 或 `static/` 中的文件，
  因此组件的 `assets/logo.svg` 会在 `src/assets/` 中找到；
- 链接中包含构建占位符，例如 `%PUBLIC_URL%`；
- 缺失的 `.css` 在同一文件夹中有同名的 `.scss`、`.sass` 或 `.less`
  源文件（Jekyll 会从中构建 `assets/css/style.css`）。

以根开头的链接从与
[转到定义](#following-links)相同的根目录开始，对于项目之外的页面也是如此。

这些标记会跟随磁盘：创建、删除或重命名被链接的文件都会更新它们，而无需编辑页面。

**模板页面。** 使用模板语法（Django、Jinja、
Jekyll、Hugo、Handlebars、ERB：`{% %}`、`{# #}`、`<% %>`、`{{#each}}`、
`{{ if }}`…）的 `.html` 页面不会检查未闭合的元素和多余的结束标签，因为
它的标签分散在多个文件中；但它的链接仍会被检查。对于项目根目录和页面之间存在模板文件夹（`templates/`、`_includes/`、`_layouts/`、`layouts/`、
`partials/`、`_partials/` 或 `includes/`）的页面也是如此。只有 Angular 或 Vue `{{ value }}` 的页面照常检查。
模板语法只在页面自己的标记中才算数，在它展示的代码或作为数据保存的代码中不算：在 `<pre>` 或 `<code>`（或
`<textarea>`、注释、`<style>` 或 `<script>`）中展示 `{% if %}` 的页面，或者把 Underscore
模板放在 `<script type="text/template">` 中的页面，仍会检查未闭合的
元素，并且仍会被格式化。

有 HTML 语言服务器时，这些警告会与服务器自己的诊断一起出现在问题窗口和问题计数器中，来源为 `editora`。
没有服务器时，它们在页面中显示为波浪线，悬停时显示消息，但不会出现在问题窗口中。

这些检查适用于 `.html` 和 `.htm` 文件，不适用于 `.xhtml` 或模板。它们
默认开启；可以用设置 → 编辑器 → 编辑中的 **HTML 标记检查**关闭它们。

## 相关文件

从页面运行**转到: 相关文件**（`nav.relatedFile`）时，会首先提供它加载的样式表和
脚本（`<link href>`、`<script src>`）中存在的那些。
从 `.css`、`.js` 或 `.mjs` 文件运行时，会提供加载它的项目页面。
这个方向读取项目中已索引的页面，因此需要
[符号索引](/docs/code-navigation#go-to-symbol-in-project)。见
[转到相关文件](/docs/code-navigation#go-to-related-file)。

## 格式化

**格式化文档**（`lsp.formatDocument`：Emacs 键位映射中为 `C-c l f`，
VS Code、CUA 和 Sublime 键位映射中为 Shift+Alt+F，IntelliJ 键位映射中为 Ctrl+Alt+L）
无论有没有语言服务器都可以格式化 HTML 文件。

**有服务器时**，使用它的格式化程序，并采用
[HTML 卡片](/docs/html-language-server#settings--lsp--html)上的设置：

- `<pre>`、`<code>` 和 `<textarea>` 的内容完全保持原样，
  因此代码示例和 textarea 的默认值会保留其中的空格。`<script>`
  代码永远不会按 HTML 重新排版；它按 JavaScript 格式化。
- 末尾换行由 Editora 自己保留，而不是由服务器：当文件的 EditorConfig `insert_final_newline` 要求时，
  否则当项目的 `html` 对象设置了 `format.endWithNewline` 时，否则当文件之前就有末尾换行时，文件以一个换行结尾。
  因此每个 `</style>` 之前不会出现空行，格式化一个已经格式化过的页面会显示*已是格式化状态*，并且不留下撤销
  步骤，在 `insert_final_newline = true` 时也是如此。
- `<script>` 中的代码采用 VS Code 的 JavaScript 空格风格
  （`function f() { return 1 }`），`<style>` 则采用 VS Code 的 CSS 格式化。
- 长行在文件的 EditorConfig `max_line_length` 处换行（为
  `off` 时从不换行），否则在**在此列换行**处换行（默认为 120）。
- 缩进使用文件自己的缩进：EditorConfig 的 `indent_style` 和
  `indent_size`，否则是文件已经在使用的缩进。

**格式化选区**只格式化选中的行。当服务器超时、
停止或拒绝时，状态栏会显示 *格式化失败：…* 及原因，
而不是*已是格式化状态*。

**没有服务器时**（LSP 关闭，或没有运行 HTML 服务器），Editora 自己的
格式化程序会把每个块级元素放在单独的一行，并按嵌套缩进，使用文件的缩进单位。

- 只有块级元素才会单独占一行。其他一切都留在它所在的文本行中：`<select>`、`<textarea>`、`<svg>`、`<video>`、自定义
  元素，以及单词中间的注释（`foo<!-- x -->bar`），因此格式化不会在渲染后的页面中添加空格。
- `<pre>` 和 `<textarea>` 的内容完全保留。`<style>` 中的代码，或 JavaScript 或 JSON `<script>` 中的代码，
  保留其自身的相对缩进并随开始标签移动，位于它内部一级；单独一行的结束标签与开始标签对齐。当代码中的字符串跨越多行时，
  只移动结束标签。
- 其他任何脚本，例如包含
  Vue 或 Underscore 模板的 `<script type="text/x-template">`，都完全保持原样。
- 在使用 Angular 控制流的页面中，`@if`、`@for`、
  `@switch`、`@case` 或 `@defer` 块的行（以及 `} @else {` 之后的行）在块内缩进一级，
  结束它的 `}` 与其 `@` 对齐。
- 文本周围你自己的换行会被保留，连续的空行最多保留一行。

它会显示*已用内置 HTML 格式化程序格式化*。当某个标签、注释、
脚本或 `<pre>` 未闭合时，它会显示*未格式化：有标签、注释、脚本或 \<pre\> 未闭合*，并且不做任何更改。

**模板页面不会被格式化**，无论有没有服务器：在自己的标记中使用模板语法（Django、Jinja、Hugo、Handlebars、ERB：`{% %}`、
`<% %>`、`{{#each}}`、`{{ if }}`…）的 `.html`
页面（判断方式与[标记检查](#markup-checks)相同）会保持原样，并显示*未格式化：此页面使用了模板语法*，
因为格式化程序会破坏它的标签。在没有服务器读取的 HTML 模板文件（Jinja、Twig、ERB…）中，“格式化文档”会显示
*此文件没有可用的格式化程序*，无论 LSP 开启还是关闭。Handlebars 文件
（`.hbs`）仍然会用服务器格式化。

## 更多 HTML 内容

- [HTML 语言服务器](/docs/html-language-server)：安装 HTML 语言服务器，它带来的补全、悬停提示和检查，颜色选择器，它的设置，以及它不做的事。
- [HTML 实时预览](/docs/html-live-preview)：从 Editora 的本地服务器在浏览器中打开 HTML 页面，并在你输入时重新加载，适用于本地、加密和远程文件。

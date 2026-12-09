---
title: XML & pom.xml
description: "lemminx XML 服务器及其设置、没有它时的工作方式，以及感知 Maven 的 pom.xml 服务器。"
source: e6ec81625364
---

XML 文件的代码智能来自 lemminx，Maven 的 `pom.xml` 则来自 lemminx 及其 Maven 扩展。

## 语言服务器

XML 文件使用 **lemminx**，即 Red Hat 的 XML 语言服务器。Editora 会安装它的一个
固定版本（见[安装 lemminx](#installing-lemminx)），而受信任文件夹中的
`pom.xml` 会改用
[感知 Maven 的服务器](#pomxml-and-the-maven-server)。如果语言
服务器已关闭（设置 → LSP），窗口打开的第一个 XML 文件会询问
是否开启它们，每个窗口只问一次。

除了 `.xml`、`.xsd`、`.xsl` 和其他常见扩展名，下面这些 XML
方言也会作为 XML 打开，带有高亮、折叠、注释和语言
服务器：DTD 及其实体文件和模块文件（`.dtd`、`.ent`、`.mod`），
RELAX NG（`.rng`），XSL-FO（`.fo`），XSpec，Schematron（`.sch`），MSBuild 和
NuGet 文件（`.csproj`、`.vbproj`、`.fsproj`、`.props`、`.targets`、`.nuspec`），
`.resx`，XAML，XLIFF（`.xlf`、`.xliff`），属性列表（`.plist`），XUL，KML，
GPX，JSP 标签库（`.tld`），Java Web Start（`.jnlp`），XMI 和 DITA
（`.dita`、`.ditamap`）。文件名看不出语言、且以
`<?xml` 开头的文件（例如 `AndroidManifest`）也是 XML；见
[文件名看不出语言时](/docs/languages#when-the-file-name-says-nothing)。

其中五个扩展名也属于其他格式，因此 `.mod`、`.sch`、
`.props`、`.targets` 或 `.fo` 文件只有在其文本以
`<` 开头时（忽略开头的空行或字节顺序标记）才会作为 XML 打开。Modula-2 模块或 KiCad
原理图会作为纯文本打开，永远不会交给 XML 服务器。在这类文件顶部输入 `<`
会让它重新成为 XML；你自己选择的语言或 shebang 会保留。

项目中的 XML 文件共用一个服务器，项目之外的每个 XML 文件
则在**每个窗口中再共用一个**，无论它位于哪个文件夹或 Maven 模块，
而不是每个文件夹一个服务器；状态行把后者的文件夹称为
*项目之外的文件*。XML 文件在
**100,000 行**以内会保留服务器，即使超过了**超过以下行数时关闭语言服务器**
的上限（默认为 50,000 行）；从 200,000 行（或 16 MB）起，每个文件都会
以大文件模式打开，不带语言服务器（见
[性能](/docs/troubleshooting#performance)）。

### XML 服务器提供的功能

- **验证**：根据文件的 XSD、DTD 或 RELAX NG 语法进行验证。没有指明
  语法的文件不会得到 "No grammar constraints" 问题；见
  [没有语法的文件](#xml-settings)。
- **补全**：模式中的元素、属性和枚举值。
  在 `<` 之后和元素内部，它们排在最前面；*Insert Comment* 和 *Insert
  CDATA* 排在最后。
- **转到定义**以及 Ctrl/Cmd 单击：在 `schemaLocation`、DOCTYPE
  系统标识符或 `xml-model` href 上会打开该模式或 DTD；在 `xsl:include` 或 `xsl:import`
  （或 XInclude `xi:include`）的 `href` 上会打开
  该文件，路径相对于文档所在的文件夹解析。百分号编码的 href
  （`sub%20dir/lib.xsl`）、`file:` URI 以及默认命名空间中的 XInclude
  同样有效，`file://localhost/…` 和带 `?query` 的 href 也一样。在
  XSD 中的 `schemaLocation`（`xs:include`、`xs:import`）上，它会打开
  被包含的模式。当链接指向的文件不存在时（包含文件、模式
  位置、DOCTYPE），状态行会显示 *lib.xsl 不存在*。在
  绑定到 XSD 的元素或属性上，它会转到 XSD 中的声明。
  Maven 服务器上的 `pom.xml` 也一样：在其模式位置上，或在
  Maven 扩展不处理的元素上按 F12，会转到 POM 模式。
- **显示文档**和**显示光标处的问题**会把光标处的整个问题
  显示在任何文档之上，包括 lemminx 列出的
  此处允许的元素或值。
- **格式化文档**通过服务器格式化，使用 VS Code 的 XML
  默认值，并遵循[下面的设置](#xml-settings)：最多保留连续两个
  空行；写成多行的开始标签（例如 pom 的 `<project>` 头）保留
  其换行，续行缩进两格；注释和 CDATA 保持原样。元素文本中
  连续的空格和换行会被合并，除非该
  元素列在**保持原样的文本元素**中，或带有
  `xml:space="preserve"`。
- **Tab** 会按服务器格式化的方式重新缩进当前行，
  光标位于元素的开始标签内时也是如此。服务器没有
  应答时，Tab 按没有服务器时的方式缩进。
- **快速修复**。在没有语法的文件上，lemminx 的 *Generate … and
  bind* 修复（XSD、DTD 或 RelaxNG）会在文档旁写入语法文件，
  并用 `xsi:noNamespaceSchemaLocation`、DOCTYPE
  或 `xml-model` 将文档绑定到它。只有在
  [没有语法的文件](#xml-settings)会报告问题时才提供这些修复；**XML: 生成
  语法…** 则无论该设置如何都会提供。*Bind to existing
  grammar/schema* 的作用与 **XML: 绑定到语法…** 相同。无法
  应用的修复会关闭它打开的标签页。生成的语法和修复按文件当前的
  缩进方式缩进，而不是按打开时的缩进方式。
  *Minify XML* 不会作为某个问题的修复提供；它在“生成”下，
  以及在没有问题的行上的代码操作中。
- **重命名**：在服务器拒绝的地方，它会说明无法重命名，而不是
  打开一个什么也不做的对话框。
- **Code Lens**：在开启 Code Lens 时，XSD 和 DTD 声明上会显示其引用数量。
  服务器表示它们已更改时会重新请求，
  例如在你更改 XML 目录之后。

与之配套的有四个命令面板命令：

| 命令 | 作用 |
| --- | --- |
| **XML: 重新验证文件** | 在文件的模式或 DTD 在磁盘上更改后重新验证该文件。也适用于 Maven 服务器上的 `pom.xml`。 |
| **XML: 重新验证所有打开的文件** | 丢弃缓存的语法，并重新验证每个打开的 XML 文件。 |
| **XML: 绑定到语法…** | 选择一个 XSD、DTD 或 RELAX NG 文件，然后通过模式位置（`xsi:noNamespaceSchemaLocation` 或 `xsi:schemaLocation`）、DOCTYPE 或 `<?xml-model?>` 指令将文档绑定到它。仅限本地文件。Schematron `xml-model` 包含的是规则而不是语法，因此不算作绑定。 |
| **XML: 生成语法…** | 请服务器根据文件生成语法（XSD、DTD 或 RELAX NG，通过模式位置、DOCTYPE 或 `xml-model` 绑定），让你从中选择一个，然后将其写在文件旁并把文件绑定到它。仅限带有根元素的本地文件。XSD 可以在任何文件夹中生成，无论是否受信任：Editora 自带 lemminx 生成它所需的 W3C 模式。已有 DOCTYPE 的文件不会再被提供第二个。 |

两个绑定命令都不会改动已经绑定的文件：状态
行会说明它绑定到了什么、通过什么绑定（外部 DOCTYPE、
`xml-model` 或根元素上的模式位置），因此请先移除该绑定。
只包含内部子集的 DOCTYPE 不算绑定；这时 DTD 会通过
`xml-model` 绑定，而不是第二个 DOCTYPE。对于根
元素位于某个命名空间中的文档，两个 XSD 选项会被省略：lemminx
生成的模式没有命名空间，会让文档立即验证失败。

在 Editora 之外更改的模式、DTD 或 RELAX NG 文件（在别处编辑、
由构建重新生成，或因拉取或检出而改变）会让使用它的已打开
XML 文件重新验证；即使其文件夹在项目树中处于折叠状态、
该模式本身在后台标签页中打开，或在你重新加载它之后，也是如此。

![第 11 行结束标签拼写错误的 config.xml，问题窗口列出 XML 服务器的错误：The element type author must be terminated by the matching end-tag </author> (ETagRequired)；状态栏显示 LSP: lemminx](/screenshots/docs/xml-problems.png "来自 lemminx 的格式良好性错误，显示在编辑器和“问题”中。")

### XML 设置

**设置 → LSP** 中的 **XML** 卡片包含服务器的设置，分在
三个标题下：**验证**、**格式化（XML 服务器）** 和**结构**。
设置搜索匹配到某一行时，也会显示其标题。Editora 在
服务器启动时发送这些设置（Maven `pom.xml` 服务器也会收到），
更改会直接传给正在运行的服务器，无需重启。

| 设置 | 选项 | 默认值 |
| --- | --- | --- |
| **下载模式** | 从不 · 仅在受信任的文件夹中 · 始终 | 仅在受信任的文件夹中 |
| **没有语法的文件** | 无 · 提示 · 警告 | 无 |
| **XML 目录** | OASIS 目录文件，以分号分隔 | 无 |
| **模式关联** | `pattern=schema` 条目，以分号分隔 | 无 |
| **格式化时换行长文本** | 开 · 关 | 关 |
| **保持原样的文本元素** | 元素名称，以分号分隔 | `xsl:text`、`xsl:comment`、`xsl:processing-instruction`、`literallayout`、`programlisting`、`screen`、`synopsis`、`pre`、`xd:pre` |
| **格式化时的属性** | 保持原样 · 每行一个 · 每行一个，与第一个对齐 | 保持原样 |
| **格式化时的空元素** | 保持原样 · 折叠为 `<a/>` · 展开为 `<a></a>` | 保持原样 |
| **/> 前加空格** | 开（`<a />`）· 关（`<a/>`） | 开 |
| **结构元素上限** | 一个数字 | 5,000 |

- **下载模式**决定 lemminx 是否可以从互联网获取文件指明的 XSD、DTD 和
  RELAX NG 语法（`xsi:schemaLocation`、DOCTYPE、`xml-model`），
  包括明文 http。选择*仅在受信任的文件夹中*时，
  [受信任文件夹](/docs/trusted-folders)中的文件会得到其
  模式，信任一个文件夹就会为它开启下载。打开的
  项目之外的文件永远不在受信任文件夹中。当某个模式因为
  文件所在的文件夹不受信任而未下载时，文件会提示这一点，并带有
  **信任文件夹**按钮，状态行会指出**工作区: 信任此
  文件夹**和这项设置。信任后无需重启即可开启下载。
  状态行只指出有用的办法：设置为*从不*时指出这项设置，
  对项目之外的文件则建议将其文件夹作为项目打开。
  外部实体永远不会被解析。
- **没有语法的文件**：提示会和警告一样
  列在问题窗口中。
- **XML 目录**把模式和 DTD 地址映射到本地副本，使它们
  无需下载即可工作。相对路径会在每个项目的根
  文件夹中查找。
- **模式关联**按名称把文件绑定到语法，例如
  `*.myconf.xml=schemas/myconf.xsd`。不含文件夹的模式匹配任何文件夹中的该
  文件名，相对的模式路径位于项目的根
  文件夹下。因此相对路径只适用于打开的项目中的文件；
  项目之外的文件只会得到模式为绝对路径或
  URL 的关联。相对的目录路径也是如此。
- **格式化时换行长文本**在编辑器的填充列（“填充段落”
  折行所在的列）处折行文本和较长的标签。关闭时不换行，但
  元素文本中连续的空格和换行仍会合并。缩进
  始终遵循文件自身的缩进。
- **保持原样的文本元素**列出服务器永远不重排其文本的
  元素：默认是 XSLT 的 `xsl:text` 及其同类元素，以及 DocBook 和 HTML
  中的原样元素，如 `pre` 和 `programlisting`。带有
  `xml:space="preserve"` 的元素始终保持原样。列表为空时，会重排
  每个元素的文本。
- **格式化时的属性**、**格式化时的空元素**和 **/> 前加空格**设置
  与换行设置一样，只通过服务器生效。
- **结构元素上限**限制结构和折叠为一个文件列出
  多少个元素，无论有没有服务器。文件达到上限时，状态
  行会指出这项设置。重新打开文件才能应用新的上限。

lemminx 下载的模式保存在 Editora 配置文件夹下的 `cache/lemminx` 中，
而不是 `~/.lemminx`，导出设置时不包含它们。
[诊断](/docs/doctor)的 **XML 模式缓存**行显示其
大小和文件夹，并带有**清除**。

### 没有 XML 服务器时

- **格式化文档**对 XML 仍然有效：内置格式化工具会把每个元素
  放在一行上，使用文件自身的缩进。文本、CDATA 和
  `xml:space="preserve"` 的内容完全保持原样，最多保留连续两个
  空行，与前面内容同一行的注释会留在
  原处，光标会停在原来的字符上。标签不能正确
  嵌套的文件不会被改动，并显示“格式不正确”的消息。格式化在
  后台进行，因此大文件不会让窗口卡住。如果你在此期间切换标签页，
  结果仍会写入那个文件，状态行会指出
  它；如果你在此期间编辑了该文件，则不做任何更改，状态行会
  提示重新运行。格式化进行中对同一文件再运行“格式化文档”会
  提示正在格式化；其他标签页可以同时格式化。在大文件模式下，如果格式化
  会让行数增加一倍以上，它会先询问
  （*格式化 big.xml？*）。这个格式化工具会忽略上面的格式化设置，
  那些设置只通过 lemminx 生效。
- **结构**列出每个元素（包括叶子元素），用其限定
  名称及其 `name`、`id`、`match` 或 `ref` 属性命名，例如
  `xs:element name="note"` 或 `xsl:template match="/"`。有服务器时，
  大纲只显示文档本身，不含 lemminx 的 *Grammars* 行。
- **DTD**（`.dtd`、`.ent`、`.mod`）在结构中列出其声明：每个
  元素及其属性，然后是其实体（`&name;` 和 `%name;`）和
  记号。注释和 `IGNORE` 段会被跳过。有服务器时，
  使用 lemminx 自己的大纲。DTD 没有 XML 树预览。
- **自动闭合 HTML/XML 标签**：在 Editora 插入的结束标签之后，按习惯再输入
  一次结束标签（`x</from>`）会越过它，而不是写出第二个，
  但仅限于它是你正在闭合的元素的结束标签。在
  `<p>Hello <b>world|</p>` 中输入 `</b>` 会在 `</p>` 之前写入 `</b>`，而
  `</itme>` 这样的拼写错误会成为一个独立的标签，而不是重命名其后的结束
  标签。越过结束标签期间，每个按键都作用于你
  输入的内容，而不是结束标签：Backspace、Ctrl/Shift/Alt+Backspace、Delete、
  Enter、Tab、粘贴以及 Emacs 的剪切命令。`>` 之前有空格也没关系，
  移动光标会结束越过状态。HTML 中也是如此，其中标签名
  不区分大小写匹配。开启自动重命名时，在标签名上使用 Emacs 的单词剪切命令（M-DEL、M-d）
  会让光标留在该标签中，因此重新输入闭合标签的名称
  会重命名其自身的元素。

### 安装 lemminx

XML 卡片上的**安装…**、XML 文件上的横幅，或 **安装: 语言
服务器…** 会安装 **lemminx 0.31.2**，即 GitHub 上 Red Hat 的
vscode-xml 0.29.3 版本中的原生构建（约 17 MB）。下载文件以及其中的
程序都会根据该版本发布的 SHA-256 进行校验。安装的
服务器在保留之前会先接受一次请求测试。设置和
[诊断](/docs/doctor)会显示正在运行的 lemminx 版本，当更新的 Editora 改用更新的版本时，
诊断会提供**更新…**。

安装后设置中的 XML 命令保持为空，而空命令会先运行
Editora 自己的副本，再考虑 `PATH` 中的任何程序。因此**恢复默认值**，或
从另一台计算机导入的设置，都能保持连接。

XML 服务器关闭时不会显示横幅。当你设置的 XML
命令指向一个不存在的程序时，它会打开设置，而不是
覆盖安装。

lemminx 的原生构建在 Linux 上需要 **glibc 2.34** 或更高版本。在较旧的
系统上，“安装”会说明这一点且不安装任何内容；如果已安装
[Maven `pom.xml` 服务器](#pomxml-and-the-maven-server)，
XML 文件会改用其 Java 版 lemminx，在设置和诊断中显示为 *Java 版 lemminx
0.30.1（后备）*。这个后备是纯 XML：它从不
加载 Maven 扩展，因此不受信任文件夹中的 pom 只做模式检查，
它也会验证和补全 RELAX NG。Editora 在安装服务器的 jar 时会移除其中的签名
文件（并在下次启动时修正之前的
安装），RELAX NG 支持需要这样做。你自己设置的、会加载 lemminx-maven 的 XML
命令不会被启动：状态
栏会说明原因，设置 → LSP 将其显示为问题，诊断将其显示为错误。
在 XML 使用其 Java 版 lemminx 运行期间，更新 Maven 服务器也会停止 XML。一启动就
退出的服务器会在状态行、设置和
诊断中显示它自己的错误消息，而不是*已找到*和*正常*。

### pom.xml 和 Maven 服务器

`pom.xml` 会使用**感知 Maven 的服务器**：JVM lemminx 加上
lemminx-maven 扩展，在设置、诊断和
状态栏中显示为 **lemminx-maven**。它增加了依赖项、插件和 GAV 补全，
`<scope>`、`<packaging>`、阶段、目标以及插件 `<configuration>`
参数的补全，显示依赖项受管理版本及其管理位置的悬停提示，
在父项目、属性、模块和插件上的转到定义，Maven 自身的
检查（无法解析的构件、缺失或重复的受管理
版本、缺失的模块），以及 *Extract as new property* 等重构。
其他所有 XML 文件仍使用快速的原生 lemminx，
[XML 设置](#xml-settings)同时适用于两者。

它运行在 设置 → 构建工具 中选择的**默认 JDK** 上（否则使用 `PATH` 中的 `java`），“安装…”和
服务器本身都是如此。它的根是一条连续链中最外层的 pom，因此
多模块反应堆由一个 JVM 服务：无论是在打开的项目中、在没有
项目时打开，还是打开的项目旁边的 Maven 项目。只有当服务器
报告其自身的 Maven 初始化完成后，状态栏才会显示*已加载并就绪*，
因为它在能够应答请求之前很久就已完成握手。它的
诊断以服务器命名，模式的 "resource is downloading"
通知显示为信息而不是错误，构件补全中会省略 `${…}` 属性项，
除非你输入了 `$`。

**文件夹信任。** 为了构建 pom 的 Maven 模型，lemminx-maven 会从
pom 指明的仓库获取 pom 指明的父项目、BOM、插件和扩展，
并把插件代码加载到它的 JVM 中。因此它只服务
[受信任文件夹](/docs/trusted-folders)中的 pom：它将要运行的文件夹
（反应堆的顶层）必须受信任。其他任何 `pom.xml` 都用
纯 XML 服务器编辑，它会根据自带的 POM
模式验证和补全，其标签页会显示*在你信任此文件夹之前，感知 Maven 的编辑功能处于关闭状态*，
并带有**信任文件夹**和**暂不**。**信任文件夹**，或
命令面板中的**工作区: 信任此文件夹**，会先询问（默认为“取消”），
然后在文件位于打开的项目中时信任该项目，否则信任该
pom 自己的反应堆。对于项目之外的其他文件，它什么也不信任：
请先将该文件的文件夹作为项目打开。在每个窗口中，该文件夹中打开的
pom（包括后台标签页）随后会立即转到 Maven 服务器。撤销
该信任（设置 → 高级 → 受信任的文件夹）会停止该文件夹上的 Maven 服务器，
并把其 pom 连同诊断一起移回 XML 服务器。
在 Maven 服务器未安装时，不受信任文件夹中的 pom 会改为
提供安装，并说明它只在你信任的文件夹中运行。

**自带的 POM 模式。** Editora 自带 Maven POM 4.0.0 和 4.1.0 模式，
并把它们的目录交给本机上的两个 XML 服务器，排在你
自己的目录之前。因此指明 `maven-4.0.0.xsd`（通过 http 或 https，或较旧的
`maven-v4_0_0.xsd`）的 pom 在关闭模式下载、位于不受信任文件夹中或不在任何项目中时，
都能验证和补全。这些副本位于 Editora 配置文件夹下的 `cache/schemas` 中；
诊断中 XML 模式缓存的**清除**不会删除它们。

**补全**会列出本地仓库（`~/.m2`）中的构件。**补全 pom.xml 坐标时
搜索 Maven Central**（位于 设置 → LSP 中该服务器的卡片上，
默认关闭）还会在你输入时查询 search.maven.org，因此
你输入的内容会发送给它；不会预先下载任何内容。更改该
设置会重启服务器。Editora 会告诉服务器使用哪个本地仓库，
并像 Maven 那样展开 `<localRepository>` 中的 `${env.…}` 和系统属性。
lemminx-maven 把它解析的内容保存在该仓库旁边的 `.lemminx-maven` 中：
默认是 `~/.m2/.lemminx-maven`，或者位于 `~/.m2/settings.xml` 中
`<localRepository>` 指明的文件夹旁边。`${env.*}` 属性
补全会列出变量名，但从不显示其值。[诊断](/docs/doctor)将其列为
**lemminx-maven 构件存储**，并带有**清除**。

**安装它。** 在 Maven 服务器未安装时，受信任
文件夹中的 `pom.xml` 会在横幅中提供安装，说明它增加的功能，并带有**安装**
和**暂不**。“安装”会从 Eclipse 仓库和 Maven Central 下载 lemminx-maven 0.12.0
以及其捆绑包未包含的三个库（Guava、Commons Lang 和 jsoup），共约 16 MB，
每个都按版本和校验和固定，放入同一个文件夹。然后它会启动服务器，并在
保留安装之前向它发送一次悬停请求。无法应答的服务器会被拒绝并说明原因，
之前的安装保持不变。当你为
服务器设置的命令指向一个不存在的程序时，横幅会改为提供**设置…**。
安装后设置中的命令保持为空，而空命令
运行 Editora 自己的副本，因此**恢复默认值**会保留它。

缺少任何 jar，或其 jsoup 不是 1.14 版本的文件夹，
不算已安装：`pom.xml` 会回退到 XML 服务器，设置 →
LSP 卡片显示 *lemminx-maven：不完整 — 点击“安装…”修复*，
[诊断](/docs/doctor)会在
**安装…** 按钮旁指出缺失的 jar。点击一次即可修复该文件夹。“安装”会放入 jsoup
1.14.3，这是服务器的文档渲染器所需的版本系列；如果 jsoup 版本更新，
在带有模式文档的元素上的每次悬停都会失败。

**编辑 pom 时：**

- **结构**用 `groupId:artifactId` 命名 `dependency`、`plugin`、`exclusion` 或 `extension`，
  用 `id` 命名 `profile`、`execution`、`repository` 或
  `pluginRepository`，在 Maven 服务器和 XML 服务器上都是如此。
- 插件或依赖项上的**悬停提示**会链接到管理它的 pom；
  点击该链接会在管理它的那一行打开该 pom。任何以 `#L28` 或 `#L28,22`
  结尾的 `file:` 链接都会在对应的行和列打开文件，除非
  有同名的 Markdown 标题。
- ***Extract as new property in parent*** 在父 pom 打开或
  关闭时都可以使用。如果父 pom 有未保存的更改，或在
  请求之后在磁盘上发生了更改，编辑会被拒绝并说明原因；请保存后重试。
- **格式错误的 pom**（在磁盘上不是格式良好的 XML）会让
  lemminx-maven 的依赖项补全在所有地方失效，只提供 *Insert
  Comment* 和 *Insert CDATA*。Editora 会把这样的 pom 从 Maven
  服务器的工作区中排除，使 groupId、artifactId 和版本补全
  继续工作，并在状态栏中指出它：*已排除 broken/pom.xml（XML 格式不正确，
  第 11 行）…*。它查看 Maven 服务器读取的文件：
  深度不超过十层文件夹的 `pom*.xml`、`*pom.xml` 和 `*.pom`，包括 `node_modules` 和
  `build`，但不包括隐藏文件夹或 `target`。只有在
  Maven 服务器自己报告失败时，Editora 才会采取行动，因此真正为空的应答
  不会改变任何东西。
- lemminx-maven 也会在某些格式良好的 XML pom 上失败：在它
  无法离线解析的父项目之下，某个标签出现了两次或拼写错误，或者 DOCTYPE 声明了实体。这时状态栏会提示一次 Maven 补全
  已关闭，并指出可能的 pom 和行号，例如 *…可能是
  dup/pom.xml（`<dependencies>` 出现两次，第 13 行）*；应用日志中有
  服务器自己的消息。
- 该 pom 修好后（在 Editora 中保存，或通过检出或其他
  编辑器修好，位于任何文件夹中），Editora 只会为该项目重启 Maven 服务器，
  其打开的 pom 会立即转到新服务器。每个项目的 Maven
  服务器各自报告*已加载并就绪*。
- **XML: 重新验证文件**会重新验证该 pom。

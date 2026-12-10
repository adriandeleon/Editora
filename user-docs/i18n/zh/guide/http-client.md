---
title: HTTP 客户端
description: "从 .http 和 .rest 文件发送 HTTP 请求，支持环境、变量和链式请求。"
source: 4f93c48e1fad
---

打开 `.http` 或 `.rest` 文件，点击请求旁边的绿色 ▶ 即可发送
它。它使用 JDK 内置的 HTTP 客户端，因此无需安装外部工具。
HTTP 客户端**默认开启**；它的开关位于**设置 → 网页**的“HTTP 客户端”
部分（或 `view.toggleHttpClient`）。

文件格式是 JetBrains 的 HTTP 请求格式，外加 VS
Code REST Client 扩展的部分语法（`$dotenv`、`$processEnv`、`$datetime`、`$shared`，以及
`{{name.response…}}` 引用）。

## 编写请求

用 `###` 行分隔各个请求。一个请求由方法和 URL 开头，后面是
标头和可选的正文，正文与标头之间用空行分隔：

```http
### Get a user
GET https://api.example.com/users/42
Accept: application/json

### Create one
POST https://api.example.com/users
Content-Type: application/json

{ "name": "Ada" }
```

- **请求行。** 方法可以是任意大小写（`get` 会作为 `GET` 发送），
  `PROPFIND` 或 `QUERY` 这样的自定义方法按原样发送。只有
  URL 的行是 `GET`。没有协议的 URL 会加上 `http://`，
  带有 `Host:` 标头的 `GET /path` 会从该标头取得主机。查询字符串可以
  在以 `?` 或 `&` 开头的缩进行上继续。行末的 `HTTP/1.1` 或 `HTTP/2`
  选择协议；没有时，`http://` 请求使用
  HTTP/1.1，`https://` 请求协商 HTTP/2。
- **标头。** 标头下方的缩进行会接续它的值。可以设置 `Host`
  标头，通过 IP 访问虚拟主机。
- **注释。** 以 `#` 或 `//` 开头的行是注释，在正文中也是：
  它们不会被发送。要发送这样的行，请把正文放到文件中并使用
  `< ./file`（见[链式请求、正文和认证](#chaining-bodies-and-auth)）。
- **字面的 `{{`。** 写成 `\{{` 即可把 `{{` 作为文本发送（例如模板正文）；
  “导入 cURL”会以这种方式写入所粘贴命令中的每个 `{{`，因此粘贴的文本
  绝不会读取你的变量。
- **不支持。** `GRAPHQL`、`WEBSOCKET` 和 `GRPC` 请求会报告为
  不支持且不会发送。JavaScript 请求前脚本（`< {% … %}`）和
  响应处理程序（`> {% … %}`）会运行：见
  [HTTP 测试与响应处理程序](/docs/http-client-scripts)。

### 指令

请求行上方的注释行为该请求设置选项：

| 指令 | 效果 |
| --- | --- |
| `# @name login` | 为请求命名，用于[链式请求](#naming-a-request) |
| `# @no-redirect` | 不跟随重定向 |
| `# @no-cookie-jar` | 不发送也不保留 Cookie |
| `# @no-auto-encoding` | 完全按原样发送 URL |
| `# @no-log` | 不把响应保存到[历史](/docs/http-client-responses#history)中 |
| `# @timeout 5 s` | 服务器沉默这么长时间后放弃 |
| `# @connection-timeout 2 s` | 连接超过这么长时间后放弃 |
| `# @assert status == 200` | 测试响应（见[无需 JavaScript 的检查](/docs/http-client-scripts#checks-without-javascript)） |
| `# @capture token = $.token` | 把响应中的一个值保留为 `{{token}}` |

超时可使用 `ms`、`s` 或 `m`；单独的数字表示秒。不设置时，
连接有 15 秒，响应标头有 60 秒，整个正文有 5 分钟。

## 变量与环境

`{{name}}` 会被替换为变量的值，可用在 URL、标头、正文和
`>>` 路径中。变量来自：

- 文件中的 **`@name = value` 行**。声明适用于它下方的
  请求；之后同名的声明从那里起取而代之。
- **环境**，定义在 `http-client.env.json` 中，机密放在
  `http-client.private.env.json` 中（不要把后者放进 Git）。Editora 从
  请求文件所在的文件夹，或其上方最近的文件夹读取它们，最远到打开的
  项目根目录，否则到文件所在的 Git（或 Mercurial、Subversion）仓库根目录；
  在仓库之外，只有文件自己的文件夹有效。按
  [选择环境](#choosing-an-environment)中的说明选择一个；列表中包括
  只在私有文件中定义的环境。`$shared` 部分适用于
  每个环境。私有文件优先于
  公共文件，具名环境优先于 `$shared`。嵌套
  对象可用点号（`{{client.host.url}}`）或索引
  （`{{users[0].name}}`）访问，一个值可以引用另一个环境值
  （但不能引用文件中的 `@var` 行）。这些文件可以包含 `//` 注释和末尾
  逗号；无法读取的文件会在环境菜单、
  响应的警告和编辑器标记中列出。
- **动态变量**：`{{$uuid}}`、`{{$timestamp}}`、`{{$isoTimestamp}}`、
  `{{$randomInt}}`（或 `{{$randomInt 1 10}}`）、`{{$random.integer(1, 100)}}`、
  `{{$random.float}}`、`{{$random.alphabetic(8)}}`、
  `{{$random.alphanumeric(8)}}`、`{{$random.hexadecimal(8)}}`、
  `{{$random.email}}`，以及带格式的 `{{$datetime iso8601}}` /
  `{{$localDatetime "DD-MM-YYYY" -1 d}}`（格式为 `iso8601`、`rfc1123`，或 Day.js 或 Java
  模式；在 Day.js 中，字面文本要放在 `[brackets]` 中，因为未知字母会
  被报告）和可选的偏移量（`y`、`M`、`w`、`d`、`h`、`m`、`s`、`ms`）。
  无论你身在何处，`{{$timestamp}}`、`{{$isoTimestamp}}` 和 `{{$datetime}}` 都使用 UTC；
  `{{$localDatetime}}` 使用你的时区。
- **你的系统**：`{{$env.NAME}}` 或 `{{$processEnv.NAME}}` 读取
  环境变量，`{{$dotenv.NAME}}` 读取请求文件旁边的 `.env` 文件
  （该文件夹中最大 1 MB 的常规文件；指向别处的链接不会被
  读取）。

无法解析的变量（拼写错误、未选择环境、文件中不存在的
请求）会在你输入时加上下划线；悬停在上面可查看原因。
当文件的某个环境定义了它时，**使用环境 dev** 快速
修复会选择该环境：它位于右键菜单和
“代码操作”弹出窗口（`lsp.codeActions`）中，后者在没有
语言服务器的情况下也为 `.http` 文件提供服务。选择了另一个环境时，原因会说明哪些
环境定义了该变量。如果你仍然发送，它会作为空
值发出，响应会在其警告中列出它，同样给出那些环境的名称。
输入 `{{` 会列出该位置可用的变量、动态
变量、`.env` 文件的键，以及文件中每个请求的 `name.response.`。

### 选择环境

环境按 `.http` 文件选择，从文件打开时就生效，因此
文件的第一次运行就已经在该环境中发出：

- **环境标签**（Env pill）位于每种视图模式中“编辑器 / 拆分 / 预览”开关的旁边：
  “● 环境：dev”，或灰色的“无环境”。点击它可打开菜单：
  文件的各个环境、**无环境**、读取环境文件时遇到的问题，
  以及**打开 http-client.env.json**（有私有文件时还有私有文件）。
  在没有环境文件的文件夹中，菜单会说明文件旁边没有
  找到 `http-client.env.json`。
- **状态栏**为当前 `.http` 文件显示同样的选择（“环境：dev”或“无环境”）；
  点击它可打开同一个菜单。
- **HTTP: 选择环境**（`http.selectEnvironment`）可用键盘打开该菜单，
  在任何运行之前也可以。用方向键和 Enter 选择；Escape 回到
  编辑器。

![打开的 environments.http，其环境标签下拉出环境菜单：dev、prod 和 local，“无环境”已勾选，以及“打开 http-client.env.json”和“打开 http-client.private.env.json”](/screenshots/docs/http-environments.png "环境标签的菜单：选择一个环境，或打开定义环境的文件。")

该选择与文件的历史一起保存，因此重新打开文件时会恢复。
每个响应都会记录它发送时所在的环境：
响应视图在时间和大小旁边显示它（“环境 dev”），历史中也会保留
它。

### 机密与受信任的文件夹

读取 `$processEnv`、`$env` 或 `$dotenv` 的请求（任何形式：直接读取、
通过 `@var` 行或环境值、在标头中、在 `<@` 正文文件中，或在
multipart 的 `<@` 部分中）只能从**受信任的**文件夹运行。在你
未信任的文件夹中，Editora 会先询问，列出按原样写出的变量（从不显示它们的
值）以及请求要发往的主机，或者说明主机由之前的
响应决定；重定向可能会通往另一台主机。**取消**是默认按钮。
如果你拒绝，任何读取机密的内容都不会发送；在“全部运行”中，不读取机密的
请求仍会发出。
这与允许运行项目构建脚本的信任是同一种，因此你
已信任的项目不会再被询问。不读取机密的请求从不会
被询问。

## 链式请求、正文和认证

- **链式请求**引用之前某个请求的响应，这样登录就可以
  把令牌传给下一个调用。见[为请求命名](#naming-a-request)。
- **正文**可以内联，也可以来自文件：`< ./body.json` 按原样发送文件，
  `<@ ./body.json`（或 `<@latin1 ./body.json`）会先填入其中的
  `{{variables}}`。路径也可以使用变量（`< ./fixtures/{{env}}.json`）。文本正文按
  `Content-Type` 标头指定的字符集编码（未指定时为 UTF-8）。
- **Multipart** 表单正文可以包含内联部分和 `< ./file` 部分，并会在
  部分标头和文件路径中填入变量。文件部分从磁盘流式读取，
  因此大文件上传不会被读入内存。URL 会自动进行百分号编码，包括 emoji 和
  非 ASCII 主机名。正文文件和 `>>` 目标都必须位于
  请求的文件夹内；指向文件夹之外的符号链接会被拒绝。
- **Basic / Digest 认证**简写：`Authorization: Basic user password` 会
  自动为你编码，`Authorization: Digest user password` 会应答
  服务器的质询（MD5、SHA-256 或 SHA-512-256）。密码可以包含
  空格。

### 为请求命名

之后的请求按名称引用之前的请求，写作
`{{name.response.body.$.path}}`、`{{name.response.headers.Header-Name}}` 或
`{{name.response.status}}`。请求通过以下两种方式之一获得名称：

- 请求所在部分中请求行之前任意位置的 `# @name login` 注释（或 `// @name login`），
  无论其上方的 `###` 分隔行
  是否带有标题。
- 当请求没有 `@name` 时，使用它的 `### Title`。`@name` 优先于
  标题。

```http
### Sign in
# @name login
POST https://api.example.com/login
Content-Type: application/json

{ "user": "ada", "password": "{{password}}" }

### Fetch the profile
GET https://api.example.com/me
Authorization: Bearer {{login.response.body.$.token}}
```

每个 `.http` 文件在打开期间都会保留其运行的响应，因此你可以
先运行一次 `Sign in`，然后单独运行 `Fetch the profile`。运行
整个文件（`http.runFile`）会按顺序发送请求，因此每个请求都可以引用
它之前的请求。当你选择另一个环境或关闭文件时，捕获的响应会被清除。
对尚未运行或运行失败的请求的引用，
会列在响应的警告中。

### 将响应保存到文件

请求之后的 `>>` 行会把响应正文写入请求所在
文件夹中的文件；路径可以使用 `{{variables}}`。两种形式的区别在于
文件已存在时的行为：

- `>> file.json` 从不改动已有的文件：它会写入 `file-1.json`，然后是
  `file-2.json`，依此类推。
- `>>! file` 会替换已有的文件，但只在响应完整且成功时才替换。
  错误状态或被截断的正文会让文件保持
  原样。替换之前，Editora 会把之前的内容记录到
  [本地历史](/docs/local-history)中（*HTTP 响应前*），并且当文件在编辑器中打开且有未保存的更改时，
  不会改动该文件。

响应的**笔记**标签页会报告每个目标的结果：哪些文件
被写入或替换，哪些没有以及原因。

## 从命令行运行

`editora http api.http` 不打开窗口就运行文件中的请求，与“全部运行”
一样，并打印每个响应和测试结果，适用于 CI 和脚本。它的
选项可以选择环境、设置变量并写出 JUnit XML 报告；
当某个请求或测试失败时，它以 1 退出。见
[运行 .http 文件](/docs/cli#running-http-files)。

## 更多 HTTP 客户端内容

- [HTTP 测试与响应处理程序](/docs/http-client-scripts)：无需 JavaScript 的检查、响应处理程序和请求前脚本、调试它们、会话变量，以及处理程序可以做什么。
- [运行请求与响应](/docs/http-client-responses)：运行单个请求或整个文件、请求行上的结果、响应视图、失败的请求、“全部运行”的结果以及请求历史。

---
title: HTTP 测试与响应处理程序
description: "无需 JavaScript 的检查、响应处理程序和请求前脚本、调试它们、会话变量，以及处理程序可以做什么。"
source: 8946404cd642
---

本页属于 [HTTP 客户端](/docs/http-client)。

请求可以测试它的响应，并保留其中的值供之后的请求使用，
方法是使用 `# @assert` 和 `# @capture` 行，或使用 JavaScript 响应处理程序。
每个测试都显示在响应视图的**测试**标签页中，带有 ✓ 或 ✗ 以及
失败原因。该标签页的数量显示为通过数/总数（`2/3`），有测试失败时为红色，
有测试失败的运行会在该标签页上打开。编辑器中请求所在的行
也会显示结果（见[请求行上的结果](/docs/http-client-responses#results-on-the-request-lines)）。

## 无需 JavaScript 的检查

`# @assert` 和 `# @capture` 行写在请求行上方，与其他
[指令](/docs/http-client#directives)放在一起。它们既不需要 Node.js，也不需要受信任的文件夹：

```http
### Sign in
# @assert status == 200
# @assert header Content-Type contains json
# @assert $.user.id == 7
# @assert $.token exists
# @capture token = $.token
POST https://api.example.com/login
Content-Type: application/json

{ "user": "ada", "password": "{{password}}" }

### Fetch the profile
GET https://api.example.com/me
Authorization: Bearer {{token}}
```

`@assert` 从响应中读取以下内容之一：

- `status`，或 `time`（毫秒）；
- `header Name`（第一个值；名称不区分大小写）；
- `body`（文本）；
- 指向 JSON 正文的 JSONPath：`$.user.id`、`$.items[0].name`、`$["a b"]`。

它用 `==`、`!=`、`<`、`<=`、`>` 或 `>=` 进行比较（两边都是数字时
按数字比较，否则按文本比较），或用 `contains`（文本，或数组的
某个元素）、`matches`（在任意位置找到的正则表达式；用 `^…$` 锚定），
或者检查 `exists` / `!exists`。值按原样书写：`200`、`true`、
`null`、`"quoted text"` 或不带引号的文本，绝不能是 `{{variable}}`。

`# @capture name = subject` 把 `status`、`header Name`、`body` 或 JSONPath
的值保留为 `{{name}}`。什么也没找到的捕获会清除该名称，并在
警告中说明。

## 响应处理程序

JavaScript 响应处理程序在响应到达后运行，使用你自己的
[Node.js](https://nodejs.org)。把它写在请求之后，可以内联，也可以写在
`.http` 文件旁边的文件中：

```http
### Sign in
POST https://api.example.com/login
Content-Type: application/json

{ "user": "ada", "password": "{{password}}" }

> {%
  client.test("signed in", () => {
    client.assert(response.status === 200, "status " + response.status);
    client.assert(response.body.token, "no token");
  });
  client.global.set("token", response.body.token);
  client.log("token for", response.body.user.name);
%}

> ./checks/login.js
```

处理程序使用 JetBrains 的 API：

| 对象 | 包含的内容 |
| --- | --- |
| `client` | `test(name, fn)`、`assert(condition, message)`、`log(…)`（也可用 `console.log`）、`exit()`、`global.get/set/clear/clearAll/isEmpty` |
| `response` | `body`（响应为 JSON 时已解析，否则为文本）、`status`、`headers.valueOf(name)` / `valuesOf(name)`、`contentType.mimeType` / `.charset`、`cookies()`、`cookiesByName(name)` |
| `request` | 实际发送的 `method`、`url`、`body` 和 `headers`（`tryGetSubstituted()`，以及按原样书写的 `getRaw()`）、`environment.get(name)`、`variables.get(name)` |
| `jsonPath(value, path)` | 从对象或 JSON 文本中取一个值：`jsonPath(response.body, "$.items[0].id")` |

函数返回 promise 的测试会被等待，因此可以把 `fetch` 与
`await` 一起使用。错误会停止处理程序，并显示在“测试”标签页中，附带它在
`.http` 文件（或处理程序文件）中的行；没有可计数的测试时，
该标签页的标题显示为**响应处理程序错误**，数量为红色的 ✗。
`client.log` 的行也显示在那里，当只有这些内容时，显示在**脚本输出**下。`xpath`、流式响应和
`crypto.subtle` 暂不支持。

## 请求前脚本

请求前脚本在其请求被解析和发送之前运行。把它写在
请求行上方，可以内联，也可以写在文件中：

```http
### Signed upload
< {%
  const body = request.body.tryGetSubstituted();
  const signature = crypto.hmac.sha256()
    .withTextSecret(request.environment.get("signingKey"))
    .updateWithText(body)
    .digest().toHex();
  request.variables.set("signature", signature);
  request.variables.set("token", jwt.sign({ sub: "ada" }, request.environment.get("signingKey"), { expiresIn: 300 }));
%}
POST https://api.example.com/upload
X-Signature: {{signature}}
Authorization: Bearer {{token}}
Content-Type: application/json

{ "name": "report", "size": {{size}} }
```

请求前脚本可以使用 `client`（与处理程序中相同）、`request`（`url`、`headers`
和 `body`，其中 `tryGetSubstituted()` 给出脚本运行前能解析到的请求，
`getRaw()` 给出按原样书写的内容，以及 `method`、`environment.get`、
`variables.get`），还有：

| 辅助函数 | 作用 |
| --- | --- |
| `request.variables.set(name, value)` | 只用于此请求的变量，以 `{{name}}` 使用。它优先于其他所有变量，包括文件中的 `@name = value` 行 |
| `crypto.sha256()`、`crypto.md5()`、`crypto.sha1()`、`crypto.sha384()`、`crypto.sha512()`、`crypto.sha3("256")` | 哈希：`.updateWithText(text)`、`.updateWithHex(hex)` 或 `.updateWithBase64(text)`，然后 `.digest().toHex()` 或 `.digest().toBase64(urlSafe)` |
| `crypto.hmac.sha256()`（以及其他算法） | HMAC：先 `.withTextSecret(secret)`、`.withHexSecret(hex)` 或 `.withBase64Secret(text)`，然后与哈希用法相同 |
| `jwt.sign(payload, key, options)` / `jwt.verify(token, key, options)` / `jwt.decode(token)` | 使用密钥（HS256/384/512）或 PEM 密钥（RS、PS 和 ES 算法）的 JSON Web Token；选项包括 `algorithm`、`expiresIn`、`audience`、`issuer`、`subject` |

`crypto` 和 `jwt` 在响应处理程序中也可用。如果请求前脚本无法
运行（文件夹不受信任、没有 Node.js、出错、超时），它的请求
**不会发送**，响应视图会打开一张**请求前脚本未运行**
卡片，说明原因（见[请求失败时](/docs/http-client-responses#when-a-request-fails)）；
“全部运行”中的其他请求仍会运行。因错误而停止的脚本
会在“测试”标签页的**请求前脚本错误**下显示错误；卡片上的
**显示脚本输出**按钮会打开它。`client.exit()` 结束脚本并
发送请求。

## 调试脚本

**HTTP: 调试光标处的请求**（`http.debugRequest`）会发送光标处的
请求，并在 [JavaScript 调试器](/docs/javascript-typescript#debugging)下运行它的请求前脚本和响应处理程序。它也是
`.http` 文件右键菜单中的**调试请求**，也是在 `.http` 文件中“调试”所做的事。
脚本会在它的断点处停下，并提供与任何 JavaScript 会话相同的调用栈、变量、监视和
单步执行。当你继续时，请求会继续进行。

- 在 `.http` 文件本身中 `{% %}` 块的行上设置断点，
  或在 `./check.js` 脚本文件中设置。`.http` 文件中的其他地方
  没有可以停下的内容，因此不会在那里设置断点。
- 它需要 JavaScript 调试，与 `.js` 文件相同：
  [安装 vscode-js-debug](/docs/debugging-adapters#installing-adapters)，并保持
  **设置 → 调试**中的**启用调试 (DAP)** 开启（默认开启）。
- 暂停的脚本不会被脚本超时停止。如果调试器在
  30 秒后仍未附加，脚本会被停止。
- **重启**不会再次发送请求；请再次运行“调试请求”。
- 脚本照常运行：只从受信任的文件夹运行，不带你的
  环境变量，在 Node 的权限模型下运行。Node 的检查器只允许
  用于“调试请求”，使用本机上的随机端口。从 Node.js 24.12 起，Node 可以
  在其权限模型下允许调试器接入；在更旧的 Node 上，被调试的脚本在没有权限模型的情况下运行，
  调试控制台、状态栏和响应的警告会说明这一点。

## 会话变量

`client.global.set` 或 `@capture` 保留的内容，之后的请求可以以
`{{name}}` 使用：在**全部运行**中供后续请求使用，或者在你逐个运行它们时，
只要文件处于打开状态就可以使用。它优先于同名的环境
变量，而文件中的 `@name = value` 行又优先于
它。它的值按原样发送：其中的 `{{…}}` 不会被
填入。当你选择另一个环境或关闭文件时，会话变量会被清除。文件以这种方式设置的
`{{name}}`（使用 `@capture`，或在内联脚本或
文件运行的脚本文件中使用 `client.global.set` 或 `request.variables.set`）
不会作为未解析变量加上下划线。编辑脚本
文件之后，下划线会在下一次检查 `.http` 文件时更新：即在你
编辑它或选择另一个环境时。

`client.global.headers.set(name, value)` 会为之后的请求添加一个标头，
当请求前脚本设置它时，也会添加到它自己的请求中。请求自己的
同名标头优先，`Host` 标头从不会被设置，
`client.global.headers.clear(name)` 会移除一个标头。全局标头会与
会话变量一起被清除。

## 处理程序可以做什么

处理程序和请求前脚本是随文件夹而来的代码，因此它们
只能从**受信任的**文件夹运行：Editora 每次运行时询问一次，**取消**为
默认按钮，这个回答与
[机密](/docs/http-client#secrets-and-trusted-folders)和构建脚本使用的是同一种信任。在你
不信任的文件夹中，处理程序会被跳过并给出警告，而 `@assert` 和 `@capture`
仍会运行，带有请求前脚本的请求则不会发送。脚本文件
也必须位于受信任的文件夹中，且最大 1 MB。

Node.js 启动时不带你的环境变量，因此处理程序无法从
`process.env` 读取令牌。在 Node.js 20 或更高版本上，它在 Node 的权限
模型下运行：不能写文件、启动进程或使用 worker 线程。请求从
`$processEnv`、`$env` 或 `$dotenv` 读取的值传到处理程序时会被遮蔽。
脚本**可以**发起网络请求。它会在 10 秒后被停止。远程（SFTP）文件中的
脚本不会运行。

脚本从不会看到机密：`request.environment.get` 返回按原样书写的环境值，
因此 `{{$dotenv KEY}}` 仍然是那段文本。请把签名密钥作为普通值放在
`http-client.private.env.json` 中。脚本设置的值按原样发送，
从不填入，因此脚本无法让请求读取 `$env` 或
`$dotenv`。当读取机密的请求发往由
脚本的值（或之前某个响应的值）构造出的主机时，机密提示会说明该主机
由之前的响应或脚本决定。

**设置 → 网页**可以关闭脚本、选择要使用的 Node.js 并设置
超时。留空时，脚本使用与“运行”相同的 Node.js：项目的
`.nvmrc` 或 `.node-version`，然后是 **Node.js** 设置，然后是
`PATH` 上的 `node`（见[运行哪个 Node.js](/docs/javascript-typescript#running)）。
**用于 HTTP 脚本的 Node.js** 下方的一行“已检测到”信息会说明那个 node 是否存在
（*node：已找到（/usr/bin/node）* 或 *node：未找到*），当 HTTP 客户端或其脚本关闭时，
脚本相关的各行显示为灰色。
[诊断](/docs/doctor)会显示运行它们的是哪个 Node.js，以及权限
模型是否开启。

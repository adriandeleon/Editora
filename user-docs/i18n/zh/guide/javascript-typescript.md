---
title: JavaScript & TypeScript
description: "TypeScript 服务器、ESLint 与格式化，运行 Node.js 和 Deno 脚本，Jest、Vitest、Deno 和 node:test 测试，以及调试 Node.js、Deno 和浏览器代码。"
source: 4a2036cf0015
---

JavaScript 和 TypeScript 的代码智能来自 `typescript-language-server`，可以从边栏在 Node.js（或 Deno）下运行，用 Jest、Vitest、Deno 或 `node --test` 运行测试，并用 VS Code 的 js-debug 在 Node.js 或浏览器中调试。所有语言共有的内容见[语言服务器](/docs/lsp)、[运行](/docs/run-debug)和[调试](/docs/debugging)页面；本页介绍 JavaScript 和 TypeScript 特有的内容。

## 语言服务器

JavaScript 和 TypeScript 文件使用 **typescript-language-server**，它运行
TypeScript 自己的 `tsserver`。其卡片上的**安装…**（或 *安装: TypeScript
/ JavaScript（Node.js）语言支持*，`install.jsSupport`）会用 npm 把
typescript-language-server **5.3.0** 和 TypeScript **5.9.3** 安装到 Editora 配置文件夹下的
`plugins/lsp/typescript` 中。不会全局安装任何东西，因此你自己的 `tsc` 保持不变。服务器命令留空时，
Editora 运行这份副本。服务器与[运行](#running)使用同一个 Node.js。

**为什么是 TypeScript 5.9。** TypeScript 6 会忽略已安装的 `@types`
包（例如 `@types/node`），除非 tsconfig 列出了它们。这时 Node.js 代码会显示 *Cannot find name 'process'* 这样的误报错误，普通 JavaScript 也得不到 Node 的 API 类型。TypeScript 7 是用 Go 编写的新编译器，没有 `tsserver`，因此
typescript-language-server 无法在它上面运行。TypeScript 5.9 没有这两个问题。

**运行哪个 TypeScript**，按以下顺序：

1. 文件夹自己的 `node_modules/typescript`，在
   [受信任的文件夹](/docs/trusted-folders)中。
2. Editora 自带的 TypeScript 5.9.3（如果已安装），即使对于你自己安装的服务器或你设置的命令也是如此。
3. 服务器旁边安装的 TypeScript。

卡片上的 **TypeScript** 行会显示正在使用的那个，例如 *Editora 自带，…*。当 JavaScript 或 TypeScript 文件处于活动状态时，状态栏的 LSP
部分也会显示它，例如 **LSP: TypeScript 5.9.3**。

当找到的唯一 TypeScript 是 6 或更新版本时，卡片的 TypeScript 行和
[诊断](/docs/troubleshooting#typescript-features-are-off-or-show-false-errors)
会对此发出警告：*TypeScript 6.0.3：忽略 @types 包*，或 *TypeScript
7.0.2 没有 tsserver*。当没有带 `tsserver` 的 TypeScript 时（只有 TypeScript 7，或者根本没有），Editora 不会启动服务器。状态栏会说明这一点，修复方法放在前面：*请安装 TypeScript 5.9（设置 → LSP）：TypeScript
7.0.2 没有 tsserver*。文件的安装横幅会提供**安装**，它会用 npm 把
Editora 自带的 TypeScript 5.9.3 和 typescript-language-server 5.3.0 添加到 Editora 自己的文件夹；你自己的 TypeScript 不会被更改。横幅上的**暂不**和安装提示开关的作用与缺少服务器时相同。Editora
不会在你每次打开另一个标签页时都重试。

**文件夹自己的 TypeScript 只有在你信任该文件夹后才会运行。** 许多项目都有自己的
`node_modules/typescript`。那是来自文件夹的代码，因此
Editora 只在受信任的文件夹中使用它，信任提示也会询问这一点（见[该提示](#a-folders-own-typescript-and-the-trust-prompt)）。在此之前，使用 Editora 自带的 TypeScript，否则使用服务器旁边的那个。当文件夹自己的 TypeScript 与正在运行的那个主版本不同时，状态栏会在服务器就绪时提示一次：*此文件夹使用 TypeScript
5.4.5，但在该文件夹被信任之前，Editora 在这里运行的是 5.9.3*，因为结果可能与文件夹自己的 `tsc` 不同。当文件夹自己的副本是唯一的一份时，服务器会一直等到你运行*项目: 信任此项目的设置*
（`lsp.trustProjectSettings`）。没有项目时，状态栏会说明只有项目才能被信任，并指向**安装…**。在远程主机上，服务器仍然自己选择它的 TypeScript。

**不会下载类型定义。** 如果任由服务器自行处理，它会从 npm 注册表下载你的 JavaScript 所用库的
`@types` 包。Editora 关闭了这一行为。要开启它，请使用 **设置 → LSP** 中 TypeScript / JavaScript 卡片上的**自动下载类型定义**。当文件夹没有 Node.js 类型时，状态栏会建议运行
`npm install --save-dev @types/node`，这样悬停提示和补全就能了解 Node 的 API。这条提示会取代服务器的就绪信息，并一直留在状态栏中。

**它带来的功能：**

- **整理导入**（`lsp.organizeImports`）会对导入排序并移除未使用的导入。在有问题的行上，代码操作菜单还会提供
  **Fix all**、**Add all missing imports** 和 **Remove unused**，快速修复会遵循文件自己的缩进。
- **导入跟随移动的文件。** 在项目树中移动或重命名 `.ts` 或 `.js` 文件，会更新引用它的导入（无论在已打开还是未打开的文件中），并保存这些文件。重命名文件夹也是如此，除非它由 Java 服务器负责。
- **补全详情**：补全旁边的文档窗格会显示签名，例如方法的参数，或自动导入的来源。
- 参数名、返回类型和枚举值的**内嵌提示**，在
  [内嵌提示](/docs/lsp-navigation#reading-the-code)开启时显示。
- **代码透镜**：代码透镜开启时，每个函数上显示引用计数。
- **成对的 JSX 标签**：在 JSX 和 TSX 文件中，重命名 `<div>` 会在你输入时重命名它的
  `</div>`，反之亦然；在 `<>` 中输入也会为片段的 `</>` 命名。服务器会说明哪些标签成对，时机是在光标停在标签名中片刻之后。
  **自动重命名成对的 HTML/XML 标签**
  （设置 → 编辑器 → 编辑）会关闭它，与
  [HTML](/docs/html) 中一样。

`tsserver` 崩溃会重启服务器（在
[崩溃次数上限](/docs/lsp#while-the-server-works)之内），状态栏会说明它意外停止。
JavaScript 和 TypeScript 文件在 **50,000 行**以内都保留其服务器，即使**超过以下行数时关闭语言服务器**的限制设得更低也是如此。

**项目大到超出服务器的内存。** `tsserver` 运行在 Node.js 中，Node.js 默认给它 4 GB 的堆；非常大的程序（VS Code 自己的仓库，一个 `tsconfig.json` 中有 12,000 个文件）需要更多。内存耗尽时，服务器不会被重启后再次撞上同一堵墙：状态栏会显示“TypeScript 在*项目*上内存不足（4 GB 堆）”，该项目的标签页会失去诊断，Editora 会提议把内存加倍并重启服务器，最多到你计算机内存的一半。**设置 → LSP → TypeScript → TypeScript 服务器内存（MB）** 让你自己设置它，适用于所有项目（0 保持 Node 的默认值）。在大型项目（2,000 个或更多 TypeScript 和 JavaScript 文件，不计 `node_modules`、`dist` 和 `out`）中，内存超过默认值的服务器会按其大小计为[轮流运行的大型服务器](/docs/lsp#workspace-roots-and-lifetime)之一：在 8 GB 时，它可能要先等一个 Java 服务器停止。较小的项目永远用不满那么多内存，因此它的服务器会立即启动。

**工作区根目录。** 没有打开项目时，文件的服务器根目录是最近的一个包含 `tsconfig.json` 或 `jsconfig.json` 的文件夹，然后是包含 `package.json` 的文件夹，然后是 Git 仓库。monorepo 仍然只有**一个服务器**：根目录会扩展到上方最外层的工作区根文件夹，即 `package.json` 列出了 `"workspaces"` 的文件夹、含有 `pnpm-workspace.yaml` 的文件夹，或含有带 `"references"` 的 `tsconfig.json` 的文件夹。它永远不会扩展到你的主文件夹或更上层，也永远不会超出已打开的项目。上方没有这些文件的脚本，无论位于何处，都共用一个服务器，而不是各自启动一个。

![光标位于 checkout 上的 main.ts 以及 TypeScript 服务器的悬停卡片：(alias) checkout(shelf: readonly Item[], limit: number): Receipt，从 ./shelf.ts 导入；状态栏显示 LSP: TypeScript 6.0.3](/screenshots/docs/ts-hover.png "TypeScript 服务器在导入函数上的悬停提示。")

### 文件夹自己的 TypeScript 与信任提示

当文件夹除了自己的 TypeScript 之外没有其他需要信任的内容时，信任提示只询问这一点：
**要运行文件夹 *name* 自带的 TypeScript 吗？** 它会说明，一旦信任，JavaScript 和 TypeScript 功能就会运行那份副本而不是
Editora 的副本，并且其代码会以你的权限运行。每份副本列为一行，例如 *node_modules/typescript 中的 TypeScript 5.9.3，由
TypeScript / JavaScript 服务器运行*。当文件夹还有一个包含需要信任的设置的
`.editora/settings.json` 时，提示就是常见的
**要使用文件夹 *name* 的设置吗？**，其列表中包含 TypeScript 各行。

Astro 服务器也会加载 TypeScript。它的那一行（*… 由 Astro
服务器加载*）只在文件夹中有 `astro.config.*` 或打开了 `.astro` 文件时才出现。信任会针对该文件夹及其内部的文件夹记住；可以在设置 → 高级中的“受信任的文件夹”下撤销。

### ESLint

当项目有 ESLint 配置（`eslint.config.*`、`.eslintrc*` 文件，或 `package.json` 中的 `eslintConfig`
键）并且在 `node_modules` 中安装了 ESLint 时，项目自己的 **ESLint** 会检查 JavaScript 和 TypeScript 文件（`.js`、
`.jsx`、`.mjs`、`.cjs`、`.ts`、`.tsx`、`.mts` 和 `.cts`）。它会在文件的标签页显示时、你停止输入 2 秒后以及保存时检查文件。它的问题会与 TypeScript 服务器的问题一起出现在波浪线、问题计数器和问题窗口中，来源为 **eslint**。ESLint 从其配置所在的文件夹、在项目的 Node.js 上运行，并且只使用项目
`node_modules` 中的副本：永远不会使用全局或 `PATH` 中的副本。

- **代码操作**会列出每个问题的修复和建议，例如*修复此 no-var 问题*，以及*修复所有可自动修复的 ESLint 问题*。它们在 TypeScript 服务器运行时显示；只有 ESLint 问题的行不会亮起灯泡。
- **ESLint: 修复所有问题**（`eslint.fixAll`）会对活动文件应用所有自动修复。状态栏会说明还剩多少问题。来自比你最近一次编辑更早的检查的修复会被拒绝，并显示*该文件在 ESLint 检查后已更改*；请稍后再试。

ESLint 会加载项目的配置和插件，它们都是代码，因此
ESLint 只在[受信任的文件夹](/docs/trusted-folders)中运行。在不受信任的文件夹中，项目的第一个 JavaScript 或 TypeScript 文件会在每个窗口中提示一次，并提供**信任文件夹**和**暂不**。有配置但没有安装 ESLint 的项目保持静默；诊断中的 **ESLint** 行会显示*找到了 ESLint 配置，但未安装 ESLint*。

ESLint 的问题只在**启用 LSP（语言服务器）** 开启时显示。
**ESLint: 修复所有问题**、保存时修复以及 Prettier 或 Biome 在它关闭时也能工作。要停止 ESLint，请关闭**使用 ESLint 检查**（见
[设置](#eslint-and-formatting-settings)）。

### 格式化 JavaScript 和 TypeScript

在 JavaScript 或 TypeScript 文件上，**格式化文档**（`lsp.formatDocument`）使用**格式化程序**设置：

- **自动**（默认）：如果项目使用 **Prettier**（有 Prettier 配置文件、`package.json` 中有 `prettier` 键，或依赖项中有 Prettier）并已安装它，就使用项目的 Prettier；否则，如果有 `biome.json` 或 `biome.jsonc` 并已安装 Biome，就使用项目的 **Biome**；否则使用 TypeScript 服务器。
- **Prettier** 或 **Biome**：只要该工具安装在项目中就使用它，无论配置如何。
- **TypeScript 服务器**：总是使用服务器。

Prettier 和 Biome 从项目的 `node_modules`、在项目的
Node.js 上运行，并且只在受信任的文件夹中运行。选择**自动**时，不受信任的文件夹或缺少工具会把文件交给服务器处理。选择 **Prettier** 或 **Biome** 时，无法运行的工具会在状态栏中说明原因，并让文本保持原样。结果是一次可撤销的编辑，状态栏会说出所用的工具，例如*已用 Prettier 格式化*。工具失败时，状态栏会显示它的第一行错误，文本保持原样。

有选区时，“格式化文档”会把选区的范围交给 Prettier。使用 Biome 或没有工具时，范围交给服务器处理。

### 保存时的操作

三个开关会在你保存 JavaScript 或 TypeScript 文件后整理它，按以下顺序：**保存时整理导入**、**保存时应用 ESLint 修复**和
**保存时格式化**。它们在显式保存后运行，从不在自动保存后运行。当它们更改了文件时，Editora 会再次保存，一次撤销即可撤回它们所有的更改。如果某个步骤运行时你在文件中输入，该步骤会被跳过。整理导入需要 TypeScript 服务器。三者默认都关闭。

### ESLint 与格式化设置

**设置 → LSP** 中 TypeScript / JavaScript 卡片上的 **ESLint 与格式化** 组包含：

| 设置 | 值 | 默认值 |
|---|---|---|
| **使用 ESLint 检查** | 开启 · 关闭 | 开启 |
| **格式化程序** | 自动 · Prettier · Biome · TypeScript 服务器 | 自动 |
| **保存时整理导入** | 开启 · 关闭 | 关闭 |
| **保存时应用 ESLint 修复** | 开启 · 关闭 | 关闭 |
| **保存时格式化** | 开启 · 关闭 | 关闭 |

它们会立即应用到每个窗口。

## 运行

<a id="running-nodejs-scripts"></a>`.js`、`.mjs`、`.cjs`、`.ts`、`.mts` 或 `.cts` 文件在 Node.js 下运行，
shebang 指定 `node` 的脚本也是如此。类型声明文件（`.d.ts`）没有代码，因此没有 ▶。JSX 和 TSX 文件需要打包工具，因此“运行”不会启动它们。

**运行哪个 Node.js。** 运行、运行配置、调试、npm 脚本和
TypeScript 语言服务器都使用同一个 Node.js。以下各项中第一个满足的生效：

1. 运行配置的 **Node.js** 字段；
2. `.nvmrc` 或 `.node-version` 文件指定的版本（当 nvm 已安装该版本时）。会从脚本所在文件夹向上直到项目根目录查找该文件，因此 monorepo 根目录的 `.nvmrc` 对其每个包都有效（没有打开项目时，查找在包文件夹处停止）。nvm 的版本会在 `$NVM_DIR`（或 `$XDG_CONFIG_HOME/nvm`）中查找，然后在
   `~/.nvm` 中查找。像
   `20` 或 `20.11` 这样的版本会选择最新的匹配安装；像 `lts/*` 这样的别名不会被解析；
3. **设置 → 构建工具** 下 **Node.js** 卡片中的 **Node.js** 字段；
4. 你 `PATH` 中的 `node`（登录 shell 的 `PATH`，因此 nvm、fnm
   或 Volta 的默认版本也算）。

当 `.nvmrc` 要求的版本 nvm 中没有时，运行会继续使用列表中的下一个 Node.js，“运行”控制台会首先说明这一点，例如
*.nvmrc 要求 Node.js 18，但 nvm 中没有：改用 Node.js 设置*。

在远程主机上、在 WSL 中或在容器中，运行、测试文件的 ▶ 和调试按相同的顺序选择，使用那个主机上的结果。
`.nvmrc` 或
`.node-version` 在主机上读取，从脚本所在文件夹向上直到项目（没有项目时为包文件夹）。版本来自主机上的
nvm（`$NVM_DIR`，否则是 `$XDG_CONFIG_HOME/nvm`，然后是那里的 `~/.nvm`）。第 3 步是在设置 → 远程 → 此主机中为该主机设置的 **Node.js**，第 4 步是主机的 `node`。主机的 nvm 中没有的版本，或者像
`lts/*` 这样的别名，会回退到这两项，“运行”控制台也会说明。

Editora 的其他 npm 语言服务器（HTML、CSS、JSON、YAML、Bash、Pyright…）会跳过第 2 步：它们运行在 **Node.js** 设置上，否则是你 `PATH` 中的 `node`，因此项目固定的旧 Node.js 不会让它们无法工作。

“运行”窗口中运行时标签的工具提示末尾会说明该 Node.js 是从哪里选出的，例如 *来源：.nvmrc，通过 nvm*，在主机上也是如此。
[诊断](/docs/doctor)有一个 **Node.js** 行，会说出正在使用的
Node.js 以及选择它的原因，例如 *Node.js 设置*或
*.nvmrc，通过 nvm*。

**在哪里运行。** 脚本在其包文件夹中运行：上方最近的一个包含 `package.json` 的文件夹，永远不会是 `node_modules` 中的文件夹，也永远不会是你的主文件夹。没有 `package.json` 时，它在脚本自己所在的文件夹中运行。

**如何运行。** Editora 会添加 `--enable-source-maps`，使编译后代码的堆栈跟踪指向原始源码，并设置 `FORCE_COLOR=1`，使“运行”控制台显示程序的颜色（除非你设置了 `NO_COLOR`）。`node`
shebang 会保留其标志，例如 `#!/usr/bin/env -S node --no-warnings`，但在上面选定的 Node.js 下运行。指定 `deno`、`bun`、`tsx`
或 `ts-node` 的 shebang 会按所写的那样用该程序运行。

**TypeScript** 会以第一种对该文件可行的方式运行：

1. **项目的 tsx。** 当文件所在文件夹或其上方某个文件夹（直到项目根目录）中有 `node_modules/tsx` 时，Node.js 会用
   `--import tsx` 运行该文件。它仍然是上面选定的 Node.js，并带有其标志。
2. **编译后的文件。** 当最近的 `tsconfig.json` 有 `outDir`，并且该文件编译生成的文件存在时（`src/index.ts` → `dist/index.js`），就运行那个文件，并使用源映射。控制台的第一行会说明：
   *正在运行编译后的 dist/index.js（由 src/index.ts 构建）*。当编译后的文件比其源文件旧时，这一行会提示你再次构建，以运行你的最新更改。
3. **普通 Node.js** 22.18 或更新版本，它会自己去除类型。在更旧的 Node.js 上，“运行”会说明该文件需要 22.18 或更新版本（或 tsx），而不是显示语法错误。普通 Node.js 无法把对 `./greet.js` 的导入映射到
   `greet.ts`，而 `"module": "NodeNext"` 项目正是这样写导入的；当这种导入失败时，错误之后会有一条提示：为项目添加 tsx
   （`npm install -D tsx`），或者构建项目，让“运行”使用编译后的文件。

TypeScript 测试文件的 ▶ 也走同样的路径。

**测试文件。** 测试文件的 ▶ 会在 Jest、Vitest、Deno
或 `node --test` 下运行其测试；见[测试](#tests)。

**Deno 项目。** 如果文件上方最近的项目文件是 `deno.json`
或 `deno.jsonc`（在任何 `package.json` 之前），该文件会在 Deno 下以
`deno run --allow-all` 运行，运行位置是该 `deno.json` 所在的文件夹。之所以允许所有权限，是因为“运行”控制台无法回答 Deno 的权限提示。指定了程序的
shebang，或在运行配置中设置的 Node.js，仍然优先。Editora 会在你的 `PATH` 中查找 `deno`，否则在 `$DENO_INSTALL/bin` 中，否则在
`~/.deno/bin` 中；找不到时，“运行”会说明该文件位于 Deno 项目中，并提示从 deno.com 安装 Deno。

程序运行期间，“运行”窗口会显示其运行时，例如
**Node.js 24.18.1**（见
[程序在哪个运行时下运行](/docs/run-debug#which-runtime-a-program-runs-under)）。

## 测试

测试文件是 `*.test.*` 或 `*.spec.*` 文件，或者位于 `test/`、
`tests/` 或 `__tests__/` 文件夹下的任何脚本。它的 ▶ 和“运行文件”会用包自己的运行器运行其测试，
**运行光标处的测试**（`test.runAtCaret`）只运行光标所在的测试或 `describe` 块。光标处的测试根据其周围的 `describe`、`context`、`suite`、`it` 和 `test` 调用来查找（包括 `.only`、`.skip`、`.each` 等）；当路径上某个名称不是普通字符串时（例如带有 `${…}` 的模板），会运行整个文件。结果会填入[测试结果](/docs/test-runner)，**重新运行失败的测试**和
**重新运行此测试**会用运行器自己的筛选器再次运行它们。

**Jest 和 Vitest。** 当包有 `vitest.config.*`
文件或在依赖项中列出了 `vitest` 时，使用 Vitest；否则，当它有
`jest.config.*` 文件、`jest` 或 `jest-cli` 依赖项，或其 `package.json` 中有 `"jest"` 键时，使用 Jest。运行器必须安装在 `node_modules` 中（在包中或其上方的某个文件夹中，例如在工作区中）；在 `npm install` 之前，文件会在 `node --test` 下运行。Editora 会在[与“运行”相同方式](#running)选定的
Node.js 下、从包文件夹运行运行器自己的脚本：
Jest 使用 `--runInBand`，Vitest 使用 `vitest run`，它只运行一次而不是持续监视。光标处的测试按名称传递（`-t`）。

**Deno。** [Deno 项目](#running)中的测试文件（`test.ts`、
`*_test.ts`、`*.test.ts` 等）在 `deno test --allow-all` 下运行；光标处的测试用 `--filter` 单独运行。顶层的 `Deno.test(…)` 或
`describe`、`it` 或 `test` 调用就是光标处的测试，因为 Deno 的筛选器只匹配顶层测试。

**node:test。** 两种运行器都没有时，测试文件在 `node --test` 下运行。“运行”控制台显示 node 自己的可读报告，而测试结果读取同一次运行的
TAP 报告。加载失败的测试文件（例如缺少模块）会显示为一个以文件命名的失败行，带有错误及其堆栈。跳过的或 todo 测试会以其自身的名称显示为已跳过，无论是否带有原因。对加载失败的文件使用“重新运行失败的测试”会再次运行整个文件。

## 调试

在 JavaScript 或 TypeScript 文件（`.js`、`.mjs`、`.cjs`、`.ts`、
`.mts`、`.cts`，或 `node` shebang 脚本）上**调试**，会在 vscode-js-debug 下运行它，启动方式与“运行”完全相同：相同的 Node.js、标志、环境和文件夹，对于 TypeScript 则是项目的 tsx 或编译后的文件（见
[Node.js 脚本](#running)）。该 Node.js 按
[运行哪个 Node.js](#running) 中所述的方式选择：先是配置自己的，然后是项目的
`.nvmrc` 或 `.node-version`，然后是 **设置 → 构建工具** 下的 **Node.js** 卡片，然后是你 `PATH` 中的 `node`。调试控制台的第一行是所运行的命令。当那是一个比其源文件旧的编译后文件时，会有一行红字说明：请先构建项目，以调试你的最新更改。**设置 → 调试**
下的 **JavaScript** 卡片有一个指向 Node.js 卡片的链接，它的**已检测到**行会显示
vscode-js-debug 的版本及其运行所用的 Node.js，例如 *已找到（1.117.0 ·
Node.js v24.18.1）*。

- 没有 tsx 或编译后文件的 **TypeScript** 文件会在普通的
  Node.js 22.18 或更新版本上调试。Node.js 版本较旧时，“调试”会说明。在编译其 TypeScript 的项目中，当编译后的 JavaScript 运行时，`.ts` 源文件中的断点会通过源映射在那里停下。
- **JSX 和 TSX** 文件无法由 Node.js 运行。请改为调试编译后的 JavaScript；`.jsx` 或 `.tsx` 文件中的断点仍会通过其源映射在那里停下。
- **输出与输入。** 所有输出都按程序写出的顺序进入调试控制台，并保留颜色，包括 `process.stdout.write` 和
  `readline` 提示。输出到 stderr 的内容不会以红色显示，因为它与
  stdout 共用同一个流以保持顺序。程序可以读取你在那里输入的行（见
  [调试控制台中的程序输入](/docs/debugging#program-input-in-the-debug-console)）。
- Node.js 自己的模块会被跳过，因此“单步进入”不会进入它们。在调用栈中，Node.js 自己的栈帧会折叠成一行，例如 *… 7 个运行时或库代码栈帧（点击显示）*；点击它即可查看。
- 通过 `eval` 运行的代码在停下的位置以只读方式打开，并可在本次会话中设置断点（见[没有文件的代码](/docs/debugging-threads#code-without-a-file)）。
  **调试: 已加载的源…** 会列出程序的脚本（[已加载的源和模块](/docs/debugging-threads#loaded-sources-and-modules)）。
- [Lambda 断点](/docs/debugging-breakpoints#lambda-breakpoints)会在箭头函数和函数表达式每次运行时在其内部停下。
- 每个断点都在程序开始运行之前设置好，因此位于程序前几行或其立即调用的函数中的断点，在第一次运行时也会停下。
- 不是有效 JavaScript 的断点条件会把该断点标记为被拒绝，控制台会说明一次原因。
- 子进程和工作线程会显示它们的所有线程。状态行会说出线程停在哪个文件中，例如 *已在 worker.js 中挂起 —
  parent.js*。
- **调试光标处的测试**（`test.debugAtCaret`）会在包的运行器下运行光标处的测试（见[测试](#tests)），并在其断点处停下：Jest 在单个进程中运行（`--runInBand`），Vitest 的工作进程在启动时被附加，或者 `node --test` 带名称模式运行。
- **Deno。** 在 [Deno 项目](#running)的文件上调试，会在
  `deno run`（测试或“调试光标处的测试”则为 `deno test`）下用
  `--inspect-wait` 运行它，vscode-js-debug 会附加到它上面。
- **Node.js 脚本**和 **npm 脚本**[运行配置](/docs/run-debug#run-configurations)
  都可以调试，启动方式与“运行”相同。

**Electron 应用。** 在依赖项中指定了 `electron`、且
`node_modules` 中安装了 Electron 的包里，对应用的主文件（包的
`main`）或任何加载 `electron` 的文件（窗口模块、预加载脚本）进行调试，会调试整个应用，就像 VS Code 的 *Electron: Main* 和
*Electron: Renderer* 配置一起所做的那样：主进程在调试器下运行，应用的窗口则在第二个会话中被附加。断点在主进程的文件和页面的脚本中都会停下，**停止**
会结束两个会话和应用。**文件: 带参数运行…** 设置的参数会传给 Electron。在同样的文件上，*运行文件*会像
`npm start`（`electron .`）那样启动应用。Electron 在第一次启动时（而不是在 `npm install` 时）下载其程序；在此之前 Editora 会说明这一点，在应用的文件夹中运行 `npx install-electron`（或运行一次 `npm start`）即可获取它。

**附加到运行中的程序。** 用 `--inspect` 启动 Node.js（例如
`node --inspect server.js`），然后在 JavaScript 或 TypeScript 文件上运行**调试: 附加到运行中的程序…**
（`debug.attach`）。它会询问检查器的 `host:port`，例如 `localhost:9229`。附加后，控制台会显示地址，例如*已附加到 127.0.0.1:9229。* 用 `--inspect-brk` 启动的程序会在第一行之前等待；附加不会启动它，因此请按“继续”。之前地址的列表只适用于 JVM：在 JavaScript 或 TypeScript
文件上，“附加”和**调试: 重新附加**都会询问检查器的地址。
[附加到进程](/docs/debugging-sessions#attach-to-process)会改为列出用
`--inspect` 启动的 Node.js 程序，因此你无需知道地址。

vscode-js-debug 本身需要 Node.js 18 或更新版本才能运行。为项目选择的较旧 Node.js 仍然会运行程序，而
vscode-js-debug 运行在 nvm 中最新的 Node.js 18 或更新版本上，否则是你 `PATH` 中的 `node`。当
vscode-js-debug 无法启动，或者找不到足够新的 Node.js 时，“调试”会说明原因，而不是一声不响地停下。JavaScript 卡片上的**安装…**
只安装 vscode-js-debug v1.117.0，这是经过 Editora 测试的版本。

## 在浏览器中调试

**调试: 在浏览器中调试…**（`debug.browser`，位于 **运行 ▸ 启动和附加** 中）会在 vscode-js-debug 下用 Chrome、Edge 或其他 Chromium 浏览器（Chromium、Brave、
Vivaldi）打开网页，或者在 vscode-firefox-debug 下用 Firefox 打开，与 VS
Code 的做法相同。页面脚本中的断点会让它停下，变量、调用栈、控制台输出、单步执行和求值都与 Node.js 程序相同，并且通过源映射，你的 TypeScript 或框架源码中的断点也会停下。列表中提供编辑器中的 HTML 文件（*此页面：…*）、你之前调试过的页面，以及**其他页面…**，后者会询问一个 URL，例如你的开发服务器的 `localhost:5173`。

在 HTML 文件上，**调试: 开始 / 继续**（`debug.start`）会像
[实时预览](/docs/html-live-preview)那样提供其文件夹，并在浏览器中打开页面。HTML 文件可以在其内联脚本中设置断点。

**调试: 附加到浏览器…**（`debug.attachBrowser`，也在 **运行 ▸ 启动和附加**
中），或者在 HTML 文件上运行**调试: 附加到运行中的程序…**，会附加到用 `--remote-debugging-port=9222` 启动的 Chrome 或 Edge；它会询问端口。选择 Firefox 时，它会附加到用
`-start-debugger-server 6000` 启动、且其 `about:config` 允许远程调试的 Firefox
（`devtools.debugger.remote-enabled` 和 `devtools.chrome.enabled` 开启，
`devtools.debugger.prompt-connection` 关闭）。`chrome`、`msedge` 或 `firefox`
[launch.json](/docs/debugging-sessions#launchjson-configurations) 配置的启动或附加方式与在 VS Code 中相同。

浏览器使用 Editora 专属的配置文件运行，并在会话之间保留，因此你登录过的页面会保持登录状态，你日常使用的配置文件也不受影响。“停止”会关闭浏览器。**设置 → 调试** 中 JavaScript 卡片上的**调试网页所用的浏览器**用于选择浏览器；
**自动**会在 HTML 预览的浏览器是 Chromium 浏览器时使用它，否则使用 Chrome、Edge、
Chromium、Brave 和 Vivaldi 中第一个已安装的浏览器，当 Firefox 是唯一的浏览器时则使用 Firefox。找不到所选浏览器时，会使用另一个浏览器，状态栏也会说明。Safari 无法以这种方式调试。

**Firefox** 需要它的调试器 vscode-firefox-debug（VS Code 的
*Debugger for Firefox* 的适配器），它运行在 Node.js 上：**设置 → 调试** 中的 **Firefox** 卡片会按那里的设置查找它，否则在 Editora 自己的安装中查找，否则在 VS Code 的扩展中查找，它的**安装…** 会下载 2.15.0 版本。
Firefox 同样使用 Editora 专属的配置文件运行，并在会话之间保留。
`debugger;` 语句在 Firefox 中会像在 Chrome 中一样停下；它的异常断点是*所有异常*、*未捕获的异常*和 *Debugger
Statements*，最后一项默认开启。

浏览器有 30 秒的启动时间；launch.json 配置自己的
`timeout` 可设置另一个限制。当调试器放弃等待浏览器，或者浏览器在启动时退出，状态栏会说明，调试控制台会显示调试器自己的错误。

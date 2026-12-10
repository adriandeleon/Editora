---
title: Ruby
description: "运行 Ruby 文件、RSpec、Minitest 和 Rails，以及调试 Ruby。"
source: 00a556192a3c
---

Ruby 的代码智能来自 `ruby-lsp`，可以从边栏运行脚本、测试和 Web 应用，
并用 rdbg 调试。

## 语言服务器

Ruby 的语言服务器是 `ruby-lsp`。Editora 会在 PATH 中找到它，或者为你
安装它；见[语言服务器](/docs/lsp#servers-are-auto-detected-never-bundled)。

它只在[受信任文件夹](/docs/trusted-folders)中启动：它会加载
文件夹中的每个 Ruby LSP 插件（`ruby_lsp/**/addon.rb`），并对
项目的 `Gemfile` 运行 Bundler，这两者都是来自该文件夹的代码。位于你
尚未信任的文件夹中的 Ruby 文件会提示这一点，并提供**信任文件夹**。

## 运行

<a id="running-ruby-files"></a>在 Ruby 文件上，*运行文件*（`file.run`：Emacs 键位映射中为 `C-c r`，VS Code 中为 Ctrl+Shift+B（macOS 上为 ⌘⇧B））会按文件的类型运行它，位于项目的文件夹（最近的
带有 `Gemfile` 的文件夹）中，并在安装了 bundle 之后通过 `bundle exec` 运行：

- **RSpec** 文件（`…_spec.rb`）：对它运行 `rspec`；
- **Minitest** 文件（`…_test.rb`、`test_….rb`）：在 Rails 应用中对它运行 `bin/rails test`，
  否则对它运行 `ruby -Itest`；
- **Rails** 应用的 `config.ru` 或 `bin/rails`：启动应用的开发
  服务器 `bin/rails server`，使用从 3000 开始的第一个空闲端口；
- 其他 **Rack** 应用（Sinatra、Roda、纯 Rack 应用：项目文件夹中有
  `config.ru`）：启动其服务器 `rackup`，使用从
  9292 开始的第一个空闲端口，可从其 `config.ru`、项目顶层的 Ruby 文件（例如
  Sinatra 的 `app.rb`），或 `app/` 或 `config/` 下的文件启动；
- 其他任何有自己代码的文件以 `ruby file` 运行。只包含类、
  模块和方法的文件没有 ▶。

服务器监听 `127.0.0.1`，状态栏会显示其地址，例如
*正在提供 http://127.0.0.1:3000。*

**调试文件**会在调试器下做同样的事（见
[调试 Ruby](#debugging)）。在 Rails 应用的
`app/` 或 `config/` 下的任何文件（例如控制器）中，或在 Rack 应用的 `app.rb` 中按下“调试”，
会提供该应用服务。

![编辑器中来自 Ruby 示例的 shelf.rb，第 1 行有运行标记，结构面板列出其 checkout 和 parse_quantity 方法，下方的运行面板显示脚本的输出和 Process finished with exit code 0](/screenshots/docs/lang-ruby.png "在 Ruby 脚本上使用“运行文件”：输出进入运行面板。")

## 测试

在 RSpec 或 Minitest 文件中，**运行光标处的测试**（`test.runAtCaret`）只运行
光标处的测试：RSpec 运行该行上的示例或组
（`rspec file:line`），Rails 应用运行该行上的测试
（`bin/rails test file:line`），纯 Minitest 运行光标所在的 `def test_…` 或
`test "…"`（`-n test_name`）。“运行文件”运行整个文件。
结果会填入[测试结果](/docs/test-runner)。

## 调试

Ruby 用 rdbg 调试，这是 Ruby 的 `debug` gem 中的调试器，Ruby 3.1
及更高版本自带它。**调试: 开始 / 继续**（`debug.start`：
Emacs 键位映射中为 `C-c C-d d`，VS Code、CUA 和 Sublime Text 键位映射中为 F5，IntelliJ IDEA 键位映射中为 Shift+F9（macOS 上为 ⌃D））或**调试
文件**会像[运行文件](#running)那样在 rdbg 下运行文件，并在
你的断点处停下：

- **脚本**用 `ruby` 运行，并带上用**文件: 带参数
  运行…** 设置的参数；
- **RSpec** 或 **Minitest** 文件运行其测试。**调试光标处的测试**
  只运行光标处的测试：RSpec 运行该行上的示例或组
  （`rspec file:line`），Rails 应用运行该行上的测试
  （`bin/rails test file:line`），纯 Minitest 运行光标所在的 `def test_…` 或
  `test "…"`（`-n test_name`）；
- **Rails** 应用：在 `app/` 或
  `config/` 下的控制器、模型或其他文件上调试，会启动 `bin/rails server`，你向它发送的每个请求都会在
  你的断点处停下。“停止”会结束服务器；
- **Sinatra** 等 **Rack** 应用：在其 `app.rb`（或 `config.ru`）上调试，
  会在 `rackup` 下启动其服务器，请求同样会在你的路由中
  停下。

在 Ruby 4.0 及更高版本上，在 `bundle exec` 下运行的服务器需要其 `Gemfile` 中
有 `debug` gem（`gem "debug", group: :development`；Rails 应用
已经列出了它）：rdbg 的调试服务器会加载 `irb`，而它已不再是默认 gem。
没有它时，调试控制台会显示 rdbg 自己要求添加它的消息。程序的输出
进入调试控制台。Ruby 的
[异常断点](/docs/debugging-breakpoints#exception-breakpoints) **Ruby: any raised exception**
和 **Ruby: RuntimeError** 默认关闭，与 VS Code 相同。

## 安装 rdbg

Editora 按以下顺序查找 `rdbg`：**设置 →
调试**中 **Ruby (rdbg)** 卡片上的设置，然后是 PATH，再然后是你自己的 gem 文件夹（例如
`~/.local/share/gem/ruby/*/bin`）。卡片上的**安装…** 会运行
`gem install --user-install debug`，把它放到你的 gem 文件夹中，因为
系统 Ruby 自己的 gem 文件夹属于 root。

[launch.json](/docs/debugging-sessions#launchjson-configurations) 中的 `rdbg` 配置也可以在
`bundle exec` 下运行脚本，或附加到用 `rdbg --open` 启动的程序。

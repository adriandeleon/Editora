---
title: PHP
description: "运行 PHP 脚本、Web 应用和 PHPUnit 测试，并使用 Xdebug 调试 PHP。"
source: 2d13f55a6449
---

PHP 的代码智能来自 `phpactor`，可以从边栏运行脚本、Web 应用和 PHPUnit
测试，并使用 Xdebug 进行调试。

## 语言服务器

PHP 的语言服务器是 `phpactor`。Editora 会在 PATH 中找到它，或者为你安装它；见
[语言服务器](/docs/lsp#servers-are-auto-detected-never-bundled)。

## 运行

<a id="running-php-files"></a>*运行文件*（`file.run`：Emacs 键位映射中为 `C-c r`，VS Code 中为 Ctrl+Shift+B（macOS 上为 ⌘⇧B））在 PHP 文件上会按文件的类型来运行：

- **脚本**在其所在文件夹中以 `php file` 运行；
- Web 应用的 **`index.php`** 由 PHP 内置的 Web 服务器在其文件夹上提供服务：
  `php -S 127.0.0.1:8000 -t public`。使用从 8000 开始的第一个空闲端口，地址会显示在“运行”控制台中，
  可以直接点击；
- **Laravel** 应用的 `artisan` 或 `public/index.php` 会像
  `php artisan serve` 那样提供服务：在 `public/` 中使用内置服务器和 Laravel 的路由器。请先运行
  `composer install`：路由器位于 `vendor/` 中；
- **PHPUnit 测试文件**（包含 `TestCase` 类的 `…Test.php`）使用项目的 PHPUnit
  （`vendor/bin/phpunit`，否则是 PATH 中的 `phpunit`）运行其测试，运行位置是其 `phpunit.xml` 或
  `composer.json` 所在的文件夹。

**调试文件**会用 Xdebug 做同样的事（见[调试 PHP](#debugging)）。在 Web 应用的类文件中按下“调试”时，
会为该文件所属的应用提供服务。

![编辑器中的 shelf.php，结构面板列出了 Item 类以及带返回类型的 checkout 和 parseQuantity 函数，运行面板显示脚本的输出和 Process finished with exit code 0](/screenshots/docs/lang-php.png "用“运行文件”运行的 PHP 脚本。")

## 测试

在 PHPUnit 测试文件中，**运行光标处的测试**（`test.runAtCaret`）只运行光标所在的那个测试
（`--filter`）：名称为 `test…` 的方法，或者标记了 `#[Test]` 或 `@test` 的方法。光标在文件中其他位置时，
运行该文件的所有测试。结果会填入[测试结果](/docs/test-runner)。

## 调试

PHP 通过 PHP Debug（vscode-php-debug，即 VS Code 使用的适配器）用
[Xdebug](https://xdebug.org) 进行调试。**调试: 开始 / 继续**
（`debug.start`：Emacs 键位映射中为 `C-c C-d d`，VS Code、CUA 和 Sublime Text 键位映射中为 F5，IntelliJ IDEA 键位映射中为 Shift+F9（macOS 上为 ⌃D））或**调试文件**会像[运行文件](#running)那样运行文件，
并为这次运行开启 Xdebug，在你的断点处停下：

- **脚本**使用 **文件: 带参数运行…** 设置的参数运行；
- **Web 应用**：在其 `index.php`、Laravel 的 `artisan` 或应用的任意类文件上调试，
  会启动 PHP 内置的 Web 服务器，就像 VS Code 的 *Launch Built-in
  web server* 那样。你向它发送的每个请求都会在断点处停下，并成为会话中的一个线程。“停止”会结束服务器；
- **PHPUnit 测试文件**运行其测试。**调试光标处的测试**只运行光标所在的那个测试：名称为 `test…` 的方法，
  或者标记了 `#[Test]` 或 `@test` 的方法。光标在文件中其他位置时，运行该文件的所有测试。

程序的输出会进入调试控制台。PHP 的[异常断点](/docs/debugging-breakpoints#exception-breakpoints)
（异常、错误、警告、通知、弃用，或全部）默认关闭。

PHP 没有“附加到进程”：Xdebug 会连接到正在监听它的调试器。**调试: 监听 Xdebug**
（`debug.listenXdebug`，也在 **运行 ▸ 启动和附加** 中）会让 PHP Debug 在 Xdebug 的端口 9003 上监听，
无需 launch.json。之后你自己启动的 PHP 会在断点处停下：发往你自己的 Web 服务器的请求，或者设置了
`XDEBUG_SESSION` 后运行的脚本，前提是 Xdebug 被设置为主动连接（`xdebug.mode=debug`，并带有
`xdebug.start_with_request=yes` 或触发器）。会话会一直监听，直到你停止它。不带
`program` 的 [launch.json](/docs/debugging-sessions#launchjson-configurations) `php` 配置
（即 VS Code 的 *Listen for Xdebug*）也能做到同样的事，使用它自己的端口和路径映射。

## 安装 Xdebug 和 PHP Debug

PHP 需要安装 Xdebug 扩展（在 Debian 和 Ubuntu 上是
`php-xdebug` 软件包），适配器需要 Node.js 20.18 或更高版本。Editora
按照 **设置 → 调试** 中 **PHP (Xdebug)** 卡片的设置查找 PHP Debug
（它的 `phpDebug.js`，或解压后扩展的文件夹），否则在它自己的安装中查找，否则在 VS Code 的 PHP Debug 扩展
（`xdebug.php-debug`）中查找。该卡片上的**安装…** 会下载 PHP Debug 1.40.2。Editora 不会安装 PHP 或 Xdebug。

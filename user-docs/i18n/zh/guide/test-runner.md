---
title: 测试运行器
description: "从边栏或“测试结果”窗口运行和调试测试，带有实时结果、重新运行失败的测试，以及 Java、Python、JavaScript、Go、Rust 和其他框架。"
source: 4c66ff6da0f9
---

本页是[构建工具](/docs/build-tools)的一部分。

运行构建工具的 **test** 任务时（从任务树、命令面板
（`test.run`）或边栏图标），运行会被拦截并显示在专用的**测试结果**工具窗口中
（Emacs 键位映射中为 `M-g e`），而不只是原始的控制台文本。运行的仍是同一个进程，其原始输出仍会
流式显示到“输出”控制台。

该窗口显示一个状态标题栏，其中有通过 / 失败 / 跳过计数、进度条和已用时间，下面是套件和测试的树。
选中一个测试会在详细信息窗格中显示其失败消息、堆栈跟踪和捕获的输出，并带有**可点击的栈帧**。
在测试上双击或按 `Enter` 会跳转到其源码。在测试行上右键单击会提供**转到测试**、**重新运行此测试**
和**调试此测试**；在类行上则提供**转到测试类**、**重新运行此类**和**调试此类**。“调试”项出现在
Java 调试器可用的地方。同样的行操作也可以通过键盘作用于所选测试：
`test.goToSelected`、`test.rerunSelected` 和 `test.debugSelected`。
筛选按钮是 `test.togglePassed`、`test.toggleFailed` 和
`test.toggleSkipped`，`test.toggleFollow` 会让最新结果保持在视图中，
`test.findInOutput` 会搜索所选测试的输出。测试的输出、失败消息和堆栈跟踪最多保留 200,000 个字符；
超出部分会显示开头和结尾，中间有一行说明省略了多少。

结果按工具解析：Maven 和 Gradle 会在 JUnit XML 报告写入时读取它们（pom 自己的或其父 pom 的
Surefire 或 Failsafe `<reportsDirectory>` 也会被读取），Go 使用 `go test -json`，npm 在报告器
输出 TAP 时读取 TAP，Cargo 解析 libtest 输出。对于 `node --test`，“测试结果”还会读取
node:test 自己的默认输出，因此 `"test": "node --test"` 无需报告器标志就能填充树。
在 TAP 输出中，`describe` 块是一个分组，而不是失败的测试，失败会显示其错误和堆栈。

由*运行文件*或*运行光标处的测试*在其自身的运行器下运行的测试文件也会填充“测试结果”，而“运行”
控制台则显示运行器通常的报告：

| 运行器 | “测试结果”如何读取它 |
| --- | --- |
| Jest | `--json --outputFile`，在运行结束时 |
| Vitest | 与默认报告器并用的 `json` 报告器，在运行结束时 |
| Deno | `deno test --junit-path`，在运行结束时 |
| RSpec | 与你的 `.rspec` 指定的控制台格式（否则为 `progress`）并用的 `--format json --out`，在运行结束时 |
| Minitest、`bin/rails test` | 详细控制台输出（`-v`），逐个测试读取 |
| PHPUnit | `--log-junit`，在运行结束时 |
| ExUnit | `mix test --trace`，逐个测试读取 |
| `dart test`、`flutter test` | `--file-reporter json:`，在运行结束时 |
| GoogleTest | `--gtest_output=xml:`，在运行结束时 |
| Catch2 | 与控制台报告器并用的 XML 报告器（Catch2 2：仅 XML 报告器），在运行结束时 |
| doctest | 其 XML 报告器，在运行结束时（控制台输出很少） |

行会在测试失败的位置打开它，否则在其声明处打开。**重新运行失败的测试**和**重新运行此测试**会用
运行器自己的筛选器缩小文件的运行范围：Jest 和 Vitest 用 `-t`，Deno 和 PHPUnit 用 `--filter`，
RSpec 用 `--example`，Minitest 用 `-n`，ExUnit 用 `--only test:`，Dart 用 `--name`，
GoogleTest 用 `--gtest_filter`，Catch2 用测试规格，doctest 用 `--test-case`。在这些操作之前，
C 或 C++ 测试程序会被重新构建（[C & C++](/docs/c-cpp#tests)）。
对 Dart 测试文件执行*运行文件*会运行 `dart test`（在
Flutter 包中为 `flutter test`）。sbt、Mill 和 Scala CLI 的测试暂不读取：其输出保留在“输出”控制台
中。在没有结构化格式可用的地方，窗口会说明这一点并指向“输出”控制台。

对于未经筛选的 JVM 运行，Editora 会预先扫描项目的测试源码，并**以灰色预先填入整个预期列表**，
在结果到达时把每个条目变为绿色或红色，因此长时间的运行读起来就像进度条，而不是一个个类出现时就已
完成。参数化测试和动态测试不在预填列表中，因为它们的用例 id 是在运行时生成的。

![Maven 运行后的“测试结果”工具窗口：9 个测试中 9 个通过，绿色进度条已满，用时 2.0 秒，一个筛选框，ShelfTest 方法的树，每个都打了勾并附有用时，右侧是运行摘要：9 个通过，0 个失败，0 个跳过](/screenshots/docs/test-results.png "Maven 测试运行后的“测试结果”：标题栏中的计数，树中的每个测试。")

被 Surefire 重新运行过的测试（`rerunFailingTestsCount`）会显示其重试：在某次重试中通过的测试
标记为**不稳定 ×n**，每次尝试都失败的测试标记为**已重试 ×n**，详细信息窗格中保存每次尝试的堆栈
跟踪。不匹配任何内容的筛选器，例如在 *自定义运行…* 中手动输入的 `-Dtest=`，会显示
*没有测试匹配该过滤器 — 未运行任何测试*，而不是构建失败。

JUnit 测试类和方法还会在**边栏中获得运行图标**（带有说明其运行内容的工具提示），测试文件的右键
菜单会为整个类提供**运行测试**。`test.runAtCaret` 和 `test.runClassAtCaret` 可以
通过键盘完成同样的操作（`test.debugClassAtCaret` 调试该类），`test.rerun`、`test.rerunFailed` 和 `test.stop`
控制运行。这些 JUnit 边栏图标需要检测到的 Maven 或 Gradle 项目。Kotlin 和 Groovy 测试文件也会
获得它们：Kotlin 中的 JUnit 测试可以使用反引号名称（``fun `adds a book`()``），Spock 规范的特性
方法（`def "adds a book"()`）是测试，Kotest 规范（`StringSpec`、
`FunSpec`、`DescribeSpec` 及其他规范风格）作为整个类运行（见
[Kotlin 测试](/docs/kotlin#tests)和[Groovy 测试](/docs/groovy#tests)）。
Python 测试文件会获得它们自己的图标，每个测试一个（见
[Python 测试](#python-tests)）。JavaScript 或 TypeScript 测试文件有一个针对整个文件的 ▶，它会在
Jest、Vitest、Deno 或 `node --test` 下运行该文件（见
[JavaScript 和 TypeScript 测试](/docs/javascript-typescript#tests)）；其结果可以逐个测试重新运行，
或只重新运行失败的测试。

**运行光标处的测试**（`test.runAtCaret`）还会在 Editora 能在光标处调试的其他测试文件中运行单个
测试，不使用调试器：它像*运行文件*那样运行该文件，并缩小到光标所在的测试（光标不在任何测试中时
运行整个文件）。这包括 Go 测试（`-test.run`）、Rust `#[test]`（按其路径
精确匹配）、Dart `test` 或 `group`（`dart test --plain-name`）、`node:test`
测试（`--test-name-pattern`，结果进入“测试结果”）、Deno 测试、Jest 或 Vitest
测试、RSpec 示例（`rspec file:line`）、Minitest 测试
（在 Rails 应用中为 `bin/rails test file:line`，否则为 `-n`）、PHPUnit 测试（`--filter`）、ExUnit
测试（`mix test file:line`）以及 C# 测试（`dotnet test --filter`）。其输出与*运行文件*的输出
去向相同：“运行”控制台，以及除 Go、Rust 和 C# 之外所有这些运行器的“测试结果”。

**嵌套类**中的测试有自己的图标：JUnit
`@Nested` 类中的方法，或静态嵌套测试类中的方法，会获得一个 ▶，嵌套类本身也是如此。“运行”和
“调试”以 `Outer$Inner` 指代嵌套类，因此只运行该类的测试。测试全部位于嵌套类中的类也会以同样的
方式标记。

**调试光标处的测试**（`test.debugAtCaret`）和测试结果的上下文菜单会通过 Maven 或 Gradle 启动所选
的 JUnit 方法或类，并让其 JVM 挂起，然后自动附加 Editora 的 Java 调试器。这需要与普通 Java 调试
相同的 Java 调试适配器。在 Maven 上，Editora 会在启动前选择一个空闲的环回端口，通过
`-Dmaven.surefire.debug` 传入，并在派生的 JVM 开始监听该端口时立即附加，因为 Surefire 3 只在测试
运行之后才打印 JDWP 的“Listening for transport”横幅。等待期间，“测试结果”标题栏会显示
*调试：正在等待测试 JVM 打开端口 N…*，**调试: 停止**（`debug.stop`）会在会话存在之前结束 Maven
运行。60 秒后仍无监听者时，状态会说明这一点并指向“输出”窗口。同一运行的后续派生进程（多个派生
进程、重新运行）会在第一个结束后附加；派生进程一次调试一个。测试 JVM 会在“输出”控制台中打印一行
“Debugger failed to attach: handshake failed”：那是 Editora 的端口检查，而不是错误。Gradle 保留
自己的横幅。在 JavaScript 或 TypeScript 测试文件中，“调试光标处的测试”会在其运行器下调试光标处
的测试（见[调试 JavaScript 和 TypeScript](/docs/javascript-typescript#debugging)）。在 Go 测试文件
中，它会在 Delve 下调试光标处的测试函数，在 Rust `#[test]` 函数中，则在 CodeLLDB 下单独调试该
测试（见[调试 Go](/docs/go#debugging)和[调试 Rust](/docs/rust#debugging)）。

## Testcontainers

使用 [Testcontainers](https://testcontainers.com) 的 JUnit 测试，除了任何 Maven 或 Gradle 测试
所需的东西之外，不需要 Editora 提供任何额外内容：构建工具运行它们，Testcontainers 启动它们的容器，
“测试结果”、边栏 ▶ 以及“运行/调试光标处的测试”都与其他测试一样工作。它们需要的是一个
Testcontainers 可以访问的容器引擎：Docker，或开启了 API 套接字的 Podman
（在 Linux 上为 `systemctl --user enable --now podman.socket`）。

测试 JVM 会获得 Editora 的环境，并添加你登录 Shell 的 `PATH`，但不包括你的 Shell 启动文件设置的
其他变量。从终端启动时，Editora 会传递 `DOCKER_HOST` 和其他 `TESTCONTAINERS_` 变量。从桌面
启动时，它没有这些变量，因此只在 `DOCKER_HOST` 中设置的 Podman 套接字不会被找到。请改为把套接字
写入 `~/.testcontainers.properties`，无论 JVM 如何启动，Testcontainers 都会读取它：

```properties
docker.host=unix:///run/user/1000/podman/podman.sock
```

用你自己的用户 id 替换 `1000`（`id -u`）。Docker Desktop 以及 Linux 上 Docker 自己的套接字不需要
任何设置。

第一次运行会拉取每个镜像，可能需要一些时间。Testcontainers 通过 SLF4J 记录拉取和容器启动，因此
测试作用域的 `slf4j-simple` 会在“输出”控制台中显示这些内容，而“测试结果”会等待第一个结果。用
`@Testcontainers(disabledWithoutDocker = true)` 标记类，可以让它在没有运行引擎的机器上被跳过，
而不是失败。

![Maven 运行 ShelfTest 后的“测试结果”，其测试使用容器中的 PostgreSQL：7 个测试中 1 个失败，5 个通过、1 个失败、1 个跳过。失败的测试被选中，详细信息窗格显示其断言：expected 0.00 but was 0。上方的编辑器中是带有 @Testcontainers 的类及其 PostgreSQLContainer 字段。](/screenshots/docs/test-results-testcontainers.png "“测试结果”中的 Testcontainers 测试类：容器启动一次，然后每个测试的结果依次填入。")

`samples/tests/testcontainers/` 是源码树中的一个 Maven 项目，其测试以这种方式针对 PostgreSQL
运行。

## Python 测试

Python 测试不需要构建工具。测试文件（`test_*.py` 或 `*_test.py`）会在 pytest 会收集的每个测试上
获得一个 ▶：每个 `test` 函数、每个名为 `Test…` 或派生自 `unittest.TestCase` 的类，以及其中每个
`test` 方法。第一行还会多一个 ▶，即**运行此文件中的测试**。对测试文件执行“运行文件”
（`file.run`）会运行其测试，而不是运行该文件。右键菜单提供**运行此测试**或**运行测试**，
**运行光标处的测试**（`test.runAtCaret`）和**运行光标处的测试类**（`test.runClassAtCaret`）可以
通过键盘使用。当 Python 文件在前面时，或者找不到构建工具而项目根目录中有
`pyproject.toml`、`setup.py`、`setup.cfg`、`pytest.ini`、
`tox.ini` 或 `conftest.py` 时，**运行测试**（`test.run`）会运行项目的所有测试。

测试使用与“运行”相同的 Python 运行（见
[Python 脚本](/docs/python#running)），项目根目录及其
`src/` 文件夹位于 `PYTHONPATH` 中：

- **使用 pytest**：该 Python 中安装了 pytest 时，Editora 会从项目根目录（没有项目时为文件所在的
  文件夹）运行 `python -m pytest`，并把其 JUnit XML 报告读入“测试结果”。像
  `tests/test_cart.py:14` 这样的失败位置可以点击。
- **没有 pytest**：用 `unittest.TestCase` 编写的测试会用 Python 自带的
  `python -m unittest` 运行，从测试文件所在的文件夹运行（整个项目的运行则从项目的 `tests` 文件夹
  运行，否则从其根目录运行），状态行会说明这一点。其结果会在打印时填入“测试结果”。
- **否则**，状态行会指出该 Python 以及如何在其中安装 pytest，例如
  `.venv/bin/python -m pip install pytest`。

命令的输出会流式显示到**运行**控制台，该控制台以命令行开头；在那里或在“测试结果”中“停止”会停止
测试。**重新运行失败的测试**（`test.rerunFailed`）只运行失败的测试，
**重新运行此测试**、**转到测试**和**重新运行测试**（`test.rerun`）的工作方式与 JUnit 相同；
“运行”窗口中的**重新运行上一次**也会重复测试运行。
**调试此测试**和“调试光标处的测试”在[调试](/docs/debugging)中介绍。关闭测试运行器后，Python
测试仍会运行，但只在“运行”控制台中。

在 **设置 → 构建工具** 下开关整个功能
（`view.toggleTestRunner`）。它在[简易界面模式](/docs/workspace)下关闭。

## 代码覆盖率

Editora 显示你自己的工具测量的覆盖率：它读取这些工具写入的报告，而**运行测试并统计覆盖率**可以
让它们写入一份报告。报告覆盖的每个文件都会在边栏中获得一条细条纹，位于 Git 更改条之前：

- **绿色**：测试运行了该行；
- **琥珀色**：该行运行了，但它的某些分支从未运行；
- **红色**：测试从未运行该行。

将鼠标悬停在条纹上可查看其含义。状态栏会显示文件中已覆盖行的比例，例如**覆盖率 82%**。其工具提示
给出计数，点击它会转到下一个红色或琥珀色的行
（**覆盖率: 转到下一个未覆盖的行**，`coverage.nextUncoveredLine`，到末尾后回到顶部）。

Editora 会在项目的文件夹中查找报告，也会在其正下方的每个文件夹中查找（Maven 模块、Gradle 子项目、
monorepo 中的包），常用工具默认就把报告写在这些地方：

| 格式 | 写入者 | 查找位置 |
|---|---|---|
| LCOV | Jest、Vitest、c8、nyc、Karma、Dart 和 Flutter、`cargo llvm-cov --lcov` | `coverage/lcov.info`、`lcov.info`、`coverage/lcov/lcov.info` |
| Cobertura XML | coverage.py（`coverage xml`、`pytest --cov-report=xml`）、Jest 的 cobertura 报告器 | `coverage.xml`、`coverage/cobertura-coverage.xml`、`cobertura.xml`、`target/site/cobertura/coverage.xml` |
| JaCoCo XML | 使用 JaCoCo 的 Maven 和 Gradle、Kover | `target/site/jacoco/jacoco.xml`、`target/site/jacoco-aggregate/jacoco.xml`、`build/reports/jacoco/test/jacocoTestReport.xml`、`build/reports/kover/report.xml` |
| Go 覆盖率文件（cover profile） | `go test -coverprofile=…` | `coverage.out`、`cover.out`、`coverage.txt`、`c.out` |

多份报告会合并在一起：只要有任何报告说某行运行了，该行就算运行过。报告中的相对路径属于写入该报告
的文件夹（其 `coverage/` 或 `target/` 包含该报告的模块或包）：LCOV 路径是该
文件夹的文件，而 JaCoCo、Cobertura 或 Go 路径只匹配该文件夹下的文件。因此两个包的
`src/index.ts` 会保留各自的覆盖率。Go 覆盖率文件按导入路径命名文件，Editora 使用 `go.mod` 中的
模块把这些路径映射到文件。

在测试运行结束时、窗口回到前台时、切换标签页时（最多每几秒一次），以及执行
**覆盖率: 重新加载**（`coverage.reload`）时，都会再次查找报告，后者还会说明它找到了什么。没有更改
的报告不会被再次读取。另一台计算机上的项目（通过 SSH）会在你打开时查找一次；之后只在测试运行结束时
和执行 **覆盖率: 重新加载** 时查找，因为在那里每次查找都需要对每个位置进行一次往返。一次查找最多
读取 256 MB 的报告，每份最多 128 MB。条纹会随着你插入或删除的行移动，并在你保存时保留在这些行上。
在报告生成之后输入的行没有条纹。一旦你保存了一个比报告更新的文件，它的条纹就会变淡，直到测试再次
运行。

### 运行测试并统计覆盖率

**运行测试并统计覆盖率**（`test.runWithCoverage`，位于**运行 → 构建**中）会通过项目的构建工具
运行项目的测试并测量覆盖率，无需对项目做任何更改。其结果照常填入“测试结果”，运行结束时边栏会显示
覆盖率，即使“测试结果”已关闭或正忙于另一次运行也是如此。

| 构建工具 | 方式 | 报告 |
|---|---|---|
| Maven | 在 `test` 前后以完整名称调用 JaCoCo（`-Dmaven.test.failure.ignore=true org.jacoco:jacoco-maven-plugin:0.8.16:prepare-agent test …:report`） | `target/site/jacoco/jacoco.xml` |
| Gradle（7 或更高版本） | 由 Editora 写入其配置文件夹的初始化脚本应用 JaCoCo，作用于每个带有 Java 插件的项目 | `build/reports/jacoco/test/jacocoTestReport.xml` |
| Go | `go test ./... -coverprofile=coverage.out` | `coverage.out` |
| npm | `npm run test -- --coverage`，Jest 会接受该参数 | `coverage/lcov.info` |

- **测试失败的 Maven** 仍会写入报告：测试失败后，运行会继续执行到
  `jacoco:report`。“测试结果”会显示失败（读取自 Surefire 的报告），尽管 Maven 本身以
  BUILD SUCCESS 结束。
- **Vitest** 只有在其配置要求时才会写入 LCOV：
  `coverage: { reporter: ['text', 'lcov'] }`。
- **其他工具**不更改项目就无法做到，该命令会说明这一点。
  对于 Cargo，`cargo llvm-cov --lcov --output-path lcov.info` 会写入一份 Editora 能读取的报告。
- **Python：** 使用 pytest-cov 运行 pytest（`pytest --cov --cov-report=xml`）。
- **远程主机上的 Gradle** 不提供此功能，因为初始化脚本位于本机。
- **覆盖率已关闭：** 该命令会请你先开启它。

在 **设置 → 构建工具 → 显示代码覆盖率** 下，或用
**覆盖率: 切换覆盖率**（`coverage.toggle`）关闭覆盖率。覆盖率需要打开的项目，保存在其他位置的报告
不会被找到。

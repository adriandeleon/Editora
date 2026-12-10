---
title: Python
description: "Pyright 与 Python 解释器、子项目与格式化、运行脚本，以及用 debugpy 调试 Python。"
source: 17408a7a12e0
---

Python 的代码智能来自 Pyright，脚本从其 `__main__` 守卫运行，并用 debugpy 调试。所有语言共有的内容见[语言服务器](/docs/lsp)、[运行](/docs/run-debug)和[调试](/docs/debugging)页面；本页介绍 Python 特有的内容。

## 语言服务器

Python 文件使用 **Pyright**（`pyright-langserver --stdio`）。如果语言
服务器已关闭（设置 → LSP），窗口打开的第一个 Python 文件会询问
**开启 Python 代码智能？** 并提供**开启**和**暂不**。这个提示每个窗口只出现
一次，并与安装横幅遵循同一个开关
（`view.toggleInstallPrompts`）。当 设置 → LSP 中的**启用 Python (Pyright)**
关闭时，不会显示它。

### Python 解释器

Pyright 使用一个 Python 解释器来分析你的代码，并且只能解析
安装在该解释器中的包。Editora 为每个文件选择一个解释器，并将它同样用于运行、调试、
测试、Pyright 和“格式化文档”。
第一个匹配项胜出：

1. [运行配置](/docs/run-debug)的**解释器**字段，仅用于该
   配置；
2. 为此项目选择的解释器（见下文）；
3. 启动 Editora 时所处的环境（先 `$VIRTUAL_ENV`，后
   `$CONDA_PREFIX`），因此在启动 Editora 之前激活虚拟环境
   是有效的；
4. 项目中的虚拟环境：带有 `pyvenv.cfg` 的 `.venv`、`venv`、`env` 或 `.env`
   文件夹，从文件所在的文件夹向上查找，直到
   项目根目录。Pyright 和状态栏项从 Pyright
   的根文件夹开始查找，因此 [Python 子项目](#python-sub-projects)会找到它自己的环境。
   仅限[受信任文件夹](/docs/trusted-folders)：环境中的
   `python` 是该文件夹自带的任何东西，而 Pyright 会运行
   被告知的解释器。在信任之前，由后面的步骤决定，状态栏项的提示会说明
   该文件夹的环境在等待信任；
5. **设置 → LSP → Python → Python 解释器（运行、调试和代码智能的
   后备选项）**，可以是路径，也可以是 python3.12 这样的裸名称，
   会在 `PATH` 中查找；
6. `PATH` 中的系统 Python（先 `python3`，后 `python`；在 Windows 上先 `py -3`，
   后 `python`，从不使用 Microsoft Store 的占位程序）。

Python 文件上的状态栏项会显示结果及原因，例如
`Python 3.13.5 (.venv)`、`Python 3.12.4 (PATH)` 或 `Python 3.13.5 (picked)`。
它就是 Pyright 用于分析的解释器。将鼠标悬停在上面可看到完整命令。
点击它、用 Tab 移到它上面后按 Enter，或运行 **Python: 选择
解释器**（`python.selectInterpreter`），即可选择另一个：**自动
检测**（上面的顺序）、当前使用的解释器、项目的环境、
`PATH` 中的每个 Python，或用**浏览…** 选择任意文件。环境所在的行会显示
其文件夹，例如 `Python 3.13.5 — .venv` 或
`Python 3.13.5 — services/api/venv`，过长的路径会从中间缩短；输入文字
会按路径和名称筛选这些行。在 `PATH` 中出现两次的
解释器只列出一次。**浏览…** 会检查该文件是否像 Python 那样应答 `--version`，
不符合时不做任何更改。所选内容会保留整条
命令，包括参数。它按项目保存；位于项目文件夹内时，
以相对路径保存。在没有项目的窗口中，它适用于
该窗口中所有零散的 Python 文件。

设置 → LSP 中的 **Python** 卡片包含后备解释器、一个
**Python: 选择解释器**行（其**选择…** 按钮会为此窗口的项目打开同一个
选择器），以及**保存时格式化 (Ruff/Black)**。即使语言服务器和调试已关闭，
也可以编辑该卡片。

Pyright 会被告知所用的解释器，因此项目 `.venv` 中的包无需
`pyrightconfig.json` 即可解析。更改所选解释器会立即传给正在运行的服务器。
项目打开期间创建的虚拟环境也是如此，只要其
`pyvenv.cfg` 写入完成；用 `pip install` 安装进去的包同样如此：
其导入会在几秒内解析，无需重启。
带有 `venvPath` 和 `venv` 的 `pyrightconfig.json` 或 `[tool.pyright]` 部分
在 Pyright 内部仍然优先，`pythonVersion` 或
`typeCheckingMode` 等设置也应写在那里。
[诊断](/docs/doctor)在其 **Python 解释器**行中显示同一个解释器，
该行的**设置…** 会打开 Python 卡片。

### Python 子项目

Python 服务器的根是最近的带有 `pyproject.toml`、
`setup.py`、`setup.cfg` 或 `pyrightconfig.json` 的文件夹，否则是仓库（`.git`），
再否则是最近的 `requirements.txt` 或 `Pipfile`。因此 `docs/requirements.txt`
不会把文档与它所记录的包分开。

在项目窗口中，项目根目录就是根，但 Python
子项目除外：项目中带有自己的 `pyproject.toml`、
`setup.py`、`setup.cfg` 或 `pyrightconfig.json` 的文件夹，例如与
`frontend/` 并列的 `backend/`。它是一个独立的工作区文件夹，有自己的 `.venv`、自己的
`src/` 和自己的 `[tool.pyright]` 设置，其文件上的状态栏项
会显示那个 `.venv`。项目及其子项目共用一个 Pyright
进程：每个子项目作为一个工作区文件夹加入其中（见
[工作区根目录与生命周期](/docs/lsp#workspace-roots-and-lifetime)）。uv 工作区的成员（位于带有
`[tool.uv.workspace]` 的 `pyproject.toml` 之下）共用该工作区的服务器及其唯一的 `.venv`。
没有项目时，uv 工作区成员仍能找到工作区的 `.venv`。
远程项目在项目根目录只保留一个服务器。

### Pyright 提供的功能

- **未使用的名称会淡化显示**（没有任何地方读取的导入或变量），
  **对已弃用函数的调用会加删除线**。这些标记绘制在
  编辑器中，但不会列在问题窗口中，也不计入问题
  计数器，否则它们会淹没真正的错误。
- **整理导入**（`lsp.organizeImports`）使用 Pyright 自己的命令对导入
  进行排序和分组。它会保留未使用的导入；它们就是那些
  淡化显示的导入。
- 从某个调用处执行的**查找引用**会把该调用与其他调用一起列出；在
  函数唯一的调用处执行时，它会停留在原处，而不是跳转到定义。
- **转到定义**跳转到标准库、site-packages（包括项目
  自己的 `.venv`）或 Pyright 自带的存根时，会以查看模式打开该文件，
  使用项目的服务器，并且不显示库自身的类型错误。
  状态栏显示**只读**，查看模式栏中的**启用编辑**
  可使其可编辑。
- 设为 Python 的**未命名**缓冲区也会被分析。在项目窗口中，它
  能看到项目的模块。保存之后，由其文件接管。
- Python 文件在 **50,000 行**以内会保留服务器，即使
  **超过以下行数时关闭语言服务器**的上限（默认为 50,000 行）设得
  更低。对这么大的文件，Pyright 可能需要几秒钟才能应答；
  在此期间，补全会显示**正在等待 Pyright…**。

Pyright 不提供内嵌提示、语义高亮或 Code Lens。在 Python 文件中开启
其中任何一项，状态栏都会说明这一点。在下面设为
Python 服务器的 basedpyright 提供内嵌提示和语义高亮。

要使用其他服务器，请在**设置 → LSP** 中设置 Python 命令，例如
`basedpyright-langserver --stdio`。如果找不到该命令，横幅会
指出它并提供**设置…**，而不是安装 Pyright。

![光标位于 checkout 调用上的 shelf.py，以及 Pyright 的悬停卡片：def checkout(shelf: tuple[Item, ...], limit: int) -> tuple[list[str], float] 及其文档字符串；状态栏显示 LSP: pyright-langserver 和 Python 3.13.5 (PATH)](/screenshots/docs/python-hover.png "Pyright 的悬停提示：推断出的签名和文档字符串。")

### Python 快速修复

Pyright 对代码操作请求不返回任何内容，因此 Editora 会在
Python 问题的**代码操作**和灯泡中加入自己的修复：

- 在未定义的名称上：**从 pathlib 导入 Path**（或**导入 os**）。
  Pyright 自己的导入建议排在前面；它没有建议时，由
  内置的常用标准库名称和模块列表提供
  导入。新行会放在文件的导入语句之后，或并入已有的
  单行 `from pathlib import …`。文件中尚未引用的
  项目自身模块不会被提供。
- 在淡化显示的导入上：**移除未使用的导入 sys**，一次一个名称。
- **在此行忽略 reportAssignmentType**，列在**抑制**下，用于
  指明了其 Pyright 规则的错误、警告或信息。它会在行尾添加
  `# pyright: ignore[reportAssignmentType]`，或把该
  规则加入该行已有的忽略注释。对于结束在字符串内部或以反斜杠
  结尾的行，不会提供它。

### 格式化 Python

Pyright 不做格式化。在 Python 文件上，**LSP: 格式化文档**（`lsp.formatDocument`）
会运行 **Ruff**（`ruff format`），如果不行则运行 **Black**，把
编辑器中的文本连同文件名交给它们，使它们读取项目的
`pyproject.toml`。每个工具都先在解释器的环境
（项目的 `.venv`）中查找，然后在 `PATH` 中查找，顺序如下：环境中的 Ruff、
环境中的 Black、`PATH` 中的 Ruff、`PATH` 中的 Black。结果是一次
可撤销的编辑，状态栏会指出所用的工具，例如
`Formatted with ruff`。语言服务器关闭时也能使用。

如果两者都没有安装，状态栏会说明这一点；请将其中一个安装到项目的
环境中（`pip install ruff`）。自己会格式化的 Python 服务器，
例如 `ruff server`，会继续承担这项工作。诊断的 **Python 格式化程序**行显示
“格式化文档”将使用哪个工具。缺少格式化程序在那里是可选项，
只有在开启“保存时格式化”时才显示为警告。

在以下情况下，文本保持不变，状态栏会说明原因：

- 格式化程序对一个非空文件没有输出任何内容，这通常意味着
  该文件匹配其 `force-exclude` 设置；
- 结果大于 10 MB；
- 缓冲区处于缩小状态（*请先扩大缓冲区范围再格式化*）或只读；
- 文件位于另一台机器上（*Ruff 和 Black 暂时无法格式化另一台机器上的
  文件*）。自己会格式化的 Python 服务器仍会格式化
  远程文件。

写出 CRLF 换行符的格式化程序不会添加空行，文件会
以其自身的换行符保存。在你切换标签页之后才完成的格式化
仍会落在它自己的文件中。

设置 → LSP 中 Python 卡片上的**保存时格式化 (Ruff/Black)** 会在你保存
Python 文件之后用 Ruff 或 Black 格式化它，然后再次保存。它
默认关闭，只在显式保存之后运行（从不在自动保存之后），并且
即使有会格式化的 Python 服务器在运行，也使用 Ruff 或 Black。找不到
格式化程序时，保存会在状态栏中说明这一点。

## 运行

<a id="running-scripts"></a>运行、Python [运行配置](/docs/run-debug#run-configurations)、
[测试运行器](/docs/test-runner)和调试器都使用同一个
Python。Python 文件上的状态栏项会显示是哪一个以及原因，例如
`Python 3.13.5 (.venv)`；点击它，或使用 **Python: 选择
解释器**（`python.selectInterpreter`），为项目另选一个
（见 [Python 解释器](#the-python-interpreter)）。以下
第一个匹配项胜出：

1. 运行配置的**解释器**；
2. 为项目选择的解释器；
3. 启动 Editora 时处于激活状态的环境（先 `$VIRTUAL_ENV`，后
   `$CONDA_PREFIX`）；
4. 包含 `pyvenv.cfg` 的 `.venv`、`venv`、`env` 或 `.env` 文件夹，从
   脚本所在的文件夹向上查找，直到项目根目录；
5. **设置 → LSP** 中 Python 卡片上的 **Python 解释器**；
6. `PATH` 中的 `python3`，然后是 `python`。在 Windows 上：`py` 启动器
   （`py -3`），然后是 `python`，从不使用 Microsoft Store 的快捷方式。

要求特定 Python 的 **shebang** 会被遵循，就像 `./script`
会遵循它一样。指明普通 `python` 或 `python3` 的 shebang 并没有要求
特定的 Python，因此由项目的 Python 运行脚本，并带上 shebang 的选项：

| 第一行 | 运行 |
| --- | --- |
| `#!/usr/bin/env python3` | 项目的 Python |
| `#!/usr/bin/python3 -O` | 带 `-O` 的项目 Python |
| `#!/usr/bin/env python3.12` | `python3.12` |
| `#!/usr/bin/env -S uv run --script` | `uv run --script script` |

`pypy`、`pipx`、`poetry` 和 `pdm` 的 shebang 也以同样方式遵循。当
shebang 要求的解释器未安装时，由项目的 Python 运行
脚本，控制台和状态行会说明这一点。配置的
**解释器**优先于任何 shebang。

脚本在**它自己的文件夹**中运行。在项目中，项目根目录以及其
`src/` 文件夹（如果有）会放在 `PYTHONPATH` 的前面（你在那里设置的任何内容
都排在它们之后），因此 `from mypackage import x` 在包内深处的文件中
也能工作。没有打开项目时，`PYTHONPATH` 保持不变。
输出在程序打印时就会显示，而不是在结束时一次性显示
（`PYTHONUNBUFFERED=1`），并且在所有平台上都是 UTF-8（`PYTHONIOENCODING`），因此
`print("✓")` 在 Windows 上也能工作。配置的**环境变量**可以
为这两个变量设置不同的值。

`.pyi` 存根没有 ▶，`__init__.py` 和 `conftest.py` 也没有，除非
它们带有 `__main__` 守卫。字符串或文档字符串中的守卫不
算数。测试文件（`test_*.py`、`*_test.py`）则为每个测试提供一个 ▶，
在其上运行会运行其中的测试：见[测试运行器](/docs/test-runner)。

## Web 应用

在启动 Django、Flask 或 FastAPI 应用的文件上使用“运行文件”和“调试文件”，会
以[运行](#running)所用的 Python 提供该应用服务：

| 文件 | 运行 |
| --- | --- |
| 提到 Django 的 `manage.py` | `manage.py runserver` |
| 创建 `app = Flask(…)` 的模块 | `python -m flask --app module:app run --reload` |
| 创建 `app = FastAPI(…)` 的模块 | `python -m uvicorn module:app --reload` |

应用的变量可以取任何名称；包（带有 `__init__.py` 的文件夹）中的模块
会连同其包一起命名，例如 `shop.web:app`，并从
最顶层包的上一级文件夹提供服务，因此其导入可以正常工作。只在
工厂函数（例如 `create_app()`）内部创建的应用不会被识别，
带有 `if __name__ == "__main__":` 守卫的文件也不会，因为它会启动
自己的服务器：这些都作为脚本运行。用**文件: 带参数运行…** 设置的参数
跟在命令之后；在 `manage.py` 上，它们会取代 `runserver`，因此
`migrate` 会执行一次迁移。使用框架自己的默认端口，不会
打开浏览器。“停止”会结束服务器及其重载器。

调试器会跟随重载器：服务器重载后的进程会在
它自己的会话中调试（见下文的子进程），因此每次代码更改触发重载后，断点
仍会停下。在远程主机上、在 WSL 中或在
容器中，服务器则在不带重载器的情况下调试（`--noreload`、
`--no-reload`）。Django 和 Jinja 模板中的断点在
[调试](#debugging)中介绍。

在这样的文件上使用**运行: 添加运行配置**（`run.addConfig`）会建议一个以
框架命名的配置，例如 `app.py (Flask)`。

## 测试

Python 测试用 pytest 运行，未安装 pytest 时用 `unittest` 运行，
每个测试都有 ▶，可使用“运行光标处的测试”，结果显示在“测试结果”中；
见 [Python 测试](/docs/test-runner#python-tests)。调试测试的方法
在[调试](#debugging)的末尾介绍。

## 调试

用**调试: 开始 / 继续**（`debug.start`：
Emacs 键位映射中为 `C-c C-d d`，VS Code、CUA 和 Sublime Text
键位映射中为 F5，IntelliJ IDEA 键位映射中为 Shift+F9（macOS 上为 ⌃D）），或用
编辑器右键菜单中**运行文件**旁边的**调试文件**来调试 Python 文件。
程序的运行方式与[运行](#running)相同：使用同一个
解释器（项目的虚拟环境、为项目选择的解释器，
或 shebang 指定的解释器），在脚本自己的文件夹中，项目根目录及其
`src/` 文件夹位于 `PYTHONPATH` 的前面，并带有用
**文件: 带参数运行…**（`file.runWithArgs`）设置的参数。调试控制台的第一
行显示所运行的命令。程序结束时，控制台会显示其
退出码。

shebang 把脚本交给某个运行器的脚本（`uv run --script`、`pipx run`、
`poetry run python`、`pdm run python`）会在项目的 Python 下调试：
调试器需要的是解释器，而不是运行器。

调试器本身（debugpy）在同一个解释器能够导入 debugpy 时
就在它之下运行，否则在 设置 → LSP 中 Python 卡片上设置的
**Python 解释器**之下运行。

程序启动的进程，无论是通过 `multiprocessing` 还是作为 Python
子进程，也会被调试，在程序会话旁边的独立会话中（见
[多个会话](/docs/debugging-sessions#several-sessions)）。其标签页按 debugpy 的命名方式命名，
例如 *Subprocess 1234*。其断点会停下，停下时“调试”窗口会显示
它。停止程序会停止其子进程，子进程的
标签页在其结束后消失，除非它正在显示。子进程的会话中不能使用“重新启动”：
请重新启动启动它的程序。要在
不使用调试器的情况下运行子进程，请在**设置 → 调试**的 Python 卡片上关闭
**调试 Python 子进程**。在
[远程主机](/docs/debugging-adapters#debugging-on-a-remote-host)上调试的程序运行其子进程时不使用
调试器。

**Django 或 Jinja 模板**中某一行上的断点会在该行停下。
调用栈的顶层帧是该模板，“变量”显示模板的
上下文，例如循环的当前项和 `forloop`。对于使用 Django（有 `manage.py`，
或其依赖中有 Django）或
Jinja（其依赖中有 Jinja2、Flask 或 Quart）的项目，Editora 会开启这项功能。**设置 → 调试**中
Python 卡片上的**模板断点**为每个项目设置它：
**自动**（默认）、**Django 和 Jinja** 或**关闭**。远程
文件夹中的项目无法检测，因此请在那里选择“Django 和 Jinja”。

pandas DataFrame 或 Series，或 numpy 数组，可以用
[以 DataFrame 查看或以数组查看](/docs/debugging-values#dataframes-and-numpy-arrays)打开为由其各行组成的表格。

pytest 测试从其测试文件中调试：

- **调试光标处的测试**（`test.debugAtCaret`）调试光标处的测试
  （光标不在任何测试中时调试整个文件）。
- 编辑器中测试上的右键菜单有**调试此测试**（或**调试
  此类**）。
- 在[测试结果](/docs/test-runner)中，Python 测试的
  右键菜单有**调试此测试**（类所在的行：**调试此类**）。

测试以 `python -m pytest` 加上其节点 id 运行，从项目根目录（没有项目时为
文件所在的文件夹）开始，在调试器下运行。当
解释器没有 pytest 时，`unittest.TestCase` 测试改为在
`python -m unittest` 下运行；对于其他任何测试，状态栏会指出
缺少 pytest 的解释器。Python
[运行配置](/docs/run-debug#run-configurations)可以运行，但不能调试；请改为调试其
文件。

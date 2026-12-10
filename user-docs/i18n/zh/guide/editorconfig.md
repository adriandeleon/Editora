---
title: EditorConfig
description: "Editora 遵循项目的 .editorconfig 来设置缩进、行尾符、字符集以及保存时的修正。"
source: ec6f2e534037
---

Editora 会读取项目的 [`.editorconfig`](https://editorconfig.org)，让你的文件遵循项目的约定，而不必逐个文件地调整。它**默认开启**；可以在**设置 → 编辑器 → 缩进**中或用 *视图: 切换 EditorConfig 支持* 来开启或关闭它。

## 解析方式

打开文件时，Editora 会沿目录树向上查找最近的 `.editorconfig`，直到遇到一个带有 `root = true` 的文件为止。离文件越近的目录优先，因此嵌套的配置会覆盖上级目录的配置。

[远程主机](/docs/remote)上的文件遵循该主机上其上级目录中的 `.editorconfig` 文件。每个文件夹都要花一两次往返，因此在那里读到的内容会保留一分钟：主机上被其他程序修改的配置会在一分钟内作用到已打开的文件，而你在 Editora 中保存的配置会立即生效。

## 支持的键

| 键 | 作用 |
| --- | --- |
| `indent_style`, `indent_size`, `tab_width` | Tab 和 Enter 的缩进，以及[从模板新建的文件](/docs/snippets-templates#file-templates)的缩进 |
| `end_of_line` | LF / CRLF / CR，保存时原样保留 |
| `charset` | utf-8、utf-8-bom、latin1、utf-16le/be，读取和保存时原样保留 |
| `max_line_length` | 设置第一条标尺；`off` 隐藏所有标尺 |
| `trim_trailing_whitespace` | 保存时删除行尾空白 |
| `insert_final_newline` | 保存时确保文件以换行符结尾 |

保存时的修正（删除行尾空白、末尾换行符）和编码的往返转换在写入文件时生效，因此磁盘上的内容与配置一致。

当某条 `charset` 规则使保存时以不同的编码写入文件，或者添加或移除了文件的字节顺序标记（BOM）时，状态栏中的保存消息会说明这一点：它会给出旧编码、新编码，以及导致这一变化的 `charset` 规则。当 `insert_final_newline = false` 使末尾的换行符没有被删除时，它也会说明。

你自己用 *缓冲区: 使用编码重新打开…* 或 *缓冲区: 使用编码保存…* 选择的编码优先于 `charset`：Editora 会按你的选择读取和写入该文件，并为这个文件记住它。请参见[文件编码](/docs/workspace#file-encodings)。

### 标尺与 max_line_length

`max_line_length` 只替换**第一条**[标尺](/docs/editing#whitespace-and-the-column-ruler)，其他标尺保持在你设定的位置（如果没有设置标尺，它会添加一条）；而 `max_line_length = off` 会在该规则覆盖的文件中隐藏所有标尺。

![某个文件夹中的 notes.txt 文件，该文件夹的 .editorconfig 为文本文件设置了 max_line_length = 40 和 end_of_line = crlf：标尺位于第 40 列，状态栏显示 EditorConfig 和 CRLF](/screenshots/docs/editorconfig.png "max_line_length 为 40 时，第一条标尺移到第 40 列；状态栏显示该文件遵循 .editorconfig，并使用 CRLF 行尾符。")

## 混合行尾符的文件

使用了不止一种行尾符的文件（例如一个 CRLF 文件中夹杂了几行单独的 LF）会在状态栏中显示为**混合**，括号中是占多数的行尾符：“混合（LF）”。无论有没有 `.editorconfig`，都是如此。

- **未经编辑就保存时，文件会按原样逐字节写回**。不做任何规范化。
- **保存编辑过的文件**时，每一行都会写成占多数的那种行尾符。状态栏会说明这一点，并且文件原先的字节会先复制到[配置文件夹](/docs/configuration)中的 `line-ending-originals/`，那里保留最近的 30 份。
- 如果文件还包含**二进制数据**，改写其中的换行符会改变这些数据，因此保存前会先询问（**重写并保存**）。

## Shell 脚本

Bash 无法运行使用 Windows（CRLF）行尾符的脚本，而脚本开头的 UTF-8 字节顺序标记（BOM）会遮住它的 `#!` 行，并成为第一条命令的一部分。因此 shell 脚本有两条特殊规则：

- **Shell 脚本保持 LF 且不带 BOM**。在 shell 缓冲区中，无论打开还是保存时，`end_of_line = crlf`（或 `cr`）规则和 `charset = utf-8-bom` 规则都不会生效。其他所有规则仍然生效。通过[模板和 文件: 按类型新建文件…](/docs/snippets-templates) 新建的 shell 文件也以 LF 写入。
- **一条通知会提议修复带有这些问题的脚本**。当打开的 shell 脚本使用 CRLF 行尾符或带有 BOM 时，编辑器上方的提示栏会说明这一点，并提供**转换为 LF**（或**移除 BOM**）和**保持原样**。该操作会把缓冲区转换为不带 BOM 的 LF，下次保存时写入。每次加载文件时都会重新判断是否显示该通知，因此文件修复后它就会消失。

其他使用 CRLF 行尾符的文件不受影响。要手动转换任意文件，请使用**缓冲区: 转换行尾符 (LF/CRLF)…**（`buffer.convertLineEndings`）。

## 没有 .editorconfig 时

缩进单位通常按文件推断。你可以在**设置 → 编辑器 → 缩进**中用全局的**缩进样式**偏好（从文件检测 / 空格 / 制表符）强制指定，也可以用 *编辑器: 设置缩进样式…* 命令。存在 `.editorconfig` 时，它的 `indent_style` 优先于全局偏好。

*EditorConfig: 打开当前文件的配置* 命令（`editorConfig.openActive`，也就是状态栏中的 EditorConfig 段）会打开作用于当前文件的 `.editorconfig`。

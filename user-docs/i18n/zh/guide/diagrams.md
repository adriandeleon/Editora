---
title: 图表即代码
description: "Graphviz DOT 和 PlantUML 文件的三模式实时预览，可导出为 SVG、PNG 或 PDF。"
source: 400da693859b
---

独立的 **Graphviz DOT**（`.dot` / `.gv`）和 **PlantUML**（`.puml` / `.plantuml`）文件拥有与 Markdown 和 Mermaid 相同的三模式预览（编辑器 / 编辑器和预览 / 预览）。

渲染在后台线程中通过外部的 **`dot`** 和 **`plantuml`** 命令行工具完成。两者都能原生栅格化为 PNG，因此不需要无头浏览器；结果按源码哈希缓存，未改动的图表不会重新渲染。缩放会调整图像的大小。

![分屏模式下的一个 Graphviz DOT 文件：左边是源码，右边是渲染出的图，其中有一个标为 cache 的簇](/screenshots/features/diagrams.png "在源码旁边渲染出的 DOT 图。")

PlantUML 以 `PLANTUML_SECURITY_PROFILE=SANDBOX` 运行，因此图表无法 `!include` 本地文件或 URL。如果要选择其他配置档，请在启动 Editora 之前自行导出这个变量。渲染器启动时也不会带上看起来像机密的环境变量。

## 导出

用 `diagram.export`（预览的右键菜单中也有）把图表导出为 **SVG**、**PNG** 或 **PDF**。*文件: 打印渲染后的预览…*（`preview.print`）会在[打印预览](/docs/print-pdf#print-preview)中打印它。PDF 的尺寸由 Graphviz 或 PlantUML 决定，因此 PDF 页面设置对它不起作用，并且打印出的图表总是浅色的。

## 启用

它**默认开启**，并根据检测结果自行决定是否生效，因此在找到工具之前它不会起任何作用。用你的包管理器安装，例如 `brew install graphviz plantuml`。开关和两个工具路径位于**设置 → 图表**下。每个路径下方都有一行 **已检测到**，说明工具是否存在，例如 *dot：已找到（/usr/bin/dot）* 或 *plantuml：未找到*。Editora 没有这些工具的安装程序，因此缺少某个工具时，显示的是指向[图表功能页面](/features/diagrams)的 **安装方法** 链接，而不是 **安装…** 按钮。预览关闭时，这两个路径显示为灰色。

关于嵌入在 Markdown 中的图表，请参见 [Mermaid](/docs/markdown#mermaid-diagrams)。

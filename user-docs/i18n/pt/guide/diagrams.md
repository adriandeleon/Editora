---
title: Diagramas como código
description: "Uma visualização ao vivo em 3 modos para arquivos Graphviz DOT e PlantUML, com exportação para SVG, PNG ou PDF."
source: 400da693859b
---

Arquivos **Graphviz DOT** (`.dot` / `.gv`) e **PlantUML** (`.puml` /
`.plantuml`) independentes ganham a mesma visualização em 3 modos (Editor / Dividido / Visualização) que
o Markdown e o Mermaid.

A renderização roda fora da thread da interface, pelas CLIs externas **`dot`** e **`plantuml`**.
As duas geram PNG nativamente, então não há navegador headless, e os resultados ficam
em cache pelo hash do código-fonte, de modo que um diagrama inalterado não é renderizado de novo. O zoom redimensiona a
imagem.

![Um arquivo Graphviz DOT no modo Dividido: o código-fonte à esquerda e o grafo renderizado à direita, com um cluster rotulado cache](/screenshots/features/diagrams.png "Um grafo DOT renderizado ao lado do seu código-fonte.")

O PlantUML roda com `PLANTUML_SECURITY_PROFILE=SANDBOX`, então um diagrama não pode
usar `!include` com arquivos locais ou URLs. Exporte essa variável você mesmo antes de iniciar o
Editora para escolher outro perfil. Os renderizadores também iniciam sem
variáveis de ambiente que pareçam segredos.

## Exportar

Exporte um diagrama para **SVG**, **PNG** ou **PDF** com `diagram.export` (também no
menu de botão direito da visualização). *Arquivo: Imprimir pré-visualização…*
(`preview.print`) o imprime com uma [pré-visualização de impressão](/docs/print-pdf#print-preview).
O PDF é dimensionado pelo Graphviz ou pelo PlantUML, então as configurações de página do PDF não se aplicam
a ele, e os diagramas impressos são sempre claros.

## Ativação

Fica **ativado por padrão** e se autodesativa conforme a detecção, então permanece inerte até que a
ferramenta seja encontrada. Instale com o seu gerenciador de pacotes, por exemplo
`brew install graphviz plantuml`. O interruptor e os dois caminhos das ferramentas ficam em
**Configurações → Diagramas**. Abaixo de cada caminho, uma linha **Detectado** diz se a
ferramenta está lá, por exemplo *dot: encontrado (/usr/bin/dot)* ou *plantuml: não encontrado*.
O Editora não tem instalador para essas ferramentas, então uma que estiver faltando mostra um link **Como
instalar** para a [página de recursos de Diagramas](/features/diagrams) em vez de um
botão Instalar….
Os caminhos ficam esmaecidos enquanto a visualização está desativada.

Para diagramas incorporados no Markdown, veja [Mermaid](/docs/markdown#mermaid-diagrams).

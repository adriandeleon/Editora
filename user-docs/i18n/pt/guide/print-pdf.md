---
title: Impressão e exportação para PDF
description: "Imprima ou exporte qualquer arquivo, uma seleção, uma visualização renderizada, uma tabela CSV, uma imagem ou o Mapa do projeto, com pré-visualização de impressão e configurações de página."
source: 9285a07a9035
---

O Editora imprime e exporta para PDF de duas formas: o **texto** de um arquivo, como
você o vê no editor, e a **visualização renderizada** de um arquivo que tenha uma
(Markdown, um diagrama, uma árvore de dados, uma tabela CSV). As páginas impressas e os PDFs
exportados são sempre claros, seja qual for o tema do editor.

![A pré-visualização de impressão de um arquivo Java: a primeira página com números de linha e linhas quebradas, a navegação de páginas mostrando Página 1 de 5, e os botões Imprimir e Fechar](/screenshots/features/export-pdf-print.png "A pré-visualização de impressão, clara seja qual for o tema do editor.")

## Comandos

| Ação | Comando | Tecla Emacs | Outros mapas de teclas |
| --- | --- | --- | --- |
| Imprimir o texto do arquivo atual | `editor.print` | (paleta) | CUA: Ctrl+P |
| Exportar o texto do arquivo atual para PDF | `editor.exportPdf` | (paleta) | — |
| Imprimir as linhas selecionadas | `editor.printSelection` | (paleta) | — |
| Exportar as linhas selecionadas para PDF | `editor.exportSelectionPdf` | (paleta) | — |
| Imprimir a visualização renderizada | `preview.print` | (paleta) | — |
| Exportar a visualização renderizada para PDF | `preview.exportPdf` | (paleta) | — |
| Cancelar uma exportação para PDF em andamento | `file.cancelPdfExport` | (paleta) | — |
| Abrir o último arquivo exportado | `file.openLastExport` | (paleta) | — |

A coluna **Tecla Emacs** é o mapa de teclas Emacs padrão; **Outros mapas de teclas** traz
os atalhos que os mapas de teclas CUA, Sublime Text, VS Code e IntelliJ IDEA definem (— onde
nenhum define). No macOS eles usam quase sempre ⌘ no lugar de Ctrl; a
[referência de atalhos](/keybindings) lista todos os mapas de teclas.

**Imprimir…** para o arquivo atual fica no menu **Arquivo**, e **Exportar para PDF…**
em **Arquivo ▸ Exportar**, com os formatos de exportação da visualização (o modo de interface simples
mantém os dois direto no seu menu Arquivo). Os dois também estão no menu de contexto de uma aba e no
menu de contexto do editor. O menu de contexto do editor também tem **Imprimir seleção…**
e **Exportar seleção para PDF…**.

Na paleta, os comandos da visualização são *Arquivo: Imprimir pré-visualização…* e
*Arquivo: Exportar pré-visualização para PDF…*. Eles ficam indisponíveis quando o arquivo
ativo não tem uma visualização que possa ser exportada, quando um arquivo JSON, YAML, TOML ou XML
não pode ser analisado e para arquivos `.http`. O menu de contexto da própria visualização
também oferece a exportação.

## O que é impresso

- O **texto-fonte** é impresso em fonte monoespaçada, com números de linha e realce de sintaxe
  (ambos opcionais). Uma linha longa é quebrada em um espaço, quando há um; o PDF marca
  uma linha quebrada com `↪`.
- **Uma seleção** imprime as linhas selecionadas, numeradas como estão no arquivo.
- O **Markdown** é impresso como um documento formatado. Veja
  [Exportação e impressão](/docs/markdown#export-and-print) para saber o que ele contém.
- **CSV e TSV** são impressos como uma tabela que se divide entre linhas e repete o
  cabeçalho em cada página. Veja [CSV & TSV](/docs/csv#print-and-export).
- **Abas de imagem** imprimem e exportam a imagem. Uma imagem larga deixa a página do PDF
  em paisagem, e uma muito larga é dividida em várias páginas.
- **Visualizações em árvore, de linha do tempo e de resumo** (JSON, YAML, TOML, XML, poms e os
  arquivos de configuração decodificados) quebram as páginas entre linhas. Um arquivo OpenAPI produz
  a sua visualização de documentação quando é isso que a visualização mostra. Uma árvore para em 4.000
  linhas e a barra de status avisa.
- Os PDFs de **Mermaid, Graphviz, PlantUML e Typst** são produzidos por essas ferramentas,
  que escolhem o tamanho da página por conta própria.
- **O Mapa do projeto** imprime e exporta o mapa inteiro. Veja
  [Imprimir e exportar o mapa](/docs/project-map-review#printing-and-exporting-the-map).

Uma aba sem texto, como o visualizador de PDF ou o visualizador hexadecimal, não tem o que
imprimir, e um documento vazio informa "Nada para imprimir".

## Pré-visualização de impressão

Imprimir abre primeiro a **Pré-visualização de impressão**, e o que ela mostra é o que
é impresso. A folha é desenhada no tamanho do papel, com as margens, e a janela
informa a impressora, o papel e a orientação em uso.

- **Configurar página…** muda o papel, a orientação e as margens; a pré-visualização é
  refeita para a nova página. Se o layout mudar na caixa de diálogo de impressão do
  sistema, nada é impresso até você ver a nova pré-visualização e escolher
  **Imprimir…** novamente.
- **Zoom**: Ajustar à página, Ajustar à largura, ou 50–400%, com `Ctrl` + roda do mouse e
  `Ctrl +` / `Ctrl −` / `Ctrl 0`.
- **Navegação entre páginas**: `Page Up` / `Page Down`, `Left` / `Right` e `Home` / `End`, ou
  digite um número de página no campo de página.
- Um intervalo de páginas escolhido na caixa de diálogo de impressão do sistema é respeitado.
- Enquanto o trabalho é executado, a janela mostra "Imprimindo página n de N…" com um botão
  **Cancelar**.

A pré-visualização bloqueia só a janela a que pertence, e mantém o tamanho e o zoom
pelo resto da sessão. Os links de um documento impresso mostram o endereço,
já que não dá para clicar no papel.

Sem nenhuma impressora instalada, Imprimir oferece **Exportar para PDF…** no lugar.

## Exportar para PDF

A caixa de diálogo Salvar abre ao lado do documento (ou, para um arquivo sem pasta, na
última pasta de exportação). Ela adiciona a extensão `.pdf` quando você a omite e pergunta
antes de substituir um arquivo existente. O mesmo vale para as caixas de diálogo de exportação para HTML, Word,
OpenDocument, planilha e CSV.

A barra de status mostra a página sendo gravada. Uma segunda exportação iniciada enquanto outra
está em andamento entra na fila, e a barra de status informa quantas estão à frente dela. *Arquivo:
Cancelar a exportação para PDF* interrompe a exportação em andamento e as que estão na fila atrás dela. *Arquivo:
Abrir o último arquivo exportado* abre o último arquivo que a janela exportou: um PDF ou uma
página HTML em uma aba, um arquivo Word, OpenDocument ou de planilha no aplicativo
com que o seu sistema o abre.

Um PDF exportado traz:

- **Links clicáveis**: endereços web e de e-mail, e links `#heading` dentro do
  documento.
- **Marcadores** criados a partir dos títulos do documento, para o painel de estrutura do
  leitor.
- **Metadados**: um título, um criador e uma data.

Um PDF que está aberto em uma aba é recarregado quando uma exportação substitui o arquivo dele.

## Configurações

**Configurações → Editor → Exportação e impressão** reúne as opções de página. A impressão usa
o papel, a orientação e as margens de Configurar página, por isso várias delas valem só para
PDF.

| Configuração | Vale para |
| --- | --- |
| **Incluir números de linha** | Texto-fonte, impresso e exportado |
| **Realce de sintaxe** | Texto-fonte, impresso e exportado |
| **Rodapé da página** (nome do documento e "Página n de N") | Texto-fonte, Markdown e tabelas CSV, impressos e exportados |
| **Tamanho da página do PDF** (Carta ou A4) | PDFs que o próprio Editora compõe: texto-fonte, Markdown, tabelas CSV, imagens e visualizações em árvore |
| **Orientação do PDF** (Retrato ou Paisagem) | PDFs de texto-fonte, Markdown e tabelas CSV |
| **Margens do PDF** (Normais, Estreitas 0,5 pol, Largas 1 pol) | PDFs de texto-fonte, Markdown e tabelas CSV |
| **Tamanho da fonte do código no PDF** (7–12 pt) | PDFs de texto-fonte |

- O **Tamanho da página do PDF** de uma instalação nova segue o papel da região:
  Carta onde esse é o tamanho do dia a dia, A4 nos outros lugares.
- Os PDFs de imagens e de árvores giram cada página conforme a imagem e mantêm a sua própria
  margem, por isso a orientação e as margens não valem para eles, e eles não têm
  rodapé.
- Os PDFs de Mermaid, Graphviz, PlantUML e Typst têm o tamanho definido pelas suas ferramentas e ignoram
  essas configurações.

As três caixas de seleção também são comandos da paleta (`view.togglePdfLineNumbers`,
`view.togglePdfSyntaxHighlighting`, `view.togglePageFooter`), e
`editor.setPdfPageSize` escolhe o tamanho da página.

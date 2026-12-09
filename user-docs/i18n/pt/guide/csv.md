---
title: CSV & TSV
description: "Colunas arco-íris, a indicação do campo e uma visualização em grade CSV editável com ordenação, filtro e exportação, além de alinhar/encolher e conversão de e para tabelas Markdown."
source: 4d6de2faaad9
---

Arquivos `.csv` e `.tsv` abrem com ferramentas no estilo de planilha, além de um
realce de sintaxe CSV/TSV completo.

![people.csv na visualização em grade CSV: uma linha de cabeçalho, seis linhas com nomes, departamentos e salários, um campo de filtro e a contagem de linhas e colunas](/screenshots/features/csv.png "A visualização em grade CSV de um arquivo pequeno.")

## No editor

- **Colunas arco-íris**: cada coluna recebe uma cor própria (o ciclo se repete a
  cada oito), para que as linhas se alinhem em um relance. Ativadas por padrão;
  alterne em **Configurações → Editor → CSV** ou com *Exibir: Alternar colunas
  CSV arco-íris*.
- **Indicação do campo**: a barra de status mostra *Campo N de M* para a coluna
  do cursor.
- **Alinhar / encolher**: *CSV: Alinhar colunas* (`csv.align`) preenche os campos com espaços
  para que os delimitadores fiquem alinhados em um editor de fonte monoespaçada;
  *CSV: Encolher colunas* (`csv.shrink`) remove esse preenchimento. As duas operações são
  reversíveis e preservam os campos entre aspas.

## A grade CSV

A **grade CSV** mostra o arquivo ativo como uma planilha. Ela não é uma janela
de ferramentas: é a visualização do arquivo, embutida no editor com a mesma
exibição de 3 modos (Editor / Dividido / Visualização) do Markdown. Troque de modo
pelo controle flutuante no canto superior direito do editor, ou com `view.togglePreview` e
`view.toggleSplitPreview`.

- Larguras de coluna ajustadas ao conteúdo, uma **caixa de filtro**,
  **ordenação por coluna** e realce das linhas inconsistentes.
- Células e cabeçalhos **editáveis**, gravados direto de volta no arquivo.
- Clique com o botão direito para **Exportar para PDF / Imprimir / Excel (`.xlsx`) / ODF (`.ods`)**.

As ações da grade também são comandos, e agem sobre a célula focada:

| Ação | Comando |
| --- | --- |
| Ordenar pela coluna focada, do menor para o maior ou do maior para o menor | `csv.sortAscending` / `csv.sortDescending` |
| Voltar à ordem das linhas do arquivo | `csv.clearSort` |
| Renomear a coluna focada (como um duplo clique no cabeçalho dela) | `csv.renameColumn` |
| Ler ou não a primeira linha como títulos das colunas | `csv.toggleHeaderRow` |
| Levar o cursor do editor ao texto da célula focada | `csv.revealFocusedCell` |

Ela vem ativada por padrão para arquivos CSV/TSV (**Configurações → Editor → CSV**, ou *Exibir:
Alternar visualização em grade CSV*).

## Impressão e exportação

| Ação | Comando | Tecla do Emacs |
| --- | --- | --- |
| Imprimir a tabela | `csv.print` | (paleta) |
| Exportar a tabela para PDF | `csv.exportPdf` | (paleta) |
| Exportar para Excel (`.xlsx`) | `csv.exportExcel` | (paleta) |
| Exportar para uma planilha ODF (`.ods`) | `csv.exportOds` | (paleta) |

As mesmas quatro ações estão no menu de contexto da grade, e *Arquivo: Imprimir
pré-visualização…* / *Arquivo: Exportar pré-visualização para PDF…* imprimem ou exportam a
tabela de um arquivo CSV.

Enquanto a grade está visível, as quatro **produzem o que a grade mostra**: só as
linhas que o filtro deixa visíveis, na ordem de classificação exibida, com a opção
*A primeira linha é um cabeçalho* da grade. Quando há um filtro ativo, a barra de status
informa a contagem de linhas, para que uma exportação parcial não seja confundida com o arquivo
inteiro. No modo de código-fonte, com a grade oculta, elas produzem o **arquivo inteiro**, com a
linha 1 como cabeçalho.

Uma tabela impressa ou exportada mais alta que uma página é dividida entre linhas e
repete o cabeçalho em cada página; uma célula mais alta que uma página continua na
página seguinte, e uma tabela muito larga é condensada para caber. As páginas são sempre claras.
O tamanho da página, a orientação, as margens e o rodapé são definidos em **Configurações → Editor →
Exportação e impressão**; veja [Impressão e exportação para PDF](/docs/print-pdf).

## Conversão com tabelas Markdown

- *CSV: Copiar como tabela Markdown* (`csv.copyAsMarkdownTable`) copia o arquivo inteiro
  como uma tabela GFM.
- A partir de uma tabela Markdown, converta de e para CSV (`markdown.tableFromCsv` /
  `markdown.tableToCsv`) ou exporte-a para CSV, Excel ou ODF (veja
  [Markdown, Mermaid e visualização](/docs/markdown#tables)).

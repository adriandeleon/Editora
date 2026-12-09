---
title: Markdown, Mermaid e visualização
description: "A visualização ao vivo de Markdown, comandos de formatação, wiki links, lint, matemática LaTeX, Mermaid e exportação para PDF, HTML, Word ou OpenDocument."
source: f4bb37411445
---

O Editora renderiza Markdown de forma nativa (sem navegador embutido) e ainda
dá aos arquivos Markdown um conjunto completo de ajudas de edição. Arquivos
terminados em `.md`, `.markdown`, `.mdown`,
`.mkd`, `.mkdn`, `.mdwn`, `.mdx`, `.Rmd` e `.qmd` abrem todos como Markdown.

Esta página trata da [visualização](#live-preview), da [edição](#editing),
das [tabelas](#tables), da [formatação](#formatting),
do [autocompletar e da navegação](#completion-and-navigation),
dos [links, wiki links e backlinks](#links-wiki-links-and-backlinks),
do [lint](#linting-math-and-editing-aids), do [Mermaid](#mermaid-diagrams),
da [exportação](#export-and-print) e das [configurações](#settings).

## Visualização ao vivo

Os arquivos Markdown ganham uma exibição de 3 modos no estilo do IntelliJ, a
partir de um controle flutuante no canto superior direito do editor:

- **Editor**: só o código-fonte.
- **Dividido**: o código-fonte à esquerda, a visualização à direita.
- **Visualização**: só a página renderizada.

![Um arquivo Markdown no modo Dividido: o código-fonte à esquerda e a visualização renderizada à direita, com um título, uma lista de tarefas, uma tabela e um bloco de código, e o controle Editor / Dividido / Visualização no canto superior direito](/screenshots/docs/markdown-preview.png "Modo Dividido: o código-fonte à esquerda, a visualização ao vivo à direita.")

Um arquivo abre na exibição em que foi mostrado pela última vez. Um arquivo sem
exibição lembrada, e um novo buffer Markdown sem título, abrem na exibição
padrão definida em **Configurações → Markdown** (*Abrir ficheiros Markdown em*,
Editor por padrão).

No modo Dividido, os dois painéis ficam no mesmo bloco enquanto você rola
qualquer um deles (desative isso com *Exibir: Alternar a sincronização de
deslocamento da pré-visualização de Markdown*), e o bloco que contém o cursor
fica marcado na visualização. Passar para Visualização abre a página no ponto
em que você estava editando. O zoom e a posição do divisor do modo Dividido
são lembrados por arquivo.

A visualização é construída a partir de CommonMark + GFM e procura ficar igual
ao GitHub: caixas de seleção reais nas listas de tarefas, código embutido em
pílulas, títulos sublinhados, tabelas e imagens
(locais e remotas, incluindo selos SVG; veja [Imagens remotas](#remote-images)).
Ela é atualizada ao vivo enquanto você digita, segue
o tema ativo ou a sua própria alternância clara/escura e lembra o modo por
arquivo. Uma edição reconstrói só o bloco que ela toca, e um documento longo é
construído uma fatia de cada vez.

Além do GFM, ela também renderiza:

- **Front matter YAML**, como uma tabela no topo. *Ocultar o front matter na
  pré-visualização* o deixa de fora, das impressões também.
- **Alertas do GitHub**: `> [!NOTE]`, `[!TIP]`, `[!IMPORTANT]`, `[!WARNING]` e
  `[!CAUTION]` como caixas coloridas e com título.
- **Notas de rodapé**, numeradas e com links nos dois sentidos, incluindo notas
  de rodapé embutidas (`^[…]`).
- **Shortcodes de emoji** (`:rocket:`), texto `==highlight==`, `^superscript^`,
  `~subscript~` e `++inserted++`. Um único par de tils colado à palavra
  anterior é um subscrito (`H~2~O`); separado, `~struck~` é
  tachado, assim como `~~struck~~`.
- **Listas de definição** e **âncoras de títulos**.
- **Matemática LaTeX** (veja [Matemática LaTeX](#latex-math)) e diagramas **Mermaid** (veja
  [Diagramas Mermaid](#mermaid-diagrams)).
- **Um subconjunto seguro de HTML**: `<br>`, `<kbd>`, `<sub>` / `<sup>`, `<b>`, `<i>`,
  `<em>`, `<strong>`, `<code>`, `<a>`, `<img>`, `<details>` / `<summary>` e
  `align="center"`.

Os blocos de código mostram a linguagem e rolam para os lados em vez de quebrar
as linhas, assim como as tabelas largas. Aponte para um bloco de código
delimitado ou indentado e um botão de copiar aparece no canto superior direito,
ao lado da linguagem: um clique copia o código do bloco, e uma marca de
verificação confirma que funcionou. Um bloco ` ```console ` ou ` ```shell-session ` é mostrado como uma sessão
de terminal: o prompt (`$ `, `# `, `user@host:~$ `, `(venv) $ `) fica esmaecido, o
comando depois dele é realçado como shell, e as linhas que ele imprimiu ficam simples. Uma imagem ausente mostra o texto alternativo, e uma imagem local que muda
no disco é recarregada. Um documento vazio diz *Nada para mostrar ainda*. A
janela de ferramentas Estrutura mostra o esboço de títulos `#`…`######` do documento para uma
navegação rápida.

Um arquivo Markdown com mais de 2 milhões de caracteres que também abriu no
[modo de arquivo grande](/docs/troubleshooting#performance) é demais para a visualização acompanhar cada
edição: uma faixa avisa isso, e o botão **Atualizar** dela (`preview.refresh`) a
renderiza de novo. Até 2 milhões de caracteres a visualização continua ao vivo,
mesmo no modo de arquivo grande (uma imagem `data:` colada pode deixar uma linha longa o bastante para isso).

A visualização limita as células de tabela e o aninhamento de blocos e de
elementos embutidos. O texto aninhado além do limite aparece como texto
simples. Uma tabela além do **limite de tabela** (uma tabela de 2,3 MB chega a
ele) é informada na visualização, em vez de deixá-la em branco.

### Trabalhar na visualização

Aplique zoom com o controle `−` / `+` ou com Ctrl+roda do mouse. No modo Visualização, **Space** /
**PageDown** e **Backspace** / **PageUp** rolam a página. O botão claro/escuro
da visualização passa de seguir o tema do aplicativo para o outro tema, depois
para o próprio tema do aplicativo fixado, e depois volta a segui-lo.

Um **link na visualização é clicável** e mostra um cursor de mão. Links `http`, `https`
e `mailto` abrem no navegador ou no cliente de e-mail do sistema; um link relativo ou
`file:` abre dentro do Editora quando aponta para um arquivo do projeto ou da
pasta do documento; links `#heading`, `other.md#heading`, de referência e wiki levam
ao destino (veja [Seguir links](#following-links)). Qualquer outro link é
recusado com uma mensagem de status. Clicar com o botão direito em um link
nunca o abre.

- **Caixas de seleção de tarefas** podem ser clicadas para marcar ou desmarcar o item no código-fonte.
- **Uma imagem ou um diagrama** abre ampliado com um clique, com **Ver ampliado** no
  menu do botão direito, ou com Enter ou Space quando tem o foco do teclado. Esc
  o fecha.
- **Tab** percorre os links e as imagens da página.
- **Localizar** pesquisa o texto renderizado quando só a visualização está
  sendo mostrada, com as mesmas opções de maiúsculas/minúsculas, palavra
  inteira e regex do editor.
- **Ir para o código-fonte**: clique duas vezes ao lado do texto de um bloco (ou
  Ctrl/Cmd+clique duplo em qualquer ponto dele), ou escolha **Ir para a linha de origem** no
  menu do botão direito, e o cursor do editor vai para a linha de onde o bloco veio.

Enquanto só a visualização está sendo mostrada, os comandos de edição são
recusados com uma mensagem de status em vez de alterar o código-fonte oculto;
passe para Editor ou Dividido para editar.

### Selecionar e copiar

O texto na visualização é selecionado como o texto de um documento: arrastar,
clicar duas vezes em uma palavra, clicar três vezes em um bloco, Shift+clique,
Shift+setas e Selecionar tudo funcionam através de parágrafos, títulos, listas,
tabelas, blocos de código e alertas. Copiar põe na área de transferência tanto
o texto simples quanto o HTML formatado, então colar em um processador de texto
ou em um e-mail mantém a formatação.

O menu do botão direito oferece **Copiar** (quando há uma seleção), **Copiar tudo**,
**Selecionar tudo**, **Ir para a linha de origem**, **Ver ampliado** (em uma imagem), **Copiar
endereço do link** (em um link), **Copiar bloco de código** (em um bloco de código) e **Copiar como
HTML**, depois as exportações e **Imprimir…**.

| Ação | Comando |
| --- | --- |
| Copiar a seleção, ou a página renderizada inteira como texto formatado | `preview.copy` |
| Copiar a página renderizada como marcação HTML | `preview.copyHtml` |
| Copiar todo o texto renderizado | `preview.copyAll` |
| Copiar o bloco de código ou o link em que a seleção começa | `preview.copyCode` / `preview.copyLink` |
| Mostrar em tamanho real a imagem ou o diagrama em que a seleção está | `preview.enlarge` |
| Mover o cursor do editor para a origem da seleção | `preview.goToSource` |

### Visualização ao lado ou em uma aba

A visualização também pode ficar em uma aba própria:

| Ação | Comando |
| --- | --- |
| Abrir uma aba de visualização no próximo grupo de editores | `view.markdownPreviewToSide` |
| Abrir uma aba de visualização neste grupo de editores | `view.markdownPreviewTab` |
| Fixar a aba de visualização no seu arquivo, ou deixá-la seguir de novo | `view.toggleMarkdownPreviewLock` |

Uma aba de visualização segue o arquivo Markdown ativo (o cabeçalho dela diz *Seguindo*)
até você fixá-la no arquivo que ela mostra (*Fixada*). *Markdown: abrir visualização ao
lado* também está no menu **Ver**.

### Imagens remotas

**Carregar imagens remotas na pré-visualização**, em Configurações → Markdown, escolhe o que
acontece com as imagens da web:

- **Sempre** as carrega.
- **Perguntar para cada documento** (o padrão) não baixa nada quando um documento
  abre; uma barra no topo da visualização diz que o documento tem imagens remotas
  e oferece **Carregar**. Um README de um repositório que você acabou de clonar não
  consegue baixar uma imagem de rastreamento no momento em que você o visualiza.
- **Nunca** mostra o texto alternativo delas e não baixa nada.

*Markdown: Definir o carregamento de imagens remotas…* escolhe uma das três, e *Exibir: Alternar
imagens remotas na pré-visualização de Markdown* alterna entre Sempre e Nunca.

## A barra de formatação

Selecione texto em um arquivo Markdown e uma pequena barra de formatação
aparece acima da seleção com negrito, itálico, tachado, código embutido, link,
listas com marcadores, numeradas e de tarefas, citação em bloco, inserir tabela
e um seletor de nível de título. A barra mostra o nível de título atual e quais
estilos estão ativos, e as dicas dela citam o atalho de cada comando quando o
mapa de teclas tem um. As mesmas ações são comandos com combinações do
`markdown-mode` do Emacs:

![Um arquivo Markdown com três palavras selecionadas e a barra de formatação acima delas: negrito, itálico, tachado, código, link, listas com marcadores, numeradas e de tarefas, citação em bloco, tabela e um seletor de nível de título mostrando Normal](/screenshots/docs/markdown-format-bar.png "Selecione texto e a barra de formatação aparece acima dele.")

| Ação | Comando | Tecla do Emacs |
| --- | --- | --- |
| Negrito / itálico / tachado / código | `markdown.bold` … | `C-c C-s b` / `i` / `s` / `c` |
| Lista com marcadores | `markdown.bulletList` | `C-c C-s u` |
| Inserir link | `markdown.link` | `C-c C-a l` |
| Promover / rebaixar título | `markdown.headingPromote` / `Demote` | `C-c C-h p` / `d` |
| Abrir o link sob o cursor | `markdown.openLink` | `C-c C-o` |
| Reformatar a tabela | `markdown.reflowTable` | `C-c C-s t` |

Sem seleção, negrito e itálico alternam a palavra sob o cursor. A continuação
de listas e citações acontece automaticamente com Enter. Ctrl/Cmd+clique abre
um link. A barra de formatação pode ser desativada em **Configurações → Markdown → Edição** (ou com
`markdown.toggleFormatBar`).

Você também pode inserir um **índice** (`markdown.toc`) e uma **lista de tarefas**
(`markdown.taskList`, `C-c C-s k`).

## Edição

### Comandos de edição

Eles estão na paleta e no submenu **Markdown** do menu do botão direito do
editor. Os comandos de Markdown deixam o cursor onde estava em vez de
selecionar o que alteraram e, com vários cursores, reduzem-se a um só e avisam
isso.

| Ação | Comando | Tecla do Emacs |
| --- | --- | --- |
| Alternar uma lista numerada | `markdown.orderedList` | (paleta) |
| Alternar uma citação em bloco | `markdown.blockquote` | (paleta) |
| Envolver as linhas em um bloco de código delimitado, ou desembrulhar um | `markdown.codeFence` | (paleta) |
| Marcar ou desmarcar os itens de tarefa | `markdown.toggleTaskDone` | (paleta) |
| Numerar de novo uma lista ordenada em sequência | `markdown.renumberList` | (paleta) |
| Inserir uma referência de nota de rodapé e a definição dela | `markdown.insertFootnote` | (paleta) |
| Inserir a data de hoje (AAAA-MM-DD) | `markdown.insertDate` | (paleta) |
| Inserir uma linha horizontal | `markdown.insertHorizontalRule` | (paleta) |
| Escolher uma imagem, copiá-la para a pasta de recursos e criar o link | `markdown.insertImage` | (paleta) |
| Colar HTML ou células de planilha como Markdown | `markdown.pasteAsMarkdown` | (paleta) |

Um comando de título em uma linha de lista ou de citação põe o título depois
do marcador, e promover um H1 o mantém como H1.

### Listas, citações e digitação

- **Tab** / **Shift-Tab** indentam e desindentam um item de lista junto com os
  filhos dele.
- **Enter** continua uma lista ou uma citação; em um item aninhado vazio, ele
  sobe um nível, e na última linha vazia de uma tabela, sai da tabela.
- Uma lista ordenada é renumerada depois de Enter, de uma linha movida, ou de
  excluir ou recortar e colar itens inteiros.
- `*` e `_` são digitados em pares, como os acentos graves, e digitar `*`, `_` ou `~` sobre uma
  seleção a envolve.
- Com **Tipografia inteligente** ativada (Configurações → Markdown, desativada
  por padrão), aspas retas, hifens duplos e três pontos viram aspas curvas,
  travessões e reticências enquanto você digita prosa.
- Listas e citações em bloco se recolhem como os outros blocos.

O próprio código-fonte é estilizado: títulos setext, caixas de tarefa marcadas
e abertas, tachado, citações, marcadores de lista, barras verticais de tabela,
URLs soltas, front matter e HTML embutido têm cada um sua cor, e o código
delimitado é realçado pela linguagem dele. Blocos de shell podem ser marcados
como `sh`, `bash`, `zsh`, `shell` ou
`shellscript`.

### Imagens e colagem

Cole uma imagem da área de transferência, ou solte arquivos de imagem em um
buffer Markdown salvo, e o arquivo é gravado na pasta de recursos do documento,
com o link
`![](…)` inserido. A pasta (`assets` por padrão, relativa ao
documento) e o nome do arquivo (`pasted-image`) são definidos em **Configurações → Markdown →
Edição**, que também pode pedir o texto alternativo a cada colagem. Sem isso, o
texto alternativo é o nome do arquivo. Uma imagem solta de dentro da própria
pasta do documento recebe um link para onde está, em vez de ser copiada.

Quando um documento é salvo, uma imagem colada ou solta durante esta sessão que
o documento não menciona mais é movida para a lixeira (*Mover para o lixo ao
guardar as imagens coladas não usadas*, ativado por padrão).

Uma colagem comum transforma em Markdown o HTML copiado que contém uma tabela,
um link, uma lista ou um título; *Markdown: Colar como Markdown* faz o mesmo
para qualquer HTML e para células de planilha, incluindo células mescladas,
tabelas aninhadas e listas de definição. Quando a área de transferência contém
uma imagem e texto, a colagem insere o texto. Arrastar um link da web para um
documento insere um link.

### Contagem de palavras e modo máquina de escrever

Nos arquivos Markdown e de texto simples, a barra de status mostra a **contagem
de palavras** e um **tempo de leitura** estimado (a 200 palavras por minuto),
ou os da seleção quando há uma. Desative isso com *Mostrar a contagem de palavras na barra de estado* em
**Configurações → Editor → Exibição** (ou `view.toggleStatusBarWordCount`).

O **modo máquina de escrever** (`view.toggleTypewriterMode`, na mesma página de
configurações, desativado por padrão) mantém a linha que está sendo digitada no
meio da janela.

## Tabelas

As ações de edição de Markdown ficam sob um único submenu **Markdown** no menu
do botão direito do editor, com o submenu Tabela aninhado dentro dele.

Além da reformatação da barra de formatação, o submenu **Tabela** do botão
direito (e a paleta) edita a tabela sob o cursor: **inserir** uma tabela
(`markdown.insertTable`), **adicionar / excluir** linhas e colunas
(`markdown.tableAddRow` / `tableAddColumn` / `tableDeleteRow` /
`tableDeleteColumn`), e Tab passa de uma célula para outra, com Enter
adicionando uma linha. O seletor de tamanho de *Tabela: Inserir…* abre no
cursor e funciona pelo teclado. Os itens que precisam de uma tabela ficam
desativados quando o cursor não está em uma, e um comando de tabela que não
pode ser aplicado diz por quê.

![O prompt Inserir tabela sobre um arquivo Markdown pedindo um tamanho em linhas x colunas, com 3x3 preenchido e os botões Cancelar e OK](/screenshots/docs/markdown-insert-table.png "Tabela: Inserir… pede o tamanho e monta a tabela no cursor.")

| Ação | Comando | Tecla do Emacs |
| --- | --- | --- |
| Inserir uma linha acima | `markdown.tableAddRowAbove` | (paleta) |
| Inserir uma coluna à esquerda | `markdown.tableAddColumnLeft` | (paleta) |
| Mover a linha para cima / para baixo | `markdown.tableMoveRowUp` / `tableMoveRowDown` | (paleta) |
| Mover a coluna para a esquerda / para a direita | `markdown.tableMoveColumnLeft` / `tableMoveColumnRight` | (paleta) |
| Ordenar as linhas pela coluna do cursor | `markdown.tableSortAscending` / `tableSortDescending` | (paleta) |
| Alinhar a coluna | `markdown.tableAlignLeft` / `tableAlignCenter` / `tableAlignRight` | (paleta) |
| Excluir a tabela inteira | `markdown.tableDelete` | (paleta) |

A ordenação compara números pelo valor. As teclas de tabela deixam os blocos de
código em paz, funcionam em tabelas dentro de uma citação em bloco e alinham
colunas de texto CJK.

As tabelas interagem com CSV e planilhas:

- Converta **de e para CSV** (`markdown.tableToCsv` / `markdown.tableFromCsv`,
  delimitador detectado automaticamente, aspas conforme a RFC 4180).
- Exporte a tabela para um arquivo **CSV**, **Excel (`.xlsx`)** ou **ODF (`.ods`)**
  (`markdown.tableExportCsv` / `tableExportExcel` / `tableExportOds`).

Veja [CSV & TSV](/docs/csv) para editar arquivos de dados diretamente.

## Formatação

*Markdown: Formatar documento* (`markdown.formatDocument`) dá ao documento uma
forma consistente sem mudar o que ele diz: marcadores e numeração de listas,
estilo de ênfase e de negrito, títulos ATX, estilo de linha horizontal, linhas
em branco em volta dos blocos, tabelas alinhadas e nenhum espaço em branco no
fim das linhas. Código, front matter e HTML ficam exatamente como foram
escritos, e formatar um documento já formatado não muda nada.
*Markdown: Formatar seleção* (`markdown.formatSelection`) faz o mesmo nas
linhas selecionadas, ou na linha do cursor.

*Markdown: Adicionar/atualizar números dos títulos* (`markdown.numberHeadings`) escreve
números de seção (1., 1.1., …) nos títulos ou os renumera; um único título de
nível mais alto é o título do documento e fica sem número. *Markdown: Remover números dos títulos*
(`markdown.removeHeadingNumbers`) os retira de novo.

*Markdown: Inserir/atualizar índice* (`markdown.toc`) insere um índice no
cursor, ou regenera o bloco `<!-- toc -->` existente. Os links dele podem ser
seguidos como quaisquer outros. Configurações → Markdown → Edição escolhe os
níveis de título que ele lista, se ele deixa de fora o título do documento, se
é numerado e se é atualizado a cada salvamento.

## Autocompletar e navegação

O autocompletar no Markdown oferece, além das palavras do dicionário:

- **Caminhos relativos** depois de `](`.
- **Âncoras de títulos** depois de `#`, para este documento ou para outro arquivo
  (`guide.md#`).
- **Rótulos de referência** depois de `[text][`.
- **Notas wiki** depois de `[[`, e os títulos delas depois de `[[note#`.
- **Emoji** depois de `:`.
- **Linguagens** depois de uma cerca de código de abertura, e **palavras-chave do
  Mermaid** dentro de um bloco Mermaid.

Os links no popup de documentação do autocompletar podem ser seguidos.

O breadcrumb do arquivo mostra o caminho de títulos no cursor, e *Projeto: Ir
para um título Markdown…* (`project.gotoMarkdownHeading`) pesquisa os títulos de todos os
arquivos Markdown do projeto e vai até o que você escolher.

## Links, wiki links e backlinks

### Seguir links

*Markdown: Abrir link* (`markdown.openLink`, `C-c C-o`), Ctrl/Cmd+clique no
código-fonte e um clique na visualização seguem:

- Links da web e de e-mail, no navegador ou no cliente de e-mail.
- Links relativos para arquivos, dentro do Editora.
- Links `#heading` dentro do documento, links `other.md#heading` para outro
  arquivo e links de referência (`[text][label]`).
- Wiki links (abaixo).

O salto é registrado, então *Ir: Voltar* retorna ao link. Destinos de link com
parênteses ou escritos na forma `<…>` são lidos corretamente.

| Ação | Comando | Tecla do Emacs |
| --- | --- | --- |
| Editar o texto e o endereço do link, ou transformar a seleção em link | `markdown.editLink` | (paleta) |
| Substituir o link pelo texto dele | `markdown.removeLink` | (paleta) |
| Transformar um link embutido em link de referência | `markdown.linkToReference` | (paleta) |
| Transformar um link de referência em link embutido | `markdown.linkToInline` | (paleta) |
| Transformar um wiki link em link Markdown, e vice-versa | `markdown.convertWikiLink` | (paleta) |

### Wiki links

`[[note]]`, `[[note|label]]`, `[[note#heading]]` e `![[image.png]]` são links,
na visualização e em todas as exportações. Um nome encontra:

1. Com uma pasta nele (`[[guides/setup]]`), esse caminho, relativo à pasta do
   documento ou, senão, à raiz do projeto.
2. Caso contrário, o arquivo com esse nome ao lado do documento ou, senão, o
   único arquivo com esse nome no projeto. Dois candidatos tornam o link
   ambíguo, e ele não leva a lugar nenhum.

Os nomes ignoram maiúsculas e minúsculas, e a extensão de um arquivo Markdown é
opcional. Os wiki links podem ser seguidos a partir do código-fonte e da
visualização, são completados depois de `[[`, são reescritos quando uma nota é
renomeada e são verificados pelo lint (`LINK003`). Desative-os com
**Ligações wiki** em Configurações → Markdown (ou com *Ver: Alternar ligações wiki de Markdown*).

### Backlinks

A janela de ferramentas **Ligações de entrada** (`markdown.showBacklinks`, ou *Janela de
ferramentas: Ligações de entrada*) lista todos os links dos arquivos Markdown do
projeto que apontam para o arquivo ativo, agrupados por arquivo.

![ideas.md aberto com a janela de ferramentas Ligações de entrada abaixo: 6 links para este arquivo, agrupados sob archive/old-plan.md e index.md, cada um com o número da linha e o texto do link](/screenshots/docs/markdown-backlinks.png "A janela Ligações de entrada lista todas as notas que têm link para a que está aberta.")

### Quando um arquivo é renomeado ou movido

Renomear ou mover um arquivo no projeto oferece atualizar os links Markdown que
apontam para ele, e os links relativos do próprio documento movido. Links
embutidos e de referência, caminhos HTML `src` / `href` e wiki links são todos reescritos. *Atualizar
ligações quando um ficheiro é renomeado ou movido*, em Configurações → Markdown, escolhe **Perguntar sempre**
(o padrão), **Sempre** ou **Nunca**.

O Editora mantém um índice dos links do projeto enquanto ele está aberto, então
a atualização não relê todos os arquivos. Um arquivo que não está aberto ganha
uma entrada no Histórico local (*Antes de atualizar links*) antes de ser
alterado, e um arquivo aberto em outra janela é alterado por meio dessa
janela, como um único passo de desfazer.

## Lint, matemática e ajudas de edição

- **Lint**: uma boa parte do conjunto de regras do markdownlint, mais três
  regras do próprio Editora, aparece como sublinhados ondulados no texto com
  mensagens ao passar o mouse, **faixas na barra de rolagem e no minimapa**,
  uma contagem de problemas na barra de status e uma janela de ferramentas
  **Markdown Lint**. A **correção automática** (`markdownLint.fix`) corrige os
  problemas que podem ser corrigidos mecanicamente com segurança em uma única
  edição que pode ser desfeita e informa quantos corrigiu e quantos precisam de
  uma alteração manual. Desative regras individuais em *Configurações → Markdown →
  Linting* ou com
  `markdownLint.toggleRule`, use comentários `<!-- markdownlint-disable -->` no texto,
  ou uma configuração markdownlint do projeto. Ativado por padrão; alterne com *Exibir:
  alternar Markdown Lint*.
- **Matemática LaTeX**: veja [Matemática LaTeX](#latex-math) abaixo.
- **Colar e arrastar imagens**: veja [Imagens e colagem](#images-and-pasting).
- **Colagem inteligente de links**: cole uma URL sobre uma seleção para envolvê-la como
  `[selection](url)`.
- **Edição de tabelas**: **Tab** / **Shift-Tab** passam de uma célula para
  outra nas tabelas com barras verticais, e **Enter** na última linha adiciona
  uma linha, reformatando conforme você avança.

![lint.md com sublinhados ondulados sob seus problemas propositais e a janela de ferramentas Markdown Lint abaixo: lint.md 18 problemas, depois linhas como Ln 1:1 MD041 First line in a file should be a top-level heading e Ln 6:1 MD001 Heading levels should increment by one level at a time; a barra de status conta 18 problemas de lint](/screenshots/docs/markdown-lint.png "Problemas de lint como sublinhados ondulados, uma contagem na barra de status e a janela Markdown Lint com a regra por trás de cada um.")

### Regras de lint

| Regra | Verifica | Regra | Verifica |
| --- | --- | --- | --- |
| MD001 | Os níveis de título aumentam de um em um | MD031 | Código delimitado cercado por linhas em branco |
| MD003 | Estilo de título | MD032 | Listas cercadas por linhas em branco ✎ |
| MD004 | Estilo do marcador de lista não ordenada ✎ | MD033 | Sem HTML embutido (desativada) |
| MD005 | Indentação consistente dos itens de lista | MD034 | Sem URLs ou endereços de e-mail soltos |
| MD007 | Indentação de lista não ordenada aninhada | MD035 | Estilo de linha horizontal ✎ |
| MD009 | Espaços em branco no fim da linha ✎ | MD036 | Sem ênfase usada como título |
| MD010 | Tabulações reais ✎ | MD037 | Sem espaços dentro dos marcadores de ênfase ✎ |
| MD011 | Sem sintaxe de link invertida ✎ | MD038 | Sem espaços dentro de trechos de código ✎ |
| MD012 | Várias linhas em branco seguidas ✎ | MD039 | Sem espaços dentro do texto do link ✎ |
| MD013 | Comprimento da linha (desativada) | MD040 | O código delimitado deve indicar uma linguagem |
| MD018 | Sem espaço depois do marcador de título ✎ | MD041 | A primeira linha deve ser um título de nível mais alto |
| MD019 | Vários espaços depois do marcador de título ✎ | MD042 | Sem links vazios |
| MD022 | Títulos cercados por linhas em branco | MD045 | As imagens têm texto alternativo |
| MD023 | Os títulos começam no início da linha ✎ | MD046 | Estilo de bloco de código |
| MD024 | Sem títulos duplicados (entre irmãos) | MD047 | O arquivo deve terminar com uma única quebra de linha ✎ |
| MD025 | Um único título de nível mais alto | MD048 | Estilo da cerca de código |
| MD026 | Sem pontuação no fim do título ✎ | MD049 | Estilo de ênfase ✎ |
| MD029 | Numeração de lista ordenada | MD050 | Estilo de negrito ✎ |
| MD030 | Espaços depois dos marcadores de lista | MD051 | Os fragmentos de link correspondem a um título |
| LINK001 | O arquivo de um link ou de uma imagem relativa existe | MD052 | Os links de referência têm uma definição |
| LINK002 | O título de um link existe no outro arquivo | MD053 | As definições de referência são usadas ✎ |
| LINK003 | Um wiki link leva a uma nota | MD055 | Estilo das barras verticais da tabela |
| | | MD056 | Número de colunas da tabela |
| | | MD058 | Tabelas cercadas por linhas em branco ✎ |

✎ marca as regras que a correção automática consegue corrigir. MD013 e MD033
ficam desativadas até você ativá-las. As regras `LINK` são do próprio Editora. Um `title:` no front matter conta como o
título de nível mais alto do documento, como no markdownlint. O lint, e toda
correção, deixam exatamente como foram escritos o código (delimitado,
indentado ou aninhado em listas e citações), os blocos e comentários HTML e o
front matter YAML ou TOML.

Cada regra tem uma **gravidade** (Aviso por padrão, ou Erro ou Sugestão),
definida ao lado dela em Configurações → Markdown → Linting ou com **Markdown Lint: Definir
a gravidade de uma regra…** (`markdownLint.setRuleSeverity`). **Corrigir problemas de lint ao guardar** aplica as
correções seguras sempre que um arquivo Markdown é salvo.

### Agir sobre um problema

| Ação | Comando | Tecla do Emacs |
| --- | --- | --- |
| Ir para o problema seguinte / anterior | `markdownLint.next` / `markdownLint.previous` | (paleta) |
| Corrigir o problema no cursor | `markdownLint.fixAtCaret` | (paleta) |
| Corrigir os problemas nas linhas selecionadas | `markdownLint.fixSelection` | (paleta) |
| Desativar a regra nesta linha (um comentário `disable-next-line`) | `markdownLint.disableLine` | (paleta) |
| Desativar a regra neste arquivo (um comentário `disable-file`) | `markdownLint.disableFile` | (paleta) |
| Desativar a regra na configuração markdownlint do projeto | `markdownLint.disableProject` | (paleta) |
| Desativar a regra nas Configurações | `markdownLint.disableRule` | (paleta) |
| Abrir a documentação da regra no markdownlint | `markdownLint.ruleHelp` | (paleta) |
| Analisar todos os arquivos Markdown do projeto | `markdownLint.lintProject` | (paleta) |
| Analisar de novo o arquivo ativo | `markdownLint.refresh` | (paleta) |

As mesmas ações estão no menu do botão direito do editor sobre um problema e na
janela de ferramentas **Markdown Lint** (`tool.markdownLint`), que segue a aba ativa,
mostra o nome do arquivo, tem um botão **Corrigir** e oferece **Copiar** no
menu de cada linha. **Os mais graves primeiro** (`markdownLint.toggleBySeverity`) lista os erros
antes dos avisos e das sugestões. Os comandos `Markdown Lint: … Selected Issue`
(corrigir, copiar, desativar na linha, no arquivo ou no projeto, abrir a
documentação da regra) agem sobre a linha selecionada ali. *Analisar o projeto*
lista os resultados agrupados por arquivo. *Desativar a regra neste
projeto* oferece criar uma configuração quando o projeto não tem nenhuma, e
edita configurações JSON, YAML e `.markdownlint-cli2` da mesma forma. Com o minimapa visível, a
faixa da barra de rolagem sai do caminho, já que o minimapa traz as mesmas marcas.

### Configuração do projeto

O `.markdownlint.jsonc`, `.markdownlint.json`, `.markdownlint.yaml`,
`.markdownlint.yml`, `.markdownlint-cli2.jsonc` ou `.markdownlint-cli2.yaml` mais próximo,
procurado até a raiz do projeto ou do Git, é lido como o markdownlint o lê:
comentários, YAML, aliases e tags de regras, `extends` e as opções das regras
que o Editora implementa. Uma regra que o projeto ativa prevalece sobre o
"desativado" global, e o cartão Linting nas Configurações avisa quando uma
configuração do projeto altera a lista de regras. Os arquivos abertos são
analisados de novo quando um arquivo de configuração muda; fora de um projeto,
a mudança é percebida quando a janela volta a ter o foco.

Os comentários no texto `markdownlint-disable`, `enable`, `disable-line`,
`disable-next-line`, `disable-file`, `enable-file`, `capture`, `restore` e
`configure-file` são respeitados, citando uma regra pelo código ou pelo alias.

### Matemática LaTeX

A matemática embutida `$…$` e em destaque `$$…$$` é renderizada na visualização (e em todas as exportações)
via JLaTeXMath, com as regras de delimitadores do GitHub, para que valores em
dólar na prosa e variáveis de shell como `$HOME/bin:$PATH` fiquem em paz. Blocos ```` ```math ````
e os delimitadores `\(…\)` / `\[…\]` também funcionam, um bloco em destaque pode
ocupar várias linhas, e matemática dentro de código nunca é tomada por fórmula.
As fórmulas são desenhadas para o próprio tema claro ou escuro da
visualização. **Ativado por padrão**; alterne em
**Configurações → Markdown → Pré-visualização e PDF** (*Renderizar matemática LaTeX*) ou com *Exibir:
alternar renderização de matemática* (`view.toggleMath`).

## Diagramas Mermaid

O Mermaid é renderizado no próprio documento. Um bloco ` ```mermaid ` delimitado no Markdown vira um
diagrama na visualização, e arquivos `.mmd` independentes ganham a mesma visualização de 3 modos.
Dentro de um bloco Mermaid, o autocompletar oferece palavras-chave do Mermaid,
e os diagramas são desenhados para o próprio tema claro ou escuro da
visualização.

![Um arquivo de fluxograma Mermaid no modo Dividido: o código-fonte à esquerda e o fluxograma renderizado à direita, com um nó de decisão que se ramifica em sim e não](/screenshots/features/mermaid.png "Um fluxograma Mermaid renderizado na visualização.")

O Mermaid vem **ativado por padrão** e se ativa sozinho pela detecção, então
fica inerte até o comando
`mmdc` (mermaid-cli) ser encontrado. Instale-o com
`npm i -g @mermaid-js/mermaid-cli` (precisa do Node.js) ou com o botão
**Instalar…** do aplicativo em **Configurações → Mermaid** (`install.mermaidSupport`). A
mesma página tem a opção e os dois caminhos de ferramentas: um caminho do `mmdc`
em branco resolve o
`mmdc` no seu `PATH`, e um caminho do `maid` em branco (o linter opcional) o executa
como `npx -y @probelabs/maid`. Instale o maid com `npm i -g @probelabs/maid`.
Com esse padrão, o Editora encontra o maid pelos arquivos dele e nunca executa o `npx` para perguntar,
já que o `npx` baixaria um pacote ausente. Ele procura uma instalação global
(ao lado do Node.js definido nas Configurações, do `node` no seu `PATH` ou do seu
prefixo do npm), um `maid` no seu `PATH` que seja esse pacote, e o cache do próprio `npx`.
Um caminho do `maid` definido por você é executado para verificá-lo. Sob cada
caminho, uma linha **Detetado** diz se a ferramenta está lá, por exemplo
*mmdc: encontrado (/usr/local/bin/mmdc)* ou
*maid: encontrado (0.0.29 · /usr/local/lib/node_modules/@probelabs/maid)*. Sem o
maid, os arquivos Mermaid não passam por lint; os diagramas continuam sendo
renderizados. O Editora guarda essa resposta até um caminho mudar, então,
depois de instalar uma ferramenta em um terminal, pressione
**Verificar de novo**.

O `mmdc` controla um Chrome headless. Se a renderização falhar com *"Could not find
Chrome"*, instale-o uma vez com
`npx puppeteer browsers install chrome-headless-shell`; o instalador do
aplicativo faz isso por você.

A renderização usa o `mmdc` e fica em cache por diagrama; os arquivos `.mmd` ganham lint ao vivo
que sublinha os erros com mensagens precisas de linha e coluna. Exporte um diagrama
para SVG, PNG ou PDF com `mermaid.export`.

## Visualização em tempo real de HTML

A visualização ao vivo de arquivos HTML, que abre uma página no seu navegador e
a recarrega enquanto você edita, é descrita na página
[HTML](/docs/html-live-preview).

## Exportação e impressão

Exporte código para um PDF com realce de sintaxe, ou a visualização de Markdown / Mermaid para um
PDF ricamente formatado, com títulos, listas, tabelas, blocos de código e
imagens como texto vetorial nativo. Na paleta, são *Arquivo: Exportar para
PDF…* para o texto-fonte e *Arquivo: Exportar pré-visualização para PDF…* para
o documento formatado, com *Arquivo: Imprimir…* e *Arquivo: Imprimir
pré-visualização…* ao lado. Você também pode exportar a visualização de um
arquivo Markdown para um **arquivo `.html` independente** com *Arquivo:
Exportar pré-visualização para HTML…*, que abre o resultado em uma nova aba, ou para **MS Word
(`.docx`)** e **OpenDocument Text (`.odt`)** com *Arquivo: Exportar pré-visualização para
Word (.docx)…* e *Arquivo: Exportar pré-visualização para OpenDocument (.odt)…*. Todos eles
estão no menu **Ficheiro ▸ Exportar**. Títulos, estilos, listas, tabelas,
código, matemática, diagramas Mermaid e imagens são todos mantidos. Ou imprima
qualquer um deles, com uma visualização página a página antes (o que você vê
na visualização é o que é impresso). Os PDFs e as impressões são sempre em tema
claro, e toda a saída é gerada fora da thread da interface.

O título do documento, na página HTML e nos arquivos Word e OpenDocument, é o
`title:` do front matter, senão o primeiro título, senão o nome do arquivo. Os
alertas ficam coloridos e com título, e as listas de definição indentadas, em
PDF, Word e OpenDocument igualmente, e um wiki link é escrito como link.

**A página HTML exportada** é autossuficiente: ela leva a própria folha de
estilos, incorpora as imagens locais do documento (*Incorporar imagens locais no HTML exportado*; as imagens
da web continuam como links), realça os blocos de código (*Realçar o código no HTML exportado*),
desenha a matemática como imagens e os diagramas Mermaid quando a CLI do
Mermaid está disponível, e dá uma âncora a cada título. Ela segue a
preferência clara ou escura do leitor, realce de código incluído, e proíbe
scripts. As duas configurações ficam em
**Configurações → Markdown → Exportação HTML** e vêm ativadas por padrão.

**Documentos Word** ganham estilos de título reais, listas numeradas e com
marcadores, alinhamento de tabela, imagens embutidas, links `#heading` que funcionam e um título de documento.
**Arquivos OpenDocument** também ganham alinhamento de tabela. Nos dois, uma
quebra de linha suave é escrita como espaço, então os parágrafos se reorganizam.

Um PDF ou uma impressão de Markdown contém:

- **Tabelas** com negrito, código e links mantidos dentro das células, o
  alinhamento das colunas, colunas dimensionadas pelo conteúdo e a linha de
  cabeçalho repetida em cada página.
- **Listas de tarefas** com as caixas de seleção, e `~~strikethrough~~` tachado.
- **Realce**, **sobrescrito** e **subscrito**, e **emoji**, desenhados com uma
  fonte de emoji monocromática incluída (Noto Emoji).
- **Código delimitado** em uma fonte monoespaçada, colorido pela sintaxe da
  linguagem, com todas as linhas impressas, por mais longo que seja o bloco.
- **Imagens**, incluindo selos dentro de uma linha de texto, além de matemática
  e diagramas Mermaid no tamanho do texto ao redor, em vez de ampliados para
  uma página. Uma imagem que não pode ser carregada imprime o texto alternativo.
- No PDF, **links clicáveis** (links da web, de e-mail e `#heading` dentro do
  documento), **marcadores** criados a partir dos títulos, e um título, um
  criador e uma data. No papel, um link mostra o endereço dele.

Comandos: `editor.exportPdf`, `preview.exportPdf`, `preview.exportHtml`,
`preview.exportDocx`, `preview.exportOdt`, `editor.print`, `preview.print`. Os
números de linha, o realce de sintaxe, o rodapé da página e o tamanho, a
orientação e as margens da página do PDF ficam em **Configurações → Editor →
Exportação e impressão**. A visualização de impressão, a caixa de diálogo
Salvar e o que cada configuração afeta estão descritos em
[Impressão e exportação para PDF](/docs/print-pdf).

### Documentos longos

O Markdown impresso preenche cada página. Uma lista, uma citação, um bloco de
código, uma tabela ou um parágrafo longos começam na página atual e continuam
na seguinte em vez de pular para uma página nova, e um título fica junto do
texto que vem depois dele. Código embutido longo quebra a linha em vez de sair
da página. Uma tabela se divide entre linhas e repete o cabeçalho.

O texto continua vetorial em vez de ser fatiado como imagem, então fica nítido
no papel. Trechos longos são cortados em espaços em branco, e nenhuma palavra é
quebrada.

Um documento que é quase todo uma lista muito longa, portanto, é impresso em
quantas páginas o texto precisar, em tamanho real. Nada é reduzido para caber,
exceto um único bloco que não pode ser dividido, como uma imagem grande demais.

## Configurações

**Configurações → Markdown** tem quatro cartões. Cada configuração também é um comando da paleta.

| Configuração | Padrão | Comando |
| --- | --- | --- |
| **Edição** | | |
| Mostrar a barra de formatação na seleção | Ativado | `markdown.toggleFormatBar` |
| Pasta para imagens coladas | assets | `markdown.setAssetsFolder` |
| Nome de ficheiro para imagens coladas | pasted-image | `markdown.setImageName` |
| Pedir o texto alternativo ao colar uma imagem | Desativado | `view.toggleMarkdownImageAltPrompt` |
| Mover para o lixo ao guardar as imagens coladas não usadas | Ativado | `view.toggleMarkdownTrashUnusedImages` |
| Níveis do índice | 1–6 | *Markdown: Definir o nível superior do índice…* / *Definir o nível mais profundo do índice…* |
| Omitir o título do documento no índice | Desativado | `view.toggleMarkdownTocSkipTitle` |
| Numerar o índice | Desativado | `view.toggleMarkdownTocOrdered` |
| Atualizar o índice ao guardar | Desativado | `view.toggleMarkdownTocOnSave` |
| Tipografia inteligente | Desativado | `view.toggleMarkdownSmartTypography` |
| Ligações wiki | Ativado | `view.toggleMarkdownWikiLinks` |
| Atualizar ligações quando um ficheiro é renomeado ou movido | Perguntar sempre | `markdown.setUpdateLinksOnRename` |
| **Pré-visualização e PDF** | | |
| Abrir ficheiros Markdown em | Editor | `markdown.setDefaultViewMode` |
| Tamanho da letra da pré-visualização (pixels; 0 é o tamanho embutido) | 0 | `markdown.setPreviewFontSize` |
| Largura do texto da pré-visualização (pixels; 0 é a largura embutida) | 0 | `markdown.setPreviewWidth` |
| Deslocar o editor e a pré-visualização em conjunto | Ativado | `view.toggleMarkdownScrollSync` |
| Ocultar o front matter na pré-visualização | Desativado | `view.toggleMarkdownFrontMatter` |
| Tema da pré-visualização (Segue o tema do aplicativo / Claro / Escuro) | Segue o tema do aplicativo | `view.toggleMarkdownPreviewTheme` |
| Carregar imagens remotas na pré-visualização | Perguntar para cada documento | `markdown.setRemoteImagePolicy` |
| Renderizar matemática LaTeX ($…$, $$…$$) | Ativado | `view.toggleMath` |
| **Exportação HTML** | | |
| Incorporar imagens locais no HTML exportado | Ativado | `view.toggleHtmlExportEmbedImages` |
| Realçar o código no HTML exportado | Ativado | `view.toggleHtmlExportHighlightCode` |
| **Linting** | | |
| Analisar arquivos Markdown | Ativado | `view.toggleMarkdownLint` |
| Corrigir problemas de lint ao guardar | Desativado | `view.toggleMarkdownLintFixOnSave` |
| Cada regra: ativada ou desativada, e a gravidade dela | Veja [Regras de lint](#lint-rules) | `markdownLint.toggleRule` |

O nome de arquivo das imagens coladas é dado sem extensão e pode usar `{name}`
(o nome do documento), `{date}` e `{time}`; um número é acrescentado quando o nome já
está em uso. **Configurações → Editor → Exibição** contém *Mostrar a contagem
de palavras na barra de estado* (ativado) e *Modo máquina de escrever* (desativado), que também se aplicam ao Markdown.

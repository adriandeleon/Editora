---
title: Typst
description: "Uma visualização em tempo real em 3 modos para arquivos .typ, o servidor de linguagem tinymist, edição no estilo do Markdown e exportação para PDF, PNG ou SVG."
source: 0ba0bf5f600c
---

Arquivos `.typ` avulsos ([Typst](https://typst.app)) recebem a mesma visualização em 3 modos
(Editor / Dividido / Visualização) que o Markdown, renderizada fora da thread da interface pela CLI externa
**`typst`** como uma pilha de **várias páginas**, uma imagem por página.

A última renderização bem-sucedida fica na tela enquanto você edita, sem piscar, e um
erro de compilação mantém as páginas visíveis sob um pequeno
banner. O zoom redimensiona as páginas.

![Um arquivo Typst no modo Dividido: o código-fonte à esquerda e a página renderizada à direita, com um título centralizado, um título de seção numerado, texto corrido e uma fórmula composta](/screenshots/features/typst.png "Um documento Typst no modo Dividido.")

## Edição

Arquivos Typst recebem a ergonomia do Markdown:

- Enter continua uma lista `-` / `+` / `N.`.
- Selecionar texto abre uma **barra de formatação** (negrito `*`, ênfase `_`, bruto `` ` ``,
  link, marcador, título), com as ações correspondentes no clique com o botão direito e na paleta
  (`typst.bold`, `typst.emph`, `typst.raw`, `typst.link`, `typst.bulletList`,
  `typst.headingPromote` / `Demote`).
- Insira uma tabela, uma imagem ou um sumário (`typst.insertTable`,
  `typst.insertImage`, `typst.outline`).
- Os trechos incluídos cobrem figuras, tabelas e mais.

As ações de edição ficam agrupadas em um único submenu **Typst** no menu de
clique com o botão direito do editor. Executar e Depurar ficam no nível superior do menu.

## Servidor de linguagem

A inteligência de código vem do servidor de linguagem **tinymist**. O Editora pode
instalá-lo para você: clique em **Instalar** no banner que aparece quando você abre um
arquivo `.typ` sem ele, use **Instalar…** ao lado dele em **Configurações → LSP**, ou execute
**Instalar: servidor de linguagem…** (`install.languageServer`); veja
[Instalação com um clique](/docs/lsp#one-click-install). Para instalá-lo você mesmo, use
`brew install tinymist` ou um binário das
[versões do tinymist](https://github.com/Myriad-Dreamin/tinymist/releases) no
seu `PATH`.

## Estrutura e dobra

Um arquivo `.typ` **dobra e monta o esboço por seção**. Os títulos (`=`, `==`, …) comandam
as duas coisas, então a janela Estrutura funciona como o próprio sumário do documento e
uma seção se recolhe como tal. A dobra nos colchetes de `#align` / `#table` continua
funcionando junto, e uma listagem embutida longa se recolhe na sua cerca ` ``` `,
que costuma ser o que você mais quer tirar do caminho.

Os bindings `#let` e `#show` entram no esboço na ordem do documento, cada um aninhado
sob a seção em que foi escrito (um acima do primeiro título fica na
raiz), então um arquivo de template feito quase só de bindings também tem esboço.

Três formas ficam de fora:

- **`#set`**, que configura o documento em vez de definir alguma coisa. Uma
  sequência de `#set page` / `#set text` encabeçaria a maioria dos arquivos.
- **Um `#let` indentado**, dentro do corpo de uma função, que nomeia algo que não significa
  nada fora dele.
- **Desestruturações e formas `#show:`**, que não nomeiam nada para onde você possa saltar.

O analisador precisa distinguir um marcador de seção de qualquer outro `=` em um arquivo Typst
(uma atribuição em `#let x = 1`, uma igualdade dentro de matemática, uma linha de caracteres
`=`) e de qualquer coisa escrita dentro de um bloco bruto, de um comentário de linha ou de um
dos comentários de bloco aninháveis do Typst. A dobra e o esboço compartilham um único
analisador, então as duas superfícies não podem discordar sobre onde uma seção começa.

## Exportação

Exporte o documento com `typst.export`: **PDF** (um arquivo único nativo), **PNG**
ou **SVG** (também `typst.exportPng` / `typst.exportSvg`). A impressão pagina as
páginas.

PNG e SVG gravam um arquivo por página. Um documento de **uma página** é gravado com
o nome que você escolheu (`report.png`); um mais longo vira arquivos de página numerados
(`report-1.png`, `report-2.png`, …). Quando algum desses arquivos de página já existe,
a exportação os lista e pergunta antes de substituí-los; cancelar não substitui
nada.

O PDF é diagramado pelo próprio Typst, então o tamanho da página, a orientação e as margens
vêm do documento (`#set page(…)`), e não das
[configurações de Exportação e impressão](/docs/print-pdf#settings) do Editora.

## Ativação

Vem **ativado por padrão**, condicionado à detecção, então fica inativo até a
CLI `typst` ser encontrada. Instale-a com o seu gerenciador de pacotes
(`brew install typst`, `cargo install typst-cli`) ou com o botão **Instalar…**
do próprio app (`install.typstCli`). A opção e o caminho da ferramenta ficam em **Configurações →
Typst**, com uma linha **Detectado** abaixo do caminho, por exemplo *typst: encontrado
(/usr/local/bin/typst)* ou *typst: não encontrado* ao lado do botão Instalar….

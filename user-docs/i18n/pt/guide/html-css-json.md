---
title: "CSS & JSON"
description: "Os servidores de linguagem CSS e JSON do vscode-langservers-extracted, instalados com o servidor HTML."
source: 51881141a9f8
---

Arquivos CSS e JSON recebem inteligência de código dos servidores de linguagem CSS e
JSON. O HTML, o servidor de linguagem dele e a visualização em tempo real estão na página
[HTML](/docs/html).

## Servidores de linguagem

Arquivos CSS e JSON usam o **vscode-css-language-server** e o
**vscode-json-language-server**, dois dos servidores tirados do VS Code e
publicados juntos, com o servidor HTML, no pacote npm
**vscode-langservers-extracted**. São programas Node.js, então precisam do
**Node.js**. Se os servidores de linguagem estiverem desligados, o primeiro arquivo CSS que uma janela abre
pergunta **Ativar a inteligência de código CSS?**, com **Ativar** e **Agora não**, como
a [oferta do Python](/docs/python#language-server).

Uma única instalação traz os servidores CSS, JSON e HTML. **Instalar** no banner,
**Instalar…** no cartão CSS, JSON ou HTML em Configurações → LSP, o
**Instalar…** do Doctor ou **Instalar: servidor de linguagem…** põe o vscode-langservers-extracted
**4.10.0** na pasta do próprio Editora; para onde ele vai, qual npm e qual Node.js ele
usa, e como uma cópia mais antiga é atualizada estão em
[Instalação](/docs/html-language-server#installing-it) na página do HTML. Os servidores CSS e JSON
rodam no mesmo Node.js que o servidor HTML: o escolhido no cartão
**Node.js** em **Configurações → Ferramentas de compilação**, senão o `node` do seu `PATH`,
nunca o `.nvmrc` de um projeto.

O servidor CSS desenha uma pequena amostra antes de cada cor. Clique na amostra, ou
execute **LSP: Escolher cor…** com o cursor sobre a cor, para escolher outra; veja
[Seletor de cores](/docs/html-language-server#colour-picker) na página do HTML.

**JSON com comentários.** Estes arquivos aceitam comentários e vírgulas finais:
`tsconfig.json` e `jsconfig.json` (e as variantes `tsconfig.*.json`),
`.eslintrc`, `.eslintrc.json`, `.babelrc`, `.babelrc.json`, `.swcrc`,
`deno.json`, `bun.lock`, qualquer arquivo `.json` em uma pasta `.vscode`, e os arquivos `*.jsonc`
e `*.code-workspace`. Os outros arquivos `.json` são JSON estrito.

**package.json e tsconfig.json** são verificados e completados com esquemas
incluídos no Editora, então funcionam offline. O servidor JSON aponta uma opção do
compilador escrita errado, como `"strictt"`, um valor errado como `"type": "modul"`,
ou `"scripts"` que não é um objeto, e completa e explica as chaves e os
valores dentro de `compilerOptions`. O esquema do tsconfig cobre `tsconfig.json`,
`tsconfig.*.json`, `tsconfig-*.json`, `jsconfig.json` e `jsconfig.*.json`.
Chaves de nível superior desconhecidas em `package.json` são aceitas, já que as ferramentas acrescentam as suas próprias.

![widget.css no editor e o painel Estrutura listando as regras com as linhas delas: :root, body, .widget, .count, .count.negative e .buttons button](/screenshots/docs/lang-css.png "As regras de uma folha de estilos no painel Estrutura.")

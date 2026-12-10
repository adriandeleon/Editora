---
title: "Servidor de linguagem HTML"
description: "Instalar o servidor de linguagem HTML, o autocompletar, a documentação ao passar o ponteiro e as verificações que ele acrescenta, o seletor de cores, as configurações dele e o que ele não faz."
source: f42e420f7a7a
---

Parte de [HTML](/docs/html).

O servidor HTML é o **vscode-html-language-server**, do pacote npm
**vscode-langservers-extracted**: os servidores de HTML, CSS e JSON
tirados do VS Code. Uma única instalação traz os três
(também o `vscode-css-language-server` e o `vscode-json-language-server`). É um
programa Node.js, então precisa do **Node.js**.

Se os servidores de linguagem estiverem desligados, o primeiro arquivo HTML (ou CSS) que uma janela abre pergunta
**Ativar a inteligência de código HTML?**, com **Ativar** e **Agora não**. A
chave é **Ativar LSP (servidores de linguagem)** em Configurações → LSP. Veja
[Servidores de linguagem (LSP)](/docs/lsp).

O servidor lê arquivos `.html`, `.htm` e `.xhtml`, arquivos Handlebars e
HTML Templates (veja [HTML Templates](#html-templates)). Ele roda uma vez por raiz do espaço de trabalho: o projeto, senão a pasta
mais próxima com um `package.json` ou um `.git` (um na sua pasta pessoal ou acima dela
não conta). Uma página avulsa de um site estático sem nenhum dos dois tem como raiz a
[raiz do site](/docs/html-live-preview#what-is-served), a mesma pasta que a visualização em tempo real serve. Quais
casos compartilham a raiz com a visualização está em
[O que é servido](/docs/html-live-preview#what-is-served). Os arquivos HTML mantêm o servidor até 50.000
linhas.

## Instalação

**Instalar** no banner de um arquivo HTML, **Instalar…** no cartão HTML em
Configurações → LSP, o **Instalar…** do Doctor ou **Instalar: servidor de linguagem…**
(`install.languageServer`) executa o npm para pôr o **vscode-langservers-extracted
4.10.0** na pasta do próprio Editora, `plugins/lsp/web` dentro da
[pasta de configuração](/docs/configuration), e não com `npm install -g`. A 4.10.0 é a
versão com que o Editora é testado, não a mais recente do npm. Só são necessários o Node.js e o npm.
O banner diz o que Instalar faz antes de você clicar:

> O servidor de linguagem de HTML não está instalado. Instalar adiciona o
> vscode-langservers-extracted 4.10.0 com npm (precisa do Node.js) na pasta
> própria do Editora; o mesmo pacote traz os servidores de HTML, CSS e JSON.

Quando um Node.js está escolhido no cartão **Node.js** em **Configurações → Ferramentas de
compilação** e tem o npm ao lado, Instalar usa esse npm, então funciona sem
nada no seu `PATH`; caso contrário, usa o npm do seu `PATH`. Quando nenhum dos dois
é encontrado, o banner avisa antes de você clicar: o npm *não foi encontrado nem no PATH
nem ao lado do Node.js escolhido em Configurações*, com o conselho de instalar o Node.js
ou escolher um em Configurações.

A instalação também vincula as bibliotecas do TypeScript que o servidor HTML procura, para que
o JavaScript de uma página receba o DOM e a biblioteca padrão. Uma cópia instalada
com o npm por conta própria (`npm install -g vscode-langservers-extracted`) não consegue carregá-las:
nada é completado depois de `document.` e não há ajuda de parâmetros.
Quando o servidor HTML em uso é uma cópia assim, a primeira página HTML que uma janela abre
avisa isso em um banner, uma vez:

> Esta cópia do servidor de linguagem de HTML (de uma instalação anterior com npm) não
> consegue carregar as bibliotecas do TypeScript, então o JavaScript em \<script\> não completa o
> DOM nem a biblioteca padrão. Atualizar instala a cópia própria do Editora, que
> as tem.

O botão **Atualizar** dele instala a cópia do Editora e passa os servidores em execução para ela.
O banner não aparece quando o comando HTML é o seu próprio.
A linha HTML do [Doctor](/docs/doctor) também avisa sobre uma cópia assim
e oferece **Atualizar**.

Com os comandos HTML, CSS e JSON deixados em branco em Configurações → LSP, o Editora
executa a sua própria cópia primeiro, depois uma do seu `PATH`. Um comando que você define sempre
vence; um comando que é só o texto padrão
(`vscode-html-language-server --stdio`) conta como em branco. O servidor roda no
Node.js escolhido no cartão **Node.js** em **Configurações → Ferramentas de compilação**, senão no
`node` do seu `PATH`. O `.nvmrc` ou o `.node-version` de um projeto não o
alteram, então um Node.js antigo fixado para o projeto não consegue quebrar o servidor.

## O que o servidor acrescenta

- **Autocompletar** de elementos, atributos e dos valores deles, com a documentação
  do MDN de cada item ao lado da lista, como texto formatado e com um link **MDN
  Reference** que funciona. O CSS em um `<style>` ou em `style=""` é completado como em uma
  folha de estilos, e o JavaScript em um `<script>` ou em um atributo `on…=""` recebe o DOM
  e a biblioteca padrão: autocompletar depois de `document.`, ajuda de parâmetros e
  documentação ao passar o ponteiro. Com o fechamento automático ativado, a lista não oferece a tag de fechamento que o Editora
  já inseriu. **Enter** e **Tab** aceitam o item selecionado enquanto a
  documentação aparece; os links nela abrem com um clique. O painel de documentação
  tem a altura do seu texto, até um limite, então uma descrição longa não é
  cortada.
- **Autocompletar em duas etapas.** Aceitar uma propriedade CSS abre a lista dos
  valores dela, e aceitar uma pasta em um `href` ou `src` abre a lista dos
  arquivos dela. A segunda lista fica aberta, como se você tivesse pedido o autocompletar
  ali.
- **Documentação ao passar o ponteiro** para elementos, atributos e propriedades CSS, que abre
  no início do texto.
- **Problemas** em scripts e estilos embutidos (cada um pode ser desativado, abaixo),
  com a [verificação da marcação](/docs/html#markup-checks) do Editora somada.
- **Amostras de cor.** Uma cor em um `<style>`, em um atributo `style=""` ou em um arquivo
  CSS mostra antes dela um pequeno quadrado da sua cor. Os quadrados se movem com o
  texto enquanto você digita antes deles; um quadrado cuja cor você substitui desaparece
  até o servidor responder de novo. Um quadrado abre o
  [seletor de cores](#colour-picker).
- **Estrutura** de todos os elementos, como [acima](/docs/html#folding-and-structure).
- **Formatar documento** e **Formatar seleção**, como [acima](/docs/html#formatting).

## Seletor de cores

Clique na amostra de uma cor, ou execute **LSP: Escolher cor…** (no menu **Código**)
com o cursor sobre a cor ou logo depois dela, para alterá-la:

- Escolha a cor com os controles deslizantes **Matiz**, **Saturação**, **Brilho** e
  **Opacidade**, ou digite-a no campo hexadecimal (`#f00`, `#ff000080` …).
- **Escrever como** lista as formas em que o servidor de linguagem escreve essa cor. O servidor
  CSS oferece `rgb()`, hexadecimal, `hsl()`, `hwb()`, `lab()`, `lch()`, `oklab()` e
  `oklch()`; a forma em que a cor está escrita agora vem selecionada.
- **Enter** escreve a forma selecionada sobre a cor, como uma única etapa de desfazer;
  **Escape**, ou um clique fora, fecha sem escrever. **Tab** passa
  pelo campo hexadecimal, pelos controles deslizantes e pela lista, e **Up** e **Down** no
  campo hexadecimal percorrem a lista.

Nada é escrito se o arquivo mudou enquanto o seletor estava aberto. Um servidor
que não oferece nenhuma forma para uma cor ainda deixa você reescrever uma cor hexadecimal na sua
própria forma (`#f00` continua com três dígitos quando a nova cor cabe).

## Configurações → LSP → HTML

O cartão HTML em Configurações → LSP tem a chave do servidor, o comando e a linha
**Detectado**, e dois grupos de configurações do próprio servidor:

| Configuração | Padrão | O que faz |
| --- | --- | --- |
| **Formatação (servidor HTML)** | | |
| Quebrar linhas na coluna | 120 | Formatar documento quebra as linhas mais longas que isto; 0 nunca quebra. O `max_line_length` do EditorConfig de um arquivo vence |
| Atributos ao formatar | Quebrar só quando a linha é longa demais | Como os atributos de um elemento são dispostos: também *Um por linha depois do primeiro*, *Um por linha, alinhados com o primeiro*, *Um por linha, cada um em uma nova linha*, *Quebrar quando longa demais, alinhados com o primeiro*, *Manter como escritos* e *Manter como escritos, alinhados com o primeiro* |
| Manter o conteúdo como está em | `pre`, `code`, `textarea` | Os elementos cujo conteúdo Formatar documento deixa exatamente como foi escrito, separados por vírgulas. O código de `<script>` é sempre formatado como JavaScript, nunca como HTML |
| **Código incorporado (servidor HTML)** | | |
| Verificar scripts incorporados | Ativado | Aponta problemas nos elementos `<script>` de um arquivo HTML |
| Verificar estilos incorporados | Ativado | Aponta problemas nos elementos `<style>` de um arquivo HTML |

As aspas que um atributo recebe depois do seu `=`, digitado ou escolhido no autocompletar,
são definidas em Configurações → Editor → Edição, com **Aspas depois de um = digitado ou
completado** ao lado de **Fecho automático de etiquetas HTML/XML** (veja [Aspas dos atributos](/docs/html#editing-tags)).
Pesquisar *aspas* nas Configurações encontra a opção.

Um projeto pode defini-las para todos que o abrem, com um objeto `html` no seu
`.editora/settings.json` (veja
[Configuração](/docs/configuration#inside-a-project)). Ele usa os nomes das
configurações `html.*` do VS Code, sem o prefixo `html.`:

```json
{
  "html": {
    "format": { "wrapAttributes": "force-aligned", "wrapLineLength": 100 },
    "validate": { "scripts": false }
  }
}
```

As chaves com pontos do VS Code também funcionam, dentro do objeto (`"format.wrapAttributes"`)
ou no nível superior do arquivo com o prefixo, como em um
`settings.json` do VS Code:

```json
{
  "html.format.wrapAttributes": "force-aligned",
  "html.validate.scripts": false
}
```

As chaves são um objeto `format` (`wrapLineLength`, `wrapAttributes`,
`contentUnformatted`, `unformatted`, `indentInnerHtml`, `preserveNewLines`,
`maxPreserveNewLines`, `indentHandlebars`, `extraLiners`, `templating`,
`unformattedContentDelimiter`, `endWithNewline`, `wrapAttributesIndentSize`,
`indentScripts`), `validate` (`scripts`, `styles`), `suggest` (`html5`),
`hover` (`documentation`, `references`) e `completion`
(`attributeDefaultValue`). `format.endWithNewline` não é enviado ao servidor:
é a escolha do próprio Editora para a quebra de linha final quando o EditorConfig do arquivo não diz
nada (veja [Formatação](/docs/html#formatting)). Uma chave que o projeto omite mantém a sua
própria configuração.

As configurações `html` do projeto valem assim que a janela dele abre uma página, inclusive a
primeira, então Formatar documento as usa desde o início.

Uma chave que o Editora não usa, ou um valor do tipo errado, é ignorado, e a
barra de status o nomeia uma vez, assim que a janela abre uma página, aqui para uma
chave escrita errado: *Não usados de
.editora/settings.json (html): format.wrapAtributes*. Isso inclui
`customData` e `dataPaths`, que não são suportados, e `autoClosingTags`,
que sempre segue a chave **Fecho automático de etiquetas HTML/XML** do próprio Editora.

Nada no objeto executa um programa, então ele vale também em pastas não confiáveis.
Ele vale
só para os arquivos do próprio projeto: uma página de outra pasta aberta na mesma
janela mantém as suas configurações. O `max_line_length` e o
`insert_final_newline` do EditorConfig de um arquivo continuam vencendo.

## HTML Templates

Um HTML Template (Jinja, Django, Twig, Nunjucks, Liquid, Mustache, ERB, EJS,
EEx e HEEx; veja [HTML](/docs/html)) vai para o servidor como HTML, com as
tags de template apagadas e cada caractere deixado no seu lugar:

- Uma tag que põe um valor na página (`{{ user.name }}`, `{{{ html }}}`,
  `<%= @title %>`, `<%- raw %>`) vira uma palavra de sublinhados. Dentro de
  `<script>` e `<style>`, o código em volta dela continua sendo analisado, então
  `var count = {{ items|length }};` não é apontado como erro, e
  `class="{{ cls }}"` continua sendo um valor de atributo.
- Uma instrução ou um comentário (`{% for %}`, `{# note #}`, `<% if %>`,
  `<%# note %>`, `{{#each}}`, `{{! note }}`) vira espaços.

Assim, o HTML em volta do código de template funciona como em uma página:
- autocompletar de elementos e atributos, mesmo dentro de um `{% for %}` ou de um
  `<% if %>`;
- documentação ao passar o ponteiro;
- os pares de elementos que **Renomear tag** edita juntos;
- o esboço na Estrutura;
- links e cores;
- as verificações do servidor sobre o `<script>` e o `<style>` da página.

A linguagem de template em si não é entendida. Não há autocompletar de
variáveis nem de filtros do template, e um elemento aberto em um ramo de `{% if %}`
e fechado em outro é lido como dois elementos separados.

**Os templates nunca são formatados pelo servidor.** Ele vê só o texto apagado,
então a formatação substituiria o código de template por espaços. **Formatar documento**
e formatar ao salvar deixam um template como está.

## O que ele não faz

- **Nenhuma validação da marcação.** O servidor não aponta elementos nem atributos
  desconhecidos, aninhamento errado ou âncoras quebradas; os únicos problemas dele vêm de
  `<style>` e `<script>` embutidos. A
  [verificação da marcação](/docs/html#markup-checks) do próprio Editora cobre elementos não fechados, tags de fechamento sobrando e
  arquivos locais inexistentes.
- **Nenhum Emmet vindo do servidor.** O Editora expande as abreviaturas Emmet sozinho; veja
  [Emmet](/docs/html#emmet).
- **Nenhuma formatação de HTML Templates.** Veja [HTML Templates](#html-templates).

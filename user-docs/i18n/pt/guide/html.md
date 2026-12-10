---
title: HTML
description: "Fechamento e renomeação automáticos de tags, comentários e indentação dentro de style e script, links que você pode seguir, verificação da marcação, templates e formatação."
source: 645205c73e42
---

Arquivos terminados em `.html`, `.htm` e `.xhtml` abrem como HTML. Quase tudo o que
esta página descreve funciona sem configuração: realce, edição de tags, comentários,
dobra, Estrutura, verificação ortográfica, trechos, seguir links, verificação da
marcação e Formatar documento não precisam de nada instalado. O
[servidor de linguagem HTML](/docs/html-language-server) acrescenta autocompletar, documentação ao passar o ponteiro,
problemas no CSS e no JavaScript embutidos e o seu próprio formatador. A
[visualização em tempo real de HTML](/docs/html-live-preview) abre a página no seu navegador e a recarrega enquanto
você edita.

## Abrir arquivos HTML

Além das três extensões, um arquivo cujo nome não diz nada (sem extensão)
abre como HTML quando começa com `<!doctype html` ou com uma tag `<html>`, em maiúsculas ou
minúsculas, depois de uma marca de ordem de bytes opcional, de linhas em branco e de comentários `<!-- -->`.
Um arquivo `.txt` continua texto simples.

**Templates** também abrem como HTML:

- Arquivos Jinja, Nunjucks, Twig, Liquid, Mustache, ERB, EJS e EEx e
  HEEx do Elixir (`.html.erb`, `.erb`, `.ejs`, `.njk`, `.jinja`, `.jinja2`, `.j2`,
  `.twig`, `.liquid`, `.mustache`, `.html.eex`, `.leex`, `.heex`) aparecem como **HTML
  Template** na barra de status. O EEx e o HEEx colorem o Elixir que contêm como
  Elixir: `<%= %>` e, no HEEx, `{@assigns}` e atributos como
  `:if={…}`, com tags `<.component>`.
- Arquivos Handlebars (`.hbs`, `.handlebars`) aparecem como **Handlebars**.

Os dois recebem as cores do HTML, o fechamento e a renomeação automáticos de tags, a dobra, a Estrutura,
a verificação ortográfica, os trechos HTML e os comentários `<!-- -->` (uma linha de código de template
recebe o comentário do próprio motor; veja
[Comentários e indentação](#comments-and-indentation)). O servidor de linguagem
HTML lê um HTML Template com as tags de template apagadas, de modo que o
HTML em volta delas recebe autocompletar, documentação ao passar o ponteiro, pares de tags e o esboço, e a
sintaxe de template nunca é apontada como erro. Templates não são formatados
(veja [HTML Templates no servidor](/docs/html-language-server#html-templates)).
Arquivos Handlebars recebem o autocompletar, a documentação ao passar o ponteiro e a formatação do servidor como
estão. Um template com o nome do arquivo que ele gera,
como `nginx.conf.j2`, `config.yml.erb` ou `theme.css.liquid`, abre na linguagem desse
arquivo, para que um template do Ansible ou do Chef não seja chamado de HTML.
`page.html.erb` continua sendo um HTML Template. Para escolher a linguagem você mesmo, clique na
linguagem na barra de status (veja [Linguagens](/docs/languages#when-the-file-name-says-nothing)).

## Editar tags

- **Fechamento automático.** Digitar o `>` que termina uma tag de abertura insere a tag de fechamento
  depois do cursor: `<section>` dá `<section>|</section>`. Elementos vazios
  como `<br>`, `<img>` e `<input>` não recebem nenhuma.
- **Digitar a tag de fechamento mesmo assim.** Se você digitar `</section>` por hábito, a `/`
  se junta à tag de fechamento que já está lá e o resto passa por cima dela, então você
  não fica com uma segunda. Só a tag de fechamento do elemento que você está fechando é
  aproveitada: digitar `</b>` dentro de `<p>Hello <b>world|</p>` escreve `</b>` antes do
  `</p>`. Os nomes de tag correspondem em maiúsculas ou minúsculas. Nenhuma lista de autocompletar aparece enquanto você
  digita por cima.
- **Renomeação automática.** Editar o nome de uma tag de abertura renomeia a tag de fechamento, e
  vice-versa. Onde o servidor de linguagem sabe quais tags formam pares (o
  servidor HTML, o lemminx para XML, o servidor TypeScript para tags JSX e TSX,
  incluindo fragmentos, e o servidor Astro), o Editora pergunta a ele assim que o cursor
  para em um nome de tag, e segue a resposta. Digitar um espaço ou qualquer outra coisa
  que não pode fazer parte de um nome encerra o pareamento, então `<div class` não
  renomeia a tag de fechamento. Um único Desfazer desfaz uma tecla e o par renomeado
  juntos.
- **Aspas dos atributos.** Em uma tag de abertura, digitar `=` logo depois de um nome de
  atributo insere as aspas escolhidas em **Aspas depois de um = digitado ou completado**
  (Configurações → Editor → Edição, ao lado de **Fecho automático de etiquetas HTML/XML**), com o
  cursor dentro: `<a class=` dá `<a class="|">` com *Aspas duplas* (o
  padrão), ou `<a class='|'>` com *Aspas simples*; *Sem aspas* deixa o `=`
  como está. A mesma escolha vale para um atributo escolhido no autocompletar do
  servidor de linguagem, e pode ser alterada com os servidores de linguagem desligados.
  - Os bindings do Angular contam como nomes de atributo: `=` depois de `(click)`, `[value]`,
    `[(ngModel)]` ou `*ngIf` também traz as aspas, como em
    `<button (click)="|">`.
  - Se em seguida você mesmo digitar a mesma aspa, ela é tomada como a aspa de abertura,
    então digitar `class="x"` continua dando `class="x"`.
  - Digitar a outra aspa substitui o par, então digitar `class='x'` dá
    `class='x'` mesmo com aspas duplas escolhidas.
  - Um espaço ou um `>` digitado enquanto o par ainda está vazio remove o par,
    então digitar `a=>` dá `a=>`.
  - Nenhuma aspa é acrescentada dentro de tags de template (`{% %}`, `{{ }}`, `<% %>`), nem
    no código de um `<script>`, mesmo longo.

  Isso faz parte do fechamento automático, em páginas HTML e templates, não em XML.

O fechamento e a renomeação automáticos vêm ativados. Desative-os com **Fecho automático de etiquetas
HTML/XML** e **Renomear automaticamente a etiqueta HTML/XML emparelhada** em Configurações → Editor →
Edição, ou com *Exibir: Alternar fecho automático de etiquetas* (`view.toggleAutoCloseTags`)
e *Exibir: Alternar renomeação automática de etiquetas* (`view.toggleAutoRenameTag`).

## Comentários e indentação

**Editar: Alternar comentário** (`edit.toggleComment`; `M-;` no mapa de teclas do Emacs,
Ctrl+/ nos outros, ⌘/ no macOS) usa a sintaxe do lugar onde está a seleção:

- `<!-- -->` na marcação,
- `/* */` dentro de um `<style>`,
- `//` dentro de um `<script>`.

Em uma linha que também contém as tags, como `<script>init()</script>`, só
o código é comentado, com `/* */`. Uma seleção que vai da marcação para dentro de
um script ou um style é recusada, e a barra de status diz *A seleção vai do HTML para um script, um estilo ou um bloco PHP: comente cada parte separadamente*. O
conteúdo de `<script type="text/x-template">` conta como marcação.

**Em um template**, uma linha que contém código de template (`{% %}`, `{{ }}`, `{# #}`,
`<% %>`) é comentada na sintaxe do próprio motor, porque um comentário HTML não
detém um motor de templates: `<!-- {% include "x" %} -->` continua incluindo, e
`<!-- <% deleteAll() %> -->` continua rodando.

| Motor | Arquivos | Comentário |
| --- | --- | --- |
| Jinja, Twig, Nunjucks | `.jinja`, `.jinja2`, `.j2`, `.twig`, `.njk` | `{# … #}` |
| Liquid | `.liquid` | `{% comment %} … {% endcomment %}` |
| ERB, EJS | `.erb`, `.ejs` | cada tag vira uma tag de comentário: `<%= x %>` dá `<%#= x %>` |
| Handlebars | `.hbs`, `.handlebars` | `{{!-- … --}}` |
| Mustache | `.mustache` | `<!-- … -->`, com cada tag como tag de comentário: `{{x}}` dá `{{!x}}` |

O Mustache não tem comentário de bloco: o seu `{{! }}` termina no primeiro `}}`, então uma
linha comentada terminaria antes da hora. Em vez disso, cada tag da linha vira uma tag de comentário
(`{{{x}}}` dá `{{!{x}}`, e um comentário `{{! c}}` dá `{{!! c}}`),
e a linha é envolvida em `<!-- -->`. Descomentar desfaz as duas coisas.

No ERB e no EJS, uma tag que já é um comentário (`<%# note %>`) recebe um segundo
`#` quando você comenta o bloco em que ela está, e descomentar tira um `#` de
cada tag, então comentar e descomentar um bloco devolve os seus próprios
comentários `<%# … %>`.

Uma página `.html` é julgada pelo que ela usa:

- `<% %>` é ERB.
- `{%` ou `{#` é Liquid em uma página com front matter ou dentro de `_includes/` ou
  `_layouts/` (Jekyll). Senão é Django ou Jinja, e cada linha recebe o seu
  próprio `{# #}`, já que o comentário do Django ocupa uma única linha.
- Blocos Handlebars (`{{#each}}`, `{{/if}}`) recebem `{{!-- --}}`.
- Ações de template Go (`{{ if }}`, `{{ range }}` do Hugo) recebem `{{/* */}}`.
- Uma página só com `{{ value }}` do Angular ou do Vue mantém `<!-- -->`.

Linhas sem código de template mantêm `<!-- -->`, e um comentário que ficaria aninhado é
recusado.

**Em um arquivo PHP**, a parte HTML é comentada com `<!-- -->`, e o código de uma
linha que abre um bloco PHP é comentado dentro dele: `<?php echo 1; ?>` dá
`<?php /* echo 1; */ ?>`. Uma seleção que começa em uma linha só com `<?php`
comenta as linhas de código abaixo dela. Em uma linha só com `<?php`, ou com um echo `<?=`,
a barra de status diz *Esta linha abre um bloco PHP: comente o código depois da abertura, ou selecione as linhas abaixo dela*.

**Enter** depois de uma tag de abertura indenta a linha seguinte. Dentro de um `<script>` ou
`<style>`, o Enter segue as regras de chaves: indenta depois de `{`, e uma
`}` digitada se alinha com a sua abertura. Enter entre `<style>` e `</style>` (ou
`<script>` e `</script>`) abre uma linha indentada e põe a tag de fechamento em uma
linha própria abaixo.

**Tab** no espaço inicial de uma linha a reindenta:

- Em um `<script>` ou `<style>` embutido, o Tab segue as chaves do código
  ali. A primeira linha de código fica um nível para dentro da tag de abertura, e
  `</script>` se alinha com `<script>`.
- Em uma linha dentro de `<pre>` ou `<textarea>` (ou `<listing>`, `<xmp>`,
  `<plaintext>`), o Tab mantém o espaço em branco da linha e move o cursor para o
  fim da indentação. Em uma linha em branco, ou com o cursor no meio da linha, ele insere
  um nível de indentação.

Essas linhas nunca são enviadas ao servidor de linguagem para reindentar, então o código e
o texto pré-formatado não são empurrados para a indentação da marcação.

O Enter e o Tab encontram o `<script>` ou o `<style>` em que estão como um navegador
faz, lendo para trás até 100.000 caracteres: um script embutido longo mantém as
regras de chaves até o fim, e uma string em um script que contém `'<style>'`
ou `'<pre>'` não o encerra, já que só `</script>` o encerra.

## Dobra e Estrutura

Elementos que ocupam várias linhas podem ser dobrados. Sem o servidor de linguagem, o Editora
os dobra sozinho: os nomes de tag correspondem em maiúsculas ou minúsculas (`<DIV>`…`</div>`), elementos
vazios não abrem nada, e o conteúdo de `<script>` e `<style>` é ignorado,
então um script com `a < b` não estraga as dobras abaixo dele. Com o servidor
rodando, são usados os intervalos de dobra dele (veja
[Dobra e seleção](/docs/lsp-editing#folding-and-selection)).

**Estrutura** mostra o esboço da página:

- **Com o servidor**, a Estrutura, **Estrutura: Ir para…** e a trilha de navegação listam
  todos os elementos, incluindo irmãos repetidos (cada link de um `<nav>`, um segundo
  `<script>`), e as funções de cada script embutido.
- **Sem ele**, o Editora rotula os elementos como o servidor faz
  (`header#hero.card`, a tag, depois o `#id`, depois a `.class`) e lista os elementos que
  ocupam várias linhas, mais os títulos de uma linha (`<h1>` a `<h6>`) e os elementos
  com um `id`. Tags de fechamento omitidas, elementos vazios e conteúdo de script são tratados.
  O **Limite de elementos da Estrutura** do servidor XML (veja
  [Configurações de XML](/docs/xml#xml-settings), 5.000 por padrão) limita quantos são
  listados.

![widget.html com a janela de ferramentas Estrutura aberta e sem servidor de linguagem: html, head, body, main.widget, h1, p#count.count e div.buttons, cada um com a sua linha](/screenshots/docs/html-structure.png "Estrutura sem o servidor de linguagem: elementos rotulados com a tag, depois o #id, depois a .class.")

## Verificação ortográfica

Em uma página HTML é verificado o texto que os visitantes leem, e os comentários. Tags e
nomes de atributo não são, e a maioria dos valores de atributo também não. Os valores
que os visitantes leem são verificados: `alt`, `title`, `placeholder`, `aria-label` e
`aria-description`. O conteúdo de `<script>`, `<style>`, `<pre>`, `<code>`,
`<kbd>`, `<samp>` e `<var>` é ignorado, enquanto o resto de uma linha que contém
um `<script>` embutido continua sendo verificado. Uma tag mencionada dentro de um comentário não
desliga a verificação, e o nome dela não é verificado como palavra. Expressões e tags de
template (`{{ … }}`, `{% … %}`, `<% … %>`) são ignoradas onde quer que
estejam, inclusive em valores de `title` e `alt`; comentários de template (`{# #}`,
`<%# %>`) são verificados como texto. Veja
[Verificação ortográfica](/docs/languages#spell-checking).

## Trechos e novos arquivos

Os trechos cobrem os elementos pelo nome, com as formas `div.` e `div#`, `!` e
`html5` para uma página inteira, e trechos de CSS e JavaScript dentro de `<style>` e
`<script>`; veja [Trechos HTML](/docs/snippets-templates#html-snippets).

**Novo arquivo a partir de modelo** (`template.new`) tem **HTML Page** (uma página HTML5
mínima) e **HTML Page + CSS** (a página e uma folha de estilos que ela vincula), ambas
com `<!DOCTYPE html>`, `UTF-8` e a meta viewport. **Arquivo: Novo arquivo de
tipo…** (`file.newFileOfType`) → **HTML** cria o mesmo tipo de página.

## Emmet

Tab depois de uma abreviatura [Emmet](https://emmet.io) a expande, em arquivos HTML
e em HTML Templates:

| Você digita | Você obtém |
| --- | --- |
| `ul>li.item$*3` | uma lista de três itens, com as classes `item1` a `item3` |
| `nav>a{Home}+a{About}` | um nav com dois links |
| `.card>h2+p` | uma `div` de classe `card` com um título e um parágrafo |
| `table>tr*2>td*3` | uma tabela de duas linhas e três colunas |
| `form>label+input[type=email name=email]` | um formulário com um campo rotulado |

A sintaxe é a do Emmet: um nome de elemento (sem nenhum dá `div`, ou o que o pai
implica: `li` em uma lista, `td` em uma linha), `#id`, `.class`, `[attr=value]` e
`{text}`; `>` entra, `+` acrescenta um irmão, `^` sobe um nível, `*N` repete e
`(…)` agrupa. `$` numera um elemento repetido (`$$` o completa com zeros, `$@3` começa em 3,
`$@-` conta para trás). Atributos e elementos vazios são paradas de tabulação: o Tab passa
por eles, como em um trecho. O texto entre chaves pode conter espaços.

O Tab só expande o que é claramente uma abreviatura: uma que usa um operador, ou
que nomeia um único elemento HTML. Uma palavra simples como `hello`, `file.txt` ou
`self-contained` fica como foi digitada, assim como qualquer coisa em um `<script>`, um
`<style>`, dentro de uma tag ou dentro de uma tag de template (`{{ … }}`, `{% … %}`). Quando o
gatilho de um trecho termina uma abreviatura (`ul>li`), a abreviatura inteira
é expandida; um gatilho digitado sozinho (`a`) continua sendo o trecho. **Emmet: Expandir abreviatura** (`emmet.expandAbbreviation`)
expande qualquer abreviatura, incluindo um elemento personalizado como `my-card`. **Expandir
abreviaturas Emmet com Tab em HTML** em Configurações → Trechos desliga a
expansão com Tab.

## Seguir links

**Ir para a definição** (`lsp.gotoDefinition`: `M-.` no mapa de teclas do Emacs, F12 nos
mapas de teclas do VS Code, CUA e Sublime, Ctrl+B no do IntelliJ) ou **Ctrl/Cmd-clique**
em um atributo `href`, `src`, `poster`, `action` ou semelhante abre o arquivo que ele
nomeia. Isso funciona com ou sem o servidor de linguagem HTML, e com o LSP desligado.

O Editora resolve o link sozinho primeiro, como um navegador faz, e só pergunta ao
servidor de linguagem quando isso não aponta para nada no disco:

- O `<base href>` da página é seguido, uma `?query` é descartada, `%20`, `%23` e
  outros escapes são decodificados. Assim, um `style.css?v=3` com cache-busting, uma página que
  usa `<base href>` e um arquivo chamado `C#notes.html` (vinculado como
  `C%23notes.html`) abrem o seu arquivo, também com o servidor HTML rodando.
- Um link relativo à raiz (`/css/site.css`) parte da raiz que o
  [servidor de linguagem HTML](/docs/html-language-server) tem para a página, haja ou
  não um servidor rodando: o projeto, para uma página dentro dele. Para uma página fora
  do projeto, é a pasta mais próxima, da própria pasta da página para cima, com um
  `package.json` ou um `.git` (um na sua pasta pessoal ou acima dela não
  conta), senão o próprio site da página, a pasta que contém o `index.html` mais alto,
  como a [visualização em tempo real de HTML](/docs/html-live-preview#what-is-served) o encontra. A
  [verificação da marcação](#markup-checks) usa a mesma raiz.
- Um link com um `#fragment` abre o arquivo no elemento cujo `id` (ou
  `<a name>`) corresponde. Um link que é só `#top` se move dentro da página. Um fragmento
  que não nomeia nenhum elemento diz *Nenhum elemento tem o id "top"*.
- Um link para uma pasta abre o `index.html` dela. Uma pasta sem ele diz
  *pages/ é uma pasta sem index.html*.
- Um endereço web pergunta **Abrir https://… no navegador?** com **Abrir**, toda
  vez, e depois abre no seu navegador.
- Um link para um arquivo que não existe diz *Arquivo não encontrado: missing.html*.
  `mailto:`, `javascript:` e valores de template (`{{ url }}`) dizem *Nada para
  abrir em …*.

## Verificação da marcação

O Editora verifica sozinho a marcação de uma página HTML e marca três coisas como
avisos:

- um elemento que nunca é fechado: *O elemento \<div\> não é fechado*;
- uma tag de fechamento que não fecha nada: *A tag de fechamento \</span\> não fecha nenhum elemento aberto*;
- um link para um arquivo local que não existe: *Arquivo não encontrado: missing.html*.

Elementos cuja tag de fechamento é opcional (`<li>`, `<p>`, `<td>`, `<option>` e os
outros que o HTML permite), elementos vazios, comentários e o conteúdo de `<script>` e
`<style>` nunca contam. Como em um navegador, `/>` só fecha um elemento vazio ou um
elemento dentro de `<svg>` ou `<math>`: `<div/>` e `<x-icon/>` abrem o seu elemento,
e um `<a href=/about/>` minificado é uma tag de abertura comum.

**Templates Angular** são compilados pelo Angular, que fecha qualquer elemento com
`/>`, então `<app-header />` fica fechado ali. Uma página conta como template Angular
quando é um arquivo `*.component.html`, quando há um `angular.json` em uma pasta
acima dela (até a raiz do projeto), ou quando usa sintaxe do Angular (`@if (…) {`,
`@for`, `@switch`, `@defer`, `*ngIf=`, `[value]="…"`, `(click)="…"`) fora do
código que ela só exibe. Uma página HTML simples continua apontando `<my-el />` como não fechado.

A verificação de arquivos inexistentes só olha para links cuja última parte tem extensão, então
rotas como `/about` e `docs/` não são marcadas, e ignora endereços web, os
`action`s de formulários e `<base>`. Ela só roda para páginas desta máquina. Um link não é
apontado quando o arquivo existe para a ferramenta de build do site:

- um link relativo à raiz (ou qualquer link sob um `<base href>` relativo à raiz) nomeia
  um arquivo na pasta `public/` ou `static/` do projeto (Vite, Create React
  App, Angular, SvelteKit, Hugo); sem um projeto, contam essas pastas ao lado da
  página;
- um link relativo à página nomeia um arquivo no mesmo caminho sob `public/` ou
  `static/`, em um projeto cuja raiz tem um arquivo de ferramenta de build: `package.json`,
  `angular.json`, `vite.config.*`, `svelte.config.*`, `hugo.toml` (`.yaml`,
  `.json`) ou `config.toml`. Em um site estático simples, sem nenhum deles, um
  link relativo à página cujo arquivo só existe sob `public/` é apontado como
  inexistente, já que nada o servirá dali;
- `assets/` não é uma dessas pastas (o Angular serve `src/assets` em
  `/assets/`, e o Hugo compila o seu `assets/` em vez de publicá-lo): um link
  para `img/logo.png` cujo arquivo só está em `assets/img/logo.png` é apontado como
  inexistente;
- em um template Angular, um link relativo à página nomeia um arquivo na pasta de código-fonte do app
  (a pasta mais próxima acima que contém um `index.html`, normalmente `src/`) ou
  em `public/` ou `static/` do projeto, então o `assets/logo.svg` de um componente
  é encontrado em `src/assets/`;
- o link contém um marcador de build como `%PUBLIC_URL%`;
- um `.css` inexistente tem uma fonte `.scss`, `.sass` ou `.less` com o mesmo nome
  na mesma pasta (o Jekyll gera `assets/css/style.css` a partir de uma).

Um link relativo à raiz parte da mesma raiz que
[Ir para a definição](#following-links), também para uma página fora do projeto.

As marcações acompanham o disco: criar, excluir ou renomear um arquivo vinculado as atualiza
sem nenhuma edição na página.

**Páginas de template.** Uma página `.html` que usa sintaxe de template (Django, Jinja,
Jekyll, Hugo, Handlebars, ERB: `{% %}`, `{# #}`, `<% %>`, `{{#each}}`,
`{{ if }}`…) não é verificada quanto a elementos não fechados e tags de fechamento sobrando, já que
as tags dela estão divididas entre arquivos; os links dela continuam sendo. O mesmo vale para uma página
em uma pasta de templates (`templates/`, `_includes/`, `_layouts/`, `layouts/`,
`partials/`, `_partials/` ou `includes/`) entre a raiz do projeto e a
página. Uma página que só tem `{{ value }}` do Angular ou do Vue é verificada normalmente.
A sintaxe de template só conta na própria marcação da página, não no código que ela exibe ou
guarda como dados: uma página que exibe `{% if %}` em um `<pre>` ou `<code>` (ou em um
`<textarea>`, comentário, `<style>` ou `<script>`), ou que guarda um template
Underscore em um `<script type="text/template">`, continua sendo verificada quanto a elementos não
fechados, e continua sendo formatada.

Com o servidor de linguagem HTML, esses avisos se juntam aos diagnósticos do próprio servidor
na janela Problemas e no contador de problemas, com `editora` como
origem. Sem ele, aparecem como sublinhados ondulados na página, com a mensagem
ao passar o ponteiro, mas não na janela Problemas.

A verificação se aplica a arquivos `.html` e `.htm`, não a `.xhtml` nem a templates. Ela
vem ativada; desative-a com **Verificação da marcação HTML** em Configurações →
Editor → Edição.

## Arquivo relacionado

**Ir: Arquivo relacionado** (`nav.relatedFile`) a partir de uma página oferece as folhas de estilos e
os scripts que ela carrega (`<link href>`, `<script src>`) primeiro, os que existem.
A partir de um arquivo `.css`, `.js` ou `.mjs`, oferece as páginas do projeto que o carregam.
Esse sentido lê as páginas indexadas do projeto, então precisa do
[índice de símbolos](/docs/code-navigation#go-to-symbol-in-project). Veja
[Ir para o arquivo relacionado](/docs/code-navigation#go-to-related-file).

## Formatação

**Formatar documento** (`lsp.formatDocument`: `C-c l f` no mapa de teclas do Emacs,
Shift+Alt+F nos mapas de teclas do VS Code, CUA e Sublime, Ctrl+Alt+L no do IntelliJ)
formata um arquivo HTML com ou sem o servidor de linguagem.

**Com o servidor**, é usado o formatador dele, com as configurações do
[cartão HTML](/docs/html-language-server#settings--lsp--html):

- O conteúdo de `<pre>`, `<code>` e `<textarea>` fica exatamente como foi escrito,
  então exemplos de código e o valor padrão de um textarea mantêm os seus espaços. O código de `<script>`
  nunca é reorganizado como HTML; é formatado como JavaScript.
- O próprio Editora, e não o servidor, cuida da quebra de linha final: o arquivo
  termina com uma quando o `insert_final_newline` do EditorConfig dele assim diz, senão quando
  o objeto `html` do projeto define `format.endWithNewline`, senão quando ele tinha uma
  antes. Assim, nenhuma linha em branco aparece antes de cada `</style>`, e formatar uma
  página que já está formatada diz *Já está formatado* e não deixa nenhuma etapa de
  desfazer, também com `insert_final_newline = true`.
- O código em um `<script>` recebe o espaçamento de JavaScript do VS Code
  (`function f() { return 1 }`), e um `<style>`, a formatação de CSS do VS Code.
- Linhas longas quebram no `max_line_length` do EditorConfig do arquivo (nunca, para
  `off`), senão em **Quebrar linhas na coluna** (120 por padrão).
- A indentação é a do próprio arquivo: `indent_style` e
  `indent_size` do EditorConfig, senão o que o arquivo já usa.

**Formatar seleção** formata só as linhas selecionadas. Quando o servidor excede o tempo,
para ou recusa, a barra de status diz *Falha ao formatar: …* com o motivo,
em vez de *Já está formatado*.

**Sem o servidor** (LSP desligado, ou nenhum servidor HTML rodando), o formatador do próprio
Editora põe um elemento de bloco por linha e indenta pelo aninhamento, na
unidade de indentação do arquivo.

- Só os elementos de bloco recebem uma linha própria. Todo o resto fica na
  linha de texto em que está: `<select>`, `<textarea>`, `<svg>`, `<video>`, elementos
  personalizados, e um comentário dentro de uma palavra (`foo<!-- x -->bar`), de modo que a formatação não acrescenta
  espaços à página renderizada.
- O conteúdo de `<pre>` e `<textarea>` é mantido exatamente. O código em um
  `<style>`, ou em um `<script>` JavaScript ou JSON, mantém as suas indentações
  relativas e se move com a tag de abertura, um nível para dentro dela, e uma tag de fechamento em
  linha própria se alinha com a tag de abertura. Quando uma string no código ocupa várias
  linhas, só a tag de fechamento se move.
- Qualquer outro script, como um `<script type="text/x-template">` com um
  template Vue ou Underscore, é mantido exatamente como foi escrito.
- Em uma página que usa o fluxo de controle do Angular, as linhas de um bloco `@if`, `@for`,
  `@switch`, `@case` ou `@defer` (e depois de um `} @else {`) são indentadas
  um nível para dentro dele, e a `}` que o encerra se alinha com o seu `@`.
- As suas quebras de linha em volta do texto são mantidas, e até uma linha em branco seguida.

Ele diz *Formatado com o formatador HTML integrado*. Quando uma tag, um comentário,
um script ou um `<pre>` fica aberto, diz *Não formatado: uma tag, um comentário, um script
ou um \<pre\> ficou aberto* e não altera nada.

**Páginas de template não são formatadas**, com ou sem o servidor: uma página `.html`
que usa sintaxe de template (Django, Jinja, Hugo, Handlebars, ERB: `{% %}`,
`<% %>`, `{{#each}}`, `{{ if }}`…) na própria marcação, como na
[verificação da marcação](#markup-checks), fica como está com *Não formatado: esta página
usa sintaxe de template*, já que um formatador estragaria as tags dela. Em um arquivo HTML
Template (Jinja, Twig, ERB…), que nenhum servidor lê, Formatar documento diz
*Nenhum formatador disponível para este arquivo*, com o LSP ligado ou desligado. Arquivos Handlebars
(`.hbs`) continuam sendo formatados com o servidor.

## Mais sobre HTML

- [Servidor de linguagem HTML](/docs/html-language-server): instalar o servidor de linguagem HTML, o autocompletar, a documentação ao passar o ponteiro e as verificações que ele acrescenta, o seletor de cores, as configurações dele e o que ele não faz.
- [Visualização em tempo real de HTML](/docs/html-live-preview): abra uma página HTML no seu navegador a partir do servidor local do Editora e faça-a recarregar enquanto você digita, para arquivos locais, criptografados e remotos.

---
title: Navegação no código
description: "O índice de símbolos do projeto, o deslocamento fixo, Espiar definição, abas de visualização, arquivos relacionados e saltos sem perder o seu lugar."
source: edbc2620efc9
---

Esta página trata de duas partes de se mover pelo código. O **alcance** é se a
coisa pode ser encontrada, o que fica a cargo do índice de símbolos, que não
precisa de servidor. O **fluxo** é se você consegue saltar sem perder o seu
lugar, o que fica a cargo dos comandos de espiar, de visualização e de arquivo
relacionado.

Para seletores, busca e pesquisa no projeto inteiro, veja
[Navegação e pesquisa](/docs/navigation).

## Ir para símbolo do projeto

**Ir para símbolo do projeto** (`index.gotoSymbol`) encontra uma classe, um
método ou uma função em qualquer lugar do projeto **sem nenhum servidor de
linguagem instalado**. O Editora traz o seu próprio leitor de declarações, então
o comando funciona já na primeira execução e em toda linguagem que tem gramática
mas não tem servidor. Um projeto em uma [pasta remota](/docs/remote) não tem símbolos.

![O seletor Ir para símbolo do projeto listando classes e métodos cujos nomes correspondem a Keymap, cada um com o seu arquivo e linha](/screenshots/features/code-navigation.png "Ir para símbolo do projeto, sem nenhum servidor de linguagem em execução.")

Ele cobre Java, Kotlin, Groovy, Scala, Clojure, C#, Python, JavaScript, JSX,
TypeScript, TSX, Go, Dart, Rust, C, C++, Ruby, Elixir, PHP, shell e Lua. Ele
registra
os tipos de símbolo que um padrão consegue identificar com segurança: tipo,
interface, enum, método, função, campo, variável e módulo. O LSP tem vinte e
seis tipos, e a maioria deles precisa de resolução de tipos de verdade para ser
distinguida.

Em Clojure ele registra o namespace e as definições escritas na primeira
coluna (`def`, `defonce`, `defn`, `defn-`, `defmacro`, `defmulti`, `deftest`,
`defprotocol`, `definterface`, `defrecord`, `deftype`), então uma forma dentro de
um bloco `(comment …)` fica de fora. Em Groovy, `task foo(…)` e as outras chamadas
de um build do Gradle não são tomadas por métodos.

Em scripts de shell ele registra funções em todas as formas comuns (`name()`,
`function name`, `name ()` com a chave na linha seguinte), incluindo nomes
como `mylib::helper`, `lib.fn` e `my-fn`. Ele também registra variáveis de
nível de script declaradas no início de uma linha com `readonly`, `declare`,
`typeset` ou `export NAME=`. As variáveis `local` de uma função e as atribuições
simples `x=1` ficam de fora. O texto dentro de um here-document ou de uma string
entre aspas que ocupa várias linhas é ignorado, então um script gerado ou uma
mensagem de uso não acrescenta nada. Um script sem extensão, como `bin/release`,
é indexado pela sua linha `#!`.

Em Python ele registra classes, funções e métodos (`async def` também),
constantes escritas em maiúsculas no início de uma linha (`MAX_SIZE = 10`) e
aliases de tipo (`type Vector = list[float]`, `Json: TypeAlias = dict[str, object]`).
Um método mostra a classe sob a qual está indentado, incluindo classes aninhadas,
então `Point.norm` e o `norm` de outra classe são distinguidos. Um `def` ou
`class` dentro de uma string ou docstring é ignorado.

O mesmo índice sustenta as metades de arquivos e de símbolos de
[Pesquisar em todos os lugares](/docs/navigation#search-everywhere),
[Ir para arquivo relacionado](#go-to-related-file) e
[Ir para a definição sem servidor de linguagem](#go-to-definition-without-a-language-server).

### Ele é construído sob demanda

O índice **não** é construído quando um projeto é aberto, porque percorrer todos
os arquivos é trabalho desperdiçado se você nunca pedir um símbolo. A primeira
consulta faz a varredura. Ela leva menos de um segundo em um projeto de 650
arquivos e é anunciada na barra de status, para não parecer um travamento. Depois
disso o índice é incremental: salvar um arquivo reanalisa só esse arquivo, a
partir do texto que já está na memória.

Não há um segundo observador do sistema de arquivos; a [árvore do projeto](/docs/workspace)
já executa um, e um arquivo que ela informa como alterado fora do editor é
reanalisado por conta própria. Quando a árvore não consegue dar conta de uma
alteração (muitos arquivos de uma vez, por exemplo), o índice é marcado como
desatualizado e a próxima consulta percorre o projeto de novo. **Reconstruir o
índice de símbolos** (`index.rebuild`) força essa varredura.

Ele respeita o seu `.gitignore` da mesma forma que Localizar em arquivos e a
árvore do projeto, ignora `node_modules` mesmo sem um `.gitignore` (veja
[Localizar em arquivos](/docs/navigation#find-in-files)),
ignora arquivos acima de 2 MB e tem um limite de 20.000 arquivos e 400.000
símbolos, para que não possa crescer sem limite em segundo plano. Com **Excluir
da pesquisa os arquivos e pastas do .gitignore** desligado, `node_modules`
também é percorrido, mas só depois dos arquivos do próprio projeto, então um
`node_modules` grande não consegue encher o índice e deixar o seu código de fora.

### Ele informa a menos de propósito

Quando o leitor não tem certeza, ele não registra nada. Uma declaração que falta
custa a você um recurso à pesquisa, enquanto uma inventada manda você para um
lugar que não existe.

O índice é um **recurso de reserva** para quando nenhum servidor de linguagem
está em execução. Onde um [servidor de linguagem](/docs/lsp) está em execução,
ele é melhor nisso em todos os aspectos, então use ali **LSP: Ir para símbolo no
espaço de trabalho** (`lsp.gotoSymbol`).

Desligue-o em **Configurações → Editor → Edição** ("Índice de símbolos do projeto
(sem servidor de linguagem)") ou com `view.toggleSymbolIndex`. Desativá-lo libera
os símbolos do projeto.

## Ir para a definição sem servidor de linguagem

**LSP: Ir para a definição** (`lsp.gotoDefinition`) pergunta primeiro ao
[servidor de linguagem](/docs/lsp). Quando o LSP está desligado, quando nenhum
servidor cuida do arquivo ou quando o servidor não encontra nada, o próprio
Editora procura o nome sob o cursor: primeiro nas declarações do próprio arquivo,
depois no índice de símbolos do projeto. Uma correspondência salta para lá;
várias abrem o seletor de símbolos. A barra de status diz quando o índice
respondeu, ou que nenhuma declaração foi encontrada.

Isso funciona para as linguagens que o índice lê (veja a lista acima). Em
JavaScript e TypeScript a busca no próprio arquivo segue o escopo: um parâmetro,
uma variável local ou um vínculo de `catch` vai para a sua declaração na função
ou no bloco que o contém, e um nome importado para a sua linha de `import`, em vez
de para um nome de nível superior que por acaso seja igual (veja
[Realce, autocompletar e ortografia](/docs/languages#javascript-and-typescript)). Nas
outras linguagens o comando ainda precisa de um servidor. Ctrl+clique em um nome
também precisa de um servidor em execução.

Em uma página HTML, Ir para a definição e Ctrl/Cmd-clique em um `href` ou `src`
abrem o arquivo que o link indica, no elemento que o seu `#fragment` indica, com
ou sem servidor; veja [Seguir links](/docs/html#following-links).

Segure Ctrl (Cmd no macOS) sobre o código para ver aonde Ctrl/Cmd-clique levaria:
o símbolo sob o mouse fica sublinhado e o ponteiro vira uma mão quando Ir para a
definição consegue levar você a algum lugar a partir dali, ou seja, um símbolo que
o servidor de linguagem resolve, ou o `href` ou `src` de uma página HTML. Clique
para ir até lá; solte a tecla e o sublinhado desaparece. Nada é sublinhado onde um
clique não encontraria nada, nem em um arquivo Markdown (os seus links já têm
estilo de link) ou em um arquivo aberto no modo de arquivo grande.

## Deslocamento fixo

O **deslocamento fixo** fixa os cabeçalhos dos escopos que envolvem o código
acima da área visível, então, no fundo de um método longo, você ainda vê a
classe, o método e o bloco a que ele pertence. Clicar em uma linha fixada salta
para esse cabeçalho. Os cabeçalhos são os blocos que se dobram, então em Python
eles vêm da indentação e não precisam de servidor de linguagem.

Duas regras fazem com que ele não atrapalhe:

- **Um cabeçalho que já está na tela não é fixado.** Fixá-lo cobriria a linha
  real com uma cópia de si mesma.
- **Quando a cadeia é mais funda que o limite (5 linhas), as entradas *mais
  externas* são mantidas.** O escopo mais interno é o que você consegue deduzir
  do código à sua frente; o tipo de nível de arquivo é o que está fora da tela
  há mais tempo.

As linhas são reconstruídas a partir do realce que o editor já aplicou, então
correspondem ao que está na tela e não custam nenhuma tokenização extra. Um
cabeçalho fixado começa na mesma coluna do código, depois da medianiz, então fica
alinhado com as linhas abaixo dele. Ele vem ligado por padrão, e desligado no
[modo de arquivo grande](/docs/troubleshooting#performance) junto com o resto do
trabalho por área visível. Alterne-o em **Configurações → Editor → Exibição** ou
com `view.toggleStickyScroll`.

## Espiar definição

**LSP: Espiar definição** (`lsp.peekDefinition`) mostra uma definição *sobre*
o editor e deixa o seu lugar, a posição de rolagem e o número de abas como
estavam.

Muitas vezes tudo o que você precisa de uma definição é a sua assinatura e
algumas linhas do corpo, e isso não vale sair do seu lugar. A janela mostra
algumas linhas de contexto e uma dúzia da definição, com realce de sintaxe.
**Enter** faz o salto de verdade e **Esc** fecha a janela.

Um alvo de biblioteca sem arquivo para ler passa para o ir-para-definição
completo, em vez de informar uma falha.

Precisa de um [servidor de linguagem](/docs/lsp) para o arquivo.

![Uma janela de espiar sobre Main.java mostrando o método checkout de Shelf.java na linha 39, com a linha da definição realçada entre as linhas ao redor e "Enter para abrir · Esc para fechar" embaixo](/screenshots/docs/peek-definition.png "Espiar definição numa chamada a checkout: o corpo do método, lido sem sair de Main.java.")

## Ir para a definição em uma divisão

**LSP: Ir para a definição em uma divisão** (`lsp.gotoDefinitionInSplit`) coloca a
definição em um novo [grupo de editores](/docs/workspace-layout#editor-groups-two-files-at-once) e deixa a
origem onde estava, então a chamada e a coisa chamada ficam juntas na tela.

Uma definição no *mesmo arquivo* salta sem dividir: só há uma aba, então a
divisão a moveria e deixaria vazio o grupo de onde ela veio.

## Abas de visualização

Navegar usa uma única aba, não importa quantos arquivos você olhe de relance.
Percorrer um seletor com as setas, ou seguir uma definição para ver o que algo é,
reaproveita um único espaço cujo título fica em **itálico** para mostrar que ele
ainda não é permanente, a mesma ideia do marcador de não salvo.

Ela se torna uma aba permanente quando você se compromete com ela:

- **editar o arquivo** a promove, e
- **abri-lo explicitamente** (pelo localizador de arquivos, pela árvore do
  projeto, por qualquer lugar que não seja uma olhada) a promove.

Um arquivo que já está aberto **nunca é rebaixado** para esse espaço. Você o abriu
de propósito, e no espaço ele seria substituído na próxima vez que você olhasse
outra coisa. Um arquivo com alterações não salvas também nunca é reaproveitado.

## Ir para arquivo relacionado

**Ir: Arquivo relacionado** (`nav.relatedFile`) junta um arquivo à sua
contraparte: um teste e a classe que ele testa, um cabeçalho e a sua
implementação, um componente e a sua folha de estilos. Funciona nos dois
sentidos, e a partir de um teste a classe testada é oferecida primeiro. Ele fica
no menu **Navegar**, em `C-c S-t` no mapa de teclas do Emacs e em Ctrl+Shift+T no
mapa de teclas do IntelliJ.

| De | Oferece |
| --- | --- |
| `Foo.java` | `FooTest.java`, `FooTests.java`, `FooSpec.java`, `FooIT.java` |
| `FooTest.java` | `Foo.java` |
| `test_foo.py` | `foo.py` |
| `foo.c` | `foo.h` |
| `foo.cpp` | `foo.hpp`, `foo.hxx`, `foo.h` |
| `util.ts` | `util.d.ts`, `util.js` |
| `util.d.ts` | `util.ts`, `util.js` |
| `util.mts`, `util.cts` | `util.d.mts` e `util.mjs`, `util.d.cts` e `util.cjs` |
| `Button.tsx` | `Button.jsx`, `Button.css`, `Button.scss` |
| `Button.jsx` | `Button.tsx`, `Button.css`, `Button.scss` |
| `app.js` | `app.ts`, `app.d.ts`, `app.css`, `app.scss`, `app.html` |
| `index.html` | as folhas de estilos e os scripts que ela carrega (`<link href>`, `<script src>`) |
| `site.css`, `main.js`, `main.mjs` | as páginas do projeto que o carregam, primeiro |
| `x_test.go`, `x.test.ts`, `x.spec.ts` | `x.go`, `x.ts` |

As duas linhas de páginas web vêm dos links das páginas, e não dos nomes. A
partir de uma folha de estilos ou de um script, o Editora lê até 500 das páginas
indexadas do projeto para encontrar as que o carregam, então esse sentido precisa
do [índice de símbolos](#go-to-symbol-in-project).

Isso são convenções, então o Editora propõe nomes candidatos em ordem de
preferência e oferece só os que **existem**. Uma convenção que não vale no seu
projeto não custa nada, e é por isso que a lista pode ser generosa. Uma
contraparte raramente fica ao lado do seu par (um teste mora em `src/test`, um
cabeçalho em `include`), então a pasta irmã é só o primeiro lugar procurado;
o [índice de símbolos](#go-to-symbol-in-project) conhece todos os arquivos do
projeto e encontra o resto.

Uma correspondência abre. Várias oferecem um seletor, já que `Foo.css` e
`Foo.scss` podem existir ao mesmo tempo e só você sabe qual era a pretendida.

Para uma classe Java em `src/main/java` sem teste, é oferecido um: o Editora
pergunta se deve criar um teste JUnit 5 no mesmo pacote em `src/test/java`, a
pasta onde o Maven e o Gradle procuram, e o abre.

## Manter o seu lugar

Um salto (Ir para a definição, um clique em Estrutura, um resultado de
pesquisa) rola para o lado até a coluna do alvo, além de até a sua linha, então a
linha nunca é mostrada com o início cortado e um alvo bem adiante em uma linha
longa fica na tela.

Três coisas funcionam juntas aqui, e cada uma está documentada onde vive:

- [**Voltar e avançar**](/docs/navigation#back-and-forward) percorre a lista de
  saltos.
- [**Locais recentes**](/docs/navigation#recent-locations) lista o percurso da
  sessão com a linha em que você estava, e mostra uma prévia enquanto você o
  percorre com as setas.
- [**Marcadores**](/docs/bookmarks-notes) marcam lugares aos quais você quer
  voltar de propósito, e um **mnemônico** transforma um deles em um único atalho.

Todo mapa de teclas associa Voltar e Avançar; os marcadores têm atalhos padrão
só no mapa de teclas do Emacs. Espiar definição está associado no
[mapa de teclas do IntelliJ](/docs/keymaps#java-chords) (`Ctrl+Shift+I`) e no mapa
de teclas do VS Code (`Alt+F12`), e Arquivo relacionado no IntelliJ
(`Ctrl+Shift+T`) e no Emacs (`C-c S-t`). Ir para símbolo do projeto, Locais
recentes e Ir para a definição em uma divisão não têm atalho padrão. Associe os que
você usa em **Configurações → Mapas de teclas**.

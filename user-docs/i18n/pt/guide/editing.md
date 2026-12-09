---
title: Edição
description: "Vários cursores, indentação automática, correspondência de colchetes, comentários e as pequenas operações de texto."
source: 50d95a4fcc89
---

O editor tem números de linha, uma medianiz de dobras, um minimapa e o realce da linha
atual. A maior parte da ajuda na edição é automática;
o resto está a um comando de distância. Veja a lista completa na página [Comandos](/commands).

## Vários cursores

Edite muitos lugares de uma vez, no estilo do VS Code.

![Shelf.java com todas as ocorrências de Item selecionadas de uma vez: cada ocorrência realçada com o seu próprio cursor, ao longo da lista de exemplo e nos métodos abaixo](/screenshots/docs/multiple-cursors.png "Selecionar todas as ocorrências transforma cada Item do arquivo em um cursor.")

- **Adicionar um cursor na próxima ocorrência** da seleção
  (`edit.addCaretNextOccurrence`: `Ctrl+D` nos mapas de teclas do VS Code e do Sublime,
  `⌘D` no macOS; `Alt+J` no IntelliJ, `Ctrl+G` no macOS), ou **acima** /
  **abaixo** da linha atual (`edit.addCaretAbove` / `Below`: `Ctrl+Alt+Up` /
  `Down` nos mapas de teclas do VS Code e do Sublime, `⌥⌘↑` / `⌥⌘↓` no macOS). Os
  mapas de teclas do Emacs e CUA deixam esses comandos para a paleta.
- **Selecionar todas as ocorrências** (`edit.selectAllOccurrences`: `Ctrl+Shift+L` no
  mapa de teclas do VS Code, `Alt+F3` no Sublime, `Ctrl+Cmd+G` no Sublime do macOS) transforma cada
  ocorrência da seleção, ou da palavra sob o cursor, em um cursor de
  uma vez. A correspondência é literal e diferencia maiúsculas de minúsculas.
- **Pular uma ocorrência** (`edit.skipOccurrence`: `Ctrl+K Ctrl+D` nos mapas de teclas do VS Code
  e do Sublime) move a seleção mais nova para a próxima ocorrência
  em vez de adicionar uma, para que você passe por uma correspondência que não quer. Ela volta
  ao início ao chegar ao fim e pula as ocorrências que outros cursores já ocupam.
- **Remover o último cursor adicionado** (`edit.undoLastCaret`: `Ctrl+U` nos mapas de teclas do VS Code
  e do Sublime, `Alt+Shift+J` no IntelliJ) desfaz o cursor que você adicionou
  por último, depois o anterior a ele. O cursor principal nunca é removido.
- **Dividir uma seleção em linhas** (`edit.splitSelectionIntoLines`:
  `Ctrl+Shift+L` no mapa de teclas do Sublime, e no menu Editar) transforma uma seleção
  em uma seleção por linha que ela cobre, cada uma com a parte selecionada daquela linha.
  Uma seleção que termina bem no início de uma linha deixa essa linha de fora.
- **Adicionar cursores no fim das linhas** (`edit.addCaretsToLineEnds`: `Shift+Alt+I` nos
  mapas de teclas do VS Code e CUA, `Alt+Shift+G` no IntelliJ) coloca um cursor simples no
  fim de cada linha selecionada, pronto para acrescentar texto a todas elas.
- Na barra de busca, **Alt+Enter** (`find.selectAllMatches`) faz o mesmo para
  cada correspondência da consulta atual e fecha a barra, então as opções de maiúsculas,
  regex e palavra inteira da consulta decidem o que recebe um cursor.
- **Arraste com Alt** para fazer uma seleção de coluna ou de bloco.
- Digite, e a edição se espalha para todos os cursores. Desfazer desfaz uma sequência de digitação em
  todos os cursores em um único passo, como faz com um cursor só. **Esc** volta
  a um cursor só.
  Seleções que se encontram enquanto você as estende se fundem em uma.
- Com mais de um cursor, as ajudas de cursor único se afastam: Enter insere uma
  quebra de linha simples sem indentar, colchetes e aspas não fecham sozinhos, e um
  colchete de fechamento digitado não é recuado para a indentação do seu bloco. Volte a um
  cursor (**Esc**) para tê-las de novo.

No macOS, os mapas de teclas do VS Code e do Sublime usam `Cmd` onde estas listas dizem `Ctrl`
(`Cmd+D`, `Cmd+K Cmd+D`, `Cmd+U`, `Cmd+Shift+L`). O mapa de teclas do Emacs deixa todos
esses comandos para a paleta.

As combinações de movimento também se espalham: `C-f`, `C-b`, `C-n`, `C-p`, `C-a`, `C-e`, `M-f` e
`M-b` movem todos os cursores, como as teclas de seta. Os movimentos por documento, parágrafo, frase e
página ficam no cursor principal. Os vários cursores podem ser desativados com
**Ativar cursores múltiplos e seleção de coluna** (Configurações → Editor → Edição),
e ficam desativados no modo de interface simples.

## Indentação automática

**Enter** faz a coisa certa para cada linguagem: mantém a indentação da linha atual,
adiciona um nível depois de uma abertura de bloco (chaves, um `:` no fim em Python ou YAML,
`do` / `then` em shell, uma tag aberta em XML ou HTML) e divide um par correspondente
em um trecho indentado com o fechamento logo abaixo. Digitar um fechamento como
`)`, `]`, `}`, ou uma palavra-chave como `end` / `fi` / `done` realinha a linha com a sua
abertura. Dentro de um `<script>` ou `<style>` de uma página HTML, Enter segue as regras de
chaves do código ali: indenta depois de `{`, e um `}` digitado se alinha com a sua
abertura. Enter entre `<style>` e `</style>` coloca a tag de fechamento em uma linha própria,
e Tab dentro de `<pre>` ou `<textarea>` mantém a linha como foi escrita (veja
[HTML](/docs/html#comments-and-indentation)).

Em linguagens com chaves (JavaScript, TypeScript, Java, C, Go e as outras), Enter
também segue estas formas:

- **Corpos de `case`.** Depois de um rótulo `case …:` ou `default:`, o corpo é
  indentado. Um novo rótulo digitado no nível do corpo recua para o nível do
  rótulo acima.
- **Cabeçalhos sem chaves.** A única instrução sob um `if (…)`,
  `for (…)`, `while (…)` ou `else` sem chaves é indentada, e a linha seguinte volta
  ao nível do cabeçalho.
- **Listas de argumentos abertas.** Depois de `foo(a,` o próximo argumento é indentado, e
  depois da linha que fecha a chamada (`b);`) a próxima linha volta ao
  nível da instrução.
- **Cadeias de chamadas.** Uma linha que começa com `.` continua a instrução acima,
  como `.then(…)` sob `return fetch(url)`, e a linha depois do fim da cadeia
  volta à primeira linha da cadeia.
- **Comentários de documentação.** Enter dentro de um comentário `/** … */` (JSDoc, Javadoc) começa
  a nova linha com ` * `. Enter logo depois de um `/**` novo também adiciona o fechamento
  ` */` abaixo.
- **Tags JSX.** Em arquivos JavaScript, JSX e TSX, Enter depois de uma tag de abertura
  como `<div className="x">` indenta a próxima linha em um nível. Enter entre
  `<div>` e `</div>` coloca o cursor em uma linha indentada, com a tag de fechamento
  abaixo, na indentação da tag de abertura. Os fragmentos (`<>` e `</>`) funcionam da mesma
  forma.

O **Backspace inteligente** apaga a indentação de uma linha com um só toque. Em uma linha em branco
indentada automaticamente, um único Backspace volta para o fim da linha
anterior. Em Python e YAML, onde a indentação é sintaxe, Backspace na
indentação remove um nível de indentação e nunca junta a linha com a de cima.
A unidade de indentação (tabulações ou espaços) é inferida do arquivo, inclusive a sua
largura: um arquivo com 2 espaços recebe Tab, Enter e Shift-Tab de 2 espaços, diga o que disser a configuração
de tamanho da tabulação. Um arquivo ainda sem nada indentado, como um novo, usa
a unidade da própria linguagem: 2 espaços em JavaScript, TypeScript, JSON e YAML, o
tamanho da tabulação nas outras. Uma regra de indentação do `.editorconfig`, ou um **Estilo de indentação** de
espaços ou tabulações, continua tendo prioridade. Um caractere de tabulação é desenhado com o tamanho de
tabulação configurado (a configuração ou o `.editorconfig`), 4 colunas por padrão.

### Scripts de shell

Em um script de shell (quais arquivos contam como um está em
[Linguagens](/docs/languages#shell-scripts)), a indentação vem da estrutura do
script, não da forma de uma linha. O Editora lê aspas e `$( … )` que ocupam várias linhas, comentários,
here-documents e os blocos de palavras-chave (`if … fi`, `for` / `while` / `until` /
`select … done`, `case … esac`, `{ … }` e `( … )`). Uma palavra-chave só conta onde
o shell a trata como tal, no início de um comando, então `echo what to do`
não abre nada.

- Um corpo é indentado um nível além da linha em que a sua instrução começa: depois de
  `then`, `do`, `else`, `case … in`, um `{` ou `(`, e de um padrão de case como
  `start|run)`.
- Em um item de `case`, `;;` (ou `;&`, `;;&`) fica no nível do corpo do item,
  o layout que o shfmt e o guia de estilo de shell do Google usam. A próxima linha volta
  ao nível do padrão.
- `fi`, `else`, `elif`, `done` e `esac` se alinham com a linha que abriu
  o seu bloco. A abertura é encontrada por correspondência, então uma condição quebrada em linhas ou um
  `$( … )` no meio não a desorienta. `done=false` é uma atribuição, não
  um fechamento.
- Dentro de um here-document nada é reindentado, porque o corpo é dado. Quando
  **Enter** termina a linha do delimitador (`EOF`), a sua indentação é removida, já que
  o bash só termina `<<EOF` em um delimitador sem indentação (`<<-EOF` mantém tabulações). A
  próxima linha volta ao nível da linha `cat <<EOF`.
- **Tab** no espaço em branco inicial de uma linha segue as mesmas regras.
- **Tab** ou **Aumentar recuo das linhas** sobre uma seleção desloca as suas linhas, mas deixa o
  shebang, o texto de um here-document e o seu delimitador onde estão (um
  here-document `<<-` se move só por tabulações), já que movê-los mudaria o que
  o script faz.

Com o servidor de linguagem desligado, o autocompletar em um script de shell oferece os nomes de funções e variáveis
do próprio script depois dos trechos, e só variáveis depois de
`$` ou `${`. Com o [servidor Bash](/docs/shell#language-server) ligado, o autocompletar
vem do servidor, e os trechos de shell do Editora continuam na lista.

Os blocos de shell também se [dobram](/docs/navigation#folding): funções (a partir da linha
com o seu nome), grupos `{ }`, `if … fi`, laços, `case … esac` e cada item de
case, `( )` e `$( )` de várias linhas, e here-documents. A rolagem fixa fixa os
mesmos blocos. Um clique duplo pega uma palavra de shell com hífens inteira, como
`--long-flag`, `my-func` ou `a-b` em `a-b.sh`.

Um script com fins de linha do Windows (CRLF) ou com uma marca de ordem de bytes recebe um aviso
acima do editor que o converte. Veja
[EditorConfig](/docs/editorconfig#shell-scripts).

### Python

Em um arquivo Python, Enter segue a própria estrutura do Python, então um bloco digitado linha
por linha sai aninhado do jeito que o Python o lê:

- Depois de uma linha que termina em `:`, a próxima linha entra um nível, medido a partir
  da linha em que a instrução começa. O corpo de um
  `if (this_is_one_thing and` / `that_is_another_thing):` quebrado em linhas vai um nível além
  do `if`, não além da linha de continuação.
- Depois de `return`, `pass`, `raise`, `break` ou `continue` no fim de uma linha,
  Enter sai um nível, já que nada mais é executado naquele bloco.
- Digitar o `:` de `else`, `elif …`, `except …`, `finally` ou `case …` move
  a linha para a instrução a que ela pertence: o `if`, `for`, `while` ou `try` de
  um `else`, o `try` de um `except` ou `finally`, o `case` anterior. Um
  `finally` depois de um `if`/`else` dentro do corpo do `try` continua indo para o `try`.
- Uma cláusula sem nada acima com que se alinhar fica onde você a digitou. O
  primeiro `case` sob um `match` fica um nível dentro do `match`, e Enter no
  fim de uma linha `case` que já está certa a deixa ali.
- Dentro de um colchete aberto que termina a sua linha, a próxima linha fica pendurada um nível para dentro.
  Quando um argumento vem depois do colchete (`result = some_function(arg_one,`), a
  próxima linha se alinha com esse argumento, como a PEP 8 mostra. Depois do colchete
  de fechamento, a próxima linha volta à indentação da instrução.
- Uma `\` no fim continua a instrução um nível para dentro.
- Dentro de uma docstring ou de outra string com aspas triplas, Enter mantém a indentação
  da própria linha. Enter entre um `"""` de abertura e o seu `"""` de fechamento coloca o
  cursor em uma linha indentada só sua, com as aspas de fechamento abaixo dela.
- As aspas dentro das `{ }` de uma f-string são lidas como código, então uma f-string que
  reutiliza as suas próprias aspas (`f"{d["key"]}"`) não desorienta a indentação.
- **Tab** no espaço em branco inicial de uma linha a indenta até onde Enter a teria
  colocado.
- Backspace na indentação remove um nível.

O tamanho da indentação é deduzido das linhas que começam uma instrução, então as indentações
pendentes de chamadas e assinaturas quebradas em linhas não fazem um arquivo de 4 espaços parecer um
de 8 espaços.

Um arquivo que mistura tabulações e espaços de um jeito que o Python rejeita com um `TabError`
mostra isso na barra de status: o segmento de indentação mostra `Tab 4 · mixed indent` na
cor de aviso, e a sua dica nomeia a linha a corrigir.

**Restringir à função** (`C-x n d`) em um arquivo Python restringe ao `def`
ou `class` mais interno em volta do cursor, com os seus decoradores, como faz o python-mode do Emacs.
**Ir: Início da definição** e **Ir: Fim da definição** (`C-M-a`, `C-M-e`) usam a
mesma regra.

Os blocos de Python se [dobram](/docs/navigation#folding) pela indentação, com ou sem
um servidor de linguagem. Uma instrução que termina em `:` se dobra sobre o seu corpo, e uma
instrução que ocupa várias linhas (uma chamada quebrada, uma lista ou um dict de várias linhas, uma
docstring) se dobra sobre as suas próprias linhas. Um comentário no próprio nível do bloco não
o encerra. A rolagem fixa fixa os mesmos blocos.

## Colchetes e aspas

Digitar `(`, `[`, `{`, `"`, `'` ou `` ` `` insere o fechamento correspondente e mantém
o cursor entre eles. Digite o fechamento quando ele já estiver ao lado do cursor e
o Editora digita por cima dele. Digite uma abertura com uma seleção e ela envolve a
seleção. Backspace dentro de um par vazio apaga as duas metades. Um colchete só forma par
onde o seu fechamento pode ficar: antes de um espaço em branco, de um colchete de fechamento, de um
separador (`;`, `:`, `.`, `,`, `=`, `>`), de uma aspa, ou no fim da linha.
Digitar `(` logo antes de `foo` dá `(foo`, para que você digite o fechamento onde ele
deve ficar. Isso vale em todas as linguagens. As aspas não formam par ao lado de um caractere
de palavra, então o apóstrofo em `don't` fica como está. Sempre que o cursor está
ao lado de um colchete, ele e o seu par são realçados.

Em Python, uma aspa depois de um prefixo de string também forma par (`f`, `r`, `b`, `u`, `t`, e
pares como `rb` ou `fr`), então `f'` dá `f''`. A terceira aspa de `"""` ou
`'''` adiciona as aspas triplas de fechamento, com o cursor entre elas. Um acento grave
não é sintaxe de Python, então ele não forma par ali.

Em uma tag de abertura HTML, digitar `=` depois do nome de um atributo insere as aspas
escolhidas em **Aspas depois de um = digitado ou completado** (Configurações → Editor →
Edição); veja [aspas de atributos](/docs/html#editing-tags).

**Ir: Colchete correspondente** (`nav.matchingBracket`, `Ctrl+Shift+\` no mapa de teclas
do VS Code) leva o cursor ao colchete que forma par com o que está ao lado dele; pressione
de novo para voltar. **Editar: Selecionar até o colchete** seleciona tudo entre um
par, os dois colchetes incluídos. A correspondência é baseada em texto, como o realce, então um
colchete dentro de uma string ou de um comentário pode formar par com o errado.

### Coloração de pares de parênteses

Separado desse realce, cada `()`, `[]` e `{}` é **colorido conforme a sua
profundidade de aninhamento**, para que você veja o quão fundo está sem contar. O
realce mostra onde *este* colchete fecha e a cor mostra o quão fundo ele está,
e os dois se combinam no mesmo caractere.

Colchetes dentro de strings e comentários são ignorados, porque um `{` perdido em uma
string mudaria, caso contrário, a cor de todos os colchetes abaixo dele. Seis cores de
profundidade se alternam, e um fechamento sem par fica vermelho.

Ativado por padrão. Desative-o com **Coloração de pares de parênteses** (Configurações → Editor
→ Exibição) ou com `view.toggleBracketColors`.

## Expandir e reduzir a seleção

**Editar: Expandir seleção** aumenta a seleção para fora pelos níveis sintáticos:
palavra, depois os colchetes ou a string em volta, a linha, a definição em volta,
o parágrafo, o documento inteiro. **Editar: Reduzir seleção** refaz os
mesmos passos de volta. `Shift+Alt+Right` / `Left` nos mapas de teclas do VS Code, CUA e
Sublime (`Ctrl+Cmd+Shift+Right` / `Left` no macOS); `Ctrl+W` / `Ctrl+Shift+W` no
mapa de teclas do IntelliJ (`Option+Up` / `Down` no macOS); disponíveis na paleta
em todos, e sem associação no mapa de teclas do Emacs.

Onde um [servidor de linguagem](/docs/lsp-editing#folding-and-selection) está rodando, a escada
vem da análise do próprio servidor, então respeita strings e comentários. Sem
um, ela recorre à correspondência de colchetes e strings baseada em texto, que é a
base sempre disponível.

## Comentários

`M-;` (o comment-dwim do Emacs) comenta ou descomenta usando a própria
sintaxe da linguagem. Uma única linha alterna um comentário de linha; uma seleção de várias linhas alterna um
comentário de bloco ou de região. Cobre `//` e `/* */`, `#`, `<!-- -->`, `--`, e
o resto, preservando a indentação, e alterna de volta quando o texto já está
comentado. Quando várias linhas são comentadas, todos os marcadores ficam em uma coluna,
na indentação da linha menos indentada, para que os marcadores fiquem alinhados.

**Editar: Alternar comentário** (`edit.toggleComment`, também no menu Editar e como
**Comentar / Descomentar** no menu de botão direito do editor) é a mesma ação.
Dois tipos de linha em um script são deixados de lado, e a barra de status diz por quê:

- Uma linha de shebang `#!` no topo de um arquivo não é um comentário, então nunca é
  alternada, em nenhuma linguagem: remover o seu `#` quebra um script de shell ou Python,
  e `// #!/usr/bin/env node` quebra um script Node.js. Uma seleção que
  a inclui alterna só as linhas depois dela. (O `#![…]` do Rust é código, e
  alterna normalmente.)
- O corpo e o delimitador de um here-document são dados. Uma seleção que entra
  em um sem a sua linha `cat <<EOF` não alterna nada, porque um `#` ali
  acabaria na saída do script. Selecionar a instrução inteira a comenta
  como um bloco, e descomentar a restaura.

Em um arquivo INI como `setup.cfg`, `tox.ini` ou `.flake8`, o caractere de
comentário é o que o arquivo já usa: `#` quando a maioria dos seus comentários começa
com `#`, caso contrário `;`.

Um arquivo pip `requirements.txt` comenta com `#`. Um tipo de arquivo sem sintaxe de
comentário, como texto simples, fica como está.

Em páginas HTML, modelos e arquivos PHP, a sintaxe segue o lugar onde a seleção
está (marcação, `<style>`, `<script>`, código de modelo ou um bloco PHP); veja
[comentários em HTML](/docs/html#comments-and-indentation).

Em arquivos JavaScript, JSX e TSX, uma linha de marcação JSX (entre uma tag de abertura e
uma de fechamento, onde `//` seria texto da página) recebe `{/* … */}`, e alternar
de novo o remove. Uma seleção de marcação de várias linhas é envolvida em um único
`{/* … */}`. As linhas de código no mesmo arquivo mantêm `//`.

## Pequenas operações

| Operação | Comando | Tecla do Emacs | Outros mapas de teclas |
| --- | --- | --- | --- |
| Transpor caracteres | `edit.transposeChars` | `C-t` | — |
| Transpor palavras | `edit.transposeWords` | `M-t` | — |
| Transpor linhas | `edit.transposeLines` | `C-x C-t` | — |
| Duplicar linha | `edit.duplicateLine` | (paleta) | CUA, Sublime Text: Ctrl+Shift+D; VS Code: Alt+Shift+Down; IntelliJ: Ctrl+D |
| Mover linha para cima / para baixo | `edit.moveLineUp` / `Down` | (paleta) | CUA, Sublime Text, VS Code: Alt+Up / Alt+Down; IntelliJ: Alt+Shift+Up / Alt+Shift+Down |
| Inserir linha abaixo / acima | `edit.insertLineBelow` / `Above` | (paleta) | CUA, Sublime Text, VS Code: Ctrl+Enter / Ctrl+Shift+Enter; IntelliJ: Shift+Enter / Ctrl+Alt+Enter |
| Completar instrução | `edit.completeStatement` | (paleta) | IntelliJ: Ctrl+Shift+Enter |
| Excluir linha | `edit.deleteLine` | (paleta) | CUA, Sublime Text, VS Code: Ctrl+Shift+K; IntelliJ: Ctrl+Y |
| Selecionar linha | `edit.selectLine` | (paleta) | Sublime Text, VS Code: Ctrl+L |
| Aumentar / diminuir recuo das linhas | `edit.indentLines` / `edit.outdentLines` | (paleta) | Sublime Text, VS Code: Ctrl+] / Ctrl+[ |
| Reindentar linhas | `edit.reindentLines` | (paleta) | Modo Vim: `=` |
| Selecionar tudo | `edit.selectAll` | `C-x h` | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+A |
| Preencher parágrafo | `edit.fillParagraph` | `M-q` | — |
| Definir coluna de preenchimento | `edit.setFillColumn` | (paleta) | — |
| Subpalavra para frente / para trás | `nav.subwordForward` / `Backward` | (paleta) | — |
| Apagar subpalavra para frente / para trás | `edit.deleteSubword…` | (paleta) | — |
| Converter indentação para espaços / tabulações | `edit.indentationTo…` | (paleta) | — |
| Tabify / untabify na região | `edit.tabify` / `edit.untabify` | (paleta) | — |
| Alinhar por regexp | `edit.alignRegexp` | (paleta) | — |
| Copiar com realce de sintaxe | `edit.copyWithHighlighting` | (paleta) | — |

A coluna **Tecla do Emacs** é o mapa de teclas padrão do Emacs; **Outros mapas de teclas** traz
as combinações que os mapas de teclas CUA, Sublime Text, VS Code e IntelliJ IDEA associam (— onde
nenhum associa). No macOS, eles usam em geral ⌘ no lugar de Ctrl; a
[referência de atalhos](/keybindings) lista todos os mapas de teclas.

Preencher reorganiza um parágrafo até a coluna de preenchimento (70 por padrão), repetindo qualquer
prefixo de comentário ou de citação em cada linha quebrada. O **modo de preenchimento automático**
(`view.toggleAutoFill`, desativado por padrão) faz isso enquanto você digita, quebrando a linha
quando ela passa da coluna de preenchimento. Ele é só para prosa, então nunca quebra código, e
cada linha quebrada mantém a indentação do parágrafo. Em linguagens de código, Preencher
parágrafo e Preencher região preenchem **só comentários** (comentários de linha, e comentários de bloco
que começam uma linha); eles nunca juntam instruções de código.

Mover linha para cima/baixo e Duplicar linha agem sobre **todas as linhas de uma seleção**, não
só sobre a linha do cursor.

Os **comandos de linha** funcionam onde quer que o cursor esteja na linha, e são executados em cada
cursor como um único passo de desfazer. Eles abrem uma dobra recolhida antes de alterá-la, renumeram
uma lista ordenada de Markdown que alteram, e funcionam também com os vários cursores
desativados.

- **Inserir linha abaixo** abre uma nova linha sob a atual, indentada como
  Enter no fim da linha faria (um nível mais fundo depois de `{`). Ele não
  continua uma lista de Markdown ou Typst. **Inserir linha acima** abre uma acima, com
  a indentação da linha atual.
- **Completar instrução** (Código → Completar instrução) é o Complete
  Current Statement do IntelliJ. Ele termina a instrução da linha do cursor, esteja o
  cursor onde estiver: fecha uma string aberta e os colchetes que a instrução deixou abertos,
  inclusive os abertos em linhas acima dela, e adiciona o que a instrução precisa.
  - Uma chamada ou atribuição recebe o seu `;`: `println("done` vira
    `println("done");`.
  - Um cabeçalho de controle, um tipo ou um método recebe um bloco `{ }` com o cursor na
    sua linha vazia: `if (ready` vira `if (ready) {`, uma linha de corpo e `}`.
    O mesmo vale para `else`, `try`, `catch (…)`, `class Foo` e `void run(`.
  - Um método `abstract`, ou um de uma interface, recebe `;` em vez disso.
  - Uma linha que termina em `{` ou `{}` abre o seu corpo.
  - Uma instrução que já está terminada, uma anotação ou um rótulo `case`
    recebe uma nova linha abaixo.

  Funciona em Java, C, C++, C#, JavaScript, TypeScript, PHP e Kotlin (onde não
  adiciona `;`). As outras linguagens recebem Inserir linha abaixo.
- **Excluir linha** exclui a linha, ou todas as linhas que uma seleção toca, e o
  cursor mantém a sua coluna na linha que sobe. Não mexe na
  área de transferência nem no kill ring; o *Excluir linha inteira* do Emacs (`C-S-backspace`) continua
  matando para o kill ring. Excluir linha também está no menu Editar.
- **Selecionar linha** seleciona a linha inteira com a sua quebra de linha; execute de novo para
  adicionar a próxima linha.
- **Aumentar recuo das linhas** / **Diminuir recuo das linhas** deslocam a linha, ou todas as linhas de uma
  seleção, pela própria unidade de indentação do arquivo, e o cursor fica com o seu texto.
- **Reindentar linhas** indenta a linha, ou todas as linhas de uma seleção, do jeito que
  digitá-las teria feito: como Enter indenta depois da linha acima, com um
  `}`, `end`, `fi` ou `</tag>` de fechamento alinhado com a sua abertura. As linhas em branco são esvaziadas.
  É um único passo de desfazer, e é o que o `=` do modo Vim executa. Não funciona em
  Python nem em texto simples, onde as linhas acima não dizem qual deveria ser
  a indentação.

| Comando de linha | VS Code, Sublime | CUA | IntelliJ |
| --- | --- | --- | --- |
| Inserir linha abaixo | `Ctrl+Enter` | `Ctrl+Enter` | `Shift+Enter` |
| Inserir linha acima | `Ctrl+Shift+Enter` | `Ctrl+Shift+Enter` | `Ctrl+Alt+Enter` |
| Completar instrução | (paleta) | (paleta) | `Ctrl+Shift+Enter` |
| Excluir linha | `Ctrl+Shift+K` | `Ctrl+Shift+K` | `Ctrl+Y` |
| Selecionar linha | `Ctrl+L` | (paleta) | (paleta) |
| Aumentar / diminuir recuo das linhas | `Ctrl+]` / `Ctrl+[` | (paleta) | (paleta) |

No macOS, `Cmd` toma o lugar de `Ctrl` nos mapas de teclas do VS Code, do Sublime e CUA,
exceto no Excluir linha do Sublime, que continua `Ctrl+Shift+K`. O mapa de teclas
do IntelliJ no macOS usa `Shift+Enter`, `Option+Cmd+Enter`, `Cmd+Shift+Enter` e
`Cmd+Backspace`. O CUA
deixa Selecionar linha sem associação porque `Cmd+L` é Ir para a linha no macOS. O mapa de teclas
do Emacs deixa os comandos de linha para a paleta.

Um **clique com o botão direito fora da seleção** move o cursor para o clique e descarta os
cursores extras, para que Colar, Executar/Depurar, os itens do servidor de linguagem, as sugestões
de ortografia e Adicionar marcador ajam sobre o lugar em que você clicou. Um clique com o botão direito dentro
de uma seleção a deixa como está.

A **navegação por subpalavras** move e apaga por partes de camelCase e snake_case:
percorrer `getUserName` para em `get`, `User`, `Name`, e as siglas se dividem
corretamente (`HTMLParser` dá `HTML` e `Parser`). Esses comandos não têm tecla padrão, então
associe-os em Configurações → Atalhos de teclado se quiser o `Ctrl+Alt+←/→` do VS Code.

**Converter indentação** reescreve o espaço em branco *inicial* do arquivo inteiro entre
tabulações e espaços. O alinhamento dentro de uma linha e o conteúdo das strings ficam como estão, e
cada direção desfaz a outra. **Tabify / untabify** funcionam ao contrário,
convertendo sequências de espaço em branco em qualquer lugar da seleção (ou do buffer) usando
a largura da tabulação. **Alinhar por regexp** preenche as linhas de uma seleção com espaços para que uma expressão
regular fique alinhada em uma coluna, que é como você alinha um bloco de atribuições com `=`;
ele só adiciona espaços, então executá-lo de novo não muda nada.

**Copiar com realce de sintaxe** coloca uma versão HTML colorida na área de transferência
junto com o texto simples, para que o código colado no Slack, em um e-mail ou em um documento mantenha
o seu realce. Fica ativado por padrão nas cópias comuns (Configurações → Editor →
Área de transferência, ou `view.toggleCopyWithHighlighting`) e usa uma paleta clara no estilo do GitHub, já que
o código colado costuma cair em um fundo claro. O comando explícito ignora
tanto a configuração quanto o limite de tamanho. O texto simples sempre vai também para a área de transferência, então
colar em um campo de texto simples não muda.

## Abreviaturas

Um dicionário de substituição de texto: defina uma abreviatura curta que se expande para um texto
mais longo. Expanda a palavra antes do cursor quando quiser com `C-x a e`, ou ative o
**modo de abreviaturas** (`view.toggleAbbrevMode`) para expandir automaticamente quando você digitar um
espaço ou uma pontuação. Defina uma nova com `C-x a g`, e gerencie o dicionário
inteiro em **Configurações → Abreviaturas** (`abbrev.manage`).

Nessa página, uma expansão pode ocupar várias linhas. As alterações são aplicadas conforme você as
faz, sem botão Salvar: a expansão quando você para de digitar, a
própria abreviatura quando você pressiona Enter ou sai do campo. **Remover** pergunta
antes de excluir uma abreviatura. Uma abreviatura que repete outra,
ignorando maiúsculas e minúsculas, é recusada com uma mensagem e a antiga é recolocada, porque
uma esconderia a outra.

Uma abreviatura pode conter pontuação além de letras e dígitos: `;sig`,
`e.g`, `adl-fn`. Quando mais de uma abreviatura termina no cursor, a mais longa
vence, então `adl-fn` se expande como ela mesma mesmo quando `fn` também está definida.

As maiúsculas e minúsculas que você digita passam para a expansão, então `btw` dá *by the way*, `Btw`
dá *By the way*, e `BTW` dá *BY THE WAY*; uma abreviatura em minúsculas mantém
as maiúsculas que houver na sua expansão.

Com o modo de abreviaturas ativado, uma abreviatura digitada por inteiro no fim de uma linha
mostra no que vai se transformar como texto esmaecido depois do cursor (`btw → by the way`),
como faz o gatilho de um trecho. **Tab** a expande na hora, **Esc** esconde a
dica, e digitar um espaço ou uma pontuação a expande como de costume. A dica faz parte do
autocompletar, então não aparece enquanto o autocompletar está desativado, e o
gatilho de um trecho digitado no mesmo ponto fica com o Tab para si.

## O modelo de edição do Emacs

Além do mapa de teclas, o Editora implementa os conceitos que um usuário do Emacs procura.
Veja [a herança do Emacs](/features/emacs-heritage) para o tour completo.

| Recurso | Teclas |
| --- | --- |
| Kill ring, yank, yank-pop | `C-k` / `M-d` / `M-DEL` …, `C-y`, `M-y` |
| Mark ring, pop mark | `C-SPC`, `C-x C-SPC` |
| Restrição (narrowing) / widen | `C-x n n` / `d` / `f`, `C-x n w` |
| Retângulos | `C-x r k` / `M-w` / `y` / `d` / `c` / `o` / `t` / `N` |
| Registros | `C-x r s` / `i` / `SPC` / `j` |
| Query-replace, regexp | `M-%`, `C-M-%` |
| Occur | `M-s o` |
| Argumento universal | `C-u` |

O **kill ring** guarda os últimos 120 kills, e kills consecutivos se acumulam em
uma só entrada, então `C-k C-k C-k` seguido de `C-y` restaura as três linhas. Os kills continuam
sendo gravados na área de transferência do sistema, e um texto copiado em outro aplicativo prevalece sobre
uma entrada antiga do ring. *Edição: Colar do kill ring…*
escolhe diretamente uma entrada mais antiga. O ring é por janela e dura a sessão.

O **mark ring** é por buffer. `C-SPC` registra o ponto, `C-x C-SPC` volta
pelas marcas mais antigas e dá a volta até onde você começou, e as marcas acompanham o seu texto
quando você edita acima delas.

A **restrição** (narrowing) limita o próprio buffer e é mais do que um filtro de exibição:
busca, substituição, macros e Selecionar tudo veem só a região. O editor avisa
onde você está olhando: uma faixa âmbar acima do texto nomeia as linhas acessíveis
(*Restringido às linhas 32–36 de 81*) e tem um botão **Alargar**, e a
medianiz mantém os números de linha do arquivo enquanto o buffer está restringido, então a primeira linha da região
continua mostrando 32, não 1. O **Ln** da barra de status e os números de linha da janela Estrutura
contam do mesmo jeito. O selo âmbar **Restringido · Alargar** na barra de status
também mostra o estado e alarga com um clique. Salvar sempre grava o arquivo inteiro.
O suporte do servidor de linguagem fica suspenso enquanto o buffer está restringido, os marcadores, as notas e os
pontos de interrupção deixam de ser persistidos até você alargar, e o histórico de desfazer é descartado no
limite da restrição (as edições feitas durante a restrição são desfeitas normalmente).

A janela de ferramentas **Estrutura** (`tool.structure`) restringe por símbolo com um único
botão de alternância no fim da sua linha de ordenação: **Restringir ao bloco**. Um clique restringe
o editor ao bloco próprio do símbolo escolhido — em um método indentado, o próprio
método — e ativa o modo; sem nenhuma linha escolhida, é usado o bloco em volta da
linha do cursor. Um segundo clique mostra o arquivo inteiro de novo e encerra o
modo. Enquanto ele está ativo, um clique em outro símbolo, ou Enter nele, restringe a
esse símbolo em vez de só rolar até ele, para que você percorra um arquivo uma função
por vez. Só uma ativação restringe: as teclas de seta, o campo de filtro e um
clique com o botão direito selecionam uma linha e movem o cursor dentro da região, nada mais.
O esboço continua sendo o do arquivo inteiro durante a restrição, com os números de linha
do arquivo; as linhas fora da região ficam esmaecidas e, com o modo desativado, Enter em uma delas
alarga e vai até lá. No Markdown, o botão restringe um título à sua
seção. Ele fica desativado para um arquivo que não pode ser restringido e oculto no modo de
interface simples. Pelo teclado, `f` o alterna enquanto o esboço tem o foco, e o
comando `structure.narrowFold` pode ser associado a uma tecla em qualquer mapa de teclas. O botão espelha
o buffer: aceso em âmbar enquanto a janela o restringiu, apagado com uma borda âmbar
enquanto uma combinação como `C-x n n` o restringiu (um clique então restringe ao bloco
em vez disso). Alargar por qualquer meio — o selo, a faixa, `C-x n w` — encerra o
modo. `C-x n d` e `C-x n f` procuram a sua definição e o seu bloco no documento
inteiro, como faz o Emacs, então um buffer restringido pode ser restringido à
definição em volta dele.

Os **retângulos** agem sobre as colunas entre o ponto e a marca, e cada comando é um único
passo de desfazer. São colunas de caracteres, então uma tabulação conta como uma, e o retângulo
é guardado separadamente do kill ring, como no Emacs.

Os **registros** guardam um trecho de texto ou um lugar para onde voltar, cada um sob um
nome de uma tecla:

| Comando de registro | Comando | Tecla do Emacs |
| --- | --- | --- |
| Copiar a seleção para um registro (`C-u` a recorta) | `edit.copyToRegister` | `C-x r s` |
| Inserir o texto de um registro, com o cursor antes dele | `edit.insertRegister` | `C-x r i` |
| Guardar o arquivo e a posição do cursor | `edit.pointToRegister` | `C-x r space` |
| Saltar para uma posição guardada | `edit.jumpToRegister` | `C-x r j` |
| Listar os registros | `edit.viewRegisters` | (paleta) |

Cada comando lê o nome do registro da próxima tecla que você digita, com um prompt
na linha de status; Escape, mover o cursor ou sair do editor cancela.
Saltar abre o arquivo da posição se ele estiver fechado, e uma posição guardada acompanha
as edições no seu arquivo enquanto esse arquivo está aberto. Um buffer não salvo não tem posição para
guardar. *Editar: Listar registros* mostra todos em um seletor, e escolher um insere
o seu texto ou salta para a sua posição. Os registros duram a sessão, um conjunto por
janela. Só o mapa de teclas do Emacs os associa a teclas, mas todos os comandos de registro estão na
paleta.

O **query-replace** para em cada correspondência e espera: `y` ou Espaço substitui, `n` ou
Backspace pula, `!` substitui todo o resto, `.` substitui esta e para, e
`q`, Enter ou Escape sai. O modo regexp expande as referências de grupo `$1`. No
mapa de teclas do Emacs, `M-%` executa o query-replace em vez de abrir o modo de substituição
da barra de busca; os outros mapas de teclas não mudam.

O **argumento de prefixo `C-u`** dá uma contagem ao próximo comando: `C-u 5 C-n` desce
cinco linhas, `C-u 3 C-k` mata três, `C-u 40 -` insere quarenta traços. Um
`C-u` sozinho vale 4 e repeti-lo multiplica por quatro, os dígitos depois dele são esse número,
e `C-g` cancela um argumento digitado pela metade. `C-u C-SPC` é tratado como caso especial e vira
pop-mark. Só o mapa de teclas do Emacs associa `C-u`.

Algumas partes do Emacs ficaram de fora do port:

- Uma contagem `C-u` repete o próximo comando. Não é um argumento numérico de verdade, então
  uma contagem negativa não inverte um movimento.
- Os registros guardam só texto e posições: não há registros de número, de retângulo nem
  de configuração de janelas.
- O mark ring é por buffer; não há um mark ring global entre buffers.
- Não há dabbrev. `M-/` abre o autocompletar, como `C-M-i`.

## Manipulação de cadeias

Converta o **estilo de nome** da seleção ou do identificador no cursor
(camelCase, PascalCase, snake_case, SCREAMING_SNAKE_CASE, kebab-case, dot.case),
com um *Alternar estilo de nome* que passa um token pelos estilos a cada
acionamento (`edit.case.cycle`) e um *Inverter maiúsculas/minúsculas* (`edit.case.swap`). As transformações de
linhas inteiras funcionam na seleção ou no arquivo inteiro: ordenar em ordem crescente/decrescente
(ciente de números, sem diferenciar maiúsculas), ordenar por comprimento, inverter, embaralhar, remover
linhas duplicadas ou vazias e remover espaços em branco no fim. Cada uma é um comando da
paleta, ou alcance todas a partir de um único seletor filtrável, *Editar: Manipulação de
cadeias…* (`C-c x`).

Duas outras ordenações ficam ao lado dessas: *Ordenar linhas (diferencia maiúsculas)*
(`edit.sortLinesCaseSensitive`) usa a ordem simples dos caracteres, então as maiúsculas vêm
antes das minúsculas e os dígitos são comparados um a um, e *Ordenar linhas, únicas*
(`edit.sortLinesUnique`) ordena em ordem natural e mantém uma de cada linha.

*Manter linhas correspondentes…* (`edit.keepLines`) e *Remover linhas correspondentes…*
(`edit.removeLines`) pedem uma expressão regular e mantêm, ou removem, as linhas
que correspondem a ela, nas linhas da seleção ou no arquivo inteiro, como o
keep-lines e o flush-lines do Emacs.

*Incrementar número* (`edit.incrementNumber`, `C-c =`) e *Decrementar número*
(`edit.decrementNumber`, `C-c -`) alteram o número em cada cursor, ou o próximo
na sua linha; com uma seleção, o primeiro número dentro dela. Eles entendem
negativos (`x = -1`, enquanto `a-1` é uma subtração), mantêm o preenchimento com zeros (`007`
vira `008`), mantêm as maiúsculas e a largura de um número hexadecimal (`0x0f` vira
`0x10`), e lidam com números de qualquer tamanho. `C-u 10 C-c =` avança de dez em dez. Os mapas de teclas
de interface gráfica deixam esses comandos para a paleta.

Os comandos de **codificar e decodificar** reescrevem o texto selecionado, em todas as seleções
de uma vez, como um único passo de desfazer. Eles precisam de uma seleção. Se uma decodificação não consegue ler alguma
das seleções, nada muda em lugar nenhum e a linha de status avisa.

| Codificar / decodificar | Comandos | O que faz |
| --- | --- | --- |
| Base64 | `edit.encode.base64` / `edit.decode.base64` | Os bytes UTF-8 do texto em Base64; a decodificação aceita os alfabetos padrão e seguro para URL e ignora espaços em branco |
| URL | `edit.encode.url` / `edit.decode.url` | Codificação por porcentagem, com espaços como `%20`; a decodificação também lê `+` como espaço |
| String JSON | `edit.escape.json` / `edit.unescape.json` | Escapes para uso dentro de uma string JSON, sem adicionar as aspas |
| HTML | `edit.escape.html` / `edit.unescape.html` | Escapa `&`, `<`, `>`, `"` e `'`; o desescape conhece as entidades nomeadas comuns e todas as numéricas, e deixa as desconhecidas como estão |
| Unicode | `edit.escape.unicode` / `edit.unescape.unicode` | Cada caractere não ASCII como um escape `\uXXXX`, e o inverso |

## Visualizador hexadecimal

Abrir um arquivo **binário** (um executável, um arquivo compactado, um `.class` e assim por diante) mostra um
dump somente leitura `offset | hex | ASCII` em vez de texto ilegível. PDFs e imagens
são a exceção: eles abrem nos seus próprios visualizadores de páginas e de imagens. Os binários
são detectados pelo conteúdo, e arquivos grandes mostram a sua primeira fatia com uma
nota de truncamento. *Exibir: abrir como hexadecimal* (`view.openAsHex`) força a abertura dos bytes de qualquer arquivo
em hexadecimal, e *Exibir: abrir como texto* volta.

O menu de botão direito do dump tem **Copiar** e **Selecionar tudo**, e Editar → Copiar e
Selecionar tudo, com as suas teclas, agem sobre ele enquanto ele tem o teclado. A sua aba é uma
aba como qualquer outra: tem o menu de aba completo, pode ser fixada, e **Reabrir aba
fechada** a traz de volta em hexadecimal.

![sample.bin aberto somente leitura no visualizador hexadecimal: uma coluna de offset, dezesseis bytes por linha em hexadecimal e os caracteres imprimíveis à direita](/screenshots/docs/hex-viewer.png "Um arquivo binário abre como um dump de offset, hexadecimal e ASCII.")

## Somente leitura e Modo Visualização

Torne um buffer somente leitura com `C-x C-q` para que ele não possa ser editado por acidente.
A digitação e os comandos de edição ficam bloqueados, enquanto o realce, as dobras, a busca e a
cópia continuam funcionando. Um arquivo sem permissão de escrita no disco abre como somente leitura
automaticamente, e nunca é substituído em silêncio: Salvar pergunta antes (uma vez por arquivo),
e o salvamento automático informa que não consegue gravar. Uma **faixa do Modo Visualização** no estilo do Word fica acima do editor com um
botão *Ativar edição* quando o arquivo pode ser gravado, e enquanto está somente leitura,
**Espaço** avança uma página e **Backspace** volta uma página, como um paginador.

Alguns arquivos são lentos ou arriscados para digitar, então na primeira vez que uma aba carrega um deles ele
abre no Modo Visualização, e a faixa diz por quê:

- **Um arquivo com 200.000 linhas ou mais**, ou com 16 MB ou mais. Ele abre no
  [modo de arquivo grande](/docs/troubleshooting#performance), que não mantém desfazer.
- **Um arquivo com uma linha de um milhão de caracteres ou mais** (1.048.576). Uma linha
  assim é larga demais para ser diagramada rapidamente, então o arquivo também abre sem desfazer.
- **Código minificado ou gerado**: um arquivo com pelo menos 100.000 caracteres cujas
  linhas têm em média 500 caracteres ou mais, como `dist/bundle.min.js`. Ele mantém o
  desfazer. Markdown, Typst, texto simples, logs, CSV e TSV, Markwhen e diffs nunca
  contam como minificados, já que as suas linhas longas são parágrafos ou registros.

**Ativar edição** torna o arquivo editável, e recarregá-lo não o coloca
de volta no Modo Visualização. Enquanto um arquivo editável não tem desfazer, a barra de status mostra
**Editável, sem desfazer**; a sua dica diz por quê, e clicar nela torna o arquivo
somente leitura de novo. Veja [Arquivos sem desfazer](/docs/undo-history#files-without-undo)
para saber como as edições em massa ficam seguras ali.

![Um arquivo de texto somente leitura no disco, aberto com a faixa do Modo Visualização acima: Este arquivo está aberto para visualização, Espaço avança uma página, Backspace volta uma página, e Somente leitura no disco (sem permissão de escrita) à direita; a barra de status mostra Somente leitura](/screenshots/docs/view-mode.png "Um arquivo sem permissão de escrita abre no Modo Visualização, e a faixa diz por quê.")

Para arquivos locais existentes, Salvar grava uma substituição preparada e só a coloca
no lugar depois que o novo conteúdo completo está pronto. Se o Editora não consegue criar um
arquivo de preparação seguro, Salvar falha sem tocar nos bytes existentes. Um
arquivo com hard links, ou um que pertence a outro usuário, é gravado no próprio lugar, para que
todos os nomes do arquivo recebam o novo conteúdo e o seu dono seja mantido.

Um arquivo cuja codificação o Editora não consegue detectar, como um arquivo Shift_JIS ou GBK,
abre sem perder um byte, com a sua codificação na cor de aviso; veja
[Codificações de arquivo](/docs/workspace#file-encodings).

## Espaços em branco e a régua de colunas

O cartão **Exibição** de Configurações → Editor ativa e desativa os marcadores de espaço em branco, as
réguas, as guias de recuo, o minimapa e os números de linha. Eles são desenhados como
sobreposições leves só para as linhas visíveis, então continuam baratos em
arquivos grandes. Os outros cartões da página são **Edição** (vários cursores, renomeação e
fechamento automáticos de tags, [verificações de marcação HTML](/docs/html#markup-checks),
preenchimento automático, o índice de símbolos do projeto),
**Área de transferência**, **Indentação**, **Salvamento** (salvamento automático, salvar como administrador),
**Desempenho**, **Logs**, **CSV**, **Pré-visualizações de ficheiros** e **Exportação e impressão**.
Enquanto o modo de interface simples está ativado, o cartão Exibição avisa que os números de linha, o
minimapa e as guias de recuo ficam ocultos, digam o que disserem os seus interruptores.

As **réguas** são linhas verticais em colunas escolhidas, 80 por padrão. Em Configurações →
Editor, **Réguas** recebe uma lista (`80, 120`; em branco para nenhuma) e **Réguas por
linguagem** recebe listas que a substituem para um tipo de arquivo
(`java: 100; python: 79, 88`; um tipo de arquivo sem nada depois dos dois-pontos não tem réguas). Os nomes são os
tipos de arquivo da lista **Tipos de arquivo** da página Ortografia (`java`, `python`,
`shell`…), com qualquer combinação de maiúsculas e minúsculas; eles são guardados em minúsculas. Um texto que não pode
ser lido, como uma coluna acima de 1000 ou um nome que nenhum tipo de arquivo tem, deixa o campo
vermelho com o motivo na sua dica, e nada é salvo até você corrigir. As duas
linhas ficam esmaecidas enquanto **Mostrar réguas** está desativado. Pela paleta,
*Editor: Definir réguas…* (`editor.setRulers`) define a lista global e *Editor: Definir
réguas para esta linguagem…* (`editor.setLanguageRulers`) define as da linguagem do arquivo atual,
em que uma resposta em branco volta às réguas globais. Um
`.editorconfig` pode mover a primeira régua ou ocultar todas; veja
[Réguas e max_line_length](/docs/editorconfig#rulers-and-max_line_length).
*Exibir: Alternar réguas* (`view.toggleColumnRuler`) as mostra ou oculta.

As **guias de recuo** são linhas verticais discretas em cada nível de indentação, que atravessam
as linhas em branco e pulam as linhas dobradas, em uma cor que segue o
tema. Cada guia fica na coluna em que começa o texto do seu nível, medida
a partir do texto como ele é diagramado: ela acompanha o texto quando os números de linha ficam
mais largos ou são desativados e quando a fonte muda, e cai nas paradas de tabulação
de um arquivo indentado com tabulações e nos espaços de uma fonte proporcional. Quando você rola
para o lado, uma guia cuja coluna passou por baixo dos números de linha fica oculta. Elas
ficam ativadas por padrão; desative-as em Configurações → Editor ou com *Exibir: Alternar
guias de recuo* (`view.toggleIndentGuides`). Elas ficam ocultas no modo Zen, no modo de interface
simples e no modo de arquivo grande.

### Quebra de linha

A quebra de linha é definida por tipo de arquivo. Markdown e texto simples quebram as linhas longas na
largura do editor por padrão, porque as suas linhas são parágrafos; o código não quebra,
e rola para o lado. Cada um tem a sua própria linha em **Configurações → Editor →
Exibição**:

| Linha das Configurações | Aplica-se a | Padrão |
| --- | --- | --- |
| Quebrar linhas longas em código | Todas as linguagens, exceto Markdown e texto simples | Desativado |
| Quebrar linhas longas em Markdown e texto simples | Markdown e texto simples | Ativado |

*Exibir: Alternar quebra de linha* (`view.toggleWordWrap`, sem tecla padrão) inverte a linha
que rege o arquivo em primeiro plano, e a barra de status diz qual ela alterou.

Um buffer que recebe uma linha de 10.000 caracteres ou mais, ou uma sequência de 2.000
caracteres sem nenhum espaço (um arquivo minificado, um URI `data:` colado), fica
sem quebra, porque quebrar um texto assim é muito lento. *Exibir: Alternar quebra de linha*
quebra esse buffer mesmo assim.

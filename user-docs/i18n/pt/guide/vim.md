---
title: Modo Vim
description: "A edição modal do Vim sobre qualquer mapa de teclas, com seus movimentos, operadores, registradores, macros e linha de comando."
source: 5ad622c9f7f1
---

O Modo Vim dá ao Editora a edição modal do Vim: os modos normal, de inserção e
visual, operadores com movimentos e objetos de texto, contagens, registradores,
`.`, macros e a linha de comando `:`. Ele roda sobre o mapa de teclas que você
usa, então tudo o que o Vim não toma, como a paleta de comandos, Localizar nos
arquivos e as janelas de ferramentas, mantém os atalhos do mapa de teclas.

**O Modo Vim está em alfa.** Ele é novo: é verificado contra o Neovim, mas tem
arestas e lacunas (listadas no fim desta página). Relate o que quebrar ou se
comportar de forma diferente do Vim.

## Como ativar

- No cartão de primeira execução da página de boas-vindas, escolha **Vim**. Isso
  ativa o Modo Vim sobre o mapa de teclas VS Code.
- Ou ative **Configurações → Atalhos de teclado → Vim → Modo Vim**, sobre o mapa
  de teclas que estiver selecionado acima dele.
- Ou execute **Mapa de teclas: Ativar/desativar o modo Vim (Alfa)**
  (`vim.toggleVimMode`) pela paleta.

Enquanto ele está ativo, a ponta esquerda da barra de status mostra o modo
(`NORMAL`, `INSERT`, `VISUAL`, …), o comando que você está digitando pela
metade e `recording @a` enquanto `q` grava. No modo normal, o cursor é um bloco
sobre o caractere em que está. Clique no modo para abrir as configurações do
Vim.

O Modo Vim funciona no texto do editor ativo, nas duas metades de uma divisão,
nos próprios campos de texto do Editora (veja [Campos de texto](#text-fields)) e
nas listas e árvores das janelas de ferramentas (veja
[Janelas de ferramentas](#tool-windows)). O terminal e os cartões do Mapa do
projeto mantêm suas próprias teclas. Em um documento somente leitura, você pode
se mover, mas não alterá-lo.

## O que ele faz

O mecanismo é verificado contra o Neovim: cada caso do seu conjunto de testes
foi executado no Neovim 0.10, e o Editora precisa terminar com o mesmo texto, o
mesmo cursor e o mesmo modo.

- **Modos:** normal, inserção, substituição (`R`), visual por caractere (`v`),
  por linha (`V`) e por bloco (`Ctrl+V`), e a linha de comando. `Ctrl+O` no modo
  de inserção executa um comando do modo normal.
- **Contagens e registradores:** `3dw`, `d3w`, `2"ayy`, o registrador sem nome,
  `a`–`z` (`A`–`Z` acrescentam), `0`–`9`, `-`, `_` (descarte) e `+` / `*` para a
  área de transferência do sistema. `:set clipboard=unnamedplus` torna a área de
  transferência o padrão.
- **Operadores:** `d`, `c`, `y`, `>`, `<`, `g~`, `gu`, `gU`, `gc` (comentário,
  via Alternar comentário do Editora), `gq` (preencher, via Preencher região),
  `=` (reindentar, via Reindentar linhas), e as formas dobradas (`dd`, `yy`,
  `cc`, `>>`, `gcc`, `gUU`, `==`).
- **Movimentos:** `h j k l`, `w b e ge` e suas formas WORD, `0 ^ $ g_ |`,
  `f F t T ; ,`, `gg G`, `{ }`, `( )`, `%` (e `50%`), `H M L`, `+ - _`,
  marcas com `` ` `` e `'`, e buscas com `/`, `?`, `n`, `N`, `*`, `#`.
- **Objetos de texto:** `iw aw iW aW`, frases `is as`, parágrafos `ip ap`,
  delimitadores `i( a( i[ a[ i{ a{ i< a<` (e `ib`, `iB`), aspas
  `` i" a" i' a' i` a` ``, e tags `it at`.
- **Edições:** `x X s S C D Y`, `p P gp gP`, `J gJ`, `r`, `~`, `o O`,
  `i a I A gi gI`, `Ctrl+A` / `Ctrl+X` em números, `u` e `Ctrl+R`, e `.`.
- **Modo visual:** todos os operadores, `o` para trocar de ponta, `gv` para
  selecionar de novo, `p` para substituir a seleção, `r`, `J`, `u` / `U` / `~`,
  `Ctrl+A` e `g Ctrl+A` e, em um bloco, `I`, `A` (com `$`) e `c` digitando em
  todas as linhas.
- **Macros:** `qa` … `q`, `@a`, `@@`, uma contagem, `@:` para a última linha de
  comando.
- **Rolagem e dobras:** `Ctrl+D Ctrl+U Ctrl+F Ctrl+B Ctrl+E Ctrl+Y`,
  `zz zt zb`, e `zo zc za zR zM` nas dobras do Editora.
- **Para dentro do Editora:** `gd` vai para a definição, `gr` lista as
  referências, `K` mostra o hover, `gR` renomeia, `[d` e `]d` passam de um
  problema a outro, `gf` abre o arquivo cujo nome está sob o cursor, `gt` / `gT`
  trocam de aba, e `Ctrl+O` / `Ctrl+I` voltam e avançam pelos lugares de onde
  você saltou.

O desfazer é o do próprio editor: uma sessão de inserção, ou uma alteração no
modo normal, é um passo de desfazer, e o documento volta a ficar sem alterações
quando você desfaz até onde salvou. No modo de inserção, o editor digita como
sempre, com indentação automática, fechamento de colchetes, trechos e
autocompletar. Escape primeiro fecha uma lista de autocompletar que esteja
aberta e, na segunda vez, sai do modo de inserção.

## A linha de comando

`:` a abre na barra de status. `Up` e `Down` (ou `Ctrl+P` e `Ctrl+N`) percorrem
seu histórico, `Tab` completa o nome de um comando, e `Ctrl+R` seguido de um
registrador insere esse registrador. `Left`, `Right`, `Home` e `End` (ou
`Ctrl+B` e `Ctrl+E`) movem o cursor, que aparece como uma barra fina quando não
está no fim; digitar, `Backspace`, `Delete`, `Ctrl+W` e `Ctrl+U` atuam nele. Um
intervalo vem primeiro, como no Vim: `%`, `.`, `$`, números de linha, `'a`,
`'<,'>` para a seleção visual, `/pattern/`, e deslocamentos como `.,+3`.

| Comando | Faz |
| --- | --- |
| `:w`, `:wa`, `:q`, `:wq`, `:x`, `:qa`, `ZZ`, `ZQ` | Salvar, salvar tudo, fechar a aba, sair (o Editora pergunta sobre arquivos não salvos, como de costume) |
| `:e file`, `:e!`, `:enew`, `:sp`, `:vs` | Abrir um arquivo, reverter, um arquivo novo, dividir o editor |
| `:s/pat/rep/flags`, `:&`, `:&&`, `&` | Substituir, com os flags `g`, `c`, `i`, `I`, `n`, `e` e `&` |
| `:g/pat/cmd`, `:v/pat/cmd` | Executar um comando em cada linha que corresponde (ou que não corresponde) |
| `:d`, `:y`, `:m`, `:t` / `:co`, `:j`, `:>`, `:<`, `:pu` | Comandos de linha |
| `:sort`, `:sort n`, `:sort u`, `:sort!` | Ordenar linhas |
| `:norm keys` | Executar teclas do modo normal em cada linha do intervalo |
| `:noh`, `:set` | Limpar o realce da busca; definir uma opção |
| `:cmd edit.toggleComment` | Executar qualquer comando do Editora pelo seu id |

Os padrões usam a sintaxe do Vim, traduzida para Java: grupos `\(…\)`, `\|`,
`\+`, `\=`, `\{n,m}`, `\<` e `\>`, `\v` para "very magic", `\c` e `\C`. Em uma
substituição, `&` é a correspondência, `\1` um grupo e `\r` uma quebra de linha.
Uma busca pode ter um deslocamento (`/foo/e`, `/foo/+1`).

Com o flag `c`, `:s` pergunta sobre cada correspondência por vez. A
correspondência fica selecionada, e a barra de status pergunta
`replace with … (y/n/a/q/l/^E/^Y)?`: `y` a substitui, `n` a deixa, `a` a
substitui junto com todas as restantes, `l` a substitui e para, e `q` ou `Esc`
para. `Ctrl+E` e `Ctrl+Y` rolam. Cada substituição é seu próprio passo de
desfazer, como no Vim. Isso não pode ser executado dentro de `:g`.

`:set` conhece `ignorecase`, `smartcase`, `hlsearch`, `incsearch`, `wrapscan`,
`clipboard`, `timeoutlen`, `surround`, `number` e `wrap` (os dois últimos são os
números de linha e a quebra de linha do Editora).

`:registers` lista os registradores que contêm algo; escolha um para colocá-lo
depois do cursor. `:marks` lista as marcas; escolha uma para saltar até ela. As
marcas guardam sua linha e coluna como as do Vim: linhas adicionadas ou
excluídas acima de uma marca a deslocam, e uma marca vai junto com sua linha
quando a linha é excluída.

![Shelf.java no Modo Vim com três linhas selecionadas no modo Visual Line e a linha de comando na barra de status mostrando :'<,'>s/total/sum/g](/screenshots/docs/vim-mode.png "Uma substituição sobre uma seleção Visual Line, digitada na linha de comando.")

## Seu vimrc

O Modo Vim lê `vimrc` na pasta de configuração do Editora (`~/.editora/vimrc`).
**Mapa de teclas: Editar o vimrc do modo Vim** (`vim.editVimrc`) o abre e, na
primeira vez, escreve um inicial com exemplos. Ele é lido quando o Modo Vim
inicia e de novo quando você troca de aba depois de salvá-lo; **Mapa de teclas:
Reler o vimrc do modo Vim** o lê na hora, assim como `:source $MYVIMRC`.

```vim
let mapleader = "\<Space>"
nnoremap <leader>w :w<CR>
nnoremap <leader>p <Action>(palette.show)
nnoremap <leader>f <Cmd>nav.gotoFile<CR>
inoremap jk <Esc>
cnoremap <C-a> <Home>
set ignorecase smartcase
source ~/.vimrc
```

- **Mapeamentos:** `map`, `noremap` e suas formas `n`, `v`, `x`, `o`, `i` e `c`
  (linha de comando), `map!` e `noremap!` (modo de inserção e linha de comando),
  `unmap` e `mapclear` nas mesmas formas, `<leader>`, `<Nop>`, e `<silent>`,
  `<buffer>` e `<nowait>`, que são aceitos e não fazem mais nada.
  Uma tecla que inicia um mapeamento mais longo espera pelo resto, até
  `timeoutlen` (um segundo), e a dica na parte de baixo da janela lista o que
  pode vir em seguida: pressione `<Space>` e espere para ver seus mapeamentos
  de leader.
- **Comandos do Editora:** `<Action>(id)`, como no IdeaVim, ou `<Cmd>id<CR>`. A
  página [Comandos](/commands) lista todos os comandos com seu id.
- **Mapeamentos `<expr>` e `let`:** o lado direito de um mapeamento `<expr>` é
  uma expressão, e seu valor são as teclas. Por exemplo,
  `nnoremap <expr> j v:count ? 'j' : 'gj'` e `nnoremap <expr> n 'Nn'[v:searchforward]`.
  As expressões têm números e strings (com `"\<Esc>"` para uma tecla), `?:`,
  `&&`, `||`, comparações incluindo `=~`, aritmética, `.` e `..`, indexação e
  fatiamento, `v:count`, `v:count1`, `v:searchforward`, `v:register`, opções
  (`&ignorecase`) e variáveis definidas com `let g:name = …`. As funções são
  `mode()`, `col()`, `line()`, `getline()`, `getcmdtype()`, `getcmdline()`,
  `getcmdpos()`, `expand('%')` (e `%:p`, `%:t`, `%:h`, `<cword>`), `has()`,
  `exists()`, `len()`, `empty()`, `toupper()`, `tolower()`, `repeat()` e mais
  algumas. Funções Vimscript suas (`function!`) não são lidas.
- **Um arquivo para todos os editores:** as linhas que o Modo Vim não pode usar
  são ignoradas e contadas uma vez, no log de mensagens; linhas de plugins e de
  exibição (`Plug`, `syntax`, `colorscheme`, `autocmd`, …) são puladas em
  silêncio. As linhas dentro de `if has('editora')` (ou do `has('ide')` do
  IdeaVim) são lidas e outros blocos `if` não, então as seções `if has('nvim')`
  continuam sendo do Neovim.

## Surround e janelas

Os comandos do vim-surround vêm embutidos (`:set nosurround` os desliga):

| Teclas | Faz |
| --- | --- |
| `ysiw)` | Envolve uma palavra com `(` `)`; `ys` aceita qualquer movimento ou objeto de texto |
| `yss]` | Envolve o texto da linha |
| `cs"'` | Troca o `"` em volta por `'` |
| `cst<em>` | Troca a tag em volta por `<em>` |
| `ds(` | Apaga os parênteses em volta e os espaços dentro deles |
| `S"` no modo visual | Envolve a seleção (em linhas próprias com `V`) |

`(`, `[` e `{` envolvem com um espaço por dentro, `)`, `]`, `}` (ou `b`, `r`,
`B`) sem espaço; `<` ou `t` pede uma tag.

`Ctrl+W` seguido de `s` ou `v` divide o editor, `w`, `p` ou `h j k l` vai para
a outra metade, `q` ou `c` fecha a divisão, e `o` mantém só esta. `Ctrl+W` é do
Editora no modo normal até você entregá-lo ao Vim em
**Configurações → Atalhos de teclado → Vim**.

## Vários cursores

Com vários cursores (adicionados com `Alt`+clique, **Adicionar cursor
acima/abaixo** ou **Selecionar todas as ocorrências**), um comando do modo
normal é executado em cada cursor:

- `x`, `dw`, `ciw`, `yss)`, uma contagem, um registrador ou `.` funcionam em
  cada cursor, e `u` desfaz todos de uma vez.
- Um comando que inicia o modo de inserção (`A`, `o`, `cw`) digita em todos os
  cursores, e `Esc` traz cada cursor um caractere para trás, como no Vim. Um
  segundo `Esc` deixa um só cursor.
- O modo visual, a linha de comando `:`, a busca com `/` e `?`, o desfazer e a
  gravação de uma macro dizem respeito à janela, não a um cursor. Eles são
  executados uma vez, no cursor principal, e os outros cursores somem.
- Uma cópia (yank) em vários cursores guarda no registrador o texto do último.

## Campos de texto

Uma caixa de texto para escrever, como a mensagem de commit, o corpo de um pull
request ou de uma nota, ou o prompt do agente, também tem os modos do Vim. Ela
começa no modo de inserção, então você pode digitar logo. `Esc` passa para o
modo normal, em que o texto ganha um leve tom de cor, e a barra de status mostra
o modo enquanto a caixa tem o teclado. Sem nada digitado pela metade, um segundo
`Esc` faz o que faz sem o Vim (fecha a caixa de diálogo), e `Tab` continua indo
para o próximo controle. `u` é o desfazer da própria caixa. Registradores,
opções e os mapeamentos do seu vimrc são os do editor. Comandos que agem sobre
arquivos, como `:w`, não fazem nada ali.

Um campo de uma linha, como Procurar, a paleta de comandos ou um prompt, não tem
modos. Ele recebe as teclas de edição da linha de comando do Vim: `Ctrl+W` apaga
a palavra antes do cursor, `Ctrl+U` tudo antes dele, `Ctrl+H` um caractere, e
`Ctrl+R` seguido do nome de um registrador insere esse registrador. Cada uma
funciona só enquanto a tabela do modo de inserção abaixo entrega essa tecla ao
Vim. Todas as outras teclas digitam, como de costume.

## Janelas de ferramentas

Na lista, árvore ou tabela de uma janela de ferramentas, como a árvore do
Projeto, Estrutura, Marcadores, Problemas ou o Histórico do Git, os movimentos
do Vim movem a seleção:

| Teclas | Faz |
|------|------|
| `j` / `k` | Desce / sobe uma linha, com contagem (`5j`) |
| `h` / `l` | Em uma árvore: recolhe ou vai para o pai / expande ou entra |
| `gg` / `G` | A primeira / última linha; `5G` a linha 5 |
| `Ctrl+D` / `Ctrl+U` | Uma página para baixo / para cima |
| `o` | Abre a linha, como `Enter` faz |
| `/` | Vai para o campo de filtro da janela de ferramentas, quando ela tem um |

Cada tecla faz o que a seta correspondente ou `Enter` faz naquela janela de
ferramentas, então o tratamento próprio dela continua valendo. Todas as outras
teclas são da janela de ferramentas, como sem o Vim, e `Esc` descarta uma
contagem digitada pela metade.

## Sneak e easymotion

O vim-sneak e o vim-easymotion vêm embutidos e ficam desligados até você
ativá-los, como no IdeaVim. Use `:set sneak` e `:set easymotion`, ou mantenha as
linhas `Plug 'justinmk/vim-sneak'` e `Plug 'easymotion/vim-easymotion'` do seu
vimrc, que os ativam.

- **Sneak:** `s` e dois caracteres saltam para onde eles aparecem em seguida, e
  `S` para onde apareceram antes. Funciona entre linhas, uma contagem escolhe
  uma correspondência mais adiante, e a correspondência diferencia maiúsculas de
  minúsculas, como no padrão do vim-sneak. `;` e `,` repetem o último sneak (até
  um `f` ou `t`), e `s` seguido de `Enter` o faz de novo. Depois de um operador,
  é `z` / `Z` (`dzab` apaga até `ab`), e no modo visual `s` / `Z`. Enquanto ele
  está ativo, `s` e `S` deixam de ser os comandos de substituição do Vim; use
  `cl` e `cc`.
- **easymotion:** `<leader><leader>` seguido de `w`, `b`, `e`, `ge`, `W`, `B`,
  `E` ou `gE` rotula cada palavra visível (**Ir: AceJump palavra**). `j` ou `k`
  rotula cada linha visível, e `f`, `F`, `t`, `T` ou `s` pede um caractere
  primeiro. Digite um rótulo para saltar. Os rótulos cobrem todo o texto
  visível, não só uma direção, e não acompanham um operador.

## Teclas Control

Algumas teclas Control significam uma coisa para o Vim e outra para o seu mapa
de teclas: `Ctrl+D` rola no Vim e adiciona a próxima correspondência no VS Code,
`Ctrl+P` sobe no Vim e abre arquivos na maioria dos editores.
**Configurações → Atalhos de teclado → Vim** lista todas as teclas Control que o
Modo Vim conhece, para o modo normal e para o modo de inserção, e deixa você
entregar cada uma ao Vim ou ao Editora; **Mapa de teclas: Atribuir tecla Ctrl do
Vim…** (`vim.setControlKey`) faz o mesmo pela paleta. Uma tecla entregue ao
Editora faz o que o mapa de teclas acima lhe atribui.

Os padrões dão ao Vim as teclas que seus usuários usam sem pensar: rolagem,
refazer, a lista de saltos, incremento e decremento, seleção de bloco e, no modo
de inserção, apagar a palavra ou a linha antes do cursor. Eles deixam para o
Editora copiar (`Ctrl+C`), a paleta de comandos e os arquivos (`Ctrl+P`),
`Ctrl+G`, `Ctrl+N`, `Ctrl+H` e o `Ctrl+W` do modo normal. Os atalhos com Alt e ⌘
continuam sempre sendo do Editora.

## O que ainda não existe

- O modo de rótulos do Sneak, o easymotion depois de um operador, e funções
  Vimscript suas (`function!`), listas e dicionários.
- `=` em Python e em texto simples.
- Nos campos de texto: seleções de bloco (um campo tem uma seleção), o realce da
  busca e os comandos `:` que agem sobre arquivos.
- Os plugins Lua do Neovim, que estão fora do escopo.

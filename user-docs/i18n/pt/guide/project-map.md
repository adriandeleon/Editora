---
title: Mapa do projeto
description: "Navegue por um projeto como colunas em uma tela, visualize arquivos em cartões, pesquise no mapa e oriente-se com a visão geral."
source: 6da82e76ffcf
---

O Mapa do projeto mostra o projeto em uma tela espacial, em uma **janela
própria**: uma coluna por pasta, a estrutura de um arquivo depois dela, e
cartões de código somente leitura que respondem às perguntas de código do editor
ao lado do mapa. A
[janela de ferramentas Projeto](/docs/workspace#projects) continua mostrando a árvore.

## Início rápido

1. Pressione `Alt+Shift+1` (`⇧⌘1` no macOS, `C-c o m` no Emacs) para abrir a janela do mapa.
2. Clique em uma pasta para abrir a coluna dela; clique em um arquivo para abri-lo no editor.
3. Clique no **olho** de um arquivo, ou pressione `Shift+Enter`, para ter um cartão de pré-visualização somente leitura.
4. Digite em **Pesquisar no mapa…** (`Ctrl+F`, `C-s` no Emacs) para encontrar qualquer arquivo, `@declaration` ou `%text`.
5. `Alt+Left` / `Alt+Right` voltam e avançam; **?** lista todos os gestos e teclas.

## Teclado

A tela pode ser navegada inteiramente pelo teclado.

| Tecla | Resultado |
| --- | --- |
| `Alt+Shift+1` (`⇧⌘1` no macOS, `C-c o m` no Emacs) | Abrir ou fechar a janela do mapa, de qualquer lugar |
| `Alt+F1` (`C-c o r` no Emacs) | Mostrar o arquivo ativo no mapa, de qualquer lugar |
| Teclas de seta | Mover-se ao longo da direção do mapa (para dentro de uma pasta, da estrutura de um arquivo ou de uma declaração; de volta ao pai) e entre irmãos |
| `Ctrl+N` / `Ctrl+P` | Selecionar o irmão seguinte ou anterior |
| `Page Down` / `Page Up` | Mover dez linhas, parando no fim da coluna |
| `Home` / `End` | Selecionar a primeira ou a última linha da coluna (`Shift+Home`: a primeira linha da primeira coluna) |
| Digitar um nome | Saltar para a próxima linha da coluna cujo nome começa com o que você digitou |
| `Enter` ou `Space` | Abrir o arquivo selecionado ou o cartão de uma declaração, ou expandir ou recolher a pasta selecionada |
| `Shift+Enter` | Abrir ou fechar o cartão de pré-visualização do arquivo ou da declaração selecionados |
| `Backspace` | Selecionar o pai (a pasta do projeto, a partir da primeira coluna) |
| `Alt+Left` / `Alt+Right` | Voltar ou avançar pelos lugares que você visitou |
| `Ctrl+F` (`⌘F` no macOS, `C-s` no Emacs) | Pôr o foco no campo de pesquisa do mapa |
| `F3` / `Shift+F3` | Ir para o resultado seguinte / anterior da pesquisa |
| `/` | Pôr o foco no filtro da coluna atual; `Enter` ali volta ao mapa no primeiro resultado |
| `Ctrl+0` (`⌘0` no macOS) | Ajustar o mapa inteiro |
| `F2` | Renomear o arquivo ou a pasta selecionados |
| `Delete` | Excluir a seleção, como na árvore |
| Tecla Menu ou `Shift+F10` | Abrir o menu de contexto da linha selecionada, com Pré-visualizar, Estrutura, Notas pessoais, Dependências, Fechar coluna e Fechar os outros ramos |
| `Alt`+setas / `Alt`+`Shift`+setas | Em um cartão com foco: movê-lo / redimensioná-lo |
| `Ctrl+F` (`⌘F` no macOS, `C-s` no Emacs) | Em um cartão com foco: localizar no cartão; `Enter` / `Shift+Enter` ou `F3` / `Shift+F3` percorrem os resultados |
| `Alt+Page Up` / `Alt+Page Down` | Em um cartão de declaração: mostrar a declaração anterior / seguinte do arquivo. Em um cartão de arquivo: mover o cursor para a declaração antes / depois dele |
| `Ctrl+Right` / `Ctrl+Left` (`⌘` no macOS) | Enquanto um percurso é reproduzido: a parada seguinte / anterior |
| Tecla Menu ou `Shift+F10` | Em um cartão com foco: abrir o menu dele no cursor (veja [Ler código em um cartão](/docs/project-map-code#reading-code-in-a-card)) |
| `Alt+7` (mapas de teclas do Emacs e do IntelliJ; `⌘7` no IntelliJ no macOS) | Em um cartão com foco: abrir a coluna Estrutura dele e entrar nela, ou voltar ao cartão |
| `F12` / `Shift+F12` (mapas de teclas CUA e VS Code) | Em um cartão com foco, ou em uma linha de declaração: Ir para a definição / Localizar usos, respondidos como cartões no mapa |
| `Ctrl+Shift`+setas | Levar o teclado para o cartão mais próximo naquela direção, a partir de um cartão ou da linha selecionada |
| Tecla de Arquivos recentes (`Ctrl+E` no IntelliJ, `Ctrl+R` no VS Code) | Passar para outro cartão aberto pelo nome |
| `F7` / `Shift+F7` | A alteração seguinte / anterior no cartão Alterações |
| `Escape` | Em um cartão: fechar a barra de localizar e depois o cartão. No mapa: encerrar um percurso em reprodução, fechar os cartões abertos (não os fixados), depois limpar a pesquisa (o seu lugar fica; `Alt+Left` volta para antes dela) e depois voltar à janela do editor |

Essas teclas chegam ao mapa em todos os mapas de teclas enquanto ele tem o foco,
incluindo as combinações que um mapa de teclas associa a outra coisa, como
`Ctrl+N` ou `Ctrl+0`. `Tab`
só se move entre os controles que você vê.

**Cada linha e cada botão do mapa é um comando.** As opções e os itens do menu
⋯, os filtros e **Limpar**, a barra de zoom, as setas e a lista dos resultados
da pesquisa, os controles Mostrar ocultos, bloquear e fechar de uma coluna, as
linhas dos menus de uma linha, de uma declaração e de um cartão, os botões, a
barra de localizar e a margem de um cartão, e as barras e menus dos cartões
Alterações, Histórico, Dependências, Métricas de código e Grafo de símbolos têm,
cada um, um comando *Mapa do projeto:* (`projectMap.toggleFollowDebugger`,
`projectMap.showSymbolGraph`, `projectMap.cardPin`, …).

- Execute-os pela Paleta de comandos, ou dê-lhes teclas em Configurações →
  Mapas de teclas; uma linha de menu mostra a sua tecla.
- Cada um age sobre o ponto onde está o teclado do mapa: a linha selecionada, o
  cartão, o lugar dentro de um cartão.
- Vistas de trabalho, percursos, os lugares da trilha de navegação e os cartões
  abertos são escolhidos em uma lista (`projectMap.showWorkingSet`, `projectMap.playTrail`,
  `projectMap.breadcrumb`, `projectMap.switchCard`).
- Onde a linha ou o botão não faria nada, a linha de status do mapa diz por quê.

## A janela do mapa

Clique em **Mapa** ao lado do campo de pesquisa da janela de ferramentas
Projeto, pressione
`Alt+Shift+1` (`⇧⌘1` no macOS, `C-c o m` no Emacs), ou execute *Projeto:
abrir / fechar a janela do mapa do projeto* (`project.toggleMapView`) para
abri-la; se já estiver aberta, ela vem para a frente. A tecla e o comando
funcionam mesmo com a janela de ferramentas Projeto fechada, e fecham a janela do
mapa quando é ela a janela em uso.

![A janela do Mapa do projeto: colunas para as pastas debug, java e src, uma coluna intitulada main / java / com / example / shelf para uma cadeia de pastas de filho único com Shelf.java selecionado, a coluna Estrutura do arquivo e uma coluna listando o record, o campo, o construtor e os métodos da classe Shelf](/screenshots/docs/project-map.png "O Mapa do projeto acompanha o arquivo aberto: uma coluna por pasta, pastas de filho único encadeadas em uma só coluna, e a Estrutura de um arquivo depois dela.")

- **Uma janela própria.** A janela do mapa pode ser redimensionada e ficar ao
  lado da janela do editor ou em outra tela. Ela não fica por cima da janela do
  editor: abrir um arquivo pelo mapa traz a janela do editor para a frente. Ela
  fecha junto com a sua janela do editor ou o seu projeto.
- **Lembrada.** Se a janela estava aberta, onde, e se estava maximizada fica
  guardado por espaço de trabalho, então um espaço de trabalho que tinha o mapa
  aberto da última vez o reabre, mesmo com a janela de ferramentas Projeto
  fechada.
- **Sem um projeto**, o mapa fica na pasta em que você o abriu enquanto você
  abre arquivos e troca de aba; feche-o e abra-o de novo para mapear a pasta da
  aba atual.
- **Uma linha de status própria.** Tudo o que o mapa tem para dizer aparece na
  linha de status abaixo do mapa, não na janela do editor: uma pasta que ele não
  consegue ler, o limite de linhas, o que a pesquisa encontrou, e o resultado de
  uma movimentação, de um desfazer ou de uma exclusão.
- **Ajuda.** O botão **?** lista todos os gestos do mouse e todas as teclas,
  incluindo cartões, notas, a pesquisa e como descobrir onde você está, no seu
  idioma.
- **Leitores de tela** leem as linhas na tela como uma árvore, e a linha
  selecionada tem o foco do leitor. Eles anunciam os estados dela, a pasta em
  que está, a sua posição entre as linhas visíveis e, durante uma pesquisa, qual
  resultado ela é ("resultado 2 de 14").

## Colunas

O mapa mostra o projeto como colunas no estilo Miller: selecionar uma pasta
revela os filhos dela na coluna seguinte, e vários ramos abertos ficam lado a
lado sem se misturar.

A primeira coluna lista os arquivos e as pastas do próprio projeto sob o nome do
projeto. Clique nesse título (ou no primeiro item da trilha de navegação) para
selecionar a pasta do projeto, e clique nele com o botão direito para ver o menu
da pasta.

Uma cadeia de pastas de filho único, como `src/main/java/com/acme` em um projeto
Java, abre com um clique e aparece como **uma só coluna** intitulada
`src / main / java / com / acme`; cada pasta da cadeia continua na
trilha de navegação.

- **Clique em um arquivo** para abri-lo em uma aba do editor. Se preferir
  selecionar arquivos com um clique e abri-los com um clique duplo ou `Enter`, desative **Um clique
  abre os arquivos** no menu ⋯.
- **Clique em uma pasta** para selecioná-la e mostrar a coluna dela; clicar em
  uma pasta que já está aberta a seleciona e traz a coluna dela para a vista. A
  **seta** de uma pasta a expande ou recolhe, e o **×** de uma coluna fecha esse
  ramo (uma cadeia de pastas inteira de uma vez).
- ⋯ → **Recolher tudo** arruma o mapa até o caminho em que você está: fecha
  todas as colunas menos a primeira e as que levam à seleção, com os cartões
  abertos a partir delas. **Fechar os outros ramos** em uma linha mantém só o
  caminho até essa linha.
- ⋯ → **Direção** define a direção: da esquerda para a direita (o padrão), da
  direita para a esquerda, de cima para baixo ou de baixo para cima. A direção
  dos conectores e a navegação com as setas mudam juntas, e a direção fica
  guardada por espaço de trabalho.
- Arraste o cabeçalho de uma coluna para reposicioná-la e use o cadeado dela
  para evitar movimentos acidentais. O cadeado só aparece enquanto você usa essa
  coluna (o ponteiro está sobre ela ou o teclado está nela) ou depois de
  bloqueada.
- As colunas se dimensionam pelo nome carregado mais longo, até um limite. Um
  nome mais longo é encurtado onde difere dos vizinhos, mantendo a extensão,
  para que nomes parecidos continuem distintos; a dica tem o nome completo.
- Arquivos e pastas ignorados, de dependências (`node_modules`), de terceiros
  (vendored) e gerados são **desenhados esmaecidos**, e a dica deles diz por quê.
  ⋯ → **Ocultar ignorados e gerados** os tira do mapa.
- Clique no **ícone de estrutura** de um arquivo, logo antes do olho, para abrir
  uma coluna com as classes, os métodos ou os títulos dele. Veja [Estrutura do arquivo](/docs/project-map-code#file-structure).

Os arquivos ocultos (com ponto) seguem **Configurações → Espaço de trabalho →
Mostrar arquivos ocultos na árvore do projeto**, que vem ativado por padrão: `.github/`, `.editorconfig`,
`.gitignore` e `.env` são arquivos do projeto. O próprio `.git` do repositório
nunca é listado, com a configuração ativada ou desativada. A caixa **Mostrar
ocultos** de uma coluna sobrepõe a configuração só para aquela pasta.

### Deslocar e ampliar

- Arraste em qualquer lugar para deslocar, inclusive a partir de uma linha, e use
  a roda do mouse para ampliar ou reduzir em torno do ponteiro; `Shift` ou `Alt`
  com a roda desloca em vez disso.
- **Ajustar**, **Centralizar seleção** e **Redefinir** recentralizam a
  disposição. O zoom vai de 15% a 225%, então Ajustar consegue mostrar até um
  mapa grande.
- Abaixo de 60%, as colunas viram **blocos com rótulo**: cada linha é uma barra,
  os resultados ficam na cor de destaque, e cada coluna recebe como rótulo o seu
  título, quantos itens lista e quantos correspondem.
- A visão geral no canto pode ser clicada ou arrastada; ela fica no mapa e é
  ocultada em janelas pequenas. Quando a barra de zoom ou a visão geral cobre
  uma linha sob o ponteiro, ela esmaece e deixa o ponteiro passar até essa linha.

### Filtros

Filtre globalmente pelo estado aberto, não salvo, alterado no Git, com marcador,
com Notas pessoais, **Problemas** ou **TODOs**, e pelo tipo de arquivo. Os
resultados e as pastas que os contêm
ficam em evidência enquanto todo o resto esmaece (ainda legível), ou sai do mapa
com **Ocultar o resto**. O chip do Git inclui os arquivos dentro de uma pasta
nova não rastreada. **Limpar** desliga os filtros e limpa a pesquisa. Toda
coluna que não é a raiz também tem um filtro de nome aproximado e uma caixa
**Mostrar ocultos**.

**Ocultar o resto**, uma caixa de seleção na linha dos filtros, tira do mapa as
linhas que um filtro não seleciona em vez de esmaecê-las, então só ficam os
resultados e as pastas que levam a eles. Sem nenhum filtro ativo, não faz nada.

- As linhas ocultas são sempre contadas: um selo âmbar **N linhas ocultas**
  aparece ao lado da caixa, e a contagem no cabeçalho de cada coluna mostra
  *mostradas/total* (por
  exemplo `1/5`).
- Uma linha em itálico *N ocultas* fica abaixo das linhas da coluna, ou na sua
  linha vazia quando não sobra nada na coluna.
- As linhas **+N mais…** e **Pasta vazia** ficam, e as colunas abertas de uma
  pasta oculta desaparecem com ela.
- Desmarque a caixa para trazer de volta as linhas esmaecidas. A escolha fica
  guardada por espaço de trabalho.

### O menu de opções

O **menu de opções (⋯)** tem, em três grupos:

- as opções **Manter o zoom atual**, **Focar a nova coluna**, **Um clique abre
  os arquivos**, **Compactar cadeias de pastas**, **Linhas compactas**, **Ocultar
  ignorados e gerados**, **Mostrar alterações recentes**, **Mostrar dependências
  da seleção**, **Seguir o depurador**, **Mostrar os chamadores como cartões**,
  **Afastar cartões**, **Ocultar todas as notas pessoais abertas**, **Sempre
  selecionar o arquivo aberto**, **Direção ▸** e **Máximo de cartões abertos ▸**;
- **Mostrar o arquivo ativo**, **Visão geral do projeto**, **Dependências do
  projeto**, **Métricas de código do projeto**, **Revisar alterações**,
  **Cartões abertos**, **Arrumar cartões**, **Reunir cartões**, **Recolher
  tudo**, **Vistas de trabalho ▸** e **Percursos ▸**;
- **Imprimir…**, **PDF…** e **Exportar ▸**.

Manter o zoom atual, Focar a nova coluna, Um clique abre os arquivos, Compactar
cadeias de pastas, Seguir o depurador, Mostrar os chamadores como cartões e
Afastar cartões vêm ativados por padrão; todas as opções liga/desliga, exceto
Ocultar todas as notas pessoais abertas, ficam guardadas por espaço de trabalho.

Com Manter o zoom atual e Focar a nova coluna, abrir uma pasta preserva a escala
atual e traz a nova coluna dela para a vista, e um novo cartão fica centralizado
na janela. Desativar a preservação do zoom restaura o ajuste ao conteúdo quando o
mapa se expande.

**Linhas compactas** cabe mais linhas na tela; cada coluna então mostra o seu
filtro, Mostrar ocultos e o cadeado só enquanto o ponteiro está sobre ela, ela
contém a seleção, ou um deles está definido.

### Menus das linhas

Clique com o botão direito em um nó para ver **Pré-visualizar**, **Mostrar
estrutura**, **Notas pessoais**, **Fechar coluna** e **Fechar os outros
ramos**, e depois as mesmas ações de Novo, Maven, renomear, excluir, mostrar,
terminal, Histórico local e Git disponíveis na árvore.

- O menu de um arquivo acrescenta **Teste / sujeito relacionado**, e o de uma
  pasta acrescenta **Localizar na pasta…** e Git ▸ **Mostrar histórico do Git**
  (veja
  [Seguir o código](/docs/project-map-code#following-the-code)).
- Um arquivo ou uma pasta também tem **Copiar link permanente**; uma pasta ou um
  arquivo de código-fonte, **Dependências**; uma pasta, **Métricas de código**;
  e um arquivo ou uma pasta alterados, **Mostrar alterações** (veja [Dependências e métricas de código](/docs/project-map-review#dependencies-and-code-metrics)
  e [Revisar alterações](/docs/project-map-review#reviewing-changes)).
- Renomear, Nova pasta, Excluir, Desfazer movimentação e Mostrar ficam na
  janela do mapa e perguntam ali; uma pasta ou um arquivo criado pelo mapa é
  mostrado e selecionado nele. As outras ações trazem a janela do editor para a
  frente.

## Cartões de pré-visualização

Clique no **olho** de um arquivo (ou selecione-o e pressione `Shift+Enter`) para
ter um cartão de pré-visualização somente leitura, móvel, redimensionável e com
realce de sintaxe, na fonte do editor;
clique no olho de novo, ou pressione `Shift+Enter` de novo, para fechá-lo.

- A pré-visualização usa o texto não salvo do buffer quando existe, avisa
  isso e acompanha as edições seguintes. **Abrir** a transforma em uma aba
  normal do editor.
- Um cartão de código abre depois do cabeçalho de licença do arquivo.
- O selo de Notas pessoais de um arquivo abre o cartão de pré-visualização dele
  com as notas presas ao lado (veja [Notas em cartões](/docs/project-map-review#notes-on-cards)). O selo de uma pasta abre um
  cartão de nota editável para a pasta.

![Um cartão de pré-visualização somente leitura de Shelf.java no Mapa do projeto, aberto depois da coluna do arquivo e ligado à sua linha por um conector, mostrando Java com realce de sintaxe, com a última alteração do arquivo e os botões do cartão no cabeçalho](/screenshots/docs/project-map-card.png "Um cartão de pré-visualização abre na direção do mapa, depois da coluna do arquivo.")

Os cartões servem para uma olhada ao lado do mapa; **Abrir** leva o arquivo ao
editor para ler e editar. O cadeado de um cartão diz isso: *Pré-visualização
somente leitura; abra para editar*.

### Onde um cartão abre

Um cartão, de código ou de nota, abre da mesma forma que uma nova coluna: depois
da coluna da sua linha, na direção do mapa (à direita dela quando o mapa vai da
esquerda para a direita, abaixo dela quando vai para baixo, e assim por diante),
na altura da sua linha, e depois de qualquer coluna ou cartão já aberto ali.

- Um segundo cartão aberto a partir de uma linha da mesma coluna se alinha com o
  primeiro: na mesma borda esquerda e abaixo dele quando o mapa vai para os
  lados, no mesmo topo e ao lado dele quando vai para cima ou para baixo.
- O mapa então se desloca para pôr o cartão no meio da janela, com a sua linha
  ainda à vista. Isso segue **Focar a nova coluna** no menu de opções (⋯), como
  acontece com as colunas.
- Com Focar a nova coluna desativado, o mapa nunca se desloca por causa de um
  cartão: um cartão abre depois da sua coluna quando há espaço na janela, e
  senão ao lado da coluna, na altura da sua linha, sem cobrir as pastas que levam
  ao arquivo, o lugar onde a próxima coluna dele vai abrir, a barra de zoom ou a
  visão geral.
- Um cartão de declaração aberto a partir da coluna Estrutura de um cartão abre
  à direita dela, na altura da sua linha, e um aberto a partir da coluna
  Estrutura do mapa abre depois dessa coluna.
- **Mover para espaço livre** no menu de um cartão o posiciona de novo.
- **Os cartões saem do caminho uns dos outros.** Quando um cartão de código
  abre, ou você o arrasta, redimensiona ou move com as teclas, os cartões que ele
  cobre se afastam no sentido transversal à direção do mapa (para baixo ou para
  cima quando ela é horizontal, para a direita ou para a esquerda quando é para
  baixo ou para cima) e, por sua vez, empurram os cartões que passam a cobrir. O
  cartão que você moveu fica onde você o pôs. Um cartão que seria empurrado
  acima do topo do mapa (ou além da sua borda esquerda) vai para o outro lado,
  para que a barra de título continue ao alcance. Desative isso com ⋯ →
  **Afastar cartões**;
  os cartões trazidos de volta de uma vista de trabalho ou da última sessão nunca
  empurram.
- ⋯ → **Arrumar cartões** move os cartões que se cobrem até que nenhum cubra
  outro. Cada um se move no sentido transversal à direção do mapa (para baixo
  quando ela é horizontal, para a direita quando é para baixo ou para cima),
  para além do cartão que cobria, com a sua coluna Estrutura e as suas notas; os
  cartões que não cobrem nada ficam onde estão.
- ⋯ → **Reunir cartões** coloca todos os cartões abertos em fileiras na janela,
  os usados mais recentemente primeiro, longe da barra de zoom e da visão geral:
  um jeito rápido de recuperar cartões deixados para trás ao deslocar o mapa. As
  fileiras que não cabem continuam abaixo.

### Mover-se entre cartões

Os cartões de pré-visualização e de nota ficam no mapa como colunas: deslocar o
mapa os leva junto, o zoom os escala com as colunas em volta, e você pode
arrastar um cartão para além da borda da janela e voltar a ele depois.

- A visão geral marca cada cartão aberto, e ⋯ → **Cartões abertos** os lista,
  os usados mais recentemente primeiro; clique em uma marca ou escolha um para
  trazer esse cartão de volta à vista com o teclado nele.
- **Trocar de cartão…**, o primeiro item desse menu, ou a tecla de Arquivos
  recentes digitada no mapa
  (`Ctrl+E` no mapa de teclas do IntelliJ, `Ctrl+R` no do VS Code), lista os
  cartões abertos pelo nome, começando pelo que você estava antes: digite para
  filtrar, `Enter` para
  ir até ele.
- `Ctrl+Shift`+setas levam o teclado para o cartão mais próximo naquela
  direção, a partir de um cartão ou da linha selecionada do mapa; o mapa só se
  move quando esse cartão está parcialmente fora da vista.
- Com um cartão em foco, `Alt`+setas o movem e `Alt`+`Shift`+setas o
  redimensionam. O canto de redimensionamento de um cartão fica sob o ponteiro em
  qualquer zoom.
- Os cartões, a barra de zoom e a visão geral nunca escondem uns aos outros.
  Cada cartão também mantém um conector ativo até a sua linha de origem.

### O que um cartão mostra

- As pré-visualizações de imagem aceitam os formatos bitmap comuns.
- O cartão de um arquivo binário mostra o tamanho, o tipo e a data, com
  **Mostrar no gerenciador de arquivos** em vez dos bytes.
- Um arquivo muito longo é colorido só nas primeiras linhas, e o cartão diz
  quantas. Um cartão cortado no limite de exibição diz quanto mostra (*Mostrando
  as linhas 1–7.515 de 9.135*) e termina em uma linha, *A pré-visualização
  termina aqui; Abrir para ler o resto*, que abre o arquivo quando você clica
  nela.
- Os botões **−** e **+** próprios de um cartão de texto ou de imagem
  dimensionam o conteúdo dele por cima do zoom do mapa, para que um cartão
  continue legível quando o mapa está reduzido.

No máximo **oito cartões** ficam abertos ao mesmo tempo por padrão,
pré-visualizações e notas juntas; abrir mais um substitui o usado há mais tempo
que não está fixado. ⋯ → **Máximo de cartões abertos ▸** escolhe outro limite
(6, 8, 12, 16 ou 24), guardado por espaço de trabalho; **Mapa do projeto: Mais
cartões abertos** e **Menos cartões abertos** percorrem os valores. Baixá-lo
fecha os cartões não fixados usados há mais tempo que passam do novo limite.
Uma pergunta respondida como cartões (Localizar usos, chamadores…)
abre dois a menos que o limite, seis por padrão. Cada cartão de código aberto é
um editor ativo próprio, com cerca de 2,3 MB de memória, então um limite maior
custa memória, não velocidade. Os cartões Visão geral, Alterações, Histórico,
Dependências, Métricas de código, Grafo de símbolos e Documentação existem um de
cada e não contam para o limite.

- **Fixe** um cartão pela barra de título, ou com **Cartão** ▸ **Fixar cartão** no menu dele, para
  mantê-lo aberto até você fechá-lo com o seu próprio **×**: ele nunca é fechado
  para abrir espaço, e fechar a pasta dele, **Recolher tudo**, **Fechar os
  outros ramos**,
  `Escape` no mapa ou um percurso que avança o deixam aberto. Quando todos os
  cartões estão fixados, um novo cartão é recusado, e a linha de status pede que
  você desafixe um.
- **Localize em um cartão** com `Ctrl+F` (`⌘F` no macOS, `C-s` no Emacs) enquanto o
  cartão tem o teclado, ou com **Localizar no cartão…** no menu dele. Uma barra
  de localizar abre sob a barra de título com *k de N*, anterior e próximo, e
  **Aa** para diferenciar maiúsculas e minúsculas. Cada resultado fica
  destacado, o atual com mais força. `Enter` e
  `Shift+Enter` (ou `F3` e `Shift+F3`) percorrem os resultados. `Escape`
  fecha a barra de localizar com o resultado ainda selecionado; um segundo `Escape` fecha
  o cartão.
- **Quem alterou por último.** Em um projeto Git, a linha de status de um cartão
  termina com a última alteração do seu arquivo, ou das linhas de um cartão de
  declaração: *Última alteração: Ada, há 3 dias*. Passe o ponteiro por cima para
  ver o assunto do commit. **Anotar**, no submenu **Git** ▸ do menu do cartão,
  ao lado de **Mostrar histórico do Git do arquivo**, abre o arquivo com
  [anotações de blame](/docs/git#blame).

## Pesquisar no mapa

A janela do mapa tem o seu próprio campo de pesquisa, **Pesquisar no mapa…**, no
topo (o campo da janela de ferramentas Projeto filtra só a árvore). `Ctrl+F` (`⌘F` no macOS,
`C-s` no Emacs) na janela do mapa salta para ele. A pesquisa cobre **o projeto
inteiro**, até 200.000 arquivos e 64 níveis de profundidade, e responde enquanto
você digita.

- Digite um **nome** para encontrar arquivos e pastas. Uma pasta encontrada é
  selecionada e aberta.
- Digite parte de um **caminho**, como `core/v1/types.go` ou `cmd/kube-scheduler`,
  para restringir um nome de arquivo comum; várias palavras precisam todas
  corresponder ao caminho. Termine a consulta com `/` para encontrar só pastas.
- Comece com **`#`** para encontrar só arquivos, ou com **`@`** para encontrar declarações
  (`@NewScheduler`), como em [Pesquisar em todos os lugares](/docs/navigation#search-everywhere).
  Uma declaração é mostrada na coluna Estrutura do seu arquivo.
- Comece com **`%`** para encontrar **texto nos arquivos** (`%needle`) em vez dos
  nomes. Os arquivos que o contêm se destacam no mapa, e cada passo pelas
  linhas encontradas abre o cartão da declaração que contém a linha, com o texto
  selecionado. O passo seguinte substitui esse cartão, a menos que você o mantenha com
  `Ctrl+Enter`, o mova ou o fixe. Localizar em arquivos (`search.inFiles`) digitado
  na janela do mapa inicia a mesma pesquisa, e **Localizar na pasta…** em uma
  pasta do mapa a inicia limitada a essa pasta; a linha de status dá o nome da
  pasta pesquisada.

O melhor resultado vem primeiro: o nome exato, depois palavras inteiras, depois
correspondências parciais; um nome na caixa (maiúsculas/minúsculas) que você
digitou; código-fonte antes de testes, fixtures, recursos e documentação; o seu
código antes do código de terceiros; e um `README.md` de primeiro nível antes dos
aninhados. Uma consulta de um caractere só filtra o que já está no mapa;
digite pelo menos dois caracteres para pesquisar o projeto inteiro. A consulta
também corresponde às declarações nas colunas Estrutura abertas.

Enquanto uma consulta pesquisa, uma **faixa de resultados** abaixo do campo de
pesquisa conta os resultados (*3 de 49*), com botões anterior e próximo e uma
lista suspensa com todos os resultados e as suas pastas; pastas e declarações
ficam marcadas.

| Tecla (no campo de pesquisa) | Resultado |
| --- | --- |
| `Enter` / `Shift+Enter` | Ir para o resultado seguinte / anterior (os dois dão a volta) |
| `F3` / `Shift+F3` | O mesmo, também no mapa |
| `Ctrl+Enter` (`⌘Enter` no macOS) | Abrir o resultado atual: um arquivo no editor, uma declaração no seu cartão |

Há limites que mantêm uma pesquisa ampla legível:

- A pesquisa guarda os 2.000 melhores resultados e abre as pastas só dos **30
  melhores**, para que uma pesquisa ampla não transforme o mapa em uma torre de
  colunas; ir para um resultado posterior abre as pastas dele.
- Durante uma pesquisa, a linha **+N mais…** de uma coluna passa a ser
  **+N sem correspondência…**, para que nenhum resultado fique escondido atrás
  dela.
- A linha de status avisa quando mais itens corresponderam do que foram
  guardados e quando a pesquisa não alcançou o projeto inteiro (ela lista até
  200.000 arquivos, 64 níveis de profundidade), e a faixa então mostra
  *parcial*.
- Quando nada corresponde, **Nenhum arquivo corresponde** dá o nome da sua
  consulta. Enquanto **Excluir da pesquisa os arquivos e pastas do .gitignore**
  (Configurações → Pesquisa) estiver ativado, os arquivos ignorados não são
  pesquisados, e Nenhum arquivo corresponde avisa isso.
- Em um [projeto SSH](/docs/remote), o host lista os arquivos do projeto com um
  único comando.

**Limpar a pesquisa mantém o seu lugar.** Pressione `Escape`, o **×** do campo
ou **Limpar**: a linha para onde a pesquisa o levou continua selecionada, com as
pastas que levam a ela e as que você abriu durante a pesquisa ainda abertas.
**Voltar** retorna para onde você estava antes de pesquisar.

## Orientar-se

**Voltar** e **Avançar** (`Alt+Left` / `Alt+Right`) percorrem os **lugares**
que você visitou: arquivos que abriu ou pré-visualizou, onde uma pesquisa parou,
revelações, saltos pela trilha de navegação e linhas em que clicou, e os cartões
por onde você
[seguiu o código](/docs/project-map-code#following-the-code), na ordem em que os
visitou.

- Uma sequência de setas conta como um passo, então Voltar retorna para onde a
  sequência começou.
- O mesmo histórico responde aos botões, a `Alt+Left` / `Alt+Right` no mapa,
  e às teclas Voltar e Avançar do seu mapa de teclas (`nav.back`, `nav.forward`) digitadas em qualquer lugar
  da janela do mapa, inclusive em um cartão; elas nunca movem o editor.
- Um cartão volta com o cursor onde você o deixou, e um que você fechou desde
  então abre de novo naquela linha.
- Clique com o botão direito em qualquer um dos botões, ou execute *Mapa do
  projeto: Histórico…*
  (`projectMap.history`), para ver a lista de lugares; o lugar de um cartão diz
  em que linha ele estava.

*Mapa do projeto: Mostrar o arquivo ativo* (`projectMap.revealActiveFile`; `Alt+F1`,
`C-c o r` no Emacs) abre a janela do mapa, ou a traz para a frente, e seleciona o
arquivo que você está editando.

- O botão de **mira** depois da trilha de navegação e ⋯ → **Mostrar o arquivo
  ativo** fazem o mesmo, e **mostrar no mapa** em
  [Pesquisar em todos os lugares](/docs/navigation#search-everywhere) faz isso para o
  arquivo destacado.
- Para encontrar qualquer outro arquivo no mapa, clique com o botão direito na
  aba dele no editor, ou no arquivo na árvore do projeto, e escolha **Mostrar no
  mapa**.
- Ative **Sempre selecionar o arquivo aberto** no menu ⋯ para que o mapa siga
  cada arquivo que você abre. Um mapa aberto sem nada selecionado começa no
  arquivo atual.

Uma linha revelada, como o ponto de chegada de uma pesquisa ou um passo para
trás, é mostrada a um terço da altura, com as pastas que levam a ela (reduzindo o
zoom até não menos que 70% quando isso mostra mais), e pisca brevemente (não
quando a configuração de movimento reduzido do sistema está ativada).

Em uma coluna, **digite as primeiras letras de um nome** para saltar até ele;
uma pausa de um segundo recomeça, e a mesma letra de novo passa para a próxima
linha com essa inicial. `Home` e `End` vão para a primeira e a última linha da coluna.

### Visão geral do projeto

Na primeira vez que o mapa mostra uma pasta em uma sessão (não de novo quando
você fecha a janela e a abre mais tarde na mesma sessão), um cartão **Visão geral
do projeto** mostra o README, o sistema de build e os módulos, as linguagens, as
pastas de primeiro nível com as suas contagens de arquivos, os prováveis pontos
de entrada, e onde ficam os testes e a documentação. Clique em qualquer um deles
para vê-lo no mapa.

- Ela abre antes da própria coluna do projeto, na direção do mapa (à esquerda,
  à direita, acima ou abaixo dela), e o mapa se afasta só o bastante para abrir
  espaço.
- Os botões **−** e **+** dela diminuem ou aumentam o texto, como os de um cartão
  de arquivo, e a próxima visão geral abre no mesmo tamanho.
- Reabra-a por ⋯ → **Visão geral do projeto**; ela não conta para os oito
  cartões.

As pastas de módulo levam um pequeno selo de pacote, e a dica de uma pasta dá o
seu caminho relativo ao projeto e quantas pastas e arquivos ela contém.

### O que o mapa lembra

**O mapa lembra a sua exploração** de um projeto local entre reinícios: as
pastas que você abriu, a linha selecionada, Voltar e Avançar, o zoom e o
deslocamento, e os cartões de código que você tinha abertos, com a posição, o
tamanho, a coluna Estrutura, o cursor e a posição de rolagem. As respostas
pedidas a partir de um cartão (referências, chamadores, uma definição e o resto)
voltam com as suas arestas e a sua lista **+N mais…**, sem perguntar de novo ao
servidor de linguagem.

Tudo isso é salvo instantes depois de mudar, então sobrevive também a uma
falha. Volta na primeira vez que o mapa mostra aquela pasta de novo; o que tiver
sido excluído nesse meio-tempo é descartado. Os cartões de nota não são
guardados. Para manter de propósito uma vista à qual você quer voltar, salve-a
como uma [vista de trabalho](/docs/project-map-review#working-sets).

## Mais sobre o Mapa do projeto

- [Mapa do projeto: ler código](/docs/project-map-code): a estrutura de um arquivo no mapa, ler código em cartões, seguir definições, chamadores e testes, hierarquias, problemas e o depurador.
- [Mapa do projeto: notas, alterações e percursos](/docs/project-map-review): notas em cartões, alterações recentes e responsáveis, revisão de alterações, dependências e métricas, vistas de trabalho, percursos, pastas grandes e exportação do mapa.

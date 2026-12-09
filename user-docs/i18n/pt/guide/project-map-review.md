---
title: "Mapa do projeto: notas, alterações e percursos"
description: "Notas em cartões, alterações recentes e responsáveis, revisão de alterações, dependências e métricas, vistas de trabalho, percursos, pastas grandes e exportação do mapa."
source: d54ae3533471
---

Parte do [Mapa do projeto](/docs/project-map): o que o mapa sobrepõe a um projeto, e as vistas, os percursos e as imagens que você guarda dele.

## Notas em cartões

Selecione texto em um cartão de pré-visualização (de um arquivo ou de uma
declaração) e uma pequena barra aparece sobre a seleção com **Adicionar nota
pessoal**; o pedido da nota abre sobre a janela do mapa e nomeia o arquivo e as
linhas. Os mesmos atalhos que adicionam uma nota ou alternam um marcador em um
editor (`C-c n` e `C-c m` no mapa de teclas do Emacs) funcionam
dentro de um cartão com foco, sobre o arquivo desse cartão.

O botão **Notas** antes de **Abrir** conta as notas sobre o que o cartão mostra
e as prende ao lado dele como pequenas folhas editáveis, cada uma ligada por um
conector à sua linha, que é marcada no âmbar da nota.

- As teclas de cursor do mapa de teclas funcionam em uma folha como na caixa de
  Notas do editor (`C-f`,
  `C-b`, `C-n`, `C-p`, `C-a`, `C-e`, `M-f`, `M-b` no mapa de teclas do Emacs), e
  também em um cartão de nota.
- O **×** de uma folha tira aquela nota do cartão; ela continua salva e volta na
  próxima vez que o cartão mostrar as suas notas.
- Cabem até duas pilhas de folhas ao lado de um cartão; o resto se junta em uma
  folha **+K notas mais** que abre o cartão de nota do arquivo.
- As notas acompanham as alterações feitas no arquivo fora do Editora; uma cujo
  texto não pode mais ser encontrado é marcada como órfã.
- Enquanto **Ocultar todas as notas pessoais abertas** está ativado, o botão
  Notas avisa isso.

O selo de Notas pessoais de um arquivo no mapa, e **Notas pessoais** no menu da
sua linha, abrem o cartão do arquivo com as notas já à mostra. As notas de uma
pasta abrem em um cartão de nota próprio. Em um cartão de nota, cada nota tem
como título a sua linha; clique no título para abrir o arquivo ali.

## Alterações recentes e responsáveis

⋯ → **Mostrar alterações recentes** aquece cada linha conforme a frequência com
que ela mudou nos últimos 90 dias, com uma barra de calor ao longo do pé da
linha. Passe o ponteiro sobre uma linha para ver quantos commits a tocaram e quem
a alterou por último. A opção vem desativada por padrão.

- Os merges ficam de fora, e um histórico muito longo só é lido até um limite,
  para que o mapa continue rápido; um arquivo renomeado ou movido mantém o seu
  histórico.
- Uma pasta nunca fica mais quente que a pasta em que está.
- Um clone raso conta só o histórico que tem, então um clone de um commit não
  mostra calor.
- Quando não há nada para mostrar (um clone raso, nenhum histórico Git, nenhum
  commit no período) ou só os commits mais novos foram lidos, ativar a opção
  avisa isso na linha de status do mapa.

Se o projeto tem um arquivo `CODEOWNERS` (em `.github/`, na raiz, em `docs/` ou
em `.gitlab/`, com as seções do GitLab e os seus responsáveis padrão) ou arquivos
`OWNERS` no estilo do Kubernetes, a dica de cada linha diz quem é o responsável
por ela, e quem a revisa quando um arquivo
`OWNERS` nomeia revisores. Uma pasta cujo arquivo `OWNERS` nomeia só revisores
os mostra como revisores, e os seus responsáveis vêm da pasta mais próxima acima
que nomeia aprovadores. Equipes e aliases aparecem como o arquivo os escreve:
tudo é lido dos próprios arquivos do projeto, sem rede, e um arquivo de
responsáveis editado é lido de novo.

O cartão [Visão geral do projeto](/docs/project-map#project-overview) acrescenta
os dois: **Mais alterados (90 dias)** lista as pastas onde acontece a maior parte
do trabalho, contando os commits nos arquivos próprios de cada pasta e deixando
de fora as pastas geradas, de terceiros e ignoradas, e **Responsáveis** lista
quem é responsável pelo projeto e pelas suas pastas de nível superior. A linha de
status de um cartão termina com a última alteração do seu arquivo ou da sua
declaração; em um clone raso, uma alteração mais antiga que o histórico do clone
aparece como *anterior ao histórico deste clone raso*.

**Histórico da declaração**, no submenu **Git** ▸ de um cartão de declaração ou
no menu de uma linha da Estrutura (`projectMap.declarationHistory`), abre ao lado
um cartão que lista todos os commits que alteraram aquele método, classe ou
campo, do mais novo para o mais antigo, com quantos commits e autores houve e
quem o adicionou.

- Sob a lista, **Alterações** mostra o que o commit escolhido mudou nele, e
  **Blame** mostra quem alterou por último cada uma das suas linhas.
- `Enter` ou um clique duplo (ou **Abrir commit**) abre no editor o diff do
  arquivo nesse commit.
- As linhas que ainda não têm commit não têm histórico, e o cartão avisa isso.

## Revisar alterações

⋯ → **Revisar alterações** (`projectMap.reviewChanges`), ou **Mostrar
alterações** (`projectMap.changes`) em um arquivo ou uma pasta alterados, abre o
cartão **Alterações**: todos os arquivos alterados em relação a HEAD abaixo da
pasta do mapa, inclusive os não rastreados, com as linhas que cada um acrescenta
e remove, e abaixo deles o diff do arquivo escolhido, com as linhas numeradas
como no arquivo antigo e no novo e as palavras que uma linha alterada muda
marcadas.

- `F7` / `Shift+F7`, as setas, ou as teclas Próxima alteração / Alteração
  anterior do seu mapa de teclas
  (`git.nextChange`, `git.previousChange`) digitadas no mapa percorrem os blocos
  de alteração de todos os arquivos.
- `Enter` em uma linha abre o cartão daquele arquivo nela, `Ctrl+Enter` (**Abrir
  no editor**) o editor, e **Comparar com HEAD** o
  [diff](/docs/diff-merge#diff-viewer) lado a lado.
- O cartão acompanha o status do Git conforme você salva e faz commits;
  **Atualizar** pergunta ao Git de novo.

**Revise um branch.** O menu **Comparado com** do cartão escolhe com o que a
árvore de trabalho é comparada: *Alterações não confirmadas (comparado com HEAD)*,
*Este branch, desde que saiu* do branch padrão, ou *Desde que saiu de outro
branch*. As duas últimas mostram tudo o que o seu branch altera, com commit ou
não, como faz um pull request. Os arquivos alterados do branch ganham uma faixa
no mapa, e as pastas que os contêm uma faixa discreta, com uma dica que diz
isso. **Comparar com a base** abre o diff do editor de um arquivo em relação ao
commit em que o branch saiu.

## Dependências e métricas de código

**Dependências**, no menu de uma pasta ou de um arquivo-fonte no mapa ou no menu
de um cartão de código, e ⋯ → **Dependências do projeto**, abrem um cartão que
mostra o que um arquivo ou uma pasta usa do projeto e o que o usa.

- **Em volta** o desenha no meio, o que o usa à esquerda e o que ele usa à
  direita, **Arquivos** uma caixa por arquivo ou **Pastas** uma caixa por pasta,
  com o que está dos dois lados marcado **⇄**.
- Para uma pasta, **Dentro** mostra como as suas partes usam umas às outras em
  uma matriz ordenada de modo que os ciclos se destaquem.
- Clique em qualquer coisa (uma caixa ou uma célula) para listar as linhas de
  import por trás dela, e clique em uma linha para abri-la; `Enter` leva o cartão
  para um arquivo ou uma pasta, e
  `Backspace` volta.

O cartão lê os imports dos arquivos em Java, Kotlin, Groovy, Scala, C#, PHP,
Python, JavaScript, TypeScript, Go, Rust, C, C++, Ruby e Dart, sem build nem
servidor de linguagem.

⋯ → **Mostrar dependências da seleção**
(`projectMap.toggleDependencyOverlay`) tinge as linhas que o arquivo ou a pasta
selecionados usam (violeta), as linhas que o usam (oliva) e as linhas dos dois
lados (âmbar), inclusive as pastas, para que uma pasta recolhida ainda mostre que
algo dentro dela está envolvido. A dica diz de que lado uma linha está, e a linha
de status quantos arquivos há em cada sentido. Lê os mesmos imports que o cartão
Dependências e é lembrado por espaço de trabalho.

**Métricas de código**, no menu de uma pasta no mapa, ou ⋯ → **Métricas de
código do projeto**, abre um cartão que lista os arquivos da pasta (**Arquivos**)
ou as suas subpastas somadas (**Partes**), com as suas linhas de **Código** e de
**Comentários**, a sua **Complexidade** (pontos de decisão: `if`, laços, `case`,
`catch`, `&&` e `||`, `?:`) e as suas **Mudanças**, os commits dos últimos 90
dias.

- **Ponto quente** pontua o código que é ao mesmo tempo complexo e alterado com
  frequência, 100 para o mais quente, e os mais quentes vêm primeiro; sem
  histórico Git, vêm primeiro os mais complexos.
- Qualquer coluna ordena. O resumo dá os totais da pasta e o seu código por
  linguagem.
- `Enter` abre o cartão de um arquivo ou olha dentro de uma subpasta, e
  `Backspace` volta.

## Vistas de trabalho

Uma vista de trabalho é uma vista do mapa à qual você pode voltar.

- **Salve uma.** Escolha ⋯ → **Vistas de trabalho** ▸ **Guardar a atual como…** e
  dê um nome a ela. Ela guarda as pastas abertas, a linha selecionada, o zoom e o
  deslocamento, e os cartões abertos com as suas colunas Estrutura, fixações,
  cursor e posição de rolagem, e as respostas pedidas a partir deles
  (referências, chamadores e o resto, com as suas arestas e a lista **+N mais**),
  que voltam sem perguntar de novo ao servidor de linguagem. Salvar com um nome
  que você já usou substitui essa vista.
- **Mostre-a de novo.** Escolha a vista no mesmo menu. Ela volta como voltaria
  depois de um reinício: a pesquisa é limpa, um percurso em reprodução termina,
  os cartões que você tem abertos agora fecham, e as pastas e os cartões da vista
  voltam no zoom e no deslocamento que você salvou. O que foi excluído desde
  então é descartado.
- **Eliminar** ▸ remove uma.

### Várias vistas de trabalho ao mesmo tempo

- **Adicionar ao mapa** ▸ *vista* (ou **Mapa do projeto: Adicionar conjunto de
  trabalho ao mapa**) abre os cartões de uma vista ao lado dos cartões que você
  tem abertos, sem fechar nada, como um **grupo**: os cartões dele ficam dentro
  de um contorno suave na cor do grupo, com um chip que o nomeia no canto
  superior esquerdo. Adicione outra vista e ela chega como um grupo próprio. Só
  abrem tantos cartões quantos **Máximo de cartões abertos** permite; nenhum dos
  seus fecha por causa deles, e a linha de status diz quantos ficaram de fora.
- **Mova um grupo** arrastando o seu chip, ou com `Alt` e as setas
  enquanto o chip tem o teclado.
- **O menu do chip** (clique nele, ou no seu menu de contexto): **Salvar o
  grupo** salva os cartões do grupo como a vista de trabalho com o nome dele
  (quando uma vista de trabalho com esse nome, em maiúsculas ou minúsculas, já
  mostra outra coisa, ele pergunta antes de substituí-la), **Arrumar o grupo**
  afasta os seus cartões uns dos outros, **Fechar o grupo** os fecha (os cartões
  fixados ficam), **Desagrupar** mantém os cartões e tira o contorno, e
  **Cor** ▸ escolhe uma de seis cores.
- **Os cartões entram no seu grupo.** Um cartão que você abre a partir de um
  cartão agrupado — Ir para a definição, chamadores, referências — entra no grupo
  desse cartão. O menu **Cartão** ▸ de um cartão tem **Mover para o grupo…** (um
  grupo no mapa, ou um novo que você nomeia) e **Remover do grupo**.
- **Reunir cartões** mantém cada grupo junto, em uma fileira própria.
- Os grupos, as suas cores e os seus cartões voltam depois de um reinício.

As vistas de trabalho são guardadas por espaço de trabalho, e o menu lista só as
vistas da pasta que o mapa mostra. Elas precisam de uma pasta local.

## Percursos

Um percurso é uma visita guiada pelo código. Ele fica na pasta
`.editora/map-trails/` do projeto, para que a equipe possa fazer commit dele e
todos recebam a mesma visita.

- **Crie um percurso.** Escolha ⋯ → **Percursos** ▸ **Novo percurso…** e dê um
  nome a ele. Depois abra um cartão no código que você quer mostrar e escolha
  **Adicionar este cartão como paragem**, no menu do cartão ou em ⋯ →
  **Percursos**. Escreva uma nota para a parada, ou deixe-a vazia. Uma parada
  guarda o arquivo do cartão e as suas linhas: a declaração de um cartão de
  declaração, senão as linhas que você selecionou, senão as linhas à vista.
- **Reproduza-o.** Escolha ⋯ → **Percursos** ▸ **Reproduzir** e o nome do
  percurso. Uma barra no topo do mapa mostra *Paragem 3 de 9* e o título da
  parada, com **‹ ›** para avançar e voltar, ou `Ctrl+Right` / `Ctrl+Left`
  (`⌘` no macOS) a partir do mapa, da barra
  ou de uma nota. Os comandos da paleta *Mapa do projeto: Paragem seguinte do
  percurso*
  (`projectMap.trailNext`), *Paragem anterior do percurso* (`projectMap.trailPrevious`)
  e *Fechar o percurso* (`projectMap.trailClose`) fazem o mesmo e podem ser
  associados a teclas.
- **Cada parada** abre o seu cartão nas linhas da parada, com a sua nota presa ao
  lado; um cartão que você fixa durante uma parada fica aberto quando a visita
  segue adiante. Se você fechar o cartão da parada, o título da barra diz
  *(cartão fechado)* e clicar nele mostra a parada de novo.
- **Encerre-o** com o **×** da barra, ou com `Escape` no mapa ou na barra. A
  visita termina antes que qualquer cartão feche, e deixa o último cartão aberto.
- **Edite-o.** **Editar** na barra ou em ⋯ → **Percursos** abre as paradas do
  percurso em um cartão sobre o mapa. **Mover para cima** e **Mover para baixo**
  (`Alt+Up` /
  `Alt+Down`), **Remover** (`Delete`), **Mudar o nome…** e **Nota…** alteram uma
  parada; **Reproduzir a partir daqui** (`Enter`, ou um clique duplo) começa a
  visita nela, e **Mudar o nome do percurso…** renomeia o percurso. Cada
  alteração é salva na hora, a menos que o arquivo tenha mudado no disco nesse
  meio-tempo (um pull, por exemplo): aí o editor mostra o percurso como ele está
  agora e não salva nada.

### Arquivos de percurso

- Uma nova parada vai para o percurso que você criou, reproduziu ou editou por
  último; se ainda não houver nenhum, o Editora pede primeiro o nome de um novo
  percurso.
- Um arquivo de percurso pode ser nomeado ou renomeado à mão.
- Uma parada cujo arquivo sumiu, ou cujas linhas passam do fim do arquivo, avisa
  isso na linha de status.
- Um arquivo de percurso que não pode ser lido é listado com o motivo e deixado
  como está, e um escrito por um Editora mais recente, ou com mais de 200 paradas
  ou com campos que o Editora não conhece, pode ser reproduzido, mas não editado.
- Os percursos precisam de uma pasta local.

## Pastas grandes

- **Um projeto local.** Uma coluna lista a sua **pasta inteira**, até 50.000
  entradas, para que você possa rolar uma pasta de milhares de arquivos de cima a
  baixo. As pastas inteiras listam no máximo 60.000 linhas entre todas; além
  disso, uma pasta termina em **+N mais…**.
- **Um [projeto SSH](/docs/remote).** Uma coluna mostra até **300 linhas** de uma
  pasta e termina em uma linha **+N mais…** que carrega as 300 seguintes; depois
  que elas carregam, a seleção continua na primeira linha nova.
- O cabeçalho de uma coluna mostra *mostradas/total* sempre que um filtro ou um
  limite oculta linhas, e o próprio filtro da coluna pesquisa a pasta inteira,
  não só as linhas já carregadas.

O mapa como um todo mostra no máximo **1.200 linhas**; uma pasta longa conta como
uma tela cheia delas, para não tomar o espaço das outras colunas. A coluna que
você está lendo mantém as suas linhas quando outras colunas abrem.

- Quando o limite é atingido, a linha de status avisa isso, e uma pasta que não
  cabe fica aberta com uma linha **Não carregada** até você fechar uma coluna;
  quando não há outra coluna para fechar, digite no filtro da pasta longa para
  encontrar o resto.
- Uma pasta vazia ou ilegível abre uma coluna que avisa isso (uma ilegível
  também na linha de status).
- Uma pasta em uma montagem lenta ou travada mostra **Não responde** em vez de
  segurar o mapa; o mapa não espera por ela de novo.

O mapa só lista uma pasta de novo quando ela mudou. Abrir um arquivo pelo mapa ou
passar de uma janela do Editora para outra não relê as suas pastas, e voltar de
outro programa só verifica quais mudaram. Em um projeto SSH, a listagem de uma
pasta é reaproveitada por 30 segundos.

Os arquivos são ordenados em ordem natural (`note-2` antes de `note-10`) aqui e
na árvore do projeto. Uma pasta cujos nomes são todos hashes (um corpus de fuzz,
um cache, um armazenamento de objetos) é ordenada pela ordem simples dos
caracteres, para que você possa procurar um prefixo de hash.

## Gerenciamento de arquivos

O mapa trabalha com **uma linha por vez**: o seu menu de contexto, `F2` e `Delete` agem sobre
o arquivo ou a pasta selecionados, com as ações Novo, Renomear, Excluir e mover
da árvore. Renomear para um nome que já existe avisa isso, e uma renomeação que
só muda maiúsculas e minúsculas funciona em discos que não as diferenciam. A
seleção múltipla e arrastar para mover ficam na
[árvore do projeto](/docs/workspace#projects), não no mapa. Os cartões de
pré-visualização e de nota acompanham um arquivo que você renomeia ou move dentro
do Editora.

## Imprimir e exportar o mapa

**Imprimir…** e **PDF…** no menu de opções, ou *Mapa do projeto: Imprimir…*
(`projectMap.print`) e *Mapa do projeto: Exportar para PDF…*
(`projectMap.exportPdf`), produzem o **mapa inteiro**, não só a parte na tela,
com a direção, os filtros, os ramos abertos e as posições das colunas atuais. As
colunas saem claras, qualquer que seja o tema.

- Os cartões de pré-visualização, de nota e Visão geral abertos, o que está preso
  neles e os seus conectores são impressos onde estão no mapa, com a aparência
  que têm na tela; as páginas crescem para incluir um cartão além das colunas.
- Um mapa mais largo que alto vai para uma página em paisagem.
- Um mapa um pouco grande demais para uma página é reduzido um pouco, com
  rótulos não menores que 6 pt; um maior é dividido em várias páginas, e a barra
  de status diz quantas. Uma impressão ou um PDF tem no máximo 40 páginas: um
  mapa maior é reduzido para caber nelas, e a barra de status avisa isso.
- Uma pasta longa sai com as suas primeiras 300 linhas e uma linha **+N mais**,
  não com todos os arquivos.
- O PDF é pesquisável: cada nome nele é texto, então localizar, selecionar e
  copiar em um leitor de PDF o alcançam.

A pré-visualização de impressão e a caixa de diálogo Salvar abrem sobre a janela
do mapa. Veja [Impressão e exportação para PDF](/docs/print-pdf) para a
pré-visualização e a caixa de diálogo Salvar.

⋯ → **Exportar** ▸ salva o mapa como imagem:

- **PNG…** salva o mapa inteiro, incluindo as partes roladas para fora da vista, com a aparência
  que tem no zoom atual e com o dobro do tamanho, com os cartões e os seus conectores, mas sem a
  barra de zoom nem a visão geral. Um mapa muito grande é salvo menor, até 8.192 pixels por lado.
- **SVG…** salva o mapa inteiro, disposto como Imprimir e PDF o dispõem, com cada
  nome como texto que você pode pesquisar e copiar. Ele deixa de fora os cartões
  abertos.

A caixa de diálogo Salvar abre sobre a janela do mapa, na pasta do projeto, e a
linha de status diz para onde o arquivo foi.

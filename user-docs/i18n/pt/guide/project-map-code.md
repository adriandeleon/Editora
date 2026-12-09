---
title: "Mapa do projeto: ler código"
description: "A estrutura de um arquivo no mapa, ler código em cartões, seguir definições, chamadores e testes, hierarquias, problemas e o depurador."
source: 0c5e8092f569
---

Parte do [Mapa do projeto](/docs/project-map): o que o mapa mostra dentro de um arquivo, e os cartões que leem e seguem o seu código.

## Estrutura do arquivo

Um arquivo cuja linguagem a janela de ferramentas **Estrutura** sabe resumir
(Java, Python, JavaScript e TypeScript, Go, Kotlin, títulos de Markdown, Typst,
requisições `.http`, Clojure, YAML, Dockerfiles, Makefiles, poms do Maven e
outras) tem um **ícone de estrutura**, três linhas escalonadas, logo antes do
olho. Clique nele para abrir uma **coluna de estrutura** ao lado do arquivo: as
declarações dele, na ordem em que estão escritas, como a janela de ferramentas
Estrutura as lista.

- Uma declaração que contém outras, como os membros de uma classe ou as
  subseções de um título, tem a sua própria seta e abre mais uma coluna, como
  uma pasta.
- Um arquivo com uma única classe de nível superior abre os membros dessa classe
  de imediato.
- Clique no ícone de novo, ou no **×** da coluna, para fechá-la.

**Clique em uma declaração** para abrir um cartão de pré-visualização com **só as
linhas dela**: o seu bloco, com o comentário de documentação e as anotações
escritos acima dele. Os números de linha são os do próprio arquivo, no âmbar que
o editor usa para um arquivo restringido, e o título do cartão nomeia a
declaração com os tipos dos parâmetros, por exemplo *App.java › add(int, int)*,
para que as sobrecargas sejam fáceis de distinguir. No cartão:

- **Abrir** abre o arquivo restringido ao bloco da declaração.
- **Abrir restrito**, no menu de contexto do cartão, faz o mesmo, como faz a
  opção
  [Restringir ao bloco](/docs/editing#the-emacs-editing-model) da janela de
  ferramentas Estrutura.

O menu de contexto da própria linha de uma declaração tem **Visualizar**, **Abrir
na declaração** e **Abrir restrito**; depois, as perguntas do mapa sobre ela
(Mostrar referências, chamadores, chamados, implementações, supertipos ou
subtipos como cartões, Ir para a definição do tipo, Ir para o supermétodo,
**Mostrar hierarquia de chamadas**, **Mostrar hierarquia de tipos** e **Grafo de
símbolos**, veja [Seguir o código](#following-the-code)); **No editor** ▸; e
**Teste / sujeito relacionado**, **Histórico da declaração** e **Mostrar
histórico do Git do arquivo**.

**Contagem de usos.** A linha de um método, classe ou campo, nas colunas
Estrutura do mapa e na de um cartão, diz quantas vezes ele é usado (*12 usos*,
*sem usos*), como faz a lente de código do editor. As contagens vêm de um
servidor de linguagem que já está em execução para o arquivo (o mapa nunca
inicia um), e se atualizam um momento depois que você para de digitar. Sem um
servidor, a linha não mostra contagem.

**Marcadores de sobrescrita.** Assim que a contagem de uma linha é conhecida, o
mesmo servidor é consultado sobre se o método ou o tipo sobrescreve ou estende
algo (**↑**) e se ele é sobrescrito, implementado ou estendido em outro lugar
(**↓**), como a margem do IntelliJ os marca; as setas ficam antes da contagem, e
a dica da linha diz qual é o caso. Ir para o supermétodo e Mostrar implementações
como cartões, no menu da linha, levam até lá. Só métodos, funções e tipos são
consultados, os primeiros 40 de um arquivo.

Os botões **‹ ›** de um cartão de declaração, ou `Alt+Page Up` / `Alt+Page Down`,
mostram a declaração anterior ou seguinte do mesmo arquivo no mesmo cartão.
**Mostrar na Estrutura**, no submenu **Cartão** ▸ do menu do cartão, seleciona a
declaração na coluna Estrutura do arquivo, abrindo a coluna se estiver fechada.

Várias declarações de um mesmo arquivo podem ficar abertas lado a lado, dentro do
limite de oito cartões. As colunas e os cartões acompanham as suas edições:

- Um cartão acompanha a sua declaração quando linhas se movem acima dela ou a
  assinatura muda. Um cartão cuja declaração foi removida mantém as últimas
  linhas e avisa isso.
- Um arquivo aberto em uma aba é lido a partir do texto não salvo, usando os
  símbolos do servidor de linguagem quando a janela de ferramentas Estrutura os
  tem.
- Quando um servidor de linguagem já está em execução para a linguagem de um
  arquivo, as colunas Estrutura usam o resumo dele mesmo para arquivos que você
  não abriu. O mapa nunca inicia um servidor para isso, e usa o seu próprio
  resumo quando nenhum está em execução.
- Um arquivo fechado é lido de novo quando muda no disco.

As colunas de estrutura entram quando o mapa é impresso, e não são lembradas
quando o Editora reinicia.

Os resumos seguem as convenções da própria linguagem, aqui e na janela de
ferramentas Estrutura:

- Os arquivos **Go** são listados como o gopls os lista: métodos por receptor
  (`(*Kubelet).Run`) sob o seu tipo, campos de struct, métodos de interface e
  constantes, uma constante tipada sob o seu tipo. As listas de parâmetros
  aparecem como `(…)`.
- Os campos de **Java** são listados, e uma classe Java ou Kotlin cujo cabeçalho
  quebra para uma linha
  `extends` ou `implements` continua contendo os seus membros. As anotações de
  Kotlin não são listadas como tipos.
- Os **scripts Kotlin do Gradle** (`*.gradle.kts`) listam os blocos `plugins`,
  `dependencies` e de tarefas.
- O cartão de uma chave **YAML** mostra o bloco ou a lista inteira. Os
  **Dockerfiles** são resumidos por estágio de build, e um alvo de **Makefile**
  definido em vários ramos é rotulado pela linha e inclui a sua receita. Membros
  de uma linha, regras CSS e uma requisição `.http` com os seus cabeçalhos e o
  seu corpo também são listados.

Uma coluna de estrutura lê arquivos de até **4 MB**, então mesmo um arquivo-fonte
muito grande lista todas as suas declarações, e um cartão de declaração mostra
as suas próprias linhas mesmo além do limite de exibição do cartão do arquivo
inteiro. Um arquivo maior avisa que só o início foi resumido.

### A coluna Estrutura de um cartão

**Um cartão de pré-visualização também tem uma coluna Estrutura.** Quando o
arquivo do cartão pode ser resumido, a barra de título tem um botão
**Estrutura**, antes de **Notas**. Ele prende as declarações do arquivo ao lado
do cartão como uma lista recuada, coloridas como o editor as colore.

A coluna pertence ao cartão: funciona mesmo quando a linha do arquivo está
filtrada ou fora da área visível do mapa, move-se, muda de zoom e fecha com o
cartão, e não conta para os oito cartões. Ela fica sempre à direita do cartão,
para que as declarações continuem a leitura do código; aberta em um cartão perto
da borda direita, o cartão primeiro se desloca para a esquerda para lhe dar
espaço. Ela tem só a largura de que as linhas visíveis precisam, de 200 a 360
pixels, então um nome longo dentro de uma linha fechada não a alarga; abrir ou
fechar uma linha a ajusta de novo.

- **Clique em uma declaração**, ou pressione `Enter` sobre ela, para abri-la em
  um cartão próprio, à direita da coluna, na altura da sua linha e ligado a ela.
  Quando não há espaço ali, o cartão do arquivo se desloca para a esquerda para
  abrir algum.
- **Shift-clique** ou `Shift+Enter` rola o cartão do arquivo até a declaração em
  vez disso e destaca as linhas dela.
- Um cartão de declaração acompanha a coluna Estrutura de onde você o abriu por
  último. Se a coluna Estrutura do arquivo no mapa também estiver aberta, clicar
  na mesma declaração ali move o cartão dela para o lado dessa coluna, com o
  conector partindo daquela linha; clicar nela na coluna do cartão o traz de
  volta. Um cartão fixado fica onde está, e só o conector se move.
- Pelo teclado, a tecla da janela de ferramentas Estrutura (`Alt+7` nos mapas de
  teclas do Emacs e do IntelliJ, `⌘7` no IntelliJ no macOS) ou **Cartão** ▸
  **Mostrar a estrutura desta pré-visualização** no menu do cartão abre a coluna
  e põe o teclado nela; a mesma tecla volta ao cartão. As setas e `C-n`,
  `C-p`, `C-f` e `C-b` se movem na coluna, o menu de contexto dela é o de uma
  linha de declaração, e `Escape` ou o seu **×** a remove.

## Ler código em um cartão

Um cartão de código se lê como o editor. Ele mostra o realce semântico e as
dicas embutidas do servidor de linguagem, e fixa os cabeçalhos da classe ou do
método em que você rolou, como faz o
[deslocamento fixo](/docs/code-navigation#sticky-scroll); cada um segue a sua
configuração do editor.

- **A margem.** Ao lado de cada número de linha, um cartão mostra o ponto de
  interrupção, o marcador e a barra de alteração do Git da linha, e um **▶** em
  um teste JUnit ou em um método `main` de Java que o executa, como faz a margem
  do editor. Cada coluna só aparece quando o arquivo tem algo para mostrar nela,
  e um cartão de declaração marca as linhas do próprio arquivo.
- **Pontos de interrupção.** Clique na coluna dos pontos de interrupção para
  definir ou remover um ponto de interrupção, esteja o arquivo aberto em uma aba
  ou não; uma sessão de depuração em execução é avisada na hora. *Mapa do
  projeto: Alternar ponto de interrupção no cartão*
  (`projectMap.cardToggleBreakpoint`) e *Executar a partir da margem do cartão*
  (`projectMap.cardRun`) fazem o mesmo na linha do cursor.
- **Problemas.** Enquanto um servidor de linguagem está em execução para o
  arquivo, um cartão sublinha os erros e avisos como faz o editor, e a sua linha
  de status os conta; um cartão de declaração mostra só os da sua declaração.
  Pouse o mouse sobre o texto para ver os problemas ali e, sobre um nome, a
  documentação dele.
- **Movimentação.** As teclas do seu mapa de teclas movem o cursor do cartão,
  nunca o do editor. Ir para a linha (`nav.goToLine`) abre uma pequena barra sob
  o título do cartão, numerada como o arquivo numera as suas linhas, então um
  cartão de declaração mantém os números de linha do seu arquivo; o colchete
  correspondente e Início / Fim da definição também funcionam.
- **Recolhimento.** Um cartão recolhe blocos como o editor, para caber mais de um
  arquivo: a margem tem as setas do editor (▾ aberto, ▸ recolhido; clique em uma
  para alternar o seu bloco), e as teclas Alternar recolhimento, Recolher,
  Expandir, Recolher tudo e Expandir tudo do seu mapa de teclas agem sobre o
  cartão (`view.toggleFold`, `view.fold`, `view.unfold`,
  `view.foldAll`, `view.unfoldAll`). **Recolher corpos** (o menu do cartão, ou
  Recolher tudo) recolhe os corpos — os métodos de uma classe, as funções de um
  script — e mantém aberta a declaração em volta deles, de modo que o que sobra
  é a forma do código; **Expandir tudo** os abre de novo. Uma parada do
  depurador dentro de um corpo recolhido abre esse bloco.
- **Saltos.** Em um cartão de arquivo, `Alt+Page Up` / `Alt+Page Down` movem o
  cursor para a declaração antes ou depois dele. Próximo problema e Problema
  anterior (`lsp.nextProblem`, `lsp.previousProblem`) percorrem os problemas do
  cartão. Quando o cursor está sobre um nome, os outros usos dele no cartão
  ficam destacados.
- **Cópia.** As teclas Copiar e Selecionar tudo do seu mapa de teclas (`M-w` e `C-x h` no
  Emacs, Ctrl+C e Ctrl+A (⌘C, ⌘A) nos outros) funcionam em um cartão. **Copiar** no menu do cartão copia a
  seleção, ou o texto inteiro (**Copiar tudo**) quando nada está selecionado.

**O menu de contexto do cartão** tem, nesta ordem:

- Copiar, Selecionar tudo, **Localizar no cartão…** e **Ir para a linha…**,
  depois **Recolher corpos** e **Expandir tudo** quando o texto do cartão pode
  ser recolhido (um cartão de declaração põe **Abrir restrito** primeiro);
- as perguntas de código: **Ir para a definição** e **Mostrar referências como
  cartões**, um submenu **Navegar** ▸ (Ir para a declaração, Ir para a definição
  do tipo, Mostrar implementações como cartões, Ir para o supermétodo), um
  submenu **Hierarquia** ▸ (Mostrar chamadores, chamados, supertipos e subtipos
  como cartões, Mostrar hierarquia de chamadas, Mostrar hierarquia de tipos e
  Grafo de símbolos), **Documentação rápida** e **No editor** ▸;
- **Teste / sujeito relacionado**, **Dependências**, um submenu **Git** ▸
  (Histórico da declaração, Mostrar histórico do Git do arquivo, Anotar, Copiar
  link permanente), Adicionar marcador e Adicionar nota pessoal;
- um submenu **Cartão** ▸ (a coluna Estrutura do cartão, Declaração anterior e
  Próxima declaração, Mostrar na Estrutura, Fixar cartão, Mover para espaço
  livre).

Uma linha a que a linguagem do arquivo não sabe responder, como Mostrar chamadores
em um `pom.xml`, fica acinzentada, e a dica dela diz por quê.

## Seguir o código

A navegação de código do editor funciona dentro dos cartões do mapa e responde
com cartões ao lado deles, sem sair do mapa: Ir para a definição (e Espreitar
definição), Ir para a declaração, Ir para a definição do tipo, Ir para a
implementação, Ir para o supermétodo, Localizar utilizações, Hierarquia de
chamadas e Hierarquia de tipos.

- **Pergunte** digitando as teclas do seu mapa de teclas em um cartão (`lsp.gotoDefinition`,
  `lsp.findReferences` e as demais), pelo menu de um cartão ou de uma linha de
  declaração, ou com `Ctrl`+clique (`⌘`+clique no macOS) em um nome. Com uma
  linha de declaração selecionada, as mesmas teclas perguntam sobre essa
  declaração.
- **As respostas** são cartões, cada um ligado ao cartão de onde veio por uma
  aresta com rótulo (*definição*, *implementa*, *estende*, *chama*…). O teclado
  segue uma definição até o seu cartão, e
  [Voltar e Avançar](/docs/project-map#finding-your-way) percorrem os cartões
  que você seguiu.
- **Documentação rápida** (`lsp.hover`) mostra o hover do servidor de linguagem
  sobre um cartão. **Manter como cartão**, sob a documentação, a mantém no mapa
  como um cartão Documentação ao lado do código, para que ela continue à vista
  enquanto você segue lendo; **Manter a documentação como cartão** no menu do
  cartão (`projectMap.keepDocumentation`) faz o mesmo em um passo. Só um cartão
  Documentação fica aberto por vez: manter a documentação de outro nome o
  preenche. Escape ou o seu × o fecha.
- **Quem responde.** Um servidor de linguagem que já está em execução para a
  linguagem responde, mesmo para arquivos sem aba no editor, e o editor fica
  onde está. Sem um, Ir para a definição encontra as declarações desse nome.
- **Um cartão para uma cadeia de passos.** Como a
  [aba de visualização](/docs/code-navigation#preview-tabs) de um editor, um
  cartão aberto por Ir para a definição, a declaração, a definição do tipo ou o
  supermétodo é uma pré-visualização, com o título em itálico. O próximo Ir para
  a partir dele abre onde ele estava e o substitui, então uma cadeia de passos
  mantém um único cartão à vista. Fixe, arraste ou redimensione uma
  pré-visualização para mantê-la.
- **Dentro das bibliotecas.** Em um projeto Java, uma definição, um chamador ou
  um supertipo no JDK ou em uma dependência abre o código-fonte dessa classe
  como um cartão, como fazem as abas de biblioteca do editor. Ele tem realce,
  resumo e pesquisa como qualquer outro cartão, e avisa que é código-fonte de
  biblioteca; o seu **Abrir** abre a aba de biblioteca dessa classe no editor.
- **No editor** ▸, no menu de um cartão e de uma linha de declaração, executa
  Ir para a definição, Localizar utilizações, Ir para a implementação,
  Hierarquia de tipos e Hierarquia de chamadas no editor em vez disso, naquele
  ponto, trazendo a janela do editor para a frente.
- **Ir para arquivo e Ir para símbolo.** Digitados na janela do mapa, o
  localizador de arquivos
  (`file.find` ou `nav.gotoFile`; `Ctrl+P` no VS Code, `Ctrl+Shift+N` no IntelliJ, `C-x C-f` no
  Emacs) e Ir para símbolo no espaço de trabalho (`lsp.gotoSymbol`) abrem sobre o mapa, e
  o que você escolhe abre ali como um cartão, com o nome selecionado. O
  localizador começa na pasta do cartão em que você está, Ir para símbolo
  pergunta ao servidor de linguagem desse cartão, e Voltar retorna ao cartão de
  onde você veio. Sem um servidor de
  linguagem, Ir para símbolo inicia em vez disso uma pesquisa `@name` no mapa.

### Chamadores, referências e chamados como cartões

Para ver onde uma declaração é usada, clique com o botão direito nela, ou em um
nome em um cartão, e escolha **Mostrar chamadores como cartões**, **Mostrar
referências como cartões**, **Mostrar implementações como cartões** ou **Mostrar
subtipos como cartões**. **Mostrar chamados como cartões**
(`projectMap.showCallees`, que você pode associar a uma tecla) abre um cartão
para cada declaração que a função chama, a partir da hierarquia de chamadas do
servidor de linguagem, com o número de pontos de chamada na sua aresta.

- Os lugares encontrados abrem como cartões em volta dele, cada um ligado a ele
  por uma aresta que diz como: *chama*, *referência* ou *por nome*. Cada um abre
  na chamada ou no uso, com o nome selecionado.
- Até seis abrem (dois a menos que ⋯ → **Máximo de cartões abertos**), o código mais próximo da declaração primeiro e os testes por último, e um
  chip **+N mais** no cartão guarda o resto. Quando os cartões fixados não
  deixam espaço, os lugares que sobram também vão para o chip, e a linha de
  status avisa isso.
- Fechar o cartão de onde você perguntou fecha os cartões que ele abriu, exceto
  os fixados, e passar esse cartão para outra declaração encerra a pergunta.
- Sem servidor em execução, ou quando ele falha ou não responde a tempo, o
  Editora procura o nome nos arquivos do projeto em vez disso: essas arestas são
  tracejadas e dizem *por nome*, e a linha de status diz por quê.

O chip **+N mais** abre uma lista ao lado do cartão com **todos os lugares**,
agrupados por arquivo, cada um com o texto da sua linha; os lugares que têm um
cartão ficam marcados. Digite para filtrar por arquivo ou texto, e desmarque
**Testes** para deixar de fora arquivos e pastas de teste. `Enter` ou um clique
duplo abre um lugar como cartão exatamente naquela linha. *Mapa do projeto:
Mostrar todos os lugares* (`projectMap.allPlaces`) abre a lista pelo teclado.

### Testes, histórico e pastas

- **Teste / sujeito relacionado**, no menu de uma linha de arquivo e de um
  cartão, encontra o teste do arquivo, ou a classe que um teste testa, e a
  mostra no mapa; quando há vários, você escolhe um.
- **Mostrar histórico do Git do arquivo** no submenu **Git** ▸ de um cartão
  mostra o log do arquivo. O menu de uma pasta tem Git ▸ **Mostrar histórico do
  Git**, o [log do Git](/docs/git#git-log) dessa pasta.
- **Localizar na pasta…**, no menu de uma pasta, pesquisa o texto da pasta no
  mapa (veja [Pesquisar no mapa](/docs/project-map#searching-the-map)); na árvore
  do projeto, abre [Localizar nos arquivos](/docs/navigation#find-in-files) nessa
  pasta.

## Hierarquias e o Grafo de símbolos

**Mostrar hierarquia de chamadas** e **Mostrar hierarquia de tipos**, no menu de
um cartão ou de uma linha de declaração, ou Hierarquia de chamadas e Hierarquia
de tipos digitados ali
(`lsp.callHierarchy`, `lsp.typeHierarchy`), abrem uma **árvore** ao lado do
cartão. Ela começa pelos chamadores (ou, para um tipo, pelos subtipos); abra uma
linha para ver os chamadores dela, um nível por vez, tão fundo quanto você
quiser.

- Funciona com um servidor de linguagem e, para os chamadores, sem um,
  comparando nomes.
- Uma função que chama a si mesma por meio de outras é marcada *(recursivo)* em
  vez de se repetir para sempre.
- O botão **⇄** (`projectMap.hierarchyFlip`) vira a árvore para o outro lado:
  chamadores ⇄ chamados, subtipos ⇄ supertipos.
- `Enter` ou um clique duplo abre a declaração daquela linha como um cartão, e
  Voltar retorna para onde você estava; `Escape` fecha a árvore.

**Grafo de símbolos** (`projectMap.showSymbolGraph`), no menu de um cartão ou de
uma linha de declaração, abre um cartão com o método ou a classe no meio: o que
o chama à esquerda, o que ele chama à direita, os tipos que ele estende ou
implementa acima, e os que o estendem ou implementam abaixo. `Enter` em qualquer
um deles leva o grafo até ali (**Mostrar seu grafo**), para que você possa
percorrer o código;
`Backspace` volta. Clique no centro, ou escolha **Abrir como cartão**, para
abrir o cartão dele. Só um cartão Grafo de símbolos fica aberto por vez.

## Problemas no mapa

Os arquivos com erros ou avisos, e as pastas que os contêm, são marcados no mapa
com um ponto vermelho ou âmbar e nomes coloridos, como a janela Problemas os
lista; a dica deles diz quantos são. O chip **Problemas** na linha dos filtros
(`projectMap.filterProblems`) os destaca. Próximo problema e Problema anterior
(`lsp.nextProblem`, `lsp.previousProblem`) digitados no mapa percorrem os
problemas do projeto inteiro, abrindo o cartão de cada um; digitados em um
cartão, eles percorrem primeiro os problemas desse cartão.

## Explicar com IA

Com um [provedor de IA](/docs/ai) configurado, **Explicar com IA** no menu de um
cartão de código (`projectMap.explainWithAi`) envia o código que o cartão mostra
— um arquivo inteiro, ou as linhas de uma declaração — e a explicação chega aos
poucos no cartão Documentação ao lado dele, intitulado *Explicação*, com o
provedor e o modelo no fim. **Explicar a pasta com IA** no menu de uma linha de
pasta
(`projectMap.explainFolderWithAi`) envia a listagem da pasta e os primeiros
16 KB do seu README em texto (um `README.pdf` ou uma imagem fica de fora) e
explica para que serve a pasta. Os segredos no que é enviado são ocultados
primeiro, como fazem as
[Ações de IA](/docs/ai#what-leaves-your-machine). Sem um provedor, as duas linhas
ficam acinzentadas e dizem por quê. Um arquivo criptografado nunca é enviado.

## Cobertura de testes no mapa

Enquanto a [cobertura de código](/docs/test-runner#code-coverage) está ativada e
um relatório é encontrado, cada arquivo e pasta do mapa de que o relatório fala
tem uma faixa fina ao longo da borda superior: verde para a parte das suas
linhas que os testes executaram, vermelha para o resto. Uma pasta soma os
arquivos abaixo dela. A dica dá a porcentagem e as contagens de linhas, como a
barra de status faz para o arquivo ativo. A margem de um cartão tem a faixa de
cobertura do editor ao lado dos números de linha, esmaecida como o editor a
esmaece quando o arquivo mudou depois do relatório. Na linha selecionada, a
parte "executada" da faixa e o ponto de TODO são desenhados na cor do texto da
linha, para que continuem visíveis sobre a cor de destaque. O mapa
encontra os arquivos do relatório no próprio projeto (um relatório JaCoCo os
nomeia por pacote), deixando de fora o que o `.gitignore` deixa de fora, e
acompanha um relatório novo.

## TODOs no mapa

Os arquivos com comentários TODO, e as pastas que os contêm, têm um pequeno ponto
na cor de destaque no canto superior do ícone; a dica deles diz quantos são. São
os achados da [janela TODO](/docs/todo): o mapa analisa o projeto inteiro quando
é mostrado, e um momento depois que um arquivo abaixo dele é salvo, criado ou
excluído, ele lê de novo só os arquivos das pastas que mudaram. A janela TODO,
quando aberta, mostra a mesma resposta, e o seu Atualizar analisa o projeto inteiro de novo. O chip **TODOs** na
linha dos filtros (`projectMap.filterTodos`) os destaca. Próximo TODO e TODO
anterior (`todo.next`, `todo.previous`) digitados no mapa percorrem os TODOs do
projeto inteiro, abrindo o cartão de cada um, e a linha de status mostra a linha
do TODO. Com o realce de TODO desativado, o mapa não marca nenhum.

## Beans do Spring no mapa

Em um projeto [Spring Boot](/docs/spring-boot), os arquivos que declaram beans
do Spring têm um pequeno ponto verde no canto inferior esquerdo do ícone. A dica
de um arquivo nomeia os seus beans pelo estereótipo, como
`@Controller OrderController (GET /orders)`.
A dica de uma pasta diz quantos beans ela contém. O chip **Spring** na linha dos
filtros (`projectMap.filterSpring`) os destaca. Ele só aparece quando o projeto
tem beans.

Com **Mostrar dependências da seleção** ativado, os arquivos a que um bean está
ligado contam como usados, e os arquivos cujos beans o injetam contam como
usuários. O Spring liga por tipo, então a implementação de uma interface
injetada e uma classe do mesmo pacote também contam, sem import.

Os beans vêm do índice do servidor do Spring Boot. O mapa os pede quando é
mostrado, um momento depois que um arquivo abaixo dele é salvo, criado ou
excluído, e sempre que o servidor diz que o seu índice do projeto mudou: depois
de ler o projeto, e depois de cada arquivo Java que você salva. Ele só pergunta
a um servidor que já está em execução para o projeto, então, sem nenhum arquivo
Java do projeto aberto ainda, nada é marcado; os beans aparecem quando um é
aberto e o servidor já leu o projeto.

## Seguir o depurador

Quando uma sessão de depuração pausa com a janela do mapa aberta, o mapa abre o
cartão do método em que ela parou, marca a linha com a linha de execução âmbar e
a seta do editor (vermelha em uma exceção), e mostra a **Pilha de chamadas** ao
lado.

- Clique em um quadro ali, ou pressione `Enter`, para mostrá-lo no depurador; o
  cartão acompanha.
- Com **Mostrar os chamadores como cartões** desativado, cada passo substitui o
  cartão da parada onde ele estava, a menos que você o tenha fixado, movido ou
  redimensionado.
- O mapa se desloca até o cartão, mas deixa o teclado onde está.
- Os métodos que o chamaram também ganham cartões, até quatro quadros do seu
  projeto: cada um abre ao lado do cartão do método que ele chamou, com a sua
  chamada marcada em cinza, e com uma seta até esse cartão (tracejada quando há
  código de biblioteca no meio).
- O cartão de cada quadro mostra os valores das variáveis locais no fim das suas
  linhas, como o editor faz enquanto está pausado.
- Um cartão que um passo deixa para trás fica como uma *parada anterior*:
  esmaecido, com moldura tracejada, a linha em cinza e os valores como eram
  então. As três mais recentes ficam; uma mais antiga fecha, a menos que você a
  tenha fixado, movido ou redimensionado.
- Retomar a execução tira as marcas e os valores ao vivo; as paradas anteriores
  ficam. Quando a sessão termina (Parar, ou o programa sai), as suas paradas
  anteriores e os cartões dos chamadores também vão embora.
- Desative os cartões dos chamadores com ⋯ → **Mostrar os chamadores como cartões**
  (`projectMap.toggleCallerCards`).
- Desative tudo com ⋯ → **Seguir o depurador**
  (`projectMap.toggleFollowDebugger`). As duas escolhas são lembradas por
  espaço de trabalho.

Os pontos de interrupção definidos pela margem de um cartão são descritos em
[Ler código em um cartão](#reading-code-in-a-card).

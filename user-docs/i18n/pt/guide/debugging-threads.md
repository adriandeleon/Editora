---
title: Threads, histórico e memória
description: "Histórico de depuração, a visualização de threads, despejos de threads, pilhas em paralelo, desmontagem e memória, fontes carregadas e código sem arquivo."
source: 575ac7a824dc
---

Parte de [Depuração](/docs/debugging), que inicia uma sessão, descreve a janela Depurar e lista todos os comandos do depurador.

Estas visualizações mostram uma sessão por outros lados: as paradas anteriores dela, todas as threads
de uma vez, e o código e a memória por baixo do código-fonte.

## Histórico de depuração

A janela Depurar guarda cada parada de uma sessão como ela foi mostrada: a pilha de chamadas,
os valores que você olhou em Variáveis, as suas inspeções, os valores em linha e os
valores fixados. Depois que o programa seguiu em frente, você pode voltar a uma parada anterior
e lê-los de novo. O próprio Editora guarda as paradas e não pede nada ao depurador,
então isso funciona com o depurador de qualquer linguagem.

- **Anterior** e **Seguinte**, os botões ‹ e › na barra de ferramentas da janela Depurar
  (ou **Depurar: Anterior (histórico)** e **Depurar: Seguinte (histórico)**), vão para a parada antes ou depois
  da mostrada.
- **Depurar: Mostrar histórico…** (`debug.showHistory`) lista as paradas, cada uma com
  o número, a hora, por que parou e onde. Escolha uma para voltar a ela.

![A lista Histórico de depuração: Parada 7, ponto de interrupção, main.checkout — shelf.go:46, depois as Paradas 6 a 1, cada uma um ponto de interrupção em main.checkout em shelf.go:42, com a hora de cada parada](/screenshots/docs/debug-history-list.png "Depurar: Mostrar histórico… lista as paradas da sessão, da mais recente para a mais antiga.")

Uma parada anterior é mostrada somente leitura. Um aviso acima da janela Depurar diz qual
parada é, quando e onde parou, e que os valores são os daquele momento;
o botão **Voltar à parada atual** dele volta ao programa como ele está agora.
A pilha de chamadas e os valores da parada preenchem a janela Depurar, os valores que mudaram
desde a parada anterior ficam [destacados](/docs/debugging-values#inspecting-values) como sempre, e o
editor marca a linha da parada em cinza, com os valores em linha e fixados dela. Passar o mouse
sobre um nome não avalia nada ali. Avançar a partir da última parada, um passo, Continuar ou
uma nova parada também voltam à parada atual.

![shelf.go durante uma sessão de depuração Go, mostrado na parada 4 de 7: a linha 42, total += subtotal, está marcada em cinza com os valores em linha dela, total: 19.919 e subtotal: 4.8; a janela Depurar abaixo tem o aviso Parada 4 às 22:33:59, ponto de interrupção: main.checkout (shelf.go:42). Valores de então; o programa continuou, com um link Voltar à parada atual, a pilha de chamadas em main.checkout, Variáveis com os valores que mudaram desde a parada 3 destacados, e o console listando Recorded stop 1 a Recorded stop 6](/screenshots/docs/debug-history.png "Uma parada anterior, lida de volta no Histórico de depuração: um ponto de interrupção de registro guardou seis paradas enquanto o programa seguia em frente.")

Só são guardados os valores que foram buscados enquanto a parada estava ativa. Uma linha que ninguém
expandiu naquela parada diz *(não aberto nessa parada)*, já que os filhos dela
nunca foram pedidos e o programa seguiu em frente.

**Mostrar histórico do valor**, no menu de contexto de uma linha de Variáveis ou de Inspeções
(`debug.selectedValueHistory`), lista o valor dessa linha em cada parada guardada do mesmo quadro e marca as que
mudaram. Escolha uma para voltar a essa parada. Em uma parada anterior, o menu
também tem Copiar valor e Copiar nome, já que nada ali pode ser alterado.

As paradas são guardadas só na memória, nunca em disco. Uma sessão guarda 200 por
padrão e esquece as mais antigas além disso; **Paradas salvas** em **Configurações →
Depuração → Histórico** define o valor como Desativado, 50, 200, 1.000 ou 5.000. Uma nova sessão
começa com um histórico vazio, mas depois que o programa termina você ainda pode ler as
paradas da última sessão até iniciar a próxima.
[Pontos de interrupção de registro](/docs/debugging-breakpoints#recording-breakpoints) adicionam paradas ao histórico
sem parar o programa.

## Visualização de threads

A pilha de chamadas mostra uma thread por vez, a escolhida na lista suspensa de threads
acima dela (**Depurar: Escolher o thread…**, `debug.chooseThread`, abre a lista
pelo teclado). O seletor **Threads** ao lado dessa lista
(`debug.toggleThreadsView`) substitui os quadros e a lista por todas as
threads do programa. **Depurar: Threads**
(`debug.threads`, também em **Executar ▸ Depurador**) abre a janela Depurar nele.
Desligue o seletor para ver os quadros de novo.

Cada linha indica uma thread e o estado dela: **Em execução**, ou suspensa e por quê:

- **Suspensa em um ponto de interrupção**
- **Suspensa após um passo**
- **Suspensa em uma exceção**
- **Em pausa**
- **Suspensa no início**
- **Suspensa ao entrar em um método**
- **Suspensa em um acesso a um campo**

A thread na tela, cujos quadros e variáveis a janela Depurar mostra, fica em
negrito e marcada com ▶. As threads de manutenção da própria JVM ficam de fora, a menos que alguma
delas esteja suspensa.

Clique com o botão direito em uma thread para agir só sobre ela:

- **Pausar thread** (`debug.pauseSelectedThread`), em uma thread em execução, suspende só essa thread; as outras
  continuam rodando. A parada dela é mostrada, como qualquer parada.
- **Retomar thread** (`debug.resumeSelectedThread`), em uma thread suspensa, retoma só essa thread; as
  outras continuam suspensas. Se era a thread na tela, a próxima thread suspensa
  é mostrada.
- **Mostrar a pilha** (`debug.showSelectedThreadFrames`), em uma thread suspensa, desliga o seletor e mostra a
  pilha de chamadas e as variáveis dessa thread. Enter ou um clique duplo na linha faz o
  mesmo.
- **Terminar a thread** (`debug.terminateSelectedThread`) encerra só essa thread, depois de uma pergunta que a nomeia,
  já que isso não pode ser desfeito; o programa segue sem ela. Só aparece com um depurador que consegue encerrar uma
  thread, como o CodeLLDB, o netcoredbg ou o depurador JavaScript para um worker. O GDB não consegue.

A lista acompanha cada parada e cada Continuar, e as threads que começam ou terminam enquanto
o programa roda a atualizam.

Com Python (debugpy), Pausar thread e Retomar thread pausam ou retomam o programa
inteiro, não uma thread.

## Despejo de threads

**Depurar: despejo de threads** (`debug.threadDump`, também em **Executar ▸ Depurador** e nos
menus de contexto da [visualização de threads](#threads-view) e da pilha de chamadas)
mostra todas as threads do programa com a pilha de chamadas delas, em uma janela própria,
como faz o Get Thread Dump do IntelliJ IDEA. As threads ficam listadas à esquerda
com o estado delas, a thread na tela primeiro; a pilha de chamadas da selecionada fica
à direita.

Funciona também em um programa em execução: o Editora o pausa por um instante, tira o
despejo e o deixa seguir, sem mover o editor para onde ele estava. É assim que
se vê o que um programa travado está fazendo. Em um programa em pausa, o despejo é
o da parada.

- **Agrupar pilhas idênticas**, ativado por padrão, coloca as threads cujas pilhas são
  iguais em uma só linha, como *worker-0 e mais 19*, então vinte workers de um pool
  esperando no mesmo lugar aparecem como um só.
- O campo **Filtrar threads e frames** encontra uma thread pelo nome dela ou pelo
  texto de um quadro.
- Enter ou um clique duplo em um quadro abre o código dele na linha dele, mesmo depois que o
  programa seguiu em frente: o despejo é um instantâneo.
- **Copiar** (`debug.copyDump`) coloca o despejo na área de transferência como texto, no
  formato em que o `jstack` imprime um; **Abrir como texto** (`debug.openDumpAsText`) o abre
  em uma aba somente leitura; **Tirar de novo** tira um novo.

Uma thread que estava em execução quando o despejo foi tirado não tem pilha de chamadas, e a
janela avisa e sugere Pausar, depois Tirar de novo. Isso acontece com Java quando
um ponto de interrupção para só a própria thread (veja
[Threads em um programa Java](/docs/java#threads-in-a-java-program)). O despejo de threads funciona
com Java, Python, Go e qualquer outro depurador que liste threads; as
goroutines do Go aparecem como threads.

## Pilhas em paralelo

**Depurar: Pilhas em paralelo** (`debug.parallelStacks`, ao lado do despejo de threads em
**Executar ▸ Depurador** e nos menus da visualização de threads e da pilha de chamadas) desenha a pilha de chamadas
de todas as threads como uma só árvore, como faz a janela Parallel Stacks do Visual Studio.
As chamadas mais externas ficam embaixo. As threads que passaram pelas mesmas
chamadas compartilham uma caixa, que diz quantas threads contém, e a árvore se ramifica
onde elas seguiram caminhos diferentes, então vinte workers esperando no mesmo lugar são uma
caixa de vinte threads. Um quadro cujas threads estão em linhas diferentes da mesma
função diz *várias linhas*.

A thread na tela fica destacada de ponta a ponta, em cada caixa por onde passa
e no próprio quadro do topo dela. Um clique em um quadro, ou Enter nele, abre a linha dele.
**Copiar** (também `debug.copyDump`) coloca a árvore na área de transferência como texto
recuado, e **Tirar de novo** a desenha outra vez. Como no despejo de threads, um programa em execução é pausado por um instante
e segue, e as threads que estavam em execução em uma parada, sem pilha para desenhar,
são contadas em uma nota. Verificado com Python, Java e Go.

## Desmontagem e memória

Para C, C++, Rust e Go, a terceira área da janela Depurar mostra o código de máquina
e a memória do programa, além do console dele, como fazem o VS Code, o Visual
Studio e o IntelliJ. Três botões de alternância no cabeçalho da área alternam entre
**Console** (`debug.showConsoleArea`), **Desmontagem** e **Memória**. **Depurar: Mostrar a desmontagem**
(`debug.showDisassembly`) e **Depurar: Mostrar a memória** (`debug.showMemory`), também
em **Executar ▸ Depurador**, abrem a janela Depurar nelas. As duas visualizações precisam de um
depurador que as ofereça: o CodeLLDB, que depura Rust, C e C++, o GDB, que
depura C e C++, e o Delve, que depura Go, oferecem. Com outro depurador, a visualização diz que não consegue.

**Desmontagem** mostra as instruções de máquina em volta do quadro selecionado,
cerca de 120 delas, com os endereços. A instrução em que o quadro está fica
marcada e selecionada, e cada sequência de instruções é rotulada com a linha de código-fonte
de onde veio. Clique duas vezes em uma instrução para abrir a linha de código-fonte dela. A
lista é preenchida de novo a cada parada e quando você escolhe outro quadro na pilha
de chamadas.

![shelf.go pausado na linha 39 em um programa Go, com a visualização Desmontagem da janela Depurar aberta ao lado de Variáveis: instruções de máquina como CALL main.discountFor(SB) e MOVSD_XMM X0, 0x58(SP) com os endereços, sequências rotuladas shelf.go:37, shelf.go:38 e shelf.go:39, e a instrução em que o quadro está destacada](/screenshots/docs/debug-disassembly.png "A visualização Desmontagem: as instruções em volta da linha parada, cada sequência rotulada com a linha de código-fonte dela.")

Enquanto a lista Desmontagem tem o teclado, **Passar por cima** e **Entrar**
avançam uma instrução por vez em vez de uma linha, como na visualização
Disassembly do VS Code. **Depurar: Passar sobre a instrução**
(`debug.stepOverInstruction`) e **Depurar: Entrar na instrução**
(`debug.stepIntoInstruction`), em **Executar ▸ Passo a passo**, fazem isso de qualquer lugar; Entrar
na instrução segue uma chamada para dentro da função chamada. Com um depurador que
avança só por linha, eles avisam na barra de status.

**Memória** mostra a memória do programa em linhas de 16 bytes: o endereço, os
bytes em hexadecimal e os mesmos bytes como texto. Ela lê 256 bytes por vez;
os botões ◀ e ▶ (`debug.memoryPreviousPage`, `debug.memoryNextPage`) mostram
os 256 bytes antes ou depois. Digite um endereço
(`0x…`) ou uma expressão, como o nome de uma variável, no campo dela e pressione
Enter: uma expressão mostra a memória onde o valor dela está. **Ver a memória**
(`debug.viewSelectedMemory`), no menu de contexto de uma variável em Variáveis,
abre a visualização nessa variável.
Memória que não pode ser lida, ou uma expressão sem endereço, é informada na
visualização.

Para alterar a memória enquanto o programa está em pausa, clique duas vezes em uma linha da
visualização Memória, pressione F2 ou escolha **Editar bytes…** no menu de contexto dela, e
digite os novos bytes, em hexadecimal ou como "texto entre aspas". Só os bytes que você
alterou são escritos, e a visualização Memória e Variáveis mostram os novos valores.
Isso funciona no CodeLLDB, no GDB e no Delve.

Quando o depurador informa que a memória mudou, por exemplo depois de você definir o
valor de uma variável, a visualização Memória lê a página dela de novo se a mudança cair
nela.

### Pontos de interrupção de dados em um endereço

**Depurar: Adicionar ponto de interrupção de dados em um endereço…** (`debug.addDataBreakpointAtAddress`),
também no menu de contexto de uma linha da visualização Memória, para o programa quando bytes em
um endereço são escritos, como o New Data Breakpoint do Visual Studio. Ele pede
o endereço (a partir do primeiro byte da linha selecionada, ou digitado como `0x…`) e quantos
bytes vigiar, 4 de início. A lista Pontos de interrupção mostra cada um: Enter abre a
visualização Memória nele, e Alt+D o remove. Um endereço pertence a uma execução do
programa e muda de uma execução para outra, então esses pontos duram a sessão de depuração e não
são salvos. Eles precisam de um depurador que vigie a memória por endereço (o
`supportsDataBreakpointBytes` do DAP), como o CodeLLDB; o adaptador de depuração do GDB não
oferece pontos de interrupção de dados, então o comando avisa disso ali.

### Pontos de interrupção de instrução

Na visualização Desmontagem, clique na margem antes do endereço de uma instrução,
pressione F9 ou use o menu de contexto da linha para colocar um ponto de interrupção nessa única
instrução de máquina. O programa para ali, e a visualização Desmontagem abre
nela. **Editar ponto de interrupção…** na linha dá a ele uma condição e uma contagem de passagens,
como tem um ponto de interrupção de linha. A lista Pontos de interrupção também mostra os
pontos de interrupção de instrução da sessão: Enter abre a visualização Desmontagem em um, e
Alt+D o remove. Um endereço pertence a uma execução do programa, então os pontos de interrupção
de instrução duram a sessão de depuração. Eles funcionam no CodeLLDB, no GDB e no Delve.

## Fontes carregadas e módulos

Enquanto uma sessão roda, duas listas mostram o que o programa carregou. As duas ficam em
**Executar ▸ Depurador** e na paleta, onde aparecem acinzentadas quando nenhuma sessão
está rodando.

**Depurar: Fontes carregadas…** (`debug.loadedSources`), como o Loaded
Scripts do VS Code, lista os scripts e arquivos de código-fonte que o programa carregou: os arquivos do seu
projeto primeiro, depois outros arquivos, depois o código que o depurador tem só na
memória, como os próprios módulos do Node.js (`<node_internals>/…`) e o código executado
por `eval`. Digite para filtrar. Enter em um arquivo o abre na aba dele, onde
os pontos de interrupção funcionam como em qualquer lugar. Enter em código na memória o abre somente leitura, com
o texto que o depurador fornece, como descreve [Código sem arquivo](#code-without-a-file).

![A lista Depurar: Fontes carregadas… sobre uma sessão JavaScript em pausa: shelf.js marcado pasta do projeto primeiro, depois \<node_internals\>/_http_agent, _http_client, async_hooks, buffer e outros, cada um marcado só de leitura, do depurador · Ignorado por skipFiles](/screenshots/docs/debug-loaded-sources.png "Fontes carregadas em uma sessão Node.js: o arquivo do projeto primeiro, depois os próprios módulos do Node.js.")

**Depurar: Módulos…** (`debug.modules`), como a janela Modules do Visual Studio,
lista as bibliotecas, assemblies ou módulos que o programa carregou, o seu código
primeiro. Cada linha mostra o que o depurador diz deles: se os símbolos estão
carregados, a versão, se é o seu código ou se é otimizado, o intervalo de endereços
e o caminho. Enter ou Alt+C copia o caminho do módulo.

![A lista Depurar: Módulos… sobre uma sessão C# em pausa em Checkout.cs: Shelf.dll primeiro com Symbols loaded. e o caminho na pasta bin/Debug/net10.0 do projeto, depois System.Collections.dll, System.Console.dll, System.Linq.dll, System.Private.CoreLib.dll, System.Runtime.dll e System.Runtime.InteropServices.dll, cada um com Symbols not found. e o caminho no runtime compartilhado do .NET](/screenshots/docs/debug-modules.png "Módulos em uma sessão C#: o assembly do próprio programa primeiro, com os símbolos carregados, depois os assemblies do .NET que ele usa.")

Qual lista cada depurador preenche:

| Depurador | Fontes carregadas | Módulos |
| --- | --- | --- |
| JavaScript e TypeScript (vscode-js-debug) | sim | não |
| Rust, C e C++ (CodeLLDB) | não | sim, com o estado dos símbolos |
| C# (netcoredbg) | não | sim |
| Python (debugpy) | não | os módulos cujo código rodou sob o depurador, como o seu script como `__main__`; não todo import |
| Java, Go | não | não |

Quando o depurador não preenche uma lista, como os de Java e Go não preenchem nenhuma, o
comando avisa na barra de status. As listas acompanham o programa enquanto
ele roda: uma fonte ou um módulo que ele descarrega sai da lista.

## Código sem arquivo

Quando um programa JavaScript ou TypeScript para em, ou entra em, código que o
depurador tem só na memória, como código executado por `eval`, esse código abre em uma aba somente leitura, com o nome que o depurador lhe dá
(como `<eval>/VM46947589`), com a linha atual marcada, como o VS Code o mostra.
A aba abre uma vez por
sessão; uma parada posterior no mesmo código a traz para a frente. A pilha de chamadas
mostra esses quadros como qualquer outro, e clicar em um abre o código dele.

![Uma aba somente leitura chamada \<eval\>/VM46947589 com as cinco linhas de uma função report, a linha 3 debugger; marcada como a linha atual, e a janela Depurar com a pilha de chamadas global.report:3, VM46947589 acima de \<anonymous\>:26, shelf.js](/screenshots/docs/debug-eval-source.png "Código executado por eval, mostrado somente leitura onde parou.")

Pontos de interrupção podem ser definidos nessa aba. Eles duram só aquela sessão de depuração:
não são salvos, e somem quando a sessão termina, porque o código existe
só naquela execução do programa.

Uma pausa enquanto o programa espera dentro do próprio código do Node.js, em um timer por
exemplo, ainda mostra a sua própria linha, não as entranhas do Node.js. O depurador do Python
deixa o código executado por `exec` fora da pilha de chamadas por padrão, então na prática
isto vale para JavaScript e TypeScript. Uma parada anterior nesse código, vista no
[Histórico de depuração](#debug-history), ainda diz que não há código-fonte.

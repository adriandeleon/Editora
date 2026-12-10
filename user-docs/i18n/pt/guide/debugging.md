---
title: Depuração
description: "Comece a depurar pelo Debug Adapter Protocol: a janela Depurar, as teclas e o console dela, e todos os comandos e menus do depurador."
source: 74f8dddb1091
---

O Editora depura [**Java**](/docs/java#debugging), [**Python**](/docs/python#debugging),
[**JavaScript e TypeScript**](/docs/javascript-typescript#debugging) (Node.js e navegadores),
[**Groovy**](/docs/groovy#debugging), [**Kotlin**](/docs/kotlin#debugging),
[**Clojure**](/docs/clojure#debugging), [**Scala**](/docs/scala#debugging), [**Go**](/docs/go#debugging),
[**Rust**](/docs/rust#debugging), [**C e C++**](/docs/c-cpp#debugging),
[**C#**](/docs/csharp#debugging), [**Ruby**](/docs/ruby#debugging),
[**PHP**](/docs/php#debugging), [**Bash**](/docs/shell#debugging),
[**Elixir**](/docs/elixir#debugging), [**PowerShell**](/docs/powershell#debugging),
[**Dart e Flutter**](/docs/dart#debugging) e [**Lua**](/docs/lua#debugging) pelo Debug Adapter Protocol, com uma janela de ferramentas Depurar no estilo do IntelliJ (`M-g d` no Emacs,
Ctrl+Shift+Y no CUA e no Sublime Text, Ctrl+Shift+D no VS Code, Alt+5 no
IntelliJ IDEA; ⌘ no lugar de Ctrl, e ⌘5 no IntelliJ IDEA, no macOS). A depuração
vem **ativada por padrão**, e o depurador de cada linguagem inicia assim que o adaptador dela
é encontrado ([Instalar adaptadores](/docs/debugging-adapters#installing-adapters)); a opção é **Ativar
a depuração (DAP)** em **Configurações → Depuração**. As configurações do
`.vscode/launch.json` de um projeto iniciam como o VS Code as inicia
([Configurações do launch.json](/docs/debugging-sessions#launchjson-configurations)), e qualquer outro
depurador que fale o protocolo pode ser adicionado
([Adaptadores de depuração próprios](/docs/debugging-adapters#debug-adapters-of-your-own)). Vários programas
podem ser depurados ao mesmo tempo, cada um em uma sessão própria
([Várias sessões](/docs/debugging-sessions#several-sessions)), e um [composto](/docs/debugging-sessions#compounds) inicia
vários juntos. Scripts de shells que não sejam o Bash, como zsh ou fish,
não podem ser depurados; [Executar com rastreamento](/docs/run-debug#run-with-trace) mostra cada linha de um
script enquanto ela roda.

Esta página inicia uma sessão e trata da janela Depurar e de todos os comandos do
depurador; sessões, pontos de interrupção, valores, threads e adaptadores têm cada um uma página
própria ([Mais sobre depuração](#more-on-debugging)). A configuração própria de cada linguagem,
a depuração de testes e as particularidades estão na página dela em **Linguagens**, na barra lateral.

## Começar a depurar

1. **Defina um ponto de interrupção** na linha em que o programa deve parar: clique na
   faixa à esquerda dos números de linha, ou use **Depurar: Alternar ponto de interrupção**
   (`debug.toggleBreakpoint`) na linha do cursor. A tecla dele é F9 nos mapas de teclas VS
   Code, CUA e Sublime Text, Ctrl+F8 (⌘F8 no macOS) no mapa de teclas IntelliJ
   IDEA, e `C-c C-b` no Emacs. Um ponto marca a linha.
2. **Inicie o programa** no depurador com **Depurar: Iniciar / Continuar**
   (`debug.start`): F5 nos mapas de teclas VS Code, CUA e Sublime Text, Shift+F9
   (⌃D no macOS) no mapa de teclas IntelliJ IDEA, e `C-c C-d d` no Emacs. Ele
   depura o arquivo atual, como faz **Depurar arquivo** no menu de contexto do
   editor. Em um projeto Maven ou Gradle, **Depurar: Depurar classe principal…**
   (`debug.mainClass`) escolhe uma classe principal em vez disso.
3. Quando o programa chega ao ponto de interrupção, ele para ali: a linha fica marcada,
   e a [janela Depurar](#the-debug-window) abre com a pilha de chamadas, as
   variáveis e o console. Avance pelo código com Passar por cima, Entrar
   e Sair, continue até o próximo ponto de interrupção com Iniciar / Continuar, e encerre
   a sessão com Parar. As teclas estão em
   [Comandos e menus](#commands-and-menus).

O que Iniciar / Continuar executa para um arquivo, como um teste, o servidor de uma aplicação web ou um
script, está na página de cada linguagem em **Linguagens**. Para iniciar uma sessão
de outro jeito, a partir de uma configuração do launch.json, de uma configuração de execução salva ou de um
programa que já está rodando, veja [Iniciar uma sessão](/docs/debugging-sessions).

Quando um arquivo não pode ser depurado, a barra de status diz por quê e o que fazer: a depuração
de Python ou JavaScript está desativada, o debugpy não foi encontrado para o
interpretador Python, ou o vscode-js-debug ou o Node.js não foi encontrado.

## A janela Depurar

![Um programa Java pausado em um ponto de interrupção em Shelf.java com a janela de ferramentas Depurar abaixo: a pilha de chamadas, uma árvore de variáveis com a lista items expandida, e o console](/screenshots/features/debugging.png "Pausado em um ponto de interrupção: pilha de chamadas, variáveis e console na janela Depurar.")

A janela Depurar tem uma visualização de threads e da pilha de chamadas, uma árvore de variáveis carregada sob demanda com
**definição de valor**, **inspeções**, um [campo de avaliação](/docs/debugging-values#evaluating-expressions) e um
console. Enquanto o programa está suspenso, **valores
em linha** aparecem depois de cada linha e passar o mouse sobre uma variável mostra o valor dela.
Passar o mouse sobre um atributo mostra a expressão inteira: o `x` de `p.x` mostra
`p.x`, não uma variável chamada `x`. O hover para em uma chamada ou em um índice, então
nunca executa código.

Em Variáveis e nas inspeções, o nome, o valor e o tipo de cada linha são coloridos como
código no tema atual do editor: strings, números, constantes como `true`,
`null` e `None`, e nomes de tipos, incluindo cada elemento de um valor de lista ou
dicionário. Uma inspeção que não pode ser avaliada mostra a mensagem do depurador em itálico
vermelho no lugar.

Quando o painel é largo o bastante, a pilha de chamadas, as variáveis e o console ficam lado
a lado; eles se empilham quando ele é estreito. Uma pilha de chamadas profunda lista primeiro os 50
quadros do topo, e mais quando você pede ([A pilha de chamadas](/docs/debugging-values#the-call-stack)). O
console quebra as linhas longas.
Ele é limpo a cada execução e mantido depois que a sessão termina, e o
menu de contexto dele tem **Limpar console**. A tecla Localizar do seu mapa de teclas no console,
ou **Depurar: Localizar no console** (`debug.findInConsole`) de qualquer lugar, abre uma
barra de pesquisa sobre ele que pesquisa enquanto você digita: Enter vai para a próxima ocorrência,
Shift+Enter para a anterior, e executar o comando de novo também vai para a
próxima ocorrência. Ele guarda os últimos 200.000 caracteres;
quando a saída mais antiga foi descartada, a linha de estado da janela Depurar avisa.

Um indicador giratório ao lado do estado da janela Depurar gira enquanto o build antes da execução,
o início da sessão ou o programa estão rodando, e para enquanto o programa está
em pausa (em um ponto de interrupção, um passo ou Pausar). Pausar só funciona em um programa
em execução, então fica acinzentado enquanto o programa está em pausa, iniciando ou sendo
compilado. Em Java, Pausar para todas as threads do programa, e Continuar retoma
todas elas (veja [Threads em um programa Java](/docs/java#threads-in-a-java-program)).
**Reiniciar** fica desativado para um depurador anexado a uma execução de teste ou de build (a
dica dele diz por quê); uma sessão iniciada com *Executar → Anexar a um programa em execução…* ainda pode ser
reiniciada.

### Em qual runtime uma sessão roda

Ao lado desse estado, a janela Depurar indica o runtime em que o programa depurado
roda, como a [janela Executar faz](/docs/run-debug#which-runtime-a-program-runs-under): o
JDK de uma execução Java, o Python com que o debugpy executa o script, ou o
Node.js de uma execução JavaScript. O nome some quando a sessão termina. Uma
sessão iniciada com *Executar → Anexar a um programa em execução…* não mostra nenhum, porque o programa já
estava rodando.

### Teclas na janela Depurar

Iniciar uma sessão ou parar em um ponto de interrupção nunca move o foco do teclado
para a janela Depurar: o foco fica no editor, com o cursor na
linha em que o programa parou. Uma parada abre a janela Depurar de novo se você a fechou.

Quando você clica dentro da janela Depurar, teclas simples controlam a sessão, como no
gdb:

| Tecla | Ação |
| --- | --- |
| `c` | Iniciar ou continuar |
| `p` | Pausar |
| `n` | Passar por cima |
| `s` | Entrar |
| `f` | Sair (finish) |
| `u` | Executar até o cursor |
| `b` | [Passo atrás](/docs/debugging-values#stepping-backward) |
| Shift+C | [Continuar para trás](/docs/debugging-values#stepping-backward) |
| Shift+K | Parar |
| Shift+R | Reiniciar |

Parar e Reiniciar precisam de Shift, então um `k` ou `r` digitado por engano em uma lista não faz nada
ao programa. As teclas não valem enquanto você digita no campo de avaliação ou
no campo de entrada do console.
Avançar um passo mantém o foco na janela Depurar, então você pode avançar de novo e de novo.
A dica de um botão da barra de ferramentas mostra tanto a tecla dele no seu mapa de teclas quanto a tecla na
janela Depurar, por exemplo "Passar por cima (F10 · nesta janela: N)".

### Entrada do programa no console de depuração

Um programa **Java**, **Python**, **JavaScript** ou **Rust** depurado pode ler a
entrada padrão a partir do console de depuração, então um programa Python que chama `input()` espera
uma linha digitada ali.
O campo faz uma de duas coisas, e o prompt dele diz qual:

- Enquanto o programa **roda**, Enter envia a linha ao programa (uma linha
  vazia conta).
- Enquanto ele está **em pausa**, Enter avalia uma expressão.

O campo aceita as teclas de edição do seu mapa de teclas, como os
[campos de avaliação](/docs/debugging-values#typing-an-expression) aceitam.

Termine a entrada com `Ctrl+D` no campo, pelo menu de contexto do console, ou com
*Depurar: Terminar a entrada do programa (EOF)* (`debug.endProgramInput`).

Nesse modo o Editora inicia o próprio programa em vez de deixar isso para
o depurador, e o para em Parar, Reiniciar, uma nova execução, uma execução que falhou, ou ao
fechar a janela. A sessão termina quando o programa sai, depois da última
saída dele, e o console informa o código de saída. A saída de um programa Python fica
sem buffer, então um prompt aparece antes de o programa esperar. Linhas escritas no stdout
e no stderr quase no mesmo instante podem aparecer em qualquer ordem.

Vem **ativado por padrão**. A opção, **Executar o programa depurado no console
de depuração (entrada do programa)**, fica no cartão **Programas depurados** de
**Configurações → Depuração** (ou use
*Depurar: Alternar a entrada do programa no console de depuração*,
`debug.toggleProgramConsole`) e vale a partir da próxima execução. Ela se aplica
a um programa Java ou Rust iniciado, e a um programa Python ou JavaScript
iniciado neste computador; um arquivo Python ou JavaScript em um host remoto, no WSL ou em um
contêiner não é afetado, nem as sessões anexadas.

**Executar o programa em uma aba do Terminal**, logo abaixo, executa esse programa
em uma aba da janela de ferramentas [Terminal](/docs/terminal#run-and-debug-programs-in-a-terminal)
em vez do console de depuração. Use-a para um programa que desenha na
tela, lê teclas isoladas ou pede uma senha. A saída e a entrada dele ficam
então nessa aba, que tem o título *Depurar: \<file\>* e permanece quando o programa
termina. A primeira linha do console de depuração indica a aba. A saída do programa ainda
encerra a sessão, e Parar encerra o programa. Vem desativada por padrão e precisa da
opção do console do programa ativada.

Com a opção desativada, o depurador inicia o próprio programa Java. Um programa que
imprime muito recebe então a saída no console bem depois de escrevê-la; a
sessão termina, e a linha de saída aparece, quando a última parte dela chega.
Até lá o estado da janela Depurar mostra *Programa encerrado, a saída ainda está chegando*. O
console ainda informa o código de saída do programa no Linux e no macOS quando o
programa roda nesta máquina. No Windows, e em um host remoto, no WSL ou em um contêiner, ele
diz "O programa terminou." no lugar. A saída de um programa JavaScript, incluindo
`process.stdout.write`, ainda chega ao console, mas o programa não consegue ler
entrada.

### Valores e grupos no console de depuração

Um objeto no console de depuração pode ser aberto ali mesmo, como na árvore
Variáveis. Uma linha que começa com ▸ tem campos: clique nela, ou mova o cursor até ela
e pressione Enter, para mostrá-los recuados abaixo dela. Um campo com campos próprios
abre do mesmo jeito, e um segundo clique fecha o valor. Isso funciona para:

- Uma expressão que você avalia no console enquanto o programa está em pausa, com
  qualquer depurador. Se o depurador não tiver mais o valor depois que o programa
  continua (o java-debug os esquece), abri-lo avisa isso.
- Um objeto que um programa JavaScript registra (`console.log("user", user)`), quando o
  depurador JavaScript informa a própria chamada: em um navegador, e quando você
  se anexa ao Node.js.

Quando o depurador JavaScript informa um `console.log`, ele também mostra:

- **Grupos.** As linhas de `console.group()` ficam recuadas sob o rótulo dele,
  que você pode clicar para recolher e expandir depois que o grupo terminou.
  Um grupo `console.groupCollapsed()` se recolhe sozinho quando termina.
- **Origem.** O arquivo e a linha que imprimiram a linha, depois do texto dela
  (`app.js:12`). Clique para abrir essa linha.

Um programa Node.js que o Editora inicia mostra a própria saída como texto, então
os objetos registrados também aparecem como texto simples ali. Para abri-los ali mesmo, inicie o
programa com `--inspect` e use [Anexar a um processo](/docs/debugging-sessions#attach-to-process).
As expressões que você avalia enquanto o programa está em pausa abrem ali mesmo de qualquer forma.

## Comandos e menus

Toda ação do depurador é um comando, então está na paleta e pode receber uma
tecla em Configurações → Mapas de teclas.

Quando um arquivo não pode ser depurado porque o depurador dele não está instalado, e o
Editora pode instalá-lo, o arquivo mostra um banner com um botão **Instalar**.
**Depurar: Mostrar log do adaptador de depuração** (`debug.showAdapterLog`) abre o que o
depurador da última sessão escreveu na saída de erro; quando uma sessão termina
porque o depurador dela saiu, a mensagem indica o depurador e acrescenta as últimas
linhas dele.

O menu **Executar** deixa acinzentado o que a janela não pode usar, e diz por quê quando você aponta
para a linha:

- Uma linha que serve só a algumas linguagens as indica: **Depurar classe principal (Java)…**,
  **Anexar a um Delve remoto (Go)…**, **Escutar o Xdebug (PHP)**, **Depurar no
  navegador (JavaScript)…**, **Alternar ponto de interrupção de método (Java)**. Ela fica acinzentada
  enquanto um arquivo de outra linguagem, ou uma sessão de outro depurador, está em
  primeiro plano. Sem arquivo depurável e sem sessão, as linhas de início ficam acesas.
- As linhas de pontos de interrupção ficam acinzentadas em um arquivo em que o depurador não consegue parar.
- Enquanto uma sessão roda, as linhas que o depurador dela não oferece ficam acinzentadas: Entrar
  de forma seletiva, os passos por instrução, Reiniciar frame, Desmontagem, Memória, Fontes
  carregadas, Módulos e logpoints, dependendo do depurador.

| Ação | Comando | Tecla do Emacs | Outros mapas de teclas |
| --- | --- | --- | --- |
| Iniciar / continuar | `debug.start` | `C-c C-d d` | CUA, Sublime Text, VS Code: F5; IntelliJ: Shift+F9 |
| Continuar | `debug.continue` | `C-c C-d c` | IntelliJ: F9 |
| Pausar | `debug.pause` | `C-c C-d p` | CUA, VS Code: F6 |
| Parar | `debug.stop` | `C-c C-d k` | CUA, Sublime Text, VS Code: Shift+F5; IntelliJ: Ctrl+F2 |
| Parar todas as sessões ([Várias sessões](/docs/debugging-sessions#several-sessions)) | `debug.stopAll` | (paleta) | — |
| Reiniciar | `debug.restart` | `C-c C-d r` | CUA, Sublime Text, VS Code: Ctrl+Shift+F5; IntelliJ: Ctrl+F5 |
| Passar por cima | `debug.stepOver` | `C-c C-d n` | CUA, Sublime Text, VS Code: F10; IntelliJ: F8 |
| Entrar | `debug.stepInto` | `C-c C-d i` | VS Code: F11; CUA, Sublime Text: F11 em pausa (tela cheia nos outros casos); IntelliJ: F7 |
| Sair | `debug.stepOut` | `C-c C-d o` | CUA, Sublime Text, VS Code: Shift+F11; IntelliJ: Shift+F8 |
| Passar por cima de / entrar em uma instrução de máquina ([Desmontagem](/docs/debugging-threads#disassembly-and-memory)) | `debug.stepOverInstruction`, `debug.stepIntoInstruction` | (paleta) | — |
| Executar até o cursor | `debug.runToCursor` | `C-c C-d u` | IntelliJ: Alt+F9 |
| Executar até o cursor passando por todos os pontos de interrupção | `debug.forceRunToCursor` | `C-c C-d S-u` | IntelliJ: Ctrl+Alt+F9 |
| Saltar para a linha | `debug.jumpToLine` | `C-c C-d j` | — |
| Fazer Entrar passar por cima do código de um quadro ([Não entrar](/docs/debugging-values#dont-step-into)) | `debug.dontStepIntoFrame` | (paleta) | — |
| [Passo atrás ou continuar para trás](/docs/debugging-values#stepping-backward) | `debug.stepBack`, `debug.reverseContinue` | (paleta) | — |
| Fazer o GDB gravar o programa ([Gravar a execução](/docs/debugging-values#stepping-backward)) | `debug.toggleRecording` | (paleta) | — |
| Alternar ponto de interrupção | `debug.toggleBreakpoint` | `C-c C-b` | CUA, Sublime Text, VS Code: F9; IntelliJ: Ctrl+F8 |
| Alternar ponto de interrupção temporário | `debug.toggleTemporaryBreakpoint` | `C-c C-d 1` | IntelliJ: Ctrl+Alt+Shift+F8 |
| Alternar [ponto de interrupção de registro](/docs/debugging-breakpoints#recording-breakpoints) | `debug.toggleRecordingBreakpoint` | (paleta) | — |
| Alternar ponto de interrupção de método (Java) | `debug.toggleMethodBreakpoint` | `C-c C-d S-m` | — |
| Alternar ponto de vigilância de campo (Java) | `debug.toggleFieldWatchpoint` | `C-c C-d S-w` | — |
| Alternar [ponto de interrupção na lambda](/docs/debugging-breakpoints#lambda-breakpoints) (Java, JavaScript, TypeScript) | `debug.toggleLambdaBreakpoint` | `C-c C-d S-l` | CUA, Sublime Text, VS Code: Shift+F9 |
| Alternar [ponto de interrupção em linha](/docs/debugging-breakpoints#inline-breakpoints) (JavaScript, TypeScript, Java) | `debug.toggleInlineBreakpoint` | (paleta) | — |
| Editar ponto de interrupção | `debug.editBreakpoint` | `C-c C-d e` | — |
| Adicionar um [logpoint](/docs/debugging-breakpoints#logpoints) | `debug.addLogpoint` | `C-c C-d g` | — |
| Adicionar um [ponto de interrupção acionado](/docs/debugging-breakpoints#triggered-breakpoints) que espera por outro | `debug.addTriggeredBreakpoint` | (paleta) | — |
| Colocar o ponto de interrupção da linha do cursor em um [grupo](/docs/debugging-breakpoints#breakpoint-groups) | `debug.moveBreakpointToGroup` | (paleta) | — |
| Ativar ou desativar os pontos de interrupção de um grupo | `debug.toggleBreakpointGroup` | (paleta) | — |
| [Exportar ou importar pontos de interrupção](/docs/debugging-breakpoints#exporting-and-importing-breakpoints) | `debug.exportBreakpoints`, `debug.importBreakpoints` | (paleta) | — |
| Escolher os pontos de interrupção de exceções | `debug.toggleExceptionBreakpoints` | (paleta) | — |
| Dar a um filtro de exceções uma [condição que o depurador verifica](/docs/debugging-breakpoints#exception-filter-conditions) | `debug.exceptionFilterCondition` | (paleta) | — |
| Parar em uma exceção [de um tipo que você indica](/docs/debugging-breakpoints#exception-breakpoints-by-type) | `debug.addExceptionBreakpoint` | (paleta) | — |
| Mostrar o [cartão de exceção](/docs/debugging-breakpoints#exception-card) de novo | `debug.showException` | (paleta) | — |
| Depurar o arquivo atual sozinho, como faz **Depurar arquivo** | `debug.debugFile` | (paleta) | — |
| Depurar uma classe principal do projeto | `debug.mainClass` | (paleta) | — |
| Depurar a classe principal em que o cursor está | `debug.mainClassAtCaret` | (paleta) | — |
| Depurar uma configuração de execução salva | `debug.config` | (paleta) | — |
| Iniciar uma [configuração do launch.json](/docs/debugging-sessions#launchjson-configurations) | `debug.startConfiguration` | (paleta) | — |
| Iniciar um [composto](/docs/debugging-sessions#compounds) | `debug.startCompound` | (paleta) | — |
| Criar ou alterar os compostos do projeto | `debug.editCompounds` | (paleta) | — |
| Abrir o [`debug-adapters.json`](/docs/debugging-adapters#debug-adapters-of-your-own) | `debug.editCustomAdapters` | (paleta) | — |
| Depurar via ferramenta de compilação | `debug.viaBuild` | (paleta) | — |
| Anexar a uma JVM ou a um Node.js em execução | `debug.attach` | `C-c C-d a` | — |
| Anexar a um programa nesta máquina ([Anexar a um processo](/docs/debugging-sessions#attach-to-process)) | `debug.attachToProcess` | (paleta) | — |
| Anexar a um programa sob gdbserver em outro lugar ([Anexar a um programa remoto](/docs/debugging-sessions#attach-to-a-remote-program)) | `debug.attachRemote` | (paleta) | — |
| Anexar a um programa Go sob um Delve headless ([Anexar a um Delve remoto](/docs/debugging-sessions#attach-to-a-remote-go-program)) | `debug.attachRemoteGo` | (paleta) | — |
| Anexar de novo ao último endereço | `debug.reattach` | `C-c C-d S-a` | — |
| Abrir um [core dump](/docs/debugging-sessions#opening-a-core-dump) | `debug.openCoreDump` | (paleta) | — |
| [Escutar o Xdebug](/docs/php#debugging) | `debug.listenXdebug` | (paleta) | — |
| Abrir a [janela Avaliar](/docs/debugging-values#the-evaluate-window) | `debug.evaluate` | `C-c C-d x` | IntelliJ: Alt+F8 |
| Ir para o [campo de avaliação](/docs/debugging-values#the-evaluate-field-in-variables) em Variáveis | `debug.focusEvaluate` | (paleta) | — |
| Fixar um valor na linha do cursor ([valores fixados](/docs/debugging-values#pinned-values)) | `debug.pinValue` | (paleta) | — |
| Retirar os valores fixados na linha do cursor | `debug.unpinLine` | (paleta) | — |
| Mostrar números em hexadecimal | `debug.toggleHex` | (paleta) | — |
| Mostrar um número em outra base ([Mostrar valor como](/docs/debugging-values#show-value-as)) | `debug.showSelectedAsHex`, `debug.showSelectedAsDecimal`, `debug.showSelectedAsBinary`, `debug.showSelectedAsOctal`, `debug.showSelectedAsCharacter`, `debug.showSelectedAsDefault` | (paleta) | — |
| Mostrar valores sem os seus [renderizadores de tipos](/docs/debugging-values#type-renderers) | `debug.muteRenderers` | (paleta) | — |
| Mostrar todas as threads ([visualização Threads](/docs/debugging-threads#threads-view)) | `debug.threads` | (paleta) | — |
| Ocultar ou listar as goroutines do runtime Go, ou filtrá-las ([Goroutines](/docs/go#goroutines)) | `debug.toggleRuntimeGoroutines`, `debug.filterGoroutines` | (paleta) | — |
| Fazer um [despejo de threads](/docs/debugging-threads#thread-dump) | `debug.threadDump` | (paleta) | — |
| Desenhar a pilha de todas as threads como uma só árvore ([Pilhas em paralelo](/docs/debugging-threads#parallel-stacks)) | `debug.parallelStacks` | (paleta) | — |
| Voltar ou avançar pelas paradas anteriores ([Histórico de depuração](/docs/debugging-threads#debug-history)) | `debug.historyBack`, `debug.historyForward` | (paleta) | — |
| Listar as paradas da sessão | `debug.showHistory` | (paleta) | — |
| Mostrar a [visualização Desmontagem ou Memória](/docs/debugging-threads#disassembly-and-memory) | `debug.showDisassembly`, `debug.showMemory` | (paleta) | — |
| Listar as [fontes ou módulos carregados](/docs/debugging-threads#loaded-sources-and-modules) do programa | `debug.loadedSources`, `debug.modules` | (paleta) | — |
| Ativar ou desativar o depurador de qualquer linguagem, menos o do Java e o do Firefox | `debug.toggleAdapter` | (paleta) | — |
| Definir o caminho de um adaptador | `debug.setAdapterPath` | (paleta) | — |
| Alterar uma configuração de **Configurações → Depuração** | `debug.changeSetting` | (paleta) | — |

A coluna **Tecla do Emacs** é o mapa de teclas Emacs padrão; **Outros mapas de teclas** dá
os atalhos que os mapas de teclas CUA, Sublime Text, VS Code e IntelliJ IDEA definem (— onde
nenhum define). No macOS eles usam quase sempre ⌘ no lugar de Ctrl; a
[referência de atalhos](/keybindings) lista todos os mapas de teclas, e
[Teclas do depurador](/docs/keymaps#debugger-keys) os compara.

Os comandos de passo também são
botões na janela Depurar, e a maioria das ações do depurador está no menu **Executar**.
O nível superior dele tem Iniciar / Continuar, Depurar classe principal, Anexar, Parar, Parar todas as sessões
e Reiniciar. O resto fica em quatro submenus:

- **Iniciar e anexar**: Executar e Depurar a configuração selecionada (`run.selectedConfig`, `debug.selectedConfig`), Iniciar
  configuração, Iniciar composto, Editar compostos, Anexar a um processo, Anexar a um
  programa remoto, Anexar a um Delve remoto, Anexar novamente, Abrir core dump, Escutar o
  Xdebug, Depurar no navegador e Anexar ao navegador.
- **Passo a passo**: Pausar, avançar por linha ou por instrução, Entrar de forma seletiva
  ([Java](/docs/java#stepping-through-java-code)), Executar até o cursor, Forçar execução até o
  cursor, Reiniciar frame, Não entrar aqui, e Gravar a execução, Passo atrás
  e Continuar para trás.
- **Pontos de interrupção**: Alternar ponto de interrupção e os outros tipos de ponto de interrupção (com
  logpoints e pontos de interrupção acionados), Editar ponto de interrupção, a lista de pontos de interrupção,
  grupos, exportação e importação, Silenciar pontos de interrupção, os pontos de interrupção de exceções e
  Adicionar ponto de interrupção de exceção.
- **Depurador**: Aplicar alterações de código, avaliação, inspeções, valores fixados,
  valores hexadecimais, Silenciar os renderizadores de tipos, Mostrar exceção, Histórico de depuração, a
  visualização Threads, Despejo de threads, Pilhas em paralelo, as visualizações Fontes carregadas, Módulos,
  Desmontagem e Memória, e Editar os adaptadores de depuração.

## Mais sobre depuração

O resto do depurador tem páginas próprias:

- [Sessões de depuração e anexação](/docs/debugging-sessions): várias sessões ao mesmo tempo, configurações do launch.json, compostos, anexação a um programa em execução ou remoto, e abertura de um core dump.
- [Pontos de interrupção](/docs/debugging-breakpoints): pontos de interrupção de linha, condicionais, logpoints, temporários, acionados, de lambda, em linha, de método, de campo e de exceção, e como gerenciá-los, agrupá-los e compartilhá-los.
- [Passo a passo e inspeção de valores](/docs/debugging-values): avançar passo a passo, executar até o cursor e voltar passos; a árvore Variáveis, as inspeções, a avaliação de expressões e as formas de ver um valor.
- [Threads, histórico e memória](/docs/debugging-threads): Histórico de depuração, a visualização Threads, despejos de threads, Pilhas em paralelo, desmontagem e memória, fontes carregadas e código sem arquivo.
- [Adaptadores de depuração e depuração remota](/docs/debugging-adapters): instalar o adaptador de depuração de cada linguagem, adicionar um depurador próprio, e depurar em um host remoto, em um contêiner ou no WSL.

## Páginas relacionadas

Para enviar requisições HTTP a partir de arquivos `.http`, veja o
[Cliente HTTP](/docs/http-client). Para tarefas de Maven, Gradle, npm, Cargo, Go, sbt,
Mill, Scala CLI, Clojure CLI, Leiningen e Babashka, veja
[Ferramentas de compilação](/docs/build-tools). O primeiro build em uma pasta, com wrapper ou
não, pede que você [confie na pasta](/docs/trusted-folders) antes,
porque o build executa código que o repositório fornece; só os builds Go não
perguntam, já que `go build` nunca executa o código de um módulo.

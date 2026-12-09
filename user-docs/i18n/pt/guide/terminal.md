---
title: Terminal
description: "Shells nesta máquina, em um host remoto, em um contêiner ou no WSL, com integração com o shell, pesquisa no histórico, links clicáveis e programas executados ou depurados em uma aba."
source: 05085f5a6a11
---

A janela de ferramentas **Terminal** executa shells dentro do Editora, um por aba, na
parte inferior da janela: no seu computador, ou onde os comandos de um projeto são executados,
em um [host remoto](#terminals-on-a-host-in-a-container-or-in-wsl), em um contêiner de desenvolvimento
ou em uma distribuição do WSL. Um terminal focado fica com o teclado, então
Ctrl+C, Escape e os atalhos do seu próprio shell funcionam como em qualquer terminal.
As cores dele seguem o tema do editor, a menos que você
[escolha um tema de terminal](#colors-and-font), a fonte é a do editor, e um
Ctrl+clique (⌘-clique no macOS) em um nome de arquivo na saída abre esse arquivo no
editor.

## Abrir um terminal

**Janela de ferramentas: Terminal** (`tool.terminal`) mostra a janela de ferramentas e inicia um
shell se nenhum estiver em execução. Quando o Terminal está aberto mas o teclado está
em outro lugar, o comando leva o teclado para o terminal; execute-o de dentro do
terminal para ocultar a janela. Os shells de um Terminal oculto continuam em execução, e a
próxima alternância os traz de volta. O menu Janela tem **Terminal** e **Novo
terminal**, e o menu Arquivo tem **Abrir terminal aqui**.

![A janela de ferramentas Terminal abaixo do editor, executando git status --short e git log --oneline na pasta do projeto](/screenshots/docs/terminal.png "A janela de ferramentas Terminal, iniciada na pasta do projeto.")

| Ação | Comando | Emacs | IntelliJ IDEA | VS Code, CUA, Sublime Text |
| --- | --- | --- | --- | --- |
| Mostrar, focar ou ocultar o Terminal | `tool.terminal` | `M-0` | Alt+F12 (⌥F12 no macOS) | Ctrl+\` |
| Abrir outro terminal | `terminal.new` | (paleta) | (paleta) | Ctrl+Shift+\` |
| Voltar ao editor, deixando o Terminal aberto | `terminal.focusEditor` | Shift+Escape | Shift+Escape | Shift+Escape |
| Fechar o terminal selecionado | `terminal.close` | (paleta) | (paleta) | (paleta) |
| Localizar no terminal selecionado | `terminal.find` | (paleta) | (paleta) | (paleta) |
| Aba de terminal seguinte ou anterior | `terminal.next`, `terminal.previous` | (paleta) | (paleta) | (paleta) |
| Renomear a aba selecionada | `terminal.rename` | (paleta) | (paleta) | (paleta) |
| Mover a aba selecionada para a esquerda ou para a direita | `terminal.moveTabLeft`, `terminal.moveTabRight` | (paleta) | (paleta) | (paleta) |

Ctrl+\` é a tecla Control também no macOS, como no VS Code. Execute os comandos
marcados com (paleta) pela paleta de comandos, que também funciona de dentro de um
terminal (veja [Teclas](#keys)). Dentro de um terminal, Localizar, trocar de aba e
mover abas também têm teclas próprias, as mesmas em todos os mapas de teclas: veja
[As teclas do próprio terminal](#the-terminals-own-keys). O **+** na ponta direita
da faixa de abas também abre outro terminal.

Um Terminal deixado aberto quando o Editora é encerrado volta a abrir na próxima inicialização, com
um novo shell; ele começa sem tirar o teclado do editor.

## Abas do terminal

Cada aba traz um chip que diz onde o shell dela é executado (**Local**, ou o nome do host,
do contêiner ou da distribuição). O título dela é o título que o shell ou o programa dele
define; senão, enquanto o shell está executando algo, o nome desse programa
(`vim`, `npm`, `ssh`); senão, o nome da pasta atual. Apontar para a aba
mostra a pasta completa. Abas com o mesmo título são numeradas: `project`,
`project (2)`. O nome do programa é lido neste computador, então uma aba em um host,
em um contêiner ou no WSL mostra a pasta dela no lugar.

O menu de contexto de uma aba tem **Renomear aba…**, **Novo terminal**, **Fechar**,
**Fechar outras abas**, **Fechar abas à direita**, **Mover aba para a esquerda**,
**Mover aba para a direita** e [**Mover para o editor**](#a-terminal-in-an-editor-tab).
**Terminal: fechar os outros terminais** (`terminal.closeOthers`) e **Terminal:
fechar os terminais à direita** (`terminal.closeRight`) fazem o mesmo pela
paleta. Uma aba renomeada mantém o nome, seja o que for que o shell defina;
renomeá-la com um nome vazio devolve a ela o título do shell. Arraste uma aba pelo
cabeçalho para movê-la.

Quando um programa toca a campainha em uma aba que você não está vendo, a aba fica marcada até
você olhar para ela. Uma [notificação](#notifications-and-the-clipboard) de um
programa também a marca, na cor de destaque.

Uma aba fecha quando você clica no **✕** dela, executa **Terminal: fechar terminal**, ou quando o
shell termina (`exit`, ou Ctrl+D em um prompt vazio). Quando o último shell termina
ou a aba dele fecha, a janela de ferramentas Terminal se oculta e o editor fica com o
teclado de novo. Fechar a janela encerra os shells dela. Fechar uma aba, uma janela ou
o Editora enquanto um shell está executando um programa
[pergunta antes](#closing-a-busy-terminal).

## Um terminal em uma aba do editor

**Mover para o editor**, no menu de contexto de uma aba do terminal, no menu Janela
ou como **Terminal: mover para o editor** (`terminal.moveToEditor`), mostra o
terminal selecionado como uma aba do editor, ao lado dos seus arquivos, como faz o terminal
do IntelliJ. O shell continua em execução e mantém o que imprimiu. Sem nenhum terminal aberto,
Mover para o editor abre um novo no editor.

O menu de contexto da aba do editor a renomeia, a fecha ou a devolve com
**Mover para a janela Terminal** (`terminal.moveToToolWindow`), que abre o
Terminal com ela selecionada. Fechá-la pergunta antes quando o shell está executando
algo, como na janela de ferramentas, e fechar a janela a lista junto com as
outras.

## Abrir terminal aqui

**Abrir terminal aqui** abre uma nova aba de terminal em uma pasta específica. Ele está no
menu de contexto de uma aba, no menu de contexto da árvore do projeto, no menu da
barra de navegação (breadcrumb) e no menu Arquivo, e é o comando **Arquivo: Abrir terminal
aqui** (`file.openTerminal`), que usa a pasta do arquivo ativo. Em uma
pasta da árvore do projeto ele usa essa pasta; em um arquivo, a pasta do arquivo.
Se a janela de ferramentas Terminal ainda não tinha shell, ela abre só com essa aba, e não
com um segundo shell na pasta do projeto ao lado.

Para usar o aplicativo de terminal do seu sistema, ative **Configurações → Terminal →
“Abrir terminal aqui” usa o terminal do sistema**. Abrir terminal aqui passa então a iniciar
o aplicativo de terminal do seu sistema, e a janela de ferramentas Terminal não é afetada.

Em um arquivo ou pasta de um [projeto remoto](/docs/remote), Abrir terminal aqui
abre um terminal nesse host, nessa pasta, seja qual for a configuração do terminal
do sistema. No [modo de interface simples](/docs/workspace-layout#focus-modes), os menus de contexto
reduzidos não o incluem; o comando continua funcionando.

Para uma [implantação](/docs/deployments), **Executar → Implantação → Abrir terminal na
implantação** (`deploy.terminal`) abre uma aba no host, na pasta da
implantação.

## Onde um shell começa

Um novo shell iniciado pela janela de ferramentas Terminal, e não por Abrir
terminal aqui, começa no primeiro destes que se aplicar:

1. A pasta do projeto: neste computador, ou no host dele, para um
   [projeto remoto](/docs/remote).
2. A pasta do arquivo ativo, quando é um arquivo neste computador.
3. A sua pasta pessoal.

Neste computador, o shell é o que **Configurações → Terminal → Shell** indica,
ou então o seu:

- **macOS e Linux:** o seu shell de login (`$SHELL`), iniciado como shell de login
  para que leia o seu perfil. Sem `$SHELL`, é o zsh no macOS e o bash no
  Linux, senão o `sh`.
- **Windows:** o PowerShell 7 (`pwsh`) quando está instalado, senão o Windows
  PowerShell, senão o prompt de comando (`%COMSPEC%`, `cmd.exe`).

A configuração aceita um caminho ou um programa do seu `PATH`, seguido de quaisquer
argumentos, como `/bin/bash --norc` ou `pwsh -NoLogo`. Um shell indicado sem
argumentos começa como shell de login (no Windows, só o bash e o zsh). Quando
o shell indicado não pode ser encontrado nem executado, o terminal inicia o seu próprio shell
no lugar e a barra de status diz por quê.

O shell é executado com os mesmos acréscimos ao `PATH` dos programas que o Editora executa, e
com `TERM=xterm-256color`, `COLORTERM=truecolor`, `TERM_PROGRAM=Editora` e
`TERM_PROGRAM_VERSION` definidos.

## Terminais em um host, em um contêiner ou no WSL

Uma pasta cujos comandos são executados em outro lugar também tem o terminal lá: o
terminal de um projeto remoto é um shell no host SSH dele, e uma pasta cujas ferramentas
rodam em um [contêiner de desenvolvimento](/docs/remote#tools-in-a-container) ou em uma
[distribuição do WSL](/docs/remote#tools-in-wsl-windows) ganha um shell lá dentro.
O chip da aba indica o host, o contêiner ou a distribuição, para que você saiba em um
relance onde um comando será executado. Tudo isso faz parte de [Arquivos remotos (SFTP)](/docs/remote),
que está em Beta.

- **É um terminal de verdade.** O vim, o htop, o less e o redimensionamento funcionam, como no `ssh`.
- **É o shell de login da conta lá**: `$SHELL`, senão bash, senão sh.
  Configurações → Terminal → Shell indica um programa deste computador, por isso nunca é
  enviado a um host.
- **Só em lugares permitidos.** Um terminal executa comandos lá, então ele só abre
  onde o Editora pode executar comandos: um host que você
  [permitiu](/docs/remote#allowing-a-host-to-run-commands), ou um
  [contêiner](/docs/remote#allowing-a-container) ou uma
  [distribuição](/docs/remote#allowing-a-distribution) permitidos. É a mesma permissão
  que Executar, o Git e os servidores de linguagem usam.
- **Ele abre sem travar a janela.** A aba mostra *Conectando a …*
  até o shell estar pronto.
- **Cada terminal em um host SSH usa um dos canais da conexão para
  programas de longa duração**, como faz uma execução ou um servidor de linguagem. Quando todos estão
  em uso, abrir outro avisa; feche um terminal ou pare um programa antes.

**Quando a conexão cai**, o host encerra o shell e os programas em primeiro
plano dele, como faz quando uma sessão `ssh` cai. Os programas iniciados com
`nohup` ou dentro do tmux ou do screen sobrevivem. A aba mantém o que imprimiu sob um
banner **Conexão perdida** com **Reconectar**, que inicia um novo shell na
mesma pasta assim que a conexão volta.

Em um contêiner ou no WSL não há conexão a perder: quando o contêiner para,
o shell termina e a aba dele fecha. Fechar um terminal também encerra o shell dentro do
contêiner.

## Integração com o shell

Com o bash ou o zsh, o terminal sabe onde o shell está e onde cada comando
começa e termina. O Editora inicia o shell com um pequeno script próprio que
primeiro executa os seus arquivos de inicialização habituais (`~/.bash_profile`, `~/.zshrc` e o
resto), de modo que o seu prompt, os aliases e o `PATH` ficam como sempre, e nenhum dos seus
arquivos é alterado. Funciona igual em um host, em um contêiner e no WSL,
onde o script fica em `~/.cache/editora`.

O que ela oferece:

- **A aba acompanha a pasta do shell**, em qualquer máquina, e os caminhos relativos
  na saída abrem o arquivo certo (veja
  [Abrir arquivos e links](#open-files-and-links-from-the-output)).
- **Novo terminal aqui**, no menu de contexto do terminal, abre outra aba na
  pasta atual do shell.
- **Saltar entre prompts** com **Ctrl+Shift+Up** e **Ctrl+Shift+Down**
  (**⌘↑** e **⌘↓** no macOS), para rolar de volta até onde cada comando começou.
- **Copiar a saída do último comando**, no menu de contexto, copia o que o último
  comando imprimiu. O item só aparece quando o shell marcou os seus
  prompts.

Ela vem ativada por padrão; desative-a com **Configurações → Terminal → Integração com o
shell**, o que vale a partir do próximo terminal que você abrir. Um terminal
começa sem ela:

- com outros shells, como o fish ou o PowerShell;
- com um bash ou zsh executado no próprio Windows, como o Git Bash (um terminal
  do WSL a tem);
- quando **Configurações → Terminal → Shell** passa argumentos próprios ao shell,
  como `/bin/bash --norc`. Só um shell indicado sozinho, ou apenas com `-l`,
  a recebe.

## Localizar no terminal

**Ctrl+Shift+F** (**⌘F** no macOS), **Terminal: localizar** (`terminal.find`) ou
**Localizar…** no menu de contexto do terminal abre uma barra de pesquisa sobre o
terminal. Cada ocorrência no histórico e na tela é realçada, e
a atual começa na ocorrência mais recente:

- **Enter** vai para a próxima ocorrência acima, em direção à saída mais antiga, e **Shift+Enter**
  para baixo. As duas dão a volta.
- **Aa** diferencia maiúsculas e minúsculas.
- **Escape** fecha a barra e devolve o teclado ao shell.

A barra conta as ocorrências, até 1.000; acima disso ela mostra *1000+* e mantém
as mais novas. As ocorrências ficam sobre o seu texto enquanto mais saída vai chegando. O texto
selecionado em uma linha, quando há algum, é o que a barra usa para começar.

![A janela de ferramentas Terminal depois de git log --oneline, com a barra de pesquisa aberta sobre ela: map digitado, cada ocorrência realçada nos assuntos dos commits, 4 de 4, uma alternância Aa, setas para cima e para baixo e um botão de fechar](/screenshots/docs/terminal-find.png "Localizar no terminal realça cada ocorrência no histórico e as conta.")

## Teclas

Enquanto um terminal tem o foco, as teclas vão para o shell, não para o Editora:

- **Ctrl+C** interrompe o programa em execução, **Ctrl+W** apaga uma palavra e
  **Ctrl+R** pesquisa no histórico do shell.
- **Escape** chega ao vim, ao less e a outros programas de tela cheia. **Shift+Escape**
  (`terminal.focusEditor`) é a forma de voltar ao editor sem fechar
  o Terminal.
- As sequências de teclas pertencem ao shell: no mapa de teclas Emacs, `C-x` e as
  sequências `M-g …` dentro do terminal são do Emacs ou do readline, não do
  Editora.

Só alguns comandos ainda chegam ao Editora a partir de um terminal. Por padrão, são:

- as alternâncias de janelas de ferramentas (`tool.*`), para que você possa abrir a árvore do projeto ou ocultar
  o Terminal sem sair dele;
- a paleta de comandos (`palette.show`);
- Pesquisar em todos os lugares (`search.everywhere`);
- os comandos do terminal (`terminal.*`).

Mesmo esses só chegam ao Editora em uma tecla que não tem uso para um shell, como uma
combinação com Ctrl+Shift ou Alt+Shift, Ctrl+\` ou Alt+F12. Uma tecla que um shell usa vai para
o shell, seja o que for que o mapa de teclas atribua a ela: um Ctrl+letra simples, Ctrl+dígito,
Alt+letra ou Alt+dígito, e qualquer tecla sem Ctrl ou Alt, incluindo as teclas F. Por isso
o Ctrl+K do IntelliJ, o Ctrl+B e o F1 do VS Code, as janelas de ferramentas em `M-1` … `M-9`
do mapa de teclas Emacs e em Alt+1 … Alt+9 do IntelliJ vão para o shell. Um comando só passa
quando o atalho dele é uma única combinação.

Dos comandos da lista, dois tipos passam com qualquer tecla:

- os comandos do próprio Terminal (`tool.terminal` e `terminal.*`), para que sempre
  haja uma saída: `M-0` no mapa de teclas Emacs e Shift+Escape em todos os
  mapas de teclas funcionam de dentro de um terminal;
- o `M-x` do mapa de teclas Emacs, que abre a paleta de comandos a partir de um terminal.

No macOS, todo atalho com ⌘ também chega ao Editora, esteja na lista ou não, já que um shell
não tem uso para o ⌘. As teclas ⌘ do próprio terminal, abaixo, ficam com o terminal.

Altere a lista em **Configurações → Terminal → Comandos que chegam ao Editora**:
entradas separadas por vírgulas, em que uma entrada é um id de comando, ou termina em `.*`
para abranger todos os comandos que começam com ela. Uma entrada também pode ser uma tecla,
escrita como os mapas de teclas do Editora a escrevem, como `M-1`: essa tecla passa então a chegar ao
Editora, seja qual for o comando atribuído a ela. Todas as outras teclas ficam com o shell.
As alterações valem para os terminais abertos.

### As teclas do próprio terminal

Estas pertencem ao próprio terminal, em todos os mapas de teclas, e não chegam nem ao
shell nem ao mapa de teclas do Editora:

| Ação | Linux e Windows | macOS |
| --- | --- | --- |
| Copiar a seleção | Ctrl+Shift+C, Ctrl+Insert | ⌘C |
| Colar | Ctrl+Shift+V, Shift+Insert | ⌘V |
| [Localizar](#find-in-the-terminal) | Ctrl+Shift+F | ⌘F |
| [Saltar para o prompt anterior ou seguinte](#shell-integration) | Ctrl+Shift+Up, Ctrl+Shift+Down | ⌘↑, ⌘↓ |
| Aba de terminal seguinte ou anterior | Ctrl+PageDown, Ctrl+PageUp | Ctrl+PageDown, Ctrl+PageUp |
| Mover a aba selecionada para a direita ou para a esquerda | Ctrl+Shift+PageDown, Ctrl+Shift+PageUp | Ctrl+Shift+PageDown, Ctrl+Shift+PageUp |
| Rolar o histórico uma página para cima ou para baixo | Shift+PageUp, Shift+PageDown | Shift+PageUp, Shift+PageDown |
| Rolar até o topo do histórico, ou de volta ao prompt | Shift+Home, Shift+End | Shift+Home, Shift+End |

As teclas de histórico rolam o histórico do terminal. Em um programa de tela cheia
como o vim ou o less, que não tem histórico, elas vão para o programa.

### Programas que pedem mais teclas

Normalmente um terminal não consegue distinguir algumas teclas: Ctrl+I é Tab, Ctrl+M é Enter,
e Escape é o início de toda tecla com Alt. Programas que conhecem o **protocolo de teclado
do kitty**, como o Neovim, o Helix, o fish e o nushell, pedem ao terminal
teclas sem ambiguidade, e o terminal do Editora as fornece: Escape sozinho,
Ctrl+I separado de Tab, Shift+Enter como tecla própria e, quando o programa
pede, repetições e liberações de teclas. Não é preciso ativar nada. Um programa que
não pede, e o seu shell no prompt, recebem as teclas habituais do terminal, e o pedido de um
programa de tela cheia termina com ele.

### Alt e Option

No Linux e no Windows, Alt é a tecla Meta do shell: Alt+B e Alt+F movem por
palavras no readline, como `M-b` e `M-f`. No macOS, Option digita os caracteres
que o seu layout de teclado coloca nela, como @ [ ] { } em muitos layouts. Ative
**Configurações → Terminal → Tecla Option como Meta (macOS)** para fazer de Option a
tecla Meta do shell.

### Copiar e colar

Copiar e Colar do próprio terminal são **Ctrl+Shift+C** e **Ctrl+Shift+V**
(**⌘C** e **⌘V** no macOS), e **Ctrl+Insert** e **Shift+Insert**, como em
outros terminais. Ctrl+C e Ctrl+V simples pertencem ao shell. Em um programa que
lê o mouse, como o htop, o vim ou o tmux, segure **Shift** para selecionar texto
em vez de clicar no programa.

Selecionar texto:

- **Arraste** para selecionar. A seleção termina na borda entre caracteres
  mais próxima do ponteiro, e o que fica realçado é exatamente o que é copiado.
- **Clique duplo** seleciona uma palavra e **clique triplo** uma linha.
- **Arraste para além do topo ou da base** do terminal para rolar o histórico enquanto
  seleciona; quanto mais longe estiver o ponteiro, mais rápido ele rola.
- **Alt+arrastar** (**Option+arrastar** no macOS) seleciona um bloco de colunas, como
  uma coluna de `ls -l`; ele é copiado com uma linha por linha da tela. Onde o seu ambiente de desktop
  move janelas com Alt+arrastar, como fazem o GNOME e o KDE, use **Ctrl+Alt+arrastar**.
- Digitar não apaga a seleção, então você pode digitar um comando sob uma
  seleção da saída acima dele. A seleção some quando o texto sob ela é
  redesenhado, e fica sobre o seu texto quando você redimensiona o terminal.
- **Configurações → Terminal → Copiar ao selecionar** copia uma seleção para a área de transferência
  assim que você a faz.

No Linux, uma seleção também é a *seleção primária* que outros aplicativos Linux colam
com o botão do meio do mouse, e um **clique do meio** no terminal cola a
seleção primária. Isso usa `wl-copy` e `wl-paste` no Wayland, ou `xclip` ou
`xsel` no X11; sem eles, e no macOS e no Windows, um clique do meio cola
a área de transferência.

O menu de contexto do terminal tem Copiar, Colar, Selecionar tudo, Copiar a saída do último comando,
Limpar o histórico, Novo terminal aqui e Localizar…, e, em um link, Abrir
ligação e Copiar endereço da ligação (veja
[Abrir arquivos e links](#open-files-and-links-from-the-output)). Limpar
o histórico descarta o histórico e mantém o que está na tela.

Colar insere texto, nunca teclas: os caracteres de controle da área de transferência são
descartados, então uma colagem não pode executar um comando sozinha nem encerrar antes da hora o
bracketed paste do bash. Colar várias linhas em um programa que executaria cada linha assim
que ela chega, como o `sh`, um REPL ou um shell remoto mais antigo, pergunta antes, com
**Cancelar** como padrão. O bash e o zsh marcam uma colagem e nunca perguntam. **Não perguntar
novamente** na pergunta desativa **Configurações → Terminal → Confirmar ao colar várias linhas**.

## Abrir arquivos e links da saída

Segure **Ctrl** (**⌘** no macOS) e aponte para um nome de arquivo, um caminho ou uma URL na
saída do terminal: ele fica sublinhado quando pode ser aberto. Clique para abri-lo:

- **Um arquivo** abre no editor. Uma posição depois dele, como compiladores, executores
  de testes e stack traces a imprimem (`src/Main.java:42` ou
  `src/Main.java:42:7`), coloca o cursor nessa linha e coluna.
- **Uma pasta** é revelada na árvore do projeto.
- **Uma URL** (`http`, `https`, `ftp`, `ftps` ou `mailto`) abre no seu navegador
  ou aplicativo de e-mail. Uma URL `file://` é tratada como o caminho que indica, incluindo uma
  que indica este computador, como o `ls --hyperlink` as escreve.

Um caminho relativo é lido em relação à pasta atual do shell, então um nome simples do
`ls` ou um caminho do `grep -n` funciona como foi impresso. Em um host, é um caminho no
host, e o arquivo abre de lá. Só um caminho que existe é
sublinhado, então palavras comuns nunca viram links. Em um link, o menu de contexto
do terminal tem **Abrir ligação**, que faz o mesmo que o clique, e
**Copiar endereço da ligação**.

**Os hiperlinks que os programas imprimem** funcionam da mesma forma. Ferramentas como
`ls --hyperlink`, gcc e git podem marcar um texto como link para um endereço da
escolha delas (hiperlinks OSC 8); Ctrl+clique abre esse endereço. Quando o texto
não é o próprio endereço, apontar para ele com Ctrl pressionado mostra antes o endereço real.
Só os links `http`, `https`, `ftp`, `mailto` e `file` abrem.

Um clique simples nunca abre um link: ele inicia uma seleção, ou vai para um programa
como o vim ou o tmux que lê o mouse.

## Notificações e a área de transferência

**Notificações.** Um programa pode pedir uma notificação da área de trabalho, como faz um build longo
ou uma execução de testes ao terminar; o Editora entende as duas formas comuns,
OSC 9 e OSC 777. Por exemplo:

```sh
make; printf '\e]777;notify;make;finished\a'
```

A aba da notificação fica marcada se você não estiver vendo, e a notificação
chega à sua área de trabalho, a menos que você esteja olhando para esse terminal na janela
focada. Ela é mostrada com `notify-send` no Linux (ou diretamente pelo serviço de notificações
do ambiente de desktop quando essa ferramenta não está instalada), com a
Central de Notificações no macOS e como um aviso flutuante (toast) no Windows. Um terminal publica
no máximo uma notificação a cada dois segundos; as demais só marcam a aba dele. Desative a
parte da área de trabalho com **Configurações → Terminal → Notificações da área de trabalho**.

**A área de transferência.** Um programa pode colocar texto na sua área de transferência (OSC 52), que é
como o tmux e os editores de terminal copiam por SSH. Um programa nunca pode ler a
área de transferência: um pedido assim fica sem resposta. Desative as gravações com **Configurações →
Terminal → Permitir que programas copiem para a área de transferência**.

## Digitar por uma conexão lenta

Em uma conexão lenta com um host, o que você digita aparece na hora, esmaecido, antes de o
shell devolver o eco, e é substituído pelo eco real quando ele chega. Isso é a
**digitação antecipada**. Ela só começa quando os ecos levam mais de 100 ms, então um shell
neste computador nunca é afetado, e ela fica fora de programas de tela cheia
como o vim. Desative-a com **Configurações → Terminal → Digitação antecipada**.

## Executar e depurar programas em um terminal

Programas que desenham na tela, leem teclas isoladas ou pedem uma senha precisam de
um terminal de verdade, e os consoles Executar e Depurar não são. Para esses:

- A opção **Console:
  Executar em uma aba do Terminal** de uma [configuração de execução](/docs/run-debug#run-configurations) executa o programa dela na janela de ferramentas Terminal. Uma
  etapa anterior à execução continua rodando no console Executar.
- **Executar o programa em uma aba do Terminal**, no cartão **Programas depurados**
  de **Configurações → Depuração**, faz o mesmo para um programa Java, Python ou
  JavaScript que você depura. Ela precisa que **Executar o programa depurado no
  console de depuração (entrada do programa)**, ao lado, também esteja ativada (veja
  [Entrada do programa](/docs/debugging#program-input-in-the-debug-console)). A
  primeira linha do console de depuração indica a aba em que o programa é executado.

O programa é executado onde a configuração ou o arquivo dele é executado: neste computador, no
host do projeto, ou no contêiner ou na distribuição do WSL dele. A aba recebe o nome
da configuração ou do arquivo, e o botão Parar e a faixa da janela de ferramentas Executar
a acompanham. As variáveis de ambiente da configuração têm prioridade sobre as que o
perfil de login define, e uma pasta de trabalho que não existe faz a execução falhar, como
no console.

Quando o programa termina, a aba continua, com o que ele imprimiu e o código de saída no
canto. A próxima execução da mesma configuração ocupa o lugar dessa aba
em vez de abrir outra; uma execução ainda em andamento mantém a sua aba. Fechar a aba
enquanto o programa ainda está em execução pergunta antes.

## Cores e fonte

O terminal recebe as cores do
[tema do editor](/docs/themes-fonts) ativo: a cor de palavras-chave do tema vira o
vermelho do terminal, a cor de números vira o azul, e assim por diante, com as cores de
fundo e de texto do editor atrás e na frente. Trocar de tema muda na hora as cores dos
terminais abertos.

Para dar ao terminal cores próprias, escolha um esquema em **Configurações →
Terminal → Tema**. **Tema do editor**, o padrão, é o comportamento acima. As
outras opções são esquemas de cores de terminal fixos, listados sob os títulos **Claros** e
**Escuros**:

- **Editora Dark** e **Editora Light**: as cores de terminal dos temas principais do editor,
  mantidas seja o que for que o editor mostre
- **Solarized Dark** e **Solarized Light**
- **Dracula**
- **Nord**
- **Gruvbox Dark** e **Gruvbox Light**
- **One Half Dark** e **One Half Light**
- **Tango Dark** e **Tango Light**
- **Campbell**, o padrão do Windows Terminal

Um esquema usa as dezesseis cores que os seus autores publicam, para que um shell fique igual
a outros terminais com esse esquema. Ele não muda quando você troca de
tema do editor, então um editor claro pode ficar ao lado de um terminal escuro. Escolher um
esquema muda na hora as cores dos terminais abertos. Um texto apagado demais contra o fundo
de um esquema é escurecido ou clareado só o suficiente para continuar legível.

A fonte é sempre a do editor. **Configurações → Terminal → Tamanho do texto** define o
tamanho do terminal separadamente; 0 mantém o tamanho do editor. De qualquer forma, o
terminal acompanha o zoom de texto do editor.

Os ícones que ferramentas como `eza`, `lsd` e os prompts powerline imprimem são desenhados com uma
[Nerd Font](https://www.nerdfonts.com): a versão Nerd Font da fonte do editor
quando você a tem instalada, senão a Symbols Nerd Font, que vem com o
Editora, para que os ícones apareçam sem instalar nada. Os ícones dela são desenhados um
pouco mais largos que um caractere, como as versões Nerd Font de fontes de texto os desenham;
os separadores do powerline ficam no tamanho do texto.

## Fechar um terminal ocupado

Fechar um terminal cujo shell está executando um programa, como um build ou um
servidor, pergunta antes e indica o programa. **Cancelar** é o padrão; **Fechar**
encerra o programa junto com o shell. Em um host, em um contêiner ou no WSL, o Editora pergunta
a essa máquina quais programas o shell está executando; quando a máquina não
responde em poucos segundos, a aba fecha sem perguntar. Uma aba que executa um
programa de Executar ou Depurar pergunta da mesma forma enquanto o programa está em execução.

Fechar uma janela, ou encerrar o Editora, pergunta uma vez só por todos os terminais que
estão executando programas, listando cada aba e o que ela executa. Desative as duas perguntas
com **Configurações → Terminal → Perguntar antes de fechar um terminal que está executando
um programa**.

## Configurações

**Configurações → Terminal** (em Linguagens e ferramentas), ou **Terminal: Alterar uma
definição…** (`terminal.changeSetting`) para escolher uma pela paleta:

| Configuração | Padrão | O que faz |
| --- | --- | --- |
| Shell | (em branco) | O shell a iniciar neste computador, com quaisquer argumentos. Em branco usa o seu próprio shell; veja [Onde um shell começa](#where-a-shell-starts). |
| Integração com o shell | Ativada | Inicia o bash e o zsh com a [integração com o shell](#shell-integration) do Editora. |
| Digitação antecipada | Ativada | Mostra o que você digita antes de um shell lento devolver o eco; veja [Digitar por uma conexão lenta](#typing-over-a-slow-connection). |
| “Abrir terminal aqui” usa o terminal do sistema | Desativada | Desativada: [Abrir terminal aqui](#open-terminal-here) abre uma aba na janela de ferramentas Terminal. Ativada: inicia o aplicativo de terminal do seu sistema. |
| Tema | Tema do editor | As cores do terminal. Tema do editor segue o tema do editor; qualquer outra opção é um esquema de cores fixo. Veja [Cores e fonte](#colors-and-font). |
| Tamanho do texto | 0 | O tamanho do texto do terminal, de 6 a 72. 0 usa o tamanho do editor. |
| Cursor | Bloco | Bloco, Sublinhado ou Barra. |
| Piscar com o caractere de campainha | Ativada | Pisca o terminal quando um programa toca a campainha, e marca a aba dele quando ela não está à vista. |
| Linhas de histórico | 5.000 | Linhas de histórico mantidas acima da tela, até 50.000. Cada terminal pode usar cerca de 1 MB a cada 1.000 linhas. |
| Comandos que chegam ao Editora | `tool.*, palette.show, search.everywhere, terminal.*` | Veja [Teclas](#keys). |
| Tecla Option como Meta (macOS) | Desativada | Ativada: Option+tecla é a tecla Meta do shell. Desativada: Option digita os caracteres do seu layout. Veja [Alt e Option](#alt-and-option). |
| Confirmar ao colar várias linhas | Ativada | Pergunta antes de colar várias linhas em um programa que executaria cada uma na hora; veja [Copiar e colar](#copy-and-paste). |
| Copiar ao selecionar | Desativada | Copia uma seleção para a área de transferência assim que ela é feita; veja [Copiar e colar](#copy-and-paste). |
| Permitir que programas copiem para a área de transferência | Ativada | Os programas podem colocar texto na área de transferência (OSC 52); veja [Notificações e a área de transferência](#notifications-and-the-clipboard). |
| Notificações da área de trabalho | Ativada | A notificação de um programa chega à área de trabalho, além de marcar a aba dele; veja [Notificações e a área de transferência](#notifications-and-the-clipboard). |
| Perguntar antes de fechar um terminal que está executando um programa | Ativada | Veja [Fechar um terminal ocupado](#closing-a-busy-terminal). |

O tema, o tamanho do texto, o cursor, a campainha, a digitação antecipada, a lista de comandos, a tecla Option, a
pergunta ao colar, copiar ao selecionar, as opções de área de transferência e de notificações e a
pergunta ao fechar valem para os terminais abertos. O shell, a integração com o
shell e o histórico valem a partir do próximo terminal que você abrir.

## Limitações conhecidas

- **Prompts feitos para terminais escuros são difíceis de ler em temas claros.** Alguns
  temas de prompt, como o *agnoster* do Oh My Bash, desenham o texto na cor
  padrão sobre um segmento preto, o que fica escuro sobre escuro com um tema claro do editor.
  Nenhuma paleta de terminal resolve isso; use um tema de prompt adequado a fundos
  claros, um tema escuro do editor ou um
  [tema de terminal](#colors-and-font) escuro.
- Sem a [integração com o shell](#shell-integration) (outro shell, um bash ou
  zsh no Windows como o Git Bash, uma configuração Shell com argumentos próprios,
  ou a opção desativada), o Editora só lê a pasta atual de um shell no Linux e no macOS.
  No Windows, os títulos das abas então não acompanham a pasta, e só os caminhos absolutos
  e as URLs da saída viram links, não os caminhos relativos. Um terminal em um host
  precisa da integração com o shell para saber a pasta.
- O `/bin/bash` do próprio macOS é a versão 3.2, que não consegue marcar onde começa a saída
  de um comando: Copiar a saída do último comando precisa do zsh ou do bash 4.4 ou mais recente.
- Localizar encontra ocorrências dentro de uma linha da tela. Um texto que quebrou para a linha
  seguinte conta como duas linhas.
- Os shells não sobrevivem ao Editora: um Terminal que volta a abrir na próxima inicialização tem shells
  novos, sem a saída dos antigos.

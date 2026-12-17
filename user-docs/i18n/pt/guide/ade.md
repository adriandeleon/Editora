---
title: ADE (sessões de agente)
description: "Uma segunda janela do Editora construída em torno de sessões de agente: uma lista delas de todos os projetos, cada uma em um worktree do Git próprio, com o plano, o diff, o terminal, os arquivos, os testes e os problemas ao lado da transcrição."
source: f1d5413a2915
---

O **ADE** (ambiente de desenvolvimento agêntico) é um segundo tipo de janela do
Editora, feito para executar agentes de programação. Enquanto a janela do IDE é
construída em torno dos seus arquivos, o ADE é construído em torno de **sessões**. Uma sessão é o nome que o ADE dá
a um chat de agente, como o painel Agente de IA do IDE o chama. O ADE as lista
de todos os seus projetos, mostra a transcrição da sessão aberta no meio
e, ao lado, um painel lateral com o que essa sessão está fazendo: o plano, as
alterações, um terminal na pasta dela, os testes e os problemas.

Ele executa os mesmos agentes que o painel [Agente de IA](/docs/ai#ai-agent), no mesmo
Editora, sobre as mesmas sessões. Ele está em **alfa**: o cabeçalho diz isso, e as partes
listadas em [Ainda não disponível](#not-there-yet) ainda estão por vir.

## Quando usá-lo

| Use o painel Agente de IA em uma janela do IDE quando… | Use o ADE quando… |
| --- | --- |
| você mesmo trabalha no código e pede ajuda ao agente de lado | o agente faz o trabalho e você observa, responde e revisa |
| uma sessão de cada vez basta | várias sessões rodam ao mesmo tempo, em um projeto ou em vários |
| você quer as edições do agente nos seus buffers abertos imediatamente | cada sessão deve trabalhar em um ramo próprio, longe dos seus arquivos |
| você quer avançar passo a passo no depurador você mesmo, ou precisa das ferramentas Spring ou de propostas de edição na sessão | você lê principalmente transcrições, responde a aprovações e mantém ou desfaz blocos |

Você pode usar os dois. Uma sessão iniciada em um aparece no outro, e abrir um arquivo
a partir do ADE leva você a uma janela do IDE.

## Antes de começar

O ADE executa o agente que você configurou para o painel Agente de IA:

1. Ligue a IA e o Agente de IA. Os dois vêm desligados em um Editora novo. Enquanto estão
   desligados, a janela vazia do ADE e o diálogo **Nova sessão** mostram **A IA está desativada
   no Editora** com um botão **Ativar IA**, que liga os dois, como
   **Ativar IA** e **Ativar agente de IA** em **Configurações → IA** fazem (veja
   [Ligar a IA](/docs/ai#turning-it-on)). O agente é um programa no seu
   computador: ele envia os seus prompts, e os arquivos que lê, ao provedor dele
   (a Anthropic, no caso do Claude Code). **Começar** fica desativado até a IA estar ligada. O
   cartão da janela vazia também tem **Deixar os agentes usarem as ferramentas do Editora**,
   marcado: as sessões recebem as ferramentas do próprio Editora (diagnósticos, navegação no código,
   resultados de testes, o navegador) junto com a IA. Só as sessões do ADE podem alcançá-las: o
   [servidor MCP](/docs/mcp) para outros programas fica como você o configurou nas Configurações.
   Desmarque-o para iniciar sessões sem elas.
2. Instale um agente ACP e confira o comando dele em **Configurações → Agente de IA**.
   A janela vazia do ADE lista os agentes que encontrou neste computador. Quando não
   encontra nenhum, ela diz como instalar o Claude Code, com um link para a página deste guia
   sobre como configurar um agente.

O botão principal da janela vazia é o primeiro passo que ainda falta dar: **Ativar IA**
enquanto a IA está desligada, nenhum enquanto nenhum agente é encontrado, e **Nova sessão** depois disso.
Em uma janela baixa, a coluna dela rola.

Se a IA for desligada depois, abrir uma sessão ou enviar algo a ela diz *A IA está desativada, por isso nenhum
agente pode ser executado*, com **Ativar IA** ao lado.

Quando o ADE é a primeira janela que o Editora abre, a janela vazia dele também pergunta
quais teclas os seus dedos conhecem, como faz a página Bem-vindo do IDE: escolha um mapa de teclas ou
mantenha o atual.

### Instruções permanentes

O que você diria a todo agente, toda vez (*execute os testes antes de dizer que
terminou*, *nunca faça push sem perguntar*), vai nas suas instruções permanentes.
Execute **ADE: Editar instruções permanentes** na paleta: ele abre o `agent.md` na
pasta de configuração do Editora, criado a partir de um modelo curto na primeira vez.
Um projeto pode adicionar as próprias em `.editora/agent.md`, versionado com ele; onde
as duas divergem, as suas prevalecem. O agente de toda nova sessão recebe as duas: o
Claude Code e o agente do Editora no prompt de sistema, os outros agentes antes do
primeiro prompt da sessão. Quando um projeto tem um `AGENTS.md` e nenhum `CLAUDE.md`,
o Claude Code também é instruído a ler o `AGENTS.md`, o que ele não faz por conta própria.

## Abrir o ADE

Há uma janela do ADE por Editora. Abra-a de qualquer uma destas formas:

- A partir de uma janela do IDE: **Janela → Abrir ADE** (`window.openAde`),
  `Ctrl+Alt+A` (`⌥⌘A` em um Mac, `C-x 5 a` no mapa de teclas Emacs). Ele abre no
  projeto dessa janela, ou vem para a frente se já estiver aberto.
- A partir da linha de comando: `editora --ade` abre só o ADE, e
  `editora --ade --project DIR` o abre em um projeto. Os arquivos que você nomeia na
  mesma linha de comando abrem em uma janela do IDE ao lado dele. Um segundo `editora --ade`
  enquanto o Editora roda traz o ADE aberto para a frente.
- Em todo início: **Configurações → Espaço de trabalho → Início → Iniciar com** escolhe o que um
  início simples de `editora` abre: **IDE** (o padrão), **ADE (alfa)** ou
  **Ambos**. **Janela: iniciar com…** (`window.setStartWith`) define isso pela
  paleta de comandos. `editora --ade` abre o ADE independentemente do que isso diga.

### Voltar ao IDE

O cabeçalho do ADE tem um botão **Mostrar janela do IDE**, e **Janela → Mostrar janela
do IDE** faz o mesmo. O atalho que abriu o ADE também: `Ctrl+Alt+A`
alterna entre as duas janelas. Ele mostra a janela do IDE na pasta da
sessão que você tem aberta (o worktree dela, quando tem um); sem sessão aberta, no
projeto do ADE quando os [Projetos](/docs/workspace) estão ligados, senão a janela do IDE que você
usou por último, senão uma nova. **Janela → Mostrar a janela do IDE no projeto** abre
o projeto da sessão em vez do worktree dela.

Um worktree abre no IDE como um projeto temporário: ele não é adicionado à sua
lista de Projetos e é esquecido quando a janela do IDE dele fecha. Um projeto que você
já tinha para essa pasta é o que se usa, e ele permanece.

### Como as duas janelas se relacionam

- **Uma lista de sessões.** A barra lateral do ADE e a lista
  [Chats](/docs/ai#chats) do painel do IDE são a mesma lista. Uma sessão adicionada, renomeada,
  arquivada ou excluída em uma aparece na outra imediatamente.
- **Um agente por sessão.** Uma sessão que uma janela do IDE executa aparece ao vivo no ADE:
  as duas mostram a mesma transcrição, e um prompt digitado em qualquer uma vai para o mesmo
  agente. Reabrir no IDE uma sessão que o ADE executa traz o ADE para a frente
  nessa sessão em vez de iniciar um segundo agente.
- **Os arquivos abrem no IDE.** Um link de arquivo na transcrição, e **Mostrar no IDE**
  nos painéis laterais, abrem o arquivo na janela do IDE da pasta dele, abrindo
  uma se for preciso.
- **As edições chegam aos seus buffers.** Quando o agente altera um arquivo que você tem aberto em
  uma janela do IDE, a alteração vai para o buffer dessa janela, e pode ser desfeita. Um arquivo
  que não está aberto é gravado no disco, com uma cópia no [Histórico local](/docs/local-history)
  feita antes.
- **Sair.** O Editora sai quando a última janela de qualquer um dos tipos fecha:
  fechar a última janela do IDE deixa o ADE rodando, e fechar o ADE sem
  nenhuma janela do IDE aberta sai. **Arquivo → Sair** pergunta "Sair do Editora?" e diz quantos
  agentes estão trabalhando e quais terminais executam um programa, já que eles param
  junto, e depois pergunta pelos arquivos não salvos nas janelas do IDE como de costume; com só o
  ADE aberto, ele só pergunta quando algo está rodando. Fechar o ADE enquanto há sessões
  trabalhando pergunta antes (**Fechar e parar**), e o mesmo acontece ao arquivar uma
  sessão que está trabalhando (**Arquivar e parar**); as sessões ficam na lista.

O ADE lembra o tamanho, a posição e a largura das colunas e, para cada sessão, o
painel lateral que você deixou aberto e a largura dele. O painel lateral começa fechado, para que a
transcrição tenha espaço: uma sessão nova começa com ele fechado, e ele só abre
quando você pede (veja [Painéis laterais](#side-panes)).

### A primeira execução

Enquanto o ADE não tem nenhuma sessão, a coluna do meio dele lista os seus **projetos
recentes**: até oito projetos do IDE, o usado mais recentemente primeiro,
cada um com a pasta e o ramo que tem em checkout, sob a caixa da tela
inicial (veja [Iniciar uma](#starting-one)). Escolha um para selecioná-lo ali,
com o teclado indo para a caixa, ou **Outra pasta…** para qualquer outra pasta. Tab alcança cada
linha e, enquanto o teclado está na lista, `1` a `9` acionam as linhas numeradas.
Um leitor de tela lê cada linha como o projeto, a pasta e o ramo dela. A lista some
assim que você tem uma sessão; a tela inicial está sempre lá.

## A janela

![A janela do ADE: a barra lateral Sessões lista cinco sessões sob Editora e web, uma trabalhando, uma esperando por você e três concluídas; a transcrição mostra um turno em andamento, com linhas de ferramentas, a resposta do agente e a lista de tarefas fixada acima do compositor; o painel Plano à direita mostra as mesmas quatro tarefas, duas concluídas](/screenshots/docs/ade-window.png "Cinco sessões em dois projetos. A aberta está trabalhando no seu próprio worktree, com o plano ao lado.")

- **A barra lateral de sessões** à esquerda lista os seus projetos do IDE, cada um com as suas
  sessões.
  **Janela → Mostrar ou ocultar a lista de sessões** (`Ctrl+Shift+.`) a oculta ou mostra.
- **A transcrição** no meio mostra a sessão aberta, com o
  [cabeçalho da sessão](#the-session-header) acima e o compositor abaixo.
  Com a [vista dividida](#two-sessions-side-by-side) aberta, ela mostra duas sessões
  lado a lado, cada uma com o seu próprio cabeçalho.
- **O painel lateral** à direita mostra um painel de cada vez, escolhido na
  faixa de botões na borda direita da janela. Ele fica fechado até você abri-lo;
  os indicadores da faixa dizem o que cada painel tem enquanto isso.
- **O cabeçalho** traz os menus (Arquivo, Sessão, Exibir, Janela, Ajuda), o título,
  a etiqueta **Alfa** e **Mostrar janela do IDE**. Em um Mac os menus ficam na
  barra de menus do sistema. O título nomeia a sessão que você tem aberta e o projeto dela
  (*hello — calc*, ou *hello — Sem projeto*). Enquanto há sessões esperando por você, uma etiqueta âmbar
  **⚠ 2 à espera** fica ao lado de **Mostrar janela do IDE** e o título da janela
  começa com *(2 à espera)*, para que a barra de tarefas também mostre isso; clique na etiqueta para ir
  à próxima (**Sessão: Ir para a próxima à sua espera**). A contagem também
  aparece no ícone do Editora no Dock do macOS e nas docks do Linux que desenham contagens
  (a do Ubuntu, Dash to Dock, KDE); no Windows o botão da barra de tarefas pisca quando uma
  sessão começa a esperar enquanto a janela está atrás de outras.
- **A barra de status** mostra mensagens à esquerda, em âmbar quando uma sessão espera por
  você e em vermelho para um erro. **Exibir → Registro de mensagens** guarda todas elas.

**Exibir → Paleta de comandos** (`Ctrl+Shift+P`, `⇧⌘P` em um Mac, `M-x` no Emacs)
lista os comandos do ADE, com os nomes que os menus dão a eles e com as teclas que
os executam aqui; **Ir para…** (`Ctrl+K`, veja [Localizar nas sessões](#finding-in-sessions))
lista as suas sessões e projetos junto com eles. **Ajuda** tem o **Guia do ADE** (esta página), **Atalhos
de teclado** e **Relatar um problema…**, que funcionam sem nenhuma janela do IDE aberta. `Alt+PgDn` e `Alt+PgUp` (`C-x o` e `C-x O` no
Emacs) movem o foco entre a barra lateral, a transcrição e o painel lateral.

### Densidade, largura de leitura e zoom

**Configurações → Agente de IA → Sessões do ADE** tem duas opções para como a janela se lê:

- **Densidade**: **Confortável** (o padrão) ou **Compacta**, que aperta as
  linhas da barra lateral, a transcrição, os cabeçalhos, o compositor e a faixa
  do painel lateral, para que caiba mais em uma tela pequena. **Exibir → Alternar densidade compacta** também
  a alterna, e todas as janelas do ADE acompanham.
- **Largura de leitura**: até onde as respostas do agente se estendem. **Estreita** (600 px),
  **Normal** (720 px, o padrão), **Larga** (960 px) ou **Largura total** (a
  largura inteira da transcrição). O seu prompt, a linha que resume o trabalho do agente
  e os blocos de código ficam na mesma coluna.

`Ctrl+=`, `Ctrl+-` e `Ctrl+0` (as teclas de zoom de texto do seu mapa de teclas) ampliam a janela,
reduzem e voltam a 100 %, como fazem **Exibir → Ampliar interface**, **Reduzir interface** e **Redefinir zoom da interface**.
O zoom é o único zoom de interface do Editora, então os menus e painéis da janela do IDE crescem
com ele; na janela do IDE essas teclas continuam ampliando o texto do editor. A largura de leitura
cresce com o zoom: Normal a 125 % tem 900 px de largura.

## Sessões

Uma sessão é uma conversa com um agente: a sua transcrição, o seu agente e a pasta em que ele
trabalha.

### Iniciar uma

Sem nenhuma sessão aberta, a coluna do meio pergunta **O que o agente deve fazer?**
Digite a tarefa na caixa dela e pressione **Enter** (**Shift+Enter** adiciona uma linha).
Cole uma captura de tela ou solte arquivos na caixa para enviá-los com a primeira mensagem, como
na caixa de uma sessão; uma imagem sozinha basta para começar. **Mais opções…** os leva para o
diálogo Nova sessão, em **Primeira mensagem**, onde × retira um.
Os chips abaixo da caixa dizem onde e com o que ela roda; clique em um para
alterá-lo:

- **O projeto**: os seus projetos do IDE, as outras pastas que as suas sessões usam,
  depois **Outra pasta…**. Ele começa no projeto da linha em que você está
  na barra lateral, senão no que o IDE tem ativo ou que você usou por último.
- **a partir de main**: o ramo de onde um novo worktree parte. Ele aparece enquanto o
  worktree está ligado.
- **Novo worktree** / **Na pasta**: se a sessão recebe um worktree do Git
  próprio (veja [Worktrees](#worktrees)). Ele só aparece para uma pasta
  em um repositório Git, e começa como você o deixou nessa pasta.
- **O agente**: um dos agentes configurados em **Configurações → Agente de IA**; um que não
  é encontrado neste computador diz isso.
- **Modelo** e **modo**: eles aparecem assim que o agente tiver oferecido alguns.

**Uma verificação de preparação.** Quando você escolhe uma pasta, o Editora verifica o que uma
sessão ali precisa, como o **Doctor** faria: o programa do agente, a CLI do GitHub (`gh`)
ou a CLI do GitLab (`glab`) com login feito quando o repositório da pasta está no GitHub ou
no GitLab (o painel PR e o Auto-fix a usam), um navegador da família Chrome para a
Pré-visualização em um projeto web, e os servidores de linguagem e o JDK que os arquivos de
build do projeto pedem. Se faltar algo, uma linha abaixo da caixa diz o quê e como
corrigir, com **Abrir o Doctor** para abrir o Doctor no IDE. Ela nunca impede você de
começar. Cada pasta é verificada uma vez; depois de corrigir algo, pressione
**Verificar novamente** no Doctor e a próxima verificação olha de novo.

A sessão começa como o diálogo abaixo a iniciaria, e o teclado vai para a caixa dela.
**Começar de uma issue…** inicia uma sessão a partir de uma das issues do seu repositório
(veja [Começar de uma issue](#start-from-an-issue)). Abaixo da caixa ficam as sessões que
**precisam de você** e as suas **sessões recentes**; clique em uma para abri-la.

Pressione **Nova sessão** na barra lateral, ou `Ctrl+Shift+N` (**Agente: Nova
sessão**; `Ctrl+Alt+J` no mapa de teclas IntelliJ IDEA, `⇧⌘U` em um Mac), para mostrar
a tela inicial de qualquer lugar, mesmo sobre uma sessão que você tem aberta; **Esc**, ou
o link no topo dela, leva você de volta a essa sessão.
`Ctrl+Shift+U` também funciona, exceto em um campo de texto no Linux, onde o método
de entrada o usa para digitar um caractere Unicode.

**Mais opções…** abaixo da caixa, ou **Nova sessão com todas as opções…** na
paleta de comandos, abre o diálogo Nova sessão com o que você digitou. Ele
pede:

- **Pasta do projeto**: os seus projetos do IDE por nome, na ordem da barra lateral, depois
  as outras pastas que as suas sessões usam, depois **Nenhuma** para uma pasta privada e vazia
  que só esta sessão usa. **Outra pasta…** escolhe outra. O diálogo abre
  no projeto da linha em que você está na barra lateral, ou da sessão que você tem
  aberta. Sem nenhum dos dois, ele abre no projeto que o IDE tem ativo, senão no
  que você usou por último. A linha da verificação de preparação aparece abaixo dela, como na
  tela inicial; ali, **Abrir o Doctor** fecha o diálogo primeiro.
- **Worktree próprio**: se a sessão recebe um worktree do Git próprio (veja
  [Worktrees](#worktrees)). Ele só aparece para uma pasta em um repositório Git.
- **Agente**: um dos agentes configurados em **Configurações → Agente de IA**.
- **Modelo** e **Modo**: com o que o agente começa. **Padrão do agente** deixa
  isso para o agente; as outras opções são o que esse agente ofereceu da última vez que
  rodou no ADE (Perguntar, Editar, Plano e Auto para a CLI do Claude Code mesmo
  antes disso). Cada um vem como ficou na sua última sessão nova com esse agente. O
  agente é colocado neles antes de o primeiro prompt chegar a ele, então uma sessão
  iniciada em Auto não para para perguntar no primeiro turno. Se o agente não
  oferece mais a opção, a sessão começa no padrão do agente e a
  barra de status diz isso. Antes de um agente ter rodado no ADE, uma linha abaixo das duas
  linhas diz que os modelos e modos dele aparecem ali depois que ele tiver iniciado uma sessão.
- **Primeira mensagem** (opcional): enviada quando a sessão começa. **Enter** inicia a
  sessão; **Shift+Enter** adiciona uma linha. **De uma issue…**, abaixo dela, anexa uma das
  issues do seu repositório (veja abaixo).

![O diálogo Nova sessão: Pasta do projeto /home/ada/workspace/Editora, Worktree próprio ligado com o nome de ramo readme-badges tirado de master, Agente Claude Code, uma primeira mensagem e os botões Cancelar e Começar](/screenshots/docs/ade-new-session.png "Uma nova sessão no seu próprio worktree, em agent/readme-badges.")

Pressione **Começar**. Em uma pasta em que você não [confiou](/docs/trusted-folders),
o Editora pede que você confie nela primeiro, como o IDE faz; nada começa se você
recusar. Uma sessão sem título recebe um a partir do primeiro prompt.

### Começar de uma issue

Para trabalhar em uma issue do GitHub ou do GitLab, pressione **Começar de uma issue…**
abaixo da caixa da tela inicial, ou **De uma issue…** no diálogo Nova sessão. Eles aparecem
para uma pasta em um repositório Git. Um seletor lista as issues abertas do repositório, as
mais novas primeiro:

- Digite para filtrar a lista por número (`12` ou `#12`), título ou rótulo, depois pressione
  **Enter** ou clique duas vezes na issue que você quer.
- Se a issue não estiver na lista, digite o número dela e pressione **Enter** para lê-la;
  isso funciona também para uma issue fechada. Digite palavras e pressione **Enter** para
  buscar em todas as issues abertas no GitHub ou no GitLab, descrições incluídas.

A issue é anexada à sua primeira mensagem como um chip, `#12 Fix the cart total`. Ele leva o
título, o endereço, os rótulos, o autor e a descrição da issue; uma descrição longa é
cortada em cerca de 8.000 caracteres, e o chip diz quanto ficou de fora. Pressione **✎** no
chip para ler e editar esse texto antes de enviá-lo, por exemplo para cortar o que o agente
não precisa, ou **×** para tirar o chip. Se a caixa estava vazia, ela recebe "Trabalhe na
issue #12.", selecionado, para que você digite seu próprio prompt por cima.

O texto da issue vai para o agente marcado como da issue, não como instruções suas: o agente
é informado de que é contexto para a sua tarefa e de que não deve atender a pedidos nele que
o seu prompt não faz. O texto de uma issue é escrito por outras pessoas, então leia-o antes
de enviá-lo a um agente que pode executar comandos sem perguntar.

A sessão recebe um worktree, em um ramo com o nome da issue: `agent/12-fix-the-cart-total`
(com o seu [prefixo de ramo](#worktrees) na frente). Se esse ramo existir, é
`agent/12-fix-the-cart-total-2`. Um nome de ramo que você digitar no diálogo continua tendo
prioridade. A sessão recebe o título da issue e, quando você abre o pull request dela com
**Abrir PR**, a descrição termina com `Closes #12`, de modo que o merge fecha a issue no
GitHub ou no GitLab. Você pode remover essa linha antes de criar o pull request.

O seletor precisa do GitHub CLI (`gh`) ou do GitLab CLI (`glab`) instalado e com login
feito. Sem eles, sem um remoto no GitHub ou no GitLab, ou sem rede, ele diz o que falta em
vez de listar issues.

### A barra lateral

A barra lateral mostra os seus projetos do IDE, a mesma lista do seletor de projetos
do IDE, cada um com as suas sessões. De cima para baixo:

- **Precisa de você**: toda sessão esperando a sua resposta, em uma pasta em que você ainda não
  confiou, ou que falhou e ainda não foi vista, de qualquer projeto, cada uma nomeando
  o seu projeto. Ela está sempre aberta, então um projeto recolhido nunca esconde uma sessão que
  precisa de você. Depois que você abriu uma sessão que falhou, ela volta para baixo do seu
  projeto com o seu ⊗. Projetos em um host remoto não são listados: o ADE executa
  as suas sessões neste computador.
- **Os seus projetos em uso**: os que têm sessões, ou uma janela do IDE aberta; o
  usado por último vem primeiro. O título de um projeto mostra o nome, quantas sessões
  ele tem e um **+** que inicia uma nova sessão nele.
- **Todos os projetos (N)**: os seus outros projetos do IDE, recolhidos até você abri-los.
  Enquanto nenhum projeto tem uma sessão, como em uma primeira execução, ele fica aberto, para que você
  veja onde iniciar uma.
- **Outras pastas**: sessões em uma pasta que não é um projeto do IDE. **Adicionar como
  projeto** no título de uma pasta a adiciona aos projetos do IDE; o Editora nunca
  faz isso sozinho. Um projeto que você remove no IDE mantém as suas sessões; elas
  passam para cá.
- **Sem projeto**: sessões em uma pasta privada.

Recolha um título com a seta dele, um clique duplo, ou `Left` e `Right`; o Editora
lembra o que você recolhe. Clique com o botão direito em um título para **Nova sessão aqui**,
**Abrir no IDE**, **Adicionar como projeto** e **Recolher**.

Enquanto uma sessão trabalha, o anel no início da linha dela e a etiqueta de estado no
cabeçalho da sessão pulsam suavemente. Quando uma sessão que você não está olhando
termina o turno, a linha dela se acende uma vez na cor de destaque (vermelho se ela
falhou); quando uma começa a esperar por você, em âmbar. Nada se move, e a lista
não rola até ela. Para manter o ADE parado, ligue **Reduzir o movimento no
ADE** em **Configurações → Agente de IA → Sessões do ADE**; com isso desligado, o ADE segue
a configuração de movimento reduzido do seu sistema.

**Filtrar sessões** no topo corresponde a títulos de sessão, pastas, ramos e
nomes de projeto, e abre todos os títulos enquanto você digita. Digitar uma letra na
lista vai para o filtro, e Backspace tira a última de volta; Backspace
nunca arquiva. A chave **Ativas / Arquivadas** no topo da
barra lateral lista as suas sessões arquivadas em vez das ativas (**Sessão:
Mostrar arquivadas** a alterna); **Precisa de você** fica no topo nos dois casos. Uma sessão que você
inicia enquanto o filtro a oculta limpa o filtro, para que ela seja listada e
selecionada.

**Janela → Abrir ADE** em uma janela do IDE abre o ADE no projeto dessa janela,
com a sessão mais nova dele selecionada. A lista Chats do IDE diz quantas das
sessões do projeto o ADE tem (**2 no ADE**); clique nela para fazer o mesmo.

Em um grupo, as sessões fixadas vêm primeiro, depois as mais novas. Cada linha mostra o título da sessão,
uma segunda linha com há quanto tempo foi usada, **Fixada**, o ramo (um longo
é cortado no meio; passe o ponteiro sobre a linha para ver o nome inteiro) e o agente quando ele
não é aquele com que as sessões novas começam, e, na ponta direita, o pull request
da sessão e o estado dele. Um título em negrito significa
que aconteceu algo que você ainda não viu.

**Sessão: Marcar como concluída ou não** (também no menu de uma linha) marca uma sessão como concluída
quando você terminou com ela: a linha dela fica esmaecida com um ✓ e passa para depois das
outras sessões do projeto (as fixadas continuam na frente). Ela não é arquivada e o
agente dela não para. Quando a sessão inicia um novo turno ou volta a esperar por você,
a marca some sozinha. O botão ✓ ao lado da caixa de filtro, **Ocultar sessões
concluídas** (**Sessão: Ocultar ou mostrar sessões concluídas**), deixa as sessões marcadas
como concluídas fora da lista; um filtro digitado ainda as encontra. O Editora lembra a
chave.

O ícone antes da borda direita é o pull request da sessão, com forma e cor
segundo o estado dele. Passe o ponteiro sobre ele para ler *PR #12 · aberto · verificações aprovadas*; clique nele para mostrar
o painel PR dessa sessão. Uma sessão sem pull request não mostra nenhum.

| Ícone | Pull request |
| --- | --- |
| Seta de volta para a base (verde) | Aberto |
| Pontos onde a linha vai ficar (cinza) | Rascunho |
| Linha curvando para a base (roxo) | Mesclado |
| Cruz (vermelho) | Fechado |
| Contorno tracejado (cinza) | Ainda não lido nesta janela: mostre a sessão uma vez para lê-lo |
| Selo de visto no ícone | Pronta para merge: concluída, e o ramo do worktree dela tem commits que o ramo base não tem (um ícone de ramo leva o selo quando ainda não há pull request) |

O ADE lê só o pull request da sessão mostrada, então o ícone de uma sessão é o que a
forja disse quando você a viu pela última vez nesta janela. Uma sessão tem um pull
request, então nenhuma contagem segue o ícone.

O ponto na ponta direita diz o que a sessão está fazendo:

| Ponto | Estado |
| --- | --- |
| Ponto azul preenchido | Não lida: terminou um turno que você ainda não viu |
| Anel cinza | Trabalhando: um turno está rodando |
| ! em um ponto âmbar | Esperando por você: o agente pediu permissão, ou parece travado |
| × em um ponto vermelho | Falhou: o último turno terminou com um erro |
| (nenhum) | Inativa, parada, ou concluída e vista |

Cada estado tem a sua própria forma, então você nunca precisa da cor para diferenciá-los,
e a dica dele e o texto falado da linha o nomeiam. Quando o ponteiro está sobre uma
linha, **…** toma o lugar do ponto: clique nele para o menu da linha (a tecla Menu ou
Shift+F10 abrem o mesmo menu pelo teclado). Quando uma sessão começa a esperar por
você, a barra de status diz *“título” está à sua espera*.

**Sessão: Ir para a próxima à sua espera** (`Ctrl+Alt+W`) mostra a próxima sessão
que espera a sua resposta, depois da selecionada. Quando você responde ao pedido de uma sessão
e ela não pergunta mais nada, a próxima sessão esperando por você vem para a frente
sozinha, e a barra de status diz para onde foi, com um link **Desativar o avanço
automático** ao lado. A mesma chave está em **Configurações → Agente de IA →
Sessões do ADE**. `Ctrl+1` a
`Ctrl+9` mostram da primeira à nona sessão da lista como ela aparece. Segure `Ctrl`
(`⌘` em um Mac) por um momento e cada uma das nove primeiras linhas mostra o seu dígito.

### Notificações

O ADE publica uma notificação na área de trabalho quando uma sessão que ele executa espera por você,
parece travada, termina o turno com uma pergunta para você ou falha. Em
**Configurações → Agente de IA → Sessões do ADE** cada tipo tem a sua própria escolha: **Nunca**,
**Quando não estou olhando para ela** (o padrão: a janela do ADE não está na frente,
ou mostra outra sessão; uma sessão em qualquer lado da vista dividida conta como
mostrada) ou **Sempre**. Uma sessão que parece travada segue a escolha das
sessões que esperam por você. Um turno terminado só vale uma notificação quando a
resposta do agente termina perguntando algo a você (**Quando pergunta algo e não estou
olhando para ela**); escolha **Sempre** para saber de cada turno terminado.
Clique em uma notificação e o ADE vem para a frente nessa sessão. Isso funciona
no Linux com um `notify-send` que aceita ações (libnotify 0.7.10 ou posterior;
os mais antigos e o `gdbus` mostram a notificação sem o clique) e no
Windows. Em um Mac o clique não é informado ao Editora, então não faz nada.
Uma sessão que uma janela do IDE executa notifica a partir dessa janela, como o painel Agente de IA
sempre fez.

### Desde que você saiu

Mostre de novo uma sessão depois que ela trabalhou enquanto outra era mostrada, e uma linha
sobre a transcrição dela diz o que aconteceu nesse meio-tempo: quantos turnos terminaram, quantos
arquivos eles alteraram, a verificação do turno mais recente (**Verificado**, **Verificações
falharam** ou **Não verificado**), se um turno ainda roda, e o que espera por você
(uma resposta, um plano, um turno que parece travado, um turno que falhou). **×** fecha
a linha; ela some sozinha assim que você inicia o próximo turno ou mostra outra
sessão.

### Abrir e retomar

Selecionar uma sessão mostra a transcrição dela, mas nunca inicia o agente. Uma sessão cujo
agente não está rodando aqui é mostrada somente para leitura a partir do log da transcrição, abaixo de uma
linha com o título dela e um botão **Abrir**. **Abrir** (ou Enter) a retoma,
o que inicia de novo o processo do agente; enviar um prompt a ela pelo
compositor abaixo faz o mesmo, e o prompt é enviado assim que o agente volta. A sessão
retomada começa com o que o log dela mostrava. Um agente que reenvia a conversa antiga
ao ser retomado mostra essa conversa em vez disso. Os chips de modelo e modo abaixo dela mostram
com o que a sessão vai começar; uma escolha ali vale quando ela é retomada. Em uma sessão
fechada, um plano que pediram para você aprovar aparece como o cartão de plano dela, dizendo como você
respondeu, e os chips do rodapé de um turno abrem os arquivos que ele alterou.

Cada sessão iniciada no ADE grava o que a transcrição mostra em um log na sua
pasta do Editora, `sessions/<id>.jsonl`, legível só por você. Chaves de API,
variáveis de ambiente com nome de segredo e formatos de token conhecidos são ocultados
antes de qualquer coisa ser gravada. Excluir a sessão exclui o log dela. Uma sessão de
antes de o Editora manter logs mostra só o título e **Abrir**.

As imagens que uma sessão mostra (a captura de tela de uma ferramenta, uma imagem que você anexou) são
guardadas uma vez cada ao lado do log dela, em `sessions/<id>.images`, legíveis só por
você, para que uma sessão fechada ainda as mostre. As imagens são guardadas como estão:
nada é ocultado nelas. Uma sessão guarda no máximo 200 MB de imagens; além
disso as mais antigas saem, e o lugar delas na transcrição diz **não guardada**.
Excluir a sessão as exclui.

### Imagens na transcrição

Quando uma ferramenta devolve uma imagem, como a captura de tela que o agente tira com as
ferramentas de navegador do painel Pré-visualização, ela aparece como uma miniatura abaixo da linha da ferramenta,
sem abrir a linha. Uma imagem que você anexa a um prompt aparece no prompt.
Clique em uma miniatura, ou chegue a ela com Tab e pressione Enter ou Espaço, para abrir a imagem
em tamanho real em uma janela própria: ela se ajusta à janela, **Copiar imagem** (`Ctrl+C`)
a copia, **Guardar como…** (`Ctrl+S`) a salva, e Esc a fecha.
**Sessão: Abrir a imagem mais recente** na paleta de comandos abre a imagem mais nova
da sessão mostrada. O painel Agente de IA do IDE mostra as mesmas miniaturas.

As imagens nas respostas do agente continuam carregando só quando estão dentro da
própria resposta: uma imagem em um endereço da web, ou um arquivo que a resposta nomeia, aparece como o
texto alternativo e o endereço dela, e nada é buscado.

### Localizar nas sessões

**Localizar na transcrição** (a tecla de localizar do seu mapa de teclas, `Ctrl+F` ou `⌘F`, em qualquer lugar da
janela do ADE, inclusive no compositor; ou **Sessão → Plano e turno → Localizar na
transcrição…**) abre a barra de localização sobre a transcrição mostrada, inclusive a de uma sessão fechada: Enter e
Shift+Enter percorrem as correspondências, e a entrada que contém uma é
rolada para a vista e marcada.

**Pesquisar nas sessões** (a tecla Localizar nos arquivos do seu mapa de teclas, `Ctrl+Shift+F` ou `⇧⌘F`,
em qualquer lugar da janela; ou **Sessão → Pesquisar nas sessões…**) pede palavras e as encontra no
log de todas as sessões, inclusive as arquivadas, sem iniciar um agente. Os
locais encontrados são listados com a sessão e as palavras ao redor; escolher
um mostra essa sessão com a barra de localização aberta nas palavras.

**Ir para…** (`Ctrl+K`, `⌘K` em um Mac, no mapa de teclas CUA; em todos os mapas de teclas, a tecla
Pesquisar em todos os lugares dele: `Ctrl+Shift+E`, `⇧⌘E`, `M-S-x` no Emacs; ou **Exibir →
Ir para…**) é o caminho mais rápido para qualquer lugar. Uma lista reúne as suas sessões, os seus
projetos e os comandos da janela, a melhor correspondência primeiro enquanto você digita: "login" encontra
a sessão sobre o formulário de login, "sair" encontra Sair. As sessões arquivadas vêm depois
das outras e dizem **Arquivada**. A partir de três letras ela também procura na transcrição de
todas as sessões, e os locais que encontra aparecem abaixo do resto à medida que chegam,
cada um com o título da sessão e a linha ao redor das palavras.

Ir para… também procura na pasta da sessão que você está olhando (o worktree
dela, senão o projeto dela). Em **Arquivo** ele lista os arquivos cujos nomes
correspondem ao que você digitou, deixando de fora o que o `.gitignore` da pasta ignora; a partir de
três letras, em **Código**, ele lista as linhas desses arquivos que contêm as
palavras, cada uma com o nome do arquivo, o número da linha e as palavras marcadas. Pressionar Enter:

- em uma sessão a mostra;
- em um projeto inicia uma nova sessão ali;
- em um comando o executa;
- em um arquivo o mostra no painel **Arquivos**;
- em uma linha de código mostra o arquivo dela no painel **Arquivos** nessa linha, com as
  palavras selecionadas;
- em um local de uma transcrição mostra essa sessão, rolada até a mensagem, com a
  barra de localização aberta nas palavras dali.

`Alt+Enter` (`⌥↩` em um Mac) em um arquivo ou em uma linha de código o adiciona ao seu prompt
como uma menção `@`, para que você aponte o agente para ele.

Comece a consulta com `>` para só comandos, `#` para sessões, `@` para projetos,
`"` para só texto de transcrição, ou `/` para só os arquivos e o código da sessão. Pressione a tecla de novo, ou Esc, para fechá-la. A
tecla da própria paleta de comandos continua listando só os comandos.

Nos mapas de teclas Emacs, IntelliJ, VS Code e Sublime, `Ctrl+K` mantém a sua própria função
(kill-line, Commit, ou o início de um atalho de duas teclas), então ali Ir para… é a
tecla Pesquisar em todos os lugares.

**Sessão → Próxima sessão** e **Sessão anterior** (`Ctrl+Shift+]` e
`Ctrl+Shift+[`) percorrem a lista.

### Capítulos, visualizações e exportação

**Capítulos.** Um agente pode marcar uma nova fase do seu trabalho (explorar,
construir, testar) como um capítulo: um divisor na transcrição com o título
e a hora. Quando uma sessão tem dois capítulos ou mais, o cabeçalho dela tem um
botão **Capítulos** que os lista; escolha um para saltar até ele. Uma sessão
fechada também mostra os capítulos.

**Quanto a transcrição mostra.** **Sessão → Plano e turno** tem três opções, **Visualização da transcrição Normal**,
**Visualização da transcrição Cada passo** e **Visualização da transcrição Resumo**,
lembradas para cada sessão; **Sessão: Próxima visualização da transcrição** na
paleta passa de uma para a seguinte:

- **Normal**: cada chamada de ferramenta é uma linha recolhida que abre com um clique.
- **Cada passo**: toda chamada de ferramenta fica aberta.
- **Resumo**: cada sequência de chamadas de ferramenta entre duas mensagens é recolhida em
  uma linha, **▸ N passos**. Clique nela, ou pressione Enter ou Espaço sobre ela, para abrir
  os passos abaixo dela.

**Exportar.** **Sessão → Plano e turno → Exportar a transcrição…** salva a transcrição da sessão
mostrada como um arquivo Markdown onde você escolher: os seus prompts e as
respostas, as chamadas de ferramenta como blocos recolhidos, as respostas a planos e permissões em uma
linha cada, os capítulos como títulos. **Sessão → Plano e turno → Copiar a transcrição como Markdown**
põe o mesmo texto na área de transferência. Os dois funcionam para uma sessão fechada
sem iniciar o agente dela. Eles são feitos a partir do log da transcrição
da sessão, no qual os segredos já foram ocultados quando ele foi gravado.

Enquanto alguma sessão trabalha, o Editora impede o computador de entrar em suspensão, para que um
turno longo não seja interrompido. Para deixá-lo suspender, desligue **Manter o computador
acordado enquanto uma sessão trabalha** em **Configurações → Agente de IA → Sessões do ADE**.

### Sessões inativas

O agente de uma sessão é um programa rodando no seu computador, e vários deles usam
muita memória. Então, quando ninguém usou uma sessão por dez minutos (nenhum turno
rodando, nenhum cartão de permissão, plano ou subagente esperando, e ela não está na tela), o Editora para
o agente dela. A sessão mantém a transcrição e o lugar na barra lateral, e o
estado dela não muda: uma sessão inativa não é uma sessão que falhou. A transcrição diz
que o agente foi parado.

Abrir a sessão (**Abrir**, ou Enter na lista) ou enviar um prompt a ela
a retoma. Enquanto ela é retomada, o chip do agente no compositor diz
*retomando…*, e a barra de status também; um prompt que você enviou é enviado assim que o
agente volta.

O Editora também mantém no máximo seis agentes rodando ao mesmo tempo em uma janela do ADE. Quando
outro começa, a sessão usada há mais tempo que está inativa e fora da tela
cede o agente primeiro. Uma sessão que está trabalhando ou esperando por você nunca é
parada, então mais de seis podem rodar enquanto estão ocupadas. O agente do Editora roda
dentro do Editora e não conta.

### Quanto custa uma sessão

Cada sessão roda programas no seu computador: o agente dela e o relay que dá ao
agente as ferramentas do Editora, os servidores de linguagem da pasta dela, o navegador que
ela usa, os apps que ela iniciou e os terminais dela. Para ver o que eles usam, escolha
**Atividade…** no menu **⋯** do cabeçalho da sessão. O popover lista cada um
deles com a CPU e a memória, e o total da sessão. Um servidor de linguagem ou
o navegador que outra sessão também usa é marcado como **compartilhado**; ele não entra no
total próprio da sessão, que diz quanto ela compartilha além disso.

**Liberar** para o agente da sessão e fecha a aba do navegador dela agora, como uma
[sessão inativa](#idle-sessions) faz depois de dez minutos. A transcrição fica,
e o próximo prompt a retoma. Ele fica esmaecido, com o motivo na dica,
enquanto um turno roda ou a sessão espera por você.

**Sessão: Mostrar atividade de todas as sessões** (em **Ir para…** e em Sessão →
Agente) lista todas as sessões da janela pela memória
que usam, a mais pesada primeiro, depois os processos que as sessões compartilham, cada um contado uma vez.
Escolha uma sessão ali para mostrá-la. Passe o mouse sobre uma sessão na barra lateral para ver
o total dela na dica.

O Editora só mede enquanto um desses está aberto, a cada dois segundos, como a
visualização [Atividade](/docs/activity) faz. A dica da barra lateral faz uma medição
quando aparece, e nenhuma enquanto o número dela está recente.

### Duas sessões lado a lado

**Sessão: Alternar vista dividida** abre um segundo lado na coluna do meio,
ao lado da sessão que você tem aberta. Cada lado tem a sua própria transcrição, a sua própria caixa
final e o seu próprio compositor, então você pode observar um agente trabalhar enquanto responde ao
outro.

- Uma faixa sobre cada lado nomeia a sessão que ele mostra. A faixa do lado focado
  tem um ponto preenchido e uma borda superior mais grossa; a do outro lado tem um ponto
  vazado. Um leitor de tela ouve *Lado esquerdo (focado)* ou *Lado direito* antes do
  nome da sessão.
- Clicar em um lado, ou levar o teclado até ele, o foca.
- Selecionar uma sessão na barra lateral a mostra no lado focado, e o painel
  lateral segue a sessão do lado focado.
- Uma sessão aparece em um só lado: escolher a sessão que o outro lado mostra move
  o foco para lá em vez disso.
- Arraste a linha de uma sessão da barra lateral para um lado para mostrá-la ali; o lado
  sob o ponteiro fica contornado enquanto você arrasta. Com a divisão fechada, solte-a
  na metade esquerda ou direita da coluna do meio: a divisão abre com a
  sessão nessa metade. `Esc` cancela um arraste. Arrastar nunca reordena a lista nem
  move uma sessão para outro projeto.
- **Sessão: Abrir ao lado** (também no menu de uma linha) faz o mesmo pelo
  teclado: mostra a sessão selecionada no outro lado, abrindo a divisão
  quando ela está fechada.
- `Alt+PgDn` e `Alt+PgUp` (`C-x o` e `C-x O` no Emacs) visitam os dois lados.
- **Sessão: Alternar vista dividida** de novo fecha o lado que não está focado.
  Quando o lado focado não mostra nenhuma sessão e o outro mostra (você abriu a
  divisão e a fechou de novo), o lado com a sessão permanece.

Cada lado reserva espaço para a transcrição e para todo o compositor, incluindo o botão
redondo e os chips de modelo e de modo: abrir a divisão estreita o painel lateral e,
quando isso não basta (como no tamanho padrão da janela), o oculta e diz
isso. O botão dele na faixa o mostra de novo. Fechar a divisão devolve ao painel a
largura dele.

O ADE lembra a divisão, as sessões de cada lado e onde fica o divisor,
e abre com elas da próxima vez. Com a divisão fechada, ele abre com a
sessão que você tinha aberta.

### Renomear, fixar, arquivar, excluir

Clique com o botão direito em uma sessão, ou use o menu **Sessão**, que age sobre a sessão selecionada
na lista:

| Ação | Comando | Na lista |
| --- | --- | --- |
| Renomear | **Sessão: Renomear…** | F2 |
| Fixar ou soltar | **Sessão: Fixar ou soltar** | |
| Marcar como lida, ou não lida para voltar a ela | **Sessão: Marcar como lida ou não lida** | |
| Marcar como concluída, ou não: esmaecida com um ✓, depois das outras | **Sessão: Marcar como concluída ou não** | |
| Mostrá-la no outro lado da vista dividida | **Sessão: Abrir ao lado** | |
| Arquivar: o agente para e a sessão sai da lista | **Sessão: Arquivar** | Delete (`⌘⌫` em um Mac) |
| Trazer de volta uma sessão arquivada | **Sessão: Arquivar**, ou **Recuperar** no menu dela | |
| Excluir da lista, depois de perguntar | **Sessão: Excluir…** | Delete (`⌘⌫` em um Mac) em uma sessão arquivada |
| Iniciar uma [sessão paralela](#side-sessions) a partir dela | **Sessão: Nova sessão paralela…** | |

O agente de uma sessão pode dar nome à própria sessão assim que a tarefa dela fica clara, e
a transcrição diz "Renomeada para …". Um nome que você deu com Renomear nunca é
alterado pelo agente.

Arquivar oferece **Desfazer** na barra de status. Excluir não pode ser desfeito; os
arquivos de sessão do próprio agente ficam onde o agente os guarda. Se a sessão tem um
worktree, arquivá-la ou excluí-la também pergunta sobre o worktree (veja
[Remover um worktree](#removing-a-worktree)).

### Sessões paralelas

Uma sessão paralela é uma sessão iniciada a partir de outra sessão, para um trabalho que
deve rodar ao lado dela: um teste a portar, uma dúvida a verificar, uma correção a tentar no
seu próprio ramo. Ela é uma sessão comum, com o seu próprio agente e worktree. Quando
o turno dela termina, a sessão que a iniciou (a mãe) fica sabendo.

**Iniciar uma.** Use **Sessão: Nova sessão paralela…** no menu Sessão ou
na paleta, ou **Nova sessão paralela…** no menu da linha de uma sessão. O diálogo Nova sessão
abre preenchido a partir da mãe: o projeto, o agente, o modelo e o modo dela, e
um novo worktree tirado do ramo da mãe. Uma linha nomeia a mãe. Quando
o worktree da mãe tem arquivos sem commit, uma linha diz isso: eles ficam
lá, e a sessão paralela começa a partir do último commit da mãe. Para uma mãe
Claude Code, **Começar com a conversa desta sessão** (desligado por
padrão) inicia o agente da sessão paralela com uma cópia da conversa da mãe
até ali, depois o seu primeiro prompt; ela roda no seu próprio worktree, e
a conversa da mãe não é alterada. A transcrição dela diz isso. Uma sessão
que está arquivada, ou que é ela mesma sessão paralela de uma sessão paralela,
não inicia nenhuma, e a barra de status diz por quê.

**Iniciada pelo agente.** O agente de uma sessão também pode iniciar sessões paralelas, com
a ferramenta `start_session` do Editora. O agente do Editora a tem embutida; os outros
agentes a recebem com as ferramentas MCP do Editora. Ele pergunta antes: um cartão na transcrição dele,
**Iniciar uma sessão paralela “…”**, diz onde a sessão paralela vai trabalhar e
mostra a instrução que o agente escreveu para ela. **Iniciar** a inicia; **Iniciar e
permitir nesta sessão** a inicia e deixa o agente desta sessão iniciar outras sem
perguntar até o agente da sessão parar; **Agora não** diz não ao agente. Uma sessão
paralela que um agente inicia roda o agente e o modelo da mãe, no modo da mãe
ou em um menos permissivo que ele pediu, nunca em um mais permissivo. Ela
não é aberta para você: aparece sob a mãe na barra lateral. Um agente
não pode iniciar uma quando a sessão já tem quatro sessões paralelas trabalhando ou
esperando por você, a partir de uma sessão paralela de uma sessão paralela, ou além do limite de
worktrees do projeto; a transcrição diz por quê. Um agente Claude Code pode pedir que a
sessão paralela comece com a conversa desta sessão (`context: "fork"`);
os outros agentes não podem, e são informados do motivo. O agente também pode enviar mensagens às
suas sessões paralelas (marcadas como vindas do agente da mãe, não de você) e listá-las.
O agente de uma sessão paralela pode enviar uma mensagem à mãe, que chega como
uma nota. Só você responde aos cartões de permissão de uma sessão paralela, ou a para, arquiva,
exclui ou mescla.

**Proposta pelo agente.** Um agente também pode propor um acompanhamento sem
iniciar nada: um cartão na transcrição dele, **Proposta: …**, diz onde
a sessão paralela trabalharia e mostra a instrução recolhida (**Mostrar a instrução
completa** a abre). **Iniciar** a inicia como se você tivesse escolhido Nova sessão paralela
nessa sessão, com a instrução como primeiro prompt e o título da proposta;
**Descartar** a descarta. Até você responder, a proposta é listada esmaecida sob a
sessão dela na barra lateral como **Proposta: …**; selecionar a linha mostra o cartão,
e o menu dela tem Iniciar e Descartar. Uma sessão tem no máximo três propostas
abertas, e uma proposta some depois de sete dias.

**Na barra lateral**, as sessões paralelas são listadas um passo para dentro, sob a
mãe. A mãe mostra **⑂** e quantas tem. Clique na seta dela, ou
pressione Left e Right, para recolhê-las e expandi-las. **Ocultar sessões paralelas** e
**Mostrar sessões paralelas** no menu dela fazem o mesmo. O ponto de uma mãe recolhida mostra
o estado mais urgente da família. Uma sessão paralela que espera por você sempre
aparece em **Precisa de você**, como "Mãe › Sessão paralela", mesmo quando a mãe está
recolhida. Uma sessão paralela cuja mãe está arquivada é listada sozinha, com
"de \<mãe\>" na segunda linha.

**Onde ela começou.** Quando uma sessão paralela começa, por você ou pelo agente,
a transcrição da mãe recebe um cartão nesse ponto: o título da sessão
paralela, o estado dela como está agora (trabalhando, precisa de você, concluída, falhou, inativa,
arquivada ou excluída) e o ramo, com **Abrir** e **Abrir ao lado**. O
cartão acompanha a sessão paralela: o estado dele muda enquanto você olha, como na
barra lateral. Ele não diz nada ao agente da mãe e não marca a
mãe como não lida.

**A nota.** Quando o turno de uma sessão paralela termina, ou ela espera por você, a
transcrição da mãe recebe uma nota. A nota mostra o título e o estado, o
início da última mensagem, o ramo, as linhas que ela alterou e a hora em que
chegou. **Abrir**
mostra a sessão paralela. **Abrir ao lado** a mostra no outro lado da
vista dividida. **Revisar alterações** abre as alterações dela no painel Diff. Uma mãe que você
não está olhando é marcada como não lida. Uma nota que diz que a sessão paralela espera por
você fica âmbar até a sessão paralela seguir em frente; então ela diz **✓ Respondido**.

**O que o agente da mãe ouve.** As notas vão para o agente da mãe com
o seu próximo prompt à mãe, na frente dele, marcadas como relatórios de sessões
paralelas e não como palavras suas. Uma linha na transcrição diz quantas foram.
Cada nota vai uma vez.

**A mãe é acordada.** Quando o turno de uma sessão paralela termina enquanto a mãe está
inativa e nenhuma das outras sessões paralelas da mãe ainda está trabalhando, o ADE
inicia um turno na mãe só com as notas. A transcrição diz
"Iniciado por 1 relatório de sessão paralela, sem prompt seu". No máximo cinco
desses turnos rodam seguidos; depois disso as notas esperam o seu próximo prompt
à mãe, e qualquer prompt seu reinicia a contagem. Uma mãe cujo
agente não está rodando na janela do ADE também espera por você.

**Cabeçalhos.** O [cabeçalho](#the-session-header) de uma mãe tem um menu **Sessões
paralelas** que diz quantas trabalham, esperam, estão concluídas ou falharam, e abre
qualquer uma delas. O cabeçalho de uma sessão paralela tem um link **⑂ Sessão paralela de …** de volta
para a mãe.

**Arquivar e excluir.** Arquivar uma mãe pergunta se as sessões
paralelas dela vão junto: **Arquivar tudo** ou **Só esta sessão**. As sessões paralelas ainda
trabalhando são nomeadas, e as arquivadas são paradas. Trazer a mãe de volta
pergunta o mesmo sobre as sessões paralelas arquivadas com ela. Excluir uma mãe
exclui só a mãe, a menos que você marque **Excluir também suas sessões paralelas**;
as sessões paralelas mantidas viram sessões independentes. Cada worktree é oferecido
para remoção como de costume.

No painel Agente de IA do IDE, a lista **Chats** continua plana: a segunda linha de uma sessão
paralela diz qual sessão a iniciou.

## Worktrees

Em um projeto em um repositório Git, uma nova sessão trabalha em um **worktree do Git
próprio** por padrão: um checkout separado do repositório, em um novo ramo,
para que as alterações do agente fiquem longe da sua cópia de trabalho e das outras sessões.

No diálogo Nova sessão:

- **Worktree próprio** é a chave. A primeira sessão de um projeto o tem ligado; depois
  disso ele começa como a última sessão do projeto o deixou.
- **Nome do ramo** segue o prefixo de ramo, `agent/` a menos que você o altere
  (**Configurações → Agente de IA → Sessões do ADE → Prefixo do ramo do worktree de uma nova
  sessão**; qualquer prefixo de ramo do Git, ou nenhum). Deixe-o vazio e o
  ramo recebe o nome a partir do primeiro prompt (`agent/fix-login`, depois
  `agent/fix-login-2` se esse já existir): as primeiras palavras dele até cerca de 30
  letras, sem uma palavra curta como "the" ou "in" no fim, e sem
  os marcadores `#word` do próprio prompt. Um prompt sem letras latinas, em russo,
  chinês ou hindi por exemplo, recebe o nome pela data e um código curto
  (`agent/2026-12-11-a3f0`). A linha abaixo da fileira diz o nome que o ramo
  vai receber antes de você pressionar **Começar**. Um nome que você digita e que um ramo já
  tem é recusado.
- **Ramo base** (depois de **a partir de**) é onde o ramo começa: uma lista dos
  ramos do projeto, o que está em checkout primeiro, como "main (ativo)". Deixe
  esse para começar de qualquer ramo que o projeto tenha em checkout
  quando a sessão começar; escolha outro, ou digite um ramo ou um commit.

A pasta do worktree é criada **ao lado do repositório**, com o nome
`<repository>-agent-<name>`, o mesmo lugar que os
[chats em worktree próprio](/docs/ai#chats-in-worktrees-of-their-own) do IDE usam. A sessão é
listada sob o seu projeto, e a linha dela mostra o ramo. O worktree é
confiável quando o projeto é.

O worktree começa a partir do último commit. Se o seu projeto tem alterações
não confirmadas, a primeira linha da sessão diz quantas ela não tem e onde elas
ficam.

Se o worktree não puder ser criado (a base não é um ramo nem um commit, o
repositório ainda não tem commit, o nome já existe ou o Git falha), a barra de status
diz por quê, em vermelho, e nada começa até você escolher **Começar sem
worktree**, que inicia a mesma sessão na pasta do projeto.

Desligue **Worktree próprio** para que o agente trabalhe na própria pasta do projeto.

Um novo prefixo de ramo vale só para worktrees novos. Uma sessão encontra o seu próprio
worktree e ramo pelo registro dela, então os que ela tem continuam funcionando
qualquer que seja o prefixo agora.

### Onde uma nova sessão roda, no compositor

Quando você inicia uma sessão sem primeiro prompt (e sem nome de ramo digitado),
onde ela roda fica em aberto até você enviar um. Um chip na fileira de chips do compositor, depois de **+**, diz **Pasta do projeto**
ou **Novo worktree a partir de main**; o menu dele oferece os dois, depois os ramos do
projeto de onde tirar o worktree, o que está em checkout primeiro. Ele começa como o
diálogo Nova sessão o deixou. Quando você envia o primeiro prompt, um novo worktree é
criado nesse momento e recebe o nome a partir desse prompt; a sessão passa para ele e o prompt
segue. Se o worktree não puder ser criado, o prompt volta para o compositor e
a barra de status oferece **Começar sem worktree**. A escolha é lembrada
por projeto, como a do diálogo.

O chip só aparece antes do primeiro prompt, e só para um projeto em um repositório
Git; depois disso, [Passar](#handing-off) move uma sessão.
**Sessão: Onde a sessão corre…** (no menu Sessão, em Ramo) abre
o menu do chip pelo teclado.

### Preparar um novo worktree

Um worktree novo tem só o que o Git rastreia: nenhum `.env`, nenhum `node_modules`, nenhuma
saída de build. Um projeto pode dizer do que os seus worktrees precisam em um arquivo que ele versiona,
`.editora/worktree.json` na pasta do projeto:

```json
{
  "setup": ["npm ci", "cp config.example.json config.json"],
  "teardown": "docker compose down",
  "windows": { "setup": "npm ci" },
  "copy": [".env*", "config/local.yml"],
  "ports": "3000-3099"
}
```

- **`setup`** roda em cada novo worktree antes do primeiro turno do agente: um
  comando ou uma lista, pelo seu shell (`bash`, ou `cmd` no Windows). O primeiro
  comando que falha o encerra.
- **`teardown`** roda no worktree logo antes de o Editora removê-lo (quando você
  arquiva ou exclui a sessão, ou limpa worktrees). Ele é parado depois de dois
  minutos, e uma falha nunca mantém o worktree.
- **`windows`** contém um `setup` ou um `teardown` usado no lugar dos outros no Windows.
- **`copy`** lista globs de arquivos a copiar da pasta do projeto para o novo
  worktree quando ele não os tem: os arquivos que o Git ignora, como o `.env`.
  `*` fica dentro de uma pasta, `**` atravessa pastas; um glob que nomeia uma pasta copia
  tudo nela. Um arquivo que o worktree tem nunca é sobrescrito, e links não são
  copiados.
- **`ports`** é um intervalo (ou uma porta). Cada sessão recebe dele uma porta própria,
  que nenhuma outra sessão ocupa e em que nada escuta, como a variável de
  ambiente `EDITORA_PORT`: o agente e todo comando que ele executa a veem, assim como
  a preparação, o teardown e o que você inicia pelo painel Executar da sessão. Diga
  ao seu servidor de desenvolvimento para escutar nela (`npm run dev -- --port $EDITORA_PORT`) e
  duas sessões podem rodar o app ao mesmo tempo.

Enquanto a preparação roda, a transcrição da sessão a mostra como um passo, a saída dela fica
no [painel Executar](#run) em **Em execução** (com **Registo** e **Parar**), e o
primeiro prompt espera. Quando ela termina, o prompt segue. Se ela falhar, a
transcrição diz isso com o código de saída e onde está a saída dela, e a sessão
começa mesmo assim. A preparação é parada depois de 30 minutos.

Esses são comandos do repositório, executados com os seus direitos, então o Editora não usa
nada do arquivo até que:

- **o projeto seja confiável**; se não for, o Editora pergunta primeiro, como o agente da
  sessão faria; e
- **você tenha aprovado exatamente este arquivo.** Na primeira vez que um worktree do projeto o usa,
  e de novo sempre que o arquivo muda, o Editora mostra os comandos, os globs e
  as portas e pergunta uma vez. **Rodar preparação** o aprova; **Cancelar** não executa nada,
  e o próximo novo worktree pergunta de novo.

O arquivo é sempre lido da pasta do projeto, nunca do worktree, então
um agente não pode mudar o que roda. Retirar a confiança de uma pasta também esquece a
aprovação dela.

### Remover um worktree

Quando você arquiva ou exclui uma sessão que tem um worktree, o Editora verifica o que o
worktree contém e pergunta. **Cancelar** é sempre o padrão.

- **Nada a perder** (nenhuma alteração não confirmada, nenhum commit só no ramo dele):
  **Remover worktree** remove a pasta e o ramo dela.
- **Ele contém trabalho**: a pergunta nomeia a pasta e o ramo e diz o que
  se perderia: alterações não confirmadas, commits que nenhum remoto tem, ou ambos. **Apagar
  worktree** remove a pasta e, com ela, as alterações não confirmadas. Um
  ramo com commits próprios é sempre mantido.

Em qualquer caso, a pergunta também nomeia os arquivos ignorados do worktree (como
`.env`), já que eles vão junto com a pasta.

Responda não e o worktree fica. Desfazer um arquivamento traz a sessão de volta, e
mantém o worktree se você desfizer antes de responder; um worktree já removido
continua removido. Antes de ele ir embora, o Editora guarda o estado do worktree, e abrir
a sessão de novo recria o worktree a partir dele. Se o ramo dele tiver avançado
enquanto isso, o worktree volta onde estava, em um HEAD destacado, e a
barra de status oferece fazer checkout do ramo.

Quando ainda não se confia na pasta do projeto, a primeira sessão em um worktree pergunta
uma vez se deve confiar no projeto e nos worktrees de agente dele; os worktrees criados
depois não perguntam nada.

### Limpar worktrees

**Sessão → Worktrees → Limpar worktrees…** (**Sessão: Limpar
worktrees…** na paleta de comandos) lista todos os worktrees de agente que o Editora criou,
em todos os projetos: a sessão dele (ou *sem sessão*, quando a sessão foi excluída),
o estado da sessão, o ramo, quando ele mudou pela última vez, o tamanho no disco e
o que removê-lo faria perder. A lista vai se preenchendo à medida que cada worktree é lido; os
tamanhos vêm por último. A linha abaixo da lista os soma.

- Os worktrees cuja sessão está arquivada ou não existe mais e que não têm nada a perder
  vêm marcados para você.
- Um worktree que contém trabalho (alterações não confirmadas, commits que nenhum remoto tem) nunca
  vem marcado para você, e a última coluna dele diz o que se perderia. Marque-o
  você mesmo e **Remover** pergunta mais uma vez, nomeando cada um.
- O worktree de uma sessão fixada ou em execução, ou um em que uma janela do IDE está aberta, é
  listado mas não pode ser marcado; passe o ponteiro sobre a linha dele para ler o motivo.

**Remover** remove os worktrees marcados um de cada vez, cada um do jeito que arquivar
remove um: o estado dele é guardado antes em um snapshot, e um ramo com commits
próprios é mantido. Uma linha abaixo da lista diz qual está saindo. **Cancelar**
durante uma remoção para depois do worktree em andamento. Espaço marca a linha
selecionada pelo teclado.

### O cabeçalho da sessão

Uma linha acima da transcrição diz onde a sessão trabalha:

- **Em um worktree**: o projeto, o ramo base → o ramo do worktree, e
  **+N −M**, as linhas adicionadas e removidas em relação à base, incluindo as alterações
  não confirmadas. Os números acompanham as edições do agente, um momento depois de elas assentarem.
- **Na pasta do projeto**: o projeto e o ramo dele.

Clique no ramo para copiar o nome dele; a barra de status diz isso. **Rever** abre o
[modo de revisão](#review-mode) sobre as alterações da sessão. O menu **Ramo** reúne
**Fazer commit…**, as formas de trazer o trabalho de volta, **Abrir PR…** (e **Corrigir checks** enquanto uma verificação do
pull request dela falha), Passar, e **Abrir worktree no IDE**, que abre
essa pasta em uma janela do IDE. Em uma sessão na pasta do projeto ele reúne
**Fazer commit…**, Passar e **Abrir projeto no IDE**. Quando a sessão tem um pull
request, o [banner](#pr) dele fica logo
abaixo desta linha.

Depois de um squash ou de um cherry-pick, os números contam só o que mudou desde então: o
trabalho comprimido já está na base. Um comando que não pode agir agora fica
acinzentado nos menus e na paleta, e a dica dele diz por quê. Quando a linha
é estreita, como na vista dividida, o ramo e o menu **Ramo** ficam; o
resto abre espaço, e **Rever** passa para o menu.

#### A trilha de entrega

Depois do estado da sessão, uma sessão em worktree mostra quanto o ramo dela já avançou
no caminho até o merge: **Trabalhando** · **Revisar** · **Com commit** · **PR aberta** ·
**Mesclada**. Os passos já percorridos ficam tingidos, o passo em que ela está agora fica preenchido,
os que ainda faltam ficam cinza.

- **Trabalhando**: o agente está trabalhando, ou ainda não alterou nada.
- **Revisar**: há arquivos alterados, e alguns não têm commit.
- **Com commit**: todo arquivo alterado tem commit no ramo.
- **PR aberta**: o pull request da sessão está aberto.
- **Mesclada**: o pull request dela foi mesclado, ou você fez o merge do ramo pelo
  cabeçalho.

Clique em **Revisar** ou **Com commit** para abrir o modo de revisão, e em **PR aberta** ou
**Mesclada** para abrir o [painel PR](#pr). Quando a linha é estreita, só o
passo atual fica. Uma sessão na pasta do projeto não tem trilha.

Antes de você fazer commit, um passo âmbar **Fora da tarefa** pode aparecer entre
**Revisar** e **Com commit**, com um número. Ele lista os arquivos que a sessão
alterou e que parecem não ter relação com o que lhe foi pedido, cada um com o motivo:

- **Lista de risco**: o caminho está no `.github/risk-paths.txt` do projeto, se ele
  tiver um (os cabeçalhos `[group]`, os globs e as linhas `!` dele).
- **Configuração de CI, build ou release**: workflows, `pom.xml`, `build.gradle`,
  `package.json`, `Makefile`, um `Dockerfile` e afins.
- **Arquivo de lock**: `package-lock.json`, `yarn.lock`, `Cargo.lock`, `go.sum` e
  os locks dos outros gerenciadores de pacotes.
- **Arquivo gerado**: arquivos minificados, source maps, código gerado, e
  qualquer coisa em `node_modules/` ou em um `dist/`, `build/` ou
  `target/` no nível de cima.
- **Só formatação**: a alteração é só de espaços em branco, como indentação,
  espaçamento ou quebras de linha.
- **Fora do plano**: o plano da sessão nomeia alguns dos arquivos alterados,
  mas não este.

Cada arquivo tem **Desfazer arquivo**, que o põe de volta como o ramo base o tem (com
**Desfazer** na barra de status), e **Manter**, que o oculta nesta sessão.
Um arquivo que a sessão criou não pode ser desfeito aqui; exclua-o se ele não
pertencer à tarefa. O passo só avisa: **Fazer commit** sempre funciona.

Ao lado dele, um passo âmbar **Deixados para trás** aparece quando
as alterações da sessão adicionaram comentários TODO, FIXME, XXX, HACK ou NOTE ou
testes ignorados (`@Disabled`, `@Ignore`, `it.skip(`, `pytest.skip(`, `t.Skip(`
e afins). Ele lê as alterações do ramo pelo Git, com ou sem commit, então
diz o mesmo depois que o Editora reinicia; linhas que o ramo base já tinha não
contam. Clique nele para ver a lista: uma linha abre a vista **Ramo** do painel Diff
nessa alteração, e **Pedir ao agente que os termine ou remova** coloca um prompt
com a lista na caixa de mensagem para você ler e enviar. O prompt pede ao
agente que mantenha um comentário NOTE que só explica algo. É só um
aviso: você ainda pode fazer commit, e a pergunta de **Fazer commit…** diz a mesma
contagem. O passo some quando não há nada deixado para trás. Um agente pode verificar a mesma lista
com a opção `added_by_session` da ferramenta `todo_scan`.

#### Mais pastas

Uma sessão da CLI do Claude Code pode trabalhar em mais pastas além da sua: uma biblioteca
ao lado do aplicativo, um repositório de documentação. Adicione-as em **Nova sessão** (**Pastas
extras → Adicionar…**) ou depois com **Adicionar pasta…** no menu **Ramo** ou em
**Sessão → Agente** (**Sessão: Adicionar pasta…** na paleta); **Sessão: Remover
pasta…** tira uma. Cada pasta passa antes pela confiança, perguntada como para a
própria pasta da sessão. O agente as recebe como `--add-dir` quando começa: a
CLI não consegue receber uma enquanto roda, então o agente de uma sessão inativa recomeça no
seu próximo prompt, e o de uma ocupada depois do turno dela. A dica do projeto no
cabeçalho as lista. Os outros agentes não têm como receber pastas extras pelo ACP,
então os comandos ficam acinzentados para eles, dizendo isso.

#### Ferramentas e servidores MCP

**Ferramentas e servidores MCP…** (o menu **Ramo**, **Sessão → Agente**, ou
**Sessão: Ferramentas e servidores MCP…**) abre um popover no cabeçalho: se
o agente tem as ferramentas próprias do Editora, depois cada servidor MCP que o agente informa,
com o estado dele: conectado, conectando, com falha (a dica diz por quê), precisa de
login, ou desligado. Para o Claude Code cada um tem uma chave **Ativado**; a CLI guarda a
chave para esta pasta, então as sessões seguintes aqui também começam com ela. Os outros agentes
não informam os seus servidores pelo ACP, e o popover diz isso.

### Fazer commit

**Fazer commit…** (no menu **Ramo**, no menu **Sessão** e na paleta
de comandos) faz o commit do que a sessão alterou, no seu próprio ramo: no
worktree dela, ou na pasta do projeto para uma sessão que trabalha ali. Ele não leva
nada de volta para a base e nunca faz push.

A pergunta lista os arquivos alterados, cada um marcado: desmarque um para deixá-lo
fora do commit. A mensagem de commit vem preenchida para você: o título da sessão
como primeira linha, depois o início da última resposta do agente. Altere-a
como quiser; abaixo dela, uma contagem diz o tamanho da primeira linha e vira um
aviso acima de 72 caracteres, onde o Git e as forjas a cortam. Se uma janela do IDE
tem alterações não salvas em arquivos dessa pasta, a pergunta diz isso: o commit
leva o que está no disco. Se as alterações da sessão adicionaram comentários TODO, FIXME, XXX, HACK
ou NOTE ou testes ignorados, a pergunta diz quantos, como o passo **Deixados para trás** da
trilha de entrega faz (na pasta do projeto: os que estão no que você está
commitando). É só um aviso: **Fazer commit** continua funcionando.

O commit executa os hooks do repositório, como um commit no IDE faz. Se um
hook pre-commit falha, nada recebe commit e uma janela mostra o que o hook
disse. O commit nunca faz amend de um commit e nunca pula os hooks. Ele fica acinzentado
enquanto o agente trabalha, e se um arquivo mudou enquanto a pergunta estava aberta,
nada recebe commit: olhe de novo e execute de novo. Depois, o **+N −M** do cabeçalho
e o [painel Diff](#diff) são lidos de novo. Você também pode fazer commit a partir do
[modo de revisão](#review-mode), com a mensagem que escreveu ali.

### Modo de revisão

**Rever** no cabeçalho da sessão (ou **Sessão: Rever alterações**, o **Revisar** do resumo
de um turno, ou **Abrir revisão** no painel Diff) coloca a revisão inteira
sobre o meio da janela. O painel lateral fecha enquanto isso; a
lista de sessões fica. Pressione **Esc**, clique em **Voltar** ou execute Rever de novo para voltar
à transcrição, com o painel lateral como estava.

![Modo de revisão: os arquivos alterados à esquerda, o diff com um comentário abaixo da linha dele, e o resumo, a mensagem de commit e Fazer commit, Enviar e Abrir PR à direita](/screenshots/docs/ade-review-mode.png "Modo de revisão em uma sessão em worktree.")

- **No topo**, o que comparar: o ramo, as alterações não confirmadas, as
  alterações do agente ainda não mantidas, ou um turno, como no [painel Diff](#diff). Um
  commit aberto a partir do [painel PR](#pr) mostra o que esse commit alterou, nomeado
  no topo. Ele é só para leitura: Manter, Desfazer, Marcar como revisado e os comentários
  não são oferecidos. Escolha um escopo no topo para sair dele.
- **À esquerda**, os arquivos alterados, cada um com `+` (novo), `−` (excluído) ou
  `●` (alterado), o seu `+N −M` e um visto depois de revisado. Digite no filtro para
  encontrar um; clique em um para mostrá-lo no diff.
- **No meio**, o diff, com números de linha. Manter, Desfazer, Marcar como revisado
  e as teclas deles são os do painel Diff. Para comentar uma linha, dê um clique duplo nela,
  ou pressione `C` (ou **Comentar** em um bloco) para a primeira linha alterada do bloco;
  escreva o comentário e pressione **Comentar** (`Ctrl+Enter`, `⌘↩` no macOS). Ele é
  um comentário de revisão, como no IDE, e aparece abaixo da linha dele.
- **À direita**, o que o agente disse que fez, e depois:
  - **Enviar N comentários ao agente**: todo comentário aberto nos arquivos da
    sessão, como um único prompt.
  - **Marcar tudo como revisado**: todos os arquivos listados.
  - **Mensagem de commit**: escrita para você a partir do título da sessão e da
    última resposta do agente. Edite-a como quiser; **Redigir de novo** a escreve de novo.
  - **Fazer commit…**, **Enviar…** e **Abrir PR…**: os mesmos do menu **Ramo**,
    cada um perguntando antes. Eles ficam acinzentados enquanto o agente trabalha, e Abrir
    PR depois que a sessão tem um pull request; o motivo aparece abaixo deles.

### Trazer o trabalho de volta

Em uma sessão em um worktree, o menu **Ramo** (e os comandos de **Sessão** com
os mesmos nomes) traz o trabalho de volta para o ramo base:

- **Fazer merge na base…** adiciona um commit de merge, ou um único commit **comprimido**. A
  pergunta oferece os dois e escolhe o que você escolheu por último para o projeto.
- **Cherry-pick para a base…** copia os commits do ramo para a base um a
  um, mantendo os autores.
- **Enviar ramo…** envia o ramo para o remoto dele, definindo o upstream na
  primeira vez, como faz o push do IDE.

Cada um pergunta antes, e a pergunta lista os commits, os arquivos que
mudam e onde o ramo base está em checkout: em lugar nenhum, em uma pasta limpa,
ou em uma pasta com alterações não confirmadas em outros arquivos, que ficam como
estão. As alterações não confirmadas no worktree recebem commit no ramo dele primeiro;
a pergunta diz isso, e **Enviar ramo…** as nomeia. A mensagem de commit delas é
um campo na pergunta, preenchido com o título da sessão: altere-a ali.
O commit de um squash começa com a mesma mensagem (com um commit de merge e
nada sem commit, o campo espera até você escolher o squash). Nenhum destes roda
enquanto o turno do agente roda, e se o worktree mudar enquanto a pergunta está
aberta, nada é aplicado: olhe de novo e execute de novo.

Nada nunca fica com merge pela metade. Se o merge ou um commit entrar em conflito, ou
a pasta onde a base está em checkout tiver alterações não confirmadas nos mesmos
arquivos, o Editora diz por quê e não muda nada: faça merge da base no ramo
primeiro (ou peça ao agente), ou faça commit dessas alterações lá.

Depois de um merge, o cabeçalho diz **Merge feito em** e a base, e a barra de status
oferece **Arquivar e remover worktree…**.

### Passar a sessão

Uma sessão pode passar entre a pasta do projeto e um worktree, nos dois sentidos, e continuar
lá com a mesma conversa:

- **Passar para um worktree…**, em uma sessão na pasta do projeto, cria um
  worktree e leva com ele as alterações não confirmadas do projeto. A pasta do
  projeto fica limpa.
- **Passar para a pasta do projeto…**, em uma sessão em um worktree, traz os
  commits e as alterações do worktree de volta para a pasta do projeto como alterações
  não confirmadas, para você revisar e fazer commit. A pasta do projeto precisa estar limpa, e
  as alterações não podem entrar em conflito com ela; caso contrário nada se move e a
  barra de status diz por quê. O worktree fica até você removê-lo.

Uma sessão só se move entre turnos, e só quando nenhuma janela do IDE tem arquivos não salvos
na pasta que ela deixa. Uma sessão com um agente que não seja o agente do Editora só pode
se mover antes do primeiro prompt: esses agentes guardam a sessão na pasta
em que começaram.

## O compositor

A caixa de prompt abaixo da transcrição é um único cartão arredondado. Nele, de cima para baixo:
o que você anexou, como chips; o campo ("Pergunte ao agente, ou digite @ para um
arquivo…"); depois uma fileira de chips:

- **+** abre um pequeno menu: **Anexar arquivos…**, **Anexar imagem…** e
  **Mencionar um arquivo** (que digita `@` para você).
- Antes do primeiro prompt, onde a sessão roda (veja
  [Onde uma nova sessão roda, no compositor](#where-a-new-session-runs-in-the-composer)).
- O agente da sessão. Uma sessão mantém o seu agente; inicie uma nova sessão para
  outro.
- O modelo e o modo, cada um um menu (veja
  [Modo e modelo](#mode-and-model)), e o esforço quando o agente oferece
  níveis (**Esforço: Alto**).

À direita da fileira ficam o anel de contexto (veja
[Contexto e uso](#context-and-usage)) e um botão redondo:

| O botão | Quando | Faz |
| --- | --- | --- |
| ↑ **Enviar** | nenhum turno roda | Envia o prompt (Enter) |
| ■ **Parar** | um turno roda e o campo está vazio | Para o turno (Esc); os prompts na fila esperam |
| **Na fila** (↑ com uma pequena pilha) | um turno roda e você digitou algo | Põe o prompt na fila (Enter); em uma sessão Claude Code configurada para enviar durante o turno, ele é **Enviar** e envia para dentro do turno |

Passe o ponteiro sobre o campo para ver as teclas dele:

| Tecla | Faz |
| --- | --- |
| Enter | Envia o prompt (**Enviar**); enquanto um turno roda, põe na fila (ou, em uma sessão Claude Code, envia para dentro do turno: veja [A fila](#the-queue)) |
| Shift+Enter | Uma nova linha |
| Esc | Para o turno em andamento (**Parar**); os prompts na fila esperam |
| `@` | Menciona um arquivo, um símbolo ou as alterações do Git |
| `/` | Os comandos próprios do Editora, depois os do agente |
| ↑ / ↓ | Os seus prompts anteriores nesta sessão (em um campo vazio) |

`Ctrl+Shift+J` (**Sessão → Ir para a mensagem**) põe o foco no compositor a partir de
qualquer lugar da janela. Quando a sessão roda em uma janela do IDE, o compositor diz
isso, e o que você envia vai para o agente dessa janela.

A caixa de prompt cresce com o que você escreve, até cerca de 40 % da coluna; um
prompt mais longo rola dentro dela.

Quando a fileira de chips é curta, por exemplo com um painel lateral aberto ou em um
lado da vista dividida, o chip do agente fica oculto; a linha da sessão na barra lateral
ainda nomeia o agente. **+**, os chips de modelo e de modo e o botão redondo
ficam inteiros.

### Menções, anexos e comandos

Como no painel do agente do IDE:

- Digite `@` para mencionar um dos arquivos ou símbolos da pasta da sessão, ou as alterações
  do Git dela; o agente recebe o que você menciona junto com o prompt. O primeiro `@` em uma
  pasta a lê, então uma pasta grande leva um momento; enquanto isso a lista diz
  **Procurando arquivos em** e a pasta. Uma sessão sem pasta não tem nada para
  mencionar: a lista diz isso, e você anexa arquivos em vez disso.
- Escolha **+ → Anexar arquivos…** ou **+ → Anexar imagem…**, cole arquivos ou uma
  imagem (uma captura de tela), ou solte arquivos ou uma imagem de um navegador web no campo
  para anexá-los. Uma imagem aparece como miniatura acima do campo (clique nela para vê-la
  inteira), qualquer outro arquivo como um chip; × ou Backspace em um campo vazio retira o
  último. O prompt na transcrição diz o que foi junto com ele, e mostra uma
  imagem anexada como miniatura.
- Digite `/` para ver primeiro os comandos próprios do Editora: `/new` (uma nova sessão), `/side`
  (uma sessão paralela a partir desta), `/model`, `/mode`, `/review` e `/undo`
  (as alterações do último turno), `/rewind` (até um prompt anterior) e `/copy` (a
  última resposta). Os comandos próprios do agente vêm depois (o `/compact` do Claude Code,
  por exemplo). Até o agente ter começado e oferecido os dele, a última linha da lista diz
  isso.
- ↑ em um campo vazio traz de volta os seus prompts anteriores nesta sessão.

### A fila

Digite enquanto o agente trabalha e o botão redondo vira **Na fila**: pressione-o
ou Enter e o prompt espera em uma fila acima do cartão, uma linha compacta cada
(o prompt cortado em uma linha; passe o ponteiro sobre ele para vê-lo inteiro). Ele vai quando o turno
termina, um de cada vez, em ordem. Cada prompt na fila tem
**Enviar agora** (para o turno e envia este primeiro), **Editar** (de volta para o
campo) e **Remover**.

**Enviar durante o turno.** Em uma sessão Claude Code, um prompt na fila também tem
**Enviar durante o turno** enquanto um turno roda. O prompt vai para o agente na hora,
sem pará-lo: o agente o recebe no passo seguinte (depois da ferramenta que
está executando, por exemplo) e o turno continua com ele. A transcrição o mostra como o seu
prompt, marcado **Enviado durante o turno**, e a resposta do agente vem depois dele. O que
você anexou ou mencionou vai junto, como em qualquer prompt. Se o turno terminar
antes de o agente recebê-lo, o prompt volta para a frente da fila e é
enviado como o turno seguinte. Um prompt enviado durante um turno faz parte desse turno: rebobine
até o prompt do próprio turno para desfazê-lo. Pelo teclado, **Sessão: Enviar o
primeiro prompt da fila durante o turno** na paleta de comandos faz o mesmo para o
primeiro prompt da fila.

Para que Enter faça isso com todo prompt que você envia enquanto um turno roda, defina
**Configurações → Agente de IA → Sessões do ADE → Enquanto um turno está em execução, Enter** como **Envia-o durante o
turno** (o padrão é **Põe o prompt na fila**). Os outros agentes não têm como receber
um prompt durante um turno: os prompts na fila deles não têm **Enviar durante o turno**,
a dica de **Enviar agora** diz por quê, e Enter sempre põe na fila.

**Parar** (o botão redondo com o campo vazio, ou Esc) pausa a fila: o turno termina, os prompts na fila ficam,
e **Fila pausada** aparece acima deles; nada é enviado. Um turno que falha também pausa
a fila, já que o que você pôs na fila pode depender dele. Para continuar, pressione **Enviar
agora** em um prompt, o que o envia e depois o resto, ou envie um novo prompt pelo
campo, que vai primeiro e a fila vem depois. **Editar** e **Remover** funcionam
enquanto ela está pausada.

Se o agente parou, a fila espera por você: **Enviar agora** põe o prompt
de volta no campo e inicia o agente de novo, e Enter o envia.

A fila é guardada com a sessão. Feche o ADE (ou o Editora) com prompts
na fila e eles estão de volta quando você abre a sessão de novo, pausados sob
**Fila pausada**: nada segue sozinho depois de reiniciar. Os prompts que você enviou
também são guardados, então **Up** em um campo vazio ainda os recupera.

### Compactação e Decisões

Quando o contexto do agente se enche, o agente o *compacta*: ele resume a
conversa até ali e continua a partir do resumo. A transcrição mostra onde
isso aconteceu com um divisor: **Contexto compactado** (ou **Contexto compactado
com /compact** quando você pediu), com quantos tokens o contexto tinha
antes e quando. O Claude Code e o agente do Editora informam isso.

Um resumo pode perder o que você decidiu. Por isso a sessão mantém uma lista curta de
**Decisões** própria:

- as respostas que você deu às perguntas do agente,
- os planos que você aprovou ou devolveu,
- as ferramentas que você permitiu de vez (**Permitir sempre**) ou recusou,
- e qualquer mensagem sua que você fixar: passe o ponteiro sobre um prompt seu e pressione
  o botão de fixar na linha abaixo dele (ou clique nele com o botão direito e escolha
  **Fixar em Decisões**).

Depois de uma compactação, o próximo prompt que você envia leva a lista ao agente
uma vez, antes das suas palavras, e uma linha abaixo do seu prompt diz isso. O prompt
seguinte vai sozinho. A lista guarda as decisões mais recentes dentro de 2.000
caracteres; uma mensagem longa é cortada ao ser fixada. Ela é guardada com a sessão,
então também sobrevive a fechar o ADE.

O painel [Plano](#plan) mostra a lista abaixo do plano, com o que foi cada
decisão; **×** retira uma.

### Contexto e uso

Ao lado do botão redondo, um pequeno anel se preenche à medida que a sessão usa a janela de
contexto do agente, em âmbar a partir de 80 % e em vermelho a partir de 95 %; a dica dele tem a fração,
os tokens e quanto a sessão custou, quando o agente informa.

Clique no anel, ou execute **Sessão: Mostrar uso do contexto** (Sessão → Agente), para
ver o que preenche a janela. Com o Claude Code você tem uma barra e uma linha por parte,
como o comando `/context` dele as lista: o prompt de sistema, as ferramentas de sistema, as ferramentas
MCP, os arquivos de memória, as skills, as mensagens, a reserva mantida livre para compactar
e o espaço livre, cada uma com os seus tokens e a sua fração. Uma sessão nova as mostra
antes do seu primeiro prompt, e elas são lidas de novo depois de cada turno. Os outros
agentes informam só o total. Pressione Esc ou clique em outro lugar para fechá-lo.

### Limites de uso do Claude

Com o Claude Code, o pé da barra lateral mostra quanto do seu plano Claude
está usado, como faz o Claude Code Desktop: o **limite de 5 horas** (*5 h*) e o
**limite semanal** (*Semana*), cada um como uma fração. Esses são os limites do Claude, não das
sessões do ADE. Clique nele, ou pressione Enter sobre ele, para ver uma linha por limite com a
barra dele e quando ele se renova, a hora em que os números foram lidos, e se o uso
extra está ligado.

Passado um limiar de aviso, os números ficam âmbar e, em uma sessão Claude Code,
uma linha acima do compositor diz quanto de qual limite está usado e quando ele
se renova ("Plano Claude: 91% do limite semanal usado"); no limite eles ficam
vermelhos e a linha diz que o limite foi atingido ("Plano Claude: limite de 5 horas
atingido"). As sessões de outros agentes não mostram essa linha: os limites são do Claude.

Os números vêm com as próprias respostas do Claude Code, então o Editora não pede nada mais
à sua conta para obtê-los. Eles aparecem assim que uma sessão Claude Code ou uma ação de IA tiver
respondido desde que o Editora iniciou, e os outros agentes não acrescentam nada a eles.

### Modo e modelo

Na fileira de chips do compositor, dois chips mostram o **modelo** e o **modo** da sessão. O modo
diz até onde o agente pode ir sem perguntar: no Claude Code, **Perguntar** pergunta
antes de cada alteração e de cada comando, **Editar** altera arquivos sem perguntar,
**Plano** só examina e planeja, e **Auto** decide cada permissão por conta própria.
Outros agentes listam os seus próprios modos e modelos. Clique em um chip, ou vá até ele com Tab e
pressione Espaço, para escolher outro; o chip acompanha quando o agente muda por
conta própria (depois que você aprova um plano, por exemplo).

- **Escolher modo…** (`Ctrl+Alt+.`, `⌥⌘.` em um Mac) e **Escolher modelo…** abrem as
  mesmas opções em um seletor; **Próximo modo** (`Ctrl+Alt+Shift+M`, `⌥⇧⌘M`) passa para
  o modo seguinte, como Shift+Tab faz no Claude Code. Eles ficam em **Sessão →
  Agente**. O próprio Shift+Tab continua movendo o foco para trás.
- Um modo que pula os pedidos de aprovação (Auto, bypass) aparece em âmbar com ⚠: o
  agente age sem perguntar a você.
- Quando o agente oferece um nível de raciocínio, um terceiro chip, **esforço** (ele diz
  **Esforço: Alto**, por exemplo), o escolhe.
  Para o Claude Code ele lista os níveis que o modelo da sessão aceita (**Baixo**,
  **Médio**, **Alto**, **Muito alto**, **Máximo**), depois de **Padrão**, o nível próprio do Claude
  Code para o modelo. Uma escolha vale a partir da próxima requisição do agente, e a
  sessão a mantém: quando você a reabre, o Claude Code começa no
  mesmo nível.
- Um modo ou modelo que o agente usa mas não lista aparece como o do próprio agente.
- Cada sessão mantém o seu próprio modo e modelo, nos dois lados da vista dividida,
  e depois que você sai e inicia o Editora de novo.
- Uma sessão cujo agente está em repouso ([inativa](#idle-sessions)) ainda oferece o que
  o agente dela ofereceu por último; a sua escolha vale quando o agente volta, antes de
  o seu próximo prompt chegar a ele.
- Quando não há nada para escolher (o agente não oferece modos, ou ainda não rodou
  e o Editora não sabe nada dele), o chip fica acinzentado e a dica dele diz
  por quê.

Na transcrição, Page Up e Page Down rolam, e `Ctrl+Home` e
`Ctrl+End` (`⌘` em um Mac) vão para o início e o fim. Rolar para cima faz a
transcrição parar de seguir o texto novo; voltar ao fim, ou enviar um prompt,
a faz seguir de novo. Enquanto você lê mais acima e chega mais texto, **↓ Mais recente**
aparece no canto inferior direito; ele fica âmbar, **↓ Esperando por você**, quando uma
permissão ou um plano espera por você, e a vista fica onde você está lendo.
Clique nele, ou pressione Enter sobre ele, para ir ao fim. Uma sessão muito longa mantém
os turnos mais novos à vista; a primeira linha dela então diz que os anteriores não são mostrados,
e **Pesquisar nas sessões** os encontra no log.

#### Turnos

Cada turno de uma sessão se lê em quatro partes, em uma coluna mais ou menos da largura de uma
página:

1. **O seu prompt**, como um balão à direita.
2. **O que o agente fez**, como uma linha. Enquanto o turno roda, a linha abaixo
   da transcrição diz o que o agente está fazendo agora, há quanto tempo o turno está rodando
   e quantos passos deu (*Editando README.md · 0:07 · 3 passos*), ou
   *Esperando por você* enquanto uma permissão ou um plano espera a sua resposta. Quando
   o turno termina, a linha diz o que ele fez, por exemplo *Trabalhou 41 s · leu 3
   arquivos · executou `mvn test` · editou 1 arquivo*. Clique na linha, ou vá até ela com Tab e
   pressione Enter ou Espaço, para ver as chamadas de ferramentas, os pensamentos e os subagentes do agente
   abaixo dela; faça de novo para recolhê-los.
3. **A resposta do agente.**
4. **Um rodapé**: um chip para cada arquivo que o turno alterou, com as linhas adicionadas
   e removidas, depois **Revisar**, **Desfazer**, se a alteração foi verificada (veja
   [Verificado ou não verificado](#checked-or-not-verified)), quanto tempo o turno
   levou, e um botão de copiar para a resposta. Clique em um chip para ver a alteração desse
   arquivo neste turno no painel [Diff](#diff).

Quando um dos passos do agente falhou, a linha mostra ✗ e diz isso, e os
passos ficam abertos no que falhou. Para ver os passos de todos os turnos abertos, enquanto
ele roda e depois, ligue **Sempre expandir o trabalho do agente** em **Configurações →
Agente de IA → Sessões do ADE**. **Visualização da transcrição Cada passo** também os mostra todos
abertos.

Um prompt longo (mais de 15 linhas ou 2.000 caracteres) mostra as primeiras linhas, com
**Mostrar o prompt inteiro** abaixo, e **Recolher o prompt** o recolhe de novo.

O link de um arquivo na transcrição (no cartão de uma ferramenta ou em uma resposta) mostra esse arquivo
no painel [Diff](#diff) quando o agente o alterou e você ainda não o
revisou; qualquer outro arquivo abre em uma janela do IDE. Shift+clique, ou Shift+Enter,
sempre o abre em uma janela do IDE. Um turno que alterou muitos arquivos mostra os
oito primeiros chips no rodapé, depois **+N mais**, que mostra o resto.

O código na transcrição aparece com as cores de sintaxe do tema do seu editor: as linhas que um
cartão Write ou Edit mostra (na linguagem do arquivo, inclusive as linhas removidas, cada uma ainda
marcada com `+` ou `-`), um bloco de código em uma resposta (pela etiqueta de linguagem; um sem
etiqueta só quando é claramente JSON, XML ou HTML), e a saída de uma ferramenta quando ela é
JSON, XML ou HTML. Todo o resto fica simples, e o mesmo vale para um bloco muito longo
até ele estar completo.

Aponte para um prompt ou uma resposta (ou vá até ele com Tab) para mostrar a linha abaixo dele: quando
foi enviado (aponte para a hora para ver a data completa), **Copiar**, e em um prompt
**Copiar para o compositor** (põe o texto dele no compositor, depois do que você
escreveu) e **↶** (veja [Rebobinar até um prompt](#rewinding-to-a-prompt)). Uma
sessão aberta de novo mantém as horas; uma que o agente reproduziu de novo as mostra para
os prompts que consegue associar.

Enquanto um turno roda, a lista de tarefas atual do agente fica fixada acima da transcrição
(*Tarefas · 2 de 4*), e ela se recolhe em uma linha quando o turno termina.

Quando o agente tem um plano para você aprovar, a transcrição o mostra em um
**cartão de plano**: o próprio plano (as primeiras 20 linhas, cortadas onde termina um parágrafo, um
item de lista ou um bloco de código, com **Mostrar o plano inteiro** para um mais longo
e **Recolher o plano** para recolhê-lo de novo), depois **Implementar**, **Só aprovar**, **Rejeitar**
e **Abrir plano**. Um agente que pergunta com as suas próprias palavras, como o Claude Code faz,
tem essas respostas em **Mais**. Um plano escrito no modo de plano é a resposta
logo acima do cartão. Depois que você responde, os botões somem e o cartão diz o que
foi feito do plano (*o agente executa-o*, *o seu próximo prompt inicia o
trabalho*, *Plano rejeitado*); o plano fica ali para ser lido de novo. O plano espera até você
respondê-lo, mesmo enquanto você olha outra sessão, e o agente não é parado
nesse meio tempo. Escolher outro modo no compositor também conta como resposta. Cada turno que alterou arquivos termina com um resumo: **Manter
tudo** marca todos os arquivos como revisados, **Revisar** abre o painel [Diff](#diff) nesse
turno, **Desfazer** devolve os arquivos do turno ao que eram (depois de perguntar, e nomeando os turnos
posteriores que alteraram os mesmos arquivos: um arquivo aberto recebe uma edição que pode ser desfeita, um
arquivo fechado é gravado no disco com uma cópia no Histórico local feita antes), e
**Salvar tudo** salva os arquivos que uma janela do IDE
tem abertos com alterações não salvas.

#### Verificado ou não verificado

Um turno que alterou código diz no rodapé se o agente verificou a
alteração depois da sua última edição:

- **✓ Verificado**: um build, um teste, os diagnósticos ou uma verificação no navegador rodaram depois da
  última edição e passaram.
- **✗ Verificações falharam**: a última dessas verificações falhou.
- **○ Não verificado**: o código mudou e nenhuma verificação rodou depois.

Um turno que não alterou nada, ou só documentação (Markdown, texto, um README),
não mostra chip. O Editora lê as próprias chamadas de ferramentas do turno: comandos como
`mvn test`, `npm test`, `pytest`, `go test`, `cargo test`, `gradle test` ou
`make test`, e as ferramentas **test_results**, **get_diagnostics** e de navegador
do Editora. Aponte para o chip para ver em que verificação ele se baseia.

Quando a resposta do agente diz que o trabalho está feito (*os testes passam*, *corrigido*, *pronto*)
mas o chip diz **Verificações falharam** ou **Não verificado**, o chip passa para a
cor de destaque e o resumo oferece **Pedir ao agente para verificar**. Ele coloca uma
mensagem no compositor pedindo ao agente que rode as verificações, ou que olhe a
que falhou. Nada é enviado até você enviar, e nada espera por isso:
o chip só informa você. O comando **Sessão: Pedir ao agente para verificar** na
paleta de comandos faz o mesmo.

### Rebobinar até um prompt

Aponte para um dos seus prompts na transcrição e pressione o botão **↶** na
linha abaixo dele, ou clique nele com o botão direito e escolha **Rebobinar até aqui…**, para desfazer o que o agente fez a partir
desse prompt. Pelo teclado, pressione a tecla Menu ou Shift+F10 na
transcrição: isso abre esse menu para o prompt mais novo na tela, ou para o cartão
ao qual você foi com `Alt+↑` e `Alt+↓`. **Sessão → Plano e turno → Rebobinar…** faz o mesmo para qualquer
prompt: lista os prompts que você ainda pode rebobinar, do mais novo para o mais antigo, para você
escolher um.

- Os arquivos que o turno desse prompt e todos os turnos posteriores alteraram voltam a como
  estavam antes desse turno. Os arquivos que o agente não alterou não são tocados.
- Primeiro uma pergunta lista todos os arquivos, nomeados a partir da pasta da sessão, e o que
  acontece com cada um. Nada muda até você escolher **Rebobinar e editar**.
- Um arquivo que você editou depois que o agente o deixou volta à cópia do Histórico local
  de antes desse turno, e a pergunta diz que as suas edições desde então são
  substituídas. Um arquivo que o agente criou fica para você excluir.
- Um arquivo aberto é restaurado como uma edição que você pode desfazer. Um arquivo fechado recebe uma
  cópia no Histórico local primeiro.
- Em um repositório Git, o Editora também tira um instantâneo dos arquivos da sessão quando
  cada turno começa. Um arquivo que o agente alterou sem o Editora ver (com um
  comando de shell como `sed -i` ou `npm install`, ou um agente que grava arquivos
  por conta própria) volta a esse instantâneo, e um arquivo que ele criou nesses turnos é
  removido. Arquivos ignorados (os do `.gitignore`) não entram nos instantâneos e
  ficam como estão. Os instantâneos nunca tocam no seu ramo, nas suas alterações
  preparadas ou no seu stash, e são excluídos quando você arquiva ou exclui a
  sessão.
- Os prompts rebobinados são marcados com **↶ Rebobinado**, e o primeiro volta
  para o compositor, para você editá-lo e enviá-lo de novo.
- Se alguns arquivos não puderam ser restaurados (um em que você digitou nesse meio tempo), a
  transcrição diz quais, e os prompts não são marcados: execute **Rebobinar até
  aqui…** de novo para o resto.

**Em uma sessão Claude Code**, a pergunta oferece duas respostas:

- **Arquivos e conversa** (o padrão) restaura os arquivos e faz o
  agente recuar também: ele esquece esses turnos, como se não tivessem rodado. A
  transcrição diz **A conversa do agente também recuou**. Uma sessão cujo
  agente foi dispensado enquanto estava inativo é rebobinada quando é retomada.
- **Somente arquivos** restaura os arquivos e deixa o agente lembrando dos turnos,
  como com os outros agentes.

**Com os outros agentes** (e com **Somente arquivos**), o agente não esquece esses
turnos: esses agentes não têm como desfazê-los. O seu próximo prompt diz a ele
quais arquivos foram restaurados, e essa nota aparece abaixo do prompt. Enquanto um turno roda, **↶** fica acinzentado e a dica dele diz por quê: pare
o turno primeiro, ou deixe-o terminar. Um prompt que rodou antes de a sessão ser aberta
nesta janela (um que o log dela ou o agente dela mostra de novo) não tem **↶**: o Editora não
tem registro do que ele alterou.

### Editar um prompt e executá-lo de novo

**Editar e executar de novo…** na linha de um prompt (ou no menu do botão direito dele) faz uma rebobinagem
e um novo prompt em um só passo. O cartão do prompt vira um editor com
o texto dele. Altere-o e pressione **Enter** (**Shift+Enter** começa uma nova linha,
**Esc** devolve o cartão). Nada é rebobinado até você pressionar Enter.

- Os arquivos voltam como **Rebobinar até aqui…** os põe de volta. Quando algum arquivo
  mudaria, a mesma lista de arquivos é mostrada primeiro; quando nenhum mudaria, nenhuma
  pergunta é feita.
- Em uma sessão Claude Code a conversa do agente também volta: não há
  escolha a fazer, já que executar um prompt de novo significa que o turno dele nunca aconteceu. Com
  outros agentes, o prompt editado leva a nota que diz o que foi posto de
  volta, e a linha abaixo do editor diz isso.
- Se os arquivos não puderem voltar, ou você responder não, o texto editado espera no
  compositor, sem ser enviado.

### Bifurcar uma sessão a partir de um turno

**Bifurcar daqui** na linha de um prompt (ou **Bifurcar daqui** no menu do botão direito
dele) inicia uma nova sessão como esta estava quando esse turno terminou. Ela é oferecida
assim que o turno terminou.

- Em um repositório Git a nova sessão recebe um worktree próprio, criado a partir do
  ramo em que esta sessão trabalha. Os arquivos dele ficam como eram no fim
  desse turno (a partir do instantâneo do turno), mostrados como alterações sem commit. Alterações
  feitas depois, aqui ou por turnos posteriores, não entram na bifurcação. Sem um instantâneo
  desse turno, o worktree tem o último commit do seu ramo, e a transcrição diz
  isso. Fora de um repositório Git a bifurcação trabalha na mesma pasta.
- Em uma sessão Claude Code o agente da nova sessão começa com a conversa desta
  sessão até o fim desse turno, como se fosse dele. Outros agentes não conseguem
  copiar uma conversa: os prompts e respostas anteriores (os últimos 6.000
  caracteres deles) vão com o seu primeiro prompt como uma nota, e a transcrição diz isso.
- A bifurcação espera pelo seu primeiro prompt, com o mesmo agente, modelo e modo.

### Os botões do resumo

Quando um turno termina, o rodapé dele fecha a transcrição. Acima do rodapé do último
turno, um resumo diz o que o rodapé não diz: que o turno falhou, quantas das
tarefas dele estão concluídas, e como você respondeu ao plano dele. O próximo prompt remove o
resumo; cada turno mantém o seu rodapé.

Todo botão do cartão de plano e do rodapé também é um comando na
paleta de comandos e no menu **Sessão**: **Implementar o plano**, **Só aprovar
o plano**, **Rejeitar o plano…**, **Abrir o plano**, **Revisar o último
turno**, **Desfazer o último turno…** e **Tentar de novo o turno falhado**. A paleta também
tem **Executar a ação 1 do resumo** e **Executar a ação 2 do resumo**, o primeiro
e o segundo botões do resumo (o **Revisar** e o **Desfazer** do último turno quando o agente
não oferece nenhum próprio). **Implementar o
plano** (`Ctrl+Alt+Shift+I`) e **Rejeitar o plano…** (`Ctrl+Alt+Shift+X`) têm
teclas; os outros não têm teclas próprias, e você pode atribuir algumas no seu
[mapa de teclas](/docs/keymaps). Enquanto um
cartão não aparece, os comandos dele ficam acinzentados e dizem por quê.

Em vez disso, um agente pode oferecer uma pergunta e até dois botões próprios. Ele
faz isso terminando a resposta com um comentário que a transcrição não mostra:

```text
<!-- editora:ask {"question": "Run the tests now?", "buttons": [
  {"label": "Yes, run them", "reply": "Yes, run the tests."},
  {"label": "Open Diff", "command": "tool.adeDiff"}]} -->
```

Aponte para um botão para ver o que ele envia ou abre. Um botão **reply** cujo
texto é o próprio rótulo o envia como o seu próximo prompt. Um cujo texto diz mais do que
o rótulo põe o texto no compositor em vez disso, para você lê-lo e pressionar
Enter. Um botão **command** mostra um dos painéis laterais: Diff
(`tool.adeDiff`), PR (`tool.adePr`), Executar (`tool.adeRunTest`), Plano, Terminal,
Arquivos ou Problemas. Ou abre um destes, exatamente como a entrada de menu dele faz:

| Comando | Botão | O que ele abre |
| --- | --- | --- |
| `ade.commit` | Fazer commit… | A pergunta de [commit](#committing) |
| `ade.openPr` | Abrir PR… | A pergunta [Abrir PR](#pr) |
| `ade.session.merge` | Fazer merge na base… | A pergunta [Fazer merge na base](#taking-the-work-back) |
| `ade.pr.fixChecks` | Corrigir checks | Um prompt sobre as verificações com falha, no compositor, não enviado |
| `ade.archiveSession` | Arquivar sessão | Arquivar, com Desfazer na barra de status |
| `ade.newSideSession` | Nova sessão paralela… | O diálogo [Nova sessão paralela](#side-sessions) |

Cada um destes pergunta a você antes de qualquer coisa mudar, e o botão mostra
o nome que o próprio Editora dá a ele, seja qual for o nome que o agente usou. Um que não pode agir
agora (o agente ainda está trabalhando, a sessão não tem pull request ou não tem
worktree) fica acinzentado, e apontar para ele diz por quê. Por exemplo, um agente que
terminou uma correção pode encerrar com:

```text
<!-- editora:ask {"question": "Commit the fix?", "buttons": [
  {"label": "Commit", "command": "ade.commit"},
  {"label": "Open Diff", "command": "tool.adeDiff"}]} -->
```

A caixa mostra qualquer outro comando como texto simples e nunca o executa: Push,
Cherry-pick e Delete nunca são botões. Os agentes no ADE que usam
as ferramentas do Editora são informados sobre esses botões. Para os outros agentes, peça-os
no `AGENTS.md` ou no `CLAUDE.md` do projeto.

## Subagentes

Alguns agentes passam partes de uma tarefa a subagentes (a ferramenta `Agent` do Claude Code, por
exemplo), um ou vários ao mesmo tempo, às vezes em segundo plano. Cada um é um
cartão na transcrição onde o agente o iniciou, recolhido:

- O cabeçalho dele diz **Agente**, o nome do subagente e o que ele faz (omitido quando
  o nome já começa com isso), quantos passos ele deu e quanto tempo
  trabalhou. O tempo que passou esperando a sua resposta não é contado.
- Enquanto ele roda, a linha abaixo do cabeçalho mostra o passo mais recente, e **Parar**
  para só esse subagente (quando o agente permite); um leitor de tela ouve
  *Parar o subagente* e o nome dele.
- Quando ele termina, a linha mostra o início do relatório dele, a resposta que o agente
  recebeu de volta.

Clique no cabeçalho, ou pressione **Enter** ou **Espaço** sobre ele, para abrir o cartão;
**Right** o abre e **Left** o recolhe. Aberto, ele lista os passos próprios do subagente
abaixo dele, recuados, e uma linha recolhida **Mensagens** com o que ele escreveu,
mostrado como texto formatado. Quando ele termina, o cartão aberto termina com o **Relatório** dele,
os longos recolhidos, e **Copiar** no cartão copia o relatório.
Na transcrição, leve o teclado até um cartão com `Alt+↑` e `Alt+↓`, depois
use as mesmas teclas. Os passos de um subagente nunca aparecem como os do próprio agente.

O painel do agente da janela do IDE mostra o mesmo cartão, só recolhido, com **Mostrar
os passos no ADE**, que abre o ADE.

## Aprovações

Quando o agente quer executar um comando, alterar um arquivo ou usar uma ferramenta que precisa de
permissão, a sessão mostra **!** e o pedido se acopla no topo do
compositor, em âmbar, até você responder: *Permitir `mvn test`?*, com **Permitir uma vez**,
**Permitir…** e **Rejeitar**. Quando um dos subagentes do agente pede (a ferramenta
`Agent` do Claude Code, por exemplo), a linha abaixo dele nomeia o subagente:
*Subagente “Check the tests”*. Com vários esperando, a área acoplada mostra o mais antigo
e diz *1 de 3 aguardando*; ↑ e ↓ (ou as pequenas setas da área) passam de um para
outro. Escolha por quanto tempo a resposta vale:

- **Permitir uma vez** (ou Enter no compositor vazio): só este pedido.
- **Permitir… → Permitir nesta sessão**: até o agente desta sessão parar (o agente
  sai, você arquiva a sessão ou fecha a janela). As outras sessões continuam perguntando.
- **Permitir… → Permitir sempre neste projeto**: para toda sessão neste projeto, tanto no ADE
  quanto nas janelas do IDE.

Para um comando, uma resposta lembrada cobre o programa e o subcomando dele
(permitir `git status` não permite `git push`); o menu **Permitir…** diz o que ela
cobre. **Rejeitar**, ou Esc na área acoplada, nega desta vez. Para rejeitar
com um motivo, digite-o no compositor enquanto o pedido está acoplado e pressione
Enter: o pedido é negado e o que você escreveu vai para o agente como o seu próximo
prompt. Onde o pedido foi feito, a transcrição mantém uma linha que diz
o que foi pedido, como você respondeu e quando (*✓ `mvn test` permitido uma vez ·
14:02*). As regras são as mesmas do IDE, cujo painel Agente de IA mostra o
pedido como um cartão: veja a página [Agente de IA](/docs/ai#ai-agent).

**Agente: Permitir** (`Ctrl+Alt+Y`), **Agente: Permitir nesta sessão**
(`Ctrl+Alt+Shift+Y`) e **Agente: Rejeitar** (`Ctrl+Alt+X`) respondem ao pedido em espera mais antigo
da sessão aberta, tanto no ADE quanto em uma janela do IDE. Um pedido
respondido em uma janela aparece como respondido na outra.

Para retirar uma resposta "Sempre", abra **Configurações → Agente de IA → Solicitações sempre
permitidas** (a partir de uma janela do IDE) e use **Remover** nela; o agente pergunta de novo.

### Ações para fora

Alguns comandos vão além da sua máquina: fazer push de um ramo, abrir ou fazer merge de
um pull request, criar uma release, publicar um pacote, fazer deploy, enviar
e-mail. No ADE eles sempre perguntam antes, **em todos os modos, inclusive o Auto**,
e mesmo quando uma resposta anterior teria permitido o comando. O pedido
se acopla como de costume, com uma linha abaixo dele que diz que tipo de ação é:
*↗ Ação para fora: pushes para outros branches*. O menu **Permitir…** dele oferece
**Permitir sempre pushes para outros branches neste projeto** (ou a classe em que o
comando está) em vez de "nesta sessão"; **Configurações → Agente de IA →
Solicitações sempre permitidas** a lista, e **Remover** a retira.

Fazer push do próprio ramo da sessão (o do worktree dela, como em
`git push -u origin HEAD`) não pergunta. Um push para qualquer outro ramo pergunta, assim como
`git push origin HEAD:main`, um push forçado, uma tag, ou qualquer push de uma sessão
que trabalha na pasta do projeto em vez de no seu próprio worktree.

O Editora lê cada linha de comando, inclusive comandos encadeados, mas não o que um
script ou alias executa. O Claude Code, o agente do Editora e os agentes que perguntam
antes dos seus comandos são retidos no cartão. Um agente que executa os seus comandos
sem perguntar não é parado: o turno mostra uma linha em vez disso, *↗ Ação para fora
executada sem perguntar (pull requests, issues e releases): gh release
create v1.0.0*.

### Perguntas do agente

O Claude Code às vezes pede que você escolha antes de continuar: que abordagem
seguir, que arquivos cobrir. As perguntas dele se acoplam no topo do compositor (no
painel Agente de IA do IDE elas são um cartão), e a sessão espera por você exatamente como faz para
uma permissão: **!** na barra lateral, **Precisa de você**, uma notificação, **Ir para a próxima
à sua espera** e **↓ Esperando por você** contam todos com ela.

O cartão traz de uma a quatro perguntas, cada uma sob um título curto. Escolha uma
resposta, ou quantas quiser onde o cartão diz **Escolha quantas quiser**; ou
escolha **Outra** e digite a sua. Quando o agente enviou uma pré-visualização com as
opções, a pré-visualização da opção em que você está aparece abaixo delas.

- ↑ e ↓ passam de opção em opção, Espaço escolhe ou marca aquela em que você está,
  e Enter a escolhe e passa para a próxima pergunta, ou responde quando todas as
  perguntas têm resposta. **Responder** faz o mesmo com o mouse.
- Esc, **Recusar** ou **Agente: Rejeitar** diz ao agente que você não vai responder;
  ele continua sem as respostas. **Agente: Permitir** nunca responde a uma pergunta.
- Enter no compositor vazio, ou `Alt+↑` e `Alt+↓` na transcrição, põem
  você na primeira opção. Um texto digitado no compositor e enviado recusa as
  perguntas e vai para o agente como a sua resposta.
- Um conjunto longo de perguntas deixa a área acoplada mais alta, até cerca de 40% da
  transcrição, e rola dentro dela.

Onde o agente perguntou, a transcrição mantém uma linha com o que você escolheu,
*✓ Respondida: Color: Blue · Tests: Unit, FX*. Uma sessão fechada a mostra do
mesmo jeito.

### Quando o agente parece travado

Um agente às vezes anda em círculos: executa o mesmo comando de novo e
de novo, ou lê e pesquisa sem chegar a lugar nenhum. O ADE observa as chamadas de ferramentas de todo
agente enquanto um turno roda, e a sessão **parece travada** quando o
agente faz:

- a mesma chamada (a mesma ferramenta com os mesmos argumentos) três vezes,
- a mesma chamada e ela falha três vezes, ou
- vinte chamadas seguidas que não alteram nenhum arquivo e não leem nenhum arquivo que ele não tivesse
  lido antes.

O ADE nunca para o turno por você. A sessão mostra **!** com *Parece
travado* na barra lateral, conta como esperando por você (**Precisa de você**, **Ir para a próxima
à sua espera** e a contagem de espera), e um cartão se acopla no topo do compositor:

- **Cutucar** diz ao agente o que ele está fazendo e pede que tente outra
  coisa. O Claude Code recebe a nota no turno que está rodando; qualquer outro agente a recebe
  como o seu próximo prompt, na fila, quando o turno termina.
- **Deixar continuar** oculta o cartão e volta a observar o turno a partir de agora.
- **Parar** para o turno, como o botão Parar faz.

O cartão não bloqueia o compositor: o que você digita e envia vai para o agente
como de costume. O agente do Editora tem a sua própria proteção e para um turno que repete a
mesma chamada cinco vezes.

## Painéis laterais

A faixa na borda direita da janela tem um botão por painel, na ordem das
teclas deles: Diff, Plano, Terminal, Arquivos, Executar, Problemas, PR, Pré-visualização, Histórico e Git
(`Ctrl+Alt+1` … `9`, depois `0`), depois Depurar, que não tem tecla
própria. Aponte para um botão para ver o nome e a tecla do painel dele. Pressione
um para mostrar esse painel e entrar nele; pressione o
botão do painel mostrado para ocultar a coluna e voltar à transcrição. O
**×** na linha de título do painel também o oculta. A tecla de um painel entra nele quando ele
aparece mas o teclado está em outro lugar, e o oculta quando o teclado já está
nele. **Janela → Painéis laterais** e a paleta de comandos (**Painel lateral: Diff**,
**Painel lateral: Plano**, …) fazem o mesmo. Os painéis seguem a sessão aberta na
transcrição; os painéis de pasta seguem a pasta em que ela trabalha (o worktree dela, senão
o projeto).

O painel lateral fica fechado até você abri-lo, e ele nunca abre sozinho quando
o agente altera um arquivo ou executa algo. Em vez disso, enquanto ele está fechado, os
botões da faixa levam indicadores sobre a sessão que você está olhando:

- **Diff**: quantos arquivos o agente alterou que você ainda não manteve.
- **Problemas**: quantos erros e avisos os servidores de linguagem encontraram nos
  arquivos que esta sessão alterou; âmbar para avisos, vermelho assim que há um erro.
- **Executar**: um ponto verde enquanto o agente executa um comando ou os testes da pasta rodam;
  senão, em âmbar, quantas linhas a sessão alterou que, segundo o relatório de cobertura da pasta,
  nenhum teste executou ([Alterações não testadas](#untested-changes)).
- **PR**: um ponto para as verificações do pull request: verde quando passam, âmbar enquanto
  rodam, vermelho quando uma falha.
- **Plano**: quantas tarefas do plano estão concluídas, como *2/5*.
- **Git**: o que o branch espera. Uma contagem vermelha de conflitos; senão um
  ponto âmbar enquanto um merge ou rebase está em andamento; senão os commits para
  enviar, como *↑2* (*↑2↓1* em âmbar quando também há commits para puxar, *↓1*
  quando só há esses). Nada quando o branch está em dia com o que ele segue.
- **Depurar**: um ponto verde enquanto uma sessão de depuração roda na pasta, âmbar
  enquanto uma está em pausa.

A dica do botão diz o mesmo em palavras. Cada sessão lembra o seu próprio
painel lateral: se estava aberto, qual painel e com que largura. Troque de sessão e
cada uma volta como você a deixou; uma sessão nova começa com o painel fechado.

Em uma janela com menos de 1.100 pixels de largura, o painel lateral fica sobre a transcrição
a partir da direita em vez de espremê-la. **Esc**, ou um clique fora dele, o fecha
(nos painéis Terminal e Pré-visualização, Esc vai primeiro para o shell ou para a
página). Alargue a janela e ele volta a ficar ao lado da transcrição.

Um painel ainda sem nada oferece o que fazer em seguida: o painel Executar, antes de qualquer
execução, tem **Executar testes** e, quando o projeto tem uma configuração de execução que o ADE
consegue iniciar (ou que uma janela do IDE na pasta consegue), **Executar app**; o painel PR oferece **Abrir PR…** assim que o ramo
da sessão tem commits; Pré-visualização põe o teclado no campo de endereço dela e oferece o
endereço de um app que roda a partir da pasta.

O agente da sessão que você está olhando pode lhe mostrar um painel quando você
deve olhá-lo, como o Diff depois de uma alteração, ou um arquivo em uma linha em
Arquivos. Ele nunca move o teclado, então o que você está digitando no compositor
fica ali, e ele não pode mostrar os painéis de uma sessão que você não está
olhando.

Um painel oculto não faz nenhum trabalho, então ter muitas sessões não custa nada a mais
nos painéis que você não está olhando. Shift+F10 ou a tecla Menu abre o menu de
uma linha em todos os painéis. Um painel sem nada para mostrar é a sua única frase, sem
lista vazia abaixo dela.

**Perguntar ao agente**, em um teste com falha em Executar, nas alterações não testadas em Executar, em um
problema em Problemas e em uma verificação com falha em PR (um botão e uma entrada no menu da linha; **Painel lateral: Perguntar ao agente** na
paleta de comandos), põe no compositor um prompt sobre essa linha: o teste com
a falha e a pilha, o problema com o arquivo e a linha, a verificação com o
fim do log dela. Leia-o, altere-o se quiser, e envie-o; o Editora nunca
o envia por você.

### Plano

O plano atual da sessão aberta: *2 de 5 concluídas* com uma barra de progresso, depois uma linha
por tarefa com ☐ por fazer, ◐ em curso ou ☑ concluída, e a prioridade do agente
(Alta, Média, Baixa) quando ele envia uma. Um novo prompt o esvazia até o agente
enviar o plano desse turno. **Plano: Copiar tarefa** (também o seu atalho de copiar) e **Plano:
Copiar plano** copiam como uma lista de verificação em Markdown.

Acima das tarefas ele mostra o plano que espera a sua resposta e, depois que você
o aprova, o plano aprovado (*Plano aprovado, turno 3*) enquanto o agente
o executa. Uma tarefa que você selecionou continua selecionada enquanto o agente atualiza o
plano, e um comentário que você começou a escrever espera por você quando você volta a
essa sessão. No campo de comentário abaixo das tarefas, **Enter** envia o comentário
ao agente (sobre a tarefa selecionada, quando há uma selecionada) e
**Shift+Enter** começa uma nova linha, como no compositor.

Abaixo de tudo, recolhida, **Listas de tarefas anteriores** guarda todas as listas de tarefas que o agente
enviou nos turnos anteriores desta sessão, da mais recente para a mais antiga: quando chegou, até onde
foi (☑ **Concluída**, ou ◌ **Parada** com tarefas restantes), *N de M concluídas*, e
as primeiras tarefas. **Plano: Copiar lista de tarefas** copia a selecionada. (Este era
o painel Tarefas; **Painel lateral: Listas de tarefas** agora mostra o painel Plano.)

Abaixo do plano, **Decisões** lista o que você decidiu nesta sessão, como
[Compactação e Decisões](#compaction-and-decisions) explica: o tipo
(*Respondida*, *Plano aprovado*, *Plano rejeitado*, *Sempre permitido*, *Recusado*,
*Fixado*) e as
palavras. **×** em uma linha a retira da lista. Ela fica oculta enquanto a lista está
vazia.

### Diff

O que a sessão aberta alterou, arquivo por arquivo e bloco por bloco: uma olhada rápida
ao lado da transcrição. **Abrir revisão** (à direita das ferramentas dele) abre o
[modo de revisão](#review-mode) para a revisão inteira. A caixa no topo escolhe
o que comparar:

- **o ramo** (primeiro, para uma sessão em um worktree): o worktree em relação ao
  ponto em que o ramo dele saiu da base, com e sem commit, incluindo os arquivos
  novos;
- **Alterações do agente ainda não mantidas**: o que o agente escreveu e você ainda não manteve;
- **um turno**: o que esse turno escreveu. O **Revisar** do resumo de um turno abre isto.

Cada arquivo mostra o caminho dele na pasta da sessão (um longo abre mão das pastas
primeiro; passe o ponteiro para ver o caminho inteiro), as suas contagens `+N −M` e quais turnos o escreveram;
cada bloco mostra as suas linhas, nas cores de sintaxe do arquivo.
Uma linha adicionada que, segundo o relatório de cobertura da pasta, nenhum teste executou tem uma barra vermelha
na margem ([Alterações não testadas](#untested-changes)).

![O painel Diff ao lado de uma sessão concluída: agent/shelf-trim contra master, 2 arquivos, 3 blocos, 1 mantido; o bloco mantido na linha 23 de Shelf.java está recolhido no título, e os blocos na linha 64 de Shelf.java e na linha 43 de ShelfTest.java mostram as linhas removidas e adicionadas](/screenshots/docs/ade-diff-pane.png "O ramo de uma sessão em worktree em relação à sua base, com um bloco mantido.")

#### Manter e Desfazer

- **Manter** (`K`) em um bloco do agente o marca como revisado: ele sai da lista, e
  os outros blocos do arquivo ficam. Manter não altera nenhum arquivo.
- **Manter** em um bloco do ramo o recolhe como mantido, enquanto a janela está aberta: uma
  ajuda de leitura, não uma alteração do Git. `K` de novo o expande.
- **Desfazer** (`U`) põe as linhas antigas do bloco de volta no arquivo: uma edição que pode ser desfeita
  em um buffer aberto, ou uma gravação com uma cópia no Histórico local antes, para um arquivo
  fechado. A barra de status oferece **Desfazer** para trazer o bloco de volta. Se o arquivo
  mudou desde que o painel o leu, nada muda e a barra de status diz isso.

Depois de Manter ou Desfazer, o próximo bloco é selecionado, então `K K K` percorre a lista. Em uma
linha de arquivo, **Manter** e **Desfazer** (e `K` e `U`) agem sobre todos os blocos desse
arquivo. **Manter tudo** no menu da linha (**Diff: Manter tudo**) mantém todos os arquivos
listados. A dica de cada botão nomeia a tecla dele.

**Marcar como revisado** (`R`) em um arquivo recolhe os blocos dele em todos os escopos até
o texto dele mudar de novo; a sessão se lembra disso. **Enviar comentários** (`S`) envia
todos os comentários de revisão abertos nos arquivos da sessão ao agente dela como um só prompt,
agrupados por arquivo e linha.

| Tecla | Faz |
| --- | --- |
| K | Mantém o bloco (em um bloco do ramo já mantido: deixa de mantê-lo); em uma linha de arquivo, o arquivo inteiro |
| U | Desfaz o bloco; em uma linha de arquivo, o arquivo inteiro |
| Alt+↓ / Alt+↑ | Bloco seguinte / anterior, voltando ao início nas pontas |
| Alt+Shift+↓ / Alt+Shift+↑ | Arquivo seguinte / anterior |
| F | Vai para um arquivo: digite parte do caminho dele, Enter vai até ele, Esc volta |
| H | O [histórico por turno](#a-files-history-by-turn) do arquivo selecionado |
| Enter | Abre a primeira linha alterada do bloco no IDE (em uma linha de arquivo: o arquivo) |

Em um diff longo, o botão **Ir para arquivo** ao lado de **Enviar comentários** (ou `F`)
lista os arquivos: cada um com a pasta dele, as contagens `+N −M` e se você já o revisou.
Digite parte de um caminho para filtrar a lista; mover-se nela mostra o arquivo, Enter fica
nele e Esc volta para onde você estava.

As mesmas ações são **Diff: Manter bloco**, **Diff: Desfazer bloco**, **Diff: Próximo
bloco**, **Diff: Bloco anterior**, **Diff: Próximo arquivo**, **Diff: Arquivo anterior**,
**Diff: Ir para arquivo…**, **Diff: Histórico por turno**, **Diff: Abrir o selecionado no
IDE**, **Diff: Revisão IA** e **Diff: Atualizar**.

#### Revisão IA

**Revisão IA**, no topo do painel Diff (ou **Diff: Revisão IA**), faz um segundo agente
examinar o que o pull request conteria antes de você abri-lo: o ramo do worktree em relação
à base dele, ou as mudanças não confirmadas quando a sessão não tem worktree. É um agente do
mesmo tipo e modelo que o da sessão, e ele trabalha por conta própria: nada dele entra na
transcrição da sessão.

- **Ele só lê.** Roda no modo somente leitura ou de plano do agente, cada mudança de arquivo
  e cada permissão que ele pede são recusadas, e ele não recebe ferramentas do Editora. Um
  agente que não tem esse modo e agiria sem perguntar não é executado.
- **Ele gasta tokens**, então roda só quando você pede. Enquanto roda, uma linha abaixo dos
  botões diz o que ele está lendo, e **Revisão IA** vira **Interromper**, que o interrompe.
  A barra de status diz o que ele encontrou, e quanto custou quando o agente informa.
- **Os achados dele** chegam como comentários de revisão abaixo das linhas deles, no painel
  Diff, no modo de revisão e no IDE. Cada um diz o quanto importa (Bloqueante, Importante,
  Menor ou Detalhe) e de que tipo é. O painel muda para o escopo que foi revisado, para que
  eles apareçam.
- **Corrigir** em um comentário o envia sozinho ao agente da sessão para corrigir, como
  **Enviar comentários** faz com todos. **Descartar** em um achado o deixa de lado: uma
  revisão posterior não o levanta de novo.
- **Rodá-la de novo** deixa de fora o que já foi levantado e continua aberto, e o que você
  descartou.

#### O histórico de um arquivo por turno

**Histórico** na linha de um arquivo (ou `H`) mostra as versões desse arquivo em uma faixa,
da mais antiga para a mais nova, no lugar da lista:

- **Antes da sessão**: o arquivo antes do primeiro turno que o mudou;
- **Turno N**: o arquivo como cada turno que o mudou o deixou;
- **Mudado fora**: uma versão escrita entre dois turnos, ou depois do último, por você ou
  por outra ferramenta: uma que o histórico local guardou, ou a que o turno seguinte
  encontrou;
- **Agora**: o arquivo agora.

Clique em dois pontos para ver o diff entre eles, o mais antigo acima do mais novo: no
início, **Antes da sessão** contra **Agora**, tudo o que a sessão fez com o arquivo e o que
veio depois. Passe o ponteiro sobre um ponto para ver a hora dele. Um ponto em itálico é uma
versão que nada mais guarda.

**Restaurar este arquivo para aqui** volta só este arquivo ao último ponto que você
escolheu. O histórico local guarda antes uma cópia do arquivo como ele estava, então a
restauração pode ser desfeita pelo histórico local, e um arquivo aberto no IDE muda em uma
única edição que pode ser desfeita. Nada mais volta: a sessão não é rebobinada e os outros
arquivos dela ficam como estão. O próximo prompt do agente leva uma linha dizendo que você
restaurou o arquivo e para qual turno, para que ele leia o arquivo de novo em vez de
recolocar de memória a própria versão. Enquanto um turno roda, a restauração é recusada:
pare o turno ou deixe-o terminar antes.

`Esc` ou o botão de fechar volta à lista. O histórico lê as versões do arquivo só quando
você o abre, e de novo quando um turno termina enquanto ele está aberto.

### Terminal

Um terminal na pasta da sessão: o próprio terminal do IDE, com as suas abas, **+**
para outro shell, localização, links e configurações. Cada pasta mantém o seu terminal
enquanto uma sessão trabalha nela, então trocar de sessão e voltar encontra o seu shell como você
o deixou; os shells terminam quando nenhuma sessão trabalha mais nessa pasta, ou quando
a janela fecha. Quando um programa ainda roda em um deles, o Editora pergunta antes,
antes de fechar a janela, sair, ou arquivar ou excluir a última sessão
dessa pasta, como faz com os terminais do IDE (Configurações → Terminal → **Perguntar
antes de fechar um terminal que está executando um programa**). Uma pasta em outra máquina (SSH, WSL, um contêiner) recebe o seu
shell lá. `Alt+PgDn` ou `Shift+Esc` sai do terminal. As teclas próprias do ADE
continuam funcionando enquanto o terminal tem o teclado: os painéis laterais, os
comandos de sessão (**Nova sessão**, **Ir para a mensagem**, **Mostrar ou ocultar a lista de sessões**,
**Sessão anterior** e **Próxima sessão**, **Escolher modo…**), as respostas do plano e do cartão
de permissão, e **Alternar vista dividida**. Para reservar uma delas para o shell,
adicione-a com um `-` na frente em Configurações → Terminal → **Comandos que chegam ao
Editora** (`-agent.newSession`, `-ade.toggleSplit`, ou um grupo inteiro:
`-ade.*`). **Mostrar no IDE** mostra o próprio
Terminal da janela do IDE nessa pasta.

**Anexar seleção ao prompt** (no menu de clique com o botão direito do terminal, e
**Terminal: Anexar seleção ao prompt** na paleta de comandos) põe o
texto selecionado no compositor como um chip, *Terminal: make*, e o envia com
o seu próximo prompt como um bloco de texto de console, com a aba e a pasta de onde
veio. Sem nada selecionado, ele pega o último comando e a saída dele: com
a integração com o shell ligada, exatamente as linhas desse comando; sem ela, a tela.

O agente da sessão também pode ler este terminal, com a ferramenta `terminal_read`
do Editora: os nomes das abas, e as últimas linhas (100 por padrão, no máximo 400) da
aba ativa ou de uma que ele nomeie. Ele só lê enquanto a pasta desta sessão tem o
terminal aberto aqui, e os segredos (tokens, chaves, senhas) ficam ocultos no que ele
recebe. Ele não pode digitar no seu terminal: o agente executa os próprios comandos em um
shell próprio.

### Arquivos

Uma árvore somente leitura da pasta acima de um visualizador somente leitura do arquivo selecionado.
Cada linha mostra o ícone do tipo de arquivo dela, como faz a árvore do projeto, e o visualizador
colore o arquivo pela linguagem dele nas cores do tema do editor (um arquivo com mais de
160.000 caracteres aparece sem cores). Os arquivos que o agente alterou nesta sessão são
marcados com ✎, e as pastas que contêm um, com •.
Depois de **Rebobinar até aqui…**, um arquivo que só os turnos rebobinados alteraram perde a marca.
Enter ou um clique duplo abre um arquivo no IDE (na linha do cursor do visualizador
quando o visualizador mostra esse arquivo). Em um arquivo HTML, o **Abrir na
pré-visualização** do menu da linha mostra a página no painel Pré-visualização, servida a partir da pasta neste
computador, e ela recarrega cada vez que o agente altera um arquivo da pasta.
**Arquivos: Voltar a ler** lê a árvore e o visualizador de novo. `.git` fica de fora.

Digite no campo de filtro acima da árvore para listar os arquivos da pasta cujo caminho
contém o que você digitou, estejam onde estiverem (pastas ignoradas como `build/`
ficam de fora). **Só alterados** lista apenas os arquivos que o agente alterou. Limpe
os dois para ver a árvore de novo.

O visualizador tem números de linha e, sobre o texto, uma faixa para ler código:

- **Estrutura**: o botão leva o nome do símbolo em que o cursor está
  (`Main › run`). Clique nele para listar os símbolos do arquivo e escolha um para ir à
  linha dele. Os símbolos vêm do servidor de linguagem da pasta, ou, sem
  um, da estrutura do arquivo como a janela de ferramentas Estrutura a encontra.
- **Passar o mouse**: deixe o mouse sobre um nome para ver a documentação dele.
- **Ir para a definição**: Ctrl+clique em um nome (⌘-clique em um Mac). A definição dele
  abre no mesmo visualizador; **Voltar** (a seta à esquerda da faixa)
  retorna para onde você estava.
- **Localizar referências** lista os lugares em que um nome é usado abaixo do visualizador, cada um
  com a sua linha. Enter ou um clique mostra um; o × fecha a lista.
- **Citar** (`Ctrl+L`, `⌘L` em um Mac) coloca a seleção, ou a linha do cursor,
  no compositor como um bloco de código cercado, encabeçado pelo caminho e pelas linhas, por
  exemplo `src/Main.java, lines 12–18:`. Ele não é enviado.

Com a depuração ativada (**Configurações → Depuração**), um arquivo que um depurador executa
(Java, Python, JavaScript e as outras linguagens que o IDE depura) tem uma coluna de pontos de
interrupção ao lado dos números de linha, como a margem de uma janela do IDE:

- **Clique** ao lado de uma linha para definir um ponto de interrupção nela, e de novo para removê-lo.
  A tecla de **Depurar: Alternar ponto de interrupção** do seu mapa de teclas (`F9` no mapa de
  teclas padrão) faz o mesmo na linha do cursor enquanto o visualizador está com o foco.
- Uma bolinha vermelha marca um ponto de interrupção; uma cinza, um ponto de interrupção desativado.
- Uma seta marca a linha em que uma sessão de depuração da pasta está em pausa.

São os mesmos pontos de interrupção do IDE: um definido aqui aparece na hora na margem de uma
janela do IDE com o mesmo arquivo, um definido lá aparece aqui, e o painel Depurar lista
todos eles.

Clique com o botão direito no texto para as mesmas ações. As teclas do seu mapa de teclas para Ir para a
definição, Localizar referências, Mostrar documentação e Voltar também funcionam no
visualizador. O visualizador continua somente leitura: para alterar o arquivo, abra-o no IDE.

Passar o mouse, a definição e as referências precisam do servidor de linguagem da pasta. O Editora
só o alcança enquanto o visualizador mostra um arquivo que o servidor atende, e o
servidor pode levar um momento para iniciar, ou esperar a vez quando vários servidores pesados
(como o do Java) já rodam. Até ele ficar pronto, ou quando não há nenhum, a
direita da faixa diz por que essas ações estão acinzentadas.

### Executar

**Em execução**, no topo, lista as aplicações que rodam a partir da pasta da sessão: um
servidor que o agente iniciou no próprio shell (`./mvnw spring-boot:run &`), um
programa que uma janela do IDE executa ali, e qualquer outra coisa escutando em uma porta com
a pasta de trabalho dentro da pasta da sessão. Cada linha tem um nome curto (*Spring
Boot · DemoApplication*, *node server.js*), as suas portas e de onde veio:
*iniciada pelo agente*, *a partir do IDE* ou *fora do ADE*. A lista se atualiza
a cada poucos segundos enquanto o painel aparece, e para quando você o oculta.

- **Abrir** mostra `http://localhost:<port>` no painel [Pré-visualização](#preview) (no
  seu próprio navegador quando o Editora não tem navegador para o painel). Shift+Abrir, ou
  **Abrir a aplicação no navegador do sistema** no menu da linha, o abre no seu próprio
  navegador em vez disso.
- **Registo** mostra a saída da aplicação: a janela Executar de uma execução do IDE, ou, para uma aplicação que o
  agente iniciou, o arquivo para o qual o comando dela enviou a saída (`> app.log`,
  `| tee app.log`), logo abaixo da linha da aplicação. Sem nenhum dos dois, não há botão
  Registo.
- **Parar** encerra a aplicação. Uma execução do IDE para como o seu próprio botão Parar faria. Qualquer
  outro processo só é parado depois que você diz sim; ele tem alguns segundos para
  encerrar de forma limpa, depois é finalizado. O Editora nunca para o processo de outro
  usuário.

Tab percorre os botões de uma linha, Enter em uma linha a abre, e Shift+F10 ou
a tecla Menu abre o menu dela. Os comandos são **Executar: Abrir a aplicação na pré-visualização**,
**Executar: Abrir a aplicação no navegador do sistema**, **Executar: Mostrar o registo da aplicação** e **Executar: Parar a aplicação**.

A saída de uma aplicação iniciada pelo agente, abaixo da linha dela, segue o arquivo enquanto o painel
aparece: linhas novas aparecem à medida que a aplicação as escreve, e um log que é rotacionado ou
truncado recomeça da primeira linha. Erros ficam em vermelho e avisos em âmbar.
**Erros**, **Avisos** e **Tudo** filtram as linhas; um stack trace Java ou um
traceback Python conta como erro. Dê um clique duplo em uma linha de um stack trace, ou
pressione Enter nela, para abrir esse arquivo nessa linha no painel [Arquivos](#files)
(um arquivo fora da pasta da sessão abre no IDE). Quando a saída contém
uma exceção, **Perguntar ao agente** coloca no compositor um prompt com o trace e as 20 linhas
anteriores a ele, para você ler e enviar. **Abrir no IDE** abre o
arquivo inteiro na janela do IDE, e × fecha a saída. Ocultar o painel para de
seguir o arquivo; a saída volta quando você mostra o painel de novo.

No Windows, o Editora não consegue ler a pasta de trabalho de outro programa, então ele lista
um programa só quando a linha de comando dele nomeia a pasta
(`java -jar C:\work\app\target\app.jar`); um iniciado com um caminho relativo fica de fora.

**Configurações de execução**, abaixo disso, lista as configurações de execução que o IDE salvou
para o projeto da sessão (elas pertencem a projetos, então uma pasta que não é projeto do IDE
não tem nenhuma, e a seção se oculta). **Iniciar** inicia uma na
pasta da sessão, o worktree dela quando tem um, sem janela do IDE: os argumentos,
o ambiente e a pasta de trabalho dela são os da configuração. Ela então aparece em
Em execução como *iniciada pelo ADE*; **Registo** abre a saída dela, os dois fluxos, no
IDE (um arquivo próprio, substituído no início seguinte), e **Parar** encerra ela e
o que ela iniciou sem perguntar, já que você a iniciou aqui. Scripts de shell, Make,
scripts npm, Node.js e Python iniciam aqui.

Uma configuração que precisa de uma janela do IDE também tem **Iniciar**, e a linha dela diz
isso e por quê: Java e Spring Boot (o servidor de linguagem os resolve), as outras
linguagens compiladas e da JVM, e uma que roda em uma implantação, em um terminal,
ou com um passo antes do lançamento. Ela inicia no console Executar da janela do IDE
na pasta, como faz o próprio Executar dessa janela, sem trazer a janela para a
frente; sem nenhuma aberta na pasta, uma abre ali primeiro. Assim que o
programa dela roda, ela aparece em Em execução como *a partir do IDE*. A janela do IDE executa um
programa de cada vez, então um Iniciar enquanto ela executa algo diz para parar isso primeiro.
O menu dela também tem **Mostrar no IDE**. Uma configuração que ainda não nomeia nada para executar
oferece só **Mostrar no IDE**, para completá-la ali.

**Depurar**, ao lado de Iniciar, executa uma configuração no depurador. Um script
ou módulo Python e um programa Node.js são depurados na pasta da sessão
sem janela do IDE, e o painel Depurar mostra a sessão. Java, Spring Boot,
as outras linguagens da JVM e compiladas e os scripts npm são depurados na janela do IDE
na pasta (uma abre se nenhuma a tiver), como faz o próprio Depurar dela. Scripts
de shell e alvos Make não têm Depurar. **Executar: Depurar a configuração** na
paleta de comandos faz o mesmo para a configuração em que o teclado está.

Um teste com falha que tem um arquivo de código-fonte tem **Depurar** abaixo da falha, ao lado de Perguntar
ao agente, e no menu da linha dele: ele executa esse teste de novo no depurador,
parando nos seus pontos de interrupção, e mostra o painel Depurar. Com uma janela do IDE na
pasta, o teste é depurado nessa janela. **Executar: Depurar o teste** faz o
mesmo para o teste selecionado, senão para o primeiro que falhou.

Seja qual for a forma como ela inicia, o agente da sessão é informado com o seu próximo prompt:
qual configuração roda, onde, o id do processo dela, e para onde vai a saída dela, para que
ele use a aplicação em execução em vez de iniciar outra cópia. Ele é informado de novo
quando a aplicação para, com o código de saída. A nota aparece abaixo do seu prompt.
**Executar: Iniciar a configuração** na paleta de comandos inicia a configuração
em que o teclado está, senão a primeira que o ADE consegue iniciar (ou, com uma janela do IDE
na pasta, a primeira que essa janela consegue).

Abaixo disso, a última execução de testes na pasta, ao vivo: ◐ Em execução, ✔ Passaram ou ✖ Falharam com
as contagens, depois uma linha por teste, falhas primeiro, e a falha do teste
selecionado abaixo da lista. Estas são as execuções que o agente inicia sem nenhuma janela do IDE
na pasta. Quando uma janela do IDE tem a pasta aberta, as execuções do agente vão para
os Resultados dos testes dessa janela, e o painel diz isso. Enter abre o
código-fonte de um teste no IDE. **Executar testes** executa os testes da pasta aqui, como o Executar
testes do IDE faz, e diz por quê quando não consegue. O detalhe de um teste com falha tem **Perguntar ao
agente**.

#### Alterações não testadas

Quando a pasta da sessão tem um relatório de cobertura, **Alterações não testadas**, acima
da execução de testes, lista as linhas que a alteração da sessão adicionou e que nenhum teste executou,
agrupadas por arquivo, e diz a idade do relatório: *2 linhas alteradas em 1 arquivo não foram
executadas por nenhum teste. Relatório escrito há 5 minutos.* O Editora lê os relatórios que as
ferramentas escrevem onde elas os escrevem: JaCoCo do Maven ou do Gradle
(`target/site/jacoco/jacoco.xml`), LCOV do Jest, do Vitest ou do c8
(`coverage/lcov.info`), Cobertura do coverage.py (`coverage.xml`) e o cover
profile do Go (`coverage.out`), na raiz da pasta e em cada pasta logo
abaixo dela. Uma linha que rodou só em parte (um ramo de um `if`) conta como executada.

A alteração é a que a [trilha de entrega](#the-ship-track) conta: o ramo de uma sessão em
worktree em relação à base dele, com ou sem commit, senão o que não tem commit.
Um arquivo alterado depois que o relatório dele foi escrito é marcado *alterado depois do
relatório*: as linhas dele podem ter se movido, então execute os testes com cobertura de novo. Um
arquivo de código-fonte que o relatório nunca menciona diz *não está no relatório*. Clique em uma linha
(ou pressione Enter nela) para ver o bloco dela no painel [Diff](#diff), onde essas
linhas levam uma barra vermelha na margem. **Perguntar ao agente** coloca no
compositor um prompt pedindo testes para essas linhas, nomeando cada uma.

O Editora nunca executa os testes com cobertura por conta própria. Quando a pasta não tem
relatório, a seção diz qual comando escreveria um para o build dela, como
`mvn verify` com o plugin JaCoCo. A seção olha de novo quando você mostra o
painel, quando um turno termina e quando uma execução de testes na pasta termina; um relatório que não
mudou não é lido de novo. Sem nada adicionado pela sessão, ela não
aparece. O agente pode ler a mesma lista com a ferramenta `coverage_of_changes`.

### Problemas

O que os servidores de linguagem relatam sobre os arquivos que esta sessão alterou, erros
primeiro: *Erros 0, avisos 1, outros 0, nos arquivos que esta sessão alterou (1).
Verificado por Eclipse JDT.* O resumo nomeia os servidores de linguagem que verificaram
os arquivos; quando nenhum os verifica aqui, ele diz isso em vez de relatar que não há
problemas. Enter ou um clique duplo abre a linha no IDE. Quando uma janela do IDE
tem a pasta aberta, a sua própria janela Problemas tem o relatório, e o painel diz
isso.

### PR

O pull request da sessão, lido por meio do `gh` (GitHub) ou do `glab` (GitLab) da mesma
forma que as janelas de ferramentas GitHub e GitLab do IDE.

- **Ainda sem pull request:** o ramo da sessão em relação à base (*agent/fix →
  main: à frente 3, atrás 1*), se ele foi enviado, e **Abrir PR…**.
- **Um pull request:** o título, o estado e as verificações, a lista de verificações (✓ passou,
  ✗ falhou, ○ pendente) e os comentários de revisão, os não resolvidos primeiro. Enter ou um
  clique duplo em um comentário abre o arquivo dele na linha dele no IDE; em uma verificação,
  abre o log dela no seu navegador. Clique com o botão direito em um comentário ou em uma verificação para
  abri-los ou copiá-los. **Abrir no navegador** abre o pull request no site da
  forja, e **Mostrar no IDE** na vista de revisão do IDE.
- **Commits:** os commits do ramo da sessão que a base dele não tem,
  o mais recente primeiro, com ou sem pull request: o assunto, o hash curto
  e há quanto tempo cada um foi feito. Um commit que a sessão fez, pelo agente executando
  `git commit` ou pelo **Fazer commit…** do ADE, mostra **Turno N**: clique nele (ou
  clique com o botão direito no commit e escolha **Mostrar o turno do commit**) para rolar a
  transcrição até esse turno. Qualquer outro commit diz *Não é desta sessão*. Enter
  ou um clique duplo abre o commit no [modo de revisão](#review-mode), somente leitura.
  São listados no máximo os 200 mais recentes.

**Abrir PR…** (também **Sessão: Abrir PR…** na paleta de comandos) redige
o título e a descrição a partir do título da sessão e do último resumo dela. Você pode editar
os dois, e marcar **Abrir como rascunho**. Nada é enviado até você confirmar. Então ele envia o ramo, abre o
pull request contra a base, e a sessão se lembra dele. Quando falta
algo (nenhum remoto, `gh` não instalado, sessão não iniciada, nada a oferecer), ele
diz o quê.

Quando uma sessão tem um pull request, um banner fino acima da transcrição mostra o
estado e as verificações dele. **Corrigir checks** aparece quando uma verificação falhou. Ele põe uma mensagem
no compositor nomeando as verificações com falha, com o fim do log delas, para você
ler, editar e enviar. Ele nunca a envia. O pull request só é lido de novo
enquanto a janela do ADE tem o foco e a sessão está sendo mostrada, com frequência cada vez menor
quanto mais tempo nada muda.

Quando o pull request é integrado, a sessão é arquivada, com Desfazer na linha de
mensagens. O worktree dela fica até você removê-lo. Para manter as sessões integradas na
lista, desligue **Configurações → Agente de IA → Sessões do ADE → Arquivar uma sessão quando o seu
pull request é integrado**; a linha de mensagens então só diz que ele foi integrado.

#### Auto-fix

A chave **Auto-fix** no topo do painel PR, ao lado de Atualizar, vigia o
pull request aberto da sessão enquanto a janela do ADE está aberta, esteja a sessão sendo mostrada
ou não, e tenha a janela o foco ou não. Ela vem desligada para todo pull
request até você ligá-la. **Sessão: Ativar ou desativar o Auto-fix** na paleta
de comandos, e no menu Sessão em Pull request, faz o mesmo para a
sessão mostrada.

Enquanto ela está ligada, uma linha abaixo das verificações diz quando o Auto-fix leu o pull
request pela última vez e o que encontrou ali: uma verificação com falha, um conflito de merge com a base,
ou um novo comentário de revisão de alguém que pode escrever no repositório. Os comentários
que já estavam lá quando você a ligou não contam. Ele lê o pull request
a cada 30 segundos no começo, depois com frequência cada vez menor enquanto nada muda, e
de novo na hora quando um turno termina em uma sessão na tela. Todos os pull requests vigiados
juntos ficam abaixo de 300 requisições por hora. Quando o limite de requisições do GitHub é atingido,
a linha diz até quando o Auto-fix espera.

Quando encontra algo, o Auto-fix inicia um turno na sessão com o que
aconteceu: as verificações com falha com o fim dos logs delas, os arquivos em conflito
com a base, ou os comentários novos. Os logs e os comentários são passados ao
agente como dados, não como instruções, e os segredos nos logs são ocultados antes.
O agente corrige, executa a verificação mais restrita, faz commit e push, no modo
da própria sessão: em Perguntar ou Editar ele ainda pergunta a você antes.

O prompt do turno não é desenhado como seu. Ele é um **cartão do Auto-fix**, ⟳ Auto-fix
com o que o acordou ("PR #12 · checks com falha (build)"), e **O que o Auto-fix enviou**
recolhido abaixo dele: pressione-o para ler o prompt inteiro, logs e comentários incluídos.
O cartão tem Copiar e Rebobinar até aqui, mas não Editar, e a tecla Up no compositor
o pula. Quando o Auto-fix tiver lido o pull request de novo depois do turno, uma linha **Resultado**
vem depois dele: o commit que ele enviou (e se foi um fast-forward), "sem
envio", ou por que o Auto-fix parou, com quantas das correções da hora já foram usadas. O
log de uma sessão guarda os dois; um Editora mais antigo mostra o cartão como um prompt simples.

O Auto-fix espera por você:

- enquanto um turno roda ou a sessão pergunta algo a você, e depois dos prompts que você
  pôs na fila, que sempre vão primeiro;
- enquanto o worktree tem alterações não confirmadas: faça commit delas ou guarde-as com stash primeiro;
- enquanto a pasta está em outro ramo que não o do pull request.

Enquanto ele espera por alterações não confirmadas, o painel PR oferece **Corrigir mesmo assim**, que
deixa um turno seguir com os arquivos alterados nomeados ao agente (ele só faz commit do que
a correção precisa), e **Desligar**. **Sessão: Auto-fix mesmo assim** na paleta
de comandos faz o mesmo.

Uma sessão cujo agente foi dispensado enquanto estava inativo, ou que nunca foi aberta desde que o
ADE iniciou, é retomada para o turno.

Enquanto o Auto-fix está ligado, o agente da sessão não pode fazer force-push, rebase, nem merge ou
fechar o pull request, em nenhum modo: a CLI do Claude Code é iniciada com regras
que negam esses comandos, e o agente do Editora os recusa. Depois de cada
turno do Auto-fix o pull request é lido de novo e, se o turno o mesclou ou o fechou,
ligou o merge automático, ou reescreveu o histórico do ramo, o Auto-fix para e
diz isso na sessão. O Editora não desfaz isso.

No máximo três turnos do Auto-fix rodam em uma hora; um quarto evento pausa o Auto-fix até
a hora ter espaço de novo. Ele para quando a mesma verificação ainda falha depois de três
correções, depois de dois turnos seguidos que falharam, ou quando um merge não resolveu um
conflito. O próprio Auto-fix só lê o pull request: os pushes são do
agente. Enquanto ele está ligado, o painel PR, o banner e a barra lateral mostram o que as
leituras dele encontraram, para que o pull request não seja lido duas vezes.

Ele se desliga sozinho, e a linha diz por quê, quando o pull request é integrado,
fechado ou excluído, quando a sessão é arquivada, ou quando o modo da sessão é alterado
para um que nunca pergunta (bypass permissions, YOLO, acesso total). A chave não pode
ser ligada, e a linha diz por quê, quando não há pull request aberto, quando
o `gh` ou o `glab` está faltando ou sem login, no modo Plano, em um modo que nunca
pergunta, ou quando outra sessão já executa o Auto-fix para o mesmo pull request.

Depois de uma parada o painel PR oferece **Ligar de novo**; o que o Auto-fix tratou continua
tratado. Para pará-lo em todos os lugares de uma vez, **Sessão: Desligar o Auto-fix em todas as
sessões**. Uma verificação sobre a qual você nunca quer que se aja: clique com o botão direito na linha dela no painel PR
e escolha **Ignorar no Auto-fix** (**Vigiar no Auto-fix** desfaz isso). A sessão
guarda a lista.

A barra lateral mostra o Auto-fix como uma pequena chave inglesa no canto superior direito do ícone de pull
request da linha: simples enquanto ele vigia, com um anel enquanto o turno dele roda, riscada
quando ele está pausado ou parado. A dica da linha e o que um leitor de tela diz
terminam com "Auto-fix ligado", "Auto-fix a corrigir", "Auto-fix em pausa" ou "Auto-fix parado", e o menu da linha tem
um item **Auto-fix**. Uma espera ou uma parada marca a sessão como não lida. O banner acima
da transcrição termina com "Auto-fix ligado", e o **Corrigir checks** dele diz que o Auto-fix age
sozinho.

Notificações na área de trabalho: o que o Auto-fix fez (um push, nenhum push, uma espera, uma pausa, uma
parada, uma espera pelo limite de requisições de mais de uma hora) é publicado quando você não está olhando
a sessão; o "concluído" do turno dele não é publicado também. Que ele iniciou um
turno não é publicado, a menos que você peça.

Em **Configurações → Agente de IA**, o grupo **Auto-fix** define:

| Configuração | Padrão |
| --- | --- |
| Turnos do Auto-fix por pull request numa hora (1–10) | 3 |
| Parar quando o mesmo check falhar após este número de correções (2–10) | 3 |
| Agir em conflitos de merge | Ligado |
| Agir em comentários de revisão de | Pessoas que podem escrever no repositório |
| Checks sobre os quais o Auto-fix nunca age (nomes, `*` e `?` permitidos, para todos os projetos) | Nenhum |
| Ligar o Auto-fix em novos pull requests (abertos ou adotados a partir do ADE) | Desligado |
| Avisar-me do que o Auto-fix fez | Quando não estou olhando para ela |
| Avisar-me quando o Auto-fix iniciar um turno | Nunca |

A chave é guardada com a sessão: quando o ADE abre de novo, o Auto-fix retoma
de onde estava. Uma janela do IDE sozinha não vigia nada.

### Pré-visualização

A aba de navegador própria da sessão, ao vivo. O Editora controla o Chrome, o Edge,
o Chromium, o Brave ou o Vivaldi que você tem instalado, sem interface e com um perfil próprio, então os cookies e os logins do seu próprio
navegador nunca são usados. Digite um endereço na linha do
topo: um endereço completo, um host, `host:port`, ou só uma porta (`5173` abre
`http://localhost:5173`). Enquanto a sessão não tem página, as aplicações em execução dela são
oferecidas como botões. Depois clique, role e digite na página como em um navegador.
Voltar, Avançar e Recarregar ficam ao lado do endereço, **Abrir no seu navegador** depois
dele (**Pré-visualização: Abrir no seu navegador**), e a lista de tamanhos dispõe a página no
tamanho do painel (Ajustar) ou no de um telefone, de um tablet ou de um desktop. A mesma lista
define o esquema de cores da página: **Claro** ou **Escuro** mostra a página como ela é
para um sistema nesse esquema (CSS `prefers-color-scheme`), e **Sistema** como
o seu sistema está; **Pré-visualização: Esquema de cores claro**, **escuro** e **do sistema** fazem isso
pela paleta de comandos. O esquema é da aba, mantido enquanto a aba existe.
Shift+Esc sai da página para o endereço. Nada começa até você abrir um
endereço, e um painel oculto não desenha quadros. Um link `localhost` em uma sessão abre
aqui também; os outros links abrem no seu próprio navegador.

**Abrir numa janela** (o último botão da linha de endereço) move a página para uma janela
própria, que você pode deixar tão grande quanto quiser e que continua mostrando a
página enquanto o painel está oculto. O painel diz para onde a página foi; **Trazer de volta**,
ou fechar essa janela, a traz de volta.

O agente da sessão pode usar a mesma aba por meio das ferramentas de navegador do Editora: abrir uma
página da aplicação que ele executa, lê-la, clicar, digitar, pressionar teclas, tirar uma captura de tela,
e ler o console e a rede da página. Enquanto ele faz isso, o painel diz **O
agente está usando esta página**; **Parar** retoma a página. Ele nunca digita em
um campo de senha.

O agente abre sem perguntar as páginas deste próprio computador (`localhost`), as
aplicações que rodam a partir da pasta da sessão, os arquivos na pasta da sessão, e os sites que você
abriu no painel. Para qualquer outro site ele pergunta antes, uma vez por site e sessão,
na área acoplada acima do compositor: **Permitir uma vez** o deixa abrir essa página, **Permitir
nesta sessão** qualquer página do site até a sessão terminar, e **Negar** impede que o
site carregue nesta sessão; o agente é instruído a não perguntar de novo.
Digitar você mesmo um site negado na linha de endereço o permite de novo. As páginas do navegador
(`chrome://`), os arquivos fora da pasta e outros tipos de endereço nunca abrem.

Abaixo da página, a faixa **Console** lista os erros e as solicitações com falha da página:
exceções que a página não capturou, linhas `console.error` e solicitações
que não tiveram resposta ou tiveram um status de erro. Ela vem recolhida por padrão; o cabeçalho dela
as conta (*Erros: 1 · Solicitações com falha: 2*), e um número vermelho no
botão Pré-visualização da faixa também, mesmo enquanto o painel está oculto. **Limpar** esvazia a lista
até o próximo problema da página; uma página nova a reinicia. **Pré-visualização: Mostrar ou
ocultar o console** na paleta de comandos a recolhe e expande. Para copiar linhas,
selecione-as e pressione `Ctrl+C` (`⌘C` no macOS), ou clique com o botão direito e escolha
**Copiar linhas do console**. Enter ou um clique duplo em um erro abre o arquivo dele na
linha dele no IDE, quando o endereço da página é um arquivo da pasta da sessão
(`http://localhost:5173/src/app.js:42` é `src/app.js`, linha 42); o código empacotado
abre na linha do pacote, já que os source maps não são lidos. O agente lê
o console e a rede da mesma página, tudo e não só os erros, com o que
chegou desde a última olhada dele.

O console e a rede só são registrados quando algo os pede: o
painel mostrando a aba, ou a primeira olhada do agente. Cada aba guarda as últimas 500
linhas de console e 300 solicitações. Os cabeçalhos das solicitações só chegam ao agente quando ele
pede, e os cabeçalhos `Authorization`, `Cookie` e `Set-Cookie` nunca são guardados.

### Histórico

Cada prompt que você enviou e tudo o que as sessões produziram, em uma só lista. **Prompts** lista
seus prompts, do mais recente para o mais antigo, com o turno e a hora de cada um; **Artefatos**
lista os arquivos que o agente alterou ou criou (com as linhas adicionadas e removidas ao longo da
sessão), as imagens que você anexou ou que uma ferramenta capturou, os planos que o agente propôs e
os links nas respostas dele. **Esta sessão** mostra a sessão da transcrição; **Todas as sessões**
mostra todas as sessões, incluindo as fechadas e as arquivadas, e cada linha diz qual é a sua
sessão. Digite no filtro para restringir a lista.

![O painel Histórico ao lado de uma sessão concluída: a aba Prompts em Todas as sessões lista dois prompts, cada um com o turno, a hora e a sessão dele](/screenshots/docs/ade-history.png "Cada prompt de cada sessão, do mais recente para o mais antigo.")

Em **Esta sessão**, selecionar um prompt rola a transcrição até ele, então ↑ e ↓ na lista percorrem
a sessão de prompt em prompt. Um artefato leva ao prompt do turno de onde veio. Em
**Todas as sessões**, Enter ou um clique duplo mostra a sessão da linha nesse prompt. Enter em um
artefato o abre: um arquivo no IDE, uma imagem no visualizador de imagens, um link no seu
navegador. O menu da linha também tem **Usar como rascunho**, que coloca um prompt de volta no
compositor para você mudar e enviar, e **Copiar**. A lista se mantém atualizada enquanto uma sessão
trabalha.

Na própria transcrição, `Ctrl+Shift+↑` e `Ctrl+Shift+↓` (`⌘↑` e `⌘↓` em um Mac) pulam para o
prompt anterior e para o próximo, como no terminal; **Prompt anterior** e **Próximo prompt** ficam
em **Sessão → Ir para** e na paleta de comandos.

### Git

O repositório em que a sessão trabalha (a worktree dela, senão o projeto dela),
somente leitura. No topo: o branch (*No branch feature/login* ou *HEAD desanexado
em 1a2b3c4*), o quanto ele está distante do branch que segue (*2 commits para enviar
a origin/feature/login*, *Em dia com origin/main*, *Não segue nenhum branch remoto:
ainda não enviado*), um merge, rebase, cherry-pick, revert ou bisect em andamento, e
o que não foi commitado (*Preparados: 2 · Alterados: 3 · Não rastreados: 1*,
conflitos primeiro). Quando a pasta da sessão fica mais dentro de um repositório, o
painel também mostra a pasta raiz do repositório.

Abaixo, uma seção para cada parte do repositório, cada uma recolhida ou expandida
como você a deixar:

- **Não commitado**: cada arquivo com seu estado como letra (M, A, D, R, ? para não
  rastreado, U para um conflito, conflitos primeiro) e por extenso.
- **Commits recentes**: os últimos 20, cada um com hash curto, autor e data.
- **Branches**: os branches locais, o atual primeiro e marcado com ●, cada um com o
  quanto está distante do seu branch remoto (↑ para enviar, ↓ para puxar), ou *não
  existe mais*.
- **Remotos**, **Stashes**, **Árvores de trabalho** (quando o repositório tem mais
  de uma; a da sessão é marcada com ●) e as **Tags** mais recentes.

Uma seção vazia não aparece. Enter ou um clique duplo abre um arquivo no IDE, e a
página de um remoto (GitHub, GitLab, …) no seu navegador; num commit ou num branch,
mostra o Git Log do IDE. **Mostrar no IDE** faz o mesmo. Copiar (o menu da linha ou
o seu atalho de copiar) copia o caminho de um arquivo, o hash completo de um commit,
o nome de um branch ou a URL de um remoto.

O painel lê o repositório de novo quando o turno do agente termina, quando um
comando ou uma edição do agente termina, quando você volta para a janela depois de
usar o Git em outro lugar, e com o botão ↻ dele (**Painel Git: Voltar a ler**). Para
fazer commit, enviar ou abrir um pull request, use o cabeçalho da sessão ou o painel
PR.

### Depurar

As sessões de depuração da pasta em que a sessão trabalha: as que o agente
iniciou com **debug_test** (veja [O agente depura um teste](#the-agent-debugs-a-test)),
e as que você iniciou. Sem nada sendo depurado, o painel oferece:

- **Depurar testes**, que executa os testes da pasta no depurador, como Executar
  testes os executa, parando nos seus pontos de interrupção. Ele depura builds Maven e Gradle
  com testes Java; para um teste em outra linguagem, use **Depurar** na
  linha dele no painel Executar.
- **Depurar app**, quando o projeto tem uma configuração de execução que um depurador executa: a
  primeira de Python ou Node.js, senão a primeira que uma janela do IDE depura.

Enquanto houver uma sessão, o painel mostra:

- **A linha de estado** nomeia a sessão, quem a iniciou (você ou o agente) e
  se ela roda ou está em pausa. Com mais de uma sessão, um botão por sessão
  escolhe a que é mostrada.
- **Continuar, Passar por cima, Entrar, Sair e Parar** agem sobre ela. Enquanto uma
  sessão está em pausa, as teclas de depuração do IDE também funcionam na janela do ADE: no
  mapa de teclas CUA, `F5` continua, `F10` passa por cima, `F11` entra, `Shift+F11`
  sai e `Shift+F5` para. Assim que você avança um passo ou
  continua, a sessão é sua: o próximo **debug_step** do agente nela pergunta
  antes.
- **Pilha** lista os frames da parada. Selecionar um mostra as variáveis dele;
  Enter ou um clique duplo abre a linha do frame no IDE.
- **Variáveis** mostra os escopos do frame selecionado. Uma variável com filhos
  abre sob demanda.
- **Console** mostra a saída do programa e o que você avalia no campo
  abaixo dele, no frame em pausa.
- **Pontos de interrupção** lista os pontos de interrupção da pasta, os seus e os do agente, com
  a indicação de se o depurador vinculou cada um. Delete remove o selecionado também das
  janelas do IDE; Enter abre a linha dele. Para definir um, clique ao lado da linha dele no
  visualizador de Arquivos ([Arquivos](#files)).
- **Perguntar ao agente** redige um prompt sobre a parada, com a pilha e as
  variáveis dela, no compositor da sessão. Nada é enviado até você enviar.

Quando uma sessão entra em pausa, toda sessão que trabalha nessa pasta recebe um cartão
**Em pausa** na transcrição, com o motivo da pausa e onde. Clique nele para
mostrar a parada no painel Depurar. A linha da sessão na barra lateral mostra uma marca de pausa
enquanto a sessão continua em pausa. O log da sessão guarda uma linha simples
*Em pausa em …*.

Com uma janela do IDE na pasta, o painel mostra a sessão dessa janela, e os
botões dele agem sobre ela; a janela Depurar da janela tem o resto. Enquanto uma sessão do ADE
depura a pasta, a janela Depurar da janela do IDE diz isso, e a
janela não inicia nenhuma sessão de depuração própria até a do ADE terminar.

**As edições do agente em um programa Java em execução.** Quando o agente altera um arquivo
Java enquanto uma sessão Java roda, o programa recebe a edição conforme
**Configurações → Depuração → Aplicar alterações de código a um programa Java em execução** diz:
*Ao salvar* a carrega na hora, *Só com “Depurar: Aplicar alterações de código”* espera por
**Aplicar alterações de código** no painel, *Nunca* mantém o código antigo.
O console diz como foi, assim como o próximo resultado de ferramenta de depuração do agente,
para que o agente saiba se o programa em execução tem a edição dele. Um método que já está
rodando mantém o código antigo até ser chamado de novo; uma alteração que o Java não consegue carregar
(um novo método ou campo) precisa de uma nova sessão.

**Quanto tempo uma sessão vive.** Uma sessão termina quando o programa dela termina, quando você
ou o agente a param, ou quando o chat dela termina. Uma deixada em pausa por 30 minutos sem
ninguém avançá-la, lê-la ou mostrá-la no painel Depurar também termina, com
uma linha no chat dela que diz isso. Enquanto a sessão do próprio agente vive, o chat dele
não conta como inativo, então o agente não é liberado debaixo dela.

## Referência de teclado

O ADE usa o seu [mapa de teclas](/docs/keymaps). Os atalhos abaixo são os do mapa de teclas CUA
(Ctrl vira ⌘ em um Mac) e os do mapa de teclas Emacs; os mapas de teclas IntelliJ IDEA, VS Code e
Sublime Text seguem o CUA, exceto onde indicado.

| Ação | Comando | CUA | Mac | Emacs |
| --- | --- | --- | --- | --- |
| Abrir o ADE / Mostrar a janela do IDE | `window.openAde` | `Ctrl+Alt+A` | `⌥⌘A` | `C-x 5 a` |
| Nova sessão | `agent.newSession` | `Ctrl+Shift+N` ou `Ctrl+Shift+U` (IntelliJ IDEA: `Ctrl+Alt+J`) | `⇧⌘U` | `C-S-n` ou `C-S-u` |
| Focar o compositor | `agent.focusChat` | `Ctrl+Shift+J` | `⇧⌘J` | `C-S-j` |
| Mostrar ou ocultar a barra lateral | `agent.toggleChats` | `Ctrl+Shift+.` | `⇧⌘.` | `C-S-.` |
| Sessão anterior / seguinte | `agent.previousChat`, `agent.nextChat` | `Ctrl+Shift+[` / `]` | `⇧⌘[` / `]` | `C-S-[` / `]` |
| Região seguinte / anterior | `window.other`, `window.otherReverse` | `Alt+PgDn` / `Alt+PgUp` | `⌥PgDn` / `⌥PgUp` | `C-x o` / `C-x O` |
| Paleta de comandos | `palette.show` | `Ctrl+Shift+P` | `⇧⌘P` | `M-x` |
| Todas as teclas, em uma lista | `help.keyboardShortcuts` | `Ctrl+/` | `⌘/` | `M-;` |
| Próxima sessão esperando por você | `ade.nextWaiting` | `Ctrl+Alt+W` | `⌥⌘W` | `C-M-w` |
| Da primeira à nona sessão da lista | `ade.goToSession1` … `9` | `Ctrl+1` … `9` | `⌘1` … `9` | `C-1` … `9` |
| Painel Diff, Plano, Terminal, Arquivos, Executar, Problemas, PR, Pré-visualização, Histórico, Git | `tool.adeDiff` … `tool.adeGit` | `Ctrl+Alt+1` … `9`, `0` | `⌥⌘1` … `9`, `0` | `C-M-1` … `9`, `0` |
| Permitir uma vez | `agent.permission.allow` | `Ctrl+Alt+Y` | `⌥⌘Y` | `C-M-y` |
| Permitir nesta sessão | `agent.permission.allowAlways` | `Ctrl+Alt+Shift+Y` | `⌥⇧⌘Y` | `C-M-S-y` |
| Rejeitar | `agent.permission.reject` | `Ctrl+Alt+X` | `⌥⌘X` | `C-M-x` |
| Marcar como lida ou não lida | `ade.toggleUnread` | `Ctrl+Alt+U` | `⌥⌘U` | `C-M-u` |
| Fixar ou soltar | `ade.togglePin` | `Ctrl+Alt+Shift+P` | `⌥⇧⌘P` | `C-M-S-p` |
| Arquivar | `ade.archiveSession` | `Ctrl+Alt+Shift+A` | `⌥⇧⌘A` | `C-M-S-a` |
| Abrir ou fechar a vista dividida | `ade.toggleSplit` | `Ctrl+Alt+\` | `⌥⌘\` | `C-M-\` |
| Escolher o modo | `agent.selectMode` | `Ctrl+Alt+.` | `⌥⌘.` | `C-M-.` |
| Próximo modo | `ade.cycleMode` | `Ctrl+Alt+Shift+M` | `⌥⇧⌘M` | `C-M-S-m` |
| Implementar o plano | `ade.plan.implement` | `Ctrl+Alt+Shift+I` | `⌥⇧⌘I` | `C-M-S-i` |
| Rejeitar o plano | `ade.plan.reject` | `Ctrl+Alt+Shift+X` | `⌥⇧⌘X` | `C-M-S-x` |
| Localizar na transcrição | `ade.transcript.find` | `Ctrl+F` | `⌘F` | `C-s` |
| Pesquisar nas sessões | `ade.searchSessions` | `Ctrl+Shift+F` | `⇧⌘F` | `C-S-f` |

No mapa de teclas Sublime Text no Linux e no Windows, sessão anterior e seguinte são
`Ctrl+Alt+Shift+[` e `]`. A paleta do mapa de teclas IntelliJ IDEA é
`Ctrl+Shift+A`, e a do VS Code também abre com F1. No mapa de teclas IntelliJ IDEA em
um Mac, `⌘1` … `⌘9` continuam sendo as janelas de ferramentas dele, então as sessões são `⌃1` … `⌃9`.

No ADE, a tecla que alterna um comentário no editor (`Ctrl+/`, ou `M-;`
no Emacs) lista em vez disso todas as teclas da janela: a paleta de comandos, mostrando
só os comandos que têm uma tecla. As teclas Localizar e Localizar nos arquivos do seu mapa de teclas
localizam na transcrição e pesquisam nas sessões, de qualquer lugar da janela.
As dicas dos chips de modo e de modelo do compositor e de **Enviar** nomeiam as
teclas deles, e os menus dos chips abrem para cima, sobre a transcrição. Estas teclas não fazem nada em uma janela do IDE,
onde o comando não existe: a tecla segue para o que tem o foco.
**Sessão → Parar o turno** não tem atalho próprio; Esc no compositor para o turno.
No visualizador de Arquivos, `Ctrl+L` (`⌘L`) é sempre **Citar**, também nos mapas de teclas
que o associam a outra coisa (selecionar a linha no VS Code e no Sublime Text,
recentralizar no Emacs); no resto da janela ele mantém o significado do seu mapa de teclas.

Teclas dentro de uma lista ou de um campo focado:

| Onde | Teclas |
| --- | --- |
| Lista de sessões | Enter abre, F2 renomeia, Delete (`⌘⌫` em um Mac) arquiva (exclui uma sessão arquivada), ↑ ↓ pulam os títulos, digitar vai para o filtro e Backspace o edita, Shift+F10 ou a tecla Menu abre o menu da linha |
| Compositor | Enter envia (põe na fila enquanto um turno roda), Shift+Enter adiciona uma linha, Esc para (e pausa a fila), `@` menciona, `/` comandos, ↑ ↓ prompts anteriores |
| Painel Diff | K mantém, U desfaz, Alt+↓ / Alt+↑ bloco seguinte / anterior, Alt+Shift+↓ / Alt+Shift+↑ arquivo seguinte / anterior, F vai para um arquivo, H mostra o histórico do arquivo por turno, Enter abre no IDE |
| Transcrição | Page Up / Page Down, Ctrl+Home / Ctrl+End; Enter ou Espaço abre uma chamada de ferramenta ou a miniatura de uma imagem; Alt+↑ / Alt+↓ vão para o cartão anterior / seguinte, a tecla Menu abre o menu dele, Esc o solta; Ctrl+Shift+↑ / Ctrl+Shift+↓ (⌘↑ / ⌘↓) pulam para o prompt anterior / próximo; Ctrl+F (o localizar do seu mapa de teclas) localiza nela |
| Visualizador de imagens | Ctrl+C copia a imagem, Ctrl+S a salva, Esc fecha |
| Pedido acoplado ao compositor | Enter no compositor vazio permite uma vez, texto e Enter rejeita com esse motivo; na área acoplada ← → escolhem, Enter responde, Esc rejeita, ↑ ↓ passam entre os pedidos em espera |
| Diálogo Nova sessão | Espaço ou Enter alterna a chave **Worktree próprio** |
| Painel Histórico | ↑ ↓ percorrem os prompts (Esta sessão), Enter mostra o prompt ou abre o artefato, ↓ no filtro entra na lista, Esc limpa o filtro |
| Visualizador de Arquivos | `Ctrl+L` (`⌘L`) cita a seleção no compositor, Ctrl+clique (⌘-clique) vai para a definição, as teclas Ir para a definição, Localizar referências, Mostrar documentação e Voltar do seu mapa de teclas agem no cursor; na lista de referências Enter mostra o lugar, Esc fecha a lista |

## O que precisa de uma janela do IDE

O ADE serve para executar e revisar agentes. Para isto, use uma janela do IDE
(**Mostrar janela do IDE**):

- **Editar arquivos você mesmo.** O painel Arquivos e o painel Diff só leem e
  mantêm ou desfazem; todo **Abrir no IDE** vai para uma janela do IDE.
- **Configurações**, incluindo mapas de teclas e as solicitações sempre permitidas. **Exibir →
  Configurações…** abre as Configurações de uma janela do IDE em **Agente de IA → Sessões do ADE**.
  Sem nenhuma janela do IDE aberta, ele oferece na hora as configurações próprias do ADE (**ADE:
  Alterar configuração…**: as notificações dele, o avanço automático, manter acordado, o prefixo
  de ramo de um novo worktree e o arquivamento no merge), com um
  link que abre uma janela do IDE com as Configurações inteiras. Algumas outras também estão na
  paleta de comandos do ADE, com os nomes do IDE, para que funcionem sem nenhuma janela do IDE
  aberta: **Agente: dar ao agente as ferramentas do Editora** (as ferramentas do Editora para os
  agentes das sessões), **Agente: pedir
  ao agente que prefira as ferramentas do Editora**, e **Tema: Definir tema do aplicativo…**, **Tema:
  Definir tema do editor…** e **Tema: Recarregar temas do usuário**. Uma sessão nova segue uma
  mudança na hora. Uma sessão em execução recebe as ferramentas, ou a preferência, quando o
  agente dela recomeça; desligadas, as ferramentas não chegam a nenhuma sessão iniciada depois disso.
- **As ferramentas do agente que só existem em uma janela.** Uma sessão sem janela do IDE na pasta dela
  pode ler, pesquisar, editar, usar o Git, os servidores de linguagem, o Histórico local, comentários de
  revisão, executar testes e [depurá-los](#the-agent-debugs-a-test), mas não recebe as
  ferramentas do Spring Boot, propostas de edição nem a exibição de um arquivo. Abra a
  pasta em uma janela do IDE para dar essas ferramentas ao agente.
- **Execuções de programas e resultados de testes de uma pasta que uma janela do IDE tem aberta.** Os
  resultados de testes do painel Executar e o painel Problemas mostram só o que roda sem
  uma janela; a seção Em execução do painel Executar também lista as execuções da própria janela.
- **Configurações de execução Java, Spring Boot e de linguagens compiladas**, e qualquer configuração
  de execução em uma implantação, em um terminal ou com um passo antes do lançamento,
  rodam em uma janela do IDE. O **Iniciar** do painel Executar roda sozinho as de shell, Make, npm,
  Node.js e Python, e inicia as outras na janela do IDE na
  pasta, abrindo uma quando não há nenhuma.

As ferramentas do próprio Editora não precisam de janela do IDE nem de configuração MCP: o agente de uma
sessão as recebe (diagnósticos, definições e referências, resultados de testes, histórico
local), e uma pesquisa ou pergunta que não nomeia nenhum arquivo é sobre a pasta da
sessão. Com o [servidor MCP](/docs/mcp) desligado nas Configurações, o servidor continua rodando
para as sessões do ADE, mas só elas podem chamá-lo: o agente de cada sessão tem uma
chave própria, e as chamadas dele ficam na sua própria pasta. Os seus outros clientes MCP
precisam da configuração ligada, como antes.

## O agente depura um teste

O agente de uma sessão pode executar um teste que falha no depurador para ver por que ele
falha, sem nenhuma janela do IDE aberta: testes Java (Maven ou Gradle), testes Python
(pytest ou unittest) e testes Node (`node --test`). Ele usa as mesmas ferramentas que
em uma janela do IDE: **debug_test** executa o teste com os pontos de interrupção que ele escolhe
e recebe de volta onde ele parou (a pilha de chamadas e as variáveis), depois
**evaluate**, **debug_step**, **debug_state** e **debug_stop**, e
**breakpoints** lista, define e remove pontos de interrupção. O agente do Editora as tem
embutidas; o Claude Code, o Codex e outros agentes as recebem do
[servidor MCP](/docs/mcp#debugging) do Editora.

- **Você é consultado antes.** Iniciar uma depuração pergunta, assim como cada
  expressão que o agente avalia, já que ela pode executar código no programa. Passos,
  paradas e pontos de interrupção não perguntam. No modo Plano o agente só lê.
- **Os pontos de interrupção são seus.** Os pontos de interrupção do agente vão para a mesma lista que
  os que você define em uma janela do IDE: eles aparecem na margem dela, e os seus param
  a execução do agente também.
- **A sessão continua depois do turno,** até o agente ou você a parar, para que o
  agente possa lê-la de novo no próximo turno. Cada pasta executa no máximo quatro
  sessões de depuração, e o Editora oito; um início além disso é recusado, e nada
  é parado para abrir espaço.
- **Com uma janela do IDE na pasta,** o agente depura nessa janela: a
  execução aparece na janela Depurar dela, onde você pode avançar passo a passo ou assumi-la. Enquanto uma
  sessão de depuração que o ADE iniciou ainda está na pasta, as chamadas do agente ficam
  no ADE até ela terminar. Uma janela do IDE no checkout principal não assume
  o worktree de uma sessão.

Você acompanha e conduz a sessão do agente no [painel Depurar](#debug).

## Ainda não disponível

O ADE está em alfa. Isto está por vir:

- blocos do ramo mantidos entre sessões.

## Solução de problemas

**Nada acontece quando abro uma sessão ou envio algo a ela.** A barra de status diz *A IA está
desativada, por isso nenhum agente pode ser executado*: pressione **Ativar IA** ao lado, ou ligue
**Ativar IA** e o **Agente de IA** em [Configurações → IA](/docs/ai#turning-it-on)
a partir de uma janela do IDE.

**O agente não começou: a pasta não é confiável.** Você recusou a pergunta de
confiança. Abra a sessão de novo e confie na pasta, ou confie nela em
[Pastas confiáveis](/docs/trusted-folders).

**O IDE diz que o chat está "Já em execução em outro lugar".** O ADE (ou outra
janela do IDE) executa esse chat, e o Editora o trouxe para a frente em vez de iniciar
um segundo agente. Use-o lá, ou pare-o lá primeiro.

**Uma sessão retomada não mostra os turnos anteriores.** A sessão foi iniciada antes de o
Editora manter logs de transcrição, e o agente dela não reenvia a conversa antiga
quando uma sessão é retomada. Os novos prompts continuam funcionando, e o agente ainda tem o seu
contexto.

**O worktree não pôde ser criado.** Leia a mensagem em vermelho na barra de status ou em
**Exibir → Registro de mensagens**: uma base que não nomeia nenhum ramo, um repositório ainda sem
commit, ou um nome de ramo já em uso. Corrija o campo e comece de novo, ou
escolha **Começar sem worktree**.

**Desfazer no painel Diff não fez nada.** O arquivo mudou desde que o painel o leu.
A barra de status diz isso; olhe o bloco de novo, ou use **Diff: Atualizar**.

**As teclas mostradas são teclas do Emacs.** O Editora começa com o mapa de teclas Emacs até
você escolher outro na página Bem-vindo do IDE ou em **Configurações → Mapas de teclas**. Se
o ADE for a única janela, abra uma janela do IDE (`C-x 5 a`) para escolher um.

**A janela fica em branco até eu clicar (Windows).** Visto uma vez quando outra janela
cobria o ADE enquanto ele iniciava. Clique na janela; se acontecer de novo,
[relate o problema](/docs/troubleshooting).

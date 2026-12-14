---
title: ADE (sessões de agente)
description: "Uma segunda janela do Editora construída em torno de sessões de agente: uma lista de chats de todos os projetos, cada um em um worktree do Git próprio, com o plano, o diff, o terminal, os arquivos, os testes e os problemas ao lado da transcrição."
source: d716d48ffda0
---

O **ADE** (ambiente de desenvolvimento agêntico) é um segundo tipo de janela do
Editora, feito para executar agentes de programação. Enquanto a janela do IDE é
construída em torno dos seus arquivos, o ADE é construído em torno de **sessões**: uma lista de chats
de agente de todos os seus projetos, a transcrição do chat aberto no meio e um
painel lateral com o que esse chat está fazendo: o plano, as alterações, um terminal na
pasta dele, os testes e os problemas.

Ele executa os mesmos agentes que o painel [Agente de IA](/docs/ai#ai-agent), no mesmo
Editora, sobre os mesmos chats. Ele está em **alfa**: o cabeçalho diz isso, e as partes
listadas em [Ainda não disponível](#not-there-yet) ainda estão por vir.

## Quando usá-lo

| Use o painel Agente de IA em uma janela do IDE quando… | Use o ADE quando… |
| --- | --- |
| você mesmo trabalha no código e pede ajuda ao agente de lado | o agente faz o trabalho e você observa, responde e revisa |
| um chat de cada vez basta | vários chats rodam ao mesmo tempo, em um projeto ou em vários |
| você quer as edições do agente nos seus buffers abertos imediatamente | cada chat deve trabalhar em um ramo próprio, longe dos seus arquivos |
| você precisa do depurador, das ferramentas Spring ou de propostas de edição no chat | você lê principalmente transcrições, responde a aprovações e mantém ou desfaz blocos |

Você pode usar os dois. Um chat iniciado em um aparece no outro, e abrir um arquivo
a partir do ADE leva você a uma janela do IDE.

## Antes de começar

O ADE executa o agente que você configurou para o painel Agente de IA:

1. Ligue a IA e o Agente de IA. Os dois vêm desligados em um Editora novo. Enquanto estão
   desligados, a janela vazia do ADE e o diálogo **Nova sessão** mostram **A IA está desativada
   no Editora** com um botão **Ativar IA**, que liga os dois, como
   **Ativar IA** e **Ativar agente de IA** em **Configurações → IA** fazem (veja
   [Ligar a IA](/docs/ai#turning-it-on)). O agente é um programa no seu
   computador: ele envia os seus prompts, e os arquivos que lê, ao provedor dele
   (a Anthropic, no caso do Claude Code). **Começar** fica desativado até a IA estar ligada.
2. Instale um agente ACP e confira o comando dele em **Configurações → Agente de IA**.
   A janela vazia do ADE lista os agentes que encontrou neste computador.

Se a IA for desligada depois, abrir um chat ou enviar algo a ele diz *A IA está desativada, por isso nenhum
agente pode ser executado*, com **Ativar IA** ao lado.

Quando o ADE é a primeira janela que o Editora abre, a janela vazia dele também pergunta
quais teclas os seus dedos conhecem, como faz a página Bem-vindo do IDE: escolha um mapa de teclas ou
mantenha o atual.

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
alterna entre as duas janelas. Ele mostra a janela do IDE na pasta do
chat que você tem aberto (o worktree dele, quando tem um); sem chat aberto, no
projeto do ADE quando os [Projetos](/docs/workspace) estão ligados, senão a janela do IDE que você
usou por último, senão uma nova. **Janela → Mostrar a janela do IDE no projeto** abre
o projeto do chat em vez do worktree dele.

Um worktree abre no IDE como um projeto temporário: ele não é adicionado à sua
lista de Projetos e é esquecido quando a janela do IDE dele fecha. Um projeto que você
já tinha para essa pasta é o que se usa, e ele permanece.

### Como as duas janelas se relacionam

- **Uma lista de chats.** A barra lateral do ADE e a lista
  [Chats](/docs/ai#chats) do painel do IDE são a mesma lista. Um chat adicionado, renomeado,
  arquivado ou excluído em uma aparece na outra imediatamente.
- **Um agente por chat.** Um chat que uma janela do IDE executa aparece ao vivo no ADE:
  as duas mostram a mesma transcrição, e um prompt digitado em qualquer uma vai para o mesmo
  agente. Reabrir no IDE um chat que o ADE executa traz o ADE para a frente
  nesse chat em vez de iniciar um segundo agente.
- **Os arquivos abrem no IDE.** Um link de arquivo na transcrição, e **Abrir no IDE**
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
  ADE aberto, ele só pergunta quando algo está rodando. Fechar o ADE enquanto há chats
  trabalhando pergunta antes (**Fechar e parar**), e o mesmo acontece ao arquivar uma
  sessão que está trabalhando (**Arquivar e parar**); os chats ficam na lista.

O ADE lembra o tamanho, a posição, a largura das colunas e o painel lateral que você deixou
aberto.

## A janela

![A janela do ADE: a barra lateral Sessões lista cinco chats sob Editora e web, um trabalhando, um esperando por você e três concluídos; a transcrição mostra um turno em andamento, com linhas de ferramentas, a resposta do agente e a lista de tarefas fixada acima do compositor; o painel Plano à direita mostra as mesmas quatro tarefas, duas concluídas](/screenshots/docs/ade-window.png "Cinco chats em dois projetos. O aberto está trabalhando no seu próprio worktree, com o plano ao lado.")

- **A barra lateral de sessões** à esquerda lista os seus projetos do IDE, cada um com os seus
  chats.
  **Janela → Mostrar ou ocultar a lista de chats** (`Ctrl+Shift+.`) a oculta ou mostra.
- **A transcrição** no meio mostra o chat aberto, com o
  [cabeçalho da sessão](#the-session-header) acima e o compositor abaixo.
  Com a [vista dividida](#two-sessions-side-by-side) aberta, ela mostra dois chats
  lado a lado, cada um com o seu próprio cabeçalho.
- **O painel lateral** à direita mostra um painel de cada vez, escolhido na
  faixa de botões na borda direita da janela.
- **O cabeçalho** traz os menus (Arquivo, Sessão, Exibir, Janela), o título,
  a etiqueta **Alfa** e **Mostrar janela do IDE**. Em um Mac os menus ficam na
  barra de menus do sistema. O título nomeia o chat que você tem aberto e o projeto dele
  (*hello — calc*, ou *hello — Sem projeto*).
- **A barra de status** mostra mensagens à esquerda, em âmbar quando um chat espera por
  você e em vermelho para um erro. **Exibir → Registro de mensagens** guarda todas elas.

**Exibir → Paleta de comandos** (`Ctrl+Shift+P`, `⇧⌘P` em um Mac, `M-x` no Emacs)
lista os comandos do ADE. `Alt+PgDn` e `Alt+PgUp` (`C-x o` e `C-x O` no
Emacs) movem o foco entre a barra lateral, a transcrição e o painel lateral.

## Sessões

Uma sessão é um chat de agente: a sua transcrição, o seu agente e a pasta em que ele
trabalha.

### Iniciar uma

Pressione **Nova sessão** na barra lateral, ou `Ctrl+Shift+N` (**Agente: Nova
sessão**; `Ctrl+Alt+J` no mapa de teclas IntelliJ IDEA, `⇧⌘U` em um Mac).
`Ctrl+Shift+U` também funciona, exceto em um campo de texto no Linux, onde o método
de entrada o usa para digitar um caractere Unicode. O diálogo pede:

- **Pasta do projeto**: os seus projetos do IDE por nome, na ordem da barra lateral, depois
  as outras pastas que os seus chats usam, depois **Nenhuma** para uma pasta privada e vazia
  que só este chat usa. **Outra pasta…** escolhe outra. O diálogo abre
  no projeto da linha em que você está na barra lateral, ou do chat que você tem
  aberto.
- **Worktree próprio**: se o chat recebe um worktree do Git próprio (veja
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
- **Primeira mensagem** (opcional): enviada quando a sessão começa.

![O diálogo Nova sessão: Pasta do projeto /home/ada/workspace/Editora, Worktree próprio ligado com o nome de ramo readme-badges tirado de master, Agente Claude Code, uma primeira mensagem e os botões Cancelar e Começar](/screenshots/docs/ade-new-session.png "Um novo chat no seu próprio worktree, em agent/readme-badges.")

Pressione **Começar**. Em uma pasta em que você não [confiou](/docs/trusted-folders),
o Editora pede que você confie nela primeiro, como o IDE faz; nada começa se você
recusar. Um chat sem título recebe um a partir do primeiro prompt.

### A barra lateral

A barra lateral mostra os seus projetos do IDE, a mesma lista do seletor de projetos
do IDE, cada um com os seus chats. De cima para baixo:

- **Precisa de você**: todo chat esperando a sua resposta, em uma pasta em que você ainda não
  confiou, ou que falhou e ainda não foi visto, de qualquer projeto, cada um nomeando
  o seu projeto. Ela está sempre aberta, então um projeto recolhido nunca esconde um chat que
  precisa de você. Depois que você abriu um chat que falhou, ele volta para baixo do seu
  projeto com o seu ⊗. Projetos em um host remoto não são listados: o ADE executa
  os seus chats neste computador.
- **Os seus projetos em uso**: os que têm chats, ou uma janela do IDE aberta; o
  usado por último vem primeiro. O título de um projeto mostra o nome, quantos chats
  ele tem e um **+** que inicia uma nova sessão nele.
- **Todos os projetos (N)**: os seus outros projetos do IDE, recolhidos até você abri-los.
- **Outras pastas**: chats em uma pasta que não é um projeto do IDE. **Adicionar como
  projeto** no título de uma pasta a adiciona aos projetos do IDE; o Editora nunca
  faz isso sozinho. Um projeto que você remove no IDE mantém os seus chats; eles
  passam para cá.
- **Sem projeto**: chats em uma pasta privada.

Recolha um título com a seta dele, um clique duplo, ou `Left` e `Right`; o Editora
lembra o que você recolhe. Clique com o botão direito em um título para **Nova sessão aqui**,
**Abrir no IDE**, **Adicionar como projeto** e **Recolher**. Comece a digitar na lista
para filtrá-la: o filtro corresponde a títulos de chat, pastas, ramos e nomes de
projeto, e abre todos os títulos enquanto você digita.

**Janela → Abrir ADE** em uma janela do IDE abre o ADE no projeto dessa janela,
com o chat mais novo dele selecionado. A lista de chats do IDE diz quantos dos
chats do projeto o ADE tem (**2 no ADE**); clique nela para fazer o mesmo.

Em um grupo, os chats fixados vêm primeiro, depois os mais novos. Cada linha mostra o título do chat,
uma segunda linha com **Fixada**, o ramo, há quanto tempo foi usado e o agente,
e, na ponta direita, o pull request do chat e o estado dele. Um título em negrito significa
que aconteceu algo que você ainda não viu.

O ícone antes da borda direita é o pull request do chat, com forma e cor
segundo o estado dele. Passe o ponteiro sobre ele para ler *PR #12 · aberto · verificações aprovadas*; clique nele para mostrar
o painel PR desse chat. Um chat sem pull request não mostra nenhum.

| Ícone | Pull request |
| --- | --- |
| Seta de volta para a base (verde) | Aberto |
| Pontos onde a linha vai ficar (cinza) | Rascunho |
| Linha curvando para a base (roxo) | Integrado |
| Cruz (vermelho) | Fechado |
| Contorno tracejado (cinza) | Ainda não lido nesta janela: mostre o chat uma vez para lê-lo |
| Selo de visto no ícone | Pronta para merge: concluída, e o ramo do worktree dela tem commits que o ramo base não tem (um ícone de ramo leva o selo quando ainda não há pull request) |

O ADE lê só o pull request do chat mostrado, então o ícone de um chat é o que a
forja disse quando você o viu pela última vez nesta janela. Um chat tem um pull
request, então nenhuma contagem segue o ícone.

O ponto na ponta direita diz o que o chat está fazendo:

| Ponto | Estado |
| --- | --- |
| Ponto azul preenchido | Não lida: terminou um turno que você ainda não viu |
| Anel cinza | Trabalhando: um turno está rodando |
| ! em um ponto âmbar | Esperando por você: o agente pediu permissão |
| × em um ponto vermelho | Falhou: o último turno terminou com um erro |
| (nenhum) | Inativa, parada, ou concluída e vista |

Cada estado tem a sua própria forma, então você nunca precisa da cor para diferenciá-los,
e a dica dele e o texto falado da linha o nomeiam. Quando o ponteiro está sobre uma
linha, **…** toma o lugar do ponto: clique nele para o menu da linha (a tecla Menu ou
Shift+F10 abrem o mesmo menu pelo teclado). Quando um chat começa a esperar por
você, a barra de status diz *“título” está à sua espera*.

**Sessão: Ir para a próxima à sua espera** (`Ctrl+Alt+W`) mostra o próximo chat
que espera a sua resposta, depois do selecionado. Quando você responde ao pedido de um chat
e ele não pergunta mais nada, o próximo chat esperando por você vem para a frente
sozinho; desligue isso em **Configurações → Agente de IA → Sessões do ADE**. `Ctrl+1` a
`Ctrl+9` mostram do primeiro ao nono chat da lista como ela aparece.

### Notificações

O ADE publica uma notificação na área de trabalho quando um chat que ele executa espera por você,
termina o turno ou falha. Em **Configurações → Agente de IA → Sessões do ADE** cada um
dos três tem a sua própria escolha: **Nunca**, **Quando não estou olhando para ela** (o
padrão: a janela do ADE não está na frente, ou mostra outro chat; um chat em
qualquer lado da vista dividida conta como mostrado) ou **Sempre**.
Um chat que uma janela do IDE executa notifica a partir dessa janela, como o painel Agente de IA
sempre fez.

**Filtrar sessões** no topo corresponde a títulos, pastas e ramos. Digitar uma
letra na lista vai para o filtro. **Mostrar arquivadas** troca a lista para
os seus chats arquivados.

### Abrir e retomar

Selecionar um chat mostra a transcrição dele, mas nunca inicia o agente. Um chat cujo
agente não está rodando aqui é mostrado somente para leitura a partir do log da transcrição, abaixo de uma
linha com o título dele e um botão **Abrir**. **Abrir** (ou Enter) o retoma,
o que inicia de novo o processo do agente; enviar um prompt a ele pelo
compositor abaixo faz o mesmo, e o prompt é enviado assim que o agente volta. O chat
retomado começa com o que o log dele mostrava. Um agente que reenvia a conversa antiga
ao ser retomado mostra essa conversa em vez disso.

Cada chat iniciado no ADE grava o que a transcrição mostra em um log na sua
pasta do Editora, `sessions/<id>.jsonl`, legível só por você. Chaves de API,
variáveis de ambiente com nome de segredo e formatos de token conhecidos são ocultados
antes de qualquer coisa ser gravada. Excluir o chat exclui o log dele. Um chat de
antes de o Editora manter logs mostra só o título e **Abrir**.

### Localizar nos chats

**Localizar na transcrição** (`Ctrl+F` na transcrição, a tecla de localizar do seu mapa de teclas, ou
**Sessão → Plano e turno → Localizar na transcrição…**)
abre a barra de localização sobre a transcrição mostrada, inclusive a de um chat fechado: Enter e
Shift+Enter percorrem as correspondências, e a entrada que contém uma é
rolada para a vista e marcada.

**Pesquisar nas sessões** (**Sessão → Pesquisar nas sessões…**) pede palavras e as encontra
no log de todos os chats, inclusive os arquivados, sem iniciar um agente. Os
locais encontrados são listados com o chat e as palavras ao redor; escolher
um mostra esse chat com a barra de localização aberta nas palavras.

**Agente: Próximo chat** e **Agente: Chat anterior** (`Ctrl+Shift+]` e
`Ctrl+Shift+[`) percorrem a lista.

Enquanto algum chat trabalha, o Editora impede o computador de entrar em suspensão, para que um
turno longo não seja interrompido.

### Sessões inativas

O agente de um chat é um programa rodando no seu computador, e vários deles usam
muita memória. Então, quando ninguém usou um chat por dez minutos (nenhum turno
rodando, nenhum cartão de permissão, plano ou subagente esperando, e ele não está na tela), o Editora para
o agente dele. O chat mantém a transcrição e o lugar na barra lateral, e o
estado dele não muda: um chat inativo não é um chat que falhou. A transcrição diz
que o agente foi parado.

Abrir o chat (**Abrir**, ou Enter na lista) ou enviar um prompt a ele
o retoma. Enquanto ele é retomado, o nome do agente abaixo do compositor diz
*retomando…*, e a barra de status também; um prompt que você enviou é enviado assim que o
agente volta.

O Editora também mantém no máximo seis agentes rodando ao mesmo tempo em uma janela do ADE. Quando
outro começa, o chat usado há mais tempo que está inativo e fora da tela
cede o agente primeiro. Um chat que está trabalhando ou esperando por você nunca é
parado, então mais de seis podem rodar enquanto estão ocupados. O agente do Editora roda
dentro do Editora e não conta.

### Duas sessões lado a lado

**Sessão: Alternar vista dividida** abre um segundo lado na coluna do meio,
ao lado do chat que você tem aberto. Cada lado tem a sua própria transcrição, a sua própria caixa
final e o seu próprio compositor, então você pode observar um agente trabalhar enquanto responde ao
outro.

- Um lado está focado: uma faixa sobre ele mostra um ponto preenchido, diz
  *(ativo)* e tem uma borda superior mais grossa. A faixa do outro lado mostra um ponto
  vazado.
- Clicar em um lado, ou levar o teclado até ele, o foca.
- Selecionar um chat na barra lateral o mostra no lado focado, e o painel
  lateral segue o chat do lado focado.
- Um chat aparece em um só lado: escolher o chat que o outro lado mostra move
  o foco para lá em vez disso.
- `Alt+PgDn` e `Alt+PgUp` (`C-x o` e `C-x O` no Emacs) visitam os dois lados.
- **Sessão: Alternar vista dividida** de novo fecha o lado que não está focado.

Cada lado reserva espaço para a transcrição e para todo o compositor, incluindo Enviar e os
chips de modelo e de modo: abrir a divisão estreita o painel lateral e,
quando isso não basta (como no tamanho padrão da janela), o oculta e diz
isso. O botão dele na faixa o mostra de novo. Fechar a divisão devolve ao painel a
largura dele.

O ADE lembra a divisão, os chats de cada lado e onde fica o divisor,
e abre com eles da próxima vez. Com a divisão fechada, ele abre com o
chat que você tinha aberto.

### Renomear, fixar, arquivar, excluir

Clique com o botão direito em um chat, ou use o menu **Sessão**, que age sobre o chat selecionado
na lista:

| Ação | Comando | Na lista |
| --- | --- | --- |
| Renomear | **Sessão: Renomear…** | F2 |
| Fixar ou soltar | **Sessão: Fixar ou soltar** | |
| Marcar como lido, ou não lido para voltar a ele | **Sessão: Marcar como lida ou não lida** | |
| Arquivar: o agente para e o chat sai da lista | **Sessão: Arquivar** | Delete ou Backspace |
| Trazer de volta um chat arquivado | **Sessão: Arquivar**, ou **Recuperar** no menu dele | |
| Excluir da lista, depois de perguntar | **Sessão: Excluir…** | Delete ou Backspace em um chat arquivado |

Arquivar oferece **Desfazer** na barra de status. Excluir não pode ser desfeito; os
arquivos de sessão do próprio agente ficam onde o agente os guarda. Se o chat tem um
worktree, arquivá-lo ou excluí-lo também pergunta sobre o worktree (veja
[Remover um worktree](#removing-a-worktree)).

## Worktrees

Em um projeto em um repositório Git, uma nova sessão trabalha em um **worktree do Git
próprio** por padrão: um checkout separado do repositório, em um novo ramo,
para que as alterações do agente fiquem longe da sua cópia de trabalho e dos outros chats.

No diálogo Nova sessão:

- **Worktree próprio** é a chave. A primeira sessão de um projeto o tem ligado; depois
  disso ele começa como a última sessão do projeto o deixou.
- **Nome do ramo** vem depois de um prefixo fixo `agent/`. Deixe-o vazio e o
  ramo recebe o nome a partir do primeiro prompt (`agent/fix-login`, depois
  `agent/fix-login-2` se esse já existir). Um nome que você digita e que um ramo já
  tem é recusado.
- **Ramo base** (depois de **a partir de**) é onde o ramo começa. Vazio significa o
  ramo que o seu projeto tem em checkout; você pode digitar outro ramo ou um commit.

A pasta do worktree é criada **ao lado do repositório**, com o nome
`<repository>-agent-<name>`, o mesmo lugar que os
[chats em worktree próprio](/docs/ai#chats-in-worktrees-of-their-own) do IDE usam. O chat é
listado sob o seu projeto, e a linha dele mostra o ramo. O worktree é
confiável quando o projeto é.

O worktree começa a partir do último commit. Se o seu projeto tem alterações
não confirmadas, a primeira linha do chat diz quantas ele não tem e onde elas
ficam.

Se o worktree não puder ser criado (a base não é um ramo nem um commit, o
repositório ainda não tem commit, o nome já existe ou o Git falha), a barra de status
diz por quê, em vermelho, e nada começa até você escolher **Começar sem
worktree**, que inicia o mesmo chat na pasta do projeto.

Desligue **Worktree próprio** para que o agente trabalhe na própria pasta do projeto.

### Remover um worktree

Quando você arquiva ou exclui um chat que tem um worktree, o Editora verifica o que o
worktree contém e pergunta. **Cancelar** é sempre o padrão.

- **Nada a perder** (nenhuma alteração não confirmada, nenhum commit só no ramo dele):
  **Remover worktree** remove a pasta e o ramo dela.
- **Ele contém trabalho**: a pergunta nomeia a pasta e o ramo e diz o que
  se perderia: alterações não confirmadas, commits que nenhum remoto tem, ou ambos. **Apagar
  worktree** remove a pasta e, com ela, as alterações não confirmadas. Um
  ramo com commits próprios é sempre mantido.

Em qualquer caso, a pergunta também nomeia os arquivos ignorados do worktree (como
`.env`), já que eles vão junto com a pasta.

Responda não e o worktree fica. Desfazer um arquivamento traz o chat de volta, e
mantém o worktree se você desfizer antes de responder; um worktree já removido
continua removido. Antes de ele ir embora, o Editora guarda o estado do worktree, e abrir
o chat de novo recria o worktree a partir dele. Se o ramo dele tiver avançado
enquanto isso, o worktree volta onde estava, em um HEAD destacado, e a
barra de status oferece fazer checkout do ramo.

Quando ainda não se confia na pasta do projeto, o primeiro chat em um worktree pergunta
uma vez se deve confiar no projeto e nos worktrees de agente dele; os worktrees criados
depois não perguntam nada.

### O cabeçalho da sessão

Uma linha acima da transcrição diz onde o chat trabalha:

- **Em um worktree**: o projeto, o ramo base → o ramo do worktree, e
  **+N −M**, as linhas adicionadas e removidas em relação à base, incluindo as alterações
  não confirmadas. Os números acompanham as edições do agente, um momento depois de elas assentarem.
- **Na pasta do projeto**: o projeto e o ramo dele.

Clique no ramo para abrir essa pasta em uma janela do IDE. **Rever** mostra as
alterações do chat no [painel Diff](#diff). O menu **Ramo** reúne as formas de
trazer o trabalho de volta e de passá-lo, descritas abaixo. Quando o chat tem um pull request, o
[banner](#pr) dele fica logo abaixo desta linha.

Depois de um squash ou de um cherry-pick, os números contam só o que mudou desde então: o
trabalho comprimido já está na base. Um comando que não pode agir agora fica
acinzentado nos menus e na paleta, e a dica dele diz por quê. Quando a linha
é estreita, como na vista dividida, o ramo e o menu **Ramo** ficam; o
resto abre espaço, e **Rever** passa para o menu.

### Trazer o trabalho de volta

Em um chat em um worktree, o menu **Ramo** (e os comandos de **Sessão** com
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
estão. As alterações não confirmadas no worktree são confirmadas no ramo dele primeiro;
a pergunta diz isso, e **Enviar ramo…** as nomeia. Nenhum destes roda
enquanto o turno do agente roda, e se o worktree mudar enquanto a pergunta está
aberta, nada é aplicado: olhe de novo e execute de novo.

Nada nunca fica com merge pela metade. Se o merge ou um commit entrar em conflito, ou
a pasta onde a base está em checkout tiver alterações não confirmadas nos mesmos
arquivos, o Editora diz por quê e não muda nada: faça merge da base no ramo
primeiro (ou peça ao agente), ou confirme essas alterações lá.

Depois de um merge, o cabeçalho diz **Merge feito em** e a base, e a barra de status
oferece **Arquivar e remover worktree…**.

### Passar o chat

Um chat pode passar entre a pasta do projeto e um worktree, nos dois sentidos, e continuar
lá com a mesma conversa:

- **Passar para um worktree…**, em um chat na pasta do projeto, cria um
  worktree e leva com ele as alterações não confirmadas do projeto. A pasta do
  projeto fica limpa.
- **Passar para a pasta do projeto…**, em um chat em um worktree, traz os
  commits e as alterações do worktree de volta para a pasta do projeto como alterações
  não confirmadas, para você revisar e confirmar. A pasta do projeto precisa estar limpa, e
  as alterações não podem entrar em conflito com ela; caso contrário nada se move e a
  barra de status diz por quê. O worktree fica até você removê-lo.

Um chat só se move entre turnos, e só quando nenhuma janela do IDE tem arquivos não salvos
na pasta que ele deixa. Um chat com um agente que não seja o agente do Editora só pode
se mover antes do primeiro prompt: esses agentes guardam a sessão na pasta
em que começaram.

## O compositor

A caixa de prompt abaixo da transcrição:

| Tecla | Faz |
| --- | --- |
| Enter | Envia o prompt (**Enviar**); enquanto um turno roda, põe na fila |
| Shift+Enter | Uma nova linha |
| Esc | Para o turno em andamento (**Parar**) |
| `@` | Menciona um arquivo, um símbolo ou as alterações do Git |
| `/` | Os comandos próprios do agente |
| ↑ / ↓ | Os seus prompts anteriores neste chat (em um campo vazio) |

`Ctrl+Shift+J` (**Agente: Ir para o chat**) põe o foco no compositor a partir de
qualquer lugar da janela. Quando o chat roda em uma janela do IDE, o compositor diz
isso, e o que você envia vai para o agente dessa janela.

Quando a linha abaixo da caixa de prompt é curta, por exemplo com um painel lateral aberto
ou em um lado da vista dividida, **📎 Anexar arquivos** mostra só o clipe. Quando há
ainda menos espaço, o nome do agente fica oculto; a linha do chat na barra lateral
ainda nomeia o agente. Os seletores de modelo e de modo e **Enviar** ficam inteiros.

### Menções, anexos e comandos

Como no painel do agente do IDE:

- Digite `@` para mencionar um dos arquivos ou símbolos da pasta do chat, ou as alterações
  do Git dela; o agente recebe o que você menciona junto com o prompt. O primeiro `@` em uma
  pasta a lê, então uma pasta grande leva um momento.
- Clique em 📎, cole arquivos ou uma imagem, ou solte arquivos no campo para anexá-los.
  Cada um aparece como um chip acima do campo; × ou Backspace em um campo vazio o
  retira. O prompt na transcrição diz o que foi junto com ele.
- Digite `/` para os comandos próprios do agente (o `/compact` do Claude Code, por exemplo).
- ↑ em um campo vazio traz de volta os seus prompts anteriores neste chat.

### A fila

Envie enquanto o agente trabalha e o prompt espera em uma fila acima do campo; ele
vai quando o turno termina, um de cada vez, em ordem. Cada prompt na fila tem
**Enviar agora** (para o turno e envia este primeiro), **Editar** (de volta para o
campo) e **Remover**. Se o agente parou, a fila espera por você: **Enviar
agora** põe o prompt de volta no campo e inicia o agente de novo, e Enter
o envia.

### Contexto e uso

Ao lado de **Enviar**, um medidor mostra quanto da janela de contexto do agente o chat
usa, em âmbar a partir de 80 % e em vermelho a partir de 95 %; a dica dele tem os tokens e quanto
a sessão custou, quando o agente informa.

### Modo e modelo

Ao lado de **Enviar**, dois chips mostram o **modelo** e o **modo** da sessão. O modo
diz até onde o agente pode ir sem perguntar: no Claude Code, **Perguntar** pergunta
antes de cada alteração e de cada comando, **Editar** altera arquivos sem perguntar,
**Plano** só examina e planeja, e **Auto** decide cada permissão por conta própria.
Outros agentes listam os seus próprios modos e modelos. Clique em um chip, ou vá até ele com Tab e
pressione Space, para escolher outro; o chip acompanha quando o agente muda por
conta própria (depois que você aprova um plano, por exemplo).

- **Escolher modo…** (`Ctrl+Alt+.`, `⌥⌘.` em um Mac) e **Escolher modelo…** abrem as
  mesmas opções em um seletor; **Próximo modo** (`Ctrl+Alt+Shift+M`, `⌥⇧⌘M`) passa para
  o modo seguinte, como Shift+Tab faz no Claude Code. Eles ficam em **Sessão → Modo
  e modelo**. O próprio Shift+Tab continua movendo o foco para trás.
- Um modo que pula os pedidos de aprovação (Auto, bypass) aparece em âmbar com ⚠: o
  agente age sem perguntar a você.
- Quando o agente oferece um nível de raciocínio, um terceiro chip, **Esforço**, o escolhe.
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
a faz seguir de novo.

O código na transcrição aparece com as cores de sintaxe do tema do seu editor: as linhas que um
cartão Write ou Edit mostra (na linguagem do arquivo, inclusive as linhas removidas, cada uma ainda
marcada com `+` ou `-`), um bloco de código em uma resposta (pela etiqueta de linguagem; um sem
etiqueta só quando é claramente JSON, XML ou HTML), e a saída de uma ferramenta quando ela é
JSON, XML ou HTML. Todo o resto fica simples, e o mesmo vale para um bloco muito longo
até ele estar completo.

Enquanto um turno roda, a lista de tarefas atual do agente fica fixada acima da transcrição
(*Tarefas · 2 de 4*), e ela se recolhe em uma linha quando o turno termina.

Quando o agente tem um plano para você aprovar, a transcrição o mostra em um
**cartão de plano**: o próprio plano (as primeiras 20 linhas, com **Mostrar o plano
inteiro** para um mais longo), depois **Implementar**, **Só aprovar**, **Rejeitar**
e **Abrir plano**. Um agente que pergunta com as suas próprias palavras, como o Claude Code faz,
tem essas respostas em **Mais**. Um plano escrito no modo de plano é a resposta
logo acima do cartão. Depois que você responde, os botões somem e o cartão diz o que
foi feito do plano (*o agente executa-o*, *o seu próximo prompt inicia o
trabalho*, *Plano rejeitado*); o plano fica ali para ser lido de novo. O plano espera até você
respondê-lo, mesmo enquanto você olha outro chat, e o agente não é parado
nesse meio tempo. Escolher outro modo no compositor também conta como resposta. Cada turno que alterou arquivos termina com um resumo: **Manter
tudo** marca todos os arquivos como revisados, **Revisar** abre o painel [Diff](#diff) nesse
turno, **Desfazer** devolve os arquivos do turno ao que eram (depois de perguntar, e nomeando os turnos
posteriores que alteraram os mesmos arquivos: um arquivo aberto recebe uma edição que pode ser desfeita, um
arquivo fechado é gravado no disco com uma cópia no Histórico local feita antes), e
**Salvar tudo** salva os arquivos que uma janela do IDE
tem abertos com alterações não salvas.

### Rebobinar até um prompt

Aponte para um dos seus prompts na transcrição e pressione o botão **↶** dele, ou
clique nele com o botão direito e escolha **Rebobinar até aqui…**, para desfazer o que o agente fez a partir
desse prompt. Pelo teclado, pressione a tecla Menu ou Shift+F10 na
transcrição: isso abre esse menu para o prompt mais novo na tela, ou para o cartão
ao qual você foi com `Alt+↑` e `Alt+↓`. **Sessão ▸ Rebobinar até aqui…** faz o mesmo para qualquer
prompt: lista os prompts que você ainda pode rebobinar, do mais novo para o mais antigo, para você
escolher um.

- Os arquivos que o turno desse prompt e todos os turnos posteriores alteraram voltam a como
  estavam antes desse turno. Os arquivos que o agente não alterou não são tocados.
- Primeiro uma pergunta lista todos os arquivos, nomeados a partir da pasta do chat, e o que
  acontece com cada um. Nada muda até você escolher **Rebobinar e editar**.
- Um arquivo que você editou depois que o agente o deixou volta à cópia do Histórico local
  de antes desse turno, e a pergunta diz que as suas edições desde então são
  substituídas. Um arquivo que o agente criou fica para você excluir.
- Um arquivo aberto é restaurado como uma edição que você pode desfazer. Um arquivo fechado recebe uma
  cópia no Histórico local primeiro.
- Os prompts rebobinados são marcados com **↶ Rebobinado**, e o primeiro volta
  para o compositor, para você editá-lo e enviá-lo de novo.
- Se alguns arquivos não puderam ser restaurados (um em que você digitou nesse meio tempo), a
  transcrição diz quais, e os prompts não são marcados: execute **Rebobinar até
  aqui…** de novo para o resto.

O agente não esquece esses turnos: os agentes não têm como desfazê-los.
O seu próximo prompt diz a ele quais arquivos foram restaurados, e essa nota aparece abaixo do
prompt. Enquanto um turno roda, Rebobinar espera: pare o turno primeiro, ou deixe-o
terminar.

### Os botões do resumo

Quando um turno termina, um cartão de resumo fecha a transcrição: se o turno
terminou, as tarefas dele e os arquivos que alterou. Quando o turno alterou arquivos, ele
também tem **Revisar** e **Desfazer**. O próximo prompt remove o cartão.

Todo botão do cartão de plano e do cartão de resumo também é um comando na
Paleta de comandos e no menu **Sessão**: **Implementar o plano**, **Só aprovar
o plano**, **Rejeitar o plano…**, **Abrir o plano**, **Revisar o último
turno**, **Desfazer o último turno…** e **Tentar de novo o turno falhado**. A paleta também
tem **Pressionar o primeiro botão do resumo** e **Pressionar o segundo botão do resumo**. Eles não têm teclas
próprias; você pode atribuir algumas no seu [mapa de teclas](/docs/keymaps). Enquanto um
cartão não aparece, os comandos dele ficam acinzentados e dizem por quê.

Em vez disso, um agente pode oferecer uma pergunta e até dois botões próprios. Ele
faz isso terminando a resposta com um comentário que a transcrição não mostra:

```text
<!-- editora:ask {"question": "Run the tests now?", "buttons": [
  {"label": "Yes, run them", "reply": "Yes, run the tests."},
  {"label": "Open Diff", "command": "tool.adeDiff"}]} -->
```

Um botão **reply** envia o texto dele como o seu próximo prompt. Um botão **command**
só mostra um dos painéis laterais: Diff (`tool.adeDiff`), PR (`tool.adePr`),
Executar (`tool.adeRunTest`), Plano, Tarefas, Terminal, Arquivos ou Problemas. A
caixa mostra qualquer outro comando como texto simples e nunca o executa. Para ter esses
botões, peça-os ao seu agente no `AGENTS.md` ou no `CLAUDE.md` do projeto.

## Aprovações

Quando o agente quer executar um comando, alterar um arquivo ou usar uma ferramenta que precisa de
permissão, o chat mostra **!** e a transcrição mostra o mesmo cartão de permissão
que o painel do IDE. Quando um dos subagentes do agente pede (a ferramenta
`Agent` do Claude Code, por exemplo), o cartão começa com o nome dele: *Subagente “Check
the tests”: Run mvn test*. Escolha por quanto tempo a resposta vale:

- **Permitir uma vez**: só este pedido.
- **Permitir nesta sessão**: até a sessão do agente deste chat terminar (o agente
  sai, você arquiva o chat ou fecha a janela). Os outros chats continuam perguntando.
- **Permitir sempre neste projeto**: para todo chat neste projeto, tanto no ADE
  quanto nas janelas do IDE.

Para um comando, uma resposta lembrada cobre o programa e o subcomando dele
(permitir `git status` não permite `git push`); o cartão diz o que ela
cobre. Rejeitar, ou Esc no cartão, nega desta vez. **Rejeitar com um
motivo…** abre um campo: o que você escreve vai para o agente como o seu próximo
prompt, depois que o pedido é negado. Um cartão respondido se recolhe em uma linha que
diz o que foi pedido e como você respondeu. As regras do cartão são as
mesmas do IDE: veja a página [Agente de IA](/docs/ai#ai-agent).

**Agente: Permitir** (`Ctrl+Alt+Y`), **Agente: Permitir nesta sessão**
(`Ctrl+Alt+Shift+Y`) e **Agente: Rejeitar** (`Ctrl+Alt+X`) respondem ao pedido em espera mais antigo
do chat aberto, tanto no ADE quanto em uma janela do IDE. Um pedido
respondido em uma janela aparece como respondido na outra.

Para retirar uma resposta "Sempre", abra **Configurações → Agente de IA → Solicitações sempre
permitidas** (a partir de uma janela do IDE) e use **Remover** nela; o agente pergunta de novo.

## Painéis laterais

A faixa na borda direita da janela tem um botão por painel. Pressione um para mostrar
esse painel e entrar nele; pressione-o de novo para ocultar a coluna e voltar à
transcrição. **Janela → Painéis laterais** e a paleta de comandos (**Painel lateral:
Diff**, **Painel lateral: Plano**, …) fazem o mesmo. Os painéis seguem o chat aberto na
transcrição; os painéis de pasta seguem a pasta em que ele trabalha (o worktree dele,
senão o projeto).

Um painel oculto não faz nenhum trabalho, então ter muitos chats não custa nada a mais
nos painéis que você não está olhando. Shift+F10 ou a tecla Menu abre o menu de
uma linha em todos os painéis.

### Plano

O plano atual do chat aberto: *2 de 5 concluídas* com uma barra de progresso, depois uma linha
por tarefa com ☐ por fazer, ◐ em curso ou ☑ concluída, e a prioridade do agente
(Alta, Média, Baixa) quando ele envia uma. Um novo prompt o esvazia até o agente
enviar o plano desse turno. **Plano: Copiar tarefa** (também o seu atalho de copiar) e **Plano:
Copiar plano** copiam como uma lista de verificação em Markdown.

Acima das tarefas ele mostra o plano que espera a sua resposta e, depois que você
o aprova, o plano aprovado (*Plano aprovado, turno 3*) enquanto o agente
o executa. Uma tarefa que você selecionou continua selecionada enquanto o agente atualiza o
plano, e um comentário que você começou a escrever espera por você quando você volta a
esse chat.

### Tarefas

Todas as listas de tarefas que o agente enviou nesta sessão, da mais recente para a mais antiga: quando
chegou, até onde foi (◐ **Em curso**, ☑ **Concluída**, ◌ **Parada** com tarefas
restantes), *N de M concluídas* e as primeiras tarefas. **Tarefas: Copiar lista de tarefas** copia
a selecionada.

### Diff

O que o chat aberto alterou, arquivo por arquivo e bloco por bloco. A caixa no topo
escolhe o que comparar:

- **o ramo** (primeiro, para um chat em um worktree): o worktree em relação ao
  ponto em que o ramo dele saiu da base, confirmado e não confirmado, incluindo os arquivos
  novos;
- **Alterações do agente ainda não mantidas**: o que o agente escreveu e você ainda não manteve;
- **um turno**: o que esse turno escreveu. O **Revisar** do resumo de um turno abre isto.

Cada arquivo mostra as suas contagens `+N −M` e quais turnos o escreveram; cada bloco mostra
as suas linhas, nas cores de sintaxe do arquivo.

![O painel Diff ao lado de um chat concluído: agent/shelf-trim contra master, 2 arquivos, 3 blocos, 1 mantido; o bloco mantido na linha 23 de Shelf.java está recolhido no título, e os blocos na linha 64 de Shelf.java e na linha 43 de ShelfTest.java mostram as linhas removidas e adicionadas](/screenshots/docs/ade-diff-pane.png "O ramo de um chat de worktree em relação à sua base, com um bloco mantido.")

#### Manter e Desfazer

- **Manter** (`K`) em um bloco do agente o marca como revisado: ele sai da lista, e
  os outros blocos do arquivo ficam. Manter não altera nenhum arquivo.
- **Manter** em um bloco do ramo o recolhe como mantido, enquanto a janela está aberta: uma
  ajuda de leitura, não uma alteração do Git. `K` de novo o expande.
- **Desfazer** (`U`) põe as linhas antigas do bloco de volta no arquivo: uma edição que pode ser desfeita
  em um buffer aberto, ou uma gravação com uma cópia no Histórico local antes, para um arquivo
  fechado. A barra de status oferece **Desfazer** para trazer o bloco de volta. Se o arquivo
  mudou desde que o painel o leu, nada muda e a barra de status diz isso.

Depois de Manter ou Desfazer, o próximo bloco é selecionado, então `K K K` percorre a lista.

**Marcar como revisado** (`R`) em um arquivo recolhe os blocos dele em todos os escopos até
o texto dele mudar de novo; o chat se lembra disso. **Enviar comentários** (`S`) envia
todos os comentários de revisão abertos nos arquivos do chat ao agente dele como um só prompt,
agrupados por arquivo e linha.

| Tecla | Faz |
| --- | --- |
| K | Mantém o bloco (em um bloco do ramo já mantido: deixa de mantê-lo) |
| U | Desfaz o bloco |
| Alt+↓ / Alt+↑ | Bloco seguinte / anterior, voltando ao início nas pontas |
| Enter | Abre a primeira linha alterada do bloco no IDE (em uma linha de arquivo: o arquivo) |

As mesmas ações são **Diff: Manter bloco**, **Diff: Desfazer bloco**, **Diff: Próximo
bloco**, **Diff: Bloco anterior**, **Diff: Abrir no IDE** e **Diff: Atualizar**.

### Terminal

Um terminal na pasta do chat: o próprio terminal do IDE, com as suas abas, **+**
para outro shell, localização, links e configurações. Cada pasta mantém o seu terminal
enquanto um chat trabalha nela, então trocar de chat e voltar encontra o seu shell como você
o deixou; os shells terminam quando nenhum chat trabalha mais nessa pasta, ou quando
a janela fecha. Quando um programa ainda roda em um deles, o Editora pergunta antes,
antes de fechar a janela, sair, ou arquivar ou excluir o último chat
dessa pasta, como faz com os terminais do IDE (Configurações → Terminal → **Perguntar
antes de fechar um terminal que está executando um programa**). Uma pasta em outra máquina (SSH, WSL, um contêiner) recebe o seu
shell lá. `Alt+PgDn` ou `Shift+Esc` sai do terminal. As teclas próprias do ADE
continuam funcionando enquanto o terminal tem o teclado: os painéis laterais, os
comandos de sessão, as respostas do plano e do cartão de permissão, e **Alternar
vista dividida**. Para reservar uma delas para o shell, adicione-a com um `-` na frente
em Configurações → Terminal → **Comandos que chegam ao Editora** (`-ade.toggleSplit`,
ou um grupo inteiro: `-ade.*`). **Abrir no IDE** mostra o próprio
Terminal da janela do IDE nessa pasta.

### Arquivos

Uma árvore somente leitura da pasta acima de um visualizador somente leitura do arquivo selecionado.
Os arquivos que o agente alterou neste chat são marcados com ✎, e as pastas que contêm um, com •.
Depois de **Rebobinar até aqui**, um arquivo que só os turnos rebobinados alteraram perde a marca.
Enter ou um clique duplo abre um arquivo no IDE (na linha do cursor do visualizador
quando o visualizador mostra esse arquivo).
**Arquivos: Voltar a ler** lê a árvore e o visualizador de novo. `.git` fica de fora.

### Executar

**Em execução**, no topo, lista as aplicações que rodam a partir da pasta do chat: um
servidor que o agente iniciou no próprio shell (`./mvnw spring-boot:run &`), um
programa que uma janela do IDE executa ali, e qualquer outra coisa escutando em uma porta com
a pasta de trabalho dentro da pasta do chat. Cada linha tem um nome curto (*Spring
Boot · DemoApplication*, *node server.js*), as suas portas e de onde veio:
*iniciada pelo agente*, *a partir do IDE* ou *fora do ADE*. A lista se atualiza
a cada poucos segundos enquanto o painel aparece, e para quando você o oculta.

- **Abrir** abre `http://localhost:<port>` no seu navegador.
- **Registo** mostra a saída da aplicação: a janela Executar de uma execução do IDE, ou o arquivo para o qual o
  comando do agente a enviou (`> app.log`, `| tee app.log`). Sem nenhum dos dois,
  não há botão Registo.
- **Parar** encerra a aplicação. Uma execução do IDE para como o seu próprio botão Parar faria. Qualquer
  outro processo só é parado depois que você diz sim; ele tem alguns segundos para
  encerrar de forma limpa, depois é finalizado. O Editora nunca para o processo de outro
  usuário.

Tab percorre os botões de uma linha, Enter em uma linha a abre, e Shift+F10 ou
a tecla Menu abre o menu dela. Os comandos são **Executar: Abrir a aplicação no navegador**,
**Executar: Mostrar o registo da aplicação** e **Executar: Parar a aplicação**.

No Windows, o Editora não consegue ler a pasta de trabalho de outro programa, então ele lista
um programa só quando a linha de comando dele nomeia a pasta (`java -jar C:\work\app\target\app.jar`); um iniciado com um caminho relativo fica de fora.

Abaixo disso, a última execução de testes na pasta, ao vivo: ◐ Em execução, ✔ Passaram ou ✖ Falharam com
as contagens, depois uma linha por teste, falhas primeiro, e a falha do teste
selecionado abaixo da lista. Estas são as execuções que o agente inicia sem nenhuma janela do IDE
na pasta. Quando uma janela do IDE tem a pasta aberta, as execuções do agente vão para
os Resultados dos testes dessa janela, e o painel diz isso. Enter abre o
código-fonte de um teste no IDE.

### Problemas

O que os servidores de linguagem relatam sobre os arquivos que este chat alterou, erros
primeiro: *Erros 0, avisos 1, outros 0, nos arquivos que este chat alterou (1)*.
Enter ou um clique duplo abre a linha no IDE. Quando uma janela do IDE tem a
pasta aberta, a sua própria janela Problemas tem o relatório, e o painel diz isso.

### PR

O pull request do chat, lido por meio do `gh` (GitHub) ou do `glab` (GitLab) da mesma
forma que as janelas de ferramentas GitHub e GitLab do IDE.

- **Ainda sem pull request:** o ramo do chat em relação à base (*agent/fix →
  main: à frente 3, atrás 1*), se ele foi enviado, e **Abrir PR…**.
- **Um pull request:** o título, o estado e os checks, a lista de checks (✓ passou,
  ✗ falhou, ○ pendente) e os comentários de revisão, os não resolvidos primeiro. Enter ou um
  clique duplo em um comentário abre o arquivo dele na linha dele no IDE. Clique com o botão direito em um
  comentário ou em um check para abri-lo ou copiá-lo. **Abrir no IDE** abre o pull request
  na vista de revisão do IDE.

**Abrir PR…** (também **Sessão: Abrir PR…** na paleta de comandos) redige
o título e a descrição a partir do título do chat e do último resumo dele. Você pode editar
os dois. Nada é enviado até você confirmar. Então ele envia o ramo, abre o
pull request contra a base, e o chat se lembra dele. Quando falta
algo (nenhum remoto, `gh` não instalado, sessão não iniciada, nada a oferecer), ele
diz o quê.

Quando um chat tem um pull request, um banner fino acima da transcrição mostra o
estado e os checks dele. **Corrigir checks** aparece quando um check falhou. Ele põe uma mensagem
no compositor nomeando os checks com falha, com o fim do log deles, para você
ler, editar e enviar. Ele nunca a envia. O pull request só é lido de novo
enquanto a janela do ADE tem o foco e o chat está sendo mostrado, com frequência cada vez menor
quanto mais tempo nada muda.

Quando o pull request recebe merge, o chat é arquivado, com Desfazer na linha de
mensagens. O worktree dele fica até você removê-lo.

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
| Chat anterior / seguinte | `agent.previousChat`, `agent.nextChat` | `Ctrl+Shift+[` / `]` | `⇧⌘[` / `]` | `C-S-[` / `]` |
| Região seguinte / anterior | `window.other`, `window.otherReverse` | `Alt+PgDn` / `Alt+PgUp` | `⌥PgDn` / `⌥PgUp` | `C-x o` / `C-x O` |
| Paleta de comandos | `palette.show` | `Ctrl+Shift+P` | `⇧⌘P` | `M-x` |
| Todas as teclas, em uma lista | `help.keyboardShortcuts` | `Ctrl+/` | `⌘/` | `M-;` |
| Próximo chat esperando por você | `ade.nextWaiting` | `Ctrl+Alt+W` | `⌥⌘W` | `C-M-w` |
| Do primeiro ao nono chat da lista | `ade.goToSession1` … `9` | `Ctrl+1` … `9` | `⌘1` … `9` | `C-1` … `9` |
| Painel Diff, Plano, Terminal, Arquivos, Executar, Problemas, PR, Pré-visualização, Histórico, Git | `tool.adeDiff` … `tool.adeGit` | `Ctrl+Alt+1` … `9`, `0` | `⌥⌘1` … `9`, `0` | `C-M-1` … `9`, `0` |
| Permitir uma vez | `agent.permission.allow` | `Ctrl+Alt+Y` | `⌥⌘Y` | `C-M-y` |
| Permitir nesta sessão | `agent.permission.allowAlways` | `Ctrl+Alt+Shift+Y` | `⌥⇧⌘Y` | `C-M-S-y` |
| Rejeitar | `agent.permission.reject` | `Ctrl+Alt+X` | `⌥⌘X` | `C-M-x` |
| Marcar como lido ou não lido | `ade.toggleUnread` | `Ctrl+Alt+U` | `⌥⌘U` | `C-M-u` |
| Fixar ou soltar | `ade.togglePin` | `Ctrl+Alt+Shift+P` | `⌥⇧⌘P` | `C-M-S-p` |
| Arquivar | `ade.archiveSession` | `Ctrl+Alt+Shift+A` | `⌥⇧⌘A` | `C-M-S-a` |
| Abrir ou fechar a vista dividida | `ade.toggleSplit` | `Ctrl+Alt+\` | `⌥⌘\` | `C-M-\` |
| Escolher o modo | `agent.selectMode` | `Ctrl+Alt+.` | `⌥⌘.` | `C-M-.` |
| Próximo modo | `ade.cycleMode` | `Ctrl+Alt+Shift+M` | `⌥⇧⌘M` | `C-M-S-m` |

No mapa de teclas Sublime Text no Linux e no Windows, chat anterior e seguinte são
`Ctrl+Alt+Shift+[` e `]`. A paleta do mapa de teclas IntelliJ IDEA é
`Ctrl+Shift+A`, e a do VS Code também abre com F1. No mapa de teclas IntelliJ IDEA em
um Mac, `⌘1` … `⌘9` continuam sendo as janelas de ferramentas dele, então os chats são `⌃1` … `⌃9`.

No ADE, a tecla que alterna um comentário no editor (`Ctrl+/`, ou `M-;`
no Emacs) lista em vez disso todas as teclas da janela: a paleta de comandos, mostrando
só os comandos que têm uma tecla. Estas teclas não fazem nada em uma janela do IDE,
onde o comando não existe: a tecla segue para o que tem o foco.
**Agente: Parar** não tem atalho próprio; Esc no compositor para o turno.

Teclas dentro de uma lista ou de um campo focado:

| Onde | Teclas |
| --- | --- |
| Lista de sessões | Enter abre, F2 renomeia, Delete ou Backspace arquiva (exclui um chat arquivado), ↑ ↓ pulam os títulos, digitar vai para o filtro, Shift+F10 ou a tecla Menu abre o menu da linha |
| Compositor | Enter envia (põe na fila enquanto um turno roda), Shift+Enter adiciona uma linha, Esc para, `@` menciona, `/` comandos, ↑ ↓ prompts anteriores |
| Painel Diff | K mantém, U desfaz, Alt+↓ / Alt+↑ bloco seguinte / anterior, Enter abre no IDE |
| Transcrição | Page Up / Page Down, Ctrl+Home / Ctrl+End; Enter ou Space abre uma chamada de ferramenta; Alt+↑ / Alt+↓ vão para o cartão anterior / seguinte, a tecla Menu abre o menu dele, Esc o solta; Ctrl+F (o localizar do seu mapa de teclas) localiza nela |
| Cartão de permissão | ↑ ↓ escolhem, Enter responde, Esc nega |
| Diálogo Nova sessão | Space ou Enter alterna a chave **Worktree próprio** |

## O que precisa de uma janela do IDE

O ADE serve para executar e revisar agentes. Para isto, use uma janela do IDE
(**Mostrar janela do IDE**):

- **Editar arquivos você mesmo.** O painel Arquivos e o painel Diff só leem e
  mantêm ou desfazem; todo **Abrir no IDE** vai para uma janela do IDE.
- **Configurações**, incluindo mapas de teclas e as solicitações sempre permitidas.
- **As ferramentas do agente que só existem em uma janela.** Um chat sem janela do IDE na pasta dele
  pode ler, pesquisar, editar, usar o Git, os servidores de linguagem, o Histórico local, comentários de
  revisão e executar testes, mas não recebe depuração, as ferramentas do Spring Boot,
  propostas de edição nem a exibição de um arquivo. Abra a pasta em uma janela do IDE para dar
  essas ferramentas ao agente.
- **Execuções de programas e resultados de testes de uma pasta que uma janela do IDE tem aberta.** Os
  resultados de testes do painel Executar e o painel Problemas mostram só o que roda sem
  uma janela; a seção Em execução do painel Executar também lista as execuções da própria janela.

As ferramentas do próprio Editora não precisam de janela do IDE: enquanto o [servidor MCP](/docs/mcp) está
ligado, o agente de um chat as recebe (diagnósticos, definições e referências, resultados
de testes, histórico local), e uma pesquisa ou pergunta que não nomeia nenhum arquivo é sobre
a pasta do chat.

## Ainda não disponível

O ADE está em alfa. Isto está por vir:

- blocos do ramo mantidos entre sessões;
- escolher entre a pasta do projeto e um novo worktree no próprio
  compositor, e uma lista de ramos para a base;
- uma configuração para impedir que o ADE mantenha o computador acordado enquanto um chat trabalha;
- a tela de primeira execução do design, com os seus projetos recentes para escolher.

## Solução de problemas

**Nada acontece quando abro um chat ou envio algo a ele.** A barra de status diz *A IA está
desativada, por isso nenhum agente pode ser executado*: pressione **Ativar IA** ao lado, ou ligue
**Ativar IA** e o **Agente de IA** em [Configurações → IA](/docs/ai#turning-it-on)
a partir de uma janela do IDE.

**O agente não começou: a pasta não é confiável.** Você recusou a pergunta de
confiança. Abra o chat de novo e confie na pasta, ou confie nela em
[Pastas confiáveis](/docs/trusted-folders).

**O IDE diz que o chat está "Já em execução em outro lugar".** O ADE (ou outra
janela do IDE) executa esse chat, e o Editora o trouxe para a frente em vez de iniciar
um segundo agente. Use-o lá, ou pare-o lá primeiro.

**Um chat retomado não mostra os turnos anteriores.** O chat foi iniciado antes de o
Editora manter logs de transcrição, e o agente dele não reenvia a conversa antiga
quando um chat é retomado. Os novos prompts continuam funcionando, e o agente ainda tem o seu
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

**Os menus mostram "Mostrar ou ocultar a lista de chats".** Esse é o comando da barra lateral, com o nome
da lista Chats do painel do IDE; ele mostra e oculta a barra lateral de sessões.

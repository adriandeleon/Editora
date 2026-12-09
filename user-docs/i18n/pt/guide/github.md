---
title: GitHub
description: "Revise, faça checkout e crie pull requests, envie revisões, acompanhe as verificações de CI e leia os logs de CI com falha, tudo pela sua própria CLI gh."
source: 334ebb1c0733
---

O Editora conversa com o GitHub pela [CLI `gh`](https://cli.github.com) que você
já tem instalada e autenticada. **O Editora nunca lida com um token.** Ele
chama o `gh`, da mesma forma que a [integração com o Git](/docs/git) chama
o `git`, então tudo o que o `gh` alcança, o Editora alcança, incluindo o GitHub
Enterprise, sem nenhuma configuração de host própria.

Ela vem **ativada por padrão**, mas se ativa sozinha, então fica invisível até que tudo
isto seja verdade:

1. A integração com o GitHub está ativada em **Configurações → Controlo de versões → GitHub**,
   e o [suporte a Git](/docs/git) está ativado.
2. O `gh` está no seu `PATH` (ou a localização dele está definida em **Comando / caminho do gh** nessa
   página das Configurações, ou com **GitHub: Definir o comando gh…**, `github.setCommand`;
   um caminho com espaços funciona). Quando nada é executado no caminho que você definiu, a
   linha **Detetado** da página diz **Nenhum gh em** esse caminho.
3. O `gh` está autenticado (`gh auth status`).
4. Um dos remotos do repositório aponta para um host do GitHub.
5. O repositório tem um pull request, uma issue ou uma execução de workflow abertos.

Se alguma dessas condições falhar, a janela de ferramentas e o indicador da barra de status não aparecem, e
cada comando informa o motivo.

### Requisitos e hosts

- O **`gh` 2.50 ou mais recente** é necessário para o [indicador de
  verificações da barra de status](#ci-checks-in-the-status-bar) e para **GitHub: Mostrar verificações do
  pull request**. Com um `gh` mais antigo, todo o resto funciona; as Configurações, o Doctor e o
  comando de verificações dizem qual versão é necessária.
- O **`gh` 2.81 ou mais recente** é necessário para o nome da conta na
  [linha de informações](#the-info-row) da janela de ferramentas.
- **Qualquer remoto conta**, não só o `origin`, e as duas formas de URL são reconhecidas,
  incluindo a forma scp sem usuário (`github.example.com:org/repo`).
- **Aliases de host SSH e porta 443**: um remoto como `git@github-work:org/repo.git`,
  cujo host é um alias `Host` no `~/.ssh/config` (duas contas em um mesmo site), é
  reconhecido pelo host que o alias representa, como o `ssh -G` o informa (na
  máquina em que o repositório está, no caso de uma pasta remota). O endereço
  SSH pela porta 443 do GitHub, `ssh.github.com`, conta como github.com. Depois que você edita o
  `~/.ssh/config`, ou um arquivo que ele inclui com `Include`, os novos aliases são
  detectados sozinhos; **GitHub:
  Atualizar** pergunta ao `ssh` de novo.
- **GitHub Enterprise**: um host é tratado como GitHub quando o `gh` tem uma conta
  nele, então um host Enterprise para o qual você executou `gh auth login --hostname` funciona como o
  github.com.
- **Pastas remotas**: um repositório em uma [pasta remota](/docs/remote) usa o
  `gh` do próprio host, autenticado lá (um comando **GitHub CLI** por host pode ser definido
  em Configurações → Remoto). Os links continuam abrindo no seu navegador local.
- **Contêineres e WSL**: um projeto cujas ferramentas [são executadas em um contêiner](/docs/remote#tools-in-a-container)
  ou em uma distribuição WSL usa o `gh` encontrado ali, autenticado ali.

### Quando o suporte a Git está desativado ou o GitHub não pode ser alcançado

O GitHub depende da integração com o Git. Com o suporte a Git desativado, todo comando do GitHub
diz que os recursos do GitHub precisam do suporte a Git e nomeia o comando que o ativa
(**Exibir: Alternar suporte a Git**, `view.toggleGit`).

Estar offline não desativa a integração. Se o `gh` tem uma conta, mas o GitHub
não pode ser alcançado para verificar o login, os comandos e a janela de ferramentas continuam
disponíveis, as Configurações mostram que o login não pôde ser verificado, e um comando
que continua sem alcançar o GitHub mostra o erro de rede do próprio `gh`. Um login que
o GitHub rejeita é informado como tal, com o conselho de executar `gh auth refresh`.
Com contas em vários hosts, um repositório no host cujo login foi
rejeitado avisa isso, com o comando para esse host (`gh auth refresh -h <host>`),
em vez de a janela de ferramentas simplesmente ficar oculta. Um fork com um remoto nesse host
e outro em um host autenticado continua funcionando, a menos que o remoto que o `gh` usaria
(primeiro `upstream`, depois `github`, depois `origin`) seja o rejeitado. Uma organização que exige
login único (SAML) para o token do `gh` é informada uma vez, com o conselho de
autorizar o `gh`; o Editora não fica perguntando de novo até você executar **GitHub: Atualizar**.

## Autenticação

A autenticação acontece fora do editor. Execute:

```bash
gh auth login
```

O Editora lê o resultado, mas nunca armazena, pede ou transmite uma
credencial própria. Um `gh` ausente ou desconectado é verificado de novo na próxima
vez que um comando do GitHub precisar dele, então instalar o `gh` ou fazer login vale
sem reiniciar. **GitHub: Atualizar** (`github.refresh`) o detecta de novo sob
demanda.

## Revisar um pull request

**GitHub: Revisar diff da pull request…** (`github.viewPrDiff`) lista os pull requests
abertos e abre o que você escolher como uma aba **Arquivos modificados** (Files changed), inspirada na
própria visualização de revisão do GitHub:

- Cada arquivo alterado é listado com a letra de status e as contagens `+` / `−`
  por arquivo.
- A descrição do pull request é renderizada como **Markdown** em um cartão acima da lista.
  Descrições longas se recolhem atrás de um botão *Mostrar mais*.
- Clicar em um arquivo abre o **diff somente leitura** desse arquivo (base contra head).
- **Abrir todos os N arquivos** abre todos os arquivos de uma vez. Acima de uma dúzia de arquivos, pede confirmação antes.

A aba também traz os links *Abrir no GitHub*, *Enviar revisão…* e *Atualizar*
(`github.openReviewedPr`, `github.submitReview`, `github.refreshReviewedPr`),
e **Abrir todos os N arquivos** é **GitHub: Abrir todos os arquivos revistos**
(`github.openReviewedFiles`) na paleta. Um
pull request de um único arquivo abre a mesma aba, para que a descrição e esses links
continuem acessíveis. Executar o comando de novo em um pull request que você já tem aberto
seleciona de novo e atualiza essa aba em vez de abrir uma segunda.

![Uma aba de arquivos modificados de um pull request: a descrição renderizada como Markdown em um cartão, os links Abrir no GitHub, Enviar revisão… e Atualizar, e os arquivos alterados listados com as letras de status e as contagens de mais e menos](/screenshots/docs/github-pr-review.png "Revisar diff da pull request: a descrição, a lista de arquivos e um diff somente leitura a um clique de distância.")

Dentro de qualquer diff somente leitura, `n` e `p` vão para a próxima alteração e para a anterior, então
você pode ler um arquivo de ponta a ponta sem tocar no mouse. Cada bloco é mostrado
nos números de linha reais, e uma quebra de linha final ausente é marcada.

### Arquivos vistos e alterações desde a sua última revisão

Cada linha de arquivo tem uma caixa **Visto**, e o cabeçalho conta quantos arquivos você
já viu. As marcas são as do próprio GitHub, as mesmas do site: elas
acompanham você em outros computadores, e o GitHub limpa a marca de um arquivo que
muda depois que você o viu.

Quando o pull request tem commits novos desde a sua última revisão enviada,
**Alterações desde a sua última revisão** abre uma aba de revisão só com o que mudou
entre o commit que você revisou e o head. Se o ramo passou por rebase ou merge
desde então, o GitHub compara os dois commits como estão, então alterações do
ramo base também podem aparecer; a barra de status avisa. Se um push forçado removeu o
commit que você revisou, o GitHub não consegue compará-lo e o Editora avisa.

### Pull requests grandes

O GitHub se recusa a produzir um único diff para um pull request com mais de 300
arquivos ou 20.000 linhas. O Editora então monta a revisão a partir da lista de arquivos do GitHub
em vez disso, e um aviso na aba de revisão diz isso. Os arquivos cujas alterações são grandes
demais para essa lista são contados no aviso e podem ser abertos no GitHub. Se a
própria lista vier cortada, a aba diz quantos arquivos mostra.

Os seletores por trás de **Revisar diff da pull request…** e **Fazer checkout da pull request…**
listam os primeiros 200 pull requests abertos e avisam quando há mais; a janela de
ferramentas pode carregar o resto.

### Enviar uma revisão

**GitHub: Enviar revisão da pull request…** (`github.submitReview`), ou o link *Enviar
revisão…* na aba de revisão, abre um pequeno formulário: escolha **Aprovar**, **Solicitar
alterações** ou **Comentar**, e adicione um corpo. O formulário começa em **Comentar**, então
enviá-lo sem nada digitado não faz nada; uma aprovação precisa ser escolhida, e
só então o corpo pode ficar vazio. O formulário continua aberto enquanto o `gh` é executado e mantém
o que você digitou se o envio falhar.

Uma revisão enviada pela aba de revisão vale para o commit que a aba mostrava: se
novos commits receberam push enquanto você lia, a sua aprovação é para o commit que você
revisou, não para eles. Atualize a aba para revisar o commit mais recente. Se a
atualização não conseguir ler de novo os detalhes do pull request, a aba mantém os arquivos que
mostrava e avisa, em vez de mostrar alterações novas sob o commit antigo; atualize
de novo antes de enviar. Se commits receberem push enquanto a aba está carregando, os
arquivos podem pertencer a outro commit que não o dos detalhes: a aba avisa, e até
você atualizá-la, uma revisão feita a partir dela não fica vinculada a um commit. Uma revisão de um pull
request em um endereço do GitHub Enterprise com número de porta também não fica vinculada a um
commit.

### Comentários de linha e conversas

O diff de um arquivo aberto a partir da aba de revisão mostra as conversas de revisão do pull
request vindas do GitHub: uma marca na margem do lado e da linha em que cada uma está.
Clique nela para ler a conversa, responder, **Resolver** ou **Reabrir**, ou abri-la no
GitHub. A linha de resumo da aba de revisão conta as conversas abertas e as resolvidas.

Para comentar em linhas, ponha o cursor nelas (ou selecione um intervalo) em qualquer um dos lados
e execute **Adicionar comentário de revisão** (`review.addComment`), ou clique em **Comentar aqui**
no cartão de uma linha. O comentário é um **rascunho**: fica guardado na aba de revisão, não é
enviado. Um bloco `suggestion` dentro dele vira uma alteração sugerida do GitHub. Os rascunhos são
marcados como as conversas, e o cartão deles permite editá-los ou excluí-los. **Enviar
revisão…** envia todos com a revisão, como comentários de linha dela, para o commit
que a aba mostrava. Fechar a aba de revisão com rascunhos pergunta antes: **Manter rascunhos**
a mantém aberta.

Os rascunhos também são salvos, então uma falha do programa não os perde: na próxima vez que você abrir o
pull request, eles voltam. Se até lá ele tiver um commit de head mais novo, as linhas deles
podem ter se movido, então eles são mostrados na aba de revisão para ler ou excluir, e
nunca são enviados. Enquanto houver rascunhos esperando, **Atualizar** não move a aba para um commit de head
mais novo; envie-os ou exclua-os antes. Um comentário em um intervalo fica dentro de um único bloco
do diff.

Uma conversa cujas linhas não estão mais no diff (o GitHub a chama de desatualizada) não tem
linha para marcar. A aba de revisão lista essas conversas sob o resumo, onde
você pode lê-las, respondê-las e resolvê-las.

As respostas e as resoluções vão para o GitHub quando você clica nelas; os rascunhos só vão com a
revisão que você envia. Uma resposta que falha fica no cartão dela, e a barra de status diz
o que o `gh` informou. Se uma resposta ou uma revisão demorar tanto que seja interrompida, ela
pode ter chegado ao GitHub mesmo assim: as conversas são lidas de novo, então confira antes de
enviá-la de novo.

## Trabalhar com pull requests

- **GitHub: Fazer checkout da pull request…** (`github.checkoutPr`) escolhe um pull
  request aberto e faz checkout do ramo dele. Os arquivos abertos não modificados são recarregados do
  disco, e as superfícies do Git são atualizadas, da mesma forma que quando você troca de ramo.
  A partir de um HEAD desanexado, o Editora pergunta antes se pode deixar para trás os commits feitos
  ali que nenhum ramo ou etiqueta guarda, como todo outro checkout faz.
- **GitHub: Criar pull request…** (`github.createPr`) cria um a partir do
  ramo atual. Veja [Criar um pull request](#creating-a-pull-request).
- **GitHub: Abrir arquivo no GitHub** (`github.openOnGitHub`) abre o arquivo ativo
  no seu navegador na linha do cursor, no ramo atual. Isso passa pelo
  `gh browse`, então continua correto no GitHub Enterprise e em repositórios cujo
  ramo padrão foi renomeado.

### Criar um pull request

**GitHub: Criar pull request…** (também o botão *Criar pull request…* na barra de
ferramentas da janela de ferramentas) primeiro verifica o ramo e depois abre um formulário que já vem
preenchido.

Antes de o formulário abrir:

- O **ramo padrão** do repositório é recusado, com uma mensagem pedindo que você
  troque para o ramo que quer que seja revisado. O mesmo vale para um HEAD desanexado.
- Se o ramo **já tiver um pull request aberto**, o Editora mostra o número
  e o título dele e oferece **Abrir o pull request** em vez de um formulário que o `gh` rejeitaria.

O formulário parte do que o ramo contém:

- **Título e descrição** vêm dos commits do ramo. Um único commit fornece o
  assunto e o corpo dele. Vários commits fornecem um título feito a partir do nome do ramo e uma
  lista com marcadores dos assuntos dos commits, do mais antigo ao mais recente.
- Se o repositório tiver um **modelo de pull request**, o modelo vira a
  descrição em vez disso.
- **Do ramo** mostra o ramo de onde o pull request vem.
- **Branch base** é um seletor que lista os ramos do remoto, com o
  ramo padrão do repositório selecionado. Você também pode digitar o nome de um ramo; deixá-lo
  em branco usa o ramo padrão.
- **Revisores**, **Responsaveis** e **Etiquetas** aceitam valores separados por vírgulas, e
  **Criar como rascunho** abre o pull request como rascunho.
- Quando o ramo não tem upstream, ou está à frente dele, uma caixa de seleção **Enviar primeiro o branch …
  para origin** é oferecida, já marcada, para que o pull request
  inclua os seus commits mais recentes.

O formulário continua aberto enquanto o `gh` é executado. Se a criação falhar, ele mantém o que você digitou.

## A janela de ferramentas

A janela de ferramentas **GitHub** (`M-g p`, ou `tool.github`) tem quatro segmentos:

- **Pull requests** e **Issues**, em que um duplo clique ou `Enter` revisa o
  diff do pull request ou abre a issue no seu navegador. O menu de clique com o botão direito de cada linha
  oferece fazer checkout, revisar o diff, abrir no GitHub e copiar a URL.
- **Execuções**, que lista as execuções recentes de workflows do GitHub Actions com um símbolo de estado. O
  menu da linha oferece ver o log de falhas, executar novamente, executar novamente os jobs com falha, cancelar, abrir e
  copiar a URL, cada um ativado só onde faz sentido para o estado dessa execução. Uma execução
  esperando aprovação no GitHub (⏸, por exemplo o pull request de alguém que contribui pela primeira
  vez) não é uma falha: ela não tem log nem nada para executar de novo aqui; abra-a
  no GitHub para aprová-la.
- **Notificações**, as suas notificações do GitHub para este repositório; veja
  [Notificações](#notifications).

**GitHub: Mostrar pull requests** (`github.showPrs`), **GitHub: Mostrar issues**
(`github.showIssues`), **GitHub: Mostrar execuções de workflow** (`github.showRuns`) e
**GitHub: Mostrar notificações** (`github.showNotifications`) abrem a janela em um
segmento específico. Os menus das linhas também abrem com a tecla Menu,
e os botões de segmento podem ser alcançados com Tab. Um indicador giratório na barra de ferramentas aparece
enquanto o `gh` está trabalhando.

![A janela de ferramentas GitHub no segmento Execuções: os botões Pull requests, Issues e Execuções, uma linha de informações com a URL do repositório, o ramo master e a conta adriandeleon, um campo de filtro e as execuções recentes de workflow, cada uma com um símbolo de estado, o nome do workflow e o assunto do commit](/screenshots/docs/github-tool-window.png "A janela de ferramentas GitHub: pull requests, issues e execuções de workflow, direto do gh.")

A janela é **do repositório, não do arquivo**, então fica no lugar quando você troca de
aba, inclusive para a aba Bem-vindo.

### A linha de informações

Uma linha sob a barra de ferramentas mostra para o que a janela está olhando:

- A **URL do repositório**, como o `gh` a resolveu para esta pasta. Clique nela para abrir
  o repositório no GitHub; clique com o botão direito para copiar a URL. **GitHub: Abrir o
  repositório no GitHub** (`github.openRepository`) e **GitHub: Copiar o URL do
  repositório** (`github.copyRepositoryUrl`) fazem o mesmo pela paleta.
  As listas e todas as ações sobre execuções se dirigem a esse repositório.
- O **ramo** com checkout feito.
- A **conta do GitHub** com que o `gh` está autenticado nesse host (exige o `gh` 2.81 ou
  mais recente).

### Estado, "Meus" e carregar mais

As listas de pull requests e de issues são buscadas para um estado de cada vez. O seletor
de estado na barra de ferramentas oferece **Abertos** (o padrão), **Fechados**, **Integrados**
(só pull requests) e **Todos**. **Meus** (`github.toggleMine`) restringe a
lista aos que você abriu; vale para pull requests e issues ao mesmo tempo.
As execuções não têm nenhum dos dois controles, e as notificações têm só o seletor de estado, com
**Não lidas** (o padrão) e **Todos**. **GitHub: Atualizar lista** (`github.refreshList`)
busca de novo a lista mostrada.

Uma lista mostra os primeiros 50 pull requests, issues ou notificações, ou as primeiras 30 execuções. Quando
há mais, a última linha diz *A mostrar os primeiros N — carregar mais*; ativá-la
busca o próximo lote.

### Filtro e teclas

Todos os segmentos compartilham **uma caixa de filtro**. Ela busca correspondência em tudo o que uma linha
mostra ou traz na dica (número, título, autor, ramo, estado, rótulos, e o tipo e o
motivo de uma notificação), e um
`#` inicial é opcional, então `42` e `#42` encontram ambos o PR 42. O filtro é limpo quando você troca
de segmento (uma consulta digitada para pull requests não significa nada para execuções) e sobrevive
a uma atualização.

O filtro procura nas linhas já carregadas. Quando não encontra nenhuma delas e o
GitHub tem mais, uma linha oferece **pesquisar no GitHub** o texto (pull requests
e issues), o que lista o que o GitHub encontra, incluindo as descrições. Nos pull
requests, um número como `#1234` oferece abrir esse pull request em vez disso.
Mudar o filtro volta à lista simples.

A janela abre com o foco no filtro e a primeira linha selecionada. `C-n` /
`C-p` movem a seleção **sem sair da caixa**, Down entra na lista (onde
`n` / `p` sozinhos também movem, já que a lista não tem entrada de texto) e Enter abre.

### Agir sobre a linha selecionada pela paleta

Estes comandos agem sobre a linha selecionada na janela de ferramentas, então podem ser executados
pela paleta ou vinculados a teclas:

- **GitHub: Abrir no GitHub a linha selecionada** (`github.openSelected`) abre o
  pull request, a issue ou a execução selecionada no navegador.
- **GitHub: Revisar o pull request selecionado** (`github.reviewSelectedPr`) e
  **GitHub: Fazer checkout do pull request selecionado** (`github.checkoutSelectedPr`)
  revisam ou fazem checkout do pull request selecionado.
- **GitHub: Ver o log de falhas da execução selecionada** (`github.viewSelectedRunLog`)
  mostra o log dos jobs com falha da execução selecionada.
- **GitHub: Mostrar os jobs da execução selecionada** (`github.showRunJobs`) e **GitHub:
  Baixar os artefatos da execução selecionada** (`github.downloadRunArtifacts`) aprofundam
  na execução selecionada; veja [Jobs e artefatos de uma execução](#a-runs-jobs-and-artifacts).

- **GitHub: Reexecutar a execução selecionada** (`github.rerunRun`) executa de novo a
  execução selecionada. Uma execução ainda em andamento precisa terminar ou ser cancelada antes.
- **GitHub: Reexecutar os jobs com falha da execução selecionada** (`github.rerunFailedJobs`)
  executa de novo só os jobs com falha de uma execução que falhou.
- **GitHub: Cancelar a execução selecionada** (`github.cancelRun`) cancela uma execução na fila
  ou em andamento, depois de perguntar: uma execução cancelada não pode ser retomada, só executada de novo
  desde o início.
- **GitHub: Copiar o URL da linha selecionada** (`github.copyUrl`) copia a URL do GitHub
  do pull request, da issue, da execução ou da notificação selecionada.
- **GitHub: Marcar notificação selecionada como lida** (`github.markNotificationRead`)
  marca a notificação selecionada como lida no GitHub.

Sem nenhuma linha selecionada, cada um avisa e pede que você selecione uma linha antes.

## Notificações

O segmento **Notificações** lista as suas notificações do GitHub apenas para este
repositório (as de outros repositórios ficam no GitHub), das mais recentes para as mais antigas. Cada linha
mostra um ponto quando não foi lida, do que trata a notificação (pull request,
issue, execução de workflow ou check suite, release, discussion, commit), o título dela, por que
você a recebeu (revisão solicitada, menção, atribuição, autoria, comentário, atividade de CI,
mudança de estado, inscrição, menção à equipe, …) e há quanto tempo mudou. O
seletor de estado alterna entre **Não lidas** e **Todos**.

Um duplo clique ou `Enter` abre a notificação: um pull request abre a aba de revisão dele,
como a linha dele em Pull requests faz, e qualquer outra coisa abre no GitHub no seu
navegador (uma execução de workflow ou check suite abre a página Actions do repositório).
Abrir uma notificação a marca como lida no GitHub. O menu da linha oferece **Marcar como
lida**, abrir no GitHub e copiar a URL.

- **GitHub: Marcar notificação selecionada como lida** (`github.markNotificationRead`)
  marca a linha selecionada como lida sem abri-la.
- **GitHub: Marcar todas as notificações como lidas** (`github.markAllNotificationsRead`)
  marca como lidas todas as notificações deste repositório e depois as lista de novo.

As notificações precisam de um token do `gh` com o escopo `notifications` (ou `repo`). Quando
o token não o tem, o segmento avisa; execute `gh auth refresh -s notifications`
e atualize a lista. O Editora não consulta as notificações periodicamente nem mostra um contador para
elas: a lista é buscada quando você abre o segmento ou o atualiza.

A janela do GitLab tem um segmento **Lista de pendências** no lugar deste; veja
[GitLab](/docs/gitlab#the-to-do-list).

## Ler uma execução de CI com falha

Um duplo clique em uma execução com falha, ou
executar **GitHub: Ver log de falhas do CI…** (`github.viewRunLog`), traz o log de falhas
dessa execução para uma aba **CI** do console compartilhado
[Saída](/docs/build-tools), com os erros e os avisos coloridos.

**Os quadros de pilha são clicáveis.** Um log de CI imprime os caminhos como eles
existiam no runner, como
`/home/runner/work/your-repo/your-repo/src/main/java/…`, que não existe na
sua máquina. O Editora mapeia esses caminhos de volta para o seu checkout local comparando
sufixos relativos ao repositório cada vez mais curtos, então clicar em um quadro de um build
vermelho abre o arquivo naquela linha.

Os logs são buscados uma vez, porque o log de uma execução terminada não cresce. Um log muito grande
é cortado nas últimas 3.000 linhas, que é onde está a falha, com uma
nota de que a saída anterior foi omitida. O botão **Parar** do console interrompe o `gh`
enquanto um log ainda está sendo baixado, e pedir outro log também.

## Jobs e artefatos de uma execução

O menu da linha de uma execução também tem **Mostrar jobs…** e **Baixar artefatos…**, para qualquer
execução, seja qual for o estado dela.

**Mostrar jobs…** (`github.showRunJobs`) lista os jobs da execução com o estado e
quanto tempo cada um levou (ou *em execução*, *não iniciado*). Escolha um para ver o **log
inteiro** dele na aba CI, com os mesmos quadros de pilha clicáveis e o mesmo final de 3.000
linhas de um log de falhas. Essa é a forma de entrar em um job que passou. O GitHub só fornece o
log de um job depois que a execução inteira terminou (o `gh run view --log` se recusa
antes disso), então, para um job ainda em execução, ou um job de uma execução ainda em andamento, a
barra de status avisa isso em vez disso; no GitLab, o log de um job em execução é mostrado como está
até o momento.

**Baixar artefatos…** (`github.downloadRunArtifacts`) lista o que a execução
enviou, com o tamanho de cada artefato. Escolha um e uma pasta: o Editora
o baixa e o descompacta ali (`gh run download`) em uma pasta com o nome do
artefato, e a barra de status diz onde. Um artefato que passou dos dias de retenção
é listado como *expirado* e não é baixado, já que o GitHub não tem mais os
arquivos dele. Em um projeto remoto (SSH, WSL ou um contêiner), Baixar artefatos ainda não está
disponível: o `gh` é executado no host remoto e salvaria os arquivos lá.

Os pipelines do GitLab também têm os dois; veja [GitLab](/docs/gitlab#a-pipelines-jobs-and-artifacts).

## Verificações de CI na barra de status

Quando o ramo atual tem um pull request, a barra de status mostra um indicador compacto de
verificações (um visto, um X ou um círculo, mais uma contagem de falhas) que nomeia o
pull request pelo número. Ele aparece sozinho: o Editora busca as verificações uma vez
por repositório e ramo, sem esperar por um comando. A dica dele mostra as contagens de
aprovadas, com falha, pendentes e ignoradas.

Enquanto uma verificação ainda está pendente, o indicador se atualiza sozinho. O Editora pergunta
de novo depois de 15 segundos, depois 30 segundos, 1 minuto e 2 minutos, depois a cada 5
minutos, e para depois de umas duas horas. Uma consulta que vence enquanto a janela
está sem foco espera até ela ter foco de novo. Quando nada está pendente, **não há
consulta em segundo plano**; **GitHub: Atualizar** busca as verificações de novo.

O indicador precisa do `gh` 2.50 ou mais recente.

### A lista de verificações

Clique no indicador, ou execute **GitHub: Mostrar verificações do pull request**
(`github.showChecks`), para abrir uma lista das verificações do pull request. As verificações com falha
vêm primeiro, depois as pendentes. Cada linha mostra o estado da verificação, o nome dela e
o workflow dela, com:

- **Abrir**, que abre essa verificação no GitHub.
- **Ver registo da falha**, em um job do GitHub Actions com falha, que carrega o log na
  aba **CI** como descrito em [Ler uma execução de CI com
  falha](#reading-a-failed-ci-run). Uma verificação informada por um serviço externo não tem
  log que o `gh` possa buscar, então oferece só o link.

A lista tem o seu próprio botão **Atualizar** e pode ser usada pelo teclado (Tab,
Enter, Escape).

Quando o `gh` não consegue consultar as verificações (offline, um limite de requisições, um login rejeitado),
isso não é entendido como se o ramo não tivesse pull request: o indicador mantém o que
mostrava, a lista diz por que a consulta falhou, e o Editora tenta de novo depois de
alguns minutos (três vezes no máximo, depois em **GitHub: Atualizar**). Uma nova tentativa que
vence enquanto a janela está sem foco espera até ela ter foco de novo.

### O que o Editora pergunta ao GitHub por conta própria

Além das verificações, o Editora chama o `gh` sem você pedir em um caso. Para decidir se
mostra a janela de ferramentas, ele verifica se o `gh` está autenticado e, uma vez por
repositório, pergunta ao GitHub se há um pull request aberto, uma issue aberta ou
uma execução de workflow. Essas chamadas em segundo plano não fazem girar o indicador da janela de ferramentas e
não são gravadas na transcrição **GitHub** do console Saída.

## O menu Git

**Git ▸ GitHub** é um submenu com os comandos do GitHub: a janela de ferramentas e
os segmentos dela, criar, revisar, fazer checkout e enviar revisão, a lista de verificações
e o log de falhas do CI, as ações sobre execuções, **Abrir arquivo no GitHub**, **Copiar o URL da
linha selecionada** e **Atualizar**.

## Comandos

| Comando | Id |
| --- | --- |
| GitHub: Revisar diff da pull request… | `github.viewPrDiff` |
| GitHub: Enviar revisão da pull request… | `github.submitReview` |
| GitHub: Fazer checkout da pull request… | `github.checkoutPr` |
| GitHub: Criar pull request… | `github.createPr` |
| GitHub: Abrir arquivo no GitHub | `github.openOnGitHub` |
| GitHub: Mostrar pull requests | `github.showPrs` |
| GitHub: Mostrar issues | `github.showIssues` |
| GitHub: Mostrar execuções de workflow | `github.showRuns` |
| GitHub: Mostrar notificações | `github.showNotifications` |
| GitHub: Marcar notificação selecionada como lida | `github.markNotificationRead` |
| GitHub: Marcar todas as notificações como lidas | `github.markAllNotificationsRead` |
| GitHub: Mostrar verificações do pull request | `github.showChecks` |
| GitHub: Ver log de falhas do CI… | `github.viewRunLog` |
| GitHub: Reexecutar a execução selecionada | `github.rerunRun` |
| GitHub: Reexecutar os jobs com falha da execução selecionada | `github.rerunFailedJobs` |
| GitHub: Cancelar a execução selecionada | `github.cancelRun` |
| GitHub: Mostrar os jobs da execução selecionada | `github.showRunJobs` |
| GitHub: Baixar os artefatos da execução selecionada | `github.downloadRunArtifacts` |
| GitHub: Copiar o URL da linha selecionada | `github.copyUrl` |
| GitHub: Atualizar | `github.refresh` |
| Janela de ferramentas: GitHub | `tool.github` (`M-g p`) |
| GitHub: Ativar/desativar | `view.toggleGithub` |

## Limitações

A integração só consegue fazer o que o `gh` faz, incluindo as chamadas `gh api` dele. Comentários em arquivos que não estão no diff do pull
request não são suportados. Os diffs de pull requests são buscados inteiros, e não por arquivo
(veja [Pull requests grandes](#large-pull-requests) para a exceção), e um arquivo
sem alterações de texto, como uma renomeação, uma mudança de modo ou um arquivo binário, não tem
diff para mostrar.

A integração também fica desativada no [modo de interface simples](/docs/workspace), junto com
os outros recursos mais pesados.

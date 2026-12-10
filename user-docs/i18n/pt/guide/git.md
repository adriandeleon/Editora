---
title: Git
description: "A integração Git embutida: ramos, barras de alteração, commits, conflitos, pull e push, histórico, blame, stashes, etiquetas e patches."
source: 5ba83cc7ed4c
---

O suporte a Git do Editora chama o `git` instalado no seu sistema, sem nenhuma
biblioteca embutida. Ele vem **ativado por padrão**; desative-o em **Configurações →
Controlo de versões → Git** ou com `view.toggleGit`. Se o `git` não estiver instalado, a integração fica
inativa.

## Integração com o Git

- A **barra de status** mostra o ramo atual com as contagens de commits à frente
  e atrás. Clique nela para abrir uma lista suspensa para trocar ou criar ramos,
  fazer pull, fetch e push. Fora de um repositório ela mostra "Sem Git" e oferece clonar um
  ou inicializar um novo. Enquanto um merge, rebase, cherry-pick ou revert está em
  andamento, ela o nomeia (`main · MERGING`). Um repositório em que o Git se recusa
  a trabalhar (por exemplo, "dubious ownership") é informado com o motivo do Git
  na barra de status e na janela Commit.
- **Barras de alteração na margem** marcam as linhas adicionadas e modificadas em
  relação a HEAD; as linhas excluídas aparecem como uma bandeirinha de canto no
  topo da linha que as segue. Passe o mouse sobre uma barra para ver o diff desse
  bloco, ou clique nela para abrir um cartão com ações (veja
  [Alterações no editor](#changes-in-the-editor)). As abas do editor são tingidas
  conforme o status Git do arquivo, e o minimapa marca as linhas alteradas.
- A **árvore do projeto marca os arquivos pelo status Git**, ao estilo do IntelliJ:
  um prefixo de uma letra (M / A / D / R / U) e uma cor: adicionado (verde),
  modificado (azul), excluído (cinza), renomeado (violeta), não rastreado (oliva),
  com as pastas alteradas tingidas. As linhas da janela Commit usam as mesmas
  letras e cores, então as duas se leem igual. Ela é atualizada conforme você
  edita, prepara, faz commit ou troca de ramo.
- A janela de ferramentas **Commit** (`M-4` no Emacs, Alt+0 ou Ctrl+K no IntelliJ
  IDEA) agrupa os arquivos preparados, alterados e não rastreados
  com ações para preparar, remover do stage, descartar e uma caixa de commit (Ctrl/Cmd+Enter para fazer commit).
  Veja [A janela Commit](#the-commit-window).
- Uma janela de ferramentas **Histórico do Git** (`C-x v S-l`), o histórico Git do arquivo ativo
  (**Mostrar histórico do Git do arquivo**, `git.fileHistory`, `C-x v l`), **anotações de blame** em
  uma coluna da margem (alterne com `git.toggleBlame`) e **stashes**
  (`git.stashes`).

No histórico Git de um arquivo, dê um duplo clique em um commit ou pressione Enter para abrir o que esse
commit alterou no arquivo. **Comparar com a cópia de trabalho** no menu da linha
abre em vez disso a comparação editável: o visualizador de diff completo, incluindo os controles de linha,
bloco, arquivo inteiro, Resultado, Desfazer e Salvar. Veja
[Histórico do Git de um arquivo](#git-history-of-one-file). As revisões que o Editora registra
por conta própria a cada salvamento são um recurso à parte, o
[Histórico local](/docs/local-history).

| Ação | Comando | Tecla Emacs | Outros mapas de teclas |
| --- | --- | --- | --- |
| Fazer commit (abrir a janela Commit) | `git.commit` | `C-x v v` | VS Code: Ctrl+Shift+G |
| Trocar de ramo (lista suspensa) | `git.switchBranch` | `C-x v b s` | IntelliJ: Ctrl+Shift+\` |
| Novo ramo | `git.newBranch` | `C-x v b c` | — |
| Pull | `git.pull` | `C-x v S-=` | IntelliJ: Ctrl+T |
| Push | `git.push` | `C-x v S-p` | IntelliJ: Ctrl+Shift+K |
| Fetch | `git.fetch` | (paleta) | — |
| Próxima / anterior alteração no arquivo | `git.nextChange` / `git.previousChange` | `C-x v ]` / `C-x v [` | VS Code: Alt+F5 / Alt+Shift+F5; IntelliJ: Ctrl+Alt+Shift+Down / Ctrl+Alt+Shift+Up |
| Histórico do Git | `tool.gitLog` | `C-x v S-l` | IntelliJ: Alt+9 |
| Mostrar histórico do Git do arquivo (os commits do arquivo ativo) | `git.fileHistory` | `C-x v l` | CUA, Sublime Text, VS Code, IntelliJ: Ctrl+Alt+Shift+H |
| Alternar anotações de blame | `git.toggleBlame` | `C-x v g` | — |
| Clonar um repositório | `git.clone` | (paleta) | — |
| Criar um repositório em uma pasta | `git.init` | (paleta) | — |
| Atualizar | `git.refresh` | (paleta) | — |

A coluna **Tecla Emacs** é o mapa de teclas Emacs padrão; **Outros mapas de teclas** traz
os atalhos que os mapas de teclas CUA, Sublime Text, VS Code e IntelliJ IDEA definem (— onde
nenhum define). No macOS eles usam quase sempre ⌘ no lugar de Ctrl; a
[referência de atalhos](/keybindings) lista todos os mapas de teclas.

O menu **Git** mantém as ações do dia a dia no nível superior (Commit…, Confirmar e
enviar, Push, Pull, Fetch, Trocar de ramo, Histórico do Git e Continuar / Ignorar / Abortar)
e agrupa o resto em submenus: Alterações, Ramos, Remotos e árvores de trabalho, Etiquetas,
Stash, Patches, Histórico e blame, Histórico local, Comparar e GitHub.

A clonagem pede uma URL e um destino, e depois abre um arquivo do clone (o
README, se houver) para que o Git seja ativado sem criar um projeto. O formulário de clonagem
também aceita um ramo (em branco é o padrão do remoto), uma profundidade rasa (em branco é
todo o histórico) e uma opção para clonar os submódulos. O destino pode começar com
`~` ou ser relativo; as pastas pai que faltam são criadas, e uma pasta vazia existente
é aceita.

**Git: inicializar repositório…** (`git.init`) cria um repositório em uma pasta que você
escolhe. Uma pasta que já está dentro de um repositório Git é recusada, e a
barra de status nomeia o repositório a que ela pertence, para que um repositório nunca seja criado
dentro de outro por acidente.

Trocar de ramo, pull e push recarregam os buffers abertos não modificados cujos arquivos mudaram
no disco. Trocas de ramo, descartes e stash nunca substituem em silêncio uma cópia aberta
com alterações; os buffers excluídos e editados continuam disponíveis para recuperação. Reverter ou
descartar as alterações de um arquivo salva antes o texto atual dele no
[Histórico local](/docs/local-history), e é recusado se essa
cópia não puder ser feita. Os caminhos do Git são
passados literalmente, incluindo nomes que parecem opções ou contêm caracteres
incomuns, e as entradas em conflito continuam visíveis enquanto um merge não está resolvido.
Mutações do histórico e atualizações também revalidam o arquivo ativo e o estado da árvore de trabalho
antes de aplicar o resultado.

O Editora usa o `git` do seu `PATH`; **Git: definir o comando git**
(`git.setCommand`) ou o campo **Comando git** em Configurações → Controlo de versões →
Git o aponta para outro lugar, e um valor em branco volta ao do `PATH`. A
linha **Detectado** dessa página mostra a versão encontrada ou, quando nada é executado no
caminho que você definiu, **Nenhum git em** esse caminho. **Ativar Git** continua utilizável de qualquer
forma. Enquanto o Git está desativado, as linhas de blame, **Modo de pull** e **Fetch
automático** da página ficam acinzentadas; o caminho do comando continua editável.

### Credenciais

O Editora nunca pede por conta própria uma senha, uma frase secreta de chave ou uma
confirmação de chave de host, e os comandos Git nunca abrem um editor externo nem esperam por um
terminal: um comando que precisaria de uma resposta digitada ali falha com o motivo do Git
em vez disso. Configure a autenticação fora do Editora antes: um auxiliar de credenciais para remotos
HTTPS, um agente SSH com a sua chave, e uma conexão a partir de um terminal para que a
chave do host seja conhecida. Um programa askpass gráfico (`SSH_ASKPASS`) continua perguntando na
própria janela quando você faz clone, fetch, pull ou push. Quando um remoto se recusa a
autenticar você, o erro diz o que configurar.

Commits e etiquetas assinados (`commit.gpgSign`, `tag.gpgSign`) precisam de um pinentry
gráfico, como pinentry-gnome3, pinentry-qt ou pinentry-mac. Um pinentry só de terminal
(pinentry-curses ou pinentry-tty) pode perguntar no terminal a partir do qual o gpg-agent foi
iniciado, onde ninguém está olhando, e o commit então espera até expirar o
tempo.

## A janela Commit

A janela Commit (`tool.commit`; `M-4` no Emacs, Alt+0 ou Ctrl+K no IntelliJ
IDEA, ⌘K no macOS) lista os arquivos **Preparados**, **Alterações** e
**Não rastreados**, cada linha com as contagens de linhas adicionadas e removidas. O cabeçalho
mostra quantos commits esperam push ou pull, ou que o ramo
ainda não foi publicado. Quando não há nada para fazer commit, mas o ramo tem
commits que faltam ao upstream, a lista diz isso sob *Nada para confirmar — árvore de
trabalho limpa* (*2 commits para enviar para origin/main*) com um botão **Push**; um
ramo sem upstream mantém apenas o `↑ publish` do cabeçalho.

![A janela de ferramentas Commit ao lado do editor: Shelf.java em Alterações com as contagens de linhas +3 −2, duas entradas não rastreadas, as caixas Emendar e Sign-off e uma mensagem de commit sendo digitada; a margem do editor marca as linhas alteradas](/screenshots/docs/git-commit.png "A janela Commit lista as alterações e os arquivos não rastreados com as contagens de linhas; a margem do editor mostra as mesmas alterações.")

- **Espaço** prepara ou remove do stage as linhas selecionadas; no cabeçalho de um grupo, age sobre
  o grupo inteiro. Os menus de grupo oferecem **Preparar todo o grupo**, **Remover tudo do stage**
  (`git.unstageAll`) e **Descartar todas as alterações…** (`git.discardAll`), que
  devolve os arquivos rastreados ao último commit e exclui os arquivos não rastreados após uma
  confirmação. Os dois salvam antes uma cópia de cada arquivo no [Histórico local](/docs/local-history),
  e nada é descartado se uma cópia não puder ser feita.
- **Emendar** (`git.commitAmend`) faz o próximo commit substituir o último.
  Não é preciso preparar nada para mudar só a mensagem. Se o commit
  já estiver no remoto, a janela avisa que emendá-lo vai exigir um push
  forçado.
- **Confirmar e enviar** (`git.commitAndPush`) faz o commit e depois o push do ramo.
  Um commit que falha não faz push.
- **Sign-off** (`git.toggleSignOff`) adiciona uma linha `Signed-off-by`
  (`git commit -s`). A escolha é lembrada para o repositório até o Editora
  fechar.
- **Fazer commit agora** (`git.commitNow`) faz o commit das alterações preparadas com a
  mensagem da caixa, como o botão Confirmar, de onde quer que o teclado esteja.
- Um **guia de comprimento** sob a mensagem mostra o comprimento do assunto e conta as linhas
  longas do corpo, seguindo a convenção 50/72. É só um conselho e nunca bloqueia
  um commit.
- **Mensagens de commit recentes…** (`git.commitMessageHistory`) coloca de volta na caixa uma mensagem
  que você usou antes nesta sessão. Quando o repositório tem um
  `commit.template`, a caixa começa a partir dele e as linhas de comentário dele ficam fora
  do commit.
- **Desfazer o último commit…** (`git.undoLastCommit`) tira o último commit do
  ramo, mantém as alterações dele preparadas e põe a mensagem de volta na caixa de commit
  (`git reset --soft HEAD~1`). Ele pergunta antes, e avisa quando o commit
  já está no remoto. Um commit de merge ou o primeiro commit de um ramo não é
  desfeito dessa forma.

Ctrl/Cmd+Enter não faz nada quando não há nada preparado ou enquanto um commit está
em execução. A lista mantém a seleção, os grupos recolhidos e a posição de rolagem conforme
o status é atualizado.

## Operações em andamento e conflitos

Um merge, rebase, cherry-pick ou revert que para no meio do caminho aparece na
barra de status e como um aviso no topo da janela Commit, com **Continuar**,
**Ignorar** e **Abortar**.

| Ação | Comando | Tecla Emacs |
| --- | --- | --- |
| Continuar depois de resolver os conflitos | `git.continueOperation` | (paleta) |
| Ignorar o commit em que um rebase, cherry-pick ou revert parou | `git.skipOperation` | (paleta) |
| Abortar e voltar ao estado anterior | `git.abortOperation` | (paleta) |
| Abrir o resolvedor para o arquivo ativo | `merge.resolve` | (paleta) |

Qualquer comando Git que para em conflitos (pull, merge, rebase, revert,
cherry-pick, stash pop ou um patch de 3 vias) abre a janela Commit com os
arquivos em conflito no seu próprio grupo **Conflitos**. Cada um tem:

- **Resolver conflitos…**, que abre o
  [resolvedor de três vias](/docs/diff-merge#merge-conflicts). Aplicar uma resolução
  completa salva o arquivo e o prepara, o que o tira do grupo.
- Ações que mantêm um dos lados inteiro. Elas são nomeadas pelo que os lados significam na
  operação atual: **Aceitar a nossa** / **Aceitar a deles** em um merge,
  **Manter a versão do upstream (ours)** / **Manter a versão do meu commit (theirs)** em um rebase, e
  **Aceitar a versão do commit (theirs)** em um cherry-pick ou revert.
- **Marcar como resolvido**, para um arquivo que você corrigiu à mão.

Com vários arquivos em conflito selecionados, **Git: aceitar a nossa versão nos conflitos selecionados…**
(`git.acceptOursSelected`) e **Git: aceitar a versão deles nos conflitos selecionados…**
(`git.acceptTheirsSelected`) resolvem todos com um dos lados, depois de perguntar.

Fazer commit fica bloqueado enquanto houver conflitos não resolvidos. Quando um merge está pronto para
ser concluído, a caixa de commit vem preenchida com a mensagem que o Git preparou.

## Pull e push

O **Modo de pull** (Configurações → Controlo de versões → Git, ou `git.setPullMode`) decide
como o `git.pull` traz os commits do remoto:

- **Apenas fast-forward** (o padrão) nunca reescreve nem faz merge de nada. Quando
  o ramo e o upstream dele divergiram, o pull oferece **Rebase** ou
  **Merge** para aquele pull.
- **Rebase** reaplica os seus commits locais por cima dos do remoto.
- **Merge** junta os dois históricos com um commit de merge.

`git.pullRebase` e `git.pullMerge` fazem pull de uma forma específica, independentemente da configuração.
Os pulls com rebase e com merge levam as alterações não confirmadas junto com `--autostash` e
informam o que aconteceu com elas; se reaplicá-las gerar conflitos, elas ficam no
stash e os conflitos aparecem na janela Commit.

| Ação | Comando | Tecla Emacs | Outros mapas de teclas |
| --- | --- | --- | --- |
| Fazer push do ramo atual | `git.push` | `C-x v S-p` | IntelliJ: Ctrl+Shift+K |
| Fazer push para outro remoto ou com outro nome de ramo | `git.pushTo` | (paleta) | — |
| Fazer push de todas as etiquetas locais que faltam no remoto | `git.pushTags` | (paleta) | — |

O primeiro push de um ramo o publica no remoto de push configurado no Git
(o `pushRemote` do ramo, depois o `pushDefault` do repositório) ou no
único remoto do repositório. Um ramo cujo upstream tem outro nome (`feat`
acompanhando `origin/main`) recebe push para um ramo com o seu próprio nome nesse remoto,
que passa então a ser o upstream dele; ele nunca recebe push por cima do outro ramo. Um push
rejeitado porque o remoto tem commits que você não tem oferece **Pull e depois push**,
**Forçar (com lease)** ou Cancelar; não há um comando separado de push forçado. O
push forçado sempre usa `--force-with-lease` (e `--force-if-includes` com o Git
2.30 ou posterior) e nomeia o único ramo que substitui: ele é recusado se o ramo
remoto se moveu desde o seu último fetch, ou se um fetch em segundo plano trouxe commits
que você nunca teve localmente.

Clone, fetch, pull e push nunca esperam por uma resposta em um terminal, e no
Linux o Git é executado sem um terminal de controle. Quando um programa askpass gráfico
está definido (`SSH_ASKPASS`, com uma tela no Linux), o ssh pede a frase secreta de uma chave ou
uma nova chave de host na janela dele. Caso contrário, o ssh é executado em modo batch, a menos que você defina um
comando ssh próprio (`core.sshCommand` ou `GIT_SSH_COMMAND`): uma chave de host que
ainda não é conhecida, ou uma chave cuja frase secreta não está no seu agente ssh, falha
na hora com a mensagem do ssh ("Host key verification failed.") — conecte-se uma vez a partir de um
terminal, ou adicione a chave ao seu agente, e tente de novo. No Windows, o modo batch
usa o ssh que vem com o Git for Windows. Um remoto cujas refspecs de push
(`remote.<name>.push`) fazem todas push de `HEAD`, como a `HEAD:refs/for/main` do Gerrit,
as mantém, inclusive nos pushes forçados. As outras refspecs de push (notes, um ramo fixo,
`refs/heads/*`) não decidem para onde vai o ramo atual: o Editora nomeia o
ramo, de modo que um push nunca envia só notes nem força o push de todos os ramos.

### Fetch automático

O **Fetch automático** (Configurações → Controlo de versões → Git, ou
`git.toggleAutoFetch`) faz fetch do repositório ativo em segundo plano para que os
commits recebidos apareçam sem você pedir. Ele vem desativado por padrão; o intervalo é de 10
minutos, a menos que você o mude (`git.setAutoFetchInterval`). O fetch em segundo plano
nunca pede nada, e só é executado em uma pasta confiável ou em um repositório em que você
fez fetch, pull ou push durante a sessão. Um repositório em um
[host remoto](#repositories-on-a-remote-host) recebe o fetch nesse host, pelo
`git` dele, sob a mesma regra.

## Ramos

A lista suspensa de ramos tem um campo de pesquisa sobre três seções: **Ações** (Novo
ramo, Pull, Fetch, Push e afins), depois os ramos **Local**, com o
atual primeiro, e depois os ramos **Remoto**, agrupados por remoto quando há
vários. Ela abre com o ramo atual selecionado (com um HEAD desanexado, ou com
**Local** recolhido, nada que o Enter executaria fica selecionado). Clicar em uma linha
faz checkout do ramo. Escolher um ramo remoto troca para um ramo local
que o acompanha, seja qual for o nome dele (primeiro o de mesmo nome). Um ramo com checkout feito em outra [árvore de trabalho](#remotes-and-worktrees) é
ignorado, já que o Git não faz checkout do mesmo ramo duas vezes. Quando nenhum ramo local
livre o acompanha, um novo ramo de acompanhamento é criado com o nome do ramo
remoto; se um ramo local com esse nome já existir (ele acompanha outra
coisa, não acompanha nada ou tem checkout feito em outra árvore de trabalho), ela pede um
nome para o novo ramo de acompanhamento. O botão `⋯` de uma linha, um
clique com o botão direito ou a tecla Menu abre as ações dela; as mesmas ações estão na
paleta e em **Git ▸ Ramos**.

Cada seção se recolhe no seu cabeçalho: clique no cabeçalho, ou selecione-o e pressione
Enter, ← ou →. Um cabeçalho recolhido mostra quantas linhas esconde, e a escolha é
lembrada com o espaço de trabalho. Digitar no campo de pesquisa procura em todas as
seções, recolhidas ou não.

![O popup Ramos sobre um arquivo Java: um campo de pesquisa, uma seção Ações com Novo ramo, Atualizar projeto (Pull), Fetch, Push, Salvar alterações (stash), Recuperar stash e Confirmar com os seus atalhos, depois Local com master marcado e o seu upstream origin/master, e Remoto com origin/master](/screenshots/docs/git-branches.png "O popup de ramos: primeiro as ações, depois os ramos locais e remotos, cada seção recolhível.")

| Ação | Comando |
| --- | --- |
| Novo ramo a partir de qualquer ramo ou etiqueta, trocando ou não para ele | `git.newBranchFrom` |
| Fazer checkout de uma etiqueta, ramo ou commit pelo nome | `git.checkoutRevision` |
| Renomear um ramo local | `git.renameBranch` |
| Fazer merge de um ramo no atual | `git.mergeBranch` |
| Fazer rebase do ramo atual sobre outro | `git.rebaseOnto` |
| Reescrever os commits recentes do ramo ([rebase interativo](#interactive-rebase)) | `git.interactiveRebase` |
| Revisar os arquivos que diferem do ramo atual | `git.compareBranch` |
| Definir ou remover o upstream | `git.setUpstream` / `git.unsetUpstream` |
| Excluir um ramo local | `git.deleteBranch` |
| Excluir um ramo no remoto dele | `git.deleteRemoteBranch` |

Excluir um ramo local sempre pergunta antes; quando ele tem commits que não foram
integrados ao ramo atual, a pergunta diz quantos. Um ramo com checkout feito
em outra árvore de trabalho não é oferecido para exclusão, e a linha Excluir ramo dele diz
onde está o checkout. Excluir no remoto sempre pergunta. Um ramo local
cujo upstream foi excluído é marcado como "(perdido)".

Um novo ramo criado a partir de outro (**Novo ramo a partir de**) nunca acompanha o ponto de onde
partiu, mesmo a partir de um ramo remoto como `origin/main`; defina o upstream dele quando
fizer o push. Merge e rebase levam as alterações não confirmadas junto com
`--autostash`, como os pulls; se reaplicá-las gerar conflitos, elas ficam no
stash e os conflitos aparecem na janela Commit. Fazer checkout de uma etiqueta ou de um
commit informa o HEAD desanexado. Sair de um HEAD desanexado que tem commits que nenhum
ramo ou etiqueta mantém — trocando de ramo, fazendo checkout de uma revisão, de uma etiqueta ou de um
ramo remoto, criando um novo ramo e trocando para ele, ou transformando um stash em
um ramo — pergunta antes, já que
depois só o reflog leva até eles.

### Rebase interativo

**Git: Rebase interativo…** (`git.interactiveRebase`) pede o commit mais antigo
a reescrever, entre os cem últimos do ramo até o merge mais recente dele
(um merge, e os commits por trás dele, não podem ser reescritos aqui); no Histórico do Git,
**Rebase interativo a partir daqui…** no menu de um commit
(`git.log.interactiveRebase`) começa a partir desse commit. O formulário lista ele e
todos os commits depois dele, do mais antigo ao mais recente. Cada linha é uma destas:

| Ação | Tecla | O que faz |
| --- | --- | --- |
| Manter | `p` | Mantém o commit como está |
| Reescrever mensagem | `r` | Mantém o commit com a mensagem que você escreve na caixa abaixo |
| Juntar | `s` | Incorpora o commit ao de cima, mantendo as duas mensagens |
| Incorporar | `f` | Incorpora o commit ao de cima, descartando a mensagem dele |
| Descartar | `d`, `Delete` | Deixa o commit de fora |

`Alt+Up` e `Alt+Down`, ou os botões de seta, movem o commit selecionado.
**Iniciar rebase** (`Ctrl+Enter`) executa o plano; ele fica acinzentado enquanto o
plano não puder ser executado, como um squash sem nenhum commit mantido acima dele, e diz por quê.
Quando alguns dos commits já estão no upstream do ramo, o formulário diz
quantos acima da lista: reescrevê-los muda um histórico que outros talvez já
tenham, e o ramo vai precisar de um push forçado. Um plano longo demais para uma linha de
comando (muitos commits com mensagens longas; o Windows permite muito menos que o Linux ou o
macOS) é recusado antes de o git começar.
As alterações não confirmadas são levadas junto, como um pull as leva; se reaplicá-las
gerar conflitos, elas ficam no stash, a janela Commit abre nos
conflitos e a barra de status avisa.

Nenhum editor abre no caminho: as mensagens que você escreveu são as que os commits
recebem, seja qual for o `GIT_EDITOR` ou `GIT_SEQUENCE_EDITOR` definido. Um conflito para o
rebase como qualquer rebase para, e a janela Commit guia você por ele
([operações em andamento](#operations-in-progress-and-conflicts)). Se você ignorar
um commit com mensagem reescrita ou juntado que parou em um conflito, a nova mensagem vai
com ele: nenhum outro commit é emendado. Um intervalo
com um commit de merge é recusado: o rebase interativo aqui não reescreve
merges.

## Remotos e árvores de trabalho

**Gerenciar remotos…** (`git.remotes`) lista os remotos do repositório com as
URLs de fetch e de push e pode adicioná-los, renomeá-los, redirecioná-los (Definir URL…), fazer fetch, podá-los e
removê-los; cada ação também é um comando (`git.addRemote`,
`git.renameRemote`, `git.setRemoteUrl`, `git.pruneRemote`, `git.removeRemote`)
que age sobre o remoto selecionado no gerenciador enquanto ele está aberto, ou sobre um que você
escolher. **Git ▸ Remotos e árvores de trabalho** tem as variantes de pull, Push para…, Enviar etiquetas,
Fetch de um remoto…, o fetch automático e os dois gerenciadores. **Fetch de um remoto…**
(`git.fetchRemote`) faz fetch de um remoto e poda os ramos excluídos dele; um fetch
ou uma poda iniciados a partir do gerenciador são informados na barra de status e deixam o
gerenciador fechado.

**Gerenciar árvores de trabalho…** (`git.worktrees`) lista as árvores de trabalho do repositório e pode
adicionar uma (para um ramo existente ou um novo; uma pasta relativa é criada
ao lado do repositório), abrir uma em uma nova janela, remover uma e podar as entradas
cuja pasta não existe mais (`git.addWorktree`, `git.openWorktree`,
`git.removeWorktree`, `git.pruneWorktrees`). Adicionar uma exige um ramo: o nome do
novo ramo, ou o ramo ou commit existente do qual fazer checkout. Remover uma árvore de trabalho
exclui a pasta dela e mantém o ramo e os commits; uma que contém arquivos modificados ou
não rastreados pergunta de novo antes de excluí-los. Uma árvore de trabalho aberta em uma nova
janela vira um projeto; quando o Editora remove ou poda essa árvore de trabalho na
mesma sessão, o projeto que ela criou também vai embora (um projeto que você já tinha é mantido).
Em um repositório em um [host remoto](#repositories-on-a-remote-host), as árvores de trabalho
são adicionadas e removidas nesse host, e Abrir em uma nova janela avisa que só abre árvores de trabalho
locais.

## Etiquetas

| Ação | Comando |
| --- | --- |
| Nova etiqueta no commit selecionado no Histórico do Git, ou em HEAD | `git.tag.create` |
| Fazer checkout de uma etiqueta | `git.tag.checkout` |
| Fazer push de uma etiqueta | `git.tag.push` |
| Excluir uma etiqueta | `git.tag.delete` |

As mesmas ações estão no menu de contexto de uma linha de commit no Histórico do Git. Uma nova etiqueta
com mensagem é anotada; deixar a mensagem vazia cria uma etiqueta leve.
Excluir uma etiqueta a remove apenas localmente.

## Alterações no editor

As marcas na margem também são a forma de trabalhar com uma alteração de cada vez, em comparação
com HEAD.

| Ação | Comando | Tecla Emacs | Outros mapas de teclas |
| --- | --- | --- | --- |
| Ir para a próxima / anterior alteração | `git.nextChange` / `git.previousChange` | `C-x v ]` / `C-x v [` | VS Code: Alt+F5 / Alt+Shift+F5; IntelliJ: Ctrl+Alt+Shift+Down / Ctrl+Alt+Shift+Up |
| Ver a alteração no cursor | `git.peekChange` | (paleta) | — |
| Reverter a alteração no cursor | `git.revertHunk` | (paleta) | — |
| Preparar a alteração no cursor | `git.stageHunk` | (paleta) | — |
| Preparar / remover do stage o arquivo inteiro | `git.stageFile` / `git.unstageFile` | (paleta) | — |
| Descartar as alterações do arquivo | `git.discardFile` | (paleta) | — |

Próxima e anterior dão a volta nas extremidades do arquivo e informam a posição
("Alteração 2 de 5"). Clicar em uma barra de alteração, ou **Ver alteração no cursor**, abre um
cartão que mostra as linhas antigas e as novas com **Reverter bloco**, **Preparar bloco**, **Copiar
texto antigo**, **Abrir diff** e Anterior / Próxima. Enquanto o cartão está aberto, **Ver a
alteração seguinte** e **Ver a alteração anterior** (`git.peekNextChange`,
`git.peekPreviousChange`) o movem, e `git.copyPeekedOldLines` copia as linhas
antigas dele.

![Shelf.java com duas linhas alteradas marcadas na margem e o cartão da alteração no cursor: Adicionado, alteração 2 de 2, a linha da árvore de trabalho em verde, e os botões Anterior, Próxima, Reverter bloco, Preparar bloco, Copiar texto antigo e Abrir diff](/screenshots/docs/git-peek-change.png "Ver alteração no cursor mostra um bloco em relação a HEAD com os botões para revertê-lo ou prepará-lo.")

**Reverter bloco** põe as linhas de HEAD de volta no buffer como uma edição comum que
pode ser desfeita; nada é gravado no disco. **Preparar bloco** salva o arquivo antes
e depois prepara só essa alteração. As barras de alteração e as anotações de blame acompanham
as inserções e exclusões não salvas conforme você digita.

## Histórico do Git

O Histórico do Git (`tool.gitLog`, `C-x v S-l`) lista os commits do ramo atual e
carrega mais conforme você rola, uma página por vez, de modo que alcança todo o histórico
(`git.log.loadMore` faz o mesmo pelo teclado).

![O Histórico do Git maximizado: um grafo de commits ao lado do hash de cada linha, rótulos de ramo e de etiqueta, assunto, autor e data, e abaixo os detalhes e os arquivos alterados do commit de merge selecionado](/screenshots/docs/git-log.png "O Histórico do Git com o seu grafo de commits; os detalhes e os arquivos do commit selecionado ficam embaixo.")

- **Todos os ramos** (All branches, `git.log.toggleAllBranches`) lista os commits de todos os
  ramos, remotos e etiquetas.
- Um **grafo de commits** é desenhado ao lado das linhas quando a lista é um percurso simples
  do histórico. Ele fica oculto no histórico de um arquivo, em um resultado de pesquisa e em uma
  lista filtrada.
- A **área de detalhes** mostra a mensagem completa, o autor, a data, o
  hash, os pais e as refs do commit selecionado, acima dos arquivos que ele alterou.
- **Enter** em um commit (`git.log.reviewCommit`) abre tudo o que ele alterou como
  uma única revisão de vários arquivos. Com dois commits selecionados, **Comparar os commits selecionados**
  (`git.log.compareSelected`) revisa a diferença entre eles.
- O menu de contexto de um commit tem Copiar hash, Fazer checkout, Novo ramo a partir daqui…, Nova
  etiqueta…, Reverter commit, Cherry-pick, Redefinir o ramo atual para aqui e Criar
  patch…. Reverter ou fazer cherry-pick de um commit de merge pergunta antes qual pai é
  a linha principal. Os comandos de paleta `Git Log: …` correspondentes agem sobre o commit selecionado
  no histórico visível; quando o histórico está oculto, eles o abrem e pedem um commit.
- O **histórico de um arquivo** acompanha o arquivo através de renomeações.

### Histórico do Git de um arquivo

**Mostrar histórico do Git do arquivo** (`git.fileHistory`; `C-x v l`, ou Ctrl+Alt+Shift+H nos
outros mapas de teclas, ⌃⇧⌘H no macOS) lista os commits que alteraram o arquivo ativo, na
janela de ferramentas Histórico do Git, sob um chip **Histórico do Git: nome**. Ele também está no menu de uma aba, na
árvore do projeto e em **Git ▸ Histórico e blame**.

- **Enter** ou um duplo clique em um commit abre o que ele alterou nesse arquivo.
  O menu da linha começa com **Mostrar diferenças** e **Comparar com a cópia de trabalho**,
  e ainda tem **Rever commit** para o commit inteiro.
- O **✕** do chip, ou Escape na lista de commits, volta ao histórico do ramo.
- **Carregar mais** continua por todo o histórico do arquivo, uma página de 200
  commits por vez.
- Uma pesquisa também encontra commits de antes de uma renomeação. Ela cobre os 5.000
  commits mais recentes do histórico do arquivo, e a lista avisa quando os mais antigos não foram
  pesquisados. Um termo `path:` é ignorado no histórico de um arquivo, e a barra de status
  avisa.
- Um arquivo não rastreado ou ainda sem commit diz que não tem commits, e um
  clone superficial diz, sob a última linha, que o histórico mais antigo não está disponível
  localmente.
- Na lista de arquivos sob o commit, Enter compara essa revisão com o
  arquivo de trabalho. Quando o arquivo não existe mais na árvore de trabalho, mostra
  a alteração do commit em vez disso.

Digitar na caixa de filtro restringe os commits já carregados. Pressionar **Enter**
ali (ou **Git: Pesquisar todo o histórico**, `git.log.searchHistory`) pesquisa em
todo o histórico o que a caixa diz; `git.log.search` pede os termos
antes:

| Termo | Significado |
| --- | --- |
| qualquer outra palavra | texto da mensagem; todas as palavras precisam corresponder |
| `author:name` | o nome ou o e-mail do autor contém `name` |
| `content:text` | commits que adicionam ou removem `text` |
| `since:date`, `until:date` | qualquer coisa que o Git leia como data |
| `path:glob` | commits que tocam um caminho correspondente, a partir da raiz do repositório |

Os termos são separados por espaços, aspas duplas mantêm os espaços dentro de um termo, e a
correspondência ignora maiúsculas e minúsculas. Uma pesquisa em execução é cancelada quando você a substitui ou
a apaga.

**Redefinir** (Soft, Mixed ou Hard) diz quantos commits saem do ramo e
quantos deles não estão no upstream, e pergunta antes de deixar algum para trás.
Reverter um commit de merge pergunta qual pai é a linha principal.

## Blame

`git.toggleBlame` (`C-x v g`) mostra o último commit, o autor e a data de cada linha,
em uma coluna da margem; **Anotar o arquivo atual** (`git.annotate`) a ativa. `git.blameShowCommit` abre o diff do commit que alterou por último
a linha do cursor.

![Um arquivo Java com a margem de blame ativada: cada linha mostra o autor e a data, e as três linhas alteradas mostram Você · Alterações não confirmadas](/screenshots/docs/git-blame.png "Anotações de blame na margem; as linhas que você ainda não confirmou dizem isso.")

- **Anotar a revisão anterior** (`git.blamePreviousRevision`) abre o arquivo como
  ele era antes do commit ao qual a linha do cursor é atribuída, também anotado, para que
  você possa acompanhar uma linha de volta pelo histórico.
- **Ignorar alterações de espaços** (`git.blame.ignoreWhitespace`) passa por cima dos
  commits que só alteraram espaços em branco (`git blame -w`).
- **Detectar linhas movidas e copiadas** (`git.blame.detectMoves`) acompanha linhas
  movidas ou copiadas dentro de um arquivo e entre arquivos (`git blame -M -C`).
- Um arquivo `.git-blame-ignore-revs` na raiz do repositório é usado automaticamente
  quando a configuração `blame.ignoreRevsFile` do Git não nomeia nenhum arquivo. Um `blame.ignoreRevsFile`
  na sua configuração global do Git que nomeia um arquivo que este repositório não tem é
  ignorado, para que não impeça o blame aqui. O mesmo vale em um
  [host remoto](#repositories-on-a-remote-host), onde a configuração do Git lida é a
  do host.

As duas opções valem para a janela em que foram definidas.

## Links permanentes

**Copiar link permanente** (`git.copyPermalink`, em **Git ▸ Histórico e blame**) copia
o endereço web do arquivo atual no commit HEAD, com as linhas selecionadas
(ou a linha do cursor) marcadas, pronto para colar em um chat ou em uma issue. No
[Mapa do projeto](/docs/project-map), ele está no menu de um cartão de código e no menu de um
arquivo ou de uma pasta (`projectMap.copyPermalink`).

- Funciona com remotos do GitHub, GitLab, Bitbucket (Cloud e Server / Data Center),
  Gitea, Forgejo, Codeberg, sourcehut e Azure DevOps, no remoto que o
  ramo acompanha (senão `origin`, senão o primeiro). Um remoto SSH cujo host é um
  alias do `~/.ssh/config` (`git@github-work:org/repo.git`) gera um link para o host que o
  alias representa, e `ssh.github.com` para github.com.
- No GitHub, um link com linhas para um arquivo que o GitHub mostra renderizado (Markdown, um
  notebook, SVG, CSV) abre a visualização do código-fonte, onde as linhas ficam marcadas.
- As linhas continuam certas quando o arquivo tem edições não salvas ou sem commit acima
  delas. Quando as linhas selecionadas estão todas sem commit, o link é para o arquivo
  inteiro.
- A barra de status mostra o link que copiou, avisa quando o HEAD ainda não recebeu push
  (o link funciona depois que receber) e diz por que não há link: nenhum repositório, nenhum
  commit, nenhum remoto em um host web, ou um arquivo que ainda não tem commit.

## Stashes

**Salvar alterações (stash)…** (`git.stash`) aceita uma mensagem opcional e três opções:
incluir os arquivos não rastreados, salvar somente as alterações preparadas (Git 2.35 ou posterior) e
manter as alterações preparadas no índice.

**Stashes…** (`git.stashes`) lista todos os stashes com os arquivos que eles contêm. Enter
mostra as alterações de um stash como uma revisão, e cada stash pode ser aplicado, recuperado,
descartado, transformado em ramo ou ter o nome copiado. `git.stashPop` aplica
e remove o stash mais recente, `git.unstash` aplica um que você escolher, e
`git.stashDrop` exclui um. As outras ações começam escolhendo um stash: **Recuperar
e remover um stash…** (`git.stashPopChosen`), **Mostrar as alterações de um stash…** (`git.stashShow`),
**Criar um ramo a partir de um stash…** (`git.stashBranch`) e **Copiar o nome de um stash…**
(`git.stashCopyName`).

Um stash que é aplicado com conflitos é mantido, e os arquivos em conflito aparecem na
janela Commit. Um stash que sobrescreveria alterações locais não é aplicado.

## Patches

**Criar patch…** (`git.createPatch`) grava as alterações preparadas, as alterações não
preparadas ou um commit que você escolher como patch, em um arquivo ou em um novo buffer sem título.
**Criar patch…** em uma linha do Histórico do Git (`git.log.createPatch`) faz o mesmo para
esse commit.

**Aplicar patch…** (`git.applyPatch`) aplica um arquivo `.patch`/`.diff`, ou o
buffer ativo se ele for um patch, à árvore de trabalho ou ao índice. O patch
é verificado antes: um que não se encaixa não muda nada, mostra a mensagem do Git
e oferece **Tentar mesclagem de 3 vias**, que aplica o que se encaixa e deixa marcadores de
conflito onde não se encaixa. Esses conflitos aparecem na janela Commit como quaisquer
outros.

Para ler um patch antes de aplicá-lo, veja
[Diff e merge](/docs/diff-merge#diff-viewer).

## Repositórios em um host remoto

Um repositório em uma [pasta remota](/docs/remote) funciona como um local, depois que
o host dele [tem permissão para executar comandos](/docs/remote#allowing-a-host-to-run-commands):
contagens de ramo e de commits à frente e atrás, arquivos alterados, barras de alteração, histórico e blame,
preparar arquivos inteiros ou blocos isolados, fazer commit, ramos, stashes, e fetch,
pull e push. Todo comando é o `git` do próprio host, executado pela mesma conexão
SSH com as credenciais do host (as chaves SSH e os auxiliares de credenciais dele);
nada pede nada, então um remoto HTTPS que precisa de senha falha em vez de
pedi-la. Para usar um `git` diferente do que está no `PATH` do host, defina
**Git** para esse host em Configurações → Remoto; *Git: definir o comando git* vale só para esta
máquina.

Um projeto remoto pode conter outros repositórios: um repositório aninhado, um submódulo
ou outra árvore de trabalho. As ações Git da árvore do projeto e do menu da aba sobre os
arquivos deles agem sobre o repositório ao qual o arquivo pertence, como acontece localmente. O Editora pergunta
ao host onde estão os repositórios do projeto quando o projeto abre, depois de um
Clone ou Init, e quando a árvore do projeto é atualizada. Até o host
responder, um arquivo dentro da pasta do repositório atual conta como parte dele.

Na janela de um projeto remoto, **Clonar** clona nesse host em uma pasta que você
digita como o host a nomeia (`~` é a pasta pessoal da conta lá); o formulário propõe
a pasta pai do projeto, e o botão Procurar…, que escolhe uma pasta local,
fica oculto. **Criar um repositório** (`git.init`) também o cria
no host. A janela de ferramentas e os comandos do [GitHub](/docs/github) usam o
`gh` do próprio host, autenticado lá.

Um repositório em um projeto cujas ferramentas [são executadas em um contêiner](/docs/remote#tools-in-a-container)
ou [em uma distribuição WSL](/docs/remote#tools-in-wsl-windows) funciona da mesma forma,
com o `git` encontrado ali e a configuração e as credenciais dele. As configurações
de ignore-revs do blame funcionam ali como em um host.

## O que é executado automaticamente

Alguns comandos Git são executados sem você pedir: status, o diff da margem, histórico, blame
e consultas ao conteúdo de arquivos acontecem conforme você abre arquivos e troca de aba. O Editora executa
essas leituras em segundo plano de modo que a configuração do próprio repositório não possa iniciar um
programa por meio delas. `core.fsmonitor` e os hooks são sobrescritos, os drivers externos de diff
e de textconv são desligados, e o Git nunca espera por um prompt de terminal.
Um clone parcial também é instruído a não buscar objetos ausentes sob demanda; isso exige o
Git 2.45 ou mais recente (ou uma versão de manutenção 2.39.4–2.44.1), e as versões mais antigas
ignoram a instrução.

Os drivers de filtro, selecionados pelo `.gitattributes`, são executados quando o Git precisa recalcular o hash de
um arquivo modificado. Em uma pasta em que você não [confiou](/docs/trusted-folders),
as leituras em segundo plano esvaziam os que o `.git/config` do próprio repositório define,
para que um repositório extraído de um arquivo compactado não possa nomear um programa para executar dessa forma;
os da sua própria configuração do Git (o Git LFS, por exemplo) são executados normalmente. Em uma
pasta confiável, todos os filtros são executados.

Os comandos que você mesmo inicia (commit, checkout, pull, push e o resto) não
têm restrições, então os seus hooks são executados como em um terminal. Um nome de revisão
que começa com `-` é recusado em vez de ser passado ao Git, onde seria
lido como uma opção.

Nenhuma das leituras automáticas contata um remoto. O único comando de rede que o Editora
inicia por conta própria é o [fetch automático](#automatic-fetch) opcional, que vem
desativado por padrão.

## Ver o que foi executado

O console **Saída** (`tool.buildOutput`) tem uma aba **Git** com uma
transcrição do que o Editora executou em seu nome: a linha de comando, a saída dela e
o código de saída e a duração.

Ele registra os comandos que você *pediu*: commit, push, pull, fetch, checkout,
stash e clone. Ele deixa de fora as leituras de `status` e de `diff` que repete a cada
troca de aba, mudança de foco e salvamento, que os soterrariam.

Clone, fetch, pull e push abrem a aba Git assim que começam e mostram o
comando em execução: a linha de comando `git`, depois o próprio progresso do Git (contando,
recebendo, resolvendo, gravando) atualizado no lugar, e depois a linha de saída. Enquanto um deles
está em execução, o botão **Parar** da aba ou `git.cancel` o cancela. Um comando que falha
também traz a aba para a frente. Um comando local bem-sucedido não, de modo que uma ação do
Histórico do Git deixa o histórico à vista e a transcrição está lá quando você abre a
janela.

Um push, pull, commit ou outro comando Git ainda em execução quando você fecha a
janela dele termina sozinho. Se depois falhar, nenhuma caixa de diálogo abre, já que ninguém poderia vê-la. Outra janela
aberta do Editora avisa em vez disso, na barra de status e no registro de mensagens, como um erro
não lido que nomeia o projeto, com a saída do Git em uma linha: *Falha no push (na
janela de site, já fechada): remote: rejected by policy · …*. Sem nenhuma outra
janela aberta, a falha vai para o
[Registro da aplicação](/docs/troubleshooting#seeing-errors-in-a-packaged-build).

Depois de um pull, a transcrição lista os arquivos que ele alterou. Clicar no gráfico de
alterações de um arquivo (`4 ++--`) abre um diff desse arquivo entre o commit em que você estava
e o que o pull trouxe; clicar no nome do arquivo abre o arquivo.

Para comparar arquivos e resolver conflitos de merge, veja
[Diff e merge](/docs/diff-merge). Para pull requests, revisões e execuções de CI, veja
[GitHub](/docs/github).

---
title: GitLab (alfa)
description: "Merge requests, issues e pipelines pela sua própria CLI glab: revisar, fazer checkout, criar, aprovar, comentar e ler os jobs com falha."
source: 228a9646f752
---

> **Alfa.** A integração com o GitLab é nova e ainda tem arestas. Ela vem **desativada por
> padrão**: ative-a em **Configurações → Controlo de versões → GitLab** (marcada como
> *Alfa*) ou com **GitLab: Ativar/desativar** (`view.toggleGitlab`).

O Editora conversa com o GitLab pela [CLI `glab`](https://gitlab.com/gitlab-org/cli)
que você já tem instalada e autenticada. **O Editora nunca lida com um token.** Ele
chama o `glab`, como a [integração com o GitHub](/docs/github) faz com o `gh`, então
o gitlab.com e as instâncias autogerenciadas do GitLab funcionam, sem nenhuma configuração
de host própria.

Ela funciona como a integração com o GitHub, com as palavras do GitLab: um **merge request**
onde o GitHub tem um pull request, um **pipeline** onde o GitHub tem uma execução de workflow,
e os **jobs** do pipeline do head onde o GitHub tem verificações. Tudo o que não está
descrito aqui funciona como diz a [página do GitHub](/docs/github).

Depois de ativada, ela fica invisível até que tudo isto seja verdade:

1. O [suporte a Git](/docs/git) está ativado.
2. O `glab` está no seu `PATH` (ou a localização dele está definida em **Comando / caminho do glab** na
   página das Configurações, ou com **GitLab: Definir o comando glab…**, `gitlab.setCommand`).
3. O `glab` está autenticado (`glab auth status`).
4. Um dos remotos do repositório aponta para um host do GitLab: um host com `gitlab`
   no nome, ou qualquer host em que o `glab` tenha uma conta.
5. O repositório tem um merge request aberto, uma issue aberta ou um pipeline.

Se alguma dessas condições falhar, a janela de ferramentas GitLab e o indicador da barra de status não
aparecem, e cada comando informa o motivo.

## Autenticação

A autenticação acontece fora do editor. Execute:

```bash
glab auth login
```

Para uma instância autogerenciada, adicione `--hostname gitlab.example.com`. Depois execute
**GitLab: Atualizar** (`gitlab.refresh`), ou simplesmente use qualquer comando do GitLab: um
comando que encontra o `glab` ausente ou desconectado verifica de novo.

## A janela de ferramentas GitLab

**Janela de ferramentas: GitLab** (`tool.gitlab`) abre uma janela como a do GitHub, com
quatro segmentos:

- **Merge requests**: um duplo clique (ou **Revisar diff**) abre o merge request em
  uma aba de revisão; **Fazer checkout** executa `glab mr checkout`.
- **Issues**: abre no navegador.
- **Execuções** (os pipelines): **Ver log de falhas** imprime o log dos jobs com falha do pipeline
  (não dos que têm permissão para falhar) na aba CI do console Saída; **Executar novamente os
  jobs com falha** tenta de novo os jobs com falha e os cancelados; **Executar novamente** inicia um novo
  pipeline no mesmo ramo ou etiqueta; **Cancelar execução** pergunta antes. Um pipeline
  esperando por um job manual aparece como em espera; ele é iniciado no GitLab.
- **Lista de pendências**: as suas pendências do GitLab para este projeto; veja
  [A lista de pendências](#the-to-do-list).

O filtro de estado, **Meus** (os merge requests e as issues que você abriu), a
caixa de filtro, a pesquisa no GitLab a partir dela e **carregar mais** funcionam como no GitHub.

## A lista de pendências

O segmento **Lista de pendências** (**GitLab: Mostrar a lista de pendências**,
`gitlab.showNotifications`, também em Git ▸ GitLab) é a contraparte no GitLab das
notificações do GitHub. Ele lista as suas pendências apenas para este projeto
(`glab api todos?project_id=:id`), das mais recentes para as mais antigas; as de outros projetos ficam
no GitLab. Cada linha mostra um ponto enquanto o item está pendente, do que ele trata
(merge request, issue, commit, epic, design, alerta, …), o título, por que ele foi
criado (revisão solicitada, atribuição, menção, dirigido a você, pipeline com falha,
aprovação necessária, não pode receber merge, adicionado por você, …) e há quanto tempo
mudou. O seletor de estado alterna entre **Pendentes** e **Todos**, que também
lista as já feitas.

Um duplo clique ou `Enter` abre o item: um merge request abre a aba de revisão dele, como
a linha dele em Merge requests faz, e qualquer outra coisa abre no GitLab no seu
navegador. Abrir um item pendente o marca como feito no GitLab. O menu da linha oferece
**Marcar como feita**, abrir no GitLab e copiar a URL.

- **GitLab: Marcar a pendência selecionada como feita** (`gitlab.markNotificationRead`)
  marca o item selecionado como feito sem abri-lo.
- **GitLab: Marcar todas as pendências deste projeto como feitas**
  (`gitlab.markAllNotificationsRead`) marca como feitos os itens pendentes deste projeto,
  um de cada vez, e depois os lista de novo. O próprio "mark all as done" do GitLab
  marcaria como feitos também os itens de todos os outros projetos, por isso não é usado. Um item que
  chega enquanto isso é executado fica pendente.

A lista de pendências precisa de um token do `glab` com o escopo `api`. Quando o GitLab recusa
o token pelo escopo dele, o segmento avisa; entre de novo com `glab auth login`
usando um token assim. Qualquer outra recusa (um projeto que você não pode ver, uma
conta bloqueada) é mostrada como o GitLab a informa. O Editora não consulta as pendências periodicamente nem mostra um contador para elas.

## Jobs e artefatos de um pipeline

O menu da linha de um pipeline também tem **Mostrar jobs…** e **Baixar artefatos…**, para
qualquer pipeline, seja qual for o estado dele. Eles estão na paleta como **GitLab: Mostrar os jobs
do pipeline selecionado** (`gitlab.showRunJobs`) e **GitLab: Baixar os artefatos do
pipeline selecionado** (`gitlab.downloadRunArtifacts`).

**Mostrar jobs…** lista os jobs do pipeline, cada um com o stage, o estado e quanto
tempo levou (ou *em execução*, *não iniciado*). Escolha um para ver o **log inteiro** dele na
aba CI, como está naquele momento, com os mesmos quadros de pilha clicáveis e o
final de 3.000 linhas de um log de falhas. É a forma de entrar em um job que passou, ou em um job de
um pipeline ainda em andamento. Um job que foi tentado de novo aparece uma vez, como a tentativa mais recente.

**Baixar artefatos…** lista os jobs do pipeline que guardaram um arquivo compactado de artefatos,
cada um nomeado pelo job e mostrado com o tamanho do arquivo compactado. Escolha um e uma
pasta: o Editora baixa o arquivo compactado desse job
(`glab api projects/:fullpath/jobs/<id>/artifacts`) e o descompacta ali, em uma pasta com
o nome do job, e a barra de status diz onde. O arquivo compactado é buscado pelo
id do job, então é sempre o job deste pipeline, não o mais recente com esse nome no
ramo. Um arquivo compactado com uma entrada que iria parar fora dessa pasta (um caminho
`../`, um caminho absoluto ou um caminho que passa por um link simbólico) é recusado
inteiro, e nada é descompactado. Um arquivo compactado que passou da data de expiração é listado como
*expirado* e não é baixado, já que o GitLab não tem mais os arquivos dele.

## Revisar um merge request

A aba de revisão mostra a descrição e os arquivos alterados do merge request, lidos
pela API do GitLab. **Enviar revisão…** oferece **Comentar** e **Aprovar** (o GitLab
não tem uma revisão de "request changes" que um cliente da API possa enviar). Uma revisão feita pela aba
fica presa ao commit de head que ela carregou: os comentários de linha que você rascunhou nos diffs
dos arquivos dela são enviados como discussões de diff nessas linhas, depois o comentário, depois a
aprovação, que o GitLab recusa se novos commits receberam push nesse meio-tempo. Quando o
head se moveu antes de você enviar, nada é enviado e a linha de status pede para
atualizar.

As discussões de diff que já estão no merge request são marcadas nas linhas delas, com
**Responder** e **Resolver** / **Reabrir**. Uma discussão colocada em um head anterior é
listada como desatualizada, com a linha original dela.

O GitLab não guarda uma marca de "visto" por usuário que o `glab` possa ler, então a aba de revisão
não tem caixas **Visto** nem o link **Alterações desde a sua última revisão**.

## Status do pipeline na barra de status

Em um ramo com um merge request aberto, a barra de status mostra os jobs do pipeline do head
dele, resumidos como no GitHub (✓, ✗ ou ○ com as contagens), e consulta periodicamente
enquanto algum está pendente. Os merge requests são escritos como o GitLab os escreve
(`!12`), aqui e em todo o resto do Editora. Clique nele (ou execute **GitLab: Mostrar verificações do merge request**,
`gitlab.showChecks`) para ver a lista de jobs, com um link para cada um e o log de um
job com falha.

## Criar um merge request

**GitLab: Criar merge request…** (`gitlab.createPr`) abre o mesmo formulário que no
GitHub, preenchido a partir dos commits do ramo e do modelo padrão do projeto
(`.gitlab/merge_request_templates/Default.md`). O ramo de destino, o rascunho,
os revisores, os responsáveis e as etiquetas vão para o `glab mr create`; a descrição vai pela
entrada padrão dele.

## Abrir no GitLab

**GitLab: Abrir arquivo no GitLab** (`gitlab.openOnGitLab`) abre o arquivo ativo na
linha do cursor no ramo atual.

## Limites conhecidos do alfa

- Os textos fora do inglês foram adaptados dos do GitHub e precisam da revisão de um falante
  nativo.
- Um merge request em um projeto cuja instância é alcançada por uma porta que não é a padrão
  é revisado pelo remoto que o `glab` escolhe, não pelo endereço do próprio merge
  request.
- Uma instância do GitLab instalada sob um subcaminho (`example.com/gitlab/…`) ainda não é
  suportada nas revisões.

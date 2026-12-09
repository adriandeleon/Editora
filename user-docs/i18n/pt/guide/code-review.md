---
title: Revisão de código
description: "Comente linhas dos arquivos do seu repositório, sugira alterações e responda, resolva ou descarte conversas de revisão, no editor e nos diffs."
source: 53ce029cbda3
---

O Editora permite revisar o código onde você o lê. Uma **conversa de revisão**
é um comentário sobre uma ou mais linhas de um arquivo em um repositório Git,
com as respostas a ele. As conversas acompanham as suas linhas conforme o
arquivo muda, e avisam quando o código de que tratavam desapareceu. Elas são
suas e ficam neste computador, a menos que você escolha
[mantê-las no projeto](#keeping-threads-in-the-project).

## Comentar linhas

Selecione as linhas (ou ponha o cursor em uma) e execute **Adicionar
comentário de revisão** (`review.addComment`), pela paleta de comandos ou pelo
menu de contexto do editor. Escreva o comentário na caixa que se abre; ele é
Markdown. **Comentar** o salva.

**Sugerir alteração** (`review.suggestChange`) começa o comentário com as
linhas selecionadas em um bloco de sugestão, como no GitHub:

````markdown
Use a clearer name.

```suggestion
    int retryCount = 3;
```
````

Edite as linhas dentro do bloco para o que elas deveriam ser. Qualquer
comentário pode levar uma sugestão dessa forma, inclusive uma resposta.

## Ler e responder a uma conversa

Uma conversa aparece como um marcador depois da sua última linha, como o code
lens de um servidor de linguagem: `💬 2 · Use a clearer name.` dá o número de comentários e o início
do primeiro. Clique nele, ou execute **Mostrar conversa de revisão**
(`review.showThread`) com o cursor nas linhas dela, para abrir o seu cartão sob
as linhas. O cartão mostra cada comentário com o autor e a hora, e o que uma
sugestão propõe. A partir dele você pode:

| Botão | O que faz |
| --- | --- |
| **Responder** | Adiciona o que você escreveu na caixa. Responder a uma conversa resolvida ou descartada a reabre. |
| **Resolver** / **Reabrir** | Marca a conversa como concluída, ou como não concluída. |
| **Descartar…** | Fecha a conversa sem agir sobre ela, com o motivo que você der. O motivo é guardado. |
| **Aplicar sugestão** | Substitui as linhas da conversa pela sugestão mais recente, como uma única edição que Desfazer reverte, e resolve a conversa. Nada é salvo até você salvar. |
| **Editar** | Altera o seu comentário mais recente na conversa. |
| **Excluir** | Exclui a conversa e todos os seus comentários, depois de perguntar. |

**Próximo comentário de revisão** (`review.next`) e **Comentário de revisão
anterior** (`review.previous`) levam o cursor de conversa em conversa no
arquivo, e dão a volta nas extremidades.

![Uma conversa de revisão aberta sobre a linha 50 de Shelf.java: o caminho e a linha, o comentário Round the subtotal to cents before it goes into total com o autor e a hora, um campo de resposta e os botões Responder, Resolver, Descartar, Aplicar sugestão, Corrigir com o agente, Editar e Excluir](/screenshots/docs/review-comment.png "A conversa de um comentário, aberta na sua linha.")

## Quando o código muda

Uma conversa fica ancorada no texto das suas linhas e em um pouco do que as
cerca, assim como uma [nota pessoal](/docs/bookmarks-notes). As edições movem o
marcador junto com as linhas; quando você salva, a conversa é mantida onde as
linhas estão agora. Quando as linhas são alteradas ou excluídas, a conversa fica
**desatualizada**: o cartão dela diz isso, e **Aplicar sugestão** é recusado,
já que as linhas que ela substituiria não estão lá. Se as linhas voltarem, por
um desfazer ou um revert, a conversa volta também.

Um arquivo que você renomeia ou move na janela de ferramentas Projeto leva as
suas conversas junto, e uma pasta também. **Salvar como** faz uma cópia sem
conversas próprias: o original fica com elas.

## Em um diff

Em um diff lado a lado em que um lado é o seu arquivo como está no disco (um
arquivo comparado com HEAD, um ramo ou uma revisão, ou uma alteração da árvore
de trabalho), a margem desse lado marca as linhas que têm uma conversa. Um
clique na marca abre o arquivo na conversa, com o cartão dela. **Adicionar
comentário de revisão** e **Sugerir alteração** também funcionam ali, com o
cursor ou a seleção no lado do seu arquivo.

## Revisar vários arquivos

Uma revisão de vários arquivos (**Rever alterações de trabalho**, **Rever
alterações preparadas**, um stash, duas revisões ou um arquivo de patch) os
lista por tipo: primeiro o código-fonte, depois os testes, a configuração, a
documentação e os arquivos gerados, como arquivos de lock e saídas minificadas
ou compiladas. Dentro do código-fonte e dentro dos testes, um arquivo que outro
arquivo da revisão usa vem antes desse arquivo, para que você leia o que é usado
antes do que o usa: um arquivo conta como usado quando outro o cita (o nome do
arquivo sem a extensão, como palavra inteira). Arquivos de texto simples e
arquivos com nomes de menos de três caracteres ficam de fora disso, e arquivos
que se usam mutuamente, ou que não usam nada, mantêm a sua ordem.

Os arquivos gerados ficam ocultos no início: **Mostrar N arquivos gerados**
abaixo da lista os traz de volta, esmaecidos, e **Ocultar arquivos gerados** os
oculta de novo. Uma revisão só de arquivos gerados mostra todos eles. Quando a
revisão tem mais de um tipo, um pequeno título marca onde cada tipo começa.

**Diff: pedir ao agente um passeio pela revisão** envia os diffs da revisão,
nessa ordem, ao [agente de IA](/docs/ai) e pergunta o que a alteração faz, onde
ela tem mais chance de estar errada e em que ordem lê-la. O agente é instruído
a não alterar nenhum arquivo. Quando o agente de IA está desligado mas as Ações
de IA estão ligadas, o mesmo passeio é escrito pelas Ações de IA; com os dois
desligados, a barra de status diz o que ligar. São enviados até 80.000
caracteres de diff; o prompt diz quantos arquivos ficaram de fora.

**Diff: passeio pela revisão com ações de IA** sempre usa as Ações de IA (o
provedor e o modelo em Configurações → Ações de IA): o passeio chega aos poucos
em uma nova aba
`walkthrough.md` mostrada como visualização de Markdown, como **IA: Explicar
seleção**, e termina com o provedor e o modelo que o escreveram.

## Arquivos vistos

Uma revisão de vários arquivos (**Rever alterações de trabalho**, **Rever
alterações preparadas**, um stash ou duas revisões) tem uma caixa ao lado de
cada arquivo para marcá-lo como visto, e conta os arquivos vistos até agora.
Marcar o arquivo que você está lendo passa para o próximo que você ainda não
viu. **Diff: marcar arquivo da revisão como visto** faz o mesmo pelo teclado.

As marcas são guardadas por repositório na pasta de configuração do Editora,
nunca no projeto, então uma revisão que você abre de novo se lembra delas. Um
arquivo cujo diff mudou desde que você o marcou aparece de novo como não visto.
Para pull requests, veja [GitHub](/docs/github): as marcas deles são as do
GitHub.

## A janela Comentários de revisão

**Janela de ferramenta: Comentários de revisão** (`tool.reviews`) lista as
conversas do repositório do arquivo ativo, por arquivo. Digite para filtrar por
caminho, texto ou autor. **Resolvidos e descartados** mostra essas também.
**Enter** ou um clique duplo abre uma conversa nas suas linhas com o cartão
dela, **Delete** a exclui, e o menu de cada linha tem **Abrir**, **Resolver**
ou **Reabrir**, e **Excluir**.

![Shelf.java com um marcador de comentário e as suas primeiras palavras no fim da linha 50, e a janela Comentários de revisão à direita listando essa conversa aberta sob o seu arquivo, com um campo de filtro e uma opção Resolvidos](/screenshots/docs/review-comments-window.png "A janela Comentários de revisão lista as conversas do projeto por arquivo.")

## Agentes

Um agente conectado por [MCP](/docs/mcp#review-comments), como o Claude Code,
pode ler as conversas, adicionar as suas próprias nas linhas que revisou,
responder e resolver uma conversa depois de fazer o que ela pede, com uma nota
que diz isso. Os comentários dele levam o seu nome; uma constatação que ele
marca com uma gravidade mostra isso primeiro,
`◆ IMPORTANT · Off by one`, e o cartão dela diz a categoria. Você as responde,
resolve ou descarta como qualquer outra conversa.

No Claude Code, `/mcp__editora__review_changes` pede que ele revise as suas
alterações não confirmadas e deixe as constatações aqui, e
`/mcp__editora__fix_open_comments` pede que ele trabalhe nas conversas abertas
(veja [Prompts do MCP](/docs/mcp#prompts)).

## Constatações

Uma constatação é uma conversa que um agente marcou com uma gravidade:
bloqueadora, importante, menor ou detalhe (nit). **Constatações** na janela
Comentários de revisão
(`review.toggleFindings`) lista só essas, de todos os arquivos juntos, as mais
graves primeiro. O menu de cada linha, assim como o cartão, tem:

| Linha | O que faz |
| --- | --- |
| **Corrigir com o agente** | Envia ao painel do [agente de IA](/docs/ai#ai-agent) o que corrigir: o arquivo e as suas linhas como estão agora, todos os comentários e a sugestão, se houver. Resolva a conversa quando estiver feito. |
| **Copiar instrução de correção** | Copia o mesmo texto, para colar em um agente em um terminal, como o Claude Code. Inclui o id da conversa, para que um agente com as ferramentas MCP do Editora possa resolvê-la ele mesmo. |
| **Descartar…** | Fecha a constatação com o seu motivo. |

**Corrigir conversa de revisão com o agente** (`review.fixWithAgent`) e
**Copiar instrução de correção** (`review.copyFixPrompt`) fazem o mesmo para a
conversa no cursor. Funcionam em qualquer conversa, inclusive um comentário seu.

Uma constatação descartada continua descartada: um agente que tenta adicionar
de novo uma constatação nas mesmas linhas é recusado e recebe o seu motivo.

### Enviar todos os seus comentários de uma vez

**Enviar comentários de revisão ao agente** (`review.sendWaitingToAgent`, em IA →
Revisar com o agente, e **Enviar ao agente** no topo da janela Comentários de revisão) envia ao
agente de IA todas as conversas abertas do repositório que você está revisando
em que a última palavra é sua, em uma só mensagem, arquivo por arquivo e linha
por linha. Comente as linhas de um diff enquanto o lê e depois envie todas: as
correções do agente voltam como o próximo turno dele, que você revisa como
qualquer outro. O botão conta as conversas que estão esperando. Cada conversa é
enviada uma vez; responda a ela (depois de o agente responder, digamos) e ela
volta a esperar. Uma constatação do próprio agente não é enviada de volta a ele
até você responder. Resolva cada conversa quando estiver feita.

## Manter as conversas no projeto

As conversas são guardadas em `reviews.json` na
[pasta de configuração](/docs/configuration) do Editora, por repositório:
privadas para você e para este computador. Ative **Configurações → Git →
Guardar os comentários de revisão no projeto** para guardar as conversas de
cada repositório no seu próprio `.editora/reviews.json`, que você pode
confirmar e compartilhar. As conversas já gravadas ficam onde foram gravadas.

Todas as janelas compartilham uma única cópia das conversas de um repositório.
Quando o arquivo muda no disco (um pull, uma troca de ramo, o commit de um
colega), as suas alterações são mescladas a ele conversa por conversa e
comentário por comentário, para que nenhum dos lados perca as suas. Se o
arquivo não puder ser lido, por exemplo porque um merge deixou marcadores de
conflito nele ou porque um Editora mais novo o gravou, o Editora nunca o
sobrescreve: a barra de status diz por quê, os seus comentários novos são
mantidos na memória e são adicionados ao arquivo assim que ele puder ser lido de
novo (na próxima vez que você abrir um dos arquivos do repositório).

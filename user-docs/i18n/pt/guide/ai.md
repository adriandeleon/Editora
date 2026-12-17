---
title: Assistência de IA
description: "Ações de IA pontuais e um agente de programação embutido, usando a API da Anthropic, um modelo local compatível com OpenAI, o provedor do agente do Editora, o Codex ou a CLI do Claude Code. Desligada por padrão."
source: 084558b7a2a6
---

O Editora tem IA opcional, **desligada por padrão** e configurada por você. Ela
vem em duas partes: ações rápidas e pontuais, e um agente embutido completo.
Para executar vários chats de agente lado a lado, cada um no seu próprio
worktree, há também o [ADE](/docs/ade), uma janela construída em torno das sessões de agente (alfa).

## Ligar a IA

1. Ligue **Ativar IA** em **Configurações → IA** (ou `view.toggleAiEnabled`). Essa
   chave geral controla tudo o que está nesta página: enquanto ela está desligada, todo recurso de
   IA fica desativado, diga o que disser a configuração própria dele.
2. Ligue a parte que você quer: as **Ações de IA** (`view.toggleAi`), o **Agente
   de IA** (`view.toggleAgent`), ou os dois.
3. Para as Ações de IA, escolha um [provedor](#providers), informe uma chave ou um
   endpoint e pressione **Testar conexão** na página Ações de IA (ou execute
   **IA: Testar conexão**, `ai.testConnection`). Para o agente, instale um agente
   ACP e confira o comando dele em Configurações → Agente de IA.
4. O preenchimento em linha tem uma chave própria em Ações de IA
   (`view.toggleAiCompletion`) e fica desligado até você ligá-lo.

### O menu IA

Enquanto a chave geral está ligada, a barra de menus tem um menu **IA**, entre Ferramentas
e Janela; desligue a IA e o menu some. Ele reúne o que de outro modo fica
espalhado pela paleta e pelos menus de clique direito. As entradas que você usa todo dia
ficam no primeiro nível; o resto fica um nível abaixo:

- o **Agente de IA**: abri-lo, iniciar uma sessão, ir para o chat, acrescentar a
  seleção ao prompt, pedir que ele corrija o problema no cursor, pará-lo;
  **Conversas** reúne retomar uma sessão, a lista de chats, o chat seguinte e o
  anterior, os chats em um worktree, copiar a última resposta, mostrar cada passo e
  o layout do agente;
- as **Ações de IA** sobre o código no cursor (Explicar, Revisar, Corrigir, Explicar
  erro, Sugerir nome), com **Editar com IA** para as que o alteram
  (Reescrever, Simplificar, Converter, Adicionar tipos, Adicionar documentação, Gerar testes) e
  **Gerar com IA** para as que escrevem algo em outro lugar: uma mensagem de
  commit, a descrição de uma pull request, uma regex, um comando de shell;
- **Revisar com o agente** (Revisar alterações, Desde a última revisão, Não confirmadas,
  Ramo e Enviar comentários de revisão ao agente), **Alterações do agente no arquivo** e
  **Reverter turno**, para o que um agente alterou;
- a chave geral da IA e três submenus de configurações, cada um com a chave da sua
  parte no topo: o do agente, o do provedor das Ações de IA (com o preenchimento
  em linha) e o do **servidor MCP** e da conexão do Claude Code que os agentes
  externos usam.

Uma entrada cuja parte está desligada fica acinzentada, e a dica dela nomeia a chave que
a liga.

![As Configurações na página IA: a chave geral Ativar IA ligada, com a sua descrição, e as páginas Agente de IA e Ações de IA listadas sob IA na barra lateral](/screenshots/docs/settings-ai.png "Configurações → IA: a chave geral de todos os recursos de IA.")

## Ações de IA

Estas chamam o modelo diretamente (em streaming) e são ativadas em **Configurações → Ações
de IA**:

| Ação | Comando |
| --- | --- |
| Gerar uma mensagem de commit a partir do diff preparado | `ai.generateCommitMessage` |
| Explicar a seleção (em um novo buffer Markdown) | `ai.explainSelection` |
| Reescrever a seleção segundo uma instrução (pode ser desfeito) | `ai.rewriteSelection` |
| Corrigir a seleção, ou o problema sob o cursor, a partir dos diagnósticos do servidor de linguagem (pode ser desfeito) | `ai.fixSelection` |
| Simplificar a seleção sem mudar o que ela faz (pode ser desfeito) | `ai.simplifySelection` |
| Acrescentar anotações de tipo, type hints ou anotações de nulidade (pode ser desfeito) | `ai.addTypes` |
| Converter a seleção: estilo funcional, laços simples, async/await, JSON, YAML ou um destino que você digita (pode ser desfeito) | `ai.convertSelection` |
| Escrever o comentário de documentação da seleção e inseri-lo (pode ser desfeito) | `ai.addDocs` |
| Escrever testes unitários para a seleção em uma nova aba | `ai.generateTests` |
| Revisar a seleção em busca de bugs (em um novo buffer Markdown) | `ai.reviewSelection` |
| Explicar o problema sob o cursor, ou um erro ou stack trace selecionado | `ai.explainError` |
| Sugerir nomes para o símbolo sob o cursor e depois renomeá-lo | `ai.suggestName` |
| Escrever uma expressão regular a partir de uma descrição, na barra de pesquisa | `ai.regexFromDescription` |
| Escrever um comando de shell a partir de uma descrição, no prompt do terminal | `ai.shellCommandFromDescription` |
| Escrever a descrição de uma pull request a partir do diff do ramo | `ai.generatePrDescription` |
| Parar a geração em andamento | `ai.cancel` |
| Testar a conexão com o provedor | `ai.testConnection` |

**Reescrever seleção** e **Gerar mensagem de commit** colocam o texto do modelo no
seu trabalho, então só aplicam uma resposta quando ela está **completa**. Uma resposta que foi
cortada no limite de saída do modelo, terminou porque a conexão fechou, voltou
vazia ou foi recusada é descartada, e a barra de status diz qual foi o caso. Uma
reescrita também é descartada se o texto selecionado mudou enquanto a resposta estava
sendo gerada. Explicar
escreve em um buffer próprio, então uma explicação parcial é mantida e marcada como
incompleta.

Reescrever recusa uma seleção com mais de 120.000 caracteres em vez de enviar
parte dela, porque a resposta substitui a seleção inteira. Corrigir, Simplificar, Adicionar
tipos e Converter são Reescrever com uma instrução embutida, então as mesmas regras
valem para elas.

A barra flutuante sobre uma seleção tem **Explicar** e **Reescrever**, e um
menu **Mais** com o resto. O submenu **Ações de IA** do clique direito no editor
lista todas elas. As ações que alteram o texto ficam de fora em um buffer
somente leitura.

- **Corrigir** sem seleção pega as linhas do problema sob o cursor. Ela
  passa ao modelo as mensagens do servidor de linguagem para essas linhas; sem um
  servidor, pede ao modelo que encontre os bugs sozinho. Ela também é a última entrada das
  correções rápidas (**Alt+Enter**, ou a lâmpada) em uma linha com um problema,
  e a lâmpada aparece nessa linha mesmo quando o servidor não tem nenhuma correção
  própria. Passar o mouse sobre um problema mostra os links **Corrigir com IA** e **Explicar** sob a
  mensagem dele; a dica continua aberta enquanto o ponteiro se move até ela.
- **Adicionar documentação** escreve o comentário de documentação que a linguagem usa (Javadoc, JSDoc, KDoc,
  `///` e assim por diante) e o insere acima da primeira linha da seleção, na
  indentação dela. Em Python, a docstring vai dentro da definição, sob a sua
  primeira linha.
- **Gerar testes** abre uma nova aba não salva com o nome no estilo do arquivo de teste
  (`FooTest.java`, `test_foo.py`, `foo.test.ts`, `foo_test.go`). Salve-a onde
  os seus testes ficam.
- **Sugerir nome** oferece cinco nomes em um seletor. O que você escolhe vai para
  a caixa **Renomear** do servidor de linguagem, para que todos os usos mudem. Onde nenhum servidor
  consegue renomear, o nome é copiado para a área de transferência.
- **Regex a partir de descrição** (também o botão de IA no fim das opções da barra de
  pesquisa) põe o padrão na barra de pesquisa com as expressões regulares ligadas. Um padrão que não compila é copiado para a área de transferência
  em vez disso, e a barra de status avisa.
- **Comando de shell a partir de descrição** (também o botão de IA ao lado do
  **+** do terminal, e o menu de clique direito do terminal) digita o comando no
  prompt do terminal, mas não o executa; confira-o e pressione **Enter**. Se nenhum terminal estiver
  pronto, ela abre um e põe o comando na área de transferência.
- **Escrever descrição da pull request** abre **Criar pull request** com a
  descrição sendo escrita. Nesse formulário, **Escrever com IA** sob
  *Descrição* faz o mesmo a qualquer momento. Ela substitui o que a caixa de descrição
  contém.

O topo da página **Ações de IA** tem um indicador de status que mostra se o
provedor responde: um *Conectado* verde, ou um *Não funciona* vermelho com o motivo.
Abrir as Configurações não envia nenhuma requisição. O Editora só verifica enquanto a página Ações de IA
está à vista, com uma requisição mínima, e mostra de novo um resultado dos últimos três
minutos em vez de perguntar duas vezes. **Testar conexão** ao lado do indicador
sempre verifica de novo. Enquanto **Ativar IA** ou **Ações de IA** está desligado, o indicador fica
cinza e nomeia a chave que está desligada, as linhas da página ficam acinzentadas e uma nota
diz qual chave ligar.

Há também o **preenchimento em linha**: depois de uma pausa na digitação, uma sugestão fantasma discreta de uma
linha aparece no cursor, e **Tab** a aceita. Ele usa um modelo rápido próprio
(padrão `claude-haiku-4-5`), separado do modelo das ações (padrão
`claude-opus-4-8`).

## Agente de IA

O **Agente de IA** é um chat com um agente de programação embutido, via
[Agent Client Protocol](https://agentclientprotocol.com) (ACP). O padrão é o
adaptador `claude-agent-acp` do Claude Code, mas qualquer agente ACP funciona
(Configurações → Agente de IA). O agente é uma **ferramenta externa instalada pelo usuário, nunca
incluída no Editora**. Cada cliente tem um cartão com o seu comando e uma linha dizendo se
ele está presente, por exemplo *claude-agent-acp: encontrado (/usr/local/bin/claude-agent-acp)*
ou *gemini: não encontrado*; o cartão do cliente em uso é marcado com **Em uso**.

Escolha um cliente na lista **Cliente de agente ativo**. Oito são ferramentas externas
com cartões próprios, em que o campo de comando substitui o comando padrão;
o nono, o [agente do Editora](#editora-agent), é embutido.

| Cliente | Comando padrão |
| --- | --- |
| Claude Code | `claude-agent-acp` (o adaptador ACP: `npm install -g @agentclientprotocol/claude-agent-acp`) |
| Claude Code CLI (o seu plano Claude) | `claude`, o próprio programa oficial: veja [Claude Code CLI](#claude-code-cli) |
| Gemini CLI | `gemini --acp` |
| GitHub Copilot CLI | `copilot --acp` |
| Codex CLI | `codex-acp` (o adaptador ACP: `npm install -g @agentclientprotocol/codex-acp @openai/codex`, depois `codex login`) |
| Qwen Code | `qwen --acp` |
| OpenCode | `opencode acp` |
| LM Studio / Bionic (OpenCode) | `opencode acp`, apontado para o modelo e o endpoint de API local definidos para LM Studio / Bionic na página Ações de IA |
| Agente do Editora | nenhum: ele roda dentro do Editora |

O adaptador do Claude Code mudou de nome, e o Editora executa só o comando novo, `claude-agent-acp`. O antigo, `claude-code-acp`, não recebe atualizações e não é mais executado no lugar dele: se um chat disser que não conseguiu iniciar o adaptador do Claude Code, instale o pacote indicado acima.

- Enquanto o [servidor MCP](/docs/mcp) está ligado, cada nova sessão também recebe
  **as ferramentas do próprio Editora**: os seus arquivos abertos, edições que você pode desfazer ou aprovar,
  diagnósticos, pesquisa, definições e referências, comentários de revisão, resultados
  de testes e estado de depuração. O agente inicia o `editora mcp` do Editora para elas,
  e pergunta a você antes de cada ação, como faz com as outras ferramentas dele. **Configurações → Agente
  de IA → Dar ao agente as ferramentas do Editora** desliga isso; vale a partir da
  próxima sessão. Os chats do [ADE](/docs/ade) também as recebem, sem nenhuma janela de IDE aberta.
- As leituras de arquivo dele veem o texto **não salvo** dos seus buffers abertos.
- As edições dele em arquivos abertos são aplicadas como **edições de buffer que podem ser desfeitas**, que você revisa e
  salva.
- Uma gravação em um arquivo que **não está aberto** vai para o disco. O texto anterior do arquivo
  é salvo antes no [histórico local](/docs/local-history)
  (uma entrada chamada *Antes de uma edição do agente de IA*), e a gravação é recusada se essa cópia
  não puder ser feita. Com o Histórico local desligado, a gravação segue sem cópia.
  O arquivo mantém a codificação, a marca de ordem de bytes e as quebras de linha.
- Ele **não pode substituir texto que não viu**. Uma gravação é recusada quando o arquivo
  ou o buffer mudou desde a última vez que o agente o leu, inclusive texto que você digitou
  nesse meio-tempo; o agente é orientado a ler o arquivo de novo.
- Uma ação que precisa de permissão é perguntada na transcrição, como um cartão
  âmbar: o que o agente quer fazer e, para uma alteração em um arquivo, as primeiras linhas dela
  (**Mostrar a alteração inteira** mostra o resto). Escolha quanto tempo a resposta vale:
  **Permitir uma vez**, **Permitir nesta sessão** (até a sessão do agente terminar;
  os outros chats continuam perguntando) ou **Permitir sempre neste projeto**. Uma linha no
  cartão diz o que uma resposta lembrada cobre: para um comando, o programa e o seu
  subcomando (*comandos que começam com “git status”*, nunca `git push`); para uma
  alteração, alterações em arquivos deste projeto. Um comando que executa um shell ou um
  interpretador, ou que encadeia, usa pipes, redireciona ou substitui, é lembrado
  só para aquele texto exato e só durante a sessão. Uma alteração fora do projeto ou
  nas configurações do próprio Editora é perguntada toda vez. Rejeitar, ou **Esc**,
  nega só desta vez; uma negação nunca é lembrada, a não ser que você escolha a resposta
  "nunca" do próprio agente.
- Tab chega às respostas do cartão; **↑** e **↓** passam de uma para outra, **Enter**
  responde e **Esc** nega. De qualquer lugar, **Agente: Permitir**
  (`agent.permission.allow`), **Agente: Permitir nesta sessão**
  (`agent.permission.allowAlways`) e **Agente: Rejeitar**
  (`agent.permission.reject`) o respondem; "Sempre" só é escolhido no
  cartão. O cartão nunca toma o foco do teclado, então o que você está digitando no
  editor fica lá, e por um instante depois que ele aparece, cliques, teclas e
  comandos não o respondem. Uma solicitação ainda aberta quando o turno termina fecha
  sem resposta. A barra de status avisa quando há uma esperando.
- **Configurações → Agente de IA → Solicitações sempre permitidas** lista cada resposta
  "Permitir sempre neste projeto" com o seu projeto; **Remover** (ou o menu de clique direito da linha) desfaz
  uma, e o agente volta a perguntar.
- Em uma pasta de projeto em que você ainda não confiou, o primeiro prompt pede que você
  confie na pasta antes, como fazem os servidores de linguagem e as compilações: um agente pode carregar
  as configurações da própria pasta ao iniciar (o Claude Code executa os hooks do seu
  `.claude/settings.json`). Nada inicia se você recusar.
- Ele trabalha no projeto aberto na sua própria janela: essa pasta é onde ele
  roda, e as leituras e gravações de arquivo dele ficam restritas a ela. Sem projeto,
  a pasta é a do arquivo ativo. Sem nenhum dos dois, o agente recebe uma pasta nova e
  vazia só dele, que só você pode abrir e que é excluída quando a
  sessão termina; ele nunca inicia na sua pasta pessoal. Ele nunca pode
  tocar na configuração do próprio Editora nem em metadados de controle de versão como
  `.git/`, e pode ler mas não gravar a pasta `.editora/` do próprio projeto
  (os comandos dos servidores de linguagem, as configurações de execução compartilhadas e as revisões).
- Quando o projeto da janela muda (por exemplo, quando os projetos são desligados),
  a sessão termina e o painel avisa. O próximo prompt inicia uma nova sessão
  na nova pasta, perguntando antes se essa pasta não for confiável.
- Em um [arquivo grande sem desfazer](/docs/undo-history#files-without-undo), uma
  edição do agente é precedida por uma cópia no Histórico local, ou recusada quando não é possível
  fazer a cópia.
- As respostas aparecem conforme chegam. Imagens remotas em uma resposta não são carregadas; o
  texto alternativo e a URL são mostrados no lugar.
- Cada prompt inicia um turno, marcado como **Você**, com o arquivo e a linha que o editor
  enviou junto, embaixo.
- Cada chamada de ferramenta que o agente faz é um cartão de uma linha: um ícone do tipo dela
  (ler, pesquisar, editar, executar, buscar), o título e o status, que muda
  enquanto ela roda e termina com ✓ ou ✗ e o tempo que levou. Clique no cartão, ou
  pressione Enter ou Espaço sobre ele, para abri-lo: ele lista os arquivos que a chamada tocou,
  cada um com um link para o arquivo na sua linha, e o que a chamada devolveu. Uma chamada que
  falhou se abre sozinha. Uma chamada ainda em andamento quando o turno termina é marcada como
  parada.
- O que o agente pensa antes de responder (modelos que enviam o seu raciocínio,
  como o reasoner da DeepSeek) é uma linha fechada, *Pensando…* enquanto chega
  e *Pensou por 4 s* depois. Abra-a para lê-la.
- A transcrição acompanha o texto mais novo conforme ele chega. Só rolar para cima
  você mesmo (a roda do mouse, a barra de rolagem ou Page Up) interrompe isso: ela então fica
  onde você está lendo, e **Ir para o mais recente**, rolar de volta até o fim ou
  enviar um prompt volta a acompanhar o fim.
- Uma chamada que altera arquivos mostra a alteração: o cabeçalho do cartão diz quantas
  linhas ela acrescentou e removeu e, para o agente do Editora, os erros e
  avisos que o servidor de linguagem passa a relatar nesses arquivos (*Sem problemas*,
  *2 erros*). Abra o cartão para ver as primeiras linhas alteradas de cada arquivo.
- Um turno que alterou arquivos termina com uma barra: quantos arquivos, as linhas acrescentadas
  e removidas, um link para cada arquivo, **Revisar** (os arquivos antes do turno
  comparados com agora, em uma aba de diff) e **Desfazer** (devolve-os ao estado anterior, depois de perguntar).
- Acima do prompt, chips mostram o que vai junto com ele. O primeiro nomeia o arquivo e a
  linha (ou as linhas selecionadas) que o editor envia como contexto; o × dele deixa o
  contexto de fora só do próximo prompt. **@ Adicionar contexto**, ou digitar `@`, abre
  uma lista para anexar mais: a seleção, os problemas do arquivo ativo ou de
  todos os arquivos abertos, as alterações do Git em relação a `HEAD`, e arquivos e
  símbolos do projeto vindos do [índice do projeto](/docs/code-navigation#go-to-symbol-in-project). Up e Down se movem na lista,
  Enter ou Tab anexa, Esc a fecha. Um arquivo ou um símbolo é enviado como um link
  que o agente lê; a seleção, os problemas e as alterações do Git são enviados como texto.
- **📎 Anexar arquivos** acrescenta ao prompt arquivos de qualquer lugar do disco; você também pode
  soltar arquivos no painel, ou colá-los (ou uma captura de tela) no
  prompt. Uma imagem aparece como miniatura acima do prompt (clique nela para vê-la inteira; × a remove); qualquer outro arquivo, como um chip. Um arquivo de texto vai com o prompt como texto
  (até 256 KB); uma imagem (PNG, JPEG, GIF, WebP, até 5 MB) vai como imagem
  para um agente que lê imagens, como o Claude Code. Um arquivo grande
  demais, que não é texto, ou uma imagem para um agente que não lê imagens (os
  modelos DeepSeek do agente do Editora não leem) não é enviado, e a transcrição
  avisa. Uma captura de tela colada é salva em um arquivo temporário privado, excluído
  quando o Editora fecha.
- Digitar `/` no início do prompt lista comandos: `/new`, `/model`,
  `/mode`, `/agent`, `/history`, `/review`, `/undo`, `/copy`, e os comandos
  que o agente oferece (um comando próprio do agente é escrito por extenso para você enviar).
- Up no início do prompt traz de volta os prompts que você enviou neste chat
  (os de um chat reaberto também); Down no fim avança de novo, até o que você
  estava escrevendo.
- Pare um turno (Esc, **Parar** ou **Agente: Parar**) e o prompt dele volta ao
  compositor, com o que estava anexado, para que você possa alterá-lo e enviá-lo de novo.
  Ele não substitui algo que você já começou a escrever. Um prompt que não pôde
  ser enviado (a pasta não é confiável, ou o agente está desligado) volta do
  mesmo jeito.
- O prompt segue as teclas de edição do seu mapa de teclas, como os outros prompts: com o
  mapa de teclas Emacs, C-a, C-e, C-f, C-b, M-f, M-b, C-d, C-k, M-d, C-y e o resto.
  C-n e C-p se movem na lista de @ e de / e percorrem os prompts que você enviou, como Down
  e Up; C-g fecha a lista; C-y cola arquivos ou uma imagem como Ctrl+V faz.
- Um prompt enviado enquanto um turno roda espera como um chip **Próxima:** e é enviado quando
  o turno termina; o × dele o descarta. Envie mais e cada um espera com um chip
  próprio: eles vão um turno por vez, na ordem em que você os enviou.
- Backspace em um prompt vazio tira o último chip anexado. Tab alcança
  todos os botões do compositor (o × dos chips, **@ Adicionar contexto**, **📎 Anexar
  arquivos**) e, na transcrição, o **Copiar** de uma resposta e o **Inserir** e **Nova
  aba** de um bloco de código, que aparecem enquanto o teclado está neles.
- Em um painel acoplado estreito, o modelo e o que a sessão usou passam para uma linha
  própria sob os botões.
- O cabeçalho mostra o título da sessão (o seu primeiro prompt). Sob o prompt
  ficam o modo, o modelo, o que a sessão já usou e custou, e uma barra de
  quão cheia está a janela de contexto do modelo (âmbar acima de 70%, vermelha acima de 90%).
- Um bloco de código em uma resposta tem **Inserir** (põe o código no cursor do
  editor ativo, substituindo a seleção, como uma única edição que pode ser desfeita) e **Nova
  aba** (abre-o em uma nova aba não salva, realçado para a sua linguagem) ao lado
  do botão Copiar.
- Enquanto um turno roda, a barra de status diz o que o agente está fazendo (*Agente:
  Read Foo.java*); ela fica âmbar enquanto o agente espera a sua resposta.
  Clique nela para mostrar o painel.
- O agente pode ser acionado de onde está o problema: **Corrigir com o Agente de IA** em uma
  linha da janela Problemas, **Agente: Corrigir problema no cursor**
  (`agent.fixProblemAtCaret`) no editor, e **Perguntar ao Agente de IA sobre esta
  falha** em um teste que falhou em Resultados dos testes (ele envia a falha e o
  stack trace). O painel abre, e o prompt é enviado, ou espera o
  turno em andamento. O **Corrigir com o agente** de um comentário de revisão espera do mesmo jeito.
- Enquanto ainda está vazio, o painel oferece maneiras de começar para o arquivo ativo
  e o projeto (explicar o arquivo, corrigir os problemas dele, revisar as suas alterações
  não confirmadas). Quando o agente do Editora não tem chave de API, ele oferece **Configurar**
  no lugar, que abre a página de Configurações dele.
- Um turno que falha termina com o erro e **Tentar de novo**, que envia o mesmo
  prompt e os mesmos anexos de novo.
- Aponte para um prompt ou uma resposta (ou chegue a ele com Tab) para mostrar a linha embaixo dele:
  quando foi enviado (aponte para a hora para ver a data completa), **Copiar**, e **Editar na
  caixa de prompt** em um prompt (coloca o texto dele no prompt, depois do que você
  escreveu, para alterar e enviar de novo) ou **Abrir em uma nova aba** em uma resposta (o
  Markdown dela em uma nova aba não salva). Uma mensagem enviada hoje mostra só a hora; uma
  mais antiga mostra também a data, e um chat que o agente reproduziu de novo não mostra
  horas. Você também pode clicar com o botão direito em uma resposta ou um prompt e escolher
  **Copiar**. Uma resposta é copiada como Markdown. **Agente: Copiar última resposta**
  (`agent.copyLastAnswer`) copia a resposta mais recente pelo teclado.
- A transcrição tem limites: uma entrada guarda até 200.000 caracteres (um
  resultado de ferramenta mais longo mantém o início e diz quanto foi cortado), e a
  transcrição inteira até 1.000.000 de caracteres ou 2.000 entradas, saindo primeiro
  as mais antigas.

### Claude Code CLI

**Claude Code CLI (o seu plano Claude)** conduz o programa oficial `claude`
diretamente, sem adaptador para instalar. Os chats usam o plano Claude em que o `claude` está
conectado (Pro, Max ou um assento Team ou Enterprise), do jeito que o Claude Code faz
em um terminal.

- Instale o Claude Code a partir de [claude.com/claude-code](https://claude.com/claude-code)
  e entre na conta uma vez em um terminal com `claude auth login`. O Editora nunca lê as
  credenciais do Claude Code; ele inicia o `claude` e o deixa entrar na conta sozinho.
- Para que um chat seja cobrado no seu plano, o Editora inicia o `claude` sem nenhuma
  variável de ambiente `ANTHROPIC_` (uma chave de API, um token ou outro endpoint
  que você talvez tenha definido para outras ferramentas).
- Um comando em branco encontra o `claude` no `PATH` e onde os instaladores dele o colocam
  (`~/.local/bin`, `~/.claude/local`, Homebrew, a pasta global do npm, no
  Windows `claude.exe` ou o `claude.cmd` do npm), para que um Editora iniciado pelo
  Dock ou pelo menu Iniciar também o encontre. Defina o comando do cartão como um caminho para usar
  outro; as palavras depois do programa são passadas a ele.
- Se o `claude` estiver faltando ou não estiver conectado, o chat avisa e diz o que fazer.
  A linha do agente no [Doctor](/docs/doctor) encontra o `claude` do mesmo jeito e diz
  se ele está conectado.
- As imagens que você anexa a uma mensagem (PNG, JPEG, GIF ou WebP) são enviadas ao Claude
  Code como imagens; outro tipo de imagem é indicado pelo caminho.
- O Claude Code executa as próprias ferramentas (ler e editar arquivos, executar comandos,
  pesquisar) e as ferramentas do Editora como servidor MCP, como acima. Enquanto ele tem
  as ferramentas do Editora, algumas linhas acrescentadas ao prompt de sistema dele pedem que
  as prefira onde elas se saem melhor que as dele: diagnósticos depois de uma edição,
  definições e referências em vez de pesquisar o texto, a última execução de testes,
  o histórico local. Ele ainda pode usar as próprias. **Configurações → Agente de IA → Pedir
  ao agente que prefira as ferramentas do Editora** desliga isso; os outros agentes não
  recebem esse pedido. A lista **Modo**
  é a do Claude Code: **Perguntar** pergunta antes de cada alteração e de cada comando, **Editar**
  altera arquivos sem perguntar mas pergunta antes dos comandos, **Plano** só olha;
  aprovar um plano muda para Perguntar. **Auto** é o modo Auto do Claude Code
  Desktop: o Claude Code toma as decisões de permissão sozinho, verificando o risco de cada
  ação. Onde o seu plano ou o modelo escolhido não tem Auto, o Claude
  Code fica em outro modo, ou volta para outro, e a lista Modo mostra aquele
  em que ele roda. A lista **Modelo** é a que o Claude Code oferece ao seu plano.
- Cada permissão que o Claude Code pede é o cartão de permissão normal, com o
  diff de uma edição e o seu menu de alcance; nada é gravado nas suas configurações do
  Claude Code. Onde o cartão não tem menu de alcance, **Permitir neste chat** mantém
  a regra do próprio Claude Code só para este chat, e o botão nomeia as regras que
  mantém (por exemplo **Permitir neste chat: Bash(git log:\*)**); só as regras
  que permitem uma ferramenta são mantidas, nunca uma pasta acrescentada nem uma mudança de modo.
- O Claude Code grava os arquivos ele mesmo, e não pelos buffers do Editora. Antes
  de ele alterar um arquivo, em qualquer modo, o Editora guarda uma cópia no
  [histórico local](/docs/local-history) e acrescenta o arquivo às alterações
  do turno, para que [Revisar](#reviewing-what-an-agent-changed) e Reverter o vejam. A
  alteração é recusada se essa cópia não puder ser feita, se o buffer do arquivo tiver
  alterações não salvas (salve-as ou reverta-as antes), ou se o arquivo for da
  configuração do Editora, metadados de controle de versão ou a pasta `.editora` de um projeto.
  Um comando que o Claude Code executa ainda pode alterar arquivos sem cópia. Quando o
  Claude Code altera um arquivo que está aberto sem alterações não salvas, a aba dele
  mostra o texto novo na hora.
- **Parar** interrompe o Claude Code; um que não pare em poucos segundos é
  encerrado, e a próxima mensagem retoma o chat. Reabrir um chat a partir de
  **Conversas** retoma a própria sessão do Claude Code e mostra o chat como estava.
  O Editora guarda o que cada chat mostrou (os seus prompts, com os anexos citados
  mas não copiados, as respostas e os cartões de ferramentas) na sua pasta de
  configuração, legível só por você; os 40 chats mais recentes são mantidos, e **Excluir…**
  remove a cópia de um chat.

### Agente do Editora

O **agente do Editora** é o agente próprio do Editora. Ele roda dentro do editor, sem
nada para instalar, e conversa com um provedor de modelos que você escolhe no cartão dele em
**Configurações → Agente de IA**, com chave e modelo próprios, separados das Ações de IA.
Cada provedor guarda a sua própria chave, então trocar de provedor nunca envia a chave de um
provedor a outro:

| Provedor | Endpoint | Chave |
| --- | --- | --- |
| DeepSeek (o padrão) | `https://api.deepseek.com/chat/completions` | necessária |
| OpenRouter | `https://openrouter.ai/api/v1/chat/completions` | necessária |
| LM Studio / Bionic | `http://127.0.0.1:1234/v1/chat/completions` | opcional |
| Personalizado | qualquer URL de chat completions compatível com OpenAI; uma URL de servidor ou uma base `/v1` é completada | opcional |

- Cada prompt leva uma breve descrição do que você está olhando: o
  arquivo ativo, a linha do cursor e o método ou a classe em volta dela, a
  seleção, os arquivos abertos e onde um depurador pausado parou. Assim, "o que
  isto faz?" funciona sem colar código. **Incluir contexto do editor nos prompts**
  também desliga isso.
- **Ele explora o projeto do jeito que você faria no editor:** o **outline**
  de um arquivo, o código-fonte de um símbolo (**read_symbol**), **definition**,
  **references** e **hover** do servidor de linguagem, **workspace
  symbols**, e para o resto **read_file**, **search**, **list_files**,
  **diagnostics** e **git status**. Cada chamada é uma linha no painel.
- **Ele altera código** com **edit_file** (texto exato, substituído uma vez a menos que
  peça todas as ocorrências), **write_file** (um arquivo novo, ou um curto
  inteiro) e **rename_symbol** (a renomeação do servidor de linguagem, entre arquivos;
  **LSP: desfazer a última refatoração** a reverte). As edições dele seguem as regras acima para
  todo agente: um arquivo aberto recebe uma edição não salva que pode ser desfeita, um arquivo que não está
  aberto é gravado depois de uma cópia no Histórico local, e nada que ele não leu é
  sobrescrito. Depois de cada edição ele recebe os **erros e avisos do
  servidor de linguagem** para o arquivo, e assim corrige o que quebrou sem compilar.
- **Ele age no editor:** **show_file** traz um arquivo para a frente em uma linha,
  para mostrar a você do que ele está falando; **list_commands** e **run_command**
  encontram e executam os próprios comandos do Editora (compilar, executar, testar, formatar, uma janela
  de ferramentas), como você faria pela paleta; **open_project** abre uma pasta como
  projeto em uma janela própria, deixando este chat onde está. Executar um
  comando ou abrir um projeto sempre pergunta antes, em todos os modos, com **Permitir
  neste chat** para esse comando; o modo Plano não os oferece. Ele nunca
  executa comandos que encerrariam o chat (sair, reiniciar, fechar ou trocar o
  projeto), que conduziriam o Agente de IA ou as chaves de IA, ou que mudariam uma configuração de plugin, de confiança
  ou de segurança.
- **Ele executa e testa:** **run_tests** executa o teste em uma linha, uma classe de teste
  inteira ou todos os testes do projeto com o executor de testes do próprio Editora, para que a
  execução apareça na janela **Resultados dos testes**, e recebe cada falha com a sua
  mensagem, stack trace e localização; **test_results** lê a última execução, sua
  ou dele. **run_shell** executa uma linha de comando (uma compilação, um script, `git`) na
  pasta do projeto e recebe o código de saída e a saída; uma saída longa mantém o
  início e o fim. Os dois perguntam antes, em todos os modos, e o modo Plano não
  os oferece. **Permitir nesta sessão** ou **Permitir sempre neste projeto** em um
  comando cobre só o mesmo programa e subcomando (permitir `git status`
  não permite `git push`). Um comando cuja segunda palavra não é um subcomando
  simples (uma opção, como em `git --no-pager log`, ou um caminho), um que executa um
  shell, um interpretador, outro comando ou outra máquina (`bash`, `sh`,
  `python`, `node`, `env`, `xargs`, `sudo`, `ssh` e afins), um cujo
  subcomando executa o que vem depois dele (`npm exec`, `uv run`, `docker run`) ou prepara
  o que roda mais tarde (`git config`), e um que encadeia, usa pipes ou redireciona
  são permitidos só para aquele texto exato, e só durante a sessão.
  Antes que qualquer um deles rode, os arquivos que o agente editou são salvos, para que a execução veja as
  alterações dele. **Parar** encerra um comando em andamento (e o que ele iniciou) ou uma execução de testes.
  Em um projeto SSH, WSL ou de contêiner, run_shell roda nesse host,
  distribuição ou contêiner (quando executar comandos ali está ligado e
  permitido para ele), e Parar também encerra o comando ali.
- **Ele depura o teste que falha:** **debug_test** executa um teste (ou a classe dele)
  sob o depurador do Editora com os pontos de interrupção que escolher, e recebe de volta
  onde o teste parou: a pilha de chamadas e as variáveis do frame pausado.
  A partir daí, **evaluate** avalia uma expressão nesse frame, e há **debug_step**
  (continuar, passar por cima, entrar, sair), **debug_state** e **debug_stop**. A
  sessão é a da própria janela Depurar, então você pode acompanhá-la ou assumi-la, e
  os pontos de interrupção que ele definiu ficam na margem. Iniciar uma depuração e
  avaliar (o que pode executar código) perguntam antes; **Permitir neste chat** em uma
  avaliação cobre só essa mesma expressão. O modo Plano só lê o estado.
  **breakpoints** lista, define e remove os seus pontos de interrupção, então ele pode
  deixar um para você ou limpar os dele. Em uma sessão do [ADE](/docs/ade#the-agent-debugs-a-test)
  sem nenhuma janela de IDE aberta na pasta dela, o próprio depurador da pasta executa
  o teste.
- **Ele conhece um projeto Spring Boot:** **spring_mappings** encontra o handler de
  uma URL, **spring_beans** mostra como os beans estão ligados (e uma injeção a que nenhum
  bean atende), e **spring_live** lê os mapeamentos, os beans ou o
  ambiente da aplicação em execução. Os três só leem; veja
  [Spring Boot](/docs/spring-boot#for-agents-spring_beans-spring_mappings-spring_live).
- **Ele responde no editor, não só no chat:** **add_review_comment**
  deixa um comentário em linhas, na margem e na janela Comentários de revisão, para você
  responder e resolver como qualquer comentário de revisão (ele também pode listar, responder e
  resolver conversas); **propose_edit** mostra uma alteração como diff para você aceitar
  ou rejeitar, e nada muda a menos que você aceite; **show_on_map** leva você
  pelos lugares de que a resposta dele trata no Mapa do projeto, um cartão por parada
  com a sua nota ao lado, percorridos com a barra de percurso (um percurso não salvo e somente
  leitura: nada é gravado no projeto). Nenhuma delas altera um arquivo
  por conta própria, então o modo Plano as mantém.
- **Modos**, na lista de modos do painel: **Editar** (o padrão) altera arquivos
  sem perguntar; **Perguntar** pergunta antes de cada alteração, com **Permitir neste
  chat** para parar de perguntar; **Plano** só olha e descreve alterações.
- As consultas ao servidor de linguagem abrem o arquivo em uma **aba em segundo plano**, nunca na sua
  aba ativa, e essas abas fecham quando o turno termina (uma aba que você alterou ou
  para a qual mudou nesse meio-tempo fica). Todo caminho fica dentro da pasta do projeto,
  e as leituras de arquivo veem o seu texto não salvo.
- Um turno para depois de 40 requisições ao modelo, quando a mesma chamada de ferramenta falha três
  vezes, ou quando ele faz exatamente a mesma chamada cinco vezes (a partir da terceira ele é
  avisado de que já tem essa resposta), e diz isso; a sua próxima mensagem o deixa
  continuar.
- **Os segredos ficam na sua máquina.** Antes que qualquer coisa vá para o modelo, todo
  resultado de ferramenta (um arquivo que ele leu, a saída de um comando, resultados de pesquisa), o contexto
  do editor e os arquivos anexados são examinados, e os segredos neles são substituídos por
  `[REDACTED:<kind>]`: chaves e tokens conhecidos (nuvem, GitHub, GitLab, provedores
  de IA, Slack, Stripe, Google, JWTs), chaves privadas (blocos inteiros, e a
  parte de uma que um intervalo de linhas, a saída cortada de um comando longo ou um resultado de pesquisa mostra),
  senhas em
  URLs, valores atribuídos a nomes como `password`, `token` ou `api_key` em
  arquivos de configuração e `.env` (não marcadores como `${API_KEY}` ou
  `changeme`), as próprias chaves de API do Editora e os valores das suas variáveis
  de ambiente cujos nomes indicam segredo. O agente é avisado de que valores foram ocultados, e uma
  gravação que poria um marcador de volta em um arquivo é recusada, para que um segredo
  real nunca seja sobrescrito por ele. O que você mesmo digita é enviado como você
  digitou. As linhas de ferramentas no painel mostram o que o modelo viu.
- **Ele atravessa um mau momento do provedor.** Um limite de requisições, um servidor sobrecarregado
  ou com falha, ou uma conexão perdida é tentado de novo até mais três
  vezes, esperando 1, 2 e depois 4 segundos (ou o que o provedor pedir, no máximo
  30), mostrado como um pensamento; nunca depois que parte da resposta já foi mostrada. Quando
  o chat não cabe mais na janela de contexto do modelo, ele é compactado (veja
  abaixo) e o passo é enviado de novo; quando um único turno longo a enche sozinho, os
  resultados de ferramentas mais antigos desse turno também são descartados (os últimos ficam inteiros). Um turno
  que falha depois de as ferramentas dele terem rodado fica no chat, com uma nota do erro,
  para que o próximo prompt saiba o que ele alterou. Uma resposta cortada no limite de tamanho do modelo
  continua de onde parou (no máximo duas vezes), e uma que só pensou e não disse
  nada é solicitada uma vez a dar a sua resposta.
- O `AGENTS.md` e o `CLAUDE.md` do projeto são passados ao modelo como as
  instruções do projeto.
- O cabeçalho do painel mostra o que o chat já usou e custou, por exemplo
  *$0.0031 · 12k / 128k tokens*. O custo usa o valor do próprio provedor quando
  ele informa um (OpenRouter), senão o preço de tabela; um modelo sem preço conhecido
  mostra só os tokens.
- **Limite de custo por chat** (padrão $0.50; 0 para nenhum): quando um chat já o gastou,
  o agente para e avisa em vez de enviar o próximo prompt. Inicie um novo
  chat, ou aumente o limite.
- A lista de modelos no cabeçalho do painel troca o modelo pelo resto do
  chat. Uma configuração alterada em Configurações vale a partir do próximo chat.
- **Os chats são mantidos entre execuções.** Reabra um pela lista do histórico (**Agente:
  Retomar sessão**, ou `/history`) e os prompts, as respostas e as linhas de ferramentas dele voltam,
  e o modelo tem o chat inteiro de novo. Nada é executado de novo: uma chamada de
  ferramenta que foi interrompida (o Editora saiu ou travou enquanto ela rodava) aparece como falha,
  e o agente é avisado de que ela pode ou não ter tido efeito. Os 40 chats mais
  recentes são mantidos, na pasta `agent-chats` da
  [pasta de configuração](/docs/configuration#config-directory), legíveis só por você (no macOS e no Linux a
  pasta e cada arquivo são só seus desde o momento em que são criados). Um chat
  que você exclui continua excluído, mesmo quando o turno dele ainda estava rodando.
- **Os chats longos são compactados.** Quando uma requisição já usou três quartos da
  janela de contexto do modelo, o corpo dos resultados de ferramentas antigos é descartado (o agente
  lê de novo o que precisar) e, se isso não bastar, o agente resume
  os turnos mais antigos e continua a partir do resumo. Os dois últimos turnos sempre ficam
  inteiros. **/compact** faz isso na hora.
- A chave é guardada como as chaves das Ações de IA, conforme
  [Onde as chaves de API ficam](#where-api-keys-are-kept), e é recusada por
  `http` simples para qualquer destino que não seja esta máquina.

### Chats

A coluna **Chats** à esquerda do painel do Agente de IA lista os chats deste projeto,
do mais novo para o mais antigo, com quando cada um foi usado pela última vez e qual agente o executou; o
que está aberto é marcado. Clique em um (ou selecione-o e pressione Enter) para reabri-lo, com
a sua transcrição quando o agente a reproduz (o agente do Editora faz isso). Digite em
**Pesquisar chats** para filtrar por palavras nos títulos. Clique com o botão direito em um chat (ou pressione
F2 ou Delete) para **Renomear** ou **Excluir**; excluir um chat do agente do Editora
também exclui a cópia salva dele, então ele não pode ser reaberto. **Todos os chats…**, sob uma
lista vazia, abre o seletor sobre os chats de todos os projetos (**Agente: Retomar
sessão**).

A coluna aparece sozinha quando o painel é largo, como no
[layout do agente](#agent-layout); o botão do relógio no cabeçalho do painel (ou
**Agente: Mostrar ou ocultar a lista de chats**) a mostra ou oculta, e essa escolha então fica valendo.
Os 40 chats mais recentes são mantidos. A barra lateral de sessões da janela do
[ADE](/docs/ade) é a mesma lista: um chat acrescentado, renomeado ou excluído em
qualquer uma delas aparece nas duas.

**Agente: Próximo chat** e **Agente: Chat anterior** (`Ctrl+Shift+]` e
`Ctrl+Shift+[`, `Cmd` em um Mac; `Ctrl+Alt+Shift+]` e `[` no mapa de teclas Sublime
no Linux e no Windows, onde as teclas mais curtas dobram código) abrem o chat abaixo ou acima
na lista, esteja a coluna visível ou não. Um chat de worktree traz a janela dele
para a frente, e o próximo passo continua a partir dele.

### Chats em worktrees próprios

**Agente: Novo chat em worktree…** (também **Novo chat em worktree…** na coluna
Chats) inicia um chat que trabalha separado dos seus arquivos: ele pergunta o que o agente
deve fazer, cria um worktree do Git para ele ao lado do repositório
(`<repo>-agent-<task>`, em um novo ramo `agent/<task>` a partir do ramo em que você
está; quando um ramo com esse nome sobrou de um chat anterior, o próximo nome livre
é usado, `agent/<task>-2` e assim por diante), abre-o em uma janela própria no [layout do agente](#agent-layout) e
envia a tarefa ali como o primeiro prompt. Inicie quantos quiser; cada um roda
por conta própria enquanto você continua trabalhando, e nenhum toca nos arquivos dos outros nem nos
seus. Um projeto em que você confia tem os seus worktrees confiáveis junto com ele.

**Agente: Passar para um worktree…** faz o mesmo para um chat já em andamento,
quando ele se revela maior do que você pensava. Ele cria o worktree a partir do
ramo em que você está, com o nome do título do chat, move para lá as suas alterações não confirmadas
(arquivos novos também; eles saem desta pasta), e o mesmo chat continua na
janela do worktree, com todo o histórico. Esta janela inicia um novo chat. Isso
funciona para chats do agente do Editora, entre turnos, com todos os arquivos abertos salvos.

A coluna Chats da janela principal também lista esses chats, cada um com o seu ramo e
se o agente dele está **trabalhando** ou **esperando você** (uma pergunta que ele fez).
Clicar em um traz a janela dele para a frente (ou a abre, reabrindo o chat). O
menu de um chat de worktree acrescenta:

- **Mesclar em \<branch\>**: faz commit de tudo o que o chat alterou no worktree dele
  (com o título do chat como mensagem, com os seus hooks de commit rodando) e mescla
  o ramo dele no ramo em que você está, como **Git: Fundir no ramo atual…** faz, depois
  de perguntar a você. Não enquanto o agente dele ainda está trabalhando, nem enquanto houver arquivos não salvos
  na janela do worktree (o commit pega o que está em disco): salve-os
  antes.
- **Remover worktree…**: fecha a janela dele (perguntando sobre o trabalho não salvo) e
  remove o worktree, perguntando antes, como **Git: Gerenciar árvores de trabalho…** faz. O ramo
  fica.

Quando o agente de uma janela que você não está usando pergunta algo ou termina
o turno, o Editora publica uma notificação na área de trabalho com o nome da pasta da janela, para que
você possa deixar chats rodando e voltar quando um precisar de você. Desligue isso com
**Configurações → IA → Avisar-me quando um chat em outra janela precisar de mim**.

### Layout do agente

**Exibir: layout do agente** (em IA → Conversas, `Ctrl+Shift+H`, `Cmd+Shift+H` em um Mac)
dá a janela inteira ao chat do Agente de IA, para quando você delega uma tarefa em vez de
programá-la você mesmo. Nada reinicia: a mesma janela, os mesmos buffers, servidores de
linguagem e chat. A barra de ferramentas e as faixas das janelas de ferramentas se ocultam; a barra de menus,
as abas e a barra de status ficam, e a barra de status começa com a linha
do próprio chat: o modo, quão cheio está o contexto e o que ele já usou.

O chat é uma única coluna centralizada: o título no topo, a conversa e o
prompt com o modo e o modelo embaixo. Os passos que só olham (ler um
arquivo, uma pesquisa) se recolhem em uma linha discreta que você pode abrir. Uma alteração que o agente faz
aparece aberta, com as primeiras linhas alteradas e **Abrir o diff ao lado do chat**; ela
se fecha de novo quando o seu próximo prompt começa. **Agente: Mostrar cada passo** abre
todas as linhas discretas, saídas de ferramentas e pensamentos do chat, para quando você quer ver
exatamente o que o agente fez; execute-o de novo para deixar cada um como estava.

Ao lado da lista Chats, os links de **Espaço de trabalho** abrem as janelas Projeto, Commit, Terminal,
Resultados dos testes, Problemas e Depurar ao lado do chat, cada uma com o que
contém agora (os arquivos alterados, a última execução de testes, os problemas). Quando o agente
mostra um arquivo a você, ou você abre um a partir de uma linha de ferramenta ou de **Revisar**, o editor
vem para o lado do chat; o layout continua ligado. **Agente: Ir para o chat**
(`Ctrl+Shift+J`), o botão no topo do chat, ou um clique na linha do chat na barra
de status fecha o que está ao lado do chat e devolve a janela a ele.
Execute **Exibir: layout do agente** de novo para sair do layout. Cada janela se lembra dele
com o seu projeto; os modos Zen e Expert o encerram, e ele os encerra.

`Ctrl+Shift+N` ou `Ctrl+Shift+U` (`Ctrl+Alt+J` no keymap do IntelliJ IDEA)
inicia um novo chat e `Ctrl+Shift+.` mostra ou oculta a lista
Chats (`⇧⌘U` e `⇧⌘.` em um Mac). De um terminal, `editora --agent .` abre um projeto
desse jeito, e `--prompt "…"` e `--resume` enviam um primeiro prompt ou reabrem o
último chat do projeto (veja [Linha de comando](/docs/cli#flags)).

### Acrescentar código ao prompt

Três comandos põem código no prompt que você está escrevendo, sem enviá-lo, para que
você possa acrescentar a sua pergunta embaixo:

- **Agente: adicionar seleção ao prompt**: as linhas selecionadas, ou a linha do cursor,
  com o caminho do arquivo e os números de linha.
- **Adicionar conversa de revisão ao prompt do agente**: a [conversa de revisão](/docs/code-review)
  no cursor, os comentários dela e as linhas dela como estão agora.
- **Diff: adicionar alteração ao prompt do agente**: a alteração no cursor de um diff (mova-o
  com a alteração seguinte e a anterior do diff), como um hunk unificado.

Cada um abre o painel do Agente de IA e acrescenta um bloco depois do que você já
escreveu. Para que o agente corrija uma conversa na hora, use **Corrigir conversa de revisão
com o agente**.

### Revisar o que um agente alterou

Cada turno do Agente de IA (um prompt e a resposta dele) guarda os arquivos que gravou como
estavam antes da primeira gravação. As edições de um cliente [MCP](/docs/mcp) são guardadas do
mesmo jeito; elas não têm turnos, então contam como um único turno até passarem dois minutos
sem nenhuma edição. O Claude Code em um terminal também é acompanhado quando o plugin dele para o Editora
está instalado: antes de ele gravar um arquivo, o hook do plugin avisa o Editora,
que guarda o arquivo como estava, e cada turno do Claude Code vira um turno aqui. Quando um turno alterou arquivos, a barra de status diz quantos, e
um turno do Agente de IA termina com uma barra cujos **Revisar** e **Desfazer** fazem o que os dois
comandos abaixo fazem para aquele turno. Quando o Editora não guarda mais aquele turno (ele
guarda os últimos 20, menos para arquivos muito grandes), os botões da barra dele avisam isso.

- **No editor**, toda linha que um agente alterou e que você não revisou
  tem uma marca âmbar na margem, ao lado da barra do Git (uma cunha onde ele
  removeu linhas), e no minimapa. As marcas comparam o arquivo com o texto
  que você revisou por último, então continuam certas enquanto você digita. Clique em uma marca, ou use
  **Agente: Ver alteração** (`agent.peekChange`), para um cartão que mostra o que a
  alteração substituiu, com **Manter** (a marca some, o texto fica) e **Desfazer**
  (as linhas antigas voltam como uma única edição, que Editar → Desfazer reverte).
  **Agente: Próxima alteração** e **Agente: Alteração anterior** se movem entre elas;
  **Agente: Manter alteração**, **Agente: Desfazer alteração**, **Agente: Manter todas as alterações do
  arquivo** e **Agente: Desfazer todas as alterações do arquivo** agem no cursor ou no
  arquivo inteiro. As suas próprias edições dentro de uma alteração do agente contam como parte dela até
  você mantê-la. Pressionados logo depois de você digitar, antes de as marcas se atualizarem, Manter
  e Desfazer não fazem nada e pedem que você tente de novo em instantes; em um
  arquivo estreitado, Desfazer uma alteração que vai além da região pede que você a amplie
  antes. Para um arquivo que o agente criou, Desfazer todas mostra o arquivo na
  árvore do Projeto, para você usar Excluir ali. As marcas duram até você manter as
  alterações ou fechar o Editora, e alcançam os últimos 20 turnos.
- Fora do editor, um arquivo com alterações do agente a revisar tem um ponto âmbar na
  aba e um marcador âmbar na árvore do Projeto, aberto ou não, e a barra de
  status conta os arquivos (*2 arquivos com alterações do agente para revisar*). Clique na
  contagem, ou use **Agente: Revisar a próxima alteração** (`agent.reviewNext`), para ir até
  a próxima alteração: no arquivo ativo, ou a primeira do próximo arquivo. A
  barra de resumo de um turno tem **Manter tudo**, que mantém todas as alterações que o turno fez,
  e **Salvar tudo**, que salva os arquivos abertos que o turno deixou sem salvar (um arquivo
  que um agente gravou enquanto ele estava fechado já está em disco). Você também pode pedir ao
  agente do Editora que salve: a ferramenta **save_file** dele salva os arquivos que você nomear, como
  uma edição (o modo Perguntar pergunta antes, o modo Plano não salva).
- **Agente: revisar alterações** abre o último turno que alterou arquivos como uma única
  aba de revisão: cada arquivo antes do turno, comparado com o arquivo agora. O lado direito
  é o seu arquivo, então você pode desfazer uma única alteração a partir da esquerda, como em qualquer
  diff do seu arquivo.
- **Reverter turno**, acima dessa revisão (ou **Agente: reverter turno**), devolve todo
  arquivo que o turno alterou ao estado de antes do turno, depois de perguntar. Cada arquivo
  recebe uma edição que pode ser desfeita, e nada é salvo. Um arquivo que o turno criou fica
  para você excluir. A barra de status conta os arquivos restaurados, sem contar os
  somente leitura, os que já estavam como antes ou os excluídos. Reverter um turno mais antigo
  desfaz também o que os turnos posteriores alteraram nos mesmos arquivos; a pergunta
  nomeia esses turnos.
- **Agente: revisar alterações desde a última revisão** mostra só o que os agentes alteraram
  depois que você abriu uma dessas revisões pela última vez. Cada arquivo aparece como você o viu
  então, comparado com o arquivo agora. Um arquivo que você nunca revisou aparece a partir de antes da
  primeira gravação do agente, e um arquivo sem nada novo desde então fica de fora. Toda
  revisão de alterações de agentes que você abre conta como ter visto os arquivos dela.
- **A seleção de escopo** fica no topo dessas revisões: **Último turno**, **Desde a
  revisão**, **Não confirmadas** e **Ramo**. Escolha uma e a revisão dela abre no
  lugar daquela em que você está, para que a revisão ao lado do chat acompanhe o que você
  quer ver. **Não confirmadas** é toda alteração desde o último commit, com os arquivos novos
  incluídos. **Ramo** é o que este ramo altera desde que saiu do ramo
  padrão (o do origin, senão main, master, trunk ou develop), com as alterações não confirmadas
  incluídas, como a pull request dele mostraria. **Agente: revisar alterações não
  confirmadas** e **Agente: revisar alterações do ramo** abrem essas duas pela
  paleta de comandos.

Os últimos 20 turnos são mantidos enquanto a janela está aberta, guardando juntos no máximo
cerca de 64 MB de texto de arquivos; além disso, os turnos mais antigos saem primeiro, e um turno
que saiu não pode mais ser revisado nem revertido. Uma gravação que foi recusada ao agente,
ou que falhou, não faz parte do turno dele. Com mais de um turno guardado, os dois
comandos perguntam antes qual turno, com o mais novo no topo.

Antes que um turno altere pela primeira vez um arquivo que está aberto, o [Histórico local](/docs/local-history)
guarda o arquivo como estava, com o nome do turno (por exemplo *Antes de Turno 3 ·
Claude Code*), para que o turno tenha um ponto de restauração também depois que a janela fecha. Um
arquivo gravado enquanto não estava aberto já recebe uma entrada *Antes de uma edição do agente de IA*.

Comandos: `tool.agent` (a janela de ferramentas), `agent.addSelection`, `agent.copyLastAnswer`, `agent.reviewNext`, `agent.peekChange`, `agent.keepChange`, `agent.undoChange`, `agent.nextChange`, `agent.previousChange`, `agent.keepFile`, `agent.undoFile`, `agent.fixProblemAtCaret`, `agent.permission.allow`, `agent.permission.allowAlways`, `agent.permission.reject`, `agent.reviewChanges`, `agent.reviewSinceLastReview`, `agent.reviewUncommitted`, `agent.reviewBranch`, `agent.revertTurn`, `agent.newSession`,
`agent.resumeSession`, `agent.selectClient`, `agent.selectMode`,
`agent.selectModel`, `agent.stop`. A IA fica atrás de uma chave geral **Ativar IA**
(desligada por padrão) em **Configurações → IA**.

![A aba Agente MCP: alterações (2 arquivos): um botão Reverter turno, os dois arquivos alterados, cada um com uma caixa de seleção, e 0 de 2 vistos, e um diff lado a lado do primeiro arquivo, antes do agente à esquerda e a árvore de trabalho à direita](/screenshots/docs/agent-review-changes.png "Tudo o que um agente alterou em um turno, arquivo por arquivo.")

## Provedores

Escolha um provedor nas Configurações:

- **API da Anthropic**: a chave de API vem da variável de ambiente `ANTHROPIC_API_KEY`
  ou de um valor definido nas Configurações; os modelos são configuráveis.
- **Local (compatível com OpenAI)**: aponta todos os recursos de IA para o **LM Studio**,
  o **Ollama** ou qualquer servidor compatível com OpenAI. Ele tem endpoint, modelo de
  ações e modelo em linha próprios, e uma chave opcional para um servidor que peça uma.
- **LM Studio / Bionic**: um provedor local separado, com endpoint, modelo de ações,
  modelo em linha e token opcional próprios. Ele também pode fornecer o modelo
  para a predefinição do agente ACP **OpenCode** sem escrever arquivos de configuração do OpenCode.
  Para a predefinição, instale a CLI do OpenCode, selecione **LM Studio / Bionic** na
  página Ações de IA e preencha o modelo dele (a predefinição precisa de um; as próprias Ações de IA
  não precisam estar ativadas). Uma mudança de modelo, endpoint ou token vale
  a partir da próxima sessão do agente.
- **Agente do Editora**: as Ações de IA usam o provedor, o endpoint, o modelo e a chave do
  [agente do Editora](#editora-agent), para que uma única chave DeepSeek ou OpenRouter sirva
  aos dois. Os campos da página Ações de IA mostram esses valores, mas não podem alterá-los;
  altere-os no cartão do agente do Editora. O preenchimento em linha usa o mesmo
  modelo.
- **Codex**: usa o adaptador `codex-acp` instalado pelo usuário e uma sessão do Codex
  já existente para todas as ações de IA. Instale os dois com
  `npm install -g @agentclientprotocol/codex-acp @openai/codex` e depois entre na conta
  com `codex login`. O `codex` simples inicia um programa de terminal e não pode ser usado
  aqui. Essas ações usam
  sessões separadas, só de texto, e deixam o seu chat do Agente intacto. O Codex tem um
  campo **Modelo** próprio (em branco usa o padrão do Codex). O preenchimento em linha fica
  indisponível com esse provedor, e ele não recebe chave de API nem endpoint.
- **Claude Code CLI**: toda ação de IA passa pelo programa oficial `claude`,
  conectado com `claude auth login`, então usa o seu plano Claude Pro, Max,
  Team ou Enterprise em vez de uma chave de API. É o mesmo programa que o cliente
  **Claude Code CLI** do Agente de IA usa: defina o caminho dele uma vez, em
  **Configurações → Agente de IA → Claude Code CLI** (em branco encontra o `claude` no seu
  `PATH` ou em `~/.local/bin`). Cada ação inicia o `claude` uma vez, em uma pasta
  temporária vazia, com todas as ferramentas e servidores MCP dele desligados: ele
  só responde, e o Editora aplica o texto. Ele roda no modo seguro do Claude Code,
  para que a sua própria configuração fique de fora: nenhum arquivo `CLAUDE.md` nem memória automática
  vai com o prompt, e os seus hooks, plugins instalados e as skills deles,
  comandos personalizados, agentes e estilos de saída não são carregados. O seu login e
  o modelo funcionam normalmente; as configurações que a sua organização gerencia (configurações de política)
  continuam valendo. Um `claude` antigo demais para ter o modo seguro (`claude --help` lista
  `--safe-mode`) carrega a sua configuração como faria em um terminal. Cancelar ou um
  tempo esgotado encerra o `claude` e todo programa que ele iniciou. **Modelo** é opcional (`haiku`,
  `sonnet`, `opus` ou o id completo de um modelo; em branco usa o padrão da CLI). **Testar
  conexão** verifica que o `claude` é encontrado e está conectado sem gastar
  nada, e que o modelo está em branco, é um dos aliases da CLI ou o nome completo
  de um modelo: um alias escrito errado como `sonet` aparece em vermelho, em vez de um indicador
  verde cujas ações falhariam todas. Com o Codex ou a CLI do Claude Code
  selecionados, a página Ações de IA mostra a nota própria desse provedor sob
  **Provedor** e oculta as linhas de endpoint, chave de API e modelo em linha, e as entradas
  **Definir endpoint**, **Definir a chave de API** e **Definir modelo de preenchimento** do menu IA ficam
  acinzentadas. O preenchimento em linha fica indisponível com esse provedor, e ele não recebe
  chave de API nem endpoint.

Quando as Ações de IA estão ativadas e conectadas, o menu de clique direito do editor tem um
submenu **Ações de IA** com todas as ações que funcionam sobre a seleção ou o
cursor (Explicar, Revisar, Corrigir, Explicar erro, Sugerir nome, Reescrever e as outras
edições). Os buffers gerados `explanation.md`, `review.md` e `error.md` mostram o
provedor e o modelo da resposta quando o servidor os informa. Uma requisição que falha,
ou termina antes de chegar qualquer texto, fecha a aba de resultado vazia que abriu (Explicar,
Revisar, Explicar erro, o passeio pela revisão e Gerar testes); a barra de
status diz por quê.

Cada provedor tem a sua **própria** chave, endpoint e modelos guardados: os campos das
Configurações mostram só os do provedor selecionado, então trocar de provedor nunca envia
a chave de um provedor ao servidor de outro. O recurso a `ANTHROPIC_API_KEY` vale só para o provedor
Anthropic. E o Editora não anexa uma chave a um endpoint `http://` simples em outra
máquina: ele recusa antes de se conectar e pede que você use `https` ou um endereço
de loopback, para que a sua chave nunca atravesse a rede às claras. O http simples em
`127.0.0.1` (o caminho habitual da inferência local) não é afetado.

### Onde as chaves de API ficam

Uma chave digitada nas Configurações, para qualquer provedor, é guardada no **chaveiro
do sistema**: o Keychain do macOS, o Gerenciador de Credenciais do Windows ou o Secret
Service no Linux (GNOME Keyring ou KWallet, via libsecret). Uma chave encontrada em
`settings.json` enquanto há um chaveiro disponível passa para o chaveiro na inicialização;
ela só sai do arquivo depois que o chaveiro a guardou e devolveu o
mesmo texto. A nota sob **Chave de API** na página Ações de IA
diz onde as chaves estão.

Onde nenhum chaveiro responde (o libsecret não está instalado, ou nenhum Secret Service
roda, como em uma máquina sem interface gráfica ou em uma sessão SSH), as chaves são salvas em um
arquivo criptografado próprio, `keys/secrets.enc` na sua
[pasta de configuração](/docs/configuration) (`~/.editora/keys/secrets.enc`), nunca em
`settings.json`. Ele é criptografado com AES-256-GCM sob uma chave aleatória que o Editora
gera ao lado dele, `keys/secrets.key`; onde o sistema de arquivos tem permissões,
a pasta e os dois arquivos são legíveis só por você. A nota diz isso. O mesmo
acontece quando o chaveiro que guarda as suas chaves não responde em uma inicialização (uma
chave digitada nessa sessão vai para o arquivo, e passa para o chaveiro quando ele
volta a responder) e quando o chaveiro recusa uma chave.

Uma chave que uma versão mais antiga do Editora deixou em `settings.json`, ou em um backup
dele, é movida para o chaveiro ou para o arquivo criptografado na próxima inicialização e
apagada do arquivo. Se `secrets.enc` não puder ser descriptografado, a nota avisa e o
Editora o lê como se não tivesse chaves; salvar uma chave então põe o arquivo antigo de lado
em vez de sobrescrevê-lo. O arquivo protege as chaves de quem copia as suas
configurações, não de alguém que consegue ler toda a sua pasta de configuração como você. Em uma
máquina compartilhada sem chaveiro, você pode deixar o campo da Anthropic vazio e
definir `ANTHROPIC_API_KEY` no seu ambiente.

As chaves de API de IA nunca são exportadas, e a [Sincronização de configurações](/docs/settings-sync) nunca
as leva, onde quer que estejam guardadas. **Restaurar padrões** mantém as suas chaves; veja
[Exportar e redefinir](/docs/configuration#export-and-reset).

## O que sai da sua máquina

As Ações de IA enviam o seguinte ao provedor que você selecionou: a API da Anthropic,
o endpoint que você configurou para um provedor local ou LM Studio, o adaptador
`codex-acp` rodando na sua máquina para o Codex, ou o programa `claude`
na sua máquina (e, a partir dele, a Anthropic) para a CLI do Claude Code. Os clientes
externos do Agente de IA, a CLI do Claude Code entre eles, enviam o que você e as ferramentas deles
lhes dão ao seu próprio serviço.

- **Gerar mensagem de commit** envia o diff preparado (`git diff --cached`).
- **Explicar** envia o texto selecionado e o nome da linguagem do arquivo.
- **Reescrever** envia o texto selecionado, o nome da linguagem e a sua instrução.
- **Corrigir**, **Simplificar**, **Adicionar tipos**, **Converter**, **Adicionar documentação**, **Gerar
  testes** e **Revisar** enviam o texto selecionado e o nome da linguagem. Corrigir também
  envia as mensagens do servidor de linguagem para essas linhas, e Gerar testes o
  nome do arquivo.
- **Explicar erro** envia a mensagem do problema e até 12 linhas de cada
  lado dele, ou o texto selecionado quando não há problema sob o cursor.
- **Sugerir nome** envia o nome sob o cursor e até 25 linhas de cada
  lado dele.
- **Regex a partir de descrição** e **Comando de shell a partir de descrição** enviam o que
  você digitou (e, para o comando, o shell habitual da sua plataforma).
- **Escrever descrição da pull request** envia os assuntos dos commits do ramo e
  o diff já confirmado dele em relação ao ramo base (`git diff base...HEAD`).
- **Explicar com IA** em um cartão do [Mapa do projeto](/docs/project-map-code#explain-with-ai)
  envia o código que o cartão mostra; **Explicar a pasta com IA** envia a
  listagem da pasta (até 200 nomes, sem os ocultos) e os primeiros 16 KB
  do README de texto dela (`README`, `README.md`, `.txt`, `.rst`, `.adoc`…; um
  arquivo binário com um nome desses não é enviado).
- **Passeio pela revisão com ações de IA** envia o diff de cada arquivo revisado, até
  80.000 caracteres no total.
- Um diff preparado, ou uma seleção enviada a Explicar, com mais de 120.000 caracteres
  é cortado nesse tamanho. Reescrever não envia de forma alguma uma seleção acima desse
  tamanho.
- **Os segredos são ocultados** nas ações que só leem: a mensagem de commit, a
  descrição da pull request, Explicar, Revisar, Explicar erro, o passeio pela
  revisão e o Explicar do Mapa. Antes de serem enviados, chaves, tokens,
  senhas em URLs, valores atribuídos a nomes como `password` ou `api_key`,
  a chave de API do provedor selecionado e os valores das suas variáveis de ambiente
  com nome de segredo viram `[REDACTED:<kind>]`, como no
  [agente do Editora](#editora-agent). As ações que substituem o seu texto (Reescrever,
  Corrigir, Simplificar e as outras) e Gerar testes enviam a seleção como ela está,
  já que a resposta delas é escrita de volta.
- O **preenchimento em linha** envia o nome da linguagem e o texto em volta do cursor,
  até 4.000 caracteres antes dele e 1.000 depois, uma vez por pausa na digitação. Ele
  só pergunta quando o cursor está no fim de uma linha.

O **Agente de IA** recebe o seu prompt. Com **Incluir contexto do editor nos prompts**
ligado (o padrão; `view.toggleAgentContext`), cada prompt também leva no início
o caminho do arquivo ativo, a linha do cursor e os primeiros 200 caracteres de qualquer
seleção. Qualquer outra coisa que o agente leia, ele mesmo solicita, dentro dos limites
listados em [Agente de IA](#ai-agent).

O **agente do Editora** envia a conversa dele ao provedor do seu cartão: os seus
prompts, as respostas dele, o `AGENTS.md` e o `CLAUDE.md` do projeto, com cada
prompt a descrição do editor acima (caminhos, a linha e o símbolo do cursor, até
4.000 caracteres de seleção e o frame do depurador pausado), e o resultado
de cada ferramenta que ele chama: as partes dos arquivos do projeto, outlines, resultados de pesquisa,
diagnósticos e status do Git que ele pediu, até 20.000 caracteres cada.

O texto de um [arquivo criptografado](/docs/encrypted-files#what-editora-keeps-out-of-an-encrypted-file) aberto
nunca é enviado: as ações de IA o recusam, e o contexto do editor do agente deixa a
seleção dele de fora.

## Relacionado

Para uma janela construída em torno de sessões de agente e não de arquivos, com um worktree,
um diff e um terminal por chat, veja o [ADE](/docs/ade).

Para deixar um agente externo conduzir o Editora (em vez de o Editora chamar um
modelo), veja o [Servidor MCP](/docs/mcp).

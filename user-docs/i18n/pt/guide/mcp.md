---
title: Servidor MCP
description: "Deixe um agente LLM observar o estado do editor e executar comandos por meio de um servidor Model Context Protocol embutido."
source: e6aa0442acfb
---

O Editora pode rodar um pequeno servidor [Model Context Protocol](https://modelcontextprotocol.io)
dentro do editor, para que um agente LLM (o Claude Code, por exemplo) veja no que
você está trabalhando e aja por meio dos próprios comandos do Editora. Ele vem **desligado por padrão**
e protegido por uma caixa de diálogo com um aviso de segurança; ative-o em **Configurações → Servidor MCP**.

As sessões do [ADE](/docs/ade) recebem as ferramentas do Editora sem essa configuração. Com
ela desligada, o servidor continua rodando para elas, mas só elas podem chamá-lo: o agente de
cada sessão tem uma chave própria, e as chamadas dele ficam na sua própria pasta. Os clientes MCP
que você mesmo conecta são recusados até você ligar a configuração. **Configurações → Agente
de IA → Dar ao agente as ferramentas do Editora** desliga as ferramentas das sessões.

## O que ele expõe

Um servidor HTTP/JSON-RPC **só de loopback** com **autenticação por bearer token** expõe
estas ferramentas, em quatro grupos:

| Grupo | Ferramentas |
| --- | --- |
| **Leitura** | `list_open_files`, `list_tabs`, `read_buffer`, `get_selection`, `get_diagnostics`, `document_symbols`, `lsp_definition`, `lsp_references`, `lsp_hover`, `workspace_symbols`, `local_history`, `test_results`, `debug_state`, `spring_beans`, `spring_mappings`, `spring_live`, `git_status`, `todo_scan`, `find_in_files`, `list_commands` |
| **Escrita** | `edit_buffer` (edições str-replace que podem ser desfeitas), `propose_edit` (a mesma edição, mostrada antes a você para aceitar ou rejeitar), `save_buffer` |
| **Ações** | `open_file`, `execute_command`, [`debug_test`, `debug_step`, `evaluate`, `debug_stop`, `breakpoints`](#debugging) |
| **Revisão** | `list_review_comments`, `add_review_comment`, `reply_to_review_comment`, `resolve_review_comment` |

Um chat que o ADE executa também recebe `start_session`, `send_to_session` e
`list_sessions`, para iniciar e alcançar as suas [sessões paralelas](/docs/ade#side-sessions),
e `terminal_read`, que lê o [painel Terminal](/docs/ade#terminal) da
sua pasta: os nomes das abas e as últimas linhas (no máximo 400) da aba ativa
ou de uma indicada pelo nome, com os segredos ocultos. Ela só lê; nenhuma ferramenta digita no seu
terminal. Elas ficam ligadas a esse chat por um token no ambiente do relay MCP dele,
então os clientes MCP que você mesmo conecta nunca as veem.

Assim, um agente pode observar o estado ao vivo, fazer **edições que podem ser desfeitas** e conduzir o editor
pelo mesmo registro de comandos que a paleta usa. Ele roda no servidor HTTP embutido do
JDK, então não há nenhuma dependência nova.

Cada ferramenta diz se apenas lê (`readOnlyHint`), e as que mudam
algo dizem se a mudança pode ser perdida (`destructiveHint`): `save_buffer`
grava um arquivo e `execute_command` pode executar qualquer coisa, enquanto `edit_buffer` pode ser
desfeito e fica no buffer. Um agente pode usar isso para decidir o que perguntar a
você antes de chamar uma ferramenta.

### Recursos

Além das ferramentas, o servidor oferece **recursos**, que um agente pode listar, ler
e observar:

| Recurso | O que ele lê |
| --- | --- |
| `file:///…` | O texto ao vivo de cada arquivo aberto na janela, com as alterações não salvas |
| `editora://diagnostics` | Os diagnósticos do servidor de linguagem de cada arquivo aberto, por caminho (JSON) |
| `editora://reviews` | As [conversas de revisão](/docs/code-review) abertas do repositório da janela (JSON) |
| `editora://git/status` | O status do Git da janela: ramo, upstream, à frente/atrás, arquivos alterados (JSON) |

Só os arquivos abertos são recursos: um arquivo que não está aberto no Editora não pode ser lido
dessa forma. Um agente que observa recursos é avisado quando você abre ou fecha um arquivo
e quando um arquivo observado, os diagnósticos ou o status do Git mudam. O Editora verifica
uma vez por segundo, e só enquanto algum agente está escutando.

### Versões do protocolo

O servidor fala a revisão atual do MCP, **2026-07-28**, e as anteriores,
de **2024-11-05** a **2025-11-25**. Um agente em uma revisão mais antiga começa
com `initialize` e recebe a revisão que pediu; um na revisão
atual pergunta com `server/discover`. O Claude Code encontra a certa sozinho.

### Editar e salvar

`edit_buffer` substitui `old_text` por `new_text` em um buffer aberto, pelo
histórico de desfazer do editor. Nada é gravado em disco até `save_buffer`.

- `old_text` precisa ser o texto exato a substituir e precisa aparecer uma única vez no
  buffer, a menos que `replace_all` seja `true`.
- Para substituir o texto inteiro do buffer, o agente passa
  `replace_whole_buffer: true` e nenhum `old_text`. Uma edição com um
  `old_text` ausente ou vazio é rejeitada, nunca ampliada para o buffer inteiro. Uma substituição do
  buffer inteiro também é recusada quando o buffer mudou desde a última vez que o agente o leu
  com `read_buffer`; ele lê o buffer de novo e tenta outra vez.

### Edições propostas

`propose_edit` recebe os argumentos de `edit_buffer` e um `reason` opcional, e
mostra a edição a você antes que ela seja aplicada: uma aba **Proposta** com um diff do
buffer agora e depois, o motivo do agente, **Rejeitar** e **Aceitar**. O agente
espera a sua resposta por até 4 minutos.

- **Aceitar** aplica a edição como um único passo que pode ser desfeito. Nada é salvo.
- **Editar** mostra o texto proposto em um editor no lugar do diff, para que você possa
  alterá-lo antes (**Mostrar diff** volta; o diff continua mostrando a proposta
  do agente, e uma nota diz que o seu texto é o que Aceitar aplica). O agente é
  informado com `accepted_with_changes`, com o texto como você o aceitou.
- **Rejeitar** envia ao agente o que você digitou no campo ao lado, se
  houver algo, para que ele tente outra coisa. Fechar a aba também rejeita.
- Sem resposta em 4 minutos, a aba fecha e nada muda; o agente é
  informado de que o tempo acabou. Uma proposta da conexão de IDE do Claude Code espera até
  30 minutos, já que o Claude Code espera do lado dele enquanto o seu prompt estiver
  aberto; Editar também funciona ali, e o Claude Code grava o texto que você aceitou.
- Um agente cujo cliente MCP suporta **tasks** (MCP 2025-11-25, ou a
  extensão de tasks da 2026-07-28) recebe uma resposta na hora, uma task, e pede
  a sua decisão depois; uma proposta assim espera até 30 minutos, já que nenhuma
  requisição fica aberta enquanto isso. Se o agente cancelar a task, a aba
  fecha e nada muda. Um cliente sem tasks espera como descrito acima, e
  cancelar a chamada dele (`notifications/cancelled`) fecha a aba do mesmo jeito.
- Depois que você clica em Aceitar, a edição é aplicada e o agente é avisado:
  um cancelamento que chegue depois disso é recusado.
- Fechar a janela rejeita as propostas abertas nela, e o agente é avisado de que a
  janela foi fechada.
- Se você digitar no arquivo enquanto a proposta está aberta, Aceitar não aplica nada
  e o agente é orientado a ler o arquivo de novo: a sua digitação nunca é
  sobrescrita.

Toda edição de um agente é proposta assim, a menos que você desligue **Configurações → Servidor
MCP → Perguntar antes de aplicar as alterações de um agente** (ou execute **MCP: perguntar antes de
aplicar alterações de agentes** pela paleta): `edit_buffer` também espera a sua resposta,
e uma rejeição volta ao agente como um erro com o seu motivo. Essa opção
vem ligada por padrão, e a atualização que a tornou padrão também a ligou em uma
instalação existente; desligada, `edit_buffer` aplica na hora.

![Uma aba Proposta: Shelf.java: o Claude Code propõe esta alteração em Shelf.java porque cada subtotal deveria ser arredondado para centavos, um campo Por que não para um motivo enviado com Rejeitar, os botões Editar, Rejeitar e Aceitar, e um diff lado a lado da única linha alterada](/screenshots/docs/mcp-proposed-edit.png "A edição proposta por um agente, esperando Aceitar ou Rejeitar.")

### Comandos que um agente executa

Antes que `execute_command` execute um comando, o Editora pergunta: *Executar "Git: Push" para
o Claude Code?*, com o id do comando. Um comando pode executar programas, alterar arquivos
e fazer push, então **Não executar** é o botão padrão.

- **Executar** o executa só desta vez; o próximo comando do agente é perguntado de novo.
- **Permitir sempre** o executa e lembra desse comando: a partir daí um agente o executa
  sem perguntar. **MCP: esquecer os comandos de agentes sempre permitidos**
  volta a perguntar sobre todos eles.
- **Não executar**, fechar a pergunta ou não responder em 4 minutos não executa nada,
  e o agente recebe um erro que diz isso.

Para executar os comandos de agentes sem perguntar, desligue **Configurações → Servidor MCP → Perguntar
antes de executar os comandos de um agente** (ou execute **MCP: perguntar antes de executar comandos
de agentes**).

`save_buffer` espera a gravação. O resultado dele é `saved` só quando o arquivo está
em disco, e um erro quando a gravação foi recusada, falhou ou ainda está pendente.
`execute_command` informa apenas que um comando rodou, então um agente que precisa
saber que uma gravação chegou ao disco usa `save_buffer` em vez de executar `file.save`.

`save_buffer` nunca é perguntado, mesmo com **Perguntar antes de aplicar as alterações de um
agente** ligado. Essa opção protege as mudanças no texto de um buffer; salvar não muda nenhum
texto, grava o que o buffer já contém: a sua digitação e as edições
já aplicadas. Então um agente pode salvar qualquer buffer aberto que tenha um arquivo,
inclusive texto que você digitou e ainda não salvou. Ele não pode salvar um buffer
sem título (isso exige Salvar como no editor) nem um arquivo em que não pode gravar (veja
[Quais arquivos um agente alcança](#which-files-an-agent-can-reach)). É o salvamento
normal do editor, e o [Histórico local](/docs/local-history),
quando ligado, o registra como registra os seus.

### Inteligência de código e Histórico local

Estas ferramentas de leitura respondem como o editor responderia, para um arquivo aberto na janela:

- `lsp_definition`, `lsp_references` e `lsp_hover` recebem uma `line` e uma
  `column` a partir de 1 em um arquivo aberto (o ativo quando `path` é omitido) e consultam
  o servidor de linguagem dele. Um lugar em uma biblioteca tem um URI como `jdt://` como
  caminho.
- `workspace_symbols` encontra os símbolos do projeto por parte do nome,
  pelo servidor de linguagem do arquivo ativo.
- `spring_beans`, `spring_mappings` e `spring_live` respondem a partir do
  servidor de linguagem do [Spring Boot](/docs/spring-boot#for-agents-spring_beans-spring_mappings-spring_live):
  os beans do projeto e como estão ligados, os seus mapeamentos de
  requisição e os dados ao vivo da aplicação em execução.
- `local_history` lista as revisões do Histórico local de um arquivo aberto, da mais nova para a mais antiga
  (hora, motivo, rótulo, tamanho), ou devolve o texto de uma revisão com
  `revision` (0 é a mais nova).

Um arquivo que nenhum servidor de linguagem atende, um arquivo que não está aberto e um arquivo
criptografado são recusados com o motivo.

Outras duas leem o que uma janela mostra, sem executar nada:

- `test_results` dá a última execução de testes da janela Resultados dos testes: se
  ela ainda está rodando, o código de saída e as contagens, e cada teste que não passou,
  com a mensagem, o stack trace (até 4.000 caracteres) e o arquivo e a linha.
  `include_passed` lista também os testes que passaram.
- `debug_state` dá a sessão de depuração em foco: o estado dela (`SUSPENDED` enquanto
  pausada), a pilha de chamadas, o frame selecionado e as variáveis até onde você
  as expandiu na janela Depurar. Para deixar um agente ver dentro de uma
  variável, expanda-a ali.

### Depuração

Um agente também pode executar um teste sob o depurador por conta própria, com as mesmas
ferramentas e respostas do [agente do Editora](/docs/ai):

- `debug_test` executa o teste na `line` do arquivo em `path` (ou a classe inteira dele,
  com `whole_class`) com os `breakpoints` que indicar (pares `path:line` absolutos,
  separados por vírgulas), e responde onde ele parou: a pilha de chamadas e as
  variáveis do frame pausado. Ele espera até `timeout` segundos (180 por padrão)
  por uma parada ou pelo fim.
- `debug_step` faz o programa pausado seguir em frente (`continue`, `over`, `into`,
  `out`) e responde onde ele para em seguida; `evaluate` avalia uma expressão no
  frame pausado; `debug_stop` encerra a sessão.
- `breakpoints` lista (`action: list`), define ou remove (`set`, `remove`, com `at`
  como um `path:line` absoluto) pontos de interrupção de linha. Eles são os seus
  próprios pontos de interrupção: o editor os mostra.

Em uma pasta que uma janela de IDE tem aberta, a execução é dessa janela: ela aparece na
janela Depurar dela. Em uma pasta em que só uma sessão do [ADE](/docs/ade#the-agent-debugs-a-test)
trabalha, o próprio depurador da pasta a executa, para testes Java (Maven, Gradle),
Python e Node. `debug_test`, `debug_step`, `evaluate` e `debug_stop` são marcadas
como ferramentas que executam código, então o seu agente pergunta a você antes delas,
como faz antes de qualquer ferramenta desse tipo.

### Comentários de revisão

Um agente pode participar da [revisão de código](/docs/code-review) em qualquer arquivo de um
repositório Git, sem que você precise abrir nada antes (veja
[Quais arquivos um agente alcança](#which-files-an-agent-can-reach)):

- `list_review_comments` lista as conversas (de um arquivo, com `path`; do
  repositório em `root`, veja abaixo), cada uma
  com as suas linhas onde estão agora, o seu estado e os seus comentários.
- `add_review_comment` inicia uma conversa sobre linhas de um arquivo, com uma
  `suggestion` opcional e, para um achado, uma `severity` (`blocker`, `important`,
  `minor`, `nit`) e uma `category`. Ela aparece depois dessas linhas no editor,
  como qualquer comentário de revisão, marcada como do agente.
- `reply_to_review_comment` responde a uma conversa.
- `resolve_review_comment` resolve uma conversa aberta, com uma nota dizendo o que
  foi feito; a nota é guardada, com o nome do agente.

Um achado que você descartou em certas linhas não é acrescentado ali de novo:
`add_review_comment` o recusa e passa ao agente o seu motivo.

Essas ferramentas não alteram nenhum arquivo: elas gravam apenas as conversas de revisão. Um comentário só vai
para um arquivo que o agente pode abrir (veja abaixo), e o arquivo é aberto em uma janela
antes de o comentário ser gravado, para que você o veja. Nada chega ao GitHub.

### Prompts

O servidor também oferece **prompts**, que o Claude Code mostra como comandos de barra
(`/mcp__editora__<name>`). Cada um é escrito a partir do que a janela tem naquele
momento:

| Prompt | O que ele pede ao agente |
| --- | --- |
| `review_changes` | Revisar as alterações do repositório ainda sem commit (os arquivos alterados são listados; o agente lê o diff com `git`) e registrar cada achado com `add_review_comment`. Opcionais: `focus`, por exemplo `security`, e `root`: o repositório a revisar. |
| `fix_open_comments` | Fazer o que cada comentário de revisão aberto pede e resolvê-lo com uma nota, ou responder quando discordar. Opcionais: `path`: os comentários de um arquivo; `root`: os do repositório. |
| `explain_selection` | Explicar o código selecionado no editor, ou a linha do cursor. |

### Quais arquivos um agente alcança

Uma ferramenta que nomeia um arquivo age na janela a que ele se refere: a janela que mostra
o arquivo, senão a janela cuja pasta de projeto o contém. Assim, um agente alcança
os arquivos de todas as janelas, seja qual for a janela que iniciou o servidor ou que tem o foco, e
`list_open_files` lista os arquivos abertos de todas as janelas. Uma ferramenta que não nomeia nenhum
arquivo age na janela a que o servidor MCP pertence (a primeira que o
ligou): `find_in_files` e `todo_scan` pesquisam no projeto dessa janela, junto
com o texto não salvo dos seus buffers abertos, e `todo_scan` dá o arquivo, a
linha e a coluna de cada marcador. O agente de uma sessão do ADE pode passar `added_by_session` a
`todo_scan` para obter só os comentários TODO, FIXME, XXX, HACK e NOTE e os testes ignorados
que as próprias alterações dele adicionaram, como a etapa **Deixados para trás** da sessão os lista.
Ele também pode chamar `coverage_of_changes` para obter as linhas que a sua alteração adicionou e que,
segundo o relatório de cobertura da pasta, nenhum teste executou, como o painel Executar as lista em
[Alterações não testadas](/docs/ade#untested-changes), com a idade do relatório e
cada arquivo alterado desde então marcado como desatualizado; sem relatório, ele diz qual comando
escreveria um. `get_selection` é a exceção: ele lê a janela em que você
esteve por último, onde selecionou o texto.

Um agente que trabalha em outro checkout ou worktree o nomeia com **`root`**, o
caminho absoluto do repositório (ou de uma pasta dentro dele): `git_status`,
`find_in_files`, `todo_scan`, `list_review_comments` e os prompts `review_changes` e
`fix_open_comments` passam então a responder por esse repositório, a partir da janela
cujo projeto o contém, seja qual for a janela que iniciou o servidor. Quando nenhuma janela o
tem, o seu repositório abre como projeto em uma janela própria, como em
`open_file` abaixo. Um `root` que não pode ser alcançado (fora de qualquer repositório Git, por exemplo) é
recusado, nunca respondido com o status de outro repositório. Sem `root`, essas
ferramentas respondem pela janela do servidor, como antes; os recursos `git-status` e `reviews`
sempre fazem isso.

O Editora não adivinha o repositório pelo que o agente abriu por último: um
único servidor atende todos os clientes conectados, então uma sessão de CLI revisando uma worktree
e uma sessão de desktop em outra desviariam as respostas uma da outra. Nada de um [arquivo criptografado](/docs/encrypted-files)
chega a um agente: `read_buffer` o recusa, `find_in_files` e `todo_scan`
o deixam de fora, e `get_selection` não dá nenhum texto selecionado nele.

`open_file` seleciona um arquivo onde ele já está aberto, ou o abre na janela
cuja **pasta de projeto** o contém. Quando nenhuma janela o tem, um arquivo de um **repositório
Git** abre do mesmo jeito, sem nenhum passo seu: o repositório vira um
projeto em uma janela própria, como **Abrir pasta** faria, e a janela
vem para a frente para que você veja o que o agente abriu. `add_review_comment` faz o
mesmo para um arquivo que nenhuma janela tem, antes de gravar o comentário. Revisar um ramo
em checkout em outra worktree simplesmente funciona. Com os projetos desligados, o arquivo
abre na janela do servidor.

Abrir um repositório dessa forma não confia em nada: os servidores de linguagem, a compilação e as
configurações de execução dele esperam a sua confiança, como em qualquer pasta que você abre. `open_file`
recusa um arquivo **fora de qualquer repositório Git e de qualquer projeto aberto** (como um arquivo
na sua pasta pessoal), um arquivo de um repositório que contém a sua pasta pessoal (um
repositório de dotfiles), metadados de controle de versão como `.git/` e a
[pasta de configuração](/docs/configuration) do Editora. Um link vale pelo lugar a que leva. Uma
requisição recusada diz ao agente que você mesmo precisa abrir o arquivo.

Os arquivos que você mesmo abre, onde quer que estejam, podem ser lidos e editados pelo
agente como qualquer outro buffer aberto, com uma exceção: `edit_buffer` e
`save_buffer` recusam um buffer cujo arquivo está na
[pasta de configuração](/docs/configuration) do Editora, em metadados de controle de versão como
`.git/`, ou na pasta `.editora/` de um projeto. Configurações, mapas de teclas, plugins
e hooks do Git podem fazer o editor ou o Git executar comandos, e o
`.editora/` de um projeto guarda os comandos dos seus servidores de linguagem, as configurações de execução compartilhadas e
as revisões, que o Editora executa na próxima vez que você reiniciar ou executar algo; por isso nenhum deles é
gravado em nome de um agente, nem por meio de um link para eles. Um agente ainda pode
lê-los, e `propose_edit` também os recusa. O
[Agente de IA](/docs/ai#ai-agent) tem o mesmo limite.

### Plugins e confiança

Ligar plugins e instalá-los são decisões suas, nunca de um agente,
e confiar em uma pasta também. `execute_command` recusa todo comando cujo id
menciona confiança (como `workspace.trustFolder` e
`lsp.trustProjectSettings`) e os deixa de fora de `list_commands`.
`execute_command` recusa **Exibir: alternar plugins** (`view.togglePlugins`) e
todo comando **Plugins:**: explorar e instalar (`plugins.browse`,
`plugins.installFromDisk`), a exigência de registro assinado
(`plugins.toggleRequireSignature`) e o endereço do registro
(`plugins.setRegistryUrl`). Eles ficam de fora de `list_commands`, e uma requisição
recusada diz ao agente para pedir que você o execute. Remover um plugin só se faz em
Configurações → Plugins, e `edit_buffer` e `save_buffer` recusam arquivos na
pasta de plugins e o `plugins.json`, que ficam na pasta de configuração.

`execute_command` também recusa os comandos que decidem o que um agente pode fazer
sem perguntar: as chaves de aprovação do MCP (`mcp.toggleEditApproval`,
`mcp.toggleCommandApproval`), ligar ou desligar o MCP ou a conexão do Claude Code,
dar ao Agente de IA as ferramentas do Editora, e as redes de segurança de que uma edição depende:
modo somente leitura, Histórico local, recuperação após falha, salvamento como administrador, execução
remota e imagens remotas. Eles também ficam de fora de `list_commands`.

Um agente ainda pode executar os comandos que um plugin ativado acrescenta.

### Verificação de argumentos

Toda ferramenta valida os seus argumentos antes de fazer qualquer coisa:

- Um argumento que a ferramenta não define é rejeitado, com os nomes aceitos na
  mensagem de erro, para que um argumento escrito errado não seja ignorado em silêncio.
- Um `path` precisa ser absoluto. Um caminho vazio ou relativo é rejeitado. As ferramentas que
  aceitam um `path` opcional usam o buffer ativo quando ele é omitido.

## Ativar e conectar

1. Ligue-o em **Configurações → Servidor MCP** (ou execute **Exibir: Ativar/desativar o servidor MCP**,
   `view.toggleMcp`) e aceite o aviso de segurança.
2. Clique em **Copiar comando de conexão** na página de Configurações, clique no indicador
   **MCP** da barra de status, ou execute **MCP: copiar comando de conexão** (`mcp.copyEndpoint`).
   Isso copia uma linha como esta, com o inicializador da sua instalação:

   ```bash
   claude mcp add --scope user editora -- editora mcp
   ```

   Cole-a em um terminal uma vez. O Claude Code passa então a iniciar
   [`editora mcp`](/docs/cli#connecting-an-agent-over-mcp), que faz a ponte com o
   editor em execução e o encontra de novo depois de uma reinicialização ou de um novo token, então
   não há nada a configurar de novo. Com `--scope user`, isso funciona em todas as pastas em que você
   rodar o Claude Code.
3. A linha **Servidor** da página mostra **Rodando em** com a URL do endpoint, ou **Desligado**.
   O endpoint também é gravado em `mcp-endpoint.json` na sua
   [pasta de configuração](/docs/configuration), para ser descoberto.

Se o Claude Code iniciar antes do Editora, ou o servidor estiver desligado, ele ainda vê as
ferramentas, e cada chamada responde que o Editora precisa ser iniciado com o servidor MCP
ligado.

### O plugin do Claude Code

Em vez de `claude mcp add`, você pode instalar o plugin do Editora para o Claude Code. Ele
configura `editora mcp` para você e acrescenta duas skills: uma para revisar uma alteração e deixar
os achados como [comentários de revisão](/docs/code-review), outra para editar os arquivos que você
tem abertos sem perder alterações não salvas. Na raiz de um checkout do Editora:

```bash
claude plugin marketplace add ./integrations/claude-code
claude plugin install editora@editora
```

Se `editora` não estiver no seu `PATH`, acrescente `--config editora_bin=` e o inicializador
que **Copiar comando de conexão** mostra. As skills aprovam de antemão só as ferramentas somente leitura
do Editora: o Claude Code ainda pergunta antes de usar uma que muda algo.

O plugin alcança o Editora que usa a pasta de configuração normal. Para alcançar um
iniciado com `--dev`, inicie o Claude Code com `EDITORA_DEV=1` definido; para um iniciado
com outra pasta de configuração, defina `EDITORA_CONFIG_DIR` com essa pasta (como você talvez
já faça para o Editora). O servidor e os hooks do plugin repassam os dois.

Os hooks do plugin avisam o Editora quando o Claude Code está prestes a alterar um arquivo e
quando o turno dele termina, para que **Agente: revisar alterações** mostre cada turno. Um turno que você
interrompe termina quando você envia o próximo prompt; um subagente que termina não encerra
o turno.

### Conectar por HTTP

Para um agente que se conecta a uma URL em vez de iniciar um programa, **Copiar comando
HTTP** (**MCP: copiar comando HTTP**, `mcp.copyHttpEndpoint`) copia um
comando `claude mcp add --transport http` com a URL do endpoint e o token. Esse
comando só vale até o servidor parar ou receber um novo token: copie-o de novo
depois de reiniciar.

![As Configurações na página Servidor MCP: a chave Ativar o servidor MCP ligada, e a linha Servidor dizendo Rodando em com um endpoint http://127.0.0.1 e os botões Copiar comando de conexão e Novo token](/screenshots/docs/settings-mcp.png "Configurações → Servidor MCP com o servidor rodando, com o botão que copia o comando de conexão.")

## Claude Desktop

O Claude Desktop pode usar as mesmas ferramentas pela extensão **Editora** em
[`integrations/claude-desktop`](https://github.com/adriandeleon/Editora/tree/master/integrations/claude-desktop).
Abra o `editora.mcpb` dela com o Claude Desktop e, quando ele pedir o
**Editora command**, mantenha `editora` ou informe o caminho completo que **Copiar comando de
conexão** mostra. O Editora precisa estar rodando, com o servidor MCP ligado. Para
um Editora iniciado com `--dev`, ligue a configuração **Development
instance** da extensão; para um iniciado com outra pasta de configuração, informe essa
pasta como o seu **Config folder**.

## A conexão de IDE do Claude Code (experimental)

O Claude Code também pode se conectar a um editor do jeito que os plugins dele para VS Code e JetBrains
fazem. **Configurações → Servidor MCP → Deixar o Claude Code se conectar como a um IDE**
(ou **Claude Code: ligar ou desligar a conexão de IDE**) liga isso para cada janela,
junto com a chave do servidor MCP:

- A janela grava um arquivo de trava em `~/.claude/ide` (`$CLAUDE_CONFIG_DIR/ide`
  quando essa variável está definida). O arquivo nomeia a pasta de projeto da janela e guarda um
  token aleatório, e só você pode lê-lo. Fechar a janela ou desligar a
  opção remove o arquivo.
- No Claude Code, execute `/ide` e escolha o Editora. Um `claude` iniciado em um dos
  terminais do Editora se conecta sozinho à janela desse terminal.
- Quando o Claude Code pede a sua permissão para uma edição, a alteração abre no
  Editora como uma aba de diff **Proposta**. **Aceitar** deixa o Claude Code gravar a
  alteração, e o seu arquivo aberto a mostra; **Rejeitar** a recusa. Um arquivo que o Claude
  Code está criando aparece como novo. Se você responder no Claude Code, a aba
  fecha. No modo automático o Claude Code não pergunta, então nenhum diff abre.
- O que você seleciona é enviado ao Claude Code enquanto você seleciona, para que ele saiba o que
  "isto" significa. **Claude Code: enviar seleção** envia as linhas selecionadas como uma
  @-menção. O Claude Code também pode pedir os arquivos abertos, os diagnósticos (com
  os seus intervalos) e o estado de alterações não salvas, e pode abrir e salvar arquivos.

A Anthropic não documenta essa conexão. O Editora segue o comportamento dos plugins
como outras pessoas o descreveram, então uma atualização do Claude Code pode quebrá-la.
O servidor MCP e `editora mcp` continuam sendo o caminho suportado.

## Segurança

O servidor escuta só no loopback (nunca na rede), exige o bearer
token, fica desligado até você ativá-lo e mostra antes um aviso de segurança.
`open_file` abre só arquivos de projetos abertos e de repositórios Git, nunca um
dos arquivos da sua própria pasta pessoal, e as ferramentas de escrita recusam a pasta de configuração
e os metadados de controle de versão (veja
[Quais arquivos um agente alcança](#which-files-an-agent-can-reach)). Mesmo assim,
`execute_command` pode executar quase qualquer comando (não os de plugins nem os de confiança;
veja [Plugins e confiança](#plugins-and-trust)), então cada um é perguntado antes,
a menos que você desligue isso (veja [Comandos que um agente executa](#commands-an-agent-runs)),
e as edições de agentes são mostradas a você antes. Conecte apenas agentes em que você confia.
Nenhuma ferramenta MCP consegue ler o texto de um
[arquivo criptografado](/docs/encrypted-files#what-editora-keeps-out-of-an-encrypted-file) aberto. O modo de
interface simples o desliga.

`mcp-endpoint.json` guarda a URL do endpoint **e o bearer token**. Onde o
sistema de arquivos suporta permissões POSIX (ou seja, não no Windows), o Editora restringe o
arquivo à sua conta de usuário. Ele exclui o arquivo quando o servidor para e o deixa
de fora de Exportar configuração. O token é a única coisa que impede outro
programa no seu computador de controlar o editor, então qualquer programa que consiga ler
esse arquivo consegue se conectar. A porta e o token mudam a cada vez que o servidor inicia.
`editora mcp` os lê do arquivo a cada mensagem, então um agente configurado
com o comando de conexão continua funcionando; um configurado com o comando HTTP precisa
dele de novo. O próprio comando de conexão não contém nenhum token.

**Novo token** em Configurações → Servidor MCP substitui o token enquanto o servidor continua
rodando na mesma porta, e regrava `mcp-endpoint.json`. Todo agente configurado
com o comando HTTP passa a ser recusado, e os seus fluxos de notificação abertos
são fechados; dê a ele o novo comando. Os agentes conectados por `editora mcp` pegam
o novo token sozinhos: o token antigo continua valendo até o arquivo conter
o novo.

`editora mcp` envia o token apenas para um endereço `http://` simples na interface de
loopback deste computador; ele ignora um arquivo de endpoint que indique qualquer outro.

Uma requisição enviada por uma página web (uma cujo `Origin` não é este computador) é
recusada, mesmo com o token, para que um site aberto no seu navegador não consiga alcançar o
editor.

Comandos: `view.toggleMcp`, `mcp.copyEndpoint`, `mcp.copyHttpEndpoint`.

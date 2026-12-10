---
title: Histórico local
description: "Cada salvamento guardado na sua máquina, com rótulos, diffs contra o texto atual, restauração de uma versão ou de um arquivo excluído, e os seus limites."
source: 2168ead55f41
---

Parte de [Projetos, janelas e arquivos](/docs/workspace).

O **Histórico local** tira instantâneos dos seus arquivos locais ao longo do
tempo, independentemente de qualquer controle de versão, então você tem uma rede
de segurança mesmo fora do Git. Uma revisão é registrada ao salvar e no
salvamento automático. O primeiro salvamento de uma sessão também guarda o texto
que o arquivo tinha antes dele, listado como *Antes do primeiro salvamento*,
então a versão de onde você partiu também está no histórico; um salvamento
posterior que encontra o arquivo alterado por outra coisa guarda essa versão como
*Alteração externa*. Um salvamento que não muda nada não adiciona revisão, e
salvamentos automáticos com menos de cinco minutos de intervalo se fundem em um
só, para que uma série deles não empurre as revisões anteriores para fora.
[Arquivos criptografados](/docs/encrypted-files) não recebem revisões: o texto
deles fica fora do histórico.

O Editora também guarda o texto do arquivo antes que qualquer outra coisa o
substitua ou remova, e cada linha diz por quê:

| Linha | Quando |
| --- | --- |
| *Alteração externa* | Antes de uma aba ser recarregada porque o arquivo mudou no disco, e antes de **Descriptografar para um arquivo…** substituir um arquivo existente |
| *Antes de Reverter* | Antes de **Arquivo: Reverter arquivo** ou **Reabrir com codificação** descartar edições não salvas |
| *Antes de Substituir em arquivos* | Antes de Substituir em arquivos, ou **Atualizar versões** do Maven, reescrever um arquivo que não está aberto |
| *Antes de atualizar links* | Antes de uma [atualização de links do Markdown](/docs/markdown) reescrever um arquivo que não está aberto |
| *Antes de uma edição do agente de IA* | Antes de o [agente de IA](/docs/ai) gravar um arquivo que não está aberto |
| *Antes de uma resposta HTTP* | Antes de uma linha `>>!` do [cliente HTTP](/docs/http-client) substituir um arquivo |
| *Antes de uma restauração* | Antes de uma restauração a partir da visão de pasta sobrescrever um arquivo |
| *Excluído* | Antes de o Editora excluir um arquivo: pela árvore do projeto, por uma edição do servidor de linguagem ou pelo descarte de arquivos não rastreados do Git |
| *Antes de ‹operação› (sem anular)* | Antes de uma edição em massa em um [arquivo sem desfazer](/docs/undo-history#files-without-undo) |

As ações **Rollback** e **Descartar** do Git sobre arquivos rastreados também
guardam primeiro o texto atual, e são recusadas se essa cópia não puder ser
feita. **Salvar como administrador** guarda a versão que substitui, como um
salvamento comum.

Uma edição do servidor de linguagem que exclui pastas copia no máximo 200 dos
seus arquivos. Quando for excluir mais, o Editora diz quantos vão embora sem
cópia e pergunta antes de prosseguir.

As versões que um salvamento substitui são guardadas em qualquer tamanho. As
cópias feitas antes de uma exclusão ou de uma restauração pela visão de pasta
guardam arquivos de texto de até 5 MB: um arquivo binário, ou um maior, é
excluído ou substituído sem cópia. Uma etapa que promete uma cópia (uma
exclusão, uma gravação do agente, um descarte do Git) prossegue sem ela quando o
Histórico local está desativado.

A janela de ferramentas **Histórico local** lista as revisões do arquivo ativo,
das mais recentes para as mais antigas, sob legendas de dia. Cada linha mostra o
seu rótulo, se tiver um, a hora e o motivo pelo qual foi registrada; o tamanho e
a data completa estão na dica. A linha mais recente recebe a marca *Atual*
quando é igual ao texto do editor e *Mais recente* quando o editor já mudou
(edições não salvas, um desfazer ou a restauração de uma linha mais antiga).
Quando você passa para uma aba sem arquivo, como um diff ou um terminal, a
janela sai do caminho, e volta na próxima aba que tiver um arquivo local.

| Ação | Comando | Tecla do Emacs | Outros mapas de teclas |
| --- | --- | --- | --- |
| Mostrar ou ocultar o Histórico local | `tool.fileHistory` | `M-g l` | CUA, Sublime Text, VS Code, IntelliJ: Alt+Shift+H (⌃⌘H no macOS) |
| Mostrar o histórico do arquivo atual (deixa a janela aberta) | `history.showActiveFile` | (paleta) | — |
| Definir rótulo | `history.putLabel` | (paleta) | — |
| Alterações recentes | `history.recentChanges` | (paleta) | — |
| Ativar ou desativar o Histórico local | `view.toggleLocalHistory` | (paleta) | — |

![A janela de ferramentas Histórico local ao lado de um arquivo Java: as revisões do arquivo, das mais recentes para as mais antigas, sob legendas de dia, cada uma com a hora e o motivo, e a selecionada mostrada como um diff lado a lado contra o texto atual, com Restaurar](/screenshots/features/local-file-history.png "Histórico local: cada salvamento e salvamento automático do arquivo, cada um a um diff de distância.")

**Git ▸ Histórico local** tem a janela de ferramentas, **Definir rótulo…** e
**Alterações recentes…**, e *Mostrar histórico local* está no menu de contexto
de uma aba e na árvore do projeto. O Histórico local é ativado em
**Configurações → Espaço de trabalho → Histórico local** (*Ativar Histórico
local*). O log do Git por arquivo é um comando separado,
[Mostrar histórico do Git do arquivo](/docs/git#git-log).

Selecione uma revisão para ver um diff lado a lado contra o arquivo atual; o
diff acompanha as edições que você faz no editor. **Ignorar espaços**
(`history.toggleIgnoreWhitespace`) compara as linhas sem os espaços, e
**Realçar palavras** (`history.toggleHighlightWords`) marca as palavras alteradas
dentro das linhas alteradas. **Restaurar** substitui o texto do arquivo por essa
revisão, ou use as **setas de aplicar para copiar fragmentos individuais** de
volta. De qualquer forma, a mudança entra na aba aberta como uma edição que pode
ser desfeita, e nada é gravado no disco até você salvar; desfazer traz de volta o
que a restauração substituiu. Restaurar só pergunta antes quando a aba tem
edições não salvas.

| Tecla | Resultado |
| --- | --- |
| `Enter` | Entrar no diff da revisão selecionada |
| `F2` | Definir ou editar o rótulo da revisão |
| `F5` | Recarregar a lista (`history.refresh`) |
| Tecla Menu ou `Shift+F10` | Abrir o menu da linha (*Restaurar esta versão*, *Definir rótulo…*) |
| `Tab` | Sair do diff para o filtro e a lista |
| `Escape` | Limpar um filtro digitado e depois voltar ao editor |

As entradas do menu da linha também são comandos, para a linha selecionada:
`history.restoreSelected` e `history.labelSelected`.

Ele reproduz mais do Local History do IntelliJ:

- **Instantâneos nomeados** com *Definir rótulo* (`history.putLabel`), mostrados
  em negrito na lista mesmo quando o conteúdo não mudou.
- Um **filtro** sobre a lista de revisões que corresponde às palavras que as
  linhas mostram (rótulo, motivo, hora e dia), mais um seletor de **Alterações
  recentes** (`history.recentChanges`) com as revisões mais recentes do projeto
  da janela (em uma janela sem projeto, de todos os arquivos). Escolher uma a abre;
  para um arquivo excluído, abre a visão de pasta com essa revisão selecionada.
- Uma **visão de pasta**: clique com o botão direito em uma pasta na árvore do
  projeto e escolha *Mostrar histórico local* para listar cada arquivo dentro
  dela que tem histórico, com os **arquivos excluídos riscados e marcados**, e um
  filtro que corresponde ao nome de um arquivo ou ao rótulo, motivo ou hora de
  uma revisão. F2 (ou o menu da linha) define o rótulo de uma revisão, e Delete
  em uma linha de arquivo exclui o histórico desse arquivo depois de perguntar.
  Selecionar uma revisão mostra o diff dela, e Enter ou **Restaurar** a coloca
  de volta, recriando um arquivo excluído; um arquivo que ainda existe pergunta
  antes de ser sobrescrito, e um arquivo aberto em qualquer janela é restaurado
  na aba dele lá. A visão continua aberta, mantendo o seu lugar, enquanto você
  restaura vários arquivos, e o menu de uma linha de arquivo tem *Excluir
  histórico…* para aquele arquivo (`localHistory.purgeSelectedFile`).
  *Histórico local: voltar ao histórico do arquivo*
  (`history.backToFile`) sai dela. Excluir um arquivo de texto de até 5 MB no
  Editora tira um instantâneo dele antes, quer você o tenha aberto ou não, então
  uma exclusão acidental pode ser recuperada.
- O histórico **acompanha o arquivo**. Renomear ou mover um arquivo pela árvore
  do projeto mantém as suas revisões, e um arquivo criado com **Salvar como**
  começa com uma cópia do histórico do original, de todas as janelas, assim que
  o seu primeiro salvamento é registrado (o original mantém o próprio). A cópia
  compartilha o conteúdo armazenado, então não acrescenta nada ao tamanho do
  projeto.
- **Excluir o histórico de vez**: *Histórico local: excluir o histórico do
  arquivo atual…* (`localHistory.purgeFile`) e *Histórico local: excluir o
  histórico do projeto…* (`localHistory.purgeProject`) removem os instantâneos
  permanentemente, dos registros de todas as janelas, depois de uma confirmação
  que diz quantos instantâneos vão embora. Quando uma cópia de Salvar como
  compartilha alguns dos instantâneos de um arquivo, a pergunta oferece excluir
  também os instantâneos compartilhados dessas cópias. Se o conteúdo não puder
  sair do disco imediatamente, a barra de status diz por quê: outro Editora em
  execução compartilha a configuração, um backup do índice ainda o lista, ou
  ainda não é possível confiar no índice do histórico.

Restaurar valida a revisão armazenada e verifica que o arquivo não mudou
enquanto ela era carregada. Se alguma das verificações falhar, o arquivo atual e
o conteúdo do editor ficam intactos, e a barra de status diz qual verificação
falhou. Uma restauração pela visão de pasta que sobrescreve um arquivo no disco
guarda antes uma cópia do que ela substitui (*Antes de uma restauração*).

O Histórico local de um arquivo é o mesmo em todas as janelas, seja qual for a
janela de projeto que o registrou, e um painel aberto acompanha os salvamentos,
rótulos e exclusões feitos em outra janela.

Os instantâneos são deduplicados pelo conteúdo e armazenados comprimidos com
gzip na sua pasta de configuração, e podados por limites configuráveis
(**Configurações → Espaço de trabalho → Histórico local**, ou os três comandos):

| Limite | Comando | Padrão |
| --- | --- | --- |
| Máximo de revisões por arquivo | `history.setMaxPerFile` | 50 |
| Idade máxima em dias; 0 significa sem limite de idade | `history.setMaxAgeDays` | 30 |
| Tamanho máximo por projeto, em MB de texto sem compressão | `history.setMaxTotalMb` | 50 |

O limite de tamanho se aplica a cada projeto e conta uma só vez o conteúdo
compartilhado por várias revisões. Quando um projeto passa dele, um arquivo
acima da sua parte justa perde primeiro as próprias revisões mais antigas, para
que um arquivo grande não empurre para fora o histórico dos outros arquivos,
mesmo quando só os arquivos grandes já passam do limite. O limite é flexível: a
revisão mais recente de um arquivo, as revisões com rótulo e as cópias feitas
antes de uma exclusão nunca são removidas por tamanho. As revisões com rótulo e
as cópias feitas antes de uma exclusão também não contam para as revisões por
arquivo e, junto com a revisão mais recente de um arquivo, sobrevivem ao limite
de idade: são guardadas seis vezes mais tempo (pelo menos 180 dias). Baixar um
limite pergunta antes quando isso excluiria histórico existente, dizendo quantos
instantâneos de quantos arquivos iriam embora. Vem ativado por padrão, é apenas
local e fica desativado no modo de interface simples.

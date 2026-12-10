---
title: Visualizador de logs do servidor
description: "Arquivos de log com cores por severidade, um botão Seguir que sobrevive à rotação, logs enormes abertos pelo final e filtros ao vivo por nível e por texto."
source: 18b5e39a9d8f
---

Abra um arquivo de log e o Editora passa para um modo de log dedicado, feito para
ler a saída de servidores. Ele vem **ativado por padrão** (Configurações → Editor → Logs; alterne
com *Exibir: Alternar visualizador de logs*).

![Um log com stack traces aberto no modo Visualização: registros ERROR tingidos de vermelho, frames de pilha de Java, Python e Node, e a barra de controle do log com um filtro de nível e um filtro de texto](/screenshots/features/log-viewer.png "Um arquivo de log no visualizador de logs, com os filtros de nível e de texto da barra de controle.")

## Quais arquivos abrem como log

Um arquivo abre no modo de log quando o nome dele diz que é um log:

- `*.log`.
- Logs rotacionados: `app.log.1`, `app.log.2026-10-06` e nomes terminados em `.old` ou `.bak`.
- Nomes no estilo do Apache: `access_log`, `error_log`, também com um número de rotação.
- `syslog`, `dmesg`, `catalina.out` e `nohup.out`, também com um número de rotação
  (`syslog.1`).

Um log que o logrotate comprimiu (`app.log.2.gz`, `syslog.3.gz`) também abre,
descomprimido e somente leitura, para que você possa filtrá-lo como qualquer log sem
descompactá-lo antes. São mostrados até 16 MB dele; em um maior, são os últimos 16 MB,
as linhas mais novas. Qualquer outro arquivo `.gz` também abre descomprimido e somente leitura.
Seguir não está disponível para um log comprimido, já que ele não cresce mais. Arquivos
com vários arquivos dentro (`.tar.gz`, `.zip`) não abrem dessa forma.

Um arquivo de texto simples cujo nome não decide a questão, como `server.out`,
`worker.err` ou um arquivo sem extensão (como a maioria de `/var/log`), é verificado
pelo conteúdo: ele abre como log quando linhas suficientes do início trazem um nível ou
começam com um carimbo de data e hora.

Para qualquer outro arquivo, **Log: ver como log** (`log.viewAsLog`) mostra o arquivo atual
como log. É uma alternância: execute de novo para voltar à exibição simples. O Editora
lembra a escolha para esse arquivo, também quando você desativa um arquivo que foi
reconhecido pelo conteúdo.

## Realce por severidade

As linhas são coloridas por nível (ERROR / WARN / INFO / DEBUG / TRACE, com FATAL
desenhado como ERROR), tanto no texto quanto
em uma **barra na borda esquerda** que funciona mesmo em logs enormes. Ele reconhece os formatos
comuns: Logback / Log4j, `java.util.logging`, syslog, nginx, estruturado / JSON,
zerolog e logs de acesso.

Ele também reconhece:

- O **logger de console do .NET** (`trce:`, `dbug:`, `info:`, `warn:`, `fail:`,
  `crit:`).
- Um **nível em minúsculas depois de um carimbo de data e hora** (`2026-10-06T12:00:00Z error …`).
- **Linhas de syslog com um prefixo de nível na mensagem** (`… sshd[123]: error: …`).
- O **klog** (Kubernetes), em que o nível é a primeira letra da linha
  (`E1006 12:00:00.000000 …`).
- **Níveis numéricos do pino / bunyan** (`"level":50`).
- Uma **chave de nível JSON em qualquer posição da linha** (`level`, `lvl`, `severity`,
  `levelname`), já que as chaves de um registro JSON vêm em qualquer ordem.
- **Logs de acesso** pelo código de status: 5xx como erro, 4xx como aviso.

Dentro de uma linha, as partes ganham cores próprias: o carimbo de data e hora, o nível,
o id de processo do Spring Boot e o `---`, uma thread entre colchetes, o logger, as
classes de exceção que uma mensagem cita, `Caused by:` e um frame de pilha com a sua
localização `File.java:12`. Os consoles Executar e Saída colorem a saída dos programas
da mesma forma, e a filtram com a mesma barra (veja
[Executar programas](/docs/run-debug)).

Fora dessas posições, uma palavra de nível precisa estar em maiúsculas, para que a palavra "error"
dentro de uma mensagem não mude a cor de uma linha INFO. Uma linha sem nível, como um
frame de stack trace, pertence ao registro acima dela e recebe a cor desse registro.

### Avisos e erros na barra de rolagem

Uma faixa fina sobre a barra de rolagem marca cada linha WARN em âmbar e cada
linha ERROR ou FATAL em vermelho, com o log inteiro mapeado na altura dela, para que você
veja onde está o problema sem rolar. Passe o ponteiro sobre uma marca para ler a linha dela, e
clique para ir até lá. Quando há um filtro ativo, a faixa marca as linhas que o filtro
manteve. Um stack trace é marcado uma vez só, na primeira linha do seu registro.

## A barra de controle

O modo de log adiciona uma barra acima do texto com estes controles, todos alcançáveis com Tab:

- Um botão **Seguir** com rótulo.
- Uma **lista de níveis**: *Todos os níveis*, *Trace e acima*, *Debug e acima*, *Info e acima*,
  *Warn e acima*, *Error e acima* e *Apenas Fatal*.
- Um **campo de filtro** para os registros a mostrar.
- Um **campo de ocultar** para os registros a ocultar.
- **Aa**, que faz os dois campos diferenciarem maiúsculas e minúsculas.

Enquanto há um filtro ativo, a barra mostra quanto do log está visível, por exemplo
*65 de 185 linhas*. **Log: ir para o filtro** (`log.focusFilter`) leva o teclado para
o campo de filtro, e Escape volta ao log. Enquanto o teclado está na
barra, a tecla de diferenciar maiúsculas e minúsculas do Localizar ativa e desativa **Aa**.

A barra e os comandos da paleta mostram o mesmo estado: um nível ou padrão definido
com **Log: filtrar por nível**, **Log: filtrar por padrão** ou **Log: ocultar
registros correspondentes** aparece na barra.

## Seguir e logs grandes

- **Seguir** (`tail -f`): o botão Seguir da barra de controle transmite as novas linhas
  à medida que o arquivo cresce e rola automaticamente até o final. Ele continua transmitindo mesmo enquanto
  o buffer está somente leitura.
- **Abrir pelo final**: logs muito grandes abrem somente leitura no final, para que você não
  fique esperando um arquivo de vários gigabytes carregar desde o início.

Os logs abrem no **modo Visualização** (somente leitura, com um banner *Ativar edição*) por
padrão, já que são para leitura.

### O que Seguir faz enquanto você lê

As novas linhas são acrescentadas sem mover o cursor nem desfazer a sua seleção. A
exibição só fica presa ao final enquanto você está no final; role para cima para ler e
ela fica onde você está. Pausar Seguir e ativá-lo de novo retoma de onde
parou, para que as linhas escritas nesse meio-tempo não sejam puladas.

Um log que está sendo seguido não mostra a pergunta "Arquivo alterado no disco", e
as linhas seguidas não são registradas como edições: a aba não fica com alterações não salvas e Desfazer
não as remove.

Seguir está disponível apenas para arquivos locais.

### Rotação

Seguir continua através da rotação do log. Quando o arquivo é renomeado ou
truncado, Seguir espera enquanto o arquivo não existe, depois lê o novo arquivo desde
o início e o mostra no lugar do antigo. A barra de status informa que o log
foi rotacionado.

Se você digitou edições não salvas no log, uma rotação não as substitui.
Em vez disso, Seguir para, com uma mensagem dizendo que parou para preservar as suas edições.

### O limite de 12 MB de Seguir

Para limitar a memória, Seguir adiciona no máximo **12 MB** ao que a aba tinha quando Seguir
começou. O limite conta só o que Seguir acrescenta, então um log grande que já
estava aberto mantém o seu início. Quando o texto acrescentado passa do limite, as linhas
mais antigas são descartadas e a barra de controle indica *linhas antigas descartadas*.

Uma aba que descartou linhas guarda só o final do log, por isso o Editora se recusa a
salvá-la: salvar truncaria o arquivo no disco.

## Logs ao vivo de outros lugares

**Log: abrir fluxo de log…** (`log.openStream`) mostra um log que um comando
escreve à medida que cresce, em uma nova aba somente leitura com as cores de nível, os
filtros e o Seguir do visualizador de logs. Escolha de onde ele vem:

| Origem | O que é executado | O que você digita |
| --- | --- | --- |
| Contêiner… | `docker logs -f --tail 1000` (ou o mecanismo de contêineres definido nas Configurações) | um contêiner em execução, escolhido em uma lista |
| Kubernetes… | `kubectl logs -f --tail=1000` | `pod/name`, `deploy/api -n shop` |
| Unidade do systemd… | `journalctl -f -n 1000 -o short-iso -u` | `nginx` |
| Arquivo via SSH… | `ssh host tail -n 1000 -F path` | `user@host:/var/log/app.log` |
| Comando… | o comando que você digita | `docker compose logs -f api` |

Cada um começa com as últimas 1000 linhas. Um comando e uma unidade do systemd são executados onde
as ferramentas do projeto são executadas, ou seja, no servidor, para um projeto remoto; os outros
são executados neste computador. Arquivo via SSH usa o `ssh` do seu sistema com
`BatchMode=yes`, por isso precisa de uma chave ou de um agente, não de uma senha.

Desativar Seguir pausa a aba: o comando continua em execução e as novas linhas dele esperam
(até 12 MB) até você voltar a seguir. Fechar a aba encerra o comando. Quando
o comando termina, a barra de status avisa, com o código de saída.

## Resumo de um log

**Log: resumir** (`log.summarize`) abre um relatório Markdown do log ativo
em uma nova aba, do log inteiro mesmo enquanto há um filtro ativo:

- Quantas linhas e registros ele tem, e o período que ele cobre.
- Quantos registros há em cada nível.
- Registros ao longo do tempo: uma linha por intervalo (de um segundo a um dia, escolhido de modo que
  haja no máximo 40 linhas), com quantos deles foram avisos ou erros,
  e uma barra para ver os picos em um relance.
- As mensagens que mais se repetem, contadas pelo seu *modelo*: a linha sem o
  carimbo de data e hora e com os números, ids hexadecimais, UUIDs e valores entre aspas mascarados,
  de modo que `user 41 timed out after 3000 ms` e `user 7 timed out after 2500 ms`
  contam como uma só. Cada uma vem com a linha em que aparece pela primeira vez.
- Os silêncios mais longos: os maiores intervalos entre uma linha com hora e a seguinte,
  com os números de linha.

O relatório é um arquivo Markdown comum: visualize-o, edite-o ou salve-o para
guardá-lo.

![app.log.1 resumo.md no modo Visualização ao lado da aba do próprio log: uma tabela com 20 linhas, 9 registros, a primeira e a última hora e uma duração de 1 min 58 s, depois uma tabela Níveis contando os registros FATAL, ERROR, WARN e INFO](/screenshots/docs/log-summary.png "Log: resumir num log curto de aplicativo.")

## Mesclar logs

**Log: mesclar logs…** (`log.mergeLogs`) abre dois ou mais arquivos de log como um só,
somente leitura, com os registros na ordem em que foram escritos: o log de uma API
e o do seu banco de dados, ou o mesmo serviço em duas máquinas. Cada linha tem uma
faixa na cor do seu arquivo na borda direita e o nome do arquivo ao lado.

O Editora posiciona os registros pelos carimbos de data e hora (veja **Horas** abaixo), de modo que um stack
trace fica com a linha que o registrou. Cada arquivo mantém a sua própria ordem: uma
linha que uma thread escreveu um pouco atrasada não é movida para antes das linhas acima dela.
Quando dois registros têm a mesma hora, o do arquivo escolhido primeiro vem primeiro. As linhas
acima do primeiro carimbo de data e hora de um arquivo não têm hora e vêm no topo. Um log
comprimido (`.gz`) é lido descomprimido, e de um arquivo grande são usados os últimos 16 MB.

A aba mesclada filtra, pesquisa e percorre os problemas como qualquer log.

## Filtragem ao vivo

Filtre enquanto digita por um **nível mínimo**, um padrão de registros a **mostrar** e um
padrão de registros a **ocultar**. Cada padrão é uma expressão regular, ou uma
substring literal quando não é uma expressão válida. Um stack trace herda o nível do seu
registro, então uma exceção continua visível quando você filtra por `WARN` e acima.

Os padrões ignoram maiúsculas e minúsculas, a menos que **Aa** esteja ativado. Quando um padrão não é uma expressão
regular válida, o campo ganha uma borda âmbar e a sua dica avisa que ele está sendo
comparado como texto simples. Para mostrar ou ocultar várias coisas, coloque-as em um só padrão
com `|`: `timeout|refused`.

Enquanto um filtro mostra registros por um padrão, as ocorrências dele são realçadas nas
linhas visíveis, como o Localizar realça as suas ocorrências.

Cada log guarda o seu nível mínimo e os seus padrões: quando você o abre de novo, nesta
sessão ou na seguinte, ele abre filtrado do jeito que você deixou. Limpe o
filtro e ele volta a abrir completo.

### Filtrar por registro

Um filtro mantém ou oculta **registros** inteiros, não linhas isoladas. Um registro é uma linha
com um nível mais as linhas sem nível depois dela, como um stack trace.

- O nível mínimo mantém um registro quando a primeira linha dele está nesse nível ou acima.
- Um padrão que corresponde a **qualquer linha** de um registro mostra o registro inteiro. Uma ocorrência dentro
  de um stack trace traz a linha que diz o que falhou, e uma linha ERROR correspondente
  mantém o seu stack trace.

O padrão de ocultar também funciona por registros:

- Quando a **primeira linha** de um registro corresponde, o registro inteiro é ocultado, com stack
  trace e tudo. `HealthCheck` oculta os registros de verificação de saúde.
- Qualquer **outra linha** que corresponda é ocultada sozinha. `at org.springframework`
  encurta um stack trace e deixa o erro a que ele pertence.
- Ocultar tem prioridade: um registro que corresponde aos dois padrões é ocultado.

Um registro é julgado pela primeira linha, não por uma linha mais abaixo, para que um
log seguido possa mostrar um novo registro assim que ele chega.

### Um padrão que demora demais

Alguns padrões, como `(a+)+$` ou `(.*a){20}`, podem levar minutos em uma linha a que
quase correspondem. O Editora para de comparar uma linha depois de 50 ms e a conta como não
correspondente. Depois de três linhas assim, ele deixa de usar o padrão, e a barra mostra
*padrão lento demais em algumas linhas*. Mude o padrão para filtrar de novo.

As linhas filtradas mantêm os números de linha reais na margem, e aplicar ou
limpar um filtro mantém você na linha em que estava. A filtragem funciona junto
com Seguir: os novos registros são filtrados à medida que chegam.

## Horas

O Editora lê a hora em que cada linha foi escrita a partir do seu carimbo de data e hora: datas ISO e
do Logback (`2026-11-24 10:05:30,123`, `2026-11-24T10:05:30Z`), o
`24-Nov-2026 10:05:30.123` do Tomcat, o `Nov 24 10:05:30` do syslog, o
`I1124 10:05:30.000000` do klog, o `[24/Nov/2026:10:05:30 +0000]` de um log de acesso e o
`time`, `timestamp` ou `ts` de uma linha JSON, como texto ou como número epoch. Uma linha
sem carimbo de data e hora, como um frame de stack trace, foi escrita na hora da
linha acima dela. Uma hora sem fuso está no fuso do seu computador, e uma data de syslog
sem ano está no ano atual.

- **Log: ir para a hora…** pede uma hora e vai para a primeira linha escrita nesse momento
  ou depois. Digite uma hora do dia (`10:05`, `10:05:30.250`), que fica na data da
  linha do cursor, ou uma data e hora completas.
- **Log: filtrar por hora…** mostra só os registros escritos entre duas horas:
  `10:05 - 10:20`, `2026-11-24 22:00 .. 2026-11-25 02:00`. Deixe um lado vazio
  para não ter limite (`10:05 ..`). O fim cobre tudo o que ele indica, então `10:20`
  vai até 10:20:59. A barra de controle mostra o intervalo ao lado da contagem de linhas.
- **Log: mostrar a partir da linha do cursor** e **Log: mostrar até a linha do cursor** definem uma ponta
  do intervalo como a hora da linha em que está o cursor.
- **Log: remover o intervalo de tempo** remove o intervalo e mantém o resto do filtro;
  **Log: limpar filtro** remove tudo.

O intervalo de tempo funciona junto com o nível mínimo e os padrões: um registro precisa
passar por todos eles. As linhas acima do primeiro carimbo de data e hora não têm hora, então um intervalo
as oculta.

## Comandos

Em um log, **Próximo problema** e **Problema anterior** percorrem as linhas de nível
aviso ou superior, já que um log não tem um servidor de linguagem para informar problemas.
As teclas são F8 e Shift+F8, F2 e Shift+F2 nos mapas de teclas do IntelliJ, e
`M-g M-n` e `M-g M-p` no Emacs.

| Ação | Comando | Tecla padrão |
| --- | --- | --- |
| Alternar Seguir (tail -f) | `log.toggleFollow` | Ctrl+Alt+Shift+L (macOS: ⌥⌘⇧L; Emacs: `C-c C-l t`) |
| Ir para o campo de filtro | `log.focusFilter` | Ctrl+Alt+Shift+F (macOS: ⌥⌘⇧F; Emacs: `C-c C-l f`) |
| Filtrar por nível | `log.setLevelFilter` | |
| Filtrar por padrão | `log.setRegexFilter` | |
| Ocultar os registros que correspondem a um padrão | `log.setHideFilter` | |
| Limpar o filtro | `log.clearFilter` | |
| Ir para a primeira linha de uma hora | `log.goToTime` | |
| Filtrar por intervalo de tempo | `log.setTimeRange` | |
| Mostrar a partir da / até a hora da linha do cursor | `log.showFromCaret` / `log.showUpToCaret` | |
| Remover o intervalo de tempo | `log.clearTimeRange` | |
| Abrir um log ao vivo de um contêiner, pod, unidade, SSH ou comando | `log.openStream` | |
| Resumir o log (níveis, ao longo do tempo, mensagens repetidas, silêncios) | `log.summarize` | |
| Mesclar vários logs em um só, por hora | `log.mergeLogs` | |
| Próxima / anterior linha de nível aviso ou superior (**Log: próximo aviso ou erro**, **Log: aviso ou erro anterior**) | `log.nextError` / `log.previousError` | Próximo problema / Problema anterior |
| Mostrar o arquivo como log, ou deixar de mostrar (alternância) | `log.viewAsLog` | |
| Ativar/desativar o recurso | `view.toggleLogViewer` | |

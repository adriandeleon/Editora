---
title: Sessões de depuração e anexação
description: "Várias sessões ao mesmo tempo, configurações do launch.json, compostos, anexação a um programa em execução ou remoto, e abertura de um core dump."
source: 7a7b54d225fe
---

Parte de [Depuração](/docs/debugging), que inicia uma sessão, descreve a janela Depurar e lista todos os comandos do depurador.

Além de Iniciar / Continuar e de **Depurar arquivo** no arquivo atual, uma sessão pode
começar a partir de uma configuração do launch.json, de um composto, de um programa que já está
rodando, de um servidor de depuração remoto ou de um core dump.

## Várias sessões

O Editora pode depurar vários programas ao mesmo tempo, cada um em uma sessão própria: um
servidor e o cliente dele, ou um programa e um dos testes dele. Comece a depurar
outro arquivo enquanto uma sessão roda, com F5, **Depurar arquivo** ou **Depurar teste no
cursor**, e o Editora pergunta o que fazer:

- **Depurar ambos** depura o novo arquivo em uma sessão própria, ao lado da que
  está rodando.
- **Parar e depurar** para a sessão e depura o novo arquivo no lugar dela.
- **Cancelar** deixa tudo como está.

![A pergunta Depurar outro arquivo?: main.go está sendo depurado. Depurar também shelf_test.go em uma sessão própria, ou parar main.go e depurar shelf_test.go em vez disso? com os botões Parar e depurar, Cancelar e Depurar ambos](/screenshots/docs/debug-both-question.png "Depurar outro arquivo enquanto uma sessão roda pergunta antes.")

Enquanto uma sessão está em pausa, o F5 a continua em vez de perguntar, então nesse caso inicie outro
arquivo com **Depurar arquivo** ou **Depurar teste no cursor**. **Depurar ambos** é
oferecido ao lado de uma sessão que já começou: enquanto uma ainda está se preparando
(o build dela, por exemplo), a pergunta tem só **Parar e depurar** e **Cancelar**.
Pedir para depurar um arquivo que uma sessão já depura não inicia nada: essa
sessão é mostrada, e a barra de status avisa.

Com duas sessões ou mais, uma fileira de abas no topo da janela Depurar tem uma
aba por sessão, com o arquivo dela (ou o teste dela) e o estado dela, como *main.go ·
suspenso*. Clique em uma aba para mostrar essa sessão. Cada sessão tem o seu próprio console,
pilha de chamadas, variáveis e [Histórico de depuração](/docs/debugging-threads#debug-history). A barra de ferramentas, as
teclas do depurador, a linha de execução, os valores em linha e os hovers acompanham a sessão
mostrada. Uma sessão que para é mostrada sozinha, para você ver onde ela parou;
uma parada em um [ponto de interrupção de registro](/docs/debugging-breakpoints#recording-breakpoints) não troca de sessão.
Os pontos de interrupção, Silenciar, os pontos de interrupção de exceções e os valores hexadecimais valem para todas
as sessões.

![A janela Depurar com duas sessões Go: as abas main.go · suspenso e TestCheckoutTotals · suspenso acima da barra de ferramentas, Parar todas à direita, e a sessão do teste mostrada, pausada na linha 8 de shelf_test.go com lines e total em Variáveis](/screenshots/docs/debug-sessions.png "Um programa e um dos testes dele, cada um em uma sessão própria.")

**Parar** para a sessão mostrada. **Parar todas**, à direita das abas enquanto
duas ou mais sessões rodam, encerra todas elas; também está no menu **Executar** e na
paleta como **Depurar: Parar todas as sessões** (`debug.stopAll`). Uma sessão que
termina mantém a aba e a saída dela, marcada como *encerrada*, até você fechar a aba com
o × dela, ou com **Depurar: Fechar a sessão encerrada** (`debug.closeEndedSession`) enquanto
ela está sendo mostrada. **Depurar: Mudar de sessão de depuração…** (`debug.switchSession`) escolhe a
sessão a mostrar pelo teclado. Uma janela mantém até oito sessões: passado
esse número, uma nova toma o lugar da encerrada mais antiga.

Uma [configuração do launch.json](#launchjson-configurations) iniciada enquanto uma
sessão roda é depurada ao lado dela, como no VS Code, sem perguntar. Um
[composto](#compounds) inicia vários programas juntos, e os
[subprocessos](/docs/python#debugging) de um programa Python recebem sessões próprias.

## Configurações do launch.json

**Depurar: Iniciar configuração…** (`debug.startConfiguration`, em **Executar ▸ Iniciar
e anexar**) lista as configurações do `.vscode/launch.json` do projeto, ou
do mais próximo acima do arquivo ativo, e os [compostos](#compounds) dele, e
inicia a que você escolher como o VS Code faria. Uma configuração iniciada enquanto uma
sessão roda é depurada ao lado dela, em uma sessão própria
([Várias sessões](#several-sessions)). Digite para filtrar a lista; a configuração que você iniciou por último
aparece primeiro. Sem `launch.json`, a barra de status avisa.

| `type` | Depurador |
| --- | --- |
| `lldb`, `codelldb` | CodeLLDB, para Rust, C ou C++. O campo `cargo` dele executa o Cargo primeiro e depura o programa que o Cargo compilou |
| `gdb` | O modo de adaptador de depuração do próprio GDB (GDB 14 ou posterior); anexa por `pid` |
| `cppdbg` | GDB, ou CodeLLDB quando `MIMode` é `lldb`; anexa por `processId` |
| `go` | Delve, com `exec` para um programa que você mesmo compilou; `"mode": "remote"` com uma `port` anexa a um Delve headless ([Anexar a um programa Go remoto](#attach-to-a-remote-go-program)) |
| `debugpy`, `python` | debugpy; um attach se conecta ao endereço `connect` dele |
| `node`, `pwa-node` | vscode-js-debug; um attach se conecta ao `address` e à `port` dele |
| `java` | o depurador Java: `mainClass`, `projectName`, `args`, `vmArgs`, `cwd` e `env`; ele não consegue anexar (use [Depurar: Anexar](/docs/debugging#commands-and-menus)) |
| `coreclr` | netcoredbg, sendo `program` o assembly compilado; anexa por `processId` |
| `rdbg` | rdbg, com `useBundler` para `bundle exec`; um attach se conecta a uma `debugPort` local |
| `php` | PHP Debug; sem um `program`, ele escuta o Xdebug |
| `bashdb` | Bash Debug, que inicia um script sob o bashdb; ele não consegue anexar |
| `lua-local` | [Local Lua Debugger](/docs/lua#debugging), que inicia o `program` dele (`lua` e `file`) com os `args` dele; ele não consegue anexar |
| `PowerShell` | [PowerShell Editor Services](/docs/powershell#debugging), que inicia um `script` (um arquivo ou um comando) com os `args` dele; ele não consegue anexar |
| `chrome`, `msedge`, `pwa-chrome`, `pwa-msedge` | vscode-js-debug controlando um [navegador](/docs/javascript-typescript#debugging-in-a-browser): um launch precisa de uma `url` ou de um `file`; um attach se conecta à `port` dele |
| `firefox` | vscode-firefox-debug controlando o [Firefox](/docs/javascript-typescript#debugging-in-a-browser), iniciado ou anexado |
| `mix_task` | [ElixirLS](/docs/elixir#debugging), que executa uma `task` do Mix com os `taskArgs` dela; ele não consegue anexar |

Um [adaptador de depuração próprio](/docs/debugging-adapters#debug-adapters-of-your-own) também é usado pelo
`type` dele. Qualquer outro tipo, como o `dotnet` do C# Dev Kit ou o `dart` da
extensão do Dart, é recusado com uma mensagem; Dart e Flutter iniciam a partir de
[Iniciar / Continuar](/docs/dart#debugging) no lugar.

O arquivo é lido como o VS Code o lê: comentários e vírgulas finais são permitidos,
e as partes `linux`, `osx` e `windows` de uma configuração valem nesse sistema,
mescladas ao resto (um `env` nas duas tem as variáveis das duas). Um
`envFile` (sintaxe `.env`) é lido quando a sessão começa, depois da
`preLaunchTask`, e as variáveis dele são adicionadas ao `env`, que prevalece onde os dois
definem a mesma, qualquer que seja o depurador que executa a configuração. Uma configuração
`attach` para Python ou Node.js é enviada como está escrita, então os
`pathMappings`, `localRoot`/`remoteRoot`, `justMyCode` ou `skipFiles` dela valem.

- **Variáveis:** `${workspaceFolder}`, `${file}` e o resto da família `${file…}`,
  `${relativeFile}`, `${lineNumber}`, `${selectedText}`, `${env:NAME}`,
  `${userHome}` e `${pathSeparator}` são preenchidas. `${input:id}` pede
  o valor dela uma vez por início, como uma lista para escolher (`pickString`) ou um prompt
  (`promptString`), antes de qualquer coisa rodar. `${command:…}` e `${config:…}` indicam
  comandos e configurações do próprio VS Code, então são recusadas com uma mensagem.
- **`preLaunchTask`:** uma tarefa do `.vscode/tasks.json` que é um comando `shell` ou
  `process` roda primeiro, no console de depuração, depois que o Editora salva os
  arquivos editados da pasta. O comando é código da própria pasta, então em uma pasta
  em que você não confiou ele primeiro pede que você
  [confie na pasta](/docs/trusted-folders), indicando o comando;
  recusar não executa nada. **Reiniciar** executa a tarefa de novo. Ela roda na
  pasta que o `options.cwd` dela indica, com o `options.env` dela, e um `${input:…}`
  que ela usa também é perguntado. Qualquer outro tipo de tarefa, ou uma com `dependsOn`,
  não é executado: a barra de status pede que você a execute antes. Nem uma
  tarefa em segundo plano (`isBackground`, um watcher ou um servidor), que nunca termina:
  inicie-a você mesmo e depois inicie a sessão.
- **`postDebugTask`:** uma tarefa do `tasks.json`, dos mesmos tipos, que roda
  quando a sessão termina, no console de depuração depois da saída do programa.
  **Reiniciar** a executa antes da `preLaunchTask` e da nova execução, como faz o VS Code,
  e executa de novo mesmo quando a tarefa falha.
- **`serverReadyAction`:** o Editora observa a saída do programa à procura do
  endereço do servidor e, na primeira vez que o vê, abre o endereço ou
  o depura:

  ```json
  {
    "name": "Server", "type": "node", "request": "launch",
    "program": "${workspaceFolder}/server.js",
    "serverReadyAction": { "action": "debugWithChrome", "killOnServerStop": true }
  }
  ```

  - `pattern`: uma expressão regular procurada em cada linha de saída, sem
    diferenciar maiúsculas de minúsculas, com os códigos de cor removidos. É `listening on.* (https?://\S+|[0-9]+)`
    quando você a omite, o que casa com "listening on port 3000" e
    "Now listening on: https://localhost:5001".
  - `uriFormat`: o endereço formado com o que o primeiro grupo do padrão capturou,
    com `%s` no lugar dele. Um número de porta dá `http://localhost:%s` e
    um endereço dá ele mesmo. Um padrão sem grupo usa o `uriFormat` como está.
  - `action`: `openExternally` (o padrão) abre o endereço no seu
    navegador. `debugWithChrome` e `debugWithEdge` o abrem no Chrome ou no Edge
    sob o depurador, em uma sessão ao lado da do servidor, com `webRoot`
    (a pasta do espaço de trabalho, a menos que você a defina) para os scripts da página.
    `startDebugging` inicia outra configuração: a chamada `name`, ou
    a dada como `config`.
  - `killOnServerStop`: quando a sessão do servidor termina, a sessão que o
    endereço iniciou também para.

  O console de depuração diz o que foi feito com o endereço. A saída do programa
  é observada só no console de depuração: um programa que você executa em uma aba do Terminal
  ([entrada do programa](/docs/debugging#program-input-in-the-debug-console)) não é observado.

## Compostos

Um composto inicia várias configurações juntas, cada uma em uma sessão
própria ([Várias sessões](#several-sessions)), na ordem em que ele as lista: um
servidor e o cliente dele, por exemplo. Ele vem do `.vscode/launch.json` do projeto,
ou das configurações de execução salvas do próprio projeto.

Um **composto do launch.json** é uma entrada `compounds`, lida como o VS Code a lê.
**Depurar: Iniciar configuração…** o lista ao lado das configurações, como
*composto · 2 configurações*:

```json
{
  "version": "0.2.0",
  "configurations": [
    { "name": "Server", "type": "debugpy", "request": "launch", "program": "${workspaceFolder}/server.py" },
    { "name": "Client", "type": "debugpy", "request": "launch", "program": "${workspaceFolder}/client.py" }
  ],
  "compounds": [
    { "name": "Server and client", "configurations": ["Server", "Client"], "stopAll": true }
  ]
}
```

- `configurations`: as configurações que ele inicia, pelo nome.
- `preLaunchTask`: uma tarefa que roda uma vez, antes de qualquer uma delas. A
  `preLaunchTask` própria de cada configuração ainda roda antes dessa configuração.
- `stopAll`: parar uma sessão do composto para todas.

Um `${input:…}` que várias das configurações dele usam é perguntado uma vez. Quando um
composto indica uma configuração que não está no arquivo, nada inicia, e a
barra de status indica a que falta.

Um **composto de configurações de execução** depura juntas as
[configurações de execução](/docs/run-debug#run-configurations) salvas do projeto. **Depurar: Editar
compostos…** (`debug.editCompounds`, em **Executar ▸ Iniciar e anexar**) abre a
janela **Compostos**: os compostos do projeto à esquerda e, para o
selecionado, o **Nome** dele, as **Configurações de execução a depurar juntas** para marcar,
e **Parar uma para todas**. **Adicionar** (`debug.addCompound`) cria um composto, **Remover**
o exclui, e **Depurar** o inicia. Cada alteração é salva enquanto você a faz, com
o projeto. As configurações marcadas iniciam na ordem em que as configurações de
execução estão listadas, cada uma depurada como **Depurar uma configuração de execução
salva** a depura, então cada uma precisa ser de um tipo que pode ser depurado (veja
[O que uma configuração pode iniciar](/docs/run-debug#what-a-configuration-can-launch)).

![A janela Compostos: um composto chamado Server and worker à esquerda; à direita o Nome dele, a lista Configurações de execução a depurar juntas com API server e Restock worker marcados e Web client e Price check não, Parar uma para todas marcado, e os botões Adicionar, Remover, Depurar e Fechar](/screenshots/docs/debug-compounds.png "Um composto de duas configurações de execução salvas, criado em Depurar: Editar compostos….")

**Depurar: Iniciar composto…** (`debug.startCompound`, em **Executar ▸ Iniciar e anexar**) lista
os dois tipos, primeiro os do próprio projeto. Digite para filtrar; **Novo composto…**, no fim
da lista, abre a janela Compostos em um novo.

As sessões de um composto compilam ao mesmo tempo. Quando o composto para
todas elas, **Parar** em qualquer uma das sessões dele para todas as que ainda rodam.
**Parar todas** para todas as sessões, de composto ou não, e um programa que termina
sozinho encerra só a própria sessão.

## Anexar a um processo

**Depurar: Anexar a um processo…** (`debug.attachToProcess`, em **Executar ▸ Iniciar e
anexar**) lista os programas Java, Node.js, Python, Go, Rust, C e C++
em execução nesta máquina com o seu usuário, para você se anexar a um sem digitar o endereço dele.
Também é a última linha, *Um programa desta máquina…*, da
[lista Anexar](/docs/java#starting-a-java-session) que um arquivo Java mostra depois que o projeto já
se anexou antes. Digite para filtrar a lista. Os programas que esperam um
depurador vêm primeiro:

- uma **JVM** iniciada com o agente JDWP como servidor em uma porta fixa, como
  `-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=5005` (ou
  `-Xrunjdwp:…`). Não é possível se anexar a uma JVM iniciada com `server=n` ou `address=0`;
- um **Node.js** iniciado com `--inspect`, `--inspect-brk` ou `--inspect-wait`
  (porta 9229, a menos que ele indique outra);
- um programa **Python** iniciado sob o debugpy com
  `python -m debugpy --listen 5678 app.py`;
- qualquer programa **Go**, no Linux e no macOS. O Delve se anexa a ele pelo id do
  processo, então não precisa de nenhuma flag; o Editora reconhece um programa Go lendo o
  executável dele;
- um programa **Rust**, **C** ou **C++** compilado com informações de depuração, no
  Linux. O CodeLLDB se anexa a ele pelo id do processo. O Editora distingue um programa Rust
  de um C ou C++, listado como *Nativo (C, C++)*, lendo o
  executável dele. Um programa compilado sem informações de depuração não é listado.

Cada linha indica a classe principal, o jar, o script ou o programa e o id do processo, e
abaixo deles o tipo de programa e onde ele escuta, como *Java · à escuta
em localhost:5005*, *Go · o Delve anexa-se pelo id do processo* ou *Nativo (C, C++) ·
o CodeLLDB anexa-se pelo id do processo*. Um programa desses tipos que foi iniciado sem depuração também é
listado, com aquilo com que iniciá-lo: *não iniciado para depuração
(inicie-o com --inspect)*. Escolher uma dessas linhas diz o mesmo na barra de status
e não anexa nada. Sem nenhum desses programas rodando, a lista avisa.

![A lista Anexar a um processo sobre Main.java: com.example.inventory.InventoryServer (pid 11), Java · à escuta em localhost:5005; server.js (pid 13), Node.js · à escuta em localhost:9229; worker.py (pid 15), Python · à escuta em localhost:5678; depois com.example.inventory.ReportJob (pid 12) e watch.js (pid 14), não iniciados para depuração, cada um com aquilo com que iniciá-lo](/screenshots/docs/debug-attach-to-process.png "Anexar a um processo: os programas que esperam um depurador vêm primeiro, depois os iniciados sem depuração.")

Escolher um programa que está escutando anexa o depurador certo a ele e abre a
janela Depurar. **Parar** desanexa: o programa continua rodando, e você pode se anexar
de novo.

- **Java** se anexa do jeito que [Anexar a um programa em execução](/docs/java#starting-a-java-session)
  faz, por um arquivo Java do projeto do programa: a aba ativa, se for
  um, senão a primeira aba Java aberta. Sem nenhum arquivo Java aberto, a barra de status
  pede que você abra um, já que o depurador encontra as classes do programa por meio
  dele. O endereço é adicionado à lista Anexar do projeto, então
  **Depurar: anexar novamente** volta a ele.
- **Node.js** se anexa pelo vscode-js-debug, como
  [Anexar a um programa em execução](/docs/javascript-typescript#debugging) faz.
- **Python** se conecta ao debugpy dentro do programa, então o Editora não precisa
  de um debugpy próprio. Ainda não é possível se anexar a um programa que escuta só em outro endereço de rede
  desta máquina, e não em `localhost`.
- **Go** anexa o [Delve](/docs/go#debugging) ao processo, com os pontos de interrupção
  dos arquivos Go do projeto. No Linux, um depurador só pode se anexar a um programa que
  ele não iniciou quando `kernel.yama.ptrace_scope` é 0, o que muitas
  distribuições não definem como padrão; `sudo sysctl kernel.yama.ptrace_scope=0`
  o define até a próxima reinicialização. Não no Windows.
- **Rust, C e C++** anexam o [CodeLLDB](/docs/rust#debugging) ao processo pelo
  id do processo. A mesma configuração de `ptrace_scope` se aplica. Um programa do macOS guarda as informações de depuração
  fora do executável, então não é listado ali.

## Anexar a um programa remoto

**Depurar: Anexar a um programa remoto…** (`debug.attachRemote`, também em **Executar ▸
Iniciar e anexar**) depura um programa C, C++ ou Rust que roda em outra
máquina, em um contêiner ou em uma placa sob um servidor de depuração: inicie-o lá
com `gdbserver :2345 ./app` (ou `lldb-server gdbserver :2345 ./app`). O Editora
pede o endereço do servidor, como `board:2345` (só uma porta significa esta
máquina), depois o programa aqui: o mesmo build, com os símbolos de depuração dele,
para que o depurador conheça as funções e as linhas de código-fonte dele. Por último, quando o programa
foi compilado em outra pasta lá, como `/build/app` em um contêiner,
informe essa pasta, e deixe em branco quando os caminhos forem os mesmos: o depurador
então a mapeia para o seu projeto (ou para a pasta do programa) para que os seus pontos de interrupção
se vinculem e cada parada abra o arquivo aqui. As respostas são oferecidas de novo na
próxima vez.

C e C++ se anexam com o depurador escolhido para eles em **Configurações →
Depuração** (CodeLLDB ou GDB); Rust com o CodeLLDB. O servidor segura o
programa antes da primeira instrução: o Editora o deixa continuar até os seus
pontos de interrupção em vez de mostrar essa parada. **Parar** encerra o programa, e o
servidor junto com ele.

Uma configuração `cppdbg` do [launch.json](#launchjson-configurations) com
`miDebuggerServerAddress`, ou um attach `gdb` com um `target`, se anexa do
mesmo jeito, como no VS Code. O `sourceFileMap` dela mapeia as pastas, tanto no GDB quanto no
CodeLLDB (uma configuração `lldb` tem o `sourceMap` próprio do CodeLLDB):

```json
"sourceFileMap": { "/build/app": "${workspaceFolder}" }
```

## Anexar a um programa Go remoto

**Depurar: Anexar a um Delve remoto…** (`debug.attachRemoteGo`, também em **Executar ▸
Iniciar e anexar**) depura um programa Go que roda sob o servidor headless do Delve
em outra máquina, em um contêiner ou nesta. Inicie-o lá com:

```sh
dlv debug --headless --listen=:2345 --accept-multiclient ./cmd/app
```

`dlv exec --headless … ./app` executa um binário que você compilou (com
`-gcflags="all=-N -l"` para o melhor passo a passo), e
`dlv attach --headless … <pid>` pega um programa que já está rodando. O Editora pede o endereço do
servidor, como `box:2345` (só uma porta significa esta máquina). Quando o
programa foi compilado a partir de outra pasta lá, como `/app` em um
contêiner, informe essa pasta em seguida, e deixe em branco quando os caminhos forem os
mesmos: o Delve então mapeia os arquivos do seu projeto para essa pasta e de volta, para que os seus
pontos de interrupção se vinculem e cada parada abra o arquivo aqui. As duas respostas são oferecidas
de novo na próxima vez. O Editora não precisa de um Delve próprio para isso: ele fala com
o servidor.

O Delve mantém o programa esperando até você se anexar; então ele continua até os seus
pontos de interrupção. **Parar** retira os seus pontos de interrupção, deixa o programa continuar e
desanexa. Com `--accept-multiclient` o servidor permanece, então você pode se anexar
de novo mais tarde; sem isso, o servidor termina quando você para, e encerra um programa que ele
iniciou (`dlv debug`, `dlv exec`) junto.

Uma configuração `go` do [launch.json](#launchjson-configurations) com
`"mode": "remote"`, uma `port` e, se não for esta máquina, um `host`,
se anexa do mesmo jeito, como no VS Code; o `substitutePath` dela mapeia as pastas:

```json
{
  "name": "Container",
  "type": "go",
  "request": "attach",
  "mode": "remote",
  "host": "127.0.0.1",
  "port": 2345,
  "substitutePath": [{ "from": "${workspaceFolder}", "to": "/app" }]
}
```

## Abrir um core dump

**Depurar: Abrir core dump…** (`debug.openCoreDump`, também em **Executar ▸ Iniciar e
anexar**) abre o arquivo core que um programa **Go**, **C**, **C++** ou **Rust**
deixou ao travar, ou um feito com `gcore`, como fazem o GoLand e o CLion. Escolha
o arquivo core; no Linux o programa de que ele é a memória está indicado dentro do
core, então o Editora o encontra. Caso contrário, ou quando o programa foi movido desde então,
o Editora pede o programa também. Um core Go abre no [Delve](/docs/go#debugging),
os outros no [CodeLLDB](/docs/rust#debugging).

A sessão abre parada onde o programa travou, com o sinal na
linha de estado da janela Depurar, como *Core dump: SIGSEGV…*. A parada mostra o
primeiro quadro no código do próprio programa, não o quadro do runtime ou da biblioteca C
que levantou o sinal, então a linha desenhada como o travamento é a sua linha. Todas as
threads estão ali com a pilha de chamadas e as variáveis delas, e
[avaliar](/docs/debugging-values#evaluating-expressions), as [inspeções](/docs/debugging-values#watches), a
[visualização Threads](/docs/debugging-threads#threads-view) e o [Despejo de threads](/docs/debugging-threads#thread-dump) funcionam como em qualquer
parada.

Um core é a memória de um programa que terminou, então ele não pode rodar: Continuar,
os passos, Executar até o cursor, Saltar para a linha, Reiniciar frame e Retomar thread ficam
desativados, e as dicas deles e a paleta de comandos dizem por quê. Uma
[configuração do launch.json](#launchjson-configurations) que abre um core, como
o `"mode": "core"` do Delve, é tratada do mesmo jeito.

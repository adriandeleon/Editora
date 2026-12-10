---
title: Arquivos remotos (SFTP)
description: "Edite arquivos em um host SSH e execute ali o Git, builds, servidores de linguagem e depuradores, em um contêiner ou no WSL."
source: 7f8a20a4bcd7
---

O Editora pode editar arquivos em um host remoto por **SSH/SFTP**. Uma pasta
remota abre como projeto em uma janela própria, e a partir dela a edição, o
realce de sintaxe, a pesquisa, os marcadores, as notas e a visualização
funcionam pela rede. Salvar grava direto de volta, sem diálogo quando a cópia do
servidor não mudou. Se ela mudou desde que você abriu ou salvou o arquivo pela
última vez, o Editora pergunta antes de sobrescrevê-la.

Em um host que você autoriza a executar comandos, as ferramentas que o Editora
aciona rodam **nesse host**, pela mesma conexão SSH: o Git e o `gh`, o ripgrep, builds, testes e
Executar, as [ferramentas externas](/docs/external-tools), os servidores de
linguagem, os depuradores e a vigilância de alterações externas. Veja
[O que funciona remotamente, e o que não](#what-works-remotely-and-what-doesnt).

Um projeto nesta máquina também pode ter as suas ferramentas executadas em
outro lugar enquanto você edita os arquivos aqui: em um contêiner Docker ou
Podman em que a pasta está montada (veja
[Ferramentas em um contêiner](#tools-in-a-container)) ou, no Windows, na
distribuição do WSL em que a pasta está (veja
[Ferramentas no WSL (Windows)](#tools-in-wsl-windows)).

Ou o projeto fica nesta máquina e só os seus programas rodam em um host: uma
[implantação](/docs/deployments) copia o que mudou para uma pasta lá antes de
cada execução e depois executa, compila e depura o programa nessa cópia.

## Conectar

| Ação | Comando |
| --- | --- |
| Conectar a um host | `remote.connect` |
| Gerenciar conexões salvas | `remote.manageConnections` |
| Abrir um arquivo remoto por URI | `remote.openFile` |
| Desconectar | `remote.disconnect` |

![O diálogo Conectar ao SFTP sobre o editor, com os campos Servidor, Porta, Usuário, Autenticação, Arquivo de chave, Segredo e Caminho](/screenshots/docs/remote-connect.png "Conectar a um host por SFTP.")

`remote.connect` (*Remoto: Conectar ao SFTP…*) abre um formulário com host,
porta, usuário, o método de login e a pasta a abrir (em branco é a pasta
pessoal). O formulário não tem campo de senha: uma senha, a frase secreta de uma
chave ou um código 2FA é pedido durante o login, quando o servidor ou a chave
precisa dele (veja [Autenticação](#authentication)). Se der certo, a pasta
remota abre como um [projeto em uma janela própria](#remote-folders-as-projects),
com a janela de ferramentas Projeto mostrando a sua árvore. A janela a partir da
qual você conectou fica como estava. Com os projetos desligados
(Configurações → Espaço de trabalho), a pasta é montada como a árvore do
projeto da janela atual. As conexões são lembradas em
`connections.json`.

### Hosts da sua configuração SSH

Quando o `~/.ssh/config` nomeia hosts, o formulário tem um botão **Do ssh config**
que os lista: cada nome de host único de uma linha `Host`, na ordem do arquivo (padrões
como `*.example.com` ficam de fora). Escolha um, ou digite um nome que a
configuração conheça, e o formulário mostra abaixo dos campos o que a
configuração diz sobre ele, como
`From ~/.ssh/config: HostName … · ProxyJump … · IdentityFile …`, e preenche o
**Usuário** e a **Porta** dele até você digitar nesses campos.

Depois, o login segue a configuração como o `ssh` faz:

- **HostName**, **Port** e **User** decidem para onde ele vai e como quem.
- **ProxyJump** conecta primeiro pelo host de salto. A chave do host de salto
  também é verificada no `known_hosts`, e é perguntada da mesma forma se for
  nova.
- As chaves **IdentityFile** são oferecidas por um login Automático, antes das
  chaves padrão; **IdentitiesOnly yes** deixa as chaves padrão de fora.
- **IdentityAgent** escolhe o [agente SSH](#ssh-agent).
- As linhas **Include** são seguidas, inclusive com globs (`Include conf.d/*`, também
  no Windows). Um nome relativo fica em `~/.ssh`, e os arquivos de um glob são
  lidos em ordem de nome.

As seções `Match` são ignoradas, já que o Editora não consegue avaliar as suas
condições, e o restante do arquivo é lido; as opções definidas só em uma seção `Match` não
se aplicam. `ProxyCommand` não é suportado. Uma configuração que não pode ser lida de forma alguma é
ignorada, e a conexão segue como se não houvesse nenhuma. O arquivo, e cada
arquivo que ele inclui, é lido de novo quando muda.

![O formulário Conectar ao SFTP sobre shelf.py: o host staging escolhido no menu Do ssh config, Porta 2222 e Usuário ada preenchidos a partir da configuração, login Automático (como o ssh), Caminho /srv/shelf e, abaixo dos campos, a linha Do ~/.ssh/config: HostName staging.example.com · IdentityFile /home/ada/.ssh/id_ed25519](/screenshots/docs/remote-ssh-config.png "Um host do ~/.ssh/config: o formulário mostra o que a configuração diz sobre ele.")

### Quando uma conexão falha

Uma conexão que falha diz por quê, em um diálogo com conselhos e a mensagem
original:

- **Não foi possível chegar a** o host: o nome não existe, nada está escutando
  na porta, ou não há rota a partir desta rede.
- O host **não respondeu a tempo**.
- **A chave de host de** o host **mudou**: veja
  [Verificação da chave de host](#host-key-verification).
- O host **não aceitou o início de sessão**: nenhuma das formas tentadas foi
  aceita.

Qualquer outra coisa mostra **Não foi possível conectar a** o host, com a
mensagem do servidor. Cancelar uma pergunta do login, ou recusar a chave de um
host novo, só mostra **Início de sessão em** o host **cancelado** na barra de
status.

**Desconectar** fecha todas as conexões da janela, não só a montada, e fecha a
própria conexão SSH em vez de só o seu canal de arquivos. Quando há abas
remotas com alterações não salvas, ele as nomeia e pergunta antes; as abas
continuam abertas, mas não podem ser salvas até você reconectar.

## Pastas remotas como projetos

Uma pasta remota é um projeto como um local: ela aparece com os seus outros
projetos no alternador de projetos (`project.switch`) e tem a sua própria janela,
as suas próprias abas e disposição salvas e a sua própria
[confiança](/docs/trusted-folders). Uma pasta em um servidor e uma pasta local
com o mesmo caminho são confiadas separadamente.

Conectar a uma pasta remota a partir de outra janela faz o login uma vez. A
janela do projeto assume
a conexão com a qual você acabou de fazer login, então uma senha ou frase
secreta é pedida uma vez, e um servidor que exige um código 2FA de uso único
precisa de apenas um. Fechar a janela a partir da qual você conectou deixa a
janela do projeto conectada. Só quando a janela a partir da qual você conectou
ainda tem abas abertas naquele host é que ela mantém a sua conexão, e a janela
do projeto então faz o login por conta própria.

Reabrir um projeto remoto, pelo alternador de projetos ou quando o Editora
restaura as suas janelas na inicialização, abre a janela dele e mostra o
formulário de conexão preenchido para o seu host, já que a sua senha ou frase
secreta nunca é armazenada. Até conectar, o painel Projeto mostra **Sem conexão
com** o host, com um botão **Reconectar**. As abas que você tinha abertas
voltam quando a conexão volta, com os seus cursores.

O mesmo painel aparece quando a conexão cai e depois de **Desconectar**. O
Editora pergunta ao servidor se ele ainda está lá a cada 30 segundos e desiste
depois de três perguntas sem resposta, então uma rede que derruba a conexão em
silêncio é notada em cerca de um minuto e meio, em vez de quando o tempo limite
de TCP do sistema disparar.

![Uma janela de projeto para a pasta remota shelf: a árvore do projeto lista os seus arquivos Python, test_shelf.py está aberto no editor com uma nuvem na aba, e a barra de status mostra SFTP e No Git](/screenshots/docs/remote-project.png "Uma pasta remota aberta como projeto em uma janela própria.")

## Sites salvos

Os sites salvos têm três superfícies além do seletor da paleta:

- Uma janela de ferramentas **Sites remotos** (`tool.remote`; `M-g r` no mapa de teclas do Emacs) que lista todos os sites
  salvos, com Novo, Ligar e Remover.
- Uma página **Configurações → Remoto** (`remote.settings`) para adicionar,
  editar e remover sites: rótulo, host, porta, usuário, método de autenticação e
  caminho da chave, e, em **Este host**, se o host pode
  [executar comandos](#allowing-a-host-to-run-commands) e quais comandos de
  ferramentas usar lá.
- Uma lista de conexão rápida **Sites remotos** na
  [página de boas-vindas](/docs/workspace).

Escolher um site abre o formulário de conexão preenchido. Uma senha ou frase
secreta de chave é pedida em cada login que precisa dela, e nunca é armazenada.

Na página de Configurações, cada campo é salvo quando você sai dele ou
pressiona Enter; não há botão Salvar. Um valor que não pode funcionar deixa o
campo vermelho, com o motivo na dica, e o site mantém os seus últimos valores
válidos até você corrigi-lo:
**Porta** aceita um número de 1 a 65535 (em branco significa 22), **Servidor**
aceita só o nome ou o endereço do servidor (sem espaços, sem `user@`, sem porta e sem `sftp://`),
e **Usuário** não aceita espaços, `@` nem `:`. Um **Arquivo de chave** escrito como
`~/.ssh/...` é salvo com a sua pasta pessoal preenchida, e **Procurar…** abre
em `~/.ssh`. Um arquivo de chave que não pode ser lido recebe um aviso, mas é
mantido, já que a chave pode estar em uma unidade que ainda não foi montada.
**Conectar…** salva o que foi digitado e abre o formulário de conexão do site
selecionado. **Remover** pergunta
**Excluir “*site*”?** antes; Cancelar é o botão padrão.

## Autenticação

A opção **Autenticação** do formulário decide o que o login pode usar:

- **Automático (como o ssh)**, o padrão, faz o login como o `ssh` faz: primeiro as
  chaves que o seu [agente SSH](#ssh-agent) armazena, depois as chaves `IdentityFile`
  que o `~/.ssh/config` nomeia para o host, depois as chaves padrão em `~/.ssh` que
  existem (`id_ed25519`, `id_ecdsa`, `id_rsa`, a menos que a configuração diga
  `IdentitiesOnly yes`), e então uma senha ou as perguntas do próprio
  servidor, se o servidor as oferecer.
- **Arquivo de chave privada** oferece só essa chave: nada de agente nem de
  outro arquivo de chave. Um servidor que pede um código 2FA depois da chave
  continua recebendo as suas perguntas.
- **Senha** faz o login com uma senha e as perguntas do próprio servidor, e não
  oferece chave alguma.

Os segredos nunca são armazenados, só os detalhes da conexão (host, usuário,
último caminho e qual método usar). Uma senha ou frase secreta que você digita
nunca é gravada no disco, e ela e as chaves são descartadas da sessão SSH assim
que o login termina.

Chaves de todos os tipos que o `ssh-keygen` gera funcionam, ed25519 (o padrão dele) inclusive, e
também funciona um servidor que oferece só uma chave de host ed25519.

### Perguntas durante um login

O que um login precisa é pedido em um diálogo **Iniciar sessão**, no momento em
que o servidor ou a chave precisa, como o `ssh` pergunta no terminal:

- **Senha de** *user@host*, quando o servidor quer uma senha.
- **Frase-passe da chave** *arquivo*, só quando uma chave se revela
  criptografada e está prestes a ser usada.
- As perguntas do próprio servidor, como um código 2FA ou de uso único ou uma
  resposta do Duo, com as palavras dele, cada uma no seu campo. Uma resposta fica
  oculta enquanto você digita, a menos que o servidor diga que ela pode ser
  mostrada.

Uma resposta que não é aceita é pedida de novo, e o diálogo diz **Não foi
aceito. Tente novamente.** Só a mesma pergunta feita de novo conta como nova
tentativa: um servidor que pergunta em rodadas (uma senha, depois um código)
mostra a pergunta do código como uma nova. Uma senha e a frase secreta de cada
chave têm três tentativas. Cancelar uma frase secreta pula essa chave e o login
segue com a próxima forma de entrar. Cancelar uma senha ou uma pergunta do
servidor encerra o login, e só a barra de status diz isso. Uma pergunta sem
resposta por dois minutos conta como cancelada, e o seu diálogo se fecha; a
pergunta sobre a chave de host faz o mesmo. Um servidor que pede uma senha nova
porque a antiga expirou não é suportado: o login falha.

O tempo que você leva para responder, incluindo a pergunta sobre a chave de
host e o toque em uma chave de segurança, não conta para o tempo limite do
login, então um código lido em um celular não faz a conexão expirar.

### Agente SSH

Um login Automático usa as chaves que o seu agente SSH armazena, antes de
qualquer arquivo de chave:
`ssh-agent`, 1Password, Secretive, gpg-agent ou o agente OpenSSH do Windows.
Assim, uma chave em uma chave de segurança (FIDO) ou em um smartcard, ou uma
armazenada em um gerenciador de senhas, faz o login, e uma chave que o agente
desbloqueou não precisa de frase secreta. Esperar o toque em uma chave de
segurança ou a aprovação de um gerenciador de senhas não faz o login expirar.

O agente é encontrado como o `ssh` o encontra:

1. O `IdentityAgent` do host no `~/.ssh/config`, quando ele nomeia um: um caminho de
   socket (pode começar com `~` e usar `%d` para a sua pasta pessoal e `%u` para
   o seu nome de usuário), `SSH_AUTH_SOCK`, ou uma variável como `$MY_AGENT_SOCK`.
   `IdentityAgent none` desliga o agente para aquele host.
2. Senão, `$SSH_AUTH_SOCK`.
3. Senão, no Windows, o pipe do agente OpenSSH
   (`\\.\pipe\openssh-ssh-agent`), que o 1Password também pode servir.

Um agente que não está rodando é ignorado em silêncio, e o login segue com os
arquivos de chave. Quando um login Automático passa por um host de salto `ProxyJump`,
o login no host de salto também usa o agente. Os logins por Arquivo de chave
privada e por Senha nunca consultam o agente, e o agente nunca é encaminhado ao
servidor.

## Verificação da chave de host

O Editora verifica a chave de host do servidor em `~/.ssh/known_hosts`, o
arquivo padrão que o `ssh` usa, então um host que você já aceitou no terminal
conecta sem perguntar. Os nomes de host são comparados como o `ssh` os compara,
sem diferenciar maiúsculas de minúsculas, incluindo as entradas com hash. Esse é o único arquivo lido: um `UserKnownHostsFile`
na sua configuração SSH e o `ssh_known_hosts` do sistema não são, então um host
conhecido só ali pergunta uma vez. Um host ao qual você nunca se conectou
mostra a sua impressão digital e pergunta antes
(**Chave de host desconhecida**); **Ligar** salva a chave no `known_hosts`, para que você
não seja perguntado de novo, e recusar encerra a conexão com apenas uma nota na
barra de status. Por um `ProxyJump`, a chave do host de salto é verificada da mesma forma.

Um host cuja chave **mudou** é recusado de imediato, sem nenhum botão para
deixá-lo passar, já que uma chave alterada é exatamente a aparência de uma
tentativa de falsificação. O erro diz isso e dá o comando que remove a entrada
antiga
(`ssh-keygen -R host`, ou `ssh-keygen -R [host]:port` para uma porta diferente de
22) para quando o servidor foi reinstalado ou a sua chave foi trocada de propósito.

![A pergunta Chave de host desconhecida: a autenticidade do host staging.example.com não pode ser estabelecida, a impressão digital da sua chave ssh-ed25519, o conselho de compará-la com a do servidor antes de conectar, e os botões Cancelar e Ligar](/screenshots/docs/remote-host-key.png "A primeira conexão a um host pergunta sobre a sua chave.")

## O que funciona remotamente, e o que não

Os recursos de arquivo sempre funcionam em uma pasta remota: edição, realce,
localizar e substituir, Localizar em arquivos, marcadores, notas, visualização
e PDF ou impressão. Os arquivos recentes mantêm os arquivos remotos e os
reabrem assim que a conexão está aberta.

Tudo o que executa um programa precisa da permissão do host para executar
comandos. Quando um host a tem, essas ferramentas rodam **no host**, com a conta
com a qual você entrou, cada uma no seu próprio canal da mesma conexão SSH. Nada
é instalado lá.

### Permitir que um host execute comandos

Na primeira vez que você abre uma pasta em um host, o Editora pergunta uma vez:
**Executar comandos em** o host? A pergunta nomeia o host e a conta, e diz que o
servidor de linguagem Java guarda o seu índice em `~/.cache/editora` lá.

- **Permitir** é lembrado para aquele host (usuário, host e porta), junto com
  os sites salvos.
- **Agora não** é respeitado até você reiniciar o Editora; os recursos de
  arquivo continuam funcionando.

Para retirar a permissão de um host, abra **Configurações → Remoto**
(`remote.settings`), escolha o site e desmarque **Permitir executar comandos neste
host** em **Este host**. É também ali que você pode permitir um host a que
respondeu Agora não. As alterações chegam a todas as janelas abertas de uma vez:
o Git, os servidores de linguagem e a vigilância de alterações externas iniciam
ou param conforme o caso.

Remover um site em Configurações → Remoto oferece também esquecer a permissão
do host (**Esquecer também que o Editora pode executar comandos em** o host,
marcado), quando o host foi permitido e nenhum outro site salvo o usa; conectar
de novo então pergunta antes. Remover um site pela janela de ferramentas Sites
remotos, ou deixar essa caixa desmarcada, mantém a sua resposta e os comandos de
ferramentas, então adicioná-lo de novo não pergunta outra vez nem os perde.

O interruptor para todos os hosts é **Executar comandos no host remoto** em
Configurações → Remoto, abaixo dos sites salvos, e também **Remoto: Alternar a
execução de comandos no host**
(`remote.toggleExecution`). Ele fica ligado por padrão; desligado, nenhum host
executa nada, seja o que for que tenha sido permitido, e a seção **Este host**
de cada site fica esmaecida. Religá-lo com uma pasta remota aberta
pergunta sobre aquele host se ele ainda não foi permitido. O mesmo interruptor
cobre [contêineres](#tools-in-a-container) e [distribuições do WSL](#tools-in-wsl-windows):
enquanto está desligado, as ferramentas de um projeto rodam nesta máquina.

O que a permissão cobre são as ferramentas que o Editora já aciona, listadas
abaixo, e o [Terminal](/docs/terminal#terminals-on-a-host-in-a-container-or-in-wsl),
que abre um shell no host quando você pede um. O Editora não inicia um agente
de IA no host. Ele só grava no host
onde essas ferramentas gravam, além de `~/.cache/editora` (o índice do servidor
de linguagem Java, o plugin java-debug e as classes compiladas para depuração).

### O que roda no host

| Recurso | Em um host que pode executar comandos |
| --- | --- |
| [Git](/docs/git) | Status, barras de alteração, log, blame, preparação (também de blocos isolados), commit, ramos, stashes, fetch / pull / push, clone e init, tudo pelo `git` do host com as credenciais do host. O fetch automático funciona como em um repositório local. O blame usa o `.git-blame-ignore-revs` do repositório, e as ações do Git da árvore do projeto em um repositório aninhado, submódulo ou worktree agem sobre esse repositório. |
| [GitHub](/docs/github) | O próprio `gh` do host, autenticado lá. Os links abrem no seu navegador local. |
| [Localizar em arquivos](/docs/navigation#find-in-files) | O ripgrep do host pesquisa a pasta com um único comando, quando *Usar ripgrep quando disponível* está ligado e o host tem `rg`. Caso contrário, cada arquivo é lido por SFTP. |
| Arquivos de [Pesquisar em todos os lugares](/docs/navigation#search-everywhere) | O host lista os arquivos do projeto, pulando os ignorados como em um projeto local. Não há símbolos para um projeto remoto. |
| [Execução, builds e testes](/docs/run-debug#running-on-a-remote-host) | Executar em um arquivo (um script de shell sob o interpretador que o seu shebang nomeia no host, um script Python sob a venv do projeto no host), uma classe principal, configurações de script / make / npm, com saída, entrada e Parar como localmente; e builds e execuções de testes do Maven, Gradle, npm, Cargo e Go, com saída e Parar (o console Saída não aceita entrada). A build Maven de uma classe principal roda no host e é transmitida para o console Executar. |
| [Servidores de linguagem](/docs/lsp) | Cada servidor roda no host: autocompletar, hover, diagnósticos, ir para a definição, renomear e o resto. Em uma pasta em que você não confia, os servidores que carregam a build do projeto esperam, como localmente ([detalhes](/docs/lsp#servers-that-load-a-projects-build)). |
| [Depuração](/docs/debugging) | Python (debugpy), JavaScript (vscode-js-debug) e Java (java-debug no `jdtls` do host). |
| [Terminal](/docs/terminal#terminals-on-a-host-in-a-container-or-in-wsl) | Um terminal de verdade no host, na pasta do projeto, com [integração com o shell](/docs/terminal#shell-integration). Abrir terminal aqui em uma pasta remota abre lá. Uma conexão perdida mantém o texto da aba e oferece Reconectar. |
| Alterações externas | A pasta do projeto é vigiada no host, então um `git pull` ou uma build lá atualiza a árvore do projeto, o Git, os servidores de linguagem e um arquivo aberto que mudou. Um host com `inotifywait` avisa na hora; os outros são verificados a cada poucos segundos. |

As ferramentas são as que o próprio `PATH` do host encontra. Quando ele encontra a errada,
ou nenhuma, defina o comando para aquele host em **Configurações → Remoto → Este host**:
**Git**, **GitHub CLI**, **ripgrep**, **Pasta do JDK**, **Maven**, **Node.js**,
**Python para Executar e testes**, **Python para depuração**, **Depurador
JavaScript (vscode-js-debug)**, **JAR do plugin java-debug** e **Servidores de
linguagem**, uma linha
`server = command` cada (por exemplo
`python = basedpyright-langserver --stdio`). Os comandos e caminhos são como o
host os conhece; uma alteração vale para o próximo comando ou servidor iniciado
lá. **Maven** é o `mvn` que uma build Maven naquele host executa quando o projeto não tem
wrapper; a resolução de classpath de Executar e a build antes de uma
inicialização também o usam, e gravam o classpath que resolvem em um arquivo no `/tmp` do host.
**Python para Executar e testes** é usado quando o projeto não tem venv no host
e nenhum interpretador foi escolhido para ele; deixado em branco, o `python3` do host normalmente
executa os arquivos Python (a ordem completa está em
[Executar em um host remoto](/docs/run-debug#running-on-a-remote-host)).
As configurações que nomeiam programas nesta máquina, como o seu comando Git
local ou o JDK padrão, nunca são enviadas a um host.

Os comandos rodam com o ambiente de login da conta: o `PATH` e a localidade do seu
shell de login, e cada variável que o seu perfil de login (`~/.bash_profile`,
`~/.zprofile` ou `~/.profile`) exporta, como `JAVA_HOME`, `MAVEN_OPTS`,
`GOPATH` ou as de um gerenciador de versões. As variáveis que pertencem à própria
sessão de login (o prompt, o histórico, `SSH_*`, a tela) ficam de fora.

### Ainda só locais

Estes só funcionam em arquivos nesta máquina, seja o que for que um host
permita:

- [Histórico local](/docs/local-history)
- o [cliente HTTP](/docs/http-client) e a
  [visualização em tempo real de HTML](/docs/html-live-preview): um arquivo
  HTML remoto não tem globo, e os comandos de visualização de HTML dizem que ele
  está em um host remoto
- *Mostrar no gerenciador de arquivos* e *Salvar como administrador*
- acompanhar um [arquivo de log](/docs/log-viewer) que cresce, aberto a partir
  do host; para acompanhar um em um host, use **Log: abrir fluxo de log…** com
  [Arquivo via SSH](/docs/log-viewer#live-logs-from-other-places)
- o `.editora/settings.json` confirmado de um projeto
- Ir para símbolo no projeto, que teria de ler todos os arquivos-fonte pela
  rede
- o servidor de linguagem do Astro, e a depuração de linguagens que não sejam
  Python, JavaScript e Java

### Hosts com que funciona

Os comandos remotos funcionam com servidores **OpenSSH**, no Linux e no macOS
(onde o Login remoto é um deles), e com o **dropbear**. O shell de login da
conta precisa ser um shell POSIX (`sh`, `bash`, `dash`, `zsh`); hosts Windows e
shells de login fish ou csh não são suportados. Parar encerra um programa junto
com tudo o que ele iniciou (no dropbear, quando o host tem `setsid`), e uma
conexão perdida também o encerra no host.

## Salvar

- **Salvar** grava de volta no servidor, perguntando antes quando a cópia do
  servidor mudou desde que você a abriu ou salvou pela última vez.
- Um arquivo **sem permissão de escrita** no servidor abre no
  [modo de visualização](/docs/editing#read-only-and-view-mode). Ele nunca é
  substituído em silêncio: Salvar pergunta antes, e o salvamento automático não
  o grava.
- **Salvar como** em uma aba remota grava uma **cópia local**, e a aba passa a
  ser esse arquivo local. Isso também funciona depois que a conexão caiu, então
  o trabalho remoto não salvo sempre pode ser preservado.
- Um arquivo remoto segue o [`.editorconfig`](/docs/editorconfig) acima dele no
  host, charset incluído, como um arquivo local. Sem um, um arquivo em uma
  codificação diferente de UTF-8 precisa ter a sua
  [codificação escolhida](/docs/workspace#file-encodings) com *Buffer: Reabrir com
  codificação…* ou *Salvar com codificação…*. A escolha é lembrada para aquele
  arquivo, como para um local.
- Um arquivo Markdown remoto é verificado pela
  [configuração do markdownlint](/docs/markdown#project-configuration) acima
  dele no host, como um arquivo local. O que as pastas de um host contêm é
  mantido em cache por um minuto; uma configuração salva no Editora vale na hora.

As notas pessoais de um arquivo remoto são armazenadas sob o caminho pelo qual
você o abriu, não o destino de um link simbólico, então um arquivo aberto por um
link simbólico e pelo seu caminho real tem um conjunto de notas separado para
cada um.

## Por trás dos panos

Um caminho remoto é um `java.nio.file.Path` de verdade em um sistema de arquivos SFTP, então os mesmos
caminhos de código para abrir, salvar, listar e pesquisar funcionam sem
alteração. O transporte é o Apache MINA SSHD. Os salvamentos usam uma
renomeação atômica no servidor quando o host a suporta. Se uma substituição
segura não puder ser concluída, o Editora mantém a cópia remota anterior em vez
de arriscar um arquivo parcial.

Todas as janelas se conectam por um único cliente SSH compartilhado, que é o
que permite que uma conexão já autenticada passe para a janela do projeto; cada
janela ainda verifica as chaves de host e faz as suas próprias perguntas de
login. O Editora alcança o agente SSH pelo seu socket Unix ou, no Windows, pelo
seu pipe nomeado, sem nenhuma biblioteca nativa, e não oferece ao servidor o
encaminhamento do agente.

## Ferramentas em um contêiner

Uma pasta de projeto nesta máquina montada (bind mount) em um contêiner
**Docker** ou **Podman** em execução pode ter as suas ferramentas executadas
**dentro do contêiner**: o Git e o `gh`, Executar, builds e testes, servidores de linguagem e
depuradores, cada um com o `PATH`, o ambiente e o usuário do próprio contêiner. Os arquivos
ficam onde estão e você os edita aqui como em qualquer projeto local; só os
comandos mudam de lugar.

### Qual contêiner

- **O dev container do projeto.** Quando a pasta do projeto tem uma
  configuração de dev container (`.devcontainer/devcontainer.json`, `.devcontainer.json`, ou uma
  pasta `.devcontainer`) e a CLI do Dev Containers ou o VS Code iniciou um
  contêiner para ela, o Editora encontra esse contêiner pela pasta para a qual
  ele foi iniciado. Um projeto sem essa configuração nunca é procurado, então
  abri-lo não executa nenhum comando do mecanismo.
- **Um contêiner que você escolhe.** **Contêineres: Executar as ferramentas
  deste projeto em um contêiner…** (`container.attach`) lista os contêineres em
  execução, e o que você escolher é lembrado para a pasta do projeto.

De qualquer forma, uma das montagens (bind mounts) do contêiner precisa cobrir a
pasta do projeto; um volume nomeado não conta. Escolha um que não a cubra, e o
Editora diz que o contêiner não está em execução ou não monta a pasta. O comando
funciona na janela de um
projeto nesta máquina; em qualquer outro lugar, ele pede que você abra um
primeiro.

O Editora procura o contêiner quando o projeto abre, e de novo quando a sua
janela volta para a frente (no máximo a cada 30 segundos), então um dev
container iniciado ou parado nesse meio-tempo é notado. A barra de status diz
quando as ferramentas do projeto passam a rodar em um contêiner, e quando voltam
a rodar nesta máquina.
Os comandos rodam como o `remoteUser` (ou o `containerUser`) do dev container, senão como
o próprio usuário da imagem.

### Permitir um contêiner

Na primeira vez que as ferramentas de um projeto poderiam rodar em um
contêiner, o Editora pergunta uma vez
(**Executar ferramentas em um contêiner**) se deve executá-las ali. A pergunta
nomeia o contêiner, a pasta e o comando do mecanismo, e diz que o Editora guarda
arquivos de trabalho em `~/.cache/editora` lá.

- **Permitir** é lembrado para aquele contêiner, pelo nome, com as respostas
  dos hosts em `connections.json`.
- **Agora não** mantém as ferramentas do projeto nesta máquina, e não é
  perguntado de novo até você reiniciar o Editora.

Escolher um contêiner com *Executar as ferramentas deste projeto em um
contêiner…* já é a própria concordância, então não pergunta nada.

**Contêineres: Executar as ferramentas deste projeto aqui** (`container.detach`) volta atrás:
esquece o contêiner escolhido para o projeto, retira a concordância, e as
ferramentas voltam a rodar nesta máquina. Um dev container que você deixa dessa
forma não é perguntado de novo até você reiniciar o Editora.

Até um contêiner ser permitido, e enquanto
[Executar comandos no host remoto](#allowing-a-host-to-run-commands) estiver
desligado, as ferramentas do projeto rodam nesta máquina, como em qualquer
pasta local.

### O que roda no contêiner

| Recurso | Em um contêiner |
| --- | --- |
| [Git](/docs/git) | Tudo o que o Git faz, pelo `git` do contêiner com a configuração e as credenciais do contêiner. As configurações de ignore-revs do blame funcionam como em um host SSH. |
| [GitHub](/docs/github) | O próprio `gh` do contêiner, autenticado lá. |
| [Execução, builds e testes](/docs/run-debug#running-in-a-container-or-wsl) | Executar em um arquivo, uma classe principal, configurações de execução, com saída, entrada e Parar como localmente; e builds e execuções de testes do Maven, Gradle, npm, Cargo e Go, com saída e Parar (o console Saída não aceita entrada). O Java é o do próprio contêiner. |
| [Servidores de linguagem](/docs/lsp#language-servers-in-a-container-or-wsl) | Cada servidor roda no contêiner, o que o seu `PATH` encontra. O jdtls do Java guarda o seu índice no contêiner. Em uma pasta em que você não confia, os servidores que carregam a build do projeto esperam, como localmente ([detalhes](/docs/lsp#servers-that-load-a-projects-build)). |
| [Depuração](/docs/debugging-adapters#debugging-in-a-container-or-wsl) | Python (debugpy), JavaScript (vscode-js-debug) e Java (java-debug no jdtls do contêiner), como em um host SSH. |
| [Ferramentas externas](/docs/external-tools#running) | Cada ferramenta, com os caminhos do contêiner nas suas macros. |

As ferramentas são as que o `PATH` do contêiner encontra; os comandos de ferramentas por host
em **Configurações → Remoto → Este host** pertencem aos sites SSH salvos. As
configurações que nomeiam programas nesta máquina, como o seu comando Git local
ou o JDK padrão, não são usadas em um projeto cujas ferramentas rodam em um
contêiner.

Tudo o que lê os arquivos funciona sobre eles aqui, como em qualquer projeto
local: a edição, a pesquisa (Localizar em arquivos usa o ripgrep desta
máquina), o Histórico local e a vigilância de alterações externas, já que uma
pasta montada é da própria máquina.

### Portas e depuradores

Um depurador que escuta em uma porta dentro do contêiner, como o
vscode-js-debug ou a porta de depuração Java que o jdtls abre, é alcançado
daqui seja qual for a rede do contêiner, incluindo o Podman sem root e o Docker
Desktop. Para cada conexão, o Editora executa um pequeno relé no contêiner, que
precisa de um destes:
`nc`, `bash` ou `python3`. A maioria das imagens tem pelo menos o `bash`; em uma que não tenha nenhum
dos três, a porta não pode ser alcançada e a sessão de depuração informa o
motivo.

### Os arquivos do Editora no contêiner

O Editora guarda os seus arquivos de trabalho em `~/.cache/editora` na pasta pessoal do contêiner:
o índice do servidor de linguagem Java, o plugin java-debug que ele inclui, as
classes que ele compila para depurar um arquivo Java fora de um projeto e a
configuração de ignore-revs do blame. Assim o índice sobrevive a uma
reinicialização do Editora, e Depurar funciona em um arquivo Java avulso e com o
próprio plugin java-debug do Editora, como em um host SSH. A pasta dura tanto
quanto o contêiner: um contêiner criado do zero começa sem ela, e o jdtls
constrói o seu índice de novo.

### Quando o Editora para

Ao sair normalmente, o Editora para os programas que iniciou no contêiner.
Encerrar o lado do Editora na conexão não os encerra, então se o Editora for
morto ou travar, a próxima inicialização para qualquer servidor de linguagem,
depurador, build ou execução que ele tenha deixado no contêiner, depois de
verificar que o processo ainda é o que o Editora iniciou.

### Docker ou Podman

O mecanismo é o comando **Mecanismo de contêineres** em **Configurações →
Remoto**, sob
*Executar comandos no host remoto*: `docker` (também quando está em branco) ou `podman`,
que aceita os mesmos argumentos. Pode ser uma linha de comando, como
`flatpak-spawn --host docker`. O Editora o executa nesta máquina com o `PATH`
que reconstrói a partir do seu shell de login, então um mecanismo que o seu
terminal encontra também é encontrado quando o Editora é iniciado pela área de
trabalho.

## Ferramentas no WSL (Windows)

No Windows, um projeto dentro de uma distribuição do WSL, aberto pelo seu caminho do Windows
`\\wsl.localhost\Ubuntu\home\ana\app` (ou o antigo `\\wsl$\Ubuntu\…`), pode ter
as suas ferramentas executadas **dentro dessa distribuição**: o Git e o `gh`,
Executar, builds e testes, servidores de linguagem e depuradores, com as
próprias ferramentas Linux da distribuição e o ambiente de login da sua conta,
em vez de programas do Windows lendo os arquivos pelo compartilhamento. O que
roda lá é o mesmo que em um
[contêiner](#what-runs-in-the-container).

### Permitir uma distribuição

Na primeira vez que um projeto assim abre, o Editora pergunta uma vez (**Executar ferramentas no WSL**)
se deve executar as suas ferramentas na distribuição. A pergunta nomeia a
distribuição e a pasta, e diz que o Editora guarda arquivos de trabalho em
`~/.cache/editora` lá.

- **Permitir** é lembrado para aquela distribuição, com as respostas dos hosts.
- **Agora não** mantém as ferramentas do projeto no Windows até você reiniciar
  o Editora.

**Contêineres: Executar as ferramentas deste projeto aqui** (`container.detach`) desfaz a
resposta, e as ferramentas voltam a rodar no Windows. Como nos contêineres, o
interruptor
[Executar comandos no host remoto](#allowing-a-host-to-run-commands) precisa
estar ligado.

### Dentro da distribuição

Um arquivo na distribuição é entregue às suas ferramentas pelo caminho Linux
(`/home/ana/app/…`), e um arquivo em uma unidade do Windows pelo seu caminho `/mnt/c/…`
(a montagem padrão das unidades no WSL). O
primeiro comando pode esperar enquanto o WSL inicia a distribuição. Os arquivos
de trabalho do Editora, como o índice do servidor de linguagem Java e o plugin
java-debug, ficam em `~/.cache/editora` na pasta pessoal da distribuição. A porta de um depurador dentro da
distribuição é alcançada como em um contêiner, por um relé que precisa de `nc`,
`bash` ou `python3` lá. Se o Editora for morto, a próxima inicialização para o
que ele deixou rodando na distribuição, com a mesma verificação que para um
contêiner.

### Alterações externas no WSL

O Windows não consegue vigiar uma pasta no compartilhamento `\\wsl.localhost`, então o Editora vigia
a pasta do projeto dentro da distribuição: um `git pull` ou uma build executada
lá chega à árvore do projeto, ao Git e aos servidores de linguagem. Com o
`inotifywait` na distribuição (o pacote `inotify-tools`), as alterações são
informadas na hora; sem ele, a pasta é verificada a cada poucos segundos.
Enquanto as ferramentas do projeto rodam no Windows, as alterações feitas fora
do Editora em uma pasta assim não são vistas.

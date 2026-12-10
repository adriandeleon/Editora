---
title: Solução de problemas
description: "Uma primeira inicialização bloqueada, como encontrar ferramentas externas, o Doctor, plugins que falham, o registro da aplicação, a recuperação depois de uma falha, desempenho e como redefinir a configuração."
source: d44e5e5c7c4e
---

## Um lançador é bloqueado na primeira execução

O instalador do Windows não é assinado, então o Windows o bloqueia até você
permitir. Você só faz isso uma vez.

- **Windows**: quando você executa o `.msi` baixado, o SmartScreen mostra *O
  Windows protegeu o computador*. Clique em **Mais informações** e depois em
  **Executar assim mesmo**. O instalador instala o Editora para todos os usuários
  do computador, então o Windows pede em seguida direitos de administrador, e o
  pedido indica o editor como *Desconhecido*. Depois de instalado, o Editora
  inicia sem esses pedidos.
- **macOS**: o aplicativo é assinado e notarizado pela Apple. Na primeira vez que
  você o abre, o macOS pergunta uma vez se deve abrir um aplicativo baixado da
  Internet; clique em **Abrir**.

Para verificar se um download é o que o workflow de lançamento gerou, veja
[Verificar um download](/docs/getting-started#checking-a-download).

## Ferramentas externas não são encontradas

Servidores de linguagem, adaptadores de depuração, `git`, `mmdc` e o executor de
arquivos são programas externos que o Editora inicia. Um aplicativo iniciado pela
interface gráfica herda um `PATH` reduzido, que muitas vezes não tem as pastas do
Homebrew, do npm e dos gerenciadores de versões, então uma ferramenta que funciona
no seu terminal pode parecer "não encontrada" no aplicativo.

O Editora reconstrói o `PATH` a partir do seu shell de login mais os locais de
instalação habituais antes de iniciar qualquer coisa, o que resolve a maioria das
configurações (incluindo as pastas bin por versão do nvm/fnm/asdf). Um ambiente
Python que você ativou antes de iniciar o Editora (`$VIRTUAL_ENV`,
`$CONDA_PREFIX`) continua em primeiro lugar nesse `PATH`.
O [Doctor](#doctor) mostra o comando que cada recurso encontrou, ou que não
encontrou nenhum. Se uma ferramenta ainda não for encontrada:

- Defina o caminho absoluto dela na página de configurações correspondente (LSP,
  Depuração, Mermaid).
- Confirme que ela roda a partir de um shell de login simples, já que esse é o
  `PATH` que o Editora lê.
- No Windows não há a convenção do shell de login, então prefira definir
  caminhos absolutos.

## Doctor

**Exibir: Doctor** (`view.doctor`, no menu **Ferramentas**) abre, em uma aba
inteira, um relatório de saúde de todos os comandos externos de que os recursos do
Editora dependem: se cada ferramenta está instalada, qual a versão, e se o Editora
está olhando para a cópia certa, com uma correção **Instalar…**, **Ativar** ou
**Configurações…** nas linhas que precisam de uma. Comece por ali quando algo que
deveria funcionar não funciona, e use **Copiar relatório** para colar o relatório
inteiro em um relatório de bug. Cada linha e cada botão estão descritos em
[Doctor](/docs/doctor).

### Atualizar… para servidores mais antigos que os do Editora

Um servidor ou ferramenta que o Editora instala na versão com que é testado ganha
um botão **Atualizar…** no Doctor quando a sua cópia é mais antiga. Veja
[Atualizar… para servidores mais antigos que os do Editora](/docs/doctor#update-for-servers-older-than-editoras).

## Um servidor de linguagem inicia mas não faz nada

A barra de status mostra um segmento **LSP: \<servidor\>**, com o que o servidor
está fazendo (**· iniciando**, **· trabalhando**, **· indexando**, **· não
responde**, **· parado**), e uma barra de carregamento enquanto ele inicializa.
**· indexando** é normal depois de limpar o espaço de trabalho Java ou em uma
primeira abertura: um projeto Java grande pode levar vários minutos para indexar,
e as pesquisas e referências esperam por isso. *LSP: Mostrar log do servidor…*
(`lsp.showServerLog`) mostra o que ele disse, o que geralmente indica o problema.
Se ele nunca se estabilizar, reinicie-o com *LSP: Reiniciar servidor…*
(`lsp.restartServer`), ou todos os servidores com *LSP: Reiniciar servidores de
linguagem* (`lsp.restartServers`). No caso específico do Java, um processo
`jdtls` antigo de uma execução anterior pode segurar o bloqueio do espaço de
trabalho; a barra de carregamento sumir é o sinal de que o handshake terminou. Um
servidor que inicia mas depois falha nas requisições é anunciado na barra de
status (`lemminx-maven: internal error on hover — see the
log`), parado depois de três falhas seguidas e mostrado como aviso no Doctor,
com **Instalar…** para um servidor que o Editora instala;
o servidor do `pom.xml` do Maven cuja pasta não tem todos os jars é indicado como
*incompleto* em Configurações → LSP e no Doctor, e o seu **Instalar…** o repara.

Um servidor cujas requisições expiram duas vezes seguidas é informado uma vez,
com o seu nome: *Não responde: as requisições dele expiram. Execute “Reiniciar
servidor…” para iniciá-lo de novo.* Quando ele volta a responder, a barra de
status diz *Responde de novo*. As expirações não contam enquanto o servidor está
ocupado: enquanto o jdtls ainda está importando um projeto, ou enquanto um
servidor informa trabalho em andamento. As requisições enviadas antes de o
servidor terminar de iniciar também não contam.

**Formatar documento** diz por que não mudou nada. *Já está formatado* significa
que o servidor respondeu sem edições, ou com edições que juntas não mudam nada
(uma página HTML que já termina como o `insert_final_newline` do seu EditorConfig
pede, por exemplo); nenhum passo de desfazer fica registrado. Caso contrário,
ele diz *Falha ao formatar: o servidor de linguagem não respondeu a tempo*,
*Falha ao formatar: o servidor de linguagem parou antes de responder*, ou *Falha
ao formatar:* com o próprio erro do servidor.

## O Java mostra erros em todos os imports, ou um servidor nunca inicia

Em uma pasta em que você não [confiou](/docs/trusted-folders), os servidores de
linguagem que executariam o build do projeto para carregá-lo ficam retidos. O
jdtls do Java inicia sem o build do Maven ou do Gradle, então as dependências do
projeto e os outros módulos não são resolvidos; os servidores de Kotlin, Scala,
Rust, Ruby, C# e Clojure nem chegam a iniciar. O arquivo avisa isso, com
**Confiar na pasta**. Confiar na pasta reinicia o servidor com o build. Veja
[Servidores que carregam o build de um projeto](/docs/lsp#servers-that-load-a-projects-build).

## O JavaScript em uma página HTML não completa nada

Se o autocompletar depois de `document.` em um `<script>` não oferece nada e não há
ajuda de parâmetros, o servidor HTML não encontra as bibliotecas do TypeScript (o
log dele diz *Unable to load library*). Isso acontece com uma cópia do
vscode-langservers-extracted instalada com o npm por conta própria, como com
`npm install -g`. A primeira página HTML que uma janela abre avisa isso em um
banner, e a linha HTML do Doctor também: clique em **Atualizar** em qualquer um
dos dois, ou em **Instalar…** no cartão HTML em Configurações → LSP, para instalar
a cópia do próprio Editora, e deixe o comando HTML em branco para que ela seja
usada. Veja
[Instalação](/docs/html-language-server#installing-it).

## Os servidores de linguagem usam o Node.js errado

O Node.js escolhido no cartão **Node.js** em **Configurações → Ferramentas de
compilação** executa todos os servidores de linguagem instalados com o npm, e não
só o do TypeScript: os servidores HTML, CSS, JSON, YAML e Bash, o Pyright e os
outros. Em branco, eles rodam no `node` do `PATH`. O `.nvmrc` ou o
`.node-version` de um projeto não os altera, então um Node.js antigo fixado para
o projeto não consegue quebrá-los; só o servidor do TypeScript segue o arquivo de
versão do projeto (do nvm), como a
[execução](/docs/javascript-typescript#running) faz. Uma linha de servidor que
avisaria sobre um Node.js ausente não avisa quando essa configuração indica um
que existe.

Instalar usa o npm ao lado desse Node.js quando ele existe, então os servidores
instalados com o npm se instalam mesmo sem nada no `PATH`. Um servidor instalado
com `npm install -g` nesse Node.js (Bash, YAML, Pyright e os outros servidores do
npm) é encontrado na pasta dele mesmo quando essa pasta não está no
`PATH`: as configurações, o Doctor e a verificação de instalação do banner
procuram ali depois do `PATH`. Se o npm estiver configurado para colocar os
pacotes globais em outro lugar, Instalar falha e diz para onde eles foram: *o npm
o instalou, mas o Editora não encontra o yaml-language-server — o npm o colocou em
…/bin. Adicione essa pasta ao PATH, ou escolha o Node.js de lá em Configurações →
Ferramentas de compilação → Node.js, e tente de novo*.

A linha **Pré-requisitos do instalador** do Doctor também conta esse Node.js e o
npm ao lado dele, então uma máquina sem `node` nem `npm` no `PATH` não é indicada
como sem eles; eles aparecem como *npm, node (de Configurações → Ferramentas de
compilação → Node.js)*.

## Os recursos do TypeScript estão desligados ou mostram erros falsos

JavaScript e TypeScript precisam de um TypeScript com `tsserver`, e o Editora
instala o seu: **Instalar…** no cartão TypeScript / JavaScript em
**Configurações → LSP** coloca o typescript-language-server 5.3.0 e o TypeScript
5.9.3 na pasta de configuração do Editora, e não na sua pasta global do npm. Não
instale um TypeScript mais novo globalmente para consertar o servidor:

- O **TypeScript 6** deixa de fora o `@types/node` e os outros pacotes `@types`
  instalados, a menos que um tsconfig os liste. O código Node.js então mostra
  erros falsos como *Cannot find name 'process'*, e o hover do JavaScript mostra
  as APIs do Node como `any`. A linha TypeScript / JavaScript do Doctor e a linha
  **TypeScript** do cartão avisam: *TypeScript 6.0.3: deixa de fora os pacotes
  @types*.
- O **TypeScript 7** não tem `tsserver`, então o servidor não consegue iniciar. A
  barra de status diz *Os recursos de JavaScript e TypeScript estão desligados: o
  TypeScript 7.0.2 não tem tsserver*, e a linha do Doctor também avisa.

Nos dois casos, clique em **Atualizar…** na linha do Doctor, ou em **Instalar…**
no cartão. O TypeScript do próprio Editora passa então a ser usado até por um
servidor que você mesmo instalou, exceto em uma pasta confiável que tenha o seu
próprio. Qual TypeScript roda, e em que ordem, está em
[TypeScript e JavaScript](/docs/javascript-typescript#language-server).

Quando a barra de status diz *o único TypeScript aqui é o desta pasta, e a pasta
não é confiável*, confie na pasta com *Projeto: confiar nas configurações deste
projeto* (`lsp.trustProjectSettings`) ou instale o TypeScript do próprio Editora.

## Arquivos abertos demais em um projeto JavaScript grande

Em um projeto JavaScript ou TypeScript grande, o servidor do TypeScript pode ficar
sem observadores de arquivos: ele observa cada pasta `node_modules` que lê. No
Linux isso aparece como *too many open files*, ou como um limite de observadores
de arquivos atingido, e as alterações no disco podem deixar de chegar ao
servidor. O Editora não consegue passar opções de observação ao `tsserver`, então
defina-as no projeto. Adicione isto ao `tsconfig.json` (ou ao `jsconfig.json`):

```json
"watchOptions": {
  "excludeDirectories": ["**/node_modules"]
}
```

Ou aumente o limite do sistema, por exemplo com
`sudo sysctl fs.inotify.max_user_watches=524288`, e coloque
`fs.inotify.max_user_watches=524288` em um arquivo em `/etc/sysctl.d/` para
mantê-lo. Depois execute **LSP: Reiniciar servidores de linguagem**.

## Os imports do Python aparecem como erros

`Import "requests" could not be resolved` em um pacote que você instalou significa
que o Pyright está olhando para um Python diferente daquele em que o pacote está.

- Olhe o item do interpretador na barra de status, por exemplo
  `Python 3.13.5 (PATH)`. `(PATH)` significa que nenhum ambiente do projeto foi
  encontrado.
- Clique nele, ou execute **Python: Selecionar interpretador**
  (`python.selectInterpreter`), e escolha o ambiente do projeto, ou use
  **Procurar…** até o `python` do ambiente. O servidor percebe a mudança na hora.
  A barra de status mostra o interpretador com que o Pyright analisa.
- Um `.venv` criado depois que o projeto foi aberto, e pacotes adicionados com
  `pip install`, chegam ao Pyright em poucos segundos. Não é preciso reiniciar o
  servidor.
- Uma pasta com o seu próprio `pyproject.toml`, `setup.py`, `setup.cfg` ou
  `pyrightconfig.json` ganha o seu próprio Pyright, que usa o `.venv` dessa pasta.
  Um membro de um workspace do uv usa o `.venv` do seu workspace, com ou sem um
  projeto aberto.
- Um ambiente com um nome diferente de `.venv`, `venv`, `env` ou `.env`, ou um
  fora do projeto, não é encontrado sozinho: escolha-o uma vez, e o projeto o
  guarda.
- Um `pyrightconfig.json` ou uma seção `[tool.pyright]` que define `venv` vence a
  escolha dentro do Pyright.
- A linha **Interpretador Python** do Doctor mostra o mesmo interpretador, a sua
  versão e por que ele foi escolhido. O seu **Configurações…** abre o cartão
  Python em **Configurações → LSP**, onde o interpretador de reserva é definido.

Veja [o interpretador Python](/docs/python#the-python-interpreter).

## Formatar documento em Python não muda nada

Formatar documento em um arquivo Python executa o Ruff ou o Black, primeiro do
ambiente do projeto, depois do seu `PATH`. Quando ele deixa o texto como está, a
barra de status diz por quê:

- **Nenhum formatador Python encontrado**: instale `ruff` ou `black` no ambiente
  do projeto ou no seu `PATH`.
- **não devolveu nada, por isso o texto ficou como estava**: o formatador pulou o
  arquivo, geralmente porque ele corresponde à configuração `force-exclude` do
  Black ou do Ruff.
- **o resultado tem mais de 10 MB**: a saída foi cortada, então não é aplicada.
- **Alargue o buffer para o formatar**: o buffer está estreitado.
- **O Ruff e o Black ainda não formatam um arquivo em outra máquina**: o arquivo
  está em um host remoto, no WSL ou em um contêiner. Um servidor de linguagem Python
  que formata continua formatando-o.

Um arquivo somente leitura também não é formatado, e a barra de status avisa.

## As ferramentas de um projeto não rodam no contêiner dele

As ferramentas de um projeto [rodam em um contêiner](/docs/remote#tools-in-a-container)
só quando tudo isto vale:

- **Executar comandos no host remoto** está ligado em Configurações → Remoto.
- O contêiner está rodando, e um dos seus bind mounts cobre a pasta do projeto.
  Um dev container só é encontrado quando a própria pasta do projeto tem uma pasta
  `.devcontainer` ou um arquivo `.devcontainer.json`.
- Você permitiu esse contêiner. **Agora não** vale até você reiniciar o Editora,
  e o mesmo acontece se você voltar atrás com *Contêineres: Executar as
  ferramentas deste projeto aqui*. Escolher o contêiner com *Contêineres:
  Executar as ferramentas deste projeto em um contêiner…* o permite na hora.

O Editora procura um dev container quando o projeto abre e quando a janela dele
volta para a frente, no máximo a cada 30 segundos, então um iniciado nesse meio
tempo é detectado assim que você volta para a janela. Se o seletor disser que não
há contêineres rodando, verifique se o **Mecanismo de contêineres** em
Configurações → Remoto indica o motor que você usa (`docker` ou `podman`) e se
ele lista o seu contêiner em um terminal.

Uma sessão de depuração que não consegue alcançar a porta dela no contêiner ou na
distribuição WSL precisa de `nc`, `bash` ou `python3` dentro dela; veja
[Portas e depuradores](/docs/remote#ports-and-debuggers).

## Um projeto WSL não percebe alterações externas

O Windows não consegue observar uma pasta no compartilhamento `\\wsl.localhost`.
O Editora observa um projeto WSL de dentro da distribuição, mas só enquanto as
[ferramentas do projeto rodam lá](/docs/remote#tools-in-wsl-windows). Permita a
distribuição quando for perguntado, e instale `inotify-tools` nela para que as
alterações apareçam na hora, e não em alguns segundos. Veja
[Alterações externas no WSL](/docs/remote#outside-changes-in-wsl).

## Scripts de shell não mostram problemas ou não são formatados

O servidor de linguagem Bash precisa de dois programas auxiliares: o
**ShellCheck** para diagnósticos e o **shfmt** para Formatar documento. Sem eles,
um script parece limpo e Formatar documento não muda nada. Um banner acima do
script avisa isso, com **Instalar**, e o cartão **Bash / Shell** em
**Configurações → LSP** e o Doctor mostram se cada um foi encontrado. Instale-os
com os botões Instalar… de lá, ou com **Instalar: ShellCheck e shfmt**
(`install.shellTools`) na paleta. Se você desligou **Analisar com o ShellCheck**
ou **Formatar com o shfmt** no cartão Bash / Shell, ligue-o de novo. Veja
[ShellCheck e shfmt](/docs/shell#shellcheck-and-shfmt).

Se o ShellCheck roda mas ignora um `.shellcheckrc`, o arquivo provavelmente está
em uma subpasta do projeto; o ShellCheck só o lê da pasta do projeto ou acima dela.
Veja [Onde o ShellCheck encontra o .shellcheckrc](/docs/shell#where-shellcheck-finds-shellcheckrc).

Um script cujos problemas do ShellCheck parecem faltar, enquanto outros mostram os
seus, pode ser um script zsh: o ShellCheck não consegue verificar zsh, e o
contador de problemas diz **Não verificado**. Um `PKGBUILD` não mostra SC2034 nem
SC2154, de propósito.

Os avisos do próprio servidor, como um programa auxiliar que ele não encontrou,
ficam no Registro da aplicação (abaixo).

## A depuração Java não inicia ou não aplica alterações

Quando a linha de status da janela Depurar diz *Não iniciado: a importação
falhou*, o servidor de linguagem Java não conseguiu importar o projeto Maven ou
Gradle, então nada foi compilado nem iniciado. O console de depuração lista os
erros da importação. Corrija o arquivo de build e depure de novo. Quando os erros
indicarem uma versão do Java, escolha outro **JDK padrão** em
**Configurações → Ferramentas de compilação**.

*Não iniciado: a compilação falhou* significa que o projeto tem erros de
compilação; o console de depuração os lista, com um link para cada linha.

Quando um salvamento durante uma sessão diz *Alterações de código não aplicadas:
o programa roda o Java N, mas o código foi compilado para o Java M*, o programa
roda em um JDK diferente daquele para o qual o servidor de linguagem compila.
Escolha o JDK do programa como **JDK padrão**, ou reinicie a sessão de
depuração. Veja [Ferramentas de compilação](/docs/build-tools) para saber em que
JDK um programa roda.

## Um plugin não faz nada ou impede o Editora de iniciar

A linha de um plugin em **Configurações → Plugins** diz por que ele não carregou
ou não iniciou, e
[`--disable-plugins`](/docs/cli#flags) inicia o Editora sem nenhum plugin. Veja
[Plugins: solução de problemas](/docs/plugins#troubleshooting).

## Ver erros em um build empacotado

Um aplicativo empacotado não tem console visível. O Editora captura o seu log e as
exceções não tratadas em um **Registro da aplicação**. É o log do próprio Editora, e
não a saída de um programa que você depura, que fica no console de depuração.

- Abra-o com **Configurações → Avançado → Mostrar registro da aplicação…** ou
  **Exibir: Registro da aplicação** (`view.debugLog`).
- Ele também é espelhado em `editora-session.log` na sua pasta de configuração,
  então sobrevive a uma falha para um relatório de bug. A sessão anterior mantém o
  seu arquivo como `editora-session.prev.log`, então reabrir o Editora depois de
  uma falha não apaga o log que a registrou. Nenhum dos dois arquivos entra em uma
  exportação de configuração.

O **Registro de mensagens** (clique na mensagem da barra de status, ou
`view.messageLog`) guarda um histórico da sessão das mensagens passageiras da
barra de status. O menu do botão direito de uma mensagem tem **Copiar**
(*Registro de mensagens: copiar*, `messageLog.copySelected`); Ctrl+C (⌘C), ou o
atalho de copiar do seu mapa de teclas (`M-w` no Emacs), também copia. Esc, ou o
atalho de cancelar do seu mapa de teclas (`C-g` no Emacs), o fecha. *Registro de
mensagens: limpar* o esvazia.

## Relatar um problema

**Ajuda → Relatar um problema…** (`help.reportProblem`, também um botão na janela
do Registro da aplicação) prepara um relatório de bug a partir do Registro da
aplicação desta sessão e da anterior. Ele também lista a versão do Editora, o
Java em que ele roda, o seu sistema operacional e os seus plugins, e termina esse
bloco com uma linha *Settings:* que diz como o Editora está configurado: o tema,
o idioma, o mapa de teclas, o zoom da interface, o tamanho da fonte, quais barras
aparecem e quais recursos estão ligados (servidores de linguagem, depuração, Git,
plugins, IA e assim por diante). Essa linha não contém nenhum caminho, endereço
ou chave. Antes de você vê-lo, o Editora substitui o que parece privado:
caminhos na sua pasta pessoal, o seu nome de usuário, endereços de e-mail,
credenciais em URLs, cabeçalhos de autenticação e valores com cara de token. A
janela diz quantos foram substituídos.

O relatório é mostrado, e você pode editá-lo, antes que qualquer coisa saia do
seu computador. O Editora não envia nada sozinho:

- **Abrir issue no GitHub** copia o relatório e abre uma nova issue no seu
  navegador com ele preenchido. Um relatório longo demais para o link fica na sua
  área de transferência, para você colar na caixa *Problem report* da issue.
  Descreva o que aconteceu e depois envie a issue você mesmo.
- **Copiar** e **Salvar…** estão ali para qualquer outra forma de enviá-lo.

A issue é pública, então leia o relatório antes e apague tudo o que você preferir
não compartilhar.

Quando o Editora não inicia, execute `editora --report` no lugar (veja
[opções de linha de comando](/docs/cli#flags)). Ele grava o mesmo relatório na
pasta atual, imprime o caminho dele e o link de uma nova issue, e abre os dois. A
linha *Settings:* dele vem do arquivo de configurações, e avisa quando esse
arquivo não pode ser lido.

## Depois de uma falha ou de um salvamento interrompido

- **Edições não salvas.** Se o Editora não fechou normalmente (uma falha, um
  kill, um logout, uma queda de energia), a próxima inicialização abre
  **Recuperar alterações não salvas** com o texto de cada aba que tinha
  alterações não salvas. Veja
  [recuperação após falha](/docs/undo-history#crash-recovery). Reabra a lista a
  qualquer momento com `file.recoverUnsavedEdits`.
- **Um salvamento que não terminou.** Alguns arquivos são sobrescritos no lugar,
  em vez de substituídos. Enquanto isso acontece, o conteúdo anterior deles fica
  guardado em `save-backups/` na pasta de configuração. Se o Editora parar no
  meio, a próxima inicialização mostra uma caixa de diálogo **Salvamento não
  concluído** que indica a cópia de segurança e oferece **Restaurar o conteúdo
  anterior**, **Manter o arquivo atual** ou **Decidir depois**. Manter o arquivo
  atual apaga a cópia de segurança. Quando o próprio arquivo não existe mais, a
  cópia é a única que sobrou e esse botão passa a dizer **Excluir a cópia**.
- **Salvar como administrador.** O arquivo ganha uma cópia de segurança ao lado
  dele (`<name>.editora-backup`) antes de ser sobrescrito, e é reposto se a
  gravação falhar. Se nem assim ele puder ser reposto, a barra de status indica a
  cópia, e o próximo salvamento como administrador desse arquivo é recusado até
  você restaurá-la ou removê-la.
- **Uma refatoração que move ou apaga arquivos.** Se o Editora for interrompido
  no meio de uma, abrir o projeto de novo mostra uma caixa de diálogo
  **Refatoração interrompida** que lista os arquivos que foram postos de lado e
  oferece colocá-los de volta.
- **Um arquivo de configuração danificado.** Um arquivo de configuração que está
  vazio ou ilegível na inicialização é copiado para `<name>.corrupt.bak` e
  informado na barra de status, em vez de ser redefinido em silêncio. Veja
  [Configuração](/docs/configuration#safety-copies).

## Dois editores mostram configurações diferentes

Dois processos do Editora na mesma pasta de configuração (o segundo iniciado com
`--new-instance`) não sobrescrevem os dados um do outro, mas cada um só lê as
alterações do outro quando inicia. Reinicie o que parecer desatualizado. Veja
[Configuração](/docs/configuration#two-editors-on-one-config-folder).

## A sincronização de configurações mostra "Sinc. ⚠"

Esse segmento da barra de status significa que a última sincronização automática
falhou; clique nele para abrir **Configurações → Sincronização**, onde a linha
Status dá o motivo. As sincronizações automáticas nunca pedem credenciais, então
um repositório que precisa de senha ou de frase secreta SSH falha até que um
credential helper ou um agente SSH possa fornecê-la. Execute **Sincronização de
configurações: Sincronizar agora** (`sync.now`) para tentar com o seu credential
helper. Veja
[Sincronização de configurações](/docs/settings-sync#credentials-and-failures).

## Um arquivo mostra os caracteres errados

O Editora lê um arquivo como UTF-8, a menos que uma marca de ordem de bytes ou uma
regra `charset` do `.editorconfig` diga outra coisa. Um arquivo em outra
codificação ainda abre sem perder nenhum byte, mas o texto acentuado ou não
latino pode ficar embaralhado, e a codificação na barra de status aparece na cor
de aviso. Clique nela e escolha **Reabrir com codificação…** com a codificação
real do arquivo (Shift_JIS, windows-1251, GBK e assim por diante). O Editora
lembra a escolha para esse arquivo. Veja
[Codificações de arquivo](/docs/workspace#file-encodings).

## Desempenho

O Editora procura continuar responsivo em arquivos grandes. Ele abre mão dos
recursos caros em um arquivo acima destes tamanhos, e avisa:

| Um arquivo com | Abre |
| --- | --- |
| 50.000 linhas ou mais | Com tudo, menos o servidor de linguagem, a menos que a linguagem o mantenha por mais tempo (veja [Servidores de linguagem (LSP)](/docs/lsp)); **Configurações → Editor → Desempenho** define esse número de linhas |
| 200.000 linhas ou mais, ou 16 MB ou mais | No modo de arquivo grande e no [Modo Visualização](/docs/editing#read-only-and-view-mode), sem realce, dobramento, Estrutura, verificação ortográfica, minimapa, desfazer e servidor de linguagem; a linha de status lista o que está desligado, e a janela Estrutura diz por que está vazia |
| Uma linha de um milhão de caracteres ou mais, ou código minificado | No [Modo Visualização](/docs/editing#read-only-and-view-mode), com o motivo |
| Cerca de 50 MB ou mais | Somente leitura, com um carregamento limitado |
| Mais do que a memória que resta (normalmente um segundo ou terceiro arquivo muito grande) | Somente leitura, como um trecho da sua parte inicial; feche outras abas grandes e reabra-o para editá-lo |

Um arquivo no Modo Visualização por um desses motivos é editado com **Ativar
edição**; a barra de status então diz **Editável, sem desfazer** enquanto o
desfazer está desligado.

Dentro de um arquivo:

| O quê | Efeito |
| --- | --- |
| Uma linha com mais de 20.000 caracteres | Sem realce de sintaxe; o resto do arquivo tem |
| Uma linha de 2.000 caracteres ou mais com mais de 400 tokens, ou uma que demora demais para colorir | Mostrada sem cores |
| Uma linha de 10.000 caracteres, ou uma longa sequência sem espaços (código minificado, uma imagem embutida) | O arquivo abre sem quebra de linha mesmo onde a [quebra de linha](/docs/editing#word-wrap) está ligada; *Exibir: Alternar quebra de linha* quebra assim mesmo |
| Procurar em um arquivo muito grande | Pesquisa em segundo plano e guarda no máximo 100.000 ocorrências em torno da atual, então a contagem pode dizer "N de 100.000+"; Próximo, Anterior, Substituir e Substituir tudo ainda alcançam todas as ocorrências |

Se editar ou rolar parecer pesado:

- Verifique se um servidor de linguagem está ocupado (a barra de carregamento do
  LSP).
- Experimente o **Modo de interface simples** (`view.toggleSimpleMode`), que tira
  a medianiz, o minimapa e os recursos mais pesados.
- Os builds nativos definem opções conservadoras de heap e de GC e incluem um
  cache de classes AOT para iniciar mais rápido; se o cache faltar, a
  inicialização simplesmente volta a ser normal.

### A janela inteira fica lenta (menus, rolagem, digitação)

A [Atividade](/docs/activity) mostra para onde vai o tempo: o **Atraso da thread
da interface**, a CPU do próprio Editora, e se quem está ocupado é um servidor de
linguagem, um build ou um plugin.

Se tudo parece lento, e não só um arquivo, o Editora pode estar desenhando na CPU.
Ele pede a GPU ao JavaFX primeiro; quando ela não consegue iniciar, o JavaFX volta
para a renderização por software. O Editora então avisa uma vez na barra de
status, a linha **Renderização gráfica** do [Doctor](#doctor) mostra **software
(CPU)**, e os menus abrem sem a sombra, que é cara de redesenhar na CPU.

No Linux, a causa habitual é um driver gráfico atualizado sem reiniciar: as
bibliotecas do driver deixam de corresponder ao módulo do kernel ainda carregado,
e o OpenGL não consegue iniciar. O `nvidia-smi` então informa
`Driver/library version mismatch`. Reinicie o computador. Um display X remoto
(`ssh -X`), uma máquina virtual sem aceleração 3D ou um driver ausente também
causam isso. Para ver o motivo do próprio JavaFX, inicie o Editora em um terminal
com `-Dprism.verbose=true` nas opções do Java.

## Redefinir ou isolar a sua configuração

- **Restaurar padrões** em **Configurações → Avançado** redefine todas as
  preferências, incluindo a escolha do mapa de teclas, que volta para o Emacs. O
  zoom do texto é mantido, e as suas reassociações de teclas continuam guardadas
  com o mapa de teclas em que você as fez, então voltam a valer quando você
  retorna a ele.
  As preferências anteriores são primeiro salvas como
  `settings.json.before-reset-<date>.bak` na pasta de configuração, e a barra de
  status indica o arquivo; copie-o de volta sobre o `settings.json` com o Editora
  fechado para desfazer a redefinição.
- **Exportar configuração…** compacta a pasta de configuração ativa em um zip, para
  um backup ou um relatório de bug.
- Execute com `--dev` ou `--config-dir <path>` para usar uma configuração
  separada sem tocar na do dia a dia. Veja [Configuração](/docs/configuration) e a
  [referência da linha de comando](/docs/cli).

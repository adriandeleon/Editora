---
title: Linha de comando
description: "Opções de linha de comando para abrir arquivos, projetos, pastas de configuração e os modos de foco, e para executar arquivos .http pela linha de comando."
source: 073a67f7f622
---

O Editora aceita alguns argumentos de linha de comando. Com os instaladores
nativos, o binário do lançador os aceita; a partir do código-fonte, compile o jar
e passe-os a ele: `java -jar target/Editora-*.jar <flags>`.

## Onde está o lançador?

Os exemplos desta página escrevem o lançador como `editora`. Se esse comando
existe depende de como você instalou:

| Pacote | Lançador |
| --- | --- |
| **Linux `.deb`** | `editora` no seu `PATH` (um link `/usr/bin/editora` para `/opt/editora/bin/editora`) |
| **Linux `.tar.gz`** | `editora` no seu `PATH` depois de `./install.sh` (`~/.local/bin/editora`, ou `/usr/local/bin/editora` com `sudo`); ou execute `./Editora/bin/Editora` no lugar |
| **Linux `.rpm`** | `/opt/editora/bin/editora`; nenhum comando `editora` é adicionado, então crie o seu próprio link simbólico se quiser um |
| **Linux `.AppImage`** | O próprio arquivo `.AppImage`; nada é adicionado ao seu `PATH` |
| **macOS `.dmg`** | O lançador próprio do aplicativo instalado; nenhum comando `editora` é adicionado ao seu `PATH` |
| **macOS Homebrew cask** | O mesmo que o `.dmg`: o aplicativo vai para Aplicativos, e nenhum comando `editora` é adicionado ao seu `PATH` |
| **Windows `.msi`** | `editora` no seu `PATH`: o instalador adiciona a pasta do Editora a ele (e a remove ao desinstalar). Para o que imprime no terminal, use `editora-cli` (veja abaixo) |
| **Fat jar** | `java -jar Editora-<version>-<platform>.jar` (precisa do JDK 25) |

No Linux, `bin/editora` é um pequeno script que inicia o aplicativo (`bin/Editora`)
com `MALLOC_ARENA_MAX=2`, o que impede a biblioteca C de reservar memória por
thread e reduz o uso de memória do Editora; um valor que você mesmo definir é
mantido. As entradas de menu do `.deb` e do tarball, o comando `editora` e o
AppImage iniciam todos por ele; a entrada de menu do `.rpm` inicia `bin/Editora`
diretamente.

Onde não há comando `editora`, substitua o lançador nos exemplos.

No Windows, `Editora.exe` é um programa de janela: ele abre arquivos a partir de
qualquer terminal, mas tudo o que ele imprime se perde e o terminal não espera
por ele. Ao lado dele há um lançador de console, **`editora-cli.exe`**, para os
comandos que imprimem: `editora-cli --version`, `editora-cli --help` e
`editora-cli http api.http` escrevem no terminal e devolvem o seu status de saída.

## Opções

| Opção | Efeito |
| --- | --- |
| `--version`, `-V`, `-v` | Imprime a versão e sai (sem interface gráfica) |
| `--help`, `-h` | Imprime o modo de uso e sai (sem interface gráfica) |
| `--config-dir <path>`, `--config-dir=<path>` | Usa esta pasta de configuração (ou defina `EDITORA_CONFIG_DIR`) |
| `--dev` | Usa uma configuração isolada em `~/.editora-dev/` |
| `--project <dir>`, `--project=<dir>` | Abre esta pasta como projeto (se os projetos estiverem ativados). Uma pasta passada sozinha, como em `editora .`, faz o mesmo |
| `--new-file[=name]` | Abre um novo buffer sem título (opcionalmente com nome) |
| `--zen` | Inicia no Modo Zen (só nesta sessão) |
| `--expert` | Inicia no Modo Expert, um modo de foco mais leve (só nesta sessão) |
| `--simple` | Inicia no Modo de interface simples (só nesta sessão) |
| `--agent` | Abre o Agente de IA na [disposição de agente](/docs/ai#agent-layout): o chat fica com a janela, e os arquivos que ele mostra abrem ao lado. Com uma pasta, como em `editora --agent .`, é a janela desse projeto |
| `--prompt <text>`, `--prompt=<text>` | Envia `<text>` ao Agente de IA assim que a janela abre, como em `editora --agent . --prompt "Fix the failing tests"` (implica `--agent`) |
| `--resume` | Reabre o último chat do Agente de IA do projeto (implica `--agent`); com `--prompt`, o prompt vai para esse chat |
| `--ade` | Abre o ADE, a janela de sessões de agente (alfa), em vez do IDE; com `--project <dir>`, nessa pasta. Arquivos indicados junto ainda abrem no IDE. Configurações → Espaço de trabalho → **Iniciar com** escolhe a janela que um lançamento simples abre |
| `--minimized` | Inicia o ADE atrás do seu [ícone da bandeja](/docs/ade#the-tray-icon), ou minimizado quando o ícone está desativado ou nenhum aparece (implica `--ade`). É o que o [início ao entrar no sistema](/docs/ade#starting-at-login) executa |
| `--disable-plugins` | Inicia sem nenhum plugin carregado (só nesta sessão) |
| `--single-window[=project]` | Abre só uma janela, e não todo o conjunto salvo (só nesta sessão) |
| `--no-session` | Abre só os arquivos passados aqui; não restaura a sessão salva |
| `--new-instance` | Inicia um processo de editor separado, em vez de passar a inicialização para o que já está rodando na mesma pasta de configuração |
| `--diff-ui LEFT RIGHT` | Abre arquivos ou pastas em um espaço de trabalho de comparação isolado |
| `--wait`, `-w` | Só retorna quando os arquivos indicados forem fechados (veja [O Editora como editor do Git](#editora-as-gits-editor)) |
| `-` | Lê a entrada padrão em uma nova aba (veja [Enviar a saída de um comando ao Editora](#piping-into-editora)) |
| `--report` | Grava um relatório de problema com dados sensíveis removidos (detalhes do sistema e os dois últimos logs de sessão) na pasta atual e abre uma issue no GitHub para ele, sem iniciar o editor (veja [Relatar um problema](/docs/troubleshooting#reporting-a-problem)) |
| `--` | Todo argumento depois dele é um arquivo (veja [Abrir arquivos](#opening-files)) |

Uma opção que o Editora não define interrompe a inicialização:
`editora --config-dri /tmp/x` imprime `Editora: unknown option: --config-dri` e
como obter ajuda, e sai com status 2 antes de qualquer janela abrir, em vez de
iniciar com as suas configurações reais. Isso vale também para uma opção com um
só hífen. As opções da JVM que um lançador pode deixar entre os argumentos
(`--add-exports`, `--add-opens`, `-p`) são ignoradas, junto com os seus valores.

`--single-window` abre exatamente uma janela, em vez de restaurar todas as janelas
que estavam abertas ao sair da última vez: sozinho, ele abre a janela sem
projeto; com um nome (`--single-window=MyProject`), a janela desse projeto
(voltando para a janela sem projeto se nenhum projeto corresponder). Vale só para
a sessão, então a sua disposição de várias janelas salva não é tocada e a próxima
inicialização normal restaura tudo.

`--no-session` ignora por completo os arquivos da sessão salva e abre só o que
você indicou na linha de comando. Serve para iniciar a partir de um gerenciador
de arquivos ou de um script, onde restaurar a última sessão só custa tempo: cada
arquivo restaurado é um buffer para carregar e, uma vez mostrado, um arquivo para
realçar e um servidor de linguagem para rodar, para arquivos que você não pediu
para ver. Também vale só para a sessão, então as suas abas salvas ficam como
estavam e não são substituídas pelos arquivos que você abriu.

`--disable-plugins` não carrega plugin nenhum na sessão, diga o que disser
Configurações → Plugins, e não salva nada: é a saída para um plugin que trava ou
quebra o Editora na inicialização. Configurações → Plugins e o Doctor dizem
quando ela está ativa. Desligue o plugin ou remova-o ali; **Reiniciar agora**
inicia o Editora de novo sem a opção. Veja [Plugins](/docs/plugins#if-a-plugin-breaks-startup).

## O Editora como editor do Git

Com `--wait` (ou `-w`), o comando só retorna quando os arquivos que ele abriu forem
fechados, que é o que o Git e outras ferramentas esperam de um editor:

```bash
git config --global core.editor "editora --wait"
export EDITOR="editora --wait"
```

O `git commit` abre então a mensagem no Editora: escreva-a, salve e feche a aba para
continuar. Os arquivos abrem onde abrem os de qualquer inicialização, no editor em
execução. Se não houver nenhum, um é iniciado, e ele continua aberto depois. Com vários
arquivos, o comando espera por todos. Sair do Editora também encerra a espera.

Com `--diff-ui`, ele espera até a janela de diff ser fechada, para o `git difftool`:

```bash
git config --global diff.tool editora
git config --global difftool.editora.cmd 'editora --wait --diff-ui "$LOCAL" "$REMOTE"'
```

O status de saída é 0 quando tudo está fechado, 1 quando o editor não conseguiu iniciar ou
terminou sem fechar os arquivos (uma falha, por exemplo) e 2 para um erro de uso, como
`--wait` sem nada para esperar. Ctrl+C encerra a espera e deixa a aba aberta. `--wait` não
pode ser combinado com `--new-instance` nem com `--disable-plugins`. No Windows, use
`editora-cli` no lugar de `editora`.

## Enviar a saída de um comando ao Editora

`-` lê a entrada padrão:

```bash
git diff | editora -
kubectl logs -f deploy/api | editora -
```

- Quando o comando termina em até um segundo, a saída dele abre em uma nova aba chamada
  *stdin*, para editar e salvar como qualquer texto não salvo.
- Quando ele ainda está rodando, ou escreve mais de 16 MB, a aba é somente leitura e o
  acompanha como um [log](/docs/log-viewer): os níveis são coloridos, e o filtro e “Seguir”
  funcionam. Como em qualquer stream de log, de um muito longo só o final é mantido.
  Fechar a aba encerra o comando.

A entrada é lida como UTF-8. Acrescente `--wait` para que o comando só retorne quando a aba
for fechada. Um arquivo que se chama mesmo `-` abre com `editora ./-`.

## Executar arquivos .http

`editora http` executa as requisições de um ou mais arquivos `.http` sem abrir
uma janela, para CI e scripts, à maneira do `ijhttp` da JetBrains:

```bash
editora http api.http
```

Cada arquivo é executado como **Executar todas** o executa no editor: as suas
requisições em ordem, um único pote de cookies, requisições posteriores lendo
respostas anteriores, e as verificações `# @assert` e os manipuladores JavaScript
de cada requisição depois da sua resposta (veja o
[cliente HTTP](/docs/http-client-scripts)). Ele imprime cada
resposta e cada resultado de teste. Os arquivos de ambiente são encontrados como
o editor os encontra.

| Opção | Efeito |
| --- | --- |
| `-e`, `--env <name>` | Usa o ambiente `<name>` dos arquivos de ambiente |
| `--env-file <file>` | O arquivo de ambiente público (padrão: `http-client.env.json`, encontrado como o editor o encontra) |
| `--private-env-file <file>` | O arquivo de ambiente privado (padrão: `http-client.private.env.json`) |
| `-V`, `--env-variables <name=value>` | Define uma variável por cima dos arquivos de ambiente; repita para definir mais |
| `-P`, `--private-env-variables <name=value>` | O mesmo, com o valor mascarado no que é impresso |
| `-L`, `--log-level <level>` | `BASIC` (o padrão), `HEADERS` ou `VERBOSE` (corpos também) |
| `-r`, `--report[=<dir>]` | Grava um relatório JUnit XML em `<dir>/report.xml` (`reports` por padrão) |
| `--no-scripts` | Não executa manipuladores JavaScript nem scripts de pré-requisição, que precisam do Node.js |
| `--node <path>` | O Node.js que os executa (padrão: `node`) |
| `-h`, `--help` | Imprime as opções e sai |

Os segredos (`$processEnv`, `$env`, `$dotenv`) são lidos e os scripts executados
sem perguntar: executar o comando é o consentimento que o editor pediria. O
status de saída é 0 quando toda requisição recebeu resposta e todo teste passou,
1 quando uma requisição falhou ou não foi enviada, um teste falhou ou um
manipulador parou com um erro, e 2 para um erro de uso, como uma opção
desconhecida, um arquivo que não pode ser lido ou um ambiente que nenhum arquivo
de ambiente define. Um status como 404, por si só, não é uma falha; um
`# @assert` diz o que se espera. No Windows, execute-o como
`editora-cli http …`.

## Conectar um agente por MCP

`editora mcp` serve as [ferramentas MCP](/docs/mcp) do Editora pela entrada e
saída padrão, para um agente que inicia os seus servidores MCP como programas.
Ele encontra sozinho o editor em execução, então é configurado uma vez só:

```bash
claude mcp add --scope user editora -- editora mcp
```

**Copiar comando de conexão** em Configurações → Servidor MCP copia essa linha
com o lançador da sua instalação no lugar de `editora`. O comando não abre
nenhuma janela; o Editora precisa estar rodando com o servidor MCP ligado para as
ferramentas funcionarem. Passe `--config-dir <path>` ou `--dev` para alcançar um
Editora iniciado com eles; sem eles, `EDITORA_DEV=1` faz o que `--dev` faz e
`EDITORA_CONFIG_DIR` indica a pasta de configuração, como para o Editora.
`--root <folder>` (um caminho absoluto) faz com que as chamadas de ferramenta que
não indicam nenhum arquivo, como uma pesquisa ou o status do Git, sejam sobre essa
pasta e não sobre a da janela em foco; os próprios agentes do Editora o passam. No
Windows, use `editora-cli mcp`.

## Abrir arquivos

Passe um ou mais arquivos de destino, cada um opcionalmente com linha e coluna:

```
editora path/to/file.txt
editora src/Main.java:42
editora notes.md:10:5
```

Cada destino abre na sua própria aba com foco e salta para a posição indicada.
Arquivos de destino, `--project` e `--new-file` se combinam, então você pode abrir
um projeto e saltar para dentro de um arquivo em um só comando.

Todo argumento depois de `--` é um arquivo, então `editora -- -notes.txt` abre um
arquivo cujo nome começa com hífen. Ali, um `-` sozinho também é um nome de arquivo.

## Um editor, não dois

Se o Editora já estiver rodando na mesma pasta de configuração, uma segunda
inicialização **vai para o editor em execução e sai**. O processo em execução é
reaproveitado, com os seus servidores de linguagem e a sua memória, e nenhum
segundo editor é iniciado. O que o editor em execução faz depende do que a
inicialização pediu:

| Inicialização | Resultado |
| --- | --- |
| Arquivos (`editora notes.md`) | Os arquivos abrem em uma nova janela, ou na janela de um projeto aberto ao qual pertencem |
| `--project <dir>` | A janela desse projeto abre, ou vem para a frente se já estiver aberta; arquivos indicados junto abrem como abas nessa janela |
| `--new-file` | O novo buffer abre em uma nova janela |
| `--diff-ui LEFT RIGHT` | A comparação abre na sua própria janela |
| `--ade` | A janela do ADE abre, ou vem para a frente se já estiver aberta (também de trás do seu ícone da bandeja) |
| `--minimized` | A janela do ADE abre atrás do seu ícone da bandeja; uma já aberta fica onde está |
| Nada para abrir (`editora`, ou o ícone do aplicativo) | A janela atual do editor é trazida para a frente |

Os arquivos abrem em uma **nova janela**, trazida para a frente, com qualquer modo
de foco que você tenha pedido (`--expert`, por exemplo) aplicado a ela, então uma
entrada da área de trabalho como "Editora Expert Mode" continua abrindo no Modo
Expert. A janela em que você estava trabalhando fica como está: os arquivos não
chegam como abas nela, e a sua aparência não é alterada.

A exceção é um arquivo que **já está aberto**. A janela que o contém é trazida
para a frente em vez de abri-lo duas vezes, porque dois buffers independentes
sobre o mesmo arquivo perdem edições: salvar um deixa o outro desatualizado.

Arquivos dentro da pasta de um projeto que está **aberto em uma janela** vão para
essa janela, como acontece com `code FILE` ou `idea FILE`: executar
`editora src/App.java` em um terminal dentro do seu projeto o abre ao lado dos outros
arquivos do projeto, com o seu build, as suas configurações de execução e a sua
confiança, em vez de em uma janela sem projeto.

Essas janelas ficam de fora da sua disposição salva, então um arquivo aberto a
partir do gerenciador de arquivos não volta como uma janela vazia na próxima
inicialização.

Essa passagem existe porque, no Linux e no Windows, um gerenciador de arquivos
passa o caminho como argumento de linha de comando, o que inicia um novo
processo. Sem a passagem, clicar em um arquivo paga uma inicialização a frio
completa e deixa um segundo editor residente. O macOS não tem esse problema,
porque o Finder entrega um evento ao aplicativo em execução, e a passagem segue
por esse mesmo caminho de código.

Dois tipos de inicialização sempre iniciam o seu próprio processo:

- qualquer uma que passe **`--new-instance`**
- `--disable-plugins`, já que o editor em execução tem os seus plugins carregados

Uma instância está ligada à sua **pasta de configuração**. `--dev` e
`--config-dir` não desativam a passagem; eles escolhem a que pasta, e portanto a
que editor em execução, uma inicialização pertence. Uma inicialização com `--dev`
vai para o editor que já está rodando em `~/.editora-dev/`, nunca para o do seu
dia a dia, e duas sessões com `--config-dir` continuam independentes. Se a
passagem falhar por qualquer motivo, a inicialização inicia o seu próprio editor.

`--new-instance` dá dois processos em uma só pasta de configuração. Nenhum
sobrescreve as configurações ou os dados do outro, mas cada um só vê as alterações
do outro depois de reiniciar; veja
[Configuração](/docs/configuration#two-editors-on-one-config-folder).

## Abrir arquivos a partir do gerenciador de arquivos

O Editora se registra como editor de texto na área de trabalho, então ele aparece
onde o seu gerenciador de arquivos oferece a escolha de um aplicativo. O que o
instalador consegue reivindicar varia por plataforma:

| Pacote | Registro |
| --- | --- |
| **Windows `.msi`** | O Editora aparece em *Abrir com* do Explorador para os tipos de texto e de código-fonte que ele edita |
| **Linux `.deb`** | Uma entrada em *Abrir com* e um comando `editora` no seu `PATH`; ele também define *Editora Expert Mode* como editor de texto padrão do sistema, o que a sua própria escolha por usuário ainda substitui |
| **macOS `.dmg`** | *Abrir com* do Finder, pelos tipos de documento declarados no pacote do aplicativo |
| **Linux `.rpm`** | Nenhuma associação — execute `/opt/editora/bin/Editora`, ou abra arquivos de dentro do Editora |
| **Linux `.tar.gz`** | `install.sh` adiciona uma entrada no menu de aplicativos e o comando `editora` |
| **Linux `.AppImage`** | Nada é registrado — o arquivo roda no lugar |

O Windows entrega a um aplicativo o arquivo escolhido em um gerenciador de arquivos
como argumento de linha de comando, e nada associa uma extensão ao Editora a menos
que o instalador o diga. O MSI registra o Editora para esses tipos, e é isso que
permite a um gerenciador de arquivos entregar-lhe um arquivo.

**Ele não toma o lugar dos seus padrões existentes.** No Windows 8+, a escolha por
usuário do shell vence qualquer coisa que um instalador grave, então um tipo que
você já abre com outro programa continua abrindo com ele, e o Editora é oferecido
ao lado. Uma extensão que nenhum outro programa reivindica abre, sim, com o
Editora, que é o resultado pretendido para tipos como `.tfvars`.

A lista é toda extensão que o Editora associa a uma linguagem, menos `.html`,
`.htm`, `.xhtml` e `.svg`, que ficam para o navegador e o visualizador de
imagens. O pacote Linux faz a mesma escolha, então os dois instaladores
reivindicam os mesmos tipos.

## Exemplos

```bash
# A throwaway instance that won't touch your real config
editora --dev

# Open a folder as a project and jump to a line
editora --project ~/code/app src/main/java/App.java:88

# Start a quick scratch buffer in Zen mode
editora --new-file=scratch.md --zen

# Open a file in a second editor rather than the running one
editora --new-instance notes.md

# Bring the running editor to the front
editora

# What a desktop "Open With" entry passes: just these files, no saved session
editora --expert --single-window --no-session README.md
```

`--zen`, `--expert` e `--simple` só afetam a sessão atual; eles não alteram as suas
preferências salvas. As opções da pasta de configuração estão documentadas em
[Configuração](/docs/configuration).

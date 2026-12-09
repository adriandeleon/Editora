---
title: Adaptadores de depuração e depuração remota
description: "Instalar o adaptador de depuração de cada linguagem, adicionar um depurador próprio, e depurar em um host remoto, em um contêiner ou no WSL."
source: d94fc307fdb8
---

Parte de [Depuração](/docs/debugging), que inicia uma sessão, descreve a janela Depurar e lista todos os comandos do depurador.

De onde vem cada depurador, como adicionar um próprio, e como depurar um
programa em outra máquina, em um contêiner ou no WSL.

## Instalar adaptadores

Os adaptadores não vêm incluídos. Os cartões da maioria das linguagens em **Configurações → Depuração**
têm um botão **Instalar…** que baixa o que falta para a sua pasta de configuração:
para Java e Python, o adaptador junto com o servidor de linguagem. As mesmas
instalações são três comandos da paleta:

| Comando | Instala | Precisa de |
| --- | --- | --- |
| **Instalar: suporte à linguagem Java** (`install.javaSupport`) | jdtls e o plugin java-debug da Microsoft | `tar`, e um JDK para executar o `jdtls` |
| **Instalar: suporte à linguagem Python (Pyright, debugpy)** (`install.pythonSupport`) | Pyright e debugpy | Python com `pip` para o debugpy; Node.js com `npm` para o Pyright |
| **Instalar: suporte à linguagem TypeScript / JavaScript (Node.js)** (`install.jsSupport`) | `typescript-language-server` 5.3.0 com TypeScript 5.9.3, e vscode-js-debug v1.117.0 | Node.js com `npm`, e `tar` |

Os cartões Java e Python da página **Configurações → Depuração** têm o mesmo
botão **Instalar…**; o **Instalar…** do cartão JavaScript instala só o
vscode-js-debug. O **Instalar…** do cartão **Go (Delve)** executa `go install` para
o Delve, o do cartão **Rust, C e C++ (CodeLLDB)** baixa o CodeLLDB, o do cartão **C#
(netcoredbg)** baixa o netcoredbg, o do cartão **Ruby (rdbg)** executa
`gem install` para a gem debug, o do cartão **PHP (Xdebug)** baixa o PHP
Debug, e o do cartão **Bash (bashdb)** baixa o Bash Debug com o seu próprio bashdb, o do cartão
**Lua (local-lua-debugger)** baixa o Local Lua Debugger, o do cartão
**Firefox (vscode-firefox-debug)** baixa o vscode-firefox-debug, e
o do cartão **Elixir (ElixirLS)** baixa o ElixirLS. O depurador do Dart vem com
o Dart SDK, e o do PowerShell (PowerShell Editor Services) você mesmo
instala, então esses dois cartões não têm Instalar…. Veja
[Depurar Go](/docs/go#debugging), [Depurar Rust](/docs/rust#debugging),
[Depurar C#](/docs/csharp#debugging), [Depurar Ruby](/docs/ruby#debugging),
[Depurar PHP](/docs/php#debugging), [Depurar Bash](/docs/shell#debugging),
[Depurar Lua](/docs/lua#debugging), [Depurar Dart](/docs/dart#debugging),
[Depurar no Firefox](/docs/javascript-typescript#debugging-in-a-browser),
[Depurar Elixir](/docs/elixir#debugging) e
[Depurar PowerShell](/docs/powershell#debugging). Uma instalação baixa só o que falta. Quando falta o
runtime de uma ferramenta, as outras ainda são instaladas e a barra de status indica a
que fica esperando (o debugpy é instalado sem Node.js, por exemplo). Quando o Python não tem
`pip`, o erro avisa. Depois que um depurador é instalado com a depuração desativada, a
barra de status diz onde ativá-la.

O Editora não instala esses runtimes para você. Um servidor ou adaptador baixado
é conferido com um SHA-256 fixado ou com o que o editor dele publica (Open VSX
para o plugin java-debug), e um que não confere não é instalado. Ele
é descompactado ao lado da versão instalada e só a substitui quando está
completo, então uma instalação que falha deixa a que funciona no lugar.

Para instalar um adaptador à mão, o repositório do Editora tem um script
auxiliar para cada um:

- **Java**: o plugin java-debug da Microsoft (sobreposto ao `jdtls`),
  `scripts/install-java-debug.sh`. Se a sua distribuição do `jdtls` já inclui
  e carrega o java-debug por conta própria (a do Homebrew faz isso), o Editora detecta e não precisa
  de uma segunda cópia.
- **Python**: `debugpy`, `scripts/install-debugpy.sh`.
- **JavaScript**: vscode-js-debug, `scripts/install-js-debug.sh`.

**Configurações → Depuração** mostra o cartão de uma linguagem por vez: escolha-a em
**Linguagem**, abaixo de **Ativar a depuração (DAP)**. Os cartões que todas as linguagens
compartilham vêm depois. Uma pesquisa nas Configurações ignora a escolha e mostra as
configurações correspondentes de todas as linguagens.

O cartão de cada linguagem tem uma linha **Detectado**, por exemplo
*debugpy: encontrado (/usr/bin/python3)* (o interpretador que tem o debugpy) ou
*js-debug: não encontrado*, também enquanto a depuração dessa linguagem está desativada.
Todos os cartões menos o do Python também têm o campo do caminho do adaptador com **Procurar…** (C
e C++ usam o caminho do CodeLLDB do Rust, ou o **Caminho do GDB**), e todos os cartões menos o do
Java uma opção que ativa ou desativa a
depuração dessa linguagem. Enquanto **Ativar a depuração (DAP)** está desativado, os cartões ficam acinzentados e
uma nota pede para ativá-lo. O Python não tem campo de caminho ali: o debugpy roda com
um interpretador Python, e o **Interpretador Python (padrão para Executar, Depurar e
inteligência de código)** fica no cartão Python de **Configurações → LSP**, que continua
editável com a depuração desativada. É o Python usado quando um projeto não tem
interpretador próprio, e o que executa o debugpy quando o interpretador do projeto
não consegue importá-lo. Um link no topo da página Depuração leva
até lá.

![O seletor Linguagem de Configurações → Depuração em Go (Delve), e abaixo dele o cartão Go (Delve): Ativar a depuração Go (Delve) ativado, um campo Caminho do Delve (dlv) vazio com Procurar…, e Detectado dlv: encontrado (/home/ada/go/bin/dlv) com o botão Instalar mostrando Instalado](/screenshots/docs/debug-settings-go.png "O cartão Go: o Delve encontrado onde o go install o coloca.")

![O seletor Linguagem de Configurações → Depuração aberto, listando Java, Python, JavaScript (Node.js), Go (Delve), Rust, C e C++ (CodeLLDB), C# (netcoredbg), Ruby (rdbg), PHP (Xdebug), Bash (bashdb), Dart e Flutter, Lua (local-lua-debugger), Firefox, Elixir (ElixirLS) e PowerShell (PowerShell Editor Services), com C# escolhido; atrás dele o cartão C# (netcoredbg) com a opção de ativar, o campo Caminho do netcoredbg e um botão Instalar…](/screenshots/docs/debug-settings-languages.png "Uma linguagem por vez: o seletor Linguagem lista todas as linguagens com depurador.")

## Adaptadores de depuração próprios

Qualquer programa que fale o Debug Adapter Protocol pode depurar no Editora, como
o `lldb-dap` ou o depurador próprio de uma linguagem. **Depurar: Editar os adaptadores de depuração**
(`debug.editCustomAdapters`, em **Executar ▸ Depurador**) abre o
`debug-adapters.json` na sua [pasta de configuração](/docs/configuration#config-directory),
escrito com um exemplo comentado na primeira vez. Cada adaptador indica:

- `type`: o nome que uma configuração do launch.json usa para ele. Não pode ser um dos
  tipos que o próprio Editora trata, como `lldb`, `node`, `chrome` ou
  `bashdb`; para um adaptador que use um deles, a barra de status avisa.
- `command`: o programa e os argumentos dele, como uma lista.
- `transport`: como o Editora fala com ele: `stdio` (o padrão), `port` (o Editora
  escolhe uma porta livre e a coloca onde o comando diz `{port}`), ou `announce`
  (o adaptador imprime a porta em que escuta; `announce` é um padrão cujo
  primeiro grupo é a porta).
- `languages`: os tipos de arquivo que o F5 depura com ele, como `["zig"]`.
- `name` e `adapterID`, opcionais.
- `launch`: o que o F5 envia a ele, com as variáveis do VS Code preenchidas. Um adaptador
  sem isso só é iniciado a partir de uma configuração do launch.json.

```json
{
  "adapters": [
    {
      "type": "lldb-dap",
      "name": "LLDB (lldb-dap)",
      "command": ["lldb-dap"],
      "transport": "stdio",
      "languages": ["zig"],
      "launch": { "program": "${fileDirname}/${fileBasenameNoExtension}", "cwd": "${fileDirname}" }
    }
  ]
}
```

Um projeto [confiável](/docs/trusted-folders) pode trazer os seus em
`.editora/debug-adapters.json`; eles substituem os seus do mesmo tipo. Uma entrada
que não pode ser lida é indicada na barra de status, e as outras continuam funcionando.

## Depurar em um host remoto

Um arquivo em uma [pasta remota](/docs/remote) é depurado no host dele, quando esse
host [pode executar comandos](/docs/remote#allowing-a-host-to-run-commands), com
pontos de interrupção, passo a passo, variáveis e a pilha de chamadas como em um arquivo local.
Os pontos de interrupção de um arquivo remoto são mantidos entre reconexões. O recurso remoto está em Beta.

- **Python** executa o debugpy no host, que precisa do seu próprio
  (`pip install debugpy`). O próprio programa roda como Executar o roda lá: no
  ambiente virtual do projeto no host, senão com o **Python para
  Executar e testes** do host, com a raiz do projeto e `src/` no `PYTHONPATH`. O debugpy
  roda com o **Python para depuração** do host. A saída do programa chega ao
  console de depuração, mas ele não consegue ler a entrada digitada ali.
- **JavaScript** executa o vscode-js-debug e o `node` no host, a partir da
  pasta do pacote do script lá, como faz Executar. A saída do programa chega ao
  console de depuração, mas ele não consegue ler a entrada digitada ali.
- **Java** em um projeto Maven ou Gradle passa pelo `jdtls` do host: Depurar,
  Depurar classe principal, Anexar (em que `localhost` é o host), Depurar teste, e uma
  configuração salva. O Editora copia o plugin java-debug dele para
  `~/.cache/editora` no host. Um arquivo Java fora de um projeto é compilado no
  host para o depurador.

Os locais dos adaptadores podem ser definidos por host em Configurações → Remoto (**Python para
depuração**, **Depurador JavaScript (vscode-js-debug)**, **Node.js**,
**JAR do plugin java-debug**). Outras
linguagens ainda não podem ser depuradas em um host.

Uma configuração Java que roda em uma [implantação](/docs/deployments#debugging-on-a-deployment)
também é depurada no host dela: o programa inicia lá e o depurador se anexa
por um túnel, com pontos de interrupção nos arquivos locais.

## Depurar em um contêiner ou no WSL

Um projeto cujas ferramentas [rodam em um contêiner](/docs/remote#tools-in-a-container)
ou [em uma distribuição WSL](/docs/remote#tools-in-wsl-windows) é depurado lá,
como em um host remoto: Python com o debugpy instalado lá (o programa no
ambiente virtual do projeto lá, como Executar o usa), JavaScript com o
vscode-js-debug e o `node` de lá, e Java pelo jdtls que roda lá, com o
plugin java-debug do Editora copiado para `~/.cache/editora`. Um arquivo Java fora
de um projeto é compilado lá para o depurador. A porta do depurador lá dentro é
alcançada daqui qualquer que seja a rede do contêiner, por um relé que precisa de
`nc`, `bash` ou `python3` lá dentro (veja
[Portas e depuradores](/docs/remote#ports-and-debuggers)). Contêineres e WSL
fazem parte de [Arquivos remotos (SFTP)](/docs/remote), que está em Beta.
